package com.mechanical.people;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * The Stone Watcher caught inside the Rift: down on its knees at the arrival, its shards fallen still. It cannot leave
 * and has given up trying. It takes the trials' hand-ins and says what it knows. Nothing can harm it.
 */
public class LostWatcher extends StoneWatcher {
    public LostWatcher(EntityType<? extends LostWatcher> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    /** Kneels at {@code at} (its feet), facing back toward where people arrive. */
    public void settle(BlockPos at) {
        snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, -110, 0);
        yBodyRot = yHeadRot = -110;
        setCustomName(Component.translatable("entity.mechanical.lost_watcher"));
        setCustomNameVisible(false);
    }

    @Override
    protected String idleVoice() {
        return null; // it has given up: only the hum
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        // one spark, now and then: what is left of its magic
        if (tickCount % 30 == 0)
            level.sendParticles(StoneWatchers.orbit(look().glow), getX(), getY() + 0.1, getZ(), 0, 0.7, 0.012, tickCount * 0.11, 1.0);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        OakQuests.Progress progress = OakQuests.of(OakQuests.Line.WATCHERS, player);
        level().playSound(null, blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.NEUTRAL, 1.2F, 0.6F);
        TribeDialog.open(sp, this, NpcTalk.join(Component.translatable("chat.mechanical.lost_watcher.way"),
                Component.translatable("chat.mechanical.lost_watcher.eye"), OakQuests.questWords(OakQuests.Line.WATCHERS, player)),
                progress.closed() ? 0 : TribeDialog.QUEST);
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurtServer(level, source, damage);
    }
}
