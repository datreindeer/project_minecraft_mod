package com.mechanical.worldgen;

import java.util.function.Supplier;

import com.mechanical.BronzeTools;
import com.mechanical.Mechanical;
import com.mechanical.people.MagicGoods;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The Dawnheart Stone, the centre of the Dawn Stones ({@link DawnStones}): grey and dormant, a vein of sleeping amber crystal in
 * it. At sunrise it wakes: from 05:00 to 07:00 (overworld clock 23000-1000, {@link #isDawn}) it glows gold (phase lit, light 13,
 * rising motes), and only then does a Chisel free one Dawnstone from it. After that it is spent until the third dawn after
 * ({@link #RECHARGE_DAWNS}); the dawn it is due on is kept in its block entity, so the count runs while nobody is near.
 * It cannot be broken.
 */
public final class DawnheartStone extends Block implements EntityBlock {
    public enum Phase implements StringRepresentable {
        DORMANT, LIT, SPENT;

        @Override
        public String getSerializedName() {
            return name().toLowerCase();
        }
    }

    public static final EnumProperty<Phase> PHASE = EnumProperty.create("phase", Phase.class);
    /** First and last clock tick (mod 24000) of the dawn window: 05:00 to 07:00, about 3-5 real minutes with the long days. */
    public static final int DAWN_FROM = 23000, DAWN_TO = 1000;
    /** Dawns the stone needs to gather its light again after a Dawnstone was chipped out. */
    public static final int RECHARGE_DAWNS = 3;

    public static final DeferredBlock<DawnheartStone> BLOCK = Mechanical.BLOCKS.registerBlock("dawnheart_stone", DawnheartStone::new,
            p -> p.mapColor(MapColor.STONE).strength(-1.0F, 3600000.0F).noLootTable().sound(SoundType.STONE)
                    .pushReaction(PushReaction.IMMOVEABLE).lightLevel(s -> s.getValue(PHASE) == Phase.LIT ? 13 : 0));
    public static final Supplier<BlockEntityType<Entity>> ENTITY = Mechanical.BLOCK_ENTITIES.register("dawnheart_stone",
            () -> new BlockEntityType<>(Entity::new, BLOCK.get()));

    public DawnheartStone(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(PHASE, Phase.DORMANT));
    }

    public static void init() {}

    /** Inside the dawn window. */
    public static boolean isDawn(long clock) {
        long t = Math.floorMod(clock, 24000L);
        return t >= DAWN_FROM || t < DAWN_TO;
    }

    /** One number per dawn: it steps up at 05:00, so a whole dawn window shares it. */
    public static long dawn(long clock) {
        return Math.floorDiv(clock + (24000 - DAWN_FROM), 24000L);
    }

    /** What the stone shows at this clock, when it is ready again from dawn {@code ready} on. */
    public static Phase phase(long clock, long ready) {
        return dawn(clock) < ready ? Phase.SPENT : isDawn(clock) ? Phase.LIT : Phase.DORMANT;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PHASE);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide() || type != ENTITY.get()) return null;
        return (BlockEntityTicker<T>) (BlockEntityTicker<Entity>) (l, p, s, be) -> {
            if ((l.getGameTime() + p.asLong()) % 20 == 0) be.update(l.getOverworldClockTime());
        };
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof Entity stone)
            player.sendOverlayMessage(Component.translatable(stone.chip(server, player, hand, hit, level.getOverworldClockTime())));
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return useItemOn(ItemStack.EMPTY, state, level, pos, player, InteractionHand.MAIN_HAND, hit);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(PHASE) != Phase.LIT) return;
        // gold motes rising off the crystal, now and then a bright spark
        for (int i = 0; i < 2; i++)
            level.addParticle(new DustParticleOptions(random.nextBoolean() ? 0xFFD36A : 0xF2A93B, 0.6F + random.nextFloat() * 0.4F),
                    pos.getX() + 0.15 + random.nextDouble() * 0.7, pos.getY() + 0.6 + random.nextDouble() * 0.5, pos.getZ() + 0.15 + random.nextDouble() * 0.7,
                    0, 0.02, 0);
        if (random.nextInt(4) == 0)
            level.addParticle(ParticleTypes.END_ROD, pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.6, pos.getY() + 1.05,
                    pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.6, 0, 0.03 + random.nextDouble() * 0.02, 0);
    }

    /** Keeps the dawn the stone is due to wake on again. */
    public static final class Entity extends BlockEntity {
        private long ready;

        public Entity(BlockPos pos, BlockState state) {
            super(ENTITY.get(), pos, state);
        }

        /** Sets the block's phase for this clock time. */
        public void update(long clock) {
            Phase phase = phase(clock, ready);
            if (level != null && getBlockState().getValue(PHASE) != phase) level.setBlock(worldPosition, getBlockState().setValue(PHASE, phase), 3);
            // the dawn light melts any snow off its top, so the crystal shows
            if (level != null && phase == Phase.LIT && level.getBlockState(worldPosition.above()).is(net.minecraft.world.level.block.Blocks.SNOW))
                level.removeBlock(worldPosition.above(), false);
        }

        /** A right-click: chips out a Dawnstone when lit and a Chisel is in hand; returns the message to show. */
        public String chip(ServerLevel level, Player player, InteractionHand hand, BlockHitResult hit, long clock) {
            update(clock);
            Phase phase = getBlockState().getValue(PHASE);
            ItemStack tool = player.getItemInHand(hand);
            if (phase == Phase.SPENT) return "message.mechanical.dawnheart_stone.spent";
            if (phase == Phase.DORMANT) return "message.mechanical.dawnheart_stone.dormant";
            if (!(tool.getItem() instanceof BronzeTools.ChiselItem)) return "message.mechanical.dawnheart_stone.chisel";
            ready = dawn(clock) + RECHARGE_DAWNS;
            setChanged();
            update(clock);
            Block.popResourceFromFace(level, worldPosition, hit.getDirection(), new ItemStack(MagicGoods.DAWNSTONE.get()));
            tool.hurtAndBreak(1, player, hand);
            level.playSound(null, worldPosition, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 1.0F, 0.8F);
            level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 1.2F);
            level.sendParticles(new DustParticleOptions(0xFFD36A, 1.0F), worldPosition.getX() + 0.5, worldPosition.getY() + 0.7,
                    worldPosition.getZ() + 0.5, 24, 0.35, 0.3, 0.35, 0.02);
            return "message.mechanical.dawnheart_stone.chipped";
        }

        public long ready() {
            return ready;
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            output.putLong("ready", ready);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            ready = input.getLongOr("ready", 0);
        }
    }
}
