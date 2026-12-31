package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/** Config-backed Base Reinforcement upgrade costs (#128). */
class ShopPricingTest {

    @Test
    void builtInTableMatchesHistoricalHardcodedValues() {
        YamlConfiguration cfg = new YamlConfiguration();
        assertEquals(200, ShopPricing.upgradePrice(cfg, "base_reinforce", 1));
        assertEquals(350, ShopPricing.upgradePrice(cfg, "base_reinforce", 2));
        assertEquals(500, ShopPricing.upgradePrice(cfg, "base_reinforce", 3));
    }

    @Test
    void levelOneHonoursLegacyShopPriceKeySoBothButtonsMatch() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("shop.prices.base_reinforce", 250);
        // Purchase button charges shopPrice(base_reinforce, 200) = 250; Upgrade level 1 must match.
        assertEquals(250, ShopPricing.upgradePrice(cfg, "base_reinforce", 1));
        // Higher levels keep their own table/defaults.
        assertEquals(350, ShopPricing.upgradePrice(cfg, "base_reinforce", 2));
    }

    @Test
    void explicitUpgradeCostOverridesEverything() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("shop.prices.base_reinforce", 250);
        cfg.set("shop.upgrade-costs.base_reinforce.1", 180);
        cfg.set("shop.upgrade-costs.base_reinforce.2", 400);
        assertEquals(180, ShopPricing.upgradePrice(cfg, "base_reinforce", 1));
        assertEquals(400, ShopPricing.upgradePrice(cfg, "base_reinforce", 2));
    }

    @Test
    void unknownTrackUsesGenericDefaultAndNeverNegative() {
        YamlConfiguration cfg = new YamlConfiguration();
        assertEquals(200, ShopPricing.upgradePrice(cfg, "other_track", 1));
        cfg.set("shop.upgrade-costs.other_track.1", -50);
        assertEquals(0, ShopPricing.upgradePrice(cfg, "other_track", 1));
    }
}
