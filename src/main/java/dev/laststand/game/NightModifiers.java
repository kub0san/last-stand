package dev.laststand.game;

import dev.laststand.core.Modifier;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.plugin.Plugin;

/**
 * Owns the currently active night modifier and the roll/announce rules around it (issue #150).
 *
 * <p>The dawn roll deliberately uses a fresh {@link Random} (matching the original
 * {@code Game.startDay} behaviour), while the debug roll reuses the match's shared RNG. Main
 * thread only.</p>
 */
final class NightModifiers {
    private final Plugin plugin;
    private final Map<UUID, Participant> players;
    private Modifier current = Modifier.NONE;

    NightModifiers(Plugin plugin, Map<UUID, Participant> players) {
        this.plugin = plugin;
        this.players = players;
    }

    Modifier current() { return current; }

    void set(Modifier modifier) { this.current = modifier == null ? Modifier.NONE : modifier; }

    void reset() { current = Modifier.NONE; }

    boolean isFog() { return current == Modifier.FOG; }

    /** The HUD title, or an empty string when no modifier is active. */
    String titleOrEmpty() {
        return current == Modifier.NONE ? "" : current.title;
    }

    boolean enabled() {
        return plugin.getConfig().getBoolean("modifiers.enabled", true);
    }

    /** Rolls the coming night's modifier at sunrise; a disabled config resets it to none. */
    void rollAtDawn(int night) {
        var cfg = plugin.getConfig();
        current = enabled()
                ? Modifier.roll(night, cfg.getInt("modifiers.from-night", 3), current, new Random())
                : Modifier.NONE;
    }

    /** Debug/test roll that reuses the match's shared random source. */
    Modifier rollForDebug(int night, Random random) {
        var cfg = plugin.getConfig();
        current = Modifier.roll(night, cfg.getInt("modifiers.from-night", 3), current, random);
        return current;
    }

    /** Announces tonight's modifier to every participant; silent when none is active. */
    void warn() {
        if (current == Modifier.NONE) return;
        Component message = Component.text("Tonight: " + current.title + ". " + current.warning);
        players.values().forEach(p -> p.player.sendMessage(message));
    }
}
