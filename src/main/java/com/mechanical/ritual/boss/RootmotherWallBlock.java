package com.mechanical.ritual.boss;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Blighted Root Wall: the Rootmother's maze walls (Level III, phase 2). It withers by itself {@link Rootmother#WALL_LIFE} ticks after it rose. */
public class RootmotherWallBlock extends Block {
    public RootmotherWallBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!level.isClientSide()) level.scheduleTick(pos, this, Rootmother.WALL_LIFE);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.levelEvent(2001, pos, Block.getId(state)); // the break particles and sound
        level.removeBlock(pos, false);
    }
}
