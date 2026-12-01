package com.mechanical.people;

import com.mechanical.CampAge;
import com.mechanical.Mechanical;
import com.mechanical.people.Neighbours.Settlement;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Growing tribes phase 11 (docs/growing-tribes-plan.md, part H): an established camp sends a caravan of its own now and then,
 * in its name and colours, with what its stores can spare: to a player camp whose people it thinks well of (who sell nothing
 * to it but may buy its lots), or to an NPC tribe it is friends with (Relations), where goods change hands both ways.
 * The people with the Trader Caravan are not counted as the camp's.
 */
final class TribeCaravans {
    static final long GAP = 7L * 24000, RETRY = 12000;
    static final int GAIN = 3, MAX_LOTS = 4, WATCHED = 96;
    /** By stores kind (wood, stone, hides): what a camp keeps for itself, a lot's size and its price in copper. */
    static final int[] KEEP = {40, 20, 8}, LOT = {8, 8, 4}, PRICE = {6, 5, 10};

    private TribeCaravans() {}

    /** Called while the camp is loaded. */
    static void tick(ServerLevel level, Neighbours data, Settlement s, long now) {
        if (s.stage < 3) return;
        if (s.ware.nextCaravan == 0) s.ware.nextCaravan = now + level.getRandom().nextInt((int) GAP);
        else if (now >= s.ware.nextCaravan) s.ware.nextCaravan = now + (send(level, data, s) ? GAP : RETRY);
        else return;
        data.setDirty();
    }

    /** How many lots of {@code kind} the camp can spare. */
    static int lots(Settlement s, int kind) {
        return Math.clamp((s.stock[kind] - KEEP[kind]) / LOT[kind], 0, MAX_LOTS);
    }

    /** The kind it has most lots to spare of, other than {@code not}; -1 if none. */
    private static int spare(Settlement s, int not) {
        int best = -1;
        for (int k = 0; k < 3; k++) if (k != not && lots(s, k) > 0 && (best < 0 || lots(s, k) > lots(s, best))) best = k;
        return best;
    }

    private static boolean send(ServerLevel level, Neighbours data, Settlement s) {
        if (spare(s, -1) < 0) return false;
        Tribe tribe = s.tribeInfo();
        List<Settlement> friends = Relations.of(data, s).stream().filter(o -> o.hasFire() && Relations.get(data, s, o) >= Relations.FRIENDS).toList();
        List<CampAge.Camp> camps = CampAge.get(level).camps().stream().filter(c -> c.centre.closerThan(s.centre, Relations.RANGE)
                && level.players().stream().anyMatch(p -> p.blockPosition().closerThan(c.centre, WATCHED) && tribe.reputation(p) >= Tribe.FRIENDLY)).toList();
        if (friends.isEmpty() && camps.isEmpty()) return false;
        int pick = level.getRandom().nextInt(friends.size() + camps.size());
        if (pick < friends.size()) {
            exchange(level, data, s, friends.get(pick));
            return true;
        }
        return visitPlayers(level, s, camps.get(pick - friends.size()).centre);
    }

    /** Goods change hands between two friends; seen only if a player is at the other end. */
    static void exchange(ServerLevel level, Neighbours data, Settlement s, Settlement friend) {
        int give = spare(s, -1);
        if (give < 0) return;
        int back = friend.ware == null ? -1 : spare(friend, give);
        move(level, s, friend, give, lots(s, give) * LOT[give]);
        if (back >= 0) move(level, friend, s, back, lots(friend, back) * LOT[back]);
        Relations.befriend(level, data, s, friend, GAIN);
        List<ServerPlayer> watching = level.players().stream().filter(p -> p.blockPosition().closerThan(friend.centre, WATCHED)).toList();
        if (watching.isEmpty() || !level.isPositionEntityTicking(friend.centre)) return;
        Tribesperson leader = caravan(level, s, toward(friend.centre, s.centre, 20));
        if (leader != null) leader.stock.deals.removeIf(CaravanTrade.Deal::sale); // their load went into the friend's stores
        for (ServerPlayer p : watching)
            p.sendSystemMessage(Component.translatable("chat.mechanical.tribe_caravan.friend", s.tribeInfo().name(), friend.tribeInfo().name()));
    }

    private static void move(ServerLevel level, Settlement from, Settlement to, int kind, int n) {
        int[] cost = new int[3];
        cost[kind] = n;
        if (!from.ware.take(level, from, cost)) return;
        to.ware.add(level, to, from.ware.item(kind, n));
    }

    /** A caravan to the edge of a player camp, selling what the camp could spare (taken out of its stores). */
    static boolean visitPlayers(ServerLevel level, Settlement s, BlockPos camp) {
        BlockPos stop = Caravans.atCampEdge(level, toward(camp, s.centre, 20));
        if (!level.isPositionEntityTicking(stop)) return false;
        List<CaravanTrade.Deal> goods = new ArrayList<>();
        int[] cost = new int[3];
        for (int k = 0; k < 3; k++) {
            int n = lots(s, k);
            if (n == 0) continue;
            cost[k] = n * LOT[k];
            goods.add(new CaravanTrade.Deal(s.ware.item(k, LOT[k]), PRICE[k], n, true));
        }
        if (goods.isEmpty()) return false;
        Tribesperson leader = caravan(level, s, stop);
        if (leader == null) return false;
        // shortcut: what they do not sell is gone with the caravan, carry it back when camps run short because of it
        s.ware.take(level, s, cost);
        leader.stock.deals.removeIf(CaravanTrade.Deal::sale);
        leader.stock.deals.addAll(0, goods);
        for (ServerPlayer p : level.players())
            if (p.blockPosition().closerThan(camp, WATCHED)) {
                p.sendSystemMessage(Component.translatable("chat.mechanical.tribe_caravan.coming", s.tribeInfo().name()));
                TribeVisits.award(p, "tribe_own_caravan");
            }
        return true;
    }

    private static BlockPos toward(BlockPos from, BlockPos to, int dist) {
        Vec3 d = Vec3.atLowerCornerOf(to.subtract(from)).multiply(1, 0, 1);
        d = d.lengthSqr() < 1 ? new Vec3(1, 0, 0) : d.normalize();
        return from.offset((int) Math.round(d.x * dist), 0, (int) Math.round(d.z * dist));
    }

    /** The tribe's own caravan walking in to {@code stop} from the side of its camp. */
    private static Tribesperson caravan(ServerLevel level, Settlement s, BlockPos stop) {
        String kind = switch (s.tribeInfo().specialty) {
            case WOODWORKERS -> "woodsman";
            case STONEWORKERS, TOOLMAKERS -> "mining";
            case HUNTERS -> "hunting";
            case FISHERS, GATHERERS -> "foraging";
        };
        Identifier id = Identifier.fromNamespaceAndPath(Mechanical.MODID, kind);
        return Caravans.arrive(level, stop, s.centre, id, false, Caravans.ARRIVE_DIST, s.tribe);
    }
}
