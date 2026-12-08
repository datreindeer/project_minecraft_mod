package com.mechanical.capital;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import com.mechanical.EarthBlocks;
import com.mechanical.Trees;
import com.mechanical.capital.CapitalBlocks.KindBlock;
import com.mechanical.capital.CapitalBlocks.PathBlock;
import com.mechanical.capital.CapitalBlocks.PlaneBlock;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The Cathedral of the Capital on the plan's level 24 east of the castle (docs/capital-plan.md, "Cathedral: bygget"):
 * the church's shell, phase 1. Its geometry is {@link CapitalCathedralShape}'s (plain numbers, drawn and checked
 * outside the game), the close round it {@link CapitalCathedralGrounds}'s; this class gives each of their materials a block, builds its pieces as the castle's parts, and
 * knows the Cathedral's ground: the whole block between the main street, the city wall and the fall to the lower
 * graveyard, and that graveyard, where no house, lane, grove, bank or stall goes.
 */
final class CapitalCathedral {
    /** The plan level of the Cathedral's ground and of the lower graveyard east of it. */
    static final int LEVEL = 24, LOW = 14;
    /** The box the plot lies in. */
    private static final int X0 = -40, Z0 = -600, X1 = 185, Z1 = -275, W = X1 - X0 + 1;

    private CapitalCathedral() {}

    /** Made on first use: the plan is read then. */
    private static final class Plot {
        static final BitSet CELLS = cells();

        private static BitSet cells() {
            CapitalPlan plan = CapitalPlan.PLAN;
            int ground = plan.kinds.indexOf("ground"), building = plan.kinds.indexOf("building"), green = plan.kinds.indexOf("green");
            BitSet in = new BitSet();
            ArrayDeque<int[]> queue = new ArrayDeque<>();
            queue.add(new int[] {CapitalCathedralShape.AX, -380});
            in.set(key(CapitalCathedralShape.AX, -380));
            while (!queue.isEmpty()) { // the church's own block: the high ground the streets, the wall and the fall bound
                int[] p = queue.poll();
                for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int x = p[0] + d[0], z = p[1] + d[1], k = plan.kind(x, z);
                    if (x < X0 || x > 121 || z < Z0 || z > Z1 || in.get(key(x, z)) || plan.level(x, z) != LEVEL || k != ground && k != building && k != green) continue;
                    in.set(key(x, z));
                    queue.add(new int[] {x, z});
                }
            }
            for (int x = 122; x <= X1; x++) // the lower graveyard under the terrace wall, and the strip at that wall's foot
                for (int z = -504; z <= -350; z++) if (plan.level(x, z) == LOW && (plan.kind(x, z) == green || x == 122 && z >= -500 && z <= -354)) in.set(key(x, z));
            return in;
        }
    }

    private static int key(int x, int z) {
        return (z - Z0) * W + x - X0;
    }

    /** Whether plan (x, z) is the Cathedral's ground: level, with no house, lane, grove, bank, wild plant or stall on it. */
    static boolean plot(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1 && Plot.CELLS.get(key(x, z));
    }

    /** Whether no house may stand at plan (x, z): the yards against the lower graveyard's wall and the terrace wall's foot, and the way from the lych gate to the street. */
    static boolean skirt(int x, int z) {
        if (plot(x, z)) return false;
        return x >= 122 && x <= 184 && z >= -503 && z <= -351 || x >= 122 && x <= 124 && z >= -546 && z <= -504 || x >= 158 && x <= 162 && z >= -353 && z <= -330;
    }

    /** The town round the close, for the grounds' geometry. */
    static final CapitalCathedralGrounds.Land LAND = new CapitalCathedralGrounds.Land() {
        @Override
        public boolean plot(int x, int z) {
            return CapitalCathedral.plot(x, z);
        }

        @Override
        public int level(int x, int z) {
            return CapitalPlan.PLAN.level(x, z);
        }

        @Override
        public boolean open(int x, int z) {
            String kind = CapitalPlan.PLAN.kinds.get(CapitalPlan.PLAN.kind(x, z));
            return (kind.equals("ground") || kind.equals("green") || kind.equals("building")) && !CapitalHouses.HOUSES.lane(x, z)
                    && CapitalHouses.HOUSES.empty(x, z, CapitalPlan.PLAN.level(x, z) + 1, CapitalPlan.PLAN.level(x, z) + 3);
        }
    };

    /** All the Cathedral and its close write near the two ground levels (heights over the Cathedral's ground block), made on first use: what a walk's block has beside it. */
    private static final class Laid {
        static final java.util.Map<Long, Integer> CODES = codes();

        private static java.util.Map<Long, Integer> codes() {
            java.util.Map<Long, Integer> codes = new java.util.HashMap<>();
            CapitalCathedralShape.Out out = (x, y, z, code) -> {
                if (y >= -1 && y <= 2 || y >= -11 && y <= -8) codes.put(at(x, y, z), code);
            };
            for (CapitalCathedralShape.Piece piece : CapitalCathedralShape.pieces()) new CapitalCathedralShape(out).run(piece, 0);
            for (CapitalCathedralGrounds.Piece piece : CapitalCathedralGrounds.pieces()) new CapitalCathedralGrounds(out, LAND).run(piece, 0);
            return codes;
        }

        static long at(int x, int y, int z) {
            return net.minecraft.core.BlockPos.asLong(x, y, z);
        }
    }

    /** What lies at (x, y, z) for a walk's block of material {@code own} beside it ({@link PathBlock#OWN}): the bare earth takes the gravel as its own. */
    private static int beside(int own, int x, int y, int z) {
        Integer code = Laid.CODES.get(Laid.at(x, y, z)), over = Laid.CODES.get(Laid.at(x, y + 1, z));
        int m = code == null ? -1 : code & 255, o = over == null ? CapitalCathedralShape.AIR : over & 255;
        if (m == own || m == CapitalCathedralShape.GRAVEL && own == CapitalCathedralShape.EARTH) return PathBlock.OWN;
        boolean soil = code == null ? y == (LAND.level(x, z) == LEVEL ? 0 : LAND.level(x, z) == LOW ? LOW - LEVEL : 99) // unwritten: the town's ground at its level
                : m == CapitalCathedralShape.GRASS || m == CapitalCathedralShape.DIRT || m == CapitalCathedralShape.COARSE || m == CapitalCathedralShape.PODZOL || m == CapitalCathedralShape.MOSS
                        || m == CapitalCathedralShape.TRODDEN || m == CapitalCathedralShape.EARTH;
        return soil && (o == CapitalCathedralShape.AIR || o == CapitalCathedralShape.PLANT) ? PathBlock.SOIL : PathBlock.OTHER;
    }

    /** The places the close keeps for furniture (heights over the Cathedral's ground block), by piece. */
    static List<CapitalCathedralGrounds.Spot> spots() {
        List<CapitalCathedralGrounds.Spot> all = new ArrayList<>();
        for (CapitalCathedralGrounds.Piece piece : CapitalCathedralGrounds.pieces()) {
            CapitalCathedralGrounds grounds = new CapitalCathedralGrounds((x, y, z, code) -> {}, LAND);
            grounds.run(piece, 0);
            all.addAll(grounds.spots);
        }
        return all;
    }

    /** The furniture and what it lays, worked out once over the whole shell (the shell's cells are let go again after). */
    private static final class Furnished {
        static final Furnished ALL = new Furnished();
        final List<CapitalCathedralRooms.Put> puts;
        final java.util.Map<String, java.util.Map<Long, Integer>> laid;
        final List<String> errors;
        /** The floor no lamp reaches ({@link CapitalCathedralRooms#dim}). */
        final List<int[]> dark;
        final List<String> unposted = new ArrayList<>();

        private Furnished() {
            java.util.Map<Long, Integer> cells = new java.util.HashMap<>();
            CapitalCathedralShape.Out out = (x, y, z, code) -> cells.put(CapitalCathedralRooms.key(x, y, z), code);
            for (CapitalCathedralShape.Piece piece : CapitalCathedralShape.pieces()) new CapitalCathedralShape(out).run(piece, 0);
            for (CapitalCathedralGrounds.Piece piece : CapitalCathedralGrounds.pieces()) new CapitalCathedralGrounds(out, LAND).run(piece, 0);
            List<int[]> lights = new ArrayList<>();
            for (java.util.Map.Entry<Long, Integer> e : cells.entrySet())
                if ((e.getValue() & 255) == CapitalCathedralShape.LIGHT)
                    lights.add(new int[] {(int) (e.getKey() >> 40) - 512, (int) (e.getKey() >> 20 & 0xFFFFF) - 512, (int) (e.getKey() & 0xFFFFF) - 4096, 15});
            lights.sort((p, q) -> p[0] != q[0] ? p[0] - q[0] : p[2] != q[2] ? p[2] - q[2] : p[1] - q[1]); // the same order every time: which lights go depends on it
            CapitalCathedralRooms rooms = new CapitalCathedralRooms((x, y, z) -> cells.getOrDefault(CapitalCathedralRooms.key(x, y, z), -1), spots(), lights);
            puts = rooms.puts;
            laid = rooms.laid;
            errors = rooms.errors;
            dark = rooms.dim(lights, 8);
            for (Post s : POSTS) {
                boolean bare = !cells.containsKey(CapitalCathedralRooms.key(s.x(), s.y() - 1, s.z())); // nothing written under it: the town's own ground
                String why = s.yard() && bare ? (LAND.level(s.x(), s.z()) - LEVEL + 1 == s.y() && rooms.free(s.x(), s.y(), s.z()) && rooms.free(s.x(), s.y() + 1, s.z()) ? null : "not on the ground")
                        : rooms.post(s.x(), s.y(), s.z(), s.on());
                if (why != null) unposted.add(why + ": " + s);
            }
        }
    }

    static List<CapitalCathedralRooms.Put> furniture() {
        return Furnished.ALL.puts;
    }

    /** What of the furniture could not be set, and the floor left without light: both should be empty. */
    static List<String> unfurnished() {
        List<String> all = new ArrayList<>(Furnished.ALL.errors);
        for (int[] d : Furnished.ALL.dark) all.add("dark face (light " + d[0] + ") at " + d[1] + " " + d[2] + " " + d[3]);
        return all;
    }


    // ------------------------------------------------------------------------------------------------ the people

    /**
     * One of the Cathedral's people at a post: kind and activity, the cell its feet stand in (heights over the Cathedral's
     * ground block) and the way it faces (0 north, 1 east, 2 south, 3 west). {@code placed}: real furniture stands in
     * for its model's own props (a lectern, a rope, a grave); {@code on}: the piece that carries it (the pulpit), else
     * it stands on the floor; {@code yard}: out of doors, on the town's own ground; {@code near}: how far it steps
     * toward what it works at.
     */
    record Post(ClericKind kind, int activity, int x, int y, int z, int facing, boolean placed, String on, boolean yard, double near) {}

    private static Post in(ClericKind k, int act, int x, int y, int z, int f, boolean placed) {
        return new Post(k, act, x, y, z, f, placed, null, false, 0);
    }

    private static Post out(ClericKind k, int act, int x, int y, int z, int f, boolean placed) {
        return new Post(k, act, x, y, z, f, placed, null, true, 0);
    }

    private static final int PN = 0, PE = 1, PS = 2, PW = 3;
    /** Everyone has a post; nobody walks a route yet (activities: scripts/gen_capital_clerics.py KINDS). */
    static final List<Post> POSTS = List.of(
            in(ClericKind.ARCHBISHOP, 0, 52, 4, -499, PS, false), // before his cathedra, blessing down the choir
            new Post(ClericKind.PRIEST, 0, 50, 4, -423, PE, true, "pulpit", false, 0), // reading in the nave's pulpit
            in(ClericKind.PRIEST, 1, 60, 3, -446, PS, false), // blessing the nave from before the crossing
            in(ClericKind.PRIEST, 2, 64, 3, -402, PN, false), // censing by the censer's stand
            in(ClericKind.MONK, 0, 22, 3, -472, PN, false), // at the west transept's altar
            new Post(ClericKind.MONK, 1, 18, 3, -448, PN, true, null, false, 0.3), // at its lectern
            in(ClericKind.SISTER, 0, 98, 3, -472, PN, false), in(ClericKind.SISTER, 1, 102, 3, -448, PN, false), // the same in the east transept
            in(ClericKind.CHORISTER, 0, 53, 3, -486, PE, false), in(ClericKind.CHORISTER, 0, 53, 3, -484, PE, false), in(ClericKind.CHORISTER, 0, 53, 3, -482, PE, false), // before the stalls
            in(ClericKind.CHOIRCHILD, 0, 67, 3, -486, PW, false), in(ClericKind.CHOIRCHILD, 0, 67, 3, -484, PW, false), in(ClericKind.CHOIRCHILD, 0, 67, 3, -482, PW, false),
            new Post(ClericKind.BELLRINGER, 0, 32, 3, -344, PE, true, null, false, 0.45), new Post(ClericKind.BELLRINGER, 0, 32, 3, -339, PE, true, null, false, 0.45), // at the ropes
            new Post(ClericKind.BELLRINGER, 0, 32, 3, -335, PE, true, null, false, 0.45), new Post(ClericKind.BELLRINGER, 0, 90, 3, -344, PW, true, null, false, 0.45),
            new Post(ClericKind.BELLRINGER, 0, 90, 3, -339, PW, true, null, false, 0.45), new Post(ClericKind.BELLRINGER, 0, 90, 3, -335, PW, true, null, false, 0.45),
            in(ClericKind.PALADIN, 0, 55, 3, -326, PS, false), in(ClericKind.PALADIN, 0, 65, 3, -326, PS, false), // either side of the middle doors
            in(ClericKind.PALADIN, 1, 85, 3, -494, PE, false), // the vigil before the relic, a cell back so the bowed head clears the pedestal
            out(ClericKind.PILGRIM, 1, 60, 1, -308, PN, false), out(ClericKind.PILGRIM, 0, 48, 1, -308, PN, false), // on the parvis
            out(ClericKind.GRAVEDIGGER, 0, 145, -9, -382, PW, true), // at the open grave's end
            out(ClericKind.GRAVEKEEPER, 1, 104, 1, -373, PW, true), out(ClericKind.GRAVEKEEPER, 0, 112, 1, -400, PN, true),
            out(ClericKind.MOURNER, 0, 103, 1, -381, PW, true), out(ClericKind.MOURNER, 1, 136, -9, -410, PW, true), out(ClericKind.MOURNER, 0, 148, -9, -398, PW, true),
            out(ClericKind.MOURNER, 1, 160, -9, -423, PN, true), // at the high cross's kneeler
            new Post(ClericKind.MONK, 1, 60, 13, -338, PS, true, null, false, 0.3)); // the organist at the console

    /** Number n of the people, set at p by the build. */
    static net.minecraft.world.entity.@org.jspecify.annotations.Nullable Entity cleric(net.minecraft.world.level.ServerLevelAccessor level, int n, net.minecraft.core.BlockPos p, int yaw) {
        Post s = POSTS.get(n);
        CapitalCleric c = CapitalCleric.spawn(level, s.kind(), s.kind() != ClericKind.ARCHBISHOP && (n & 1) != 0, (n * 3 + 1) % ClericKind.SKINS, s.activity(), List.of(p), List.of(yaw), s.placed());
        if (c != null && s.near() != 0) c.snapTo(c.getX() + FACING[s.facing()].getStepX() * s.near(), c.getY(), c.getZ() + FACING[s.facing()].getStepZ() * s.near(), yaw, 0);
        return c;
    }

    /** The posts nobody can stand at (taken, no floor, in a way, off the ground it is meant to stand on): should be empty. */
    static List<String> unposted() {
        return Furnished.ALL.unposted;
    }

    static List<CapitalCastle.Part> parts() {
        List<CapitalCastle.Part> parts = new ArrayList<>();
        for (CapitalCathedralShape.Piece piece : CapitalCathedralShape.pieces())
            parts.add(new CapitalCastle.Part(piece.name(), piece.x0(), piece.z0(), piece.x1(), piece.z1(), c -> {
                CapitalCastle.LOOK.set(CapitalCastle.Looks.SACRED);
                try {
                    new CapitalCathedralShape((x, y, z, code) -> c.w.set(x, y, z, state(code))).run(piece, c.town);
                } finally {
                    CapitalCastle.LOOK.remove();
                }
            }));
        for (CapitalCathedralGrounds.Piece piece : CapitalCathedralGrounds.pieces()) // the close after the shell: it cuts its doors through the church's walls
            parts.add(new CapitalCastle.Part(piece.name(), piece.x0(), piece.z0(), piece.x1(), piece.z1(), c -> {
                CapitalCastle.LOOK.set(CapitalCastle.Looks.SACRED);
                try {
                    new CapitalCathedralGrounds((x, y, z, code) -> {
                        int m = code & 255;
                        c.w.set(x, y, z, m == CapitalCathedralShape.FLAG ? CapitalBlocks.paving(CapitalBlocks.Paving.FLAG, code >> 8 & 3, c.w.at(x, y, z))
                                : m == CapitalCathedralShape.GRAVEL || m == CapitalCathedralShape.EARTH ? PathBlock.joined(state(code), (dx, dz) -> beside(m, x + dx, y - c.town, z + dz)) : state(code));
                    }, LAND).run(piece, c.town);
                } finally {
                    CapitalCastle.LOOK.remove();
                }
            }));
        for (String area : Furnished.ALL.laid.keySet()) { // the furniture last, each area in the box of what it sets
            List<CapitalCathedralRooms.Put> puts = Furnished.ALL.puts.stream().filter(p -> p.area().equals(area)).toList();
            java.util.Map<Long, Integer> laid = Furnished.ALL.laid.get(area);
            int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            java.util.function.IntBinaryOperator grow = (x, z) -> {
                box[0] = Math.min(box[0], x);
                box[1] = Math.min(box[1], z);
                box[2] = Math.max(box[2], x);
                box[3] = Math.max(box[3], z);
                return 0;
            };
            for (CapitalCathedralRooms.Put p : puts) grow.applyAsInt(p.x(), p.z());
            for (long k : laid.keySet()) grow.applyAsInt((int) (k >> 40) - 512, (int) (k & 0xFFFFF) - 4096);
            if (box[0] > box[2]) continue;
            parts.add(new CapitalCastle.Part(area, box[0], box[1], box[2], box[3], c -> {
                CapitalCastle.LOOK.set(CapitalCastle.Looks.SACRED);
                try {
                    for (java.util.Map.Entry<Long, Integer> e : laid.entrySet())
                        c.w.set((int) (e.getKey() >> 40) - 512, c.town + (int) (e.getKey() >> 20 & 0xFFFFF) - 512, (int) (e.getKey() & 0xFFFFF) - 4096, state(e.getValue()));
                } finally {
                    CapitalCastle.LOOK.remove();
                }
                for (CapitalCathedralRooms.Put p : puts) c.w.set(p.x(), c.town + p.y(), p.z(), CapitalFurniture.of(p.id(), FACING[p.facing()], p.part()));
            }));
        }
        int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Post s : POSTS) {
            box[0] = Math.min(box[0], s.x());
            box[1] = Math.min(box[1], s.z());
            box[2] = Math.max(box[2], s.x());
            box[3] = Math.max(box[3], s.z());
        }
        parts.add(new CapitalCastle.Part("cathedral people", box[0], box[1], box[2], box[3], c -> { // last: each by the furniture it works at
            for (int n = 0; n < POSTS.size(); n++) {
                Post s = POSTS.get(n);
                int who = n;
                CapitalCastleFolk.set(c.w, s.x(), c.town + s.y(), s.z(), FACING[s.facing()], (l, p, yaw, seed) -> cleric(l, who, p, yaw));
            }
        }));
        return parts;
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /** The block of one of the shape's codes (material, a, b: see {@link CapitalCathedralShape#c(int, int, int)}). */
    static BlockState state(int code) {
        int a = code >> 8 & 15, b = code >> 12 & 15;
        Direction.Axis axis = a == 0 ? Direction.Axis.X : Direction.Axis.Z;
        return switch (code & 255) {
            case CapitalCathedralShape.AIR -> CapitalCastle.AIR;
            case CapitalCathedralShape.WALL -> CapitalCastle.wall();
            case CapitalCathedralShape.TRIM -> CapitalCastle.trim();
            case CapitalCathedralShape.BAND -> CapitalCastle.gilt();
            case CapitalCathedralShape.DARK -> CapitalBlocks.CATHEDRAL_DARK.get().defaultBlockState();
            case CapitalCathedralShape.SLATE -> CapitalCastle.slate();
            case CapitalCathedralShape.FLOOR -> CapitalBlocks.CATHEDRAL_FLOOR.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case CapitalCathedralShape.SIGIL -> CapitalBlocks.CATHEDRAL_SIGIL.get().defaultBlockState();
            case CapitalCathedralShape.SLAB -> CapitalCastle.slab(b == 1);
            case CapitalCathedralShape.STAIR -> CapitalCastle.step(FACING[a], b == 1);
            case CapitalCathedralShape.POST -> CapitalCastle.post();
            case CapitalCathedralShape.DARK_SLAB -> slab(CapitalBlocks.CATHEDRAL_DARK_SLAB.get(), b == 1);
            case CapitalCathedralShape.DARK_STAIR -> CapitalWall.stairs(CapitalBlocks.CATHEDRAL_DARK_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case CapitalCathedralShape.SLATE_SLAB -> slab(CapitalBlocks.CATHEDRAL_SLATE_SLAB.get(), b == 1);
            case CapitalCathedralShape.SLATE_STAIR -> CapitalWall.stairs(CapitalBlocks.CATHEDRAL_SLATE_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case CapitalCathedralShape.TRACERY -> CapitalBlocks.CATHEDRAL_TRACERY.get().defaultBlockState().setValue(PlaneBlock.AXIS, axis).setValue(PlaneBlock.PART, b & 7);
            case CapitalCathedralShape.CRIMSON -> CapitalBlocks.CATHEDRAL_GLASS_CRIMSON.get().defaultBlockState().setValue(PlaneBlock.AXIS, axis);
            case CapitalCathedralShape.IVORY -> CapitalBlocks.CATHEDRAL_GLASS_IVORY.get().defaultBlockState().setValue(PlaneBlock.AXIS, axis);
            case CapitalCathedralShape.AMBER -> CapitalBlocks.CATHEDRAL_GLASS_AMBER.get().defaultBlockState().setValue(PlaneBlock.AXIS, axis);
            case CapitalCathedralShape.PIER -> CapitalBlocks.CATHEDRAL_PIER.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case CapitalCathedralShape.RIB -> CapitalBlocks.CATHEDRAL_RIB.get().defaultBlockState();
            case CapitalCathedralShape.BOSS -> CapitalBlocks.CATHEDRAL_BOSS.get().defaultBlockState();
            case CapitalCathedralShape.PINNACLE -> CapitalBlocks.CATHEDRAL_PINNACLE.get().defaultBlockState().setValue(KindBlock.KIND, b == 1 ? 1 : 0);
            case CapitalCathedralShape.GARGOYLE -> CapitalBlocks.CATHEDRAL_GARGOYLE.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]);
            case CapitalCathedralShape.LOUVRE -> CapitalBlocks.CATHEDRAL_LOUVRE.get().defaultBlockState().setValue(PlaneBlock.AXIS, axis);
            case CapitalCathedralShape.FINIAL -> CapitalBlocks.CATHEDRAL_FINIAL.get().defaultBlockState();
            case CapitalCathedralShape.DOOR -> CapitalBlocks.CATHEDRAL_DOOR.get().defaultBlockState().setValue(PlaneBlock.AXIS, axis).setValue(PlaneBlock.PART, b & 7);
            case CapitalCathedralShape.ARCH -> CapitalBlocks.CATHEDRAL_ARCH.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]).setValue(CapitalBlocks.ArchBlock.KIND, b & 3);
            case CapitalCathedralShape.WEATHER -> CapitalBlocks.CATHEDRAL_WEATHERING.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]);
            case CapitalCathedralShape.RAILING -> CapitalBlocks.CATHEDRAL_RAILING.get().defaultBlockState().setValue(PlaneBlock.AXIS, axis);
            // shortcut: walls and vaults are lit by unseen lights (a: the level, 0 = 15), a soft close lattice of them inside (CapitalCathedralRooms.lamps); real lamps up the piers would be the upgrade
            case CapitalCathedralShape.LIGHT -> Blocks.LIGHT.defaultBlockState().setValue(net.minecraft.world.level.block.LightBlock.LEVEL, a == 0 ? 15 : a);
            case CapitalCathedralShape.LADDER -> Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, FACING[a]);
            case CapitalCathedralShape.BEAM -> CapitalBlocks.BEAM.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, b == 1 ? Direction.Axis.Y : axis);
            case CapitalCathedralShape.GRASS -> Blocks.GRASS_BLOCK.defaultBlockState();
            case CapitalCathedralShape.DIRT -> Blocks.DIRT.defaultBlockState();
            case CapitalCathedralShape.COARSE -> Blocks.COARSE_DIRT.defaultBlockState();
            case CapitalCathedralShape.PODZOL -> Blocks.PODZOL.defaultBlockState();
            case CapitalCathedralShape.MOSS -> Blocks.MOSS_BLOCK.defaultBlockState();
            case CapitalCathedralShape.GRAVEL -> CapitalBlocks.CATHEDRAL_GRAVEL.get().defaultBlockState();
            case CapitalCathedralShape.PAVE -> CapitalBlocks.CATHEDRAL_PAVING.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case CapitalCathedralShape.EARTH -> CapitalBlocks.CATHEDRAL_EARTH.get().defaultBlockState();
            case CapitalCathedralShape.TRODDEN -> EarthBlocks.TRODDEN_EARTH.get().defaultBlockState();
            case CapitalCathedralShape.YEW_LOG, CapitalCathedralShape.LIME_LOG -> {
                Trees.Wood wood = Trees.WOODS.get((code & 255) == CapitalCathedralShape.YEW_LOG ? "yew" : "linden");
                yield (b == 1 ? wood.wood() : wood.log()).get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, a == 0 ? Direction.Axis.Y : a == 1 ? Direction.Axis.X : Direction.Axis.Z);
            }
            case CapitalCathedralShape.YEW_LEAF -> Trees.WOODS.get("yew").leaves().get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            case CapitalCathedralShape.LIME_LEAF -> Trees.WOODS.get("linden").leaves().get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            case CapitalCathedralShape.PLANT -> a == CapitalCathedralGrounds.TALL || a == CapitalCathedralGrounds.LARGE_FERN || a == CapitalCathedralGrounds.ROSE
                    ? PLANTS[a].defaultBlockState().setValue(DoublePlantBlock.HALF, b == 1 ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER) : PLANTS[a].defaultBlockState();
            case CapitalCathedralShape.WATER -> Blocks.WATER.defaultBlockState();
            case CapitalCathedralShape.PLANKS -> Blocks.DARK_OAK_PLANKS.defaultBlockState();
            case CapitalCathedralShape.BENCH -> CapitalFurniture.of("street_bench", FACING[a], 0);
            case CapitalCathedralShape.LAMP -> CapitalFurniture.of("street_lamp_post", Direction.NORTH, b & 3);
            case CapitalCathedralShape.LANTERN -> CapitalFurniture.of("street_wall_lantern", FACING[a], 0);
            case CapitalCathedralShape.BOLLARD -> CapitalFurniture.of("street_bollard", Direction.NORTH, 0);
            case CapitalCathedralRooms.CARPET -> CapitalBlocks.CATHEDRAL_CARPET.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]).setValue(CapitalBlocks.ArchBlock.KIND, b & 3);
            case CapitalCathedralRooms.INLAY -> CapitalBlocks.CATHEDRAL_INLAY.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]).setValue(CapitalBlocks.ArchBlock.KIND, b & 3);
            case CapitalCathedralShape.BARROW -> CapitalFurniture.of("wheelbarrow", FACING[a], 0);
            default -> throw new IllegalArgumentException("no such cathedral material: " + code);
        };
    }

    /** The plants of {@link CapitalCathedralGrounds}' kinds. */
    private static final Block[] PLANTS = {Blocks.SHORT_GRASS, Blocks.FERN, Blocks.TALL_GRASS, Blocks.LARGE_FERN, Blocks.OXEYE_DAISY, Blocks.POPPY, Blocks.CORNFLOWER, Blocks.ALLIUM, Blocks.AZURE_BLUET,
            Blocks.LILY_OF_THE_VALLEY, Blocks.WHITE_TULIP, Blocks.BUSH, Blocks.ROSE_BUSH};

    private static BlockState slab(Block slab, boolean top) {
        return slab.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }
}
