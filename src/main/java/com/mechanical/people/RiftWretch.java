package com.mechanical.people;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A winged thing out of a corrupt stone's cracks. It never gets far: the Warden (CorruptWatcher) has it at once, drags
 * it up before him and drains it, and when nothing is left it bursts in dark magic. Only he can hurt it; it is never
 * saved. Its health (synced) is what is left of it.
 */
public class RiftWretch extends Mob {
    /** The entity id of the Warden holding it. */
    private static final EntityDataAccessor<Integer> CAPTOR = SynchedEntityData.defineId(RiftWretch.class, EntityDataSerializers.INT);
    /** Ticks flying free out of the crack, and ticks the draining takes. */
    public static final int FREE_TICKS = 12, DRAIN_TICKS = 90;

    private int slot;

    public RiftWretch(EntityType<? extends RiftWretch> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CAPTOR, -1);
    }

    public int captor() {
        return entityData.get(CAPTOR);
    }

    void burstOut(CorruptWatcher warden, int slot, Vec3 speed) {
        this.slot = slot;
        entityData.set(CAPTOR, warden.getId());
        setDeltaMovement(speed);
    }

    /** Where the Warden holds it: in a fan between him and the stone, above his head. */
    private Vec3 held(CorruptWatcher warden) {
        Vec3 home = warden.position(), in = CorruptWatcher.centre(warden.post()).subtract(home).multiply(1, 0, 1).normalize();
        Vec3 side = new Vec3(-in.z, 0, in.x);
        double spread = (slot % 2 == 0 ? 1 : -1) * ((slot + 1) / 2) * 2.4;
        return home.add(in.scale(3.2)).add(side.scale(spread)).add(0, 2.9 + (slot % 2) * 1.5, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) return;
        if (!(level.getEntity(captor()) instanceof CorruptWatcher warden) || !warden.isAlive() || warden.post() == null) {
            discard();
            return;
        }
        if (tickCount > FREE_TICKS) {
            // dragged in, then thrashing where it is held
            Vec3 to = held(warden).add(getRandom().nextGaussian() * 0.09, getRandom().nextGaussian() * 0.09, getRandom().nextGaussian() * 0.09);
            Vec3 step = to.subtract(position()).scale(0.22);
            setDeltaMovement(step.lengthSqr() > 0.16 ? step.normalize().scale(0.4) : step);
            setYRot((float) (Math.atan2(warden.getZ() - getZ(), warden.getX() - getX()) * 180 / Math.PI) - 90);
            yBodyRot = yHeadRot = getYRot();
        }
        if (tickCount == FREE_TICKS) level.playSound(null, blockPosition(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 0.7F, 1.4F);
        if (tickCount > FREE_TICKS + 10) {
            setHealth(Math.max(0.01F, getHealth() - getMaxHealth() / DRAIN_TICKS));
            Vec3 from = position().add(0, 0.4, 0), go = warden.position().add(0, 2.0, 0).subtract(from).scale(0.08);
            level.sendParticles(StoneWatchers.mote(tickCount % 2 == 0 ? CorruptWatcher.RED : CorruptWatcher.BLACK), from.x, from.y, from.z, 0, go.x, go.y, go.z, 1);
            if (tickCount % 17 == 0) level.playSound(null, blockPosition(), SoundEvents.VEX_HURT, SoundSource.HOSTILE, 0.8F, 0.6F);
            if (getHealth() <= 0.02F) explode(level);
        }
    }

    private void explode(ServerLevel level) {
        double y = getY() + 0.4;
        for (int i = 0; i < 70; i++)
            level.sendParticles(StoneWatchers.mote(i % 3 == 0 ? CorruptWatcher.BLACK : CorruptWatcher.RED), getX(), y, getZ(), 0,
                    getRandom().nextGaussian(), getRandom().nextGaussian(), getRandom().nextGaussian(), 0.22);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), y, getZ(), 14, 0.2, 0.2, 0.2, 0.03);
        level.sendParticles(ParticleTypes.EXPLOSION, getX(), y, getZ(), 1, 0, 0, 0, 0);
        level.playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.6F, 1.5F);
        level.playSound(null, blockPosition(), SoundEvents.VEX_DEATH, SoundSource.HOSTILE, 1.0F, 0.6F);
        discard();
    }

    /** No gravity, no collisions, no wandering: it only moves as its speed says. */
    @Override
    public void travel(Vec3 input) {
        setPos(position().add(getDeltaMovement()));
        setDeltaMovement(getDeltaMovement().scale(0.92));
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurtServer(level, source, damage);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.VEX_AMBIENT;
    }

    @Override
    public float getVoicePitch() {
        return 0.55F;
    }
}
