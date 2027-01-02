package dev.laststand.game;

import dev.laststand.arena.Arena;
import dev.laststand.core.BlockPos;
import dev.laststand.map.MapObject;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Door;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * Gameplay behavior for interactive map objects (issue #48). The map declares what
 * exists and where ({@code objects:} in map.yml); this system owns the shipped types:
 *
 * <ul>
 *   <li>{@code door} — a door block that toggles on use; {@code settings.locked} keeps it
 *       shut until a generator that lists this door in {@code settings.powers} is running.</li>
 *   <li>{@code generator} — an activator that charges {@code settings.activation-cost} once
 *       per player, then energizes the objects named in {@code settings.powers}.</li>
 * </ul>
 *
 * Unknown object types are intentionally inert: gameplay systems opt in per type and
 * {@code MapDefinition} stays type-agnostic. LOWEST + cancel, mirroring AmmoBoxListener,
 * so a gun in hand does not also fire at the object.
 */
public final class MapObjectSystems implements Listener {
    private final Game game;
    /** Object id -> powered/energized state; match-scoped, cleared on start/stop. */
    private final Map<String, Boolean> powered = new HashMap<>();
    /** Players who already paid a generator's activation cost (refund-free one-shot). */
    private final Map<String, java.util.Set<UUID>> paid = new HashMap<>();

    public MapObjectSystems(Game game) { this.game = game; }

    /** Clears all powered/paid state; called when a match starts or stops. */
    public void reset() {
        powered.clear();
        paid.clear();
    }

    /** True when the object id has been energized by a generator (or was unlocked). */
    public boolean isPowered(String objectId) {
        return powered.getOrDefault(objectId, false);
    }

    /** LOWEST and cancelled so item-in-hand listeners (guns, grenades) do not double-fire. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!game.matchRunning()) return;
        Arena arena = game.arena();
        if (arena == null || !e.getPlayer().getWorld().equals(arena.world())) return;
        Block block = e.getClickedBlock();
        if (block == null) return;
        MapObject obj = objectAt(arena, Arena.pos(block));
        if (obj == null) obj = objectAt(arena, new BlockPos(block.getX(), block.getY() - 1, block.getZ()));
        if (obj == null) return;
        switch (obj.type().toLowerCase(Locale.ROOT)) {
            case "door" -> {
                e.setCancelled(true);
                useDoor(e.getPlayer(), arena, obj, block);
            }
            case "generator" -> {
                e.setCancelled(true);
                useGenerator(e.getPlayer(), arena, obj);
            }
            default -> { /* inert: systems opt in per type */ }
        }
    }

    private MapObject objectAt(Arena arena, BlockPos pos) {
        MapObject obj = arena.objects().at(pos);
        if (obj == null) return null;
        return switch (obj.type().toLowerCase(Locale.ROOT)) {
            case "door", "generator" -> obj;
            default -> null; // only shipped types are interactive
        };
    }

    private void useDoor(Player player, Arena arena, MapObject obj, Block block) {
        if (!(block.getBlockData() instanceof Door door)) {
            // Author pointed the object at a non-door block; refuse loudly once per use.
            player.sendMessage(Component.text("Map error: object '" + obj.id()
                    + "' is a door but the block is not a door", NamedTextColor.RED));
            return;
        }
        if (door.isOpen()) {
            door.setOpen(false);
            arena.world().playSound(doorBlockLocation(block), block.getBlockData().getSoundGroup().getPlaceSound(), 1f, 1f);
            return;
        }
        if (obj.setting("locked") instanceof Boolean b && b && !isPowered(obj.id())) {
            player.sendMessage(Component.text("This door has no power", NamedTextColor.YELLOW));
            arena.world().playSound(block.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, 0.6f, 1.4f);
            return;
        }
        door.setOpen(true);
        arena.world().playSound(doorBlockLocation(block), block.getBlockData().getSoundGroup().getPlaceSound(), 1f, 1f);
    }

    private void useGenerator(Player player, Arena arena, MapObject obj) {
        if (isPowered(obj.id())) {
            player.sendMessage(Component.text("The generator is already running", NamedTextColor.YELLOW));
            return;
        }
        int cost = Math.max(0, obj.intSetting("activation-cost", 0));
        java.util.Set<UUID> payers = paid.computeIfAbsent(obj.id(), k -> new java.util.HashSet<>());
        if (cost > 0 && !payers.contains(player.getUniqueId())) {
            if (!game.wallet().spend(player.getUniqueId(), cost)) {
                player.sendMessage(Component.text("The generator needs $" + cost
                        + " to start ($" + game.wallet().balance(player.getUniqueId()) + " available)",
                        NamedTextColor.RED));
                return;
            }
            payers.add(player.getUniqueId());
        }
        powered.put(obj.id(), true);
        int energized = energizePowers(arena, obj);
        player.sendMessage(Component.text("Generator '" + obj.id() + "' started"
                + (energized > 0 ? " — powered " + energized + " linked object(s)" : ""),
                NamedTextColor.GREEN));
        arena.world().playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1f);
    }

    /** Energizes every object named in {@code settings.powers}; returns how many activated. */
    private int energizePowers(Arena arena, MapObject generator) {
        int count = 0;
        for (String name : generator.listSetting("powers")) {
            String id = name.trim();
            MapObject target = arena.objects().byId(id);
            if (target == null) continue; // names may also reference regions for future systems
            powered.put(target.id(), true);
            count++;
        }
        return count;
    }

    private org.bukkit.Location doorBlockLocation(Block block) {
        return block.getLocation().add(0.5, 0.5, 0.5);
    }
}
