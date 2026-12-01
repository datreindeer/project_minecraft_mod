package com.mechanical.people;

import com.mechanical.people.Neighbours.Settlement;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * How NPC tribes stand with each other (growing tribes phase 10): -100..100 for each pair of growing settlements within
 * {@link #RANGE}. The start follows the temperaments, visits raise it, nothing lowers it yet.
 */
public final class Relations {
    public static final int RANGE = 400, VISIT_GAIN = 2, FRIENDS = Tribe.FRIENDLY;

    static int start(Tribe.Temperament a, Tribe.Temperament b) {
        if (a == Tribe.Temperament.RAIDERS ^ b == Tribe.Temperament.RAIDERS) return -10;
        return peaceful(a) && peaceful(b) ? 20 : 0;
    }

    private static boolean peaceful(Tribe.Temperament t) {
        return t == Tribe.Temperament.PEACEFUL || t == Tribe.Temperament.TRADERS;
    }

    /** Camps from before the growing tribes keep no relations. */
    public static boolean related(Settlement a, Settlement b) {
        return a.ware != null && b.ware != null && !a.tribe.equals(b.tribe) && a.centre.closerThan(b.centre, RANGE);
    }

    private static String key(Settlement a, Settlement b) {
        String x = a.tribe.toString(), y = b.tribe.toString();
        return x.compareTo(y) < 0 ? x + "|" + y : y + "|" + x;
    }

    public static int get(Neighbours data, Settlement a, Settlement b) {
        Integer v = data.relations.get(key(a, b));
        return v != null ? v : start(a.tribeInfo().temperament, b.tribeInfo().temperament);
    }

    /** A visit (later also a caravan or trade) between the two. */
    static void befriend(ServerLevel level, Neighbours data, Settlement a, Settlement b, int gain) {
        if (!related(a, b)) return;
        int before = get(data, a, b), now = Math.clamp(before + gain, Tribe.MIN, Tribe.MAX);
        data.relations.put(key(a, b), now);
        data.setDirty();
        if (before >= FRIENDS || now < FRIENDS) return;
        for (ServerPlayer p : level.players()) {
            if (!p.blockPosition().closerThan(a.centre, 128) && !p.blockPosition().closerThan(b.centre, 128)) continue;
            p.sendSystemMessage(Component.translatable("chat.mechanical.relations.friends", a.tribeInfo().name(), b.tribeInfo().name()));
            TribeVisits.award(p, "tribe_npc_friends");
        }
    }

    static void forget(Neighbours data, Settlement gone) {
        String id = gone.tribe.toString();
        data.relations.keySet().removeIf(k -> k.contains(id));
    }

    /** The settlements this one has a relation with. */
    public static List<Settlement> of(Neighbours data, Settlement s) {
        return data.settlements.stream().filter(o -> related(s, o)).toList();
    }

    private Relations() {}
}
