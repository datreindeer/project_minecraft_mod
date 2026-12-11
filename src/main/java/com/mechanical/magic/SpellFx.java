package com.mechanical.magic;

import static com.mechanical.Mechanical.MODID;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * The shape of an instant spell for the clients near it (client.SpellVisuals draws it for a few ticks): Stone Spike (the
 * spot), Gust (the staff's head and the look), Chain Spark (the staff's head and every one struck), Thorn Lash (head and end).
 */
@EventBusSubscriber(modid = MODID)
public record SpellFx(String spell, List<Vec3> points) implements CustomPacketPayload {
    public static final Type<SpellFx> TYPE = new Type<>(Identifier.fromNamespaceAndPath(MODID, "spell_fx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SpellFx> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, SpellFx::spell,
            Vec3.STREAM_CODEC.apply(ByteBufCodecs.list(16)), SpellFx::points, SpellFx::new);

    @Override
    public Type<SpellFx> type() {
        return TYPE;
    }

    public static void send(ServerLevel level, String spell, Vec3... points) {
        Vec3 at = points[0];
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, 64, new SpellFx(spell, List.of(points)));
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(TYPE, CODEC);
    }
}
