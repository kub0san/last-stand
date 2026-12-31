package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import dev.laststand.core.Wallet;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ShopServiceTest {

    private Player player;
    private Game game;
    private Wallet wallet;
    private UUID playerId;

    @BeforeEach
    void setUp() {
        player = mock(Player.class);
        game = mock(Game.class);
        wallet = new Wallet();
        playerId = UUID.randomUUID();

        when(player.getUniqueId()).thenReturn(playerId);
        when(game.isShopEligible(player)).thenReturn(true);
        when(game.wallet()).thenReturn(wallet);

        wallet.add(playerId, 1_000);
    }

    @Test
    void unavailableWeaponCannotBePurchased() {
        var def = ShopCatalogue.byId("grenade_launcher").orElseThrow();
        when(game.isShopItemAvailable(def)).thenReturn(false);

        var result = ShopService.purchase(player, def, game);

        assertFalse(result.success());
        assertEquals("Item unavailable", result.message());
    }

    @Test
    void unavailableItemDoesNotDeductMoney() {
        var def = ShopCatalogue.byId("m203").orElseThrow();
        int balanceBefore = wallet.balance(playerId);

        when(game.isShopItemAvailable(def)).thenReturn(false);

        var result = ShopService.purchase(player, def, game);

        assertFalse(result.success());
        assertEquals(balanceBefore, wallet.balance(playerId));
        verify(game, never()).createShopItem(def);
        verify(game, never()).giveItem(any(), any());
    }

    @Test
    void unavailableFlamethrowerCannotBePurchased() {
        assertUnavailable("flamethrower");
    }

    @Test
    void unavailableBuildToolCannotBePurchased() {
        assertUnavailable("build_tool");
    }

    private void assertUnavailable(String id) {
        var def = ShopCatalogue.byId(id).orElseThrow();
        int balanceBefore = wallet.balance(playerId);

        when(game.isShopItemAvailable(def)).thenReturn(false);

        var result = ShopService.purchase(player, def, game);

        assertFalse(result.success());
        assertEquals("Item unavailable", result.message());
        assertEquals(balanceBefore, wallet.balance(playerId));
    }

    @Test
    void ammoPurchaseUsesVariableRestockAndNeverChargesAFlatFee() {
        var ammo = ShopCatalogue.byId("ammo").orElseThrow();
        when(game.isShopItemAvailable(ammo)).thenReturn(true);
        when(game.restockAmmo(player)).thenReturn(true);
        int before = wallet.balance(playerId);

        ShopService.Result result = ShopService.purchase(player, ammo, game);

        assertTrue(result.success());
        verify(game).restockAmmo(player);
        // The variable per-unit charge happens inside the real Game.restockAmmo; ShopService must
        // not also charge the generic shop.prices.ammo flat fee (#129).
        verify(game, never()).shopPrice(anyString(), org.mockito.ArgumentMatchers.anyInt());
        assertEquals(before, wallet.balance(playerId));
    }

    @Test
    void failedAmmoRestockReturnsFailureSoGuiDoesNotPlaySuccess() {
        var ammo = ShopCatalogue.byId("ammo").orElseThrow();
        when(game.isShopItemAvailable(ammo)).thenReturn(true);
        when(game.restockAmmo(player)).thenReturn(false);
        int before = wallet.balance(playerId);

        ShopService.Result result = ShopService.purchase(player, ammo, game);

        assertFalse(result.success());
        assertEquals(before, wallet.balance(playerId));
    }
}
