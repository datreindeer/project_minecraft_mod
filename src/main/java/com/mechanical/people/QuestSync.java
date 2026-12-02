package com.mechanical.people;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Mechanical;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The NPC quest lines for the quest screen: it asks when it opens, the server answers with where the player stands in each
 * line they have met (the Oak Folk's, the Stone Watchers', one per town for the mayors'). {@code kind} is oak, watcher or mayor.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class QuestSync {
    public record Entry(String kind, OakQuests.Open open) {
        static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Entry::kind,
                OakQuests.Open.CODEC, Entry::open, Entry::new);
    }

    public record Ask() implements CustomPacketPayload {
        static final Type<Ask> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "quest_sync_ask"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.unit(new Ask());

        @Override
        public Type<Ask> type() {
            return TYPE;
        }
    }

    public record Lines(List<Entry> lines) implements CustomPacketPayload {
        public static final Type<Lines> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "quest_sync"));
        static final StreamCodec<RegistryFriendlyByteBuf, Lines> CODEC = Entry.CODEC.apply(ByteBufCodecs.list()).map(Lines::new, Lines::lines);

        @Override
        public Type<Lines> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(Lines.TYPE, Lines.CODEC).playToServer(Ask.TYPE, Ask.CODEC, QuestSync::onAsk);
    }

    /** Whether the player has the advancement mechanical:wilderness/{@code id}: they have met that giver. */
    private static boolean met(ServerPlayer player, String id) {
        var holder = player.level().getServer().getAdvancements().get(Identifier.fromNamespaceAndPath(Mechanical.MODID, id.contains("/") ? id : "wilderness/" + id));
        return holder != null && player.getAdvancements().getOrStartProgress(holder).isDone();
    }

    private static void onAsk(Ask msg, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        List<Entry> out = new ArrayList<>();
        if (met(player, "oak_folk")) out.add(new Entry("oak", OakQuests.summary(OakQuests.Line.OAK, player)));
        for (var town : com.mechanical.village.MayorQuests.towns(player)) out.add(new Entry("mayor", town));
        if (met(player, "stone_watcher")) out.add(new Entry("watcher", OakQuests.summary(OakQuests.Line.WATCHERS, player)));
        if (met(player, "folklore/wizard_talk")) out.add(new Entry("wizard", OakQuests.summary(OakQuests.Line.WIZARDS, player)));
        PacketDistributor.sendToPlayer(player, new Lines(out));
    }

    private QuestSync() {}
}
