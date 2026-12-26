package dev.laststand.packet.outbound;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementDisplay;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementHolder;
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
import dev.laststand.core.AdvancementTracker;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Sends synthetic, client-only advancements in the {@code laststand} namespace as genuine
 * advancement packets.
 *
 * <p>All catalog entries hang off a single {@code laststand:root} tab so they appear inside
 * Minecraft's built-in advancements screen ({@code L}) without touching server-side advancement
 * progress or interfering with {@code AdvancementLockout}. Call {@link #sync} on join (with
 * {@code showAdvancements = false}) to populate the tree with lifetime progress, then call
 * {@link #award} on live unlocks to trigger the toast and light up the node permanently.
 */
public final class AdvancementPacketSender {
    static final String NAMESPACE = "laststand";
    public static final ResourceLocation ROOT_ID = new ResourceLocation(NAMESPACE, "root");
    private static final String ROOT_CRITERION = "ROOT";
    // Verify exact path format against PacketEvents 2.15.1 on Paper 26.3 during playtest.
    private static final ResourceLocation ROOT_BACKGROUND =
            new ResourceLocation("minecraft", "textures/gui/advancements/backgrounds/stone.png");

    private static final Map<String, NodeLayout> LAYOUT = Map.of(
            "first_kill", new NodeLayout(ROOT_ID, 1.0f, -1.0f, AdvancementType.TASK),
            "kills_25", new NodeLayout(new ResourceLocation(NAMESPACE, "first_kill"), 2.0f, -1.0f, AdvancementType.GOAL),
            "boss_kill", new NodeLayout(new ResourceLocation(NAMESPACE, "kills_25"), 3.0f, -1.0f, AdvancementType.CHALLENGE),
            "nights_3", new NodeLayout(ROOT_ID, 1.0f, 0.0f, AdvancementType.TASK),
            "nights_15", new NodeLayout(new ResourceLocation(NAMESPACE, "nights_3"), 2.0f, 0.0f, AdvancementType.GOAL),
            "win", new NodeLayout(new ResourceLocation(NAMESPACE, "nights_15"), 3.0f, 0.0f, AdvancementType.CHALLENGE),
            "first_revive", new NodeLayout(ROOT_ID, 1.0f, 1.0f, AdvancementType.TASK));

    private final Plugin plugin;
    private final Set<UUID> syncedPlayers = ConcurrentHashMap.newKeySet();

    public AdvancementPacketSender(Plugin plugin) {
        this.plugin = plugin;
    }

    /** Visual placement for one node inside the LastStand advancements tab. */
    record NodeLayout(ResourceLocation parent, float x, float y, AdvancementType frame) {}

    /** Packet inputs kept free of PacketEvents runtime types for unit testing. */
    record AwardRequest(
            ResourceLocation id,
            ResourceLocation parent,
            String title,
            String description,
            String icon,
            String criterion,
            List<List<String>> requirements,
            AdvancementType frame,
            ResourceLocation background,
            float x,
            float y,
            boolean showToast,
            boolean reset,
            boolean showAdvancements) {}

    /** Packet inputs for a full tree sync on join. */
    record SyncRequest(
            List<AwardRequest> definitions,
            Map<ResourceLocation, String> awardedCriteria,
            boolean reset,
            boolean showAdvancements) {}

    /** Presentation data that does not require PacketEvents' runtime to build. */
    record Presentation(String title, String description, String icon, String criterion) {}

    static AwardRequest rootRequest() {
        return new AwardRequest(
                ROOT_ID,
                null,
                "Last Stand",
                "Survive the horde",
                "ZOMBIE_HEAD",
                ROOT_CRITERION,
                List.of(List.of(ROOT_CRITERION)),
                AdvancementType.TASK,
                ROOT_BACKGROUND,
                0.0f,
                0.0f,
                false,
                false,
                false);
    }

    static NodeLayout layout(Advancement advancement) {
        NodeLayout layout = LAYOUT.get(advancement.id());
        if (layout == null) {
            throw new IllegalStateException("Missing advancement layout for id: " + advancement.id());
        }
        return layout;
    }

    static AwardRequest request(Advancement advancement) {
        Presentation presentation = presentation(advancement);
        NodeLayout layout = layout(advancement);
        return new AwardRequest(
                id(advancement),
                layout.parent(),
                presentation.title(),
                presentation.description(),
                presentation.icon(),
                presentation.criterion(),
                List.of(List.of(presentation.criterion())),
                layout.frame(),
                null,
                layout.x(),
                layout.y(),
                true,
                false,
                true);
    }

    static List<AwardRequest> treeRequests() {
        List<AwardRequest> requests = new ArrayList<>();
        requests.add(rootRequest());
        for (Advancement advancement : AdvancementCatalog.all()) {
            requests.add(request(advancement));
        }
        return List.copyOf(requests);
    }

    static SyncRequest syncRequest(AdvancementTracker.Progress progress) {
        Map<ResourceLocation, String> awarded = new LinkedHashMap<>();
        awarded.put(ROOT_ID, ROOT_CRITERION);
        for (Advancement advancement : AdvancementCatalog.all()) {
            if (progress.unlocked(advancement.id())) {
                awarded.put(id(advancement), advancement.criterion().name());
            }
        }
        return new SyncRequest(treeRequests(), Map.copyOf(awarded), false, false);
    }

    /**
     * Populates the player's built-in advancements tab with the full {@code laststand:} tree and
     * their lifetime progress. Runs next tick so the client is ready to receive play packets.
     */
    public void sync(Player player, AdvancementTracker.Progress progress) {
        if (player == null || !player.isOnline()) return;
        UUID playerId = player.getUniqueId();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            SyncRequest sync = syncRequest(progress);
            ClientVersion version = recipientVersion(player);
            List<AdvancementHolder> holders = new ArrayList<>(sync.definitions().size());
            for (AwardRequest def : sync.definitions()) {
                holders.add(new AdvancementHolder(def.id(), definition(def, version)));
            }
            long now = System.currentTimeMillis();
            Map<ResourceLocation, AdvancementProgress> progressMap = new LinkedHashMap<>();
            sync.awardedCriteria().forEach((advId, criterion) ->
                    progressMap.put(advId, new AdvancementProgress(Map.of(criterion, new CriterionProgress(now)))));
            WrapperPlayServerUpdateAdvancements packet = new WrapperPlayServerUpdateAdvancements(
                    sync.reset(), holders, Set.of(), progressMap, sync.showAdvancements());
            if (send(player, packet)) {
                syncedPlayers.add(playerId);
            }
        });
    }

    /**
     * Awards one advancement to a single client. If the player already received the tree via
     * {@link #sync}, only the progress update is sent so the definition is never overwritten.
     */
    public void award(Player player, Advancement advancement) {
        if (player == null || !player.isOnline()) return;
        AwardRequest request = request(advancement);
        AdvancementProgress progress = new AdvancementProgress(Map.of(
                request.criterion(), new CriterionProgress(System.currentTimeMillis())));
        boolean alreadySynced = syncedPlayers.contains(player.getUniqueId());
        List<AdvancementHolder> added = alreadySynced
                ? List.of()
                : List.of(new AdvancementHolder(request.id(), definition(request, recipientVersion(player))));
        WrapperPlayServerUpdateAdvancements packet = new WrapperPlayServerUpdateAdvancements(
                request.reset(),
                added,
                Set.of(),
                Map.of(request.id(), progress),
                request.showAdvancements());
        send(player, packet);
    }

    /** Forgets per-session sync state when a player disconnects. */
    public void forget(UUID playerId) {
        syncedPlayers.remove(playerId);
    }

    /** Removes one synthetic definition from a client. Does not touch server-side progress. */
    public boolean remove(Player player, ResourceLocation id) {
        if (player == null || !player.isOnline()) return false;
        return send(player, removal(Set.of(id)));
    }

    /** Clears synthetic definitions from a client (used when advancements are disabled). */
    public void cleanup(Player player) {
        if (player == null || !player.isOnline()) return;
        syncedPlayers.remove(player.getUniqueId());
        plugin.getServer().getScheduler().runTask(plugin, () -> clearSynthetic(player));
    }

    private void clearSynthetic(Player player) {
        if (!player.isOnline()) return;
        Set<ResourceLocation> removed = new LinkedHashSet<>();
        removed.add(ROOT_ID);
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
                request.frame(),
                request.background(),
                request.showToast(),
                false,
                request.x(),
                request.y());
        return new com.github.retrooper.packetevents.protocol.advancements.Advancement(
                request.parent(), display, List.of(request.criterion()), request.requirements(), false);
    }

    private ClientVersion recipientVersion(Player player) {
        var api = PacketEvents.getAPI();
        if (api == null) return ClientVersion.getLatest();
        ClientVersion recipient = api.getPlayerManager().getClientVersion(player);
        ClientVersion server = api.getServerManager().getVersion().toClientVersion();
        ClientVersion resolved = resolveIconVersion(recipient, server != null ? server : ClientVersion.getLatest());
        if (resolved != recipient) {
            plugin.getLogger().log(Level.FINE, "Using server client version " + resolved
                    + " for advancement icon of " + player.getName() + " (recipient: " + recipient + ")");
        }
        return resolved;
    }

    static ClientVersion resolveIconVersion(ClientVersion recipient, ClientVersion serverFallback) {
        if (recipient != null && recipient != ClientVersion.UNKNOWN) return recipient;
        return serverFallback != null ? serverFallback : ClientVersion.getLatest();
    }

    private static ItemStack icon(String material, ClientVersion version) {
        ItemType type = switch (material) {
            case "ZOMBIE_HEAD" -> ItemTypes.ZOMBIE_HEAD;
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
