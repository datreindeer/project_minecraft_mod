package com.mechanical.worldgen.fun;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Troll Wood pieces on flat ground: a tree grows, boulders stand, and a hollow's hoard can be walked to. */
@EventBusSubscriber(modid = MODID)
public final class TrollWoodTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("troll_wood", () -> TrollWoodTest::trollWood);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "troll_wood"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "troll_wood"), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "troll_wood")), TestArea.of(env, 200, true)));
    }

    private static void trollWood(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(0, 8, 0));
        BlockPos middle = new BlockPos((at.getX() & ~15) + 8, at.getY(), (at.getZ() & ~15) + 8);
        for (int seed = 0; seed < 12; seed++) {
            var random = RandomSource.create(seed);
            flat(level, middle);
            h.assertTrue(TrollWood.TREE.place(level, level.getChunkSource().getGenerator(), random, middle), "tree, seed " + seed);
            h.assertTrue(count(level, middle, BlockTags.LOGS) >= 8 && count(level, middle, BlockTags.LEAVES) >= 20, "a whole tree, seed " + seed);
            flat(level, middle);
            h.assertTrue(TrollWood.ROCKS.place(level, level.getChunkSource().getGenerator(), random, middle), "rocks, seed " + seed);
            flat(level, middle);
            h.assertTrue(TrollWood.HOLLOW.place(level, level.getChunkSource().getGenerator(), random, middle), "hollow, seed " + seed);
            h.assertTrue(walkable(level, middle), "the hoard can be walked to, seed " + seed);
        }
        h.succeed();
    }

    private static void flat(ServerLevel level, BlockPos middle) {
        for (BlockPos p : BlockPos.betweenClosed(middle.offset(-14, -6, -14), middle.offset(14, 20, 14)))
            level.setBlock(p, (p.getY() >= middle.getY() ? Blocks.AIR : p.getY() == middle.getY() - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT)
                    .defaultBlockState(), 2);
    }

    private static int count(ServerLevel level, BlockPos middle, net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> tag) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(middle.offset(-14, 0, -14), middle.offset(14, 20, 14))) if (level.getBlockState(p).is(tag)) n++;
        return n;
    }

    /** Flood from open ground 9 out, a step up or down at a time, until standing beside the barrel. */
    private static boolean walkable(ServerLevel level, BlockPos middle) {
        Set<BlockPos> seen = new HashSet<>();
        var queue = new ArrayDeque<BlockPos>();
        for (Direction d : Direction.Plane.HORIZONTAL) queue.add(middle.relative(d, 11));
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (level.getBlockState(p.relative(d)).is(Blocks.BARREL)) return true;
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = p.relative(d).above(dy);
                    if (Math.abs(n.getX() - middle.getX()) <= 12 && Math.abs(n.getZ() - middle.getZ()) <= 12 && stands(level, n) && seen.add(n)) queue.add(n);
                }
            }
        }
        return false;
    }

    private static boolean stands(ServerLevel level, BlockPos p) {
        return free(level, p) && free(level, p.above()) && !free(level, p.below());
    }

    private static boolean free(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }
}
