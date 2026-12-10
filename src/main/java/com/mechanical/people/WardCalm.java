package com.mechanical.people;

import com.mechanical.BloodMoon;
import com.mechanical.Mechanical;
import com.mechanical.worldgen.SpawnGround;
import com.mechanical.worldgen.WardLine;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;

/**
 * Fewer monsters inside The Old Ward (docs/warded-wood-plan.md §6): a little of the wall's strength lingers in the
 * ground. Of the hostile mobs that would spawn naturally on the surface inside the line, {@link #CENTRE} are stopped deep
 * in the wood, falling evenly to {@link #WALL} at the wall (they leak in at the gaps). Spawners, the Blood Moon, quests,
 * structures, the Rift and everything under ground (below sea level - 10) are left alone.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class WardCalm {
    static final double CENTRE = 0.70, WALL = 0.30;
    /** How far inside the wall the calm is whole. */
    static final double DEEP = 400;

    /** The share of spawns stopped at a signed distance to the wall (negative inside). */
    public static double share(double distance) {
        if (distance >= 0) return 0;
        return WALL + (CENTRE - WALL) * Math.min(1, -distance / DEEP);
    }

    /** Whether a natural surface spawn at x,y,z is stopped (sea: the level's sea level). */
    public static boolean stops(WardLine line, double x, double y, double z, int sea, RandomSource random) {
        if (y < sea - 10) return false;
        double share = share(line.distance(x, z));
        return share > 0 && random.nextDouble() < share;
    }

    @SubscribeEvent
    static void onSpawn(FinalizeSpawnEvent event) {
        EntitySpawnReason why = event.getSpawnType();
        if (why != EntitySpawnReason.NATURAL && why != EntitySpawnReason.CHUNK_GENERATION) return;
        if (!(event.getLevel().getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        if (!SpawnGround.hostile(event.getEntity()) || BloodMoon.isActive(level)) return;
        WardLine line = WardLine.ready(level);
        if (line != null && stops(line, event.getX(), event.getY(), event.getZ(), level.getSeaLevel(), level.getRandom())) event.setSpawnCancelled(true);
    }

    private WardCalm() {}
}
