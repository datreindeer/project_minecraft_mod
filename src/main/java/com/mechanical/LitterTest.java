package com.mechanical;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Game test for {@link StoneAgeEvents#noLitterInNewLand}: plants that fall by themselves drop nothing in new land, all else drops as usual. */
@EventBusSubscriber(modid = MODID)
public final class LitterTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Identifier ID = Identifier.fromNamespaceAndPath(MODID, "litter");

    static {
        TEST_FUNCTIONS.register("litter", () -> LitterTest::test);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(ID, new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(ID, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, ID), TestArea.of(env, 20, true)));
    }

    private static void test(GameTestHelper h) {
        for (Block b : List.of(Blocks.OAK_LEAVES, Trees.WOODS.get("linden").leaves().get(), Blocks.SHORT_GRASS, Blocks.BROWN_MUSHROOM, EarthBlocks.REED.get()))
            h.assertTrue(b.defaultBlockState().getPistonPushReaction() == PushReaction.POPPED, b + " counts as something that falls by itself");
        var chunk = h.getLevel().getChunkAt(h.absolutePos(new BlockPos(2, 2, 2)));
        long was = chunk.getInhabitedTime();
        try {
            chunk.setInhabitedTime(0);
            h.assertTrue(dropped(h, Blocks.MOSS_CARPET, ItemStack.EMPTY) == 0, "moss that falls in new land is gone");
            h.assertTrue(dropped(h, Blocks.MOSS_CARPET, new ItemStack(Items.SHEARS)) == 1, "moss cut with a tool drops");
            h.assertTrue(dropped(h, Blocks.DIRT, ItemStack.EMPTY) == 1, "dirt is no litter");
            chunk.setInhabitedTime(StoneAgeEvents.NEW_LAND);
            h.assertTrue(dropped(h, Blocks.MOSS_CARPET, ItemStack.EMPTY) == 1, "moss that falls where people live drops");
        } finally {
            chunk.setInhabitedTime(was);
        }
        h.succeed();
    }

    private static int dropped(GameTestHelper h, Block block, ItemStack tool) {
        BlockPos at = h.absolutePos(new BlockPos(2, 2, 2));
        Block.dropResources(block.defaultBlockState(), h.getLevel(), at, null, null, tool);
        List<ItemEntity> items = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(1));
        items.forEach(ItemEntity::discard);
        return items.size();
    }
}
