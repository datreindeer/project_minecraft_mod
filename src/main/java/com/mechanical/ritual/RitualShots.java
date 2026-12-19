package com.mechanical.ritual;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.ritual.items.RitualItems;
import com.mechanical.ritual.worldgen.RitualCircleStructure;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Dev only: with {@code ritualshots.flag} in the game directory (line 1: output folder), the client makes a fresh world
 * "RitualShots" (best with MECHANICAL_BAREWORLD=1), lays six level 3 Ritual Circles (one per group) on flat ground and
 * screenshots them, the altar's Eye, its screen, the six bosses at Level I and V, a running ritual (a wave, the boss), the
 * spent circle and the uniques in the inventory, to ritual_&lt;name&gt;.png; then it quits.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class RitualShots {
    /** {@code shot} null = no picture; {@code hud} shows the HUD (and keeps screens open) for this step. */
    private record Step(String shot, int delay, boolean hud, Runnable server) {}

    private static final String WORLD = "RitualShots";
        private static int stage = -1, ticks;
    private static File out;
    private static final List<String> result = new ArrayList<>();
    private static final List<Step> steps = new ArrayList<>();
    private static final BlockPos[] altars = new BlockPos[6];
    private static Vec3 camAt, camTo;
    private static final List<LivingEntity> posed = new ArrayList<>();
    private static int[] mouseAt;
    /** Line 2 of the flag: only these shots (their set-up steps always run); null = all. */
    private static java.util.Set<String> only;

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (stage == -1) {
                File flag = new File(mc.gameDirectory, "ritualshots.flag");
                if (!flag.exists()) {
                    stage = -2;
                    return;
                }
                List<String> lines = Files.readAllLines(flag.toPath());
                out = new File(lines.get(0).trim());
                if (lines.size() > 1 && !lines.get(1).isBlank()) only = java.util.Set.of(lines.get(1).trim().split("\\s+"));
                out.mkdirs();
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
                    mc.options.renderDistance().set(8); // the circles lie far apart: less land to make at each
                    mc.options.simulationDistance().set(6);
                    mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                    mc.createWorldOpenFlows().createFreshLevel(WORLD,
                            new LevelSettings(WORLD, GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
                            new WorldOptions(5151L, false, false),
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
                if (++ticks > 20 * 60 * 6) finish(mc, "time limit before the world opened");
                return;
            }
            ticks++;
            var server = mc.getSingleplayerServer();
            mc.options.pauseOnLostFocus = false;
            if (stage == 1) {
                if (mc.gui.screen() != null) mc.gui.setScreen(null); // the spawn NPC's screen and the like
                if (ticks < 60) return;
                mc.getWindow().setWindowed(1600, 900);
                server.executeBlocking(() -> {
                    try {
                        setup();
                    } catch (ReflectiveOperationException e) {
                        throw new RuntimeException(e);
                    }
                });
                plan();
                stage = 2;
                ticks = 0;
                return;
            }
            int i = stage - 2;
            if (i >= steps.size()) {
                finish(mc, "done");
                return;
            }
            Step s = steps.get(i);
            if (s.shot() != null && only != null && !only.contains(s.shot())) {
                stage++;
                ticks = 0;
                return;
            }
            if (ticks == 1) {
                mouseAt = null;
                server.executeBlocking(s.server());
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                if (mc.gui.hud.isHidden() == s.hud()) mc.gui.hud.toggle();
            }
            if (!s.hud() && mc.gui.screen() != null) mc.gui.setScreen(null);
            if (ticks == s.delay() - 3 && camAt != null) server.executeBlocking(() -> {
                look(camAt, camTo); // knocked or slid since: back on the mark
                for (LivingEntity e : posed) face(e, camAt);
            });
            if (mouseAt != null) mouse(mouseAt);
            mc.gui.hud.getChat().clearMessages(false);
            mc.gui.toastManager().clear(); // quest, advancement and tutorial toasts
            Field place = com.mechanical.client.PlaceTitleOverlay.class.getDeclaredField("age");
            place.setAccessible(true);
            place.setInt(null, -1); // "You are now entering ..."
            Field land = com.mechanical.client.clan.LandTitle.class.getDeclaredField("shown");
            land.setAccessible(true);
            land.set(null, null); // "You are now entering Mossland Region"
            if (ticks < s.delay() || s.delay() >= TRAVEL && !mc.levelRenderer.hasRenderedAllSections() && ticks < s.delay() * 3) return;
            if (s.shot() != null) shot(s.shot());
            stage++;
            ticks = 0;
            if (stage - 2 > 400 || mc.level.getGameTime() > 20 * 60 * 20) finish(mc, "time limit");
        } catch (Exception e) {
            Mechanical.LOGGER.error("RitualShots", e);
            result.add("failed at step " + (stage - 2) + ": " + e);
            finish(mc, "error");
        }
    }

    // ------------------------------------------------------------------ the plan

    /** A step that moves the camera far: waits at least {@code delay}, then until every section near is drawn (at most 3 x delay). */
    private static final int TRAVEL = 100;

    private static void plan() {
        Ritual.Group[] g = Ritual.Group.values();
        for (int k = 0; k < 6; k++) {
            int n = k;
            String key = g[k].key();
            // 1: overview (~14 off, 7 up) and a low look from eye height 8 off
            steps.add(new Step("circle_" + key, k == 0 ? 400 : 300, false, () -> {
                clear();
                fly();
                Vec3 c = centre(n);
                aim(n, new Vec3(-7, 7, 12), new Vec3(0, 0.6, 0), 8);
            }));
            steps.add(new Step("circle_" + key + "_low", 30, false, () -> aim(n, new Vec3(3, 1.62, 7.4), new Vec3(0, 1.2, 0), 8)));
            if (k == 0) steps.add(new Step("circle_" + key + "_top", 40, false, () -> {
                Vec3 c = centre(n);
                look(c.add(0, 25, 5), c); // nearly straight down: the floor as one picture
            }));
            if (g[k] == Ritual.Group.PLAINS || g[k] == Ritual.Group.FOREST) steps.add(new Step("altar_idle_" + key, 40, false, () -> {
                Vec3 c = centre(n);
                look(c.add(-2.2, 1.0, 3.2), c.add(0, 1.7, 0));
            }));
            // 5: both bosses in front of the dais, between the front obelisks; the camera high enough to see over the one-block ruins
            steps.add(new Step("boss_" + key, TRAVEL, false, () -> {
                clear();
                fly();
                ServerLevel level = player().level();
                Vec3 c = centre(n);
                double a = aim(n, new Vec3(0, 4.5, 14.5), new Vec3(0, 2.6, 4.8), 4);
                for (int lvl : new int[] {1, 5}) {
                    LivingEntity b = RitualBosses.spawn(level, g[n], c.add(turn(new Vec3(lvl == 1 ? -2.2 : 2.0, 0, 4.8), a)), lvl, 1);
                    if (b == null) {
                        result.add("no boss for " + g[n].key() + " level " + lvl);
                        continue;
                    }
                    if (b instanceof Mob m) m.setNoAi(true);
                    posed.add(b);
                    face(b, camAt);
                    result.add("boss " + g[n].key() + " L" + lvl + " " + b.getType().builtInRegistryHolder().key().identifier() + " size "
                            + String.format("%.2f x %.2f", b.getBbWidth(), b.getBbHeight()));
                }
            }));
        }
        // 4: running rituals (cold, swamp): creative on the floor (wave mobs and bosses leave creative players be), a wave, the boss
        for (int n : new int[] {0, 3}) {
            String key = g[n].key();
            steps.add(new Step(null, TRAVEL, false, () -> {
                clear();
                ServerPlayer p = player();
                p.setGameMode(GameType.CREATIVE);
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
                Vec3 c = centre(n);
                look(c.add(-5.0, 1.62, 3.5), c.add(4, 0.8, -3));
            }));
            steps.add(new Step(null, 10, true, () -> result.add("start " + key + ": " + Ritual.start(player(), altar(altars[n])))));
            steps.add(new Step("run_" + key + "_wave", Ritual.COUNTDOWN + RitualWaves.TELL + 40, true, () -> {}));
            steps.add(new Step("run_" + key + "_boss", RitualWaves.TELL + 70, true, () -> {
                RitualAltarBlockEntity a = altar(altars[n]);
                a.mobs.forEach(Entity::discard);
                a.mobs.clear();
                a.startWave(a.waves);
                aim(n, new Vec3(-2.3, 1.62, 6.6), new Vec3(0, 2.4, -1.5), 4);
            }));
            steps.add(new Step(null, 60, false, () -> {
                LivingEntity b = altar(altars[n]).boss();
                if (b == null) {
                    result.add("no boss to kill at " + key);
                    return;
                }
                b.kill(player().level());
                if (b.isAlive()) b.setHealth(0);
                camAt = null;
            }));
        }
        // 3: the spent (cracked) Eye after the swamp win
        steps.add(new Step("altar_spent_swamp", 50, false, () -> {
            result.add("used by me: " + altar(altars[3]).usedBy().contains(player().getUUID()) + " running " + altar(altars[3]).running());
            fly();
            Vec3 c = centre(3);
            look(c.add(-2.2, 1.0, 3.2), c.add(0, 1.7, 0));
        }));
        steps.add(new Step("circle_swamp_spent", 30, false, () -> {
            aim(3, new Vec3(-7, 7, 12), new Vec3(0, 0.6, 0), 8);
        }));
        // 6: the uniques in the inventory, Heart of Winter's tooltip open; then Rime Edge in hand
        steps.add(new Step(null, TRAVEL, false, () -> {
            clear();
            survival();
            ServerPlayer p = player();
            p.getInventory().clearContent();
            List<String> first = List.of("rime_edge", "heart_of_winter", "colossus_maul", "crown_of_the_mound", "mirage_cloak");
            List<net.minecraft.world.item.Item> all = new ArrayList<>();
            for (String id : first) for (var u : RitualItems.UNIQUES) if (u.getId().getPath().equals(id)) all.add(u.get());
            for (var u : RitualItems.UNIQUES) if (!all.contains(u.get())) all.add(u.get());
            for (int k = 0; k < all.size(); k++) p.getInventory().setItem(k, RitualItems.makeUnique(all.get(k), k % 5 + 1));
            p.getInventory().setSelectedSlot(0);
            Vec3 c = centre(0);
            look(c.add(1.5, 1.62, 6.5), c.add(0, 1.2, 0));
        }));
        steps.add(new Step("items_heart_of_winter", 25, true, () -> Minecraft.getInstance().execute(() -> openInventory(1))));
        steps.add(new Step("items_rime_edge_held", 30, true, () -> Minecraft.getInstance().execute(() -> {
            Minecraft.getInstance().gui.setScreen(null);
            Minecraft.getInstance().player.getInventory().setSelectedSlot(0);
        })));
        // 7: the in-game map, fitted round the circles nearest the first one, the mouse on one of them
        steps.add(new Step(null, 15, true, () -> Minecraft.getInstance().execute(() -> {
            mouseAt = null;
            Minecraft.getInstance().gui.setScreen(new com.mechanical.client.map.MapScreen());
        })));
        steps.add(new Step("map", 80, true, () -> Minecraft.getInstance().execute(RitualShots::fitMap)));
    }

    /** The altar block's bottom centre. */
    private static Vec3 centre(int n) {
        return Vec3.atBottomCenterOf(altars[n]);
    }

    /** Client: the open map fitted round the circles within 700 of the one nearest 0,0, the mouse on that one. */
    private static void fitMap() {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.gui.screen() instanceof com.mechanical.client.map.MapScreen map)) {
            result.add("map not open");
            return;
        }
        BlockPos home = altars[0];
        for (BlockPos a : altars) if (Math.hypot(a.getX(), a.getZ()) < Math.hypot(home.getX(), home.getZ())) home = a;
        int[] b = {home.getX(), home.getZ(), home.getX(), home.getZ()};
        int shown = 0;
        for (BlockPos a : altars)
            if (Math.hypot(a.getX() - home.getX(), a.getZ() - home.getZ()) < 700) {
                b = new int[] {Math.min(b[0], a.getX()), Math.min(b[1], a.getZ()), Math.max(b[2], a.getX()), Math.max(b[3], a.getZ())};
                shown++;
            }
        result.add("map: " + shown + " of our circles in view, hovering " + home.toShortString());
        try {
            var fit = map.getClass().getDeclaredMethod("fit", int[].class);
            fit.setAccessible(true);
            fit.invoke(map, (Object) new int[] {b[0] - 60, b[1] - 60, b[2] + 60, b[3] + 60});
            var sx = map.getClass().getDeclaredMethod("screenX", double.class);
            var sy = map.getClass().getDeclaredMethod("screenY", double.class);
            sx.setAccessible(true);
            sy.setAccessible(true);
            mouseAt = new int[] {(int) Math.round((double) sx.invoke(map, (double) home.getX())), (int) Math.round((double) sy.invoke(map, (double) home.getZ()))};
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    /** Client: the inventory open with the mouse on hotbar slot {@code slot}. */
    private static void openInventory(int slot) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.gui.screen() instanceof InventoryScreen)) mc.gui.setScreen(new InventoryScreen(mc.player));
        try {
            Field left = AbstractContainerScreen.class.getDeclaredField("leftPos"), top = AbstractContainerScreen.class.getDeclaredField("topPos");
            left.setAccessible(true);
            top.setAccessible(true);
            var s = (InventoryScreen) mc.gui.screen();
            var sl = s.getMenu().slots.get(36 + slot); // the hotbar's slots in the inventory menu
            int x = left.getInt(s) + sl.x + 8, y = top.getInt(s) + sl.y + 8;
            mouseAt = new int[] {x, y};
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    // ------------------------------------------------------------------ server side

    /**
     * Each group's circle on its own land, as worldgen would put it: the nearest biome of the group, the first spot near it the
     * worldgen rules take (flat dry land; /ritual generate's test), drawn with its ground skirt. No carving, so no cliffs or
     * stale shadows. Each gets its map mark, as a generated one would.
     */
    private static void setup() throws ReflectiveOperationException {
        ServerPlayer p = player();
        ServerLevel level = p.level();
        p.setData(com.mechanical.people.SpawnIntro.STATE, 2);
        for (String c : new String[] {"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "weather clear",
                "time set 6000", "difficulty normal", "effect give @a resistance infinite 4 true", "effect give @a saturation infinite 1 true",
                "effect give @a regeneration infinite 4 true"}) cmd(c);
        var spot = Class.forName("com.mechanical.ritual.worldgen.RitualWorldgenCommands").getDeclaredMethod("spot", ServerLevel.class, int.class, int.class);
        spot.setAccessible(true);
        Field marks = com.mechanical.dashboard.Landmarks.class.getDeclaredField("marks");
        marks.setAccessible(true);
        var data = com.mechanical.dashboard.Landmarks.get(level);
        @SuppressWarnings("unchecked") var set = (java.util.Set<com.mechanical.dashboard.Landmarks.Mark>) marks.get(data);
        Ritual.Group[] g = Ritual.Group.values();
        for (int k = 0; k < 6; k++) {
            Ritual.Group group = g[k];
            var hit = level.findClosestBiome3d(h -> RitualCircleStructure.group(h) == group, new BlockPos(8, 80, 8), 3000, 32, 64);
            if (hit == null) hit = level.findClosestBiome3d(h -> RitualCircleStructure.group(h) == group, new BlockPos(8, 80, 8), 8000, 64, 32);
            BlockPos from = hit != null ? hit.getFirst() : new BlockPos(60 + k * 40, 0, 8);
            BlockPos feet = null;
            search:
            for (int r = 0; r <= 128; r += 4)
                for (int i = 0, n = Math.max(1, (int) (r * Math.PI / 2)); i < n; i++) {
                    double a = i * Math.PI * 2 / n;
                    int x = from.getX() + (int) Math.round(Math.cos(a) * r), z = from.getZ() + (int) Math.round(Math.sin(a) * r);
                    BlockPos f = (BlockPos) spot.invoke(null, level, x, z);
                    if (f != null && RitualCircleStructure.group(level.getBiome(f)) == group) {
                        feet = f;
                        break search;
                    }
                }
            if (feet == null) {
                level.getChunk(from.getX() >> 4, from.getZ() >> 4);
                feet = new BlockPos(from.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, from.getX(), from.getZ()), from.getZ());
                result.add("no flat " + group.key() + " spot near " + from.toShortString() + (hit == null ? " (biome not found)" : "") + ": drawn as is");
            }
            cmd("forceload add " + (feet.getX() - 24) + " " + (feet.getZ() - 24) + " " + (feet.getX() + 24) + " " + (feet.getZ() + 24));
            altars[k] = RitualCircleStructure.draw(level, feet, 3, group, null);
            set.add(new com.mechanical.dashboard.Landmarks.Mark("ritual_circle", feet.getX(), feet.getZ(), com.mechanical.dashboard.Landmarks.ritualName(3, group.key())));
            result.add("circle " + group.key() + " altar at " + altars[k].toShortString() + " biome " + level.getBiome(feet).getRegisteredName());
        }
        data.setDirty();
    }

    private static RitualAltarBlockEntity altar(BlockPos pos) {
        return (RitualAltarBlockEntity) player().level().getBlockEntity(pos);
    }

    /** Every entity but the player near the circles, gone without a death. */
    private static void clear() {
        posed.clear();
        ServerPlayer p = player();
        for (Entity e : p.level().getEntities((Entity) null, new AABB(p.blockPosition()).inflate(80), e -> !(e instanceof Player))) e.discard();
    }

    /** Creative and flying, not spectator: the map counts land as seen only for players in the world. */
    private static void fly() {
        ServerPlayer p = player();
        p.setGameMode(GameType.CREATIVE);
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
    }

    /**
     * Looks at circle {@code n} from {@code eye} towards {@code at} (both offsets from its centre), turned round the centre by
     * the first of {@code steps} equal turns whose sight lines (the target, either side, above) hit fewest blocks: no shots
     * into a hillside or a tree. Returns the turn in quarter turns' radians.
     */
    private static double aim(int n, Vec3 eye, Vec3 at, int steps) {
        Vec3 c = centre(n);
        double best = 0;
        int fewest = Integer.MAX_VALUE;
        for (int k = 0; k < steps; k++) {
            double a = k * Math.PI * 2 / steps;
            Vec3 e = c.add(turn(eye, a)), t = c.add(turn(at, a));
            Vec3 side = turn(new Vec3(2.5, 0, 0), a);
            int hits = 0;
            for (Vec3 q : new Vec3[] {t, t.add(side), t.subtract(side), t.add(0, 2, 0), t.add(0, -0.5, 0)}) {
                var hit = player().level().clip(new net.minecraft.world.level.ClipContext(e, q, net.minecraft.world.level.ClipContext.Block.VISUAL,
                        net.minecraft.world.level.ClipContext.Fluid.NONE, player()));
                if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && hit.getLocation().distanceTo(q) > 1.5) hits++;
            }
            if (hits < fewest) {
                fewest = hits;
                best = a;
            }
        }
        look(c.add(turn(eye, best)), c.add(turn(at, best)));
        return best;
    }

    /** {@code v} turned round the y axis by {@code a}. */
    private static Vec3 turn(Vec3 v, double a) {
        double cos = Math.cos(a), sin = Math.sin(a);
        return new Vec3(v.x * cos - v.z * sin, v.y, v.x * sin + v.z * cos);
    }

    private static void survival() {
        player().setGameMode(GameType.SURVIVAL);
    }

    private static void face(LivingEntity e, Vec3 eye) {
        float yaw = (float) Math.toDegrees(Math.atan2(-(eye.x - e.getX()), eye.z - e.getZ()));
        e.setYRot(yaw);
        e.yRotO = yaw;
        e.setYHeadRot(yaw);
        e.yBodyRot = e.yBodyRotO = yaw;
    }

    /** The camera's eye at {@code eye}, looking at {@code at}. */
    private static void look(Vec3 eye, Vec3 at) {
        camAt = eye;
        camTo = at;
        ServerPlayer p = player();
        double dx = at.x - eye.x, dy = at.y - eye.y, dz = at.z - eye.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz)));
        p.teleportTo(p.level(), eye.x, eye.y - p.getEyeHeight(), eye.z, java.util.Set.of(), yaw, pitch, true);
    }

    private static ServerPlayer player() {
        return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0);
    }

    private static void cmd(String c) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
    }

    // ------------------------------------------------------------------ client side

    /** Puts the mouse at a GUI position (as GuiShots does). */
    private static void mouse(int[] gui) {
        Minecraft mc = Minecraft.getInstance();
        try {
            var window = mc.getWindow();
            for (int i = 0; i < 2; i++) {
                Field field = mc.mouseHandler.getClass().getDeclaredField(i == 0 ? "xpos" : "ypos");
                field.setAccessible(true);
                field.setDouble(mc.mouseHandler, gui[i] * (double) (i == 0 ? window.getScreenWidth() : window.getScreenHeight())
                        / (i == 0 ? window.getGuiScaledWidth() : window.getGuiScaledHeight()));
            }
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        result.add("shot " + name + " at " + mc.player.blockPosition().toShortString());
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(new File(out, "ritual_" + name + ".png"));
            } catch (Exception e) {
                result.add("screenshot " + name + " failed: " + e);
            }
        });
    }

    private static void finish(Minecraft mc, String why) {
        result.add("end: " + why);
        try {
            Files.write(new File(out, "ritual_result.txt").toPath(), result);
        } catch (Exception e) {
            Mechanical.LOGGER.error("RitualShots result", e);
        }
        stage = -2;
        mc.stop();
    }

    private RitualShots() {}
}
