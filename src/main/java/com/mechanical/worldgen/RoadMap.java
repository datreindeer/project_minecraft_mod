package com.mechanical.worldgen;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import javax.imageio.ImageIO;

import com.mechanical.Mechanical;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Dev only, BiomeMap's road mode (flag line 5 {@code roads}): plans the whole road network of a side x side square for one
 * seed without generating a chunk, draws it over a shaded relief ({@code <prefix>_seed<seed>_roads.png}) and writes
 * connectivity, grade, earthwork and timing numbers to {@code _roads.txt}. Towns count as connected when roads (not
 * jetties across the sea) join them; they are compared per land mass (flood fill of dry ground at 16 blocks).
 */
final class RoadMap {
    private static final int PX = 8;

    static void render(MinecraftServer server, long seed, int side, File out, String prefix) throws Exception {
        List<String> lines = new ArrayList<>();
        int min = -side / 2, hubs = RoadNetwork.HUB;
        // a fresh network first: what one chunk costs with nothing planned yet
        long t = System.nanoTime();
        RoadNetwork cold = RoadNetwork.forSeed(server, seed);
        cold.near(new BoundingBox(0, -64, 0, 15, 320, 15));
        lines.add(String.format("first chunk at 0,0, nothing cached: %d ms, %d main links and %d side roads planned for it", (System.nanoTime() - t) / 1_000_000,
                cold.planned()[0], cold.planned()[1]));
        t = System.nanoTime();
        int chunks = 0;
        for (int cx = 0; cx < 24; cx++)
            for (int cz = 0; cz < 24; cz++, chunks++) cold.near(new BoundingBox(cx * 16, -64, cz * 16, cx * 16 + 15, 320, cz * 16 + 15));
        lines.add(String.format("the next %d chunks (384 x 384): %.2f ms a chunk on average", chunks, (System.nanoTime() - t) / 1e6 / chunks));

        if (prefix.startsWith("travel")) {
            travel(RoadNetwork.forSeed(server, seed), false, lines);
            travel(RoadNetwork.forSeed(server, seed), true, lines);
        }

        RoadNetwork net = RoadNetwork.forSeed(server, seed);
        t = System.nanoTime();
        int lo = Math.floorDiv(min, hubs) - 1, hi = Math.floorDiv(min + side - 1, hubs) + 1;
        List<int[]> links = new ArrayList<>();
        for (int i = lo; i <= hi; i++) for (int j = lo; j <= hi; j++) for (int w = 0; w < RoadNetwork.WAYS.length; w++) links.add(new int[] {i, j, w});
        links.parallelStream().forEach(l -> net.edge(l[0], l[1], l[2]));
        long edgeMs = (System.nanoTime() - t) / 1_000_000;
        t = System.nanoTime();
        List<RoadNetwork.Place> towns = net.places(min, min, min + side - 1, min + side - 1, true);
        List<RoadNetwork.Place> camps = net.places(min, min, min + side - 1, min + side - 1, false);
        towns.parallelStream().forEach(net::spur);
        camps.parallelStream().forEach(net::spur);
        long spurMs = (System.nanoTime() - t) / 1_000_000;

        // ---- who hangs together ----
        Map<Long, Long> parent = new HashMap<>();
        List<RoadNetwork.Road> mains = new ArrayList<>(), spurs = new ArrayList<>();
        Map<RoadNetwork.Road, Long> ownerOf = new IdentityHashMap<>(); // a hub each main road is tied to
        Map<RoadNetwork.Road, String> edgeOf = new IdentityHashMap<>(); // which link of which square a main road is
        int whole = 0, broken = 0, missing = 0;
        for (int[] l : links) {
            RoadNetwork.Link link = net.edge(l[0], l[1], l[2]);
            var a = net.hub(l[0], l[1]);
            var b = net.hub(l[0] + RoadNetwork.WAYS[l[2]][0], l[1] + RoadNetwork.WAYS[l[2]][1]);
            if (a.isEmpty() || b.isEmpty()) continue;
            mains.addAll(link.roads());
            for (var r : link.roads()) edgeOf.put(r, new String[] {"E", "S", "SE", "SW"}[l[2]] + " " + l[0] + "," + l[1]);
            if (link.connected()) {
                whole++;
                union(parent, a.get().id(), b.get().id());
                for (var r : link.roads()) ownerOf.put(r, a.get().id());
            } else {
                var port = link.from();
                for (var r : link.roads())
                    ownerOf.put(r, port != null && r.x()[0] == port.x() + 0.5 && r.z()[0] == port.z() + 0.5 ? a.get().id() : b.get().id());
                if (!link.roads().isEmpty()) broken++;
                else if (l[2] < 2) missing++;
            }
        }
        int spurred = 0, lone = 0, trails = 0;
        for (var town : towns) {
            RoadNetwork.Link s = net.spur(town);
            if (!s.connected()) {
                var hub = net.hub(Math.floorDiv(town.x(), hubs), Math.floorDiv(town.z(), hubs));
                if (hub.isEmpty() || hub.get().id() != town.id()) lone++;
                continue;
            }
            spurred++;
            spurs.addAll(s.roads());
            RoadNetwork.Road road = s.roads().getFirst();
            double ex = road.x()[road.size() - 1], ez = road.z()[road.size() - 1], best = 1e18;
            Long onto = null;
            for (var e : ownerOf.entrySet()) {
                RoadNetwork.Road m = e.getKey();
                for (int k = 0; k < m.size(); k++) {
                    double d = Math.pow(m.x()[k] - ex, 2) + Math.pow(m.z()[k] - ez, 2);
                    if (d < best) {
                        best = d;
                        onto = e.getValue();
                    }
                }
            }
            if (onto != null) union(parent, town.id(), onto);
        }
        Map<String, int[]> byName = new java.util.TreeMap<>(); // {reached, all} per structure
        List<RoadNetwork.Place> unreached = new ArrayList<>();
        for (var camp : camps) {
            RoadNetwork.Link s = net.spur(camp);
            String name = camp.name().startsWith("abandoned_camp") ? "abandoned_camp_*" : camp.name();
            int[] count = byName.computeIfAbsent(name, k -> new int[2]);
            count[1]++;
            if (s.connected()) {
                count[0]++;
                trails++;
                spurs.addAll(s.roads());
            } else unreached.add(camp);
        }
        // why: nothing in reach to join, or something in reach that no way could be found to
        for (var camp : unreached) {
            double best = 1e18;
            for (List<RoadNetwork.Road> rs : List.of(mains, spurs))
                for (var r : rs)
                    for (int k = 0; k < r.size(); k += 4) best = Math.min(best, Math.hypot(r.x()[k] - camp.x(), r.z()[k] - camp.z()));
            lines.add(String.format("  no trail: %s at %d %d, nearest road %.0f blocks off (a trail looks %d), ground %.1f%s; by way out:%s", camp.name(), camp.x(),
                    camp.z(), best, RoadNetwork.TRAIL_SPUR, net.coarse(camp.x(), camp.z()), net.coarse(camp.x(), camp.z()) < RoadPlanner.WET ? " (water)" : "",
                    RoadNetwork.UNJOINED.getOrDefault(camp.id(), " nothing in reach to join")));
        }

        // ---- land masses at 16 blocks ----
        int cell = 16, n = side / cell;
        boolean[] dry = new boolean[n * n];
        IntStream.range(0, n).parallel().forEach(z -> {
            for (int x = 0; x < n; x++) dry[x + z * n] = net.coarse(min + x * cell, min + z * cell) >= RoadPlanner.WET;
        });
        int[] mass = new int[n * n];
        int masses = 0;
        int[] stack = new int[n * n];
        for (int i = 0; i < n * n; i++) {
            if (!dry[i] || mass[i] != 0) continue;
            int top = 0;
            stack[top++] = i;
            mass[i] = ++masses;
            while (top > 0) {
                int c = stack[--top], x = c % n, z = c / n;
                for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int nx = x + d[0], nz = z + d[1];
                    if (nx >= 0 && nz >= 0 && nx < n && nz < n && dry[nx + nz * n] && mass[nx + nz * n] == 0) {
                        mass[nx + nz * n] = masses;
                        stack[top++] = nx + nz * n;
                    }
                }
            }
        }
        Map<Integer, List<RoadNetwork.Place>> byMass = new HashMap<>();
        for (var town : towns) {
            var p = town.ports().getFirst();
            int px = Math.clamp((p.x() + p.dx() * 12 - min) / cell, 0, n - 1), pz = Math.clamp((p.z() + p.dz() * 12 - min) / cell, 0, n - 1);
            int m = 0;
            for (int r = 0; r < 6 && m == 0; r++)
                for (int dx = -r; dx <= r && m == 0; dx++)
                    for (int dz = -r; dz <= r && m == 0; dz++) m = mass[Math.clamp(px + dx, 0, n - 1) + Math.clamp(pz + dz, 0, n - 1) * n];
            byMass.computeIfAbsent(m, k -> new ArrayList<>()).add(town);
        }
        int pairable = 0, joined = 0;
        StringBuilder big = new StringBuilder("towns per land mass (largest road group / towns, masses with 2+ towns):");
        for (var group : byMass.values().stream().filter(g -> g.size() > 1).sorted((a, b) -> b.size() - a.size()).toList()) {
            Map<Long, Integer> sizes = new HashMap<>();
            for (var town : group) sizes.merge(find(parent, town.id()), 1, Integer::sum);
            int largest = sizes.values().stream().mapToInt(Integer::intValue).max().orElse(0);
            pairable += group.size();
            joined += largest;
            big.append(' ').append(largest).append('/').append(group.size()).append(';');
        }
        lines.add("seed " + seed + ", " + side + " x " + side + " blocks round 0,0");
        lines.add(String.format("towns %d, other connected structures %d", towns.size(), camps.size()));
        lines.add(String.format("main links: %d joined by road, %d end at jetties, %d straight ones with neither", whole, broken, missing));
        lines.add(String.format("town roads to the network %d (%d towns got none), trails to other structures %d of %d", spurred, lone, trails, camps.size()));
        StringBuilder kinds = new StringBuilder("  reached / generated per structure:");
        byName.forEach((name, c) -> kinds.append(' ').append(name).append(' ').append(c[0]).append('/').append(c[1]).append(';'));
        lines.add(kinds.toString());
        lines.add(String.format("towns in their land mass's largest road group: %d of %d (%.1f %%)", joined, pairable, 100.0 * joined / Math.max(1, pairable)));
        lines.add(big.toString());

        // ---- grade and earthworks ----
        long samples = 0, steep = 0, over3 = 0, over4 = 0, over5 = 0, over7 = 0, bridgeSamples = 0;
        int bridges = 0, jetties = 0;
        double length = 0;
        List<RoadNetwork.Road> all = new ArrayList<>(mains);
        all.addAll(spurs);
        // the fixed roads inside The Old Ward (docs/warded-wood-ruins-plan.md §2)
        WardLine ward = net.ward();
        RoadNetwork.Inner inner = net.inner().orElse(null);
        List<RoadNetwork.Road> fixed = inner == null ? List.of() : inner.roads();
        all.addAll(fixed);
        List<WardGates.Gate> gates = new ArrayList<>();
        if (ward != null) for (var r : all) gates.addAll(WardGates.crossings(ward, r));
        if (inner != null) {
            var an = inner.anchors();
            lines.add(String.format("ward anchors: spawn %s, eldrin %s, lindholt %s (water %s), ashford %s; %d fixed roads, %.1f km", an.spawn().toShortString(),
                    an.eldrin() == null ? "none" : an.eldrin().toShortString(), an.lindholt() == null ? "none" : an.lindholt().toShortString(), an.lindholtTurn(),
                    an.ashford() == null ? "none" : an.ashford().toShortString(), fixed.size(), fixed.stream().mapToInt(RoadNetwork.Road::size).sum() / 1000.0));
            for (var camp : camps) {
                if (!ward.inside(camp.x(), camp.z())) continue;
                var sp = net.spur(camp);
                String end = "none";
                if (sp.connected()) {
                    var r = sp.roads().getFirst();
                    double ex = r.x()[r.size() - 1], ez = r.z()[r.size() - 1], best = 1e9;
                    for (var f : fixed) for (int q = 0; q < f.size(); q++) best = Math.min(best, Math.hypot(f.x()[q] - ex, f.z()[q] - ez));
                    end = String.format("ends %d %d, %.0f from a fixed road", (int) ex, (int) ez, best);
                }
                lines.add("inside: " + camp.name() + " at " + camp.x() + " " + camp.z() + ": " + end);
            }
            lines.add("ward crossings: " + gates.stream().map(c -> (c.main() ? "gate " : "gap ") + (int) c.x() + " " + (int) c.z()).toList());
        }
        String worst = "";
        for (var r : all) {
            bridges += r.bridges().size();
            if (r.jetty() != null) jetties++;
            length += r.size();
            for (int k = 0; k < r.size(); k++) {
                if (r.onBridge()[k]) {
                    bridgeSamples++;
                    continue;
                }
                samples++;
                if (k + 4 < r.size() && !r.onBridge()[k + 4] && Math.abs(r.h()[k + 4] - r.h()[k]) > 2) {
                    steep++;
                    if (worst.isEmpty()) worst = String.format(" e.g. at %d %d: %d half blocks over 4", (int) r.x()[k], (int) r.z()[k], r.h()[k + 4] - r.h()[k]);
                }
                if (Math.abs(r.h()[k] / 2F - r.ground()[k]) > 3) over3++;
                if (Math.abs(r.h()[k] / 2F - r.ground()[k]) > 4) over4++;
                if (Math.abs(r.h()[k] / 2F - r.ground()[k]) > 5) over5++;
                if (r.h()[k] / 2F < r.ground()[k] - Trails.TUNNEL) over7++;
            }
        }
        lines.add(String.format("%.1f km of road, %d bridges (%.1f %% of samples), %d jetties", length / 1000, bridges,
                100.0 * bridgeSamples / Math.max(1, samples), jetties));
        lines.add(String.format("steeper than 1 in 4 off bridges: %d of %d samples (%.3f %%)%s", steep, samples, 100.0 * steep / Math.max(1, samples), worst));
        lines.add(String.format("cut or fill over 3 blocks: %.2f %% of samples; cut deeper than %d (tunnel): %.2f %%", 100.0 * over3 / Math.max(1, samples),
                Trails.TUNNEL, 100.0 * over7 / Math.max(1, samples)));
        lines.add(String.format("planning time, %d threads: %d main links %d ms, %d spurs %d ms", Runtime.getRuntime().availableProcessors(), links.size(),
                edgeMs, towns.size() + camps.size(), spurMs));

        lines.add(String.format("  cut or fill over 4: %.2f %%, over 5: %.2f %%", 100.0 * over4 / Math.max(1, samples), 100.0 * over5 / Math.max(1, samples)));
        long fords = 0, spans = 0;
        String ford = "", span = "";
        for (var r : all)
            for (int k = 0; k < r.size(); k++) {
                if (r.wet()[k] && fords++ % 400 == 0 && ford.length() < 120) ford += String.format(" [%d %d]", (int) r.x()[k], (int) r.z()[k]);
                if (r.spans(k) && spans++ % 100 == 0 && span.length() < 120) span += String.format(" [%d %d]", (int) r.x()[k], (int) r.z()[k]);
            }
        lines.add(String.format("through water with no bridge: %d samples%s; over a drop of more than %d with no bridge (a span): %d samples%s", fords, ford,
                Trails.SPAN_DROP, spans, span));
        List<int[]> beside = beside(all);
        StringBuilder twins = new StringBuilder(String.format("roads running beside another (%d to %d blocks off, the same way, %d samples or more): %d stretches, %.1f km;",
                TWIN_NEAR, TWIN_FAR, TWIN_RUN, beside.size(), beside.stream().mapToInt(s -> s[2] - s[1] + 1).sum() / 1000.0));
        Map<String, Integer> pairs = new java.util.TreeMap<>();
        for (int[] s : beside) pairs.merge(kind(all.get(s[0]), mains, fixed) + " beside " + kind(all.get(s[3]), mains, fixed), s[2] - s[1] + 1, Integer::sum);
        twins.append(' ').append(pairs);
        lines.add(twins.toString());
        beside.stream().sorted((p, q) -> (q[2] - q[1]) - (p[2] - p[1])).limit(25).forEach(s -> {
            var r = all.get(s[0]);
            var o = all.get(s[3]);
            lines.add(String.format("  twin: %s %d (samples %d-%d of %d) %d %d -> %d %d beside %s %d (near its sample %d of %d), %.1f blocks off on average", kind(r, mains, fixed) + " " + edgeOf.getOrDefault(r, ""),
                    Math.floorMod(r.id(), 1000L), s[1], s[2], r.size(), (int) r.x()[s[1]], (int) r.z()[s[1]], (int) r.x()[s[2]], (int) r.z()[s[2]], kind(o, mains, fixed) + " " + edgeOf.getOrDefault(o, ""),
                    Math.floorMod(o.id(), 1000L), s[4], o.size(), s[5] / 10.0));
        });
        // ---- spots to photograph ----
        RoadNetwork.Road high = null;
        int highAt = 0;
        for (var r : mains)
            for (int k = 0; k < r.size(); k += 2) {
                if (Math.abs(r.x()[k]) > 3000 || Math.abs(r.z()[k]) > 3000) continue;
                if (high == null || r.h()[k] > high.h()[highAt]) {
                    high = r;
                    highAt = k;
                }
            }
        if (high != null) {
            StringBuilder s = new StringBuilder("spot mountain road:");
            for (int k = Math.max(0, highAt - 120); k < Math.min(high.size(), highAt + 121); k += 40)
                s.append(String.format(" [%d %d y %.1f]", (int) high.x()[k], (int) high.z()[k], high.h()[k] / 2.0));
            lines.add(s.toString());
        }
        all.stream().flatMap(r -> r.bridges().stream()).distinct()
                .sorted(java.util.Comparator.comparingDouble(p -> Math.hypot(p.x0(), p.z0()))).limit(10)
                .forEach(p -> lines.add("spot bridge: " + p.type() + " " + p.axis() + " from " + p.x0() + " " + p.surface(0) + " " + p.z0() + " length "
                        + p.length()));
        towns.stream().sorted(java.util.Comparator.comparingDouble(p -> Math.hypot(p.x(), p.z()))).limit(6)
                .forEach(p -> lines.add("spot town: " + p.x() + " " + p.z() + " used gates "
                        + net.usedPorts(p).stream().map(g -> g.x() + "," + g.y() + "," + g.z() + " out " + g.dx() + "," + g.dz()).toList()));

        // the nearest stretch of road (not a bridge, not by a town) in each biome, to look along from 16 samples back
        Map<String, String> byBiome = new java.util.TreeMap<>();
        Map<String, Double> biomeNear = new HashMap<>();
        var overworld = server.overworld();
        for (var r : all)
            for (int k = 40; k < r.size() - 40; k += 12) {
                if (r.onBridge()[k] || Trails.fromTown(r, k) < 80 || Math.abs(r.x()[k]) > 2500 || Math.abs(r.z()[k]) > 2500) continue;
                double d = Math.hypot(r.x()[k], r.z()[k]);
                String biome = overworld.getUncachedNoiseBiome((int) r.x()[k] >> 2, 16, (int) r.z()[k] >> 2).unwrapKey().map(e -> e.identifier().getPath()).orElse("?")
                        + (r.main() ? "" : "_trail");
                if (d >= biomeNear.getOrDefault(biome, 1e18)) continue;
                biomeNear.put(biome, d);
                byBiome.put(biome, String.format("%d %d %d %d", (int) r.x()[k - 16], (int) r.z()[k - 16], (int) r.x()[k], (int) r.z()[k]));
            }
        byBiome.forEach((b, at) -> lines.add("spot road in " + b + ": " + at));

        // the tunnel and the deep open cut nearest 0,0, with a point 24 samples back to look from
        for (boolean bored : new boolean[] {true, false}) {
            String found = null;
            double near = 1e18;
            for (var r : mains)
                for (int k = 30; k < r.size() - 30; k++) {
                    float deep = r.ground()[k] - r.h()[k] / 2F;
                    boolean fits = bored ? Trails.tunnel(r, k) && Trails.tunnel(r, k - 5) && Trails.tunnel(r, k + 5) && !Trails.tunnel(r, k - 24)
                            : deep > 5 && deep <= Trails.TUNNEL;
                    double d = Math.hypot(r.x()[k], r.z()[k]);
                    if (fits && d < near) {
                        near = d;
                        found = String.format("at %d %.1f %d, from %d %.1f %d, ground %.0f", (int) r.x()[k], r.h()[k] / 2.0, (int) r.z()[k],
                                (int) r.x()[k - 24], r.h()[k - 24] / 2.0, (int) r.z()[k - 24], r.ground()[k]);
                    }
                }
            lines.add("spot " + (bored ? "tunnel " : "cut ") + found);
        }

        // ---- the picture ----
        int px = side / PX;
        float[] h = new float[px * px];
        IntStream.range(0, px).parallel().forEach(z -> {
            for (int x = 0; x < px; x++) h[x + z * px] = net.coarse(min + x * PX, min + z * PX);
        });
        BufferedImage img = new BufferedImage(px, px, BufferedImage.TYPE_INT_RGB);
        for (int z = 0; z < px; z++)
            for (int x = 0; x < px; x++) {
                float y = h[x + z * px];
                if (y < RoadPlanner.WET) {
                    img.setRGB(x, z, 0x3a64a0);
                    continue;
                }
                float shade = Math.clamp(1 + (h[Math.max(0, x - 1) + Math.max(0, z - 1) * px] - y) * -0.04F, 0.6F, 1.35F);
                float up = Math.clamp((y - 63) / 160F, 0, 1);
                int red = (int) Math.min(255, (110 + 125 * up) * shade), green = (int) Math.min(255, (150 + 70 * up) * shade),
                        blue = (int) Math.min(255, (85 + 140 * up) * shade);
                img.setRGB(x, z, red << 16 | green << 8 | blue);
            }
        Graphics2D g = img.createGraphics();
        for (var r : spurs) line(g, r, min, new Color(r.main() ? 0xe07000 : 0x5a3410), r.main() ? 2 : 1);
        for (var r : mains) line(g, r, min, new Color(0xb00000), 3);
        for (var r : fixed) line(g, r, min, new Color(0xe020c0), 3);
        if (ward != null) {
            g.setColor(new Color(0xf0f0f0));
            g.setStroke(new BasicStroke(1));
            int[] xs = new int[WardLine.RAYS], zs = new int[WardLine.RAYS];
            for (int i = 0; i < WardLine.RAYS; i++) {
                xs[i] = (int) (ward.vx[i] - min) / PX;
                zs[i] = (int) (ward.vz[i] - min) / PX;
            }
            g.drawPolygon(xs, zs, WardLine.RAYS);
            for (var c : gates) {
                g.setColor(c.main() ? Color.YELLOW : Color.ORANGE);
                g.fillOval((int) (c.x() - min) / PX - 5, (int) (c.z() - min) / PX - 5, 11, 11);
            }
        }
        if (inner != null) {
            var an = inner.anchors();
            g.setFont(new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 14));
            String[] names = {"Spawn", "Eldrin", "Lindholt", "Ashford"};
            net.minecraft.core.BlockPos[] at = {an.spawn(), an.eldrin(), an.lindholt(), an.ashford()};
            Color[] colours = {Color.WHITE, Color.CYAN, Color.GREEN, Color.BLACK};
            for (int i = 0; i < at.length; i++) {
                if (at[i] == null) continue;
                int x = (at[i].getX() - min) / PX, z = (at[i].getZ() - min) / PX, r = i == 3 ? WardAnchors.ASHFORD_R / PX : 6;
                g.setColor(colours[i]);
                g.setStroke(new BasicStroke(2));
                g.drawOval(x - r, z - r, 2 * r + 1, 2 * r + 1);
                g.drawString(names[i], x + r + 3, z + 5);
            }
        }
        g.setColor(new Color(0xffff00)); // two roads side by side
        for (int[] s : beside) {
            var r = all.get(s[0]);
            for (int k = s[1]; k <= s[2]; k += 2) g.fillRect((int) (r.x()[k] - min) / PX - 1, (int) (r.z()[k] - min) / PX - 1, 3, 3);
        }
        g.setColor(Color.WHITE);
        for (var r : all) for (int k = 0; k < r.size(); k++) if (r.onBridge()[k]) g.fillRect((int) (r.x()[k] - min) / PX - 1, (int) (r.z()[k] - min) / PX - 1, 3, 3);
        g.setColor(Color.CYAN);
        for (var r : mains) if (r.jetty() != null) g.fillOval((r.jetty().x() - min) / PX - 4, (r.jetty().z() - min) / PX - 4, 9, 9);
        g.setColor(Color.BLACK);
        for (var town : towns) g.fillRect((town.x() - min) / PX - 4, (town.z() - min) / PX - 4, 9, 9);
        g.setColor(new Color(0xffe060));
        for (int i = lo; i <= hi; i++)
            for (int j = lo; j <= hi; j++)
                net.hub(i, j).ifPresent(p -> g.drawOval((p.x() - min) / PX - 7, (p.z() - min) / PX - 7, 15, 15));
        g.dispose();
        ImageIO.write(img, "png", new File(out, prefix + "_seed" + seed + "_roads.png"));
        if (inner != null) ImageIO.write(spawn(inner, all), "png", new File(out, prefix + "_seed" + seed + "_spawn.png"));
        Files.write(new File(out, prefix + "_seed" + seed + "_roads.txt").toPath(), lines);
        for (String l : lines) Mechanical.LOGGER.info("roadmap: {}", l);
    }

    /** 200 x 200 blocks round the spawn at 4 px a block: Highwatch's ring, its arch, its rubble tongue, and the roads leaving it. */
    private static BufferedImage spawn(RoadNetwork.Inner inner, List<RoadNetwork.Road> roads) {
        int px = 4, half = 100, sx = inner.anchors().spawn().getX(), sz = inner.anchors().spawn().getZ();
        BufferedImage img = new BufferedImage(2 * half * px, 2 * half * px, BufferedImage.TYPE_INT_RGB);
        for (int dx = -half; dx < half; dx++)
            for (int dz = -half; dz < half; dz++) {
                double d = Math.hypot(dx, dz);
                int rgb = d > Highwatch.RI && d <= Highwatch.RO ? 0xb8b0a0 : d <= Highwatch.PLINTH ? 0x8c8576
                        : Highwatch.onRubble(inner.tower()[0], (int) inner.tower()[2], dx, dz) ? 0x6e6a5c : 0x2f4f2a;
                for (int i = 0; i < px; i++) for (int j = 0; j < px; j++) img.setRGB((dx + half) * px + i, (dz + half) * px + j, rgb);
            }
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(0xe0c080));
        for (var r : roads)
            for (int k = 0; k < r.size(); k++) {
                double x = r.x()[k] - sx, z = r.z()[k] - sz;
                if (Math.abs(x) < half && Math.abs(z) < half) g.fillRect((int) ((x + half) * px) - 4, (int) ((z + half) * px) - 4, 9, 9);
            }
        var e = inner.entrance();
        g.setColor(Color.CYAN);
        g.fillOval((int) ((e.getStepX() * Highwatch.RO + half) * px) - 8, (int) ((e.getStepZ() * Highwatch.RO + half) * px) - 8, 17, 17);
        g.drawString("arch " + e.getName() + ", tongue yaw " + (int) inner.tower()[0] + ", breach yaw " + (int) inner.tower()[1] + ", tongue " + (int) inner.tower()[2], 8, 16);
        g.dispose();
        return img;
    }

    /**
     * A player going east from 20000,0 at 20 blocks a second (sprinting is 5.6, creative flight 11), with the chunks 12
     * ahead being made as they come in sight: how long the road planning holds each such chunk up. With {@code warm},
     * RoadPrewarm works ahead as it does in the game.
     */
    private static void travel(RoadNetwork net, boolean warm, List<String> lines) throws InterruptedException {
        List<Long> waits = new ArrayList<>(), arrival = new ArrayList<>();
        int start = warm ? 20_000 : -20_000, steps = 160; // different ground for the two runs: the column cache is per network anyway
        long first = 0;
        for (int step = 0; step < steps; step++) {
            long began = System.nanoTime();
            int x = start + step * 16;
            if (warm) RoadPrewarm.around(net, x, 0, RoadPrewarm.AHEAD);
            if (step == 0 && warm) Thread.sleep(0);
            for (int dz = -2; dz <= 2; dz++) {
                long t = System.nanoTime();
                int cx = (x + 192) >> 4 << 4, cz = dz * 64;
                net.near(new BoundingBox(cx, -64, cz, cx + 15, 320, cz + 15));
                long ms = (System.nanoTime() - t) / 1_000_000;
                if (step == 0 && dz == -2) first = ms;
                else (step < 20 ? arrival : waits).add(ms); // the first 16 s: arriving somewhere nothing was planned
            }
            Thread.sleep(Math.max(0, 800 - (System.nanoTime() - began) / 1_000_000)); // 16 blocks at 20 a second
        }
        waits.sort(null);
        arrival.sort(null);
        lines.add(String.format("travel %d blocks at 20 b/s, %s: very first chunk %d ms, rest of the arrival (16 s) worst %d ms; travelling on worst %d ms, p99 %d ms, over 250 ms: %d of %d, over 1 s: %d",
                steps * 16, warm ? "with prewarm" : "no prewarm", first, arrival.getLast(), waits.getLast(), waits.get(waits.size() * 99 / 100),
                waits.stream().filter(w -> w > 250).count(), waits.size(), waits.stream().filter(w -> w > 1000).count()));
    }

    /** A road counts as running beside another where the other's nearest sample is this far off, for this many samples on end. */
    static final int TWIN_NEAR = 4, TWIN_FAR = 40, TWIN_RUN = 40;

    /**
     * The stretches {road index, from, to} where a road runs beside another one going the same way without sharing its
     * lane: two roads to one place. What the network should not have (a trail may cross or meet a road, not shadow it).
     */
    static List<int[]> beside(List<RoadNetwork.Road> all) {
        Map<Long, List<int[]>> cells = new HashMap<>();
        for (int r = 0; r < all.size(); r++) {
            var road = all.get(r);
            for (int k = 0; k < road.size(); k += 2)
                cells.computeIfAbsent(net.minecraft.world.level.ChunkPos.pack((int) Math.floor(road.x()[k]) >> 4, (int) Math.floor(road.z()[k]) >> 4), c -> new ArrayList<>())
                        .add(new int[] {r, k});
        }
        int reach = (TWIN_FAR + 15) / 16;
        List<int[]> out = new ArrayList<>();
        for (int r = 0; r < all.size(); r++) {
            var road = all.get(r);
            int run = -1, partner = -1, partnerAt = 0;
            double sum = 0;
            for (int k = 0; k <= road.size(); k++) {
                boolean twin = false;
                int with = -1, withAt = 0;
                double off = 0;
                if (k < road.size() && !road.onBridge()[k]) {
                    int a = Math.max(0, k - 4), b = Math.min(road.size() - 1, k + 4);
                    double tx = road.x()[b] - road.x()[a], tz = road.z()[b] - road.z()[a], tl = Math.max(1e-6, Math.hypot(tx, tz)), best = 1e9;
                    int cx = (int) Math.floor(road.x()[k]) >> 4, cz = (int) Math.floor(road.z()[k]) >> 4;
                    for (int dx = -reach; dx <= reach; dx++)
                        for (int dz = -reach; dz <= reach; dz++)
                            for (int[] o : cells.getOrDefault(net.minecraft.world.level.ChunkPos.pack(cx + dx, cz + dz), List.of())) {
                                var other = all.get(o[0]);
                                if (o[0] == r || other.id() == road.id()) continue;
                                double d = Math.hypot(other.x()[o[1]] - road.x()[k], other.z()[o[1]] - road.z()[k]);
                                if (d >= best) continue;
                                int oa = Math.max(0, o[1] - 4), ob = Math.min(other.size() - 1, o[1] + 4);
                                double ox = other.x()[ob] - other.x()[oa], oz = other.z()[ob] - other.z()[oa], ol = Math.max(1e-6, Math.hypot(ox, oz));
                                best = d;
                                twin = d >= TWIN_NEAR && d <= TWIN_FAR && Math.abs(tx * ox + tz * oz) / (tl * ol) > 0.75;
                                with = o[0];
                                withAt = o[1];
                                off = d;
                            }
                }
                if (twin) {
                    if (run < 0) {
                        run = k;
                        sum = 0;
                    }
                    partner = with;
                    partnerAt = withAt;
                    sum += off;
                } else {
                    if (run >= 0 && k - run >= TWIN_RUN) out.add(new int[] {r, run, k - 1, partner, partnerAt, (int) (10 * sum / (k - run))});
                    run = -1;
                }
            }
        }
        return out;
    }

    private static String kind(RoadNetwork.Road r, List<RoadNetwork.Road> mains, List<RoadNetwork.Road> fixed) {
        return fixed.contains(r) ? "ward" : mains.contains(r) ? "main" : r.main() ? "townroad" : "trail";
    }

    private static void line(Graphics2D g, RoadNetwork.Road r, int min, Color colour, int width) {
        g.setColor(colour);
        g.setStroke(new BasicStroke(width));
        for (int k = 4; k < r.size(); k += 4)
            g.drawLine((int) (r.x()[k - 4] - min) / PX, (int) (r.z()[k - 4] - min) / PX, (int) (r.x()[k] - min) / PX, (int) (r.z()[k] - min) / PX);
    }

    private static long find(Map<Long, Long> parent, long a) {
        while (true) {
            Long p = parent.get(a);
            if (p == null || p == a) return a;
            Long up = parent.get(p);
            if (up != null) parent.put(a, up);
            a = p;
        }
    }

    private static void union(Map<Long, Long> parent, long a, long b) {
        long ra = find(parent, a), rb = find(parent, b);
        if (ra != rb) parent.put(ra, rb);
    }

    private RoadMap() {}
}
