package com.mechanical.hostile;

import java.util.List;

import com.mechanical.mixin.PhantomAccessor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * The Mother Phantom (docs/hostile-mobs-plan.md): a mini boss of the day, a phantom three times the size that wheels over a
 * player with a brood of 6-8 ordinary phantoms. While she lives they do not burn (mixin.MobSunBurnMixin); when she dies they
 * catch fire. Now and then she hatches a new one, up to {@link #BROOD_MAX}. She never despawns: prey she cannot reach she
 * leaves for the place she came to, and hunts again from there. She spits volleys of {@link PhantomFang}s at where her prey stands, and stoops on it: both after a clear
 * warning. A stoop that misses leaves her on the ground for a few seconds, the chance for a sword. Under half health she
 * spits more, stoops oftener and sends more of the brood at once. No Monster: the night's rules (fear of fire, stalking,
 * torches) are for walkers. Drawn by client.hostile.MotherPhantomClient.
 */
public class MotherPhantom extends Mob implements Enemy {
    public static final int FLY = 0, SPIT = 1, WARN = 2, DIVE = 3, GROUNDED = 4;
    private static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(MotherPhantom.class, EntityDataSerializers.INT);
    static final String BROOD_TAG = "mechanical.mother_brood";
    static final int BROOD_MIN = 6, BROOD_MAX = 8;
    /** A new one of the brood: each second 1 in this many, while there are fewer than {@link #BROOD_MAX}. */
    static final int HATCH_ONE_IN = 12;
    static final double RING = 13, ABOVE = 12, HUNT_RANGE = 64, LOSE_RANGE = 96, BROOD_RANGE = 96;
    /** Spit: mouth open, then one fang every {@link #FANG_EVERY} ticks. Stoop: hanging in the air, the aim locked for the last {@link #LOCK} ticks. */
    static final int SPIT_WIND = 24, FANG_EVERY = 4, WARN_TICKS = 30, LOCK = 8, DIVE_MAX = 50, GIVE_UP = 1200;
    static final float DIVE_DAMAGE = 12;
    private static final double DIVE_SPEED = 1.25;
    private static final int BLEND = 7;
    private static final DustParticleOptions STREAK = new DustParticleOptions(0xDCE6FF, 0.7F);
    /** One beat of her wings (a phantom's takes 49 ticks, but hers are heavy strokes). */
    public static final int FLAP_TICKS = 36;

    private final ServerBossEvent bossEvent = new ServerBossEvent(getUUID(), Component.translatable("entity.mechanical.mother_phantom"),
            BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.NOTCHED_10);
    private boolean hatched;
    private int actionTicks, cooldown = 120, attacks, unseen;
    private Vec3 aim = Vec3.ZERO, home;

    // client: for the blend between poses and the bank into a turn
    private int lastAction, actionStart = -100;
    private float bank, bankO;

    public MotherPhantom(EntityType<? extends MotherPhantom> type, Level level) {
        super(type, level);
        setNoGravity(true);
        xpReward = 50;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 150.0).add(Attributes.ATTACK_DAMAGE, DIVE_DAMAGE).add(Attributes.ARMOR, 4.0)
                .add(Attributes.FOLLOW_RANGE, HUNT_RANGE).add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(ACTION, FLY);
    }

    public int action() {
        return entityData.get(ACTION);
    }

    public void setAction(int action) {
        entityData.set(ACTION, action);
        actionTicks = 0;
    }

    boolean enraged() {
        return getHealth() < getMaxHealth() / 2;
    }

    // ---- the brood

    public static boolean isBrood(Entity e) {
        return e.entityTags().contains(BROOD_TAG);
    }

    List<Phantom> brood() {
        return level().getEntitiesOfClass(Phantom.class, getBoundingBox().inflate(BROOD_RANGE), p -> p.isAlive() && isBrood(p));
    }

    /** On her first tick, not in finalizeSpawn: a spawn that is refused must not leave a brood behind. */
    private void hatch(ServerLevel level) {
        hatched = true;
        int n = BROOD_MIN + getRandom().nextInt(BROOD_MAX - BROOD_MIN + 1);
        for (int i = 0; i < n; i++) {
            float a = Mth.TWO_PI * i / n;
            young(level, BlockPos.containing(getX() + Mth.cos(a) * 5, getY() + 1 + i % 3, getZ() + Mth.sin(a) * 5));
        }
    }

    private void young(ServerLevel level, BlockPos at) {
        Phantom p = EntityTypes.PHANTOM.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (p == null) return;
        p.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, getYRot(), 0);
        p.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.MOB_SUMMONED, null);
        p.addTag(BROOD_TAG);
        level.addFreshEntity(p);
    }

    /** One more of the brood, out of her own body, unless it is full. */
    void hatchOne(ServerLevel level) {
        if (brood().size() >= BROOD_MAX) return;
        young(level, blockPosition());
        level.sendParticles(ParticleTypes.POOF, getX(), getY(), getZ(), 15, 0.8, 0.4, 0.8, 0.03);
        cry(SoundEvents.PHANTOM_FLAP, 3, 1.2F);
    }

    /** Those with nothing to do wheel round her; now and then she sends one more at her prey. */
    private void lead(LivingEntity prey) {
        List<Phantom> idle = brood();
        int busy = idle.size();
        idle.removeIf(p -> p.getTarget() != null);
        busy -= idle.size();
        for (Phantom p : idle) ((PhantomAccessor) p).mechanical$setAnchor(blockPosition().above(2));
        if (prey != null && !idle.isEmpty() && busy < (enraged() ? 3 : 2)) idle.get(getRandom().nextInt(idle.size())).setTarget(prey);
    }

    /** Without her they catch fire. */
    private void orphan() {
        for (Phantom p : brood()) {
            p.removeTag(BROOD_TAG);
            p.igniteForSeconds(30);
        }
    }

    // ---- flight and attacks

    /** Sets her on a player: the scream that tells them she is there. */
    void hunt(Player p) {
        setTarget(p);
        cooldown = 140; // time to pass over first
        cry(SoundEvents.PHANTOM_AMBIENT, 6, 0.4F);
    }

    private void cry(SoundEvent sound, float volume, float pitch) {
        if (!isSilent()) level().playSound(null, getX(), getY(), getZ(), sound, SoundSource.HOSTILE, volume, pitch);
    }

    private static boolean prey(LivingEntity e) {
        return e.isAlive() && !(e instanceof Player p && (p.isCreative() || p.isSpectator()));
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (!hatched) hatch(level);
        bossEvent.setProgress(getHealth() / getMaxHealth());
        if (home == null) home = position();
        LivingEntity target = getTarget();
        if (target != null && (!prey(target) || distanceToSqr(target) > LOSE_RANGE * LOSE_RANGE)) {
            setTarget(null);
            target = null;
        }
        if (target == null && tickCount % 20 == 0
                && level.getNearestPlayer(this, HUNT_RANGE) instanceof Player p && prey(p) && hasLineOfSight(p)) {
            hunt(p);
            target = getTarget();
        }
        if (tickCount % 20 == 0) {
            if (action() == FLY && getRandom().nextInt(HATCH_ONE_IN) == 0) hatchOne(level);
            lead(target);
        }
        actionTicks++;
        switch (action()) {
            case SPIT -> spit(level, target);
            case WARN -> warn(target);
            case DIVE -> dive(level);
            case GROUNDED -> grounded(level);
            default -> fly(target);
        }
        face(target);
    }

    /** A ring round her prey (or her home), clear of the ground below her; the next attack when the time has come. */
    private void fly(LivingEntity target) {
        wheel(target, 0.65);
        if (target == null) return;
        if (!hasLineOfSight(target)) {
            if (++unseen >= GIVE_UP) { // under a roof too long: back home, until she sees someone again
                unseen = 0;
                setTarget(null);
            }
            return;
        }
        unseen = 0;
        if (--cooldown > 0) return;
        boolean stoop = ++attacks % (enraged() ? 2 : 3) == 0;
        setAction(stoop ? WARN : SPIT);
        cry(stoop ? SoundEvents.PHANTOM_DEATH : SoundEvents.PHANTOM_AMBIENT, 5, stoop ? 0.5F : 0.35F);
    }

    private void wheel(LivingEntity target, double speed) {
        Vec3 mid = target != null ? target.position() : home.subtract(0, ABOVE, 0);
        double a = Math.atan2(getZ() - mid.z, getX() - mid.x) + 0.45;
        double x = mid.x + Math.cos(a) * RING, z = mid.z + Math.sin(a) * RING;
        double ground = level().getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z)) + 5;
        steer(new Vec3(x, Math.max(mid.y + ABOVE, ground), z), speed);
    }

    private void steer(Vec3 to, double speed) {
        Vec3 way = to.subtract(position());
        Vec3 want = way.length() <= speed ? way : way.normalize().scale(speed);
        setDeltaMovement(getDeltaMovement().lerp(want, 0.12).add(0, horizontalCollision ? 0.12 : 0, 0)); // over the cliff, not into it
    }

    private void spit(ServerLevel level, LivingEntity target) {
        wheel(target, 0.35);
        if (target == null) {
            rest(60);
            return;
        }
        int shot = actionTicks - SPIT_WIND, fangs = enraged() ? 8 : 5;
        if (shot < 0 || shot % FANG_EVERY != 0) return;
        if (shot / FANG_EVERY >= fangs) rest(enraged() ? 70 : 100);
        else spitFang(level, target);
    }

    /** One fang from her mouth, straight at where the prey is now: whoever keeps running sideways is missed. */
    PhantomFang spitFang(ServerLevel level, LivingEntity target) {
        PhantomFang fang = HostileMobs.PHANTOM_FANG.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        Vec3 mouth = position().add(Vec3.directionFromRotation(0, getYRot()).scale(2.2)).add(0, 0.5, 0);
        fang.setOwner(this);
        fang.snapTo(mouth.x, mouth.y, mouth.z);
        Vec3 to = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(mouth);
        fang.shoot(to.x, to.y + to.horizontalDistance() * 0.06, to.z, PhantomFang.SPEED, 2.5F);
        level.addFreshEntity(fang);
        cry(SoundEvents.PHANTOM_BITE, 2, 0.6F);
        return fang;
    }

    private void warn(LivingEntity target) {
        setDeltaMovement(getDeltaMovement().scale(0.8).add(0, 0.015, 0));
        if (target == null) {
            rest(60);
            return;
        }
        if (actionTicks <= WARN_TICKS - LOCK) aim = target.position();
        if (actionTicks < WARN_TICKS) return;
        aim = aim.subtract(position()).normalize().scale(DIVE_SPEED); // from here on the way she falls, not the spot
        setAction(DIVE);
        cry(SoundEvents.PHANTOM_SWOOP, 4, 0.5F);
    }

    /** Straight down the locked line: what is in the way is struck and she climbs; the ground stops her. */
    private void dive(ServerLevel level) {
        if (actionTicks > 1 && (horizontalCollision || verticalCollision)) {
            setAction(GROUNDED);
            setDeltaMovement(Vec3.ZERO);
            cry(SoundEvents.PHANTOM_HURT, 3, 0.4F);
            BlockState floor = level.getBlockState(blockPosition().below());
            if (!floor.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, floor), getX(), getY() + 0.2, getZ(), 60, 1.6, 0.2, 1.6, 0.1);
            level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.2, getZ(), 20, 1.8, 0.2, 1.8, 0.02);
            return;
        }
        setDeltaMovement(aim);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.4), e -> e != this && !(e instanceof Phantom) && prey(e))) {
            if (doHurtTarget(level, e)) {
                cry(SoundEvents.PHANTOM_BITE, 3, 0.5F);
                e.push(aim.x * 0.8, 0.35, aim.z * 0.8);
                e.syncVelocity = true;
            }
            setDeltaMovement(aim.x * 0.6, 0.5, aim.z * 0.6);
            rest(enraged() ? 80 : 110);
            return;
        }
        if (actionTicks > DIVE_MAX) rest(80);
    }

    private void grounded(ServerLevel level) {
        setDeltaMovement(0, -0.3, 0);
        if (actionTicks < (enraged() ? 60 : 80)) return;
        level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.2, getZ(), 12, 1.8, 0.2, 1.8, 0.05);
        cry(SoundEvents.PHANTOM_FLAP, 3, 0.5F);
        setDeltaMovement(0, 0.7, 0);
        rest(90);
    }

    private void rest(int ticks) {
        cooldown = ticks;
        setAction(FLY);
    }

    private void face(LivingEntity target) {
        if (action() == GROUNDED) {
            setXRot(0);
            return;
        }
        Vec3 go = action() == WARN && target != null ? target.position().subtract(position()) : getDeltaMovement();
        if (go.horizontalDistanceSqr() < 1.0E-4) return;
        setYRot(Mth.approachDegrees(getYRot(), (float) Math.toDegrees(Math.atan2(go.z, go.x)) - 90, action() == FLY ? 7 : 14));
        yBodyRot = yHeadRot = getYRot();
        float pitch = action() == WARN ? 0 : (float) Math.toDegrees(Math.atan2(-go.y, go.horizontalDistance()));
        setXRot(Mth.approachDegrees(getXRot(), Mth.clamp(pitch, -60, 60), 8)); // positive: nose down
    }

    /** She only flies (the steering is the friction); dead, she falls out of the sky. */
    @Override
    public void travel(Vec3 input) {
        if (isDeadOrDying()) setDeltaMovement(getDeltaMovement().scale(0.95).add(0, -0.08, 0));
        move(MoverType.SELF, getDeltaMovement());
        resetFallDistance();
    }

    @Override
    protected void checkFallDamage(double dy, boolean onGround, BlockState state, BlockPos pos) {}

    @Override
    public boolean onClimbable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                yBodyRot = yHeadRot = getYRot();
            }
        };
    }

    /** She stays until she is killed (only peaceful takes her away). */
    @Override
    public boolean requiresCustomPersistence() {
        return true;
    }

    /** Whoever hits her becomes her prey, also after she gave up on one she could not reach. */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && source.getEntity() instanceof LivingEntity by && by != this && !(by instanceof Phantom) && prey(by)) {
            unseen = 0;
            if (getTarget() == null) setTarget(by);
        }
        return hurt;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!level().isClientSide()) orphan();
    }

    /** Gone for good without dying (peaceful): the brood goes with her. Unloading keeps them. */
    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide() && reason == RemovalReason.DISCARDED) orphan();
        super.remove(reason);
        bossEvent.removeAllPlayers();
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putBoolean("hatched", hatched);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);
        hatched = in.getBooleanOr("hatched", false);
    }

    // ---- client

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ACTION.equals(key) && level().isClientSide()) actionStart = tickCount;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide()) return;
        if (tickCount - actionStart >= BLEND) lastAction = action();
        bankO = bank;
        bank += (Mth.clamp(Mth.wrapDegrees(getYRot() - yRotO) * 6, -35, 35) - bank) * 0.12F;
        Vec3 ahead = Vec3.directionFromRotation(0, getYRot());
        if (action() == DIVE) for (int i = 0; i < 8; i++) { // two streaks of air torn off the wings, along the way she came
            int s = i % 2 * 2 - 1;
            level().addParticle(STREAK, Mth.lerp(i / 8.0, xo, getX()) - ahead.z * 2.2 * s, Mth.lerp(i / 8.0, yo, getY()) + 1,
                    Mth.lerp(i / 8.0, zo, getZ()) + ahead.x * 2.2 * s, 0, 0, 0);
        }
        if (action() == SPIT) level().addParticle(PhantomFang.GLOW, getX() + ahead.x * 2.2 + (random.nextDouble() - 0.5) * 0.6, getY() - 0.1,
                getZ() + ahead.z * 2.2 + (random.nextDouble() - 0.5) * 0.6, 0, 0, 0); // drops of it from the open mouth
        if (action() != GROUNDED && !isDeadOrDying() && tickCount % FLAP_TICKS == 0)
            level().playLocalSound(this, SoundEvents.ENDER_DRAGON_FLAP, getSoundSource(), 1.6F, 0.8F + random.nextFloat() * 0.1F);
    }

    /** The pose she comes from, until {@link #blend} reaches 1. */
    public int lastAction() {
        return lastAction;
    }

    public float blend(float partial) {
        return Mth.clamp((tickCount - actionStart + partial) / BLEND, 0, 1);
    }

    /** Degrees she leans into a turn. */
    public float bank(float partial) {
        return Mth.lerp(partial, bankO, bank);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return true;
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.HOSTILE;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.PHANTOM_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PHANTOM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PHANTOM_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 2.5F;
    }

    @Override
    public float getVoicePitch() {
        return 0.45F + random.nextFloat() * 0.08F;
    }
}
