package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.laststand.core.BindRules.Action;
import org.junit.jupiter.api.Test;

class BindRulesTest {
    private final AmmoSpec spec = new AmmoSpec(4, 12, 1000, 50);

    @Test
    void refillsOnlyWhenAimingAtTheBoxWithRoom() {
        assertEquals(Action.REFILL, BindRules.decide(true, spec, new Rounds(1, 5), true, false, false).action());
        assertEquals(Action.RELOAD, BindRules.decide(true, spec, new Rounds(1, 12), true, false, false).action());
        assertEquals(Action.RELOAD, BindRules.decide(true, spec, new Rounds(1, 5), false, false, false).action());
    }

    @Test
    void explainsWhyNothingHappens() {
        assertEquals("F: magazine full", BindRules.decide(true, spec, new Rounds(4, 5), false, false, false).hint());
        assertEquals(Action.NONE, BindRules.decide(true, spec, new Rounds(0, 0), false, false, false).action());
    }

    @Test
    void shopProximityAndDownedPlayers() {
        assertEquals(Action.SHOP, BindRules.decide(true, null, new Rounds(0, 0), false, true, true).action());
        assertEquals(BindRules.Decision.NONE, BindRules.decide(false, spec, new Rounds(0, 9), true, true, true));
        assertEquals(Action.NONE, BindRules.decide(true, null, new Rounds(0, 0), false, false, true).action());
        assertEquals(Action.NONE, BindRules.decide(true, null, new Rounds(0, 0), false, true, false).action());
    }

    @Test
    void shopTakesPriorityOverReloadWhenHoldingGun() {
        // Holding a gun with missing ammo: shop proximity outranks reload
        assertEquals(Action.SHOP, BindRules.decide(true, spec, new Rounds(1, 5), false, true, true).action());
    }
}