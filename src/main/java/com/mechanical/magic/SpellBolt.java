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
    /** How a kind of bolt flies, looks and lands. */
    public record Kind(float speed, float gravity, int life, Trail trail, Impact impact) {}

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

    public SpellBolt(EntityType<? extends SpellBolt> type, Level level) {
        super(type, level);
    }

    public static void init() {}

    /** Fires a bolt of the spell's kind from the staff's head along the caster's look. */
    public static SpellBolt shoot(Spell.Cast cast) {
        Kind kind = KINDS.get(cast.spell().id());
        SpellBolt bolt = new SpellBolt(TYPE.get(), cast.level());
        bolt.setOwner(cast.caster());
        bolt.entityData.set(KIND, cast.spell().id());
        bolt.damage = cast.damage();
        bolt.mana = cast.spell().mana();
        Vec3 at = cast.tip();
        bolt.setPos(at.x, at.y - 0.15, at.z);
        Vec3 look = cast.caster().getViewVector(1);
        bolt.setDeltaMovement(look.scale(kind.speed()));
        bolt.setYRot(cast.caster().getYRot());
        bolt.setXRot(cast.caster().getXRot());
        cast.level().addFreshEntity(bolt);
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

    private void land(@Nullable LivingEntity target, Vec3 at) {
        Kind kind = kind();
        if (kind != null && level() instanceof ServerLevel server) kind.impact().land(this, server, target, at);
        discard();
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        // other players only where PvP lets the caster strike them
        if (entity instanceof Player other && getOwner() instanceof Player caster && !caster.canHarmPlayer(other)) return false;
        return super.canHitEntity(entity) && entity instanceof LivingEntity;
    }

    /** Spell damage from the caster through this bolt; pays the cast's XP the first time it hurts something alive. */
    public boolean hurt(ServerLevel level, LivingEntity target, float amount) {
        Entity owner = getOwner();
        if (owner == null || !target.hurtServer(level, Spells.source(level, this, owner), amount)) return false;
        if (mana > 0 && owner instanceof ServerPlayer caster) Spells.reward(caster, mana);
        mana = 0;
        return true;
    }
}
