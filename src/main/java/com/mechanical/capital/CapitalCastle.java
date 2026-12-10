package com.mechanical.capital;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The King's castle (docs/capital-plan.md, landmarks 1 to 3) on its two terraces in the north-west: black stone like the
 * guards' steel (Royal Ashlar, dressed trim, a gilded string course), blue slate spires and the Capital's banners.
 * <p>
 * The outer bailey (the plan's level 36) is ringed by a curtain with a spired tower on each corner and a twin-towered
 * gatehouse where the parade street's ramp comes up; in it stand the knights' hall, the barracks, the stables and the
 * forge. The inner ward (level 46) has its own curtain and towers and a gate at the head of the long stair. On it the
 * palace: the keep east to west, the throne hall across it south to north with the great portal in its south gable and
 * twin spires at its north end, a wing down each side of the court, the chapel and the guard hall at the court's mouth.
 * <p>
 * Everything is written in the plan's coordinates (blocks from the city's middle, y absolute) through a
 * {@link CapitalWall}'s sink, in {@link #parts} that each name the box they write in (CapitalRing makes a step of each).
 */
final class CapitalCastle {
    /** A piece of the castle and the plan box (with its margin) it writes in. */
    record Part(String name, int x0, int z0, int x1, int z1, Consumer<CapitalCastle> build) {}

    /** The palace's axis (the long stair, the court, the portal, the throne), and the parade's, where the outer gate stands. */
    static final int AXIS = -232, GATE_X = -190;
    static final int[][] OUTER = {{-420, -300}, {-402, -498}, {-292, -548}, {-122, -542}, {-52, -468}, {-56, -308}, {-122, -244}, {-262, -244}, {-372, -260}};
    static final int[][] INNER = {{-352, -380}, {-345, -500}, {-272, -524}, {-160, -520}, {-112, -466}, {-116, -378}, {-170, -362}, {-290, -362}};
    /** The middle the curtains face away from. */
    private static final int MID_X = -236, MID_Z = -410;

    private static final CapitalPlan PLAN = CapitalPlan.PLAN;
    private static final int CASTLE = PLAN.districts.indexOf("castle"), BUILDING = PLAN.kinds.indexOf("building");

    final CapitalWall w;
    /** The top ground block of the town below, of the outer bailey and of the inner ward. */
    final int town, outer, inner;
    /** The field's ground (first free y) at plan (x, z), for a piece that stands on the land outside the wall (CapitalForecourt); null for the rest. */
    java.util.function.IntBinaryOperator ground;

    CapitalCastle(CapitalWall w, int base) {
        this.w = w;
        town = base + 24;
        outer = base + 36;
        inner = base + 46;
    }

    /** Whether plan (x, z) is the castle's (CapitalStreetLife keeps off it). */
    static boolean in(int x, int z) {
        return PLAN.district(x, z) == CASTLE;
    }

    // ------------------------------------------------------------------------------------------------ blocks

    static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** The stone a builder works in: the castle's blackened stone, slate and gold, or the Magic Guild's pale stone, violet tile and silver. */
    record Look(Block wall, Block trim, Block gilt, Block post, Block slab, Block stairs, Block roof, Block roofSlab, Block roofStairs, Block pane, Block finial) {}

    /** Made on first use: the blocks are not registered yet when this class is first loaded. */
    static final class Looks {
        static final Look ROYAL = new Look(CapitalBlocks.ROYAL_ASHLAR.get(), CapitalBlocks.ROYAL_DRESSED.get(), CapitalBlocks.ROYAL_GILDED.get(), CapitalBlocks.ROYAL_DRESSED_WALL.get(),
                CapitalBlocks.ROYAL_DRESSED_SLAB.get(), CapitalBlocks.ROYAL_DRESSED_STAIRS.get(), CapitalBlocks.SLATE.get(), CapitalBlocks.SLATE_SLAB.get(), CapitalBlocks.SLATE_STAIRS.get(),
                CapitalBlocks.ROYAL_LEADED_PANE.get(), Blocks.GOLD_BLOCK);
        static final Look ARCANE = new Look(CapitalBlocks.ARCANE_ASHLAR.get(), CapitalBlocks.ARCANE_DRESSED.get(), CapitalBlocks.ARCANE_SILVERED.get(), CapitalBlocks.ARCANE_DRESSED_WALL.get(),
                CapitalBlocks.ARCANE_DRESSED_SLAB.get(), CapitalBlocks.ARCANE_DRESSED_STAIRS.get(), CapitalBlocks.ARCANE_TILE.get(), CapitalBlocks.ARCANE_TILE_SLAB.get(),
                CapitalBlocks.ARCANE_TILE_STAIRS.get(), CapitalBlocks.ARCANE_LEADED_PANE.get(), CapitalBlocks.ARCANE_CRYSTAL.get());
        /** The Melee Guild's: rough grey rubble, cut stone, an iron-banded course, red-brown tiles, iron on its points. */
        static final Look MARTIAL = new Look(CapitalBlocks.MARTIAL_RUBBLE.get(), CapitalBlocks.MARTIAL_DRESSED.get(), CapitalBlocks.MARTIAL_BANDED.get(), CapitalBlocks.MARTIAL_DRESSED_WALL.get(),
                CapitalBlocks.MARTIAL_DRESSED_SLAB.get(), CapitalBlocks.MARTIAL_DRESSED_STAIRS.get(), CapitalBlocks.MARTIAL_TILE.get(), CapitalBlocks.MARTIAL_TILE_SLAB.get(),
                CapitalBlocks.MARTIAL_TILE_STAIRS.get(), CapitalBlocks.MARTIAL_LEADED_PANE.get(), CapitalBlocks.MARTIAL_IRON.get());
        /** The Cathedral's: warm ivory limestone, a moulded string course, black slates, dull gold on its points (its glass is its own, CapitalCathedral). */
        static final Look SACRED = new Look(CapitalBlocks.CATHEDRAL_ASHLAR.get(), CapitalBlocks.CATHEDRAL_DRESSED.get(), CapitalBlocks.CATHEDRAL_BANDED.get(), CapitalBlocks.CATHEDRAL_DRESSED_WALL.get(),
                CapitalBlocks.CATHEDRAL_DRESSED_SLAB.get(), CapitalBlocks.CATHEDRAL_DRESSED_STAIRS.get(), CapitalBlocks.CATHEDRAL_SLATE.get(), CapitalBlocks.CATHEDRAL_SLATE_SLAB.get(),
                CapitalBlocks.CATHEDRAL_SLATE_STAIRS.get(), Blocks.GLASS_PANE, CapitalBlocks.CATHEDRAL_FINIAL.get());
    }

    /** The look of what the thread is building now (a step is built on one thread): the castle's unless a builder says otherwise. */
    static final ThreadLocal<Look> LOOK = ThreadLocal.withInitial(() -> Looks.ROYAL);

    static BlockState wall() {
        return LOOK.get().wall.defaultBlockState();
    }

    static BlockState trim() {
        return LOOK.get().trim.defaultBlockState();
    }

    static BlockState gilt() {
        return LOOK.get().gilt.defaultBlockState();
    }

    static BlockState post() {
        return LOOK.get().post.defaultBlockState();
    }

    static BlockState slab(boolean top) {
        return LOOK.get().slab.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }

    static BlockState step(Direction facing, boolean inverted) {
        return CapitalWall.stairs(LOOK.get().stairs.defaultBlockState(), facing, inverted);
    }

    static BlockState slate() {
        return LOOK.get().roof.defaultBlockState();
    }

    static BlockState slateStep(Direction facing) {
        return CapitalWall.stairs(LOOK.get().roofStairs.defaultBlockState(), facing, false);
    }

    static BlockState slateSlab() {
        return LOOK.get().roofSlab.defaultBlockState();
    }

    /** A pane (glass or bars) joined along the wall it stands in, which faces f. */
    static BlockState pane(Block b, Direction f) {
        boolean x = f.getAxis() == Direction.Axis.Z;
        return b.defaultBlockState().setValue(IronBarsBlock.EAST, x).setValue(IronBarsBlock.WEST, x).setValue(IronBarsBlock.NORTH, !x).setValue(IronBarsBlock.SOUTH, !x);
    }

    /** The way the wall being glazed faces: its panes join along it. */
    private Direction glaze = Direction.NORTH;

    /** A pane of clear leaded glass in the wall being glazed. */
    BlockState glass() {
        return pane(LOOK.get().pane, glaze);
    }

    /** The rod on a point or along a ridge: the castle's and the Magic Guild's of bright metal, the Melee Guild's an iron spike. */
    static BlockState rod() {
        return LOOK.get() == Looks.MARTIAL ? Blocks.IRON_BARS.defaultBlockState() : Blocks.LIGHTNING_ROD.waxed().unaffected().defaultBlockState();
    }

    static BlockState banner(Direction f, boolean large) {
        return CapitalBlocks.BANNER.get().defaultBlockState().setValue(CapitalBlocks.BannerBlock.FACING, f).setValue(CapitalBlocks.BannerBlock.LARGE, large);
    }

    void set(int x, int y, int z, BlockState s) {
        w.set(x, y, z, s);
    }

    void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++)
                for (int y = y0; y <= y1; y++) set(x, y, z, s);
    }

    static long hash(int a, int b, int c) {
        long h = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        return (h ^ h >>> 32) & 0x7FFFFFFF;
    }

    /** Facing out from (cx, cz) at (x, z), by the larger offset. */
    static Direction out(int x, int z, int cx, int cz) {
        return CapitalWall.out(x, z, cx, cz);
    }

    /** A gilded finial: a ball of gold on the point, a rod over it, and on the great spires a pennant. */
    void finial(int x, int y, int z, boolean flag) {
        set(x, y, z, LOOK.get().finial.defaultBlockState());
        if (LOOK.get().finial instanceof CapitalBlocks.CrystalBlock) set(x, y + 1, z, LOOK.get().finial.defaultBlockState()); // the guild's points are crystal, two high
        else set(x, y + 1, z, rod());
        if (flag) w.flag(x, y + 1, z);
    }

    // ------------------------------------------------------------------------------------------------ round towers

    /**
     * A round tower of radius r at (cx, cz): solid from y0 to its ground floor f0, floors every {@code storey} up to its
     * roof walk at top; a battered foot, a ledge at each floor (gilded under the crown), slit windows winding up it, and
     * a crown: battlements on corbels round {@code drum} more blocks of a narrower drum under a steep cone (drum 0: the
     * cone straight on the corbels, its eaves over them).
     */
    void tower(int cx, int cz, double r, int y0, int f0, int top, int storey, int drum, boolean flag) {
        tower(cx, cz, r, y0, f0, top, storey, drum, flag, 2.3);
    }

    void tower(int cx, int cz, double r, int y0, int f0, int top, int storey, int drum, boolean flag, double pitch) {
        tower(cx, cz, r, y0, f0, top, storey, drum, flag, pitch, storey);
    }

    /** {@code first}: how high its first floor lies over its ground floor (a curtain's tower has it at the wall walk). */
    void tower(int cx, int cz, double r, int y0, int f0, int top, int storey, int drum, boolean flag, double pitch, int first) {
        int R = (int) Math.ceil(r) + 3;
        for (int x = cx - R; x <= cx + R; x++)
            for (int z = cz - R; z <= cz + R; z++) {
                double d = Math.hypot(x - cx, z - cz);
                Direction o = out(x, z, cx, cz);
                if (d <= r) {
                    boolean shell = d > r - 2;
                    for (int y = y0; y <= top; y++) {
                        boolean floor = y <= f0 || y == top || y >= f0 + first && (y - f0 - first) % storey == 0 && y < top - 3;
                        set(x, y, z, shell ? (y == top - 2 ? gilt() : wall()) : floor ? (y <= f0 || y == top ? wall() : LOOK.get() == Looks.ARCANE ? CapitalFurniture.of("arcane_floor", Direction.NORTH, 0) : Blocks.DARK_OAK_PLANKS.defaultBlockState()) : AIR);
                    }
                } else if (d <= r + 1) {
                    for (int y = y0; y <= f0 + 1; y++) set(x, y, z, wall()); // the battered foot
                    set(x, f0 + 2, z, step(o.getOpposite(), false));
                    for (int y = f0 + storey; y < top - 6; y += storey) set(x, y, z, step(o.getOpposite(), true)); // a ledge a floor
                    set(x, top, z, step(o.getOpposite(), true)); // the corbel course
                    if (drum > 0) {
                        set(x, top + 1, z, trim());
                        double a = Math.atan2(z - cz, x - cx);
                        int n = 3 * (int) Math.round(2 * Math.PI * (r + 0.8) / 3), seg = (int) Math.floor((a + Math.PI) / (2 * Math.PI) * n);
                        if (Math.floorMod(seg, 3) != 2) {
                            set(x, top + 2, z, trim());
                            set(x, top + 3, z, slab(false));
                        }
                    }
                } else if (d <= r + 2 && f0 - y0 > 2) {
                    for (int y = y0; y <= f0 - 2; y++) set(x, y, z, wall());
                    set(x, f0 - 1, z, step(o.getOpposite(), false));
                }
            }
        // slit windows: one a floor on each of the four sides, each side's a little off the last floor's
        for (int y = f0 + 3, k = 0; y < top - 5; y += storey, k++)
            for (Direction f : Direction.Plane.HORIZONTAL) {
                int off = (int) (hash(cx, cz, y * 4 + f.get2DDataValue()) % 5) - 2;
                slit(cx, cz, r, f, off, y, Math.min(3, storey - 4), hash(cx, y, cz + f.get2DDataValue()) % 3 != 0);
            }
        double cr = r + 1.7; // the cone's foot
        int cy = top + 1;
        if (drum > 0) {
            double dr = r - 3;
            for (int x = cx - R; x <= cx + R; x++)
                for (int z = cz - R; z <= cz + R; z++) {
                    double d = Math.hypot(x - cx, z - cz);
                    if (d <= dr) for (int y = top + 1; y <= top + drum; y++) set(x, y, z, d > dr - 1.5 || y == top + drum ? (y == top + drum - 1 ? gilt() : wall()) : AIR);
                    else if (d <= dr + 1) set(x, top + drum, z, step(out(x, z, cx, cz).getOpposite(), true));
                }
            for (Direction f : Direction.Plane.HORIZONTAL) slit(cx, cz, dr, f, 0, top + 2, Math.max(2, drum - 5), true);
            cr = dr + 1.7;
            cy = top + drum + 1;
        }
        cone(cx, cz, cr, cy, pitch, flag);
        new CapitalCastleRooms(this).tower(cx, cz, r, f0, top, storey, first, LOOK.get() != Looks.ARCANE); // the guild fits its own towers
    }

    /** A steep cone of slate from radius r at y up to a gilded finial: a shell, each column topped with a stair facing in, eaves flared one out. */
    void cone(int cx, int cz, double r, int y, double pitch, boolean flag) {
        int R = (int) Math.ceil(r) + 1;
        for (int x = cx - R; x <= cx + R; x++)
            for (int z = cz - R; z <= cz + R; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d > r + 1) continue;
                if (d > r) { // the flared eaves
                    set(x, y, z, slateSlab());
                    continue;
                }
                int h = y + (int) (pitch * (r - d));
                for (int yy = Math.max(y, h - (int) Math.ceil(pitch) - 1); yy < h; yy++) set(x, yy, z, slate());
                set(x, h, z, d < 0.5 ? slate() : slateStep(out(x, z, cx, cz).getOpposite()));
            }
        finial(cx, y + (int) (pitch * r) + 1, cz, flag);
    }

    /** A slit window n high sunk in the tower's wall facing f, off to the side of its middle. */
    void slit(int cx, int cz, double r, Direction f, int off, int y0, int n, boolean lit) {
        Direction side = f.getClockWise();
        int x = cx + side.getStepX() * off, z = cz + side.getStepZ() * off;
        while (Math.hypot(x + f.getStepX() - cx, z + f.getStepZ() - cz) <= r) {
            x += f.getStepX();
            z += f.getStepZ();
        }
        glaze = f;
        for (int y = y0; y < y0 + n; y++) {
            set(x, y, z, AIR);
            set(x - f.getStepX(), y, z - f.getStepZ(), glass());
        }
        set(x, y0 + n, z, step(f.getOpposite(), true));
        set(x, y0 - 1, z, trim());
    }

    /** A banner down the tower's face looking f, its rod at y. */
    void towerBanner(int cx, int cz, double r, Direction f, int y, boolean large) {
        int x = cx, z = cz;
        while (Math.hypot(x - cx, z - cz) <= r + 1) {
            x += f.getStepX();
            z += f.getStepZ();
        }
        set(x, y, z, banner(f, large));
    }

    /** A doorway two wide and three high through a tower's wall at y, towards (tx, tz). */
    void door(int cx, int cz, double r, int tx, int tz, int y) {
        double l = Math.hypot(tx - cx, tz - cz), ux = (tx - cx) / l, uz = (tz - cz) / l;
        int R = (int) Math.ceil(r);
        for (int x = cx - R; x <= cx + R; x++)
            for (int z = cz - R; z <= cz + R; z++) {
                double dx = x - cx, dz = z - cz, d = Math.hypot(dx, dz);
                if (d > r + 1 || d < r - 2.5 || dx * ux + dz * uz < 0 || Math.abs(dx * uz - dz * ux) > 1.0) continue;
                for (int yy = y; yy <= y + 2; yy++) set(x, yy, z, AIR);
            }
    }

    // ------------------------------------------------------------------------------------------------ curtains

    /**
     * A curtain wall from a to b, five thick, from y0 up to its walk; battlements on corbels on its outer side (away
     * from the castle's middle), a low coping on the inner, a gilded course under the corbels, pilasters every sixteen
     * with a barred loop between them. Left out between {@code gap0} and {@code gap1} along it (a gate), if gap1 > gap0.
     */
    void curtain(int[] a, int[] b, int y0, int walk, double gap0, double gap1) {
        double l = Math.hypot(b[0] - a[0], b[1] - a[1]), ux = (b[0] - a[0]) / l, uz = (b[1] - a[1]) / l;
        double nx = uz, nz = -ux;
        if (nx * ((a[0] + b[0]) / 2.0 - MID_X) + nz * ((a[1] + b[1]) / 2.0 - MID_Z) < 0) {
            nx = -nx;
            nz = -nz;
        }
        double k = Math.abs(nx) + Math.abs(nz) > 1.2 ? 1.2 : 1; // a slanted wall's layers are wider, so none is skipped
        Direction outward = Math.abs(nx) > Math.abs(nz) ? (nx > 0 ? Direction.EAST : Direction.WEST) : (nz > 0 ? Direction.SOUTH : Direction.NORTH);
        int x0 = Math.min(a[0], b[0]) - 6, x1 = Math.max(a[0], b[0]) + 6, z0 = Math.min(a[1], b[1]) - 6, z1 = Math.max(a[1], b[1]) + 6;
        java.util.Set<Integer> armed = new java.util.HashSet<>(); // one engine or store a place along the wall, however the cells fall
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                double dx = x - a[0], dz = z - a[1], t = dx * ux + dz * uz;
                if (t < 0 || t > l || gap1 > gap0 && t > gap0 && t < gap1) continue;
                int layer = (int) Math.floor((dx * nx + dz * nz) / k + 2.5); // 0 the inner face .. 4 the outer, 5 the parapet
                if (layer < 0 || layer > 5) continue;
                int along = (int) Math.floor(t);
                int bay = Math.floorMod(along, 16);
                if (layer <= 4) {
                    for (int y = y0; y <= walk; y++) set(x, y, z, layer == 4 && y == walk - 2 ? gilt() : wall());
                    if (layer == 0) set(x, walk + 1, z, slab(false));
                    if (layer == 4 && bay == 8)
                        for (int y = walk - 9; y < walk - 6; y++) set(x, y, z, pane(Blocks.IRON_BARS, outward));
                    if (layer == 2 && bay == 0) set(x, walk + 1, z, CapitalBlocks.BRAZIER.get().defaultBlockState());
                    if (layer == 2 && bay == 6 && Math.floorMod(Math.floorDiv(along, 16), 4) == 1 && !(t < 6 || t > l - 6 || gap1 > gap0 && t > gap0 - 6 && t < gap1 + 6)
                            && armed.add(-1 - along)) // a sentry on the walk, every fourth bay
                        who(x, walk + 1, z, outward, CapitalCastleFolk.guard(Math.floorMod(Math.floorDiv(along, 16), 8) == 1 ? GuardKind.CROSSBOWMAN : GuardKind.SPEARMAN));
                    boolean ends = t < 6 || t > l - 6 || gap1 > gap0 && t > gap0 - 6 && t < gap1 + 6; // clear of the towers and the gate
                    if (layer == 4 && !ends && (bay == 4 || bay == 8 || bay == 12) && armed.add(along)) {
                        int n = Math.floorDiv(along, 16);
                        if (bay == 8 && n % 2 == 0) { // a bolt thrower trained over the battlements, its winch behind
                            set(x, walk + 1, z, fx("ballista", outward, 0));
                            set(x - outward.getStepX(), walk + 1, z - outward.getStepZ(), fx("ballista", outward, 1));
                        } else if (bay == 8) set(x, walk + 1, z, fx("arrow_barrel", outward.getOpposite(), 0));
                        else if (bay == 4) set(x, walk + 1, z, fx(n % 2 == 0 ? "bolt_stand" : "stone_pile", outward.getOpposite(), 0));
                        else if (Math.floorMod(along, 3) != 2) set(x, walk + 2, z, fx("torch", outward.getOpposite(), 0)); // a torch on the parapet's inner face
                    }
                    continue;
                }
                if (bay < 2) for (int y = y0; y < walk; y++) set(x, y, z, wall()); // a pilaster
                set(x, walk, z, step(outward.getOpposite(), true));
                set(x, walk + 1, z, trim());
                if (Math.floorMod(along, 3) != 2) {
                    set(x, walk + 2, z, trim());
                    set(x, walk + 3, z, slab(false));
                }
            }
    }

    // ------------------------------------------------------------------------------------------------ halls

    /** Window kinds a storey: none, a barred loop, a pointed pair, a tall traceried light. */
    static final int NONE = 0, LOOP = 1, PAIR = 2, TALL = 3;

    /** Shapes other buildings fill: no window, pier or dormer is set where it would look into one. */
    static final List<double[]> SOLIDS = new ArrayList<>();

    private static boolean solid(int x, int z) {
        for (double[] s : SOLIDS)
            if (s.length == 3 ? Math.hypot(x - s[0], z - s[1]) <= s[2] : x >= s[0] && x <= s[2] && z >= s[1] && z <= s[3]) return true;
        return false;
    }

    /**
     * A stone hall on the box x0..x1, z0..z1 (its outer faces): walls two thick from {@code found} up, a floor at f0
     * and one at each storey, piers between its bays, a window a bay a storey (by {@code windows}), a gilded course at
     * the first floor, a corbelled cornice and a steep slate roof whose ridge runs along x or z, with dormers; at each
     * end of the ridge a gable standing over the roof, coped and finialled, or a hip.
     */
    final class Hall {
        final int x0, z0, x1, z1, f0;
        int found;
        int[] storeys = {7};
        int[] windows = {PAIR};
        boolean ridgeX, gableLo = true, gableHi = true, dormers = true, clear, pinnacles, crest;
        int chimneys;
        final java.util.Set<Direction> blind = java.util.EnumSet.noneOf(Direction.class);
        int bay = 7;
        double pitch = 1;
        /** Set by {@link #build}: the eaves' y (the wall's top course) and the ridge's. */
        int eave, ridge;

        Hall(int x0, int z0, int x1, int z1, int f0) {
            this.x0 = x0;
            this.z0 = z0;
            this.x1 = x1;
            this.z1 = z1;
            this.f0 = f0;
            found = f0 - 3;
        }

        Hall storeys(int... s) {
            storeys = s;
            return this;
        }

        Hall windows(int... k) {
            windows = k;
            return this;
        }

        Hall ridge(boolean alongX, boolean gableLo, boolean gableHi) {
            ridgeX = alongX;
            this.gableLo = gableLo;
            this.gableHi = gableHi;
            return this;
        }

        Hall found(int y) {
            found = y;
            return this;
        }

        Hall pitch(double p) {
            pitch = p;
            return this;
        }

        Hall bay(int b) {
            bay = b;
            return this;
        }

        Hall dormers(boolean d) {
            dormers = d;
            return this;
        }

        /** Piers that end in pinnacles over the eaves, a crest of rods along the ridge, n chimney stacks. */
        Hall rich(boolean pinnacles, boolean crest, int chimneys) {
            this.pinnacles = pinnacles;
            this.crest = crest;
            this.chimneys = chimneys;
            return this;
        }

        /** No windows of its own on the face looking f (set by hand afterwards). */
        Hall blind(Direction f) {
            blind.add(f);
            return this;
        }

        /** Empties its inside first (it stands across another hall). */
        Hall clear() {
            clear = true;
            return this;
        }

        int eaveY() {
            int y = f0;
            for (int s : storeys) y += s;
            return y;
        }

        /** How far in from the eaves (or a hipped end) column (x, z) lies; the roof's height over the eaves follows. */
        private double in(int x, int z) {
            double across = ridgeX ? Math.min(z - (z0 - 1), z1 + 1 - z) : Math.min(x - (x0 - 1), x1 + 1 - x);
            double lo = ridgeX ? x - (x0 - 1) : z - (z0 - 1), hi = ridgeX ? x1 + 1 - x : z1 + 1 - z;
            if (!gableLo) across = Math.min(across, lo);
            if (!gableHi) across = Math.min(across, hi);
            return across;
        }

        int roofY(int x, int z) {
            return eave + 1 + (int) Math.floor(in(x, z) * pitch);
        }

        Hall build() {
            eave = eaveY();
            double half = ((ridgeX ? z1 - z0 : x1 - x0) + 2) / 2.0;
            ridge = eave + 1 + (int) Math.floor(half * pitch);
            if (clear) fill(x0 + 2, f0 + 1, z0 + 2, x1 - 2, ridge - 2, z1 - 2, AIR);
            // the walls, the floors
            for (int x = x0; x <= x1; x++)
                for (int z = z0; z <= z1; z++) {
                    int e = Math.min(Math.min(x - x0, x1 - x), Math.min(z - z0, z1 - z));
                    if (e < 2) {
                        boolean corner = e == 0 && (x == x0 || x == x1) && (z == z0 || z == z1);
                        for (int y = found; y <= eave; y++) set(x, y, z, corner && y > f0 ? trim() : wall());
                        continue;
                    }
                    set(x, f0, z, CapitalBlocks.paving(CapitalBlocks.Paving.FLAG, 0, new BlockPos(x, f0, z)));
                    for (int y = f0 - 1; y >= found; y--) set(x, y, z, wall());
                    int y = f0;
                    for (int s : storeys) {
                        y += s;
                        set(x, y, z, Blocks.DARK_OAK_PLANKS.defaultBlockState());
                    }
                }
            int y = f0;
            for (int i = 0; i < storeys.length; i++) {
                if (i > 0) course(y, i == 1 ? gilt() : trim());
                y += storeys[i];
            }
            for (Direction f : Direction.Plane.HORIZONTAL) face(f);
            roof();
            return this;
        }

        /** The outer skin at y all the way round, of s. */
        private void course(int y, BlockState s) {
            for (int x = x0; x <= x1; x++) {
                set(x, y, z0, s);
                set(x, y, z1, s);
            }
            for (int z = z0; z <= z1; z++) {
                set(x0, y, z, s);
                set(x1, y, z, s);
            }
        }

        /** The block i along the face looking f (from its left corner as seen from outside... its clockwise way), d out from the wall's face. */
        int[] at(Direction f, int i, int d) {
            Direction a = f.getClockWise();
            int ox = f == Direction.NORTH || f == Direction.WEST ? x0 : x1, oz = f == Direction.NORTH || f == Direction.EAST ? z0 : z1;
            return new int[] {ox + a.getStepX() * i + f.getStepX() * d, oz + a.getStepZ() * i + f.getStepZ() * d};
        }

        int length(Direction f) {
            return f.getAxis() == Direction.Axis.Z ? x1 - x0 + 1 : z1 - z0 + 1;
        }

        /** One face: the foot, piers, windows, the cornice. */
        private void face(Direction f) {
            int len = length(f), n = Math.max(1, Math.round((len - 2) / (float) bay));
            boolean gable = ridgeX == (f.getAxis() == Direction.Axis.X) && (f == Direction.WEST || f == Direction.NORTH ? gableLo : gableHi);
            for (int i = -1; i <= len; i++) {
                int[] p = at(f, i, 1);
                if (solid(p[0] + f.getStepX(), p[1] + f.getStepZ())) continue;
                set(p[0], f0 + 1, p[1], step(f.getOpposite(), false)); // the foot
                for (int yy = found; yy <= f0; yy++) set(p[0], yy, p[1], wall());
                if (!gable) set(p[0], eave, p[1], step(f.getOpposite(), true)); // the cornice
            }
            for (int k = 0; k <= n; k++) {
                int b = 1 + Math.round(k * (len - 2) / (float) n);
                if (k > 0 && k < n) pier(f, b, gable);
                if (k == n) break;
                int b1 = 1 + Math.round((k + 1) * (len - 2) / (float) n), c = (b + b1) / 2;
                int[] q = at(f, c, 3);
                if (solid(q[0], q[1]) || blind.contains(f)) continue;
                int y = f0;
                for (int s = 0; s < storeys.length; s++) {
                    window(f, c, y, storeys[s], windows[Math.min(s, windows.length - 1)], b1 - b);
                    y += storeys[s];
                }
            }
        }

        /** A pier at i along the face: two out to the first floor, one out to under the eaves, each set-off weathered. */
        private void pier(Direction f, int i, boolean gable) {
            int[] q = at(f, i, 3);
            if (solid(q[0], q[1])) return;
            int first = f0 + storeys[0], up = eave - (gable ? 0 : 2);
            int[] p1 = at(f, i, 1), p2 = at(f, i, 2);
            for (int y = found; y < up; y++) set(p1[0], y, p1[1], y == first && storeys.length > 1 ? gilt() : wall());
            set(p1[0], up, p1[1], step(f.getOpposite(), false));
            if (storeys.length > 1 || storeys[0] > 12) {
                int lo = storeys.length > 1 ? first - 1 : f0 + storeys[0] / 2;
                for (int y = found; y < lo; y++) set(p2[0], y, p2[1], wall());
                set(p2[0], lo, p2[1], step(f.getOpposite(), false));
            }
            if (gable || pinnacles) { // a pinnacle
                for (int y = up; y <= eave + 1; y++) set(p1[0], y, p1[1], trim());
                set(p1[0], eave + 2, p1[1], post());
                set(p1[0], eave + 3, p1[1], post());
            }
        }

        /**
         * A window of the given kind in the storey from floor y, s high, its middle at c along the face; the bay bw wide.
         * The glass stands in the wall's inner skin, so each light is a deep reveal under a pointed head.
         */
        private void window(Direction f, int c, int y, int s, int kind, int bw) {
            if (kind == NONE) return;
            if (kind == LOOP) {
                int[] p = at(f, c, 0), q = at(f, c, -1);
                for (int yy = y + 2; yy <= y + 3; yy++) {
                    set(p[0], yy, p[1], pane(Blocks.IRON_BARS, f));
                    set(q[0], yy, q[1], AIR);
                }
                return;
            }
            boolean tall = kind == TALL;
            light(f, c, tall ? y + 4 : y + 2, tall && bw >= 7 ? 3 : 2, tall ? Math.max(5, s - 10) : Math.min(4, s - 4));
        }

        /**
         * A pointed light {@code wide} (2, or 3 with a stone mullion) and {@code high} from its sill, its middle at c along
         * the face looking f.
         */
        void light(Direction f, int c, int sill, int wide, int high) {
            Direction a = f.getClockWise();
            glaze = f;
            int left = c - wide / 2, top = sill + high;
            for (int j = -1; j <= wide; j++) {
                int[] p = at(f, left + j, 0), q = at(f, left + j, -1);
                if (j < 0 || j == wide) { // the jambs
                    for (int yy = sill - 1; yy <= top + 1; yy++) set(p[0], yy, p[1], trim());
                    continue;
                }
                boolean mullion = wide == 3 && j == 1;
                for (int yy = sill; yy < top; yy++) {
                    set(p[0], yy, p[1], mullion ? post() : AIR);
                    set(q[0], yy, q[1], glass());
                }
                set(p[0], sill - 1, p[1], gilt());
                set(p[0], top, p[1], mullion ? trim() : step(j == 0 ? a.getOpposite() : a, true));
                set(p[0], top + 1, p[1], trim());
                int[] l = at(f, left + j, 1);
                set(l[0], sill - 1, l[1], slab(true)); // the sill's ledge
            }
        }

        /** How high the opening of a pointed arch of half-width hw and apex y stands a columns off its middle (below y0: shut). */
        private int head(int a, int hw, int apex) {
            return Math.abs(a) > hw ? Integer.MIN_VALUE : apex - Math.max(0, Math.abs(a) - Math.max(0, hw - 3));
        }

        /**
         * A great traceried window in the face looking f, its middle at c: 2 * hw + 1 wide, stone mullions every third
         * column, pointed, glazed in clear leaded glass, framed in dressed stone.
         */
        void great(Direction f, int c, int sill, int hw, int high) {
            Direction a = f.getClockWise();
            glaze = f;
            int apex = sill + high - 1;
            for (int d = -hw - 1; d <= hw + 1; d++) {
                int[] p = at(f, c + d, 0), q = at(f, c + d, -1);
                int top = head(d, hw, apex);
                if (Math.abs(d) > hw) {
                    for (int yy = sill - 1; yy <= head(d < 0 ? -hw : hw, hw, apex) + 1; yy++) set(p[0], yy, p[1], trim());
                    continue;
                }
                boolean mullion = Math.floorMod(d, 3) == 0;
                for (int yy = sill; yy <= top; yy++) {
                    set(p[0], yy, p[1], mullion && yy < top - 1 ? post() : AIR);
                    set(q[0], yy, q[1], glass());
                }
                set(p[0], sill - 1, p[1], trim());
                set(p[0], top + 1, p[1], Math.abs(d) > Math.max(0, hw - 3) ? step(d < 0 ? a.getOpposite() : a, true) : trim());
                set(p[0], top + 2, p[1], trim());
                int[] l = at(f, c + d, 1);
                set(l[0], sill - 1, l[1], slab(true));
            }
        }

        /**
         * A portal in the face looking f, its middle at c: a pointed way 2 * hw + 1 wide to apex, sunk in three orders
         * (a porch of dressed stone standing one out, the wall's two skins each a block narrower), a gablet over the porch.
         */
        void portal(Direction f, int c, int hw, int apex) {
            Direction a = f.getClockWise();
            for (int layer = 1; layer >= -1; layer--) {
                int w = hw + layer, ap = apex + layer;
                for (int d = -hw - 3; d <= hw + 3; d++) {
                    int[] p = at(f, c + d, layer);
                    int top = head(d, w, ap);
                    for (int yy = f0 + 1; yy <= apex + 3; yy++) {
                        boolean open = yy <= top;
                        if (open) set(p[0], yy, p[1], AIR);
                        else if (layer == 1 ? Math.abs(d) <= hw + 2 && yy <= apex + 3 - Math.max(0, Math.abs(d) - 2) / 2 : Math.abs(d) <= w + 1 && yy <= ap + 2) set(p[0], yy, p[1], trim());
                    }
                    if (top > f0 && Math.abs(d) > Math.max(0, w - 3)) set(p[0], top + 1, p[1], step(d < 0 ? a.getOpposite() : a, true));
                }
            }
            int[] g = at(f, c, 1);
            set(g[0], apex + 4, g[1], trim());
            finial(g[0], apex + 5, g[1], false);
            for (int side = -1; side <= 1; side += 2) { // a lantern post each side of the way
                int[] l = at(f, c + side * (hw + 3), 2);
                set(l[0], f0 + 1, l[1], trim());
                set(l[0], f0 + 2, l[1], post());
                set(l[0], f0 + 3, l[1], post());
                set(l[0], f0 + 4, l[1], Blocks.LANTERN.defaultBlockState());
            }
        }

        /** The roof: a slate shell from one out over the eaves up to the ridge, gables standing a course over it, dormers. */
        private void roof() {
            Direction lo = ridgeX ? Direction.WEST : Direction.NORTH, hi = lo.getOpposite();
            int thick = (int) Math.ceil(pitch) + 1;
            for (int x = x0 - 1; x <= x1 + 1; x++)
                for (int z = z0 - 1; z <= z1 + 1; z++) {
                    boolean endLo = ridgeX ? x <= x0 : z <= z0, endHi = ridgeX ? x >= x1 : z >= z1;
                    boolean gable = endLo && gableLo || endHi && gableHi;
                    boolean beyond = ridgeX ? x < x0 && gableLo || x > x1 && gableHi : z < z0 && gableLo || z > z1 && gableHi;
                    if (beyond) continue;
                    int h = roofY(x, z);
                    double d = in(x, z);
                    // which way the roof rises here
                    double across = ridgeX ? Math.min(z - (z0 - 1), z1 + 1 - z) : Math.min(x - (x0 - 1), x1 + 1 - x);
                    Direction up;
                    if (d == across) up = ridgeX ? (z - (z0 - 1) <= z1 + 1 - z ? Direction.SOUTH : Direction.NORTH) : (x - (x0 - 1) <= x1 + 1 - x ? Direction.EAST : Direction.WEST);
                    else up = (ridgeX ? x - (x0 - 1) : z - (z0 - 1)) == d ? hi : lo;
                    boolean top = ridgeX ? Math.abs(z - (z0 - 1) - (z1 + 1 - z)) <= 1 : Math.abs(x - (x0 - 1) - (x1 + 1 - x)) <= 1;
                    if (gable) { // the gable wall up under its coping, which stands over the roof
                        boolean outerSkin = ridgeX ? x == x0 || x == x1 : z == z0 || z == z1;
                        boolean inWall = ridgeX ? z >= z0 && z <= z1 : x >= x0 && x <= x1;
                        if (!inWall) continue;
                        for (int yy = eave + 1; yy <= h; yy++) set(x, yy, z, wall());
                        if (outerSkin) set(x, h + 1, z, top ? trim() : step(up, false));
                        else set(x, h + 1, z, top ? slate() : slateStep(up));
                        if (outerSkin && top && (ridgeX ? z - (z0 - 1) <= z1 + 1 - z : x - (x0 - 1) <= x1 + 1 - x)) finial(x, h + 2, z, false);
                        continue;
                    }
                    if (d < 1) { // the eaves, one out over the cornice
                        set(x, eave + 1, z, slateSlab());
                        continue;
                    }
                    for (int yy = Math.max(eave + 1, h - thick); yy < h; yy++) set(x, yy, z, slate());
                    set(x, h, z, top ? slate() : slateStep(up));
                }
            int a0 = ridgeX ? x0 : z0, a1 = ridgeX ? x1 : z1, mid = ridgeX ? (z0 + z1) / 2 : (x0 + x1) / 2;
            if (crest) // gilded rods along the ridge
                for (int t = a0 + 2; t <= a1 - 2; t += 3) {
                    int x = ridgeX ? t : mid, z = ridgeX ? mid : t;
                    if (roofY(x, z) >= ridge - 1) set(x, roofY(x, z) + 1, z, rod());
                }
            for (int k = 0; k < chimneys; k++) { // stacks of dressed stone a third down the slope, either side by turns
                int t = a0 + (int) ((k + 0.5) * (a1 - a0) / chimneys), off = (k % 2 == 0 ? -1 : 1) * Math.max(3, (ridgeX ? z1 - z0 : x1 - x0) / 6);
                for (int i = 0; i <= 1; i++)
                    for (int j = 0; j <= 1; j++) {
                        int x = ridgeX ? t + i : mid + off + j, z = ridgeX ? mid + off + j : t + i;
                        for (int y = roofY(x, z); y <= ridge + 2; y++) set(x, y, z, y == ridge + 1 ? gilt() : trim());
                        set(x, ridge + 3, z, post());
                    }
            }
            if (!dormers) return;
            for (Direction f : ridgeX ? new Direction[] {Direction.NORTH, Direction.SOUTH} : new Direction[] {Direction.WEST, Direction.EAST}) {
                int len = length(f), n = Math.max(1, Math.round((len - 2) / (float) bay));
                for (int k = 0; k < n; k += 2) {
                    int b = 1 + Math.round(k * (len - 2) / (float) n), b1 = 1 + Math.round((k + 1) * (len - 2) / (float) n), c = (b + b1) / 2;
                    if (c < 5 || c > len - 6) continue;
                    int[] q = at(f, c, 2);
                    if (!solid(q[0], q[1])) dormer(f, c);
                }
            }
        }

        /** A stone dormer over the eaves at c along the face looking f: a gold-lit window under its own little gable. */
        void dormer(Direction f, int c) {
            Direction a = f.getClockWise();
            int depth = (int) Math.ceil(4 / pitch) + 1;
            for (int d = 0; d >= -depth; d--)
                for (int j = -1; j <= 1; j++) {
                    int[] p = at(f, c + j, d);
                    int roof = roofY(p[0], p[1]);
                    for (int y = Math.max(eave + 1, roof); y <= eave + 3; y++)
                        set(p[0], y, p[1], d == 0 ? (j == 0 && y > eave + 1 ? pane(LOOK.get().pane, f) : trim()) : j == 0 ? AIR : wall());
                    if (eave + 4 >= roof) set(p[0], eave + 4, p[1], j == 0 ? (d == 0 ? trim() : slate()) : slateStep(j < 0 ? a : a.getOpposite()));
                    if (j == 0 && eave + 5 >= roof) set(p[0], eave + 5, p[1], d == 0 ? post() : slateSlab());
                }
        }
    }

    Hall hall(int x0, int z0, int x1, int z1, int f0) {
        return new Hall(x0, z0, x1, z1, f0);
    }

    /** A turret corbelled out of a corner at y: a little drum under its own cone. */
    void bartizan(int cx, int cz, int y, int h) {
        for (int x = cx - 3; x <= cx + 3; x++)
            for (int z = cz - 3; z <= cz + 3; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d > 2.4) continue;
                if (d <= 1.5) set(x, y - 2, z, step(out(x, z, cx, cz).getOpposite(), true));
                set(x, y - 1, z, d <= 1.5 ? wall() : step(out(x, z, cx, cz).getOpposite(), true));
                for (int yy = y; yy < y + h; yy++) set(x, yy, z, yy == y + h - 2 ? gilt() : wall());
            }
        for (Direction f : Direction.Plane.HORIZONTAL) set(cx + f.getStepX() * 2, y + h - 4, cz + f.getStepZ() * 2, pane(LOOK.get().pane, f));
        cone(cx, cz, 3.2, y + h, 2.4, false);
    }

    // ------------------------------------------------------------------------------------------------ the castle

    /** The y of the way's floor at plan (x, z) (the ramp up to the gate, the long stair), or {@code or} off a way. */
    private int wayY(int x, int z, int or) {
        CapitalWays.Col c = CapitalWays.WAYS.at(x, z);
        return c == null || c.type() == CapitalWays.WALL ? or : town - 24 + (c.y2() + 1) / 2;
    }

    static {
        // what stands where, so no hall sets a window into its neighbour
        for (int[] t : new int[][] {{-297, -504, 11}, {-167, -504, 11}, {-297, -452, 11}, {-167, -452, 11}, {-256, -534, 12}, {-208, -534, 12}, {-258, -446, 8}, {-206, -446, 8}})
            SOLIDS.add(new double[] {t[0], t[1], t[2]});
        for (int[] r : new int[][] {{-302, -504, -162, -452}, {-254, -531, -210, -448}, {-334, -470, -303, -388}, {-161, -470, -130, -388},
                {-302, -396, -262, -378}, {-202, -396, -162, -378}}) SOLIDS.add(new double[] {r[0], r[1], r[2], r[3]});
    }

    /** The parts in build order: curtains, then halls, then towers (what is built later stands in what was built before). */
    static List<Part> parts() {
        List<Part> list = new ArrayList<>();
        int no = OUTER.length, ni = INNER.length;
        list.add(new Part("paving", -440, -565, -35, -225, CapitalCastle::paving));
        list.add(new Part("gardens", -440, -565, -35, -228, CapitalCastle::gardens));
        for (int k = 0; k < no; k++) {
            int[] a = OUTER[k], b = OUTER[(k + 1) % no];
            boolean gate = a[1] == -244 && b[1] == -244;
            list.add(new Part("outer curtain " + k, Math.min(a[0], b[0]) - 8, Math.min(a[1], b[1]) - 8, Math.max(a[0], b[0]) + 8, Math.max(a[1], b[1]) + 8,
                    c -> c.curtain(a, b, c.town - 6, c.outer + 11, gate ? Math.abs(a[0] - GATE_X) - 30 : 0, gate ? Math.abs(a[0] - GATE_X) + 30 : 0)));
        }
        for (int k = 0; k < ni; k++) {
            int[] a = INNER[k], b = INNER[(k + 1) % ni];
            boolean gate = a[1] == -362 && b[1] == -362;
            list.add(new Part("inner curtain " + k, Math.min(a[0], b[0]) - 8, Math.min(a[1], b[1]) - 8, Math.max(a[0], b[0]) + 8, Math.max(a[1], b[1]) + 8,
                    c -> c.curtain(a, b, c.outer - 3, c.inner + 8, gate ? Math.abs(a[0] - AXIS) - 24 : 0, gate ? Math.abs(a[0] - AXIS) + 24 : 0)));
        }
        list.add(new Part("life", -420, -480, -50, -250, CapitalCastle::life));
        list.add(new Part("keep", -306, -508, -158, -448, CapitalCastle::keep));
        list.add(new Part("throne hall", -270, -540, -194, -436, CapitalCastle::throneHall));
        list.add(new Part("west wing", -340, -476, -256, -372, c -> c.wing(false)));
        list.add(new Part("east wing", -208, -476, -124, -372, c -> c.wing(true)));
        list.add(new Part("bailey west", -404, -474, -352, -305, c -> c.bailey(false)));
        list.add(new Part("bailey east", -116, -474, -64, -305, c -> c.bailey(true)));
        list.add(new Part("gatehouse", -236, -266, -144, -205, CapitalCastle::gatehouse));
        list.add(new Part("inner gate", -262, -374, -202, -350, CapitalCastle::innerGate));
        for (int k = 0; k < no; k++) {
            int[] t = OUTER[k], p = OUTER[(k + no - 1) % no], n = OUTER[(k + 1) % no];
            boolean great = k == 1 || k == 4;
            double r = great ? 11.3 : 9.3;
            Direction f = Math.abs(t[0] - MID_X) > Math.abs(t[1] - MID_Z) ? (t[0] > MID_X ? Direction.EAST : Direction.WEST) : (t[1] > MID_Z ? Direction.SOUTH : Direction.NORTH);
            list.add(new Part("outer tower " + k, t[0] - 16, t[1] - 16, t[0] + 16, t[1] + 16, c -> {
                c.tower(t[0], t[1], r, c.town - 6, c.outer, c.outer + (great ? 40 : 29), 8, great ? 10 : 0, true, 2.3, 11);
                c.door(t[0], t[1], r, MID_X, MID_Z, c.outer + 1);
                c.door(t[0], t[1], r, p[0], p[1], c.outer + 12);
                c.door(t[0], t[1], r, n[0], n[1], c.outer + 12);
                c.towerBanner(t[0], t[1], r, f, c.outer + (great ? 36 : 25), false);
            }));
        }
        for (int k = 0; k < ni; k++) {
            int[] t = INNER[k], p = INNER[(k + ni - 1) % ni], n = INNER[(k + 1) % ni];
            list.add(new Part("inner tower " + k, t[0] - 12, t[1] - 12, t[0] + 12, t[1] + 12, c -> {
                c.tower(t[0], t[1], 6.3, c.outer - 3, c.inner, c.inner + 25, 7, 0, false, 2.3, 8);
                c.door(t[0], t[1], 6.3, MID_X, MID_Z, c.inner + 1);
                c.door(t[0], t[1], 6.3, p[0], p[1], c.inner + 9);
                c.door(t[0], t[1], 6.3, n[0], n[1], c.inner + 9);
            }));
        }
        list.add(new Part("keep towers", -312, -552, -152, -432, CapitalCastle::keepTowers));
        list.add(new Part("rooms palace", -340, -540, -124, -372, c -> new CapitalCastleRooms(c).palace()));
        list.add(new Part("rooms bailey", -404, -474, -64, -232, c -> new CapitalCastleRooms(c).bailey()));
        list.add(new Part("groves", -456, -580, -20, -214, CapitalCastle::groves));
        list.add(new Part("hill", -452, -580, -22, -212, CapitalCastle::hill));
        return list;
    }

    private BlockState flag(int x, int y, int z, int wear) {
        return CapitalBlocks.paving(CapitalBlocks.Paving.FLAG, wear, new BlockPos(x, y, z));
    }

    /** Flagstones where the plan drew the castle's own buildings (its plots are not the houses' stepped colours). */
    private void paving() {
        for (int x = -436; x <= -40; x++)
            for (int z = -560; z <= -230; z++) {
                if (PLAN.district(x, z) != CASTLE || PLAN.kind(x, z) != BUILDING || CapitalRelief.RELIEF_MAP.lift(x, z) != 0) continue;
                int y = town - 24 + PLAN.level(x, z);
                set(x, y, z, flag(x, y, z, hash(x, 3, z) % 9 == 0 ? 1 : 0));
            }
    }

    /** The keep: five storeys east to west under one long roof, hipped at its ends between the corner towers. */
    private void keep() {
        hall(-302, -504, -162, -452, inner).storeys(9, 8, 8, 8, 7).windows(LOOP, PAIR, PAIR, PAIR, PAIR).ridge(true, false, false).found(outer - 3).rich(false, true, 5).build();
    }

    /**
     * The throne hall across the keep: one great storey of tall lights between pinnacled piers. Its south gable is the
     * palace's front: the portal, a great window over it, a banner each side, a tower on each corner; its north gable
     * holds the window behind the throne; a slender spire stands on the crossing of the two roofs.
     */
    private void throneHall() {
        Hall h = hall(-254, -531, -210, -448, inner).storeys(52).windows(TALL).ridge(false, true, true).found(outer - 3).bay(8).dormers(false)
                .rich(true, true, 0).blind(Direction.SOUTH).blind(Direction.NORTH).clear().build();
        int c = 22;
        h.portal(Direction.SOUTH, c, 4, inner + 15);
        h.great(Direction.SOUTH, c, inner + 22, 5, 26);
        h.great(Direction.NORTH, c, inner + 12, 5, 36);
        for (int side = -1; side <= 1; side += 2) {
            h.light(Direction.SOUTH, c + side * 15, inner + 6, 3, 36);
            int[] b = h.at(Direction.SOUTH, c + side * 9, 1);
            set(b[0], inner + 46, b[1], banner(Direction.SOUTH, true));
            tower(AXIS + side * 26, -446, 6.3, inner - 2, inner, h.eave + 14, 8, 0, true, 2.8);
            door(AXIS + side * 26, -446, 6.3, AXIS + side * 26, -400, inner + 1);
        }
        tower(AXIS, -478, 4.3, h.ridge - 4, h.ridge - 4, h.ridge + 12, 40, 0, true, 3.2);
    }

    /**
     * A wing down the court's side, four storeys, gabled south with a turret on each corner and an arcaded walk along
     * the court; and the hall at the court's mouth (the chapel west, the guard hall east).
     */
    private void wing(boolean east) {
        int x0 = east ? -161 : -334, x1 = east ? -130 : -303;
        Hall h = hall(x0, -470, x1, -388, inner).storeys(8, 8, 7, 7).windows(PAIR, PAIR, PAIR, PAIR).ridge(false, true, true).rich(false, true, 3).build();
        bartizan(x0, -388, h.eave - 5, 12);
        bartizan(x1, -388, h.eave - 5, 12);
        Direction f = east ? Direction.WEST : Direction.EAST;
        int i0 = east ? 0 : 20, i1 = east ? 62 : 82; // along the court (the face's own count runs clockwise)
        for (int i = i0; i <= i1; i++) {
            int m = (i - i0) % 4;
            int[] p = h.at(f, i, 4);
            if (m == 0) {
                set(p[0], inner + 1, p[1], trim());
                for (int y = inner + 2; y <= inner + 4; y++) set(p[0], y, p[1], post());
                set(p[0], inner + 5, p[1], trim());
            } else if (m != 2) set(p[0], inner + 5, p[1], step(m == 1 ? f.getCounterClockWise() : f.getClockWise(), true));
            set(p[0], inner + 6, p[1], (i - i0) % 8 == 0 ? gilt() : trim());
            for (int d = 1; d <= 5; d++) {
                int[] q = h.at(f, i, d);
                set(q[0], inner + 8 - (d - 1) / 2, q[1], d == 5 ? slateSlab() : d % 2 == 1 ? slate() : slateStep(f.getOpposite()));
            }
            if ((i - i0) % 8 == 2) {
                int[] q = h.at(f, i, 3);
                set(q[0], inner + 6, q[1], fx("lantern", Direction.NORTH, 0));
            }
        }
        int s0 = east ? -202 : -302, s1 = east ? -162 : -262;
        hall(s0, -396, s1, -378, inner).storeys(18).windows(TALL).ridge(true, true, true).bay(6).dormers(false).rich(true, true, 0).build();
    }

    /** The outer bailey's buildings on one side: the long hall (knights west, barracks east), the stables or the forge. */
    private void bailey(boolean east) {
        int x0 = east ? -98 : -393, x1 = east ? -71 : -366;
        hall(x0, -468, x1, -372, outer).storeys(8, 7, 6).windows(PAIR, PAIR, PAIR).ridge(false, true, true).rich(false, true, 3).build();
        int s0 = east ? -111 : -399, s1 = east ? -74 : -358;
        hall(s0, -339, s1, -311, outer).storeys(8).windows(PAIR).ridge(true, true, true).dormers(false).rich(false, false, 1).build();
    }

    /**
     * The gatehouse at the parade's head: two great towers under spires, between them the gate's front with a pointed
     * way seventeen high through it, the raised grille's foot showing in its head, the great banner over it; and the
     * broad stair up to it from the street, between coped walls with fires along them.
     */
    private void gatehouse() {
        int z0 = -252, z1 = -237, top = outer + 38, apex = outer + 17;
        for (int x = GATE_X - 16; x <= GATE_X + 16; x++)
            for (int z = z0; z <= z1; z++) {
                int a = Math.abs(x - GATE_X), head = apex - Math.max(0, a - 3);
                boolean way = a <= 6, face = z == z0 || z == z1;
                for (int y = town - 6; y <= top; y++) {
                    if (way && y > outer && y <= head) set(x, y, z, AIR);
                    else if (way && y == outer) set(x, y, z, flag(x, y, z, 1));
                    else if (face || a >= 14 || y <= apex + 3 || y == top || (y - outer) % 8 == 0) set(x, y, z, y == top - 2 && face ? gilt() : face && way && y <= head + 2 ? trim() : wall());
                    else set(x, y, z, AIR);
                }
                if (face) { // battlements over each front
                    int zo = z == z0 ? z0 - 1 : z1 + 1;
                    Direction f = z == z0 ? Direction.NORTH : Direction.SOUTH;
                    set(x, top, zo, step(f.getOpposite(), true));
                    set(x, top + 1, zo, trim());
                    if (Math.floorMod(x, 3) != 2) {
                        set(x, top + 2, zo, trim());
                        set(x, top + 3, zo, slab(false));
                    }
                }
            }
        for (int a = -6; a <= 6; a++) { // the arch's stepped head on both fronts, the grille's spikes in it
            int head = apex - Math.max(0, Math.abs(a) - 3);
            if (Math.abs(a) > 3) for (int z : new int[] {z0, z1}) set(GATE_X + a, head, z, step(a < 0 ? Direction.WEST : Direction.EAST, true));
            for (int y = head - 2; y <= head; y++) set(GATE_X + a, y, z1 - 3, CapitalBlocks.PORTCULLIS.get().defaultBlockState());
        }
        glaze = Direction.SOUTH;
        for (int a = -11; a <= 11; a += 11) // windows over the way, both fronts
            for (int y = outer + 26; y <= outer + 30; y++) {
                if (a == 0) continue;
                for (int z : new int[] {z0, z1}) {
                    set(GATE_X + a, y, z, glass());
                    set(GATE_X + a + 1, y, z, glass());
                }
            }
        set(GATE_X, outer + 35, z1 + 1, banner(Direction.SOUTH, true));
        set(GATE_X, outer + 35, z0 - 1, banner(Direction.NORTH, true));
        for (int side = -1; side <= 1; side += 2) {
            int tx = GATE_X + side * 27;
            tower(tx, -244, 12.3, town - 6, outer, outer + 48, 8, 12, true, 2.6, 11);
            door(tx, -244, 12.3, tx, -300, outer + 1);
            towerBanner(tx, -244, 12.3, Direction.SOUTH, outer + 44, true);
            door(tx, -244, 12.3, tx + side * 50, -244, outer + 12);
        }
        // the stair: two blocks a step down to the street, fifteen wide between walls
        for (int r = 0; r <= 26; r++) {
            int z = z1 + 1 + r, y = Math.max(town, outer - (r + 1) / 2);
            boolean foot = y == town, tunnel = z >= -232 && z <= -228, mouth = z == -232 || z == -228;
            for (int x = GATE_X - 9; x <= GATE_X + 9; x++) {
                int a = Math.abs(x - GATE_X);
                if (tunnel) { // the street along the castle's foot goes under the stair: five wide, four high, its head eased
                    for (int yy = town + 1; yy <= town + 4; yy++) set(x, yy, z, yy == town + 4 && mouth ? step(z == -232 ? Direction.SOUTH : Direction.NORTH, true) : AIR);
                    if (a == 9) set(x, town + 5, z, trim());
                    if (z == -230 && a % 6 == 0) set(x, town + 4, z, fx("lantern", Direction.NORTH, 0));
                }
                if (a >= 8) { // the side walls, coped, a pier with a fire every eight
                    for (int yy = tunnel ? town + (a == 9 ? 6 : 5) : town - 4; yy <= y + 1; yy++) set(x, yy, z, wall());
                    set(x, y + 2, z, r % 8 == 2 && a == 8 ? trim() : slab(false));
                    if (r % 8 == 2 && a == 8) set(x, y + 3, z, CapitalBlocks.BRAZIER.get().defaultBlockState());
                    for (int yy = y + 4; yy <= outer + 8; yy++) set(x, yy, z, AIR);
                    continue;
                }
                if (foot) continue; // the street itself
                for (int yy = tunnel ? town + 5 : town - 4; yy < y; yy++) set(x, yy, z, wall());
                set(x, y, z, r % 2 == 1 ? step(Direction.NORTH, false) : trim());
                for (int yy = y + 1; yy <= outer + 10; yy++) set(x, yy, z, AIR);
            }
        }
    }

    /** The inner gate at the long stair's head: a turret each side and a pointed arch between them under battlements. */
    private void innerGate() {
        int z0 = -365, z1 = -360, top = inner + 19;
        for (int x = AXIS - 23; x <= AXIS + 23; x++)
            for (int z = z0; z <= z1; z++) {
                int a = Math.abs(x - AXIS), floor = wayY(x, z, inner);
                int head = floor + 13 - Math.max(0, a - 5);
                boolean way = a <= 8;
                for (int y = outer - 3; y <= top; y++) {
                    if (way && y > floor && y <= head) set(x, y, z, AIR);
                    else if (way && y <= floor) continue;
                    else set(x, y, z, y == top - 2 && (z == z0 || z == z1) ? gilt() : way && y <= head + 2 && (z == z0 || z == z1) ? trim() : wall());
                }
                for (int zo : new int[] {z0 - 1, z1 + 1}) {
                    if (z != (zo < z0 ? z0 : z1)) continue;
                    set(x, top, zo, step(zo < z0 ? Direction.SOUTH : Direction.NORTH, true));
                    set(x, top + 1, zo, trim());
                    if (Math.floorMod(x, 3) != 2) {
                        set(x, top + 2, zo, trim());
                        set(x, top + 3, zo, slab(false));
                    }
                }
            }
        for (int a = -8; a <= 8; a++) {
            if (Math.abs(a) <= 5) continue;
            int floor = wayY(AXIS + a, z1, inner), head = floor + 13 - Math.max(0, Math.abs(a) - 5);
            set(AXIS + a, head, z1, step(a < 0 ? Direction.WEST : Direction.EAST, true));
        }
        set(AXIS, inner + 17, z1 + 1, banner(Direction.SOUTH, false));
        for (int side = -1; side <= 1; side += 2) {
            tower(AXIS + side * 16, -362, 6.3, outer - 3, inner, inner + 30, 7, 0, true);
            door(AXIS + side * 16, -362, 6.3, AXIS + side * 16, -400, inner + 1);
            towerBanner(AXIS + side * 16, -362, 6.3, Direction.SOUTH, inner + 26, false);
        }
    }

    /** The keep's corner towers, and the twin spires at the throne hall's north end, the castle's highest. */
    private void keepTowers() {
        for (int[] t : new int[][] {{-297, -504}, {-167, -504}, {-297, -452}, {-167, -452}}) {
            tower(t[0], t[1], 9.3, outer - 3, inner, inner + 58, 8, 0, true, 2.6);
            door(t[0], t[1], 9.3, AXIS + (t[0] < AXIS ? -45 : 45), -478, inner + 1);
            if (t[1] == -452) towerBanner(t[0], t[1], 9.3, Direction.SOUTH, inner + 54, true);
        }
        for (int[] t : new int[][] {{-256, -534}, {-208, -534}}) {
            tower(t[0], t[1], 10.3, outer - 3, inner, inner + 96, 8, 14, true, 2.8);
            door(t[0], t[1], 10.3, AXIS, -505, inner + 1);
            towerBanner(t[0], t[1], 10.3, Direction.NORTH, inner + 92, true);
        }
    }

    // ------------------------------------------------------------------------------------------------ the gardens

    /** The halls, yards and towers the gardens keep clear of (x0, z0, x1, z1), and round things (x, z, r). */
    private static final int[][] KEEP_RECTS = {
            {-393, -468, -366, -372}, {-98, -468, -71, -372}, {-399, -339, -358, -311}, {-111, -339, -74, -311}, // the bailey's halls
            {-366, -463, -354, -399}, {-400, -310, -371, -289}, // the tilt yard, the paddock
            {-302, -504, -162, -452}, {-254, -531, -210, -448}, {-334, -470, -303, -388}, {-161, -470, -130, -388}, {-302, -396, -262, -378}, {-202, -396, -162, -378},
            {-302, -451, -162, -366}, // the palace court and its mouth, paved
            {GATE_X - 44, -262, GATE_X + 44, -236}, {AXIS - 26, -372, AXIS + 26, -338}}; // the gatehouse, the long stair and its foot
    private static final int[][] KEEP_ROUNDS = {{-297, -504, 11}, {-167, -504, 11}, {-297, -452, 11}, {-167, -452, 11}, {-256, -534, 12}, {-208, -534, 12}, {-258, -446, 8}, {-206, -446, 8},
            {-211, -302, 13}, {-346, -330, 4}, {-90, -344, 5}, {-69, -325, 4}, {-68, -361, 4}}; // the fountain, the wells, the forge, the stores
    /** The processional way's line: from the gate, slanting over to the palace's axis, on to the long stair. */
    private static final int[][] WAY = {{GATE_X, -253}, {GATE_X, -268}, {AXIS, -336}, {AXIS, -352}};
    /** The garden walks, as lines of points (the outer bailey, then the inner ward's side gardens). */
    private static final int[][][] WALKS = {
            {{-196, -276}, {-225, -274}, {-262, -282}, {-300, -278}, {-338, -290}, {-352, -322}, {-352, -346}, {-349, -372}, {-351, -396}},
            {{-300, -278}, {-316, -302}, {-302, -332}, {-270, -346}, {-246, -346}},
            {{-338, -290}, {-368, -300}}, {{-352, -346}, {-362, -340}},
            {{-349, -372}, {-360, -420}, {-360, -470}, {-374, -492}, {-384, -488}},
            {{-190, -264}, {-160, -274}, {-128, -280}, {-104, -296}, {-112, -330}, {-118, -346}, {-120, -372}, {-116, -400}, {-110, -440}, {-104, -470}},
            {{-128, -280}, {-136, -302}, {-150, -332}, {-184, -346}, {-216, -346}},
            {{-112, -330}, {-92, -342}}, {{-116, -400}, {-100, -420}},
            {{-360, -470}, {-330, -516}, {-292, -536}}, {{-104, -470}, {-128, -516}, {-172, -532}},
            {{-344, -395}, {-343, -440}, {-342, -490}}, {{-121, -395}, {-122, -440}, {-123, -490}}};
    /** Where the ponds lie (x, z, r). */
    private static final int[][] PONDS = {{-316, -304, 8}, {-136, -304, 7}};

    private static double segment(double x, double z, int[] a, int[] b) {
        double dx = b[0] - a[0], dz = b[1] - a[1], t = Math.max(0, Math.min(1, ((x - a[0]) * dx + (z - a[1]) * dz) / (dx * dx + dz * dz)));
        return Math.hypot(x - a[0] - dx * t, z - a[1] - dz * t);
    }

    private static double line(double x, double z, int[][] pts, boolean closed) {
        double best = 1e9;
        for (int i = 0; i + 1 < pts.length || closed && i < pts.length; i++) best = Math.min(best, segment(x, z, pts[i], pts[(i + 1) % pts.length]));
        return best;
    }

    /** Smooth noise 0..1 over cells of {@code cell} blocks. */
    static double noise(double x, double z, int cell, int salt) {
        double fx = x / cell, fz = z / cell;
        int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
        double tx = fx - ix, tz = fz - iz;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        double a = hash(ix, salt, iz) % 1000 / 1000.0, b = hash(ix + 1, salt, iz) % 1000 / 1000.0, c = hash(ix, salt, iz + 1) % 1000 / 1000.0, d = hash(ix + 1, salt, iz + 1) % 1000 / 1000.0;
        return (a * (1 - tx) + b * tx) * (1 - tz) + (c * (1 - tx) + d * tx) * tz;
    }

    /** How far (x, z) is from anything the gardens keep level with: halls, yards, towers, the curtains, the way. */
    private static double clear(int x, int z) {
        double best = 1e9;
        for (int[] r : KEEP_RECTS) best = Math.min(best, Math.hypot(Math.max(0, Math.max(r[0] - x, x - r[2])), Math.max(0, Math.max(r[1] - z, z - r[3]))));
        for (int[] c : KEEP_ROUNDS) best = Math.min(best, Math.hypot(x - c[0], z - c[1]) - c[2]);
        for (int[] c : OUTER) best = Math.min(best, Math.hypot(x - c[0], z - c[1]) - 13);
        for (int[] c : INNER) best = Math.min(best, Math.hypot(x - c[0], z - c[1]) - 9);
        best = Math.min(best, line(x, z, OUTER, true) - 4);
        best = Math.min(best, line(x, z, INNER, true) - 4);
        return Math.min(best, line(x, z, WAY, false) - 6.5);
    }

    private static double walk(int x, int z) {
        double best = 1e9;
        for (int[][] w : WALKS) best = Math.min(best, line(x, z, w, false));
        return best - 0.5 * noise(x, z, 9, 5);
    }

    private static double pond(int x, int z) {
        double best = 1e9;
        for (int[] p : PONDS) best = Math.min(best, Math.hypot(x - p[0], z - p[1]) - p[2] - 2.2 * (noise(x, z, 6, 11) - 0.5));
        return best;
    }

    /** Whether (x, z) is garden: the castle's open ground on either terrace, clear of everything built. */
    private static boolean garden(int x, int z) {
        if (PLAN.district(x, z) != CASTLE || CapitalWays.WAYS.at(x, z) != null || CapitalRelief.RELIEF_MAP.lift(x, z) != 0) return false;
        int l = PLAN.level(x, z);
        return (l == 36 || l == 46) && clear(x, z) > 0.5;
    }

    /** How many blocks the garden's ground swells over its terrace at (x, z): soft mounds between the walks, none by the walls. */
    private static int swell(int x, int z) {
        if (!garden(x, z)) return 0;
        double m = Math.min(1, (clear(x, z) - 1) / 7) * Math.min(1, (walk(x, z) - 1.2) / 6) * Math.min(1, (pond(x, z) - 1) / 5);
        if (m <= 0) return 0;
        double n = noise(x, z, 26, 1) * 0.7 + noise(x, z, 11, 2) * 0.3;
        return (int) Math.floor(Math.max(0, n - 0.25) * 5.2 * m);
    }

    private static final Block[] FLOWERS = {Blocks.POPPY, Blocks.RED_TULIP, Blocks.ORANGE_TULIP, Blocks.PINK_TULIP, Blocks.WHITE_TULIP, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER,
            Blocks.ALLIUM, Blocks.AZURE_BLUET, Blocks.DANDELION, Blocks.BLUE_ORCHID, Blocks.LILY_OF_THE_VALLEY};
    private static final Block[] BUSHES = {Blocks.ROSE_BUSH, Blocks.PEONY, Blocks.LILAC, Blocks.ROSE_BUSH};

    /** A tree grows only where nothing is built: its leaves into air, its limbs into air and its own leaves. */
    private static final CapitalSink.When INTO_AIR = (level, pos) -> level.getBlockState(pos).isAir(),
            INTO_LEAVES = (level, pos) -> level.getBlockState(pos).isAir() || level.getBlockState(pos).is(net.minecraft.tags.BlockTags.LEAVES);

    static BlockState leaves(Block b) {
        BlockState s = b.defaultBlockState();
        return s.hasProperty(BlockStateProperties.PERSISTENT) ? s.setValue(BlockStateProperties.PERSISTENT, true) : s; // the guild's moonleaf never withers
    }

    private void tall(int x, int y, int z, Block b) {
        set(x, y, z, b.defaultBlockState());
        set(x, y + 1, z, b.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
    }

    /**
     * The castle's gardens: all its open ground on both terraces is lawn swelling into soft mounds, crossed by gravel
     * walks, with two ponds, flowers in drifts of one colour, shrubs, roses, great oaks and blossoming trees; lamps,
     * benches and urns along the walks.
     */
    private void gardens() {
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState(), gravel = Blocks.GRAVEL.defaultBlockState();
        for (int x = -436; x <= -40; x++)
            for (int z = -560; z <= -232; z++) {
                if (!garden(x, z)) continue;
                int y0 = town - 24 + PLAN.level(x, z), h = swell(x, z), y = y0 + h;
                double wk = walk(x, z), pd = pond(x, z);
                if (pd <= 0) { // the pond: two deep, a gravel bed, lilies
                    set(x, y0 - 2, z, gravel);
                    set(x, y0 - 1, z, Blocks.WATER.defaultBlockState());
                    set(x, y0, z, Blocks.WATER.defaultBlockState());
                    set(x, y0 + 1, z, hash(x, 21, z) % 9 == 0 ? Blocks.LILY_PAD.defaultBlockState() : AIR);
                    continue;
                }
                for (int yy = y0; yy < y; yy++) set(x, yy, z, dirt);
                if (wk <= 1.6) {
                    long r = hash(x, 22, z) % 10;
                    set(x, y, z, r < 6 ? gravel : r < 8 ? Blocks.DIRT_PATH.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState());
                    set(x, y + 1, z, AIR);
                    continue;
                }
                set(x, y, z, pd <= 1.2 && hash(x, 23, z) % 3 == 0 ? Blocks.MOSS_BLOCK.defaultBlockState() : grass);
                long r = hash(x, 24, z) % 1000;
                double drift = noise(x, z, 14, 3), bed = noise(x, z, 7, 4);
                Block flower = FLOWERS[(int) (noise(x, z, 19, 6) * 2.999 * FLOWERS.length) % FLOWERS.length];
                if (pd <= 2 && r < 400) set(x, y + 1, z, (r < 200 ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState());
                else if (drift > 0.62 && r < 620) set(x, y + 1, z, flower.defaultBlockState()); // a drift of one flower
                else if (wk <= 3.2 && bed > 0.55 && r < 500) set(x, y + 1, z, flower.defaultBlockState()); // a border by the walk
                else if (r >= 986 && wk > 2.6) // a planted bed, now and then a skep of bees or the gardener's barrow left out
                    set(x, y + 1, z, r == 999 ? fx("wheelbarrow", Direction.from2DDataValue((int) (hash(x, 25, z) % 4)), 0) : r >= 997 ? fx("beehive", Direction.SOUTH, 0) : fx("flower_bed", Direction.NORTH, (int) (r % 4)));
                else if (r < 26) tall(x, y + 1, z, BUSHES[(int) (r % 4)]);
                else if (r < 44 && wk > 3) shrub(x, y + 1, z, r);
                else if (r < 130) set(x, y + 1, z, flower.defaultBlockState());
                else if (r < 430) set(x, y + 1, z, (r % 5 == 0 ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState());
            }
    }

    /** The gardens' trees, each no broader than the room it has, and what stands along the walks: lamps, benches, urns. */
    private void groves() {
        for (int gx = -436; gx <= -40; gx += 16)
            for (int gz = -560; gz <= -232; gz += 16) {
                long r = hash(gx, 31, gz);
                int x = gx + (int) (r % 12), z = gz + (int) (r / 16 % 12);
                double room = (clear(x, z) - 8) / 15;
                if (!garden(x, z) || room < 0.12 || walk(x, z) < 5.5 + 4 * Math.min(0.8, room) || pond(x, z) < 6) continue; // clear of the lamps along the walks
                int y = town - 24 + PLAN.level(x, z) + swell(x, z) + 1;
                int kind = (int) (r / 256 % 6);
                if (kind == 0) tree(x, y, z, Math.min(0.8, room), r, Blocks.OAK_LOG, Blocks.OAK_WOOD, Blocks.OAK_LEAVES, Blocks.DARK_OAK_LEAVES, false);
                else if (kind <= 2) tree(x, y, z, Math.min(0.42, room), r, Blocks.CHERRY_LOG, Blocks.CHERRY_WOOD, Blocks.CHERRY_LEAVES, Blocks.CHERRY_LEAVES, false);
                else if (kind == 3) tree(x, y, z, Math.min(0.5, room), r, Blocks.BIRCH_LOG, Blocks.BIRCH_WOOD, Blocks.BIRCH_LEAVES, Blocks.BIRCH_LEAVES, false);
                else tree(x, y, z, Math.min(0.5, room), r, Blocks.OAK_LOG, Blocks.OAK_WOOD, Blocks.OAK_LEAVES, Blocks.AZALEA_LEAVES, false);
            }
        for (int[] sp : new int[][] {{-300, -272}, {-128, -274}, {-316, -310}, {-136, -310}, {-366, -430}, {-112, -420}}) spring(sp[0], sp[1]); // small fountains off the walks
        Block stone = wall().getBlock(); // climbers trained up the walls where a garden meets one
        for (int x = -436; x <= -40; x++)
            for (int z = -560; z <= -232; z++) {
                if (hash(x, 71, z) % 3 != 0 || PLAN.district(x, z) != CASTLE || PLAN.level(x, z) != 36 && PLAN.level(x, z) != 46) continue;
                int ty = town - 24 + PLAN.level(x, z) + swell(x, z) + 1;
                for (Direction d : Direction.Plane.HORIZONTAL)
                    w.setIf(x, ty, z, fx("trellis", d.getOpposite(), (int) (hash(x, 72, z) % 3)), (level, pos) -> {
                        BlockState here = level.getBlockState(pos);
                        return level.getBlockState(pos.relative(d)).is(stone) && level.getBlockState(pos.relative(d).above()).is(stone)
                                && (here.isAir() || here.getCollisionShape(level, pos).isEmpty() && !here.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && here.getFluidState().isEmpty())
                                && level.getBlockState(pos.above()).isAir() && level.getBlockState(pos.below()).isCollisionShapeFullBlock(level, pos.below());
                    });
            }
        // along the walks: a lamp every fifth point of ten, a bench or an urn between
        for (int[][] w : WALKS)
            for (int i = 0; i + 1 < w.length; i++) {
                double l = Math.hypot(w[i + 1][0] - w[i][0], w[i + 1][1] - w[i][1]), ux = (w[i + 1][0] - w[i][0]) / l, uz = (w[i + 1][1] - w[i][1]) / l;
                for (int k = 0; k * 10 + 5 < l; k++) {
                    int side = (k + i) % 2 == 0 ? 1 : -1;
                    int x = (int) Math.round(w[i][0] + ux * (k * 10 + 5) + uz * side * 3.4), z = (int) Math.round(w[i][1] + uz * (k * 10 + 5) - ux * side * 3.4);
                    if (!garden(x, z) || walk(x, z) < 2.2 || pond(x, z) < 1.5) continue;
                    int y = town - 24 + PLAN.level(x, z) + swell(x, z) + 1;
                    Direction to = Math.abs(uz) > Math.abs(ux) ? (side * uz > 0 ? Direction.WEST : Direction.EAST) : (side * ux > 0 ? Direction.SOUTH : Direction.NORTH);
                    if (k % 2 == 0) lamp(x, y, z);
                    else if ((k + i) % 4 == 1) bench(x, y, z, to, Math.abs(uz) > Math.abs(ux));
                    else {
                        long h = hash(x, 41, z) % 9;
                        if (h < 3) urn(x, y, z, hash(x, 42, z));
                        else if (h < 5) { // a statue on its pedestal, looking to the walk
                            int who = (int) (hash(x, 43, z) % 2) * 2;
                            set(x, y, z, fx("statue", to, who));
                            set(x, y + 1, z, fx("statue", to, who + 1));
                        } else set(x, y, z, h < 7 ? fx("topiary", to, (int) (hash(x, 44, z) % 4)) : fx(h == 7 ? "bird_bath" : "sundial", to, 0));
                    }
                }
            }
    }

    /** A shrub: a leafy clump two or three across, some in flower. */
    private void shrub(int x, int y, int z, long r) {
        Block b = r % 3 == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : r % 3 == 1 ? Blocks.AZALEA_LEAVES : Blocks.OAK_LEAVES;
        set(x, y, z, leaves(b));
        if (r % 2 == 0) set(x, y + 1, z, leaves(b));
        for (Direction d : Direction.Plane.HORIZONTAL)
            if ((r >> (2 + d.get2DDataValue()) & 1) == 0 && swell(x + d.getStepX(), z + d.getStepZ()) == swell(x, z) && garden(x + d.getStepX(), z + d.getStepZ()) && walk(x + d.getStepX(), z + d.getStepZ()) > 1.8)
                set(x + d.getStepX(), y, z + d.getStepZ(), leaves(b));
    }

    /**
     * A timber yard fence round (x0, z0)..(x1, z1): rails, a post each block, corner posts, a hung gate at (gx, gz);
     * its north and south sides only where asked (a paddock stands open to the stable on its north).
     */
    private void rails(int x0, int z0, int x1, int z1, int y, int gx, int gz, boolean north, boolean south) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                boolean ew = z == z0 && north || z == z1 && south, ns = x == x0 || x == x1;
                if (!ew && !ns) continue;
                if (x == gx && z == gz) set(x, y, z, fx("rail_corner", ns ? Direction.EAST : Direction.NORTH, 1));
                else if (ew && ns) set(x, y, z, fx("rail_corner", x == x0 ? (z == z0 ? Direction.WEST : Direction.SOUTH) : z == z0 ? Direction.NORTH : Direction.EAST, 0));
                else set(x, y, z, fx("rail", ns ? Direction.EAST : Direction.NORTH, 2));
            }
    }

    /** A small garden fountain: a round kerb of dressed stone, water in it, the carved stem and bowl in its middle. */
    private void spring(int cx, int cz) {
        if (!garden(cx, cz)) return;
        int y = town - 24 + PLAN.level(cx, cz) + swell(cx, cz);
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > 3.3) continue;
                for (int yy = y - 2; yy <= y; yy++) set(cx + dx, yy, cz + dz, trim());
                set(cx + dx, y + 1, cz + dz, d > 2.4 ? slab(false) : d < 0.5 ? trim() : Blocks.WATER.defaultBlockState());
                for (int yy = y + 2; yy <= y + 5; yy++) set(cx + dx, yy, cz + dz, AIR);
            }
        set(cx, y + 2, cz, fx("fountain", Direction.NORTH, 0));
        set(cx, y + 3, cz, fx("fountain", Direction.NORTH, 1));
    }

    private static BlockState fx(String name, Direction facing, int part) {
        return CapitalFurniture.of(name, facing, part);
    }

    /** A garden bench facing f, two long. */
    private void bench(int x, int y, int z, Direction f, boolean alongZ) {
        int bx = x + (alongZ ? 0 : 1), bz = z + (alongZ ? 1 : 0);
        boolean two = garden(bx, bz) && swell(bx, bz) == swell(x, z);
        boolean firstLeft = (alongZ ? Direction.SOUTH : Direction.EAST) == f.getClockWise(); // the piece's left is to the sitter's left
        set(x, y, z, fx("garden_bench", f, !two ? 0 : firstLeft ? 1 : 3));
        if (two) set(bx, y, bz, fx("garden_bench", f, firstLeft ? 3 : 1));
    }

    /** A footed stone urn, planted. */
    private void urn(int x, int y, int z, long r) {
        set(x, y, z, fx("urn", Direction.NORTH, (int) (r % 4)));
    }

    /**
     * A broad-crowned tree, {@code scale} 1 the great oak of the palace court (a crown some forty across): a thick
     * trunk on spreading roots, long limbs reaching out and up, each ending in clumps of leaves, a crown over the
     * top. {@code lanterns}: lights hung from the limbs on chains.
     */
    void tree(int cx, int y, int cz, double scale, long seed, Block log, Block wood, Block leaf, Block leaf2, boolean lanterns) {
        java.util.Random r = new java.util.Random(seed);
        List<double[]> clumps = new ArrayList<>(), woods = new ArrayList<>();
        List<int[]> lights = new ArrayList<>();
        double rt = 0.6 + 2.0 * scale, height = 5 + 10 * scale;
        int n = 4 + (int) Math.round(4 * scale);
        double a0 = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            double az = a0 + i * Math.PI * 2 / n + (r.nextDouble() - 0.5) * 0.5, from = height * (0.55 + 0.45 * i / (double) n);
            double len = (3 + 17 * scale) * (0.75 + r.nextDouble() * 0.35), rise = len * (0.22 + r.nextDouble() * 0.3), bend = (r.nextDouble() - 0.5) * 0.7;
            for (double t = 0; t <= 1.001; t += 0.5 / len) { // the limb, thinning out along its length
                double aa = az + bend * t, d = len * t;
                double px = cx + Math.cos(aa) * d, pz = cz + Math.sin(aa) * d, py = y + from + rise * Math.pow(t, 0.8);
                woods.add(new double[] {px, py, pz, Math.max(0.5, rt * 0.5 * (1 - t))});
                if (lanterns && Math.abs(t - 0.55) < 0.26 / len) lights.add(new int[] {(int) Math.round(px), (int) Math.round(py), (int) Math.round(pz)});
            }
            for (double t : new double[] {0.5, 0.75, 1}) {
                double aa = az + bend * t, d = len * t, cr = (2.4 + 2.6 * scale) * (t == 1 ? 1 : 0.85);
                clumps.add(new double[] {cx + Math.cos(aa) * d, y + from + rise * Math.pow(t, 0.8) + cr * 0.35, cz + Math.sin(aa) * d, cr});
            }
            double sa = az + (r.nextBoolean() ? 0.9 : -0.9), sl = len * 0.45; // a side branch from half way
            double sx = cx + Math.cos(az + bend * 0.5) * len * 0.5, sz = cz + Math.sin(az + bend * 0.5) * len * 0.5, sy = y + from + rise * Math.pow(0.5, 0.8);
            for (double t = 0; t <= 1.001; t += 0.5 / sl) woods.add(new double[] {sx + Math.cos(sa) * sl * t, sy + sl * 0.35 * t, sz + Math.sin(sa) * sl * t, 0.5});
            clumps.add(new double[] {sx + Math.cos(sa) * sl, sy + sl * 0.35 + 1, sz + Math.sin(sa) * sl, 2.2 + 2.2 * scale});
        }
        clumps.add(new double[] {cx, y + height * 1.45, cz, 3 + 3.4 * scale}); // the top
        for (double[] c : clumps) { // leaves: flattened balls, ragged at the edge
            int R = (int) Math.ceil(c[3]);
            for (int dx = -R; dx <= R; dx++)
                for (int dz = -R; dz <= R; dz++)
                    for (int dy = -R; dy <= R; dy++) {
                        double e = Math.sqrt(dx * dx + dz * dz + dy * dy * 2.4) / c[3];
                        if (e > 1 || e > 0.8 && r.nextInt(3) == 0) continue;
                        w.setIf((int) Math.round(c[0]) + dx, (int) Math.round(c[1]) + dy, (int) Math.round(c[2]) + dz, leaves(e < 0.5 || r.nextInt(6) == 0 ? leaf2 : leaf), INTO_AIR);
                    }
        }
        BlockState bark = wood.defaultBlockState(), trunk = log.defaultBlockState();
        for (double[] p : woods) {
            int R = (int) Math.floor(p[3]);
            for (int dx = -R; dx <= R; dx++)
                for (int dz = -R; dz <= R; dz++)
                    for (int dy = -R; dy <= R; dy++)
                        if (dx * dx + dy * dy + dz * dz <= p[3] * p[3] + 0.3) w.setIf((int) Math.round(p[0]) + dx, (int) Math.round(p[1]) + dy, (int) Math.round(p[2]) + dz, bark, INTO_LEAVES);
        }
        int T = (int) Math.ceil(rt) + 3;
        for (int dx = -T; dx <= T; dx++)
            for (int dz = -T; dz <= T; dz++) {
                double d = Math.hypot(dx, dz), ang = Math.atan2(dz, dx);
                double root = rt + 2.6 * Math.max(0, Math.cos(ang * (3 + (seed & 1)) + a0)) * scale; // roots spreading at the foot
                for (int yy = -1; yy <= height * 1.3; yy++) {
                    double rr = yy <= 2 ? rt + (root - rt) * (1 - yy / 3.0) * (yy < 0 ? 1 : 0.8) : rt * (1 - 0.35 * yy / (height * 1.3));
                    if (d <= rr) set(cx + dx, y + yy, cz + dz, d <= rr - 1 ? trunk : bark);
                }
            }
        for (int[] l : lights) {
            set(l[0], l[1] - 1, l[2], Blocks.IRON_CHAIN.defaultBlockState());
            set(l[0], l[1] - 2, l[2], Blocks.IRON_CHAIN.defaultBlockState());
            set(l[0], l[1] - 3, l[2], fx("lantern", Direction.NORTH, 0));
        }
    }

    /** Bushes, flowers and long grass on the green hill the castle stands on, outside its curtain. */
    private void hill() {
        CapitalSink.When onGrass = (level, pos) -> level.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK) && level.getBlockState(pos).isAir();
        for (int x = -450; x <= -24; x++)
            for (int z = -578; z <= -214; z++) {
                int lift = CapitalRelief.RELIEF_MAP.lift(x, z), l = PLAN.level(x, z);
                if (lift <= 0 || l < 0 || PLAN.district(x, z) == CASTLE && l == 46) continue;
                int y = town - 24 + l + lift + 1;
                long r = hash(x, 51, z) % 1000;
                double drift = noise(x, z, 12, 7);
                Block flower = FLOWERS[(int) (noise(x, z, 17, 8) * 2.999 * FLOWERS.length) % FLOWERS.length];
                BlockState s = drift > 0.6 && r < 500 ? flower.defaultBlockState() : r < 40 ? leaves(r % 3 == 0 ? Blocks.FLOWERING_AZALEA_LEAVES : r % 3 == 1 ? Blocks.AZALEA_LEAVES : Blocks.OAK_LEAVES)
                        : r < 110 ? flower.defaultBlockState() : r < 520 ? (r % 4 == 0 ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState() : null;
                if (s == null) continue;
                w.setIf(x, y, z, s, onGrass);
                if (r < 16) w.setIf(x, y + 1, z, s, (level, pos) -> level.getBlockState(pos.below()).is(s.getBlock()) && level.getBlockState(pos).isAir());
            }
    }

    // ------------------------------------------------------------------------------------------------ the yards' life

    /** A lamp: a dressed foot, a post, a cross arm, a lantern hung from each end. */
    private void lamp(int x, int y, int z) {
        for (int i = 0; i <= 3; i++) set(x, y + i, z, fx("lamp_post", Direction.NORTH, i == 0 ? 0 : i == 3 ? 2 : 1));
    }

    /** A banner mast: a stepped foot, a tall pole, the Capital's banner hung towards f. */
    private void mast(int x, int y, int z, Direction f) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) set(x + dx, y, z + dz, Math.abs(dx) + Math.abs(dz) == 2 ? slab(false) : trim());
        for (int i = 1; i <= 16; i++) set(x, y + i, z, fx("mast", f, i == 1 ? 0 : i == 16 ? 3 : i % 5 == 0 ? 2 : 1));
        set(x + f.getStepX(), y + 14, z + f.getStepZ(), banner(f, false));
    }

    /** A victory column: a stepped plinth with a fire on each corner, a tall shaft banded in gold, a gilded crown. */
    private void column(int x, int y, int z) {
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++) {
                int e = Math.max(Math.abs(dx), Math.abs(dz));
                boolean corner = Math.abs(dx) == 3 && Math.abs(dz) == 3;
                if (e == 3) set(x + dx, y, z + dz, corner ? trim() : slab(false));
                else for (int yy = y; yy <= y + (e == 1 ? 3 : 0); yy++) set(x + dx, yy, z + dz, yy == y + 2 ? gilt() : trim());
                if (corner) set(x + dx, y + 1, z + dz, CapitalBlocks.BRAZIER.get().defaultBlockState());
            }
        for (int yy = y + 1; yy <= y + 22; yy++) set(x, yy, z, yy % 6 == 0 ? gilt() : wall());
        for (Direction d : Direction.Plane.HORIZONTAL) {
            set(x + d.getStepX(), y + 4, z + d.getStepZ(), step(d.getOpposite(), false));
            set(x + d.getStepX(), y + 22, z + d.getStepZ(), step(d.getOpposite(), true));
            set(x + d.getStepX(), y + 23, z + d.getStepZ(), slab(false));
        }
        set(x, y + 23, z, trim());
        set(x, y + 24, z, Blocks.GOLD_BLOCK.defaultBlockState());
        set(x, y + 25, z, Blocks.GOLD_BLOCK.defaultBlockState());
        finial(x, y + 26, z, false);
    }

    /** A fountain: a wide round basin, a stem with a bowl half way up, a gilded crown. */
    private void fountain(int cx, int y, int cz) {
        BlockState water = Blocks.WATER.defaultBlockState();
        for (int x = cx - 12; x <= cx + 12; x++)
            for (int z = cz - 12; z <= cz + 12; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d > 12.5) continue;
                if (d > 7.5) { // a round place about it
                    set(x, y, z, d > 11.5 ? trim() : flag(x, y, z, 0));
                    continue;
                }
                set(x, y, z, wall());
                set(x, y + 1, z, d > 6.5 || d <= 1.5 ? trim() : water);
                set(x, y + 2, z, d > 6.5 ? slab(false) : AIR);
                if (d <= 1.5) for (int yy = y + 2; yy <= y + 4; yy++) set(x, yy, z, d < 0.5 || yy == y + 2 ? wall() : AIR);
                if (d <= 3.5 && d > 0.5) set(x, y + 5, z, d > 2.5 ? slab(true) : trim());
                if (d <= 2.5 && d > 0.5) set(x, y + 6, z, water);
                if (d > 2.5 && d <= 3.5) set(x, y + 6, z, slab(false));
            }
        for (int yy = y + 3; yy <= y + 8; yy++) set(cx, yy, cz, yy == y + 7 ? gilt() : wall());
        set(cx, y + 9, cz, Blocks.GOLD_BLOCK.defaultBlockState());
        finial(cx, y + 10, cz, false);
    }

    /** The palace court: the great oak on its round lawn, a stone seat round its foot, lights in its limbs, a walk round it; urns and lamps along the fronts. */
    private void court() {
        int cx = AXIS, cz = -415, y = inner;
        for (int x = cx - 21; x <= cx + 21; x++)
            for (int z = cz - 21; z <= cz + 21; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d > 21.5) continue;
                boolean walk = d > 19.5 || Math.abs(d - 11) <= 1.3 || d > 11 && (Math.abs(x - cx) <= 1 || Math.abs(z - cz) <= 1);
                if (walk) {
                    set(x, y, z, flag(x, y, z, hash(x, 61, z) % 7 == 0 ? 1 : 0));
                    set(x, y + 1, z, AIR);
                    continue;
                }
                set(x, y, z, Blocks.GRASS_BLOCK.defaultBlockState());
                long r = hash(x, 62, z) % 100;
                Block flower = FLOWERS[(int) (noise(x, z, 9, 9) * 2.999 * FLOWERS.length) % FLOWERS.length];
                if (d <= 6.5 && d > 5.3) { // the seat round the tree
                    set(x, y + 1, z, slab(false));
                    continue;
                }
                set(x, y + 1, z, d > 12.5 && d < 19 && r < 55 ? flower.defaultBlockState() : r < 30 ? Blocks.SHORT_GRASS.defaultBlockState() : AIR);
            }
        tree(cx, y + 1, cz, 1.2, 20261206L, Blocks.OAK_LOG, Blocks.OAK_WOOD, Blocks.OAK_LEAVES, Blocks.DARK_OAK_LEAVES, true);
        for (int k = 0; k < 8; k++) {
            double a = Math.PI / 4 * k + Math.PI / 8;
            lamp(cx + (int) Math.round(Math.cos(a) * 20.5), y + 1, cz + (int) Math.round(Math.sin(a) * 20.5));
        }
        for (int x = -296; x <= -168; x += 8) { // urns along the keep's front, benches between them
            if (Math.abs(x - AXIS) < 30) continue;
            urn(x, y + 1, -449, x);
            set(x + 4, y + 1, -450, fx("garden_bench", Direction.SOUTH, 0));
        }
        for (int side = -1; side <= 1; side += 2) { // a column each side of the mouth, masts before the portal
            column(AXIS + side * 24, y + 1, -372);
            mast(AXIS + side * 12, y + 1, -441, Direction.SOUTH);
        }
    }

    /**
     * What goes on in the yards: the processional way from the gate to the long stair between banner masts and lamps,
     * round a fountain half way; a tilt yard with butts and quintains by the knights' hall, a paddock and hay by the
     * stables, the wells, the forge's yard, stores by the barracks, victory columns; the palace court.
     */
    private void life() {
        int y = outer;
        BlockState fan = CapitalBlocks.PAVING.get(CapitalBlocks.Paving.FAN.ordinal()).get(0).get().defaultBlockState();
        for (int s = 0; s < WAY.length - 1; s++) {
            int[] a = WAY[s], b = WAY[s + 1];
            double l = Math.hypot(b[0] - a[0], b[1] - a[1]), ux = (b[0] - a[0]) / l, uz = (b[1] - a[1]) / l;
            for (int x = Math.min(a[0], b[0]) - 8; x <= Math.max(a[0], b[0]) + 8; x++)
                for (int z = Math.min(a[1], b[1]) - 8; z <= Math.max(a[1], b[1]) + 8; z++) {
                    double t = (x - a[0]) * ux + (z - a[1]) * uz, off = Math.abs((x - a[0]) * uz - (z - a[1]) * ux);
                    if (t < -4 || t > l + 4 || off > 5.5) continue;
                    set(x, y, z, off > 4.5 ? trim() : CapitalBlocks.PavingBlock.at(fan, new BlockPos(x, y, z)));
                    set(x, y + 1, z, AIR);
                }
            if (s != 1) continue;
            int n = (int) (l / 11);
            for (int k = 0; k <= n; k++)
                for (int side = -1; side <= 1; side += 2) {
                    double t = k * l / n;
                    if (Math.abs(t - l / 2) < 16) continue; // the fountain's place
                    int px = (int) Math.round(a[0] + ux * t + side * uz * 9), pz = (int) Math.round(a[1] + uz * t - side * ux * 9);
                    if (k % 2 == 0) mast(px, y + 1, pz, Direction.SOUTH);
                    else lamp(px, y + 1, pz);
                }
        }
        fountain((WAY[1][0] + WAY[2][0]) / 2, y, (WAY[1][1] + WAY[2][1]) / 2);
        // the tilt yard east of the knights' hall: sand between rails, straw butts at its north end, quintains
        BlockState sand = Blocks.SAND.defaultBlockState();
        for (int x = -364; x <= -356; x++) // between the knights' hall and the inner curtain
            for (int z = -461; z <= -401; z++) set(x, y, z, hash(x, 7, z) % 5 == 0 ? Blocks.COARSE_DIRT.defaultBlockState() : sand);
        rails(-365, -462, -355, -400, y + 1, -360, -400, true, true);
        for (int x = -363; x <= -357; x += 3) set(x, y + 1, -460, fx("archery_butt", Direction.SOUTH, 0)); // butts
        for (int z = -440; z <= -420; z += 20) // quintains down the middle of the lists
            for (int i = 0; i <= 1; i++) set(-360, y + 1 + i, z, fx("quintain", Direction.NORTH, i));
        set(-364, y + 1, -407, fx("weapon_stand", Direction.EAST, 0));
        for (int z = -444; z <= -412; z += 8) set(Math.floorMod(z, 16) == 4 ? -362 : -358, y + 1, z, fx("training_dummy", Math.floorMod(z, 16) == 4 ? Direction.EAST : Direction.WEST, 0)); // pells to strike at
        for (int z = -456; z <= -404; z += 13) set(-356, y + 1, z, fx("brazier", Direction.NORTH, 0)); // fires for the evening's practice
        set(-364, y + 1, -402, fx("arrow_barrel", Direction.EAST, 0));
        set(-364, y + 1, -404, fx("bolt_stand", Direction.EAST, 0));
        // the stables' paddock south of them, hay and a trough
        for (int x = -398; x <= -373; x++)
            for (int z = -309; z <= -291; z++) set(x, y, z, hash(x, 9, z) % 3 == 0 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.DIRT_PATH.defaultBlockState());
        rails(-399, -309, -372, -290, y + 1, -372, -300, false, true);
        for (int k = 0; k < 5; k++) set(-396 + k * 2, y + 1, -307, fx("hay", Direction.from2DDataValue(k % 4), k % 4));
        for (int k = 0; k < 3; k++) set(-388 + k, y + 1, -292, fx("trough", Direction.NORTH, k + 1));
        for (int k = 0; k < 4; k++) set(-382 + k, y + 1, -296, fx("hitching_post", Direction.NORTH, k == 0 ? 1 : k == 3 ? 3 : 2));
        well(-346, y + 1, -330);
        for (int k = 0; k < 3; k++) set(-375, y + 1, -308 + k * 2, fx("kennel", Direction.WEST, 0)); // the hounds, the grooms' pump and block, the doves
        set(-374, y + 1, -297, fx("mounting_block", Direction.NORTH, 0));
        set(-374, y + 1, -292, fx("pump", Direction.WEST, 0));
        for (int i = 0; i <= 1; i++) {
            set(-397, y + 1 + i, -292, fx("dovecote", Direction.EAST, i));
            set(-72, y + 1 + i, -322, fx("hoist", Direction.SOUTH, i));
        }
        set(-66, y + 1, -325, fx("grindstone", Direction.WEST, 0));
        set(-66, y + 1, -328, fx("arrow_barrel", Direction.WEST, 0));
        well(-90, y + 1, -344);
        // the forge's yard east: a hearth and an anvil under the open sky, barrels by the barracks
        set(-70, y + 1, -325, com.mechanical.Smithing.SMITHING_HEARTH.get().defaultBlockState());
        set(-68, y + 1, -325, com.mechanical.Ironworking.BRONZE_ANVIL.get().defaultBlockState());
        for (int k = 0; k < 6; k++) {
            int bx = -69 + k % 3, bz = -360 - k / 3 * 2;
            set(bx, y + 1, bz, com.mechanical.village.StorageBarrel.BLOCK.get().defaultBlockState());
            if (k % 2 == 0) set(bx, y + 2, bz, com.mechanical.village.StorageBarrel.BLOCK.get().defaultBlockState());
        }
        for (int side = -1; side <= 1; side += 2) column(AXIS + side * 20, y + 1, -346);
        court();
        folk();
    }

    private void who(int x, int y, int z, Direction f, CapitalCastleFolk.Who who) {
        CapitalCastleFolk.set(w, x, y, z, f, who);
    }

    /** The people of the yards: the gates' guards, the men at practice in the tilt yard, the grooms, the smith, the gardeners. */
    private void folk() {
        int y = outer + 1;
        for (int side = -1; side <= 1; side += 2) {
            who(GATE_X + side * 4, y, -257, Direction.SOUTH, CapitalCastleFolk.gateKeeper()); // within the outer gate
            who(AXIS + side * 4, y, -350, Direction.SOUTH, CapitalCastleFolk.guard(side < 0 ? GuardKind.ROYAL_GUARD : GuardKind.ROYAL_SHIELD)); // at the foot of the inner gate's stair
        }
        who(-360, y, -408, Direction.NORTH, CapitalCastleFolk.town(TownRole.DRILLSERGEANT)); // the tilt yard
        who(-361, y, -444, Direction.WEST, CapitalCastleFolk.town(TownRole.SOLDIER));
        who(-359, y, -436, Direction.EAST, CapitalCastleFolk.town(TownRole.SOLDIER));
        who(-361, y, -412, Direction.WEST, CapitalCastleFolk.town(TownRole.SOLDIER));
        who(-360, y, -455, Direction.NORTH, CapitalCastleFolk.guard(GuardKind.CROSSBOWMAN)); // shooting at the butts
        who(-358, y, -426, Direction.WEST, CapitalCastleFolk.court(CourtKind.PRINCE)); // the Prince, watching the lists
        who(-385, y, -300, Direction.SOUTH, CapitalCastleFolk.worker(WorkerJob.STABLEHAND)); // the paddock, the wells
        who(-373, y, -294, Direction.WEST, CapitalCastleFolk.worker(WorkerJob.LAUNDRESS));
        who(-344, y, -330, Direction.WEST, CapitalCastleFolk.worker(WorkerJob.WATERCARRIER));
        who(-88, y, -344, Direction.WEST, CapitalCastleFolk.worker(WorkerJob.WATERCARRIER));
        who(-69, y, -323, Direction.NORTH, CapitalCastleFolk.worker(WorkerJob.BLACKSMITH)); // the forge's yard
        who(-64, y, -326, Direction.WEST, CapitalCastleFolk.worker(WorkerJob.WOODCUTTER));
        for (int k = 2; k < WALKS[0].length; k += 3) // the gardeners on the walks
            who(WALKS[0][k][0], y, WALKS[0][k][1], Direction.SOUTH, CapitalCastleFolk.worker(WorkerJob.GARDENER));
        who(AXIS + 11, inner + 1, -415, Direction.WEST, CapitalCastleFolk.worker(WorkerJob.GARDENER)); // the palace court
        who(AXIS - 11, inner + 1, -415, Direction.EAST, CapitalCastleFolk.court(CourtKind.MAID));
    }

    /** A well head on a square of dressed stone, its windlass under a slate roof. */
    private void well(int x, int y, int z) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) set(x + dx, y - 1, z + dz, trim());
        set(x, y, z, fx("well", Direction.SOUTH, 0));
        set(x, y + 1, z, fx("well", Direction.SOUTH, 1));
    }
}
