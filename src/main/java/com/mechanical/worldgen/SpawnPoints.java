package com.mechanical.worldgen;

import java.util.function.Supplier;

import com.mechanical.Mechanical;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Players who once picked a desert, snow or jungle start (the choice is gone: everyone begins on the World Spawn
 * Monument) keep the small monument they got as their own spawn point.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class SpawnPoints {
    /** The player's chosen start, if they chose a land other than the world spawn. Survives death. */
    public static final Supplier<AttachmentType<BlockPos>> POINT = Mechanical.ATTACHMENTS.register("spawn_point", () -> AttachmentType
            .<BlockPos>builder(() -> BlockPos.ZERO).serialize(BlockPos.CODEC.fieldOf("pos")).copyOnDeath().build());

    /** Loads the class so the attachment registers. */
    public static void init() {}

    /** Dying with no bed puts you back on your own monument, not at the world spawn. */
    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.isEndConquered() || !(event.getEntity() instanceof ServerPlayer p) || !p.hasData(POINT.get()) || !(p.level() instanceof ServerLevel level)) return;
        if (!SpawnMonument.isProtected(level, p.blockPosition())) return; // a bed or anchor took them elsewhere
        BlockPos c = p.getData(POINT.get());
        p.connection.teleport(c.getX() + 0.5, c.getY(), c.getZ() + 0.5, 180.0F, 0.0F);
    }

    private SpawnPoints() {}
}
