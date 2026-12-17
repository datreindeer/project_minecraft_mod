package com.mechanical.hostile;

import java.util.EnumSet;

import com.mechanical.BloodMoon;
import com.mechanical.NightDangers;
import com.mechanical.Sanity;
import com.mechanical.magic.SpellParticles;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * A restless dead that flies, through walls too: it swoops at its prey, draws off again, and now and then stops to scream
 * ({@link Scream}): whoever is near and has not got away when it comes is slowed and shaken. It shuns fire like all the night's things.
 */
public class Gast extends NightMagicMob {
    public static final int GLOW = 0x8CE8FF, SCREAM_WIND = 24, SCREAM_TICKS = 44;
    static final double SCREAM_REACH = 8, FIRE = 10;

    public Gast(EntityType<? extends Gast> type, Level level) {
        super(type, level, GLOW, 10);
        moveControl = new Drift(this);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMonsterAttributes().add(Attributes.MAX_HEALTH, 22).add(Attributes.FOLLOW_RANGE, 26).add(Attributes.ATTACK_DAMAGE, 4);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new Shun());
        goalSelector.addGoal(1, new Scream());
        goalSelector.addGoal(2, new Swoop());
        goalSelector.addGoal(5, new Wander());
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false)); // it feels them through the wall
    }

    /** As vanilla's Vex: nothing stops it. */
    @Override
    public void tick() {
        noPhysics = true;
        super.tick();
        noPhysics = false;
        setNoGravity(true);
        if (!level().isClientSide() && !isNoAi()) setAggressive(getTarget() != null);
        if (level().isClientSide() && random.nextInt(4) == 0) level().addParticle(SpellParticles.glow(GLOW, 1), getRandomX(0.5), getY() + random.nextFloat(), getRandomZ(0.5), 0, -0.02, 0);
    }

    @Override
    protected boolean isAffectedByBlocks() {
        return !isRemoved();
    }

    private boolean afraid(Vec3 at, double reach) {
        return !BloodMoon.isActive(level()) && NightDangers.nearFire(level(), at, reach);
    }

    /** Vanilla's Vex steering: pushed toward the wanted spot, facing what it hunts. */
    static class Drift extends MoveControl<Gast> {
        Drift(Gast gast) {
            super(gast);
        }

        @Override
        public void tick() {
            if (operation != Operation.MOVE_TO) return;
            Vec3 way = new Vec3(wantedX - mob.getX(), wantedY - mob.getY(), wantedZ - mob.getZ());
            double d = way.length();
            if (d < 0.6) {
                operation = Operation.WAIT;
                mob.setDeltaMovement(mob.getDeltaMovement().scale(0.5));
                return;
            }
            mob.setDeltaMovement(mob.getDeltaMovement().add(way.scale(speedModifier * 0.03 / d)));
            Vec3 face = mob.getTarget() == null ? mob.getDeltaMovement() : mob.getTarget().position().subtract(mob.position());
            mob.setYRot((float) Math.toDegrees(-Mth.atan2(face.x, face.z)));
            mob.yBodyRot = mob.getYRot();
        }
    }

    /** Too near a fire: away from it, and whoever sits there is let be. */
    class Shun extends Goal {
        Shun() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return afraid(position(), FIRE);
        }

        @Override
        public void start() {
            BlockPos fire = NightDangers.nearestFire(level(), position(), FIRE);
            setTarget(null);
            pose(Pose.STANDING);
            if (fire == null) return;
            Vec3 to = position().add(position().subtract(Vec3.atCenterOf(fire)).multiply(1, 0, 1).normalize().scale(12));
            getMoveControl().setWantedPosition(to.x, getY() + 2, to.z, 1.4);
        }

        @Override
        public boolean canContinueToUse() {
            return getMoveControl().hasWanted();
        }
    }

    class Scream extends Goal {
        private int ticks, ready = 60;

        Scream() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return getTarget() != null && tickCount >= ready && distanceTo(getTarget()) < SCREAM_REACH - 2;
        }

        @Override
        public boolean canContinueToUse() {
            return ticks < SCREAM_TICKS && getPose() == Pose.ROARING;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            ticks = 0;
            pose(Pose.ROARING);
            playSound(SoundEvents.WARDEN_LISTENING_ANGRY, 1, 1.6F);
        }

        @Override
        public void tick() {
            ticks++;
            setDeltaMovement(getDeltaMovement().scale(0.8));
            if (getTarget() != null) getLookControl().setLookAt(getTarget(), 60, 60);
            if (ticks >= SCREAM_WIND && ticks < SCREAM_WIND + 12 && ticks % 4 == 0 && level() instanceof ServerLevel level) ring(level);
            if (ticks == SCREAM_WIND && level() instanceof ServerLevel level) scream(level);
        }

        @Override
        public void stop() {
            pose(Pose.STANDING);
            ready = tickCount + 160 + random.nextInt(80);
        }
    }

    /** A ring of its light running out from the mouth. */
    private void ring(ServerLevel level) {
        for (int i = 0; i < 20; i++) {
            float a = i * Mth.TWO_PI / 20;
            level.sendParticles(SpellParticles.glow(GLOW, 2), getX() + Mth.cos(a), getEyeY(), getZ() + Mth.sin(a), 0, Mth.cos(a), 0, Mth.sin(a), 0.45);
        }
    }

    void scream(ServerLevel level) {
        playSound(SoundEvents.GHAST_SCREAM, 1.5F, 0.6F);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SCREAM_REACH),
                e -> (e instanceof Player p && !p.isCreative() && !p.isSpectator() || e == getTarget()) && distanceTo(e) < SCREAM_REACH)) {
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 2));
            if (e instanceof Player p) Sanity.set(p, Sanity.of(p) - 5);
        }
    }

    /** In through the prey with the claws out, and off again into the dark before the next one. */
    class Swoop extends Goal {
        private int ready, ticks;
        private boolean off;

        Swoop() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return getTarget() != null && getTarget().isAlive() && tickCount >= ready;
        }

        @Override
        public boolean canContinueToUse() {
            return ticks < 120 && getTarget() != null && getTarget().isAlive() && (!off || getMoveControl().hasWanted());
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            off = false;
            ticks = 0;
        }

        @Override
        public void tick() {
            ticks++;
            LivingEntity prey = getTarget();
            if (off || prey == null) return;
            if (afraid(prey.position(), 6)) {
                setTarget(null);
                return;
            }
            getMoveControl().setWantedPosition(prey.getX(), prey.getY() + 0.4, prey.getZ(), 1);
            if (!getBoundingBox().inflate(0.2).intersects(prey.getBoundingBox()) || !(level() instanceof ServerLevel level)) return;
            swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
            doHurtTarget(level, prey);
            off = true;
            float a = random.nextFloat() * Mth.TWO_PI;
            getMoveControl().setWantedPosition(prey.getX() + Mth.cos(a) * 6, prey.getY() + 2.5, prey.getZ() + Mth.sin(a) * 6, 1);
        }

        @Override
        public void stop() {
            ready = tickCount + 20 + random.nextInt(30);
        }
    }

    class Wander extends Goal {
        Wander() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return getTarget() == null && !getMoveControl().hasWanted() && random.nextInt(reducedTickDelay(20)) == 0;
        }

        @Override
        public boolean canContinueToUse() {
            return false;
        }

        /** Never far from the ground, above or below: else it would drift off into the rock. */
        @Override
        public void start() {
            double x = getX() + random.nextInt(15) - 7, z = getZ() + random.nextInt(15) - 7;
            int ground = level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
            double y = Math.abs(ground - getY()) < 12 ? ground + 1 + random.nextInt(3) : getY();
            getMoveControl().setWantedPosition(x, y, z, 0.5);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.VEX_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.VEX_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.VEX_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.5F + random.nextFloat() * 0.1F;
    }
}
