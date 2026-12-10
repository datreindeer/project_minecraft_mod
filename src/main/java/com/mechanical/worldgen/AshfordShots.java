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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Dev only: with {@code ashfordshots.flag} in the game directory (line 1: output folder, line 2: seed), the client makes a
 * fresh world, builds the whole town of Ashford at the seed's site ({@link AshfordTown}; 200 east of the spawn if the seed
 * has none), screenshots it from the air, down a main street, across the square to the chapel, inside the chapel and
 * inside a townhouse to town_&lt;name&gt;.png (notes in town_result.txt), and quits.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class AshfordShots {
    /** Camera (feet) at x, y, z looking at tx, ty, tz. */
    private record View(String name, double x, double y, double z, double tx, double ty, double tz) {}

    private static int stage = -1, ticks, view;
    private static long seed;
    private static File out;
    private static final List<View> views = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final List<String> result = new ArrayList<>();
    private static final String WORLD = "AshfordShots";

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (stage == -1) {
                File flag = new File(mc.gameDirectory, "ashfordshots.flag");
                if (!flag.exists()) {
                    stage = -2;
                    return;
                }
                List<String> lines = Files.readAllLines(flag.toPath());
                out = new File(lines.get(0).trim());
                out.mkdirs();
                seed = Long.parseLong(lines.get(1).trim());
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
                if (mc.gui.screen() != null) for (var ch : mc.gui.screen().children())
                    if (ch instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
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
                    cmd("time set 6000");
                    cmd("gamerule advance_time false");
                    cmd("gamerule advance_weather false");
                    cmd("gamerule spawn_mobs false");
                    cmd("weather clear");
                    var level = server.overworld();
                    long t = System.currentTimeMillis();
                    RoadNetwork roads = Trails.network(level, level.getChunkSource().getGenerator());
                    AshfordTown.Layout plan = roads == null ? null : AshfordTown.plan(roads).orElse(null);
                    if (plan == null) {
                        BlockPos spawn = level.getRespawnData().pos();
                        plan = AshfordTown.plan(seed, spawn.getX() + 200, spawn.getZ(), List.of());
                        result.add("no site for this seed: built 200 east of the spawn");
                    }
                    AshfordTown.Built b = AshfordTown.build(level, plan);
                    BlockPos c = b.centre();
                    result.add("town at " + c.toShortString() + ": " + b.buildings() + " buildings, " + b.chests() + " chests, gates "
                            + plan.gates().stream().map(g -> g[0] + "," + g[1]).toList() + " (" + (System.currentTimeMillis() - t) + " ms)");
                    for (AshfordTown.Plot pl : plan.plots()) result.add("  " + pl.kind() + " " + pl.w() + "x" + pl.d() + " at " + pl.x() + "," + pl.z() + " facing " + pl.front() + " chests " + pl.chests());
                    double cx = c.getX() + 0.5, cy = c.getY(), cz = c.getZ() + 0.5;
                    views.add(new View("aerial", cx - 72, cy + 92, cz + 84, cx, cy, cz));
                    views.add(new View("aerial2", cx + 80, cy + 70, cz - 70, cx, cy, cz));
                    int[] g = plan.gates().getFirst();
                    int gy = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, g[0], g[1]);
                    double gx = g[0] + 0.5 + (cx - g[0]) * 0.08, gz = g[1] + 0.5 + (cz - g[1]) * 0.08;
                    views.add(new View("street", gx, gy + 1.5, gz, cx, cy + 3, cz));
                    double mx = g[0] + (cx - g[0]) * 0.55, mz = g[1] + (cz - g[1]) * 0.55;
                    views.add(new View("street2", mx, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) mx, (int) mz) + 2.5, mz, cx, cy + 2, cz));
                    AshfordTown.Plot chapel = plan.plots().stream().filter(pl -> pl.kind() == AshfordTown.Kind.CHAPEL).findFirst().orElseThrow();
                    Direction f = chapel.front(); // faces the square
                    views.add(new View("square", cx + f.getStepX() * (AshfordTown.SQUARE_R + 1), cy + 3, cz + f.getStepZ() * (AshfordTown.SQUARE_R + 1),
                            chapel.x() + 0.5, cy + 8, chapel.z() + 0.5));
                    int cf = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, chapel.x(), chapel.z());
                    double dx = chapel.x() + 0.5 + f.getStepX() * (chapel.d() / 2 - 2), dz = chapel.z() + 0.5 + f.getStepZ() * (chapel.d() / 2 - 2);
                    views.add(new View("chapel_inside", dx, cy + 2.5, dz, chapel.x() + 0.5 - f.getStepX() * 11, cy + 1, chapel.z() + 0.5 - f.getStepZ() * 11));
                    AshfordTown.Plot house = plan.plots().stream().filter(pl -> pl.kind() == AshfordTown.Kind.TOWNHOUSE).findFirst()
                            .orElse(plan.plots().get(plan.plots().size() / 2));
                    Direction hf = house.front();
                    int hy = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, house.x(), house.z());
                    views.add(new View("interior", house.x() + 0.5 + hf.getStepX() * (house.d() / 2.0 + 3), cy + 3.2, house.z() + 0.5 + hf.getStepZ() * (house.d() / 2.0 + 3),
                            house.x() + 0.5 - hf.getStepX() * 2, cy + 0.5, house.z() + 0.5 - hf.getStepZ() * 2));
                    result.add("chapel at " + chapel.x() + "," + chapel.z() + " (" + cf + "), interior " + house.kind() + " at " + house.x() + "," + house.z() + " (" + hy + ")");
                });
                stage = 2;
                view = 0;
                ticks = 0;
                server.execute(() -> go(views.get(0)));
                return;
            }
            if (mc.gui.screen() != null) mc.gui.setScreen(null);
            int wait = view == 0 ? 400 : 160;
            if (ticks < wait) return;
            shot(mc, views.get(view).name());
            view++;
            ticks = 0;
            if (view < views.size()) server.execute(() -> go(views.get(view)));
            else finish(mc);
        } catch (Exception e) {
            Mechanical.LOGGER.error("AshfordShots", e);
            result.add("failed: " + e);
            finish(mc);
        }
    }

    private static void finish(Minecraft mc) {
        try {
            Files.write(new File(out, "town_result.txt").toPath(), result);
        } catch (Exception e) {
            Mechanical.LOGGER.error("AshfordShots result", e);
        }
        stage = -2;
        mc.stop();
    }

    private static ServerPlayer player() {
        return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0);
    }

    private static void go(View v) {
        ServerPlayer p = player();
        double dx = v.tx - v.x, dz = v.tz - v.z, dy = v.ty - (v.y + 1.62);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        p.teleportTo(p.level(), v.x, v.y, v.z, java.util.Set.of(), yaw, pitch, true);
    }

    private static void cmd(String command) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static void shot(Minecraft mc, String name) {
        result.add("shot " + name + " at " + mc.player.blockPosition().toShortString());
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(new File(out, "town_" + name + ".png"));
            } catch (Exception e) {
                Mechanical.LOGGER.error("AshfordShots " + name, e);
            }
        });
    }

    private AshfordShots() {}
}
