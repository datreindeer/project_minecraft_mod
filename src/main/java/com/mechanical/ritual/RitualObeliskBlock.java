package com.mechanical.ritual;

import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * One of the four blocks of a circle's spiked obelisk, bottom to top: plinth, banded shaft, the slit eye, the spike. LOOK
 * puts its biome group's crust on it (1-6 by Ritual.Group: rime and ice, drifted sand and bone, blighted roots, hanging
 * moss, slate, lichen and chalk); 0 is bare.
 */
public class RitualObeliskBlock extends Block {
    public enum Part implements StringRepresentable {
        BASE, SHAFT, EYE, SPIKE;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    public static final IntegerProperty LOOK = IntegerProperty.create("look", 0, 6);
    private static final VoxelShape[] SHAPES = {
            Shapes.or(box(1, 0, 1, 15, 7, 15), box(3, 7, 3, 13, 16, 13)), box(3, 0, 3, 13, 16, 13), box(4, 0, 4, 12, 16, 12),
            Shapes.or(box(5, 0, 5, 11, 6, 11), box(6, 6, 6, 10, 11, 10), box(7, 11, 7, 9, 16, 9))};

    public RitualObeliskBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(PART, Part.BASE).setValue(LOOK, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART, LOOK);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(PART).ordinal()];
    }

    @Override
    protected net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
        return net.minecraft.world.level.block.RenderShape.INVISIBLE; // drawn by the altar's renderer (client/ritual/RitualAltarRenderer)
    }
}
