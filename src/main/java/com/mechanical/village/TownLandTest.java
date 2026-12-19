package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import com.mechanical.worldgen.region.RegionCheck;
import com.mechanical.worldgen.region.RegionEngine;
import com.mechanical.worldgen.region.TownSites;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Town lands: never two near each other, poor villages between them and never within one's reach; and on hilly ground,
 * turned every way, each size (large, smaller, village) gets its landmarks, homes, gates and an even ground.
 */
@EventBusSubscriber(modid = MODID)
public final class TownLandTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Identifier ID = Identifier.fromNamespaceAndPath(MODID, "town_land");
    private static final ResourceKey<Consumer<GameTestHelper>> TEST = ResourceKey.create(Registries.TEST_FUNCTION, ID);

    static {
        TEST_FUNCTIONS.register("town_land", () -> TownLandTest::test);
        TEST_FUNCTIONS.register("town_land_map", () -> TownLandTest::map);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
        TownCropsTest.init(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(ID, new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(ID, new FunctionGameTestInstance(TEST, com.mechanical.TestArea.of(env, 40, true)));
        Identifier map = Identifier.fromNamespaceAndPath(MODID, "town_land_map");
        event.registerTest(map, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, map), com.mechanical.TestArea.of(env, 600, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException("town_land: " + what);
    }

    /** The map shows a town land as the whole chunks inside its wall, once its plan is made off the server thread. */
    private static void map(GameTestHelper h) {
        TownSites.Site site = new TownSites.Site(3000, -500, 4242, 5, TownSites.LARGE);
        TownLands.plan(h.getLevel(), site); // a test's ticks outrun the planner thread: made here, then found as the map finds it
        h.succeedWhen(() -> {
            java.util.Set<Long> chunks = TownLands.chunks(h.getLevel(), site);
            if (chunks == null) { // other tests' plans (in the whole suite) can drop it from the cache of 24: made again here
                TownLands.plan(h.getLevel(), site);
                chunks = TownLands.chunks(h.getLevel(), site);
            }
            check(h, chunks != null, "plan not made yet");
            long middle = net.minecraft.world.level.ChunkPos.pack(site.x() >> 4, site.z() >> 4), corner = net.minecraft.world.level.ChunkPos.pack(site.x() + 390 >> 4, site.z() + 390 >> 4);
            check(h, chunks.contains(middle) && !chunks.contains(corner) && chunks.size() > 1300 && chunks.size() < 2100, "map land: " + chunks.size() + " chunks");
        });
    }

    private static void test(GameTestHelper h) {
        int found = 0, villages = 0;
        for (long seed : new long[] {12345, 777}) {
            TownSites all = RegionEngine.of(RegionCheck.engineSeed(seed)).towns();
            var sites = all.within(-9000, -9000, 9000, 9000);
            found += sites.size();
            for (TownSites.Site a : sites) for (TownSites.Site b : sites) check(h, a == b || a.distance(b.x(), b.z()) >= 2700, "two towns too near each other: " + a + " " + b);
            var vs = all.villages(-9000, -9000, 9000, 9000);
            villages += vs.size();
            for (TownSites.Site v : vs) {
                check(h, v.village(), "a town among the villages: " + v);
                for (TownSites.Site t : sites) check(h, v.distance(t.x(), t.z()) > t.reach() + v.reach() + 200, "a village within a town's reach: " + v + " " + t);
                for (TownSites.Site w : vs) check(h, v == w || v.distance(w.x(), w.z()) >= 700, "two villages too near each other: " + v + " " + w);
            }
        }
        check(h, found >= 2, "only " + found + " towns within 9 000 blocks of two worlds");
        check(h, villages >= 3 * found, "only " + villages + " villages for " + found + " towns within 9 000 blocks of two worlds");
        java.util.function.IntBinaryOperator hills = (x, z) -> 80 + (int) Math.round(7 * Math.sin(x / 60.0) * Math.cos(z / 75.0) + 5 * Math.sin((x - z) / 130.0));
        for (int turn = 0; turn < 8; turn++) {
            // the large town; the smaller with or without its brook, a mine or woodcutters, two or three gates; a village of each kind
            long small = 99 + turn + ((long) turn << 36) + ((long) (turn & 1) << 40) + ((long) (turn >> 1 & 1) << 44), village = 99 + turn + ((long) (turn & 1) << 52);
            for (TownSites.Site site : List.of(new TownSites.Site(1000 * turn, -500, 99 + turn, turn, TownSites.LARGE), new TownSites.Site(1000 * turn, -500, small, turn, TownSites.SMALL),
                    new TownSites.Site(1000 * turn, -500, village, turn, TownSites.VILLAGE))) {
                TownLand t = new TownLand(site, Heraldry.DEFAULT, hills);
                Map<String, Integer> got = new TreeMap<>();
                for (TownLand.Building b : t.buildings) got.merge(b.name, 1, Integer::sum);
                String at = " (" + t.layoutName() + ", turn " + turn + ": " + got + ")";
                for (String name : TownBuildings.landmarks(site.size())) check(h, got.containsKey(name), "no " + name + at);
                for (TownLand.Building b : t.buildings) check(h, t.wallClash(b).isEmpty(), b.name + " stands into the wall's clearance at " + t.wallClash(b) + at); // no roof over the walk or on a gatehouse
                int homes = got.getOrDefault("home", 0), r = t.inner() + 20, gates = t.gates().length;
                switch (site.size()) {
                    case TownSites.LARGE -> {
                        check(h, homes >= 90, "too few homes" + at);
                        check(h, gates == 4, "not four gates" + at);
                    }
                    case TownSites.SMALL -> {
                        check(h, got.containsKey(t.brook ? "watermill" : "windmill"), "no mill" + at);
                        check(h, got.containsKey("mine") || got.containsKey("woodcutters"), "neither mine nor woodcutters" + at);
                        check(h, homes >= 25 && homes <= 48, homes + " homes" + at);
                        check(h, gates >= 2 && gates <= 3 && t.wall().gates().size() == gates, gates + " gates" + at);
                        if (turn < 2) check(h, t.beds() >= 80 && t.beds() <= 150, t.beds() + " beds" + at);
                    }
                    default -> {
                        check(h, homes >= 8 && homes <= 16, homes + " homes" + at);
                        check(h, gates == 2, "not two ways in" + at);
                        check(h, t.buildings.stream().noneMatch(b -> b.name.equals("castle")), "a castle in a village" + at);
                    }
                }
                int steep = 0;
                for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) {
                    if (Math.hypot(x, z) > r - 10 || t.kind(x, z) == TownLand.WATER || t.kind(x, z) == TownLand.BRIDGE) continue;
                    for (int[] d : new int[][] {{1, 0}, {0, 1}}) if (t.kind(x + d[0], z + d[1]) != TownLand.WATER && t.kind(x + d[0], z + d[1]) != TownLand.BRIDGE && Math.abs(t.half(x, z) - t.half(x + d[0], z + d[1])) > 2) steep++;
                }
                check(h, steep < 60, steep + " steps over a block" + at);
            }
        }
        // the desert's and the savanna's: the same landmarks, every building drawn in the climate's blocks, no turf on desert ground
        for (Medieval.Style style : new Medieval.Style[] {Medieval.Style.DESERT, Medieval.Style.SAVANNA})
            for (TownSites.Site site : List.of(new TownSites.Site(0, -500, 99, 1, TownSites.SMALL, style), new TownSites.Site(0, -500, 98, 2, TownSites.VILLAGE, style))) {
                TownLand t = new TownLand(site, Heraldry.DEFAULT, hills);
                Map<String, Integer> got = new TreeMap<>();
                for (TownLand.Building b : t.buildings) got.merge(b.name, 1, Integer::sum);
                String at = " (" + style + " " + t.layoutName() + ": " + got + ")";
                for (String name : TownBuildings.landmarks(site.size())) check(h, got.containsKey(name), "no " + name + at);
                check(h, got.getOrDefault("home", 0) >= (site.village() ? 8 : 25), "too few homes" + at);
                for (TownLand.Building b : t.buildings) t.drawn(b); // every block the climate swaps in exists
                if (!site.village()) t.wall().emit(t.cx - 40, t.cz - t.R, t.cx + 40, t.cz + t.R, (p, s) -> {});
                if (style != Medieval.Style.DESERT) continue;
                TownGround ground = new TownGround(t);
                int[] grass = {0};
                for (int x = -t.R; x <= t.R; x += 5) for (int z = -t.R; z <= t.R; z += 5)
                    if (t.half(x, z) != Short.MIN_VALUE) ground.cover(x, z, 70, (y, s) -> grass[0] += s.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) ? 1 : 0);
                check(h, grass[0] == 0, grass[0] + " grass blocks on desert ground" + at);
            }
        h.succeed();
    }
}
