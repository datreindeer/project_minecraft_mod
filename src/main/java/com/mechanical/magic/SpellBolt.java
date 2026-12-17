package com.mechanical.magic;

import static com.mechanical.Mechanical.ENTITY_TYPES;

import java.util.HashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * A spell's projectile (Fireball, Ice Shard and later bolts). Drawn only with particles: each kind's {@link Kind#trail} runs
 * on the client every tick between the last and the new position, its {@link Kind#impact} on the server where it lands.
 * The kind is the spell's id, synced, so the client knows how to draw it.
 */
public class SpellBolt extends Projectile {
    /**
     * How a kind of bolt flies, looks and lands. {@code homing} > 0 steers it (that share of the way a tick) toward
     * {@link #seek}, or the nearest enemy within {@link #SEEK_RANGE} the caster can see.
     */
    public record Kind(float speed, float gravity, int life, Trail trail, Impact impact, float homing) {
        public Kind(float speed, float gravity, int life, Trail trail, Impact impact) {
            this(speed, gravity, life, trail, impact, 0);
        }
    }

    public static final float SEEK_RANGE = 16;

    /** Client: draws the bolt from {@code from} to {@code to} (one tick of flight). */
    @FunctionalInterface
    public interface Trail {
        void draw(SpellBolt bolt, Vec3 from, Vec3 to);
    }

    /** Server: the bolt landed at {@code at}, on {@code target} (null: a block, water or the end of its flight). */
    @FunctionalInterface
    public interface Impact {
        void land(SpellBolt bolt, ServerLevel level, @Nullable LivingEntity target, Vec3 at);
    }

    /** Bolt kinds by spell id. */
    public static final Map<String, Kind> KINDS = new HashMap<>();

    public static final DeferredHolder<EntityType<?>, EntityType<SpellBolt>> TYPE = ENTITY_TYPES.registerEntityType("spell_bolt", SpellBolt::new,
            MobCategory.MISC, b -> b.sized(0.3F, 0.3F).clientTrackingRange(8).updateInterval(2).noSave());

    private static final EntityDataAccessor<String> KIND = SynchedEntityData.defineId(SpellBolt.class, EntityDataSerializers.STRING);

    /** Damage it carries (server). */
    public float damage;
    /** Mana the cast cost, paid out as XP on the first living hit. */
    public float mana;
    private boolean landed;
    /** What a homing bolt steers for (server); when it is gone, the nearest enemy. */
    public @Nullable LivingEntity seek;

    public SpellBolt(EntityType<? extends SpellBolt> type, Level level) {
        super(type, level);
    }

    public static void init() {}

    /** Fires a bolt of the spell's kind from the staff's head along the caster's look. */
    public static SpellBolt shoot(Spell.Cast cast) {
        Vec3 at = cast.tip();
        return shoot(cast, new Vec3(at.x, at.y - 0.15, at.z), cast.caster().getViewVector(1));
    }

    /** Fires a bolt of the spell's kind from {@code at} along {@code dir} (Starfall: from the sky). */
    public static SpellBolt shoot(Spell.Cast cast, Vec3 at, Vec3 dir) {
        SpellBolt bolt = shoot(cast.spell().id(), cast.caster(), at, dir, cast.damage());
        bolt.mana = Spells.xpMana(cast.spell());
        return bolt;
    }

    /** Fires a bolt of this kind for anyone, monsters too (server). */
    public static SpellBolt shoot(String kind, LivingEntity caster, Vec3 at, Vec3 dir, float damage) {
        SpellBolt bolt = new SpellBolt(TYPE.get(), caster.level());
        bolt.setOwner(caster);
        bolt.entityData.set(KIND, kind);
        bolt.damage = damage;
        bolt.setPos(at.x, at.y, at.z);
        bolt.setDeltaMovement(dir.normalize().scale(KINDS.get(kind).speed()));
        bolt.setYRot(caster.getYRot());
        bolt.setXRot(caster.getXRot());
        caster.level().addFreshEntity(bolt);
        return bolt;
    }

    public String kindId() {
        return entityData.get(KIND);
    }

    public @Nullable Kind kind() {
        return KINDS.get(kindId());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(KIND, "");
    }

    @Override
    protected double getDefaultGravity() {
        Kind kind = kind();
        return kind == null ? 0 : kind.gravity();
    }

    @Override
    public void tick() {
        super.tick();
        Kind kind = kind();
        if (kind == null) {
            if (!level().isClientSide()) discard();
            return;
        }
        if (landed) return;
        if (kind.homing() > 0 && !level().isClientSide()) steer(kind);
        Vec3 from = position();
        Vec3 movement = getDeltaMovement();
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        Vec3 to = hit.getType() != HitResult.Type.MISS ? hit.getLocation() : from.add(movement);
        if (level().isClientSide()) kind.trail().draw(this, from, to);
        if (hit.getType() != HitResult.Type.MISS && !net.neoforged.neoforge.event.EventHooks.onProjectileImpact(this, hit)) {
            if (level().isClientSide()) { // hold still until the server's removal arrives, so no trail runs past the hit
                landed = true;
                setDeltaMovement(Vec3.ZERO);
                setPos(to.x, to.y, to.z);
                return;
            }
            land(hit.getType() == HitResult.Type.ENTITY && ((EntityHitResult) hit).getEntity() instanceof LivingEntity l ? l : null, to);
            return;
        }
        if (!level().isClientSide() && (tickCount > kind.life() || isInWater())) {
            land(null, from);
            return;
        }
        updateRotation();
        setDeltaMovement(movement);
        applyGravity();
        setPos(to.x, to.y, to.z);
    }

    private void steer(Kind kind) {
        if (seek == null || !seek.isAlive() || seek.distanceToSqr(this) > SEEK_RANGE * SEEK_RANGE) seek = nearestEnemy();
        if (seek == null) return;
        Vec3 to = seek.getBoundingBox().getCenter().subtract(position());
        Vec3 want = to.normalize().scale(kind.speed());
        Vec3 v = getDeltaMovement();
        // close in, it darts straight at it (a gentle turn alone would circle it)
        Vec3 turned = to.lengthSqr() < 9 ? want : v.add(want.subtract(v).scale(kind.homing()));
        if (turned.lengthSqr() < 1.0E-6) return;
        setDeltaMovement(turned.normalize().scale(kind.speed()));
        needsSync = true;
    }

    private @Nullable LivingEntity nearestEnemy() {
        if (!(getOwner() instanceof LivingEntity caster)) return null;
        LivingEntity best = null;
        double bestD = SEEK_RANGE * SEEK_RANGE;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SEEK_RANGE), e -> e instanceof net.minecraft.world.entity.monster.Enemy
                && e.isAlive() && canHitEntity(e) && caster.hasLineOfSight(e))) {
            double d = e.distanceToSqr(this);
            if (d < bestD) {
                best = e;
                bestD = d;
            }
        }
        return best;
    }

    private void land(@Nullable LivingEntity target, Vec3 at) {
        Kind kind = kind();
        if (kind != null && level() instanceof ServerLevel server) kind.impact().land(this, server, target, at);
        discard();
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        // other players only where PvP lets the caster strike them
        if (entity instanceof Player other && getOwner() instanceof Player caster && !caster.canHarmPlayer(other)) return false;
        if (entity instanceof Enemy && getOwner() instanceof Enemy) return false; // a monster's goes past its own
        return super.canHitEntity(entity) && entity instanceof LivingEntity;
    }

    /** Spell damage from the caster through this bolt; pays the cast's XP the first time it hurts something alive. */
    public boolean hurt(ServerLevel level, LivingEntity target, float amount) {
        return hurt(level, target, amount, Spells.DAMAGE);
    }

    public boolean hurt(ServerLevel level, LivingEntity target, float amount, net.minecraft.resources.ResourceKey<net.minecraft.world.damagesource.DamageType> type) {
        Entity owner = getOwner();
        if (owner == null || !target.hurtServer(level, Spells.source(level, this, owner, type), amount)) return false;
        if (mana > 0 && owner instanceof ServerPlayer caster) Spells.reward(caster, mana);
        mana = 0;
        return true;
    }
}
