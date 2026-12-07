package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.people.Eldrin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** eldrin_house: the house builds in the middle of a chunk with its one Eldrin, and no monster appears inside its ward. */
@EventBusSubscriber(modid = MODID)
public final class EldrinTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("eldrin_house", () -> EldrinTest::house);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "eldrin"), new TestEnvironmentDefinition.AllOf(List.of()));
        ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "eldrin_house"));
        event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 100, true)));
    }

    private static void house(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(8, 1, 8));
        BlockPos c = EldrinHouse.establish(level, at.getX(), at.getZ());
        h.runAfterDelay(40, () -> {
            h.assertTrue((c.getX() & 15) == 8 && (c.getZ() & 15) == 8, "the house stands in the middle of its chunk");
            h.assertTrue(level.getEntitiesOfClass(Eldrin.class, new AABB(c).inflate(8)).size() == 1, "one Eldrin at home");
            h.assertTrue(level.getBlockState(c.offset(0, 0, 3)).is(Blocks.DARK_OAK_DOOR), "the door stands");
            var zombie = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            zombie.snapTo(c.getX() + 8.5, c.getY(), c.getZ() + 8.5, 0, 0);
            h.assertFalse(level.addFreshEntity(zombie), "no monster appears inside the ward");
            h.assertTrue(SpawnGround.guarded(level, c.offset(5, 0, 4)), "the house's blocks are guarded");
            dump(level, c);
            EldrinHouse.forget(level); // the ward must not spill into other tests
            h.succeed();
        });
    }

    /** The block list lands in the game directory, for a look at the shape without a client. */
    private static void dump(ServerLevel level, BlockPos c) {
        StringBuilder out = new StringBuilder();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-10, -1, -8), c.offset(11, 21, 10))) {
            var s = level.getBlockState(p);
            if (!s.isAir()) out.append(p.getX() - c.getX()).append(' ').append(p.getY() - c.getY()).append(' ').append(p.getZ() - c.getZ()).append(' ').append(s).append('\n');
        }
        try {
            java.nio.file.Files.writeString(java.nio.file.Path.of("eldrin_dump.txt"), out);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
