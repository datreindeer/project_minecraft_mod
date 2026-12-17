package com.mechanical.worldgen;

import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * Quick test worlds while the town lands are built (docs/town-lands-plan.md): with the environment variable
 * MECHANICAL_BAREWORLD set, a world has no Capital, none of the main quest's land and no search for a spawn point (it is at
 * 8, 8), and roads only within {@link #ROADS} blocks of 0,0: planning one needs the finished land for thousands of blocks round. For throwaway worlds only: a world made without it would get other land in its new chunks.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class BareWorld {
    public static final boolean ON = System.getenv("MECHANICAL_BAREWORLD") != null;
    /** Where the Capital is said to stand: so far off that nothing ever comes near it, and no search for its site is made. */
    public static final int NOWHERE = 25_000_000;

    /** How far out it has roads: the variable's value where that is over 1. */
    private static final int ROADS = ON && System.getenv("MECHANICAL_BAREWORLD").matches("\\d{2,7}") ? Integer.parseInt(System.getenv("MECHANICAL_BAREWORLD")) : 1536;

    private BareWorld() {}

    /** Whether x, z is past where a bare world has roads. */
    static boolean beyondRoads(int x, int z) {
        return ON && Math.max(Math.abs(x), Math.abs(z)) > ROADS;
    }

    @SubscribeEvent
    static void onCreateSpawn(LevelEvent.CreateSpawnPosition event) {
        if (!ON || !(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        int y = level.getChunk(0, 0).getHeight(Heightmap.Types.MOTION_BLOCKING, 8, 8) + 1;
        event.getSettings().setSpawn(LevelData.RespawnData.of(Level.OVERWORLD, new BlockPos(8, y, 8), 0.0F, 0.0F));
        event.setCanceled(true);
        Mechanical.LOGGER.info("Bare test world: no Capital, no main quest, spawn at 8 {} 8", y);
    }
}
