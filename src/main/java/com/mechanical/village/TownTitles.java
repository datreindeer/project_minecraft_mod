package com.mechanical.village;

import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The end of the lord's chain (docs/town-life-plan.md 3d, phase 12): the oath of fealty makes a player Baron or Baroness of
 * the town, one to a town, shown in his name ("Name, Baron of Town") on the name tag, in chat and the Tab list; the Letters
 * Patent that come with it switch Baron and Baroness and which of a player's towns he goes by. With the title comes a house:
 * the lived-in town house nearest the square. Nobody lives there any more (TownResidents.tick), its holder may build and
 * break inside its plot, the doors are shut to other players, and /town rebuild leaves it as he made it (TownLandFeature).
 * SavedData {@code town_titles}; the clients hear the titles with {@link Titles}.
 */
@EventBusSubscriber(modid = MODID)
public final class TownTitles {
    public static final DeferredItem<LettersPatentItem> LETTERS_PATENT = ITEMS.registerItem("letters_patent", LettersPatentItem::new,
            p -> p.stacksTo(1).rarity(Rarity.EPIC));

    /** A town's title: who holds it, the town's name, the house's plot (world x0, z0, x1, z1; empty while there is none). */
    record Seat(UUID owner, String town, List<Integer> house) {
        static final Codec<Seat> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.CODEC.fieldOf("owner").forGetter(Seat::owner),
                Codec.STRING.fieldOf("town").forGetter(Seat::town), Codec.INT.listOf().fieldOf("house").forGetter(Seat::house)).apply(i, Seat::new));

        boolean holds(int x, int z) {
            return house.size() == 4 && x >= house.get(0) && x <= house.get(2) && z >= house.get(1) && z <= house.get(3);
        }
    }

    /** Which of his towns a player goes by, and whether as Baroness. */
    record Style(long town, boolean lady) {
        static final Codec<Style> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("town").forGetter(Style::town),
                Codec.BOOL.fieldOf("lady").forGetter(Style::lady)).apply(i, Style::new));
    }

    static final class Data extends SavedData {
        static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(Codec.STRING, Seat.CODEC).fieldOf("seats").forGetter(d -> {
                    Map<String, Seat> m = new HashMap<>();
                    d.seats.forEach((k, v) -> m.put(Long.toString(k), v));
                    return m;
                }),
                Codec.unboundedMap(Codec.STRING, Style.CODEC).fieldOf("styles").forGetter(d -> d.styles)).apply(i, (seats, styles) -> {
                    Data d = new Data();
                    seats.forEach((k, v) -> d.seats.put(Long.parseLong(k), v));
                    d.styles.putAll(styles);
                    return d;
                }));
        static final SavedDataType<Data> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(MODID, "town_titles"), Data::new, CODEC);
        /** Town (site seed) -> its title. */
        final Map<Long, Seat> seats = new HashMap<>();
        /** Player uuid -> the title he goes by. */
        final Map<String, Style> styles = new HashMap<>();

        static Data get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(TYPE);
        }
    }

    private TownTitles() {}

    static Data data(Level level) {
        return Data.get(((ServerLevel) level).getServer());
    }

    /** Who holds the town's title, or null. */
    static @Nullable UUID holder(ServerLevel level, long town) {
        Seat s = data(level).seats.get(town);
        return s == null ? null : s.owner();
    }

    /**
     * The oath sworn: {@code p} becomes Baron of the town (site seed {@code town}), with the house {@code house} (world x0, z0,
     * x1, z1, or null). False if another holds it already.
     */
    static boolean grant(ServerPlayer p, long town, String name, int @Nullable [] house) {
        Data d = data(p.level());
        Seat old = d.seats.get(town);
        if (old != null && !old.owner().equals(p.getUUID())) return false;
        d.seats.put(town, new Seat(p.getUUID(), name, house == null ? List.of() : List.of(house[0], house[1], house[2], house[3])));
        Style was = d.styles.get(p.getUUID().toString());
        d.styles.put(p.getUUID().toString(), new Style(town, was != null && was.lady()));
        d.setDirty();
        Towns.award(p, "town_baron");
        if (house != null) leave(p.level(), town, house);
        changed(p.level().getServer());
        return true;
    }

    /** The people of the house move out: those living there now go, and nobody comes in their place. */
    private static void leave(ServerLevel level, long town, int[] house) {
        Map<Integer, UUID> live = TownResidents.LIVE.get(town);
        if (live == null) return;
        for (UUID id : live.values()) {
            Entity e = level.getEntity(id);
            if (e instanceof TownResident r && r.person != null && in(house, r.person.bed())) e.discard();
        }
    }

    private static boolean in(int[] b, BlockPos pos) {
        return pos.getX() >= b[0] && pos.getX() <= b[2] && pos.getZ() >= b[1] && pos.getZ() <= b[3];
    }

    /** The lived-in town house nearest the square, its plot grown by a block (world x0, z0, x1, z1), or null. */
    static int @Nullable [] house(TownLand land, TownResidents.Town town) {
        double[] sq = land.square();
        double qx = land.cx + sq[0], qz = land.cz + sq[1], best = Double.MAX_VALUE;
        int[] out = null;
        for (TownLand.Building b : land.buildings) {
            if (!b.name.equals("home")) continue;
            int[] f = b.box(1), w = {land.cx + f[0], land.cz + f[1], land.cx + f[2], land.cz + f[3]};
            if (town.people().stream().noneMatch(p -> in(w, p.bed()))) continue;
            double d = Math.hypot((w[0] + w[2]) / 2.0 - qx, (w[1] + w[3]) / 2.0 - qz);
            if (d < best) {
                best = d;
                out = w;
            }
        }
        return out;
    }

    /** At the oath of the lord's chain: the title of {@code tribe}'s town, and its house. False if taken (or not a town land). */
    static boolean swear(ServerPlayer p, com.mechanical.people.Tribe tribe) {
        ServerLevel level = p.level();
        Tested t = TESTED.get(tribe.id);
        if (t != null) return grant(p, t.seed(), tribe.name().getString(), t.house());
        ChunkPos c = ChunkPos.unpack(tribe.id.getLeastSignificantBits());
        var site = TownLands.at(level, new BlockPos(c.getMiddleBlockX(), 64, c.getMiddleBlockZ()));
        if (site == null) return false;
        TownResidents.Town town = TownResidents.town(level, site);
        int[] house = town == null ? null : house(TownLands.plan(level, site), town);
        return grant(p, site.seed(), TownLands.name(level.getSeed(), site), house);
    }

    /** For game tests: a made-up town's people, as if a town land's, with its seed and house. */
    record Tested(long seed, int @Nullable [] house) {}

    static final Map<UUID, Tested> TESTED = new java.util.concurrent.ConcurrentHashMap<>();

    /** A town land's people (with a lord to swear to), not an old town's. */
    static boolean lordly(ServerLevel level, com.mechanical.people.Tribe tribe) {
        return TESTED.containsKey(tribe.id) || seed(level, tribe) != 0;
    }

    /** A bed in a lord's house: nobody sleeps there. */
    static boolean housed(ServerLevel level, long town, BlockPos bed) {
        Seat s = data(level).seats.get(town);
        return s != null && s.holds(bed.getX(), bed.getZ());
    }

    /** Within the plot of a house of {@code p}'s own. */
    static boolean mine(Player p, BlockPos pos) {
        if (!(p.level() instanceof ServerLevel level)) return false;
        for (Seat s : data(level).seats.values()) if (s.owner().equals(p.getUUID()) && s.holds(pos.getX(), pos.getZ())) return true;
        return false;
    }

    /** A door, gate or hatch of another's house: shut to {@code p}. */
    static boolean shut(Player p, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock || state.getBlock() instanceof FenceGateBlock)
                || !(p.level() instanceof ServerLevel level) || p.isCreative()) return false;
        for (Seat s : data(level).seats.values())
            if (s.holds(pos.getX(), pos.getZ()) && !s.owner().equals(p.getUUID())) {
                if (p instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("message.mechanical.title.locked", s.town()));
                return true;
            }
        return false;
    }

    /** Something set down in one's own house. */
    static void built(Player p) {
        if (p instanceof ServerPlayer sp) Towns.award(sp, "town_house");
    }

    /** /town rebuild: the columns of the town's lord's house are left alone. */
    static BiPredicate<Integer, Integer> keep(ServerLevel level, long town) {
        Seat s = data(level).seats.get(town);
        return s == null ? (x, z) -> false : s::holds;
    }

    // ---- the title in the name ----

    /** "Name, Baron of Town", or null for one with no title. */
    static @Nullable Component title(Component name, @Nullable String town, boolean lady) {
        return town == null ? null : Component.translatable(lady ? "title.mechanical.baroness" : "title.mechanical.baron", name, town);
    }

    private static @Nullable String townOf(ServerLevel level, UUID player) {
        Data d = data(level);
        Style st = d.styles.get(player.toString());
        Seat s = st == null ? null : d.seats.get(st.town());
        return s != null && s.owner().equals(player) ? s.town() : null;
    }

    /** Server side (chat, messages); the name tag is the client's (client.village.TownTitleClient), from {@link Titles}. */
    @SubscribeEvent
    static void onName(PlayerEvent.NameFormat event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Style st = data(p.level()).styles.get(p.getUUID().toString());
        Component t = title(event.getDisplayname(), townOf(p.level(), p.getUUID()), st != null && st.lady());
        if (t != null) event.setDisplayname(t);
    }

    @SubscribeEvent
    static void onLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) PacketDistributor.sendToPlayer(p, titles(p.level().getServer()));
    }

    /** The titles changed: names made again, every client told. */
    static void changed(MinecraftServer server) {
        server.getPlayerList().getPlayers().forEach(ServerPlayer::refreshDisplayName);
        PacketDistributor.sendToAllPlayers(titles(server));
    }

    static Titles titles(MinecraftServer server) {
        ServerLevel level = server.overworld();
        List<Titles.Entry> out = new ArrayList<>();
        for (var e : Data.get(server).styles.entrySet()) {
            UUID id = UUID.fromString(e.getKey());
            String town = townOf(level, id);
            if (town != null) out.add(new Titles.Entry(id, town, e.getValue().lady()));
        }
        return new Titles(out);
    }

    /** Server -> client: every player's title. */
    public record Titles(List<Entry> titles) implements CustomPacketPayload {
        public record Entry(UUID player, String town, boolean lady) {
            static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Entry::player,
                    ByteBufCodecs.STRING_UTF8, Entry::town, ByteBufCodecs.BOOL, Entry::lady, Entry::new);
        }

        public static final Type<Titles> TYPE = new Type<>(Identifier.fromNamespaceAndPath(MODID, "town_titles"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Titles> CODEC = Entry.CODEC.apply(ByteBufCodecs.list()).map(Titles::new, Titles::titles);

        /** As the name tag shows it. */
        public static @Nullable Component of(List<Entry> titles, UUID player, Component name) {
            for (Entry e : titles) if (e.player().equals(player)) return title(name, e.town(), e.lady());
            return null;
        }

        @Override
        public Type<Titles> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(Titles.TYPE, Titles.CODEC);
    }

    // ---- the Letters Patent ----

    /** The town's letters: used, they switch Baron and Baroness and make this the town one goes by. */
    public static final class LettersPatentItem extends Item implements MayorQuests.TownReward {
        public LettersPatentItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
            CustomData cd = player.getItemInHand(hand).get(DataComponents.CUSTOM_DATA);
            long town = cd == null ? 0 : cd.copyTag().getLongOr("town", 0);
            Data d = data(server);
            Seat s = d.seats.get(town);
            if (s == null || !s.owner().equals(p.getUUID())) {
                p.sendOverlayMessage(Component.translatable("message.mechanical.title.not_yours"));
                return InteractionResult.FAIL;
            }
            Style was = d.styles.get(p.getUUID().toString());
            boolean lady = was != null && was.town() == town ? !was.lady() : was != null && was.lady();
            d.styles.put(p.getUUID().toString(), new Style(town, lady));
            d.setDirty();
            changed(server.getServer());
            p.sendSystemMessage(Component.translatable("message.mechanical.title.styled", p.getDisplayName()).withStyle(ChatFormatting.GOLD));
            level.playSound(null, p.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
            return InteractionResult.SUCCESS;
        }
    }

    /** The letters for the town of site seed {@code town}. */
    static void seal(ItemStack letters, long town) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("town", town);
        letters.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** The site seed of the town land whose people are {@code town}'s, or 0 (an old town). */
    static long seed(ServerLevel level, com.mechanical.people.Tribe town) {
        Tested t = TESTED.get(town.id);
        if (t != null) return t.seed();
        ChunkPos c = ChunkPos.unpack(town.id.getLeastSignificantBits());
        var site = TownLands.at(level, new BlockPos(c.getMiddleBlockX(), 64, c.getMiddleBlockZ()));
        return site == null ? 0 : site.seed();
    }
}
