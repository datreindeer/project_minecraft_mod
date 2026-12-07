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
        list.add(part("guild rooms", CX - H - 4, CZ - H - 4, CX + H + 4, CZ + H + 4, m -> new CapitalCastleRooms(m.c).guild(m.g, CX, CZ, H, D, T - 9)));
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
                int crag = rel.hill(x, z) ? crag(x, z, top) : 0;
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
        for (int gx = CX - 150; gx <= CX + 150; gx += 8)
            for (int gz = CZ - 150; gz <= CZ + 150; gz += 8) {
                long r = CapitalCastle.hash(gx, 48, gz);
                int x = gx + (int) (r % 6), z = gz + (int) (r / 8 % 6), dx = Math.abs(x - CX), dz = Math.abs(z - CZ);
                boolean room = true; // open hill all round the trunk, and clear of the guild's walls and towers
                for (int[] d : new int[][] {{0, 0}, {3, 0}, {-3, 0}, {0, 3}, {0, -3}}) room &= slope(x + d[0], z + d[1]);
                if (!room || Math.hypot(Math.max(dx - H, 0), Math.max(dz - H, 0)) < 9 || Math.hypot(dx - T, dz - T) < 19) continue;
                int top = CapitalPlan.PLAN.level(x, z) + rel.lift(x, z);
                if (rel.hill(x, z) && crag(x, z, top) > 0 || CapitalCastle.noise(x, z, 26, 49) < 0.6 && r / 64 % 9 != 0) continue; // groves with open turf between, and one in nine alone
                double scale = 0.08 + 0.2 * (r / 4096 % 100) / 100.0;
                int kind = (int) (r / 512 % 8), y = c.town - 24 + top + 1;
                if (kind <= 2) c.tree(x, y, z, scale, r, Blocks.OAK_LOG, Blocks.OAK_WOOD, Blocks.OAK_LEAVES, Blocks.DARK_OAK_LEAVES, false);
                else if (kind <= 4) c.tree(x, y, z, scale * 0.8, r, Blocks.BIRCH_LOG, Blocks.BIRCH_WOOD, Blocks.BIRCH_LEAVES, Blocks.BIRCH_LEAVES, false);
                else if (kind == 5) c.tree(x, y, z, scale * 0.8, r, Blocks.CHERRY_LOG, Blocks.CHERRY_WOOD, Blocks.CHERRY_LEAVES, Blocks.CHERRY_LEAVES, false);
                else c.tree(x, y, z, scale, r, Blocks.OAK_LOG, Blocks.OAK_WOOD, Blocks.OAK_LEAVES, Blocks.AZALEA_LEAVES, false);
            }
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
        // his study: books round the walls, his desk, the table of the guild's rites
        ring(40, "bookcase:2", "bookcase:2", "arcane_desk", "bookcase:2", RACK, "arcane_orrery:2");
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
        double ri = radius(dy) - 2.9;
        for (int k = 0; k < 12; k++) {
            String spec = specs[k % specs.length];
            if (spec == null) continue;
            double a = k * Math.PI / 6 + Math.PI / 12;
            int x = CX + (int) Math.round(Math.cos(a) * ri), z = CZ + (int) Math.round(Math.sin(a) * ri);
            put(x, dy, z, spec, CapitalCastle.out(x, z, CX, CZ).getOpposite(), k / specs.length);
        }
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
                        c.set(x, y, z, shell ? (band ? CapitalCastle.gilt() : CapitalCastle.wall()) : floor ? (up <= 0 ? CapitalCastle.wall() : CapitalFurniture.of("parquet", Direction.NORTH, 0)) : AIR);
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
