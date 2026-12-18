package com.mechanical.village;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.mechanical.Mechanical;
import com.mechanical.worldgen.region.TownSites;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * Dev only: with the environment variable MECHANICAL_TOWNTRIAL set the server generates the whole town land nearest 0, 0 as
 * players would, checks that every home's door and bed can be walked to from each gate and that nothing hangs over a hole,
 * writes its visible blocks to preview_world.json (scripts/build_preview.py) and quits.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class TownLandTrial {
    private TownLandTrial() {}

    @SubscribeEvent
    static void onStarted(ServerStartedEvent event) throws Exception {
        if (System.getenv("MECHANICAL_TOWNTRIAL") == null) return;
        ServerLevel level = event.getServer().overworld();
        TownSites.Site site = null;
        String want = System.getenv("MECHANICAL_TOWNTRIAL"); // "small", "large" or "village": the nearest of that size; "desert": the nearest desert town; else the nearest town
        var sites = com.mechanical.worldgen.region.RegionEngine.of(com.mechanical.worldgen.region.RegionCheck.engineSeed(level.getSeed())).towns();
        for (int far = 2000; site == null && far < 40000; far += 2000) {
            int f = far;
            site = (want.equals("village") ? sites.villages(-f, -f, f, f) : sites.within(-f, -f, f, f)).stream()
                    .filter(s -> !want.equals("small") || s.size() == TownSites.SMALL).filter(s -> !want.equals("large") || s.size() == TownSites.LARGE)
                    .filter(s -> !want.equals("desert") || s.style() == Medieval.Style.DESERT)
                    .min(java.util.Comparator.comparingDouble(s -> s.distance(0, 0))).orElse(null);
        }
        TownLand t = TownLands.plan(level, site);
        long t0 = System.nanoTime();
        int c0 = (t.cx - t.R - 64) >> 4, c1 = (t.cx + t.R + 64) >> 4, d0 = (t.cz - t.R - 64) >> 4, d1 = (t.cz + t.R + 64) >> 4, n = 0;
        for (int x = c0; x <= c1; x++) for (int z = d0; z <= d1; z++, n++) level.getChunk(x, z);
        double ms = (System.nanoTime() - t0) / 1e6;
        Mechanical.LOGGER.info("Town trial: {} chunks round {} {} in {} s, {} ms a chunk", n, t.cx, t.cz, Math.round(ms / 1000), Math.round(ms / n));

        List<BlockPos> gates = new ArrayList<>();
        for (int[] g : t.gates()) { // just outside each gate
            int x = g[0] - t.cx - g[2] * 24, z = g[1] - t.cz - g[3] * 24;
            gates.add(new BlockPos(t.cx + x, t.ground(x, z), t.cz + z));
        }
        LongOpenHashSet seen = walk(level, t, gates.getFirst());
        for (BlockPos g : gates) Mechanical.LOGGER.info("Town trial: gate {} {}", g.toShortString(), near(seen, g, 2) ? "joined" : "CUT OFF");
        for (int[] g : t.gates()) profile(level, g);
        int doors = 0, beds = 0, lost = 0;
        for (TownLand.Building b : t.buildings) {
            BlockPos door = new BlockPos(t.cx + b.doorX, b.floor, t.cz + b.doorZ);
            boolean in = near(seen, door, 1);
            doors++;
            if (!in) lost++;
            for (var home : t.drawn(b).plan().homes.values()) for (BlockPos bed : home.beds()) {
                beds++;
                if (!near(seen, bed, 1)) {
                    in = false;
                    lost++;
                }
            }
            if (!in) Mechanical.LOGGER.warn("Town trial: {} at {} cannot be walked to, or a bed in it", b.name, door.toShortString());
        }
        Mechanical.LOGGER.info("Town trial: {} buildings, {} beds, {} out of reach, {} spots walked", doors, beds, lost, seen.size());
        export(level, t);
        Runtime.getRuntime().halt(0);
    }

    /**
     * The walking height along a gate's road, from 50 inside its end (the land's road's port) to 35 past it, and the biggest
     * step between neighbours: the town's road and the land's must meet without one.
     */
    private static void profile(ServerLevel level, int[] g) {
        StringBuilder s = new StringBuilder();
        double last = Double.NaN, worst = 0;
        int at = 0;
        for (int k = -50; k <= 35; k++) {
            int x = g[0] + g[2] * k, z = g[1] + g[3] * k, y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            double h = y + top(level, new BlockPos(x, y, z));
            if (!Double.isNaN(last) && Math.abs(h - last) > worst) {
                worst = Math.abs(h - last);
                at = k;
            }
            last = h;
            s.append(k).append(":").append(h).append(level.getBlockState(new BlockPos(x, y, z)).is(com.mechanical.EarthBlocks.TRODDEN_EARTH.get()) ? "t" : "").append(" ");
        }
        Mechanical.LOGGER.info("Town trial: road at port {} {} out {} {}: worst step {} at {}; {}", g[0], g[1], g[2], g[3], worst, at, s);
    }

    private static boolean near(LongOpenHashSet seen, BlockPos p, int r) {
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-r, -2, -r), p.offset(r, 2, r))) if (seen.contains(q.asLong())) return true;
        return false;
    }

    private static double top(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (s.getBlock() instanceof DoorBlock || s.getBlock() instanceof FenceGateBlock || s.getBlock() instanceof TrapDoorBlock) return 0;
        var shape = s.getCollisionShape(level, p);
        return shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
    }

    /** The height someone stands at in cell p, NaN where nobody can. */
    private static double floor(ServerLevel level, BlockPos p) {
        double here = top(level, p);
        if (here > 0.6 || top(level, p.above()) > 0 || level.getBlockState(p).liquid()) return Double.NaN;
        if (here > 0) return p.getY() + here;
        double below = top(level, p.below());
        return below > 0.6 && below <= 1 ? p.getY() - 1 + below : Double.NaN;
    }

    /** Every cell a resident can walk to from {@code from}: a block up, three down. */
    private static LongOpenHashSet walk(ServerLevel level, TownLand t, BlockPos from) {
        LongOpenHashSet seen = new LongOpenHashSet();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        for (int dy = -3; dy <= 3 && open.isEmpty(); dy++) if (!Double.isNaN(floor(level, from.above(dy)))) open.add(from.above(dy));
        open.forEach(p -> seen.add(p.asLong()));
        while (!open.isEmpty()) {
            BlockPos a = open.poll();
            double f = floor(level, a);
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = 1; dy >= -3; dy--) {
                    BlockPos b = a.relative(d).above(dy);
                    if (Math.abs(b.getX() - t.cx) > 385 || Math.abs(b.getZ() - t.cz) > 385 || seen.contains(b.asLong())) continue;
                    double g = floor(level, b);
                    if (Double.isNaN(g) || g - f > 1.05 || g - f > 0.6 && top(level, a.above(2)) > 0) continue;
                    boolean clear = true;
                    for (int y = b.getY() + 2; y <= a.getY() + 1; y++) clear &= top(level, b.atY(y)) == 0;
                    if (clear) {
                        seen.add(b.asLong());
                        open.add(b);
                    }
                }
        }
        return seen;
    }

    /** Every block of the land that can be seen from some side, from just under the ground up. */
    private static void export(ServerLevel level, TownLand t) throws Exception {
        Map<BlockPos, BlockState> out = new LinkedHashMap<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = t.cx - t.R - 48; x <= t.cx + t.R + 48; x++)
            for (int z = t.cz - t.R - 48; z <= t.cz + t.R + 48; z++) {
                int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                int low = top;
                for (Direction d : Direction.Plane.HORIZONTAL) low = Math.min(low, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, x + d.getStepX(), z + d.getStepZ()) - 1);
                int lx = x - t.cx, lz = z - t.cz;
                if (t.holds(lx, lz) && t.half(lx, lz) != Short.MIN_VALUE) low = Math.min(low, t.ground(lx, lz) - 4);
                for (int y = top; y >= low - 1; y--) {
                    BlockState s = level.getBlockState(p.set(x, y, z));
                    if (s.isAir()) continue;
                    boolean shown = !s.canOcclude();
                    for (Direction d : Direction.values()) if (!shown) shown = !level.getBlockState(p.set(x, y, z).move(d)).canOcclude();
                    if (shown) out.put(new BlockPos(x, y, z), s);
                }
            }
        TownPreview.write(Path.of("preview_world.json"), out);
        Mechanical.LOGGER.info("Town trial: {} blocks written", out.size());
    }
}
