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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Every elder giant is 8+ blocks thick and can be walked up, from the ground out onto a limb. */
@EventBusSubscriber(modid = MODID)
public final class ElderGroveTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("elder_grove", () -> ElderGroveTest::trees);
    }

    public static void init(IEventBus bus) {
        TEST_FUNCTIONS.register(bus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "elder_grove"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "elder_grove"), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "elder_grove")), TestArea.of(env, 200, true)));
    }

    private static void trees(GameTestHelper h) {
        var structures = h.getLevel().registryAccess().lookupOrThrow(Registries.STRUCTURE);
        h.assertTrue(structures.containsKey(Identifier.fromNamespaceAndPath(MODID, "elder_tree")), "elder_tree structure is loaded");
        int g = 64;
        for (long seed = 1; seed <= 20; seed++) {
            ElderGrove.Shape s = ElderGrove.Shape.get(seed, new BlockPos(0, g, 0), (x, z) -> g);
            int width = 0;
            for (int x = -12; x <= 12; x++) if (solid(s, new BlockPos(x, g + 10, 0), g)) width++;
            h.assertTrue(width >= 8, "seed " + seed + ": trunk " + width + " wide");
            h.assertTrue(climbs(s, g), "seed " + seed + ": the stair reaches out onto a limb");
        }
        h.succeed();
    }

    private static boolean solid(ElderGrove.Shape s, BlockPos p, int g) {
        BlockState state = s.solid.get(p);
        return state == null ? p.getY() < g : !state.isAir();
    }

    private static boolean free(ElderGrove.Shape s, BlockPos p, int g) {
        BlockState soft = s.soft.get(p);
        return !solid(s, p, g) && (soft == null || !(soft.getBlock() instanceof LeavesBlock) && !soft.is(Blocks.MANGROVE_ROOTS));
    }

    private static boolean stands(ElderGrove.Shape s, BlockPos p, int g) {
        return solid(s, p.below(), g) && free(s, p, g) && free(s, p.above(), g);
    }

    /** Walking (and jumping one block) from the ground beside the first step to a limb, 9 blocks out from the trunk's side. */
    private static boolean climbs(ElderGrove.Shape s, int g) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        for (BlockPos p : BlockPos.betweenClosed(s.stair[0].offset(-4, -1, -4), s.stair[0].offset(4, 1, 4)))
            if (p.getY() == g && stands(s, p, g)) queue.add(p.immutable());
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            if (at.getY() > g + s.top && Math.hypot(at.getX(), at.getZ()) > s.trunkRadius + 8) return true;
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos next = at.relative(d).above(dy);
                    if (next.getY() < g || Math.abs(next.getX()) > 30 || Math.abs(next.getZ()) > 30) continue;
                    if (dy == 1 && !free(s, at.above(2), g) || dy == -1 && !free(s, next.above(2), g)) continue;
                    if (stands(s, next, g) && seen.add(next)) queue.add(next);
                }
        }
        return false;
    }
}
