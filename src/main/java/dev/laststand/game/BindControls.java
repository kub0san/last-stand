package dev.laststand.game;

import dev.laststand.ammo.AmmoBox;
import dev.laststand.core.BindRules;
import dev.laststand.core.Match;
import dev.laststand.weapon.Arsenal;
import dev.laststand.weapon.Gun;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * The F-key bind surface extracted from {@code Game} (issue #150): decides between reload,
 * ammo-box refill and opening the shop from the held item/context, shows the held-item hint,
 * and sweeps illegal offhand items back to storage or the floor.
 *
 * <p>The pure decision rules live in {@link BindRules}; this class only wires them to the live
 * arsenal, ammo box and shop. Main thread only.</p>
 */
final class BindControls {

    private final Match match;
    private final Map<UUID, Participant> players;
    private final Hud hud;
    private final Supplier<Arsenal> arsenal;
    private final Supplier<AmmoBox> ammoBox;
    private final ShopService shop;

    BindControls(Match match, Map<UUID, Participant> players, Hud hud,
                 Supplier<Arsenal> arsenal, Supplier<AmmoBox> ammoBox, ShopService shop) {
        this.match = match;
        this.players = players;
        this.hud = hud;
        this.arsenal = arsenal;
        this.ammoBox = ammoBox;
        this.shop = shop;
    }

    /** F: refill at the box, reload the held gun, or open the shop. */
    void bind(Player player) {
        if (!match.running()) return;
        BindRules.Decision decision = bindDecision(player);
        switch (decision.action()) {
            case RELOAD -> arsenal.get().reload(player);
            case REFILL -> ammoBox.get().refill(player);
            case SHOP -> shop.openMain(player);
            case NONE -> showHint(player, decision);
        }
    }

    /** The held-item event fires before the slot changes, so the caller passes the slot being switched to. */
    void hint(Player player, int slot) {
        if (!match.running()) return;
        showHint(player, bindDecision(player, player.getInventory().getItem(slot)));
    }

    /** The offhand is a bind surface: anything that still reached it goes back to storage, or the floor. */
    void sweepOffhand(Player player) {
        ItemStack off = player.getInventory().getItemInOffHand();
        if (off == null || off.isEmpty()) return;
        player.getInventory().setItemInOffHand(null);
        player.getInventory().addItem(off).values()
                .forEach(rest -> player.getWorld().dropItem(player.getLocation(), rest));
        // addItem can target the offhand again when storage is full: never bounce it forever.
        ItemStack bounced = player.getInventory().getItemInOffHand();
        if (bounced != null && !bounced.isEmpty()) {
            player.getInventory().setItemInOffHand(null);
            player.getWorld().dropItem(player.getLocation(), bounced);
        }
    }

    private void showHint(Player player, BindRules.Decision decision) {
        if (decision.hint() != null) {
            hud.notice(player, Notices.Priority.LOW, Component.text(decision.hint()));
        }
    }

    private BindRules.Decision bindDecision(Player player) {
        return bindDecision(player, player.getInventory().getItemInMainHand());
    }

    private BindRules.Decision bindDecision(Player player, ItemStack held) {
        Participant p = players.get(player.getUniqueId());
        boolean standing = p != null && p.state == Participant.State.STANDING;
        Gun gun = arsenal.get().gun(held);
        return BindRules.decide(standing, gun == null ? null : gun.spec(), arsenal.get().rounds(held),
                ammoBox.get().aimedAt(player), shop.inRange(player), match.phase() == Match.Phase.DAY);
    }
}
