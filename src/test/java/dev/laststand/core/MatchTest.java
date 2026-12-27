package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MatchTest {
    private static Match match(int nights, int day, int shop) {
        return new Match(nights, day, shop, 60, 24, 400);
    }

    private static Match.Event tick(Match m, int seconds) {
        Match.Event event = Match.Event.NONE;
        for (int i = 0; i < seconds; i++) event = m.second(m.shop() > 0);
        return event;
    }

    @Test
    void fullRunIsWonAfterTheLastSunrise() {
        Match m = match(2, 1, 100);
        m.start();
        assertEquals(Match.Event.NIGHT_STARTED, m.second(m.shop() > 0));
        assertEquals(Match.Phase.NIGHT, m.phase());
        assertEquals(60, m.nightLeft());
        tick(m, 60);
        assertEquals(Match.Event.DAY_STARTED, m.endNight());
        assertEquals(2, m.night());
        assertEquals(Match.Event.NIGHT_STARTED, m.second(m.shop() > 0));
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
        assertEquals(Match.Event.NIGHT_STARTED, team.second(team.shop() > 0));
        assertEquals(Match.Phase.NIGHT, team.phase());

        Match shop = match(15, 1, 10);
        shop.start();
        assertEquals(Match.Event.NIGHT_STARTED, shop.second(shop.shop() > 0));
        shop.damageShop(50);
        assertEquals(Match.Event.LOST, shop.second(shop.shop() > 0));
        assertEquals(Match.Phase.RESULTS, shop.phase());
        assertEquals(Match.Outcome.DEFEAT, shop.outcome());

        Match shopNight = match(15, 1, 10);
        shopNight.start();
        assertEquals(Match.Event.NIGHT_STARTED, shopNight.second(shopNight.shop() > 0));
        shopNight.damageShop(50);
        assertEquals(Match.Event.LOST, shopNight.second(shopNight.shop() > 0));
        assertEquals(Match.Phase.RESULTS, shopNight.phase());
        assertEquals(Match.Outcome.DEFEAT, shopNight.outcome());
    }

    @Test
    void skipDayStartsNightImmediately() {
        Match m = match(15, 60, 100);
        m.start();
        m.skipDay();
        assertEquals(Match.Event.NIGHT_STARTED, m.second(m.shop() > 0));
        assertEquals(Match.Phase.NIGHT, m.phase());
        assertEquals(60, m.nightLeft());
        m.skipDay(); // ignored at night
        assertEquals(1, m.night());
        assertEquals(Match.Event.NONE, m.second(m.shop() > 0));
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
        assertEquals(0, m.shop());
        assertFalse(m.running());

        m.start(); // a new match after reset behaves like a fresh one
        assertEquals(Match.Phase.DAY, m.phase());
        assertEquals(1, m.night());
        assertEquals(60, m.dayLeft());
        assertEquals(100, m.shop());
        m.skipDay();
        assertEquals(Match.Event.NIGHT_STARTED, m.second(m.shop() > 0));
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
        assertEquals(Match.Event.NIGHT_STARTED, won.second(won.shop() > 0));
        tick(won, 60);
        assertEquals(Match.Event.WON, won.endNight());
        assertEquals(Match.Event.NONE, won.second(won.shop() > 0));
        assertEquals(Match.Event.NONE, won.second(false));
        assertEquals(Match.Phase.RESULTS, won.phase());
        assertEquals(Match.Outcome.VICTORY, won.outcome());

        Match lost = match(15, 1, 10);
        lost.start();
        assertEquals(Match.Event.NIGHT_STARTED, lost.second(lost.shop() > 0));
        lost.damageShop(20);
        assertEquals(Match.Event.LOST, lost.second(lost.shop() > 0));
        assertEquals(Match.Phase.RESULTS, lost.phase());
        assertEquals(Match.Outcome.DEFEAT, lost.outcome());
    }

    @Test
    void waveTable() {
        assertWave(Wave.of(1, 1), 5, 0, 0, 0, 0);
        assertWave(Wave.of(3, 1), 8, 0, 1, 0, 0);
        assertWave(Wave.of(5, 4), 22, 3, 3, 0, 1);
        assertWave(Wave.of(7, 4), 27, 4, 4, 2, 0);
        assertWave(Wave.of(15, 6), 69, 20, 10, 5, 1);
        assertEquals(2.12, Wave.of(15, 1).healthMultiplier(), 1e-9);
    }

    private static void assertWave(Wave w, int total, int climbers, int runners, int bombers, int bosses) {
        assertEquals(total, w.total());
        assertEquals(climbers, w.climbers());
        assertEquals(runners, w.runners());
        assertEquals(bombers, w.bombers());
        assertEquals(bosses, w.bosses());
    }

    @Test
    void modifiersSkipEarlyAndBossNightsAndNeverRepeat() {
        java.util.Random random = new java.util.Random(1);
        assertEquals(Modifier.NONE, Modifier.roll(2, 3, Modifier.NONE, random));
        // Boss rounds (5, 10, 15) now get guaranteed modifiers, not NONE
        assertNotEquals(Modifier.NONE, Modifier.roll(10, 3, Modifier.FOG, random));
        Modifier previous = Modifier.NONE;
        for (int i = 0; i < 100; i++) {
            Modifier next = Modifier.roll(7, 3, previous, random);
            // 25% chance, so sometimes NONE is returned
            if (next != Modifier.NONE) {
                assertNotEquals(previous, next);
            }
            previous = next;
        }
        Wave wave = Wave.of(7, 4);
        assertTrue(Modifier.SWARM.apply(wave).total() > wave.total());
        assertEquals(wave.total(), Modifier.CLIMBERS.apply(wave).total());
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
        assertEquals(0, Wave.of(3, 4).climbers());
        assertTrue(Wave.of(4, 4).climbers() > 0);
        assertTrue(Wave.of(15, 4).total() > Wave.of(1, 4).total());
        assertTrue(Wave.of(1, 6).total() > Wave.of(1, 4).total());
    }

    @Test
    void repairShopRestoresDamagedBaseByDay() {
        Match m = match(15, 1, 100);
        m.start(); // DAY, shop=100
        m.second(m.shop() > 0); // advance to NIGHT
        m.damageShop(30); // shop=70
        assertEquals(70, m.shop());
        m.endNight(); // back to DAY
        assertEquals(Match.Phase.DAY, m.phase());
        assertTrue(m.repairShop(100));
        assertEquals(100, m.shop());
    }

    @Test
    void repairShopCapsAtMaximum() {
        Match m = match(15, 1, 100);
        m.start();
        m.second(m.shop() > 0); // advance to NIGHT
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
        m.second(m.shop() > 0); // advance to NIGHT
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
}
