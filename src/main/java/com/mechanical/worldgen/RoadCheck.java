package com.mechanical.worldgen;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * Dev only: checks the roads as they were really built. With a file {@code roadcheck.flag} in a dedicated server's
 * directory (line 1: output file; then one {@code x z radius} square per line) the chunks of every road through each
 * square are generated, and the blocks themselves are walked along each road's middle: no step of more than half a
 * block, no water in the way, two blocks of headroom, and across the road at least {@link #MAIN_WIDTH} columns
 * ({@link #TRAIL_WIDTH} on a trail) on the same level. The report counts the failures and names the first of each kind,
 * with every road that claims that column and the height it planned there. Then the server stops.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class RoadCheck {
    static final int MAIN_WIDTH = 3, TRAIL_WIDTH = 2;

    @SubscribeEvent
    static void onStarted(ServerStartedEvent event) {
        File flag = new File("roadcheck.flag");
        if (!flag.exists()) return;
        try {
            List<String> in = Files.readAllLines(flag.toPath());
            ServerLevel level = event.getServer().overworld();
            RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
            List<String> report = new ArrayList<>();
            for (String line : in.subList(1, in.size())) {
                if (line.isBlank()) continue;
                String[] s = line.trim().split("\\s+");
                square(level, net, Integer.parseInt(s[0]), Integer.parseInt(s[1]), Integer.parseInt(s[2]), report);
                Files.write(new File(in.get(0).trim()).toPath(), report);
            }
            for (String l : report) Mechanical.LOGGER.info("roadcheck: {}", l);
        } catch (Exception e) {
            Mechanical.LOGGER.error("roadcheck failed", e);
        }
        event.getServer().halt(false);
    }

    private static void square(ServerLevel level, RoadNetwork net, int cx, int cz, int radius, List<String> report) {
        BoundingBox box = new BoundingBox(cx - radius, -64, cz - radius, cx + radius, 320, cz + radius);
        List<RoadNetwork.Road> roads = net.near(box).roads();
        Map<String, Integer> counts = new TreeMap<>();
        Map<String, List<String>> examples = new LinkedHashMap<>();
        int checked = 0;
        for (RoadNetwork.Road r : roads) {
            double before = Double.NaN;
            int bx = 0, bz = 0;
            for (int k = 0; k < r.size(); k++) {
                int x = (int) Math.floor(r.x()[k]), z = (int) Math.floor(r.z()[k]);
                if (x < box.minX() || x > box.maxX() || z < box.minZ() || z > box.maxZ()) {
                    before = Double.NaN;
                    continue;
                }
                checked++;
                double planned = r.h()[k] / 2.0;
                String kind = (r.main() ? "road " : "trail ") + (r.onBridge()[k] ? "on bridge " : Trails.fromTown(r, k) < 24 ? "at gate " : "");
                Stand mid = stand(level, x, z, planned);
                if (mid == null || mid.y < planned - 0.6) {
                    fail(counts, examples, kind + "hole: no floor at the planned height", level, roads, x, z, r, k);
                    before = Double.NaN;
                    continue;
                }
                if (mid.water) fail(counts, examples, kind + "water in the way", level, roads, x, z, r, k);
                if (!mid.headroom) fail(counts, examples, kind + "blocked overhead", level, roads, x, z, r, k);
                if (mid.y > planned + 0.6) fail(counts, examples, kind + "standing block above the plan", level, roads, x, z, r, k);
                // a step between two columns that meet at a corner is walked through one of the two beside them
                if (!Double.isNaN(before) && Math.abs(mid.y - before) > 0.6 && !(x != bx && z != bz && (via(level, bx, z, before, mid.y) || via(level, x, bz, before, mid.y))))
                    fail(counts, examples, kind + "step over half a block", level, roads, x, z, r, k);
                before = mid.y;
                bx = x;
                bz = z;
                // a causeway: the land lies far under the road on both sides (it should have been a bridge, or lower)
                if (!r.onBridge()[k]) {
                    int a0 = Math.max(0, k - 3), b0 = Math.min(r.size() - 1, k + 3);
                    double ux = r.x()[b0] - r.x()[a0], uz = r.z()[b0] - r.z()[a0], ul = Math.max(1e-6, Math.hypot(ux, uz)), off = Trails.halfWidth(r, k) + 3;
                    int low = 0;
                    for (int sign : new int[] {-1, 1}) {
                        int ox = (int) Math.floor(r.x()[k] - uz / ul * off * sign), oz = (int) Math.floor(r.z()[k] + ux / ul * off * sign);
                        level.getChunk(ox >> 4, oz >> 4);
                        if (level.getHeight(Heightmap.Types.OCEAN_FLOOR, ox, oz) < mid.y - FLYING) low++;
                    }
                    if (low == 2) fail(counts, examples, kind + "flying: the land is over " + FLYING + " below it on both sides", level, roads, x, z, r, k);
                }
                // across: how many columns next to each other, the middle among them, lie within half a block of it
                int a = Math.max(0, k - 3), b = Math.min(r.size() - 1, k + 3);
                double tx = r.x()[b] - r.x()[a], tz = r.z()[b] - r.z()[a], len = Math.max(1e-6, Math.hypot(tx, tz));
                int width = 1;
                for (int sign : new int[] {-1, 1})
                    for (int o = 1; o <= 2; o++) {
                        int ox = (int) Math.floor(r.x()[k] - tz / len * o * sign), oz = (int) Math.floor(r.z()[k] + tx / len * o * sign);
                        Stand side = stand(level, ox, oz, mid.y);
                        if (side != null && side.y > mid.y + 0.6) side = null;
                        if (side == null || side.water || !side.headroom || Math.abs(side.y - mid.y) > 0.6) break;
                        width++;
                    }
                if (width < (r.main() ? MAIN_WIDTH : TRAIL_WIDTH)) fail(counts, examples, kind + "too narrow", level, roads, x, z, r, k);
            }
        }
        int failures = counts.values().stream().mapToInt(Integer::intValue).sum();
        report.add("square " + cx + " " + cz + " r" + radius + ": " + roads.size() + " roads, " + checked + " samples checked, " + failures + " failures");
        counts.forEach((name, n) -> {
            report.add("  " + name + ": " + n);
            examples.get(name).forEach(e -> report.add("    " + e));
        });
    }

    /** A road standing this far over the land on both sides is reported as flying. */
    static final int FLYING = 5;

    /** Whether column x,z is a step between the heights a and b: within half a block of each. */
    private static boolean via(ServerLevel level, int x, int z, double a, double b) {
        Stand s = stand(level, x, z, Math.max(a, b));
        return s != null && !s.water && s.headroom && Math.abs(s.y - a) <= 0.6 && Math.abs(s.y - b) <= 0.6;
    }

    private record Stand(double y, boolean water, boolean headroom) {}

    /**
     * Where one would stand in column x,z for a road planned at height {@code near}: the highest floor that is not more
     * than 0.6 above it, looking down 8 blocks; the highest floor of all if none is that low (a standing block).
     */
    private static Stand stand(ServerLevel level, int x, int z, double near) {
        level.getChunk(x >> 4, z >> 4);
        Stand tall = null;
        for (int y = (int) Math.floor(near) + 3; y > near - 8; y--) {
            BlockPos p = new BlockPos(x, y, z);
            BlockState s = level.getBlockState(p);
            if (s.getFluidState().is(FluidTags.WATER)) {
                if (y + 1 <= near + 0.6) return new Stand(y + 1, true, true);
                continue;
            }
            VoxelShape shape = s.getCollisionShape(level, p);
            if (shape.isEmpty()) continue;
            double top = y + shape.max(net.minecraft.core.Direction.Axis.Y);
            if (top > near + 0.6) {
                if (tall == null) tall = new Stand(top, false, true);
                continue;
            }
            return new Stand(top, false, clear(level, x, z, top));
        }
        return tall;
    }

    private static boolean clear(ServerLevel level, int x, int z, double floor) {
        for (int y = (int) Math.floor(floor + 0.01); y < floor + 1.8; y++) {
            BlockPos p = new BlockPos(x, y, z);
            VoxelShape shape = level.getBlockState(p).getCollisionShape(level, p);
            if (!shape.isEmpty() && y + shape.max(net.minecraft.core.Direction.Axis.Y) > floor + 0.1) return false;
        }
        return true;
    }

    private static void fail(Map<String, Integer> counts, Map<String, List<String>> examples, String name, ServerLevel level,
            List<RoadNetwork.Road> roads, int x, int z, RoadNetwork.Road r, int k) {
        name = name + "";
        counts.merge(name, 1, Integer::sum);
        List<String> list = examples.computeIfAbsent(name, n -> new ArrayList<>());
        if (list.size() >= 5) return;
        StringBuilder claims = new StringBuilder();
        for (RoadNetwork.Road o : roads) {
            double best = 9;
            int at = -1;
            for (int i = 0; i < o.size(); i++) {
                double d = Math.hypot(o.x()[i] - x - 0.5, o.z()[i] - z - 0.5);
                if (d < best) {
                    best = d;
                    at = i;
                }
            }
            if (at >= 0 && best <= 5) claims.append(String.format(" [%d%s d%.1f y%.1f]", Math.floorMod(o.id(), 1000L), o.main() ? "" : " trail", best, o.h()[at] / 2.0));
        }
        StringBuilder column = new StringBuilder();
        int top = (int) (r.h()[k] / 2) + 2;
        for (int y = top; y > top - 5; y--) {
            String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(x, y, z)).getBlock()).getPath();
            column.append(' ').append(y).append('=').append(id);
        }
        StringBuilder deep = new StringBuilder();
        String last = "";
        int from = top;
        for (int y = top + 10; y >= Math.max(level.getMinY(), top - 90); y--) {
            String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(x, y, z)).getBlock()).getPath();
            if (!id.equals(last)) {
                if (!last.isEmpty()) deep.append(' ').append(from).append("..").append(y + 1).append('=').append(last);
                last = id;
                from = y;
            }
        }
        deep.append(' ').append(from).append("..").append(Math.max(level.getMinY(), top - 90)).append('=').append(last);
        list.add(String.format("at %d %d (road %d sample %d/%d, planned y %.1f) roads near:%s | blocks:%s | whole column:%s", x, z, Math.floorMod(r.id(), 1000L), k,
                r.size(), r.h()[k] / 2.0, claims, column, deep));
    }

    private RoadCheck() {}
}
