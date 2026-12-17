package com.mechanical;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import com.mechanical.client.wildlife.ElkwightRenderer;
import com.mechanical.wildlife.elkwight.Elkwight;
import com.mechanical.wildlife.elkwight.ElkwightAxeEntity;
import com.mechanical.wildlife.elkwight.Elkwights;
import com.mechanical.wildlife.elkwight.AntlerCrownBlock;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Dev only (like LogShots): with a file {@code bossshots.flag} in the game directory (its first line: an output folder),
 * the client opens the world "BossShots", builds a platform at y 200 and takes screenshots (boss_*.png) of the Elkwight
 * from the front and side, in each attack's telegraph pose, his glowing eyes at night, his carcass, the heavy axe and the
 * two trophies; then it quits. With "mother" on the flag's second line: the Mother Phantom instead (mother_*.png), with "draugr" the Draugr (draugr_*.png). Does nothing without the flag file.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class BossShots {
    private record Step(String shot, int delay, Runnable server) {}

    private static int stage = -1, ticks;
    private static File out;
    private static final List<String> result = new ArrayList<>();
    private static final List<Step> steps = new ArrayList<>();
    private static Vec3 base;
    private static Elkwight boss;
    private static boolean motherOnly, draugrOnly;
    private static com.mechanical.hostile.MotherPhantom mother;

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (stage == -1) {
                File flag = new File(mc.gameDirectory, "bossshots.flag");
                if (!flag.exists()) {
                    stage = -2;
                    return;
                }
                List<String> lines = Files.readAllLines(flag.toPath());
                motherOnly = lines.size() > 1 && lines.get(1).trim().equals("mother");
                draugrOnly = lines.size() > 1 && lines.get(1).trim().equals("draugr");
                out = new File(lines.get(0).trim());
                out.mkdirs();
                stage = 0;
            }
            if (stage < 0) return;
            if (stage == 0) {
                if (mc.gui.screen() instanceof TitleScreen) {
                    mc.createWorldOpenFlows().openWorld("BossShots", () -> {});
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
                if (mc.player.isDeadOrDying()) mc.player.respawn();
                if (mc.gui.screen() != null) mc.gui.setScreen(null);
                if (ticks < 100) return;
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                server.execute(BossShots::setup);
                if (motherOnly) motherPlan();
                else if (draugrOnly) draugrPlan();
                else plan();
                stage = 2;
                ticks = 0;
                return;
            }
            int i = stage - 2;
            if (i >= steps.size()) {
                if (ticks < 20) return;
                Files.write(new File(out, "boss_result.txt").toPath(), result);
                stage = -2;
                mc.stop();
                return;
            }
            Step s = steps.get(i);
            if (ticks == 1) server.execute(s.server());
            if (ticks == 2) mc.gui.hud.getChat().clearMessages(false);
            if (ticks < s.delay()) return;
            if (s.shot() != null) shot(mc, s.shot());
            if ("boss_front".equals(s.shot()) && !mc.gui.hud.isHidden()) mc.gui.hud.toggle(); // the rest without the HUD
            stage++;
            ticks = 0;
        } catch (Exception e) {
            result.add("error: " + e);
            try {
                Files.write(new File(out, "boss_result.txt").toPath(), result);
            } catch (Exception ignored) {}
            stage = -2;
            mc.stop();
        }
    }

    private static void pose(int action, float progress) {
        boss.showAction(action);
        ElkwightRenderer.shotProgress = progress;
    }

    private static void plan() {
        steps.add(new Step(null, 80, () -> look(base.add(0.5, 2.4, -8.5), 0, 6))); // chunks round the platform load
        steps.add(new Step("boss_front", 30, () -> pose(Elkwight.IDLE, 0)));
        steps.add(new Step("boss_close", 30, () -> look(base.add(0.5, 1.4, -5.5), 0, 0)));
        steps.add(new Step("boss_close_quarter", 30, () -> look(base.add(-3.4, 1.6, -3.4), -45, 0)));
        steps.add(new Step("boss_close_head", 30, () -> look(base.add(-1.2, 1.9, -3.2), -22, 2)));
        steps.add(new Step("boss_close_back", 30, () -> look(base.add(3.0, 2.0, 5.5), 150, 6)));
        steps.add(new Step("boss_side", 30, () -> look(base.add(-9.0, 2.4, 0.5), -90, 6)));
        steps.add(new Step("boss_chop", 30, () -> {
            look(base.add(-6.0, 2.6, -6.0), -45, 8);
            pose(Elkwight.CHOP_WIND, 0.7F);
        }));
        steps.add(new Step("boss_spin", 30, () -> pose(Elkwight.SPIN_WIND, 0.55F)));
        steps.add(new Step("boss_sweep", 30, () -> pose(Elkwight.SWEEP_WIND, 0.5F)));
        steps.add(new Step("boss_throw", 30, () -> {
            look(base.add(-9.0, 2.4, 0.5), -90, 6);
            pose(Elkwight.THROW_WIND, 0.9F);
        }));
        steps.add(new Step("boss_wave", 30, () -> {
            look(base.add(-6.0, 2.6, -6.0), -45, 8);
            pose(Elkwight.WAVE_WIND, 0.95F);
        }));
        steps.add(new Step("boss_eat", 30, () -> pose(Elkwight.EAT, 0.5F)));
        steps.add(new Step("boss_night", 40, () -> {
            cmd("time set 18000");
            look(base.add(0.5, 3.0, -9.5), 0, 8);
            pose(Elkwight.IDLE, 0);
        }));
        steps.add(new Step(null, 10, () -> cmd("time set 6000")));
        steps.add(new Step("boss_carcass", 40, () -> {
            ServerLevel level = player().level();
            CarcassEntity body = CarcassEntity.of(level, boss);
            body.setPos(base.add(0, 0, 0));
            body.setYRot(90);
            boss.discard();
            level.addFreshEntity(body);
            ElkwightAxeEntity.dropAt(level, base.add(6.5, 0, 4.0), 30);
            look(base.add(-5.0, 4.5, -5.0), -45, 35);
        }));
        steps.add(new Step("boss_axe", 30, () -> look(base.add(6.5, 3.2, 1.0), 0, 50)));
        steps.add(new Step("boss_trophies", 40, () -> {
            ServerLevel level = player().level();
            BlockPos t = BlockPos.containing(base.add(8, 0, 0));
            for (int x = -3; x <= 3; x++) for (int y = 0; y <= 4; y++) level.setBlockAndUpdate(t.offset(x, y, 3), Blocks.SPRUCE_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(t, Elkwights.AXE_TROPHY.get().defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.NORTH));
            level.setBlockAndUpdate(t.offset(0, 3, 2), Elkwights.ANTLER_CROWN.get().defaultBlockState().setValue(AntlerCrownBlock.FACING, Direction.NORTH));
            look(Vec3.atBottomCenterOf(t).add(0, 1.8, -5.5), 0, 5);
        }));
    }

    private static void motherPlan() {
        steps.add(new Step(null, 80, () -> look(base.add(0.5, 3.4, -9.5), 0, -5)));
        steps.add(new Step("mother_front", 30, () -> {}));
        steps.add(new Step("mother_quarter", 30, () -> look(base.add(-5.5, 5.4, -6.0), -42, 3)));
        steps.add(new Step("mother_spit", 30, () -> {
            mother.setAction(com.mechanical.hostile.MotherPhantom.SPIT);
            look(base.add(-3.5, 4.4, -7.0), -25, -5);
        }));
        steps.add(new Step("mother_warn", 30, () -> {
            mother.setAction(com.mechanical.hostile.MotherPhantom.WARN);
            look(base.add(-5.0, 2.0, -9.5), -27, -18);
        }));
        steps.add(new Step("mother_dive", 30, () -> {
            mother.setAction(com.mechanical.hostile.MotherPhantom.DIVE);
            mother.setXRot(45);
            look(base.add(-9.5, 4.0, 0.5), -90, 0);
        }));
        steps.add(new Step("mother_shadow", 30, () -> {
            mother.setAction(com.mechanical.hostile.MotherPhantom.FLY);
            mother.snapTo(base.x, base.y + 12, base.z, 180, 0);
            look(base.add(-9.5, 3.0, -9.5), -45, 18);
        }));
        steps.add(new Step("mother_grounded", 40, () -> {
            mother.snapTo(base.x, base.y, base.z, 180, 0);
            mother.setAction(com.mechanical.hostile.MotherPhantom.GROUNDED);
            look(base.add(-5.5, 2.4, -7.0), -38, 12);
        }));
        steps.add(new Step("mother_brood", 70, () -> { // a real fight, with a golem for prey: her flight, the brood, the fangs
            ServerLevel level = player().level();
            var golem = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(level, EntitySpawnReason.COMMAND);
            golem.snapTo(base.x, base.y, base.z, 180, 0);
            golem.setNoAi(true);
            level.addFreshEntity(golem);
            mother.snapTo(base.x, base.y + 14, base.z + 10, 180, 0);
            mother.setAction(com.mechanical.hostile.MotherPhantom.FLY);
            mother.setNoAi(false);
            mother.setTarget(golem);
            look(base.add(0.5, 0.2, -13.0), 0, -35);
        }));
        for (int i = 1; i <= 36; i++) steps.add(new Step("mother_fight" + i, 12, () -> look(base.add(0.5, 0.2, -13.0), 0, -22)));
        steps.add(new Step("mother_spear", 40, () -> player().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(com.mechanical.hostile.HostileMobs.FANG_SPEAR.get()))));
        steps.add(new Step("mother_carcass", 60, () -> {
            ServerLevel level = player().level();
            CarcassEntity body = CarcassEntity.of(level, mother);
            body.setPos(base);
            mother.discard();
            level.addFreshEntity(body);
            look(base.add(-5.0, 4.5, -5.0), -45, 35);
        }));
    }

    /** One draugr of the given kind (a ZombieLook, "crawler" or a vanilla type), held still unless {@code ai}; on the grass it comes up out of the ground. */
    private static net.minecraft.world.entity.monster.zombie.Zombie draugr(String kind, double x, double z, float yaw, boolean ai) {
        ServerLevel level = player().level();
        var type = switch (kind) {
            case "husk" -> net.minecraft.world.entity.EntityTypes.HUSK;
            case "drowned" -> net.minecraft.world.entity.EntityTypes.DROWNED;
            case "villager" -> net.minecraft.world.entity.EntityTypes.ZOMBIE_VILLAGER;
            default -> net.minecraft.world.entity.EntityTypes.ZOMBIE;
        };
        var zombie = (net.minecraft.world.entity.monster.zombie.Zombie) type.create(level, EntitySpawnReason.COMMAND);
        boolean crawler = kind.equals("crawler");
        if (type == net.minecraft.world.entity.EntityTypes.ZOMBIE) {
            var look = crawler ? Undead.ZombieLook.THRALL : Undead.ZombieLook.valueOf(kind);
            do zombie.setUUID(java.util.UUID.randomUUID()); while (Undead.zombieLook(zombie) != look);
        }
        if (crawler) zombie.addTag(com.mechanical.hostile.DraugrGoals.CRAWLER_TAG);
        zombie.snapTo(base.x + x, base.y, base.z + z, yaw, 0);
        zombie.yBodyRot = zombie.yHeadRot = yaw;
        level.addFreshEntity(zombie);
        zombie.setNoAi(!ai);
        if (!ai) zombie.setPose(crawler ? net.minecraft.world.entity.Pose.SITTING : net.minecraft.world.entity.Pose.STANDING);
        return zombie;
    }

    private static net.minecraft.world.entity.Mob magic(int which, double x, double z, float yaw, boolean ai) {
        var type = List.of(com.mechanical.hostile.NightMagic.NECROMANCER, com.mechanical.hostile.NightMagic.RUNIC_DRAUGR, com.mechanical.hostile.NightMagic.MARA,
                com.mechanical.hostile.NightMagic.GAST).get(which).get();
        var mob = (net.minecraft.world.entity.Mob) type.create(player().level(), EntitySpawnReason.COMMAND);
        mob.snapTo(base.x + x, base.y, base.z + z, yaw, 0);
        mob.yBodyRot = mob.yHeadRot = yaw;
        player().level().addFreshEntity(mob);
        mob.setNoAi(!ai);
        if (!ai) mob.setPose(net.minecraft.world.entity.Pose.STANDING);
        return mob;
    }

    private static void draugrPlan() {
        List<net.minecraft.world.entity.monster.zombie.Zombie> row = new ArrayList<>();
        var kinds = List.of("BRUTE", "GAUNT", "WARRIOR", "crawler");
        var others = List.of("husk", "drowned", "villager");
        steps.add(new Step(null, 80, () -> {
            cmd("time set 12900");
            cmd("clear @a");
            cmd("effect give @a night_vision infinite 0 true");
            look(base.add(0.5, 0.6, -4.5), 0, 4);
        }));
        steps.add(new Step("b_front", 40, () -> {
            for (int i = 0; i < 4; i++) row.add(draugr(kinds.get(i), 3 - i * 1.8, 0, 180, false));
        }));
        steps.add(new Step("b_left", 30, () -> look(base.add(-4.4, 0.6, -3.2), -42, 6)));
        steps.add(new Step("b_right", 30, () -> look(base.add(5.4, 0.6, -3.2), 42, 6)));
        steps.add(new Step("b_back", 30, () -> look(base.add(0.5, 1.0, 4.8), 180, 8)));
        steps.add(new Step("b_angry", 30, () -> {
            look(base.add(-4.4, 0.6, -3.2), -42, 6);
            row.forEach(z -> z.setAggressive(true));
        }));
        steps.add(new Step("b_angry_front", 20, () -> look(base.add(0.5, 0.6, -4.5), 0, 4)));
        steps.add(new Step("b_wind", 17, () -> {
            row.get(0).setPose(net.minecraft.world.entity.Pose.ROARING);
            row.get(1).setPose(net.minecraft.world.entity.Pose.ROARING);
            row.get(2).setPose(net.minecraft.world.entity.Pose.SLIDING);
        }));
        steps.add(new Step("b_slam", 5, () -> row.get(0).setPose(net.minecraft.world.entity.Pose.DIGGING)));
        steps.add(new Step("b_dying", 9, () -> row.forEach(z -> z.kill(player().level()))));
        steps.add(new Step("b_dead", 45, () -> look(base.add(-4.4, 1.6, -3.2), -42, 20)));
        steps.add(new Step("c_front", 40, () -> {
            cmd("kill @e[type=!player]");
            row.clear();
            for (int i = 0; i < 3; i++) row.add(draugr(others.get(i), 2 - i * 1.5, 0, 180, false));
            look(base.add(0.5, 0.6, -3.6), 0, 4);
        }));
        steps.add(new Step("c_left", 30, () -> look(base.add(-3.4, 0.6, -2.8), -42, 6)));
        steps.add(new Step("c_back", 30, () -> look(base.add(0.5, 1.0, 4.0), 180, 8)));
        steps.add(new Step(null, 60, () -> { // up out of the ground, then after the golem
            cmd("kill @e[type=!player]");
            row.clear();
            for (int i = 0; i < 4; i++) row.add(draugr(kinds.get(i), 3 - i * 1.8, 1, 180, true));
        }));
        steps.add(new Step(null, 8, () -> {
            var golem = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(player().level(), EntitySpawnReason.COMMAND);
            golem.snapTo(base.x, base.y, base.z - 9, 0, 0);
            golem.setNoAi(true);
            player().level().addFreshEntity(golem);
            row.forEach(z -> z.setTarget(golem));
            look(base.add(-5.5, 0.6, -5.5), -90, 6);
        }));
        for (int i = 1; i <= 20; i++) steps.add(new Step("b_hunt" + i, 6, () -> {}));
        // the magic of the night
        List<net.minecraft.world.entity.Mob> four = new ArrayList<>();
        steps.add(new Step("m_front", 40, () -> {
            cmd("kill @e[type=!player]");
            for (int i = 0; i < 4; i++) four.add(magic(i, 3 - i * 2, 0, 180, false));
            look(base.add(0.5, 0.8, -5), 0, 4);
        }));
        steps.add(new Step("m_left", 30, () -> look(base.add(-4.4, 0.8, -3.2), -42, 6)));
        steps.add(new Step("m_right", 30, () -> look(base.add(5.4, 0.8, -3.2), 42, 6)));
        steps.add(new Step("m_back", 30, () -> look(base.add(0.5, 1.0, 5), 180, 8)));
        steps.add(new Step("m_angry", 40, () -> {
            look(base.add(-4.4, 0.8, -3.2), -42, 6);
            four.forEach(z -> z.setAggressive(true));
        }));
        steps.add(new Step("m_act1", 14, () -> four.forEach(z -> z.setPose(net.minecraft.world.entity.Pose.ROARING))));
        steps.add(new Step("m_act2", 18, () -> look(base.add(0.5, 0.8, -5), 0, 4)));
        steps.add(new Step("m_dying", 10, () -> four.forEach(z -> z.kill(player().level()))));
        for (int i = 0; i < 4; i++) { // each with a prey of its own
            int k = i;
            steps.add(new Step(null, 20, () -> {
                cmd("kill @e[type=!player]");
                var golem = net.minecraft.world.entity.EntityTypes.IRON_GOLEM.create(player().level(), EntitySpawnReason.COMMAND);
                golem.snapTo(base.x + 1, base.y, base.z - 4, 0, 0);
                golem.setNoAi(true);
                player().level().addFreshEntity(golem);
                magic(k, 1, 4, 180, true).setTarget(golem);
                look(base.add(-6.5, 1.2, 0), -90, 8);
            }));
            for (int n = 1; n <= 12; n++) steps.add(new Step("m_hunt" + i + "_" + n, 9, () -> {}));
        }
    }

    private static ServerPlayer player() {
        return Minecraft.getInstance().getSingleplayerServer().getPlayerList().getPlayers().get(0);
    }

    private static void look(Vec3 at, float yaw, float pitch) {
        ServerPlayer p = player();
        p.teleportTo(p.level(), at.x, at.y, at.z, java.util.Set.of(), yaw, pitch, true);
    }

    private static void cmd(String c) {
        ServerPlayer p = player();
        p.level().getServer().getCommands().performPrefixedCommand(p.level().getServer().createCommandSourceStack().withSuppressedOutput(), c);
    }

    /** Server: a grass platform at y 199 far from spawn, the Elkwight in the middle, awake but held still. */
    private static void setup() {
        ServerPlayer p = player();
        ServerLevel level = p.level();
        base = new Vec3(Math.floor(p.getX()) + 4000.5, 200, Math.floor(p.getZ()) + 0.5);
        cmd("gamemode creative @a");
        cmd("time set 6000");
        cmd("weather clear");
        cmd("gamerule advance_time false");
        look(base.add(0.5, 2.4, -8.5), 0, 6);
        int x = (int) Math.floor(base.x), z = (int) Math.floor(base.z);
        cmd("forceload add " + (x - 16) + " " + (z - 16) + " " + (x + 16) + " " + (z + 16));
        cmd("fill " + (x - 14) + " 199 " + (z - 14) + " " + (x + 14) + " 199 " + (z + 14) + " grass_block");
        cmd("fill " + (x - 14) + " 200 " + (z - 14) + " " + (x + 14) + " 212 " + (z + 14) + " air");
        if (draugrOnly) return;
        if (motherOnly) {
            mother = com.mechanical.hostile.HostileMobs.MOTHER_PHANTOM.get().create(level, EntitySpawnReason.COMMAND);
            mother.snapTo(base.x, base.y + 5, base.z, 180, 0);
            mother.setNoAi(true);
            level.addFreshEntity(mother);
            return;
        }
        boss = Elkwights.ELKWIGHT.get().create(level, EntitySpawnReason.COMMAND);
        boss.setPos(base);
        boss.setYRot(180);
        boss.setYHeadRot(180);
        boss.yBodyRot = 180;
        boss.setNoAi(true);
        level.addFreshEntity(boss);
        boss.wake();
        result.add("boss at " + base + " health " + boss.getHealth());
    }

    private static void shot(Minecraft mc, String name) {
        mc.gui.hud.getChat().clearMessages(false);
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(new File(out, name + ".png"));
            } catch (Exception e) {
                result.add("screenshot " + name + " failed: " + e);
            }
        });
        result.add("shot " + name);
    }

    private BossShots() {}
}
