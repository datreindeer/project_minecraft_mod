package com.mechanical.worldgen;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

import com.mechanical.Mechanical;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/** Dev only: BiomeMap's {@code ward} mode draws The Old Ward over a biome map (16 blocks a pixel, 0,0 in the middle). */
final class WardMap {
    static void draw(MinecraftServer server, long seed, BufferedImage img, int px) {
        RoadNetwork net = RoadNetwork.forSeed(server, seed);
        long t = System.currentTimeMillis();
        WardLine line = WardLine.compute(net);
        long ms = System.currentTimeMillis() - t;
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(Color.BLACK);
        if (line == null) {
            g.drawString("no wall", 6, 14);
            g.dispose();
            return;
        }
        int[] xs = new int[WardLine.RAYS], zs = new int[WardLine.RAYS];
        for (int i = 0; i < WardLine.RAYS; i++) {
            xs[i] = (int) Math.round(line.vx[i] / 16 + px / 2.0);
            zs[i] = (int) Math.round(line.vz[i] / 16 + px / 2.0);
        }
        g.setStroke(new BasicStroke(2.5f));
        g.setColor(new Color(0xF0F0F0));
        g.drawPolygon(xs, zs, WardLine.RAYS);
        // vertices that stand outside the forest
        var source = (MultiNoiseBiomeSource) net.world.gen().getBiomeSource();
        var sampler = net.world.rs().createClimateSampler(SamplerContext.EMPTY_UNCACHED);
        int outside = 0;
        g.setColor(Color.RED);
        for (int i = 0; i < WardLine.RAYS; i++)
            if (!WardLine.forest(source, sampler, (int) line.vx[i], (int) line.vz[i])) {
                outside++;
                g.fillOval(xs[i] - 2, zs[i] - 2, 5, 5);
            }
        // watch towers
        g.setColor(Color.BLACK);
        for (double s : line.towers()) {
            double[] p = line.point(s);
            g.fillRect((int) (p[0] / 16 + px / 2.0) - 3, (int) (p[1] / 16 + px / 2.0) - 3, 7, 7);
        }
        // The Wardens' Clearing's spots: cairns small grey, posts brown, the barrow a big dark ring
        for (WardensClearing.Spot c : WardensClearing.cairns(line)) {
            g.setColor(Color.DARK_GRAY);
            g.fillRect((int) (c.x() / 16 + px / 2.0) - 1, (int) (c.z() / 16 + px / 2.0) - 1, 3, 3);
        }
        for (WardensClearing.Spot c : WardensClearing.posts(line)) {
            g.setColor(new Color(0x7A4A2A));
            g.fillOval((int) (c.x() / 16 + px / 2.0) - 3, (int) (c.z() / 16 + px / 2.0) - 3, 7, 7);
        }
        WardensClearingFeature.Barrow barrow = WardensClearingFeature.barrow(net, line);
        if (barrow != null) {
            g.setColor(new Color(0x3A2A50));
            g.setStroke(new BasicStroke(2.5f));
            g.drawOval((int) (barrow.x() / 16 + px / 2.0) - 7, (int) (barrow.z() / 16 + px / 2.0) - 7, 15, 15);
        }
        // gates: main roads yellow, trails orange
        int mains = 0, trails = 0;
        for (WardGates.Gate gate : WardGates.all(net, line)) {
            g.setColor(gate.main() ? Color.YELLOW : Color.ORANGE);
            g.fillOval((int) (gate.x() / 16 + px / 2.0) - 4, (int) (gate.z() / 16 + px / 2.0) - 4, 9, 9);
            g.setColor(Color.BLACK);
            g.drawOval((int) (gate.x() / 16 + px / 2.0) - 4, (int) (gate.z() / 16 + px / 2.0) - 4, 9, 9);
            if (gate.main()) mains++;
            else trails++;
        }
        g.setColor(Color.BLACK);
        g.drawString("Old Ward: " + (int) line.length() + " blocks, " + line.towers().length + " towers, " + mains + " gatehouses, " + trails
                + " trail gaps, " + outside + " vertices outside the forest, line " + ms + " ms; clearing: " + WardensClearing.cairns(line).size()
                + " cairns, " + WardensClearing.posts(line).size() + " posts, barrow " + (barrow == null ? "none" : barrow.x() + " " + barrow.z()), 6, img.getHeight() - 6);
        g.dispose();
        Mechanical.LOGGER.info("wardmap: seed {}: length {}, towers {}, gates {}+{}, vertices outside forest {}, line {} ms", seed, (int) line.length(),
                line.towers().length, mains, trails, outside, ms);
    }

    private WardMap() {}
}
