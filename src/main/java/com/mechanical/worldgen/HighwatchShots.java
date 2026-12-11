package com.mechanical.worldgen;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.mechanical.Mechanical;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
 * Dev only: with {@code highwatchshots.flag} in the game directory (line 1: output folder, line 2: seed, line 3: optional
 * shot names, default all; line 4: optional {@code spawn}), the client makes a fresh world "HighwatchShots", builds the Highwatch prototype in the forest
 * nearest the origin (entrance south), screenshots it to highwatch_&lt;name&gt;.png with notes in highwatch_result.txt,
 * and quits. In {@code spawn} mode nothing is built: it photographs the Highwatch and Ashford the new world made itself. In {@code ruins}
 * mode (same real world) it photographs one of each Warded Wood ruin instead, to &lt;kind&gt;.png. Does nothing without the flag.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class HighwatchShots {
    /** Camera eye and the point it looks at, absolute. */
    private record View(String name, double x, double y, double z, double tx, double ty, double tz) {}

    private static int stage = -1, ticks, view;
    private static long seed;
    private static boolean spawn, ruins;
    private static File out;
    private static List<String> only = List.of();
    private static final List<View> views = new ArrayList<>();
    private static final List<String> result = new ArrayList<>();
    private static String WORLD = "HighwatchShots";

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (stage == -1) {
                File flag = new File(mc.gameDirectory, "highwatchshots.flag");
                if (!flag.exists()) {
                    stage = -2;
                    return;
                }
                List<String> lines = Files.readAllLines(flag.toPath());
                out = new File(lines.get(0).trim());
                out.mkdirs();
                seed = Long.parseLong(lines.get(1).trim());
                if (lines.size() > 2 && !lines.get(2).isBlank()) only = List.of(lines.get(2).trim().split("\\s+"));
                ruins = lines.size() > 3 && lines.get(3).trim().equals("ruins");
                spawn = ruins || lines.size() > 3 && lines.get(3).trim().equals("spawn");
                if (spawn) WORLD = "HighwatchWorld"; // not *Shots: SpawnMonument.builtByItself skips those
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
                    // a real new world holds the player in the intro until it is answered: answer it (no points), else just mark it done
                    if (!com.mechanical.people.SpawnIntro.confirm(player(), java.util.Collections.nCopies(com.mechanical.skills.Skill.values().length, 0)))
                        player().setData(com.mechanical.people.SpawnIntro.STATE, 2);
                    cmd("gamemode spectator @a");
                    cmd("time set 6000");
                    cmd("gamerule advance_time false");
                    cmd("gamerule advance_weather false");
                    cmd("gamerule spawn_mobs false");
                    cmd("weather clear");
                    long t = System.currentTimeMillis();
                    build(server.overworld());
                    result.add("building took " + (System.currentTimeMillis() - t) + " ms");
                });
                stage = 2;
                view = 0;
                ticks = 0;
                if (views.isEmpty()) finish(mc);
                else server.execute(() -> go(views.get(0)));
                return;
            }
            if (mc.gui.screen() != null) mc.gui.setScreen(null);
            if (ticks == 160) server.execute(() -> go(views.get(view)));
            if (ticks < (views.get(view).name().equals("ash_aerial") || ruins ? 560 : 260)) return; // far off: let its chunks load
            shot(mc, views.get(view).name());
            view++;
            ticks = 0;
            if (view < views.size()) server.execute(() -> go(views.get(view)));
            else finish(mc);
        } catch (Exception e) {
            Mechanical.LOGGER.error("HighwatchShots", e);
            result.add("failed: " + e);
            finish(mc);
        }
    }

    private static void build(ServerLevel level) {
        Highwatch.Plan p;
        BlockPos c;
        RoadNetwork roads = spawn ? Trails.network(level, level.getChunkSource().getGenerator()) : null;
        if (ruins) {
            ruins(level, roads);
            return;
        }
        if (spawn) { // the world built it at its start (SpawnMonument.establish): the same plan, nothing built here
            RoadNetwork.Inner in = roads.inner().orElseThrow();
            BlockPos s = in.anchors().spawn();
            p = Highwatch.plan(level, s.getX(), s.getZ(), in.entrance(), new double[0], in.tower(), java.util.Set.of());
            c = level.getRespawnData().pos();
        } else {
            BlockPos forest = SpawnMonument.forestNear(level, BlockPos.ZERO, 800);
            BlockPos at = forest == null ? null : SpawnMonument.site(level, forest, q -> SpawnMonument.forestAround(level, q, true));
            if (at == null) at = SpawnMonument.site(level, level.getRespawnData().pos());
            p = Highwatch.plan(level, at.getX(), at.getZ(), Direction.SOUTH, new double[0], Double.NaN, java.util.Set.of());
            c = Highwatch.build(level, p);
        }
        result.add("highwatch at " + c.toShortString() + " fall " + (int) p.fall() + " high " + (int) p.high() + " tongue " + p.tongue());
        // what stands in the glade that is neither stone, plant nor ground: for the review
        java.util.Map<String, Integer> odd = new java.util.TreeMap<>();
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-30, 0, -30), c.offset(30, 14, 30))) {
            var st = level.getBlockState(q);
            if (st.isAir() || st.is(net.minecraft.tags.BlockTags.LEAVES) || st.is(net.minecraft.tags.BlockTags.DIRT) || st.canBeReplaced()) continue;
            String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()).toString();
            if (id.contains("dolomite") || id.startsWith("mechanical:spirit")) continue;
            odd.merge(id, 1, Integer::sum);
        }
        result.add("blocks in the glade: " + odd);
        double cx = c.getX() + 0.5, cz = c.getZ() + 0.5, y0 = c.getY();
        double[] f = Highwatch.dir(p.high()), br = Highwatch.dir(p.fall()), e = Highwatch.dir(p.gate()), hi = Highwatch.dir(p.high());
        // wide, from off the debris side, a little above: the tower and the tongue together
        double[] o = Highwatch.dir(p.high() + 62);
        add("overview", cx + o[0] * 27, y0 + 17, cz + o[1] * 27, cx + f[0] * 9, y0 + 5, cz + f[1] * 9);
        add("entrance", cx + e[0] * 22 + e[1] * 3, ground(level, cx + e[0] * 22, cz + e[1] * 22) + 2.5, cz + e[1] * 22 - e[0] * 3, cx + e[0] * 8, y0 + 4, cz + e[1] * 8);
        add("inside_up", cx + e[0] * 4.5, y0 + 1.62, cz + e[1] * 4.5, cx + hi[0] * 7, y0 + 15, cz + hi[1] * 7);
        List<int[]> t = Highwatch.treads(p);
        int[] top = t.get(t.size() - 1);
        add("stair_top", cx + top[0], y0 + top[1] + 1.62 - 1 + 0.5, cz + top[2], cx + br[0] * 60, y0 + 4, cz + br[1] * 60);
        int[] mid0 = t.get(t.size() / 2);
        add("stair", cx - mid0[0] * 0.7, y0 + 1.62, cz - mid0[2] * 0.7, cx + mid0[0], y0 + 6, cz + mid0[2]);
        double mid = Highwatch.RO + p.tongue() * 0.5;
        double[] side = {-f[1], f[0]};
        add("debris", cx + f[0] * mid + side[0] * 13, Math.max(y0, ground(level, cx + f[0] * mid + side[0] * 13, cz + f[1] * mid + side[1] * 13)) + 5,
                cz + f[1] * mid + side[1] * 13, cx + f[0] * mid, y0 - 1, cz + f[1] * mid);
        BlockPos basket = null;
        for (BlockPos q : BlockPos.betweenClosed(c.offset(-48, -8, -48), c.offset(48, 12, 48)))
            if (level.getBlockState(q).is(Highwatch.BEACON_BASKET.get())) basket = q.immutable();
        if (basket != null) add("basket", basket.getX() + 0.5 + side[0] * 4 - f[0] * 2, basket.getY() + 2.6, basket.getZ() + 0.5 + side[1] * 4 - f[1] * 2,
                basket.getX() + 0.5, basket.getY() + 0.3, basket.getZ() + 0.5);
        double[] tl = Highwatch.dir(p.high() + 180);
        add("treeline", cx + tl[0] * 36, y0 + 18, cz + tl[1] * 36, cx, y0 + 6, cz);
        add("aerial", cx - f[0] * 22, y0 + 58, cz - f[1] * 22, cx + f[0] * 8, y0, cz + f[1] * 8);
        if (spawn) ashford(level, roads);
    }

    /** Views of the Ashford the world built (AshfordTown.establish): air, a street, the square and chapel, the well, road 3's gap. */
    private static void ashford(ServerLevel level, RoadNetwork net) {
        AshfordTown.Layout plan = AshfordTown.plan(net).orElse(null);
        if (plan == null) {
            result.add("no Ashford in this seed");
            return;
        }
        double cx = plan.cx() + 0.5, cz = plan.cz() + 0.5;
        int cy = ground(level, cx + 4, cz + 4);
        result.add("ashford at " + plan.cx() + "," + plan.cz() + " ground " + cy + " gates " + plan.gates().stream().map(g -> g[0] + "," + g[1]).toList());
        add("ash_aerial", cx - 72, cy + 93.6, cz + 84, cx, cy, cz);
        int[] g = plan.gates().getFirst();
        double mx = g[0] + (cx - g[0]) * 0.55, mz = g[1] + (cz - g[1]) * 0.55;
        add("ash_street", mx, ground(level, mx, mz) + 4.1, mz, cx, cy + 3.6, cz);
        AshfordTown.Plot chapel = plan.plots().stream().filter(q -> q.kind() == AshfordTown.Kind.CHAPEL).findFirst().orElseThrow();
        Direction f = chapel.front(); // faces the square, so the chapel lies toward -f
        int r = AshfordTown.SQUARE_R;
        add("ash_square", cx + f.getStepX() * (r + 1), cy + 4.6, cz + f.getStepZ() * (r + 1), chapel.x() + 0.5, cy + 8, chapel.z() + 0.5);
        Direction side = f.getClockWise();
        add("ash_chapel_front", cx - f.getStepX() * 6 + side.getStepX() * 7, cy + 2.5, cz - f.getStepZ() * 6 + side.getStepZ() * 7,
                cx - f.getStepX() * 15, cy + 0.5, cz - f.getStepZ() * 15);
        add("ash_well", cx + f.getStepX() * 5 + side.getStepX() * 3, cy + 3.5, cz + f.getStepZ() * 5 + side.getStepZ() * 3, cx, cy + 1, cz);
        double d = Math.hypot(g[0] - cx, g[1] - cz), ux = (g[0] - cx) / d, uz = (g[1] - cz) / d;
        int gy = ground(level, g[0], g[1]);
        add("ash_gap", g[0] + ux * 16 - uz * 4, gy + 5, g[1] + uz * 16 + ux * 4, g[0] - ux * 6, gy, g[1] - uz * 6);
        result.add("chapel at " + chapel.x() + "," + chapel.z() + " front " + f + ", gap " + g[0] + "," + g[1] + " (" + gy + ")");
    }

    /** One view of each kind of Warded Wood ruin the world built or will build as its chunks load, the lodge's map table close. */
    private static void ruins(ServerLevel level, RoadNetwork net) {
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (WardRuins.Site s : WardRuins.plan(net)) {
            String n = switch (s.kind()) { case BARRACKS -> "barracks"; case LODGE -> "lodge"; case GRAVEYARD -> "graveyard"; };
            result.add(n + " at " + s.x() + "," + s.z() + " front " + s.front());
            if (!seen.add(n)) continue;
            look(level, n, s.x(), s.z(), s.front(), 22, 12);
            if (s.kind() != WardRuins.Kind.LODGE) continue;
            for (BlockPos q : BlockPos.betweenClosed(s.x() - 20, ground(level, s.x(), s.z()) - 6, s.z() - 20, s.x() + 20, ground(level, s.x(), s.z()) + 8, s.z() + 20))
                if (level.getBlockState(q).is(WardRuins.MAP_TABLE.get())) {
                    Direction d = s.front().getClockWise();
                    add("lodge_map", q.getX() + 0.5 + d.getStepX() * 3 + s.front().getStepX() * 2, q.getY() + 2.8, q.getZ() + 0.5 + d.getStepZ() * 3 + s.front().getStepZ() * 2,
                            q.getX() + 0.5, q.getY() + 0.8, q.getZ() + 0.5);
                    result.add("map table at " + q.toShortString());
                    break;
                }
        }
        for (WardRoadside.Site s : WardRoadside.sites(net)) {
            String n = s.kind() == WardRoadside.Kind.SHRINE ? "shrine" : "waystation";
            result.add(n + " at " + s.x() + "," + s.z() + " facing " + s.facing());
            if (seen.add(n)) look(level, n, s.x(), s.z(), s.facing(), 18, 9);
        }
        for (WardLandRuins.Site s : WardLandRuins.plan(net)) {
            String n = s.kind().name().toLowerCase(java.util.Locale.ROOT);
            result.add(n + " at " + s.x() + "," + s.z() + " facing " + s.facing());
            if (seen.add(n)) look(level, n, s.x(), s.z(), s.facing(), s.kind() == WardLandRuins.Kind.QUARRY ? 26 : 20, s.kind() == WardLandRuins.Kind.QUARRY ? 18 : 10);
        }
        WardLine line = WardLine.of(net);
        for (RoadNetwork.Road r : net.inner().map(RoadNetwork.Inner::roads).orElse(List.of()))
            for (StoneBridge.Plan p : r.bridges()) {
                if (!OldBridge.old(line, r, p)) continue;
                BlockPos m = p.at(p.length() / 2, 0, 0);
                result.add("old bridge at " + m.getX() + "," + m.getZ() + " length " + p.length());
                if (!seen.add("old_bridge")) continue;
                Direction side = Direction.fromAxisAndDirection(p.axis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X, Direction.AxisDirection.POSITIVE);
                look(level, "old_bridge", m.getX(), m.getZ(), side, 20, 6); // its middle: the deck over the water
            }
    }

    /**
     * A view of x,z's middle from about {@code dist} out, {@code up} over the ground: the first bearing (from the front round)
     * and height whose eye is in the open and sees the middle without leaves or trunks in the way; else the front one.
     */
    private static void look(ServerLevel level, String name, int x, int z, Direction front, double dist, double up) {
        int gy = ground(level, x + 0.5, z + 0.5);
        net.minecraft.world.phys.Vec3 at = new net.minecraft.world.phys.Vec3(x + 0.5, gy + 1.5, z + 0.5);
        double a0 = Math.atan2(front.getStepZ(), front.getStepX()) + 0.33;
        for (double lift : new double[] {0, 6, 12})
            for (int k = 0; k < 24; k++) {
                double a = a0 + (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * Math.PI / 12, ex = x + 0.5 + Math.cos(a) * dist, ez = z + 0.5 + Math.sin(a) * dist;
                net.minecraft.world.phys.Vec3 eye = new net.minecraft.world.phys.Vec3(ex, Math.max(gy, ground(level, ex, ez)) + up + lift, ez);
                if (!level.getBlockState(BlockPos.containing(eye)).isAir()) continue;
                var hit = level.clip(new net.minecraft.world.level.ClipContext(eye, at, net.minecraft.world.level.ClipContext.Block.VISUAL,
                        net.minecraft.world.level.ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
                if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS && hit.getLocation().distanceTo(at) > dist * 0.45) continue;
                add(name, eye.x, eye.y, eye.z, at.x, at.y, at.z);
                return;
            }
        Direction side = front.getClockWise();
        double ex = x + 0.5 + front.getStepX() * dist + side.getStepX() * dist * 0.35, ez = z + 0.5 + front.getStepZ() * dist + side.getStepZ() * dist * 0.35;
        add(name, ex, Math.max(gy, ground(level, ex, ez)) + up, ez, at.x, at.y, at.z);
        result.add(name + ": no clear view found, front view");
    }

    private static void add(String name, double x, double y, double z, double tx, double ty, double tz) {
        if (only.isEmpty() || only.contains(name)) views.add(new View(name, x, y, z, tx, ty, tz));
    }

    private static void finish(Minecraft mc) {
        try {
            Files.write(new File(out, "highwatch_result.txt").toPath(), result);
        } catch (Exception e) {
            Mechanical.LOGGER.error("HighwatchShots result", e);
        }
        stage = -2;
        mc.stop();
    }

    private static ServerPlayer player() {
        return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0);
    }

    private static int ground(ServerLevel level, double x, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        level.getChunk(bx >> 4, bz >> 4);
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
    }

    private static void go(View v) {
        ServerPlayer p = player();
        double dx = v.tx - v.x, dz = v.tz - v.z, dy = v.ty - v.y;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        p.teleportTo(p.level(), v.x, v.y - 1.62, v.z, java.util.Set.of(), yaw, pitch, true);
    }

    private static void cmd(String c) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
    }

    private static void shot(Minecraft mc, String name) {
        result.add("shot " + name + " at " + mc.player.blockPosition().toShortString());
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(new File(out, (ruins ? "" : "highwatch_") + name + ".png"));
            } catch (Exception e) {
                Mechanical.LOGGER.error("HighwatchShots " + name, e);
            }
        });
    }

    private HighwatchShots() {}
}
