package com.mechanical.capital;

import java.util.EnumSet;
import java.util.Set;

import com.mechanical.Mechanical;
import com.mechanical.worldgen.CapitalSite;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * No monster spawns inside the Capital's walls, at any height (the sewers, catacombs and Thieves' Market too): natural
 * spawns, phantoms, patrols, sieges, reinforcements, spawners and the mod's own night spawns (NightDangers' darkness
 * monsters, blood moon and hordes). One guard at the join: Mob#finalizeSpawn records the reason even where code calls it
 * directly, past NeoForge's spawn events. Monsters that walk in, spawn eggs, /summon and summoned or triggered ones stay.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class CapitalNoMonsters {
    private static final Set<EntitySpawnReason> STOPPED = EnumSet.of(EntitySpawnReason.NATURAL, EntitySpawnReason.CHUNK_GENERATION,
            EntitySpawnReason.PATROL, EntitySpawnReason.EVENT, EntitySpawnReason.REINFORCEMENT, EntitySpawnReason.JOCKEY,
            EntitySpawnReason.SPAWNER, EntitySpawnReason.TRIAL_SPAWNER);
    /** How far past the plan's wall line the guard reaches: the curtain and its towers (radius up to 7) stand on it. */
    static final int WALL_FOOT = 8;

    private CapitalNoMonsters() {}

    /** Whether x, z, given from the Capital's middle, lies inside its walls (or on them). */
    public static boolean insideWalls(int dx, int dz) {
        return Math.hypot(dx, dz) < CapitalPlan.PLAN.radiusAt(Math.atan2(dz, dx)) + WALL_FOOT;
    }

    /** Whether this fresh entity is a monster spawning inside the walls of a Capital whose middle is centre. */
    static boolean keepsOut(Entity entity, BlockPos centre) {
        return entity instanceof Mob mob && (mob instanceof Enemy || mob.getType().getCategory() == MobCategory.MONSTER)
                && STOPPED.contains(mob.getSpawnType()) && insideWalls(mob.getBlockX() - centre.getX(), mob.getBlockZ() - centre.getZ());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Mob mob)
                || !STOPPED.contains(mob.getSpawnType())) return;
        BlockPos centre = CapitalSite.centre(level); // null off the overworld
        if (centre != null && keepsOut(mob, centre)) event.setCanceled(true);
    }
}
