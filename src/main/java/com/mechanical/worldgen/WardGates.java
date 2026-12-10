package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Where the roads go through The Old Ward (docs/warded-wood-plan.md §3): every road of the {@link RoadNetwork} is cut
 * against the {@link WardLine}. A main road gets a ruined gatehouse, a trail a gap broken through the wall. All from the
 * seed: the crossings of a road are worked out once and kept (per road id).
 */
final class WardGates {
    /**
     * A crossing: where the road's middle meets the line, its arc length on the line, the road's way (unit), its sample,
     * the road's half width there, its walking height (top of the road's surface block + 1) and whether it is on a bridge
     * there (a river at the wall: no gatehouse, the wall ends at the banks).
     */
    record Gate(double x, double z, double s, boolean main, double dx, double dz, long road, int sample, double half, int y,
            boolean bridged) {}

    /** Gates nearer each other than this are one (two roads sharing a way, a trail joining a road at the wall). */
    static final int MERGE = 24;
    /** How far round a box gates are gathered, so every chunk near a gate agrees on which gates there are. */
    static final int REACH = 96;

    private static final Map<Long, Map<Long, List<Gate>>> CROSSINGS = new ConcurrentHashMap<>();

    /** The crossings of one road with the line. */
    static List<Gate> crossings(WardLine line, RoadNetwork.Road r) {
        Map<Long, List<Gate>> bySeed = CROSSINGS.computeIfAbsent(line.seed, k -> {
            if (CROSSINGS.size() > 8) CROSSINGS.clear(); // shortcut: only test seeds pile up
            return new ConcurrentHashMap<>();
        });
        if (bySeed.size() > 50_000) bySeed.clear();
        return bySeed.computeIfAbsent(r.id(), k -> cut(line, r));
    }

    private static List<Gate> cut(WardLine line, RoadNetwork.Road r) {
        List<Gate> out = new ArrayList<>();
        // the road's box must reach the ring's band
        double near = Math.max(Math.abs(r.box().minX()), Math.abs(r.box().maxX())) + Math.max(Math.abs(r.box().minZ()), Math.abs(r.box().maxZ()));
        if (near < WardLine.MIN - 10) return out;
        boolean was = false;
        for (int i = 0; i < r.size(); i++) {
            boolean in = line.inside(r.x()[i], r.z()[i]);
            if (i > 0 && in != was) {
                double da = line.distance(r.x()[i - 1], r.z()[i - 1]), db = line.distance(r.x()[i], r.z()[i]);
                double t = da == db ? 0.5 : Math.clamp(da / (da - db), 0, 1);
                double x = r.x()[i - 1] + t * (r.x()[i] - r.x()[i - 1]), z = r.z()[i - 1] + t * (r.z()[i] - r.z()[i - 1]);
                // the road's way over a few samples either side, not one step's
                int a = Math.max(0, i - 6), b = Math.min(r.size() - 1, i + 5);
                double dx = r.x()[b] - r.x()[a], dz = r.z()[b] - r.z()[a], l = Math.max(1e-6, Math.hypot(dx, dz));
                double[] at = new double[4];
                line.nearest(x, z, at);
                out.add(new Gate(x, z, at[0], r.main(), dx / l, dz / l, r.id(), i, Trails.halfWidth(r, i), (int) Math.ceil(r.h()[i] / 2.0),
                        r.onBridge()[i] || r.onBridge()[i - 1]));
            }
            was = in;
        }
        return out;
    }

    /** The gates within reach of a box (blocks), merged: of gates closer than MERGE the main road's (then the lowest road id) stays. */
    static List<Gate> near(RoadNetwork net, WardLine line, int x0, int z0, int x1, int z1) {
        BoundingBox wide = new BoundingBox(x0 - REACH - MERGE, -64, z0 - REACH - MERGE, x1 + REACH + MERGE, 320, z1 + REACH + MERGE);
        List<Gate> all = new ArrayList<>();
        for (RoadNetwork.Road r : net.near(wide).roads())
            for (Gate g : crossings(line, r))
                if (g.x() >= wide.minX() && g.x() <= wide.maxX() && g.z() >= wide.minZ() && g.z() <= wide.maxZ()) all.add(g);
        List<Gate> kept = merge(all);
        kept.removeIf(g -> g.x() < x0 - REACH || g.x() > x1 + REACH || g.z() < z0 - REACH || g.z() > z1 + REACH);
        return kept;
    }

    static List<Gate> merge(List<Gate> all) {
        all.sort(Comparator.comparing((Gate g) -> !g.main()).thenComparingLong(Gate::road).thenComparingInt(Gate::sample));
        List<Gate> kept = new ArrayList<>();
        for (Gate g : all)
            if (kept.stream().noneMatch(k -> Math.hypot(k.x() - g.x(), k.z() - g.z()) < MERGE)) kept.add(g);
        return kept;
    }

    /** Every gate round the whole ring (the map tool and tests): the roads near points every 400 blocks along the line. */
    static List<Gate> all(RoadNetwork net, WardLine line) {
        Map<Long, RoadNetwork.Road> roads = new LinkedHashMap<>();
        for (double s = 0; s < line.length(); s += 400) {
            double[] p = line.point(s);
            int x = (int) p[0], z = (int) p[1];
            for (RoadNetwork.Road r : net.near(new BoundingBox(x - 256, -64, z - 256, x + 256, 320, z + 256)).roads()) roads.put(r.id(), r);
        }
        List<Gate> all = new ArrayList<>();
        for (RoadNetwork.Road r : roads.values()) all.addAll(crossings(line, r));
        return merge(all);
    }

    private WardGates() {}
}
