package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/**
 * A small wild orchard (docs/fun-biomes-plan.md step 1): one kind of fruit tree in loose rows on open, level ground with
 * flowers between them. Placed by scripts/gen_orchards.py; {@code /place feature mechanical:orchard_<tree>} by hand.
 */
record OrchardFeature(Identifier tree) implements Feature {
    static final MapCodec<OrchardFeature> CODEC = Identifier.CODEC.fieldOf("tree").xmap(OrchardFeature::new, OrchardFeature::tree);
    /** 3 × 3 trees, this far apart so the rows read; with the crowns that stays inside the chunks a feature may write to. */
    private static final int SPACING = 8, MIN_SPOTS = 6, MAX_STEP = 3;
    private static final Block[] FLOWERS = {Blocks.DANDELION, Blocks.POPPY, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.AZURE_BLUET};

    @Override
    public MapCodec<OrchardFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        // from the middle of the chunk: from its edge the crowns reach past what a feature may write during worldgen
        origin = surface(level, (origin.getX() & ~15) + 8, (origin.getZ() & ~15) + 8);
        List<BlockPos> spots = new ArrayList<>();
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                BlockPos at = surface(level, origin.getX() - 8 + col * SPACING + random.nextInt(2), origin.getZ() - 8 + row * SPACING + random.nextInt(2));
                if (Math.abs(at.getY() - origin.getY()) <= MAX_STEP && soil(level.getBlockState(at.below()))) spots.add(at);
            }
        }
        // no half orchards on cliffs, beaches or bare rock
        if (spots.size() < MIN_SPOTS) return false;
        var feature = level.registryAccess().lookupOrThrow(Registries.FEATURE).getValue(tree);
        if (feature == null) return false;
        boolean any = false;
        for (BlockPos at : spots) any |= feature.place(level, generator, random, at);
        if (!any) return false;
        for (int i = 0; i < 60; i++) {
            BlockPos at = surface(level, origin.getX() - 11 + random.nextInt(23), origin.getZ() - 11 + random.nextInt(23));
            Block flower = FLOWERS[random.nextInt(FLOWERS.length)];
            if (level.getBlockState(at).isAir() && flower.defaultBlockState().canSurvive(level, at)) level.setBlock(at, flower.defaultBlockState(), 2);
        }
        return true;
    }

    private static BlockPos surface(WorldGenLevel level, int x, int z) {
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    private static boolean soil(BlockState ground) {
        return ground.is(BlockTags.SUBSTRATE_OVERWORLD) || ground.is(BlockTags.SAND) || ground.is(BlockTags.TERRACOTTA);
    }
}
