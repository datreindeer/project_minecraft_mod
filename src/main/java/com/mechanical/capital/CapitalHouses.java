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

    /**
     * A house on plan blocks x0..x1, z0..z1 (inclusive) at plan level {@code level}: its ridge along x or z, floors of
     * {@code storey} blocks, the door's wall (a world direction out of it), jettied over it or not, roof pitch (1 or 2
     * blocks up per block in), a chimney or not, its gable to the door's side (a store on the quay, with a hoist) or its eaves.
     */
    record House(int x0, int z0, int x1, int z1, int level, boolean ridgeX, int floors, int storey, Direction door, boolean wide, boolean jetty,
                 int pitch, boolean chimney, boolean gable, int use, int party, long seed, String district) {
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
            QUAY = PLAN.kinds.indexOf("quay"), GROUND = PLAN.kinds.indexOf("ground"), BUILDING = PLAN.kinds.indexOf("building"),
            BRIDGE = PLAN.kinds.indexOf("bridge");
    /** Districts with no ordinary houses: the castle and the magic hill are built by hand. */
    private static final Set<String> UNBUILT = Set.of("castle", "magic", "outside");
    /** How far in from the wall's line houses keep (the wall walk's foot, its towers). */
    private static final int WALL_KEEP = 14;
    /** Per plan block: built land (a city block's ground, houses and yards), and the house standing there (index + 1, 0 none). */
    private final boolean[] built;
    private final int[] occ;
    /** Per plan block: blocks to the nearest street, square, quay or lane (capped). */
    private final byte[] street;
    /** Per plan block: a lane, paved, through a big city block from street to street, or a street carried on past its end. */
    private final boolean[] lane;
    /** How far apart the lanes' lines run, east-west and north-south. */
    private static final int LANE_EVERY = 42;
    /** Per plan block: the harbour's working quay along its basin, paved, kept clear of houses (the plan draws none there). */
    private final boolean[] quay;
    /** Per plan block: blocks to the harbour's quay (capped), so the land behind it is the harbour's, whatever the plan's district. */
    private final byte[] port;
    /** How far in from the harbour's quay the land is the port's: stores, halls, sheds and workshops, nobody living there. */
    private static final int PORT = 40;
    /** The harbour's quay terrace's height over the river (scripts/gen_capital_map.py): its working quay is on it. */
    private static final int QUAY_LEVEL = 4;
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
        lane = lanes(reserved, streetDistance());
        street = streetDistance();
        built = new boolean[n];
        occ = new int[n];
        for (int k = 0; k < n; k++) built[k] = !quay[k] && !lane[k] && buildable(PLAN.x0 + k % w, PLAN.z0 + k / w, reserved[k]);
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
        dropUnreachable();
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
            if (kind == STREET || kind == MAIN || kind == SQUARE || kind == QUAY || quay[k] || lane != null && lane[k]) {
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

    /** Whether plan block k is paved way of the plan: a street, main street, square, quay or bridge, or the harbour's quay. */
    private boolean streetish(int k) {
        int kind = PLAN.kind(PLAN.x0 + k % PLAN.width, PLAN.z0 + k / PLAN.width);
        return kind == STREET || kind == MAIN || kind == SQUARE || kind == QUAY || kind == BRIDGE || quay[k];
    }

    private static int level(int k) {
        return PLAN.level(PLAN.x0 + k % PLAN.width, PLAN.z0 + k / PLAN.width);
    }

    /**
     * The lanes (pre: distance to the plan's ways): first each street that ends in open city land is carried on along its
     * own line as a lane until it meets another way, so no street runs into a house; then lines every LANE_EVERY blocks
     * east-west and north-south through the city blocks, 3 wide, each part kept only while it leads from way to way at both
     * ends (a dead end is peeled back to the last crossing), joined to the street across the strip kept by its front row.
     */
    private boolean[] lanes(boolean[] reserved, byte[] pre) {
        int w = PLAN.width, n = w * PLAN.height;
        boolean[] open = new boolean[n], ext = new boolean[n], out = new boolean[n];
        for (int k = 0; k < n; k++) open[k] = !quay[k] && buildable(PLAN.x0 + k % w, PLAN.z0 + k / w, reserved[k]);
        // a street's end: its cells whose ring 6 out meets street on one narrow arc only, each pointing away from that arc;
        // each end's cells together carry the street on as one straight band of its width, along their mean direction
        int samples = 48;
        float[] ax = new float[n], az = new float[n];
        boolean[] tip = new boolean[n];
        for (int k = 0; k < n; k++) {
            int x = PLAN.x0 + k % w, z = PLAN.z0 + k / w, kind = PLAN.kind(x, z);
            if (kind != STREET && kind != MAIN) continue;
            boolean[] hit = new boolean[samples];
            int count = 0;
            for (int a = 0; a < samples; a++) {
                double t = a * 2 * Math.PI / samples;
                int m = at((int) Math.floor(x + 0.5 + 6 * Math.cos(t)), (int) Math.floor(z + 0.5 + 6 * Math.sin(t)));
                hit[a] = m >= 0 && streetish(m);
                if (hit[a]) count++;
            }
            if (count == 0 || count == samples || count * 360 / samples > 100) continue;
            int runs = 0, start = -1;
            for (int a = 0; a < samples; a++)
                if (hit[a] && !hit[(a + samples - 1) % samples]) {
                    runs++;
                    start = a;
                }
            if (runs != 1) continue;
            double away = (start + (count - 1) / 2.0) * 2 * Math.PI / samples + Math.PI;
            tip[k] = true;
            ax[k] = (float) Math.cos(away);
            az[k] = (float) Math.sin(away);
        }
        int[] group = new int[n];
        List<double[]> ends = new ArrayList<>(); // centre x, z, direction x, z, half width, level
        for (int s = 0; s < n; s++) {
            if (!tip[s]) continue;
            int head = 0, tail = 0;
            group[tail++] = s;
            tip[s] = false;
            while (head < tail) {
                int k = group[head++], x = PLAN.x0 + k % w, z = PLAN.z0 + k / w;
                for (int ddx = -1; ddx <= 1; ddx++)
                    for (int ddz = -1; ddz <= 1; ddz++) {
                        int m = at(x + ddx, z + ddz);
                        if (m >= 0 && tip[m]) {
                            tip[m] = false;
                            group[tail++] = m;
                        }
                    }
            }
            double cx = 0, cz = 0, vx = 0, vz = 0;
            for (int t = 0; t < tail; t++) {
                cx += group[t] % w + 0.5;
                cz += group[t] / w + 0.5;
                vx += ax[group[t]];
                vz += az[group[t]];
            }
            double vl = Math.hypot(vx, vz);
            if (vl < 1e-6) continue;
            double dx = vx / vl, dz = vz / vl, px = -dz, pz = dx, lo = 1e9, hi = -1e9;
            cx = cx / tail + PLAN.x0;
            cz = cz / tail + PLAN.z0;
            for (int t = 0; t < tail; t++) {
                double o = (PLAN.x0 + group[t] % w + 0.5 - cx) * px + (PLAN.z0 + group[t] / w + 0.5 - cz) * pz;
                lo = Math.min(lo, o);
                hi = Math.max(hi, o);
            }
            ends.add(new double[] {cx, cz, dx, dz, Math.clamp((hi - lo) / 2, 1.5, 4.5), level(group[0])});
        }
        // two ends facing each other across a gap (a plot drawn over the street) are joined straight; the rest carried on
        boolean[] used = new boolean[ends.size()];
        for (int i = 0; i < ends.size(); i++) {
            double[] e = ends.get(i);
            int best = -1;
            double bd = 48;
            for (int j = 0; j < ends.size(); j++) {
                double[] f = ends.get(j);
                double gx = f[0] - e[0], gz = f[1] - e[1], gd = Math.hypot(gx, gz);
                if (j == i || used[j] || f[5] != e[5] || gd >= bd || gd < 1) continue;
                if ((gx * e[2] + gz * e[3]) / gd > 0.7 && -(gx * f[2] + gz * f[3]) / gd > 0.7) {
                    best = j;
                    bd = gd;
                }
            }
            if (best >= 0 && !used[i]) {
                double[] f = ends.get(best);
                used[i] = used[best] = true;
                double ux = (f[0] - e[0]) / bd, uz = (f[1] - e[1]) / bd, half = Math.max(e[4], f[4]);
                for (double o = -half; o <= half; o += 0.5)
                    for (double s1 = 0; s1 <= bd; s1 += 0.5) {
                        int m = at((int) Math.floor(e[0] - uz * o + ux * s1), (int) Math.floor(e[1] + ux * o + uz * s1));
                        if (m >= 0 && open[m] && level(m) == (int) e[5]) ext[m] = true;
                    }
            }
        }
        for (int i = 0; i < ends.size(); i++) {
            if (used[i]) continue;
            double[] e = ends.get(i);
            double cx = e[0], cz = e[1], dx = e[2], dz = e[3], px = -dz, pz = dx, half = e[4];
            int lv = (int) e[5];
            for (double o = -half; o <= half; o += 0.5) {
                // to the next way it meets; failing that only as far as the first lane line it crosses
                double ox = cx + px * o, oz = cz + pz * o;
                int last = -1, line = -1;
                boolean met = false;
                List<Integer> cells = new ArrayList<>();
                for (double s1 = 0; s1 < 160; s1 += 0.5) {
                    int m = at((int) Math.floor(ox + dx * s1), (int) Math.floor(oz + dz * s1));
                    if (m < 0) break;
                    if (m == last) continue;
                    last = m;
                    if (streetish(m)) {
                        if (met = !cells.isEmpty()) break;
                        continue;
                    }
                    if (!open[m] || level(m) != lv) break;
                    cells.add(m);
                    int mx = PLAN.x0 + m % w, mz = PLAN.z0 + m / w;
                    if (line < 0 && cells.size() > 6 && (Math.floorMod(mx, LANE_EVERY) == 0 || Math.floorMod(mz, LANE_EVERY) == 0)) line = cells.size();
                }
                int keep = met ? cells.size() : line < 0 ? 0 : line;
                for (int k = 0; k < keep; k++) ext[cells.get(k)] = true;
            }
        }
        // the lines' middles: 1 along x, 2 along z; kept clear of the strip a front row stands on
        byte[] on = new byte[n];
        for (int k = 0; k < n; k++) {
            if (!open[k] || ext[k] || pre[k] <= 3) continue;
            int x = PLAN.x0 + k % w, z = PLAN.z0 + k / w;
            if (Math.floorMod(z, LANE_EVERY) == 0) on[k] |= 1;
            if (Math.floorMod(x, LANE_EVERY) == 0) on[k] |= 2;
        }
        // peel dead ends: a line's cell joined to fewer than two others (or ways) goes, until none is left
        int[] queue = new int[n];
        int head = 0, tail = 0;
        for (int k = 0; k < n; k++) if (on[k] != 0) queue[tail++] = k;
        while (head < tail) {
            int k = queue[head++ % n];
            if (on[k] == 0 || joins(k, on, ext, open, null) >= 2) continue;
            byte was = on[k];
            on[k] = 0;
            for (int[] d : DIRS) {
                int m = at(PLAN.x0 + k % w + d[0], PLAN.z0 + k / w + d[1]);
                if (m >= 0 && on[m] != 0 && (was & (d[0] != 0 ? 1 : 2)) != 0) queue[tail++ % n] = m;
            }
        }
        for (int k = 0; k < n; k++) {
            if (ext[k]) out[k] = true;
            if (on[k] == 0) continue;
            int x = PLAN.x0 + k % w, z = PLAN.z0 + k / w;
            band(out, open, x, z, on[k]);
            joins(k, on, ext, open, out); // and the gap to the way it meets
        }
        return out;
    }

    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    /**
     * How many ways line cell k leads on along its lines: to the next cell of its line, or within 6 to a way or a carried-on
     * street on its level across open land. With fill, marks that gap's band as lane.
     */
    private int joins(int k, byte[] on, boolean[] ext, boolean[] open, boolean @org.jspecify.annotations.Nullable [] fill) {
        int x = PLAN.x0 + k % PLAN.width, z = PLAN.z0 + k / PLAN.width, c = 0;
        for (int[] d : DIRS) {
            int bit = d[0] != 0 ? 1 : 2;
            if ((on[k] & bit) == 0) continue;
            int m = at(x + d[0], z + d[1]);
            if (m >= 0 && (on[m] & bit) != 0) {
                c++;
                continue;
            }
            for (int t = 1; t <= 6; t++) {
                m = at(x + d[0] * t, z + d[1] * t);
                if (m < 0) break;
                if (streetish(m) || ext[m]) {
                    if (level(m) == level(k)) {
                        c++;
                        if (fill != null) for (int u = 1; u < t; u++) band(fill, open, x + d[0] * u, z + d[1] * u, (byte) bit);
                    }
                    break;
                }
                if (!open[m]) break;
            }
        }
        return c;
    }

    /** Marks the lane's 3-wide band across (x, z) on open land: along x (bit 1) it spans z - 1..z + 1, along z x - 1..x + 1. */
    private void band(boolean[] out, boolean[] open, int x, int z, byte bits) {
        for (int t = -1; t <= 1; t++) {
            if ((bits & 1) != 0) mark(out, open, x, z + t);
            if ((bits & 2) != 0) mark(out, open, x + t, z);
        }
    }

    private void mark(boolean[] out, boolean[] open, int x, int z) {
        int m = at(x, z);
        if (m >= 0 && open[m]) out[m] = true;
    }

    /**
     * Takes away each house whose door can't be reached: the block before the middle of its door's wall must join a way
     * over yards, lanes and the plan's ways on one level, not through other houses. Again until all are reached (a house
     * taken away opens the way for others).
     */
    private void dropUnreachable() {
        int w = PLAN.width, n = w * PLAN.height;
        for (int round = 0; round < 6; round++) {
            boolean[] seen = new boolean[n];
            int[] queue = new int[n];
            int head = 0, tail = 0;
            for (int k = 0; k < n; k++)
                if (occ[k] == 0 && (streetish(k) || lane[k])) {
                    seen[k] = true;
                    queue[tail++] = k;
                }
            while (head < tail) {
                int k = queue[head++], x = k % w;
                for (int m : new int[] {x > 0 ? k - 1 : -1, x < w - 1 ? k + 1 : -1, k - w, k + w})
                    if (m >= 0 && m < n && !seen[m] && occ[m] == 0 && (built[m] || lane[m] || streetish(m)) && level(m) == level(k)) {
                        seen[m] = true;
                        queue[tail++] = m;
                    }
            }
            List<House> kept = new ArrayList<>();
            for (House hs : houses) {
                int m = at(doorStep(hs)[0], doorStep(hs)[1]);
                if (m >= 0 && seen[m]) kept.add(hs);
            }
            if (kept.size() == houses.size()) return;
            com.mechanical.Mechanical.LOGGER.debug("The Capital's houses: {} with no way to their door taken away", houses.size() - kept.size());
            houses.clear();
            houses.addAll(kept);
            java.util.Arrays.fill(occ, 0);
            for (int i = 0; i < houses.size(); i++) {
                House hs = houses.get(i);
                for (int x = hs.x0(); x <= hs.x1(); x++)
                    for (int z = hs.z0(); z <= hs.z1(); z++) occ[at(x, z)] = i + 1;
            }
        }
    }

    /** The plan block before the middle of house hs's door wall. */
    static int[] doorStep(House hs) {
        int mx = (hs.x0() + hs.x1()) / 2, mz = (hs.z0() + hs.z1()) / 2;
        return switch (hs.door()) {
            case NORTH -> new int[] {mx, hs.z0() - 1};
            case SOUTH -> new int[] {mx, hs.z1() + 1};
            case WEST -> new int[] {hs.x0() - 1, mz};
            default -> new int[] {hs.x1() + 1, mz};
        };
    }

    /** Whether (x, z) is a lane (paved, flat at its city block's level). */
    boolean lane(int x, int z) {
        int k = at(x, z);
        return k >= 0 && lane[k];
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
                if ((kind != GROUND && kind != BUILDING) || reserved[m] || !harbour || PLAN.level(mx, mz) != QUAY_LEVEL) continue;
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
        if (reserved || CapitalGround.well(x, z) != null || CapitalMeleeGuild.plot(x, z) || CapitalCathedral.plot(x, z) || CapitalTemple.plot(x, z) || CapitalLibrary.plot(x, z) || CapitalMarket.plot(x, z) || CapitalCrafts.plot(x, z) || CapitalEastMarket.plot(x, z) || CapitalBank.plot(x, z) || CapitalOrders.plot(x, z) || CapitalArena.plot(x, z) || CapitalInns.plot(x, z) || CapitalBarracks.plot(x, z) || CapitalPrison.plot(x, z) || CapitalStables.plot(x, z) || CapitalNobles.plot(x, z) || CapitalSlum.plot(x, z) || CapitalForecourt.plot(x, z) || kind != GROUND && kind != BUILDING || PLAN.level(x, z) < 0 || UNBUILT.contains(PLAN.districtName(x, z))) return false;
        int pd = PLAN.plotDistrict(x, z);
        if (pd >= 0 && UNBUILT.contains(PLAN.districts.get(pd))) return false;
        if (PLAN.radiusAt(Math.atan2(z, x)) - Math.hypot(x, z) < WALL_KEEP) return false;
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) if (CapitalRelief.RELIEF_MAP.onBank(x + dx, z + dz)) return false;
        return true;
    }

    private boolean free(int x, int z) {
        int k = at(x, z);
        return k >= 0 && built[k] && occ[k] == 0 && !CapitalMeleeGuild.skirt(x, z) && !CapitalCathedral.skirt(x, z) && !CapitalLibrary.skirt(x, z) && !CapitalMarket.skirt(x, z) && !CapitalCrafts.skirt(x, z) && !CapitalEastMarket.skirt(x, z) && !CapitalBank.skirt(x, z) && !CapitalOrders.skirt(x, z) && !CapitalArena.skirt(x, z) && !CapitalInns.skirt(x, z) && !CapitalBarracks.skirt(x, z) && !CapitalPrison.skirt(x, z) && !CapitalStables.skirt(x, z) && !CapitalNobles.skirt(x, z) && !CapitalSlum.skirt(x, z) && !CapitalForecourt.skirt(x, z); // no house against the Melee Guild's walls or the graveyard's: the lane round them stays open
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
                hs.pitch(), hs.chimney(), hs.gable(), hs.use(), mask, hs.seed(), hs.district());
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
                store, use, 0, rng.nextLong(), district);
    }
    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }


    private static final SimplexNoise YARD = new SimplexNoise(net.minecraft.util.RandomSource.create(2411));

    /** The ground of a styled district's plot where no house stands: trodden earth, gravel and mud for the harbour. */
    static BlockState yard(int x, int z) {
        double n = YARD.get(x / 6.0, z / 6.0) + (CapitalRelief.hash(x, z) - 0.5) * 0.5;
        return (n > 0.45 ? Blocks.GRAVEL : n < -0.4 ? Blocks.COARSE_DIRT : Blocks.PACKED_MUD).defaultBlockState();
    }

    /** Whether no house puts a block at plan (x, z) between heights y0 and y1 over the river (CapitalStreetLife's room). */
    boolean empty(int x, int z, int y0, int y1) {
        for (House h : index.getOrDefault((long) (x >> 4) << 32 ^ ((z >> 4) & 0xffffffffL), List.of())) {
            if (x < h.x0() - Model.PAD || x > h.x1() + Model.PAD || z < h.z0() - Model.PAD || z > h.z1() + Model.PAD) continue;
            Model m = model(h);
            int a = h.ridgeX() ? x - h.x0() : z - h.z0(), b = h.ridgeX() ? z - h.z0() : h.x1() - x;
            for (int y = y0; y <= y1; y++) if (m.get(a, b, y - h.level()) != null) return false;
        }
        return true;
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
                        p.set(centre.getX() + x, s + y, centre.getZ() + z);
                        if (st.getBlock() instanceof CapitalBlocks.AshlarBlock) st = CapitalBlocks.AshlarBlock.at(st, p);
                        level.setBlock(p, st, Block.UPDATE_CLIENTS);
                    }
                }
        }
    }

    /** A house's blocks in its own frame: a along the ridge (east), b across (south), y over its ground block; null leaves the world's. */
    static final class Model {
        static final int PAD = 8; // a hoist's beam reaches 7 out from a gable front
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

    // ---- building: each house from the kit (CapitalKit) ----

    /** What a house is in the kit's terms: its front the door's wall, its ridge along that front or square to it (a gable). */
    static CapitalKit.Spec spec(House h) {
        Random r = new Random(h.seed() ^ 0x5DEECE66DL);
        boolean gable = h.gable();
        Direction door = h.localDoor();
        int w = gable ? h.wid() : h.len(), d = gable ? h.len() : h.wid();
        String district = h.district();
        CapitalKit.Style style = switch (district) {
            case "noble" -> CapitalKit.Style.WHITE; // the user's decision: the nobles in white stone
            case "scholar" -> r.nextInt(3) == 0 ? CapitalKit.Style.STONE : CapitalKit.Style.TIMBER;
            case "slum" -> CapitalKit.Style.SHACK;
            default -> CapitalKit.Style.TIMBER;
        };
        boolean crafts = district.equals("craft") || district.equals("east");
        CapitalKit.Front front = switch (h.use()) {
            case HOME -> crafts && w >= 7 && r.nextInt(3) == 0 ? CapitalKit.Front.FORGE
                    : style != CapitalKit.Style.SHACK && style != CapitalKit.Style.WHITE && r.nextInt(crafts ? 2 : 4) == 0 && w >= 8 ? CapitalKit.Front.SHOP : CapitalKit.Front.HOME;
            case STORE -> gable ? CapitalKit.Front.CART : CapitalKit.Front.SHOP;
            case WORKSHOP -> r.nextBoolean() ? CapitalKit.Front.CART : CapitalKit.Front.FORGE;
            default -> CapitalKit.Front.CART;
        };
        if (front == CapitalKit.Front.FORGE && w < 7) front = CapitalKit.Front.CART;
        int storeys = Math.clamp(h.floors() - 1, h.use() == SHED ? 0 : 1, 3);
        if (style == CapitalKit.Style.SHACK) storeys = Math.min(storeys, r.nextInt(3) == 0 ? 0 : 1);
        boolean white = style == CapitalKit.Style.WHITE;
        boolean stone = style == CapitalKit.Style.STONE || white || style == CapitalKit.Style.TIMBER && (h.work() || front == CapitalKit.Front.FORGE || r.nextInt(3) > 0);
        int ground = (front == CapitalKit.Front.CART || front == CapitalKit.Front.FORGE) && w >= 9 && stone ? 5 : 4;
        int jetty = style == CapitalKit.Style.TIMBER && h.jetty() && storeys > 0 ? (storeys >= 2 && r.nextInt(3) == 0 ? 2 : 1) : 0;
        int pitch = h.pitch() == 2 && (gable ? w : d + jetty) <= 10 ? 2 : 1;
        if (style == CapitalKit.Style.STONE || white) pitch = (gable ? w : d) <= 8 ? 2 : 1;
        int roof = switch (style) {
            case STONE -> r.nextInt(10) < 7 ? CapitalKit.SLATE : CapitalKit.RED;
            case WHITE -> r.nextInt(10) < 9 ? CapitalKit.SLATE : CapitalKit.RED;
            case SHACK -> r.nextInt(3) > 0 ? CapitalKit.UMBER : CapitalKit.RED;
            default -> r.nextInt(20) < 9 ? CapitalKit.RED : r.nextInt(11) < 6 ? CapitalKit.UMBER : CapitalKit.SLATE;
        };
        int party = 0;
        if (wall(h, door, Direction.WEST)) party |= CapitalKit.LEFT;
        if (wall(h, door, Direction.EAST)) party |= CapitalKit.RIGHT;
        if (wall(h, door, Direction.SOUTH)) party |= CapitalKit.BACK;
        boolean chimney = h.chimney() && h.use() != SHED && front != CapitalKit.Front.FORGE;
        return new CapitalKit.Spec(w, d, storeys, ground, gable, stone, jetty, pitch, roof, front, gable && h.work() && storeys > 0,
                !gable && h.use() == HOME && w >= 9 && style != CapitalKit.Style.SHACK, chimney,
                style == CapitalKit.Style.STONE || white || r.nextInt(10) < 3, party, h.seed(), style);
    }

    /** Whether the kit's wall facing f (its front facing north) stands against a neighbour. */
    private static boolean wall(House h, Direction door, Direction f) {
        Direction local = toModel(door, f);
        Direction world = h.ridgeX() ? local : local.getClockWise();
        return (h.party() >> world.get2DDataValue() & 1) != 0;
    }

    /** The kit's direction f (front facing north) in the house's model frame, its front facing door. */
    private static Direction toModel(Direction door, Direction f) {
        return switch (door) {
            case SOUTH -> f.getOpposite();
            case WEST -> f.getCounterClockWise();
            case EAST -> f.getClockWise();
            default -> f;
        };
    }

    /** Builds house h's model: the kit drawn into the house's frame (a along the ridge... or across it), y 0 its ground block. */
    static Model build(House h) {
        CapitalKit.Spec k = spec(h);
        int L = h.len(), W = h.wid();
        Direction door = h.localDoor();
        Rotation rot = switch (door) {
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            case EAST -> Rotation.CLOCKWISE_90;
            default -> Rotation.NONE;
        };
        Model m = new Model(L, W, CapitalKit.height(k) + 2);
        CapitalKit.build(k, new CapitalKit.Canvas() {
            int a(int x, int z) {
                return switch (door) {
                    case SOUTH -> L - 1 - x;
                    case WEST -> z;
                    case EAST -> L - 1 - z;
                    default -> x;
                };
            }

            int b(int x, int z) {
                return switch (door) {
                    case SOUTH -> W - 1 - z;
                    case WEST -> W - 1 - x;
                    case EAST -> x;
                    default -> z;
                };
            }

            @Override
            public void put(int x, int y, int z, BlockState s) {
                m.put(a(x, z), b(x, z), y + 1, s.rotate(rot));
            }

            @Override
            public @Nullable BlockState get(int x, int y, int z) {
                return m.get(a(x, z), b(x, z), y + 1);
            }
        });
        return m;
    }


    static final CapitalHouses HOUSES = new CapitalHouses();
}
