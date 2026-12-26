package dev.laststand.command;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class HelpTopicsTest {
    @Test
    void byNameIsCaseInsensitive() {
        assertEquals("shop", HelpTopics.byName("shop").id());
        assertEquals("shop", HelpTopics.byName("ShOp").id());
        assertEquals("flamethrower", HelpTopics.byName("FLAMETHROWER").id());
        assertNull(HelpTopics.byName("nope"));
        assertNull(HelpTopics.byName(null));
    }

    @Test
    void playerTopicsExcludeAdmin() {
        assertTrue(HelpTopics.visible(false).stream().anyMatch(t -> t.id().equals("join")));
        assertTrue(HelpTopics.visible(false).stream().noneMatch(HelpTopics.Topic::admin));
        assertTrue(HelpTopics.visible(true).stream().anyMatch(HelpTopics.Topic::admin));
        assertEquals(HelpTopics.all().size(), HelpTopics.visible(true).size());
    }

    @Test
    void weaponTopicsKeepTheirContent() {
        HelpTopics.Topic weapons = HelpTopics.byName("weapons");
        assertTrue(weapons.lines().get(0).contains("M9 pistol"));
        HelpTopics.Topic flame = HelpTopics.byName("flamethrower");
        assertTrue(flame.lines().get(0).contains("spray flame"));
        HelpTopics.Topic grenade = HelpTopics.byName("grenade");
        assertTrue(grenade.lines().get(0).contains("explosive round"));
    }
}
