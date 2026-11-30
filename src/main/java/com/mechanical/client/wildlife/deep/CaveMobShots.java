package com.mechanical.client.wildlife.deep;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import com.mechanical.CarcassEntity;
import com.mechanical.Mechanical;
import com.mechanical.folklore.Beings;
import com.mechanical.folklore.Faith;
import com.mechanical.wildlife.deep.CaveCricket;
import com.mechanical.wildlife.deep.DeepFauna;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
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
 * Dev only: with a file {@code cavemobshots.flag} in the game directory (its first line: an output folder) the client makes
 * a flat world "CaveMobShots", builds a stone stage at y 100 and photographs the cave creatures of caves-upgrade phase 4: the
 * Cave Cricket (three views, on a wall, in a hop, a swarm), the olm in a pool and as a carcass, the Bergsrå (four views,
 * and deep in a torch-lit tunnel at the edge of the light), then quits (caves_&lt;name&gt;[_view].png). The player is a
 * flying creative believer (Faith 100) so the Bergsrå is drawn. Does nothing without the flag file.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CaveMobShots {
    private static final String WORLD = "CaveMobShots";
    private static int stage = -1, ticks, index;
    private static File out;
    private static Vec3 base;
    private static final List<Mob> current = new ArrayList<>();
    private static final List<String> result = new ArrayList<>();

    /** name, scene (server thread), camera distance, eye height over the creature's feet, extra height of the 3/4 view, views. */
    private record Shot(String name, Runnable scene, double dist, double height, double lift, double[] angles) {}

    private static final double[] THREE = {35, 0, 90}, FOUR = {35, 0, 90, 180}, NONE = {};

    private static final List<Shot> SHOTS = List.of(
            new Shot("cricket", () -> spawn(DeepFauna.CAVE_CRICKET.get(), base), 0.55, 0.12, 0.35, THREE),
            new Shot("cricket_hop", CaveMobShots::hop, 0.6, 0.35, 0.2, new double[] {90}),
            new Shot("cricket_wall", CaveMobShots::wall, 0.75, 0.35, 0.3, new double[] {60, 90}),
            new Shot("cricket_swarm", CaveMobShots::swarm, 0, 0, 0, NONE),
            new Shot("olm", CaveMobShots::pool, 0.8, 0.05, 1.6, THREE),
            new Shot("olm_carcass", CaveMobShots::carcass, 0.9, 0.25, 0.6, new double[] {35}),
            new Shot("bergsra", () -> spawn(Beings.BERGSRA.get(), base), 2.6, 1.75, 0.3, FOUR),
            new Shot("bergsra_close", () -> spawn(Beings.BERGSRA.get(), base), 1.3, 1.75, 0.0, new double[] {20, 200}),
            new Shot("bergsra_tunnel", CaveMobShots::tunnel, 0, 0, 0, NONE));

    private static String[] viewNames(Shot s) {
        String[] n = new String[s.angles().length];
        for (int i = 0; i < n.length; i++) n[i] = i == 0 ? "" : "_" + (int) s.angles()[i];
        return n;
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (stage == -1) {
                File flag = new File(mc.gameDirectory, "cavemobshots.flag");
                if (!flag.exists()) {
                    stage = -2;
                    return;
                }
                out = new File(Files.readAllLines(flag.toPath()).get(0).trim());
                out.mkdirs();
                File dir = new File(mc.gameDirectory, "saves/" + WORLD);
                if (dir.exists()) try (var walk = Files.walk(dir.toPath())) {
                    walk.sorted(java.util.Comparator.reverseOrder()).map(java.nio.file.Path::toFile).forEach(File::delete);
                }
                stage = 0;
            }
            if (stage < 0) return;
            if (stage == 0) {
                if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) mc.gui.setScreen(new TitleScreen());
                if (mc.gui.screen() instanceof TitleScreen) {
                    mc.getWindow().setWindowed(1600, 900);
                    mc.options.renderDistance().set(6);
                    mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                    mc.createWorldOpenFlows().createFreshLevel(WORLD,
                            new LevelSettings(WORLD, GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
                            new WorldOptions(4321L, false, false),
                            reg -> reg.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                            new TitleScreen());
                    stage = 1;
                    ticks = 0;
                }
                return;
            }
            if (mc.player == null || mc.getSingleplayerServer() == null) return;
            ticks++;
            var server = mc.getSingleplayerServer();
            if (stage == 1) {
                mc.options.pauseOnLostFocus = false;
                if (mc.gui.screen() != null) mc.gui.setScreen(null);
                if (ticks < 100) return;
                server.execute(CaveMobShots::setup);
                mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle(); // F1
                mc.gui.toastManager().clear();
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                stage = 2;
                ticks = -150; // let the stage's chunks render first
                return;
            }
            if (stage == 2) {
                if (index >= SHOTS.size()) {
                    Files.write(new File(out, "caves_result.txt").toPath(), result);
                    stage = -2;
                    mc.stop();
                    return;
                }
                Shot s = SHOTS.get(index);
                if (ticks == 20) {
                    boolean seer = s.name().startsWith("bergsra");
                    server.execute(() -> mode(seer));
                    server.execute(s.scene());
                }
                int views = Math.max(1, s.angles().length);
                String[] names = viewNames(s);
                for (int v = 0; v < views; v++) {
                    int view = v;
                    if (ticks == 60 + v * 25 && s.angles().length > 0) server.execute(() -> view(s, view));
                    if (ticks == 80 + v * 25) shot(mc, "caves_" + s.name() + (s.angles().length > 0 ? names[view] : ""));
                }
                if (ticks == 85 + (views - 1) * 25) {
                    server.execute(CaveMobShots::clear);
                    index++;
                    ticks = 0;
                }
            }
        } catch (Exception e) {
            result.add("error: " + e);
            try {
                Files.write(new File(out, "caves_result.txt").toPath(), result);
            } catch (Exception ignored) {}
            stage = -2;
            mc.stop();
        }
    }

    private static ServerPlayer player() {
        return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0);
    }

    private static void cmd(String c) {
        ServerPlayer p = player();
        p.level().getServer().getCommands().performPrefixedCommand(p.level().getServer().createCommandSourceStack().withSuppressedOutput(), c);
    }

    private static <T extends Mob> T spawn(EntityType<T> type, Vec3 at) {
        ServerLevel level = player().level();
        T mob = type.create(level, EntitySpawnReason.COMMAND);
        mob.snapTo(at.x, at.y, at.z, 0, 0);
        mob.setYHeadRot(0);
        mob.setYBodyRot(0);
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        level.addFreshEntity(mob);
        current.add(mob);
        return mob;
    }

    private static void view(Shot s, int view) {
        net.minecraft.world.entity.Entity mob = current.isEmpty() ? carcassEntity : current.get(0);
        Vec3 at = mob.position().add(0, mob.getBbHeight() * 0.5, 0);
        double a = Math.toRadians(s.angles()[view]), lift = view == 0 ? s.lift() : 0;
        Vec3 cam = new Vec3(at.x + Math.sin(a) * s.dist(), mob.getY() + s.height() + lift, at.z + Math.cos(a) * s.dist());
        look(cam, at);
        result.add(s.name() + " view " + view + " camera " + cam);
    }

    private static String box(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
        return "fill " + x0 + " " + y0 + " " + z0 + " " + x1 + " " + y1 + " " + z1 + " " + block;
    }

    /** In mid-hop: off the ground (no gravity), the legs kicked out. */
    private static void hop() {
        Mob m = spawn(DeepFauna.CAVE_CRICKET.get(), base.add(0, 0.45, 0));
        m.setNoGravity(true);
    }

    /** Up a stone wall north of it (it faces the wall, -z), held there for the picture. */
    private static void wall() {
        int x = (int) Math.floor(base.x), z = (int) Math.floor(base.z);
        cmd(box(x - 2, 100, z - 1, x + 2, 103, z - 1, "stone"));
        CaveCricket c = spawn(DeepFauna.CAVE_CRICKET.get(), new Vec3(base.x, 100.5, z - 1 + 1 + 0.15));
        c.snapTo(c.getX(), c.getY(), c.getZ(), 180, 0);
        c.setYBodyRot(180);
        c.setYHeadRot(180);
        c.setNoGravity(true);
        c.showOnWall(true);
    }

    /** A swarm on a cave floor and up the wall behind, seen from a few steps off. */
    private static void swarm() {
        int x = (int) Math.floor(base.x), z = (int) Math.floor(base.z);
        cmd(box(x - 4, 100, z - 3, x + 4, 103, z - 3, "stone"));
        cmd(box(x - 3, 99, z - 2, x + 3, 99, z + 1, "tuff"));
        double[][] at = {{0, 0, 0.2, 30}, {-1.2, 0, -0.9, 160}, {1.1, 0, -0.4, 250}, {0.6, 0, 1.0, 90}, {-0.8, 0, 0.9, 300}, {1.9, 0, 0.7, 200}};
        for (double[] a : at) {
            Mob m = spawn(DeepFauna.CAVE_CRICKET.get(), base.add(a[0], a[1], a[2]));
            m.snapTo(m.getX(), m.getY(), m.getZ(), (float) a[3], 0);
            m.setYBodyRot((float) a[3]);
            m.setYHeadRot((float) a[3]);
        }
        for (double[] a : new double[][] {{-1.6, 1.1}, {0.9, 1.8}}) {
            CaveCricket c = spawn(DeepFauna.CAVE_CRICKET.get(), new Vec3(base.x + a[0], 100 + a[1], z - 3 + 1 + 0.15));
            c.snapTo(c.getX(), c.getY(), c.getZ(), 180, 0);
            c.setYBodyRot(180);
            c.setYHeadRot(180);
            c.setNoGravity(true);
            c.showOnWall(true);
        }
        look(base.add(1.8, 1.4, 3.2), base.add(0, 0.5, -0.8));
    }

    /** A 5x5 pool, 2 deep, sunk into the stage, an olm in it. */
    private static void pool() {
        int x = (int) Math.floor(base.x), z = (int) Math.floor(base.z);
        cmd(box(x - 2, 98, z - 2, x + 2, 99, z + 2, "water"));
        cmd(box(x - 2, 97, z - 2, x + 2, 97, z + 2, "stone"));
        spawn(DeepFauna.CAVE_SALAMANDER.get(), new Vec3(base.x, 98.6, base.z));
    }

    /** A dead olm's carcass on the stone. */
    private static void carcass() {
        ServerLevel level = player().level();
        Mob olm = DeepFauna.CAVE_SALAMANDER.get().create(level, EntitySpawnReason.COMMAND);
        olm.snapTo(base.x, 100, base.z, 0, 0);
        carcassEntity = CarcassEntity.of(level, olm);
        level.addFreshEntity(carcassEntity);
        result.add("carcass " + carcassEntity);
    }

    private static CarcassEntity carcassEntity;

    /** A dark stone tunnel running north: a torch by the camera, the Bergsrå far down it at the edge of the light. */
    private static void tunnel() {
        Vec3 t = base.add(-20, 0, 0);
        Mob her = spawn(Beings.BERGSRA.get(), new Vec3(t.x + 0.3, 100, t.z - 8.5));
        her.snapTo(her.getX(), her.getY(), her.getZ(), 200, 0);
        her.setYBodyRot(200);
        her.setYHeadRot(180);
        look(new Vec3(t.x, 101.7, t.z + 1.5), new Vec3(t.x + 0.3, 101.2, t.z - 8.5));
    }

    private static void look(Vec3 cam, Vec3 target) {
        Vec3 d = target.subtract(cam);
        float yaw = (float) (Math.atan2(-d.x, d.z) * 180 / Math.PI);
        float pitch = (float) (-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)) * 180 / Math.PI);
        ServerPlayer p = player();
        p.teleportTo(p.level(), cam.x, cam.y - p.getEyeHeight(), cam.z, java.util.Set.of(), yaw, pitch, true);
    }

    /** Removes the scene: the creatures and the little builds on the stage (the stage itself stays, so nothing re-renders). */
    private static void clear() {
        current.forEach(Mob::discard);
        current.clear();
        if (carcassEntity != null) carcassEntity.discard();
        carcassEntity = null;
        int x = (int) Math.floor(base.x), z = (int) Math.floor(base.z);
        cmd(box(x - 4, 100, z - 3, x + 4, 104, z + 3, "air"));
        cmd(box(x - 3, 99, z - 2, x + 3, 99, z + 2, "stone"));
        cmd(box(x - 2, 97, z - 2, x + 2, 98, z + 2, "air"));
    }

    /** The stage, once: a stone floor at y 99 and the dark tunnel beside it (west), so no scene has to build much. */
    private static void stage() {
        int x = (int) Math.floor(base.x), z = (int) Math.floor(base.z);
        cmd(box(x - 12, 99, z - 12, x + 12, 99, z + 12, "stone"));
        cmd(box(x - 12, 100, z - 12, x + 12, 108, z + 12, "air"));
        int tx = x - 20;
        cmd(box(tx - 3, 99, z - 24, tx + 3, 104, z + 3, "stone"));
        cmd(box(tx - 1, 100, z - 23, tx + 1, 102, z + 2, "air"));
        cmd("setblock " + (tx - 1) + " 101 " + (z + 1) + " wall_torch[facing=east]");
    }

    private static void setup() {
        ServerPlayer p = player();
        int x = (int) Math.floor(p.getX()), z = (int) Math.floor(p.getZ());
        base = new Vec3(x + 0.5, 100, z + 0.5);
        cmd("time set noon");
        cmd("weather clear");
        cmd("gamerule doDaylightCycle false");
        cmd("gamerule doMobSpawning false");
        cmd("kill @e[type=!minecraft:player]");
        Faith.set(p, Faith.MAX);
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        stage();
        result.add("setup at " + base);
    }

    /** Spectator (the camera goes anywhere, even an inch off the floor), or for the Bergsrå a flying creative believer: a
     *  spectator sees no spirits. */
    private static void mode(boolean seer) {
        ServerPlayer p = player();
        p.setGameMode(seer ? GameType.CREATIVE : GameType.SPECTATOR);
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(new File(out, name + ".png"));
            } catch (Exception e) {
                result.add("screenshot " + name + " failed: " + e);
            }
        });
    }

    private CaveMobShots() {}
}
