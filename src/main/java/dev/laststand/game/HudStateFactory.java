package dev.laststand.game;

import dev.laststand.core.HudLines;
import dev.laststand.core.Match;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Assembles the immutable {@link HudLines.HudState} snapshot from live match/participant state.
 * Extracted from {@code Game.state()} so the downed/OUT mapping is unit-testable without a
 * server (issue #150).
 */
final class HudStateFactory {

    private HudStateFactory() {}

    static HudLines.HudState create(Match match, Collection<Participant> players,
                                    int readyCount, int standingCount, String modifierTitle,
                                    int aliveCount, int currentAssault, int totalAssaults) {
        List<HudLines.Downed> downed = new ArrayList<>();
        for (Participant p : players) {
            switch (p.state) {
                case DOWNED -> downed.add(new HudLines.Downed(p.player.getName(), p.bleedLeft));
                case OUT -> downed.add(new HudLines.Downed(p.player.getName(), 0, true));
                default -> { }
            }
        }
        return new HudLines.HudState(match.phase(), match.night(), match.nights(), match.dayLeft(),
                readyCount, standingCount, modifierTitle, aliveCount, match.shop(), match.shopMax(),
                currentAssault, totalAssaults, downed, match.objectiveLines());
    }
}
