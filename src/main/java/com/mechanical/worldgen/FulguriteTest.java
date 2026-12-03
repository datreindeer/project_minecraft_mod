package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.people.MagicGoods;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Lightning at night fuses sand to Fulgurite, not by day and not on stone; a rod on sand leads it down; the drops ({@code fulgurite}). */
@EventBusSubscriber(modid = MODID)
public final class FulguriteTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("fulgurite", () -> FulguriteTest::fulgurite);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "fulgurite"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "fulgurite"), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "fulgurite")), TestArea.of(env, 40, true)));
    }

    /** Fulgurite blocks in the 7x7 column round the strike at rel (x, 8, z). */
    private static int fused(GameTestHelper h, int x, int z) {
        return count(h, x, z, Fulgurite.FULGURITE.get());
    }

    private static int count(GameTestHelper h, int x, int z, Block block) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(h.absolutePos(new BlockPos(x - 3, 0, z - 3)), h.absolutePos(new BlockPos(x + 3, 8, z + 3))))
            if (h.getLevel().getBlockState(p).is(block)) n++;
        return n;
    }

    private static void fulgurite(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // four 7x7 pits of ground, 8 deep: sand, sand, stone, sand with a lightning rod
        int[][] spots = {{3, 3}, {12, 3}, {3, 12}, {12, 12}};
        Block[] ground = {Blocks.SAND, Blocks.SAND, Blocks.STONE, Blocks.SAND};
        for (int i = 0; i < 4; i++)
            for (BlockPos p : BlockPos.betweenClosed(new BlockPos(spots[i][0] - 3, 1, spots[i][1] - 3), new BlockPos(spots[i][0] + 3, 8, spots[i][1] + 3)))
                h.setBlock(p.immutable(), ground[i]);
        h.setBlock(new BlockPos(12, 9, 12), Blocks.LIGHTNING_ROD.asList().getFirst());

        h.assertTrue(Fulgurite.strike(level, h.absolutePos(new BlockPos(3, 8, 3)), true), "lightning on sand at night fuses it");
        int night = fused(h, 3, 3);
        h.assertTrue(night >= 3, "a root of glass, at least the strike point and 2 down: " + night);
        h.assertTrue(level.getBlockState(h.absolutePos(new BlockPos(3, 8, 3))).is(Fulgurite.FULGURITE.get()), "the strike point is glass");
        h.assertTrue(count(h, 3, 3, Fulgurite.SCORCHED_SAND.get()) >= 1, "a scorched halo round the glass");
        // every sand block beside the glass on the surface is in the heavy ring, facing the glass
        for (BlockPos p : BlockPos.betweenClosed(h.absolutePos(new BlockPos(0, 8, 0)), h.absolutePos(new BlockPos(6, 8, 6)))) {
            var st = level.getBlockState(p);
            if (!st.is(Fulgurite.SCORCHED_SAND.get()) || !st.getValue(Fulgurite.ScorchedBlock.HEAVY)) continue;
            h.assertTrue(level.getBlockState(p.relative(st.getValue(Fulgurite.ScorchedBlock.FACING))).is(Fulgurite.FULGURITE.get()), "a heavy scorch faces the glass at " + p);
        }
        for (BlockPos p : BlockPos.betweenClosed(h.absolutePos(new BlockPos(0, 8, 0)), h.absolutePos(new BlockPos(6, 8, 6))))
            if (level.getBlockState(p).is(Blocks.SAND))
                for (var dir : net.minecraft.core.Direction.Plane.HORIZONTAL)
                    h.assertTrue(!level.getBlockState(p.relative(dir)).is(Fulgurite.FULGURITE.get()), "no clean sand touches the glass at " + p);
        h.assertTrue(!Fulgurite.strike(level, h.absolutePos(new BlockPos(12, 8, 3)), false) && fused(h, 12, 3) == 0
                && count(h, 12, 3, Fulgurite.SCORCHED_SAND.get()) == 0, "nothing by day");
        h.assertTrue(!Fulgurite.strike(level, h.absolutePos(new BlockPos(3, 8, 12)), true) && fused(h, 3, 12) == 0, "nothing on stone");
        h.assertTrue(Fulgurite.strike(level, h.absolutePos(new BlockPos(12, 9, 12)), true), "a rod on sand leads the bolt down");
        h.assertTrue(level.getBlockState(h.absolutePos(new BlockPos(12, 8, 12))).is(Fulgurite.FULGURITE.get())
                && level.getBlockState(h.absolutePos(new BlockPos(12, 9, 12))).is(BlockTags.LIGHTNING_RODS), "glass under the rod, the rod stands");

        // drops by hand: always sand, Nightglass now and then (10 %)
        BlockPos at = h.absolutePos(new BlockPos(3, 8, 3));
        var state = Fulgurite.FULGURITE.get().defaultBlockState();
        int sand = 0, glass = 0, rolls = 400;
        for (int i = 0; i < rolls; i++)
            for (ItemStack s : Block.getDrops(state, level, at, null)) {
                if (s.is(Items.SAND)) sand += s.getCount();
                else if (s.is(MagicGoods.NIGHTGLASS.get())) glass += s.getCount();
                else h.assertTrue(false, "only sand and Nightglass drop, got " + s);
            }
        h.assertTrue(sand >= rolls, "at least one sand each time: " + sand);
        h.assertTrue(glass >= 15 && glass <= 70, "Nightglass about one in ten: " + glass + " of " + rolls);
        var red = state.setValue(Fulgurite.FulguriteBlock.GROUND, Fulgurite.Ground.RED_SAND);
        h.assertTrue(Block.getDrops(red, level, at, null).stream().anyMatch(s -> s.is(Items.RED_SAND))
                && Block.getDrops(red, level, at, null).stream().noneMatch(s -> s.is(Items.SAND)), "red sand fulgurite crumbles to red sand");
        // the halo gives back plain sand, red sand and gravel
        h.assertTrue(Block.getDrops(Fulgurite.SCORCHED_SAND.get().defaultBlockState(), level, at, null).stream().allMatch(s -> s.is(Items.SAND))
                && Block.getDrops(Fulgurite.SCORCHED_RED_SAND.get().defaultBlockState(), level, at, null).stream().allMatch(s -> s.is(Items.RED_SAND))
                && Block.getDrops(Fulgurite.SCORCHED_GRAVEL.get().defaultBlockState(), level, at, null).stream().allMatch(s -> s.is(Items.GRAVEL))
                && !Block.getDrops(Fulgurite.SCORCHED_SAND.get().defaultBlockState(), level, at, null).isEmpty(), "scorched sand drops plain sand");
        h.succeed();
    }

    private FulguriteTest() {}
}
