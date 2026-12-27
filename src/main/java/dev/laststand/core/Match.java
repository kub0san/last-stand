package dev.laststand.core;

/** The match state machine. Driven once per second; no Bukkit types. */
public final class Match {
    public enum Phase { LOBBY, DAY, NIGHT, RESULTS }
    public enum Outcome { VICTORY, DEFEAT }
    public enum Event { NONE, NIGHT_STARTED, DAY_STARTED, WON, LOST }

    private final int nights, daySeconds;
    private int shopMax;
    private final int originalShopMax;
    private final int nightBase, nightGrowth, nightMax;
    private Phase phase = Phase.LOBBY;
    private Outcome outcome;
    private int night, dayLeft, nightLeft, shop;

    public Match(int nights, int daySeconds, int shopMax,
                 int nightBase, int nightGrowth, int nightMax) {
        this.nights = nights;
        this.daySeconds = daySeconds;
        this.shopMax = shopMax;
        this.originalShopMax = shopMax;
        this.nightBase = nightBase;
        this.nightGrowth = nightGrowth;
        this.nightMax = nightMax;
    }

    /** Night length grows every night, capped: fast in night 1, several minutes by the last ones. */
    public int nightSeconds(int night) {
        return Math.min(nightMax, nightBase + nightGrowth * (night - 1));
    }

    public void start() {
        if (phase != Phase.LOBBY) throw new IllegalStateException("match already running");
        phase = Phase.DAY;
        night = 1;
        dayLeft = daySeconds;
        shop = shopMax;
    }

    /** @param shopAlive whether the base shop is still intact */
    public Event second(boolean shopAlive) {
        if (!running()) return Event.NONE;
        if (!shopAlive) {
            phase = Phase.RESULTS;
            outcome = Outcome.DEFEAT;
            return Event.LOST;
        }
        if (phase == Phase.DAY) {
            if (--dayLeft > 0) return Event.NONE;
            phase = Phase.NIGHT;
            nightLeft = nightSeconds(night);
            return Event.NIGHT_STARTED;
        }
        // NIGHT phase: do not auto-complete by timer. Night ends via endNight().
        if (nightLeft > 0) nightLeft--;
        return Event.NONE;
    }

    /** Called by the Wave Director when the final assault group is resolved.
     *  @return DAY_STARTED or WON event */
    public Event endNight() {
        if (phase != Phase.NIGHT) return Event.NONE;
        if (night >= nights) {
            phase = Phase.RESULTS;
            outcome = Outcome.VICTORY;
            return Event.WON;
        }
        night++;
        dayLeft = daySeconds;
        phase = Phase.DAY;
        return Event.DAY_STARTED;
    }

    public void damageShop(int amount) {
        if (phase == Phase.NIGHT) {
            shop = Math.max(0, shop - amount);
        }
    }

    /** @return false if not by day or the shop is already full */
    public boolean repairShop(int amount) {
        if (phase != Phase.DAY || shop >= shopMax) return false;
        shop = Math.min(shopMax, shop + amount);
        return true;
    }

    public void skipDay() { if (phase == Phase.DAY) dayLeft = 1; }

    /**
     * Debug/test hook: jumps to a specific night and enters the NIGHT phase immediately.
     * @return false when the match is not running or the night is out of range
     */
    public boolean forceNight(int targetNight) {
        if (!running() || targetNight < 1 || targetNight > nights) return false;
        night = targetNight;
        phase = Phase.NIGHT;
        nightLeft = nightSeconds(night);
        return true;
    }
    public void reset() {
        phase = Phase.LOBBY;
        outcome = null;
        night = 0;
        dayLeft = 0;
        nightLeft = 0;
        shop = 0;
        shopMax = originalShopMax;
    }
    public boolean running() { return phase == Phase.DAY || phase == Phase.NIGHT; }
    public Phase phase() { return phase; }
    /** Victory or defeat once the match reaches RESULTS; null before then. */
    public Outcome outcome() { return outcome; }
    public int night() { return night; }
    public int nights() { return nights; }
    public int dayLeft() { return dayLeft; }
    public int nightLeft() { return nightLeft; }
    public int shop() { return shop; }
    public int shopMax() { return shopMax; }
    public void setShopMax(int newMax) {
        shopMax = newMax;
        if (shop > shopMax) shop = shopMax;
    }
}
