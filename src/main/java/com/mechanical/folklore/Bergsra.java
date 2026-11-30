package com.mechanical.folklore;

import com.mechanical.wildlife.Predator;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Bergsrået, the mountain's counterpart of the Huldra: a woman in grey with copper hair and a back of bare rock, deep in
 * the caves (Y 0 to -60, Underground's darkness rule, rare). Everyone in earshot hears her singing from deeper in the
 * cave ({@link #SONG_EVERY}); only believers ({@link Faith#BERGSRA_SIGHT}) see her, a pale shape at the edge of the light
 * with a little lamp of her own, leaving a faint trail of glimmers. She keeps {@link #KEEP} blocks ahead of whoever sees
 * her, always further in and down; after {@link #LURE_TICKS} of following she is gone, and her followers are Lost for
 * {@link #LOST_TICKS} in the dark. Strike her and you are Lost at once. Never explained, never killed: a Spirit.
 */
public class Bergsra extends Spirit {
    static final int LURE_TICKS = 20 * 90, LOST_TICKS = 20 * 90, ALONE_TICKS = 20 * 60, SONG_EVERY = 160;
    static final double KEEP = 10, LURE_RANGE = 28, SEEN_FROM = 48;
    /** Of the spots Underground's spawner picks for her, she keeps one in {@link #STAYS} (and only near a believer). */
    static final int STAYS = 3;
    private int led, alone, song = 40;

    public Bergsra(EntityType<? extends Bergsra> type, Level level) {
        super(type, level);
    }

    @Override
    public float sight() {
        return Faith.BERGSRA_SIGHT;
    }

    @Override
    String kind() {
        return "bergsra";
    }

    /** Pure: may a spawn the cave spawner placed stay? A believer near and the rarity roll. */
    static boolean stays(boolean believerNear, int roll) {
        return believerNear && roll == 0;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            // the faint trail: glimmers left at her feet as she walks, drifting a little and fading (only believers see them)
            if (seenBy(Faith.localPlayer.get()) && random.nextInt(getDeltaMovement().horizontalDistanceSqr() > 1.0E-4 ? 2 : 9) == 0)
                level().addParticle(ParticleTypes.GLOW, getX() + (random.nextDouble() - 0.5) * 0.4, getY() + 0.05 + random.nextDouble() * 0.2,
                        getZ() + (random.nextDouble() - 0.5) * 0.4, 0, 0.004, 0);
            return;
        }
        ServerLevel level = (ServerLevel) level();
        if (tickCount == 1 && entityTags().contains(Predator.NIGHT_TAG)
                && !stays(nearestSeer(SEEN_FROM) != null, random.nextInt(STAYS))) {
            discard(); // not for this one, or not now
            return;
        }
        Player p = nearestSeer(LURE_RANGE);
        alone = nearestSeer(SEEN_FROM) == null ? alone + 1 : 0;
        if (alone > ALONE_TICKS) {
            discard();
            return;
        }
        if (--song <= 0) {
            song = SONG_EVERY + random.nextInt(SONG_EVERY);
            if (p == null || p.distanceTo(this) > KEEP * 0.7) sing(level);
        }
        if (p == null) return;
        getLookControl().setLookAt(p);
        if (++led >= LURE_TICKS) {
            leadAstray(level, level.getPlayers(pl -> pl.distanceTo(this) < LURE_RANGE && seenBy(pl)));
            return;
        }
        if (!isNoAi() && p.distanceTo(this) < KEEP && getNavigation().isDone()) {
            // further in: away from the follower, and down where she can
            Vec3 away = null;
            for (int i = 0; i < 3; i++) {
                Vec3 v = DefaultRandomPos.getPosAway(this, 14, 7, p.position());
                if (v != null && (away == null || v.y < away.y)) away = v;
            }
            if (away != null) getNavigation().moveTo(away.x, away.y, away.z, 1.0);
        }
    }

    /** Her song: heard by all in earshot, believers or not (sounds.json: entity.bergsra.song). */
    void sing(ServerLevel level) {
        level.playSound(null, getX(), getEyeY(), getZ(), Beings.BERGSRA_SONG, SoundSource.AMBIENT, 1.6F, 0.9F + random.nextFloat() * 0.15F);
    }

    /** At the end: she is gone and her followers are Lost in the dark. */
    void leadAstray(ServerLevel level, java.util.List<ServerPlayer> followers) {
        for (ServerPlayer pl : followers) {
            pl.addEffect(new MobEffectInstance(Beings.LOST, LOST_TICKS, 0));
            pl.sendOverlayMessage(Component.translatable("message.mechanical.bergsra.astray").withStyle(ChatFormatting.GRAY));
            Faith.award(pl, "folklore/bergsra_astray");
        }
        discard(); // no puff: she is simply not there any more
    }

    @Override
    void struck(ServerLevel level, ServerPlayer player) {
        player.addEffect(new MobEffectInstance(Beings.LOST, LOST_TICKS, 0));
        player.sendOverlayMessage(Component.translatable("message.mechanical.bergsra.astray").withStyle(ChatFormatting.GRAY));
        discard();
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return true;
    }

    /** For tests: as if she had led for long enough. */
    void skipLure() {
        led = LURE_TICKS - 1;
    }
}
