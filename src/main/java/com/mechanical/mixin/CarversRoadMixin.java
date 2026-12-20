package com.mechanical.mixin;

import java.util.function.Function;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.mechanical.worldgen.RoadKeep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;

/**
 * Caves and ravines are carved after the roads are planned (from the seed) and before they are drawn, and the planner
 * cannot see them: a ravine across a road left it hanging over a hole or standing on a wall of stone down to the bottom,
 * one beside it took half its width. Here the carving mask is applied through a filter that leaves the ground under a
 * road and its verge whole (RoadKeep.carving): a ravine passes deep under a road or stops short of it.
 */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class CarversRoadMixin {
    @ModifyArg(method = "generateCarvers", index = 7, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/NoiseBasedChunkGenerator;applyCarvingMask(Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/chunk/CarvingMask;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/levelgen/material/rule/MaterialRule;Lnet/minecraft/world/level/levelgen/WorldGenerationContext;Lnet/minecraft/world/level/levelgen/NoiseChunk;Ljava/util/function/Function;Lnet/minecraft/world/level/chunk/CarvingMask$Filter;)V"))
    private CarvingMask.Filter mechanical$roadsStayWhole(ChunkAccess chunk, CarvingMask mask, RandomState randomState, MaterialRule materialRule,
            WorldGenerationContext context, NoiseChunk noiseChunk, Function<BlockPos, Holder<Biome>> biomeGetter, CarvingMask.Filter filter) {
        return RoadKeep.carving(chunk.getPos(), randomState, filter);
    }
}
