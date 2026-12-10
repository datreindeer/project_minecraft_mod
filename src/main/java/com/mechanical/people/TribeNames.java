package com.mechanical.people;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.mechanical.Mechanical;
import com.mojang.serialization.Codec;

import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Every NPC tribe's own name ("Ashmere", shown as "Ashmere Tribe"): a stone-age compound drawn from the tribe's id, rerolled
 * until no other tribe in the world has it, then saved in the overworld so it never changes. Worldgen threads name tribes
 * too (people placed with a camp), so the world's list is held here from level load and every use takes the lock.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class TribeNames extends SavedData {
    private static final String[] FIRST = {"Ash", "Elk", "Raven", "Stone", "Flint", "Birch", "Fern", "Frost", "Ember", "Moss", "Reed",
            "Thorn", "Bracken", "Hazel", "Alder", "Rowan", "Oak", "Willow", "Amber", "Bone", "Antler", "Tusk", "Hide", "Horn", "Grey",
            "Red", "Black", "White", "Long", "High", "Deep", "Swift", "Storm", "Mist", "Cold", "Sun", "Moon", "Star", "Cloud", "Rain",
            "Wolf", "Bear", "Fox", "Owl", "Hare", "Crane", "Boar", "Lynx", "Otter", "Salmon"};
    private static final String[] SECOND = {"fell", "mere", "holm", "ford", "brook", "hollow", "moor", "crag", "fen", "ridge", "water",
            "wood", "stone", "field", "dale", "shaw", "burn", "tarn", "howe", "scar", "beck", "lea", "combe", "heath", "cliff", "rock",
            "hearth", "fire", "horn", "tooth", "claw", "feather", "track", "path", "spring", "vale"};
    /** Rerolls before falling back to a numbered name; FIRST x SECOND gives ~1800 names, far more than one world's tribes. */
    private static final int TRIES = 400;

    private static final Codec<TribeNames> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.STRING)
            .xmap(TribeNames::new, t -> t.names).fieldOf("names").codec();
    private static final SavedDataType<TribeNames> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "tribe_names"),
            () -> new TribeNames(Map.of()), CODEC);
    private static final Object LOCK = new Object();
    /** The running world's names (server and singleplayer), or null on a client of a remote server. */
    private static TribeNames world;
    /** Names a remote server told this client (clan.Lands' tribe land title). */
    private static final Map<UUID, String> TOLD = new ConcurrentHashMap<>();

    private final Map<UUID, String> names;
    private final Set<String> used = new HashSet<>();

    private TribeNames(Map<UUID, String> names) {
        this.names = new HashMap<>(names);
        used.addAll(names.values());
    }

    /** Attempt {@code n} of the tribe's name: the same id always gives the same list of tries. */
    static String candidate(UUID id, int n) {
        SplittableRandom r = new SplittableRandom(id.getMostSignificantBits() * 31 + id.getLeastSignificantBits() + n * 0x9E3779B97F4A7C15L);
        String a, b;
        do {
            a = FIRST[r.nextInt(FIRST.length)];
            b = SECOND[r.nextInt(SECOND.length)];
        } while (a.equalsIgnoreCase(b));
        return n < TRIES ? a + b : a + b + " " + (n / TRIES + 1);
    }

    /** The tribe's name, given (and saved) the first time it is asked for. */
    public static String get(UUID id) {
        synchronized (LOCK) {
            if (world != null) return world.assign(id);
        }
        String told = TOLD.get(id);
        return told != null ? told : candidate(id, 0);
    }

    /** A remote server's name for a tribe (the client has no world list). */
    public static void told(UUID id, String name) {
        TOLD.put(id, name);
    }

    String assign(UUID id) {
        String name = names.get(id);
        if (name != null) return name;
        for (int n = 0; ; n++) {
            name = candidate(id, n);
            if (used.add(name)) break;
        }
        names.put(id, name);
        setDirty();
        return name;
    }

    /** For the gametest: a throwaway list, so the test never fills the world's own. */
    static TribeNames fresh() {
        return new TribeNames(Map.of());
    }

    @SubscribeEvent
    static void onLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            TribeNames data = level.getDataStorage().computeIfAbsent(TYPE);
            synchronized (LOCK) {
                world = data;
            }
        }
    }

    @SubscribeEvent
    static void onStopped(ServerStoppedEvent event) {
        synchronized (LOCK) {
            world = null;
        }
        TOLD.clear();
    }
}
