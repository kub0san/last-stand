package dev.laststand.core;

/** World-time values for the sunset/sunrise fades. No Bukkit types. */
public final class SkyTime {
    private SkyTime() {}

    public static final int DAY = 1000;
    public static final int NIGHT = 18000;
    /** Sunset ends here, then the world jumps to {@link #NIGHT}. */
    public static final int DUSK_END = 12000;
    /** Sunrise ends here, then the world is set back to {@link #DAY}. */
    public static final int SUNRISE_END = 23400;

    /** World time at {@code tick} of a {@code ticks}-long fade, clamped to the endpoints. */
    public static int at(int tick, int ticks, int from, int to) {
        if (ticks <= 0) return to;
        return from + (to - from) * Math.clamp(tick, 0, ticks) / ticks;
    }

    /** Applies a map's sky-time offset, wrapping into 0..23999. */
    public static int offset(int time, int offset) {
        return Math.floorMod(time + offset, 24000);
    }
}
