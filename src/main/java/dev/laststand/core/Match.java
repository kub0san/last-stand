package dev.laststand.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** The match state machine. Driven once per second; no Bukkit types. */
public final class Match {
    public enum Phase { LOBBY, DAY, NIGHT, RESULTS }
    public enum Outcome { VICTORY, DEFEAT }
    public enum Event { NONE, NIGHT_STARTED, DAY_STARTED, WON, LOST }

    /** One registered non-shop objective: its health plus its gameplay role (issue #51). */
    public record ObjectiveEntry(String id, ObjectiveHealth health, Role role) {
        public enum Role { CORE, SECONDARY, OPTIONAL }
        public ObjectiveEntry {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("objective id must not be blank");
            Objects.requireNonNull(health, "health");
            Objects.requireNonNull(role, "role");
        }
        public boolean isRequired() { return role != Role.OPTIONAL; }
    }

    private int nights, daySeconds;
    private int shopMax;
    private int originalShopMax;
    private int nightBase, nightGrowth, nightMax;
    private Phase phase = Phase.LOBBY;
    private Outcome outcome;
    private int night, dayLeft, nightLeft, shop;
    private final Map<String, ObjectiveEntry> objectives = new LinkedHashMap<>();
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

    /**
     * Register an objective with its health implementation. Defaults to SECONDARY role,
     * preserving the pre-#51 semantics where every registered objective gates victory.
     */
    public void addObjectiveHealth(String id, ObjectiveHealth health) {
        addObjectiveHealth(id, ObjectiveEntry.Role.SECONDARY, health);
    }

    /** Register a typed objective (issue #51). Duplicate ids are rejected. */
    public void addObjectiveHealth(String id, ObjectiveEntry.Role role, ObjectiveHealth health) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("objective id must not be blank");
        if (objectives.containsKey(id)) throw new IllegalArgumentException("duplicate objective id '" + id + "'");
        objectives.put(id, new ObjectiveEntry(id, health, role));
    }

    /** Removes every registered objective (the shop-backed core is not affected). */
    public void clearObjectives() { objectives.clear(); }

    /** The health of one registered objective, or null when the id is unknown. */
    public ObjectiveHealth objectiveHealth(String id) {
        ObjectiveEntry entry = objectives.get(id);
        return entry == null ? null : entry.health();
    }

    /** Registered objective entries, in registration order; excludes the shop-backed core. */
    public List<ObjectiveEntry> objectiveEntries() {
        return List.copyOf(objectives.values());
    }

    /** True while at least one CORE objective (the shop or any registered CORE) is alive. Defeat rule (#51). */
    public boolean coreAlive() {
        if (coreObjectiveHealth().isAlive()) return true;
        return objectives.values().stream()
                .filter(e -> e.role() == ObjectiveEntry.Role.CORE)
                .anyMatch(e -> e.health().isAlive());
    }

    /** Get the core objective health (shop-backed) */
    public ObjectiveHealth coreObjectiveHealth() {
        return coreObjectiveHealth;
    }

    /**
     * True while the shop and every required registered objective (SECONDARY/CORE) are alive.
     * OPTIONAL objectives are declared for authoring/preview only and never gate victory (#51).
     */
    public boolean objectivesAlive() {
        if (!coreObjectiveHealth().isAlive()) return false;
        return objectives.values().stream()
                .filter(ObjectiveEntry::isRequired)
                .allMatch(e -> e.health().isAlive());
    }

    /**
     * Applies night damage to one registered objective by id. Gated to the night phase and
     * rejected for unknown ids; the shop core has its own damage path ({@link #damageShop}).
     *
     * @return true when damage was applied
     */
    public boolean damageObjective(String id, int amount) {
        ObjectiveEntry entry = objectives.get(id);
        if (entry == null || amount <= 0) return false;
        if (phase != Phase.NIGHT) return false;
        entry.health().damage(amount);
        return true;
    }

    /** HUD health lines: the shop first, then every registered objective in registration order. */
    public List<HudLines.ObjectiveLine> objectiveLines() {
        List<HudLines.ObjectiveLine> out = new ArrayList<>();
        out.add(new HudLines.ObjectiveLine("core", coreObjectiveHealth.current(), coreObjectiveHealth.max()));
        for (ObjectiveEntry e : objectives.values()) {
            out.add(new HudLines.ObjectiveLine(e.id(), e.health().current(), e.health().max()));
        }
        return out;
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
        // Defeat condition (#51): every CORE objective destroyed (shop plus any registered CORE).
        if (!coreAlive()) {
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
        objectives.values().forEach(e -> e.health().reset());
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
