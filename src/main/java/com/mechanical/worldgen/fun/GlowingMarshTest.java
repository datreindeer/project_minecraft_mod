package com.mechanical.worldgen.fun;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The marsh digs pools that hold their water, with deep water for the wisps, and grows a Lantern Mushroom. */
@EventBusSubscriber(modid = MODID)
public final class GlowingMarshTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("glowing_marsh", () -> GlowingMarshTest::marsh);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "glowing_marsh"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "glowing_marsh"), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "glowing_marsh")), TestArea.of(env, 200, true)));
    }

    private static void marsh(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(0, 5, 0));
        BlockPos min = new BlockPos((at.getX() + 15) & ~15, at.getY(), (at.getZ() + 15) & ~15); // inside the padded box
        for (BlockPos p : BlockPos.betweenClosed(min.offset(-2, -5, -2), min.offset(17, 14, 17)))
            level.setBlock(p, (p.getY() < min.getY() ? Blocks.DIRT : Blocks.AIR).defaultBlockState(), 2);
        // a seed whose noise puts a deep pool in this chunk
        long seed = 0;
        search: for (; seed < 200; seed++)
            for (int x = 4; x < 12; x++)
                for (int z = 4; z < 12; z++)
                    if (GlowingMarsh.pool(seed, min.getX() + x, min.getZ() + z) > 0.7F) break search;
        GlowingMarsh.decorate(level, min, RandomSource.create(1), seed, true);
        int water = 0, deep = 0;
        for (BlockPos p : BlockPos.betweenClosed(min.offset(0, -4, 0), min.offset(15, -1, 15))) {
            if (!level.getFluidState(p).is(FluidTags.WATER)) continue;
            water++;
            if (GlowingMarsh.deepWater(level, p)) deep++;
            for (Direction d : Direction.values())
                h.assertTrue(d == Direction.UP || !level.getBlockState(p.relative(d)).isAir(), "the pool holds its water at " + p);
        }
        h.assertTrue(water > 10 && deep > 0, "dark pools with deep water: " + water + " water, " + deep + " deep");
        BlockPos base = min.offset(8, 0, 8);
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-5, -1, -5), base.offset(5, 12, 5)))
            level.setBlock(p, (p.getY() < base.getY() ? Blocks.DIRT : Blocks.AIR).defaultBlockState(), 2);
        h.assertTrue(GlowingMarsh.grow(level, base, RandomSource.create(3)), "a Lantern Mushroom grows");
        int stems = 0, caps = 0;
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-5, 0, -5), base.offset(5, 12, 5))) {
            var s = level.getBlockState(p);
            if (s.is(GlowingMarsh.STEM.get())) stems++;
            if (s.is(GlowingMarsh.CAP.get())) caps++;
            if (s.is(GlowingMarsh.GILLS.get())) h.assertTrue(s.canSurvive(level, p), "gills hang from the cap at " + p);
        }
        h.assertTrue(stems >= 4 && caps >= 9, "stem " + stems + ", cap " + caps);
        h.succeed();
    }
}
