package com.mechanical;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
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
 * Dev only: with {@code treeshots.flag} in the game directory (first line: output folder) the client makes a flat world
 * "TreeShots" and takes pictures of standing trees being cut (1x1 and 2x2, axe and saw, third person and first person with
 * the real keys held), of trees falling, leaning and resting (with and without collision boxes) and of a thick log being
 * cut. Writes tree_result.txt and quits. Nothing happens without the flag file. Pattern: FlintShots.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class TreeShots {
    private static final String WORLD = "TreeShots";
    private static int stage = -1, ticks, step;
    private static File out;
    private static ArmorStand camera;
    private static int ground;
    private static FelledLogEntity log;
    private static final List<String> result = new ArrayList<>();
    private static final List<Object[]> STEPS = new ArrayList<>(); // {wait ticks, Runnable}

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (stage == -1) {
                File flag = new File(mc.gameDirectory, "treeshots.flag");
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
                script();
                stage = 0;
            }
            if (stage < 0) return;
            if (stage == 0) {
                if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) mc.gui.setScreen(new TitleScreen());
                if (mc.gui.screen() instanceof TitleScreen) {
                    mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                    mc.createWorldOpenFlows().createFreshLevel(WORLD,
                            new LevelSettings(WORLD, GameType.SURVIVAL, LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
                            new WorldOptions(78L, false, false),
                            reg -> reg.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                            new TitleScreen());
                    stage = 1;
                    ticks = 0;
                }
                return;
            }
            if (mc.player == null || mc.getSingleplayerServer() == null) return;
            ticks++;
            mc.options.pauseOnLostFocus = false;
            if (stage == 1) {
                if (mc.gui.screen() != null) mc.gui.setScreen(null);
                if (ticks < 80) return;
                stage = 2;
                ticks = 0;
                return;
            }
            if (camera != null) camera.setOldPosAndRot();
            if (trace != null) {
                String n = trace;
                server(() -> {
                    for (FelledLogEntity f : logs(level()))
                        if (f.size() >= 7) {
                            String at = String.format(java.util.Locale.ROOT, "  %s server: (%.2f, %.2f, %.2f) tilt %.2f", n, f.getX(), f.getY() - ground, f.getZ(), f.tilt());
                            if (!at.equals(lastTrace)) result.add(lastTrace = at);
                        }
                });
            }
            if (step >= STEPS.size()) {
                Files.write(new File(out, "tree_result.txt").toPath(), result);
                stage = -2;
                mc.stop();
                return;
            }
            Object[] s = STEPS.get(step);
            if (ticks < (int) s[0]) return;
            ((Runnable) s[1]).run();
            step++;
            ticks = 0;
        } catch (Throwable e) {
            result.add("error: " + e);
            for (StackTraceElement el : e.getStackTrace()) if (el.getClassName().startsWith("com.mechanical")) result.add("  at " + el);
            try {
                Files.write(new File(out, "tree_result.txt").toPath(), result);
            } catch (Exception ignored) {}
            stage = -2;
            mc.stop();
        }
    }

    private static String trace, lastTrace;

    private static List<? extends FelledLogEntity> logs(net.minecraft.world.level.Level level) {
        return level.getEntitiesOfClass(FelledLogEntity.class, new AABB(-20, ground - 4, -20, 24, ground + 16, 20));
    }

    private static void then(int wait, Runnable r) {
        STEPS.add(new Object[] {wait, r});
    }

    private static Minecraft mc() {
        return Minecraft.getInstance();
    }

    private static void server(Runnable r) {
        mc().getSingleplayerServer().execute(r);
    }

    private static ServerPlayer player() {
        return mc().getSingleplayerServer().getPlayerList().getPlayers().get(0);
    }

    private static ServerLevel level() {
        return player().level();
    }

    private static void cmd(String c) {
        var server = mc().getSingleplayerServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
    }

    private static void shot(String name) {
        Screenshot.takeScreenshot(mc().gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(new File(out, "tree_" + name + ".png"));
            } catch (Exception e) {
                result.add("shot " + name + " failed: " + e);
            }
        });
    }

    private static void hud(boolean shown) {
        if (mc().gui.hud.isHidden() == shown) mc().gui.hud.toggle();
    }

    private static void view(Vec3 at, Vec3 target) {
        Minecraft mc = mc();
        if (camera == null || camera.level() != mc.level) {
            camera = new ArmorStand(EntityTypes.ARMOR_STAND, mc.level);
            camera.setInvisible(true);
        }
        Vec3 d = target.subtract(at);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        camera.setPos(at.x, at.y - camera.getEyeHeight(), at.z);
        camera.setYRot(yaw);
        camera.setXRot(pitch);
        camera.setYHeadRot(yaw);
        camera.setOldPosAndRot();
        mc.setCameraEntity(camera);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        hud(false);
    }

    private static void firstPerson() {
        mc().setCameraEntity(mc().player);
        mc().options.setCameraType(CameraType.FIRST_PERSON);
        hud(true);
    }

    /** Stands the player at {@code feet} looking at {@code target}. */
    private static void stand(Vec3 feet, Vec3 target) {
        Vec3 d = target.subtract(feet.add(0, 1.62, 0));
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        ServerPlayer p = player();
        p.teleportTo(p.level(), feet.x, feet.y, feet.z, java.util.Set.of(), yaw, pitch, true);
        p.setYHeadRot(yaw);
        p.setYBodyRot(yaw);
    }

    /** A natural tree: a {@code width} x {@code width} trunk {@code height} high from {@code foot} towards +x and +z, a crown on top. */
    private static void tree(BlockPos foot, int width, int height, Block wood, Block leaves) {
        ServerLevel l = level();
        BlockState leaf = leaves.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1).setValue(LeavesBlock.PERSISTENT, false);
        for (int y = height - 2; y <= height; y++) {
            int r = y == height ? 1 : 2;
            for (int x = -r; x < width + r; x++) for (int z = -r; z < width + r; z++) {
                if ((x == -r || x == width + r - 1) && (z == -r || z == width + r - 1)) continue;
                int far = Math.max(0, Math.max(-x, x - width + 1)) + Math.max(0, Math.max(-z, z - width + 1)) + Math.max(0, y - height + 1);
                l.setBlock(foot.offset(x, y, z), leaf.setValue(LeavesBlock.DISTANCE, Math.max(1, far)), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        for (int x = 0; x < width; x++) for (int z = 0; z < width; z++)
            for (int y = 0; y < height; y++) l.setBlock(foot.offset(x, y, z), wood.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static void clear() {
        cmd("kill @e[type=!player]");
        cmd("fill -20 " + ground + " -20 24 " + (ground + 16) + " 20 air");
    }

    private static void script() {
        then(1, () -> server(() -> {
            for (String c : List.of("time set noon", "gamerule advance_time false", "weather clear", "gamerule spawn_mobs false", "gamerule random_tick_speed 0")) cmd(c);
            ground = level().getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
            result.add("ground " + ground);
        }));
        then(30, () -> {});
        // ---- standing trees, mid-cut
        for (int width = 1; width <= 2; width++) for (boolean axe : new boolean[] {true, false}) standing(width, axe);
        for (double off : new double[] {1.25, 0.75}) contact(off);
        // ---- falling, leaning, resting. The tree stands at 0,0 and falls east; seen from the south.
        fall("free", 1, 8, l -> {});
        fall("wall", 1, 8, l -> cmd("fill 5 " + ground + " 0 5 " + (ground + 6) + " 0 stone_bricks"));
        fall("boulder", 1, 9, l -> {
            cmd("fill 6 " + ground + " -1 7 " + ground + " 1 cobblestone");
            cmd("fill 6 " + (ground + 1) + " 0 6 " + (ground + 1) + " 0 mossy_cobblestone");
        });
        fall("tree", 1, 8, l -> tree(new BlockPos(5, ground, 0), 1, 10, Blocks.BIRCH_LOG, Blocks.BIRCH_LEAVES));
        fall("thick_wall", 2, 9, l -> cmd("fill 7 " + ground + " -1 7 " + (ground + 5) + " 0 stone_bricks"));
        fall("thick_free", 2, 9, l -> {});
        thickCut();
        then(10, () -> {});
    }

    private static void standing(int width, boolean axe) {
        String name = width + "x" + width + "_" + (axe ? "axe" : "saw");
        BlockPos at = new BlockPos(0, 0, 0);
        double mid = width / 2.0;
        then(5, () -> {
            firstPerson();
            server(() -> {
                clear();
                tree(new BlockPos(0, ground, 0), width, 7, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
                ItemStack tool = new ItemStack(axe ? Mechanical.FLINT_AXE.get() : Bronze.BRONZE_SAW.get());
                player().setItemInHand(InteractionHand.MAIN_HAND, tool);
                // south of the trunk's western block, looking at its south face one block up
                stand(new Vec3(0.5, ground, width + 1.25), new Vec3(0.5, ground + 1.45, width));
            });
        });
        // first person with the real key held: the axe by the left button (as a player would), the saw by the right
        then(30, () -> shot(name + "_fp_rest"));
        then(1, () -> (axe ? mc().options.keyAttack : mc().options.keyUse).setDown(true));
        if (axe) {
            then(22, () -> shot(name + "_fp_a"));
            then(5, () -> shot(name + "_fp_b"));
            then(5, () -> shot(name + "_fp_c"));
            then(5, () -> shot(name + "_fp_d"));
        } else {
            then(14, () -> shot(name + "_fp_a"));
            then(4, () -> shot(name + "_fp_b"));
            then(4, () -> shot(name + "_fp_c"));
        }
        then(1, () -> {
            mc().options.keyAttack.setDown(false);
            result.add(name + ": after real key, cut " + progress(mc().level, width) + " using " + mc().player.isUsingItem() + " hit " + mc().hitResult.getType());
        });
        // third person: the axe's blows from the server (the same swing and work a held button gives), the saw with the key held
        then(25, () -> server(() -> {
            BlockPos p = new BlockPos(0, ground + 1, width - 1);
            ItemStack tool = player().getMainHandItem();
            int guard = 0;
            while (progress(level(), width) < (width == 1 && !axe ? 0.3 : 0.5) && guard++ < 60) TreeCutBlock.work(level(), player(), p, axe ? TreeCutBlock.axeChops(tool) : TreeCutBlock.SAW_STROKES, axe, tool, n -> {});
        }));
        then(10, () -> view(new Vec3(3.1 + width - 1, ground + 2.3, width + 2.1), new Vec3(mid - 0.2, ground + 1.35, width)));
        if (axe) {
            then(20, () -> shot(name + "_tp_rest"));
            then(1, () -> server(() -> player().swing(InteractionHand.MAIN_HAND, new net.minecraft.world.item.component.SwingAnimation(
                    net.minecraft.world.item.SwingAnimationType.WHACK, TreeCutBlock.SIDE_CHOP_TICKS), true)));
            then(2, () -> shot(name + "_tp_a")); // struck
            then(5, () -> shot(name + "_tp_b"));
            then(6, () -> shot(name + "_tp_c")); // wound back
            then(8, () -> server(() -> player().swing(InteractionHand.MAIN_HAND, new net.minecraft.world.item.component.SwingAnimation(
                    net.minecraft.world.item.SwingAnimationType.WHACK, TreeCutBlock.SIDE_CHOP_TICKS), true)));
            then(2, () -> view(new Vec3(width + 3.2, ground + 1.9, width + 0.55), new Vec3(mid, ground + 1.35, width + 0.35)));
            then(1, () -> shot(name + "_side_swing"));
        } else {
            // back to first person to take hold again, then step the camera out with the button still down
            then(1, () -> {
                firstPerson();
                mc().options.keyUse.setDown(true);
            });
            then(6, () -> view(new Vec3(3.1 + width - 1, ground + 2.3, width + 2.1), new Vec3(mid - 0.2, ground + 1.35, width)));
            then(3, () -> shot(name + "_tp_a"));
            then(4, () -> shot(name + "_tp_b"));
            then(1, () -> view(new Vec3(width + 3.2, ground + 1.9, width + 0.55), new Vec3(mid, ground + 1.35, width + 0.35)));
            then(2, () -> shot(name + "_side_swing"));
            then(1, () -> {
                result.add(name + ": third person using " + mc().player.isUsingItem() + " cut " + progress(mc().level, width));
                mc().options.keyUse.setDown(false);
            });
        }
        // the cut itself with nobody in the way: from the mouth, the side, and behind
        then(12, () -> server(() -> {
            player().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            stand(new Vec3(-8, ground, 8), new Vec3(0, ground, 0));
        }));
        then(10, () -> view(new Vec3(mid + 0.9, ground + 2.1, width + 1.7), new Vec3(mid, ground + 1.5, width - 0.3)));
        then(8, () -> shot(name + "_cut_front"));
        then(1, () -> view(new Vec3(width + 1.9, ground + 1.75, mid + 0.25), new Vec3(mid, ground + 1.5, mid)));
        then(8, () -> shot(name + "_cut_east"));
        then(1, () -> view(new Vec3(-0.9, ground + 2.0, -1.5), new Vec3(mid, ground + 1.5, mid)));
        then(8, () -> shot(name + "_cut_back"));
        then(1, () -> server(() -> { // nearly through: the far blocks open
            ItemStack tool = new ItemStack(axe ? Mechanical.FLINT_AXE.get() : Bronze.BRONZE_SAW.get());
            BlockPos p = new BlockPos(0, ground + 1, width - 1);
            int guard = 0;
            while (progress(level(), width) < (width == 1 ? 0.75 : 0.85) && guard++ < 60) TreeCutBlock.work(level(), player(), p, axe ? TreeCutBlock.axeChops(tool) : TreeCutBlock.SAW_STROKES, axe, tool, n -> {});
            result.add(name + ": deep cut " + progress(level(), width));
        }));
        then(10, () -> shot(name + "_deep_back"));
        then(1, () -> view(new Vec3(width + 1.9, ground + 1.75, mid + 0.25), new Vec3(mid, ground + 1.5, mid)));
        then(8, () -> shot(name + "_deep_east"));
    }

    /** Straight from the side: a blow tick by tick, then the saw held, standing {@code off} from the trunk's face. */
    private static void contact(double off) {
        String name = "contact_" + (off > 1 ? "far" : "near");
        for (boolean axe : new boolean[] {true, false}) {
            then(5, () -> {
                firstPerson();
                server(() -> {
                    clear();
                    tree(new BlockPos(0, ground, 0), 1, 7, Blocks.OAK_LOG, Blocks.OAK_LEAVES);
                    ItemStack tool = new ItemStack(axe ? Mechanical.FLINT_AXE.get() : Bronze.BRONZE_SAW.get());
                    player().setItemInHand(InteractionHand.MAIN_HAND, tool);
                    stand(new Vec3(0.5, ground, 1 + off), new Vec3(0.5, ground + 1.45, 1));
                    TreeCutBlock.work(level(), player(), new BlockPos(0, ground + 1, 0), 4, axe, tool, n -> {});
                });
            });
            if (axe) {
                then(20, () -> view(new Vec3(4.2, ground + 1.6, 1.4), new Vec3(0.5, ground + 1.35, 1.4)));
                then(20, () -> server(() -> player().swing(InteractionHand.MAIN_HAND, new net.minecraft.world.item.component.SwingAnimation(
                        net.minecraft.world.item.SwingAnimationType.WHACK, TreeCutBlock.SIDE_CHOP_TICKS), true)));
                for (int t = 1; t <= 20; t++) {
                    int tt = t;
                    then(1, () -> shot(name + "_axe_" + tt));
                }
                then(1, () -> view(new Vec3(0.5, ground + 4.6, 1.5), new Vec3(0.5, ground + 1.3, 1.1))); // from above
                then(8, () -> server(() -> player().swing(InteractionHand.MAIN_HAND, new net.minecraft.world.item.component.SwingAnimation(
                        net.minecraft.world.item.SwingAnimationType.WHACK, TreeCutBlock.SIDE_CHOP_TICKS), true)));
                then(2, () -> shot(name + "_axe_top"));
            } else {
                then(20, () -> mc().options.keyUse.setDown(true));
                then(4, () -> view(new Vec3(4.2, ground + 1.6, 1.4), new Vec3(0.5, ground + 1.35, 1.4)));
                then(2, () -> shot(name + "_saw_a"));
                then(4, () -> shot(name + "_saw_b"));
                then(1, () -> view(new Vec3(0.5, ground + 4.6, 1.5), new Vec3(0.5, ground + 1.3, 1.1)));
                then(2, () -> shot(name + "_saw_top"));
                then(1, () -> {
                    result.add(name + " saw: using " + mc().player.isUsingItem());
                    mc().options.keyUse.setDown(false);
                });
            }
        }
    }

    private static double progress(net.minecraft.world.level.Level level, int width) {
        return level.getBlockEntity(new BlockPos(0, ground + 1, width - 1)) instanceof TreeCutBlockEntity c ? c.progress() : -1;
    }

    private static void fall(String name, int width, int height, java.util.function.Consumer<ServerLevel> obstacle) {
        Vec3[] cam = new Vec3[2];
        then(5, () -> {
            cam[0] = new Vec3(4.5, 0, 11.5);
            cam[1] = new Vec3(4.0, 0, 0.5);
            view(cam[0].add(0, ground + 4.0, 0), cam[1].add(0, ground + 2.6, 0));
            server(() -> {
                LogShots.showShapes = false;
                clear();
                stand(new Vec3(-9, ground, 9), new Vec3(0, ground, 0));
                obstacle.accept(level());
                tree(new BlockPos(0, ground, 0), width, height, width == 2 ? Blocks.SPRUCE_LOG : Blocks.OAK_LOG, width == 2 ? Blocks.SPRUCE_LEAVES : Blocks.OAK_LEAVES);
            });
        });
        then(30, () -> server(() -> {
            BlockPos foot = new BlockPos(0, ground, 0);
            TreeFelling.Tree t = TreeFelling.find(level(), foot);
            FallingTreeEntity f = TreeFelling.fell(level(), foot, t, Direction.EAST, player(), ItemStack.EMPTY);
            result.add(name + ": " + t.logs().size() + " logs, stops at " + f.stop() + " degrees");
        }));
        then(14, () -> {
            shot(name + "_mid");
            trace = name;
        });
        then(7, () -> shot(name + "_late"));
        then(3, () -> shot(name + "_last"));
        then(4, () -> shot(name + "_landed_early"));
        then(60, () -> {
            shot(name + "_rest");
            for (FelledLogEntity f : mc().level.getEntitiesOfClass(FelledLogEntity.class, new AABB(-20, ground - 4, -20, 24, ground + 16, 20)))
                result.add(String.format(java.util.Locale.ROOT, "  %s log: %d blocks thick %s pos (%.2f, %.2f, %.2f) yaw %.0f tilt %.2f (%.0f deg)", name, f.size(),
                        f.size() > 0 && f.slice(0).size() > 1, f.getX(), f.getY() - ground, f.getZ(), f.getYRot(), f.tilt(), Math.toDegrees(Math.atan(f.tilt()))));
        });
        then(1, () -> {
            trace = null;
            LogShots.showShapes = true;
        });
        then(5, () -> shot(name + "_rest_boxes"));
        then(1, () -> view(new Vec3(3.2, ground + 2.4, 4.6), new Vec3(4.0, ground + 1.6, 0.5)));
        then(8, () -> shot(name + "_close_boxes"));
        then(1, () -> LogShots.showShapes = false);
        then(5, () -> shot(name + "_close"));
        // straight from the side, level with the touching point
        then(1, () -> {
            FelledLogEntity f = logs(mc().level).stream().max(java.util.Comparator.comparingInt(FelledLogEntity::size)).orElseThrow();
            double x = name.equals("boulder") ? 6.0 : name.endsWith("wall") ? (name.startsWith("thick") ? 7.0 : 5.0) : name.equals("tree") ? 5.0 : f.getX();
            double y = f.getY() + (x - f.getX()) * f.tilt();
            view(new Vec3(x - 0.2, y + 0.1, 3.3), new Vec3(x - 0.2, y + 0.1, 0.5));
        });
        then(8, () -> shot(name + "_contact"));
        then(1, () -> view(new Vec3(1.2, ground + 1.1, 3.6), new Vec3(1.2, ground + 1.0, 0.5)));
        then(8, () -> shot(name + "_foot"));
        // the root end and the far end, from the other side
        then(1, () -> view(new Vec3(-1.6, ground + 2.6, -2.8), new Vec3(2.2, ground + 1.2, 0.5)));
        then(8, () -> shot(name + "_root"));
    }

    /** The thick log lying flat: looked at, then sawn part way, then chopped with the real key. */
    private static void thickCut() {
        then(5, () -> server(() -> {
            // the longest log of the last tree (thick_free)
            log = null;
            for (FelledLogEntity f : level().getEntitiesOfClass(FelledLogEntity.class, new AABB(-20, ground - 4, -20, 24, ground + 16, 20)))
                if (log == null || f.size() > log.size()) log = f;
            result.add("thick log: " + log.size() + " blocks, thick " + log.thick() + " length " + log.length());
        }));
        then(5, () -> view(log.position().add(-2.5, 3.2, 5.0), log.position().add(0, 0.8, 0)));
        then(10, () -> shot("thick_lying"));
        then(1, () -> server(() -> {
            int i = log.size() / 2;
            double z = log.localCell(i).z;
            Vec3 mid = log.toWorld(new Vec3(0, 0, z));
            player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Bronze.BRONZE_SAW.get()));
            stand(new Vec3(mid.x, ground, mid.z + 2.2), mid.add(0, 1.0, 0.9));
        }));
        then(20, () -> {
            firstPerson();
            mc().options.keyUse.setDown(true);
        });
        then(30, () -> shot("thick_saw_fp"));
        then(45, () -> view(log.position().add(-1.8, 2.8, 3.8), log.position().add(0, 0.9, 0)));
        then(4, () -> shot("thick_saw_tp"));
        then(1, () -> {
            result.add("thick saw: using " + mc().player.isUsingItem());
            mc().options.keyUse.setDown(false);
        });
        then(5, () -> server(() -> player().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY)));
        then(5, () -> server(() -> stand(new Vec3(-8, ground, 8), new Vec3(0, ground, 0))));
        then(10, () -> shot("thick_midcut"));
        then(1, () -> view(log.position().add(0.3, 3.4, 1.9), log.position().add(0, 1.2, 0)));
        then(8, () -> shot("thick_midcut_close"));
        then(1, () -> LogShots.showShapes = true);
        then(5, () -> shot("thick_midcut_boxes"));
        then(1, () -> {
            LogShots.showShapes = false;
            server(() -> { // a fresh thick log, chopped with the left button held
                cmd("kill @e[type=mechanical:felled_log]");
                List<BlockPos> offsets = new ArrayList<>();
                List<BlockState> states = new ArrayList<>();
                for (int x = 0; x < 2; x++) for (int z = 0; z < 2; z++) for (int y = 0; y < 6; y++) {
                    offsets.add(new BlockPos(x, y, z));
                    states.add(Blocks.SPRUCE_LOG.defaultBlockState());
                }
                FelledLogEntity.land(level(), new BlockPos(0, ground, 0), Direction.EAST, offsets, states);
            });
        });
        then(30, () -> server(() -> {
            log = level().getEntitiesOfClass(FelledLogEntity.class, new AABB(-20, ground - 4, -20, 24, ground + 16, 20)).get(0);
            double z = log.localCell(log.size() / 2).z;
            Vec3 mid = log.toWorld(new Vec3(0, 0, z));
            player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Mechanical.FLINT_AXE.get()));
            stand(new Vec3(mid.x, ground, mid.z + 2.2), mid.add(0, 1.2, 0.9));
        }));
        then(20, () -> {
            firstPerson();
            mc().options.keyAttack.setDown(true);
        });
        then(90, () -> shot("thick_chop_fp"));
        then(1, () -> view(log.position().add(-1.8, 2.8, 3.8), log.position().add(0, 0.9, 0)));
        then(8, () -> shot("thick_chop_tp"));
        then(1, () -> {
            mc().options.keyAttack.setDown(false);
            server(() -> {
                player().setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                stand(new Vec3(-8, ground, 8), new Vec3(0, ground, 0));
            });
        });
        then(15, () -> view(log.position().add(0.3, 3.4, 1.9), log.position().add(0, 1.2, 0)));
        then(8, () -> shot("thick_chop_notch"));
    }

    private TreeShots() {}
}
