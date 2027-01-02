package dev.laststand.game;

import dev.laststand.arena.Arena;
import dev.laststand.core.AmbientRules;
import dev.laststand.core.BlockPos;
import dev.laststand.map.MapEnvironment;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

/**
 * Proximity-aware per-map ambient sounds (issue #50). Runs every few seconds while a
 * match is running; each player in the map world hears a random ambient key when within
 * {@code ambient-range} of an emit point — the declared object locations, or the bounds
 * center when the map has no objects. Per-player {@code playSound} keeps packet cost
 * proportional to listeners near the ambience, per the issue's proximity note.
 */
final class AmbientSoundTask extends BukkitRunnable {
    private static final float VOLUME = 0.45f;

    private final Game game;
    private final Random random = new Random();

    AmbientSoundTask(Game game) { this.game = game; }

    @Override
    public void run() {
        if (!game.matchRunning()) return;
        Arena arena = game.arena();
        if (arena == null) return;
        MapEnvironment env = arena.definition().environment();
        if (env.ambientSounds().isEmpty()) return;
        List<BlockPos> emitPoints = new ArrayList<>();
        for (var obj : arena.definition().objects()) emitPoints.add(obj.at());
        if (emitPoints.isEmpty()) {
            var b = arena.definition().bounds();
            emitPoints.add(new BlockPos((b.min().x() + b.max().x()) / 2,
                    (b.min().y() + b.max().y()) / 2, (b.min().z() + b.max().z()) / 2));
        }
        for (Player p : arena.world().getPlayers()) {
            BlockPos at = new BlockPos(p.getLocation().getBlockX(),
                    p.getLocation().getBlockY(), p.getLocation().getBlockZ());
            String key = AmbientRules.pick(env.ambientSounds(), emitPoints, env.ambientRange(),
                    at, random);
            if (key == null) continue;
            Location loc = p.getLocation();
            p.playSound(loc, key, VOLUME, 0.9f + random.nextFloat() * 0.2f);
        }
    }
}
