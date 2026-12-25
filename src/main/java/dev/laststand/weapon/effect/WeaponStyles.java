package dev.laststand.weapon.effect;


/** One place for every weapon's visual/audio identity; add a new presets block per new gun. */
public final class WeaponStyles {
    private WeaponStyles() {}

    /** Gold sparks, light and fast. */
    public static final WeaponStyle M9 = new WeaponStyle.Builder("m9")
            .colors(0xFFF2B0, 0xFFB446, 0xD2641E, 0x5A321E)
            .tracer("tracer_m9", 0.85f, 8.0, 1.1)
            .muzzle("muzzle_flash", 0.38f)
            .impact("impact_spark", 0.55f)
            .fire("laststand:gun_m9", "item.crossbow.shoot", 0.85f, 1.55f)
            .reload("laststand:reload_pistol", "item.crossbow.loading_middle", 0.75f, 1.2f)
            .build();

    /** White-hot core with a heavy crimson tail. */
    public static final WeaponStyle M1911 = new WeaponStyle.Builder("m1911")
            .colors(0xFFF6DE, 0xFF7A3C, 0xB02A1C, 0x521A16)
            .tracer("tracer_m1911", 1.0f, 9.0, 1.4)
            .muzzle("muzzle_flash", 0.62f)
            .impact("impact_spark", 0.75f)
            .fire("laststand:gun_m1911", "item.crossbow.shoot", 0.95f, 1.15f)
            .reload("laststand:reload_pistol", "item.crossbow.loading_middle", 0.8f, 0.95f)
            .build();

    /** Rapid toxic-green embers; lighter particles so sprays stay readable. */
    public static final WeaponStyle SKORPION = new WeaponStyle.Builder("skorpion")
            .colors(0xF0FFD0, 0xA4F06A, 0x3E9C4E, 0x214A30)
            .tracer("tracer_skorpion", 0.72f, 10.0, 2.2)
            .muzzle("muzzle_flash", 0.34f)
            .impact("impact_spark", 0.42f)
            .fire("laststand:gun_skorpion", "item.crossbow.shoot", 0.75f, 1.85f)
            .reload("laststand:reload_smg", "item.crossbow.loading_middle", 0.8f, 1.35f)
            .build();

    /** Amber ordnance, a deep thump and a lingering smoke trail. */
    public static final WeaponStyle GRENADE = new WeaponStyle.Builder("grenade-launcher")
            .colors(0xFFE1A0, 0xF08228, 0x9A3A16, 0x4A2A20)
            .muzzle("muzzle_flash", 1.0f)
            .impact(null, 0f)
            .fire("laststand:launcher_fire", "entity.firework_rocket.blast", 1.0f, 0.65f)
            .reload("laststand:launcher_reload", "item.crossbow.loading_middle", 0.8f, 0.75f)
            .build();

    /** Compact single-shot 40mm launcher: sharper pop and a tighter, brighter flash. */
    public static final WeaponStyle M203 = new WeaponStyle.Builder("m203")
            .colors(0xFFEBC4, 0xFFA63C, 0xC24A1A, 0x422A20)
            .muzzle("muzzle_flash", 0.8f)
            .impact(null, 0f)
            .fire("laststand:gun_m203", "item.crossbow.shoot", 1.0f, 0.9f)
            .reload("laststand:reload_m203", "item.crossbow.loading_middle", 0.85f, 0.7f)
            .build();

    /** Shared blast identity for every explosive weapon: shockwave, fireball, embers, smoke. */
    public static final WeaponStyle EXPLOSION = new WeaponStyle.Builder("explosion")
            .colors(0xFFF6DC, 0xFFB23A, 0xC8461E, 0x3C2B24)
            .muzzle(null, 0f)
            .impact(null, 0f)
            .fire("laststand:explosion", "entity.generic.explode", 1.4f, 0.8f)
            .build();

    /** Hot white-orange cone with a continuously re-triggered roar. */
    public static final WeaponStyle FLAME = new WeaponStyle.Builder("flamethrower")
            .colors(0xFFF0B0, 0xFF8A2A, 0xC83614, 0x3A2420)
            .muzzle(null, 0f)
            .impact(null, 0f)
            .fire("laststand:flame_ignite", "item.firecharge.use", 0.8f, 0.8f)
            .reload("laststand:refuel", "block.iron_trapdoor.close", 0.7f, 0.85f)
            .ambient("laststand:flame_loop", 0.55f, 0.95f)
            .build();
}
