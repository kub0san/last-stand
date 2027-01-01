package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MatchTest {
    private static Match match(int nights, int day, int shop) {
        return new Match(nights, day, shop, 60, 24, 400);
    }

    private static Match.Event tick(Match m, int seconds) {
        Match.Event event = Match.Event.NONE;
        for (int i = 0; i < seconds; i++) event = m.second();
        return event;
    }

    @Test
    void fullRunIsWonAfterTheLastSunrise() {
        Match m = match(2, 1, 100);
        m.start();
        assertEquals(Match.Event.NIGHT_STARTED, m.second());
        assertEquals(Match.Phase.NIGHT, m.phase());
        assertEquals(60, m.nightLeft());
        tick(m, 60);
        assertEquals(Match.Event.DAY_STARTED, m.endNight());
        assertEquals(2, m.night());
        assertEquals(Match.Event.NIGHT_STARTED, m.second());
        assertEquals(84, m.nightLeft());
        tick(m, 84);
        assertEquals(Match.Event.WON, m.endNight());
        assertEquals(Match.Phase.RESULTS, m.phase());
        assertEquals(Match.Outcome.VICTORY, m.outcome());
        assertFalse(m.running());
    }

    @Test
    void teamDownOrShopDestroyedLoses() {
        Match team = match(15, 1, 100);
        team.start();
        // Zero players standing no longer ends match as long as base (shop) is alive!
        assertEquals(Match.Event.NIGHT_STARTED, team.second());
        assertEquals(Match.Phase.NIGHT, team.phase());

        Match shop = match(15, 1, 10);
        shop.start();
        assertEquals(Match.Event.NIGHT_STARTED, shop.second());
        shop.damageShop(50);
        assertEquals(Match.Event.LOST, shop.second());
        assertEquals(Match.Phase.RESULTS, shop.phase());
        assertEquals(Match.Outcome.DEFEAT, shop.outcome());

        Match shopNight = match(15, 1, 10);
        shopNight.start();
        assertEquals(Match.Event.NIGHT_STARTED, shopNight.second());
        shopNight.damageShop(50);
        assertEquals(Match.Event.LOST, shopNight.second());
        assertEquals(Match.Phase.RESULTS, shopNight.phase());
        assertEquals(Match.Outcome.DEFEAT, shopNight.outcome());
    }

    @Test
    void skipDayStartsNightImmediately() {
        Match m = match(15, 60, 100);
        m.start();
        m.skipDay();
        assertEquals(Match.Event.NIGHT_STARTED, m.second());
        assertEquals(Match.Phase.NIGHT, m.phase());
        assertEquals(60, m.nightLeft());
        m.skipDay(); // ignored at night
        assertEquals(1, m.night());
        assertEquals(Match.Event.NONE, m.second());
    }

    @Test
    void nightLengthGrowsAndCaps() {
        Match m = match(15, 60, 100);
        assertEquals(60, m.nightSeconds(1));
        assertEquals(84, m.nightSeconds(2));
        assertEquals(396, m.nightSeconds(15));
        assertEquals(400, m.nightSeconds(20));
    }

    @Test
    void resetClearsMatchStateAndAllowsNewMatch() {
        Match m = match(15, 60, 100);
        m.start();
        assertEquals(1, m.night());
        assertEquals(60, m.dayLeft());
        m.damageShop(5); // ignored by day, shop stays at max
        m.reset();
        assertEquals(Match.Phase.LOBBY, m.phase());
        assertNull(m.outcome());
        assertEquals(0, m.night());
        assertEquals(0, m.dayLeft());
        assertEquals(0, m.nightLeft());
        // reset() restores every objective to full health: the core is alive in LOBBY (#171)
        assertEquals(100, m.shop());
        assertFalse(m.running());

        m.start(); // a new match after reset behaves like a fresh one
        assertEquals(Match.Phase.DAY, m.phase());
        assertEquals(1, m.night());
        assertEquals(60, m.dayLeft());
        assertEquals(100, m.shop());
        m.skipDay();
        assertEquals(Match.Event.NIGHT_STARTED, m.second());
    }

    @Test
    void startTwiceThrows() {
        Match m = match(15, 60, 100);
        m.start();
        assertThrows(IllegalStateException.class, m::start);
    }

    @Test
    void noEventsAfterWonOrLost() {
        Match won = match(1, 1, 100);
        won.start();
        assertEquals(Match.Event.NIGHT_STARTED, won.second());
        tick(won, 60);
        assertEquals(Match.Event.WON, won.endNight());
        assertEquals(Match.Event.NONE, won.second());
        assertEquals(Match.Event.NONE, won.second());
        assertEquals(Match.Phase.RESULTS, won.phase());
        assertEquals(Match.Outcome.VICTORY, won.outcome());

        Match lost = match(15, 1, 10);
        lost.start();
        assertEquals(Match.Event.NIGHT_STARTED, lost.second());
        lost.damageShop(20);
        assertEquals(Match.Event.LOST, lost.second());
        assertEquals(Match.Phase.RESULTS, lost.phase());
        assertEquals(Match.Outcome.DEFEAT, lost.outcome());
    }

    // waveTable moved to AssaultPlanTest: Wave/Wave.of was a dead duplicate of the production
    // planner and was removed (issues #156/#206); AssaultPlan.groups is the single source.

    @Test
    void modifiersSkipEarlyAndBossNightsAndNeverRepeat() {
        java.util.Random random = new java.util.Random(1);
        assertEquals(Modifier.NONE, Modifier.roll(2, 3, Modifier.NONE, random));
        // Boss rounds (every 5th night, matching AssaultPlan's boss schedule) get guaranteed
        // modifiers, not NONE — including beyond the default 15-night config (#172).
        assertNotEquals(Modifier.NONE, Modifier.roll(10, 3, Modifier.FOG, random));
        assertNotEquals(Modifier.NONE, Modifier.roll(20, 3, Modifier.FOG, random));
        Modifier previous = Modifier.NONE;
        for (int i = 0; i < 100; i++) {
            Modifier next = Modifier.roll(7, 3, previous, random);
            // 25% chance, so sometimes NONE is returned
            if (next != Modifier.NONE) {
                assertNotEquals(previous, next);
            }
            previous = next;
        }
        int plain = total(AssaultPlan.groups(7, 4, Modifier.NONE));
        assertTrue(total(AssaultPlan.groups(7, 4, Modifier.SWARM)) > plain);
        assertEquals(plain, total(AssaultPlan.groups(7, 4, Modifier.CLIMBERS)));
    }

    private static int total(java.util.List<AssaultGroup> groups) {
        return groups.stream().mapToInt(AssaultGroup::total).sum();
    }

    @Test
    void walletNeverGoesNegative() {
        Wallet wallet = new Wallet();
        java.util.UUID id = java.util.UUID.randomUUID();
        wallet.add(id, 50);
        assertFalse(wallet.spend(id, 60));
        assertEquals(50, wallet.balance(id));
        assertTrue(wallet.spend(id, 50));
        assertEquals(0, wallet.balance(id));
    }

    @Test
    void wavesGrowAndClimbersStartOnNightFour() {
        assertEquals(0, AssaultPlan.groups(3, 4).stream().mapToInt(AssaultGroup::climbers).sum());
        assertTrue(AssaultPlan.groups(4, 4).stream().mapToInt(AssaultGroup::climbers).sum() > 0);
        assertTrue(AssaultPlan.totalZombies(15, 4) > AssaultPlan.totalZombies(1, 4));
        assertTrue(AssaultPlan.totalZombies(1, 6) > AssaultPlan.totalZombies(1, 4));
    }

    @Test
    void repairShopRestoresDamagedBaseByDay() {
        Match m = match(15, 1, 100);
        m.start(); // DAY, shop=100
        m.second(); // advance to NIGHT
        m.damageShop(30); // shop=70
        assertEquals(70, m.shop());
        m.endNight(); // back to DAY
        assertEquals(Match.Phase.DAY, m.phase());
        assertTrue(m.repairShop(100));
        assertEquals(100, m.shop());
    }

    @Test
    void negativeShopDamageCannotHealAboveMax() {
        Match m = match(15, 1, 100);
        m.start();
        m.second(); // NIGHT
        m.damageShop(-50);
        assertEquals(100, m.shop(), "negative damage must not push the shop above shopMax (#182)");
    }

    @Test
    void repairShopCapsAtMaximum() {
        Match m = match(15, 1, 100);
        m.start();
        m.second(); // advance to NIGHT
        m.damageShop(90); // shop=10
        assertEquals(10, m.shop());
        m.endNight(); // back to DAY
        assertTrue(m.repairShop(100));
        assertEquals(100, m.shop());
    }

    @Test
    void repairShopRefusesWhenAlreadyFull() {
        Match m = match(15, 60, 100);
        m.start(); // DAY, shop=100
        assertFalse(m.repairShop(100));
        assertEquals(100, m.shop());
    }

    @Test
    void repairShopRefusesAtNight() {
        Match m = match(15, 1, 100);
        m.start();
        m.second(); // advance to NIGHT
        assertEquals(Match.Phase.NIGHT, m.phase());
        assertFalse(m.repairShop(100));
        assertEquals(100, m.shop());
    }

    @Test
    void forceNightJumpsToAValidNightAndEntersNightPhase() {
        Match m = match(15, 60, 100);
        m.start(); // DAY, night 1
        assertTrue(m.forceNight(7));
        assertEquals(Match.Phase.NIGHT, m.phase());
        assertEquals(7, m.night());
        assertEquals(m.nightSeconds(7), m.nightLeft());
        assertFalse(m.forceNight(0));
        assertFalse(m.forceNight(16));
        assertEquals(7, m.night());
    }

    @Test
    void forceNightRefusesWhenNotRunning() {
        Match m = match(15, 60, 100);
        assertFalse(m.forceNight(3));
        assertEquals(Match.Phase.LOBBY, m.phase());
    }

    @Test
    void coreObjectiveHealthMirrorsTheShop() {
        Match m = match(15, 1, 100);
        m.start();
        assertEquals(100, m.coreObjectiveHealth().current());
        assertEquals(100, m.coreObjectiveHealth().max());
        assertTrue(m.coreObjectiveHealth().isAlive());
        m.second(); // advance to NIGHT
        m.damageShop(40);
        assertEquals(60, m.coreObjectiveHealth().current());
        assertTrue(m.coreObjectiveHealth().isAlive());
        m.endNight(); // back to DAY
        assertTrue(m.coreObjectiveHealth().repair(15));
        assertEquals(75, m.shop());
        // direct objective damage follows the same phase gating as damageShop
        m.coreObjectiveHealth().damage(10);
        assertEquals(75, m.coreObjectiveHealth().current());
    }

    @Test
    void registeredObjectiveDestroyedBlocksVictoryAtFinalSunrise() {
        Match m = match(1, 1, 100);
        SimpleHealth battery = new SimpleHealth(50);
        m.addObjectiveHealth("battery", battery);
        m.start();
        assertEquals(Match.Event.NIGHT_STARTED, m.second());
        battery.damage(50);
        assertFalse(battery.isAlive());
        assertFalse(m.objectivesAlive());
        assertEquals(Match.Event.LOST, m.endNight());
        assertEquals(Match.Outcome.DEFEAT, m.outcome());
        assertEquals(Match.Phase.RESULTS, m.phase());
    }

    @Test
    void registeredObjectiveAliveAllowsVictory() {
        Match m = match(1, 1, 100);
        SimpleHealth battery = new SimpleHealth(50);
        m.addObjectiveHealth("battery", battery);
        m.start();
        assertEquals(Match.Event.NIGHT_STARTED, m.second());
        battery.damage(10);
        assertTrue(m.objectivesAlive());
        assertEquals(Match.Event.WON, m.endNight());
        assertEquals(Match.Outcome.VICTORY, m.outcome());
    }

    @Test
    void addObjectiveHealthRejectsBlankId() {
        Match m = match(15, 60, 100);
        assertThrows(IllegalArgumentException.class, () -> m.addObjectiveHealth(" ", new SimpleHealth(10)));
        assertThrows(IllegalArgumentException.class, () -> m.addObjectiveHealth(null, new SimpleHealth(10)));
    }

    @Test
    void defeatRequiresEveryCoreObjectiveDestroyed() {
        Match m = match(15, 60, 100);
        m.addObjectiveHealth("relay_core", Match.ObjectiveEntry.Role.CORE, new SimpleHealth(50));
        m.start();
        tick(m, 60); // NIGHT
        m.damageShop(1000); // shop destroyed
        assertFalse(m.coreObjectiveHealth().isAlive());
        assertTrue(m.coreAlive(), "a registered CORE objective keeps the match alive (#51)");
        assertEquals(Match.Event.NONE, m.second());
        m.objectiveHealth("relay_core").damage(50);
        assertFalse(m.coreAlive());
        assertEquals(Match.Event.LOST, m.second());
        assertEquals(Match.Outcome.DEFEAT, m.outcome());
    }

    @Test
    void optionalObjectivesNeverGateVictory() {
        Match m = match(1, 1, 100);
        m.addObjectiveHealth("showpiece", Match.ObjectiveEntry.Role.OPTIONAL, new SimpleHealth(50));
        m.start();
        assertEquals(Match.Event.NIGHT_STARTED, m.second());
        m.objectiveHealth("showpiece").damage(50);
        assertFalse(m.objectiveHealth("showpiece").isAlive());
        assertTrue(m.objectivesAlive(), "OPTIONAL objectives are authoring-only (#51)");
        assertEquals(Match.Event.WON, m.endNight());
    }

    @Test
    void damageObjectiveIsNightGatedAndRejectsUnknownIds() {
        Match m = match(15, 60, 100);
        m.addObjectiveHealth("relay", Match.ObjectiveEntry.Role.SECONDARY, new SimpleHealth(50));
        m.start();
        assertFalse(m.damageObjective("relay", 10), "no damage by day");
        assertFalse(m.damageObjective("nope", 10), "unknown id rejected");
        assertFalse(m.damageObjective("relay", 0), "non-positive amounts rejected");
        tick(m, 60); // NIGHT
        assertTrue(m.damageObjective("relay", 10));
        assertEquals(40, m.objectiveHealth("relay").current());
    }

    @Test
    void duplicateObjectiveIdRejected() {
        Match m = match(15, 60, 100);
        m.addObjectiveHealth("relay", Match.ObjectiveEntry.Role.SECONDARY, new SimpleHealth(10));
        assertThrows(IllegalArgumentException.class,
                () -> m.addObjectiveHealth("relay", Match.ObjectiveEntry.Role.CORE, new SimpleHealth(10)));
        m.clearObjectives();
        m.addObjectiveHealth("relay", Match.ObjectiveEntry.Role.CORE, new SimpleHealth(10));
        assertEquals(1, m.objectiveEntries().size());
    }

    @Test
    void objectiveLinesCoverShopAndRegisteredObjectives() {
        Match m = match(15, 60, 100);
        m.addObjectiveHealth("relay", Match.ObjectiveEntry.Role.SECONDARY, new SimpleHealth(50));
        var lines = m.objectiveLines();
        assertEquals(2, lines.size());
        assertEquals("core", lines.get(0).id());
        assertEquals(m.shop(), lines.get(0).current());
        assertEquals("relay", lines.get(1).id());
        assertEquals(50, lines.get(1).max());
    }

    private static final class SimpleHealth implements ObjectiveHealth {
        private int current;
        private final int max;

        SimpleHealth(int max) { this.max = max; this.current = max; }

        @Override public int max() { return max; }
        @Override public int current() { return current; }
        @Override public boolean isAlive() { return current > 0; }

        @Override public void damage(int amount) { current = Math.max(0, current - amount); }

        @Override public boolean repair(int amount) {
            if (current >= max) return false;
            current = Math.min(max, current + amount);
            return true;
        }

        @Override public void reset() { current = max; }
    }
}
