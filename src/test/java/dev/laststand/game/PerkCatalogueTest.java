package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.PerkCategory;
import dev.laststand.core.PerkDef;
import org.junit.jupiter.api.Test;

class PerkCatalogueTest {

    @Test
    void everyCategoryHasExactlyThreePerks() {
        for (PerkCategory cat : PerkCategory.values()) {
            assertEquals(3, PerkCatalogue.byCategory(cat).size(),
                    "expected exactly 3 perks in " + cat);
        }
    }

    @Test
    void everyIdIsUnique() {
        var seen = new java.util.HashSet<String>();
        for (PerkDef def : PerkCatalogue.all()) {
            assertTrue(seen.add(def.id()), "duplicate perk id: " + def.id());
        }
    }

    @Test
    void everyPerkHasValidCategoryAndNames() {
        for (PerkDef def : PerkCatalogue.all()) {
            assertNotNull(def.id());
            assertNotNull(def.category());
            assertNotNull(def.displayName());
            assertNotNull(def.description());
            assertFalse(def.displayName().isBlank());
        }
    }

    @Test
    void byIdReturnsCorrectPerk() {
        assertEquals(PerkCategory.OFFENSE, PerkCatalogue.byId("off_marksman").orElseThrow().category());
        assertEquals(PerkCategory.DEFENSE, PerkCatalogue.byId("def_reinforced").orElseThrow().category());
        assertEquals(PerkCategory.MONETARY, PerkCatalogue.byId("econ_quartermaster").orElseThrow().category());
    }

    @Test
    void byIdReturnsEmptyForUnknown() {
        assertTrue(PerkCatalogue.byId("nonexistent").isEmpty());
    }
}