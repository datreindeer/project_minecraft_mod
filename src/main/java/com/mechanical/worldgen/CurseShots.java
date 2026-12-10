package com.mechanical.worldgen;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.equipment.Accessory;
import com.mechanical.equipment.Equipment;
import com.mechanical.people.WardensLantern;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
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
 * Dev only: with {@code curseshots.flag} in the game directory (line 1: output folder, line 2: seed), the client makes a
 * fresh world "CurseShots", finds a ruined watch tower of The Old Ward with its Warden's Coffer, and screenshots the coffer
 * (front, 45 degrees), the lantern held (first person lit at night; third person snuffed by day, lit at night), the lantern worn in the Charm slot (third person from the front, snuffed by day, lit at night) and the
 * Ward's Curse half way and at its worst (a survival player walked out past the wall), to curse_&lt;name&gt;.png with notes
 * in curse_result.txt, then quits. Does nothing without the flag.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CurseShots {
    private static int stage = -1, ticks, shot, tower;
    private static long seed;
    private static File out;
    private static BlockPos coffer, centre;
    private static double[] outward;
    private static final List<String> result = new ArrayList<>();
    private static final String WORLD = "CurseShots";
    private static final String[] SHOTS = {"coffer", "coffer_45", "held_lit", "held_snuffed_third", "held_lit_third", "worn_lit", "curse_worst"};

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (stage == -1) {
                File flag = new File(mc.gameDirectory, "curseshots.flag");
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
                return;
            }
            ticks++;
            var server = mc.getSingleplayerServer();
            mc.options.pauseOnLostFocus = false;
            if (mc.gui.screen() != null) mc.gui.setScreen(null); // the spawn intro too: it is marked done below
            if (stage == 1) {
                if (ticks < 60) return;
                mc.getWindow().setWindowed(1600, 900);
                server.executeBlocking(() -> {
                    ServerPlayer p = player();
                    p.setData(com.mechanical.people.SpawnIntro.STATE, 2);
                    for (String c : new String[] {"time set 6000", "gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false",
                            "weather clear", "effect give @a resistance infinite 4 true", "effect give @a saturation infinite 1 true"}) cmd(c);
                });
                stage = 2;
                ticks = 0;
                tower = 0;
                return;
            }
            if (stage == 2) { // to the next dry tower, then look for its coffer once the ground is there
                if (ticks == 1) {
                    boolean[] none = {false};
                    server.executeBlocking(() -> none[0] = !toTower(server.overworld()));
                    if (none[0]) {
                        result.add("no tower with a coffer found");
                        finish(mc);
                    }
                }
                if (ticks < 160) return;
                server.executeBlocking(() -> findCoffer(server.overworld()));
                if (coffer == null) {
                    tower++;
                    ticks = 0;
                    return;
                }
                result.add("tower " + tower + " centre " + centre.toShortString() + ", coffer " + coffer.toShortString());
                stage = 3;
                shot = 0;
                ticks = 0;
                return;
            }
            String name = SHOTS[shot];
            if (ticks == 1) server.execute(() -> set(server.overworld(), name));
            if (ticks == 2) {
                boolean worn = name.startsWith("worn") || name.endsWith("_third");
                mc.options.setCameraType(worn ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
                boolean hide = name.startsWith("coffer") || worn;
                if (mc.gui.hud.isHidden() != hide) mc.gui.hud.toggle();
            }
            // turned a little to the right under a still head, so the front camera sees the left hip where the lantern hangs
            // (held out in the right hand: turned the other way, so the right arm and the lantern are seen from the side)
            if (name.startsWith("worn") && ticks > 2) mc.player.setYBodyRot(mc.player.getYRot() + 45);
            if (name.endsWith("_third") && ticks > 2) mc.player.setYBodyRot(mc.player.getYRot() - 35);
            if (ticks < (name.startsWith("curse") ? 150 : 120)) return;
            shot(mc, name);
            shot++;
            ticks = 0;
            if (shot >= SHOTS.length) finish(mc);
        } catch (Exception e) {
            Mechanical.LOGGER.error("CurseShots", e);
            result.add("failed: " + e);
            finish(mc);
        }
    }

    /** Sends the player into the tower numbered {@link #tower} that stands on dry ground; false when there are no more. */
    private static boolean toTower(ServerLevel level) {
        WardLine line = WardLine.of(level);
        if (line == null) return false;
        double[] ts = line.towers();
        var gen = level.getChunkSource().getGenerator();
        var rs = level.getChunkSource().randomState();
        for (; tower < ts.length; tower++) {
            double[] p = line.point(ts[tower]);
            int x = (int) Math.floor(p[0]), z = (int) Math.floor(p[1]);
            if (gen.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, rs) > gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, rs)) continue;
            double l = Math.hypot(p[0], p[1]);
            outward = new double[] {p[0] / l, p[1] / l, p[0], p[1]};
            level.getChunk(x >> 4, z >> 4);
            ServerPlayer pl = player();
            pl.teleportTo(level, x + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 2, z + 0.5, java.util.Set.of(), 0, 0, true);
            centre = new BlockPos(x, 0, z);
            return true;
        }
        return false;
    }

    private static void findCoffer(ServerLevel level) {
        coffer = null;
        for (BlockPos q : BlockPos.betweenClosed(centre.getX() - 5, level.getMinY() + 1, centre.getZ() - 5, centre.getX() + 5, 200, centre.getZ() + 5))
            if (level.getBlockState(q).is(WardensLantern.COFFER.get())) {
                coffer = q.immutable();
                return;
            }
    }

    private static void set(ServerLevel level, String name) {
        ServerPlayer p = player();
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        Equipment.of(p).setItem(Accessory.CHARM.ordinal(), ItemStack.EMPTY);
        boolean lit = name.contains("_lit");
        cmd(lit ? "time set 15000" : "time set 6000");
        if (name.startsWith("held")) p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(lit ? WardensLantern.LIT.get() : WardensLantern.SNUFFED.get()));
        if (name.startsWith("worn")) Equipment.of(p).setItem(Accessory.CHARM.ordinal(), new ItemStack(lit ? WardensLantern.LIT.get() : WardensLantern.SNUFFED.get()));
        double cx = coffer.getX() + 0.5, cz = coffer.getZ() + 0.5;
        if (name.startsWith("coffer") || name.equals("held_lit")) {
            // in front of the coffer's lid side, a few steps off, looking down at it; rubble in between is cleared (a
            // ruin's fallen gravel hid it in the first round)
            var face = level.getBlockState(coffer).getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
            for (int k = 1; k <= 3; k++) for (int dy = 0; dy <= 2; dy++) for (int side = -2; side <= 2; side++) {
                BlockPos q = coffer.relative(face, k).relative(face.getClockWise(), side).above(dy);
                if (!level.getBlockState(q).isAir()) level.setBlock(q, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
            double along = name.equals("coffer_45") ? 1.7 : 2.4, across = name.equals("coffer_45") ? 1.7 : 0.6;
            double sx = cx + face.getStepX() * along + face.getClockWise().getStepX() * across, sz = cz + face.getStepZ() * along + face.getClockWise().getStepZ() * across;
            look(p, level, sx, coffer.getY(), sz, cx, coffer.getY() + 0.35, cz);
        } else if (name.startsWith("worn") || name.endsWith("_third")) {
            // in the wood a little inside the tower, back to the camera, facing the wall
            double sx = outward[2] - outward[0] * 9, sz = outward[3] - outward[1] * 9;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(sx), (int) Math.floor(sz));
            // a clear stage: no bush or trunk between the camera and the player's hip
            for (BlockPos q : BlockPos.betweenClosed((int) sx - 6, y, (int) sz - 6, (int) sx + 6, y + 4, (int) sz + 6))
                if (!level.getBlockState(q).isAir()) level.setBlock(q, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
            p.teleportTo(level, sx, y, sz, java.util.Set.of(), (float) Math.toDegrees(Math.atan2(-outward[0], outward[1])), 12, true);
        } else {
            // out past the wall, walking on: half way into the dark, and nearly at its end
            double d = name.equals("curse_half") ? 20 : 27;
            double sx = outward[2] + outward[0] * d, sz = outward[3] + outward[1] * d;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(sx), (int) Math.floor(sz));
            p.teleportTo(level, sx, y, sz, java.util.Set.of(), (float) Math.toDegrees(Math.atan2(-outward[0], outward[1])), 5, true);
            WardLine line = WardLine.of(level);
            result.add(name + ": " + (int) line.distance(sx, sz) + " blocks past the wall's line");
        }
    }

    private static void look(ServerPlayer p, ServerLevel level, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dz = tz - z, dy = ty - (y + 1.62);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        p.teleportTo(level, x, y, z, java.util.Set.of(), yaw, pitch, true);
    }

    private static void finish(Minecraft mc) {
        try {
            Files.write(new File(out, "curse_result.txt").toPath(), result);
        } catch (Exception e) {
            Mechanical.LOGGER.error("CurseShots result", e);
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

    private static void shot(Minecraft mc, String name) {
        result.add("shot " + name + " at " + mc.player.blockPosition().toShortString());
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(new File(out, "curse_" + name + ".png"));
            } catch (Exception e) {
                Mechanical.LOGGER.error("CurseShots " + name, e);
            }
        });
    }

    private CurseShots() {}
}
