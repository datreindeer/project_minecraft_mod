package com.mechanical.worldgen;

import java.util.Arrays;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.WallSide;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Straight (axis aligned) stone arch bridges (docs/terrain-v2-plan.md "Broar"). {@link #plan} lays a bridge out from a
 * ground profile along its centre line and the water level; {@link #build} places it. u runs along the bridge from 0 to
 * length-1, v across it with 0 in the middle. Everything a column holds follows from the plan, except how deep its
 * footings go, which only reads that column itself: so a bridge can be built chunk by chunk in any order.
 */
public final class StoneBridge {
    public enum Type {
        /** One humped arch over a stream, 5 wide. */
        STREAM(2, 13, 3),
        /** A flat deck on several arches over a river. */
        RIVER(3, 9, 3),
        /** Tall narrow arches over a deep valley or ravine, wet or dry. */
        VIADUCT(3, 7, 3),
        /** A main road's viaduct with a gate tower at each end. */
        GATE(3, 9, 3);

        /** Half width: the parapets stand at v = ±half, so the bridge is 2·half+1 wide. */
        final int half;
        final int span, pier;

        Type(int half, int span, int pier) {
            this.half = half;
            this.span = span;
            this.pier = pier;
        }
    }

    /** A building stone with the shapes that go with it. */
    record Stone(Block block, Block stairs, Block slab) {}

    private static final Stone BRICK = new Stone(Blocks.STONE_BRICKS, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_SLAB);
    private static final Stone MOSSY = new Stone(Blocks.MOSSY_STONE_BRICKS, Blocks.MOSSY_STONE_BRICK_STAIRS, Blocks.MOSSY_STONE_BRICK_SLAB);
    private static final Stone CRACKED = new Stone(Blocks.CRACKED_STONE_BRICKS, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_SLAB);
    private static final Stone COBBLE = new Stone(Blocks.COBBLESTONE, Blocks.COBBLESTONE_STAIRS, Blocks.COBBLESTONE_SLAB);
    private static final Stone MOSSY_COBBLE = new Stone(Blocks.MOSSY_COBBLESTONE, Blocks.MOSSY_COBBLESTONE_STAIRS,
            Blocks.MOSSY_COBBLESTONE_SLAB);
    private static final Stone ANDESITE = new Stone(Blocks.ANDESITE, Blocks.ANDESITE_STAIRS, Blocks.ANDESITE_SLAB);
    private static final Stone SAND = new Stone(Blocks.SANDSTONE, Blocks.SANDSTONE_STAIRS, Blocks.SANDSTONE_SLAB);
    private static final Stone CUT_SAND = new Stone(Blocks.CUT_SANDSTONE, Blocks.SANDSTONE_STAIRS, Blocks.SANDSTONE_SLAB);
    private static final Stone SMOOTH_SAND = new Stone(Blocks.SMOOTH_SANDSTONE, Blocks.SMOOTH_SANDSTONE_STAIRS,
            Blocks.SMOOTH_SANDSTONE_SLAB);

    /** The stones of one region; a mix is picked per block by position (repeat an entry to weigh it). */
    public record Palette(Stone[] dressed, Stone[] rough, Stone[] walk, Stone[] wet, Block wall, Block wetWall, Block post) {
        public static final Palette STONE = new Palette(
                new Stone[] {BRICK, BRICK, BRICK, BRICK, BRICK, BRICK, CRACKED, MOSSY},
                new Stone[] {COBBLE, COBBLE, COBBLE, ANDESITE, ANDESITE, MOSSY_COBBLE},
                new Stone[] {COBBLE, COBBLE, ANDESITE, ANDESITE, BRICK},
                new Stone[] {MOSSY, MOSSY, MOSSY_COBBLE, MOSSY_COBBLE, BRICK, CRACKED},
                Blocks.STONE_BRICK_WALL, Blocks.MOSSY_STONE_BRICK_WALL, Blocks.CHISELED_STONE_BRICKS);
        public static final Palette SANDSTONE = new Palette(
                new Stone[] {CUT_SAND, CUT_SAND, CUT_SAND, SMOOTH_SAND}, new Stone[] {SAND}, new Stone[] {SMOOTH_SAND, SAND},
                new Stone[] {SAND, CUT_SAND}, Blocks.SANDSTONE_WALL, Blocks.SANDSTONE_WALL, Blocks.CHISELED_SANDSTONE);
    }

    /** No water under the bridge. */
    public static final int DRY = Integer.MIN_VALUE;
    private static final int TOWER_LEN = 4, TOWER_OUT = 5, DEPTH_MAX = 96, BATTER_HEIGHT = 14;

    /** An arch over the columns a..b: its underside is the half ellipse from spring up to spring + rise. */
    record Arch(int a, int b, double spring, double rise) {
        double under(double u) {
            double k = (u - (a + b + 1) / 2.0) / ((b - a + 1) / 2.0);
            return spring + rise * Math.sqrt(Math.max(0, 1 - k * k));
        }
    }

    /** A pier of the columns a..b, standing on ground (top solid block y, from the profile). */
    record Pier(int a, int b, int ground) {}

    /**
     * A planned bridge. (x0, z0) is the centre of column u = 0; the bridge runs toward +axis. h is the walking surface of
     * each column in half blocks (y 70.5 = 141) and never changes by more than one half block from column to column.
     */
    public record Plan(Type type, Direction.Axis axis, int x0, int z0, int water, Palette palette, int[] h, int[] floor,
            Arch[] arches, Pier[] piers, boolean[] posts, int[] towers) {
        public int length() {
            return h.length;
        }

        public int half() {
            return type.half;
        }

        public BlockPos at(int u, int y, int v) {
            return axis == Direction.Axis.X ? new BlockPos(x0 + u, y, z0 + v) : new BlockPos(x0 + v, y, z0 + u);
        }

        public double surface(int u) {
            return h[u] / 2.0;
        }

        Direction along(int sign) {
            return Direction.fromAxisAndDirection(axis, sign > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
        }

        Direction across(int sign) {
            return Direction.fromAxisAndDirection(axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X,
                    sign > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
        }

        /** The box holding every column of the bridge (all heights). */
        public BoundingBox bounds() {
            int side = side(type);
            return BoundingBox.fromCorners(at(0, -2048, -side), at(length() - 1, 2048, side));
        }

        int towerAt(int u) {
            for (int t : towers) if (u >= t && u < t + TOWER_LEN) return t;
            return -1;
        }
    }

    /**
     * Lays out a bridge. floor: the top solid block under the centre line for each column (the ground where the road
     * meets the bridge at both ends, the river bed under water); water: y of the top water block, or {@link #DRY}. The
     * deck starts flush with the ground at both ends and climbs or falls at most half a block per column.
     *
     * @throws IllegalArgumentException if the ends differ too much in height for the length
     */
    public static Plan plan(Type type, Direction.Axis axis, int x0, int z0, int[] floor, int water, Palette palette) {
        int n = floor.length;
        int a = 2 * (floor[0] + 1), b = 2 * (floor[n - 1] + 1);
        if (n < 7 || Math.abs(a - b) > n - 1) throw new IllegalArgumentException("ends " + a / 2 + " and " + b / 2 + " too far apart for " + n);
        int rim = Math.max(a, b), waterTop = water == DRY ? DRY / 4 : 2 * (water + 1);
        int target = switch (type) {
            case STREAM -> Math.max(rim + 3, waterTop + 11);
            case RIVER, VIADUCT, GATE -> Math.max(rim, waterTop + 12);
        };
        int[] h = new int[n];
        for (int u = 0; u < n; u++) h[u] = Math.clamp(Math.clamp(target, a - u, a + u), b - (n - 1 - u), b + (n - 1 - u));

        // the gap to arch over: from the first to the last column with water or room for an arch under the deck
        int g0 = -1, g1 = -1;
        for (int u = 1; u < n - 1; u++) {
            boolean wet = water != DRY && (floor[u] < water || type == Type.STREAM && (floor[u - 1] < water || floor[u + 1] < water));
            // a stream's one arch spans just the water (a dry one: the hollow); its humped ramps stay solid
            if (wet || h[u] / 2.0 - (floor[u] + 1) >= 3 && !(type == Type.STREAM && water != DRY)) {
                if (g0 < 0) g0 = u;
                g1 = u;
            }
        }
        Arch[] arches = new Arch[n];
        Pier[] piers = new Pier[n];
        boolean[] posts = new boolean[n];
        if (g0 >= 0 && g1 - g0 >= 2) {
            int gap = g1 - g0 + 1, p = type.pier;
            int depth = 0;
            for (int u = g0; u <= g1; u++) depth = Math.max(depth, h[u] / 2 - floor[u]);
            if (type == Type.VIADUCT && depth >= 26) p = 4;
            int spans = type == Type.STREAM && gap <= type.span ? 1 : Math.max(1, Math.round((gap + p) / (float) (type.span + p)));
            while (spans > 1 && (gap - (spans - 1) * p) / spans < 4) spans--;
            int open = gap - (spans - 1) * p;
            int[] widths = new int[spans];
            Arrays.fill(widths, open / spans);
            // the spare columns go to the middle spans, mirrored
            for (int rest = open % spans, i = 0; i < rest; i++) {
                int mid = (spans - 1) / 2, k = mid + ((i & 1) == 0 ? i / 2 : -(i + 1) / 2);
                widths[Math.floorMod(k, spans)]++;
            }
            int u = g0;
            for (int i = 0; i < spans; i++) {
                int lo = u, hi = u + widths[i] - 1;
                int low = Integer.MAX_VALUE;
                for (int k = lo; k <= hi; k++) low = Math.min(low, floor[k]);
                double apex = h[(lo + hi) / 2] / 2.0 - (type == Type.STREAM ? 1.25 : 1.75);
                double base = water != DRY && low < water ? water + (type == Type.STREAM ? 0.2 : 0.6) : low + 1.5;
                double rise = Math.max(1, Math.min(widths[i] / 2.0, apex - base));
                Arch arch = new Arch(lo, hi, apex - rise, rise);
                for (int k = lo; k <= hi; k++) arches[k] = arch;
                u = hi + 1;
                if (i < spans - 1) {
                    int ground = Integer.MAX_VALUE;
                    for (int k = u; k < u + p; k++) ground = Math.min(ground, floor[k]);
                    Pier pier = new Pier(u, u + p - 1, ground);
                    for (int k = u; k < u + p; k++) piers[k] = pier;
                    posts[u + (p - 1) / 2] = true;
                    u += p;
                }
            }
            // the banks' end of the outer arches are piers too (they get a buttress)
            for (int[] e : new int[][] {{g0 - 2, g0 - 1}, {g1 + 1, g1 + 2}}) {
                if (e[0] < 1 || e[1] > n - 2) continue;
                Pier pier = new Pier(e[0], e[1], Math.min(floor[e[0]], floor[e[1]]));
                piers[e[0]] = piers[e[1]] = pier;
                posts[e[0] < g0 ? e[1] : e[0]] = true;
            }
        }
        posts[0] = posts[n - 1] = true;
        for (int u = 1, last = 0; u < n - 1; u++) {
            if (posts[u]) last = u;
            else if (u - last >= 6) {
                boolean near = false;
                for (int k = u + 1; k <= u + 3 && k < n; k++) near |= posts[k];
                if (!near) {
                    posts[u] = true;
                    last = u;
                }
            }
        }
        int[] towers = {};
        if (type == Type.GATE && g0 >= 0) {
            int first = Math.max(2, g0 - TOWER_LEN - 1), second = Math.min(n - 2 - TOWER_LEN, g1 + 2);
            if (second >= first + TOWER_LEN + 4) towers = new int[] {first, second};
        }
        return new Plan(type, axis, x0, z0, water, palette, h, floor.clone(), arches, piers, posts, towers);
    }

    /**
     * The profile of real terrain along a bridge line, for {@link #plan}: {@code floor} per column, and in the last element
     * the water level (top water block) or {@link #DRY}.
     */
    public static int[] sample(WorldGenLevel level, Direction.Axis axis, int x0, int z0, int length) {
        int[] out = new int[length + 1];
        int water = DRY;
        for (int u = 0; u < length; u++) {
            int x = axis == Direction.Axis.X ? x0 + u : x0, z = axis == Direction.Axis.X ? z0 : z0 + u;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z);
            while (p.getY() > level.getMinY()) {
                BlockState s = level.getBlockState(p);
                if (ground(s)) break;
                if (s.getFluidState().is(FluidTags.WATER) && p.getY() > water) water = p.getY();
                p.move(Direction.DOWN);
            }
            out[u] = p.getY();
        }
        out[length] = water;
        return out;
    }

    /** How far from the centre line any part of the bridge reaches. */
    private static int side(Type type) {
        return type == Type.GATE ? TOWER_OUT + 1 : type.half + 2;
    }

    /** Places the part of the bridge inside clip. */
    public static void build(WorldGenLevel level, Plan p, BoundingBox clip) {
        int side = side(p.type());
        for (int u = 0; u < p.length(); u++)
            for (int v = -side; v <= side; v++) {
                BlockPos c = p.at(u, 0, v);
                if (c.getX() < clip.minX() || c.getX() > clip.maxX() || c.getZ() < clip.minZ() || c.getZ() > clip.maxZ()) continue;
                int av = Math.abs(v);
                if (av <= p.half()) body(level, p, u, v);
                else outside(level, p, u, v);
                int t = p.towerAt(u);
                if (t >= 0 && av >= p.half()) towerSide(level, p, t, u, v);
                else if (t >= 0) gateway(level, p, t, u, v);
                if (p.type() == Type.GATE) ledges(level, p, u, v);
            }
    }

    // ---- the deck, spandrels, arches and the pier cores: |v| <= half ----

    private static void body(WorldGenLevel level, Plan p, int u, int v) {
        int h = p.h()[u], deck = h / 2 - 1; // the top full block
        boolean face = Math.abs(v) == p.half(), slab = (h & 1) != 0;
        Arch arch = p.arches()[u];
        // headroom: terrain, trees and plants off the road
        for (int y = deck + 1; y <= deck + 7; y++) clear(level, p.at(u, y, v));

        for (int y = deck; y >= deck - 1 - DEPTH_MAX; y--) {
            BlockPos at = p.at(u, y, v);
            Stone stone;
            if (arch == null) {
                stone = y == deck && !face ? walk(p, at) : face || p.piers()[u] != null ? dressed(p, at) : rough(p, at);
                if (fill(level, p, at, stone.block().defaultBlockState())) continue;
                break;
            }
            // an arch column: which quarters of this block (in the u-y plane) are above the underside?
            double mid = (arch.a() + arch.b() + 1) / 2.0, max = h / 2.0 - 1;
            boolean low = u + 0.5 < mid;
            double centre = Math.min(max, arch.under(u + 0.5)), near = Math.min(max, arch.under(u + (low ? 0.25 : 0.75))),
                    far = Math.min(max, arch.under(u + (low ? 0.75 : 0.25)));
            boolean top = y + 0.75 > centre, bottomPier = y + 0.25 > near, bottomCrown = y + 0.25 > far;
            if (!top) break;
            boolean ring = y < centre + 1.15;
            stone = y == deck && !face ? walk(p, at) : ring ? (face ? dressed(p, at) : rough(p, at)) : rough(p, at);
            BlockState state = bottomCrown ? stone.block().defaultBlockState()
                    : bottomPier ? stairs(stone, p.along(low ? -1 : 1), Half.TOP) : slabState(stone, SlabType.TOP);
            // the spandrel sits one block back from the ring and the piers: shadow instead of one flat wall
            if (!(face && !ring && y < deck)) set(level, at, state);
            if (!bottomPier) break;
        }

        if (!face) {
            if (slab) set(level, p.at(u, deck + 1, v), slabState(walk(p, p.at(u, deck + 1, v)), SlabType.BOTTOM));
            return;
        }
        // the parapet: a wall on the deck's edge, a capped stone post every few columns
        if (slab) set(level, p.at(u, deck + 1, v), dressed(p, p.at(u, deck + 1, v)).block().defaultBlockState());
        int wy = wallY(p, u);
        BlockPos at = p.at(u, wy, v);
        if (p.posts()[u]) {
            set(level, at, p.palette().post().defaultBlockState());
            set(level, at.above(), slabState(p.palette().dressed()[0], SlabType.BOTTOM));
            return;
        }
        BlockState wall = wetAt(p, at) ? p.palette().wetWall().defaultBlockState() : p.palette().wall().defaultBlockState();
        boolean back = joins(p, u - 1, wy), ahead = joins(p, u + 1, wy);
        wall = wall.setValue(side(p.along(-1)), back ? WallSide.LOW : WallSide.NONE)
                .setValue(side(p.along(1)), ahead ? WallSide.LOW : WallSide.NONE)
                .setValue(WallBlock.UP, !(back && ahead) || Math.floorMod(u, 3) == 0);
        set(level, at, wall);
    }

    private static int wallY(Plan p, int u) {
        return (p.h()[u] + 1) / 2;
    }

    /** Whether a parapet wall at height y joins the column u: its wall or post at that height, or its higher base. */
    private static boolean joins(Plan p, int u, int y) {
        return u >= 0 && u < p.length() && wallY(p, u) >= y;
    }

    private static net.minecraft.world.level.block.state.properties.EnumProperty<WallSide> side(Direction d) {
        return WallBlock.PROPERTY_BY_DIRECTION.get(d);
    }

    // ---- outside the parapets: cornice, buttresses, footings, cutwaters, end newels ----

    private static void outside(WorldGenLevel level, Plan p, int u, int v) {
        int out = Math.abs(v) - p.half(); // 1 or 2 (more only beside gate towers)
        if (out > 2) return;
        int deck = p.h()[u] / 2 - 1;
        Direction in = p.across(v > 0 ? -1 : 1);
        Pier pier = p.piers()[u];
        boolean wet = p.water() != DRY;
        if (out == 1 && (u == 0 || u == p.length() - 1)) { // the end newel: the parapet flares into a stout post
            int wy = wallY(p, u);
            column(level, p, u, v, wy - 1);
            set(level, p.at(u, wy, v), p.palette().post().defaultBlockState());
            set(level, p.at(u, wy + 1, v), slabState(p.palette().dressed()[0], SlabType.BOTTOM));
            return;
        }
        if (pier != null && p.floor()[u] < deck - 2) {
            int width = pier.b() - pier.a() + 1, inner = width >= 3 ? 1 : 0;
            boolean pilaster = u >= pier.a() + inner && u <= pier.b() - inner;
            int footTop = footTop(p, pier);
            int height = deck - pier.ground();
            if (out == 1 && pilaster) { // a buttress up to just under the cornice, its cap sloping outward
                column(level, p, u, v, deck - 2);
                put(level, p, u, v, deck - 1, stairs(dressed(p, p.at(u, deck - 1, v)), in, Half.BOTTOM));
            } else if (out == 1) {
                // the pier's own shoulders: an impost ledge where the arch springs, and a footing
                Arch next = p.arches()[Math.max(0, pier.a() - 1)] != null ? p.arches()[pier.a() - 1] : p.arches()[Math.min(p.length() - 1, pier.b() + 1)];
                int spring = next == null ? footTop : (int) Math.floor(next.spring());
                if (height >= BATTER_HEIGHT) { // tall piers are thicker below the springing
                    column(level, p, u, v, spring - 1);
                    put(level, p, u, v, spring, stairs(dressed(p, p.at(u, spring, v)), in, Half.BOTTOM));
                } else {
                    column(level, p, u, v, footTop);
                    if (spring > footTop + 1 && spring < deck - 1)
                        put(level, p, u, v, spring, stairs(dressed(p, p.at(u, spring, v)), in, Half.TOP));
                }
            }
            // out 2: the widened foot, and on tall piers a stepped batter
            if (out == 2) {
                int top = footTop - 1;
                if (pilaster && height >= BATTER_HEIGHT) top = pier.ground() + height * 2 / 5;
                else if (pilaster && wet) top = footTop; // the cutwater's nose
                column(level, p, u, v, top - 1);
                put(level, p, u, v, top, stairs(dressed(p, p.at(u, top, v)), in, Half.BOTTOM));
            }
        } else if (out == 1) {
            Direction toPier = footDirection(p, u);
            if (toPier != null) { // the foot reaches one column into the opening
                int footTop = footTop(p, p.piers()[u + (toPier == p.along(1) ? 1 : -1)]);
                column(level, p, u, v, footTop - 1);
                put(level, p, u, v, footTop, stairs(dressed(p, p.at(u, footTop, v)), toPier, Half.BOTTOM));
            }
        }
        if (out == 1) cornice(level, p, u, v, deck, in);
    }

    /** The ledge under the parapet that casts a shadow line along the whole bridge. */
    private static void cornice(WorldGenLevel level, Plan p, int u, int v, int deck, Direction in) {
        BlockPos at = p.at(u, deck, v);
        if (!ground(level.getBlockState(at))) set(level, at, stairs(dressed(p, at), in, Half.TOP));
        for (int y = deck + 1; y <= deck + 3; y++) {
            BlockState s = level.getBlockState(p.at(u, y, v));
            if (s.is(BlockTags.LEAVES) || s.canBeReplaced() && s.getFluidState().isEmpty()) set(level, p.at(u, y, v), Blocks.AIR.defaultBlockState());
        }
    }

    private static int footTop(Plan p, Pier pier) {
        return p.water() != DRY && pier.ground() < p.water() ? p.water() + 1 : pier.ground() + 2;
    }

    /** Toward the pier next to this column, if the column starts or ends an arch beside one with a foot to speak of. */
    private static Direction footDirection(Plan p, int u) {
        for (int s : new int[] {-1, 1}) {
            int k = u + s;
            if (k >= 0 && k < p.length() && p.piers()[k] != null && p.arches()[u] != null && p.floor()[u] < p.h()[u] / 2 - 4) return p.along(s);
        }
        return null;
    }

    /** Solid stone in one column from the ground (or the river bed) up to top. */
    private static void column(WorldGenLevel level, Plan p, int u, int v, int top) {
        for (int y = top; y >= top - DEPTH_MAX; y--) {
            BlockPos at = p.at(u, y, v);
            if (!fill(level, p, at, dressed(p, at).block().defaultBlockState())) return;
        }
    }

    /** A shaped cap on top of a column, unless the bank already covers it. */
    private static void put(WorldGenLevel level, Plan p, int u, int v, int y, BlockState state) {
        BlockPos at = p.at(u, y, v);
        if (!ground(level.getBlockState(at))) set(level, at, state);
    }

    /** Places one block of a downward fill; false once it has bitten 2 blocks into solid ground. */
    private static boolean fill(WorldGenLevel level, Plan p, BlockPos at, BlockState state) {
        if (at.getY() <= level.getMinY()) return false;
        boolean solid = ground(level.getBlockState(at)), onward = !(solid && ground(level.getBlockState(at.below())));
        set(level, at, state);
        return onward;
    }

    static boolean ground(BlockState s) {
        return !s.isAir() && s.getFluidState().isEmpty() && s.canOcclude() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES);
    }

    /** Clears a block over the road: leaves, plants, snow, natural ground and tree trunks (whole, upward). */
    private static void clear(WorldGenLevel level, BlockPos at) {
        BlockState s = level.getBlockState(at);
        if (s.isAir() || !s.getFluidState().isEmpty()) return;
        if (s.is(BlockTags.LOGS)) {
            BlockPos.MutableBlockPos up = at.mutable();
            for (int i = 0; i < 32 && level.getBlockState(up).is(BlockTags.LOGS); i++, up.move(Direction.UP))
                set(level, up, Blocks.AIR.defaultBlockState());
        } else if (s.is(BlockTags.LEAVES) || s.canBeReplaced() || Trails.natural(s)
                // smoothed ground's half steps
                || s.getBlock() instanceof SlabBlock || s.getBlock() instanceof StairBlock) set(level, at, Blocks.AIR.defaultBlockState());
    }

    // ---- gate towers ----

    /**
     * The two flanks of a gate tower (|v| from the parapet line out to TOWER_OUT): solid stone to the ground, arrow slits,
     * a corbelled top with battlements.
     */
    private static void towerSide(WorldGenLevel level, Plan p, int t, int u, int v) {
        int av = Math.abs(v), base = towerBase(p, t), k = u - t, roof = base + 10;
        if (av > TOWER_OUT) return;
        boolean endFace = k == 0 || k == TOWER_LEN - 1, sideFace = av == TOWER_OUT, inFace = av == p.half();
        for (int y = roof; y >= base - DEPTH_MAX; y--) {
            BlockPos at = p.at(u, y, v);
            boolean corner = endFace && (sideFace || inFace);
            Stone stone = corner || y == base + 6 || y == roof ? dressed(p, at) : endFace || sideFace || inFace ? rough(p, at) : dressed(p, at);
            if (y >= base) {
                boolean slit = (y == base + 3 || y == base + 4 || y == base + 8) && (endFace && av == TOWER_OUT - 1 || sideFace && k == 1);
                set(level, at, slit ? bars(endFace ? p.across(1) : p.along(1)) : stone.block().defaultBlockState());
            } else if (!fill(level, p, at, stone.block().defaultBlockState())) break;
        }
        for (int y = roof + 1; y <= roof + 4; y++) clear(level, p.at(u, y, v));
        // battlements round the roof: merlons on the corners and every other block
        boolean edge = endFace || sideFace || inFace;
        if (!edge) return;
        boolean merlon = endFace && (sideFace || inFace) || endFace && ((av - p.half()) & 1) == 0 || !endFace && (k & 1) == 1 && sideFace;
        BlockPos at = p.at(u, roof + 1, v);
        if (merlon) {
            set(level, at, dressed(p, at).block().defaultBlockState());
            set(level, at.above(), slabState(dressed(p, at.above()), SlabType.BOTTOM));
        } else set(level, at, slabState(dressed(p, at), SlabType.BOTTOM));
    }

    private static BlockState bars(Direction line) {
        return Blocks.IRON_BARS.defaultBlockState().setValue(BlockStateProperties.NORTH, line.getAxis() == Direction.Axis.Z)
                .setValue(BlockStateProperties.SOUTH, line.getAxis() == Direction.Axis.Z)
                .setValue(BlockStateProperties.EAST, line.getAxis() == Direction.Axis.X)
                .setValue(BlockStateProperties.WEST, line.getAxis() == Direction.Axis.X);
    }

    private static int towerBase(Plan p, int t) {
        return p.h()[t + TOWER_LEN / 2] / 2;
    }

    /** The wall over the road between the flanks, with an arched gateway through it. */
    private static void gateway(WorldGenLevel level, Plan p, int t, int u, int v) {
        int base = towerBase(p, t), k = u - t, top = base + 7;
        double width = p.half() - 0.5; // the opening is v in [-width, width]
        boolean left = v < 0;
        for (int y = top; y >= base + 2; y--) {
            double centre = under(v, width, base), near = under(v + (left ? -0.25 : 0.25), width, base),
                    far = under(v + (left ? 0.25 : -0.25), width, base);
            boolean upper = y + 0.75 > centre, bottomOuter = y + 0.25 > near, bottomInner = y + 0.25 > far;
            if (!upper) break;
            BlockPos at = p.at(u, y, v);
            Stone stone = y < centre + 1.15 || y == top ? dressed(p, at) : rough(p, at);
            // v == 0 has no inner or outer side
            set(level, at, bottomInner || v == 0 && bottomOuter ? stone.block().defaultBlockState()
                    : bottomOuter ? stairs(stone, p.across(left ? -1 : 1), Half.TOP) : slabState(stone, SlabType.TOP));
            if (!bottomOuter) break;
        }
        if (k == 0 || k == TOWER_LEN - 1) {
            BlockPos at = p.at(u, top + 1, v);
            set(level, at, (v & 1) == 0 ? dressed(p, at).block().defaultBlockState() : slabState(dressed(p, at), SlabType.BOTTOM));
        }
    }

    private static double under(double v, double width, int base) {
        double k = v / width;
        return base + 2.6 + 2.2 * Math.sqrt(Math.max(0, 1 - k * k));
    }

    /** The stone ledges round the tops of the gate towers, standing out from their faces. */
    private static void ledges(WorldGenLevel level, Plan p, int u, int v) {
        int av = Math.abs(v);
        Stone brick = p.palette().dressed()[0];
        for (int t : p.towers()) {
            int roof = towerBase(p, t) + 10, k = u - t;
            boolean beside = k >= 0 && k < TOWER_LEN && av == TOWER_OUT + 1;
            boolean ahead = (k == -1 || k == TOWER_LEN) && av >= p.half() && av <= TOWER_OUT;
            if (beside) set(level, p.at(u, roof, v), stairs(brick, p.across(v > 0 ? -1 : 1), Half.TOP));
            if (ahead) set(level, p.at(u, roof, v), stairs(brick, p.along(k < 0 ? 1 : -1), Half.TOP));
        }
    }

    // ---- stones ----

    private static Stone pick(Stone[] mix, BlockPos at, int salt) {
        return mix[(int) Math.floorMod(Trails.mix(at.asLong() * 31 + salt), (long) mix.length)];
    }

    private static boolean wetAt(Plan p, BlockPos at) {
        return p.water() != DRY && at.getY() <= p.water() + 2;
    }

    private static Stone dressed(Plan p, BlockPos at) {
        return pick(wetAt(p, at) ? p.palette().wet() : p.palette().dressed(), at, 1);
    }

    private static Stone rough(Plan p, BlockPos at) {
        return pick(wetAt(p, at) ? p.palette().wet() : p.palette().rough(), at, 2);
    }

    private static Stone walk(Plan p, BlockPos at) {
        return pick(p.palette().walk(), at, 3);
    }

    private static BlockState stairs(Stone s, Direction facing, Half half) {
        return s.stairs().defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, half);
    }

    private static BlockState slabState(Stone s, SlabType type) {
        return s.slab().defaultBlockState().setValue(SlabBlock.TYPE, type);
    }

    private static void set(WorldGenLevel level, BlockPos at, BlockState state) {
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
            BlockState there = level.getBlockState(at);
            boolean water = there.getFluidState().is(FluidTags.WATER) && there.getFluidState().isSource();
            state = state.setValue(BlockStateProperties.WATERLOGGED, water);
        }
        level.setBlock(at, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private StoneBridge() {}
}
