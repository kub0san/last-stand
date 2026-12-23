package dev.laststand.core;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** A twist on one night, announced at the dawn before it. */
public enum Modifier {
    NONE("", ""),
    FOG("Thick Fog", "You will barely see past your own walls"),
    SWARM("Swarm", "Many more zombies, but weaker"),
    CLIMBERS("Climber Night", "Walls will not be enough");

    public final String title;
    public final String warning;

    Modifier(String title, String warning) {
        this.title = title;
        this.warning = warning;
    }

    /** Nothing early or on boss nights; otherwise never the same one twice in a row. */
    public static Modifier roll(int night, int fromNight, Modifier previous, Random random) {
        if (night < fromNight || night % 5 == 0) return NONE;
        List<Modifier> choices = Arrays.stream(values()).filter(m -> m != NONE && m != previous).toList();
        return choices.get(random.nextInt(choices.size()));
    }

    public Wave apply(Wave w) {
        return switch (this) {
            case SWARM -> new Wave((int) Math.round(w.walkers() * 1.6), w.climbers(),
                    (int) Math.round(w.runners() * 1.6), w.bombers(), w.bosses(), w.healthMultiplier() * 0.6);
            case CLIMBERS -> {
                int moved = w.walkers() / 2;
                yield new Wave(w.walkers() - moved, w.climbers() + moved, w.runners(), w.bombers(),
                        w.bosses(), w.healthMultiplier());
            }
            case NONE, FOG -> w;
        };
    }
}
