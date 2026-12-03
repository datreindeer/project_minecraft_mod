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
 * {@code tp x y z yaw pitch}, {@code tpspawn dx dy dz yaw pitch} (from the world spawn, flying), {@code wait <ticks>}, {@code dark on|off} (CaveDarkness), {@code shot <name>} (deep_<name>.png),
 * {@code stats <label>} (sections drawn and FPS into the result), {@code map} / {@code close} (open the map, close any
 * screen), {@code intro next|pts A=1,B=2|confirm} (the first-arrival screen), {@code talk} (right-click the nearest mob), {@code hud on|off}, {@code camera first|back|front}, {@code select <slot>},
 * {@code inv} (the inventory screen), {@code wear <SLOT> <item>} (an accessory slot), {@code walk <tag> x y z [speed]} (mobs with that tag walk there), then quits. A first line {@code new <name> <seed>} makes a fresh
 * normal world instead of opening one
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
                if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) mc.gui.setScreen(new TitleScreen());
                if (mc.gui.screen() instanceof TitleScreen) {
                    String[] first = script.get(0).trim().split(" ");
                    if (first[0].equals("new")) fresh(mc, first[1], Long.parseLong(first[2]));
                    else mc.createWorldOpenFlows().openWorld(script.get(0).trim(), () -> {});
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
                    case "tpspawn" -> { // tp relative to the world spawn, flying
                        String[] p = arg.split(" ");
                        mc.getSingleplayerServer().execute(() -> {
                            ServerPlayer pl = player();
                            var at = pl.level().getServer().overworld().getRespawnData().pos();
                            pl.getAbilities().flying = true;
                            pl.onUpdateAbilities();
                            pl.teleportTo(pl.level().getServer().overworld(), at.getX() + 0.5 + Double.parseDouble(p[0]), at.getY() + Double.parseDouble(p[1]),
                                    at.getZ() + 0.5 + Double.parseDouble(p[2]), java.util.Set.of(), Float.parseFloat(p[3]), Float.parseFloat(p[4]), true);
                        });
                    }
                    case "tpstructure" -> { // tpstructure <id> dx dy dz yaw pitch: from the middle of the nearest such structure, dy over its ground
                        String[] p = arg.split(" ");
                        mc.getSingleplayerServer().execute(() -> {
                            ServerPlayer pl = player();
                            var level = pl.level();
                            var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.STRUCTURE, net.minecraft.resources.Identifier.parse(p[0]));
                            var set = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).get(key)
                                    .map(net.minecraft.core.HolderSet::direct).orElse(null);
                            var found = set == null ? null : level.getChunkSource().getGenerator().findNearestMapStructure(level, set, pl.blockPosition(), 150, false);
                            if (found == null) {
                                result.add("no structure " + p[0] + " near " + pl.blockPosition());
                                return;
                            }
                            var start = level.structureManager().getStartForStructure(found.getSecond().value(),
                                    level.getChunk(found.getFirst()));
                            var c = start != null && start.isValid() ? start.getBoundingBox().getCenter() : found.getFirst();
                            level.getChunk(c);
                            int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, c.getX(), c.getZ());
                            result.add("structure " + p[0] + " at " + c.getX() + " " + ground + " " + c.getZ());
                            pl.getAbilities().flying = true;
                            pl.onUpdateAbilities();
                            pl.teleportTo(level, c.getX() + 0.5 + Double.parseDouble(p[1]), ground + Double.parseDouble(p[2]), c.getZ() + 0.5 + Double.parseDouble(p[3]),
                                    java.util.Set.of(), Float.parseFloat(p[4]), Float.parseFloat(p[5]), true);
                        });
                    }
                    case "wait" -> { wait = Integer.parseInt(arg); return; }
                    case "dark" -> CaveDarkness.harnessOff = arg.equals("off");
                    case "shot" -> { shot(mc, arg); wait = 5; return; }
                    case "map" -> mc.gui.setScreen(new com.mechanical.client.map.MapScreen());
                    case "close" -> mc.gui.setScreen(null);
                    case "intro" -> { // drive the first-arrival screen: next | pts MINING=3,COOKING=7 | confirm
                        if (mc.gui.screen() instanceof com.mechanical.client.people.SpawnIntroScreen s) s.harness(arg);
                        else result.add("no intro screen for: " + arg);
                    }
                    case "talk" -> mc.getSingleplayerServer().execute(() -> { // right-click the nearest mob
                        ServerPlayer pl = player();
                        pl.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, pl.getBoundingBox().inflate(8)).stream()
                                .min(java.util.Comparator.comparingDouble(pl::distanceToSqr))
                                .ifPresent(m -> m.interact(pl, net.minecraft.world.InteractionHand.MAIN_HAND, m.position()));
                    });
                    case "wear" -> { // wear <SLOT> <item id>: that accessory slot holds the item (minecraft:air empties it)
                        String[] p = arg.split(" ");
                        mc.getSingleplayerServer().execute(() -> com.mechanical.equipment.Equipment.of(player()).set(com.mechanical.equipment.Accessory.valueOf(p[0]),
                                new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(p[1])))));
                    }
                    case "hud" -> { if (mc.gui.hud.isHidden() == arg.equals("on")) mc.gui.hud.toggle(); }
                    case "camera" -> mc.options.setCameraType(arg.equals("front") ? CameraType.THIRD_PERSON_FRONT : arg.equals("back") ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
                    case "select" -> mc.player.getInventory().setSelectedSlot(Integer.parseInt(arg));
                    case "inv" -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
                    case "walk" -> { // walk <tag> x y z [speed]: the mobs with that tag walk there
                        String[] p = arg.split(" ");
                        mc.getSingleplayerServer().execute(() -> player().level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                                player().getBoundingBox().inflate(48), m -> m.entityTags().contains(p[0])).forEach(m -> m.getNavigation()
                                .moveTo(Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]), p.length > 4 ? Double.parseDouble(p[4]) : 0.6)));
                    }
                    case "stats" ->result.add("stats " + arg + ": sections " + mc.levelExtractor.countRenderedSections() + ", fps " + mc.getFps()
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

    /** A new normal world (its save deleted first), for scripts that start with {@code new <name> <seed>}. */
    private static void fresh(Minecraft mc, String name, long seed) throws java.io.IOException {
        File dir = new File(mc.gameDirectory, "saves/" + name);
        if (dir.exists()) try (var walk = Files.walk(dir.toPath())) {
            walk.sorted(java.util.Comparator.reverseOrder()).map(java.nio.file.Path::toFile).forEach(File::delete);
        }
        mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
        mc.getWindow().setWindowed(1600, 900);
        mc.createWorldOpenFlows().createFreshLevel(name,
                new net.minecraft.world.level.LevelSettings(name, net.minecraft.world.level.GameType.CREATIVE, net.minecraft.world.level.LevelSettings.DifficultySettings.DEFAULT,
                        true, net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
                new net.minecraft.world.level.levelgen.WorldOptions(seed, true, false),
                reg -> reg.lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                        .getOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.NORMAL).value().createWorldDimensions(),
                new TitleScreen());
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
