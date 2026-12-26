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

public class FakeSender implements CommandSender {
    private final boolean admin;
    public final List<Component> messages = new ArrayList<>();
    private final String name;

    public FakeSender(String name, boolean admin) {
        this.name = name;
        this.admin = admin;
    }

    @Override public String getName() { return name; }
    @Override public Component name() { return Component.text(name); }
    @Override public void sendMessage(String message) { messages.add(Component.text(message)); }
    @Override public void sendMessage(net.kyori.adventure.text.Component message) { messages.add(message); }
    @Override public void sendMessage(String... messages) { for (String m : messages) sendMessage(m); }
    @Override public void sendMessage(UUID uuid, String message) { sendMessage(message); }
    @Override public void sendMessage(UUID uuid, String... messages) { sendMessage(messages); }
    @Override public boolean hasPermission(String permission) { return admin || !permission.startsWith("laststand.admin"); }
    @Override public boolean hasPermission(Permission permission) { return hasPermission(permission.getName()); }
    @Override public boolean isPermissionSet(String permission) { return true; }
    @Override public boolean isPermissionSet(Permission permission) { return true; }
    @Override public Set<PermissionAttachmentInfo> getEffectivePermissions() { return Set.of(); }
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
