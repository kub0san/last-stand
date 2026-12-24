package dev.laststand.core;

/** Pure math behind the weapon presentation: model stages, meters and easing. */
public final class WeaponVisuals {
    /** Lamp stages on the weapon models: 0 (empty) to STAGES (full). */
    public static final int STAGES = 4;

    private WeaponVisuals() {}

    /** Segments to light; any non-zero value lights at least one. */
    public static int filled(int value, int max, int segments) {
        if (value <= 0 || segments <= 0) return 0;
        if (max <= 0 || value >= max) return segments;
        return (int) Math.ceil((double) value * segments / max);
    }

    public static int stage(int value, int max) {
        return filled(value, max, STAGES);
    }

    public static String meter(int value, int max, int segments, char on, char off) {
        int lit = filled(value, max, segments);
        return String.valueOf(on).repeat(lit) + String.valueOf(off).repeat(Math.max(0, segments - lit));
    }

    /** Cubic ease-out: fast start, soft landing. Clamped to 0..1. */
    public static double easeOut(double t) {
        double left = 1 - Math.clamp(t, 0, 1);
        return 1 - left * left * left;
    }
}
