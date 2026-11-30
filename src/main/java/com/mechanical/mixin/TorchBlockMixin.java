package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.mechanical.Air;
import com.mechanical.Wind;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Torches get random ticks so the wind can blow them out on windy nights (Wind.torchTick; only plain torches react) and bad air can choke them (Air). */
@Mixin(TorchBlock.class)
public abstract class TorchBlockMixin extends BaseTorchBlock {
    protected TorchBlockMixin(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        Wind.torchTick(state, level, pos, random);
    }

    /** A torch placed in bad air gets a short fuse (Air.torchPlaced). */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (level instanceof ServerLevel server) Air.torchPlaced(state, server, pos);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        Air.torchFuse(state, level, pos);
    }
}
