package com.mechanical.dashboard;

import java.io.IOException;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.electronwill.nightconfig.core.file.FileNotFoundAction;
import com.electronwill.nightconfig.toml.TomlParser;
import com.google.gson.JsonObject;
import com.mechanical.LoadStatus;
import com.mechanical.Mechanical;
import com.mechanical.ServerConfig;
import com.mojang.logging.LogUtils;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * The admin web dashboard: a small HTTP server inside the dedicated server, for this machine and the home network (if ever proxied, the proxy must send Host: 127.0.0.1:<port> and add its own login).
 * Opens before the server loads anything ({@link #openEarly}) and closes when it has stopped; {@link Phase} (/api/state) tells how far it has come.
 * Serves the page from assets/mechanical/dashboard, the JSON {@link Snapshot} rebuilt once a second on the server thread, one player at a time
 * from {@link Profiles}, and the {@link MapTiles} PNGs.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Dashboard {
    private static final org.slf4j.Logger LOGGER = LogUtils.getLogger();
    private static volatile HttpServer http;
    /** Signed integers only, so a tile name can never become a path. */
    static final Pattern TILE = Pattern.compile("/tiles/(-?\\d{1,6})\\.(-?\\d{1,6})\\.png");
    private static final String UUID_PATTERN = "(\\p{XDigit}{8}(?:-\\p{XDigit}{4}){3}-\\p{XDigit}{12})";
    private static final Pattern FACE = Pattern.compile("/faces/" + UUID_PATTERN + "\\.png");
    private static final Pattern PLAYER = Pattern.compile("/api/player/" + UUID_PATTERN);
    /** The mod's item pictures, for the skills. */
    private static final Pattern ICON = Pattern.compile("/icons/([a-z0-9_]+)\\.png");
    private static volatile Snapshot.Json latest = new Snapshot.Json("{}", "[]", "[]", "{}", "[]");

    /** What the server is doing: booting, loading_mods, loading_data, creating_world or loading_world, online, stopping. */
    private record Phase(String name, long since) {
        /** There is a world, so the snapshot and the map may be asked for. */
        boolean up() {
            return name.equals("online") || name.equals("stopping");
        }
    }

    private static volatile Phase phase = new Phase("booting", ManagementFactory.getRuntimeMXBean().getStartTime());

    private Dashboard() {}

    public static void enter(String name) {
        phase = new Phase(name, System.currentTimeMillis());
    }

    /** server.properties was read: on the way up that means the mods are done and the data packs are next (it is also read again later). */
    public static void loadingData() {
        if (phase.name.equals("loading_mods")) enter("loading_data");
    }

    /**
     * Opens the page first of all (mixin.ServerMainMixin). NeoForge has read no config yet, so the file is read here; anything wrong with it
     * waits for {@link #onStarted}. The threads are daemons: a start that fails must still let the game end.
     */
    public static void openEarly() {
        Thread t = new Thread(() -> {
            try {
                var config = new TomlParser().parse(FMLPaths.CONFIGDIR.get().resolve("mechanical-local.toml"), FileNotFoundAction.READ_NOTHING);
                if (config.getOrElse("dashboard", true)) bind(config.getIntOrElse("dashboardPort", 8100));
            } catch (RuntimeException e) {
                LOGGER.warn("Mechanical dashboard could not open early ({}), it opens with the world", e.toString());
            }
        }, "mechanical-dashboard-open");
        t.setDaemon(true);
        t.start();
        try {
            t.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @SubscribeEvent
    static void onAboutToStart(ServerAboutToStartEvent event) {
        enter(event.getServer().getWorldData().overworldData().isInitialized() ? "loading_world" : "creating_world");
    }

    @SubscribeEvent
    static void onStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        if (server.isDedicatedServer() && !(server instanceof net.minecraft.gametest.framework.GameTestServer) && ServerConfig.DASHBOARD.get()) {
            if (http == null) bind(ServerConfig.DASHBOARD_PORT.get());
            Snapshot.started();
        }
    }

    /** When the game last ended a tick that rebuilt the snapshot. */
    private static volatile long answered;

    /** The snapshot, once a second by the clock: an empty server ticks at half speed ({@link com.mechanical.EmptyServer}). */
    @SubscribeEvent
    static void onTick(ServerTickEvent.Post event) {
        long now = System.currentTimeMillis();
        if (http != null && now - answered >= 1000) {
            guard("snapshot", () -> latest = Snapshot.build(event.getServer()));
            answered = now;
        }
        // online from the first tick that has ended, not from ServerStartedEvent: a new world is built on in that one for a minute or more
        if (phase.name.endsWith("_world")) enter("online");
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent event) {
        enter("stopping");
    }

    @SubscribeEvent
    static void onStopped(ServerStoppedEvent event) {
        stop();
    }

    /** /api/state: the phase, for how long, how long since the server was started, for how long the game has not answered, and while the world is made what it is busy with. */
    static String state() {
        Phase now = phase;
        JsonObject o = new JsonObject();
        o.addProperty("state", now.name);
        o.addProperty("forSec", (System.currentTimeMillis() - now.since) / 1000);
        o.addProperty("bootSec", ManagementFactory.getRuntimeMXBean().getUptime() / 1000);
        if (now.name.equals("online")) o.addProperty("silentSec", (System.currentTimeMillis() - answered) / 1000);
        LoadStatus busy = now.name.endsWith("_world") ? LoadStatus.current() : null;
        if (busy != null) {
            o.addProperty("detail", Words.of(busy.key()));
            o.addProperty("done", busy.done());
            o.addProperty("total", busy.total());
        }
        return o.toString();
    }

    /** One player's JSON, made on the server thread while this web thread waits; null for nobody. */
    private static String player(UUID id) throws ExecutionException, TimeoutException, InterruptedException {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) throw new TimeoutException("no server");
        return server.submit(() -> Profiles.detail(server, id)).get(3, TimeUnit.SECONDS);
    }

    private static final java.util.Map<String, Long> LAST_LOG = new java.util.concurrent.ConcurrentHashMap<>();

    /** Runs dashboard work on the server thread: whatever it throws is logged (once a minute per site, with the exception) and dropped, so the dashboard can never crash the server. */
    static void guard(String site, Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            long now = System.currentTimeMillis();
            if (now - LAST_LOG.getOrDefault(site, 0L) >= 60_000) {
                LAST_LOG.put(site, now);
                LOGGER.error("Mechanical dashboard: {} failed, skipped (logged at most once a minute)", site, e);
            }
        }
    }

    /** Starts listening; a port in use is one warning, never a crash. Public for the game test (the test server isn't dedicated). */
    public static synchronized void bind(int port) {
        stop();
        try {
            HttpServer s = HttpServer.create(new InetSocketAddress(port), 0); // all interfaces; handle() turns away anything off the LAN
            s.createContext("/", Dashboard::handle);
            s.setExecutor(Executors.newFixedThreadPool(4, r -> {
                Thread t = new Thread(r, "mechanical-dashboard");
                t.setDaemon(true);
                return t;
            }));
            s.start();
            http = s;
            LOGGER.info("Mechanical dashboard on port {} (this machine and the local network)", port);
        } catch (IOException e) {
            LOGGER.warn("Mechanical dashboard could not listen on port {} ({}), it stays off", port, e.getMessage());
        }
    }

    static boolean isRunning() {
        return http != null;
    }

    private static final Pattern LAN_IP = Pattern.compile("(?:127\\.0\\.0\\.1|10(?:\\.\\d{1,3}){3}|192\\.168(?:\\.\\d{1,3}){2}|172\\.(?:1[6-9]|2\\d|3[01])(?:\\.\\d{1,3}){2})");

    /** Only loopback names and private IP literals: a web page that rebinds its domain to us sends its own Host and gets 403 (DNS rebinding). */
    static boolean allowedHost(String host, int port) {
        if (host == null || !host.endsWith(":" + port)) return false;
        String name = host.substring(0, host.lastIndexOf(':'));
        return name.equals("localhost") || name.equals("[::1]") || LAN_IP.matcher(name).matches();
    }

    /** The caller is on this machine or the local network, so a forwarded port still shows nothing to the internet. */
    static boolean allowedPeer(InetAddress a) {
        return a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress();
    }

    public static synchronized void stop() {
        if (http == null) return;
        http.stop(0);
        ((ExecutorService) http.getExecutor()).shutdownNow();
        http = null;
    }

    private static void handle(HttpExchange ex) throws IOException {
        try (ex) {
            String path = ex.getRequestURI().getPath();
            if (!allowedPeer(ex.getRemoteAddress().getAddress()) || !allowedHost(ex.getRequestHeaders().getFirst("Host"), ex.getLocalAddress().getPort())) {
                send(ex, 403, "text/plain", "forbidden");
            } else if (!ex.getRequestMethod().equals("GET")) {
                send(ex, 405, "text/plain", "method not allowed");
            } else if (path.equals("/api/state")) {
                send(ex, 200, "application/json", state());
            } else if (!phase.up() && (path.startsWith("/api/") || path.startsWith("/tiles/") || path.startsWith("/faces/"))) {
                send(ex, 503, "text/plain", "starting"); // and no game class is touched before the game has set them up
            } else if (path.startsWith("/api/player/")) {
                Matcher m = PLAYER.matcher(path);
                String body;
                try {
                    body = m.matches() ? player(UUID.fromString(m.group(1))) : null;
                } catch (ExecutionException | TimeoutException | InterruptedException e) {
                    guard("player", () -> { throw new IllegalStateException(e); });
                    send(ex, 503, "text/plain", "no answer from the game");
                    return;
                }
                if (body == null) send(ex, 404, "text/plain", "not found");
                else send(ex, 200, "application/json", body);
            } else if (path.equals("/api/regions")) {
                send(ex, 200, "application/json", MapTiles.index());
            } else if (path.startsWith("/api/")) {
                Snapshot.Json j = latest;
                String body = switch (path) {
                    case "/api/status" -> j.status();
                    case "/api/players" -> j.players();
                    case "/api/tribes" -> j.tribes();
                    case "/api/map" -> j.map();
                    case "/api/npc-tribes" -> j.npcTribes();
                    case "/api/history" -> Snapshot.history;
                    case "/api/activity" -> Activity.json;
                    default -> null;
                };
                if (body == null) send(ex, 404, "text/plain", "not found");
                else send(ex, 200, "application/json", body);
            } else if (path.startsWith("/faces/")) {
                Matcher m = FACE.matcher(path);
                byte[] png = m.matches() ? Faces.png(UUID.fromString(m.group(1))) : null;
                if (png == null) send(ex, 404, "text/plain", "not found");
                else send(ex, 200, "image/png", png, "max-age=300");
            } else if (path.startsWith("/tiles/")) {
                Matcher m = TILE.matcher(path);
                byte[] png;
                try {
                    png = m.matches() ? MapTiles.tile(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))) : null;
                } catch (IOException e) {
                    send(ex, 500, "text/plain", "tile unreadable");
                    return;
                }
                if (png == null) send(ex, 404, "text/plain", "not found");
                else send(ex, 200, "image/png", png, "no-cache");
            } else if (path.equals("/logo.png")) {
                resource(ex, "/jackt.png", "max-age=86400");
            } else if (path.startsWith("/icons/")) {
                Matcher m = ICON.matcher(path);
                if (m.matches()) resource(ex, "/assets/mechanical/textures/item/" + m.group(1) + ".png", "max-age=86400");
                else send(ex, 404, "text/plain", "not found");
            } else {
                String file = path.equals("/") ? "index.html" : path.substring(1);
                if (file.contains("..") || file.contains("\\") || file.endsWith("/")) {
                    send(ex, 404, "text/plain", "not found");
                    return;
                }
                resource(ex, "/assets/mechanical/dashboard/" + file, "no-store");
            }
        }
    }

    /** A file from the mod's jar; the caller has checked {@code path}. */
    private static void resource(HttpExchange ex, String path, String cache) throws IOException {
        try (InputStream in = Dashboard.class.getResourceAsStream(path)) {
            if (in == null) send(ex, 404, "text/plain", "not found");
            else send(ex, 200, type(path), in.readAllBytes(), cache);
        }
    }

    private static String type(String file) {
        return switch (file.substring(file.lastIndexOf('.') + 1)) {
            case "html" -> "text/html; charset=utf-8";
            case "css" -> "text/css; charset=utf-8";
            case "js" -> "text/javascript; charset=utf-8";
            case "png" -> "image/png";
            case "svg" -> "image/svg+xml";
            case "json" -> "application/json";
            default -> "application/octet-stream";
        };
    }

    private static void send(HttpExchange ex, int code, String type, String body) throws IOException {
        send(ex, code, type, body.getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange ex, int code, String type, byte[] body) throws IOException {
        send(ex, code, type, body, "no-store");
    }

    private static void send(HttpExchange ex, int code, String type, byte[] body, String cache) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", cache);
        ex.sendResponseHeaders(code, body.length);
        ex.getResponseBody().write(body);
    }
}
