package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalSlumShape.*;

import java.util.ArrayList;
import java.util.List;

/**
 * What lies between the slum's houses (docs/capital-plan.md, "Slum: bygget"), pure geometry like {@link CapitalSlumShape}:
 * the ground (Rag Lane trodden to mud with a wet gutter down its middle and puddles in it, coarse at the wall feet; the
 * alley and ginnels; the well court's trodden mud and the broken flags round the well; the back yards' worn turf, mud by
 * the sties, dug beds); and what stands in it: the well, the washerwomen's tubs and lines, the brazier, the laundry hung
 * across the lane from jetty to jetty, lean-to sheds against the back walls, the pigsties in their hurdles, chicken coops,
 * the rag-and-bone yard, privies, woodpiles and handcarts, and the people out of doors.
 */
final class CapitalSlumGrounds {
    private CapitalSlumGrounds() {}

    /** The well's place in the court, the brazier's. */
    static final int WX = 132, WZ = 411, BX = 135, BZ = 414;

    static boolean plot(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1;
    }

    static boolean lane(int x, int z) {
        return z >= LZ0 && z <= LZ1;
    }

    static boolean house(int x, int z) {
        for (Home h : HOMES) if (x >= h.x0() && x <= h.x1() && z >= h.z0() && z <= h.z1()) return true;
        return false;
    }

    static boolean court(int x, int z) {
        return x >= CX0 && x <= CX1 && z >= CZ0 && z <= CZ1;
    }

    /** The dug beds: behind the soup kitchen (the sisters'), behind tenement d. */
    static final int[][] BEDS = {{139, 398, 145, 404}, {98, 437, 103, 443}, {124, 438, 130, 444}, {142, 440, 148, 446}};
    /** The sties' pens (inside their hurdles). */
    static final int[][] STIES = {{98, 398, 102, 401}, {108, 436, 112, 439}, {151, 437, 154, 440}};

    static boolean in(int[] b, int x, int z) {
        return x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3];
    }

    /** The ground at (x, z). */
    static int ground(int x, int z) {
        double n = h(x, z, 2510);
        if (house(x, z)) return MUD; // the houses' floors: beaten earth
        for (int[] b : BEDS) if (in(b, x, z)) return (z - b[1]) % 2 == 0 ? FARM : COARSE;
        for (int[] b : STIES) if (in(b, x, z)) return n < 0.55 ? WETMUD : TMUD;
        if (lane(x, z)) {
            if (z == 420) return n < 0.6 ? WETMUD : TMUD; // the gutter, wet
            if (h(x / 2, z, 2514) < 0.2 && Math.abs(z - 420) == 1) return WETMUD; // puddles spreading ragged from it, level with the lane
            boolean wallFoot = z == LZ0 || z == LZ1;
            if (wallFoot && n < 0.18) return GRASS;
            return n < 0.22 ? COARSE : n < 0.45 ? TMUD : TROD;
        }
        if (court(x, z)) {
            double r = Math.hypot(x - WX, z - WZ);
            if (r < 1.5) return c(FLAG, 1);
            if (r < 2.9) return n < 0.7 ? c(FLAG, n < 0.3 ? 2 : 1) : TMUD; // the well's ring of broken flags, gaps trodden in
            return n < 0.12 ? WETMUD : n < 0.3 ? COARSE : n < 0.75 ? TMUD : TROD;
        }
        boolean way = x >= AX0 && x <= AX1 && z < LZ0 || x >= SAX0 && x <= SAX1 && z > LZ1 || x >= GX0 && x <= GX1 && z < LZ0 || x >= SGX0 && x <= SGX1 && z > LZ1
                || x >= 105 && x <= 106 && z > LZ1;
        if (way) return n < 0.25 ? COARSE : n < 0.5 ? TMUD : TROD;
        // the yards: worn turf, bare patches, mud where the water is thrown
        return n < 0.35 ? GRASS : n < 0.6 ? COARSE : n < 0.72 ? TMUD : TROD;
    }

    static List<Piece> pieces() {
        return List.of(new Piece("slum ground", X0, Z0, X1, Z1, CapitalSlumGrounds::paving));
    }

    static List<Piece> outside() {
        return List.of(new Piece("slum yards", X0, Z0, X1, Z1, s -> furnish(s, new ArrayList<>())));
    }

    private static void paving(CapitalCraftsShape s) {
        for (int x = X0; x <= X1; x++)
            for (int z = Z0; z <= Z1; z++) {
                int g = ground(x, z);
                s.put(x, 0, z, g);
                if (g == FARM) s.put(x, 1, z, c(CROP, Math.floorMod(x / 2 + z, 4)));
            }
    }

    static List<Post> posts() {
        List<Post> l = new ArrayList<>();
        new CapitalCraftsShape((x, y, z, c) -> {}).run(new Piece("slum yards", X0, Z0, X1, Z1, s -> furnish(s, l)), 0);
        return l;
    }

    /** Laundry strung across the lane from jetty to jetty: x, height, and the cells between the two walls. */
    static final int[][] LINES = {{99, 8, 419, 421}, {101, 12, 419, 421}, {102, 8, 419, 421}, {108, 8, 419, 421}, {109, 12, 419, 421}, {112, 8, 419, 421},
            {124, 8, 419, 421}, {125, 16, 419, 421}, {126, 12, 419, 421}, {143, 8, 418, 421}, {145, 8, 418, 421}};

    private static void furnish(CapitalCraftsShape s, List<Post> posts) {
        // the laundry over the lane
        for (int[] l : LINES) for (int z = l[2]; z <= l[3]; z++) s.set("slum_laundry_line", l[0], l[1], z, E, Math.floorMod(l[0] * 3 + z + l[1], 4), FREE);
        // lamps: few, and far between
        for (int[] p : new int[][] {{106, 422}, {119, 418}, {134, 423}, {148, 418}, {CX0, 407}}) CapitalEastMarketGrounds.lamp(s, p[0], p[1]);

        // ---- the well court: the well, the washerwomen, the brazier, the pear tree, cards on a crate
        CapitalEastMarketGrounds.tall(s, "street_well", WX, 1, WZ, E, STANDS);
        s.set("slum_wash_tub", 129, 1, 412, E, 0, STANDS);
        s.set("slum_wash_tub", 129, 1, 413, E, 1, STANDS);
        s.set("prison_bucket", 130, 1, 410, N, 0, STANDS);
        CapitalInnGrounds.washing(s, 129, 416, 134, 416);
        s.set("brazier", BX, 1, BZ, N, 0, STANDS);
        s.set("street_bench", 136, 1, 416, N, 0, STANDS);
        s.set("crate", 135, 1, 409, N, 0, STANDS);
        s.set("market_stool", 134, 1, 409, E, 0, STANDS);
        s.set("market_stool", 136, 1, 409, W, 0, STANDS);
        CapitalInnGrounds.tree(s, 135, 407, 1, 3, 2.0, 2511);
        post(posts, "washerwoman at her tubs", 130, 412, W, WorkerJob.LAUNDRESS, 2);
        post(posts, "woman drawing water", 133, 411, W, WorkerJob.WATERCARRIER, 2);
        post(posts, "old man by the fire", 135, 415, N, CitizenRole.TENTDWELLER, 1);
        post(posts, "card player", 134, 408, S, TownRole.CARDPLAYER, 1);
        post(posts, "card player", 136, 410, W, TownRole.CARDPLAYER, 1);
        post(posts, "girl skipping by the well", 131, 414, E, CitizenRole.REFUGEECHILD, 2);

        // ---- the lane: children at play, beggars at the doors, the queue at the soup kitchen, a drunk asleep
        post(posts, "boy chasing a hoop", 113, 420, E, CitizenRole.REFUGEECHILD, 1);
        post(posts, "girl at hopscotch", 115, 419, W, CitizenRole.REFUGEECHILD, 2);
        post(posts, "urchin watching", 126, 421, N, TownRole.URCHIN, 0);
        post(posts, "beggar by the gin shop", 107, 419, S, TownRole.BEGGAR, 1);
        post(posts, "beggar at the alley mouth", 121, 421, W, TownRole.BEGGAR, 2);
        post(posts, "beggar by the soup kitchen", 139, 419, S, TownRole.BEGGAR, 1);
        int sd = home("soup kitchen").at(home("soup kitchen").w() / 2, 0)[0];
        post(posts, "first in the queue", sd, 418, N, CitizenRole.REFUGEE, 2);
        post(posts, "second in the queue", sd + 1, 419, W, CitizenRole.REFUGEE, 1);
        post(posts, "third in the queue", sd + 2, 419, W, CitizenRole.REFUGEECHILD, 0);
        post(posts, "drunk asleep against the wall", 153, 421, N, TownRole.DRUNK, 1);
        s.set("street_handcart", 146, 1, 421, E, 0, STANDS);
        s.set("street_barrels", 147, 1, 418, N, 0, STANDS);
        s.set("street_sacks", 97, 1, 418, N, 0, STANDS);

        // ---- behind tenement a: the sty in its hurdles, a lean-to with the coop, the swineherd
        pen(s, STIES[0]);
        s.set("slum_pig", 99, 1, 399, E, 0, STANDS);
        s.set("slum_pig", 101, 1, 400, W, 1, STANDS);
        s.set("trough", 102, 1, 398, W, 0, STANDS);
        s.set("hay", 98, 1, 401, N, 0, STANDS);
        leanTo(s, 97, 103, 406, 1, UMBER);
        s.set("slum_chicken_coop", 98, 1, 407, S, 0, STANDS);
        s.set("slum_chicken_coop", 99, 1, 407, S, 1, STANDS);
        s.set("street_woodpile", 102, 1, 408, S, 0, STANDS);
        s.set("prison_rushlight", 100, 3, 408, N, 0, LEANS);
        post(posts, "swineherd at the sty", 100, 403, N, WorkerJob.FARMER, 1);

        // ---- the rag-and-bone yard behind the gin shop and the pawnbroker's
        for (int x = 106; x <= 116; x += 2) s.set("slum_rag_pile", x, 1, 398, S, Math.floorMod(x, 3), FREE);
        s.set("slum_rag_pile", 115, 1, 401, W, 2, FREE);
        s.set("slum_rag_pile", 107, 1, 402, E, 1, FREE);
        s.set("street_handcart", 111, 1, 401, E, 0, STANDS);
        s.set("street_sacks", 113, 1, 403, N, 1, STANDS);
        s.set("street_crates", 114, 1, 403, N, 0, STANDS);
        s.set("wheelbarrow", 109, 1, 404, E, 0, STANDS);
        leanTo(s, 104, 117, 407, 1, RED);
        s.set("street_barrels", 105, 1, 408, S, 1, STANDS);
        s.set("crate", 110, 1, 408, S, 0, STANDS);
        s.set("prison_rushlight", 112, 3, 408, N, 0, LEANS);
        CapitalEastMarketGrounds.lamp(s, 110, 397);
        post(posts, "rag-and-bone man sorting", 112, 400, N, CitizenRole.PEDLAR, 1);
        post(posts, "girl picking rags", 108, 400, N, CitizenRole.REFUGEECHILD, 2);

        // ---- behind tenement b: a privy, wood
        s.set("privy", 126, 1, 405, W, 0, STANDS);
        s.set("street_woodpile", 122, 1, 407, S, 1, STANDS);
        s.set("prison_rushlight", 124, 3, 408, N, 0, LEANS);

        // ---- the sisters' garden behind the soup kitchen: beds of greens, a water butt, the gardener
        s.set("street_gutter_barrel", 146, 1, 408, S, 0, STANDS);
        s.set("wheelbarrow", 140, 1, 406, E, 0, STANDS);
        s.set("prison_rushlight", 142, 3, 408, N, 0, LEANS);
        CapitalEastMarketGrounds.lamp(s, 146, 397);
        post(posts, "woman hoeing the greens", 142, 405, N, WorkerJob.FARMER, 2);

        // ---- behind tenement c: coops, a line of washing
        s.set("slum_chicken_coop", 150, 1, 405, S, 1, STANDS);
        s.set("slum_chicken_coop", 154, 1, 405, S, 0, STANDS);
        CapitalInnGrounds.washing(s, 150, 400, 155, 400);
        s.set("slum_wash_tub", 152, 1, 402, N, 0, STANDS);
        s.set("prison_rushlight", 152, 3, 408, N, 0, LEANS);
        post(posts, "woman pegging out washing", 153, 401, N, WorkerJob.LAUNDRESS, 2);

        // ---- behind the south row
        s.set("prison_rushlight", 100, 3, 432, S, 0, LEANS);
        post(posts, "woman weeding", 100, 444, N, WorkerJob.FARMER, 2);
        s.set("wheelbarrow", 102, 1, 445, W, 0, STANDS);
        CapitalEastMarketGrounds.lamp(s, 106, 440);
        pen(s, STIES[1]);
        s.set("slum_pig", 110, 1, 437, N, 0, STANDS);
        s.set("trough", 112, 1, 439, W, 0, STANDS);
        leanTo(s, 107, 113, 433, -1, UMBER);
        s.set("street_woodpile", 108, 1, 431, N, 0, STANDS);
        s.set("privy", 116, 1, 432, N, 0, STANDS);
        s.set("street_woodpile", 118, 1, 431, N, 1, STANDS);
        leanTo(s, 123, 130, 434, -1, RED);
        s.set("slum_rag_pile", 124, 1, 432, N, 0, FREE);
        s.set("street_crates", 129, 1, 432, N, 1, STANDS);
        s.set("prison_rushlight", 126, 3, 432, S, 0, LEANS);
        CapitalInnGrounds.washing(s, 131, 438, 137, 438);
        s.set("slum_wash_tub", 133, 1, 435, N, 1, STANDS);
        CapitalEastMarketGrounds.lamp(s, 139, 436);
        post(posts, "boy fetching water", 135, 436, W, CitizenRole.REFUGEECHILD, 1);
        s.set("slum_chicken_coop", 142, 1, 435, N, 0, STANDS);
        s.set("slum_chicken_coop", 146, 1, 435, N, 1, STANDS);
        s.set("privy", 154, 1, 433, N, 0, STANDS);
        s.set("street_barrels", 150, 1, 433, N, 2, STANDS);
        CapitalEastMarketGrounds.lamp(s, 149, 444);
        leanTo(s, 131, 137, 433, -1, RED);
        s.set("street_woodpile", 136, 1, 432, N, 0, STANDS);
        leanTo(s, 149, 155, 434, -1, UMBER);
        pen(s, STIES[2]);
        s.set("slum_pig", 152, 1, 438, W, 1, STANDS);
        s.set("trough", 154, 1, 440, N, 0, STANDS);
        s.set("street_woodpile", 120, 1, 445, E, 1, STANDS);
        s.set("street_handcart", 133, 1, 446, W, 0, STANDS);
        post(posts, "old woman with her hens", 144, 437, N, CitizenRole.REFUGEE, 2);
    }

    static void post(List<Post> posts, String who, int x, int z, int f, Enum<?> kind, int sex) {
        posts.add(new Post(who, x, 1, z, f, kind, sex));
    }

    /** A pen of hurdles round box b (its gate on the south side's middle). */
    static void pen(CapitalCraftsShape s, int[] b) {
        int gate = (b[0] + b[2]) / 2;
        for (int x = b[0] - 1; x <= b[2] + 1; x++) {
            s.set("slum_hurdle", x, 1, b[1] - 1, N, 0, STANDS);
            s.set("slum_hurdle", x, 1, b[3] + 1, N, x == gate ? 1 : 0, STANDS);
        }
        for (int z = b[1]; z <= b[3]; z++) {
            s.set("slum_hurdle", b[0] - 1, 1, z, E, 0, STANDS);
            s.set("slum_hurdle", b[2] + 1, 1, z, E, 0, STANDS);
        }
    }

    /**
     * A lean-to along a back wall from x0 to x1: its fascia beam on posts at z (the outer edge), the roof a clean slope of
     * tile stairs climbing toward the wall (dz: +1 the wall lies south, -1 north) until it meets it.
     */
    static void leanTo(CapitalCraftsShape s, int x0, int x1, int z, int dz, int roof) {
        int wall = dz > 0 ? S : N;
        for (int x = x0; x <= x1; x++) {
            s.put(x, 3, z, c(BEAM, 1));
            for (int i = 0; ; i++) {
                int zz = z + dz * i;
                if (house(x, zz)) break;
                s.put(x, 4 + i, zz, c(TSTAIR, roof, wall, 0));
            }
        }
        for (int x : new int[] {x0, x1}) for (int y = 1; y <= 2; y++) s.put(x, y, z, c(BEAM, 0));
    }
}
