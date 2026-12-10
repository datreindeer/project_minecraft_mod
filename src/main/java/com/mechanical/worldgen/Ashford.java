package com.mechanical.worldgen;

import java.util.function.Supplier;

import com.mechanical.Mechanical;
import com.mojang.brigadier.arguments.IntegerArgumentType;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * Ashford, the burnt city inside the Old Ward (docs/warded-wood-ruins-plan.md §3): its blocks, the Ashford Chest
 * ({@link AshfordChest}) and {@code /structure ashford_house [x z]}, which builds one burnt house ({@link AshfordHouse}).
 * Data and textures: scripts/gen_ashford.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Ashford {
    /** A hewn beam burnt to scaly char: the posts and joists left standing when a house burns. */
    public static final DeferredBlock<RotatedPillarBlock> CHARRED_BEAM = Mechanical.BLOCKS.registerBlock("charred_beam", RotatedPillarBlock::new,
            p -> p.mapColor(MapColor.COLOR_BLACK).strength(2.0F).sound(SoundType.WOOD));
    /** Burnt floorboards: most charred through, some only scorched. */
    public static final DeferredBlock<Block> CHARRED_PLANKS = Mechanical.BLOCKS.registerBlock("charred_planks", Block::new,
            p -> p.mapColor(MapColor.COLOR_BLACK).strength(1.5F, 3.0F).sound(SoundType.WOOD));
    public static final DeferredBlock<SlabBlock> CHARRED_SLAB = Mechanical.BLOCKS.registerBlock("charred_slab", SlabBlock::new,
            p -> p.mapColor(MapColor.COLOR_BLACK).strength(1.5F, 3.0F).sound(SoundType.WOOD));
    public static final DeferredBlock<StairBlock> CHARRED_STAIRS = Mechanical.BLOCKS.registerBlock("charred_stairs",
            p -> new StairBlock(CHARRED_PLANKS.get().defaultBlockState(), p), p -> p.mapColor(MapColor.COLOR_BLACK).strength(1.5F, 3.0F).sound(SoundType.WOOD));
    /** A thin charred post (a fence): what stands of a burnt timber frame's studs and rails. */
    public static final DeferredBlock<FenceBlock> CHARRED_POST = Mechanical.BLOCKS.registerBlock("charred_post", FenceBlock::new,
            p -> p.mapColor(MapColor.COLOR_BLACK).strength(1.5F, 3.0F).sound(SoundType.WOOD));
    /** Fieldstone masonry blackened by the fire. */
    public static final DeferredBlock<Block> SOOTY_STONE = Mechanical.BLOCKS.registerBlock("sooty_stone", Block::new, Ashford::stone);
    public static final DeferredBlock<SlabBlock> SOOTY_STONE_SLAB = Mechanical.BLOCKS.registerBlock("sooty_stone_slab", SlabBlock::new, Ashford::stone);
    public static final DeferredBlock<StairBlock> SOOTY_STONE_STAIRS = Mechanical.BLOCKS.registerBlock("sooty_stone_stairs",
            p -> new StairBlock(SOOTY_STONE.get().defaultBlockState(), p), Ashford::stone);
    public static final DeferredBlock<Block> MOSSY_SOOTY_STONE = Mechanical.BLOCKS.registerBlock("mossy_sooty_stone", Block::new, Ashford::stone);
    /** Ash lying in layers like snow (1-8), in the burnt houses' floors; it never melts. */
    public static final DeferredBlock<AshLayerBlock> ASH_LAYER = Mechanical.BLOCKS.registerBlock("ash_layer", AshLayerBlock::new,
            p -> p.mapColor(MapColor.COLOR_LIGHT_GRAY).replaceable().forceSolidOff().strength(0.1F).sound(SoundType.SAND)
                    .isViewBlocking((s, l, pos, box) -> s.getValue(SnowLayerBlock.LAYERS) >= 8).pushReaction(PushReaction.POPPED));
    /** A chest that gives each player their own loot ({@link AshfordChest}); it cannot be broken in survival. */
    public static final DeferredBlock<AshfordChest> ASHFORD_CHEST = Mechanical.BLOCKS.registerBlock("ashford_chest", AshfordChest::new,
            p -> p.mapColor(MapColor.TERRACOTTA_BROWN).strength(-1.0F, 3600000.0F).sound(SoundType.WOOD).noLootTable());
    public static final Supplier<BlockEntityType<AshfordChest.Entity>> ASHFORD_CHEST_ENTITY = Mechanical.BLOCK_ENTITIES.register("ashford_chest",
            () -> new BlockEntityType<>(AshfordChest.Entity::new, ASHFORD_CHEST.get()));

    private static Block.Properties stone(Block.Properties p) {
        return p.mapColor(MapColor.COLOR_GRAY).requiresCorrectToolForDrops().strength(1.5F, 6.0F).sound(SoundType.STONE);
    }

    /** Ash that does not melt: a snow layer without the melting. */
    public static class AshLayerBlock extends SnowLayerBlock {
        public AshLayerBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {}

        @Override
        protected boolean isRandomlyTicking(BlockState state) {
            return false;
        }
    }

    public static void init() {}

    /** /structure ashford_house [x z]: one burnt house of Ashford, at x z or where the player stands (for the prototype and old worlds). */
    @SubscribeEvent
    static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("structure").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(AshfordTown.command())
                .then(Commands.literal("ashford_house")
                        .executes(ctx -> house(ctx.getSource(), BlockPos.containing(ctx.getSource().getPosition())))
                        .then(Commands.argument("x", IntegerArgumentType.integer(-29999000, 29999000))
                                .then(Commands.argument("z", IntegerArgumentType.integer(-29999000, 29999000))
                                        .executes(ctx -> house(ctx.getSource(), new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), 0,
                                                IntegerArgumentType.getInteger(ctx, "z"))))))));
    }

    private static int house(CommandSourceStack source, BlockPos at) {
        ServerLevel level = source.getLevel();
        if (level.dimension() != Level.OVERWORLD) {
            source.sendFailure(Component.literal("Ashford stands in the overworld"));
            return 0;
        }
        AshfordHouse.Built b = AshfordHouse.place(level, at.getX(), at.getZ(), BlockPos.asLong(at.getX(), 0, at.getZ()) ^ level.getSeed());
        source.sendSuccess(() -> Component.literal("Built a burnt house of Ashford at " + b.origin().toShortString() + " (" + b.width() + "x" + b.depth()
                + ", chest at " + b.chest().toShortString() + ")"), true);
        return 1;
    }

    private Ashford() {}
}
