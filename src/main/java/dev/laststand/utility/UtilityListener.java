package dev.laststand.utility;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Routes utility-item clicks and viewer bookkeeping to the service. */
public final class UtilityListener implements Listener {
    private final UtilityService utilities;

    public UtilityListener(UtilityService utilities) {
        this.utilities = utilities;
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player player = e.getPlayer();
        if (utilities.type(e.getItem()) == null) return;
        e.setCancelled(true);
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null) {
            utilities.deploy(player, e.getClickedBlock(), e.getBlockFace());
        } else {
            player.sendActionBar(net.kyori.adventure.text.Component.text(
                    "Place utilities on top of a block", net.kyori.adventure.text.format.NamedTextColor.RED));
        }
    }

    @EventHandler
    public void onUseEntity(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (utilities.type(e.getPlayer().getInventory().getItemInMainHand()) == null) return;
        e.setCancelled(true);
        e.getPlayer().sendActionBar(net.kyori.adventure.text.Component.text(
                "Place utilities on top of a block", net.kyori.adventure.text.format.NamedTextColor.RED));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        utilities.playerJoined(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        utilities.playerQuit(e.getPlayer());
    }
}
