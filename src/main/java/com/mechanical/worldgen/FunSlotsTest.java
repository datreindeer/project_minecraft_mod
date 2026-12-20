package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;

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

/** Every fun biome has a climate slot: a ModBiomes row on a slot vanilla never fills leaves the biome out, silently. */
@EventBusSubscriber(modid = MODID)
public final class FunSlotsTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("fun_biome_slots", () -> FunSlotsTest::slots);
    }

    public static void init(IEventBus bus) {
        TEST_FUNCTIONS.register(bus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "fun_biome_slots"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "fun_biome_slots"), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "fun_biome_slots")), TestArea.of(env, 200, true)));
    }

    private static void slots(GameTestHelper h) {
        var source = RoadNetwork.forSeed(h.getLevel().getServer(), 12345).world.gen().getBiomeSource();
        var there = source.possibleBiomes().stream().map(b -> b.getRegisteredName()).toList();
        for (String name : new String[] {"troll_wood", "geyser_basin", "elder_grove", "sunken_forest", "giants_field", "glowing_marsh"})
            h.assertTrue(there.contains(MODID + ":" + name), name + " has no climate slot");
        h.succeed();
    }
}
