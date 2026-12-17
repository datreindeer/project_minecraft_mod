package com.mechanical.dashboard;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mechanical.Mechanical;
import com.mechanical.Sanity;
import com.mechanical.Temperature;
import com.mechanical.clan.Clans;
import com.mechanical.equipment.Accessory;
import com.mechanical.people.Tribe;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatType;
import net.minecraft.stats.Stats;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.TagValueOutput;
import net.neoforged.neoforge.attachment.AttachmentHolder;

/**
 * Everyone who has ever played, for the dashboard: {@link #list} is a card each (/api/players), {@link #detail} all that is known of
 * one (/api/player/&lt;uuid&gt;). Players who are away are read from the world's players folder. Server thread only.
 */
final class Profiles {
    /** The card of a player who is away, and the time their file was saved: read again only when it changes. */
    private record Away(long saved, JsonObject card) {}

    private static final Map<UUID, Away> AWAY = new HashMap<>();

    private Profiles() {}

    private static Path file(MinecraftServer server, LevelResource dir, UUID id, String type) {
        return server.getWorldPath(dir).resolve(id + type);
    }

    static JsonArray list(MinecraftServer server) {
        Clans clans = Clans.get(server);
        JsonArray out = new JsonArray();
        Set<UUID> listed = new HashSet<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            listed.add(p.getUUID());
            Faces.want(server, p.getGameProfile());
            out.add(online(server, p, clans));
        }
        // shortcut: looks at every player file's date once a second, fine for hundreds of players; keep the list between builds if there are thousands
        File[] files = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).toFile().listFiles((dir, name) -> name.length() == 40 && name.endsWith(".dat"));
        for (File f : files == null ? new File[0] : files) {
            UUID id;
            try {
                id = UUID.fromString(f.getName().substring(0, 36));
            } catch (IllegalArgumentException e) {
                continue; // not a player
            }
            if (!listed.add(id)) continue;
            long saved = f.lastModified();
            Away away = AWAY.get(id);
            if (away == null || away.saved != saved) AWAY.put(id, away = new Away(saved, away(server, id, saved)));
            JsonObject o = away.card.deepCopy();
            identity(server, o, id, clans);
            out.add(o);
            Faces.wantAway(server, id);
        }
        for (Clans.Clan c : clans.all())
            for (Clans.Member m : c.members()) // a tribe member whose file is gone
                if (listed.add(m.id())) {
                    JsonObject o = new JsonObject();
                    o.addProperty("online", false);
                    identity(server, o, m.id(), clans);
                    out.add(o);
                }
        return out;
    }

    private static void identity(MinecraftServer server, JsonObject o, UUID id, Clans clans) {
        o.addProperty("uuid", id.toString());
        Clans.Clan c = clans.clanOf(id);
        o.addProperty("tribe", c == null ? null : c.name());
        String name = server.services().nameToIdCache().get(id).map(NameAndId::name).orElse(null); // forgets a player after a month
        if (name == null && c != null) name = c.members().stream().filter(m -> m.id().equals(id)).map(Clans.Member::name).findAny().orElse(null);
        if (name == null) name = Faces.name(id);
        o.addProperty("name", name != null ? name : "Unknown " + id.toString().substring(0, 8));
    }

    private static JsonObject online(MinecraftServer server, ServerPlayer p, Clans clans) {
        JsonObject o = new JsonObject();
        identity(server, o, p.getUUID(), clans);
        o.addProperty("name", p.getGameProfile().name());
        o.addProperty("online", true);
        place(o, p.getX(), p.getY(), p.getZ(), p.level().dimension().identifier().toString());
        o.addProperty("health", p.getHealth());
        o.addProperty("maxHealth", p.getMaxHealth());
        o.addProperty("food", p.getFoodData().getFoodLevel());
        o.addProperty("ping", p.connection.latency());
        summary(o, p.getData(Skills.XP.get()), server.getPlayerList().getPlayerStats(p));
        return o;
    }

    private static JsonObject away(MinecraftServer server, UUID id, long saved) {
        JsonObject o = new JsonObject();
        o.addProperty("online", false);
        o.addProperty("lastSeen", saved);
        try {
            CompoundTag tag = read(server, id);
            ListTag pos = tag.getListOrEmpty("Pos");
            place(o, pos.getDoubleOr(0, 0), pos.getDoubleOr(1, 0), pos.getDoubleOr(2, 0), tag.getStringOr("Dimension", "minecraft:overworld"));
            summary(o, ints(saved(tag, "skill_xp").getCompoundOrEmpty("xp")), stats(server, id));
        } catch (IOException | RuntimeException e) {
            Mechanical.LOGGER.warn("Mechanical dashboard: could not read player {}", id, e); // the bare card is kept until the file changes
        }
        return o;
    }

    private static void place(JsonObject o, double x, double y, double z, String dim) {
        o.addProperty("x", Math.round(x * 10) / 10.0);
        o.addProperty("y", Math.round(y * 10) / 10.0);
        o.addProperty("z", Math.round(z * 10) / 10.0);
        o.addProperty("dim", dim);
    }

    /** What a card shows besides who and where: the levels, time played, deaths and kills. */
    private static void summary(JsonObject o, Map<String, Integer> xp, ServerStatsCounter stats) {
        int total = 0, best = 1;
        for (Skill s : Skill.values()) {
            int level = Skills.level(xp.getOrDefault(s.key(), 0));
            total += level;
            if (level > best) {
                best = level;
                o.addProperty("bestSkill", Words.of(s.langKey()));
                o.addProperty("bestLevel", level);
            }
        }
        o.addProperty("totalLevel", total);
        o.addProperty("playTicks", stats.getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)));
        o.addProperty("deaths", stats.getValue(Stats.CUSTOM.get(Stats.DEATHS)));
        o.addProperty("kills", stats.getValue(Stats.CUSTOM.get(Stats.MOB_KILLS)));
    }

    /** The player's file, brought up to this version (PlayerDataStorage#load would copy a broken file aside on every look). */
    private static CompoundTag read(MinecraftServer server, UUID id) throws IOException {
        CompoundTag tag = NbtIo.readCompressed(file(server, LevelResource.PLAYER_DATA_DIR, id, ".dat"), NbtAccounter.unlimitedHeap());
        return DataFixTypes.PLAYER.updateToCurrentVersion(server.getFixerUpper(), tag, NbtUtils.getDataVersion(tag));
    }

    private static ServerStatsCounter stats(MinecraftServer server, UUID id) {
        return new ServerStatsCounter(server, file(server, LevelResource.PLAYER_STATS_DIR, id, ".json"));
    }

    /** What the mod saved on the player under this name, empty if nothing. */
    private static CompoundTag saved(CompoundTag player, String name) {
        return player.getCompoundOrEmpty(AttachmentHolder.ATTACHMENTS_NBT_KEY).getCompoundOrEmpty(Mechanical.MODID + ":" + name);
    }

    private static Map<String, Integer> ints(CompoundTag tag) {
        Map<String, Integer> out = new HashMap<>();
        for (String k : tag.keySet()) out.put(k, tag.getIntOr(k, 0));
        return out;
    }

    /** All that is known of a player, here or away, or null for somebody who has never played. */
    static String detail(MinecraftServer server, UUID id) {
        return detail(server, id, server.getPlayerList().getPlayer(id));
    }

    /** With the live player {@code p}, or null for one who is away. */
    static String detail(MinecraftServer server, UUID id, ServerPlayer p) {
        Clans clans = Clans.get(server);
        CompoundTag tag;
        JsonObject o;
        ServerStatsCounter stats;
        Set<String> done = new HashSet<>();
        if (p != null) {
            TagValueOutput live = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, server.registryAccess());
            p.saveWithoutId(live);
            tag = live.buildResult();
            o = online(server, p, clans);
            stats = server.getPlayerList().getPlayerStats(p);
            for (AdvancementHolder a : server.getAdvancements().getAllAdvancements())
                if (counted(a) && p.getAdvancements().getOrStartProgress(a).isDone()) done.add(a.id().toString());
        } else {
            File f = file(server, LevelResource.PLAYER_DATA_DIR, id, ".dat").toFile();
            if (!f.isFile()) return null;
            try {
                tag = read(server, id);
                Path earned = file(server, LevelResource.PLAYER_ADVANCEMENTS_DIR, id, ".json");
                if (Files.isRegularFile(earned)) try (Reader in = Files.newBufferedReader(earned)) {
                    JsonParser.parseReader(in).getAsJsonObject().asMap().forEach((k, v) -> {
                        if (v.isJsonObject() && v.getAsJsonObject().has("done") && v.getAsJsonObject().get("done").getAsBoolean()) done.add(k);
                    });
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            o = away(server, id, f.lastModified());
            identity(server, o, id, clans);
            stats = stats(server, id);
        }
        o.addProperty("health", tag.getFloatOr("Health", 0));
        o.addProperty("food", tag.getIntOr("foodLevel", 20));
        o.addProperty("gameMode", GameType.byId(tag.getIntOr("playerGameType", 0)).getName());
        o.addProperty("sanity", saved(tag, "sanity").getFloatOr("value", Sanity.MAX));
        o.addProperty("warmth", saved(tag, "body_temperature").getFloatOr("value", Temperature.COMFORT) / Temperature.MAX * 100);
        o.addProperty("faith", saved(tag, "faith").getFloatOr("value", 0));
        boolean magic = saved(tag, "magic_awakened").getBooleanOr("value", false);
        if (magic) o.addProperty("mana", saved(tag, "mana").getFloatOr("value", 0));
        o.add("worn", worn(tag));
        o.add("skills", skills(ints(saved(tag, "skill_xp").getCompoundOrEmpty("xp"))));
        Clans.Clan clan = clans.clanOf(id);
        o.add("standings", standings(clan != null ? clan.reputation() : ints(saved(tag, "tribe_reputation").getCompoundOrEmpty("tribes"))));
        if (clan != null) clan.members().stream().filter(m -> m.id().equals(id)).findAny().ifPresent(m -> o.addProperty("rank", Clans.RANKS[m.rank()]));
        JsonArray bonds = new JsonArray();
        if (saved(tag, "mage_guild").getBooleanOr("member", false)) bonds.add("Member of the Mage Guild");
        if (saved(tag, "archery_guild").getBooleanOr("member", false)) bonds.add("Member of the Archery Guild");
        if (saved(tag, "friend_of_the_oak").getBooleanOr("friend", false)) bonds.add("Friend of the Oak");
        if (magic) bonds.add("Awakened to magic");
        o.add("bonds", bonds);
        o.add("advancements", advancements(server, done));
        JsonObject all = new JsonObject();
        for (StatType<?> type : BuiltInRegistries.STAT_TYPE) all.add(BuiltInRegistries.STAT_TYPE.getKey(type).getPath(), counts(type, stats));
        o.add("stats", all);
        return o.toString();
    }

    /** What they wear and hold: slot to item id. */
    private static JsonObject worn(CompoundTag tag) {
        JsonObject out = new JsonObject();
        int hand = tag.getIntOr("SelectedItemSlot", 0);
        for (Tag t : tag.getListOrEmpty("Inventory"))
            if (t instanceof CompoundTag item && item.getIntOr("Slot", -1) == hand) out.addProperty("hand", item.getStringOr("id", ""));
        CompoundTag equipment = tag.getCompoundOrEmpty("equipment");
        for (String slot : equipment.keySet()) out.addProperty(slot, equipment.getCompoundOrEmpty(slot).getStringOr("id", ""));
        for (Tag t : saved(tag, "equipment").getListOrEmpty("Items")) {
            if (!(t instanceof CompoundTag item)) continue;
            int slot = item.getIntOr("Slot", -1);
            if (slot >= 0 && slot < Accessory.COUNT) out.addProperty(Accessory.values()[slot].name().toLowerCase(Locale.ROOT), item.getStringOr("id", ""));
        }
        return out;
    }

    private static JsonArray skills(Map<String, Integer> xp) {
        JsonArray out = new JsonArray();
        for (Skill s : Skill.values()) {
            int have = xp.getOrDefault(s.key(), 0), level = Skills.level(have);
            JsonObject o = new JsonObject();
            o.addProperty("key", s.key());
            o.addProperty("name", Words.of(s.langKey()));
            o.addProperty("level", level);
            o.addProperty("xp", have);
            o.addProperty("from", Skills.xpForLevel(level));
            if (level < Skills.MAX_LEVEL) o.addProperty("next", Skills.xpForLevel(level + 1));
            out.add(o);
        }
        return out;
    }

    private static JsonArray standings(Map<String, Integer> reputation) {
        JsonArray out = new JsonArray();
        reputation.forEach((key, value) -> {
            Tribe t;
            try {
                t = Tribe.of(UUID.fromString(key));
            } catch (IllegalArgumentException e) {
                return; // not a tribe id
            }
            JsonObject o = new JsonObject();
            o.addProperty("name", Words.of(t.name()));
            o.addProperty("colour", Snapshot.hex(t.baseColour()));
            o.addProperty("temperament", t.temperament.name().toLowerCase(Locale.ROOT));
            o.addProperty("value", value);
            o.addProperty("standing", Words.of(Tribe.standing(value)));
            out.add(o);
        });
        return out;
    }

    /** The mod's own advancements that show in the tabs. */
    private static boolean counted(AdvancementHolder a) {
        return a.id().getNamespace().equals(Mechanical.MODID) && a.value().display().isPresent();
    }

    /** Tab (the first folder of the id) to [earned, all]. */
    private static JsonObject advancements(MinecraftServer server, Set<String> done) {
        Map<String, int[]> tabs = new TreeMap<>();
        for (AdvancementHolder a : server.getAdvancements().getAllAdvancements()) {
            if (!counted(a)) continue;
            int[] n = tabs.computeIfAbsent(a.id().getPath().split("/", 2)[0], k -> new int[2]);
            if (done.contains(a.id().toString())) n[0]++;
            n[1]++;
        }
        JsonObject out = new JsonObject();
        tabs.forEach((tab, n) -> {
            JsonArray pair = new JsonArray();
            pair.add(n[0]);
            pair.add(n[1]);
            out.add(tab, pair);
        });
        return out;
    }

    private static <T> JsonObject counts(StatType<T> type, ServerStatsCounter stats) {
        JsonObject out = new JsonObject();
        Registry<T> registry = type.getRegistry();
        for (Stat<T> s : type) {
            int n = stats.getValue(s);
            if (n > 0) out.addProperty(registry.getKey(s.getValue()).toString(), n);
        }
        return out;
    }
}
