package com.mechanical.capital;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Melee Guild in the Capital's common town (docs/capital-plan.md, "Melee Guild: bygget"; the plan's landmark 12): the
 * fighters' stronghold. A long hall of rough grey rubble under a steep red-brown roof along the north side of its yard,
 * a gate tower in the middle of its front with the door under it, a square tower at each end, buttresses, two gabled
 * bays and dormers along it and the armourer's great stack on its east gable; a lower wing down the yard's west side;
 * and the yard itself, flagged round its edges, with three kerbed rings and a drill square of sand and trodden earth.
 * Built with the castle's hall builder in the guild's look ({@link CapitalCastle.Looks#MARTIAL}); its towers, bays,
 * buttresses and windows are its own. Phase 1: the shell, floors, stairs and light; no furniture, no people.
 */
final class CapitalMeleeGuild {
    /** The whole plot: the plan's square with the two buildings on it, all on the plan's level 14. */
    static final int X0 = -359, Z0 = -12, X1 = -231, Z1 = 92, LEVEL = 14;
    /** The hall's outer faces and the wing's. */
    static final int HX0 = -352, HZ0 = -11, HX1 = -238, HZ1 = 17, WX0 = -356, WZ0 = 24, WX1 = -334, WZ1 = 80;
    /** The gate tower's middle, and the cross walls either side of the Hall of Arms. */
    static final int GATE_X = -295, XA = -315, XB = -275;
    /** The gate tower's box, the west and the east tower's. */
    static final int[] GATE = {-301, 11, -289, 23}, WEST = {-358, 7, -348, 17}, EAST = {-243, 9, -233, 19};
    /** The hall's upper floor and eaves over the yard, the wing's; the towers' decks. */
    static final int UP = 8, EAVE = 15, WUP = 6, WEAVE = 11, GATE_TOP = 41, TOWER_TOP = 32;
    /** The sparring rings' middles and the kerb's radius; the drill square. */
    static final int[][] RINGS = {{-308, 55}, {-270, 72}, {-252, 38}};
    static final double RING = 10.4;
    static final int[] DRILL = {-326, 71, -288, 89}, PELLS = {-284, 21, -250, 25}, PISTE = {-241, 52, -237, 82};
    /** The bays on the hall's front: their middles. */
    private static final int[] BAYS = {-324, -262};
    private static final int BAY_HALF = 4, BAY_OUT = 3;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), PLANKS = Blocks.DARK_OAK_PLANKS.defaultBlockState();

    private final CapitalCastle c;
    /** The yard's top block (the plan's level 14). */
    private final int g;

    private CapitalMeleeGuild(CapitalCastle c) {
        this.c = c;
        g = c.town - 24 + LEVEL;
    }

    /** Whether plan (x, z) is the guild's: no house, market stall or grove on it. */
    static boolean plot(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1;
    }

    /**
     * Whether plan (x, z) lies in the guild's skirts: the lanes behind the hall and outside the yard wall. No house
     * stands there (their block's trodden ground stays), so nothing is built against the guild's walls.
     */
    static boolean skirt(int x, int z) {
        return x >= X0 - 4 && x <= X1 + 5 && z >= Z0 - 7 && z <= Z1 + 6;
    }

    static List<CapitalCastle.Part> parts() {
        return List.of(part("melee yard", X0, Z0, X1, Z1, CapitalMeleeGuild::yard),
                part("melee hall", HX0 - 3, HZ0 - 3, HX1 + 3, HZ1 + 6, CapitalMeleeGuild::hall),
                part("melee wing", WX0 - 3, WZ0 - 3, WX1 + 3, WZ1 + 3, CapitalMeleeGuild::wing),
                part("melee gate tower", GATE[0] - 3, GATE[1] - 3, GATE[2] + 3, GATE[3] + 3, CapitalMeleeGuild::gateTower),
                part("melee west tower", WEST[0] - 2, WEST[1] - 2, WEST[2] + 2, WEST[3] + 2, m -> m.cornerTower(WEST, true)),
                part("melee east tower", EAST[0] - 2, EAST[1] - 2, EAST[2] + 2, EAST[3] + 2, m -> m.cornerTower(EAST, false)),
                part("melee rooms", X0, Z0, X1, Z1, CapitalMeleeGuild::rooms),
                part("melee furniture", X0, Z0, X1, Z1, m -> new CapitalMeleeRooms(m.c, m.g).furnish()),
                part("melee yard props", X0, Z0, X1, Z1, m -> new CapitalMeleeYard(m.c, m.g).build()),
                part("melee surrounds", X0 - 10, Z0 - 4, X1 + 9, Z1 + 10, m -> new CapitalMeleeYard(m.c, m.g).surrounds()));
    }

    /** A part of the guild: built in the guild's look, whatever the thread built before. */
    private static CapitalCastle.Part part(String name, int x0, int z0, int x1, int z1, java.util.function.Consumer<CapitalMeleeGuild> build) {
        return new CapitalCastle.Part(name, x0, z0, x1, z1, c -> {
            CapitalCastle.LOOK.set(CapitalCastle.Looks.MARTIAL);
            try {
                build.accept(new CapitalMeleeGuild(c));
            } finally {
                CapitalCastle.LOOK.remove();
            }
        });
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private static BlockState wall() {
        return CapitalCastle.wall();
    }

    private static BlockState trim() {
        return CapitalCastle.trim();
    }

    private static BlockState band() {
        return CapitalCastle.gilt();
    }

    private static BlockState step(Direction facing, boolean inverted) {
        return CapitalCastle.step(facing, inverted);
    }

    static BlockState beam(Direction.Axis a) {
        return CapitalBlocks.BEAM.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, a);
    }

    private static BlockState flag(int x, int y, int z) {
        return CapitalBlocks.paving(CapitalBlocks.Paving.FLAG, 0, new BlockPos(x, y, z));
    }

    private static boolean has(int[] a, int v) {
        for (int k : a) if (k == v) return true;
        return false;
    }

    private void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
        c.fill(x0, y0, z0, x1, y1, z1, s);
    }

    /** A way through a wall: the cells x0..x1, z0..z1 open from y up {@code high}, a lintel of cut stone over it and a threshold under. */
    private void doorway(int x0, int z0, int x1, int z1, int y, int high) {
        fill(x0, y - 1, z0, x1, y - 1, z1, trim());
        fill(x0, y, z0, x1, y + high - 1, z1, AIR);
        fill(x0, y + high, z0, x1, y + high, z1, trim());
    }

    /**
     * {@code n} narrow lights side by side in a wall two thick whose outer skin runs through (x, z) and looks f, the first
     * at (x, z), the rest on along +x (or +z): each a deep reveal one wide with the grilled glass in the inner skin, a
     * mullion of cut stone between two, jambs of cut stone, a sill standing out under them.
     */
    private void lights(int x, int z, Direction f, int n, int sill, int high) {
        boolean alongX = f.getAxis() == Direction.Axis.Z;
        int top = sill + high;
        BlockState glass = CapitalCastle.pane(CapitalCastle.LOOK.get().pane(), f);
        for (int k = -1; k <= 2 * n - 1; k++) {
            int ox = x + (alongX ? k : 0), oz = z + (alongX ? 0 : k);
            if (k >= 0 && k % 2 == 0) {
                for (int y = sill; y < top; y++) {
                    c.set(ox, y, oz, AIR);
                    c.set(ox - f.getStepX(), y, oz - f.getStepZ(), glass);
                }
                c.set(ox, sill - 1, oz, trim());
                c.set(ox, top, oz, trim());
            } else if (k > 0 && k < 2 * n - 1) {
                for (int y = sill - 1; y <= top; y++) c.set(ox, y, oz, trim());
            } else for (int y = sill - 1; y <= top; y++) c.set(ox, y, oz, trim()); // whole jambs: long and short stones read as scatter
            c.set(ox + f.getStepX(), sill - 1, oz + f.getStepZ(), CapitalCastle.slab(true));
        }
    }

    /**
     * A buttress against the wall whose outer skin is at (x, z) looking f, {@code wide} along it: {@code deep} out at
     * its foot and a block less at each set-off (the outermost to mid, the next to top), each set-off weathered, the
     * wall's iron band carried round it at {@code bandY}; {@code foot}: a plinth stone before it.
     */
    private void buttress(int x, int z, Direction f, int wide, int deep, int top, int mid, int bandY, boolean foot) {
        boolean alongX = f.getAxis() == Direction.Axis.Z;
        for (int k = 0; k < wide; k++)
            for (int d = 1; d <= deep + (foot ? 1 : 0); d++) {
                int px = x + (alongX ? k : 0) + f.getStepX() * d, pz = z + (alongX ? 0 : k) + f.getStepZ() * d;
                int up = d > deep ? g + 1 : d == 1 ? top : d == 2 ? mid : g + 3;
                for (int y = g - 3; y < up; y++) c.set(px, y, pz, y == bandY && d == 1 ? band() : y == g + 1 && d == deep ? trim() : wall());
                c.set(px, up, pz, step(f.getOpposite(), false));
            }
    }

    /** A torch on the wall behind (x, y, z), looking {@code into} the room; none where the wall is a window or a doorway. */
    private void torch(int x, int y, int z, Direction into) {
        Direction back = into.getOpposite();
        c.w.setIf(x, y, z, CapitalFurniture.of("torch", into, 0),
                (lv, pos) -> lv.getBlockState(pos).isAir() && lv.getBlockState(pos.relative(back)).isCollisionShapeFullBlock(lv, pos.relative(back)));
    }

    /** Torches every sixth block along the long walls of the room x0..x1, z0..z1 on the floor at y (its frame hangs its own lamps). */
    private void light(int x0, int z0, int x1, int z1, int y) {
        boolean alongX = x1 - x0 >= z1 - z0;
        for (int t = (alongX ? x0 : z0) + 3; t <= (alongX ? x1 : z1) - 2; t += 6) {
            if (alongX) {
                torch(t, y + 4, z0, Direction.SOUTH);
                torch(t, y + 4, z1, Direction.NORTH);
            } else {
                torch(x0, y + 4, t, Direction.EAST);
                torch(x1, y + 4, t, Direction.WEST);
            }
        }
    }

    /**
     * A flight of cut stone up from the floor at y, {@code rise} steps from (x, z) on along {@code up}, two wide (its
     * second row on the {@code side}), solid under it; the floor over it is cut open above the flight and railed.
     */
    private void flight(int x, int z, Direction up, Direction side, int y, int rise) {
        for (int i = 0; i < rise; i++)
            for (int j = 0; j <= 1; j++) {
                int px = x + up.getStepX() * i + side.getStepX() * j, pz = z + up.getStepZ() * i + side.getStepZ() * j;
                for (int yy = y + 1; yy <= y + i; yy++) c.set(px, yy, pz, wall());
                c.set(px, y + 1 + i, pz, step(up, false));
                for (int yy = y + 2 + i; yy <= y + rise + 3; yy++) c.set(px, yy, pz, AIR);
            }
        // the rail round the hole on the floor above: along its open side and across its foot
        // (the castle's timber yard rail, a post to each length; its corner post where the two runs meet)
        Direction along = up.getAxis() == Direction.Axis.X ? Direction.NORTH : Direction.EAST, back = side.getOpposite(), corner = Direction.NORTH;
        for (Direction f : Direction.Plane.HORIZONTAL) // the corner's arms run to its facing's left and behind it
            if (f.getCounterClockWise() == up && f.getOpposite() == back || f.getCounterClockWise() == back && f.getOpposite() == up) corner = f;
        for (int i = -1; i < rise - 1; i++)
            c.set(x + up.getStepX() * i + side.getStepX() * 2, y + rise + 1, z + up.getStepZ() * i + side.getStepZ() * 2,
                    i < 0 ? CapitalFurniture.of("rail_corner", corner, 0) : CapitalFurniture.of("rail", along, 2));
        for (int j = 0; j <= 1; j++)
            c.set(x - up.getStepX() + side.getStepX() * j, y + rise + 1, z - up.getStepZ() + side.getStepZ() * j, CapitalFurniture.of("rail", along.getClockWise(), 2));
    }

    /** A ladder up the wall behind it from y0 to y1, through whatever floors lie between. */
    private void ladder(int x, int z, Direction facing, int y0, int y1) {
        for (int y = y0; y <= y1; y++) c.set(x, y, z, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, facing));
    }

    // ------------------------------------------------------------------------------------------------ the yard

    private static double segment(double x, double z, double ax, double az, double bx, double bz) {
        double dx = bx - ax, dz = bz - az, t = Math.clamp(((x - ax) * dx + (z - az) * dz) / (dx * dx + dz * dz), 0, 1);
        return Math.hypot(x - ax - dx * t, z - az - dz * t);
    }

    /** How far (x, z) lies outside the box b (0 in it). */
    private static double off(int[] b, int x, int z) {
        return Math.hypot(Math.max(0, Math.max(b[0] - x, x - b[2])), Math.max(0, Math.max(b[1] - z, z - b[3])));
    }

    /** How far (x, z) lies inside the box b: 0 on its edge, negative outside. */
    private static int in(int[] b, int x, int z) {
        return Math.min(Math.min(x - b[0], b[2] - x), Math.min(z - b[1], b[3] - z));
    }

    /** What stands in the yard: the hall, the wing, the towers and bays before the hall's front. */
    private static final int[][] STANDING = {{HX0, HZ0, HX1, HZ1}, {WX0, WZ0, WX1, WZ1}, GATE, WEST, EAST,
            {BAYS[0] - BAY_HALF, HZ1, BAYS[0] + BAY_HALF, HZ1 + BAY_OUT}, {BAYS[1] - BAY_HALF, HZ1, BAYS[1] + BAY_HALF, HZ1 + BAY_OUT}};
    /** The worn ways over the flags: from the door to each ring and the drill square, from the wing's doors to the nearest ring. */
    private static final int[][] WORN = {{GATE_X, 25, -308, 55}, {GATE_X, 25, -270, 72}, {GATE_X, 25, -252, 38}, {-308, 55, -307, 80}, {-333, 33, -308, 55}, {-333, 52, -308, 55},
            {-333, 70, -307, 80}, {-308, 55, -270, 72}};

    /** The broad walks of cut stone: from the gate tower to each ring's gate and down to the south gate, a branch to the south-east ring. */
    private static final int[][] WALKS = {{GATE_X, 25, -307, 44}, {GATE_X, 25, -263, 39}, {GATE_X, 25, -282, 60}, {-282, 60, -282, Z1}, {-282, 61, -271, 61}};

    /**
     * The yard's ground: cut stone along the buildings and round its edge, the town's flags between (worn where the
     * fighters cross them). Each ring is a whole kerb of cut stone one block wide round packed sand, trodden through to
     * the earth in its middle where they circle, a little sand kicked out over the kerb. The drill square is a stone-edged
     * rectangle of trodden earth with a line of setts where each rank stands; broad walks of cut stone lead from the gate to the rings; the pells' strip before the hall a
     * stone-edged strip of sand, beaten to earth round each post's place. The street's cobbles come in between hall and wing.
     */
    private void yard() {
        BlockState dressed = trim(), sand = com.mechanical.EarthBlocks.PACKED_SAND.get().defaultBlockState(), earth = com.mechanical.EarthBlocks.TRODDEN_EARTH.get().defaultBlockState();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int x = X0; x <= X1; x++)
            for (int z = Z0; z <= Z1; z++) {
                if (x >= HX0 && x <= HX1 && z >= HZ0 && z <= HZ1 || x >= WX0 && x <= WX1 && z >= WZ0 && z <= WZ1) continue;
                BlockPos wp = c.w.at(x, g, z); // the paving's picture goes by the world's place
                double n = CapitalCastle.noise(x, z, 3, 91), fine = CapitalCastle.hash(x, 92, z) % 1000 / 1000.0;
                double ring = 1e9;
                for (int[] r : RINGS) ring = Math.min(ring, Math.hypot(x - r[0], z - r[1]));
                double built = 1e9, way = 1e9;
                for (int[] b : STANDING) built = Math.min(built, off(b, x, z));
                for (int[] w : WORN) way = Math.min(way, segment(x, z, w[0], w[1], w[2], w[3]));
                double walk = 1e9;
                for (int[] w : WALKS) walk = Math.min(walk, segment(x, z, w[0], w[1], w[2], w[3]));
                int edge = Math.min(Math.min(x - X0, X1 - x), Math.min(z - Z0, Z1 - z)), drill = in(DRILL, x, z), pells = in(PELLS, x, z), piste = in(PISTE, x, z);
                boolean street = z > HZ1 && z < WZ0 && x < WX1 + 4 + n * 10;
                BlockState s;
                if (ring < RING - 1) s = ring + (n - 0.5) * 3 < 4.6 || ring < 7.5 && fine < (7.5 - ring) * 0.1 ? earth : sand;
                else if (ring < RING) s = dressed;
                else if (drill == 0 || pells == 0 || piste == 0) s = dressed;
                else if (piste > 0) s = Blocks.SPRUCE_PLANKS.defaultBlockState(); // the duellists' boards
                else if (drill > 0) s = drill > 2 && (z - DRILL[1]) % 4 == 2 ? CapitalBlocks.paving(CapitalBlocks.Paving.COBBLE, 1, wp) : earth; // a line of setts a rank
                else if (pells > 0) s = Math.abs(z - 23) + Math.abs(Math.floorMod(x - PELLS[0] - 3, 5) - 2) <= 1 ? earth : sand; // a post's place every fifth
                else if (walk < 1.6) s = dressed;
                else if (ring < RING + 1.6 && fine < 0.07) s = sand; // kicked out over the kerb
                else if (street) s = CapitalGround.paving(CapitalBlocks.Paving.COBBLE, wp.getX(), wp.getZ(), 5, 0, 0.8, at);
                else if (built < 2.5 || built < 3.5 && n > 0.5 || edge < 2 || edge == 2 && n > 0.55) s = dressed;
                else s = CapitalBlocks.paving(CapitalBlocks.Paving.FLAG, way < 1.2 + n * 1.6 && fine < 0.8 ? 1 : CapitalGround.wear(wp.getX(), wp.getZ(), 5, 0, 0.4), wp);
                c.set(x, g, z, s);
            }
    }

    // ------------------------------------------------------------------------------------------------ the hall

    /**
     * The great hall: two storeys of rubble under one long roof, gabled at both ends. Its middle third, the Hall of Arms,
     * stands open to the roof timbers between two cross walls, a gallery along its south side; buttresses, bays, lights
     * and dormers change along its front so no two stretches are alike; the kitchen's and the hall's stacks stand on the
     * roof, the armourer's rides the east gable.
     */
    private void hall() {
        CapitalCastle.Hall h = c.hall(HX0, HZ0, HX1, HZ1, g).storeys(UP, EAVE - UP).windows(CapitalCastle.NONE).ridge(true, true, true).found(g - 3).pitch(1.2).bay(1000).dormers(false)
                .rich(false, false, 0).build();
        int e = g + EAVE, u = g + UP, in0 = HZ0 + 2, in1 = HZ1 - 2, mid = (HZ0 + HZ1) / 2;
        c.set(GATE_X, g + 1, 3, AIR); // the plan's marker stone
        // the cross walls up into the roof, and the Hall of Arms between them open from floor to rafters
        for (int z = in0; z <= in1; z++)
            for (int x : new int[] {XA, XB}) for (int y = g + 1; y < h.roofY(x, z) - 1; y++) c.set(x, y, z, wall()); // under the tiles, not through them
        for (int x = XA + 1; x < XB; x++)
            for (int z = in0; z <= in1; z++) {
                c.set(x, u, z, z >= in1 - 2 ? PLANKS : AIR); // but for the gallery along its south wall
                c.set(x, e, z, AIR);
            }
        for (int x = XA + 1; x < XB; x++) {
            c.set(x, u, in1 - 2, beam(Direction.Axis.X));
            c.set(x, u + 1, in1 - 2, Blocks.DARK_OAK_FENCE.defaultBlockState());
        }
        for (int x = XA + 4; x < XB; x += 6) { // a truss every sixth: tie beam, king post, rafters under the tiles, a collar; a post under the gallery's edge
            for (int z = in0; z <= in1; z++) {
                c.set(x, e, z, beam(Direction.Axis.Z));
                int r = h.roofY(x, z) - 4;
                if (r > e) c.set(x, r, z, beam(Direction.Axis.Z));
                if (r > e + 9) c.set(x, e + 9, z, beam(Direction.Axis.Z));
            }
            for (int y = e + 1; y < h.roofY(x, mid) - 4; y++) c.set(x, y, mid, beam(Direction.Axis.Y));
            if (Math.abs(x - GATE_X) > 2) for (int y = g + 1; y < u; y++) c.set(x, y, in1 - 2, beam(Direction.Axis.Y)); // none in the door's way
            c.set(x, u + 1, in1 - 2, beam(Direction.Axis.Y));
            for (int z : new int[] {mid - 6, mid + 4}) { // a lantern on a chain from the tie beam, low enough to light the floor
                for (int y = g + 6; y < e; y++) c.set(x, y, z, Blocks.IRON_CHAIN.defaultBlockState());
                c.set(x, g + 5, z, CapitalFurniture.of("melee_chandelier", Direction.NORTH, 0));
            }
            for (int z : new int[] {mid - 2, mid + 2}) c.set(x, e + 8, z, CapitalFurniture.of("lantern", Direction.NORTH, 0)); // under the collar: the timbers are seen
        }
        // the front: buttresses, the two bays, lights by the room behind them
        int top = e - 2;
        for (int[] b : new int[][] {{-340, 1, 1}, {-334, 1, 1}, {-317, 2, 2}, {-308, 2, 2}, {-283, 2, 2}, {-274, 2, 2}, {-251, 2, 2}})
            buttress(b[0], HZ1, Direction.SOUTH, b[1], b[2], top, u - 1, u, b[2] > 1);
        for (int cx : BAYS) bay(h, cx);
        for (int[] l : new int[][] {{-345, 2}, {-337, 1}, {-332, 1}, {-313, 2}, {-305, 1}, {-286, 1}, {-280, 2}, {-270, 1}, {-255, 1}, {-247, 1}}) {
            lights(l[0], HZ1, Direction.SOUTH, l[1], g + 3, 4);
            lights(l[0] + (l[1] > 1 ? 1 : 0), HZ1, Direction.SOUTH, 1, u + 2, 4);
        }
        for (int x : new int[] {-338, -310, -278, -250}) dormer(h, Direction.SOUTH, HX1 - x, 2, 0); // few and large, between the bays and towers
        ridge(h, HX0 + 2, HX1 - 2, true);
        // the back: plainer, a buttress a bay, the hall's tall lights, the hearths' breasts
        for (int x : new int[] {-341, -334, -324, XA, -305, -285, XB, -266, -257, -248}) buttress(x, HZ0, Direction.NORTH, 1, 1, top, u - 1, u, false);
        for (int[] l : new int[][] {{-339, 2}, {-330, 2}, {-320, 0}, {-270, 0}, {-263, 2}, {-253, 1}, {-245, 1}}) { // none below where a flight climbs the wall
            if (l[1] > 0) lights(l[0], HZ0, Direction.NORTH, l[1], g + 3, 3);
            lights(l[0], HZ0, Direction.NORTH, 1, u + 2, 3);
        }
        for (int[] l : new int[][] {{-312, 2}, {-301, 1}, {-289, 1}, {-281, 2}}) lights(l[0], HZ0, Direction.NORTH, l[1], g + 4, 9); // the Hall of Arms: tall, through both storeys
        for (int x : new int[] {-338, -320, -306, -284, -270, -252}) dormer(h, Direction.NORTH, x - HX0, 2, 0);
        for (int[] b : new int[][] {{-348, -345}, {GATE_X - 2, GATE_X + 2}}) { // a breast on the wall, a hearth's mouth within, the stack on the roof by the ridge
            for (int x = b[0]; x <= b[1]; x++) {
                for (int y = g - 3; y < e - 1; y++) c.set(x, y, HZ0 - 1, y == u ? band() : wall());
                c.set(x, e - 1, HZ0 - 1, step(Direction.SOUTH, false));
            }
            fill(b[0] + 1, g + 1, HZ0 + 1, b[1] - 1, g + 3, HZ0 + 1, AIR);
            fill(b[0], g + 4, HZ0 + 1, b[1], g + 4, HZ0 + 1, trim());
            stack(h, (b[0] + b[1]) / 2 - 1, mid - 3, (b[0] + b[1]) / 2 + (b[1] - b[0] > 3 ? 1 : 0), mid - 2, h.ridge + 3);
        }
        // the west gable, to the street: the dormitory's lights, the kitchen's door; the east: the armourer's door and his stack
        lights(HX0, 1, Direction.WEST, 3, u + 2, 4);
        lights(HX0, mid, Direction.WEST, 1, e + 7, 3);
        lights(HX0, -6, Direction.WEST, 1, g + 3, 3);
        doorway(HX0, 0, HX0 + 1, 1, g + 1, 3);
        c.fill(HX0 - 1, g + 1, 0, HX0 - 1, g + 1, 1, AIR);
        doorway(HX1 - 1, -7, HX1, -6, g + 1, 3);
        c.fill(HX1 + 1, g + 1, -7, HX1 + 1, g + 1, -6, AIR);
        lights(HX1, -3, Direction.EAST, 1, u + 2, 3);
        forgeStack(h);
    }

    /**
     * The guild's own dormer on h's roof over the face looking f, its middle at c along it: a front of cut stone
     * 2w + 1 wide with grilled glass two high under a little gabled roof
     * of tile that runs back into the slope, its cheeks tiled, its eaves a block out each side. {@code back} 0: it
     * stands on the wall's face; else its front is that far up the slope, its sill in the tiles.
     */
    private void dormer(CapitalCastle.Hall h, Direction f, int c0, int w, int back) {
        int[] o = h.at(f, c0, -back), o1 = h.at(f, c0 + 1, -back);
        Direction plus = o1[0] > o[0] ? Direction.EAST : o1[0] < o[0] ? Direction.WEST : o1[1] > o[1] ? Direction.SOUTH : Direction.NORTH;
        int base = back == 0 ? h.eave : h.roofY(o[0], o[1]) - 1, plate = base + 3;
        BlockState glass = CapitalCastle.pane(CapitalCastle.LOOK.get().pane(), f);
        for (int d = 1; d >= -14; d--) {
            int[] q = h.at(f, c0, d - back);
            if (d < 0 && h.roofY(q[0], q[1]) >= plate + 1 + w) break; // its ridge has run into the slope
            for (int j = -w - 1; j <= w + 1; j++) {
                int[] p = h.at(f, c0 + j, d - back);
                int main = h.roofY(p[0], p[1]), m = Math.abs(j), top = m > w ? plate : plate + 1 + w - m;
                if (top > main) c.set(p[0], top, p[1], j == 0 ? CapitalCastle.slate() : CapitalCastle.slateStep(j < 0 ? plus : plus.getOpposite()));
                if (m > w || d > 0) continue;
                if (d == 0) for (int y = base + 1; y < top; y++) c.set(p[0], y, p[1], m < w && y > base + 1 && y <= plate ? glass : trim());
                else if (m == w) for (int y = main + 1; y < top; y++) c.set(p[0], y, p[1], CapitalCastle.slate()); // a tiled cheek
                else if (d >= -2) for (int y = base + 2; y <= plate; y++) c.set(p[0], y, p[1], AIR); // room behind the glass
            }
        }
    }

    /** The ridge from a0 to a1 along x (or z): a course of cut stone on the tiles, an iron crest standing on it every sixth. */
    private void ridge(CapitalCastle.Hall h, int a0, int a1, boolean alongX) {
        int mid = alongX ? (HZ0 + HZ1) / 2 : (WX0 + WX1) / 2;
        for (int t = a0; t <= a1; t++) {
            int x = alongX ? t : mid, z = alongX ? mid : t;
            boolean crest = (t - a0) % 6 == 3;
            c.set(x, h.ridge + 1, z, crest ? CapitalBlocks.MARTIAL_IRON.get().defaultBlockState() : CapitalCastle.slab(false));
            if (crest) c.set(x, h.ridge + 2, z, CapitalCastle.rod());
        }
    }

    /** A stack of cut stone through the roof on x0..x1, z0..z1 up to top: an iron band under its head, a smoking pot on it. */
    private void stack(CapitalCastle.Hall h, int x0, int z0, int x1, int z1, int top) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                for (int y = h.roofY(x, z) - 2; y <= top; y++) c.set(x, y, z, y == top - 1 ? band() : trim());
                c.set(x, top + 1, z, Math.floorMod(x + z, 2) == 0 ? CapitalBlocks.CHIMNEY_POT.get().defaultBlockState() : CapitalCastle.slab(false));
            }
    }

    /**
     * The armourer's stack on the east gable: a breast seven wide standing out of the wall from the ground, shouldered in
     * to five at the eaves, and from there a stack three deep up the gable's face and well over the ridge, banded with
     * iron, three pots smoking on its head. The forge's mouth opens in the wall under it.
     */
    private void forgeStack(CapitalCastle.Hall h) {
        int mid = (HZ0 + HZ1) / 2, e = g + EAVE, top = h.ridge + 6;
        for (int z = mid - 3; z <= mid + 3; z++) {
            boolean shoulder = Math.abs(z - mid) == 3;
            for (int y = g - 3; y <= (shoulder ? e : top); y++) {
                boolean banded = y == g + UP || y == top - 1 || y == e + 9;
                c.set(HX1 + 1, y, z, banded ? band() : Math.abs(z - mid) >= 2 && y % 2 == 0 ? trim() : wall());
                if (y > e && !shoulder) for (int x = HX1 - 1; x <= HX1; x++) c.set(x, y, z, banded ? band() : Math.abs(z - mid) == 2 && y % 2 == 0 && y > h.roofY(x, z) ? trim() : wall());
            }
            if (shoulder) c.set(HX1 + 1, e + 1, z, step(z < mid ? Direction.SOUTH : Direction.NORTH, false));
            else for (int x = HX1 - 1; x <= HX1 + 1; x++)
                c.set(x, top + 1, z, x == HX1 && (z - mid) % 2 == 0 ? CapitalBlocks.CHIMNEY_POT.get().defaultBlockState() : CapitalCastle.slab(false));
            c.set(HX1 + 2, g + 1, z, step(Direction.WEST, false));
        }
        fill(HX1 - 1, g + 1, mid - 1, HX1 - 1, g + 3, mid + 1, AIR); // the forge's mouth
        fill(HX1 - 1, g + 4, mid - 2, HX1 - 1, g + 4, mid + 2, trim());
    }

    /**
     * A bay standing three out of the hall's front, nine wide, under its own gable whose roof runs back into the hall's:
     * the room behind it is opened into it on both floors; three lights to each floor and one in the gable.
     */
    private void bay(CapitalCastle.Hall h, int cx) {
        int x0 = cx - BAY_HALF, x1 = cx + BAY_HALF, zf = HZ1 + BAY_OUT, e = g + EAVE, u = g + UP;
        for (int x = x0; x <= x1; x++)
            for (int z = HZ1 - 1; z <= zf; z++) {
                boolean side = x == x0 || x == x1, front = z >= zf - 1;
                if (side && z <= HZ1) continue; // the hall's own wall stands there
                boolean quoin = side && z == zf || (side && z == zf - 1 || z == zf && (x == x0 + 1 || x == x1 - 1));
                for (int y = g - 3; y <= e; y++) {
                    BlockState s = side || front ? (y == u && (z == zf || side) ? band() : quoin && (side && z == zf || y % 2 == 0) ? trim() : wall())
                            : y == g ? flag(x, y, z) : y < g ? wall() : y == u || y == e ? PLANKS : AIR;
                    c.set(x, y, z, s);
                }
            }
        for (int x = x0 - 1; x <= x1 + 1; x++) { // the plinth before it, the roof
            boolean beside = x < x0 || x > x1;
            for (int z = beside ? HZ1 + 2 : zf + 1; z <= zf + (beside ? 0 : 1); z++) {
                for (int y = g - 3; y <= g; y++) c.set(x, y, z, wall());
                c.set(x, g + 1, z, step(beside ? (x < x0 ? Direction.EAST : Direction.WEST) : Direction.NORTH, false));
            }
            int t = Math.min(x - (x0 - 1), x1 + 1 - x), hh = e + 1 + (int) (t * 1.3);
            Direction up = x < cx ? Direction.EAST : Direction.WEST;
            if (t == 0) {
                for (int z = HZ1 + 2; z <= zf; z++) c.set(x, e + 1, z, CapitalCastle.slateSlab());
                continue;
            }
            for (int z = zf; z >= HZ0; z--) {
                if (z >= zf - 1) { // the gable, a course over its roof
                    for (int y = e + 1; y <= hh; y++) c.set(x, y, z, wall());
                    c.set(x, hh + 1, z, x == cx ? trim() : step(up, false));
                    continue;
                }
                if (hh <= h.roofY(x, z)) break; // run into the hall's roof
                for (int y = Math.max(h.roofY(x, z) + 1, hh - 2); y < hh; y++) c.set(x, y, z, CapitalCastle.slate());
                c.set(x, hh, z, x == cx ? CapitalCastle.slate() : CapitalCastle.slateStep(up));
            }
        }
        c.finial(cx, e + 3 + (int) ((BAY_HALF + 1) * 1.3), zf, false);
        lights(cx - 2, zf, Direction.SOUTH, 3, g + 3, 4);
        lights(cx - 2, zf, Direction.SOUTH, 3, u + 2, 4);
        lights(cx, zf, Direction.SOUTH, 1, e + 2, 3);
    }

    // ------------------------------------------------------------------------------------------------ the towers

    private interface Skip {
        boolean at(int x, int y, int z);
    }

    /**
     * A square tower on the box b from the ground to its deck at {@code top}: walls two thick with long and short
     * quoins, floors at {@code floors} over the yard, iron bands at {@code bands}, a plinth, battlements on corbels and
     * inside them a steep four-sided roof under an iron point. Nothing is built where {@code skip} holds.
     */
    private void tower(int[] b, int top, int[] floors, int[] bands, double pitch, Skip skip) {
        int x0 = b[0], z0 = b[1], x1 = b[2], z1 = b[3], cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
        for (int x = x0 - 1; x <= x1 + 1; x++)
            for (int z = z0 - 1; z <= z1 + 1; z++) {
                int ex = Math.min(x - x0, x1 - x), ez = Math.min(z - z0, z1 - z), e = Math.min(ex, ez);
                Direction o = CapitalCastle.out(x, z, cx, cz);
                if (e < 0) { // the ring outside the walls: the plinth, the battlements
                    boolean diag = ex < 0 && ez < 0;
                    boolean indoors = x > HX0 + 1 && x < HX1 - 1 && z > HZ0 + 1 && z < HZ1 - 1; // no plinth across a room's floor
                    if (!skip.at(x, g + 1, z) && !indoors) {
                        for (int y = g - 3; y <= g; y++) c.set(x, y, z, wall());
                        c.set(x, g + 1, z, diag ? CapitalCastle.slab(false) : step(o.getOpposite(), false));
                    }
                    int along = ex < 0 ? z - cz : x - cx;
                    if (!diag && Math.floorMod(along, 2) == 0) c.set(x, g + top - 1, z, step(o.getOpposite(), true)); // machicolation: a corbel every other
                    c.set(x, g + top, z, trim());
                    c.set(x, g + top + 1, z, trim());
                    if (diag || Math.abs(along) % 3 != 2) {
                        c.set(x, g + top + 2, z, trim());
                        c.set(x, g + top + 3, z, CapitalCastle.slab(false));
                    }
                    continue;
                }
                boolean corner = ex == 0 && ez == 0, next = e == 0 && ex + ez == 1;
                for (int y = g - 3; y <= g + top; y++) {
                    if (skip.at(x, y, z)) continue;
                    int dy = y - g;
                    BlockState s;
                    if (e < 2) s = corner || next && Math.floorMod(y, 2) == 0 ? trim() : e == 0 && has(bands, dy) ? band() : wall();
                    else if (dy <= 0) s = dy == 0 ? flag(x, y, z) : wall();
                    else s = dy == top ? wall() : has(floors, dy) ? PLANKS : AIR;
                    c.set(x, y, z, s);
                }
                int r = e, hh = g + top + 1 + (int) (r * pitch); // the roof from the parapet's inner edge
                for (int y = Math.max(g + top + 1, hh - (int) Math.ceil(pitch) - 1); y < hh; y++) c.set(x, y, z, CapitalCastle.slate());
                c.set(x, hh, z, x == cx && z == cz ? CapitalCastle.slate() : CapitalCastle.slateStep(o.getOpposite()));
            }
        c.finial(cx, g + top + 2 + (int) ((x1 - x0) / 2 * pitch), cz, false);
    }

    /**
     * The gate tower in the middle of the front, half before the hall and half over it: the part over the Hall of Arms
     * is carried on two piers, so the hall runs on under it. The door under a two-ordered arch with the grille's spikes
     * in its head, a panel of cut stone over it for the guild's banner; four rooms over one another, ladders between.
     */
    private void gateTower() {
        int x0 = GATE[0], z0 = GATE[1], x1 = GATE[2], z1 = GATE[3], e = g + EAVE;
        tower(GATE, GATE_TOP, new int[] {UP, 16, 24, 32}, new int[] {UP, 24, GATE_TOP - 2}, 2.4, (x, y, z) -> z <= HZ1 && y <= e);
        // the hall's own wall and cornice are kept below the eaves; the tower's foot stands on them and on two piers in the hall
        for (int x : new int[] {x0, x0 + 1, x1 - 1, x1})
            for (int z = z0; z <= HZ1 - 2; z++) {
                boolean pier = z <= z0 + 1;
                for (int y = g + 1; y <= e; y++)
                    if (pier) c.set(x, y, z, y == g + 1 || y >= e - 1 ? trim() : wall());
                    else if (y == e) c.set(x, y, z, trim());
                    else if (y == e - 1 && z == z0 + 2) c.set(x, y, z, step(Direction.NORTH, true));
            }
        for (int x = x0 + 2; x <= x1 - 2; x++) { // an arch of three steps from pier to pier carries the tower's wall over the hall
            int k = Math.min(x - (x0 + 2), x1 - 2 - x);
            for (int z = z0; z <= z0 + 1; z++) {
                for (int y = e - 2 + Math.min(k, 2); y <= e; y++) c.set(x, y, z, trim());
                if (k <= 2) c.set(x, e - 3 + k, z, step(x < GATE_X ? Direction.WEST : Direction.EAST, true));
            }
        }
        // clasping buttresses on the two free corners
        for (int side = -1; side <= 1; side += 2) {
            int bx = side < 0 ? x0 - 1 : x1 + 1;
            for (int k = 0; k <= 2; k++) { // short of the side lights
                int[][] cells = {{bx, z1 + 1 - k}, {bx + -side * k, z1 + 1}};
                for (int[] p : cells) {
                    int up = g + 22 - (k == 2 ? 4 : 0);
                    for (int y = g - 3; y < up; y++) c.set(p[0], y, p[1], y == g + UP ? band() : k == 0 || y % 2 == 0 && k == 2 ? trim() : wall());
                    c.set(p[0], up, p[1], k == 0 ? CapitalCastle.slab(false) : step(p[0] == bx ? (side < 0 ? Direction.EAST : Direction.WEST) : Direction.NORTH, false));
                }
            }
        }
        // the door: an outer arch seven wide and seven high stepping in to its head, jambs of cut stone, and a block in, the
        // way itself five wide under the drawn-up grille; the same way on through the hall's wall
        BlockState grille = CapitalBlocks.PORTCULLIS.get().defaultBlockState().setValue(CapitalBlocks.PortcullisBlock.BOTTOM, true);
        for (int a = -4; a <= 4; a++) {
            int x = GATE_X + a, m = Math.abs(a);
            Direction side = a < 0 ? Direction.WEST : Direction.EAST;
            if (m == 4) {
                fill(x, g + 1, z1, x, g + 7, z1, trim());
                continue;
            }
            c.set(x, g + 1, z1 + 1, AIR); // no plinth across the threshold
            fill(x, g + 1, z1, x, g + 7, z1, AIR);
            if (m == 3) {
                c.set(x, g + 6, z1, step(side, true));
                c.set(x, g + 7, z1, trim());
            } else if (m == 2) c.set(x, g + 7, z1, step(side, true));
            if (m == 3) continue;
            for (int z = HZ1 - 1; z < z1; z++) {
                c.set(x, g, z, trim());
                fill(x, g + 1, z, x, g + 6, z, AIR);
                if (z == z1 - 1) c.set(x, g + 7, z, grille);
                else if (z <= HZ1) {
                    if (m == 2) c.set(x, g + 6, z, step(side, true));
                    c.set(x, g + 7, z, trim());
                }
            }
        }
        for (int a : new int[] {-4, 4}) c.set(GATE_X + a, g + 4, z1 + 1, CapitalFurniture.of("street_wall_lantern", Direction.SOUTH, 0)); // a lantern on a bracket either side
        fill(GATE_X - 2, g + 10, z1, GATE_X + 2, g + 15, z1, trim()); // the banner's panel, a hood over it
        for (int a = -2; a <= 2; a++) c.set(GATE_X + a, g + 15, z1 + 1, step(Direction.NORTH, true));
        c.set(GATE_X - 3, g + 15, z1 + 1, step(Direction.EAST, true));
        c.set(GATE_X + 3, g + 15, z1 + 1, step(Direction.WEST, true));
        // lights: more of them the higher the room
        lights(GATE_X - 1, z1, Direction.SOUTH, 2, g + 18, 3);
        lights(GATE_X, z1, Direction.SOUTH, 1, g + 26, 4);
        lights(GATE_X - 2, z1, Direction.SOUTH, 3, g + 34, 4);
        for (Direction f : new Direction[] {Direction.WEST, Direction.EAST}) {
            int x = f == Direction.WEST ? x0 : x1;
            lights(x, z1 - 3, f, 1, g + 10, 3);
            lights(x, z1 - 3, f, 1, g + 18, 3);
            lights(x, z1 - 5, f, 1, g + 26, 4);
            lights(x, (z0 + z1) / 2 - 1, f, 2, g + 34, 4);
        }
        lights(GATE_X - 1, z0, Direction.NORTH, 2, g + 36, 3);
        // within: the gate passage, a room over it at the gallery's level, three more above; a ladder up the south wall
        doorway(GATE_X - 1, HZ1 - 1, GATE_X, HZ1, g + UP + 1, 3);
        ladder(x1 - 3, z1 - 2, Direction.NORTH, g + UP + 1, g + 32);
        for (int dy : new int[] {0, UP, 16, 24, 32}) torch(x0 + 2, g + dy + 3, z1 - 4, Direction.EAST);
        for (int dy : new int[] {16, 24, 32}) torch(x1 - 2, g + dy + 3, z0 + 3, Direction.WEST);
    }

    /** A tower on the hall's end: three rooms over one another and one under the roof, doors from both of the hall's floors, a ladder. */
    private void cornerTower(int[] b, boolean west) {
        int x0 = b[0], z0 = b[1], x1 = b[2], z1 = b[3], cz = (z0 + z1) / 2, cx = (x0 + x1) / 2;
        tower(b, TOWER_TOP, new int[] {UP, 16, 24}, new int[] {UP, TOWER_TOP - 2}, 2.0, (x, y, z) -> false);
        Direction out = west ? Direction.WEST : Direction.EAST;
        int face = west ? x0 : x1, back = west ? x1 : x0;
        for (int dy : new int[] {3, UP + 3, 19, 27}) {
            lights(cx, z1, Direction.SOUTH, 1, g + dy, dy > 20 ? 4 : 3);
            lights(face, cz, out, 1, g + dy, dy > 20 ? 4 : 3);
        }
        lights(back, cz, out.getOpposite(), 1, g + 27, 3); // over the hall's roof
        for (int dy : new int[] {0, UP}) doorway(Math.min(back, back + out.getStepX()), cz, Math.max(back, back + out.getStepX()), cz + 1, g + dy + 1, 3);
        ladder(west ? x0 + 2 : x1 - 2, z0 + 3, out.getOpposite(), g + 1, g + 24);
        for (int dy : new int[] {0, UP, 16, 24}) torch(cx + 1, g + dy + 3, z0 + 2, Direction.SOUTH);
    }

    // ------------------------------------------------------------------------------------------------ the wing

    /**
     * The west wing: lower, the same stone under its own roof, gabled to the street and to the south. Its east wall, to
     * the yard, is left plain below the first floor: the lean-to gallery ({@link CapitalMeleeYard}) stands against it.
     * A door to the yard from each of its three rooms.
     */
    private void wing() {
        CapitalCastle.Hall w = c.hall(WX0, WZ0, WX1, WZ1, g).storeys(WUP, WEAVE - WUP).windows(CapitalCastle.NONE).ridge(false, true, true).found(g - 3).pitch(1.1).bay(1000).dormers(false)
                .rich(false, false, 0).build();
        int u = g + WUP, e = g + WEAVE, cx = (WX0 + WX1) / 2;
        for (int z : new int[] {33, 52, 70}) {
            doorway(WX1 - 1, z, WX1, z + 1, g + 1, 3);
            fill(WX1 + 1, g + 1, z, WX1 + 1, g + 1, z + 1, AIR);
        }
        for (int z : new int[] {28, 39, 46, 59, 65, 76}) {
            lights(WX1, z, Direction.EAST, 1, g + 2, 3);
            fill(WX1 + 1, g + 1, z - 1, WX1 + 1, g + 1, z + 1, AIR); // no sill under the lean-to
        }
        for (int z : new int[] {30, 48, 56, 74}) lights(WX1, z, Direction.EAST, 1, u + 3, 2); // none under a dormer
        for (int z : new int[] {40, 64}) dormer(w, Direction.EAST, z - WZ0, 2, 0);
        ridge(w, WZ0 + 2, WZ1 - 2, false);
        for (int z : new int[] {34, 42, 52, 63, 72}) buttress(WX0, z, Direction.WEST, 1, 1, e - 2, u - 1, u, false);
        for (int z : new int[] {38, 47, 57, 67, 76}) lights(WX0, z, Direction.WEST, 1, g + 2, 3);
        for (int z : new int[] {38, 57, 76}) lights(WX0, z, Direction.WEST, 1, u + 3, 2);
        for (int z : new int[] {46, 68}) dormer(w, Direction.WEST, WZ1 - z, 2, 0);
        for (Direction f : new Direction[] {Direction.NORTH, Direction.SOUTH}) {
            int z = f == Direction.NORTH ? WZ0 : WZ1;
            lights(cx - 1, z, f, 2, g + 2, 3);
            lights(cx - 2, z, f, 3, u + 2, 3);
            lights(cx, z, f, 1, e + 4, 3);
        }
        stack(w, WX0 + 7, 55, WX0 + 8, 56, w.ridge + 2);
    }

    // ------------------------------------------------------------------------------------------------ within

    /**
     * What makes the shell's insides rooms: the walls between them, the ways through, a flight of stone up from each
     * end of the hall and one in the wing, torches and lanterns. No furniture (phase 2).
     * <p>
     * The hall, from the west: the kitchen (x -350..-335), the mess (-333..-316), the Hall of Arms (-314..-276), the
     * armoury (-274..-258), the smithy (-256..-240). Over them: the recruits' dormitory west, the instructors' room and
     * the Guildmaster's chamber east, joined by the gallery through the Hall of Arms. The wing, from the north: the
     * quartermaster's store (z 26..41), the infirmary (43..62), the wash room (64..78), one loft over them.
     */
    private void rooms() {
        int u = g + UP, e = g + EAVE, in0 = HZ0 + 2, in1 = HZ1 - 2, ix0 = HX0 + 2, ix1 = HX1 - 2;
        for (int z = in0; z <= in1; z++) {
            for (int y = g + 1; y < u; y++) {
                c.set(-334, y, z, wall());
                c.set(-257, y, z, wall());
            }
            for (int y = u + 1; y < e; y++) c.set(-257, y, z, wall());
        }
        for (int x : new int[] {-334, XA, XB, -257}) doorway(x, 2, x, 3, g + 1, 3);
        doorway(-257, 2, -257, 3, u + 1, 3);
        for (int x : new int[] {XA, XB}) doorway(x, in1 - 1, x, in1, u + 1, 3); // the gallery's ends
        flight(-324, in0, Direction.EAST, Direction.SOUTH, g, UP);
        flight(-266, in0, Direction.WEST, Direction.SOUTH, g, UP);
        int[][] ground = {{ix0, -335}, {-333, XA - 1}, {XA + 1, XB - 1}, {XB + 1, -258}, {-256, ix1}}, upper = {{ix0, XA - 1}, {XB + 1, -258}, {-256, ix1}};
        for (int[] r : ground) light(r[0], in0, r[1], in1, g);
        for (int[] r : upper) light(r[0], in0, r[1], in1, u);
        for (int x = XA + 3; x < XB; x += 6) { // the Hall of Arms' walls higher up, the gallery
            torch(x, u + 4, in0, Direction.SOUTH);
            torch(x, u + 4, in1, Direction.NORTH);
        }
        CapitalSink.When attic = (lv, pos) -> lv.getBlockState(pos).isAir() && lv.getBlockState(pos.below()).is(Blocks.DARK_OAK_PLANKS);
        for (int x = ix0 + 5; x <= ix1; x += 10) // no corner of the roof space left dark
            for (int z : new int[] {in0 + 5, in1 - 5}) c.w.setIf(x, e + 1, z, Blocks.LANTERN.defaultBlockState(), attic);
        // the wing
        int wu = g + WUP, we = g + WEAVE, wx0 = WX0 + 2, wx1 = WX1 - 2, wz0 = WZ0 + 2, wz1 = WZ1 - 2, wm = (WX0 + WX1) / 2;
        for (int z : new int[] {42, 63}) {
            fill(wx0, g + 1, z, wx1, wu - 1, z, wall());
            doorway(wm, z, wm + 1, z, g + 1, 3);
        }
        flight(wx0, wz0 + 1, Direction.SOUTH, Direction.EAST, g, WUP);
        for (int[] r : new int[][] {{wz0, 41}, {43, 62}, {64, wz1}}) light(wx0, r[0], wx1, r[1], g);
        light(wx0, wz0, wx1, wz1, wu);
        for (int z = wz0 + 5; z <= wz1; z += 10) c.w.setIf(wm, we + 1, z, Blocks.LANTERN.defaultBlockState(), attic);
    }
}
