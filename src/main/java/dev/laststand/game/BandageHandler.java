package dev.laststand.game;

import dev.laststand.core.BandageRules;
import dev.laststand.core.PerkRules;
import dev.laststand.model.ModelId;
import dev.laststand.model.ModelInstance;
import dev.laststand.model.ModelManager;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Manages the bandage application channel (self or nearby teammate), BetterModel wrap animation,
 * audio/particle feedback, and safe item consumption on completion. Main thread only.
 */
public final class BandageHandler implements Listener {
    public static final NamespacedKey PURCHASED_KEY = new NamespacedKey("laststand", "purchased");
    public static final Key ITEM_MODEL = Key.key("laststand", "bandage");
    public static final ModelId WRAP_MODEL_ID = new ModelId("laststand", "bandage_wrap");
    private static final String WRAP_ANIMATION = "wrap";
    private static final int VIEW_RANGE_SQUARED = 48 * 48;
    private static final int TICK_STEP = 2;

    private final Plugin plugin;
    private final Game game;
    private final ModelManager models;
    private final Predicate<Player> isEligibleUser;
    private final Predicate<Player> isDowned;
    private final ToDoubleFunction<Player> healBonus;
    private final Map<UUID, Channel> active = new HashMap<>();
    private BukkitTask ticker;
    private boolean modelWarned;

    public BandageHandler(
            Plugin plugin,
            Game game,
            ModelManager models,
            Predicate<Player> isEligibleUser,
            Predicate<Player> isDowned,
            ToDoubleFunction<Player> healBonus) {
        this.plugin = plugin;
        this.game = game;
        this.models = models;
        this.isEligibleUser = isEligibleUser;
        this.isDowned = isDowned;
        this.healBonus = healBonus;
    }

    public static boolean isBandage(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return false;
        String id = item.getItemMeta().getPersistentDataContainer()
                .get(PURCHASED_KEY, PersistentDataType.STRING);
        return BandageRules.ITEM_ID.equals(id);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        Player user = event.getPlayer();
        if (!isBandage(event.getItem())) return;
        event.setCancelled(true);
        start(user, user);
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof Player target)) return;
        Player user = event.getPlayer();
        if (!isBandage(user.getInventory().getItemInMainHand())) return;
        event.setCancelled(true);
        // Sneaking forces self-heal when a teammate is standing in front of you.
        start(user, user.isSneaking() ? user : target);
    }

    @EventHandler
    public void onHeldChange(PlayerItemHeldEvent event) {
        cancel(event.getPlayer().getUniqueId(), true);
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        if (isBandage(event.getItemDrop().getItemStack())) {
            cancel(event.getPlayer().getUniqueId(), true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        cancel(id, false);
        active.entrySet().removeIf(entry -> {
            if (entry.getValue().targetId.equals(id)) {
                cleanupChannel(entry.getValue(), false);
                return true;
            }
            return false;
        });
    }

    /** Stops all active bandage channels (call on match end / plugin disable). */
    public void clearAll() {
        for (Channel channel : active.values()) {
            cleanupChannel(channel, false);
        }
        active.clear();
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
    }

    private void start(Player user, Player target) {
        if (!isEligibleUser.test(user) || isDowned.test(user)) return;
        if (active.containsKey(user.getUniqueId())) return;
        if (user != target && (isDowned.test(target) || !isEligibleUser.test(target))) {
            user.sendActionBar(Component.text("Hold still to revive downed teammates.", NamedTextColor.YELLOW));
            return;
        }
        double maxHp = maxHealth(target);
        if (!BandageRules.needsHeal(target.getHealth(), maxHp)) {
            user.sendActionBar(Component.text(
                    target == user ? "Already at full health" : target.getName() + " is at full health",
                    NamedTextColor.GRAY));
            return;
        }
        if (target != user && !user.getWorld().equals(target.getWorld())) return;
        if (target != user && user.getLocation().distanceSquared(target.getLocation())
                > BandageRules.TEAMMATE_RANGE * BandageRules.TEAMMATE_RANGE) {
            user.sendActionBar(Component.text("Move closer to bandage " + target.getName(), NamedTextColor.RED));
            return;
        }

        int slot = user.getInventory().getHeldItemSlot();
        ModelInstance model = spawnWrapModel(target);
        Channel channel = new Channel(user.getUniqueId(), target.getUniqueId(), slot, model);
        active.put(user.getUniqueId(), channel);
        target.getWorld().playSound(target.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.7f, 1.3f);
        notify(user, Component.text(BandageRules.progressBar(0), NamedTextColor.GREEN));
        ensureTicker();
    }

    private void ensureTicker() {
        if (ticker != null) return;
        ticker = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickAll, 1L, TICK_STEP);
    }

    private void tickAll() {
        Iterator<Channel> it = active.values().iterator();
        while (it.hasNext()) {
            Channel channel = it.next();
            Player user = plugin.getServer().getPlayer(channel.userId);
            Player target = plugin.getServer().getPlayer(channel.targetId);
            if (!isChannelValid(user, target, channel)) {
                cleanupChannel(channel, user != null && user.isOnline());
                it.remove();
                continue;
            }

            channel.elapsedTicks += TICK_STEP;
            if (channel.model != null) channel.model.moveTo(modelLocation(target));

            if (channel.elapsedTicks % 10 == 0 && channel.elapsedTicks < BandageRules.USE_TICKS) {
                target.getWorld().playSound(target.getLocation(), Sound.BLOCK_WOOL_PLACE, 0.5f, 1.25f);
            }
            notify(user, Component.text(
                    BandageRules.progressBar(channel.elapsedTicks), NamedTextColor.GREEN));

            if (channel.elapsedTicks >= BandageRules.USE_TICKS) {
                finish(user, target, channel);
                it.remove();
            }
        }
        if (active.isEmpty() && ticker != null) {
            ticker.cancel();
            ticker = null;
        }
    }

    private boolean isChannelValid(Player user, Player target, Channel channel) {
        if (user == null || !user.isOnline() || target == null || !target.isOnline()) return false;
        if (!isEligibleUser.test(user) || isDowned.test(user) || isDowned.test(target)) return false;
        if (!isEligibleUser.test(target)) return false;
        if (user.getInventory().getHeldItemSlot() != channel.slot) return false;
        if (!isBandage(user.getInventory().getItem(channel.slot))) return false;
        if (user != target) {
            if (!user.getWorld().equals(target.getWorld())) return false;
            double maxSq = BandageRules.TEAMMATE_RANGE * BandageRules.TEAMMATE_RANGE;
            if (user.getLocation().distanceSquared(target.getLocation()) > maxSq) return false;
        }
        return true;
    }

    private void finish(Player user, Player target, Channel channel) {
        double maxHp = maxHealth(target);
        double heal = PerkRules.bandageHeal(BandageRules.healAmount(target.getHealth(), maxHp),
                healBonus.applyAsDouble(user), maxHp - target.getHealth());
        if (heal <= 0.0) {
            cleanupChannel(channel, true);
            return;
        }

        // Consume exactly one bandage only on successful heal.
        ItemStack stack = user.getInventory().getItem(channel.slot);
        if (stack != null && stack.getAmount() > 0) {
            stack.setAmount(stack.getAmount() - 1);
            if (stack.getAmount() <= 0) user.getInventory().setItem(channel.slot, null);
        }

        target.setHealth(Math.min(maxHp, target.getHealth() + heal));
        Location effectLoc = target.getLocation().add(0.0, 1.1, 0.0);
        target.getWorld().spawnParticle(Particle.HEART, effectLoc, 4, 0.25, 0.2, 0.25, 0.0);
        target.getWorld().playSound(effectLoc, Sound.BLOCK_WOOL_BREAK, 0.6f, 1.35f);
        target.getWorld().playSound(effectLoc, Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.4f, 1.5f);

        String healed = String.format("+%.1f HP", heal);
        notify(user, Component.text(
                target == user ? "Bandaged (" + healed + ")" : "Bandaged " + target.getName() + " (" + healed + ")",
                NamedTextColor.GREEN));
        if (target != user) {
            notify(target, Component.text(user.getName() + " bandaged you (" + healed + ")", NamedTextColor.GREEN));
        }

        cleanupChannel(channel, false);
    }

    private void notify(Player player, Component message) {
        game.notify(player, message);
    }

    private void cancel(UUID userId, boolean notify) {
        Channel channel = active.remove(userId);
        if (channel != null) cleanupChannel(channel, notify);
    }

    private void cleanupChannel(Channel channel, boolean notify) {
        if (channel.model != null) {
            channel.model.stopAnimation(WRAP_ANIMATION);
            channel.model.close();
        }
        if (notify) {
            Player user = plugin.getServer().getPlayer(channel.userId);
            if (user != null && user.isOnline()) {
                notify(user, Component.text("Bandaging cancelled", NamedTextColor.RED));
            }
        }
    }

    private ModelInstance spawnWrapModel(Player target) {
        if (models == null || !models.isAvailable()) return null;
        ModelInstance model = null;
        try {
            model = models.spawn(WRAP_MODEL_ID, modelLocation(target));
            model.playAnimationOnce(WRAP_ANIMATION);
            // Standalone models are invisible until spawned for each nearby viewer.
            Location at = modelLocation(target);
            for (Player viewer : target.getWorld().getPlayers()) {
                if (viewer.getLocation().distanceSquared(at) <= VIEW_RANGE_SQUARED) model.spawnFor(viewer);
            }
            return model;
        } catch (RuntimeException e) {
            if (model != null) model.close();
            if (!modelWarned) {
                modelWarned = true;
                plugin.getLogger().warning("[models] bandage wrap failed, using particles only: " + e);
            }
            return null;
        }
    }

    private static Location modelLocation(Player target) {
        Location loc = target.getLocation().clone();
        loc.setY(loc.getY() + 0.95);
        return loc;
    }

    private static double maxHealth(Player player) {
        AttributeInstance attr = player.getAttribute(Attribute.MAX_HEALTH);
        return attr != null ? attr.getValue() : 20.0;
    }

    private static final class Channel {
        final UUID userId;
        final UUID targetId;
        final int slot;
        final ModelInstance model;
        int elapsedTicks;

        Channel(UUID userId, UUID targetId, int slot, ModelInstance model) {
            this.userId = userId;
            this.targetId = targetId;
            this.slot = slot;
            this.model = model;
        }
    }
}
