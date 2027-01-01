package dev.laststand.store;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import org.bukkit.plugin.java.JavaPlugin;

/** Explicit config.yml persistence: IOExceptions surface instead of being swallowed by saveConfig(). */
public final class ConfigFiles {
    private ConfigFiles() {}

    public static void persist(JavaPlugin plugin) throws IOException {
        File dir = plugin.getDataFolder();
        File target = new File(dir, "config.yml");
        File tmp = new File(dir, "config.yml.tmp");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("cannot create " + dir);
        plugin.getConfig().save(tmp);
        if (!tmp.isFile() || tmp.length() == 0L) throw new IOException("config.yml.tmp was not written successfully");
        try {
            Files.move(tmp.toPath(), target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
