package com.mechanical.magic;

import com.mechanical.Mechanical;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Client -> server: switch the held staff to its other rune. It says nothing else; {@link Runes#switchRune} checks the staff. */
@EventBusSubscriber(modid = Mechanical.MODID)
public record SwitchRunePayload() implements CustomPacketPayload {
    public static final Type<SwitchRunePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "switch_rune"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SwitchRunePayload> CODEC = StreamCodec.unit(new SwitchRunePayload());

    @Override
    public Type<SwitchRunePayload> type() {
        return TYPE;
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) Runes.switchRune(player);
        });
    }
}
