package dev.laststand.packet.outbound;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementHolder;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementDisplay;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementProgress;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementProgress.CriterionProgress;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementType;
import com.github.retrooper.packetevents.protocol.item.ItemStack;
import com.github.retrooper.packetevents.protocol.item.type.ItemType;
import com.github.retrooper.packetevents.protocol.item.type.ItemTypes;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAdvancements;
import dev.laststand.core.Advancement;
import dev.laststand.core.AdvancementCatalog;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Sends synthetic, client-only advancements as genuine advancement packets.
 *
 * <p>The definitions live in the {@code laststand} namespace and are never granted through
 * Bukkit's advancement API, so the server's advancement progress (and the vanilla lockout) is
 * untouched. Definitions are removed from the client after the toast and again on join, which
 * keeps a reconnecting client from accumulating stale synthetic entries.
 */
public final class AdvancementPacketSender {
    static final String NAMESPACE = "laststand";
    private static final long CLEANUP_DELAY_TICKS = 100L; // ~5s, after the toast has played

    private final Plugin plugin;

    public AdvancementPacketSender(Plugin plugin) {
        this.plugin = plugin;
    }

    /** Awards one advancement to a single client. */
    public void award(Player player, Advancement advancement) {
        if (player == null || !player.isOnline()) return;
        ResourceLocation id = id(advancement);
        long now = System.currentTimeMillis();
        AdvancementProgress progress = new AdvancementProgress(Map.of(
                advancement.criterion().name(), new CriterionProgress(now)));
        send(player, new WrapperPlayServerUpdateAdvancements(
                true,
                List.of(new AdvancementHolder(id, definition(advancement))),
                Set.of(),
                Map.of(id, progress),
                false));
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> remove(player, id), CLEANUP_DELAY_TICKS);
    }

    /** Removes one synthetic definition from a client. Does not touch server-side progress. */
    public void remove(Player player, ResourceLocation id) {
        if (player == null || !player.isOnline()) return;
        send(player, new WrapperPlayServerUpdateAdvancements(false, List.of(), Set.of(id), Map.of(), false));
    }

    /** Clears synthetic leftovers from a client (for example after a restart or a failed cleanup). */
    public void cleanup(Player player) {
        if (player == null || !player.isOnline()) return;
        // Run next tick so the player is fully connected when the packet is sent.
        plugin.getServer().getScheduler().runTask(plugin, () -> clearSynthetic(player));
    }

    private void clearSynthetic(Player player) {
        if (!player.isOnline()) return;
        Set<ResourceLocation> removed = new LinkedHashSet<>();
        for (Advancement advancement : AdvancementCatalog.all()) removed.add(id(advancement));
        send(player, new WrapperPlayServerUpdateAdvancements(false, List.of(), removed, Map.of(), false));
    }

    public static ResourceLocation id(Advancement advancement) {
        return new ResourceLocation(NAMESPACE, advancement.id());
    }

    /** Presentation data that does not require PacketEvents' runtime to build (unit-testable). */
    record Presentation(String title, String description, String icon, String criterion) {}

    static Presentation presentation(Advancement advancement) {
        return new Presentation(advancement.title(), advancement.description(),
                advancement.icon(), advancement.criterion().name());
    }

    static com.github.retrooper.packetevents.protocol.advancements.Advancement definition(Advancement advancement) {
        Presentation presentation = presentation(advancement);
        AdvancementDisplay display = new AdvancementDisplay(
                Component.text(presentation.title()),
                Component.text(presentation.description()),
                icon(presentation.icon()),
                AdvancementType.CHALLENGE,
                null,
                true,
                false,
                0f,
                0f);
        return new com.github.retrooper.packetevents.protocol.advancements.Advancement(
                id(advancement), display, List.of(presentation.criterion),
                List.of(List.of(presentation.criterion)), false);
    }

    private static ItemStack icon(String material) {
        ItemType type = switch (material) {
            case "IRON_SWORD" -> ItemTypes.IRON_SWORD;
            case "DIAMOND_SWORD" -> ItemTypes.DIAMOND_SWORD;
            case "SHIELD" -> ItemTypes.SHIELD;
            case "NETHERITE_CHESTPLATE" -> ItemTypes.NETHERITE_CHESTPLATE;
            case "GOLDEN_APPLE" -> ItemTypes.GOLDEN_APPLE;
            case "IRON_BLOCK" -> ItemTypes.IRON_BLOCK;
            case "NETHER_STAR" -> ItemTypes.NETHER_STAR;
            default -> null;
        };
        if (type == null) return ItemStack.EMPTY;
        return ItemStack.builder().type(type).amount(1).version(ClientVersion.getLatest()).build();
    }

    private void send(Player player, WrapperPlayServerUpdateAdvancements packet) {
        var api = PacketEvents.getAPI();
        if (api == null) return;
        try {
            api.getPlayerManager().sendPacket(player, packet);
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Could not send advancement packet to "
                    + player.getName() + ": " + e.getMessage());
        }
    }
}
