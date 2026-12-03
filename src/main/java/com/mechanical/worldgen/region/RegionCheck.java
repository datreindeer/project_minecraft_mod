package com.mechanical.worldgen.region;

import java.io.File;
import java.nio.file.Files;
import java.util.List;

import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * Dev only: with {@code regioncheck.flag} in the game directory, generates real chunks along a line through the spawn
 * and logs the ground height against the region engine's, the biome there and the world spawn, then stops the server
 * if the flag's first line is {@code exit}. Proves the router wiring (docs/region-engine-plan.md phase 1).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class RegionCheck {
    private RegionCheck() {}

    /** The engine seed of a world seed: what {@link RegionDensity#compileSampler} gets from the compile context. */
    public static long engineSeed(long worldSeed) {
        return new XoroshiroRandomSource(worldSeed).forkPositional().fromHashOf(Mechanical.MODID + ":region").nextLong();
    }

    @SubscribeEvent
    static void onStarted(ServerStartedEvent event) {
        File flag = new File("regioncheck.flag");
        if (!flag.exists()) return;
        boolean exit = false;
        try {
            List<String> lines = Files.readAllLines(flag.toPath());
            exit = !lines.isEmpty() && lines.get(0).trim().equals("exit");
            ServerLevel level = event.getServer().overworld();
            RegionEngine engine = RegionEngine.of(engineSeed(level.getSeed()));
            BlockPos spawn = level.getRespawnData().pos();
            Mechanical.LOGGER.info("regioncheck: world seed {}, engine seed {}, spawn {} biome {}", level.getSeed(), engine.seed,
                    spawn, level.getBiome(spawn).unwrapKey().map(k -> k.identifier().toString()).orElse("?"));
            double sumDiff = 0;
            int n = 0;
            for (int x = -6000; x <= 6000; x += 750) {
                for (int z : new int[] {0, 2047, 2049}) {
                    level.getChunk(x >> 4, z >> 4, ChunkStatus.FULL, true);
                    int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                    float want = engine.get(RegionEngine.Field.HEIGHT, x, z);
                    String biome = level.getBiome(new BlockPos(x, Math.max(ground, 63), z)).unwrapKey()
                            .map(k -> k.identifier().getPath()).orElse("?");
                    Mechanical.LOGGER.info("regioncheck: {} {} ground {} engine {} biome {}", x, z, ground, String.format("%.1f", want), biome);
                    sumDiff += Math.abs(ground - want);
                    n++;
                }
            }
            Mechanical.LOGGER.info("regioncheck: mean |ground - engine| {} over {} columns", String.format("%.2f", sumDiff / n), n);
        } catch (Exception e) {
            Mechanical.LOGGER.error("regioncheck failed", e);
        }
        if (exit) event.getServer().halt(false);
    }
}
