package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import dev.laststand.ammo.AmmoBox;
import dev.laststand.arena.Arena;
import dev.laststand.core.AmmoSupply;
import dev.laststand.core.Match;
import dev.laststand.core.Wallet;
import dev.laststand.store.StateStore;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Characterization tests for the stateful {@link ShopService} extracted from Game (#150):
 * eligibility/range, config pricing, ammo-lot restock math with the perk discount, upgrade and
 * repair/reinforce state changes, and the purchase/sell transaction flows.
 */
class ShopServiceTest {

    private Plugin plugin;
    private YamlConfiguration cfg;
    private Match match;
    private Arena arena;
    private World world;
    private Hud hud;
    private Wallet wallet;
    private final Map<UUID, Participant> players = new HashMap<>();
    private AmmoBox ammoBox;
    private AmmoSupply supply;
    private ShopService shop;

    private UUID id;
    private Player player;
    private PlayerInventory inventory;
    private Participant participant;

    @BeforeEach
    void setUp() {
        cfg = new YamlConfiguration();
        plugin = mock(Plugin.class);
        when(plugin.getConfig()).thenReturn(cfg);

        match = mock(Match.class);
        when(match.phase()).thenReturn(Match.Phase.DAY);
        arena = mock(Arena.class);
        world = mock(World.class);
        hud = mock(Hud.class);
        wallet = new Wallet();

        id = UUID.randomUUID();
        player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(id);
        inventory = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getContents()).thenReturn(new ItemStack[0]);
        when(inventory.addItem(any(ItemStack.class))).thenReturn(new HashMap<>());

        participant = new Participant(player, mock(StateStore.class));
        participant.state = Participant.State.STANDING;
        players.put(id, participant);

        when(player.getWorld()).thenReturn(world);
        when(arena.world()).thenReturn(world);
        when(arena.core()).thenReturn(new Location(world, 10, 64, 0));
        when(player.getLocation()).thenReturn(new Location(world, 0, 64, 0));

        supply = new AmmoSupply(500);
        ammoBox = mock(AmmoBox.class);
        when(ammoBox.supply()).thenReturn(supply);
        when(ammoBox.restock(anyInt())).thenAnswer(inv -> supply.restock(inv.getArgument(0)));

        shop = new ShopService(plugin, match, arena, hud, wallet, players,
                () -> true, () -> ammoBox, () -> null, () -> null, () -> null);
    }

    /** A shop whose item factory is stubbed, so transaction tests need no Bukkit ItemFactory. */
    private ShopService shopWithStubbedItems() {
        ShopService spy = spy(shop);
        doReturn(mock(ItemStack.class)).when(spy).createItem(any());
        return spy;
    }

    private void drainAmmo(int units) {
        supply.draw(units, 100); // 100 centi per unit == one whole unit
    }

    // ---- eligibility / range ----

    @Test
    void standingDayPlayerNearCoreIsEligible() {
        assertNull(shop.refusal(player));
        assertTrue(shop.isEligible(player));
        assertTrue(shop.inRange(player));
    }

    @Test
    void downedPlayerCannotShop() {
        participant.state = Participant.State.DOWNED;
        assertEquals("You can't shop right now", shop.refusal(player));
        assertFalse(shop.isEligible(player));
    }

    @Test
    void shopClosedAtNight() {
        when(match.phase()).thenReturn(Match.Phase.NIGHT);
        assertEquals("The shop is only open by day", shop.refusal(player));
    }

    @Test
    void playerFarFromCoreIsRefusedAndOutOfRange() {
        when(player.getLocation()).thenReturn(new Location(world, 100, 64, 0));
        assertEquals("Get closer to the shop", shop.refusal(player));
        assertFalse(shop.inRange(player));
    }

    @Test
    void playerInAnotherWorldIsRefused() {
        when(player.getWorld()).thenReturn(mock(World.class));
        assertEquals("Get closer to the shop", shop.refusal(player));
    }

    @Test
    void unknownPlayerCannotShop() {
        Player stranger = mock(Player.class);
        when(stranger.getUniqueId()).thenReturn(UUID.randomUUID());
        assertEquals("You can't shop right now", shop.refusal(stranger));
    }

    // ---- pricing ----

    @Test
    void priceHonoursConfigOverrideAndDefault() {
        assertEquals(150, shop.price("repair", 150));
        cfg.set("shop.prices.repair", 123);
        assertEquals(123, shop.price("repair", 150));
    }

    @Test
    void upgradePriceUsesConfigBackedTable() {
        assertEquals(200, shop.upgradePrice("base_reinforce", 1));
        cfg.set("shop.upgrade-costs.base_reinforce.2", 420);
        assertEquals(420, shop.upgradePrice("base_reinforce", 2));
    }

    // ---- ammo restock ----

    @Test
    void fullAmmoBoxCannotRestockAndDoesNotCharge() {
        wallet.add(id, 1_000);
        assertFalse(shop.restockAmmo(player));
        assertEquals(1_000, wallet.balance(id));
        verify(ammoBox, never()).restock(anyInt());
    }

    @Test
    void brokePlayerCannotRestock() {
        drainAmmo(100);
        assertFalse(shop.restockAmmo(player));
        assertEquals(0, wallet.balance(id));
        verify(ammoBox, never()).restock(anyInt());
        assertEquals(100, supply.used());
    }

    @Test
    void happyRestockChargesPerUnitAndFillsBox() {
        drainAmmo(100);
        wallet.add(id, 1_000);
        assertTrue(shop.restockAmmo(player));
        assertEquals(900, wallet.balance(id)); // 100 units * $1
        assertEquals(0, supply.used());
    }

    @Test
    void quartermasterPerkDiscountLowersRestockCost() {
        drainAmmo(100);
        // ShopService reads the equipped perk strength through Participant.perk; stub that seam.
        Participant quartermaster = mock(Participant.class);
        when(quartermaster.perk("econ_quartermaster")).thenReturn(0.21); // level 3: 0.07*3
        players.put(id, quartermaster);
        wallet.add(id, 100_000);

        assertTrue(shop.restockAmmo(player));
        assertEquals(100_000 - 79, wallet.balance(id)); // floor(100*0.21)=21 off -> 79
    }

    @Test
    void failedBoxRestockRefundsTheCharge() {
        drainAmmo(100);
        wallet.add(id, 1_000);
        when(ammoBox.restock(anyInt())).thenReturn(0); // box rejects every unit

        assertFalse(shop.restockAmmo(player));
        assertEquals(1_000, wallet.balance(id)); // fully refunded
    }

    // ---- upgrades / base reinforce ----

    @Test
    void upgradeChargesAndReinforcesBase() {
        ShopItemDef def = ShopCatalogue.byId("base_reinforce").orElseThrow();
        wallet.add(id, 1_000);
        when(match.shopMax()).thenReturn(1_000);

        ShopService.Result r = shop.upgrade(player, def);

        assertTrue(r.success(), r.message());
        assertEquals(800, wallet.balance(id)); // level 1 costs 200
        assertEquals(1, shop.upgradeLevel("base_reinforce"));
        verify(match).setShopMax(1_050);
        verify(match).repairShop(1_050);
    }

    @Test
    void upgradeRejectsWhenInsufficientCash() {
        ShopItemDef def = ShopCatalogue.byId("base_reinforce").orElseThrow();
        ShopService.Result r = shop.upgrade(player, def);
        assertFalse(r.success());
        assertEquals("Not enough cash", r.message());
        verify(match, never()).setShopMax(anyInt());
    }

    @Test
    void upgradeRejectsAtMaxLevel() {
        ShopItemDef def = ShopCatalogue.byId("base_reinforce").orElseThrow();
        shop.setUpgradeLevel("base_reinforce", 3);
        wallet.add(id, 10_000);

        ShopService.Result r = shop.upgrade(player, def);
        assertFalse(r.success());
        assertEquals("Max level reached", r.message());
        verify(match, never()).setShopMax(anyInt());
    }

    // ---- purchase transactions ----

    @Test
    void unavailableWeaponCannotBePurchasedOrCharged() {
        ShopService spy = shopWithStubbedItems(); // weapons supplier is null -> all weapons disabled
        ShopItemDef def = ShopCatalogue.byId("grenade_launcher").orElseThrow();
        wallet.add(id, 1_000);

        ShopService.Result r = spy.purchase(player, def);

        assertFalse(r.success());
        assertEquals("Item unavailable", r.message());
        assertEquals(1_000, wallet.balance(id));
        verify(spy, never()).createItem(any());
    }

    @Test
    void purchaseRejectsInsufficientCashBeforeBuildingItem() {
        ShopService spy = shopWithStubbedItems();
        ShopItemDef def = ShopCatalogue.byId("arrows").orElseThrow();

        ShopService.Result r = spy.purchase(player, def);

        assertFalse(r.success());
        assertEquals("Not enough cash", r.message());
        verify(spy, never()).createItem(any());
    }

    @Test
    void repairPurchaseChargesAndRepairs() {
        ShopService spy = shopWithStubbedItems();
        ShopItemDef def = ShopCatalogue.byId("repair").orElseThrow();
        wallet.add(id, 1_000);
        when(match.shop()).thenReturn(500);
        when(match.shopMax()).thenReturn(1_000);

        ShopService.Result r = spy.purchase(player, def);

        assertTrue(r.success(), r.message());
        assertEquals(850, wallet.balance(id)); // repair costs 150
        verify(match).repairShop(100);
    }

    @Test
    void repairPurchaseAtFullHealthIsRejectedBeforeCharge() {
        ShopService spy = shopWithStubbedItems();
        ShopItemDef def = ShopCatalogue.byId("repair").orElseThrow();
        wallet.add(id, 1_000);
        when(match.shop()).thenReturn(1_000);
        when(match.shopMax()).thenReturn(1_000);

        ShopService.Result r = spy.purchase(player, def);

        assertFalse(r.success());
        assertEquals("Shop already at full health", r.message());
        assertEquals(1_000, wallet.balance(id));
        verify(match, never()).repairShop(anyInt());
    }

    @Test
    void reinforcePurchaseAppliesLevelOneAndAddsHealth() {
        ShopService spy = shopWithStubbedItems();
        ShopItemDef def = ShopCatalogue.byId("base_reinforce").orElseThrow();
        wallet.add(id, 1_000);
        when(match.shopMax()).thenReturn(1_000);

        ShopService.Result r = spy.purchase(player, def);

        assertTrue(r.success(), r.message());
        assertEquals(800, wallet.balance(id)); // 200
        assertEquals(1, shop.upgradeLevel("base_reinforce"));
        verify(match).setShopMax(1_050);
    }

    @Test
    void reinforcePurchaseRejectedWhenAlreadyReinforced() {
        ShopService spy = shopWithStubbedItems();
        shop.setUpgradeLevel("base_reinforce", 1);
        ShopItemDef def = ShopCatalogue.byId("base_reinforce").orElseThrow();
        wallet.add(id, 1_000);

        ShopService.Result r = spy.purchase(player, def);

        assertFalse(r.success());
        assertEquals("Already reinforced", r.message());
        assertEquals(1_000, wallet.balance(id));
        verify(match, never()).setShopMax(anyInt());
    }

    @Test
    void personalPurchaseGivesItemAndCharges() {
        ShopService spy = shopWithStubbedItems();
        ShopItemDef def = ShopCatalogue.byId("arrows").orElseThrow();
        wallet.add(id, 1_000);

        ShopService.Result r = spy.purchase(player, def);

        assertTrue(r.success(), r.message());
        assertEquals(970, wallet.balance(id)); // arrows cost 30
        verify(inventory).addItem(any(ItemStack.class));
    }

    @Test
    void ammoPurchaseUsesVariableRestockAndNeverFlatPrice() {
        ShopService spy = spy(shop); // ammo path builds no item
        drainAmmo(100);
        wallet.add(id, 1_000);
        ShopItemDef def = ShopCatalogue.byId("ammo").orElseThrow();

        ShopService.Result r = spy.purchase(player, def);

        assertTrue(r.success(), r.message());
        assertEquals(900, wallet.balance(id));
        // The generic shop.prices.ammo flat fee must never be consulted (#129).
        verify(spy, never()).price(anyString(), anyInt());
    }

    @Test
    void sellEligibleStackPaysSaleValue() {
        ShopItemDef def = ShopCatalogue.byId("arrows").orElseThrow();
        ItemStack sold = mock(ItemStack.class);
        when(sold.getType()).thenReturn(Material.ARROW);
        when(sold.getAmount()).thenReturn(16);
        ItemMeta meta = mock(ItemMeta.class);
        when(sold.getItemMeta()).thenReturn(meta);
        PersistentDataContainer pdc = mock(PersistentDataContainer.class);
        when(meta.getPersistentDataContainer()).thenReturn(pdc);
        when(pdc.get(any(NamespacedKey.class), eq(PersistentDataType.STRING))).thenReturn("arrows");
        when(inventory.getSize()).thenReturn(36);
        when(inventory.getItem(0)).thenReturn(sold);

        ShopService.Result r = shop.sell(player, def);

        assertTrue(r.success(), r.message());
        assertEquals(15, wallet.balance(id)); // arrows sell for $15
    }
}
