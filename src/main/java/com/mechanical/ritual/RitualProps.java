package com.mechanical.ritual;

import java.util.Locale;

import com.mechanical.rift.RiftShapes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The circle's dressing (docs/ritual-circles-plan.md "Look"): ash drifting off its edge in ragged patches, the old ring
 * of standing stones round it, and each biome group's relics (ice, a beast's bones, blighted roots, drowned snags,
 * slate spires, barrows). Models: scripts/gen_ritual_blocks.py polish().
 */
public final class RitualProps {
    /** Ash (or the land's own sand, scree, mud, chalk, snow) lying on the ground in patches, deeper near the circle. */
    public static class Drift extends Block {
        public enum Look implements StringRepresentable {
            ASH, SOOT, SAND, SCREE, MUD, CHALK, SNOW;

            @Override
            public String getSerializedName() {
                return name().toLowerCase(Locale.ROOT);
            }
        }

        public static final IntegerProperty LAYERS = IntegerProperty.create("layers", 1, 3);
        public static final EnumProperty<Look> LOOK = EnumProperty.create("look", Look.class);
        private static final VoxelShape[] SHAPES = {box(0, 0, 0, 16, 2, 16), box(0, 0, 0, 16, 4, 16), box(0, 0, 0, 16, 6, 16)};

        public Drift(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(LAYERS, 1).setValue(LOOK, Look.ASH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(LAYERS, LOOK);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPES[state.getValue(LAYERS) - 1];
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return Block.isFaceFull(level.getBlockState(pos.below()).getCollisionShape(level, pos.below()), Direction.UP);
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
                BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
            return direction == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
        }
    }

    /** A standing stone of the old ring, in the land's stone (LOOK 1-6, by Ritual.Group) or gone Rift-black (0). */
    public static class Ruin extends RiftShapes.DecorBlock {
        /** 0 tall leaning stone, 1 broken stub, 2 fallen and half sunk, 3 thin leaning shard. */
        public static final IntegerProperty SHAPE = IntegerProperty.create("shape", 0, 3);
        public static final IntegerProperty LOOK = IntegerProperty.create("look", 0, 6);

        public Ruin(Properties p) {
            super(p, 3, 0, 3, 13, 16, 13);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(SHAPE, LOOK);
        }
    }

    /**
     * A biome group's relic: 0 ice shards, 1 bones, 2 sarcophagus lid, 3 roots, 4 fungus, 5 reeds, 6 black pool, 7 slate
     * shards, 8 gargoyle head, 9 grave slab, 10 giant rib, 11 beast skull, 12 root arch, 13 slate spire, 14 drowned snag,
     * 15 barrow door.
     */
    public static class Relic extends RiftShapes.DecorBlock {
        public static final IntegerProperty KIND = IntegerProperty.create("kind", 0, 15);
        private static final VoxelShape LOW = box(1, 0, 1, 15, 4, 15), MID = box(3, 0, 3, 13, 10, 13), TALL = box(3, 0, 3, 13, 16, 13);
        private static final VoxelShape[] SHAPES = {TALL, LOW, LOW, LOW, MID, Shapes.empty(), Shapes.empty(), MID, MID, MID, TALL, MID,
                box(0, 0, 0, 16, 8, 16), TALL, TALL, TALL};

        public Relic(Properties p) {
            super(p, 3, 0, 3, 13, 16, 13);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(KIND);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            VoxelShape s = SHAPES[state.getValue(KIND)];
            return s.isEmpty() ? box(0, 0, 0, 16, 1, 16) : s; // reeds and pools: something to aim at
        }

        @Override
        protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPES[state.getValue(KIND)];
        }
    }

    private RitualProps() {}
}
