package com.mechanical.people;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import com.mechanical.Mechanical;
import com.mechanical.people.Neighbours.Placement;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Dev only (like TribeAiShots): with {@code stagefourshots.flag} in the game directory (its first line: an output folder)
 * the client makes a fresh flat world "StageFourShots", builds a full stage-3 neighbour camp (Settlements' own stage plans)
 * plus the stage-4 pieces of {@link StageFour} (Fire Pit, outer wall and gate with torches, two houses, the storehouse,
 * hide work and a knapping place) on a patch of grass with a hill under part of the wall, puts tribespeople about, takes
 * screenshots (stage4_*.png) by day and at dusk, writes stage4_result.txt and quits. Does nothing without the flag file.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class StageFourShots {
    private static final String WORLD = "StageFourShots";
    private static final Direction GATE = Direction.EAST; // camp-local x = world +x, z = world +z
    private static int stage = -1, ticks, shot;
    private static File out;
    private static final List<String> result = new ArrayList<>();
    private static BlockPos c;
    private static volatile boolean built;
    /** Line 2 of the flag file is "house": only the house shots. */
    private static boolean houseOnlyFlag, villageFlag;
    /** The burnt-out wall torch's close-up: eye and target, camp-local. */
    private static double[] unlit;
    /** The shots: name, time of day, eye (camp-local x, y above the camp floor, z), target (same). */
    private static final List<Object[]> SHOTS = new ArrayList<>();

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (stage == -1) {
                File flag = new File(mc.gameDirectory, "stagefourshots.flag");
                if (!flag.exists()) {
                    stage = -2;
                    return;
                }
                var flagLines = Files.readAllLines(flag.toPath());
                out = new File(flagLines.get(0).trim());
                houseOnlyFlag = flagLines.size() > 1 && flagLines.get(1).trim().equals("house");
                villageFlag = flagLines.size() > 1 && flagLines.get(1).trim().equals("village");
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
                    mc.getWindow().setWindowed(1600, 900);
                    mc.options.renderDistance().set(12);
                    mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                    mc.createWorldOpenFlows().createFreshLevel(WORLD,
                            new LevelSettings(WORLD, GameType.SPECTATOR, LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
                            new WorldOptions(4242L, false, false),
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
            switch (stage) {
                case 1 -> {
                    mc.options.pauseOnLostFocus = false;
                    if (mc.gui.screen() != null) mc.gui.setScreen(null);
                    if (ticks < 80) return;
                    if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                    mc.options.setCameraType(CameraType.FIRST_PERSON);
                    server.execute(() -> {
                        cmd("gamemode spectator @a");
                        cmd("time set 3000");
                        cmd("gamerule advance_time false");
                        cmd("gamerule advance_weather false");
                        cmd("gamerule spawn_mobs false");
                        cmd("weather clear");
                        ServerPlayer p = player();
                        p.teleportTo(p.level(), 0.5, -40, 0.5, java.util.Set.of(), 0, 30, true);
                    });
                    stage = 2;
                    ticks = 0;
                }
                case 2 -> { // chunks load round the spot, then build it all
                    if (ticks < 100) return;
                    if (ticks == 100) server.execute(() -> {
                        try {
                            build();
                        } catch (Exception e) {
                            result.add("build error: " + e);
                            for (var el : e.getStackTrace()) result.add("  at " + el);
                        }
                        built = true;
                    });
                    if (!built || ticks < 260) return;
                    stage = 3;
                    ticks = 0;
                }
                case 3 -> { // each shot: set the time and camera, wait for the client, take it
                    if (shot >= SHOTS.size()) {
                        Files.write(new File(out, "stage4_result.txt").toPath(), result);
                        stage = -2;
                        mc.stop();
                        return;
                    }
                    Object[] s = SHOTS.get(shot);
                    if (ticks == 1) server.execute(() -> {
                        ServerLevel level = player().level();
                        long d = 0;
                        while (com.mechanical.BloodMoon.isBloodNight(level, d)) d++; // a plain night for the dusk shots
                        cmd("time set " + (d * 24000 + (int) s[1]));
                        double[] e = (double[]) s[2], t = (double[]) s[3];
                        Vec3 eye = local(e);
                        int over = StageFour.ground(level, BlockPos.containing(eye)).getY() - c.getY();
                        look(eye.add(0, over > (houseOnlyFlag || villageFlag ? 2 : 4) ? 0 : over, 0), local(t)); // eye height over the ground there (not over a roof: inside a house)
                    });
                    if (ticks < 50) return;
                    take(mc, (String) s[0]);
                    shot++;
                    ticks = 0;
                }
                default -> {}
            }
        } catch (Exception e) {
            result.add("error: " + e);
            try {
                Files.write(new File(out, "stage4_result.txt").toPath(), result);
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

    private static Vec3 local(double[] l) {
        return new Vec3(c.getX() + 0.5 + l[0], c.getY() + l[1], c.getZ() + 0.5 + l[2]);
    }

    private static void look(Vec3 eye, Vec3 target) {
        Vec3 d = target.subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        ServerPlayer p = player();
        p.teleportTo(p.level(), eye.x, eye.y - p.getEyeHeight(), eye.z, java.util.Set.of(), yaw, pitch, true);
    }

    private static void shot(String name, int time, double ex, double ey, double ez, double tx, double ty, double tz) {
        SHOTS.add(new Object[] {name, time, new double[] {ex, ey, ez}, new double[] {tx, ty, tz}});
    }

    private static void place(ServerLevel level, List<Placement> plan) {
        for (Placement p : plan) level.setBlock(p.pos(), p.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static void build() {
        ServerLevel level = player().level();
        if (villageFlag) {
            villageBuild(level);
            return;
        }
        cmd("kill @e[type=!player]");
        int R = 44;
        // a clean square of grass: nothing standing on it (flat-world villages), three blocks of earth under the turf
        for (int x0 = -R; x0 <= R; x0 += 8) {
            cmd("fill " + x0 + " -60 " + -R + " " + Math.min(R, x0 + 7) + " -20 " + R + " air");
            cmd("fill " + x0 + " -63 " + -R + " " + Math.min(R, x0 + 7) + " -62 " + R + " dirt");
            cmd("fill " + x0 + " -61 " + -R + " " + Math.min(R, x0 + 7) + " -61 " + R + " grass_block");
        }
        cmd("kill @e[type=!player]");
        c = new BlockPos(0, -60, 0);
        // a hill rising under the wall south-west of the fire (camp-local angle ~225), up to 3 blocks
        for (int x = -R; x <= R; x++) {
            for (int z = -R; z <= R; z++) {
                double dx = x + 18, dz = z + 18;
                int h = (int) Math.round(3 * Math.exp(-(dx * dx + dz * dz) / (2 * 7.0 * 7.0)));
                for (int i = 0; i < h; i++) level.setBlock(new BlockPos(x, -60 + i, z), (i == h - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        // stages 1-3 from Settlements' own plans
        UUID tribe = UUID.nameUUIDFromBytes("stage4 samples".getBytes());
        Neighbours.Settlement s = new Neighbours.Settlement(tribe, c.east(80), c, GATE, 0, 0, true, List.of(), List.of(), 0, 0, List.of(),
                java.util.Optional.empty(), 0, List.of(), java.util.Optional.of(Warehouse.fresh(net.minecraft.world.item.Items.OAK_LOG)));
        for (int st = 1; st <= 3; st++) {
            List<Placement> plan = Settlements.plan(level, s, st, ClimateZone.TEMPERATE);
            result.add("stage " + st + ": " + plan.size() + " blocks");
            place(level, plan);
            s.stage = st;
        }
        // stage 4
        List<Placement> four = new ArrayList<>();
        four.addAll(StageFour.firePit(c, GATE));
        four.addAll(StageFour.outerWall(level, c, GATE, s.tribeInfo().baseColour(), StageFour.WALL_R));
        four.addAll(StageFour.house(level, StageFour.at(c, GATE, 0, 16), GATE.getCounterClockWise(), false));
        four.addAll(StageFour.house(level, StageFour.at(c, GATE, 0, -16), GATE.getCounterClockWise(), true));
        four.addAll(StageFour.storehouse(level, StageFour.at(c, GATE, -16, 0), GATE));
        four.addAll(StageFour.hideWorks(level, StageFour.at(c, GATE, -11, 11), Direction.EAST));
        four.addAll(StageFour.knapping(level, StageFour.at(c, GATE, -11, -11), Direction.SOUTH));
        // overlaps between pieces (a later block over an earlier, different one) are layout mistakes
        java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> seen = new java.util.HashMap<>();
        int clash = 0;
        for (Placement p : four) {
            var was = seen.put(p.pos(), p.state());
            if (was != null && !was.equals(p.state()) && !was.isAir() && clash++ < 30) result.add("overlap at " + p.pos().subtract(c) + ": " + was + " -> " + p.state());
        }
        result.add("stage 4: " + four.size() + " blocks, " + clash + " overlaps");
        place(level, four);
        for (Placement p : four) if (p.state().is(Mechanical.UNLIT_WALL_TORCH.get())) {
            // the burnt-out torch close up: from 3 blocks in front of it, a little to the side
            Direction in = p.state().getValue(net.minecraft.world.level.block.WallTorchBlock.FACING);
            BlockPos l = p.pos().subtract(c);
            Direction side = in.getClockWise();
            unlit = new double[] {l.getX() + in.getStepX() * 2.8 + side.getStepX() * 1.2, l.getY(), l.getZ() + in.getStepZ() * 2.8 + side.getStepZ() * 1.2, l.getX(), l.getY() + 0.3, l.getZ()};
            result.add("unlit torch at camp-local " + l);
        }
        place(level, StageFour.path(level, c, GATE, 2, StageFour.WALL_R + 7));
        for (var p : BlockPos.betweenClosed(c.offset(-R, -2, -R), c.offset(R, 20, R)))
            if (level.getBlockEntity(p) instanceof BannerBlockEntity b) b.applyComponentsFromItemStack(s.tribeInfo().banner(level.registryAccess()));
        nature(level, R);
        people(level, s);
        shots();
    }

    /**
     * Village mode (line 2 of the flag file is "village"): real tribe village plans (TribeVillageStructure.plan, the blocks
     * worldgen places) in a flat world, one per style: a peaceful temperate village (thatch), a wary one (sod) and a warm one
     * (mud brick). Shots of each longhouse and its first round hut: outside corner, doorway, raised roof view, inside.
     */
    private static void villageBuild(ServerLevel level) {
        c = new BlockPos(0, -60, 0);
        for (int x0 = -150; x0 <= 150; x0 += 8) {
            cmd("fill " + x0 + " -60 -60 " + (x0 + 7) + " -20 60 air");
            cmd("fill " + x0 + " -61 -60 " + (x0 + 7) + " -61 60 grass_block");
        }
        cmd("kill @e[type=!player]");
        com.mechanical.people.ClimateZone[] zones = {com.mechanical.people.ClimateZone.TEMPERATE, com.mechanical.people.ClimateZone.TEMPERATE, com.mechanical.people.ClimateZone.WARM};
        Tribe.Temperament[] want = {Tribe.Temperament.PEACEFUL, Tribe.Temperament.WARY, Tribe.Temperament.PEACEFUL};
        int[] cx = {0, -90, 90};
        String[] style = {"thatch", "sod", "mud"};
        for (int v = 0; v < 3; v++) {
            long seed = 1;
            while (Tribe.of(com.mechanical.worldgen.TribeVillageStructure.tribeOf(seed)).temperament != want[v]) seed++;
            BlockPos centre = new BlockPos(cx[v], -60, 0);
            for (var e : com.mechanical.worldgen.TribeVillageStructure.plan(seed, centre, zones[v], com.mechanical.WorldAge.STONE).entrySet())
                level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            result.add(style[v] + ": seed " + seed);
            var homes = com.mechanical.worldgen.TribeVillageStructure.homes(seed, centre, zones[v], com.mechanical.WorldAge.STONE);
            for (int k = 0; k < 2; k++) {
                if (v == 2 && k == 1) continue;
                BlockPos h = homes.get(k);
                double ux = centre.getX() - h.getX(), uz = centre.getZ() - h.getZ(), len = Math.sqrt(ux * ux + uz * uz);
                ux /= len;
                uz /= len; // toward the fire (the door side)
                double vx = -uz, vz = ux, hx = h.getX() - c.getX(), hz = h.getZ() - c.getZ();
                String n = "village_" + style[v] + (k == 0 ? "_long_" : "_hut_");
                double out = k == 0 ? 8 : 6;
                SHOTS.add(new Object[] {n + "corner", 3000, new double[] {hx + ux * out + vx * out, 2.8, hz + uz * out + vz * out}, new double[] {hx, 1.8, hz}});
                SHOTS.add(new Object[] {n + "door", 3000, new double[] {hx + ux * (k == 0 ? 6 : 5), 1.7, hz + uz * (k == 0 ? 6 : 5)}, new double[] {hx + ux * 2, 1.0, hz + uz * 2}});
                SHOTS.add(new Object[] {n + "roof", 3000, new double[] {hx + vx * 9 - ux * 3, 10, hz + vz * 9 - uz * 3}, new double[] {hx, 3.5, hz}});
                if (v == 0 || k == 0) SHOTS.add(new Object[] {n + "inside", 3000, new double[] {hx + ux * 1.2, 1.6, hz + uz * 1.2}, new double[] {hx - ux * 2, 0.8, hz - uz * 2}});
            }
        }
    }

    /** Grass and flowers on the open turf, a few trees out past the wall. */
    private static void nature(ServerLevel level, int R) {
        RandomSource r = RandomSource.create(7);
        for (int x = -R; x <= R; x++) {
            for (int z = -R; z <= R; z++) {
                BlockPos g = StageFour.ground(level, new BlockPos(x, 0, z));
                if (!level.getBlockState(g.below()).is(Blocks.GRASS_BLOCK) || !level.getBlockState(g).isAir()) continue;
                double d = Math.sqrt(x * x + z * z);
                float chance = d > StageFour.WALL_R + 1 ? 0.45F : d > 11 ? 0.2F : 0.08F;
                if (r.nextFloat() > chance) continue;
                int k = r.nextInt(40);
                var state = k < 30 ? Blocks.SHORT_GRASS : k < 33 ? Blocks.FERN : k < 35 ? Blocks.DANDELION : k < 37 ? Blocks.OXEYE_DAISY : k < 39 ? Blocks.CORNFLOWER : Blocks.POPPY;
                level.setBlock(g, state.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        int[][] trees = {{30, 22}, {-34, 8}, {-28, -31}, {8, 34}, {35, -14}, {-12, 36}, {22, -33}, {-38, -10}, {38, 34}};
        for (int i = 0; i < trees.length; i++) {
            BlockPos g = StageFour.ground(level, new BlockPos(trees[i][0], 0, trees[i][1]));
            cmd("place feature minecraft:" + (i % 3 == 1 ? "birch" : i % 3 == 2 ? "fancy_oak" : "oak") + " " + g.getX() + " " + g.getY() + " " + g.getZ());
        }
    }

    private static void people(ServerLevel level, Neighbours.Settlement s) {
        Object[][] who = { // role, camp-local x, z, height over the ground there, idle, yaw (facing), leader
                {TribeRole.ELDER, -2.0, 0.6, 0.0, CampLife.WARM_HANDS | CampLife.SITTING, -90f, true},
                {TribeRole.HUNTER, 0.6, -2.0, 0.0, CampLife.CHECK_WEAPON | CampLife.SITTING, 0f, false},
                {TribeRole.GATHERER, 3.2, 1.0, 0.0, CampLife.WARM_HANDS, 90f, false},
                {TribeRole.WOODCUTTER, 2.0, 3.2, 0.0, CampLife.TALK, 155f, false},
                {TribeRole.GATHERER, -8.6, 10.8, 0.0, CampLife.RUMMAGE, 90f, false},
                {TribeRole.FISHER, -11.0, -10.0, -0.4, CampLife.WHITTLE | CampLife.SITTING, 180f, false},
                {TribeRole.HUNTER, 27.0, -1.0, 0.0, CampLife.STRETCH, -90f, false},
        };
        for (Object[] w : who) {
            Tribesperson t = People.TRIBESPERSON.get().create(level, EntitySpawnReason.EVENT);
            double x = c.getX() + 0.5 + (double) w[1], z = c.getZ() + 0.5 + (double) w[2];
            t.setPos(x, StageFour.ground(level, BlockPos.containing(x, 0, z)).getY() + (double) w[3], z); // on a seat log the ground is its top
            level.addFreshEntity(t);
            t.setup((TribeRole) w[0], c, s.tribe, (boolean) w[6]);
            t.setNoAi(true); // keeps the pose
            float yaw = (float) w[5];
            t.setYRot(yaw);
            t.yBodyRot = t.yHeadRot = yaw;
            t.setIdle((int) w[4]);
        }
    }

    private static void shots() {
        int day = 3000, dusk = 12700;
        boolean houseOnly = houseOnlyFlag;
        double R = StageFour.WALL_R;
        if (!houseOnly) shot("overview", day, 36, 31, 31, -2, 0, -1);
        if (!houseOnly) shot("overview_back", day, -34, 27, -31, 1, 0, 1);
        if (!houseOnly) shot("wall_gate", day, R + 14, 1.7, 12, R, 3, 0);
        if (!houseOnly) shot("gate_close", day, R + 9, 1.8, -4.5, R, 4, 0);
        if (!houseOnly) shot("wall_slope", day, -33, 2.4, -8, -16, 5.0, -16);
        if (!houseOnly) shot("fire_pit", day, 5.0, 3.6, -2.5, 0.5, 0.3, 0.8);
        shot("house", day, 11.5, 2.6, 11.5, 4, 2, 16);
        shot("house_inside", day, 3.4, 1.6, 15.0, -2.5, 0.5, 17.6);
        shot("house_side", day, -2, 9, 8, 1, 2.5, 16);
        shot("house_b_roof", day, 2, 9, -8, 0, 2.5, -16);
        shot("house_b_door", day, 8.6, 1.7, -14.8, 4, 1.2, -16);
        shot("house_door", day, 8.6, 1.7, 17.2, 4, 1.2, 16);
        shot("house_b", day, 11.5, 2.6, -10.5, 4, 2, -16);
        shot("gable_door_end", day, 12, 2.4, 16.5, 4, 4.5, 16.5);
        if (!houseOnly) shot("gable_back_end", day, -11, 2.4, 17.5, -4, 4.5, 16.5);
        if (!houseOnly) shot("gable_inside", day, -1.5, 1.6, 16.5, 4, 4.8, 16.5);
        if (!houseOnly) shot("storehouse_gable", day, -16, 2.4, 8, -16, 6, 2);
        if (!houseOnly) shot("storehouse", day, -11.0, 2.8, 7.5, -16, 3, -0.5);
        if (!houseOnly) shot("hide_works", day, -7.0, 2.0, 14.0, -11.5, 1.0, 10.5);
        if (!houseOnly) shot("knapping", day, -6.5, 2.0, -14.0, -11.5, 1.5, -10.5);
        if (!houseOnly) shot("dusk_gate", dusk, R + 12, 1.7, 6, R, 3, 0);
        if (unlit != null && !houseOnly) {
            if (!houseOnly) shot("unlit_torch", day, unlit[0], 3.0, unlit[2], unlit[3], unlit[4], unlit[5]);
        }
        if (!houseOnly) shot("dusk_wall_inside", dusk, 17, 1.7, -2, 15, 3, 15);
    }

    private static void take(Minecraft mc, String name) {
        Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(new File(out, "stage4_" + name + ".png"));
            } catch (Exception e) {
                result.add("screenshot " + name + " failed: " + e);
            }
        });
    }

    private StageFourShots() {}
}
