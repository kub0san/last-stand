package dev.laststand.game;

import dev.laststand.core.Advancement;
import dev.laststand.core.AdvancementTracker;
import dev.laststand.core.Criterion;
import dev.laststand.packet.outbound.AdvancementPacketSender;
import dev.laststand.store.ProfileStore;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.entity.Player;

/**
 * Feeds criteria from the match and presents unlocks. Progress is lifetime and per player;
 * presentation uses synthetic, client-only {@code laststand:} advancements so unlocks show a
 * genuine Minecraft toast and light up one persistent tab in the vanilla advancements screen
 * (see {@code AdvancementPacketSender}).
 */
final class Advancements {
    private final ProfileStore store;
    private final AdvancementPacketSender sender;
    private final boolean enabled;
    private final Map<UUID, AdvancementTracker.Progress> cache = new HashMap<>();

    Advancements(ProfileStore store, AdvancementPacketSender sender, boolean enabled) {
        this.store = store;
        this.sender = sender;
        this.enabled = enabled;
    }

    void record(Player player, Criterion criterion, int amount) {
        if (!enabled || criterion == null || amount <= 0) return;
        UUID id = player.getUniqueId();
        AdvancementTracker.Progress before = progress(id);
        AdvancementTracker.Progress after = AdvancementTracker.record(before, criterion, amount);
        if (after.equals(before)) return;
        cache.put(id, after);
        List<Advancement> unlocked = AdvancementTracker.newlyUnlocked(before, after);
        if (unlocked.isEmpty()) return;
        store.save(id, after); // an unlock is saved the moment it is earned, not at match end
        unlocked.forEach(advancement -> present(player, advancement));
    }

    void recordAll(Iterable<Player> players, Criterion criterion, int amount) {
        players.forEach(player -> record(player, criterion, amount));
    }

    void open(Player player) {
        if (!enabled) {
            player.sendMessage(Component.text("Advancements are disabled", NamedTextColor.RED));
            return;
        }
        player.sendMessage(Component.text("Tip: press L to view your Last Stand advancements tab.", NamedTextColor.GRAY));
        player.openInventory(new AdvancementMenu(progress(player.getUniqueId())).getInventory());
    }

    /** Populates the native advancements tab with lifetime progress (or clears it when disabled). */
    void sync(Player player) {
        if (!enabled) {
            sender.cleanup(player);
            return;
        }
        sender.sync(player, progress(player.getUniqueId()));
    }

    void forget(UUID playerId) {
        sender.forget(playerId);
    }

    /** Persists counters that have not unlocked anything yet. */
    void save(Player player) {
        AdvancementTracker.Progress progress = cache.get(player.getUniqueId());
        if (progress != null) store.save(player.getUniqueId(), progress);
    }

    void saveAll() {
        cache.forEach(store::save);
    }

    private AdvancementTracker.Progress progress(UUID id) {
        return cache.computeIfAbsent(id, store::load);
    }

    private void present(Player player, Advancement advancement) {
        sender.award(player, advancement);
    }
}
