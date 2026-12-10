package com.mechanical.people;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mechanical.FirePit;
import com.mechanical.worldgen.SpawnMonument;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * The Spawn Spirit: a pale blue apparition that keeps the ruined platform where the world begins (worldgen.SpawnMonument).
 * It drifts over its post, turns to whoever comes near, and now and then lifts its arms and draws the light of the
 * monument's orbs into its hands. Nothing harms it, it harms nothing, it cannot be pushed. Right-click: it welcomes you.
 * Boxes and skins: scripts/gen_spawn_monument.py.
 */
public class SpawnSpirit extends PathfinderMob {
    /** Ticks left of drawing the orbs' light (arms raised), synced for the model. */
    private static final EntityDataAccessor<Integer> CASTING = SynchedEntityData.defineId(SpawnSpirit.class, EntityDataSerializers.INT);
    public static final int CAST_TICKS = 70, CAST_EVERY = 300, GLOW = 0x9FE8FF, PALE = 0xE8FBFF;
    /** How far it may drift from its post before it is drawn back. */
    static final double LEASH = 1.5;

    @Nullable BlockPos post;
    private final List<BlockPos> orbs = new ArrayList<>();

    public SpawnSpirit(EntityType<? extends SpawnSpirit> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setNoGravity(true);
        noPhysics = true;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 100.0).add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 16.0);
    }

    /** Puts it on its post (feet height on the platform), facing {@code yaw}. */
    public void setUp(BlockPos at, float yaw) {
        post = at.immutable();
        snapTo(at.getX() + 0.5, at.getY() + 0.2, at.getZ() + 0.5, yaw, 0);
        yBodyRot = yHeadRot = yaw;
    }

    public @Nullable BlockPos post() {
        return post;
    }

    public int casting() {
        return entityData.get(CASTING);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CASTING, 0);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (post != null) output.store("post", BlockPos.CODEC, post);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        post = input.read("post", BlockPos.CODEC).orElse(null);
        setNoGravity(true);
        noPhysics = true;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 14.0F, 1.0F));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(net.minecraft.world.entity.Entity entity) {}

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurtServer(level, source, damage);
    }

    // ---- its drift and its magic ----

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        setDeltaMovement(Vec3.ZERO);
        if (post != null) {
            // a slow figure of eight over its post
            double t = tickCount * 0.012;
            Vec3 want = new Vec3(post.getX() + 0.5 + Math.sin(t) * 0.35, post.getY() + 0.2, post.getZ() + 0.5 + Math.sin(2 * t) * 0.18);
            Vec3 step = want.subtract(position());
            if (step.lengthSqr() > LEASH * LEASH) {
                burst(level);
                teleportTo(want.x, want.y, want.z);
            } else setPos(position().add(step.scale(0.08)));
        }
        // a slow helix of motes round it, and now and then one shed upward
        if (tickCount % 5 == 0) {
            double a = tickCount * 0.09;
            for (int i = 0; i < 2; i++)
                level.sendParticles(StoneWatchers.orbit(i == 0 ? GLOW : PALE), getX(), getY() + 0.2, getZ(), 0, 0.6, 0.03, a + i * Math.PI, 1.0);
        }
        if (tickCount % 4 == 0) // its tail of light thinning away into motes
            level.sendParticles(StoneWatchers.mote(getRandom().nextBoolean() ? GLOW : PALE), getX() + (getRandom().nextDouble() - 0.5) * 0.3,
                    getY() + 0.15 + getRandom().nextDouble() * 0.3, getZ() + (getRandom().nextDouble() - 0.5) * 0.3, 1, 0.08, 0.05, 0.08, 0.004);
        if (tickCount % 17 == 0)
            level.sendParticles(StoneWatchers.mote(GLOW), getX(), getY() + 1.2, getZ(), 0, (getRandom().nextDouble() - 0.5) * 0.4, 1.0, (getRandom().nextDouble() - 0.5) * 0.4, 0.02);
        if (tickCount % SWEEP_EVERY == 3 && post != null) sweep(level);
        int cast = casting();
        if (cast > 0) {
            entityData.set(CASTING, cast - 1);
            draw(level, cast);
        } else if (tickCount % CAST_EVERY == 0) {
            orbs.clear();
            orbs.addAll(SpawnMonument.orbsNear(level, blockPosition(), 12));
            if (!orbs.isEmpty()) {
                entityData.set(CASTING, CAST_TICKS);
                level.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.NEUTRAL, 0.9F, 1.4F);
            }
        }
    }

    /** How often it looks for hostile mobs on its ground, and how many it deals with each look. */
    static final int SWEEP_EVERY = 10, SWEEP_MAX = 3;

    /**
     * Its magic: a hostile mob on the World Spawn ground (walked in, lured, loaded from disk) is hit by a beam of light from
     * the spirit and turns to light-blue dust. It is discarded, not killed: no drops, no XP, no carcass, no death event.
     * Only monsters and Enemies (SpawnGround#hostile): never people, animals, pets or watchers. Returns how many it dusted.
     */
    public int sweep(ServerLevel level) {
        if (post == null || !SpawnMonument.isProtected(level, post)) return 0;
        int n = 0;
        for (net.minecraft.world.entity.Mob mob : level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, SpawnMonument.ground(post),
                m -> m.isAlive() && com.mechanical.worldgen.SpawnGround.hostile(m))) {
            if (n++ >= SWEEP_MAX) break;
            Vec3 from = position().add(0, 2.2, 0), to = mob.position().add(0, mob.getBbHeight() / 2, 0);
            int steps = Math.max(4, (int) from.distanceTo(to) * 2);
            for (int i = 0; i <= steps; i++) {
                Vec3 p = from.lerp(to, i / (double) steps);
                level.sendParticles(StoneWatchers.mote(i % 3 == 0 ? PALE : GLOW), p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0.0);
            }
            for (int i = 0; i < 24; i++)
                level.sendParticles(StoneWatchers.mote(i % 4 == 0 ? PALE : GLOW), to.x, to.y, to.z, 0,
                        getRandom().nextGaussian(), getRandom().nextGaussian() * 0.6 + 0.3, getRandom().nextGaussian(), 0.06);
            level.playSound(null, mob.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.NEUTRAL, 0.9F, 1.3F);
            getLookControl().setLookAt(mob);
            mob.discard();
        }
        return n;
    }

    /** Streams of light from each orb, arcing into its raised hands; at the end a soft ring shed from its heart. */
    private void draw(ServerLevel level, int left) {
        Vec3 hands = position().add(0, 2.35, 0);
        double t = (tickCount % 12) / 12.0;
        for (BlockPos orb : orbs) {
            if (!level.getBlockState(orb).is(SpawnMonument.ORB.get())) continue;
            Vec3 from = Vec3.atCenterOf(orb).add(0, 0.1, 0);
            for (int i = 0; i < 3; i++) {
                double k = (t + i) / 3.0;
                Vec3 p = from.lerp(hands, k).add(0, Math.sin(k * Math.PI) * 0.9, 0);
                level.sendParticles(StoneWatchers.mote(i == 1 ? PALE : GLOW), p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0);
            }
        }
        if (left == 1) ring(level, 1.3, 28);
    }

    /** A flat ring of motes flung out from its heart. */
    void ring(ServerLevel level, double height, int n) {
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            level.sendParticles(StoneWatchers.mote(i % 3 == 0 ? PALE : GLOW), getX() + Math.cos(a) * 0.4, getY() + height, getZ() + Math.sin(a) * 0.4,
                    0, Math.cos(a), 0, Math.sin(a), 0.14);
        }
    }

    private void burst(ServerLevel level) {
        for (int i = 0; i < 30; i++)
            level.sendParticles(StoneWatchers.mote(GLOW), getX(), getY() + 1.1, getZ(), 0,
                    getRandom().nextGaussian(), getRandom().nextGaussian() * 0.6, getRandom().nextGaussian(), 0.1);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!isAlive()) return super.mobInteract(player, hand);
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        FirePit.award(sp, "stone_age/light_at_the_start");
        greet(sp);
        FirePit.award(sp, "main_quest/root");
        if (!WardensLantern.mayLight(sp) && !WardensLantern.carriesLight(sp) && WardensLantern.hasAny(sp, WardensLantern.SNUFFED.get())) {
            // the light answers a life lived in the Wood: not yet
            TribeDialog.open(sp, this, NpcTalk.join(Component.translatable("talk.mechanical.spawn_spirit.lantern_not_yet",
                    com.mechanical.skills.Skills.totalLevel(sp), WardensLantern.LIGHT_LEVEL),
                    Component.translatable("talk.mechanical.spawn_spirit.lantern_how")), 0);
            return InteractionResult.SUCCESS;
        }
        if (WardensLantern.light(sp)) { // the Ward's Curse: only this spirit knows the wardens' light
            lightLantern((ServerLevel) level(), sp);
            TribeDialog.open(sp, this, Component.translatable("talk.mechanical.spawn_spirit.lantern"), 0);
            return InteractionResult.SUCCESS;
        }
        Component words = Component.translatable(WardensLantern.carriesLight(sp) ? "talk.mechanical.spawn_spirit.lantern_lit" : "talk.mechanical.spawn_spirit.welcome");
        BlockPos eldrin = com.mechanical.worldgen.EldrinHouse.centre((ServerLevel) level());
        if (eldrin != null) words = NpcTalk.join(words, Component.translatable("talk.mechanical.spawn_spirit.eldrin",
                com.mechanical.worldgen.EldrinHouse.way(player.blockPosition(), eldrin)));
        TribeDialog.open(sp, this, words, 0);
        return InteractionResult.SUCCESS;
    }

    /** A stream of its light into the player's lantern, a soft burst there, and the advancements. */
    void lightLantern(ServerLevel level, ServerPlayer player) {
        getLookControl().setLookAt(player);
        Vec3 from = position().add(0, 2.35, 0), to = player.position().add(0, 1.0, 0);
        int steps = Math.max(6, (int) from.distanceTo(to) * 3);
        for (int i = 0; i <= steps; i++) {
            Vec3 p = from.lerp(to, i / (double) steps).add(0, Math.sin(Math.PI * i / steps) * 0.6, 0);
            level.sendParticles(StoneWatchers.mote(i % 3 == 0 ? PALE : GLOW), p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0.0);
        }
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME, to.x, to.y, to.z, 16, 0.2, 0.2, 0.2, 0.03);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL, to.x, to.y + 0.3, to.z, 6, 0.3, 0.3, 0.3, 0.02);
        level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.NEUTRAL, 1.0F, 0.7F);
        level.playSound(null, player.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.NEUTRAL, 1.0F, 1.0F);
        ring(level, 1.3, 24);
        FirePit.award(player, "stone_age/wardens_lantern_lit");
        FirePit.award(player, "main_quest/lantern_lit");
    }

    /** Turns to the player, sheds a ring of light and chimes (right-click, and the first arrival). */
    public void greet(ServerPlayer player) {
        getLookControl().setLookAt(player);
        ring((ServerLevel) level(), 1.3, 20);
        level().playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1.0F, 0.8F);
    }

    // ---- its voice ----

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.AMETHYST_BLOCK_CHIME;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 240;
    }

    @Override
    protected float getSoundVolume() {
        return 0.6F;
    }

    @Override
    public float getVoicePitch() {
        return 0.7F;
    }
}
