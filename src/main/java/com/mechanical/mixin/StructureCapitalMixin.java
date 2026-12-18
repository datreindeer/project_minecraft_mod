package com.mechanical.mixin;

import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mechanical.worldgen.CapitalSite;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * Every structure, the mod's and vanilla's, keeps clear of the Capital (CapitalSite.allows): one check where all of them
 * are started, so none stands inside its wall or is cut by it, and the road network (which starts them the same way)
 * never leads a road to one that is not there.
 */
@Mixin(Structure.class)
public abstract class StructureCapitalMixin {
    @Inject(method = "generate", at = @At("RETURN"), cancellable = true)
    private void mechanical$clearOfCapital(Holder<Structure> selected, ResourceKey<Level> dimension, RegistryAccess registryAccess,
            ChunkGenerator chunkGenerator, BiomeSource biomeSource, Climate.Sampler climateSampler, RandomState randomState,
            StructureTemplateManager structureTemplateManager, long seed, ChunkPos sourceChunkPos, int references, LevelHeightAccessor heightAccessor,
            Predicate<Holder<Biome>> validBiome, CallbackInfoReturnable<StructureStart> cir) {
        StructureStart start = cir.getReturnValue();
        if (start.isValid() && !CapitalSite.allows(dimension, seed, selected, start)) cir.setReturnValue(StructureStart.INVALID_START);
    }
}
