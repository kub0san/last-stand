package dev.laststand.game;

import org.bukkit.Material;

/** The shop's stock. Prices here are defaults; config shop.prices.<id> overrides them. */
enum ShopItem {
    PLANKS("16 oak planks", Material.OAK_PLANKS, 16, 40),
    COBBLE("16 cobblestone", Material.COBBLESTONE, 16, 90),
    BRICKS("16 stone bricks", Material.STONE_BRICKS, 16, 140),
    ARROWS("16 arrows", Material.ARROW, 16, 30),
    BREAD("4 bread", Material.BREAD, 4, 20),
    SWORD("Iron sword", Material.IRON_SWORD, 1, 300),
    CROSSBOW("Crossbow", Material.CROSSBOW, 1, 350),
    ARMOR("Iron armor set", Material.IRON_CHESTPLATE, 1, 500),
    REPAIR("Repair shop +100", Material.ANVIL, 1, 150);

    final String label;
    final Material icon;
    final int amount;
    final int price;

    ShopItem(String label, Material icon, int amount, int price) {
        this.label = label;
        this.icon = icon;
        this.amount = amount;
        this.price = price;
    }
}
