package com.mechanical.village;

import static com.mechanical.village.TownCastle.BEAM;
import static com.mechanical.village.TownCastle.COPING;
import static com.mechanical.village.TownCastle.E;
import static com.mechanical.village.TownCastle.N;
import static com.mechanical.village.TownCastle.S;
import static com.mechanical.village.TownCastle.TRIM;
import static com.mechanical.village.TownCastle.W;
import static com.mechanical.village.TownCastle.WALK;
import static com.mechanical.village.TownCastle.stair;

import java.util.List;

import com.mechanical.capital.CapitalBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** The yard of {@link TownCastle}: its ground and ways, the barracks and the drill ground, the stable, the town's storehouse, gardens and the well. */
final class TownCastleYard {
    private static final String TILES = "mechanical:capital_roof_tiles_umber", RUBBLE = "mechanical:martial_rubble";
    /** The yard's ways: from x,z to x,z, half their breadth, and 1 where they are laid with flags. */
    private static final double[][] WAYS = {{0, 41, 0, -10, 3, 1}, {0, 24, -37, 24, 1.5, 0}, {0, 22, 38, 18, 1.5, 0}, {4, 30, 35, 31, 1.5, 0}, {35, 31, 38, 18, 1.5, 0},
            {-34, 24, -36, 0, 1.5, 0}, {-36, 0, -36, -44, 1.5, 0}, {-36, -44, 34, -45, 1.5, 0}, {35, 18, 37, -44, 1.5, 0}, {21, -34, 21, -44, 1.5, 0}, {-48, -1, -36, -1, 1, 0},
            {48, -1, 36, -1, 1, 0}, {0, -48, 0, -45, 1, 0}, {-16, 41, 0, 38, 1.5, 0}, {16, 38, 0, 38, 1, 0}, {9, 41, 4, 38, 1, 0}, {-9, 41, -4, 38, 1, 0}, {-50, 38, -36, 37, 1, 0},
            {-36, 37, -34, 24, 1, 0}, {50, 38, 46, 31, 1, 0}, {46, 31, 35, 31, 1, 0}, {-52, -46, -36, -44, 1, 0}, {52, -46, 34, -45, 1, 0}};

    private final TownCastle c;
    private final Medieval m;
    private final TownCastleRooms r;

    TownCastleYard(TownCastle c) {
        this.c = c;
        m = c.m;
        r = new TownCastleRooms(c);
    }

    void build() {
        ground();
        barracks();
        drillGround();
        stable();
        storehouse();
        well(11, 12);
        gardens();
        posts();
    }

    // ---- the ground ----

    private static boolean drill(int x, int z) {
        return x >= -35 && x <= -7 && z >= 15 && z <= 38;
    }

    private void ground() {
        for (int x = -55; x <= 55; x++)
            for (int z = -51; z <= 43; z++) {
                if (TownCastle.inHouse(x, z) || !m.clear(x, -1, z) || !m.clear(x, 0, z) && !walkable(x, z)) continue;
                int n = c.noise(x, 3, z);
                String top = null;
                double near = 99;
                boolean flags = false;
                for (double[] w : WAYS) {
                    double dx = w[2] - w[0], dz = w[3] - w[1], t = Math.max(0, Math.min(1, ((x - w[0]) * dx + (z - w[1]) * dz) / (dx * dx + dz * dz)));
                    double d = Math.hypot(x - w[0] - t * dx, z - w[1] - t * dz) - w[4];
                    if (d < near) {
                        near = d;
                        flags = w[5] == 1;
                    }
                }
                if (Math.abs(x) <= 13 && z >= -15 && z <= 9) {
                    near = -1;
                    flags = true;
                }
                if (near <= 0.3) m.set(x, -1, z, CapitalBlocks.paving(flags ? CapitalBlocks.Paving.FLAG : CapitalBlocks.Paving.COBBLE, n < 55 ? 1 : n < 70 && near > -1 ? 2 : 0, new BlockPos(x, -1, z)));
                else if (near <= 1.6 && n < 55) top = n < 25 ? "gravel" : n < 40 ? "coarse_dirt" : "cobblestone";
                else if (drill(x, z)) top = n < 45 ? "packed_mud" : n < 75 ? "coarse_dirt" : n < 88 ? "gravel" : "dirt_path";
                else top = n < 4 ? "coarse_dirt" : "grass_block";
                if (top != null) c.put(x, -1, z, top);
                c.put(x, -2, z, "dirt");
                if (top != null && top.equals("grass_block") && n > 80) c.put(x, 0, z, n > 97 ? "dandelion" : "short_grass");
            }
    }

    /** A cell over which something stands on the ground (a step, a stair's side) that still wants ground under it. */
    private boolean walkable(int x, int z) {
        return m.blocks.get(m.world(x, 0, z)).getBlock() instanceof net.minecraft.world.level.block.StairBlock;
    }

    // ---- what the yard's buildings share ----

    private void rubble(int x, int y, int z) {
        c.put(x, y, z, RUBBLE);
    }

    /** A casement two high in a wall, its foot at y. */
    private void casement(int x, int y, int z, Direction out) {
        for (int i = 0; i <= 1; i++) c.put(x, y + i, z, "mechanical:capital_casement_lit[facing=" + out.getName() + ",half=" + (i == 0 ? "lower]" : "upper]"));
    }

    /** The timbered gable over a wall along x at z: from y up to the roof whose eave (lo, base) rises one in one. */
    private void gable(int x0, int x1, int z, int y, int lo, int hi, int base) {
        for (int x = x0; x <= x1; x++)
            for (int i = y; i < base + Math.min(x - lo, hi - x); i++) c.frame(x, i, z, x - x0, y - i + 3, Direction.Axis.X, 0);
    }

    // ---- the barracks ----

    private static final int BX0 = -50, BX1 = -38, BZ0 = 8, BZ1 = 34, LOFT = 6;

    /** Two floors against the western curtain: the mess, the stair and the armoury below, twelve beds in the jettied floor above. */
    private void barracks() {
        for (int x = BX0; x <= BX1 + 1; x++)
            for (int z = BZ0; z <= BZ1; z++) {
                boolean ew = x == BX0 || x == BX1, ns = z == BZ0 || z == BZ1, in = !ew && !ns && x < BX1;
                if (x <= BX1) {
                    for (int y = -4; y < LOFT - 1; y++) if (ew || ns) rubble(x, y, z); else if (y >= 0) c.put(x, y, z, "air");
                    if (!in) c.put(x, 0, z, COPING);
                    else m.set(x, -1, z, CapitalBlocks.paving(CapitalBlocks.Paving.FLAG, c.noise(x, 8, z) < 40 ? 1 : 0, new BlockPos(x, -1, z)));
                }
                c.put(x, LOFT - 1, z, x == BX1 + 1 || ns ? BEAM + (ns ? "[axis=x]" : "[axis=z]") : "spruce_planks");
                boolean out = x == BX1 + 1 || x == BX0 || ns;
                for (int y = LOFT; y <= LOFT + 4; y++)
                    if (!out) c.put(x, y, z, "air");
                    else if (x == BX0) c.put(x, y, z, "mechanical:white_lime_plaster");
                    else c.frame(x, y, z, ns ? x - BX0 + 2 : z - BZ0, LOFT + 4 - y, ns ? Direction.Axis.X : Direction.Axis.Z, 0);
            }
        for (int z = BZ0; z <= BZ1; z++) if ((z - BZ0) % 4 == 2) c.put(BX1 + 1, LOFT - 2, z, stair("dark_oak", W, true)); // the jetty's brackets
        // the roof, one in one, in umber tiles; its eave lies against the curtain's kerb
        int lo = -52, hi = -36, base = 9;
        c.roof(List.of(new TownCastle.Gable(false, lo, hi, BZ0 - 1, BZ1 + 1, base, 2), new TownCastle.Gable(true, 12, 16, -43, BX1 + 2, 11, 2),
                new TownCastle.Gable(true, 26, 30, -43, BX1 + 2, 11, 2)), TILES, "spruce_planks", -51, 0);
        for (int x = BX0; x <= BX1 + 1; x++) for (int z = BZ0 + 1; z < BZ1; z++)
            for (int y = LOFT; y < base + Math.min(x - lo, hi - x) - 1; y++) if (x > BX0 && x <= BX1) c.put(x, y, z, "air");
        for (int z : new int[] {BZ0, BZ1}) gable(BX0, BX1 + 1, z, LOFT + 4, lo, hi, base);
        for (int dz : new int[] {14, 28}) for (int k = -2; k <= 2; k++) for (int y = LOFT + 4; y < 13 - Math.abs(k); y++)
            c.put(BX1 + 1, y, dz + k, Math.abs(k) == 2 ? BEAM + "[axis=y]" : "mechanical:white_lime_plaster");
        for (int z = BZ0 + 3; z < BZ1 - 1; z += 4) {
            casement(BX1 + 1, LOFT + 1, z, E);
            if (z != 23) c.window(E, BX1, 1, z, 1, 2, false);
        }
        for (int x : new int[] {-46, -42}) {
            casement(x, LOFT + 1, BZ0, N);
            casement(x, LOFT + 1, BZ1, S);
            c.window(N, x, 1, BZ0, 1, 2, false);
            c.window(S, x, 1, BZ1, 1, 2, false);
        }
        casement(-44, LOFT + 6, BZ0, N);
        casement(-44, LOFT + 6, BZ1, S);
        // the doors: the mess and the armoury
        for (int z : new int[] {20, 25}) {
            for (int y = 0; y <= 2; y++) for (int k = -1; k <= 1; k++) c.put(BX1, y, z + k, TRIM);
            c.door(BX1, 0, z, W, "left");
            m.set(BX1, -1, z, CapitalBlocks.paving(CapitalBlocks.Paving.FLAG, 1, new BlockPos(BX1, -1, z)));
        }
        m.flag(BX1 + 1, 3, 22, "_wall_banner[facing=east]");
        c.put(BX1 + 1, 2, 23, "wall_torch[facing=east]");
        // the stair along the back wall
        for (int k = 0; k < LOFT; k++)
            for (int x = BX0 + 1; x <= BX0 + 2; x++) {
                c.put(x, k, 18 + k, stair("spruce", S, false));
                if (k > 0) c.put(x, k - 1, 18 + k, stair("spruce", N, true));
                if (k >= 2) c.put(x, LOFT - 1, 18 + k, "air");
            }
        for (int z = 19; z <= 23; z++) c.put(BX0 + 3, LOFT, z, "spruce_fence");
        for (int x = BX0 + 1; x <= BX0 + 2; x++) c.put(x, LOFT, 19, "spruce_fence");
        // the mess
        for (int z = 10; z <= 17; z += 5) {
            r.run(-46, 0, z + 1, 6, 1, 0, "melee_hall_table", N);
            r.run(-46, 0, z, 6, 1, 0, "melee_hall_bench", S);
            r.run(-46, 0, z + 2, 6, 1, 0, "melee_hall_bench", N);
        }
        for (int z = 10; z <= 16; z += 2) r.pc(-49, 0, z, z == 12 ? "village_dresser" : "keg", E, z == 12 ? 0 : 1);
        r.pc(-49, 0, 9, "cooking_pot", S);
        r.pc(-39, 0, 17, "barracks_roster", W);
        for (int x : new int[] {-47, -41}) c.put(x, LOFT - 2, 14, "lantern[hanging=true]");
        // the armoury behind its screen
        for (int x = BX0 + 1; x < BX1; x++) for (int y = 0; y < LOFT - 1; y++) c.put(x, y, 26, y == 0 || y == 4 || x % 3 == 0 ? BEAM + (x % 3 == 0 ? "[axis=y]" : "[axis=x]") : "spruce_planks");
        c.door(-44, 0, 26, S, "left");
        for (int z = 28; z <= 32; z++) {
            if (z % 2 == 0) r.tall(-49, 0, z, "melee_armour_stand", E); else r.pc(-49, 0, z, "melee_arms_chest", E);
            if (z % 2 == 1) r.pc(-49, 2, z, "weapon_rack", E, z % 4 == 1 ? 0 : 1);
        }
        for (int x = -48; x <= -40; x++) if (x % 2 != 0) r.tall(x, 0, 33, x % 4 == -1 ? "melee_spear_rack" : "melee_weapon_rack", N); else r.pc(x, 0, 33, "arrow_barrel", N);
        for (int z : new int[] {28, 31}) r.pc(-39, 0, z, "weapon_stand", W);
        r.run(-45, 0, 30, 3, 1, 0, "archery_fletcher_bench", N);
        c.put(-44, LOFT - 2, 29, "lantern[hanging=true]");
        // twelve beds and their lockers in two rows
        for (int i = 0; i < 12; i++) {
            int row = i < 8 ? 0 : 1, z = row == 0 ? 10 + 3 * i : new int[] {10, 13, 29, 32}[i - 8];
            int x = row == 0 ? BX1 : BX0 + 1;
            Direction head = row == 0 ? E : W;
            r.bed(x, LOFT, z, head, "soldier", "brown");
            r.pc(x - 2 * head.getStepX(), LOFT, z, "barracks_footlocker", head.getOpposite(), i & 1);
            r.pc(x, LOFT + 1, z + 1, "barracks_kit_pegs", head.getOpposite(), i & 1);
        }
        r.run(-45, LOFT, 26, 3, 0, 1, "melee_hall_table", E);
        for (int z = 26; z <= 28; z++) r.pc(-46, LOFT, z, "melee_stool", E);
        for (int z : new int[] {12, 21, 30}) {
            for (int x = -49; x <= -39; x++) if (m.clear(x, LOFT + 5, z)) c.put(x, LOFT + 5, z, BEAM + "[axis=x]");
            c.put(-44, LOFT + 4, z, "lantern[hanging=true]");
        }
    }

    // ---- the drill ground ----

    private void drillGround() {
        for (int i = 0; i < 4; i++) {
            int x = -32 + 5 * i;
            r.tall(x, 0, 37, i % 2 == 0 ? "melee_training_dummy" : "melee_pell", N);
            m.post(x, 0, 36, "soldier_drill", S);
        }
        for (int i = 0; i < 2; i++) { // the butts, shot at from twelve paces
            int x = -30 + 4 * i;
            r.pc(x, 0, 16, "archery_butt", S);
            r.pc(x + 1, 0, 16, "archery_straw_bale", S);
            r.pc(x - 1, 0, 16, "archery_straw_bale", S);
            m.post(x, 0, 28, "soldier_drill", N);
            r.pc(x + 1, 0, 29, "arrow_barrel", N);
        }
        r.tall(-13, 0, 19, "quintain", W);
        r.run(-20, 0, 16, 4, 1, 0, "rail", S);
        for (int x : new int[] {-19, -17}) r.pc(x, 0, 17, "weapon_stand", S);
        r.pc(-11, 0, 36, "melee_water_barrel", N);
        r.pc(-12, 0, 33, "melee_weights", W);
        r.run(-9, 0, 26, 4, 0, 1, "cathedral_bench", E);
    }

    // ---- the stable ----

    private static final int SX0 = 38, SX1 = 50, SZ0 = 5, SZ1 = 28;

    /** Seven stalls along the eastern curtain, open to the yard between posts, harness and hay across the aisle. */
    private void stable() {
        int lo = 36, hi = 52, base = 5;
        for (int x = SX0; x <= SX1; x++)
            for (int z = SZ0; z <= SZ1; z++) {
                boolean ns = z == SZ0 || z == SZ1;
                for (int y = 0; y <= 4; y++) c.put(x, y, z, "air");
                c.put(x, -1, z, x >= 47 ? c.noise(x, 2, z) < 60 ? "hay_block" : "coarse_dirt" : c.noise(x, 2, z) < 70 ? "cobblestone" : "gravel");
                if (ns || x == SX1) for (int y = -4; y <= 4; y++) if (y <= 1) rubble(x, y, z); else c.frame(x, y, z, ns ? x - SX0 : z - SZ0, 4 - y, ns ? Direction.Axis.X : Direction.Axis.Z, 0);
            }
        for (int z = SZ0; z <= SZ1; z++) { // the open front
            c.put(SX0, 5, z, BEAM + "[axis=z]");
            int bay = (z - SZ0) % 6;
            if (bay == 0 || z == SZ1) {
                c.put(SX0, 0, z, COPING);
                for (int y = 1; y <= 4; y++) c.put(SX0, y, z, BEAM + "[axis=y]");
            } else if (bay == 1 || bay == 5 && z != SZ1 - 1) c.put(SX0, 4, z, stair("dark_oak", bay == 1 ? N : S, true));
        }
        c.put(SX0, 4, SZ1 - 1, stair("dark_oak", S, true));
        c.roof(List.of(new TownCastle.Gable(false, lo, hi, SZ0 - 1, SZ1 + 1, base, 2)), TILES, "spruce_planks", -99, 51);
        for (int z : new int[] {SZ0, SZ1}) gable(SX0, SX1, z, 5, lo, hi, base);
        for (int z = SZ0 + 6; z < SZ1; z += 6) { // tie beams, hay laid across them
            for (int x = SX0 + 1; x < SX1; x++) c.put(x, 5, z, BEAM + "[axis=x]");
            for (int y = 6; y < 11; y++) c.put(44, y, z, BEAM + "[axis=y]");
            c.put(43, 4, z, "lantern[hanging=true]");
        }
        for (int x = 46; x <= 49; x++) for (int z = SZ0 + 1; z < SZ1; z++) {
            c.put(x, 5, z, "spruce_planks");
            if (c.noise(x, 6, z) < 70 && x >= 47) c.put(x, 6, z, "hay_block");
        }
        for (int i = 0; i <= 7; i++) {
            int z = SZ0 + 1 + 3 * i;
            if (i > 0 && i < 8) for (int x = 47; x <= 49; x++) r.pc(x, 0, z - 1 + 0, "stall", W, x == 47 ? 1 : 0);
            if (z + 1 >= SZ1) break;
            r.pc(49, 0, z, i % 2 == 0 ? "stables_manger" : "trough", W);
            r.pc(49, 1, z + 1 < SZ1 && i < 7 ? z : z, "hay_rack", W);
        }
        for (int z = SZ0 + 1; z < SZ1; z++) { // harness, hay and carts along the front
            int bay = (z - SZ0) % 6;
            if (bay == 1) r.pc(39, 0, z, "hay", E, z % 4);
        }
        r.tall(40, 0, SZ0 + 1, "stables_saddle_horse", S);
        r.tall(42, 0, SZ0 + 1, "stables_saddle_horse", S);
        for (int x = 40; x <= 45; x += 2) r.pc(x + 1, 2, SZ0 + 1, "stables_harness_pegs", S, x % 3);
        r.pc(44, 0, SZ1 - 1, "stables_grooming", N);
        r.pc(42, 0, SZ1 - 1, "village_chest", N);
        r.pc(41, 0, SZ1 - 1, "sacks", N);
        r.pc(36, 0, 14, "mounting_block", W);
        r.run(36, 0, 8, 3, 0, 1, "street_hitching_post", W);
        r.run(36, 0, 24, 3, 0, 1, "trough", W);
        m.post(45, 0, 13, "stablehand", E);
        m.post(43, 0, 25, "stablehand", S);
    }

    // ---- the storehouse ----

    private static final int DX0 = 27, DX1 = 45, DZ0 = 33, DZ1 = 43;

    /** The town's shared store against the south curtain: fourteen barrels and chests round the storekeeper's place, goods to the rafters. */
    private void storehouse() {
        int lo = DZ0 - 2, hi = DZ1 + 3, base = 5, mid = 36;
        for (int x = DX0; x <= DX1; x++)
            for (int z = DZ0; z <= DZ1; z++) {
                boolean ew = x == DX0 || x == DX1, ns = z == DZ0 || z == DZ1;
                for (int y = -4; y <= 5; y++) if (ew || ns) rubble(x, y, z); else if (y >= 0) c.put(x, y, z, "air");
                if (!ew && !ns) c.put(x, -1, z, "spruce_planks");
                if ((ew || ns) && (x % 6 == 3 || ew && ns)) for (int y = 0; y <= 4; y += 2) c.put(x, y, z, COPING);
            }
        c.roof(List.of(new TownCastle.Gable(true, lo, hi, DX0 - 1, DX1 + 1, base, 2), new TownCastle.Gable(false, mid - 3, mid + 3, DZ0 - 2, 38, 8, 2)), TILES, "spruce_planks", -99, 99);
        for (int x = DX0 - 1; x <= DX1 + 1; x++) for (int z = DZ1 + 1; z <= hi; z++) // the roof ends at the curtain's face
            for (int y = base; y <= base + 8; y++) if (y < WALK - 1 && z >= 44) c.ashlar(x, y, z);
        for (int x : new int[] {DX0, DX1}) for (int z = DZ0; z <= DZ1; z++)
            for (int y = 6; y < base + Math.min(z - lo, hi - z); y++) c.frame(x, y, z, z - DZ0, y - 6, Direction.Axis.Z, 0);
        for (int x = DX0 + 1; x < DX1; x++) for (int z = DZ0 + 1; z < DZ1; z++)
            for (int y = 6; y < base + Math.min(z - lo, hi - z) - 1; y++) c.put(x, y, z, "air");
        // the hoisting gable over the doors
        for (int k = -2; k <= 2; k++) for (int y = 6; y < 8 + 3 - Math.abs(k); y++) c.frame(mid + k, y, DZ0, k + 2, y, Direction.Axis.X, 0);
        for (int i = 0; i <= 1; i++) c.put(mid, 7 + i, DZ0, "spruce_trapdoor[open=true,facing=north,half=bottom]");
        c.put(mid, 9, DZ0 - 1, BEAM + "[axis=z]");
        c.put(mid, 8, DZ0 - 1, "iron_chain");
        for (int k = -2; k <= 2; k++) for (int y = 0; y <= 3; y++) c.put(mid + k, y, DZ0, Math.abs(k) == 2 || y == 3 ? TRIM : "air");
        for (int k = -1; k <= 1; k++) {
            m.set(mid + k, -1, DZ0, CapitalBlocks.paving(CapitalBlocks.Paving.FLAG, 1, new BlockPos(mid + k, -1, DZ0)));
            c.put(mid + k, 2, DZ0, Math.abs(k) == 1 ? stair(TRIM, k < 0 ? W : E, true) : "air");
        }
        for (int x : new int[] {30, 42}) c.window(N, x, 2, DZ0, 2, 2, false);
        c.window(W, DX0, 2, 38, 2, 2, false);
        c.window(E, DX1, 2, 38, 2, 2, false);
        // within three blocks of the storekeeper's place
        for (int x = mid - 3; x <= mid + 3; x++) for (int y = 0; y <= 1; y++)
            c.put(x, y, DZ1 - 1, x == mid && y == 0 || x == mid ? "chest[facing=north]" : "mechanical:storage_barrel[facing=north]");
        for (int s = -1; s <= 1; s += 2) for (int y = 0; y <= 1; y++) c.put(mid + 3 * s, y, DZ1 - 2, "mechanical:storage_barrel[facing=" + (s < 0 ? "east]" : "west]"));
        c.put(mid, 1, DZ1 - 1, "air");
        m.post(mid, 0, DZ1 - 3, "storekeeper", S);
        r.pc(mid + 3, 0, DZ1 - 4, "eldrin_desk", W);
        r.pc(mid + 3, 0, DZ1 - 5, "village_records", W);
        // the rest of the town's goods in stacks either side of the cart way
        String[] goods = {"crate", "sacks", "keg", "street_crates", "crate", "street_barrels", "street_sacks"};
        for (int x = DX0 + 1; x < DX1; x++)
            for (int z = DZ0 + 1; z < DZ1; z++) {
                if (Math.abs(x - mid) <= 4 || z == 38 || z == DZ0 + 1 && Math.abs(x - mid) < 7) continue;
                int n = c.noise(x, 4, z);
                if (n > 82) continue;
                String g = goods[n % goods.length];
                r.pc(x, 0, z, g, x < mid ? E : W, g.equals("keg") ? n % 4 : 0);
                if (g.equals("crate")) for (int y = 1; y <= n % 3; y++) r.pc(x, y, z, "crate", N);
            }
        for (int x : new int[] {30, 36, 42}) {
            for (int z = DZ0 + 1; z < DZ1; z++) c.put(x, 5, z, BEAM + "[axis=z]");
            c.put(x, 4, 38, "lantern[hanging=true]");
        }
        for (int s = -1; s <= 1; s += 2) c.put(mid + 3 * s, 2, DZ0 - 1, "wall_torch[facing=north]");
        r.run(29, 0, DZ0 - 2, 2, 1, 0, "street_handcart", N);
        r.pc(41, 0, DZ0 - 1, "street_barrels", N);
        r.pc(42, 0, DZ0 - 1, "street_crates", N);
        r.pc(43, 0, DZ0 - 1, "market_sack_barrow", N);
    }

    // ---- the well, gardens and what stands about ----

    private void well(int cx, int cz) {
        for (int x = -2; x <= 2; x++)
            for (int z = -2; z <= 2; z++) {
                int ax = Math.abs(x), az = Math.abs(z);
                boolean rim = Math.max(ax, az) == 1;
                if (ax == 2 || az == 2) {
                    if (ax != 2 || az != 2) c.put(cx + x, -1, cz + z, COPING);
                    c.put(cx + x, 4, cz + z, stair(TILES, TownCastle.inward(x, z), false));
                } else {
                    for (int y = -6; y <= -1; y++) c.put(cx + x, y, cz + z, rim ? "cobblestone" : y < -1 ? "water" : "air");
                    c.put(cx + x, 0, cz + z, rim ? ax + az == 2 ? COPING : COPING + "_slab" : "air");
                    if (ax + az == 2) for (int y = 1; y <= 3; y++) c.put(cx + x, y, cz + z, BEAM + "[axis=y]");
                    c.put(cx + x, 4, cz + z, BEAM + "[axis=x]");
                    c.put(cx + x, 5, cz + z, rim ? stair(TILES, TownCastle.inward(x, z), false) : TILES);
                }
            }
        c.put(cx, 6, cz, TILES + "_slab");
        for (int y = 1; y <= 3; y++) c.put(cx, y, cz, "iron_chain");
        c.put(cx, 0, cz, "water_cauldron[level=3]");
    }

    private void tree(int x, int z, int h, String wood) {
        String leaves = wood + "_leaves[persistent=true]";
        for (int dy = -3; dy <= 2; dy++) {
            double q = dy == 2 ? 1.2 : dy == -3 ? 1.8 : 2.9;
            int y = h + dy;
            TownCastle.ring(0, q, (dx, dz) -> {
                if (m.clear(x + dx, y, z + dz) && (Math.abs(dx) + Math.abs(dz) < 4 || c.noise(x + dx, y, z + dz) < 50)) c.put(x + dx, y, z + dz, leaves);
            });
        }
        for (int y = 0; y <= h; y++) c.put(x, y, z, wood + "_log");
        c.put(x, -1, z, "dirt");
    }

    /** A bed of earth in a kerb, planted in rows. */
    private void plot(int x0, int z0, int x1, int z1, String... plants) {
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                boolean kerb = x == x0 || x == x1 || z == z0 || z == z1;
                c.put(x, 0, z, kerb ? COPING + "_slab" : "air");
                c.put(x, -1, z, kerb ? COPING : "grass_block");
                if (!kerb && c.noise(x, 9, z) < 85) c.put(x, 0, z, plants[Math.floorMod(x, plants.length)]);
            }
    }

    private void gardens() {
        // the forecourt: a lime in a round bed either side of the way to the porch, benches under them
        for (int s = -1; s <= 1; s += 2) {
            int x = 8 * s;
            TownCastle.ring(0, 2.6, (dx, dz) -> {
                boolean rim = Math.sqrt(dx * dx + dz * dz) > 1.7;
                c.put(x + dx, -1, -2 + dz, rim ? COPING : "grass_block");
                c.put(x + dx, 0, -2 + dz, rim ? COPING + "_slab" : dx == 0 && dz == 0 ? "air" : c.noise(x + dx, 1, dz) < 50 ? "cornflower" : "oxeye_daisy");
            });
            tree(x, -2, 6, "oak");
            for (int z : new int[] {-8, 6}) lamp(5 * s, z);
            r.run(x - 1, 0, 2, 3, 1, 0, "street_bench", S);
            r.pc(12 * s, 0, 7, "street_planter", s < 0 ? E : W, 0);
            r.pc(12 * s, 0, -4, "street_planter", s < 0 ? E : W, 3);
            for (int z : new int[] {16, 28, 37}) lamp(5 * s, z);
        }
        // the lady's herb garden in the north-west, orchard trees in the north-east, the kitchen's yard by its door
        plot(-50, -42, -45, -38, "allium", "azure_bluet", "oxeye_daisy");
        plot(-50, -34, -45, -30, "fern", "poppy", "cornflower");
        plot(-43, -34, -39, -30, "lily_of_the_valley", "allium");
        plot(-43, -42, -39, -38, "poppy", "orange_tulip", "white_tulip");
        r.pc(-44, 0, -36, "sundial", S);
        r.run(-49, 0, -36, 2, 1, 0, "street_bench", S);
        r.pc(-40, 0, -28, "beehive", N);
        r.pc(-42, 0, -28, "beehive", N);
        tree(-46, -22, 5, "cherry");
        tree(-46, -12, 5, "oak");
        for (int[] t : new int[][] {{43, -38}, {48, -31}, {42, -25}, {48, -19}, {43, -12}, {47, -6 - 0}}) tree(t[0], t[1], 4 + c.noise(t[0], 1, t[1]) % 3, "oak");
        r.run(24, 0, -37, 4, 1, 0, "street_woodpile", S);
        r.run(28, 0, -38, 2, 1, 0, "street_woodpile", S);
        r.pc(17, 0, -35, "village_washtub", S);
        r.pc(18, 0, -35, "street_barrels", S);
        r.run(24, 0, -41, 3, 1, 0, "market_wagon", N);
        r.tall(14, 0, -39, "dovecote", S);
        r.pc(-30, 0, -38, "kennel", S);
        r.pc(-27, 0, -38, "kennel", S);
        for (int[] l : new int[][] {{-33, -42}, {33, -42}, {-39, 2}, {33, 3}, {33, 27}, {8, -42}}) lamp(l[0], l[1]);
        // a cart at the gate, unloading
        r.run(16, 0, 34, 2, 1, 0, "street_handcart", S);
        r.pc(19, 0, 35, "street_crates", W);
        r.pc(20, 0, 34, "street_sacks", W);
        // roses up the wings' court walls
        for (int s = -1; s <= 1; s += 2) for (int z : new int[] {-11, -1, 7}) for (int y = 1; y <= 3; y++) r.pc(13 * s, y, z, "trellis", s < 0 ? E : W, s < 0 ? 0 : 1);
    }

    private void lamp(int x, int z) {
        c.put(x, 0, z, "cobblestone_wall[up=true]");
        for (int y = 1; y <= 2; y++) c.put(x, y, z, "dark_oak_fence");
        c.put(x, 3, z, "lantern");
    }

    private void posts() {
        for (int s = -1; s <= 1; s += 2) {
            m.post(2 * s, 0, 55, "guard_gate", S);
            m.post(30 * s, WALK, 47, "guard_castle", S);
        }
        m.post(4, 0, -9, "guard_castle", S);
        m.post(-30, WALK, -55, "guard_castle", N);
    }
}
