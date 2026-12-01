package com.mechanical.rift;

import com.mechanical.Mechanical;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Sent to a player who has just stepped through a stone: his client plays the arrival (client/RiftArrival). */
@EventBusSubscriber(modid = Mechanical.MODID)
public record ArrivalPayload() implements CustomPacketPayload {
    public static final Type<ArrivalPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "rift_arrival"));
    public static final StreamCodec<ByteBuf, ArrivalPayload> CODEC = StreamCodec.unit(new ArrivalPayload());

    @Override
    public Type<ArrivalPayload> type() {
        return TYPE;
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(TYPE, CODEC);
    }
}
