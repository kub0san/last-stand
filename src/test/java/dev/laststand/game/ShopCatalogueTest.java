package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.Ownership;
import dev.laststand.core.ShopCategory;
import dev.laststand.core.ShopOperation;
import org.junit.jupiter.api.Test;

class ShopCatalogueTest {

    @Test
    void everyIdIsUnique() {
        var seen = new java.util.HashSet<String>();
        for (var def : ShopCatalogue.all()) {
            assertTrue(seen.add(def.id()), "duplicate id: " + def.id());
        }
    }

    @Test
    void baseReinforceHasValidUpgradeConfiguration() {
        var def = ShopCatalogue.byId("base_reinforce").orElseThrow();
        assertTrue(def.supports(ShopOperation.PURCHASE));
        assertEquals(ShopCategory.BASE, def.category());
        assertEquals("base_reinforce", def.upgradeTrackId());
        assertEquals(3, def.maxUpgradeLevel());
    }

    @Test
    void everyEntryHasValidOperations() {
        for (var def : ShopCatalogue.all()) {
            assertNotNull(def.id());
            assertNotNull(def.category());
            assertNotNull(def.displayName());
            assertNotNull(def.description());
            assertNotNull(def.icon());
            assertTrue(def.defaultPrice() >= 0);
            assertTrue(def.saleValue() >= 0);
            assertNotNull(def.ownership());
            assertTrue(def.supports(ShopOperation.PURCHASE));
        }
    }

    @Test
    void categoriesHaveEntries() {
        assertFalse(ShopCatalogue.byCategory(ShopCategory.BASE).isEmpty());
        assertFalse(ShopCatalogue.byCategory(ShopCategory.GUNS).isEmpty());
        assertFalse(ShopCatalogue.byCategory(ShopCategory.UTILITIES).isEmpty());
        assertFalse(ShopCatalogue.byCategory(ShopCategory.MEDICINE).isEmpty());
    }

    @Test
    void byIdReturnsCorrectDefinitions() {
        assertEquals("M1911", ShopCatalogue.byId("m1911").orElseThrow().displayName());
        assertEquals("Skorpion", ShopCatalogue.byId("skorpion").orElseThrow().displayName());
        assertEquals("4 Bread", ShopCatalogue.byId("bread").orElseThrow().displayName());
    }

    @Test
    void newlyAddedWeaponsAreInTheGunsCategory() {
        assertCatalogueEntry("grenade_launcher", ShopCategory.GUNS);
        assertCatalogueEntry("m203", ShopCategory.GUNS);
        assertCatalogueEntry("flamethrower", ShopCategory.GUNS);
    }

    @Test
    void buildToolIsInTheUtilitiesCategory() {
        assertCatalogueEntry("build_tool", ShopCategory.UTILITIES);
    }

    private static void assertCatalogueEntry(String id, ShopCategory expectedCategory) {
        var def = ShopCatalogue.byId(id).orElseThrow(
                () -> new AssertionError("Missing catalogue entry: " + id));

        assertEquals(expectedCategory, def.category(), id + " category");
        assertTrue(def.supports(ShopOperation.PURCHASE), id + " must support purchasing");
        assertEquals(Ownership.PERSONAL, def.ownership(), id + " ownership");
        assertTrue(def.defaultPrice() > 0, id + " must have a positive default price");
    }

    @Test
    void baseReinforceIsSharedAndNotSellable() {
        var def = ShopCatalogue.byId("base_reinforce").orElseThrow();
        assertEquals(Ownership.SHARED, def.ownership());
        assertFalse(def.supports(ShopOperation.SELL));
    }

    @Test
    void constructionMaterialsArePersonalAndSellable() {
        for (String id : new String[]{"planks", "cobble", "bricks", "bread"}) {
            var def = ShopCatalogue.byId(id).orElseThrow();
            assertEquals(Ownership.PERSONAL, def.ownership());
            assertTrue(def.supports(ShopOperation.SELL));
            assertTrue(def.saleValue() > 0);
            assertTrue(def.saleValue() < def.defaultPrice());
        }
    }
}