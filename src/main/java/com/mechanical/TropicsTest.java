package com.mechanical;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The fruit plants with their own shapes ({@link Tropics}): banana, coconut palm and papaya grow whole from their sapling's
 * feature, give fruit from a ripe crown (also by clicking the trunk under it) and come down whole when the foot is broken;
 * ground plants give their fruit and drop their planting item.
 */
@EventBusSubscriber(modid = MODID)
public final class TropicsTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> TEST = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "tropics"));

    static {
        TEST_FUNCTIONS.register("tropics", () -> TropicsTest::test);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "tropics"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "tropics"), new FunctionGameTestInstance(TEST, TestArea.of(env, 200, true)));
    }

    private static void test(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int x = 3;
        for (Tropics.Plant plant : Tropics.PLANTS) {
            String name = plant.herb().name();
            BlockPos foot = new BlockPos(x, 1, 8);
            x += 6;
            h.setBlock(foot.below(), Blocks.GRASS_BLOCK);
            h.setBlock(foot, Blocks.AIR);
            h.assertTrue(Tropics.grow(level, h.absolutePos(foot), level.getRandom(), plant, Tropics.Crown.RIPE), name + " grows");
            BlockPos crown = null;
            for (BlockPos p : BlockPos.betweenClosed(foot.offset(-2, 0, -2), foot.offset(2, 12, 2)))
                if (h.getBlockState(p).is(plant.crown().get())) crown = p.immutable();
            h.assertTrue(crown != null && h.getBlockState(foot).is(plant.trunk().get()), name + " has a trunk and a crown");
            for (BlockPos p : BlockPos.betweenClosed(foot.offset(-2, 0, -2), foot.offset(2, 12, 2))) {
                BlockState s = h.getBlockState(p);
                if (s.getBlock() instanceof Tropics.Trunk || s.getBlock() instanceof Tropics.Crown || s.getBlock() instanceof Tropics.Frond)
                    h.assertTrue(s.canSurvive(level, h.absolutePos(p)), name + " holds together at " + p + ": " + s);
            }
            if (plant.frond() != null) h.assertTrue(h.getBlockState(crown.relative(Direction.EAST)).is(plant.frond().get()), name + " has its fronds");

            Tropics.Crown block = plant.crown().get();
            List<ItemStack> drops = Block.getDrops(h.getBlockState(crown), level, h.absolutePos(crown), null);
            h.assertTrue(drops.stream().anyMatch(s -> s.is(plant.herb().fruit().get())) && drops.stream().anyMatch(s -> s.is(plant.sapling().get().asItem())),
                    name + " crown drops fruit and a new plant: " + drops);
            ItemStack picked = block.pick(level, h.absolutePos(crown), h.getBlockState(crown));
            h.assertTrue(picked.is(plant.herb().fruit().get()) && h.getBlockState(crown).getValue(Tropics.Crown.AGE) == 0, name + " picked: " + picked);
            h.assertTrue(block.pick(level, h.absolutePos(crown), h.getBlockState(crown)).isEmpty(), name + " has nothing left");

            // the sapling's own feature (what bone meal and random ticks call), only where it is warm
            BlockPos sap = foot.offset(0, 0, 8);
            h.setBlock(sap.below(), Blocks.GRASS_BLOCK);
            SaplingBlock sapling = plant.sapling().get();
            h.setBlock(sap, sapling.defaultBlockState().setValue(SaplingBlock.STAGE, 1));
            sapling.advanceTree(level, h.absolutePos(sap), h.getBlockState(sap), level.getRandom());
            boolean grew = h.getBlockState(sap).is(plant.trunk().get());
            h.assertTrue(grew == Tropics.warm(level, h.absolutePos(sap)), name + " sapling grew: " + grew);
        }
        // breaking the foot brings the whole coconut palm down, past the bend
        BlockPos palm = new BlockPos(9, 1, 8);
        level.destroyBlock(h.absolutePos(palm), false);
        h.runAfterDelay(60, () -> {
            for (BlockPos p : BlockPos.betweenClosed(palm.offset(-2, 0, -2), palm.offset(2, 12, 2))) {
                Block b = h.getBlockState(p).getBlock();
                h.assertTrue(!(b instanceof Tropics.Trunk || b instanceof Tropics.Crown || b instanceof Tropics.Frond), "palm left standing at " + p);
            }
            for (Tropics.GroundFruit plant : List.of(Tropics.PINEAPPLE_PLANT.get(), Tropics.DRAGON_FRUIT_CACTUS.get(), Tropics.PHYSALIS_BUSH.get())) {
                BlockPos at = new BlockPos(2, 1, 2);
                h.setBlock(at.below(), Blocks.SAND);
                h.setBlock(at, plant.defaultBlockState().setValue(WildBerryBushBlock.AGE, WildBerryBushBlock.RIPE));
                h.assertTrue(h.getBlockState(at).canSurvive(level, h.absolutePos(at)), plant + " stands on sand");
                List<ItemStack> drops = Block.getDrops(h.getBlockState(at), level, h.absolutePos(at), null);
                h.assertTrue(drops.size() == 2 && drops.stream().anyMatch(s -> s.is(plant.asItem())), plant + " drops itself and fruit: " + drops);
                ItemStack picked = plant.pick(level, h.absolutePos(at), h.getBlockState(at));
                h.assertTrue(!picked.isEmpty() && h.getBlockState(at).getValue(WildBerryBushBlock.AGE) < WildBerryBushBlock.RIPE, plant + " picked: " + picked);
            }
            for (GrapeVineBlock vine : List.of(Tropics.KIWI_VINE.get(), Tropics.PASSION_FRUIT_VINE.get())) {
                BlockPos at = new BlockPos(13, 2, 2);
                h.setBlock(at.north(), Blocks.STONE);
                h.setBlock(at, vine.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.NORTH, true)
                        .setValue(GrapeVineBlock.AGE, GrapeVineBlock.RIPE));
                ItemStack picked = vine.pick(level, h.absolutePos(at), h.getBlockState(at));
                h.assertTrue(picked.is(vine == Tropics.KIWI_VINE.get() ? Tropics.KIWI.get() : Tropics.PASSION_FRUIT.get()), vine + " gives " + picked);
            }
            h.succeed();
        });
    }

    private TropicsTest() {}
}
