package dev.laststand.weapon;

import dev.laststand.core.WeaponVisuals;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

/** Shared look of the weapon items: palette, text style, pack models. */
public final class WeaponItems {
    static final TextColor ORDNANCE = TextColor.color(0xF08228);
    static final TextColor IGNITE = TextColor.color(0xFF5A36);
    static final TextColor MUTED = NamedTextColor.GRAY;

    private WeaponItems() {}

    static Component line(String text, TextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    static Component title(String text, TextColor color) {
        return line(text, color).decoration(TextDecoration.BOLD, true);
    }

    /** Lore: meter, count, then the control hints. */
    static List<Component> lore(String label, int value, int max, TextColor color, String... hints) {
        var lines = new java.util.ArrayList<Component>();
        lines.add(line(label + " ", MUTED).append(line(meter(value, max), color))
                .append(line(" " + value + "/" + max, NamedTextColor.WHITE)));
        for (String hint : hints) lines.add(line(hint, NamedTextColor.DARK_GRAY));
        return lines;
    }

    /** One diamond per round for small magazines, otherwise a 10 segment bar. */
    static String meter(int value, int max) {
        int segments = max > 0 && max <= 10 ? max : 10;
        return WeaponVisuals.meter(value, max, segments, '◆', '◇');
    }

    /** Runtime pack availability, set once from PackManager after startup; without it, custom
     *  item models render as missing textures, so we keep vanilla then. */
    private static volatile boolean runtimePackAvailable = true;

    public static void setRuntimePackAvailable(boolean available) { runtimePackAvailable = available; }

    /** Without the pack a custom item model renders as a missing texture, so keep vanilla then. */
    static boolean usesPack(Plugin plugin) {
        return plugin.getConfig().getBoolean("resource-pack.enabled", true) && runtimePackAvailable;
    }

    static void model(ItemMeta meta, NamespacedKey model, boolean usePack) {
        if (usePack) meta.setItemModel(model);
    }

    /** Drives the range_dispatch in the item definition (lit ammo/fuel lamps). */
    static void stage(ItemMeta meta, int value, int max) {
        var data = meta.getCustomModelDataComponent();
        data.setFloats(List.of((float) WeaponVisuals.stage(value, max)));
        meta.setCustomModelDataComponent(data);
    }
}
