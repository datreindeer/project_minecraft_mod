package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Game test for the big ore veins (gen_ore_veins.py): the material rule and every metal's density function load, and for
 * each metal a vein is found inside its depth band within 2000 blocks (the same lookup the Miner's map uses).
 */
@EventBusSubscriber(modid = MODID)
public final class OreVeinsTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> TEST = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "ore_veins"));

    static {
        TEST_FUNCTIONS.register("ore_veins", () -> OreVeinsTest::test);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "ore_veins"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "ore_veins"), new FunctionGameTestInstance(TEST, TestArea.of(env, 20, true)));
    }

    private static void test(GameTestHelper helper) {
        var level = helper.getLevel();
        var rules = level.registryAccess().lookupOrThrow(Registries.MATERIAL_RULE);
        helper.assertTrue(rules.containsKey(Identifier.fromNamespaceAndPath(MODID, "ore_veins")), "material rule mechanical:ore_veins missing");
        RandomSource r = RandomSource.create(42);
        for (OreVeins.Metal metal : OreVeins.Metal.values()) {
            BlockPos at = OreVeins.find(level, metal, BlockPos.ZERO, 0, 2000, 4000, r);
            helper.assertTrue(at != null, "no " + metal.id() + " vein within 2000 blocks");
            helper.assertTrue(at.getY() >= metal.lo && at.getY() <= metal.hi, metal.id() + " vein outside its band: " + at);
            helper.assertTrue(OreVeins.density(level, metal, at.getX(), at.getY(), at.getZ()) > 0, metal.id() + " density not positive at " + at);
            helper.assertTrue(OreVeins.density(level, metal, at.getX(), metal.hi + 20, at.getZ()) < 0, metal.id() + " vein above its band");
        }
        helper.succeed();
    }

    private OreVeinsTest() {}
}
