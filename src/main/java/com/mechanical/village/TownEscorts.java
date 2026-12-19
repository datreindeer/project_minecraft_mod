package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mechanical.people.Caravans;
import com.mechanical.people.OakQuests.Task;
import com.mechanical.people.Tribesperson;
import com.mechanical.worldgen.region.TownSites;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * The notice board's journeys (docs/town-life-plan.md 3a, phase 9). {@link Task#ESCORT}: the town's cart (a small caravan with
 * its guards, Caravans#escort) sets out from outside the wall to the nearest poor village, a leg of some 20 blocks at a time; half
 * way a wolf pack (by day) or the dead (by night) fall on it. Paid when it stands in the village. {@link Task#FIND}: someone of
 * the town is lost 120 to 300 blocks out; the notice says which way. Found (talked to) they follow the player and are paid for
 * once back inside the town. Either fails, and its paper goes, when the cart or the lost one dies or is left behind, or after
 * {@link #DAYS} days.
 */
@EventBusSubscriber(modid = MODID)
public final class TownEscorts {
    static final int VILLAGE_REACH = 900, LEG = 20, THERE = 16, DAYS = 2;
    /** Ticks a cart or a lost one may be out of reach (left behind, unloaded) before the job is given up. */
    static final int LEFT = 1200;
    /** The lost one's tag; who found them (persistent data, the player's id). */
    static final String LOST = "mechanical_lost", FOUND = "mechanical_found";
    private static final List<String> NAMES = List.of("Alda", "Bertil", "Edda", "Osric", "Wynn", "Hild", "Cuthbert", "Maren", "Tobin", "Ylva", "Aldo", "Sigrun");
    private static final List<String> FAMILY = List.of("weaver", "baker", "farmer", "miller", "smith", "tanner", "carpenter", "steward");
    private static final List<String> CLERKS = List.of("steward", "stablemaster", "storekeeper");

    /** Who is on a journey now (players by id); filled again as they log in. */
    private static final Map<UUID, ServerPlayer> ON = new HashMap<>();
    /** Per notice key: when its cart or lost one was last seen. */
    private static final Map<String, Long> SEEN = new HashMap<>();

    private TownEscorts() {}

    /** Where a town is, for its journeys: its steward's post (the castle), else its first resident's. */
    static BlockPos home(TownResidents.Town town) {
        for (TownResidents.Person p : town.people()) if (p.job().equals("steward")) return p.post();
        return town.people().getFirst().post();
    }

    private static @Nullable String first(List<String> who, Set<String> jobs) {
        for (String j : who) if (jobs.contains(j)) return j;
        return null;
    }

    /** Today's journeys onto the board: a cart when a poor village lies near, now and then someone lost. */
    static void add(ServerLevel level, TownResidents.Town town, Random r, Set<String> jobs, List<TownNotices.Notice> out) {
        BlockPos home = home(town);
        String clerk = first(CLERKS, jobs);
        TownSites.Site village = clerk == null ? null : TownLands.nearest(level, home.getX(), home.getZ(), VILLAGE_REACH, true);
        if (village != null && r.nextInt(2) == 0) {
            int d = (int) village.distance(home.getX(), home.getZ());
            out.add(new TownNotices.Notice(Task.ESCORT, TownLands.name(level.getSeed(), village), 1, 60 + d / 5, clerk, new BlockPos(village.x(), 0, village.z())));
        }
        String family = first(FAMILY, jobs);
        if (family != null && r.nextInt(3) == 0) {
            double a = r.nextDouble() * Math.PI * 2, d = 120 + r.nextInt(181);
            out.add(new TownNotices.Notice(Task.FIND, NAMES.get(r.nextInt(NAMES.size())), 1, 90 + (int) d / 4, family,
                    home.offset((int) (Math.cos(a) * d), 0, (int) (Math.sin(a) * d))));
        }
    }

    /** "Last seen to the north-east, some 200 blocks out": the lost one's way from the town, for the notice. */
    static Component where(TownResidents.Town town, TownNotices.Notice n) {
        BlockPos home = home(town);
        double dx = n.at().getX() - home.getX(), dz = n.at().getZ() - home.getZ();
        int octant = Math.floorMod((int) Math.round(Math.atan2(dx, -dz) / (Math.PI / 4)), 8);
        String[] dirs = {"north", "north_east", "east", "south_east", "south", "south_west", "west", "north_west"};
        return Component.translatable("notice.mechanical.find.where", Component.translatable("notice.mechanical.dir." + dirs[octant]),
                (int) Math.round(Math.hypot(dx, dz) / 50) * 50);
    }

    /** A journey's notice taken: the cart is set down outside the wall, the lost one waits out there to be come upon. */
    static void start(ServerLevel level, ServerPlayer p, TownResidents.Town town, TownNotices.Taken t, TownNotices.Notice n) {
        ON.put(p.getUUID(), p);
        SEEN.put(t.key(), level.getGameTime());
        if (n.task() != Task.ESCORT) return;
        TownSites.Site site = TownLands.at(level, p.blockPosition());
        BlockPos from;
        if (site != null) { // out past the wall, on the village's side
            double dx = n.at().getX() - site.x(), dz = n.at().getZ() - site.z(), d = Math.max(1, Math.hypot(dx, dz)), out = site.reach() + 10;
            from = new BlockPos((int) (site.x() + dx / d * out), 0, (int) (site.z() + dz / d * out));
        } else from = p.blockPosition().offset(6, 0, 0); // the tests' made-up town has no wall
        from = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, from);
        float yaw = (float) Math.toDegrees(Math.atan2(-(n.at().getX() - from.getX()), n.at().getZ() - from.getZ()));
        Tribesperson leader = Caravans.escort(level, from, Identifier.fromNamespaceAndPath(MODID, "foraging"), yaw);
        if (leader == null) {
            TownNotices.fail(p, t, n);
            return;
        }
        leader.getPersistentData().putString(TownNotices.MARK, p.getUUID() + "/" + t.key());
        t.who = leader.getUUID();
        t.done = (int) Math.hypot(n.at().getX() - from.getX(), n.at().getZ() - from.getZ()) << 1; // the way's length, for half way; bit 0: ambushed
        TownNotices.data(level).setDirty();
        p.sendSystemMessage(Component.translatable("message.mechanical.notice.cart", n.what()));
    }

    // ---- under way ----

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) ON.put(p.getUUID(), p);
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ON.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != net.minecraft.world.level.Level.OVERWORLD || level.getGameTime() % 20 != 7) return;
        TownNotices.Data data = TownNotices.data(level);
        for (ServerPlayer p : List.copyOf(ON.values())) {
            if (p.isRemoved() && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer)) continue;
            for (TownNotices.Taken t : TownNotices.open(p, data)) {
                TownNotices.Notice n = TownNotices.notice(level, t);
                if (n == null || n.task() != Task.ESCORT && n.task() != Task.FIND) continue;
                step(level, p, t, n);
            }
        }
    }

    /** One second of a journey: the cart's next leg, the ambush, the lost one's coming home; given up when lost or late. */
    static void step(ServerLevel level, ServerPlayer p, TownNotices.Taken t, TownNotices.Notice n) {
        long now = level.getGameTime();
        Entity who = t.who == null ? null : level.getEntity(t.who);
        if (who != null && who.isAlive()) SEEN.put(t.key(), now);
        if (now - t.since > DAYS * com.mechanical.Calendar.CLOCK_DAY || n.task() == Task.ESCORT && now - SEEN.getOrDefault(t.key(), now) > LEFT) {
            if (who instanceof Tribesperson leader) Caravans.leaveAllNow(leader);
            else if (who != null) who.discard();
            TownNotices.fail(p, t, n);
            return;
        }
        if (n.task() == Task.ESCORT) {
            if (!(who instanceof Tribesperson leader)) return;
            Tribesperson handler = Caravans.handler(leader);
            BlockPos at = handler.blockPosition();
            double left = Math.hypot(n.at().getX() - at.getX(), n.at().getZ() - at.getZ());
            if (left < THERE) {
                TownNotices.finish(p, t, n, t.town, null);
                Towns.award(p, "town_escort");
                return;
            }
            if ((t.done & 1) == 0 && left < (t.done >> 1) / 2.0) ambush(level, handler, n, t); // half way
            if (Caravans.standing(leader)) {
                double s = Math.min(LEG, left);
                BlockPos to = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        at.offset((int) Math.round((n.at().getX() - at.getX()) / left * s), 0, (int) Math.round((n.at().getZ() - at.getZ()) / left * s)));
                Caravans.onTo(leader, to, now + 6000);
            }
            return;
        }
        // the lost one: set down when the place is near a player, home when inside the town
        if (who == null && t.who == null && level.isPositionEntityTicking(n.at()) && p.blockPosition().closerThan(n.at(), 96)) lose(level, p, t, n);
        else if (who instanceof Mob lost && !lost.getPersistentData().getStringOr(FOUND, "").isEmpty() && home(level, t, lost)) {
            lost.discard();
            TownNotices.finish(p, t, n, t.town, null);
            Towns.award(p, "town_missing");
        }
    }

    /** Half way: wolves by day, the dead by night, a little ahead of the cart and set on its handler. */
    private static void ambush(ServerLevel level, Tribesperson handler, TownNotices.Notice n, TownNotices.Taken t) {
        t.done |= 1;
        TownNotices.data(level).setDirty();
        boolean night = level.isDarkOutside();
        Vec3 ahead = new Vec3(n.at().getX() - handler.getX(), 0, n.at().getZ() - handler.getZ()).normalize().scale(14);
        for (int i = 0; i < 3; i++) {
            Mob m = (night ? net.minecraft.world.entity.EntityTypes.ZOMBIE : com.mechanical.wildlife.Wildlife.GREY_WOLF.get()).create(level, EntitySpawnReason.EVENT);
            if (m == null) continue;
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(handler.position().add(ahead).add(i * 2 - 2, 0, i - 1)));
            m.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            m.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.EVENT, null);
            level.addFreshEntity(m);
            m.setTarget(handler);
        }
    }

    /** The lost one, waiting out there: one of the town by look, its notice's mark on it. */
    private static void lose(ServerLevel level, ServerPlayer p, TownNotices.Taken t, TownNotices.Notice n) {
        TownResident r = TownResident.TYPE.get().create(level, EntitySpawnReason.EVENT);
        if (r == null) return;
        BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, n.at());
        r.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
        int look = TownResidents.LOOKS.getOrDefault(n.poster(), 0);
        r.getEntityData().set(com.mechanical.capital.CapitalWorker.VARIANT, look | (level.getRandom().nextBoolean() ? 1 << 8 : 0) | level.getRandom().nextInt(5) << 9);
        r.setCustomName(Component.literal(n.what()));
        r.addTag(LOST);
        r.getPersistentData().putString(TownNotices.MARK, p.getUUID() + "/" + t.key());
        r.setPersistenceRequired();
        level.addFreshEntity(r);
        t.who = r.getUUID();
        TownNotices.data(level).setDirty();
    }

    /** Back home: inside the town's land, or near where the town keeps its notices (the tests' made-up town). */
    private static boolean home(ServerLevel level, TownNotices.Taken t, Entity e) {
        TownSites.Site s = TownLands.at(level, e.blockPosition());
        if (s != null) return s.seed() == t.town;
        BlockPos h = HOMES.get(t.town);
        return h != null && e.blockPosition().closerThan(h, 12);
    }

    /** Where each town's journeys end (set as its notices are taken): its home, for towns with no land (the tests). */
    static final Map<Long, BlockPos> HOMES = new HashMap<>();

    /** The cart's leader or the lost one died: the job is given up at once. */
    static void died(ServerLevel level, String player, TownNotices.Taken t, TownNotices.Notice n) {
        ServerPlayer p = ON.get(UUID.fromString(player));
        if (p != null) TownNotices.fail(p, t, n);
    }

    static boolean lost(TownResident r) {
        return r.entityTags().contains(LOST);
    }

    /** The lost one, each tick: waits where found until the player whose notice it is talks to them; then keeps up with them. */
    static boolean lostStep(ServerLevel level, TownResident r) {
        if (!lost(r)) return false;
        String by = r.getPersistentData().getStringOr(FOUND, "");
        ServerPlayer p = by.isEmpty() ? null : ON.get(UUID.fromString(by));
        if (p == null || p.level() != level) {
            r.getNavigation().stop();
            return true;
        }
        double d = r.distanceTo(p);
        if (d > 24) {
            r.teleportTo(p.getX(), p.getY(), p.getZ());
            r.getNavigation().stop();
        } else if (d > 3) {
            if (r.getNavigation().isDone() || r.tickCount % 20 == 0) r.getNavigation().moveTo(p, 1.0);
        } else r.getNavigation().stop();
        r.getLookControl().setLookAt(p);
        return true;
    }

    /** Talked to: the player whose notice it is is followed home; anyone else is asked to tell the town. */
    static InteractionResult found(ServerPlayer p, TownResident r) {
        String mark = r.getPersistentData().getStringOr(TownNotices.MARK, "");
        boolean mine = mark.startsWith(p.getUUID() + "/");
        if (mine && r.getPersistentData().getStringOr(FOUND, "").isEmpty()) {
            r.getPersistentData().putString(FOUND, p.getUUID().toString());
            ON.put(p.getUUID(), p);
        }
        com.mechanical.people.TribeDialog.open(p, r, Component.translatable(mine ? "talk.mechanical.notice.found" : "talk.mechanical.notice.lost"), 0);
        return InteractionResult.SUCCESS;
    }
}
