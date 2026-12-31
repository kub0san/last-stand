package dev.laststand.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.plugin.Plugin;

/**
 * Deterministic CommandSender test double backed by an explicit permission set.
 * Tests declare exactly which permissions a sender has — nothing is granted implicitly,
 * so permission regressions cannot pass by accident when new granular permissions appear.
 */
public class FakeSender implements CommandSender {
    /** Permissions granted to the admin convenience constructor (plugin.yml: both default to op). */
    private static final Set<String> ADMIN_PERMISSIONS = Set.of("laststand.admin", "laststand.bypass");

    private final boolean admin;
    private final Set<String> permissions;
    public final List<Component> messages = new ArrayList<>();
    private final String name;

    public FakeSender(String name, boolean admin) {
        this(name, admin ? ADMIN_PERMISSIONS : Set.of(), admin);
    }

    /** Explicit permission-set constructor: creates a non-op sender with exactly these permissions. */
    public FakeSender(String name, Set<String> permissions) {
        this(name, Set.copyOf(permissions), false);
    }

    private FakeSender(String name, Set<String> permissions, boolean admin) {
        this.name = name;
        this.permissions = permissions;
        this.admin = admin;
    }

    @Override public String getName() { return name; }
    @Override public Component name() { return Component.text(name); }
    @Override public void sendMessage(String message) { messages.add(Component.text(message)); }
    @Override public void sendMessage(net.kyori.adventure.text.Component message) { messages.add(message); }
    @Override public void sendMessage(String... messages) { for (String m : messages) sendMessage(m); }
    @Override public void sendMessage(UUID uuid, String message) { sendMessage(message); }
    @Override public void sendMessage(UUID uuid, String... messages) { for (String m : messages) sendMessage(m); }
    @Override public boolean hasPermission(String permission) { return permissions.contains(permission); }
    @Override public boolean hasPermission(Permission permission) { return hasPermission(permission.getName()); }
    @Override public boolean isPermissionSet(String permission) { return permissions.contains(permission); }
    @Override public boolean isPermissionSet(Permission permission) { return isPermissionSet(permission.getName()); }
    @Override public Set<PermissionAttachmentInfo> getEffectivePermissions() {
        return permissions.stream()
                .map(p -> new PermissionAttachmentInfo(this, p, null, true))
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }
    @Override public PermissionAttachment addAttachment(Plugin plugin) { throw new UnsupportedOperationException(); }
    @Override public PermissionAttachment addAttachment(Plugin plugin, String name, boolean value) { throw new UnsupportedOperationException(); }
    @Override public PermissionAttachment addAttachment(Plugin plugin, String name, boolean value, int ticks) { throw new UnsupportedOperationException(); }
    @Override public PermissionAttachment addAttachment(Plugin plugin, int ticks) { throw new UnsupportedOperationException(); }
    @Override public void removeAttachment(PermissionAttachment attachment) { throw new UnsupportedOperationException(); }
    @Override public void recalculatePermissions() {}
    @Override public boolean isOp() { return admin; }
    @Override public void setOp(boolean op) {}
    @Override public org.bukkit.Server getServer() { throw new UnsupportedOperationException(); }
    @Override public CommandSender.Spigot spigot() { throw new UnsupportedOperationException(); }
}
