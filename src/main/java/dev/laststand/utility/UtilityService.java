package dev.laststand.utility;

import dev.laststand.arena.Arena;
import dev.laststand.core.BlockPos;
import dev.laststand.core.UtilityRules;
import dev.laststand.core.UtilityType;
import dev.laststand.model.ModelId;
import dev.laststand.model.ModelInstance;
import dev.laststand.model.ModelManager;
import dev.laststand.zombie.ZombieSpawner;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/**
 * Owns every deployed utility for the active match. Main thread only.
 *
 * <p>All devices are single-night installations: the service starts its task with the first
 * deployment and {@link #clear()} removes every model, anchor entity and task. Sentry fire and
 * tripmine triggering only run while the game says it is night; a floodlight gives eligible allies
 * night vision while deployed and slows/reveals zombies only at night. There is deliberately no
 * persistent storage: a crash cannot duplicate or resurrect a device, and the next match starts
 * clean.</p>
 */
public final class UtilityService {
    private static final double VIEW_RANGE_SQUARED = 64 * 64;
    private static final double DEVICE_SPACING_SQUARED = 1.6 * 1.6;
    private static final NamespacedKey UTILITY_KEY = new NamespacedKey("laststand", "utility");
    private static final TextColor GOLD = TextColor.color(0xF5B942);
    private static final TextColor MUTED = TextColor.color(0x9AA4AD);

    /** One live device. Type-specific state lives here; the service owns the lifecycle. */
    private static final class Device {
        final UUID id = UUID.randomUUID();
        final UtilityType type;
        final UUID ownerId;
        final Location at;
        final float idleYaw;
        final ArmorStand anchor;
        final Set<UUID> viewers = new HashSet<>();
        ModelInstance model;
        int rounds;
        long nextShot;
        long armedAt;
        boolean armedAnnounced;
        boolean removed;

        Device(UtilityType type, UUID ownerId, Location at, ArmorStand anchor) {
            this.type = type;
            this.ownerId = ownerId;
            this.at = at;
            this.idleYaw = at.getYaw();
            this.anchor = anchor;
        }
    }

    private final Plugin plugin;
    private final Arena arena;
    private final ZombieSpawner zombies;
    private final ModelManager models;
    private final Predicate<Player> canDeploy;
    private final Predicate<Player> allyEligible;
    private final BooleanSupplier night;
    private final BiConsumer<Player, Component> notice;
    private UtilitySettings settings;
    private final List<Device> devices = new ArrayList<>();
    private final Map<UtilityType, Integer> active = new EnumMap<>(UtilityType.class);
    private BukkitTask task;
    private boolean warnedModel;

    public UtilityService(Plugin plugin, Arena arena, ZombieSpawner zombies, ModelManager models,
                          Predicate<Player> canDeploy, Predicate<Player> allyEligible,
                          BooleanSupplier night, BiConsumer<Player, Component> notice) {
        this.plugin = plugin;
        this.arena = arena;
        this.zombies = zombies;
        this.models = models;
        this.canDeploy = canDeploy;
        this.allyEligible = allyEligible;
        this.night = night;
        this.notice = notice;
        this.settings = UtilitySettings.load(plugin.getConfig());
        for (UtilityType type : UtilityType.values()) active.put(type, 0);
    }

    public boolean enabled(UtilityType type) {
        return settings.enabled(type);
    }

    /** Refreshes utility tuning after a config reload (#118). */
    public void reloadConfig(org.bukkit.configuration.file.FileConfiguration cfg) {
        this.settings = UtilitySettings.load(cfg);
    }

    public int active(UtilityType type) {
        return active.getOrDefault(type, 0);
    }

    public int maxActive(UtilityType type) {
        return settings.limits(type).maxActive();
    }

    /** Builds the single-use shop item. Its lore is descriptive only; deployment re-reads config. */
    public ItemStack item(UtilityType type, Material icon, String description, int price) {
        ItemStack item = new ItemStack(icon, 1);
        item.editMeta(meta -> {
            meta.displayName(Component.text(type.displayName(), GOLD)
                    .decoration(TextDecoration.ITALIC, false));
            meta.setMaxStackSize(1);
            meta.lore(lore(type, description, price));
            meta.getPersistentDataContainer().set(UTILITY_KEY, PersistentDataType.STRING, type.id());
            meta.getPersistentDataContainer().set(new NamespacedKey(plugin, "purchased"),
                    PersistentDataType.STRING, type.id());
        });
        return item;
    }

    private List<Component> lore(UtilityType type, String description, int price) {
        List<Component> lines = new ArrayList<>();
        lines.add(line(description, MUTED));
        lines.add(Component.empty());
        switch (type) {
            case SENTRY_GUN -> {
                lines.add(line("Automatic turret · one night", GOLD));
                lines.add(line(settings.sentry.rounds() + " rounds · " + trim(settings.sentry.range())
                        + "m range · " + trim(settings.sentry.fireIntervalTicks() / 20.0) + "s between shots", MUTED));
            }
            case TRIPMINE -> {
                lines.add(line("Single-use proximity blast · one night", GOLD));
                lines.add(line("Damage " + trim(settings.tripmine.damage()) + " · radius "
                        + trim(settings.tripmine.blastRadius()) + "m · trigger "
                        + trim(settings.tripmine.triggerRadius()) + "m", MUTED));
            }
            case FLOODLIGHT -> {
                lines.add(line("Area light · one night", GOLD));
                lines.add(line(trim(settings.floodlight.radius())
                        + "m radius · night vision for allies · slows and reveals zombies", MUTED));
            }
        }
        lines.add(Component.empty());
        lines.add(line("Right-click the ground to deploy", TextColor.color(0x8FD3FF)));
        lines.add(line("Price $" + price + " · Active " + active(type) + "/" + maxActive(type), MUTED));
        return lines;
    }

    private static Component line(String text, TextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    private static String trim(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001) return Long.toString(Math.round(value));
        return String.format(java.util.Locale.ROOT, "%.2f", value).replaceAll("0+$", "").replaceAll("\\.$", "");
    }

    /** @return the utility carried by this item, or null for every other item */
    public UtilityType type(ItemStack item) {
        if (item == null || item.isEmpty() || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        String id = meta.getPersistentDataContainer().get(UTILITY_KEY, PersistentDataType.STRING);
        return UtilityType.byId(id).orElse(null);
    }

    public void deploy(Player player, Block clicked, BlockFace face) {
        ItemStack held = player.getInventory().getItemInMainHand();
        UtilityType type = type(held);
        if (type == null) return;
        if (!canDeploy.test(player)) {
            notice.accept(player, Component.text("You can't deploy utilities right now", NamedTextColor.RED));
            return;
        }
        if (!clicked.getWorld().equals(arena.world())) return;
        if (face != BlockFace.UP) {
            refuse(player, "Place the " + type.displayName().toLowerCase() + " on top of a block");
            return;
        }
        Block anchorBlock = clicked.getRelative(BlockFace.UP);
        Block headroom = anchorBlock.getRelative(BlockFace.UP);
        BlockPos pos = Arena.pos(anchorBlock);
        boolean crowded = crowded(anchorBlock) || nearbyDevice(anchorBlock);
        UtilityRules.Placement placement = UtilityRules.placement(settings.limits(type), active(type),
                arena.rules(), pos,
                clicked.getType().isSolid() && !clicked.isLiquid(),
                anchorBlock.getType().isAir(), headroom.getType().isAir(), crowded);
        if (placement != UtilityRules.Placement.OK) {
            refuse(player, refusal(placement, type));
            return;
        }
        Location at = new Location(arena.world(), pos.x() + 0.5, pos.y(), pos.z() + 0.5,
                player.getLocation().getYaw(), 0f);
        if (!spawnDevice(player, type, at)) {
            refuse(player, "Could not place the " + type.displayName().toLowerCase());
            return;
        }
        consumeOne(player, held);
        UtilityVfx.deploy(arena.world(), at, type);
        notice.accept(player, Component.text(type.displayName() + " deployed (" + active(type) + "/"
                + maxActive(type) + ")", NamedTextColor.GREEN));
    }

    private static String refusal(UtilityRules.Placement placement, UtilityType type) {
        return switch (placement) {
            case DISABLED -> "Utilities of this type are disabled";
            case LIMIT_REACHED -> "Team limit reached for " + type.displayName();
            case OUTSIDE_ARENA -> "You can't deploy outside the arena";
            case TOO_HIGH -> "Height limit reached";
            case NO_BUILD_ZONE -> "This area must stay clear";
            case BLOCKED -> "Not enough clear space to deploy here";
            case OK -> "";
        };
    }

    private static void refuse(Player player, String message) {
        player.sendActionBar(Component.text(message, NamedTextColor.RED));
        player.playSound(player.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 0.7f, 1.2f);
    }

    private static void consumeOne(Player player, ItemStack held) {
        if (held.getAmount() <= 1) player.getInventory().setItemInMainHand(null);
        else {
            held.setAmount(held.getAmount() - 1);
            player.getInventory().setItemInMainHand(held);
        }
    }

    private boolean crowded(Block anchor) {
        BoundingBox box = new BoundingBox(anchor.getX() + 0.15, anchor.getY(), anchor.getZ() + 0.15,
                anchor.getX() + 0.85, anchor.getY() + 2.0, anchor.getZ() + 0.85);
        for (Entity entity : anchor.getWorld().getNearbyEntities(box)) {
            if (entity instanceof Player || entity instanceof Zombie || entity instanceof ArmorStand) return true;
        }
        return false;
    }

    private boolean nearbyDevice(Block anchor) {
        Location at = anchor.getLocation().add(0.5, 0, 0.5);
        for (Device d : devices) {
            if (!d.removed && d.at.getWorld().equals(at.getWorld())
                    && d.at.distanceSquared(at) < DEVICE_SPACING_SQUARED) return true;
        }
        return false;
    }

    private boolean spawnDevice(Player owner, UtilityType type, Location at) {
        ArmorStand anchor;
        try {
            anchor = at.getWorld().spawn(at, ArmorStand.class, stand -> {
                stand.setPersistent(false);
                stand.setGravity(false);
                stand.setInvulnerable(true);
                stand.setSilent(true);
                stand.setBasePlate(false);
                stand.setCanPickupItems(false);
                stand.setRemoveWhenFarAway(false);
                stand.addScoreboardTag("laststand_utility");
            });
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Could not spawn utility anchor: " + e.getMessage());
            return false;
        }
        if (anchor == null) return false;

        Device d = new Device(type, owner.getUniqueId(), at, anchor);
        long now = Bukkit.getCurrentTick();
        d.rounds = settings.sentry.rounds();
        d.nextShot = now;
        d.armedAt = now + settings.tripmine.armTicks();
        ModelInstance model = null;
        if (settings.models) {
            try {
                if (!models.isAvailable()) throw new IllegalStateException("model runtime unavailable");
                model = models.spawn(new ModelId("laststand", type.id()), at);
                model.setFacing(at.getYaw(), 0f);
                playLoop(d, model, "idle");
                for (Player viewer : at.getWorld().getPlayers()) {
                    if (viewer.getLocation().distanceSquared(at) <= VIEW_RANGE_SQUARED) {
                        model.spawnFor(viewer);
                        d.viewers.add(viewer.getUniqueId());
                    }
                }
            } catch (RuntimeException e) {
                if (model != null) model.close();
                model = null;
                if (!warnedModel) {
                    warnedModel = true;
                    plugin.getLogger().warning("[utilities] " + type.id()
                            + " model unavailable; using the vanilla fallback: " + e.getMessage());
                }
            }
        }
        d.model = model;
        if (model != null) {
            anchor.setMarker(true);
            anchor.setInvisible(true);
        } else {
            anchor.setArms(type != UtilityType.TRIPMINE);
            dress(anchor, type);
            scale(anchor, type == UtilityType.TRIPMINE ? 0.55 : 0.8);
        }
        anchor.customName(label(type, d, rowState(d)));
        anchor.setCustomNameVisible(true);

        devices.add(d);
        active.merge(type, 1, Integer::sum);
        startTask();
        return true;
    }

    private static void dress(ArmorStand stand, UtilityType type) {
        var gear = stand.getEquipment();
        if (gear == null) return;
        switch (type) {
            case SENTRY_GUN -> {
                gear.setHelmet(new ItemStack(Material.OBSERVER));
                gear.setItemInMainHand(new ItemStack(Material.IRON_INGOT));
            }
            case TRIPMINE -> gear.setHelmet(new ItemStack(Material.STONE_PRESSURE_PLATE));
            case FLOODLIGHT -> {
                gear.setHelmet(new ItemStack(Material.SEA_LANTERN));
                gear.setItemInMainHand(new ItemStack(Material.TORCH));
            }
        }
    }

    private static void scale(ArmorStand stand, double scale) {
        var attr = stand.getAttribute(Attribute.SCALE);
        if (attr != null) attr.setBaseValue(scale);
    }

    /** Model-only animation helpers: the fallback anchor simply stays still. */
    private void playLoop(Device d, ModelInstance model, String animation) {
        if (models.registry().definition(model.id())
                .map(def -> def.animations().contains(animation)).orElse(false)) {
            model.playAnimation(animation);
        }
    }

    private void playOnce(Device d, String animation) {
        if (d.model == null) return;
        if (!models.registry().definition(d.model.id())
                .map(def -> def.animations().contains(animation)).orElse(false)) return;
        d.model.playAnimationOnce(animation);
    }

    private enum RowState { READY, ARMING, EMPTY }

    private RowState rowState(Device d) {
        if (d.type == UtilityType.SENTRY_GUN) return d.rounds <= 0 ? RowState.EMPTY : RowState.READY;
        if (d.type == UtilityType.TRIPMINE && Bukkit.getCurrentTick() < d.armedAt) return RowState.ARMING;
        return RowState.READY;
    }

    private Component label(UtilityType type, Device d, RowState state) {
        String text;
        TextColor color = GOLD;
        switch (type) {
            case SENTRY_GUN -> text = "Sentry Gun " + d.rounds + "/" + settings.sentry.rounds();
            case TRIPMINE -> {
                text = state == RowState.ARMING ? "Tripmine (arming)" : "Tripmine (armed)";
                color = state == RowState.ARMING ? MUTED : TextColor.color(0xFF6A5E);
            }
            case FLOODLIGHT -> {
                text = "Floodlight";
                color = TextColor.color(0xFFE79A);
            }
            default -> text = type.displayName();
        }
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    private void updateLabel(Device d) {
        if (d.anchor.isValid()) d.anchor.customName(label(d.type, d, rowState(d)));
    }

    // ---- input hooks ----

    public void playerJoined(Player player) {
        for (Device d : devices) d.viewers.remove(player.getUniqueId());
    }

    public void playerQuit(Player player) {
        for (Device d : devices) d.viewers.remove(player.getUniqueId());
    }

    // ---- ticking ----

    private void startTask() {
        if (task != null) return;
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    private void tick() {
        long now = Bukkit.getCurrentTick();
        boolean activeNight = night.getAsBoolean();
        List<Device> remove = new ArrayList<>();
        for (Device d : devices) {
            if (d.removed) continue;
            if (!d.anchor.isValid() || d.anchor.isDead()) {
                remove.add(d);
                continue;
            }
            if (now % 20 == 0) refreshViewers(d);
            switch (d.type) {
                case SENTRY_GUN -> tickSentry(d, now, activeNight, remove);
                case TRIPMINE -> tickTripmine(d, now, activeNight, remove);
                case FLOODLIGHT -> tickFloodlight(d, now);
            }
        }
        for (Device d : remove) remove(d, true);
        if (devices.isEmpty() && task != null) {
            task.cancel();
            task = null;
        }
    }

    private void refreshViewers(Device d) {
        if (d.model == null) return;
        for (Player viewer : d.at.getWorld().getPlayers()) {
            if (viewer.getLocation().distanceSquared(d.at) <= VIEW_RANGE_SQUARED
                    && d.viewers.add(viewer.getUniqueId())) {
                d.model.spawnFor(viewer);
            }
        }
    }

    private void tickSentry(Device d, long now, boolean activeNight, List<Device> remove) {
        if (!activeNight || d.rounds <= 0 || now < d.nextShot) return;
        Location eye = d.at.clone().add(0, 1.05, 0);
        Zombie target = sentryTarget(eye);
        if (target == null) {
            if (d.model != null) d.model.setFacing(d.idleYaw, 0f);
            return;
        }
        Location aim = target.getEyeLocation();
        Vector direction = aim.toVector().subtract(eye.toVector());
        if (direction.lengthSquared() < 0.01) return;
        direction.normalize();
        if (d.model != null) {
            Location facing = eye.clone().setDirection(direction);
            d.model.setFacing(facing.getYaw(), facing.getPitch());
        }
        Location muzzle = eye.clone().add(direction.clone().multiply(0.45));
        Player owner = Bukkit.getPlayer(d.ownerId);
        if (owner != null && owner.isOnline()) target.damage(settings.sentry.damage(), owner);
        else target.damage(settings.sentry.damage());
        UtilityVfx.sentryShot(d.at.getWorld(), muzzle, aim);
        playOnce(d, "fire");
        if (d.model != null) {
            ModelInstance fired = d.model;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!fired.isClosed()) playLoop(d, fired, "idle");
            }, 5L);
        }
        d.rounds--;
        d.nextShot = now + settings.sentry.fireIntervalTicks();
        updateLabel(d);
        if (d.rounds <= 0) remove.add(d);
    }

    private Zombie sentryTarget(Location eye) {
        World world = arena.world();
        double range = settings.sentry.range();
        double best = range * range;
        Zombie found = null;
        for (Zombie zombie : List.copyOf(zombies.alive())) {
            if (!zombies.isTargetable(zombie) || !zombie.getWorld().equals(world)) continue;
            Location aim = zombie.getEyeLocation();
            double distance = aim.distanceSquared(eye);
            if (distance > best) continue;
            Vector dir = aim.toVector().subtract(eye.toVector());
            double length = dir.length();
            if (length < 0.05) continue;
            RayTraceResult block = world.rayTraceBlocks(eye, dir.multiply(1.0 / length), length,
                    FluidCollisionMode.NEVER, true);
            if (block != null && block.getHitPosition().distance(eye.toVector()) < length - 0.15) continue;
            found = zombie;
            best = distance;
        }
        return found;
    }

    private void tickTripmine(Device d, long now, boolean activeNight, List<Device> remove) {
        if (now < d.armedAt) return;
        if (!d.armedAnnounced) {
            d.armedAnnounced = true;
            UtilityVfx.armed(arena.world(), d.at);
            updateLabel(d);
        } else if (now % 20 == 0) {
            arena.world().spawnParticle(org.bukkit.Particle.DUST, d.at.clone().add(0, 0.22, 0), 3,
                    0.12, 0.02, 0.12, 0, new org.bukkit.Particle.DustOptions(org.bukkit.Color.fromRGB(255, 55, 45), 0.7f));
        }
        if (!activeNight) return;
        Location centre = d.at.clone().add(0, 0.35, 0);
        double trigger = settings.tripmine.triggerRadius();
        boolean triggered = false;
        for (Zombie zombie : List.copyOf(zombies.alive())) {
            if (!zombies.isTargetable(zombie) || !zombie.getWorld().equals(centre.getWorld())) continue;
            Location z = zombie.getLocation().add(0, Math.min(0.9, zombie.getHeight() * 0.5), 0);
            if (UtilityRules.within(z.getX() - centre.getX(), z.getY() - centre.getY(),
                    z.getZ() - centre.getZ(), trigger)) {
                triggered = true;
                break;
            }
        }
        if (!triggered) return;

        double blast = settings.tripmine.blastRadius();
        Player owner = Bukkit.getPlayer(d.ownerId);
        for (Zombie zombie : List.copyOf(zombies.alive())) {
            if (!zombies.isTargetable(zombie) || !zombie.getWorld().equals(centre.getWorld())) continue;
            Location z = zombie.getLocation().add(0, 0.5, 0);
            double distance = z.distance(centre);
            double damage = UtilityRules.areaDamage(settings.tripmine.damage(), distance, blast,
                    settings.tripmine.edgeDamage());
            if (damage <= 0) continue;
            Vector away = z.toVector().subtract(centre.toVector());
            if (away.lengthSquared() > 0.0001) {
                away.normalize().setY(Math.max(0.18, away.getY() * 0.4));
                zombie.setVelocity(zombie.getVelocity().add(away.multiply(settings.tripmine.knockback())));
            }
            zombies.noteDamageCause(zombie, ZombieSpawner.CAUSE_EXPLODE);
            if (owner != null && owner.isOnline()) zombie.damage(damage, owner);
            else zombie.damage(damage);
        }
        UtilityVfx.tripBlast(arena.world(), d.at, blast);
        remove.add(d);
    }

    private void tickFloodlight(Device d, long now) {
        if (now % 20 != 0) return;
        Location lamp = d.at.clone().add(0, 1.65, 0);
        if ((now / 20) % 2 == 0) UtilityVfx.floodPulse(arena.world(), lamp, (int) (now / 20));
        double radius = settings.floodlight.radius();
        for (Player player : arena.world().getPlayers()) {
            if (!allyEligible.test(player)) continue;
            if (player.getLocation().distanceSquared(d.at) > radius * radius) continue;
            player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 70, 0,
                    true, false, false));
        }
        if (!night.getAsBoolean()) return;
        for (Zombie zombie : List.copyOf(zombies.alive())) {
            if (!zombies.isTargetable(zombie) || !zombie.getWorld().equals(arena.world())) continue;
            if (zombie.getLocation().distanceSquared(d.at) > radius * radius) continue;
            zombie.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 35, 0, true, false, false));
            zombie.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 35,
                    settings.floodlight.slowAmplifier(), true, false, false));
        }
    }

    private void remove(Device d, boolean fx) {
        if (d.removed) return;
        d.removed = true;
        devices.remove(d);
        active.merge(d.type, -1, Integer::sum);
        if (d.model != null) d.model.close();
        if (d.anchor.isValid()) {
            Location at = d.anchor.getLocation();
            d.anchor.remove();
            if (fx) UtilityVfx.remove(at.getWorld(), at, d.type);
        }
    }

    /** Removes every deployed utility immediately. Safe when nothing is deployed. */
    public void clear() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (Device d : List.copyOf(devices)) remove(d, false);
        devices.clear();
        for (UtilityType type : UtilityType.values()) active.put(type, 0);
    }
}
