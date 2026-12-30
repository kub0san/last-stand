package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.PerkCategory;
import dev.laststand.core.PerkProgression;
import org.junit.jupiter.api.Test;

class PerkProfileTest {

    @Test
    void upgradeCostsRiseAndRespectPoints() {
        PerkProfile p = new PerkProfile();
        p.setXp(PerkProgression.xpForLevel(4)); // 3 points
        assertEquals(3, p.pointsAvailable());
        assertTrue(p.upgrade("off_marksman"));   // costs 1
        assertTrue(p.upgrade("off_marksman"));   // costs 2
        assertFalse(p.upgrade("off_marksman"));  // costs 3, none left
        assertEquals(2, p.perkLevel("off_marksman"));
    }

    @Test
    void equipNeedsOwnershipColourAndUnlock() {
        PerkProfile p = new PerkProfile();
        p.setXp(PerkProgression.xpForLevel(2)); // level 2: slot 0 unlocked, 1 point
        assertFalse(p.equip(0, "off_marksman")); // not owned yet
        assertTrue(p.upgrade("off_marksman"));
        assertFalse(p.equip(1, "off_marksman")); // wrong colour for slot 1
        assertTrue(p.equip(0, "off_marksman"));
        assertFalse(p.equip(1, "def_medic"));    // not owned
        assertEquals(0, p.slotOf("off_marksman"));
    }

    @Test
    void repairDropsOverspentLevels() {
        PerkProfile p = new PerkProfile();
        p.setXp(PerkProgression.xpForLevel(2)); // 1 point
        p.putLevel("off_marksman", 3);          // needs 6
        p.repair();
        assertEquals(1, p.perkLevel("off_marksman"));
        assertTrue(p.pointsAvailable() >= 0);
    }

    @Test
    void equippingMovesAPerkBetweenSlots() {
        PerkProfile p = new PerkProfile();
        p.setXp(PerkProgression.xpForLevel(5));
        p.putLevel("off_marksman", 1);
        p.putLevel("off_quickdraw", 1);
        assertTrue(p.equip(0, "off_marksman"));
        assertTrue(p.equip(0, "off_quickdraw")); // replaces the occupant
        assertEquals(-1, p.slotOf("off_marksman"));
        assertEquals(0, p.slotOf("off_quickdraw"));
        assertEquals(PerkCategory.OFFENSE, PerkProgression.slotCategory(0));
    }
}
