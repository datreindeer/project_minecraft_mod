package com.mechanical.worldgen;

import java.util.List;
import java.util.Locale;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BrushableBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.level.BlockGrowFeatureEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Wardens' Clearing's blocks and finds (docs/wardens-clearing-plan.md §2-7): Parched Earth, Hewn Stumps, Lichen,
 * the Warden's Post's Rusted Lantern and Broken Spear, Suspicious Coarse Dirt and what it hides, and the rule that no
 * sapling takes root in the clearing. Data and textures: scripts/gen_wardens_clearing.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class WardensFinds {
    /** Sun-baked, cracked bare ground, most of it near the wall where the wardens walked. */
    public static final DeferredBlock<Block> PARCHED_EARTH = Mechanical.BLOCKS.registerBlock("parched_earth", Block::new,
            p -> p.mapColor(MapColor.DIRT).strength(0.6F).sound(SoundType.ROOTED_DIRT));
    public static final DeferredBlock<HewnStumpBlock> HEWN_STUMP = Mechanical.BLOCKS.registerBlock("hewn_stump", HewnStumpBlock::new,
            p -> p.mapColor(MapColor.WOOD).strength(2.0F).sound(SoundType.WOOD).noOcclusion());
    /** Grey-green crust lichen on old stone and dead wood (like Glow Lichen, without the glow, and it does not spread). */
    public static final DeferredBlock<MultifaceBlock> LICHEN = Mechanical.BLOCKS.registerBlock("lichen", MultifaceBlock::new,
            p -> p.mapColor(MapColor.COLOR_LIGHT_GREEN).replaceable().noCollision().strength(0.2F).sound(SoundType.GLOW_LICHEN)
                    .ignitedByLava().pushReaction(PushReaction.POPPED));
    /** A warden's lantern, long rusted out: it gives no light. */
    public static final DeferredBlock<LanternBlock> RUSTED_LANTERN = Mechanical.BLOCKS.registerBlock("rusted_lantern", LanternBlock::new,
            p -> p.mapColor(MapColor.TERRACOTTA_BROWN).forceSolidOn().strength(3.5F).sound(SoundType.LANTERN).noOcclusion()
                    .pushReaction(PushReaction.POPPED));
    public static final DeferredBlock<BrokenSpearBlock> BROKEN_SPEAR = Mechanical.BLOCKS.registerBlock("broken_spear", BrokenSpearBlock::new,
            p -> p.mapColor(MapColor.WOOD).strength(0.8F).sound(SoundType.WOOD).noCollision().noOcclusion().pushReaction(PushReaction.POPPED));
    public static final DeferredBlock<BrushableBlock> SUSPICIOUS_COARSE_DIRT = Mechanical.BLOCKS.registerBlock("suspicious_coarse_dirt",
            p -> new BrushableBlock(Blocks.COARSE_DIRT, SoundEvents.BRUSH_GRAVEL, SoundEvents.BRUSH_GRAVEL_COMPLETED, p),
            p -> p.mapColor(MapColor.DIRT).strength(0.25F).sound(SoundType.SUSPICIOUS_GRAVEL).pushReaction(PushReaction.POPPED));

    public static final DeferredItem<Item> RUSTED_ARROWHEAD = Mechanical.ITEMS.registerSimpleItem("rusted_arrowhead");
    public static final DeferredItem<Item> RUSTED_BUCKLE = Mechanical.ITEMS.registerSimpleItem("rusted_buckle");
    public static final DeferredItem<Item> BROKEN_SPEARHEAD = Mechanical.ITEMS.registerSimpleItem("broken_spearhead");
    /** The mark of the last watch. Does nothing yet; a later quest may ask for it. */
    public static final DeferredItem<Item> WARDENS_BADGE = Mechanical.ITEMS.registerItem("wardens_badge", Item::new,
            p -> p.stacksTo(16).rarity(Rarity.UNCOMMON).component(DataComponents.LORE,
                    new ItemLore(List.of(Component.translatable("item.mechanical.wardens_badge.lore").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)))));

    static {
        for (var b : List.of(PARCHED_EARTH, HEWN_STUMP, LICHEN, RUSTED_LANTERN, BROKEN_SPEAR, SUSPICIOUS_COARSE_DIRT))
            Mechanical.ITEMS.registerSimpleBlockItem(b);
    }

    public static void init() {}

    // ---- blocks ----

    public enum Wood implements StringRepresentable {
        OAK, BEECH, ASH, LINDEN;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * A stump from the last felling, the cut face greyed by two hundred years of weather, the hinge of torn fibres still
     * standing at the back. FACING is the way the tree fell (the low, cut side); CLAWS scores that side, and the feature
     * turns a clawed stump's FACING toward the wall (the monsters came this way, from the wood's edge).
     */
    public static class HewnStumpBlock extends Block {
        public static final EnumProperty<Wood> WOOD = EnumProperty.create("wood", Wood.class);
        public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
        public static final BooleanProperty CLAWS = BooleanProperty.create("claws");
        private static final VoxelShape SHAPE = Block.column(12, 0, 9);

        public HewnStumpBlock(BlockBehaviour.Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(WOOD, Wood.OAK).setValue(FACING, Direction.NORTH).setValue(CLAWS, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(WOOD, FACING, CLAWS);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }
    }

    /** The broken shaft of a spear driven into the ground, leaning toward FACING. */
    public static class BrokenSpearBlock extends Block {
        public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
        private static final VoxelShape SHAPE = Block.column(6, 0, 13);

        public BrokenSpearBlock(BlockBehaviour.Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
            return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
        }

        @Override
        protected BlockState updateShape(BlockState state, net.minecraft.world.level.LevelReader level, net.minecraft.world.level.ScheduledTickAccess ticks,
                BlockPos pos, Direction dir, BlockPos neighbourPos, BlockState neighbour, net.minecraft.util.RandomSource random) {
            return dir == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
        }
    }

    @SubscribeEvent
    static void onValidBlocks(BlockEntityTypeAddBlocksEvent event) {
        event.modify(net.minecraft.world.level.block.entity.BlockEntityTypes.BRUSHABLE_BLOCK, SUSPICIOUS_COARSE_DIRT.get());
    }

    // ---- nothing takes root (§4) ----

    static boolean sapling(BlockState s) {
        return s.is(BlockTags.SAPLINGS) || s.getBlock() instanceof SaplingBlock;
    }

    /** Whether a sapling at pos stands in The Wardens' Clearing (its biome there). */
    public static boolean barren(LevelAccessor level, BlockPos pos) {
        return level.getBiome(pos).is(ModBiomes.WARDENS_CLEARING);
    }

    /** Random ticks and every other way a sapling grows end in a tree feature: none in the clearing. */
    @SubscribeEvent
    static void onGrow(BlockGrowFeatureEvent event) {
        if (sapling(event.getLevel().getBlockState(event.getPos())) && barren(event.getLevel(), event.getPos())) event.setCanceled(true);
    }

    /** Bone meal on a sapling in the clearing: kept, a grey puff and a dry crackle, and the advancement. */
    @SubscribeEvent
    static void onBonemeal(BonemealEvent event) {
        if (!sapling(event.getState()) || !barren(event.getLevel(), event.getPos())) return;
        event.setSuccessful(true); // the hand swings; vanilla's growth and the item's shrink never run
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos p = event.getPos();
        level.sendParticles(ParticleTypes.ASH, p.getX() + 0.5, p.getY() + 0.4, p.getZ() + 0.5, 10, 0.25, 0.2, 0.25, 0.0);
        level.sendParticles(ParticleTypes.SMOKE, p.getX() + 0.5, p.getY() + 0.3, p.getZ() + 0.5, 3, 0.15, 0.1, 0.15, 0.005);
        level.playSound(null, p, SoundEvents.DEAD_BUSH_IDLE, SoundSource.BLOCKS, 0.8F, 0.8F + level.getRandom().nextFloat() * 0.2F);
        if (event.getPlayer() instanceof ServerPlayer player) FirePit.award(player, "stone_age/nothing_takes_root");
    }

    // ---- the barrow ----

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 13 || player.level().dimension() != Level.OVERWORLD) return;
        if (WardensClearingFeature.inBarrow((ServerLevel) player.level(), player.blockPosition())) FirePit.award(player, "stone_age/they_kept_the_watch");
    }

    /** /structure wardens_barrow: builds The Last Wardens' Barrow where this world's seed puts it (for worlds made before it). */
    @SubscribeEvent
    static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("structure").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("wardens_barrow").executes(ctx -> {
                    ServerLevel level = ctx.getSource().getServer().overworld();
                    BlockPos at = WardensClearingFeature.rebuildBarrow(level);
                    if (at == null) {
                        ctx.getSource().sendFailure(Component.literal("This world has no Old Ward, so no Wardens' Barrow"));
                        return 0;
                    }
                    ctx.getSource().sendSuccess(() -> Component.literal("Built The Last Wardens' Barrow at " + at.getX() + " " + at.getY() + " " + at.getZ()), true);
                    return 1;
                })));
    }

    private WardensFinds() {}
}
