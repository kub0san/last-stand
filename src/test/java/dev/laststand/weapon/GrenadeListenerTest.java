package dev.laststand.weapon;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Launchers must fire for both right-click actions: aiming at nearby ground or a wall produces
 * RIGHT_CLICK_BLOCK, and dropping that action made the weapon look intermittently dead (#122).
 */
class GrenadeListenerTest {
    private GrenadeLauncher launcher;
    private GrenadeListener listener;
    private Player player;
    private ItemStack item;

    @BeforeEach
    void setUp() {
        launcher = mock(GrenadeLauncher.class);
        item = mock(ItemStack.class);
        when(launcher.isLauncher(any())).thenReturn(true);
        listener = new GrenadeListener(launcher);
        player = mock(Player.class);
    }

    private PlayerInteractEvent event(Action action, EquipmentSlot hand) {
        PlayerInteractEvent e = mock(PlayerInteractEvent.class);
        when(e.getHand()).thenReturn(hand);
        when(e.getItem()).thenReturn(item);
        when(e.getAction()).thenReturn(action);
        when(e.getPlayer()).thenReturn(player);
        return e;
    }

    @Test
    void firesOnRightClickAir() {
        PlayerInteractEvent e = event(Action.RIGHT_CLICK_AIR, EquipmentSlot.HAND);
        listener.onInteract(e);
        verify(e).setCancelled(true);
        verify(launcher).fire(player);
    }

    @Test
    void firesOnRightClickBlock() {
        PlayerInteractEvent e = event(Action.RIGHT_CLICK_BLOCK, EquipmentSlot.HAND);
        listener.onInteract(e);
        verify(e).setCancelled(true);
        verify(launcher).fire(player);
    }

    @Test
    void doesNotFireOnLeftClicks() {
        listener.onInteract(event(Action.LEFT_CLICK_AIR, EquipmentSlot.HAND));
        listener.onInteract(event(Action.LEFT_CLICK_BLOCK, EquipmentSlot.HAND));
        verify(launcher, never()).fire(any());
    }

    @Test
    void ignoresOffHandEvents() {
        PlayerInteractEvent e = event(Action.RIGHT_CLICK_BLOCK, EquipmentSlot.OFF_HAND);
        listener.onInteract(e);
        verify(launcher, never()).fire(any());
        verify(e, never()).setCancelled(true);
    }

    @Test
    void ignoresItemsThatAreNotLaunchers() {
        when(launcher.isLauncher(any())).thenReturn(false);
        PlayerInteractEvent e = event(Action.RIGHT_CLICK_BLOCK, EquipmentSlot.HAND);
        listener.onInteract(e);
        verify(launcher, never()).fire(any());
        verify(e, never()).setCancelled(true);
    }
}
