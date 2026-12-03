package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.BronzeTools;
import com.mechanical.TestArea;
import com.mechanical.people.MagicGoods;
import com.mechanical.worldgen.DawnheartStone.Phase;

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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The Dawn Stones stand on a summit without floating ({@code dawn_stones}); the Dawnheart Stone gives a Dawnstone only at dawn and then rests three dawns ({@code dawnheart_harvest}). */
@EventBusSubscriber(modid = MODID)
public final class DawnStonesTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] TESTS = {"dawn_stones", "dawnheart_harvest"};

    static {
        TEST_FUNCTIONS.register("dawn_stones", () -> DawnStonesTest::ring);
        TEST_FUNCTIONS.register("dawnheart_harvest", () -> DawnStonesTest::harvest);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "dawn"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String t : TESTS)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, t), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, t)), TestArea.of(env, 100, true)));
    }

    private static void ring(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // a rounded summit of stone, top at y 6 over x, z 8, falling a block every 4 out
        for (int x = -8; x <= 24; x++)
            for (int z = -8; z <= 24; z++) {
                int top = 6 - (int) (Math.sqrt((x - 8) * (x - 8) + (z - 8) * (z - 8)) / 4);
                for (int y = 0; y <= 18; y++) h.setBlock(new BlockPos(x, y, z), y <= top ? Blocks.STONE : Blocks.AIR);
            }
        BlockPos centre = h.absolutePos(new BlockPos(8, 6, 8));
        var piece = new DawnStones.Piece(4242L, centre, 6);
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), piece.getBoundingBox(),
                ChunkPos.containing(centre), centre);
        boolean heart = false;
        for (int y = -2; y <= 4; y++) heart |= level.getBlockState(centre.above(y)).is(DawnheartStone.BLOCK.get())
                && DawnStones.Ring.mine(level.getBlockState(centre.above(y - 1)));
        h.assertTrue(heart, "the Dawnheart Stone tops the centre stone");
        int megalith = 0, carved = 0;
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-16, -6, -16), centre.offset(16, 10, 16))) {
            var s = level.getBlockState(p);
            if (!DawnStones.Ring.mine(s)) continue;
            if (s.is(DawnStones.SUN_CARVED.get())) carved++;
            megalith++;
            // nothing floats: under every stone block is ground or more stone, or it hangs off a stone beside it (a leaning top)
            boolean held = level.getBlockState(p.below()).isSolid() || DawnStones.Ring.mine(level.getBlockState(p.below()));
            for (Direction d : Direction.Plane.HORIZONTAL) held |= DawnStones.Ring.mine(level.getBlockState(p.relative(d)));
            h.assertTrue(held, "a stone block floating at " + h.relativePos(p.immutable()));
        }
        h.assertTrue(megalith >= 50 && megalith <= 260, "a ring of two-wide megaliths: " + megalith);
        h.assertTrue(carved >= 2, "some carry a carved sun: " + carved);
        // open to the east, where the sun comes up: no stone right in the gap
        for (int dx = 4; dx <= 8; dx++)
            for (int y = 0; y <= 5; y++)
                h.assertTrue(!DawnStones.Ring.mine(level.getBlockState(centre.offset(dx, y - 2, 0))), "the east gap is open");
        h.succeed();
    }

    private static int dawnstones(GameTestHelper h, BlockPos at) {
        int n = 0;
        for (ItemEntity e : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(3))) {
            if (e.getItem().is(MagicGoods.DAWNSTONE.get())) n += e.getItem().getCount();
            e.discard();
        }
        return n;
    }

    private static void harvest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 16; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        BlockPos rel = new BlockPos(8, 1, 8), at = h.absolutePos(rel);
        h.setBlock(rel, DawnheartStone.BLOCK.get());
        var stone = (DawnheartStone.Entity) level.getBlockEntity(at);
        h.assertTrue(stone != null, "the stone keeps its dawn");
        var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
        var player = FakePlayerFactory.getMinecraft(level);
        player.setGameMode(GameType.SURVIVAL);
        ItemStack chisel = new ItemStack(BronzeTools.BRONZE_CHISEL.get());
        long day = 100L * 24000;
        h.assertTrue(DawnheartStone.isDawn(day + 23000) && DawnheartStone.isDawn(day + 999) && !DawnheartStone.isDawn(day + 1000)
                && !DawnheartStone.isDawn(day + 22999), "dawn is 05:00-07:00");

        player.setItemInHand(InteractionHand.MAIN_HAND, chisel);
        h.assertTrue(stone.chip(level, player, InteractionHand.MAIN_HAND, hit, day + 6000).endsWith("dormant"), "at noon it sleeps");
        h.assertTrue(level.getBlockState(at).getValue(DawnheartStone.PHASE) == Phase.DORMANT && dawnstones(h, at) == 0, "nothing at noon");

        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        h.assertTrue(stone.chip(level, player, InteractionHand.MAIN_HAND, hit, day + 23500).endsWith("chisel"), "a bare hand frees nothing");
        h.assertTrue(level.getBlockState(at).getValue(DawnheartStone.PHASE) == Phase.LIT, "it glows at dawn");
        h.assertTrue(level.getBlockState(at).getLightEmission(level, at) >= 12, "and gives light");
        h.assertTrue(dawnstones(h, at) == 0, "nothing for a bare hand");

        player.setItemInHand(InteractionHand.MAIN_HAND, chisel);
        h.assertTrue(stone.chip(level, player, InteractionHand.MAIN_HAND, hit, day + 23500).endsWith("chipped"), "the chisel frees one");
        h.assertTrue(dawnstones(h, at) == 1, "one Dawnstone");
        h.assertTrue(player.getMainHandItem().getDamageValue() == 1, "the chisel loses 1 durability");
        h.assertTrue(level.getBlockState(at).getValue(DawnheartStone.PHASE) == Phase.SPENT, "spent after");
        // the next two dawns it is still spent; the third it glows again
        for (int d = 0; d <= 2; d++) {
            h.assertTrue(stone.chip(level, player, InteractionHand.MAIN_HAND, hit, day + d * 24000L + 23800).endsWith("spent"), "spent at dawn +" + d);
            h.assertTrue(dawnstones(h, at) == 0, "nothing while spent");
        }
        stone.update(day + 3 * 24000L + 12000);
        h.assertTrue(level.getBlockState(at).getValue(DawnheartStone.PHASE) == Phase.SPENT, "not yet in the night before");
        stone.update(day + 3 * 24000L + 23200);
        h.assertTrue(level.getBlockState(at).getValue(DawnheartStone.PHASE) == Phase.LIT, "lit again on the third dawn");
        h.assertTrue(stone.chip(level, player, InteractionHand.MAIN_HAND, hit, day + 3 * 24000L + 23200).endsWith("chipped") && dawnstones(h, at) == 1,
                "a second Dawnstone");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        // breaking it is no shortcut: unbreakable, and it drops nothing
        var state = level.getBlockState(at);
        h.assertTrue(state.getDestroySpeed(level, at) < 0, "unbreakable");
        h.assertTrue(Block.getDrops(state, level, at, stone, player, new ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE)).isEmpty(), "drops nothing");
        h.succeed();
    }

    private DawnStonesTest() {}
}
