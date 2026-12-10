package com.mechanical.capital;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

import com.mechanical.capital.CapitalBlocks.AshlarBlock;
import com.mechanical.capital.CapitalBlocks.Paving;

/**
 * Shapes the land on and inside the Capital's wall line to the plan's levels (CapitalPlan), right up to the wall: each
 * column stands at the ground {@link CapitalRing#ground} gives it (the city's base plus its level), and the river is dug
 * out and filled. Where a terrace stands over its neighbour (or over the river) its edge is a retaining wall of ashlar
 * under a coping. Open land (ground, green) is moved off its level by {@link CapitalRelief}: grassy banks where open terraces
 * meet (a stone or bare earth now and then on their steps), a glacis up to the castle and gentle rises; a step of one block
 * there is grass, two or more a retaining wall, so a wall sinks into a bank a block at a time. Streets, squares and quays are paved
 * ({@link #paving}): fan setts on the main streets, cobbles on the rest, flagstones on squares (inside a cobbled band) and
 * quays, with a flush coping kerb where a straight edge meets grass; slanting edges thin out into the grass in mossy stones.
 * Where a street or square crosses a terrace edge, its columns follow the way up laid there ({@link CapitalWays}): a ramp
 * or stair floor between side walls, which take the terrace edges' ashlar and coping. Last, the bridges over the river
 * ({@link CapitalBridges}) write their share of the chunk.
 */
final class CapitalGround {
    static final int BED = 5;
    private static final CapitalPlan PLAN = CapitalPlan.PLAN;
    private static final int QUAY = PLAN.kinds.indexOf("quay"), STREET = PLAN.kinds.indexOf("street"), MAIN = PLAN.kinds.indexOf("main_street"),
            SQUARE = PLAN.kinds.indexOf("square"), GROUND = PLAN.kinds.indexOf("ground"), GREEN = PLAN.kinds.indexOf("green"),
            BUILDING = PLAN.kinds.indexOf("building"), WATER = PLAN.kinds.indexOf("water"), PIER = PLAN.kinds.indexOf("pier"),
            LANE = -2; // not a plan kind: a city block's lane (CapitalHouses)
    /**
     * Each district's plot ground, fill then border, by district index: the vanilla terracotta or concrete (Packed Mud for the harbour) nearest its roofs
     * on the drawing (scripts/gen_capital_map.py), the border darker so neighbouring plots read apart.
     */
    static final BlockState[][] PLOT = new BlockState[PLAN.districts.size()][];
    /** Plan blocks of the landmarks standing on plots: a marker post goes up there. */
    private static final java.util.Set<Long> MARKS = new java.util.HashSet<>();

    static {
        var T = Blocks.DYED_TERRACOTTA;
        var C = Blocks.CONCRETE;
        java.util.Map<String, Block[]> m = java.util.Map.of(
                "common", new Block[] {Blocks.TERRACOTTA, T.red()},
                "castle", new Block[] {Blocks.STONE_BRICKS, Blocks.COBBLESTONE}, // stands in for the test only: shape() lays the castle's flagstones and coping (castlePlot)
                "noble", new Block[] {C.white(), C.lightGray()},
                "scholar", new Block[] {T.lightBlue(), T.blue()},
                "craft", new Block[] {T.lime(), T.green()},
                "east", new Block[] {T.yellow(), T.orange()},
                "harbour", new Block[] {Blocks.PACKED_MUD, T.gray()}, // light grey terracotta is closer but reads pink, like common
                "slum", new Block[] {T.brown(), T.black()},
                "magic", new Block[] {T.magenta(), T.purple()});
        m.forEach((d, b) -> PLOT[PLAN.districts.indexOf(d)] = new BlockState[] {b[0].defaultBlockState(), b[1].defaultBlockState()});
        for (CapitalPlan.Landmark l : PLAN.landmarks) if (PLAN.plotDistrict(l.x(), l.z()) >= 0) MARKS.add(key(l.x(), l.z()));
    }

    private static final int CASTLE = PLAN.districts.indexOf("castle");

    /** The small squares' wells (scripts/gen_capital_map.py, "small squares with wells"): plan x, z of each round plot's middle. */
    static final int[][] WELLS = {{-455, -170}, {-300, -160}, {55, -115}, {-430, 405}, {-170, 405}, {300, -125}, {470, 235}, {90, 235}, {390, -480}, {-60, -150}};
    /** How far round a well's middle its plot reaches (the drawing's 4.5 and its outline). */
    static final double WELL_R = 5.6;

    /** The well whose round plot holds plan (x, z): {dx, dz, index} from its middle; null off every well. */
    static int @org.jspecify.annotations.Nullable [] well(int x, int z) {
        for (int i = 0; i < WELLS.length; i++) {
            int dx = x - WELLS[i][0], dz = z - WELLS[i][1];
            if (dx * dx + dz * dz <= WELL_R * WELL_R) return new int[] {dx, dz, i};
        }
        return null;
    }

    /**
     * A small square's well at world column (x, z), dx, dz from its middle, the square's paving at y s: a shaft of ashlar
     * down to the water, a kerb of coping round it (stairs on the open sides), two oak posts carrying the windlass with its
     * chain, under a little gabled roof of tiles running out over the posts; a bucket set down by the kerb.
     */
    private static void wellColumn(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int s, int z, int dx, int dz, int i) {
        int ax = Math.abs(dx), az = Math.abs(dz);
        if (ax > 2 || az > 2) return;
        CapitalBlocks.Tiles tiles = i % 3 == 0 ? CapitalBlocks.UMBER_TILES : CapitalBlocks.RED_TILES;
        BlockState stairs = tiles.stairs().get().defaultBlockState(), coping = CapitalBlocks.COPING.get().defaultBlockState();
        java.util.function.BiConsumer<Integer, BlockState> put = (y, st) -> level.setBlock(p.set(x, y, z), st, Block.UPDATE_CLIENTS);
        if (ax <= 1 && az <= 1) {
            if (ax == 0 && az == 0) { // the shaft: water three deep over a mossy floor, open up to the windlass
                put.accept(s - 4, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
                for (int y = s - 3; y <= s; y++) put.accept(y, Blocks.WATER.defaultBlockState());
                put.accept(s + 1, Blocks.AIR.defaultBlockState());
                put.accept(s + 2, Blocks.IRON_CHAIN.defaultBlockState());
                put.accept(s + 3, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X));
            } else {
                for (int y = s - 4; y <= s; y++) put.accept(y, AshlarBlock.at(CapitalBlocks.ASHLAR_MOSSY.get().defaultBlockState(), p.set(x, y, z)));
                if (az == 0) { // east and west: the posts
                    put.accept(s + 1, AshlarBlock.at(CapitalBlocks.ASHLAR.get().defaultBlockState(), p.set(x, s + 1, z)));
                    put.accept(s + 2, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
                    put.accept(s + 3, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
                } else put.accept(s + 1, ax == 0 ? CapitalWall.stairs(CapitalBlocks.COPING_STAIRS.get().defaultBlockState(), dz < 0 ? Direction.SOUTH : Direction.NORTH, false) : coping);
            }
        }
        // the roof along x over the posts: eaves a block out on each side, a ridge of tiles capped by a slab
        if (az == 2) put.accept(s + 3, CapitalWall.stairs(stairs, dz < 0 ? Direction.SOUTH : Direction.NORTH, false));
        else if (az == 1) put.accept(s + 4, CapitalWall.stairs(stairs, dz < 0 ? Direction.SOUTH : Direction.NORTH, false));
        else {
            put.accept(s + 4, tiles.full().get().defaultBlockState());
            put.accept(s + 5, tiles.slab().get().defaultBlockState());
        }
        if (dx == 1 && dz == 2) put.accept(s + 1, CapitalFurniture.of("temple_bucket", Direction.NORTH, 0));
    }

    /**
     * A castle plot's ground at plan (x, z), world (wx, wz): flagstones like the castle's own paving, coped where it meets
     * the ground off it; null (grass) where a tower's plot reaches out over the bailey's edge onto the hill, so no stone
     * patch stands on the green slope.
     */
    private static @org.jspecify.annotations.Nullable BlockState castlePlot(int x, int z, int wx, int wz) {
        if (PLAN.district(x, z) != CASTLE) return null;
        if (PLAN.plotBorder(x, z)) return CapitalBlocks.COPING.get().defaultBlockState();
        return CapitalBlocks.paving(Paving.FLAG, CapitalRelief.hash(wx, wz) < 0.11 ? 1 : 0, new BlockPos(wx, 0, wz));
    }

    private static long key(int x, int z) {
        return (long) x << 32 ^ (z & 0xffffffffL);
    }

    /** How far round a column the paving looks for the unpaved ground at its edge. */
    private static final int R = 6;
    private static final SimplexNoise WORN = new SimplexNoise(net.minecraft.util.RandomSource.create(2401)),
            MOSS = new SimplexNoise(net.minecraft.util.RandomSource.create(2402)), FINE = new SimplexNoise(net.minecraft.util.RandomSource.create(2403));

    private final CapitalRing ring;
    private final BlockPos centre;

    CapitalGround(CapitalRing ring, BlockPos centre) {
        this.ring = ring;
        this.centre = centre;
    }

    /** Shapes chunk c of level (being generated, or loaded). */
    void shape(WorldGenLevel level, ChunkPos c) {
        int bx = c.getMinBlockX() - 1, bz = c.getMinBlockZ() - 1, base = ring.base();
        // the top block per column over the chunk and a one-block border; 0 left alone, 1 land, 2 water
        int[][] floor = new int[18][18];
        byte[][] what = new byte[18][18];
        BlockState[][] pave = paving(bx, bz);
        CapitalWays.Col[][] way = new CapitalWays.Col[18][18];
        boolean[][] bank = new boolean[18][18], rock = new boolean[18][18];
        byte[][] wild = new byte[18][18]; // 1 open ground, 2 green: plants grow
        boolean[][] parapetSlab = new boolean[18][18], moved = new boolean[18][18], mark = new boolean[18][18], pier = new boolean[18][18];
        BlockState[][] plot = new BlockState[18][18];
        for (int u = 0; u < 18; u++)
            for (int v = 0; v < 18; v++) {
                int lx = bx + u - centre.getX(), lz = bz + v - centre.getZ();
                int[] p = ring.planPoint(lx, lz);
                if (p == null) continue;
                floor[u][v] = ring.ground(lx, lz) - 1;
                what[u][v] = (byte) (CapitalRing.planWet(p) ? 2 : 1);
                pier[u][v] = PLAN.kind(p[0], p[1]) == PIER;
                boolean built = CapitalHouses.HOUSES.built(p[0], p[1]); // a city block's land: flat at its level, yard round its houses
                boolean hq = CapitalHouses.HOUSES.harbourQuay(p[0], p[1]) || CapitalHouses.HOUSES.lane(p[0], p[1]); // the harbour's quay, a lane: flat, paved
                int off = built || hq || CapitalParade.in(p[0], p[1]) ? 0 : CapitalRelief.RELIEF_MAP.lift(p[0], p[1]); // 0 off open land, near the wall and on the parade
                floor[u][v] += off;
                moved[u][v] = off != 0;
                bank[u][v] = CapitalRelief.RELIEF_MAP.onBank(p[0], p[1]);
                rock[u][v] = CapitalRelief.RELIEF_MAP.hill(p[0], p[1]); // the guild's hill: where it must step, living rock, not a mason's wall
                int pd = PLAN.plotDistrict(p[0], p[1]);
                if (built) plot[u][v] = CapitalHouses.yard(bx + u, bz + v);
                else if (well(p[0], p[1]) != null) plot[u][v] = CapitalBlocks.paving(Paving.FLAG, wear(bx + u, bz + v, 2, 0.2, 0.5), new BlockPos(bx + u, 0, bz + v));
                else if (pd >= 0 && off == 0 && !CapitalCathedral.plot(p[0], p[1]) && !CapitalTemple.plot(p[0], p[1]) && !CapitalLibrary.plot(p[0], p[1]) && !CapitalMarket.plot(p[0], p[1]) && !CapitalCrafts.plot(p[0], p[1]) && !CapitalEastMarket.plot(p[0], p[1]) && !CapitalBank.plot(p[0], p[1]) && !CapitalOrders.plot(p[0], p[1]) && !CapitalArena.plot(p[0], p[1]) && !CapitalInns.plot(p[0], p[1]) && !CapitalBarracks.plot(p[0], p[1]) && !CapitalPrison.plot(p[0], p[1]) && !CapitalStables.plot(p[0], p[1]) && !CapitalNobles.plot(p[0], p[1]) && !CapitalSlum.plot(p[0], p[1]) && !CapitalForecourt.plot(p[0], p[1])) { // a plot's part the glacis moved (castle towers' feet) stays grass, not stepped colour
                    plot[u][v] = pd == CASTLE ? castlePlot(p[0], p[1], bx + u, bz + v) : PLOT[pd][PLAN.plotBorder(p[0], p[1]) ? 1 : 0];
                    mark[u][v] = plot[u][v] != null && MARKS.contains(key(p[0], p[1]));
                }
                if (!built && !hq && CapitalRelief.RELIEF_MAP.wild(p[0], p[1])) wild[u][v] = (byte) (PLAN.kind(p[0], p[1]) == GREEN ? 2 : 1);
                CapitalWays.Col w = what[u][v] == 1 ? CapitalWays.WAYS.at(p[0], p[1]) : null;
                if (w == null) continue;
                way[u][v] = w;
                int r = base + (w.y2() >> 1);
                if (w.type() != CapitalWays.WALL) floor[u][v] = r;
                else if (floor[u][v] < r) { // a side wall stands a parapet over the way's floor (a half more over a slab), else is coped flush with the terrace
                    floor[u][v] = r + 1;
                    parapetSlab[u][v] = (w.y2() & 1) == 1;
                }
            }
        BlockState ashlar = CapitalBlocks.ASHLAR.get().defaultBlockState(), grass = Blocks.GRASS_BLOCK.defaultBlockState(), coping = CapitalBlocks.COPING.get().defaultBlockState();
        BlockState dirt = Blocks.DIRT.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(), at = new BlockPos.MutableBlockPos();
        // a chunk being generated keeps only its _WG heightmaps up to date as blocks change, a loaded one the others
        boolean live = level.getChunk(c.x(), c.z()) instanceof LevelChunk;
        Heightmap.Types floorMap = live ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.OCEAN_FLOOR_WG, skyMap = live ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.WORLD_SURFACE_WG;
        for (int u = 1; u < 17; u++)
            for (int v = 1; v < 17; v++) {
                if (what[u][v] == 0) continue;
                int X = bx + u, Z = bz + v, s = floor[u][v];
                boolean wet = what[u][v] == 2;
                // the lowest shaped neighbour across a side: a terrace's foot or the river's bed (the wall stands at the line)
                int low = s, high = s;
                boolean soft = moved[u][v]; // a block's step on moved land (a bank, relief) is grass; two or more is walled
                if (!wet) for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                    if (what[u + d[0]][v + d[1]] != 0) {
                        int f = floor[u + d[0]][v + d[1]];
                        low = Math.min(low, f);
                        high = Math.max(high, f);
                        soft |= f < s && moved[u + d[0]][v + d[1]];
                    }
                CapitalWays.Col w = way[u][v];
                boolean edge = w != null ? w.type() == CapitalWays.WALL : low < s - (soft ? 1 : 0);
                int top = level.getHeight(floorMap, X, Z) - 1, sky = level.getHeight(skyMap, X, Z) - 1;
                for (int y = sky; y > s; y--) if (!level.getBlockState(p.set(X, y, Z)).isAir()) level.setBlock(p, air, Block.UPDATE_CLIENTS);
                // filled up from the old top, or three under a cut so no cave opens beneath it
                for (int y = Math.min(top + 1, s - 3); y < s; y++) level.setBlock(p.set(X, y, Z), dirt, Block.UPDATE_CLIENTS);
                boolean crag = edge && w == null && rock[u][v];
                BlockState cap = wet ? Blocks.GRAVEL.defaultBlockState() : crag ? outcrop(X, Z, grass) : edge ? coping : w != null ? wayTop(w, X, Z, false, at) : pave[u][v] != null ? pave[u][v]
                        : plot[u][v] != null ? plot[u][v] : bank[u][v] && low < s ? outcrop(X, Z, grass) : grass;
                level.setBlock(p.set(X, s, Z), cap, Block.UPDATE_CLIENTS);
                if (w != null && w.type() == CapitalWays.FLOOR && (w.y2() & 1) == 1) level.setBlock(p.set(X, s + 1, Z), wayTop(w, X, Z, true, at), Block.UPDATE_CLIENTS);
                if (mark[u][v] && cap == plot[u][v]) level.setBlock(p.set(X, s + 1, Z), Blocks.LODESTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                if (parapetSlab[u][v]) level.setBlock(p.set(X, s + 1, Z), CapitalBlocks.COPING_SLAB.get().defaultBlockState(), Block.UPDATE_CLIENTS);
                if (edge) for (int y = low + 1; y < s; y++) level.setBlock(p.set(X, y, Z), crag ? rock(X, y, Z) : AshlarBlock.at(ashlar, p.set(X, y, Z)), Block.UPDATE_CLIENTS);
                if (cap == grass && !edge && w == null && wild[u][v] != 0) {
                    BlockState plant = plant(X, Z, wild[u][v] == 2, low < s || high > s);
                    if (plant != null) {
                        level.setBlock(p.set(X, s + 1, Z), plant, Block.UPDATE_CLIENTS);
                        if (plant.hasProperty(DoublePlantBlock.HALF))
                            level.setBlock(p.set(X, s + 2, Z), plant.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
                    }
                }
                if (wet) for (int y = s + 1; y < base; y++) level.setBlock(p.set(X, y, Z), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
                int[] wl = what[u][v] == 1 && w == null ? well(bx + u - centre.getX(), bz + v - centre.getZ()) : null;
                if (wl != null) wellColumn(level, p, X, s, Z, wl[0], wl[1], wl[2]);
            }
        CapitalBridges.BRIDGES.shape(level, c, centre, base);
        CapitalHouses.HOUSES.shape(level, c, centre, base);
        CapitalHarbour.HARBOUR.shape(level, c, centre, base);
        CapitalParade.shape(level, c, centre, base);
        CapitalStreetLife.LIFE.shape(level, c, centre, base);
        CapitalGroves.shape(level, c, centre, base);
    }

    private static final Block[] FLOWERS = {Blocks.POPPY, Blocks.DANDELION, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.AZURE_BLUET,
            Blocks.ALLIUM, Blocks.LILY_OF_THE_VALLEY, Blocks.RED_TULIP, Blocks.WHITE_TULIP};

    /**
     * What grows on open grass at world x, z (null: nothing): short grass on about a fifth, more along a step's edge to
     * soften it, now and then tall grass, a fern or a bush; flowers in patches (thick in parks, rare on open ground), one
     * kind to a patch with a few strays. By position alone, so every chunk agrees.
     */
    private static @org.jspecify.annotations.Nullable BlockState plant(int x, int z, boolean park, boolean step) {
        double r = CapitalRelief.hash(x, z), kind = CapitalRelief.hash(x + 7919, z - 104729);
        double patch = MOSS.get(x / 9.0 + 300, z / 9.0 - 41);
        if (patch > (park ? 0.3 : 0.62) && r < (park ? 0.4 : 0.18)) {
            int f = (int) ((WORN.get(x / 40.0 + 500, z / 40.0) + 1) / 2 * FLOWERS.length);
            if (kind < 0.2) f = (int) (kind * 5 * FLOWERS.length);
            return FLOWERS[Math.clamp(f, 0, FLOWERS.length - 1)].defaultBlockState();
        }
        if (r > (step ? 0.45 : 0.2) + (park ? 0.05 : 0)) return null;
        return (kind < 0.8 ? Blocks.SHORT_GRASS : kind < 0.88 ? Blocks.TALL_GRASS : kind < 0.94 ? Blocks.FERN : kind < 0.97 ? Blocks.LARGE_FERN : Blocks.BUSH).defaultBlockState();
    }

    /** Living rock at world x, y, z: stone and andesite in broad beds, cobbles and moss where it has broken up. */
    static BlockState rock(int x, int y, int z) {
        double bed = MOSS.get(x / 11.0 + 9.1, z / 11.0 + y * 0.35), f = CapitalRelief.hash(x * 31 + y, z * 17 - y);
        return (f < 0.08 ? Blocks.MOSSY_COBBLESTONE : f < 0.2 ? Blocks.COBBLESTONE : bed > 0.25 ? Blocks.ANDESITE : bed < -0.55 ? Blocks.TUFF : Blocks.STONE).defaultBlockState();
    }

    /** A bank's step at world x, z: now and then a stone or a patch of bare earth showing through the grass. */
    private static BlockState outcrop(int x, int z, BlockState grass) {
        double n = MOSS.get(x / 5.0 + 71.3, z / 5.0 - 18.9) + FINE.get(x / 2.0, z / 2.0) * 0.2;
        return n > 0.72 ? Blocks.STONE.defaultBlockState() : n > 0.58 ? Blocks.COARSE_DIRT.defaultBlockState() : grass;
    }

    /** The top of way column w at world x, z: a stair facing up the way, else its paving (the slab over it at an odd half). */
    private static BlockState wayTop(CapitalWays.Col w, int x, int z, boolean slab, BlockPos.MutableBlockPos at) {
        if (w.type() == CapitalWays.RISER) {
            Direction up = w.ax() > 0 ? Direction.EAST : w.ax() < 0 ? Direction.WEST : w.az() > 0 ? Direction.SOUTH : Direction.NORTH;
            return CapitalWall.stairs(CapitalBlocks.COPING_STAIRS.get().defaultBlockState(), up, false);
        }
        Paving k = w.kind() == CapitalWays.Kind.RAMP ? Paving.FAN : w.kind() == CapitalWays.Kind.STAIR ? Paving.COBBLE : Paving.FLAG;
        int wear = wear(x, z, w.in(), 0, w.kind() == CapitalWays.Kind.SQUARE ? 0.5 : 0.8);
        return slab ? CapitalBlocks.fanSlab(wear, at.set(x, 0, z)) : CapitalBlocks.paving(k, wear, at.set(x, 0, z));
    }

    private static boolean edgeKind(int k) {
        return k == GROUND || k == GREEN || k == BUILDING;
    }

    /** Whether the paved column at (i, j) of k lies on a straight edge running along x or z for two blocks each way. */
    private static boolean straight(int[][] k, int i, int j) {
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            if (!edgeKind(k[i + d[0]][j + d[1]])) continue;
            int px = d[1], pz = d[0]; // along the edge
            boolean run = true;
            for (int t = -2; t <= 2 && run; t++)
                run = !edgeKind(k[i + px * t][j + pz * t]) && edgeKind(k[i + px * t + d[0]][j + pz * t + d[1]]);
            if (run) return true;
        }
        return false;
    }

    private static boolean unpaved(int k) {
        return k == GROUND || k == GREEN || k == BUILDING || k == WATER;
    }

    /**
     * The top block of each paved column of the chunk whose corner (with its one-block border) is world bx, bz, by (u, v);
     * null where it is not paved. Each column's wear comes from how far it lies from the unpaved ground and how much of
     * that is round it (a quiet corner), so the edges follow the plan's curves.
     */
    private BlockState[][] paving(int bx, int bz) {
        int n = 18 + 2 * R, ox = bx - R - centre.getX(), oz = bz - R - centre.getZ();
        int[][] k = new int[n][n];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++) k[i][j] = CapitalHouses.HOUSES.harbourQuay(ox + i, oz + j) ? QUAY : CapitalHouses.HOUSES.lane(ox + i, oz + j) ? LANE : CapitalRelief.turf(PLAN, ox + i, oz + j) ? GROUND : PLAN.kind(ox + i, oz + j);
        BlockState[][] out = new BlockState[18][18];
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int u = 0; u < 18; u++)
            for (int v = 0; v < 18; v++) {
                int i = u + R, j = v + R, kind = k[i][j];
                if (kind != STREET && kind != MAIN && kind != SQUARE && kind != QUAY && kind != LANE) continue;
                boolean kerb = false;
                for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int kk = k[i + d[0]][j + d[1]];
                    kerb |= kk == GROUND || kk == GREEN || kk == BUILDING;
                }
                if (kerb && kind != LANE) { // a lane runs into its yards without a kerb
                    if (straight(k, i, j)) {
                        out[u][v] = CapitalBlocks.COPING.get().defaultBlockState();
                        continue;
                    }
                    // a slanting or broken edge has no kerb: mossy stones thinning out into the grass, not a stair of coping
                    if (FINE.get((bx + u) / 2.0, (bz + v) / 2.0) < -0.15) continue;
                    Paving ek = kind == MAIN ? Paving.FAN : kind == QUAY ? Paving.FLAG : Paving.COBBLE;
                    out[u][v] = CapitalBlocks.paving(ek, 2, at.set(bx + u, 0, bz + v));
                    continue;
                }
                double dist = R + 1;
                int round = 0; // unpaved columns in the 7 x 7 round it
                for (int a = -R; a <= R; a++)
                    for (int b = -R; b <= R; b++)
                        if (unpaved(k[i + a][j + b])) {
                            dist = Math.min(dist, Math.sqrt(a * a + b * b));
                            if (Math.abs(a) <= 3 && Math.abs(b) <= 3) round++;
                        }
                Paving pk = kind == MAIN ? Paving.FAN : kind == STREET ? Paving.COBBLE : kind == SQUARE && dist <= 3 ? Paving.COBBLE : Paving.FLAG;
                double traffic = kind == MAIN || kind == STREET ? 0.8 : kind == SQUARE || kind == LANE ? 0.5 : 0.3;
                out[u][v] = paving(pk, bx + u, bz + v, dist, round / 49.0 * (kind == LANE ? 0.3 : 1), traffic, at); // a lane is narrow, not a quiet corner
            }
        return out;
    }

    /**
     * Paving of kind k at world x, z, dist blocks from the unpaved ground with share {@code quiet} of the 7 x 7 round it
     * unpaved: mossy in patches near edges and in corners, worn in smooth runs where the traffic goes (the middle, by
     * {@code traffic}), plain elsewhere. The variants share their stones, so the patches meet without a seam.
     */
    static BlockState paving(Paving k, int x, int z, double dist, double quiet, double traffic, BlockPos.MutableBlockPos at) {
        return CapitalBlocks.paving(k, wear(x, z, dist, quiet, traffic), at.set(x, 0, z));
    }

    /** The wear (0 plain, 1 worn, 2 mossy) {@link #paving} gives. */
    static int wear(int x, int z, double dist, double quiet, double traffic) {
        double fine = FINE.get(x / 3.0, z / 3.0) * 0.25;
        double moss = MOSS.get(x / 7.0, z / 7.0) + fine + quiet * 1.6;
        double worn = WORN.get(x / 12.0, z / 12.0) + fine + traffic * Math.clamp((dist - 1.5) / 4, 0, 1);
        return moss > 0.8 ? 2 : worn > 0.6 ? 1 : 0;
    }
}
