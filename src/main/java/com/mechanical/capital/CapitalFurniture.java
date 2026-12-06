package com.mechanical.capital;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The castle's furniture: one block a piece, its model made by scripts/gen_castle_furniture.py (which also writes
 * {@link CapitalFurnitureList}). A piece faces the way its front looks and may have up to four {@link #PART}s: the
 * ends and middle of a long table, the head and foot of a bed, four tapestries.
 */
public final class CapitalFurniture {
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 3);
    private static final Map<String, DeferredBlock<Piece>> PIECES = new LinkedHashMap<>();

    static {
        for (CapitalFurnitureList.Def d : CapitalFurnitureList.DEFS)
            PIECES.put(d.name(), CapitalBlocks.block(d.name(), p -> new Piece(p, d), () -> {
                Properties p = Properties.of().mapColor(MapColor.WOOD).strength(1.5F, 3.0F).sound(SoundType.WOOD).noOcclusion().lightLevel(s -> d.light());
                return d.collide() ? p : p.noCollision();
            }));
    }

    static void init() {} // loads the class with CapitalBlocks, so the pieces are registered in time

    /** The piece {@code name} (without its "castle_" prefix), its front looking {@code facing}, in its given part. */
    static BlockState of(String name, Direction facing, int part) {
        DeferredBlock<Piece> b = PIECES.get("castle_" + name);
        if (b == null) throw new IllegalArgumentException("no furniture castle_" + name);
        return b.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, facing).setValue(PART, part);
    }

    public static final class Piece extends CapitalBlocks.Facing {
        private final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);

        Piece(Properties p, CapitalFurnitureList.Def d) {
            super(p);
            for (Direction f : Direction.Plane.HORIZONTAL) shapes.put(f, CapitalBlocks.CorbelBlock.turned(d.box(), f));
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, PART);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shapes.get(state.getValue(FACING));
        }
    }

    private CapitalFurniture() {}
}
