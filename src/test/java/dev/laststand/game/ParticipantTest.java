package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.store.StateStore;
import dev.laststand.store.WorldResolver;
import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ParticipantTest {
    @TempDir File dataFolder;

    @Test
    void saveLeavesInventoryWhenBackupWriteFails() {
        StateStore failing = failingStore();
        FakePlayer player = fakePlayer();

        Participant p = new Participant(player.player, failing);

        assertFalse(p.save(), "a failed backup must be reported");
        assertEquals(0, player.clears(), "the live inventory must not be cleared when the backup failed");
    }

    @Test
    void failedSaveKeepsPreviousEntryAndLeavesLiveInventoryAlone() {
        StateStore live = store();
        FakePlayer first = fakePlayer();
        assertTrue(new Participant(first.player, live).save());

        StateStore failing = failingStore();
        FakePlayer second = fakePlayer();
        Participant p = new Participant(second.player, failing);

        assertFalse(p.save(), "the second backup must fail");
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
        assertTrue(p.save(), "the first backup should succeed");
        assertEquals(0, player.clears(), "saving must not clear the live inventory before it is confirmed");
        p.clearInventory();
        assertEquals(1, player.clears());
        assertNotNull(store.player(player.id), "a backup entry should exist after a successful save");

        player.teleportOk = false;
        assertFalse(p.restore(), "a failed teleport must not remove the backup");
        assertNotNull(store.player(player.id), "the backup must survive a failed restore");
        assertEquals(2, player.clears(), "restore replaces the live inventory before the teleport attempt");

        player.teleportOk = true;
        assertTrue(p.restore(), "the retry should restore and remove the backup");
        assertNull(store.player(player.id), "the backup is removed only after a successful restore");
    }

    @Test
    void keepsBackupWhenWorldIsUnloaded() {
        Parts parts = parts();
        StateStore store = new StateStore(parts.file(), parts.logger(), name -> null);
        FakePlayer player = fakePlayer();

        Participant p = new Participant(player.player, store);
        assertTrue(p.save());
        p.clearInventory();
        assertFalse(p.restore(), "an unloaded world must not count as a successful restore");
        assertNotNull(store.player(player.id), "the backup must survive an unloaded world");
    }

    private StateStore store() {
        Parts parts = parts();
        return new StateStore(parts.file(), parts.logger(), parts.worlds());
    }

    private StateStore failingStore() {
        Parts parts = parts();
        return new FailingStore(parts.file(), parts.logger(), parts.worlds());
    }

    private record Parts(File file, Logger logger, WorldResolver worlds) {}

    private Parts parts() {
        return new Parts(new File(dataFolder, "state.yml"), Logger.getLogger("laststand-test"),
                name -> world());
    }

    private static World world() {
        return (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class<?>[]{World.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getName")) return "world";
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
    }

    private static final class FakeInventory {
        final ItemStack[] contents = new ItemStack[41];
        int clears;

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
                            case "clear": clears++; Arrays.fill(contents, null); return null;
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
                case "teleport": return owner.teleportOk;
                case "getGameMode": return owner.mode;
                case "setGameMode": owner.mode = (GameMode) args[0]; return null;
                case "setHealth": case "setFoodLevel": case "setFireTicks":
                case "setWalkSpeed": case "setGlowing": case "setPose": return null;
                case "getAttribute": return null;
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