package com.mechanical.magic;

import static com.mechanical.Mechanical.ENTITY_TYPES;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * A spirit of the Mother Phantom's brood, called by the Rune of the Brood (Brood Call): a small see-through likeness of her that
 * wheels over its prey and dives through it, again and again, until its time is up. Its prey: whoever the caster looked at when
 * calling, then whoever the caster last struck or was struck by, then a mob that is after the caster ({@link Spells#mayHarm}
 * always decides). With none it keeps watch over the caster. Nothing can touch it, walls do not stop it, it is never saved and
 * goes with its caster. Drawn by client.hostile.MotherPhantomClient.
 */
public class BroodSpirit extends Entity {
    public static final DeferredHolder<EntityType<?>, EntityType<BroodSpirit>> TYPE = ENTITY_TYPES.registerEntityType("brood_spirit", BroodSpirit::new,
            MobCategory.MISC, b -> b.sized(0.7F, 0.5F).clientTrackingRange(8).updateInterval(2).fireImmune().noSave());

    public static final int LIFE = 300;
    static final int REST = 25, DIVE_MAX = 30;
    static final double SEE = 24, LEASH = 40;
    private static final double RING = 2.6, ABOVE = 1.6, SPEED = 0.42, DIVE_SPEED = 0.8;
    public static final int GLOW = 0x9FE8DC, DEEP = 0x5B4FC8;
    private static final EntityDataAccessor<Boolean> DIVING = SynchedEntityData.defineId(BroodSpirit.class, EntityDataSerializers.BOOLEAN);

    private @Nullable ServerPlayer caster;
    private @Nullable LivingEntity prey;
    private float damage;
    private int rest, diveTicks;
    private double side;
    /** Shared by all of one call: whether its XP is paid. */
    private boolean[] paid = new boolean[1];

    // client: how far into the dive's pose, and the lean into a turn
    private float dive, diveO, bank, bankO;

    public BroodSpirit(EntityType<? extends BroodSpirit> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    static void init() {}

    /** {@code count} spirits rise round the caster; those of an earlier call are sent away first. */
    static void call(Spell.Cast c, int count) {
        ServerPlayer caster = c.caster();
        for (BroodSpirit old : c.level().getEntitiesOfClass(BroodSpirit.class, caster.getBoundingBox().inflate(LEASH + 8), s -> s.caster == caster)) old.vanish(c.level());
        LivingEntity seen = Spells.struck(Spells.ray(caster, SEE));
        boolean[] paid = new boolean[1];
        for (int i = 0; i < count; i++) {
            BroodSpirit s = new BroodSpirit(TYPE.get(), c.level());
            s.caster = caster;
            s.prey = seen != null && Spells.mayHarm(caster, seen) ? seen : null;
            s.damage = c.damage();
            s.side = Mth.TWO_PI * i / count;
            s.rest = 10 + 8 * i; // one after the other
            s.paid = paid;
            double a = s.side + Math.toRadians(caster.getYRot());
            Vec3 at = caster.position().add(Math.cos(a) * 1.3, 1.4, Math.sin(a) * 1.3);
            s.snapTo(at.x, at.y, at.z, caster.getYRot(), 0);
            c.level().addFreshEntity(s);
            c.level().sendParticles(SpellParticles.glow(GLOW, 3), at.x, at.y, at.z, 12, 0.25, 0.25, 0.25, 0.03);
            c.level().sendParticles(ParticleTypes.SOUL, at.x, at.y, at.z, 4, 0.2, 0.2, 0.2, 0.03);
        }
    }

    public boolean diving() {
        return entityData.get(DIVING);
    }

    @Nullable LivingEntity prey() {
        return prey;
    }

    private boolean fair(@Nullable LivingEntity e) {
        return e != null && Spells.mayHarm(caster, e) && e.distanceToSqr(caster) < SEE * SEE;
    }

    private @Nullable LivingEntity seek(ServerLevel level) {
        if (fair(caster.getLastHurtMob())) return caster.getLastHurtMob();
        if (fair(caster.getLastHurtByMob())) return caster.getLastHurtByMob();
        for (Mob m : level.getEntitiesOfClass(Mob.class, caster.getBoundingBox().inflate(SEE * 0.7), m -> m.getTarget() == caster && fair(m))) return m;
        return null;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) {
            clientTick();
            return;
        }
        if (caster == null || caster.isRemoved() || !caster.isAlive() || caster.level() != server || tickCount >= LIFE || distanceToSqr(caster) > LEASH * LEASH) {
            vanish(server);
            return;
        }
        if (!fair(prey) && (diving() || tickCount % 10 == 0)) {
            prey = seek(server);
            rise();
        }
        if (diving()) dive(server);
        else wheel();
        setPos(position().add(getDeltaMovement()));
        turn();
    }

    /** Round its prey (or its caster) a little above the head, until it has gathered itself for the next dive. */
    private void wheel() {
        LivingEntity round = prey != null ? prey : caster;
        double a = side + tickCount * 0.11, r = RING + round.getBbWidth() / 2;
        steer(new Vec3(round.getX() + Math.cos(a) * r, round.getY() + round.getBbHeight() + ABOVE + Math.sin(tickCount * 0.13 + side) * 0.3, round.getZ() + Math.sin(a) * r), SPEED, 0.22);
        if (prey == null || --rest > 0) return;
        entityData.set(DIVING, true);
        diveTicks = 0;
    }

    private void dive(ServerLevel level) {
        steer(prey.getBoundingBox().getCenter().subtract(0, getBbHeight() / 2, 0), DIVE_SPEED, 0.5);
        if (getBoundingBox().expandTowards(getDeltaMovement()).inflate(0.2).intersects(prey.getBoundingBox())) {
            bite(level, prey);
            rise();
        } else if (++diveTicks > DIVE_MAX) rise();
    }

    private void bite(ServerLevel level, LivingEntity e) {
        if (!e.hurtServer(level, Spells.source(level, this, caster), damage)) return;
        Vec3 at = e.getBoundingBox().getCenter();
        level.sendParticles(SpellParticles.shard(GLOW, 0.9F), at.x, at.y, at.z, 8, 0.15, 0.2, 0.15, 0.12);
        Spells.play(this, Spells.sound("brood_call.bite"), 0.8F, 0.9F + random.nextFloat() * 0.2F);
        if (paid[0]) return;
        paid[0] = true;
        Runes.reward(caster);
    }

    private void rise() {
        entityData.set(DIVING, false);
        rest = REST + random.nextInt(12);
    }

    private void steer(Vec3 to, double speed, double turn) {
        Vec3 way = to.subtract(position());
        setDeltaMovement(getDeltaMovement().lerp(way.length() <= speed ? way : way.normalize().scale(speed), turn));
    }

    /** Nose along the way it flies. */
    private void turn() {
        Vec3 v = getDeltaMovement();
        if (v.horizontalDistanceSqr() > 1.0E-4) setYRot(Mth.approachDegrees(getYRot(), (float) Math.toDegrees(Math.atan2(v.z, v.x)) - 90, 25));
        setXRot(Mth.approachDegrees(getXRot(), Mth.clamp((float) Math.toDegrees(Math.atan2(-v.y, v.horizontalDistance())), -60, 60), 12));
    }

    private void vanish(ServerLevel level) {
        level.sendParticles(SpellParticles.glow(GLOW, 2.4F), getX(), getY() + 0.25, getZ(), 10, 0.3, 0.15, 0.3, 0.02);
        level.sendParticles(ParticleTypes.SOUL, getX(), getY() + 0.25, getZ(), 2, 0.1, 0.1, 0.1, 0.02);
        Spells.play(this, Spells.sound("brood_call.end"), 0.5F, 1);
        discard();
    }

    // ---- client

    private void clientTick() {
        diveO = dive;
        dive = Mth.clamp(dive + (diving() ? 0.25F : -0.15F), 0, 1);
        bankO = bank;
        bank += (Mth.clamp(Mth.wrapDegrees(getYRot() - yRotO) * 3, -40, 40) - bank) * 0.25F;
        Vec3 back = Vec3.directionFromRotation(getXRot(), getYRot()).scale(-0.5); // it frays away behind
        level().addParticle(SpellParticles.glow(random.nextInt(3) == 0 ? DEEP : GLOW, diving() ? 1.5F : 1), getX() + back.x + (random.nextDouble() - 0.5) * 0.5,
                getY() + 0.25 + back.y, getZ() + back.z + (random.nextDouble() - 0.5) * 0.5, back.x * 0.05, 0.005, back.z * 0.05);
    }

    public float dive(float partial) {
        return Mth.lerp(partial, diveO, dive);
    }

    public float bank(float partial) {
        return Mth.lerp(partial, bankO, bank);
    }

    /** It comes out of the air and goes back into it. */
    public float shown(float partial) {
        float t = tickCount + partial;
        return Mth.clamp(Math.min(t / 12, (LIFE - t) / 25), 0, 1);
    }

    @Override
    protected InterpolationHandler createInterpolationHandler() {
        return LinearInterpolationHandler.create(this, 3);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DIVING, false);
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
