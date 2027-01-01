package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import dev.laststand.core.HudLines;
import dev.laststand.core.Match;
import dev.laststand.store.StateStore;
import java.util.List;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

/** Tests the downed/OUT mapping and scalar pass-through in {@link HudStateFactory} (#150). */
class HudStateFactoryTest {

    private Participant participant(String name, Participant.State state, int bleed) {
        Player player = mock(Player.class);
        when(player.getName()).thenReturn(name);
        Participant p = new Participant(player, mock(StateStore.class));
        p.state = state;
        p.bleedLeft = bleed;
        return p;
    }

    @Test
    void mapsDownedAndOutPlayersAndPassesScalarsThrough() {
        Participant standing = participant("Cara", Participant.State.STANDING, 0);
        Participant downed = participant("Amy", Participant.State.DOWNED, 12);
        Participant out = participant("Bob", Participant.State.OUT, 0);

        Match match = mock(Match.class);
        when(match.phase()).thenReturn(Match.Phase.NIGHT);
        when(match.night()).thenReturn(3);
        when(match.nights()).thenReturn(15);
        when(match.dayLeft()).thenReturn(0);
        when(match.shop()).thenReturn(800);
        when(match.shopMax()).thenReturn(1000);

        HudLines.HudState state = HudStateFactory.create(match, List.of(standing, downed, out),
                1, 2, "Swarm", 7, 1, 4);

        assertEquals(Match.Phase.NIGHT, state.phase());
        assertEquals(3, state.night());
        assertEquals(15, state.nights());
        assertEquals(1, state.ready());
        assertEquals(2, state.standing());
        assertEquals("Swarm", state.modifier());
        assertEquals(7, state.zombiesLeft());
        assertEquals(800, state.shop());
        assertEquals(1000, state.shopMax());
        assertEquals(1, state.currentAssault());
        assertEquals(4, state.totalAssaults());

        assertEquals(2, state.downed().size());
        HudLines.Downed amy = state.downed().get(0);
        assertEquals("Amy", amy.name());
        assertEquals(12, amy.seconds());
        assertFalse(amy.out());
        HudLines.Downed bob = state.downed().get(1);
        assertEquals("Bob", bob.name());
        assertEquals(0, bob.seconds());
        assertTrue(bob.out());
    }

    @Test
    void allStandingProducesEmptyDownedList() {
        Match match = mock(Match.class);
        HudLines.HudState state = HudStateFactory.create(match,
                List.of(participant("Cara", Participant.State.STANDING, 0)),
                0, 1, "", 0, 1, 1);
        assertTrue(state.downed().isEmpty());
    }
}
