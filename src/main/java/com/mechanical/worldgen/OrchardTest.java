package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Every orchard stands on level grass as many trees of its own kind. */
@EventBusSubscriber(modid = MODID)
public final class OrchardTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("orchards", () -> OrchardTest::orchards);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "orchards"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "orchards"), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "orchards")), TestArea.of(env, 200, true)));
    }

    private static void orchards(GameTestHelper h) {
        var level = h.getLevel();
        var features = level.registryAccess().lookupOrThrow(Registries.FEATURE);
        var ids = features.keySet().stream().filter(i -> i.getNamespace().equals(MODID) && i.getPath().startsWith("orchard_")).toList();
        h.assertTrue(ids.size() >= 30, "an orchard per fruit tree: " + ids.size());
        BlockPos at = h.absolutePos(new BlockPos(0, 4, 0));
        BlockPos middle = new BlockPos((at.getX() & ~15) + 8, at.getY(), (at.getZ() & ~15) + 8);
        for (Identifier id : ids) {
            for (BlockPos p : BlockPos.betweenClosed(middle.offset(-16, -1, -16), middle.offset(16, 30, 16)))
                level.setBlock(p, (p.getY() < middle.getY() ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 2);
            features.getValue(id).place(level, level.getChunkSource().getGenerator(), level.getRandom(), middle);
            int trunks = 0;
            for (BlockPos p : BlockPos.betweenClosed(middle.offset(-14, 0, -14), middle.offset(14, 0, 14))) {
                var s = level.getBlockState(p);
                if (s.is(BlockTags.LOGS) || BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().endsWith("_trunk")) trunks++;
            }
            h.assertTrue(trunks >= 8, id + " stands as a grove: " + trunks + " trunks");
        }
        h.succeed();
    }
}
