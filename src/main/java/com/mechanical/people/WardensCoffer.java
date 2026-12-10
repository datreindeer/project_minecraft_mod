package com.mechanical.people;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mechanical.Mechanical;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The Warden's Coffer (docs/wardens-clearing-plan.md §10): an old weathered chest in every ruined tower and gatehouse of
 * The Old Ward. Like vanilla's vault its loot is each player's own: a right-click hands that player a Snuffed Warden's
 * Lantern and some junk ({@link #LOOT}) once, and again after {@link #REFILL} ticks (7 days). Unbreakable in survival.
 */
public class WardensCoffer extends HorizontalDirectionalBlock implements EntityBlock {
    public static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "chests/wardens_coffer"));
    /** Seven days. */
    public static final long REFILL = 7 * 24000L;
    /** The chest (scripts/gen_ward_curse.py's model): 12 wide, 10 deep, the lid a hair wider, the crown on top; long side across the front. */
    private static final VoxelShape ACROSS_X = Shapes.or(box(2, 0, 3, 14, 6, 13), box(1.75, 6, 2.75, 14.25, 9, 13.25), box(2.5, 9, 3.75, 13.5, 10, 12.25));
    private static final VoxelShape ACROSS_Z = Shapes.or(box(3, 0, 2, 13, 6, 14), box(2.75, 6, 1.75, 13.25, 9, 14.25), box(3.75, 9, 2.5, 12.25, 10, 13.5));

    public WardensCoffer(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? ACROSS_X : ACROSS_Z;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof Entity coffer)) return InteractionResult.PASS;
        open(server, pos, state, coffer, sp);
        return InteractionResult.SUCCESS_SERVER;
    }

    /** Hands {@code player} their share if it is there for them (out of the lid towards them), else tells them when. */
    static List<ItemStack> open(ServerLevel level, BlockPos pos, BlockState state, Entity coffer, ServerPlayer player) {
        long now = level.getGameTime();
        if (!coffer.ready(player.getUUID(), now)) {
            long days = (coffer.readyAt(player.getUUID()) - now + 23999) / 24000;
            player.sendOverlayMessage(days <= 1 ? Component.translatable("message.mechanical.wardens_coffer.empty_soon")
                    : Component.translatable("message.mechanical.wardens_coffer.empty", days));
            level.playSound(null, pos, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 0.6F, 0.7F);
            return List.of();
        }
        coffer.opened(player.getUUID(), now);
        Vec3 centre = Vec3.atCenterOf(pos);
        LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, centre)
                .withParameter(LootContextParams.THIS_ENTITY, player).create(LootContextParamSets.CHEST);
        List<ItemStack> loot = level.getServer().reloadableRegistries().getLootTable(LOOT).getRandomItems(params);
        Direction face = state.getValue(FACING);
        for (ItemStack stack : loot) popResourceFromFace(level, pos, face, stack.copy());
        level.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.7F, 0.6F);
        level.playSound(null, pos, SoundEvents.SOUL_ESCAPE.value(), SoundSource.BLOCKS, 1.0F, 0.8F);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL, centre.x, centre.y + 0.5, centre.z, 4, 0.3, 0.2, 0.3, 0.02);
        return loot;
    }

    /** When each player last took their share (game time). */
    public static class Entity extends BlockEntity {
        private static final Codec<Map<UUID, Long>> OPENED = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG);
        final Map<UUID, Long> opened = new HashMap<>();

        public Entity(BlockPos pos, BlockState state) {
            super(WardensLantern.COFFER_ENTITY.get(), pos, state);
        }

        /** The game time from which {@code who} may take a share again. */
        long readyAt(UUID who) {
            Long last = opened.get(who);
            return last == null ? Long.MIN_VALUE : last + REFILL;
        }

        boolean ready(UUID who, long now) {
            return now >= readyAt(who);
        }

        void opened(UUID who, long now) {
            opened.put(who, now);
            setChanged();
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            if (!opened.isEmpty()) output.store("opened", OPENED, opened);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            opened.clear();
            input.read("opened", OPENED).ifPresent(opened::putAll);
        }
    }
}
