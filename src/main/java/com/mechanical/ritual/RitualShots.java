package com.mechanical.ritual;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.ritual.items.RitualItems;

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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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
    private static final int GAP = 40;
    private static int stage = -1, ticks;
    private static File out;
    private static final List<String> result = new ArrayList<>();
    private static final List<Step> steps = new ArrayList<>();
    private static final BlockPos[] altars = new BlockPos[6];
    private static Vec3 camAt, camTo;
    private static final List<LivingEntity> posed = new ArrayList<>();
    private static int[] mouseAt;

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
                out = new File(Files.readAllLines(flag.toPath()).get(0).trim());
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
                    mc.options.renderDistance().set(12);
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
                server.executeBlocking(RitualShots::setup);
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
            if (ticks < s.delay()) return;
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

    private static void plan() {
        Ritual.Group[] g = Ritual.Group.values();
        // 1: each circle, from 12 off and 6 up
        for (int k = 0; k < 6; k++) {
            int n = k;
            steps.add(new Step("circle_" + g[k].key(), k == 0 ? 240 : 80, false, () -> {
                spectator();
                Vec3 c = Vec3.atBottomCenterOf(altars[n]);
                look(c.add(-6.5, 6, 10.5), c.add(0, 0.8, 0));
            }));
        }
        BlockPos plains = altars[5], cold = altars[0];
        // 2: the altar and its Eye, waiting
        steps.add(new Step("altar_idle", 50, false, () -> {
            Vec3 c = Vec3.atBottomCenterOf(plains);
            look(c.add(-2.2, 0.6, 3.0), c.add(0, 1.7, 0));
        }));
        steps.add(new Step("altar_idle_cold", 50, false, () -> {
            Vec3 c = Vec3.atBottomCenterOf(cold);
            look(c.add(2.0, 0.6, 3.2), c.add(0, 1.7, 0));
        }));
        // 3: the right-click screen
        steps.add(new Step(null, 20, false, () -> {
            survival();
            Vec3 c = Vec3.atBottomCenterOf(cold);
            look(c.add(0, 1.62, 3.0), c.add(0, 1.2, 0));
        }));
        steps.add(new Step("screen", 30, true, () -> Ritual.open(player(), altar(cold))));
        // 5: the bosses, Level I and V side by side, in their own circles
        for (int k = 0; k < 6; k++) {
            int n = k;
            steps.add(new Step("boss_" + g[k].key(), 90, false, () -> {
                clear();
                spectator();
                ServerLevel level = player().level();
                Vec3 c = Vec3.atBottomCenterOf(altars[n]);
                camAt = c.add(0, 3.2, 17);
                for (int lvl : new int[] {1, 5}) {
                    LivingEntity b = RitualBosses.spawn(level, g[n], c.add(lvl == 1 ? -3.5 : 3.5, 0, 1.5), lvl, 1);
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
                look(camAt, c.add(0, 2.4, 1.5));
            }));
            steps.add(new Step("boss_" + g[k].key() + "_close", 30, false, () -> {
                Vec3 c = Vec3.atBottomCenterOf(altars[n]);
                look(c.add(0, 4.6, 11), c.add(0, 2.4, 1.5)); // over the wall stubs on the edge
            }));
        }
        // 4: a running ritual on the plains circle: the countdown, a wave, then the boss
        steps.add(new Step(null, 10, false, () -> {
            clear();
            // creative and hovering a few blocks up (still in the ring): the wave stays at the obelisks instead of piling on the camera
            ServerPlayer p = player();
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            Vec3 c = Vec3.atBottomCenterOf(plains);
            look(c.add(3.5, 4.6, 4.5), c.add(-0.5, 0.8, -1.5));
        }));
        steps.add(new Step("run_countdown", 30, true, () -> result.add("start: " + Ritual.start(player(), altar(plains)))));
        steps.add(new Step("run_wave", Ritual.COUNTDOWN + RitualWaves.TELL + 10, true, () -> {}));
        steps.add(new Step("run_wave_b", 40, true, () -> {
            Vec3 c = Vec3.atBottomCenterOf(plains);
            look(c.add(-4.5, 4.4, 3.0), c.add(2, 0.5, -3));
        }));
        steps.add(new Step("run_boss", RitualWaves.TELL + 50, true, () -> {
            RitualAltarBlockEntity a = altar(plains);
            a.mobs.forEach(Entity::discard);
            a.mobs.clear();
            a.startWave(a.waves);
            Vec3 c = Vec3.atBottomCenterOf(plains);
            look(c.add(4.5, 3.6, 2.5), c.add(0, 2.2, -2.5)); // from the side: the open Eye is not in front of him
        }));
        steps.add(new Step("run_boss_b", 40, true, () -> {}));
        // 7: won: the cracked Eye
        steps.add(new Step(null, 60, false, () -> {
            RitualAltarBlockEntity a = altar(plains);
            LivingEntity b = a.boss();
            if (b == null) {
                result.add("no boss to kill");
                return;
            }
            b.kill(player().level());
            if (b.isAlive()) b.setHealth(0);
            camAt = null;
        }));
        steps.add(new Step("altar_spent", 50, false, () -> {
            result.add("used by me: " + altar(plains).usedBy().contains(player().getUUID()) + " running " + altar(plains).running());
            spectator();
            Vec3 c = Vec3.atBottomCenterOf(plains);
            look(c.add(-2.2, 0.6, 3.0), c.add(0, 1.7, 0));
        }));
        steps.add(new Step("circle_spent", 40, false, () -> {
            Vec3 c = Vec3.atBottomCenterOf(plains);
            look(c.add(-6.5, 6, 10.5), c.add(0, 0.8, 0));
        }));
        // 6: the uniques in the inventory, a tooltip open
        steps.add(new Step(null, 20, false, () -> {
            clear();
            survival();
            ServerPlayer p = player();
            p.getInventory().clearContent();
            List<String> first = List.of("rime_edge", "heart_of_winter", "colossus_maul", "crown_of_the_mound", "mirage_cloak");
            List<net.minecraft.world.item.Item> all = new ArrayList<>();
            for (String id : first) for (var u : RitualItems.UNIQUES) if (u.getId().getPath().equals(id)) all.add(u.get());
            for (var u : RitualItems.UNIQUES) if (!all.contains(u.get())) all.add(u.get());
            for (int k = 0; k < all.size(); k++) p.getInventory().setItem(k, RitualItems.makeUnique(all.get(k), k % 5 + 1));
            Vec3 c = Vec3.atBottomCenterOf(altars[0]);
            look(c.add(0, 1.62, 5.5), c.add(0, 1.2, 0));
        }));
        for (int k = 0; k < 5; k++) {
            int slot = k;
            steps.add(new Step("items_tooltip" + (k + 1), 25, true, () -> Minecraft.getInstance().execute(() -> openInventory(slot))));
        }
        steps.add(new Step("items_hotbar", 20, true, () -> Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.setScreen(null))));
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

    private static void setup() {
        ServerPlayer p = player();
        ServerLevel level = p.level();
        p.setData(com.mechanical.people.SpawnIntro.STATE, 2);
        for (String c : new String[] {"gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "weather clear",
                "time set 6000", "difficulty normal", "effect give @a resistance infinite 4 true", "effect give @a saturation infinite 1 true",
                "effect give @a regeneration infinite 4 true"}) cmd(c);
        int x0 = 60, z0 = 8;
        level.getChunk(x0 >> 4, z0 >> 4);
        int y = Math.clamp(level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0, z0) - 1, 64, 110);
        cmd("forceload add " + (x0 - 24) + " " + (z0 - 28) + " " + (x0 + 6 * GAP) + " " + (z0 + 28));
        Ritual.Group[] g = Ritual.Group.values();
        for (int k = 0; k < 6; k++) {
            int cx = x0 + k * GAP;
            BlockState top = switch (g[k]) {
                case COLD -> Blocks.SNOW_BLOCK.defaultBlockState();
                case SAND -> Blocks.SAND.defaultBlockState();
                case SWAMP -> Blocks.MUD.defaultBlockState();
                case MOUNTAIN -> Blocks.STONE.defaultBlockState();
                default -> Blocks.GRASS_BLOCK.defaultBlockState();
            };
            BlockState under = g[k] == Ritual.Group.SAND ? Blocks.SANDSTONE.defaultBlockState() : g[k] == Ritual.Group.MOUNTAIN ? Blocks.STONE.defaultBlockState()
                    : Blocks.DIRT.defaultBlockState();
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = cx - GAP / 2; x < cx + GAP / 2; x++)
                for (int z = z0 - 26; z <= z0 + 26; z++)
                    for (int yy = y - 4; yy <= y + 32; yy++)
                        level.setBlock(m.set(x, yy, z), yy < y ? under : yy == y ? top : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            altars[k] = RitualCircle.build(level, new BlockPos(cx, y + 1, z0), 3, g[k]);
            result.add("circle " + g[k].key() + " altar at " + altars[k].toShortString());
        }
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

    private static void spectator() {
        player().setGameMode(GameType.SPECTATOR);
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
