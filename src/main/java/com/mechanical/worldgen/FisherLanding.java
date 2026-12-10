package com.mechanical.worldgen;

import java.util.Optional;

import com.mechanical.DryingRackBlock;
import com.mechanical.Mechanical;
import com.mechanical.Preserving;
import com.mechanical.SmokingRackBlock;
import com.mechanical.capital.CapitalBlocks;
import com.mechanical.capital.CapitalFurniture;
import com.mechanical.people.FisherFolk;
import com.mechanical.worldgen.region.RegionCheck;
import com.mechanical.worldgen.region.RegionEngine;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jspecify.annotations.Nullable;

/**
 * The Fisherman's Landing (docs/fisherman-plan.md): one per world, on the lake nearest the World Spawn, or a broad river
 * where there is none. A framed cottage with its door to the water, a smoke shed, drying racks, a fire, a kitchen garden
 * and a jetty with a rowboat. Guarded like Eldrin's house (SpawnGround#guarded). Built with a new world, or by
 * /structure fisherman in an old one.
 *
 * <p>Drawn with the water to the south (+z): x runs along the shore, y 0 is where one stands on the ground (the water's
 * surface is the block at y -1), and the water begins at z {@link #SHORE}. {@link Site} turns it to face its water.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class FisherLanding {
    static final int SHORE = 7;
    /** How far out the jetty reaches at most, and the least open water it needs. */
    private static final int JETTY = 18, SHORTEST = SHORE + 5;
    private static final int NEAR = 1500, FAR = 3500;
    /** The ward: this far either way from a point {@link #MID} blocks out from the cottage. */
    private static final int WARD = 22, MID = 5;

    private static final class Data extends SavedData {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.optionalFieldOf("centre").forGetter((Data d) -> Optional.ofNullable(d.centre)),
                Direction.CODEC.optionalFieldOf("water", Direction.SOUTH).forGetter((Data d) -> d.water),
                Codec.INT.optionalFieldOf("jetty", JETTY).forGetter((Data d) -> d.jetty))
                .apply(i, (c, w, j) -> new Data(c.orElse(null), w, j)));
        private static final SavedDataType<Data> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "fisher_landing"),
                () -> new Data(null, Direction.SOUTH, JETTY), CODEC);

        @Nullable BlockPos centre;
        Direction water;
        /** Where the jetty's head ends, in the drawing's z. */
        int jetty;

        private Data(@Nullable BlockPos centre, Direction water, int jetty) {
            this.centre = centre;
            this.water = water;
            this.jetty = jetty;
        }
    }

    private static Data data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(Data.TYPE);
    }

    /** Game tests: as if it had never been recorded. */
    static void forget(ServerLevel level) {
        data(level).centre = null;
    }

    /** The middle of the cottage at floor height, or null in a world without it. */
    public static @Nullable BlockPos centre(ServerLevel level) {
        return data(level).centre;
    }

    /** The block at drawing coordinates x, y, z (x along the shore, z towards the water; y 0 is the ground floor), or null without a landing. */
    public static @Nullable BlockPos at(ServerLevel level, int x, int y, int z) {
        Data d = data(level);
        return d.centre == null ? null : at(d.centre, d.water, x, y, z);
    }

    private static BlockPos at(BlockPos c, Direction water, int x, int y, int z) {
        return c.offset(new BlockPos(x, y, z).rotate(turn(water)));
    }

    private static Rotation turn(Direction water) {
        return switch (water) {
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    /** Drawing z of the jetty's head (its far row). */
    public static int jettyEnd(ServerLevel level) {
        return data(level).jetty;
    }

    /** The cottage's floor: the room its family sleeps in. */
    public static @Nullable AABB interior(ServerLevel level) {
        Data d = data(level);
        if (d.centre == null) return null;
        BlockPos a = at(d.centre, d.water, -8, 0, -5), b = at(d.centre, d.water, 0, 0, -1);
        return new AABB(Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()) + 1, a.getY() + 3, Math.max(a.getZ(), b.getZ()) + 1);
    }

    /** Tests: night (true) or day (false) whatever the clock says; null: the clock decides. */
    static @Nullable Boolean nightOverride;

    /** Night, or a storm: the family is indoors. */
    public static boolean night(ServerLevel level) {
        return nightOverride != null ? nightOverride : !level.isBrightOutside() || level.isThundering();
    }

    /** The cottage's door is bolted: it is night and someone of the family is inside. Players cannot open it. */
    public static boolean locked(ServerLevel level) {
        return data(level).centre != null && locked.contains(level.dimension()) && night(level);
    }

    private static final java.util.Set<net.minecraft.resources.ResourceKey<Level>> locked = new java.util.HashSet<>();

    private static AABB ward(Data d) {
        BlockPos m = d.centre.relative(d.water, MID);
        return new AABB(m.getX() - WARD, -64, m.getZ() - WARD, m.getX() + WARD + 1, 330, m.getZ() + WARD + 1);
    }

    static boolean warded(LevelAccessor level, Vec3 at) {
        if (!(level instanceof ServerLevel sl) || sl.dimension() != Level.OVERWORLD) return false;
        Data d = data(sl);
        return d.centre != null && ward(d).contains(at);
    }

    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 4 != 2) return;
        Data d = data(level);
        if (d.centre == null || !level.isLoaded(d.centre)) return;
        AABB ward = ward(d);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, ward, m -> m.isAlive() && SpawnGround.hostile(m))) EldrinHouse.repel(level, ward, mob);
        nightWatch(level, d);
    }

    /** Where to stand at drawing x, z: the floor indoors, else the top of whatever is there (jetty, grass). */
    public static BlockPos spot(ServerLevel level, int x, int z, boolean inside) {
        BlockPos p = at(level, x, 0, z);
        return inside ? p : level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
    }

    /** Who has been asked to leave, and the game time they were asked. */
    private static final java.util.Map<java.util.UUID, Long> asked = new java.util.HashMap<>();
    public static final int PATIENCE = 300;

    private static void nightWatch(ServerLevel level, Data d) {
        AABB in = interior(level);
        boolean home = in != null && !level.getEntitiesOfClass(FisherFolk.class, in, Mob::isAlive).isEmpty();
        boolean bolt = home && night(level);
        if (bolt) locked.add(level.dimension()); else locked.remove(level.dimension());
        long now = level.getGameTime();
        for (ServerPlayer p : level.players()) {
            if (!bolt || p.isSpectator() || !in.contains(p.position())) {
                asked.remove(p.getUUID());
                continue;
            }
            Long since = asked.putIfAbsent(p.getUUID(), now);
            if (since == null) say(p, "message.mechanical.fisher.leave");
            else if (now - since >= PATIENCE) {
                asked.remove(p.getUUID());
                eject(level, p);
            }
        }
    }

    /** Out the door, and the family will not speak to them for days. */
    static void eject(ServerLevel level, ServerPlayer p) {
        BlockPos out = spot(level, -4, 3, false);
        p.teleportTo(level, out.getX() + 0.5, out.getY(), out.getZ() + 0.5, java.util.Set.of(), p.getYRot(), p.getXRot(), true);
        com.mechanical.people.FisherQuests.anger(level, p);
        say(p, "message.mechanical.fisher.thrown");
    }

    /** The fisherman's words, in writing and aloud (scripts/gen_voices.py). */
    private static void say(ServerPlayer p, String key) {
        p.sendSystemMessage(Component.translatable(key));
        p.level().playSound(null, p.blockPosition(), net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
                Identifier.fromNamespaceAndPath(Mechanical.MODID, "voice.fisher_man." + key)), net.minecraft.sounds.SoundSource.NEUTRAL, 1.0F, 1.0F);
    }

    @SubscribeEvent
    static void door(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || event.getEntity().isCreative()
                || !locked(level)) return;
        BlockPos lower = at(level, -4, 0, 0), pos = event.getPos();
        if (!pos.equals(lower) && !pos.equals(lower.above())) return;
        event.setCanceled(true);
        if (event.getEntity() instanceof ServerPlayer p) p.sendSystemMessage(Component.translatable("message.mechanical.fisher.locked"), true);
    }

    /** Villagers and townsfolk, now and then, mention the family: a direction and a rough distance, no marker. */
    @SubscribeEvent
    static void rumour(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer p)
                || !(event.getTarget() instanceof net.minecraft.world.entity.npc.villager.Villager v) || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND
                || level.dimension() != Level.OVERWORLD || v.getRandom().nextInt(6) != 0) return;
        BlockPos c = data(level).centre;
        if (c == null || c.distSqr(v.blockPosition()) > 1200.0 * 1200.0) return;
        double dx = c.getX() - v.getX(), dz = c.getZ() - v.getZ();
        Direction way = Direction.getApproximateNearest(dx, 0, dz);
        int far = (int) Math.hypot(dx, dz) / 100 * 100;
        p.sendSystemMessage(Component.translatable("message.mechanical.fisher.rumour." + way.getName(), Math.max(100, far)));
    }

    /** One of each kind lives here: any missing is made (at their beds) once the place is loaded. */
    static void ensureFamily(ServerLevel level, Data d) {
        if (d.centre == null || !level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.pack(d.centre))) return;
        AABB ward = ward(d);
        List<FisherFolk> here = level.getEntitiesOfClass(FisherFolk.class, ward, Mob::isAlive);
        int[][] bed = {{-2, -3}, {-4, -2}, {-5, -3}};
        for (int kind = FisherFolk.FISHERMAN; kind <= FisherFolk.CHILD; kind++) {
            final int k = kind;
            if (here.stream().anyMatch(f -> f.kind() == k)) continue;
            FisherFolk f = FisherFolk.TYPE.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
            if (f == null) continue;
            BlockPos p = at(d.centre, d.water, bed[kind][0], 0, bed[kind][1]);
            f.setKind(kind);
            f.setPos(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
            level.addFreshEntity(f);
        }
    }

    @SubscribeEvent
    static void tend(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 60 != 17 || player.level().dimension() != Level.OVERWORLD) return;
        ServerLevel level = (ServerLevel) player.level();
        Data d = data(level);
        if (d.centre != null && d.centre.distSqr(player.blockPosition()) < 64 * 64) ensureFamily(level, d);
    }

    // ------------------------------------------------------------------ where

    /** A shore to build on: the cottage's column, the water's surface block and the way to the water. */
    record Shore(int x, int z, int surface, Direction water) {}

    /**
     * The nearest lake to {@code from} with a shore to build on, else the nearest broad river, first within {@link #NEAR}
     * and then within {@link #FAR}. The world's water is known from the seed, so only the shores tried are generated.
     */
    public static @Nullable BlockPos establishNear(ServerLevel level, BlockPos from) {
        RegionEngine engine = RegionEngine.of(RegionCheck.engineSeed(level.getSeed()));
        BlockPos eldrin = EldrinHouse.centre(level);
        for (int radius : new int[] {NEAR, FAR})
            for (boolean lakes : new boolean[] {true, false}) {
                int tried = 0;
                for (int[] w : engine.waters(from.getX(), from.getZ(), radius, lakes, 12)) {
                    Shore s = shore(engine, w);
                    if (s == null || near(s, from, 100) || eldrin != null && near(s, eldrin, 80)) continue;
                    if (fits(level, s)) {
                        Mechanical.LOGGER.info("Fisherman's Landing: on a {} {} blocks from spawn", lakes ? "lake" : "river",
                                (int) Math.hypot(s.x - from.getX(), s.z - from.getZ()));
                        return establish(level, s);
                    }
                    if (++tried == 12) break; // each try generates chunks
                }
            }
        Mechanical.LOGGER.warn("No shore for the Fisherman's Landing within {} blocks", FAR);
        return null;
    }

    private static boolean near(Shore s, BlockPos p, int within) {
        return Math.hypot(s.x - p.getX(), s.z - p.getZ()) < within;
    }

    /** The flattest shore of the water at {x, z, level}, judged from the engine alone. */
    private static @Nullable Shore shore(RegionEngine engine, int[] w) {
        int[] water = new int[2];
        Shore best = null;
        float bestScore = 1000;
        for (Direction to : Direction.Plane.HORIZONTAL) {
            Direction along = to.getClockWise();
            for (int side : new int[] {0, -12, 12}) {
                int x = w[0] + along.getStepX() * side, z = w[1] + along.getStepZ() * side;
                if (!engine.water(x, z, water)) continue;
                int surface = water[0], out = 0;
                while (out < 80 && engine.water(x, z, water)) { // walk back to the bank
                    x -= to.getStepX();
                    z -= to.getStepZ();
                    out++;
                }
                if (out == 80) continue;
                x -= to.getStepX() * (SHORE - 1);
                z -= to.getStepZ() * (SHORE - 1);
                float score = 0;
                for (int u = -10; u <= 10; u += 5)
                    for (int v = -8; v <= 2; v += 5) {
                        float h = engine.get(RegionEngine.Field.HEIGHT, x + along.getStepX() * u + to.getStepX() * v, z + along.getStepZ() * u + to.getStepZ() * v);
                        score += Math.abs(h - surface - 0.5F);
                        if (h < surface - 1 || h > surface + 6) score += 1000;
                    }
                for (int v = SHORE + 1; v <= SHORTEST; v += 2)
                    if (!engine.water(x + to.getStepX() * v, z + to.getStepZ() * v, water)) score += 1000;
                if (score < bestScore) {
                    bestScore = score;
                    best = new Shore(x, z, surface, to);
                }
            }
        }
        return best;
    }

    /** Whether the generated world agrees: dry ground for the buildings, water for the jetty, nobody's blocks there. */
    private static boolean fits(ServerLevel level, Shore s) {
        Site site = new Site(level, new BlockPos(s.x, s.surface + 1, s.z), s.water, null);
        int dry = 0, of = 0;
        for (int u = -10; u <= 10; u += 5)
            for (int v = -8; v <= 2; v += 5) {
                BlockPos p = site.at(u, 0, v);
                BlockPos g = Waystones.ground(level, p.getX(), p.getZ());
                of++;
                if (level.getFluidState(g.below()).isEmpty() && g.getY() >= s.surface && g.getY() <= s.surface + 7) dry++;
            }
        for (int v = SHORE + 2; v <= SHORTEST; v++)
            if (!site.wet(0, v)) return false;
        return dry >= of - 1 && EldrinHouse.untouched(level, site.at(0, 0, MID), s.surface, s.surface);
    }

    /** Builds it on that shore and records it. */
    static BlockPos establish(ServerLevel level, Shore s) {
        BlockPos c = new BlockPos(s.x, s.surface + 1, s.z);
        int end = build(new Site(level, c, s.water, RandomSource.create(BlockPos.asLong(s.x, 0, s.z) ^ 0x46495348L)));
        Data d = data(level);
        d.centre = c;
        d.water = s.water;
        d.jetty = end;
        d.setDirty();
        level.getEntitiesOfClass(FisherFolk.class, ward(d), e -> true).forEach(FisherFolk::discard);
        ensureFamily(level, d);
        return c;
    }

    /** For /structure fisherman x z: the water closest to the spot in the four ways, or null if there is none to be seen. */
    private static @Nullable Shore shoreAt(ServerLevel level, int x, int z) {
        for (int v = 1; v <= 24; v++)
            for (Direction to : Direction.Plane.HORIZONTAL) {
                int wx = x + to.getStepX() * v, wz = z + to.getStepZ() * v;
                BlockPos top = Waystones.ground(level, wx, wz).below();
                if (level.getFluidState(top).isEmpty()) continue;
                return new Shore(wx - to.getStepX() * SHORE, wz - to.getStepZ() * SHORE, top.getY(), to);
            }
        return null;
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("fisherman")
                .executes(ctx -> run(ctx.getSource(), null, false))
                .then(Commands.literal("update").executes(ctx -> run(ctx.getSource(), null, true)))
                .then(Commands.argument("x", IntegerArgumentType.integer(-29999000, 29999000))
                        .then(Commands.argument("z", IntegerArgumentType.integer(-29999000, 29999000))
                                .executes(ctx -> run(ctx.getSource(), new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), 0, IntegerArgumentType.getInteger(ctx, "z")), false))));
    }

    private static int run(CommandSourceStack source, @Nullable BlockPos at, boolean update) {
        ServerLevel level = source.getLevel();
        if (level.dimension() != Level.OVERWORLD) {
            source.sendFailure(Component.literal("The Fisherman's Landing can only stand in the overworld"));
            return 0;
        }
        Data d = data(level);
        BlockPos c;
        if (update) {
            c = d.centre == null ? null : establish(level, new Shore(d.centre.getX(), d.centre.getZ(), d.centre.getY() - 1, d.water));
        } else if (at != null) {
            Shore s = shoreAt(level, at.getX(), at.getZ());
            c = s == null ? null : establish(level, s);
        } else if (d.centre != null) {
            source.sendFailure(Component.literal("The Fisherman's Landing already stands at " + d.centre.toShortString() + " (/structure fisherman update rebuilds it)"));
            return 0;
        } else {
            BlockPos monument = SpawnMonument.centre(level);
            c = establishNear(level, monument != null ? monument : level.getRespawnData().pos());
        }
        if (c == null) {
            source.sendFailure(Component.literal("No shore for the Fisherman's Landing: stand by water and give x z"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Built the Fisherman's Landing at " + c.toShortString()), true);
        return 1;
    }

    // ------------------------------------------------------------------ building

    /** One build, drawn with the water to the south and turned to face it. */
    private record Site(ServerLevel level, BlockPos c, Direction water, @Nullable RandomSource r) {
        Rotation turn() {
            return FisherLanding.turn(water);
        }

        BlockPos at(int x, int y, int z) {
            return c.offset(new BlockPos(x, y, z).rotate(turn()));
        }

        BlockState get(int x, int y, int z) {
            return level.getBlockState(at(x, y, z));
        }

        boolean wet(int x, int z) {
            return !get(x, -1, z).getFluidState().isEmpty() || get(x, -1, z).is(BlockTags.ICE);
        }

        void set(int x, int y, int z, BlockState s) {
            level.setBlock(at(x, y, z), s.rotate(turn()), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }

        void set(int x, int y, int z, Block b) {
            set(x, y, z, b.defaultBlockState());
        }

        void furniture(int x, int y, int z, String name, Direction facing, int part) {
            set(x, y, z, CapitalFurniture.of(name, facing, part));
        }

        BlockState stone() {
            int n = r.nextInt(10);
            return (n < 3 ? Blocks.MOSSY_COBBLESTONE : n < 4 ? Blocks.ANDESITE : Blocks.COBBLESTONE).defaultBlockState();
        }

        void window(int x, int y, int z, Direction out) {
            BlockState w = CapitalBlocks.CASEMENT_CLEAR.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, out);
            set(x, y, z, w.setValue(CapitalBlocks.CasementBlock.HALF, DoubleBlockHalf.LOWER));
            set(x, y + 1, z, w.setValue(CapitalBlocks.CasementBlock.HALF, DoubleBlockHalf.UPPER));
        }

        void door(int x, int z) {
            BlockState d = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
            set(x, 0, z, d.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
            set(x, 1, z, d.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        }

        BlockState stairs(Block b, Direction facing) {
            return b.defaultBlockState().setValue(StairBlock.FACING, facing);
        }

        BlockState log(Block b, Direction.Axis axis) {
            return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
        }

        BlockState lantern(boolean hanging) {
            return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, hanging);
        }
    }

    private static int build(Site s) {
        ground(s);
        cottage(s);
        inside(s);
        shed(s);
        yard(s);
        int end = jetty(s);
        settle(s);
        return end;
    }

    /** Trees gone and the bank laid level just above the water, sloping off behind; the water is left as it was. */
    private static void ground(Site s) {
        for (int x = -17; x <= 15; x++)
            for (int z = -13; z <= JETTY + 2; z++) {
                int out = Math.max(Math.max(-15 - x, x - 12), -10 - z);
                for (int y = 24; y >= 0; y--) {
                    BlockState state = s.get(x, y, z);
                    if (!state.isAir() && (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || y >= Math.max(0, out) && state.getFluidState().isEmpty()))
                        s.set(x, y, z, Blocks.AIR);
                }
                if (out > 0 || z > SHORE) continue;
                // a ragged waterline: shingle at the edge, grass behind
                int edge = SHORE - Math.floorMod(x * 7 + 3, 5) / 3;
                if (z >= edge && s.wet(x, z)) continue;
                s.set(x, -1, z, z >= edge - 1 ? (s.r.nextInt(3) == 0 ? Blocks.GRAVEL : Blocks.SAND) : Blocks.GRASS_BLOCK);
                for (int y = -2; y > -9; y--) {
                    BlockState below = s.get(x, y, z);
                    if (below.isSolid() && below.getFluidState().isEmpty()) break;
                    s.set(x, y, z, Blocks.DIRT);
                }
            }
    }

    /** x -9..1, z -6..0: a stone footing, framed walls, the door and windows to the water, a steep tile roof, a chimney west. */
    private static void cottage(Site s) {
        for (int x = -9; x <= 1; x++)
            for (int z = -6; z <= 0; z++) {
                boolean xEnd = x == -9 || x == 1, zEnd = z == -6 || z == 0;
                s.set(x, -1, z, xEnd || zEnd ? s.stone() : Blocks.SPRUCE_PLANKS.defaultBlockState());
                if (!xEnd && !zEnd) {
                    s.set(x, 3, z, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
                    continue;
                }
                boolean post = xEnd && zEnd || zEnd && (x == -8 || x == 0) || xEnd && z == -3;
                s.set(x, 0, z, post ? s.log(CapitalBlocks.BEAM.get(), Direction.Axis.Y) : s.stone());
                for (int y = 1; y <= 2; y++)
                    s.set(x, y, z, post ? s.log(CapitalBlocks.BEAM.get(), Direction.Axis.Y)
                            : CapitalBlocks.TIMBER_FRAME.get().defaultBlockState()
                                    .setValue(CapitalBlocks.TimberFrameBlock.AXIS, zEnd ? Direction.Axis.X : Direction.Axis.Z)
                                    .setValue(CapitalBlocks.TimberFrameBlock.U, Math.floorMod(zEnd ? x + 9 : z + 6, 4))
                                    .setValue(CapitalBlocks.TimberFrameBlock.V, 2 - y));
                s.set(x, 3, z, s.log(CapitalBlocks.BEAM.get(), zEnd ? Direction.Axis.X : Direction.Axis.Z));
            }
        s.door(-4, 0);
        for (int x : new int[] {-6, -2}) {
            s.window(x, 1, 0, Direction.SOUTH);
            for (int side : new int[] {-1, 1})
                for (int y = 1; y <= 2; y++)
                    s.set(x + side, y, 1, Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, Direction.SOUTH).setValue(TrapDoorBlock.OPEN, true));
        }
        s.window(1, 1, -2, Direction.EAST);
        s.window(-5, 1, -6, Direction.NORTH);
        // roof, ridge east to west
        for (int i = 0; i <= 3; i++)
            for (int x = -10; x <= 2; x++) {
                s.set(x, 3 + i, 1 - i, s.stairs(CapitalBlocks.UMBER_TILES.stairs().get(), Direction.NORTH));
                s.set(x, 3 + i, -7 + i, s.stairs(CapitalBlocks.UMBER_TILES.stairs().get(), Direction.SOUTH));
            }
        for (int x = -10; x <= 2; x++) {
            s.set(x, 6, -3, CapitalBlocks.UMBER_TILES.full().get());
            s.set(x, 7, -3, CapitalBlocks.UMBER_TILES.slab().get());
        }
        for (int x : new int[] {-9, 1})
            for (int i = 1; i <= 2; i++)
                for (int z = -6 + i; z <= -i; z++) s.set(x, 3 + i, z, Blocks.SPRUCE_PLANKS);
        s.window(1, 4, -3, Direction.EAST);
        // a dormer over the door breaks up the long roof
        for (int y = 4; y <= 5; y++)
            for (int x : new int[] {-5, -3}) s.set(x, y, 0, s.log(CapitalBlocks.BEAM.get(), Direction.Axis.Y));
        s.window(-4, 4, 0, Direction.SOUTH);
        s.set(-4, 4, -1, Blocks.AIR);
        s.set(-4, 5, -1, Blocks.AIR);
        for (int z = -2; z <= 1; z++) {
            s.set(-5, 6, z, s.stairs(CapitalBlocks.UMBER_TILES.stairs().get(), Direction.EAST));
            s.set(-4, 6, z, CapitalBlocks.UMBER_TILES.full().get());
            s.set(-3, 6, z, s.stairs(CapitalBlocks.UMBER_TILES.stairs().get(), Direction.WEST));
        }
        // the chimney up the west gable
        for (int z = -4; z <= -2; z++)
            for (int y = -1; y <= 2; y++) s.set(-10, y, z, s.stone());
        for (int y = 3; y <= 8; y++) s.set(-10, y, -3, s.stone());
        s.set(-10, 9, -3, CapitalBlocks.CHIMNEY_POT.get());
        // a porch step and a lantern by the door
        for (int x = -5; x <= -3; x++) s.set(x, -1, 1, Blocks.SPRUCE_PLANKS);
        s.set(-4, 2, 1, s.lantern(true));
    }

    private static void inside(Site s) {
        // the hearth, west
        for (int part = 0; part < 2; part++) s.furniture(-8, 0, -4 + part, "fireplace", Direction.EAST, part);
        s.furniture(-8, 0, -2, "cooking_pot", Direction.EAST, 0);
        s.furniture(-8, 0, -1, "street_woodpile", Direction.EAST, 0);
        // the north wall: the parents' bed, the child's cot, the larder
        for (int z = -5; z <= -4; z++) {
            s.furniture(0, 0, z, "bed", Direction.WEST, 0);
            s.furniture(-1, 0, z, "bed", Direction.WEST, 1);
        }
        s.furniture(-3, 0, -5, "cot", Direction.SOUTH, 0);
        s.furniture(-3, 0, -4, "cot", Direction.SOUTH, 1);
        s.furniture(-6, 0, -5, "larder", Direction.SOUTH, 0);
        s.furniture(-7, 0, -5, "sacks", Direction.SOUTH, 0);
        s.furniture(-5, 2, -5, "hanging_food", Direction.SOUTH, 0);
        // the table under the east window
        s.furniture(-1, 0, -1, "table", Direction.NORTH, 0);
        s.furniture(0, 0, -1, "stool", Direction.WEST, 0);
        s.furniture(-2, 0, -1, "stool", Direction.EAST, 0);
        s.furniture(-1, 0, -2, "stool", Direction.SOUTH, 0);
        s.furniture(-7, 0, -1, "crate", Direction.NORTH, 0);
        s.set(-4, 2, -3, s.lantern(true));
    }

    /** x 6..10, z -7..-3: a plank smoke shed with the fish hung inside. */
    private static void shed(Site s) {
        for (int x = 6; x <= 10; x++)
            for (int z = -7; z <= -3; z++) {
                boolean xEnd = x == 6 || x == 10, zEnd = z == -7 || z == -3;
                s.set(x, -1, z, s.stone());
                if (!xEnd && !zEnd) continue;
                for (int y = 0; y <= 2; y++)
                    s.set(x, y, z, xEnd && zEnd ? s.log(Blocks.SPRUCE_LOG, Direction.Axis.Y) : Blocks.SPRUCE_PLANKS.defaultBlockState());
            }
        s.door(8, -3);
        for (int z = -8; z <= -2; z++) {
            for (int i = 0; i <= 2; i++) {
                s.set(5 + i, 3 + i, z, s.stairs(Blocks.DARK_OAK_STAIRS, Direction.EAST));
                s.set(11 - i, 3 + i, z, s.stairs(Blocks.DARK_OAK_STAIRS, Direction.WEST));
            }
            s.set(8, 5, z, Blocks.DARK_OAK_PLANKS);
        }
        for (int z : new int[] {-7, -3}) {
            for (int x = 7; x <= 9; x++) s.set(x, 3, z, Blocks.SPRUCE_PLANKS);
            s.set(8, 4, z, Blocks.SPRUCE_PLANKS);
        }
        BlockState rack = Preserving.SMOKING_RACK.get().defaultBlockState().setValue(SmokingRackBlock.CONTENT, SmokingRackBlock.Content.SMOKED_FISH)
                .setValue(SmokingRackBlock.STRIPS, SmokingRackBlock.MAX);
        for (int x : new int[] {7, 9}) s.set(x, 1, -6, rack);
        s.set(8, 0, -5, Blocks.CAMPFIRE);
        s.furniture(7, 0, -4, "street_barrels", Direction.EAST, 0);
    }

    /** Drying racks, the fire with its log seats, a kitchen garden west and nets on their posts. */
    private static void yard(Site s) {
        // dried, not drying: they neither ripen nor rot
        BlockState rack = Mechanical.DRYING_RACK.get().defaultBlockState().setValue(DryingRackBlock.HIDE, DryingRackBlock.FISH + 1)
                .setValue(DryingRackBlock.HIDE2, DryingRackBlock.FISH + 1);
        for (int z : new int[] {0, 3})
            for (int x = 6; x <= 10; x += 2) s.set(x, 0, z, rack);
        s.set(2, 0, 4, Blocks.CAMPFIRE);
        s.set(0, 0, 4, s.log(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.Z));
        s.set(2, 0, 2, s.log(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.X));
        // the garden, watered by one block in its middle
        for (int x = -14; x <= -11; x++)
            for (int z = -2; z <= 3; z++) {
                if (z == 1 && x == -12) {
                    s.set(x, -1, z, Blocks.WATER);
                    continue;
                }
                s.set(x, -1, z, Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmlandBlock.MOISTURE, 7));
                s.set(x, 0, z, ((CropBlock) (x < -12 ? Blocks.CARROTS : Blocks.POTATOES)).getStateForAge(3 + s.r.nextInt(5)));
            }
        for (int x = -15; x <= -10; x++)
            for (int z : new int[] {-3, 4}) s.set(x, 0, z, Blocks.SPRUCE_FENCE);
        for (int z = -2; z <= 3; z++) s.set(-15, 0, z, Blocks.SPRUCE_FENCE);
        // shortcut: iron bars stand in for the nets, give them a block of their own with the family's art
        for (int x : new int[] {8, 12}) {
            s.set(x, 0, 6, Blocks.SPRUCE_FENCE);
            s.set(x, 1, 6, Blocks.SPRUCE_FENCE);
        }
        for (int x = 9; x <= 11; x++) s.set(x, 1, 6, Blocks.IRON_BARS);
        s.furniture(3, 0, -5, "crate", Direction.SOUTH, 0);
        s.furniture(3, 0, -4, "street_barrels", Direction.SOUTH, 0);
        for (int z = -7; z <= -5; z++) s.furniture(-11, 0, z, "street_woodpile", Direction.WEST, z + 7);
        for (int x = -10; x <= 12; x++)
            for (int z = -9; z <= 3; z++)
                if ((x < -9 || x > 2 || z > 1) && s.r.nextInt(14) == 0 && s.get(x, 0, z).isAir() && s.get(x, -1, z).is(Blocks.GRASS_BLOCK))
                    Decor.flower(s.level, s.r, s.at(x, 0, z));
        // lilies off to the sides of the jetty
        for (int x = -15; x <= 13; x++)
            for (int z = SHORE; z <= SHORE + 6; z++)
                if ((x < -10 || x > 4) && s.r.nextInt(7) == 0 && s.get(x, -1, z).is(Blocks.WATER) && s.get(x, 0, z).isAir()) s.set(x, 0, z, Blocks.LILY_PAD);
        // a trodden way from the door to the jetty
        for (int z = 2; z <= SHORE - 2; z++)
            for (int x = -5; x <= -3; x++)
                if (x == -4 || s.r.nextInt(3) == 0) s.set(x, -1, z, Blocks.DIRT_PATH);
    }

    /** Out from the door as far as the water allows, a head across its end, posts to the bed, a rowboat alongside. */
    private static int jetty(Site s) {
        int end = SHORE;
        while (end < JETTY && s.wet(-4, end + 1)) end++;
        BlockState deck = Blocks.SPRUCE_SLAB.defaultBlockState();
        for (int z = SHORE - 2; z <= end; z++)
            for (int x = -5; x <= -4; x++) s.set(x, 0, z, deck);
        for (int x = -8; x <= -1; x++)
            for (int z = end - 1; z <= end; z++) s.set(x, 0, z, deck);
        for (int z = SHORE + 2; z <= end - 3; z += 4)
            for (int x : new int[] {-6, -3}) post(s, x, z);
        for (int x : new int[] {-9, 0})
            for (int z = end - 1; z <= end; z++) post(s, x, z);
        s.set(0, 1, end, s.lantern(false));
        s.furniture(-8, 1, end - 1, "street_barrels", Direction.SOUTH, 0);
        // the rowboat, moored east of the jetty, where there is water for all of it
        int bow = end - 3;
        for (int z = bow - 4; z <= bow; z++)
            if (!s.wet(0, z) || !s.wet(2, z)) return end;
        for (int z = bow - 4; z <= bow; z++) {
            if (z == bow - 4 || z == bow) {
                s.set(1, 0, z, s.stairs(Blocks.DARK_OAK_STAIRS, z == bow ? Direction.NORTH : Direction.SOUTH));
                continue;
            }
            s.set(0, 0, z, s.stairs(Blocks.DARK_OAK_STAIRS, Direction.WEST));
            s.set(2, 0, z, s.stairs(Blocks.DARK_OAK_STAIRS, Direction.EAST));
            s.set(1, -1, z, Blocks.DARK_OAK_PLANKS);
            if (z == bow - 2) s.set(1, 0, z, Blocks.SPRUCE_PRESSURE_PLATE);
        }
        return end;
    }

    /** A mooring post: a log from the bed up to the deck's side. */
    private static void post(Site s, int x, int z) {
        for (int y = 0; y > -10; y--) {
            BlockState there = s.get(x, y, z);
            if (y < 0 && there.isSolid() && there.getFluidState().isEmpty()) break;
            s.set(x, y, z, s.log(Blocks.SPRUCE_LOG, Direction.Axis.Y));
        }
    }

    /** Fences, bars, stairs and racks were set without looking at their neighbours: let them join up now. */
    private static void settle(Site s) {
        for (BlockPos p : BlockPos.betweenClosed(s.at(-16, 0, -12), s.at(14, 10, JETTY + 1))) {
            BlockState state = s.level.getBlockState(p);
            if (!state.is(BlockTags.FENCES) && !state.is(BlockTags.STAIRS) && !state.is(Blocks.IRON_BARS) && !state.is(Mechanical.DRYING_RACK.get()))
                continue;
            BlockState joined = Block.updateFromNeighbourShapes(state, s.level, p);
            if (joined != state && !joined.isAir()) s.level.setBlock(p, joined, Block.UPDATE_CLIENTS);
        }
    }

    private FisherLanding() {}
}
