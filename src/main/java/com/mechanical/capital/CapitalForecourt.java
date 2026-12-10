package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalForecourtShape.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntBinaryOperator;

import com.mechanical.capital.CapitalSlumShape.Post;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The forecourt outside the south gate, landmark 26 (docs/capital-plan.md, "Forecourt: bygget"): the first the traveller
 * sees of the Capital. The road out of the gate widens into a trodden muster ground where guards, a beggar, petitioners
 * and a minstrel wait by the well and the horse trough; the toll barrier and the customs house with its scales; the
 * country market's two open sheds and its carts; the caravanserai's hurdled wagon yard with wagons, tents, campfires and a
 * picket line; a track out past cottages, the farrier's forge and a homestead to the tannery, kept far out for its smell;
 * across the road the pilgrims' hospice with its herb garden and graves, the wayside shrine and the milestones. The
 * geometry is {@link CapitalForecourtShape}'s and {@link CapitalForecourtGrounds}' (plain numbers); this class gives their
 * materials blocks and builds their pieces as the castle's parts.
 * <p>
 * Unlike the city's set pieces it stands outside the wall, on the field's own ground: each piece is lifted column by column
 * to the land as the terrain generator made it ({@link CapitalCastle#ground}), the five built-up grounds laid flat at their
 * mean height with the land eased onto them, so the forecourt follows the countryside and its edges meet the field
 * without a step. Built without a ground (the tests), it stands level.
 */
final class CapitalForecourt {
    /** The plan level the gate's floor stands on (the city's ground just inside the south gate). */
    static final int LEVEL = 0;

    private CapitalForecourt() {}

    static boolean plot(int x, int z) {
        return CapitalForecourtGrounds.plot(x, z);
    }

    /** Whether no house may stand at plan (x, z): three blocks of open ground round the plot. */
    static boolean skirt(int x, int z) {
        return !plot(x, z) && x >= X0 - 3 && x <= X1 + 3 && z >= Z0 - 3 && z <= Z1 + 3;
    }

    /** The ground first; then the houses and sheds; then what stands round them. */
    static List<Piece> pieces() {
        List<Piece> all = new ArrayList<>(CapitalForecourtGrounds.pieces());
        all.addAll(CapitalForecourtShape.pieces());
        all.addAll(CapitalForecourtGrounds.outside());
        return all;
    }

    static List<Spot> spots() {
        List<Spot> spots = new ArrayList<>();
        for (Piece piece : pieces()) {
            CapitalCraftsShape shape = new CapitalCraftsShape((x, y, z, code) -> {});
            shape.run(piece, 0);
            spots.addAll(shape.spots);
        }
        return spots;
    }

    static final List<Post> POSTS = posts();

    private static List<Post> posts() {
        List<Post> l = new ArrayList<>(CapitalForecourtShape.posts());
        l.addAll(CapitalForecourtGrounds.posts());
        return List.copyOf(l);
    }

    // ------------------------------------------------------------------------------------------------ the lie of the land

    /** How far round the pads the land is eased onto them, and how far in from the plot's edge it comes back to the field's own. */
    static final int BAND = 11, FADE = 9;

    /**
     * How far over (or under) the gate's floor the forecourt stands at each column. The field's ground smoothed (its bumps
     * and dips taken out, back to the field's own at the plot's edge); the pads ({@link CapitalForecourtShape#PADS}) laid
     * flat, the gate's at the floor, the others at their smoothed mean; the land between eased onto them as a stretched sheet
     * would lie (relaxed to the mean of its neighbours), with a little noise in the rounding so the contours run ragged. No
     * straight step, no ditch at a pad's rim. All zero without a ground.
     */
    static final class Lift {
        private static int[] lastKey;
        private static int[][] lastLift;

        private final IntBinaryOperator ground;
        private final int floor;
        private final int[][] lift;

        Lift(CapitalCastle c) {
            ground = c.ground;
            floor = c.town - 24 + LEVEL;
            lift = ground == null ? null : cached(ground, floor);
        }

        /** The same world gives the same lift: each part's ground is a new view of it, so it is known by a few of its heights. */
        private static synchronized int[][] cached(IntBinaryOperator ground, int floor) {
            int[] key = new int[26];
            key[25] = floor;
            for (int i = 0; i < 25; i++) key[i] = ground.applyAsInt(X0 + (X1 - X0) * (i % 5) / 4, Z0 + (Z1 - Z0) * (i / 5) / 4);
            if (!java.util.Arrays.equals(key, lastKey)) {
                lastLift = compute(ground, floor);
                lastKey = key;
            }
            return lastLift;
        }

        /** The field's ground over the floor at (x, z) (its top block's height difference). */
        int field(int x, int z) {
            return ground == null ? 0 : ground.applyAsInt(x, z) - 1 - floor;
        }

        int at(int x, int z) {
            if (lift == null || x < X0 || x > X1 || z < Z0 || z > Z1) return lift == null ? 0 : field(x, z);
            return lift[x - X0][z - Z0];
        }

        static int[][] compute(IntBinaryOperator ground, int floor) {
            int w = X1 - X0 + 1, d = Z1 - Z0 + 1;
            double[][] nat = new double[w][d], sm = new double[w][d], t = new double[w][d];
            for (int i = 0; i < w; i++)
                for (int k = 0; k < d; k++) nat[i][k] = ground.applyAsInt(X0 + i, Z0 + k) - 1 - floor;
            double[][] a = nat;
            for (int pass = 0; pass < 2; pass++) a = blur(a, 6);
            for (int i = 0; i < w; i++)
                for (int k = 0; k < d; k++) {
                    int x = X0 + i, z = Z0 + k;
                    double edge = Math.min(Math.min(i, w - 1 - i), Math.min(k, d - 1 - k));
                    if (!plot(x, z)) edge = 0;
                    else if (x >= -12 - FADE && x <= 32 + FADE && z < 588 + FADE) edge = Math.min(edge, Math.max(z - 587, Math.max(-12 - x, x - 32)));
                    double f = Math.clamp(edge / FADE, 0, 1);
                    sm[i][k] = nat[i][k] + (a[i][k] - nat[i][k]) * f;
                }
            // the pads' levels: the gate's at the floor, each other group at its smoothed mean
            int groups = 0;
            for (int[] p : PADS) groups = Math.max(groups, p[0] + 1);
            double[] sum = new double[groups], n = new double[groups];
            for (int[] p : PADS)
                for (int x = p[1]; x <= p[3]; x++)
                    for (int z = p[2]; z <= p[4]; z++) {
                        sum[p[0]] += sm[x - X0][z - Z0];
                        n[p[0]]++;
                    }
            int[] level = new int[groups];
            for (int g = 1; g < groups; g++) level[g] = (int) Math.round(sum[g] / Math.max(1, n[g]));
            // 0 a pad, 1 eased, 2 fixed to the smoothed field
            byte[][] kind = new byte[w][d];
            for (int i = 0; i < w; i++)
                for (int k = 0; k < d; k++) {
                    int x = X0 + i, z = Z0 + k, pad = pad(x, z);
                    if (!plot(x, z)) {
                        kind[i][k] = 2;
                        t[i][k] = nat[i][k];
                    } else if (pad >= 0) {
                        kind[i][k] = 0;
                        t[i][k] = level[pad];
                    } else {
                        kind[i][k] = (byte) (padDistance(x, z) <= BAND ? 1 : 2);
                        t[i][k] = sm[i][k];
                    }
                }
            for (int it = 0; it < 400; it++)
                for (int i = 1; i < w - 1; i++)
                    for (int k = 1; k < d - 1; k++)
                        if (kind[i][k] == 1) t[i][k] = (t[i - 1][k] + t[i + 1][k] + t[i][k - 1] + t[i][k + 1]) / 4;
            int[][] out = new int[w][d];
            for (int i = 0; i < w; i++)
                for (int k = 0; k < d; k++) {
                    int x = X0 + i, z = Z0 + k;
                    double v = t[i][k];
                    if (kind[i][k] != 0) v += (CapitalBarracksGrounds.noise(x, z, 4, 2621) - 0.5) * 1.1; // ragged contours
                    out[i][k] = kind[i][k] == 0 ? (int) Math.round(v) : (int) Math.floor(v + 0.5);
                }
            int steep = 0, worst = 0;
            List<String> where = new ArrayList<>(); // how far the laid ground steps between neighbours on the plot: logged, to be judged in the shots
            for (int i = 0; i + 1 < w; i++)
                for (int k = 0; k + 1 < d; k++) {
                    if (!plot(X0 + i, Z0 + k)) continue;
                    int dd = Math.max(plot(X0 + i + 1, Z0 + k) ? Math.abs(out[i + 1][k] - out[i][k]) : 0, plot(X0 + i, Z0 + k + 1) ? Math.abs(out[i][k + 1] - out[i][k]) : 0);
                    worst = Math.max(worst, dd);
                    if (dd >= 2 && steep++ < 8) where.add((X0 + i) + " " + (Z0 + k) + ":" + dd);
                }
            com.mechanical.Mechanical.LOGGER.info("The forecourt's ground: pad levels {}, {} steps of two or more, worst {}, at {}", java.util.Arrays.toString(level), steep, worst, where);
            return out;
        }

        private static double[][] blur(double[][] a, int r) {
            int w = a.length, d = a[0].length;
            double[][] b = new double[w][d], c = new double[w][d];
            for (int k = 0; k < d; k++)
                for (int i = 0; i < w; i++) {
                    double s = 0;
                    int m = 0;
                    for (int j = Math.max(0, i - r); j <= Math.min(w - 1, i + r); j++, m++) s += a[j][k];
                    b[i][k] = s / m;
                }
            for (int i = 0; i < w; i++)
                for (int k = 0; k < d; k++) {
                    double s = 0;
                    int m = 0;
                    for (int j = Math.max(0, k - r); j <= Math.min(d - 1, k + r); j++, m++) s += b[i][j];
                    c[i][k] = s / m;
                }
            return c;
        }
    }

    /** The group of the pad (x, z) lies on, or -1. */
    static int pad(int x, int z) {
        for (int[] p : PADS) if (x >= p[1] && x <= p[3] && z >= p[2] && z <= p[4]) return p[0];
        return -1;
    }

    static double padDistance(int x, int z) {
        double best = 1e9;
        for (int[] p : PADS) best = Math.min(best, Math.hypot(Math.max(0, Math.max(p[1] - x, x - p[3])), Math.max(0, Math.max(p[2] - z, z - p[4]))));
        return best;
    }

    static List<CapitalCastle.Part> parts() {
        List<CapitalCastle.Part> parts = new ArrayList<>();
        for (Piece piece : pieces()) {
            boolean ground = piece.name().equals("forecourt ground");
            parts.add(new CapitalCastle.Part(piece.name(), piece.x0(), piece.z0(), piece.x1(), piece.z1(), c -> {
                Lift lift = new Lift(c);
                int floor = c.town - 24 + LEVEL;
                new CapitalCraftsShape((x, y, z, code) -> {
                    int yy = y + lift.at(x, z);
                    c.w.set(x, yy, z, state(code, c.w.at(x, yy, z)));
                }).run(piece, floor);
                if (ground && c.ground != null) earth(c, lift, floor);
                if (piece.name().equals("forecourt grounds")) // the trees: the city's own, trunk and limbs of oak
                    for (int[] t : CapitalForecourtGrounds.TREES)
                        CapitalParade.tree((x, y, z, st) -> c.w.set(x, y, z, st), t[0], floor + lift.at(t[0], t[1]), t[1], t[0] * 31L + t[1] * 7L, false);
            }));
        }
        int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Post s : POSTS) {
            box[0] = Math.min(box[0], s.x());
            box[1] = Math.min(box[1], s.z());
            box[2] = Math.max(box[2], s.x());
            box[3] = Math.max(box[3], s.z());
        }
        parts.add(new CapitalCastle.Part("forecourt people", box[0], box[1], box[2], box[3], c -> { // last: each by what they keep
            Lift lift = new Lift(c);
            for (Post s : POSTS)
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + LEVEL + s.y() + lift.at(s.x(), s.z()), s.z(), FACING[s.facing()],
                        s.kind() instanceof ClericKind k ? CapitalCastleFolk.cleric(k) : s.kind() instanceof GuardKind k ? CapitalCastleFolk.guard(k)
                        : (l, p, yaw, seed) -> {
                            boolean female = s.sex() == 0 ? (seed & 1) != 0 : s.sex() == 2;
                            return s.kind() instanceof CitizenRole r ? CapitalCitizen.spawn(l, r, female, seed >> 1, List.of(p), List.of(yaw))
                                    : s.kind() instanceof TownRole r ? CapitalTownsperson.spawn(l, r, female, seed >> 1, List.of(p), List.of(yaw))
                                    : CapitalWorker.spawn(l, (WorkerJob) s.kind(), female, seed >> 1, List.of(p), List.of(yaw));
                        });
        }));
        return parts;
    }

    /**
     * Under and over the laid ground, where it leaves the field's: earth banked up under it where it stands higher (dirt,
     * grass at a bank's face is the ground piece's own top), the field cut away over it where it stands lower, so no hole
     * and no lip is left at any column.
     */
    private static void earth(CapitalCastle c, Lift lift, int floor) {
        BlockState dirt = Blocks.DIRT.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        for (int x = X0; x <= X1; x++)
            for (int z = Z0; z <= Z1; z++) {
                if (!plot(x, z)) continue;
                int top = floor + lift.at(x, z), nat = floor + lift.field(x, z);
                for (int y = nat + 1; y < top; y++) c.w.set(x, y, z, dirt);
                for (int y = top + 2; y <= nat + 1; y++) c.w.set(x, y, z, air);
            }
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /** The block of one of the forecourt's codes at world {@code pos}: its own tufts, else the slum's materials and the kit's before them (no boarded windows out here). */
    static BlockState state(int code, BlockPos pos) {
        switch (code & 255) {
            case TUFT:
                return Blocks.SHORT_GRASS.defaultBlockState();
            case FERN:
                return Blocks.FERN.defaultBlockState();
            case HEDGE:
                return ((code >> 8 & 15) == 1 ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.OAK_LEAVES).defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
            case PMUD:
                return Blocks.PACKED_MUD.defaultBlockState();
            case CASE, TILE, TSLAB, TSTAIR:
                return CapitalNobles.state(code, pos);
            default:
                return CapitalSlum.state(code, pos);
        }
    }
}
