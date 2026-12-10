package com.mechanical.capital;

import static com.mechanical.capital.WorkerJob.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Where the Capital's workers are set (docs/capital-plan.md, "Workers"). Every spot is found once from the plan alone (the same in
 * every world and chunk order), then each chunk sets the workers whose first stop lies in it, as it is generated, checking the real
 * blocks there (floor under it, two free blocks above, no fluid). At most {@link #PER_CHUNK} to a chunk.
 * <pre>
 * job            district(s)            count      how a workspot is found
 * blacksmith     any with a smithy      every one  the Anvil in each forge-front house (house model scan), one step out of the
 *                                                  forge's mouth facing the anvil
 * seller         squares, main streets  2 of 3     every built market stall (CapitalStreetLife STALL): behind the counter, facing out
 * carter         streets, squares       1 of 3     beside every built Cart / Wagon, on the street side, facing it
 * lamplighter    streets                6 pairs    two lamp posts (LAMP) 14-50 blocks apart on one level: walks between them
 * baker          common, craft          3          the step before a shop-front house's door (front SHOP), facing the street
 * butcher        common, east           3          same
 * tailor         noble, common, craft   3          same
 * innkeeper      common                 4          the step before any house door
 * scribe         scholar                3          same
 * apothecary     magic, scholar         3          same
 * fisher         harbour                6          the working quay's edge (water one block off), two steps in, facing the water
 * shipwright     harbour                3          same, three steps in
 * docker         harbour                5          a store's or hall's door step in the port to the nearest quay edge: walks between
 * stonemason     craft, east, outside   4          a street cell with a house wall beside it, facing the wall
 * watercarrier   common, slum           4          a 12-24 block straight street run: walks along it
 * sweeper        common, noble, east    5 (+2)     a straight street run (castle: the courtyard and outer bailey): walks along it
 * crier          common                 2          a square's cell
 * farmer         outside                4          grass or ground outside the wall
 * gardener       noble, common          3 + 3      a street cell beside a green (gardens); and 4 in the castle gardens (fixed)
 * castle (fixed plan coordinates; the castle is not hand-built yet, so these are guesses on the shaped ground, away from the court's
 *   and the guards' places in CapitalCourtSpawns / CapitalPatrols): caretaker x2 (routes), cleaner x2, cook x2, stable hand x2,
 *   gardener x4, laundress, candle keeper (route), woodcutter (route), sweeper x2 (routes).
 * </pre>
 */
final class CapitalWorkerSpawns {
    static final int PER_CHUNK = 6;

    /** A worker's place: job, gender, skin, stops (plan x, z) and the way to face at each (degrees). */
    record Spot(WorkerJob job, boolean female, int skin, int[][] stops, int[] yaws) {}

    private static final CapitalPlan PLAN = CapitalPlan.PLAN;
    private static final int STREET = PLAN.kinds.indexOf("street"), MAIN = PLAN.kinds.indexOf("main_street"), SQUARE = PLAN.kinds.indexOf("square"),
            BUILDING = PLAN.kinds.indexOf("building"), GREEN = PLAN.kinds.indexOf("green"), GROUND = PLAN.kinds.indexOf("ground"), WATER = PLAN.kinds.indexOf("water");

    private static long mix(long h) {
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        h *= 0xc4ceb9fe1a85ec53L;
        return h ^ h >>> 33;
    }

    private static long hash(long a, long b, long salt) {
        return mix(a * 73856093L ^ b * 19349663L ^ salt * 83492791L);
    }

    private static boolean street(int x, int z) {
        int k = PLAN.kind(x, z);
        return (k == STREET || k == MAIN || k == SQUARE) && !CapitalArena.plot(x, z) && !CapitalStables.plot(x, z) && !CapitalNobles.plot(x, z) && !CapitalSlum.plot(x, z) && !CapitalForecourt.plot(x, z); // the Arena's sand and the stables' court are no street
    }

    private static int yawOf(Direction d) {
        return (int) d.toYRot();
    }

    /** A candidate: plan x, z, yaw, and a district name. */
    private record Cand(int x, int z, int yaw, String district) {}

    private static final class Spots {
        static final List<Spot> ALL = new ArrayList<>();
        private static final List<int[]> TAKEN = new ArrayList<>();

        static {
            try {
                find();
            } catch (RuntimeException e) {
                com.mechanical.Mechanical.LOGGER.error("The Capital's worker spots could not be found", e);
            }
            ALL.sort(Comparator.comparingInt((Spot s) -> s.stops[0][0]).thenComparingInt(s -> s.stops[0][1]));
        }

        /** Takes up to count of the candidates, in hash order, no two within sep blocks of each other or of earlier workers. */
        static List<Cand> pick(List<Cand> from, int count, long salt, int sep) {
            List<Cand> sorted = new ArrayList<>(from);
            sorted.sort(Comparator.comparingLong((Cand c) -> hash(c.x, c.z, salt)));
            List<Cand> out = new ArrayList<>();
            for (Cand c : sorted) {
                if (out.size() >= count) break;
                boolean near = false;
                for (int[] t : TAKEN) if (Math.abs(t[0] - c.x) < sep && Math.abs(t[1] - c.z) < sep) near = true;
                if (near) continue;
                out.add(c);
                TAKEN.add(new int[] {c.x, c.z});
            }
            return out;
        }

        static void add(WorkerJob job, long h, int[][] stops, int[] yaws) {
            ALL.add(new Spot(job, (h >>> 7 & 1) != 0, (int) Math.floorMod(h >>> 11, WorkerJob.SKINS), stops, yaws));
        }

        static void single(WorkerJob job, List<Cand> cands, int count, int sep) {
            for (Cand c : pick(cands, count, job.ordinal() * 31L + 5, sep)) {
                long h = hash(c.x, c.z, job.ordinal());
                add(job, h, new int[][] {{c.x, c.z}}, new int[] {c.yaw});
            }
        }

        static boolean in(Cand c, String... districts) {
            for (String d : districts) if (c.district.equals(d)) return true;
            return false;
        }

        static void find() {
            CapitalHouses houses = CapitalHouses.HOUSES;
            // fixed castle staff first (so the street picks keep clear of them)
            castle();
            // blacksmiths: the anvil of every forge-front house
            for (CapitalHouses.House h : houses.houses) {
                if (CapitalHouses.spec(h).front() != CapitalKit.Front.FORGE) continue;
                CapitalHouses.Model m = CapitalHouses.build(h);
                int[] anvil = null;
                for (int a = 0; a < h.len() && anvil == null; a++)
                    for (int b = 0; b < h.wid() && anvil == null; b++) {
                        BlockState s = m.get(a, b, 1);
                        if (s != null && s.is(Blocks.ANVIL)) anvil = new int[] {a, b};
                    }
                if (anvil == null) continue;
                int x = h.ridgeX() ? h.x0() + anvil[0] : h.x1() - anvil[1], z = h.ridgeX() ? h.z0() + anvil[1] : h.z0() + anvil[0];
                Direction door = h.door();
                int sx = x + door.getStepX(), sz = z + door.getStepZ();
                if (PLAN.level(sx, sz) < 0) continue;
                long hh = hash(x, z, BLACKSMITH.ordinal());
                add(BLACKSMITH, hh, new int[][] {{sx, sz}}, new int[] {yawOf(door.getOpposite())});
            }
            // street life: sellers behind stalls, carters beside carts, lamplighters between lamp posts
            List<CapitalStreetLife.Prop> lamps = new ArrayList<>();
            for (CapitalStreetLife.Prop p : CapitalStreetLife.LIFE.props) {
                if (!CapitalStreetLife.LIFE.placed(p)) continue;
                long hh = mix(p.seed());
                switch (p.type()) {
                    case STALL -> {
                        if (Math.floorMod(hh >>> 20, 3) == 2) continue;
                        int[] c = CapitalStreetLife.cell(p, 2, 1);
                        add(SELLER, hh, new int[][] {{c[0], c[1]}}, new int[] {yawOf(p.in())});
                    }
                    case CART, WAGON -> {
                        if (Math.floorMod(hh >>> 24, 3) != 0) continue;
                        int[] c = CapitalStreetLife.cell(p, 1, p.type().depth);
                        add(CARTER, hh, new int[][] {{c[0], c[1]}}, new int[] {yawOf(p.wall())});
                    }
                    case LAMP -> lamps.add(p);
                    default -> { }
                }
            }
            int pairs = 0;
            List<CapitalStreetLife.Prop> sorted = new ArrayList<>(lamps);
            sorted.sort(Comparator.comparingLong(p -> hash(p.x(), p.z(), 99)));
            java.util.Set<CapitalStreetLife.Prop> used = new java.util.HashSet<>();
            for (CapitalStreetLife.Prop a : sorted) {
                if (pairs >= 6) break;
                if (used.contains(a)) continue;
                for (CapitalStreetLife.Prop b : sorted) {
                    int d = Math.abs(a.x() - b.x()) + Math.abs(a.z() - b.z());
                    if (a == b || used.contains(b) || d < 14 || d > 50 || PLAN.level(a.x(), a.z()) != PLAN.level(b.x(), b.z())) continue;
                    if (a.x() != b.x() && a.z() != b.z()) continue; // one straight street
                    int[] ca = CapitalStreetLife.cell(a, 0, 1), cb = CapitalStreetLife.cell(b, 0, 1);
                    used.add(a);
                    used.add(b);
                    pairs++;
                    add(LAMPLIGHTER, mix(a.seed()), new int[][] {{ca[0], ca[1]}, {cb[0], cb[1]}}, new int[] {yawOf(a.wall()), yawOf(b.wall())});
                    break;
                }
            }
            // door steps (shop fronts and any door), quay edges, street runs, squares, gardens, farmland
            List<Cand> shop = new ArrayList<>(), door = new ArrayList<>(), port = new ArrayList<>();
            for (CapitalHouses.House h : houses.houses) {
                int[] d = CapitalHouses.doorStep(h);
                if (!street(d[0], d[1]) || PLAN.level(d[0], d[1]) < 0) continue;
                Cand c = new Cand(d[0], d[1], yawOf(h.door()), h.district());
                door.add(c);
                if (CapitalHouses.spec(h).front() == CapitalKit.Front.SHOP) shop.add(c);
                if (h.use() == CapitalHouses.STORE || h.use() == CapitalHouses.HALL) port.add(c);
            }
            single(BAKER, filter(shop, "common", "craft"), 3, 24);
            single(BUTCHER, filter(shop, "common", "east"), 3, 24);
            single(TAILOR, filter(shop, "noble", "common", "craft"), 3, 24);
            single(INNKEEPER, filter(door, "common"), 4, 30);
            single(SCRIBE, filter(door, "scholar"), 3, 20);
            single(APOTHECARY, filter(door, "magic", "scholar"), 3, 20);
            List<Cand> quay = new ArrayList<>(), edge = new ArrayList<>();
            for (int z = PLAN.z0; z < PLAN.z0 + PLAN.height; z++)
                for (int x = PLAN.x0; x < PLAN.x0 + PLAN.width; x++) {
                    if (!houses.harbourQuay(x, z)) continue;
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        if (PLAN.kind(x + d.getStepX(), z + d.getStepZ()) != WATER) continue;
                        int ix = x - 2 * d.getStepX(), iz = z - 2 * d.getStepZ();
                        if (houses.harbourQuay(ix, iz)) quay.add(new Cand(ix, iz, yawOf(d), "harbour"));
                        int jx = x - 3 * d.getStepX(), jz = z - 3 * d.getStepZ();
                        if (houses.harbourQuay(jx, jz)) edge.add(new Cand(jx, jz, yawOf(d), "harbour"));
                        break;
                    }
                }
            single(FISHER, quay, 6, 14);
            single(SHIPWRIGHT, edge, 3, 24);
            // dockers: from a store's door to the quay's edge
            int dockers = 0;
            for (Cand p : pick(port, 12, DOCKER.ordinal(), 18)) {
                if (dockers >= 5) break;
                Cand best = null;
                int bd = Integer.MAX_VALUE;
                for (Cand q : quay) {
                    int d = Math.abs(q.x - p.x) + Math.abs(q.z - p.z);
                    if (d >= 8 && d <= 36 && d < bd && PLAN.level(q.x, q.z) == PLAN.level(p.x, p.z)) {
                        bd = d;
                        best = q;
                    }
                }
                if (best == null) continue;
                dockers++;
                add(DOCKER, hash(p.x, p.z, 7), new int[][] {{p.x, p.z}, {best.x, best.z}}, new int[] {p.yaw, best.yaw});
            }
            // street cells: masons (wall beside), gardens (green beside), squares, runs for sweepers and water carriers
            List<Cand> walls = new ArrayList<>(), gardens = new ArrayList<>(), squares = new ArrayList<>(), run = new ArrayList<>();
            for (int z = PLAN.z0; z < PLAN.z0 + PLAN.height; z += 2)
                for (int x = PLAN.x0; x < PLAN.x0 + PLAN.width; x += 2) {
                    int k = PLAN.kind(x, z);
                    if ((k != STREET && k != MAIN && k != SQUARE) || PLAN.level(x, z) < 0 || CapitalParade.in(x, z)) continue;
                    String dn = PLAN.districtName(x, z);
                    if (k == SQUARE && hash(x, z, 3) % 40 == 0) squares.add(new Cand(x, z, 0, dn));
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        int nk = PLAN.kind(x + d.getStepX(), z + d.getStepZ());
                        if (nk == BUILDING && street(x - d.getStepX(), z - d.getStepZ())) walls.add(new Cand(x, z, yawOf(d), dn));
                        if (nk == GREEN) gardens.add(new Cand(x, z, yawOf(d), dn));
                    }
                    if (k != SQUARE && hash(x, z, 5) % 30 == 0) run.add(new Cand(x, z, 0, dn));
                }
            single(STONEMASON, filter(walls, "craft", "east", "outside"), 4, 30);
            single(CRIER, filter(squares, "common"), 2, 40);
            single(GARDENER, filter(gardens, "noble"), 3, 30);
            single(GARDENER, filter(gardens, "common"), 3, 30);
            routes(WATERCARRIER, filter(run, "common", "slum"), 4, 12, 24);
            routes(SWEEPER, filter(run, "common", "noble", "east"), 5, 10, 18);
            List<Cand> farm = new ArrayList<>();
            for (int z = PLAN.z0; z < PLAN.z0 + PLAN.height; z += 3)
                for (int x = PLAN.x0; x < PLAN.x0 + PLAN.width; x += 3) {
                    int k = PLAN.kind(x, z);
                    if ((k == GREEN || k == GROUND) && PLAN.level(x, z) >= 0 && PLAN.districtName(x, z).equals("outside")) farm.add(new Cand(x, z, (int) (hash(x, z, 8) % 4) * 90, "outside"));
                }
            single(FARMER, farm, 4, 30);
        }

        static List<Cand> filter(List<Cand> l, String... districts) {
            List<Cand> out = new ArrayList<>();
            for (Cand c : l) if (in(c, districts)) out.add(c);
            return out;
        }

        /** A straight run of street from each candidate along x or z, len blocks (shortened to the street's end): a route there and back. */
        static void routes(WorkerJob job, List<Cand> from, int count, int min, int len) {
            int made = 0;
            List<Cand> sorted = new ArrayList<>(from);
            sorted.sort(Comparator.comparingLong((Cand c) -> hash(c.x, c.z, job.ordinal())));
            for (Cand c : sorted) {
                if (made >= count) break;
                boolean near = false;
                for (int[] t : TAKEN) if (Math.abs(t[0] - c.x) < 24 && Math.abs(t[1] - c.z) < 24) near = true;
                if (near) continue;
                for (Direction d : new Direction[] {Direction.EAST, Direction.SOUTH}) {
                    int n = 0, lv = PLAN.level(c.x, c.z);
                    while (n < len && street(c.x + d.getStepX() * (n + 1), c.z + d.getStepZ() * (n + 1)) && PLAN.level(c.x + d.getStepX() * (n + 1), c.z + d.getStepZ() * (n + 1)) == lv
                            && !CapitalParade.in(c.x + d.getStepX() * (n + 1), c.z + d.getStepZ() * (n + 1))) n++;
                    if (n < min) continue;
                    TAKEN.add(new int[] {c.x, c.z});
                    add(job, hash(c.x, c.z, 11), new int[][] {{c.x, c.z}, {c.x + d.getStepX() * n, c.z + d.getStepZ() * n}}, new int[] {yawOf(d), yawOf(d.getOpposite())});
                    made++;
                    break;
                }
            }
        }

        /** The castle's staff at fixed plan coordinates (one stop a post, more a route). */
        static void castle() {
            int S = 0, W = 90, N = 180, E = 270; // facing south, west, north, east (yaw)
            Object[][] c = {
                    {CARETAKER, new int[][] {{-262, -440}, {-262, -400}}, new int[] {W, W}},
                    {CARETAKER, new int[][] {{-232, -410}, {-200, -412}}, new int[] {S, S}},
                    {CLEANER, new int[][] {{-246, -440}}, new int[] {S}},
                    {CLEANER, new int[][] {{-205, -452}}, new int[] {S}},
                    {COOK, new int[][] {{-262, -420}}, new int[] {E}},
                    {COOK, new int[][] {{-268, -424}}, new int[] {E}},
                    {STABLEHAND, new int[][] {{-170, -420}}, new int[] {W}},
                    {STABLEHAND, new int[][] {{-165, -408}}, new int[] {W}},
                    {GARDENER, new int[][] {{-200, -395}}, new int[] {S}},
                    {GARDENER, new int[][] {{-250, -395}}, new int[] {S}},
                    {GARDENER, new int[][] {{-215, -385}}, new int[] {S}},
                    {GARDENER, new int[][] {{-180, -440}}, new int[] {W}},
                    {LAUNDRESS, new int[][] {{-275, -405}}, new int[] {E}},
                    {CANDLEKEEPER, new int[][] {{-236, -430}, {-226, -430}}, new int[] {N, N}},
                    {WOODCUTTER, new int[][] {{-270, -415}, {-250, -440}}, new int[] {E, E}},
                    {SWEEPER, new int[][] {{-220, -425}, {-245, -425}}, new int[] {S, S}},
                    {SWEEPER, new int[][] {{-195, -340}, {-170, -340}}, new int[] {S, S}}};
            for (Object[] o : c) {
                int[][] st = (int[][]) o[1];
                add((WorkerJob) o[0], hash(st[0][0], st[0][1], 77), st, (int[]) o[2]);
                TAKEN.add(new int[] {st[0][0], st[0][1]});
            }
        }
    }

    private static boolean in(BlockPos centre, int x, int z, ChunkPos c) {
        return (centre.getX() + x) >> 4 == c.x() && (centre.getZ() + z) >> 4 == c.z();
    }

    /** The first block over the paving at plan (x, z), or Integer.MIN_VALUE off the plan. */
    private static int floor(int base, int x, int z) {
        int l = PLAN.level(x, z);
        return l < 0 ? Integer.MIN_VALUE : base + l + CapitalStreetLife.lift(x, z) + 1;
    }

    /** The standing block near column (x, z) from floor y up out of the ground / down off the air: solid under, two free above, no fluid. */
    private static @Nullable BlockPos stand(ServerLevelAccessor level, int x, int z, int y) {
        BlockPos at = new BlockPos(x, y, z);
        for (int i = 0; i < 8 && !level.getBlockState(at).getCollisionShape(level, at).isEmpty(); i++) at = at.above();
        while (at.getY() > y - 6 && level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty() && level.getFluidState(at.below()).isEmpty()) at = at.below();
        boolean floor = !level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty();
        boolean free = level.getBlockState(at).getCollisionShape(level, at).isEmpty() && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty();
        return floor && free && level.getFluidState(at).isEmpty() ? at : null;
    }

    /** Sets the workers whose first stop lies in chunk c, as it is generated (each chunk once, so each worker once). */
    static void man(ServerLevelAccessor level, BlockPos centre, int base, ChunkPos c) {
        int n = 0;
        for (Spot s : Spots.ALL) {
            if (n >= PER_CHUNK) break;
            if (!in(centre, s.stops[0][0], s.stops[0][1], c)) continue;
            int y = floor(base, s.stops[0][0], s.stops[0][1]);
            if (y == Integer.MIN_VALUE) continue;
            BlockPos first = stand(level, centre.getX() + s.stops[0][0], centre.getZ() + s.stops[0][1], y);
            if (first == null) continue;
            List<BlockPos> stops = new ArrayList<>();
            List<Integer> yaws = new ArrayList<>();
            stops.add(first);
            yaws.add(s.yaws[0]);
            for (int i = 1; i < s.stops.length; i++) {
                int yy = floor(base, s.stops[i][0], s.stops[i][1]);
                if (yy == Integer.MIN_VALUE) break;
                stops.add(new BlockPos(centre.getX() + s.stops[i][0], yy, centre.getZ() + s.stops[i][1]));
                yaws.add(s.yaws[i]);
            }
            if (stops.size() != s.stops.length) continue;
            if (CapitalWorker.spawn(level, s.job, s.female, s.skin, stops, yaws) != null) n++;
        }
    }

    /** Takes away the workers that began in chunk c before /capital rebuild sets them again (found round their route, by where they began). */
    static void clear(ServerLevel level, BlockPos centre, ChunkPos c) {
        long key = c.pack();
        for (Spot s : Spots.ALL) {
            if (!in(centre, s.stops[0][0], s.stops[0][1], c)) continue;
            AABB box = new AABB(centre.getX() + s.stops[0][0] - 60, level.getMinY(), centre.getZ() + s.stops[0][1] - 60, centre.getX() + s.stops[0][0] + 61, level.getMaxY() + 1,
                    centre.getZ() + s.stops[0][1] + 61);
            level.getEntitiesOfClass(CapitalWorker.class, box, w -> w.origin == key).forEach(Entity::discard);
        }
    }

    private CapitalWorkerSpawns() {}
}
