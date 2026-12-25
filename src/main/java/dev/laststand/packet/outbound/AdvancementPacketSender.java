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
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Sends synthetic, client-only advancements as genuine advancement packets.
 *
 * <p>The definitions live in the {@code laststand} namespace and are never granted through
 * Bukkit's advancement API, so the server's advancement progress (and the vanilla lockout) is
 * untouched. They are root advancements (no parent) sent as incremental updates, never resets,
 * so unlocking one cannot clear the client's existing advancement state. Icons are built for
 * each recipient's PacketEvents client version (falling back to the server version when the
 * recipient version is unknown), and cleanup is only scheduled after a successful submission
 * (PacketEvents accepted the packet; delivery/rendering is not confirmed).
 * Definitions are removed from the client after the toast and again on join, which keeps a
 * reconnecting client from accumulating stale synthetic entries.
 */
public final class AdvancementPacketSender {
    static final String NAMESPACE = "laststand";
    private static final long CLEANUP_DELAY_TICKS = 100L; // ~5s, after the toast has played

    private final Plugin plugin;

    public AdvancementPacketSender(Plugin plugin) {
        this.plugin = plugin;
    }

    /** Packet inputs for one synthetic award, kept free of PacketEvents runtime types so the
     *  protocol-critical values (root parent, incremental reset/show flags) are unit-testable. */
    record AwardRequest(
            ResourceLocation id,
            ResourceLocation parent,
            String title,
            String description,
            String icon,
            String criterion,
            List<List<String>> requirements,
            boolean reset,
            boolean showAdvancements) {}

    static AwardRequest request(Advancement advancement) {
        Presentation presentation = presentation(advancement);
        return new AwardRequest(id(advancement), null, presentation.title(), presentation.description(),
                presentation.icon(), presentation.criterion(), List.of(List.of(presentation.criterion())),
                false, true);
    }

    /** Awards one advancement to a single client as an incremental, root advancement. */
    public void award(Player player, Advancement advancement) {
        if (player == null || !player.isOnline()) return;
        AwardRequest request = request(advancement);
        ClientVersion version = recipientVersion(player);
        AdvancementProgress progress = new AdvancementProgress(Map.of(
                request.criterion(), new CriterionProgress(System.currentTimeMillis())));
        WrapperPlayServerUpdateAdvancements packet = new WrapperPlayServerUpdateAdvancements(
                // (reset, addedAdvancements, removedAdvancements, progress, showAdvancements)
                request.reset(),
                List.of(new AdvancementHolder(request.id(), definition(request, version))),
                Set.of(),
                Map.of(request.id(), progress),
                request.showAdvancements());
        if (send(player, packet)) {
            plugin.getServer().getScheduler().runTaskLater(
                    plugin, () -> remove(player, request.id()), CLEANUP_DELAY_TICKS);
        }
    }

    private ClientVersion recipientVersion(Player player) {
        var api = PacketEvents.getAPI();
        if (api == null) return ClientVersion.getLatest(); // unreachable: PacketEvents is a hard dependency
        ClientVersion recipient = api.getPlayerManager().getClientVersion(player);
        ClientVersion server = api.getServerManager().getVersion().toClientVersion();
        ClientVersion resolved = resolveIconVersion(recipient, server != null ? server : ClientVersion.getLatest());
        if (resolved != recipient) {
            plugin.getLogger().log(Level.FINE, "Using server client version " + resolved
                    + " for advancement icon of " + player.getName() + " (recipient: " + recipient + ")");
        }
        return resolved;
    }

    /**
     * Unknown or not-yet-known recipient versions fall back to the server version; the packet is
     * encoded for the server, so that is the safe baseline. {@link #getLatest()} is only a last
     * resort when even the server version is unavailable.
     */
    static ClientVersion resolveIconVersion(ClientVersion recipient, ClientVersion serverFallback) {
        if (recipient != null && recipient != ClientVersion.UNKNOWN) return recipient;
        return serverFallback != null ? serverFallback : ClientVersion.getLatest();
    }

    /** Removes one synthetic definition from a client. Does not touch server-side progress. */
    public boolean remove(Player player, ResourceLocation id) {
        if (player == null || !player.isOnline()) return false;
        return send(player, removal(Set.of(id)));
    }

    /** Clears synthetic leftovers from a client (for example after a restart or a failed cleanup). */
    public void cleanup(Player player) {
        if (player == null || !player.isOnline()) return;
        // Run next tick so the player is fully connected when the packet is sent.
        plugin.getServer().getScheduler().runTask(plugin, () -> clearSynthetic(player));
    }

    private void clearSynthetic(Player player) {
        if (!player.isOnline()) return;
        // Covers the current catalog. If IDs are ever retired, version the namespace or track
        // the ids sent during the connection so old definitions can still be removed.
        Set<ResourceLocation> removed = new LinkedHashSet<>();
        for (Advancement advancement : AdvancementCatalog.all()) removed.add(id(advancement));
        send(player, removal(removed));
    }

    private static WrapperPlayServerUpdateAdvancements removal(Set<ResourceLocation> removed) {
        // (reset, addedAdvancements, removedAdvancements, progress, showAdvancements)
        return new WrapperPlayServerUpdateAdvancements(false, List.of(), removed, Map.of(), false);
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

    static com.github.retrooper.packetevents.protocol.advancements.Advancement definition(
            AwardRequest request, ClientVersion version) {
        AdvancementDisplay display = new AdvancementDisplay(
                Component.text(request.title()),
                Component.text(request.description()),
                icon(request.icon(), version),
                AdvancementType.CHALLENGE,
                null,
                true,
                false,
                0f,
                0f);
        // Advancement's first constructor argument is the parent; AdvancementHolder carries the id.
        return new com.github.retrooper.packetevents.protocol.advancements.Advancement(
                request.parent(), display, List.of(request.criterion()), request.requirements(), false);
    }

    private static ItemStack icon(String material, ClientVersion version) {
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
        // Build for the recipient's client version (or the server fallback), not the latest release.
        return ItemStack.builder().type(type).amount(1).version(version).build();
    }

    private boolean send(Player player, WrapperPlayServerUpdateAdvancements packet) {
        var api = PacketEvents.getAPI();
        if (api == null) {
            plugin.getLogger().warning("PacketEvents API unavailable; could not send advancement to "
                    + player.getName());
            return false;
        }
        try {
            api.getPlayerManager().sendPacket(player, packet);
            return true;
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Could not send advancement packet to " + player.getName(), e);
            return false;
        }
    }
}
