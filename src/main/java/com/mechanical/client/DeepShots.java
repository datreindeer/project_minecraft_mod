package com.mechanical.client;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import com.mechanical.Mechanical;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Dev only (deep-world spike): with {@code deepshots.flag} in the game directory the client opens the world named on its
 * first line and runs the rest as a script, one step per line: {@code out <folder>}, {@code cmd <command>} (as the server),
 * {@code tp x y z yaw pitch}, {@code wait <ticks>}, {@code dark on|off} (CaveDarkness), {@code shot <name>} (deep_<name>.png),
 * {@code stats <label>} (sections drawn and FPS into the result), then quits
 * and writes deep_result.txt.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class DeepShots {
    private static List<String> script;
    private static int line = 1, wait, startTicks, openTicks;
    private static boolean opened, done;
    private static File out;
    private static final List<String> result = new ArrayList<>();

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        if (done) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            if (script == null) {
                File flag = new File(mc.gameDirectory, "deepshots.flag");
                if (!flag.exists()) {
                    done = true;
                    return;
                }
                script = Files.readAllLines(flag.toPath());
            }
            if (!opened) {
                if (mc.gui.screen() instanceof TitleScreen) {
                    mc.createWorldOpenFlows().openWorld(script.get(0).trim(), () -> {});
                    opened = true;
                }
                return;
            }
            if (mc.player == null || mc.getSingleplayerServer() == null) {
                skipExperimentalWarning(mc);
                if (++openTicks > 20 * 180) finish(mc); // never hang on a screen nobody will click
                return;
            }
            if (startTicks++ < 100) {
                mc.options.pauseOnLostFocus = false;
                if (mc.gui.screen() != null) mc.gui.setScreen(null);
                return;
            }
            if (startTicks == 102) {
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                mc.options.setCameraType(CameraType.FIRST_PERSON);
            }
            if (wait > 0) {
                wait--;
                return;
            }
            while (line < script.size()) {
                String[] a = script.get(line++).trim().split(" ", 2);
                if (a[0].isEmpty() || a[0].startsWith("#")) continue;
                String arg = a.length > 1 ? a[1] : "";
                switch (a[0]) {
                    case "out" -> { out = new File(arg); out.mkdirs(); }
                    case "cmd" -> mc.getSingleplayerServer().execute(() -> cmd(arg));
                    case "tp" -> {
                        String[] p = arg.split(" ");
                        mc.getSingleplayerServer().execute(() -> {
                            ServerPlayer pl = player();
                            pl.teleportTo(pl.level(), Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]), java.util.Set.of(),
                                    Float.parseFloat(p[3]), Float.parseFloat(p[4]), true);
                        });
                    }
                    case "wait" -> { wait = Integer.parseInt(arg); return; }
                    case "dark" -> CaveDarkness.harnessOff = arg.equals("off");
                    case "shot" -> { shot(mc, arg); wait = 5; return; }
                    case "stats" -> result.add("stats " + arg + ": sections " + mc.levelExtractor.countRenderedSections() + ", fps " + mc.getFps()
                            + ", at " + mc.player.blockPosition());
                    default -> result.add("unknown step: " + a[0]);
                }
            }
            finish(mc);
        } catch (Exception e) {
            result.add("error: " + e);
            finish(mc);
        }
    }

    /** "Worlds using Experimental Settings are not supported": press "I Know What I'm Doing!" (nobody is there to). */
    private static void skipExperimentalWarning(Minecraft mc) {
        if (mc.gui.screen() == null) return;
        for (var c : mc.gui.screen().children())
            if (c instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                    && t.getKey().equals("selectWorld.backupJoinSkipButton")) {
                result.add("pressed: " + t.getKey());
                b.onPress(new net.minecraft.client.input.KeyEvent(257, 0, 0));
                return;
            }
    }

    private static void finish(Minecraft mc) {
        done = true;
        try {
            if (out != null) Files.write(new File(out, "deep_result.txt").toPath(), result);
        } catch (Exception ignored) {}
        mc.stop();
    }

    private static ServerPlayer player() {
        return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0);
    }

    private static void cmd(String c) {
        ServerPlayer p = player();
        var server = p.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
    }

    private static void shot(Minecraft mc, String name) {
        result.add("shot " + name + " at " + mc.player.blockPosition() + " biome " + mc.level.getBiome(mc.player.blockPosition()).getRegisteredName());
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(new File(out, "deep_" + name + ".png"));
            } catch (Exception e) {
                result.add("screenshot " + name + " failed: " + e);
            }
        });
    }

    private DeepShots() {}
}
