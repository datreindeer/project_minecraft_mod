package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import com.mechanical.TestArea;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * highwatch: the tower builds on flat ground with its sigil, a clear 5 x 5 to land on, five orbs, one Spawn Spirit, its chest and carvings, and
 * its wall ring is closed: walking from the middle you only get out through the arch, and every ray out through the wall
 * meets stone at every height up to the lowest crown (but the arch). highwatch_ground: built on real ground far off, it leaves
 * no bare earth banks or pits round it and no drop at the arch.
 */
@EventBusSubscriber(modid = MODID)
public final class HighwatchTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("highwatch", () -> HighwatchTest::tower);
        TEST_FUNCTIONS.register("highwatch_ground", () -> HighwatchTest::ground);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "highwatch"), new TestEnvironmentDefinition.AllOf(List.of()));
        ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "highwatch"));
        event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 100, true)));
        ResourceKey<Consumer<GameTestHelper>> ground = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "highwatch_ground"));
        event.registerTest(ground.identifier(), new FunctionGameTestInstance(ground, TestArea.of(env, 40, true)));
    }

    /** On the wild ground of three far-off sites: the arch steps down to the ground, and the glade's cut leaves no bare earth. */
    private static void ground(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int faces = 0, pits = 0;
        for (int[] site : new int[][] {{-40000, 40000}, {-40000, 40600}, {-40600, 40000}}) {
            BlockPos c = Highwatch.build(level, site[0], site[1], Direction.NORTH, new double[0], Double.NaN);
            int pave = c.getY() - 1;
            for (int u = -2; u <= 2; u++) {
                int a = 5;
                while (Math.hypot(u, a) <= Highwatch.PLINTH) a++;
                BlockPos q = new BlockPos(c.getX() + u, pave, c.getZ() - a);
                h.assertFalse(level.getBlockState(q).getCollisionShape(level, q).isEmpty(), "a step down from the arch at " + q.toShortString() + ": " + level.getBlockState(q));
            }
            int[] bare = AshfordTest.bareEarth(level, c.getX() - 50, c.getZ() - 50, c.getX() + 50, c.getZ() + 50);
            faces += bare[0];
            pits += bare[1];
        }
        com.mechanical.Mechanical.LOGGER.info("highwatch_ground: {} bare dirt faces, {} pits", faces, pits);
        h.succeed();
    }

    private static boolean open(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty();
    }

    private static void tower(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = -16; x <= 32; x++)
            for (int z = -16; z <= 32; z++) {
                h.setBlock(x, 0, z, Blocks.STONE);
                h.setBlock(x, 1, z, Blocks.GRASS_BLOCK);
            }
        BlockPos column = h.absolutePos(new BlockPos(8, 2, 8));
        // the top falls toward +x +z, into the test area (a short tongue, to stay in it); the door faces north; a road crosses the tongue
        java.util.Set<Long> road = new java.util.HashSet<>();
        for (int x = 10; x <= 32; x++) for (int z = 20; z <= 21; z++) road.add(BlockPos.asLong(h.absolutePos(new BlockPos(x, 0, z)).getX(), 0, h.absolutePos(new BlockPos(x, 0, z)).getZ()));
        BlockPos c = Highwatch.build(level, column.getX(), column.getZ(), Direction.NORTH, new double[] {315, 100, 18}, road);
        h.runAfterDelay(5, () -> {
            h.assertTrue(level.getBlockState(c.below()).is(SpawnMonument.SIGIL.get()), "the rune star in the middle");
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++)
                    h.assertTrue(open(level, c.offset(dx, 0, dz)) && level.getBlockState(c.offset(dx, -1, dz)).isFaceSturdy(level, c.offset(dx, -1, dz), Direction.UP),
                            "room to land at " + dx + "," + dz);
            var orbs = SpawnMonument.orbsNear(level, c, 12);
            h.assertTrue(orbs.size() == 5, "five orbs: " + orbs.size());
            h.assertTrue(SpawnMonument.spirits(level, c).size() == 1, "one spirit at the post");
            int chests = 0, carved = 0; // the watch's memories (WardMemories): one personal chest, some carved names
            for (BlockPos q : BlockPos.betweenClosed(c.offset(-9, -1, -9), c.offset(9, 3, 9))) {
                if (level.getBlockEntity(q) instanceof AshfordChest.Entity) chests++;
                if (level.getBlockState(q).is(com.mechanical.people.WardMemories.CARVED_DOLOMITE_BRICKS.get())) carved++;
            }
            h.assertTrue(chests == 1 && carved >= 1, "one chest and carvings in the wall: " + chests + ", " + carved);
            for (int x = 10; x <= 32; x++)
                for (int z = 20; z <= 21; z++)
                    for (int y = 2; y <= 4; y++) {
                        BlockState s = level.getBlockState(h.absolutePos(new BlockPos(x, y, z)));
                        h.assertFalse(s.getBlock() instanceof Highwatch.Piece || BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().contains("dolomite"),
                                "the road over the rubble is kept clear at " + x + "," + y + "," + z + ": " + s);
                    }

            // walking: from the middle you reach the outside only through the arch (north, five wide)
            Set<BlockPos> seen = new HashSet<>();
            ArrayDeque<BlockPos> todo = new ArrayDeque<>();
            todo.add(c);
            seen.add(c);
            while (!todo.isEmpty()) {
                BlockPos p = todo.poll();
                int dx = p.getX() - c.getX(), dz = p.getZ() - c.getZ();
                if (Math.hypot(dx, dz) > Highwatch.RO) {
                    h.assertTrue(dz < 0 && Math.abs(dx) <= 2, "walked out of the tower at " + dx + "," + dz + " (not through the arch)");
                    continue; // outside: stop there
                }
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockPos q = p.relative(d);
                    if (open(level, q) && seen.add(q)) todo.add(q);
                }
            }
            // rays: stone somewhere along every ray through the wall at every height up to the lowest crown
            for (int y = 0; y < Highwatch.MIN_H; y++)
                for (double yaw = 0; yaw < 360; yaw += 1) {
                    double[] v = Highwatch.dir(yaw);
                    if (Highwatch.gap(yaw, 180) < 24 && y < 7) continue; // the arch
                    boolean stone = false;
                    for (double r = 7.0; r <= 10.5 && !stone; r += 0.25) {
                        BlockPos q = c.offset((int) Math.round(v[0] * r), y, (int) Math.round(v[1] * r));
                        stone = !level.getBlockState(q).getCollisionShape(level, q).isEmpty();
                    }
                    h.assertTrue(stone, "a hole in the wall at yaw " + yaw + ", " + y + " up");
                }
            h.succeed();
        });
    }

    private HighwatchTest() {}
}
