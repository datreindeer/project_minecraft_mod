package com.mechanical;

import com.mechanical.skills.Skill;
import com.mechanical.skills.SkillPerks;
import com.mechanical.skills.Skills;
import net.minecraft.server.level.ServerPlayer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.function.Predicate;
import java.util.stream.Stream;
import com.mechanical.worldgen.Retrogen;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.RotatedPillarBlock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

/**
 * Cutting through the trunk of a natural tree (see {@link #find}) with an axe or saw ({@link TreeCutBlock})
 * fells the whole tree: the tool loses one durability per log, and the tree falls away from the player, as far as
 * whatever stands in its way lets it. Where mining a log with an axe still breaks it (creative) that fells it too,
 * taking longer per log. Sneaking chops a single log.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class TreeFelling {
    /** SEARCH_LOGS: how much joined wood is looked through to tell the tree from its neighbours. */
    private static final int MAX_LOGS = 256, SEARCH_LOGS = 1024, MAX_LEAVES = 2048, MIN_LEAVES = 4;

    public record Tree(List<BlockPos> logs, List<BlockPos> leaves) {}

    /** Last scan per player, so the per-tick break speed check doesn't rescan the tree every tick. */
    private record Cached(BlockPos pos, long time, Tree tree) {}
    private static final Map<Player, Cached> CACHE = new WeakHashMap<>(), CLIENT_CACHE = new WeakHashMap<>();
    /** TreeCutBlock is posting the break event of a tree it is about to fell itself. */
    static boolean announcing;

    /** Per side: in singleplayer the client's and the server's player are equal, and run on different threads. */
    private static Map<Player, Cached> cache(Player player) {
        return player.level().isClientSide() ? CLIENT_CACHE : CACHE;
    }

    private static boolean wantsToFell(Player player, BlockState state) {
        return state.is(BlockTags.LOGS) && !player.isShiftKeyDown() && player.getMainHandItem().is(ItemTags.AXES);
    }

    /**
     * The tree whose trunk is cut at {@code cut}: its logs at or above the cut and the leaves that belong to them; null if
     * there is no natural tree's trunk there. Only looks: a half-made cut ({@link TreeCutBlock}) stays until the tree
     * really falls ({@link #fell}).
     * <p>
     * A trunk is an upright log standing on the ground (straight down, or along a bend), so a branch is mined as the single
     * log it is. What was built is told apart from what grew: logs placed by hand ({@link PlacedLogs}), logs against
     * building blocks, rows of upright posts and walls of lying logs. Only logs and leaves of the cut log's own wood count,
     * with natural leaves of its own. Another trunk that stands on the ground by itself keeps the logs nearer to it.
     */
    public static Tree find(Level level, BlockPos cut) {
        String wood = wood(TreeCutBlock.logAt(level, cut));
        if (wood == null || !upright(level, cut, wood)) return null;
        List<BlockPos> section = TreeCutBlock.crossSection(level, cut);
        if (section.stream().noneMatch(p -> rooted(level, p, wood))) return null;
        if (rowOfPosts(level, section, wood)) return null;

        // the trunk: straight up from the cross-section
        Set<BlockPos> trunk = new LinkedHashSet<>();
        for (BlockPos p : section)
            for (BlockPos up = p; trunk.size() < MAX_LOGS && upright(level, up, wood); up = up.above()) trunk.add(up);
        for (BlockPos p : trunk) if (PlacedLogs.has(level, p) || againstBuild(level, p) || inLogWall(level, p, wood)) return null;

        // all of this wood joined to it, never below the cut so the stump stays (also downwards: drooping branches)
        Set<BlockPos> logs = new LinkedHashSet<>(trunk);
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(logs);
        while (!queue.isEmpty() && logs.size() < SEARCH_LOGS) {
            BlockPos pos = queue.poll();
            for (BlockPos next : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
                if (next.getY() >= cut.getY() && !logs.contains(next) && wood.equals(wood(TreeCutBlock.logAt(level, next)))
                        && !PlacedLogs.has(level, next)) {
                    BlockPos immutable = next.immutable();
                    logs.add(immutable);
                    queue.add(immutable);
                }
            }
        }

        // what stands without this trunk: other trunks, and builds
        Set<BlockPos> others = new LinkedHashSet<>(), looked = new HashSet<>();
        for (BlockPos p : logs) {
            if (trunk.contains(p)) continue;
            if (againstBuild(level, p) || inLogWall(level, p, wood) || lyingOnGround(level, p, wood)) others.add(p);
            else if (!looked.contains(p) && upright(level, p, wood)) {
                List<BlockPos> column = standingColumn(level, p, wood, trunk);
                looked.addAll(column);
                // a thick trunk's own limbs may reach the ground close round it (a short yew's), but none is another thick trunk
                if (section.size() == 4 && !column.isEmpty() && near(section, p, 2) && !inThickTrunk(level, column.get(0), wood, section)) continue;
                for (BlockPos c : column) if (logs.contains(c)) others.add(c);
            }
        }
        // each log goes with whatever it is nearer to along the wood, so no branch of either is left hanging
        Map<BlockPos, Integer> own = distances(trunk, logs), theirs = distances(others, logs);
        List<BlockPos> kept = own.keySet().stream()
                .filter(p -> own.get(p) <= theirs.getOrDefault(p, Integer.MAX_VALUE)).limit(MAX_LOGS).toList();

        // A leaf belongs to this tree if no other tree is closer: its DISTANCE is at least our step. Not exactly equal: short
        // generated trees (peach, bitter orange) keep stale, too high distances next to their middle logs.
        Set<BlockPos> leaves = new HashSet<>();
        Set<BlockPos> mine = new HashSet<>(kept);
        ArrayDeque<BlockPos> frontier = new ArrayDeque<>(kept);
        for (int step = 1; step <= LeavesBlock.DECAY_DISTANCE && !frontier.isEmpty() && leaves.size() < MAX_LEAVES; step++) {
            ArrayDeque<BlockPos> nextFrontier = new ArrayDeque<>();
            for (BlockPos pos : frontier) {
                for (Direction dir : Direction.values()) {
                    BlockPos next = pos.relative(dir);
                    BlockState state = level.getBlockState(next);
                    if (wood.equals(leafWood(state)) && state.getValue(LeavesBlock.DISTANCE) >= step && !mine.contains(next) && leaves.add(next)) {
                        nextFrontier.add(next);
                    }
                }
            }
            frontier = nextFrontier;
        }
        if (leaves.size() < MIN_LEAVES) return null;
        return new Tree(kept, List.copyOf(leaves));
    }

    /** The wood of a log ("oak" for oak_log, stripped_oak_wood...), or null if {@code state} is no log. */
    static String wood(BlockState state) {
        if (!state.is(BlockTags.LOGS)) return null;
        if (state.is(Blocks.CREAKING_HEART)) return "pale_oak"; // it sits in a pale oak's trunk
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().replace("stripped_", "");
        for (String end : new String[] {"_log", "_wood", "_stem", "_hyphae", "_trunk"}) if (path.endsWith(end)) return path.substring(0, path.length() - end.length()); // _trunk: a date palm's
        return path;
    }

    /** The wood a natural leaf grows on, or null (not leaves, or placed by hand). */
    private static String leafWood(BlockState state) {
        if (!(state.getBlock() instanceof LeavesBlock) || state.getValue(LeavesBlock.PERSISTENT)) return null;
        String leaf = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().replace("_leaves", "");
        return switch (leaf) {
            case "azalea", "flowering_azalea" -> "oak";
            case "apple" -> "wild_apple"; // the grafted apple
            case "flowering_moonwood" -> "moonwood";
            default -> leaf;
        };
    }

    private static boolean upright(Level level, BlockPos pos, String wood) {
        BlockState state = TreeCutBlock.logAt(level, pos);
        return wood.equals(wood(state)) && (!state.hasProperty(RotatedPillarBlock.AXIS) || state.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y);
    }

    /** Something to stand on: solid, and neither wood nor leaves. */
    private static boolean ground(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        // (a creaking heart sits in a pale oak's trunk like a log)
        return !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES) && !state.is(Blocks.CREAKING_HEART) && !state.getCollisionShape(level, pos).isEmpty();
    }

    /** Ground with a whole top: not a mangrove's roots, a carpet or the like, where a tree's own limbs come to rest. */
    private static boolean firmGround(Level level, BlockPos pos) {
        return ground(level, pos) && level.getBlockState(pos).isFaceSturdy(level, pos, Direction.UP) && !level.getBlockState(pos).is(Blocks.MANGROVE_ROOTS);
    }

    /** Does the upright log at {@code pos} reach down to the ground, straight or along a bend of the trunk? */
    private static boolean rooted(Level level, BlockPos pos, String wood) {
        BlockPos at = pos;
        walk:
        for (int i = 0; i < 64; i++) {
            if (upright(level, at.below(), wood)) {
                at = at.below();
                continue;
            }
            if (ground(level, at.below())) return true;
            for (int x = -1; x <= 1; x++)
                for (int z = -1; z <= 1; z++)
                    if ((x != 0 || z != 0) && upright(level, at.offset(x, -1, z), wood)) {
                        at = at.offset(x, -1, z);
                        continue walk;
                    }
            return false;
        }
        return false;
    }

    /**
     * The upright logs through {@code pos}, from the ground up, if they stand there by themselves: 2 or more straight on
     * firm ground without passing through {@code trunk}.
     */
    private static List<BlockPos> standingColumn(Level level, BlockPos pos, String wood, Set<BlockPos> trunk) {
        BlockPos foot = pos;
        for (int i = 0; i < 64 && upright(level, foot.below(), wood); i++) foot = foot.below();
        if (trunk.contains(foot) || !firmGround(level, foot.below())) return List.of();
        List<BlockPos> column = new ArrayList<>();
        for (BlockPos up = foot; column.size() < 64 && upright(level, up, wood) && !trunk.contains(up); up = up.above()) column.add(up);
        return column.size() >= 2 ? column : List.of();
    }

    /**
     * Posts side by side, as in a log wall or a palisade: two or more standing columns beside the trunk's cross-section,
     * joined to it or to each other. A thick (2x2) trunk may have short limbs standing round it (a yew's reach the ground),
     * so there it takes posts reaching further out than 2 from it.
     */
    private static boolean rowOfPosts(Level level, List<BlockPos> section, String wood) {
        int y = section.get(0).getY(), beside = 0;
        Set<BlockPos> columns = new HashSet<>(section), trunk = new HashSet<>();
        for (BlockPos p : section) for (int dy = -3; dy <= 3; dy++) trunk.add(p.above(dy));
        ArrayDeque<BlockPos> todo = new ArrayDeque<>(section);
        while (!todo.isEmpty()) {
            BlockPos at = todo.poll();
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos next = at.relative(d);
                if (columns.contains(next)) continue;
                for (int dy = -2; dy <= 2; dy++)
                    if (upright(level, next.above(dy), wood) && !standingColumn(level, next.above(dy), wood, trunk).isEmpty()) {
                        beside++;
                        if (section.size() < 4 ? beside >= 2 : !near(section, next, 2)) return true;
                        columns.add(next);
                        todo.add(next);
                        break;
                    }
            }
        }
        return false;
    }

    /** Is the standing column at {@code foot} one of four that make a 2x2 trunk of their own, clear of {@code section}? */
    private static boolean inThickTrunk(Level level, BlockPos foot, String wood, List<BlockPos> section) {
        for (int ox = -1; ox <= 0; ox++)
            for (int oz = -1; oz <= 0; oz++) {
                BlockPos at = foot.offset(ox, 0, oz);
                if (Stream.of(at, at.east(), at.south(), at.south().east()).allMatch(p -> upright(level, p, wood) && upright(level, p.above(2), wood)
                        && firmGround(level, p.below()) && section.stream().noneMatch(c -> c.getX() == p.getX() && c.getZ() == p.getZ()))) return true;
            }
        return false;
    }

    /** Is the column of {@code pos} within {@code reach} blocks, to the side, of the cross-section? */
    private static boolean near(List<BlockPos> section, BlockPos pos, int reach) {
        return section.stream().anyMatch(c -> Math.abs(pos.getX() - c.getX()) <= reach && Math.abs(pos.getZ() - c.getZ()) <= reach);
    }

    /** The way a lying log of this wood at {@code pos} lies, or null. */
    private static Direction.Axis lying(Level level, BlockPos pos, String wood) {
        BlockState state = TreeCutBlock.logAt(level, pos);
        if (!wood.equals(wood(state)) || !state.hasProperty(RotatedPillarBlock.AXIS)) return null;
        Direction.Axis axis = state.getValue(RotatedPillarBlock.AXIS);
        return axis == Direction.Axis.Y ? null : axis;
    }

    /** Is {@code pos} one of 3 or more in a row along {@code axis} that all pass {@code test}? */
    private static boolean inRow(BlockPos pos, Direction.Axis axis, Predicate<BlockPos> test) {
        if (!test.test(pos)) return false;
        Direction way = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
        int n = 1;
        for (Direction d : new Direction[] {way, way.getOpposite()})
            for (BlockPos p = pos.relative(d); n < 3 && test.test(p); p = p.relative(d)) n++;
        return n >= 3;
    }

    /** Part of a wall of lying logs: 3 or more in a row with 3 more right on them, or right under them. */
    private static boolean onWall(Level level, BlockPos pos, String wood) {
        Direction.Axis axis = lying(level, pos, wood);
        if (axis == null) return false;
        for (Direction side : new Direction[] {Direction.UP, Direction.DOWN})
            if (inRow(pos, axis, p -> lying(level, p, wood) == axis && lying(level, p.relative(side), wood) == axis)) return true;
        return false;
    }

    /** Is {@code pos} a log of such a wall, or an upright one with the wall against it (a cabin's corner post)? */
    private static boolean inLogWall(Level level, BlockPos pos, String wood) {
        if (onWall(level, pos, wood)) return true;
        if (!upright(level, pos, wood)) return false;
        for (Direction d : Direction.Plane.HORIZONTAL) if (onWall(level, pos.relative(d), wood)) return true;
        return false;
    }

    /** A sill or a long log on the ground: 3 or more lying in a row, each on the ground. Branches don't. */
    private static boolean lyingOnGround(Level level, BlockPos pos, String wood) {
        Direction.Axis axis = lying(level, pos, wood);
        return axis != null && inRow(pos, axis, p -> lying(level, p, wood) == axis && firmGround(level, p.below()));
    }

    private static final TagKey<Block> BUILD_BLOCKS = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(Mechanical.MODID, "beside_a_build"));

    /**
     * Is the log at {@code pos} in an upright column of logs that touches a build (a banner on a gate post, a stake on a
     * palisade post, a house's wall)? Such timber is never felled as a tree, also where no natural tree is looked for.
     */
    public static boolean inBuild(net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        BlockPos p = pos;
        for (int i = 0; i < 64 && level.getBlockState(p.below()).is(BlockTags.LOGS); i++) p = p.below();
        for (int i = 0; i < 64 && level.getBlockState(p).is(BlockTags.LOGS); i++, p = p.above()) if (againstBuild(level, p)) return true;
        return false;
    }

    /** Does a block that only somebody building would have put there touch {@code pos}? */
    private static boolean againstBuild(net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        for (Direction d : Direction.values()) {
            BlockState state = level.getBlockState(pos.relative(d));
            if (state.isAir() || state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)) continue;
            if (state.is(BUILD_BLOCKS)) return true;
            // nests hang in trees
            String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
            if (Retrogen.playerMade(state) && !name.contains("nest") && !name.contains("hive")) return true;
        }
        return false;
    }

    /** How many logs (corners count) each of {@code logs} is from the nearest of {@code from}; nearest first. */
    private static Map<BlockPos, Integer> distances(Set<BlockPos> from, Set<BlockPos> logs) {
        Map<BlockPos, Integer> out = new LinkedHashMap<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos p : from) {
            out.put(p, 0);
            queue.add(p);
        }
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            int next = out.get(at) + 1;
            for (BlockPos n : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1)))
                if (logs.contains(n) && !out.containsKey(n)) {
                    BlockPos immutable = n.immutable();
                    out.put(immutable, next);
                    queue.add(immutable);
                }
        }
        return out;
    }

    /**
     * Is the log at {@code pos}, trunk or branch, part of a natural tree? A branch is found from the trunk it hangs on.
     * For beasts that smash trees (the Elkwight).
     */
    public static boolean partOfTree(Level level, BlockPos pos) {
        if (find(level, pos) != null) return true;
        String wood = wood(TreeCutBlock.logAt(level, pos));
        if (wood == null || PlacedLogs.has(level, pos)) return false;
        Set<BlockPos> logs = new HashSet<>(List.of(pos));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(logs);
        while (!queue.isEmpty() && logs.size() < MAX_LOGS) {
            BlockPos at = queue.poll();
            for (BlockPos n : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1)))
                if (!logs.contains(n) && wood.equals(wood(TreeCutBlock.logAt(level, n)))) {
                    BlockPos immutable = n.immutable();
                    logs.add(immutable);
                    queue.add(immutable);
                }
        }
        return logs.stream().filter(p -> upright(level, p, wood) && ground(level, p.below()))
                .sorted(Comparator.comparingInt(BlockPos::getY)).limit(4)
                .anyMatch(foot -> {
                    Tree tree = find(level, foot);
                    return tree != null && tree.logs().contains(pos);
                });
    }

    /** Is {@code pos} a log of a natural tree? Cheap to ask every tick. */
    static boolean natural(Player player, BlockPos pos) {
        return findCached(player, pos) != null;
    }

    private static Tree findCached(Player player, BlockPos pos) {
        long now = player.level().getGameTime();
        Cached cached = cache(player).get(player);
        if (cached == null || !cached.pos.equals(pos) || now - cached.time > 20) {
            cached = new Cached(pos.immutable(), now, find(player.level(), pos));
            cache(player).put(player, cached);
        }
        return cached.tree;
    }

    // Runs on both sides so client-predicted mining progress matches the server.
    @SubscribeEvent(priority = EventPriority.LOW)
    static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        if (event.isCanceled() || event.getPosition().isEmpty() || !wantsToFell(event.getEntity(), event.getState())) return;
        Tree tree = findCached(event.getEntity(), event.getPosition().get());
        if (tree != null) event.setNewSpeed(event.getNewSpeed() / tree.logs().size());
    }

    @SubscribeEvent
    static void onBreak(BreakBlockEvent event) {
        Player player = event.getPlayer();
        if (announcing || !(event.getLevel() instanceof ServerLevel level) || !wantsToFell(player, event.getState())) return;
        BlockPos cut = event.getPos();
        Tree tree = find(level, cut);
        CACHE.remove(player);
        if (tree == null) return;

        // We take over the whole break (cancel vanilla) so the cut log falls with the tree instead of dropping at the stump.
        event.setCanceled(true);
        event.setNotifyClient(false); // otherwise Neo re-sends the old log to the client, hiding the stump
        ItemStack axe = player.getMainHandItem();
        fellBy(level, cut, tree, player.getDirection(), player, axe, n -> axe.hurtAndBreak(n, player, EquipmentSlot.MAINHAND));
    }

    /** A player's felling: {@link #fell} plus the Woodcutting XP and perks, and the tool's wear (given to {@code wear}). */
    static void fellBy(ServerLevel level, BlockPos cut, Tree tree, Direction direction, Player player, ItemStack tool, java.util.function.IntConsumer wear) {
        TreeCutBlock.restore(level, cut);
        Block log = level.getBlockState(cut).getBlock();
        CACHE.remove(player);
        if (player instanceof ServerPlayer sp) {
            Skills.addXp(sp, Skill.WOODCUTTING, 3 * tree.logs().size());
            FirePit.award(sp, "timber");
        }
        fell(level, cut, tree, direction, player, tool);
        if (SkillPerks.WOOD_LOG.roll(player)) Block.popResource(level, cut, new ItemStack(log));
        if (SkillPerks.WOOD_TIMBER.roll(player)) Block.popResource(level, cut, new ItemStack(log, 2)); // Woodcutting L100
        // one durability per log; breaks the tool if it runs out, the tree still falls
        if (!SkillPerks.keepsTool(player, tool)) wear.accept(tree.logs().size());
    }

    /** Fells {@code tree} cut at {@code cut}: it falls towards {@code direction} as a FallingTreeEntity, a stump is left. Also used by woodcutter NPCs. */
    public static FallingTreeEntity fell(ServerLevel level, BlockPos cut, Tree tree, net.minecraft.core.Direction direction, net.minecraft.world.entity.Entity feller, ItemStack tool) {
        for (BlockPos pos : tree.logs()) TreeCutBlock.restore(level, pos); // half-made cuts close as it goes over
        BlockState cutState = level.getBlockState(cut);
        List<BlockPos> falling = new ArrayList<>(tree.logs());
        falling.addAll(tree.leaves());
        FallingTreeEntity entity = FallingTreeEntity.create(level, cut, direction, falling, feller, tool);
        List<BlockPos> stumps = cutSlice(level, cut, tree);
        for (BlockPos pos : falling) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        String log = BuiltInRegistries.BLOCK.getKey(cutState.getBlock()).getPath();
        var stump = Mechanical.STUMPS.get(log.replace("_log", ""));
        if (stump != null) for (BlockPos pos : stumps) // a cut over a bend in the trunk leaves nothing for a stump to stand on
            if (!level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty())
                level.setBlock(pos, stump.get().defaultBlockState(), Block.UPDATE_ALL);
        entity.aim(level); // with the tree gone: how far it can tip
        level.addFreshEntity(entity);
        return entity;
    }

    /** Where stumps are left: a thick tree is cut through its whole 2x2, else just the cut log. */
    private static List<BlockPos> cutSlice(Level level, BlockPos cut, Tree tree) {
        for (int x = -1; x <= 0; x++)
            for (int z = -1; z <= 0; z++) {
                BlockPos at = cut.offset(x, 0, z);
                List<BlockPos> square = List.of(at, at.east(), at.south(), at.south().east());
                if (tree.logs().containsAll(square)) return square;
            }
        return List.of(cut);
    }

    private TreeFelling() {}
}
