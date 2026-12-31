package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.store.StateStore;
import dev.laststand.store.WorldResolver;
import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ParticipantTest {
    @TempDir File dataFolder;

    /**
     * Mirrors Game.start's production backup sequence exactly: capture every participant, write
     * the batch atomically, and only then install the captured state on each Participant.
     */
    private static boolean backupForStart(Participant p, StateStore store) {
        StateStore.PlayerSave save = p.capture();
        if (!store.savePlayers(List.of(save))) return false;
        p.installSaved(save);
        return true;
    }

    @Test
    void saveLeavesInventoryWhenBackupWriteFails() {
        StateStore failing = failingStore();
        FakePlayer player = fakePlayer();

        Participant p = new Participant(player.player, failing);

        assertFalse(backupForStart(p, failing), "a failed backup must be reported");
        assertEquals(0, player.clears(), "the live inventory must not be cleared when the backup failed");
    }

    @Test
    void failedSaveKeepsPreviousEntryAndLeavesLiveInventoryAlone() {
        StateStore live = store();
        FakePlayer first = fakePlayer();
        assertTrue(backupForStart(new Participant(first.player, live), live));

        StateStore failing = failingStore();
        FakePlayer second = fakePlayer();
        Participant p = new Participant(second.player, failing);

        assertFalse(backupForStart(p, failing), "the second backup must fail");
        assertEquals(0, second.clears(), "the live inventory must not be cleared when the backup failed");
        assertNotNull(failing.player(first.id), "the previous backup must remain in memory");
        assertFalse(failing.removePlayer(first.id), "removal must also report failure");
        assertNotNull(failing.player(first.id), "the previous backup must survive a failed removal");
    }

    @Test
    void restoreKeepsBackupWhenTeleportFailsAndRetriesAfterwards() {
        StateStore store = store();
        FakePlayer player = fakePlayer();

        Participant p = new Participant(player.player, store);
        assertTrue(backupForStart(p, store), "the first backup should succeed");
        assertEquals(0, player.clears(), "saving must not clear the live inventory before it is confirmed");
        p.clearInventory();
        assertEquals(1, player.clears());
        assertNotNull(store.player(player.id), "a backup entry should exist after a successful save");

        player.teleportOk = false;
        assertFalse(p.restoreTo(null), "a failed teleport must not remove the backup");
        assertNotNull(store.player(player.id), "the backup must survive a failed restore");
        assertEquals(2, player.clears(), "restore replaces the live inventory before the teleport attempt");

        player.teleportOk = true;
        assertTrue(p.restoreTo(null), "the retry should restore and remove the backup");
        assertNull(store.player(player.id), "the backup is removed only after a successful restore");
    }

    @Test
    void restoreToLobbyUsesDestinationAndKeepsBackupOnFailure() {
        StateStore store = store();
        FakePlayer player = fakePlayer();
        Participant p = new Participant(player.player, store);
        assertTrue(backupForStart(p, store));
        p.clearInventory();

        World lobbyWorld = world("laststand_lobby");
        Location lobby = new Location(lobbyWorld, 0.5, 64, 0.5);
        player.teleportOk = false;
        assertFalse(p.restoreTo(lobby), "a failed lobby teleport must keep the backup");
        assertNotNull(store.player(player.id));
        assertEquals(lobby, player.teleportedTo);

        player.teleportOk = true;
        assertTrue(p.restoreTo(lobby), "the retry should restore to the lobby and remove the backup");
        assertNull(store.player(player.id));
        assertEquals(lobby, player.teleportedTo);
    }

    @Test
    void recoveryUsesExplicitDestination() {
        StateStore store = store();
        FakePlayer player = fakePlayer();
        assertTrue(seedBackup(store, player));

        Location lobby = new Location(world("laststand_lobby"), 0.5, 64, 0.5);
        RecoveryCoordinator coordinator = new RecoveryCoordinator(store, "00000000-0000-0000-0000-00000000000a");
        assertEquals(RecoveryCoordinator.Result.OK, coordinator.recover(player.player, lobby));
        assertEquals(lobby, player.teleportedTo);
        assertNull(store.player(player.id));
        assertNull(store.pendingBootId(player.id));
    }

    @Test
    void recoveryAppliesPersistedAttributeBaselinesBeforeSave() {
        StateStore store = store();
        FakePlayer player = fakePlayer();
        // A backup taken after the pre-match baseline was captured (Reinforced/Quickstep values are
        // the *original* baselines here; the crash-compounding fix persists and restores them).
        StateStore.PlayerSave save = new StateStore.PlayerSave(player.id, new ItemStack[41],
                player.location, GameMode.SURVIVAL, 26.0, 0.3f);
        assertTrue(store.savePlayers(List.of(save)));

        double[] restoredHealth = {Double.NaN};
        float[] restoredSpeed = {Float.NaN};
        RecoveryCoordinator.AttributeReset reset = (p, healthBase, walkSpeed) -> {
            restoredHealth[0] = healthBase;
            restoredSpeed[0] = walkSpeed;
        };
        RecoveryCoordinator coordinator = new RecoveryCoordinator(store,
                "00000000-0000-0000-0000-00000000000a", reset);

        Location lobby = new Location(world("laststand_lobby"), 0.5, 64, 0.5);
        assertEquals(RecoveryCoordinator.Result.OK, coordinator.recover(player.player, lobby));
        assertEquals(26.0, restoredHealth[0], 0.0001, "persisted max-health base must be restored");
        assertEquals(0.3f, restoredSpeed[0], 0.0001f, "persisted walk speed must be restored");
    }

    @Test
    void keepsBackupWhenWorldIsUnloaded() {
        Parts parts = parts();
        StateStore store = new StateStore(parts.file(), parts.logger(), name -> null);
        FakePlayer player = fakePlayer();

        Participant p = new Participant(player.player, store);
        assertTrue(backupForStart(p, store));
        p.clearInventory();
        assertFalse(p.restoreTo(null), "an unloaded world must not count as a successful restore");
        assertNotNull(store.player(player.id), "the backup must survive an unloaded world");
    }

    @Test
    void failedDeletionPendsRecoveryAndSkipsReapplyUntilRemovalSucceeds() {
        FailingRemoveStore store = failingRemoveStore();
        FakePlayer player = fakePlayer();
        assertTrue(seedBackup(store, player));

        RecoveryCoordinator coordinator = new RecoveryCoordinator(store, "00000000-0000-0000-0000-00000000000a");
        assertEquals(RecoveryCoordinator.Result.PENDING, coordinator.recover(player.player));
        assertNotNull(store.player(player.id), "the backup must survive a failed deletion");
        assertEquals("00000000-0000-0000-0000-00000000000a", store.pendingBootId(player.id));
        int clearsAfterApply = player.clears();

        player.clearInventory(); // newer state while recovery is pending
        assertTrue(player.clears() > clearsAfterApply);

        assertEquals(RecoveryCoordinator.Result.PENDING, coordinator.recover(player.player));
        assertEquals(clearsAfterApply + 1, player.clears(),
                "same-boot pending recovery must not reapply the stale backup");

        store.failRemoval = false;
        assertEquals(RecoveryCoordinator.Result.OK, coordinator.recover(player.player));
        assertNull(store.player(player.id));
        assertNull(store.pendingBootId(player.id));
        assertEquals(clearsAfterApply + 1, player.clears(),
                "successful removal must not reapply the backup");
    }

    @Test
    void failedApplyReturnsFailedAndKeepsBackup() {
        StateStore store = store();
        FakePlayer player = fakePlayer();
        player.teleportOk = false;
        assertTrue(seedBackup(store, player));

        RecoveryCoordinator coordinator = new RecoveryCoordinator(store, "00000000-0000-0000-0000-00000000000a");
        assertEquals(RecoveryCoordinator.Result.FAILED, coordinator.recover(player.player));
        assertNotNull(store.player(player.id), "the backup must survive a failed apply");
        // PREPARED marker may remain; it is safe because resume replays the backup.
        StateStore.RecoveryMarker marker = store.recoveryMarker(player.id);
        assertTrue(marker == null || marker.stage() == StateStore.RecoveryStage.PREPARED);
    }

    @Test
    void newBootDoesNotReapplyAppliedRecovery() {
        FailingRemoveStore store = failingRemoveStore();
        FakePlayer player = fakePlayer();
        assertTrue(seedBackup(store, player));

        RecoveryCoordinator first = new RecoveryCoordinator(store, "00000000-0000-0000-0000-00000000000a");
        assertEquals(RecoveryCoordinator.Result.PENDING, first.recover(player.player));
        int clearsAfterApply = player.clears();

        player.clearInventory(); // simulate state after restart/lost inventory
        store.failRemoval = false;
        RecoveryCoordinator second = new RecoveryCoordinator(store, "00000000-0000-0000-0000-00000000000b");
        assertEquals(RecoveryCoordinator.Result.OK, second.recover(player.player));
        assertEquals(clearsAfterApply + 1, player.clears(),
                "APPLIED recovery must not reapply the stale backup after restart");
        assertNull(store.player(player.id));
        assertNull(store.pendingBootId(player.id));
    }

    @Test
    void restartAfterPreparedResumesRecovery() {
        StateStore store = store();
        FakePlayer player = fakePlayer();
        assertTrue(seedBackup(store, player));
        assertTrue(store.markRecovery(player.id, StateStore.RecoveryStage.PREPARED, "00000000-0000-0000-0000-00000000000a"));

        RecoveryCoordinator second = new RecoveryCoordinator(store, "00000000-0000-0000-0000-00000000000b");
        assertEquals(RecoveryCoordinator.Result.OK, second.recover(player.player));
        assertNull(store.player(player.id));
        assertNull(store.pendingBootId(player.id));
        assertTrue(player.clears() > 0, "PREPARED recovery must be resumed");
    }

    @Test
    void orphanedMarkerIsCleared() {
        StateStore store = store();
        FakePlayer player = fakePlayer();
        assertTrue(store.markRecovery(player.id, StateStore.RecoveryStage.APPLIED, "00000000-0000-0000-0000-0000000000c1"));

        RecoveryCoordinator coordinator = new RecoveryCoordinator(store, "00000000-0000-0000-0000-0000000000c2");
        assertEquals(RecoveryCoordinator.Result.OK, coordinator.recover(player.player));
        assertNull(store.recoveryMarker(player.id));
    }

    @Test
    void legacyMarkerSameBootDoesNotReapply() throws Exception {
        Parts parts = parts();
        File file = parts.file();
        StateStore store = new StateStore(file, parts.logger(), parts.worlds());
        FakePlayer player = fakePlayer();
        assertTrue(seedBackup(store, player));
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        y.set("recovery-pending." + player.id, "00000000-0000-0000-0000-00000000000a"); // legacy plain boot id
        y.save(file);
        store = new StateStore(file, parts.logger(), parts.worlds());

        player.clearInventory();
        int clearsBefore = player.clears();
        RecoveryCoordinator coordinator = new RecoveryCoordinator(store, "00000000-0000-0000-0000-00000000000a");
        assertEquals(RecoveryCoordinator.Result.OK, coordinator.recover(player.player));
        assertEquals(clearsBefore, player.clears(), "same-boot legacy marker must not reapply stale backup");
        assertNull(store.player(player.id));
        assertNull(store.pendingBootId(player.id));
    }

    @Test
    void legacyMarkerDifferentBootReapplies() throws Exception {
        Parts parts = parts();
        File file = parts.file();
        StateStore store = new StateStore(file, parts.logger(), parts.worlds());
        FakePlayer player = fakePlayer();
        assertTrue(seedBackup(store, player));
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        y.set("recovery-pending." + player.id, "00000000-0000-0000-0000-0000000000c1");
        y.save(file);
        store = new StateStore(file, parts.logger(), parts.worlds());

        player.clearInventory();
        RecoveryCoordinator coordinator = new RecoveryCoordinator(store, "00000000-0000-0000-0000-0000000000c2");
        assertEquals(RecoveryCoordinator.Result.OK, coordinator.recover(player.player));
        assertNull(store.player(player.id));
        assertTrue(player.clears() > 1, "new boot must reapply legacy pending recovery");
    }

    @Test
    void malformedMarkerIsTreatedAsResumeNotApplied() throws Exception {
        Parts parts = parts();
        File file = parts.file();
        StateStore store = new StateStore(file, parts.logger(), parts.worlds());
        FakePlayer player = fakePlayer();
        assertTrue(seedBackup(store, player));
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        y.set("recovery-pending." + player.id, "BROKEN:boot-x:???");
        y.save(file);
        store = new StateStore(file, parts.logger(), parts.worlds());

        player.clearInventory();
        RecoveryCoordinator coordinator = new RecoveryCoordinator(store, "00000000-0000-0000-0000-0000000000c2");
        assertEquals(RecoveryCoordinator.Result.OK, coordinator.recover(player.player));
        assertNull(store.player(player.id));
        assertTrue(player.clears() > 1, "malformed marker must not skip reapply");
    }

    @Test
    void malformedAppliedEmptyBootIdIsResumed() throws Exception {
        Parts parts = parts();
        StateStore store = new StateStore(parts.file(), parts.logger(), parts.worlds());
        FakePlayer player = fakePlayer();
        assertTrue(seedBackup(store, player));
        YamlConfiguration y = YamlConfiguration.loadConfiguration(parts.file());
        y.set("recovery-pending." + player.id, "APPLIED:");
        y.save(parts.file());
        store = new StateStore(parts.file(), parts.logger(), parts.worlds());

        player.clearInventory();
        RecoveryCoordinator coordinator = new RecoveryCoordinator(store, UUID.randomUUID().toString());
        assertEquals(RecoveryCoordinator.Result.OK, coordinator.recover(player.player));
        assertNull(store.player(player.id));
        assertTrue(player.clears() > 1, "APPLIED: must not be treated as successfully applied");
    }

    @Test
    void malformedAppliedInvalidBootIdIsResumed() throws Exception {
        Parts parts = parts();
        StateStore store = new StateStore(parts.file(), parts.logger(), parts.worlds());
        FakePlayer player = fakePlayer();
        assertTrue(seedBackup(store, player));
        YamlConfiguration y = YamlConfiguration.loadConfiguration(parts.file());
        y.set("recovery-pending." + player.id, "APPLIED:not-a-uuid");
        y.save(parts.file());
        store = new StateStore(parts.file(), parts.logger(), parts.worlds());

        player.clearInventory();
        RecoveryCoordinator coordinator = new RecoveryCoordinator(store, UUID.randomUUID().toString());
        assertEquals(RecoveryCoordinator.Result.OK, coordinator.recover(player.player));
        assertNull(store.player(player.id));
        assertTrue(player.clears() > 1, "APPLIED:not-a-uuid must not be treated as successfully applied");
    }

    @Test
    void malformedPreparedEmptyBootIdIsResumed() throws Exception {
        Parts parts = parts();
        StateStore store = new StateStore(parts.file(), parts.logger(), parts.worlds());
        FakePlayer player = fakePlayer();
        assertTrue(seedBackup(store, player));
        YamlConfiguration y = YamlConfiguration.loadConfiguration(parts.file());
        y.set("recovery-pending." + player.id, "PREPARED:");
        y.save(parts.file());
        store = new StateStore(parts.file(), parts.logger(), parts.worlds());

        player.clearInventory();
        RecoveryCoordinator coordinator = new RecoveryCoordinator(store, UUID.randomUUID().toString());
        assertEquals(RecoveryCoordinator.Result.OK, coordinator.recover(player.player));
        assertNull(store.player(player.id));
        assertTrue(player.clears() > 1, "PREPARED: must resume recovery");
    }

    @Test
    void unknownStageInvalidBootIdIsResumed() throws Exception {
        Parts parts = parts();
        StateStore store = new StateStore(parts.file(), parts.logger(), parts.worlds());
        FakePlayer player = fakePlayer();
        assertTrue(seedBackup(store, player));
        YamlConfiguration y = YamlConfiguration.loadConfiguration(parts.file());
        y.set("recovery-pending." + player.id, "BROKEN:not-a-uuid");
        y.save(parts.file());
        store = new StateStore(parts.file(), parts.logger(), parts.worlds());

        player.clearInventory();
        RecoveryCoordinator coordinator = new RecoveryCoordinator(store, UUID.randomUUID().toString());
        assertEquals(RecoveryCoordinator.Result.OK, coordinator.recover(player.player));
        assertNull(store.player(player.id));
        assertTrue(player.clears() > 1, "unknown stage with invalid boot id must not skip reapply");
    }

    @Test
    void saveDataFailureKeepsBackupForRetry() {
        StateStore store = store();
        FakePlayer player = fakePlayer();
        player.saveDataThrows = true;
        assertTrue(seedBackup(store, player));

        RecoveryCoordinator coordinator = new RecoveryCoordinator(store, "00000000-0000-0000-0000-00000000000a");
        assertEquals(RecoveryCoordinator.Result.FAILED, coordinator.recover(player.player));
        assertNotNull(store.player(player.id), "backup must remain for retry");
        StateStore.RecoveryMarker marker = store.recoveryMarker(player.id);
        assertNotNull(marker);
        assertEquals(StateStore.RecoveryStage.PREPARED, marker.stage());
    }

    @Test
    void applyExceptionRollsBackAndKeepsBackup() throws Exception {
        StateStore store = store();
        FakePlayer player = fakePlayer();
        ItemStack original = blankItem();
        ItemStack diverged = blankItem();
        player.inventory.inventory().setItem(3, original);
        player.mode = GameMode.ADVENTURE;
        assertTrue(seedBackup(store, player));
        player.inventory.inventory().setItem(7, diverged); // diverge from backup (proves snapshot restore)
        player.teleportThrows = true; // throws after inventory has been replaced by apply()

        RecoveryCoordinator coordinator = new RecoveryCoordinator(store, "00000000-0000-0000-0000-00000000000a");
        assertEquals(RecoveryCoordinator.Result.FAILED, coordinator.recover(player.player));

        assertNotNull(store.player(player.id), "backup must remain after apply exception");
        assertEquals(GameMode.ADVENTURE, player.mode, "original game mode must be restored");
        assertEquals(player.location, player.teleportedTo, "rollback must attempt to restore original location");
        ItemStack restored = player.inventory.inventory().getItem(3);
        assertNotNull(restored, "original inventory item must be restored");
        assertSame(original, restored);
        assertSame(diverged, player.inventory.inventory().getItem(7), "pre-recovery live inventory must be restored");
    }

    @Test
    void multiPlayerStartSaveIsAtomicWhenOneWriteFails() {
        StateStore live = store();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        ItemStack[] empty = new ItemStack[41];
        Location oldA = new Location(world(), 1, 2, 3);
        Location oldB = new Location(world(), 4, 5, 6);
        assertTrue(live.savePlayer(a, empty, oldA, GameMode.SURVIVAL));
        assertTrue(live.savePlayer(b, empty, oldB, GameMode.SURVIVAL));

        StateStore failing = failingStore();
        List<StateStore.PlayerSave> saves = List.of(
                new StateStore.PlayerSave(a, empty, new Location(world(), 10, 20, 30), GameMode.SURVIVAL),
                new StateStore.PlayerSave(b, empty, new Location(world(), 40, 50, 60), GameMode.SURVIVAL),
                new StateStore.PlayerSave(c, empty, new Location(world(), 70, 80, 90), GameMode.SURVIVAL));

        assertFalse(failing.savePlayers(saves));
        StateStore.SavedPlayer savedA = failing.player(a);
        StateStore.SavedPlayer savedB = failing.player(b);
        assertNotNull(savedA);
        assertNotNull(savedB);
        assertEquals(1.0, savedA.x());
        assertEquals(4.0, savedB.x());
        assertNull(failing.player(c), "a failed batch must not create partial backups");
    }

    @Test
    void multiPlayerStartSaveWritesEveryEntry() {
        StateStore store = store();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        ItemStack[] empty = new ItemStack[41];

        boolean ok = store.savePlayers(List.of(
                new StateStore.PlayerSave(a, empty, new Location(world(), 1, 2, 3), GameMode.SURVIVAL),
                new StateStore.PlayerSave(b, empty, new Location(world(), 4, 5, 6), GameMode.SURVIVAL),
                new StateStore.PlayerSave(c, empty, new Location(world(), 7, 8, 9), GameMode.SURVIVAL)));

        assertTrue(ok);
        assertNotNull(store.player(a));
        assertNotNull(store.player(b));
        assertNotNull(store.player(c));
        assertEquals(7.0, store.player(c).x());
    }

    private StateStore store() {
        Parts parts = parts();
        return new StateStore(parts.file(), parts.logger(), parts.worlds());
    }

    private StateStore failingStore() {
        Parts parts = parts();
        return new FailingStore(parts.file(), parts.logger(), parts.worlds());
    }

    private FailingRemoveStore failingRemoveStore() {
        Parts parts = parts();
        return new FailingRemoveStore(parts.file(), parts.logger(), parts.worlds());
    }

    private boolean seedBackup(StateStore store, FakePlayer player) {
        return store.savePlayer(player.id, new ItemStack[41], player.location, GameMode.SURVIVAL);
    }

    private record Parts(File file, Logger logger, WorldResolver worlds) {}

    private Parts parts() {
        return new Parts(new File(dataFolder, "state.yml"), Logger.getLogger("laststand-test"),
                name -> world());
    }

    private static ItemStack blankItem() throws Exception {
        var ctor = ItemStack.class.getDeclaredConstructor();
        ctor.setAccessible(true);
        return ctor.newInstance();
    }

    private static World world() {
        return world("world");
    }

    private static World world(String name) {
        return (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class<?>[]{World.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getName")) return name;
                    if (method.getDeclaringClass() == Object.class) {
                        switch (method.getName()) {
                            case "toString": return "FakeWorld";
                            case "hashCode": return System.identityHashCode(proxy);
                            case "equals": return proxy == args[0];
                        }
                    }
                    return defaultValue(method.getReturnType());
                });
    }

    private static FakePlayer fakePlayer() {
        return new FakePlayer();
    }

    private static final class FakePlayer {
        final UUID id = UUID.randomUUID();
        final World world = world();
        final Location location = new Location(world, 10, 64, 30, 90f, 0f);
        boolean teleportOk = true;
        boolean teleportThrows;
        boolean saveDataThrows;
        Location teleportedTo;
        GameMode mode = GameMode.SURVIVAL;
        final Player player;
        final FakeInventory inventory = new FakeInventory();

        FakePlayer() {
            this.player = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(),
                    new Class<?>[]{Player.class}, new Handler(this));
        }

        int clears() {
            return inventory.clears;
        }

        void clearInventory() {
            inventory.inventory().clear();
        }
    }

    private static final class FakeInventory {
        final ItemStack[] contents = new ItemStack[41];
        int clears;
        boolean throwOnClear;

        PlayerInventory inventory() {
            return (PlayerInventory) Proxy.newProxyInstance(PlayerInventory.class.getClassLoader(),
                    new Class<?>[]{PlayerInventory.class}, (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "getContents": return contents.clone();
                            case "setContents": {
                                ItemStack[] fresh = (ItemStack[]) args[0];
                                Arrays.fill(contents, null);
                                System.arraycopy(fresh, 0, contents, 0,
                                        Math.min(fresh.length, contents.length));
                                return null;
                            }
                            case "clear":
                                clears++;
                                if (throwOnClear) throw new RuntimeException("boom");
                                Arrays.fill(contents, null);
                                return null;
                            case "getSize": return contents.length;
                            case "setItem": contents[(Integer) args[0]] = (ItemStack) args[1]; return null;
                            case "getItem": return contents[(Integer) args[0]];
                            default: return defaultValue(method.getReturnType());
                        }
                    });
        }
    }

    private static final class Handler implements InvocationHandler {
        private final FakePlayer owner;

        Handler(FakePlayer owner) {
            this.owner = owner;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "getUniqueId": return owner.id;
                case "getInventory": return owner.inventory.inventory();
                case "getLocation": return owner.location;
                case "teleport":
                    owner.teleportedTo = (Location) args[0];
                    if (owner.teleportThrows) throw new RuntimeException("teleport boom");
                    return owner.teleportOk;
                case "getGameMode": return owner.mode;
                case "setGameMode": owner.mode = (GameMode) args[0]; return null;
                case "setHealth": case "setFoodLevel": case "setFireTicks":
                case "setWalkSpeed": case "setGlowing": case "setPose": return null;
                case "getAttribute": return null;
                case "saveData":
                    if (owner.saveDataThrows) throw new RuntimeException("save failed");
                    return null;
                case "toString": return "FakePlayer";
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                default: return defaultValue(method.getReturnType());
            }
        }
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == double.class) return 0d;
        if (type == float.class) return 0f;
        if (type == short.class) return (short) 0;
        if (type == byte.class) return (byte) 0;
        if (type == char.class) return (char) 0;
        return null;
    }

    private static final class FailingRemoveStore extends StateStore {
        boolean failRemoval = true;

        FailingRemoveStore(File file, Logger logger, WorldResolver worlds) {
            super(file, logger, worlds);
        }

        @Override
        public boolean removePlayer(UUID id) {
            if (failRemoval) return false;
            return super.removePlayer(id);
        }
    }

    private static final class FailingStore extends StateStore {
        FailingStore(File file, Logger logger, WorldResolver worlds) {
            super(file, logger, worlds);
        }

        @Override
        protected boolean write() {
            return false;
        }
    }
}