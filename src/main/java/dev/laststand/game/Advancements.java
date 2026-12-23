package dev.laststand.game;

import dev.laststand.core.Advancement;
import dev.laststand.core.AdvancementTracker;
import dev.laststand.core.Criterion;
import dev.laststand.store.ProfileStore;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

/**
 * Feeds criteria from the match and presents unlocks. Progress is lifetime and per player;
 * presentation is a title plus toast sounds until real toast packets exist (#22).
 */
final class Advancements {
    private final ProfileStore store;
    private final boolean enabled;
    private final Map<UUID, AdvancementTracker.Progress> cache = new HashMap<>();

    Advancements(ProfileStore store, boolean enabled) {
        this.store = store;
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
        player.openInventory(new AdvancementMenu(progress(player.getUniqueId())).getInventory());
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

    private static void present(Player player, Advancement advancement) {
        player.showTitle(Title.title(Component.text("Advancement made!", NamedTextColor.GOLD),
                Component.text(advancement.title())));
        player.playSound(player.getLocation(), Sound.UI_TOAST_IN, 1f, 1f);
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.2f);
    }
}
