package com.mechanical.people;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mechanical.Calendar;
import com.mechanical.people.Neighbours.Settlement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Growing tribes, phase 6 (docs/growing-tribes-plan.md, part E): in a camp with a {@link Warehouse} grown-ups pair off
 * into families, each with a home of its own (one of the camp's shelters; a family without one has the camp put up
 * another). A family with a home has a child now and then while the camp has food to spare ({@link #BIRTH_GAP} days
 * apart, {@link #MAX_KIDS} at most); a child grows up in {@link #GROW_DAYS} days and takes the work the camp is short of.
 * Families sleep by their own home. People who die or leave drop out of their family (they are never replaced but by
 * children growing up).
 */
public final class Families {
    public static final int GROW_DAYS = 60, BIRTH_GAP = 30, MAX_KIDS = 2;

    private Families() {}

    /** Two grown-ups (one, once the other is gone), their home (index into the camp's homes, -1 none yet) and children. */
    public static final class Family {
        public UUID a;
        public Optional<UUID> b;
        public int home;
        public long lastBirth;
        public final List<UUID> kids;

        Family(UUID a, Optional<UUID> b, int home, long lastBirth, List<UUID> kids) {
            this.a = a;
            this.b = b;
            this.home = home;
            this.lastBirth = lastBirth;
            this.kids = new ArrayList<>(kids);
        }

        boolean has(UUID id) {
            return a.equals(id) || b.filter(id::equals).isPresent();
        }

        static final Codec<Family> CODEC = RecordCodecBuilder.create(i -> i.group(
                UUIDUtil.STRING_CODEC.fieldOf("a").forGetter(f -> f.a),
                UUIDUtil.STRING_CODEC.optionalFieldOf("b").forGetter(f -> f.b),
                Codec.INT.fieldOf("home").forGetter(f -> f.home),
                Codec.LONG.fieldOf("last_birth").forGetter(f -> f.lastBirth),
                UUIDUtil.STRING_CODEC.listOf().fieldOf("kids").forGetter(f -> f.kids)).apply(i, Family::new));
    }

    static long day(ServerLevel level) {
        return level.getOverworldClockTime() / Calendar.CLOCK_DAY;
    }

    /** The family {@code t} is a grown-up of, or null. */
    static Family of(Settlement s, UUID id) {
        if (s == null || s.ware == null) return null;
        for (Family f : s.ware.families) if (f.has(id)) return f;
        return null;
    }

    /** Where {@code t}'s family lives (the middle of its shelter), or null: a child goes with the family it was born to. */
    static BlockPos homeOf(Tribesperson t) {
        Settlement s = Settlements.of(t);
        if (s == null || s.ware == null) return null;
        for (Family f : s.ware.families)
            if (f.home >= 0 && (f.has(t.getUUID()) || f.kids.contains(t.getUUID()))) return Settlements.homePos((ServerLevel) t.level(), s, f.home);
        return null;
    }

    /** Every so often while the camp is loaded: pairs, homes, births. */
    static void tick(ServerLevel level, Neighbours data, Settlement s, List<Tribesperson> members) {
        long day = day(level);
        // grown-ups not yet in a family pair off
        List<Tribesperson> single = members.stream().filter(t -> !t.isBaby() && of(s, t.getUUID()) == null && !t.role().caravan()).toList();
        for (int i = 0; i + 1 < single.size(); i += 2)
            s.ware.families.add(new Family(single.get(i).getUUID(), Optional.of(single.get(i + 1).getUUID()), -1, day, List.of()));
        // homes: each family its own; one short of a home has the camp put up another shelter
        int homes = Settlements.homeCount(s);
        for (Family f : s.ware.families) {
            if (f.home >= 0 && f.home < homes) continue;
            f.home = -1;
            for (int h = 0; h < homes && f.home < 0; h++) {
                int hh = h;
                if (s.ware.families.stream().noneMatch(o -> o.home == hh)) f.home = h;
            }
        }
        if (s.ware.families.stream().anyMatch(f -> f.home < 0)) Settlements.planHome(level, s);
        // births: a family with a home, while the camp has food to spare for one more
        boolean spare = s.ware.hungry == 0 && s.ware.food >= Settlements.FOOD_DAYS * (Math.max(1, s.ware.people) + 1);
        for (Family f : s.ware.families) {
            if (!spare || f.home < 0 || f.kids.size() >= MAX_KIDS || day - f.lastBirth < BIRTH_GAP) continue;
            BlockPos at = Settlements.homePos(level, s, f.home);
            Tribesperson child = TribeVisits.spawn(level, at, TribeRole.GATHERER, s.centre, s.tribe, false);
            if (child == null) continue;
            child.makeChild(day, f.a);
            f.kids.add(child.getUUID());
            f.lastBirth = day;
            s.ware.people++;
            spare = s.ware.food >= Settlements.FOOD_DAYS * (s.ware.people + 1);
            for (ServerPlayer p : level.players())
                if (p.blockPosition().closerThan(s.centre, 96)) {
                    p.sendSystemMessage(Component.translatable("message.mechanical.settlement.child", s.tribeInfo().name()).withStyle(ChatFormatting.GOLD));
                    TribeVisits.award(p, "tribe_child");
                }
        }
        data.setDirty();
    }

    /** {@code t} died or left: out of their family (a family with nobody grown-up left is gone; its children stay in the camp). */
    static void gone(Tribesperson t) {
        Settlement s = Settlements.of(t);
        if (s == null || s.ware == null || t.role().caravan()) return; // its caravans are not counted among its people
        UUID id = t.getUUID();
        for (Family f : List.copyOf(s.ware.families)) {
            f.kids.remove(id);
            if (f.b.filter(id::equals).isPresent()) f.b = Optional.empty();
            else if (f.a.equals(id)) {
                if (f.b.isPresent()) {
                    f.a = f.b.get();
                    f.b = Optional.empty();
                } else s.ware.families.remove(f);
            }
        }
        s.ware.people = Math.max(0, s.ware.people - 1);
        Neighbours.get((ServerLevel) t.level()).setDirty();
    }

    /** A child of the camp grew up: no longer counted among its family's children (it pairs off on its own). */
    static void grownUp(Tribesperson t) {
        Settlement s = Settlements.of(t);
        if (s == null || s.ware == null) return;
        for (Family f : s.ware.families) f.kids.remove(t.getUUID());
        Neighbours.get((ServerLevel) t.level()).setDirty();
    }

    /** The work a camp's newly grown-up takes: what it has fewest of, the tribe's own speciality first on a tie. */
    static TribeRole roleFor(Settlement s, List<Tribesperson> members) {
        TribeRole[] work = {TribeRole.WOODCUTTER, TribeRole.GATHERER, TribeRole.HUNTER, TribeRole.FISHER};
        TribeRole fav = s == null ? null : s.tribeInfo().specialty.role;
        TribeRole best = fav != null ? fav : work[0];
        long bestN = Long.MAX_VALUE;
        for (TribeRole r : work) {
            long n = members.stream().filter(m -> !m.isBaby() && m.role() == r).count() - (r == fav ? 1 : 0); // the speciality needs more hands
            if (n < bestN) {
                bestN = n;
                best = r;
            }
        }
        return best;
    }
}
