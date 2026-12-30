package dev.laststand.game;

import dev.laststand.core.PerkCategory;
import dev.laststand.core.PerkDef;
import dev.laststand.core.PerkProgression;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public final class PerkProfile {
    private long xp;
    private final Map<String, Integer> levels = new LinkedHashMap<>();
    private final String[] slots = new String[PerkProgression.SLOT_COUNT];

    public PerkProfile() {}

    public PerkProfile copy() {
        PerkProfile c = new PerkProfile();
        c.xp = xp;
        c.levels.putAll(levels);
        System.arraycopy(slots, 0, c.slots, 0, slots.length);
        return c;
    }

    public long xp() { return xp; }

    public void setXp(long value) { xp = Math.max(0, value); }

    public void addXp(long amount) { if (amount > 0) xp += amount; }

    public int playerLevel() { return PerkProgression.levelFor(xp); }

    public int pointsEarned() { return PerkProgression.pointsEarned(playerLevel()); }

    public int pointsSpent() {
        int spent = 0;
        for (int level : levels.values()) spent += PerkProgression.pointsSpentOn(level);
        return spent;
    }

    public int pointsAvailable() { return pointsEarned() - pointsSpent(); }

    public int perkLevel(String id) { return levels.getOrDefault(id, 0); }

    public Map<String, Integer> levels() { return Map.copyOf(levels); }

    public void putLevel(String id, int level) {
        if (level <= 0) levels.remove(id);
        else levels.put(id, level);
    }

    public boolean upgrade(String id) {
        Optional<PerkDef> def = PerkCatalogue.byId(id);
        if (def.isEmpty()) return false;
        int current = perkLevel(id);
        if (current >= def.get().maxLevel()) return false;
        if (PerkProgression.pointsCost(current + 1) > pointsAvailable()) return false;
        levels.put(id, current + 1);
        return true;
    }

    public int slotOf(String id) {
        for (int i = 0; i < slots.length; i++) {
            if (id.equals(slots[i])) return i;
        }
        return -1;
    }

    public boolean isEquipped(String id) { return slotOf(id) >= 0; }

    public String slot(int index) {
        return index >= 0 && index < slots.length ? slots[index] : null;
    }

    public void putSlot(int index, String id) {
        if (index >= 0 && index < slots.length) slots[index] = id;
    }

    public boolean isSlotUnlocked(int index) {
        return playerLevel() >= PerkProgression.slotUnlockLevel(index);
    }

    public int freeSlotFor(PerkCategory category) {
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == null && PerkProgression.slotCategory(i) == category && isSlotUnlocked(i)) return i;
        }
        return -1;
    }

    public boolean equip(int index, String id) {
        if (index < 0 || index >= slots.length || !isSlotUnlocked(index)) return false;
        PerkDef def = PerkCatalogue.byId(id).orElse(null);
        if (def == null || perkLevel(id) < 1) return false;
        if (def.category() != PerkProgression.slotCategory(index)) return false;
        int previous = slotOf(id);
        if (previous >= 0) slots[previous] = null;
        slots[index] = id;
        return true;
    }

    public void unequip(int index) {
        if (index >= 0 && index < slots.length) slots[index] = null;
    }

    public double strength(String id) {
        if (!isEquipped(id)) return 0;
        return PerkCatalogue.byId(id).map(d -> d.strength(perkLevel(id))).orElse(0.0);
    }

    public void repair() {
        if (xp < 0) xp = 0;
        levels.entrySet().removeIf(e -> {
            PerkDef def = PerkCatalogue.byId(e.getKey()).orElse(null);
            if (def == null || e.getValue() == null || e.getValue() < 1) return true;
            if (e.getValue() > def.maxLevel()) e.setValue(def.maxLevel());
            return false;
        });
        for (int i = 0; i < slots.length; i++) {
            String id = slots[i];
            if (id == null) continue;
            PerkDef def = PerkCatalogue.byId(id).orElse(null);
            boolean valid = def != null && perkLevel(id) >= 1
                    && def.category() == PerkProgression.slotCategory(i) && isSlotUnlocked(i);
            if (!valid) slots[i] = null;
        }
        for (int i = 0; i < slots.length; i++) {
            for (int j = i + 1; j < slots.length; j++) {
                if (slots[j] != null && slots[j].equals(slots[i])) slots[j] = null;
            }
        }
        while (pointsAvailable() < 0) {
            String target = null;
            int best = 0;
            for (Map.Entry<String, Integer> e : levels.entrySet()) {
                if (e.getValue() > best) {
                    best = e.getValue();
                    target = e.getKey();
                }
            }
            if (target == null) break;
            if (best <= 1) {
                levels.remove(target);
                int slot = slotOf(target);
                if (slot >= 0) slots[slot] = null;
            } else {
                levels.put(target, best - 1);
            }
        }
    }
}