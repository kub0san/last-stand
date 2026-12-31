package dev.laststand.weapon;

import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Drives every launcher (Grenade Launcher, M203) from player input and projectile hits. */
public final class GrenadeListener implements Listener {
    private final List<GrenadeLauncher> launchers;

    public GrenadeListener(GrenadeLauncher... launchers) { this.launchers = List.of(launchers); }

    private GrenadeLauncher launcherFor(ItemStack item) {
        for (GrenadeLauncher launcher : launchers) {
            if (launcher.isLauncher(item)) return launcher;
        }
        return null;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        GrenadeLauncher launcher = launcherFor(e.getItem());
        if (launcher == null) return;
        // Cancel both right-click actions so the crossbow never starts charging an arrow, and
        // fire on both too: launchers are aimed at ground/walls within block-reach, where the
        // event arrives as RIGHT_CLICK_BLOCK. Firing only on AIR silently dropped those shots.
        if (e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK) {
            e.setCancelled(true);
            launcher.fire(e.getPlayer());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        GrenadeLauncher launcher = launcherFor(e.getPlayer().getInventory().getItemInMainHand());
        if (launcher == null) return;
        e.setCancelled(true);
        launcher.fire(e.getPlayer());
    }

    /** Failsafe: a launcher must never shoot a real arrow. */
    @EventHandler
    public void onShootBow(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        if (launcherFor(e.getBow()) != null || launcherFor(e.getConsumable()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHit(ProjectileHitEvent e) {
        // ignoreCancelled: a protection/minigame plugin cancelling the hit must also stop the
        // detonation; otherwise the blast resolved anyway while the projectile was already
        // untracked, so a later uncancelled hit found nothing (#179).
        for (GrenadeLauncher launcher : launchers) launcher.onHit(e);
    }
}
