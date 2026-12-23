package dev.laststand.core;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Player-placed blocks and the damage zombies have done to each. */
public final class PlacedBlocks {
    private final Map<BlockPos, Integer> damage = new LinkedHashMap<>();
    private long version;

    public void add(BlockPos p) { damage.put(p, 0); version++; }
    public void remove(BlockPos p) { damage.remove(p); version++; }
    public boolean contains(BlockPos p) { return damage.containsKey(p); }
    public int size() { return damage.size(); }
    public List<BlockPos> all() { return List.copyOf(damage.keySet()); }
    public void clear() { damage.clear(); version++; }

    /** Bumps on add, remove and clear, so persistence can skip unchanged writes. */
    public long version() { return version; }

    /** Adds one hit and returns the total, or 0 if the block is not tracked. */
    public int hit(BlockPos p) {
        Integer total = damage.computeIfPresent(p, (k, v) -> v + 1);
        return total == null ? 0 : total;
    }
}
