package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mechanical.worldgen.Deep;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

/**
 * Vanilla's global fluid (hardcoded): lava up to y -54 under every cave below it, the sea level's water above. In the deep
 * overworld (noise min_y {@link Deep#BOTTOM}) the lava moves down to the Underworld's lava sea: below
 * {@link Deep#UNDERWORLD_TOP} the global fluid is lava up to {@link Deep#LAVA_LEVEL} (so flooded aquifers there are lava
 * pools, never water), above it the sea's water as for any cave above -54 before.
 */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class DeepFluidPickerMixin {
    @Inject(method = "createFluidPicker", at = @At("HEAD"), cancellable = true)
    private static void mechanical$deepFluid(NoiseGeneratorSettings settings, CallbackInfoReturnable<Aquifer.FluidPicker> cir) {
        if (settings.noiseSettings().minY() != Deep.BOTTOM) return;
        Aquifer.FluidStatus lava = new Aquifer.FluidStatus(Deep.LAVA_LEVEL, Blocks.LAVA.defaultBlockState());
        Aquifer.FluidStatus sea = new Aquifer.FluidStatus(settings.seaLevel(), settings.defaultFluid());
        cir.setReturnValue((x, y, z) -> y < Deep.UNDERWORLD_TOP ? lava : sea);
    }
}
