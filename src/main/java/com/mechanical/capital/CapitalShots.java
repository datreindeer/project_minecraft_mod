package com.mechanical.capital;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import com.mechanical.Mechanical;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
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
 * Dev only (like FurnaceShots): with {@code capitalshots.flag} in the game directory (first line: the output folder)
 * the client makes a flat world, builds the {@link CapitalWall} sample with its west tower at 0, ground, 0 and takes
 * cw_*.png from fixed views, writes cw_result.txt and quits. Any screen that opens is closed; the run gives up after
 * five minutes.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CapitalShots {
    private static final String WORLD = "CapitalShots";
    private static int stage = -1, ticks, step, total, ground, rebuiltAt;
    private static File out;
    private static final List<String> result = new ArrayList<>();
    private static ArmorStand camera;
    private static boolean ring, mapOnly, gateOnly, quick, river, harbour, house, kit, lanes, ship, districts;
    private static volatile int groundCentre, cx0, cz0;
    private static List<String> only = List.of();
    /** name, eye, target in world coordinates; filled on the server thread once the build is done. */
    private static volatile List<Object[]> views;

    /** name, eye x y z, target x y z (sample coordinates: towers at x 0, 28, 56, 84, z 6; the outer face at z 4; y from the ground). */
    private static final Object[][] VIEWS = {
            {"front", 42, 20, 92, 42, 18, 4},
            {"angle", 118, 26, 62, 42, 16, 4},
            {"keep", 10, 18, 38, 0, 24, 6},
            {"round", 34, 12, 30, 28, 14, 6},
            {"spire", 62, 20, 40, 56, 30, 6},
            {"great", 90, 16, 42, 84, 20, 6},
            {"walk", 7, 18.6, 2.5, 26, 18, 2.5},
            {"inside", 42, 12, -40, 42, 14, 0},
            {"window", 84.5, 9, 18, 84.5, 9, 13},
    };

    /** The prototype warehouse (CapitalWarehouse, front at z 0 facing north, x 0..12): name, eye, target. */
    private static final Object[][] HOUSE_VIEWS = {
            {"house_front", 6.5, 7, -24, 6.5, 10, 0},
            {"house_angle", -13, 9, -17, 6.5, 10, 6},
            {"house_side", -19, 8, 8, 6, 9, 8},
            {"house_back", 24, 11, 30, 6.5, 10, 7},
            {"house_door", 6.5, 2.6, -9, 6.5, 2.5, 2},
            {"house_jetty", 1.5, 5.5, -6, 2.5, 8, -1},
            {"house_gable", 6.5, 16.5, -14, 6.5, 16, -2},
            {"house_window", -4, 7.5, 1.5, 0, 7.5, 1.5},
            {"house_roof", -6, 22, -8, 6.5, 17, 6},
            {"night_house_angle", -13, 9, -17, 6.5, 10, 6},
    };

    /** The sample street: a row x 0..62 facing north at z 0, two houses facing it (south) across the street from z -24. */
    private static final Object[][] KIT_VIEWS = {
            {"kit_row", 30, 12, -20, 30, 9, 4},
            {"kit_left", -14, 9, -14, 12, 9, 4},
            {"kit_street", -8, 2.6, -12, 40, 6, -12},
            {"kit_home", 5.5, 4, -10, 5.5, 6, 0},
            {"kit_shop", 15.5, 3, -9, 15.5, 4, 0},
            {"kit_small", 24, 4, -9, 24, 6, 0},
            {"kit_ware", 37.5, 8, -20, 37.5, 11, 0},
            {"kit_gable", 55, 6, -15, 55, 9, 0},
            {"kit_roofs", 30, 34, -18, 30, 12, 8},
            {"kit_across", 28, 7, -4, 28, 7, -24},
            {"kit_stone", 17.5, 5, -12, 17.5, 7, -24},
            {"kit_forge", 30.5, 2.6, -16, 30.5, 2, -32},
            {"kit_shack", 41.5, 3, -16, 41.5, 3, -24},
            {"kit_inside_upper", 5.5, 6.2, 6.5, 5.5, 6, -12},
            {"kit_inside_ground", 5.5, 1.8, 5.5, 5.5, 2, -12},
            {"kit_window_close", 3.5, 6.5, -2.5, 3.5, 6, 2},
            {"night_kit_street", -8, 2.6, -12, 40, 6, -12},
    };

    /** The ship yard (ship): name, eye, target; the water's surface 6 over the ground, the quay at x -21, the pier out east along z 0. */
    private static final Object[][] SHIP_VIEWS = {
            {"pier_along", -24, 11.6, 1.5, 40, 7, 0},
            {"pier_low", 26, 6.6, -14, 26, 6, 0},
            {"pier_head", 60, 12, 18, 36, 7, 0},
    };

    /** The ship yard: water 6 deep over the ground, a quay of ashlar 4 over it on the west, a pier out east. */
    private static void shipYard(net.minecraft.server.level.ServerLevel level, BlockPos o) {
        int base = 6;
        net.minecraft.world.level.block.state.BlockState water = net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        net.minecraft.world.level.block.state.BlockState ashlar = CapitalBlocks.ASHLAR.get().defaultBlockState(), coping = CapitalBlocks.COPING.get().defaultBlockState();
        for (int x = -40; x <= 120; x++)
            for (int z = -90; z <= 60; z++) {
                boolean quay = x <= -21;
                for (int y = 0; y < 64; y++) {
                    net.minecraft.world.level.block.state.BlockState b = quay ? (y < base + 4 ? ashlar : y == base + 4 ? null : air) : y < base ? water : air;
                    BlockPos p = o.offset(x, y, z);
                    if (b == null) b = x == -21 ? coping : CapitalBlocks.paving(CapitalBlocks.Paving.FLAG, 0, p);
                    if (b.getBlock() instanceof CapitalBlocks.AshlarBlock) b = CapitalBlocks.AshlarBlock.at(b, p);
                    level.setBlock(p, b, 2);
                }
            }
        BlockPos b0 = o.offset(0, base, 0);
        CapitalPier.build(new CapitalPier.Spec(64, 4, 7L), (t, c, y, st, g) -> level.setBlock(b0.offset(-20 + t, y, c), st, 2));
    }

    /** Lays out the sample street of CapitalKit houses at o (front row's front at z 0, x from 0). */
    private static void kitStreet(net.minecraft.server.level.ServerLevel level, BlockPos o) {
        for (int x = -12; x <= 80; x++)
            for (int z = -40; z <= 20; z++) {
                for (int y = 0; y < 40; y++) level.setBlock(o.offset(x, y, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                boolean street = z < -1 && z > -24;
                level.setBlock(o.offset(x, -1, z), CapitalBlocks.paving(street ? CapitalBlocks.Paving.COBBLE : CapitalBlocks.Paving.FLAG,
                        (x * 7 + z * 3) % 5 == 0 ? 1 : 0, o.offset(x, -1, z)), 2);
            }
        CapitalKit.Front HOME = CapitalKit.Front.HOME, SHOP = CapitalKit.Front.SHOP, CART = CapitalKit.Front.CART;
        // w, d, storeys, ground, gable, stone, jetty, pitch, roof, front, hoist, dormers, chimney, rich, party, seed
        Object[][] row = {
                {0, new CapitalKit.Spec(11, 10, 2, 4, false, true, 1, 1, CapitalKit.RED, HOME, false, true, true, true, CapitalKit.RIGHT, 11L, CapitalKit.Style.TIMBER)},
                {11, new CapitalKit.Spec(9, 10, 2, 4, false, false, 2, 1, CapitalKit.UMBER, SHOP, false, false, true, false, CapitalKit.LEFT | CapitalKit.RIGHT, 12L, CapitalKit.Style.TIMBER)},
                {20, new CapitalKit.Spec(8, 9, 1, 4, false, false, 1, 2, CapitalKit.SLATE, HOME, false, false, true, false, CapitalKit.LEFT, 13L, CapitalKit.Style.TIMBER)},
                {31, new CapitalKit.Spec(13, 14, 2, 5, true, true, 1, 1, CapitalKit.RED, CART, true, false, false, true, 0, 14L, CapitalKit.Style.TIMBER)},
                {50, new CapitalKit.Spec(9, 12, 2, 4, true, false, 1, 1, CapitalKit.UMBER, HOME, false, false, true, false, 0, 15L, CapitalKit.Style.TIMBER)},
        };
        for (Object[] h : row) CapitalKit.build((CapitalKit.Spec) h[1], CapitalKit.world(level, o.offset((int) h[0], 0, 0), net.minecraft.core.Direction.NORTH));
        // across the street, fronts to the south (the kit turned half round: its x runs west from the origin): a noble's
        // stone town house, a smithy, a slum shack
        CapitalKit.build(new CapitalKit.Spec(12, 10, 2, 4, false, true, 0, 1, CapitalKit.SLATE, HOME, false, true, true, true, CapitalKit.LEFT, 21L,
                CapitalKit.Style.STONE), CapitalKit.world(level, o.offset(23, 0, -24), net.minecraft.core.Direction.SOUTH));
        CapitalKit.build(new CapitalKit.Spec(10, 11, 1, 5, false, true, 1, 1, CapitalKit.RED, CapitalKit.Front.FORGE, false, false, false, false,
                CapitalKit.RIGHT, 22L, CapitalKit.Style.TIMBER), CapitalKit.world(level, o.offset(35, 0, -24), net.minecraft.core.Direction.SOUTH));
        CapitalKit.build(new CapitalKit.Spec(7, 7, 0, 4, false, false, 0, 1, CapitalKit.UMBER, HOME, false, false, true, false, 0, 23L,
                CapitalKit.Style.SHACK), CapitalKit.world(level, o.offset(45, 0, -24), net.minecraft.core.Direction.SOUTH));
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        try {
            if (stage == -1) {
                File flag = new File(mc.gameDirectory, "capitalshots.flag");
                if (!flag.exists()) {
                    stage = -2;
                    return;
                }
                List<String> lines = Files.readAllLines(flag.toPath());
                out = new File(lines.get(0).trim());
                ring = lines.size() > 1 && lines.get(1).trim().startsWith("ring");
                mapOnly = lines.size() > 1 && lines.get(1).trim().equals("ringmap");
                gateOnly = lines.size() > 1 && lines.get(1).trim().equals("ringgate"); // the guards' view only, no maps
                quick = lines.size() > 1 && lines.get(1).trim().equals("ringquick"); // only plotViews, near render distance, no maps
                harbour = lines.size() > 1 && lines.get(1).trim().equals("ringharbour"); // the harbour's houses and piers, no maps
                lanes = lines.size() > 1 && lines.get(1).trim().equals("ringlanes"); // the lanes, street ends carried on, the paving
                districts = lines.size() > 1 && lines.get(1).trim().equals("ringdistricts");
                only = lines.size() > 2 ? List.of(lines.get(2).trim().split(",")) : List.of(); // ringdistricts: just these // each district from its street and from over its roofs
                quick |= harbour || lanes || districts;
                gateOnly |= quick;
                kit = lines.size() > 1 && lines.get(1).trim().equals("kit"); // a sample street of CapitalKit houses
                ship = lines.size() > 1 && lines.get(1).trim().equals("ship"); // a pier on a flat world's water
                house = kit || ship || lines.size() > 1 && lines.get(1).trim().equals("house"); // the prototype warehouse on a flat world
                river = lines.size() > 1 && lines.get(1).trim().equals("ringriver"); // the map and the water gates from the field
                out.mkdirs();
                File dir = new File(mc.gameDirectory, "saves/" + WORLD);
                if (dir.exists()) try (var walk = Files.walk(dir.toPath())) {
                    walk.sorted(java.util.Comparator.reverseOrder()).map(java.nio.file.Path::toFile).forEach(File::delete);
                }
                stage = 0;
            }
            if (stage < 0) return;
            if (++total > 20 * 1200) {
                result.add("timed out at stage " + stage + " step " + step);
                finish(mc);
                return;
            }
            if (stage == 0) {
                if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen) mc.gui.setScreen(new TitleScreen());
                if (mc.gui.screen() instanceof TitleScreen) {
                    mc.getWindow().setWindowed(1600, 900);
                    mc.options.renderDistance().set(only.contains("polish") ? 24 : only.contains("castle") ? 28 : only.contains("cathedral") ? 22 : only.contains("temple") || only.contains("library") || only.contains("square") || only.contains("market") || only.contains("crafts") || only.contains("eastmarket") || only.contains("bank") || only.contains("orders") || only.contains("arena") || only.contains("inns") || only.contains("barracks") || only.contains("prison") || only.contains("stables") || only.contains("nobles") || only.contains("slum") || only.contains("forecourt") || only.contains("catacombs") || only.contains("thieves") || only.contains("sewers") ? 16 : harbour ? 16 : quick ? 12 : ring ? 32 : 10);
                    mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
                    mc.createWorldOpenFlows().createFreshLevel(WORLD,
                            new LevelSettings(WORLD, GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT, true, WorldDataConfiguration.DEFAULT),
                            new WorldOptions(2424L, false, false),
                            reg -> reg.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(ring ? WorldPresets.NORMAL : WorldPresets.FLAT).value().createWorldDimensions(),
                            new TitleScreen());
                    stage = 1;
                    ticks = 0;
                }
                return;
            }
            if (mc.player == null || mc.getSingleplayerServer() == null) return;
            ticks++;
            mc.options.pauseOnLostFocus = false;
            boolean mapStage = ring && !gateOnly && !river && views != null && step >= views.size();
            if (mc.gui.screen() != null && !(mapStage && mc.gui.screen() instanceof com.mechanical.client.map.MapScreen)) mc.gui.setScreen(null);
            if (camera != null) camera.setOldPosAndRot();
            if (stage == 1) {
                if (ticks < 60) return;
                if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    var level = server.overworld();
                    cmd("gamerule advance_time false");
                    cmd("gamerule advance_weather false");
                    cmd("gamerule spawn_mobs false");
                    cmd("time set 4000");
                    cmd("weather clear");
                    cmd("gamemode spectator @a"); // no body of our own in front of the camera
                    if (ring) {
                        try {
                            long t0 = System.currentTimeMillis();
                            // where the world puts it (its roads lead to its gates): it is generated with the chunks the views load
                            CapitalRing plan = CapitalRing.of(level);
                            if (plan == null) throw new IllegalStateException("this world has no Capital");
                            CapitalRing.Ring r = plan.ring();
                            cx0 = r.centre().getX();
                            cz0 = r.centre().getZ();
                            result.add("site " + cx0 + " " + cz0);
                            result.add("ring planned: " + r.towers().size() + " towers, walks " + java.util.Arrays.toString(r.walks())
                                    + ", " + (System.currentTimeMillis() - t0) / 1000 + " s");
                            long t1 = System.currentTimeMillis();
                            int half = (int) (CapitalRing.FULL_RADIUS * 1.25);
                            if (!gateOnly) map(level, half);
                            result.add("map drawn in " + (System.currentTimeMillis() - t1) / 1000 + " s (chunks generated with it)");
                            // the in-game map: all of it explored, and every changed chunk saved so its tiles are drawn again
                            var me = server.getPlayerList().getPlayers().getFirst().getUUID();
                            var explored = com.mechanical.map.ExploredMap.get(server);
                            if (!quick) for (int cx = -half >> 4; cx <= (half >> 4) + 6; cx += 8)
                                for (int cz = -half >> 4; cz <= (half >> 4) + 6; cz += 8) explored.explore(me, (cx0 >> 4) + cx, (cz0 >> 4) + cz, 6);
                            cmd("save-all");
                            groundCentre = r.self().ground(0, 0);
                            views = mapOnly ? List.of() : districts ? districtViews(r) : lanes ? laneViews(r) : harbour ? harbourViews(r) : quick ? plotViews(r) : ringViews(r);
                        } catch (Throwable e) {
                            result.add("ring error: " + e);
                            for (StackTraceElement el : e.getStackTrace()) if (el.getClassName().startsWith("com.mechanical")) result.add("  at " + el);
                            views = List.of();
                        }
                        return;
                    }
                    cmd("forceload add -40 -50 130 60");
                    level.getChunk(0, 0);
                    ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, 0, 0);
                    if (kit) {
                        cmd("forceload add -20 -50 110 30");
                        kitStreet(level, new BlockPos(0, ground, 0));
                    } else if (ship) {
                        cmd("forceload add -60 -96 130 70");
                        shipYard(level, new BlockPos(0, ground, 0));
                    } else if (house) CapitalWarehouse.build(level, new BlockPos(0, ground, 0));
                    else CapitalWall.build(level, new BlockPos(0, ground, 0));
                    result.add("built at ground y " + ground);
                    List<Object[]> list = new ArrayList<>();
                    if (house) for (Object[] v : kit ? KIT_VIEWS : ship ? SHIP_VIEWS : HOUSE_VIEWS)
                        list.add(new Object[] {v[0], new Vec3(num(v[1]), ground + num(v[2]), num(v[3])), new Vec3(num(v[4]), ground + num(v[5]), num(v[6]))});
                    else for (Object[] v : VIEWS)
                        list.add(new Object[] {v[0], new Vec3(num(v[1]), ground + num(v[2]), num(v[3]) - 6), new Vec3(num(v[4]), ground + num(v[5]), num(v[6]) - 6)});
                    views = list;
                });
                stage = 2;
                ticks = 0;
                return;
            }
            if (views == null) {
                ticks = 0;
                return;
            }
            if (mapStage) {
                // last: our own world map (M) over the whole ring, centred on the player at the ring's middle, zoomed right out
                // the map draws chunks only while loaded: stand at four points round the ring in turn, then back in the middle
                int[][] at = {{-350, -350}, {350, -350}, {350, 350}, {-350, 350}, {0, 0}};
                if (ticks % 700 == 1 && ticks / 700 < at.length) {
                    int[] p = at[ticks / 700];
                    mc.getSingleplayerServer().execute(() -> cmd("tp @a " + (cx0 + p[0]) + " " + (groundCentre + 120) + " " + (cz0 + p[1])));
                }
                if (ticks == 3500) { // the map tiles are drawn 8 chunks a tick
                    mc.options.guiScale().set(1);
                    mc.resizeGui();
                    mc.gui.setScreen(new com.mechanical.client.map.MapScreen());
                }
                if (ticks == 3520 && mc.gui.screen() instanceof com.mechanical.client.map.MapScreen s) s.mouseScrolled(800, 450, 0, -40);
                if (ticks == 4000) shot("ring_ingame_map");
                if (ticks > 4020) finish(mc);
                return;
            }
            if (step >= views.size()) {
                if (ticks < 30) return;
                finish(mc);
                return;
            }
            Object[] v = views.get(step);
            if (ticks == 1) {
                Vec3 eye = (Vec3) v[1];
                mc.player.setPos(eye.x, eye.y, eye.z);
                // on the server too, so it sends the chunks round a far view
                boolean night = ((String) v[0]).startsWith("night");
                mc.getSingleplayerServer().execute(() -> {
                    cmd("tp @a " + eye.x + " " + eye.y + " " + eye.z);
                    cmd("time set " + (night ? 18000 : 6000));
                });
                view(eye, (Vec3) v[2]);
            }
            if (((String) v[0]).startsWith("rebuilt")) { // the same view after /capital rebuild magic: it must look as it did
                if (ticks == 1) mc.getSingleplayerServer().execute(() -> cmd("capital rebuild magic"));
                if (ticks <= 40 || ticks < 12000 && CapitalRebuild.running()) return;
                if (rebuiltAt == 0) {
                    rebuiltAt = ticks;
                    result.add("rebuild magic done after " + ticks + " ticks");
                }
                if (ticks == rebuiltAt + 200) shot((String) v[0]);
                if (ticks > rebuiltAt + 210) {
                    step++;
                    ticks = 0;
                }
                return;
            }
            int wait = only.contains("polish") ? (step == 0 ? 1600 : 700) : ((String) v[0]).startsWith("castle_") && !only.contains("castle") ? 700 : only.contains("castle") ? (step == 0 ? 2400 : 500) : only.contains("cathedral") ? (step == 0 ? 2000 : 420) : only.contains("temple") ? (step == 0 ? 1600 : 300) : only.contains("library") || only.contains("square") || only.contains("market") || only.contains("crafts") || only.contains("eastmarket") || only.contains("bank") || only.contains("orders") || only.contains("arena") || only.contains("inns") || only.contains("barracks") || only.contains("prison") || only.contains("stables") || only.contains("nobles") || only.contains("slum") || only.contains("forecourt") || only.contains("catacombs") || only.contains("thieves") || only.contains("sewers") ? (step == 0 ? 1600 : 160) : only.contains("melee") ? (step == 0 ? 900 : 250) : quick ? (step == 0 ? 900 : 400) : ring ? (step == 0 ? 1200 : 800) : step == 0 ? 160 : 50;
            if (ticks == wait) shot((String) v[0]);
            if (ticks == wait && (only.contains("castle") || only.contains("library") || only.contains("square") || only.contains("market") || only.contains("crafts") || only.contains("eastmarket") || only.contains("bank") || only.contains("orders") || only.contains("arena") || only.contains("inns") || only.contains("barracks") || only.contains("prison") || only.contains("stables") || only.contains("nobles") || only.contains("slum") || only.contains("forecourt") || only.contains("catacombs") || only.contains("thieves") || only.contains("sewers"))) { // who stands round the view, as plan coordinates (the castle's people at their posts)
                Vec3 eye = (Vec3) v[1];
                mc.getSingleplayerServer().execute(() -> {
                    var lv = mc.getSingleplayerServer().overworld();
                    for (var e : lv.getEntities((net.minecraft.world.entity.Entity) null, new net.minecraft.world.phys.AABB(eye, eye).inflate(70, 60, 70),
                            e -> e instanceof CapitalGuard || e instanceof CapitalCourt || e instanceof CapitalWorker || e instanceof CapitalTownsperson || e instanceof CapitalCleric || e instanceof CapitalMage || e instanceof CapitalFighter
                                    || e instanceof com.mechanical.people.GuildMaster || e instanceof CapitalCitizen))
                        result.add("who " + v[0] + " " + e.getType().getDescriptionId() + " " + (e.getBlockX() - cx0) + " " + e.getBlockY() + " " + (e.getBlockZ() - cz0));
                });
            }
            if (ticks > wait + 10) {
                step++;
                ticks = 0;
            }
        } catch (Throwable e) {
            result.add("error: " + e);
            for (StackTraceElement el : e.getStackTrace()) if (el.getClassName().startsWith("com.mechanical")) result.add("  at " + el);
            finish(mc);
        }
    }

    /**
     * The whole area from above, one pixel a block, coloured like a map and shaded by slope: cw_ring_map.png, with a
     * 100-block scale bar. Every chunk in it is generated first (no screenshot can hold the whole ring: render distance
     * stops at 512 blocks).
     */
    private static void map(net.minecraft.server.level.ServerLevel level, int half) throws java.io.IOException {
        int size = 2 * half + 1;
        var img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int cx = -half >> 4; cx <= half >> 4; cx++)
            for (int cz = -half >> 4; cz <= half >> 4; cz++) level.getChunk((cx0 >> 4) + cx, (cz0 >> 4) + cz);
        var types = net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE;
        for (int x = -half; x <= half; x++) {
            int prev = level.getHeight(types, cx0 + x, cz0 - half - 1);
            for (int z = -half; z <= half; z++) {
                int h = level.getHeight(types, cx0 + x, cz0 + z);
                BlockPos p = new BlockPos(cx0 + x, h - 1, cz0 + z);
                int col = level.getBlockState(p).getMapColor(level, p).col;
                double f = h > prev ? 1.12 : h < prev ? 0.82 : 1.0;
                int rr = Math.min(255, (int) ((col >> 16 & 255) * f)), gg = Math.min(255, (int) ((col >> 8 & 255) * f)), bb = Math.min(255, (int) ((col & 255) * f));
                img.setRGB(x + half, z + half, rr << 16 | gg << 8 | bb);
                prev = h;
            }
        }
        var g = img.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(20, size - 30, 100, 6);
        g.drawString("100 blocks", 20, size - 36);
        g.dispose();
        javax.imageio.ImageIO.write(img, "png", new File(out, "cw_ring_map.png"));
    }

    /** Over each half from high up, at a tower from outside, along a wall walk, from inside the ring and from far out. */
    private static List<Object[]> ringViews(CapitalRing.Ring r) {
        List<Object[]> list = new ArrayList<>();
        var b = r.self();
        int gc = b.ground(0, 0), R = CapitalRing.FULL_RADIUS;
        list.add(new Object[] {"ring_air_south", new Vec3(0, gc + 380, R * 0.3), new Vec3(0, gc, R * 0.95)});
        list.add(new Object[] {"ring_air_north", new Vec3(0, gc + 380, -R * 0.3), new Vec3(0, gc, -R * 0.95)});
        var t1 = r.towers().get(1);
        double len = Math.hypot(t1.cx(), t1.cz()), vx = t1.cx() / len, vz = t1.cz() / len;
        list.add(new Object[] {"ring_oblique", new Vec3(t1.cx() + vx * 200, gc + 140, t1.cz() + vz * 200), new Vec3(t1.cx() * 0.6, gc, t1.cz() * 0.6)});
        int ex = (int) (t1.cx() + vx * 70), ez = (int) (t1.cz() + vz * 70);
        list.add(new Object[] {"ring_tower", new Vec3(ex + 0.5, b.ground(ex, ez) + 14, ez + 0.5), new Vec3(t1.cx() + 0.5, r.tops()[1] - 18, t1.cz() + 0.5)});
        var tg = r.towers().get(3);
        double lg = Math.hypot(tg.cx(), tg.cz());
        int gx = (int) (tg.cx() + tg.cx() / lg * 80 + tg.cz() / lg * 30), gz = (int) (tg.cz() + tg.cz() / lg * 80 - tg.cx() / lg * 30);
        list.add(new Object[] {"ring_great", new Vec3(gx + 0.5, b.ground(gx, gz) + 16, gz + 0.5), new Vec3(tg.cx() + 0.5, r.tops()[3] - 6, tg.cz() + 0.5)});
        int peak = r.tops()[3] + 1 + (int) (2 * (tg.kind().size + 1.2));
        int px = (int) (tg.cx() + tg.cx() / lg * 26 - tg.cz() / lg * 14), pz = (int) (tg.cz() + tg.cz() / lg * 26 + tg.cx() / lg * 14);
        list.add(new Object[] {"ring_pennant", new Vec3(px + 0.5, peak + 1, pz + 0.5), new Vec3(tg.cx() + 1.5, peak + 6, tg.cz() + 0.5)});
        // the foot of a curtain between towers 1 and 2, from just outside
        var t2f = r.towers().get(2);
        double mx = (t1.cx() + t2f.cx()) / 2.0, mz = (t1.cz() + t2f.cz()) / 2.0, ml = Math.hypot(mx, mz);
        int ox = (int) (mx + mx / ml * 30), oz = (int) (mz + mz / ml * 30);
        list.add(new Object[] {"ring_foot", new Vec3(ox + 0.5, b.ground(ox, oz) + 4, oz + 0.5), new Vec3(mx, b.ground((int) mx, (int) mz) + 10, mz)});
        int fx = (int) (t1.cx() + vx * 160), fz = (int) (t1.cz() + vz * 160);
        list.add(new Object[] {"ring_far", new Vec3(fx + 0.5, b.ground(fx, fz) + 30, fz + 0.5), new Vec3(t1.cx() + 0.5, r.walks()[1] - 10, t1.cz() + 0.5)});
        var t2 = r.towers().get(2);
        double l = Math.hypot(t2.cx() - t1.cx(), t2.cz() - t1.cz()), ux = (t2.cx() - t1.cx()) / l, uz = (t2.cz() - t1.cz()) / l;
        double d = t1.kind().size + 3;
        list.add(new Object[] {"ring_walk", new Vec3(t1.cx() + 0.5 + ux * d, r.walks()[1] + 2.62, t1.cz() + 0.5 + uz * d),
                new Vec3(t2.cx() + 0.5, r.walks()[1] + 3, t2.cz() + 0.5)});
        var t3 = r.towers().get(3);
        list.add(new Object[] {"ring_inside", new Vec3(t3.cx() * 0.6, gc + 45, t3.cz() * 0.6), new Vec3(t3.cx() + 0.5, r.walks()[3], t3.cz() + 0.5)});
        // the first gate from the field, far enough for the gatehouse and up close at the portcullis
        if (!r.gates().isEmpty()) {
            var gt = r.gates().get(0);
            Direction o = gt.out(), side = o.getClockWise();
            int ox2 = gt.x() + o.getStepX() * 110, oz2 = gt.z() + o.getStepZ() * 110;
            int qx = gt.x() + o.getStepX() * 70 + side.getStepX() * 45, qz = gt.z() + o.getStepZ() * 70 + side.getStepZ() * 45;
            int sx = gt.x() + o.getStepX() * 44 + side.getStepX() * 6, sz = gt.z() + o.getStepZ() * 44 + side.getStepZ() * 6;
            list.add(new Object[] {"ring_gate", new Vec3(ox2 + 0.5, b.ground(ox2, oz2) + 18, oz2 + 0.5), new Vec3(gt.x() + 0.5, gt.y() + 40, gt.z() + 0.5)});
            list.add(new Object[] {"ring_gate_side", new Vec3(qx + 0.5, b.ground(qx, qz) + 26, qz + 0.5), new Vec3(gt.x() + o.getStepX() * 10 + 0.5, gt.y() + 38, gt.z() + o.getStepZ() * 10 + 0.5)});
            list.add(new Object[] {"ring_gate_near", new Vec3(sx + 0.5, gt.y() + 3, sz + 0.5), new Vec3(gt.x() + o.getStepX() * 16 + 0.5, gt.y() + 16, gt.z() + o.getStepZ() * 16 + 0.5)});
            // the guards and their Captain before the shut grille, up close
            int kx = gt.x() + o.getStepX() * 25 + side.getStepX() * 2, kz = gt.z() + o.getStepZ() * 25 + side.getStepZ() * 2;
            list.add(new Object[] {"ring_guards", new Vec3(kx + 0.5, gt.y() + 2.6, kz + 0.5), new Vec3(gt.x() + o.getStepX() * 15 + 0.5, gt.y() + 2.2, gt.z() + o.getStepZ() * 15 + 0.5)});
        }
        if (!r.gates().isEmpty()) { // the same gate from inside the city: the town ramp
            var gt = r.gates().get(0);
            Direction o = gt.out();
            int ix = gt.x() - o.getStepX() * 75, iz = gt.z() - o.getStepZ() * 75;
            list.add(new Object[] {"ring_gate_town", new Vec3(ix + 0.5, b.ground(ix, iz) + 22, iz + 0.5), new Vec3(gt.x() + 0.5, gt.y() + 8, gt.z() + 0.5)});
        }
        // the water gates, from the field and (the north one) from inside
        CapitalPlan plan = CapitalPlan.PLAN;
        for (int k = 0; k < plan.waterGates.size(); k++) {
            int[] wa = plan.wall.get(plan.waterGates.get(k)[0]), wb = plan.wall.get(plan.waterGates.get(k)[1]);
            double wx = (wa[0] + wb[0]) / 2.0, wz = (wa[1] + wb[1]) / 2.0, wl = Math.hypot(wx, wz), nx = wx / wl, nz = wz / wl;
            int wy = b.ground((int) (wx - nx * 30), (int) (wz - nz * 30));
            String name = k == 0 ? "ring_water_north" : "ring_water_south";
            list.add(new Object[] {name, new Vec3(wx + nx * 95 - nz * 30, wy + 30, wz + nz * 95 + nx * 30), new Vec3(wx, wy + 10, wz)});
            double ix = wx - nx * 60 + nz * 20, iz = wz - nz * 60 - nx * 20; // over the city's ground where it stands, never in it
            list.add(new Object[] {name + "_inside", new Vec3(ix, Math.max(wy, b.ground((int) ix, (int) iz)) + 12, iz), new Vec3(wx, wy + 4, wz)});
        }
        // leave out the views already approved, to keep the run short
        list.removeIf(v -> !(river ? List.of("ring_water_north", "ring_water_south") : gateOnly ? List.of("ring_gate_side", "ring_gate_near") : List.<String>of()).contains(v[0]));
        // everything above is round the ring's middle: move it to where the ring stands
        Vec3 c = new Vec3(cx0, 0, cz0);
        list.replaceAll(v -> new Object[] {v[0], ((Vec3) v[1]).add(c), ((Vec3) v[2]).add(c)});
        if (river) return list;
        Object[] hb = harbourBridgeView(r); // already where the ring stands
        if (hb != null) list.add(hb);
        list.addAll(plotViews(r));
        return list;
    }

    /**
     * The lanes (ringlanes): a street's end in the north-west carried on as a lane, the gap a plot opens in the east
     * street by the harbour bridged, a long lane through a block from its end and from over it, and the craft street's paving.
     */
    private static List<Object[]> laneViews(CapitalRing.Ring r) {
        var g = r.self();
        List<Object[]> list = new ArrayList<>();
        int[][] v = {{-480, -305, 3, -480, -365, 1}, {468, 115, 5, 492, 180, 1}};
        String[] names = {"lane_street_end", "lane_gap"};
        for (int i = 0; i < v.length; i++)
            list.add(new Object[] {names[i], new Vec3(cx0 + v[i][0] + 0.5, g.ground(v[i][0], v[i][1]) + v[i][2] + 0.6, cz0 + v[i][1] + 0.5),
                    new Vec3(cx0 + v[i][3] + 0.5, g.ground(v[i][3], v[i][4]) + v[i][5], cz0 + v[i][4] + 0.5)});
        // a north-south lane at least 40 long in the south of the city
        var hs = CapitalHouses.HOUSES;
        found:
        for (int x = -252; x <= 252; x += 42)
            for (int z = 150; z < 450; z++) {
                boolean run = true;
                for (int t = 0; t < 40 && run; t++) run = hs.lane(x, z + t);
                if (!run) continue;
                list.add(new Object[] {"lane_along", new Vec3(cx0 + x + 0.5, g.ground(x, z) + 2.2, cz0 + z + 1.5), new Vec3(cx0 + x + 0.5, g.ground(x, z + 39) + 1.5, cz0 + z + 39.5)});
                list.add(new Object[] {"lane_over", new Vec3(cx0 + x + 18.5, g.ground(x, z) + 26, cz0 + z - 6.5), new Vec3(cx0 + x + 0.5, g.ground(x, z + 20), cz0 + z + 20.5)});
                break found;
            }
        list.addAll(plotViews(r).subList(3, 4)); // plots_street: the craft street's paving beside the yards
        return list;
    }

    /** Each district with houses (ringdistricts): two of its houses from the street before them, and its roofs from high over them. */
    private static List<Object[]> districtViews(CapitalRing.Ring r) {
        var g = r.self();
        var H = CapitalHouses.HOUSES;
        List<Object[]> list = new ArrayList<>();
        if (only.contains("polish")) { // the rough build's polish list (docs/capital-plan.md): bridges, castle plot and hill, river, wells, gate roads
            int B = g.ground(-190, -200) - 24;
            double[][] v = {
                    {385, B + 6, 445, 376, B + 2, 405}, {377, B - 0.6, 419, 376, B + 1.5, 405}, {192, B + 9, 95, 185, B + 5, 56}, {245, B + 12, -305, 252, B + 7, -344},
                    {-385, B + 70, -265, -420, B + 30, -300},
                    {-60, B + 70, -150, -250, B + 30, -380}, {-130, B + 40, -215, -200, B + 32, -300},
                    {200, B + 300, -480, 200, B, -800}, {420, B + 300, -350, 650, B, -600},
                    {-288, B + 28, -150, -300, B + 25, -160}, {67, B + 17.5, -105, 55, B + 15, -115}};
            String[] names = {"bridge_low", "bridge_under", "bridge_level", "bridge_slope", "castle_plot", "castle_hill_far", "castle_hill_low", "river_north", "river_ne", "well_noble", "well_scholar"};
            for (int i = 0; i < v.length; i++)
                list.add(new Object[] {names[i], new Vec3(cx0 + v[i][0] + 0.5, v[i][1], cz0 + v[i][2] + 0.5), new Vec3(cx0 + v[i][3] + 0.5, v[i][4], cz0 + v[i][5] + 0.5)});
            for (CapitalPlan.Gate gt : CapitalPlan.PLAN.gates) { // each land gate's road from 65 out, looking back in
                double l = Math.hypot(gt.x(), gt.z()), ux = gt.x() / l, uz = gt.z() / l;
                int y = g.ground((int) (gt.x() - ux * 6), (int) (gt.z() - uz * 6));
                list.add(new Object[] {"gate_" + gt.name(), new Vec3(cx0 + gt.x() + ux * 65 + 0.5, y + 3, cz0 + gt.z() + uz * 65 + 0.5), new Vec3(cx0 + gt.x() + ux * 20 + 0.5, y + 0.5, cz0 + gt.z() + uz * 20 + 0.5)});
            }
            return list;
        }
        if (only.contains("parade")) { // the parade street: down its carriageway, along an avenue, from over it
            list.add(new Object[] {"parade_road", new Vec3(cx0 - 189.5, g.ground(-190, -60) + 2.6, cz0 - 60.5), new Vec3(cx0 - 189.5, g.ground(-190, -200) + 4, cz0 - 200.5)});
            list.add(new Object[] {"parade_avenue", new Vec3(cx0 - 210.5, g.ground(-211, -70) + 2.6, cz0 - 70.5), new Vec3(cx0 - 203.5, g.ground(-203, -150) + 5, cz0 - 150.5)});
            list.add(new Object[] {"parade_over", new Vec3(cx0 - 150.5, g.ground(-150, -20) + 40, cz0 - 20.5), new Vec3(cx0 - 190.5, g.ground(-190, -130), cz0 - 130.5)});
        }
        if (only.contains("guild")) { // the Magic Guild on its hill: from the street, from the air, in its court
            int G = g.ground(-190, -200) + 6;
            double[][] v = {
                    {-380, G + 90, 110, -470, G + 30, 8},
                    {-372, G + 26, 108, -412, G - 8, 68},
                    {-392, G + 26, -100, -428, G - 8, -64},
                    {-486, G + 2.6, 45, -476, G + 9, 45},
                    {-473, G + 3, 54, -482, G + 7, 46}};
            String[] names = {"guild_air", "guild_path_se", "guild_path_n", "guild_stair_up", "guild_stair"};
            for (int i = 0; i < v.length; i++)
                list.add(new Object[] {names[i], new Vec3(cx0 + v[i][0] + 0.5, v[i][1], cz0 + v[i][2] + 0.5), new Vec3(cx0 + v[i][3] + 0.5, v[i][4], cz0 + v[i][5] + 0.5)});
            return list;
        }
        if (only.contains("archery")) { // the Archery Guild: from the air, down the lanes, the lodge's front, its hall, a workshop, the tower
            int B = g.ground(-190, -200) - 24, G = B + 30;
            double[][] v = {
                    {562, B + 48, 84, 520, B, 28},
                    {500, B + 9, 12, 524, B + 1, 40},
                    {521, B + 2.7, 40, 525, B + 2, 14},
                    {520, B + 6, 40, 520, B + 4, 50},
                    {509, B + 3.6, 52, 528, B + 3, 60},
                    {494, B + 3.4, 52, 500, B + 1.5, 59},
                    {546, B + 3.4, 52, 540, B + 1.5, 59},
                    {556, B + 5, 48, 551, B + 1, 56}};
            if (only.contains("streets")) v = new double[][] {v[0], v[1]};
            String[] names = {"archery_air", "archery_range", "archery_line", "archery_lodge", "archery_hall", "archery_bowyer", "archery_fletcher", "archery_mews"};
            for (int i = 0; i < v.length; i++)
                list.add(new Object[] {names[i], new Vec3(cx0 + v[i][0] + 0.5, v[i][1], cz0 + v[i][2] + 0.5), new Vec3(cx0 + v[i][3] + 0.5, v[i][4], cz0 + v[i][5] + 0.5)});
            if (!only.contains("streets")) return list;
        }
        if (only.contains("cathedral")) { // the Cathedral: from the air, from the ground round it, and within
            int G = g.ground(60, -300) - 1;
            double eye = G + 2.7, in = G + 4.7;
            double low = G - 10 + 2.7;
            if (!only.contains("close")) { // this round: the furniture, within and without ("cathedral,close" for the close's own views below)
                double up = G + 9.7, crypt = G - 5.4;
                Object[][] w = { // this round: the bell cage, the organ's stairs and front, the reader's pulpit, the oratory, and the people at their posts
                        {"belfry_walk", 27, G + 70.7, -348, 36, G + 67, -339}, {"belfry_trebles", 45, G + 70.7, -339.4, 36, G + 71.3, -339.5}, {"belfry_floor", 44, G + 64.7, -334.5, 34, G + 66.5, -341},
                        {"belfry_bourdon", 40, G + 64.6, -337.1, 36, G + 66, -339}, {"belfry_east", 76, G + 70.7, -330, 86, G + 66, -340},
                        {"organ_stair", 54, in, -356, 49, G + 9, -345}, {"organ_front", 60, G + 6, -366, 60, G + 23, -334}, {"organ_parapet", 62, G + 14, -348, 58, G + 13.5, -342},
                        {"refectory_pulpit", -7, eye, -413, -1, G + 3.6, -418}, {"refectory_side", -2, eye, -411, -9, G + 3.5, -423}, {"oratory", -7.5, G + 9.7, -389.5, -3, G + 8.8, -383},
                        {"folk_archbishop", 55, G + 5.7, -493, 52, G + 5, -499}, {"folk_pulpit", 55, G + 4.9, -421, 50, G + 5.2, -423}, {"folk_blessing", 61.5, G + 4.7, -441.5, 60, G + 4, -446},
                        {"folk_censing", 60.5, G + 4.7, -405.5, 64, G + 4, -402}, {"folk_choir_west", 60, G + 4.7, -480, 54, G + 4, -485}, {"folk_choir_east", 60, G + 4.7, -480, 66.5, G + 3.8, -485},
                        {"folk_organist", 62.5, G + 14.6, -339.8, 60, G + 14, -337.6}, {"folk_ringers_west", 36, G + 4.7, -341.5, 32.5, G + 4.2, -339}, {"folk_ringers_east", 86, G + 4.7, -341.5, 89.5, G + 4.2, -339},
                        {"folk_monk_altar", 25, G + 4.5, -469.5, 22, G + 3.8, -473}, {"folk_monk_lectern", 20.5, G + 4.6, -451.5, 18, G + 4, -448.3}, {"folk_sister_altar", 95, G + 4.5, -469.5, 98, G + 3.8, -473},
                        {"folk_sister_lectern", 99.5, G + 4.6, -451.5, 102, G + 4, -448.3}, {"folk_paladins", 60, G + 4.7, -319.5, 60, G + 4.3, -327}, {"folk_vigil", 84.7, G + 4.9, -496.9, 86.3, G + 3.9, -494},
                        {"folk_pilgrim_staff", 61.5, G + 2.7, -312, 60, G + 2, -308}, {"folk_pilgrim_kneel", 49.5, G + 2.5, -312, 48, G + 1.7, -308}, {"folk_gravedigger", 141.5, low, -379.5, 145, G - 8.2, -382},
                        {"folk_keeper_lantern", 101, eye, -371, 104, G + 2, -373}, {"folk_keeper_broom", 110.5, eye, -403.5, 112, G + 2, -400}, {"folk_mourner_1", 100, eye, -379.5, 103, G + 2, -381},
                        {"folk_mourner_2", 132.5, low - 0.2, -408.5, 136, G - 8.4, -410}, {"folk_mourner_3", 144.5, low, -396.5, 148, G - 8.1, -398}, {"folk_mourner_4", 157, low - 0.1, -424.3, 160, G - 8.4, -423.2}};
                for (Object[] q : w)
                    list.add(new Object[] {q[0], new Vec3(cx0 + ((Number) q[1]).doubleValue() + 0.5, ((Number) q[2]).doubleValue(), cz0 + ((Number) q[3]).doubleValue() + 0.5),
                            new Vec3(cx0 + ((Number) q[4]).doubleValue() + 0.5, ((Number) q[5]).doubleValue(), cz0 + ((Number) q[6]).doubleValue() + 0.5)});
                return list;
            }
            // the close round the church, from the air and at eye level along each of its edges
            double[][] v = {
                    {-45, G + 80, -255, 50, G, -400},
                    {185, G + 75, -260, 85, G - 3, -410},
                    {200, G + 80, -585, 95, G - 5, -440},
                    {-50, G + 80, -590, 45, G, -440},
                    {60, eye, -287, 60, G + 6, -326},
                    {30, eye, -292, 75, G + 3, -312},
                    {24, eye + 0.5, -290, 64, G + 12, -327}, // from the south street up at the front (it looked along the verge)
                    {14, eye, -397, 13, G + 4, -420},
                    {14, G + 22, -394, 14, G, -412},
                    {-9, eye, -346, 12, G + 9, -370},
                    {-24, eye, -398, -8, G + 7, -412},
                    {-16, eye, -332, -11, G + 2, -380},
                    {-10, eye, -486, 10, G + 2, -500},
                    {106, eye, -356, 106, G + 2, -410},
                    {118, G + 3.9, -362, 121, G + 1, -410},
                    {84, G + 3.5, -306, 108, G + 1, -334}, // from out on the parvis (it stood at the steps' foot and saw only them)
                    {118, G + 3.9, -503, 106, G + 5, -489},
                    {27, eye, -536, 60, G + 3, -548},
                    {60, eye, -549, 20, G + 1, -545},
                    {140, low, -427, 123, G - 3, -456},
                    {160, low, -352, 158, G - 7, -420},
                    {160, low, -340, 160, G - 7, -356},
                    {175, low, -470, 150, G - 8, -499},
                    {165, low, -440, 181, G - 8, -427},
                    {150, low, -372, 128, G - 7, -360},
                    {140, low, -480, 126, G - 7, -489},
                    {158, low - 1, -390, 161.5, G - 9.6, -397},
                    {134, G + 1, -434, 133.9, G - 10, -431}};
            String[] names = {"close_air_sw", "close_air_se", "close_air_ne", "close_air_nw", "parvis_axis", "parvis", "edge_south", "cloister_garth", "cloister_above", "chapter_house",
                    "west_range", "edge_west", "edge_north_west", "upper_churchyard", "edge_terrace", "edge_south_east", "sacristy", "canons_walk", "edge_north", "terrace_perron",
                    "graveyard_lych", "lych_gate", "graveyard_north", "graveyard_east", "graveyard_hut", "graveyard_tombs", "path_edge", "path_above"};
            for (int i = 0; i < v.length; i++)
                list.add(new Object[] {names[i], new Vec3(cx0 + v[i][0] + 0.5, v[i][1], cz0 + v[i][2] + 0.5), new Vec3(cx0 + v[i][3] + 0.5, v[i][4], cz0 + v[i][5] + 0.5)});
            return list;
        }
        if (only.contains("temple")) { // the Temple and its park: from the air, from its ways, in the circle, and round the park
            int G = g.ground(330, -300) - 1;
            Object[][] w = {
                    {"temple_tree_west", 352, G + 6, -345, 397, G + 16, -330},
                    {"temple_tree_west_way", 345, G + 3, -338, 397, G + 14, -330},
                    {"temple_tree_court", 397, G + 3.7, -317, 397, G + 9, -334},
                    {"temple_tree_above", 375, G + 48, -300, 397, G + 14, -330},
                    {"temple_tree_roots", 403, G + 4, -321, 397, G + 1, -330},
                    {"temple_tree_roots_low", 391, G + 2.7, -322, 397, G + 1.5, -330},
                    {"temple_bridge_east", 347, G + 2.8, -357, 338, G + 2, -362},
                    {"temple_bridge_west", 329, G + 2.8, -366, 338, G + 2, -362},
                    {"temple_bridge_deck", 338, G + 3.2, -351, 338, G + 2.5, -362},
                    {"temple_moss_eye", 444, G + 3, -332, 455, G + 0, -316},
                    {"temple_moss_air", 453, G + 30, -300, 453, G + 0, -317},
                    {"temple_moss_bed", 448, G + 3, -312, 457, G + 0.5, -309},
                    {"temple_spring_house", 448, G + 4, -330, 430, G + 3, -330},
                    {"temple_spring_house_south", 430, G + 4, -312, 430, G + 3, -330},
                    {"temple_gong", 428.5, G + 2.7, -362, 428.5, G + 2.4, -368},
                    {"night_temple_court", 397, G + 3.7, -316, 397, G + 7, -334}};
            for (Object[] v : w)
                list.add(new Object[] {v[0], new Vec3(cx0 + num(v[1]) + 0.5, num(v[2]), cz0 + num(v[3]) + 0.5), new Vec3(cx0 + num(v[4]) + 0.5, num(v[5]), cz0 + num(v[6]) + 0.5)});
            return list;
        }
        if (only.contains("arena")) { // the Arena: from the air, its wall from the east and the west streets, the main gate, inside from the sand and from the top tier, the royal box, a fighters' gate, rooms under the stands, the forecourt, people at their posts, by night
            int G = g.ground(-366, 244) - 1;
            Object[][] w = {
                    {"arena_air", -330, G + 70, 150, -425, G + 2, 245},
                    {"arena_wall_east", -357, G + 4, 236, -385, G + 11, 244},
                    {"arena_wall_west", -482, G + 3.6, 214, -452, G + 11, 234},
                    {"arena_main_gate", -366, G + 2.6, 244.5, -380, G + 6, 244.5},
                    {"arena_inside_sand", -432, G + 2.6, 258, -405, G + 9, 228},
                    {"arena_inside_top", -425, G + 15.6, 286, -425, G + 4, 228},
                    {"arena_royal_box", -438, G + 9, 245, -456, G + 9.5, 245},
                    {"arena_royal_box_in", -454, G + 9.6, 248, -451, G + 8.6, 240},
                    {"arena_fighters_gate", -425, G + 2.6, 234, -425, G + 3, 214},
                    {"arena_room_waiting", -430, G + 2.6, 216, -436, G + 2, 211},
                    {"arena_room_healer", -430, G + 2.6, 273, -435, G + 1.5, 278},
                    {"arena_forecourt", -369, G + 3, 236, -372, G + 2, 228},
                    {"arena_people_sparring", -419, G + 2.6, 249, -427, G + 2, 252},
                    {"arena_people_herald", -426, G + 2.6, 231, -426, G + 7, 219},
                    {"arena_people_armourer", -421, G + 2.6, 211, -418, G + 2, 215},
                    {"night_arena_inside", -432, G + 12, 262, -420, G + 4, 230}};
            for (Object[] v : w)
                if (only.size() == 1 || only.contains((String) v[0]))
                    list.add(new Object[] {v[0], new Vec3(cx0 + num(v[1]) + 0.5, num(v[2]), cz0 + num(v[3]) + 0.5), new Vec3(cx0 + num(v[4]) + 0.5, num(v[5]), cz0 + num(v[6]) + 0.5)});
            return list;
        }
        if (only.contains("orders")) { // the Order Hall: from the air, its front, from the Great Square and the south street, the hall both ways, three booths, the board, the pickup counter, the office, the roof, people at their posts, by night
            int G = g.ground(-117, 170) - 1;
            Object[][] w = {
                    {"orders_air", -70, G + 50, 236, -117, G + 6, 190},
                    {"orders_front", -117, G + 7, 150, -117, G + 12, 185},
                    {"orders_from_square", -86, G + 6, 158, -117, G + 10, 188},
                    {"orders_from_street", -87, G + 4, 209, -115, G + 8, 191},
                    {"orders_hall_door", -117, G + 3.6, 178, -117, G + 4, 200},
                    {"orders_hall_end", -117, G + 9.6, 199, -117, G + 4, 178},
                    {"orders_booth_smith", -121, G + 3.8, 181, -126, G + 3, 178},
                    {"orders_booth_weaver", -121, G + 3.8, 193, -126, G + 3, 190},
                    {"orders_booth_glass", -113, G + 3.8, 189, -108, G + 3, 186},
                    {"orders_board", -117, G + 3.6, 181, -117, G + 3.5, 187},
                    {"orders_pickup", -117, G + 3.6, 193, -117, G + 3, 200},
                    {"orders_office", -123, G + 3.6, 200, -126, G + 3, 203},
                    {"orders_roof", -117, G + 3, 181, -117, G + 18, 193},
                    {"orders_people_clerk", -123, G + 4, 181, -125, G + 3.2, 178},
                    {"orders_people_master", -123, G + 3.8, 200, -125, G + 3, 203},
                    {"orders_people_store", -118, G + 3.6, 195, -117, G + 3, 199},
                    {"night_orders_front", -117, G + 7, 150, -117, G + 12, 185}};
            for (Object[] v : w)
                if (only.size() == 1 || only.contains((String) v[0]))
                    list.add(new Object[] {v[0], new Vec3(cx0 + num(v[1]) + 0.5, num(v[2]), cz0 + num(v[3]) + 0.5), new Vec3(cx0 + num(v[4]) + 0.5, num(v[5]), cz0 + num(v[6]) + 0.5)});
            return list;
        }
        if (only.contains("bank")) { // the Bank: from the air, its front, from the castle road and from the Great Square, the hall, the exchange, the counting room, the director, the vault, people at their posts, by night
            int G = g.ground(-122, 62) - 1;
            Object[][] w = {
                    {"bank_air", -95, G + 55, 105, -140, G + 8, 60},
                    {"bank_front", -108, G + 7, 62, -135, G + 13, 62},
                    {"bank_from_road", -104, G + 5, 38, -132, G + 12, 60},
                    {"bank_from_square", -100, G + 4, 92, -132, G + 12, 62},
                    {"bank_hall_door", -131, G + 4.6, 62, -147, G + 5, 62},
                    {"bank_hall_counter", -146, G + 4.6, 67, -134, G + 4, 58},
                    {"bank_changers", -139, G + 4.6, 54, -139, G + 4, 48},
                    {"bank_counting", -132, G + 5, 72, -146, G + 3.5, 75},
                    {"bank_director", -140, G + 15, 76, -136, G + 14.5, 70},
                    {"bank_boardroom", -150, G + 14.6, 57, -155, G + 14, 63},
                    {"bank_vault_door", -153, G - 3.4, 55, -148, G - 4.2, 52},
                    {"bank_vault", -147, G - 3.6, 52, -136, G - 4.5, 52},
                    {"bank_people_tellers", -141, G + 4.6, 61, -144, G + 4.4, 58},
                    {"bank_people_door", -121, G + 3.6, 60, -128, G + 4, 60},
                    {"bank_people_yard", -140, G + 3.6, 80, -148, G + 2, 80},
                    {"night_bank_front", -108, G + 7, 62, -135, G + 13, 62}};
            for (Object[] v : w)
                if (only.size() == 1 || only.contains((String) v[0])) // "bank,bank_vault,...": just those views
                    list.add(new Object[] {v[0], new Vec3(cx0 + num(v[1]) + 0.5, num(v[2]), cz0 + num(v[3]) + 0.5), new Vec3(cx0 + num(v[4]) + 0.5, num(v[5]), cz0 + num(v[6]) + 0.5)});
            return list;
        }
        if (only.contains("crafts")) { // the Craft Streets: from the air, down Craft Street both ways, each lane, the well, six workshops front and inside, the guild hall, people at their posts, by night
            int G = g.ground(-336, 269) - 1;
            Object[][] w = {
                    {"crafts_air", -290, G + 55, 318, -338, G, 269},
                    {"crafts_from_east", -302, G + 2.7, 269, -358, G + 4, 269},
                    {"crafts_from_west", -357, G + 2.7, 269, -304, G + 4, 269},
                    {"crafts_weavers_lane", -336, G + 2.7, 241, -336, G + 2, 268},
                    {"crafts_dyers_lane", -336, G + 2.7, 293, -336, G + 2, 270},
                    {"crafts_well", -330, G + 3.5, 272, -336, G + 1.5, 269},
                    {"crafts_smith", -309, G + 2.7, 270, -309, G + 2.5, 258},
                    {"crafts_smith_in", -307, G + 2.7, 263, -309, G + 1.5, 256},
                    {"crafts_cooper", -353, G + 2.7, 270, -353, G + 2.5, 258},
                    {"crafts_cooper_in", -351, G + 2.7, 263, -354, G + 1.5, 256},
                    {"crafts_weaver", -344, G + 2.7, 270, -344, G + 2.5, 258},
                    {"crafts_weaver_in", -342, G + 2.7, 263, -345, G + 1.5, 256},
                    {"crafts_glass", -318, G + 2.7, 270, -318, G + 2.5, 258},
                    {"crafts_glass_in", -316, G + 2.7, 263, -319, G + 1.5, 256},
                    {"crafts_potter", -327, G + 2.7, 268, -327, G + 2.5, 280},
                    {"crafts_potter_in", -325, G + 2.7, 275, -328, G + 1.5, 282},
                    {"crafts_dyer", -344, G + 2.7, 268, -344, G + 2.5, 280},
                    {"crafts_dyer_in", -342, G + 2.7, 275, -345, G + 1.5, 282},
                    {"crafts_guild", -346, G + 4, 269, -361, G + 6, 269},
                    {"crafts_carter", -348, G + 3.2, 266, -353, G + 1.2, 270},
                    {"night_crafts_street", -302, G + 3, 269, -358, G + 4, 269},
                    {"night_crafts_smith", -307, G + 2.7, 263, -309, G + 1.5, 256}};
            for (Object[] v : w)
                if (only.size() == 1 || only.contains((String) v[0])) // "crafts,crafts_smith,...": just those views
                    list.add(new Object[] {v[0], new Vec3(cx0 + num(v[1]) + 0.5, num(v[2]), cz0 + num(v[3]) + 0.5), new Vec3(cx0 + num(v[4]) + 0.5, num(v[5]), cz0 + num(v[6]) + 0.5)});
            return list;
        }
        if (only.contains("prison")) { // the gaol: the street front, the gate, a cell corridor, a cell, the dungeon, the yard, the stocks, the gallows, the warden's office, the lodge, a debtor's room, from the air, by night
            int G = g.ground(-125, 484) - 1;
            Object[][] w = {
                    {"pri_front", -148, G + 2.7, 444.5, -148, G + 5, 462},
                    {"pri_front_east", -140, G + 2.7, 445, -150, G + 6, 462},
                    {"pri_gate", -148, G + 2.7, 452, -148, G + 4.5, 462},
                    {"pri_court", -152, G + 2.7, 471, -110, G + 6, 474},
                    {"pri_corridor", -139, G + 2.6, 482, -106, G + 1.6, 482},
                    {"pri_cell", -129, G + 2.4, 483, -131, G + 1.2, 477},
                    {"pri_dungeon", -143, G - 2.4, 486, -124, G - 4, 484},
                    {"pri_yard", -153, G + 2.7, 506, -112, G + 3, 495},
                    {"pri_stocks", -149, G + 2.7, 502, -157, G + 2.5, 496},
                    {"pri_gallows", -108, G + 2.7, 507, -98, G + 4.5, 499},
                    {"pri_warden", -146, G + 7.8, 468, -140, G + 6.4, 462},
                    {"pri_lodge", -151, G + 2.7, 467, -156, G + 1.4, 461},
                    {"pri_debtor", -124, G + 7.6, 479, -130, G + 6.4, 475},
                    {"pri_air", -112, G + 44, 432, -128, G, 486},
                    {"night_pri_front", -148, G + 2.7, 444.5, -148, G + 5, 462},
                    {"night_pri_yard", -153, G + 2.7, 506, -112, G + 3, 495}};
            for (Object[] v : w)
                if (only.size() == 1 || only.contains((String) v[0])) // "prison,pri_gate,...": just those views
                    list.add(new Object[] {v[0], new Vec3(cx0 + num(v[1]) + 0.5, num(v[2]), cz0 + num(v[3]) + 0.5), new Vec3(cx0 + num(v[4]) + 0.5, num(v[5]), cz0 + num(v[6]) + 0.5)});
            return list;
        }
        if (only.contains("sewers") || only.contains("thieves")) { // the sewers' outfalls, a tunnel, the weir, a junction, a grate; the gin cellar, the passage, the market hall, the dais, the dice den
            int G = g.ground(80, 348) - 1; // level 0: the shape's y 0
            Object[][] w = { // name, eye, target (y from level 0)
                    {"sew_north_outfall", 206, 9, -236, 191, 6, -225},
                    {"sew_north_outfall_low", 199, 2.5, -217, 191, 4, -225},
                    {"sew_south_outfall", 173, 6, 45, 158, 2, 34},
                    {"sew_tunnel_brick", 183, 6.6, -225, 150, 5.2, -225},
                    {"sew_tunnel_stone", 135, 1.6, -36, 135, 0.4, -6},
                    {"sew_weir", 135, 1.8, -119.5, 135, 3.2, -128},
                    {"sew_junction", 131, 7.2, -220.5, 140, 4.2, -225},
                    {"sew_grate", 135, 7.4, -176, 135, 10.5, -161},
                    {"th_hidden", 108.3, -2.0, 415.8, 104, -3.4, 412.8},
                    {"th_passage", 96, -4.3, 400, 96, -9, 376},
                    {"th_watch", 90, -5.2, 319, 90, -7, 331},
                    {"th_hall", 98, -5.4, 337, 70, -9.5, 353},
                    {"th_stalls", 72, -8.6, 347, 73, -10.2, 343},
                    {"th_dais", 84, -8.2, 347.5, 63, -9.4, 348.5},
                    {"th_dice", 82, -7.6, 359, 95, -10, 359.5}};
            for (Object[] v : w)
                if (only.size() == 1 || only.contains((String) v[0]) || only.contains(((String) v[0]).startsWith("sew_") ? "sewers" : "thieves"))
                    list.add(new Object[] {v[0], new Vec3(cx0 + num(v[1]) + 0.5, G + num(v[2]), cz0 + num(v[3]) + 0.5), new Vec3(cx0 + num(v[4]) + 0.5, G + num(v[5]), cz0 + num(v[6]) + 0.5)});
            return list;
        }
        if (only.contains("catacombs")) { // the Catacombs under the parvis: the chapel from the street, down its stair, the loculi, the ossuary, a family crypt, the rock chapel, the flooded gallery
            int G = g.ground(60, -310) - 1; // the parvis (level 24): the shape's y 0
            Object[][] w = { // name, eye, target (y from the parvis)
                    {"cata_entrance", 67, 3.4, -280, 60, 3.5, -294},
                    {"cata_stair", 60, 3.6, -292, 60, -7, -304},
                    {"cata_stair_up", 60, -8.6, -306, 60, -1, -295},
                    {"cata_vestibule", 56, -9.2, -307, 65, -10, -311},
                    {"cata_gallery", 78, -9.4, -319, 18, -9.2, -319},
                    {"cata_gallery_niches", 48, -9.6, -318, 41, -9.4, -320},
                    {"cata_ossuary", 26, -8.8, -302, 26, -8.6, -312},
                    {"cata_ossuary_wall", 27, -9.2, -305, 20, -8.5, -310},
                    {"cata_crypt", 77, -9.4, -319, 77, -10.6, -310},
                    {"cata_crypt_in", 77, -9.0, -316, 77, -11, -310},
                    {"cata_rock_chapel", 42, -9.2, -307.5, 53, -9.6, -307.5},
                    {"cata_south", 52, -9.4, -296, 14, -9.6, -296},
                    {"cata_flooded", 13, -14.4, -284, 46, -15.6, -284},
                    {"cata_flooded_boat", 36, -14.4, -284, 42, -16.4, -283}};
            for (Object[] v : w)
                if (only.size() == 1 || only.contains((String) v[0]))
                    list.add(new Object[] {v[0], new Vec3(cx0 + num(v[1]) + 0.5, G + num(v[2]), cz0 + num(v[3]) + 0.5), new Vec3(cx0 + num(v[4]) + 0.5, G + num(v[5]), cz0 + num(v[6]) + 0.5)});
            return list;
        }
        if (only.contains("forecourt")) { // outside the south gate: the traveller's way in, the toll, the market sheds, the caravan camp, the tannery, the shrine, from the air, by night
            int ra = CapitalForecourtGrounds.roadX(654), floor = g.ground(10, 572) - 1; // the apron outside the gate stands at the forecourt's floor
            int[][] lift = CapitalForecourt.Lift.compute(g::ground, floor); // the ground as the forecourt lays it
            java.util.function.IntBinaryOperator top = (x, z) -> x >= CapitalForecourtShape.X0 && x <= CapitalForecourtShape.X1 && z >= CapitalForecourtShape.Z0 && z <= CapitalForecourtShape.Z1
                    && CapitalForecourt.plot(x, z) ? floor + lift[x - CapitalForecourtShape.X0][z - CapitalForecourtShape.Z0] : g.ground(x, z) - 1;
            java.util.List<Object[]> w = new java.util.ArrayList<>(); // name, eye x, height over the ground, z, then the same for what it looks at
            w.add(new Object[] {"fc_approach", ra + 1, 2.7, 654, 10, 9, 560});
            w.add(new Object[] {"fc_toll", 23, 2.9, 617, 8, 1.5, 606});
            w.add(new Object[] {"fc_market", -12, 3.2, 604, -42, 2, 604});
            w.add(new Object[] {"fc_camp", -51, 3.4, 628, -70, 1.2, 616});
            w.add(new Object[] {"fc_tannery", -59, 3.2, 649, -75, 1.2, 658});
            w.add(new Object[] {"fc_shrine", 10, 2.4, 641, 15, 2, 645});
            w.add(new Object[] {"fc_air", 30, 55, 715, -30, 0, 625});
            w.add(new Object[] {"night_fc_camp", -51, 3.4, 628, -70, 1.2, 616});
            for (Object[] q : w)
                if (only.size() == 1 || only.contains((String) q[0])) {
                    int ex = ((Number) q[1]).intValue(), ez = ((Number) q[3]).intValue(), tx = ((Number) q[4]).intValue(), tz = ((Number) q[6]).intValue();
                    list.add(new Object[] {q[0], new Vec3(cx0 + ex + 0.5, top.applyAsInt(ex, ez) + num(q[2]), cz0 + ez + 0.5), new Vec3(cx0 + tx + 0.5, top.applyAsInt(tx, tz) + num(q[5]), cz0 + tz + 0.5)});
                }
            return list;
        }
        if (only.contains("slum")) { // the slum: down Rag Lane under the laundry, the well court, the soup kitchen, a family's room, the dosshouse, the gin shop, from the air, by night
            int G = g.ground(125, 420) - 1;
            java.util.List<Object[]> w = new java.util.ArrayList<>();
            w.add(new Object[] {"slum_lane", 98, G + 2.4, 420, 132, G + 5, 420});
            w.add(new Object[] {"slum_court", 131, G + 3.5, 421, 133, G + 3, 402});
            w.add(new Object[] {"slum_soup", 145, G + 3.9, 416, 139, G + 1.5, 410});
            w.add(new Object[] {"slum_family", 98, G + 8.3, 411, 102, G + 6.5, 415});
            w.add(new Object[] {"slum_doss", 129, G + 3.2, 397, 136, G + 1.2, 403});
            w.add(new Object[] {"slum_gin", 105, G + 3.2, 416, 109, G + 1.5, 413});
            w.add(new Object[] {"slum_air", 162, G + 40, 456, 126, G, 420});
            w.add(new Object[] {"night_slum_lane", 98, G + 2.4, 420, 132, G + 5, 420});
            for (Object[] q : w)
                if (only.size() == 1 || only.contains((String) q[0]))
                    list.add(new Object[] {q[0], new Vec3(cx0 + num(q[1]) + 0.5, num(q[2]), cz0 + num(q[3]) + 0.5), new Vec3(cx0 + num(q[4]) + 0.5, num(q[5]), cz0 + num(q[6]) + 0.5)});
            return list;
        }
        if (only.contains("nobles")) { // the noble quarter: the square, each house from it, a forecourt, the salon, the dining hall, a bedchamber, a garden, from the air, by night
            int G = g.ground(-505, -250) - 1;
            java.util.List<Object[]> w = new java.util.ArrayList<>();
            w.add(new Object[] {"nob_square", -482, G + 4, -250, -525, G + 3.5, -250});
            for (CapitalNoblesShape.Family f : CapitalNoblesShape.FAMILIES) {
                int c = f.c();
                w.add(new Object[] {"nob_" + f.key(), f.x(c, -10), G + 4.5, f.z(c, -10), f.x(c, 12), G + 9.5, f.z(c, 12)});
            }
            CapitalNoblesShape.Family v = CapitalNoblesShape.VARNE, a = CapitalNoblesShape.ASHCOMBE, m = CapitalNoblesShape.MORLAIX;
            int vc = v.c(), vlw = vc - 4;
            boolean vlow = !v.wingLeft(); // the salon away from the kitchen wing
            java.util.function.IntUnaryOperator vin = k -> vlow ? 1 + k : v.w() - 2 - k;
            boolean alow = a.wingLeft(); // Ashcombe's dining hall is on the wing's side
            java.util.function.IntUnaryOperator ain = k -> alow ? 1 + k : a.w() - 2 - k;
            int alw = a.c() - 4;
            w.add(new Object[] {"nob_forecourt", v.x(vc, 2), G + 3.2, v.z(vc, 2), v.x(vc, 12), G + 5, v.z(vc, 12)});
            w.add(new Object[] {"nob_salon", v.x(vin.applyAsInt(vlw - 2), 13), G + 4.2, v.z(vin.applyAsInt(vlw - 2), 13), v.x(vin.applyAsInt(0), 21), G + 3, v.z(vin.applyAsInt(0), 21)});
            w.add(new Object[] {"nob_dining", a.x(ain.applyAsInt(alw - 1), 24), G + 4.8, a.z(ain.applyAsInt(alw - 1), 24), a.x(ain.applyAsInt(1), 14), G + 2.5, a.z(ain.applyAsInt(1), 14)});
            w.add(new Object[] {"nob_bedchamber", v.x(vin.applyAsInt(1), 19), G + 10, v.z(vin.applyAsInt(1), 19), v.x(vin.applyAsInt(vlw / 2), 24), G + 8.5, v.z(vin.applyAsInt(vlw / 2), 24)});
            w.add(new Object[] {"nob_garden", m.x(m.c(), 27), G + 5, m.z(m.c(), 27), m.x(m.c(), 35), G + 2, m.z(m.c(), 35)});
            w.add(new Object[] {"nob_air", -458, G + 45, -228, -505, G, -250});
            w.add(new Object[] {"night_nob_square", -482, G + 4, -250, -525, G + 3.5, -250});
            for (Object[] q : w)
                if (only.size() == 1 || only.contains((String) q[0]))
                    list.add(new Object[] {q[0], new Vec3(cx0 + num(q[1]) + 0.5, num(q[2]), cz0 + num(q[3]) + 0.5), new Vec3(cx0 + num(q[4]) + 0.5, num(q[5]), cz0 + num(q[6]) + 0.5)});
            return list;
        }
        if (only.contains("stables")) { // the stables: the gate tower, the court, the stalls, tack room, forge, coach house, hayloft, the horse market, from the air, by night
            int G = g.ground(-515, 181) - 1;
            Object[][] w = {
                    {"stb_front", -479.5, G + 2.7, 165, -487, G + 9, 165},
                    {"stb_front_ne", -480, G + 3, 145, -490, G + 8, 165},
                    {"stb_court", -527, G + 2.7, 166, -498, G + 7, 165},
                    {"stb_range", -517, G + 2.7, 170, -517, G + 7, 158},
                    {"stb_stalls", -509, G + 2.6, 158, -530, G + 1.6, 156},
                    {"stb_tack", -510, G + 2.4, 174, -514, G + 1.5, 178},
                    {"stb_forge", -504.5, G + 2.6, 174, -504, G + 1.5, 178},
                    {"stb_coach", -522, G + 2.6, 174, -522, G + 1.5, 178},
                    {"stb_hayloft", -517, G + 7.6, 158, -530, G + 6.5, 154},
                    {"stb_market", -490, G + 3, 192, -525, G + 1, 186},
                    {"stb_air", -470, G + 45, 215, -515, G, 172},
                    {"night_stb_court", -527, G + 2.7, 166, -498, G + 7, 165}};
            for (Object[] v : w)
                if (only.size() == 1 || only.contains((String) v[0]))
                    list.add(new Object[] {v[0], new Vec3(cx0 + num(v[1]) + 0.5, num(v[2]), cz0 + num(v[3]) + 0.5), new Vec3(cx0 + num(v[4]) + 0.5, num(v[5]), cz0 + num(v[6]) + 0.5)});
            return list;
        }
        if (only.contains("barracks")) { // the barracks: the gate from the lane, the drill yard, a dormitory, the mess, the armoury, the office, from the air, by night
            int G = g.ground(88, 492) - 1;
            Object[][] w = {
                    {"bar_gate", 22, G + 3.2, 494, 44, G + 4, 492},
                    {"bar_drill", 84, G + 5, 495, 97, G + 1.5, 483},
                    {"bar_pells", 56, G + 4, 489, 66, G + 1.5, 478},
                    {"bar_dormitory", 54, G + 3.4, 466, 74, G + 1.5, 461},
                    {"bar_mess", 99, G + 3.2, 466, 116, G + 1.8, 461},
                    {"bar_armoury", 125, G + 3.4, 491, 132, G + 1.5, 482},
                    {"bar_office", 64, G + 3.4, 496, 70, G + 1.5, 503},
                    {"bar_air", 104, G + 24, 515, 86, G, 482},
                    {"bar_gate_in", 61, G + 2.8, 490, 48, G + 3.5, 492},
                    {"night_bar_yard", 76, G + 9, 493, 108, G + 1, 474}};
            for (Object[] v : w)
                if (only.size() == 1 || only.contains((String) v[0])) // "barracks,bar_gate,...": just those views
                    list.add(new Object[] {v[0], new Vec3(cx0 + num(v[1]) + 0.5, num(v[2]), cz0 + num(v[3]) + 0.5), new Vec3(cx0 + num(v[4]) + 0.5, num(v[5]), cz0 + num(v[6]) + 0.5)});
            return list;
        }
        if (only.contains("inns")) { // the four inns: each from its street, its taproom and its sign; the coaching yard, a guest room, a kitchen, the ring, by night
            java.util.List<Object[]> w = new java.util.ArrayList<>();
            int[] doors = {8, 21, 4, 10}, signs = {13, 17, 9, 6};
            for (int i = 0; i < CapitalInnShape.INNS.size(); i++) {
                CapitalInnShape.Inn inn = CapitalInnShape.INNS.get(i);
                int[] d0 = CapitalInnShape.at(inn, doors[i], -8), d1 = CapitalInnShape.at(inn, doors[i], 0);
                int G = g.ground(d0[0], d0[1]) - 1, wd = inn.house().w();
                int[] t0 = CapitalInnShape.at(inn, i == 1 ? 17 : 2, 2), t1 = CapitalInnShape.at(inn, wd - 4, 7), s0 = CapitalInnShape.at(inn, signs[i] + 3, -5), s1 = CapitalInnShape.at(inn, signs[i], -2);
                w.add(new Object[] {"inn_" + inn.key() + "_front", d0[0], G + 3.5, d0[1], d1[0], G + 5, d1[1]});
                w.add(new Object[] {"inn_" + inn.key() + "_taproom", t0[0], G + 4.1, t0[1], t1[0], G + 2.2, t1[1]}); // from a front corner under the ceiling, over the heads, to the bar
                w.add(new Object[] {"inn_" + inn.key() + "_sign", s0[0], G + 4.2, s0[1], s1[0], G + 6, s1[1]});
                if (i == 0) {
                    int[] k0 = CapitalInnShape.at(inn, 5, 10), k1 = CapitalInnShape.at(inn, 1, 12);
                    w.add(new Object[] {"inn_kitchen", k0[0], G + 2.6, k0[1], k1[0], G + 1.4, k1[1]});
                    w.add(new Object[] {"night_inn_anchor", d0[0], G + 4, d0[1], d1[0], G + 3, d1[1]});
                }
                if (i == 1) {
                    int[] r0 = CapitalInnShape.at(inn, 4, 4), r1 = CapitalInnShape.at(inn, 1, 1);
                    w.add(new Object[] {"inn_guest_room", r0[0], G + 11.6, r0[1], r1[0], G + 10.6, r1[1]});
                    w.add(new Object[] {"inn_coach_yard", -56, G + 5, 412, -75, G + 1.5, 420});
                    w.add(new Object[] {"inn_coach_arch", -70, G + 2.7, 447, -70, G + 2, 425});
                }
                if (i == 2) w.add(new Object[] {"inn_ring", -529, G + 9, 243, -529, G + 1, 232});
                if (i == 3) w.add(new Object[] {"inn_pear_garden", 468, G + 5, -111, 452, G + 1, -104});
            }
            for (Object[] v : w)
                if (only.size() == 1 || only.contains((String) v[0])) // "inns,inn_anchor_front,...": just those views
                    list.add(new Object[] {v[0], new Vec3(cx0 + num(v[1]) + 0.5, num(v[2]), cz0 + num(v[3]) + 0.5), new Vec3(cx0 + num(v[4]) + 0.5, num(v[5]), cz0 + num(v[6]) + 0.5)});
            return list;
        }
        if (only.contains("eastmarket")) { // the East Craft Market: from the air, two street approaches, under the roof both ways, its gable and a post, three stalls, the shops inside, the weighhouse, the wagon yard, the rope walk, the well, by night
            int G = g.ground(336, -52) - 1;
            Object[][] w = {
                    {"em_air", 300, G + 60, 10, 336, G, -52},
                    {"em_from_north", 336, G + 2.7, -95, 336, G + 3, -60},
                    {"em_from_west", 284, G + 2.7, -40, 320, G + 3, -48},
                    {"em_under_west", 306, G + 2.7, -53, 360, G + 3, -53},
                    {"em_under_east", 365, G + 2.7, -53, 310, G + 3, -53},
                    {"em_gable", 300, G + 6, -38, 312, G + 9, -53},
                    {"em_gable_north", 300, G + 6, -68, 312, G + 9, -53},
                    {"em_post", 314, G + 3, -63, 312, G + 4.5, -60},
                    {"em_stall_rope", 317, G + 2.5, -54, 315, G + 1.5, -57},
                    {"em_stall_leather", 315, G + 2.5, -53, 315, G + 1.5, -49},
                    {"em_stall_furs", 327, G + 2.5, -53, 327, G + 1.5, -49},
                    {"em_ropemaker_in", 302, G + 2.7, -25, 295, G + 1.5, -29},
                    {"em_turner_in", 322, G + 2.7, -15, 322, G + 1.5, -7},
                    {"em_furrier_in", 348, G + 2.7, -15, 348, G + 1.5, -7},
                    {"em_weighhouse", 364, G + 2.7, -53, 372, G + 1.5, -53},
                    {"em_wagons", 366, G + 5, -55, 375, G + 1, -66},
                    {"em_rope_walk", 305, G + 3, -30, 345, G + 1.5, -28},
                    {"em_well", 299, G + 3, -49, 293, G + 1.5, -53},
                    {"em_mouth_north", 338, G + 2.2, -93, 336, G, -88},
                    {"em_mouth_west", 287, G + 2.2, -39, 284, G, -42},
                    {"night_em_market", 330, G + 6, -72, 336, G + 2, -50},
                    {"night_em_under", 306, G + 2.7, -53, 360, G + 3, -53}};
            for (Object[] v : w)
                if (only.size() == 1 || only.contains((String) v[0])) // "eastmarket,em_air,...": just those views
                    list.add(new Object[] {v[0], new Vec3(cx0 + num(v[1]) + 0.5, num(v[2]), cz0 + num(v[3]) + 0.5), new Vec3(cx0 + num(v[4]) + 0.5, num(v[5]), cz0 + num(v[6]) + 0.5)});
            return list;
        }
        if (only.contains("market")) { // the Market Hall: from the air, its front, two street approaches, through the hall both ways, each trade, the middle, the yard, the roof, the clock and by night
            int G = g.ground(-290, 182) - 1;
            Object[][] w = {
                    {"market_air", -330, G + 70, 250, -238, G, 182},
                    {"market_air_ne", -165, G + 60, 115, -238, G, 182},
                    {"market_front", -296, G + 4, 182, -274, G + 9, 182},
                    {"market_from_street", -301, G + 2.7, 213, -262, G + 6, 182},
                    {"market_from_lane", -179, G + 2.7, 207, -262, G + 4, 201},
                    {"market_promenade", -276, G + 2.7, 163, -205, G + 2.5, 163},
                    {"market_forecourt", -294, G + 4, 197, -276, G + 2, 178},
                    {"market_in_west", -271, G + 2.7, 182, -200, G + 3, 182},
                    {"market_in_east", -205, G + 2.7, 182, -274, G + 3, 182},
                    {"market_meat", -262, G + 2.7, 181, -262, G + 1.6, 175},
                    {"market_bread", -262, G + 2.7, 183, -262, G + 1.6, 189},
                    {"market_fish", -250, G + 2.7, 181, -250, G + 1.6, 175},
                    {"market_cheese", -250, G + 2.7, 183, -250, G + 1.6, 189},
                    {"market_middle", -230, G + 2.7, 182, -240, G + 2, 187},
                    {"market_reeve", -236, G + 2.7, 181, -238, G + 1.8, 176},
                    {"market_spice", -226, G + 2.7, 181, -226, G + 1.6, 175},
                    {"market_greens", -226, G + 2.7, 183, -226, G + 1.6, 189},
                    {"market_fruit", -214, G + 2.7, 181, -214, G + 1.6, 175},
                    {"market_tavern", -212, G + 2.7, 182, -213, G + 1.4, 193},
                    {"market_stores", -206, G + 2.7, 183, -204, G + 2, 177},
                    {"market_aisle_north", -272, G + 2.7, 171, -200, G + 2.5, 171},
                    {"market_aisle_south", -200, G + 2.7, 193, -272, G + 2.5, 193},
                    {"market_timbers", -235, G + 2.7, 182, -231, G + 24, 182},
                    {"market_yard", -179, G + 5, 206, -195, G + 1, 176},
                    {"market_clock", -291, G + 12, 182, -275, G + 19, 182},
                    {"night_market_in", -271, G + 2.7, 182, -200, G + 3, 182},
                    {"night_market_front", -302, G + 6, 182, -238, G + 8, 182}};
            for (Object[] v : w)
                if (only.size() == 1 || only.contains((String) v[0])) // "market,market_meat,...": just those views
                    list.add(new Object[] {v[0], new Vec3(cx0 + num(v[1]) + 0.5, num(v[2]), cz0 + num(v[3]) + 0.5), new Vec3(cx0 + num(v[4]) + 0.5, num(v[5]), cz0 + num(v[6]) + 0.5)});
            return list;
        }
        if (only.contains("square")) { // the Great Square: from the air, in from each of its four roads, the fountain, the market, the arcades, its people and by night
            int G = g.ground(-58, 120) - 1;
            Object[][] w = {
                    {"square_air", -58, G + 95, 225, -58, G, 128},
                    {"square_air_down", -58, G + 70, 150, -58, G, 131},
                    {"square_from_north", -82, G + 9, 80, -62, G + 2, 128},
                    {"square_from_east", 14, G + 2.7, 121, -58, G + 3, 131},
                    {"square_from_south", -62, G + 2.7, 186, -58, G + 3, 132},
                    {"square_from_west", -129, G + 2.7, 136, -58, G + 3, 132},
                    {"square_in_north", -74, G + 2.7, 96, -58, G + 5, 132},
                    {"square_in_east", -4, G + 2.7, 125, -58, G + 5, 132},
                    {"square_in_south", -61, G + 2.7, 168, -58, G + 5, 132},
                    {"square_in_west", -111, G + 2.7, 135, -58, G + 5, 132},
                    {"square_fountain", -42, G + 5.5, 148, -58, G + 8, 132},
                    {"square_fountain_close", -51, G + 4.7, 120, -58, G + 6, 132},
                    {"square_fountain_top", -58, G + 4.7, 156, -58, G + 15, 132},
                    {"square_urns", -62, G + 2.9, 184, -60, G + 2.5, 174},
                    {"square_terrace_steps", -28, G + 2.7, 141, -36, G + 2, 132},
                    {"square_market", -36, G + 6, 146, -8, G + 1, 160},
                    {"square_market_aisle", -33, G + 2.7, 152, 10, G + 2, 152},
                    {"square_market_west", -80, G + 6, 146, -108, G + 1, 160},
                    {"square_pavilion", -29, G + 3, 131, -16, G + 2.5, 139},
                    {"square_arcade_north", -55, G + 2.7, 94, -62, G + 3, 80},
                    {"square_arcade_walk", -68, G + 2.7, 82, -40, G + 2.5, 82},
                    {"square_arcade_east", 2, G + 2.7, 124, 14, G + 4, 134},
                    {"square_arcade_back", -2, G + 16, 150, 14, G + 5, 134},
                    {"square_crier", -107, G + 3.2, 117, -116, G + 2.8, 114},
                    {"square_well_pillory", -98, G + 2.7, 157, -109, G + 2, 148},
                    {"square_halberdiers", -81, G + 2.7, 104, -81, G + 3, 90},
                    {"night_square_fountain", -40, G + 6, 152, -58, G + 6, 132},
                    {"night_square_market", -36, G + 4, 146, -8, G + 2, 158},
                    {"night_square_air", -58, G + 70, 215, -58, G, 128}};
            for (Object[] v : w)
                if (only.size() == 1 || only.contains((String) v[0])) // "square,square_in_south,...": just those views
                    list.add(new Object[] {v[0], new Vec3(cx0 + num(v[1]) + 0.5, num(v[2]), cz0 + num(v[3]) + 0.5), new Vec3(cx0 + num(v[4]) + 0.5, num(v[5]), cz0 + num(v[6]) + 0.5)});
            return list;
        }
        if (only.contains("library")) { // the Library: its four sides, forecourt, court and garden, from the air, and through the reading hall, galleries, stairs, wings and cellar
            int G = g.ground(55, -140) - 1;
            Object[][] w = {
{"library_front", 55, G + 2.8, -127, 55, G + 12, -165},
                    {"library_front_oblique", 26, G + 2.8, -133, 60, G + 12, -160},
                    {"library_gable", 55, G + 13, -139, 55, G + 27, -155},
                    {"library_steps", 55, G + 2.8, -145, 55, G + 9, -158},
                    {"library_plinth", 31, G + 2.3, -151, 40, G + 2.4, -160},
                    {"library_forecourt", 66, G + 2.8, -131, 52, G + 4, -146},
                    {"library_loggia", 50, G + 5.7, -157, 62, G + 7, -157},
                    {"library_west_yard", 18, G + 2.8, -158, 30, G + 10, -185},
                    {"library_east_yard", 95.5, G + 2.8, -186, 85, G + 8, -200},
                    {"library_turret", 80, G + 2.8, -135, 92, G + 24, -163},
                    {"library_north", 55, G + 2.8, -225, 55, G + 10, -190},
                    {"library_wing_gable", 34, G + 7, -219, 34, G + 17, -205},
                    {"library_garden", 44, G + 2.8, -225, 72, G + 1, -210},
                    {"library_garden_gate", 55, G + 2.8, -212, 55, G + 3, -229},
                    {"library_court", 55, G + 5.7, -186, 55, G + 6, -205},
                    {"library_court_south", 55, G + 5.7, -203, 55, G + 10, -183},
                    {"library_court_arcade", 55, G + 5.7, -192, 47, G + 6.6, -186},
                    {"library_court_tree", 49, G + 5.7, -189, 60.5, G + 11, -201.5},
                    {"library_cloister", 42.5, G + 5.7, -203, 42.5, G + 5.5, -185},
                    {"library_air_sw", 5, G + 60.1, -110, 55, G + 10, -180},
                    {"library_air_ne", 105, G + 55.1, -238, 55, G + 8, -190},
                    {"library_roof", 24, G + 30.1, -146, 70, G + 24, -170},
                    {"library_hall_west", 26, G + 5.7, -171, 80, G + 10, -171},
                    {"library_hall_east", 81, G + 5.7, -171, 30, G + 12, -171},
                    {"library_hall_entrance", 55, G + 5.7, -162, 55, G + 12, -181},
                    {"library_hall_desk", 58, G + 5.7, -167, 54.5, G + 5, -173},
                    {"library_hall_roof", 50, G + 5.7, -171, 72, G + 30, -171},
                    {"library_hall_alcove", 61, G + 5.7, -177, 62.5, G + 5, -181},
                    {"library_hall_end_east", 82, G + 5.7, -174, 86, G + 5, -170},
                    {"library_gallery1", 30, G + 11.7, -179, 75, G + 10, -168},
                    {"library_gallery1_south", 60, G + 11.7, -163, 40, G + 10, -178},
                    {"library_gallery2", 80, G + 17.7, -163, 35, G + 12, -175},
                    {"library_gallery2_north", 40, G + 17.7, -179, 70, G + 20, -165},
                    {"library_bay", 55, G + 11.7, -162, 55, G + 11, -154},
                    {"library_stair", 39, G + 5.7, -173, 31, G + 7.5, -176},
                    {"library_stair_side", 33, G + 5.7, -171, 33, G + 6.5, -177},
                    {"library_stair_upper", 26, G + 11.7, -177, 25, G + 13.5, -169},
                    {"library_wing_stair", 35, G + 5.7, -193, 38.5, G + 7, -188},
                    {"library_turret_stair", 88.6, G + 5.7, -163.6, 89, G + 8, -167.5},
                    {"library_lantern", 90, G + 35.7, -163, 94, G + 35, -165},
                    {"library_scriptorium", 31, G + 5.7, -184, 36, G + 5, -193},
                    {"library_bindery", 38, G + 5.7, -196, 31, G + 4.8, -202},
                    {"library_map_room", 31, G + 11.7, -185, 35, G + 10.5, -200},
                    {"library_map_room_north", 38, G + 11.7, -199.5, 30, G + 10.8, -201},
                    {"library_archive", 79, G + 5.7, -184, 74, G + 4.8, -200},
                    {"library_lecture", 76, G + 12.7, -195, 76, G + 11, -204},
                    {"library_lecture_front", 72, G + 11.7, -203.5, 78, G + 11.6, -195},
                    {"library_study", 72, G + 11.7, -184, 79, G + 10.6, -190},
                    {"library_cellar", 76, G + -2.3, -203, 76, G + -2.6, -190},
                    {"library_cellar_north", 76, G + -2.3, -195, 76, G + -3.4, -204},
                    {"staff_head_librarian", 55, G + 5.7, -168.6, 55, G + 5.3, -172},
                    {"staff_librarian_alcove", 61, G + 5.7, -177.6, 63, G + 5.3, -179.4},
                    {"staff_librarian_gallery", 49, G + 11.7, -178.6, 46, G + 11.3, -180.2},
                    {"staff_scholar_west", 26.6, G + 5.7, -172.6, 25, G + 5, -175.6},
                    {"staff_scholar_alcove", 45.3, G + 5.7, -177.6, 43, G + 5, -180.4},
                    {"staff_scholar_gallery", 64.3, G + 11.7, -162.4, 67.4, G + 11, -164},
                    {"staff_scribes", 33, G + 5.7, -192.6, 30, G + 5, -189.6},
                    {"staff_bookbinder", 36.3, G + 5.7, -197.6, 34, G + 5.1, -199.8},
                    {"staff_map_maker", 35.6, G + 11.7, -202.6, 33, G + 11.1, -200.8},
                    {"staff_archivist", 77.3, G + 5.7, -183.6, 74, G + 5.3, -184.2},
                    {"staff_lecturer", 77, G + 11.7, -201.6, 80, G + 11.3, -203.4},
                    {"staff_astronomer", 90.7, G + 35.7, -162, 94, G + 35.2, -164.6},
                    {"staff_porter", 55, G + 5.7, -156.6, 58, G + 5.3, -157.2},
                    {"staff_gardener", 52, G + 5.7, -195.6, 49, G + 5.1, -193.8},
                    {"night_library_front", 40, G + 2.8, -132, 58, G + 12, -160},
                    {"night_library_hall", 26, G + 5.7, -171, 80, G + 10, -171},
                    {"night_library_gallery", 30, G + 17.7, -179, 75, G + 12, -168},
                    {"night_library_court", 55, G + 5.7, -201, 55, G + 7, -183},
                    {"night_library_garden", 55, G + 2.8, -226, 55, G + 8, -200},
                    {"night_library_scriptorium", 31, G + 5.7, -184, 36, G + 5, -193}};
            // "library,libraryfix": only the views of what the last round changed
            java.util.Set<String> fix = java.util.Set.of("library_stair", "library_stair_side", "library_stair_upper", "library_wing_stair", "library_hall_west", "library_scriptorium", "library_turret_stair",
                    "library_east_yard", "library_forecourt", "night_library_front", "staff_lecturer", "staff_head_librarian", "staff_librarian_alcove", "staff_scholar_west", "staff_scholar_gallery",
                    "staff_astronomer", "staff_scribes", "staff_map_maker");
            for (Object[] v : w)
                if (!only.contains("libraryfix") || fix.contains(v[0])) list.add(new Object[] {v[0], new Vec3(cx0 + num(v[1]) + 0.5, num(v[2]), cz0 + num(v[3]) + 0.5), new Vec3(cx0 + num(v[4]) + 0.5, num(v[5]), cz0 + num(v[6]) + 0.5)});
            return list;
        }
        if (only.contains("melee")) { // the Melee Guild
            int G = g.ground(-300, 50) - 1;
            double lo = G + 2.7, up = G + 10.7;
            // this round: the four sides from the air and from the street, the way in, and what was changed within
            double[][] v = {
                    {-398, G + 44, 22, -358, G + 2, 14},
                    {-362, lo, 1, -361, G + 1.5, 22},
                    {-366, lo, 20, -340, G + 2, 20},
                    {-300, G + 52, -58, -297, G + 3, -13},
                    {-353, lo, -16, -300, G + 2, -15},
                    {-188, G + 46, 40, -231, G + 2, 40},
                    {-228, lo, 96, -228, G + 2, 30},
                    {-282, G + 40, 132, -282, G + 3, 92},
                    {-268, lo, 96, -283, G + 4, 93},
                    {-336, lo + 0.5, 2, -347, G + 3, -8},
                    {-271, up + 0.4, 9, -260, G + 10, 13},
                    {-289, lo + 1, 38, -296, G + 2.5, 45},
                    {-316, G + 3.2, 60, -324, G + 1.8, 64},
                    {-251, lo, -4, -255, G + 2, -8},
                    {-290, G + 5, 70, -282, G + 3.5, 92}};
            String[] names = {"melee_west_air", "melee_west_walk", "melee_west_entrance", "melee_north_air", "melee_north_lane", "melee_east_air", "melee_east_lane",
                    "melee_south_air", "melee_south_street", "melee_kitchen", "melee_cubicles", "melee_ring_shelter", "melee_weights", "melee_armourer", "night_melee_south_gate"};
            for (int i = 0; i < v.length; i++)
                list.add(new Object[] {names[i], new Vec3(cx0 + v[i][0] + 0.5, v[i][1], cz0 + v[i][2] + 0.5), new Vec3(cx0 + v[i][3] + 0.5, v[i][4], cz0 + v[i][5] + 0.5)});
            return list;
        }
        if (only.contains("castle")) { // the King's castle: from the parade, from the air, in its bailey, at its portal
            int T = g.ground(-190, -200), O = T + 12, I = T + 22;
            double[][] v = {
                    {-232, I + 4, -474, -232, I + 3, -525},
                    {-232, I + 30, -372, -232, I, -425},
                    {-190, O + 16, -305, -190, O, -256}};
            String[] names = {"castle_folk_throne", "castle_folk_court", "castle_folk_gate"};
            for (int i = 0; i < v.length; i++)
                list.add(new Object[] {names[i], new Vec3(cx0 + v[i][0] + 0.5, v[i][1], cz0 + v[i][2] + 0.5), new Vec3(cx0 + v[i][3] + 0.5, v[i][4], cz0 + v[i][5] + 0.5)});
            for (var wy : CapitalWays.WAYS.ways)
                if (wy.x() > -440 && wy.x() < -40 && wy.z() < -220) result.add("way " + wy);
            return list;
        }
        if (only.contains("life")) { // the street life: one of each kind near the middle, from the street in front of it, and two wider
            var L = CapitalStreetLife.LIFE;
            int n = 0;
            for (var t : CapitalStreetLife.Type.values()) {
                var p = L.props.stream().filter(q -> q.type() == t && L.placed(q)).min(java.util.Comparator.comparingDouble(q -> Math.hypot(q.x() + 60, q.z() + 40))).orElse(null);
                if (p == null) continue;
                int[] at = CapitalStreetLife.cell(p, 1, 0), eye = CapitalStreetLife.cell(p, -3, p.type().depth + 4);
                list.add(new Object[] {"life_" + t.name().toLowerCase(), new Vec3(cx0 + eye[0] + 0.5, g.ground(eye[0], eye[1]) + 2.6, cz0 + eye[1] + 0.5),
                        new Vec3(cx0 + at[0] + 0.5, g.ground(at[0], at[1]) + 0.5, cz0 + at[1] + 0.5)});
                if (n++ < 2) {
                    int[] far = CapitalStreetLife.cell(p, -16, p.type().depth + 1);
                    list.add(new Object[] {"life_street_" + n, new Vec3(cx0 + far[0] + 0.5, g.ground(far[0], far[1]) + 3.5, cz0 + far[1] + 0.5),
                            new Vec3(cx0 + at[0] + 0.5, g.ground(at[0], at[1]) + 1, cz0 + at[1] + 0.5)});
                }
            }
        }
        for (String d : only.isEmpty() ? List.of("common", "noble", "scholar", "craft", "east", "slum", "harbour") : only.stream().filter(q -> !q.equals("parade") && !q.equals("life") && !q.equals("archery") && !q.equals("streets") && !q.equals("temple") && !q.equals("library")).toList()) {
            var hs = H.houses.stream().filter(h -> h.district().equals(d) && h.floors() >= 2).toList();
            if (hs.isEmpty()) continue;
            double mx0 = hs.stream().mapToDouble(h -> h.x0()).average().orElse(0), mz0 = hs.stream().mapToDouble(h -> h.z0()).average().orElse(0);
            var sorted = hs.stream().sorted(java.util.Comparator.comparingDouble(q -> Math.hypot(q.x0() - mx0, q.z0() - mz0))).toList();
            int n = 0;
            for (var h : sorted) { // the first two near the middle with 14 blocks of open street before the door
                var dr = h.door();
                int[] st = CapitalHouses.doorStep(h);
                boolean open = true;
                for (int t = 1; t <= 14 && open; t++) open = !H.built(st[0] + dr.getStepX() * t, st[1] + dr.getStepZ() * t);
                if (!open) continue;
                double mx = (h.x0() + h.x1()) / 2.0, mz = (h.z0() + h.z1()) / 2.0;
                int gy = g.ground(st[0], st[1]);
                var side = dr.getClockWise();
                list.add(new Object[] {d + "_street" + (n == 0 ? "" : n + 1), new Vec3(cx0 + st[0] + dr.getStepX() * 13 + side.getStepX() * 7 + 0.5, gy + 3.6, cz0 + st[1] + dr.getStepZ() * 13 + side.getStepZ() * 7 + 0.5),
                        new Vec3(cx0 + mx + 0.5, gy + 6, cz0 + mz + 0.5)});
                if (++n == 2) {
                    list.add(new Object[] {d + "_roofs", new Vec3(cx0 + mx + dr.getStepX() * 40 + 20, gy + 34, cz0 + mz + dr.getStepZ() * 40 + 20), new Vec3(cx0 + mx + 0.5, gy + 6, cz0 + mz + 0.5)});
                    break;
                }
            }
        }
        return list;
    }

    /** The harbour's houses (ringharbour): high over the water at them, low from the quay, over the roofs from the south-west, the piers. */
    private static List<Object[]> harbourViews(CapitalRing.Ring r) {
        var g = r.self();
        List<Object[]> list = new ArrayList<>();
        int[][] v = {{265, 245, 34, 160, 310, 0}, {232, 282, 5, 175, 320, 5}, {95, 395, 28, 185, 300, 0}, {200, 330, 14, 150, 280, 4}, {330, 250, 12, 410, 300, 0}};
        String[] names = {"harbour_high", "harbour_quay", "harbour_roofs", "harbour_close", "harbour_piers"};
        for (int i = 0; i < v.length; i++)
            list.add(new Object[] {names[i], new Vec3(cx0 + v[i][0] + 0.5, g.ground(v[i][0], v[i][1]) + v[i][2] + 0.6, cz0 + v[i][1] + 0.5),
                    new Vec3(cx0 + v[i][3] + 0.5, g.ground(v[i][3], v[i][4]) + v[i][5], cz0 + v[i][4] + 0.5)});
        // three houses close up: from in front of the door, off to one side, a little up
        var hs = CapitalHouses.HOUSES.houses;
        for (int i = 0; i < 3 && !hs.isEmpty(); i++) {
            var h = hs.get((i * 7 + 3) % hs.size());
            double mx = (h.x0() + h.x1()) / 2.0, mz = (h.z0() + h.z1()) / 2.0, half = (h.door().getAxis() == net.minecraft.core.Direction.Axis.Z ? h.z1() - h.z0() : h.x1() - h.x0()) / 2.0;
            var d = h.door();
            double ex = mx + d.getStepX() * (half + 13) + d.getClockWise().getStepX() * 7, ez = mz + d.getStepZ() * (half + 13) + d.getClockWise().getStepZ() * 7;
            int gy = g.ground(h.x0(), h.z0());
            list.add(new Object[] {"house_" + i, new Vec3(cx0 + ex, gy + 6.6, cz0 + ez), new Vec3(cx0 + mx + 0.5, gy + 4, cz0 + mz + 0.5)});
        }
        // two of the harbour's cranes from along the quay, and a quay-front store
        var cr = CapitalHarbour.HARBOUR.cranes.stream().filter(k -> !k.onPier()).toList();
        for (int i = 0; i < Math.min(2, cr.size()); i++) {
            var k = cr.get(i * Math.max(1, cr.size() / 2));
            var d = k.dir();
            double ex = k.x() - d.getStepX() * 10 + d.getClockWise().getStepX() * 14, ez = k.z() - d.getStepZ() * 10 + d.getClockWise().getStepZ() * 14;
            int gy = g.ground(k.x(), k.z());
            list.add(new Object[] {"crane_" + i, new Vec3(cx0 + ex, gy + 7.6, cz0 + ez), new Vec3(cx0 + k.x() + d.getStepX() * 2 + 0.5, gy + 5, cz0 + k.z() + d.getStepZ() * 2 + 0.5)});
        }
        hs.stream().filter(CapitalHouses.House::gable).findFirst().ifPresent(h -> {
            var d = h.door();
            double mx = (h.x0() + h.x1()) / 2.0, mz = (h.z0() + h.z1()) / 2.0;
            int gy = g.ground(h.x0(), h.z0());
            list.add(new Object[] {"store", new Vec3(cx0 + mx + d.getStepX() * 20 + d.getClockWise().getStepX() * 9, gy + 8.6, cz0 + mz + d.getStepZ() * 20 + d.getClockWise().getStepZ() * 9),
                    new Vec3(cx0 + mx + 0.5, gy + 9, cz0 + mz + 0.5)});
        });
        // the raised quay: two piers' stairs from the deck, off to the side; the two ramps up from below; the quay wall from a pier
        var st = CapitalHarbour.HARBOUR.stairs;
        for (int i = 0; i < Math.min(2, st.size()); i++) {
            int[] q = st.get(i * Math.max(1, st.size() / 2));
            double ex = q[0] + q[2] * 9 - q[3] * 6, ez = q[1] + q[3] * 9 + q[2] * 6;
            int qy = g.ground(q[0] - q[2], q[1] - q[3]); // the quay behind the stair (a pier's columns read as water)
            list.add(new Object[] {"pier_stair_" + i, new Vec3(cx0 + ex + 0.5, qy - 2.2, cz0 + ez + 0.5), new Vec3(cx0 + q[0] + 0.5, qy - 2, cz0 + q[1] + 0.5)});
            list.add(new Object[] {"pier_" + i, new Vec3(cx0 + q[0] + q[2] * 34 - q[3] * 16 + 0.5, qy + 3, cz0 + q[1] + q[3] * 34 + q[2] * 16 + 0.5),
                    new Vec3(cx0 + q[0] + q[2] * 16 + 0.5, qy - 3, cz0 + q[1] + q[3] * 16 + 0.5)});
        }
        int[][] ramps = {{352, 70, 4, 355, 130, 0}};
        String[] rn = {"ramp_ne"};
        for (int i = 0; i < ramps.length; i++)
            list.add(new Object[] {rn[i], new Vec3(cx0 + ramps[i][0] + 0.5, g.ground(ramps[i][0], ramps[i][1]) + ramps[i][2] + 0.6, cz0 + ramps[i][1] + 0.5),
                    new Vec3(cx0 + ramps[i][3] + 0.5, g.ground(ramps[i][3], ramps[i][4]) + ramps[i][5], cz0 + ramps[i][4] + 0.5)});
        list.addAll(plotViews(r)); // the shop district from high up and along the craft street: the city's blocks
        list.add(new Object[] {"city_over", new Vec3(cx0 - 60.5, g.ground(-60, 300) + 70, cz0 + 300.5), new Vec3(cx0 - 120.5, g.ground(-120, 120), cz0 + 120.5)});
        return list;
    }

    /**
     * The plots (ringquick, and the full run): low and oblique over the harbour's warehouses with the common inn and the
     * slum's barracks, low over the castle gate's towers and the scholars' tower, high over the shop district, and along
     * the craft street between its rows of plots.
     */
    private static List<Object[]> plotViews(CapitalRing.Ring r) {
        var g = r.self();
        List<Object[]> list = new ArrayList<>();
        // name, eye x z and height over its ground, target x z and height over its ground (plan blocks)
        int[][] v = {{80, 365, 24, 165, 300, 0}, {-125, -195, 30, -185, -250, 0}, {-160, 400, 110, -270, 235, 0}, {-128, 237, 3, -360, 239, 1}};
        String[] names = {"plots_low_harbour", "plots_low_castle", "plots_high_shops", "plots_street"};
        for (int i = 0; i < v.length; i++)
            list.add(new Object[] {names[i], new Vec3(cx0 + v[i][0] + 0.5, g.ground(v[i][0], v[i][1]) + v[i][2] + 0.6, cz0 + v[i][1] + 0.5),
                    new Vec3(cx0 + v[i][3] + 0.5, g.ground(v[i][3], v[i][4]) + v[i][5], cz0 + v[i][4] + 0.5)});
        return list;
    }

    /**
     * The low harbour bridge (nearest plan 376, 405) from a quay 14 to 40 rows off it, low by the water, showing its arches.
     * The quay is the first dry block out from the bridge's middle along that row and must be quay: past the wide harbour
     * water a row can run out to the wall line, where the eye once stood outside the city in unloaded ground (empty sky).
     */
    private static @org.jspecify.annotations.Nullable Object[] harbourBridgeView(CapitalRing.Ring r) {
        var g = r.self();
        CapitalPlan plan = CapitalPlan.PLAN;
        int quay = plan.kinds.indexOf("quay");
        CapitalBridges.Bridge b = CapitalBridges.BRIDGES.bridges.stream()
                .min(java.util.Comparator.comparingDouble(x -> Math.hypot(x.x() - 376, x.z() - 405))).orElse(null);
        if (b == null) return null;
        int mid = (b.w0() + b.w1()) / 2;
        for (int off = 14; off <= 40; off++)
            for (int c : new int[] {b.cb() + off, b.ca() - off})
                for (int dir : new int[] {-1, 1}) {
                    int q = mid;
                    while (Math.abs(q - mid) < 90 && CapitalRing.planWet(b.point(q, c))) q += dir;
                    int[] e = b.point(q, c);
                    if (plan.kind(e[0], e[1]) != quay) continue;
                    int[] t = b.point(mid, c > b.cb() ? b.cb() : b.ca()), w = b.point(mid, b.ca());
                    int water = g.ground(w[0], w[1]) + CapitalGround.BED - 1; // the city's base: the river's surface
                    result.add("harbour bridge at " + b.x() + ", " + b.z() + ": eye on the quay at " + e[0] + ", " + e[1]);
                    return new Object[] {"ring_bridge_harbour", new Vec3(cx0 + e[0] + 0.5, g.ground(e[0], e[1]) + 1.7, cz0 + e[1] + 0.5),
                            new Vec3(cx0 + t[0] + 0.5, water + 2, cz0 + t[1] + 0.5)};
                }
        result.add("harbour bridge at " + b.x() + ", " + b.z() + ": no quay found for the view");
        return null;
    }

    private static double num(Object o) {
        return ((Number) o).doubleValue();
    }

    private static void finish(Minecraft mc) {
        try {
            Files.write(new File(out, "cw_result.txt").toPath(), result);
        } catch (Exception ignored) {}
        stage = -2;
        mc.stop();
    }

    private static void cmd(String c) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
    }

    private static void view(Vec3 at, Vec3 target) {
        Minecraft mc = Minecraft.getInstance();
        if (camera == null) {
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
    }

    private static void shot(String name) {
        Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(new File(out, "cw_" + name + ".png"));
                result.add("shot " + name);
            } catch (Exception e) {
                result.add("screenshot " + name + " failed: " + e);
            }
        });
    }

    private CapitalShots() {}
}
