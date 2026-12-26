package dev.laststand.game;

import dev.laststand.core.ShopCategory;
import dev.laststand.core.ShopOperation;
import dev.laststand.core.Ownership;
import org.bukkit.Material;

import java.util.*;
import java.util.stream.Collectors;

/** Authoritative shop catalogue. Stable IDs, config-overridable prices. */
public final class ShopCatalogue {
    private static final List<ShopItemDef> ITEMS = List.of(
        new ShopItemDef("planks", ShopCategory.BASE, "16 Oak Planks",
            "Wall off a lane between the horde and the core",
            Material.OAK_PLANKS, 16, 40, 20, Ownership.PERSONAL,
            Set.of(ShopOperation.PURCHASE, ShopOperation.SELL), null, 0),
        new ShopItemDef("cobble", ShopCategory.BASE, "16 Cobblestone",
            "Cheap, sturdy barricade blocks",
            Material.COBBLESTONE, 16, 90, 45, Ownership.PERSONAL,
            Set.of(ShopOperation.PURCHASE, ShopOperation.SELL), null, 0),
        new ShopItemDef("bricks", ShopCategory.BASE, "16 Stone Bricks",
            "Tougher walls for the late nights",
            Material.STONE_BRICKS, 16, 140, 70, Ownership.PERSONAL,
            Set.of(ShopOperation.PURCHASE, ShopOperation.SELL), null, 0),
        new ShopItemDef("repair", ShopCategory.BASE, "Repair Shop +100",
            "Patch the core back up by 100",
            Material.ANVIL, 1, 150, 0, Ownership.SHARED,
            Set.of(ShopOperation.PURCHASE), null, 0),
        new ShopItemDef("base_reinforce", ShopCategory.BASE, "Base Reinforcement",
            "Increase the base's maximum health",
            Material.IRON_BLOCK, 1, 200, 0, Ownership.SHARED,
            Set.of(ShopOperation.PURCHASE, ShopOperation.UPGRADE), "base_reinforce", 3),
        new ShopItemDef("arrows", ShopCategory.GUNS, "16 Arrows",
            "Ranged chip damage between waves",
            Material.ARROW, 16, 30, 15, Ownership.PERSONAL,
            Set.of(ShopOperation.PURCHASE, ShopOperation.SELL), null, 0),
        new ShopItemDef("m1911", ShopCategory.GUNS, "M1911",
            "Hard-hitting semi-auto pistol, cheap on ammo",
            Material.CROSSBOW, 1, 300, 0, Ownership.PERSONAL,
            Set.of(ShopOperation.PURCHASE), null, 0),
        new ShopItemDef("skorpion", ShopCategory.GUNS, "Skorpion",
            "Full-auto spray for close range",
            Material.CROSSBOW, 1, 450, 0, Ownership.PERSONAL,
            Set.of(ShopOperation.PURCHASE), null, 0),
        new ShopItemDef("grenade_launcher", ShopCategory.GUNS, "Grenade Launcher",
            "Explosive area damage for clustered zombies",
            Material.CROSSBOW, 1, 600, 0, Ownership.PERSONAL,
            Set.of(ShopOperation.PURCHASE), null, 0),
        new ShopItemDef("m203", ShopCategory.GUNS, "M203",
            "Single-shot 40mm launcher with high blast damage",
            Material.CROSSBOW, 1, 700, 0, Ownership.PERSONAL,
            Set.of(ShopOperation.PURCHASE), null, 0),
        new ShopItemDef("flamethrower", ShopCategory.GUNS, "Flamethrower",
            "Close-range fire for burning through hordes",
            Material.BLAZE_ROD, 1, 800, 0, Ownership.PERSONAL,
            Set.of(ShopOperation.PURCHASE), null, 0),
        new ShopItemDef("crossbow", ShopCategory.GUNS, "Crossbow",
            "Backup ranged fire for the team",
            Material.CROSSBOW, 1, 350, 0, Ownership.PERSONAL,
            Set.of(ShopOperation.PURCHASE), null, 0),
        new ShopItemDef("ammo", ShopCategory.GUNS, "Restock Ammo Box",
            "Refill the team's shared ammo supply",
            Material.CHEST, 1, 0, 0, Ownership.SHARED,
            Set.of(ShopOperation.PURCHASE), null, 0),
        new ShopItemDef("sword", ShopCategory.UTILITIES, "Iron Sword",
            "A reliable blade when they close in",
            Material.IRON_SWORD, 1, 300, 0, Ownership.PERSONAL,
            Set.of(ShopOperation.PURCHASE), null, 0),
        new ShopItemDef("armor", ShopCategory.UTILITIES, "Iron Armor Set",
            "Wear the set to survive more hits",
            Material.IRON_CHESTPLATE, 1, 500, 0, Ownership.PERSONAL,
            Set.of(ShopOperation.PURCHASE), null, 0),
        new ShopItemDef("build_tool", ShopCategory.UTILITIES, "Build Tool",
            "Place walls, ramps and floors as complete pieces",
            Material.STICK, 1, 200, 0, Ownership.PERSONAL,
            Set.of(ShopOperation.PURCHASE), null, 0),
        new ShopItemDef("bread", ShopCategory.MEDICINE, "4 Bread",
            "Heal a little on the run",
            Material.BREAD, 4, 20, 10, Ownership.PERSONAL,
            Set.of(ShopOperation.PURCHASE, ShopOperation.SELL), null, 0)
    );

    private ShopCatalogue() {}

    public static List<ShopItemDef> all() { return ITEMS; }

    public static List<ShopItemDef> byCategory(ShopCategory cat) {
        return ITEMS.stream().filter(i -> i.category() == cat).toList();
    }

    public static Optional<ShopItemDef> byId(String id) {
        return ITEMS.stream().filter(i -> i.id().equals(id)).findFirst();
    }
}