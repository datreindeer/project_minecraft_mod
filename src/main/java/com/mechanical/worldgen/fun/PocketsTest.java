package com.mechanical.worldgen.fun;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.mechanical.Deadwood;
import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Every pocket stands on level grass with the thing that makes it what it is. */
@EventBusSubscriber(modid = MODID)
public final class PocketsTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("pockets", () -> PocketsTest::pockets);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "pockets"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "pockets"), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "pockets")), TestArea.of(env, 200, true)));
    }

    private static void pockets(GameTestHelper h) {
        var level = h.getLevel();
        var features = level.registryAccess().lookupOrThrow(Registries.FEATURE);
        Map<String, Block> marks = Map.of("flower_glade", Blocks.BEE_NEST, "still_tarn", Deadwood.BROKEN_DEADWOOD.get(),
                "old_cairn", Blocks.BARREL, "giant_grove_beech", BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(MODID, "beech_log")), "fairy_ring", Blocks.CANDLE, "hollow_log_oak", Blocks.OAK_LOG);
        BlockPos at = h.absolutePos(new BlockPos(0, 8, 0));
        BlockPos middle = new BlockPos((at.getX() & ~15) + 8, at.getY(), (at.getZ() & ~15) + 8);
        marks.forEach((name, mark) -> {
            for (BlockPos p : BlockPos.betweenClosed(middle.offset(-18, -6, -18), middle.offset(18, 32, 18)))
                level.setBlock(p, (p.getY() < middle.getY() ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 2);
            var feature = features.getValue(Identifier.fromNamespaceAndPath(MODID, name));
            h.assertTrue(feature != null && feature.place(level, level.getChunkSource().getGenerator(), level.getRandom(), middle), name + " placed");
            h.assertTrue(BlockPos.betweenClosedStream(middle.offset(-14, -4, -14), middle.offset(14, 30, 14))
                    .anyMatch(p -> level.getBlockState(p).is(mark)), name + " has its " + mark.getDescriptionId());
        });
        h.succeed();
    }
}
