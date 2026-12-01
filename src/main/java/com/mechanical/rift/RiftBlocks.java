package com.mechanical.rift;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import com.mechanical.Mechanical;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The Rift's blocks (docs/corrupt-dimension-plan.md phase 3): the brick set of its ruins and the Black Keep, its ground,
 * and what is strewn over them. Inside the Rift nothing can be broken (rift/Rift), and none of them is made or found in
 * the overworld. Textures, models, lang and tags: scripts/gen_rift_blocks.py, drawn by the same code as the concept
 * pictures (scripts/draw_rift_blocks.py).
 */
public final class RiftBlocks {
    /** Every block here, in the order they are listed. */
    public static final List<DeferredBlock<? extends Block>> ALL = new ArrayList<>();

    private static <B extends Block> DeferredBlock<B> block(String name, Function<Properties, B> factory, Supplier<Properties> props) {
        DeferredBlock<B> block = Mechanical.BLOCKS.registerBlock(name, factory, p -> props.get());
        ALL.add(block);
        return block;
    }

    private static Supplier<Properties> stone(MapColor colour, int light) {
        return () -> Properties.of().mapColor(colour).strength(3.0F, 9.0F).sound(SoundType.DEEPSLATE_BRICKS)
                .pushReaction(PushReaction.IMMOVEABLE).lightLevel(s -> light);
    }

    private static Supplier<Properties> soft(SoundType sound, int light) {
        return () -> Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.0F).sound(sound).lightLevel(s -> light);
    }

    /** Thin things you can see round and past: no suffocation, no hiding of the faces next to them. */
    private static Supplier<Properties> thin(SoundType sound, int light, boolean solid) {
        return () -> {
            Properties p = Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.5F).sound(sound).noOcclusion()
                    .lightLevel(s -> light).pushReaction(PushReaction.IMMOVEABLE);
            return solid ? p : p.noCollision();
        };
    }

    private static DeferredBlock<Block> cube(String name, MapColor colour, int light) {
        return block(name, Block::new, stone(colour, light));
    }

    static {
        // the ground
        block("rift_ashstone", Block::new, stone(MapColor.COLOR_BLACK, 0));
        block("rift_ash", Block::new, soft(SoundType.SAND, 0));
        cube("ember_fissure", MapColor.COLOR_BLACK, 6);
        cube("rift_strata", MapColor.COLOR_BLACK, 0);
        block("charred_deadwood", RotatedPillarBlock::new, soft(SoundType.WOOD, 0));
    }

    // the brick set
    public static final DeferredBlock<Block> RIFTBRICK = cube("riftbrick", MapColor.COLOR_BLACK, 0);
    public static final DeferredBlock<Block> TRIMSTONE = cube("rift_trimstone", MapColor.TERRACOTTA_GRAY, 0);
    public static final DeferredBlock<Block> SHINGLES = cube("bloodslate_shingles", MapColor.CRIMSON_NYLIUM, 0);

    static {
        cube("cracked_riftbrick", MapColor.COLOR_BLACK, 0);
        cube("bleeding_riftbrick", MapColor.COLOR_BLACK, 3);
        cube("chiseled_riftbrick", MapColor.COLOR_BLACK, 0);
        cube("rune_riftbrick", MapColor.COLOR_RED, 7);
        cube("riftbrick_tiles", MapColor.COLOR_BLACK, 0);
        cube("sooted_riftbrick", MapColor.COLOR_BLACK, 0);
        cube("damp_riftbrick", MapColor.COLOR_RED, 0);
        cube("ashen_riftbrick", MapColor.COLOR_GRAY, 0);
        cube("banded_riftbrick", MapColor.COLOR_BLACK, 0);
        cube("riftbrick_arcade", MapColor.COLOR_BLACK, 0);
        cube("riftstone_ashlar", MapColor.COLOR_BLACK, 0);
        cube("bloodstone_brick", MapColor.NETHER, 0);
        cube("watcher_stone", MapColor.TERRACOTTA_GRAY, 0);
        cube("old_gilt", MapColor.GOLD, 0);
        cube("rift_cobbles", MapColor.COLOR_GRAY, 0);
        cube("eye_mosaic", MapColor.COLOR_RED, 3);
        cube("eyevein_stone", MapColor.COLOR_BLACK, 3);
        cube("rift_void", MapColor.COLOR_BLACK, 0);
        cube("rift_bone", MapColor.SAND, 0);
        cube("rune_steel", MapColor.COLOR_BLACK, 7);
        cube("rift_iron", MapColor.METAL, 0);
        cube("rift_steel", MapColor.METAL, 0);
        cube("tarnished_bronze", MapColor.TERRACOTTA_ORANGE, 0);
        // what makes the great eyes and the watchers' gaze
        cube("ember_glass", MapColor.FIRE, 15);
        cube("eye_core", MapColor.COLOR_YELLOW, 15);
        cube("eye_flame", MapColor.COLOR_ORANGE, 13);
        cube("eye_rim", MapColor.COLOR_RED, 9);
        block("blood_glass", RiftShapes.GlassBlock::new, stone(MapColor.COLOR_RED, 11));
        block("riftbrick_pillar", RotatedPillarBlock::new, stone(MapColor.COLOR_BLACK, 0));
        block("rift_limb", RiftShapes.LimbBlock::new, thin(SoundType.WOOD, 0, true));
        block("rift_branch", RiftShapes.BranchBlock::new, thin(SoundType.WOOD, 0, true));

        // shapes
        stairs("riftbrick_stairs", RIFTBRICK);
        block("riftbrick_slab", SlabBlock::new, stone(MapColor.COLOR_BLACK, 0));
        block("riftbrick_wall", WallBlock::new, stone(MapColor.COLOR_BLACK, 0));
        stairs("rift_trimstone_stairs", TRIMSTONE);
        block("rift_trimstone_slab", SlabBlock::new, stone(MapColor.TERRACOTTA_GRAY, 0));
        block("rift_trimstone_wall", WallBlock::new, stone(MapColor.TERRACOTTA_GRAY, 0));
        stairs("bloodslate_stairs", SHINGLES);
        block("bloodslate_slab", SlabBlock::new, stone(MapColor.CRIMSON_NYLIUM, 0));
        block("rift_grate", IronBarsBlock::new, thin(SoundType.IRON, 0, true));
        block("rift_chain", ChainBlock::new, thin(SoundType.CHAIN, 0, true));
        block("blood_lantern", LanternBlock::new, thin(SoundType.LANTERN, 15, true));

        // fittings and what lies strewn about
        block("eye_sconce", p -> new RiftShapes.DecorBlock(p, 3, 3, 0, 13, 13, 3), thin(SoundType.IRON, 14, false));
        block("watch_beacon", p -> new RiftShapes.DecorBlock(p, 1, 0, 1, 15, 16, 15), thin(SoundType.IRON, 15, true));
        block("rift_candles", p -> new RiftShapes.DecorBlock(p, 2, 0, 2, 14, 14, 14), thin(SoundType.CANDLE, 9, false));
        block("rift_reliquary", RiftShapes.ReliquaryBlock::new, () -> Properties.of().mapColor(MapColor.COLOR_BLACK)
                .strength(-1.0F, 3600000.0F).noLootTable().noOcclusion().sound(SoundType.DEEPSLATE_BRICKS)
                .pushReaction(PushReaction.IMMOVEABLE).lightLevel(s -> s.getValue(RiftShapes.ReliquaryBlock.OPEN) ? 12 : 5));
        block("rift_skull", p -> new RiftShapes.DecorBlock(p, 3, 0, 3, 13, 9, 13), thin(SoundType.BONE_BLOCK, 0, false));
        block("rift_skull_pile", p -> new RiftShapes.DecorBlock(p, 1, 0, 1, 15, 12, 15), thin(SoundType.BONE_BLOCK, 0, false));
        block("rift_rubble", p -> new RiftShapes.DecorBlock(p, 1, 0, 1, 15, 5, 15), thin(SoundType.GRAVEL, 0, false));
        block("blood_crystal", p -> new RiftShapes.DecorBlock(p, 2, 0, 2, 14, 15, 14), thin(SoundType.AMETHYST_CLUSTER, 10, true));
        block("ember_cap", p -> new RiftShapes.DecorBlock(p, 2, 0, 2, 14, 12, 14), thin(SoundType.FUNGUS, 8, false));
        block("ash_thorn", p -> new RiftShapes.DecorBlock(p, 2, 0, 2, 14, 14, 14), thin(SoundType.GRASS, 0, false));
        block("rift_gibbet", p -> new RiftShapes.DecorBlock(p, 0, 0, 0, 16, 16, 16), thin(SoundType.IRON, 0, true));
        block("bone_fang", RiftShapes.FangBlock::new, thin(SoundType.BONE_BLOCK, 0, true));
        block("gore_vine", p -> new RiftShapes.DecorBlock(p, 0, 0, 0, 16, 16, 2), thin(SoundType.VINE, 0, false));
        block("eye_banner", RiftShapes.BannerBlock::new, thin(SoundType.WOOL, 0, false));
        block("rift_drape", RiftShapes.BannerBlock::new, thin(SoundType.WOOL, 0, false));
    }

    private static void stairs(String name, DeferredBlock<Block> of) {
        block(name, p -> new StairBlock(of.get().defaultBlockState(), p), () -> Properties.ofLegacyCopy(of.get()));
    }

    public static void init() {} // loads the class, so the blocks are registered in time

    private RiftBlocks() {}
}
