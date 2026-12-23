package dev.laststand.core;

import java.util.function.IntPredicate;

/** Pure timing and placement rules for a zombie emerging from the ground. */
public final class SpawnAnimation {
    /** Returned by {@link #ground} when no safe standing spot exists. */
    public static final int NO_GROUND = Integer.MIN_VALUE;

    private SpawnAnimation() {}

    /** Y offset from the surface: -depth at the start, 0 at (and after) the last tick. */
    public static double offsetY(int elapsed, int ticks, double depth) {
        if (ticks <= 0) return 0;
        int e = Math.clamp(elapsed, 0, ticks);
        return -depth * (1 - (double) e / ticks);
    }

    /** True from the first quarter on: the floor hides the lower body, so show the upper one early. */
    public static boolean revealed(int elapsed, int ticks) {
        return ticks > 0 && elapsed * 4 >= ticks;
    }

    /** How far to bury a mob of this height, given the room below the surface. */
    public static double depth(double height, double room) {
        return Math.clamp(Math.min(height, 2.5), 0, Math.max(0, room));
    }

    /**
     * Feet Y nearest to startY where the whole body fits: solid support at y-1 and
     * headroom clear blocks above. Tries startY and maxRise above first, then maxDrop below.
     *
     * @return the feet Y, or {@link #NO_GROUND}
     */
    public static int ground(int startY, int maxDrop, int maxRise, int headroom,
                             IntPredicate solid, IntPredicate clear) {
        for (int y = startY; y <= startY + maxRise; y++) {
            if (standable(y, headroom, solid, clear)) return y;
        }
        for (int y = startY - 1; y >= startY - maxDrop; y--) {
            if (standable(y, headroom, solid, clear)) return y;
        }
        return NO_GROUND;
    }

    private static boolean standable(int y, int headroom, IntPredicate solid, IntPredicate clear) {
        if (!solid.test(y - 1)) return false;
        for (int i = 0; i < headroom; i++) if (!clear.test(y + i)) return false;
        return true;
    }
}
