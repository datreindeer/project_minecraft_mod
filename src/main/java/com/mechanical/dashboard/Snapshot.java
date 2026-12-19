package com.mechanical.dashboard;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongPredicate;
import java.util.stream.Collectors;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.mechanical.BloodMoon;
import com.mechanical.Calendar;
import com.mechanical.CampAge;
import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.WorldAge;
import com.mechanical.capital.CapitalPlan;
import com.mechanical.capital.CapitalRing;
import com.mechanical.clan.Clans;
import com.mechanical.clan.Territory;
import com.mechanical.people.AgeRebuild;
import com.mechanical.people.Neighbours;
import com.mechanical.people.Settlements;
import com.mechanical.people.Tribe;
import com.mechanical.worldgen.TribeVillageStructure;
import com.sun.management.OperatingSystemMXBean;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.ModList;

/** The dashboard's JSON, built on the server thread (Dashboard rebuilds it every second) so the HTTP threads only hand out finished strings. */
public final class Snapshot {
    /** One rebuild: the strings /api/status|players|tribes|map|npc-tribes serve. */
    public record Json(String status, String players, String tribes, String map, String npcTribes) {}

    private static volatile long start = System.currentTimeMillis();

    private Snapshot() {}

    /** Uptime counts from here (ServerStartedEvent), not from class load. */
    static void started() {
        start = System.currentTimeMillis();
    }

    /** Every ten seconds of the last hour, oldest first: [time, tps, mspt, players, memory MB, the server's CPU %]. */
    private static final Deque<String> HISTORY = new ArrayDeque<>();
    private static final int HISTORY_KEPT = 360;
    static volatile String history = "[]";
    private static long sampled;

    public static Json build(MinecraftServer server) {
        if (System.currentTimeMillis() - sampled >= 10_000) {
            sampled = System.currentTimeMillis();
            float mspt = mspt(server);
            HISTORY.addLast("[" + System.currentTimeMillis() + "," + tps(server, mspt) + "," + tenth(mspt) + "," + server.getPlayerList().getPlayerCount()
                    + "," + usedMb() + "," + percent(OS.getProcessCpuLoad()) + "]");
            if (HISTORY.size() > HISTORY_KEPT) HISTORY.removeFirst();
            history = "[" + String.join(",", HISTORY) + "]";
        }
        return new Json(status(server), players(server), tribes(server), map(server), npcTribes(server));
    }

    private static final OperatingSystemMXBean OS = (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();

    private static float tenth(double v) {
        return Math.round(v * 10) / 10f;
    }

    /** A load of 0..1 as percent; a system that cannot tell says less than 0, which counts as 0. */
    private static float percent(double load) {
        return tenth(Math.max(0, load) * 100);
    }

    private static float mspt(MinecraftServer server) {
        return server.getAverageTickTimeNanos() / 1_000_000f;
    }

    private static float tps(MinecraftServer server, float mspt) {
        return tenth(Math.min(server.tickRateManager().tickrate(), 1000f / Math.max(mspt, 0.001f)));
    }

    private static long usedMb() {
        Runtime rt = Runtime.getRuntime();
        return (rt.totalMemory() - rt.freeMemory()) >> 20;
    }

    /** The world folder's size and the disk's free space in bytes (-1 until measured), measured in the background every ten minutes. */
    private static volatile long worldBytes = -1, freeBytes = -1;
    private static long measured;

    private static void measure(MinecraftServer server) {
        long now = System.currentTimeMillis();
        if (now - measured < 10 * 60_000) return;
        measured = now;
        Path root = server.getWorldPath(LevelResource.ROOT);
        Util.nonCriticalIoPool().execute(() -> {
            long[] sum = {0};
            try {
                Files.walkFileTree(root, new SimpleFileVisitor<>() {
                    @Override
                    public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                        sum[0] += attributes.size();
                        return FileVisitResult.CONTINUE;
                    }

                    @Override
                    public FileVisitResult visitFileFailed(Path file, IOException e) {
                        return FileVisitResult.CONTINUE; // saved over or removed meanwhile
                    }
                });
                freeBytes = Files.getFileStore(root).getUsableSpace();
                worldBytes = sum[0];
            } catch (IOException e) {
                Mechanical.LOGGER.warn("Mechanical dashboard: could not measure the world folder", e);
            }
        });
    }

    public static String status(MinecraftServer server) {
        measure(server);
        JsonObject o = new JsonObject();
        var info = ModList.get().getModContainerById(Mechanical.MODID).orElseThrow().getModInfo();
        o.addProperty("name", info.getDisplayName());
        o.addProperty("version", info.getVersion().toString());
        o.addProperty("uptimeSec", (System.currentTimeMillis() - start) / 1000);
        float mspt = mspt(server);
        o.addProperty("tps", tps(server, mspt));
        o.addProperty("tpsGoal", tenth(server.tickRateManager().tickrate()));
        o.addProperty("mspt", tenth(mspt));
        o.addProperty("msptMax", tenth(java.util.Arrays.stream(server.getTickTimesNanos()).max().orElse(0) / 1e6));
        o.addProperty("online", server.getPlayerList().getPlayerCount());
        o.addProperty("max", server.getMaxPlayers());
        o.addProperty("memUsedMb", usedMb());
        o.addProperty("memMaxMb", Runtime.getRuntime().maxMemory() >> 20);
        o.addProperty("cpu", percent(OS.getProcessCpuLoad()));
        o.addProperty("cpuAll", percent(OS.getCpuLoad()));
        o.addProperty("cores", OS.getAvailableProcessors());
        o.addProperty("threads", ManagementFactory.getThreadMXBean().getThreadCount());
        o.addProperty("worldBytes", worldBytes);
        o.addProperty("freeBytes", freeBytes);
        o.addProperty("minecraft", SharedConstants.getCurrentVersion().name());
        o.addProperty("neoforge", ModList.get().getModContainerById("neoforge").orElseThrow().getModInfo().getVersion().toString());
        o.addProperty("java", Runtime.version().toString());
        o.addProperty("os", OS.getName());
        o.addProperty("world", server.getWorldData().getLevelName());
        o.addProperty("port", server.getPort());
        o.addProperty("difficulty", server.getWorldData().getDifficulty().name().toLowerCase(java.util.Locale.ROOT));
        o.addProperty("gameMode", server.getDefaultGameType().getName());
        o.addProperty("onlineMode", server.usesAuthentication());
        o.addProperty("whitelist", server.isUsingWhitelist());
        o.addProperty("viewDistance", server.getPlayerList().getViewDistance());
        o.addProperty("simulationDistance", server.getPlayerList().getSimulationDistance());
        ServerLevel overworld = server.overworld();
        o.addProperty("weather", overworld.isThundering() ? "thunder" : overworld.isRaining() ? "rain" : "clear");
        o.addProperty("bloodMoon", BloodMoon.isActive(overworld));
        int chunks = 0, entities = 0;
        JsonArray dims = new JsonArray();
        Map<EntityType<?>, Integer> creatures = new HashMap<>();
        for (ServerLevel level : server.getAllLevels()) {
            int c = level.getChunkSource().getLoadedChunksCount(), n = 0;
            for (Entity e : level.getAllEntities()) {
                n++;
                if (e instanceof Mob) creatures.merge(e.getType(), 1, Integer::sum);
            }
            chunks += c;
            entities += n;
            JsonObject d = new JsonObject();
            d.addProperty("id", level.dimension().identifier().toString());
            d.addProperty("players", level.players().size());
            d.addProperty("chunks", c);
            d.addProperty("entities", n);
            dims.add(d);
        }
        o.add("dims", dims);
        JsonArray common = new JsonArray();
        creatures.entrySet().stream().sorted(Map.Entry.<EntityType<?>, Integer>comparingByValue().reversed()).limit(8).forEach(e -> {
            JsonObject c = new JsonObject();
            c.addProperty("name", Words.of(e.getKey().getDescription()));
            c.addProperty("count", e.getValue());
            common.add(c);
        });
        o.add("creatures", common);
        o.addProperty("loadedChunks", chunks);
        o.addProperty("entities", entities);
        long clock = Calendar.overworldClock(server).map(c -> server.clockManager().getInstance(c).totalTicks()).orElse(0L);
        o.addProperty("day", Calendar.day(clock));
        o.addProperty("time", String.format("%02d:%02d", Calendar.hour(clock), Calendar.minute(clock)));
        o.addProperty("season", Calendar.SEASONS[Calendar.season(clock)]);
        o.addProperty("month", Calendar.MONTHS[Calendar.month(clock)]);
        o.addProperty("dayOfMonth", Calendar.dayOfMonth(clock));
        o.addProperty("year", Calendar.year(clock));
        o.addProperty("worldAge", WorldAge.AGES[WorldAge.of(server)]);
        return o.toString();
    }

    public static String players(MinecraftServer server) {
        return Profiles.list(server).toString();
    }

    static String hex(DyeColor c) {
        return String.format("#%06x", c.getTextureDiffuseColor() & 0xFFFFFF);
    }

    private static String tribeName(Tribe t) {
        return Words.of(t.name());
    }

    public static String tribes(MinecraftServer server) {
        Clans clans = Clans.get(server);
        JsonArray out = new JsonArray();
        for (Clans.Clan c : clans.all()) {
            JsonObject o = new JsonObject();
            o.addProperty("id", c.id().toString());
            o.addProperty("name", c.name());
            o.addProperty("colour", hex(DyeColor.byId(c.colour())));
            o.addProperty("age", WorldAge.AGES[c.age()]);
            if (c.pit().isEmpty()) o.add("pit", JsonNull.INSTANCE);
            else {
                var pit = c.pit().get();
                JsonObject p = new JsonObject();
                p.addProperty("x", pit.pos().getX());
                p.addProperty("y", pit.pos().getY());
                p.addProperty("z", pit.pos().getZ());
                p.addProperty("dim", pit.dimension().identifier().toString());
                o.add("pit", p);
            }
            o.addProperty("big", c.isBigPit(server));
            o.addProperty("chunks", c.territory().size());
            JsonArray members = new JsonArray();
            for (Clans.Member m : c.members()) {
                JsonObject mo = new JsonObject();
                mo.addProperty("name", m.name());
                mo.addProperty("rank", Clans.RANKS[m.rank()]);
                mo.addProperty("online", server.getPlayerList().getPlayer(m.id()) != null);
                members.add(mo);
            }
            o.add("members", members);
            JsonObject rep = new JsonObject();
            c.reputation().forEach((k, v) -> {
                try {
                    rep.addProperty(tribeName(Tribe.of(UUID.fromString(k))), v);
                } catch (IllegalArgumentException e) {
                    // not a tribe id
                }
            });
            o.add("reputation", rep);
            out.add(o);
        }
        return out.toString();
    }

    /** /api/npc-tribes: every NPC tribe village the mod tracks (worldgen Tribe Villages and the camps tribes build by player camps), with each player tribe's standing.
     * People are counted only where the village is loaded (null otherwise); stage and stock exist for camps and for villages that joined the growing tribes.
     * Worldgen Tribe Camps from before that are not tracked.
     * {@code mapId} is the village's id in /api/map's tribeVillages.
     */
    public static String npcTribes(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        List<Clans.Clan> clans = List.copyOf(Clans.get(server).all());
        List<? extends com.mechanical.people.Tribesperson> people = overworld.getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(com.mechanical.people.Tribesperson.class), e -> e.isAlive() && e.group() != null);
        JsonArray out = new JsonArray();
        Neighbours neighbours = Neighbours.get(overworld);
        for (AgeRebuild.Village v : AgeRebuild.Villages.get(overworld).villages) {
            Neighbours.Settlement s = neighbours.settlement(v.tribe); // a village that joined the growing tribes
            JsonObject o = npcTribe(overworld, clans, people, v.tribe, v.centre, villageRadius(neighbours, v) + 2, "village", v.age,
                    s == null ? null : s.stage, s == null ? null : s.stock, "npc:" + v.centre.asLong());
            if (s != null) {
                addFood(o, s);
                addRelations(o, neighbours, s);
            }
            out.add(o);
        }
        for (Neighbours.Settlement s : neighbours.settlements) {
            if (Settlements.isVillage(s)) continue; // listed with the villages
            JsonObject o = npcTribe(overworld, clans, people, s.tribe, s.centre, Settlements.radius(s) + 2, "camp", s.age, s.stage, s.stock, "camp:" + s.centre.asLong());
            addFood(o, s);
            addRelations(o, neighbours, s);
            out.add(o);
        }
        return out.toString();
    }

    /** How the tribe stands with the NPC tribes round it (Relations). */
    private static void addRelations(JsonObject o, Neighbours neighbours, Neighbours.Settlement s) {
        JsonObject r = new JsonObject();
        for (Neighbours.Settlement other : com.mechanical.people.Relations.of(neighbours, s))
            r.addProperty(tribeName(other.tribeInfo()), com.mechanical.people.Relations.get(neighbours, s, other));
        o.add("relations", r);
    }

    /** Growing tribes: food in store and what growing needs. */
    private static void addFood(JsonObject o, Neighbours.Settlement s) {
        if (s.ware == null) return;
        o.addProperty("food", s.ware.food);
        o.addProperty("foodNeed", Settlements.FOOD_DAYS * Math.max(1, s.ware.people));
    }

    /** A village's land: its palisade, or the outer wall it has raised. */
    private static int villageRadius(Neighbours neighbours, AgeRebuild.Village v) {
        Neighbours.Settlement s = neighbours.settlement(v.tribe);
        return s == null ? TribeVillageStructure.WALL_R : Settlements.radius(s);
    }

    private static JsonObject npcTribe(ServerLevel level, List<Clans.Clan> clans, List<? extends com.mechanical.people.Tribesperson> people, UUID id, BlockPos centre, int r,
            String kind, int age, Integer stage, int[] stock, String mapId) {
        Tribe t = Tribe.of(id);
        JsonObject o = new JsonObject();
        o.addProperty("id", id.toString());
        o.addProperty("mapId", mapId);
        o.addProperty("name", tribeName(t));
        o.addProperty("colour", hex(t.baseColour()));
        o.addProperty("kind", kind);
        o.addProperty("temperament", t.temperament.name().toLowerCase(java.util.Locale.ROOT));
        o.addProperty("specialty", t.specialty.id());
        o.addProperty("age", WorldAge.AGES[Math.clamp(age, 0, WorldAge.AGES.length - 1)]);
        if (stage == null) o.add("stage", JsonNull.INSTANCE);
        else o.addProperty("stage", stage);
        o.addProperty("x", centre.getX());
        o.addProperty("y", centre.getY());
        o.addProperty("z", centre.getZ());
        boolean loaded = level.isLoaded(centre);
        o.addProperty("loaded", loaded);
        if (!loaded) o.add("people", JsonNull.INSTANCE);
        else {
            JsonObject roles = new JsonObject();
            int total = 0;
            for (var p : people) {
                BlockPos home = p.home();
                if (!p.group().equals(id) || home == null || home.distSqr(centre) > (double) r * r) continue;
                String role = p.isBaby() ? "child" : p.role().name().toLowerCase(java.util.Locale.ROOT);
                roles.addProperty(role, (roles.has(role) ? roles.get(role).getAsInt() : 0) + 1);
                total++;
            }
            JsonObject pe = new JsonObject();
            pe.addProperty("total", total);
            pe.add("roles", roles);
            o.add("people", pe);
        }
        if (stock == null) o.add("stock", JsonNull.INSTANCE);
        else {
            JsonObject st = new JsonObject();
            st.addProperty("wood", stock[Neighbours.Settlement.WOOD]);
            st.addProperty("stone", stock[Neighbours.Settlement.STONE]);
            st.addProperty("hides", stock[Neighbours.Settlement.HIDES]);
            o.add("stock", st);
        }
        JsonObject rep = new JsonObject();
        for (Clans.Clan c : clans) rep.addProperty(c.name(), c.reputation().getOrDefault(id.toString(), t.temperament.start));
        o.add("standing", rep);
        return o;
    }

    /** A tribe's rings with the territory they were made from (size + hash), so they are only rebuilt when the land changes. */
    private record Cached(int size, int hash, List<int[]> rings) {}

    private static final Map<UUID, Cached> OUTLINES = new HashMap<>();

    private static List<int[]> rings(Clans.Clan c) {
        Set<Long> t = c.territory();
        Cached k = OUTLINES.get(c.id());
        if (k == null || k.size != t.size() || k.hash != t.hashCode()) OUTLINES.put(c.id(), k = new Cached(t.size(), t.hashCode(), Outline.of(t)));
        return k.rings;
    }

    /** Village rings by the village record: a village never changes once recorded, so each is outlined once. */
    private static final Map<Villages.Village, List<int[]>> VILLAGE_OUTLINES = new HashMap<>();

    private static final Map<BlockPos, List<int[]>> NPC_OUTLINES = new HashMap<>(), CAMP_OUTLINES = new HashMap<>();

    /** The chunks a circle of {@code r} blocks round {@code c} reaches into. */
    private static Set<Long> circle(BlockPos c, int r) {
        Set<Long> out = new HashSet<>();
        for (int cx = c.getX() - r >> 4; cx <= c.getX() + r >> 4; cx++)
            for (int cz = c.getZ() - r >> 4; cz <= c.getZ() + r >> 4; cz++) {
                int dx = c.getX() - Math.clamp(c.getX(), cx * 16, cx * 16 + 15), dz = c.getZ() - Math.clamp(c.getZ(), cz * 16, cz * 16 + 15);
                if (dx * dx + dz * dz <= r * r) out.add(ChunkPos.pack(cx, cz));
            }
        return out;
    }

    private static JsonArray json(List<int[]> rings) {
        JsonArray out = new JsonArray();
        for (int[] r : rings) {
            JsonArray a = new JsonArray();
            for (int v : r) a.add(v);
            out.add(a);
        }
        return out;
    }

    private static JsonObject mark(String kind, int x, int z) {
        JsonObject j = new JsonObject();
        j.addProperty("kind", kind);
        j.addProperty("x", x);
        j.addProperty("z", z);
        return j;
    }

    /**
     * The Capital's mark with its wall line ("wall": x, z, x, z, ...) and a mark at each gate, once the viewer has seen its
     * middle or any gate: the gates are shut, so most only ever see it from outside.
     */
    private static final java.util.Map<Integer, String> CAPITAL_PLACES = java.util.Map.ofEntries(java.util.Map.entry(1, "castle"), java.util.Map.entry(5, "market"),
            java.util.Map.entry(12, "melee_guild"), java.util.Map.entry(13, "archery_guild"), java.util.Map.entry(14, "magic_guild"), java.util.Map.entry(10, "harbour"),
            java.util.Map.entry(15, "cathedral"), java.util.Map.entry(17, "library"), java.util.Map.entry(18, "arena"), java.util.Map.entry(8, "bank"),
            java.util.Map.entry(7, "craft"), java.util.Map.entry(20, "inn"));

    private static void capital(JsonArray out, Landmarks.Mark m, Seen seen) {
        List<int[]> gates = CapitalRing.gateWays(CapitalRing.FULL_RADIUS);
        if (seen != null && !seen.at(m.x(), m.z()) && gates.stream().noneMatch(g -> seen.at(m.x() + g[0], m.z() + g[1]))) return;
        JsonObject c = mark(m.kind(), m.x(), m.z());
        JsonArray wall = new JsonArray();
        for (int[] p : CapitalPlan.PLAN.wall) {
            wall.add(m.x() + p[0]);
            wall.add(m.z() + p[1]);
        }
        c.add("wall", wall);
        out.add(c);
        for (CapitalPlan.Landmark l : CapitalPlan.PLAN.landmarks) { // its places, by the plan's numbers
            String place = CAPITAL_PLACES.get(l.n());
            if (place != null) out.add(mark("capital_" + place, m.x() + l.x(), m.z() + l.z()));
        }
        for (int[] g : gates) out.add(mark("capital_" + (g[3] > 0 ? "south" : g[3] < 0 ? "north" : g[2] < 0 ? "west" : "east") + "_gate", m.x() + g[0], m.z() + g[1]));
    }

    private static JsonObject point(int[] xz) {
        JsonObject p = new JsonObject();
        p.addProperty("x", xz[0]);
        p.addProperty("z", xz[1]);
        return p;
    }

    /** Centre (block coordinates) of the territory chunk nearest the territory's centroid, so the label always sits on the tribe's land. */
    static int[] label(Collection<Long> chunks) {
        double cx = 0, cz = 0;
        for (long c : chunks) {
            cx += ChunkPos.getX(c);
            cz += ChunkPos.getZ(c);
        }
        cx /= Math.max(chunks.size(), 1);
        cz /= Math.max(chunks.size(), 1);
        long best = 0;
        double bd = Double.MAX_VALUE;
        for (long c : chunks) {
            double d = Math.pow(ChunkPos.getX(c) - cx, 2) + Math.pow(ChunkPos.getZ(c) - cz, 2);
            if (d < bd) {
                bd = d;
                best = c;
            }
        }
        return new int[] {ChunkPos.getX(best) * 16 + 8, ChunkPos.getZ(best) * 16 + 8};
    }

    private static JsonObject fire(int x, int z, String kind, UUID tribe) {
        JsonObject f = new JsonObject();
        f.addProperty("x", x);
        f.addProperty("z", z);
        f.addProperty("kind", kind);
        if (tribe == null) f.add("tribe", JsonNull.INSTANCE);
        else f.addProperty("tribe", tribe.toString());
        return f;
    }

    /** What a player may see on the in-game map: the chunks their group explored, other tribes only once the group has walked
     * on their land ({@code walked}), and their own tribe (null without one), shown whole. */
    public record Seen(LongPredicate chunk, LongPredicate walked, UUID clan) {
        boolean been(Set<Long> land) {
            return land.stream().anyMatch(walked::test);
        }

        boolean at(int x, int z) {
            return chunk.test(ChunkPos.pack(x >> 4, z >> 4));
        }

        Set<Long> of(Set<Long> chunks) {
            return chunks.stream().filter(chunk::test).collect(Collectors.toSet());
        }
    }

    public static String map(MinecraftServer server) {
        return map(server, null);
    }

    /** /api/map: overworld players, fires (tribe pits and the mod's tracked camps, no world scan), tribe outlines with the chunks their pit keeps loaded, and vanilla villages.
     * With {@code seen} (the in-game map) only what that player may know is in it, and no players (MapNetwork.People has those).
     */
    public static String map(MinecraftServer server, Seen seen) {
        Clans clans = Clans.get(server);
        ServerLevel overworld = server.overworld();
        JsonObject o = new JsonObject();
        JsonArray players = new JsonArray();
        for (ServerPlayer p : seen == null ? overworld.players() : List.<ServerPlayer>of()) {
            JsonObject j = new JsonObject();
            j.addProperty("uuid", p.getUUID().toString());
            j.addProperty("name", p.getGameProfile().name());
            j.addProperty("x", Math.round(p.getX() * 10) / 10.0);
            j.addProperty("z", Math.round(p.getZ() * 10) / 10.0);
            j.addProperty("yaw", Math.round(p.getYRot()));
            Clans.Clan c = clans.clanOf(p.getUUID());
            if (c == null) j.add("tribe", JsonNull.INSTANCE);
            else j.addProperty("tribe", c.id().toString());
            players.add(j);
        }
        o.add("players", players);
        JsonArray fires = new JsonArray(), tribes = new JsonArray();
        List<BlockPos> pits = new java.util.ArrayList<>();
        OUTLINES.keySet().removeIf(id -> clans.all().stream().noneMatch(c -> c.id().equals(id)));
        for (Clans.Clan c : clans.all()) {
            boolean own = seen == null || c.id().equals(seen.clan);
            if (!own && !seen.been(c.territory())) continue;
            c.pit().filter(g -> g.dimension().equals(overworld.dimension()) && (own || seen.at(g.pos().getX(), g.pos().getZ()))).ifPresent(g -> {
                pits.add(g.pos());
                fires.add(fire(g.pos().getX(), g.pos().getZ(), c.isBigPit(server) ? "big_fire_pit" : "fire_pit", c.id()));
            });
            if (c.territory().isEmpty() || c.pit().filter(g -> !g.dimension().equals(overworld.dimension())).isPresent()) continue;
            Set<Long> land = own ? c.territory() : seen.of(c.territory());
            if (land.isEmpty()) continue;
            JsonObject t = new JsonObject();
            t.addProperty("id", c.id().toString());
            t.addProperty("name", c.name());
            t.addProperty("colour", hex(DyeColor.byId(c.colour())));
            t.add("rings", json(own ? rings(c) : Outline.of(land)));
            t.addProperty("chunks", land.size());
            // the pit is in the overworld here (other dimensions were skipped); its force-loaded square is a fixed 5x5, cheap to outline each time
            t.add("loaded", json(c.pit().filter(g -> own).map(g -> Outline.of(Territory.square(ChunkPos.containing(g.pos()), Clans.LOAD_RADIUS))).orElse(List.of())));
            t.add("label", point(label(land)));
            tribes.add(t);
        }
        for (CampAge.Camp camp : CampAge.get(overworld).camps()) {
            BlockPos at = camp.centre;
            if (seen != null && !seen.at(at.getX(), at.getZ())) continue;
            if (pits.stream().anyMatch(p -> Math.abs(p.getX() - at.getX()) <= 2 && Math.abs(p.getY() - at.getY()) <= 2 && Math.abs(p.getZ() - at.getZ()) <= 2)) continue;
            boolean pit = overworld.isLoaded(at) && FirePit.isPit(overworld.getBlockState(at));
            fires.add(fire(at.getX(), at.getZ(), pit ? "fire_pit" : "campfire", null));
        }
        o.add("fires", fires);
        o.add("tribes", tribes);
        JsonArray villages = new JsonArray();
        for (Villages.Village v : Villages.get(overworld).all()) {
            Set<Long> land = seen == null ? v.chunks() : seen.of(v.chunks());
            if (land.isEmpty()) continue;
            JsonObject j = new JsonObject();
            j.addProperty("name", v.name());
            j.addProperty("kind", v.kind());
            j.add("rings", json(seen == null ? VILLAGE_OUTLINES.computeIfAbsent(v, k -> Outline.of(k.chunks())) : Outline.of(land)));
            j.add("label", point(label(land)));
            villages.add(j);
        }
        o.add("villages", villages);
        // NPC tribe villages, from the record AgeRebuild keeps of them: their land is what clan.Lands announces, in whole chunks
        JsonArray npc = new JsonArray();
        for (AgeRebuild.Village v : AgeRebuild.Villages.get(overworld).villages) {
            int vr = villageRadius(Neighbours.get(overworld), v) + 2;
            Set<Long> land = seen == null ? null : seen.of(circle(v.centre, vr));
            if (land != null && (land.isEmpty() || !seen.been(circle(v.centre, vr)))) continue;
            Tribe t = Tribe.of(v.tribe);
            JsonObject j = new JsonObject();
            j.addProperty("id", "npc:" + (seen == null ? v.centre.asLong() : npc.size())); // the centre may be unexplored: never in a player's id
            j.addProperty("name", tribeName(t));
            j.addProperty("colour", hex(t.baseColour()));
            j.add("rings", json(land == null ? NPC_OUTLINES.computeIfAbsent(v.centre.atY(vr), c -> Outline.of(circle(v.centre, vr))) : Outline.of(land)));
            j.add("label", point(land == null || seen.at(v.centre.getX(), v.centre.getZ()) ? new int[] {v.centre.getX(), v.centre.getZ()} : label(land)));
            npc.add(j);
        }
        // a tribe's camp built by a player camp (Neighbours.Settlement): its palisade ring, in its tribe's colour
        for (Neighbours.Settlement s : Neighbours.get(overworld).settlements) {
            if (Settlements.isVillage(s)) continue; // drawn with the villages
            int r = Settlements.radius(s) + 2;
            Set<Long> land = seen == null ? null : seen.of(circle(s.centre, r));
            if (land != null && (land.isEmpty() || !seen.been(circle(s.centre, r)))) continue;
            Tribe t = Tribe.of(s.tribe);
            JsonObject j = new JsonObject();
            j.addProperty("id", "camp:" + (seen == null ? s.centre.asLong() : npc.size())); // the centre may be unexplored: never in a player's id
            j.addProperty("name", tribeName(t));
            j.addProperty("colour", hex(t.baseColour()));
            j.add("rings", json(land == null ? CAMP_OUTLINES.computeIfAbsent(s.centre.atY(r), c -> Outline.of(circle(s.centre, r))) : Outline.of(land)));
            j.add("label", point(land == null || seen.at(s.centre.getX(), s.centre.getZ()) ? new int[] {s.centre.getX(), s.centre.getZ()} : label(land)));
            npc.add(j);
        }
        o.add("tribeVillages", npc);
        JsonArray landmarks = new JsonArray();
        for (Landmarks.Mark m : Landmarks.get(overworld).all()) {
            if (m.kind().equals("capital")) {
                capital(landmarks, m, seen);
                continue;
            }
            if (seen != null && !seen.at(m.x(), m.z())) continue;
            if (seen != null && m.kind().equals("tribe_village") && !seen.been(circle(new BlockPos(m.x(), 0, m.z()), TribeVillageStructure.WALL_R + 2))) continue;
            JsonObject j = mark(m.kind(), m.x(), m.z());
            if (!m.name().isEmpty()) j.addProperty("name", m.name());
            landmarks.add(j);
        }
        // the admin map shows every stone, been to or not; shortcut: 2 regions (8-12k blocks) round 0,0, widen for a bigger world
        if (seen == null) com.mechanical.map.MapNetwork.addStones(overworld, landmarks, 0, 0, 2);
        o.add("landmarks", landmarks);
        return o.toString();
    }
}
