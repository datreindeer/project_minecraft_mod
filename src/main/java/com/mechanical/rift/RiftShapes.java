package com.mechanical.rift;

import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The shapes among {@link RiftBlocks} that need a little logic of their own. */
public final class RiftShapes {

    /** Leaded blood glass: the topmost pane of a window gets the pointed head. */
    public static class GlassBlock extends Block {
        public static final BooleanProperty ARCHED = BooleanProperty.create("arched");

        public GlassBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(ARCHED, true));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(ARCHED);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(ARCHED, !context.getLevel().getBlockState(context.getClickedPos().above()).is(this));
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
                BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
            return direction == Direction.UP ? state.setValue(ARCHED, !neighbour.is(this)) : state;
        }
    }

    /** The trunk of a dead tree: a log thinner than its block. */
    public static class LimbBlock extends RotatedPillarBlock {
        private static final VoxelShape X = Block.box(0, 3, 3, 16, 13, 13), Y = Block.box(3, 0, 3, 13, 16, 13),
                Z = Block.box(3, 3, 0, 13, 13, 16);

        public LimbBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return switch (state.getValue(AXIS)) {
                case X -> X;
                case Y -> Y;
                case Z -> Z;
            };
        }
    }

    /** A charred branch: thin, and it grows an arm to every branch, limb and log beside it, so it never hangs loose. */
    public static class BranchBlock extends PipeBlock {
        public BranchBlock(Properties properties) {
            super(4.0F, properties);
            BlockState state = stateDefinition.any();
            for (BooleanProperty side : PROPERTY_BY_DIRECTION.values()) state = state.setValue(side, false);
            registerDefaultState(state);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN);
        }

        private static boolean joins(BlockState other) {
            return other.getBlock() instanceof BranchBlock || other.getBlock() instanceof RotatedPillarBlock && RiftBlocks.ALL.stream()
                    .anyMatch(b -> other.is(b.get()));
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            BlockState state = defaultBlockState();
            for (Direction d : Direction.values())
                state = state.setValue(PROPERTY_BY_DIRECTION.get(d), joins(context.getLevel().getBlockState(context.getClickedPos().relative(d))));
            return state;
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
                BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
            return state.setValue(PROPERTY_BY_DIRECTION.get(direction), joins(neighbour));
        }
    }

    /**
     * A fitting or a heap, turned to face whoever set it down. Its box is given as it stands facing south (against the
     * north side of its block, for those that hang on a wall); it stays wherever it is put, as the island's builder
     * puts it.
     */
    public static class DecorBlock extends Block {
        private final VoxelShape[] shapes = new VoxelShape[4];

        public DecorBlock(Properties properties, double x0, double y0, double z0, double x1, double y1, double z1) {
            super(properties);
            shapes[Direction.SOUTH.get2DDataValue()] = Block.box(x0, y0, z0, x1, y1, z1);
            shapes[Direction.WEST.get2DDataValue()] = Block.box(16 - z1, y0, x0, 16 - z0, y1, x1);
            shapes[Direction.NORTH.get2DDataValue()] = Block.box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
            shapes[Direction.EAST.get2DDataValue()] = Block.box(z0, y0, 16 - x1, z1, y1, 16 - x0);
            registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(BlockStateProperties.HORIZONTAL_FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            Direction clicked = context.getClickedFace();
            Direction facing = clicked.getAxis().isHorizontal() ? clicked : context.getHorizontalDirection().getOpposite();
            return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shapes[state.getValue(BlockStateProperties.HORIZONTAL_FACING).get2DDataValue()];
        }
    }

    /** The Rift Reliquary. Its loot comes with the island's (a later phase); for now it only has its two looks. */
    public static class ReliquaryBlock extends DecorBlock {
        public static final BooleanProperty OPEN = BlockStateProperties.OPEN;

        public ReliquaryBlock(Properties properties) {
            super(properties, 1, 0, 1, 15, 15, 15);
            registerDefaultState(defaultBlockState().setValue(OPEN, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(OPEN);
        }
    }

    /** A fang of bone: standing, or hung from under a jaw. */
    public static class FangBlock extends Block {
        public static final BooleanProperty HANGING = BlockStateProperties.HANGING;
        private static final VoxelShape SHAPE = Block.box(4, 0, 4, 12, 16, 12);

        public FangBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(HANGING, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(HANGING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(HANGING, context.getClickedFace() == Direction.DOWN);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }
    }

    public enum Part implements StringRepresentable {
        TOP, MIDDLE, END;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * A war banner, as long as it is hung: the rod at the top, the torn end at the bottom. Sneak while placing to give a
     * cloth the emblem of the Eye.
     */
    public static class BannerBlock extends DecorBlock {
        public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
        public static final BooleanProperty EMBLEM = BooleanProperty.create("emblem");

        public BannerBlock(Properties properties) {
            super(properties, 0, 0, 0, 16, 16, 2);
            registerDefaultState(defaultBlockState().setValue(PART, Part.TOP).setValue(EMBLEM, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(PART, EMBLEM);
        }

        private Part part(boolean above, boolean below) {
            return !above ? Part.TOP : below ? Part.MIDDLE : Part.END;
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            BlockPos pos = context.getClickedPos();
            return super.getStateForPlacement(context)
                    .setValue(PART, part(context.getLevel().getBlockState(pos.above()).is(this), context.getLevel().getBlockState(pos.below()).is(this)))
                    .setValue(EMBLEM, context.getPlayer() != null && context.getPlayer().isShiftKeyDown());
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
                BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
            if (direction.getAxis() != Direction.Axis.Y) return state;
            return state.setValue(PART, part(level.getBlockState(pos.above()).is(this), level.getBlockState(pos.below()).is(this)));
        }
    }

    private RiftShapes() {}
}
