package com.mechanical.ritual.worldgen;

import com.mechanical.Mechanical;
import com.mechanical.ritual.Ritual;
import com.mechanical.ritual.RitualBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * Each biome group's touch on the Rift-black circle (docs/ritual-circles-plan.md "Look", phase 8): two variant floor stones
 * mixed into the black stone (about a fifth and a tenth of it), and the ragged ash edge partly turned to the land's own
 * ground; past it the ash frays out mixed with the land's own drift (RitualCircle). The dark base stays; the theme is an accent. Art: scripts/gen_ritual_blocks.py.
 */
public final class RitualTints {
    private static DeferredBlock<Block> stone(String name, MapColor colour, int light) {
        return Mechanical.BLOCKS.registerBlock(name, Block::new, p -> Properties.of().mapColor(colour).strength(3.0F, 9.0F)
                .sound(SoundType.DEEPSLATE_BRICKS).noLootTable().requiresCorrectToolForDrops().lightLevel(s -> light));
    }

    public static final DeferredBlock<Block> RIMED = stone("ritual_rimed_stone", MapColor.ICE, 0);
    public static final DeferredBlock<Block> ICE_CRACKED = stone("ritual_ice_cracked_stone", MapColor.ICE, 0);
    public static final DeferredBlock<Block> SANDED = stone("ritual_sanded_stone", MapColor.SAND, 0);
    public static final DeferredBlock<Block> GLASS_FISSURE = stone("ritual_glass_fissure", MapColor.COLOR_ORANGE, 6);
    public static final DeferredBlock<Block> MOSSY = stone("ritual_mossy_stone", MapColor.COLOR_GREEN, 0);
    public static final DeferredBlock<Block> FUNGAL = stone("ritual_fungal_stone", MapColor.COLOR_BROWN, 0);
    public static final DeferredBlock<Block> MUD_STAINED = stone("ritual_mud_stained_stone", MapColor.COLOR_BROWN, 0);
    public static final DeferredBlock<Block> PUDDLED = stone("ritual_puddled_stone", MapColor.WATER, 0);
    public static final DeferredBlock<Block> SLATE = stone("ritual_slate", MapColor.DEEPSLATE, 0);
    public static final DeferredBlock<Block> MOSSY_SLATE = stone("ritual_mossy_slate", MapColor.DEEPSLATE, 0);
    public static final DeferredBlock<Block> CHALKED = stone("ritual_chalked_stone", MapColor.QUARTZ, 0);
    public static final DeferredBlock<Block> BONE_STREWN = stone("ritual_bone_strewn_stone", MapColor.QUARTZ, 0);

    public static void init() {} // loads the class, so the blocks are registered in time

    /** The group's two floor variants: the common one, the rarer one. */
    public static DeferredBlock<Block>[] variants(Ritual.Group group) {
        @SuppressWarnings("unchecked")
        DeferredBlock<Block>[] v = switch (group) {
            case COLD -> new DeferredBlock[] {RIMED, ICE_CRACKED};
            case SAND -> new DeferredBlock[] {SANDED, GLASS_FISSURE};
            case FOREST -> new DeferredBlock[] {MOSSY, FUNGAL};
            case SWAMP -> new DeferredBlock[] {MUD_STAINED, PUDDLED};
            case MOUNTAIN -> new DeferredBlock[] {SLATE, MOSSY_SLATE};
            case PLAINS -> new DeferredBlock[] {CHALKED, BONE_STREWN};
        };
        return v;
    }

    /** 0..1 from the position alone, so every chunk's slice of a circle agrees. */
    private static float roll(BlockPos pos, int salt) {
        return (Mth.getSeed(pos.getX(), pos.getY() + salt * 31, pos.getZ()) >>> 20 & 1023) / 1024F;
    }

    /** The floor block for a black-stone spot. */
    public static BlockState floor(Ritual.Group group, BlockPos pos) {
        float r = roll(pos, 1);
        DeferredBlock<Block>[] v = variants(group);
        return (r < 0.2F ? v[0] : r < 0.3F ? v[1] : RitualBlocks.STONE).get().defaultBlockState();
    }

    /** The ash edge's block: here and there the land's own ground instead. */
    public static BlockState edge(Ritual.Group group, BlockPos pos) {
        if (roll(pos, 2) >= 0.35F) return RitualBlocks.ASH.get().defaultBlockState();
        return (switch (group) {
            case COLD -> Blocks.SNOW_BLOCK;
            case SAND -> Blocks.SAND;
            case FOREST -> Blocks.ROOTED_DIRT;
            case SWAMP -> Blocks.MUD;
            case MOUNTAIN -> Blocks.GRAVEL;
            case PLAINS -> Blocks.CALCITE;
        }).defaultBlockState();
    }

    /** The land's own drift mixed into the ash that frays off the circle's edge, or null: ash only. */
    public static com.mechanical.ritual.RitualProps.Drift.@org.jspecify.annotations.Nullable Look drift(Ritual.Group group) {
        return switch (group) {
            case COLD -> com.mechanical.ritual.RitualProps.Drift.Look.SNOW;
            case SAND -> com.mechanical.ritual.RitualProps.Drift.Look.SAND;
            case FOREST -> null;
            case SWAMP -> com.mechanical.ritual.RitualProps.Drift.Look.MUD;
            case MOUNTAIN -> com.mechanical.ritual.RitualProps.Drift.Look.SCREE;
            case PLAINS -> com.mechanical.ritual.RitualProps.Drift.Look.CHALK;
        };
    }

    private RitualTints() {}
}
