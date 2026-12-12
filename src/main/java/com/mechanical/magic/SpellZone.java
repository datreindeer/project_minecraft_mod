package com.mechanical.magic;

import static com.mechanical.Mechanical.ENTITY_TYPES;

import java.util.HashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * A spell that stays where it was cast (Spell.Type.ZONE; also Dawnflare's hanging orb): an unseen entity that runs its
 * {@link Kind#pulse} on everyone in it every {@link Kind#period} ticks and is drawn by {@link Kind#draw} on the clients. It
 * never touches the caster, the caster's tamed animals, players PvP protects ({@link Spells#mayHarm}) or what stands behind a
 * wall. It is never saved, and goes when its time is up or its caster dies, leaves the game or the dimension.
 */
public class SpellZone extends Entity {
    /**
     * How a kind of zone is: a cylinder {@code radius} wide and {@code height} up and down, {@code life} ticks long, the light
     * it sheds (0-15; client.DynamicLights, no block is placed). {@code self}: what it does for the caster standing in it, or
     * null. A kind with a sound "&lt;id&gt;.loop" plays it every second.
     */
    public record Kind(float radius, float height, int life, int period, int light, Pulse pulse, @Nullable Pulse self, Draw draw) {
        public Kind(float radius, float height, int life, int period, int light, Pulse pulse, Draw draw) {
            this(radius, height, life, period, light, pulse, null, draw);
        }
    }

    /** Draws the kinds whose look needs client classes; set by client.RuneVisuals. */
    public static Draw clientDraw = zone -> {};

    /** Server: one in the zone, once a period. True if it was reached (the first time pays the cast's XP). */
    @FunctionalInterface
    public interface Pulse {
        boolean hit(SpellZone zone, ServerLevel level, LivingEntity target);
    }

    /** Client: once a tick. */
    @FunctionalInterface
    public interface Draw {
        void draw(SpellZone zone);
    }

    /** Zone kinds by spell id. */
    public static final Map<String, Kind> KINDS = new HashMap<>();

    public static final DeferredHolder<EntityType<?>, EntityType<SpellZone>> TYPE = ENTITY_TYPES.registerEntityType("spell_zone", SpellZone::new,
            MobCategory.MISC, b -> b.sized(0.5F, 0.5F).clientTrackingRange(8).updateInterval(20).fireImmune().noSave());

    private static final EntityDataAccessor<String> KIND = SynchedEntityData.defineId(SpellZone.class, EntityDataSerializers.STRING);

    private @Nullable ServerPlayer caster;
    /** The cast's damage (base x staff). */
    public float damage;
    private int age;
    private boolean paid;

    public SpellZone(EntityType<? extends SpellZone> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    static void init() {}

    /** Puts a zone of kind {@code id} at {@code at}. */
    public static SpellZone place(ServerLevel level, ServerPlayer caster, String id, float damage, Vec3 at) {
        SpellZone zone = new SpellZone(TYPE.get(), level);
        zone.caster = caster;
        zone.damage = damage;
        zone.entityData.set(KIND, id);
        zone.setPos(at.x, at.y, at.z);
        level.addFreshEntity(zone);
        return zone;
    }

    /** The ground where {@code caster} looks (under the one looked at, the block or the end of reach), at most 6 blocks below it. */
    public static Vec3 spot(Player caster, double range) {
        HitResult hit = Spells.ray(caster, range);
        LivingEntity target = Spells.struck(hit);
        Vec3 at = target != null ? target.position() : hit.getLocation();
        if (target == null && hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
            Direction d = b.getDirection(); // out of a wall's face, into an up face
            at = at.add(d.getStepX() * 0.1, d.getStepY() * -0.1, d.getStepZ() * 0.1);
        }
        for (int i = 0; i <= 6; i++) {
            BlockPos below = BlockPos.containing(at.x, at.y - i, at.z);
            var shape = caster.level().getBlockState(below).getCollisionShape(caster.level(), below);
            if (!shape.isEmpty()) return new Vec3(at.x, below.getY() + shape.max(Direction.Axis.Y), at.z);
        }
        return at;
    }

    public String kindId() {
        return entityData.get(KIND);
    }

    public @Nullable Kind kind() {
        return KINDS.get(kindId());
    }

    /** The light it sheds. */
    public int light() {
        Kind kind = kind();
        return kind == null ? 0 : kind.light();
    }

    public boolean hurt(ServerLevel level, LivingEntity target, float amount) {
        if (caster == null) return false;
        Vec3 motion = target.getDeltaMovement(); // the hit's knockback would push them out of the zone
        boolean hurt = target.hurtServer(level, Spells.source(level, this, caster), amount);
        target.setDeltaMovement(motion);
        return hurt;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(KIND, "");
    }

    @Override
    public void tick() {
        super.tick();
        Kind kind = kind();
        if (!(level() instanceof ServerLevel server)) {
            if (kind != null) kind.draw().draw(this);
            return;
        }
        if (kind == null || caster == null || caster.isRemoved() || !caster.isAlive() || caster.level() != server) {
            discard();
            return;
        }
        if (age >= kind.life()) {
            Spells.playEnd(this, kindId());
            discard();
            return;
        }
        if (age % 20 == 0) Spells.playLoop(this, kindId());
        if (age++ % kind.period() != 0) return;
        if (kind.self() != null && Math.hypot(caster.getX() - getX(), caster.getZ() - getZ()) <= kind.radius() && caster.getY() > getY() - 1 && caster.getY() < getY() + kind.height())
            kind.self().hit(this, server, caster);
        for (LivingEntity e : server.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(kind.radius() + 1, kind.height(), kind.radius() + 1),
                e -> Spells.mayHarm(caster, e))) {
            double reach = kind.radius() + e.getBbWidth() / 2;
            if (Math.hypot(e.getX() - getX(), e.getZ() - getZ()) > reach || !sees(e) || !kind.pulse().hit(this, server, e) || paid) continue;
            paid = true;
            Runes.reward(caster);
        }
    }

    private boolean sees(LivingEntity e) {
        return level().clip(new ClipContext(position().add(0, 0.5, 0), e.getBoundingBox().getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))
                .getType() == HitResult.Type.MISS;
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
