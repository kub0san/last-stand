package dev.laststand.store;

import org.bukkit.World;

/**
 * Resolves a world name to a live World. Separated from Bukkit so state restoration can be
 * tested without a server running.
 */
@FunctionalInterface
public interface WorldResolver {
    World resolve(String worldName);
}