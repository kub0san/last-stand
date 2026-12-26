package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.PerkCategory;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PerkProfileTest {

    @Test
    void emptyProfileIsNotComplete() {
        PerkProfile profile = new PerkProfile();
        assertFalse(profile.complete());
        assertNull(profile.selection(PerkCategory.OFFENSE));
    }

    @Test
    void selectingOnePerkPerCategoryCompletesProfile() {
        PerkProfile profile = new PerkProfile();
        profile.select(PerkCategory.OFFENSE, "off_marksman");
        profile.select(PerkCategory.DEFENSE, "def_reinforced");
        profile.select(PerkCategory.ECONOMY, "econ_thrifty");
        assertTrue(profile.complete());
        assertEquals("off_marksman", profile.selection(PerkCategory.OFFENSE));
        assertEquals("def_reinforced", profile.selection(PerkCategory.DEFENSE));
        assertEquals("econ_thrifty", profile.selection(PerkCategory.ECONOMY));
    }

    @Test
    void selectingSecondPerkReplacesFirst() {
        PerkProfile profile = new PerkProfile();
        profile.select(PerkCategory.OFFENSE, "off_marksman");
        profile.select(PerkCategory.OFFENSE, "off_brawler");
        assertEquals("off_brawler", profile.selection(PerkCategory.OFFENSE));
    }

    @Test
    void clearingSelectionRemovesIt() {
        PerkProfile profile = new PerkProfile();
        profile.select(PerkCategory.OFFENSE, "off_marksman");
        profile.select(PerkCategory.OFFENSE, null);
        assertNull(profile.selection(PerkCategory.OFFENSE));
        assertFalse(profile.complete());
    }

    @Test
    void selectionsAreCopiedNotReferenced() {
        Map<PerkCategory, String> source = new java.util.EnumMap<>(PerkCategory.class);
        source.put(PerkCategory.OFFENSE, "off_marksman");
        PerkProfile profile = new PerkProfile(source);
        source.put(PerkCategory.DEFENSE, "def_reinforced");
        assertNull(profile.selection(PerkCategory.DEFENSE),
                "constructing a profile should copy, not share, the map");
    }

    @Test
    void equalsAndHashCodeWorkForEqualSelections() {
        PerkProfile a = new PerkProfile();
        a.select(PerkCategory.OFFENSE, "off_marksman");
        a.select(PerkCategory.DEFENSE, "def_reinforced");
        a.select(PerkCategory.ECONOMY, "econ_thrifty");

        PerkProfile b = new PerkProfile();
        b.select(PerkCategory.OFFENSE, "off_marksman");
        b.select(PerkCategory.DEFENSE, "def_reinforced");
        b.select(PerkCategory.ECONOMY, "econ_thrifty");

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }
}