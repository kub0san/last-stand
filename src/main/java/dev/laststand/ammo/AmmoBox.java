package dev.laststand.ammo;

import dev.laststand.arena.Arena;
import dev.laststand.core.AmmoBoxLayout;
import dev.laststand.core.AmmoSupply;
import dev.laststand.core.AmmoText;
import dev.laststand.core.BlockPos;
import dev.laststand.core.PerkRules;
import dev.laststand.core.Rounds;
import dev.laststand.weapon.Arsenal;
import dev.laststand.weapon.Gun;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The shared ammo box: an open crate of block displays whose contents sink as ammo is taken, a sign
 * with the count, and the refill channel. Main thread only.
 */
public final class AmmoBox {
    private static final String TAG = "laststand_ammobox";
    private static final int MIN_REFILL_TICKS = 2;
    private static final int REFILL_PERIOD_TICKS = 1;

    private final Plugin plugin;
    private final Arena arena;
    private final Arsenal arsenal;
    private final Predicate<Player> canUse;
    private final BiConsumer<Player, Component> notice;
    private final AmmoSupply supply;
    private final int refillTicks;
    private final double range;
    private final ToDoubleFunction<Player> refillBonus;
    private final List<Entity> entities = new ArrayList<>();
    private final List<BlockDisplay> cartridges = new ArrayList<>();
    private final Map<UUID, BukkitTask> refills = new HashMap<>();
    private TextDisplay sign;
    private Interaction hitbox;
    private Location spawnedAt;
    private BukkitTask upkeep;

    public AmmoBox(Plugin plugin, Arena arena, Arsenal arsenal, Predicate<Player> canUse,
                   BiConsumer<Player, Component> notice, ToDoubleFunction<Player> refillBonus) {
        this.plugin = plugin;
        this.arena = arena;
        this.arsenal = arsenal;
        this.canUse = canUse;
        this.notice = notice;
        var cfg = plugin.getConfig();
        this.supply = new AmmoSupply(cfg.getInt("ammo.box.capacity", 500));
        this.refillTicks = Math.max(MIN_REFILL_TICKS, (int) Math.round(cfg.getDouble("ammo.box.refill-seconds", 2.0) * 20));
        this.range = cfg.getDouble("ammo.box.range", 3.5);
        this.refillBonus = refillBonus;
    }

    public AmmoSupply supply() { return supply; }

    /** Spawns the box and keeps it in place; also follows a map switch. */
    public void start() {
        upkeep = Bukkit.getScheduler().runTaskTimer(plugin, this::ensure, 1, 20);
    }

    public void stop() {
        if (upkeep != null) upkeep.cancel();
        upkeep = null;
        cancelAll();
        despawn();
    }

    /** New match or match over: full box, nobody refilling. */
    public void reset() {
        cancelAll();
        supply.fill();
        refresh();
    }

    public int restock(int units) {
        int added = supply.restock(units);
        refresh();
        return added;
    }

    public boolean isHitbox(Entity entity) { return hitbox != null && hitbox.equals(entity); }

    /** In range, looking at the box, and not through a wall (#177): a short block trace bounds
     *  the aim cone so the refill path cannot be used through thin cover. */
    public boolean aimedAt(Player player) {
        if (spawnedAt == null || !player.getWorld().equals(spawnedAt.getWorld())) return false;
        Location eye = player.getEyeLocation();
        Vector to = spawnedAt.clone().add(0, AmmoBoxLayout.HEIGHT / 2, 0).toVector()
                .subtract(eye.toVector());
        double distance = to.length();
        if (distance <= range && distance > 0.01
                && eye.getDirection().dot(to.normalize()) > 0.82) {
            var hit = player.getWorld().rayTraceBlocks(eye, to.normalize(), distance,
                    org.bukkit.FluidCollisionMode.NEVER, true);
            return hit == null;
        }
        return false;
    }

    // ---- refill ----

    public void refill(Player player) {
        UUID id = player.getUniqueId();
        if (refills.containsKey(id)) return; // a held right-click repeats
        if (!canUse.test(player)) return;
        int slot = player.getInventory().getHeldItemSlot();
        ItemStack held = player.getInventory().getItem(slot);
        Gun gun = arsenal.gun(held);
        if (gun == null) {
            say(player, "Hold a gun to refill it", NamedTextColor.GRAY);
            return;
        }
        if (arsenal.rounds(held).missing(gun.spec()) == 0) {
            say(player, gun.label() + " reserve is full", NamedTextColor.GRAY);
            return;
        }
        if (!supply.canAfford(gun.spec().costCenti())) {
            say(player, "The ammo box is empty - restock it in the shop", NamedTextColor.RED);
            return;
        }
        // A full reserve takes refillTicks; cumulative elapsed-time targets make that exact and
        // scale proportionally for partial reserves instead of rounding every step upward.
        int ticks = (int) Math.round(PerkRules.refillTicks(refillTicks, refillBonus.applyAsDouble(player)));
        RefillTracker tracker = new RefillTracker(gun.spec().reserve(), ticks);
        int[] taken = {0};
        player.playSound(spawnedAt, Sound.BLOCK_CHEST_OPEN, 0.6f, 1.4f);
        refills.put(id, Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            ItemStack now = player.getInventory().getItem(slot);
            if (!player.isOnline() || !canUse.test(player) || player.getInventory().getHeldItemSlot() != slot
                    || arsenal.gun(now) != gun || !inRange(player)) {
                cancel(id);
                return;
            }
            if (supply.units() == 0) {
                say(player, "The ammo box is empty - restock it in the shop", NamedTextColor.RED);
                cancel(id);
                return;
            }
            Rounds rounds = arsenal.rounds(now);
            int missing = rounds.missing(gun.spec());
            if (missing == 0) {
                say(player, gun.label() + " +" + taken[0] + "  (" + rounds.magazine() + " | " + rounds.reserve() + ")", NamedTextColor.GREEN);
                cancel(id);
                return;
            }
            int requested = tracker.take(REFILL_PERIOD_TICKS, missing);
            if (requested == 0) {
                // Nothing due yet; keep waiting without charging the box.
                say(player, "Refilling " + gun.label() + "  " + rounds.magazine() + " | " + rounds.reserve()
                        + "   box " + supply.units() + "/" + supply.capacity(), NamedTextColor.YELLOW);
                return;
            }
            int paid = supply.draw(requested, gun.spec().costCenti());
            if (paid > 0) {
                rounds = rounds.addReserve(paid);
                arsenal.write(gun, now, rounds);
                player.getInventory().setItem(slot, now);
                taken[0] += paid;
                refresh();
                world().playSound(spawnedAt, Sound.ITEM_ARMOR_EQUIP_CHAIN, 0.5f, 1.6f);
            }
            say(player, "Refilling " + gun.label() + "  " + rounds.magazine() + " | " + rounds.reserve()
                    + "   box " + supply.units() + "/" + supply.capacity(), NamedTextColor.YELLOW);
            if (paid < requested) {
                say(player, gun.label() + " +" + taken[0] + "  (" + rounds.magazine() + " | " + rounds.reserve()
                        + ") - box cannot fund the next step, restock in the shop", NamedTextColor.YELLOW);
                cancel(id);
            } else if (rounds.missing(gun.spec()) == 0) {
                say(player, gun.label() + " +" + taken[0] + "  (" + rounds.magazine() + " | " + rounds.reserve() + ")", NamedTextColor.GREEN);
                cancel(id);
            }
        }, REFILL_PERIOD_TICKS, REFILL_PERIOD_TICKS));
    }

    private boolean inRange(Player player) {
        return spawnedAt != null && player.getWorld().equals(spawnedAt.getWorld())
                && player.getEyeLocation().distance(spawnedAt) <= range + 0.5;
    }

    public void cancel(UUID id) {
        BukkitTask task = refills.remove(id);
        if (task != null) task.cancel();
    }

    private void cancelAll() {
        refills.values().forEach(BukkitTask::cancel);
        refills.clear();
    }

    private void say(Player player, String text, NamedTextColor colour) {
        notice.accept(player, Component.text(text, colour));
    }

    // ---- entities ----

    private org.bukkit.World world() { return arena.world(); }

    /** Where the active map wants the box. */
    private Location target() {
        var def = arena.definition();
        BlockPos at = def.ammoBox();
        Location location = arena.center(at);
        location.setYaw(def.ammoBoxYaw());
        return location;
    }

    private void ensure() {
        Location target = target();
        if (spawnedAt != null && spawnedAt.equals(target) && entities.stream().allMatch(Entity::isValid)) return;
        despawn();
        if (!target.getWorld().isChunkLoaded(target.getBlockX() >> 4, target.getBlockZ() >> 4)) return;
        spawn(target);
    }

    private void spawn(Location at) {
        // Leftovers from a hot reload; the displays are non-persistent so a restart never has any.
        at.getWorld().getNearbyEntities(at, 2, 3, 2).stream()
                .filter(e -> e.getScoreboardTags().contains(TAG)).forEach(Entity::remove);
        spawnedAt = at.clone();
        AmmoBoxLayout.crate().forEach(part -> display(at, part));
        AmmoBoxLayout.cartridges(supply.fraction()).forEach(part -> cartridges.add(display(at, part)));
        sign = at.getWorld().spawn(at.clone().add(0, 1.15, 0), TextDisplay.class, t -> {
            prepare(t);
            t.setBillboard(Display.Billboard.VERTICAL);
            t.setAlignment(TextDisplay.TextAlignment.CENTER);
            t.setShadowed(true);
            t.setSeeThrough(false);
        });
        entities.add(sign);
        hitbox = at.getWorld().spawn(at, Interaction.class, i -> {
            prepare(i);
            i.setInteractionWidth(AmmoBoxLayout.WIDTH);
            i.setInteractionHeight(AmmoBoxLayout.HEIGHT + 0.25f);
            i.setResponsive(true);
        });
        entities.add(hitbox);
        refresh();
    }

    private static void prepare(Entity entity) {
        entity.setPersistent(false);
        entity.addScoreboardTag(TAG);
    }

    private BlockDisplay display(Location at, AmmoBoxLayout.Part part) {
        BlockDisplay display = at.getWorld().spawn(at, BlockDisplay.class, d -> {
            prepare(d);
            d.setBlock(Material.valueOf(part.block()).createBlockData());
            d.setTransformation(transform(part));
            d.setRotation(at.getYaw(), 0);
        });
        entities.add(display);
        return display;
    }

    private static Transformation transform(AmmoBoxLayout.Part p) {
        return new Transformation(new Vector3f(p.x(), p.y(), p.z()), new Quaternionf(),
                new Vector3f(p.sx(), p.sy(), p.sz()), new Quaternionf());
    }

    /** Sinks or raises the ammo and rewrites the sign. */
    private void refresh() {
        List<AmmoBoxLayout.Part> parts = AmmoBoxLayout.cartridges(supply.fraction());
        for (int i = 0; i < cartridges.size() && i < parts.size(); i++) {
            BlockDisplay display = cartridges.get(i);
            Transformation next = transform(parts.get(i));
            if (!display.isValid() || display.getTransformation().equals(next)) continue;
            display.setInterpolationDelay(0);
            display.setInterpolationDuration(4);
            display.setTransformation(next);
        }
        if (sign == null || !sign.isValid()) return;
        double fraction = supply.fraction();
        NamedTextColor colour = fraction > 0.5 ? NamedTextColor.GREEN
                : fraction > 0.2 ? NamedTextColor.YELLOW : NamedTextColor.RED;
        int lit = AmmoText.lit(fraction);
        sign.text(Component.text()
                .append(Component.text("AMMO SUPPLY", NamedTextColor.GOLD, TextDecoration.BOLD))
                .appendNewline()
                .append(Component.text(AmmoText.count(supply.units(), supply.capacity()), colour, TextDecoration.BOLD))
                .appendNewline()
                .append(Component.text("|".repeat(lit), colour))
                .append(Component.text("|".repeat(AmmoText.BAR - lit), NamedTextColor.DARK_GRAY))
                .appendNewline()
                .append(Component.text(AmmoText.used(supply.used()), NamedTextColor.GRAY))
                .appendNewline()
                .append(Component.text(supply.units() == 0 ? "Restock in the shop" : "Right-click to refill",
                        NamedTextColor.WHITE))
                .build());
    }

    private void despawn() {
        cancelAll();
        entities.forEach(Entity::remove);
        entities.clear();
        cartridges.clear();
        sign = null;
        hitbox = null;
        spawnedAt = null;
    }
}
