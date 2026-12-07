package com.mechanical.capital;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Magic Guild on its own hill west in the Capital (docs/capital-plan.md, "Magic Guild: bygget"): one very tall tower in
 * three narrowing stages under a violet spire, in the middle of a square of four ranges with a tower on each corner and the
 * gate through the east range, towards the town. It is built with the castle's own builders (CapitalCastle's halls, towers
 * and roofs) in the guild's look: pale stone, violet tiles and silver.
 */
final class CapitalMageGuild {
    /** The hill's middle (the plan's landmark 14), where the great tower stands. */
    static final int CX = -470, CZ = 8;
    /** The square: its outer faces lie H from the middle, the ranges are D deep, the corner towers stand T out. */
    static final int H = 49, D = 15, T = 42;
    private static final double[] STAGE_R = {13.3, 10.8, 8.3};
    /** The stages' tops over the hill's floor: every eighth is a floor, so the stair runs through them all. */
    private static final int[] STAGE_TOP = {40, 72, 104};

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final CapitalCastle c;
    /** The hill's floor (the plan's level +30): the paving's y. */
    private final int g;

    /** The plan's levels of the hill's top and of the town at its foot. */
    static final int TOP = 30, FOOT = 14;

    private CapitalMageGuild(CapitalCastle c) {
        this.c = c;
        g = c.town + 6;
    }

    private static boolean solids;

    static List<CapitalCastle.Part> parts() {
        synchronized (CapitalCastle.SOLIDS) {
            if (!solids) { // no window of a range looks into a tower
                for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) CapitalCastle.SOLIDS.add(new double[] {CX + sx * T, CZ + sz * T, 10.3});
                solids = true;
            }
        }
        List<CapitalCastle.Part> list = new ArrayList<>();
        list.add(part("guild hill", CX - 150, CZ - 150, CX + 150, CZ + 150, CapitalMageGuild::hill));
        list.add(part("guild ranges", CX - H - 8, CZ - H - 8, CX + H + 8, CZ + H + 8, CapitalMageGuild::ranges));
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) {
                int tx = CX + sx * T, tz = CZ + sz * T;
                list.add(part("guild corner tower " + sx + " " + sz, tx - 16, tz - 16, tx + 16, tz + 16, m -> m.corner(tx, tz)));
            }
        list.add(part("guild great tower", CX - 22, CZ - 22, CX + 22, CZ + 22, CapitalMageGuild::great));
        list.add(part("guild court", CX - H, CZ - H, CX + H, CZ + H, CapitalMageGuild::court));
        list.add(part("guild grounds", CX - 92, CZ - 72, CX + 72, CZ + 72, CapitalMageGuild::grounds));
        list.add(part("guild rooms", CX - H - 4, CZ - H - 4, CX + H + 4, CZ + H + 4, m -> new CapitalCastleRooms(m.c).guild(m.g, CX, CZ, H, D, T - 9)));
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) {
                int fx = sx, fz = sz;
                list.add(part("guild corner rooms " + sx + " " + sz, CX + sx * T - 12, CZ + sz * T - 12, CX + sx * T + 12, CZ + sz * T + 12, m -> m.cornerRooms(fx, fz)));
            }
        list.add(part("guild tower rooms", CX - 16, CZ - 16, CX + 16, CZ + 16, CapitalMageGuild::floors));
        return list;
    }

    /** A part of the guild: built in the guild's look, whatever the thread built before. */
    private static CapitalCastle.Part part(String name, int x0, int z0, int x1, int z1, java.util.function.Consumer<CapitalMageGuild> build) {
        return new CapitalCastle.Part(name, x0, z0, x1, z1, c -> {
            CapitalCastle.LOOK.set(CapitalCastle.Looks.ARCANE);
            try {
                build.accept(new CapitalMageGuild(c));
            } finally {
                CapitalCastle.LOOK.remove();
            }
        });
    }

    // ------------------------------------------------------------------------------------------------ the hill

    private static final Block[] DRIFTS = {Blocks.ALLIUM, Blocks.CORNFLOWER, Blocks.AZURE_BLUET, Blocks.LILY_OF_THE_VALLEY, Blocks.OXEYE_DAISY};

    /**
     * What makes the hill (CapitalRelief.hill) a hill and not a mound of turf: crags of living rock breaking out of its fall
     * (rounded masses up to six blocks, moss on their heads), trees in loose groves on the slopes and a few alone, bushes,
     * ferns and lilac under them, flowers in drifts of one kind. Only on the hill's open land, clear of paving, ways and plots.
     */
    private void hill() {
        CapitalRelief rel = CapitalRelief.RELIEF_MAP;
        CapitalSink.When onGrass = (level, pos) -> level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK) && level.getBlockState(pos).isAir();
        CapitalSink.When plant = (level, pos) -> !level.getBlockState(pos).isAir() && level.getBlockState(pos).canBeReplaced();
        for (int x = CX - 150; x <= CX + 150; x++)
            for (int z = CZ - 150; z <= CZ + 150; z++) {
                if (!slope(x, z)) continue;
                int top = CapitalPlan.PLAN.level(x, z) + rel.lift(x, z), y = c.town - 24 + top;
                double way = footpath(x, z);
                if (way < 1.7 + CapitalCastle.noise(x, z, 3, 72) * 0.9) { // a footpath down to the town: bare earth trodden into the turf, no rock or growth on it
                    c.set(x, y, z, (way < 1.3 ? com.mechanical.EarthBlocks.TRODDEN_EARTH.get() : Blocks.COARSE_DIRT).defaultBlockState());
                    c.w.setIf(x, y + 1, z, Blocks.AIR.defaultBlockState(), plant);
                    c.w.setIf(x, y + 2, z, Blocks.AIR.defaultBlockState(), plant);
                    continue;
                }
                int crag = rel.hill(x, z) && way > 3 ? crag(x, z, top) : 0;
                if (crag > 0) {
                    for (int yy = y; yy < y + crag; yy++) c.set(x, yy, z, CapitalGround.rock(x, yy, z));
                    long r = CapitalCastle.hash(x, 45, z) % 10;
                    if (r < 3) c.set(x, y + crag, z, Blocks.MOSS_CARPET.defaultBlockState());
                    else c.w.setIf(x, y + crag, z, Blocks.AIR.defaultBlockState(), plant);
                    c.w.setIf(x, y + crag + 1, z, Blocks.AIR.defaultBlockState(), plant);
                    continue;
                }
                long r = CapitalCastle.hash(x, 46, z) % 1000;
                Block flower = DRIFTS[(int) (CapitalCastle.noise(x, z, 30, 47) * 0.999 * DRIFTS.length)];
                if (CapitalCastle.noise(x, z, 11, 44) > 0.64 && r < 380) c.w.setIf(x, y + 1, z, flower.defaultBlockState(), onGrass);
                else if (r < 22) c.w.setIf(x, y + 1, z, CapitalCastle.leaves(r % 3 == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : r % 3 == 1 ? Blocks.AZALEA_LEAVES : Blocks.OAK_LEAVES), onGrass);
                else if (r < 34) {
                    c.w.setIf(x, y + 1, z, Blocks.LILAC.defaultBlockState(), (level, pos) -> onGrass.test(level, pos) && level.getBlockState(pos.above()).isAir());
                    c.w.setIf(x, y + 2, z, Blocks.LILAC.defaultBlockState().setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER),
                            (level, pos) -> level.getBlockState(pos.below()).is(Blocks.LILAC) && level.getBlockState(pos).isAir());
                } else if (r < 90) c.w.setIf(x, y + 1, z, Blocks.FERN.defaultBlockState(), onGrass);
                else if (r >= 994 && top < TOP - 2) c.set(x, y + 1, z, (r % 2 == 0 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE).defaultBlockState()); // a stone rolled down
            }
        // a few great trees of the guild's own, not a wood: one every forty degrees round the hill where there is room, the gate's road between two
        for (int i = 0; i < 9; i++) {
            double ang = Math.toRadians(20 + i * 40);
            for (double rr = 62; rr < 114; rr += 2) {
                int x = CX + (int) Math.round(Math.cos(ang) * rr), z = CZ + (int) Math.round(Math.sin(ang) * rr), dx = Math.abs(x - CX), dz = Math.abs(z - CZ);
                if (Math.min(Math.hypot(Math.max(dx - H, 0), Math.max(dz - H, 0)), Math.hypot(dx - T, dz - T) - 10) < 15) continue; // clear of walls and towers
                if (x < CX - 54 && dz < 52) continue; // and of the gardens on the west terrace
                if (footpath(x, z) < 6) continue; // and of the footpaths
                boolean room = true;
                for (int[] d : new int[][] {{0, 0}, {4, 0}, {-4, 0}, {0, 4}, {0, -4}}) room &= slope(x + d[0], z + d[1]);
                if (!room) continue;
                long r = CapitalCastle.hash(i, 48, 7);
                moonTree(x, c.town - 24 + CapitalPlan.PLAN.level(x, z) + rel.lift(x, z) + 1, z, 0.5 + 0.22 * (r % 100) / 100.0, r);
                break;
            }
        }
    }

    /** The footpaths' lines from the walk round the walls down to the streets that pass the hill's foot north-east and south-east, as offsets from the guild's middle. */
    private static final int[][][] PATHS = {{{8, 57}, {34, 62}, {62, 68}, {78, 76}, {92, 74}, {106, 66}}, {{4, -57}, {28, -64}, {50, -80}, {66, -92}, {84, -100}}};

    /** How far (x, z) lies from the nearest footpath's line, the line wandering a little as trodden paths do. */
    static double footpath(int x, int z) {
        double px = x - CX + (CapitalCastle.noise(x, z, 13, 70) - 0.5) * 7, pz = z - CZ + (CapitalCastle.noise(x, z, 13, 71) - 0.5) * 7, best = 1e9;
        for (int[][] path : PATHS)
            for (int i = 0; i + 1 < path.length; i++) {
                double ax = path[i][0], az = path[i][1], bx = path[i + 1][0] - ax, bz = path[i + 1][1] - az;
                double t = Math.clamp(((px - ax) * bx + (pz - az) * bz) / (bx * bx + bz * bz), 0, 1);
                best = Math.min(best, Math.hypot(px - ax - bx * t, pz - az - bz * t));
            }
        return best;
    }

    /** One of the guild's trees: silver bark veined with light, violet leaves alight from within where it blossoms, motes falling from them. */
    private void moonTree(int x, int y, int z, double scale, long seed) {
        c.tree(x, y, z, scale, seed, CapitalBlocks.MOONWOOD.get(), CapitalBlocks.MOONWOOD.get(), CapitalBlocks.MOONLEAF.get(), CapitalBlocks.MOONLEAF_BLOOM.get(), false);
    }

    // ------------------------------------------------------------------------------------------------ the grounds

    private static BlockState fx(String name, Direction f, int part) {
        return CapitalFurniture.of(name, f, part);
    }

    /** A jointed piece (bench, planter) of n blocks from (x, z) stepping along {@code step}, its front looking f, standing on y. */
    private void run(int x, int y, int z, Direction step, int n, String name, Direction f) {
        boolean leftFirst = step == f.getClockWise();
        for (int i = 0; i < n; i++)
            c.set(x + step.getStepX() * i, y, z + step.getStepZ() * i, fx(name, f, n == 1 ? 0 : i > 0 && i < n - 1 ? 2 : (i == 0) == leftFirst ? 1 : 3));
    }

    private void tall(int x, int y, int z, String name, Direction f, int n) {
        for (int k = 0; k < n; k++) c.set(x, y + k, z, fx(name, f, k));
    }

    /**
     * The court round the great tower: rings of dressed stone, violet tile and runed silver in the paving round its foot
     * with eight crystals set flush in the silver (sparks climb from them), walks of dressed stone from the tower's doors
     * to the ranges, silver lines out to the corners; in the corners two round pools with a crystal on a stone in the
     * water and two of the guild's trees in stone-kerbed beds; benches looking to the tower, lamps by the walks.
     */
    private void court() {
        BlockState dressed = CapitalBlocks.ARCANE_DRESSED.get().defaultBlockState(), silver = CapitalBlocks.ARCANE_SILVERED.get().defaultBlockState(),
                tile = CapitalBlocks.ARCANE_TILE.get().defaultBlockState(), crystal = CapitalBlocks.ARCANE_CRYSTAL.get().defaultBlockState(),
                kerb = CapitalBlocks.ARCANE_DRESSED_SLAB.get().defaultBlockState();
        int in = H - D - 5; // the open court, inside the arcades
        for (int dx = -in; dx <= in; dx++)
            for (int dz = -in; dz <= in; dz++) {
                double d = Math.hypot(dx, dz);
                int ax = Math.abs(dx), az = Math.abs(dz);
                BlockState s = d < 14 ? null : d >= 15.5 && d < 16.5 ? dressed : d >= 16.5 && d < 18.5 ? tile : d >= 18.5 && d < 19.5 ? silver
                        : Math.min(ax, az) <= 1 ? dressed : ax == az && d < 27 ? silver : null;
                if (s != null) c.set(CX + dx, g, CZ + dz, s);
            }
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4 + Math.PI / 8;
            c.set(CX + (int) Math.round(Math.cos(a) * 19), g, CZ + (int) Math.round(Math.sin(a) * 19), crystal);
        }
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) {
                int px = CX + sx * 20, pz = CZ + sz * 20;
                boolean pool = sx != sz;
                for (int dx = -5; dx <= 5; dx++)
                    for (int dz = -5; dz <= 5; dz++) {
                        double d = Math.hypot(dx, dz);
                        if (d <= (pool ? 3.3 : 2.6)) {
                            c.set(px + dx, g - 1, pz + dz, pool ? tile : Blocks.DIRT.defaultBlockState());
                            c.set(px + dx, g, pz + dz, pool ? Blocks.WATER.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
                            if (!pool && d > 0.5 && CapitalCastle.hash(px + dx, 61, pz + dz) % 3 != 0)
                                c.set(px + dx, g + 1, pz + dz, DRIFTS[(int) (CapitalCastle.hash(px + dx, 62, pz + dz) % 3)].defaultBlockState());
                        } else if (d <= (pool ? 4.5 : 3.7)) c.set(px + dx, g + 1, pz + dz, kerb);
                    }
                if (pool) {
                    c.set(px, g, pz, dressed);
                    c.set(px, g + 1, pz, crystal);
                } else moonTree(px, g + 1, pz, 0.2, CapitalCastle.hash(px, 63, pz));
            }
        for (int s = -1; s <= 1; s += 2)
            for (int t = -1; t <= 1; t += 2) {
                run(CX + t * 9 - (t < 0 ? 1 : 0), g + 1, CZ + s * 25, Direction.EAST, 2, "arcane_bench", s < 0 ? Direction.SOUTH : Direction.NORTH);
                run(CX + s * 25, g + 1, CZ + t * 9 - (t < 0 ? 1 : 0), Direction.SOUTH, 2, "arcane_bench", s < 0 ? Direction.EAST : Direction.WEST);
                tall(CX + t * 4, g + 1, CZ + s * 26, "arcane_lamp", Direction.NORTH, 3);
                tall(CX + s * 26, g + 1, CZ + t * 4, "arcane_lamp", Direction.NORTH, 3);
            }
    }

    /** Whether the hill's turf at (x, z) lies level at the guild's floor: something may stand on it. */
    private static boolean level(int x, int z) {
        return CapitalRelief.RELIEF_MAP.open(x, z) && CapitalPlan.PLAN.level(x, z) == TOP && CapitalRelief.RELIEF_MAP.lift(x, z) == 0;
    }

    /** Sets s on the turf at (x, z), dy over it, if the hill is level there. */
    private void onTurf(int x, int dy, int z, BlockState s) {
        if (level(x, z)) c.set(x, g + dy, z, s);
    }

    /**
     * The grounds outside the walls: a trodden walk round the guild from the forecourt, ragged at its edges; on the level
     * terrace west, between the guild and the city wall, the herb garden (raised beds in rows round a moon dial), the
     * stone circle (eight standing stones round a ring of worn earth) and the practice ground (dummies in a row before
     * a firing line marked by a brazier of fire and one of frost), with lamps and benches.
     */
    private void grounds() {
        CapitalSink.When turf = (lv, pos) -> lv.getBlockState(pos).is(Blocks.GRASS_BLOCK), plant = (lv, pos) -> !lv.getBlockState(pos).isAir() && lv.getBlockState(pos).canBeReplaced();
        BlockState trodden = com.mechanical.EarthBlocks.TRODDEN_EARTH.get().defaultBlockState(), coarse = Blocks.COARSE_DIRT.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        for (int x = CX - 90; x <= CX + 70; x++)
            for (int z = CZ - 70; z <= CZ + 70; z++) {
                if (!level(x, z)) continue;
                int dx = Math.abs(x - CX), dz = Math.abs(z - CZ);
                double e = Math.min(Math.hypot(Math.max(dx - 52, 0), Math.max(dz - 52, 0)), Math.hypot(dx - T, dz - T) - 11);
                double n = CapitalCastle.noise(x, z, 5, 64) + CapitalCastle.noise(x, z, 2, 65) * 0.5; // 0..1.5: the walk's ragged edge
                double off = Math.abs(e - 4.5);
                boolean yard = x < CX - 60 && x > CX - 84 && z > CZ + 16 && z < CZ + 46 && n > 0.45 || Math.hypot(x - (CX - 70), z - CZ) < 3.2 + n; // the practice ground, the circle's floor
                if (off > 0.9 + n * 0.8 && !yard) continue;
                c.w.setIf(x, g, z, off < 0.8 || yard && n > 0.7 ? trodden : coarse, turf);
                c.w.setIf(x, g + 1, z, air, plant);
                c.w.setIf(x, g + 2, z, air, plant);
            }
        // the stone circle
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            int x = CX - 70 + (int) Math.round(Math.cos(a) * 7), z = CZ + (int) Math.round(Math.sin(a) * 7);
            if (level(x, z)) tall(x, g + 1, z, "arcane_standing_stone", CapitalCastle.out(x, z, CX - 70, CZ).getOpposite(), 3);
        }
        if (level(CX - 70, CZ)) for (int i = 0; i <= 1; i++) for (int j = 0; j <= 1; j++) c.set(CX - 71 + i, g + 1, CZ - 1 + j, fx("arcane_stone_circle", Direction.NORTH, i + 2 * j));
        // the herb garden: beds in rows, a dial in the middle walk
        for (int row = 0; row < 4; row++)
            for (int half = 0; half < 2; half++) {
                int x0 = CX - 80 + half * 10, z = CZ - 44 + row * 6;
                boolean ok = true;
                for (int i = 0; i < 8; i++) ok &= level(x0 + i, z);
                if (ok) run(x0, g + 1, z, Direction.EAST, 8, "arcane_herb_planter", Direction.SOUTH);
            }
        onTurf(CX - 71, 1, CZ - 35, fx("arcane_moon_dial", Direction.SOUTH, 0));
        if (level(CX - 60, CZ - 35) && level(CX - 60, CZ - 34)) run(CX - 60, g + 1, CZ - 35, Direction.SOUTH, 2, "arcane_bench", Direction.WEST);
        // the practice ground
        for (int i = 0; i < 4; i++) if (level(CX - 82, CZ + 22 + i * 6)) tall(CX - 82, g + 1, CZ + 22 + i * 6, "arcane_practice_dummy", Direction.EAST, 2);
        onTurf(CX - 64, 1, CZ + 24, fx("arcane_flame_brazier", Direction.NORTH, 0));
        onTurf(CX - 64, 1, CZ + 38, fx("arcane_frost_brazier", Direction.NORTH, 0));
        for (int[] l : new int[][] {{-60, -46}, {-60, -18}, {-60, 16}, {-60, 46}, {-84, -16}, {-84, 14}})
            if (level(CX + l[0], CZ + l[1])) tall(CX + l[0], g + 1, CZ + l[1], "arcane_lamp", Direction.NORTH, 3);
        who(CX - 68, 0, CZ + 30, Direction.WEST, CapitalCastleFolk.mage(MageKind.PYROMANCER));
        who(CX - 66, 0, CZ - 32, Direction.WEST, CapitalCastleFolk.mage(MageKind.APPRENTICE));
    }

    /** Whether plants may grow at (x, z) as on the hill: its own open land, and the banks that run into it. */
    private static boolean slope(int x, int z) {
        CapitalRelief rel = CapitalRelief.RELIEF_MAP;
        return rel.wild(x, z) && (rel.hill(x, z) || rel.onBank(x, z) && Math.hypot(x - CX, z - CZ) < 140);
    }

    /** How many blocks of rock stand on the hill's turf at (x, z) (0: none): rounded masses on the fall, none on the shelf or at the very foot. */
    private static int crag(int x, int z, int top) {
        if (top > TOP - 2 || top < FOOT + 1) return 0;
        double m = CapitalCastle.noise(x, z, 11, 41) * 0.7 + CapitalCastle.noise(x, z, 4, 42) * 0.3;
        return m < 0.64 ? 0 : 1 + (int) ((m - 0.64) * 24);
    }

    // ------------------------------------------------------------------------------------------------ the square

    /** The four ranges, two storeys under steep violet roofs, an arcaded walk along the court; the gate through the east range. */
    private void ranges() {
        int x0 = CX - H, x1 = CX + H, z0 = CZ - H, z1 = CZ + H, in = T - 9; // a range runs between the corner towers
        CapitalCastle.Hall n = range(CX - in, z0, CX + in, z0 + D - 1, true), s = range(CX - in, z1 - D + 1, CX + in, z1, true);
        CapitalCastle.Hall w = range(x0, CZ - in, x0 + D - 1, CZ + in, false), e = range(x1 - D + 1, CZ - in, x1, CZ + in, false);
        arcade(n, Direction.SOUTH, -1);
        arcade(s, Direction.NORTH, -1);
        arcade(w, Direction.EAST, -1);
        arcade(e, Direction.WEST, in);
        // the gate: a portal in each face of the east range on the hill's axis (its gate hall between them), the great tower's door straight ahead
        e.portal(Direction.EAST, in, 3, g + 8);
        e.portal(Direction.WEST, in, 3, g + 8);
    }

    private CapitalCastle.Hall range(int x0, int z0, int x1, int z1, boolean alongX) {
        return c.hall(x0, z0, x1, z1, g).storeys(9, 8).windows(CapitalCastle.PAIR, CapitalCastle.PAIR).ridge(alongX, false, false).found(g - 5).rich(true, true, 2).build();
    }

    /** A walk along the face of h looking f: slender posts every fourth block under a lean-to roof of tiles, a lamp every eighth; none within 5 of {@code gate}. */
    private void arcade(CapitalCastle.Hall h, Direction f, int gate) {
        int len = h.length(f);
        for (int i = 0; i < len; i++) {
            if (gate >= 0 && Math.abs(i - gate) <= 5) continue;
            int m = i % 4;
            int[] p = h.at(f, i, 4);
            if (m == 0) {
                c.set(p[0], g + 1, p[1], CapitalCastle.trim());
                for (int y = g + 2; y <= g + 4; y++) c.set(p[0], y, p[1], CapitalCastle.post());
                c.set(p[0], g + 5, p[1], CapitalCastle.trim());
            } else if (m != 2) c.set(p[0], g + 5, p[1], CapitalCastle.step(m == 1 ? f.getCounterClockWise() : f.getClockWise(), true));
            c.set(p[0], g + 6, p[1], i % 8 == 0 ? CapitalCastle.gilt() : CapitalCastle.trim());
            for (int d = 1; d <= 5; d++) {
                int[] q = h.at(f, i, d);
                c.set(q[0], g + 8 - (d - 1) / 2, q[1], d == 5 ? CapitalCastle.slateSlab() : d % 2 == 1 ? CapitalCastle.slate() : CapitalCastle.slateStep(f.getOpposite()));
            }
            if (i % 8 == 2) {
                int[] q = h.at(f, i, 3);
                c.set(q[0], g + 6, q[1], CapitalFurniture.of("lantern", Direction.NORTH, 0));
            }
        }
    }

    /** A school's tower on a corner of the square: round, four floors over the ranges' eaves, a drum and a steep cone. */
    private void corner(int tx, int tz) {
        c.tower(tx, tz, 9.3, g - 5, g, g + 34, 8, 7, false, 2.8, 9);
        c.door(tx, tz, 9.3, CX, CZ, g + 1);
    }

    // ------------------------------------------------------------------------------------------------ the great tower

    /**
     * The great tower: three stages, each narrower than the one under it, a skirt of tiles and four turrets where one
     * stage gives way to the next, a silver course under every other floor, lit slits winding up it, and a spire with the
     * guild's crystal at its point.
     */
    private void great() {
        int y0 = g - 6;
        for (int t = 0; t < 3; t++) {
            int from = t == 0 ? y0 : g + STAGE_TOP[t - 1], top = g + STAGE_TOP[t];
            stage(STAGE_R[t], from, top, t == 0);
            if (t == 2) break;
            c.cone(CX, CZ, STAGE_R[t] + 1.7, top + 1, 1.3, false); // the skirt: the next stage rises through it
            for (int k = 0; k < 4; k++) { // turrets on the stage's shoulder: on the axes below, on the diagonals above
                double a = k * Math.PI / 2 + (t == 0 ? 0 : Math.PI / 4), rr = STAGE_R[t] + 0.5;
                c.bartizan(CX + (int) Math.round(Math.cos(a) * rr), CZ + (int) Math.round(Math.sin(a) * rr), top - 5, t == 0 ? 15 : 12);
            }
        }
        int top = g + STAGE_TOP[2];
        c.cone(CX, CZ, STAGE_R[2] + 1.7, top + 1, 3.6, false);
        new CapitalCastleRooms(c).tower(CX, CZ, STAGE_R[2], g, top, 8, 8, false); // one stair through all three stages; floors() fits the rooms
        for (Direction f : Direction.Plane.HORIZONTAL) { // the doors: the great one towards the gate, lesser ones to the court's other sides
            c.door(CX, CZ, STAGE_R[0], CX + f.getStepX() * 40, CZ + f.getStepZ() * 40, g + 1);
        }
    }

    // ------------------------------------------------------------------------------------------------ the great tower's rooms

    private static final String RACK = "arcane_scroll_rack*4", LAMP = "arcane_lamp:3", BANNER = "arcane_banner_stand:2";

    /**
     * The great tower's floors, from the door up: the entrance hall, the archive on three floors, the Guild Master's hall
     * with the book of names, his study over it, the enchanters' and the diviners' halls, the staffs' treasury, and in the
     * narrow top stage the star rooms and the observatory under the spire.
     */
    private void floors() {
        ring(0, BANNER, LAMP, null);
        for (int side = -1; side <= 1; side += 2) who(CX + 8, 0, CZ + side * 3, Direction.EAST, CapitalCastleFolk.mage(MageKind.WARDEN));
        ring(8, RACK, LAMP, RACK);
        who(CX + 5, 8, CZ + 1, Direction.EAST, CapitalCastleFolk.mage(MageKind.ARCHIVIST));
        ring(16, "bookcase:2", "bookcase:2", "arcane_tome_stand");
        who(CX - 5, 16, CZ - 1, Direction.WEST, CapitalCastleFolk.mage(MageKind.ARCHIVIST));
        ring(24, "arcane_desk", RACK, "arcane_floating_books", LAMP);
        for (int side = -1; side <= 1; side += 2) who(CX + side * 5, 24, CZ + side * 2, side < 0 ? Direction.WEST : Direction.EAST, CapitalCastleFolk.mage(MageKind.APPRENTICE));
        // the Guild Master's hall: he stands before the book of names, the guild's circle behind him
        ring(32, BANNER, LAMP, "arcane_staff_rack*2", LAMP, BANNER, "arcane_focus:2");
        put(CX + 6, 32, CZ, "arcane_tome_stand", Direction.WEST, 0);
        circle(CX - 6, 32, CZ, "arcane_rune_circle");
        who(CX + 4, 32, CZ, Direction.EAST, CapitalCastleFolk.guildMaster());
        for (int dx = 2; dx <= 5; dx++) for (int dz = -1; dz <= 1; dz++) c.set(CX + dx, g + 33, CZ + dz, fx("arcane_rug", Direction.NORTH, 0));
        for (int dy : new int[] {0, 32, 40}) // light enough to read the book of names by
            for (int k = 0; k < 4; k++) c.set(CX + (k % 2 == 0 ? (k - 1) * 5 : 0), g + dy + 7, CZ + (k % 2 == 1 ? (k - 2) * 5 : 0), fx("arcane_chandelier", Direction.NORTH, 0));
        // his study: books round the walls, his desk, the table of the guild's rites
        // (the lore: a tall arch of stacked books stands against the wall, the way to The Unwritten when it opens)
        ring(40, "bookcase:2", "bookcase:2", "arcane_desk", "bookcase:2", RACK, null, null, "bookcase:2", "arcane_orrery:2", "bookcase:2", RACK, "bookcase:2");
        for (int row = 0; row < 4; row++) { // its two piles of books, the keystone tome over them, the veil in the opening
            c.set(CX - 8, g + 41 + row, CZ + 1, fx("arcane_book_arch_left", Direction.EAST, row));
            c.set(CX - 8, g + 41 + row, CZ - 1, fx("arcane_book_arch_right", Direction.EAST, row));
            c.set(CX - 8, g + 41 + row, CZ, row == 3 ? fx("arcane_book_arch_top", Direction.EAST, 0) : fx("arcane_book_arch_veil", Direction.EAST, row));
        }
        run(CX - 1, g + 41, CZ + 4, Direction.EAST, 3, "arcane_rite_table", Direction.NORTH);
        for (int dx = -4; dx <= -2; dx++) for (int dz = -1; dz <= 1; dz++) c.set(CX + dx, g + 41, CZ + dz, fx("arcane_rug", Direction.NORTH, 0));
        put(CX + 4, 40, CZ, "arcane_crystal_ball", Direction.WEST, 0);
        ring(48, "arcane_wand_case", "arcane_tome_stand", LAMP, RACK);
        circle(CX - 4, 48, CZ, "arcane_rune_circle");
        put(CX + 4, 48, CZ, "arcane_focus:2", Direction.WEST, 0);
        who(CX + 3, 48, CZ + 2, Direction.NORTH, CapitalCastleFolk.mage(MageKind.ENCHANTER));
        ring(56, "arcane_crystal_ball", "arcane_mirror:2", "arcane_astrolabe", LAMP);
        for (int side = -1; side <= 1; side += 2) who(CX + side * 4, 56, CZ - side, side < 0 ? Direction.WEST : Direction.EAST, CapitalCastleFolk.mage(MageKind.DIVINER));
        ring(64, "arcane_staff_rack*2", "arcane_wand_case", "arcane_geode*2", "arcane_staff_rack*2", LAMP, "arcane_geode*2");
        who(CX + 4, 64, CZ + 1, Direction.EAST, CapitalCastleFolk.mage(MageKind.WARDEN));
        ring(72, "arcane_orrery:2", null, "arcane_astrolabe", null);
        who(CX + 3, 72, CZ, Direction.EAST, CapitalCastleFolk.mage(MageKind.DIVINER));
        ring(80, "arcane_floating_books", null, "arcane_desk", null, "arcane_crystal_ball", null);
        ring(88, "arcane_focus:2", null, null); // the tower's heart: four great crystals alight
        ring(96, "telescope", null, "arcane_orrery:2", null, "telescope", null); // the observatory
        who(CX - 3, 96, CZ, Direction.WEST, CapitalCastleFolk.mage(MageKind.DIVINER));
    }

    /** The stage's radius at dy over the hill's floor. */
    private static double radius(int dy) {
        return STAGE_R[dy < STAGE_TOP[0] ? 0 : dy < STAGE_TOP[1] ? 1 : 2];
    }

    /** Twelve places round the wall of the floor at dy, taken in turn from specs (null: left clear); each piece looks to the middle. */
    private void ring(int dy, String... specs) {
        ring(CX, CZ, radius(dy) - 2.9, 12, dy, specs);
    }

    /** n places round (cx, cz) at ri on the floor at dy, taken in turn from specs (null: left clear); each piece looks to the middle. */
    private void ring(int cx, int cz, double ri, int n, int dy, String... specs) {
        for (int k = 0; k < n; k++) {
            String spec = specs[k % specs.length];
            if (spec == null) continue;
            double a = (k + 0.5) * Math.PI * 2 / n;
            int x = cx + (int) Math.round(Math.cos(a) * ri), z = cz + (int) Math.round(Math.sin(a) * ri);
            put(x, dy, z, spec, CapitalCastle.out(x, z, cx, cz).getOpposite(), k / specs.length);
        }
    }

    /**
     * The corner towers' rooms, a stair up the middle of each: north-east the stargazers' (charts, astrolabes, the
     * telescope under the roof), north-west the elements' stores (storm jars, ice, fire, stones), south-west the
     * herbalists' by the garden, south-east the workshops kept for what the guild will make (the teleport dais, the
     * staff maker's and the gem cutter's benches) and, over them, a room left empty for the one the Guild Master calls.
     */
    private void cornerRooms(int sx, int sz) {
        int tx = CX + sx * T, tz = CZ + sz * T;
        String[][] f = sx > 0 && sz < 0 ? new String[][] {{RACK, null, "arcane_desk", LAMP}, {"arcane_astrolabe", null, "arcane_orrery:2", null}, {"arcane_crystal_ball", null, "arcane_floating_books", LAMP}, {"telescope", null, "arcane_astrolabe", null}}
                : sx < 0 && sz < 0 ? new String[][] {{"arcane_storm_jar", "arcane_lightning_rod:2", null, LAMP}, {"arcane_ice_sculpture:2", "arcane_frost_brazier", null, LAMP}, {"arcane_flame_brazier", null, "arcane_staff_rack*2", LAMP}, {"arcane_geode*2", null, "arcane_geode*2", "arcane_wand_case"}}
                : sx < 0 ? new String[][] {{"arcane_herb_rack*4", "arcane_cauldron", null, LAMP}, {"arcane_alembic", "arcane_herb_rack*4", null, "arcane_desk"}, {"arcane_scroll_rack*4", null, "arcane_desk", LAMP}, {"arcane_floating_books", null, "arcane_chair", LAMP}}
                : new String[][] {{"arcane_teleport_plinth", null, LAMP, null}, {"arcane_staff_bench", "arcane_staff_rack*2", null, LAMP}, {"arcane_gem_bench", "arcane_geode*2", null, LAMP}, {LAMP, null, null, null, null, null, null, null}};
        for (int n = 0; n < 4; n++) ring(tx, tz, 5.6, 8, n == 0 ? 0 : 9 + (n - 1) * 8, f[n]);
    }

    /** A piece by its spec (CapitalCastleRooms' item) on the floor at dy. */
    private void put(int x, int dy, int z, String spec, Direction f, int idx) {
        int i = spec.indexOf(':'), y = g + dy + 1;
        if (i >= 0) {
            for (int k = 0; k < spec.charAt(i + 1) - '0'; k++) c.set(x, y + k, z, CapitalFurniture.of(spec.substring(0, i), f, k));
            return;
        }
        i = Math.max(spec.indexOf('*'), spec.indexOf('#'));
        c.set(x, y, z, i < 0 ? CapitalFurniture.of(spec, f, 0) : CapitalFurniture.of(spec.substring(0, i), f, spec.charAt(i) == '#' ? spec.charAt(i + 1) - '0' : idx % (spec.charAt(i + 1) - '0')));
    }

    /** A circle on the floor at dy, its middle at the north-west corner of (x, z). */
    private void circle(int x, int dy, int z, String name) {
        for (int i = 0; i <= 1; i++) for (int j = 0; j <= 1; j++) c.set(x - 1 + i, g + dy + 1, z - 1 + j, CapitalFurniture.of(name, Direction.NORTH, i + 2 * j));
    }

    private void who(int x, int dy, int z, Direction f, CapitalCastleFolk.Who who) {
        CapitalCastleFolk.set(c.w, x, g + dy + 1, z, f, who);
    }

    /** One stage of the great tower from y0 up to top (a floor), its floors every eighth over the hill's. */
    private void stage(double r, int y0, int top, boolean foot) {
        int R = (int) Math.ceil(r) + 2;
        for (int x = CX - R; x <= CX + R; x++)
            for (int z = CZ - R; z <= CZ + R; z++) {
                double d = Math.hypot(x - CX, z - CZ);
                Direction o = CapitalCastle.out(x, z, CX, CZ);
                if (d <= r) {
                    boolean shell = d > r - 2;
                    for (int y = y0; y <= top; y++) {
                        int up = y - g;
                        boolean floor = up <= 0 || up % 8 == 0;
                        boolean band = up > 0 && (up % 16 == 14 || y == top - 2);
                        c.set(x, y, z, shell ? (band ? CapitalCastle.gilt() : CapitalCastle.wall()) : floor ? (up <= 0 ? CapitalCastle.wall() : CapitalFurniture.of("arcane_floor", Direction.NORTH, 0)) : AIR);
                    }
                } else if (d <= r + 1) {
                    if (foot) {
                        for (int y = y0; y <= g + 1; y++) c.set(x, y, z, CapitalCastle.wall());
                        c.set(x, g + 2, z, CapitalCastle.step(o.getOpposite(), false));
                    }
                    for (int y = Math.max(y0, g) + 16; y < top - 4; y += 16) c.set(x, y, z, CapitalCastle.step(o.getOpposite(), true)); // a ledge every other floor
                    c.set(x, top, z, CapitalCastle.step(o.getOpposite(), true)); // the corbel course under the skirt
                }
            }
        BlockState crystal = CapitalBlocks.ARCANE_CRYSTAL.get().defaultBlockState();
        for (int y = Math.max(y0, g) + 3; y < top - 4; y += 8) // crystal set in the wall on the four diagonals of every floor: it lights the room within and the tower by night
            for (int k = 0; k < 4; k++) {
                double a = Math.PI / 4 + k * Math.PI / 2;
                for (double rr = r - 1.6; rr <= r - 0.2; rr += 0.7) {
                    int x = CX + (int) Math.round(Math.cos(a) * rr), z = CZ + (int) Math.round(Math.sin(a) * rr);
                    for (int yy = y; yy <= y + 2; yy++) c.set(x, yy, z, crystal);
                }
            }
        for (int y = Math.max(y0, g) + 3, k = 0; y < top - 4; y += 8, k++) // lit slits, a floor's four a little round from the last floor's
            for (Direction f : Direction.Plane.HORIZONTAL) c.slit(CX, CZ, r, f, (k * 3 + f.get2DDataValue() * 2) % 5 - 2, y, 4, true);
    }
}
