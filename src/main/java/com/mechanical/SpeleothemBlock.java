package com.mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A stalactite or stalagmite of one of the mod's cave stones (docs/caves.md), shaped like Pointed Dripstone: TIP_DIRECTION
 * points away from the rock it hangs from or stands on, THICKNESS runs base, middle, frustum, tip down the column (or
 * tip_merge where a stalactite meets a stalagmite). Unlike dripstone it never grows or falls: without its rock it just
 * breaks. A wet stone's stalactite tips drip now and then. Placed in caves by worldgen.CaveClutter; models and textures:
 * scripts/gen_cave_content.py.
 */
public class SpeleothemBlock extends Block {
    public static final EnumProperty<Direction> TIP_DIRECTION = BlockStateProperties.VERTICAL_DIRECTION;
    public static final EnumProperty<SpeleothemThickness> THICKNESS = BlockStateProperties.SPELEOTHEM_THICKNESS;
    private static final VoxelShape TIP_MERGE = column(6, 0, 16), TIP_UP = column(6, 0, 11), TIP_DOWN = column(6, 5, 16),
            FRUSTUM = column(8, 0, 16), MIDDLE = column(10, 0, 16), BASE = column(12, 0, 16);
    private final boolean wet;

    public SpeleothemBlock(boolean wet, Properties properties) {
        super(properties);
        this.wet = wet;
        registerDefaultState(stateDefinition.any().setValue(TIP_DIRECTION, Direction.UP).setValue(THICKNESS, SpeleothemThickness.TIP));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TIP_DIRECTION, THICKNESS);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = switch (state.getValue(THICKNESS)) {
            case TIP_MERGE -> TIP_MERGE;
            case TIP -> state.getValue(TIP_DIRECTION) == Direction.DOWN ? TIP_DOWN : TIP_UP;
            case FRUSTUM -> FRUSTUM;
            case MIDDLE -> MIDDLE;
            case BASE -> BASE;
        };
        return shape.move(state.getOffset(pos));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction tip = context.getNearestLookingVerticalDirection().getOpposite();
        BlockState s = defaultBlockState().setValue(TIP_DIRECTION, tip);
        if (!canSurvive(s, context.getLevel(), context.getClickedPos())) {
            s = s.setValue(TIP_DIRECTION, tip.getOpposite());
            if (!canSurvive(s, context.getLevel(), context.getClickedPos())) return null;
        }
        return s.setValue(THICKNESS, thickness(context.getLevel(), context.getClickedPos(), s.getValue(TIP_DIRECTION)));
    }

    /** Hangs from (or stands on) sturdy rock, or on the next piece of the same column. */
    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        Direction tip = state.getValue(TIP_DIRECTION);
        BlockPos root = pos.relative(tip.getOpposite());
        BlockState r = level.getBlockState(root);
        return r.isFaceSturdy(level, root, tip) || r.is(this) && r.getValue(TIP_DIRECTION) == tip;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
            BlockPos neighbourPos, BlockState neighbourState, RandomSource random) {
        if (direction.getAxis() != Direction.Axis.Y) return state;
        if (!canSurvive(state, level, pos)) {
            ticks.scheduleTick(pos, this, 1);
            return state;
        }
        return state.setValue(THICKNESS, thickness(level, pos, state.getValue(TIP_DIRECTION)));
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!canSurvive(state, level, pos)) level.destroyBlock(pos, true);
    }

    /** Vanilla's rule for Pointed Dripstone, against this block. */
    public SpeleothemThickness thickness(LevelReader level, BlockPos pos, Direction tip) {
        BlockState next = level.getBlockState(pos.relative(tip));
        if (next.is(this) && next.getValue(TIP_DIRECTION) == tip.getOpposite()) return SpeleothemThickness.TIP_MERGE;
        if (!(next.is(this) && next.getValue(TIP_DIRECTION) == tip)) return SpeleothemThickness.TIP;
        SpeleothemThickness t = next.getValue(THICKNESS);
        if (t == SpeleothemThickness.TIP || t == SpeleothemThickness.TIP_MERGE) return SpeleothemThickness.FRUSTUM;
        BlockState back = level.getBlockState(pos.relative(tip.getOpposite()));
        return back.is(this) && back.getValue(TIP_DIRECTION) == tip ? SpeleothemThickness.MIDDLE : SpeleothemThickness.BASE;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!wet || state.getValue(TIP_DIRECTION) != Direction.DOWN || state.getValue(THICKNESS) != SpeleothemThickness.TIP || random.nextInt(12) != 0) return;
        level.addParticle(ParticleTypes.DRIPPING_DRIPSTONE_WATER, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 0, 0, 0);
    }
}
