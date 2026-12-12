package com.mechanical.clan;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mechanical.Mechanical;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The tribe screen's traffic. The client asks ({@link Request}, the G key) and clicks ({@link Action}); the server checks
 * every click against the rules in {@link Clans} and answers with a {@link View} of what this player may see and do.
 * After any change every online player gets a fresh view; a client only uses it while the screen is open.
 * Every player also gets a {@link Roster} (all tribes and the solo players' ages) for the Tab list (client.clan.TribeTabList).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class ClanNetwork {
    public static final int FOUND = 0, CLAIM_PIT = 1, INVITE = 2, ACCEPT = 3, DECLINE = 4, LEAVE = 5, KICK = 6, PROMOTE = 7,
            DEMOTE = 8, HAND_OVER = 9, VOTE_DISBAND = 10, VOTE_MOVE = 11, VOTE_LEADER = 12, YES = 13, NO = 14, COLOUR = 15, PARTY = 16;
    public static final UUID NONE = new UUID(0, 0);

    public record Request() implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "clan_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.unit(new Request());

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }

    public record Action(int action, UUID target, String text) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "clan_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Action::action, UUIDUtil.STREAM_CODEC, Action::target,
                ByteBufCodecs.stringUtf8(64), Action::text, Action::new);

        @Override
        public Type<Action> type() {
            return TYPE;
        }
    }

    public record Row(UUID id, String name, int rank, boolean online) {}

    public record Entry(UUID id, String name) {}

    /**
     * The standing (their player tribe's, A4: people.Tribe#standings) with one NPC people (tribe, town or faction), for the
     * Relations screen (J). {@code name} comes from the server: a town's name is only known there.
     */
    public record Relation(UUID tribe, net.minecraft.network.chat.Component name, int rep) {}

    /**
     * What one player sees. {@code voteKind} -1 when no vote runs; {@code myBallot} -1 not voted, 0 no, 1 yes.
     * {@code party}: the tribe is only a party ({@link Clans.Clan#party}), whose leader founds a tribe where {@code canPit}.
     * {@code open}: open the screen (an answer to the G key) rather than only refresh it.
     */
    public record View(boolean open, boolean inClan, boolean party, String name, int age, int colour, int myRank, boolean hasPit, boolean canPit,
                       List<Row> members, int voteKind, String voteWho, int yes, int no, int voters, long daysLeft, int myBallot,
                       boolean canLeaderVote, List<Entry> invites, List<Entry> invitable, List<Relation> relations) implements CustomPacketPayload {
        public static final Type<View> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "clan_view"));
        public static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of(View::write, View::read);

        private static void write(RegistryFriendlyByteBuf b, View v) {
            b.writeBoolean(v.open);
            b.writeBoolean(v.inClan);
            b.writeBoolean(v.party);
            b.writeUtf(v.name);
            b.writeVarInt(v.age);
            b.writeVarInt(v.colour);
            b.writeVarInt(v.myRank);
            b.writeBoolean(v.hasPit);
            b.writeBoolean(v.canPit);
            writeRows(b, v.members);
            b.writeVarInt(v.voteKind);
            b.writeUtf(v.voteWho);
            b.writeVarInt(v.yes);
            b.writeVarInt(v.no);
            b.writeVarInt(v.voters);
            b.writeVarLong(v.daysLeft);
            b.writeVarInt(v.myBallot);
            b.writeBoolean(v.canLeaderVote);
            writeEntries(b, v.invites);
            writeEntries(b, v.invitable);
            b.writeVarInt(v.relations.size());
            for (Relation r : v.relations) {
                b.writeUUID(r.tribe);
                net.minecraft.network.chat.ComponentSerialization.TRUSTED_STREAM_CODEC.encode(b, r.name);
                b.writeVarInt(r.rep);
            }
        }

        private static View read(RegistryFriendlyByteBuf b) {
            return new View(b.readBoolean(), b.readBoolean(), b.readBoolean(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readBoolean(),
                    readRows(b),
                    b.readVarInt(), b.readUtf(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readVarInt(),
                    b.readBoolean(), readEntries(b), readEntries(b), readRelations(b));
        }

        private static List<Relation> readRelations(RegistryFriendlyByteBuf b) {
            List<Relation> out = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) out.add(new Relation(b.readUUID(), net.minecraft.network.chat.ComponentSerialization.TRUSTED_STREAM_CODEC.decode(b), b.readVarInt()));
            return out;
        }

        private static void writeEntries(RegistryFriendlyByteBuf b, List<Entry> entries) {
            b.writeVarInt(entries.size());
            for (Entry e : entries) {
                b.writeUUID(e.id);
                b.writeUtf(e.name);
            }
        }

        private static List<Entry> readEntries(RegistryFriendlyByteBuf b) {
            List<Entry> out = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) out.add(new Entry(b.readUUID(), b.readUtf()));
            return out;
        }

        @Override
        public Type<View> type() {
            return TYPE;
        }
    }

    private static void writeRows(RegistryFriendlyByteBuf b, List<Row> rows) {
        b.writeVarInt(rows.size());
        for (Row r : rows) {
            b.writeUUID(r.id);
            b.writeUtf(r.name);
            b.writeVarInt(r.rank);
            b.writeBoolean(r.online);
        }
    }

    private static List<Row> readRows(RegistryFriendlyByteBuf b) {
        List<Row> out = new ArrayList<>();
        for (int n = b.readVarInt(); n > 0; n--) out.add(new Row(b.readUUID(), b.readUtf(), b.readVarInt(), b.readBoolean()));
        return out;
    }

    /** One tribe on the Tab list: {@code colour} a DyeColor id, {@code age} an index into Clans.AGES, members by rank then name. */
    public record Group(UUID id, String name, int colour, int age, List<Row> members) {}

    /** What the Tab list shows: every tribe, and each online player without a tribe with their own age. */
    public record Roster(int worldAge, List<Group> tribes, Map<UUID, Integer> solo) implements CustomPacketPayload {
        public static final Type<Roster> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "clan_roster"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Roster> CODEC = StreamCodec.of(Roster::write, Roster::read);

        private static void write(RegistryFriendlyByteBuf b, Roster r) {
            b.writeVarInt(r.worldAge);
            b.writeVarInt(r.tribes.size());
            for (Group g : r.tribes) {
                b.writeUUID(g.id);
                b.writeUtf(g.name);
                b.writeVarInt(g.colour);
                b.writeVarInt(g.age);
                writeRows(b, g.members);
            }
            b.writeVarInt(r.solo.size());
            r.solo.forEach((id, age) -> {
                b.writeUUID(id);
                b.writeVarInt(age);
            });
        }

        private static Roster read(RegistryFriendlyByteBuf b) {
            int worldAge = b.readVarInt();
            List<Group> tribes = new ArrayList<>();
            for (int n = b.readVarInt(); n > 0; n--) tribes.add(new Group(b.readUUID(), b.readUtf(), b.readVarInt(), b.readVarInt(), readRows(b)));
            Map<UUID, Integer> solo = new LinkedHashMap<>();
            for (int n = b.readVarInt(); n > 0; n--) solo.put(b.readUUID(), b.readVarInt());
            return new Roster(worldAge, tribes, solo);
        }

        @Override
        public Type<Roster> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional()
                .playToServer(Request.TYPE, Request.CODEC, (p, ctx) -> {
                    if (ctx.player() instanceof ServerPlayer sp) PacketDistributor.sendToPlayer(sp, view(sp, true));
                })
                .playToServer(Action.TYPE, Action.CODEC, ClanNetwork::onAction)
                .playToClient(View.TYPE, View.CODEC)
                .playToClient(Roster.TYPE, Roster.CODEC)
                .playToClient(Lands.Entered.TYPE, Lands.Entered.CODEC);
    }

    private static void onAction(Action a, IPayloadContext ctx) {
        if (!(ctx.player() instanceof ServerPlayer player) || player.isSpectator()) return;
        Clans data = Clans.get(player.level().getServer());
        boolean changed = switch (a.action()) {
            case FOUND -> data.found(player, a.text());
            case CLAIM_PIT -> data.claimPit(player);
            case INVITE -> data.invite(player, a.target());
            case ACCEPT -> data.accept(player, a.target());
            case DECLINE -> data.decline(player, a.target());
            case LEAVE -> data.leave(player);
            case KICK -> data.kick(player, a.target());
            case PROMOTE -> data.promote(player, a.target());
            case DEMOTE -> data.demote(player, a.target());
            case HAND_OVER -> data.handOver(player, a.target());
            case VOTE_DISBAND -> data.startVote(player, Clans.VOTE_DISBAND, null);
            case VOTE_MOVE -> data.startVote(player, Clans.VOTE_MOVE, null);
            case VOTE_LEADER -> data.startVote(player, Clans.VOTE_LEADER, a.target());
            case YES -> data.ballot(player, true);
            case NO -> data.ballot(player, false);
            case COLOUR -> data.colour(player, parse(a.text()));
            case PARTY -> data.startParty(player);
            default -> false;
        };
        if (changed) refreshAll(player.level().getServer());
        else PacketDistributor.sendToPlayer(player, view(player, false));
    }

    private static int parse(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Send every online player a fresh view (players are few; only open screens use it) and the Tab list roster. */
    static void refreshAll(MinecraftServer server) {
        Clans.refreshLocator(server);
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) PacketDistributor.sendToPlayer(sp, view(sp, false));
        sendRoster(server);
    }

    static void sendRoster(MinecraftServer server) {
        sendRoster(server, null);
    }

    /** Send everyone the Tab list roster; {@code leaving} (logging out, still on the player list) counts as gone. */
    static void sendRoster(MinecraftServer server, ServerPlayer leaving) {
        Roster roster = roster(server, leaving);
        server.getPlayerList().getPlayers().forEach(ServerPlayer::refreshDisplayName);
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) if (sp != leaving) PacketDistributor.sendToPlayer(sp, roster);
    }

    /** A dye colour lifted toward white, so dark dyes (black, brown, blue) read as text. */
    public static int readable(int dye) {
        int rgb = net.minecraft.world.item.DyeColor.byId(Math.clamp(dye, 0, 15)).getTextureDiffuseColor();
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        return (r + (255 - r) * 2 / 5) << 16 | (g + (255 - g) * 2 / 5) << 8 | (b + (255 - b) * 2 / 5);
    }

    /** Chat and other server messages name a tribe member in the tribe's colour; the name tag is the client's (ClanClient). */
    @SubscribeEvent
    static void onName(PlayerEvent.NameFormat event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Clans.Clan clan = Clans.get(player.level().getServer()).clanOf(player.getUUID());
        if (clan != null) event.setDisplayname(event.getDisplayname().copy().withColor(readable(clan.colour())));
    }

    static Roster roster(MinecraftServer server, ServerPlayer leaving) {
        Clans data = Clans.get(server);
        List<Group> tribes = new ArrayList<>();
        for (Clans.Clan c : data.clans) tribes.add(new Group(c.id, c.name, c.colour, c.age(), rows(server, c, leaving)));
        Map<UUID, Integer> solo = new LinkedHashMap<>();
        for (ServerPlayer sp : server.getPlayerList().getPlayers())
            if (sp != leaving && data.clanOf(sp.getUUID()) == null) solo.put(sp.getUUID(), com.mechanical.WorldAge.of(sp));
        return new Roster(com.mechanical.WorldAge.of(server), tribes, solo);
    }

    /** A tribe's members by rank, then name. */
    static List<Row> rows(MinecraftServer server, Clans.Clan clan, ServerPlayer leaving) {
        List<Row> rows = new ArrayList<>();
        for (Clans.Member m : clan.members) {
            ServerPlayer sp = server.getPlayerList().getPlayer(m.id);
            rows.add(new Row(m.id, m.name, m.rank, sp != null && sp != leaving));
        }
        rows.sort((x, y) -> x.rank() != y.rank() ? Integer.compare(x.rank(), y.rank()) : x.name().compareToIgnoreCase(y.name()));
        return rows;
    }

    static View view(ServerPlayer player, boolean open) {
        MinecraftServer server = player.level().getServer();
        Clans data = Clans.get(server);
        Clans.Clan clan = data.clanOf(player.getUUID());
        List<Entry> invites = new ArrayList<>();
        data.invitesFor(player.getUUID()).forEach((id, name) -> invites.add(new Entry(id, name)));
        if (clan == null) {
            return new View(open, false, false, "", 0, 0, -1, false, data.freePitNear(player) != null, List.of(), -1, "", 0, 0, 0, 0, -1,
                    false, invites, List.of(), relations(player));
        }
        List<Row> rows = rows(server, clan, null);
        int myRank = clan.member(player.getUUID()).rank;
        List<Entry> invitable = new ArrayList<>();
        if (Clans.mayInvite(clan, player.getUUID())) for (ServerPlayer sp : server.getPlayerList().getPlayers())
            if (data.invitable(clan, sp.getUUID())) invitable.add(new Entry(sp.getUUID(), sp.getGameProfile().name()));
        int kind = -1, yes = 0, no = 0, voters = 0, ballot = -1;
        long left = 0;
        String who = "";
        if (clan.vote.isPresent()) {
            Clans.Vote v = clan.vote.get();
            kind = v.kind;
            Clans.Member c = clan.member(v.candidate);
            who = c == null ? "?" : c.name;
            yes = Clans.count(clan, v, true);
            no = Clans.count(clan, v, false);
            voters = Clans.electorate(clan, v);
            left = Math.max(0, v.endsDay - Clans.today(server));
            Boolean mine = v.ballots.get(player.getUUID());
            ballot = mine == null ? -1 : mine ? 1 : 0;
        }
        boolean canPit = clan.pit.isEmpty() && myRank == Clans.LEADER && data.freePitNear(player) != null;
        return new View(open, true, clan.party, clan.name, clan.age(), clan.colour, myRank, clan.pit.isPresent(), canPit, rows, kind, who, yes, no, voters, left,
                ballot, data.canCallLeaderVote(server, clan), invites, invitable, relations(player));
    }

    /** Every NPC people the player has talked with or changed their standing with, best first. */
    static List<Relation> relations(ServerPlayer player) {
        List<Relation> out = new ArrayList<>();
        com.mechanical.people.Tribe.standings(player).forEach((id, rep) -> {
            try {
                UUID uuid = UUID.fromString(id);
                out.add(new Relation(uuid, com.mechanical.people.Tribe.of(uuid).name(), rep));
            } catch (IllegalArgumentException ignored) {
                // not a tribe id: skip
            }
        });
        out.sort((x, y) -> Integer.compare(y.rep(), x.rep()));
        return out;
    }

    private ClanNetwork() {}
}
