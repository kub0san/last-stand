package dev.laststand.core;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Per-player cash for one match. */
public final class Wallet {
    private final Map<UUID, Integer> cash = new HashMap<>();

    public int balance(UUID id) { return cash.getOrDefault(id, 0); }

    public void add(UUID id, int amount) { cash.merge(id, Math.max(0, amount), Integer::sum); }

    /** @return false, changing nothing, when the player cannot afford it */
    public boolean spend(UUID id, int price) {
        if (price < 0 || balance(id) < price) return false;
        cash.put(id, balance(id) - price);
        return true;
    }

    public void clear() { cash.clear(); }
}
