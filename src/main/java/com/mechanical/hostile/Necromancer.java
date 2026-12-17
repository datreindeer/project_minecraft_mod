package com.mechanical.hostile;

import java.util.EnumSet;
import java.util.UUID;

import com.mechanical.magic.SpellBolt;
import com.mechanical.magic.SpellParticles;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Keeps its distance and lets the dead do the work: it calls up to {@link #MOST} Draugr at a time out of the ground round its
 * prey ({@link Raise}: a good blow while it calls breaks it off), and throws weak bolts of grave light. The Draugr it raised
 * crumble the moment it is gone ({@link Bound}). It raises {@link #IN_ALL} in its life, so nobody farms it for bodies.
 */
public class Necromancer extends NightMagicMob {
    public static final int GLOW = 0x7DFF5E, RAISE_TICKS = 50, CAST_TICKS = 16;
    static final int MOST = 3, IN_ALL = 6;
    static final float BREAKS_CALL = 4;
    static final String BOUND = "mechanical.raised:";
    private int raised;

    public Necromancer(EntityType<? extends Necromancer> type, Level level) {
        super(type, level, GLOW, 20);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createMonsterAttributes().add(Attributes.MAX_HEALTH, 40).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.FOLLOW_RANGE, 28).add(Attributes.ATTACK_DAMAGE, 4);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new Raise());
        goalSelector.addGoal(2, new Cast());
        goalSelector.addGoal(3, new KeepAway());
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 10));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && damage >= BREAKS_CALL && getPose() == Pose.ROARING) {
            pose(Pose.STANDING); // Raise sees it and stops
            playSound(SoundEvents.FIRE_EXTINGUISH, 1, 0.7F);
        }
        return hurt;
    }

    /** It calls: both hands up, the staff alight; green light gathers where the graves will open, then they come. */
    class Raise extends Goal {
        private int ticks, ready;

        Raise() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return getTarget() != null && tickCount >= ready && raised < IN_ALL && onGround() && distanceTo(getTarget()) < 20 && bound() == 0;
        }

        @Override
        public boolean canContinueToUse() {
            return ticks < RAISE_TICKS && getPose() == Pose.ROARING;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            ticks = 0;
            getNavigation().stop();
            pose(Pose.ROARING);
            playSound(SoundEvents.EVOKER_PREPARE_SUMMON, 1.2F, 0.7F);
        }

        @Override
        public void tick() {
            ticks++;
            if (getTarget() != null) getLookControl().setLookAt(getTarget(), 30, 30);
            if (ticks == RAISE_TICKS && level() instanceof ServerLevel level) raise(level);
        }

        @Override
        public void stop() {
            pose(Pose.STANDING);
            ready = tickCount + (ticks < RAISE_TICKS ? 100 : 240);
        }
    }

    private int bound() {
        String tag = BOUND + getUUID();
        return level().getEntitiesOfClass(Zombie.class, getBoundingBox().inflate(40), z -> z.isAlive() && z.entityTags().contains(tag)).size();
    }

    /** Opens the graves: Draugr between it and its prey, where there is room to stand. */
    void raise(ServerLevel level) {
        LivingEntity prey = getTarget();
        Vec3 mid = prey == null ? position() : prey.position().add(position().subtract(prey.position()).scale(0.4));
        int called = 0;
        for (int i = 0; i < 24 && called < MOST && raised < IN_ALL; i++) {
            BlockPos at = NightMagic.standing(level, BlockPos.containing(mid.x + random.nextInt(7) - 3, mid.y, mid.z + random.nextInt(7) - 3));
            if (at == null) continue;
            Zombie draugr = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (draugr == null) return;
            draugr.addTag(BOUND + getUUID());
            draugr.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random.nextFloat() * 360, 0);
            if (!level.noCollision(draugr) || !level.addFreshEntity(draugr)) continue;
            if (prey != null) draugr.setTarget(prey);
            level.sendParticles(SpellParticles.glow(GLOW, 2.5F), at.getX() + 0.5, at.getY() + 0.3, at.getZ() + 0.5, 14, 0.35, 0.3, 0.35, 0.03);
            called++;
            raised++;
        }
        playSound(SoundEvents.EVOKER_CAST_SPELL, 1.2F, 0.6F);
    }

    /** On every Draugr it called (goals are not saved; the tag is): no Necromancer, no Draugr. */
    static void bind(Zombie draugr) {
        for (String tag : draugr.entityTags()) if (tag.startsWith(BOUND)) {
            draugr.goalSelector.addGoal(0, new Bound(draugr, UUID.fromString(tag.substring(BOUND.length()))));
            return;
        }
    }

    static class Bound extends Goal {
        private final Zombie mob;
        private final UUID master;
        private boolean seen;

        Bound(Zombie mob, UUID master) {
            this.mob = mob;
            this.master = master;
        }

        @Override
        public boolean canUse() {
            if (!(mob.level() instanceof ServerLevel level)) return false;
            boolean here = level.getEntity(master) instanceof Necromancer n && n.isAlive();
            seen |= here;
            return !here && (seen || mob.tickCount > 200); // after a reload its master may come a little later
        }

        @Override
        public void start() {
            if (!(mob.level() instanceof ServerLevel level)) return;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BONE_BLOCK.defaultBlockState()), mob.getX(), mob.getY() + 0.8, mob.getZ(), 40, 0.25, 0.5, 0.25, 0.05);
            level.sendParticles(SpellParticles.glow(GLOW, 2), mob.getX(), mob.getY() + 1, mob.getZ(), 8, 0.2, 0.5, 0.2, 0.04);
            mob.playSound(SoundEvents.SKELETON_DEATH, 1, 0.6F);
            mob.discard();
        }
    }

    /** A bolt of grave light: slow enough to step out of the way of. */
    class Cast extends Goal {
        private int ticks, ready;

        Cast() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return getTarget() != null && tickCount >= ready && distanceTo(getTarget()) < 16 && getSensing().hasLineOfSight(getTarget());
        }

        @Override
        public boolean canContinueToUse() {
            return ticks < CAST_TICKS + 6 && getTarget() != null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            ticks = 0;
            getNavigation().stop();
            pose(Pose.SHOOTING);
        }

        @Override
        public void tick() {
            ticks++;
            LivingEntity prey = getTarget();
            if (prey == null) return;
            getLookControl().setLookAt(prey, 60, 60);
            if (ticks != CAST_TICKS) return;
            Vec3 from = getEyePosition().add(Vec3.directionFromRotation(0, yHeadRot).scale(0.8)).subtract(0, 0.3, 0);
            SpellBolt.shoot(NightMagic.GRAVE_BOLT, Necromancer.this, from, prey.getBoundingBox().getCenter().subtract(from), (float) getAttributeValue(Attributes.ATTACK_DAMAGE));
            playSound(SoundEvents.BLAZE_SHOOT, 0.7F, 1.5F);
        }

        @Override
        public void stop() {
            pose(Pose.STANDING);
            ready = tickCount + 50 + random.nextInt(30);
        }
    }

    /** Backs off from what comes near, closes in on what it cannot reach. */
    class KeepAway extends Goal {
        KeepAway() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            LivingEntity prey = getTarget();
            if (prey == null) return false;
            double d = distanceTo(prey);
            if (d < 8) {
                Vec3 away = DefaultRandomPos.getPosAway(Necromancer.this, 12, 5, prey.position());
                return away != null && getNavigation().moveTo(away.x, away.y, away.z, 1.15);
            }
            return (d > 14 || !getSensing().hasLineOfSight(prey)) && getNavigation().moveTo(prey, 1);
        }

        @Override
        public boolean canContinueToUse() {
            return getTarget() != null && !getNavigation().isDone() && distanceTo(getTarget()) > 6 && tickCount % 20 != 0;
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.EVOKER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.EVOKER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.EVOKER_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.65F;
    }
}
