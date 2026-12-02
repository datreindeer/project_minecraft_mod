package com.mechanical.folklore;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Ember Enderman (docs/wizard-quest-plan.md, phase 3): a rare mini boss of the Overworld night, a charred Enderman with
 * ember eyes and glowing cracks (client.folklore.EmberEndermanClient). Three times an Enderman's health, harder blows that
 * set you alight, and the Enderman's teleporting, but with ember sparks instead of purple ones (mixin.EndermanParticlesMixin).
 * It does not wait to be stared at: a player within {@link #WARN_RANGE} blocks it can see gets a warning first (a low
 * growl and a burst of embers for {@link #WARN_TICKS} ticks), then it hunts them. Boss bar while seen. Its body is
 * butchered like every monster's (Butchery): Uncut Seer's Eye and Superior Arcane Dust.
 */
public class EmberEnderman extends Enderman {
    static final int WARN_RANGE = 20, WARN_TICKS = 40, ALONE_RANGE = 128;
    /** Ember orange, the colour of its sparks and dust. */
    static final DustParticleOptions EMBER = new DustParticleOptions(0xFF9A30, 1.0F);
    private final ServerBossEvent bossEvent = new ServerBossEvent(getUUID(), Component.translatable("entity.mechanical.ember_enderman"),
            BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
    private int warning;
    private Player warned;

    public EmberEnderman(EntityType<? extends EmberEnderman> type, Level level) {
        super(type, level);
        xpReward = 40;
    }

    /** About 3x an Enderman: 120 health (40), 12 damage (7), some armour, a little bigger. */
    public static AttributeSupplier.Builder createAttributes() {
        return Enderman.createAttributes().add(Attributes.MAX_HEALTH, 120.0).add(Attributes.ATTACK_DAMAGE, 12.0)
                .add(Attributes.ARMOR, 6.0).add(Attributes.KNOCKBACK_RESISTANCE, 0.5).add(Attributes.SCALE, 1.15);
    }

    /** Overworld, night, open sky, rare (1 in 10 of the already rare spawn picks), never two within {@link #ALONE_RANGE} blocks. */
    static boolean canSpawn(EntityType<? extends Monster> type, ServerLevelAccessor level, EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        if (reason != EntitySpawnReason.NATURAL && reason != EntitySpawnReason.CHUNK_GENERATION)
            return Monster.checkMonsterSpawnRules(type, level, reason, pos, random);
        ServerLevel l = level.getLevel();
        return random.nextInt(10) == 0 && rule(l.dimension() == Level.OVERWORLD, l.isDarkOutside(), level.canSeeSky(pos))
                && Monster.checkMonsterSpawnRules(type, level, reason, pos, random)
                && l.getEntitiesOfClass(EmberEnderman.class, new AABB(pos).inflate(ALONE_RANGE)).isEmpty();
    }

    static boolean rule(boolean overworld, boolean night, boolean sky) {
        return overworld && night && sky;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        bossEvent.setProgress(getHealth() / getMaxHealth());
        if (getTarget() != null) {
            warning = 0;
            return;
        }
        if (warning > 0) {
            warning--;
            if (warned != null) getLookControl().setLookAt(warned, 30, 30);
            level.sendParticles(EMBER, getX(), getY() + getBbHeight() * 0.6, getZ(), 3, 0.4, 0.8, 0.4, 0.02);
            if (warning % 10 == 0) level.sendParticles(ParticleTypes.FLAME, getX(), getEyeY(), getZ(), 6, 0.3, 0.2, 0.3, 0.02);
            if (warning == 0 && warned != null && warned.isAlive() && canHunt(warned) && distanceTo(warned) < WARN_RANGE * 1.5) setTarget(warned);
            return;
        }
        if (tickCount % 20 == 0) {
            Player p = level.getNearestPlayer(this, WARN_RANGE);
            if (p != null && canHunt(p) && hasLineOfSight(p)) warn(level, p);
        }
    }

    private static boolean canHunt(Player p) {
        return !p.isCreative() && !p.isSpectator();
    }

    /** The warning before it attacks: a low growl, a rising flare of embers. */
    void warn(ServerLevel level, Player p) {
        warning = WARN_TICKS;
        warned = p;
        level.playSound(null, blockPosition(), SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 2.0F, 0.5F);
        level.playSound(null, blockPosition(), SoundEvents.BLAZE_AMBIENT, SoundSource.HOSTILE, 1.2F, 0.5F);
        level.sendParticles(ParticleTypes.LAVA, getX(), getY() + 1.5, getZ(), 8, 0.4, 0.6, 0.4, 0.0);
    }

    int warning() {
        return warning;
    }

    /** Client: what replaces the Enderman's two purple portal sparks each tick (mixin.EndermanParticlesMixin). */
    public void emberSparks() {
        Level level = level();
        if (random.nextInt(2) == 0) level.addParticle(EMBER, getRandomX(0.5), getRandomY() - 0.25, getRandomZ(0.5), 0, 0.02, 0);
        if (random.nextInt(3) == 0) level.addParticle(ParticleTypes.SMALL_FLAME, getRandomX(0.4), getRandomY(), getRandomZ(0.4), 0, 0.015, 0);
        if (random.nextInt(12) == 0) level.addParticle(ParticleTypes.SMOKE, getRandomX(0.4), getY() + getBbHeight(), getRandomZ(0.4), 0, 0.03, 0);
    }

    /** The Enderman's teleport, with an ember flash and a deeper sound instead of the purple trail. */
    @Override
    public boolean teleport(double x, double y, double z) {
        if (isPassenger() || !(level() instanceof ServerLevel level)) return false;
        Vec3 from = position();
        if (!randomTeleport(x, y, z, true, BlockTags.ENDERMAN_DOES_NOT_TELEPORT_TO)) return false;
        level.gameEvent(GameEvent.TELEPORT, from, GameEvent.Context.of(this));
        if (!isSilent()) {
            for (Vec3 at : new Vec3[] {from, position()}) {
                level.sendParticles(EMBER, at.x, at.y + 1.5, at.z, 40, 0.4, 1.2, 0.4, 0.05);
                level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 1.5, at.z, 12, 0.3, 1.0, 0.3, 0.03);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 1.0, at.z, 6, 0.3, 0.8, 0.3, 0.02);
            }
            level.playSound(null, from.x, from.y, from.z, SoundEvents.ENDERMAN_TELEPORT, getSoundSource(), 1.0F, 0.6F);
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDERMAN_TELEPORT, getSoundSource(), 1.0F, 0.6F);
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.FIRECHARGE_USE, getSoundSource(), 0.6F, 0.7F);
        }
        return true;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit && target instanceof LivingEntity l) {
            l.igniteForSeconds(3);
            level.sendParticles(ParticleTypes.FLAME, l.getX(), l.getY(0.6), l.getZ(), 10, 0.3, 0.4, 0.3, 0.03);
        }
        return hit;
    }

    @Override
    public void playAmbientSound() {
        super.playAmbientSound();
        if (!isSilent()) playSound(SoundEvents.FIRE_AMBIENT, 0.8F, 0.6F); // the smoulder under its voice
    }

    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * 0.65F;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENDERMAN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENDERMAN_DEATH;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level && !isSilent()) {
            level.sendParticles(EMBER, getX(), getY() + 1.5, getZ(), 60, 0.5, 1.2, 0.5, 0.08);
            level.playSound(null, blockPosition(), SoundEvents.BLAZE_DEATH, SoundSource.HOSTILE, 1.2F, 0.5F);
        }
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
    public void remove(RemovalReason reason) {
        super.remove(reason);
        bossEvent.removeAllPlayers();
    }
}
