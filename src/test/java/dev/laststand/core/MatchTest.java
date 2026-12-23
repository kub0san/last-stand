package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MatchTest {
    @Test
    void fullRunIsWon() {
        Match m = new Match(2, 1, 100);
        m.start();
        assertEquals(Match.Event.NIGHT_STARTED, m.second(1, false));
        assertEquals(Match.Event.NONE, m.second(1, false));
        assertEquals(Match.Event.DAY_STARTED, m.second(1, true));
        assertEquals(Match.Event.NIGHT_STARTED, m.second(1, false));
        assertEquals(Match.Event.WON, m.second(1, true));
        assertFalse(m.running());
    }

    @Test
    void teamDownOrShopDestroyedLoses() {
        Match team = new Match(15, 1, 100);
        team.start();
        assertEquals(Match.Event.LOST, team.second(0, false));

        Match shop = new Match(15, 1, 10);
        shop.start();
        shop.damageShop(50); // ignored by day
        assertEquals(10, shop.shop());
        shop.second(1, false);
        shop.damageShop(50);
        assertEquals(Match.Event.LOST, shop.second(1, true)); // loss beats clearing the night
    }

    @Test
    void skipDayStartsNightImmediately() {
        Match m = new Match(15, 60, 100);
        m.start();
        m.skipDay();
        assertEquals(Match.Event.NIGHT_STARTED, m.second(1, false));
        assertEquals(Match.Phase.NIGHT, m.phase());
        m.skipDay(); // ignored at night
        assertEquals(1, m.night());
        assertEquals(Match.Event.NONE, m.second(1, false));
    }

    @Test
    void resetClearsMatchStateAndAllowsNewMatch() {
        Match m = new Match(15, 60, 100);
        m.start();
        assertEquals(1, m.night());
        assertEquals(60, m.dayLeft());
        m.damageShop(5); // ignored by day, shop stays at max
        m.reset();
        assertEquals(Match.Phase.LOBBY, m.phase());
        assertEquals(0, m.night());
        assertEquals(0, m.dayLeft());
        assertEquals(0, m.shop());
        assertFalse(m.running());

        m.start(); // a new match after reset behaves like a fresh one
        assertEquals(Match.Phase.DAY, m.phase());
        assertEquals(1, m.night());
        assertEquals(60, m.dayLeft());
        assertEquals(100, m.shop());
        m.skipDay();
        assertEquals(Match.Event.NIGHT_STARTED, m.second(1, false));
    }

    @Test
    void startTwiceThrows() {
        Match m = new Match(15, 60, 100);
        m.start();
        assertThrows(IllegalStateException.class, m::start);
    }

    @Test
    void noEventsAfterWonOrLost() {
        Match won = new Match(1, 1, 100);
        won.start();
        won.second(1, false);
        assertEquals(Match.Event.WON, won.second(1, true));
        assertEquals(Match.Event.NONE, won.second(1, true));
        assertEquals(Match.Event.NONE, won.second(0, false));
        assertEquals(Match.Phase.WON, won.phase());

        Match lost = new Match(15, 1, 100);
        lost.start();
        assertEquals(Match.Event.LOST, lost.second(0, false));
        assertEquals(Match.Event.NONE, lost.second(0, false));
        assertEquals(Match.Event.NONE, lost.second(1, true));
        assertEquals(Match.Phase.LOST, lost.phase());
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
        assertEquals(Modifier.NONE, Modifier.roll(10, 3, Modifier.FOG, random));
        Modifier previous = Modifier.NONE;
        for (int i = 0; i < 100; i++) {
            Modifier next = Modifier.roll(7, 3, previous, random);
            assertNotEquals(Modifier.NONE, next);
            assertNotEquals(previous, next);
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
}
