package com.mechanical.map;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mechanical.Mechanical;
import com.mechanical.clan.Clans;
import com.mechanical.clan.Lands;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.QuartPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Names for the overworld's land. A landmass of up to {@link #ISLAND_LIMIT} cells is an island with one name; anything larger
 * is cut into regions about {@link #REGION} blocks across with ragged borders. Everything is worked out from the seed (the
 * continentalness noise), so ungenerated land counts too. A name is made when somebody first sets foot there and saved; the
 * map shows it to whoever's tribe has been there, and walking in shows the land title (never inside somebody's land).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Areas extends SavedData {
    /** In {@link Landmass#CELL} cells: 4000 is about 16 km². Measured 2026-12-03: nearly all land is far over 32000. */
    static final int ISLAND_LIMIT = 4000;
    /** Smaller than this many cells is a skerry and has no name. */
    static final int SMALLEST = 5;
    static final int REGION = 4000;
    private static final double WARP = 700, WARP_SCALE = 900;
    /** Continentalness (quantized by 10000) above this is land: vanilla's ocean/coast border. */
    private static final long COAST = -1900;
    /** Checks come every 2 s; a new area must hold for this many before it is announced, so a ragged border does not flicker. */
    private static final int EVERY_TICKS = 40, STEADY = 3, AGAIN_TICKS = 20 * 60 * 10;

    /** A place before it has a name: {@code x}/{@code z} where the map would write it. */
    record Spot(String key, boolean island, int x, int z) {}

    public record Area(String key, String name, boolean island, int x, int z, Set<UUID> visitors) {
        static final Codec<Area> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("key").forGetter(Area::key),
                Codec.STRING.fieldOf("name").forGetter(Area::name),
                Codec.BOOL.fieldOf("island").forGetter(Area::island),
                Codec.INT.fieldOf("x").forGetter(Area::x),
                Codec.INT.fieldOf("z").forGetter(Area::z),
                UUIDUtil.STRING_CODEC.listOf().<Set<UUID>>xmap(HashSet::new, List::copyOf).fieldOf("visitors").forGetter(Area::visitors))
                .apply(i, Area::new));
    }

    static final Codec<Areas> CODEC = Area.CODEC.listOf().xmap(Areas::new, a -> List.copyOf(a.areas.values()));
    private static final SavedDataType<Areas> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "areas"),
            Areas::new, CODEC);

    private final Map<String, Area> areas = new HashMap<>();

    Areas() {}

    private Areas(List<Area> saved) {
        for (Area a : saved) areas.put(a.key, a);
    }

    static Areas get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** The named area for this spot, made now if nobody has been there, with {@code player} among its visitors. */
    Area visit(long seed, Spot spot, UUID player) {
        Area area = areas.computeIfAbsent(spot.key, k -> {
            setDirty();
            return new Area(k, newName(seed, spot), spot.island, spot.x, spot.z, new HashSet<>());
        });
        if (area.visitors.add(player)) setDirty();
        return area;
    }

    /**
     * The Wardens' Clearing on the map (docs/wardens-clearing-plan.md §5): its name at 4 to 6 points round the ring, as
     * areas of their own; a player walking in adds themself to their visitors, so their tribe sees the name.
     */
    public static void visitClearing(ServerPlayer player, com.mechanical.worldgen.@org.jspecify.annotations.Nullable WardLine line) {
        if (line == null) return;
        Areas areas = get(player.level().getServer());
        List<double[]> spots = com.mechanical.worldgen.WardensClearing.labels(line);
        for (int i = 0; i < spots.size(); i++) {
            double[] p = spots.get(i);
            Area a = areas.areas.computeIfAbsent("wardens_clearing:" + i, k -> new Area(k, "The Wardens' Clearing", false, (int) p[0], (int) p[1], new HashSet<>()));
            if (a.visitors.add(player.getUUID())) areas.setDirty();
        }
    }

    /** The areas any of {@code who} has been to. */
    List<Area> known(Set<UUID> who) {
        return areas.values().stream().filter(a -> a.visitors.stream().anyMatch(who::contains)).toList();
    }

    /** The map's marks with the names the viewer's tribe has earned added. */
    static String withAreas(MinecraftServer server, UUID viewer, String json) {
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        JsonArray out = new JsonArray();
        for (Area a : get(server).known(ExploredMap.group(server, viewer))) {
            JsonObject j = new JsonObject();
            j.addProperty("name", a.name);
            j.addProperty("island", a.island);
            j.addProperty("x", a.x);
            j.addProperty("z", a.z);
            out.add(j);
        }
        o.add("areas", out);
        return o.toString();
    }

    // ------------------------------------------------------------------ names

    private static final String[] FIRST = {"Eld", "Varn", "Hrafn", "Skar", "Ulf", "Mist", "Thorn", "Frost", "Amber", "Raven",
            "Grim", "Sol", "Fen", "Ash", "Birk", "Storm", "Elk", "Hollow", "Iron", "Moss", "Wyr", "Dun", "Kettle", "Orm",
            "Salt", "Vester", "Aud", "Bryn", "Crow", "Heim", "Isa", "Lind", "Njord", "Rime", "Sten", "Tarn", "Ymir", "Gald"};
    private static final String[] ISLE_END = {"holm", "ey", "skerry", "ness", "oy", "stack", "ay", "wick"};
    private static final String[] LAND_END = {"mark", "march", "reach", "wold", "heim", "dale", "moor", "fell", "garth", "land"};
    private static final String[] ISLE_FORM = {"%s", "Isle of %s", "%s Isle"};
    private static final String[] LAND_FORM = {"The %s", "%s", "The %s"};

    /** From the seed and the place; re-rolled while some other area already carries the same word. */
    private String newName(long seed, Spot spot) {
        RandomSource r = RandomSource.create(seed ^ spot.key.hashCode() * 0x9E3779B97F4A7C15L);
        String[] ends = spot.island ? ISLE_END : LAND_END, forms = spot.island ? ISLE_FORM : LAND_FORM;
        while (true) {
            String word = FIRST[r.nextInt(FIRST.length)] + ends[r.nextInt(ends.length)];
            String name = String.format(forms[r.nextInt(forms.length)], word);
            // 38 beginnings x 8 or more ends: after that many areas a repeat is allowed rather than looping for ever
            if (areas.size() >= FIRST.length * ends.length / 2 || areas.values().stream().noneMatch(a -> a.name.contains(word))) return name;
        }
    }

    // ------------------------------------------------------------------ places

    /** Finds the area at a block, remembering the landmasses it has filled. One thread at a time. */
    static final class Finder {
        private final long seed;
        private final Landmass.Ground ground;
        /** Island cells to their spot; skerries to null. */
        private final Long2ObjectOpenHashMap<Spot> small = new Long2ObjectOpenHashMap<>();
        private final LongOpenHashSet large = new LongOpenHashSet();

        Finder(long seed, Landmass.Ground ground) {
            this.seed = seed;
            this.ground = ground;
        }

        /** The area at block x, z, or null at sea and on skerries. */
        Spot at(int x, int z) {
            int cx = Math.floorDiv(x, Landmass.CELL), cz = Math.floorDiv(z, Landmass.CELL);
            if (!ground.land(cx, cz)) return null;
            long cell = ChunkPos.pack(cx, cz);
            if (small.containsKey(cell)) return small.get(cell);
            if (!large.contains(cell)) {
                Landmass.Mass mass = Landmass.fill(ground, cx, cz, ISLAND_LIMIT);
                // a fill that gave up may have started next to cells already known: they are all one large landmass
                if (!mass.whole()) large.addAll(mass.cells());
                else {
                    Spot spot = mass.cells().size() < SMALLEST ? null : island(mass);
                    for (long c : mass.cells()) small.put(c, spot);
                    return spot;
                }
            }
            return region(x, z);
        }

        /** Written on the island's cell nearest its middle. */
        private static Spot island(Landmass.Mass mass) {
            double mx = 0, mz = 0;
            for (long c : mass.cells()) {
                mx += ChunkPos.getX(c);
                mz += ChunkPos.getZ(c);
            }
            mx /= mass.cells().size();
            mz /= mass.cells().size();
            long best = 0;
            double near = Double.MAX_VALUE;
            for (long c : mass.cells()) {
                double d = Math.hypot(ChunkPos.getX(c) - mx, ChunkPos.getZ(c) - mz);
                if (d < near || d == near && c < best) {
                    near = d;
                    best = c;
                }
            }
            return new Spot("isle:" + mass.id(), true, ChunkPos.getX(best) * Landmass.CELL + Landmass.CELL / 2,
                    ChunkPos.getZ(best) * Landmass.CELL + Landmass.CELL / 2);
        }

        /** Voronoi regions round one jittered site per {@link #REGION} square, the borders bent by noise. */
        private Spot region(int x, int z) {
            double wx = x + WARP * noise(x, z, 1), wz = z + WARP * noise(x, z, 2);
            int gx = (int) Math.floor(wx / REGION), gz = (int) Math.floor(wz / REGION);
            int bx = gx, bz = gz, sx = 0, sz = 0;
            double near = Double.MAX_VALUE;
            for (int i = gx - 1; i <= gx + 1; i++)
                for (int k = gz - 1; k <= gz + 1; k++) {
                    RandomSource r = RandomSource.create(mix(i, k, 0));
                    int px = (int) ((i + 0.2 + 0.6 * r.nextDouble()) * REGION), pz = (int) ((k + 0.2 + 0.6 * r.nextDouble()) * REGION);
                    double d = Math.hypot(wx - px, wz - pz);
                    if (d < near) {
                        near = d;
                        bx = i;
                        bz = k;
                        sx = px;
                        sz = pz;
                    }
                }
            // the name is written on the region's site; when that is out at sea, where the first visitor stood
            boolean dry = ground.land(Math.floorDiv(sx, Landmass.CELL), Math.floorDiv(sz, Landmass.CELL));
            return new Spot("region:" + bx + ":" + bz, false, dry ? sx : x, dry ? sz : z);
        }

        private long mix(int x, int z, int salt) {
            return (seed + salt) * 0x9E3779B97F4A7C15L ^ x * 341873128712L ^ z * 132897987541L;
        }

        /** Smooth value noise, -1..1. */
        private double noise(int x, int z, int salt) {
            double fx = x / WARP_SCALE, fz = z / WARP_SCALE;
            int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
            double tx = fx - ix, tz = fz - iz;
            tx = tx * tx * (3 - 2 * tx);
            tz = tz * tz * (3 - 2 * tz);
            double a = corner(ix, iz, salt), b = corner(ix + 1, iz, salt), c = corner(ix, iz + 1, salt), d = corner(ix + 1, iz + 1, salt);
            return a + (b - a) * tx + (c - a) * tz + (a - b - c + d) * tx * tz;
        }

        private double corner(int x, int z, int salt) {
            return RandomSource.create(mix(x, z, salt)).nextDouble() * 2 - 1;
        }
    }

    // ------------------------------------------------------------------ players

    private static final class Walker {
        String candidate, announced;
        int held;
        boolean looking;
        /** Area key -> tick it was last announced. */
        final Map<String, Integer> shown = new HashMap<>();
    }

    private static final Map<UUID, Walker> WALKERS = new HashMap<>();
    private static ExecutorService worker;
    private static Finder finder;

    @SubscribeEvent
    static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % EVERY_TICKS != 0) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level().dimension() != Level.OVERWORLD || p.isSpectator()) continue;
            Walker walker = WALKERS.computeIfAbsent(p.getUUID(), k -> new Walker());
            if (walker.looking || !ready(server)) continue;
            walker.looking = true;
            UUID id = p.getUUID();
            int x = p.getBlockX(), z = p.getBlockZ();
            Finder f = finder;
            // a fill of a large landmass takes tens of milliseconds: not on the server thread
            worker.execute(() -> {
                Spot spot;
                try {
                    spot = f.at(x, z);
                } catch (RuntimeException e) {
                    Mechanical.LOGGER.warn("Mechanical areas: could not look up {} {}", x, z, e);
                    spot = null;
                }
                Spot found = spot;
                server.execute(() -> {
                    walker.looking = false;
                    ServerPlayer now = server.getPlayerList().getPlayer(id);
                    if (now != null && f == finder) arrive(server, now, walker, found);
                });
            });
        }
    }

    /** Server thread. At sea nothing changes: sailing out and back is not a new arrival. */
    private static void arrive(MinecraftServer server, ServerPlayer player, Walker walker, Spot spot) {
        if (spot == null || player.level().dimension() != Level.OVERWORLD) return;
        walker.held = spot.key().equals(walker.candidate) ? walker.held + 1 : 1;
        walker.candidate = spot.key();
        if (walker.held < STEADY) return;
        ServerLevel level = server.overworld();
        Area area = get(server).visit(level.getSeed(), spot, player.getUUID());
        if (area.key.equals(walker.announced)) return;
        // somebody's land has the screen; the area is told once the player is out of it
        if (Lands.landAt(Clans.get(server), level, player.getUUID(), player.position()) != null) return;
        walker.announced = area.key;
        Integer before = walker.shown.put(area.key, server.getTickCount());
        if (before != null && server.getTickCount() - before < AGAIN_TICKS) return;
        PacketDistributor.sendToPlayer(player, new Lands.Entered(Lands.AREA, area.name, DyeColor.LIGHT_GRAY.getId(), area.island ? 1 : 0));
        var holder = server.getAdvancements().get(Identifier.fromNamespaceAndPath(Mechanical.MODID, "wilderness/named_land"));
        if (holder != null) player.getAdvancements().award(holder, "done");
    }

    /** Builds the finder for this world; false when its overworld is not shaped by the noise (flat worlds, other generators). */
    private static boolean ready(MinecraftServer server) {
        if (finder != null) return true;
        ServerLevel level = server.overworld();
        if (!(level.getChunkSource().getGenerator().getBiomeSource() instanceof MultiNoiseBiomeSource)) return false;
        var settings = server.registryAccess().lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD).value();
        // its own uncached sampler: only the worker thread touches it
        Climate.Sampler sampler = RandomState.create(server.registryAccess().lookupOrThrow(Registries.NOISE), level.getSeed(), settings)
                .createClimateSampler(SamplerContext.EMPTY_UNCACHED);
        finder = new Finder(level.getSeed(), (cx, cz) -> sampler.sample(QuartPos.fromBlock(cx * Landmass.CELL + Landmass.CELL / 2), 0,
                QuartPos.fromBlock(cz * Landmass.CELL + Landmass.CELL / 2)).continentalness() > COAST);
        worker = Executors.newSingleThreadExecutor(task -> {
            Thread t = new Thread(task, "mechanical-areas");
            t.setDaemon(true);
            return t;
        });
        return true;
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        WALKERS.remove(event.getEntity().getUUID());
    }

    /** The next world has another seed. */
    @SubscribeEvent
    static void onStopping(ServerStoppingEvent event) {
        WALKERS.clear();
        if (worker != null) worker.shutdownNow();
        worker = null;
        finder = null;
    }
}
