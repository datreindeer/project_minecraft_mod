package com.mechanical.capital;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import com.mechanical.Mechanical;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Dev only (like FurnaceShots): with {@code capitalshots.flag} in the game directory (first line: the output folder)
 * the client makes a flat world, builds the {@link CapitalWall} sample with its west tower at 0, ground, 0 and takes
 * cw_*.png from fixed views, writes cw_result.txt and quits. Any screen that opens is closed; the run gives up after
 * five minutes.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CapitalShots {
    private static final String WORLD = "CapitalShots";
    private static int stage = -1, ticks, step, total, ground;
    private static File out;
    private static final List<String> result = new ArrayList<>();
    private static ArmorStand camera;
    private static boolean ring, mapOnly, gateOnly, quick;
    private static volatile int groundCentre, cx0, cz0;
    /** name, eye, target in world coordinates; filled on the server thread once the build is done. */
    private static volatile List<Object[]> views;

    /** name, eye x y z, target x y z (sample coordinates: towers at x 0, 28, 56, 84, z 6; the outer face at z 4; y from the ground). */
    private static final Object[][] VIEWS = {
            {"front", 42, 20, 92, 42, 18, 4},
            {"angle", 118, 26, 62, 42, 16, 4},
            {"keep", 10, 18, 38, 0, 24, 6},
            {"round", 34, 12, 30, 28, 14, 6},
            {"spire", 62, 20, 40, 56, 30, 6},
            {"great", 90, 16, 42, 84, 20, 6},
            {"walk", 7, 18.6, 2.5, 26, 18, 2.5},
            {"inside", 42, 12, -40, 42, 14, 0},
            {"window", 84.5, 9, 18, 84.5, 9, 13},
    };

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (stage == -1) {
                File flag = new File(mc.gameDirectory, "capitalshots.flag");
                if (!flag.exists()) {
                    stage = -2;
                    return;
                }
                List<String> lines = Files.readAllLines(flag.toPath());
                out = new File(lines.get(0).trim());
                ring = lines.size() > 1 && lines.get(1).trim().startsWith("ring");
                mapOnly = lines.size() > 1 && lines.get(1).trim().equals("ringmap");
                gateOnly = lines.size() > 1 && lines.get(1).trim().equals("ringgate"); // the guards' view only, no maps
                quick = lines.size() > 1 && lines.get(1).trim().equals("ringquick"); // only streetViews, near render distance, no maps
                gateOnly |= quick;
                out.mkdirs();
                File dir = new File(mc.gameDirectory, "saves/" + WORLD);
                if (dir.exists()) try (var walk = Files.walk(dir.toPath())) {
                    walk.sorted(java.util.Comparator.reverseOrder()).map(java.nio.file.Path::toFile).forEach(File::delete);
                }
                stage = 0;
            }
            if (stage < 0) return;
            if (++total > 20 * 1200) {
                result.add("timed out at stage " + stage + " step " + step);
                finish(mc);
                return;
            }
            if (stage == 0) {
                if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) mc.gui.setScreen(new TitleScreen());
                if (mc.gui.screen() instanceof TitleScreen) {
                    mc.getWindow().setWindowed(1600, 900);
                    mc.options.renderDistance().set(quick ? 12 : ring ? 32 : 10);
                    mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                    mc.createWorldOpenFlows().createFreshLevel(WORLD,
                            new LevelSettings(WORLD, GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
                            new WorldOptions(2424L, false, false),
                            reg -> reg.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(ring ? WorldPresets.NORMAL : WorldPresets.FLAT).value().createWorldDimensions(),
                            new TitleScreen());
                    stage = 1;
                    ticks = 0;
                }
                return;
            }
            if (mc.player == null || mc.getSingleplayerServer() == null) return;
            ticks++;
            mc.options.pauseOnLostFocus = false;
            boolean mapStage = ring && !gateOnly && views != null && step >= views.size();
            if (mc.gui.screen() != null && !(mapStage && mc.gui.screen() instanceof com.mechanical.client.map.MapScreen)) mc.gui.setScreen(null);
            if (camera != null) camera.setOldPosAndRot();
            if (stage == 1) {
                if (ticks < 60) return;
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    var level = server.overworld();
                    cmd("gamerule advance_time false");
                    cmd("gamerule advance_weather false");
                    cmd("gamerule spawn_mobs false");
                    cmd("time set 4000");
                    cmd("weather clear");
                    cmd("gamemode spectator @a"); // no body of our own in front of the camera
                    if (ring) {
                        try {
                            long t0 = System.currentTimeMillis();
                            // where the world puts it (its roads lead to its gates): it is generated with the chunks the views load
                            CapitalRing plan = CapitalRing.of(level);
                            if (plan == null) throw new IllegalStateException("this world has no Capital");
                            CapitalRing.Ring r = plan.ring();
                            cx0 = r.centre().getX();
                            cz0 = r.centre().getZ();
                            result.add("site " + cx0 + " " + cz0);
                            result.add("ring planned: " + r.towers().size() + " towers, walks " + java.util.Arrays.toString(r.walks())
                                    + ", " + (System.currentTimeMillis() - t0) / 1000 + " s");
                            long t1 = System.currentTimeMillis();
                            int half = (int) (CapitalRing.FULL_RADIUS * 1.25);
                            if (!gateOnly) map(level, half);
                            result.add("map drawn in " + (System.currentTimeMillis() - t1) / 1000 + " s (chunks generated with it)");
                            // the in-game map: all of it explored, and every changed chunk saved so its tiles are drawn again
                            var me = server.getPlayerList().getPlayers().getFirst().getUUID();
                            var explored = com.mechanical.map.ExploredMap.get(server);
                            if (!quick) for (int cx = -half >> 4; cx <= (half >> 4) + 6; cx += 8)
                                for (int cz = -half >> 4; cz <= (half >> 4) + 6; cz += 8) explored.explore(me, (cx0 >> 4) + cx, (cz0 >> 4) + cz, 6);
                            cmd("save-all");
                            groundCentre = r.self().ground(0, 0);
                            views = mapOnly ? List.of() : quick ? streetViews(r) : ringViews(r);
                        } catch (Throwable e) {
                            result.add("ring error: " + e);
                            for (StackTraceElement el : e.getStackTrace()) if (el.getClassName().startsWith("com.mechanical")) result.add("  at " + el);
                            views = List.of();
                        }
                        return;
                    }
                    cmd("forceload add -40 -50 130 60");
                    level.getChunk(0, 0);
                    ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, 0, 0);
                    CapitalWall.build(level, new BlockPos(0, ground, 0));
                    result.add("built at ground y " + ground);
                    List<Object[]> list = new ArrayList<>();
                    for (Object[] v : VIEWS)
                        list.add(new Object[] {v[0], new Vec3(num(v[1]), ground + num(v[2]), num(v[3]) - 6), new Vec3(num(v[4]), ground + num(v[5]), num(v[6]) - 6)});
                    views = list;
                });
                stage = 2;
                ticks = 0;
                return;
            }
            if (views == null) {
                ticks = 0;
                return;
            }
            if (mapStage) {
                // last: our own world map (M) over the whole ring, centred on the player at the ring's middle, zoomed right out
                // the map draws chunks only while loaded: stand at four points round the ring in turn, then back in the middle
                int[][] at = {{-350, -350}, {350, -350}, {350, 350}, {-350, 350}, {0, 0}};
                if (ticks % 700 == 1 && ticks / 700 < at.length) {
                    int[] p = at[ticks / 700];
                    mc.getSingleplayerServer().execute(() -> cmd("tp @a " + (cx0 + p[0]) + " " + (groundCentre + 120) + " " + (cz0 + p[1])));
                }
                if (ticks == 3500) { // the map tiles are drawn 8 chunks a tick
                    mc.options.guiScale().set(1);
                    mc.resizeGui();
                    mc.gui.setScreen(new com.mechanical.client.map.MapScreen());
                }
                if (ticks == 3520 && mc.gui.screen() instanceof com.mechanical.client.map.MapScreen s) s.mouseScrolled(800, 450, 0, -40);
                if (ticks == 4000) shot("ring_ingame_map");
                if (ticks > 4020) finish(mc);
                return;
            }
            if (step >= views.size()) {
                if (ticks < 30) return;
                finish(mc);
                return;
            }
            Object[] v = views.get(step);
            if (ticks == 1) {
                Vec3 eye = (Vec3) v[1];
                mc.player.setPos(eye.x, eye.y, eye.z);
                // on the server too, so it sends the chunks round a far view
                boolean night = ((String) v[0]).startsWith("night");
                mc.getSingleplayerServer().execute(() -> {
                    cmd("tp @a " + eye.x + " " + eye.y + " " + eye.z);
                    cmd("time set " + (night ? 18000 : 6000));
                });
                view(eye, (Vec3) v[2]);
            }
            int wait = quick ? (step == 0 ? 900 : 400) : ring ? (step == 0 ? 1200 : 800) : step == 0 ? 160 : 50;
            if (ticks == wait) shot((String) v[0]);
            if (ticks > wait + 10) {
                step++;
                ticks = 0;
            }
        } catch (Throwable e) {
            result.add("error: " + e);
            for (StackTraceElement el : e.getStackTrace()) if (el.getClassName().startsWith("com.mechanical")) result.add("  at " + el);
            finish(mc);
        }
    }

    /**
     * The whole area from above, one pixel a block, coloured like a map and shaded by slope: cw_ring_map.png, with a
     * 100-block scale bar. Every chunk in it is generated first (no screenshot can hold the whole ring: render distance
     * stops at 512 blocks).
     */
    private static void map(net.minecraft.server.level.ServerLevel level, int half) throws java.io.IOException {
        int size = 2 * half + 1;
        var img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int cx = -half >> 4; cx <= half >> 4; cx++)
            for (int cz = -half >> 4; cz <= half >> 4; cz++) level.getChunk((cx0 >> 4) + cx, (cz0 >> 4) + cz);
        var types = net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE;
        for (int x = -half; x <= half; x++) {
            int prev = level.getHeight(types, cx0 + x, cz0 - half - 1);
            for (int z = -half; z <= half; z++) {
                int h = level.getHeight(types, cx0 + x, cz0 + z);
                BlockPos p = new BlockPos(cx0 + x, h - 1, cz0 + z);
                int col = level.getBlockState(p).getMapColor(level, p).col;
                double f = h > prev ? 1.12 : h < prev ? 0.82 : 1.0;
                int rr = Math.min(255, (int) ((col >> 16 & 255) * f)), gg = Math.min(255, (int) ((col >> 8 & 255) * f)), bb = Math.min(255, (int) ((col & 255) * f));
                img.setRGB(x + half, z + half, rr << 16 | gg << 8 | bb);
                prev = h;
            }
        }
        var g = img.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(20, size - 30, 100, 6);
        g.drawString("100 blocks", 20, size - 36);
        g.dispose();
        javax.imageio.ImageIO.write(img, "png", new File(out, "cw_ring_map.png"));
    }

    /** Over each half from high up, at a tower from outside, along a wall walk, from inside the ring and from far out. */
    private static List<Object[]> ringViews(CapitalRing.Ring r) {
        List<Object[]> list = new ArrayList<>();
        var b = r.self();
        int gc = b.ground(0, 0), R = CapitalRing.FULL_RADIUS;
        list.add(new Object[] {"ring_air_south", new Vec3(0, gc + 380, R * 0.3), new Vec3(0, gc, R * 0.95)});
        list.add(new Object[] {"ring_air_north", new Vec3(0, gc + 380, -R * 0.3), new Vec3(0, gc, -R * 0.95)});
        var t1 = r.towers().get(1);
        double len = Math.hypot(t1.cx(), t1.cz()), vx = t1.cx() / len, vz = t1.cz() / len;
        list.add(new Object[] {"ring_oblique", new Vec3(t1.cx() + vx * 200, gc + 140, t1.cz() + vz * 200), new Vec3(t1.cx() * 0.6, gc, t1.cz() * 0.6)});
        int ex = (int) (t1.cx() + vx * 70), ez = (int) (t1.cz() + vz * 70);
        list.add(new Object[] {"ring_tower", new Vec3(ex + 0.5, b.ground(ex, ez) + 14, ez + 0.5), new Vec3(t1.cx() + 0.5, r.tops()[1] - 18, t1.cz() + 0.5)});
        var tg = r.towers().get(3);
        double lg = Math.hypot(tg.cx(), tg.cz());
        int gx = (int) (tg.cx() + tg.cx() / lg * 80 + tg.cz() / lg * 30), gz = (int) (tg.cz() + tg.cz() / lg * 80 - tg.cx() / lg * 30);
        list.add(new Object[] {"ring_great", new Vec3(gx + 0.5, b.ground(gx, gz) + 16, gz + 0.5), new Vec3(tg.cx() + 0.5, r.tops()[3] - 6, tg.cz() + 0.5)});
        int peak = r.tops()[3] + 1 + (int) (2 * (tg.kind().size + 1.2));
        int px = (int) (tg.cx() + tg.cx() / lg * 26 - tg.cz() / lg * 14), pz = (int) (tg.cz() + tg.cz() / lg * 26 + tg.cx() / lg * 14);
        list.add(new Object[] {"ring_pennant", new Vec3(px + 0.5, peak + 1, pz + 0.5), new Vec3(tg.cx() + 1.5, peak + 6, tg.cz() + 0.5)});
        // the foot of a curtain between towers 1 and 2, from just outside
        var t2f = r.towers().get(2);
        double mx = (t1.cx() + t2f.cx()) / 2.0, mz = (t1.cz() + t2f.cz()) / 2.0, ml = Math.hypot(mx, mz);
        int ox = (int) (mx + mx / ml * 30), oz = (int) (mz + mz / ml * 30);
        list.add(new Object[] {"ring_foot", new Vec3(ox + 0.5, b.ground(ox, oz) + 4, oz + 0.5), new Vec3(mx, b.ground((int) mx, (int) mz) + 10, mz)});
        int fx = (int) (t1.cx() + vx * 160), fz = (int) (t1.cz() + vz * 160);
        list.add(new Object[] {"ring_far", new Vec3(fx + 0.5, b.ground(fx, fz) + 30, fz + 0.5), new Vec3(t1.cx() + 0.5, r.walks()[1] - 10, t1.cz() + 0.5)});
        var t2 = r.towers().get(2);
        double l = Math.hypot(t2.cx() - t1.cx(), t2.cz() - t1.cz()), ux = (t2.cx() - t1.cx()) / l, uz = (t2.cz() - t1.cz()) / l;
        double d = t1.kind().size + 3;
        list.add(new Object[] {"ring_walk", new Vec3(t1.cx() + 0.5 + ux * d, r.walks()[1] + 2.62, t1.cz() + 0.5 + uz * d),
                new Vec3(t2.cx() + 0.5, r.walks()[1] + 3, t2.cz() + 0.5)});
        var t3 = r.towers().get(3);
        list.add(new Object[] {"ring_inside", new Vec3(t3.cx() * 0.6, gc + 45, t3.cz() * 0.6), new Vec3(t3.cx() + 0.5, r.walks()[3], t3.cz() + 0.5)});
        // the first gate from the field, far enough for the gatehouse and up close at the portcullis
        if (!r.gates().isEmpty()) {
            var gt = r.gates().get(0);
            Direction o = gt.out(), side = o.getClockWise();
            int ox2 = gt.x() + o.getStepX() * 110, oz2 = gt.z() + o.getStepZ() * 110;
            int qx = gt.x() + o.getStepX() * 70 + side.getStepX() * 45, qz = gt.z() + o.getStepZ() * 70 + side.getStepZ() * 45;
            int sx = gt.x() + o.getStepX() * 44 + side.getStepX() * 6, sz = gt.z() + o.getStepZ() * 44 + side.getStepZ() * 6;
            list.add(new Object[] {"ring_gate", new Vec3(ox2 + 0.5, b.ground(ox2, oz2) + 18, oz2 + 0.5), new Vec3(gt.x() + 0.5, gt.y() + 40, gt.z() + 0.5)});
            list.add(new Object[] {"ring_gate_side", new Vec3(qx + 0.5, b.ground(qx, qz) + 26, qz + 0.5), new Vec3(gt.x() + o.getStepX() * 10 + 0.5, gt.y() + 38, gt.z() + o.getStepZ() * 10 + 0.5)});
            list.add(new Object[] {"ring_gate_near", new Vec3(sx + 0.5, gt.y() + 3, sz + 0.5), new Vec3(gt.x() + o.getStepX() * 16 + 0.5, gt.y() + 16, gt.z() + o.getStepZ() * 16 + 0.5)});
            // the guards and their Captain before the shut grille, up close
            int kx = gt.x() + o.getStepX() * 25 + side.getStepX() * 2, kz = gt.z() + o.getStepZ() * 25 + side.getStepZ() * 2;
            list.add(new Object[] {"ring_guards", new Vec3(kx + 0.5, gt.y() + 2.6, kz + 0.5), new Vec3(gt.x() + o.getStepX() * 15 + 0.5, gt.y() + 2.2, gt.z() + o.getStepZ() * 15 + 0.5)});
        }
        if (!r.gates().isEmpty()) { // the same gate from inside the city: the town ramp
            var gt = r.gates().get(0);
            Direction o = gt.out();
            int ix = gt.x() - o.getStepX() * 75, iz = gt.z() - o.getStepZ() * 75;
            list.add(new Object[] {"ring_gate_town", new Vec3(ix + 0.5, b.ground(ix, iz) + 22, iz + 0.5), new Vec3(gt.x() + 0.5, gt.y() + 8, gt.z() + 0.5)});
        }
        // the water gates, from the field and (the north one) from inside
        CapitalPlan plan = CapitalPlan.PLAN;
        for (int k = 0; k < plan.waterGates.size(); k++) {
            int[] wa = plan.wall.get(plan.waterGates.get(k)[0]), wb = plan.wall.get(plan.waterGates.get(k)[1]);
            double wx = (wa[0] + wb[0]) / 2.0, wz = (wa[1] + wb[1]) / 2.0, wl = Math.hypot(wx, wz), nx = wx / wl, nz = wz / wl;
            int wy = b.ground((int) (wx - nx * 30), (int) (wz - nz * 30));
            String name = k == 0 ? "ring_water_north" : "ring_water_south";
            list.add(new Object[] {name, new Vec3(wx + nx * 95 - nz * 30, wy + 30, wz + nz * 95 + nx * 30), new Vec3(wx, wy + 10, wz)});
            double ix = wx - nx * 60 + nz * 20, iz = wz - nz * 60 - nx * 20; // over the city's ground where it stands, never in it
            list.add(new Object[] {name + "_inside", new Vec3(ix, Math.max(wy, b.ground((int) ix, (int) iz)) + 12, iz), new Vec3(wx, wy + 4, wz)});
        }
        // leave out the views already approved, to keep the run short
        list.removeIf(v -> !(gateOnly ? List.of("ring_gate_side", "ring_gate_near")
                : List.of("ring_gate", "ring_gate_town", "ring_water_north", "ring_water_north_inside", "ring_water_south", "ring_water_south_inside")).contains(v[0]));
        // everything above is round the ring's middle: move it to where the ring stands
        Vec3 c = new Vec3(cx0, 0, cz0);
        list.replaceAll(v -> new Object[] {v[0], ((Vec3) v[1]).add(c), ((Vec3) v[2]).add(c)});
        return list;
    }

    /** The streets (ringquick): low, at a walker's eye, over a main street, the parade, a lane, the great square and a gate's way in. */
    private static List<Object[]> streetViews(CapitalRing.Ring r) {
        var b = r.self();
        // the ways up between terraces (CapitalWays): a main street's ramp from below and above, an ordinary stairway, a
        // stair over a 10 block rise, a square's stair, and the parade's ramp from high to the side
        List<CapitalWays.Way> ways = CapitalWays.WAYS.ways;
        CapitalWays.Way ramp = ways.stream().filter(w -> w.kind() == CapitalWays.Kind.RAMP && w.width() < 30).max(java.util.Comparator.comparingInt(w -> w.high() - w.low())).orElseThrow();
        CapitalWays.Way parade = ways.stream().filter(w -> w.kind() == CapitalWays.Kind.RAMP && w.width() >= 30).findFirst().orElseThrow();
        CapitalWays.Way stair = ways.stream().filter(w -> w.kind() == CapitalWays.Kind.STAIR && w.high() - w.low() == 8).findFirst().orElseThrow();
        CapitalWays.Way big = ways.stream().filter(w -> w.kind() == CapitalWays.Kind.STAIR && w.high() - w.low() == 10).findFirst().orElseThrow();
        CapitalWays.Way square = ways.stream().filter(w -> w.kind() == CapitalWays.Kind.SQUARE).findFirst().orElseThrow();
        // name, way, eye q, c, height over the plan's ground, target q, c, height
        Object[][] at = {{"way_ramp_up", ramp, ramp.qa() - 7.0, 1.0, 1.7, ramp.qb() + 4.0, 0.0, 1.0},
                {"way_ramp_down", ramp, ramp.qb() + 7.0, ramp.width() / 2 - 2, 1.7, ramp.qa() - 4.0, 0.0, 0.0},
                {"way_stair", stair, stair.qa() - 6.0, 1.0, 1.7, stair.qb() + 3.0, 0.0, 1.0},
                {"way_stair_big", big, big.qa() - 14.0, -big.width() / 2 - 4, 3.0, (big.qa() + big.qb()) / 2.0, 0.0, -3.0},
                {"way_square", square, square.qa() - 12.0, 5.0, 2.0, square.qb() + 2.0, 0.0, 1.0},
                {"way_parade", parade, parade.qa() - 20.0, parade.width() / 2 + 18, 16.0, (parade.qa() + parade.qb()) / 2.0, 0.0, -4.0}};
        List<Object[]> list = new ArrayList<>();
        for (Object[] a : at) {
            CapitalWays.Way w = (CapitalWays.Way) a[1];
            double[] e = w.point(num(a[2]), num(a[3])), t = w.point(num(a[5]), num(a[6]));
            list.add(new Object[] {a[0], new Vec3(cx0 + e[0] + 0.5, b.ground((int) Math.round(e[0]), (int) Math.round(e[1])) + num(a[4]), cz0 + e[1] + 0.5),
                    new Vec3(cx0 + t[0] + 0.5, b.ground((int) Math.round(t[0]), (int) Math.round(t[1])) + num(a[7]), cz0 + t[1] + 0.5)});
        }
        list.removeIf(v -> !v[0].equals("way_stair")); // the ways are approved: one to see nothing broke
        // the land's relief and banks (CapitalRelief), plan x, z and height over the plan's ground: eye, then target
        int[][] relief = {{290, -330, 6, 330, -385, 1}, // a knoll in the temple park
                {70, -285, 5, 100, -315, 2}, // a grassy bank between two open terraces
                {-330, -110, 22, -300, -300, 0}, // the castle's glacis from below, over several levels
                {-45, -110, 5, -85, -131, 1}, // where a terrace's wall sinks into a bank
                {-290, -222, 9, -264, -250, 0}}; // the glacis up close at the bailey's edge and a tower's foot
        String[] names = {"relief_park", "relief_bank", "relief_castle_hill", "relief_junction", "relief_glacis"};
        for (int i = 0; i < relief.length; i++) {
            int[] v = relief[i];
            list.add(new Object[] {names[i], new Vec3(cx0 + v[0] + 0.5, b.ground(v[0], v[1]) + v[2], cz0 + v[1] + 0.5),
                    new Vec3(cx0 + v[3] + 0.5, b.ground(v[3], v[4]) + v[5], cz0 + v[4] + 0.5)});
        }
        return list;
    }

    private static double num(Object o) {
        return ((Number) o).doubleValue();
    }

    private static void finish(Minecraft mc) {
        try {
            Files.write(new File(out, "cw_result.txt").toPath(), result);
        } catch (Exception ignored) {}
        stage = -2;
        mc.stop();
    }

    private static void cmd(String c) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
    }

    private static void view(Vec3 at, Vec3 target) {
        Minecraft mc = Minecraft.getInstance();
        if (camera == null) {
            camera = new ArmorStand(EntityTypes.ARMOR_STAND, mc.level);
            camera.setInvisible(true);
        }
        Vec3 d = target.subtract(at);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        camera.setPos(at.x, at.y - camera.getEyeHeight(), at.z);
        camera.setYRot(yaw);
        camera.setXRot(pitch);
        camera.setYHeadRot(yaw);
        camera.setOldPosAndRot();
        mc.setCameraEntity(camera);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
    }

    private static void shot(String name) {
        Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(new File(out, "cw_" + name + ".png"));
                result.add("shot " + name);
            } catch (Exception e) {
                result.add("screenshot " + name + " failed: " + e);
            }
        });
    }

    private CapitalShots() {}
}
