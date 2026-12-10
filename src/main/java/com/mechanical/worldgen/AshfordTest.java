package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** ashford_chest: two players get their own rolls, a second look rolls nothing new, it all survives a save and it cannot be broken. */
@EventBusSubscriber(modid = MODID)
public final class AshfordTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("ashford_chest", () -> AshfordTest::chest);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "ashford"), new TestEnvironmentDefinition.AllOf(List.of()));
        ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "ashford_chest"));
        event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 40, true)));
    }

    private static void chest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos rel = new BlockPos(8, 1, 8), at = h.absolutePos(rel);
        h.setBlock(rel, Ashford.ASHFORD_CHEST.get());
        AshfordChest.Entity chest = (AshfordChest.Entity) level.getBlockEntity(at);
        ServerPlayer a = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "ashford-a"));
        ServerPlayer b = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "ashford-b"));

        h.assertFalse(chest.opened(a.getUUID()), "nobody has looked in yet");
        SimpleContainer forA = chest.contents(a);
        h.assertFalse(forA.isEmpty(), "the first look rolls loot from chests/ashford");
        SimpleContainer forB = chest.contents(b);
        h.assertTrue(forB != forA && !forB.isEmpty(), "the second player finds their own full chest");

        forA.clearContent(); // A takes everything
        h.assertTrue(chest.contents(a) == forA && forA.isEmpty(), "a second look by the same player rolls nothing new");
        h.assertFalse(forB.isEmpty(), "what A took is gone only from A's share");

        int bCount = forB.getItems().stream().mapToInt(s -> s.getCount()).sum();
        BlockEntity copy = BlockEntity.loadStatic(at, level.getBlockState(at), chest.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        h.assertTrue(copy instanceof AshfordChest.Entity saved && saved.opened(a.getUUID()) && saved.opened(b.getUUID()), "who has looked in is saved");
        AshfordChest.Entity c = (AshfordChest.Entity) copy;
        c.setLevel(level);
        h.assertTrue(c.contents(a).isEmpty(), "A's emptied share stays empty after a save");
        h.assertTrue(c.contents(b).getItems().stream().mapToInt(s -> s.getCount()).sum() == bCount, "B's share is saved as it was");

        h.assertTrue(level.getBlockState(at).getDestroySpeed(level, at) < 0, "it cannot be broken in survival, so nothing dupes");
        h.succeed();
    }

    private AshfordTest() {}
}
