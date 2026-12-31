package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.laststand.core.AdvancementTracker;
import dev.laststand.core.Criterion;
import dev.laststand.packet.outbound.AdvancementPacketSender;
import dev.laststand.store.ProfileStore;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** saveAll must write the shared profiles.yml once per dawn/stop, and quit must evict the cache. */
class AdvancementsTest {

    private ProfileStore store;
    private AdvancementPacketSender sender;
    private Advancements advancements;

    @BeforeEach
    void setUp() {
        store = mock(ProfileStore.class);
        sender = mock(AdvancementPacketSender.class);
        when(store.saveAll(anyMap())).thenReturn(true);
        when(store.save(any(), any())).thenReturn(true);
        advancements = new Advancements(store, sender, true);
    }

    @SuppressWarnings("unchecked")
    private Map<UUID, AdvancementTracker.Progress> cache() throws Exception {
        Field f = Advancements.class.getDeclaredField("cache");
        f.setAccessible(true);
        return (Map<UUID, AdvancementTracker.Progress>) f.get(advancements);
    }

    @Test
    void saveAllWritesEveryCachedPlayerInOneFileRewrite() throws Exception {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        cache().put(a, AdvancementTracker.Progress.empty());
        cache().put(b, AdvancementTracker.Progress.empty());

        assertTrue(advancements.saveAll());

        ArgumentCaptor<Map<UUID, AdvancementTracker.Progress>> captor = ArgumentCaptor.forClass(Map.class);
        verify(store).saveAll(captor.capture());
        assertEquals(2, captor.getValue().size());
        // The batch path must not also save each player individually (the old O(N) rewrites).
        verify(store, never()).save(any(), any());
    }

    @Test
    void evictOnQuitRemovesEntryAndFinalSavePersistsIt() throws Exception {
        UUID id = UUID.randomUUID();
        cache().put(id, AdvancementTracker.Progress.empty());

        advancements.saveAndEvict(id);

        verify(store).save(any(), any());
        assertTrue(cache().isEmpty(), "quit must evict the cached progress (#146)");
    }

    @Test
    void saveAllOnEmptyCacheDoesNoWrite() {
        assertTrue(advancements.saveAll());
        verify(store, never()).saveAll(anyMap());
    }

    @Test
    void failedUnlockSaveNotifiesThePlayer() {
        when(store.load(any())).thenReturn(AdvancementTracker.Progress.empty());
        when(store.save(any(), any())).thenReturn(false);
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());

        // A huge kill count unlocks every KILLS advancement in one transition.
        advancements.record(player, Criterion.KILLS, 1_000_000);

        verify(player, times(1)).sendMessage(any(Component.class));
    }
}
