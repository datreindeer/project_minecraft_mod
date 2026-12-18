package com.mechanical.village;

import static com.mechanical.village.TownCastle.ATTIC;
import static com.mechanical.village.TownCastle.BEAM;
import static com.mechanical.village.TownCastle.E;
import static com.mechanical.village.TownCastle.FIRST;
import static com.mechanical.village.TownCastle.GROUND;
import static com.mechanical.village.TownCastle.HX;
import static com.mechanical.village.TownCastle.HZ0;
import static com.mechanical.village.TownCastle.HZ1;
import static com.mechanical.village.TownCastle.N;
import static com.mechanical.village.TownCastle.S;
import static com.mechanical.village.TownCastle.TRIM;
import static com.mechanical.village.TownCastle.W;
import static com.mechanical.village.TownCastle.stair;

import com.mechanical.capital.CapitalBlocks;
import com.mechanical.capital.CapitalFurniture;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * The rooms of the lord's house in {@link TownCastle}. The hall in the middle, open to its roof, the dais in the west. West
 * of it a stair hall, the steward's office, the council room and the chapel; above them the solar, the lady's closet and
 * the lord's and lady's chamber; in the roof the children. East of it a stair hall, the kitchen, the larder and the
 * servants' hall; above them the servants and the guest chamber; in the roof more servants and stores.
 */
final class TownCastleRooms {
    private final TownCastle c;
    private final Medieval m;
    private final String colour;

    TownCastleRooms(TownCastle c) {
        this.c = c;
        m = c.m;
        colour = m.arms.field().getSerializedName();
    }

    void build() {
        for (int s = -1; s <= 1; s += 2) shell(s);
        hall();
        west();
        east();
        keep();
    }

    // ---- helpers ----

    /** A piece on a clear cell. */
    void pc(int x, int y, int z, String name, Direction facing, int part) {
        if (m.clear(x, y, z)) m.set(x, y, z, CapitalFurniture.of(name, facing, part));
    }

    void pc(int x, int y, int z, String name, Direction facing) {
        pc(x, y, z, name, facing, 0);
    }

    /** A piece standing on a carpeted floor, in the carpet's place. */
    private void over(int x, int y, int z, String name, Direction facing) {
        m.set(x, y, z, CapitalFurniture.of(name, facing, 0));
    }

    /** A piece two blocks high. */
    void tall(int x, int y, int z, String name, Direction facing) {
        if (!m.clear(x, y, z) || !m.clear(x, y + 1, z)) return;
        for (int i = 0; i <= 1; i++) pc(x, y + i, z, name, facing, i);
    }

    /** A jointed piece n long from x,z along dx,dz. */
    void run(int x, int y, int z, int n, int dx, int dz, String name, Direction facing) {
        Direction left = facing.getCounterClockWise();
        boolean leftFirst = left.getStepX() == -dx && left.getStepZ() == -dz;
        for (int i = 0; i < n; i++) pc(x + i * dx, y, z + i * dz, name, facing, n == 1 ? 0 : i == 0 ? leftFirst ? 1 : 3 : i == n - 1 ? leftFirst ? 3 : 1 : 2);
    }

    /** A bed with its head at x,z toward {@code head}, for {@code who}. */
    void bed(int x, int y, int z, Direction head, String who, String dye) {
        c.put(x, y, z, dye + "_bed[part=head,facing=" + head.getName() + "]");
        c.put(x - head.getStepX(), y, z - head.getStepZ(), dye + "_bed[part=foot,facing=" + head.getName() + "]");
        m.post(x, y, z, "bed_" + who, head);
    }

    /** {@link #bed} with a chest at its foot. */
    void bedAndChest(int x, int y, int z, Direction head, String who, String dye) {
        bed(x, y, z, head, who, dye);
        pc(x - 2 * head.getStepX(), y, z - 2 * head.getStepZ(), "village_chest", head.getOpposite());
    }

    /** A partition of plaster in its timbers. */
    private void partition(int x0, int z0, int x1, int z1, int y, int h) {
        boolean alongX = z0 == z1;
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) for (int z = z0; z <= z1; z++) for (int i = 0; i < h; i++) {
            if (y == ATTIC && y + i >= c.roofAt(x, z) - 1) continue;
            c.frame(x, y + i, z, alongX ? x - Math.min(x0, x1) : z - z0, h - 1 - i, alongX ? Direction.Axis.X : Direction.Axis.Z, 0);
        }
    }

    private void doorIn(int x, int y, int z, Direction facing) {
        c.door(x, y, z, facing, "left");
        c.put(x, y + 2, z, BEAM + "[axis=" + facing.getClockWise().getAxis().getName() + "]");
    }

    /** A fire in the outer wall at x,z with its chimney behind, looking {@code in}; w blocks either side of its middle. */
    private void hearth(int x, int y, int z, Direction in, int w) {
        Direction side = in.getClockWise();
        for (int k = -w - 1; k <= w + 1; k++) {
            int px = x + side.getStepX() * k, pz = z + side.getStepZ() * k, ix = px + in.getStepX(), iz = pz + in.getStepZ();
            boolean jamb = Math.abs(k) > w;
            for (int i = 0; i <= 3; i++) {
                c.put(px, y + i, pz, jamb || i == 3 ? TRIM : i == 2 ? "bricks" : "air");
                if (!jamb && i < 2) c.put(px - in.getStepX(), y + i, pz - in.getStepZ(), "bricks");
            }
            c.put(ix, y + 2, iz, TRIM);
            c.put(ix, y + 3, iz, TRIM + "_slab");
            if (jamb) for (int i = 0; i <= 1; i++) c.put(ix, y + i, iz, TRIM);
            else {
                c.put(px, y - 1, pz, "bricks");
                c.put(ix, y - 1, iz, "bricks");
                c.put(px, y, pz, "campfire[facing=" + in.getName() + "]");
            }
        }
    }

    private void rug(int x0, int z0, int x1, int z1, int y, String dye) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++)
            if (m.clear(x, y, z)) c.put(x, y, z, (x == x0 || x == x1 || z == z0 || z == z1 ? "brown" : dye) + "_carpet");
    }

    private void light(int x, int y, int z) {
        c.put(x, y, z, "lantern[hanging=true]");
    }

    private void flagFloor(int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++)
            m.set(x, 0, z, CapitalBlocks.paving(CapitalBlocks.Paving.FLAG, c.noise(x, 5, z) < 35 ? 1 : 0, new BlockPos(x, 0, z)));
    }

    /** A bookcase two high. */
    private void bookcase(int x, int y, int z, Direction facing) {
        if (!m.clear(x, y, z) || !m.clear(x, y + 1, z)) return;
        for (int i = 0; i <= 1; i++) pc(x, y + i, z, "bookcase", facing, i);
    }

    /** A lantern off a collar beam under the ridge of a wing or of the range. */
    private void roofLight(int x, int z) {
        boolean main = z < HZ1;
        for (int k = -4; k <= 4; k++) {
            int bx = main ? x : x + k, bz = main ? z + k : z;
            if (m.clear(bx, ATTIC + 5, bz)) c.put(bx, ATTIC + 5, bz, BEAM + (main ? "[axis=z]" : "[axis=x]"));
        }
        light(x, ATTIC + 4, z);
    }

    // ---- partitions, doors and stairs, the same either side of the hall ----

    private void shell(int s) {
        Direction out = s < 0 ? W : E;
        for (int y : new int[] {GROUND, FIRST, ATTIC}) {
            int h = y == ATTIC ? 14 : 5;
            partition(20 * s, HZ0 + 1, 20 * s, HZ1 - 1, y, h);
            for (int x = 15; x <= 27; x++) for (int i = 0; i < h; i++) if (y + i < c.roofAt(x * s, HZ1) - 1) c.ashlar(x * s, y + i, HZ1);
            doorIn(20 * s, y, -28, out);
            doorIn((y == FIRST ? 17 : 18) * s, y, HZ1, S);
        }
        partition(15 * s, -2, 27 * s, -2, GROUND, 5);
        partition(15 * s, -2, 27 * s, -2, FIRST, 5);
        partition(18 * s, -15, 18 * s, -3, FIRST, 5); // a passage along the court side, so nobody's chamber is a way through
        doorIn(17 * s, FIRST, -2, S);
        doorIn(18 * s, FIRST, -9, out);
        doorIn(17 * s, GROUND, -2, S);
        // the outer doors to the court; the plinth is their step
        c.door(14 * s, GROUND, 2, out, "left");
        c.put(14 * s, GROUND + 2, 2, TRIM);
        for (int z : new int[] {1, 3}) for (int y = GROUND; y <= GROUND + 1; y++) c.put(14 * s, y, z, TRIM);
        c.put(13 * s, GROUND + 2, 2, stair("dark_oak", out, true));
        // two flights over each other along the hall's wall
        for (int f : new int[] {GROUND, FIRST}) {
            for (int k = 0; k < 6; k++)
                for (int ax = 15; ax <= 16; ax++) {
                    int z = -19 - k, y = f + k;
                    c.put(ax * s, y, z, stair("spruce", N, false));
                    if (k > 0) c.put(ax * s, y - 1, z, stair("spruce", S, true));
                    if (k >= 2) for (int up = y + 1; up <= f + 6; up++) c.put(ax * s, up, z, "air");
                }
            for (int z = -24; z <= -21; z++) c.put(17 * s, f + 6, z, "spruce_fence");
            if (f == FIRST) for (int ax = 15; ax <= 17; ax++) c.put(ax * s, f + 6, -20, "spruce_fence");
            light(18 * s, f + 4, -22);
            light(17 * s, f + 4, -30);
        }
        roofLight(18 * s, -27);
        flagFloor(s < 0 ? -19 : 15, HZ0 + 1, s < 0 ? -15 : 19, HZ1 - 1);
        for (int z = -24; z <= -23; z++) pc(15 * s, GROUND, z, z == -23 ? "keg" : "crate", out, 0); // under the stair
        for (int y : new int[] {GROUND, FIRST}) {
            pc(19 * s, y + 1, -22, "archery_trophy", out.getOpposite(), y == GROUND ? 0 : 2);
            pc(15 * s, y, -31, "side_table", S, y == GROUND ? 0 : 1);
        }
    }

    // ---- the great hall ----

    private void hall() {
        for (int x = -13; x <= 13; x++)
            for (int z = HZ0 + 1; z < HZ1; z++) c.put(x, 0, z, (x + z) % 2 == 0 ? "mechanical:rampart_coping" : "mechanical:capital_paving_flag");
        // the roof's timbers: four trusses on braces off the walls between the windows
        for (int x : new int[] {-9, -4, 4, 9}) {
            for (int z = HZ0 + 1; z < HZ1; z++) {
                int up = c.roofAt(x, z) - 2, in = Math.min(z - HZ0, HZ1 - z);
                for (int y = up; y >= up - 1; y--) if (m.clear(x, y, z)) c.put(x, y, z, BEAM + "[axis=z]");
                c.put(x, 14, z, BEAM + "[axis=z]");
                if (in == 4 || in == 8) for (int y = 15; y < up - 1; y++) c.put(x, y, z, BEAM + "[axis=y]");
            }
            for (Direction out : new Direction[] {N, S}) {
                int z = out == N ? HZ0 + 1 : HZ1 - 1, in = out == N ? 1 : -1;
                if (m.clear(x, 12, z)) {
                    for (int y = 10; y <= 13; y++) c.put(x, y, z, BEAM + "[axis=y]");
                    c.put(x, 9, z, stair(TRIM, out, true));
                }
                for (int i = 1; i <= 2; i++) c.put(x, 13, z + i * in, stair("dark_oak", out, true));
                c.put(x, 12, z + in, stair("dark_oak", out, true));
            }
        }
        for (int x : new int[] {-8, 0, 8}) {
            for (int k = -4; k <= 4; k++) c.put(x + k, 14, -24, BEAM + "[axis=x]");
            for (int y = 10; y <= 13; y++) c.put(x, y, -24, "iron_chain");
            m.set(x, 9, -24, CapitalFurniture.of("melee_chandelier", N, 0));
        }
        // the dais: the seats of state under their canopy, a high table either side
        for (int z = -31; z <= -20; z++) {
            for (int x = -13; x <= -10; x++) c.put(x, 1, z, "dark_oak_planks");
            c.put(-9, 1, z, stair("dark_oak", W, false));
        }
        for (int z : new int[] {-26, -24}) tall(-13, 2, z, "melee_high_seat", E);
        for (int z : new int[] {-27, -25, -23}) pc(-13, 2, z, "village_candle_stand", E);
        for (int z = -28; z <= -22; z++) {
            c.put(-13, 7, z, z == -28 || z == -22 ? "dark_oak_planks" : colour + "_wool");
            c.put(-12, 7, z, stair("dark_oak", W, true));
            if (z % 2 == 0) m.flag(-13, 6, z, "_wall_banner[facing=east]");
        }
        run(-11, 2, -31, 4, 0, 1, "melee_hall_table", E);
        run(-11, 2, -22, 3, 0, 1, "melee_hall_table", E);
        for (int z = -31; z <= -20; z++) if (z <= -28 || z >= -22) pc(-12, 2, z, "nobles_chair", E);
        m.post(-12, 2, -26, "lord", E);
        m.post(-12, 2, -24, "lady", E);
        m.post(-7, GROUND, -25, "audience", W);
        for (int x = -8; x <= 12; x++) for (int z = -26; z <= -24; z++) c.put(x, GROUND, z, (z == -25 ? colour : "brown") + "_carpet");
        for (int z = -23; z <= -18; z++) for (int x = -1; x <= 1; x++) c.put(x, GROUND, z, (x == 0 ? colour : "brown") + "_carpet");
        // the household's tables
        for (int[] t : new int[][] {{-5, -28, 7}, {6, -28, 6}, {-6, -20, 4}, {3, -20, 8}})
            for (int dz = -1; dz <= 1; dz++) run(t[0], GROUND, t[1] + dz, t[2], 1, 0, dz == 0 ? "melee_hall_table" : "melee_hall_bench", dz > 0 ? N : S);
        hearth(4, GROUND, HZ0, S, 1);
        pc(1, GROUND, -31, "village_firewood", S);
        pc(7, GROUND, -31, "dog_bed", S);
        // the low end: cupboards, casks and arms by the kitchen's doors
        doorHall(-14, -18, W);
        doorHall(14, -18, E);
        doorHall(14, -28, E);
        for (int z = -23; z <= -20; z++) pc(13, GROUND, z, z % 2 == 0 ? "keg" : "village_dresser", W, z % 2 == 0 ? 1 : 0);
        for (int z : new int[] {-25, -23, -21}) pc(13, 4, z, "melee_shield_wall", W, Math.floorMod(z, 3));
        for (int z : new int[] {-30, -19}) pc(13, 5, z, "archery_trophy", W, 1);
        for (int z : new int[] {-26, -24, -22}) m.flag(13, 9, z, "_wall_banner[facing=west]");
        for (int x : new int[] {-12, -6, 3, 4, 5, 8}) m.flag(x, 7, HZ0 + 1, "_wall_banner[facing=south]");
        for (int x : new int[] {-8, 8}) {
            c.put(x, 4, HZ0 + 1, "mechanical:capital_sconce[facing=south]");
            c.put(x, 4, HZ1 - 1, "mechanical:capital_sconce[facing=north]");
        }
        for (int x : new int[] {-3, 3}) {
            c.put(x, 4, HZ1 - 1, "mechanical:capital_sconce[facing=north]");
            tall(x, GROUND, HZ1 - 1, "melee_armour_stand", N);
        }
        m.post(11, GROUND, -23, "servant", E);
    }

    /** A doorway in the hall's end wall, dressed in pale stone. */
    private void doorHall(int x, int z, Direction facing) {
        c.door(x, GROUND, z, facing, "left");
        for (int dz = -1; dz <= 1; dz++) for (int y = GROUND; y <= GROUND + 2; y++) if (dz != 0 || y == GROUND + 2) c.put(x, y, z + dz, TRIM);
    }

    /** The great bed of a chamber: two beds side by side at x and x + 1, heads north at z, under a tester on posts. */
    private void greatBed(int x, int y, int z, String left, String right, String dye) {
        bed(x, y, z, N, left, dye);
        bed(x + 1, y, z, N, right, dye);
        for (int px = x - 1; px <= x + 2; px++) {
            for (int pz = z; pz <= z + 2; pz++) c.put(px, y + 3, pz, pz == z + 2 ? "dark_oak_planks" : dye + "_wool");
            if (px != x - 1 && px != x + 2) {
                over(px, y, z + 2, "village_chest", S);
                continue;
            }
            for (int i = 0; i <= 2; i++) c.put(px, y + i, z + 2, "dark_oak_fence");
            over(px, y, z, "village_bedside", S);
            for (int i = 1; i <= 2; i++) c.put(px, y + i, z, "dark_oak_fence");
        }
    }

    // ---- the lord's side ----

    private void west() {
        for (int x = -27; x <= -15; x++) for (int z = HZ0 + 1; z <= -3; z++) if (z > HZ1 || z < HZ1 && x < -20) c.put(x, 0, z, "spruce_planks");
        // the steward's office
        hearth(-HX, GROUND, -24, E, 0);
        for (int x = -26; x <= -21; x++) {
            pc(x, GROUND, -31, "village_records", S, x & 1);
            pc(x, GROUND + 1, -31, "village_shelf", S, x & 1);
        }
        pc(-24, GROUND, -21, "eldrin_desk", E);
        run(-24, GROUND, -23, 2, 0, 1, "library_map_table", E);
        pc(-25, GROUND, -22, "library_armchair", E);
        pc(-27, GROUND, -18, "library_strongbox", E);
        pc(-27, GROUND, -19, "village_chest", E);
        for (int x = -26; x <= -22; x += 2) pc(x, GROUND, -17, "village_records", N);
        pc(-21, GROUND + 1, -21, "library_wall_map", W);
        light(-24, GROUND + 4, -26);
        m.post(-25, GROUND, -21, "steward", E);
        // the council room
        rug(-25, -13, -17, -5, GROUND, colour);
        for (int z = -11; z <= -7; z++) {
            c.put(-21, GROUND, z, "air");
            if (z % 2 != 0) {
                over(-22, GROUND, z, "nobles_chair", E);
                over(-20, GROUND, z, "nobles_chair", W);
            }
        }
        run(-21, GROUND, -11, 5, 0, 1, "library_map_table", E);
        hearth(-HX, GROUND, -4, E, 0);
        for (int z = -14; z <= -11; z++) bookcase(-27, GROUND, z, E);
        for (int x = -26; x <= -24; x++) bookcase(x, GROUND, -15, S);
        pc(-22, GROUND, -15, "globe", S);
        pc(-15, GROUND, -14, "side_table", W, 3);
        pc(-15, GROUND + 1, -10, "melee_weapon_rack", W, 1);
        for (int x : new int[] {-24, -22, -20}) m.flag(x, GROUND + 3, -3, "_wall_banner[facing=north]");
        light(-21, GROUND + 4, -9);
        chapel();
        // the solar: by the fire, and the lord's desk
        hearth(-HX, FIRST, -24, E, 0);
        rug(-26, -27, -22, -21, FIRST, colour);
        for (int z : new int[] {-26, -22}) over(-25, FIRST, z, "library_armchair", z == -26 ? S : N);
        over(-23, FIRST, -24, "chess_table", W);
        over(-22, FIRST, -24, "village_chair", W);
        for (int x = -26; x <= -23; x++) bookcase(x, FIRST, -31, S);
        pc(-21, FIRST, -31, "harp", S);
        pc(-25, FIRST, -18, "eldrin_desk", E);
        pc(-27, FIRST, -17, "treasure_chest", N);
        for (int x = -24; x <= -22; x++) bookcase(x, FIRST, -17, N);
        light(-24, FIRST + 4, -21);
        light(-24, FIRST + 4, -27);
        m.post(-26, FIRST, -18, "lord", E);
        // the lady's closet
        hearth(-HX, FIRST, -4, E, 0);
        rug(-26, -12, -21, -7, FIRST, "pink");
        pc(-27, FIRST, -14, "loom", E);
        pc(-26, FIRST, -15, "spinning_wheel", S);
        pc(-25, FIRST, -15, "village_stool", S);
        for (int x : new int[] {-23, -22, -20}) tall(x, FIRST, -15, "wardrobe", S);
        pc(-19, FIRST, -13, "mirror", W);
        for (int i = 0; i <= 1; i++) pc(-22 + i, FIRST, -3, "bathtub", W, i);
        pc(-24, FIRST, -3, "village_stool", N);
        pc(-19, FIRST, -5, "washstand", W);
        over(-24, FIRST, -10, "side_table", E);
        over(-24, FIRST, -11, "library_armchair", S);
        over(-24, FIRST, -9, "library_armchair", N);
        light(-23, FIRST + 4, -9);
        m.post(-26, FIRST, -14, "lady", W);
        // along the passage
        for (int z : new int[] {-14, -8, -6}) pc(-15, FIRST, z, z == -8 ? "side_table" : "village_chest", W, 0);
        light(-16, FIRST + 4, -9);
        // the lord's and lady's chamber, the oriel for a window seat
        rug(-24, 0, -19, 4, FIRST, colour);
        greatBed(-22, FIRST, -1, "lord", "lady", colour);
        for (int x = -23; x <= -19; x++) if (x != -21) pc(x, FIRST, 10, "village_bench", N);
        pc(-27, FIRST, 3, "washstand", E);
        tall(-27, FIRST, -1, "wardrobe", E);
        tall(-25, FIRST, -1, "wardrobe", S);
        pc(-15, FIRST, 0, "mirror", W);
        pc(-15, FIRST, 6, "treasure_chest", W);
        tall(-15, FIRST, 8, "melee_armour_stand", W);
        pc(-27, FIRST, 8, "library_armchair", N);
        light(-21, FIRST + 4, 5);
        light(-17, FIRST + 4, 1);
        // the children in the wing's roof, the household's chests in the other room
        for (int i = 0; i < 3; i++) {
            bedAndChest(-23 + 2 * i, ATTIC, 8, S, "child", i == 1 ? "light_blue" : "yellow");
            if (i < 2) pc(-22 + 2 * i, ATTIC, 8, "village_bedside", N, i);
        }
        rug(-23, -1, -19, 3, ATTIC, "green");
        over(-21, ATTIC, 1, "village_stool", N);
        over(-20, ATTIC, 2, "harp", W);
        pc(-25, ATTIC, -3, "eldrin_desk", E);
        pc(-24, ATTIC, -3, "village_stool", W);
        m.post(-21, ATTIC, 2, "child", E).post(-24, ATTIC, -2, "child", W); // the children at the harp and at their lessons
        for (int z = -12; z <= -5; z++) if (z % 3 != 0) pc(-26, ATTIC, z, z % 2 == 0 ? "village_chest" : "bookcase", E, 1);
        pc(-17, ATTIC, -12, "training_dummy", S);
        roofLight(-21, -10);
        roofLight(-21, 2);
        for (int x = -26; x <= -22; x++) pc(x, ATTIC, -29, x % 2 == 0 ? "crate" : "village_chest", S);
        for (int z = -26; z <= -20; z += 2) pc(-26, ATTIC, z, "crate", E);
        roofLight(-24, -24);
    }

    private void chapel() {
        for (int x = -27; x <= -15; x++) for (int z = -1; z <= 8; z++) c.put(x, 0, z, (x + z) % 2 == 0 ? TRIM : "mechanical:rampart_coping");
        for (int x = -24; x <= -18; x++) for (int z = 6; z <= 8; z++) c.put(x, GROUND, z, z == 6 ? TRIM + "_slab" : TRIM);
        run(-22, GROUND + 1, 8, 3, 1, 0, "cathedral_altar", N);
        for (int x : new int[] {-24, -18}) tall(x, GROUND + 1, 8, "cathedral_standing_candle", N);
        for (int z = 0; z <= 4; z += 2) {
            run(-25, GROUND, z, 3, 1, 0, "pew", S);
            run(-20, GROUND, z, 2, 1, 0, "pew", S);
        }
        for (int z = -1; z <= 5; z++) c.put(-21, GROUND, z, "red_carpet");
        pc(-26, GROUND, -1, "cathedral_votive_rack", S);
        pc(-15, GROUND, 5, "cathedral_stoup", W);
        for (int x : new int[] {-26, -20}) m.flag(x, GROUND + 3, -1, "_wall_banner[facing=south]");
        light(-23, GROUND + 4, 3);
        light(-19, GROUND + 4, 3);
    }

    // ---- the household's side ----

    private void east() {
        flagFloor(15, -15, 27, 8);
        flagFloor(21, HZ0 + 1, 27, HZ1 - 1);
        // the kitchen: the great fire with its spit, the oven beside it, worktables under the hams, and a door to its yard
        hearth(HX, GROUND, -24, W, 1);
        over(27, GROUND, -24, "spit", W);
        pc(27, GROUND, -28, "bread_oven", W);
        pc(27, GROUND, -29, "village_firewood", W);
        pc(27, GROUND, -20, "cooking_pot", W);
        for (int z = -26; z <= -22; z++) {
            pc(24, GROUND, z, "worktable", W, Math.floorMod(z, 4));
            c.put(24, GROUND + 4, z, z % 2 == 0 ? BEAM + "[axis=z]" : "lantern[hanging=true]");
            if (z % 2 == 0) pc(24, GROUND + 3, z, "hanging_food", W);
        }
        for (int z = -25; z <= -18; z++) if (z != -23) pc(21, GROUND, z, z % 2 == 0 ? "village_dresser" : "larder", E);
        for (int x : new int[] {23, 25}) pc(x, GROUND, -31, "sacks", S);
        pc(26, GROUND, -31, "keg", S, 1);
        pc(27, GROUND, -18, "melee_water_barrel", W);
        c.door(21, GROUND, HZ0, S, "left");
        c.put(21, GROUND + 2, HZ0, TRIM);
        doorIn(24, GROUND, HZ1, S);
        m.post(25, GROUND, -24, "cook", E);
        m.post(23, GROUND, -22, "servant", E);
        // the larder and the buttery
        for (int z = -14; z <= -4; z++) {
            pc(27, GROUND, z, z % 3 == 0 ? "crate" : "larder", W);
            if (z % 3 == 0 || z < -10) pc(27, GROUND + 1, z, z % 3 == 0 ? "crate" : "larder", W);
        }
        for (int z = -12; z <= -5; z++) {
            pc(22, GROUND, z, z % 3 == 0 ? "sacks" : "keg", E, Math.floorMod(z, 4) % (z % 3 == 0 ? 1 : 4));
            if (z % 2 == 0) pc(21, GROUND, z, "market_keg_rack", W);
        }
        for (int z : new int[] {-13, -10, -7}) tall(25, GROUND, z, "market_meat_rail", W);
        for (int z : new int[] {-12, -11, -8}) pc(15, GROUND, z, "wine_rack", W.getOpposite());
        pc(15, GROUND, -14, "keg", E, 3);
        light(24, GROUND + 4, -8);
        light(18, GROUND + 4, -8);
        // the servants' hall
        run(19, GROUND, 4, 6, 1, 0, "village_table", N);
        run(19, GROUND, 3, 6, 1, 0, "village_bench", S);
        run(19, GROUND, 5, 6, 1, 0, "village_bench", N);
        for (int x = 20; x <= 26; x++) pc(x, GROUND, -1, x % 3 == 0 ? "village_washtub" : x % 3 == 1 ? "village_shelf" : "village_dresser", S);
        pc(27, GROUND, 3, "village_firewood", W, 1);
        pc(15, GROUND, 6, "village_chest", E);
        pc(15, GROUND, 7, "village_peg_rail", E);
        pc(24, GROUND, 8, "keg", N);
        light(21, GROUND + 4, 4);
        light(17, GROUND + 4, 1);
        m.post(21, GROUND, 0, "servant", N);
        // the maids' room over the kitchen
        hearth(HX, FIRST, -24, W, 0);
        for (int z : new int[] {-30, -28, -20, -18}) bedAndChest(27, FIRST, z, E, "servant", "white");
        for (int z = -26; z <= -18; z += 2) pc(21, FIRST, z, z % 4 == 0 ? "village_dresser" : "village_chest", E);
        rug(23, -26, 25, -22, FIRST, "orange");
        light(24, FIRST + 4, -24);
        // the men servants' room behind the passage
        for (int z : new int[] {-14, -12, -6, -4}) bedAndChest(27, FIRST, z, E, "servant", "light_gray");
        for (int x = 20; x <= 23; x++) pc(x, FIRST, -15, x % 2 == 0 ? "village_chest" : "village_shelf", S);
        run(20, FIRST, -5, 3, 1, 0, "village_table", N);
        run(20, FIRST, -4, 3, 1, 0, "village_bench", N);
        pc(19, FIRST, -13, "village_washtub", E);
        light(22, FIRST + 4, -8);
        for (int z : new int[] {-14, -8, -6}) pc(15, FIRST, z, z == -8 ? "side_table" : "village_chest", E, z == -8 ? 1 : 0);
        light(16, FIRST + 4, -9);
        // the guest chamber
        rug(19, 0, 24, 4, FIRST, "blue");
        greatBed(21, FIRST, -1, "guest", "guest", "blue");
        for (int x = 19; x <= 23; x++) if (x != 21) pc(x, FIRST, 10, "village_bench", N);
        tall(25, FIRST, -1, "wardrobe", S);
        pc(27, FIRST, 3, "washstand", W);
        pc(15, FIRST, 7, "eldrin_desk", E);
        pc(16, FIRST, 7, "village_chair", W);
        pc(27, FIRST, 7, "library_armchair", W);
        light(21, FIRST + 4, 5);
        light(17, FIRST + 4, 1);
        // under the roof: the kitchen boys and the stores
        for (int i = 0; i < 4; i++) bedAndChest(18 + 2 * i, ATTIC, 8, S, "servant", "gray");
        for (int z = -12; z <= 2; z++) {
            if (z % 4 != 0) pc(26, ATTIC, z, z % 2 == 0 ? "crate" : "sacks", W);
            if (z < -5) pc(16, ATTIC, z, z % 3 == 0 ? "crate" : "village_chest", E);
        }
        roofLight(21, -10);
        roofLight(21, 2);
        for (int z = -27; z <= -20; z++) if (z % 3 != 0) pc(26, ATTIC, z, z % 2 == 0 ? "sacks" : "keg", W);
        for (int x = 22; x <= 25; x++) pc(x, ATTIC, -29, "crate", S);
        roofLight(24, -24);
    }

    // ---- the old tower ----

    private void keep() {
        int x = TownCastle.KX, z = TownCastle.KZ;
        // the treasury, the muniments, the armoury, the watch's room and the store of signal gear
        for (int dx = -1; dx <= 1; dx += 2) {
            pc(x + dx, GROUND, z - 1, "library_strongbox", S);
            pc(x + dx, GROUND, z + 1, "treasure_chest", N);
            pc(x + dx, FIRST, z - 1, "village_records", S, dx < 0 ? 0 : 1);
            pc(x + dx, FIRST, z + 1, "library_book_pile", N);
            pc(x + dx, ATTIC, z - 1, "melee_arms_chest", S);
            tall(x + dx, ATTIC, z + 1, "melee_spear_rack", N);
            pc(x + dx, ATTIC + 6, z, "village_stool", dx < 0 ? E : W);
            pc(x + dx, ATTIC + 12, z, "arrow_barrel", N);
        }
        pc(x, FIRST, z, "eldrin_desk", N);
        pc(x, ATTIC + 6, z, "guard_table", N);
        pc(x, ATTIC + 12, z, "signal_horn", N);
    }
}
