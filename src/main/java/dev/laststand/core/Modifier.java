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

    /** 25% chance on eligible rounds; guaranteed on boss rounds (every 5th night, matching
     *  AssaultPlan's boss schedule for any configured match.nights); never the same twice in a row. */
    public static Modifier roll(int night, int fromNight, Modifier previous, Random random) {
        if (night < fromNight) return NONE;
        boolean guaranteed = night % 5 == 0;
        if (!guaranteed && random.nextDouble() >= 0.25) return NONE;
        List<Modifier> choices = Arrays.stream(values())
                .filter(m -> m != NONE && m != previous).toList();
        if (choices.isEmpty()) return NONE;
        return choices.get(random.nextInt(choices.size()));
    }
    // Wave-balance transforms live only in AssaultPlan.groups; the old Modifier.apply(Wave)
    // duplicate drifted from the production planner and was removed (#206).
}
