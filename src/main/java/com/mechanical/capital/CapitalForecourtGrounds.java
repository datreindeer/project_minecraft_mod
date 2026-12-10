package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalForecourtShape.*;
import static com.mechanical.capital.CapitalSlumShape.CROP;
import static com.mechanical.capital.CapitalSlumShape.FARM;
import static com.mechanical.capital.CapitalSlumShape.GRASS;
import static com.mechanical.capital.CapitalSlumShape.TMUD;
import static com.mechanical.capital.CapitalSlumShape.WETMUD;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.capital.CapitalSlumShape.Post;

/**
 * What lies between the forecourt's houses (docs/capital-plan.md, "Forecourt: bygget"), pure geometry like
 * {@link CapitalForecourtShape}: the ground (worn flags only at the gate's threshold; the road trodden with wheel ruts and
 * ragged verges; the muster ground trodden wide before the gate; the market lane; the caravanserai's worn yard; the side
 * track and the paths to the doors; the tannery's mud; the kitchen gardens' beds; turf and tufts everywhere else, the
 * field's own grass running in to the edges); and what stands in it: the guards at the threshold, the beggar, the well and
 * the horse trough, the toll barrier and tariff board, the scales, the waiting carts, the market's stalls and carts, the
 * wagon yard's hurdles, wagons, tents, campfires and picket line, the signpost, the wayside shrine, the milestones, the
 * cottagers' coops, sty and hives, the farrier's stocks, the hospice's benches, graves and herb beds, the orchard, the
 * tannery's vats, hide racks and bark; the lamps; and the people out of doors.
 */
final class CapitalForecourtGrounds {
    private CapitalForecourtGrounds() {}

    /** The plot: its box less the gatehouse's court and the gate towers' feet. */
    static boolean plot(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1 && !(z < 588 && x >= -12 && x <= 32);
    }

    // ------------------------------------------------------------------------------------------------ the road

    /** How far the gate's road bends off the gate's line at z (the ring's own curve, CapitalRing.GateHouse.road). */
    static double roadC(int z) {
        int v = z - CapitalForecourtShape.GZ;
        if (v < 23) return 0;
        double ph = Math.floorMod(CapitalForecourtShape.GX * 31 + CapitalForecourtShape.GZ * 17, 628) / 100.0, ramp = Math.min(1, (v - 23) / 22.0);
        double c = ramp * (2.4 * Math.sin(v * 0.065 + ph) + 1.1 * Math.sin(v * 0.17 + 2 * ph));
        if (v >= 88) {
            double t = Math.max(0, (112 - v) / 24.0);
            c *= t * t * (3 - 2 * t);
        }
        return c;
    }

    /** The road's middle x at z (the gate looks south: its local u runs west). */
    static int roadX(int z) {
        return CapitalForecourtShape.GX - (int) Math.round(roadC(z));
    }

    /** The road's half width at z, as the ring lays it. */
    static int roadHalf(int z) {
        int v = z - CapitalForecourtShape.GZ;
        return v < 33 ? 5 - (v - 23) / 5 : v > 58 ? 2 : 3;
    }

    static boolean road(int x, int z) {
        return z >= 585 && Math.abs(x - roadX(z)) <= roadHalf(z) + (h(x, z, 2611) < 0.3 ? 1 : 0);
    }

    // ------------------------------------------------------------------------------------------------ the places

    /** The caravanserai's hurdled yard (inside the hurdles), its east and south gates. */
    static final int CX0 = -83, CX1 = -49, CZ0 = 597, CZ1 = 629, EGZ0 = 602, EGZ1 = 606, SGX0 = -68, SGX1 = -64;
    /** The tannery's yard. */
    static final int TX0 = -88, TX1 = -55, TZ0 = 644, TZ1 = 669;
    /** The muster ground's middle and reach. */
    static final double MX = 5, MZ = 600, MRX = 23, MRZ = 13;

    /** The beds: the cottagers' kitchen gardens behind their houses, the homestead's, the hospice's herbs. x0 z0 x1 z1. */
    static final int[][] BEDS = {{-46, 654, -36, 657}, {-26, 653, -20, 657}, {-14, 653, -8, 657}, {-20, 627, -16, 630}, {36, 621, 41, 631},
            {37, 638, 41, 643}, {43, 638, 46, 643}, {37, 647, 41, 652}, {43, 647, 46, 652}};
    /** The strip fields south of the cottages, x0 z0 x1 z1 and a crop each, a balk of turf between. */
    static final int[][] STRIPS = {{-48, 661, -45, 671, 0}, {-43, 661, -40, 671, 2}, {-38, 661, -35, 671, 1}, {-33, 661, -30, 671, 0}, {-28, 661, -25, 671, 3},
            {-23, 661, -20, 671, 2}, {-18, 661, -15, 671, 0}, {-13, 661, -10, 671, 1}, {-8, 661, -5, 671, 3}};
    /** The trees (the city's own, CapitalParade.tree): the shrine's, the orchard over the road, lone ones in the fields and by the wall. */
    static final int[][] TREES = {{20, 639}, {31, 645}, {25, 653}, {36, 659}, {29, 667}, {41, 672}, {-8, 631}, {-62, 584}, {-80, 588}, {-93, 662}, {-50, 674}, {-22, 675}};
    /** The hedgerows: polylines of (x, z), a gap wherever the noise opens one. */
    static final int[][][] HEDGES = {{{-52, 674}, {-30, 675}, {-2, 674}}, {{-51, 642}, {-51, 672}}, {{47, 634}, {47, 678}}, {{16, 678}, {46, 678}},
            {{-86, 592}, {-66, 591}, {-50, 592}}, {{-94, 640}, {-94, 676}}};
    /** The sty's pen at the homestead (inside its hurdles). */
    static final int[] STY = {-38, 629, -35, 632};

    /** The tracks: polylines of (x, z) with a half width. */
    static final double[][][] TRACKS = {
            {{9, 637.5}, {-8, 638.5}, {-30, 638}, {-52, 638.5}, {-66, 638}},                                  // the side track west to the tannery
            {{-16, 604}, {-48, 604}},                                                                         // the market lane on to the wagon yard
            {{-66, 630}, {-66, 638}},                                                                         // the wagon yard's south gate to the track
            {{10, 626}, {23, 626}},                                                                           // the hospice's door
            {{-66, 638}, {-72, 643}, {-78, 650}},                                                             // into the tannery to the tanner's door
            {{-12, 638}, {-9, 643}}, {{-23, 638}, {-21, 644}}, {{-35, 638}, {-33, 643}}, {{-27, 638}, {-27, 634}},  // the cottage doors
            {{28, 631}, {22, 637}, {16, 643}},                                                                // the hospice to the shrine
            {{-27, 653}, {-27, 660}, {-27, 672}},                                                             // out to the strips
            {{13, 641}, {25, 643}, {36, 645}}};                                                               // over the road to the allotments
    static final double[] TRACK_W = {1.5, 2.6, 1.2, 1.0, 1.4, 0.7, 0.7, 1.0, 0.7, 0.7, 0.6, 0.6};

    static boolean hedge(int x, int z) {
        for (int[][] hd : HEDGES)
            for (int i = 0; i + 1 < hd.length; i++)
                if (CapitalInnGrounds.seg(x, z, hd[i][0], hd[i][1], hd[i + 1][0], hd[i + 1][1]) < 0.75) return h(x, z, 2622) > 0.1 && track(x, z) > 0.5 && !road(x, z);
        return false;
    }

    static int[] strip(int x, int z) {
        for (int[] b : STRIPS) if (x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3]) return b;
        return null;
    }

    static double track(int x, int z) {
        double best = 99;
        for (int t = 0; t < TRACKS.length; t++)
            for (int i = 0; i + 1 < TRACKS[t].length; i++)
                best = Math.min(best, CapitalInnGrounds.seg(x, z, TRACKS[t][i][0], TRACKS[t][i][1], TRACKS[t][i + 1][0], TRACKS[t][i + 1][1]) - TRACK_W[t]);
        return best;
    }

    static boolean house(int x, int z) {
        for (Home hm : HOMES) if (x >= hm.x0() && x <= hm.x1() && z >= hm.z0() && z <= hm.z1()) return true;
        return false;
    }

    static boolean in(int[] b, int x, int z) {
        return x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3];
    }

    static double muster(int x, int z) {
        double dx = (x - MX) / MRX, dz = (z - MZ) / MRZ;
        return dx * dx + dz * dz + (CapitalBarracksGrounds.noise(x, z, 4, 2612) - 0.5) * 0.45;
    }

    // ------------------------------------------------------------------------------------------------ the ground

    /** The ground at (x, z). */
    static int ground(int x, int z) {
        double n = h(x, z, 2610), m = CapitalBarracksGrounds.noise(x, z, 3, 2613), g = CapitalBarracksGrounds.noise(x, z, 5, 2614);
        if (house(x, z)) return COARSE;
        // the gate's threshold: worn flags and setts fraying out into the road
        int dg = Math.abs(x - CapitalForecourtShape.GX);
        if (z <= 592 && dg <= 8 - (z - 588) + (n < 0.4 ? 1 : 0)) return z <= 589 || n < 0.55 ? c(FLAG, n < 0.5 ? 2 : 1) : n < 0.8 ? c(COBBLE, 2) : TROD;
        for (int[] b : BEDS) if (in(b, x, z)) return (z - b[1]) % 2 == 0 ? FARM : COARSE;
        if (strip(x, z) != null) return FARM;
        double ap = Math.hypot(x - 14.5, (z - 645) * 0.8) + (n - 0.5) * 1.6; // the shrine's apron of flags, ragged into the turf
        if (ap < 2.6) return c(FLAG, n < 0.5 ? 2 : 1);
        if (ap < 3.4 && n < 0.5) return COARSE;
        if (road(x, z)) {
            int d = Math.abs(x - roadX(z)), hw = roadHalf(z);
            if (d == hw - 1 && n < 0.75) return n < 0.62 ? COARSE : CapitalBarracksShape.GRAVEL; // the wheel ruts
            if (d >= hw) return n < 0.35 ? GRASS : n < 0.6 ? COARSE : TROD;
            return m < 0.08 ? CapitalBarracksShape.GRAVEL : m > 0.78 ? COARSE : TROD;
        }
        double mu = muster(x, z);
        if (mu < 1 && z < 622) return m < 0.07 ? CapitalBarracksShape.GRAVEL : m > 0.82 ? COARSE : n < 0.1 ? TMUD : TROD;
        if (mu < 1.22 && z < 622) return n < 0.45 ? GRASS : n < 0.7 ? COARSE : TROD;
        for (int[] sh : SHEDS) if (x >= sh[0] && x <= sh[1] && Math.abs(z - sh[2]) <= 3) return n < 0.3 ? COARSE : n < 0.4 ? GRASS : TROD;
        double tr = track(x, z);
        if (tr < 0) return m < 0.25 ? COARSE : n < 0.12 ? CapitalBarracksShape.GRAVEL : TROD;
        if (tr < 0.9 && n < 0.5) return n < 0.25 ? COARSE : TROD; // a ragged verge
        if (x >= CX0 && x <= CX1 && z >= CZ0 && z <= CZ1) { // the wagon yard: worn to earth, grass at its corners
            double edge = Math.min(Math.min(x - CX0, CX1 - x), Math.min(z - CZ0, CZ1 - z));
            if (x <= CX0 + 3 && z >= 604 && z <= 628) return n < 0.4 ? PMUD : COARSE; // the picket line's trampled ground
            if (edge < 2 && g > 0.45) return GRASS;
            return g > 0.78 ? GRASS : m < 0.3 ? COARSE : TROD;
        }
        if (x >= TX0 && x <= TX1 && z >= TZ0 && z <= TZ1) { // the tannery: mud, wet round the vats
            boolean vats = x >= -76 && x <= -66 && z >= 648 && z <= 658;
            if (vats) return n < 0.45 ? PMUD : n < 0.75 ? COARSE : TROD;
            if (x <= TX0 + 2 || x >= TX1 - 2 || z >= TZ1 - 2 || z <= TZ0 + 1) return n < 0.7 ? GRASS : COARSE;
            return g > 0.45 ? GRASS : m < 0.2 ? PMUD : n < 0.5 ? COARSE : TROD; // worn only where the work is
        }
        if (x >= -40 && x <= -20 && z >= 626 && z <= 636 && g < 0.4) return n < 0.5 ? COARSE : TROD; // the homestead's yard, scratched by its hens
        return GRASS;
    }

    static List<Piece> pieces() {
        return List.of(new Piece("forecourt ground", X0, Z0, X1, Z1, CapitalForecourtGrounds::paving));
    }

    static List<Piece> outside() {
        return List.of(new Piece("forecourt grounds", X0, Z0, X1, Z1, s -> furnish(s, new ArrayList<>())));
    }

    private static void paving(CapitalCraftsShape s) {
        for (int x = X0; x <= X1; x++)
            for (int z = Z0; z <= Z1; z++) {
                if (!plot(x, z)) continue;
                int gr = ground(x, z);
                s.put(x, 0, z, gr);
                int[] st = strip(x, z);
                if (gr == FARM) s.put(x, 1, z, c(CROP, st != null ? st[4] : Math.floorMod(x / 2 + z, 4)));
                else if (hedge(x, z)) { // a hedgerow: hawthorn waist high, now and then a taller bush, the odd flowering one
                    double t = h(x, z, 2623);
                    s.put(x, 1, z, c(HEDGE, t > 0.9 ? 1 : 0));
                    if (t > 0.55) s.put(x, 2, z, c(HEDGE, t > 0.93 ? 1 : 0));
                }
                else if (gr == GRASS && !house(x, z)) { // tufts and the odd flower, as the field round it grows them
                    double t = h(x, z, 2615);
                    if (t < 0.22) s.put(x, 1, z, t < 0.05 ? FERN : TUFT);
                    else if (t > 0.985) s.put(x, 1, z, c(CapitalNoblesShape.FLOWER, Math.floorMod(x * 3 + z, 7)));
                    else s.put(x, 1, z, AIR);
                } else s.put(x, 1, z, AIR);
            }
    }

    static List<Post> posts() {
        List<Post> l = new ArrayList<>();
        new CapitalCraftsShape((x, y, z, c) -> {}).run(new Piece("forecourt grounds", X0, Z0, X1, Z1, s -> furnish(s, l)), 0);
        return l;
    }

    static void post(List<Post> posts, String who, int x, int z, int f, Enum<?> kind, int sex) {
        posts.add(new Post(who, x, 1, z, f, kind, sex));
    }

    /** A lantern on its post. */
    static void lantern(CapitalCraftsShape s, int x, int z) {
        for (int i = 0; i < 3; i++) s.set("market_lamp_standard", x, 1 + i, z, N, i, i == 0 ? STANDS : FREE);
    }

    static void two(CapitalCraftsShape s, String what, int x, int z, int f) {
        s.set(what, x, 1, z, f, 0, STANDS);
        s.set(what, x, 2, z, f, 1, FREE);
    }

    /** A run of hurdles from (x0, z0) to (x1, z1), straight, gaps where given (inclusive spans along the run). */
    static void hurdles(CapitalCraftsShape s, int x0, int z0, int x1, int z1, int g0, int g1) {
        boolean alongX = z0 == z1;
        for (int t = alongX ? x0 : z0; t <= (alongX ? x1 : z1); t++) {
            if (t >= g0 && t <= g1) continue;
            s.set("slum_hurdle", alongX ? t : x0, 1, alongX ? z0 : t, alongX ? N : E, t == g0 - 1 || t == g1 + 1 ? 1 : 0, STANDS);
        }
    }

    private static void furnish(CapitalCraftsShape s, List<Post> posts) {
        gate(s, posts);
        toll(s, posts);
        market(s, posts);
        caravanserai(s, posts);
        roadside(s, posts);
        cottages(s, posts);
        hospice(s, posts);
        tannery(s, posts);
        countryside(s, posts);
    }

    /** The threshold and the muster ground: the guards, the beggar, the notice board, the well and trough, the waiting folk, the minstrel and the children. */
    private static void gate(CapitalCraftsShape s, List<Post> posts) {
        CapitalEastMarketGrounds.lamp(s, -1, 589);
        CapitalEastMarketGrounds.lamp(s, 21, 589);
        post(posts, "halberdier at the threshold", 3, 589, S, GuardKind.HALBERDIER, 1);
        post(posts, "halberdier at the threshold", 17, 589, S, GuardKind.HALBERDIER, 1);
        post(posts, "sergeant of the gate", 20, 593, W, GuardKind.SERGEANT, 1);
        post(posts, "beggar by the gate", 1, 591, E, TownRole.BEGGAR, 1);
        s.set("prison_bucket", 0, 1, 591, E, 0, STANDS);
        two(s, "street_notice_board", -4, 590, S);
        // the well and the horse trough at the muster ground's west side
        two(s, "street_well", -9, 600, E);
        CapitalEastMarketShape.run(s, "trough", -7, 1, 596, 3, S, STANDS, false);
        s.set("prison_bucket", -8, 1, 602, E, 0, STANDS);
        s.set("hay", -3, 1, 596, S, 3, STANDS);
        post(posts, "water carrier at the well", -8, 599, W, WorkerJob.WATERCARRIER, 2);
        lantern(s, -10, 603);
        // folk waiting to be let in
        post(posts, "petitioner with his scroll", -1, 595, E, CitizenRole.PETITIONER, 1);
        post(posts, "petitioner's wife", -2, 596, E, CitizenRole.PETITIONER, 2);
        post(posts, "pedlar with his pack", 0, 599, N, CitizenRole.PEDLAR, 1);
        post(posts, "sellsword waiting for work", -5, 592, S, CitizenRole.MERCENARY, 1);
        s.set("street_sacks", -4, 1, 593, S, 0, STANDS);
        // the minstrel playing to the queue, the children
        post(posts, "minstrel playing to the queue", 24, 596, W, TownRole.BARD, 1);
        post(posts, "urchin dancing", 22, 597, E, TownRole.URCHIN, 0);
        post(posts, "girl listening", 26, 596, W, CitizenRole.REFUGEECHILD, 2);
        s.set("crate", 25, 1, 595, S, 0, STANDS);
        lantern(s, 27, 597);
    }

    /** The toll: the barrier across the road, the tariff board, the scales and the brazier at the customs house, the carts waiting; the officer and his guard, the carters. */
    private static void toll(CapitalCraftsShape s, List<Post> posts) {
        int z = 608;
        s.set("forecourt_toll_barrier", 3, 1, z, N, 0, STANDS);
        for (int x = 4; x <= 14; x++) s.set("forecourt_toll_barrier", x, 1, z, N, 1, FREE);
        s.set("forecourt_toll_barrier", 15, 1, z, N, 2, STANDS);
        two(s, "forecourt_toll_board", 17, 611, S);
        s.set("square_scales", 17, 1, 599, W, 0, STANDS);
        s.set("street_sacks", 16, 1, 599, W, 1, STANDS);
        CapitalEastMarketShape.run(s, "market_weigh_table", 17, 1, 603, 2, W, STANDS, true);
        s.set("brazier", 16, 1, 606, N, 0, STANDS);
        post(posts, "customs officer at the barrier", 16, 609, W, TownRole.CLERK, 1);
        post(posts, "guard at the barrier", 2, 609, S, GuardKind.SPEARMAN, 1);
        post(posts, "weighman at the scales", 18, 601, W, TownRole.MONEYCOUNTER, 1);
        lantern(s, 1, 606);
        // the queue on the road beyond the barrier
        CapitalEastMarketGrounds.cart(s, roadX(611), 611, N, 1);
        post(posts, "carter with his cart", roadX(611) - 2, 611, N, WorkerJob.CARTER, 1);
        CapitalEastMarketGrounds.wagon(s, roadX(616), 616, N);
        post(posts, "waggoner at his horses' place", roadX(616) + 2, 615, W, WorkerJob.CARTER, 1);
        s.set("street_handcart", roadX(621) - 2, 1, 621, N, 0, STANDS);
        post(posts, "farmer with his handcart", roadX(621) - 1, 622, N, WorkerJob.FARMER, 1);
        post(posts, "pilgrim on the road", roadX(625) + 1, 625, N, ClericKind.PILGRIM, 1);
        post(posts, "pilgrim on the road", roadX(626) + 2, 626, N, ClericKind.PILGRIM, 2);
        lantern(s, roadX(613) + 5, 613);
        lantern(s, roadX(624) + 5, 624);
        lantern(s, 19, 612); // by the tariff board
    }

    private static final String[] STALLS = {"square_stall_produce", "eastmarket_stall_baskets", "square_stall_produce", "square_stall_pots", "square_stall_produce", "square_stall_cloth"};
    private static final String[] BEHIND = {"street_crates", "street_sacks", "street_barrels", "eastmarket_bales"};

    /** The market: a stall in every bay of each shed facing the lane, the sellers behind, their goods at their backs; carts in the lane, two booths at its mouth; the shoppers. */
    private static void market(CapitalCraftsShape s, List<Post> posts) {
        Enum<?>[] sellers = {WorkerJob.FARMER, WorkerJob.SELLER, WorkerJob.FARMER, CitizenRole.POTTER, WorkerJob.SELLER, CitizenRole.WEAVER};
        for (int k = 0; k < SHEDS.length; k++) {
            int[] sh = SHEDS[k];
            boolean north = k == 0;
            int front = north ? sh[2] + 2 : sh[2] - 2, back = north ? sh[2] - 2 : sh[2] + 2, f = north ? S : N;
            int i = 0;
            for (int x0 = sh[0] + 1; x0 + 2 < sh[1]; x0 += 4, i++) {
                CapitalEastMarketShape.run(s, STALLS[(i + 3 * k) % STALLS.length], x0, 1, front, 3, f, STANDS, false);
                s.set(BEHIND[(i + k) % 4], x0, 1, back, f, (i + k) % 3, STANDS);
                s.set(BEHIND[(i + k + 1) % 4], x0 + 2, 1, back, f, (i + 2 * k) % 3, STANDS);
                if (i % 3 != 2 || k == 0) post(posts, (north ? "north" : "south") + " shed seller " + (i + 1), x0 + 1, north ? sh[2] + 1 : sh[2] - 1, f, sellers[(i + k) % sellers.length], i % 2 == 0 ? 2 : 1);
            }
        }
        // the lane between the sheds: carts and a hay wagon, the shoppers
        CapitalEastMarketGrounds.cart(s, -29, 602, E, 0);
        CapitalEastMarketGrounds.cart(s, -38, 606, W, 1);
        s.set("market_hay_rack", -45, 1, 604, E, 0, STANDS);
        post(posts, "goodwife with her basket", -33, 604, N, CitizenRole.PETITIONER, 2);
        post(posts, "porter with a sack", -25, 605, W, CitizenRole.PORTER, 1);
        post(posts, "traveller buying apples", -41, 603, S, TownRole.TRAVELLER, 1);
        // two booths at the lane's mouth by the muster ground, their sellers behind
        CapitalEastMarketGrounds.booth(s, -17, 600, S, 0);
        post(posts, "booth seller", -16, 599, S, WorkerJob.SELLER, 2);
        CapitalEastMarketGrounds.booth(s, -17, 608, N, 3);
        post(posts, "booth seller", -16, 609, N, WorkerJob.BAKER, 1);
        s.set("street_barrels", -18, 1, 611, N, 1, STANDS);
        lantern(s, -46, 601); // the lane's far end, by the wagon yard's gate
        lantern(s, -19, 613);
    }

    /** The caravanserai: hurdles round the yard, the caravan's wagons drawn up, its tents, two campfires with logs and bedrolls, the picket line with hay and troughs; the merchant and his drovers by the fire, a family by the other, the sellsword at the gate. */
    private static void caravanserai(CapitalCraftsShape s, List<Post> posts) {
        hurdles(s, CX0 - 1, CZ0 - 1, CX1 + 1, CZ0 - 1, Integer.MIN_VALUE, Integer.MIN_VALUE);
        hurdles(s, CX0 - 1, CZ1 + 1, CX1 + 1, CZ1 + 1, SGX0, SGX1);
        hurdles(s, CX0 - 1, CZ0, CX0 - 1, CZ1, Integer.MIN_VALUE, Integer.MIN_VALUE);
        hurdles(s, CX1 + 1, CZ0, CX1 + 1, CZ1, EGZ0, EGZ1);
        for (int x : new int[] {-80, -74, -68, -62}) CapitalEastMarketGrounds.wagon(s, x, 602, S);
        s.set("eastmarket_bales", -77, 1, 600, S, 0, STANDS);
        s.set("eastmarket_bales", -71, 1, 600, S, 2, STANDS);
        s.set("street_sacks", -65, 1, 600, S, 1, STANDS);
        s.set("street_barrels", -59, 1, 600, S, 0, STANDS);
        s.set("eastmarket_bales", -58, 1, 601, S, 1, STANDS);
        // the tents: the merchant's striped one, the drovers' plain ones, a lone small one
        CapitalEastMarketShape.run(s, "forecourt_tent_striped", -80, 1, 614, 3, N, STANDS, false);
        CapitalEastMarketShape.run(s, "forecourt_tent", -74, 1, 614, 3, N, STANDS, false);
        CapitalEastMarketShape.run(s, "forecourt_tent", -64, 1, 614, 2, N, STANDS, false);
        s.set("forecourt_tent", -54, 1, 625, N, 0, STANDS);
        // the merchant's fire: logs round it, bedrolls by the tents
        int fx = -70, fz = 621;
        s.set("forecourt_campfire", fx, 1, fz, N, 1, FREE);
        s.set("forecourt_log_seat", fx, 1, fz - 2, S, 1, STANDS);
        s.set("forecourt_log_seat", fx, 1, fz + 2, N, 0, STANDS);
        s.set("forecourt_bedroll", -76, 1, 618, E, 0, FREE);
        s.set("forecourt_bedroll", -63, 1, 618, W, 1, FREE);
        s.set("keg", -67, 1, 623, W, 0, STANDS);
        post(posts, "caravan merchant by his fire", fx - 2, fz, E, CitizenRole.SPICER, 1);
        post(posts, "drover warming his hands", fx + 2, fz, W, WorkerJob.STABLEHAND, 1);
        post(posts, "drover with his cup", fx + 1, fz - 2, S, WorkerJob.STABLEHAND, 1);
        post(posts, "caravan cook at the spit", fx - 1, fz + 2, N, WorkerJob.COOK, 2);
        // the second fire, a pot on its tripod, a family that travels with the caravan
        s.set("forecourt_campfire", -56, 1, 609, N, 0, FREE);
        s.set("forecourt_log_seat", -56, 1, 607, S, 0, STANDS);
        s.set("forecourt_log_seat", -58, 1, 609, E, 1, STANDS);
        post(posts, "tent dweller at the pot", -54, 609, W, CitizenRole.TENTDWELLER, 2);
        post(posts, "her child", -55, 611, N, CitizenRole.REFUGEECHILD, 0);
        s.set("forecourt_bedroll", -52, 1, 624, N, 0, FREE);
        // the picket line down the west hurdles, hay and troughs
        for (int z = 606; z <= 626; z++) s.set("forecourt_picket_line", -82, 1, z, E, (z - 606) % 5 == 0 ? 0 : 1, STANDS);
        s.set("hay", -80, 1, 609, E, 0, STANDS);
        s.set("hay", -80, 1, 610, E, 1, STANDS);
        CapitalEastMarketShape.run(s, "trough", -80, 1, 615, 2, E, STANDS, true);
        s.set("hay", -80, 1, 623, E, 2, STANDS);
        s.set("stables_saddle_horse", -78, 1, 626, E, 0, STANDS);
        s.set("stables_saddle_horse", -77, 1, 626, E, 1, STANDS);
        post(posts, "drover at the picket line", -80, 619, W, WorkerJob.STABLEHAND, 1);
        // the gate
        post(posts, "the caravan's sellsword at the gate", CX1 + 2, EGZ0 - 1, E, CitizenRole.MERCENARY, 1);
        post(posts, "pedlar haggling", -60, 606, N, CitizenRole.PEDLAR, 2);
        lantern(s, CX1 + 2, EGZ1 + 2);
        lantern(s, -79, 605);
        lantern(s, -58, 627);
        lantern(s, -78, 620);
        // the drovers' big fire in the middle of the yard, a lantern on a pole at each tent's mouth
        s.set("forecourt_campfire", -61, 1, 620, N, 0, FREE);
        s.set("forecourt_campfire", -60, 1, 620, N, 1, FREE);
        s.set("forecourt_log_seat", -61, 1, 622, N, 1, STANDS);
        s.set("forecourt_log_seat", -60, 1, 618, S, 0, STANDS);
        s.set("brazier", -58, 1, 622, N, 0, STANDS);
        post(posts, "drover telling a tale", -62, 619, E, WorkerJob.CARTER, 1);
        for (int x : new int[] {-81, -75, -65}) two(s, "forecourt_pole_lantern", x, 616, N);
        two(s, "forecourt_pole_lantern", -55, 627, N);
    }

    /** By the road: the signpost at the track's fork, the milestones, the wayside shrine and its pilgrims. */
    private static void roadside(CapitalCraftsShape s, List<Post> posts) {
        two(s, "street_signpost", 3, 635, W);
        s.set("forecourt_milestone", 4, 1, 624, E, 1, STANDS);
        s.set("forecourt_milestone", roadX(652) + 4, 1, 652, W, 0, STANDS);
        for (int i = 0; i < 3; i++) s.set("forecourt_wayside_shrine", 15, 1 + i, 645, W, i, i == 0 ? STANDS : FREE);
        s.set("forecourt_kneeler", 14, 1, 645, E, 0, STANDS);
        CapitalEastMarketShape.run(s, "street_bench", 17, 1, 647, 2, W, STANDS, true);
        post(posts, "pilgrim kneeling at the shrine", 13, 647, E, ClericKind.PILGRIM, 2);
        post(posts, "pilgrim at the shrine", 16, 643, S, ClericKind.PILGRIM, 1);
        post(posts, "pilgrim resting on the bench", 16, 648, W, ClericKind.PILGRIM, 1);
        lantern(s, 1, 640);
    }

    /** The cottages along the track: the farrier's stocks and hitching rail, the cottagers' benches, woodpiles and washing, the homestead's hens, sty and hives, the kitchen gardens, the orchard edge; the old man on his bench, the farrier's boy, the gardeners. */
    private static void cottages(CapitalCraftsShape s, List<Post> posts) {
        s.set("stables_shoeing_stocks", -39, 1, 642, N, 0, STANDS);
        s.set("stables_shoeing_stocks", -38, 1, 642, N, 1, STANDS);
        CapitalEastMarketShape.run(s, "street_hitching_post", -31, 1, 642, 3, N, STANDS, false);
        s.set("craft_quench_tub", -36, 1, 642, N, 0, STANDS);
        post(posts, "farrier's boy at the stocks", -37, 641, W, WorkerJob.STABLEHAND, 1);
        // the cottage: a bench by the door, wood stacked at its side, washing behind
        CapitalEastMarketShape.run(s, "street_bench", -13, 1, 642, 2, N, STANDS, false);
        post(posts, "old man on his bench", -12, 641, N, CitizenRole.TENTDWELLER, 1);
        s.set("street_woodpile", -15, 1, 646, E, 0, STANDS);
        s.set("street_woodpile", -15, 1, 647, E, 1, STANDS);
        CapitalInnGrounds.washing(s, -14, 653, -14, 657);
        // the basket-maker's: baskets out at the door
        s.set("craft_wool_baskets", -26, 1, 643, N, 0, STANDS);
        s.set("eastmarket_stall_baskets", -21, 1, 643, N, 0, STANDS);
        // the gardens and their gardeners
        for (int[] b : BEDS) if (b[0] < 0 && b[1] > 640) s.set("wheelbarrow", b[2] + 1, 1, b[1] + 1, W, 0, STANDS);
        post(posts, "gardener at his beds", -17, 655, W, WorkerJob.GARDENER, 1);
        post(posts, "woman weeding", -27, 655, E, WorkerJob.FARMER, 2);
        post(posts, "farrier's wife at her beans", -41, 658, N, WorkerJob.FARMER, 2);
        lantern(s, -17, 643);
        lantern(s, -30, 658);
        lantern(s, -42, 643);
        lantern(s, -16, 657);
        lantern(s, -43, 659);
        // the homestead across the track: hens, the sty, hives
        s.set("slum_chicken_coop", -31, 1, 629, E, 0, STANDS);
        s.set("slum_chicken_coop", -31, 1, 631, E, 1, STANDS);
        CapitalSlumGrounds.pen(s, STY);
        s.set("slum_pig", -37, 1, 630, E, 0, STANDS);
        s.set("slum_pig", -36, 1, 632, W, 1, STANDS);
        s.set("trough", -35, 1, 629, W, 0, STANDS);
        for (int x = -19; x >= -15; x -= 2) s.set("beehive", x, 1, 632, N, 0, STANDS);
        post(posts, "goodman feeding his hens", -30, 630, W, WorkerJob.FARMER, 1);
        lantern(s, -21, 635);
    }

    /** The hospice's front: benches and pilgrims resting, the little graveyard of those who died there, the herb garden and its sister. */
    private static void hospice(CapitalCraftsShape s, List<Post> posts) {
        Home hp = home("hospice");
        CapitalEastMarketShape.run(s, "street_bench", hp.x0() - 2, 1, 628, 2, W, STANDS, true);
        post(posts, "pilgrim resting", hp.x0() - 3, 629, E, ClericKind.PILGRIM, 1);
        for (int x = hp.x0(); x <= hp.x1(); x += 3) two(s, "cathedral_grave_cross", x, 634, N);
        post(posts, "sister in the herb garden", 38, 626, W, ClericKind.SISTER, 2);
        s.set("prison_bucket", 39, 1, 633, N, 0, STANDS);
        lantern(s, 20, 624);
        lantern(s, 36, 634);
        lantern(s, 42, 626);
    }

    /** The tannery, out along the track past the caravanserai: the vats in rows, the hide racks, the bark heaps, the fleshing beam out in the yard, the pump and trough, the dyer's vats; the tanner, his men, the dyer. */
    private static void tannery(CapitalCraftsShape s, List<Post> posts) {
        int k = 0;
        for (int x = -74; x <= -68; x += 3) for (int z = 650; z <= 656; z += 3) s.set("forecourt_tan_vat", x, 1, z, N, k++ % 2, STANDS);
        for (int z : new int[] {662, 666})
            for (int x = -80; x <= -74; x++) {
                s.set("forecourt_hide_rack", x, 1, z, N, 0, STANDS);
                s.set("forecourt_hide_rack", x, 2, z, N, 1, FREE);
            }
        s.set("forecourt_bark_heap", -84, 1, 658, N, 0, FREE);
        s.set("forecourt_bark_heap", -82, 1, 658, N, 1, FREE);
        s.set("forecourt_bark_heap", -85, 1, 661, E, 0, FREE);
        s.set("craft_fleshing_beam", -77, 1, 655, E, 0, STANDS);
        s.set("street_pump", -64, 1, 647, S, 0, STANDS);
        CapitalEastMarketShape.run(s, "trough", -62, 1, 647, 2, S, STANDS, false);
        for (int i = 0; i < 4; i++) s.set("craft_dye_vat", -74 + 2 * i, 1, 646, N, i, STANDS);
        s.set("wheelbarrow", -62, 1, 660, W, 0, STANDS);
        post(posts, "tanner at his vats", -70, 652, W, CitizenRole.LEATHERWORKER, 1);
        post(posts, "tanner's man plunging hides", -73, 655, E, WorkerJob.CLEANER, 1);
        post(posts, "scraper at the fleshing beam", -76, 655, W, CitizenRole.LEATHERWORKER, 1);
        post(posts, "dyer at her vats", -71, 648, N, CitizenRole.WEAVER, 2);
        lantern(s, -76, 649);
        lantern(s, -66, 654);
        lantern(s, -77, 664);
        lantern(s, -72, 658);
    }

    /** The countryside the forecourt runs out into: haystacks, the paddock's hurdles, the allotments' barrow, a scarecrow over the strips; the strip farmers and the old woman at the allotments. */
    private static void countryside(CapitalCraftsShape s, List<Post> posts) {
        for (int[] hs : new int[][] {{-3, 667}, {-56, 585}, {32, 674}}) { // haystacks: bales heaped two high
            for (int dx = 0; dx < 2; dx++)
                for (int dz = 0; dz < 2; dz++) s.set("hay", hs[0] + dx, 1, hs[1] + dz, dx == 0 ? E : W, (dx + 2 * dz) % 4, STANDS);
            s.set("hay", hs[0], 2, hs[1], E, 1, STANDS);
            s.set("hay", hs[0] + 1, 2, hs[1] + 1, W, 3, STANDS);
        }
        hurdles(s, 16, 661, 44, 661, 27, 30); // the paddock below the orchard
        hurdles(s, 16, 662, 16, 676, 668, 669);
        s.set("wheelbarrow", 42, 1, 645, N, 0, STANDS);
        s.set("prison_bucket", 36, 1, 645, N, 0, STANDS);
        post(posts, "old woman at her allotment", 41, 646, W, WorkerJob.GARDENER, 2);
        post(posts, "strip farmer hoeing", -34, 666, N, WorkerJob.FARMER, 1);
        post(posts, "boy scaring crows", -14, 664, S, CitizenRole.REFUGEECHILD, 0);
        lantern(s, 39, 645);
        lantern(s, -29, 664);
        lantern(s, -12, 668);
        lantern(s, -36, 668);
    }
}
