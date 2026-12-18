package com.mechanical;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * What felling must never do and must still do: builds are no trees and a falling tree leaves them and hand-placed leaves
 * alone; every tree the game grows is still found whole; a neighbour stays when one of two close trees is felled; a branch
 * is no trunk and no stump hangs in the air; a fall survives being saved; and woodcutters replant with a cut open.
 */
@EventBusSubscriber(modid = MODID)
public final class TreeSafetyTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new LinkedHashMap<>();

    static {
        TESTS.put("tree_safety_builds", TreeSafetyTest::builds);
        TESTS.put("tree_safety_bystanders", TreeSafetyTest::bystanders);
        TESTS.put("tree_safety_features", TreeSafetyTest::features);
        TESTS.put("tree_safety_neighbours", TreeSafetyTest::neighbours);
        TESTS.put("tree_safety_branches", TreeSafetyTest::branches);
        TESTS.put("tree_safety_save", TreeSafetyTest::saved);
        TESTS.put("tree_safety_replant", TreeSafetyTest::replant);
        TESTS.put("tree_safety_date_palm", TreeSafetyTest::datePalm);
        TESTS.forEach((name, test) -> TEST_FUNCTIONS.register(name, () -> test));
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "tree_safety"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String name : TESTS.keySet()) {
            Identifier id = Identifier.fromNamespaceAndPath(MODID, name);
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), TestArea.of(env, 300, true)));
        }
    }

    private static final int LOW = -14, HIGH = 30, TOP = 44;

    /** Grass floor from LOW to HIGH, nothing on it. */
    private static void clear(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = LOW; x <= HIGH; x++)
            for (int z = LOW; z <= HIGH; z++)
                for (int y = TOP; y >= 0; y--) {
                    BlockPos p = h.absolutePos(new BlockPos(x, y, z));
                    BlockState want = (y == 0 ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState();
                    if (level.getBlockState(p) != want) level.setBlock(p, want, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
        level.getEntities((net.minecraft.world.entity.Entity) null, area(h), e -> !(e instanceof Player)).forEach(e -> e.discard());
    }

    private static AABB area(GameTestHelper h) {
        return new AABB(h.absolutePos(new BlockPos(8, 10, 8))).inflate(30, 40, 30);
    }

    private static boolean grow(GameTestHelper h, String id, BlockPos at, long seed) {
        var feature = h.getLevel().registryAccess().lookupOrThrow(Registries.FEATURE).getValue(Identifier.parse(id));
        h.assertTrue(feature != null, "no feature " + id);
        return feature.place(h.getLevel(), h.getLevel().getChunkSource().getGenerator(), RandomSource.create(seed), h.absolutePos(at));
    }

    private static Set<BlockPos> logs(GameTestHelper h) {
        Set<BlockPos> out = new HashSet<>();
        for (BlockPos p : BlockPos.betweenClosed(LOW, 1, LOW, HIGH, TOP, HIGH))
            if (h.getBlockState(p).is(BlockTags.LOGS)) out.add(h.absolutePos(p));
        return out;
    }

    /** The lowest of {@code logs}, the nearest to {@code rel} of those. */
    private static BlockPos foot(GameTestHelper h, Set<BlockPos> logs, BlockPos rel) {
        BlockPos at = h.absolutePos(rel);
        return logs.stream().min(Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingDouble(p -> p.distSqr(at))
                .thenComparingLong(BlockPos::asLong)).orElse(null);
    }

    private static void landAll(GameTestHelper h) {
        for (int i = 0; i < 5; i++)
            for (var f : h.getLevel().getEntitiesOfClass(FallingTreeEntity.class, area(h))) {
                f.tickCount = FallingTreeEntity.FALL_TICKS;
                f.tick();
            }
    }

    private static int count(GameTestHelper h, List<BlockPos> at, Block block) {
        return (int) at.stream().filter(p -> h.getBlockState(p).is(block)).count();
    }

    // ---- builds are no trees

    /** Builds {@code block} at each of {@code at}; returns {@code at}. */
    private static List<BlockPos> build(GameTestHelper h, List<BlockPos> at, BlockState state) {
        for (BlockPos p : at) h.getLevel().setBlock(h.absolutePos(p), state, Block.UPDATE_ALL);
        return at;
    }

    private static List<BlockPos> wall(int x0, int x1, int height, int z) {
        List<BlockPos> out = new ArrayList<>();
        for (int x = x0; x <= x1; x++) for (int y = 1; y <= height; y++) out.add(new BlockPos(x, y, z));
        return out;
    }

    private static void noTree(GameTestHelper h, List<BlockPos> build, String what) {
        for (BlockPos p : build) {
            if (!h.getBlockState(p).is(BlockTags.LOGS)) continue;
            var tree = TreeFelling.find(h.getLevel(), h.absolutePos(p));
            h.assertTrue(tree == null, what + " counts as a tree at " + p + " (" + (tree == null ? 0 : tree.logs().size()) + " logs)");
        }
    }

    private static int touchingLeaves(GameTestHelper h, List<BlockPos> build) {
        int n = 0;
        for (BlockPos p : build)
            for (Direction d : Direction.values()) if (h.getBlockState(p.relative(d)).getBlock() instanceof LeavesBlock) n++;
        return n;
    }

    /** Log walls, a row of posts and a cabin beside natural crowns, of another wood and of the crown's own. */
    private static void builds(GameTestHelper h) {
        clear(h);
        // two walls, each against the crown of a birch: of spruce, and of birch itself
        h.assertTrue(grow(h, "minecraft:birch", new BlockPos(1, 1, 4), 3) && grow(h, "minecraft:birch", new BlockPos(14, 1, 4), 3), "birches grow");
        List<BlockPos> spruce = build(h, wall(0, 2, 7, 2), Blocks.SPRUCE_LOG.defaultBlockState());
        List<BlockPos> same = build(h, wall(13, 15, 7, 2), Blocks.BIRCH_LOG.defaultBlockState());
        // a birch cabin beside a birch: upright corner posts, walls of lying logs, no door or window
        h.assertTrue(grow(h, "minecraft:birch", new BlockPos(6, 1, 10), 3), "birch grows");
        List<BlockPos> cabin = new ArrayList<>(), posts = new ArrayList<>();
        for (int y = 1; y <= 7; y++)
            for (int x = 4; x <= 9; x++)
                for (int z = 12; z <= 17; z++) {
                    boolean ex = x == 4 || x == 9, ez = z == 12 || z == 17;
                    if (!ex && !ez) continue;
                    BlockPos p = new BlockPos(x, y, z);
                    cabin.add(p);
                    h.getLevel().setBlock(h.absolutePos(p), Blocks.BIRCH_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,
                            ex && ez ? Direction.Axis.Y : ex ? Direction.Axis.Z : Direction.Axis.X), Block.UPDATE_ALL);
                }
        h.runAfterDelay(100, () -> {
            int a = touchingLeaves(h, spruce), b = touchingLeaves(h, same), c = touchingLeaves(h, cabin);
            h.assertTrue(a >= 3 && b >= 3 && c >= 4, "the crowns reach the builds (" + a + ", " + b + ", " + c + " leaves)");
            noTree(h, spruce, "a spruce wall by a birch");
            noTree(h, same, "a birch wall by a birch");
            noTree(h, cabin, "a birch cabin by a birch");
            // the trees beside them are still trees, and felling them takes no log of any build
            for (BlockPos t : List.of(new BlockPos(1, 1, 4), new BlockPos(14, 1, 4), new BlockPos(6, 1, 10))) {
                var tree = TreeFelling.find(h.getLevel(), h.absolutePos(t));
                h.assertTrue(tree != null, "the tree beside a build can be felled, " + t);
                for (List<BlockPos> build : List.of(spruce, same, cabin))
                    for (BlockPos p : build) h.assertTrue(!tree.logs().contains(h.absolutePos(p)), "the tree at " + t + " takes the build's log at " + p);
            }

            // a post a player puts up under a natural crown: recorded, so no tree, and saved with its chunk
            clear(h);
            List<BlockPos> post = new ArrayList<>();
            Player player = h.makeMockPlayer(GameType.SURVIVAL);
            for (int y = 1; y <= 4; y++) {
                BlockPos below = h.absolutePos(new BlockPos(8, y - 1, 8));
                ItemStack stack = new ItemStack(Blocks.OAK_LOG);
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(below).add(0, 0.5, 0), Direction.UP, below, false)));
                post.add(new BlockPos(8, y, 8));
            }
            h.assertTrue(count(h, post, Blocks.OAK_LOG) == 4, "the player put the post up");
            BlockState leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
            build(h, List.of(new BlockPos(8, 5, 8), new BlockPos(7, 4, 8), new BlockPos(9, 4, 8), new BlockPos(8, 4, 7), new BlockPos(8, 4, 9)), leaf);
            noTree(h, post, "a post a player put up under a crown");
            ServerLevel level = h.getLevel();
            var chunk = level.getChunkAt(h.absolutePos(post.get(0)));
            var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            chunk.getAttachmentHolder().serializeAttachments(out);
            var saved = TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), out.buildResult());
            chunk.removeData(PlacedLogs.PLACED.get());
            h.assertTrue(!PlacedLogs.has(level, h.absolutePos(post.get(0))), "record dropped");
            var loaded = new net.neoforged.neoforge.attachment.AttachmentHolder.AsField(chunk);
            loaded.deserializeInternal(level.registryAccess(), saved);
            var record = loaded.getExistingDataOrNull(PlacedLogs.PLACED.get());
            h.assertTrue(record != null, "the record is saved with the chunk");
            chunk.setData(PlacedLogs.PLACED.get(), record);
            for (BlockPos p : post) h.assertTrue(PlacedLogs.has(level, h.absolutePos(p)), "and loads again, " + p);
            noTree(h, post, "the post after a save and load");

            // a lamp post with a plank arm, under a crown
            clear(h);
            List<BlockPos> lamp = build(h, wall(20, 20, 4, 20), Blocks.OAK_LOG.defaultBlockState()); // away from the records above
            build(h, List.of(new BlockPos(20, 5, 20), new BlockPos(19, 4, 20), new BlockPos(20, 4, 19), new BlockPos(20, 4, 21)), leaf);
            h.assertTrue(TreeFelling.find(level, h.absolutePos(lamp.get(0))) != null, "bare, it would pass for a little tree");
            build(h, List.of(new BlockPos(21, 4, 20)), Blocks.OAK_PLANKS.defaultBlockState());
            noTree(h, lamp, "a post with a plank arm");

            // a log a piston pushes is a built one where it ends up
            clear(h);
            build(h, List.of(new BlockPos(5, 1, 5)), Blocks.OAK_LOG.defaultBlockState());
            build(h, List.of(new BlockPos(4, 1, 5)), Blocks.PISTON.defaultBlockState().setValue(PistonBaseBlock.FACING, Direction.EAST));
            build(h, List.of(new BlockPos(3, 1, 5)), Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.runAfterDelay(20, () -> {
                h.assertTrue(h.getBlockState(new BlockPos(6, 1, 5)).is(Blocks.OAK_LOG), "the piston pushed the log");
                h.assertTrue(PlacedLogs.has(level, h.absolutePos(new BlockPos(6, 1, 5))), "and it is recorded where it landed");
                h.succeed();
            });
        });
    }

    /** A big tree falls past a log wall that stands under a birch, and across a hand-placed hedge: both stay. */
    private static void bystanders(GameTestHelper h) {
        clear(h);
        h.assertTrue(grow(h, "minecraft:birch", new BlockPos(14, 1, 11), 3), "birch grows");
        List<BlockPos> wall = build(h, wall(13, 15, 7, 9), Blocks.SPRUCE_LOG.defaultBlockState());
        h.runAfterDelay(100, () -> {
            ServerLevel level = h.getLevel();
            h.assertTrue(grow(h, "minecraft:mega_spruce", new BlockPos(0, 1, 7), 11), "mega spruce grows");
            Set<BlockPos> big = logs(h);
            big.removeIf(p -> p.getX() > h.absolutePos(new BlockPos(4, 0, 0)).getX());
            BlockPos cut = foot(h, big, new BlockPos(0, 1, 7));
            TreeFelling.fell(level, cut, TreeFelling.find(level, cut), Direction.EAST, null, ItemStack.EMPTY);
            landAll(h);
            h.assertTrue(count(h, wall, Blocks.SPRUCE_LOG) == wall.size(), "the wall stands: " + count(h, wall, Blocks.SPRUCE_LOG) + " of " + wall.size());

            clear(h);
            h.assertTrue(grow(h, "minecraft:mega_spruce", new BlockPos(0, 1, 8), 11), "mega spruce grows");
            BlockPos base = foot(h, logs(h), new BlockPos(0, 1, 8));
            List<BlockPos> hedge = new ArrayList<>();
            for (int x = 8; x <= 14; x++) hedge.add(new BlockPos(x, 1, 8));
            build(h, hedge, Blocks.CHERRY_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
            TreeFelling.fell(level, base, TreeFelling.find(level, base), Direction.EAST, null, ItemStack.EMPTY);
            landAll(h);
            h.assertTrue(count(h, hedge, Blocks.CHERRY_LEAVES) == hedge.size(), "the hedge stands: " + count(h, hedge, Blocks.CHERRY_LEAVES) + " of " + hedge.size());
            clear(h);
            h.succeed();
        });
    }

    // ---- every tree is still a tree

    static final String[] TREES;
    static {
        List<String> out = new ArrayList<>();
        for (String s : ("oak fancy_oak birch super_birch_bees_0002 spruce pine mega_spruce mega_pine jungle_tree mega_jungle_tree acacia dark_oak "
                + "pale_oak pale_oak_creaking cherry mangrove tall_mangrove azalea_tree swamp_oak").split(" ")) out.add("minecraft:" + s);
        for (String s : ("alder almond apple apricot ash aspen beech bird_cherry bitter_orange chestnut clementine date_palm hazel lemon linden "
                + "medlar moonwood mulberry olive peach pear pine plum pomegranate quince rowan sweet_cherry walnut wild_apple willow yew "
                + "fig sour_cherry persimmon damson mango pistachio avocado lime carob cornelian_cherry pawpaw").split(" ")) out.add("mechanical:" + s);
        TREES = out.toArray(String[]::new);
    }

    private static final int SEEDS = 4;

    /** Every tree feature, cut at each log of its foot and one up, comes down whole. */
    private static void features(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        List<String> failed = new ArrayList<>();
        clear(h);
        for (String id : TREES) {
            int grown = 0, bad = 0;
            String first = "";
            for (int seed = 0; seed < SEEDS; seed++) {
                clear(h);
                if (!grow(h, id, new BlockPos(8, 1, 8), seed * 31 + 7)) continue;
                Set<BlockPos> all = logs(h);
                BlockPos base = foot(h, all, new BlockPos(8, 1, 8));
                if (base == null) continue;
                grown++;
                List<BlockPos> cuts = new ArrayList<>(TreeCutBlock.crossSection(level, base));
                if (all.contains(base.above()) && all.contains(base.above(2))) cuts.add(base.above()); // one log alone rarely has the leaves
                for (BlockPos cut : cuts) {
                    if (cut.getY() > base.getY() && !all.contains(cut)) continue;
                    var tree = TreeFelling.find(level, cut);
                    long above = all.stream().filter(p -> p.getY() >= cut.getY()).count();
                    if (tree == null || tree.logs().size() != above) {
                        if (bad++ == 0) first = "seed " + seed + " cut +" + (cut.getY() - base.getY()) + ": "
                                + (tree == null ? "no tree" : tree.logs().size() + " logs") + " of " + above;
                    }
                }
            }
            if (bad > 0) failed.add(id + " (" + bad + " cuts; " + first + ")");
            h.assertTrue(grown > 0 || id.contains("creaking"), id + " never grew");
        }
        clear(h);
        h.assertTrue(failed.isEmpty(), "not felled whole: " + failed);
        h.succeed();
    }

    // ---- neighbours stay

    /** Logs with no way, corner to corner, to a log with something under it that holds. */
    private static int floating(GameTestHelper h, Set<BlockPos> left) {
        ServerLevel level = h.getLevel();
        Set<BlockPos> held = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos p : left) {
            BlockState below = level.getBlockState(p.below());
            if (!below.is(BlockTags.LOGS) && !below.is(BlockTags.LEAVES) && !below.isAir()) {
                held.add(p);
                queue.add(p);
            }
        }
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            for (BlockPos n : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1)))
                if (left.contains(n) && held.add(n.immutable())) queue.add(n.immutable());
        }
        return left.size() - held.size();
    }

    private static Set<BlockPos> trunk(GameTestHelper h, Set<BlockPos> logs, BlockPos foot) {
        Set<BlockPos> out = new HashSet<>();
        for (BlockPos p = foot; logs.contains(p); p = p.above()) out.add(p);
        return out;
    }

    private static void neighbours(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        List<String> failed = new ArrayList<>();
        int pairs = 0;
        for (String id : new String[] {"minecraft:oak", "minecraft:cherry", "minecraft:dark_oak", "mechanical:linden"}) {
            for (int gap = 4; gap <= 6; gap++)
                for (int seed = 0; seed < 5; seed++) {
                    clear(h);
                    BlockPos at = new BlockPos(4, 1, 8), by = new BlockPos(4 + gap, 1, 8);
                    if (!grow(h, id, at, seed * 3 + 1)) continue;
                    Set<BlockPos> first = logs(h);
                    if (!grow(h, id, by, seed * 5 + 2)) continue;
                    Set<BlockPos> second = logs(h);
                    second.removeAll(first);
                    BlockPos a = h.absolutePos(at), b = h.absolutePos(by);
                    if (!first.contains(a) || !second.contains(b)) continue;
                    var tree = TreeFelling.find(level, a);
                    String what = id + " gap " + gap + " seed " + seed;
                    if (tree == null) {
                        failed.add(what + ": no tree");
                        continue;
                    }
                    pairs++;
                    Set<BlockPos> theirs = trunk(h, second, b), mine = trunk(h, first, a);
                    TreeFelling.fell(level, a, tree, Direction.NORTH, null, ItemStack.EMPTY);
                    Set<BlockPos> left = logs(h);
                    if (!left.containsAll(theirs)) failed.add(what + ": the neighbour's trunk fell too");
                    if (mine.stream().anyMatch(tree.logs()::contains) && !tree.logs().containsAll(mine)) failed.add(what + ": part of the trunk stays");
                    int hanging = floating(h, left);
                    if (hanging > 0) failed.add(what + ": " + hanging + " logs left floating");
                }
        }
        clear(h);
        h.assertTrue(pairs >= 30, "enough pairs grew: " + pairs);
        h.assertTrue(failed.isEmpty(), failed.size() + " of " + pairs + " pairs: " + failed);
        h.succeed();
    }

    // ---- branches and stumps

    private static void branches(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int branches = 0, cuts = 0;
        for (String id : new String[] {"minecraft:fancy_oak", "minecraft:acacia", "minecraft:cherry", "mechanical:date_palm", "minecraft:mega_jungle_tree"}) {
            for (int seed = 0; seed < 4; seed++) {
                clear(h);
                if (!grow(h, id, new BlockPos(8, 1, 8), seed)) continue;
                Set<BlockPos> all = logs(h);
                for (BlockPos p : all) {
                    BlockState s = level.getBlockState(p);
                    boolean lying = s.hasProperty(RotatedPillarBlock.AXIS) && s.getValue(RotatedPillarBlock.AXIS) != Direction.Axis.Y;
                    if (lying) {
                        branches++;
                        h.assertTrue(TreeFelling.find(level, p) == null, id + ": a branch is no trunk, " + p);
                        h.assertTrue(TreeFelling.partOfTree(level, p), id + ": but the Elkwight still knows it for a tree's, " + p);
                    }
                }
                // fell it at its highest cuttable log, and (grown afresh) at its foot: no stump may hang in the air
                for (boolean high : new boolean[] {true, false}) {
                    clear(h);
                    grow(h, id, new BlockPos(8, 1, 8), seed);
                    Set<BlockPos> again = logs(h);
                    BlockPos p = !high ? foot(h, again, new BlockPos(8, 1, 8))
                            : again.stream().sorted(Comparator.<BlockPos>comparingInt(BlockPos::getY).reversed().thenComparingLong(BlockPos::asLong))
                                    .filter(q -> TreeFelling.find(level, q) != null).findFirst().orElse(null);
                    if (p == null) continue;
                    var tree = TreeFelling.find(level, p);
                    if (tree == null) continue;
                    cuts++;
                    TreeFelling.fell(level, p, tree, Direction.EAST, null, ItemStack.EMPTY);
                    for (BlockPos q : BlockPos.betweenClosed(LOW, 1, LOW, HIGH, TOP, HIGH))
                        if (h.getBlockState(q).getBlock() instanceof StumpBlock)
                            h.assertTrue(!h.getBlockState(q.below()).isAir(), id + " seed " + seed + ": a stump in the air at " + q);
                }
            }
        }
        h.assertTrue(branches > 10 && cuts > 10, "branches " + branches + ", cuts " + cuts);
        // a trunk that bends: cut just above the bend, there is nothing under the cut for a stump
        clear(h);
        List<BlockPos> bent = new ArrayList<>(List.of(new BlockPos(8, 1, 8), new BlockPos(8, 2, 8), new BlockPos(9, 3, 8), new BlockPos(9, 4, 8)));
        build(h, bent, Blocks.OAK_LOG.defaultBlockState());
        build(h, List.of(new BlockPos(9, 5, 8), new BlockPos(8, 4, 8), new BlockPos(10, 4, 8), new BlockPos(9, 4, 7), new BlockPos(9, 4, 9)),
                Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
        BlockPos cut = h.absolutePos(new BlockPos(9, 3, 8));
        var tree = TreeFelling.find(level, cut);
        h.assertTrue(tree != null, "a bent trunk can be cut over the bend");
        TreeFelling.fell(level, cut, tree, Direction.EAST, null, ItemStack.EMPTY);
        h.assertTrue(h.getBlockState(new BlockPos(9, 3, 8)).isAir(), "and no stump hangs there: " + h.getBlockState(new BlockPos(9, 3, 8)));
        clear(h);
        h.succeed();
    }

    // ---- a fall saved mid-way

    private static void saved(GameTestHelper h) {
        clear(h);
        ServerLevel level = h.getLevel();
        h.assertTrue(grow(h, "minecraft:mega_spruce", new BlockPos(0, 1, 8), 11), "mega spruce grows");
        BlockPos base = foot(h, logs(h), new BlockPos(0, 1, 8));
        var tree = TreeFelling.find(level, base);
        FallingTreeEntity falling = TreeFelling.fell(level, base, tree, Direction.EAST, null, new ItemStack(Mechanical.FLINT_AXE.get()));
        falling.windfall = false;
        falling.tickCount = 10;
        h.assertTrue(falling.getType().canSerialize() && falling.shouldBeSaved(), "a falling tree is saved with its chunk");
        var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        h.assertTrue(falling.save(out), "it writes itself");
        var tag = out.buildResult();
        falling.discard(); // the chunk goes
        var back = net.minecraft.world.entity.EntityType.create(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag), level,
                new net.minecraft.world.entity.EntitySpawnRequest(net.minecraft.world.entity.EntitySpawnReason.LOAD, false));
        h.assertTrue(back.isPresent() && back.get() instanceof FallingTreeEntity, "and comes back");
        FallingTreeEntity loaded = (FallingTreeEntity) back.get();
        h.assertTrue(loaded.offsets().equals(falling.offsets()) && loaded.states().equals(falling.states()) && loaded.direction() == falling.direction()
                && loaded.stop() == falling.stop() && loaded.end().equals(falling.end()) && loaded.position().equals(falling.position()), "just as it was");
        h.assertTrue(level.getEntitiesOfClass(FelledLogEntity.class, area(h)).isEmpty(), "nothing landed before the save");
        level.addFreshEntity(loaded);
        h.runAfterDelay(FallingTreeEntity.FALL_TICKS + 10, () -> {
            int blocks = level.getEntitiesOfClass(FelledLogEntity.class, area(h)).stream().mapToInt(FelledLogEntity::size).sum();
            h.assertTrue(!loaded.isAlive() && blocks == tree.logs().size(), "it lands once, with all its wood: " + blocks + " of " + tree.logs().size());
            clear(h);
            h.succeed();
        });
    }

    // ---- woodcutters

    // ---- the date palm's slender trunk

    /**
     * DatePalm's shape, and grown: the trunk rises a piece a block, each piece standing at least half on the one under it
     * (its centre at most half the trunk's width aside), and the foot on the ground; every frond is close enough to the
     * trunk to live. A sapling on sand grows one.
     */
    private static void datePalm(GameTestHelper h) {
        for (float bend : new float[] {1, 0.4F, 0})
            for (int seed = 0; seed < 300; seed++) {
                List<int[]> pieces = new ArrayList<>();
                DatePalm.trunk(RandomSource.create(seed), 7 + seed % 6, bend, (dx, dy, dz, x, z) -> pieces.add(new int[] {dx * 16 + x, dy, dz * 16 + z}));
                h.assertTrue(pieces.get(0)[0] == 8 && pieces.get(0)[2] == 8, "the foot is centred, seed " + seed);
                for (int i = 1; i < pieces.size(); i++) {
                    int[] a = pieces.get(i - 1), b = pieces.get(i);
                    h.assertTrue(b[1] == a[1] + 1 && Math.abs(b[0] - a[0]) <= DatePalm.WIDTH / 2 && Math.abs(b[2] - a[2]) <= DatePalm.WIDTH / 2,
                            "bend " + bend + " seed " + seed + ": piece " + i + " stands off the one under it, " + java.util.Arrays.toString(a) + " to " + java.util.Arrays.toString(b));
                }
                if (bend == 0) h.assertTrue(pieces.stream().allMatch(p -> p[0] == 8 && p[2] == 8), "bend 0 stands straight");
            }
        ServerLevel level = h.getLevel();
        int leaning = 0;
        for (int seed = 0; seed < 12; seed++) {
            clear(h);
            if (!grow(h, "mechanical:date_palm", new BlockPos(8, 1, 8), seed)) continue;
            Map<BlockPos, BlockState> trunk = new java.util.HashMap<>();
            for (BlockPos p : BlockPos.betweenClosed(LOW, 1, LOW, HIGH, TOP, HIGH))
                if (h.getBlockState(p).is(Trees.DATE_PALM_TRUNK.get())) trunk.put(p.immutable(), h.getBlockState(p));
            h.assertTrue(trunk.size() >= 7, "seed " + seed + ": a trunk of " + trunk.size());
            for (var e : trunk.entrySet()) {
                BlockPos p = e.getKey();
                int x = p.getX() * 16 + e.getValue().getValue(DatePalm.Trunk.X), z = p.getZ() * 16 + e.getValue().getValue(DatePalm.Trunk.Z);
                if (p.getY() == 1) {
                    h.assertTrue(p.equals(new BlockPos(8, 1, 8)), "seed " + seed + ": a foot at " + p);
                    continue;
                }
                boolean held = trunk.entrySet().stream().anyMatch(u -> u.getKey().getY() == p.getY() - 1
                        && Math.abs(u.getKey().getX() * 16 + u.getValue().getValue(DatePalm.Trunk.X) - x) <= DatePalm.WIDTH / 2
                        && Math.abs(u.getKey().getZ() * 16 + u.getValue().getValue(DatePalm.Trunk.Z) - z) <= DatePalm.WIDTH / 2);
                h.assertTrue(held, "seed " + seed + ": the trunk piece at " + p + " floats");
                if (p.getX() != 8 || p.getZ() != 8) leaning++;
            }
            int leaves = 0;
            for (BlockPos p : BlockPos.betweenClosed(LOW, 1, LOW, HIGH, TOP, HIGH)) {
                BlockState s = h.getBlockState(p);
                if (!(s.getBlock() instanceof LeavesBlock)) continue;
                leaves++;
                h.assertTrue(s.getValue(LeavesBlock.DISTANCE) < LeavesBlock.DECAY_DISTANCE, "seed " + seed + ": a frond at " + p + " too far from the trunk to live");
            }
            h.assertTrue(leaves >= 20, "seed " + seed + ": a crown of " + leaves);
        }
        h.assertTrue(leaning > 0, "no palm leans");
        // a sapling on sand
        clear(h);
        BlockPos at = new BlockPos(8, 1, 8);
        h.setBlock(at.below(), Blocks.SAND);
        h.setBlock(at, Trees.WOODS.get("date_palm").sapling().get());
        for (int i = 0; i < 40 && h.getBlockState(at).getBlock() instanceof SaplingBlock sapling; i++)
            sapling.advanceTree(level, h.absolutePos(at), h.getBlockState(at), RandomSource.create(i));
        h.assertTrue(h.getBlockState(at).is(Trees.DATE_PALM_TRUNK.get()), "the sapling grew no trunk: " + h.getBlockState(at));
        clear(h);
        h.succeed();
    }

    private static void replant(GameTestHelper h) {
        clear(h);
        ServerLevel level = h.getLevel();
        List<BlockPos> trunk = build(h, wall(8, 8, 5, 8), Blocks.OAK_LOG.defaultBlockState());
        build(h, List.of(new BlockPos(8, 6, 8), new BlockPos(7, 5, 8), new BlockPos(9, 5, 8), new BlockPos(8, 5, 7), new BlockPos(8, 5, 9)),
                Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
        BlockPos foot = h.absolutePos(trunk.get(0));
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        TreeCutBlock.work(level, player, foot, TreeCutBlock.SAW_STROKES, false, ItemStack.EMPTY, w -> {});
        h.assertTrue(level.getBlockState(foot).is(TreeCutBlock.BLOCK.get()), "a cut is open");
        h.assertTrue(com.mechanical.people.ChopWoodGoal.naturalTrunk(level, foot), "a woodcutter still sees the tree");
        com.mechanical.people.PlantGoal.fellAndReplant(level, foot, TreeFelling.find(level, foot), Direction.EAST, null, ItemStack.EMPTY);
        boolean sapling = false;
        for (BlockPos p : BlockPos.betweenClosed(foot.offset(-2, -1, -2), foot.offset(2, 1, 2)))
            sapling |= level.getBlockState(p).getBlock() instanceof SaplingBlock;
        h.assertTrue(sapling, "and plants a sapling for it");
        clear(h);
        h.succeed();
    }

    private TreeSafetyTest() {}
}
