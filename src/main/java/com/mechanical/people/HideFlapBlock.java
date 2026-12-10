package com.mechanical.people;

import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A tanned hide hung in a doorway, a thin drape you push through (no collision). The upper half hangs from a pole;
 * the {@link #LOWER} half under it ends in a ragged edge. {@link #FACING} is the side the flat of the hide looks toward.
 * Tribe houses hang one in their doorway (StageFour.house). Models: scripts/gen_tribes2.py.
 */
public class HideFlapBlock extends HorizontalDirectionalBlock {
    public static final BooleanProperty LOWER = BooleanProperty.create("lower");
    private static final Map<Direction, VoxelShape> SHAPES = Shapes.rotateHorizontal(box(0, 0, 7, 16, 16, 9));

    public HideFlapBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LOWER, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LOWER);
    }

    /** Hangs across the doorway the player walks through; placed under another flap it is the ragged lower half. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState above = context.getLevel().getBlockState(context.getClickedPos().above());
        boolean lower = above.getBlock() instanceof HideFlapBlock && !above.getValue(LOWER);
        return defaultBlockState().setValue(FACING, lower ? above.getValue(FACING) : context.getHorizontalDirection()).setValue(LOWER, lower);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }
}
