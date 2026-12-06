package com.mechanical.capital;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * The Capital's ordinary houses (docs/capital-plan.md, step 5): each plot of a district with a style is split into
 * houses, found once from the plan alone, and every chunk writes its own columns of them ({@link #shape}), like the bridges.
 * <p>
 * Packing: the plot less its 1-block border, from its north-west, the largest of a few random footprints that fits at
 * each free block, a 2-block alley round each house (room for both eaves); what is left is yard. A house's door faces the side nearest ground off the plot (the street or quay), and its ridge runs along that wall.
 * <p>
 * Each house is built once into a small model ({@link #build}) in its own frame (ridge along +a, east), in layers: a
 * stone ground floor with quoins and a framed door, timber-framed floors over it (jettied out over the street on carved
 * brackets when the door faces one), windows with open shutters and sills, a steep or plain gable roof of stairs over
 * full blocks with a second material mixed in, barge boards of light wood framing the gables, dormers or a cross gable on
 * the slopes, a chimney with a collar and a smoking campfire, then vines, barrels, flower pots and lanterns. Warehouses
 * are wide halls of stone with double doors and a hoist beam over a loft door.
 */
final class CapitalHouses {
    private static final CapitalPlan PLAN = CapitalPlan.PLAN;
    private static final int MIN = 6, ALLEY = 2;

    /** Materials of one house. */
    record Look(BlockState frame, BlockState stone, BlockState quoin, BlockState infill, BlockState floor, BlockState roofStairs, BlockState roofFull,
                BlockState altStairs, BlockState altFull, BlockState trimStairs, BlockState trimSlab, BlockState trapdoor, BlockState door, BlockState chimney) {}

    /**
     * A house on plan blocks x0..x1, z0..z1 (inclusive) at plan level {@code level}: its ridge along x or z, floors of
     * {@code storey} blocks, the door's wall (a world direction out of it), jettied over it or not, roof pitch (1 or 2
     * blocks up per block in), a chimney or not, its gable to the door's side (a store on the quay, with a hoist) or its eaves.
     */
    record House(int x0, int z0, int x1, int z1, int level, boolean ridgeX, int floors, int storey, Direction door, boolean wide, boolean jetty,
                 int pitch, boolean chimney, boolean gable, int use, int party, long seed, Look look) {
        /** Whether it is a place of work (the harbour's): no flower pots, benches or dormers. */
        boolean work() {
            return use != HOME;
        }

        /** How many doors wide its door is: a warehouse's and a quay-front store's double. */
        int doors() {
            return wide || gable ? 2 : 1;
        }

        int len() {
            return ridgeX ? x1 - x0 + 1 : z1 - z0 + 1;
        }

        int wid() {
            return ridgeX ? z1 - z0 + 1 : x1 - x0 + 1;
        }

        /** The door's wall in the house's own frame (ridge along east). */
        Direction localDoor() {
            return ridgeX ? door : door.getCounterClockWise();
        }
    }

    final List<House> houses = new ArrayList<>();
    private static final int STREET = PLAN.kinds.indexOf("street"), MAIN = PLAN.kinds.indexOf("main_street"), SQUARE = PLAN.kinds.indexOf("square"),
            QUAY = PLAN.kinds.indexOf("quay"), GROUND = PLAN.kinds.indexOf("ground"), BUILDING = PLAN.kinds.indexOf("building");
    /** Districts with no ordinary houses: the castle and the magic hill are built by hand. */
    private static final Set<String> UNBUILT = Set.of("castle", "magic", "outside");
    /** How far in from the wall's line houses keep (the wall walk's foot, its towers). */
    private static final int WALL_KEEP = 14;
    /** Per plan block: built land (a city block's ground, houses and yards), and the house standing there (index + 1, 0 none). */
    private final boolean[] built;
    private final int[] occ;
    /** Per plan block: blocks to the nearest street, square or quay (capped). */
    private final byte[] street;
    /** Per plan block: the harbour's working quay along its basin, paved, kept clear of houses (the plan draws none there). */
    private final boolean[] quay;
    /** Per plan block: blocks to the harbour's quay (capped), so the land behind it is the harbour's, whatever the plan's district. */
    private final byte[] port;
    /** How far in from the harbour's quay the land is the port's: stores, halls, sheds and workshops, nobody living there. */
    private static final int PORT = 40;
    /** How far the harbour's quay runs in from the water. */
    private static final int QUAY_WIDTH = 9;
    /** Houses by 16-block plan cell their footprint or overhang reaches. */
    private final Map<Long, List<House>> index = new java.util.HashMap<>();

    private int at(int x, int z) {
        int i = x - PLAN.x0, j = z - PLAN.z0;
        return i < 0 || j < 0 || i >= PLAN.width || j >= PLAN.height ? -1 : j * PLAN.width + i;
    }

    private CapitalHouses() {
        long t0 = System.nanoTime();
        int w = PLAN.width, h = PLAN.height, n = w * h;
        boolean[] reserved = landmarkPlots();
        quay = harbourQuay(reserved);
        port = portDistance();
        street = streetDistance();
        built = new boolean[n];
        occ = new int[n];
        for (int k = 0; k < n; k++) built[k] = !quay[k] && buildable(PLAN.x0 + k % w, PLAN.z0 + k / w, reserved[k]);
        // city blocks: connected built land on one level, each filled from its streets inwards
        boolean[] seen = new boolean[n];
        int[] queue = new int[n];
        for (int s = 0; s < n; s++) {
            if (seen[s] || !built[s]) continue;
            int lv = PLAN.level(PLAN.x0 + s % w, PLAN.z0 + s / w), head = 0, tail = 0;
            queue[tail++] = s;
            seen[s] = true;
            while (head < tail) {
                int k = queue[head++], x = k % w;
                for (int m : new int[] {x > 0 ? k - 1 : -1, x < w - 1 ? k + 1 : -1, k - w, k + w})
                    if (m >= 0 && m < n && !seen[m] && built[m] && PLAN.level(PLAN.x0 + m % w, PLAN.z0 + m / w) == lv) {
                        seen[m] = true;
                        queue[tail++] = m;
                    }
            }
            int[] cells = java.util.Arrays.copyOf(queue, tail);
            if (tail >= MIN * MIN) block(cells);
        }
        for (int i = 0; i < houses.size(); i++) houses.set(i, withParty(houses.get(i), i + 1));
        for (House hs : houses)
            for (int cx = (hs.x0() - Model.PAD) >> 4; cx <= (hs.x1() + Model.PAD) >> 4; cx++)
                for (int cz = (hs.z0() - Model.PAD) >> 4; cz <= (hs.z1() + Model.PAD) >> 4; cz++)
                    index.computeIfAbsent((long) cx << 32 ^ (cz & 0xffffffffL), q -> new ArrayList<>()).add(hs);
        com.mechanical.Mechanical.LOGGER.info("The Capital's houses: {} laid out in {} ms", houses.size(), (System.nanoTime() - t0) / 1_000_000);
    }

    /** Distance in blocks from every plan block to the nearest street, square or quay, capped at 100. */
    private byte[] streetDistance() {
        int w = PLAN.width, h = PLAN.height, n = w * h;
        byte[] d = new byte[n];
        java.util.Arrays.fill(d, (byte) 100);
        int[] queue = new int[n];
        int head = 0, tail = 0;
        for (int k = 0; k < n; k++) {
            int kind = PLAN.kind(PLAN.x0 + k % w, PLAN.z0 + k / w);
            if (kind == STREET || kind == MAIN || kind == SQUARE || kind == QUAY || quay[k]) {
                d[k] = 0;
                queue[tail++] = k;
            }
        }
        while (head < tail) {
            int k = queue[head++], x = k % w;
            if (d[k] >= 99) continue;
            for (int m : new int[] {x > 0 ? k - 1 : -1, x < w - 1 ? k + 1 : -1, k - w, k + w})
                if (m >= 0 && m < n && d[m] > d[k] + 1) {
                    d[m] = (byte) (d[k] + 1);
                    queue[tail++] = m;
                }
        }
        return d;
    }

    /** The harbour's quay: open land in the harbour within QUAY_WIDTH of its water (not the river's, which has the plan's quays). */
    private static boolean[] harbourQuay(boolean[] reserved) {
        int w = PLAN.width, n = w * PLAN.height;
        int water = PLAN.kinds.indexOf("water"), pier = PLAN.kinds.indexOf("pier");
        byte[] d = new byte[n];
        java.util.Arrays.fill(d, (byte) 100);
        int[] queue = new int[n];
        int head = 0, tail = 0;
        for (int k = 0; k < n; k++) {
            int kind = PLAN.kind(PLAN.x0 + k % w, PLAN.z0 + k / w);
            if (kind == water || kind == pier) {
                d[k] = 0;
                queue[tail++] = k;
            }
        }
        boolean[] out = new boolean[n];
        while (head < tail) {
            int k = queue[head++], x = k % w;
            if (d[k] >= QUAY_WIDTH) continue;
            for (int m : new int[] {x > 0 ? k - 1 : -1, x < w - 1 ? k + 1 : -1, k - w, k + w}) {
                if (m < 0 || m >= n || d[m] <= d[k] + 1) continue;
                int mx = PLAN.x0 + m % w, mz = PLAN.z0 + m / w, kind = PLAN.kind(mx, mz), pd = PLAN.plotDistrict(mx, mz);
                boolean harbour = "harbour".equals(PLAN.districtName(mx, mz)) || pd >= 0 && "harbour".equals(PLAN.districts.get(pd));
                if ((kind != GROUND && kind != BUILDING) || reserved[m] || !harbour || PLAN.level(mx, mz) != 0) continue;
                d[m] = (byte) (d[k] + 1);
                out[m] = true;
                queue[tail++] = m;
            }
        }
        return out;
    }

    private byte[] portDistance() {
        int w = PLAN.width, n = w * PLAN.height;
        byte[] d = new byte[n];
        java.util.Arrays.fill(d, (byte) 100);
        int[] queue = new int[n];
        int head = 0, tail = 0;
        for (int k = 0; k < n; k++)
            if (quay[k]) {
                d[k] = 0;
                queue[tail++] = k;
            }
        while (head < tail) {
            int k = queue[head++], x = k % w;
            if (d[k] >= PORT) continue;
            for (int m : new int[] {x > 0 ? k - 1 : -1, x < w - 1 ? k + 1 : -1, k - w, k + w})
                if (m >= 0 && m < n && d[m] > d[k] + 1 && PLAN.kind(PLAN.x0 + m % w, PLAN.z0 + m / w) != PLAN.kinds.indexOf("water")) {
                    d[m] = (byte) (d[k] + 1);
                    queue[tail++] = m;
                }
        }
        return d;
    }

    /** Whether (x, z) is the port's land: within PORT of the harbour's quay, or the plan's harbour district. */
    boolean port(int x, int z) {
        int k = at(x, z);
        return k >= 0 && (port[k] <= PORT || "harbour".equals(PLAN.districtName(x, z)));
    }

    /** Whether (x, z) is the harbour's quay (paved, worked, no houses). */
    boolean harbourQuay(int x, int z) {
        int k = at(x, z);
        return k >= 0 && quay[k];
    }

    /** Whether (x, z) is any quay: the plan's along the river or the harbour's. */
    boolean anyQuay(int x, int z) {
        int k = at(x, z);
        return k >= 0 && (quay[k] || PLAN.kind(x, z) == QUAY);
    }

    /** The plots a landmark stands on: kept for its own building, not split into houses. */
    private static boolean[] landmarkPlots() {
        int w = PLAN.width, n = w * PLAN.height;
        boolean[] out = new boolean[n];
        int[] queue = new int[n];
        for (CapitalPlan.Landmark l : PLAN.landmarks) {
            int s = (l.z() - PLAN.z0) * w + l.x() - PLAN.x0;
            if (s < 0 || s >= n || out[s] || PLAN.kind(l.x(), l.z()) != BUILDING) continue;
            int head = 0, tail = 0;
            queue[tail++] = s;
            out[s] = true;
            while (head < tail) {
                int k = queue[head++], x = k % w;
                for (int m : new int[] {x > 0 ? k - 1 : -1, x < w - 1 ? k + 1 : -1, k - w, k + w})
                    if (m >= 0 && m < n && !out[m] && PLAN.kind(PLAN.x0 + m % w, PLAN.z0 + m / w) == BUILDING) {
                        out[m] = true;
                        queue[tail++] = m;
                    }
            }
        }
        return out;
    }

    /**
     * Whether plan block (x, z) is land a city block may cover: open ground or a plot (not parks, streets or water), in a
     * district with houses, clear of the wall, of banks between levels and of landmark plots.
     */
    private static boolean buildable(int x, int z, boolean reserved) {
        int kind = PLAN.kind(x, z);
        if (reserved || kind != GROUND && kind != BUILDING || PLAN.level(x, z) < 0 || UNBUILT.contains(PLAN.districtName(x, z))) return false;
        int pd = PLAN.plotDistrict(x, z);
        if (pd >= 0 && UNBUILT.contains(PLAN.districts.get(pd))) return false;
        if (PLAN.radiusAt(Math.atan2(z, x)) - Math.hypot(x, z) < WALL_KEEP) return false;
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) if (CapitalRelief.RELIEF_MAP.onBank(x + dx, z + dz)) return false;
        return true;
    }

    private boolean free(int x, int z) {
        int k = at(x, z);
        return k >= 0 && built[k] && occ[k] == 0;
    }

    private boolean house(int x, int z) {
        int k = at(x, z);
        return k >= 0 && occ[k] != 0;
    }

    /**
     * Fills a city block: first rows of houses along its streets, each house's front on the street and its ridge along
     * it, neighbours wall to wall; then the inside, houses with a 2-block alley round them; the rest is yard.
     */
    private void block(int[] cells) {
        int w = PLAN.width;
        Random rng = new Random(cells[0] * 341873128712L);
        record Front(int x, int z, Direction out, boolean quay) {}
        List<Front> fronts = new ArrayList<>();
        for (int k : cells) {
            if (street[k] != 1) continue;
            int x = PLAN.x0 + k % w, z = PLAN.z0 + k / w;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int m = at(x + d.getStepX(), z + d.getStepZ());
                if (m >= 0 && street[m] == 0) {
                    fronts.add(new Front(x, z, d, anyQuay(x + d.getStepX(), z + d.getStepZ())));
                    break;
                }
            }
        }
        // along each street in order: rows run clockwise of the way out (a street to the north: west to east)
        fronts.sort(java.util.Comparator.<Front>comparingInt(f -> f.out().ordinal()).thenComparingInt(f -> {
            Direction al = f.out().getClockWise();
            return -(f.x() * f.out().getStepX() + f.z() * f.out().getStepZ()) * 4096 + f.x() * al.getStepX() + f.z() * al.getStepZ();
        }));
        String district = PLAN.districtName(PLAN.x0 + cells[0] % w, PLAN.z0 + cells[0] / w);
        for (Front f : fronts) {
            if (!free(f.x(), f.z())) continue;
            Direction in = f.out().getOpposite(), al = f.out().getClockWise();
            // a store on the harbour's quay: narrow to the water and deep; the row's fronts stand back by 0 to 2, not in a line
            boolean store = f.quay() && port(f.x(), f.z());
            int inset = store ? rng.nextInt(3) : rng.nextInt(4) == 0 ? 1 : 0;
            int fx0 = f.x() + in.getStepX() * inset, fz0 = f.z() + in.getStepZ() * inset;
            if (!free(fx0, fz0)) continue;
            int tw = store ? 7 + rng.nextInt(5) : 7 + rng.nextInt(6), td = store ? 11 + rng.nextInt(5) : 8 + rng.nextInt(5), wd = 0, dd = td;
            for (int t = 0; t < tw; t++) { // how deep each block along the front may go
                int fx = fx0 + al.getStepX() * t, fz = fz0 + al.getStepZ() * t, dep = 0;
                while (dep < td && free(fx + in.getStepX() * dep, fz + in.getStepZ() * dep)) dep++;
                if (dep < MIN) break;
                wd = t + 1;
                dd = Math.min(dd, dep);
            }
            for (; wd >= MIN; wd--) {
                int[] r = rect(fx0, fz0, al, in, wd, dd);
                if (spaced(r, f.out(), store)) {
                    place(r, f.out(), district, rng, true, store);
                    break;
                }
            }
        }
        // the inside of a deep block
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (int k : cells) {
            minX = Math.min(minX, k % w);
            maxX = Math.max(maxX, k % w);
            minZ = Math.min(minZ, k / w);
            maxZ = Math.max(maxZ, k / w);
        }
        for (int z = PLAN.z0 + minZ; z <= PLAN.z0 + maxZ; z++)
            for (int x = PLAN.x0 + minX; x <= PLAN.x0 + maxX; x++) {
                if (!free(x, z) || near(x, z, ALLEY)) continue;
                int a = 9 + rng.nextInt(6), b = 8 + rng.nextInt(4);
                int[] best = null;
                for (int[] fdim : new int[][] {{a, b}, {b, a}})
                    for (int u = fdim[0]; u >= MIN && best == null; u--)
                        for (int v = fdim[1]; v >= MIN; v--) {
                            int[] r = {x, z, x + u - 1, z + v - 1};
                            if (clear(r)) {
                                best = r;
                                break;
                            }
                        }
                if (best == null) continue;
                Direction door = doorSide(best);
                if (spaced(best, door, false)) place(best, door, district, rng, false, false);
            }
    }

    /** The plan box x0, z0, x1, z1 of the rect wd along al from (x, z) and dd deep along in. */
    private static int[] rect(int x, int z, Direction al, Direction in, int wd, int dd) {
        int xa = x + al.getStepX() * (wd - 1) + in.getStepX() * (dd - 1), za = z + al.getStepZ() * (wd - 1) + in.getStepZ() * (dd - 1);
        return new int[] {Math.min(x, xa), Math.min(z, za), Math.max(x, xa), Math.max(z, za)};
    }

    private boolean clear(int[] r) {
        for (int x = r[0]; x <= r[2]; x++)
            for (int z = r[1]; z <= r[3]; z++) if (!free(x, z)) return false;
        return true;
    }

    /** Whether a house stands within d of (x, z). */
    private boolean near(int x, int z, int d) {
        for (int dx = -d; dx <= d; dx++)
            for (int dz = -d; dz <= d; dz++) if (house(x + dx, z + dz)) return true;
        return false;
    }

    /**
     * Whether a house on r with its door facing {@code door} keeps its distance: nothing within 2 of its front and back
     * (eaves, the jetty), and at each gable end either a neighbour wall to wall or 2 clear blocks (both barge boards).
     */
    private boolean spaced(int[] r, Direction door, boolean gable) {
        if (!clear(r)) return false;
        boolean alongX = (door.getAxis() == Direction.Axis.Z) != gable; // the ridge runs along x
        for (int t = 1; t <= 2; t++) {
            for (int x = r[0] - 2; x <= r[2] + 2; x++)
                if (alongX ? house(x, r[1] - t) || house(x, r[3] + t) : false) return false;
            for (int z = r[1] - 2; z <= r[3] + 2; z++)
                if (!alongX && (house(r[0] - t, z) || house(r[2] + t, z))) return false;
        }
        // the gable ends
        for (int side = 0; side < 2; side++) {
            boolean wall = false, gap1 = false;
            int len = alongX ? r[3] - r[1] + 1 : r[2] - r[0] + 1;
            for (int t = 0; t < len; t++) {
                int x1 = alongX ? (side == 0 ? r[0] - 1 : r[2] + 1) : r[0] + t, z1 = alongX ? r[1] + t : (side == 0 ? r[1] - 1 : r[3] + 1);
                int x2 = alongX ? (side == 0 ? r[0] - 2 : r[2] + 2) : x1, z2 = alongX ? z1 : (side == 0 ? r[1] - 2 : r[3] + 2);
                if (house(x1, z1)) wall = true;
                else if (house(x2, z2)) gap1 = true;
            }
            if (gap1) return false;
        }
        return true;
    }

    /** The side of r nearest a street: its door's wall. */
    private Direction doorSide(int[] r) {
        Direction best = Direction.NORTH;
        double bd = Double.MAX_VALUE;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            double sum = 0;
            int cnt = 0;
            boolean z = d.getAxis() == Direction.Axis.Z;
            for (int t = z ? r[0] : r[1]; t <= (z ? r[2] : r[3]); t++) {
                int x = z ? t : d == Direction.EAST ? r[2] + 1 : r[0] - 1, zz = z ? (d == Direction.SOUTH ? r[3] + 1 : r[1] - 1) : t;
                int k = at(x, zz);
                sum += k < 0 ? 100 : street[k];
                cnt++;
            }
            if (sum / cnt < bd) {
                bd = sum / cnt;
                best = d;
            }
        }
        return best;
    }

    private void place(int[] r, Direction door, String district, Random rng, boolean onStreet, boolean store) {
        if (port((r[0] + r[2]) / 2, (r[1] + r[3]) / 2)) district = "harbour"; // the port's land, whatever the drawing coloured it
        House hs = house(r[0], r[1], r[2], r[3], district, door, onStreet, store, rng);
        houses.add(hs);
        for (int x = r[0]; x <= r[2]; x++)
            for (int z = r[1]; z <= r[3]; z++) occ[at(x, z)] = houses.size();
    }

    /** House i with its party walls: the sides another house stands against. */
    private House withParty(House hs, int id) {
        int mask = 0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            boolean z = d.getAxis() == Direction.Axis.Z;
            for (int t = z ? hs.x0() : hs.z0(); t <= (z ? hs.x1() : hs.z1()); t++) {
                int x = z ? t : d == Direction.EAST ? hs.x1() + 1 : hs.x0() - 1, zz = z ? (d == Direction.SOUTH ? hs.z1() + 1 : hs.z0() - 1) : t;
                int k = at(x, zz);
                if (k >= 0 && occ[k] != 0 && occ[k] != id) mask |= 1 << d.get2DDataValue();
            }
        }
        return new House(hs.x0(), hs.z0(), hs.x1(), hs.z1(), hs.level(), hs.ridgeX(), hs.floors(), hs.storey(), hs.door(), hs.wide(), hs.jetty(),
                hs.pitch(), hs.chimney(), hs.gable(), hs.use(), mask, hs.seed(), hs.look());
    }

    private static final int MIN_FLOORS = 1;
    /** What a house is for: a home, or in the harbour (where nobody lives) a store on the quay, a hall, an open shed, a workshop. */
    static final int HOME = 0, STORE = 1, HALL = 2, SHED = 3, WORKSHOP = 4;

    private static House house(int x0, int z0, int x1, int z1, String district, Direction door, boolean onStreet, boolean store, Random rng) {
        int sx = x1 - x0 + 1, sz = z1 - z0 + 1;
        boolean harbour = district.equals("harbour");
        int use = !harbour ? HOME : store ? STORE : Math.min(sx, sz) >= 9 && rng.nextInt(3) > 0 ? HALL
                : Math.min(sx, sz) <= 8 && rng.nextBoolean() ? SHED : WORKSHOP;
        boolean wide = use == HALL;
        int[] choice = switch (district) {
            case "common" -> new int[] {2, 3, 3, 3, 4};
            case "slum" -> new int[] {1, 2, 2};
            case "noble" -> new int[] {2, 3, 3};
            default -> new int[] {2, 2, 3, 3};
        };
        int floors = wide ? 1 + rng.nextInt(2) : use == SHED ? 1 : use == WORKSHOP ? 1 + rng.nextInt(2) : choice[rng.nextInt(choice.length)];
        if (!onStreet) floors = Math.max(MIN_FLOORS, floors - 1); // the inside of a block is lower
        if (Math.min(sx, sz) < 7) floors = Math.min(floors, 2); // a narrow house of three floors stands like a tower
        int storey = wide ? (floors == 1 ? 6 : 5) : use == WORKSHOP && floors == 1 ? 5 : 4;
        // the ridge runs along the door's wall, so the house shows its breadth and eaves to the street, not a narrow gable
        // a store on the quay turns its gable to the water, three or four floors under a steep roof, a hoist in its peak
        if (store) {
            wide = false;
            floors = 3 + rng.nextInt(2);
            storey = 4;
        }
        boolean ridgeX = (door.getAxis() == Direction.Axis.Z) != store;
        int span = ridgeX ? sz : sx;
        int pitch = store ? (span > 11 ? 1 : 2) : wide || span > 11 ? 1 : floors == 1 || rng.nextInt(3) > 0 ? 2 : 1;
        if (use == SHED || use == WORKSHOP) pitch = 1;
        boolean jetty = use == HOME && floors >= 2 && onStreet;
        boolean chimney = use == WORKSHOP || use == HOME && rng.nextInt(3) < 2 || use == STORE && rng.nextInt(4) == 0;
        return new House(x0, z0, x1, z1, PLAN.level(x0, z0), ridgeX, floors, storey, door, wide, jetty, pitch, chimney,
                store, use, 0, rng.nextLong(), look(district, use != HOME, rng));
    }
    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    private static Look look(String district, boolean wide, Random rng) {
        // harbour: dark timber over stone, white plaster or planks, dark slate, wood or brick roofs edged in light wood
        BlockState frame = s(rng.nextInt(3) == 0 ? Blocks.SPRUCE_LOG : Blocks.DARK_OAK_LOG);
        BlockState[] infills = {s(Blocks.CALCITE), s(Blocks.CALCITE), s(Blocks.SPRUCE_PLANKS), s(Blocks.OAK_PLANKS), s(Blocks.STRIPPED_BIRCH_WOOD)};
        BlockState infill = wide ? s(Blocks.SPRUCE_PLANKS) : infills[rng.nextInt(infills.length)];
        if (frame.is(Blocks.SPRUCE_LOG) && infill.is(Blocks.SPRUCE_PLANKS)) infill = s(Blocks.CALCITE); // a frame that shows
        BlockState[][] roofs = {
                {s(Blocks.DEEPSLATE_TILE_STAIRS), s(Blocks.DEEPSLATE_TILES), s(Blocks.COBBLED_DEEPSLATE_STAIRS), s(Blocks.COBBLED_DEEPSLATE)},
                {s(Blocks.DEEPSLATE_TILE_STAIRS), s(Blocks.DEEPSLATE_TILES), s(Blocks.DEEPSLATE_BRICK_STAIRS), s(Blocks.DEEPSLATE_BRICKS)},
                {s(Blocks.DARK_OAK_STAIRS), s(Blocks.DARK_OAK_PLANKS), s(Blocks.SPRUCE_STAIRS), s(Blocks.SPRUCE_PLANKS)},
                {s(Blocks.SPRUCE_STAIRS), s(Blocks.SPRUCE_PLANKS), s(Blocks.DARK_OAK_STAIRS), s(Blocks.DARK_OAK_PLANKS)},
                {s(Blocks.BRICK_STAIRS), s(Blocks.BRICKS), s(Blocks.MUD_BRICK_STAIRS), s(Blocks.MUD_BRICKS)},
                {s(Blocks.MANGROVE_STAIRS), s(Blocks.MANGROVE_PLANKS), s(Blocks.BRICK_STAIRS), s(Blocks.BRICKS)}};
        BlockState[] roof = roofs[rng.nextInt(roofs.length)];
        boolean woodRoof = roof[1].is(Blocks.DARK_OAK_PLANKS) || roof[1].is(Blocks.SPRUCE_PLANKS);
        // barge boards and shutters in a wood lighter than the roof
        boolean oak = woodRoof || rng.nextBoolean();
        BlockState trimStairs = s(oak ? Blocks.OAK_STAIRS : Blocks.SPRUCE_STAIRS), trimSlab = s(oak ? Blocks.OAK_SLAB : Blocks.SPRUCE_SLAB);
        BlockState trapdoor = s(oak ? Blocks.OAK_TRAPDOOR : Blocks.SPRUCE_TRAPDOOR);
        BlockState stone = s(wide || rng.nextBoolean() ? Blocks.COBBLESTONE : Blocks.STONE_BRICKS);
        BlockState quoin = s(stone.is(Blocks.COBBLESTONE) ? Blocks.STONE_BRICKS : Blocks.POLISHED_ANDESITE);
        BlockState chimney = s(new Block[] {Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.COBBLESTONE}[rng.nextInt(3)]);
        return new Look(frame, stone, quoin, infill, s(Blocks.SPRUCE_PLANKS), roof[0], roof[1], roof[2], roof[3], trimStairs, trimSlab, trapdoor,
                s(frame.is(Blocks.DARK_OAK_LOG) ? Blocks.DARK_OAK_DOOR : Blocks.SPRUCE_DOOR), chimney);
    }

    private static final SimplexNoise YARD = new SimplexNoise(net.minecraft.util.RandomSource.create(2411));

    /** The ground of a styled district's plot where no house stands: trodden earth, gravel and mud for the harbour. */
    static BlockState yard(int x, int z) {
        double n = YARD.get(x / 6.0, z / 6.0) + (CapitalRelief.hash(x, z) - 0.5) * 0.5;
        return (n > 0.45 ? Blocks.GRAVEL : n < -0.4 ? Blocks.COARSE_DIRT : Blocks.PACKED_MUD).defaultBlockState();
    }

    /** Whether plan block (x, z) is a city block's land: houses and their yards. */
    boolean built(int x, int z) {
        int k = at(x, z);
        return k >= 0 && built[k];
    }

    // ---- writing ----

    /** Models built lately: a house spans a few chunks, generated near each other in time. */
    private final Map<House, Model> models = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<House, Model> e) {
            return size() > 96;
        }
    };

    private Model model(House h) {
        synchronized (models) {
            Model m = models.get(h);
            if (m != null) return m;
        }
        Model m = build(h);
        synchronized (models) {
            models.put(h, m);
        }
        return m;
    }

    /** Writes chunk c's columns of every house, the Capital's middle at centre, its river's surface at base. */
    void shape(WorldGenLevel level, ChunkPos c, BlockPos centre, int base) {
        int px0 = c.getMinBlockX() - centre.getX(), pz0 = c.getMinBlockZ() - centre.getZ(), px1 = px0 + 15, pz1 = pz0 + 15;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int pad = Model.PAD;
        java.util.Set<House> done = new java.util.HashSet<>();
        for (int cx = px0 >> 4; cx <= px1 >> 4; cx++)
            for (int cz = pz0 >> 4; cz <= pz1 >> 4; cz++)
                for (House h : index.getOrDefault((long) cx << 32 ^ (cz & 0xffffffffL), List.of())) {
            if (!done.add(h)) continue;
            if (h.x1() + pad < px0 || h.x0() - pad > px1 || h.z1() + pad < pz0 || h.z0() - pad > pz1) continue;
            Model m = model(h);
            int s = base + h.level();
            for (int x = Math.max(px0, h.x0() - pad); x <= Math.min(px1, h.x1() + pad); x++)
                for (int z = Math.max(pz0, h.z0() - pad); z <= Math.min(pz1, h.z1() + pad); z++) {
                    int a = h.ridgeX() ? x - h.x0() : z - h.z0(), b = h.ridgeX() ? z - h.z0() : h.x1() - x;
                    for (int y = 0; y < m.ny; y++) {
                        BlockState st = m.get(a, b, y);
                        if (st == null) continue;
                        if (!h.ridgeX()) st = st.rotate(Rotation.CLOCKWISE_90);
                        level.setBlock(p.set(centre.getX() + x, s + y, centre.getZ() + z), st, Block.UPDATE_CLIENTS);
                    }
                }
        }
    }

    /** A house's blocks in its own frame: a along the ridge (east), b across (south), y over its ground block; null leaves the world's. */
    static final class Model {
        static final int PAD = 4;
        final int len, wid, ny;
        private final BlockState[] cells;

        Model(int len, int wid, int ny) {
            this.len = len;
            this.wid = wid;
            this.ny = ny;
            cells = new BlockState[(len + 2 * PAD) * (wid + 2 * PAD) * ny];
        }

        private int idx(int a, int b, int y) {
            if (a < -PAD || a >= len + PAD || b < -PAD || b >= wid + PAD || y < 0 || y >= ny) return -1;
            return ((a + PAD) * (wid + 2 * PAD) + b + PAD) * ny + y;
        }

        void put(int a, int b, int y, BlockState s) {
            int i = idx(a, b, y);
            if (i >= 0) cells[i] = s;
        }

        /** Puts s only where nothing is yet. */
        void add(int a, int b, int y, BlockState s) {
            int i = idx(a, b, y);
            if (i >= 0 && cells[i] == null) cells[i] = s;
        }

        @Nullable BlockState get(int a, int b, int y) {
            int i = idx(a, b, y);
            return i < 0 ? null : cells[i];
        }
    }

    // ---- building ----

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final Block[] POTS = {Blocks.POTTED_RED_TULIP, Blocks.POTTED_POPPY, Blocks.POTTED_FERN, Blocks.POTTED_CORNFLOWER, Blocks.POTTED_AZURE_BLUET,
            Blocks.POTTED_DANDELION};

    /** A rectangle of the house's frame, a0..a1 along, b0..b1 across (inclusive). */
    private record Rect(int a0, int a1, int b0, int b1) {
        boolean edge(int a, int b) {
            return a == a0 || a == a1 || b == b0 || b == b1;
        }

        int la() {
            return a1 - a0 + 1;
        }

        int lb() {
            return b1 - b0 + 1;
        }
    }

    /** Builds house h's model. */
    static Model build(House h) {
        return new Builder(h).build();
    }

    private static final class Builder {
        final House h;
        final Look k;
        final Random r;
        final int L, W, st, H, p;
        final Direction door;
        final Rect g, u;
        final Model m;
        /** Along the door's wall: where the door is (its first block), and the post spacing of the frame. */
        final int doorPos, sp;
        /** Which sides of the door have a lantern (bit 1 left, 2 right), and what stands by it. */
        final int lamps, porch;

        Builder(House h) {
            this.h = h;
            k = h.look();
            r = new Random(h.seed());
            L = h.len();
            W = h.wid();
            st = h.storey();
            H = h.floors() * st;
            p = h.pitch();
            door = h.localDoor();
            g = new Rect(0, L - 1, 0, W - 1);
            int a0 = 0, a1 = L - 1, b0 = 0, b1 = W - 1;
            if (h.jetty()) switch (door) {
                case EAST -> a1++;
                case WEST -> a0--;
                case SOUTH -> b1++;
                default -> b0--;
            }
            u = new Rect(a0, a1, b0, b1);
            sp = h.wide() ? 4 : 3 + r.nextInt(2);
            lamps = new int[] {0, 1, 2, 3, 3}[r.nextInt(5)];
            porch = r.nextInt(8);
            int len = door.getAxis() == Direction.Axis.Z ? L : W;
            int dp = len / 2 - (h.doors() - 1);
            doorPos = dp;
            m = new Model(L, W, H + ((u.lb() + 1) / 2 + 1) * p + 8);
        }

        /** Whether the wall facing local direction d stands against a neighbour (no overhang, windows or vines there). */
        boolean party(Direction d) {
            Direction world = h.ridgeX() ? d : d.getClockWise();
            return (h.party() >> world.get2DDataValue() & 1) != 0;
        }

        /** The wall's outward direction at an edge cell of rect R (null in a corner, or inside). */
        Direction out(Rect R, int a, int b) {
            boolean ea = a == R.a0() || a == R.a1(), eb = b == R.b0() || b == R.b1();
            if (ea == eb) return null;
            return ea ? (a == R.a0() ? Direction.WEST : Direction.EAST) : (b == R.b0() ? Direction.NORTH : Direction.SOUTH);
        }

        /** Position along the wall facing d of rect R at (a, b). */
        static int along(Rect R, Direction d, int a, int b) {
            return d.getAxis() == Direction.Axis.Z ? a - R.a0() : b - R.b0();
        }

        static int wallLen(Rect R, Direction d) {
            return d.getAxis() == Direction.Axis.Z ? R.la() : R.lb();
        }

        double hash(int a, int b, int y) {
            return CapitalRelief.hash((int) (h.seed() & 0xffff) + a * 31 + y * 7, (int) (h.seed() >> 20 & 0xffff) + b * 17 - y);
        }

        Model build() {
            if (h.use() == SHED) return shed();
            ground();
            for (int f = 1; f < h.floors(); f++) upper(f * st);
            plate();
            if (h.jetty()) jetty();
            roof();
            gables();
            dormers();
            if (h.chimney()) chimney();
            if (h.gable()) hoist(door);
            else if (h.wide() && !party(Direction.WEST)) hoist(Direction.WEST);
            dressing();
            return m;
        }

        BlockState log(Direction.Axis axis) {
            return k.frame().setValue(BlockStateProperties.AXIS, axis);
        }

        BlockState stone(int a, int b, int y) {
            double v = hash(a, b, y);
            if (k.stone().is(Blocks.COBBLESTONE)) return s(v < 0.22 ? Blocks.MOSSY_COBBLESTONE : v < 0.32 ? Blocks.ANDESITE : Blocks.COBBLESTONE);
            return s(v < 0.18 ? Blocks.MOSSY_STONE_BRICKS : v < 0.3 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS);
        }

        static BlockState pane(Direction along) {
            boolean x = along.getAxis() == Direction.Axis.X;
            return Blocks.GLASS_PANE.defaultBlockState().setValue(BlockStateProperties.EAST, x).setValue(BlockStateProperties.WEST, x)
                    .setValue(BlockStateProperties.NORTH, !x).setValue(BlockStateProperties.SOUTH, !x);
        }

        BlockState stairs(BlockState s, Direction facing, boolean top) {
            return s.setValue(BlockStateProperties.HORIZONTAL_FACING, facing).setValue(BlockStateProperties.HALF, top ? Half.TOP : Half.BOTTOM);
        }

        BlockState trapdoor(Direction facing, boolean open, boolean top) {
            return k.trapdoor().setValue(BlockStateProperties.HORIZONTAL_FACING, facing).setValue(BlockStateProperties.OPEN, open)
                    .setValue(BlockStateProperties.HALF, top ? Half.TOP : Half.BOTTOM);
        }

        /** The stone ground floor: foundation and floor, walls with quoins at the corners, a framed door, small windows. */
        void ground() {
            for (int a = 0; a < L; a++)
                for (int b = 0; b < W; b++) {
                    boolean edge = g.edge(a, b);
                    m.put(a, b, 0, edge ? stone(a, b, 0) : k.floor());
                    if (!edge) {
                        if (a == L / 2 && b == W / 2) m.put(a, b, st - 1, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
                        continue;
                    }
                    Direction o = out(g, a, b);
                    for (int y = 1; y < st; y++) {
                        if (o == null) { // corner: quoins in alternate courses
                            m.put(a, b, y, y % 2 == 1 ? k.quoin() : stone(a, b, y));
                            continue;
                        }
                        m.put(a, b, y, stone(a, b, y));
                    }
                    if (o == null) continue;
                    int pos = along(g, o, a, b), len = wallLen(g, o);
                    if (o == door) doorway(a, b, o, pos);
                    else if (!party(o) && pos % sp == sp / 2 && pos > 0 && pos < len - 1 && (pos / sp) % 2 == 0) window(a, b, o, st >= 5 ? 2 : 1, 2, false);
                }
        }

        /** The door at (a, b) on the door's wall o if pos is its place: timber jambs and lintel, the door(s), a step. */
        void doorway(int a, int b, Direction o, int pos) {
            int dp = doorPos, n = h.doors();
            Direction alongDir = o.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
            if (pos == dp - 1 || pos == dp + n) for (int y = 1; y < Math.min(st, 4); y++) m.put(a, b, y, log(Direction.Axis.Y));
            if (pos >= dp && pos < dp + n) {
                boolean right = n == 2 && pos == dp + 1;
                for (int y = 1; y <= 2; y++)
                    m.put(a, b, y, k.door().setValue(BlockStateProperties.HORIZONTAL_FACING, o.getOpposite())
                            .setValue(BlockStateProperties.DOOR_HINGE, right ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT)
                            .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, y == 1 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER));
                m.put(a, b, 3, log(alongDir.getAxis()));
            }
            if (pos >= dp - 1 && pos <= dp + n && st > 4) m.put(a, b, 4, log(alongDir.getAxis()));
        }

        /**
         * A window in the wall at (a, b) facing o, rows y..y+tall-1: glass, open shutters on both sides and a sill under it
         * outside (a flower pot on some), and inside nothing.
         */
        void window(int a, int b, Direction o, int y, int tall, boolean shutters) {
            Direction along = o.getClockWise();
            int oa = a + o.getStepX(), ob = b + o.getStepZ();
            for (int t = 0; t < tall; t++) {
                m.put(a, b, y + t, pane(along));
                if (shutters) {
                    m.add(oa + along.getStepX(), ob + along.getStepZ(), y + t, trapdoor(o, true, false));
                    m.add(oa - along.getStepX(), ob - along.getStepZ(), y + t, trapdoor(o, true, false));
                }
            }
            if (y - 1 >= 1) {
                m.add(oa, ob, y - 1, trapdoor(o, false, true));
                if (shutters && !h.work() && hash(a, b, y) < 0.3) m.add(oa, ob, y, s(POTS[(int) (hash(b, a, y) * POTS.length) % POTS.length]));
            }
        }

        /** A timber-framed floor from y0: beams on its floor line, posts at the corners and every sp, plaster or planks between, windows. */
        void upper(int y0) {
            for (int a = u.a0(); a <= u.a1(); a++)
                for (int b = u.b0(); b <= u.b1(); b++) {
                    boolean edge = u.edge(a, b);
                    Direction o = out(u, a, b);
                    if (!edge) {
                        m.put(a, b, y0, k.floor());
                        if (a == L / 2 && b == W / 2) m.put(a, b, y0 + st - 1, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
                        continue;
                    }
                    m.put(a, b, y0, o == null ? log(Direction.Axis.Y) : log(o.getClockWise().getAxis()));
                    int pos = o == null ? 0 : along(u, o, a, b), len = o == null ? 0 : wallLen(u, o);
                    boolean post = o == null || pos % sp == 0 && pos > 1 && pos < len - 2;
                    for (int y = y0 + 1; y < y0 + st; y++) m.put(a, b, y, post ? log(Direction.Axis.Y) : k.infill());
                    // a window in the middle of a segment (every other one where posts stand 3 apart), shutters where both sides are plain wall
                    if (o != null && !party(o) && !post && pos % sp == sp / 2 && pos > 0 && pos < len - 1 && (sp == 4 || (pos / sp) % 2 == 0)) window(a, b, o, y0 + 1, 2, sp == 4);
                }
        }

        /** The top plate under the roof: beams round the upper rectangle, the attic floor inside. */
        void plate() {
            Rect R = h.floors() > 1 ? u : g;
            for (int a = R.a0(); a <= R.a1(); a++)
                for (int b = R.b0(); b <= R.b1(); b++) {
                    Direction o = out(R, a, b);
                    m.put(a, b, H, !R.edge(a, b) ? k.floor() : o == null ? log(Direction.Axis.Y) : log(o.getClockWise().getAxis()));
                }
        }

        /** Under the jettied floor: a carved bracket (upside-down stair) at each post, and lanterns hanging by the door. */
        void jetty() {
            Direction o = door;
            boolean z = o.getAxis() == Direction.Axis.Z;
            int len = wallLen(u, o);
            BlockState bracket = stairs(s(k.frame().is(Blocks.DARK_OAK_LOG) ? Blocks.DARK_OAK_STAIRS : Blocks.SPRUCE_STAIRS), o.getOpposite(), true);
            for (int pos = 0; pos < len; pos++) {
                int a = z ? u.a0() + pos : o == Direction.EAST ? u.a1() : u.a0(), b = z ? (o == Direction.SOUTH ? u.b1() : u.b0()) : u.b0() + pos;
                boolean post = pos % sp == 0 && pos > 1 && pos < len - 2 || pos == 0 || pos == len - 1;
                if (post) m.put(a, b, st - 1, bracket);
                else if (pos == doorPos - 2 && (lamps & 1) != 0 || pos == doorPos + 2 && (lamps & 2) != 0)
                    m.put(a, b, st - 1, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
            }
        }

        /** Whether (a, b) is on the jetty's strip: in the upper rectangle, outside the ground floor. */
        boolean isJetty(int a, int b) {
            return a >= u.a0() && a <= u.a1() && b >= u.b0() && b <= u.b1() && (a < 0 || a >= L || b < 0 || b >= W);
        }

        /** The roof's rect: over the upper floors, or the ground floor of a cottage. */
        Rect top() {
            return h.floors() > 1 ? u : g;
        }

        /** The roof's surface height over across-row b (its stair's y), from the eave a block out. */
        int roofY(int b) {
            Rect R = top();
            int t = Math.min(b - R.b0() + 1, R.b1() - b + 1);
            return H + t * p;
        }

        int ridgeY() {
            Rect R = top();
            return H + ((R.lb() + 1) / 2) * p;
        }

        BlockState roofBlock(int a, int b, int y, boolean full) {
            boolean alt = YARD.get((a + (h.seed() & 0xff)) / 4.0, (b * 2 + y) / 4.0) + hash(a, b, y) * 0.3 > 0.55; // in patches
            return full ? (alt ? k.altFull() : k.roofFull()) : alt ? k.altStairs() : k.roofStairs();
        }

        /**
         * The gable roof: over each across-row a stair facing the ridge (a full block under it on a steep roof), a full
         * ridge with a slab of trim on it; one row out over each gable in the trim wood, the barge boards.
         */
        void roof() {
            Rect R = top();
            int lb = R.lb();
            for (int a = R.a0() - 1; a <= R.a1() + 1; a++)
                for (int b = R.b0() - 1; b <= R.b1() + 1; b++) {
                    int bb = b - R.b0(), t1 = bb + 1, t2 = lb - bb, y = roofY(b);
                    boolean barge = a == R.a0() - 1 || a == R.a1() + 1;
                    if (a == R.a0() - 1 && party(Direction.WEST) || a == R.a1() + 1 && party(Direction.EAST)) continue; // flush against the neighbour
                    boolean ridge = t1 == t2;
                    BlockState full = barge ? s(k.trimSlab().is(Blocks.OAK_SLAB) ? Blocks.OAK_PLANKS : Blocks.SPRUCE_PLANKS) : roofBlock(a, b, y, true);
                    if (ridge) {
                        m.put(a, b, y, full);
                        if (p == 2) m.put(a, b, y - 1, full);
                        m.put(a, b, y + 1, k.trimSlab());
                        continue;
                    }
                    BlockState stair = barge ? k.trimStairs() : roofBlock(a, b, y, false);
                    m.put(a, b, y, stairs(stair, t1 < t2 ? Direction.SOUTH : Direction.NORTH, false));
                    if (p == 2 && Math.min(t1, t2) >= 1) m.put(a, b, y - 1, barge ? full : roofBlock(a, b, y - 1, true));
                    // under the barge boards' lowest step, a bracket
                    if (barge && Math.min(t1, t2) == 0) m.put(a, b, y - 1, stairs(k.trimStairs(), a < R.a0() ? Direction.EAST : Direction.WEST, true));
                }
        }

        /** The gables: plaster or planks under the roof, a post up the middle (or two), a window between, the frame's beam over it. */
        void gables() {
            Rect R = top();
            int lb = R.lb(), mid = R.b0() + (lb - 1) / 2;
            double cen = R.b0() + (lb - 1) / 2.0, side = lb % 2 == 1 ? 2 : 2.5;
            for (int a : new int[] {R.a0(), R.a1()}) {
                Direction o = a == R.a0() ? Direction.WEST : Direction.EAST;
                for (int b = R.b0(); b <= R.b1(); b++) {
                    int under = roofY(b) - p; // the highest block under the roof's shell
                    for (int y = H + 1; y <= under; y++) {
                        boolean post = Math.abs(b - cen) == side || lb % 2 == 1 && b == mid && y > H + 3;
                        boolean beam = y == H + 3 && Math.abs(b - cen) < side;
                        m.put(a, b, y, post ? log(Direction.Axis.Y) : beam ? log(Direction.Axis.Z) : k.infill());
                    }
                }
                int top = roofY(mid) - p;
                if (top >= H + 3 && !party(o)) {
                    if (lb % 2 == 1) window(a, mid, o, H + 1, 2, true);
                    else {
                        window(a, mid, o, H + 1, 2, false);
                        window(a, mid + 1, o, H + 1, 2, false);
                    }
                }
            }
        }

        /**
         * Dormers on the long slopes of a big enough house, or a cross gable over the door: a framed face rising from
         * the wall line with a window, its own small roof running back into the main one.
         */
        void dormers() {
            Rect R = top();
            if (h.work() || R.la() < 8) return;
            boolean doorSide = door.getAxis() == Direction.Axis.Z;
            if (doorSide && R.la() >= 11 && r.nextInt(2) == 0) {
                int c = R.a0() + doorPos + (h.wide() ? 1 : 0);
                dormer(c, 2, door == Direction.SOUTH ? 1 : -1);
                return;
            }
            if (r.nextInt(4) == 0) return;
            int n = Math.max(1, (R.la() - 3) / 6);
            for (int side : r.nextBoolean() ? new int[] {-1, 1} : new int[] {doorSide && door == Direction.SOUTH ? 1 : -1})
                for (int i = 0; i < n; i++) dormer(R.a0() + (int) Math.round((i + 0.5) * R.la() / n), 1, side);
        }

        /** A dormer (or cross gable) of half width hw centred on c, on the slope at side -1 (north) or +1 (south). */
        void dormer(int c, int hw, int side) {
            Rect R = top();
            int face = H + (p == 1 ? 2 : 3), peak = face + (hw + 1) * p;
            if (peak >= ridgeY() || c - hw - 1 < R.a0() || c + hw + 1 > R.a1()) return;
            Direction out = side < 0 ? Direction.NORTH : Direction.SOUTH, in = out.getOpposite();
            for (int d = 0; d <= R.lb() / 2; d++) {
                int b = side < 0 ? R.b0() + d : R.b1() - d;
                boolean any = false;
                for (int a = c - hw - 1; a <= c + hw + 1; a++) {
                    int kk = hw + 1 - Math.abs(a - c), y = face + kk * p;
                    if (y <= roofY(b)) continue;
                    any = true;
                    // clear the main roof under the dormer's roof inside its walls
                    if (Math.abs(a - c) < hw) for (int yy = Math.max(H + 1, roofY(b) - p); yy < y - (p == 2 && kk >= 1 ? 1 : 0); yy++) m.put(a, b, yy, AIR);
                    if (a == c) {
                        m.put(a, b, y, roofBlock(a, b, y, true));
                        if (p == 2) m.put(a, b, y - 1, roofBlock(a, b, y - 1, true));
                        m.put(a, b, y + 1, k.trimSlab());
                    } else {
                        m.put(a, b, y, stairs(d == 0 ? k.trimStairs() : roofBlock(a, b, y, false), a < c ? Direction.EAST : Direction.WEST, false));
                        if (p == 2 && kk >= 1) m.put(a, b, y - 1, roofBlock(a, b, y - 1, true));
                    }
                    if (Math.abs(a - c) == hw) // the dormer's side walls (its face's posts at the front)
                        for (int yy = Math.max(H + 1, d == 0 ? H + 1 : roofY(b)); yy < y - (p == 2 ? 1 : 0); yy++)
                            m.put(a, b, yy, d == 0 ? log(Direction.Axis.Y) : k.infill());
                    else if (d == 0 && Math.abs(a - c) < hw) // its face
                        for (int yy = H + 1; yy < y - (p == 2 && kk >= 1 ? 1 : 0); yy++) m.put(a, b, yy, k.infill());
                }
                if (d == 0) {
                    window(c, b, out, H + 1, 2, hw >= 2);
                    if (hw >= 2) m.put(c, b, H + 3, log(Direction.Axis.X));
                }
                if (!any) break;
            }
        }

        /** A chimney up through the roof near a gable: its stack, a collar of open trapdoors round the top, a smoking campfire. */
        void chimney() {
            Rect R = top();
            int a = r.nextBoolean() ? R.a0() + 1 : R.a1() - 1, b = R.b0() + R.lb() / 2 + (r.nextBoolean() ? 0 : -1);
            int top = ridgeY() + 2;
            for (int y = 1; y <= top; y++) m.put(a, b, y, k.chimney());
            m.put(a, b, top + 1, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.SIGNAL_FIRE, false));
            for (Direction d : Direction.Plane.HORIZONTAL) m.put(a + d.getStepX(), b + d.getStepZ(), top, trapdoor(d, true, false));
            if (k.chimney().is(Blocks.BRICKS)) // a stepped shoulder where it leaves the roof
                for (Direction d : new Direction[] {Direction.NORTH, Direction.SOUTH}) {
                    int bb = b + d.getStepZ();
                    m.put(a, bb, roofY(bb) + 1, stairs(s(Blocks.BRICK_STAIRS), d.getOpposite(), false));
                }
        }

        /**
         * A hoist on the gable facing o (local east or west): a beam out of the peak with a chain and a hanging barrel,
         * and under it a loft door on every floor over the ground (or one in the gable of a hall), its shutters open.
         */
        void hoist(Direction o) {
            Rect R = top();
            int a = o == Direction.WEST ? R.a0() : R.a1(), s = o == Direction.WEST ? -1 : 1;
            int mid = R.b0() + (R.lb() - 1) / 2, y = ridgeY() - p - 1;
            for (int t = 0; t <= 2; t++) m.put(a + s * t, mid, y, log(Direction.Axis.X));
            m.put(a + s, mid, y - 1, stairs(s(k.frame().is(Blocks.DARK_OAK_LOG) ? Blocks.DARK_OAK_STAIRS : Blocks.SPRUCE_STAIRS), o.getOpposite(), true));
            int low = h.gable() ? st + 3 : y - 3; // the chain runs down to the top of the highest loft door
            for (int t = y - 1; t > Math.max(low, y - 6); t--) m.put(a + s * 2, mid, t, s(Blocks.IRON_CHAIN));
            m.put(a + s * 2, mid, Math.max(low, y - 6), s(Blocks.BARREL).setValue(BlockStateProperties.FACING, Direction.UP));
            int[] rows = h.gable() ? java.util.stream.IntStream.range(1, h.floors() + 1).map(f -> f * st + 1).filter(f -> f + 1 < y).toArray() : new int[] {y - 3};
            for (int y0 : rows)
                for (int t = 0; t < 2; t++) {
                    m.put(a, mid, y0 + t, AIR);
                    m.put(a + s, mid - 1, y0 + t, trapdoor(o, true, false));
                    m.put(a + s, mid + 1, y0 + t, trapdoor(o, true, false));
                }
        }

        /** Vines up a wall or two, barrels by the door, a canopy over a door no jetty shelters. */
        void dressing() {
            // vines climbing from the ground on a corner or two
            for (int t = 0; t < 2; t++) {
                if (r.nextInt(3) > 0) continue;
                Direction o = Direction.Plane.HORIZONTAL.getRandomDirection(net.minecraft.util.RandomSource.create(r.nextLong()));
                if (o == door || party(o)) continue;
                int len = wallLen(g, o), pos = 1 + r.nextInt(Math.max(1, len - 2));
                int a = o.getAxis() == Direction.Axis.Z ? pos : o == Direction.EAST ? L : -1, b = o.getAxis() == Direction.Axis.Z ? (o == Direction.SOUTH ? W : -1) : pos;
                int hgt = 2 + r.nextInt(H - 1);
                for (int y = 1; y <= hgt; y++)
                    m.add(a, b, y, Blocks.VINE.defaultBlockState().setValue(prop(o.getOpposite()), true));
            }
            // by the door, one of a few things, on one side or both
            int oa = door.getStepX(), ob = door.getStepZ(), n = h.doors();
            Direction along = door.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
            int side = r.nextBoolean() ? -2 : n + 1, other = side < 0 ? n + 1 : -2;
            if (h.work()) { // the harbour: goods, not flowers
                cargo(side, other, n);
                return;
            }
            switch (porch) {
                case 1 -> { // barrels, standing and lying
                    put(side, 1, s(Blocks.BARREL).setValue(BlockStateProperties.FACING, Direction.UP));
                    if (r.nextBoolean()) put(side, 2, s(Blocks.BARREL).setValue(BlockStateProperties.FACING, door));
                    if (r.nextBoolean()) put(other, 1, s(Blocks.BARREL).setValue(BlockStateProperties.FACING, along));
                }
                case 2 -> { // a bench against the wall
                    BlockState seat = stairs(k.trimStairs(), door.getOpposite(), false);
                    put(side, 1, seat);
                    put(side < 0 ? side - 1 : side + 1, 1, seat);
                }
                case 3 -> { // flowers in pots either side
                    put(-1 - (r.nextInt(2)), 1, s(POTS[r.nextInt(POTS.length)]));
                    put(n + r.nextInt(2), 1, s(POTS[r.nextInt(POTS.length)]));
                }
                case 4 -> { // a woodpile
                    for (int t = 0; t < 2; t++)
                        for (int y = 1; y <= 2 - t; y++) put(side + (side < 0 ? -t : t), y, s(Blocks.OAK_LOG).setValue(BlockStateProperties.AXIS, door.getAxis()));
                }
                case 5 -> { // a cauldron and a pot
                    put(side, 1, s(Blocks.CAULDRON));
                    put(other, 1, s(POTS[r.nextInt(POTS.length)]));
                }
                case 6 -> { // hay and a barrel
                    put(side, 1, s(Blocks.HAY_BLOCK));
                    put(side < 0 ? side - 1 : side + 1, 1, s(Blocks.BARREL).setValue(BlockStateProperties.FACING, Direction.UP));
                }
                default -> {} // nothing
            }
            if (!h.jetty()) { // a little roof over the door, of stairs or slabs, or none
                int canopy = r.nextInt(3);
                for (int pos = -1; pos <= n && canopy < 2; pos++) {
                    put(pos, 3, canopy == 0 ? stairs(k.trimStairs(), door.getOpposite(), false) : k.trimSlab().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
                    if (pos == -1 && (lamps & 1) != 0 || pos == n && (lamps & 2) != 0)
                        put(pos, 2, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
                }
            }
        }

        /** Goods by a place of work's door: crates, barrels, sacks of hay, a coil of rope on a post; on one side or both. */
        void cargo(int side, int other, int n) {
            for (int sd : new int[] {side, other}) {
                if (r.nextInt(3) == 0) continue;
                int wdt = 1 + r.nextInt(2);
                for (int t = 0; t < wdt; t++) {
                    int pos = sd < 0 ? sd - t : sd + t, tall = 1 + r.nextInt(2);
                    for (int y = 1; y <= tall; y++) put(pos, y, goods(r.nextInt(5)));
                }
            }
        }

        BlockState goods(int i) {
            return switch (i) {
                case 0 -> s(Blocks.BARREL).setValue(BlockStateProperties.FACING, Direction.UP);
                case 1 -> s(Blocks.BARREL).setValue(BlockStateProperties.FACING, Direction.EAST);
                case 2 -> s(Blocks.HAY_BLOCK);
                case 3 -> s(Blocks.SPRUCE_PLANKS);
                default -> s(Blocks.STRIPPED_OAK_WOOD);
            };
        }

        /**
         * An open shed: posts at the corners and every 3, a beam round the top, a planked back wall, the roof on them, open
         * rafters; under it stacks of goods, the front row clear.
         */
        Model shed() {
            Direction back = door.getOpposite();
            for (int a = 0; a < L; a++)
                for (int b = 0; b < W; b++) {
                    Direction o = out(g, a, b);
                    if (!g.edge(a, b)) {
                        int depth = door.getAxis() == Direction.Axis.Z ? (door == Direction.NORTH ? b : W - 1 - b) : door == Direction.WEST ? a : L - 1 - a;
                        if (depth >= 2 && hash(a, b, 0) < 0.55) {
                            int tall = 1 + (int) (hash(b, a, 1) * 3);
                            for (int y = 1; y <= tall; y++) m.put(a, b, y, goods((int) (hash(a, b, y) * 5)));
                        }
                        continue;
                    }
                    int pos = o == null ? 0 : along(g, o, a, b);
                    boolean post = o == null || pos % 3 == 0;
                    for (int y = 1; y < st; y++)
                        if (post) m.put(a, b, y, log(Direction.Axis.Y));
                        else if (o == back) m.put(a, b, y, k.infill().is(Blocks.CALCITE) ? s(Blocks.SPRUCE_PLANKS) : k.infill());
                    m.put(a, b, st, o == null ? log(Direction.Axis.Y) : log(o.getClockWise().getAxis()));
                }
            roof();
            gables();
            return m;
        }

        /** Puts s outside the door's wall at pos along it from the door (0 the door), height y, where nothing is yet. */
        void put(int pos, int y, BlockState st) {
            int p = doorPos + pos;
            if (p < 0 || p >= wallLen(g, door)) return;
            int a = door.getAxis() == Direction.Axis.Z ? p : door == Direction.EAST ? L - 1 : 0, b = door.getAxis() == Direction.Axis.Z ? (door == Direction.SOUTH ? W - 1 : 0) : p;
            m.add(a + door.getStepX(), b + door.getStepZ(), y, st);
        }

        static net.minecraft.world.level.block.state.properties.BooleanProperty prop(Direction d) {
            return switch (d) {
                case NORTH -> BlockStateProperties.NORTH;
                case SOUTH -> BlockStateProperties.SOUTH;
                case EAST -> BlockStateProperties.EAST;
                default -> BlockStateProperties.WEST;
            };
        }
    }

    /** Made last: its making reads every static field above. */
    static final CapitalHouses HOUSES = new CapitalHouses();
}
