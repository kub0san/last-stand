package dev.laststand.pack;

import dev.laststand.LastStandPlugin;
import org.bukkit.Server;
import org.bukkit.configuration.file.FileConfiguration;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Wires the pure host-resolution contract into PackManager.enable(). */
class PackManagerEnableTest {

    @Test
    void strictHostConfigDisablesPackInsteadOfAdvertisingAutoDetectedHost() {
        byte[] zip = "not-a-real-pack".getBytes(StandardCharsets.UTF_8);
        PackArtifact artifact = new PackArtifact(zip, PackArtifact.sha1Hex(zip), zip.length);
        FileConfiguration config = mock(FileConfiguration.class);
        Server server = mock(Server.class);
        LastStandPlugin plugin = mock(LastStandPlugin.class);
        Logger logger = Logger.getLogger("PackManagerEnableTest");
        StringBuilder logged = new StringBuilder();
        Handler capture = new Handler() {
            @Override public void publish(LogRecord record) {
                if (record.getLevel().intValue() >= Level.WARNING.intValue()) {
                    logged.append(record.getMessage()).append('\n');
                }
            }
            @Override public void flush() { }
            @Override public void close() { }
        };
        logger.addHandler(capture);
        try {
            when(plugin.getConfig()).thenReturn(config);
            when(plugin.getServer()).thenReturn(server);
            when(plugin.getLogger()).thenReturn(logger);
            when(server.getIp()).thenReturn("0.0.0.0");
            when(config.getBoolean("resource-pack.enabled", true)).thenReturn(true);
            when(config.getInt("resource-pack.port", 34367)).thenReturn(34367);
            when(config.getString("resource-pack.host", "")).thenReturn("");
            when(config.getBoolean("resource-pack.require-explicit-host", false)).thenReturn(true);

            PackManager manager = new PackManager(plugin, artifact);
            assertFalse(manager.enable(), "auto-detected host must not be advertised in strict mode");
            assertFalse(manager.enabled());
            assertTrue(logged.toString().contains("require-explicit-host"),
                    "startup must explain why the pack was disabled: " + logged);
        } finally {
            logger.removeHandler(capture);
        }
    }
}
