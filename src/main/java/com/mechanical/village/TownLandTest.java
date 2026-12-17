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

/** Town lands: never two near each other, and on hilly ground, turned every way, each gets its landmarks, homes and an even ground. */
@EventBusSubscriber(modid = MODID)
public final class TownLandTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Identifier ID = Identifier.fromNamespaceAndPath(MODID, "town_land");
    private static final ResourceKey<Consumer<GameTestHelper>> TEST = ResourceKey.create(Registries.TEST_FUNCTION, ID);

    static {
        TEST_FUNCTIONS.register("town_land", () -> TownLandTest::test);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(ID, new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(ID, new FunctionGameTestInstance(TEST, com.mechanical.TestArea.of(env, 40, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException("town_land: " + what);
    }

    private static void test(GameTestHelper h) {
        int found = 0;
        for (long seed : new long[] {12345, 777}) {
            var sites = RegionEngine.of(RegionCheck.engineSeed(seed)).towns().within(-9000, -9000, 9000, 9000);
            found += sites.size();
            for (TownSites.Site a : sites) for (TownSites.Site b : sites) check(h, a == b || a.distance(b.x(), b.z()) >= 2700, "two towns too near each other: " + a + " " + b);
        }
        check(h, found >= 2, "only " + found + " towns within 9 000 blocks of two worlds");
        for (int turn = 0; turn < 8; turn++) {
            TownLand t = new TownLand(new TownSites.Site(1000 * turn, -500, 99 + turn, turn), Heraldry.DEFAULT,
                    (x, z) -> 80 + (int) Math.round(7 * Math.sin(x / 60.0) * Math.cos(z / 75.0) + 5 * Math.sin((x - z) / 130.0)));
            Map<String, Integer> got = new TreeMap<>();
            for (TownLand.Building b : t.buildings) got.merge(b.name, 1, Integer::sum);
            String at = " (turn " + turn + ": " + got + ")";
            for (String name : TownBuildings.LANDMARKS) check(h, got.containsKey(name), "no " + name + at);
            check(h, got.get("home") >= 90, "too few homes" + at);
            int steep = 0;
            for (int x = -340; x <= 340; x++) for (int z = -340; z <= 340; z++) {
                if (Math.hypot(x, z) > 330 || t.kind(x, z) == TownLand.WATER || t.kind(x, z) == TownLand.BRIDGE) continue;
                for (int[] d : new int[][] {{1, 0}, {0, 1}}) if (t.kind(x + d[0], z + d[1]) != TownLand.WATER && t.kind(x + d[0], z + d[1]) != TownLand.BRIDGE && Math.abs(t.half(x, z) - t.half(x + d[0], z + d[1])) > 2) steep++;
            }
            check(h, steep < 60, steep + " steps over a block" + at);
            check(h, t.wall().gates().size() == 4, "not four gates" + at);
        }
        h.succeed();
    }
}
