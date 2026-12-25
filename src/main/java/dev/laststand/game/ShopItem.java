package dev.laststand.game;

import org.bukkit.Material;

/** The shop's stock. Prices here are defaults; config shop.prices.<id> overrides them. */
enum ShopItem {
    PLANKS("16 oak planks", Material.OAK_PLANKS, 16, 40,
            "Wall off a lane between the horde and the core"),
    COBBLE("16 cobblestone", Material.COBBLESTONE, 16, 90,
            "Cheap, sturdy barricade blocks"),
    BRICKS("16 stone bricks", Material.STONE_BRICKS, 16, 140,
            "Tougher walls for the late nights"),
    ARROWS("16 arrows", Material.ARROW, 16, 30,
            "Ranged chip damage between waves"),
    BREAD("4 bread", Material.BREAD, 4, 20,
            "Heal a little on the run"),
    SWORD("Iron sword", Material.IRON_SWORD, 1, 300,
            "A reliable blade when they close in"),
    CROSSBOW("Crossbow", Material.CROSSBOW, 1, 350,
            "Backup ranged fire for the team"),
    M1911("M1911", Material.CROSSBOW, 1, 300,
            "Hard-hitting semi-auto pistol, cheap on ammo"),
    SKORPION("Skorpion", Material.CROSSBOW, 1, 450,
            "Full-auto spray for close range"),
    ARMOR("Iron armor set", Material.IRON_CHESTPLATE, 1, 500,
            "Wear the set to survive more hits"),
    REPAIR("Repair shop +100", Material.ANVIL, 1, 150,
            "Patch the core back up by 100"),
    AMMO("Restock the ammo box", Material.CHEST, 1, 0,
            "Refill the team's shared ammo supply");

    final String label;
    final String description;
    final Material icon;
    final int amount;
    final int price;

    ShopItem(String label, Material icon, int amount, int price, String description) {
        this.label = label;
        this.description = description;
        this.icon = icon;
        this.amount = amount;
        this.price = price;
    }
}
