package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mechanical.Calendar;
import com.mechanical.Coins;
import com.mechanical.Mechanical;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.LevelData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The inn (docs/town-life-plan.md, phase 3): the innkeeper lets a guest bed for {@link #ROOM_DAYS} days (the player wakes there
 * after death while it lasts), sells maps to another town, a poor village and a ruin, and like the folk on the square tells
 * rumours: a place the player has heard of goes on their map (M), drawn pale until they have been there. Each resident tells at
 * most one rumour a day.
 */
@EventBusSubscriber(modid = MODID)
public final class TownInn {
    public static final int ROOM_DAYS = 3, ROOM_PRICE = Coins.SILVER;
    /** How near a rumoured place counts as having been there. */
    static final int VISITED = 64;

    /** A let room: the guest bed, when the letting ends (overworld clock). */
    public record Room(GlobalPos bed, long until) {
        static final Codec<Room> CODEC = RecordCodecBuilder.create(i -> i.group(GlobalPos.CODEC.fieldOf("bed").forGetter(Room::bed),
                Codec.LONG.fieldOf("until").forGetter(Room::until)).apply(i, Room::new));
    }

    /** A place heard of: its map icon (MapArt), its name, where it is, and whether the player has been there since. */
    public record Rumour(String kind, String name, int x, int z, boolean visited) {
        static final Codec<Rumour> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("kind").forGetter(Rumour::kind),
                Codec.STRING.fieldOf("name").forGetter(Rumour::name), Codec.INT.fieldOf("x").forGetter(Rumour::x), Codec.INT.fieldOf("z").forGetter(Rumour::z),
                Codec.BOOL.fieldOf("visited").forGetter(Rumour::visited)).apply(i, Rumour::new));
    }

    public static final Supplier<AttachmentType<java.util.Optional<Room>>> ROOM = Mechanical.ATTACHMENTS.register("town_inn_room",
            () -> AttachmentType.builder(() -> java.util.Optional.<Room>empty()).serialize(Room.CODEC.optionalFieldOf("room")).copyOnDeath().build());
    public static final Supplier<AttachmentType<List<Rumour>>> RUMOURS = Mechanical.ATTACHMENTS.register("town_rumours",
            () -> AttachmentType.<List<Rumour>>builder(() -> List.of()).serialize(Rumour.CODEC.listOf().fieldOf("rumours")).copyOnDeath().build());

    // ---- the room ----

    /** The guest bed nearest the innkeeper: a bed's head in the inn that no resident sleeps in. */
    static @Nullable BlockPos guestBed(ServerLevel level, TownResident keeper) {
        if (keeper.town == null) return null;
        List<BlockPos> theirs = keeper.town.people().stream().map(TownResidents.Person::bed).toList();
        BlockPos best = null, at = keeper.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-14, -3, -14), at.offset(14, 12, 14))) {
            BlockState s = level.getBlockState(p);
            if (!(s.getBlock() instanceof BedBlock) || s.getValue(BedBlock.PART) != BedPart.HEAD) continue;
            BlockPos foot = p.relative(s.getValue(BedBlock.FACING).getOpposite());
            if (theirs.contains(p) || theirs.contains(foot)) continue;
            if (best == null || p.distSqr(at) < best.distSqr(at)) best = p.immutable();
        }
        return best;
    }

    /** Lets a guest bed: the player wakes there after death for three days. */
    static Component rent(ServerPlayer player, TownResident keeper) {
        if (!(player.level() instanceof ServerLevel level)) return Component.empty();
        BlockPos bed = guestBed(level, keeper);
        if (bed == null) return Component.translatable("talk.mechanical.town.inn.full");
        if (!Coins.pay(player, ROOM_PRICE)) return Component.translatable("talk.mechanical.town.short", TownServices.coins(ROOM_PRICE));
        player.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(level.dimension(), bed, player.getYRot(), 0), false), false);
        player.setData(ROOM, java.util.Optional.of(new Room(GlobalPos.of(level.dimension(), bed), level.getOverworldClockTime() + ROOM_DAYS * Calendar.CLOCK_DAY)));
        Towns.award(player, "town_inn_room");
        return Component.translatable("talk.mechanical.town.inn.rented", ROOM_DAYS);
    }

    /** A letting run out: the bed is no longer the player's spawn (unless they have set another since). */
    static void expire(ServerPlayer player) {
        Room room = player.getData(ROOM).orElse(null);
        if (room == null || player.level().getServer().overworld().getOverworldClockTime() < room.until()) return;
        var now = player.getRespawnConfig();
        if (now != null && now.respawnData().globalPos().equals(room.bed())) player.setRespawnPosition(null, false);
        player.setData(ROOM, java.util.Optional.empty());
        player.sendSystemMessage(Component.translatable("message.mechanical.town.inn.out"));
    }

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 100 != 0) return;
        expire(p);
        visit(p);
    }

    // ---- maps ----

    /** Somewhere a map or a rumour can point: its icon on the player's map, its name, where. */
    record Place(String kind, String name, BlockPos at) {}

    private static final ResourceKey<Structure> RUIN = ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(MODID, "elkwight_ruin"));

    /** The nearest other town, poor village and Elkwight ruin from a town (null where none is near or the world has none). */
    static List<Place> places(ServerLevel level, BlockPos from, long own) {
        List<Place> out = new ArrayList<>();
        com.mechanical.worldgen.region.TownSites sites = sites(level);
        if (sites != null) {
            int r = 6000, x = from.getX(), z = from.getZ();
            sites.within(x - r, z - r, x + r, z + r).stream().filter(s -> s.seed() != own).min(java.util.Comparator.comparingDouble(s -> s.distance(x, z)))
                    .ifPresent(s -> out.add(new Place("town", TownLands.name(level.getSeed(), s), new BlockPos(s.x(), 64, s.z()))));
            int v = 3000;
            sites.villages(x - v, z - v, x + v, z + v).stream().min(java.util.Comparator.comparingDouble(s -> s.distance(x, z)))
                    .ifPresent(s -> out.add(new Place("tribe_village", TownLands.name(level.getSeed(), s), new BlockPos(s.x(), 64, s.z()))));
        }
        var ruin = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(RUIN);
        if (ruin.isPresent()) {
            var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(ruin.get()), from, 64, false);
            if (found != null) out.add(new Place("ruin", Component.translatable("gui.mechanical.map.place.ruin").getString(), found.getFirst()));
        }
        return out;
    }

    private static com.mechanical.worldgen.region.@Nullable TownSites sites(ServerLevel level) {
        if (!com.mechanical.worldgen.CapitalSite.hasRoads(level)) return null;
        return com.mechanical.worldgen.region.RegionEngine.of(com.mechanical.worldgen.region.RegionCheck.engineSeed(level.getSeed())).towns();
    }

    /** An explorer's map centred on the place, marked with its sign, named for it. */
    static ItemStack map(ServerLevel level, Place p) {
        ItemStack map = MapItem.create(level, p.at().getX(), p.at().getZ(), (byte) 2, true, true);
        MapItem.renderBiomePreviewMap(level, map);
        MapItemSavedData.addTargetDecoration(map, p.at(), "+", p.kind().equals("ruin") ? MapDecorationTypes.RED_X : MapDecorationTypes.PLAINS_VILLAGE);
        map.set(DataComponents.ITEM_NAME, Component.translatable("filled_map.mechanical.town." + p.kind(), p.name()));
        return map;
    }

    /** The innkeeper's maps, one to each place: 2 Silver each. */
    static List<MerchantOffer> maps(ServerLevel level, TownResident keeper) {
        List<MerchantOffer> out = new ArrayList<>();
        if (keeper.town == null) return out;
        for (Place p : places(level, keeper.blockPosition(), keeper.town.key()))
            out.add(new MerchantOffer(new ItemCost(Coins.SILVER_COIN.get(), 2), map(level, p), 2, 0, 0));
        return out;
    }

    // ---- rumours ----

    /** Who has told a rumour today: town key and slot -> the day. shortcut: not saved, a restart lets everyone tell one more; save it if that matters. */
    private static final Map<Long, Long> TOLD = new ConcurrentHashMap<>();

    /** Whether this resident has a rumour to tell today: the innkeeper and tapsters, and anyone on the square. */
    static boolean tells(TownResident r) {
        if (r.person == null || r.town == null) return false;
        String job = r.person.job();
        boolean where = job.equals("innkeeper") || job.equals("tapster") || r.at == TownResident.Place.BREAK && r.going == null;
        Long day = TOLD.get(key(r));
        return where && (day == null || day != Calendar.day(r.town.clock().applyAsLong((ServerLevel) r.level())));
    }

    private static long key(TownResident r) {
        return r.town.key() * 31 + r.person.slot();
    }

    /** The resident tells the player of a place (one a day); the place goes on their map, pale until they have been. */
    static Component tell(ServerPlayer player, TownResident r, @Nullable Place place) {
        if (!tells(r)) return Component.translatable("talk.mechanical.town.rumour.none");
        TOLD.put(key(r), Calendar.day(r.town.clock().applyAsLong((ServerLevel) r.level())));
        if (place == null) return Component.translatable("talk.mechanical.town.rumour.none");
        hear(player, place);
        Towns.award(player, "town_rumour");
        double dx = place.at().getX() - r.getX(), dz = place.at().getZ() - r.getZ();
        String[] dirs = {"south", "southwest", "west", "northwest", "north", "northeast", "east", "southeast"};
        String dir = dirs[Math.floorMod(Math.round(Math.atan2(-dx, dz) / (Math.PI / 4)), 8)];
        double d = Math.hypot(dx, dz);
        String far = d < 1200 ? "near" : d < 3500 ? "day" : "days";
        return Component.translatable("talk.mechanical.town.rumour." + place.kind(), place.name(), Component.translatable("talk.mechanical.town.dir." + dir),
                Component.translatable("talk.mechanical.town.far." + far));
    }

    /** A rumour picked for this resident: one of the places round its town, by the day. */
    static @Nullable Place rumour(ServerLevel level, TownResident r) {
        List<Place> ps = places(level, r.blockPosition(), r.town == null ? 0 : r.town.key());
        if (ps.isEmpty()) return null;
        return ps.get((int) Math.floorMod(TownResidents.mix(key(r), Calendar.day(level.getOverworldClockTime())), ps.size()));
    }

    static void hear(ServerPlayer player, Place p) {
        List<Rumour> now = new ArrayList<>(player.getData(RUMOURS));
        if (now.stream().anyMatch(o -> Math.abs(o.x() - p.at().getX()) < VISITED && Math.abs(o.z() - p.at().getZ()) < VISITED)) return;
        now.add(new Rumour(p.kind(), p.name(), p.at().getX(), p.at().getZ(), false));
        player.setData(RUMOURS, List.copyOf(now));
    }

    /** Rumoured places the player has come to are no longer pale. */
    static void visit(ServerPlayer p) {
        List<Rumour> now = p.getData(RUMOURS);
        if (now.isEmpty() || now.stream().allMatch(Rumour::visited)) return;
        List<Rumour> out = new ArrayList<>();
        boolean changed = false;
        for (Rumour r : now) {
            boolean there = !r.visited() && Math.hypot(r.x() - p.getX(), r.z() - p.getZ()) < VISITED;
            out.add(there ? new Rumour(r.kind(), r.name(), r.x(), r.z(), true) : r);
            changed |= there;
        }
        if (changed) p.setData(RUMOURS, List.copyOf(out));
    }

    /** MapNetwork: the viewer's rumoured places added to the map's landmarks, "heard" while not yet visited. */
    public static String withRumours(@Nullable ServerPlayer player, String json) {
        if (player == null || player.getData(RUMOURS).isEmpty()) return json;
        JsonObject o = JsonParser.parseString(json).getAsJsonObject();
        if (!o.has("landmarks")) o.add("landmarks", new JsonArray());
        JsonArray marks = o.getAsJsonArray("landmarks");
        for (Rumour r : player.getData(RUMOURS)) {
            JsonObject m = new JsonObject();
            m.addProperty("kind", r.kind());
            m.addProperty("x", r.x());
            m.addProperty("z", r.z());
            m.addProperty("name", r.name());
            if (!r.visited()) m.addProperty("heard", true);
            marks.add(m);
        }
        return o.toString();
    }

    static void forget() {
        TOLD.clear();
    }

    private TownInn() {}
}
