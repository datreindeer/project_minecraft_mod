package com.mechanical.worldgen;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import javax.imageio.ImageIO;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;

/**
 * Dev only, BiomeMap's caves mode (flag line 5 {@code caves}): where the landmark caves (scripts/gen_cave_landmarks.py)
 * fall for one seed, straight from their density functions (no chunks generated). Writes {@code <prefix>_seed<seed>_caves.png}
 * (top view, {@link #BLOCKS} blocks per pixel: halls blue, chasms red, shafts yellow), a cross-section of the real
 * final_density through the largest hall of each kind ({@code _caves_<kind>_side.png}, 1 block per pixel, air black) and
 * {@code _caves.txt}: how many of each there are per 1000 x 1000 blocks, their sizes and where the biggest are.
 */
final class CaveMap {
    static final int BLOCKS = 8;
    private static final String[] KINDS = {"hall", "chasm", "shaft"};
    private static final int[] COLOURS = {0x3070ff, 0xff3030, 0xffd020};

    static void render(MinecraftServer server, long seed, int side, File out, String prefix) throws Exception {
        var access = server.registryAccess();
        var settings = access.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        RandomState rs = RandomState.create(access.lookupOrThrow(Registries.NOISE), seed, settings.value());
        var dfs = access.lookupOrThrow(Registries.DENSITY_FUNCTION);
        DensityFunction[] fn = new DensityFunction[KINDS.length];
        for (int k = 0; k < KINDS.length; k++)
            fn[k] = dfs.getOrThrow(ResourceKey.create(Registries.DENSITY_FUNCTION, Identifier.parse("mechanical:caves/" + KINDS[k]))).value();
        DensityFunction full = settings.value().noiseRouter().finalDensity();
        int px = side / BLOCKS, min = -side / 2;
        byte[] map = new byte[px * px]; // bit k: kind k carves air somewhere in the column
        int[] lowest = new int[px * px];
        IntStream.range(0, px).parallel().forEach(z -> {
            for (int x = 0; x < px; x++) {
                int bx = min + x * BLOCKS, bz = min + z * BLOCKS;
                for (int k = 0; k < KINDS.length; k++)
                    for (int y = -56; y <= 40; y += 8)
                        if (rs.sampleBlockValueUncached(fn[k], bx, y, bz) < 0) {
                            map[x + z * px] |= (byte) (1 << k);
                            break;
                        }
            }
        });
        BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < map.length; i++) {
            int c = 0x202020;
            for (int k = 0; k < KINDS.length; k++) if ((map[i] & 1 << k) != 0) c = COLOURS[k];
            img.setRGB(i % px, i / px, c);
        }
        ImageIO.write(img, "png", new File(out, prefix + "_seed" + seed + "_caves.png"));
        List<String> lines = new ArrayList<>();
        double km2 = (double) side * side / 1e6;
        lines.add("seed " + seed + ", " + side + " x " + side + " blocks round 0,0, " + BLOCKS + " blocks per pixel");
        for (int k = 0; k < KINDS.length; k++) {
            // connected blobs (4-neighbour flood fill)
            int[] label = new int[map.length];
            List<int[]> blobs = new ArrayList<>(); // area, sumx, sumz
            int[] stack = new int[map.length];
            for (int i = 0; i < map.length; i++) {
                if ((map[i] & 1 << k) == 0 || label[i] != 0) continue;
                int[] b = new int[3];
                int sp = 0;
                stack[sp++] = i;
                label[i] = blobs.size() + 1;
                while (sp > 0) {
                    int j = stack[--sp], x = j % px, z = j / px;
                    b[0]++;
                    b[1] += x;
                    b[2] += z;
                    for (int[] o : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        int nx = x + o[0], nz = z + o[1];
                        if (nx < 0 || nz < 0 || nx >= px || nz >= px) continue;
                        int n = nx + nz * px;
                        if ((map[n] & 1 << k) != 0 && label[n] == 0) {
                            label[n] = blobs.size() + 1;
                            stack[sp++] = n;
                        }
                    }
                }
                blobs.add(b);
            }
            blobs.sort((a, b) -> b[0] - a[0]);
            long area = blobs.stream().mapToLong(b -> b[0]).sum() * BLOCKS * BLOCKS;
            lines.add(String.format("%s: %d (%.2f per km2), %.3f %% of the area, largest %s", KINDS[k], blobs.size(), blobs.size() / km2,
                    100.0 * area / ((double) side * side), blobs.isEmpty() ? "-" : blobs.get(0)[0] * BLOCKS * BLOCKS + " m2"));
            for (int i = 0; i < Math.min(8, blobs.size()); i++) {
                int[] b = blobs.get(i);
                int cx = min + b[1] / b[0] * BLOCKS, cz = min + b[2] / b[0] * BLOCKS;
                lines.add(String.format("  %d m2 at %d %d (nearest to 0,0 first below)", b[0] * BLOCKS * BLOCKS, cx, cz));
            }
            blobs.sort((a, b) -> Long.compare(dist(a, px, min), dist(b, px, min)));
            for (int i = 0; i < Math.min(6, blobs.size()); i++) {
                int[] b = blobs.get(i);
                lines.add(String.format("  near: %d m2 at %d %d", b[0] * BLOCKS * BLOCKS, min + b[1] / b[0] * BLOCKS, min + b[2] / b[0] * BLOCKS));
            }
            if (blobs.isEmpty()) continue;
            // the real terrain (final_density, air black, rock grey, this kind's carve tinted) along x through the nearest big one
            int[] b = blobs.stream().filter(q -> q[0] * BLOCKS * BLOCKS >= 600).findFirst().orElse(blobs.get(0));
            int cx = min + b[1] / b[0] * BLOCKS, cz = min + b[2] / b[0] * BLOCKS, w = 160, h = 160;
            BufferedImage s = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            final int kk = k;
            IntStream.range(0, w).parallel().forEach(x -> {
                for (int y = 0; y < h; y++) {
                    int wy = 95 - y, wx = cx - w / 2 + x;
                    boolean air = rs.sampleBlockValueUncached(full, wx, wy, cz) < 0;
                    boolean mine = rs.sampleBlockValueUncached(fn[kk], wx, wy, cz) < 0;
                    s.setRGB(x, y, air ? (mine ? COLOURS[kk] & 0x7f7f7f : 0x000000) : (wy == 63 ? 0x4060ff : 0x808080));
                }
            });
            ImageIO.write(s, "png", new File(out, prefix + "_seed" + seed + "_caves_" + KINDS[k] + "_side.png"));
            // and from above at one block per pixel, at the kind's typical height: real air black, this kind's carve tinted
            int ty = k == 0 ? -20 : k == 1 ? 10 : -10, tw = 192;
            BufferedImage t = new BufferedImage(tw, tw, BufferedImage.TYPE_INT_RGB);
            IntStream.range(0, tw).parallel().forEach(x -> {
                for (int z = 0; z < tw; z++) {
                    int wx = cx - tw / 2 + x, wz = cz - tw / 2 + z;
                    boolean air = rs.sampleBlockValueUncached(full, wx, ty, wz) < 0;
                    boolean mine = rs.sampleBlockValueUncached(fn[kk], wx, ty, wz) < 0;
                    t.setRGB(x, z, air ? (mine ? COLOURS[kk] & 0x7f7f7f : 0x000000) : 0x808080);
                }
            });
            ImageIO.write(t, "png", new File(out, prefix + "_seed" + seed + "_caves_" + KINDS[k] + "_top.png"));
            lines.add("  side view at z " + cz + ", x " + (cx - w / 2) + ".." + (cx + w / 2) + ", y 95 at the top");
        }
        Files.write(new File(out, prefix + "_seed" + seed + "_caves.txt").toPath(), lines);
    }

    private static long dist(int[] b, int px, int min) {
        long x = min + (long) b[1] / b[0] * BLOCKS, z = min + (long) b[2] / b[0] * BLOCKS;
        return x * x + z * z;
    }

    private CaveMap() {}
}
