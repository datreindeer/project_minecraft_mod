package com.mechanical.village;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.IntBinaryOperator;

import com.mechanical.capital.CapitalBlocks;
import com.mechanical.capital.CapitalBlocks.ArrowLoopBlock;
import com.mechanical.capital.CapitalBlocks.AshlarBlock;
import com.mechanical.capital.CapitalFurniture;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;

/**
 * The outer wall of a town's land (docs/town-lands-plan.md): a curtain at any angle round a polygon, following the land,
 * with round towers on its corners ({@link TownTower}) and gatehouses ({@link TownGate}). Every block is a function of the
 * plan and its position, so {@link #emit} may be asked for any part from any thread; towers and gatehouses are drawn the
 * first time they are needed and kept.
 *
 * A curtain is worked in layers counted from its outer face inward (0 the outermost of the body, -1 the parapet standing
 * out over it), each a four-connected line of blocks whatever the wall's angle. The walk's height runs along the wall
 * in half blocks, level at every tower and gate.
 */
public final class TownWall {
    /** Half the wall's thickness, and the walk over the ground outside. */
    static final double HALF = 2.5;
    static final int WALK = 11;
    /** The walk's steepest rise a block. */
    private static final double RISE = 0.5;

    /** One side of the polygon from a: its direction u, its outward normal n, its length; {@code s0} how far round the wall it begins. */
    record Edge(double ax, double az, double ux, double uz, double nx, double nz, double len, double s0, boolean gate) {
        /** How deep a layer is: 1 square to the compass, more at an angle. */
        double k() {
            return Math.abs(nx) + Math.abs(nz);
        }

        /** How many layers make up so many blocks. */
        int layers(double blocks) {
            return (int) Math.round(blocks / k());
        }

        /** Layers in the body. */
        int body() {
            return layers(2 * HALF);
        }

        double x(double t, double d) {
            return ax + ux * t + nx * d;
        }

        double z(double t, double d) {
            return az + uz * t + nz * d;
        }
    }

    /** Where a column stands by the wall: the nearest edge, how far along it and round the wall, how far out, in which layer. */
    record Place(Edge e, double t, double s, double d, int layer) {}

    /** A stretch between two pilasters, from t0 to t1 along its edge, and what stands there. */
    private record Bay(Edge e, double t0, double t1, boolean hoard, boolean leanTo, boolean wet, int walk, int floor) {
        double mid() {
            return (t0 + t1) / 2;
        }
    }

    /** A pilaster's middle on its edge and its levels: the ground, the set-off half way up. */
    private record Pilaster(Edge e, double t, int ground, int step) {}

    /** A sloping stair up the inner face: its head at {@code s} on the walk at height q, falling toward {@code dir}. */
    record Ramp(double s, int dir, double length, double q) {}

    /** A level the walk keeps to either side of a tower or gate. */
    private static final class Level {
        final double s, flat;
        final boolean gate;
        double y;

        Level(double s, double flat, boolean gate, double y) {
            this.s = s;
            this.flat = flat;
            this.gate = gate;
            this.y = y;
        }
    }

    /**
     * A gate as the town needs it: the windlass to configure (GateWinchBlockEntity: foot, along, width, height, raised =
     * height), the grille's foot at its left end when shut, the middle of the passage and the way out.
     */
    public record Gate(BlockPos winch, BlockPos foot, Direction along, int width, int height, BlockPos middle, Direction out) {}

    /** A tower or gatehouse, drawn: its blocks by column. */
    private static final class Piece {
        final Long2ObjectOpenHashMap<List<Map.Entry<BlockPos, BlockState>>> columns = new Long2ObjectOpenHashMap<>();

        Piece(Medieval m) {
            m.blocks.forEach((p, s) -> columns.computeIfAbsent(key(p.getX(), p.getZ()), k -> new ArrayList<>()).add(Map.entry(p, s)));
        }
    }

    final IntBinaryOperator ground, water;
    final Heraldry arms;
    final long seed;
    private final List<Edge> edges = new ArrayList<>();
    private final List<TownTower> towers = new ArrayList<>();
    private final List<TownGate> gates = new ArrayList<>();
    private final List<Bay> bays = new ArrayList<>();
    private final List<Pilaster> pilasters = new ArrayList<>();
    private final List<Ramp> ramps = new ArrayList<>();
    private final Map<Object, Piece> pieces = new ConcurrentHashMap<>();
    /** Single columns with something of their own: an arrow loop, a lantern. */
    private final Long2ObjectOpenHashMap<String> spots = new Long2ObjectOpenHashMap<>();
    private final List<Medieval.Post> posts = new ArrayList<>();
    private final List<BlockPos> banners = new ArrayList<>();
    private final double total;
    /** The walk's height, a block apart round the wall. */
    private final double[] walk;

    public TownWall(double[][] corners, boolean[] tower, int[] gateEdges, IntBinaryOperator ground, IntBinaryOperator water, Heraldry arms, long seed) {
        this(corners, tower, gateEdges, ground, water, arms, seed, Medieval.Style.TEMPERATE);
    }

    /** The climate it is built for: the desert's has square towers of sandstone, the savanna's mud brick under thatch. */
    final Medieval.Style style;

    public TownWall(double[][] corners, boolean[] tower, int[] gateEdges, IntBinaryOperator ground, IntBinaryOperator water, Heraldry arms, long seed, Medieval.Style style) {
        this.style = style;
        this.ground = ground;
        this.water = water;
        this.arms = arms;
        this.seed = seed;
        int n = corners.length;
        double s = 0;
        for (int i = 0; i < n; i++) {
            double[] a = corners[i], b = corners[(i + 1) % n];
            double len = Math.hypot(b[0] - a[0], b[1] - a[1]), ux = (b[0] - a[0]) / len, uz = (b[1] - a[1]) / len;
            int at = i;
            edges.add(new Edge(a[0], a[1], ux, uz, uz, -ux, len, s, java.util.Arrays.stream(gateEdges).anyMatch(g -> g == at)));
            s += len;
        }
        total = s;
        walk = new double[(int) Math.ceil(total)];
        List<Level> levels = survey(tower);
        for (int i = 0; i < n; i++) {
            Edge e = edges.get(i);
            if (tower[i]) towers.add(new TownTower(this, (int) Math.round(walk(e.s0)), edges.get((i + n - 1) % n), e, towers.size()));
            if (e.gate) gates.add(new TownGate(this, e, (int) Math.round(walk(e.s0 + e.len / 2)) - WALK));
        }
        ramps(levels);
        for (int i = 0; i < n; i++) if (!edges.get(i).gate) bays(edges.get(i), tower[i], tower[(i + 1) % n]);
        for (TownGate g : gates) g.mark(posts, banners);
        for (TownTower t : towers) t.mark(banners);
        patrols();
    }

    // ---------------------------------------------------------------- the plan

    /** The walk's heights: the land outside smoothed, {@link #WALK} over it, level at the towers and gates, nowhere steeper than RISE. */
    private List<Level> survey(boolean[] tower) {
        int n = walk.length;
        double[] land = new double[n];
        for (int i = 0, e = 0; i < n; i++) {
            double s = i * total / n;
            while (e + 1 < edges.size() && edges.get(e + 1).s0 <= s) e++;
            Edge g = edges.get(e);
            land[i] = level(round(g.x(s - g.s0, HALF + 2)), round(g.z(s - g.s0, HALF + 2)));
        }
        for (int i = 0; i < n; i++) {
            double sum = 0;
            for (int j = -6; j <= 6; j++) sum += land[Math.floorMod(i + j, n)];
            walk[i] = sum / 13 + WALK;
        }
        for (int i = 0; i < 2 * n; i++) walk[(i + 1) % n] = Math.max(walk[(i + 1) % n], walk[i % n] - 0.4);
        for (int i = 2 * n; i > 0; i--) walk[(i - 1) % n] = Math.max(walk[(i - 1) % n], walk[i % n] - 0.4);
        List<Level> levels = new ArrayList<>();
        for (int i = 0; i < edges.size(); i++) {
            Edge e = edges.get(i);
            if (tower[i]) levels.add(new Level(e.s0, 8, false, Math.round(walk(e.s0))));
            double m = e.s0 + e.len / 2;
            if (e.gate) levels.add(new Level(m, e.len / 2 + 1, true, level(round(e.x(e.len / 2, 0)), round(e.z(e.len / 2, 0))) + WALK));
        }
        int c = levels.size();
        for (int pass = 0; pass < 2 * c; pass++) // neighbours too far apart in height for the way between them: the gate stands, the tower gives way
            for (int i = 0; i < c; i++) {
                Level a = levels.get(i), b = levels.get((i + 1) % c);
                double reach = Math.floor(Math.max(0, RISE * (apart(a.s, b.s) - a.flat - b.flat)));
                if (Math.abs(a.y - b.y) <= reach) continue;
                Level low = a.y < b.y ? a : b, high = low == a ? b : a;
                if (low.gate) high.y = low.y + reach;
                else low.y = high.y - reach;
            }
        for (int i = 0; i < n; i++)
            for (Level l : levels) {
                double off = RISE * Math.max(0, apart(i * total / n, l.s) - l.flat);
                walk[i] = Math.clamp(walk[i], l.y - off, l.y + off);
            }
        return levels;
    }

    private double apart(double a, double b) {
        return Math.abs(way(a, b));
    }

    /** From a round the wall to b, the short way: less than 0 backwards. */
    private double way(double a, double b) {
        double d = ((b - a) % total + total) % total;
        return d > total / 2 ? d - total : d;
    }

    /** The walk's height s round the wall. */
    private double walk(double s) {
        double i = ((s % total + total) % total) / total * walk.length;
        int a = (int) i % walk.length;
        return walk[a] + (walk[(a + 1) % walk.length] - walk[a]) * (i - Math.floor(i));
    }

    /** The walk in half blocks: what one stands on at s is this many halves up. */
    private int halves(double s) {
        return (int) Math.floor(2 * walk(s) + 1e-6);
    }

    /** The ground, or the water over it. */
    private int level(int x, int z) {
        int w = water.applyAsInt(x, z);
        return w == Integer.MIN_VALUE ? ground.applyAsInt(x, z) : w;
    }

    private boolean wet(double x, double z) {
        return water.applyAsInt(round(x), round(z)) != Integer.MIN_VALUE;
    }

    /** Stairs up the inner face by each gate and every second tower, falling away to the side where they meet the land sooner. */
    private void ramps(List<Level> levels) {
        int count = 0;
        for (int i = 0; i < levels.size(); i++) {
            Level l = levels.get(i);
            if (!l.gate && count++ % 2 != 0) continue;
            Ramp best = null;
            for (int dir : new int[] {1, -1}) {
                double s = l.s + dir * (l.gate ? 16 : 10), q = walk(s + 1.5 * dir);
                double room = apart(l.s, levels.get(Math.floorMod(i + dir, levels.size())).s) - 10 - Math.abs(s - l.s);
                for (double far = 4; far < room; far++) {
                    Edge e = edge(s + dir * far);
                    double t = ((s + dir * far) % total + total) % total - e.s0, d = -HALF - 1.5;
                    if (wet(e.x(t, d), e.z(t, d))) break;
                    if (q - RISE * (far - 1.5) > ground.applyAsInt(round(e.x(t, d)), round(e.z(t, d)))) continue;
                    if (best == null || far < best.length) best = new Ramp(s, dir, far + 1, q);
                    break;
                }
            }
            if (best != null) ramps.add(best);
        }
    }

    private Edge edge(double s) {
        double at = (s % total + total) % total;
        Edge found = edges.get(0);
        for (Edge e : edges) if (e.s0 <= at) found = e;
        return found;
    }

    /** An edge's pilasters about every sixteen blocks and the bays between them, some with a timber hoarding or a lean-to. */
    private void bays(Edge e, boolean towerA, boolean towerB) {
        int n = Math.max(1, (int) Math.round(e.len / 16));
        double step = e.len / n;
        for (int j = towerA ? 1 : 0; j < n; j++) {
            double t = j * step;
            if (wet(e.x(t - 2, HALF), e.z(t - 2, HALF)) || wet(e.x(t + 2, HALF), e.z(t + 2, HALF)) || wet(e.x(t, HALF), e.z(t, HALF))) continue;
            int g = ground.applyAsInt(round(e.x(t, HALF + 1)), round(e.z(t, HALF + 1)));
            pilasters.add(new Pilaster(e, t, g, g + (int) ((walk(e.s0 + t) - g) * 0.55)));
        }
        for (int j = 0; j < n; j++) {
            double t0 = j * step, t1 = t0 + step, mid = (t0 + t1) / 2, s = e.s0 + mid;
            boolean wet = false;
            for (double t = t0; t <= t1; t++) wet |= wet(e.x(t, 0), e.z(t, 0));
            double lo = 1e9, hi = -1e9;
            int in0 = Integer.MAX_VALUE, in1 = Integer.MIN_VALUE;
            for (int i = -6; i <= 6; i++) {
                lo = Math.min(lo, walk(s + i));
                hi = Math.max(hi, walk(s + i));
                for (int d = 1; d <= 4; d += 3) {
                    int g = ground.applyAsInt(round(e.x(mid + i, -HALF - d)), round(e.z(mid + i, -HALF - d)));
                    in0 = Math.min(in0, g);
                    in1 = Math.max(in1, g);
                }
            }
            boolean end = j == 0 && towerA || j == n - 1 && towerB, ramp = ramps.stream().anyMatch(r -> {
                double w = way(r.s, s) * r.dir;
                return w > -9 && w < r.length + 9;
            });
            boolean hoard = !end && hi - lo < 1.6 && noise((int) s, 71, n) < 0.5, lean = !wet && !ramp && !end && in1 - in0 <= 1 && noise((int) s, 72, n) < 0.45;
            bays.add(new Bay(e, t0, t1, hoard, lean, wet, (int) Math.ceil(hi - 1e-6), in1));
            for (int side = -1; side <= 1 && !wet; side += 2) spot(e, mid + side * step / 4, 0, "loop");
            if (j > 0) spot(e, t0, e.body() - 1, "lantern");
        }
    }

    /** Marks the column of the given layer nearest to t along the edge; a loop's must be open on the side it faces. */
    private BlockPos spot(Edge e, double t, int layer, String what) {
        Direction out = cardinal(e.nx, e.nz);
        double d = HALF - (layer + 0.5) * e.k(), best = 1e9;
        int cx = round(e.x(t, d)), cz = round(e.z(t, d));
        BlockPos found = null;
        for (int x = cx - 2; x <= cx + 2; x++)
            for (int z = cz - 2; z <= cz + 2; z++) {
                Place p = place(x, z);
                if (p.e != e || p.layer != layer || what.equals("loop") && place(x + out.getStepX(), z + out.getStepZ()).layer >= layer) continue;
                double off = Math.abs(p.t - t);
                if (off < best) {
                    best = off;
                    found = new BlockPos(x, 0, z);
                }
            }
        if (found != null && !what.isEmpty()) spots.put(key(found.getX(), found.getZ()), what);
        return found;
    }

    /** Guards on the walk, about every forty blocks, looking out. */
    private void patrols() {
        int n = (int) Math.round(total / 40);
        for (int i = 0; i < n; i++) {
            double s = (i + 0.5) * total / n;
            Edge e = edge(s);
            double x = e.x(s - e.s0, 0), z = e.z(s - e.s0, 0);
            if (gates.stream().anyMatch(g -> g.core(round(x), round(z))) || towers.stream().anyMatch(t -> t.off(x, z) < 8)) continue;
            BlockPos p = spot(e, s - e.s0, 1, "");
            if (p != null) posts.add(new Medieval.Post("guard_wall", p.atY((halves(place(p.getX(), p.getZ()).s) + 1) / 2), cardinal(e.nx, e.nz)));
        }
    }

    // ---------------------------------------------------------------- what the town asks

    /** Signed distance to the polygon's line, positive outside. */
    public double past(double x, double z) {
        double best = Double.MAX_VALUE;
        boolean in = false;
        for (Edge e : edges) {
            double dx = x - e.ax, dz = z - e.az, t = Math.clamp(dx * e.ux + dz * e.uz, 0, e.len);
            best = Math.min(best, Math.hypot(dx - e.ux * t, dz - e.uz * t));
            double bz = e.az + e.uz * e.len;
            if (e.az > z != bz > z && x < e.ax + e.ux * (z - e.az) / e.uz) in = !in;
        }
        return in ? -best : best;
    }

    private Place place(int x, int z) {
        double best = Double.MAX_VALUE, at = 0;
        Edge edge = null;
        for (Edge e : edges) {
            double dx = x - e.ax, dz = z - e.az, t = Math.clamp(dx * e.ux + dz * e.uz, 0, e.len), ox = dx - e.ux * t, oz = dz - e.uz * t, off = ox * ox + oz * oz;
            if (off < best) {
                best = off;
                edge = e;
                at = t;
            }
        }
        double side = (x - edge.ax) * edge.nx + (z - edge.az) * edge.nz, d = side >= 0 ? Math.sqrt(best) : -Math.sqrt(best);
        return new Place(edge, at, edge.s0 + at, d, (int) Math.floor((HALF - d) / edge.k() + 1e-6));
    }

    /** Whether any block of the wall, a tower or a gatehouse may stand in this column. */
    public boolean near(int x, int z) {
        double d = past(x, z);
        if (d <= HALF + 5 && d >= -HALF - 8) return true;
        if (Math.abs(d) > 16) return false;
        for (TownTower t : towers) if (t.off(x, z) <= TownTower.REACH) return true;
        for (TownGate g : gates) if (g.reaches(x, z)) return true;
        return false;
    }

    public List<Medieval.Post> posts() {
        return posts;
    }

    /** Where the town's banners stand: to be dressed in its arms once placed (Heraldry.banner). */
    public List<BlockPos> banners() {
        return banners;
    }

    public List<Gate> gates() {
        return gates.stream().map(TownGate::gate).toList();
    }

    /** The ground at the foot of every way up the wall from inside (the sloping stairs, the towers' doors), for whoever lays paths there. */
    public List<BlockPos> stairFeet() {
        List<BlockPos> feet = new ArrayList<>();
        for (Ramp r : ramps) {
            double s = r.s + r.dir * (r.length + 1), d = -HALF - 1;
            Edge e = edge(s);
            double t = (s % total + total) % total - e.s0;
            int x = round(e.x(t, d)), z = round(e.z(t, d));
            feet.add(new BlockPos(x, ground.applyAsInt(x, z), z));
        }
        for (TownTower t : towers) feet.add(t.doorstep());
        return feet;
    }

    /** The middle of every tower at its top floor. */
    List<BlockPos> towerTops() {
        return towers.stream().map(TownTower::summit).toList();
    }

    /** All blocks of the wall in columns x0..x1, z0..z1, air where it must be open. */
    public void emit(int x0, int z0, int x1, int z1, BiConsumer<BlockPos, BlockState> put) {
        Cells c = new Cells();
        for (int x = x0 - 1; x <= x1 + 1; x++) // a column more each way, for the blocks that join their neighbours
            for (int z = z0 - 1; z <= z1 + 1; z++) if (near(x, z)) column(x, z, c);
        for (var e : c.blocks.long2ObjectEntrySet()) {
            BlockPos p = BlockPos.of(e.getLongKey());
            if (p.getX() < x0 || p.getX() > x1 || p.getZ() < z0 || p.getZ() > z1) continue;
            put.accept(p, TownStyle.apply(style, c.joined(p, e.getValue())));
        }
    }

    // ---------------------------------------------------------------- the blocks

    /** The blocks being worked out, and how those that take their shape from their neighbours take it. */
    private static final class Cells {
        final Long2ObjectLinkedOpenHashMap<BlockState> blocks = new Long2ObjectLinkedOpenHashMap<>();

        void set(int x, int y, int z, BlockState s) {
            BlockPos p = new BlockPos(x, y, z);
            blocks.put(p.asLong(), s.getBlock() instanceof AshlarBlock ? AshlarBlock.at(s, p) : s);
        }

        BlockState get(BlockPos p) {
            BlockState s = blocks.get(p.asLong());
            return s == null ? AIR : s;
        }

        BlockState joined(BlockPos p, BlockState s) {
            Block b = s.getBlock();
            if (b instanceof StairBlock) return s.setValue(StairBlock.SHAPE, shape(p, s));
            if (b instanceof ArrowLoopBlock) {
                boolean below = get(p.below()).is(b), above = get(p.above()).is(b);
                return s.setValue(ArrowLoopBlock.PART, below && above ? CapitalBlocks.LoopPart.MIDDLE : below ? CapitalBlocks.LoopPart.TOP
                        : above ? CapitalBlocks.LoopPart.BOTTOM : CapitalBlocks.LoopPart.SINGLE);
            }
            if (b instanceof CrossCollisionBlock)
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockState o = get(p.relative(d));
                    s = s.setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(d), o.getBlock() instanceof CrossCollisionBlock || o.isSolidRender());
                }
            return s;
        }

        /** As StairBlock works out its shape. */
        private StairsShape shape(BlockPos p, BlockState s) {
            Direction f = s.getValue(StairBlock.FACING);
            for (boolean outer : new boolean[] {true, false}) {
                BlockState o = get(p.relative(outer ? f : f.getOpposite()));
                if (!(o.getBlock() instanceof StairBlock) || o.getValue(StairBlock.HALF) != s.getValue(StairBlock.HALF)) continue;
                Direction d = o.getValue(StairBlock.FACING);
                if (d.getAxis() == f.getAxis()) continue;
                BlockState side = get(p.relative(outer ? d.getOpposite() : d));
                if (side.getBlock() instanceof StairBlock && side.getValue(StairBlock.FACING) == f && side.getValue(StairBlock.HALF) == s.getValue(StairBlock.HALF)) continue;
                boolean left = d == f.getCounterClockWise();
                return outer ? left ? StairsShape.OUTER_LEFT : StairsShape.OUTER_RIGHT : left ? StairsShape.INNER_LEFT : StairsShape.INNER_RIGHT;
            }
            return StairsShape.STRAIGHT;
        }
    }

    static final BlockState AIR = Blocks.AIR.defaultBlockState();

    static int round(double v) {
        return (int) Math.floor(v + 0.5);
    }

    private static long key(int x, int z) {
        return (long) x << 32 ^ z & 0xffffffffL;
    }

    static Direction cardinal(double x, double z) {
        return Math.abs(x) > Math.abs(z) ? x > 0 ? Direction.EAST : Direction.WEST : z > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    static BlockState stair(Block b, Direction facing, boolean top) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    static BlockState slab(Block b, boolean top) {
        return b.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }

    static BlockState coping() {
        return CapitalBlocks.COPING.get().defaultBlockState();
    }

    static BlockState copingSlab() {
        return slab(CapitalBlocks.COPING_SLAB.get(), false);
    }

    static BlockState copingStair(Direction facing, boolean top) {
        return stair(CapitalBlocks.COPING_STAIRS.get(), facing, top);
    }

    static BlockState corbel(Direction out) {
        return CapitalBlocks.CORBEL.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, out);
    }

    static BlockState loop(Direction out) {
        return CapitalBlocks.ARROW_LOOP.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, out);
    }

    /** 0..1, by position and the wall's seed. */
    double noise(int x, int y, int z) {
        long h = (x * 341873128712L ^ y * 132897987541L ^ z * 42317861L ^ seed) * 0x9E3779B97F4A7C15L;
        h = (h ^ h >>> 32) * 0xBF58476D1CE4E5B9L;
        return (h >>> 44) / (double) (1 << 20);
    }

    /** {@link #noise} run smooth over cells of the given size. */
    private double smooth(double x, double y, double z, double size) {
        double a = x / size, b = y / size, c = z / size, out = 0;
        int i = (int) Math.floor(a), j = (int) Math.floor(b), k = (int) Math.floor(c);
        for (int n = 0; n < 8; n++) {
            int dx = n & 1, dy = n >> 1 & 1, dz = n >> 2;
            out += noise(i + dx, j + dy, k + dz) * Math.abs(1 - dx - (a - i)) * Math.abs(1 - dy - (b - j)) * Math.abs(1 - dz - (c - k));
        }
        return out;
    }

    /** The wall's masonry: weathered, with cleaner patches where it was mended, mossy toward the ground at {@code g}. */
    BlockState stone(int x, int y, int z, int g) {
        boolean moss = y < g || y < g + 7 && y < g + 0.5 + 8 * smooth(x, 0, z, 5) * smooth(x, y, z, 2.5);
        return (moss ? CapitalBlocks.ASHLAR_MOSSY : smooth(x, y, z, 6) > 0.6 ? CapitalBlocks.ASHLAR : CapitalBlocks.ASHLAR_WEATHERED).get().defaultBlockState();
    }

    /** What the walk is paved with. */
    BlockState paving(int x, int y, int z) {
        double n = noise(x, y, z);
        return n < 0.5 ? coping() : (n < 0.75 ? Blocks.STONE_BRICKS : n < 0.87 ? Blocks.CRACKED_STONE_BRICKS : n < 0.95 ? Blocks.ANDESITE : Blocks.COBBLESTONE).defaultBlockState();
    }

    private void column(int x, int z, Cells c) {
        TownTower tower = null;
        TownGate gate = null;
        for (TownTower t : towers) if (t.off(x, z) <= TownTower.REACH) tower = t;
        for (TownGate g : gates) if (g.reaches(x, z)) gate = g;
        if ((tower == null || tower.off(x, z) > TownTower.RADIUS) && (gate == null || !gate.core(x, z))) curtain(x, z, place(x, z), c);
        if (tower != null) copy(pieces.computeIfAbsent(tower, t -> new Piece(((TownTower) t).draw())), x, z, c);
        if (gate != null) copy(pieces.computeIfAbsent(gate, g -> new Piece(((TownGate) g).draw())), x, z, c);
    }

    private static void copy(Piece piece, int x, int z, Cells c) {
        var list = piece.columns.get(key(x, z));
        if (list != null) for (var b : list) c.set(b.getKey().getX(), b.getKey().getY(), b.getKey().getZ(), b.getValue());
    }

    /** Whether the curtain or its parapet takes the column: a tower's foot and ledges leave it to them. */
    boolean inCurtain(int x, int z) {
        Place p = place(x, z);
        return p.layer >= -1 && p.layer < p.e.body();
    }

    /** Which way a ledge stair at p faces, rising toward higher layers ({@code in}) or lower: across the line where it runs slanted. */
    private Direction ledge(int x, int z, Place p, boolean in) {
        double ix = in ? -p.e.nx : p.e.nx, iz = in ? -p.e.nz : p.e.nz;
        Direction main = cardinal(ix, iz), other = Math.abs(ix) > Math.abs(iz) ? iz > 0 ? Direction.SOUTH : Direction.NORTH : ix > 0 ? Direction.EAST : Direction.WEST;
        int there = place(x + main.getStepX(), z + main.getStepZ()).layer;
        return (in ? there > p.layer : there < p.layer) ? main : other;
    }

    private void curtain(int x, int z, Place p, Cells c) {
        Edge e = p.e;
        int body = e.body(), layer = p.layer;
        if (layer < -4 || layer > body + 6) return;
        int w = water.applyAsInt(x, z), g = w == Integer.MIN_VALUE ? ground.applyAsInt(x, z) : w;
        boolean wet = w != Integer.MIN_VALUE;
        Bay bay = null;
        for (Bay b : bays) if (b.e == e && p.t >= b.t0 && p.t <= b.t1) bay = b;
        Pilaster pil = null;
        for (Pilaster q : pilasters) if (Math.abs(way(q.e.s0 + q.t, p.s)) <= 1.6) pil = q;
        int h = halves(p.s), top = h >> 1;
        boolean half = (h & 1) == 1, hoard = bay != null && bay.hoard && Math.abs(p.t - bay.mid()) <= 5.6;
        Direction out = cardinal(e.nx, e.nz);
        if (layer >= 0 && layer < body) {
            int from = g - 4;
            if (wet) {
                from = arch(x, z, e, w);
                for (int y = w; y < from; y++) c.set(x, y, z, AIR);
                if (layer == body / 2)
                    for (int y = w - 3; y < from; y++) c.set(x, y, z, Blocks.IRON_BARS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, y < w));
            } else if (bay != null && !bay.wet && layer >= body - e.layers(2)) {
                int head = niche(p, bay, g, top);
                for (int y = g - 4; y < g && head > g; y++) c.set(x, y, z, stone(x, y, z, g));
                for (int y = g; y < head; y++) c.set(x, y, z, AIR);
                if (head > g) from = head;
            }
            for (int y = from; y < top - 1; y++) c.set(x, y, z, y == from && from > g ? coping() : stone(x, y, z, g));
            c.set(x, top - 1, z, layer == 0 || layer == body - 1 ? stone(x, top - 1, z, g) : paving(x, top - 1, z));
            for (int y = top; y < top + 3; y++) c.set(x, y, z, AIR);
            if (half) c.set(x, top, z, copingSlab());
            String spot = spots.get(key(x, z));
            if (layer == 0 && "loop".equals(spot) && top - 7 > g + 2) for (int y = top - 7; y < top - 4; y++) c.set(x, y, z, loop(out));
            if (layer == body - 1 && !landing(p)) { // the low parapet on the town side
                c.set(x, top, z, coping());
                if (half) c.set(x, top + 1, z, copingSlab());
                if ("lantern".equals(spot)) c.set(x, top + (half ? 2 : 1), z, (half ? Blocks.AIR : Blocks.LANTERN).defaultBlockState());
            }
        } else if (layer < 0) {
            if (!wet) foot(x, z, p, pil, g, c);
            if (pil != null && layer == -2) {
                for (int y = g - 4; y < pil.step; y++) c.set(x, y, z, stone(x, y, z, g));
                c.set(x, pil.step, z, copingStair(ledge(x, z, p, true), false));
            }
            if (layer == -1) {
                if (pil != null) for (int y = g - 4; y < top; y++) c.set(x, y, z, stone(x, y, z, g));
                else c.set(x, top - 1, z, corbel(out));
                parapet(x, z, p, top, g, hoard, bay, c);
                if (pil == null && !wet) ivy(x, z, p, g + 3, top - 1, c);
            }
        } else {
            Ramp r = ramp(p);
            if (r != null && layer < body + 2) slope(x, z, p, r, g, c);
            else if (bay != null && bay.leanTo && Math.abs(p.t - bay.mid()) <= 6) leanTo(x, z, p, bay, g, c);
            else if (pil != null && layer < body + 2 && !wet && !foot(p)) { // a buttress on the town side
                int up = layer == body ? top - 2 : pil.ground + (top - pil.ground) / 2;
                for (int y = g - 4; y < up; y++) c.set(x, y, z, stone(x, y, z, g));
                c.set(x, up, z, copingStair(ledge(x, z, p, false), false));
            } else if (layer == body && !wet && bay != null && niche(p, bay, g, top) < g) ivy(x, z, p, g, top, c);
        }
        if (hoard) hoarding(x, z, p, bay, c);
        if (layer == -1 || layer == body) water(x, z, e, w, top, c);
    }

    /** Over the brook: the arch's ring standing out from the wall's faces, and the piers it springs from on the banks. */
    private void water(int x, int z, Edge e, int w, int top, Cells c) {
        if (w != Integer.MIN_VALUE) {
            int head = arch(x, z, e, w);
            for (int y = head; y < head + 2; y++) c.set(x, y, z, coping());
            return;
        }
        int bank = Integer.MIN_VALUE;
        for (int i = -3; i <= 3; i++) bank = Math.max(bank, water.applyAsInt(round(x + e.ux * i), round(z + e.uz * i)));
        if (bank == Integer.MIN_VALUE) return;
        for (int y = bank - 5; y < top - 2; y++) c.set(x, y, z, stone(x, y, z, bank));
        c.set(x, top - 2, z, copingStair(ledge(x, z, place(x, z), place(x, z).layer < 0), false));
    }

    /** The battered foot: a course weathered with a stair at the parapet's line, one more on the ground before it, round the pilasters too. */
    private void foot(int x, int z, Place p, Pilaster pil, int g, Cells c) {
        int out = -1 - p.layer - (pil == null ? 0 : 2);
        if (out < 0 || out > 1) return;
        double back = p.d - HALF - 0.5;
        int top = ground.applyAsInt(round(x - p.e.nx * back), round(z - p.e.nz * back)) + (pil == null ? 2 - 2 * out : 0);
        if (top < g || pil != null && out > 0) return;
        for (int y = g - 4; y < top; y++) c.set(x, y, z, stone(x, y, z, g));
        c.set(x, top, z, copingStair(ledge(x, z, p, true), false));
    }

    /** Ivy on some stretches of the face behind x, z, from y0 up to below y1, climbing to a ragged height. */
    private void ivy(int x, int z, Place p, int y0, int y1, Cells c) {
        double much = (smooth(x, 40, z, 9) - 0.52) * 4;
        if (much <= 0) return;
        boolean inner = p.layer > 0;
        Direction wall = ledge(x, z, p, !inner);
        int l = place(x + wall.getStepX(), z + wall.getStepZ()).layer;
        if (inner ? l >= p.layer : l <= p.layer) return;
        for (int y = y0; y < Math.min(y1, y0 + (int) ((y1 - y0) * much * (0.4 + noise(x, 41, z)))); y++)
            c.set(x, y, z, Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.getPropertyForFace(wall), true));
    }

    /** The first y over the water under the wall's arch: by how far the banks lie off either way along the wall. */
    private int arch(int x, int z, Edge e, int w) {
        int a = 1, b = 1;
        while (a < 16 && wet(x + e.ux * a, z + e.uz * a)) a++;
        while (b < 16 && wet(x - e.ux * b, z - e.uz * b)) b++;
        double half = (a + b) / 2.0, off = Math.abs(a - b) / 2.0;
        return w + Math.max(1, (int) Math.round(Math.min(half * 0.9, 4.4) * Math.sqrt(1 - off * off / (half - 0.5) / (half - 0.5))));
    }

    /** The head of the blind arches in the town side, two to a bay (below g: no arch here). */
    private int niche(Place p, Bay bay, int g, int top) {
        if (bay.leanTo || ramp(p) != null) return g - 1;
        double w = (bay.t1 - bay.t0) / 4, off = Math.abs(Math.abs(p.t - bay.mid()) - w);
        return off > 2.6 ? g - 1 : Math.max(g - 1, top - 3 - (off > 2.1 ? 3 : off > 1.1 ? 1 : 0));
    }

    /** The parapet on its corbels: merlons three long under coping, two between them, each laid level. */
    private void parapet(int x, int z, Place p, int top, int g, boolean hoard, Bay bay, Cells c) {
        double step = p.e.len / Math.max(1, Math.round(p.e.len / 5)), at = p.t / step, s = p.e.s0 + Math.floor(at) * step;
        int base = hoard ? bay.walk : (int) Math.ceil(Math.max(Math.max(walk(s), walk(s + step / 2)), walk(s + step)) - 1e-6);
        for (int y = top; y < base; y++) c.set(x, y, z, stone(x, y, z, g));
        double in = (at - Math.floor(at)) * 5;
        if (in >= 1 && in < 4 && !hoard) {
            c.set(x, base, z, stone(x, base, z, g));
            c.set(x, base + 1, z, stone(x, base + 1, z, g));
            c.set(x, base + 2, z, copingSlab());
        } else c.set(x, base, z, coping());
    }

    // ---------------------------------------------------------------- what stands against it

    /** A timber hoarding over the walk: a boarded front hung out before the parapet on brackets, a shingled roof across on posts. */
    private void hoarding(int x, int z, Place p, Bay bay, Cells c) {
        int body = p.e.body(), layer = p.layer, rise = Math.min(layer + 3, body - layer), roof = bay.walk + 3 + rise;
        if (rise < 0) return;
        BlockState post = CapitalBlocks.BEAM.get().defaultBlockState();
        double off = Math.abs(p.t - bay.mid());
        boolean within = off <= 5.1, frame = within && Math.abs(off % 3.4 - 1.7) > 1.2;
        if (layer == -2 && within) {
            c.set(x, bay.walk - 1, z, stair(Blocks.DARK_OAK_STAIRS, ledge(x, z, p, true), true));
            for (int y = bay.walk; y < roof; y++) c.set(x, y, z, frame ? post : y == bay.walk + 2 ? AIR : Blocks.SPRUCE_PLANKS.defaultBlockState());
        } else if ((layer == -1 || layer == body - 1) && frame) for (int y = bay.walk + (layer < 0 ? 1 : 0); y < roof; y++) c.set(x, y, z, post);
        boolean up = layer + 3 < body - layer, ridge = layer + 3 == body - layer || up && layer + 4 > body - layer - 1;
        c.set(x, roof, z, ridge ? CapitalBlocks.MARKET_SHINGLE.get().defaultBlockState()
                : stair(within ? CapitalBlocks.MARKET_SHINGLE_STAIRS.get() : Blocks.DARK_OAK_STAIRS, ledge(x, z, p, up), false));
        if (ridge) c.set(x, roof + 1, z, slab(CapitalBlocks.MARKET_SHINGLE_SLAB.get(), false));
    }

    /** A lean-to on the town side, open in front: hay, stores and firewood for the garrison under a shingled roof. */
    private void leanTo(int x, int z, Place p, Bay bay, int g, Cells c) {
        int depth = p.e.layers(4), i = p.layer - p.e.body(), h = 2 * bay.floor + 9 - round(i * p.e.k());
        if (i > depth) return;
        double off = Math.abs(p.t - bay.mid());
        c.set(x, h >> 1, z, slab(CapitalBlocks.MARKET_SHINGLE_SLAB.get(), (h & 1) == 1));
        if (off > 5.4) return;
        if (i == depth - 1 && Math.abs(off % 4.6 - 2.3) > 1.8) {
            for (int y = g; y < h >> 1; y++) c.set(x, y, z, y == g ? coping() : CapitalBlocks.BEAM.get().defaultBlockState());
            return;
        }
        if (i > 1 || i == 1 && noise(x, 81, z) < 0.6) return;
        String[] goods = {"hay", "crate", "keg", "street_woodpile", "sacks", "hay", "archery_straw_bale", "street_barrels"};
        c.set(x, g, z, CapitalFurniture.of(goods[(int) (noise(x, 82, z) * goods.length)], cardinal(-p.e.nx, -p.e.nz), 0));
    }

    private Ramp ramp(Place p) {
        for (Ramp r : ramps) {
            double w = way(r.s, p.s) * r.dir;
            if (w >= -1.5 && w < r.length) return r;
        }
        return null;
    }

    /** Whether a sloping stair or the open ground before it lies here. */
    private boolean foot(Place p) {
        for (Ramp r : ramps) {
            double w = way(r.s, p.s) * r.dir;
            if (w >= -2 && w < r.length + 4) return true;
        }
        return false;
    }

    /** Whether the walk's low parapet stands open here onto a stair's head. */
    private boolean landing(Place p) {
        Ramp r = ramp(p);
        return r != null && way(r.s, p.s) * r.dir <= 1.5;
    }

    /** The stair down the inner face: half a block down for every block along, so it can be walked at any angle; arched under. */
    private void slope(int x, int z, Place p, Ramp r, int g, Cells c) {
        double w = way(r.s, p.s) * r.dir;
        int h = w <= 1.5 ? halves(p.s) : (int) Math.floor(2 * (r.q - RISE * (w - 1.5)) + 1e-6), top = h >> 1;
        if (h <= 2 * g) return;
        double bay = (w + 1.5) % 5;
        int head = top - 3 - (bay < 1.6 || bay > 4.4 ? 1 : 0);
        boolean open = bay >= 1 && head > g + 1;
        for (int y = g - 4; y < top; y++)
            c.set(x, y, z, open && y >= g && y < head ? AIR : y == top - 1 ? paving(x, y, z) : open && y == head ? coping() : stone(x, y, z, g));
        for (int y = top; y < top + 3; y++) c.set(x, y, z, AIR);
        if ((h & 1) == 1) c.set(x, top, z, copingSlab());
    }
}
