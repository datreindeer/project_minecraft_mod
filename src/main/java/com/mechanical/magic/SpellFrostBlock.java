package com.mechanical.magic;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.FrostedIceBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Water frozen by Frost Nova. Vanilla's frosted ice only melts in light, so in a cave or at night it would stay for good; this
 * one always thaws back to water, 6-12 seconds after the spell. The timer is a block tick, saved with the chunk.
 */
public class SpellFrostBlock extends FrostedIceBlock {
    public SpellFrostBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(AGE) == MAX_AGE) {
            melt(state, level, pos);
            return;
        }
        level.setBlock(pos, state.cycle(AGE), 2);
        level.scheduleTick(pos, this, Mth.nextInt(random, 20, 40));
    }
}
