package com.mechanical.people;

import com.mechanical.Mechanical;
import com.mechanical.village.TownMayor;
import com.mechanical.village.TownWorker;
import com.mechanical.village.Towns;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The talk screen of everyone who can be talked to (tribesfolk, Stone Watchers, townsfolk, dwarves): the server sends
 * {@link Open} (who, what they say, which buttons), the client shows client.people.TribeDialogScreen, and a click comes
 * back as {@link Answer}, which the server checks again (the speaker still there and close, the button offered), so on a
 * server whoever answers an envoy's question first decides. A new button: a bit, a choice, a line in the screen and a
 * case in the speaker's {@link Talker#answer}.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class TribeDialog {
    /** Button bits. Farewell is always there. */
    public static final int TRADE = 1, YES_NO = 2, ROAD = 4, UPGRADE = 8, QUEST = 16, HIRE = 32, PAY = 64, HOME = 128, TELEPORT = 256, GUILD = 512, JOIN = 1024, BUY = 2048, CAPITAL = 4096, JOIN_GUILD = 8192, SHOP = 16384, AUDIENCE = 32768;
    /** The town guilds' (village.TownGuild): take the trial, train an hour in the yard. Bits 27-28, clear of the services. */
    public static final int TRIAL = 1 << 27, TRAIN = 1 << 28;
    /** Answers. */
    public static final int CHOOSE_TRADE = 0, CHOOSE_YES = 1, CHOOSE_NO = 2, CHOOSE_ROAD = 3, CHOOSE_UPGRADE = 4,
            CHOOSE_QUEST = 5, CHOOSE_HIRE = 6, CHOOSE_PAY = 7, CHOOSE_HOME = 8, CHOOSE_TELEPORT = 9, CHOOSE_GUILD = 10, CHOOSE_JOIN = 11, CHOOSE_BUY = 12, CHOOSE_CAPITAL = 13, CHOOSE_JOIN_GUILD = 14, CHOOSE_SHOP = 15, CHOOSE_AUDIENCE = 16;
    /** The towns' services (village/TownServices, docs/town-life-plan.md phases 2-3), high bits clear of the others. */
    public static final int MEND = 1 << 20, REINFORCE = 1 << 21, HIRE_HORSE = 1 << 22, RENT_BED = 1 << 23, VAULT = 1 << 24, EXCHANGE = 1 << 25, RUMOUR = 1 << 26;
    public static final int CHOOSE_MEND = 30, CHOOSE_REINFORCE = 31, CHOOSE_HIRE_HORSE = 32, CHOOSE_RENT_BED = 33, CHOOSE_VAULT = 34, CHOOSE_EXCHANGE = 35,
            CHOOSE_RUMOUR = 36;
    public static final int CHOOSE_TRIAL = 40, CHOOSE_TRAIN = 41;
    /** The towns' own tasks (village/TownNotices, TownRequests, TownDefence; docs/town-life-plan.md phases 8-11): hand in a notice, help a resident, the watch's pay. */
    public static final int NOTICE = 1 << 17, REQUEST = 1 << 18, WATCH_PAY = 1 << 19;
    public static final int CHOOSE_NOTICE = 37, CHOOSE_REQUEST = 38, CHOOSE_WATCH_PAY = 39;
    static final double REACH = 10;

    /** Someone whose talk screen has buttons: what a click on one does (only offered ones get here). */
    public interface Talker {
        void answer(ServerPlayer player, int choice);
    }

    /** {@code side}: the speaker's tribe, town or order (empty: none), and {@code standing} the player's reputation with it. */
    public record Open(int entity, Component name, Component text, int buttons, Component side, int standing) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "tribe_dialog"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Open::entity, ComponentSerialization.TRUSTED_STREAM_CODEC, Open::name,
                ComponentSerialization.TRUSTED_STREAM_CODEC, Open::text, ByteBufCodecs.VAR_INT, Open::buttons,
                ComponentSerialization.TRUSTED_STREAM_CODEC, Open::side, ByteBufCodecs.INT, Open::standing, Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    public record Answer(int entity, int choice) implements CustomPacketPayload {
        public static final Type<Answer> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "tribe_answer"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Answer> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Answer::entity, ByteBufCodecs.VAR_INT, Answer::choice, Answer::new);

        @Override
        public Type<Answer> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("2").optional().playToClient(Open.TYPE, Open.CODEC).playToServer(Answer.TYPE, Answer.CODEC, TribeDialog::onAnswer);
    }

    /** The dialog last sent to each player (envoy entity id, button bits): an answer must match it (no forged choices). */
    private record Offered(int entity, int buttons, Component text) {}
    private static final java.util.Map<ServerPlayer, Offered> OFFERED = new java.util.WeakHashMap<>();

    public static void open(ServerPlayer player, Entity speaker, Component text, int buttons) {
        OFFERED.put(player, new Offered(speaker.getId(), buttons, text));
        Tribe side = side(speaker);
        if (side != null) side.meet(player);
        PacketDistributor.sendToPlayer(player, new Open(speaker.getId(), speaker.getDisplayName(), text, buttons,
                side == null ? Component.empty() : side.name(), side == null ? 0 : side.reputation(player)));
    }

    /** Who the speaker stands with, or null (dwarves, spirits and the watchers who have left their kin). */
    static Tribe side(Entity speaker) {
        return switch (speaker) {
            case Eldrin e -> null; // drawn as a Wizard, but not of the Order
            case Wizard w -> Tribe.of(Tribe.WIZARDS);
            case CorruptWatcher w -> null;
            case LostWatcher w -> null;
            case StoneWatcher w -> Tribe.of(Tribe.WATCHERS);
            case Capling c -> Capling.tribe();
            case Tribesperson t -> t.tribe();
            case TownMayor m -> m.town();
            case TownWorker w -> w.town();
            case com.mechanical.village.TownResident r when r.level() instanceof ServerLevel level -> com.mechanical.village.Towns.tribeAt(level, r.blockPosition());
            case Villager v when v.level() instanceof ServerLevel level -> Towns.tribeAt(level, v.blockPosition());
            default -> null;
        };
    }

    /** The speaker of the dialog last opened for this player, or -1 (tests). */
    static int lastSpeaker(ServerPlayer player) {
        Offered o = OFFERED.get(player);
        return o == null ? -1 : o.entity();
    }

    /** The words of the dialog last opened for this player, or null (tests). */
    static Component lastText(ServerPlayer player) {
        Offered o = OFFERED.get(player);
        return o == null ? null : o.text();
    }

    /** Was this choice on the screen the server last opened for this player, for this envoy? */
    static boolean wasOffered(ServerPlayer player, int entity, int choice) {
        Offered o = OFFERED.get(player);
        if (o == null || o.entity() != entity) return false;
        return switch (choice) {
            case CHOOSE_TRADE -> (o.buttons() & TRADE) != 0;
            case CHOOSE_YES, CHOOSE_NO -> (o.buttons() & YES_NO) != 0;
            case CHOOSE_ROAD -> (o.buttons() & ROAD) != 0;
            case CHOOSE_UPGRADE -> (o.buttons() & UPGRADE) != 0;
            case CHOOSE_QUEST -> (o.buttons() & QUEST) != 0;
            case CHOOSE_HIRE -> (o.buttons() & HIRE) != 0;
            case CHOOSE_PAY -> (o.buttons() & PAY) != 0;
            case CHOOSE_HOME -> (o.buttons() & HOME) != 0;
            case CHOOSE_TELEPORT -> (o.buttons() & TELEPORT) != 0;
            case CHOOSE_GUILD -> (o.buttons() & GUILD) != 0;
            case CHOOSE_JOIN -> (o.buttons() & JOIN) != 0;
            case CHOOSE_BUY -> (o.buttons() & BUY) != 0;
            case CHOOSE_CAPITAL -> (o.buttons() & CAPITAL) != 0;
            case CHOOSE_JOIN_GUILD -> (o.buttons() & JOIN_GUILD) != 0;
            case CHOOSE_SHOP -> (o.buttons() & SHOP) != 0;
            case CHOOSE_AUDIENCE -> (o.buttons() & AUDIENCE) != 0;
            case CHOOSE_MEND, CHOOSE_REINFORCE, CHOOSE_HIRE_HORSE, CHOOSE_RENT_BED, CHOOSE_VAULT, CHOOSE_EXCHANGE, CHOOSE_RUMOUR ->
                (o.buttons() & 1 << choice - CHOOSE_MEND + 20) != 0;
            case CHOOSE_TRIAL -> (o.buttons() & TRIAL) != 0;
            case CHOOSE_NOTICE -> (o.buttons() & NOTICE) != 0;
            case CHOOSE_REQUEST -> (o.buttons() & REQUEST) != 0;
            case CHOOSE_WATCH_PAY -> (o.buttons() & WATCH_PAY) != 0;
            case CHOOSE_TRAIN -> (o.buttons() & TRAIN) != 0;
            default -> false;
        };
    }

    /** Server, main thread: a button was clicked. Anything stale or out of reach is ignored. */
    private static void onAnswer(Answer answer, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || player.isSpectator()) return;
        Entity speaker = player.level().getEntity(answer.entity());
        if (speaker == null || !speaker.isAlive() || speaker.distanceToSqr(player) > REACH * REACH
                || !wasOffered(player, answer.entity(), answer.choice())) return;
        OFFERED.remove(player); // one answer per opened dialog
        if (speaker.entityTags().contains(com.mechanical.village.TownGuild.TAG)) com.mechanical.village.TownGuild.answer(player, speaker, answer.choice());
        else if (speaker instanceof Talker talker) talker.answer(player, answer.choice());
        else if (speaker instanceof Villager villager && answer.choice() == CHOOSE_TRADE) villager.mobInteract(player, InteractionHand.MAIN_HAND);
    }

    /** What a click does (also used by tests): open the trade, or answer the leader's question. */
    static void answer(ServerPlayer player, Tribesperson envoy, int choice) {
        switch (choice) {
            case CHOOSE_TRADE -> envoy.openTrade(player);
            case CHOOSE_YES, CHOOSE_NO -> TribeVisits.answerStay(player, envoy, choice == CHOOSE_YES);
            case CHOOSE_ROAD -> RoadBuilding.askRoad(player, envoy);
            case CHOOSE_UPGRADE -> RoadBuilding.askUpgrade(player, envoy);
            case CHOOSE_QUEST -> OakQuests.open(player, envoy);
            case CHOOSE_HIRE -> HiredHunter.hire(player, envoy);
            case CHOOSE_PAY -> HiredHunter.extend(player, envoy);
            case CHOOSE_HOME -> {
                if (player.getUUID().equals(envoy.employer)) HiredHunter.dismiss(envoy, player);
            }
            default -> {}
        }
    }

    private TribeDialog() {}
}
