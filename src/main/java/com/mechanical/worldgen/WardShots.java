package com.mechanical.worldgen;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.mechanical.Mechanical;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Dev only: with {@code wardshots.flag} in the game directory (line 1: output folder, line 2: seed, line 3: optional list
 * of shot names to take, default all), the client makes a fresh world "WardShots" of that seed, finds examples along The
 * Old Ward (a standing stretch, a half-fallen one, a foundation, a watch tower, a gatehouse, a trail gap, a river and an
 * overview), screenshots each to ward_&lt;name&gt;.png with notes in ward_result.txt, and quits. Does nothing without the flag.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class WardShots {
    /** A view: camera at cx, cy over ground, cz looking at tx, ty over ground, tz. */
    private record View(String name, double cx, double cup, double cz, double tx, double tup, double tz, double base) {
        View(String name, double cx, double cup, double cz, double tx, double tup, double tz) {
            this(name, cx, cup, cz, tx, tup, tz, Double.NaN);
        }
    }

    private static int stage = -1, ticks, view;
    private static long seed;
    private static File out;
    private static List<String> only = List.of();
    private static final List<View> views = new ArrayList<>();
    private static final List<String> result = new ArrayList<>();
    private static final String WORLD = "WardShots";

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (stage == -1) {
                File flag = new File(mc.gameDirectory, "wardshots.flag");
                if (!flag.exists()) {
                    stage = -2;
                    return;
                }
                List<String> lines = Files.readAllLines(flag.toPath());
                out = new File(lines.get(0).trim());
                out.mkdirs();
                seed = Long.parseLong(lines.get(1).trim());
                if (lines.size() > 2 && !lines.get(2).isBlank()) only = List.of(lines.get(2).trim().split("\\s+"));
                File dir = new File(mc.gameDirectory, "saves/" + WORLD);
                if (dir.exists()) try (var walk = Files.walk(dir.toPath())) {
                    walk.sorted(Comparator.reverseOrder()).map(java.nio.file.Path::toFile).forEach(File::delete);
                }
                stage = 0;
            }
            if (stage < 0) return;
            if (stage == 0) {
                if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) mc.gui.setScreen(new TitleScreen());
                if (mc.gui.screen() instanceof TitleScreen) {
                    mc.options.renderDistance().set(12);
                    mc.options.simulationDistance().set(5);
                    mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                    mc.createWorldOpenFlows().createFreshLevel(WORLD,
                            new LevelSettings(WORLD, GameType.SPECTATOR, LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
                            new WorldOptions(seed, true, false),
                            reg -> reg.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL).value().createWorldDimensions(),
                            new TitleScreen());
                    stage = 1;
                    ticks = 0;
                }
                return;
            }
            if (mc.player == null || mc.getSingleplayerServer() == null) {
                // the experimental-settings warning blocks the world from opening: press "I Know What I'm Doing!"
                if (mc.gui.screen() != null) for (var c : mc.gui.screen().children())
                    if (c instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                            && t.getKey().equals("selectWorld.backupJoinSkipButton"))
                        b.onPress(new net.minecraft.client.input.KeyEvent(257, 0, 0));
                return;
            }
            ticks++;
            var server = mc.getSingleplayerServer();
            if (stage == 1) {
                mc.options.pauseOnLostFocus = false;
                if (mc.gui.screen() != null) mc.gui.setScreen(null); // the spawn intro too: it is marked done below
                if (ticks < 60) return;
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.getWindow().setWindowed(1600, 900);
                server.executeBlocking(() -> {
                    ServerPlayer p = player();
                    p.setData(com.mechanical.people.SpawnIntro.STATE, 2);
                    cmd("gamemode spectator @a");
                    cmd("time set 5000");
                    cmd("gamerule advance_time false");
                    cmd("gamerule advance_weather false");
                    cmd("gamerule spawn_mobs false");
                    cmd("weather clear");
                    long t = System.currentTimeMillis();
                    find(server.overworld());
                    result.add("finding the examples took " + (System.currentTimeMillis() - t) + " ms");
                });
                stage = 2;
                view = 0;
                ticks = 0;
                if (views.isEmpty()) finish(mc);
                else server.execute(() -> go(views.get(0)));
                return;
            }
            if (mc.gui.screen() != null) mc.gui.setScreen(null);
            if (ticks == 200) server.execute(() -> go(views.get(view))); // again, now the ground round it is surely there
            if (ticks < 320) return;
            shot(mc, views.get(view).name());
            view++;
            ticks = 0;
            if (view < views.size()) server.execute(() -> go(views.get(view)));
            else finish(mc);
        } catch (Exception e) {
            Mechanical.LOGGER.error("WardShots", e);
            result.add("failed: " + e);
            finish(mc);
        }
    }

    private static void finish(Minecraft mc) {
        try {
            Files.write(new File(out, "ward_result.txt").toPath(), result);
        } catch (Exception e) {
            Mechanical.LOGGER.error("WardShots result", e);
        }
        stage = -2;
        mc.stop();
    }

    private static ServerPlayer player() {
        return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0);
    }

    private static boolean wanted(String name) {
        return only.isEmpty() || only.contains(name);
    }

    /** The views: examples along the line, each seen from outside the wall. */
    private static void find(ServerLevel level) {
        WardLine line = WardLine.of(level);
        if (line == null) {
            result.add("no wall in this world");
            return;
        }
        RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
        result.add("line: " + (int) line.length() + " blocks, radius " + (int) java.util.Arrays.stream(line.radius).min().orElse(0) + "-"
                + (int) java.util.Arrays.stream(line.radius).max().orElse(0) + ", " + line.millis + " ms, towers " + line.towers().length);
        OldWard.Stretches st = OldWard.stretches(line);
        var gen = level.getChunkSource().getGenerator();
        var rs = level.getChunkSource().randomState();
        java.util.function.BiPredicate<Double, Double> dry = (x, z) -> gen.getBaseHeight((int) Math.floor(x), (int) Math.floor(z),
                Heightmap.Types.WORLD_SURFACE_WG, level, rs) <= gen.getBaseHeight((int) Math.floor(x), (int) Math.floor(z), Heightmap.Types.OCEAN_FLOOR_WG, level, rs);
        // the gates of the first stretch of ring that has both kinds (a box every 300 blocks round the ring)
        WardGates.Gate main = null, trail = null;
        for (double s = 0; s < line.length() && (main == null || trail == null); s += 300) {
            double[] p = line.point(s);
            for (WardGates.Gate g : WardGates.near(net, line, (int) p[0] - 150, (int) p[1] - 150, (int) p[0] + 150, (int) p[1] + 150)) {
                if (g.bridged()) continue;
                if (g.main() && main == null) main = g;
                if (!g.main() && trail == null) trail = g;
            }
        }
        List<Double> busy = new ArrayList<>();
        for (double t : line.towers()) busy.add(t);
        if (main != null) busy.add(main.s());
        if (trail != null) busy.add(trail.s());
        // one stretch of each decay, long, dry and clear of towers and gates
        for (OldWard.Decay d : new OldWard.Decay[] {OldWard.Decay.STANDING, OldWard.Decay.HALF, OldWard.Decay.FOUNDATION}) {
            for (int i = 0; i < st.start().length - 1; i++) {
                double a = st.start()[i], b = st.start()[i + 1], mid = (a + b) / 2;
                if (st.decay()[i] != d || b - a < 30 || busy.stream().anyMatch(t -> line.gap(t, mid) < 60)) continue;
                double[] p = line.point(mid);
                if (!dry.test(p[0], p[1])) continue;
                String name = d.name().toLowerCase(java.util.Locale.ROOT);
                if (d == OldWard.Decay.FOUNDATION) add(line, name, mid, 10, 9, 0);
                else add(line, name, mid, 16, 4, 1);
                result.add(name + " at " + (int) p[0] + ", " + (int) p[1] + " (s " + (int) mid + ", " + (int) (b - a) + " long)");
                break;
            }
        }
        for (double t : line.towers()) {
            double[] p = line.point(t);
            if (!dry.test(p[0], p[1])) continue;
            add(line, "tower", t, 16, 8, 3);
            add(line, "tower_inside", t, 0, 1.6, 1); // stand in the tower's middle, looking at its wall (the advancement's spot)
            result.add("tower at " + (int) p[0] + ", " + (int) p[1]);
            break;
        }
        if (main != null) {
            result.add("gatehouse at " + (int) main.x() + ", " + (int) main.z() + " (road " + main.road() + ")");
            int side = line.inside(main.x() + main.dx() * 6, main.z() + main.dz() * 6) ? -1 : 1;
            if (wanted("gatehouse")) views.add(new View("gatehouse", main.x() + main.dx() * side * 22 + main.dz() * 4, 5, main.z() + main.dz() * side * 22 - main.dx() * 4,
                    main.x(), 4, main.z(), main.y()));
            if (wanted("milestone")) views.add(new View("milestone", main.x() + main.dx() * side * 13 - main.dz() * (main.half() + 4), 2.2,
                    main.z() + main.dz() * side * 13 + main.dx() * (main.half() + 4), main.x() + main.dx() * side * 7 + -main.dz() * (main.half() + 3),
                    1, main.z() + main.dz() * side * 7 + main.dx() * (main.half() + 3), main.y()));
        } else result.add("no gatehouse found");
        if (trail != null) {
            result.add("trail gap at " + (int) trail.x() + ", " + (int) trail.z());
            int side = line.inside(trail.x() + trail.dx() * 6, trail.z() + trail.dz() * 6) ? -1 : 1;
            if (wanted("trail_gap")) views.add(new View("trail_gap", trail.x() + trail.dx() * side * 16 + trail.dz() * 5, 4,
                    trail.z() + trail.dz() * side * 16 - trail.dx() * 5, trail.x(), 1, trail.z()));
        } else result.add("no trail gap found");
        // a river or lake on the line: the first wet point, seen from the bank
        for (double s = 0; s < line.length(); s += 8) {
            double[] p = line.point(s);
            if (dry.test(p[0], p[1])) continue;
            add(line, "river", s - 12, 18, 10, 0);
            result.add("water at " + (int) p[0] + ", " + (int) p[1]);
            break;
        }
        if (main != null) add(line, "overview", main.s(), 26, 30, 0);
        // The Wardens' Clearing: a gatehouse from high over the clearing, the clearing's ground, a cairn close up, the barrow
        if (main != null) add(line, "clearing_aerial", main.s(), 75, 45, 0);
        double gs = main != null ? main.s() + 140 : 400;
        double[] g = line.point(gs), g2 = line.point(gs + 45);
        double[] gn = outward(line, gs), gn2 = outward(line, gs + 45);
        if (wanted("clearing_ground")) views.add(new View("clearing_ground", g[0] + gn[0] * 55, 1.6, g[1] + gn[1] * 55, g2[0] + gn2[0] * 50, 0.5, g2[1] + gn2[1] * 50));
        var cairns = WardensClearing.cairns(line);
        if (!cairns.isEmpty() && wanted("cairn")) {
            var c = cairns.get(0);
            double[] t = line.point(c.s() + 1), p0 = line.point(c.s());
            double tx = t[0] - p0[0], tz = t[1] - p0[1], l = Math.hypot(tx, tz);
            views.add(new View("cairn", c.x() + tx / l * 6, 1.8, c.z() + tz / l * 6, c.x(), 0.8, c.z()));
            result.add("cairn at " + (int) c.x() + ", " + (int) c.z());
        }
        var b = WardensClearingFeature.barrow(net, line);
        if (b != null) {
            var f = b.facing();
            // near: before the portal (u 8) down the cut; far: 55 blocks off its long side, the whole mound from a little above
            double px = b.x() + f.getStepX() * 8, pz = b.z() + f.getStepZ() * 8;
            if (wanted("barrow")) views.add(new View("barrow", px + f.getStepX() * 15 - f.getStepZ() * 5, 2.5, pz + f.getStepZ() * 15 + f.getStepX() * 5,
                    px, 1.5, pz, b.y()));
            if (wanted("barrow_far")) views.add(new View("barrow_far", b.x() + f.getStepX() * 12 - f.getStepZ() * 60, 6, b.z() + f.getStepZ() * 12 + f.getStepX() * 60,
                    b.x(), 3, b.z(), b.y()));
            result.add("barrow at " + b.x() + ", " + b.y() + ", " + b.z() + " facing " + f);
        } else result.add("no barrow");
        // lichen on a boulder: looked for round the clearing_ground spot once the ground is there (see go)
        if (wanted("lichen")) views.add(new View("lichen", g[0] + gn[0] * 55, 1.6, g[1] + gn[1] * 55, g[0] + gn[0] * 55, 0, g[1] + gn[1] * 55));
    }

    /** The unit normal at arc s pointing away from the wall's inside. */
    private static double[] outward(WardLine line, double s) {
        double[] p = line.point(s), q = line.point(s + 1);
        double tx = q[0] - p[0], tz = q[1] - p[1], l = Math.hypot(tx, tz);
        double nx = tz / l, nz = -tx / l;
        return line.inside(p[0] + nx * 5, p[1] + nz * 5) ? new double[] {-nx, -nz} : new double[] {nx, nz};
    }

    /** A view of the line at arc s from `out` blocks outside it (a little along it), `up` over the ground, looking at the wall `look` over its ground. */
    private static void add(WardLine line, String name, double s, double outBy, double up, double look) {
        if (!wanted(name)) return;
        double[] p = line.point(s), q = line.point(s + 1);
        double tx = q[0] - p[0], tz = q[1] - p[1], l = Math.hypot(tx, tz);
        tx /= l;
        tz /= l;
        double nx = tz, nz = -tx; // the outward normal (the ring runs with rising angle: outward is to the right)
        if (line.inside(p[0] + nx * 5, p[1] + nz * 5)) {
            nx = -nx;
            nz = -nz;
        }
        double along = outBy > 0 ? outBy * 0.45 : 0;
        if (outBy == 0) views.add(new View(name, p[0] + 0.01, up, p[1] + 0.01, p[0] + nx * 4, look + 1, p[1] + nz * 4));
        else views.add(new View(name, p[0] + nx * outBy + tx * along, up, p[1] + nz * outBy + tz * along, p[0], look, p[1]));
    }

    private static int ground(ServerLevel level, double x, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        level.getChunk(bx >> 4, bz >> 4);
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
    }

    private static void go(View v) {
        ServerPlayer p = player();
        ServerLevel level = p.level();
        if (v.name.equals("lichen")) {
            // the nearest lichen lying on top of a stone within 80 blocks: the camera 3.5 blocks off it, a little above
            int cx = (int) v.cx, cz = (int) v.cz;
            BlockPos best = null;
            for (int r = 0; r <= 80 && best == null; r += 2)
                for (int dx = -r; dx <= r && best == null; dx++)
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) < r - 1) continue;
                        int x = cx + dx, z = cz + dz;
                        level.getChunk(x >> 4, z >> 4);
                        BlockPos q = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
                        if (level.getBlockState(q).is(WardensFinds.LICHEN.get()) && level.getBlockState(q.below()).is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD)
                                || level.getBlockState(q).is(WardensFinds.LICHEN.get()) && level.getBlockState(q.below()).is(net.minecraft.world.level.block.Blocks.COBBLESTONE)) {
                            best = q;
                            break;
                        }
                    }
            if (best == null) {
                result.add("lichen: none found");
                return;
            }
            result.add("lichen at " + best.toShortString());
            v = new View("lichen", best.getX() + 3.5, 0.6, best.getZ() + 2.5, best.getX() + 0.5, -0.4, best.getZ() + 0.5, best.getY());
        }
        // a gate's views aim over the road's own height: under the arch the ground reads as the arch's top
        double ty = (Double.isNaN(v.base) ? ground(level, v.tx, v.tz) : v.base) + v.tup;
        // nothing is cut: the camera moves (nearer, aside, higher) to the spot with the fewest leaves and logs in its sight
        double bx = v.cx, bz = v.cz, by = ground(level, v.cx, v.cz) + v.cup;
        int best = blocked(level, bx, by + 1.62, bz, v.tx, ty, v.tz);
        double dx0 = v.cx - v.tx, dz0 = v.cz - v.tz, len = Math.hypot(dx0, dz0);
        if (best > 0 && len > 2) {
            double ox = -dz0 / len, oz = dx0 / len;
            for (double f : new double[] {1, 0.75, 0.55, 1.25})
                for (double side : new double[] {0, -4, 4, -8, 8})
                    for (double lift : new double[] {0, 3, 6, 10}) {
                        double cx = v.tx + dx0 * f + ox * side, cz = v.tz + dz0 * f + oz * side, cy = ground(level, cx, cz) + v.cup + lift;
                        int n = blocked(level, cx, cy + 1.62, cz, v.tx, ty, v.tz);
                        if (n < best) {
                            best = n;
                            bx = cx;
                            by = cy;
                            bz = cz;
                        }
                        if (best == 0) break;
                    }
        }
        if (bx != v.cx || bz != v.cz) result.add(v.name + ": camera moved to " + (int) bx + ", " + (int) by + ", " + (int) bz + " for a clearer view");
        if (best > 0) result.add(v.name + ": still " + best + " leaf/log blocks in the line of sight (nothing was cut)");
        double dx = v.tx - bx, dz = v.tz - bz, dy = ty - (by + 1.62);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        p.teleportTo(level, bx, by, bz, java.util.Set.of(), yaw, pitch, true);
    }

    /** Leaf and log blocks on the line from the eye to the target (the last 3 blocks, where the wall's own trees stand, not counted). */
    private static int blocked(ServerLevel level, double ax, double ay, double az, double bx, double by, double bz) {
        double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
        java.util.Set<net.minecraft.core.BlockPos> seen = new java.util.HashSet<>();
        for (double t = 0; t < len - 3; t += 0.25) {
            var q = net.minecraft.core.BlockPos.containing(ax + (bx - ax) * t / len, ay + (by - ay) * t / len, az + (bz - az) * t / len);
            var st = level.getBlockState(q);
            if (st.is(net.minecraft.tags.BlockTags.LEAVES) || st.is(net.minecraft.tags.BlockTags.LOGS) || st.isSolidRender()) seen.add(q);
        }
        return seen.size();
    }

    private static void cmd(String c) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
    }

    private static void shot(Minecraft mc, String name) {
        result.add("shot " + name + " at " + mc.player.blockPosition().toShortString());
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(new File(out, "ward_" + name + ".png"));
            } catch (Exception e) {
                Mechanical.LOGGER.error("WardShots " + name, e);
            }
        });
    }

    private WardShots() {}
}
