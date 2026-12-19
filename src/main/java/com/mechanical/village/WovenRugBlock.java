package com.mechanical.village;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Woven Rug (docs/town-life-plan.md 1a): a desert town weaver's flat-woven rug, two blocks long like a bed, in one of three
 * patterns (the item's block_state component). The half placed is the head; the foot lies the way the placer looks. Breaking either
 * takes both, and only the head drops the rug (its loot table).
 */
public class WovenRugBlock extends HorizontalDirectionalBlock {
    public static final IntegerProperty PATTERN = IntegerProperty.create("pattern", 0, 2);
    public static final BooleanProperty FOOT = BooleanProperty.create("foot");
    private static final VoxelShape SHAPE = box(0, 0, 0, 16, 1, 16);

    public WovenRugBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(PATTERN, 0).setValue(FOOT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, PATTERN, FOOT);
    }

    /** From this half towards the other. */
    static Direction toOther(BlockState state) {
        return state.getValue(FOOT) ? state.getValue(FACING).getOpposite() : state.getValue(FACING);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction d = context.getHorizontalDirection();
        BlockPos other = context.getClickedPos().relative(d);
        Level level = context.getLevel();
        if (!level.getBlockState(other).canBeReplaced(context) || level.isEmptyBlock(other.below()) || !level.getWorldBorder().isWithinBounds(other)) return null;
        return defaultBlockState().setValue(FACING, d);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide()) level.setBlock(pos.relative(state.getValue(FACING)), state.setValue(FOOT, true), Block.UPDATE_ALL);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction dir, BlockPos neighborPos, BlockState neighbor,
            RandomSource random) {
        if (dir == toOther(state) && !(neighbor.is(this) && neighbor.getValue(FOOT) != state.getValue(FOOT))) return Blocks.AIR.defaultBlockState();
        if (dir == Direction.DOWN && !canSurvive(state, level, pos)) return Blocks.AIR.defaultBlockState();
        return state;
    }

    /** A creative player breaking the foot takes the head too without a drop (as a bed's). */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && player.preventsBlockDrops() && state.getValue(FOOT)) {
            BlockPos head = pos.relative(toOther(state));
            if (level.getBlockState(head).is(this)) level.setBlock(head, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return !level.isEmptyBlock(pos.below());
    }
}
