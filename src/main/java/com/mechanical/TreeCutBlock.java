package com.mechanical;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

import com.mechanical.skills.SkillPerks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * Cutting down a standing natural tree by hand: holding right-click (or left-click) on its trunk with an axe chops, with a
 * saw it saws. The cut goes through the whole cross-section of the trunk (1 block, or a thick trunk's 2x2), from the side
 * the player stands on, near blocks first; the work is the same per block. Through, the tree falls ({@link TreeFelling}).
 * While being cut, each block of the cross-section is this stand-in: its {@link TreeCutBlockEntity} holds the real log and
 * the kerf, drawn by client/TreeCutRenderer. It is in the logs tag, so the tree stays a tree (and its leaves alive). Left
 * alone for {@link #IDLE_TICKS}, mined, or missing a neighbour in the cut, it turns back into the log it was.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public class TreeCutBlock extends Block implements EntityBlock {
    public static final DeferredBlock<TreeCutBlock> BLOCK = Mechanical.BLOCKS.registerBlock("tree_cut", TreeCutBlock::new,
            p -> p.mapColor(MapColor.WOOD).strength(2.0F).sound(SoundType.WOOD).noOcclusion().noLootTable().pushReaction(PushReaction.IMMOVEABLE));
    public static final Supplier<BlockEntityType<TreeCutBlockEntity>> ENTITY = Mechanical.BLOCK_ENTITIES.register("tree_cut",
            () -> new BlockEntityType<>(TreeCutBlockEntity::new, BLOCK.get()));

    /** An axe blow into a standing trunk: a level two-handed side swing (client/AxeChopClient knows it by this length). */
    public static final int SIDE_CHOP_TICKS = 20; // a multiple of 4, like TreeChopping.CHOP_TICKS
    /** Saw strokes per block of the cross-section. */
    public static final int SAW_STROKES = FallenLogBlock.SAW_STROKES;
    /** A cut nobody works on closes up again after this long. */
    public static final int IDLE_TICKS = 20 * 60;
    private static final int CHECK_TICKS = 20;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE; // vines, cocoa and leaves stay as they are

    public static void init() {} // loads the class, so the registrations above happen

    public TreeCutBlock(Properties properties) {
        super(properties);
    }

    /** Axe chops per block of the cross-section: flint axe 6, stone and iron 4. */
    public static int axeChops(ItemStack axe) {
        return TreeChopping.chopsNeeded(axe) * 2;
    }

    /** May this player cut at {@code pos}: not sneaking, and a natural tree's log (or one already being cut)? Both sides. */
    public static boolean canCut(Player player, BlockPos pos) {
        if (player.isShiftKeyDown() || player.isSpectator() || !player.mayBuild() || !player.level().mayInteract(player, pos)) return false;
        BlockState state = player.level().getBlockState(pos);
        return state.is(BLOCK.get()) || state.is(BlockTags.LOGS) && TreeFelling.natural(player, pos);
    }

    /**
     * Is {@code entity} looking at a standing trunk: a log block, with no lying log nearer along the view? Both sides,
     * for any player (how a held saw or axe is posed).
     */
    public static boolean facingTrunk(net.minecraft.world.entity.LivingEntity entity) {
        if (!(entity.pick(5.0, 1.0F, false) instanceof net.minecraft.world.phys.BlockHitResult hit)
                || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK || !entity.level().getBlockState(hit.getBlockPos()).is(BlockTags.LOGS))
            return false;
        Vec3 eye = entity.getEyePosition();
        double trunk = eye.distanceToSqr(hit.getLocation());
        for (FelledLogEntity log : entity.level().getEntitiesOfClass(FelledLogEntity.class, new net.minecraft.world.phys.AABB(eye, hit.getLocation()).inflate(1)))
            if (log.rayDistanceSqr(eye, hit.getLocation()) < trunk) return false;
        return true;
    }

    /** The block at {@code pos}; where a trunk is being cut, the log it was. */
    public static BlockState logAt(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(BLOCK.get()) && level.getBlockEntity(pos) instanceof TreeCutBlockEntity cut && !cut.original().isAir() ? cut.original() : state;
    }

    private static boolean upright(BlockState state) {
        return !state.hasProperty(RotatedPillarBlock.AXIS) || state.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y;
    }

    /**
     * The trunk's cross-section at {@code at}: the upright logs of the same kind side by side with it within one 2x2 square
     * (the square holding the most), so branches and anything wider are left out. A thick trunk is 3 or 4 of them: two
     * side by side are two trunks.
     */
    static List<BlockPos> crossSection(Level level, BlockPos at) {
        BlockState state = logAt(level, at);
        List<BlockPos> best = List.of(at.immutable());
        if (!upright(state)) return best;
        for (int ox = -1; ox <= 0; ox++) for (int oz = -1; oz <= 0; oz++) {
            List<BlockPos> found = new ArrayList<>(List.of(at.immutable()));
            for (int i = 0; i < found.size(); i++) {
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockPos next = found.get(i).relative(d);
                    int x = next.getX() - at.getX() - ox, z = next.getZ() - at.getZ() - oz;
                    if (x < 0 || x > 1 || z < 0 || z > 1 || found.contains(next)) continue;
                    BlockState other = logAt(level, next);
                    if (other.is(state.getBlock()) && upright(other)) found.add(next);
                }
            }
            if (found.size() >= 3 && found.size() > best.size()) best = found;
        }
        return best;
    }

    /** The side of the cross-section the player stands on: where the cut opens. */
    private static Direction sideOf(Player player, List<BlockPos> cells) {
        double x = 0, z = 0;
        for (BlockPos p : cells) {
            x += (p.getX() + 0.5) / cells.size();
            z += (p.getZ() + 0.5) / cells.size();
        }
        double dx = player.getX() - x, dz = player.getZ() - z;
        if (Math.abs(dx) > Math.abs(dz)) return dx > 0 ? Direction.EAST : Direction.WEST;
        return dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    /** Turns the cross-section at {@code at} into a fresh, uncut cut opening towards the player. */
    private static TreeCutBlockEntity open(ServerLevel level, Player player, BlockPos at) {
        List<BlockPos> cells = crossSection(level, at);
        Direction side = sideOf(player, cells);
        int near = Integer.MIN_VALUE, far = Integer.MAX_VALUE;
        for (BlockPos p : cells) {
            int along = p.getX() * side.getStepX() + p.getZ() * side.getStepZ();
            near = Math.max(near, along);
            far = Math.min(far, along);
        }
        for (BlockPos p : cells) {
            BlockState original = level.getBlockState(p);
            level.setBlock(p, BLOCK.get().defaultBlockState(), FLAGS);
            if (level.getBlockEntity(p) instanceof TreeCutBlockEntity cut)
                cut.start(original, cells, side, near - (p.getX() * side.getStepX() + p.getZ() * side.getStepZ()), near - far + 1);
            level.scheduleTick(p, BLOCK.get(), CHECK_TICKS);
        }
        return (TreeCutBlockEntity) level.getBlockEntity(at);
    }

    /** Puts the whole cut that {@code at} belongs to back as the logs they were. Nothing if there is no cut there. */
    public static void restore(Level level, BlockPos at) {
        if (!(level.getBlockEntity(at) instanceof TreeCutBlockEntity cut)) return;
        List<BlockPos> cells = cut.cells();
        restoreOne(level, at);
        for (BlockPos p : cells) restoreOne(level, p);
    }

    private static void restoreOne(Level level, BlockPos p) {
        if (level.getBlockEntity(p) instanceof TreeCutBlockEntity cut && !cut.original().isAir())
            level.setBlock(p, cut.original(), FLAGS);
    }

    /**
     * Server: one blow or saw stroke into the trunk at {@code at}, the cut deeper by one {@code perBlock}th of a block's
     * worth (a little more with the Woodcutting speed perk). {@code notch}: an axe's wide notch, not a saw's thin slot.
     * Through, the logs are put back and the tree is felled away from the player; {@code wear} gets the durability to take.
     * True if it fell.
     */
    public static boolean work(ServerLevel level, Player player, BlockPos at, int perBlock, boolean notch, ItemStack tool, IntConsumer wear) {
        TreeCutBlockEntity cut = level.getBlockEntity(at) instanceof TreeCutBlockEntity c ? c : open(level, player, at);
        List<BlockPos> cells = cut.cells();
        BlockState log = cut.original();
        double progress = Math.min(1, cut.progress() + (1 + SkillPerks.WOOD_SPEED.value(player)) / (perBlock * cells.size()));
        for (BlockPos p : cells)
            if (level.getBlockEntity(p) instanceof TreeCutBlockEntity c) c.deepen(progress, notch);
        // chips fly out of the mouth of the cut, which lies on the near face of this block's row
        Direction side = cut.side();
        double out = cut.row() + 0.6;
        Vec3 mouth = Vec3.atCenterOf(at).add(side.getStepX() * out, 0, side.getStepZ() * out);
        boolean alongX = side.getAxis() == Direction.Axis.Z; // the mouth runs across the way the cut goes
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, log), mouth.x, mouth.y, mouth.z,
                notch ? 10 : 3, alongX ? 0.3 : 0.03, notch ? 0.12 : 0.02, alongX ? 0.03 : 0.3, 0.05);
        if (progress < 1 - 1.0E-6) return false;

        restore(level, at);
        TreeFelling.Tree tree = TreeFelling.find(level, at);
        if (tree == null || !allowed(level, player, at, log)) return false;
        for (BlockPos p : cells) // the last wood gives way
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, log), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 14, 0.4, 0.08, 0.4, 0.1);
        level.playSound(null, at, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 1.0F, 0.7F);
        TreeFelling.fellBy(level, at, tree, player.getDirection(), player, tool, wear);
        return true;
    }

    /** The break event of the felled log, so everything that guards or answers to chopped logs hears of it; false if refused. */
    private static boolean allowed(ServerLevel level, Player player, BlockPos at, BlockState state) {
        BreakBlockEvent event = new BreakBlockEvent(level, at, state, player);
        TreeFelling.announcing = true;
        try {
            NeoForge.EVENT_BUS.post(event);
        } finally {
            TreeFelling.announcing = false;
        }
        return !event.isCanceled();
    }

    /** One saw stroke into a standing trunk (push or pull, see {@link SawItem}); true if the tree fell. */
    static boolean sawStroke(ServerLevel level, Player player, BlockPos at, ItemStack saw, boolean push, IntConsumer wear) {
        RandomSource random = level.getRandom();
        level.playSound(null, at, SoundEvents.AXE_SCRAPE.value(), SoundSource.BLOCKS, 0.6F, (push ? 1.35F : 1.1F) + random.nextFloat() * 0.1F);
        return work(level, player, at, SAW_STROKES, false, saw, wear);
    }

    private static EquipmentSlot slot(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
    }

    @SubscribeEvent(priority = EventPriority.LOW) // after anything that protects the block
    static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled()) return;
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        Player player = event.getEntity();
        InteractionHand hand = event.getHand();
        ItemStack stack = event.getItemStack();
        boolean axe = stack.is(ItemTags.AXES), saw = stack.getItem() instanceof SawItem;
        var bagSaw = axe || saw ? null : com.mechanical.equipment.WornTools.forEmptyHand(player, hand, s -> s.getItem() instanceof SawItem);
        if (!axe && !saw && bagSaw == null || !canCut(player, pos)) return;
        event.setCanceled(true);
        event.setCancellationResult(bagSaw != null ? InteractionResult.SUCCESS : InteractionResult.CONSUME);
        if (saw) {
            SawItem.startSawing(player, hand, pos);
        } else if (!(level instanceof ServerLevel server)) {
            return;
        } else if (axe) {
            if (TreeChopping.swing(server, player, hand, pos, SIDE_CHOP_TICKS))
                work(server, player, pos, axeChops(stack), true, stack, n -> stack.hurtAndBreak(n, player, slot(hand)));
        } else { // a saw from a worn bag and an empty hand: a stroke for every stroke-time the button is held on the trunk
            int strokeTicks = ((SawItem) bagSaw.tool().getItem()).strokeTicks;
            var hold = com.mechanical.equipment.WornTools.held(player, pos.immutable(), server.getGameTime());
            int strokes = hold.total() / strokeTicks, before = (hold.total() - hold.delta()) / strokeTicks;
            for (int n = before + 1; n <= strokes; n++)
                if (sawStroke(server, player, pos, bagSaw.tool(), n % 2 == 1, wear -> bagSaw.hurt(wear, player))) break;
        }
    }

    /**
     * The left button: with an axe or saw it works the trunk like the right one instead of mining it (client/AxeChopClient
     * holds the use key). Sneaking or anything else mines the log, so a cut there closes first.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    static void onLeftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (event.isCanceled()) return;
        Player player = event.getEntity();
        ItemStack held = player.getMainHandItem();
        if (!player.isCreative() && (held.is(ItemTags.AXES) || held.getItem() instanceof SawItem) && canCut(player, event.getPos()))
            event.setCanceled(true);
        else if (!event.getLevel().isClientSide()) restore(event.getLevel(), event.getPos());
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof TreeCutBlockEntity cut) || cut.original().isAir()) return;
        boolean broken = cut.cells().stream().anyMatch(p -> !level.getBlockState(p).is(this));
        if (broken || level.getGameTime() - cut.lastStroke() >= IDLE_TICKS) restore(level, pos);
        else level.scheduleTick(pos, this, CHECK_TICKS);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TreeCutBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    /** Broken some other way (an explosion, a command with drops): the log it was drops what it would have. */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof TreeCutBlockEntity cut && !cut.original().isAir()
                ? cut.original().getDrops(params) : List.of();
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TreeCutBlockEntity cut && !cut.original().isAir()
                ? cut.original().getDestroyProgress(player, level, pos) : super.getDestroyProgress(state, player, level, pos);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData, Player player) {
        return level.getBlockEntity(pos) instanceof TreeCutBlockEntity cut && !cut.original().isAir()
                ? new ItemStack(cut.original().getBlock()) : ItemStack.EMPTY;
    }
}
