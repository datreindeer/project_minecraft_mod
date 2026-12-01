package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mechanical.worldgen.Deep;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.BelowZeroRetrogen;

/**
 * Vanilla's below-zero retrogen, retargeted from y -64..0 (1.18) to our {@link Deep#RETROGEN_HEIGHT}: the old bedrock floor
 * (y -64..-60) becomes Deep Rock, and the new depth takes its biomes from the noise (the Underworld's nether biomes) instead
 * of copying the old chunk's y-0 biome.
 */
@Mixin(BelowZeroRetrogen.class)
public abstract class BelowZeroRetrogenMixin {
    @Inject(method = "replaceOldBedrock", at = @At("HEAD"), cancellable = true)
    private static void mechanical$oldFloor(ProtoChunk chunk, CallbackInfo ci) {
        if (chunk.getMinY() != Deep.BOTTOM) return;
        ci.cancel();
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = Deep.OLD_BOTTOM; y <= Deep.OLD_BOTTOM + 4; y++)
            for (int x = 0; x < 16; x++)
                for (int z = 0; z < 16; z++)
                    if (chunk.getBlockState(pos.set(x0 + x, y, z0 + z)).is(Blocks.BEDROCK)) chunk.setBlockState(pos, Deep.DEEP_ROCK.get().defaultBlockState());
    }

    @Inject(method = "getBiomeResolver", at = @At("HEAD"), cancellable = true)
    private static void mechanical$noiseBiomes(BiomeResolver resolver, ChunkAccess chunk, CallbackInfoReturnable<BiomeResolver> cir) {
        if (chunk.getMinY() == Deep.BOTTOM) cir.setReturnValue(resolver);
    }
}
