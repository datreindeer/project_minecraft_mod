package com.mechanical.ritual.boss;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

/**
 * One of the Rootmother's roots in the floor. {@link #LASH}: roots twitch and soil spits at the spot for {@link #LASH_TELL}
 * ticks, then a thorned root spears up there (whoever still stands on it is struck and thrown up) and sinks again.
 * {@link #SNARE}: a ring of blight glows on the floor for {@link #SNARE_TELL} ticks, then five root claws snap shut on
 * whoever stands in it and hold them {@link #SNARE_HOLD} ticks (no walking, no jumping). Never saved, nothing can hit it.
 * Drawn by client.ritual.boss.RootmotherClient.
 */
public class RootmotherRoot extends Entity {
    public static final int LASH = 0, SNARE = 1;
    public static final int LASH_TELL = 20, LASH_LIFE = 44, SNARE_TELL = 30, SNARE_HOLD = 40, SNARE_LIFE = SNARE_TELL + SNARE_HOLD + 14;
    static final double LASH_RADIUS = 1.1, SNARE_RADIUS = 1.3;
    static final Identifier HELD = Identifier.fromNamespaceAndPath(Mechanical.MODID, "rootmother_snare");
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(RootmotherRoot.class, EntityDataSerializers.INT);

    @Nullable Rootmother owner;
    private float damage;
    private final List<LivingEntity> held = new ArrayList<>();

    public RootmotherRoot(EntityType<? extends RootmotherRoot> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public static RootmotherRoot spawn(ServerLevel level, @Nullable Rootmother owner, BlockPos at, int kind, float damage) {
        RootmotherRoot r = new RootmotherRoot(RootmotherSetup.ROOT.get(), level);
        r.owner = owner;
        r.damage = damage;
        r.entityData.set(KIND, kind);
        r.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
        level.addFreshEntity(r);
        level.playSound(null, at, kind == LASH ? SoundEvents.ROOTS_BREAK : SoundEvents.HANGING_ROOTS_PLACE, SoundSource.HOSTILE, 1.2F, 0.6F);
        return r;
    }

    public int kind() {
        return entityData.get(KIND);
    }

    public int life() {
        return kind() == LASH ? LASH_LIFE : SNARE_LIFE;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            clientTick();
            return;
        }
        if (owner != null && !owner.isAlive()) owner = null;
        int t = tickCount;
        if (kind() == LASH) {
            if (t < LASH_TELL && t % 3 == 0) {
                BlockState floor = level.getBlockState(blockPosition().below());
                if (!floor.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, floor), getX(), getY() + 0.1, getZ(), 4, 0.35, 0.05, 0.35, 0.05);
            }
            if (t == LASH_TELL) strike(level);
        } else {
            if (t == SNARE_TELL) snap(level);
            if (t > SNARE_TELL) for (LivingEntity e : held) e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
            if (t == SNARE_TELL + SNARE_HOLD) release();
        }
        if (t >= life()) discard();
    }

    private boolean victim(LivingEntity e) {
        return Rootmother.prey(e) && e != owner;
    }

    private DamageSource source(ServerLevel level) {
        return owner != null ? level.damageSources().mobAttack(owner) : level.damageSources().magic();
    }

    private void strike(ServerLevel level) {
        level.playSound(null, blockPosition(), SoundEvents.CREAKING_ATTACK, SoundSource.HOSTILE, 1.5F, 0.7F);
        level.sendParticles(Rootmother.BLIGHT, getX(), getY() + 0.8, getZ(), 12, 0.2, 0.6, 0.2, 0.02);
        AABB box = new AABB(getX() - LASH_RADIUS, getY() - 0.5, getZ() - LASH_RADIUS, getX() + LASH_RADIUS, getY() + 2.5, getZ() + LASH_RADIUS);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, this::victim)) {
            if (e.hurtServer(level, source(level), damage)) {
                e.push(0, 0.55, 0);
                e.syncVelocity = true;
            }
        }
    }

    private void snap(ServerLevel level) {
        level.playSound(null, blockPosition(), SoundEvents.MANGROVE_ROOTS_BREAK, SoundSource.HOSTILE, 1.6F, 0.5F);
        AABB box = new AABB(getX() - SNARE_RADIUS, getY() - 0.5, getZ() - SNARE_RADIUS, getX() + SNARE_RADIUS, getY() + 1.2, getZ() + SNARE_RADIUS);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, this::victim)) {
            if (Math.hypot(e.getX() - getX(), e.getZ() - getZ()) > SNARE_RADIUS) continue;
            e.hurtServer(level, source(level), damage);
            hold(e);
            held.add(e);
        }
    }

    static void hold(LivingEntity e) {
        for (var attr : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH)) {
            AttributeInstance a = e.getAttribute(attr);
            if (a != null && !a.hasModifier(HELD)) a.addTransientModifier(new AttributeModifier(HELD, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    static void free(LivingEntity e) {
        for (var attr : List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH)) {
            AttributeInstance a = e.getAttribute(attr);
            if (a != null) a.removeModifier(HELD);
        }
    }

    private void release() {
        for (LivingEntity e : held) free(e);
        held.clear();
    }

    @Override
    public void remove(RemovalReason reason) {
        release();
        super.remove(reason);
    }

    // ---- client: the tells

    private void clientTick() {
        int t = tickCount;
        if (kind() == LASH && t < LASH_TELL && t % 2 == 0)
            level().addParticle(Rootmother.BLIGHT, getX() + (random.nextDouble() - 0.5) * 0.9, getY() + 0.05, getZ() + (random.nextDouble() - 0.5) * 0.9, 0, 0.03, 0);
        if (kind() == SNARE && t < SNARE_TELL && t % 3 == 0) {
            double a = random.nextDouble() * Math.PI * 2;
            level().addParticle(Rootmother.BLIGHT, getX() + Math.cos(a) * 1.2, getY() + 0.05, getZ() + Math.sin(a) * 1.2, 0, 0.02, 0);
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(KIND, LASH);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {}
}
