package com.mechanical.worldgen;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mechanical.EarthBlocks;
import com.mechanical.Mechanical;
import com.mechanical.TrampledPathBlock;
import com.mechanical.TrampledPaths;
import com.mechanical.village.Medieval;
import com.mojang.serialization.MapCodec;

import net.neoforged.neoforge.common.Tags;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowyBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;

/**
 * Draws the road network ({@link RoadNetwork}, docs/terrain-v2-plan.md) into each overworld chunk: wide main roads
 * between the hubs and towns, narrow trails to Tribe Villages and Ancient Oaks, straight stone bridges
 * ({@link StoneBridge}), harbour jetties at the sea and small stone cairns along the way.
 *
 * <p>Runs once per chunk and only touches that chunk. Every column is decided from the roads (which follow from the seed
 * alone) and its own ground, so the road is seamless across chunk borders whatever order they are made in. The road lies
 * at its planned height: dug into higher ground (a tall cut closes over as a short tunnel), filled over lower ground with
 * a retaining edge of natural stone, the sides sloped back to the land. It is trodden earth in the ground's own colours;
 * only a main road turns to sparse cobbles near a town or a bridge.
 */
public final class Trails extends StoneAgeFeature {
    static final MapCodec<Trails> CODEC = MapCodec.unit(Trails::new);
    static final TagKey<Structure> CONNECTED = TagKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "trail_connected"));
    static final int CAIRN_EVERY = 96;
    /** Half width of a main road (5 wide, as a town's gateway), and how far beside a road the ground is shaped. */
    static final double MAIN_HALF = 2.4, SHOULDER = 6;
    /**
     * From a town's gate: the first samples are the town's own street carried out through the gateway (every column
     * paved, nothing shaped beside it), and the cobbles thin out into earth until {@link #PAVED_END}.
     */
    static final int SILL = 20, PAVED_END = 56;
    /** From here out (past the wall's foot) the land beside a town's street is laid back like beside any road. */
    static final int SHOULDERS_FROM = 8;
    /** A cut deeper than this keeps its roof: a short tunnel instead of a canyon. */
    static final int TUNNEL = 7;
    /** How far down a road's footing reaches into a hollow under it. */
    static final int FOOTING = 40;
    /** The road's bed and this many columns beside it stand on solid ground at least SOLID_DEPTH deep (no crust over caves). */
    static final int SOLID = 5, SOLID_DEPTH = 12;
    /** A bank at least this high over the land beside it gets a stone edge; lower ones are turf all the way. */
    static final int HIGH_BANK = 4;
    /** Beside the edge, earth is banked up at most this high over the land; a higher fill stands behind the stone wall. */
    static final int LOW_FILL = 3;

    /**
     * Where the land lies more than this under the road and no planned bridge carries it (a gap the planner's coarse map
     * did not show), the road is a span: a stone deck on piers with a low wall on either side, not a wall of stone down
     * to the bottom and never a hole.
     */
    static final int SPAN_DROP = 9;
    /** A span's piers stand this many samples apart, two samples thick. */
    static final int PIER_EVERY = 9;
    /** No cave or ravine is carved in a road's column or this many beside it, down to CARVE_KEEP under the road. */
    static final int CARVE_BERTH = SOLID + 1, CARVE_KEEP = SOLID_DEPTH;

    /** On sand a bank runs out this far past the shoulder, in half steps (sandBank). */
    static final int SAND_BANK = 8;

    /** The top of the bank {@code out} columns beside a road at {@code deck}: a verge level with it, then down one for every two out. */
    static int bank(int deck, int out) {
        return deck - out / 2;
    }

    private static volatile ChunkGeneratorStructureState cachedState;
    private static volatile RoadNetwork cached;

    @Override
    public MapCodec<Trails> codec() {
        return CODEC;
    }

    /** The road network of the world with this seed if it is made yet, else null. */
    static RoadNetwork known(long seed) {
        RoadNetwork net = cached;
        return net != null && net.world.state().getLevelSeed() == seed ? net : null;
    }

    /** The road network planned for this noise state (the overworld's of the running world) if it is made yet, else null. */
    static RoadNetwork knownBy(net.minecraft.world.level.levelgen.RandomState rs) {
        RoadNetwork net = cached;
        return net != null && net.world.rs() == rs ? net : null;
    }

    /**
     * For each of a chunk's 256 columns (x * 16 + z) the height under which the ground may be hollowed out: far under a
     * road's bed and its verge ({@link #CARVE_BERTH}, {@link #CARVE_KEEP}), anywhere (MAX_VALUE) off the roads. Null where
     * no road comes near the chunk. Bridges are left out: what they stand over may be as hollow as it likes.
     */
    static int[] carveBelow(RoadNetwork net, ChunkPos chunk) {
        int x0 = chunk.getMinBlockX(), z0 = chunk.getMinBlockZ(), pad = (int) Math.ceil(MAX_HALF) + CARVE_BERTH + 1;
        int[] below = null;
        for (RoadNetwork.Road r : net.near(new BoundingBox(x0 - pad, -64, z0 - pad, x0 + 15 + pad, 320, z0 + 15 + pad)).roads())
            for (int i = 0; i < r.size(); i++) {
                double px = r.x()[i], pz = r.z()[i];
                if (r.onBridge()[i] || px < x0 - pad || px > x0 + 16 + pad || pz < z0 - pad || pz > z0 + 16 + pad) continue;
                double reach = halfWidth(r, i) + CARVE_BERTH;
                // under the land as well as under the bed: a road on a bank must not stand over a ravine cut in below it
                int keep = Math.min(Math.floorDiv(r.h()[i], 2) - 1, (int) Math.floor(r.ground()[i])) - CARVE_KEEP;
                for (int x = Math.max(x0, (int) Math.floor(px - reach)); x <= Math.min(x0 + 15, (int) Math.floor(px + reach)); x++)
                    for (int z = Math.max(z0, (int) Math.floor(pz - reach)); z <= Math.min(z0 + 15, (int) Math.floor(pz + reach)); z++) {
                        if (Math.hypot(x + 0.5 - px, z + 0.5 - pz) > reach) continue;
                        if (below == null) {
                            below = new int[256];
                            Arrays.fill(below, Integer.MAX_VALUE);
                        }
                        int k = (x - x0) * 16 + (z - z0);
                        below[k] = Math.min(below[k], keep);
                    }
            }
        return below;
    }

    /** The overworld's road network, or null where there is none (another dimension, a flat world). */
    static RoadNetwork network(WorldGenLevel level, ChunkGenerator generator) {
        var server = level.getLevel();
        if (server.dimension() != Level.OVERWORLD || !(generator instanceof NoiseBasedChunkGenerator)) return null;
        ChunkGeneratorStructureState state = server.getChunkSource().getGeneratorState();
        if (cachedState == state) return cached;
        synchronized (Trails.class) {
            if (cachedState != state) {
                cached = new RoadNetwork(new RoadNetwork.World(generator, state.randomState(), state, level, level.registryAccess(),
                        server.getServer().getStructureTemplateManager(), server.dimension()));
                cachedState = state;
            }
            return cached;
        }
    }

    /** Whether a road of the network leaves the town land of site s by its gate whose port is at x, z ({@code TownLand.gates}). */
    public static boolean leavesBy(WorldGenLevel level, com.mechanical.worldgen.region.TownSites.Site s, int x, int z) {
        RoadNetwork net = network(level, level.getLevel().getChunkSource().getGenerator());
        return net != null && !BareWorld.beyondRoads(s.x(), s.z()) && net.leavesBy(s, x, z);
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        RoadNetwork net = network(level, generator);
        if (net == null) return false;
        ChunkPos chunk = ChunkPos.containing(origin);
        BoundingBox box = new BoundingBox(chunk.getMinBlockX(), level.getMinY(), chunk.getMinBlockZ(), chunk.getMaxBlockX(), level.getMaxY(),
                chunk.getMaxBlockZ());
        RoadNetwork.Near near = net.near(box);
        boolean drawn = draw(level, box, near.roads(), near.unused(), near.unusedStyle());
        for (RoadNetwork.Port p : near.lanes()) lane(level, box, net.lanePath(p), true);
        // trees, bushes and stones of chunks generated after a road's were placed over it: this chunk's own features are done
        // by now, so clear the road through it and through the neighbours it may have grown into
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) clearOver(level, new ChunkPos(chunk.x() + dx, chunk.z() + dz));
        return drawn;
    }

    /**
     * How high over a road's surface nothing may hang (a rider, a wagon's load). A tree reaching into it is felled whole;
     * a crown higher up is left to arch over the road.
     */
    static final int HEADROOM = 4;

    /** Takes trees, bushes, plants, snow and loose stones off the marked road columns of a chunk, up to HEADROOM. */
    static void clearOver(WorldGenLevel level, ChunkPos c) {
        var chunk = level.getChunk(c.x(), c.z(), net.minecraft.world.level.chunk.status.ChunkStatus.EMPTY, false);
        if (chunk == null || !chunk.hasData(Mechanical.ROAD_BED)) return;
        long[] bits = chunk.getData(Mechanical.ROAD_BED);
        for (int bit = 0; bit < 256; bit++) {
            if ((bits[bit >> 6] >>> (bit & 63) & 1) == 0) continue;
            int x = c.getMinBlockX() + (bit & 15), z = c.getMinBlockZ() + (bit >> 4);
            // down through the canopy and whatever stands on the road to its surface
            int top = Math.max(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z));
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, top + 1, z);
            for (int i = 0; i < 48; i++, p.move(Direction.DOWN)) {
                BlockState s = level.getBlockState(p);
                if (!(s.isAir() || growth(level, p, s))) break;
            }
            for (int y = p.getY() + 1; y <= p.getY() + HEADROOM; y++) {
                BlockPos at = new BlockPos(x, y, z);
                BlockState s = level.getBlockState(at);
                if (tree(s)) fellTree(level, at);
                else if (!s.isAir() && s.getFluidState().isEmpty() && growth(level, at, s)) set(level, at, AIR);
            }
        }
    }

    // ---- which columns a chunk's roads cover ----

    /**
     * For each of the chunk's 256 columns, the nearest sample of one road and how far it is. A column the line itself passes
     * through takes a sample of its own, however near the next one lies: the walked line then climbs as planned, half a block
     * a column, where the nearest sample could skip the slab between two levels.
     */
    private static final class Reach {
        final float[] away = new float[256];
        final int[] sample = new int[256];
        final boolean[] own = new boolean[256];

        static Reach of(RoadNetwork.Road r, BoundingBox box, double radius) {
            Reach out = null;
            int x0 = box.minX(), z0 = box.minZ(), pad = (int) Math.ceil(radius);
            for (int i = 0; i < r.size(); i++) {
                double px = r.x()[i], pz = r.z()[i];
                if (px < x0 - pad || px > x0 + 16 + pad || pz < z0 - pad || pz > z0 + 16 + pad) continue;
                for (int x = Math.max(x0, (int) Math.floor(px - radius)); x <= Math.min(x0 + 15, (int) Math.floor(px + radius)); x++)
                    for (int z = Math.max(z0, (int) Math.floor(pz - radius)); z <= Math.min(z0 + 15, (int) Math.floor(pz + radius)); z++) {
                        float d = (float) Math.hypot(x + 0.5 - px, z + 0.5 - pz);
                        if (d > radius) continue;
                        if (out == null) {
                            out = new Reach();
                            Arrays.fill(out.away, Float.MAX_VALUE);
                        }
                        int k = (x - x0) * 16 + (z - z0);
                        boolean own = x == (int) Math.floor(px) && z == (int) Math.floor(pz);
                        if (own == out.own[k] ? d < out.away[k] : own) {
                            out.away[k] = d;
                            out.sample[k] = i;
                            out.own[k] = own;
                        }
                    }
            }
            return out;
        }
    }

    /** The widest a road gets (half width): a main road swells to 6 or 7 blocks in places. */
    static final double MAX_HALF = 3.3;

    /**
     * Half the road's width at a sample. A main road narrows and widens along its way, 3 to 7 blocks, except through a
     * town's gate and onto a bridge, where it keeps the gateway's 5; a trail is 2 to 4.
     */
    static double halfWidth(RoadNetwork.Road r, int sample) {
        double t = sample + (r.id() & 1023) * 7.3;
        if (!r.main()) return 1.5 + 0.35 * Math.sin(sample / 23.0 + (r.id() & 63)) + 0.2 * Math.sin(t / 9.0);
        double free = Math.min(1, Math.max(0, fromTown(r, sample) - SILL - 6) / 20.0);
        for (int k = 0; k <= 20 && free > 0; k++)
            if (sample - k >= 0 && r.onBridge()[sample - k] || sample + k < r.size() && r.onBridge()[sample + k]) free = Math.min(free, k / 20.0);
        double swing = 0.55 * Math.sin(t / 37.0) + 0.3 * Math.sin(t / 14.0 + 1.3) + 0.15 * Math.sin(t / 6.0 + 2.1);
        return Math.clamp(MAIN_HALF + free * swing * 1.1, 1.5, MAX_HALF);
    }

    /**
     * Takes the snow off the roads' beds in a chunk. Vanilla's snow step runs after the roads are drawn and lies only on
     * their whole blocks, not on their half steps, which striped the road white; this runs after it (from SmoothGround).
     */
    static void sweep(WorldGenLevel level, BoundingBox chunk, Cover bed) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = chunk.minX(); x <= chunk.maxX(); x++)
            for (int z = chunk.minZ(); z <= chunk.maxZ(); z++) {
                if (!bed.at(x, z)) continue;
                // down from above the highest thing the column can hold to its first block (thin snow does not count in the heightmaps)
                int y = Math.max(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z)) + 8;
                p.set(x, y, z);
                while (p.getY() > level.getMinY() && level.getBlockState(p).isAir()) p.move(Direction.DOWN);
                for (int d = 0; d < 3; d++) {
                    BlockState s = level.getBlockState(p);
                    if (!s.is(Blocks.SNOW)) break;
                    set(level, p, AIR);
                    p.move(Direction.DOWN);
                    BlockState under = level.getBlockState(p);
                    if (under.hasProperty(SnowyBlock.SNOWY)) set(level, p, under.setValue(SnowyBlock.SNOWY, false));
                }
            }
    }

    /** Whether x,z belongs to a road or a bridge (with {@code margin} to spare): nothing else is built there. */
    interface Cover {
        boolean at(int x, int z);
    }

    /** What the roads cover in and around a box: for the features that run after them (SmoothGround, decorations). */
    static Cover cover(RoadNetwork net, BoundingBox box, double margin) {
        List<BoundingBox> bridges = new ArrayList<>();
        List<double[]> beds = new ArrayList<>(); // {x, z, radius squared} of every sample near the box
        double pad = MAX_HALF + margin + 1;
        // a road's own box is only 9 round it: look as far out as the margin reaches
        int grow = (int) Math.ceil(Math.max(0, margin));
        BoundingBox wide = new BoundingBox(box.minX() - grow, box.minY(), box.minZ() - grow, box.maxX() + grow, box.maxY(), box.maxZ() + grow);
        for (RoadNetwork.Road r : net.near(wide).roads()) {
            for (StoneBridge.Plan p : r.bridges()) bridges.add(p.bounds());
            for (int i = 0; i < r.size(); i++) {
                double px = r.x()[i], pz = r.z()[i];
                if (px < box.minX() - pad || px > box.maxX() + 1 + pad || pz < box.minZ() - pad || pz > box.maxZ() + 1 + pad) continue;
                double w = halfWidth(r, i) + margin;
                beds.add(new double[] {px, pz, w * w});
            }
        }
        return (x, z) -> {
            for (BoundingBox b : bridges) if (x >= b.minX() && x <= b.maxX() && z >= b.minZ() && z <= b.maxZ()) return true;
            for (double[] s : beds) {
                double dx = x + 0.5 - s[0], dz = z + 0.5 - s[1];
                if (dx * dx + dz * dz <= s[2]) return true;
            }
            return false;
        };
    }

    private record CoverKey(long chunk, double margin) {}

    private static final Map<CoverKey, Cover> COVERS = new java.util.concurrent.ConcurrentHashMap<>();
    private static volatile RoadNetwork coversOf;

    /**
     * The one question every later placement asks: does x,z lie on a road or a bridge, or within {@code margin} blocks of
     * one? The road network follows from the seed alone, so this is true before the road is drawn and whatever order chunks
     * are made in (RoadKeep: decorations and structure starts). Per chunk and margin, the answer is worked out once.
     */
    static boolean onRoad(RoadNetwork net, int x, int z, double margin) {
        if (coversOf != net) synchronized (COVERS) {
            if (coversOf != net) {
                COVERS.clear();
                coversOf = net;
            }
        }
        if (COVERS.size() > 4096) COVERS.clear(); // shortcut: crude bound, a cover is worked out the same again
        CoverKey key = new CoverKey(ChunkPos.pack(x >> 4, z >> 4), margin);
        Cover c = COVERS.get(key); // not computeIfAbsent: planning the roads is long and may ask for other covers
        if (c == null) {
            int x0 = x >> 4 << 4, z0 = z >> 4 << 4;
            c = cover(net, new BoundingBox(x0, -64, z0, x0 + 15, 320, z0 + 15), margin);
            if (coversOf == net) COVERS.put(key, c);
        }
        return c.at(x, z);
    }

    // ---- drawing ----

    static boolean draw(WorldGenLevel level, BoundingBox box, List<RoadNetwork.Road> roads, List<RoadNetwork.Port> unused,
            List<Medieval.Style> unusedStyle) {
        List<BlockPos> soil = new ArrayList<>();
        List<BoundingBox> bridges = new ArrayList<>();
        for (RoadNetwork.Road r : roads)
            for (StoneBridge.Plan p : r.bridges()) {
                BoundingBox b = p.bounds();
                if (!b.intersects(box.minX(), box.minZ(), box.maxX(), box.maxZ())) continue;
                // two roads sharing a crossing plan the same bridge twice: only the first builds
                if (bridges.stream().anyMatch(b::intersects)) continue;
                bridges.add(b);
                StoneBridge.build(level, p, box);
                OldBridge.weather(level, r, p, box); // inside The Old Ward: The Old Bridge
            }
        Reach[] reach = new Reach[roads.size()];
        for (int n = 0; n < roads.size(); n++) reach[n] = Reach.of(roads.get(n), box, MAX_HALF + SHOULDER + SAND_BANK);
        boolean any = !bridges.isEmpty();
        long[] bed = new long[4]; // the columns snow must keep off (Mechanical.ROAD_BED)
        for (int k = 0; k < 256; k++) {
            int x = box.minX() + k / 16, z = box.minZ() + k % 16, bit = (z & 15) * 16 + (x & 15);
            if (bridges.stream().anyMatch(b -> x >= b.minX() && x <= b.maxX() && z >= b.minZ() && z <= b.maxZ())) {
                bed[bit >> 6] |= 1L << (bit & 63);
                continue;
            }
            // the first road (main roads come first) whose bed holds the column has it; else the nearest shoulder
            int core = -1, side = -1;
            double beyond = SHOULDER + SAND_BANK;
            for (int n = 0; n < reach.length && core < 0; n++) {
                if (reach[n] == null || reach[n].away[k] == Float.MAX_VALUE) continue;
                double over = reach[n].away[k] - halfWidth(roads.get(n), reach[n].sample[k]);
                if (over <= 0) core = n;
                else if (over <= beyond) {
                    beyond = over;
                    side = n;
                }
            }
            if (core >= 0) {
                bed(level, x, z, roads.get(core), reach[core].sample[k], reach[core].away[k], soil);
                bed[bit >> 6] |= 1L << (bit & 63);
                any = true;
            } else if (side >= 0) {
                RoadNetwork.Road r = roads.get(side);
                int i = reach[side].sample[k];
                int out = (int) Math.ceil(beyond);
                if (fromTown(r, i) >= SHOULDERS_FROM && out <= SHOULDER || out <= SOLID) shoulder(level, x, z, r, i, out);
                else sandBank(level, x, z, r, i, out); // past the shoulder only a bank on sand runs on out
            }
        }
        if (any) {
            var chunk = level.getChunk(box.minX() >> 4, box.minZ() >> 4);
            long[] had = chunk.getData(Mechanical.ROAD_BED);
            for (int w = 0; w < 4; w++) bed[w] |= had[w];
            chunk.setData(Mechanical.ROAD_BED, bed);
        }
        for (int n = 0; n < unused.size(); n++) gateStub(level, box, unused.get(n), unusedStyle.get(n), soil);
        for (RoadNetwork.Road r : roads) {
            if (r.jetty() != null) jetty(level, box, r.jetty());
            cairns(level, box, r);
        }
        // worldgen runs no updateShape: join up the worn edges here, and their neighbours in chunks drawn earlier
        for (BlockPos p : soil) {
            connect(level, p);
            for (Direction d : Direction.Plane.HORIZONTAL) connect(level, p.relative(d));
        }
        return any;
    }

    /** The topmost ground or water at x,z, looking down through trees and plants; air if there is nothing for far down. */
    static BlockPos ground(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos p = top(level, x, z).mutable();
        for (int i = 0; i < 64; i++, p.move(Direction.DOWN)) {
            BlockState s = level.getBlockState(p);
            if (!(s.isAir() || growth(level, p, s))) break;
        }
        return p.immutable();
    }

    /**
     * Anything that grows or lies loose on the ground: trees, and every dry block one walks through or may replace (a
     * flower may not be replaced, but it is no floor), bushes and thickets included.
     */
    private static boolean growth(WorldGenLevel level, BlockPos p, BlockState s) {
        if (!s.getFluidState().isEmpty() || s.isAir()) return false;
        return tree(s) || s.canBeReplaced() || s.getCollisionShape(level, p).isEmpty() || s.getBlock() instanceof VegetationBlock
                || s.is(BlockTags.REPLACEABLE_BY_TREES) || s.is(Blocks.SNOW) || decor(s);
    }

    /** The mod's own things lying or standing loose on the land: stones, fallen logs, snags, twigs, bones, litter. */
    private static final java.util.regex.Pattern DECOR = java.util.regex.Pattern
            .compile("loose_.*|.*_log|fallen_.*|.*deadwood.*|.*twig|.*branch|.*stump|.*_bark|.*litter|shelf_fungus|.*thicket|anthill|rib_cage|mammoth_tusk|.*boulder.*");

    private static boolean decor(BlockState s) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        return id.getNamespace().equals(Mechanical.MODID) && DECOR.matcher(id.getPath()).matches();
    }

    private static boolean tree(BlockState s) {
        return s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.RED_MUSHROOM_BLOCK)
                || s.is(Blocks.MUSHROOM_STEM) || s.is(Blocks.BAMBOO);
    }

    private static boolean wet(WorldGenLevel level, BlockPos p) {
        return level.getFluidState(p).is(FluidTags.WATER) || level.getBlockState(p).is(Blocks.ICE);
    }

    /**
     * What a road may dig, fill and pave: the land itself, with its rocks, ores and loose stones. Everything else is
     * somebody's (a house, a wall) and the road leaves it.
     */
    private static boolean earthen(BlockState s) {
        return SmoothGround.ground(s) || natural(s) || s.getBlock() instanceof TrampledPathBlock || s.is(BlockTags.MINEABLE_WITH_SHOVEL)
                || s.is(Tags.BlockItems.STONES.block()) || s.is(Tags.BlockItems.ORES.block()) || s.is(Tags.BlockItems.COBBLESTONES.block()) || s.getBlock() instanceof SlabBlock
                        && SmoothGround.ground(s);
    }

    /** Samples to the nearest end that is a town's gate; MAX_VALUE for a road with none. */
    static int fromTown(RoadNetwork.Road r, int i) {
        int d = r.startTown() != null ? i : Integer.MAX_VALUE;
        return r.endTown() != null ? Math.min(d, r.size() - 1 - i) : d;
    }

    /** Whether the road runs under the hill here: the land stands more than {@link #TUNNEL} over it. */
    static boolean tunnel(RoadNetwork.Road r, int i) {
        return !r.onBridge()[i] && r.ground()[i] - r.h()[i] / 2F > TUNNEL;
    }

    /**
     * The street through a town's gateway: laid at the road's height whatever hangs over it (the gate arch), so the town's
     * paving runs on without a gap. A wall or pier standing in the column keeps it.
     */
    private static void sill(WorldGenLevel level, int x, int z, RoadNetwork.Road r, int i) {
        int h = r.h()[i], deck = Math.floorDiv(h, 2) - 1;
        for (int y = deck + 1; y <= deck + 2; y++) {
            BlockState s = level.getBlockState(new BlockPos(x, y, z));
            if (!(s.isAir() || earthen(s) || tree(s) || s.canBeReplaced() || s.getBlock() instanceof SlabBlock)) return;
        }
        for (int y = deck + 1; y <= deck + 14; y++) {
            BlockState s = level.getBlockState(new BlockPos(x, y, z));
            if (!(s.isAir() || earthen(s) || tree(s) || s.canBeReplaced() || s.getBlock() instanceof SlabBlock)) break;
            clear(level, new BlockPos(x, y, z));
        }
        footing(level, x, z, deck);
        Paving paving = paving(r, i, x, z, Blocks.DIRT.defaultBlockState(), false, 0);
        set(level, new BlockPos(x, deck, z), paving.block);
        if ((h & 1) != 0) set(level, new BlockPos(x, deck + 1, z), paving.slab.setValue(SlabBlock.TYPE, SlabType.BOTTOM));
    }

    /** One column of the road's bed. */
    private static void bed(WorldGenLevel level, int x, int z, RoadNetwork.Road r, int i, double away, List<BlockPos> soil) {
        if (fromTown(r, i) < SILL) {
            sill(level, x, z, r, i);
            return;
        }
        int h = r.h()[i], deck = Math.floorDiv(h, 2) - 1;
        boolean half = (h & 1) != 0;
        BlockPos g = ground(level, x, z);
        BlockState gs = level.getBlockState(g);
        boolean water = wet(level, g);
        // bridge columns never get here (draw skips them). Whatever lies under the planned line, the road is laid: a road is
        // never broken off at water or a drop the coarse map did not show (causeway or span, below)
        // somebody's floor or wall: the road gives way. Nothing at all (a cave mouth, a ravine the coarse map cannot see) is
        // not that: the road is carried over it
        if (!water && !gs.isAir() && !earthen(gs) && g.getY() >= deck - 2) { // a block far below is no floor of anyone's
            if (g.getY() > deck + 3) sill(level, x, z, r, i); // it hangs over the road (a gatehouse's arch): the road runs on under it
            return;
        }
        double w = halfWidth(r, i);
        // only the outermost columns fray into worn grass: the bed itself is never broken
        boolean edge = away > 0.9 && away > w - 0.45;
        // over a gap the land does not carry the road: a span of stone, if this column is over the drop itself
        boolean span = r.spans(i) && hollow(level, x, z, deck) > LOW_FILL;
        Paving paving = span ? cobbles(null, x, z)
                : paving(r, i, x, z, water || gs.isAir() ? Blocks.DIRT.defaultBlockState() : gs, edge && fromTown(r, i) >= PAVED_END, away);

        boolean under = tunnel(r, i) && g.getY() - deck > 6;
        if (under) {
            bore(level, x, z, r, i, deck, away);
        } else {
            for (int y = deck + 1; y < Math.max(g.getY(), deck) + 4; y++) {
                BlockPos over = new BlockPos(x, y, z);
                if (y <= deck + 3 && !level.getFluidState(over).isEmpty()) set(level, over, AIR); // no water stands on the road
                else clear(level, over);
            }
            fell(level, new BlockPos(x, Math.max(g.getY(), deck) + 4, z));
        }
        if (span) span(level, x, z, i, deck, away);
        else {
            footing(level, x, z, deck);
            fillUnder(level, x, z, deck);
        }
        BlockPos at = new BlockPos(x, deck, z);
        set(level, at, paving.block);
        if (paving.block.getBlock() instanceof TrampledPathBlock) soil.add(at);
        if (half) set(level, at.above(), paving.slab.setValue(SlabBlock.TYPE, SlabType.BOTTOM));
    }

    /** How far down from just under a bed at {@code deck} there is nothing to stand on (air, water, plants), up to 64. */
    private static int hollow(WorldGenLevel level, int x, int z, int deck) {
        int depth = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, deck - 1, z);
        for (; depth < 64 && p.getY() > level.getMinY(); depth++, p.move(Direction.DOWN)) {
            BlockState s = level.getBlockState(p);
            if (!(s.isAir() || !s.getFluidState().isEmpty() || growth(level, p, s))) break;
        }
        return depth;
    }

    /**
     * One column of a span's underside: a pier down to the ground every {@link #PIER_EVERY} samples under the road's
     * middle, and between the piers a vault that is thickest beside them and one course in the middle. By the sample
     * alone, so it is whole across chunk borders.
     */
    private static void span(WorldGenLevel level, int x, int z, int i, int deck, double away) {
        int at = Math.floorMod(i, PIER_EVERY), from = at < 2 ? 0 : Math.min(at - 1, PIER_EVERY - at); // samples from the pier's two
        boolean pier = at < 2 && away < 1.6;
        int courses = pier ? 96 : Math.max(1, 4 - from);
        for (int k = 1; k <= courses; k++) {
            BlockPos p = new BlockPos(x, deck - k, z);
            BlockState s = level.getBlockState(p);
            if (!(s.isAir() || !s.getFluidState().isEmpty() || growth(level, p, s))) break;
            if (p.getY() <= level.getMinY()) break;
            set(level, p, stone(x, deck - k, z));
        }
    }

    /**
     * Carries the road's bed: from just under it down to something solid. A shallow dip is filled with earth; through
     * water, or over anything deeper, it stands on a stone causeway.
     */
    private static void footing(WorldGenLevel level, int x, int z, int deck) {
        int depth = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, deck - 1, z);
        boolean wet = false;
        while (depth < FOOTING && p.getY() > level.getMinY()) {
            BlockState s = level.getBlockState(p);
            if (!(s.isAir() || wet(level, p) || growth(level, p, s) || !s.getFluidState().isEmpty())) break;
            wet |= !s.getFluidState().isEmpty();
            depth++;
            p.move(Direction.DOWN);
        }
        for (int k = 0; k < depth; k++) {
            int y = deck - 1 - k;
            set(level, new BlockPos(x, y, z), wet || depth > 3 ? stone(x, y, z) : Blocks.DIRT.defaultBlockState());
        }
    }

    /** One column through a hill: an arched way (higher in the middle) under a stone lining, a timber beam every few steps. */
    private static void bore(WorldGenLevel level, int x, int z, RoadNetwork.Road r, int i, int deck, double away) {
        int head = away < 1.4 ? 5 : 4;
        for (int y = deck + 1; y <= deck + head; y++) {
            BlockPos at = new BlockPos(x, y, z);
            if (!level.getFluidState(at).isEmpty()) set(level, at, AIR);
            else clear(level, at);
        }
        for (int y = deck + head + 1; y <= deck + 6; y++) {
            BlockState lining = i % 6 == 0 && y == deck + head + 1 ? beam(r, i) : masonry(x, y, z);
            set(level, new BlockPos(x, y, z), lining);
        }
    }

    private static BlockState beam(RoadNetwork.Road r, int i) {
        int a = Math.max(0, i - 3), b = Math.min(r.size() - 1, i + 3);
        boolean alongX = Math.abs(r.x()[b] - r.x()[a]) > Math.abs(r.z()[b] - r.z()[a]);
        return Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, alongX ? Direction.Axis.Z : Direction.Axis.X);
    }

    private static BlockState masonry(int x, int y, int z) {
        double m = hash(x, z, y * 17 + 5);
        return (m < 0.4 ? Blocks.STONE_BRICKS : m < 0.55 ? Blocks.CRACKED_STONE_BRICKS : m < 0.68 ? Blocks.MOSSY_STONE_BRICKS
                : m < 0.88 ? Blocks.COBBLESTONE : Blocks.ANDESITE).defaultBlockState();
    }

    /** Courses of rock in level beds that wave a little along a face (a deep cut's wall in sandy land is built of these). */
    private static BlockState strata(BlockState top, int x, int y, int z) {
        if (top.is(BlockTags.TERRACOTTA) || top.is(Blocks.RED_SAND) || top.is(Blocks.SANDSTONE) || top.is(BlockTags.SAND))
            return (Math.floorMod(y + (int) (3 * wave(x, z, 11)), 5) < 2 ? Blocks.SMOOTH_SANDSTONE : Blocks.SANDSTONE).defaultBlockState();
        int bed = Math.floorMod(y + (int) Math.round(2.5 * wave(x, z, 9)), 9);
        Block rock = bed < 3 ? Blocks.STONE : bed < 4 ? Blocks.ANDESITE : bed < 6 ? Blocks.STONE : bed < 7 ? Blocks.TUFF : Blocks.COBBLESTONE;
        return (rock == Blocks.COBBLESTONE && hash(x, z, y) < 0.35 ? Blocks.MOSSY_COBBLESTONE : rock).defaultBlockState();
    }

    /** Smooth noise in [0,1) with features about {@code size} blocks across. */
    static double wave(int x, int z, int size) {
        int gx = Math.floorDiv(x, size), gz = Math.floorDiv(z, size);
        double fx = Math.floorMod(x, size) / (double) size, fz = Math.floorMod(z, size) / (double) size;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double top = hash(gx, gz, size) * (1 - fx) + hash(gx + 1, gz, size) * fx;
        double bottom = hash(gx, gz + 1, size) * (1 - fx) + hash(gx + 1, gz + 1, size) * fx;
        return top * (1 - fz) + bottom * fz;
    }

    /**
     * The ground beside the road. Under a fill a stone edge, then earth sloping down. Over a cut the land is laid back,
     * gently next to the road and steeper further out, showing grass where little was taken and beds of rock where much
     * was. Beside a tunnel: its stone wall, with a timber post under every beam.
     */
    private static void shoulder(WorldGenLevel level, int x, int z, RoadNetwork.Road r, int i, int out) {
        int deck = Math.floorDiv(r.h()[i], 2) - 1;
        BlockPos g = ground(level, x, z);
        BlockState gs = level.getBlockState(g);
        if (r.spans(i)) { // beside a span: its low wall over the drop, nothing built below it
            if (out == 1 && hollow(level, x, z, deck) > LOW_FILL && (gs.isAir() || wet(level, g) || earthen(gs))) {
                set(level, new BlockPos(x, deck, z), stone(x, deck, z));
                set(level, new BlockPos(x, deck + 1, z), (hash(x, z, 6) < 0.4 ? Blocks.MOSSY_COBBLESTONE_WALL : Blocks.COBBLESTONE_WALL).defaultBlockState());
                for (int y = deck + 2; y <= deck + 4; y++) clear(level, new BlockPos(x, y, z));
                return;
            }
            if (hollow(level, x, z, deck) > LOW_FILL) return;
        }
        if (sandBank(level, x, z, r, i, out)) return; // on sand and red sand: a drift of the land's own sand, no stone edge or turf
        // an open hollow beside the road (a cave mouth, or a cave floor far under it, whatever it is made of): filled to the edge
        if (out <= SOLID && !tunnel(r, i) && !wet(level, g) && (gs.isAir() || g.getY() < deck - out - 1 && (!earthen(gs) || out > 4))) {
            int floor = gs.isAir() ? level.getMinY() : g.getY();
            if (out == 1) { // a deep drop at the road's edge: a stone wall holds the road up, down to solid ground
                for (int y = deck; y > floor && deck - y < FOOTING; y--) {
                    BlockPos p = new BlockPos(x, y, z);
                    BlockState s = level.getBlockState(p);
                    if (s.isAir() || !s.getFluidState().isEmpty() || growth(level, p, s)) set(level, p, stone(x, y, z));
                }
            } else if (bank(deck, out) - floor <= LOW_FILL) { // a shallow hollow further out: turfed over
                fillUnder(level, x, z, bank(deck, out) + 1);
                set(level, new BlockPos(x, bank(deck, out), z), Blocks.GRASS_BLOCK.defaultBlockState());
            } // deeper: left as it is below the wall (no pillar of earth)
            return;
        }
        shape(level, x, z, r, i, out, deck, g, gs);
        // no thin crust over a cave beside the road: whatever surface the edge got stands on solid ground
        BlockPos after = ground(level, x, z);
        if (out <= SOLID && !tunnel(r, i) && !wet(level, after) && earthen(level.getBlockState(after))) fillUnder(level, x, z, after.getY());
    }

    /**
     * Fills every hollow (air, water, plants) in the column under {@code surface} down to {@link #SOLID_DEPTH} below it:
     * a road and its edges never stand on a crust over a cave. Earth near the top, stone deeper.
     */
    static void fillUnder(WorldGenLevel level, int x, int z, int surface) {
        for (int y = surface - 1; y >= surface - SOLID_DEPTH && y > level.getMinY(); y--) {
            BlockPos p = new BlockPos(x, y, z);
            BlockState s = level.getBlockState(p);
            if (s.isAir() || !s.getFluidState().isEmpty() || growth(level, p, s))
                set(level, p, (surface - y <= 3 ? Blocks.DIRT : Blocks.STONE).defaultBlockState());
        }
    }

    private static void shape(WorldGenLevel level, int x, int z, RoadNetwork.Road r, int i, int out, int deck, BlockPos g, BlockState gs) {
        boolean water = wet(level, g);
        if (water) return; // no stone banks in the sea
        if (!earthen(gs)) return; // beside the road a built block is kept
        if (tunnel(r, i) && g.getY() - deck > 6) {
            if (out > 1) return;
            for (int y = deck; y <= deck + 5; y++)
                set(level, new BlockPos(x, y, z), i % 6 == 0 && y > deck ? Blocks.SPRUCE_LOG.defaultBlockState() : masonry(x, y, z));
            return;
        }
        if (out == 1 && deck - g.getY() >= HIGH_BANK) { // a high bank gets a stone edge; a low one is all turf
            for (int y = g.getY() + (water ? 0 : 1); y <= deck; y++) set(level, new BlockPos(x, y, z), stone(x, y, z));
            if (water)
                for (BlockPos p = g.below(); p.getY() > level.getMinY() && wet(level, p); p = p.below()) set(level, p, stone(x, p.getY(), z));
            return;
        }
        if (water) return;
        BlockState topping = gs.getBlock() instanceof TrampledPathBlock ? Blocks.GRASS_BLOCK.defaultBlockState() : gs;
        // a deep cut: a dry-stone wall at the road's edge holds the bank back under its turf, and the land beyond stays as it is
        // (a face of bare earth or laid-back terraces many blocks high reads as a wound, a wall as something built)
        int beyond = out == 1 ? highBeyond(level, x, z, r, i, deck) : Integer.MIN_VALUE;
        if (g.getY() - deck >= HIGH_BANK || beyond != Integer.MIN_VALUE) {
            if (out == 1) { // the wall rises to the high land beyond it, flush with its turf
                boolean sandy = topping.is(BlockTags.TERRACOTTA) || topping.is(BlockTags.SAND) || topping.is(Blocks.SANDSTONE);
                int top = Math.max(g.getY(), beyond);
                for (int y = deck + 1; y < top; y++) set(level, new BlockPos(x, y, z), sandy ? strata(topping, x, y, z) : stone(x, y, z));
                if (top > g.getY()) set(level, new BlockPos(x, top, z), topping);
            }
            return;
        }
        // a cut laid back as a turf slope, one up for each column out from a verge level with the road (no wall beside it)
        int slope = deck + out - 1 + (out > 1 && wave(x, z, 4) > 0.62 ? 1 : 0);
        if (g.getY() > slope) {
            for (int y = slope + 1; y <= g.getY() + 3; y++) clear(level, new BlockPos(x, y, z));
            fell(level, new BlockPos(x, g.getY() + 4, z));
            set(level, new BlockPos(x, slope, z), topping);
        } else if (g.getY() < bank(deck, out) && (out == 1 || bank(deck, out) - g.getY() <= LOW_FILL)) {
            // the bank the road runs on, sloping gently down to the land; under a high fill the stone wall at the edge holds the
            // road and the land beyond is left alone (else a sheer face of earth pillars)
            int b = bank(deck, out);
            // in badlands and desert the bank is built of the land's own clay or sandstone, never a brown band of dirt under it
            BlockState fill = topping.is(BlockTags.TERRACOTTA) ? topping
                    : topping.is(BlockTags.SAND) || topping.is(Blocks.SANDSTONE) ? Blocks.SANDSTONE.defaultBlockState() : Blocks.DIRT.defaultBlockState();
            for (int y = g.getY() + 1; y < b; y++) set(level, new BlockPos(x, y, z), fill);
            for (int y = b + 1; y <= b + 2; y++) clear(level, new BlockPos(x, y, z));
            set(level, new BlockPos(x, b, z), topping);
            if (topping.is(Blocks.GRASS_BLOCK)) set(level, g, Blocks.DIRT.defaultBlockState());
        }
    }

    /**
     * In sand and badlands a road on a fill: its bank slopes down to the land beside it in half steps of the land's own sand
     * (sand or red sand and their slabs), from a verge level with the road, half a block lower for each column out, as far as
     * {@link #SHOULDER} + {@link #SAND_BANK}: never a cliff or a stone wall where the road stands over a sandy hollow. True where
     * that is done or the land stands as high already; false (nothing done) off sand, in water, in a cut or under a fill too high.
     */
    private static boolean sandBank(WorldGenLevel level, int x, int z, RoadNetwork.Road r, int i, int out) {
        int deck = Math.floorDiv(r.h()[i], 2) - 1;
        if (tunnel(r, i)) return false;
        BlockPos g = ground(level, x, z);
        BlockState gs = level.getBlockState(g);
        boolean red = gs.is(Blocks.RED_SAND) || gs.is(EarthBlocks.RED_SAND_SLAB) || gs.is(EarthBlocks.PACKED_RED_SAND) || gs.is(EarthBlocks.PACKED_RED_SAND_SLAB) || gs.is(BlockTags.TERRACOTTA);
        boolean sand = red || gs.is(BlockTags.SAND) || gs.is(EarthBlocks.SAND_SLAB) || gs.is(EarthBlocks.PACKED_SAND) || gs.is(EarthBlocks.PACKED_SAND_SLAB);
        if (!sand || wet(level, g) || deck - g.getY() > SHOULDER + SAND_BANK) return false; // higher: the stone edge holds it
        boolean slab = gs.getBlock() instanceof SlabBlock;
        if (g.getY() > deck) return false; // a cut: laid back as everywhere
        int want = 2 * (deck + 1) - (out - 1), have = 2 * (g.getY() + 1) - (slab ? 1 : 0); // half blocks
        if (want <= have) return true;
        BlockState full = (red ? Blocks.RED_SAND : Blocks.SAND).defaultBlockState(), half = (red ? EarthBlocks.RED_SAND_SLAB : EarthBlocks.SAND_SLAB).get().defaultBlockState();
        int y = slab ? g.getY() : g.getY() + 1;
        for (; 2 * (y + 1) <= want; y++) set(level, new BlockPos(x, y, z), full);
        if ((want & 1) == 1) set(level, new BlockPos(x, y++, z), half);
        for (int k = 0; k < 2; k++, y++) { // what grew on the old ground is buried, not left standing in the air over it
            BlockPos p = new BlockPos(x, y, z);
            if (growth(level, p, level.getBlockState(p))) set(level, p, AIR);
        }
        return true;
    }

    /**
     * The height of the land just beyond the edge column x,z (the next column further from the road) where it rises to a
     * deep cut, else MIN_VALUE: then the wall stands at the edge, as the edge terraced down would leave the high land beyond a
     * bare face of earth.
     */
    private static int highBeyond(WorldGenLevel level, int x, int z, RoadNetwork.Road r, int i, int deck) {
        double dx = x + 0.5 - r.x()[i], dz = z + 0.5 - r.z()[i], len = Math.hypot(dx, dz);
        if (len < 1e-6) return Integer.MIN_VALUE;
        BlockPos g = ground(level, (int) Math.floor(x + 0.5 + dx / len), (int) Math.floor(z + 0.5 + dz / len));
        return earthen(level.getBlockState(g)) && g.getY() - deck >= HIGH_BANK ? g.getY() : Integer.MIN_VALUE;
    }

    private static BlockState stone(int x, int y, int z) {
        double m = hash(x, z, y * 31 + 11);
        return (m < 0.45 ? Blocks.COBBLESTONE : m < 0.7 ? Blocks.MOSSY_COBBLESTONE : m < 0.85 ? Blocks.ANDESITE : Blocks.STONE).defaultBlockState();
    }

    /** Takes away anything natural over the road, never water or somebody's blocks. */
    private static void clear(WorldGenLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (s.isAir() || !s.getFluidState().isEmpty()) return;
        if (tree(s)) fellTree(level, p);
        else if (earthen(s) || growth(level, p, s) || s.getBlock() instanceof SlabBlock) set(level, p, AIR);
    }

    /** A tree bigger than this many logs (an Ancient Oak, a giant) is never felled: only what stands in the road goes. */
    static final int TREE_MAX = 400;

    /**
     * Takes away the whole tree a log or leaf in the road belongs to: every log joined to its trunk, then every leaf left
     * with no log within reach (as leaves decay), and what hung on them. A tree is never left cut off in a box over the
     * road. Where that cannot be done (no trunk found, a house's timber, a giant, a tree reaching past the chunks this step
     * may write) only the block itself goes, a trunk with what stands on it.
     */
    public static void fellTree(WorldGenLevel level, BlockPos at) {
        if (level.getBlockState(at).is(BlockTags.LOGS) && com.mechanical.TreeFelling.inBuild(level, at)) return; // a palisade's or gate's post: built, it stays
        // a leaf that also hangs from a neighbour stays when its nearest tree goes: then that one goes too
        for (int i = 0; i < 4 && tree(level.getBlockState(at)); i++) fellOne(level, at);
        if (tree(level.getBlockState(at))) set(level, at, AIR);
    }

    private static void fellOne(WorldGenLevel level, BlockPos at) {
        BlockState s = level.getBlockState(at);
        BlockPos root = s.is(BlockTags.LOGS) ? at : ownLog(level, at);
        if (root != null && com.mechanical.TreeFelling.inBuild(level, root)) root = null; // a leaf on built timber goes alone
        Set<BlockPos> logs = root == null ? null : trunk(level, root);
        if (logs == null) {
            if (s.is(BlockTags.LOGS)) fell(level, at);
            else set(level, at, AIR);
            return;
        }
        Set<BlockPos> gone = new HashSet<>(logs);
        for (BlockPos p : logs) set(level, p, AIR);
        // the leaves within reach of the felled logs
        Map<BlockPos, Integer> leaves = new HashMap<>(), depth = new HashMap<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        for (BlockPos p : logs) {
            depth.put(p, 0);
            open.add(p);
        }
        while (!open.isEmpty()) {
            BlockPos p = open.poll();
            int d = depth.get(p);
            if (d + 1 >= LeavesBlock.DECAY_DISTANCE) continue;
            for (Direction dir : Direction.values()) {
                BlockPos q = p.relative(dir);
                if (depth.containsKey(q) || !writable(level, q)) continue;
                BlockState qs = level.getBlockState(q);
                if (!living(qs)) continue;
                depth.put(q, d + 1);
                leaves.put(q, LeavesBlock.DECAY_DISTANCE);
                open.add(q);
            }
        }
        // how far each is now from a log still standing (a neighbour's): a log beside it, or a leaf outside the set
        for (var e : leaves.entrySet()) {
            int best = LeavesBlock.DECAY_DISTANCE;
            for (Direction dir : Direction.values()) {
                BlockPos q = e.getKey().relative(dir);
                if (leaves.containsKey(q)) continue;
                if (!writable(level, q)) { // past what this step may read: rather keep the leaf than guess
                    best = 1;
                    continue;
                }
                BlockState qs = level.getBlockState(q);
                if (qs.is(BlockTags.LOGS)) best = 1;
                else if (qs.hasProperty(LeavesBlock.DISTANCE)) best = Math.min(best, qs.getValue(LeavesBlock.DISTANCE) + 1);
            }
            e.setValue(best);
        }
        for (int d = 1; d < LeavesBlock.DECAY_DISTANCE; d++) { // spread inward one step at a time
            final int step = d;
            for (var e : List.copyOf(leaves.entrySet()))
                if (e.getValue() == step)
                    for (Direction dir : Direction.values()) leaves.computeIfPresent(e.getKey().relative(dir), (k, v) -> Math.min(v, step + 1));
        }
        for (var e : leaves.entrySet()) {
            BlockState ls = level.getBlockState(e.getKey());
            if (e.getValue() >= LeavesBlock.DECAY_DISTANCE) {
                set(level, e.getKey(), AIR);
                gone.add(e.getKey());
            } else if (ls.getValue(LeavesBlock.DISTANCE) != e.getValue()) set(level, e.getKey(), ls.setValue(LeavesBlock.DISTANCE, e.getValue()));
        }
        // vines, cocoa, snow, hives and nests that hung on what was taken
        for (BlockPos p : gone)
            for (Direction dir : Direction.values()) {
                BlockPos q = p.relative(dir);
                if (gone.contains(q) || !writable(level, q)) continue;
                BlockState qs = level.getBlockState(q);
                if (qs.isAir() || !qs.getFluidState().isEmpty() || qs.is(BlockTags.LOGS) || qs.hasProperty(LeavesBlock.DISTANCE)) continue;
                if (qs.is(BlockTags.BEEHIVES) || qs.getBlock() instanceof com.mechanical.BirdNestBlock || !qs.canSurvive(level, q)) {
                    set(level, q, AIR);
                    // a vine's strand hangs from the vine above it: the ones below lose their hold too
                    if (qs.is(Blocks.VINE))
                        for (BlockPos v = q.below(); writable(level, v) && level.getBlockState(v).is(Blocks.VINE) && !level.getBlockState(v).canSurvive(level, v); v = v.below())
                            set(level, v, AIR);
                }
            }
    }

    /** A leaf that grew on a tree (not one somebody placed, which keeps). */
    private static boolean living(BlockState s) {
        return s.hasProperty(LeavesBlock.DISTANCE) && !(s.hasProperty(LeavesBlock.PERSISTENT) && s.getValue(LeavesBlock.PERSISTENT));
    }

    /** The nearest log a leaf hangs from, through leaves (as a leaf's distance is counted); null if none within reach. */
    private static BlockPos ownLog(WorldGenLevel level, BlockPos leaf) {
        Map<BlockPos, Integer> seen = new HashMap<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        seen.put(leaf, 0);
        open.add(leaf);
        while (!open.isEmpty()) {
            BlockPos p = open.poll();
            int d = seen.get(p);
            for (Direction dir : Direction.values()) {
                BlockPos q = p.relative(dir);
                if (seen.containsKey(q) || !writable(level, q)) continue;
                BlockState qs = level.getBlockState(q);
                if (qs.is(BlockTags.LOGS)) return q;
                if (d + 1 < LeavesBlock.DECAY_DISTANCE && qs.hasProperty(LeavesBlock.DISTANCE)) {
                    seen.put(q, d + 1);
                    open.add(q);
                }
            }
        }
        return null;
    }

    /**
     * Every log joined to {@code root} (corners count: branches go out diagonally), or null where this is no tree to fell:
     * no living leaves on it (a house's timber, a fallen log), more than TREE_MAX logs, or a log this step may not write.
     */
    private static Set<BlockPos> trunk(WorldGenLevel level, BlockPos root) {
        Set<BlockPos> logs = new HashSet<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        logs.add(root);
        open.add(root);
        boolean leafy = false;
        while (!open.isEmpty()) {
            BlockPos p = open.poll();
            if (!writable(level, p)) return null;
            for (int dx = -1; dx <= 1; dx++)
                for (int dy = -1; dy <= 1; dy++)
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos q = p.offset(dx, dy, dz);
                        if (logs.contains(q)) continue;
                        if (!writable(level, q)) return null; // it may reach on past what this step may read
                        BlockState qs = level.getBlockState(q);
                        if (qs.is(BlockTags.LOGS)) {
                            if (logs.size() >= TREE_MAX) return null;
                            logs.add(q);
                            open.add(q);
                        } else if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) == 1 && living(qs)) leafy = true;
                    }
        }
        return leafy ? logs : null;
    }

    /** Whether this generation step may set a block there (a feature writes only into the chunks round its own). */
    private static boolean writable(WorldGenLevel level, BlockPos p) {
        return !(level instanceof net.minecraft.server.level.WorldGenRegion r) || r.isWithinWriteZone(p);
    }

    /** A trunk that stood where the road goes comes down whole, upward. */
    private static void fell(WorldGenLevel level, BlockPos from) {
        BlockPos.MutableBlockPos p = from.mutable();
        for (int i = 0; i < 32 && level.getBlockState(p).is(BlockTags.LOGS); i++, p.move(Direction.UP)) set(level, p, AIR);
    }

    // ---- paving ----

    private record Paving(BlockState block, BlockState slab) {
        static Paving of(Block block, Block slab) {
            return new Paving(block.defaultBlockState(), slab.defaultBlockState());
        }
    }

    /** How likely a main road's column is cobbled: all of it through a town's gate, thinning out; some by a bridge. */
    static double cobbled(RoadNetwork.Road r, int i) {
        if (!r.main()) return 0;
        double p = Math.clamp((PAVED_END - fromTown(r, i)) / (double) (PAVED_END - SILL), 0, 1);
        for (int k = 1; k <= 14; k++)
            if (i - k >= 0 && r.onBridge()[i - k] || i + k < r.size() && r.onBridge()[i + k]) return Math.max(p, Math.min(1, (15 - k) / 10.0));
        return p;
    }

    /** Smooth noise in [0,1) spread out to cover the range evenly: thresholds on it pick clumps, not single blocks. */
    static double clumps(int x, int z, int size, int salt) {
        double n = 0.7 * wave(x + salt * 131, z - salt * 71, size) + 0.3 * wave(x - salt * 37, z + salt * 53, Math.max(2, size / 2));
        return Math.clamp((n - 0.5) * 2.2 + 0.5, 0, 0.999);
    }

    private static Paving paving(RoadNetwork.Road r, int i, int x, int z, BlockState under, boolean edge, double away) {
        // cobbles lie in clumps that thin out away from the town, not as single stones scattered over the earth
        if (clumps(x, z, 5, 8) < cobbled(r, i)) {
            Medieval.Style style = r.startTown() != null && (r.endTown() == null || i < r.size() / 2) ? r.startTown() : r.endTown();
            return cobbles(style, x, z);
        }
        return earth(x, z, under, edge, away > halfWidth(r, i) - 1.1);
    }

    /** The trodden version of the ground {@code under}: {@code edge} frays into it, {@code side} is a road's outer stripe. */
    private static Paving earth(int x, int z, BlockState under, boolean edge, boolean side) {
        // the trodden surface is a block-by-block mix of 3-4 grounds (mostly random, a little clumped so it reads as
        // texture, not noise); the frayed edge comes in runs of a few blocks
        double mix = 0.65 * hash(x, z, 21) + 0.35 * clumps(x, z, 4, 6), m = clumps(x, z, 3, 5);
        if (under.is(Blocks.RED_SAND) || under.is(BlockTags.TERRACOTTA) || under.is(EarthBlocks.PACKED_RED_SAND))
            return edge && m < 0.4 || mix > 0.78 ? Paving.of(Blocks.RED_SAND, EarthBlocks.RED_SAND_SLAB.get())
                    : mix < 0.22 ? Paving.of(Blocks.COARSE_DIRT, EarthBlocks.COARSE_DIRT_SLAB.get())
                    : Paving.of(EarthBlocks.PACKED_RED_SAND.get(), EarthBlocks.PACKED_RED_SAND_SLAB.get());
        if (under.is(BlockTags.SAND) || under.is(Blocks.SANDSTONE) || under.is(EarthBlocks.PACKED_SAND))
            return edge && m < 0.4 || mix > 0.8 ? Paving.of(Blocks.SAND, EarthBlocks.SAND_SLAB.get())
                    : mix < 0.25 ? Paving.of(EarthBlocks.TRODDEN_EARTH.get(), EarthBlocks.TRODDEN_EARTH_SLAB.get())
                    : Paving.of(EarthBlocks.PACKED_SAND.get(), EarthBlocks.PACKED_SAND_SLAB.get());
        // in snow: trodden down to dark earth along the middle, packed snow at the sides and flecked through it
        if (under.is(Blocks.SNOW_BLOCK) || under.is(EarthBlocks.PACKED_SNOW) || under.is(Blocks.GRASS_BLOCK) && under.getValue(SnowyBlock.SNOWY))
            return side && m < 0.7 || mix > 0.75 ? Paving.of(EarthBlocks.PACKED_SNOW.get(), EarthBlocks.PACKED_SNOW_SLAB.get())
                    : mix < 0.35 ? Paving.of(EarthBlocks.TRODDEN_MUD.get(), EarthBlocks.TRODDEN_MUD_SLAB.get())
                    : Paving.of(EarthBlocks.TRODDEN_EARTH.get(), EarthBlocks.TRODDEN_EARTH_SLAB.get());
        // Worn Grass along the ragged edges, full-height earth down the middle (no Trodden Path: its fringe takes the season
        // tint and goes dark; no Dirt Path: lower than its neighbours, it gets dark edge shading)
        if (edge && m < 0.4)
            return new Paving(TrampledPaths.WORN_GRASS.get().defaultBlockState().setValue(TrampledPathBlock.PERSISTENT, true),
                    EarthBlocks.TRODDEN_EARTH_SLAB.get().defaultBlockState());
        return mix > 0.82 ? Paving.of(Blocks.GRAVEL, EarthBlocks.GRAVEL_SLAB.get())
                : mix > 0.62 ? Paving.of(Blocks.COARSE_DIRT, EarthBlocks.COARSE_DIRT_SLAB.get())
                : mix < 0.3 ? Paving.of(EarthBlocks.TRODDEN_MUD.get(), EarthBlocks.TRODDEN_MUD_SLAB.get())
                : Paving.of(EarthBlocks.TRODDEN_EARTH.get(), EarthBlocks.TRODDEN_EARTH_SLAB.get());
    }

    /** A town's own street stones (Medieval.paving), without the dressed squares. */
    private static Paving cobbles(Medieval.Style style, int x, int z) {
        double m = clumps(x, z, 3, 9);
        if (style == Medieval.Style.DESERT)
            return m < 0.5 ? Paving.of(EarthBlocks.PACKED_SAND.get(), EarthBlocks.PACKED_SAND_SLAB.get())
                    : m < 0.8 ? Paving.of(Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_SANDSTONE_SLAB) : Paving.of(Blocks.SANDSTONE, Blocks.SANDSTONE_SLAB);
        return m < 0.55 ? Paving.of(Blocks.COBBLESTONE, Blocks.COBBLESTONE_SLAB) : m < 0.75 ? Paving.of(Blocks.ANDESITE, Blocks.ANDESITE_SLAB)
                : m < 0.86 ? Paving.of(Blocks.MOSSY_COBBLESTONE, Blocks.MOSSY_COBBLESTONE_SLAB) : Paving.of(Blocks.GRAVEL, EarthBlocks.GRAVEL_SLAB.get());
    }

    // ---- the small things ----

    /** Outside a gate no road uses: a short path that narrows and fades into the ground, bending a little. */
    private static void gateStub(WorldGenLevel level, BoundingBox box, RoadNetwork.Port port, Medieval.Style style, List<BlockPos> soil) {
        double bend = hash(port.x(), port.z(), 12) < 0.5 ? 1 : -1;
        for (int x = Math.max(box.minX(), port.x() - 22); x <= Math.min(box.maxX(), port.x() + 22); x++)
            for (int z = Math.max(box.minZ(), port.z() - 22); z <= Math.min(box.maxZ(), port.z() + 22); z++) {
                int dx = x - port.x(), dz = z - port.z();
                double along = dx * port.dx() + dz * port.dz(), across = dx * -port.dz() + dz * port.dx();
                if (along < 1 || along > 18) continue;
                across -= bend * 2.5 * Math.pow(along / 18, 2);
                double fade = along / 18, w = MAIN_HALF * (1 - 0.7 * fade);
                if (Math.abs(across) > w || hash(x, z, 13) < fade * fade) continue;
                BlockPos g = ground(level, x, z);
                if (!earthen(level.getBlockState(g)) || wet(level, g)) continue;
                boolean cobble = hash(x, z, 8) < 1 - along / 8;
                BlockState s = cobble ? cobbles(style, x, z).block
                        : Math.abs(across) > w - 0.8 || fade > 0.6
                                ? TrampledPaths.WORN_GRASS.get().defaultBlockState().setValue(TrampledPathBlock.PERSISTENT, true)
                                : EarthBlocks.TRODDEN_EARTH.get().defaultBlockState();
                BlockState above = level.getBlockState(g.above());
                if (!above.isAir() && above.canBeReplaced() && above.getFluidState().isEmpty()) set(level, g.above(), AIR);
                set(level, g, s);
                if (s.getBlock() instanceof TrampledPathBlock) soil.add(g);
            }
    }

    // ---- lanes: a road going on inside a place (Port.lane) ----

    /** A column a lane may not cross (Height.at). */
    static final int BLOCKED = Integer.MIN_VALUE;

    /** The ground height a lane would walk at x,z, or BLOCKED. */
    interface Height {
        int at(int x, int z);
    }

    /**
     * A short way from sx,sz to tx,tz over a block grid (8 ways, no corner cut past a blocked column) within {@code pad}
     * of the two, each step costing its length and twice the height it climbs or drops, steps over {@code maxStep} not
     * taken. Ends at tx,tz or, where that cannot be reached, at the reached column nearest it: {x0, z0, x1, z1, ...}.
     */
    static int[] route(int sx, int sz, int tx, int tz, int pad, Height height, int maxStep) {
        int x0 = Math.min(sx, tx) - pad, z0 = Math.min(sz, tz) - pad, w = Math.abs(tx - sx) + 2 * pad + 1, d = Math.abs(tz - sz) + 2 * pad + 1;
        int[] h = new int[w * d], from = new int[w * d];
        float[] cost = new float[w * d];
        Arrays.fill(h, BLOCKED - 1); // not asked yet
        Arrays.fill(cost, Float.MAX_VALUE);
        java.util.function.IntUnaryOperator at = i -> {
            if (h[i] == BLOCKED - 1) h[i] = height.at(x0 + i % w, z0 + i / w);
            return h[i];
        };
        int s = (sx - x0) + (sz - z0) * w, t = (tx - x0) + (tz - z0) * w, best = s;
        cost[s] = 0;
        from[s] = -1;
        java.util.PriorityQueue<float[]> open = new java.util.PriorityQueue<>((a, b) -> Float.compare(a[0], b[0]));
        open.add(new float[] {(float) Math.hypot(tx - sx, tz - sz), s});
        while (!open.isEmpty()) {
            int i = (int) open.poll()[1], x = i % w, z = i / w;
            if (Math.hypot(x + x0 - tx, z + z0 - tz) < Math.hypot(best % w + x0 - tx, best / w + z0 - tz)) best = i;
            if (i == t) break;
            int hi = i == s ? at.applyAsInt(i) : h[i];
            for (int ox = -1; ox <= 1; ox++)
                for (int oz = -1; oz <= 1; oz++) {
                    int nx = x + ox, nz = z + oz;
                    if (ox == 0 && oz == 0 || nx < 0 || nz < 0 || nx >= w || nz >= d) continue;
                    int n = nx + nz * w, hn = at.applyAsInt(n);
                    if (hn == BLOCKED || ox != 0 && oz != 0 && (at.applyAsInt(nx + z * w) == BLOCKED || at.applyAsInt(x + nz * w) == BLOCKED)) continue;
                    int step = hi == BLOCKED ? 0 : Math.abs(hn - hi); // the start may stand where no lane goes (the road's own end)
                    if (step > maxStep) continue;
                    float c = cost[i] + (ox != 0 && oz != 0 ? 1.414F : 1) + 2 * step;
                    if (c >= cost[n]) continue;
                    cost[n] = c;
                    from[n] = i;
                    open.add(new float[] {c + (float) Math.hypot(nx + x0 - tx, nz + z0 - tz), n});
                }
        }
        List<Integer> back = new ArrayList<>();
        for (int i = best; i != -1; i = from[i]) back.add(i);
        int[] out = new int[back.size() * 2];
        for (int k = 0; k < back.size(); k++) {
            int i = back.get(back.size() - 1 - k);
            out[2 * k] = i % w + x0;
            out[2 * k + 1] = i / w + z0;
        }
        return out;
    }

    /** Wild ground a lane may tread: never a path, a field, a yard or a builder's earth already there. */
    static boolean laneGround(BlockState s) {
        return SmoothGround.ground(s) && !s.is(Blocks.FARMLAND) && !s.is(Blocks.DIRT_PATH)
                && !(s.is(BlockTags.DIRT) && BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals(Mechanical.MODID));
    }

    /** What a road or lane treads the ground to (Trails.earth's blocks), for tests. */
    static boolean trodden(BlockState s) {
        return path(s) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.GRAVEL) || s.is(Blocks.SAND) || s.is(Blocks.RED_SAND);
    }

    /** A path already there (a road's bed, a village's own path): a lane may walk over it, and leaves it as it is. */
    private static boolean path(BlockState s) {
        return s.getBlock() instanceof TrampledPathBlock || s.is(Blocks.DIRT_PATH) || s.is(EarthBlocks.TRODDEN_EARTH) || s.is(EarthBlocks.TRODDEN_MUD)
                || s.is(EarthBlocks.PACKED_SNOW) || s.is(EarthBlocks.PACKED_SAND);
    }

    /**
     * Lays a lane along a route (route, a block apart), the stretch in the box: about 3 wide with ragged edges, in the
     * trodden version of the ground it crosses as the roads are, on the ground as it lies (no cut, no fill). A tree in it is
     * felled ({@code fell}: worldgen) or keeps its column; anything else standing on the ground, and any ground but wild
     * earth, stone, sand or snow, keeps its column.
     */
    static void lane(WorldGenLevel level, BoundingBox box, int[] route, boolean fell) {
        int n = route.length / 2;
        if (n < 2) return;
        // the grid's steps smoothed into a line (its ends kept), so the lane does not zigzag
        double[] lx = new double[n], lz = new double[n];
        for (int k = 0; k < n; k++) {
            int a = Math.max(0, k - 2), b = Math.min(n - 1, k + 2), m = Math.min(k - a, b - k);
            double sx = 0, sz = 0;
            for (int j = k - m; j <= k + m; j++) {
                sx += route[2 * j];
                sz += route[2 * j + 1];
            }
            lx[k] = sx / (2 * m + 1) + 0.5;
            lz[k] = sz / (2 * m + 1) + 0.5;
        }
        double w = 1.4;
        List<BlockPos> soil = new ArrayList<>();
        for (int x = box.minX(); x <= box.maxX(); x++)
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                double away = Double.MAX_VALUE;
                // the route's own columns are always its middle, so the line stays whole where the smoothing cuts a corner
                for (int k = 0; k < n; k++)
                    away = route[2 * k] == x && route[2 * k + 1] == z ? 0 : Math.min(away, Math.hypot(x + 0.5 - lx[k], z + 0.5 - lz[k]));
                boolean edge = away > w - 0.6;
                if (away > w || edge && hash(x, z, 14) < 0.35) continue;
                BlockPos g = ground(level, x, z);
                BlockState gs = level.getBlockState(g);
                if (!laneGround(gs) || wet(level, g)) continue;
                BlockPos up = g.above();
                BlockState above = level.getBlockState(up);
                if (tree(above)) {
                    if (!fell) continue;
                    fellTree(level, up);
                    if (!level.getBlockState(up).isAir()) continue; // a giant stays
                } else if (!above.isAir() && !(above.canBeReplaced() && above.getFluidState().isEmpty() || growth(level, up, above) && decor(above))) continue;
                for (int y = 1; y <= 2; y++)
                    if (!level.getBlockState(g.above(y)).isAir() && growth(level, g.above(y), level.getBlockState(g.above(y)))) set(level, g.above(y), AIR);
                BlockState t = earth(x, z, gs, edge, away > w - 1.1).block;
                set(level, g, t);
                if (t.getBlock() instanceof TrampledPathBlock) soil.add(g);
            }
        for (BlockPos p : soil) {
            connect(level, p);
            for (Direction d : Direction.Plane.HORIZONTAL) connect(level, p.relative(d));
        }
    }

    /**
     * The lane from a way in, routed over the blocks as they stand (a place built after its chunks, a test): through wild
     * ground and over paths already there, round everything else, no step over one block.
     */
    static void lane(WorldGenLevel level, BoundingBox box, RoadNetwork.Port p) {
        int[] route = route(p.x(), p.z(), p.ix(), p.iz(), 24, (x, z) -> {
            BlockPos g = ground(level, x, z);
            BlockState gs = level.getBlockState(g), above = level.getBlockState(g.above());
            boolean free = above.isAir() || above.canBeReplaced() && above.getFluidState().isEmpty();
            return free && !wet(level, g) && (laneGround(gs) || path(gs)) ? g.getY() : BLOCKED;
        }, 1);
        lane(level, box, route, false);
    }

    /** Lays the lanes of Lindholt's roads on its built ground (its build graded the land they would have crossed). */
    static void lanes(net.minecraft.server.level.ServerLevel level, BoundingBox box) {
        RoadNetwork net = network(level, level.getChunkSource().getGenerator());
        if (net != null) net.inner().ifPresent(in -> in.lanes().forEach(p -> lane(level, box, p)));
    }

    /** A harbour: a plank jetty 3 wide out over the water on log posts, mooring posts at its end and a barrel on it. */
    private static void jetty(WorldGenLevel level, BoundingBox box, RoadNetwork.Jetty j) {
        int deck = j.water() + 1;
        Direction side = j.d().getClockWise();
        for (int k = -2; k <= 15; k++)
            for (int v = -1; v <= 1; v++) {
                BlockPos at = new BlockPos(j.x(), deck, j.z()).relative(j.d(), k).relative(side, v);
                if (at.getX() < box.minX() || at.getX() > box.maxX() || at.getZ() < box.minZ() || at.getZ() > box.maxZ()) continue;
                for (int y = 1; y <= 3; y++) clear(level, at.above(y));
                set(level, at, Blocks.SPRUCE_PLANKS.defaultBlockState());
                boolean post = v != 0 && Math.floorMod(k, 5) == 0;
                if (!post) continue;
                for (BlockPos p = at.below(); p.getY() > level.getMinY() && (wet(level, p) || level.getBlockState(p).canBeReplaced()); p = p.below())
                    set(level, p, Blocks.SPRUCE_LOG.defaultBlockState());
                set(level, at, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
                set(level, at.above(), Blocks.SPRUCE_FENCE.defaultBlockState());
                if (k == 15) set(level, at.above(2), Blocks.SPRUCE_FENCE.defaultBlockState());
            }
        BlockPos barrel = new BlockPos(j.x(), deck + 1, j.z()).relative(j.d(), 2).relative(side, 1);
        if (box.isInside(barrel)) set(level, barrel, Blocks.BARREL.defaultBlockState());
    }

    private static void cairns(WorldGenLevel level, BoundingBox box, RoadNetwork.Road r) {
        for (int i = CAIRN_EVERY / 2; i < r.size() - CAIRN_EVERY / 2; i += CAIRN_EVERY) {
            if (r.onBridge()[i]) continue;
            double tx = r.x()[i + 3] - r.x()[i - 3], tz = r.z()[i + 3] - r.z()[i - 3], l = Math.hypot(tx, tz);
            double off = (halfWidth(r, i) + 1.8) * ((mix(r.id() + i) & 1) == 0 ? 1 : -1);
            int x = (int) Math.floor(r.x()[i] - tz / l * off), z = (int) Math.floor(r.z()[i] + tx / l * off);
            if (x < box.minX() || x > box.maxX() || z < box.minZ() || z > box.maxZ()) continue;
            cairn(level, x, z);
        }
    }

    /** A knee-high trail marker beside the road: a stone on a stone. */
    private static void cairn(WorldGenLevel level, int x, int z) {
        BlockPos g = top(level, x, z);
        BlockState gs = level.getBlockState(g);
        if (!natural(gs) || !level.getFluidState(g).isEmpty() || !level.getBlockState(g.above()).canBeReplaced()
                || !level.getFluidState(g.above()).isEmpty()) return;
        set(level, g.above(), (hash(x, z, 5) < 0.5 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE).defaultBlockState());
        BlockState cap = level.getBlockState(g.above(2));
        if (cap.isAir() || cap.canBeReplaced() && cap.getFluidState().isEmpty())
            set(level, g.above(2), (hash(x, z, 6) < 0.5 ? Blocks.MOSSY_COBBLESTONE_WALL : Blocks.COBBLESTONE_WALL).defaultBlockState());
        if (level.getBlockState(g.above(3)).canBeReplaced() && level.getFluidState(g.above(3)).isEmpty()) set(level, g.above(3), AIR);
    }

    private static void connect(WorldGenLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (!(s.getBlock() instanceof TrampledPathBlock)) return;
        BlockState c = TrampledPathBlock.connect(s, level, p);
        if (c != s) set(level, p, c);
    }

    /** The topmost ground, water or ice block at x,z: below air, leaves, plants and snow. */
    static BlockPos top(WorldGenLevel level, int x, int z) {
        int y = Math.max(level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z)) - 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y, z);
        for (int i = 0; i < 48; i++, p.move(Direction.DOWN)) {
            BlockState s = level.getBlockState(p);
            if (!(s.isAir() || s.is(BlockTags.LEAVES) || s.canBeReplaced() && s.getFluidState().isEmpty())) break;
        }
        return p.immutable();
    }

    static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    /** Position noise in [0,1), shared by all roads so overlapping ones agree. */
    private static double hash(int x, int z, int salt) {
        return (mix(x * 0x9E3779B97F4A7C15L + z * 0xC2B2AE3D27D4EB4FL + salt) >>> 11) * 0x1.0p-53;
    }
}
