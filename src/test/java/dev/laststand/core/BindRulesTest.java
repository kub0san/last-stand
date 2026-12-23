package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.laststand.core.BindRules.Action;
import dev.laststand.core.BindRules.Decision;
import org.junit.jupiter.api.Test;

class BindRulesTest {
    @Test
    void reloadsTheHeldFlamethrowerFromInventoryCanisters() {
        Decision d = BindRules.decide(true, true, 20, 100, 2, false);
        assertEquals(Action.RELOAD, d.action());
        assertEquals("F: reload (2)", d.hint());
    }

    @Test
    void explainsWhyReloadIsImpossible() {
        Decision full = BindRules.decide(true, true, 100, 100, 2, false);
        assertEquals(Action.NONE, full.action());
        assertEquals("F: fuel full", full.hint());
        Decision empty = BindRules.decide(true, true, 20, 100, 0, false);
        assertEquals(Action.NONE, empty.action());
        assertEquals("F: no canisters", empty.hint());
    }

    @Test
    void shopTokenBindsWhenNoWeaponIsHeld() {
        Decision d = BindRules.decide(true, false, 0, 100, 0, true);
        assertEquals(Action.SHOP, d.action());
        assertEquals("F: shop", d.hint());
    }

    @Test
    void nothingBindsWhileNotStanding() {
        assertEquals(Decision.NONE, BindRules.decide(false, true, 10, 100, 2, true));
    }

    @Test
    void emptyHandSaysNothing() {
        assertEquals(Decision.NONE, BindRules.decide(true, false, 0, 100, 0, false));
    }
}
