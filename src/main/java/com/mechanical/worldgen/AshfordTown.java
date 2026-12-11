package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Ashford, the burnt town of The Warded Wood (docs/warded-wood-ruins-plan.md §3), at its seed-chosen site
 * ({@link WardAnchors}). Road 3 reaches two of the eight gaps in its old town wall ({@link #ports}); from each a main street
 * runs in to the square with its dry well, lanes go out from the square and a ring lane joins them. The chapel faces the
 * square; the smithy stands by it on a main street, the storehouse near a gate; cottages and townhouses (fewer and smaller
 * towards the wall) line every street, and some are burnt down to their footings ({@link AshfordHouse}). About a third of
 * them still hold an Ashford Chest.
 * <p>
 * {@link #plan} is a pure function of the seed, the site and the gaps road 3 uses (game tests check it without chunks);
 * {@link #build} fells the trees on the site as whole trees, grades the ground gently, builds the houses, lays the streets
 * in trodden earth and gravel (old cobble only round the square), the low broken town wall, fallen beams and rubble in
 * the streets, and lets grass, fireweed and young trees back in.
 */
public final class AshfordTown {
    /** The town wall's radius, where road 3 ends outside its gaps, how far other roads keep off, the square's radius. */
    public static final int R = 64, PORT_R = 76, CAMP_R = 70, SQUARE_R = 12;
    /** The ring lane's radius and the most buildings the town gets. */
    static final int RING = 42, MAX_PLOTS = 38;
    static final double MAIN_HALF = 2.5, LANE_HALF = 1.6;

    public enum Kind { COTTAGE, TOWNHOUSE, SMITHY, STOREHOUSE, CHAPEL, FOUNDATION }

    /** A building: its kind, its middle x, z, its size (w across the front, d deep), the way its front faces, its chests. */
    public record Plot(Kind kind, int x, int z, int w, int d, Direction front, int chests, long seed) {
        /** {minX, minZ, maxX, maxZ} of its walls, exactly as {@link AshfordHouse} draws them. */
        public int[] box() {
            var t = AshfordHouse.turn(front);
            int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
            for (int u : new int[] {0, w - 1})
                for (int v : new int[] {0, d - 1}) {
                    BlockPos o = new BlockPos(u - w / 2, 0, v - d / 2).rotate(t);
                    x0 = Math.min(x0, x + o.getX());
                    z0 = Math.min(z0, z + o.getZ());
                    x1 = Math.max(x1, x + o.getX());
                    z1 = Math.max(z1, z + o.getZ());
                }
            return new int[] {x0, z0, x1, z1};
        }
    }

    /** A street: points a block apart, its half width; main streets carry road 3. */
    public record Street(double[] x, double[] z, double half, boolean main) {
        int size() {
            return x.length;
        }
    }

    /** The town: its middle, the gaps road 3 comes in and goes out by (x, z where the road ends), its streets and plots. */
    public record Layout(long seed, int cx, int cz, List<int[]> gates, List<Street> streets, List<Plot> plots) {
        public int chests() {
            return plots.stream().mapToInt(Plot::chests).sum();
        }
    }

    // ------------------------------------------------------------------ the plan

    /** The eight ways in through the town wall, turned by the seed: x, z where a road ends ({@link #PORT_R} out) and its way out. */
    public static List<int[]> ports(long seed, int cx, int cz) {
        double off = hash(seed, cx, cz, 7) * Math.PI / 4;
        List<int[]> out = new ArrayList<>();
        for (int k = 0; k < 8; k++) {
            double a = off + k * Math.PI / 4, c = Math.cos(a), s = Math.sin(a);
            out.add(new int[] {cx + (int) Math.round(c * PORT_R), cz + (int) Math.round(s * PORT_R), (int) Math.round(c), (int) Math.round(s)});
        }
        return out;
    }

    /** The town at the seed's Ashford site, its main streets on the gaps road 3 really uses; empty without one. */
    static Optional<Layout> plan(RoadNetwork net) {
        var in = net.inner().orElse(null);
        if (in == null || in.anchors().ashford() == null) return Optional.empty();
        BlockPos a = in.anchors().ashford();
        long seed = net.world.state().getLevelSeed();
        return Optional.of(plan(seed, a.getX(), a.getZ(), gates(net, seed, a.getX(), a.getZ())));
    }

    /** The ports of the town at cx, cz that a road inside the wall ends at (road 3 in and out). */
    static List<int[]> gates(@Nullable RoadNetwork net, long seed, int cx, int cz) {
        List<int[]> used = new ArrayList<>();
        var in = net == null ? null : net.inner().orElse(null);
        if (in == null) return used;
        for (int[] p : ports(seed, cx, cz))
            for (RoadNetwork.Road r : in.roads())
                for (int end : new int[] {0, r.size() - 1})
                    if (Math.hypot(r.x()[end] - p[0], r.z()[end] - p[1]) < 12 && !used.contains(p)) used.add(p);
        return used;
    }

    /**
     * Lays the town out round cx, cz: main streets from {@code gates} (two are made up opposite each other when road 3
     * gives fewer) to the square, the chapel on the square's freest side, up to three lanes out from the square and a ring
     * lane, then the plots along all of them, none on a street, the square or another's yard.
     */
    public static Layout plan(long seed, int cx, int cz, List<int[]> gates) {
        RandomSource r = RandomSource.create(mix(seed ^ 0x41534846L, cx, cz));
        List<int[]> ports = ports(seed, cx, cz);
        List<int[]> g = new ArrayList<>(gates.stream().limit(2).toList());
        if (g.isEmpty()) g.add(ports.get(r.nextInt(8)));
        if (g.size() == 1) {
            int k = 0;
            for (int i = 0; i < 8; i++) if (ports.get(i)[0] == g.getFirst()[0] && ports.get(i)[1] == g.getFirst()[1]) k = i;
            g.add(ports.get((k + 4) % 8));
        }
        List<Street> streets = new ArrayList<>();
        List<Double> taken = new ArrayList<>();
        for (int[] p : g) {
            streets.add(curve(p[0], p[1], cx, cz, (r.nextDouble() * 2 - 1) * 10, MAIN_HALF, true));
            taken.add(Math.atan2(p[1] - cz, p[0] - cx));
        }
        // the chapel on the side of the square farthest from the main streets, facing it
        Direction side = Direction.EAST;
        double best = -1;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            double a = Math.atan2(dir.getStepZ(), dir.getStepX()), m = taken.stream().mapToDouble(t -> apart(t, a)).min().orElse(9);
            if (m > best) {
                best = m;
                side = dir;
            }
        }
        double chapelAt = Math.atan2(side.getStepZ(), side.getStepX());
        // lanes out from the square, well away from the main streets, the chapel and each other
        List<Double> lanes = new ArrayList<>();
        List<Integer> tries = new ArrayList<>();
        for (int k = 0; k < 36; k++) tries.add(k);
        for (int k = tries.size() - 1; k > 0; k--) java.util.Collections.swap(tries, k, r.nextInt(k + 1));
        for (int k : tries) {
            double a = Math.toRadians(k * 10);
            if (lanes.size() >= 3 || taken.stream().anyMatch(t -> apart(t, a) < Math.toRadians(50)) || apart(chapelAt, a) < Math.toRadians(45)
                    || lanes.stream().anyMatch(t -> apart(t, a) < Math.toRadians(60))) continue;
            lanes.add(a);
            double b = a + (r.nextDouble() - 0.5) * 0.3;
            streets.add(curve(cx + Math.cos(b) * (R - 8), cz + Math.sin(b) * (R - 8), cx + Math.cos(a) * SQUARE_R, cz + Math.sin(a) * SQUARE_R,
                    (r.nextDouble() * 2 - 1) * 6, LANE_HALF, false));
        }
        // the ring lane, open behind the chapel
        double gap = Math.toRadians(30 + r.nextInt(25));
        List<double[]> ring = new ArrayList<>();
        int steps = (int) (2 * Math.PI * RING);
        for (int k = 0; k <= steps; k++) {
            double a = chapelAt + gap + (2 * Math.PI - 2 * gap) * k / steps;
            double rr = RING + 3 * (around(seed, a, 61, 8) - 0.5) * 2;
            ring.add(new double[] {cx + Math.cos(a) * rr, cz + Math.sin(a) * rr});
        }
        streets.add(new Street(ring.stream().mapToDouble(p -> p[0]).toArray(), ring.stream().mapToDouble(p -> p[1]).toArray(), LANE_HALF, false));

        Planner pl = new Planner(seed, cx, cz, streets, r);
        // the chapel first, then the smithy by the square and the storehouse near a gate, on the main streets
        int off = SQUARE_R + 3 + 11;
        pl.add(new Plot(Kind.CHAPEL, cx + side.getStepX() * off, cz + side.getStepZ() * off, 13, 23, side.getOpposite(), 2, mix(seed, 1, 0)), true);
        pl.along(Kind.SMITHY, 10, 8, SQUARE_R + 2, SQUARE_R + 18);
        pl.along(Kind.STOREHOUSE, 9, 13, R - 22, R - 10);
        for (Street s : streets)
            for (int k = 2; k < s.size() - 2 && pl.plots.size() < MAX_PLOTS; k += 2 + r.nextInt(3))
                for (int sd = -1; sd <= 1 && pl.plots.size() < MAX_PLOTS; sd += 2) {
                    if (r.nextDouble() < 0.12) continue; // an empty lot, a garden gone wild
                    double rr = Math.hypot(s.x[k] - cx, s.z[k] - cz);
                    if (rr < SQUARE_R + 2) continue;
                    double q = r.nextDouble();
                    Kind kind = q < 0.22 ? Kind.FOUNDATION : r.nextDouble() < (rr < 34 ? 0.6 : 0.2) ? Kind.TOWNHOUSE : Kind.COTTAGE;
                    int w = switch (kind) {
                        case TOWNHOUSE -> 8 + r.nextInt(3);
                        case FOUNDATION -> 6 + r.nextInt(4);
                        default -> 7 + r.nextInt(3);
                    }, d = switch (kind) {
                        case TOWNHOUSE -> 8 + r.nextInt(3);
                        default -> 6 + r.nextInt(3);
                    };
                    if (!pl.at(s, k, sd, kind, w, d)) pl.at(s, k, sd, Kind.COTTAGE, 7, 6);
                }
        return new Layout(seed, cx, cz, List.copyOf(g), List.copyOf(streets), List.copyOf(pl.plots));
    }

    /** Fits plots along the streets. */
    private static final class Planner {
        final long seed;
        final int cx, cz;
        final List<Street> streets;
        final RandomSource r;
        final List<Plot> plots = new ArrayList<>();

        Planner(long seed, int cx, int cz, List<Street> streets, RandomSource r) {
            this.seed = seed;
            this.cx = cx;
            this.cz = cz;
            this.streets = streets;
            this.r = r;
        }

        /** The first place along a main street (else any), {@code from}-{@code to} out from the middle, where such a building fits. */
        void along(Kind kind, int w, int d, int from, int to) {
            for (int pass = 0; pass < 3; pass++) // a main street first, then any street, then any distance
                for (Street s : streets) {
                if (pass == 0 && !s.main) continue;
                for (int k = 1; k < s.size() - 1; k++) {
                    double rr = Math.hypot(s.x[k] - cx, s.z[k] - cz);
                    if (pass < 2 && (rr < from || rr > to)) continue;
                    if (at(s, k, 1, kind, w, d) || at(s, k, -1, kind, w, d)) return;
                }
            }
        }

        /** A building beside street s at sample k on side sd (its front to the street), if it fits. */
        boolean at(Street s, int k, int sd, Kind kind, int w, int d) {
            double tx = s.x[k + 1] - s.x[k - 1], tz = s.z[k + 1] - s.z[k - 1], l = Math.hypot(tx, tz);
            if (l == 0) return false;
            double nx = -tz / l * sd, nz = tx / l * sd;
            Direction away = Direction.getApproximateNearest(-nx, 0, -nz), front = away;
            // some turned side-on to the street, some set further back: no neat rows
            if (kind != Kind.SMITHY && kind != Kind.STOREHOUSE && r.nextDouble() < 0.3) front = r.nextBoolean() ? away.getClockWise() : away.getCounterClockWise();
            double dist = s.half + 1.5 + (front == away ? d : w) / 2.0;
            int x = (int) Math.floor(s.x[k] - away.getStepX() * dist + 0.5), z = (int) Math.floor(s.z[k] - away.getStepZ() * dist + 0.5);
            // back from the street (it runs slantwise past the square front, and even sizes are not centred) until its
            // nearest corner stands half + 1.2 off it
            int[] b = new Plot(kind, x, z, w, d, front, 0, 0).box();
            double near = 99;
            for (int j = 0; j < s.size(); j++) near = Math.min(near, rectDist(b, s.x[j], s.z[j]));
            int shift = (int) Math.ceil(s.half + 1.2 - near) + (r.nextDouble() < 0.35 ? 1 + r.nextInt(3) : 0);
            x -= away.getStepX() * shift;
            z -= away.getStepZ() * shift;
            int chests = switch (kind) {
                case CHAPEL, STOREHOUSE -> 2;
                case SMITHY -> 1;
                case TOWNHOUSE -> r.nextDouble() < 0.5 ? 1 : 0;
                case COTTAGE -> r.nextDouble() < 0.28 ? 1 : 0;
                case FOUNDATION -> 0;
            };
            return add(new Plot(kind, x, z, w, d, front, chests, mix(seed, plots.size() + 2, x * 31 + z)), false);
        }

        boolean add(Plot p, boolean force) {
            if (!force && !fits(p.box())) return false;
            plots.add(p);
            return true;
        }

        boolean fits(int[] b) {
            for (int x : new int[] {b[0], b[2]})
                for (int z : new int[] {b[1], b[3]})
                    if (Math.hypot(x + 0.5 - cx - 0.5, z + 0.5 - cz - 0.5) > R - 4) return false;
            if (rectDist(b, cx, cz) < SQUARE_R + 2) return false;
            for (Plot p : plots) {
                int[] o = p.box();
                if (b[0] <= o[2] + 2 && b[2] >= o[0] - 2 && b[1] <= o[3] + 2 && b[3] >= o[1] - 2) return false;
            }
            for (Street s : streets)
                for (int k = 0; k < s.size(); k++)
                    if (rectDist(b, s.x[k], s.z[k]) < s.half + 1.0) return false;
            return true;
        }
    }

    /** Distance from a point to a box of whole blocks {minX, minZ, maxX, maxZ} (block x spans x..x+1; the point is in block units). */
    static double rectDist(int[] b, double x, double z) {
        double dx = Math.max(Math.max(b[0] - x, x - (b[2] + 1)), 0), dz = Math.max(Math.max(b[1] - z, z - (b[3] + 1)), 0);
        return Math.hypot(dx, dz);
    }

    /** A gentle curve from x0, z0 to x1, z1, bowed sideways by {@code bow}, a sample per block. */
    private static Street curve(double x0, double z0, double x1, double z1, double bow, double half, boolean main) {
        double len = Math.hypot(x1 - x0, z1 - z0), px = -(z1 - z0) / len, pz = (x1 - x0) / len;
        double mx = (x0 + x1) / 2 + px * bow, mz = (z0 + z1) / 2 + pz * bow;
        int n = Math.max(3, (int) Math.ceil(len));
        double[] xs = new double[n + 1], zs = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n, a = (1 - t) * (1 - t), b = 2 * (1 - t) * t, c = t * t;
            xs[i] = a * x0 + b * mx + c * x1;
            zs[i] = a * z0 + b * mz + c * z1;
        }
        return new Street(xs, zs, half, main);
    }

    static double apart(double a, double b) {
        double d = Math.abs(a - b) % (2 * Math.PI);
        return d > Math.PI ? 2 * Math.PI - d : d;
    }

    static long mix(long seed, long a, long b) {
        long h = seed * 0x9E3779B97F4A7C15L + a * 0xBF58476D1CE4E5B9L + b * 0x94D049BB133111EBL;
        h ^= h >>> 31;
        h *= 0x9E3779B97F4A7C15L;
        return h ^ h >>> 29;
    }

    static double hash(long seed, int a, int b, int salt) {
        return (mix(seed + salt * 0x2545F4914F6CDD1DL, a, b) >>> 11) * 0x1.0p-53;
    }

    /** Smooth 0..1 noise round a circle: {@code cells} values round it, eased between. */
    static double around(long seed, double angle, int salt, int cells) {
        double t = (angle / (2 * Math.PI) % 1 + 1) % 1 * cells;
        int i = (int) Math.floor(t);
        double f = t - i, e = f * f * (3 - 2 * f);
        return hash(seed, Math.floorMod(i, cells), 0, salt) * (1 - e) + hash(seed, Math.floorMod(i + 1, cells), 0, salt) * e;
    }

    /** Smooth 0..1 value noise over x, z with cells {@code cell} blocks wide. */
    static double noise(long seed, int x, int z, int cell, int salt) {
        double fx = Math.floorDiv(x, cell), fz = Math.floorDiv(z, cell), tx = (x - fx * cell) / (double) cell, tz = (z - fz * cell) / (double) cell;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        int ix = (int) fx, iz = (int) fz;
        double a = hash(seed, ix, iz, salt), b = hash(seed, ix + 1, iz, salt), c = hash(seed, ix, iz + 1, salt), d = hash(seed, ix + 1, iz + 1, salt);
        return (a * (1 - tx) + b * tx) * (1 - tz) + (c * (1 - tx) + d * tx) * tz;
    }

    // ------------------------------------------------------------------ building

    /** What a build made: the square's middle (at its ground), the buildings and the chests in them. */
    public record Built(BlockPos centre, int buildings, int chests) {}

    /** Builds the town of {@code plan} (its chunks are generated on the way), records it and marks it on the map. */
    public static Built build(ServerLevel level, Layout plan) {
        Site s = new Site(level, plan);
        long t0 = System.currentTimeMillis();
        Lindholt.fellTrees(level, new BlockPos(plan.cx, s.y0, plan.cz), R + 2, 24, 48, RandomSource.create(plan.seed), Integer.MAX_VALUE);
        s.grade();
        int chests = 0;
        for (Plot p : plan.plots) {
            int floor = s.top(p.x, p.z) + 1;
            chests += AshfordHouse.build(level, new BlockPos(p.x, floor, p.z), p.kind, p.w, p.d, p.front, p.chests, p.seed, false).chests().size();
        }
        s.streets();
        s.well();
        s.wall();
        s.steps();
        s.debris();
        s.mounds();
        s.cellars();
        s.carts();
        s.gardens();
        s.greenery();
        s.woods();
        s.settle();
        BlockPos c = new BlockPos(plan.cx, s.top(plan.cx, plan.cz) + 1, plan.cz);
        Data d = data(level);
        d.centre = c;
        d.setDirty();
        com.mechanical.dashboard.Landmarks.only(level, "ashford", c.getX(), c.getZ());
        Mechanical.LOGGER.info("Ashford: {} buildings, {} chests, {} streets in {} ms", plan.plots.size(), chests, plan.streets.size(), System.currentTimeMillis() - t0);
        return new Built(c, plan.plots.size(), chests);
    }

    /** One build: the ground's top over the whole site (graded), the streets' distance field. */
    private static final class Site {
        final ServerLevel level;
        final Layout plan;
        final int B = PORT_R + 6, N = 2 * B + 1, x0, z0, y0;
        final int[] top;
        /** Distance from each column to the nearest street's middle, that street's half width, whether it is a main street. */
        final double[] sd, sh;
        final boolean[] sm, paved, built;

        Site(ServerLevel level, Layout plan) {
            this.level = level;
            this.plan = plan;
            x0 = plan.cx - B;
            z0 = plan.cz - B;
            y0 = Waystones.ground(level, plan.cx, plan.cz).getY();
            top = new int[N * N];
            sd = new double[N * N];
            sh = new double[N * N];
            sm = new boolean[N * N];
            paved = new boolean[N * N];
            built = new boolean[N * N];
            Arrays.fill(sd, 99);
            for (Street st : plan.streets)
                for (int k = 0; k < st.size(); k++) {
                    int ax = (int) Math.floor(st.x[k]), az = (int) Math.floor(st.z[k]), m = (int) Math.ceil(st.half) + 2;
                    for (int x = ax - m; x <= ax + m; x++)
                        for (int z = az - m; z <= az + m; z++) {
                            int i = idx(x, z);
                            if (i < 0) continue;
                            double dd = Math.hypot(x + 0.5 - st.x[k], z + 0.5 - st.z[k]);
                            if (dd < sd[i]) {
                                sd[i] = dd;
                                sh[i] = st.half;
                                sm[i] = st.main;
                            }
                        }
                }
            for (Plot p : plan.plots) {
                int[] b = p.box();
                for (int x = b[0] - 1; x <= b[2] + 1; x++) for (int z = b[1] - 1; z <= b[3] + 1; z++) if (idx(x, z) >= 0) built[idx(x, z)] = true;
            }
        }

        int idx(int x, int z) {
            int i = x - x0, j = z - z0;
            return i < 0 || j < 0 || i >= N || j >= N ? -1 : j * N + i;
        }

        /** The top solid block's y at x, z (graded). */
        int top(int x, int z) {
            int i = idx(x, z);
            return i >= 0 ? top[i] : Waystones.ground(level, x, z).getY() - 1;
        }

        double dist(int x, int z) {
            return Math.hypot(x - plan.cx, z - plan.cz);
        }

        double h(int x, int z, int salt) {
            return hash(plan.seed, x, z, salt);
        }

        void set(int x, int y, int z, BlockState st) {
            level.setBlock(new BlockPos(x, y, z), st, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }

        BlockState get(int x, int y, int z) {
            return level.getBlockState(new BlockPos(x, y, z));
        }

        boolean open(int x, int y, int z) {
            BlockState st = get(x, y, z);
            return st.isAir() || st.canBeReplaced() && st.getFluidState().isEmpty();
        }

        /**
         * The ground made gentle: the land's own heights smoothed over ~15 blocks inside the wall, eased back to the wild
         * ground over the 12 blocks outside it, each building's plot flat at its middle's height. Cuts and fills at most 10;
         * nothing is cut from under a tree still standing.
         */
        void grade() {
            int[] g = new int[N * N];
            boolean[] wet = new boolean[N * N];
            for (int j = 0; j < N; j++)
                for (int i = 0; i < N; i++) {
                    BlockPos p = Waystones.ground(level, x0 + i, z0 + j);
                    g[j * N + i] = p.getY() - 1;
                    wet[j * N + i] = !level.getFluidState(p).isEmpty() || !level.getFluidState(p.below()).isEmpty();
                }
            double[] t = new double[N * N];
            for (int k = 0; k < N * N; k++) t[k] = g[k];
            for (int pass = 0; pass < 2; pass++) {
                t = blur(t, true, 7);
                t = blur(t, false, 7);
            }
            int[] want = new int[N * N];
            for (int j = 0; j < N; j++)
                for (int i = 0; i < N; i++) {
                    int k = j * N + i;
                    double dd = dist(x0 + i, z0 + j);
                    double e = dd <= R + 3 ? 0 : Math.min(1, (dd - R - 3) / 12.0);
                    want[k] = (int) Math.round(t[k] * (1 - e) + g[k] * e);
                }
            int sq = (int) Math.round(t[idx(plan.cx, plan.cz)]); // the square lies level, no one-block pits
            for (int j = 0; j < N; j++)
                for (int i = 0; i < N; i++)
                {
                    double f = Math.min(1, Math.max(0, (dist(x0 + i, z0 + j) - SQUARE_R - 3) / 10.0)); // eased out, no cut bank
                    want[j * N + i] = (int) Math.round(sq * (1 - f) + want[j * N + i] * f);
                }
            for (Plot p : plan.plots) {
                int[] b = p.box();
                int pad = p.kind == Kind.CHAPEL ? sq : (int) Math.round(t[idx(p.x, p.z)]); // the chapel stands level with its square
                for (int x = b[0] - 4; x <= b[2] + 4; x++) // eased out to the ground round it, no dirt bank
                    for (int z = b[1] - 4; z <= b[3] + 4; z++) {
                        int k = idx(x, z), dd = Math.max(Math.max(b[0] - x, x - b[2]), Math.max(b[1] - z, z - b[3]));
                        if (k < 0) continue;
                        double f = Math.max(0, (dd - 1) / 4.0);
                        want[k] = (int) Math.round(pad * (1 - f) + want[k] * f);
                    }
            }
            // no bank: what is graded steps at most one block from its neighbours. The plots, the square's middle, the wild
            // ground outside, water, trees' feet and cuts over 10 stay; the rest relaxes between them
            boolean[] fixed = new boolean[N * N];
            for (int j = 0; j < N; j++)
                for (int i = 0; i < N; i++) {
                    int k = j * N + i, x = x0 + i, z = z0 + j;
                    boolean keep = wet[k] || Math.abs(want[k] - g[k]) > 10 || get(x, g[k] + 1, z).is(BlockTags.LOGS);
                    if (keep) want[k] = g[k];
                    fixed[k] = keep || dist(x, z) > R + 15 || dist(x, z) < SQUARE_R + 3;
                }
            for (Plot p : plan.plots) {
                int[] b = p.box();
                for (int x = b[0]; x <= b[2]; x++) for (int z = b[1]; z <= b[3]; z++) if (idx(x, z) >= 0) fixed[idx(x, z)] = true;
            }
            for (int sweep = 0; sweep < 60; sweep++) {
                boolean changed = false;
                for (int jj = 1; jj < N - 1; jj++)
                    for (int ii = 1; ii < N - 1; ii++) {
                        int j = sweep % 2 == 0 ? jj : N - 1 - jj, i = sweep % 2 == 0 ? ii : N - 1 - ii, k = j * N + i;
                        if (fixed[k]) continue;
                        int lo = Integer.MIN_VALUE, hi = Integer.MAX_VALUE;
                        for (int n : new int[] {k - 1, k + 1, k - N, k + N}) {
                            lo = Math.max(lo, want[n] - 1);
                            hi = Math.min(hi, want[n] + 1);
                        }
                        int v = lo <= hi ? Math.max(lo, Math.min(hi, want[k])) : (lo + hi) / 2;
                        if (v != want[k]) {
                            want[k] = v;
                            changed = true;
                        }
                    }
                if (!changed) break;
            }
            for (int j = 0; j < N; j++)
                for (int i = 0; i < N; i++) {
                    int k = j * N + i, x = x0 + i, z = z0 + j, now = g[k], to = want[k];
                    top[k] = now;
                    if (to == now || wet[k] || Math.abs(to - now) > 10) continue;
                    if (get(x, now + 1, z).is(BlockTags.LOGS)) continue; // a tree's foot stays where it is
                    if (to < now) {
                        for (int y = to + 1; y <= now + 1; y++) set(x, y, z, Blocks.AIR.defaultBlockState());
                        if (get(x, to + 1, z).is(Blocks.SNOW)) set(x, to + 1, z, Blocks.AIR.defaultBlockState());
                    } else {
                        for (int y = now; y < to; y++) set(x, y, z, Blocks.DIRT.defaultBlockState());
                        if (open(x, to + 1, z)) set(x, to + 1, z, Blocks.AIR.defaultBlockState());
                    }
                    set(x, to, z, Blocks.GRASS_BLOCK.defaultBlockState());
                    top[k] = to;
                }
        }

        double[] blur(double[] a, boolean alongX, int rad) {
            double[] out = new double[N * N];
            for (int j = 0; j < N; j++)
                for (int i = 0; i < N; i++) {
                    double s = 0;
                    int n = 0;
                    for (int o = -rad; o <= rad; o++) {
                        int ii = alongX ? i + o : i, jj = alongX ? j : j + o;
                        if (ii < 0 || jj < 0 || ii >= N || jj >= N) continue;
                        s += a[jj * N + ii];
                        n++;
                    }
                    out[j * N + i] = s / n;
                }
            return out;
        }

        /**
         * The streets: trodden earth, coarse dirt and gravel with ragged edges and grass growing in from them, old cobble
         * only on the main streets close to the square; the square itself paved in broken old cobble with grass in its gaps.
         * Plants on the way go, but for a tuft here and there on the lanes.
         */

        void streets() {
            BlockState trodden = com.mechanical.EarthBlocks.TRODDEN_EARTH.get().defaultBlockState();
            for (int j = 0; j < N; j++)
                for (int i = 0; i < N; i++) {
                    int k = j * N + i, x = x0 + i, z = z0 + j;
                    double dc = dist(x, z), n = h(x, z, 300), wob = noise(plan.seed, x, z, 3, 301);
                    boolean square = dc < SQUARE_R + 2.5 * (around(plan.seed, Math.atan2(z - plan.cz, x - plan.cx), 302, 10) - 0.3);
                    boolean street = !square && sd[k] < sh[k] - 0.4 + (wob - 0.5) * 1.6;
                    if (!square && !street || built[k]) continue;
                    int y = top[k];
                    BlockState was = get(x, y, z); // any natural top (26.3's dirt tag has no grass block)
                    if (!was.isSolid() || !was.getFluidState().isEmpty()) continue;
                    double edge = square ? Math.max(0, 1 - (SQUARE_R - dc) / 3) : Math.max(0, 1 - (sh[k] - sd[k]) / 1.2);
                    BlockState st;
                    if (square) {
                        double q = n + edge * 0.25;
                        st = q < 0.2 ? Blocks.COBBLESTONE.defaultBlockState() : q < 0.38 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState()
                                : q < 0.44 ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState() : q < 0.52 ? Blocks.COARSE_DIRT.defaultBlockState()
                                        : q < 0.6 ? Blocks.GRAVEL.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
                    } else if (sm[k]) {
                        double q = n + edge * 0.3, cob = dc < SQUARE_R + 12 ? 0.3 * (1 - (dc - SQUARE_R) / 12) : 0;
                        st = q < cob ? (h(x, z, 303) < 0.5 ? Blocks.COBBLESTONE : Blocks.MOSSY_COBBLESTONE).defaultBlockState()
                                : q < 0.42 ? trodden : q < 0.56 ? Blocks.COARSE_DIRT.defaultBlockState() : q < 0.64 ? Blocks.GRAVEL.defaultBlockState()
                                        : Blocks.GRASS_BLOCK.defaultBlockState();
                    } else {
                        double q = n + edge * 0.35; // two hundred years on, a lane is grass with a trace of gravel and old earth
                        st = q < 0.1 ? Blocks.COARSE_DIRT.defaultBlockState() : q < 0.2 ? Blocks.GRAVEL.defaultBlockState() : q < 0.24 ? trodden
                                : Blocks.GRASS_BLOCK.defaultBlockState();
                    }
                    set(x, y, z, st);
                    paved[k] = true;
                    BlockState above = get(x, y + 1, z);
                    if (!above.isAir() && above.canBeReplaced() && above.getFluidState().isEmpty()
                            && !(st.is(Blocks.GRASS_BLOCK) && h(x, z, 304) < 0.5)) {
                        set(x, y + 1, z, Blocks.AIR.defaultBlockState());
                        if (above.hasProperty(DoublePlantBlock.HALF)) set(x, y + 2, z, Blocks.AIR.defaultBlockState());
                    }
                }
        }

        /**
         * The dry well in the square: a ring of old stone round a shaft gone dry (dead roots and a cobweb at its bottom), one
         * charred post still holding half the crossbeam and the chain hanging from it; the other post burnt to a stump.
         */
        void well() {
            int cx = plan.cx, cz = plan.cz, y = top(cx, cz);
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++) {
                    int x = cx + dx, z = cz + dz;
                    boolean ring = Math.max(Math.abs(dx), Math.abs(dz)) == 2, corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                    for (int yy = y + 1; yy <= y + 6; yy++) if (!get(x, yy, z).isAir()) set(x, yy, z, Blocks.AIR.defaultBlockState());
                    if (ring) {
                        for (int yy = y - 6; yy <= y; yy++) set(x, yy, z, (h(x, yy, 310) < 0.4 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE).defaultBlockState());
                        if (!corner || h(x, z, 311) < 0.5)
                            set(x, y + 1, z, (h(x, z, 312) < 0.3 ? Blocks.MOSSY_STONE_BRICKS : h(x, z, 312) < 0.5 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState());
                        if (!corner && h(x, z, 313) < 0.6) set(x, y + 2, z, Blocks.STONE_BRICK_SLAB.defaultBlockState());
                    } else {
                        for (int yy = y - 5; yy <= y; yy++) set(x, yy, z, Blocks.AIR.defaultBlockState());
                        set(x, y - 6, z, (h(x, z, 314) < 0.5 ? Blocks.COARSE_DIRT : Blocks.ROOTED_DIRT).defaultBlockState());
                    }
                }
            set(cx - 1, y - 5, cz + 1, Blocks.DEAD_BUSH.defaultBlockState());
            set(cx + 1, y - 2, cz - 1, Blocks.COBWEB.defaultBlockState());
        }

        /**
         * The town wall: a low ring of fieldstone round the town, broken down to its footing or gone in stretches (its
         * stones lying about), a course or three high elsewhere, capped with slabs here and there; two gate posts at each
         * main street's gap, vines on its outer face.
         */
        void wall() {
            for (int j = 0; j < N; j++)
                for (int i = 0; i < N; i++) {
                    int k = j * N + i, x = x0 + i, z = z0 + j;
                    double dc = dist(x, z), a = Math.atan2(z - plan.cz, x - plan.cx);
                    double rw = R + 4.4 * (around(plan.seed, a, 320, 14) - 0.5);
                    if (Math.abs(dc - rw) > 0.85 || built[k]) continue;
                    if (sm[k] && sd[k] < sh[k] + 1.0) continue; // the gap
                    int y = top[k];
                    if (get(x, y + 1, z).is(BlockTags.LOGS) || get(x, y + 2, z).is(BlockTags.LOGS)) continue; // a tree grew on it
                    boolean post = sm[k] && sd[k] < sh[k] + 2.6;
                    double n = around(plan.seed, a, 321, 70);
                    int hgt = post ? (h(x, z, 322) < 0.5 ? 4 : 3) : n < 0.22 ? 0 : n < 0.45 ? 1 : n < 0.8 ? 2 : 3;
                    for (int yy = y + 1; yy <= y + Math.max(hgt, 1) + 1; yy++) if (open(x, yy, z) && !get(x, yy, z).isAir()) set(x, yy, z, Blocks.AIR.defaultBlockState());
                    set(x, y, z, Blocks.COBBLESTONE.defaultBlockState());
                    for (int yy = 1; yy <= hgt; yy++) {
                        double m = h(x, z, 323 + yy);
                        set(x, y + yy, z, (post ? (yy % 2 == 1 ? Blocks.STONE_BRICKS : Blocks.CRACKED_STONE_BRICKS)
                                : m < 0.35 / yy ? Blocks.MOSSY_COBBLESTONE : m < 0.6 ? Blocks.COBBLESTONE : m < 0.78 ? Blocks.ANDESITE : m < 0.92 ? Blocks.STONE
                                        : Blocks.MOSSY_COBBLESTONE).defaultBlockState());
                    }
                    if (hgt == 0) {
                        if (h(x, z, 327) < 0.4) rubble(x, z, y);
                        continue;
                    }
                    double cap = h(x, z, 328);
                    if (post) set(x, y + hgt + 1, z, Blocks.STONE_BRICK_SLAB.defaultBlockState());
                    else if (cap < 0.35) set(x, y + hgt + 1, z, (cap < 0.18 ? Blocks.MOSSY_COBBLESTONE_SLAB : Blocks.COBBLESTONE_SLAB).defaultBlockState());
                    else if (cap < 0.5) set(x, y + hgt + 1, z, Blocks.MOSS_CARPET.defaultBlockState());
                    // stones that fell off it, outside, and vines down its outer face
                    double ox = Math.cos(a), oz = Math.sin(a);
                    int fx = x + (int) Math.round(ox * 2), fz = z + (int) Math.round(oz * 2);
                    if (hgt <= 1 && h(x, z, 329) < 0.25 && idx(fx, fz) >= 0) rubble(fx, fz, top(fx, fz));
                    Direction out = Direction.getApproximateNearest(ox, 0, oz);
                    if (hgt >= 2 && h(x, z, 330) < 0.3)
                        for (int yy = y + hgt; yy > y + 1; yy--) {
                            BlockPos at = new BlockPos(x + out.getStepX(), yy, z + out.getStepZ());
                            if (!level.getBlockState(at).isAir()) break;
                            level.setBlock(at, Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(out.getOpposite()), true), Block.UPDATE_CLIENTS);
                        }
                }
        }

        /** A loose stone or a mossy half block lying on the ground at x, z (top block at y). */
        void rubble(int x, int z, int y) {
            if (!open(x, y + 1, z) || !get(x, y, z).isSolid()) return;
            double n = h(x, z, 331);
            if (n < 0.5) set(x, y + 1, z, Mechanical.LOOSE_STONE.get().defaultBlockState().setValue(com.mechanical.RockBlock.SIZE, 1 + (int) (n * 6)));
            else set(x, y + 1, z, (n < 0.75 ? Blocks.MOSSY_COBBLESTONE_SLAB : Blocks.COBBLESTONE_SLAB).defaultBlockState());
        }

        /** Fallen beams across the streets (the timbers that came down in the fire), with a few stones round them. */
        void debris() {
            RandomSource r = RandomSource.create(plan.seed ^ 0x444542524953L);
            int placed = 0;
            for (int tries = 0; tries < 300 && placed < 20; tries++) {
                Street st = plan.streets.get(r.nextInt(plan.streets.size()));
                int k = 1 + r.nextInt(st.size() - 2);
                double dc = Math.hypot(st.x[k] - plan.cx, st.z[k] - plan.cz);
                if (dc < SQUARE_R + 4 || dc > R - 6) continue;
                double tx = st.x[k + 1] - st.x[k - 1], tz = st.z[k + 1] - st.z[k - 1];
                Direction across = Direction.getApproximateNearest(-tz, 0, tx);
                int len = 2 + r.nextInt(2), bx = (int) Math.floor(st.x[k]), bz = (int) Math.floor(st.z[k]);
                if (r.nextBoolean()) across = across.getOpposite();
                // a beam lies flat only where the ground under all of it is level
                int y = top(bx, bz);
                boolean ok = true;
                for (int s = 0; s < len && ok; s++) {
                    int x = bx + across.getStepX() * s, z = bz + across.getStepZ() * s;
                    ok = idx(x, z) >= 0 && top(x, z) == y && open(x, y + 1, z) && !built[idx(x, z)];
                }
                if (!ok) continue;
                for (int s = 0; s < len; s++)
                    set(bx + across.getStepX() * s, y + 1, bz + across.getStepZ() * s,
                            Ashford.CHARRED_BEAM.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, across.getAxis()));
                for (int s = 0; s < 3; s++) {
                    int x = bx + r.nextInt(5) - 2, z = bz + r.nextInt(5) - 2;
                    if (idx(x, z) >= 0 && !built[idx(x, z)] && r.nextBoolean()) rubble(x, z, top(x, z));
                }
                placed++;
            }
        }

        /**
         * The wood coming back between the ruins: grass, ferns and bushes, fireweed in patches (it loves burnt ground), a
         * few flowers, and young birches and oaks in the open plots, at the streets' edges and in the yards.
         */
        void greenery() {
            RandomSource r = RandomSource.create(plan.seed ^ 0x475245454EL);
            List<int[]> trees = new ArrayList<>();
            for (int j = 0; j < N; j++)
                for (int i = 0; i < N; i++) {
                    int k = j * N + i, x = x0 + i, z = z0 + j;
                    if (built[k] || dist(x, z) > R + 10 || dist(x, z) < SQUARE_R + 3) continue;
                    int y = top[k];
                    if (!get(x, y, z).is(Blocks.GRASS_BLOCK) || !get(x, y + 1, z).isAir()) continue;
                    boolean lane = sm[k] && sd[k] < sh[k]; // only road 3 stays a trodden track; lanes have grown over
                    double n = h(x, z, 340), fire = noise(plan.seed, x, z, 9, 341), thicket = noise(plan.seed, x, z, 7, 345);
                    if (!lane && fire > 0.74 && n < 0.5) { // the ash of the fire still lies in drifts here and there
                        if (n < 0.2) set(x, y, z, Blocks.COARSE_DIRT.defaultBlockState());
                        set(x, y + 1, z, Ashford.ASH_LAYER.get().defaultBlockState().setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS, 1 + (int) (n * 6)));
                        continue;
                    }
                    if (!lane && thicket > 0.66 && n < 0.55) { // thickets of young growth
                        BlockState leaf = (h(x, z, 346) < 0.6 ? Blocks.OAK_LEAVES : Blocks.BIRCH_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
                        if (n < 0.3) set(x, y + 1, z, leaf);
                        else if (n < 0.4) tall(x, y + 1, z, Blocks.TALL_GRASS);
                        else set(x, y + 1, z, Blocks.BUSH.defaultBlockState());
                        if (n < 0.1 && get(x, y + 2, z).isAir()) set(x, y + 2, z, leaf);
                        continue;
                    }
                    if (!lane && n < 0.008) {
                        if (trees.stream().noneMatch(t -> Math.abs(t[0] - x) + Math.abs(t[1] - z) < 9)) trees.add(new int[] {x, z});
                        continue;
                    }
                    if (lane) {
                        if (n < 0.25) set(x, y + 1, z, Blocks.SHORT_GRASS.defaultBlockState());
                        continue;
                    }
                    if (!get(x, y + 1, z).isAir()) continue;
                    if (fire > 0.6 && n < 0.16) tall(x, y + 1, z, ScorchedBarrens.FIREWEED.get());
                    else if (n < 0.36) set(x, y + 1, z, Blocks.SHORT_GRASS.defaultBlockState());
                    else if (n < 0.5) tall(x, y + 1, z, Blocks.TALL_GRASS);
                    else if (n < 0.6) set(x, y + 1, z, Blocks.FERN.defaultBlockState());
                    else if (n < 0.63) tall(x, y + 1, z, Blocks.LARGE_FERN);
                    else if (n < 0.67) set(x, y + 1, z, Blocks.BUSH.defaultBlockState());
                    else if (n < 0.68) set(x, y + 1, z, (r.nextBoolean() ? Blocks.DANDELION : Blocks.POPPY).defaultBlockState());
                }
            for (int[] t : trees) tree(t[0], t[1], r);
        }

        void tall(int x, int y, int z, Block plant) {
            if (!get(x, y + 1, z).isAir()) return;
            set(x, y, z, plant.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER));
            set(x, y + 1, z, plant.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
        }

        /** A young birch or oak, 5-7 tall, its crown only where there is room. */
        void tree(int x, int z, RandomSource r) {
            boolean birch = r.nextInt(3) > 0;
            BlockState log = (birch ? Blocks.BIRCH_LOG : Blocks.OAK_LOG).defaultBlockState();
            BlockState leaves = (birch ? Blocks.BIRCH_LEAVES : Blocks.OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            int y = top(x, z), hgt = 5 + r.nextInt(3);
            for (int yy = y + 1; yy <= y + hgt + 1; yy++) if (!open(x, yy, z)) return;
            set(x, y, z, Blocks.DIRT.defaultBlockState());
            for (int yy = y + 1; yy <= y + hgt; yy++) set(x, yy, z, log);
            for (int yy = y + hgt - 2; yy <= y + hgt + 1; yy++) {
                int rad = yy == y + hgt - 2 || yy == y + hgt + 1 ? 1 : 2;
                for (int dx = -rad; dx <= rad; dx++)
                    for (int dz = -rad; dz <= rad; dz++) {
                        if (dx == 0 && dz == 0 && yy <= y + hgt) continue;
                        if (rad == 1 && Math.abs(dx) + Math.abs(dz) > 1 || rad == 2 && Math.abs(dx) == 2 && Math.abs(dz) == 2) continue;
                        if (rad == 2 && (Math.abs(dx) == 2 || Math.abs(dz) == 2) && h(x + dx, z + dz, 342 + yy) < 0.35) continue;
                        if (get(x + dx, yy, z + dz).isAir()) set(x + dx, yy, z + dz, leaves);
                    }
            }
        }

        /** A half block on the low side of every one-block rise in the open, so the graded ground and the streets slope instead of stepping. */
        void steps() {
            for (int j = 1; j < N - 1; j++)
                for (int i = 1; i < N - 1; i++) {
                    int k = j * N + i, x = x0 + i, z = z0 + j, y = top[k];
                    if (built[k] || dist(x, z) > R + 14) continue;
                    boolean rise = top[k - 1] == y + 1 || top[k + 1] == y + 1 || top[k - N] == y + 1 || top[k + N] == y + 1;
                    if (!rise || !open(x, y + 1, z) || get(x, y + 1, z).is(Blocks.SNOW)) continue;
                    BlockState g = get(x, y, z);
                    Block slab = g.is(Blocks.GRASS_BLOCK) ? com.mechanical.EarthBlocks.GRASS_SLAB.get()
                            : g.is(com.mechanical.EarthBlocks.TRODDEN_EARTH.get()) ? com.mechanical.EarthBlocks.TRODDEN_EARTH_SLAB.get()
                            : g.is(Blocks.COARSE_DIRT) ? com.mechanical.EarthBlocks.COARSE_DIRT_SLAB.get()
                            : g.is(Blocks.GRAVEL) ? com.mechanical.EarthBlocks.GRAVEL_SLAB.get()
                            : g.is(Blocks.COBBLESTONE) ? Blocks.COBBLESTONE_SLAB : g.is(Blocks.MOSSY_COBBLESTONE) ? Blocks.MOSSY_COBBLESTONE_SLAB
                            : g.is(BlockTags.DIRT) ? com.mechanical.EarthBlocks.DIRT_SLAB.get() : null;
                    if (slab == null) continue;
                    if (get(x, y + 2, z).hasProperty(DoublePlantBlock.HALF)) set(x, y + 2, z, Blocks.AIR.defaultBlockState());
                    set(x, y + 1, z, slab.defaultBlockState());
                    paved[k] = true; // nothing grows on it
                }
        }

        boolean free(int x, int z) {
            int k = idx(x, z);
            return k >= 0 && !built[k] && !(sm[k] && sd[k] < sh[k] + 0.5) && dist(x, z) > SQUARE_R + 1 && open(x, top[k] + 1, z) && get(x, top[k], z).isSolid();
        }

        /**
         * Heaps of fallen stone where a house front came down into the way, some right across a side lane (that way is
         * shut now); never on road 3.
         */
        void mounds() {
            RandomSource r = RandomSource.create(plan.seed ^ 0x4D4F554E44L);
            int placed = 0;
            for (int tries = 0; tries < 400 && placed < 16; tries++) {
                Street st = plan.streets.get(r.nextInt(plan.streets.size()));
                int k = 1 + r.nextInt(st.size() - 2);
                double dc = Math.hypot(st.x[k] - plan.cx, st.z[k] - plan.cz);
                if (dc < SQUARE_R + 4 || dc > R - 5) continue;
                boolean across = !st.main && r.nextDouble() < 0.45;
                double side = across ? 0 : (r.nextBoolean() ? 1 : -1) * (st.half + 0.5);
                double tx = st.x[k + 1] - st.x[k - 1], tz = st.z[k + 1] - st.z[k - 1], l = Math.hypot(tx, tz);
                int bx = (int) Math.floor(st.x[k] - tz / l * side), bz = (int) Math.floor(st.z[k] + tx / l * side);
                double rad = across ? 2.3 : 1.2 + r.nextDouble();
                int laid = 0;
                for (int dx = -3; dx <= 3; dx++)
                    for (int dz = -3; dz <= 3; dz++) {
                        double e = Math.hypot(dx, dz);
                        int x = bx + dx, z = bz + dz;
                        if (e > rad || !free(x, z)) continue;
                        int y = top(x, z), hgt = e < rad - 1.1 ? 2 : 1;
                        for (int yy = 1; yy <= hgt; yy++) {
                            if (!open(x, y + yy, z)) break;
                            double n = h(x, z, 350 + yy);
                            set(x, y + yy, z, (yy == hgt && n < 0.45 ? (n < 0.2 ? Blocks.MOSSY_COBBLESTONE_SLAB : Blocks.COBBLESTONE_SLAB)
                                    : n < 0.5 ? Blocks.COBBLESTONE : n < 0.65 ? Blocks.MOSSY_COBBLESTONE : n < 0.8 ? Blocks.ANDESITE : n < 0.9 ? Blocks.GRAVEL
                                            : Blocks.CRACKED_STONE_BRICKS).defaultBlockState());
                        }
                        laid++;
                        int yt = y + hgt + 1;
                        if (open(x, yt, z) && get(x, yt - 1, z).isCollisionShapeFullBlock(level, new BlockPos(x, yt - 1, z)) && h(x, z, 355) < 0.3)
                            set(x, yt, z, Blocks.MOSS_CARPET.defaultBlockState());
                    }
                for (int s2 = 0; s2 < 5; s2++) {
                    int x = bx + r.nextInt(7) - 3, z = bz + r.nextInt(7) - 3;
                    if (free(x, z)) rubble(x, z, top(x, z));
                }
                if (laid > 2) placed++;
            }
        }

        /** Old cellars fallen open in a few empty lots: a stone-lined pit grown with ferns, a charred joist still across it. */
        void cellars() {
            RandomSource r = RandomSource.create(plan.seed ^ 0x43454C4CL);
            int placed = 0;
            for (int tries = 0; tries < 600 && placed < 4; tries++) {
                int x = plan.cx + r.nextInt(2 * R) - R, z = plan.cz + r.nextInt(2 * R) - R;
                if (dist(x, z) < SQUARE_R + 5 || dist(x, z) > R - 8) continue;
                int y = top(x, z);
                boolean ok = true;
                for (int dx = -1; dx <= 4 && ok; dx++)
                    for (int dz = -1; dz <= 3 && ok; dz++) {
                        int kk = idx(x + dx, z + dz);
                        ok = kk >= 0 && !built[kk] && sd[kk] > sh[kk] + 1.5 && top[kk] == y && open(x + dx, y + 1, z + dz);
                    }
                if (!ok) continue;
                for (int dx = -1; dx <= 4; dx++)
                    for (int dz = -1; dz <= 3; dz++) {
                        int xx = x + dx, zz = z + dz;
                        boolean rim = dx == -1 || dx == 4 || dz == -1 || dz == 3;
                        for (int yy = y - 2; yy <= y; yy++) {
                            double n = h(xx, zz, 360 + yy);
                            set(xx, yy, zz, rim ? (n < 0.45 ? Blocks.MOSSY_COBBLESTONE : n < 0.8 ? Blocks.COBBLESTONE : Blocks.ANDESITE).defaultBlockState()
                                    : Blocks.AIR.defaultBlockState());
                        }
                        if (rim) {
                            if (!get(xx, y + 1, zz).isAir()) set(xx, y + 1, zz, Blocks.AIR.defaultBlockState());
                            continue;
                        }
                        double n = h(xx, zz, 364);
                        set(xx, y - 3, zz, (n < 0.5 ? Blocks.COARSE_DIRT : n < 0.8 ? Blocks.ROOTED_DIRT : Blocks.MOSS_BLOCK).defaultBlockState());
                        if (n < 0.35) set(xx, y - 2, zz, Blocks.FERN.defaultBlockState());
                        else if (n < 0.5) set(xx, y - 2, zz, Blocks.MOSS_CARPET.defaultBlockState());
                        else if (n > 0.9) set(xx, y - 2, zz, Mechanical.LOOSE_STONE.get().defaultBlockState().setValue(com.mechanical.RockBlock.SIZE, 2));
                    }
                BlockState joist = Ashford.CHARRED_BEAM.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
                int jz = z + r.nextInt(3);
                for (int dx = -1; dx <= 4; dx++) set(x + dx, y + 1, jz, joist);
                for (int dz = -1; dz <= 3; dz++) built[idx(x - 1, z + dz)] = built[idx(x + 4, z + dz)] = true;
                for (int dx = 0; dx <= 3; dx++) for (int dz = 0; dz <= 2; dz++) built[idx(x + dx, z + dz)] = true;
                placed++;
            }
        }

        /** A burnt cart or two left at a street's edge: its charred bed, a side board, the shafts on the ground. */
        void carts() {
            RandomSource r = RandomSource.create(plan.seed ^ 0x43415254L);
            int placed = 0;
            for (int tries = 0; tries < 200 && placed < 2; tries++) {
                Street st = plan.streets.get(r.nextInt(plan.streets.size()));
                int k = 2 + r.nextInt(st.size() - 4);
                double dc = Math.hypot(st.x[k] - plan.cx, st.z[k] - plan.cz);
                if (dc < SQUARE_R + 2 || dc > R - 6) continue;
                double tx = st.x[k + 1] - st.x[k - 1], tz = st.z[k + 1] - st.z[k - 1], l = Math.hypot(tx, tz), side = (r.nextBoolean() ? 1 : -1) * (st.half + 1.5);
                Direction along = Direction.getApproximateNearest(tx, 0, tz), acrossD = along.getClockWise();
                int bx = (int) Math.floor(st.x[k] - tz / l * side), bz = (int) Math.floor(st.z[k] + tx / l * side);
                int y = top(bx, bz);
                boolean ok = true;
                for (int a = -1; a <= 3 && ok; a++)
                    for (int b = 0; b <= 1 && ok; b++) {
                        int x = bx + along.getStepX() * a + acrossD.getStepX() * b, z = bz + along.getStepZ() * a + acrossD.getStepZ() * b;
                        ok = free(x, z) && top(x, z) == y;
                    }
                if (!ok) continue;
                BlockState bed = Ashford.CHARRED_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
                for (int a = 0; a <= 2; a++)
                    for (int b = 0; b <= 1; b++) {
                        int x = bx + along.getStepX() * a + acrossD.getStepX() * b, z = bz + along.getStepZ() * a + acrossD.getStepZ() * b;
                        if (a == 2 && b == 1) continue; // burnt through
                        set(x, y + 1, z, bed);
                    }
                for (int a = 0; a <= 1; a++) { // one side board still up
                    int x = bx + along.getStepX() * a - acrossD.getStepX(), z = bz + along.getStepZ() * a - acrossD.getStepZ();
                    if (free(x, z) && top(x, z) == y)
                        set(x, y + 1, z, Ashford.CHARRED_STAIRS.get().defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, acrossD));
                }
                BlockState shaft = Ashford.CHARRED_BEAM.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, along.getAxis());
                set(bx - along.getStepX(), y + 1, bz - along.getStepZ(), Ashford.CHARRED_SLAB.get().defaultBlockState());
                set(bx + along.getStepX() * 3 + acrossD.getStepX(), y + 1, bz + along.getStepZ() * 3 + acrossD.getStepZ(), shaft);
                set(bx + along.getStepX() * 2 + acrossD.getStepX(), y + 1, bz + along.getStepZ() * 2 + acrossD.getStepZ(),
                        Ashford.ASH_LAYER.get().defaultBlockState());
                placed++;
            }
        }

        /** The old gardens behind the houses: a broken line of charred fence posts, flowers gone wild inside. */
        void gardens() {
            RandomSource r = RandomSource.create(plan.seed ^ 0x47415244L);
            Block[] flowers = {Blocks.POPPY, Blocks.DANDELION, Blocks.CORNFLOWER, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.ALLIUM};
            for (Plot p : plan.plots) {
                if (p.kind == Kind.CHAPEL || r.nextDouble() > 0.5) continue;
                Direction back = p.front.getOpposite();
                int[] b = p.box();
                int deep = 3 + r.nextInt(2);
                Block flower = flowers[r.nextInt(flowers.length)], second = flowers[r.nextInt(flowers.length)];
                boolean alongX = back.getAxis() == Direction.Axis.Z;
                int a0 = alongX ? b[0] - 1 : b[1] - 1, a1 = alongX ? b[2] + 1 : b[3] + 1;
                for (int k = 1; k <= deep; k++)
                    for (int a = a0; a <= a1; a++) {
                        int out = back == Direction.SOUTH ? b[3] + k : back == Direction.NORTH ? b[1] - k : back == Direction.EAST ? b[2] + k : b[0] - k;
                        int x = alongX ? a : out, z = alongX ? out : a;
                        if (!free(x, z)) continue;
                        int y = top(x, z);
                        boolean fence = k == deep || a == a0 || a == a1;
                        double n = h(x, z, 370);
                        if (fence) {
                            if (n < 0.5) set(x, y + 1, z, Ashford.CHARRED_POST.get().defaultBlockState());
                            continue;
                        }
                        if (!get(x, y, z).is(Blocks.GRASS_BLOCK)) continue;
                        if (n < 0.3) set(x, y + 1, z, flower.defaultBlockState());
                        else if (n < 0.42) set(x, y + 1, z, second.defaultBlockState());
                        else if (n < 0.47) tall(x, y + 1, z, h(x, z, 371) < 0.5 ? Blocks.ROSE_BUSH : Blocks.LILAC);
                        else if (n < 0.52) set(x, y + 1, z, Blocks.SWEET_BERRY_BUSH.defaultBlockState());
                        paved[idx(x, z)] = true; // the meadow plants keep off it
                    }
            }
        }

        /**
         * Two hundred years of wood: full-grown trees of the forest round about standing among the ruins, in the old lanes, at
         * the square's edge and inside the houses (rooted through the burnt floor); never on road 3 or in the chapel, so the
         * way stays open and the bell-wall stands clear. Charred stumps of what burnt stand between them.
         */
        void woods() {
            RandomSource r = RandomSource.create(plan.seed ^ 0x574F4F4453L);
            var gen = level.getChunkSource().getGenerator();
            var feats = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.FEATURE);
            var biome = level.getBiome(new BlockPos(plan.cx, y0, plan.cz));
            boolean taiga = biome.is(net.minecraft.tags.BiomeTags.IS_TAIGA);
            int[] chapel = plan.plots.stream().filter(p -> p.kind == Kind.CHAPEL).findFirst().map(Plot::box).orElse(new int[] {0, 0, -1, -1});
            List<int[]> grown = new ArrayList<>();
            int want = 38 + r.nextInt(14), stumps = 0;
            for (int tries = 0; tries < 4000 && grown.size() < want; tries++) {
                double a = r.nextDouble() * Math.PI * 2, rr = Math.sqrt(r.nextDouble()) * (R + 3);
                int x = plan.cx + (int) Math.round(Math.cos(a) * rr), z = plan.cz + (int) Math.round(Math.sin(a) * rr);
                int k = idx(x, z);
                if (k < 0 || sm[k] && sd[k] < sh[k] + 1.5 || dist(x, z) < SQUARE_R - 1) continue;
                if (x >= chapel[0] - 3 && x <= chapel[2] + 3 && z >= chapel[1] - 3 && z <= chapel[3] + 3) continue;
                if (grown.stream().anyMatch(t -> (t[0] - x) * (t[0] - x) + (t[1] - z) * (t[1] - z) < 30)) continue;
                int y = built[k] ? floorAt(x, z) : top[k];
                if (y == Integer.MIN_VALUE || !open(x, y + 1, z) || !open(x, y + 2, z) || !level.getFluidState(new BlockPos(x, y + 1, z)).isEmpty()) continue;
                if (stumps < 14 && r.nextDouble() < 0.22 && !built[k]) { // a charred stump of what burnt
                    set(x, y, z, Blocks.COARSE_DIRT.defaultBlockState());
                    set(x, y + 1, z, Ashford.CHARRED_BEAM.get().defaultBlockState());
                    if (r.nextBoolean() && open(x, y + 2, z)) set(x, y + 2, z, Ashford.CHARRED_POST.get().defaultBlockState());
                    stumps++;
                    continue;
                }
                double q = r.nextDouble();
                var key = taiga ? (q < 0.6 ? net.minecraft.data.worldgen.features.TreeFeatures.SPRUCE : net.minecraft.data.worldgen.features.TreeFeatures.PINE)
                        : q < 0.42 ? net.minecraft.data.worldgen.features.TreeFeatures.OAK : q < 0.68 ? net.minecraft.data.worldgen.features.TreeFeatures.FANCY_OAK
                                : net.minecraft.data.worldgen.features.TreeFeatures.BIRCH;
                BlockState was = get(x, y, z);
                set(x, y, z, Blocks.DIRT.defaultBlockState());
                if (!get(x, y + 1, z).isAir()) set(x, y + 1, z, Blocks.AIR.defaultBlockState());
                BlockPos at = new BlockPos(x, y + 1, z);
                boolean ok = feats.get(key).map(t -> t.value().place(level, gen, r, at)).orElse(false) && get(x, y + 1, z).is(BlockTags.LOGS);
                if (!ok) {
                    set(x, y, z, was);
                    continue;
                }
                set(x, y, z, Blocks.ROOTED_DIRT.defaultBlockState());
                if (built[k]) // the floor broken round the trunk
                    for (Direction f : Direction.Plane.HORIZONTAL)
                        if (h(x + f.getStepX(), z + f.getStepZ(), 380) < 0.7 && open(x + f.getStepX(), y + 1, z + f.getStepZ()))
                            set(x + f.getStepX(), y, z + f.getStepZ(), (h(x, z, 381 + f.get2DDataValue()) < 0.5 ? Blocks.ROOTED_DIRT : Blocks.COARSE_DIRT).defaultBlockState());
                grown.add(new int[] {x, z});
            }
            Mechanical.LOGGER.info("Ashford: {} grown trees, {} stumps", grown.size(), stumps);
        }

        /** Inside a building: the y of the floor block (the house stands on the graded ground, its floor one up); MIN_VALUE if walled. */
        int floorAt(int x, int z) {
            int y = top(x, z);
            for (int yy = y; yy <= y + 2; yy++)
                if (get(x, yy, z).isSolid() && open(x, yy + 1, z) && open(x, yy + 2, z)) return yy;
            return Integer.MIN_VALUE;
        }

        /** Fences, stairs and walls joined to what stands round them (everything was set without neighbour updates). */
        void settle() {
            int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
            for (int t : top) {
                lo = Math.min(lo, t);
                hi = Math.max(hi, t);
            }
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int j = 0; j < N; j++)
                for (int i = 0; i < N; i++)
                    for (int y = lo - 1; y <= hi + 22; y++) {
                        BlockState st = level.getBlockState(m.set(x0 + i, y, z0 + j));
                        if (!st.is(BlockTags.FENCES) && !st.is(BlockTags.STAIRS) && !st.is(BlockTags.WALLS)) continue;
                        BlockState joined = Block.updateFromNeighbourShapes(st, level, m);
                        if (joined != st && !joined.isAir()) level.setBlock(m.immutable(), joined, Block.UPDATE_CLIENTS);
                    }
        }
    }

    // ------------------------------------------------------------------ the record, the title, the command

    static final class Data extends SavedData {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.optionalFieldOf("centre").forGetter((Data d) -> Optional.ofNullable(d.centre))).apply(i, c -> new Data(c.orElse(null))));
        private static final SavedDataType<Data> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "ashford"), () -> new Data(null), CODEC);

        @Nullable BlockPos centre;

        private Data(@Nullable BlockPos centre) {
            this.centre = centre;
        }
    }

    static Data data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(Data.TYPE);
    }

    /** The square's middle; null in a world without Ashford. */
    public static @Nullable BlockPos centre(ServerLevel level) {
        return level.dimension() == Level.OVERWORLD ? data(level).centre : null;
    }

    /**
     * Signed distance for PlaceTitles, negative inside; very far where there is no Ashford. Measured from MARGIN outside the
     * wall, so "entering" shows as you pass through its gap, not 12 blocks further in among the houses.
     */
    public static double distance(ServerLevel level, double x, double z) {
        BlockPos c = centre(level);
        return c == null ? 1.0E9 : Math.hypot(x - c.getX(), z - c.getZ()) - R - com.mechanical.people.PlaceTitles.MARGIN;
    }

    /** New worlds (SpawnMonument.onStarted): the town at the seed's site, road 3 through it. Null where the seed has no site. */
    static @Nullable Built establish(ServerLevel level, RoadNetwork net) {
        return plan(net).map(p -> build(level, p)).orElse(null);
    }

    /**
     * /structure ashford: builds the town where the seed puts it (worlds made before it). /structure ashford x z: builds it
     * there. shortcut: building it twice on the same spot stacks ruins on ruins; there is no rebuild, as nobody asked for one.
     */
    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("ashford")
                .executes(ctx -> run(ctx.getSource(), null))
                .then(Commands.argument("x", IntegerArgumentType.integer(-29999000, 29999000))
                        .then(Commands.argument("z", IntegerArgumentType.integer(-29999000, 29999000))
                                .executes(ctx -> run(ctx.getSource(), new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), 0, IntegerArgumentType.getInteger(ctx, "z"))))));
    }

    private static int run(CommandSourceStack source, @Nullable BlockPos at) {
        ServerLevel level = source.getLevel();
        if (level.dimension() != Level.OVERWORLD) {
            source.sendFailure(Component.literal("Ashford stands in the overworld"));
            return 0;
        }
        RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
        Layout plan;
        if (at == null) {
            plan = net == null ? null : plan(net).orElse(null);
            if (plan == null) {
                source.sendFailure(Component.literal("This world has no site for Ashford: give x z"));
                return 0;
            }
        } else plan = plan(level.getSeed(), at.getX(), at.getZ(), gates(net, level.getSeed(), at.getX(), at.getZ()));
        Built b = build(level, plan);
        source.sendSuccess(() -> Component.literal("Built Ashford at " + b.centre().toShortString() + ": " + b.buildings() + " buildings, " + b.chests() + " chests"), true);
        return 1;
    }

    private AshfordTown() {}
}
