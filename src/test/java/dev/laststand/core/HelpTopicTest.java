package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class HelpTopicTest {
    @Test
    void byNameIsCaseInsensitive() {
        assertEquals(HelpTopic.SHOP, HelpTopic.byName("shop"));
        assertEquals(HelpTopic.SHOP, HelpTopic.byName("ShOp"));
        assertEquals(HelpTopic.FLAMETHROWER, HelpTopic.byName("FLAMETHROWER"));
        assertNull(HelpTopic.byName("nope"));
        assertNull(HelpTopic.byName(null));
    }

    @Test
    void playerTopicsExcludeAdmin() {
        assertTrue(HelpTopic.visible(false).contains(HelpTopic.JOIN));
        assertTrue(HelpTopic.visible(false).stream().noneMatch(HelpTopic::admin));
        assertTrue(HelpTopic.visible(true).stream().anyMatch(HelpTopic::admin));
        assertEquals(HelpTopic.values().length, HelpTopic.visible(true).size());
    }
}
