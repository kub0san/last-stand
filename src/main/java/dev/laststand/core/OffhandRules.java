package dev.laststand.core;

/** Offhand slot arithmetic for the bind surface, kept free of Bukkit so it can be unit-tested. */
public final class OffhandRules {
    /** Offhand index in a PlayerInventory: 0-8 hotbar, 9-35 main, 36-39 armor, 40 offhand. */
    public static final int SLOT = 40;

    private OffhandRules() {}

    /**
     * @param rawSlot a raw slot in an inventory view
     * @param topSize size of the open view's top inventory
     * @return whether the raw slot is the player's offhand
     */
    public static boolean isOffhandRawSlot(int rawSlot, int topSize) {
        return rawSlot == topSize + SLOT;
    }
}
