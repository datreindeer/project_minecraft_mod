package com.mechanical.wildlife.deep;

import com.mechanical.Mechanical;
import com.mechanical.wildlife.Predator;
import com.mechanical.wildlife.WildAnimal;
import com.mechanical.wildlife.underground.Underground;
import com.mechanical.wildlife.underground.Vittra;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WallClimberNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Cave cricket: a small, humpbacked, wingless cricket of the shallow caves (Y 40 to 0) with feelers longer than itself and
 * great jumping legs. They come in swarms on the cave floor and crawl up the walls. Harmless: whatever comes within
 * {@link #HOP_RANGE} blocks (a player not sneaking, or any other creature on the move) sends it hopping away. Now and then
 * it chirps, and every Vittra within {@link #HEARD_RANGE} blocks hears it and comes to hunt it (Vittra#hearChirp): where the
 * crickets sing, the vittra are near. They fall silent when a player comes within {@link #HUSH_RANGE} blocks. No carcass: it
 * drops itself (loot table), snare bait or a roasted mouthful.
 */
public class CaveCricket extends WildAnimal implements Underground.Fearless {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/wildlife/cave_cricket.png");
    /** Up a wall (synced for the model: drawn head up, belly to the rock). */
    private static final EntityDataAccessor<Boolean> ON_WALL = SynchedEntityData.defineId(CaveCricket.class, EntityDataSerializers.BOOLEAN);
    static final double HOP_RANGE = 4, HOP_RANGE_SNEAKING = 1.5, HEARD_RANGE = 16, HUSH_RANGE = 6;
    static final int CHIRP_MIN = 160, CHIRP_SPREAD = 240;
    private int nextChirp = CHIRP_MIN;

    public CaveCricket(EntityType<? extends CaveCricket> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createAnimalAttributes().add(Attributes.MAX_HEALTH, 2.0).add(Attributes.MOVEMENT_SPEED, 0.2);
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.removeAllGoals(g -> g.getClass().getSimpleName().equals("GrazeGoal"));
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WallClimberNavigation(this, level);
    }

    @Override
    public boolean onClimbable() {
        return horizontalCollision;
    }

    public boolean onWall() {
        return entityData.get(ON_WALL);
    }

    /** Drawn clinging to a wall (set each tick from its own climbing; pictures and tests set it on a held one). */
    public void showOnWall(boolean wall) {
        if (wall != onWall()) entityData.set(ON_WALL, wall);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ON_WALL, false);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide()) return;
        if (!isNoAi()) showOnWall(horizontalCollision && !onGround());
        if ((tickCount + getId()) % 5 == 0) {
            Entity scare = scare();
            if (scare != null && (onGround() || onWall())) hopFrom(scare.position());
        }
        if (--nextChirp <= 0) {
            nextChirp = CHIRP_MIN + random.nextInt(CHIRP_SPREAD);
            if (level().getNearestPlayer(this, HUSH_RANGE) == null) chirp();
        }
        // now and then a hop of its own while it wanders
        if (onGround() && getNavigation().isInProgress() && random.nextInt(60) == 0) {
            Vec3 d = getDeltaMovement();
            setDeltaMovement(d.x * 2.5, 0.32, d.z * 2.5);
        }
    }

    /** What makes it hop: the nearest player (not sneaking, or very close) or other creature on the move within range. */
    Entity scare() {
        for (Entity e : level().getEntities(this, new AABB(blockPosition()).inflate(HOP_RANGE), e -> e.isAlive() && !(e instanceof CaveCricket))) {
            if (e instanceof Player p) {
                if (p.isSpectator() || p.isCreative()) continue;
                if (!p.isShiftKeyDown() && distanceTo(p) < HOP_RANGE || distanceTo(p) < HOP_RANGE_SNEAKING) return p;
            } else if (e instanceof net.minecraft.world.entity.LivingEntity l && l.getDeltaMovement().horizontalDistanceSqr() > 0.001 && distanceTo(l) < HOP_RANGE) {
                return l;
            }
        }
        return null;
    }

    /** A long jump away from {@code from} (off the wall, if it clings to one). */
    public void hopFrom(Vec3 from) {
        Vec3 away = position().subtract(from).horizontal();
        if (away.lengthSqr() < 1.0E-4) away = new Vec3(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5);
        double angle = (random.nextDouble() - 0.5) * 1.2; // not straight away: crickets scatter
        away = away.normalize().yRot((float) angle).scale(0.38);
        setDeltaMovement(away.x, 0.42, away.z);
        setYRot((float) (Math.atan2(-away.x, away.z) * 180 / Math.PI));
        yBodyRot = getYRot();
        getNavigation().stop();
        needsSync = true;
    }

    /** Chirps: the sound, and every vittra in earshot comes for it. Returns how many vittra heard. */
    public int chirp() {
        playSound(DeepFauna.CRICKET_CHIRP, 0.6F, 0.9F + random.nextFloat() * 0.25F);
        int heard = 0;
        for (Vittra v : level().getEntitiesOfClass(Vittra.class, getBoundingBox().inflate(HEARD_RANGE))) if (v.hearChirp(this)) heard++;
        return heard;
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return entityTags().contains(Predator.NIGHT_TAG);
    }

    @Override
    public Identifier texture() {
        return TEXTURE;
    }

    @Override
    public WaterHabit waterHabit() {
        return WaterHabit.POOR;
    }

    @Override
    protected float babyChance() {
        return 0.0F;
    }

    @Override
    public double fearMultiplier() {
        return 0.0; // it hops instead of running (scare)
    }

    @Override
    protected boolean sleepTime() {
        return false;
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageModifier, DamageSource source) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null; // chirp() instead
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SILVERFISH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SILVERFISH_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 1.8F;
    }

    @Override
    protected void playStepSound(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {}
}
