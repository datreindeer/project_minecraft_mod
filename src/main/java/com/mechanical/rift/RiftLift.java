package com.mechanical.rift;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * The chain lift, the Rift's one shortcut: from beside the arrival to the causeway before the Keep Gate and back. A Chain
 * Winch stands at each end. The lower one does nothing until someone who has walked all the way knocks the pin out of the
 * upper one; from then on the lift runs for that island for good. A cage rises, crosses the island under the great chain
 * and sets its rider down. You cannot step out of it on the way.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class RiftLift {
    /** From an island's middle (y 0): each end's winch, and where its cage stands. Checked against the island by RiftTest. */
    static final BlockPos LOWER_WINCH = new BlockPos(7, 38, -15), UPPER_WINCH = new BlockPos(3, 89, -373);
    static final Vec3 LOWER = new Vec3(4.5, 38, -14.5), UPPER = new Vec3(5.5, 88, -372.0);
    /** The height the cage crosses at: over every roof between the ends. */
    static final double CRUISE = 120;
    /** Blocks a tick: at full speed, setting off, and how fast it gets there. */
    private static final double TOP = 1.1, CREEP = 0.08, PICK_UP = 0.03;

    public static final DeferredBlock<WinchBlock> WINCH = Mechanical.BLOCKS.registerBlock("rift_chain_winch", WinchBlock::new,
            p -> p.mapColor(MapColor.COLOR_BLACK).strength(-1.0F, 3600000.0F).noLootTable().pushReaction(PushReaction.IMMOVEABLE)
                    .sound(SoundType.CHAIN).lightLevel(s -> 7).noOcclusion());
    public static final DeferredHolder<EntityType<?>, EntityType<Car>> CAR = Mechanical.ENTITY_TYPES.registerEntityType(
            "rift_lift", Car::new, MobCategory.MISC,
            // not noSave(): the game lets nobody ride a type that cannot be saved; shouldBeSaved keeps it out of the world's files
            b -> b.sized(1.5F, 0.2F).passengerAttachments(0.8F).clientTrackingRange(10).updateInterval(1).fireImmune());

    static {
        Mechanical.ITEMS.registerSimpleBlockItem(WINCH);
    }

    public static void init() {}

    /** How long the whole way is: up, across and down. */
    static double length(Vec3 from, Vec3 to) {
        return CRUISE - from.y + Math.hypot(to.x - from.x, to.z - from.z) + CRUISE - to.y;
    }

    /** Where the cage is {@code gone} blocks along its way. */
    static Vec3 along(Vec3 from, Vec3 to, double gone) {
        double up = CRUISE - from.y, across = Math.hypot(to.x - from.x, to.z - from.z);
        if (gone <= up) return from.add(0, Math.max(0, gone), 0);
        if (gone <= up + across) {
            double k = (gone - up) / across;
            return new Vec3(from.x + (to.x - from.x) * k, CRUISE, from.z + (to.z - from.z) * k);
        }
        return new Vec3(to.x, Math.max(to.y, CRUISE - (gone - up - across)), to.z);
    }

    /** Sets a winch at each end of island {@code n}'s lift, once the ground there has risen. */
    static void keep(ServerLevel level, int n) {
        BlockPos middle = Rift.centre(n).atY(0);
        for (BlockPos offset : new BlockPos[] {LOWER_WINCH, UPPER_WINCH}) {
            BlockPos at = middle.offset(offset);
            if (level.hasChunkAt(at) && !level.getBlockState(at).is(WINCH.get()) && !level.getBlockState(at.below()).isAir())
                level.setBlock(at, WINCH.get().defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    /** A hand on a winch: loose the lift (above, the first time), or ride it. */
    static void work(ServerPlayer player, BlockPos winch) {
        ServerLevel level = (ServerLevel) player.level();
        int n = RiftCreatures.islandAt(winch);
        BlockPos middle = Rift.centre(n).atY(0);
        boolean upper = winch.equals(middle.offset(UPPER_WINCH));
        if (!upper && !winch.equals(middle.offset(LOWER_WINCH)) || player.isPassenger()) return;
        RiftData data = RiftData.get(level.getServer());
        if (!data.lift(n)) {
            if (upper) {
                data.looseLift(n);
                player.sendSystemMessage(Component.translatable("message.mechanical.rift.lift_freed"));
                level.playSound(null, winch, SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 3.0F, 0.5F);
                level.playSound(null, winch, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.0F, 0.5F);
                FirePit.award(player, "wilderness/rift_lift");
            } else {
                player.sendOverlayMessage(Component.translatable("message.mechanical.rift.lift_slack"));
                level.playSound(null, winch, SoundEvents.CHAIN_HIT, SoundSource.BLOCKS, 1.5F, 0.6F);
            }
            return;
        }
        ride(player, middle, upper);
    }

    private static void ride(ServerPlayer player, BlockPos middle, boolean down) {
        ServerLevel level = (ServerLevel) player.level();
        Car car = CAR.get().create(level, EntitySpawnReason.TRIGGERED);
        if (car == null) return;
        Vec3 here = Vec3.atLowerCornerOf(middle);
        car.from = here.add(down ? UPPER : LOWER);
        car.to = here.add(down ? LOWER : UPPER);
        car.snapTo(car.from.x, car.from.y, car.from.z, 0, 0);
        level.addFreshEntity(car);
        if (!player.startRiding(car, true, true)) {
            car.discard();
            return;
        }
        level.playSound(null, car.blockPosition(), SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 2.0F, 0.5F);
    }

    /** No stepping out of the cage in the air: sneaking does nothing while it travels. */
    @SubscribeEvent
    static void onDismount(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityBeingMounted() instanceof Car car && !car.level().isClientSide() && car.isAlive()
                && event.getEntityMounting() instanceof Player p && p.isAlive() && p.isShiftKeyDown()) event.setCanceled(true);
    }

    /** Leaving the game in mid air: he is set down where he was going, not left to fall when he comes back. */
    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.getVehicle() instanceof Car car && car.to != null) car.arrive();
    }

    public static final class WinchBlock extends Block {
        private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 14, 16);

        public WinchBlock(BlockBehaviour.Properties properties) {
            super(properties);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player instanceof ServerPlayer sp && level.dimension() == Rift.dimension) work(sp, pos);
            return InteractionResult.SUCCESS;
        }
    }

    /** The cage on its way. The server moves it; it is never saved, and is gone once its rider is down or dead. */
    public static final class Car extends Entity {
        Vec3 from, to;
        private double gone;

        public Car(EntityType<? extends Car> type, Level level) {
            super(type, level);
            noPhysics = true;
            setNoGravity(true);
        }

        @Override
        public void tick() {
            super.tick();
            if (level().isClientSide()) return;
            if (from == null || getPassengers().isEmpty()) {
                discard();
                return;
            }
            double whole = length(from, to);
            gone += Math.min(TOP, CREEP + PICK_UP * Math.max(0, Math.min(gone, whole - gone)));
            if (gone >= whole) {
                arrive();
                return;
            }
            Vec3 at = along(from, to, gone);
            setDeltaMovement(at.subtract(position()));
            setPos(at);
            getPassengers().forEach(Entity::resetFallDistance);
            if (tickCount % 9 == 0) level().playSound(null, blockPosition(), SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, 1.2F, 0.5F);
        }

        /** Sets the riders down at the far end. */
        void arrive() {
            var riders = java.util.List.copyOf(getPassengers());
            setPos(to);
            discard(); // first, so that nothing holds them in
            for (Entity rider : riders) {
                rider.stopRiding();
                rider.teleportTo(to.x, to.y + 0.1, to.z);
                rider.resetFallDistance();
            }
            level().playSound(null, BlockPos.containing(to), SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 2.0F, 0.5F);
        }

        @Override
        public boolean shouldBeSaved() {
            return false;
        }

        @Override
        public boolean shouldRiderSit() {
            return false;
        }

        @Override
        protected InterpolationHandler createInterpolationHandler() {
            return LinearInterpolationHandler.create(this, 2);
        }

        @Override
        protected void defineSynchedData(SynchedEntityData.Builder builder) {}

        @Override
        public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
            return false;
        }

        @Override
        protected void readAdditionalSaveData(ValueInput input) {}

        @Override
        protected void addAdditionalSaveData(ValueOutput output) {}
    }

    private RiftLift() {}
}
