package dev.laststand.pack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Behavioural coverage for the pack HTTP server's real start/stop lifecycle. */
class PackHttpLifecycleTest {

    @Test
    @Timeout(value = 15, unit = TimeUnit.SECONDS)
    void aStartedServerServesThePackAndStopReleasesThePort() throws Exception {
        byte[] body = "fake-pack-zip".getBytes(StandardCharsets.UTF_8);
        Class<?> type = httpServerType();
        Constructor<?> constructor = type.getDeclaredConstructor(
                String.class, int.class, byte[].class, Logger.class);
        constructor.setAccessible(true);
        // Bind inside the constructor: probing :0 and rebinding later is a port-steal race.
        Object server = constructor.newInstance(
                "127.0.0.1", 0, body, Logger.getLogger("PackHttpLifecycleTest"));
        int port = boundPort(type, server);
        Method start = type.getDeclaredMethod("start");
        Method stop = type.getDeclaredMethod("stop");
        start.setAccessible(true);
        stop.setAccessible(true);

        start.invoke(server);
        try {
            HttpURLConnection connection = (HttpURLConnection) URI.create(
                    "http://127.0.0.1:" + port + "/laststand-resource-pack.zip")
                    .toURL().openConnection();
            connection.setConnectTimeout(2_000);
            connection.setReadTimeout(2_000);
            try {
                assertEquals(200, connection.getResponseCode());
                try (InputStream in = connection.getInputStream()) {
                    assertArrayEquals(body, in.readAllBytes(), "GET must return the served pack bytes");
                }
            } finally {
                connection.disconnect();
            }
        } finally {
            stop.invoke(server);
        }

        // Stop closes the listener: a fresh server must be able to claim the same port.
        try (ServerSocket rebound = new ServerSocket()) {
            rebound.setReuseAddress(true);
            rebound.bind(new InetSocketAddress(port));
        }
    }

    @Test
    @Timeout(value = 15, unit = TimeUnit.SECONDS)
    void serverBindsToTheAdvertisedHostAndServesOverIt() throws Exception {
        String host = "127.0.0.1";
        byte[] body = "bound-pack-zip".getBytes(StandardCharsets.UTF_8);
        Class<?> type = httpServerType();
        Constructor<?> constructor = type.getDeclaredConstructor(
                String.class, int.class, byte[].class, Logger.class);
        constructor.setAccessible(true);
        Object server = constructor.newInstance(host, 0, body, Logger.getLogger("PackHttpLifecycleTest"));

        int port = boundPort(type, server);
        Method start = type.getDeclaredMethod("start");
        Method stop = type.getDeclaredMethod("stop");
        start.setAccessible(true);
        stop.setAccessible(true);

        start.invoke(server);
        try {
            HttpURLConnection connection = (HttpURLConnection) URI.create(
                    "http://" + host + ":" + port + "/laststand-resource-pack.zip")
                    .toURL().openConnection();
            connection.setConnectTimeout(2_000);
            connection.setReadTimeout(2_000);
            try {
                assertEquals(200, connection.getResponseCode());
                try (InputStream in = connection.getInputStream()) {
                    assertArrayEquals(body, in.readAllBytes(), "GET must return the served pack bytes");
                }
            } finally {
                connection.disconnect();
            }
        } finally {
            stop.invoke(server);
        }
    }

    /** The advertised host must be the one the listener actually bound. */
    private static int boundPort(Class<?> type, Object server) throws Exception {
        Field socketField = type.getDeclaredField("socket");
        socketField.setAccessible(true);
        ServerSocket socket = (ServerSocket) socketField.get(server);
        assertEquals("127.0.0.1", socket.getInetAddress().getHostAddress(),
                "listener must bind to the advertised host, not the wildcard");
        return socket.getLocalPort();
    }

    private static Class<?> httpServerType() throws ClassNotFoundException {
        return Class.forName("dev.laststand.pack.PackManager$HttpServer");
    }
}
