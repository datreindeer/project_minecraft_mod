package com.mechanical.worldgen.region;

import java.io.File;
import java.nio.file.Files;
import java.util.List;

import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
            checkRivers(level, engine);
        } catch (Exception e) {
            Mechanical.LOGGER.error("regioncheck failed", e);
        }
        if (exit) event.getServer().halt(false);
    }

    /** Generates river chunks and counts water standing open to air: beside dry land it must be none. */
    private static void checkRivers(ServerLevel level, RegionEngine engine) {
        int[] w = new int[2], nw = new int[2];
        int chunks = 0, water = 0, leaks = 0, steps = 0, tallest = 0;
        for (int cz = -96; cz <= 96 && chunks < 60; cz += 3)
            for (int cx = -96; cx <= 96 && chunks < 60; cx += 3) {
                if (!engine.water(cx * 16 + 8, cz * 16 + 8, w) || w[0] <= WorldShape.SEA) continue;
                level.getChunk(cx, cz, ChunkStatus.FULL, true);
                chunks++;
                for (int x = cx * 16; x < cx * 16 + 16; x++)
                    for (int z = cz * 16; z < cz * 16 + 16; z++) {
                        if (!engine.water(x, z, w)) continue;
                        for (int y = w[1] + 1; y <= w[0]; y++) {
                            BlockPos p = new BlockPos(x, y, z);
                            if (!level.getFluidState(p).isSource()) continue;
                            water++;
                            for (Direction d : Direction.Plane.HORIZONTAL) {
                                if (!level.getBlockState(p.relative(d)).isAir()) continue;
                                if (!engine.water(x + d.getStepX(), z + d.getStepZ(), nw)) leaks++;
                                else {
                                    steps++;
                                    tallest = Math.max(tallest, w[0] - nw[0]);
                                }
                            }
                        }
                    }
            }
        Mechanical.LOGGER.info("regioncheck: rivers: {} chunks, {} water blocks, {} open beside dry land, {} open at steps, tallest step {}",
                chunks, water, leaks, steps, tallest);
    }
}
