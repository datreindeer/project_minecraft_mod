package com.mechanical.village;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import com.mechanical.BloodMoon;
import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalWorker;
import com.mechanical.capital.GateWinchBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * The town lands by night (docs/town-lands-plan.md, phase 8): no monster spawns on a land (inside a town's wall, or on a
 * village's ground), but they walk in at an open gate, fly or climb in, and under a Blood Moon gather at a town's shut gates and
 * batter them down ({@link GateWinchBlockEntity#batter}; hung anew at dawn). The watch has its gates wound up as it passes; the
 * residents of a town flee home from a foe (the watch fights it), a village's (it has no watch) take it on with their tools.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class TownNight {
    private static final Set<EntitySpawnReason> STOPPED = EnumSet.of(EntitySpawnReason.NATURAL, EntitySpawnReason.CHUNK_GENERATION,
            EntitySpawnReason.PATROL, EntitySpawnReason.EVENT, EntitySpawnReason.REINFORCEMENT, EntitySpawnReason.JOCKEY,
            EntitySpawnReason.SPAWNER, EntitySpawnReason.TRIAL_SPAWNER);
    /** How far a resident sees a foe; how close it strikes. */
    private static final double SEES = 10, REACH = 2.3;

    private TownNight() {}

    public static void init() {
        TownWatch.init();
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(TownWatch.TYPE.get(), TownGuard.createAttributes().build());
    }

    // ---- no monsters spawn on the land ----

    /** A monster that would be kept off a land: spawned by the world (not an egg, a command or a summoning). */
    static boolean stopped(Mob mob) {
        return (mob instanceof Enemy || mob.getType().getCategory() == MobCategory.MONSTER) && STOPPED.contains(mob.getSpawnType());
    }

    /** Whether this fresh entity is a monster spawning on a land ({@code land}: whether a place lies on one). */
    static boolean keepsOut(Mob mob, Predicate<BlockPos> land) {
        return stopped(mob) && land.test(mob.blockPosition());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || !(event.getEntity() instanceof Mob mob)
                || !stopped(mob)) return;
        if (keepsOut(mob, p -> TownLands.at(level, p) != null)) event.setCanceled(true);
    }

    // ---- gates ----

    /** The windlass of the gate nearest {@code at} whose passage middle lies within reach, or null. */
    static @Nullable GateWinchBlockEntity winch(ServerLevel level, BlockPos at, double reach) {
        GateWinchBlockEntity best = null;
        double bd = reach * reach;
        int r = (int) Math.ceil(reach / 16) + 1;
        for (int cx = (at.getX() >> 4) - r; cx <= (at.getX() >> 4) + r; cx++)
            for (int cz = (at.getZ() >> 4) - r; cz <= (at.getZ() >> 4) + r; cz++) {
                if (!level.hasChunk(cx, cz)) continue;
                for (BlockEntity be : level.getChunk(cx, cz).getBlockEntities().values())
                    if (be instanceof GateWinchBlockEntity w && w.width() > 0) {
                        double d = w.middle().distSqr(at);
                        if (d < bd) {
                            bd = d;
                            best = w;
                        }
                    }
            }
        return best;
    }

    /** One of the watch at a shut gate on his way: the gatekeeper winds it up for him. */
    static void passGate(ServerLevel level, Mob watchman) {
        GateWinchBlockEntity w = winch(level, watchman.blockPosition(), 7);
        if (w != null) w.letThrough(level.getGameTime() + 100);
    }

    /** The watch's cots are no beds, but a watchman lies on his till his watch. */
    @SubscribeEvent
    static void onSleep(CanContinueSleepingEvent event) {
        if (event.getEntity() instanceof TownWatch w && w.person != null) event.setContinueSleeping(true);
    }

    @SubscribeEvent
    static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 3 || !BloodMoon.isActive(level)) return;
        for (ServerPlayer p : level.players()) {
            if (TownLands.site(level, p.getBlockX(), p.getBlockZ(), 96) == null) continue;
            List<GateWinchBlockEntity> gates = new ArrayList<>();
            int px = p.getBlockX() >> 4, pz = p.getBlockZ() >> 4;
            for (int cx = px - 5; cx <= px + 5; cx++)
                for (int cz = pz - 5; cz <= pz + 5; cz++)
                    if (level.hasChunk(cx, cz))
                        for (BlockEntity be : level.getChunk(cx, cz).getBlockEntities().values())
                            if (be instanceof GateWinchBlockEntity w && w.width() > 0 && w.shut()) gates.add(w);
            for (GateWinchBlockEntity w : gates) besiege(level, w);
        }
    }

    /** A Blood Moon night at a shut gate: monsters near by make for it, and each one at the grille strikes it once a second. */
    static void besiege(ServerLevel level, GateWinchBlockEntity w) {
        BlockPos m = w.middle();
        for (Monster mob : level.getEntitiesOfClass(Monster.class, new AABB(m).inflate(40, 12, 40), Mob::isAlive)) {
            if (w.off(mob.position()) < 2.0 && Math.abs(mob.getY() - m.getY()) < 3) {
                mob.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
                if (w.batter(1)) {
                    for (ServerPlayer p : level.getPlayers(p -> p.blockPosition().closerThan(m, 64))) Towns.award(p, "town_gate_broken");
                    return;
                }
            } else if (mob.getTarget() == null && mob.getNavigation().isDone()) mob.getNavigation().moveTo(m.getX() + 0.5, m.getY(), m.getZ() + 0.5, 1.0);
        }
    }

    // ---- the residents and a foe ----

    /** Who flees until when, and the foe each one has; whether a town has a watch (by its key). */
    private static final Map<TownResident, Long> FLEES = new WeakHashMap<>();
    private static final Map<Long, Boolean> WATCHED = new ConcurrentHashMap<>();

    private static boolean hasWatch(TownResidents.Town town) {
        return WATCHED.computeIfAbsent(town.key(), k -> town.people().stream().anyMatch(p -> TownWatch.JOBS.contains(p.job())));
    }

    /** The nearest foe of people near the resident, or null. */
    private static @Nullable Mob foe(TownResident r, ServerLevel level) {
        return level.getEntitiesOfClass(Mob.class, r.getBoundingBox().inflate(SEES, 4, SEES), m -> m.isAlive() && TownAlarm.isFoe(m) && r.hasLineOfSight(m))
                .stream().min(java.util.Comparator.comparingDouble(r::distanceToSqr)).orElse(null);
    }

    /**
     * Whether a resident runs home from a foe: one it sees near by, or one of its town's alarm ({@link TownAlarm#threatens});
     * for 20 s after the last. A village's fighters stand instead.
     */
    static boolean flees(TownResident r, ServerLevel level) {
        if (r.town == null || !hasWatch(r.town) && armed(r)) return false;
        long now = level.getGameTime();
        if ((r.tickCount + r.getId()) % 10 == 0 && (TownAlarm.threatens(r) || foe(r, level) != null)) FLEES.put(r, now + 400);
        Long until = FLEES.get(r);
        return until != null && now < until;
    }

    /** Two of three of a village's grown folk stand and fight; the rest, and the children, run home. */
    private static boolean armed(TownResident r) {
        return r.person != null && r.person.slot() % 3 != 0 && !r.person.job().equals("child") && !r.isBaby();
    }

    /** A village's resident with a foe near: goes for it with its tools; true while it fights. */
    static boolean fight(TownResident r, ServerLevel level) {
        if (r.town == null || hasWatch(r.town) || !armed(r) || r.isSleeping()) return false;
        Mob foe = r.getTarget() instanceof Mob m && m.isAlive() && r.distanceToSqr(m) < 24 * 24 ? m : null;
        if (foe == null && (r.tickCount + r.getId()) % 10 == 0) foe = foe(r, level);
        if (foe == null) {
            if (r.getTarget() != null) {
                r.setTarget(null);
                r.resume(level); // back to where it was going
            }
            return false;
        }
        r.setTarget(foe);
        r.getLookControl().setLookAt(foe, 30, 30);
        if (r.getEntityData().get(CapitalWorker.MODE) != 1) r.getEntityData().set(CapitalWorker.MODE, 1); // its tools out
        if (r.distanceToSqr(foe) > REACH * REACH) {
            if (r.getNavigation().isDone() || r.tickCount % 10 == 0) r.getNavigation().moveTo(foe, 1.15);
        } else {
            r.getNavigation().stop();
            if (r.tickCount % 20 == 0) {
                r.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
                r.doHurtTarget(level, foe);
            }
        }
        return true;
    }
}
