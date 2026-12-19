package com.mechanical.village;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import com.mechanical.Mechanical;
import com.mechanical.people.MonstersHuntPeople;
import com.mechanical.people.Tribe;
import com.mechanical.people.Tribesperson;
import com.mechanical.people.Wizard;
import com.mechanical.wildlife.GiantDeer;
import com.mechanical.wildlife.Predator;
import com.mechanical.wildlife.WildAnimal;
import com.mechanical.worldgen.region.TownSites;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.SpawnUtil;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Defending people: whatever hurts one of them is set on by the guards and Wizards near by. In a town that also raises the
 * alarm: the bell rings and reserve guards turn out, who leave again when it is over. A town land watches itself as well
 * ({@link #watch}): any foe on its land or close outside it sounds the alarm for the whole town, without anyone hurt first.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class TownAlarm {
    /** Ticks an alarm holds (and its reserves stay); how many turn out; how far a cry for help carries. */
    static final int LASTS = 3600, RESERVES = 4, HEARD = 48;
    private static final int PEAL = 160, STROKE = 20;

    /**
     * How far a call for help reaches; how many free men it draws to a foe besides all those within {@link #HEARD}; ticks a town
     * land's alarm holds after its last foe was seen; how near a foe sends a resident in.
     */
    static final int CALLS = 96, HELP = 6, CLEAR = 600, SCARES = 64;

    private record Alarm(long at, BlockPos bell) {}

    private static final Map<UUID, Alarm> ALARMS = new HashMap<>();

    /** A town land's alarm: its foes now, when one was last seen, the reserves out and how many it turned out. */
    static final class Watch {
        List<Mob> foes = List.of();
        long seen = Long.MIN_VALUE / 2;
        int mustered;
        final List<TownWatch> reserves = new ArrayList<>();
    }

    private static final Map<Long, Watch> WATCHES = new ConcurrentHashMap<>();
    /** For the tests: towns watched over a box of their own, besides the lands near players. */
    static final Map<TownResidents.Town, AABB> TESTED = new ConcurrentHashMap<>();

    static boolean people(LivingEntity e) {
        return e instanceof AbstractVillager || e instanceof TownResident || e instanceof TownGuard || e instanceof TownMayor || e instanceof TownWorker
                || e instanceof Wizard || e instanceof Tribesperson;
    }

    /**
     * What guards and Wizards attack on sight: monsters and bosses of any class, wild predators that are awake, and anything
     * going for people (a wild animal going for a player too).
     */
    public static boolean isFoe(LivingEntity e) {
        if (e instanceof Player || people(e)) return false;
        if (e instanceof Mob m && m.getTarget() != null && people(m.getTarget())) return true;
        if (e instanceof WildAnimal a && (a.isBaby() || a instanceof GiantDeer d && d.isBroken())) return false;
        if (e instanceof WildAnimal a && a.getTarget() instanceof Player) return true;
        if (e instanceof Predator p && !p.isDozing() && !p.isTamed()) return true;
        return MonstersHuntPeople.hostile(e);
    }

    /**
     * A call for help at {@code at}: every free guard and Wizard within {@link #HEARD}, and the nearest free guards farther off till
     * {@link #HELP} are on the foe. A gate keeps a man ({@link TownGuard#mayLeave}); a town land's watch answers only its own
     * town's calls ({@code town}, null for anyone else's).
     */
    static void rally(ServerLevel level, BlockPos at, Mob foe, TownResidents.@org.jspecify.annotations.Nullable Town town) {
        List<Mob> near = level.getEntitiesOfClass(Mob.class, new AABB(at).inflate(CALLS, 24, CALLS), m -> (m instanceof TownGuard || m instanceof Wizard) && m.isAlive()
                && !(m instanceof TownWatch w && w.home != null && w.home != town));
        near.sort(Comparator.comparingDouble(m -> m.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(at))));
        int on = 0;
        for (Mob m : near) {
            boolean close = m.blockPosition().closerThan(at, HEARD);
            if (m.getTarget() == foe) on++;
            else if ((close || on < HELP && m instanceof TownGuard) && !(m.getTarget() != null && m.getTarget().isAlive())
                    && !(m instanceof TownGuard g && !g.mayLeave(at))) {
                m.setTarget(foe);
                on++;
            }
        }
    }

    /** Whether a town land's alarm holds. */
    static boolean alarmed(ServerLevel level, long town) {
        Watch w = WATCHES.get(town);
        return w != null && level.getGameTime() - w.seen < CLEAR;
    }

    /** Whether one of its town's foes is near enough to send this resident in. */
    static boolean threatens(TownResident r) {
        Watch w = r.town == null ? null : WATCHES.get(r.town.key());
        if (w != null) for (Mob m : w.foes) if (m.isAlive() && m.distanceToSqr(r) < SCARES * SCARES) return true;
        return false;
    }

    /**
     * Once a second over a town land: the foes in {@code area} that {@code on} counts (on the land or close outside it). Any at all
     * and the town is under alarm: the bell rings, the watch is called to each foe, the barracks turns out reserves, and the
     * residents near a foe go in ({@link TownNight#flees}).
     */
    static void watch(ServerLevel level, TownResidents.Town town, AABB area, Predicate<Mob> on) {
        Watch w = WATCHES.computeIfAbsent(town.key(), k -> new Watch());
        w.foes = level.getEntitiesOfClass(Mob.class, area, m -> m.isAlive() && isFoe(m) && on.test(m));
        if (w.foes.isEmpty()) return;
        long now = level.getGameTime();
        Mob first = w.foes.getFirst();
        if (now - w.seen >= CLEAR) { // a fresh alarm: the bell, and reserves may turn out again
            w.mustered = 0;
            BlockPos bell = bell(level, first.blockPosition());
            ALARMS.put(new UUID(town.key(), 0), new Alarm(now, bell));
            ring(level, bell);
            for (ServerPlayer p : level.getPlayers(p -> p.blockPosition().closerThan(first.blockPosition(), 80))) Towns.award(p, "town_alarm");
        }
        w.seen = now;
        for (Mob foe : w.foes.subList(0, Math.min(4, w.foes.size()))) rally(level, foe.blockPosition(), foe, town);
        muster(level, town, w, first, now);
    }

    /** Reserves out of the barracks or watch house nearest the foe, up to a few more than a small town's for a large one; never more out at once. */
    private static void muster(ServerLevel level, TownResidents.Town town, Watch w, Mob foe, long now) {
        w.reserves.removeIf(r -> r.isRemoved() || !r.isAlive());
        for (TownWatch r : w.reserves) r.reserve(now + CLEAR);
        List<BlockPos> doors = town.people().stream().filter(p -> TownWatch.JOBS.contains(p.job())).map(p -> p.homeDoor() != null ? p.homeDoor() : p.bed()).toList();
        if (doors.isEmpty()) return; // a village has no watch
        int cap = town.people().size() >= 200 ? 8 : 5;
        BlockPos door = doors.stream().min(Comparator.comparingDouble(d -> d.distSqr(foe.blockPosition()))).orElseThrow();
        for (int i = 0; i < 2 && w.reserves.size() < cap && w.mustered < cap && level.isPositionEntityTicking(door); i++) {
            TownWatch r = TownWatch.reserve(level, town, door, w.mustered % 2 == 1, now + CLEAR);
            if (r == null) return;
            w.mustered++;
            w.reserves.add(r);
            r.setTarget(foe);
        }
    }

    /** The reserves a town's alarm has out now. */
    static List<TownWatch> reserves(long town) {
        Watch w = WATCHES.get(town);
        return w == null ? List.of() : w.reserves.stream().filter(r -> !r.isRemoved() && r.isAlive()).toList();
    }

    /** Whether a foe is on a town's land, or within 16 blocks outside it. */
    private static boolean on(ServerLevel level, TownSites.Site s, Mob m) {
        if (s.equals(TownLands.at(level, m.blockPosition()))) return true;
        double dx = s.x() - m.getX(), dz = s.z() - m.getZ(), d = Math.hypot(dx, dz);
        return d > 16 && s.equals(TownLands.at(level, BlockPos.containing(m.getX() + dx / d * 16, m.getY(), m.getZ() + dz / d * 16)));
    }

    private static BlockPos bell(ServerLevel level, BlockPos at) {
        return level.getPoiManager().findClosest(t -> t.is(PoiTypes.MEETING), at, 128, PoiManager.Occupancy.ANY).orElse(at).immutable();
    }

    /** Raises the alarm of {@code town} at {@code at}, unless it already sounds. */
    static boolean raise(ServerLevel level, UUID town, BlockPos at, Mob foe) {
        long now = level.getGameTime();
        Alarm old = ALARMS.get(town);
        if (old != null && now >= old.at && now - old.at < LASTS) return false;
        BlockPos bell = bell(level, at);
        ALARMS.put(town, new Alarm(now, bell));
        ring(level, bell);
        for (int i = 0; i < (TownLands.at(level, at) != null ? 0 : RESERVES); i++) { // a town land has its own watch, no reserves
            boolean bow = i % 2 == 1;
            SpawnUtil.trySpawnMob(TownFolk.GUARD.get(), EntitySpawnReason.EVENT, level, at, 20, 12, 6, SpawnUtil.Strategy.ON_TOP_OF_COLLIDER, false)
                    .ifPresent(g -> {
                        g.setup(at, bow);
                        g.reserve(now + LASTS);
                    });
        }
        rally(level, at, foe, null);
        for (ServerPlayer p : level.getPlayers(p -> p.blockPosition().closerThan(at, 80))) Towns.award(p, "town_alarm");
        return true;
    }

    private static void ring(ServerLevel level, BlockPos pos) {
        if (level.getBlockState(pos).getBlock() instanceof BellBlock bell) bell.attemptToRing(level, pos, null);
        level.playSound(null, pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 5.0F, 1.0F); // heard across the town
    }

    @SubscribeEvent
    static void onHurt(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel level) || !people(victim) || !(event.getSource().getEntity() instanceof Mob foe) || people(foe)) return;
        rally(level, victim.blockPosition(), foe, victim instanceof TownResident r ? r.town : victim instanceof TownWatch w ? w.home : null);
        if (victim instanceof Tribesperson) return;
        Tribe town = Towns.tribeAt(level, victim.blockPosition());
        if (town != null) raise(level, town.id, victim.blockPosition(), foe);
    }

    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
        if (level.getGameTime() % 20 == 11) {
            Map<Long, TownSites.Site> lands = new HashMap<>(TownResidents.ALWAYS);
            for (ServerPlayer p : level.players()) {
                TownSites.Site s = TownLands.site(level, p.getBlockX(), p.getBlockZ(), 96);
                if (s != null) lands.put(s.seed(), s);
            }
            for (TownSites.Site s : lands.values()) {
                TownResidents.Town town = TownResidents.town(level, s);
                if (town == null) continue;
                int r = s.reach();
                watch(level, town, new AABB(s.x() - r, level.getMinY(), s.z() - r, s.x() + r, level.getMaxY(), s.z() + r), m -> on(level, s, m));
            }
            TESTED.forEach((town, box) -> watch(level, town, box, m -> true));
        }
        for (Alarm a : ALARMS.values()) {
            long since = level.getGameTime() - a.at;
            if (since > 0 && since < PEAL && since % STROKE == 0 && level.isLoaded(a.bell)) ring(level, a.bell);
        }
    }

    @SubscribeEvent
    static void onStop(ServerStoppingEvent event) {
        WATCHES.clear();
        ALARMS.clear();
    }

    private TownAlarm() {}
}
