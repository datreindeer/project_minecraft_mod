package com.mechanical.worldgen;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import com.mechanical.Mechanical;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

/**
 * Dev only (BiomeMap mode {@code structures}): for every random-spread structure set, how many of its candidate chunks in
 * a side x side square round 0,0 land in a biome the structure allows (the first check vanilla makes). Says how biome
 * size changes structure density (docs/region-engine-plan.md phase 5); later checks (flat ground, the mod's own rules)
 * are not counted.
 */
final class StructureCount {
    private StructureCount() {}

    static void count(MinecraftServer server, long seed, int side, File out, String prefix) throws Exception {
        var access = server.registryAccess();
        var source = MultiNoiseBiomeSource.createFromPreset(access.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                .getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
        NoiseGeneratorSettings settings = access.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD).value();
        Climate.Sampler sampler = RandomState.create(access.lookupOrThrow(Registries.NOISE), seed, settings).createClimateSampler(SamplerContext.EMPTY_UNCACHED);
        Map<String, int[]> counts = new TreeMap<>();
        int half = side / 2;
        // all candidates first, then sorted by 2048-block region so the region engine's cache is not thrashed
        List<long[]> cands = new ArrayList<>(); // set index, x, z
        List<StructureSet> sets = new ArrayList<>();
        List<int[]> byIndex = new ArrayList<>();
        for (var e : access.lookupOrThrow(Registries.STRUCTURE_SET).listElements().toList()) {
            StructureSet set = e.value();
            // spacing 1 (mineshafts, buried treasure) would be millions of points and says nothing about biome size
            if (!(set.placement() instanceof RandomSpreadStructurePlacement p) || p.spacing() < 2) continue;
            int[] n = new int[2];
            counts.put(e.key().identifier().toString(), n);
            byIndex.add(n);
            sets.add(set);
            int span = p.spacing() * 16, g0 = Math.floorDiv(-half, span), g1 = Math.floorDiv(half, span);
            for (int gz = g0; gz <= g1; gz++)
                for (int gx = g0; gx <= g1; gx++) {
                    ChunkPos cp = p.getPotentialStructureChunk(seed, gx * p.spacing(), gz * p.spacing());
                    int bx = cp.getMiddleBlockX(), bz = cp.getMiddleBlockZ();
                    if (Math.abs(bx) <= half && Math.abs(bz) <= half) cands.add(new long[] {sets.size() - 1, bx, bz});
                }
        }
        cands.sort((a, b) -> a[1] >> 11 != b[1] >> 11 ? Long.compare(a[1] >> 11, b[1] >> 11) : Long.compare(a[2] >> 11, b[2] >> 11));
        for (long[] c : cands) {
            int[] n = byIndex.get((int) c[0]);
            n[0]++;
            int bx = (int) c[1], bz = (int) c[2];
            Holder<Biome> b = SurfaceGrid.around(source, sampler, bx >> 2, bz >> 2, 0).get(bx >> 2, bz >> 2);
            for (StructureSet.StructureSelectionEntry s : sets.get((int) c[0]).structures())
                if (s.structure().value().biomes().contains(b)) {
                    n[1]++;
                    break;
                }
        }
        Mechanical.LOGGER.info("structurecount: {} sets, {} candidates ({})", sets.size(), cands.size(), seed);
        // shore biomes on a 64-block grid, region by region: how much beach the coast gets
        Map<String, int[]> shore = new TreeMap<>();
        int samples = 0;
        for (int rx = -half; rx < half; rx += 2048)
            for (int rz = -half; rz < half; rz += 2048)
                for (int x = rx; x < Math.min(half, rx + 2048); x += 64)
                    for (int z = rz; z < Math.min(half, rz + 2048); z += 64) {
                        samples++;
                        String n = BiomeMap.name(SurfaceGrid.around(source, sampler, x >> 2, z >> 2, 0).get(x >> 2, z >> 2));
                        if (n.contains("beach") || n.contains("shore") || n.equals("river")) shore.computeIfAbsent(n, k -> new int[1])[0]++;
                    }
        for (var e : shore.entrySet()) counts.put("biome " + e.getKey(), new int[] {samples, e.getValue()[0]});
        List<String> lines = new ArrayList<>();
        lines.add("seed " + seed + ", " + side + " x " + side + " blocks: set candidates in-biome share");
        counts.forEach((k, c) -> lines.add(String.format(Locale.ROOT, "%-50s %6d %6d %5.1f%%", k, c[0], c[1], c[0] == 0 ? 0 : 100.0 * c[1] / c[0])));
        File f = new File(out, prefix + "_structures_" + seed + ".txt");
        Files.write(f.toPath(), lines);
        Mechanical.LOGGER.info("structurecount: wrote {}", f);
    }
}
