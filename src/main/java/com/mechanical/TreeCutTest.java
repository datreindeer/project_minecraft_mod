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
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Game test for {@link TreeCutBlock}: sawing and chopping through a 1x1 and a 2x2 tree takes work in proportion to the
 * cross-section and fells it; the cut goes through the near blocks first; the logs come back when it is mined, broken,
 * left alone or when another feller brings the tree down; builds are left alone.
 */
@EventBusSubscriber(modid = MODID)
public final class TreeCutTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Identifier ID = Identifier.fromNamespaceAndPath(MODID, "tree_cut");

    static {
        TEST_FUNCTIONS.register("tree_cut", () -> TreeCutTest::test);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(ID, new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(ID, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, ID),
                TestArea.of(env, TreeCutBlock.IDLE_TICKS + 200, true)));
    }

    /** A natural tree: a {@code width} x {@code width} trunk 5 high from {@code foot} towards +x and +z, leaves on top. */
    private static void tree(GameTestHelper h, BlockPos foot, int width, Block log, Block leaves) {
        for (int x = 0; x < width; x++) for (int z = 0; z < width; z++) {
            for (int y = 0; y < 5; y++) h.setBlock(foot.offset(x, y, z), log);
            h.setBlock(foot.offset(x, 5, z), leaves.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1).setValue(LeavesBlock.PERSISTENT, false));
        }
        BlockState side = leaves.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1).setValue(LeavesBlock.PERSISTENT, false);
        for (BlockPos p : List.of(foot.offset(-1, 4, 0), foot.offset(0, 4, -1), foot.offset(-1, 3, 0))) h.setBlock(p, side);
    }

    /** A survival player standing south of {@code at}. */
    private static Player southOf(GameTestHelper h, BlockPos at) {
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        Vec3 p = h.absoluteVec(new Vec3(at.getX() + 0.5, at.getY(), at.getZ() + 2.5));
        player.setPos(p.x, p.y, p.z);
        return player;
    }

    /** Strokes it takes to fell the tree at {@code at}. */
    private static int strokes(GameTestHelper h, BlockPos at, int perBlock, boolean notch, Item item) {
        Player player = southOf(h, at);
        ItemStack tool = new ItemStack(item.item);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        int[] worn = new int[1];
        for (int n = 1; n <= 200; n++)
            if (TreeCutBlock.work(h.getLevel(), player, h.absolutePos(at), perBlock, notch, tool, w -> worn[0] += w)) {
                h.assertTrue(worn[0] >= 5, "the tool wears one per log (" + worn[0] + ")");
                return n;
            }
        return -1;
    }

    private record Item(net.minecraft.world.level.ItemLike item) {}

    private static TreeCutBlockEntity cut(GameTestHelper h, BlockPos at) {
        h.assertTrue(h.getLevel().getBlockEntity(h.absolutePos(at)) instanceof TreeCutBlockEntity, "a cut at " + at);
        return (TreeCutBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(at));
    }

    private static void is(GameTestHelper h, BlockPos at, Block block, String what) {
        h.assertTrue(h.getBlockState(at).is(block), what + " (" + h.getBlockState(at) + " at " + at + ")");
    }

    private static void test(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 16; z++) {
            h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            for (int y = 1; y <= 8; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        }
        Item saw = new Item(Bronze.BRONZE_SAW.get()), axe = new Item(Mechanical.FLINT_AXE.get());
        int chops = TreeCutBlock.axeChops(new ItemStack(Mechanical.FLINT_AXE.get()));

        // 1x1 and 2x2, saw and axe: four times the work for four times the wood
        for (int i = 0; i < 2; i++) {
            boolean notch = i == 1;
            int per = notch ? chops : TreeCutBlock.SAW_STROKES;
            BlockPos thin = new BlockPos(2, 1, 3 + i * 8), thick = new BlockPos(9, 1, 3 + i * 8);
            tree(h, thin, 1, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
            tree(h, thick, 2, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_LEAVES);
            int one = strokes(h, thin, per, notch, notch ? axe : saw), four = strokes(h, thick.south(), per, notch, notch ? axe : saw);
            h.assertTrue(one == per && four == per * 4, "strokes grow with the cross-section: " + one + " and " + four + " for " + per + " a block");
            h.assertTrue(!h.getBlockState(thin.above(2)).is(BlockTags.LOGS) && !h.getBlockState(thick.above(2)).is(BlockTags.LOGS), "both trees fell");
            level.getEntitiesOfClass(FallingTreeEntity.class, new AABB(h.absolutePos(thin)).inflate(20)).forEach(e -> e.discard());
        }

        // the 2x2's near blocks (south, the player's side) are cut first; the far ones open once the cut reaches them
        BlockPos foot = new BlockPos(9, 1, 3);
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 8; z++) for (int y = 1; y <= 8; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        tree(h, foot, 2, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_LEAVES);
        Player player = southOf(h, foot.south());
        ItemStack held = new ItemStack(Bronze.BRONZE_SAW.get());
        for (int n = 0; n < 8; n++) TreeCutBlock.work(level, player, h.absolutePos(foot.south()), TreeCutBlock.SAW_STROKES, false, held, w -> {});
        h.assertTrue(cut(h, foot.south()).side() == Direction.SOUTH && cut(h, foot).cells().size() == 4, "one cut through all four, from the south");
        h.assertTrue(cut(h, foot.south().east()).depth(1) > 0.4F && cut(h, foot).depth(1) == 0, "a quarter through: only the near blocks are cut into");
        for (int n = 0; n < 16; n++) TreeCutBlock.work(level, player, h.absolutePos(foot), TreeCutBlock.SAW_STROKES, false, held, w -> {});
        h.assertTrue(cut(h, foot.south()).depth(1) == 1 && cut(h, foot).depth(1) > 0.4F, "three quarters: the near blocks are through, the far ones cut into");

        // it is still a log and still the same tree, and survives being saved
        h.assertTrue(h.getBlockState(foot).is(BlockTags.LOGS), "a cut block counts as a log");
        TreeCutBlockEntity before = cut(h, foot);
        BlockEntity loaded = BlockEntity.loadStatic(before.getBlockPos(), before.getBlockState(), before.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        h.assertTrue(loaded instanceof TreeCutBlockEntity c && c.original().is(Blocks.DARK_OAK_LOG) && c.cells().equals(before.cells())
                && c.progress() == before.progress() && c.side() == before.side() && c.depth(1) == before.depth(1), "the cut is saved and loaded");
        // an animal or NPC only looking at the tree leaves the cut as it is; felling it closes the cut
        TreeFelling.Tree tree = TreeFelling.find(level, h.absolutePos(foot));
        h.assertTrue(tree != null && tree.logs().size() == 20, "the whole tree is found (" + tree + ")");
        for (BlockPos p : List.of(foot, foot.east(), foot.south(), foot.south().east())) is(h, p, TreeCutBlock.BLOCK.get(), "looking leaves the cut");
        h.assertTrue(cut(h, foot.south()).depth(1) == 1, "and its progress");
        FallingTreeEntity felled = TreeFelling.fell(level, h.absolutePos(foot), tree, Direction.NORTH, null, ItemStack.EMPTY);
        for (BlockPos p : List.of(foot, foot.east(), foot.south(), foot.south().east()))
            h.assertTrue(!h.getBlockState(p).is(TreeCutBlock.BLOCK.get()), "no cut left behind at " + p);
        felled.discard();

        // the real clicks: right-click with an axe starts a cut; the left button sneaking closes it again, to mine the log
        BlockPos oak = new BlockPos(3, 1, 3);
        tree(h, oak, 1, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
        BlockPos at = h.absolutePos(oak);
        Player chopper = southOf(h, oak);
        chopper.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Mechanical.FLINT_AXE.get()));
        var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.SOUTH, at, false);
        var click = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(chopper, InteractionHand.MAIN_HAND, at, hit));
        h.assertTrue(click.isCanceled(), "the click is the cut's");
        is(h, oak, TreeCutBlock.BLOCK.get(), "a chop opens a cut");
        chopper.setShiftKeyDown(true);
        var left = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.LeftClickBlock(chopper, at, Direction.SOUTH, PlayerInteractEvent.LeftClickBlock.Action.START));
        h.assertTrue(!left.isCanceled(), "sneaking mines");
        is(h, oak, Blocks.OAK_LOG, "and the log is back");
        var sneak = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(chopper, InteractionHand.MAIN_HAND, at, hit));
        h.assertTrue(!sneak.isCanceled(), "sneaking, the right click is vanilla's too");
        chopper.setShiftKeyDown(false);

        // which is looked at, a standing trunk or a lying log: the nearer (how a held saw is posed)
        chopper.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(at));
        h.assertTrue(TreeCutBlock.facingTrunk(chopper), "looking at the standing trunk");
        FelledLogEntity between = FelledLogEntity.spawnStraight(level, Vec3.atBottomCenterOf(at).add(-1, 0, 1.2), -90, 3, Blocks.BIRCH_LOG.defaultBlockState());
        chopper.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, between.position().add(0, 0.8, 0));
        h.assertTrue(chopper.pick(5.0, 1.0F, false) instanceof BlockHitResult behind && behind.getBlockPos().getZ() == at.getZ(),
                "the trunk is right behind the lying log in the view");
        h.assertTrue(!TreeCutBlock.facingTrunk(chopper), "a lying log in front of a trunk is what is sawn");
        between.discard();
        h.assertTrue(TreeCutBlock.facingTrunk(chopper), "and with it gone, the trunk");

        // a build (no natural leaves) is left alone
        BlockPos post = new BlockPos(14, 1, 14);
        h.setBlock(post, Blocks.OAK_LOG);
        h.assertTrue(!TreeCutBlock.canCut(chopper, h.absolutePos(post)), "a log in a build can't be cut like a tree");

        // one block of a 2x2 cut broken: it drops its log, and the rest of the cut closes
        BlockPos broken = new BlockPos(3, 1, 11);
        tree(h, broken, 2, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_LEAVES);
        TreeCutBlock.work(level, southOf(h, broken.south()), h.absolutePos(broken), TreeCutBlock.SAW_STROKES, false, held, w -> {});
        level.destroyBlock(h.absolutePos(broken), true);
        h.assertTrue(!level.getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(broken)).inflate(3),
                e -> e.getItem().is(Blocks.DARK_OAK_LOG.asItem())).isEmpty(), "a broken cut block drops the log it was");

        // and one left alone
        BlockPos idle = new BlockPos(11, 1, 11);
        tree(h, idle, 1, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
        TreeCutBlock.work(level, southOf(h, idle), h.absolutePos(idle), TreeCutBlock.SAW_STROKES, false, held, w -> {});

        h.runAfterDelay(50, () -> {
            for (BlockPos p : List.of(broken.east(), broken.south(), broken.south().east())) is(h, p, Blocks.DARK_OAK_LOG, "the rest of a broken cut closes");
            is(h, idle, TreeCutBlock.BLOCK.get(), "a fresh cut stays open a while");
        });
        h.runAfterDelay(TreeCutBlock.IDLE_TICKS + 50, () -> {
            BlockState state = h.getBlockState(idle);
            h.assertTrue(state.is(Blocks.OAK_LOG), "an abandoned cut closes (" + state + ")");
            h.succeed();
        });
    }

    private TreeCutTest() {}
}
