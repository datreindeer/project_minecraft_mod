package com.mechanical.capital;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;

import com.mechanical.capital.CapitalBlocks.AshlarBlock;
import com.mechanical.capital.CapitalBlocks.Paving;

/**
 * The Capital's stone bridges over its river: one wherever the plan has a region of kind bridge (gen_capital_map.py draws
 * them straight, east-west, wherever a street crosses the water). Each is found once from the plan alone and every chunk
 * writes its own columns of it ({@link #shape}), so the order chunks are made in does not matter.
 * <p>
 * A bridge's axis comes from the streets at its two ends; its rows run square to the axis (q along, c across). The deck
 * runs level over the water at the lower street's level (never under {@link #DECK}, room for a boat under the arches) and
 * ramps straight to each street (in half blocks, slabs on the odd halves), so parapet and string course run level. It is paved like its streets (fan setts on a main street, cobbles otherwise) between parapets of
 * rampart ashlar coped in slabs that follow the deck's half steps, over a string course of coping stairs.
 * <p>
 * Under it, 2 to 4 equal arches over the water where all its rows are wet (the clear span), symmetric about the middle,
 * with piers standing in the river and pointed cutwaters upstream (north). Each arch springs just under the water: a low,
 * heavy segmental arch, never more than a little under a half circle. Its soffit follows the curve by column in quarter blocks: coping stairs and slabs where the
 * curve passes through a block, and on both faces a ring of coping round the head.
 */
final class CapitalBridges {
    /** The piers' width, the arch ring's thickness on the faces, the cutwaters' reach upstream. */
    static final int PIER = 3, NOSE = 3;
    static final double RING = 1.6;
    /** Where the arches spring: just under the water's surface (blocks over the city's base), so the whole curve shows. */
    static final double SPRING = -1;
    /** The lowest a bridge's level deck runs (blocks over base): arches low and heavy, a boat's room under them. */
    static final int DECK = 4;

    /** An arch: its first open row, span (rows), and the top of the air under its head (blocks over base). */
    record Arch(int q0, int span, int head) {}

    /**
     * A bridge: its middle (plan x, z), axis (ax, az), its rows qa..qb along and ca..cb across (ca upstream), the levels of
     * the streets at its ends, its paving, its deck's walk height per row (half blocks over base, like CapitalWays), its
     * clear span over the water (rows w0..w1) and its arches.
     */
    record Bridge(int x, int z, int ax, int az, int qa, int qb, int ca, int cb, int lowA, int lowB, Paving paving, int[] deck, int w0, int w1,
                  List<Arch> arches) {
        int px() {
            return -az;
        }

        int pz() {
            return ax;
        }

        /** The plan block at row q, across c. */
        int[] point(int q, int c) {
            return new int[] {x + q * ax + c * px(), z + q * az + c * pz()};
        }

        /** The deck's walk height at row q (half blocks over base): a full block at y2 / 2, a slab over it at an odd y2. */
        int y2(int q) {
            return deck[Math.clamp(q, qa, qb) - qa];
        }

        /** The arch over row q, or null (a pier or an abutment). */
        Arch arch(int q) {
            for (Arch a : arches) if (q >= a.q0() && q < a.q0() + a.span()) return a;
            return null;
        }
    }

    static final CapitalBridges BRIDGES = new CapitalBridges(CapitalPlan.PLAN);

    final List<Bridge> bridges = new ArrayList<>();
    /** Why a bridge region got no bridge (empty when all did). */
    final List<String> failed = new ArrayList<>();
    private final CapitalPlan plan;
    private final int bridge, street, main, quay, water, pier;

    private CapitalBridges(CapitalPlan plan) {
        this.plan = plan;
        bridge = plan.kinds.indexOf("bridge");
        street = plan.kinds.indexOf("street");
        main = plan.kinds.indexOf("main_street");
        quay = plan.kinds.indexOf("quay");
        water = plan.kinds.indexOf("water");
        pier = plan.kinds.indexOf("pier");
        Set<Long> seen = new HashSet<>();
        for (int z = plan.z0; z < plan.z0 + plan.height; z++)
            for (int x = plan.x0; x < plan.x0 + plan.width; x++) {
                if (plan.kind(x, z) != bridge || !seen.add(CapitalWays.key(x, z))) continue;
                List<int[]> cells = new ArrayList<>();
                ArrayDeque<int[]> todo = new ArrayDeque<>(List.of(new int[] {x, z}));
                while (!todo.isEmpty()) {
                    int[] c = todo.pop();
                    cells.add(c);
                    for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        int nx = c[0] + d[0], nz = c[1] + d[1];
                        if (plan.kind(nx, nz) == bridge && seen.add(CapitalWays.key(nx, nz))) todo.push(new int[] {nx, nz});
                    }
                }
                String why = build(cells);
                if (why != null) failed.add("the bridge region at " + x + ", " + z + ": " + why);
            }
    }

    private boolean wet(int x, int z) {
        int k = plan.kind(x, z);
        return k == water || k == bridge || k == pier;
    }

    private boolean paved(int k) {
        return k == street || k == main || k == quay;
    }

    /** Lays out the bridge over a region of the plan; null when laid, else why not. */
    private String build(List<int[]> cells) {
        int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z0 = Integer.MAX_VALUE, z1 = Integer.MIN_VALUE;
        for (int[] c : cells) {
            x0 = Math.min(x0, c[0]);
            x1 = Math.max(x1, c[0]);
            z0 = Math.min(z0, c[1]);
            z1 = Math.max(z1, c[1]);
        }
        // the axis: from the street at one end to the street at the other (the region's long way tells the ends apart)
        boolean alongX = x1 - x0 >= z1 - z0;
        double[] sum = new double[6]; // per end: x, z, count
        Set<Long> region = new HashSet<>();
        for (int[] c : cells) region.add(CapitalWays.key(c[0], c[1]));
        double mid = alongX ? (x0 + x1) / 2.0 : (z0 + z1) / 2.0;
        for (int x = x0 - 12; x <= x1 + 12; x++)
            for (int z = z0 - 12; z <= z1 + 12; z++) {
                int k = plan.kind(x, z);
                if (k != street && k != main) continue;
                if (alongX ? z < z0 - 2 || z > z1 + 2 : x < x0 - 2 || x > x1 + 2) continue;
                int e = (alongX ? x : z) < mid ? 0 : 3;
                sum[e] += x;
                sum[e + 1] += z;
                sum[e + 2]++;
            }
        if (sum[2] == 0 || sum[5] == 0) return "no street at both ends";
        double dx = sum[3] / sum[5] - sum[0] / sum[2], dz = sum[4] / sum[5] - sum[1] / sum[2];
        int ax = Math.abs(dx) >= Math.abs(dz) ? (int) Math.signum(dx) : 0, az = ax == 0 ? (int) Math.signum(dz) : 0;
        int px = -az, pz = ax, cx = (x0 + x1) / 2, cz = (z0 + z1) / 2;
        int qa = Integer.MAX_VALUE, qb = Integer.MIN_VALUE, ca = Integer.MAX_VALUE, cb = Integer.MIN_VALUE;
        for (int[] c : cells) {
            int q = (c[0] - cx) * ax + (c[1] - cz) * az, cc = (c[0] - cx) * px + (c[1] - cz) * pz;
            qa = Math.min(qa, q);
            qb = Math.max(qb, q);
            ca = Math.min(ca, cc);
            cb = Math.max(cb, cc);
        }
        // upstream is north (the river runs north to south): the cutwaters' side is ca, so c must run south
        if (pz < 0 || pz == 0 && px > 0) {
            ax = -ax;
            az = -az;
            px = -px;
            pz = -pz;
            int t = qa;
            qa = -qb;
            qb = -t;
            t = ca;
            ca = -cb;
            cb = -t;
        }
        if (cb - ca < 4) return "too narrow";
        // the levels at the ends: the paving just past each end on the middle row
        int cm = (ca + cb) / 2;
        int[] ends = new int[2];
        boolean mainEnd = false;
        for (int e = 0; e < 2; e++) {
            int q = e == 0 ? qa - 1 : qb + 1, step = e == 0 ? -1 : 1, found = -1;
            for (int i = 0; i < 8 && found < 0; i++, q += step) {
                int bx = cx + q * ax + cm * px, bz = cz + q * az + cm * pz, k = plan.kind(bx, bz);
                if (paved(k)) {
                    found = plan.level(bx, bz);
                    mainEnd |= k == main;
                }
            }
            if (found < 0) return "no paving past its " + (e == 0 ? "first" : "last") + " end";
            ends[e] = found;
        }
        Paving paving = mainEnd ? Paving.FAN : Paving.COBBLE;
        // the clear span: the rows wet across the whole width
        int w0 = qa, w1 = qb;
        for (int c = ca; c <= cb; c++) {
            int a = qa, b = qb;
            while (a <= qb && !wet(cx + a * ax + c * px, cz + a * az + c * pz)) a++;
            while (b >= qa && !wet(cx + b * ax + c * px, cz + b * az + c * pz)) b--;
            w0 = Math.max(w0, a);
            w1 = Math.min(w1, b);
        }
        // the deck: level over the water at the lower end's level (never under DECK: a boat's room under low arches), so
        // parapet and string course run level; each end ramps straight to its street, a half block every second row where
        // its abutment has room for that, else every row
        int len = qb - qa, top = 2 * Math.max(DECK, Math.min(ends[0], ends[1]));
        int[] deck = new int[len + 1];
        java.util.Arrays.fill(deck, top);
        for (int e = 0; e < 2; e++) {
            int end = 2 * ends[e], rise = Math.abs(top - end), per = 2 * rise <= (e == 0 ? w0 - qa : qb - w1) ? 2 : 1;
            for (int from = 0; from < rise * per && from <= len; from++)
                deck[e == 0 ? from : len - from] = end + Integer.signum(top - end) * (from / per);
        }
        int clear = w1 - w0 + 1;
        // 2 to 4 equal arches of odd span (a single apex row): none flatter than about a half circle if any count allows,
        // then the span nearest 11;
        // what is left goes to the abutments
        Bridge b0 = new Bridge(cx, cz, ax, az, qa, qb, ca, cb, ends[0], ends[1], paving, deck, w0, w1, List.of());
        List<Arch> arches = null;
        int best = Integer.MAX_VALUE;
        for (int k = 2; k <= 4; k++) {
            int span = (clear - (k - 1) * PIER) / k;
            if (span % 2 == 0) span--;
            if (span < 7) continue;
            List<Arch> as = arches(b0, k, span, (clear - k * span - (k - 1) * PIER) / 2, ends[0] != ends[1]);
            int score = Math.abs(span - 11);
            for (Arch a : as) if (a.head() + 1 - SPRING < span / 2.0 - 1.5) score += 100;
            for (Arch a : as) if (a.head() < 0) score += 10000;
            if (score < best) {
                best = score;
                arches = as;
            }
        }
        if (arches == null) return "the river is too narrow there for two arches (" + clear + ")";
        if (best >= 10000) return "no room over the water under the deck";
        bridges.add(new Bridge(cx, cz, ax, az, qa, qb, ca, cb, ends[0], ends[1], paving, deck, w0, w1, List.copyOf(arches)));
        return null;
    }

    /**
     * k arches of the span from left rows past the clear span's start, each with its head as high as the deck over it and
     * over its mirror allows (a sloping deck: all as low as the lowest, so they stay alike).
     */
    private static List<Arch> arches(Bridge b, int k, int span, int left, boolean sloping) {
        List<Arch> as = new ArrayList<>();
        int lowest = Integer.MAX_VALUE;
        for (int i = 0; i < k; i++) {
            int q0 = b.w0() + left + i * (span + PIER), m0 = b.w0() + left + (k - 1 - i) * (span + PIER), low = Integer.MAX_VALUE;
            for (int q = 0; q < span; q++) low = Math.min(low, Math.min(b.y2(q0 + q), b.y2(m0 + q)) >> 1);
            lowest = Math.min(lowest, low);
            as.add(new Arch(q0, span, low - 2)); // the ring's top stone under the deck's block
        }
        if (sloping) for (int i = 0; i < k; i++) as.set(i, new Arch(as.get(i).q0(), span, lowest - 2));
        return as;
    }

    /**
     * The arch's intrados at x rows from its first open row's start (0..span): the height (blocks over base) of the
     * stone's underside. A two-centred pointed arch springing from the bed, or a segmental one where too low for that.
     */
    static double intrados(Arch a, double x, double grow) {
        double s = a.span(), h = Math.min(a.head() + 1 - SPRING, s / 2 - 1), m = Math.min(x, s - x);
        double r = (h * h + s * s / 4) / (2 * h), c = SPRING + h - r;
        return c + Math.sqrt(Math.max(0, (r + grow) * (r + grow) - (m - s / 2) * (m - s / 2)));
    }

    /** Writes the bridges' share of chunk c (world blocks), the plan's middle at centre, the city's base at base. */
    void shape(WorldGenLevel level, ChunkPos c, BlockPos centre, int base) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (Bridge b : bridges) {
            int[] a = b.point(b.qa() - 1, b.ca() - NOSE - 1), z = b.point(b.qb() + 1, b.cb() + 1);
            int bx0 = Math.min(a[0], z[0]) + centre.getX(), bx1 = Math.max(a[0], z[0]) + centre.getX();
            int bz0 = Math.min(a[1], z[1]) + centre.getZ(), bz1 = Math.max(a[1], z[1]) + centre.getZ();
            if (bx1 < c.getMinBlockX() || bx0 > c.getMaxBlockX() || bz1 < c.getMinBlockZ() || bz0 > c.getMaxBlockZ()) continue;
            for (int X = c.getMinBlockX(); X <= c.getMaxBlockX(); X++)
                for (int Z = c.getMinBlockZ(); Z <= c.getMaxBlockZ(); Z++) {
                    int dx = X - centre.getX() - b.x(), dz = Z - centre.getZ() - b.z();
                    column(level, b, dx * b.ax() + dz * b.az(), dx * b.px() + dz * b.pz(), X, Z, base, p);
                }
        }
    }

    private static Direction dir(int dx, int dz) {
        return dx > 0 ? Direction.EAST : dx < 0 ? Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    /** Ashlar at world p: mossy at the water, weathered now and then just over it. */
    private static BlockState ashlar(BlockPos p, int y) {
        double r = CapitalRelief.hash(p.getX() * 31 + p.getY(), p.getZ());
        var block = y <= -1 || y <= 0 && r < 0.6 ? CapitalBlocks.ASHLAR_MOSSY : y <= 2 && r < 0.4 || r < 0.08 ? CapitalBlocks.ASHLAR_WEATHERED : CapitalBlocks.ASHLAR;
        return AshlarBlock.at(block.get().defaultBlockState(), p);
    }

    private static BlockState wet(BlockState s, int y) {
        return s.hasProperty(BlockStateProperties.WATERLOGGED) ? s.setValue(BlockStateProperties.WATERLOGGED, y <= -1) : s;
    }

    /** Writes the bridge's column at row q, across c (world X, Z), if it has one there. */
    private void column(WorldGenLevel level, Bridge b, int q, int c, int X, int Z, int base, BlockPos.MutableBlockPos p) {
        if (q < b.qa() || q > b.qb()) return;
        int[] pt = b.point(q, c);
        int y2 = b.y2(q), f = y2 >> 1;
        BlockState coping = CapitalBlocks.COPING.get().defaultBlockState(), copingStairs = CapitalBlocks.COPING_STAIRS.get().defaultBlockState();
        Direction along = dir(b.ax(), b.az()), across = dir(b.px(), b.pz());
        if (c < b.ca() || c > b.cb()) {
            if (!wet(pt[0], pt[1])) return;
            // the string course under the parapet, out over the water on both faces
            if (c == b.ca() - 1 || c == b.cb() + 1)
                level.setBlock(p.set(X, base + f, Z), CapitalWall.stairs(copingStairs, c < b.ca() ? across : across.getOpposite(), true), Block.UPDATE_CLIENTS);
            // a pier's cutwater upstream: a point narrowing a row each block out, coped in stairs sloping down from the pier
            int d = b.ca() - c;
            if (d < 1 || d > NOSE) return;
            boolean nose = false; // a block wider than the pier at its root, where the arches leave it at the water
            for (int i = 0; i + 1 < b.arches().size(); i++)
                nose |= Math.abs(q - (b.arches().get(i).q0() + b.arches().get(i).span() + PIER / 2)) <= PIER / 2 + 1 - (d - 1);
            if (!nose) return;
            for (int y = SPRING_Y - 3; y <= 0; y++) level.setBlock(p.set(X, base + y, Z), ashlar(p, y), Block.UPDATE_CLIENTS);
            level.setBlock(p.set(X, base + 1, Z), CapitalWall.stairs(copingStairs, across, false), Block.UPDATE_CLIENTS);
            return;
        }
        boolean face = c == b.ca() || c == b.cb();
        Arch arch = b.arch(q);
        int bottom = SPRING_Y - 3, from = bottom; // the first y of solid masonry
        if (arch != null) {
            // the soffit in quarter blocks: the curve's height at the row's two halves, rounded to halves
            double x = q - arch.q0() + 0.5;
            int hl = (int) Math.round(2 * intrados(arch, x - 0.25, 0)), hr = (int) Math.round(2 * intrados(arch, x + 0.25, 0));
            int lo = Math.min(hl, hr), hi = Math.max(hl, hr), y0 = Math.floorDiv(lo, 2);
            BlockState s;
            if (lo == hi) s = (lo & 1) == 0 ? null
                    : CapitalBlocks.COPING_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
            else if ((lo & 1) == 0) s = CapitalWall.stairs(copingStairs, hl < hr ? along.getOpposite() : along, true); // the low half hangs on the side the curve falls to
            else s = CapitalBlocks.COPING_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
            from = y0;
            if (s != null) {
                level.setBlock(p.set(X, base + y0, Z), wet(s, y0), Block.UPDATE_CLIENTS);
                from = y0 + 1;
            }
            // on the faces a ring of coping round the head
            if (face) {
                double ext = intrados(arch, x, RING);
                for (int y = from; y < f && y + 0.5 < ext; y++) level.setBlock(p.set(X, base + y, Z), coping, Block.UPDATE_CLIENTS);
                while (from < f && from + 0.5 < ext) from++;
            }
        }
        for (int y = from; y < f; y++) level.setBlock(p.set(X, base + y, Z), ashlar(p.set(X, base + y, Z), y), Block.UPDATE_CLIENTS);
        if (!face) {
            int wear = CapitalGround.wear(X, Z, Math.min(c - b.ca(), b.cb() - c), 0, 0.8);
            level.setBlock(p.set(X, base + f, Z), CapitalBlocks.paving(b.paving(), wear, p), Block.UPDATE_CLIENTS);
            if ((y2 & 1) == 1) level.setBlock(p.set(X, base + f + 1, Z), CapitalBlocks.pavingSlab(b.paving(), wear, p.set(X, base + f + 1, Z)), Block.UPDATE_CLIENTS);
            for (int y = f + 1 + (y2 & 1); y <= f + 4; y++) level.setBlock(p.set(X, base + y, Z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            return;
        }
        // the parapet: ashlar a block over the deck, coped a half block higher (a slab over a full deck, a block over a slab),
        // posts a block higher at the ends
        boolean post = q == b.qa() || q == b.qb();
        level.setBlock(p.set(X, base + f, Z), ashlar(p, f), Block.UPDATE_CLIENTS);
        level.setBlock(p.set(X, base + f + 1, Z), ashlar(p.set(X, base + f + 1, Z), f + 1), Block.UPDATE_CLIENTS);
        level.setBlock(p.set(X, base + f + 2, Z), post || (y2 & 1) == 1 ? coping
                : CapitalBlocks.COPING_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM), Block.UPDATE_CLIENTS);
    }

    /** The river bed's block row (blocks over base): footings go three under it. */
    static final int SPRING_Y = -CapitalGround.BED;
}
