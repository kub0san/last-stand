package dev.laststand.weapon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.laststand.weapon.effect.WeaponStyles;
import org.junit.jupiter.api.Test;

/** Launcher defaults: M203 is the single-shot sidegrade with a bigger blast. */
class LauncherSpecTest {
    @Test
    void m203IsSingleShotWithAHarderBlast() {
        LauncherSpec grenade = LauncherSpec.GRENADE, m203 = LauncherSpec.M203;
        assertEquals(1, m203.magazine());
        assertEquals(12, m203.reserve());
        assertTrue(m203.damage() > grenade.damage());
        assertTrue(m203.radius() > grenade.radius());
        assertTrue(m203.reloadSeconds() > grenade.reloadSeconds());
        assertNotNull(m203.style());
        assertNotNull(m203.modelKey());
    }

    @Test
    void sharedExplosionStyleIsConfigured() {
        assertNotNull(WeaponStyles.EXPLOSION.fireSound());
        assertEquals("laststand:explosion", WeaponStyles.EXPLOSION.fireSound());
    }
}
