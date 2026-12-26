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
        profile.select(PerkCategory.ECONOMY, "econ_quartermaster");
        assertTrue(profile.complete());
        assertEquals("off_marksman", profile.selection(PerkCategory.OFFENSE));
        assertEquals("def_reinforced", profile.selection(PerkCategory.DEFENSE));
        assertEquals("econ_quartermaster", profile.selection(PerkCategory.ECONOMY));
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
    void sanitizedDropsUnknownPerksAndWrongCategory() {
        PerkProfile profile = new PerkProfile(Map.of(
                PerkCategory.OFFENSE, "off_marksman",
                PerkCategory.DEFENSE, "off_marksman", // wrong category
                PerkCategory.ECONOMY, "gone_perk"));
        PerkProfile clean = profile.sanitized();
        assertEquals("off_marksman", clean.selection(PerkCategory.OFFENSE));
        assertNull(clean.selection(PerkCategory.DEFENSE));
        assertNull(clean.selection(PerkCategory.ECONOMY));
        assertFalse(clean.complete());
    }

    @Test
    void completeIsFalseWhenPerkIsWrongCategory() {
        PerkProfile profile = new PerkProfile();
        profile.select(PerkCategory.OFFENSE, "off_marksman");
        profile.select(PerkCategory.DEFENSE, "off_marksman"); // offense perk in defense slot
        profile.select(PerkCategory.ECONOMY, "econ_quartermaster");
        assertFalse(profile.complete());
    }

    @Test
    void completeIsFalseWhenPerkIdIsUnknown() {
        PerkProfile profile = new PerkProfile();
        profile.select(PerkCategory.OFFENSE, "off_marksman");
        profile.select(PerkCategory.DEFENSE, "def_reinforced");
        profile.select(PerkCategory.ECONOMY, "nonexistent_perk");
        assertFalse(profile.complete());
    }

    @Test
    void completeIsTrueWhenAllPerksMatchCategories() {
        PerkProfile profile = new PerkProfile();
        profile.select(PerkCategory.OFFENSE, "off_marksman");
        profile.select(PerkCategory.DEFENSE, "def_reinforced");
        profile.select(PerkCategory.ECONOMY, "econ_quartermaster");
        assertTrue(profile.complete());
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