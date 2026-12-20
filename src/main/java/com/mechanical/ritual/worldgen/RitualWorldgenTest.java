package com.mechanical.ritual.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.ritual.Ritual;
import com.mechanical.ritual.RitualAltarBlockEntity;
import com.mechanical.ritual.RitualBlocks;
import com.mechanical.ritual.RitualCircle;
import com.mechanical.ritual.RitualProps;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Ritual Circles phase 8: the level from the distance to 0,0, the biome group from the ritual_<group> tags (vanilla and
 * the mod's biomes, none for the Scorched Barrens), the structure and its set load, and a circle built in a cold biome
 * mixes its variant stones into the black floor. The circle (radius 8.5) stands with its altar at relative 8,5,8.
 */
@EventBusSubscriber(modid = MODID)
public final class RitualWorldgenTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] TESTS = {"ritual_level_by_distance", "ritual_group_by_biome", "ritual_tints"};

    static {
        TEST_FUNCTIONS.register("ritual_level_by_distance", () -> RitualWorldgenTest::levels);
        TEST_FUNCTIONS.register("ritual_group_by_biome", () -> RitualWorldgenTest::groups);
        TEST_FUNCTIONS.register("ritual_tints", () -> RitualWorldgenTest::tints);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "ritual_worldgen"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String t : TESTS)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, t), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, t)), TestArea.of(env, 40, true)));
    }

    private static void levels(GameTestHelper h) {
        int[][] cases = {{0, 0, 1}, {500, 500, 1}, {799, 0, 1}, {800, 0, 2}, {0, -1599, 2}, {1600, 0, 3}, {-1800, 1800, 3},
                {2600, 0, 4}, {0, 3999, 4}, {4000, 0, 5}, {-20000, 9000, 5}};
        for (int[] c : cases) {
            int got = RitualCircleStructure.levelAt(c[0], c[1]);
            h.assertTrue(got == c[2], "level at " + c[0] + "," + c[1] + ": " + got + ", wanted " + c[2]);
        }
        h.succeed();
    }

    private static void groups(GameTestHelper h) {
        var biomes = h.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        Object[][] cases = {
                {Biomes.SNOWY_PLAINS, Ritual.Group.COLD}, {mod("glacial_moraine"), Ritual.Group.COLD},
                {Biomes.DESERT, Ritual.Group.SAND}, {mod("ochre_badlands"), Ritual.Group.SAND},
                {Biomes.FOREST, Ritual.Group.FOREST}, {mod("deciduous_forest"), Ritual.Group.FOREST},
                {Biomes.SWAMP, Ritual.Group.SWAMP}, {mod("peat_bog"), Ritual.Group.SWAMP},
                {Biomes.STONY_PEAKS, Ritual.Group.MOUNTAIN}, {mod("slate_highlands"), Ritual.Group.MOUNTAIN},
                {Biomes.PLAINS, Ritual.Group.PLAINS}, {mod("chalk_downs"), Ritual.Group.PLAINS},
                {mod("scorched_barrens"), null}, {Biomes.OCEAN, null}, {Biomes.RIVER, null}};
        for (Object[] c : cases) {
            @SuppressWarnings("unchecked")
            ResourceKey<Biome> key = (ResourceKey<Biome>) c[0];
            Ritual.Group got = RitualCircleStructure.group(biomes.getOrThrow(key));
            h.assertTrue(got == c[1], key.identifier() + " is " + got + ", wanted " + c[1]);
        }
        h.assertTrue(h.getLevel().registryAccess().lookupOrThrow(Registries.STRUCTURE).get(RitualCircleStructure.KEY).isPresent()
                && h.getLevel().registryAccess().lookupOrThrow(Registries.STRUCTURE_SET)
                        .get(ResourceKey.create(Registries.STRUCTURE_SET, Identifier.fromNamespaceAndPath(MODID, "ritual_circle"))).isPresent(),
                "the structure and its set load");
        h.succeed();
    }

    private static ResourceKey<Biome> mod(String name) {
        return ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath(MODID, name));
    }

    private static void tints(GameTestHelper h) {
        BlockPos altar = RitualCircle.build(h.getLevel(), h.absolutePos(new BlockPos(8, 5, 8)), 4, Ritual.Group.COLD);
        h.assertTrue(h.getLevel().getBlockEntity(altar) instanceof RitualAltarBlockEntity a && a.ritualLevel() == 4 && a.group() == Ritual.Group.COLD,
                "a level 4 cold altar");
        int floor = 0;
        for (int x = 1; x <= 15; x++)
            for (int z = 1; z <= 15; z++) {
                var s = h.getBlockState(new BlockPos(x, 4, z));
                if (!s.is(RitualBlocks.FLOOR.get())) continue;
                floor++;
                h.assertTrue(s.getValue(RitualProps.GLOW) == 1 && s.getValue(RitualProps.Floor.PX) == x - 1 && s.getValue(RitualProps.Floor.PZ) == z - 1,
                        "the cold's picture, each block its own part: " + s);
            }
        h.assertTrue(floor > 150, "the carved floor fills the circle: " + floor);
        h.assertTrue(h.getBlockState(new BlockPos(1, 5, 8)).getValue(RitualProps.GLOW) == 1, "the brazier burns in the cold's colour");
        RitualAltarBlockEntity a = (RitualAltarBlockEntity) h.getLevel().getBlockEntity(altar);
        h.assertFalse(RitualWorldgenCommands.renew(h.getLevel(), a), "a circle of today's size is left alone by /ritual regen");
        java.util.UUID who = java.util.UUID.randomUUID();
        a.usedBy().add(who);
        h.getLevel().setBlock(altar.offset(9, 0, 2), RitualBlocks.RUIN.get().defaultBlockState(), 2); // a stone of the old ring
        h.assertTrue(RitualWorldgenCommands.renew(h.getLevel(), a), "one of the old size is built anew");
        h.assertTrue(h.getLevel().getBlockEntity(altar) instanceof RitualAltarBlockEntity now && now.usedBy().contains(who) && now.ritualLevel() == 4
                && !h.getLevel().getBlockState(altar.offset(9, 0, 2)).is(RitualBlocks.RUIN.get()), "it keeps its level and who used it up; the old stone is gone");
        h.succeed();
    }

    private RitualWorldgenTest() {}
}
