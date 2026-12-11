package com.mechanical;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Game test: a Moonwood Log will not come down for a Bronze Axe or Bronze Saw (no break, no drop), but does for an Iron Axe. */
@EventBusSubscriber(modid = MODID)
public final class MoonwoodToolTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> TEST = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "moonwood_tools"));

    static {
        TEST_FUNCTIONS.register("moonwood_tools", () -> MoonwoodToolTest::test);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "moonwood_tools"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "moonwood_tools"),
                new FunctionGameTestInstance(TEST, TestArea.of(env, 8, true)));
    }

    private static void test(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer player = FakePlayerFactory.getMinecraft(level);
        player.setGameMode(GameType.SURVIVAL);
        Block log = Trees.WOODS.get("moonwood").log().get();
        ItemStack bronzeAxe = new ItemStack(Bronze.BRONZE_AXE.get()), ironAxe = new ItemStack(Items.IRON_AXE);
        h.assertTrue(Trees.tooHard(player, bronzeAxe), "a Bronze Axe is too weak for moonwood");
        h.assertTrue(Trees.tooHard(player, new ItemStack(Bronze.BRONZE_SAW.get())), "a Bronze Saw is too weak for moonwood");
        h.assertTrue(Trees.tooHard(player, ItemStack.EMPTY), "a bare hand is too weak for moonwood");
        h.assertFalse(Trees.tooHard(player, ironAxe), "an Iron Axe cuts moonwood");
        h.assertFalse(Trees.tooHard(player, new ItemStack(Smithing.IRON_SAW.get())), "an Iron Saw cuts moonwood");
        h.assertTrue(BuiltInRegistries.BLOCK.wrapAsHolder(log).is(net.minecraft.tags.BlockTags.NEEDS_IRON_TOOL), "moonwood_log is in needs_iron_tool");

        BlockPos pos = h.absolutePos(new BlockPos(3, 1, 3));
        level.setBlock(pos, log.defaultBlockState(), Block.UPDATE_ALL);
        player.setItemInHand(InteractionHand.MAIN_HAND, bronzeAxe);
        player.gameMode.destroyBlock(pos);
        h.assertTrue(level.getBlockState(pos).is(log), "a Bronze Axe leaves the Moonwood Log standing");
        h.assertTrue(drops(level, pos) == 0, "a Bronze Axe gets no moonwood");
        player.setItemInHand(InteractionHand.MAIN_HAND, ironAxe);
        player.gameMode.destroyBlock(pos);
        h.assertFalse(level.getBlockState(pos).is(log), "an Iron Axe cuts the Moonwood Log");
        h.assertTrue(drops(level, pos) > 0, "an Iron Axe gets moonwood");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // hewn through, moonwood now and then gives Arcane Dust (100 tries at 10 %: none is ~1 in 37 000); oak never does
        h.assertTrue(hewDust(level, pos, "oak") == 0, "hewn oak gives no Arcane Dust");
        h.assertTrue(hewDust(level, pos, "moonwood") > 0, "hewn moonwood now and then gives Arcane Dust");
        h.succeed();
    }

    private static int hewDust(ServerLevel level, BlockPos pos, String wood) {
        AABB box = new AABB(pos).inflate(2);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
        for (int i = 0; i < 100; i++) TreeChopping.hewDrops(level, pos, wood, FallenLogBlock.LAST_STAGE, new ItemStack(Items.IRON_AXE), null);
        return level.getEntitiesOfClass(ItemEntity.class, box).stream()
                .filter(e -> e.getItem().is(com.mechanical.people.MagicGoods.ARCANE_DUST.get())).mapToInt(e -> e.getItem().getCount()).sum();
    }

    private static int drops(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).stream()
                .filter(e -> BuiltInRegistries.ITEM.getKey(e.getItem().getItem()).getPath().contains("moonwood"))
                .mapToInt(e -> e.getItem().getCount()).sum();
    }
}
