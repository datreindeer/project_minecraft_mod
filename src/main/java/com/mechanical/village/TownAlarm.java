package com.mechanical.village;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.mechanical.Mechanical;
import com.mechanical.people.MonstersHuntPeople;
import com.mechanical.people.Tribe;
import com.mechanical.people.Tribesperson;
import com.mechanical.people.Wizard;
import com.mechanical.wildlife.GiantDeer;
import com.mechanical.wildlife.Predator;
import com.mechanical.wildlife.WildAnimal;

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
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Defending people: whatever hurts one of them is set on by the guards and Wizards near by. In a town that also raises the
 * alarm: the bell rings and reserve guards turn out, who leave again when it is over.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class TownAlarm {
    /** Ticks an alarm holds (and its reserves stay); how many turn out; how far a cry for help carries. */
    static final int LASTS = 3600, RESERVES = 4, HEARD = 48;
    private static final int PEAL = 160, STROKE = 20;

    private record Alarm(long at, BlockPos bell) {}

    private static final Map<UUID, Alarm> ALARMS = new HashMap<>();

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

    static void rally(ServerLevel level, BlockPos at, Mob foe) {
        for (Mob m : level.getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(at).inflate(HEARD, 16, HEARD),
                m -> m instanceof TownGuard || m instanceof Wizard)) {
            if (m.getTarget() != null && m.getTarget().isAlive()) continue;
            m.setTarget(foe);
        }
    }

    /** Raises the alarm of {@code town} at {@code at}, unless it already sounds. */
    static boolean raise(ServerLevel level, UUID town, BlockPos at, Mob foe) {
        long now = level.getGameTime();
        Alarm old = ALARMS.get(town);
        if (old != null && now >= old.at && now - old.at < LASTS) return false;
        BlockPos bell = level.getPoiManager().findClosest(t -> t.is(PoiTypes.MEETING), at, 128, PoiManager.Occupancy.ANY).orElse(at);
        ALARMS.put(town, new Alarm(now, bell.immutable()));
        ring(level, bell);
        for (int i = 0; i < (TownLands.at(level, at) != null ? 0 : RESERVES); i++) { // a town land has its own watch, no reserves
            boolean bow = i % 2 == 1;
            SpawnUtil.trySpawnMob(TownFolk.GUARD.get(), EntitySpawnReason.EVENT, level, at, 20, 12, 6, SpawnUtil.Strategy.ON_TOP_OF_COLLIDER, false)
                    .ifPresent(g -> {
                        g.setup(at, bow);
                        g.reserve(now + LASTS);
                    });
        }
        rally(level, at, foe);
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
        rally(level, victim.blockPosition(), foe);
        if (victim instanceof Tribesperson) return;
        Tribe town = Towns.tribeAt(level, victim.blockPosition());
        if (town != null) raise(level, town.id, victim.blockPosition(), foe);
    }

    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
        for (Alarm a : ALARMS.values()) {
            long since = level.getGameTime() - a.at;
            if (since > 0 && since < PEAL && since % STROKE == 0 && level.isLoaded(a.bell)) ring(level, a.bell);
        }
    }

    private TownAlarm() {}
}
