package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mechanical.worldgen.WardLine;

import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/**
 * Remembers each RandomState's seed by its compiled temperature sampler, which every climate sampler of it shares: the
 * biome source (MultiNoiseBiomeSourceMixin) gets only a sampler, and needs the seed's Old Ward line for The Wardens' Clearing.
 */
@Mixin(RandomState.class)
public abstract class RandomStateSeedMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void mechanical$noteSeed(HolderGetter<NormalNoise> noises, long seed, boolean useLegacyRandom, BlockState defaultBlock, int seaLevel,
            NoiseRouter router, CallbackInfo ci) {
        WardLine.noteSeed(((RandomState) (Object) this).getSampler(router.temperature()), seed);
    }
}
