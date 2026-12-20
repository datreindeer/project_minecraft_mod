package com.mechanical.ritual;

import java.util.Locale;

import com.mechanical.rift.RiftShapes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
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

        @Override
        protected net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
            return net.minecraft.world.level.block.RenderShape.INVISIBLE; // drawn by the altar's renderer (client/ritual/RitualAltarRenderer)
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

    /** Every glowing part of a circle burns in its boss's colour: LOOK 0 the Rift's ember, 1-6 by Ritual.Group (see {@link #look}). */
    public static final IntegerProperty GLOW = RitualObeliskBlock.LOOK;

    public static int look(Ritual.Group group) {
        return group.ordinal() + 1;
    }

    /** The flame the circle's fires burn with: ember, soul-blue for the cold, green for the forest, swamp and barrows. */
    public static ParticleOptions flame(int look) {
        return switch (look) {
            case 1 -> ParticleTypes.SOUL_FIRE_FLAME;
            case 3, 4, 6 -> ParticleTypes.COPPER_FIRE_FLAME;
            default -> ParticleTypes.FLAME;
        };
    }

    /** A cube that glows in its circle's colour (the fissure, the rune stone). */
    public static class Glow extends Block {
        public Glow(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(GLOW, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(GLOW);
        }
    }

    /**
     * The circle's floor inside the ash edge: one carved picture 15 x 15 blocks round the altar (flagstone courses, the
     * glyph ring, cracks running out from the dais, the seam, the bloodstone band), PX and PZ picking this block's part of
     * it (the altar's column is 7, 7), GLOW its group's colour and touch. Picture: scripts/gen_ritual_blocks.py floor().
     */
    public static class Floor extends Glow {
        public static final int SIZE = 15;
        public static final IntegerProperty PX = IntegerProperty.create("px", 0, SIZE - 1), PZ = IntegerProperty.create("pz", 0, SIZE - 1);

        public Floor(Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(PX, 7).setValue(PZ, 7));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(PX, PZ);
        }
    }

    /** A shaped piece that glows in its circle's colour (the dais, the brazier). */
    public static class GlowDecor extends RiftShapes.DecorBlock {
        private final boolean fire;

        public GlowDecor(Properties p, boolean fire, double x0, double y0, double z0, double x1, double y1, double z1) {
            super(p, x0, y0, z0, x1, y1, z1);
            this.fire = fire;
            registerDefaultState(defaultBlockState().setValue(GLOW, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(GLOW);
        }

        @Override
        protected net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
            return net.minecraft.world.level.block.RenderShape.INVISIBLE; // drawn by the altar's renderer (client/ritual/RitualAltarRenderer)
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            if (!fire) return;
            double x = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.4, z = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.4;
            level.addParticle(flame(state.getValue(GLOW)), x, pos.getY() + 0.95, z, 0, 0.02, 0);
            if (random.nextInt(3) == 0) level.addParticle(ParticleTypes.SMOKE, x, pos.getY() + 1.3, z, 0, 0.03, 0);
        }
    }

    private RitualProps() {}
}
