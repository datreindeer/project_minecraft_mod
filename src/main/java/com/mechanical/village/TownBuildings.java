package com.mechanical.village;

import java.util.List;
import java.util.Random;
import java.util.function.BiFunction;
import java.util.function.Consumer;

import com.mechanical.capital.CapitalKit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;

/** What stands in a town land: its landmarks and workplaces, its kinds of homes, and what is set out along its ways. */
final class TownBuildings {
    private static final Direction N = Direction.NORTH;

    /** What every large town has. */
    static final List<String> LANDMARKS = List.of("castle", "church", "guild", "mage_tower", "smithy", "tannery", "weavers", "potter", "carpenter", "bathhouse", "inn", "bakehouse", "stable", "almshouse", "tithe_barn", "watch", "watermill", "sawmill", "fish_hut", "windmill",
            "mine", "charcoal", "woodcutters", "barn", "cowhouse", "sheepfold", "henhouse", "bee_yard", "stone_circle");
    /** What every smaller town has; besides, a watermill or a windmill, and a mine or a woodcutters' yard. */
    static final List<String> SMALL_LANDMARKS = List.of("castle", "church", "guild", "mage_tower", "smithy", "weavers", "carpenter", "inn", "bakehouse", "watch", "barn", "henhouse");
    /** What every poor village has besides its homes. */
    static final List<String> VILLAGE_LANDMARKS = List.of("barn", "henhouse");

    static List<String> landmarks(int size) {
        return size == com.mechanical.worldgen.region.TownSites.LARGE ? LANDMARKS : size == com.mechanical.worldgen.region.TownSites.SMALL ? SMALL_LANDMARKS : VILLAGE_LANDMARKS;
    }

    private TownBuildings() {}

    /** The buildings with a place of their own on the map, the hardest to fit first. */
    static void works(TownLand t, int[] h) {
        switch (t.layoutName()) {
            case "large" -> large(t, h);
            case "small" -> small(t, h);
            default -> village(t, h);
        }
    }

    private static void large(TownLand t, int[] h) {
        int q = (int) (t.site.seed() >>> 8 & 0x7FFF);
        var home = CapitalKit.Front.HOME;
        var cart = CapitalKit.Front.CART;
        var timber = CapitalKit.Style.TIMBER;
        var stone = CapitalKit.Style.STONE;
        t.place(new TownLand.Wish("church", 17, 25, 1, 8, Medieval::parishChurch), -112, 70, 10, 2, 34, h);
        CapitalKit.Spec inn = spec(13, 10, 2, 4, false, 1, CapitalKit.UMBER, home, false, true, true, false, timber, q + 3);
        kit(t, "inn", inn, -44, 82, 8, h, m -> m.innSigns(13).inn(inn, q + 3).piece(2, 0, -1, "street_bench", N).piece(10, 0, -1, "street_bench", N));
        CapitalKit.Spec bakery = spec(11, 9, 1, 4, false, 1, CapitalKit.RED, CapitalKit.Front.SHOP, false, false, true, false, timber, q + 8);
        kit(t, "bakehouse", bakery, 48, 80, 8, h, m -> m.label(5, 2, "Bakery").bakehouse(bakery, q + 8));
        CapitalKit.Spec stable = spec(15, 9, 1, 5, false, 0, CapitalKit.UMBER, cart, false, false, false, false, timber, q + 5);
        kit(t, "stable", stable, -66, 92, 8, h, m -> m.label(1, 2, "Stables").stables(stable, q + 5).piece(1, 0, -1, "street_hitching_post", N).piece(13, 0, -1, "street_hitching_post", N));
        CapitalKit.Spec alms = spec(11, 9, 1, 4, false, 0, CapitalKit.SLATE, home, false, true, true, false, stone, q + 9);
        kit(t, "almshouse", alms, -30, 200, 10, h, m -> m.label(1, 2, "Alms|House").almsHouse(alms, q + 9));
        CapitalKit.Spec barn = spec(11, 17, 1, 5, true, 0, CapitalKit.UMBER, cart, true, false, false, false, timber, q + 7);
        kit(t, "tithe_barn", barn, 50, -210, 12, h, m -> m.label(1, 2, "Tithe|Barn").titheBarn(barn, q + 7));
        int guild = TownResidents.guildKind(t.site.seed());
        work(t, "guild", TownWorks.GUILD_W, TownWorks.GUILD_D, 15, m -> TownWorks.guild(m, guild, q), 62, 132, h);
        work(t, "mage_tower", TownWorks.MAGE_W, TownWorks.MAGE_D, 8, m -> TownWorks.mageTower(m, q), 114, 50, h);
        work(t, "smithy", TownWorks.SMITHY_W, TownWorks.SMITHY_D, 12, m -> TownWorks.smithy(m, q), -40, -120, h);
        work(t, "tannery", TownWorks.TANNERY_W, TownWorks.TANNERY_D, 9, m -> TownWorks.tannery(m, q), -214, 150, h);
        work(t, "weavers", TownWorks.WEAVERS_W, TownWorks.WEAVERS_D, 6, m -> TownWorks.weavers(m, q), 74, 58, h);
        work(t, "potter", TownWorks.POTTER_W, TownWorks.POTTER_D, 3, m -> TownWorks.potter(m, q), 166, 124, h);
        work(t, "carpenter", TownWorks.CARPENTER_W, TownWorks.CARPENTER_D, 12, m -> TownWorks.carpenter(m, q), -40, -262, h);
        work(t, "bathhouse", TownWorks.BATH_W, TownWorks.BATH_D, 3, m -> TownWorks.bathhouse(m, q), 40, 204, h);
        t.byWater(new TownLand.Wish("watermill", TownFarms.WATERMILL_W, TownFarms.WATERMILL_D, 5, 11, m -> TownFarms.watermill(m, q, false)), -76, 219, false, 14, 18);
        t.byWater(new TownLand.Wish("sawmill", TownFarms.WATERMILL_W, TownFarms.WATERMILL_D, 5, 11, m -> TownFarms.watermill(m, q + 1, true)), 87, 221, false, 14, 18);
        t.byWater(new TownLand.Wish("fish_hut", TownFarms.FISHHUT_W, TownFarms.FISHHUT_D, 10, 3, m -> TownFarms.fishHut(m, q)), 146, 67, true, 10, 18);
        farm(t, "mine", TownFarms.MINE_W, TownFarms.MINE_D, 14, TownFarms::mineHead, -222, -200, h);
        farm(t, "windmill", TownFarms.WINDMILL_W, TownFarms.WINDMILL_D, 8, TownFarms::windmill, 206, -96, h);
        farm(t, "charcoal", TownFarms.CHARCOAL_W, TownFarms.CHARCOAL_D, 12, TownFarms::charcoal, -152, -182, h);
        farm(t, "woodcutters", TownFarms.WOODCUTTERS_W, TownFarms.WOODCUTTERS_D, 5, TownFarms::woodcutters, -180, 258, h);
        farm(t, "barn", TownFarms.BARN_W, TownFarms.BARN_D, 7, TownFarms::barn, 240, 188, h);
        farm(t, "barn", TownFarms.BARN_W, TownFarms.BARN_D, 7, TownFarms::barn, 214, -198, h);
        farm(t, "cowhouse", TownFarms.COWHOUSE_W, TownFarms.COWHOUSE_D, 5, TownFarms::cowhouse, 296, 14, h);
        farm(t, "sheepfold", TownFarms.SHEEPFOLD_W, TownFarms.SHEEPFOLD_D, 7, TownFarms::sheepfold, 262, -58, h);
        farm(t, "henhouse", TownFarms.HENHOUSE_W, TownFarms.HENHOUSE_D, 5, TownFarms::henhouse, 234, 148, h);
        farm(t, "bee_yard", TownFarms.BEEYARD_W, TownFarms.BEEYARD_D, 8, TownFarms::beeYard, 140, 268, h);
        farm(t, "stone_circle", TownFarms.STONECIRCLE_W, TownFarms.STONECIRCLE_D, 12, TownFarms::stoneCircle, -112, -52, h);
        watch(t, q, 312, h);
    }

    /** The watch, a house by each gate {@code r} out. */
    private static void watch(TownLand t, int q, int r, int[] h) {
        int[][] at = {{14, -r}, {r, 26}, {14, r + 6}, {-r - 4, 14}};
        for (int g = 0; g < 4; g++) {
            if (!t.gate(g)) continue;
            int x = at[g][0];
            CapitalKit.Spec watch = spec(9, 9, 1, 4, false, 0, CapitalKit.SLATE, CapitalKit.Front.HOME, false, false, true, false, CapitalKit.Style.STONE, q + 4 + x);
            kit(t, "watch", watch, x, at[g][1], 12, h, m -> m.label(1, 2, "Watch").watchHouse(watch, q + 4));
        }
    }

    /** The smaller town: the castle's square with church, inn and bakery, the guild and the mage's tower, three workshops, a mill and a mine or a woodcutters' yard. */
    private static void small(TownLand t, int[] h) {
        int q = (int) (t.site.seed() >>> 8 & 0x7FFF);
        var home = CapitalKit.Front.HOME;
        var timber = CapitalKit.Style.TIMBER;
        t.place(new TownLand.Wish("church", 17, 25, 1, 8, Medieval::parishChurch), -98, 62, 10, 2, 34, h);
        CapitalKit.Spec inn = spec(13, 10, 2, 4, false, 1, CapitalKit.UMBER, home, false, true, true, false, timber, q + 3);
        kit(t, "inn", inn, -42, 78, 8, h, m -> m.innSigns(13).inn(inn, q + 3).piece(2, 0, -1, "street_bench", N).piece(10, 0, -1, "street_bench", N));
        CapitalKit.Spec bakery = spec(11, 9, 1, 4, false, 1, CapitalKit.RED, CapitalKit.Front.SHOP, false, false, true, false, timber, q + 8);
        kit(t, "bakehouse", bakery, 42, 78, 8, h, m -> m.label(5, 2, "Bakery").bakehouse(bakery, q + 8));
        int guild = TownResidents.guildKind(t.site.seed());
        work(t, "guild", TownWorks.GUILD_W, TownWorks.GUILD_D, 15, m -> TownWorks.guild(m, guild, q), 58, 136, h);
        work(t, "mage_tower", TownWorks.MAGE_W, TownWorks.MAGE_D, 8, m -> TownWorks.mageTower(m, q), 112, 48, h);
        work(t, "smithy", TownWorks.SMITHY_W, TownWorks.SMITHY_D, 12, m -> TownWorks.smithy(m, q), -40, -116, h);
        work(t, "weavers", TownWorks.WEAVERS_W, TownWorks.WEAVERS_D, 6, m -> TownWorks.weavers(m, q), 140, 104, h);
        work(t, "carpenter", TownWorks.CARPENTER_W, TownWorks.CARPENTER_D, 12, m -> TownWorks.carpenter(m, q), -150, 104, h);
        if (t.brook) t.byWater(new TownLand.Wish("watermill", TownFarms.WATERMILL_W, TownFarms.WATERMILL_D, 5, 11, m -> TownFarms.watermill(m, q, false)), -57, -147, true, 14, 18);
        else farm(t, "windmill", TownFarms.WINDMILL_W, TownFarms.WINDMILL_D, 8, TownFarms::windmill, -168, -78, h);
        if ((t.site.seed() >>> 44 & 1) == 0) farm(t, "mine", TownFarms.MINE_W, TownFarms.MINE_D, 14, TownFarms::mineHead, 160, -92, h);
        else farm(t, "woodcutters", TownFarms.WOODCUTTERS_W, TownFarms.WOODCUTTERS_D, 5, TownFarms::woodcutters, 160, -92, h);
        farm(t, "barn", TownFarms.BARN_W, TownFarms.BARN_D, 7, TownFarms::barn, 96, -134, h);
        farm(t, "henhouse", TownFarms.HENHOUSE_W, TownFarms.HENHOUSE_D, 5, TownFarms::henhouse, 150, 140, h);
        watch(t, q, 186, h);
    }

    /** A poor village's farm buildings: the barn and the henhouse every one has, a sheepfold or a bee yard. */
    private static void village(TownLand t, int[] h) {
        boolean street = t.layoutName().equals("street");
        farm(t, "barn", TownFarms.BARN_W, TownFarms.BARN_D, 7, TownFarms::barn, street ? -34 : 44, street ? -40 : -44, h);
        farm(t, "henhouse", TownFarms.HENHOUSE_W, TownFarms.HENHOUSE_D, 5, TownFarms::henhouse, street ? 58 : -42, street ? 26 : 44, h);
        if ((t.site.seed() >>> 30 & 1) == 0 || t.style == Medieval.Style.DESERT) farm(t, "sheepfold", TownFarms.SHEEPFOLD_W, TownFarms.SHEEPFOLD_D, 7, TownFarms::sheepfold, street ? -88 : -70, street ? 30 : -30, h);
        else farm(t, "bee_yard", TownFarms.BEEYARD_W, TownFarms.BEEYARD_D, 8, TownFarms::beeYard, street ? 84 : 46, street ? -30 : 44, h);
    }

    private static void work(TownLand t, String name, int w, int d, int door, Consumer<Medieval> draw, int x, int z, int[] h) {
        t.place(new TownLand.Wish(name, w, d, 4, door, draw), x, z, 12, 2, 30, h);
    }

    private static void farm(TownLand t, String name, int w, int d, int door, java.util.function.BiConsumer<Medieval, Long> draw, int x, int z, int[] h) {
        long seed = t.site.seed() ^ x * 31L + z;
        t.place(new TownLand.Wish(name, w, d, 4, door, m -> draw.accept(m, seed)), x, z, 12, 2, 40, h);
    }

    private static void kit(TownLand t, String name, CapitalKit.Spec k, int x, int z, int shift, int[] h, Consumer<Medieval> inside) {
        if (t.style == Medieval.Style.DESERT) // whitewashed stone under red tiles: the desert has no timber to frame with
            k = new CapitalKit.Spec(k.w(), k.d(), k.storeys(), k.ground(), k.gable(), k.stone(), k.jetty(), k.pitch(), CapitalKit.RED, k.front(), k.hoist(), k.dormers(),
                    k.chimney(), k.rich(), k.party(), k.seed(), CapitalKit.Style.WHITE);
        CapitalKit.Spec spec = k;
        t.place(new TownLand.Wish(name, k.w(), k.d(), 4, CapitalKit.doorX(k), m -> inside.accept(m.kit(spec))), x, z, shift, 2, 16, h);
    }

    private static CapitalKit.Spec spec(int w, int d, int storeys, int ground, boolean gable, int jetty, int roof, CapitalKit.Front front, boolean hoist, boolean dormers,
            boolean chimney, boolean rich, CapitalKit.Style style, long seed) {
        return TownLand.spec(w, d, storeys, ground, gable, true, jetty, 1, roof, front, hoist, dormers, chimney, rich, style, seed);
    }

    /** A home drawn at random: 0 the town's timber houses, 1 country cottages, 2 the miners' of stone, 3 a poor village's huts and cottages. */
    static TownLand.Wish home(int look, Random r, Medieval.Style climate) {
        if (climate != Medieval.Style.TEMPERATE) return hotHome(look, r, climate);
        if (look == 3) {
            int kind = r.nextInt(10);
            long seed = r.nextLong();
            if (kind < 7) return new TownLand.Wish("home", TownFarms.HOVEL_W, TownFarms.HOVEL_D, 4, TownFarms.HOVEL_DOOR, m -> TownFarms.hovel(m, seed, kind % 3));
            return new TownLand.Wish("home", TownFarms.FARMHOUSE_W, TownFarms.FARMHOUSE_D, 4, 6, m -> TownFarms.farmhouse(m, seed, kind < 9 ? 0 : 2));
        }
        if (look == 1) {
            int kind = r.nextInt(3);
            long seed = r.nextLong();
            return new TownLand.Wish("home", TownFarms.FARMHOUSE_W, TownFarms.FARMHOUSE_D, 4, 6, m -> TownFarms.farmhouse(m, seed, kind));
        }
        int w = look == 0 ? 8 + r.nextInt(4) : 8 + r.nextInt(3), d = 8 + r.nextInt(look == 0 ? 3 : 2);
        boolean gable = w <= 9 && r.nextInt(5) < 2;
        int storeys = look == 0 ? r.nextInt(5) == 0 ? 2 : 1 : r.nextInt(3) == 0 ? 1 : 0;
        int jetty = look != 0 || r.nextInt(3) == 0 ? 0 : 1;
        int pitch = (gable ? w : d + jetty) <= 10 && r.nextBoolean() ? 2 : 1;
        int roof = look == 1 ? CapitalKit.UMBER : look == 2 ? CapitalKit.SLATE : r.nextInt(20) < 10 ? CapitalKit.RED : r.nextInt(3) < 2 ? CapitalKit.SLATE : CapitalKit.UMBER;
        CapitalKit.Style style = look == 2 ? CapitalKit.Style.STONE : look == 1 && r.nextInt(4) == 0 ? CapitalKit.Style.SHACK : CapitalKit.Style.TIMBER;
        CapitalKit.Front front = look == 0 && w >= 8 && r.nextInt(5) == 0 ? CapitalKit.Front.SHOP : CapitalKit.Front.HOME;
        long seed = r.nextLong();
        CapitalKit.Spec k = TownLand.spec(w, d, storeys, 4, gable, look != 1 && r.nextInt(3) > 0, jetty, pitch, roof, front, false, look == 0 && !gable && w >= 9, true,
                look == 0 && r.nextInt(10) < 3, style, seed);
        int beds = 1 + r.nextInt(2);
        return new TownLand.Wish("home", w, d, 4, CapitalKit.doorX(k), m -> m.kit(k).household(k, beds, (int) (seed & 0xFFFFF), look == 0, look == 1)); // a town house: a workshop for its head (phase 7)
    }

    /**
     * A home in the desert or on the savanna. The desert's: thick-walled houses of sandstone, adobe or mud brick under flat
     * roofs behind parapets, with terraces, loggias or wind towers (Medieval's desert house); a poor village's low and of
     * mud brick. The savanna's: daub and mud brick in acacia frames under reed thatch; a poor village's round huts.
     */
    private static TownLand.Wish hotHome(int look, Random r, Medieval.Style style) {
        long seed = r.nextLong();
        int pick = r.nextInt(7), kind = r.nextInt(10);
        if (look == 3 && style == Medieval.Style.SAVANNA) {
            if (kind < 8) return new TownLand.Wish("home", TownFarms.HOVEL_W, TownFarms.HOVEL_D, 4, TownFarms.HOVEL_DOOR, m -> TownFarms.roundHut(m, seed, kind % 3));
            return new TownLand.Wish("home", TownFarms.HOVEL_W, TownFarms.HOVEL_D, 4, TownFarms.HOVEL_DOOR, m -> TownFarms.hovel(m, seed, kind % 2));
        }
        if (look == 3 && kind < 8) return new TownLand.Wish("home", TownFarms.HOVEL_W, TownFarms.HOVEL_D, 4, TownFarms.MUDHOUSE_DOOR, m -> TownFarms.mudHouse(m, seed, kind % 3));
        boolean poor = look == 3, desert = style == Medieval.Style.DESERT;
        int w = poor ? 6 + r.nextInt(2) : 7 + r.nextInt(look == 0 ? 5 : 3), d = poor ? 6 + r.nextInt(2) : 8 + r.nextInt(3);
        int storeys = poor ? 0 : look == 0 && r.nextInt(4) == 0 ? 2 : 1;
        String wall = poor ? new String[] {"mud_bricks", "mud_bricks", "mechanical:adobe_bricks"}[r.nextInt(3)] : look == 2 && desert ? "sandstone" : MedievalTown.plaster(style, pick);
        Medieval.House h = new Medieval.House(w, d, storeys, poor ? 1 : r.nextInt(3), look == 0 && w >= 8 && r.nextInt(5) == 0, r.nextInt(3) > 0, !poor && r.nextInt(10) < 3,
                MedievalTown.roof(style, r.nextInt(7)), wall);
        int door = w / 2, s = (int) (seed & 0xFFFFF);
        boolean[] flush = new boolean[w];
        java.util.Arrays.fill(flush, true);
        return new TownLand.Wish("home", w, d, 4, door, m -> m.house(h, false, s, door, flush));
    }

    /** The square's furniture, the lamps along the main roads, the wells; a village's well and its wayside shrine. */
    static void dress(TownLand t) {
        if (t.village) {
            villageDress(t);
            return;
        }
        int q = (int) (t.site.seed() >>> 4 & 0x7FFF);
        double[] c = t.square();
        int sx = (int) c[0], sz = (int) c[1];
        Rotation r = Rotation.values()[t.site.turn() & 3];
        t.set(sx, sz, r, 4, Medieval::fountain);
        for (int i = 0; i < 8; i++) {
            int u = new int[] {-22, -14, 10, 18}[i % 4], v = i < 4 ? -11 : 10, n = i;
            BlockPos p = new BlockPos(u, 0, v).rotate(r);
            t.set(sx + p.getX(), sz + p.getZ(), i < 4 ? r.getRotated(Rotation.CLOCKWISE_180) : r, 6, m -> m.marketStall(0, 0, q + n));
        }
        for (int[] s : new int[][] {{-1, -6}, {-1, 6}}) {
            BlockPos p = new BlockPos(s[0], 0, s[1]).rotate(r);
            t.set(sx + p.getX(), sz + p.getZ(), r, 4, m -> m.run(0, 0, 0, 3, "street_bench", s[1] < 0 ? N : Direction.SOUTH));
        }
        // the notice board (TownNotices) by the east end of the north bench, its face out the same way: two posts, a little roof
        BlockPos nb = new BlockPos(3, 0, -6).rotate(r);
        t.set(sx + nb.getX(), sz + nb.getZ(), r, 2, m -> m.part(0, 0, 0, "street_notice_board", N, 0).part(0, 1, 0, "street_notice_board", N, 1));
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6 + 0.26;
            int x = sx + (int) Math.round(Math.cos(a) * ((t.site.turn() & 1) == 0 ? 30 : 19)), z = sz + (int) Math.round(Math.sin(a) * ((t.site.turn() & 1) == 0 ? 19 : 30)), n = i;
            if (t.kind(x, z) != TownLand.SQUARE) continue;
            if (i % 2 == 0) t.set(x, z, Rotation.NONE, 1, Medieval::lampPost);
            else { // goods set down in twos, never a lone low pile of sacks on the open brick
                String[] goods = {"street_barrels", "street_crates", "street_sacks"};
                t.set(x, z, Rotation.NONE, 1, m -> m.piece(0, 0, 0, goods[n / 2 % 3], N).piece(1, 0, 0, goods[(n / 2 + 1) % 3], N));
            }
        }
        // lamps by the main roads, on the grass at their edge, a side at a time
        for (String road : List.of("south", "west", "east", "north", "church", "guild", "mills")) {
            double[][] l = t.roads.get(road);
            if (l == null) continue;
            for (int i = 30, side = 1; i < l.length - 8; i += 44, side = -side) {
                lamp: for (int s = 0; s < 10; s++) // on level ground a little up or down the road if there is any; else where it was
                    for (double off = 3; off <= 7; off++) {
                        int pass = s < 9 ? 0 : 1, j = i + (s % 9 + 1) / 2 * (s % 2 == 0 ? 1 : -1);
                        double dx = l[j + 4][0] - l[j - 4][0], dz = l[j + 4][1] - l[j - 4][1], n = Math.max(0.1, Math.hypot(dx, dz));
                        int x = (int) Math.round(l[j][0] - dz / n * side * off), z = (int) Math.round(l[j][1] + dx / n * side * off);
                        if (t.kind(x, z) != TownLand.GRASS && t.kind(x, z) != TownLand.RING || !offRoad(t, x, z, pass == 0)) continue;
                        t.set(x, z, Rotation.NONE, 1, lamp(t, x, z));
                        break lamp;
                    }
            }
        }
        wells(t);
        gateLamps(t);
        if (t.style == Medieval.Style.DESERT) shade(t);
        life(t);
    }

    /**
     * A desert town's palms on its square (local x, z): two at its ends, two either side of the fountain between the stall rows, two
     * out by its long sides, each in a planter of its own (TownGround); none whose crown would reach a roof.
     */
    static List<int[]> squarePalms(TownLand t) {
        if (t.village || t.style != Medieval.Style.DESERT) return List.of();
        double[] c = t.square();
        Rotation r = Rotation.values()[t.site.turn() & 3];
        List<int[]> out = new java.util.ArrayList<>();
        for (int[] s : new int[][] {{-27, 0}, {23, 0}, {-15, 0}, {11, 0}, {-4, -15}, {-4, 15}}) {
            BlockPos p = new BlockPos(s[0], 0, s[1]).rotate(r);
            int x = (int) c[0] + p.getX(), z = (int) c[1] + p.getZ();
            if (t.kind(x, z) == TownLand.SQUARE && t.palmRoom(x, z)) out.add(new int[] {x, z});
        }
        return out;
    }

    /** Shade in a desert town: the square's palms, and palms along the main streets, a side at a time, back on the sand off the way. */
    private static void shade(TownLand t) {
        for (int[] p : squarePalms(t)) t.trees.add(new int[] {p[0], p[1], TownLand.UPRIGHT});
        // by each date grove's gate the cistern its channels are fed from, off the way in to it
        for (var e : t.fieldGates().entrySet()) {
            if (!t.dry(e.getKey())) continue;
            int[] g = e.getValue();
            List<int[]> way = t.fieldPaths().getOrDefault(e.getKey(), List.of());
            cistern: for (int s = 4; s < 14; s++)
                for (int dx = -s; dx <= s; dx++)
                    for (int dz = -s; dz <= s; dz++) {
                        int x = g[0] + dx, z = g[1] + dz;
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != s || !t.clear(x - 3, z - 3, x + 3, z + 3, TownLand.GRASS)) continue;
                        if (way.stream().anyMatch(p -> Math.abs(p[0] - x) <= 4 && Math.abs(p[1] - z) <= 4)) continue;
                        if (t.small.stream().anyMatch(o -> Math.abs(o.ax - x) < 6 && Math.abs(o.az - z) < 6)) continue;
                        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
                        for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) {
                            lo = Math.min(lo, t.ground(x + i, z + j));
                            hi = Math.max(hi, t.ground(x + i, z + j));
                        }
                        if (lo != hi) continue;
                        t.set(x, z, Rotation.NONE, 4, Medieval::cistern);
                        break cistern;
                    }
        }
        // on the square's open sides, sitting places under striped cloth: the square no bare plain of brick
        double[] c = t.square();
        Rotation r = Rotation.values()[t.site.turn() & 3];
        for (int[] s : new int[][] {{-15, -19}, {13, -19}, {-15, 19}, {13, 19}}) {
            BlockPos p = new BlockPos(s[0], 0, s[1]).rotate(r);
            int x = (int) c[0] + p.getX(), z = (int) c[1] + p.getZ();
            boolean room = true;
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) room &= t.kind(x + dx, z + dz) == TownLand.SQUARE;
            if (!room || t.small.stream().anyMatch(o -> Math.abs(o.ax - x) < 5 && Math.abs(o.az - z) < 5)) continue;
            long seed = t.site.seed() + x * 31L + z;
            t.set(x, z, s[1] < 0 ? r : r.getRotated(Rotation.CLOCKWISE_180), 3, m -> shadeYard(m, seed));
        }
        for (String road : List.of("south", "west", "east", "north", "church", "guild", "mills")) {
            double[][] l = t.roads.get(road);
            if (l == null) continue;
            for (int i = 52, side = -1; i < l.length - 8; i += 22, side = -side)
                palm: for (double off = 5; off <= 8; off++) {
                    double dx = l[i + 4][0] - l[i - 4][0], dz = l[i + 4][1] - l[i - 4][1], n = Math.max(0.1, Math.hypot(dx, dz));
                    int x = (int) Math.round(l[i][0] - dz / n * side * off), z = (int) Math.round(l[i][1] + dx / n * side * off);
                    if (t.past(x, z) > -16 || !t.clear(x - 2, z - 2, x + 2, z + 2, TownLand.GRASS)) continue;
                    if (t.small.stream().anyMatch(o -> Math.abs(o.ax - x) < 3 && Math.abs(o.az - z) < 3)) continue;
                    t.trees.add(new int[] {x, z, TownLand.UPRIGHT});
                    break palm;
                }
        }
    }

    /** Lamps either side of the way through each gate, outside and in (TownGate hangs lanterns in the arch): no gate is a dark hole at night. */
    private static void gateLamps(TownLand t) {
        int r = t.gateRadius();
        for (int q = 0; q < 4; q++) {
            if (!t.gate(q)) continue;
            double[] d = t.turn(q == 1 ? 1 : q == 3 ? -1 : 0, q == 0 ? -1 : q == 2 ? 1 : 0);
            for (int along : new int[] {r + 20, r - 11}) // outside: well past the watchmen's posts (11 out, 5 aside)
                for (int side = -1; side <= 1; side += 2)
                    lamp: for (int shift = 0; shift < 18; shift++) // a little in or out for level ground; if there is none, where it was
                        for (int off = 4; off <= 10; off++) {
                            int a = along + (shift % 9 + 1) / 2 * (shift % 2 == 0 ? 1 : -1);
                            int x = (int) Math.round(d[0] * a - d[1] * side * off), z = (int) Math.round(d[1] * a + d[0] * side * off);
                            byte k = t.kind(x, z);
                            if (k != TownLand.GRASS && k != TownLand.RING && k != TownLand.WILD || !offRoad(t, x, z, shift < 9)) continue;
                            t.set(x, z, Rotation.NONE, 1, lamp(t, x, z));
                            break lamp;
                        }
        }
    }

    /**
     * A lamp post. Where the ground stands half a block up (on slabs) its foot is a whole block of stone, standing half out
     * of them: the thin post on its full block would sit in a pit amid the slabs.
     */
    private static java.util.function.Consumer<Medieval> lamp(TownLand t, int x, int z) {
        if ((t.half(x, z) & 1) == 0) return Medieval::lampPost;
        return m -> m.lampPost().put(0, 0, 0, "stone_bricks");
    }

    /**
     * No road, lane or bridge within two blocks: a lamp post stands back from the way, not on its edge. And on level ground:
     * ({@code flat}) no step beside its foot, so it neither stands down a step nor has a block raised by it.
     */
    private static boolean offRoad(TownLand t, int x, int z, boolean flat) {
        if (flat && !level(t, x, z, 1)) return false;
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                byte k = t.kind(x + dx, z + dz);
                if (k == TownLand.ROAD || k == TownLand.LANE || k == TownLand.BRIDGE) return false;
            }
        return true;
    }

    /**
     * The open grass inside the wall lived in: here a kitchen garden fenced in, there a hay rick, a woodpile by its chopping
     * block, a handcart left with barrels and sacks, now and then a well; near the houses, each on level ground of its own,
     * well clear of the ways, the buildings and one another.
     */
    private static void life(TownLand t) {
        int gardens = 0;
        boolean desert = t.style == Medieval.Style.DESERT;
        int step = desert ? 12 : 15; // the desert's yards closer together: the open sand between its houses is no meadow
        for (int gx = -t.R; gx <= t.R; gx += step)
            for (int gz = -t.R; gz <= t.R; gz += step) {
                int x = gx + (int) (t.hash(gx, gz, 91) * 9) - 4, z = gz + (int) (t.hash(gx, gz, 92) * 9) - 4;
                if (t.hash(x, z, 93) > (desert ? 0.8 : 0.6) || t.past(x, z) > -16 || !t.clear(x - 4, z - 4, x + 4, z + 4, TownLand.GRASS) || !level(t, x, z, 3)) continue;
                if (t.buildings.stream().noneMatch(b -> Math.abs(b.ax - x) < 26 && Math.abs(b.az - z) < 26)) continue; // by the houses, not out on the open land
                if (t.small.stream().anyMatch(o -> Math.abs(o.ax - x) < 7 && Math.abs(o.az - z) < 7)) continue;
                if (t.trees.stream().anyMatch(o -> Math.abs(o[0] - x) < 5 && Math.abs(o[1] - z) < 5)) continue;
                double pick = t.hash(x, z, 94);
                Rotation turn = Rotation.values()[(int) (t.hash(x, z, 95) * 3.99)];
                long seed = t.site.seed() ^ x * 7919L ^ z * 104729L;
                if (desert && pick >= 0.25) { // under a shade cloth, pots and jars, rugs laid out, a cart
                    t.mark(x - 2, z - 2, x + 2, z + 2, TownLand.PLOT, 1);
                    if (pick < 0.45) t.set(x, z, turn, 3, m -> shadeYard(m, seed));
                    else if (pick < 0.62) t.set(x, z, turn, 3, m -> potYard(m, seed));
                    else if (pick < 0.8) t.set(x, z, turn, 3, m -> rugYard(m, seed));
                    else t.set(x, z, turn, 3, m -> cartYard(m, seed));
                    continue;
                }
                if (pick < (desert ? 0.25 : 0.32)) { // a kitchen garden, fenced, its beds in rows
                    int w = 2 + (int) (t.hash(x, z, 96) * 1.99), d = 1 + (int) (t.hash(x, z, 97) * 1.99);
                    t.mark(x - w, z - d, x + w, z + d, TownLand.GARDEN, 20000 + gardens++);
                    continue;
                }
                t.mark(x - 2, z - 2, x + 2, z + 2, TownLand.PLOT, 1); // a worn yard round it
                if (pick < 0.52) t.set(x, z, turn, 3, m -> hayRick(m, seed));
                else if (pick < 0.72) t.set(x, z, turn, 3, m -> woodpile(m, seed));
                else if (pick < 0.88 || t.style == Medieval.Style.DESERT || nearWell(t, x, z)) t.set(x, z, turn, 3, m -> cartYard(m, seed));
                else t.set(x, z, Rotation.NONE, 3, Medieval::well);
            }
    }

    /** Whether the ground round x, z lies level to the half block, {@code r} each way. */
    private static boolean level(TownLand t, int x, int z, int r) {
        for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) if (t.half(x + i, z + j) != t.half(x, z)) return false;
        return true;
    }

    private static boolean nearWell(TownLand t, int x, int z) {
        for (int[] w : t.wells()) {
            double[] p = t.turn(w[0], w[1]);
            if (Math.hypot(p[0] - x, p[1] - z) < 60) return true;
        }
        return false;
    }

    /** A hay rick of bales, two or three long, a shorter row on it, a bale or two fallen off and a pitchfork's post stuck in. */
    private static void hayRick(Medieval m, long seed) {
        Random r = new Random(seed);
        int len = 2 + r.nextInt(2);
        for (int x = -1; x < len - 1; x++) for (int z = 0; z <= 1; z++) m.block(x, 0, z, "hay_block[axis=x]");
        for (int x = -1 + r.nextInt(2); x < len - 2 + (len == 2 ? 1 : 0); x++) m.block(x, 1, r.nextInt(2), "hay_block[axis=x]");
        m.block(len - 1, 0, r.nextInt(2), "hay_block[axis=z]");
        if (r.nextBoolean()) m.block(-1, 0, -1, "hay_block[axis=x]");
        m.block(-2, 0, 1, "spruce_fence");
    }

    /** Split logs stacked under nothing, the chopping block with its stump by them, a basket of kindling. */
    private static void woodpile(Medieval m, long seed) {
        Random r = new Random(seed);
        m.piece(-1, 0, 0, "street_woodpile", N).piece(0, 0, 0, "street_woodpile", N);
        if (r.nextBoolean()) m.piece(1, 0, 0, "street_woodpile", N);
        m.block(0, 0, 2, r.nextBoolean() ? "mechanical:oak_stump" : "mechanical:spruce_stump");
        m.piece(-1, 0, 2, "village_firewood", Direction.SOUTH);
        for (int x = -1; x <= 1; x++) if (r.nextInt(3) == 0) m.block(x, 0, -1, "oak_log[axis=x]");
    }

    private static final String[] RUG = {"red_carpet", "orange_carpet", "brown_carpet", "cyan_carpet", "yellow_carpet", "white_carpet"};

    /** A rug of carpet x0..x1, z0..z1 on the ground: a border of one colour round a field of another. */
    private static void rug(Medieval m, int x0, int z0, int x1, int z1, Random r) {
        String edge = RUG[r.nextInt(RUG.length)], field = RUG[r.nextInt(RUG.length)];
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) m.block(x, 0, z, x == x0 || x == x1 || z == z0 || z == z1 ? edge : field);
    }

    /**
     * A sitting place in the shade: a thin banded cloth over four posts, a scalloped hem round it (the Capital's shade cloth
     * pieces, a cell a block: north and south ends, west and east sides, the corners tied on over the posts), a rug under
     * it, a jar by each of two posts with two cells between them.
     */
    private static void shadeYard(Medieval m, long seed) {
        Random r = new Random(seed);
        rug(m, -1, -1, 1, 2, r);
        String cloth = new String[] {"madder", "ochre", "moss"}[r.nextInt(3)];
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 2; z++) {
                boolean end = z == -1 || z == 2;
                Direction f = end ? (z == 2 ? Direction.SOUTH : N) : (x == 1 ? Direction.SOUTH : N); // half round: the far end, the east side
                if (Math.abs(x) == 1 && end) {
                    for (int y = 0; y <= 1; y++) m.block(x, y, z, "spruce_fence");
                    // north-west and (turned half round) south-east are one corner, north-east and south-west the other
                    m.set(x, 2, z, com.mechanical.capital.CapitalFurniture.of("square_shade_corner_" + cloth, f, (x == 1) == (z == -1) ? 1 : 0));
                } else m.set(x, 2, z, com.mechanical.capital.CapitalFurniture.of("square_shade_" + cloth, f, end ? 1 : x != 0 ? 2 : 0));
            }
        m.block(2, 0, -1, "decorated_pot").block(2, 0, 2, "decorated_pot"); // two cells apart: two jars, never one read as on the other
        if (r.nextBoolean()) m.block(-2, 0, 2, "water_cauldron[level=3]");
    }

    /** Pots and jars stood together, sacks and a crate by them, a jar of water. */
    private static void potYard(Medieval m, long seed) {
        Random r = new Random(seed);
        // a cell apart from each other (corner to corner at the closest): from low down no jar reads as stood on another
        for (int[] p : new int[][] {{-1, 0}, {1, 0}, {0, 1}, {-2, 1}, {0, -1}, {-2, -1}}) if (r.nextInt(4) > 0) m.block(p[0], 0, p[1], "decorated_pot");
        m.block(1, 0, -1, "water_cauldron[level=3]");
        m.piece(-1, 0, -2, "street_sacks", N).piece(1, 0, 2, r.nextBoolean() ? "street_crates" : "street_sacks", Direction.WEST);
    }

    /** Rugs laid out on the sand to sell or to air, a crate and a jar by them. */
    private static void rugYard(Medieval m, long seed) {
        Random r = new Random(seed);
        rug(m, -2, -2, 0, 1, r);
        rug(m, 1, -1, 2, 2, r);
        m.piece(-2, 0, 2, "street_crates", N);
        m.block(0, 0, 2, "decorated_pot");
    }

    /** A handcart left in a yard with barrels, sacks and crates round it. */
    private static void cartYard(Medieval m, long seed) {
        Random r = new Random(seed);
        String[] goods = {"street_barrels", "street_sacks", "street_crates"};
        m.piece(0, 0, 0, "street_handcart", N);
        m.piece(-2, 0, 1, goods[r.nextInt(3)], Direction.EAST).piece(2, 0, -1, goods[r.nextInt(3)], Direction.WEST);
        if (r.nextBoolean()) m.piece(2, 0, 1, goods[r.nextInt(3)], Direction.WEST);
    }

    private static void wells(TownLand t) {
        for (int[] w : t.wells()) {
            double[] p = t.turn(w[0], w[1]);
            spot(t, (int) p[0], (int) p[1], 3, (x, z) -> {
                if (t.style == Medieval.Style.DESERT) t.set(x, z, Rotation.NONE, 4, Medieval::cistern);
                else t.set(x, z, Rotation.NONE, 3, Medieval::well);
                return true;
            });
        }
    }

    /** The well on the green, the wayside shrine where the first way comes in, a bench or two of logs by the well. */
    private static void villageDress(TownLand t) {
        for (int[] w : t.wells()) {
            double[] p = t.turn(w[0], w[1]);
            int x = (int) Math.round(p[0]), z = (int) Math.round(p[1]);
            if (t.kind(x, z) != TownLand.GREEN) continue;
            boolean desert = t.style == Medieval.Style.DESERT;
            t.set(x, z, Rotation.NONE, desert ? 4 : 3, desert ? Medieval::cistern : Medieval::well);
            if (desert) for (int[] o : new int[][] {{6, -3}, {-5, 5}, {-6, -4}}) // palms over the water
                if (t.kind(x + o[0], z + o[1]) == TownLand.GREEN || t.kind(x + o[0], z + o[1]) == TownLand.GRASS) t.trees.add(new int[] {x + o[0], z + o[1], 0});
            Rotation r = Rotation.values()[t.site.turn() & 3];
            for (int s = -1; s <= 1; s += 2) {
                BlockPos b = new BlockPos(4 * s, 0, 2).rotate(r);
                if (t.kind(x + b.getX(), z + b.getZ()) == TownLand.GREEN) t.set(x + b.getX(), z + b.getZ(), r, 2, m -> m.piece(0, 0, 0, "village_bench", N));
            }
        }
        // the shrine by the first road in, on the grass at its edge
        double[][] l = t.roads.values().iterator().next();
        for (int i = 8; i < l.length - 8; i += 4) { // just inside the edge
            if (t.past(l[i][0], l[i][1]) > -6) continue;
            double dx = l[i + 4][0] - l[i - 4][0], dz = l[i + 4][1] - l[i - 4][1], n = Math.max(0.1, Math.hypot(dx, dz));
            for (double off = 3; off <= 6; off++) {
                int x = (int) Math.round(l[i][0] - dz / n * off), z = (int) Math.round(l[i][1] + dx / n * off);
                if (!t.clear(x - 1, z - 1, x + 1, z + 1, TownLand.GRASS)) continue;
                Direction face = Math.abs(dz) > Math.abs(dx) ? dz > 0 ? Direction.WEST : Direction.EAST : dx > 0 ? Direction.SOUTH : Direction.NORTH;
                t.set(x, z, Rotation.NONE, 2, m -> m.piece(0, 0, 0, "forecourt_wayside_shrine", face));
                return;
            }
        }
    }

    /** The first open spot round x, z with {@code room} of grass on every side. */
    private static void spot(TownLand t, int x, int z, int room, BiFunction<Integer, Integer, Boolean> use) {
        for (int s = 0; s < 16; s++)
            for (int dx = -s; dx <= s; dx++)
                for (int dz = -s; dz <= s; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != s || !t.clear(x + dx - room, z + dz - room, x + dx + room, z + dz + room, TownLand.GRASS)) continue;
                    int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
                    for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) {
                        lo = Math.min(lo, t.ground(x + dx + i, z + dz + j));
                        hi = Math.max(hi, t.ground(x + dx + i, z + dz + j));
                    }
                    if (lo != hi) continue;
                    use.apply(x + dx, z + dz);
                    return;
                }
    }
}
