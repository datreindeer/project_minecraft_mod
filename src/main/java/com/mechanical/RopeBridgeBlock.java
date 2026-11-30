package com.mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One span of a rope bridge over a cave chasm (docs/caves.md): plank slats tied on two rope cords, with a rope hand line on
 * each side. AXIS is the way across; SAG (0-3 px) lowers the deck toward the middle of a span; END (0 none, 1 posts at the
 * negative end, 2 at the positive end) adds the two posts the ropes are tied to, on the landing. Hangs in the air, so it
 * needs nothing under it. Placed by worldgen.CaveLandmarks; models and textures: scripts/gen_cave_content.py.
 */
public class RopeBridgeBlock extends Block {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    public static final IntegerProperty SAG = IntegerProperty.create("sag", 0, 3), END = IntegerProperty.create("end", 0, 2);
    private static final VoxelShape[] DECK = new VoxelShape[4];

    static {
        for (int s = 0; s < 4; s++) DECK[s] = box(0, 3 - s, 0, 16, 5 - s, 16);
    }

    public RopeBridgeBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X).setValue(SAG, 0).setValue(END, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, SAG, END);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getAxis());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return DECK[state.getValue(SAG)];
    }
}
