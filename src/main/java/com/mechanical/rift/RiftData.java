package com.mechanical.rift;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mechanical.Mechanical;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** What the Rift remembers, saved with the overworld: whose island is whose, who is inside, and the graves' contents. */
public final class RiftData extends SavedData {
    /** One player inside: the corrupt stone (its anchor, in the overworld) he went in through, and whose island he is on. */
    public record Visit(BlockPos stone, UUID sharer) {
        static final Codec<Visit> CODEC = RecordCodecBuilder.create(i -> i.group(BlockPos.CODEC.fieldOf("stone").forGetter(Visit::stone),
                UUIDUtil.STRING_CODEC.fieldOf("sharer").forGetter(Visit::sharer)).apply(i, Visit::new));
    }

    /** What one player left when he died inside, waiting at the grave by that stone. */
    public record Grave(UUID owner, BlockPos stone, List<ItemStack> items) {
        static final Codec<Grave> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("owner").forGetter(Grave::owner),
                BlockPos.CODEC.fieldOf("stone").forGetter(Grave::stone), ItemStack.CODEC.listOf().fieldOf("items").forGetter(Grave::items))
                .apply(i, Grave::new));
    }

    private static final Codec<RiftData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).fieldOf("islands").forGetter(d -> d.islands),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Visit.CODEC).fieldOf("inside").forGetter(d -> d.inside),
            Grave.CODEC.listOf().fieldOf("graves").forGetter(d -> d.graves),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("built", Map.of()).forGetter(d -> d.built),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).optionalFieldOf("beacons", Map.of()).forGetter(d -> d.beacons),
            Codec.STRING.listOf().optionalFieldOf("taken", List.of()).forGetter(d -> List.copyOf(d.taken)),
            Codec.INT.listOf().optionalFieldOf("fallen", List.of()).forGetter(d -> List.copyOf(d.fallen)))
            .apply(i, RiftData::new));
    private static final SavedDataType<RiftData> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "rift"),
            () -> new RiftData(Map.of(), Map.of(), List.of(), Map.of(), Map.of(), List.of(), List.of()), CODEC);

    private final Map<UUID, Integer> islands;
    private final Map<UUID, Visit> inside;
    private final List<Grave> graves;
    /** Island number -> how many of its blocks stand (RiftIsland). */
    private final Map<String, Integer> built;

    /** Tribe -> which Watch Beacons it has lit, a bit each. */
    private final Map<UUID, Integer> beacons;
    /** "player/island/reliquary" for every reliquary a player has had his loot from. */
    private final Set<String> taken;
    /** Islands whose Gatewarden has fallen for good. */
    private final Set<Integer> fallen;

    private RiftData(Map<UUID, Integer> islands, Map<UUID, Visit> inside, List<Grave> graves, Map<String, Integer> built,
            Map<UUID, Integer> beacons, List<String> taken, List<Integer> fallen) {
        this.beacons = new HashMap<>(beacons);
        this.taken = new HashSet<>(taken);
        this.fallen = new HashSet<>(fallen);
        this.built = new HashMap<>(built);
        this.islands = new HashMap<>(islands);
        this.inside = new HashMap<>(inside);
        this.graves = new ArrayList<>(graves);
    }

    public static RiftData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    /** The island number of this tribe (or lone player); a new one the first time. Never reused. */
    public int island(UUID sharer) {
        Integer n = islands.get(sharer);
        if (n != null) return n;
        n = islands.size();
        islands.put(sharer, n);
        setDirty();
        return n;
    }

    /** How many of island {@code n}'s blocks stand; -1 if it has never been begun. */
    public int built(int n) {
        return built.getOrDefault(Integer.toString(n), -1);
    }

    void built(int n, int blocks) {
        built.put(Integer.toString(n), blocks);
        if (pending == -1) pending = -2;
        setDirty();
    }

    private int pending = -2; // an island still rising, -1 none, -2 not looked yet

    /** An island begun and not yet whole, or -1. */
    int unfinished() {
        int whole = RiftIsland.size();
        if (pending == -1 || pending >= 0 && built(pending) < whole) return pending;
        pending = built.entrySet().stream().filter(e -> e.getValue() < whole).map(e -> Integer.parseInt(e.getKey()))
                .findFirst().orElse(-1);
        return pending;
    }

    /** Lights a tribe's beacon {@code i}; false if it already burned for them. */
    boolean lightBeacon(UUID sharer, int i) {
        int lit = beacons.getOrDefault(sharer, 0);
        if ((lit & 1 << i) != 0) return false;
        beacons.put(sharer, lit | 1 << i);
        setDirty();
        return true;
    }

    int beacons(UUID sharer) {
        return Integer.bitCount(beacons.getOrDefault(sharer, 0));
    }

    /** Notes that this player has had his loot from this reliquary; true the first time. */
    boolean takeFrom(UUID player, int island, BlockPos reliquary) {
        boolean first = taken.add(player + "/" + island + "/" + reliquary.asLong());
        if (first) setDirty();
        return first;
    }

    boolean fallen(int island) {
        return fallen.contains(island);
    }

    void fell(int island) {
        if (fallen.add(island)) setDirty();
    }

    public Visit visit(UUID player) {
        return inside.get(player);
    }

    void enter(UUID player, Visit v) {
        inside.put(player, v);
        setDirty();
    }

    void left(UUID player) {
        if (inside.remove(player) != null) setDirty();
    }

    /** Adds to what this player already has waiting at that stone. */
    void bury(UUID owner, BlockPos stone, List<ItemStack> items) {
        List<ItemStack> all = new ArrayList<>(items);
        graves.removeIf(g -> {
            if (!g.owner.equals(owner) || !g.stone.equals(stone)) return false;
            all.addAll(0, g.items);
            return true;
        });
        graves.add(new Grave(owner, stone.immutable(), all));
        setDirty();
    }

    /** Takes everything this player has at that stone out of the grave. */
    List<ItemStack> claim(UUID owner, BlockPos stone) {
        List<ItemStack> out = new ArrayList<>();
        if (graves.removeIf(g -> {
            if (!g.owner.equals(owner) || !g.stone.equals(stone)) return false;
            out.addAll(g.items);
            return true;
        })) setDirty();
        return out;
    }

    /** The stone whose graves the block at {@code grave} holds, or null. */
    BlockPos stoneOfGrave(BlockPos grave) {
        return graves.stream().map(Grave::stone).filter(s -> Rift.gravePos(s).equals(grave)).findFirst().orElse(null);
    }

    public boolean anyGrave(BlockPos stone) {
        return graves.stream().anyMatch(g -> g.stone.equals(stone));
    }
}
