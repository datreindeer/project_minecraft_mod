package com.mechanical.map;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Game test for area names: islands, skerries, regions on large land, tribe visibility and the saved form. */
@EventBusSubscriber(modid = MODID)
public final class AreasTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> TEST = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "area_names"));

    static {
        TEST_FUNCTIONS.register("area_names", () -> AreasTest::test);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "area_names"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "area_names"),
                new FunctionGameTestInstance(TEST, com.mechanical.TestArea.of(env, 20, true)));
    }

    /** A 20x20 cell island at the origin, a 2x2 skerry at cell 100, and endless land from cell x 1000 on. */
    private static final Landmass.Ground WORLD = (x, z) -> x >= 0 && x < 20 && z >= 0 && z < 20 || x >= 100 && x < 102 && z >= 0 && z < 2 || x >= 1000;

    private static void test(GameTestHelper h) {
        int c = Landmass.CELL;
        Areas.Finder finder = new Areas.Finder(5, WORLD);
        Areas.Spot isle = finder.at(10, 10);
        h.assertTrue(isle != null && isle.island(), "a small landmass is an island");
        h.assertTrue(isle.equals(new Areas.Finder(5, WORLD).at(19 * c + 1, 19 * c + 1)), "the same island from its other end, worked out afresh");
        h.assertTrue(finder.at(-500, 0) == null, "the sea has no name");
        h.assertTrue(finder.at(100 * c + 1, 1) == null, "a skerry has no name");
        Areas.Spot near = finder.at(1000 * c + 1, 0), far = finder.at(1000 * c + 4 * Areas.REGION, 0);
        h.assertTrue(near != null && !near.island() && !far.island(), "large land is cut into regions");
        h.assertTrue(!near.key().equals(far.key()), "regions far apart differ");
        h.assertTrue(near.key().equals(new Areas.Finder(5, WORLD).at(1000 * c + 1, 0).key()), "a region is the same after a restart");
        // a landmass just over the limit stays large from cells the first fill never reached
        Landmass.Ground strip = (x, z) -> z == 0 && x >= 0 && x <= Areas.ISLAND_LIMIT + 10;
        Areas.Finder long1 = new Areas.Finder(5, strip);
        h.assertTrue(!long1.at(0, 0).island() && !long1.at((Areas.ISLAND_LIMIT + 5) * c, 0).island(), "over the limit is never an island");

        Areas areas = new Areas();
        UUID me = UUID.randomUUID(), other = UUID.randomUUID();
        Areas.Area first = areas.visit(5, isle, me);
        h.assertTrue(areas.visit(5, isle, other).name().equals(first.name()), "one name per area");
        h.assertTrue(!areas.visit(5, near, other).name().equals(first.name()), "two areas, two names");
        h.assertTrue(areas.known(Set.of(me)).size() == 1 && areas.known(Set.of(other)).size() == 2, "names show to those who have been there");
        h.assertTrue(new Areas().visit(5, isle, me).name().equals(first.name()), "the name comes from seed and place");
        var saved = Areas.CODEC.encodeStart(NbtOps.INSTANCE, areas).getOrThrow();
        Areas loaded = Areas.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
        h.assertTrue(loaded.known(Set.of(me)).get(0).name().equals(first.name()), "names survive saving");
        h.assertTrue(ChunkPos.getX(ChunkPos.pack(3, -4)) == 3, "cells pack like chunks");
        h.succeed();
    }
}
