package com.mechanical.people;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.dashboard.Landmarks;
import com.mechanical.worldgen.SpawnMonument;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * spawn_monument: the World Spawn Monument builds on flat ground with its rune star, an open 5 x 5 to land on, five orbs
 * and its landmark; it has exactly one Spawn Spirit, which takes no harm and no knockback, welcomes a right-click with the
 * talk screen, and is put back when removed.
 */
@EventBusSubscriber(modid = MODID)
public final class SpawnSpiritTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("spawn_monument", () -> SpawnSpiritTest::monument);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "spawn_monument"), new TestEnvironmentDefinition.AllOf(List.of()));
        ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "spawn_monument"));
        event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 100, true)));
    }

    private static void monument(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = -12; x <= 28; x++)
            for (int z = -12; z <= 28; z++) {
                h.setBlock(x, 0, z, Blocks.STONE);
                h.setBlock(x, 1, z, Blocks.GRASS_BLOCK);
            }
        BlockPos column = h.absolutePos(new BlockPos(8, 2, 8));
        // Highwatch, its arch south, a short tongue north-west to stay in the test area
        BlockPos c = SpawnMonument.place(level, column.getX(), column.getZ(), Direction.SOUTH, new double[] {135, 280, 18}, java.util.Set.of());
        h.runAfterDelay(5, () -> {
            h.assertTrue(level.getBlockState(c.below()).is(SpawnMonument.SIGIL.get()), "the rune star in the middle");
            h.assertTrue(level.getBlockState(c.below().offset(2, 0, -2)).is(SpawnMonument.RUNE.get()) && level.getBlockState(c.below().offset(0, 0, 2)).is(SpawnMonument.RUNE.get()), "the ring of runes");
            for (int dx = -SpawnMonument.SPAWN_RADIUS; dx <= SpawnMonument.SPAWN_RADIUS; dx++)
                for (int dz = -SpawnMonument.SPAWN_RADIUS; dz <= SpawnMonument.SPAWN_RADIUS; dz++) {
                    BlockPos p = c.offset(dx, 0, dz);
                    h.assertTrue(level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP) && level.getBlockState(p).isAir()
                            && level.getBlockState(p.above()).isAir(), "room to land at " + dx + "," + dz);
                }
            var orbs = SpawnMonument.orbsNear(level, c, 12);
            h.assertTrue(orbs.size() == 5, "five orbs: " + orbs.size());
            h.assertTrue(level.getBlockState(orbs.getFirst()).getLightEmission() == 15, "an orb burns at full light");
            h.assertTrue(Landmarks.get(level).all().contains(new Landmarks.Mark(SpawnMonument.LANDMARK, c.getX(), c.getZ())), "marked on the map");

            List<SpawnSpirit> spirits = SpawnMonument.spirits(level, c);
            h.assertTrue(spirits.size() == 1, "one spirit: " + spirits.size());
            SpawnSpirit s = spirits.getFirst();
            h.assertTrue(SpawnMonument.ensureSpirit(level, c) == null && SpawnMonument.spirits(level, c).size() == 1, "still only one");
            Player p = h.makeMockPlayer(GameType.SURVIVAL);
            float health = s.getHealth();
            h.assertFalse(s.hurtServer(level, level.damageSources().playerAttack(p), 50.0F), "a blow does nothing");
            h.assertFalse(s.hurtServer(level, level.damageSources().lava(), 50.0F), "nor lava");
            s.knockback(3.0, 1.0, 0.0, level.damageSources().playerAttack(p), 5.0F);
            h.assertTrue(s.getHealth() == health && s.getDeltaMovement().lengthSqr() < 1.0E-6, "no harm and no knockback");
            h.assertFalse(s.isPushable(), "not pushable");

            ServerPlayer talker = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "spirit-test"));
            talker.snapTo(s.getX(), s.getY(), s.getZ() + 2, 180, 0);
            h.assertTrue(s.interact(talker, InteractionHand.MAIN_HAND, s.position()).consumesAction(), "right-click is taken");
            h.assertTrue(TribeDialog.lastSpeaker(talker) == s.getId(), "the spirit's welcome opened");

            s.discard();
            SpawnSpirit back = SpawnMonument.ensureSpirit(level, c);
            h.assertTrue(back != null && back.post().equals(SpawnMonument.post(c)), "the spirit comes back to its post");
            h.succeed();
        });
    }

    private SpawnSpiritTest() {}
}
