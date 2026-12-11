package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The Quarry (docs/warded-wood-ruins-plan.md §4): the pit the Dolomite of Highwatch and the wall towers was cut from, one
 * per world. A rounded pit some 29 by 21 blocks, cut down in two benches to a floor eight under the rim, every face worked
 * stone (rough Dolomite, smooth-cut faces, blocks with their wedge holes still in them), a cart ramp up one end out to the
 * low side; rainwater in a pool at the deep end, gravel and chips, squared blocks left lying ready to haul (one split),
 * Half-Cut Stone still in the back face with the rusted tools in front of it. On the rim the broken crane: its mast on a
 * stone base, a stub of jib over the pit with the snapped chain, the rest of the jib fallen on the bench below, the
 * windlass at its foot. By the ramp's head the cutters' shed, down to its dry-stone footing, with a personal chest; the
 * spoil heap across the ramp grassed over. Birches grow on the benches, moss and ferns in the soil pockets, vines down the faces.
 */
final class WardQuarry {
    /** Half length (along the ramp), half width, corner radius; where the benches end (edge distance). */
    static final int A = 14, B = 10, RC = 5;
    static final double BENCH1 = 2.6, BENCH2 = 5.2;
    /** Depth of each tier under the rim: bench 1, bench 2, the floor. */
    static final int D1 = 3, D2 = 6, D3 = 8;
    /** The box the plan covers, in pit coordinates. */
    static final int U0 = -A - 4, U1 = A + 12, V0 = -B - 7, V1 = B + 7;
    static final int NONE = Integer.MIN_VALUE;

    private final WardLandRuins.Mason m;
    private final int x, z;
    private final Direction f, rt;
    private final int nu = U1 - U0 + 1, nv = V1 - V0 + 1;
    /** Natural top per column; cut floor per column (NONE: not cut); tier per column (0 natural, 1-3, 4 ramp). */
    private final int[] top, cut, tier;
    private int g0;
    private final int vr = B - 4; // the ramp's middle line

    private WardQuarry(ServerLevel level, int x, int z, Direction out, long seed) {
        this.m = new WardLandRuins.Mason(level, seed);
        this.x = x;
        this.z = z;
        this.f = out;
        this.rt = out.getClockWise();
        top = new int[nu * nv];
        cut = new int[nu * nv];
        tier = new int[nu * nv];
    }

    static WardLandRuins.Built build(ServerLevel level, int x, int z, Direction out, long seed) {
        WardLandRuins.load(level, x, z, WardLandRuins.QUARRY_R);
        WardQuarry q = new WardQuarry(level, x, z, out, seed);
        q.run();
        return new WardLandRuins.Built(new BlockPos(x, q.g0 - D3 + 1, z), q.m.solid);
    }

    // ---------------------------------------------------------------- geometry

    BlockPos col(int u, int v) {
        return new BlockPos(x + f.getStepX() * u + rt.getStepX() * v, 0, z + f.getStepZ() * u + rt.getStepZ() * v);
    }

    BlockPos at(int u, int y, int v) {
        return col(u, v).atY(y);
    }

    int idx(int u, int v) {
        return u < U0 || u > U1 || v < V0 || v > V1 ? -1 : (v - V0) * nu + (u - U0);
    }

    /** Distance in from the pit's edge (negative outside): a rounded rectangle, its line wavering a little. */
    double edge(int u, int v) {
        double qx = Math.abs(u) - (A - RC), qz = Math.abs(v) - (B - RC);
        double sdf = Math.hypot(Math.max(qx, 0), Math.max(qz, 0)) + Math.min(Math.max(qx, qz), 0) - RC;
        BlockPos c = col(u, v);
        return -sdf + 0.9 * (AshfordTown.noise(seedSalt(), c.getX(), c.getZ(), 4, 7) - 0.5);
    }

    private long seedSalt() {
        return x * 341873128712L + z * 132897987541L;
    }

    /** Height of the ramp's top at u (fractional): from the floor at u = A - 8 up to the ground at u = A + 3. */
    double ramp(int u) {
        int u0 = A - 8, u1 = A + 3;
        double end = top[idx(u1 + 1, vr)];
        return g0 - D3 + (end - (g0 - D3)) * Math.clamp((u - u0) / (double) (u1 - u0 + 1), 0, 1);
    }

    boolean onRamp(int u, int v) {
        return Math.abs(v - vr) <= 1 && u >= A - 8 && u <= A + 3;
    }

    // ---------------------------------------------------------------- the build

    void run() {
        var r = m.r;
        int sum = 0, n = 0;
        for (int u = U0; u <= U1; u++)
            for (int v = V0; v <= V1; v++) {
                top[idx(u, v)] = NONE;
                cut[idx(u, v)] = NONE;
            }
        BlockPos c = m.top(x, z);
        Lindholt.fellTrees(m.level, c.above(), A + 10, 12, 40, r, A + 2);
        for (int u = U0; u <= U1; u++)
            for (int v = V0; v <= V1; v++) {
                BlockPos p = col(u, v);
                BlockPos t = m.top(p.getX(), p.getZ());
                top[idx(u, v)] = m.wet(t) ? NONE : t.getY();
                if (top[idx(u, v)] != NONE && edge(u, v) >= 0) {
                    sum += t.getY();
                    n++;
                }
            }
        g0 = n == 0 ? c.getY() : Math.round((float) sum / n);
        plan();
        dig();
        line();
        pool();
        floors();
        crane();
        stones();
        shed();
        spoil();
        greenery();
        m.settle();
    }

    /** Each column's cut floor and tier; columns lower than their tier, or wet, stay as they are. */
    void plan() {
        for (int u = U0; u <= U1; u++)
            for (int v = V0; v <= V1; v++) {
                int i = idx(u, v);
                if (top[i] == NONE) continue;
                double e = edge(u, v);
                int t = e < 0 ? 0 : e < BENCH1 ? 1 : e < BENCH2 ? 2 : 3;
                int floor = t == 0 ? NONE : g0 - (t == 1 ? D1 : t == 2 ? D2 : D3);
                if (onRamp(u, v)) {
                    int rf = (int) Math.floor(ramp(u));
                    if (floor == NONE || rf > floor) {
                        floor = rf;
                        t = 4;
                    }
                }
                if (floor == NONE || floor >= top[i] && t != 4 || top[i] - floor > 14) continue;
                cut[i] = floor;
                tier[i] = t;
            }
    }

    /** Cuts every planned column down to its floor (or banks the ramp up to it). */
    void dig() {
        for (int u = U0; u <= U1; u++)
            for (int v = V0; v <= V1; v++) {
                int i = idx(u, v);
                if (cut[i] == NONE) continue;
                BlockPos p = col(u, v);
                for (int y = cut[i] + 1; y <= Math.max(top[i], cut[i]) + 6; y++)
                    if (!m.get(p.atY(y)).isAir()) m.set(p.atY(y), Blocks.AIR);
                for (int y = top[i] + 1; y < cut[i]; y++) m.set(p.atY(y), Blocks.GRAVEL); // a ramp over a dip: banked up
            }
    }

    /** Height of a column after the dig: its floor if cut, its natural top if not. */
    int height(int u, int v) {
        int i = idx(u, v);
        if (i < 0) return NONE;
        return cut[i] != NONE ? cut[i] : top[i];
    }

    /** Every face the dig opened is worked stone: no dirt shows in the pit, the rim keeps its turf on top. */
    void line() {
        for (int u = U0; u <= U1; u++)
            for (int v = V0; v <= V1; v++) {
                int i = idx(u, v);
                if (cut[i] == NONE) continue;
                int hc = cut[i];
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    int nu2 = u + (d.getStepX() * f.getStepX() + d.getStepZ() * f.getStepZ());
                    int nv2 = v + (d.getStepX() * rt.getStepX() + d.getStepZ() * rt.getStepZ());
                    BlockPos np = col(nu2, nv2);
                    int hn = idx(nu2, nv2) >= 0 ? height(nu2, nv2) : m.top(np.getX(), np.getZ()).getY();
                    if (hn == NONE || hn <= hc) continue;
                    boolean natural = idx(nu2, nv2) < 0 || cut[idx(nu2, nv2)] == NONE;
                    for (int y = hc + 1; y <= hn; y++) {
                        BlockPos q = np.atY(y);
                        if (y == hn && natural) { // the rim: its turf stays, bare earth grassed
                            if (m.get(q).is(Blocks.DIRT) || m.get(q).is(Blocks.COARSE_DIRT)) m.set(q, Blocks.GRASS_BLOCK);
                            if (!m.get(q).isSolid()) m.set(q, face(y));
                            continue;
                        }
                        if (y == hn) continue; // a bench's own top
                        m.set(q, face(y));
                    }
                    // vines down the face from its top, here and there
                    if (hn - hc >= 2 && m.r.nextInt(9) == 0) {
                        BlockPos a = col(u, v).atY(hn);
                        for (int k = 0; k < 1 + m.r.nextInt(hn - hc); k++) {
                            BlockPos q = a.below(k);
                            if (!m.get(q).isAir() || q.getY() <= hc) break;
                            m.set(q, Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(d), true));
                        }
                    }
                }
            }
    }

    /** A block of worked face: rough Dolomite, smooth-cut faces, now and then a block with its wedge holes. */
    BlockState face(int y) {
        int n = m.r.nextInt(100);
        if (n < 8) return WardLandRuins.HALF_CUT_STONE.get().defaultBlockState();
        if (n < 36 && (y - g0) % 2 == 0 || n < 22) return m.fam("polished_dolomite");
        if (n < 40 && y >= g0 - 2) return Blocks.MOSS_BLOCK.defaultBlockState();
        return m.fam("dolomite");
    }

    /** Rainwater at the deep end: one block deep on clay, in among the floor. */
    void pool() {
        int pu = -A + 8, pv = -1;
        for (int u = pu - 4; u <= pu + 4; u++)
            for (int v = pv - 3; v <= pv + 3; v++) {
                if (Math.pow((u - pu) / 3.4, 2) + Math.pow((v - pv) / 2.4, 2) > 1 + (m.r.nextDouble() - 0.5) * 0.3) continue;
                if (!floor(u, v)) continue;
                boolean held = true;
                for (int du = -1; du <= 1; du++) for (int dv = -1; dv <= 1; dv++) held &= floor(u + du, v + dv);
                if (!held) continue;
                BlockPos p = at(u, cut[idx(u, v)], v);
                m.set(p.below(), Blocks.CLAY);
                m.set(p, Blocks.WATER);
                tier[idx(u, v)] = 5;
            }
        for (int k = 0; k < 2; k++) { // a lily pad or two
            BlockPos p = at(pu + m.r.nextInt(3) - 1, g0 - D3 + 1, pv + m.r.nextInt(3) - 1);
            if (m.get(p.below()).is(Blocks.WATER) && m.get(p).isAir()) m.set(p, Blocks.LILY_PAD);
        }
    }

    /** Whether u,v is the pit's floor (tier 3, not water). */
    boolean floor(int u, int v) {
        int i = idx(u, v);
        return i >= 0 && cut[i] != NONE && tier[i] == 3;
    }

    /** The benches and floor: worked stone gone to gravel, moss and soil pockets; the ramp a gravel track with half steps. */
    void floors() {
        var r = m.r;
        for (int u = U0; u <= U1; u++)
            for (int v = V0; v <= V1; v++) {
                int i = idx(u, v);
                if (cut[i] == NONE || tier[i] == 5) continue;
                BlockPos p = at(u, cut[i], v);
                int n = r.nextInt(100);
                BlockState s;
                if (tier[i] == 4) {
                    s = (n < 50 ? Blocks.GRAVEL : n < 80 ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK).defaultBlockState();
                    m.set(p, s);
                    double h = ramp(u);
                    if (h - Math.floor(h) >= 0.5 && m.open(p.above()))
                        m.set(p.above(), (r.nextBoolean() ? Blocks.COBBLESTONE_SLAB : Blocks.MOSSY_COBBLESTONE_SLAB).defaultBlockState()
                                .setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                    continue;
                }
                if (tier[i] == 3)
                    s = n < 40 ? m.fam("dolomite") : n < 62 ? Blocks.GRAVEL.defaultBlockState() : n < 72 ? m.fam("polished_dolomite")
                            : n < 82 ? Blocks.COARSE_DIRT.defaultBlockState() : n < 92 ? Blocks.MOSS_BLOCK.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
                else
                    s = n < 38 ? m.fam("dolomite") : n < 52 ? m.fam("polished_dolomite") : n < 64 ? Blocks.MOSS_BLOCK.defaultBlockState()
                            : n < 84 ? Blocks.GRASS_BLOCK.defaultBlockState() : n < 92 ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
                m.set(p, s);
                if (s.is(Blocks.GRAVEL)) m.set(p.below(), m.fam("dolomite")); // gravel never hangs over a cave
            }
    }

    /**
     * The crane on the rim at the left side: a stone base, the mast five high, a stub of its jib out over the pit with the
     * snapped chain hanging, the rest of the jib fallen onto the first bench, the windlass at the mast's foot.
     */
    void crane() {
        int mu = -2, mv = -B - 3;
        BlockPos mc = col(mu, mv);
        int g = m.top(mc.getX(), mc.getZ()).getY();
        for (int du = -1; du <= 1; du++)
            for (int dv = -1; dv <= 1; dv++) {
                BlockPos b = at(mu + du, g, mv + dv);
                m.clearOver(b, 3);
                m.founded(b, m.r.nextInt(4) == 0 ? m.fam("mossy_dolomite_bricks") : m.fam(m.r.nextInt(3) == 0 ? "cracked_dolomite_bricks" : "dolomite_bricks"),
                        m.fam("dolomite"));
            }
        BlockState mast = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
        int mh = 5;
        for (int y = 1; y <= mh; y++) m.set(at(mu, g + y, mv), mast);
        m.set(at(mu, g + mh + 1, mv), Blocks.SPRUCE_FENCE.defaultBlockState()); // the snapped top
        BlockState jib = mast.setValue(RotatedPillarBlock.AXIS, rt.getAxis());
        int end = mv;
        for (int k = 1; k <= 4; k++) {
            BlockPos q = at(mu, g + mh, mv + k);
            if (!m.open(q)) break;
            m.set(q, jib);
            end = mv + k;
        }
        for (int k = 1; k <= 3; k++) { // the chain, snapped
            BlockPos q = at(mu, g + mh - k, end);
            if (end == mv || !m.get(q).isAir()) break;
            m.set(q, Blocks.IRON_CHAIN.defaultBlockState());
        }
        // stays to the back and sides, rotten fence posts
        for (int[] s : new int[][] {{0, -2, 2}, {-2, 0, 1}, {2, 0, 1}}) {
            BlockPos b = at(mu + s[0], 0, mv + s[1]);
            BlockPos t = m.top(b.getX(), b.getZ());
            for (int y = 1; y <= s[2]; y++) if (m.open(t.above(y))) m.set(t.above(y), Blocks.SPRUCE_FENCE);
        }
        BlockPos w = at(mu, g + 1, mv + 1);
        if (m.open(w) && m.sturdy(w.below()))
            m.set(w, WardLandRuins.BROKEN_WINDLASS.get().defaultBlockState().setValue(Highwatch.Piece.FACING, rt));
        else m.set(at(mu + 1, g + 1, mv), WardLandRuins.BROKEN_WINDLASS.get().defaultBlockState().setValue(Highwatch.Piece.FACING, rt));
        // the fallen jib on bench 1 below, lying along the pit; a block it dropped beside it
        BlockState lying = mast.setValue(RotatedPillarBlock.AXIS, f.getAxis());
        for (int du = -4; du <= -1; du++) {
            int v = -B + 1, i = idx(mu + du + 1, v);
            if (i < 0 || cut[i] == NONE || tier[i] != 1) continue;
            BlockPos q = at(mu + du + 1, cut[i] + 1, v);
            if (m.open(q) && m.sturdy(q.below())) m.set(q, lying);
        }
        int i = idx(mu + 2, -B + 1);
        if (i >= 0 && cut[i] != NONE && tier[i] == 1) {
            BlockPos q = at(mu + 2, cut[i] + 1, -B + 1);
            if (m.open(q) && m.sturdy(q.below())) m.set(q, WardLandRuins.HALF_CUT_STONE.get());
        }
    }

    /** Squared blocks lying ready on the floor, one split; Half-Cut Stone still in the back face, the tools in front. */
    void stones() {
        var r = m.r;
        int bv = 2;
        for (int k = 0; k < 4; k++) {
            int u = -3 + k;
            if (!floor(u, bv)) continue;
            BlockPos q = at(u, cut[idx(u, bv)] + 1, bv);
            if (!m.open(q)) continue;
            if (k == 3) { // split in two along its bed
                m.set(q, m.fam("polished_dolomite_slab").setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                if (floor(u + 1, bv) && m.open(q.relative(f))) m.set(q.relative(f), m.fam("polished_dolomite_slab").setValue(SlabBlock.TYPE, SlabType.BOTTOM));
            } else m.set(q, k == 1 ? WardLandRuins.HALF_CUT_STONE.get().defaultBlockState() : m.fam("polished_dolomite"));
        }
        // the back face: at the far end of the floor, the blocks behind its first course left half cut
        List<BlockPos> tools = new ArrayList<>();
        for (int v = -3; v <= 3; v++) {
            int u0 = NONE;
            for (int u = -A; u <= 0; u++)
                if (floor(u, v)) {
                    u0 = u;
                    break;
                }
            if (u0 == NONE) continue;
            int fy = cut[idx(u0, v)];
            BlockPos back = at(u0 - 1, fy + 1, v);
            if (!m.get(back).isSolid()) continue;
            m.set(back, WardLandRuins.HALF_CUT_STONE.get());
            if (m.get(back.above()).isSolid() && r.nextBoolean()) m.set(back.above(), WardLandRuins.HALF_CUT_STONE.get());
            if (v % 3 == 0) tools.add(at(u0, fy + 1, v));
        }
        for (int k = 0; k < 3; k++) { // more about the floor and the benches
            int u = r.nextInt(2 * A) - A, v = r.nextInt(2 * B) - B, i = idx(u, v);
            if (i >= 0 && cut[i] != NONE && tier[i] >= 1 && tier[i] <= 3) tools.add(at(u, cut[i] + 1, v));
        }
        for (BlockPos q : tools)
            if (m.open(q) && m.sturdy(q.below()))
                m.set(q, WardLandRuins.RUSTED_QUARRY_TOOLS.get().defaultBlockState().setValue(Highwatch.Piece.FACING, Direction.from2DDataValue(r.nextInt(4))));
        // chips everywhere
        for (int k = 0; k < 40; k++) {
            int u = r.nextInt(2 * A + 1) - A, v = r.nextInt(2 * B + 1) - B, i = idx(u, v);
            if (i < 0 || cut[i] == NONE || tier[i] == 5) continue;
            m.rock(at(u, cut[i] + 1, v), r.nextInt(4) == 0 ? com.mechanical.Mechanical.LOOSE_STONE.get() : m.looseDolomite());
        }
    }

    /** The cutters' shed by the ramp's head, down to its dry-stone footing: a doorway to the ramp, the chest in the back corner. */
    void shed() {
        var r = m.r;
        int su = A + 4, sv = vr - 6; // the shed's middle
        for (int du = -2; du <= 2; du++)
            for (int dv = -2; dv <= 2; dv++) {
                BlockPos c = col(su + du, sv + dv);
                BlockPos t = m.top(c.getX(), c.getZ());
                if (m.wet(t)) continue;
                boolean wall = Math.abs(du) == 2 || Math.abs(dv) == 2;
                m.clearOver(t, 3);
                if (!wall) {
                    if (r.nextInt(3) > 0) m.set(t, r.nextBoolean() ? Blocks.COARSE_DIRT : Blocks.PACKED_MUD);
                    continue;
                }
                if (dv == 2 && du == 0) continue; // the doorway, toward the ramp
                boolean corner = Math.abs(du) == 2 && Math.abs(dv) == 2;
                int h = corner ? 2 : r.nextInt(5) == 0 ? 0 : 1 + (r.nextInt(3) == 0 ? 1 : 0);
                for (int y = 1; y <= h; y++) m.set(t.above(y), y == h && r.nextInt(3) == 0
                        ? (r.nextBoolean() ? Blocks.MOSSY_COBBLESTONE_WALL : Blocks.COBBLESTONE_WALL).defaultBlockState()
                        : (r.nextInt(3) == 0 ? Blocks.MOSSY_COBBLESTONE : r.nextInt(4) == 0 ? Blocks.ANDESITE : Blocks.COBBLESTONE).defaultBlockState());
                if (h == 0) m.rock(t.above(), com.mechanical.Mechanical.LOOSE_STONE.get());
            }
        // a corner post still standing, a roof board fallen in
        BlockPos pc = col(su - 2, sv + 2);
        BlockPos pt = m.top(pc.getX(), pc.getZ());
        for (int y = 1; y <= 3; y++) m.set(pt.above(y), Blocks.STRIPPED_SPRUCE_LOG);
        BlockPos in = m.top(col(su, sv).getX(), col(su, sv).getZ()).above();
        if (m.open(in)) m.set(in, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        // an Ashford Chest: its first look per player rolls chests/ashford plus a Weathered Letter / insignia (WardMemories.stock)
        BlockPos ch = m.top(col(su - 1, sv - 1).getX(), col(su - 1, sv - 1).getZ()).above();
        m.set(ch, Ashford.ASHFORD_CHEST.get().defaultBlockState().setValue(AshfordChest.FACING, rt));
        BlockPos tl = m.top(col(su + 1, sv).getX(), col(su + 1, sv).getZ()).above();
        if (m.open(tl) && m.sturdy(tl.below()))
            m.set(tl, WardLandRuins.RUSTED_QUARRY_TOOLS.get().defaultBlockState().setValue(Highwatch.Piece.FACING, f));
    }

    /** The spoil heap across the ramp: rubble and chips in a long low mound, grassed over, stones showing through. */
    void spoil() {
        var r = m.r;
        int cu = A + 5, cv = vr + 6;
        for (int du = -6; du <= 6; du++)
            for (int dv = -4; dv <= 4; dv++) {
                double d = Math.hypot(du / 6.0, dv / 4.0);
                if (d > 1) continue;
                int u = cu + du, v = cv + dv;
                if (onRamp(u, v) || idx(u, v) >= 0 && cut[idx(u, v)] != NONE) continue;
                BlockPos c = col(u, v);
                BlockPos t = m.top(c.getX(), c.getZ());
                if (m.wet(t)) continue;
                double hh = 3.2 * (1 - d * d) + (r.nextDouble() - 0.5) * 0.8;
                int h = (int) Math.floor(hh);
                m.clearOver(t, 3);
                for (int y = 1; y <= h; y++) {
                    int n = r.nextInt(10);
                    BlockState s = y < h ? (n < 4 ? Blocks.GRAVEL : n < 7 ? Blocks.COBBLESTONE : Blocks.DIRT).defaultBlockState()
                            : n < 6 ? Blocks.GRASS_BLOCK.defaultBlockState() : n < 7 ? Blocks.MOSS_BLOCK.defaultBlockState()
                                    : n < 8 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : m.fam("dolomite");
                    if (y < h && s.is(Blocks.DIRT)) s = Blocks.COARSE_DIRT.defaultBlockState();
                    m.set(t.above(y), s);
                }
                if (h >= 0 && hh - h >= 0.5 && m.open(t.above(h + 1)) && m.sturdy(t.above(h)))
                    m.set(t.above(h + 1), com.mechanical.EarthBlocks.GRASS_SLAB.get().defaultBlockState());
                else if (r.nextInt(4) == 0) m.rock(t.above(h + 1), m.looseDolomite());
            }
    }

    /** Birches rooted in the benches and on the floor, ferns and grass in the soil pockets, moss on the stone. */
    void greenery() {
        var r = m.r;
        int trees = 0;
        for (int k = 0; k < 80 && trees < 3; k++) {
            int u = r.nextInt(2 * A + 1) - A, v = r.nextInt(2 * B + 1) - B, i = idx(u, v);
            if (i < 0 || cut[i] == NONE || tier[i] == 0 || tier[i] >= 4 || onRamp(u, v)) continue;
            if (tier[i] == 3 && trees > 1) continue;
            BlockPos g = at(u, cut[i], v);
            if (!m.open(g.above()) || !m.open(g.above(2))) continue;
            if (m.tree(g, r.nextInt(3) == 0 ? TreeFeatures.OAK : TreeFeatures.BIRCH)) trees++;
        }
        for (int u = U0; u <= U1; u++)
            for (int v = V0; v <= V1; v++) {
                int i = idx(u, v);
                if (cut[i] == NONE || tier[i] == 5) continue;
                BlockPos p = at(u, cut[i], v);
                BlockState s = m.get(p);
                if (!m.open(p.above())) continue;
                int n = r.nextInt(100);
                if (s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.COARSE_DIRT)) {
                    if (n < 30) m.plant(p.above(), Blocks.SHORT_GRASS.defaultBlockState());
                    else if (n < 45) m.plant(p.above(), Blocks.FERN.defaultBlockState());
                    else if (n < 49) m.plant(p.above(), Blocks.LARGE_FERN.defaultBlockState());
                    else if (n < 52) m.plant(p.above(), Blocks.AZURE_BLUET.defaultBlockState());
                } else if (n < 12 && tier[i] != 4) m.moss(p);
            }
    }

}
