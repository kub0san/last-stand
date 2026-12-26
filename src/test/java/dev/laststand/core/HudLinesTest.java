package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.HudLines.Downed;
import dev.laststand.core.HudLines.HudState;
import java.util.List;
import org.junit.jupiter.api.Test;

class HudLinesTest {
    private static HudState state(Match.Phase phase, String modifier, List<Downed> downed) {
        return new HudState(phase, 3, 15, 42, 30, 1, 2, modifier, 12, 750, 1000, 1, 4, downed);
    }

    @Test
    void bossBarShowsTheShopOnly() {
        assertEquals("Shop 750/1000", HudLines.bossBar(750, 1000));
        assertFalse(HudLines.bossBar(750, 1000).contains("Night"));
        assertFalse(HudLines.bossBar(750, 1000).contains("Ready"));
    }

    @Test
    void colorThresholdsAtTwoThirdsAndOneThird() {
        assertEquals(0, HudLines.shopColorStage(1000, 1000));
        assertEquals(0, HudLines.shopColorStage(667, 1000));
        assertEquals(1, HudLines.shopColorStage(666, 1000));
        assertEquals(1, HudLines.shopColorStage(334, 1000));
        assertEquals(2, HudLines.shopColorStage(333, 1000));
        assertEquals(2, HudLines.shopColorStage(0, 1000));
    }

    @Test
    void daySidebarHasOneLinePerDatum() {
        List<String> lines = HudLines.sidebar(state(Match.Phase.DAY, "Thick Fog",
                List.of(new Downed("qcart", 25))));
        assertEquals(List.of("Night 3/15", "Night in 42s", "Ready 1/2", "Tonight: Thick Fog",
                "Down: qcart 25s"), lines);
    }

    @Test
    void nightSidebarShowsSunriseAndTheHorde() {
        List<String> lines = HudLines.sidebar(state(Match.Phase.NIGHT, "", List.of()));
        assertTrue(lines.contains("Assault 1/4"));
        assertTrue(lines.contains("Zombies: 12"));
        assertFalse(lines.contains("Night in 42s"));
    }

    @Test
    void modifierLineIsOmittedWhenNone() {
        assertFalse(HudLines.sidebar(state(Match.Phase.DAY, "", List.of())).stream()
                .anyMatch(line -> line.startsWith("Tonight:")));
    }

    @Test
    void downedLinesSortByRemainingTimeAndSkipOutPlayers() {
        List<String> lines = HudLines.sidebar(state(Match.Phase.NIGHT, "",
                List.of(new Downed("slow", 20), new Downed("gone", 0, true), new Downed("urgent", 5))));
        assertEquals(List.of("Down: urgent 5s", "Down: slow 20s"),
                lines.stream().filter(line -> line.startsWith("Down:")).toList());
    }

    @Test
    void shopMovesToTheSidebarOnlyWhenTheBarIsOff() {
        HudState s = state(Match.Phase.DAY, "", List.of());
        assertFalse(HudLines.sidebar(s, true).contains("Shop 750"));
        assertTrue(HudLines.sidebar(s, false).contains("Shop 750"));
    }

    @Test
    void sidebarNeverCarriesBossHp() {
        assertTrue(HudLines.sidebar(state(Match.Phase.NIGHT, "Swarm", List.of())).stream()
                .noneMatch(line -> line.contains("HP")));
    }

    @Test
    void tabHeaderAndFooterArePresentInEveryPhase() {
        for (Match.Phase phase : Match.Phase.values()) {
            HudState s = state(phase, "", List.of());
            assertFalse(HudLines.tabHeader(s).isBlank(), phase.name());
            assertFalse(HudLines.tabFooter(s).isBlank(), phase.name());
        }
        assertTrue(HudLines.sidebar(state(Match.Phase.RESULTS, "", List.of())).contains("Results"));
    }

    @Test
    void duplicateLinesGetAnInvisibleSuffix() {
        List<String> entries = HudLines.unique(List.of("Ready 1/2", "Ready 1/2", "Ready 1/2"));
        assertEquals(List.of("Ready 1/2", "Ready 1/2\u00a7r", "Ready 1/2\u00a7r\u00a7r"), entries);
        assertEquals(3, entries.stream().distinct().count());
    }
}
