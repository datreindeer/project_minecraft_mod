package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mechanical.worldgen.Deep;

import java.util.Optional;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.structures.NetherFortressStructure;

/**
 * The Nether Fortress in the deep overworld's Underworld (it replaces the Nether): vanilla checks its biome at y 64 and
 * moves its pieces to y 48..70 (16-38 above the Nether's lava sea at 32). In a world down to {@link Deep#BOTTOM} the biome
 * is checked down in the caverns and the pieces go the same distance above the Underworld's lava sea
 * ({@link Deep#FORTRESS_LOW}..{@link Deep#FORTRESS_HIGH}). The Nether dimension itself (min y 0) is left alone.
 */
@Mixin(NetherFortressStructure.class)
public abstract class NetherFortressDepthMixin {
    @Inject(method = "findGenerationPoint", at = @At("RETURN"), cancellable = true)
    private void mechanical$underworldBiome(Structure.GenerationContext context, CallbackInfoReturnable<Optional<Structure.GenerationStub>> cir) {
        if (context.heightAccessor().getMinY() != Deep.BOTTOM) return;
        cir.setReturnValue(cir.getReturnValue().map(stub -> new Structure.GenerationStub(stub.position().atY(Deep.FORTRESS_LOW + 12), stub.generator())));
    }

    @WrapOperation(method = "generatePieces", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/structure/pieces/StructurePiecesBuilder;moveInsideHeights(Lnet/minecraft/util/RandomSource;II)V"))
    private static void mechanical$underworldHeights(StructurePiecesBuilder builder, RandomSource random, int low, int high, Operation<Void> original,
            @Local(argsOnly = true) Structure.GenerationContext context) {
        boolean deep = context.heightAccessor().getMinY() == Deep.BOTTOM;
        original.call(builder, random, deep ? Deep.FORTRESS_LOW : low, deep ? Deep.FORTRESS_HIGH : high);
    }
}
