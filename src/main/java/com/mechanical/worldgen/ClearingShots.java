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
 * Dev only: with {@code clearingshots.flag} in the game directory (line 1: output folder, line 2: seed), the client makes a
 * fresh world "ClearingShots" and screenshots The Wardens' Clearing from inside the ring (ground level by day, toward the
 * wall through the fog, a cairn, a post, dusk and night with the souls) to clearing_&lt;name&gt;.png, then quits.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class ClearingShots {
    /** where: "ring" a ring point out blocks from the wall looking along it, "wall" the same looking at the wall, "cairn" / "post" 6 blocks off one. */
    private record Shot(String name, String where, double out, int time) {}

    private static final List<Shot> SHOTS = List.of(new Shot("ground_day", "ring", 0, 6000), new Shot("wall_fog", "wall", 0, 6000),
            new Shot("cairn", "cairn", 0, 6000), new Shot("souls_dusk", "cairn", 0, 13500), new Shot("night", "ring", 0, 18000), new Shot("post", "post", 0, 6000));
    private static int stage = -1, ticks, shot;
    private static long seed;
    private static File out;
    private static final List<String> result = new ArrayList<>();
    private static final String WORLD = "ClearingShots";

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (stage == -1) {
                File flag = new File(mc.gameDirectory, "clearingshots.flag");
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
                    mc.options.renderDistance().set(10);
                    mc.options.simulationDistance().set(5);
                    mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                    mc.createWorldOpenFlows().createFreshLevel(WORLD,
                            new LevelSettings(WORLD, GameType.SURVIVAL, LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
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
                if (++ticks > 20 * 60 * 10) finish(mc); // time limit
                return;
            }
            ticks++;
            var server = mc.getSingleplayerServer();
            mc.options.pauseOnLostFocus = false;
            if (mc.gui.screen() != null) mc.gui.setScreen(null);
            if (stage == 1) {
                if (ticks < 60) return;
                mc.getWindow().setWindowed(1600, 900);
                server.executeBlocking(() -> {
                    player().setData(com.mechanical.people.SpawnIntro.STATE, 2);
                    for (String c : new String[] {"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "weather clear",
                            "effect give @a resistance infinite 4 true", "effect give @a saturation infinite 1 true", "gamemode creative"}) cmd(c);
                });
                stage = 2;
                ticks = 0;
                return;
            }
            Shot s = SHOTS.get(shot);
            if (ticks == 1) {
                boolean[] ok = {false};
                server.executeBlocking(() -> ok[0] = place(server.overworld(), s));
                if (!ok[0]) {
                    result.add("no spot for " + s.name());
                    shot++;
                    ticks = 0;
                    if (shot >= SHOTS.size()) finish(mc);
                    return;
                }
            }
            if (ticks == 2) {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            }
            if (ticks < (shot == 0 ? 220 : 160)) return;
            result.add("shot " + s.name() + " at " + mc.player.blockPosition().toShortString());
            Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
                try (image) {
                    image.writeToFile(new File(out, "clearing_" + s.name() + ".png"));
                } catch (Exception e) {
                    Mechanical.LOGGER.error("ClearingShots " + s.name(), e);
                }
            });
            shot++;
            ticks = 0;
            if (shot >= SHOTS.size()) finish(mc);
        } catch (Exception e) {
            Mechanical.LOGGER.error("ClearingShots", e);
            result.add("failed: " + e);
            finish(mc);
        }
    }

    private static boolean clearing(ServerLevel level, double x, double z) {
        level.getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
        return level.getBiome(new net.minecraft.core.BlockPos((int) Math.floor(x), y, (int) Math.floor(z))).is(ModBiomes.WARDENS_CLEARING)
                && level.getFluidState(new net.minecraft.core.BlockPos((int) Math.floor(x), y - 1, (int) Math.floor(z))).isEmpty();
    }

    private static boolean place(ServerLevel level, Shot s) {
        WardLine line = WardLine.of(level);
        if (line == null) return false;
        long n = 1;
        while (com.mechanical.BloodMoon.isBloodNight(level, n)) n++; // a plain night, not the mod's blood moon
        cmd("time set " + (s.time() >= 12000 ? n * 24000 + s.time() : s.time()));
        double px = 0, pz = 0, tx = 0, tz = 0;
        boolean found = false;
        boolean spot = s.where().equals("cairn");
        var spots = s.where().equals("post") ? WardensClearing.posts(line) : WardensClearing.cairns(line);
        for (var sp : spots) {
            double[] at = new double[4];
            line.nearest(sp.x(), sp.z(), at);
            double[] wp = line.point(at[0]);
            double l = Math.hypot(sp.x() - wp[0], sp.z() - wp[1]), ux = (sp.x() - wp[0]) / l, uz = (sp.z() - wp[1]) / l; // the wall's outward normal here
            if (!clearing(level, sp.x(), sp.z())) continue;
            // always the verified spot beside the first cairn (6 blocks off on the wall side); only the way the camera looks differs
            tx = sp.x();
            tz = sp.z();
            px = tx - ux * 6 + uz * 2;
            pz = tz - uz * 6 - ux * 2;
            if (s.where().equals("ring")) { // looking out across the ring
                tx = px + ux * 40;
                tz = pz + uz * 40;
            } else if (s.where().equals("wall")) { // back at the wall
                tx = px - ux * 40;
                tz = pz - uz * 40;
            }
            if (!clearing(level, px, pz) || !clearing(level, tx, tz)) continue;
            found = true;
            break;
        }
        if (!found) return false;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(px), (int) Math.floor(pz));
        double dx = tx - px, dz = tz - pz;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = spot ? 9 : 2;
        player().teleportTo(level, px, y, pz, java.util.Set.of(), yaw, pitch, true);
        result.add(s.name() + ": " + (int) line.distance(px, pz) + " blocks from the wall's line");
        if (s.name().equals("cairn") || s.name().equals("post")) { // what lives in the ring near here, and in which biome
            int seen = 0;
            for (var q : net.minecraft.core.BlockPos.betweenClosed((int) px - 48, y - 4, (int) pz - 48, (int) px + 48, y + 30, (int) pz + 48)) {
                var st = level.getBlockState(q);
                if ((st.is(net.minecraft.tags.BlockTags.LEAVES) || st.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)) && seen++ < 25)
                    result.add("living " + st.getBlock().builtInRegistryHolder().key().identifier() + " at " + q.toShortString() + " biome "
                            + level.getBiome(q).unwrapKey().map(k -> k.identifier().toString()).orElse("?") + " dist " + (int) line.distance(q.getX(), q.getZ()));
            }
        }
        return true;
    }

    private static void finish(Minecraft mc) {
        try {
            Files.write(new File(out, "clearing_result.txt").toPath(), result);
        } catch (Exception e) {
            Mechanical.LOGGER.error("ClearingShots result", e);
        }
        stage = -2;
        mc.stop();
    }

    private static ServerPlayer player() {
        return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0);
    }

    private static void cmd(String c) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
    }

    private ClearingShots() {}
}
