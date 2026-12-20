package com.mechanical.ritual;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The circle's altar in the middle of its dais: a pillar and a wide basin of blood, the Eye over it. Right-click opens the ritual's screen. */
public class RitualAltarBlock extends Block implements EntityBlock {
    /** The dais top it stands flush with, the pillar, the bowl (which reaches up into the block over it). */
    private static final VoxelShape SHAPE = Shapes.or(box(0, 0, 0, 16, 12, 16), box(3.5, 12, 3.5, 12.5, 26, 12.5), box(0, 26, 0, 16, 32, 16));

    public RitualAltarBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(RitualProps.GLOW, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(RitualProps.GLOW); // the slot and the bowl glow in the circle's colour
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RitualAltarBlockEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() || type != RitualBlocks.ALTAR_ENTITY.get() ? null
                : (BlockEntityTicker<T>) (BlockEntityTicker<RitualAltarBlockEntity>) (l, p, s, altar) -> altar.serverTick();
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof RitualAltarBlockEntity altar) Ritual.open(sp, altar);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
        return net.minecraft.world.level.block.RenderShape.INVISIBLE; // drawn by the altar's renderer (client/ritual/RitualAltarRenderer)
    }
}
