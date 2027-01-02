package dev.laststand.game;

import dev.laststand.core.CombatRules;
import dev.laststand.core.HangingRules;
import dev.laststand.core.OffhandRules;
import dev.laststand.core.PerkRules;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketEntityEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.PlayerInventory;

public final class GameListener implements Listener {
    private final Game game;
    private final LobbyService lobby;

    public GameListener(Game game, LobbyService lobby) {
        this.game = game;
        this.lobby = lobby;
    }

    /** An external unload of the arena world (Multiverse or an admin command) mid-match would
     *  leave the loop ticking against a stale world: spawns throw, shop distance checks throw,
     *  day-start revives fail silently (#160). The plugin's own lifecycle paths do not trip this
     *  listener (they manage their own unloads), so any unload of the arena world here is external. */
    @EventHandler
    public void onWorldUnload(org.bukkit.event.world.WorldUnloadEvent event) {
        if (event.isCancelled()) return;
        if (!event.getWorld().equals(game.arena().world())) return;
        if (game.match().running()) {
            org.bukkit.Bukkit.getLogger().severe("Arena world '" + event.getWorld().getName()
                    + "' was unloaded externally during a match; stopping the match safely (#160)");
            game.stop();
        }
    }

    /** Blocks friendly fire, attacks by downed players, damage to hanging decorations and
     * damage to active players by non-participants. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent e) {
        var source = e.getDamager() instanceof Projectile shot && shot.getShooter() instanceof Player shooter
                ? shooter : e.getDamager();
        boolean attackerIsPlayer = source instanceof Player;
        Participant a = attackerIsPlayer ? game.participant((Player) source) : null;
        boolean hanging = e.getEntity() instanceof Hanging
                && e.getEntity().getWorld().equals(game.arena().world());
        if (CombatRules.cancel(game.match().running(),
                e.getEntity() instanceof Player,
                e.getEntity() instanceof Player victim && game.participant(victim) != null,
                attackerIsPlayer,
                a != null,
                a != null && a.state == Participant.State.STANDING,
                hanging)) {
            e.setCancelled(true);
        }
    }

    /** Participants cannot remove hanging decorations during a match; explosions remain
     * protected by ZombieSpawner.onDecoration. Other removers follow the map-integrity policy. */
    @EventHandler(ignoreCancelled = true)
    public void onHangingBreakByEntity(HangingBreakByEntityEvent e) {
        if (HangingRules.cancel(game.match().running(),
                e.getEntity().getWorld().equals(game.arena().world()),
                e.getRemover() instanceof Player remover && game.participant(remover) != null)) {
            e.setCancelled(true);
        }
    }

    /** Turns lethal damage into being downed. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player player)) return;
        // The dedicated lobby is a safe staging area: cancel all damage there and rescue anyone
        // who falls into the void, including joined-but-waiting participants (#124).
        if (lobby.isLobbyWorld(player.getWorld().getName())) {
            e.setCancelled(true);
            if (e.getCause() == EntityDamageEvent.DamageCause.VOID
                    || e.getCause() == EntityDamageEvent.DamageCause.KILL) {
                try {
                    player.teleport(lobby.spawn());
                } catch (RuntimeException ignored) {
                    // Lobby world unavailable: the damage is already cancelled.
                }
            }
            return;
        }
        if (game.match().phase() == dev.laststand.core.Match.Phase.LOBBY) return;
        Participant p = game.participant(player);
        if (p == null) return;
        e.setDamage(PerkRules.incomingDamage(e.getDamage(), p.adrenalineReduction()));
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID || e.getCause() == EntityDamageEvent.DamageCause.KILL) {
            e.setCancelled(true);
            player.teleport(game.spawnFor(player));
            game.goOut(player);
        } else if (!game.match().running() || p.state != Participant.State.STANDING) {
            e.setCancelled(true);
        } else if (e.getFinalDamage() >= player.getHealth()) {
            e.setCancelled(true);
            game.down(p);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        // Keeps kit items from leaking out of the match.
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY
                && game.participant(e.getPlayer()) != null) e.setCancelled(true);
    }

    /** F is the bind key during a match, never a hand swap. */
    @EventHandler(ignoreCancelled = true)
    public void onSwapHands(PlayerSwapHandItemsEvent e) {
        Player player = e.getPlayer();
        if (!game.offhandLocked(player)) return;
        e.setCancelled(true);
        // F in the shop is only eaten; the bind never runs under an open menu.
        if (!(player.getOpenInventory().getTopInventory().getHolder() instanceof ShopMenu)) game.binds().bind(player);
    }

    /** No offhand item use during a match: shields, food, throwables and the like. */
    @EventHandler // air clicks arrive pre-cancelled, so no ignoreCancelled
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.OFF_HAND || e.getAction() == Action.PHYSICAL) return;
        if (e.getItem() != null && game.offhandLocked(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) { cancelOffhand(e.getPlayer(), e.getHand(), e); }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) { cancelOffhand(e.getPlayer(), e.getHand(), e); }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEntity(PlayerBucketEntityEvent e) { cancelOffhand(e.getPlayer(), e.getHand(), e); }

    private void cancelOffhand(Player player, EquipmentSlot hand, Cancellable event) {
        if (hand == EquipmentSlot.OFF_HAND && game.offhandLocked(player)) event.setCancelled(true);
    }

    /** Offhand entity use is locked; item frames stay protected as before for everyone else. */
    @EventHandler(ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (e.getHand() == EquipmentSlot.OFF_HAND && game.offhandLocked(e.getPlayer())) {
            e.setCancelled(true);
            return;
        }
        if (game.match().phase() == dev.laststand.core.Match.Phase.LOBBY || game.participant(e.getPlayer()) == null) return;
        if (e.getRightClicked() instanceof ItemFrame) e.setCancelled(true);
    }

    /** The hint follows the held item, one-shot; the event fires before the slot actually changes. */
    @EventHandler
    public void onHeld(PlayerItemHeldEvent e) {
        if (e.isCancelled()) return;
        game.binds().hint(e.getPlayer(), e.getNewSlot());
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player player)) return;
        if (e.getView().getTopInventory().getHolder() instanceof AdvancementMenu) {
            e.setCancelled(true);
            return;
        }
        if (game.offhandLocked(player) && touchesOffhand(e)) {
            e.setCancelled(true);
            return;
        }
        if (game.match().phase() == dev.laststand.core.Match.Phase.LOBBY || game.participant(player) == null) return;
        Inventory top = e.getView().getTopInventory();
        if (top == e.getView().getBottomInventory()) return;
        String action = e.getAction().name();
        if (e.getClickedInventory() == top || action.contains("MOVE_TO_OTHER_INVENTORY")
                || action.contains("HOTBAR_SWAP") || action.contains("COLLECT_TO_CURSOR")) {
            e.setCancelled(true);
        }
    }

    private static boolean touchesOffhand(InventoryClickEvent e) {
        return e.getClick() == ClickType.SWAP_OFFHAND
                || e.getClickedInventory() instanceof PlayerInventory && e.getSlot() == OffhandRules.SLOT;
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player player)) return;
        if (e.getView().getTopInventory().getHolder() instanceof AdvancementMenu) {
            e.setCancelled(true);
            return;
        }
        if (game.offhandLocked(player)) {
            int topSize = e.getView().getTopInventory().getSize();
            for (int raw : e.getRawSlots()) {
                if (OffhandRules.isOffhandRawSlot(raw, topSize)) {
                    e.setCancelled(true);
                    return;
                }
            }
        }
        if (game.match().phase() == dev.laststand.core.Match.Phase.LOBBY || game.participant(player) == null) return;
        int topSize = e.getView().getTopInventory().getSize();
        for (int slot : e.getRawSlots()) {
            if (slot < topSize) { e.setCancelled(true); return; }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { game.leave(e.getPlayer()); }

    /**
     * Sends deaths to the dedicated lobby rather than the server's primary world. This covers
     * non-participants, joined players killed while waiting in LOBBY, and deaths in the lobby
     * world itself; an active-match arena death keeps the vanilla/bed respawn behaviour (#124).
     */
    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        boolean inMatch = game.inMatch(e.getPlayer().getUniqueId());
        boolean lobbyPhase = game.match().phase() == dev.laststand.core.Match.Phase.LOBBY;
        boolean deathInLobby = lobby.isLobbyWorld(e.getPlayer().getWorld().getName());
        if (dev.laststand.core.LobbyRules.routeRespawn(inMatch, lobbyPhase, deathInLobby)) {
            try {
                e.setRespawnLocation(lobby.spawn());
            } catch (RuntimeException ex) {
                // Lobby spawn unavailable: leave the event's default respawn rather than failing.
            }
        }
    }

    /** A reconnect after a crash gets its saved state back without running a command. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        RecoveryCoordinator.Result recovered = game.restoreLeftover(e.getPlayer());
        if (recovered != RecoveryCoordinator.Result.OK) {
            // Do not let the player play with an unresolved backup that could be reapplied.
            boolean pending = recovered == RecoveryCoordinator.Result.PENDING;
            e.getPlayer().kick(Component.text(pending
                    ? "Your inventory is still being recovered. Reconnect shortly; if this persists, contact an admin."
                    : "Your inventory could not be restored. Please contact an admin.",
                    NamedTextColor.RED));
            return;
        }
        Player player = e.getPlayer();
        // Lobby presence and match participation are separate: only active participants
        // remain where they are; everyone else is routed to the dedicated lobby.
        if (!game.inMatch(player.getUniqueId())) {
            boolean arrived;
            try {
                arrived = lobby.teleport(player);
            } catch (RuntimeException ex) {
                // Lobby world unavailable: do not let the join handler throw; recovery above
                // already restored the player to their saved location.
                arrived = false;
            }
            if (!arrived) {
                player.sendMessage(Component.text("Could not send you to the lobby. Contact an admin.",
                        NamedTextColor.RED));
            }
        }
        game.welcome(player);
    }
}
