package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.mechanical.EarthBlocks;
import com.mechanical.Mechanical;
import com.mechanical.TrampledPathBlock;
import com.mechanical.TrampledPaths;
import com.mechanical.village.Medieval;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.SlabBlock;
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
final class Trails extends StoneAgeFeature {
    static final MapCodec<Trails> CODEC = MapCodec.unit(Trails::new);
    static final TagKey<Structure> CONNECTED = TagKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "trail_connected"));
    static final int CAIRN_EVERY = 96;
    /** Half width of a main road (5 wide, as a town's gateway), and how far beside a road the ground is shaped. */
    static final double MAIN_HALF = 2.4, SHOULDER = 4;
    /** A cut deeper than this keeps its roof: a short tunnel instead of a canyon. */
    static final int TUNNEL = 7;

    private static volatile ChunkGeneratorStructureState cachedState;
    private static volatile RoadNetwork cached;

    @Override
    public MapCodec<Trails> codec() {
        return CODEC;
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

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        RoadNetwork net = network(level, generator);
        if (net == null) return false;
        ChunkPos chunk = ChunkPos.containing(origin);
        BoundingBox box = new BoundingBox(chunk.getMinBlockX(), level.getMinY(), chunk.getMinBlockZ(), chunk.getMaxBlockX(), level.getMaxY(),
                chunk.getMaxBlockZ());
        RoadNetwork.Near near = net.near(box);
        return draw(level, box, near.roads(), near.unused(), near.unusedStyle());
    }

    // ---- which columns a chunk's roads cover ----

    /** For each of the chunk's 256 columns, the nearest sample of one road and how far it is. */
    private static final class Reach {
        final float[] away = new float[256];
        final int[] sample = new int[256];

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
                        if (d < out.away[k]) {
                            out.away[k] = d;
                            out.sample[k] = i;
                        }
                    }
            }
            return out;
        }
    }

    static double halfWidth(RoadNetwork.Road r, int sample) {
        return r.main() ? MAIN_HALF : 1.25 + 0.5 * Math.sin(sample / 23.0 + (r.id() & 63));
    }

    /** Whether x,z belongs to a road or a bridge (with {@code margin} to spare): nothing else is built there. */
    interface Cover {
        boolean at(int x, int z);
    }

    /** What the roads cover in and around a box: for the features that run after them (SmoothGround, decorations). */
    static Cover cover(RoadNetwork net, BoundingBox box, double margin) {
        List<BoundingBox> bridges = new ArrayList<>();
        List<double[]> beds = new ArrayList<>(); // {x, z, radius squared} of every sample near the box
        double pad = MAIN_HALF + margin + 1;
        for (RoadNetwork.Road r : net.near(box).roads()) {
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
            for (double[] s : beds) if (Math.pow(x + 0.5 - s[0], 2) + Math.pow(z + 0.5 - s[1], 2) <= s[2]) return true;
            return false;
        };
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
            }
        Reach[] reach = new Reach[roads.size()];
        for (int n = 0; n < roads.size(); n++) reach[n] = Reach.of(roads.get(n), box, MAIN_HALF + SHOULDER + 0.5);
        boolean any = !bridges.isEmpty();
        for (int k = 0; k < 256; k++) {
            int x = box.minX() + k / 16, z = box.minZ() + k % 16;
            if (bridges.stream().anyMatch(b -> x >= b.minX() && x <= b.maxX() && z >= b.minZ() && z <= b.maxZ())) continue;
            // the first road (main roads come first) whose bed holds the column has it; else the nearest shoulder
            int core = -1, side = -1;
            double beyond = SHOULDER;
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
                any = true;
            } else if (side >= 0) {
                shoulder(level, x, z, roads.get(side).h()[reach[side].sample[k]], (int) Math.ceil(beyond));
            }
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

    /** The topmost ground or water at x,z, looking down through trees and plants. */
    static BlockPos ground(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos p = top(level, x, z).mutable();
        for (int i = 0; i < 40; i++, p.move(Direction.DOWN)) {
            BlockState s = level.getBlockState(p);
            if (!(s.isAir() || tree(s) || s.canBeReplaced() && s.getFluidState().isEmpty())) break;
        }
        return p.immutable();
    }

    private static boolean tree(BlockState s) {
        return s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.RED_MUSHROOM_BLOCK)
                || s.is(Blocks.MUSHROOM_STEM) || s.is(Blocks.BAMBOO);
    }

    private static boolean wet(WorldGenLevel level, BlockPos p) {
        return level.getFluidState(p).is(FluidTags.WATER) || level.getBlockState(p).is(Blocks.ICE);
    }

    private static boolean earthen(BlockState s) {
        return SmoothGround.ground(s) || natural(s) || s.getBlock() instanceof TrampledPathBlock;
    }

    /** One column of the road's bed. */
    private static void bed(WorldGenLevel level, int x, int z, RoadNetwork.Road r, int i, double away, List<BlockPos> soil) {
        int h = r.h()[i], deck = Math.floorDiv(h, 2) - 1;
        boolean half = (h & 1) != 0;
        BlockPos g = ground(level, x, z);
        BlockState gs = level.getBlockState(g);
        boolean water = wet(level, g);
        if (!water && !earthen(gs)) return; // somebody's floor or wall: the road gives way
        double w = halfWidth(r, i);
        boolean edge = away > 0.8 && away > w - 0.7;
        // a trail's ragged, grassy edges, where it lies on the ground (the middle is never broken)
        if (!r.main() && edge && !water && !half && g.getY() == deck && hash(x, z, 1) < 0.45) return;
        Paving paving = paving(r, i, x, z, water ? Blocks.DIRT.defaultBlockState() : gs, edge);

        // headroom: dig out what stands over the road; very high ground keeps its roof
        boolean tunnel = g.getY() - deck > TUNNEL;
        int roof = tunnel ? deck + 6 : Math.max(g.getY(), deck) + 4;
        for (int y = deck + 1; y < roof; y++) clear(level, new BlockPos(x, y, z));
        if (tunnel) { // nothing that can fall may roof it, and no water may sit on the road
            BlockPos up = new BlockPos(x, roof, z);
            if (level.getBlockState(up).getBlock() instanceof FallingBlock || !level.getFluidState(up).isEmpty())
                set(level, up, Blocks.STONE.defaultBlockState());
        } else fell(level, new BlockPos(x, roof, z));
        // footing: earth over a dip, a stone causeway through water
        if (water) {
            for (BlockPos p = new BlockPos(x, deck - 1, z); p.getY() > level.getMinY() && (wet(level, p) || level.getBlockState(p).canBeReplaced()
                    || p.getY() > g.getY()); p = p.below()) set(level, p, stone(x, p.getY(), z));
        } else {
            for (int y = g.getY() + 1; y < deck; y++) set(level, new BlockPos(x, y, z), Blocks.DIRT.defaultBlockState());
        }
        BlockPos at = new BlockPos(x, deck, z);
        set(level, at, paving.block);
        if (paving.block.getBlock() instanceof TrampledPathBlock) soil.add(at);
        if (half) set(level, at.above(), paving.slab.setValue(SlabBlock.TYPE, SlabType.BOTTOM));
    }

    /** The ground beside the road: a stone edge under a fill, else sloped one block up or down per block out. */
    private static void shoulder(WorldGenLevel level, int x, int z, int h, int out) {
        int deck = Math.floorDiv(h, 2) - 1;
        BlockPos g = ground(level, x, z);
        BlockState gs = level.getBlockState(g);
        boolean water = wet(level, g);
        if (!water && !earthen(gs)) return;
        if (out == 1 && deck - g.getY() >= 2) { // the retaining edge
            for (int y = g.getY() + (water ? 0 : 1); y <= deck; y++) set(level, new BlockPos(x, y, z), stone(x, y, z));
            if (water)
                for (BlockPos p = g.below(); p.getY() > level.getMinY() && wet(level, p); p = p.below()) set(level, p, stone(x, p.getY(), z));
            return;
        }
        if (water) return;
        BlockState topping = gs.getBlock() instanceof TrampledPathBlock ? Blocks.GRASS_BLOCK.defaultBlockState() : gs;
        if (g.getY() > deck + out && g.getY() - deck <= TUNNEL) {
            for (int y = deck + out + 1; y <= g.getY() + 3; y++) clear(level, new BlockPos(x, y, z));
            fell(level, new BlockPos(x, g.getY() + 4, z));
            set(level, new BlockPos(x, deck + out, z), topping);
        } else if (g.getY() < deck - out) {
            for (int y = g.getY() + 1; y < deck - out; y++) set(level, new BlockPos(x, y, z), Blocks.DIRT.defaultBlockState());
            for (int y = deck - out + 1; y <= deck - out + 2; y++) clear(level, new BlockPos(x, y, z));
            set(level, new BlockPos(x, deck - out, z), topping);
            if (topping.is(Blocks.GRASS_BLOCK)) set(level, g, Blocks.DIRT.defaultBlockState());
        }
    }

    private static BlockState stone(int x, int y, int z) {
        double m = hash(x, z, y * 31 + 11);
        return (m < 0.45 ? Blocks.COBBLESTONE : m < 0.7 ? Blocks.MOSSY_COBBLESTONE : m < 0.85 ? Blocks.ANDESITE : Blocks.STONE).defaultBlockState();
    }

    /** Takes away anything natural over the road, never water or somebody's blocks. */
    private static void clear(WorldGenLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (s.isAir() || !s.getFluidState().isEmpty()) return;
        if (s.is(BlockTags.LOGS)) fell(level, p);
        else if (earthen(s) || tree(s) || s.canBeReplaced() || s.getBlock() instanceof SlabBlock || s.is(Blocks.SNOW)) set(level, p, AIR);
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

    /** How likely a main road's column is cobbled: all of it at a town's gate, thinning out; some by a bridge. */
    static double cobbled(RoadNetwork.Road r, int i) {
        if (!r.main()) return 0;
        int fromTown = Integer.MAX_VALUE;
        if (r.startTown() != null) fromTown = i;
        if (r.endTown() != null) fromTown = Math.min(fromTown, r.size() - 1 - i);
        double p = Math.clamp((44 - fromTown) / 36.0, 0, 1);
        for (int k = 1; k <= 14; k++)
            if (i - k >= 0 && r.onBridge()[i - k] || i + k < r.size() && r.onBridge()[i + k]) return Math.max(p, 0.6 * (1 - (k - 1) / 14.0));
        return p;
    }

    private static Paving paving(RoadNetwork.Road r, int i, int x, int z, BlockState under, boolean edge) {
        if (hash(x, z, 8) < cobbled(r, i)) {
            Medieval.Style style = r.startTown() != null && (r.endTown() == null || i < r.size() / 2) ? r.startTown() : r.endTown();
            return cobbles(style, x, z);
        }
        double m = hash(x, z, 2);
        if (under.is(Blocks.RED_SAND) || under.is(BlockTags.TERRACOTTA) || under.is(EarthBlocks.PACKED_RED_SAND))
            return edge && m < 0.5 ? Paving.of(Blocks.RED_SAND, EarthBlocks.RED_SAND_SLAB.get())
                    : Paving.of(EarthBlocks.PACKED_RED_SAND.get(), EarthBlocks.PACKED_RED_SAND_SLAB.get());
        if (under.is(BlockTags.SAND) || under.is(Blocks.SANDSTONE) || under.is(EarthBlocks.PACKED_SAND))
            return m < (edge ? 0.5 : 0.1) ? Paving.of(Blocks.SAND, EarthBlocks.SAND_SLAB.get())
                    : m > 0.93 ? Paving.of(Blocks.COARSE_DIRT, EarthBlocks.COARSE_DIRT_SLAB.get())
                    : Paving.of(EarthBlocks.PACKED_SAND.get(), EarthBlocks.PACKED_SAND_SLAB.get());
        // trodden snow: enough earth and gravel showing through that the road reads against the white
        if (under.is(Blocks.SNOW_BLOCK) || under.is(EarthBlocks.PACKED_SNOW))
            return m > 0.7 ? Paving.of(Blocks.COARSE_DIRT, EarthBlocks.COARSE_DIRT_SLAB.get())
                    : m > 0.55 ? Paving.of(Blocks.GRAVEL, EarthBlocks.GRAVEL_SLAB.get())
                    : Paving.of(EarthBlocks.PACKED_SNOW.get(), EarthBlocks.PACKED_SNOW_SLAB.get());
        if (SmoothGround.rock(under))
            return m < 0.55 ? Paving.of(Blocks.GRAVEL, EarthBlocks.GRAVEL_SLAB.get())
                    : m < 0.8 ? Paving.of(Blocks.COARSE_DIRT, EarthBlocks.COARSE_DIRT_SLAB.get()) : Paving.of(Blocks.COBBLESTONE, Blocks.COBBLESTONE_SLAB);
        // Worn Grass along the edges, full-height earth down the middle (no Trodden Path: its fringe takes the season tint and
        // goes dark; no Dirt Path: lower than its neighbours, it gets dark edge shading)
        if (edge) return new Paving(TrampledPaths.WORN_GRASS.get().defaultBlockState().setValue(TrampledPathBlock.PERSISTENT, true),
                EarthBlocks.COARSE_DIRT_SLAB.get().defaultBlockState());
        return Paving.of(m < 0.45 ? Blocks.COARSE_DIRT : m < 0.7 ? Blocks.ROOTED_DIRT : m < 0.93 ? Blocks.PACKED_MUD : Blocks.GRAVEL,
                m < 0.93 ? EarthBlocks.COARSE_DIRT_SLAB.get() : EarthBlocks.GRAVEL_SLAB.get());
    }

    /** A town's own street stones (Medieval.paving), without the dressed squares. */
    private static Paving cobbles(Medieval.Style style, int x, int z) {
        double m = hash(x, z, 9);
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
                                : Blocks.COARSE_DIRT.defaultBlockState();
                BlockState above = level.getBlockState(g.above());
                if (!above.isAir() && above.canBeReplaced() && above.getFluidState().isEmpty()) set(level, g.above(), AIR);
                set(level, g, s);
                if (s.getBlock() instanceof TrampledPathBlock) soil.add(g);
            }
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
