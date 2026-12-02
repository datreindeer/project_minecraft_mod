package com.mechanical.people;

import java.util.EnumSet;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A Wizard of the Wizard Order ({@link Tribe#WIZARDS}): a lone wanderer in a long robe, pointed hat and beard, a staff with a
 * glowing orb in his hand. He goes where he likes and burns monsters he sees with fireballs (a short wind-up with the staff
 * raised, then a cooldown); the fire does not catch on blocks. He can be hurt, and monsters hunt him (MonstersHuntPeople).
 * Six robe colours, chosen at spawn and saved. Boxes and skins: scripts/gen_wizards.py. No trading, teleport or quests yet.
 */
public class Wizard extends PathfinderMob {
    /** Robe colours, in the order of scripts/gen_wizards.py VARIANTS. */
    public static final String[] VARIANTS = {"grey", "white", "blue", "brown", "red", "green"};
    /** Ticks of the casting pose; the fireball leaves the staff when this many are left. */
    public static final int CAST_TICKS = 22, FIRE_AT = 8, RANGE = 20, MIN_RANGE = 4;

    private static final EntityDataAccessor<Integer> VARIANT = SynchedEntityData.defineId(Wizard.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> CASTING = SynchedEntityData.defineId(Wizard.class, EntityDataSerializers.INT);

    private int cooldown;
    private int metTick = -1000;

    public Wizard(EntityType<? extends Wizard> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 30.0).add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    public int variant() {
        return Mth.clamp(entityData.get(VARIANT), 0, VARIANTS.length - 1);
    }

    public void setVariant(int v) {
        entityData.set(VARIANT, Mth.clamp(v, 0, VARIANTS.length - 1));
    }

    /** Ticks left of the casting pose, 0 when at ease. */
    public int casting() {
        return entityData.get(CASTING);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VARIANT, 0).define(CASTING, 0);
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, SpawnGroupData data) {
        setVariant(random.nextInt(VARIANTS.length));
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Variant", variant());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setVariant(input.getIntOr("Variant", 0));
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new FireGoal());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.6));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 5, true, false, (t, l) -> t instanceof Enemy));
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    /** Where the orb on the staff is: out on his right hand side. */
    public Vec3 orbPos() {
        double yaw = yBodyRot * Mth.DEG_TO_RAD;
        return position().add(-Math.cos(yaw) * 0.35 - Math.sin(yaw) * 0.2, 2.3, -Math.sin(yaw) * 0.35 + Math.cos(yaw) * 0.2);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (cooldown > 0) cooldown--;
        int cast = casting();
        if (cast > 0) entityData.set(CASTING, cast - 1);
        // a player who sees him: advancement
        if (tickCount % 20 == 0 && tickCount - metTick > 100)
            for (ServerPlayer p : level.getPlayers(pl -> pl.distanceToSqr(this) < 144 && pl.hasLineOfSight(this))) {
                com.mechanical.FirePit.award(p, "folklore/wizard");
                metTick = tickCount;
            }
        if (tickCount % 6 == 0) { // the orb's glow
            Vec3 o = orbPos();
            level.sendParticles(ParticleTypes.END_ROD, o.x, o.y, o.z, 1, 0.05, 0.05, 0.05, 0.005);
        }
    }

    /** The bolt: a small fireball that burns what it hits but never sets a block alight. */
    private static final class Bolt extends SmallFireball {
        Bolt(Level level, LivingEntity owner, Vec3 movement) {
            super(level, owner, movement);
        }

        @Override
        protected void onHitBlock(BlockHitResult hit) {}
    }

    private void fire(ServerLevel level, LivingEntity target) {
        Vec3 from = orbPos();
        Vec3 d = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(from).normalize();
        Bolt bolt = new Bolt(level, this, d);
        bolt.setPos(from.add(d.scale(0.6)));
        level.addFreshEntity(bolt);
        playSound(SoundEvents.BLAZE_SHOOT, 1.0F, 1.2F);
        level.sendParticles(ParticleTypes.FLAME, from.x, from.y, from.z, 8, 0.15, 0.15, 0.15, 0.02);
    }

    /** Raises the staff, then throws a fireball at the nearest monster in sight, and rests a while. */
    private final class FireGoal extends Goal {
        FireGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = getTarget();
            if (t == null || !t.isAlive() || cooldown > 0) return false;
            double d = distanceTo(t);
            return d >= MIN_RANGE && d <= RANGE && hasLineOfSight(t);
        }

        @Override
        public boolean canContinueToUse() {
            return casting() > 0 && getTarget() != null && getTarget().isAlive();
        }

        @Override
        public void start() {
            getNavigation().stop();
            entityData.set(CASTING, CAST_TICKS);
            playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 1.0F, 1.3F);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity t = getTarget();
            if (t == null) return;
            getLookControl().setLookAt(t, 40, 40);
            if (casting() == FIRE_AT && level() instanceof ServerLevel sl) {
                fire(sl, t);
                cooldown = 50 + random.nextInt(30);
            }
        }

        @Override
        public void stop() {
            entityData.set(CASTING, 0);
        }
    }

    // ---- his voice: low and grumbling

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.WITCH_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WITCH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITCH_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.7F;
    }
}
