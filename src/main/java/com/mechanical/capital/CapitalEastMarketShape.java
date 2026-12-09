package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;

import java.util.ArrayList;
import java.util.List;

/**
 * The East Craft Market's buildings as pure geometry (docs/capital-plan.md, "East Craft Market: bygget"), written with
 * {@link CapitalCraftsShape}'s cells, codes and house kit: no game types, so it is run and drawn outside the game.
 * {@link CapitalEastMarket} turns the codes into blocks, {@link CapitalEastMarketGrounds} lays the market round them.
 * <p>
 * The market roof (halle) stands on the square's long axis: nine bays of dressed oak posts with knee braces, plates and
 * tie beams, king posts to the ridge, a steep roof of russet shingles boarded under, framed gables over open ends, a
 * louvred lantern on the ridge and a stall either side in every bay. The rope walk runs along the south, from the
 * ropemaker's shop past its trestles to the sledge; the turner's and the furrier's shops stand at the south edge and the
 * weighhouse faces the roof's east gable: houses of the Craft Streets' kit with their own trades inside.
 */
final class CapitalEastMarketShape {
    /** The market's own furniture, numbered on after the Craft Streets' (see {@link CapitalCraftsShape#MORE}). */
    static final String[] F_SET = {"eastmarket_post", "eastmarket_stall_leather", "eastmarket_stall_rope", "eastmarket_stall_wood", "eastmarket_stall_baskets",
            "eastmarket_stall_metal", "eastmarket_stall_furs", "eastmarket_goods", "eastmarket_bales", "eastmarket_net_rack", "eastmarket_fur_rack", "eastmarket_wood_shelf",
            "eastmarket_rope_wheel", "eastmarket_rope_post", "eastmarket_rope_strand", "eastmarket_rope_sledge", "eastmarket_sign",
            "square_stall_produce", "square_stall_cloth", "square_stall_pots", "square_awning_madder", "square_awning_ochre", "square_awning_moss",
            "square_awning_lantern_madder", "square_awning_lantern_ochre", "square_awning_lantern_moss", "square_scales",
            "market_wagon", "market_hay_rack", "market_sack_barrow", "market_weigh_beam", "market_weigh_table", "market_reeve_desk",
            "order_roof_boards", "street_hitching_post", "street_signpost", "market_lamp_standard", "saddle_rack", "square_yoke"};

    // the market's own materials (the kit's are CapitalCraftsShape's, all under 32); a code is material | a << 8 | b << 12 | c << 16
    static final int SHINGLE = 40, SHSLAB = 41, SHSTAIR = 42, VERGE = 43, LOG = 44, LEAF = 45, LOUVRE = 46, FINIAL = 47;

    /** The roof's posts: the first and last x, the bay, the north and south rows, its axis; the plate's and the ridge's height. */
    static final int HX0 = 312, HX1 = 360, BAY = 6, HZN = -60, HZS = -46, HZC = -53, XC = 336, PLATE = 6, RIDGE = 14;
    /** The roof over all: two cells out over the gables, three out over the plates (the eaves). */
    static final int RX0 = HX0 - 2, RX1 = HX1 + 2, ROOF_N = HZN - 2, ROOF_S = HZS + 2;
    /** The rope walk's axis and its ends (the jack's cell, the sledge's). */
    static final int WALK_Z = -28, WALK_X0 = 303, WALK_X1 = 370;

    /** The market's houses of the kit: trade, plan x span (for the width), rows of the kit (unused here), storeys, gable, pitch, roof, limewash, stone, jetty, dormers, door right, seed. */
    static final House ROPEMAKER = new House("ropemaker", 0, 8, false, 1, true, 1, RED, 0, false, 1, false, false, 51),
            TURNER = new House("turner", 0, 8, false, 1, true, 1, RED, 1, false, 1, false, false, 52),
            FURRIER = new House("furrier", 0, 8, false, 1, false, 2, UMBER, 2, true, 1, true, true, 53),
            WEIGHHOUSE = new House("weighhouse", 0, 8, false, 0, true, 1, UMBER, 0, true, 0, false, false, 54);
    /** Where each stands: its origin (local x 0 of its front row) and turn (0 front north, 1 east, 3 west). */
    static final int[] ROPE_AT = {301, -32, 1}, TURNER_AT = {318, -13, 0}, FURRIER_AT = {344, -13, 0}, WEIGH_AT = {368, -49, 3};

    private CapitalEastMarketShape() {}

    /** World x, z of a kit house's local cell (as {@link CapitalCraftsShape}'s wx and wz; the market's houses are not mirrored but the furrier). */
    static int[] at(House h, int[] where, int lx, int lz) {
        int x = h.doorRight() ? h.w() - 1 - lx : lx, ox = where[0], oz = where[1];
        return switch (where[2]) {
            case 0 -> new int[] {ox + x, oz + lz};
            case 1 -> new int[] {ox - lz, oz + x};
            case 2 -> new int[] {ox - x, oz - lz};
            default -> new int[] {ox + lz, oz - x};
        };
    }

    /** A local facing of a kit house turned to the world's. */
    static int face(House h, int[] where, int f) {
        if (h.doorRight() && (f == E || f == W)) f ^= 2;
        return (f + where[2]) & 3;
    }

    static List<Piece> pieces() {
        List<Piece> l = new ArrayList<>();
        l.add(new Piece("eastmarket roof frame", RX0 - 1, ROOF_N, RX1 + 1, ROOF_S, CapitalEastMarketShape::frame));
        l.add(new Piece("eastmarket roof", RX0 - 1, ROOF_N, RX1 + 1, ROOF_S, CapitalEastMarketShape::roof));
        l.add(new Piece("eastmarket roof stalls", RX0, ROOF_N, RX1, ROOF_S, CapitalEastMarketShape::stalls));
        l.add(new Piece("eastmarket ropemaker", ROPE_AT[0] - 11, ROPE_AT[1] - 2, ROPE_AT[0] + 3, ROPE_AT[1] + 10, s -> s.workshop(ROPEMAKER, ROPE_AT[0], ROPE_AT[1], ROPE_AT[2], CapitalEastMarketShape::ropemaker)));
        l.add(new Piece("eastmarket rope walk", WALK_X0, WALK_Z - 1, WALK_X1, WALK_Z + 1, CapitalEastMarketShape::walk));
        l.add(new Piece("eastmarket turner", TURNER_AT[0] - 2, TURNER_AT[1] - 3, TURNER_AT[0] + 10, TURNER_AT[1] + 10, s -> s.workshop(TURNER, TURNER_AT[0], TURNER_AT[1], TURNER_AT[2], CapitalEastMarketShape::turner)));
        l.add(new Piece("eastmarket furrier", FURRIER_AT[0] - 2, FURRIER_AT[1] - 3, FURRIER_AT[0] + 10, FURRIER_AT[1] + 10, s -> s.workshop(FURRIER, FURRIER_AT[0], FURRIER_AT[1], FURRIER_AT[2], CapitalEastMarketShape::furrier)));
        l.add(new Piece("eastmarket weighhouse", WEIGH_AT[0] - 2, WEIGH_AT[1] - 10, WEIGH_AT[0] + 11, WEIGH_AT[1] + 2, s -> s.workshop(WEIGHHOUSE, WEIGH_AT[0], WEIGH_AT[1], WEIGH_AT[2], CapitalEastMarketShape::weighhouse)));
        return l;
    }

    // ------------------------------------------------------------------------------------------------ the market roof

    /** The roof's height at z: its stairs' cells, 45 degrees from the eaves (y 5) to the ridge (y 14). */
    static int roofY(int z) {
        return RIDGE - Math.abs(z - HZC);
    }

    static boolean postX(int x) {
        return x >= HX0 && x <= HX1 && (x - HX0) % BAY == 0;
    }

    /** A run of n cells from x eastward (or from z southward, along z), its ends as the models have them for the facing. */
    static void run(CapitalCraftsShape s, String what, int x, int y, int z, int n, int facing, int hold, boolean alongZ) {
        boolean lowFirst = facing == N || facing == E;
        for (int i = 0; i < n; i++) {
            int k = lowFirst ? i : n - 1 - i;
            s.set(what, alongZ ? x : x + i, y, alongZ ? z + i : z, facing, n == 1 ? 0 : k == 0 ? 1 : k == n - 1 ? 3 : 2, hold);
        }
    }

    /** The posts, the plates and tie beams, the king posts and ridge beam, the gables' frames, the lamps on the posts and under the ties. */
    private static void frame(CapitalCraftsShape s) {
        for (int x = HX0; x <= HX1; x += BAY)
            for (int z : new int[] {HZN, HZS}) {
                int f = z == HZN ? N : S;
                s.set("eastmarket_post", x, 1, z, f, 0, STANDS);
                s.set("eastmarket_post", x, 2, z, f, 1, FREE);
                s.set("eastmarket_post", x, 3, z, f, 1, FREE);
                s.set("eastmarket_post", x, 4, z, f, 2, FREE);
                s.set("eastmarket_post", x, 5, z, f, 3, FREE);
                s.set("market_wall_lantern", x, 3, z == HZN ? z + 1 : z - 1, f ^ 2, 0, LEANS); // on the post's inner face
            }
        for (int x = RX0; x <= RX1; x++) {
            s.put(x, PLATE, HZN, c(BEAM, 1));
            s.put(x, PLATE, HZS, c(BEAM, 1));
            s.put(x, RIDGE - 1, HZC, c(BEAM, 1)); // the ridge beam
        }
        for (int x = HX0; x <= HX1; x += BAY) {
            for (int z = HZN + 1; z < HZS; z++) s.put(x, PLATE, z, c(BEAM, 2));
            for (int y = PLATE + 1; y < RIDGE - 1; y++) s.put(x, y, HZC, c(BEAM, 0)); // the king post
            s.set("market_lantern", x, PLATE - 1, HZC, N, 0, HUNG);
            s.set("market_lantern", x, PLATE - 2, HZC, N, 1, FREE);
        }
        for (int x : new int[] {HX0, HX1}) gable(s, x);
    }

    /** A gable over its tie beam: ochre limewash between dark timbers in storeys of four rows, a louvre in the middle. */
    private static void gable(CapitalCraftsShape s, int x) {
        for (int z = HZN + 1; z < HZS; z++)
            for (int y = PLATE + 1; y <= roofY(z) - 2; y++) {
                int u = Math.floorMod(z - HZN - 1, 4), v = 3 - Math.floorMod(y - PLATE - 1, 4), pat = y - PLATE - 1 < 4 ? 0 : 2;
                if (z == HZC) s.put(x, y, z, c(BEAM, 0));
                else if (Math.abs(z - HZC) <= 1 && y >= PLATE + 3 && y <= PLATE + 4) s.put(x, y, z, LOUVRE);
                else s.put(x, y, z, TIMBER | 1 << 8 | pat << 12 | (u | v << 2) << 16 | 1 << 20);
            }
    }

    /** The shingles, the boards under them, the verge boards along the gables' rakes, the knob posts at the apexes, the louvred lantern on the ridge. */
    private static void roof(CapitalCraftsShape s) {
        for (int x = RX0; x <= RX1; x++)
            for (int z = ROOF_N; z <= ROOF_S; z++) {
                int dz = Math.abs(z - HZC), y = roofY(z);
                if (dz == 0) {
                    s.put(x, y, z, SHINGLE);
                    s.put(x, y + 1, z, c(SHSLAB, 0));
                } else if (x == RX0 || x == RX1) s.put(x, y, z, c(VERGE, z < HZC ? S : N)); // the verge course: one board over the gable's edge, no step showing
                else {
                    s.put(x, y, z, c(SHSTAIR, z < HZC ? S : N));
                    if (dz != 7) s.set("order_roof_boards", x, y - 1, z, z < HZC ? N : S, postX(x) ? 2 : Math.floorMod(x, 2), FREE);
                }
            }
        for (int x : new int[] {RX0, RX1}) s.put(x, RIDGE + 1, HZC, FINIAL); // in the ridge's slab at either gable
        // the lantern on the ridge over the middle bay: a shingled base, oak posts and louvres, its own little roof
        for (int x = XC - 1; x <= XC + 1; x++)
            for (int z = HZC - 1; z <= HZC + 1; z++) {
                s.put(x, RIDGE, z, SHINGLE);
                s.put(x, RIDGE + 1, z, SHINGLE);
                boolean corner = x != XC && z != HZC, mid = x == XC && z == HZC;
                for (int y = RIDGE + 2; y <= RIDGE + 3; y++) s.put(x, y, z, corner ? c(BEAM, 0) : mid ? AIR : LOUVRE);
                s.put(x, RIDGE + 4, z, mid ? SHINGLE : c(SHSTAIR, z < HZC ? S : z > HZC ? N : x < XC ? E : W));
            }
        s.put(XC, RIDGE + 5, HZC, c(SHSLAB, 0));
    }

    /** The trades under the roof, a stall either side in every bay: the stall's run, the stallholder's goods behind, low tables down the middle; goods under the eaves. */
    static final String[] ROOF_TRADES = {"rope", "leather", "baskets", "metal", "wood", "furs", "rope", "baskets", "leather", "wood", "furs", "metal", "baskets", "rope", "metal", "leather"};

    private static void stalls(CapitalCraftsShape s) {
        for (int b = 0; b < 8; b++) {
            int x0 = HX0 + b * BAY + 2;
            run(s, "eastmarket_stall_" + ROOF_TRADES[2 * b], x0, 1, HZN + 4, 3, S, STANDS, false);
            run(s, "eastmarket_stall_" + ROOF_TRADES[2 * b + 1], x0, 1, HZS - 4, 3, N, STANDS, false);
            for (int i = 0; i < 3; i++) {
                s.set(behind(ROOF_TRADES[2 * b], i), x0 + i, 1, HZN + 2, S, part(ROOF_TRADES[2 * b], i), STANDS);
                s.set(behind(ROOF_TRADES[2 * b + 1], i), x0 + i, 1, HZS - 2, N, part(ROOF_TRADES[2 * b + 1], i), STANDS);
            }
            run(s, b % 2 == 0 ? "square_stall_pots" : "square_stall_cloth", x0, 1, HZC, 3, b % 2 == 0 ? N : S, STANDS, false); // the low tables down the middle
            // under the eaves outside the posts: bales and sacks on the north side, baskets and a bench on the south
            s.set(b % 3 == 0 ? "street_sacks" : b % 3 == 1 ? "eastmarket_bales" : "street_barrels", x0, 1, HZN - 1, N, b % 4, STANDS);
            if (b % 2 == 0) s.set("eastmarket_bales", x0 + 2, 1, HZN - 1, N, (b + 1) % 4, STANDS);
            if (b % 2 == 1) run(s, "street_bench", x0, 1, HZS + 1, 2, S, STANDS, false);
            else s.set("eastmarket_goods", x0 + 1, 1, HZS + 1, S, b % 4 == 0 ? 0 : 3, STANDS);
        }
    }

    /** What stands behind a stallholder of a trade (the i-th cell of three). */
    private static String behind(String trade, int i) {
        return switch (trade) {
            case "metal" -> i == 1 ? "eastmarket_bales" : "street_crates";
            case "leather" -> i == 1 ? "eastmarket_goods" : "street_crates";
            default -> i == 1 ? "eastmarket_bales" : "eastmarket_goods";
        };
    }

    private static int part(String trade, int i) {
        return switch (trade) {
            case "baskets" -> i == 1 ? 2 : 0;
            case "rope" -> i == 1 ? 0 : 1;
            case "furs" -> i == 1 ? 1 : 2;
            case "wood" -> i == 1 ? 3 : 3;
            case "leather" -> i == 1 ? 2 : 1;
            default -> i == 1 ? 3 : 0;
        };
    }

    // ------------------------------------------------------------------------------------------------ the rope walk

    /** The jack before the ropemaker's shop, the trestles every sixth cell, the strands drawn out between, the laying top, the sledge at the far end. */
    private static void walk(CapitalCraftsShape s) {
        s.set("eastmarket_rope_wheel", WALK_X0, 1, WALK_Z, E, 0, STANDS);
        s.set("eastmarket_rope_wheel", WALK_X0, 2, WALK_Z, E, 1, FREE);
        for (int x = WALK_X0 + 1; x < WALK_X1; x++) {
            if ((x - WALK_X0) % 6 == 5) {
                s.set("eastmarket_rope_post", x, 1, WALK_Z, E, 0, STANDS);
                continue;
            }
            int part = x == 349 ? 3 : x < 334 ? 0 : x < 349 ? 1 : 2;
            s.set("eastmarket_rope_strand", x, 1, WALK_Z, E, part, FREE);
        }
        s.set("eastmarket_rope_sledge", WALK_X1, 1, WALK_Z, W, 0, STANDS);
    }

    // ------------------------------------------------------------------------------------------------ the houses' insides

    /** The ropemaker's: counters of rope and nets, coils on the floor, nets on racks, hemp in sacks, the hackle and the wheel for yarn. */
    private static void ropemaker(CapitalCraftsShape s) {
        s.runX("eastmarket_stall_rope", 2, 1, 0, 6, N);
        s.fp("eastmarket_sign", s.width() - 3, G, -1, N, 0, HUNG);
        s.tall("eastmarket_net_rack", 7, 1, 3, W, STANDS);
        s.tall("eastmarket_net_rack", 7, 1, 6, W, STANDS);
        s.fp("eastmarket_goods", 2, 1, 8, N, 1, STANDS);
        s.fp("eastmarket_goods", 3, 1, 8, N, 1, STANDS);
        s.fp("street_sacks", 6, 1, 8, N, 1, STANDS);
        s.fp("craft_spinning_wheel", 4, 1, 5, E);
        s.tall("craft_skein_rack", 1, 1, 4, E, STANDS);
        s.fp("market_stool", 3, 1, 5, E);
        s.fp("eastmarket_bales", 1, 1, 7, E, 0, STANDS);
    }

    /** The turner's and cooper's: counters of turned ware, the pole lathe, staves on the shaving horse, barrels in the making, a shelf of bowls. */
    private static void turner(CapitalCraftsShape s) {
        s.runX("eastmarket_stall_wood", 2, 1, 0, 6, N);
        s.fp("eastmarket_sign", s.width() - 3, G, -1, N, 3, HUNG);
        s.fp("craft_lathe", 5, 1, 4, W);
        s.fp("craft_shaving_horse", 2, 1, 7, E);
        s.fp("craft_barrel_new", 3, 1, 5, N, 0, STANDS);
        s.fp("craft_barrel_new", 6, 1, 7, N, 1, STANDS);
        s.fp("craft_stave_fire", 4, 1, 7, N);
        s.fp("craft_hoop_rack", 7, 2, 3, W, 0, LEANS);
        s.tall("eastmarket_wood_shelf", 7, 1, 5, W, STANDS);
        s.tall("eastmarket_wood_shelf", 1, 1, 4, E, STANDS);
        s.tall("craft_plank_stack", 3, 1, 8, N, LEANS);
        s.fp("street_barrels", 6, 1, 8, N, 2, STANDS);
    }

    /** The furrier's: counters of pelts, racks of furs, a hide in its frame, the fleshing beam, a bench to sew at, bundles of pelts. */
    private static void furrier(CapitalCraftsShape s) {
        s.runX("eastmarket_stall_furs", 2, 1, 0, 6, N);
        s.fp("eastmarket_sign", s.width() - 3, G, -1, N, 1, HUNG);
        s.tall("eastmarket_fur_rack", 7, 1, 3, W, STANDS);
        s.tall("eastmarket_fur_rack", 7, 1, 6, W, STANDS);
        s.tall("craft_hide_frame", 1, 1, 6, E, STANDS);
        s.fp("craft_fleshing_beam", 4, 1, 7, N);
        s.fp("craft_cobbler_bench", 4, 1, 4, N);
        s.fp("market_stool", 4, 1, 5, N);
        s.fp("eastmarket_goods", 2, 1, 8, N, 2, STANDS);
        s.fp("eastmarket_goods", 6, 1, 8, N, 2, STANDS);
    }

    /** The weighhouse: the weighmaster's table across the open front, the great balance, the toll clerk's desk, the strongbox, a shelf, goods waiting. */
    private static void weighhouse(CapitalCraftsShape s) {
        s.runX("market_weigh_table", 2, 1, 0, 6, N);
        s.tall("market_weigh_beam", 4, 1, 5, N, STANDS);
        s.runX("market_reeve_desk", 6, 1, 7, 2, N);
        s.fp("market_strongbox", 1, 1, 8, E);
        s.tall("market_shelf", 7, 1, 4, W, STANDS);
        s.fp("street_sacks", 2, 1, 8, N, 0, STANDS);
        s.fp("eastmarket_bales", 3, 1, 8, N, 3, STANDS);
        s.fp("eastmarket_bales", 1, 1, 3, E, 0, STANDS);
    }
}
