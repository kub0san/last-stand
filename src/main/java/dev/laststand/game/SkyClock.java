package dev.laststand.game;

import dev.laststand.arena.Arena;
import dev.laststand.core.SkyTime;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Owns the arena world clock: the map environment offset, instant time sets and the smooth
 * sunset/sunrise fade task. Extracted from {@code Game} (issue #150). Main thread only.
 */
final class SkyClock {

    private final Plugin plugin;
    private final Arena arena;
    private int offset;
    private BukkitTask fadeTask;

    SkyClock(Plugin plugin, Arena arena) {
        this.plugin = plugin;
        this.arena = arena;
    }

    /** Applies the active map's environment time offset. */
    void setOffset(int offset) {
        this.offset = offset;
    }

    /** Sets the world clock, shifted by the active map's environment time offset. */
    void setTime(int ticks) {
        arena.world().setTime(SkyTime.offset(ticks, offset));
    }

    /** Fades the world clock from one time to another, then runs the completion step. */
    void fade(int from, int to, int ticks, Runnable done) {
        cancelFade();
        int[] elapsed = {0};
        fadeTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            elapsed[0]++;
            setTime(SkyTime.at(elapsed[0], ticks, from, to));
            if (elapsed[0] >= ticks) {
                fadeTask.cancel();
                fadeTask = null;
                done.run();
            }
        }, 1, 1);
    }

    /** Cancels a running fade, if any. */
    void cancelFade() {
        if (fadeTask != null) {
            fadeTask.cancel();
            fadeTask = null;
        }
    }
}
