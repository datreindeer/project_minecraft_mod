package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.Smithing;
import com.mechanical.TestArea;
import com.mechanical.people.MagicGoods;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Emberheart Ore gives one Emberheart, and only to a steel pickaxe ({@code emberheart_mining}); an Ember Vent draws its
 * crack, crust lip, ore and sealed lava ({@code ember_vent}); Ember Crust sets a mob alight ({@code ember_crust_burns}).
 */
@EventBusSubscriber(modid = MODID)
public final class EmberVentTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] TESTS = {"emberheart_mining", "ember_vent", "ember_crust_burns"};

    static {
        TEST_FUNCTIONS.register("emberheart_mining", () -> EmberVentTest::mining);
        TEST_FUNCTIONS.register("ember_vent", () -> EmberVentTest::vent);
        TEST_FUNCTIONS.register("ember_crust_burns", () -> EmberVentTest::burns);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "ember"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String t : TESTS)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, t), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, t)), TestArea.of(env, 100, true)));
    }

    /** Emberhearts dropped by breaking the ore at rel with this tool in a survival player's hand. */
    private static int gems(GameTestHelper h, BlockPos rel, ItemStack tool) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(rel);
        h.setBlock(rel, EmberVent.EMBERHEART_ORE.get());
        var miner = FakePlayerFactory.getMinecraft(level);
        miner.setGameMode(GameType.SURVIVAL);
        miner.setItemInHand(InteractionHand.MAIN_HAND, tool);
        miner.gameMode.destroyBlock(at);
        miner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        h.assertBlockNotPresent(EmberVent.EMBERHEART_ORE.get(), rel);
        int n = 0;
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2))) {
            if (e.getItem().is(MagicGoods.EMBERHEART.get())) n += e.getItem().getCount();
            else h.assertTrue(false, "only Emberhearts drop, got " + e.getItem());
            e.discard();
        }
        return n;
    }

    private static void mining(GameTestHelper h) {
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 16; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        var state = EmberVent.EMBERHEART_ORE.get().defaultBlockState();
        h.assertTrue(!new ItemStack(Items.IRON_PICKAXE).isCorrectToolForDrops(state) && new ItemStack(Smithing.STEEL_PICKAXE.get()).isCorrectToolForDrops(state),
                "iron is not enough, steel is");
        h.assertTrue(gems(h, new BlockPos(4, 1, 4), new ItemStack(Items.IRON_PICKAXE)) == 0, "an iron pickaxe breaks it for nothing");
        for (int i = 0; i < 4; i++) {
            int n = gems(h, new BlockPos(4 + i * 2, 1, 8), new ItemStack(Smithing.STEEL_PICKAXE.get()));
            h.assertTrue(n == 1, "a steel pickaxe gets one Emberheart, got " + n);
        }
        h.succeed();
    }

    private static void vent(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // flat desert under the whole vent: stone, sandstone, sand (length 7: the apron reaches about 15 out from x, z 8)
        for (int x = -10; x <= 26; x++)
            for (int z = -10; z <= 26; z++) {
                for (int y = -10; y <= 4; y++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                for (int y = 5; y <= 6; y++) h.setBlock(new BlockPos(x, y, z), Blocks.SANDSTONE);
                for (int y = 7; y <= 8; y++) h.setBlock(new BlockPos(x, y, z), Blocks.SAND);
                for (int y = 9; y <= 14; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
            }
        BlockPos centre = h.absolutePos(new BlockPos(8, 8, 8));
        var piece = new EmberVent.Piece(424242L, centre, 7);
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), piece.getBoundingBox(),
                ChunkPos.containing(centre), centre);
        int ore = 0, crust = 0, lava = 0, open = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-18, -16, -18), centre.offset(18, 4, 18))) {
            var s = level.getBlockState(p);
            if (s.is(EmberVent.EMBERHEART_ORE.get())) ore++;
            if (s.is(EmberVent.EMBER_CRUST.get())) crust++;
            if (p.getY() == centre.getY() && s.isAir()) open++;
            if (s.is(Blocks.LAVA)) {
                lava++;
                // the lava is sealed in: nothing it could run into on its sides or under it
                for (Direction d : new Direction[] {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN}) {
                    var n = level.getBlockState(p.relative(d));
                    h.assertTrue(n.is(Blocks.LAVA) || n.isSolid(), "lava at " + p + " could run " + d + " into " + n);
                }
            }
        }
        h.assertTrue(ore >= 3 && ore <= 24, "a few Emberheart Ores in the walls: " + ore);
        h.assertTrue(crust >= 16, "a crust lip round the opening: " + crust);
        h.assertTrue(lava >= 1, "a little lava deep down: " + lava);
        h.assertTrue(open >= 10 && open <= 70, "a crack, not a pit: " + open + " open blocks at ground level");
        h.assertTrue(level.getBlockState(centre.above(4)).isAir(), "nothing towers over the middle");
        h.succeed();
    }

    private static void burns(GameTestHelper h) {
        for (int x = 0; x <= 4; x++) for (int z = 0; z <= 4; z++) h.setBlock(new BlockPos(x, 1, z), EmberVent.EMBER_CRUST.get());
        var pig = h.spawn(EntityTypes.PIG, new BlockPos(2, 2, 2));
        h.succeedWhen(() -> h.assertTrue(pig.isOnFire(), "the pig on the crust burns"));
    }

    private EmberVentTest() {}
}
