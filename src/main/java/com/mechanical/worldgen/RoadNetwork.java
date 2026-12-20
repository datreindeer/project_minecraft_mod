package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.function.LongPredicate;
import java.util.function.Supplier;

import com.mechanical.Mechanical;
import com.mechanical.village.Medieval;
import com.mechanical.village.MedievalTown;
import com.mechanical.village.TownLands;
import com.mechanical.worldgen.region.TownSites;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The endless road network (docs/terrain-v2-plan.md "Ett vägnät utan slut"). Everything follows from the seed, so any
 * part of it can be worked out on its own, in any order and from any worldgen thread.
 *
 * <ul>
 * <li>The world is cut into {@link #HUB} block squares. Each has a hub: the medieval town nearest its middle, else a
 * crossroads on good ground (none in open sea).</li>
 * <li>Main roads link the hubs: first the ones going east, then the ones going south, which walk the east ones' way where
 * they can (half price), so roads going the same way merge. A diagonal one only where both other ways round are sea.</li>
 * <li>Every other town gets a road to the nearest main road of its square; Tribe Villages and Ancient Oaks a trail.</li>
 * <li>Where no land way exists (sea), the road ends at a jetty on the coast, from both sides.</li>
 * </ul>
 * The search runs on a coarse height taken from the terrain's {@code offset} density function (about 6 µs a point,
 * median error 2 blocks); only the chosen line is then measured with the generator's real base height.
 */
final class RoadNetwork {
    static final int HUB = 1536, EDGE_MARGIN = 448, APPROACH = 38, TOWN_SPUR = 1024, TRAIL_SPUR = 768;
    /** A road leaves a town's gate dead straight this far (past the towers and the wall's foot) before it bends. */
    static final int GATE_STRAIGHT = 22;
    static final double TRAIL_DETOUR = 2.5;
    /** A trail whose profile would need a deeper cut or higher fill than this is not built. */
    static final int TRAIL_WORKS = 10;

    /** CAMP: round, one way in (Tribe Village, Ancient Oak); SITE: any other structure, reached from the side facing the road. */
    enum Kind { TOWN, CAMP, SITE, CROSSING, CAPITAL }

    /**
     * A way in: the point in the wall line (walk height y) and the way out of it; {@code ix, iz}: where the road goes on
     * inside as a trodden lane over the open ground (Trails.lane) to meet the place's own paths, or x, z where it needs none;
     * {@code keep}: what the lane goes round (a structure's pieces).
     */
    record Port(int x, int z, int dx, int dz, int y, int ix, int iz, List<BoundingBox> keep) {
        Port(int x, int z, int dx, int dz, int y) {
            this(x, z, dx, dz, y, x, z);
        }

        Port(int x, int z, int dx, int dz, int y, int ix, int iz) {
            this(x, z, dx, dz, y, ix, iz, List.of());
        }

        boolean lane() {
            return ix != x || iz != z;
        }
    }

    /** A place roads lead to. {@code wall}: a town's walls {minX, minZ, maxX, maxZ}; {@code radius}: a round camp's. */
    record Place(long id, String name, Kind kind, int x, int z, List<Port> ports, int[] wall, int radius, Medieval.Style style) {
        boolean blocks(int bx, int bz, int townMargin) {
            if (kind == Kind.CAPITAL) return inCapital(this, bx, bz, CAPITAL_BERTH) || onWaterGateRun(this, bx, bz);
            int m = kind == Kind.TOWN ? townMargin : 1;
            if (wall != null) return bx >= wall[0] - m && bx <= wall[2] + m && bz >= wall[1] - m && bz <= wall[3] + m;
            return radius > 0 && Math.hypot(bx - x, bz - z) < radius + 3;
        }

        /** The way in that suits a road coming from tx,tz best. */
        Port portFor(int tx, int tz) {
            return ports.stream().min(Comparator.comparingDouble(p -> Math.hypot(p.x + p.dx * 60.0 - tx, p.z + p.dz * 60.0 - tz))).orElseThrow();
        }
    }

    /**
     * Something else roads should lead to, beside the structures tagged {@code mechanical:trail_connected}: it answers, from
     * the seed alone (no chunks), which of its places lie in a box of blocks, the same every time. Added once at mod setup
     * ({@link #SOURCES}); each place then gets a trail to the nearest road like any camp (docs/terrain-v2-plan.md).
     */
    interface Source {
        List<Place> places(RoadNetwork net, int x0, int z0, int x1, int z1);
    }

    static final List<Source> SOURCES = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** A round place for a {@link Source}: a way in on each side, at the land's own height. {@code id}: its own, the same every time. */
    Place spot(long id, String name, int x, int z, int radius) {
        List<Port> ports = new ArrayList<>();
        for (int[] d : new int[][] {{0, -1}, {0, 1}, {-1, 0}, {1, 0}}) {
            int px = x + d[0] * (radius + 3), pz = z + d[1] * (radius + 3);
            ports.add(new Port(px, pz, d[0], d[1], Math.max(walk(px, pz), world.gen.getSeaLevel())));
        }
        return new Place(id, name, Kind.CAMP, x, z, ports, null, radius, null);
    }

    /**
     * One road: samples a block apart from its start to its end, {@code h} the walking height in half blocks,
     * {@code ground} the height the land asked for there (what the cuts and fills are measured against).
     * {@code startTown}/{@code endTown}: the paving style of a town at that end (else null). {@code wet}: water lies
     * under the sample and no bridge carries the road over it (a ford on a causeway: what planning tries again to avoid).
     * {@code lane}: the sample lies in the bed of a road this one follows, at that road's height.
     */
    record Road(long id, boolean main, double[] x, double[] z, int[] h, float[] ground, boolean[] onBridge, List<StoneBridge.Plan> bridges,
            Medieval.Style startTown, Medieval.Style endTown, Jetty jetty, Set<Long> legs, BoundingBox box, boolean[] wet, boolean[] lane) {
        Road(long id, boolean main, double[] x, double[] z, int[] h, float[] ground, boolean[] onBridge, List<StoneBridge.Plan> bridges,
                Medieval.Style startTown, Medieval.Style endTown, Jetty jetty, Set<Long> legs, BoundingBox box) {
            this(id, main, x, z, h, ground, onBridge, bridges, startTown, endTown, jetty, legs, box, new boolean[x.length], new boolean[x.length]);
        }

        int size() {
            return x.length;
        }

        /** Whether the road stands on a span here: the land lies far under it and no planned bridge carries it (Trails.span). */
        boolean spans(int k) {
            return !onBridge[k] && h[k] / 2F - ground[k] > Trails.SPAN_DROP;
        }
    }

    /** A harbour jetty from the first water column x,z out along d, its deck one above the water at y. */
    record Jetty(int x, int z, Direction d, int water) {}

    /** A planned connection: its roads (two half roads to jetties where the sea is in the way) and whether it joins its ends. */
    record Link(List<Road> roads, boolean connected, Port from, Port to) {
        static final Link NONE = new Link(List.of(), false, null, null);
    }

    /** What the network needs of a world: no loaded chunks, so the map tool can run it for any seed. */
    record World(ChunkGenerator gen, RandomState rs, ChunkGeneratorStructureState state, LevelHeightAccessor heights, RegistryAccess access,
            StructureTemplateManager templates, ResourceKey<Level> dimension) {}

    private record Spread(StructureSet set, RandomSpreadStructurePlacement placement, boolean towns, Map<Long, FutureTask<Optional<Place>>> found) {}

    private static final TagKey<Structure> CONNECTED = Trails.CONNECTED;

    final World world;
    private final List<Spread> spreads = new ArrayList<>();
    private final DensitySampler offset, jagged;
    final com.mechanical.worldgen.region.RegionEngine rivers;
    private final Map<Long, float[]> tiles = new ConcurrentHashMap<>();
    private final Map<Long, Integer> columns = new ConcurrentHashMap<>();
    private final Map<Long, FutureTask<Optional<Place>>> hubs = new ConcurrentHashMap<>();
    private final Map<Long, FutureTask<Link>> edges = new ConcurrentHashMap<>(), spurs = new ConcurrentHashMap<>();
    private final Map<Long, FutureTask<Optional<WardAnchors.Anchors>>> anchors = new ConcurrentHashMap<>();
    private final Map<Long, FutureTask<Optional<Inner>>> inner = new ConcurrentHashMap<>();
    private final Map<Long, FutureTask<int[]>> lanePaths = new ConcurrentHashMap<>();

    /** A network planned as if The Old Ward were not there (game tests of a classic.mainquest=false world). */
    private final boolean wardless;

    RoadNetwork(World world) {
        this(world, false);
    }

    RoadNetwork(World world, boolean wardless) {
        this.world = world;
        this.wardless = wardless;
        this.rivers = com.mechanical.worldgen.region.RegionEngine.of(com.mechanical.worldgen.region.RegionCheck.engineSeed(world.state.getLevelSeed()));
        this.offset = world.rs.getSampler(world.access.lookupOrThrow(Registries.DENSITY_FUNCTION)
                .getOrThrow(ResourceKey.create(Registries.DENSITY_FUNCTION, Identifier.withDefaultNamespace("overworld/offset"))).value());
        this.jagged = world.rs.getSampler(world.access.lookupOrThrow(Registries.DENSITY_FUNCTION)
                .getOrThrow(ResourceKey.create(Registries.DENSITY_FUNCTION, Identifier.withDefaultNamespace("overworld/jaggedness"))).value());
        for (Holder<StructureSet> set : world.state.possibleStructureSets()) {
            if (set.value().placement() instanceof RandomSpreadStructurePlacement p
                    && set.value().structures().stream().anyMatch(e -> e.structure().is(CONNECTED))) {
                boolean towns = set.value().structures().stream()
                        .anyMatch(e -> e.structure().value() instanceof MedievalTownStructure t && !t.village); // villages are reached by trails
                spreads.add(new Spread(set.value(), p, towns, new ConcurrentHashMap<>()));
            }
        }
        if (!wardless) WardLine.start(this); // binds the line to the town sites before anything asks for a village (RoadPrewarm makes this at level load)
    }

    /**
     * Planning's own threads. A task is only ever *run* by calling {@link #once}, which runs it on the caller's thread
     * unless another thread is running it already: so a waiter always waits for work in progress, never for work in a
     * queue, and no number of busy threads can lock this up (tasks only depend downward: spur, link, hub, place).
     */
    private static final java.util.concurrent.ExecutorService POOL = java.util.concurrent.Executors.newFixedThreadPool(
            Math.max(2, Runtime.getRuntime().availableProcessors() - 2), r -> {
                Thread t = new Thread(r, "mechanical-road-planner");
                t.setDaemon(true);
                return t;
            });

    /** Starts every piece on the pool; the caller then asks for each in turn, doing whatever nobody has started yet. */
    private static <T> void ahead(List<T> pieces, java.util.function.Consumer<T> compute) {
        if (pieces.size() < 2) return;
        for (T piece : pieces)
            POOL.execute(() -> {
                try {
                    compute.accept(piece);
                } catch (RuntimeException e) { // whoever asks for the value gets the error
                    Mechanical.LOGGER.debug("road planning piece failed", e);
                }
            });
    }

    /** Computes a value once, whatever thread asks; others wait. The tasks only depend downward (spur, edge, hub, place). */
    private static <T> T once(Map<Long, FutureTask<T>> map, long key, Supplier<T> make) {
        if (map.size() > 20_000) map.clear(); // shortcut: crude bound; everything is recomputed the same if asked again
        FutureTask<T> task = map.computeIfAbsent(key, k -> new FutureTask<>(make::get));
        task.run();
        try {
            return task.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (ExecutionException e) {
            map.remove(key, task);
            throw new IllegalStateException("road planning failed", e.getCause());
        }
    }

    /** A network for any seed with the overworld's own generator, no world needed: the map tool and the tests. */
    private static final Map<Long, RoadNetwork> TESTED = new ConcurrentHashMap<>();

    /** One network a seed for the game tests that only read it: its roads are planned once, not once a test. */
    static RoadNetwork forTest(net.minecraft.server.MinecraftServer server, long seed) {
        return TESTED.computeIfAbsent(seed, s -> forSeed(server, s));
    }

    static RoadNetwork forSeed(net.minecraft.server.MinecraftServer server, long seed) {
        return forSeed(server, seed, false);
    }

    static RoadNetwork forSeed(net.minecraft.server.MinecraftServer server, long seed, boolean wardless) {
        var access = server.registryAccess();
        var source = net.minecraft.world.level.biome.MultiNoiseBiomeSource.createFromPreset(access
                .lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                .getOrThrow(net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists.OVERWORLD));
        var settings = access.lookupOrThrow(Registries.NOISE_SETTINGS)
                .getOrThrow(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.OVERWORLD);
        var gen = new net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator(source, settings);
        RandomState rs = RandomState.create(access.lookupOrThrow(Registries.NOISE), seed, settings.value());
        var state = ChunkGeneratorStructureState.createForNormal(rs, seed, ChunkPos.ZERO, source,
                access.lookupOrThrow(Registries.STRUCTURE_SET));
        return new RoadNetwork(new World(gen, rs, state, LevelHeightAccessor.create(-64, 384), access, server.getStructureTemplateManager(),
                Level.OVERWORLD), wardless);
    }

    // ---- ground ----

    /** The coarse height (about the top solid block) straight from the terrain's offset; under 62.5 is water, and so is
     *  a river of the region engine within 6 blocks (the grid is 8, a diagonal step 11), so no step hops a stream
     *  unbridged. */
    float coarse(int x, int z) {
        if (rivers.riverNear(x, z, 6)) return 0;
        float base = 128 + 128 * offset.sampleValue(SamplerContext.EMPTY_UNCACHED, x, 0, z);
        // the spikes of the high ridges come on top: counting about their middle keeps roads off them
        return base < 90 ? base : base + 40 * Math.max(0, jagged.sampleValue(SamplerContext.EMPTY_UNCACHED, x, 0, z));
    }

    private final RoadPlanner.Ground grid = (x, z) -> {
        float[] tile = tiles.computeIfAbsent(ChunkPos.pack(x >> 9, z >> 9), k -> {
            float[] t = new float[64 * 64];
            Arrays.fill(t, Float.NaN);
            return t;
        });
        int i = (x >> 3 & 63) + (z >> 3 & 63) * 64;
        float h = tile[i];
        if (Float.isNaN(h)) tile[i] = h = coarse(x, z); // a race only computes the same value twice
        return h;
    };

    // ---- places ----

    /** The places whose start lies in the box (blocks): towns, or every other connected structure (trails lead to those). */
    List<Place> places(int x0, int z0, int x1, int z1, boolean towns) {
        return found(x0, z0, x1, z1, towns).stream().map(Map.Entry::getValue).toList();
    }

    /** {@link #places}, each with the chunk its structure starts in (a town's name comes from it: signposts). */
    List<Map.Entry<ChunkPos, Place>> found(int x0, int z0, int x1, int z1, boolean towns) {
        List<Map.Entry<Integer, ChunkPos>> wanted = new ArrayList<>();
        for (int s = 0; s < spreads.size(); s++) {
            Spread sp = spreads.get(s);
            if (sp.towns != towns) continue;
            int spacing = sp.placement.spacing(), cx0 = x0 >> 4, cz0 = z0 >> 4, cx1 = x1 >> 4, cz1 = z1 >> 4;
            for (int gx = Math.floorDiv(cx0, spacing); gx <= Math.floorDiv(cx1, spacing); gx++)
                for (int gz = Math.floorDiv(cz0, spacing); gz <= Math.floorDiv(cz1, spacing); gz++) {
                    ChunkPos p = sp.placement.getPotentialStructureChunk(world.state.getLevelSeed(), gx * spacing, gz * spacing);
                    if (p.x() < cx0 || p.x() > cx1 || p.z() < cz0 || p.z() > cz1 || BareWorld.beyondRoads(p.getMiddleBlockX(), p.getMiddleBlockZ())) continue;
                    wanted.add(Map.entry(s, p));
                }
        }
        ahead(wanted.stream().filter(w -> !spreads.get(w.getKey()).found.containsKey(w.getValue().pack())).toList(),
                w -> place(w.getKey(), w.getValue()));
        List<Map.Entry<ChunkPos, Place>> out = new ArrayList<>(wanted.stream().flatMap(w -> place(w.getKey(), w.getValue()).map(p -> Map.entry(w.getValue(), p)).stream()).toList());
        int r = TownSites.REACH; // a town land is so wide that it counts as soon as any of it lies in the box
        if (towns) for (TownSites.Site s : rivers.towns().within(x0 - r, z0 - r, x1 + r, z1 + r))
            if (!BareWorld.beyondRoads(s.x(), s.z())) out.add(Map.entry(TownLands.start(s), land(s)));
        r = TownSites.VILLAGE_REACH; // the poor villages: a road from the nearest main road to each, never a hub of their own
        if (towns) for (TownSites.Site s : rivers.towns().villages(x0 - r, z0 - r, x1 + r, z1 + r))
            if (!BareWorld.beyondRoads(s.x(), s.z())) out.add(Map.entry(TownLands.start(s), land(s)));
        if (!towns) for (Source s : SOURCES)
            for (Place p : s.places(this, x0, z0, x1, z1))
                if (!BareWorld.beyondRoads(p.x, p.z)) out.add(Map.entry(new ChunkPos(p.x >> 4, p.z >> 4), p));
        return out;
    }

    private final Map<Long, FutureTask<Place>> lands = new ConcurrentHashMap<>();

    /** A walled town land: its own roads run out through its gates to {@link TownLand#gates}; trodden there, so it has no paving style. */
    private Place land(TownSites.Site s) {
        return once(lands, s.seed(), () -> {
            List<Port> ports = new ArrayList<>();
            for (int[] g : TownLands.plan(rivers, s).gates()) ports.add(new Port(g[0], g[1], g[2], g[3], g[4]));
            int r = s.reach() - BERTH - 8;
            return new Place(s.seed(), s.village() ? "poor_village" : "town_land", Kind.TOWN, s.x(), s.z(), ports, new int[] {s.x() - r, s.z() - r, s.x() + r, s.z() + r}, 0, null);
        });
    }

    private Optional<Place> place(int index, ChunkPos p) {
        Spread sp = spreads.get(index);
        return once(sp.found, p.pack(), () -> start(sp, index, p));
    }

    /** Runs the structure set's own selection and generation point check, as ChunkGenerator.createStructures does. */
    private Optional<Place> start(Spread sp, int index, ChunkPos p) {
        if (!sp.placement.isStructureChunk(world.state, p.x(), p.z())) return Optional.empty();
        long seed = world.state.getLevelSeed();
        List<StructureSet.StructureSelectionEntry> options = new ArrayList<>(sp.set.structures());
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
        random.setLargeFeatureSeed(seed, p.x(), p.z());
        int total = options.stream().mapToInt(StructureSet.StructureSelectionEntry::weight).sum();
        while (!options.isEmpty()) {
            int pick = 0;
            if (sp.set.structures().size() > 1) {
                int choice = random.nextInt(total);
                for (StructureSet.StructureSelectionEntry o : options) {
                    choice -= o.weight();
                    if (choice < 0) break;
                    pick++;
                }
            }
            StructureSet.StructureSelectionEntry sel = options.get(pick);
            StructureStart start = sel.structure().value().generate(sel.structure(), world.dimension, world.access, world.gen,
                    world.gen.getBiomeSource(), world.rs.createClimateSampler(SamplerContext.EMPTY_UNCACHED), world.rs, world.templates, seed, p, 0,
                    world.heights, sel.structure().value().biomes()::contains);
            // as StructureCapitalMixin does in the world, also for a network of another seed (the map tool)
            if (start.isValid() && clearOfCapital(capital(), start) && clearOfTowns(start)) {
                if (!sel.structure().is(CONNECTED)) return Optional.empty();
                long id = Trails.mix(p.pack() * 31 + index);
                var first = start.getPieces().getFirst();
                String name = sel.structure().unwrapKey().map(k -> k.identifier().getPath()).orElse("?");
                if (first instanceof MedievalTownStructure.Piece town) return Optional.of(town(id, town.townSeed(), town.size(), town.gate(), town.style()));
                if (first instanceof TribeVillageStructure.Piece village) { // a palisade: meet the village path at the gate
                    BlockPos gate = village.trailEnd(0), c = village.centre();
                    // at the village's floor: beard_box levels its ground (out past the gate), the land's own height lies under it or over it
                    return Optional.of(camp(id, name, c, gate, TribeVillageStructure.WALL_R, c.getY()));
                }
                if (first instanceof AncientOakStructure.Piece oak) { // round the trunk to the hollow's opening
                    BlockPos end = oak.trailEnd(0);
                    return Optional.of(camp(id, name, oak.foot(), end, AncientOakStructure.TRUNK_R, walk(end.getX(), end.getZ())));
                }
                return Optional.of(site(id, name, start));
            }
            options.remove(pick);
            total -= sel.weight();
        }
        return Optional.empty();
    }

    /** Whether a structure stands off every town land. */
    boolean clearOfTowns(StructureStart start) {
        var b = start.getBoundingBox();
        BlockPos mid = b.getCenter();
        return rivers.towns().near(mid.getX(), mid.getZ(), 16 + Math.hypot(b.getXSpan(), b.getZSpan()) / 2) == null;
    }

    static Place town(long id, long seed, int size, BlockPos gate, Medieval.Style style) {
        int[] d = MedievalTown.dims(seed, size);
        List<Port> ports = new ArrayList<>();
        for (int[] g : MedievalTown.gateWays(seed, size)) ports.add(new Port(gate.getX() + g[0], gate.getZ() + g[1], g[2], g[3], gate.getY()));
        int[] wall = {gate.getX() + d[0], gate.getZ(), gate.getX() + d[1], gate.getZ() + d[2]};
        return new Place(id, "medieval_town", Kind.TOWN, (wall[0] + wall[2]) / 2, (wall[1] + wall[3]) / 2, ports, wall, 0, style);
    }

    /** Any other structure: a way in just outside the middle of each side of its pieces' ground plan. */
    private Place site(long id, String name, StructureStart start) {
        int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (var piece : start.getPieces()) {
            BoundingBox p = piece.getBoundingBox();
            b = new int[] {Math.min(b[0], p.minX()), Math.min(b[1], p.minZ()), Math.max(b[2], p.maxX()), Math.max(b[3], p.maxZ())};
        }
        int cx = (b[0] + b[2]) / 2, cz = (b[1] + b[3]) / 2;
        // on in towards its first piece (a camp's middle, an outpost's tower) round the other pieces, as near as it gets (lanePath)
        BlockPos heart = start.getPieces().getFirst().getBoundingBox().getCenter();
        List<BoundingBox> keep = start.getPieces().stream().map(StructurePiece::getBoundingBox).toList();
        List<Port> ports = new ArrayList<>();
        for (int[] s : new int[][] {{cx, b[1] - 3, 0, -1}, {cx, b[3] + 3, 0, 1}, {b[0] - 3, cz, -1, 0}, {b[2] + 3, cz, 1, 0}})
            ports.add(new Port(s[0], s[1], s[2], s[3], Math.max(walk(s[0], s[1]), world.gen.getSeaLevel()), heart.getX(), heart.getZ(), keep));
        return new Place(id, name, Kind.SITE, cx, cz, ports, b, 0, null);
    }

    private Place camp(long id, String name, BlockPos centre, BlockPos gate, int radius, int y) {
        double dx = gate.getX() - centre.getX(), dz = gate.getZ() - centre.getZ(), l = Math.max(1, Math.hypot(dx, dz));
        // in to the camp's edge (a Tribe Village's gate, where its own path to the fire begins; the oak's trunk)
        Port port = new Port(gate.getX(), gate.getZ(), (int) Math.round(dx / l), (int) Math.round(dz / l), y,
                centre.getX() + (int) Math.round(dx / l * (radius + 1)), centre.getZ() + (int) Math.round(dz / l * (radius + 1)));
        return new Place(id, name, Kind.CAMP, centre.getX(), centre.getZ(), List.of(port), null, radius, null);
    }

    /** The walking height of the real terrain at x,z. */
    int walk(int x, int z) {
        return world.gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, world.heights, world.rs);
    }

    // ---- the Capital ----

    /** How far round its middle the Capital's walls (and their foot) reach at most. */
    static final int CAPITAL_REACH = (int) (com.mechanical.capital.CapitalRing.FULL_RADIUS * 1.2) + 30;
    private volatile Place capital;

    /** The Capital (docs/capital-plan.md): one a world, where the region engine puts it (on a river, dry, fairly level land 3 000–8 000 blocks from the spawn). */
    Place capital() {
        Place c = capital;
        if (c == null) synchronized (this) {
            if (capital == null) capital = findCapital();
            c = capital;
        }
        return c;
    }

    boolean nearCapital(int x, int z, int margin) {
        return inCapital(capital(), x, z, margin);
    }

    /** How far out from the Capital's outline (its towers' line) roads keep: past the wall's foot, short of its gate roads. */
    static final int CAPITAL_BERTH = 30;

    /** Whether x, z lies within the Capital c's outline grown by margin. */
    static boolean inCapital(Place c, int x, int z, int margin) {
        double dx = x - c.x, dz = z - c.z;
        return Math.hypot(dx, dz) < com.mechanical.capital.CapitalRing.FULL_RADIUS * com.mechanical.capital.CapitalRing.radiusAt(Math.atan2(dz, dx)) + margin;
    }

    /**
     * Whether x, z lies on a water gate's straight run in (CapitalPlan.waterGateLines), where the river widens to the
     * city's from where it comes round the walls (about 90 out): roads cross it out there, not over the wide water by the wall.
     */
    static boolean onWaterGateRun(Place c, int x, int z) {
        for (com.mechanical.capital.CapitalPlan.WaterGate g : com.mechanical.capital.CapitalPlan.PLAN.waterGateLines) {
            double rx = x - c.x - g.x(), rz = z - c.z - g.z(), out = rx * g.nx() + rz * g.nz(), side = Math.abs(rx * g.nz() - rz * g.nx());
            if (out > -10 && out < 110 && side < g.half() + 24) return true;
        }
        return false;
    }

    /** No town stands nearer the Capital's outline than this, nor anything else nearer than CAPITAL_CLEAR: none inside, none cut by the wall. */
    static final int TOWN_CLEAR = 500, CAPITAL_CLEAR = 64;

    static boolean clearOfCapital(Place c, StructureStart start) {
        BoundingBox b = start.getBoundingBox();
        // the box's point nearest the middle: the outline is near round, so about its point nearest the wall too
        return !inCapital(c, Math.clamp(c.x, b.minX(), b.maxX()), Math.clamp(c.z, b.minZ(), b.maxZ()),
                start.getStructure() instanceof MedievalTownStructure ? TOWN_CLEAR : CAPITAL_CLEAR);
    }

    private Place findCapital() {
        long seed = world.state.getLevelSeed();
        com.mechanical.worldgen.region.RegionEngine.Capital site = rivers.capital();
        int[] best = {site.x(), site.z()};
        List<Port> ports = new ArrayList<>();
        for (int[] g : com.mechanical.capital.CapitalRing.roadEnds(com.mechanical.capital.CapitalRing.FULL_RADIUS)) {
            int x = best[0] + g[0], z = best[1] + g[1];
            ports.add(new Port(x, z, g[2], g[3], BareWorld.ON ? world.gen.getSeaLevel() : Math.max(walk(x, z), world.gen.getSeaLevel())));
        }
        return new Place(Trails.mix(seed * 31 + 24), "capital", Kind.CAPITAL, best[0], best[1], List.copyOf(ports), null, CAPITAL_REACH, null);
    }

    // ---- hubs ----

    /** Square i,j's hub. */
    Optional<Place> hub(int i, int j) {
        if (BareWorld.beyondRoads(i * HUB + HUB / 2, j * HUB + HUB / 2)) return Optional.empty();
        return once(hubs, ChunkPos.pack(i, j), () -> findHub(i, j));
    }

    private Optional<Place> findHub(int i, int j) {
        Place cap = capital();
        if (Math.floorDiv(cap.x, HUB) == i && Math.floorDiv(cap.z, HUB) == j) return Optional.of(cap); // the Capital's roads end at its gates
        WardLine line = ward(); // inside The Old Ward the roads are fixed (planInner): no hub there
        for (TownSites.Site s : rivers.towns().within(i * HUB, j * HUB, (i + 1) * HUB - 1, (j + 1) * HUB - 1)) if (!walled(line, s.x(), s.z())) return Optional.of(land(s));
        int mx = i * HUB + HUB / 2, mz = j * HUB + HUB / 2;
        // the town nearest the middle: starts are tried in that order, so only a few are ever evaluated
        record Slot(int spread, ChunkPos chunk, double away) {}
        List<Slot> slots = new ArrayList<>();
        for (int s = 0; s < spreads.size(); s++) {
            Spread sp = spreads.get(s);
            if (!sp.towns) continue;
            int spacing = sp.placement.spacing();
            for (int gx = Math.floorDiv(i * HUB >> 4, spacing); gx <= Math.floorDiv(((i + 1) * HUB - 1) >> 4, spacing); gx++)
                for (int gz = Math.floorDiv(j * HUB >> 4, spacing); gz <= Math.floorDiv(((j + 1) * HUB - 1) >> 4, spacing); gz++) {
                    ChunkPos p = sp.placement.getPotentialStructureChunk(world.state.getLevelSeed(), gx * spacing, gz * spacing);
                    if (Math.floorDiv(p.getMiddleBlockX(), HUB) == i && Math.floorDiv(p.getMiddleBlockZ(), HUB) == j)
                        slots.add(new Slot(s, p, Math.hypot(p.getMiddleBlockX() - mx, p.getMiddleBlockZ() - mz)));
                }
        }
        slots.sort(Comparator.comparingDouble(Slot::away));
        for (Slot s : slots) {
            Optional<Place> p = place(s.spread, s.chunk);
            if (p.isPresent() && p.get().kind == Kind.TOWN && !walled(line, p.get().x, p.get().z)) return p;
        }
        // no town: a crossroads on dry, fairly level ground, as near a seeded spot in the square as can be (not its
        // middle: on open land the crossroads would stand in a lattice and the roads between them run as a grid)
        long jit = Trails.mix(ChunkPos.pack(i, j) * 31 + 1013);
        int cx = mx + (int) ((((jit >>> 8) & 1023) / 1023.0 - 0.5) * HUB * 0.6);
        int cz = mz + (int) ((((jit >>> 24) & 1023) / 1023.0 - 0.5) * HUB * 0.6);
        for (int r = 0; r <= 640; r += 128)
            for (int dx = -r; dx <= r; dx += 128)
                for (int dz = -r; dz <= r; dz += 128) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    int x = Math.floorDiv(cx + dx, 8) * 8, z = Math.floorDiv(cz + dz, 8) * 8;
                    if (x < i * HUB + 64 || x > (i + 1) * HUB - 64 || z < j * HUB + 64 || z > (j + 1) * HUB - 64) continue;
                    float h = coarse(x, z);
                    if (h < 64.5F || h > 105 || nearCapital(x, z, 200) || walled(line, x, z) || rivers.towns().near(x, z, 80) != null) continue;
                    boolean level = true;
                    for (int[] o : new int[][] {{24, 0}, {-24, 0}, {0, 24}, {0, -24}}) {
                        float n = coarse(x + o[0], z + o[1]);
                        level &= n >= RoadPlanner.WET && Math.abs(n - h) <= 4;
                    }
                    if (level) return Optional.of(new Place(Trails.mix(ChunkPos.pack(i, j) * 31 + 977), "crossroads", Kind.CROSSING, x, z,
                            List.of(new Port(x, z, 0, 0, walk(x, z))), null, 0, null));
                }
        return Optional.empty();
    }

    // ---- main roads ----

    /** The four ways a square's hub links on: east, south, south-east, south-west. */
    static final int[][] WAYS = {{1, 0}, {0, 1}, {1, 1}, {-1, 1}};

    /** The main road from square i,j's hub the given way (an index into {@link #WAYS}). */
    Link edge(int i, int j, int way) {
        return once(edges, ChunkPos.pack(i, j) * 4 + way, () -> planEdge(i, j, way));
    }

    private Link planEdge(int i, int j, int way) {
        int ni = i + WAYS[way][0], nj = j + WAYS[way][1];
        Optional<Place> a = hub(i, j), b = hub(ni, nj);
        if (a.isEmpty() || b.isEmpty()) return Link.NONE;
        // a diagonal only where neither square between has a hub to go round by
        if (way >= 2 && (hub(ni, j).isPresent() || hub(i, nj).isPresent())) return Link.NONE;
        List<Road> follow = new ArrayList<>();
        // a south road walks the east roads' way where it can: they never depend on it, so this ends
        if (way == 1) for (int[] e : new int[][] {{i, j}, {i - 1, j}, {i, j + 1}, {i - 1, j + 1}}) follow.addAll(edge(e[0], e[1], 0).roads);
        // a diagonal walks the east and south roads of its two hubs: they never depend on a diagonal
        if (way >= 2)
            for (int[] e : new int[][] {{i, j, 0}, {i - 1, j, 0}, {i, j, 1}, {i, j - 1, 1}, {ni, nj, 0}, {ni - 1, nj, 0}, {ni, nj, 1}, {ni, nj - 1, 1}})
                follow.addAll(edge(e[0], e[1], e[2]).roads);
        Place pa = a.get(), pb = b.get();
        // round The Old Ward, never through it: inside, the roads are fixed (planInner)
        return connect(pa, pa.portFor(pb.x, pb.z), pb, pb.portFor(pa.x, pa.z), follow, Trails.mix(ChunkPos.pack(i, j) * 4 + way), keepOut(ward(), CLEARING_BERTH), List.of());
    }

    private Set<Long> legsOf(List<Road> roads) {
        Set<Long> out = new HashSet<>();
        for (Road r : roads) out.addAll(r.legs);
        return out;
    }

    /** How wide a berth roads give a town's walls, and the tighter one a link takes that can't get through with that. */
    private static final int BERTH = 26, TIGHT_BERTH = 22, TIGHT_APPROACH = 30;

    private LongPredicate blockers(RoadPlanner.Area area, int berth, List<Place> extra) {
        List<Place> near = new ArrayList<>(places(area.minX() - 128, area.minZ() - 160, area.maxX() + 128, area.maxZ() + 128, true));
        near.addAll(extra);
        near.addAll(places(area.minX() - 64, area.minZ() - 64, area.maxX() + 64, area.maxZ() + 64, false));
        Set<Long> cells = new HashSet<>();
        Place cap = capital();
        if (cap.x + cap.radius + berth > area.minX() && cap.x - cap.radius - berth < area.maxX() && cap.z + cap.radius + berth > area.minZ()
                && cap.z - cap.radius - berth < area.maxZ())
            near.add(cap);
        for (Place p : near) {
            int[] b = p.wall != null ? p.wall : new int[] {p.x - p.radius, p.z - p.radius, p.x + p.radius, p.z + p.radius};
            for (int x = Math.floorDiv(b[0] - berth - 2, 8); x <= Math.floorDiv(b[2] + berth + 2, 8) + 1; x++)
                for (int z = Math.floorDiv(b[1] - berth - 2, 8); z <= Math.floorDiv(b[3] + berth + 2, 8) + 1; z++)
                    if (p.blocks(x * 8, z * 8, berth)) cells.add(RoadPlanner.key(x, z));
        }
        return cells::contains;
    }

    private static int[] out(Port p, int by) {
        return new int[] {p.x + p.dx * by, p.z + p.dz * by};
    }

    /** The area a main road between two hubs may use. */
    private static RoadPlanner.Area corridor(int ax, int az, int bx, int bz, int margin) {
        return new RoadPlanner.Area(Math.min(ax, bx) - margin, Math.min(az, bz) - margin, Math.max(ax, bx) + margin, Math.max(az, bz) + margin);
    }

    /** {@code wall}: cells kept out of on top of the places' (The Old Ward's inside or outside); {@code extra}: places beside the found ones. */
    private Link connect(Place a, Port pa, Place b, Port pb, List<Road> follow, long id, LongPredicate wall, List<Place> extra) {
        int[] s = out(pa, APPROACH), t = out(pb, APPROACH);
        RoadPlanner.Area area = corridor(s[0], s[1], t[0], t[1], EDGE_MARGIN);
        LongPredicate blocked = blockers(area, BERTH, extra).or(wall);
        Set<Long> reuse = legsOf(follow);
        RoadPlanner.Way way = RoadPlanner.search(grid, blocked, area, s[0], s[1], t[0], t[1], null, true, reuse);
        if (way != null && way.reached()) {
            LongPredicate roomy = blocked;
            Road road = refine(way, (ground, toll) -> RoadPlanner.search(ground, roomy, area, s[0], s[1], t[0], t[1], null, true, reuse, toll),
                    w -> road(id, true, w, a, pa, b, pb, null, follow, null));
            return new Link(List.of(road), true, pa, pb);
        }
        // a town squeezed in by water or rock: starting closer to its gate and brushing past its walls may get out
        int[] s2 = out(pa, TIGHT_APPROACH), t2 = out(pb, TIGHT_APPROACH);
        LongPredicate tight = blockers(area, TIGHT_BERTH, extra).or(wall);
        RoadPlanner.Way squeezed = RoadPlanner.search(grid, tight, area, s2[0], s2[1], t2[0], t2[1], null, true, reuse);
        if (squeezed != null && squeezed.reached()) {
            Road road = refine(squeezed, (ground, toll) -> RoadPlanner.search(ground, tight, area, s2[0], s2[1], t2[0], t2[1], null, true, reuse, toll),
                    w -> road(id, true, w, a, pa, b, pb, null, follow, null));
            return new Link(List.of(road), true, pa, pb);
        }
        if (way == null) return Link.NONE;
        // the sea (or something as final) is in the way: each side goes as far as it can and ends at a jetty on the coast
        List<Road> halves = new ArrayList<>();
        Road half = harbour(Trails.mix(id + 1), a, pa, way, follow);
        if (half != null) halves.add(half);
        Road other = null;
        RoadPlanner.Way back = RoadPlanner.search(grid, blocked, area, t[0], t[1], s[0], s[1], null, true, reuse);
        if (back != null && !back.reached()) {
            other = harbour(Trails.mix(id + 2), b, pb, back, follow);
            if (other != null) halves.add(other);
        }
        return new Link(List.copyOf(halves), false, half == null ? null : pa, other == null ? null : pb);
    }

    /** A road from a port to where {@code way} stopped, if that is on a coast with open water ahead. */
    private Road harbour(long id, Place from, Port port, RoadPlanner.Way way, List<Road> follow) {
        if (way.size() < 4) return null;
        int ex = way.x()[way.size() - 1], ez = way.z()[way.size() - 1];
        for (Direction d : Direction.Plane.HORIZONTAL) {
            // open water: wet from at most 3 steps out and still wet 4 steps further
            int shore = -1;
            for (int k = 1; k <= 3 && shore < 0; k++)
                if (grid.at(ex + d.getStepX() * k * 8, ez + d.getStepZ() * k * 8) < RoadPlanner.WET) shore = k;
            if (shore < 0) continue;
            boolean open = true;
            for (int k = shore + 1; k <= shore + 4; k++) open &= grid.at(ex + d.getStepX() * k * 8, ez + d.getStepZ() * k * 8) < RoadPlanner.WET;
            if (!open) continue;
            // the real shore: the first water column along d
            for (int k = 0; k <= (shore + 1) * 8; k++) {
                int x = ex + d.getStepX() * k, z = ez + d.getStepZ() * k;
                int sea = world.gen.getSeaLevel() - 1;
                if (walk(x, z) - 1 < sea) return road(id, true, way, from, port, null, null, new Jetty(x, z, d, sea), follow, null);
            }
        }
        return null;
    }

    // ---- spurs ----

    /** The road from a town or camp to the main roads of its square. */
    Link spur(Place p) {
        return once(spurs, p.id, () -> planSpur(p));
    }

    private Link planSpur(Place p) {
        int i = Math.floorDiv(p.x, HUB), j = Math.floorDiv(p.z, HUB);
        WardLine line = ward();
        // inside The Old Ward: a trail (or road) to the nearest of its fixed roads, never out through the wall
        boolean walled = line != null && line.inside(p.x, p.z);
        Optional<Place> hub = walled ? Optional.empty() : hub(i, j);
        if (hub.isPresent() && hub.get().id == p.id) return Link.NONE; // a hub has its own main roads
        List<Road> mains = new ArrayList<>();
        List<Place> sites = List.of();
        if (walled) {
            Inner in = inner().orElse(null);
            if (in == null) return Link.NONE;
            mains.addAll(in.roads);
            sites = in.sites;
        }
        boolean town = p.kind == Kind.TOWN || p.name.equals(SPAWN_NAME); // the spawn's way out is a road, as wide as a town's
        int reach = walled ? INNER_SPUR : town ? TOWN_SPUR : TRAIL_SPUR;
        if (!walled) {
            // whatever road it meets first, it joins: every main road in reach, the towns' own roads, and for a trail the
            // trails laid before it, so two places side by side share one way out instead of each treading its own beside
            // the other's. "Before": a town's road before any trail, and among towns or among trails the lower id, so no
            // two wait for each other
            mains.addAll(mainsIn(p.x - reach, p.z - reach, p.x + reach, p.z + reach).values());
            if (line != null && line.distance(p.x, p.z) < reach + GATE_OUT + 200) inner().ifPresent(in -> mains.addAll(in.roads));
            if (!p.name.equals(SPAWN_NAME)) {
                int r = reach / 2 + (town ? TOWN_SPUR : TRAIL_SPUR) / 2; // roads that come within half a reach
                for (boolean towns : town ? new boolean[] {true} : new boolean[] {true, false})
                    for (Place q : places(p.x - r, p.z - r, p.x + r, p.z + r, towns))
                        if (q.id != p.id && (towns && !town || q.id < p.id) && (line == null || !line.inside(q.x, q.z)))
                            mains.addAll(spur(q).roads);
            }
        }
        Set<Long> goals = new HashSet<>();
        for (Road r : mains) goalsOf(r, p, reach, goals, walled ? line : null);
        if (goals.isEmpty()) return Link.NONE;
        RoadPlanner.Area area = new RoadPlanner.Area(p.x - reach, p.z - reach, p.x + reach, p.z + reach);
        LongPredicate blocked = blockers(area, town ? BERTH : TIGHT_BERTH, sites).or(walled ? keepIn(line) : keepOut(line, CLEARING_BERTH));
        // out by the way in that lies nearest a road to join (not the one facing the hub: it may lead off along the road);
        // where no road can be laid from that one, by the next nearest
        List<Port> ways = new ArrayList<>(p.ports);
        Map<Port, Double> off = new HashMap<>();
        for (Port q : ways) {
            int[] o = out(q, APPROACH);
            off.put(q, goals.stream().mapToDouble(g -> Math.hypot((int) (g >> 32) * 8 - o[0], (int) (long) g * 8 - o[1])).min().orElse(0));
        }
        ways.sort(Comparator.comparingDouble(off::get));
        StringBuilder why = new StringBuilder();
        for (Port port : ways) {
            int[] s = out(port, APPROACH);
            boolean gentle = town; // how the way that was found searched
            RoadPlanner.Way way = RoadPlanner.search(grid, blocked, area, s[0], s[1], s[0], s[1], goals, town, Set.of());
            if (way == null && !walled && !town) { // a trail that finds no way within its grade: as a road would climb
                way = RoadPlanner.search(grid, blocked, area, s[0], s[1], s[0], s[1], goals, true, Set.of());
                gentle = true;
            }
            if (way == null || way.size() < 2) {
                why.append(String.format(" no way from %d %d (ground %.1f%s);", s[0], s[1], coarse(s[0], s[1]), blocked.test(RoadPlanner.cell(s[0], s[1])) ? ", kept off" : ""));
                continue;
            }
            if (!town) { // a trail is not worth a long way round
                int ex = way.x()[way.size() - 1], ez = way.z()[way.size() - 1];
                if (way.length() > TRAIL_DETOUR * Math.max(64, Math.min(off.get(port), Math.hypot(ex - s[0], ez - s[1])))) {
                    why.append(String.format(" a way round of %.0f for %.0f;", way.length(), Math.min(off.get(port), Math.hypot(ex - s[0], ez - s[1]))));
                    continue;
                }
            }
            boolean rules = gentle;
            Road road = refine(way, (ground, toll) -> RoadPlanner.search(ground, blocked, area, s[0], s[1], s[0], s[1], goals, rules, Set.of(), toll),
                    w -> road(Trails.mix(p.id + 5), town, w, p, port, null, null, null, mains, mains));
            if (!town && worst(road) > TRAIL_WORKS) {
                why.append(String.format(" a cut or fill of %.0f;", worst(road)));
                continue;
            }
            return new Link(List.of(road), true, port, null);
        }
        UNJOINED.put(p.id, why.toString());
        return Link.NONE;
    }

    /** Why a place in reach of a road got none, a reason per way out of it (for RoadMap's report). */
    static final Map<Long, String> UNJOINED = new java.util.concurrent.ConcurrentHashMap<>();

    /** The cells of a main road a side road from p may join it in; with {@code line}, only well inside the wall. */
    private static void goalsOf(Road r, Place p, int reach, Set<Long> goals, WardLine line) {
        for (int k = 0; k < r.size(); k += 3) {
            int x = (int) Math.floor(r.x[k]), z = (int) Math.floor(r.z[k]);
            if (!r.onBridge[k] && Math.abs(x - p.x) < reach && Math.abs(z - p.z) < reach && (line == null || line.distance(x, z) < -WALL_BERTH))
                goals.add(RoadPlanner.cell(x, z));
        }
    }

    // ---- the fixed roads inside The Old Ward (docs/warded-wood-ruins-plan.md §2) ----

    /** How far off the wall's line roads keep (but at their gate), and how far from it no hub stands. */
    static final int WALL_BERTH = 16, HUB_BERTH = 160;
    /** How far a trail inside the wall reaches for a fixed road. */
    static final int INNER_SPUR = 1200;
    /** A fixed road goes out through its gate to a point this far outside the wall, then on to the nearest main road outside. */
    static final int GATE_OUT = 48;
    /** The spawn's way in is Highwatch's arch, its road starting this far from the middle; roads keep out of the square this far round it. */
    static final int SPAWN_PORT = 14, SPAWN_BOX = 12;
    /** How far from Lindholt's fire its roads' lanes end: the fire place's edge (Lindholt.centrePlace), where the door paths meet. */
    static final int LINDHOLT_HEART = 7;

    /**
     * The anchors, the places they make for the roads (the spawn's among them), the fixed roads, and Highwatch as they
     * were planned round it: the way its arch faces and its layout (Highwatch.layout: tongue yaw, breach yaw, tongue length).
     */
    /** {@code lanes}: the ways in to Lindholt its roads use; its build lays their lanes on the built ground (Trails.lanes). */
    record Inner(WardAnchors.Anchors anchors, List<Place> sites, List<Road> roads, Direction entrance, double[] tower, List<Port> lanes) {}

    /** The Old Ward's line of this world (waits for it the first time), or null where there is no wall. */
    WardLine ward() {
        return wardless ? null : WardLine.of(this);
    }

    /** Whether x,z lies inside the wall or within HUB_BERTH outside it. */
    private static boolean walled(WardLine line, int x, int z) {
        return line != null && line.distance(x, z) < HUB_BERTH;
    }

    /** Roads outside keep off The Wardens' Clearing round the wall too (its barrow and posts need it free): but a gate's road out. */
    static final int CLEARING_BERTH = WardensClearing.WIDEST + 16;

    /** Grid cells inside the wall or within {@code margin} outside it, for roads that stay outside. */
    private static LongPredicate keepOut(WardLine line, int margin) {
        return line == null ? k -> false : k -> line.distance((int) (k >> 32) * RoadPlanner.STEP, (int) k * RoadPlanner.STEP) < margin;
    }

    /** Grid cells outside the wall (or on it), for roads that stay inside. */
    private static LongPredicate keepIn(WardLine line) {
        return k -> line.distance((int) (k >> 32) * RoadPlanner.STEP, (int) k * RoadPlanner.STEP) > -WALL_BERTH;
    }

    /** The World Spawn, Eldrin's house, Lindholt and Ashford of a new world, from the seed (WardAnchors); empty without a wall. */
    Optional<WardAnchors.Anchors> anchors() {
        return once(anchors, 0L, () -> Optional.ofNullable(WardAnchors.compute(this)));
    }

    Optional<Inner> inner() {
        return once(inner, 0L, this::planInner);
    }

    // ---- the World Spawn in a world without The Old Ward (classic.mainquest=false) ----

    static final String SPAWN_NAME = "world_spawn";
    /** How far off a main road the monument's middle keeps, so no road runs through its platform. */
    static final int SPAWN_ROAD_BERTH = 32;

    /** The monument's column, the way its arch faces, Highwatch's layout, and the road from its arch to the nearest main road. */
    record Spawn(BlockPos at, Direction entrance, double[] tower, Link road) {}

    private final Map<Long, FutureTask<Optional<Spawn>>> spawns = new ConcurrentHashMap<>();

    /** Without The Old Ward: where the World Spawn stands, from the seed (as WardAnchors puts it with the wall), and its road. */
    Optional<Spawn> spawn() {
        return once(spawns, 0L, this::planSpawn);
    }

    /** Starts {@link #spawn} on the planning pool (at level load, RoadPrewarm): the first chunks wait for it, so it runs beside the Capital's layout. */
    void startSpawn() {
        POOL.execute(() -> {
            try {
                spawn();
            } catch (RuntimeException e) { // whoever asks for it gets the error
                Mechanical.LOGGER.debug("world spawn planning failed", e);
            }
        });
    }

    /** Depends on edges, hubs, places only (never on near), like the spurs. */
    private Optional<Spawn> planSpawn() {
        if (BareWorld.ON || ward() != null) return Optional.empty(); // a bare world builds no monument
        long started = System.currentTimeMillis();
        int b = SPAWN_ROAD_BERTH;
        BlockPos at = WardAnchors.spawn(this, p -> mainsIn(p.getX() - b, p.getZ() - b, p.getX() + b, p.getZ() + b).values().stream()
                .allMatch(r -> nearest(r, p.getX(), p.getZ()) >= b));
        int sx = at.getX(), sz = at.getZ();
        // the arch faces the nearest main road the spur looks for first (planSpur: its own square's), else any round it
        int i = Math.floorDiv(sx, HUB), j = Math.floorDiv(sz, HUB);
        List<Road> own = new ArrayList<>();
        for (int[] e : new int[][] {{i, j, 0}, {i - 1, j, 0}, {i, j, 1}, {i, j - 1, 1}}) own.addAll(edge(e[0], e[1], e[2]).roads);
        double[] t = closest(own, sx, sz);
        if (t == null) t = closest(List.copyOf(mainsIn(sx - TOWN_SPUR, sz - TOWN_SPUR, sx + TOWN_SPUR, sz + TOWN_SPUR).values()), sx, sz);
        if (t == null) t = new double[] {sx, sz + 1};
        int tx = (int) t[0], tz = (int) t[1];
        Direction d = Highwatch.nearest(tx - sx, tz - sz);
        double[] tower = Highwatch.layout(sx, sz, d, new double[] {Highwatch.yawOf(tx - sx, tz - sz)}, Double.NaN);
        Place spawn = new Place(Trails.mix(world.state.getLevelSeed() * 31 + 301), SPAWN_NAME, Kind.SITE, sx, sz,
                List.of(port(sx + d.getStepX() * SPAWN_PORT, sz + d.getStepZ() * SPAWN_PORT, d.getStepX(), d.getStepZ())),
                new int[] {sx - SPAWN_BOX, sz - SPAWN_BOX, sx + SPAWN_BOX, sz + SPAWN_BOX}, 0, null);
        Link road = spur(spawn);
        Mechanical.LOGGER.info("World spawn planned at {} {}, its road {} blocks, {} ms", sx, sz, road.roads.isEmpty() ? 0 : road.roads.getFirst().size(), System.currentTimeMillis() - started);
        return Optional.of(new Spawn(at, d, tower, road));
    }

    /** The nearest sample off a bridge, within a spur's reach of x,z (as goalsOf), or null. */
    private static double[] closest(List<Road> roads, int x, int z) {
        double[] out = null;
        double best = Double.MAX_VALUE;
        for (Road r : roads)
            for (int k = 0; k < r.size(); k++) {
                double d = Math.hypot(r.x[k] - x, r.z[k] - z);
                if (d < best && !r.onBridge[k] && Math.abs(r.x[k] - x) < TOWN_SPUR && Math.abs(r.z[k] - z) < TOWN_SPUR) {
                    best = d;
                    out = new double[] {r.x[k], r.z[k]};
                }
            }
        return out;
    }

    /** The distance from x,z to the nearest sample of r. */
    private static double nearest(Road r, int x, int z) {
        double best = Double.MAX_VALUE;
        for (int k = 0; k < r.size(); k++) best = Math.min(best, Math.hypot(r.x[k] - x, r.z[k] - z));
        return best;
    }

    private Port port(int x, int z, int dx, int dz) {
        return port(x, z, dx, dz, x, z);
    }

    private Port port(int x, int z, int dx, int dz, int ix, int iz) {
        return new Port(x, z, dx, dz, Math.max(walk(x, z), world.gen.getSeaLevel()), ix, iz);
    }

    /**
     * Road 1 spawn - Eldrin's house - a gate, road 2 spawn - Lindholt - a gate, road 3 spawn - Ashford - a gate: all three
     * leave Highwatch by its one arch (it faces the first, Eldrin's) and fan out round the tower, off its rubble; each reaches its anchor at its door side, goes out through a gate of its own (towards where the
     * anchor lies from the wall's middle) and on outside to the nearest main road. Depends on anchors, edges, places only.
     */
    private Optional<Inner> planInner() {
        WardLine line = ward();
        WardAnchors.Anchors an = line == null ? null : anchors().orElse(null);
        if (an == null) return Optional.empty();
        long seed = world.state.getLevelSeed();
        int sx = an.spawn().getX(), sz = an.spawn().getZ();
        List<Place> targets = new ArrayList<>();
        if (an.eldrin() != null) { // the garden gate looks south
            int x = an.eldrin().getX(), z = an.eldrin().getZ();
            targets.add(new Place(Trails.mix(seed * 31 + 302), "eldrin", Kind.SITE, x, z, List.of(port(x, z + 13, 0, 1)),
                    new int[] {x - 11, z - 9, x + 12, z + 11}, 0, null));
        }
        if (an.lindholt() != null) { // in the gaps between the houses, not from the water side (the drawing's south)
            int x = an.lindholt().getX(), z = an.lindholt().getZ();
            var turn = Lindholt.rotation(an.lindholtTurn());
            List<Port> ports = new ArrayList<>();
            for (int deg : new int[] {18, 172, 237, 308}) {
                double a = Math.toRadians(deg);
                BlockPos at = new BlockPos((int) Math.round(Math.cos(a) * 34), 0, (int) Math.round(Math.sin(a) * 34)).rotate(turn);
                BlockPos d = new BlockPos((int) Math.round(Math.cos(a)), 0, (int) Math.round(Math.sin(a))).rotate(turn);
                // on in between the houses to the fire place's edge, where the paths from the doors meet
                BlockPos in = new BlockPos((int) Math.round(Math.cos(a) * LINDHOLT_HEART), 0, (int) Math.round(Math.sin(a) * LINDHOLT_HEART)).rotate(turn);
                ports.add(port(x + at.getX(), z + at.getZ(), d.getX(), d.getZ(), x + in.getX(), z + in.getZ()));
            }
            targets.add(new Place(Trails.mix(seed * 31 + 303), "lindholt", Kind.CAMP, x, z, List.copyOf(ports), null, 28, null));
        }
        if (an.ashford() != null) { // to the gaps in its old town wall: its own streets go on from there (AshfordTown)
            int x = an.ashford().getX(), z = an.ashford().getZ();
            List<Port> ports = new ArrayList<>();
            for (int[] p : AshfordTown.ports(seed, x, z)) ports.add(port(p[0], p[1], p[2], p[3]));
            targets.add(new Place(Trails.mix(seed * 31 + 304), "ashford", Kind.CAMP, x, z, List.copyOf(ports), null, AshfordTown.CAMP_R, null));
        }
        Place spawn = new Place(Trails.mix(seed * 31 + 301), "world_spawn", Kind.SITE, sx, sz, List.of(),
                new int[] {sx - SPAWN_BOX, sz - SPAWN_BOX, sx + SPAWN_BOX, sz + SPAWN_BOX}, 0, null);
        List<Place> sites = new ArrayList<>(targets);
        sites.add(spawn);
        List<Road> roads = new ArrayList<>(), fromTower = new ArrayList<>();
        List<Port> lanes = new ArrayList<>();
        // the arch faces the first road's way; the tower toppled away from the arch and the ways to all three
        Direction d = targets.isEmpty() ? Direction.SOUTH : Highwatch.nearest(targets.getFirst().x - sx, targets.getFirst().z - sz);
        double[] ways = targets.stream().mapToDouble(t -> Highwatch.yawOf(t.x - sx, t.z - sz)).toArray();
        double[] tower = Highwatch.layout(sx, sz, d, ways, Double.NaN);
        LongPredicate rubble = c -> Highwatch.onRubble(tower[0], (int) tower[2], (int) (c >> 32) * RoadPlanner.STEP - sx, (int) c * RoadPlanner.STEP - sz);
        int ax = sx + d.getStepX() * SPAWN_PORT, az = sz + d.getStepZ() * SPAWN_PORT;
        List<double[]> gates = new ArrayList<>();
        for (int k = 0; k < targets.size(); k++) {
            Place t = targets.get(k);
            long id = Trails.mix(seed * 31 + 310 + k * 4L);
            // out of the arch and off the way it must go: of the eight ways not back into the tower, the nearest its target's
            // that does not set it on the rubble (a road for the far side bends round the tower, not back on itself)
            double ta = Math.atan2(t.z - sz, t.x - sx);
            int[] best = {d.getStepX(), d.getStepZ()};
            double bestApart = Double.MAX_VALUE;
            for (int ox = -1; ox <= 1; ox++)
                for (int oz = -1; oz <= 1; oz++) {
                    if (ox == 0 && oz == 0 || ox * d.getStepX() + oz * d.getStepZ() < 0) continue;
                    double len = Math.hypot(ox, oz);
                    boolean onRubble = false;
                    for (int by = 4; by <= APPROACH && !onRubble; by += 4)
                        onRubble = Highwatch.onRubble(tower[0], (int) tower[2], ax - sx + ox * by / len, az - sz + oz * by / len);
                    double apart = WardAnchors.apart(ta, Math.atan2(oz, ox));
                    if (!onRubble && apart < bestApart) {
                        bestApart = apart;
                        best = new int[] {ox, oz};
                    }
                }
            Port from = port(ax, az, best[0], best[1]);
            // the later roads take the first ones' line out of the arch where it suits them
            Link in = connect(spawn, from, t, t.portFor(sx, sz), List.copyOf(fromTower), id, keepIn(line).or(rubble), sites);
            roads.addAll(in.roads);
            fromTower.addAll(in.roads);
            if (in.to != null && in.to.lane()) lanes.add(in.to);
            int[] g = gate(line, t, gates);
            if (g == null) continue;
            Place gp = new Place(Trails.mix(id + 1), "ward_gate", Kind.CROSSING, g[0], g[1], List.of(port(g[0], g[1], 0, 0)), null, 0, null);
            // inside, but where it goes out through its gate
            LongPredicate wall = c -> {
                int x = (int) (c >> 32) * RoadPlanner.STEP, z = (int) c * RoadPlanner.STEP;
                return line.distance(x, z) > -WALL_BERTH && Math.hypot(x - g[0], z - g[1]) > GATE_OUT * 3;
            };
            // the way in that suits the gate best, else the next: a town land beside the anchor can box in its nearest way out
            Link out = Link.NONE;
            for (Port p : t.ports.stream().sorted(Comparator.comparingDouble(q -> Math.hypot(q.x + q.dx * 60.0 - g[0], q.z + q.dz * 60.0 - g[1]))).toList()) {
                out = connect(t, p, gp, gp.ports.getFirst(), in.roads, Trails.mix(id + 2), wall, sites);
                if (!out.roads.isEmpty()) break;
            }
            roads.addAll(out.roads);
            if (out.from != null && out.from.lane() && !lanes.contains(out.from)) lanes.add(out.from);
            Road beyond = beyond(gp, line, Trails.mix(id + 3));
            if (beyond != null) roads.add(beyond);
        }
        return Optional.of(new Inner(an, List.copyOf(sites), List.copyOf(roads), d, tower, List.copyOf(lanes)));
    }

    /**
     * A point {@link #GATE_OUT} outside the wall for t's road to go out to: on the ray from 0,0 through t or as near it as
     * dry ground on both sides of the wall allows, 400 from the other gates and clear of structures.
     */
    private int[] gate(WardLine line, Place t, List<double[]> taken) {
        double base = Math.atan2(t.z, t.x);
        for (int step = 0; step <= 40; step++) {
            double a = base + (step % 2 == 0 ? 1 : -1) * ((step + 1) / 2) * Math.toRadians(1.5);
            double c = Math.cos(a), sn = Math.sin(a), r = line.radiusAt(c, sn);
            int x = (int) Math.round((r + GATE_OUT) * c), z = (int) Math.round((r + GATE_OUT) * sn);
            boolean dry = true;
            for (int o = -64; o <= GATE_OUT + 32 && dry; o += 16) dry = coarse((int) ((r + o) * c), (int) ((r + o) * sn)) >= RoadPlanner.WET + 1;
            if (!dry || taken.stream().anyMatch(g -> Math.hypot(g[0] - x, g[1] - z) < 400) || !WardAnchors.clear(this, x, z, 40)) continue;
            taken.add(new double[] {x, z});
            return new int[] {x, z};
        }
        return null;
    }

    /** From a gate's outside point on to the nearest main road outside the wall within {@link #TOWN_SPUR}, if any. */
    private Road beyond(Place g, WardLine line, long id) {
        int i = Math.floorDiv(g.x, HUB), j = Math.floorDiv(g.z, HUB);
        List<int[]> links = new ArrayList<>();
        for (int di = -1; di <= 1; di++) for (int dj = -1; dj <= 1; dj++) for (int w = 0; w < WAYS.length; w++) links.add(new int[] {i + di, j + dj, w});
        ahead(links.stream().filter(e -> !edges.containsKey(ChunkPos.pack(e[0], e[1]) * 4 + e[2])).toList(), e -> edge(e[0], e[1], e[2]));
        List<Road> mains = new ArrayList<>();
        for (int[] e : links) mains.addAll(edge(e[0], e[1], e[2]).roads);
        Set<Long> goals = new HashSet<>();
        for (Road r : mains) goalsOf(r, g, TOWN_SPUR, goals, null);
        if (goals.isEmpty()) return null;
        Port port = g.ports.getFirst();
        RoadPlanner.Area area = new RoadPlanner.Area(g.x - TOWN_SPUR, g.z - TOWN_SPUR, g.x + TOWN_SPUR, g.z + TOWN_SPUR);
        LongPredicate blocked = blockers(area, BERTH, List.of()).or(keepOut(line, WALL_BERTH));
        RoadPlanner.Way way = RoadPlanner.search(grid, blocked, area, g.x, g.z, g.x, g.z, goals, true, Set.of());
        if (way == null || way.size() < 2) return null;
        return refine(way, (ground, toll) -> RoadPlanner.search(ground, blocked, area, g.x, g.z, g.x, g.z, goals, true, Set.of(), toll),
                w -> road(id, true, w, g, port, null, null, null, mains, mains));
    }

    // ---- from a way to a road ----

    /**
     * Lays a road along a way: from port pa, straight out of it, round the corners of the way (bridge legs stay
     * straight), to port pb, to a jetty, or (with {@code junction}) onto the nearest sample of the roads it joins. Then
     * measures the real ground, plans the bridges and the height profile.
     */
    private Road road(long id, boolean main, RoadPlanner.Way way, Place a, Port pa, Place b, Port pb, Jetty jetty, List<Road> follow,
            List<Road> junction) {
        // ---- the line ----
        List<double[]> v = new ArrayList<>(); // {x, z, pinned, the leg from here is a bridge}
        int[] lead = wayOut(v, a, pa);
        // the way's own first points, and its last ones, give way to the straight lead out of a gate and the sweep after it
        int first = way.size() > 2 && !way.bridge()[0] ? 1 : 0;
        while (lead != null && first < way.size() - 3 && !way.bridge()[first]
                && Math.hypot(way.x()[first] - lead[0], way.z()[first] - lead[1]) < SWEEP)
            first++;
        List<double[]> tail = new ArrayList<>();
        int[] arrive = pb == null ? null : wayOut(tail, b, pb);
        int last = pb != null && way.size() > 2 && !way.bridge()[way.size() - 2] ? way.size() - 2 : way.size() - 1;
        while (arrive != null && last > first + 1 && !way.bridge()[last - 1]
                && Math.hypot(way.x()[last] - arrive[0], way.z()[last] - arrive[1]) < SWEEP)
            last--;
        for (int k = first; k <= last; k++) {
            boolean bridge = k < last && way.bridge()[k];
            v.add(new double[] {way.x()[k], way.z()[k], bridge || k > 0 && way.bridge()[k - 1] ? 1 : 0, bridge ? 1 : 0});
        }
        if (pb != null) {
            Collections.reverse(tail);
            v.addAll(tail);
        } else if (jetty != null) {
            v.add(new double[] {jetty.x, jetty.z, 1, 0});
        }
        int junctionPin = Integer.MIN_VALUE;
        if (junction != null) {
            double[] end = v.getLast();
            double near = 1e9;
            double[] onto = null;
            for (Road r : junction)
                for (int k = 0; k < r.size(); k++) {
                    double d = Math.hypot(r.x[k] - 0.5 - end[0], r.z[k] - 0.5 - end[1]);
                    if (d < near && !r.onBridge[k]) {
                        near = d;
                        onto = new double[] {r.x[k] - 0.5, r.z[k] - 0.5, 1, 0};
                        junctionPin = r.h[k];
                    }
                }
            if (onto != null) v.add(onto);
        }
        for (int pass = 0; pass < 3; pass++) v = round(v);
        List<double[]> line = new ArrayList<>();
        List<int[]> legs = new ArrayList<>(); // bridge legs as sample index ranges
        for (int k = 0; k + 1 < v.size(); k++) {
            double[] p = v.get(k), q = v.get(k + 1);
            double len = Math.hypot(q[0] - p[0], q[1] - p[1]);
            if (len < 1e-6) continue;
            int n = (int) Math.ceil(len - 1e-6), from = line.size();
            for (int s = 0; s < n; s++) line.add(new double[] {p[0] + (q[0] - p[0]) * s / n + 0.5, p[1] + (q[1] - p[1]) * s / n + 0.5});
            if (p[3] == 1) legs.add(new int[] {from, from + n});
        }
        line.add(new double[] {v.getLast()[0] + 0.5, v.getLast()[1] + 0.5});
        int n = line.size();
        double[] x = new double[n], z = new double[n];
        for (int k = 0; k < n; k++) {
            x[k] = line.get(k)[0];
            z[k] = line.get(k)[1];
        }
        wander(x, z, legs, main);

        // ---- the real ground under it, every other sample ----
        int[] floor = new int[n], water = new int[n];
        boolean[] measured = new boolean[n];
        // a noise column costs about 0.3 ms: every 4th sample, and every one where water may be
        for (int k = 0; k < n; k += 4) measure(x, z, k, floor, water, measured);
        measure(x, z, n - 1, floor, water, measured);
        for (int k = 0; k + 1 < n; k += 4) {
            int next = Math.min(n - 1, k + 4);
            if (Math.min(floor[k], floor[next]) <= world.gen.getSeaLevel() + 1)
                for (int m = k + 1; m < next; m++) measure(x, z, m, floor, water, measured);
        }
        for (int[] leg : legs) for (int k = leg[0]; k <= Math.min(n - 1, leg[1]); k++) measure(x, z, k, floor, water, measured);
        int[] w = new int[2];
        for (int k = 1, from = 0; k < n; k++) {
            if (!measured[k]) continue;
            for (int m = from + 1; m < k; m++) {
                floor[m] = Math.round(floor[from] + (floor[k] - floor[from]) * (float) (m - from) / (k - from));
                // asking the engine is cheap: a river between two measured samples must not read as dry ground at its bed
                water[m] = rivers.water((int) Math.floor(x[m]), (int) Math.floor(z[m]), w) ? w[0] : StoneBridge.DRY;
            }
            from = k;
        }
        float[] target = new float[n];
        for (int k = 0; k < n; k++) {
            float g = water[k] != StoneBridge.DRY ? water[k] + 2 : floor[k] + 1;
            if (a != null && a.kind == Kind.TOWN) g = townGround(a, pa, x[k], z[k], g);
            if (b != null && b.kind == Kind.TOWN) g = townGround(b, pb, x[k], z[k], g);
            target[k] = g;
        }
        // small bumps are not worth following
        float[] smooth = new float[n];
        for (int k = 0; k < n; k++) {
            float sum = 0;
            int c = 0;
            for (int m = Math.max(0, k - 4); m <= Math.min(n - 1, k + 4); m++, c++) sum += target[m];
            smooth[k] = sum / c;
        }

        // where it runs close beside a road it follows (a block or two away, bridges included) it lies at that road's height,
        // sample for sample: two roads in one lane must not carry two levels
        Map<Long, Integer> shared = new HashMap<>();
        for (Road r : follow)
            for (int k = 0; k < r.size(); k++) shared.putIfAbsent(BlockPos.asLong((int) Math.floor(r.x[k]), 0, (int) Math.floor(r.z[k])), r.h[k]);
        // ---- bridges ----
        List<StoneBridge.Plan> bridges = new ArrayList<>();
        List<int[]> spans = new ArrayList<>(); // {from sample, to sample, bridge index, reversed}
        List<float[]> pins = new ArrayList<>();
        for (int[] leg : legs) {
            // a leg another road already runs along keeps that road's levels (its bridge, or its ground): no second bridge beside it
            int along = 0;
            for (int k = leg[0]; k <= Math.min(n - 1, leg[1]); k++) {
                int cx = (int) Math.floor(x[k]), cz = (int) Math.floor(z[k]);
                boolean near = false;
                for (int dx = -2; dx <= 2 && !near; dx++) for (int dz = -2; dz <= 2 && !near; dz++) near = shared.containsKey(BlockPos.asLong(cx + dx, 0, cz + dz));
                if (near) along++;
            }
            // a harbour road ends at its jetty on the coast: a bridge out over the sea would end in nothing
            if (jetty != null && leg[1] >= n - 4) continue;
            if (along * 2 < leg[1] - leg[0]) bridge(id, main, x, z, floor, water, leg[0], Math.min(n - 1, leg[1]), bridges, spans);
        }
        for (int[] s : spans) {
            StoneBridge.Plan plan = bridges.get(s[2]);
            int m = plan.length();
            pins.add(new float[] {s[0], plan.h()[s[3] == 1 ? m - 1 : 0] / 2F});
            pins.add(new float[] {s[1], plan.h()[s[3] == 1 ? 0 : m - 1] / 2F});
        }
        pins.add(new float[] {0, pa.y});
        // roads that meet in one point lie in each other's beds there: level over the bed's width, so none steps up into another
        if (a == null || a.kind != Kind.TOWN) for (int k = 1; k < Math.min(END_LEVEL, n - 1); k++) pins.add(new float[] {k, pa.y});
        // the straight way out of a town gate lies at the gate's own levels, so every road leaving by it shares one surface
        if (a != null && a.kind == Kind.TOWN) {
            int[] out = gateProfile(a, pa);
            for (int k = 1; k <= Math.min(GATE_STRAIGHT, n - 1); k++) pins.add(new float[] {k, out[k] / 2F});
        }
        if (b != null && b.kind == Kind.TOWN) {
            int[] in = gateProfile(b, pb);
            for (int k = 1; k <= Math.min(GATE_STRAIGHT, n - 1); k++) pins.add(new float[] {n - 1 - k, in[k] / 2F});
        }
        if (pb != null) pins.add(new float[] {n - 1, pb.y});
        if (pb != null && (b == null || b.kind != Kind.TOWN)) for (int k = 1; k < Math.min(END_LEVEL, n - 1); k++) pins.add(new float[] {n - 1 - k, pb.y});
        // the last blocks too: they lie on the jetty's planks or in the joined road's bed, which keep their own height
        for (int k = n - 1; k >= Math.max(1, n - END_LEVEL); k--) {
            if (jetty != null) pins.add(new float[] {k, jetty.water + 2});
            if (junctionPin != Integer.MIN_VALUE) pins.add(new float[] {k, junctionPin / 2F});
        }
        boolean[] lane = new boolean[n];
        if (!shared.isEmpty())
            for (int k = 2; k < n - 2; k++) {
                int cx = (int) Math.floor(x[k]), cz = (int) Math.floor(z[k]);
                double best = 3;
                Integer h = null;
                for (int dx = -2; dx <= 2; dx++)
                    for (int dz = -2; dz <= 2; dz++) {
                        Integer there = shared.get(BlockPos.asLong(cx + dx, 0, cz + dz));
                        double d = Math.hypot(dx, dz);
                        if (there != null && d < best) {
                            best = d;
                            h = there;
                        }
                    }
                if (h != null) pins.add(new float[] {k, h / 2F});
                lane[k] = h != null;
            }
        int[] at = new int[pins.size()];
        float[] y = new float[pins.size()];
        for (int k = 0; k < at.length; k++) {
            at[k] = (int) pins.get(k)[0];
            y[k] = pins.get(k)[1];
        }
        // it climbs by columns, not samples: on a line that is not along x or z two samples in a row can lie in one column,
        // which holds one height, and the half block the other was to climb became a whole block's step further on
        int[] col = new int[n];
        for (int k = 1; k < n; k++)
            col[k] = col[k - 1] + (Math.floor(x[k]) != Math.floor(x[k - 1]) || Math.floor(z[k]) != Math.floor(z[k - 1]) ? 1 : 0);
        float[] perColumn = new float[col[n - 1] + 1];
        for (int k = n - 1; k >= 0; k--) perColumn[col[k]] = smooth[k];
        int[] colAt = new int[at.length];
        for (int k = 0; k < at.length; k++) colAt[k] = col[Math.clamp(at[k], 0, n - 1)];
        int[] byColumn = RoadPlanner.profile(perColumn, colAt, y);
        boolean[] onBridge = new boolean[n], bridged = new boolean[byColumn.length];
        for (int[] s : spans)
            for (int k = s[0]; k <= s[1]; k++) onBridge[k] = bridged[col[k]] = true;
        singleSlabs(byColumn, bridged, colAt);
        int[] h = new int[n];
        for (int k = 0; k < n; k++) h[k] = byColumn[col[k]];
        for (int[] s : spans) {
            StoneBridge.Plan plan = bridges.get(s[2]);
            for (int k = s[0]; k <= s[1]; k++) h[k] = plan.h()[s[3] == 1 ? s[1] - k : k - s[0]];
        }
        boolean[] wet = new boolean[n];
        for (int k = 0; k < n; k++) wet[k] = !onBridge[k] && water[k] != StoneBridge.DRY && !(jetty != null && k >= n - 8);

        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (int k = 0; k < n; k++) {
            minX = Math.min(minX, (int) x[k]);
            minZ = Math.min(minZ, (int) z[k]);
            maxX = Math.max(maxX, (int) x[k]);
            maxZ = Math.max(maxZ, (int) z[k]);
        }
        int pad = jetty != null ? 24 : 9;
        Set<Long> walked = new HashSet<>();
        for (int k = 0; k + 1 < way.size(); k++)
            walked.add(RoadPlanner.leg(Math.floorDiv(way.x()[k], 8), Math.floorDiv(way.z()[k], 8), Math.floorDiv(way.x()[k + 1], 8),
                    Math.floorDiv(way.z()[k + 1], 8)));
        return new Road(id, main, x, z, h, target, onBridge, List.copyOf(bridges), a != null && a.kind == Kind.TOWN ? a.style : null,
                b != null && b.kind == Kind.TOWN ? b.style : null, jetty, walked,
                new BoundingBox(minX - pad, -64, minZ - pad, maxX + pad, 320, maxZ + pad), wet, lane);
    }

    /** How many times a way is searched again where its first tries needed digging or filling beyond {@link #WORKS}. */
    static final int RETRIES = 4;
    /** The cut or fill a road should stay within. */
    static final int WORKS = 3;
    /** What a sample through water without a bridge counts as, in blocks of earthwork, when the tries are compared. */
    static final int FORD = 8;

    /**
     * The search only sees the coarse map. So: lay the road, correct the map with the ground measured under it, put a toll
     * on the cells where the profile still had to dig or fill more than {@link #WORKS}, and search again; the try with the
     * least such earthwork wins. All of it local to this one road, so the order roads are planned in changes nothing.
     */
    private Road refine(RoadPlanner.Way way, java.util.function.BiFunction<RoadPlanner.Ground, RoadPlanner.Toll, RoadPlanner.Way> again,
            java.util.function.Function<RoadPlanner.Way, Road> lay) {
        Map<Long, Float> measured = new HashMap<>(), tolls = new HashMap<>();
        RoadPlanner.Ground corrected = (x, z) -> {
            Float h = measured.get(RoadPlanner.cell(x, z));
            return h != null ? h : grid.at(x, z);
        };
        Road best = null;
        double bestScore = Double.MAX_VALUE;
        for (int attempt = 0; attempt < RETRIES && way != null && way.reached(); attempt++) {
            Road road = lay.apply(way);
            double over = 0;
            for (int k = 0; k < road.size(); k++) {
                // in the bed of a road it follows nothing more is dug, filled or forded for this one: no reason to leave the lane
                if (road.onBridge[k] || road.lane[k]) continue;
                long cell = RoadPlanner.cell((int) Math.floor(road.x[k]), (int) Math.floor(road.z[k]));
                // water or a gap the coarse map did not show: the real land round it is measured too, or the next try would
                // only step aside onto more of the same unseen hole
                if (road.wet[k] || road.h[k] / 2F - road.ground[k] > RoadPlanner.RAVINE) probe(cell, measured);
                if (road.wet[k]) { // the next try bridges it properly or goes round
                    measured.put(cell, 0F);
                    over += FORD;
                    continue;
                }
                measured.put(cell, road.ground[k] - 1);
                float dev = Math.abs(road.h[k] / 2F - road.ground[k]);
                if (dev <= WORKS - 0.5F) continue;
                over += Math.max(0, dev - WORKS) + 4 * Math.max(0, dev - Trails.TUNNEL);
                int cx = (int) (cell >> 32), cz = (int) (long) cell;
                for (int dx = -1; dx <= 1; dx++)
                    for (int dz = -1; dz <= 1; dz++)
                        tolls.merge(RoadPlanner.key(cx + dx, cz + dz), (dev - WORKS + 0.5F) * (dx == 0 && dz == 0 ? 0.25F : 0.1F), Float::sum);
            }
            double score = over + 0.05 * road.size();
            if (score < bestScore) {
                bestScore = score;
                best = road;
            }
            if (over == 0) break;
            way = again.apply(corrected, k -> Math.min(20, tolls.getOrDefault(k, 0F)));
        }
        return best;
    }

    /** How many grid points round a hole found under a road are measured ({@link #refine}). */
    static final int PROBE = 4;

    private void probe(long cell, Map<Long, Float> measured) {
        int cx = (int) (cell >> 32), cz = (int) (long) cell;
        int[] w = new int[2];
        for (int dx = -PROBE; dx <= PROBE; dx++)
            for (int dz = -PROBE; dz <= PROBE; dz++) {
                int x = (cx + dx) * RoadPlanner.STEP, z = (cz + dz) * RoadPlanner.STEP;
                measured.computeIfAbsent(RoadPlanner.key(cx + dx, cz + dz), key -> rivers.water(x, z, w) ? 0F : walk(x, z) - 1F);
            }
    }

    /** A road is level with the jetty or the road it ends at over this many of its last samples (the widest half bed, rounded up). */
    private static final int END_LEVEL = 4;

    /**
     * Heights are in half blocks, odd = a slab, one per column the line passes through. A slope would lay a run of several
     * slab rows per block climbed: here a run of odd columns keeps only its middle two, so a block of rise is one step of
     * slabs between two full-block rows (a flat odd bump becomes plain blocks). By column, not by sample: two samples in one
     * column with two heights left whole-block steps on the walked line. Runs touching a bridge, an end or a pin (gates,
     * shared lanes) are left alone.
     */
    private static void singleSlabs(int[] h, boolean[] onBridge, int[] pins) {
        int n = h.length;
        boolean[] pinned = new boolean[n];
        for (int p : pins) if (p >= 0 && p < n) pinned[p] = true;
        for (int a = 1; a < n - 1; ) {
            if ((h[a] & 1) == 0) {
                a++;
                continue;
            }
            int b = a;
            boolean fixed = onBridge[a] || pinned[a];
            while (b + 1 < n && (h[b + 1] & 1) != 0) {
                b++;
                fixed |= onBridge[b] || pinned[b];
            }
            if (b + 1 >= n || onBridge[a - 1] || onBridge[b + 1]) fixed = true;
            if (!fixed && b > a) {
                int v = h[a], mid = (a + b) / 2, lo = h[a - 1], hi = h[b + 1];
                for (int k = a; k <= b; k++) h[k] = lo == hi ? lo : k < mid ? lo : k <= mid + 1 ? v : hi;
            } else if (!fixed && h[a - 1] == h[b + 1]) h[a] = h[a - 1];
            a = b + 1;
        }
    }

    /** The deepest cut or highest fill off the bridges. */
    static float worst(Road r) {
        float worst = 0;
        for (int k = 0; k < r.size(); k++) if (!r.onBridge[k]) worst = Math.max(worst, Math.abs(r.h[k] / 2F - r.ground[k]));
        return worst;
    }

    /** Way points nearer than this to a gate's sweep point are left out, so the bend after the straight stretch is wide. */
    private static final int SWEEP = 18;

    /**
     * Adds the way out of a port to a line being laid: the port, straight out of it (pinned), and at a town one loose point
     * further out that the corner cutting turns into a wide bend. Returns that point, or null where there is no such bend.
     */
    private static int[] wayOut(List<double[]> v, Place place, Port p) {
        v.add(new double[] {p.x, p.z, 1, 0});
        if (p.dx == 0 && p.dz == 0) return null;
        boolean town = place != null && place.kind == Kind.TOWN;
        int straight = town ? GATE_STRAIGHT : 8;
        v.add(new double[] {p.x + p.dx * straight, p.z + p.dz * straight, 1, 0});
        if (!town) return null;
        int[] sweep = {p.x + p.dx * (straight + 12), p.z + p.dz * (straight + 12)};
        v.add(new double[] {sweep[0], sweep[1], 0, 0});
        return sweep;
    }

    /** One pass of corner cutting; pinned points stay, so gate approaches and bridge legs stay straight. */
    /** Samples from either end, and from a bridge, over which a road stays on its planned line before it starts to wander. */
    static final int WANDER_CALM = 24, WANDER_BRIDGE = 16, WANDER_RAMP = 20;

    /**
     * Lets the line wander a few blocks to either side, so a road is not ruled straight between the planner's corners. The
     * shift is one field over the world (not per road), taken across the road: two roads sharing a lane wander together,
     * whichever way they run. Ends (gates, junctions, jetties) and bridges keep their place.
     */
    static void wander(double[] x, double[] z, List<int[]> legs, boolean main) {
        int n = x.length;
        double amp = main ? 4.0 : 3.0;
        double[] ox = new double[n], oz = new double[n];
        for (int k = 0; k < n; k++) {
            int calm = Math.min(k, n - 1 - k) - WANDER_CALM;
            for (int[] leg : legs) calm = Math.min(calm, k < leg[0] ? leg[0] - k - WANDER_BRIDGE : k > leg[1] ? k - leg[1] - WANDER_BRIDGE : -1);
            if (calm <= 0) continue;
            double t = Math.min(1, calm / (double) WANDER_RAMP);
            t = t * t * (3 - 2 * t);
            int a = Math.max(0, k - 3), b = Math.min(n - 1, k + 3);
            double tx = x[b] - x[a], tz = z[b] - z[a], len = Math.hypot(tx, tz);
            if (len < 1e-6) continue;
            double nx = -tz / len, nz = tx / len;
            int bx = (int) Math.floor(x[k]), bz = (int) Math.floor(z[k]);
            double fx = 0.75 * (2 * Trails.wave(bx, bz, 53) - 1) + 0.25 * (2 * Trails.wave(bx, bz, 19) - 1);
            double fz = 0.75 * (2 * Trails.wave(bx + 911, bz - 457, 47) - 1) + 0.25 * (2 * Trails.wave(bx - 313, bz + 701, 17) - 1);
            double off = Math.clamp((fx * nx + fz * nz) * amp * 1.6, -amp, amp) * t;
            ox[k] = off * nx;
            oz[k] = off * nz;
        }
        for (int k = 0; k < n; k++) {
            x[k] += ox[k];
            z[k] += oz[k];
        }
    }

    private static List<double[]> round(List<double[]> v) {
        List<double[]> out = new ArrayList<>(v.size() * 2);
        out.add(v.getFirst());
        for (int k = 1; k + 1 < v.size(); k++) {
            double[] p = v.get(k - 1), c = v.get(k), q = v.get(k + 1);
            if (c[2] == 1) {
                out.add(c);
                continue;
            }
            out.add(new double[] {c[0] + (p[0] - c[0]) * 0.25, c[1] + (p[1] - c[1]) * 0.25, 0, 0});
            out.add(new double[] {c[0] + (q[0] - c[0]) * 0.25, c[1] + (q[1] - c[1]) * 0.25, 0, 0});
        }
        out.add(v.getLast());
        return out;
    }

    private void measure(double[] x, double[] z, int k, int[] floor, int[] water, boolean[] measured) {
        if (measured[k]) return;
        int bx = (int) Math.floor(x[k]), bz = (int) Math.floor(z[k]);
        long column = ChunkPos.pack(bx, bz);
        Integer known = columns.get(column);
        if (known == null) {
            if (columns.size() > 200_000) columns.clear(); // shortcut: crude bound, a column is measured the same again
            columns.put(column, known = walk(bx, bz) - 1);
        }
        int ground = known, sea = world.gen.getSeaLevel() - 1;
        floor[k] = ground;
        // land under the sea's level is not always under water (a sinkhole, a dry basin): ask for the top of the water itself
        int top = ground < sea ? world.gen.getBaseHeight(bx, bz, Heightmap.Types.WORLD_SURFACE_WG, world.heights, world.rs) - 1 : ground;
        water[k] = top > ground ? top : StoneBridge.DRY;
        // the noise leaves river channels dry (RiverWater fills them later): ask the engine where their water will stand
        int[] w = new int[2];
        if (water[k] == StoneBridge.DRY && rivers.water(bx, bz, w)) water[k] = w[0];
        measured[k] = true;
    }

    /**
     * The heights (half blocks) of a town gate's straight way out, sample k k blocks from the gate: from the gate's port
     * and the land along it alone, so every road leaving by that gate gets the same ones.
     */
    private int[] gateProfile(Place town, Port p) {
        int n = GATE_STRAIGHT + 13;
        double[] x = new double[n], z = new double[n];
        int[] floor = new int[n], water = new int[n];
        boolean[] measured = new boolean[n];
        float[] target = new float[n], smooth = new float[n];
        for (int k = 0; k < n; k++) {
            x[k] = p.x + p.dx * k + 0.5;
            z[k] = p.z + p.dz * k + 0.5;
            measure(x, z, k, floor, water, measured);
            target[k] = townGround(town, p, x[k], z[k], water[k] != StoneBridge.DRY ? water[k] + 2 : floor[k] + 1);
        }
        for (int k = 0; k < n; k++) { // as road() smooths its own target
            float sum = 0;
            int c = 0;
            for (int m = Math.max(0, k - 4); m <= Math.min(n - 1, k + 4); m++, c++) sum += target[m];
            smooth[k] = sum / c;
        }
        if (town.style != null) return RoadPlanner.profile(smooth, new int[] {0}, new float[] {p.y});
        // a town land lays its own road at the port's height a few blocks past the port (over these samples): keep level
        // that far, so this road only starts down or up to the real ground where the town's has ended, without a step
        int[] at = new int[LAND_HOLD + 1];
        float[] y = new float[LAND_HOLD + 1];
        for (int k = 0; k <= LAND_HOLD; k++) {
            at[k] = k;
            y[k] = p.y;
        }
        return RoadPlanner.profile(smooth, at, y);
    }

    /** How many blocks past its port a town land still lays its road at the port's height: half its widest road (6) and one more. */
    private static final int LAND_HOLD = 4;

    /** The ground a town leaves round its walls (MedievalTown.outside, without its ragged edge). */
    private static float townGround(Place town, Port gate, double x, double z, float natural) {
        if (town.style == null) return natural; // a town land's roads meet these where its ground has gone back into the land
        int[] w = town.wall;
        double dx = Math.max(Math.max(w[0] - x, x - w[2]), 0), dz = Math.max(Math.max(w[1] - z, z - w[3]), 0);
        double t = Math.clamp((Math.hypot(dx, dz) - MedievalTown.BAND) / MedievalTown.BLEND, 0, 1);
        return (float) (gate.y + (natural - gate.y) * t * t * (3 - 2 * t));
    }

    /** Plans the stone bridge for one bridge leg [from, to], if the real ground there has water or a ravine. */
    private void bridge(long id, boolean main, double[] x, double[] z, int[] floor, int[] water, int from, int to, List<StoneBridge.Plan> bridges,
            List<int[]> spans) {
        int g0 = -1, g1 = -1, level = StoneBridge.DRY;
        for (int k = from; k <= to; k++) {
            float line = floor[from] + (floor[to] - floor[from]) * (float) (k - from) / Math.max(1, to - from);
            if (water[k] == StoneBridge.DRY && floor[k] >= line - RoadPlanner.RAVINE) continue;
            if (g0 < 0) g0 = k;
            g1 = k;
            level = Math.max(level, water[k]);
        }
        if (g0 < 0) return;
        boolean axisX = Math.abs(x[to] - x[from]) > Math.abs(z[to] - z[from]);
        // longer and longer until its ends are close enough in height for a deck
        for (int extra = 3; extra <= 12; extra += 3) {
            int u0 = Math.max(from, g0 - extra), u1 = Math.min(to, g1 + extra), m = u1 - u0 + 1;
            if (m < 7) continue;
            boolean reversed = axisX ? x[u1] < x[u0] : z[u1] < z[u0];
            int start = reversed ? u1 : u0;
            int[] profile = new int[m];
            for (int k = 0; k < m; k++) profile[k] = floor[reversed ? u1 - k : u0 + k];
            // an abutment the coarse map took for dry land may stand in the water: its deck still starts above it
            int dry = Math.max(world.gen.getSeaLevel(), level == StoneBridge.DRY ? 0 : level + 1);
            profile[0] = Math.max(profile[0], dry);
            profile[m - 1] = Math.max(profile[m - 1], dry);
            if (Math.abs(profile[0] - profile[m - 1]) > (m - 1) / 2) continue;
            StoneBridge.Type type;
            if (level == StoneBridge.DRY) type = StoneBridge.Type.VIADUCT;
            else if (g1 - g0 < 12) type = StoneBridge.Type.STREAM;
            else {
                int deep = 0;
                for (int k : profile) deep = Math.max(deep, Math.max(profile[0], profile[m - 1]) - k);
                type = deep >= 18 ? StoneBridge.Type.VIADUCT : StoneBridge.Type.RIVER;
                if (main && m >= 40 && Math.floorMod(id, 4) == 0) type = StoneBridge.Type.GATE;
            }
            bridges.add(StoneBridge.plan(type, axisX ? Direction.Axis.X : Direction.Axis.Z, (int) Math.floor(x[start]), (int) Math.floor(z[start]),
                    profile, level, palette((int) x[start], (int) z[start])));
            spans.add(new int[] {u0, u1, bridges.size() - 1, reversed ? 1 : 0});
            return;
        }
        Mechanical.LOGGER.debug("roads: no bridge fits at {} {}", x[g0], z[g0]);
    }

    private StoneBridge.Palette palette(int x, int z) {
        var biome = world.gen.getBiomeSource().createUncachedResolver(world.rs).getNoiseBiome(x >> 2, world.gen.getSeaLevel() >> 2, z >> 2);
        String path = biome.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
        return path.contains("desert") || path.contains("badlands") ? StoneBridge.Palette.SANDSTONE : StoneBridge.Palette.STONE;
    }

    // ---- what crosses a piece of the world ----

    /**
     * What a box (blocks) needs drawn: the roads whose boxes cross it, main roads first, in an order every chunk agrees on,
     * the unused gates of towns near it, and the ways in a road uses that go on inside as a lane (Port.lane).
     */
    record Near(List<Road> roads, List<Port> unused, List<Medieval.Style> unusedStyle, List<Port> lanes) {}

    /** How many main links and side roads have been planned so far (the map tool: how far one chunk's roads reach). */
    int[] planned() {
        return new int[] {edges.size(), spurs.size()};
    }

    /** The main roads whose boxes cross the box (blocks), by id: every chunk agrees on the order. */
    private Map<Long, Road> mainsIn(int x0, int z0, int x1, int z1) {
        Map<Long, Road> mains = new java.util.TreeMap<>();
        // a box of any size (a chunk, a spur's whole reach): the squares its corners lie in and those round them
        int ci = Math.floorDiv(x0, HUB), cj = Math.floorDiv(z0, HUB), ci1 = Math.floorDiv(x1, HUB), cj1 = Math.floorDiv(z1, HUB);
        List<int[]> wanted = new ArrayList<>();
        Set<Long> squares = new HashSet<>();
        for (int i = ci - 1; i <= ci1 + 1; i++) for (int j = cj - 1; j <= cj1 + 1; j++) squares.add(ChunkPos.pack(i, j));
        ahead(squares.stream().filter(k -> !hubs.containsKey(k)).toList(), k -> hub((int) (long) k, (int) (k >> 32)));
        for (int i = ci - 2; i <= ci1 + 2; i++)
            for (int j = cj - 2; j <= cj1 + 1; j++)
                for (int way = 0; way < WAYS.length; way++) {
                    int ni = i + WAYS[way][0], nj = j + WAYS[way][1], m = EDGE_MARGIN + APPROACH + 24;
                    // could any road of this link reach the box? first by the squares, then by the hubs themselves
                    if (!corridor(Math.min(i, ni) * HUB, Math.min(j, nj) * HUB, (Math.max(i, ni) + 1) * HUB, (Math.max(j, nj) + 1) * HUB, m)
                            .touches(x0, z0, x1, z1))
                        continue;
                    Optional<Place> a = hub(i, j), b = hub(ni, nj);
                    if (a.isEmpty() || b.isEmpty() || !corridor(a.get().x, a.get().z, b.get().x, b.get().z, m).touches(x0, z0, x1, z1)) continue;
                    wanted.add(new int[] {i, j, way});
                }
        ahead(wanted.stream().filter(e -> !edges.containsKey(ChunkPos.pack(e[0], e[1]) * 4 + e[2])).toList(), e -> edge(e[0], e[1], e[2]));
        for (int[] e : wanted) for (Road r : edge(e[0], e[1], e[2]).roads) if (r.box.intersects(x0, z0, x1, z1)) mains.put(r.id, r);
        return mains;
    }

    Near near(BoundingBox box) {
        int x0 = box.minX(), z0 = box.minZ(), x1 = box.maxX(), z1 = box.maxZ();
        Map<Long, Road> mains = mainsIn(x0, z0, x1, z1), sides = new java.util.TreeMap<>();
        WardLine line = ward();
        List<Port> lanes = new ArrayList<>();
        if (line != null && line.distance((x0 + x1) / 2.0, (z0 + z1) / 2.0) < TOWN_SPUR + GATE_OUT + 200)
            inner().ifPresent(in -> in.roads.stream().filter(r -> r.box.intersects(x0, z0, x1, z1)).forEach(r -> mains.put(r.id, r)));
        if (line == null) spawn().ifPresent(s -> s.road.roads.stream().filter(r -> r.box.intersects(x0, z0, x1, z1)).forEach(r -> sides.put(r.id, r)));
        List<Port> unused = new ArrayList<>();
        List<Medieval.Style> styles = new ArrayList<>();
        for (boolean towns : new boolean[] {true, false}) {
            int reach = (towns ? TOWN_SPUR : TRAIL_SPUR) + 32;
            List<Place> close = places(x0 - reach, z0 - reach, x1 + reach, z1 + reach, towns);
            ahead(close.stream().filter(p -> !spurs.containsKey(p.id)).toList(), this::spur);
            for (Place p : close) {
                for (Road r : spur(p).roads) if (r.box.intersects(x0, z0, x1, z1)) sides.put(r.id, r);
                Port in = spur(p).from;
                if (in != null && in.lane()) lanes.add(in);
            }
        }
        for (Place town : places(x0 - 160, z0 - 192, x1 + 160, z1 + 160, true)) {
            if (town.kind != Kind.TOWN || town.style == null) continue; // a town land lays its own roads' ends
            Set<Port> used = usedPorts(town);
            for (Port p : town.ports)
                if (!used.contains(p) && Math.abs(p.x - x0) < 48 && Math.abs(p.z - z0) < 48) {
                    unused.add(p);
                    styles.add(town.style);
                }
        }
        List<Road> out = new ArrayList<>(mains.values());
        // wide roads before narrow trails: where they cross, the road's bed stays whole
        sides.values().stream().filter(Road::main).forEach(out::add);
        sides.values().stream().filter(r -> !r.main).forEach(out::add);
        // only the lanes that may cross the box
        lanes.removeIf(p -> Math.max(p.x, p.ix) + 30 < x0 || Math.min(p.x, p.ix) - 30 > x1 || Math.max(p.z, p.iz) + 30 < z0 || Math.min(p.z, p.iz) - 30 > z1);
        return new Near(out, unused, styles, lanes);
    }

    /**
     * The lane in from a way in ({x0, z0, x1, z1, ...} a block apart): round its place's pieces (a block to spare), on the
     * gentlest ground the coarse height shows, to its inner end or as near to it as it gets. From the seed
     * alone, so every chunk draws the same lane.
     */
    int[] lanePath(Port p) {
        return once(lanePaths, BlockPos.asLong(p.x, 0, p.z), () -> Trails.route(p.x, p.z, p.ix, p.iz, 24, (x, z) -> {
            for (BoundingBox k : p.keep) if (x >= k.minX() - 1 && x <= k.maxX() + 1 && z >= k.minZ() - 1 && z <= k.maxZ() + 1) return Trails.BLOCKED;
            return Math.round(grid.at(x, z)); // water (and a river's banks) reads as a deep drop: dear, not barred (Trails.lane keeps off it)
        }, Integer.MAX_VALUE));
    }

    /** The gates a road leaves by. */
    /** Whether a road leaves the town land of site s by its gate whose port is at x, z. */
    boolean leavesBy(TownSites.Site s, int x, int z) {
        return usedPorts(land(s)).stream().anyMatch(p -> p.x == x && p.z == z);
    }

    Set<Port> usedPorts(Place town) {
        int i = Math.floorDiv(town.x, HUB), j = Math.floorDiv(town.z, HUB);
        Set<Port> out = new HashSet<>();
        if (hub(i, j).map(h -> h.id == town.id).orElse(false)) {
            for (int way = 0; way < WAYS.length; way++) {
                Link from = edge(i, j, way), to = edge(i - WAYS[way][0], j - WAYS[way][1], way);
                if (from.from != null) out.add(from.from);
                if (to.to != null) out.add(to.to);
            }
        } else if (spur(town).from != null) {
            out.add(spur(town).from);
        }
        return out;
    }
}
