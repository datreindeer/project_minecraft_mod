package com.mechanical.ritual;

import java.util.function.Supplier;

import com.mechanical.Mechanical;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The Ritual Circle's blocks (docs/ritual-circles-plan.md phase 1), one set in the Rift's look: black stone, bloodstone,
 * glowing fissures and rune stones on the floor, the four-block obelisks, braziers and the altar (whose block entity
 * keeps the circle's level, biome group, who has used it up and whether a ritual runs). Per-group tints come with
 * worldgen (phase 8). None drops anything: a circle is not a quarry. A won ritual leaves a Ritual Cache by the altar
 * (phase 5, {@link RitualCacheBlockEntity}). Assets and lang: scripts/gen_ritual_blocks.py.
 */
public final class RitualBlocks {
    private static Supplier<Properties> stone(MapColor colour, int light) {
        return () -> Properties.of().mapColor(colour).strength(3.0F, 9.0F).sound(SoundType.DEEPSLATE_BRICKS).noLootTable()
                .requiresCorrectToolForDrops().lightLevel(s -> light);
    }

    private static DeferredBlock<Block> cube(String name, MapColor colour, int light) {
        return Mechanical.BLOCKS.registerBlock(name, Block::new, p -> stone(colour, light).get());
    }

    public static final DeferredBlock<Block> STONE = cube("ritual_stone", MapColor.COLOR_BLACK, 0);
    public static final DeferredBlock<Block> BLOODSTONE = cube("ritual_bloodstone", MapColor.CRIMSON_NYLIUM, 0);
    public static final DeferredBlock<RitualProps.Glow> FISSURE = Mechanical.BLOCKS.registerBlock("ritual_fissure", RitualProps.Glow::new,
            p -> stone(MapColor.COLOR_BLACK, 6).get());
    public static final DeferredBlock<RitualProps.Glow> RUNE_STONE = Mechanical.BLOCKS.registerBlock("ritual_rune_stone", RitualProps.Glow::new,
            p -> stone(MapColor.COLOR_BLACK, 5).get());
    /** The floor inside the ash edge, one carved picture (RitualProps.Floor): a dim light all over it, its cracks and glyphs glowing. */
    public static final DeferredBlock<RitualProps.Floor> FLOOR = Mechanical.BLOCKS.registerBlock("ritual_floor", RitualProps.Floor::new,
            p -> stone(MapColor.COLOR_BLACK, 4).get());
    public static final DeferredBlock<Block> ASH = Mechanical.BLOCKS.registerBlock("ritual_ash", Block::new,
            p -> Properties.of().mapColor(MapColor.COLOR_GRAY).strength(0.8F).sound(SoundType.SAND).noLootTable());
    public static final DeferredBlock<RitualObeliskBlock> OBELISK = Mechanical.BLOCKS.registerBlock("ritual_obelisk", RitualObeliskBlock::new,
            p -> stone(MapColor.COLOR_BLACK, 7).get().noOcclusion().pushReaction(PushReaction.IMMOVEABLE));
    public static final DeferredBlock<RitualProps.GlowDecor> BRAZIER = Mechanical.BLOCKS.registerBlock("ritual_brazier",
            p -> new RitualProps.GlowDecor(p, true, 2, 0, 2, 14, 12, 14),
            p -> stone(MapColor.COLOR_BLACK, 15).get().noOcclusion().sound(SoundType.IRON).pushReaction(PushReaction.IMMOVEABLE));
    /** Unbreakable: it keeps who has used the circle up. */
    public static final DeferredBlock<RitualAltarBlock> ALTAR = Mechanical.BLOCKS.registerBlock("ritual_altar", RitualAltarBlock::new,
            p -> Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1.0F, 3600000.0F).noLootTable().noOcclusion()
                    .sound(SoundType.DEEPSLATE_BRICKS).pushReaction(PushReaction.IMMOVEABLE).lightLevel(s -> 9));
    public static final Supplier<BlockEntityType<RitualAltarBlockEntity>> ALTAR_ENTITY = Mechanical.BLOCK_ENTITIES.register("ritual_altar",
            () -> new BlockEntityType<>(RitualAltarBlockEntity::new, ALTAR.get()));
    /** Unbreakable too: it holds other players' rewards. It goes by itself once every share is taken. */
    public static final DeferredBlock<RitualCacheBlock> CACHE = Mechanical.BLOCKS.registerBlock("ritual_cache", RitualCacheBlock::new,
            p -> Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1.0F, 3600000.0F).noLootTable().noOcclusion()
                    .sound(SoundType.DEEPSLATE_BRICKS).pushReaction(PushReaction.IMMOVEABLE).lightLevel(s -> 5));
    public static final Supplier<BlockEntityType<RitualCacheBlockEntity>> CACHE_ENTITY = Mechanical.BLOCK_ENTITIES.register("ritual_cache",
            () -> new BlockEntityType<>(RitualCacheBlockEntity::new, CACHE.get()));

    // the look pass: the stepped dais round the altar (risers and rounded corners, facing out), and the dressing (RitualProps)
    private static DeferredBlock<RitualProps.GlowDecor> dais(String name, int height) {
        return Mechanical.BLOCKS.registerBlock(name, p -> new RitualProps.GlowDecor(p, false, 0, 0, 0, 16, height, 16),
                p -> stone(MapColor.COLOR_BLACK, 0).get().noOcclusion());
    }

    public static final DeferredBlock<RitualProps.GlowDecor> DAIS_STEP = dais("ritual_dais_step", 6), DAIS_STEP_CORNER = dais("ritual_dais_step_corner", 6),
            DAIS = dais("ritual_dais", 12), DAIS_CORNER = dais("ritual_dais_corner", 12);
    public static final DeferredBlock<RitualProps.Drift> DRIFT = Mechanical.BLOCKS.registerBlock("ritual_drift", RitualProps.Drift::new,
            p -> Properties.of().mapColor(MapColor.COLOR_GRAY).strength(0.4F).sound(SoundType.SAND).noLootTable().noOcclusion());
    public static final DeferredBlock<RitualProps.Ruin> RUIN = Mechanical.BLOCKS.registerBlock("ritual_ruin", RitualProps.Ruin::new,
            p -> stone(MapColor.COLOR_BLACK, 0).get().noOcclusion());
    public static final DeferredBlock<RitualProps.Relic> RELIC = Mechanical.BLOCKS.registerBlock("ritual_relic", RitualProps.Relic::new,
            p -> stone(MapColor.COLOR_GRAY, 0).get().noOcclusion());

    public static void init() {} // loads the class, so the blocks are registered in time

    private RitualBlocks() {}
}
