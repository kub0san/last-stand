package dev.laststand.pack;

import dev.laststand.LastStandPlugin;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.resource.ResourcePackStatus;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Serves the finished resource pack from a tiny self-hosted HTTP listener and pushes it to every
 * joining player as a required pack with a SHA-1 hash. The pack is required: declining or failing
 * to download it prevents the player from joining, so the client always has the custom assets.
 *
 * <p>Ported from shenanigans-core's {@code ResourcePackManager} (kub0san/shenanigans-core,
 * GPL-3.0) with a Bukkit scheduler instead of the Folia entity scheduler, and one deliberate
 * deviation: an explicitly configured loopback host is honored for local testing (see
 * {@link #resolveAdvertisedUri(String, int, String)}).</p>
 */
public final class PackManager implements Listener {
    private static final String PACK_PATH = "/laststand-resource-pack.zip";
    private static final Pattern CONTAINER_CGROUP =
            Pattern.compile("(?i)(docker|podman|containerd|kubepods|lxc|libpod-)");

    private final LastStandPlugin plugin;
    private final PackArtifact artifact;
    private byte[] zip;
    private String sha1;
    private ResourcePackInfo info;
    private HttpServer http;
    private volatile boolean enabled;
    private final Set<UUID> loadedPlayers = new HashSet<>();
    private java.util.function.Consumer<UUID> onStatusChange;

    public PackManager(LastStandPlugin plugin, PackArtifact artifact) {
        this.plugin = plugin;
        this.artifact = artifact;
    }

    /**
     * Starts serving the pack. Returns true only when it is actually being served: false on a
     * config-disabled pack, a missing artifact, an unusable advertised host, or a failed HTTP start.
     */
    public boolean enable() {
        enabled = plugin.getConfig().getBoolean("resource-pack.enabled", true);
        if (!enabled) return false;
        if (artifact == null) {
            plugin.getLogger().warning("Resource pack artifact not supplied; custom pack disabled.");
            enabled = false;
            return false;
        }
        zip = artifact.contentsInternal();
        sha1 = artifact.sha1();
        UUID id = UUID.nameUUIDFromBytes("laststand-resource-pack".getBytes(StandardCharsets.UTF_8));
        int port = plugin.getConfig().getInt("resource-pack.port", 34367);
        boolean requireExplicitHost = plugin.getConfig().getBoolean("resource-pack.require-explicit-host", false);

        // A required pack whose URL is unreachable by clients disconnects every
        // remote player. Resolve/validate first and disable the pack (rather than
        // failing enable()) when no client-reachable address can be determined.
        final URI uri;
        try {
            String configuredHost = plugin.getConfig().getString("resource-pack.host", "");
            String bindIp = plugin.getServer().getIp();
            String host = advertisedHost(configuredHost, bindIp);
            boolean autoDetected = isAutoDetected(configuredHost, bindIp);
            // Containers and NATed hosts usually expose only private addresses on their local
            // interfaces; advertising one fails the required pack for every external client.
            if (requiresExplicitHost(autoDetected, isContainerEnvironment(), requireExplicitHost)) {
                String reason = requireExplicitHost
                        ? "resource-pack.require-explicit-host is enabled"
                        : "running in a container";
                throw new IllegalArgumentException("cannot auto-detect a client-reachable host (" + reason
                        + "; detected " + (host == null ? "no local IPv4 address" : host)
                        + "); forward resource-pack.port (" + port + ") to this server");
            }
            // Tell the admin which address we picked: a wrong guess here disconnects every
            // remote player, so it must be obvious from the startup log.
            if (autoDetected && host != null) {
                if (isPrivateIpv4(host)) {
                    plugin.getLogger().warning("resource-pack.host is not set; auto-detected private host "
                            + host + " (LAN clients only). Remote clients cannot reach it: set resource-pack.host"
                            + " to a public address and forward resource-pack.port (" + port
                            + "), or set resource-pack.require-explicit-host: true to disable the pack instead.");
                } else {
                    plugin.getLogger().info("resource-pack.host is not set; auto-detected host "
                            + host + ". Set resource-pack.host explicitly if clients cannot reach it.");
                }
            }
            uri = resolveAdvertisedUri(host, port, bindIp);
        } catch (IllegalArgumentException e) {
            plugin.getLogger().log(Level.SEVERE,
                    "Resource pack disabled: " + e.getMessage()
                            + ". Set resource-pack.host to an address reachable by clients.", e);
            enabled = false;
            return false;
        }

        info = ResourcePackInfo.resourcePackInfo().id(id).uri(uri).hash(sha1).build();
        try {
            // The advertised host may be a public NAT address that is not on any local
            // interface (so it cannot be bound); bind a local address instead while still
            // advertising the reachable host. For a local advertised host the two match.
            String bindHost = chooseBindHost(uri.getHost(), plugin.getServer().getIp(),
                    detectHostCandidates());
            http = new HttpServer(bindHost, port, zip, plugin.getLogger());
            http.start();
        } catch (IOException | IllegalArgumentException e) {
            plugin.getLogger().log(Level.SEVERE,
                    "Could not start resource-pack HTTP server on port " + port
                            + "; custom pack disabled: " + e.getMessage(), e);
            enabled = false;
            return false;
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
        plugin.getLogger().info("Resource pack served at " + uri + " (" + zip.length + " bytes, sha1=" + sha1 + ")");
        return true;
    }

    public void disable() {
        loadedPlayers.clear();
        if (http != null) http.stop();
    }

    public boolean enabled() { return enabled; }

    /** @return true when the player has successfully loaded the current resource pack. */
    public boolean loaded(UUID id) {
        return loadedPlayers.contains(id);
    }

    /** Registers a callback invoked whenever a player's pack load status changes. */
    public void onStatusChange(java.util.function.Consumer<UUID> listener) {
        this.onStatusChange = listener;
    }

    /** Updates the loaded set for a pack callback; pure so the status mapping is unit-testable. */
    static void applyStatus(Set<UUID> loaded, UUID id, ResourcePackStatus status) {
        switch (status) {
            case SUCCESSFULLY_LOADED -> loaded.add(id);
            case DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD -> loaded.remove(id);
            default -> { }
        }
    }

    /** Resolves the host to advertise: explicit config, then a reachable bind address, then auto-detection. */
    String advertisedHost(String configuredHost, String bindIp) {
        return chooseAdvertisedHost(configuredHost, bindIp, detectHostCandidates());
    }

    /**
     * Pure selection seam for {@link #advertisedHost(String, String)}. Detection is injected so
     * every branch (including wildcard binds) is testable without touching network interfaces.
     */
    static String chooseAdvertisedHost(String configuredHost, String bindIp, List<String> detected) {
        String configured = configuredHost == null ? "" : configuredHost.trim();
        if (!configured.isEmpty()) return configured;
        String bind = bindIp == null ? "" : bindIp.trim();
        if (!bind.isEmpty() && !isUnreachableHost(bind)) return bind;
        return pickReachableHost(detected);
    }

    /** True when the advertised host would have to come from local interface auto-detection. */
    static boolean isAutoDetected(String configuredHost, String bindIp) {
        String configured = configuredHost == null ? "" : configuredHost.trim();
        String bind = bindIp == null ? "" : bindIp.trim();
        return configured.isEmpty() && (bind.isEmpty() || isUnreachableHost(bind));
    }

    /**
     * Refuses auto-detection in container runtimes (whose interfaces are private bridge addresses
     * unreachable by external clients) or when strict host handling is configured. An explicitly
     * configured host or reachable bind IP is still honored.
     */
    static boolean requiresExplicitHost(boolean autoDetected, boolean containerized, boolean strictConfig) {
        return autoDetected && (containerized || strictConfig);
    }

    /** True for RFC1918 private IPv4 addresses (site-local, not publicly routable). */
    static boolean isPrivateIpv4(String host) {
        return ipv4Priority(host) == 0;
    }

    /** Detects container runtimes (Docker/Podman/containerd/LXC/Kubernetes) via standard markers. */
    static boolean isContainerEnvironment() {
        if (Files.exists(Path.of("/.dockerenv")) || Files.exists(Path.of("/run/.containerenv"))) return true;
        if (hasContainerCgroup()) return true;
        String container = System.getenv("container");
        if (container != null && !container.isBlank()) return true;
        return System.getenv("KUBERNETES_SERVICE_HOST") != null;
    }

    private static boolean hasContainerCgroup() {
        try (var lines = Files.lines(Path.of("/proc/self/cgroup"))) {
            return lines.anyMatch(line -> CONTAINER_CGROUP.matcher(line).find());
        } catch (IOException | SecurityException ignored) {
            return false;
        }
    }

    /**
     * Prefers a site-local IPv4 address (typical LAN server), then a public one. Loopback,
     * wildcard, link-local and non-IPv4 candidates are ignored: advertising any of them makes a
     * required pack fail to download and disconnects every player.
     */
    static String pickReachableHost(List<String> candidates) {
        if (candidates == null) return null;
        String best = null;
        int bestPriority = Integer.MAX_VALUE;
        for (String candidate : candidates) {
            if (candidate == null) continue;
            String host = candidate.trim();
            if (host.isEmpty() || isUnreachableHost(host)) continue;
            int priority = ipv4Priority(host);
            if (priority < bestPriority) {
                bestPriority = priority;
                best = host;
            }
        }
        return best;
    }

    /** Non-virtual, up interfaces only; bridges/veths are virtual and would advertise a dead address. */
    static List<String> detectHostCandidates() {
        List<String> found = new ArrayList<>();
        try {
            for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nic.isUp() || nic.isLoopback() || nic.isVirtual()) continue;
                for (InetAddress address : Collections.list(nic.getInetAddresses())) {
                    if (address instanceof Inet4Address) found.add(address.getHostAddress());
                }
            }
        } catch (SocketException ignored) {
            // Return whatever was gathered before the failure.
        }
        return found;
    }

    private static int ipv4Priority(String host) {
        int[] octets = ipv4(host);
        if (octets == null) return Integer.MAX_VALUE;
        if (octets[0] == 10
                || (octets[0] == 172 && octets[1] >= 16 && octets[1] <= 31)
                || (octets[0] == 192 && octets[1] == 168)) return 0;
        if (octets[0] == 0 || octets[0] == 127 || octets[0] >= 224) return Integer.MAX_VALUE;
        if (octets[0] == 169 && octets[1] == 254) return Integer.MAX_VALUE; // link-local
        if (octets[0] == 100 && octets[1] >= 64 && octets[1] <= 127) return Integer.MAX_VALUE; // CGNAT
        return 1;
    }

    private static int[] ipv4(String host) {
        String[] parts = host.split("\\.", -1);
        if (parts.length != 4) return null;
        int[] octets = new int[4];
        for (int i = 0; i < 4; i++) {
            if (parts[i].isEmpty() || parts[i].length() > 3) return null;
            try {
                octets[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException e) {
                return null;
            }
            if (octets[i] < 0 || octets[i] > 255) return null;
        }
        return octets;
    }

    /**
     * Picks the local address the listener binds to. The advertised host is used only when it is
     * itself a local address (loopback or a real interface), so a public NAT address that cannot be
     * bound falls back to the configured bind IP or a detected local interface. Never returns the
     * wildcard unless nothing local exists (prefer a specific local address).
     */
    static String chooseBindHost(String advertisedHost, String bindIp, List<String> localCandidates) {
        if (isLocalBindable(advertisedHost, localCandidates)) return advertisedHost.trim();
        String bind = bindIp == null ? "" : bindIp.trim();
        if (isLocalBindable(bind, localCandidates)) return bind;
        String detected = pickReachableHost(localCandidates);
        return detected != null ? detected : "0.0.0.0";
    }

    private static boolean isLocalBindable(String host, List<String> localCandidates) {
        if (host == null || host.isBlank()) return false;
        String h = host.trim();
        return h.startsWith("127.")
                || h.equals("0.0.0.0") || h.equals("::") || h.equals("::1")
                || (localCandidates != null && localCandidates.contains(h));
    }

    /**
     * Pure, side-effect-free URL resolution so it can be tested without a server.
     *
     * <p>An automatically resolved host (bind address or detection) must be reachable by remote
     * clients: a loopback or wildcard address makes a required pack fail to download and
     * disconnects every player. An explicitly configured host is honored as-is, including
     * loopback, so the pack can be tested with a local server and local client; a wildcard is
     * still refused because it cannot be advertised.</p>
     *
     * @throws IllegalArgumentException if the port is out of range or no usable host can be resolved
     */
    static URI resolveAdvertisedUri(String configuredHost, int port, String bindIp) {
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("resource-pack.port must be in 1..65535 (was " + port + ")");
        }
        String configured = configuredHost == null ? "" : configuredHost.trim();
        String host;
        if (!configured.isEmpty()) {
            if (isWildcardHost(configured)) {
                throw new IllegalArgumentException("resource-pack.host must not be a wildcard address (was '"
                        + configuredHost + "')");
            }
            host = configured;
        } else {
            host = bindIp == null ? "" : bindIp.trim();
            if (isUnreachableHost(host)) {
                throw new IllegalArgumentException("no client-reachable resource-pack.host (configured='"
                        + configuredHost + "', bind='" + bindIp + "')");
            }
        }
        return URI.create("http://" + host + ":" + port + PACK_PATH);
    }

    /** Hosts that cannot be advertised at all: a client would connect to itself or nowhere. */
    private static boolean isWildcardHost(String host) {
        String bare = stripBrackets(host.toLowerCase(Locale.ROOT));
        return bare.equals("0.0.0.0")
                || bare.equals("::")
                || bare.equals("0:0:0:0:0:0:0:0");
    }

    private static boolean isUnreachableHost(String host) {
        if (host == null || host.isBlank()) return true;
        String bare = stripBrackets(host.toLowerCase(Locale.ROOT));
        return bare.equals("localhost")
                || isWildcardHost(bare)
                || bare.equals("::1")
                || bare.equals("0:0:0:0:0:0:0:1")
                || bare.equals("::ffff:127.0.0.1")
                || bare.startsWith("127.")
                || bare.startsWith("::ffff:127.");
    }

    /** Strips a single pair of surrounding brackets for IPv6 host comparison. */
    private static String stripBrackets(String host) {
        return host.startsWith("[") && host.endsWith("]")
                ? host.substring(1, host.length() - 1)
                : host;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!enabled) return;
        Player player = event.getPlayer();
        // Notify the visibility controller immediately so it can reconcile zombie visibility
        // for the new player population.
        if (onStatusChange != null) onStatusChange.accept(player.getUniqueId());
        // Give the client a moment to finish joining before pushing the pack.
        Bukkit.getScheduler().runTaskLater(plugin, () -> send(player), 20L);
    }

    /** Sends the required pack to one player. */
    public void send(Player player) {
        if (!enabled || info == null) return;
        // replace=false stacks this pack on top of any server.properties pack rather
        // than clobbering it; this plugin is the sole source in practice.
        ResourcePackRequest request = ResourcePackRequest.resourcePackRequest()
                .packs(info)
                .required(true)
                .replace(false)
                .callback((id, status, audience) -> {
                    // Adventure does not guarantee the callback thread; hop back to
                    // the main thread before touching game state. The plugin can be disabled
                    // between the check and the schedule on that thread, so swallow the
                    // scheduler's rejection — a pack status arriving during shutdown is
                    // irrelevant (#202).
                    try {
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (player.isOnline()) onStatus(player, status);
                        });
                    } catch (RuntimeException ignored) {
                        // scheduler rejects tasks of a disabled plugin; nothing to do
                    }
                })
                .build();
        player.sendResourcePacks(request);
    }

    private void onStatus(Player player, ResourcePackStatus status) {
        applyStatus(loadedPlayers, player.getUniqueId(), status);
        if (onStatusChange != null) onStatusChange.accept(player.getUniqueId());
        switch (status) {
            case SUCCESSFULLY_LOADED ->
                    plugin.getLogger().info("[pack] " + player.getName() + " loaded the resource pack.");
            case DECLINED, FAILED_DOWNLOAD, INVALID_URL, FAILED_RELOAD ->
                    plugin.getLogger().warning("[pack] " + player.getName() + " " + status);
            default -> plugin.getLogger().info("[pack] " + player.getName() + " " + status);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        loadedPlayers.remove(event.getPlayer().getUniqueId());
        // Notify the visibility controller so it can reconcile zombie visibility.
        if (onStatusChange != null) onStatusChange.accept(event.getPlayer().getUniqueId());
    }

    /** Minimal HTTP/1.1 responder — no jdk.httpserver module dependency. */
    private static final class HttpServer {
        /** Admission cap: a client-reachable listener must not accept unbounded sockets. */
        private static final int MAX_CONNECTIONS = 64;
        private static final long ACCEPT_WARNING_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(10);

        private final ServerSocket socket;
        private final byte[] body;
        private final Logger logger;
        private volatile boolean running = true;
        private Thread acceptThread;
        private final ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
        private final Semaphore permits = new Semaphore(MAX_CONNECTIONS);
        private long lastAcceptWarning;

        HttpServer(String host, int port, byte[] body, Logger logger) throws IOException {
            this.body = body;
            this.logger = logger;
            this.socket = new ServerSocket();
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(host, port));
        }

        void start() {
            acceptThread = new Thread(this::acceptLoop, "laststand-pack-accept");
            acceptThread.setDaemon(true);
            acceptThread.start();
        }

        private void acceptLoop() {
            while (running) {
                try {
                    Socket client = socket.accept();
                    if (!permits.tryAcquire()) {
                        // Over the cap: close immediately so no FD or worker is consumed.
                        try { client.close(); } catch (IOException ignored) { }
                        continue;
                    }
                    try {
                        workers.submit(() -> {
                            try {
                                serve(client);
                            } finally {
                                permits.release();
                            }
                        });
                    } catch (RuntimeException e) {
                        permits.release();
                        throw e;
                    }
                } catch (IOException e) {
                    if (!running) break;
                    // FD exhaustion makes accept fail in a tight loop; rate-limit the warning.
                    long now = System.nanoTime();
                    if (now - lastAcceptWarning >= ACCEPT_WARNING_INTERVAL_NANOS) {
                        lastAcceptWarning = now;
                        logger.log(Level.WARNING, "Resource pack accept failed", e);
                    }
                }
            }
        }

        private void serve(Socket client) {
            try (client) {
                client.setSoTimeout(5000);
                // Read the request line. Only a GET for the exact advertised pack
                // path is served: stray probes must not receive the zip.
                String requestLine = readRequestLine(client.getInputStream());
                String[] parts = requestLine.split(" ");
                boolean get = parts.length >= 2 && "GET".equals(parts[0]);
                boolean correctPath = get && parts[1].equals(PACK_PATH);
                OutputStream out = client.getOutputStream();
                if (!get) {
                    out.write("HTTP/1.1 405 Method Not Allowed\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                            .getBytes(StandardCharsets.ISO_8859_1));
                    out.flush();
                    return;
                }
                if (!correctPath) {
                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                            .getBytes(StandardCharsets.ISO_8859_1));
                    out.flush();
                    return;
                }
                byte[] header = ("HTTP/1.1 200 OK\r\nContent-Type: application/zip\r\nContent-Length: "
                        + body.length + "\r\nConnection: close\r\nCache-Control: no-cache\r\n\r\n")
                        .getBytes(StandardCharsets.ISO_8859_1);
                out.write(header);
                out.write(body);
                out.flush();
            } catch (IOException e) {
                // Per-connection failure is expected (client aborted, etc.).
                logger.log(Level.FINE, "Resource pack connection failed", e);
            }
        }

        private static String readRequestLine(InputStream in) throws IOException {
            // Read the request line, then drain the remaining header lines up to the
            // blank line. Closing the socket with unread inbound data makes the OS send a
            // TCP RST instead of a clean FIN, which the client sees as "Connection reset"
            // mid-body (the MC client's HttpURLConnection fails the download; curl tolerates it).
            String requestLine = readLine(in);
            String line;
            while (!(line = readLine(in)).isEmpty()) {
                // drain headers until the blank line (or EOF, which also yields "")
            }
            return requestLine;
        }

        private static String readLine(InputStream in) throws IOException {
            ByteArrayOutputStream baos = new ByteArrayOutputStream(128);
            int prev = -1;
            int b;
            while ((b = in.read()) != -1) {
                if (b == '\n' && prev == '\r') break;
                baos.write(b);
                if (baos.size() >= 8192) break;
                prev = b;
            }
            String line = baos.toString(StandardCharsets.ISO_8859_1);
            if (line.endsWith("\r")) {
                line = line.substring(0, line.length() - 1);
            }
            return line;
        }

        void stop() {
            running = false;
            try { socket.close(); } catch (IOException ignored) { /* socket already closed during shutdown */ }
            workers.shutdownNow();
            try {
                if (!workers.awaitTermination(2, TimeUnit.SECONDS)) {
                    logger.warning("Resource pack workers did not finish within 2s of shutdown");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (acceptThread != null) {
                try { acceptThread.join(2000); } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }
}
