package dev.laststand.arena;

import dev.laststand.core.BlockPos;
import dev.laststand.core.BuildRules.Verdict;
import dev.laststand.core.LobbyRules;
import java.util.List;
import java.util.function.Predicate;
import org.bukkit.World;
import org.bukkit.inventory.ItemStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;

public final class BuildListener implements Listener {
    private final Arena arena;

    private final Predicate<Player> mayEdit;
    /** Additional worlds (the dedicated lobby) where natural mob spawning is blocked. */
    private final Predicate<World> protectedSpawnWorld;

    public BuildListener(Arena arena, Predicate<Player> mayEdit) {
        this(arena, mayEdit, w -> false);
    }

    public BuildListener(Arena arena, Predicate<Player> mayEdit, Predicate<World> protectedSpawnWorld) {
        this.arena = arena;
        this.mayEdit = mayEdit;
        this.protectedSpawnWorld = protectedSpawnWorld == null ? w -> false : protectedSpawnWorld;
    }

    private boolean bypass(Player p) {
        return p.getGameMode() == GameMode.CREATIVE && p.hasPermission("laststand.bypass");
    }

    private boolean ignored(Player p, Block b) {
        return !b.getWorld().equals(arena.world()) || bypass(p);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Block b = e.getBlockPlaced();
        if (ignored(e.getPlayer(), b)) return;
        if (!mayEdit.test(e.getPlayer())) {
            e.setCancelled(true);
            e.getPlayer().sendActionBar(Component.text("You can only build during the day", NamedTextColor.RED));
            return;
        }
        Verdict verdict = arena.rules().check(Arena.pos(b), b.getType().name());
        if (verdict == Verdict.OK) return;
        e.setCancelled(true);
        String reason = switch (verdict) {
            case OUTSIDE_ARENA -> "You can't build outside the arena";
            case TOO_HIGH -> "Height limit reached";
            case NO_BUILD_ZONE -> "This area must stay clear";
            case MATERIAL_NOT_ALLOWED -> "You can't build with that";
            case OK -> "";
        };
        e.getPlayer().sendActionBar(Component.text(reason, NamedTextColor.RED));
    }

    /**
     * MONITOR, so a placement cancelled by any plugin is never tracked. Bypass edits skip the
     * build rules but are still tracked, so soft reset and explosions clean them up; the
     * pre-bypass block state is remembered so reset can restore replaced/broken terrain.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void trackPlace(BlockPlaceEvent e) {
        Block b = e.getBlockPlaced();
        if (!b.getWorld().equals(arena.world())) return;
        if (bypass(e.getPlayer())) {
            arena.recordBypassRestore(Arena.pos(b), e.getBlockReplacedState().getBlockData());
            arena.placed().add(Arena.pos(b));
            return;
        }
        arena.placed().add(Arena.pos(b));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (ignored(e.getPlayer(), e.getBlock())) return;
        if (!arena.isPlaced(e.getBlock()) || !mayEdit.test(e.getPlayer())) e.setCancelled(true);
        else e.setDropItems(false);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void trackBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (!b.getWorld().equals(arena.world())) return;
        BlockPos pos = Arena.pos(b);
        if (bypass(e.getPlayer()) && !arena.isPlaced(b)) {
            // Bypass may break natural terrain: remember it so a soft reset can restore it.
            arena.recordBypassRestore(pos, b.getBlockData());
            return;
        }
        if (!arena.isPlaced(b)) return;
        arena.placed().remove(pos);
        var leftover = e.getPlayer().getInventory().addItem(new ItemStack(b.getType()));
        leftover.values().forEach(item -> e.getPlayer().getWorld()
                .dropItem(e.getPlayer().getLocation(), item));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        if (!ignored(e.getPlayer(), e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketFillEvent e) {
        if (!ignored(e.getPlayer(), e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        if (e.getLocation().getWorld().equals(arena.world())) filter(e.blockList());
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(BlockExplodeEvent e) {
        if (e.getBlock().getWorld().equals(arena.world())) filter(e.blockList());
    }

    private void filter(List<Block> blocks) {
        blocks.removeIf(b -> !arena.isPlaced(b));
        blocks.forEach(b -> arena.placed().remove(Arena.pos(b)));
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent e) {
        if (e.getBlock().getWorld().equals(arena.world())
                && !(e.getEntity() instanceof Player)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        var reason = e.getSpawnReason();
        boolean natural = reason == CreatureSpawnEvent.SpawnReason.NATURAL
                || reason == CreatureSpawnEvent.SpawnReason.REINFORCEMENTS;
        World world = e.getLocation().getWorld();
        boolean arenaSpawn = world.equals(arena.world());
        boolean lobbySpawn = protectedSpawnWorld.test(world);
        if (natural && (arenaSpawn || LobbyRules.blockNaturalSpawn(lobbySpawn, natural))) {
            e.setCancelled(true);
        }
    }
}
