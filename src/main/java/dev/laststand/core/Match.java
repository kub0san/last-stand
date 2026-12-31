package dev.laststand.core;

import java.util.HashMap;
import java.util.Map;

/** The match state machine. Driven once per second; no Bukkit types. */
public final class Match {
    public enum Phase { LOBBY, DAY, NIGHT, RESULTS }
    public enum Outcome { VICTORY, DEFEAT }
    public enum Event { NONE, NIGHT_STARTED, DAY_STARTED, WON, LOST }

    private int nights, daySeconds;
    private int shopMax;
    private int originalShopMax;
    private int nightBase, nightGrowth, nightMax;
    private Phase phase = Phase.LOBBY;
    private Outcome outcome;
    private int night, dayLeft, nightLeft, shop;
    private final Map<String, ObjectiveHealth> objectives = new HashMap<>();
    private final ObjectiveHealth coreObjectiveHealth;

    public Match(int nights, int daySeconds, int shopMax,
                 int nightBase, int nightGrowth, int nightMax) {
        this.nights = nights;
        this.daySeconds = daySeconds;
        this.shopMax = shopMax;
        this.originalShopMax = shopMax;
        this.nightBase = nightBase;
        this.nightGrowth = nightGrowth;
        this.nightMax = nightMax;
        this.coreObjectiveHealth = new ShopObjectiveHealth();
    }

    /**
     * Applies reloaded config timings/health. Throws unless in LOBBY — a running match keeps the
     * values it started with (#118); the guard makes the javadoc contract enforced, not conventional.
     */
    public void configure(int nights, int daySeconds, int shopMax,
                          int nightBase, int nightGrowth, int nightMax) {
        if (phase != Phase.LOBBY) {
            throw new IllegalStateException("match.configure is only safe in LOBBY (phase=" + phase + ")");
        }
        this.nights = nights;
        this.daySeconds = daySeconds;
        this.shopMax = shopMax;
        this.originalShopMax = shopMax;
        this.nightBase = nightBase;
        this.nightGrowth = nightGrowth;
        this.nightMax = nightMax;
    }

    /** Register an objective with its health implementation */
    public void addObjectiveHealth(String id, ObjectiveHealth health) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("objective id must not be blank");
        objectives.put(id, health);
    }

    /** Get the core objective health (shop-backed) */
    public ObjectiveHealth coreObjectiveHealth() {
        return coreObjectiveHealth;
    }

    /** True while every declared objective (core plus registered) is alive. */
    public boolean objectivesAlive() {
        return coreObjectiveHealth().isAlive()
                && objectives.values().stream().allMatch(ObjectiveHealth::isAlive);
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

    public Event second() {
        if (!running()) return Event.NONE;
        // Defeat condition: the core objective (first declared) is destroyed.
        if (!coreObjectiveHealth().isAlive()) {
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
            // Victory requires all nights survived AND all declared objectives alive.
            if (!objectivesAlive()) {
                phase = Phase.RESULTS;
                outcome = Outcome.DEFEAT;
                return Event.LOST;
            }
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
        // NIGHT gating lives inside ShopObjectiveHealth.damage; no duplicated phase check here.
        coreObjectiveHealth().damage(amount);
    }

    /** @return false if not by day or the shop is already full */
    public boolean repairShop(int amount) {
        if (phase != Phase.DAY || coreObjectiveHealth().current() >= coreObjectiveHealth().max()) return false;
        coreObjectiveHealth().repair(amount);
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
        shopMax = originalShopMax;
        // Restore every objective to full health: registered objectives must not carry damage
        // across matches, and the core objective must be alive in LOBBY (#171).
        coreObjectiveHealth.reset();
        objectives.values().forEach(ObjectiveHealth::reset);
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

    /** ObjectiveHealth implementation backed by the Match's shop fields (core objective). */
    private final class ShopObjectiveHealth implements ObjectiveHealth {
        @Override public int max() { return shopMax; }
        @Override public int current() { return shop; }
        @Override public boolean isAlive() { return shop > 0; }

        @Override public void damage(int amount) {
            if (phase != Phase.NIGHT) return;
            // Clamp both ways: negative amounts must not heal above max (#182).
            shop = Math.max(0, Math.min(shopMax, shop - amount));
        }

        @Override public boolean repair(int amount) {
            if (phase != Phase.DAY || shop >= shopMax) return false;
            shop = Math.min(shopMax, shop + amount);
            return true;
        }

        @Override public void reset() { shop = shopMax; }
    }
}
