package dev.laststand.core;

/** Purchase decisions, kept free of Bukkit so they can be unit-tested. */
public final class ShopRules {
    private ShopRules() {}

    /** @return the refusal, or null when the player can pay */
    public static String money(int balance, int price) {
        return balance < price ? "Not enough money" : null;
    }

    /** @param worn helmet, chestplate, leggings, boots already worn
     *  @return the slots the armor set would fill, in the same order; all false when the set is already worn */
    public static boolean[] armorToFill(boolean[] worn) {
        boolean[] fill = new boolean[worn.length];
        for (int i = 0; i < worn.length; i++) fill[i] = !worn[i];
        return fill;
    }

    public static boolean any(boolean[] slots) {
        for (boolean slot : slots) if (slot) return true;
        return false;
    }
}
