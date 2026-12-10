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
 * Dev only: with {@code ashfordshots.flag} in the game directory (line 1: output folder, line 2: seed, line 3: optional
 * house seed, line 4: optional "w d" size), the client makes a fresh world, builds one burnt Ashford house
 * ({@link AshfordHouse}, front to the north) 45 blocks east of the spawn, screenshots it from outside, from above, from
 * inside and with its chest open to ashford_&lt;name&gt;.png (notes in ashford_result.txt), and quits.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class AshfordShots {
    /** Camera at c + (dx, up, dz) over the floor, looking at c + (tx, tup, tz). */
    private record View(String name, double dx, double up, double dz, double tx, double tup, double tz) {}

    private static int stage = -1, ticks, view;
    private static long seed, houseSeed = 7;
    private static int width = 9, depth = 7;
    private static File out;
    private static BlockPos c;
    private static AshfordHouse.Built built;
    private static final List<View> views = new ArrayList<>();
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
                if (lines.size() > 2 && !lines.get(2).isBlank()) houseSeed = Long.parseLong(lines.get(2).trim());
                if (lines.size() > 3 && !lines.get(3).isBlank()) {
                    String[] wd = lines.get(3).trim().split("\\s+");
                    width = Integer.parseInt(wd[0]);
                    depth = Integer.parseInt(wd[1]);
                }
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
                    cmd("time set 5500");
                    cmd("gamerule advance_time false");
                    cmd("gamerule advance_weather false");
                    cmd("gamerule spawn_mobs false");
                    cmd("weather clear");
                    var level = server.overworld();
                    BlockPos spawn = level.getRespawnData().pos();
                    int x = spawn.getX() + 45, z = spawn.getZ();
                    level.getChunk(x >> 4, z >> 4);
                    // the city will stand in its own clearing: no forest round the house to hide it from the cameras
                    for (int dx = -26; dx <= 26; dx++)
                        for (int dz = -26; dz <= 26; dz++) {
                            level.getChunk((x + dx) >> 4, (z + dz) >> 4);
                            for (int y = 140; y > 40; y--) {
                                BlockPos q = new BlockPos(x + dx, y, z + dz);
                                var st = level.getBlockState(q);
                                if (st.is(net.minecraft.tags.BlockTags.LOGS) || st.is(net.minecraft.tags.BlockTags.LEAVES))
                                    level.setBlock(q, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                            }
                        }
                    BlockPos g = Waystones.ground(level, x, z);
                    long t = System.currentTimeMillis();
                    built = AshfordHouse.build(level, g, width, depth, Direction.NORTH, houseSeed);
                    c = built.origin();
                    result.add("house " + width + "x" + depth + " seed " + houseSeed + " at " + c.toShortString() + ", chest " + built.chest().toShortString()
                            + " (" + (System.currentTimeMillis() - t) + " ms)");
                });
                double hw = width / 2.0, hd = depth / 2.0;
                views.add(new View("front", -hw - 2, 3, -hd - 11, 0, 2, 0));
                views.add(new View("collapse", hw + 10, 3.5, hd + 6, 0, 1.5, 0));
                views.add(new View("aerial", hw + 4, 15, -hd - 9, 0, 0, 0.5));
                views.add(new View("inside", 0, 0, -(depth / 2) - 0.2, hw - 2, 0.3, hd - 1.5));
                views.add(new View("chest", 0, 0, 0, 0, 0, 0));
                stage = 2;
                view = 0;
                ticks = 0;
                server.execute(() -> go(views.get(0)));
                return;
            }
            boolean chest = views.get(view).name().equals("chest");
            if (!chest && mc.gui.screen() != null) mc.gui.setScreen(null);
            int wait = view == 0 ? 240 : 70;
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
            Files.write(new File(out, "ashford_result.txt").toPath(), result);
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
        var level = p.level();
        if (v.name.equals("chest")) {
            // stand before the chest, looking down at it, and open it as this player would
            BlockPos ch = built.chest();
            p.teleportTo(level, ch.getX() - 1.5, ch.getY(), ch.getZ() + 0.5, java.util.Set.of(), -90, 35, true);
            if (level.getBlockEntity(ch) instanceof AshfordChest.Entity e) e.open(p);
            result.add("chest opened: " + (level.getBlockEntity(ch) instanceof AshfordChest.Entity));
            return;
        }
        double bx = c.getX() + 0.5 + v.dx, bz = c.getZ() + 0.5 + v.dz, by = c.getY() + v.up;
        double tx = c.getX() + 0.5 + v.tx, ty = c.getY() + v.tup, tz = c.getZ() + 0.5 + v.tz;
        double dx = tx - bx, dz = tz - bz, dy = ty - (by + 1.62);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        p.teleportTo(level, bx, by, bz, java.util.Set.of(), yaw, pitch, true);
    }

    private static void cmd(String command) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    private static void shot(Minecraft mc, String name) {
        result.add("shot " + name + " at " + mc.player.blockPosition().toShortString());
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(new File(out, "ashford_" + name + ".png"));
            } catch (Exception e) {
                Mechanical.LOGGER.error("AshfordShots " + name, e);
            }
        });
    }

    private AshfordShots() {}
}
