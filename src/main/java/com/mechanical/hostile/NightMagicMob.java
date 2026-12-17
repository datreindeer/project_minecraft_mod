package com.mechanical.hostile;

import com.mechanical.magic.SpellParticles;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

/**
 * What the Necromancer, the Mara and the Gast share: the night brought them, so they are gone at dawn ({@link NightMagic#NIGHT_TAG});
 * their pose (synced by vanilla, not saved) tells the client what they are doing, {@link #since} for how long. No body is left of them.
 */
public abstract class NightMagicMob extends Monster {
    /** The colour of its light. */
    final int glow;
    private int poseStart;
    private float anger, angerO;

    protected NightMagicMob(EntityType<? extends NightMagicMob> type, Level level, int glow, int xp) {
        super(type, level);
        this.glow = glow;
        xpReward = xp;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (DATA_POSE.equals(accessor)) poseStart = tickCount;
    }

    /** Ticks in the present pose. */
    public float since(float partialTicks) {
        return tickCount - poseStart + partialTicks;
    }

    /** 0 to 1 and back, slowly: whether it is after someone (client). */
    public float anger(float partialTicks) {
        return Mth.lerp(partialTicks, angerO, anger);
    }

    void pose(Pose pose) {
        if (isAlive()) setPose(pose); // the dead keep DYING
    }

    @Override
    public void aiStep() {
        super.aiStep();
        angerO = anger;
        anger = Mth.approach(anger, isAggressive() ? 1 : 0, 0.08F);
        if (level() instanceof ServerLevel level && tickCount % 20 == 0 && entityTags().contains(NightMagic.NIGHT_TAG) && !level.isDarkOutside()) {
            puff(level, 20);
            discard();
        }
    }

    @Override
    public void die(net.minecraft.world.damagesource.DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level) puff(level, 25);
    }

    /** A burst of its light from all of it. */
    void puff(ServerLevel level, int count) {
        level.sendParticles(SpellParticles.glow(glow, 2), getX(), getY() + getBbHeight() / 2, getZ(), count, 0.3, getBbHeight() / 3, 0.3, 0.05);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, getX(), getY() + getBbHeight() / 2, getZ(), count / 2, 0.3, getBbHeight() / 3, 0.3, 0.02);
    }
}
