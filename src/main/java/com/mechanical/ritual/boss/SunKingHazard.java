package com.mechanical.ritual.boss;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * What the Sun-Scoured King does to the floor, one unseen entity per thing (never saved; gone with him):
 * <ul>
 * <li>{@link #WHIRL} (Level III+, phase 2): a sand whirl that wanders the arena, pulls in whoever comes near and slows them.</li>
 * <li>{@link #DUNE}: a patch of drifted sand, slow going while you stand in it (drawn as low sand).</li>
 * <li>{@link #MOUND} (Burial, Level IV+): the sand a player is buried in, up to the waist: rooted and choking until another
 * player strikes the mound, or {@link #SOLO_HOLD} ticks pass when nobody else is there to help.</li>
 * </ul>
 */
public class SunKingHazard extends Entity {
    public static final int WHIRL = 0, DUNE = 1, MOUND = 2;
    public static final float WHIRL_REACH = 2.6F, DUNE_RADIUS = 2.5F;
    /** Buried alone: freed after 4 s. With others there they must dig you out, but never more than 10 s. */
    public static final int SOLO_HOLD = 80, GROUP_HOLD = 200, WHIRL_LIFE = 240;
    static final Identifier ROOT = Identifier.fromNamespaceAndPath(Mechanical.MODID, "sun_king_burial");
    static final DustParticleOptions SAND = new DustParticleOptions(0xD8B26A, 1.6F), SAND_DARK = new DustParticleOptions(0xA47A3E, 1.3F);
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(SunKingHazard.class, EntityDataSerializers.INT);

    @Nullable SunScouredKing owner;
    @Nullable LivingEntity victim;
    private int hold;
    private Vec3 heading = Vec3.ZERO;

    public SunKingHazard(EntityType<? extends SunKingHazard> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    static SunKingHazard place(ServerLevel level, SunScouredKing owner, int kind, Vec3 at) {
        SunKingHazard h = new SunKingHazard(SunKingEntities.HAZARD.get(), level);
        h.entityData.set(KIND, kind);
        h.owner = owner;
        h.addTag(SunScouredKing.ADD_TAG);
        h.setPos(at.x, at.y, at.z);
        level.addFreshEntity(h);
        return h;
    }

    /** Buries {@code who} where they stand. */
    static SunKingHazard bury(ServerLevel level, SunScouredKing owner, LivingEntity who, boolean helpNear) {
        SunKingHazard h = place(level, owner, MOUND, who.position());
        h.victim = who;
        h.hold = helpNear ? GROUP_HOLD : SOLO_HOLD;
        root(who, true);
        level.playSound(null, who.getX(), who.getY(), who.getZ(), SoundEvents.SAND_PLACE, who.getSoundSource(), 1.5F, 0.6F);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()), who.getX(), who.getY() + 0.5, who.getZ(), 50, 0.5, 0.5, 0.5, 0.15);
        return h;
    }

    /** Rooted: no walking, no jumping (a transient modifier, so it is never saved on the player). */
    static void root(LivingEntity who, boolean on) {
        for (var attr : java.util.List.of(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH)) {
            AttributeInstance inst = who.getAttribute(attr);
            if (inst == null) continue;
            inst.removeModifier(ROOT);
            if (on) inst.addTransientModifier(new AttributeModifier(ROOT, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    public static boolean isRooted(LivingEntity who) {
        AttributeInstance inst = who.getAttribute(Attributes.MOVEMENT_SPEED);
        return inst != null && inst.hasModifier(ROOT);
    }

    public int kind() {
        return entityData.get(KIND);
    }

    public @Nullable LivingEntity victim() {
        return victim;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(KIND, WHIRL);
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel sl) serverTick(sl);
        else clientTick();
    }

    private void serverTick(ServerLevel sl) {
        if (owner == null || owner.isRemoved() || !owner.isAlive()) {
            discard();
            return;
        }
        switch (kind()) {
            case WHIRL -> {
                if (tickCount > WHIRL_LIFE) {
                    discard();
                    return;
                }
                Vec3 home = owner.home();
                if (tickCount % 30 == 1) {
                    float a = random.nextFloat() * Mth.TWO_PI;
                    heading = new Vec3(Mth.cos(a), 0, Mth.sin(a)).scale(0.07);
                }
                Vec3 off = position().subtract(home);
                if (off.horizontalDistance() > 6.5) heading = off.multiply(-1, 0, -1).normalize().scale(0.07);
                setPos(getX() + heading.x, getY(), getZ() + heading.z);
                for (LivingEntity e : owner.foes(position(), WHIRL_REACH + 1)) {
                    Vec3 to = position().subtract(e.position()).multiply(1, 0, 1);
                    double d = to.length();
                    if (d > WHIRL_REACH || d < 0.05) continue;
                    e.push(to.normalize().scale(0.045 * (1.2 - d / WHIRL_REACH)));
                    e.syncVelocity = true; // players move themselves: send them the push
                    if (tickCount % 10 == 0) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 1));
                }
                if (tickCount % 20 == 0) playSound(SoundEvents.BREEZE_IDLE_GROUND, 0.6F, 0.5F);
            }
            case DUNE -> {
                if (tickCount % 5 != 0) return;
                for (LivingEntity e : owner.foes(position(), DUNE_RADIUS + 1))
                    if (Math.hypot(e.getX() - getX(), e.getZ() - getZ()) <= DUNE_RADIUS && Math.abs(e.getY() - getY()) < 1.5)
                        e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 12, 1));
            }
            case MOUND -> {
                LivingEntity v = victim;
                if (v == null || v.isRemoved() || !v.isAlive() || --hold <= 0) {
                    free(sl);
                    return;
                }
                if (v.position().distanceToSqr(position()) > 0.36) v.teleportTo(getX(), getY(), getZ());
                if (tickCount % 20 == 10)
                    v.hurtServer(sl, damageSources().inWall(), 1 + 0.5F * owner.ritualLevel());
                if (tickCount % 4 == 0)
                    sl.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SAND.defaultBlockState()), getX(), getY() + 1.0, getZ(), 2, 0.4, 0.2, 0.4, 0);
            }
            default -> discard();
        }
    }

    private void clientTick() {
        switch (kind()) {
            case WHIRL -> { // a funnel: narrow at the foot, wide at the top, turning
                float grow = Math.min(1, tickCount / 20F), fade = Math.min(1, (WHIRL_LIFE - tickCount) / 20F);
                if (fade <= 0) return;
                for (int i = 0; i < 6; i++) {
                    double hgt = random.nextDouble() * 3.4 * grow;
                    double r = (0.25 + hgt * 0.32) * grow;
                    double a = tickCount * 0.55 + i * 1.05 + hgt * 1.3;
                    level().addParticle(i % 3 == 0 ? SAND_DARK : SAND, getX() + Math.cos(a) * r, getY() + hgt, getZ() + Math.sin(a) * r,
                            -Math.sin(a) * 0.15, 0.02, Math.cos(a) * 0.15);
                }
                if (tickCount % 3 == 0)
                    level().addParticle(new BlockParticleOption(ParticleTypes.FALLING_DUST, Blocks.SAND.defaultBlockState()),
                            getX() + random.nextGaussian() * 0.6, getY() + 2.5, getZ() + random.nextGaussian() * 0.6, 0, 0, 0);
            }
            case DUNE -> {
                if (random.nextInt(6) == 0) {
                    double a = random.nextDouble() * Mth.TWO_PI, r = random.nextDouble() * DUNE_RADIUS;
                    level().addParticle(SAND, getX() + Math.cos(a) * r, getY() + 0.3, getZ() + Math.sin(a) * r, 0.03, 0, 0.01);
                }
            }
            default -> {}
        }
    }

    /** The buried player is dug out (or the time is up): the sand bursts away. */
    void free(ServerLevel sl) {
        if (victim != null) root(victim, false);
        victim = null;
        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SAND.defaultBlockState()), getX(), getY() + 0.5, getZ(), 40, 0.6, 0.4, 0.6, 0.2);
        playSound(SoundEvents.SAND_BREAK, 1.2F, 0.8F);
        discard();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (victim != null && !level().isClientSide()) root(victim, false);
        super.remove(reason);
    }

    /** Only the mound can be struck, and only by another player: that digs the buried one out. */
    @Override
    public boolean isPickable() {
        return kind() == MOUND;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (kind() == MOUND && source.getEntity() instanceof Player p && p != victim) {
            free(level);
            return true;
        }
        return false;
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {}
}
