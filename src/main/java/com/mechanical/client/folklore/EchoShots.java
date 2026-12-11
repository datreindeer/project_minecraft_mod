package com.mechanical.client.folklore;

import java.io.File;
import java.nio.file.Files;
import java.util.Comparator;
import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.folklore.Echo;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Dev only: with {@code echoshots.flag} in the game directory (line 1: output folder, line 2: seed), the client makes a
 * fresh world "EchoShots", lays a short stretch of ruined wall at dusk, sets an Echo on it and screenshots him to
 * echo_&lt;name&gt;.png (the camera a spectator, whom he ignores; last he walks along it), then quits. Does nothing without the flag.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class EchoShots {
    private record View(String name, double x, double y, double z, double tx, double ty, double tz) {}

    private static int stage = -1, ticks, view;
    private static long seed;
    private static File out;
    private static List<View> views = List.of();
    private static Echo echo;
    private static double walkZ;
    private static final String WORLD = "EchoShots";

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (stage == -1) {
                File flag = new File(mc.gameDirectory, "echoshots.flag");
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
                    mc.options.renderDistance().set(8);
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
            if (mc.gui.screen() != null) mc.gui.setScreen(null); // the spawn intro too: it is answered below
            if (stage == 1) {
                mc.options.pauseOnLostFocus = false;
                if (ticks < 60) return;
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.getWindow().setWindowed(1600, 900);
                server.executeBlocking(() -> {
                    if (!com.mechanical.people.SpawnIntro.confirm(player(), java.util.Collections.nCopies(com.mechanical.skills.Skill.values().length, 0)))
                        player().setData(com.mechanical.people.SpawnIntro.STATE, 2);
                    cmd("gamemode spectator @a");
                    cmd("time set 12700");
                    cmd("gamerule advance_time false");
                    cmd("gamerule advance_weather false");
                    cmd("gamerule spawn_mobs false");
                    cmd("weather clear");
                    views = stage(server.overworld());
                });
                stage = 2;
                view = 0;
                ticks = 0;
                server.execute(() -> go(views.get(0)));
                return;
            }
            if (views.get(view).name().equals("walk")) server.execute(EchoShots::walk);
            if (ticks < 140) return;
            shot(mc, views.get(view).name());
            view++;
            ticks = 0;
            if (view < views.size()) server.execute(() -> go(views.get(view)));
            else finish(mc);
        } catch (Exception e) {
            Mechanical.LOGGER.error("EchoShots", e);
            finish(mc);
        }
    }

    /** A ruined stretch of wall by the player, an Echo standing on its crown; the views of him. */
    private static List<View> stage(ServerLevel level) {
        BlockPos p = player().blockPosition();
        int x0 = p.getX() + 6, z0 = p.getZ();
        level.getChunk(x0 >> 4, z0 >> 4);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0, z0);
        for (int dz = -8; dz <= 8; dz++)
            for (int dx = -1; dx <= 1; dx++) {
                int top = y + 4 - (Math.abs(dz) > 6 && dx != 0 ? 1 : 0);
                for (int yy = y - 4; yy < top; yy++) {
                    var b = (dx * 7 + dz * 3 + yy) % 5 == 0 ? Blocks.MOSSY_STONE_BRICKS : (dx + dz + yy) % 7 == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS;
                    level.setBlock(new BlockPos(x0 + dx, yy, z0 + dz), b.defaultBlockState(), 2);
                }
                for (int yy = top; yy < top + 6; yy++) level.setBlock(new BlockPos(x0 + dx, yy, z0 + dz), Blocks.AIR.defaultBlockState(), 2);
            }
        // clear the trees on the cameras' side, so no trunk stands between them and him
        for (int dx = -14; dx <= -2; dx++)
            for (int dz = -10; dz <= 12; dz++)
                for (int yy = y + 1; yy < y + 16; yy++) level.setBlock(new BlockPos(x0 + dx, yy, z0 + dz), Blocks.AIR.defaultBlockState(), 2);
        double ex = x0 + 0.5, ey = y + 4, ez = z0 + 0.5;
        echo = Echo.ECHO.get().create(level, EntitySpawnReason.COMMAND);
        echo.snapTo(ex, ey, ez, 90, 0); // facing west, towards the camera side
        echo.setYHeadRot(70);
        echo.yBodyRot = 90;
        level.addFreshEntity(echo);
        walkZ = ez - 4;
        return List.of(
                new View("wall", ex - 12, ey + 0.6, ez + 8.5, ex, ey + 1.2, ez),
                new View("close", ex - 2.6, ey + 1.7, ez - 1.6, ex, ey + 1.2, ez),
                new View("walk", ex - 4.2, ey + 1.5, ez + 5.0, ex, ey + 1.0, ez + 3));
    }

    /** The last view: he walks south along the wall's crown, so his tails stream and his mist trails. */
    private static void walk() {
        walkZ += 0.05;
        echo.snapTo(echo.getX(), echo.getY(), walkZ, 0, 0);
        echo.setYHeadRot(0);
        echo.yBodyRot = 0;
    }

    private static void finish(Minecraft mc) {
        stage = -2;
        mc.stop();
    }

    private static ServerPlayer player() {
        return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0);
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
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(new File(out, "echo_" + name + ".png"));
            } catch (Exception e) {
                Mechanical.LOGGER.error("EchoShots " + name, e);
            }
        });
    }

    private EchoShots() {}
}
