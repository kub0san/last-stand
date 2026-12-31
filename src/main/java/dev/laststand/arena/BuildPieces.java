package dev.laststand.arena;

import dev.laststand.core.BlockPos;
import dev.laststand.core.BuildRules.Verdict;
import dev.laststand.core.PieceRules;
import dev.laststand.core.PieceRules.Facing;
import dev.laststand.core.PieceRules.Piece;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;

/**
 * The Build Tool: picks a piece, ghosts it and places the whole piece at once.
 * Main thread only; the preview is server-side block changes.
 */
public final class BuildPieces implements Listener {
    private static final int REACH = 6;
    private final Plugin plugin;
    private final Arena arena;
    private final Predicate<Player> mayEdit;
    private final NamespacedKey key;
    private final NamespacedKey pieceKey;
    private boolean enabled;
    /** Per player, the positions currently ghosted on their client. */
    private final Map<UUID, Set<BlockPos>> previews = new HashMap<>();
    private BukkitTask task;

    public BuildPieces(Plugin plugin, Arena arena, Predicate<Player> mayEdit) {
        this.plugin = plugin;
        this.arena = arena;
        this.mayEdit = mayEdit;
        this.key = new NamespacedKey(plugin, "build-tool");
        this.pieceKey = new NamespacedKey(plugin, "build-piece");
        this.enabled = plugin.getConfig().getBoolean("building.pieces", true);
    }

    /**
     * Material priority for the currently bound map. Derived on every use rather than cached, so a
     * hot map switch ({@code Arena.bind}) changes the Build Tool's materials without a restart.
     */
    static List<String> materialOrder(Arena arena) {
        return arena.rules().materials().stream().sorted().toList();
    }

    /**
     * Pieces allowed by the currently bound map. An absent declaration means every piece
     * (already resolved by MapDefinition.buildPieces()); an explicit empty list means none.
     * Derived live so the allow-list cannot survive a map switch.
     */
    static Set<Piece> allowedPieces(Arena arena) {
        var def = arena.definition();
        if (def == null) return EnumSet.allOf(Piece.class);
        return new HashSet<>(def.buildPieces());
    }

    public boolean enabled() { return enabled; }

    /** Refreshes the building.pieces toggle after a config reload (#118). */
    public void reloadConfig() {
        this.enabled = plugin.getConfig().getBoolean("building.pieces", true);
    }

    public void start() {
        if (!enabled) return;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 2, 2);
    }

    /** Cancels the preview and puts every ghosted block back. */
    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        clearAll();
    }

    /** Clears preview blocks for all tracked players (used on map switch). */
    public void clearAll() {
        for (UUID id : new ArrayList<>(previews.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) clear(player);
        }
        previews.clear();
    }

    // ---- the tool ----

    public ItemStack tool() {
        ItemStack item = new ItemStack(Material.STICK);
        item.editMeta(meta -> {
            meta.displayName(Component.text("Build Tool", NamedTextColor.GOLD));
            meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
            meta.lore(lore(Piece.WALL, null));
        });
        return item;
    }

    private boolean isTool(ItemStack item) {
        return item != null && item.getType() == Material.STICK && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    /** The piece stored on the tool, so a fresh kit starts at the wall again. */
    private Piece piece(ItemStack item) {
        if (!isTool(item)) return Piece.WALL;
        String name = item.getItemMeta().getPersistentDataContainer().get(pieceKey, PersistentDataType.STRING);
        if (name == null) return Piece.WALL;
        try {
            return Piece.valueOf(name);
        } catch (IllegalArgumentException e) {
            return Piece.WALL;
        }
    }

    private static List<Component> lore(Piece piece, String material) {
        return List.of(
                Component.text("Piece: " + piece.label(), NamedTextColor.GRAY),
                Component.text(material == null ? "Right-click to build" : "Material: " + material,
                        NamedTextColor.GRAY),
                Component.text("Sneak + right-click to switch", NamedTextColor.DARK_GRAY));
    }

    // ---- input ----

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!isTool(e.getItem())) return;
        e.setCancelled(true);
        Player player = e.getPlayer();
        if (!enabled) return;
        if (!player.getWorld().equals(arena.world())) return;
        if (!mayEdit.test(player)) {
            player.sendActionBar(Component.text("You can only build during the day", NamedTextColor.RED));
            return;
        }
        if (player.isSneaking()) cycle(player);
        else place(player);
    }

    private void cycle(Player player) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!isTool(held)) return;
        Piece next = nextAllowed(piece(held));
        if (next == piece(held)) return;
        String material = material(player);
        held.editMeta(meta -> {
            meta.getPersistentDataContainer().set(pieceKey, PersistentDataType.STRING, next.name());
            meta.lore(lore(next, material));
        });
        player.getInventory().setItemInMainHand(held);
        clear(player); // the next tick draws the new shape
        player.sendActionBar(Component.text("Piece: " + next.label(), NamedTextColor.AQUA));
    }

    /** The next piece in cycle order that this map allows; the current one when none. */
    private Piece nextAllowed(Piece current) {
        for (int i = 1; i <= Piece.values().length; i++) {
            Piece next = Piece.values()[(current.ordinal() + i) % Piece.values().length];
            if (allowedPieces(arena).contains(next)) return next;
        }
        return current;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        previews.remove(e.getPlayer().getUniqueId());
    }

    // ---- placement ----

    private void place(Player player) {
        Piece piece = piece(player.getInventory().getItemInMainHand());
        if (!allowedPieces(arena).contains(piece)) {
            refuse(player, "Piece not enabled for this map");
            return;
        }
        Facing facing = Facing.of(player.getLocation().getYaw());
        BlockPos anchor = anchor(player, facing);
        List<BlockPos> positions = PieceRules.offsets(piece, facing, anchor);
        String material = material(player);
        Material type = material == null ? null : Material.matchMaterial(material);
        if (type == null || count(player.getInventory(), type) < positions.size()) {
            refuse(player, "Not enough blocks");
            return;
        }
        for (BlockPos pos : positions) {
            Verdict verdict = arena.rules().check(pos, material);
            if (verdict != Verdict.OK) {
                refuse(player, reason(verdict));
                return;
            }
            if (!arena.world().getBlockAt(pos.x(), pos.y(), pos.z()).getType().isAir()) {
                refuse(player, "That space is blocked");
                return;
            }
            if (entityThere(pos)) {
                refuse(player, "Someone is in the way");
                return;
            }
        }
        for (BlockPos pos : positions) {
            arena.world().getBlockAt(pos.x(), pos.y(), pos.z()).setType(type, false);
            arena.placed().add(pos);
        }
        consume(player.getInventory(), type, positions.size());
        player.playSound(player.getLocation(), Sound.BLOCK_WOOD_PLACE, 1f, 1f);
        // The placed blocks are real now: drop the ghost without restoring over them.
        Set<BlockPos> old = previews.remove(player.getUniqueId());
        if (old != null) old.forEach(pos -> {
            if (!positions.contains(pos)) restore(player, pos);
        });
    }

    /** A player or zombie hitbox overlaps this block (a wall inside one would suffocate them). */
    private boolean entityThere(BlockPos pos) {
        BoundingBox box = new BoundingBox(
                pos.x(), pos.y(), pos.z(), pos.x() + 1, pos.y() + 1, pos.z() + 1);
        return arena.world().getNearbyEntities(box).stream()
                .anyMatch(e -> e instanceof Player || e instanceof Zombie);
    }

    private static String reason(Verdict verdict) {
        return switch (verdict) {
            case OUTSIDE_ARENA -> "You can't build outside the arena";
            case TOO_HIGH -> "Height limit reached";
            case NO_BUILD_ZONE -> "This area must stay clear";
            case MATERIAL_NOT_ALLOWED -> "You can't build with that";
            case OK -> "";
        };
    }

    private static void refuse(Player player, String text) {
        player.sendActionBar(Component.text(text, NamedTextColor.RED));
    }

    /** The empty block at the hit face, or one step ahead of the feet. */
    private BlockPos anchor(Player player, Facing facing) {
        Block hit = player.getTargetBlockExact(REACH);
        if (hit != null) {
            BlockFace face = player.getTargetBlockFace(REACH);
            Block at = face == null ? hit : hit.getRelative(face);
            return Arena.pos(at);
        }
        Location feet = player.getLocation();
        return new BlockPos(feet.getBlockX() + facing.dx(), feet.getBlockY(),
                feet.getBlockZ() + facing.dz());
    }

    // ---- materials ----

    private String material(Player player) {
        Map<String, Integer> counts = new HashMap<>();
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.isEmpty()) continue;
            counts.merge(item.getType().name(), item.getAmount(), Integer::sum);
        }
        return PieceRules.material(counts, materialOrder(arena));
    }

    private static int count(PlayerInventory inv, Material type) {
        int total = 0;
        for (ItemStack item : inv.getStorageContents()) {
            if (item != null && item.getType() == type) total += item.getAmount();
        }
        return total;
    }

    private static void consume(PlayerInventory inv, Material type, int amount) {
        int left = amount;
        ItemStack[] contents = inv.getStorageContents();
        for (int i = 0; i < contents.length && left > 0; i++) {
            ItemStack item = contents[i];
            if (item == null || item.getType() != type) continue;
            int take = Math.min(left, item.getAmount());
            item.setAmount(item.getAmount() - take);
            if (item.getAmount() == 0) inv.setItem(i, null);
            left -= take;
        }
    }

    // ---- preview ----

    private void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!isTool(player.getInventory().getItemInMainHand()) || !mayEdit.test(player)
                    || !player.getWorld().equals(arena.world())) {
                clear(player);
                continue;
            }
            draw(player);
        }
    }

    private void draw(Player player) {
        Facing facing = Facing.of(player.getLocation().getYaw());
        Piece piece = piece(player.getInventory().getItemInMainHand());
        List<BlockPos> positions = PieceRules.offsets(piece, facing, anchor(player, facing));
        String material = material(player);
        Material type = material == null ? null : Material.matchMaterial(material);
        boolean affordable = type != null && count(player.getInventory(), type) >= positions.size();
        boolean pieceAllowed = allowedPieces(arena).contains(piece);

        Set<BlockPos> old = previews.getOrDefault(player.getUniqueId(), Set.of());
        Set<BlockPos> now = Set.copyOf(positions);
        for (BlockPos pos : positions) {
            boolean valid = pieceAllowed && affordable && arena.rules().check(pos, material) == Verdict.OK
                    && arena.world().getBlockAt(pos.x(), pos.y(), pos.z()).getType().isAir();
            Material show = valid ? type : Material.RED_STAINED_GLASS;
            player.sendBlockChange(new Location(arena.world(), pos.x(), pos.y(), pos.z()),
                    show.createBlockData());
        }
        old.forEach(pos -> {
            if (!now.contains(pos)) restore(player, pos);
        });
        previews.put(player.getUniqueId(), now);
    }

    private void clear(Player player) {
        Set<BlockPos> old = previews.remove(player.getUniqueId());
        if (old != null) old.forEach(pos -> restore(player, pos));
    }

    private void restore(Player player, BlockPos pos) {
        // A player who changed world no longer sees the ghost; sending it would throw.
        if (!player.getWorld().equals(arena.world())) return;
        // The world's current data, not what it was when the ghost appeared: a block
        // changed in the meantime must not be visually reverted.
        player.sendBlockChange(new Location(arena.world(), pos.x(), pos.y(), pos.z()),
                arena.world().getBlockAt(pos.x(), pos.y(), pos.z()).getBlockData());
    }
}
