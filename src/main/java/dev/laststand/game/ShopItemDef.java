package dev.laststand.game;

import dev.laststand.core.ShopCategory;
import dev.laststand.core.ShopOperation;
import dev.laststand.core.Ownership;
import org.bukkit.Material;

import java.util.Set;

/** Stable item definition. Authoritative catalogue entry. */
public record ShopItemDef(
        String id,
        ShopCategory category,
        String displayName,
        String description,
        Material icon,
        int amount,
        int defaultPrice,
        int saleValue,
        Ownership ownership,
        Set<ShopOperation> operations,
        String upgradeTrackId,
        int maxUpgradeLevel
) {
    public boolean supports(ShopOperation op) {
        return operations.contains(op);
    }
}