package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.people.WardCurse;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The Wardens' sites of The Warded Wood (docs/warded-wood-ruins-plan.md §4): the Wardens' Barracks (collapsed guard huts
 * a little inside the wall's towers, 2 to 4 a world), the Ward-Keeper's Lodge (the wall wardens' seat, 1 or 2) and the
 * Wardens' Graveyard (rows of cairns near Ashford or Highwatch, 1). Where they stand follows from the seed alone
 * ({@link #plan}): inside the wall, off the roads, Highwatch, Eldrin, Lindholt, Ashford and every other structure. A new
 * world builds them once when it has started (after SpawnMonument's places); old worlds use /structure. The builders:
 * {@link WardRuinsBuild}. Blocks' art: scripts/gen_ward_ruins.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class WardRuins {
    // ------------------------------------------------------------------ blocks

    /** One end of a wardens' cot, long rotted (HEAD: the end with the tall posts; FACING: where the head points). */
    public static final DeferredBlock<Frame> BED_FRAME = Mechanical.BLOCKS.registerBlock("rotted_bed_frame",
            p -> new Frame(p, Block.box(0, 0, 0, 16, 7, 16)), p -> p.mapColor(MapColor.WOOD).strength(1.0F).sound(SoundType.WOOD).noOcclusion());
    /** A spear rack; with SPEAR one rusted spearhead is left on it, which a player may take (once). */
    public static final DeferredBlock<Rack> WEAPON_RACK = Mechanical.BLOCKS.registerBlock("wardens_weapon_rack", Rack::new,
            p -> p.mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD).noOcclusion());
    /** The keepers' map table: using it copies the wall's whole ring onto a map ({@link #giveMap}). */
    public static final DeferredBlock<MapTable> MAP_TABLE = Mechanical.BLOCKS.registerBlock("broken_map_table", MapTable::new,
            p -> p.mapColor(MapColor.WOOD).strength(2.0F).sound(SoundType.WOOD).noOcclusion());
    /** A warden's grave cairn (TILT: a low, slumped one). Grave goods: no drop, and the Ward's Curse on whoever digs. */
    public static final DeferredBlock<GraveBlock> CAIRN = Mechanical.BLOCKS.registerBlock("wardens_cairn",
            p -> new GraveBlock(p, Block.box(0, 0, 0, 16, 16, 16)), p -> p.mapColor(MapColor.STONE).strength(1.5F, 6.0F).sound(SoundType.STONE)
                    .requiresCorrectToolForDrops().noLootTable().noOcclusion());
    /** The rusted kettle helm on a warden's cairn (TILT: tipped over). Grave goods, like the cairn. */
    public static final DeferredBlock<GraveBlock> HELM = Mechanical.BLOCKS.registerBlock("rusted_warden_helm",
            p -> new GraveBlock(p, Block.box(2, 0, 2, 14, 8, 14)), p -> p.mapColor(MapColor.TERRACOTTA_BROWN).strength(1.0F, 3.0F)
                    .sound(SoundType.CHAIN).noLootTable().noOcclusion().pushReaction(PushReaction.POPPED));

    public static void init() {}

    /** A horizontal block with a head and a foot end. */
    public static class Frame extends Block {
        public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
        public static final BooleanProperty HEAD = BooleanProperty.create("head");
        private final VoxelShape shape;

        public Frame(Properties p, VoxelShape shape) {
            super(p);
            this.shape = shape;
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(HEAD, true));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, HEAD);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shape;
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }
    }

    public static class Rack extends Block {
        public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
        public static final BooleanProperty SPEAR = BooleanProperty.create("spear");
        private static final VoxelShape SHAPE = Block.box(0, 0, 8, 16, 15, 15);

        public Rack(Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(SPEAR, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, SPEAR);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return turned(state.getValue(FACING));
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }

        private static VoxelShape turned(Direction d) {
            return switch (d) {
                case SOUTH -> Block.box(0, 0, 1, 16, 15, 8);
                case EAST -> Block.box(1, 0, 0, 8, 15, 16);
                case WEST -> Block.box(8, 0, 0, 15, 15, 16);
                default -> SHAPE;
            };
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!state.getValue(SPEAR)) return InteractionResult.PASS;
            if (player instanceof ServerPlayer sp) {
                level.setBlock(pos, state.setValue(SPEAR, false), Block.UPDATE_ALL);
                ItemStack head = new ItemStack(WardensFinds.BROKEN_SPEARHEAD.get());
                if (!sp.getInventory().add(head) && !head.isEmpty()) sp.drop(head, false, net.minecraft.util.Prediction.SERVER_ONLY);
                sp.sendOverlayMessage(Component.translatable("message.mechanical.weapon_rack.taken"));
                level.playSound(null, pos, SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 0.7F, 0.8F);
            }
            return InteractionResult.SUCCESS;
        }
    }

    public static class MapTable extends Block {
        public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
        private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 14, 16);

        public MapTable(Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player instanceof ServerPlayer sp) giveMap(sp);
            return InteractionResult.SUCCESS;
        }
    }

    /** A cairn stone or helm: whoever breaks one in survival is taken by the Ward's Curse, as if they had crossed the wall. */
    public static class GraveBlock extends Highwatch.Piece {
        public GraveBlock(Properties p, VoxelShape shape) {
            super(p, shape);
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }

        @Override
        public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
            if (player instanceof ServerPlayer sp && !sp.isCreative() && !sp.isSpectator()) disturbed(sp);
            return super.playerWillDestroy(level, pos, state, player);
        }
    }

    /** The dead of the watch take a grave robber: the curse's own fade and waking at the nearest gate (WardCurse.curse). */
    static void disturbed(ServerPlayer player) {
        player.sendSystemMessage(Component.translatable("message.mechanical.wardens_cairn.disturbed"));
        player.level().playSound(null, player.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1.0F, 0.5F);
        FirePit.award(player, "stone_age/let_the_dead_lie");
        WardCurse.curse(player);
    }

    // ------------------------------------------------------------------ the kinds and the plan

    public enum Kind implements StringRepresentable {
        BARRACKS("wardens_barracks", 15, "stone_age/cold_hearths"),
        LODGE("ward_keepers_lodge", 18, "stone_age/the_keepers_seat"),
        GRAVEYARD("wardens_graveyard", 14, "stone_age/where_the_wardens_lie");

        static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);
        public final String id, advancement;
        /** How far the ruin and its rubble reach from its middle. */
        public final int r;

        Kind(String id, int r, String advancement) {
            this.id = id;
            this.r = r;
            this.advancement = advancement;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    /** A planned ruin: its middle, the way its front (door, gate) faces, its own seed. */
    public record Site(Kind kind, int x, int z, Direction front, long seed) {}

    /** Barracks this far in from a tower's foot (min, spread); and the plan's other distances. */
    static final int BARRACKS_IN = 30, BARRACKS_SPREAD = 14, BARRACKS_APART = 450, LODGE_APART = 600;
    /** How far a ruin keeps from Highwatch's middle, Eldrin's house, Lindholt's middle and Ashford's town wall (plus its own reach). */
    static final int OFF_SPAWN = 100, OFF_ELDRIN = 60, OFF_LINDHOLT = 90, OFF_ASHFORD = AshfordTown.PORT_R + 14;

    private static final Map<Long, List<Site>> PLANS = new ConcurrentHashMap<>();

    /** Every Wardens' site of the world, from the seed alone; empty without a wall. */
    static List<Site> plan(RoadNetwork net) {
        WardLine line = WardLine.of(net);
        WardAnchors.Anchors an = line == null ? null : net.anchors().orElse(null);
        if (an == null) return List.of();
        long seed = net.world.state().getLevelSeed();
        return PLANS.computeIfAbsent(seed, k -> {
            if (PLANS.size() > 8) PLANS.clear();
            List<Site> out = new ArrayList<>();
            List<int[]> land = WardLandRuins.footprints(net); // planned first (WardLandRuins.KEEP)
            barracks(net, line, an, seed, land, out);
            lodges(net, line, an, seed, land, out);
            graveyard(net, line, an, seed, land, out);
            return List.copyOf(out);
        });
    }

    /** The land sites and these, as {x, z, reach}, for the roadside planner after this one. */
    static List<int[]> footprints(RoadNetwork net) {
        List<int[]> f = new ArrayList<>(WardLandRuins.footprints(net));
        for (Site s : plan(net)) f.add(new int[] {s.x, s.z, s.kind.r});
        return f;
    }

    /** One near every few watch towers (2-4): 30-44 blocks in from the tower's foot, a little to either side. */
    private static void barracks(RoadNetwork net, WardLine line, WardAnchors.Anchors an, long seed, List<int[]> land, List<Site> out) {
        double[] towers = line.towers();
        int want = Math.clamp(Math.round(towers.length / 7.0), 2, 4);
        Integer[] order = new Integer[towers.length];
        for (int i = 0; i < order.length; i++) order[i] = i;
        Arrays.sort(order, Comparator.comparingLong(i -> Trails.mix(seed ^ 0xBA22AC5L ^ i * 0x9E3779B97F4A7C15L)));
        int found = 0;
        for (int i : order) {
            if (found >= want) break;
            double[] p = line.point(towers[i]);
            double l = Math.hypot(p[0], p[1]), ix = -p[0] / l, iz = -p[1] / l;
            for (int k = 0; k < 10; k++) {
                long h = Trails.mix(seed ^ 0xBA22AC5L ^ (i * 64L + k) * 0xBF58476D1CE4E5B9L);
                double in = BARRACKS_IN + (h >>> 11) % BARRACKS_SPREAD, side = (int) ((h >>> 24) % 25) - 12;
                int x = (int) Math.round(p[0] + ix * in - iz * side), z = (int) Math.round(p[1] + iz * in + ix * side);
                if (out.stream().anyMatch(s -> s.kind == Kind.BARRACKS && Math.hypot(s.x - x, s.z - z) < BARRACKS_APART)) break;
                if (!fits(net, line, an, x, z, Kind.BARRACKS.r, out, land)) continue;
                out.add(new Site(Kind.BARRACKS, x, z, facing(x, z, an.spawn().getX(), an.spawn().getZ()), h));
                found++;
                break;
            }
        }
    }

    /** One lodge, two on a long ring, about halfway between the middle and the wall, the second across from the first. */
    private static void lodges(RoadNetwork net, WardLine line, WardAnchors.Anchors an, long seed, List<int[]> land, List<Site> out) {
        int want = line.length() > 7000 ? 2 : 1;
        long h = Trails.mix(seed ^ 0x10D6EL);
        double a0 = (h >>> 11) % 3600 / 3600.0 * 2 * Math.PI;
        for (int n = 0; n < want; n++)
            search:
            for (int k = 0; k < 36; k++) {
                double a = a0 + n * Math.PI + (k % 2 == 0 ? 1 : -1) * ((k + 1) / 2) * Math.toRadians(10);
                double c = Math.cos(a), s = Math.sin(a), wall = line.radiusAt(c, s);
                for (double f : new double[] {0.55, 0.45, 0.65, 0.72}) {
                    int x = (int) Math.round(c * wall * f), z = (int) Math.round(s * wall * f);
                    if (out.stream().anyMatch(o -> o.kind == Kind.LODGE && Math.hypot(o.x - x, o.z - z) < LODGE_APART)) continue;
                    if (!fits(net, line, an, x, z, Kind.LODGE.r, out, land)) continue;
                    out.add(new Site(Kind.LODGE, x, z, facing(x, z, an.spawn().getX(), an.spawn().getZ()), Trails.mix(h + n * 31L + k)));
                    break search;
                }
            }
    }

    /** One graveyard, by Ashford's broken wall or in the wood round Highwatch (the seed picks; the other if the first has no room). */
    private static void graveyard(RoadNetwork net, WardLine line, WardAnchors.Anchors an, long seed, List<int[]> land, List<Site> out) {
        long h = Trails.mix(seed ^ 0x6EA7E0L);
        List<BlockPos> by = new ArrayList<>();
        if (an.ashford() != null) by.add(an.ashford());
        by.add((h & 1) == 0 ? by.size() : 0, an.spawn());
        for (BlockPos a : by) {
            boolean ashford = a == an.ashford();
            int near = ashford ? OFF_ASHFORD + Kind.GRAVEYARD.r + 4 : OFF_SPAWN + Kind.GRAVEYARD.r + 2;
            double a0 = (h >>> 13) % 360 * Math.PI / 180;
            for (int d = near; d <= near + 50; d += 12)
                for (int k = 0; k < 24; k++) {
                    double ang = a0 + k * Math.PI / 12;
                    int x = a.getX() + (int) Math.round(Math.cos(ang) * d), z = a.getZ() + (int) Math.round(Math.sin(ang) * d);
                    if (!fits(net, line, an, x, z, Kind.GRAVEYARD.r, out, land)) continue;
                    out.add(new Site(Kind.GRAVEYARD, x, z, facing(x, z, a.getX(), a.getZ()), Trails.mix(h + k + d)));
                    return;
                }
        }
    }

    /** The front faces the way from x,z towards tx,tz. */
    static Direction facing(int x, int z, int tx, int tz) {
        return Direction.getApproximateNearest(tx - x, 0, tz - z);
    }

    /**
     * Room for a ruin of reach r at x,z: inside the wall (off its verge), clear of the named places, the other ruins and
     * every connected structure (Tribe Villages and such), on dry ground even within 3, and no road within its reach.
     */
    static boolean fits(RoadNetwork net, WardLine line, WardAnchors.Anchors an, int x, int z, int r, List<Site> taken, List<int[]> land) {
        if (line.distance(x, z) > -(r + 12)) return false;
        if (Math.hypot(x - an.spawn().getX(), z - an.spawn().getZ()) < OFF_SPAWN + r) return false;
        if (an.eldrin() != null && Math.hypot(x - an.eldrin().getX(), z - an.eldrin().getZ()) < OFF_ELDRIN + r) return false;
        if (an.lindholt() != null && Math.hypot(x - an.lindholt().getX(), z - an.lindholt().getZ()) < OFF_LINDHOLT + r) return false;
        if (an.ashford() != null && Math.hypot(x - an.ashford().getX(), z - an.ashford().getZ()) < OFF_ASHFORD + r) return false;
        for (Site s : taken) if (Math.hypot(x - s.x, z - s.z) < s.kind.r + r + 40) return false;
        if (!WardLandRuins.apart(land, x, z, r)) return false;
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int u = -r; u <= r; u += 5)
            for (int v = -r; v <= r; v += 5) {
                int g = WardAnchors.dry(net, x + u, z + v);
                if (g == Integer.MIN_VALUE) return false;
                lo = Math.min(lo, g);
                hi = Math.max(hi, g);
            }
        if (hi - lo > 3) return false;
        if (!WardAnchors.clear(net, x, z, r + 20)) return false;
        Trails.Cover road = Trails.cover(net, new BoundingBox(x - r - 6, -64, z - r - 6, x + r + 6, 320, z + r + 6), 3.0);
        for (int u = -r - 2; u <= r + 2; u += 2)
            for (int v = -r - 2; v <= r + 2; v += 2)
                if (road.at(x + u, z + v)) return false;
        return true;
    }

    // ------------------------------------------------------------------ the record

    /** Built ruins, for the advancements; whether a new world still owes them; the keepers' map. */
    static final class Data extends SavedData {
        record Built(Kind kind, BlockPos pos) {
            static final Codec<Built> CODEC = RecordCodecBuilder.create(i -> i.group(Kind.CODEC.fieldOf("kind").forGetter(Built::kind),
                    BlockPos.CODEC.fieldOf("pos").forGetter(Built::pos)).apply(i, Built::new));
        }

        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("pending", false).forGetter(d -> d.pending),
                Codec.INT.optionalFieldOf("map").forGetter(d -> Optional.ofNullable(d.map)),
                Built.CODEC.listOf().optionalFieldOf("built", List.of()).forGetter(d -> d.built))
                .apply(i, (p, m, b) -> new Data(p, m.orElse(null), b)));
        private static final SavedDataType<Data> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "ward_ruins"),
                () -> new Data(false, null, List.of()), CODEC);

        boolean pending;
        @Nullable Integer map;
        final List<Built> built;

        private Data(boolean pending, @Nullable Integer map, List<Built> built) {
            this.pending = pending;
            this.map = map;
            this.built = new ArrayList<>(built);
        }
    }

    static Data data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(Data.TYPE);
    }

    /** Builds one ruin and records it. */
    public static WardRuinsBuild.Built build(ServerLevel level, Site s) {
        WardRuinsBuild.Built b = WardRuinsBuild.build(level, s);
        Data d = data(level);
        d.built.add(new Data.Built(s.kind, b.centre()));
        d.setDirty();
        return b;
    }

    // ------------------------------------------------------------------ new worlds

    @SubscribeEvent
    static void onCreateSpawn(LevelEvent.CreateSpawnPosition event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || !SpawnMonument.builtByItself(level.getServer())) return;
        Data d = data(level);
        d.pending = true;
        d.setDirty();
    }

    /** After SpawnMonument has built Highwatch, Eldrin, Lindholt and Ashford (it runs first): the Wardens' sites. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onStarted(ServerStartedEvent event) {
        ServerLevel level = event.getServer().overworld();
        Data d = data(level);
        if (!d.pending) return;
        d.pending = false;
        d.setDirty();
        RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
        if (net == null) return;
        com.mechanical.LoadStatus.set("ward_ruins");
        long t = System.currentTimeMillis();
        List<Site> sites = plan(net);
        for (Site s : sites) build(level, s);
        Mechanical.LOGGER.info("The Wardens' sites: {} built in {} ms: {}", sites.size(), System.currentTimeMillis() - t, sites);
        com.mechanical.LoadStatus.clear();
    }

    // ------------------------------------------------------------------ advancements

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 13 || player.isSpectator()) return;
        if (player.level().dimension() != Level.OVERWORLD) return;
        for (Data.Built b : data(player.level()).built)
            if (Math.hypot(player.getX() - b.pos.getX(), player.getZ() - b.pos.getZ()) < b.kind.r - 4 && Math.abs(player.getY() - b.pos.getY()) < 12)
                FirePit.award(player, b.kind.advancement);
    }

    // ------------------------------------------------------------------ the keepers' map

    /** Gives the player the keepers' map of the wall (one map for the world, painted the first time), unless they carry it. */
    static void giveMap(ServerPlayer player) {
        ServerLevel level = player.level();
        Data d = data(level);
        MapId id = d.map == null ? null : new MapId(d.map);
        if (id == null || level.getMapData(id) == null) {
            WardLine line = level.dimension() == Level.OVERWORLD ? WardLine.ready(level) : null;
            if (line == null) {
                player.sendOverlayMessage(Component.translatable("message.mechanical.map_table.faded"));
                return;
            }
            id = level.getFreeMapId();
            level.setMapData(id, paint(level, line));
            d.map = id.id();
            d.setDirty();
        }
        MapId want = id;
        if (player.getInventory().contains(s -> s.is(Items.FILLED_MAP) && want.equals(s.get(DataComponents.MAP_ID)))) {
            player.sendOverlayMessage(Component.translatable("message.mechanical.map_table.have"));
            return;
        }
        ItemStack map = new ItemStack(Items.FILLED_MAP);
        map.set(DataComponents.MAP_ID, id);
        map.set(DataComponents.ITEM_NAME, Component.translatable("item.mechanical.ward_keepers_map"));
        if (!player.getInventory().add(map) && !map.isEmpty()) player.drop(map, false, net.minecraft.util.Prediction.SERVER_ONLY);
        player.sendOverlayMessage(Component.translatable("message.mechanical.map_table.copied"));
        level.playSound(null, player.blockPosition(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 1.0F, 0.9F);
        FirePit.award(player, "stone_age/the_wall_whole");
    }

    /**
     * The wall whole, as the keepers drew it: a locked map with the ring fitted into its middle (not to vanilla's scale, so
     * no player marker): parchment outside, the wood inside, the wall in brown ink with its towers and gates, the roads
     * inside dotted, Highwatch red, Ashford black, Lindholt and Eldrin small brown marks.
     */
    static MapItemSavedData paint(ServerLevel level, WardLine line) {
        MapItemSavedData m = MapItemSavedData.createFresh(0, 0, (byte) 4, false, false, Level.OVERWORLD).locked();
        double reach = Arrays.stream(line.radius).max().orElse(1000) + 40, s = reach / 60.0; // blocks per pixel
        byte paper = MapColor.SAND.getPackedId(MapColor.Brightness.HIGH), paper2 = MapColor.SAND.getPackedId(MapColor.Brightness.NORMAL);
        byte wood = MapColor.PLANT.getPackedId(MapColor.Brightness.LOW), wood2 = MapColor.PLANT.getPackedId(MapColor.Brightness.LOWEST);
        byte ink = MapColor.COLOR_BROWN.getPackedId(MapColor.Brightness.LOW);
        for (int px = 0; px < 128; px++)
            for (int pz = 0; pz < 128; pz++) {
                double x = (px - 63.5) * s, z = (pz - 63.5) * s, d = line.distance(x, z);
                boolean speck = (Trails.mix(px * 131L + pz) & 7) == 0;
                m.setColor(px, pz, Math.abs(d) < s * 0.75 ? ink : d < 0 ? (speck ? wood2 : wood) : (speck ? paper2 : paper));
            }
        RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
        if (net != null) {
            byte road = MapColor.COLOR_BROWN.getPackedId(MapColor.Brightness.NORMAL);
            net.inner().ifPresent(in -> {
                for (RoadNetwork.Road r : in.roads())
                    for (int i = 0; i < r.size(); i += (int) Math.max(1, s * 2)) dot(m, s, r.x()[i], r.z()[i], 0, road);
            });
            for (WardGates.Gate g : line.gates(net, false)) dot(m, s, g.x(), g.z(), 0, paper);
            net.anchors().ifPresent(an -> {
                dot(m, s, an.spawn().getX(), an.spawn().getZ(), 1, MapColor.COLOR_RED.getPackedId(MapColor.Brightness.NORMAL));
                if (an.ashford() != null) dot(m, s, an.ashford().getX(), an.ashford().getZ(), 1, MapColor.COLOR_BLACK.getPackedId(MapColor.Brightness.NORMAL));
                for (BlockPos p : new BlockPos[] {an.lindholt(), an.eldrin()})
                    if (p != null) dot(m, s, p.getX(), p.getZ(), 0, MapColor.WOOD.getPackedId(MapColor.Brightness.LOWEST));
            });
        }
        for (double t : line.towers()) {
            double[] p = line.point(t);
            dot(m, s, p[0], p[1], 0, MapColor.COLOR_BLACK.getPackedId(MapColor.Brightness.LOW));
        }
        return m;
    }

    /** A dot of 1 (r 0) or 3 x 3 (r 1) pixels at the world's x, z. */
    private static void dot(MapItemSavedData m, double s, double x, double z, int r, byte c) {
        int px = (int) Math.floor(x / s + 64), pz = (int) Math.floor(z / s + 64);
        for (int i = -r; i <= r; i++)
            for (int j = -r; j <= r; j++)
                if (px + i >= 0 && px + i < 128 && pz + j >= 0 && pz + j < 128) m.setColor(px + i, pz + j, c);
    }

    // ------------------------------------------------------------------ /structure

    @SubscribeEvent
    static void onCommands(RegisterCommandsEvent event) {
        var root = Commands.literal("structure").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
        for (Kind k : Kind.values()) root.then(one(k));
        root.then(Commands.literal("ward_ruins").executes(ctx -> all(ctx.getSource(), true))
                .then(Commands.literal("list").executes(ctx -> all(ctx.getSource(), false))));
        event.getDispatcher().register(root);
    }

    /** /structure &lt;kind&gt; [x z]: one ruin where the player stands (or at x z), its front towards the world spawn. */
    private static LiteralArgumentBuilder<CommandSourceStack> one(Kind kind) {
        return Commands.literal(kind.id)
                .executes(ctx -> one(ctx.getSource(), kind, BlockPos.containing(ctx.getSource().getPosition())))
                .then(Commands.argument("x", IntegerArgumentType.integer(-29999000, 29999000))
                        .then(Commands.argument("z", IntegerArgumentType.integer(-29999000, 29999000))
                                .executes(ctx -> one(ctx.getSource(), kind, new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), 0,
                                        IntegerArgumentType.getInteger(ctx, "z"))))));
    }

    private static int one(CommandSourceStack source, Kind kind, BlockPos at) {
        ServerLevel level = source.getLevel();
        BlockPos spawn = level.getRespawnData().pos();
        Direction front = at.getX() == spawn.getX() && at.getZ() == spawn.getZ() ? Direction.SOUTH : facing(at.getX(), at.getZ(), spawn.getX(), spawn.getZ());
        WardRuinsBuild.Built b = build(level, new Site(kind, at.getX(), at.getZ(), front, Trails.mix(level.getSeed() ^ BlockPos.asLong(at.getX(), 0, at.getZ()))));
        source.sendSuccess(() -> Component.literal("Built " + kind.id + " at " + b.centre().toShortString() + " facing " + front.getName()
                + (b.chests().isEmpty() ? "" : ", chest at " + b.chests().getFirst().toShortString())), true);
        return 1;
    }

    /** /structure ward_ruins [list]: the seed's Wardens' sites, built (worlds made before them) or only listed. */
    private static int all(CommandSourceStack source, boolean build) {
        ServerLevel level = source.getLevel();
        RoadNetwork net = level.dimension() == Level.OVERWORLD ? Trails.network(level, level.getChunkSource().getGenerator()) : null;
        List<Site> sites = net == null ? List.of() : plan(net);
        if (sites.isEmpty()) {
            source.sendFailure(Component.literal("This world has no Old Ward, so no Wardens' sites"));
            return 0;
        }
        for (Site s : sites) {
            if (build) build(level, s);
            source.sendSuccess(() -> Component.literal((build ? "Built " : "") + s.kind.id + " at " + s.x + " " + s.z + " facing " + s.front.getName()), true);
        }
        return sites.size();
    }

    private WardRuins() {}
}
