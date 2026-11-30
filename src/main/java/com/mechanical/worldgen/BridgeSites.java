package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Dev only (TerrainShots lines {@code cmd bridgefind cx cz radius} and {@code cmd bridge TYPE X|Z x0 z0 length}): finds
 * places in the generator's terrain where each kind of {@link StoneBridge} fits, and builds one on real ground. The road
 * planner will choose crossings itself.
 */
public final class BridgeSites {
    /** The deck height at the middle of the bridge placed last: camera heights "=D+5" count from it. */
    public static int lastDeck;

    private record Site(String text, double score, int x, int z) {}

    public static List<String> find(ServerLevel level, int cx, int cz, int radius) {
        var gen = level.getChunkSource().getGenerator();
        var rs = level.getChunkSource().randomState();
        List<Site> stream = new ArrayList<>(), river = new ArrayList<>(), viaduct = new ArrayList<>(), gate = new ArrayList<>(),
                dry = new ArrayList<>();
        int step = 4, n = radius * 2 / step, sea = level.getSeaLevel() - 1;
        for (Direction.Axis axis : new Direction.Axis[] {Direction.Axis.X, Direction.Axis.Z}) {
            boolean ax = axis == Direction.Axis.X;
            for (int line = -radius; line <= radius; line += 48) {
                int[] f = new int[n];
                for (int i = 0; i < n; i++) {
                    int a = -radius + i * step, x = ax ? cx + a : cx + line, z = ax ? cz + line : cz + a;
                    f[i] = gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, rs) - 1;
                }
                for (int i = 4; i < n - 20; i++) {
                    int along = -radius + i * step, x = ax ? cx + along : cx + line, z = ax ? cz + line : cz + along;
                    // water crossings: dry at i, wet from i+1, dry again
                    if (f[i] >= sea && f[i + 1] < sea) {
                        int j = i + 1;
                        while (j < n - 6 && f[j] < sea) j++;
                        int width = (j - i - 1) * step;
                        if (width <= 12 && f[i - 1] >= sea && f[j + 1] >= sea && Math.max(f[i - 1], f[j + 1]) <= sea + 4)
                            stream.add(new Site(at(axis, x, z, -step) + " " + (width + 4 * step + 1) + " width " + width,
                                    Math.abs(f[i - 1] - f[j + 1]) * 10 + Math.abs(width - 8), x, z));
                        int a = i - 2, b = j + 2;
                        if (width >= 20 && width <= 40 && f[a] >= sea + 1 && f[b] >= sea + 1 && f[a] <= sea + 10 && f[b] <= sea + 10)
                            river.add(new Site(at(axis, x, z, -2 * step) + " " + ((b - a) * step + 1) + " width " + width + " banks "
                                    + (f[a] - sea) + "/" + (f[b] - sea),
                                    Math.abs(f[a] - f[b]) * 10 + Math.abs(width - 30) + Math.abs(f[a] - sea - 5) * 2, x, z));
                    }
                    // valleys: two rims at about the same height with much lower ground between
                    for (int len = 10; len <= 18 && i + len < n - 2; len++) {
                        int a = f[i], b = f[i + len], rim = Math.min(a, b);
                        if (Math.abs(a - b) > 2 || rim < sea + 6) continue;
                        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, deep = 0;
                        for (int k = i + 1; k < i + len; k++) {
                            low = Math.min(low, f[k]);
                            high = Math.max(high, f[k]);
                            if (f[k] < rim - 8) deep++;
                        }
                        if (high > rim + 1 || deep < len / 2) continue;
                        int depth = rim - low;
                        // the road goes on level beyond both ends
                        int lead = Math.abs(f[i - 2] - a) + Math.abs(f[i + len + 2] - b);
                        double score = Math.abs(a - b) * 10 + lead * 4;
                        String text = at(axis, x, z, 0) + " " + (len * step + 1) + " depth " + depth + (low < sea ? " wet" : " dry");
                        if (depth >= 20 && depth <= 44)
                            (low < sea ? viaduct : dry).add(new Site(text, score + Math.abs(depth - 28) + Math.abs(len - 14) * 2, x, z));
                        if (depth >= 10 && depth <= 19 && len >= 15) gate.add(new Site(text, score + Math.abs(depth - 14) * 2, x, z));
                    }
                }
            }
        }
        List<String> out = new ArrayList<>();
        for (var e : List.of(Map.entry("STREAM", stream), Map.entry("RIVER", river), Map.entry("VIADUCT", viaduct),
                Map.entry("DRYVIADUCT", dry), Map.entry("GATE", gate))) {
            e.getValue().sort(Comparator.comparingDouble(Site::score));
            List<Site> kept = new ArrayList<>();
            boolean water = e.getKey().equals("STREAM") || e.getKey().equals("RIVER");
            for (Site s : e.getValue()) {
                if (kept.stream().anyMatch(k -> Math.hypot(k.x - s.x, k.z - s.z) < 150)) continue;
                if (!open(level, s.text, water)) continue;
                kept.add(s);
                out.add(e.getKey() + " " + s.text + " score " + (int) s.score);
                if (kept.size() == 6) break;
            }
        }
        return out;
    }

    /** Whether the valley or river goes on 16 and 32 blocks to both sides of the middle: a bridge that can be seen. */
    private static boolean open(ServerLevel level, String text, boolean water) {
        var gen = level.getChunkSource().getGenerator();
        var rs = level.getChunkSource().randomState();
        String[] t = text.split(" ");
        boolean ax = t[0].equals("X");
        int x = Integer.parseInt(t[1]), z = Integer.parseInt(t[2]), len = Integer.parseInt(t[3]);
        int end = gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, rs) - 1;
        for (int off : new int[] {-32, -16, 0, 16, 32}) {
            int lowest = Integer.MAX_VALUE;
            boolean wet = false;
            for (int u = len / 4; u <= len * 3 / 4; u += 4) {
                int px = ax ? x + u : x + off, pz = ax ? z + off : z + u;
                int floor = gen.getBaseHeight(px, pz, Heightmap.Types.OCEAN_FLOOR_WG, level, rs) - 1;
                wet |= gen.getBaseHeight(px, pz, Heightmap.Types.WORLD_SURFACE_WG, level, rs) - 1 > floor;
                lowest = Math.min(lowest, floor);
            }
            if (water ? !wet && Math.abs(off) <= 16 : lowest > end - 8) return false;
        }
        return true;
    }

    private static String at(Direction.Axis axis, int x, int z, int along) {
        return axis == Direction.Axis.X ? "X " + (x + along) + " " + z : "Z " + x + " " + (z + along);
    }

    /** Samples the ground along the line, plans the bridge and builds it; returns what was laid out, or why not. */
    public static String place(ServerLevel level, StoneBridge.Type type, Direction.Axis axis, int x0, int z0, int length) {
        boolean ax = axis == Direction.Axis.X;
        for (int u = -24; u <= length + 24; u += 8)
            for (int v = -16; v <= 16; v += 16)
                level.getChunk((ax ? x0 + u : x0 + v) >> 4, (ax ? z0 + v : z0 + u) >> 4);
        fell(level, ax ? x0 - 20 : x0 - 40, ax ? z0 - 40 : z0 - 20, ax ? x0 + length + 20 : x0 + 40, ax ? z0 + 40 : z0 + length + 20);
        int[] s = StoneBridge.sample(level, axis, x0, z0, length);
        int[] floor = java.util.Arrays.copyOf(s, length);
        StringBuilder b = new StringBuilder(type + " " + axis + " " + x0 + " " + z0 + " len " + length + " water " + s[length] + " floor");
        for (int y : floor) b.append(' ').append(y);
        try {
            StoneBridge.Plan plan = StoneBridge.plan(type, axis, x0, z0, floor, s[length], StoneBridge.Palette.STONE);
            StoneBridge.build(level, plan, plan.bounds());
            lastDeck = plan.h()[length / 2] / 2;
            b.append(" | deck");
            for (int h : plan.h()) b.append(' ').append(h / 2.0);
        } catch (IllegalArgumentException e) {
            b.append(" | failed: ").append(e.getMessage());
        }
        return b.toString();
    }

    /** So the camera can see the bridge: takes the trees (and what hangs on them) off the ground round it. */
    private static void fell(ServerLevel level, int x0, int z0, int x1, int z1) {
        var p = new net.minecraft.core.BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                level.getChunk(x >> 4, z >> 4);
                for (int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1; y > 50; y--) {
                    var state = level.getBlockState(p.set(x, y, z));
                    if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(net.minecraft.world.level.block.Blocks.VINE))
                        level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2 | 16);
                }
            }
    }

    private BridgeSites() {}
}
