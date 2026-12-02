package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.Smithing;
import com.mechanical.TestArea;
import com.mechanical.people.MagicGoods;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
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

/** The Meteorite only gives Starfall Shards to a steel pickaxe ({@code meteorite_mining}); a Meteor Crater draws its bowl, rim and fallen star ({@code meteor_crater}). */
@EventBusSubscriber(modid = MODID)
public final class MeteorCraterTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] TESTS = {"meteorite_mining", "meteor_crater"};

    static {
        TEST_FUNCTIONS.register("meteorite_mining", () -> MeteorCraterTest::mining);
        TEST_FUNCTIONS.register("meteor_crater", () -> MeteorCraterTest::crater);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "meteor"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String t : TESTS)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, t), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, t)), TestArea.of(env, 100, true)));
    }

    /** Shards dropped by breaking a Meteorite at rel with this tool in a survival player's hand. */
    private static int shards(GameTestHelper h, BlockPos rel, ItemStack tool) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(rel);
        h.setBlock(rel, MeteorCrater.METEORITE.get());
        var miner = FakePlayerFactory.getMinecraft(level);
        miner.setGameMode(GameType.SURVIVAL);
        miner.setItemInHand(InteractionHand.MAIN_HAND, tool);
        miner.gameMode.destroyBlock(at);
        miner.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        h.assertBlockNotPresent(MeteorCrater.METEORITE.get(), rel);
        int n = 0;
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2))) {
            if (e.getItem().is(MagicGoods.STARFALL_SHARD.get())) n += e.getItem().getCount();
            else h.assertTrue(false, "only shards drop, got " + e.getItem());
            e.discard();
        }
        return n;
    }

    private static void mining(GameTestHelper h) {
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 16; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        var state = MeteorCrater.METEORITE.get().defaultBlockState();
        h.assertTrue(!new ItemStack(Items.IRON_PICKAXE).isCorrectToolForDrops(state) && new ItemStack(Smithing.STEEL_PICKAXE.get()).isCorrectToolForDrops(state),
                "iron is not enough, steel is");
        h.assertTrue(shards(h, new BlockPos(4, 1, 4), new ItemStack(Items.IRON_PICKAXE)) == 0, "an iron pickaxe breaks it for nothing");
        h.assertTrue(shards(h, new BlockPos(6, 1, 4), new ItemStack(Items.IRON_PICKAXE)) == 0, "still nothing");
        int total = 0;
        for (int i = 0; i < 6; i++) {
            int n = shards(h, new BlockPos(4 + i, 1, 8), new ItemStack(Smithing.STEEL_PICKAXE.get()));
            h.assertTrue(n >= 1 && n <= 3, "a steel pickaxe gets 1-3 shards, got " + n);
            total += n;
        }
        h.assertTrue(total >= 6, "shards from six blocks: " + total);
        h.succeed();
    }

    private static void crater(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // a flat meadow under the whole crater (radius 7: rays reach about 23 out from x, z 8)
        for (int x = -15; x <= 31; x++)
            for (int z = -15; z <= 31; z++) {
                for (int y = -6; y <= -1; y++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                h.setBlock(new BlockPos(x, 0, z), Blocks.DIRT);
                h.setBlock(new BlockPos(x, 1, z), Blocks.GRASS_BLOCK);
                for (int y = 2; y <= 10; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
            }
        BlockPos centre = h.absolutePos(new BlockPos(8, 1, 8));
        var piece = new MeteorCrater.Piece(12345L, centre, 7);
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), piece.getBoundingBox(),
                ChunkPos.containing(centre), centre);
        int meteorite = 0, impactite = 0, raised = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-23, -8, -23), centre.offset(23, 8, 23))) {
            var s = level.getBlockState(p);
            if (s.is(MeteorCrater.METEORITE.get())) meteorite++;
            if (s.is(MeteorCrater.IMPACTITE.get())) impactite++;
            if (p.getY() == centre.getY() + 2 && !s.isAir() && s.isSolid()) raised++;
        }
        h.assertTrue(meteorite >= 6 && meteorite <= 20, "a half-buried meteorite of a few blocks: " + meteorite);
        h.assertTrue(impactite >= 20, "fused glass on the floor and the rim: " + impactite);
        h.assertTrue(raised >= 20, "a raised rim: " + raised);
        // the bowl: the ground halfway out from the middle lies well under the old meadow
        BlockPos half = centre.offset(3, 0, 0);
        h.assertTrue(level.getBlockState(half).isAir() && level.getBlockState(half.above()).isAir(), "the bowl is dug out");
        h.assertTrue(level.getBlockState(centre.offset(0, 6, 0)).isAir(), "nothing towers over the middle");
        h.succeed();
    }

    private MeteorCraterTest() {}
}
