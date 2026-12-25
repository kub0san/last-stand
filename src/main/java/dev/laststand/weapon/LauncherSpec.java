package dev.laststand.weapon;

import dev.laststand.weapon.effect.WeaponStyle;
import dev.laststand.weapon.effect.WeaponStyles;

/** Per-launcher identity and defaults; config under {@code weapons.<configKey>} overrides the numbers. */
public record LauncherSpec(String id, String label, String configKey, String modelKey, WeaponStyle style,
                           double damage, double radius, double projectileSpeed, double knockback,
                           int cooldownTicks, int magazine, int reserve, double supplyPerRound,
                           double reloadSeconds) {
    /** Four-round launcher in the starting kit: steady area damage, cheaper ammo. */
    public static final LauncherSpec GRENADE = new LauncherSpec("grenade-launcher", "Grenade Launcher",
            "grenade-launcher", "grenade_launcher", WeaponStyles.GRENADE,
            45.0, 4.0, 1.25, 0.8, 30, 4, 12, 10.0, 2.5);

    /** Single-shot 40mm launcher: one round per reload, but a bigger and harder-hitting blast. */
    public static final LauncherSpec M203 = new LauncherSpec("m203", "M203", "m203", "m203",
            WeaponStyles.M203, 65.0, 5.5, 1.45, 1.0, 25, 1, 12, 14.0, 2.8);
}
