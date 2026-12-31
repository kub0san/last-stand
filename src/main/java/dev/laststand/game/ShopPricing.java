package dev.laststand.game;

import org.bukkit.configuration.Configuration;

/**
 * Config-backed shop pricing rules. Kept free of Game/Bukkit-runtime state so the price table can
 * be unit-tested against a plain {@link org.bukkit.configuration.file.YamlConfiguration}.
 *
 * <p>Upgrade costs live under {@code shop.upgrade-costs.<track>.<level>}. For Base Reinforcement
 * level 1 the legacy {@code shop.prices.base_reinforce} key remains the price shared with the
 * Purchase button, so the two level-1 entry points can never charge different amounts (#128).
 */
final class ShopPricing {
    static final int REINFORCE_LEVEL_1 = 200;
    static final int REINFORCE_LEVEL_2 = 350;
    static final int REINFORCE_LEVEL_3 = 500;
    static final int DEFAULT_UPGRADE = 200;

    private ShopPricing() {}

    /** Built-in Base Reinforcement cost for the given upgrade level (1-based). */
    static int defaultReinforceCost(int level) {
        return switch (level) {
            case 2 -> REINFORCE_LEVEL_2;
            case 3 -> REINFORCE_LEVEL_3;
            default -> REINFORCE_LEVEL_1;
        };
    }

    /**
     * Resolves an upgrade cost.
     *
     * @param cfg    the live config (or a test YamlConfiguration)
     * @param track  upgrade track id (e.g. {@code base_reinforce})
     * @param level  1-based target level
     */
    static int upgradePrice(Configuration cfg, String track, int level) {
        int fallback;
        if ("base_reinforce".equals(track)) {
            fallback = defaultReinforceCost(level);
            if (level == 1) {
                // Same key the Purchase button uses via Game.shopPrice(...), keeping both paths equal.
                fallback = cfg.getInt("shop.prices.base_reinforce", REINFORCE_LEVEL_1);
            }
        } else {
            fallback = DEFAULT_UPGRADE;
        }
        int value = cfg.getInt("shop.upgrade-costs." + track + "." + level, fallback);
        return Math.max(0, value);
    }
}
