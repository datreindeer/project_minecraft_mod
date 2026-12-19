package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.mechanical.Calendar;
import com.mechanical.people.Caravans;
import com.mechanical.people.Tribesperson;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The fair (docs/town-life-plan.md phase 4): every {@link #EVERY}th day, by the town's seed, a big caravan from another
 * climate sets up on the square from 08 to 18. Every other fair it brings the seeds and saplings of the other climate;
 * between them it is jewellery or maps. Its kinds come only to fairs (trader_kind weight 0). The innkeeper, the tapsters
 * and the stallkeepers tell when the next one is.
 */
public final class TownFair {
    static final int EVERY = 4;
    /** 08:00 and 18:00 in the clock's day (0 is 06:00). */
    static final long OPEN = 2000, CLOSE = 12000;
    /** TownWork's place for the fair: the caravan's stop, then the middle of the square. */
    static final String STOP = "fair";
    /** The fair's kinds and the climates they are at home in: each comes only to the towns of the others. */
    static final Map<String, Set<Medieval.Style>> KINDS = new LinkedHashMap<>();
    static final List<String> SEEDS = List.of("northern_seeds", "southern_seeds");

    static {
        KINDS.put("northern_seeds", EnumSet.of(Medieval.Style.TEMPERATE));
        KINDS.put("southern_seeds", EnumSet.of(Medieval.Style.DESERT, Medieval.Style.SAVANNA));
        KINDS.put("jewelry", EnumSet.of(Medieval.Style.DESERT));
        KINDS.put("maps", EnumSet.noneOf(Medieval.Style.class));
    }

    /** Is day {@code day} the fair's in {@code town}? */
    static boolean fairDay(long town, long day) {
        return Math.floorMod(day + TownResidents.mix(town, 47), EVERY) == 0;
    }

    /** Days until the next fair, 0 if today. */
    static int untilFair(long town, long day) {
        int d = 0;
        while (!fairDay(town, day + d)) d++;
        return d;
    }

    static boolean open(long clock) {
        long t = Math.floorMod(clock, Calendar.CLOCK_DAY);
        return t >= OPEN && t < CLOSE;
    }

    /** The kind that comes to the fair of {@code day}: the other climate's seeds every other fair, else one of the rest. */
    static String kind(long town, long day, Medieval.Style style) {
        long n = Math.floorDiv(day, EVERY);
        List<String> seeds = new ArrayList<>(), rest = new ArrayList<>();
        for (var e : KINDS.entrySet()) if (!e.getValue().contains(style)) (SEEDS.contains(e.getKey()) ? seeds : rest).add(e.getKey());
        List<String> from = n % 2 == 0 && !seeds.isEmpty() || rest.isEmpty() ? seeds : rest;
        return from.get((int) Math.floorMod(TownResidents.mix(town, n), (long) from.size()));
    }

    /** The town's climate where it has town lands (the tests' made-up towns are temperate). */
    static Medieval.Style style(ServerLevel level, BlockPos at) {
        var site = TownLands.at(level, at);
        return site == null ? Medieval.Style.TEMPERATE : site.style();
    }

    /** The days a fair has been held on, by town: one caravan a fair, also if it leaves or is killed early. */
    static final class Held extends SavedData {
        static final Codec<Held> CODEC = Codec.unboundedMap(Codec.STRING, Codec.LONG).xmap(Held::new, h -> {
            Map<String, Long> out = new HashMap<>();
            h.days.forEach((k, v) -> out.put(Long.toString(k), v));
            return out;
        });
        static final SavedDataType<Held> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(MODID, "town_fairs"), Held::new, CODEC);
        final Map<Long, Long> days = new HashMap<>();

        Held() {}

        Held(Map<String, Long> saved) {
            saved.forEach((k, v) -> days.put(Long.parseLong(k), v));
        }

        static Held get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
        }
    }

    /** Each pass over a town near a player (TownResidents.onTick): on the fair's day and hours, its caravan if not yet come. */
    static @Nullable Tribesperson tick(ServerLevel level, TownResidents.Town town) {
        long clock = town.clock().applyAsLong(level), day = Calendar.day(clock);
        if (!fairDay(town.key(), day) || !open(clock)) return null;
        Held held = Held.get(level);
        if (held.days.getOrDefault(town.key(), Long.MIN_VALUE) == day) return null;
        List<BlockPos> at = TownWork.all(town.key(), STOP);
        if (at.size() < 2 || !level.isPositionEntityTicking(at.get(0))) return null;
        BlockPos stop = at.get(0), middle = at.get(1);
        // along the square's edge: the team side-on to its middle, so the wagon stands clear of the fountain
        float yaw = (float) Math.toDegrees(Math.atan2(-(stop.getX() - middle.getX()), stop.getZ() - middle.getZ())) + 90;
        Identifier kind = Identifier.fromNamespaceAndPath(MODID, kind(town.key(), day, style(level, stop)));
        Tribesperson leader = Caravans.fair(level, stop, kind, yaw, level.getGameTime() + CLOSE - Math.floorMod(clock, Calendar.CLOCK_DAY));
        if (leader == null) return null;
        held.days.put(town.key(), day);
        held.setDirty();
        return leader;
    }

    /** Where on the square the fair stands: a bare cell of it 8 to 12 from its middle, away from the castle; null if none. */
    static @Nullable BlockPos stop(TownLand t) {
        double[] sq = t.square();
        double d = Math.max(1, Math.hypot(sq[0], sq[1]));
        BlockPos best = null;
        double far = -1;
        for (int x = (int) sq[0] - 12; x <= sq[0] + 12; x++)
            for (int z = (int) sq[1] - 12; z <= sq[1] + 12; z++) {
                double r = Math.hypot(x - sq[0], z - sq[1]);
                if (r < 8 || r > 12 || !room(t, x, z)) continue;
                double away = (x - sq[0]) * sq[0] / d + (z - sq[1]) * sq[1] / d; // the castle stands towards the land's middle
                if (away > far) {
                    far = away;
                    best = new BlockPos(t.cx + x, t.ground(x, z), t.cz + z);
                }
            }
        return best;
    }

    /** Square, bare ground round x, z, wide enough for a wagon and its pair. */
    private static boolean room(TownLand t, int x, int z) {
        for (int dx = -3; dx <= 3; dx += 3)
            for (int dz = -3; dz <= 3; dz += 3)
                if (t.kind(x + dx, z + dz) != TownLand.SQUARE || !TownResidents.bare(t, new BlockPos(t.cx + x + dx, t.ground(x + dx, z + dz), t.cz + z + dz))) return false;
        return true;
    }

    /** What the innkeeper, a tapster or a stallkeeper adds about the fair; null for the others. */
    static @Nullable Component news(ServerLevel level, TownResident r) {
        if (r.person == null || r.town == null || !List.of("innkeeper", "tapster", "stallkeeper").contains(r.person.job())) return null;
        long clock = r.town.clock().applyAsLong(level), day = Calendar.day(clock);
        int in = untilFair(r.town.key(), day);
        Component who = Component.translatable("trader_kind.mechanical." + kind(r.town.key(), day + in, style(level, r.blockPosition())));
        if (in == 0 && open(clock)) return Component.translatable("talk.mechanical.town.fair.today", who);
        if (in == 0) return Component.translatable(Math.floorMod(clock, Calendar.CLOCK_DAY) < OPEN ? "talk.mechanical.town.fair.this_morning" : "talk.mechanical.town.fair.over", who);
        return in == 1 ? Component.translatable("talk.mechanical.town.fair.tomorrow", who) : Component.translatable("talk.mechanical.town.fair.days", in, who);
    }

    private TownFair() {}
}
