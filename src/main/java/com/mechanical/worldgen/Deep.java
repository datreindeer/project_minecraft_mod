package com.mechanical.worldgen;

import static com.mechanical.Mechanical.BLOCKS;
import static com.mechanical.Mechanical.ITEMS;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The deep world (docs/caves-upgrade-plan.md, fas 5-7): the overworld goes down to {@link #BOTTOM}. Deep Rock from
 * {@link #DEEP_ROCK_TOP}, the old bedrock floor at {@link #OLD_BOTTOM} gone, the Underworld (nether biomes, cavern halls)
 * below {@link #UNDERWORLD_TOP} with a lava sea at {@link #LAVA_LEVEL}. It replaces the Nether (DimensionLock keeps
 * Nether portals dark). Terrain, biomes and rules are data (scripts/gen_deep.py, the Deep Rock family in StoneFamilies);
 * Java: the global fluid level (DeepFluidPickerMixin), the Fortress's height (NetherFortressDepthMixin), flat worlds
 * kept at the old bottom ({@link #flatLayers}), retrogen of chunks saved before the world was deepened
 * (DeepRetrogenMixin, {@link #markForRetrogen}), and the Underworld's glow (client CaveDarkness). (A client cull at the band was
 * measured and dropped: vanilla's occlusion graph already stops at solid rock, docs/caves-upgrade-plan.md fas 7.)
 */
public final class Deep {
    public static final int BOTTOM = -256, OLD_BOTTOM = -64, DEEP_ROCK_TOP = -56, UNDERWORLD_TOP = -80, LAVA_LEVEL = -220;
    /** The Nether Fortress's band: as far above the lava sea as vanilla's y 48..70 is above the Nether's (32). */
    public static final int FORTRESS_LOW = LAVA_LEVEL + 16, FORTRESS_HIGH = LAVA_LEVEL + 38;

    /** Is this a world deepened to {@link #BOTTOM} (the overworld with this mod's data)? */
    public static boolean deep(LevelHeightAccessor level) {
        return level.getMinY() == BOTTOM;
    }

    /** In the Underworld: a deep world, below {@link #UNDERWORLD_TOP}. */
    public static boolean inUnderworld(LevelHeightAccessor level, double y) {
        return deep(level) && y < UNDERWORLD_TOP;
    }

    /** A superflat world's layers (bottom first; null = air), lifted to start at the old bottom in a deep world. */
    public static java.util.List<net.minecraft.world.level.block.state.BlockState> flatLayers(
            java.util.List<net.minecraft.world.level.block.state.BlockState> layers, LevelHeightAccessor level) {
        if (!deep(level)) return layers;
        java.util.List<net.minecraft.world.level.block.state.BlockState> lifted = new java.util.ArrayList<>(java.util.Collections.nCopies(OLD_BOTTOM - BOTTOM, null));
        lifted.addAll(layers);
        return lifted;
    }

    /** Black, very hard stone of the band between the caves and the Underworld; needs an Iron Pickaxe (tag needs_iron_tool). */
    public static final DeferredBlock<Block> DEEP_ROCK = BLOCKS.registerSimpleBlock("deep_rock", p -> p
            .mapColor(MapColor.COLOR_BLACK).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops()
            .strength(12.0F, 12.0F).sound(SoundType.DEEPSLATE));
    public static final DeferredItem<BlockItem> DEEP_ROCK_ITEM = ITEMS.registerSimpleBlockItem("deep_rock", DEEP_ROCK);

    /** Height the retrogen fills under an old chunk: from the new bottom up to just under the old one. */
    public static final LevelHeightAccessor RETROGEN_HEIGHT = LevelHeightAccessor.create(BOTTOM, OLD_BOTTOM - BOTTOM);

    /**
     * An overworld chunk saved while the world began at {@link #OLD_BOTTOM} ("yPos" -4), loaded into the deeper world: the
     * same rewrite vanilla's 1.18 data fixer (ChunkHeightAndBiomeFix) did for y 0 -> -64. A finished chunk restarts as
     * "empty" with a below_zero_retrogen marker, so it runs every generation step again but may only write below the old
     * bottom ({@link #RETROGEN_HEIGHT}); everything above, blocks, block entities and structures, stays. Light is redone,
     * heightmaps re-prime themselves (their packed size differs). A chunk saved before its noise step has no blocks yet and
     * just starts over. Chunks of a world that is not noise-generated (superflat) are left as they are. Returns whether the
     * tag was changed.
     */
    public static boolean markForRetrogen(LevelHeightAccessor level, CompoundTag tag) {
        if (level.getMinY() != BOTTOM || tag.getIntOr("yPos", 0) != OLD_BOTTOM >> 4 || tag.contains("below_zero_retrogen")) return false;
        // only worlds whose terrain goes down too: an old superflat chunk (or amplified, any generator not on our deep
        // noise settings) keeps its old bottom and the air under it, like the new chunks beside it (flatLayers)
        if (level instanceof net.minecraft.server.level.ServerLevel server && !deepTerrain(server.getChunkSource().getGenerator())) return false;
        String status = tag.getStringOr("Status", "");
        if (status.isEmpty() || status.equals("minecraft:empty")) return false;
        tag.putInt("yPos", BOTTOM >> 4);
        if (EARLY.contains(status)) { // nothing generated yet: start over at the new height
            tag.putString("Status", "minecraft:empty");
            tag.remove("sections");
            return true;
        }
        CompoundTag retro = new CompoundTag();
        retro.putString("target_status", status.equals("minecraft:full") ? "minecraft:spawn" : status);
        tag.put("below_zero_retrogen", retro);
        tag.putString("Status", "minecraft:empty");
        tag.putBoolean("isLightOn", false);
        // post-processing lists are per section index, counted from the bottom: shift them up by the new sections
        tag.getList("PostProcessing").ifPresent(list -> {
            for (int i = 0; i < (OLD_BOTTOM - BOTTOM) >> 4; i++) list.add(0, new ListTag());
        });
        return true;
    }

    /** Does this generator make terrain down to {@link #BOTTOM} (noise settings of this mod's deep overworld)? */
    public static boolean deepTerrain(net.minecraft.world.level.chunk.ChunkGenerator generator) {
        return generator instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator noise
                && noise.generatorSettings().value().noiseSettings().minY() == BOTTOM;
    }

    private static final java.util.Set<String> EARLY = java.util.Set.of("minecraft:structure_starts", "minecraft:structure_references", "minecraft:biomes");

    public static void init() {}

    private Deep() {}
}
