package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class AmmoTest {
    @Test
    void reloadMovesOnlyWhatFits() {
        AmmoSpec spec = new AmmoSpec(4, 12, 1000, 50);
        assertEquals(new Rounds(4, 9), new Rounds(1, 12).reloaded(spec));
        assertEquals(new Rounds(3, 0), new Rounds(1, 2).reloaded(spec));
        assertFalse(new Rounds(4, 12).canReload(spec));
    }

    @Test
    void supplyNeverGoesNegativeAndSellsWholeRounds() {
        AmmoSupply supply = new AmmoSupply(25);
        assertEquals(2, supply.draw(5, 1000));
        assertEquals(5, supply.units());
        assertFalse(supply.canAfford(1000));
        assertEquals(20, supply.draw(999, 25));
        assertEquals(0, supply.units());
        assertEquals(25, supply.used());
    }

    @Test
    void cheapRoundsStayExact() {
        AmmoSupply supply = new AmmoSupply(500);
        for (int i = 0; i < 300; i++) assertEquals(1, supply.draw(1, 25));
        assertEquals(425, supply.units());
    }

    @Test
    void purchaseIsLimitedByRoomLotAndCash() {
        AmmoSupply supply = new AmmoSupply(4000);
        assertEquals(0, supply.purchasable(500, 1000, 1));
        supply.draw(3000, 100);
        assertEquals(1000, supply.purchasable(500, 5000, 1));
        assertEquals(120, supply.purchasable(500, 120, 1));
        assertEquals(120, supply.restock(120));
        assertEquals(2880, supply.restock(9999));
    }

    @Test
    void discountedCostFunctionUsesTheSameBinarySearchLotRule() {
        AmmoSupply supply = new AmmoSupply(4000);
        supply.draw(3000, 100);
        java.util.function.IntUnaryOperator discounted = units -> (int) Math.ceil(units * 0.8);
        for (int cash = 0; cash <= 1000; cash += 25) {
            int expected = 0;
            int lot = Math.min(4000 - supply.units(), Math.max(500, 4000 / 4));
            for (int u = lot; u >= 0; u--) {
                if (discounted.applyAsInt(u) <= cash) { expected = u; break; }
            }
            assertEquals(expected, supply.purchasable(500, cash, discounted), "cash=" + cash);
        }
    }

    @Test
    void signAndCrateTrackTheStock() {
        assertEquals(0, AmmoText.lit(0));
        assertEquals(1, AmmoText.lit(0.001));
        assertEquals(AmmoText.BAR, AmmoText.lit(1));
        var full = AmmoBoxLayout.cartridges(1);
        var half = AmmoBoxLayout.cartridges(0.5);
        var empty = AmmoBoxLayout.cartridges(0);
        assertEquals(full.size(), empty.size());
        assertTrue(full.get(0).sy() > half.get(0).sy());
        assertTrue(empty.stream().allMatch(p -> p.sx() == 0));
    }
}
