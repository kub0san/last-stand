package dev.laststand.game;

import dev.laststand.core.PerkCategory;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * A player's selected perk loadout: one perk ID per category.
 * This is the live profile state, persisted between sessions.
 */
public final class PerkProfile {
    private final Map<PerkCategory, String> selections = new EnumMap<>(PerkCategory.class);

    public PerkProfile() {}

    public PerkProfile(Map<PerkCategory, String> selections) {
        this.selections.putAll(selections);
    }

    /** @return the selected perk ID for a category, or null if none selected */
    public String selection(PerkCategory cat) { return selections.get(cat); }

    /** Set the selected perk for a category. null clears the selection. */
    public void select(PerkCategory cat, String perkId) {
        if (perkId == null) selections.remove(cat);
        else selections.put(cat, perkId);
    }

    /** @return true when every category has a selection */
    public boolean complete() {
        for (PerkCategory cat : PerkCategory.values()) {
            if (!selections.containsKey(cat)) return false;
        }
        return true;
    }

    public Map<PerkCategory, String> selections() { return new EnumMap<>(selections); }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PerkProfile p)) return false;
        return Objects.equals(selections, p.selections);
    }

    @Override
    public int hashCode() { return Objects.hash(selections); }
}