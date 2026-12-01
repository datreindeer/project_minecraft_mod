package com.mechanical.rift;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.clan.Clans;
import com.mechanical.people.OakQuests;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * What comes of killing the Sunless One: a steady way home rises on his throne floor; whoever walks through it finds the
 * stone he went in by made stable, the Watchers' last trial passed, and, once for a tribe, two Stable Waystones in his
 * hands. These are small, stand wherever the tribe sets them, lead to one another, and answer to nobody else.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class RiftVictory {
    public static final int STONES = 2;

    public static final DeferredBlock<WayHomeBlock> WAY_HOME = Mechanical.BLOCKS.registerBlock("rift_way_home", WayHomeBlock::new,
            p -> p.mapColor(MapColor.EMERALD).strength(-1.0F, 3600000.0F).noLootTable().pushReaction(PushReaction.IMMOVEABLE)
                    .sound(SoundType.AMETHYST).lightLevel(s -> 15).noOcclusion());
    public static final DeferredBlock<StableBlock> STABLE_WAYSTONE = Mechanical.BLOCKS.registerBlock("stable_waystone", StableBlock::new,
            p -> p.mapColor(MapColor.EMERALD).strength(-1.0F, 3600000.0F).noLootTable().pushReaction(PushReaction.IMMOVEABLE)
                    .sound(SoundType.AMETHYST).lightLevel(s -> 12).noOcclusion());
    static {
        Mechanical.ITEMS.registerItem("stable_waystone", p -> new net.minecraft.world.item.BlockItem(STABLE_WAYSTONE.get(), p),
                p -> p.useBlockDescriptionPrefix().rarity(Rarity.EPIC).fireResistant().stacksTo(STONES));
    }

    public static void init() {}

    // ------------------------------------------------------------------ the fall of the Sunless One

    /** The Sunless One of island {@code n} is dead: the way home rises where his arena's middle is. */
    static void slain(ServerLevel level, int n, BlockPos arena, List<ServerPlayer> challengers) {
        RiftData.get(level.getServer()).slayBoss(n);
        level.setBlockAndUpdate(arena.above(), WAY_HOME.get().defaultBlockState());
        for (int i = 0; i < 160; i++)
            level.sendParticles(ParticleTypes.END_ROD, arena.getX() + 0.5, arena.getY() + 1 + i * 0.25, arena.getZ() + 0.5, 3, 0.3, 0.1, 0.3, 0.02);
        level.playSound(null, arena, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 3.0F, 0.7F);
        for (ServerPlayer p : challengers) {
            FirePit.award(p, "wilderness/rift_slayer");
            p.sendSystemMessage(Component.translatable("message.mechanical.rift.slain"));
        }
    }

    /** Through the way home: out at the stone he came in by, which is stable from now, with what the tribe has earned. */
    static void walkHome(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        RiftData data = RiftData.get(server);
        RiftData.Visit visit = data.visit(player.getUUID());
        Rift.leave(player);
        if (visit == null) return;
        if (RiftStones.stabilise(server, visit.stone())) player.sendSystemMessage(Component.translatable("message.mechanical.rift.stable"));
        OakQuests.completeRift(player);
        FirePit.award(player, "wilderness/rift_victory");
        reward(server, player, visit.sharer());
    }

    /** Two stones to a tribe, once; and nobody carries that reward from one tribe to the next. */
    static boolean reward(MinecraftServer server, ServerPlayer player, UUID sharer) {
        RiftData data = RiftData.get(server);
        if (data.rewarded(sharer) || data.rewarded(player.getUUID())) return false;
        data.reward(sharer);
        data.reward(player.getUUID());
        for (int i = 0; i < STONES; i++)
            player.getInventory().placeItemBackInInventory(new ItemStack(STABLE_WAYSTONE.get()), Prediction.SERVER_ONLY);
        player.sendSystemMessage(Component.translatable("message.mechanical.rift.reward"));
        return true;
    }

    // ------------------------------------------------------------------ a new stone from the Warden, for a lost one

    /** The tribe's leader, short of stones, gets them again at a Warden's hand; never more than two stand at once. */
    public static boolean replace(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        RiftData data = RiftData.get(server);
        UUID sharer = Clans.sharerOf(player);
        if (!data.rewarded(sharer)) return false;
        if (!Clans.leads(player)) return false;
        int held = player.getInventory().countItem(STABLE_WAYSTONE.get().asItem());
        int missing = STONES - held - data.stones(sharer).size();
        if (missing <= 0) {
            // both stand somewhere, but the leader says one is lost: forget the older one, which then falls silent
            if (held > 0 || data.stones(sharer).isEmpty() || !player.isShiftKeyDown()) return false;
            data.removeStone(sharer, data.stones(sharer).getFirst());
            missing = 1;
        }
        for (int i = 0; i < missing; i++)
            player.getInventory().placeItemBackInInventory(new ItemStack(STABLE_WAYSTONE.get()), Prediction.SERVER_ONLY);
        player.sendSystemMessage(Component.translatable("message.mechanical.rift.replaced"));
        return true;
    }

    // ------------------------------------------------------------------ the Stable Waystones

    @SubscribeEvent
    static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!event.getPlacedBlock().is(STABLE_WAYSTONE.get()) || !(event.getEntity() instanceof ServerPlayer player)
                || !(event.getLevel() instanceof ServerLevel level)) return;
        RiftData data = RiftData.get(level.getServer());
        UUID sharer = Clans.sharerOf(player);
        String refusal = level.dimension() != Level.OVERWORLD ? "message.mechanical.stable_waystone.wrong_world"
                : !data.rewarded(sharer) ? "message.mechanical.stable_waystone.not_yours"
                : data.stones(sharer).size() >= STONES ? "message.mechanical.stable_waystone.too_many" : null;
        if (refusal != null) {
            event.setCanceled(true);
            player.sendOverlayMessage(Component.translatable(refusal));
            return;
        }
        data.addStone(sharer, GlobalPos.of(level.dimension(), event.getPos().immutable()));
    }

    /** Right-click: to the other stone. Sneaking: the stone comes up into your hands. */
    static void use(ServerPlayer player, BlockPos pos) {
        ServerLevel level = (ServerLevel) player.level();
        RiftData data = RiftData.get(level.getServer());
        UUID sharer = Clans.sharerOf(player);
        GlobalPos here = GlobalPos.of(level.dimension(), pos.immutable());
        if (!data.stones(sharer).contains(here)) {
            player.sendOverlayMessage(Component.translatable("message.mechanical.stable_waystone.not_yours"));
            return;
        }
        if (player.isShiftKeyDown()) {
            data.removeStone(sharer, here);
            level.removeBlock(pos, false);
            player.getInventory().placeItemBackInInventory(new ItemStack(STABLE_WAYSTONE.get()), Prediction.SERVER_ONLY);
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.BLOCKS, 1.2F, 0.6F);
            return;
        }
        GlobalPos other = data.stones(sharer).stream().filter(s -> !s.equals(here)).findFirst().orElse(null);
        ServerLevel there = other == null ? null : level.getServer().getLevel(other.dimension());
        if (there == null || !there.getBlockState(there.getChunkAt(other.pos()).getPos().getWorldPosition().atY(other.pos().getY())
                .offset(other.pos().getX() & 15, 0, other.pos().getZ() & 15)).is(STABLE_WAYSTONE.get())) {
            player.sendOverlayMessage(Component.translatable("message.mechanical.stable_waystone.alone"));
            return;
        }
        Vec3 to = Vec3.atBottomCenterOf(beside(there, other.pos()));
        level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1, player.getZ(), 40, 0.4, 0.8, 0.4, 0.04);
        player.teleportTo(there, to.x, to.y, to.z, Set.of(), player.getYRot(), player.getXRot(), true);
        there.sendParticles(ParticleTypes.END_ROD, to.x, to.y + 1, to.z, 40, 0.4, 0.8, 0.4, 0.04);
        there.playSound(null, other.pos(), SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.35F, 1.4F);
    }

    /** A place to arrive beside a stone, with room to stand; on top of it if it is walled in. */
    private static BlockPos beside(ServerLevel level, BlockPos stone) {
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL)
            for (int dy = 0; dy >= -2; dy--) {
                BlockPos at = stone.relative(side).above(dy);
                if (level.getBlockState(at).getCollisionShape(level, at).isEmpty() && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()
                        && !level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty() && level.getFluidState(at).isEmpty()) return at;
            }
        return stone.above(2);
    }

    public static final class StableBlock extends Block {
        public StableBlock(Properties p) {
            super(p);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player instanceof ServerPlayer sp) RiftVictory.use(sp, pos);
            return InteractionResult.SUCCESS;
        }

        @Override
        protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos,
                net.minecraft.world.phys.shapes.CollisionContext context) {
            return Block.box(3, 0, 3, 13, 16, 13);
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            level.addParticle(ParticleTypes.END_ROD, pos.getX() + 0.5 + random.nextGaussian() * 0.25, pos.getY() + 0.4 + random.nextDouble(),
                    pos.getZ() + 0.5 + random.nextGaussian() * 0.25, 0, 0.015, 0);
        }
    }

    /** The steady stone on the throne floor: the one way out of the Rift that is not death. */
    public static final class WayHomeBlock extends Block {
        public WayHomeBlock(Properties p) {
            super(p);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player instanceof ServerPlayer sp && level.dimension() == Rift.dimension) walkHome(sp);
            return InteractionResult.SUCCESS;
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            for (int i = 0; i < 3; i++)
                level.addParticle(ParticleTypes.END_ROD, pos.getX() + 0.5 + random.nextGaussian() * 0.4, pos.getY() + random.nextDouble() * 2,
                        pos.getZ() + 0.5 + random.nextGaussian() * 0.4, 0, 0.03, 0);
        }
    }

    private RiftVictory() {}
}
