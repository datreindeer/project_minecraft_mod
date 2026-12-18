package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.dashboard.Villages;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * Signposts (docs/signposts.md): a weathered post two blocks high with up to {@link #MAX_ARMS} plank arms, each cut to an
 * arrowhead and turned to the true bearing of one place, with its name and distance burned in (SignpostRenderer draws the
 * arms from the block entity, so no arm is ever a block in the world). One stands at every Medieval Town, Tribe Village,
 * Ancient Oak, Waystone and at the World Spawn Monument, and players may place their own.
 * <p>
 * Worldgen only places the post. What the arms point at is found lazily, once the post is loaded and ticking: the Waystones
 * and the spawn are known at once, the towns, tribe villages, oaks and villages come from the road network's place search
 * ({@link RoadNetwork#found}: structure placement maths, no chunk is loaded or generated) on one background thread, at most
 * a few searches at a time, out to {@link #REACH} blocks. A search is repeated when the post has been loaded again after
 * {@link #REFRESH} ticks. Blocks and art: scripts/gen_signpost.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Signposts {
    /** Arms on one post, and how far (blocks) the search looks first and at most. */
    public static final int MAX_ARMS = 3, NEAR = 1500, REACH = 3000, HOME_REACH = 4000;
    /** Ticks before a post asks again (three days), and before a failed search is retried (five minutes). */
    public static final long REFRESH = 72000L, RETRY = 6000L;
    private static final int MAX_PENDING = 4;
    /** A search whose first square took longer than this (ms) does not go on to the second. */
    static final long SLOW_MS = 15_000;

    /** The post's two halves; the arm states exist only as models the renderer draws (short, middling and long arm), never in the world. */
    public enum Part implements StringRepresentable {
        LOWER("lower"), UPPER("upper"), ARM_SHORT("arm_0"), ARM_MID("arm_1"), ARM_LONG("arm_2");

        private final String id;

        Part(String id) {
            this.id = id;
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    public static final DeferredBlock<SignpostBlock> SIGNPOST = Mechanical.BLOCKS.registerBlock("signpost", SignpostBlock::new,
            p -> p.mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD).noOcclusion().ignitedByLava().isValidSpawn((s, l, pos, e) -> false));
    public static final Supplier<BlockEntityType<SignpostBlockEntity>> SIGNPOST_ENTITY = Mechanical.BLOCK_ENTITIES.register("signpost",
            () -> new BlockEntityType<>(SignpostBlockEntity::new, SIGNPOST.get()));
    public static final String ACHIEVEMENT = "wilderness/signpost";

    public static void init(IEventBus modEventBus) {
        SignpostTest.init(modEventBus);
    }

    // ------------------------------------------------------------------ places

    /** One arm: what kind of place (town, village, tribe, oak, waystone, spawn), its name ("" for the kinds that have none) and column. */
    public record Dest(String kind, String name, int x, int z) {
        public static final Codec<Dest> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("kind").forGetter(Dest::kind),
                Codec.STRING.optionalFieldOf("name", "").forGetter(Dest::name),
                Codec.INT.fieldOf("x").forGetter(Dest::x),
                Codec.INT.fieldOf("z").forGetter(Dest::z)).apply(i, Dest::new));

        public double distance(int fromX, int fromZ) {
            return Math.hypot(x - fromX, z - fromZ);
        }

        /** The label the arm and the chat line show: the name, or the kind's own name. */
        public Component label() {
            return name.isEmpty() ? Component.translatable("block.mechanical.signpost.kind." + kind) : Component.literal(name);
        }
    }

    /** The yaw (degrees, for {@code Axis.YP}) that turns an arm drawn along +x to point at (dx, dz): x is east, z south. */
    public static float yaw(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dz, dx));
    }

    /** Compass point (0 north, then clockwise in eighths) of the way (dx, dz). */
    public static int compass(double dx, double dz) {
        return Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(dx, -dz)) / 45.0), 8);
    }

    /** Text colour of an arm by kind: earthy, the world spawn light blue. */
    public static int colour(String kind) {
        return switch (kind) {
            case "town" -> 0xFF4E1F13;
            case "village" -> 0xFF3F3A12;
            case "tribe" -> 0xFF69360F;
            case "oak" -> 0xFF1F4A1C;
            case "waystone" -> 0xFF2F3A44;
            case "spawn" -> 0xFF2B84DA;
            default -> 0xFF3A2A1A;
        };
    }

    /**
     * The places a post shows, from every place known to it: the nearest of each kind first (so a post at a town does not
     * point at three villages), the nearest overall after those, at most {@code max}, nearest on top. The spawn always gets an
     * arm when it is within {@link #HOME_REACH}, instead of the farthest of the others.
     */
    public static List<Dest> choose(List<Dest> all, int sx, int sz, int max) {
        Comparator<Dest> near = Comparator.<Dest>comparingDouble(d -> d.distance(sx, sz)).thenComparing(Dest::name).thenComparing(Dest::kind);
        List<Dest> sorted = all.stream().distinct().sorted(near).toList();
        Map<String, Dest> byKind = new LinkedHashMap<>();
        for (Dest d : sorted) byKind.putIfAbsent(d.kind(), d);
        List<Dest> out = new ArrayList<>(byKind.values());
        while (out.size() > max) out.removeLast();
        for (Dest d : sorted) if (out.size() < max && !out.contains(d)) out.add(d);
        Dest home = byKind.get("spawn");
        if (home != null && !out.contains(home) && home.distance(sx, sz) <= HOME_REACH) {
            out.sort(near);
            out.set(out.size() - 1, home);
        }
        out.sort(near);
        return out;
    }

    /** The places that need no search: the world spawn monument and the waystones within reach (built yet or not). */
    static List<Dest> known(ServerLevel level, int sx, int sz) {
        List<Dest> out = new ArrayList<>();
        BlockPos home = SpawnMonument.centre(level);
        if (home != null) out.add(new Dest("spawn", "", home.getX(), home.getZ()));
        for (BlockPos stone : Waystones.all(level, sx, sz, 1)) out.add(new Dest("waystone", "", stone.getX(), stone.getZ()));
        out.removeIf(d -> d.distance(sx, sz) < 24 || !d.kind().equals("spawn") && d.distance(sx, sz) > REACH);
        return out;
    }

    /** The arm for a place the road network found, or null for the kinds that get none (huts, pyramids, camps...). */
    static Dest dest(long seed, ChunkPos start, RoadNetwork.Place p) {
        return switch (p.kind()) {
            case TOWN -> new Dest(p.name().equals("poor_village") ? "village" : "town", Villages.name(seed, start, "plains"), p.x(), p.z());
            case CAMP -> p.name().contains("oak") ? new Dest("oak", "", p.x(), p.z()) : null;
            case SITE -> p.name().startsWith("village") ? new Dest("village", Villages.name(seed, start, Villages.kind(p.name())), p.x(), p.z()) : null;
            default -> null;
        };
    }

    /** Whether the post at sx, sz stands in or at the place itself (a post at a town must not point at its own town). */
    static boolean here(RoadNetwork.Place p, int sx, int sz) {
        if (p.wall() != null) return sx >= p.wall()[0] - 30 && sx <= p.wall()[2] + 30 && sz >= p.wall()[1] - 30 && sz <= p.wall()[3] + 30;
        return Math.hypot(sx - p.x(), sz - p.z()) < Math.max(p.radius(), 12) + 30;
    }

    /** The search itself, on its own thread: the road network's places in growing squares round the post, then {@link #choose}. */
    static List<Dest> search(RoadNetwork net, long seed, int sx, int sz, List<Dest> known) {
        List<Dest> all = new ArrayList<>(known);
        if (net == null) return choose(all, sx, sz, MAX_ARMS);
        long start = System.nanoTime();
        for (int reach : new int[] {NEAR, REACH}) {
            all = new ArrayList<>(known);
            for (boolean towns : new boolean[] {true, false})
                for (var e : net.found(sx - reach, sz - reach, sx + reach, sz + reach, towns)) {
                    Dest d = here(e.getValue(), sx, sz) ? null : dest(seed, e.getKey(), e.getValue());
                    if (d != null && d.distance(sx, sz) <= reach) all.add(d);
                }
            long ms = (System.nanoTime() - start) / 1_000_000;
            Mechanical.LOGGER.info("signpost search at {} {}: {} blocks out, {} places, {} ms", sx, sz, reach, all.size(), ms);
            // hard cap: a slow first square (cold place cache) is not followed by the bigger one
            if (all.stream().filter(d -> d.distance(sx, sz) <= reach).count() >= MAX_ARMS || ms > SLOW_MS) break;
        }
        return choose(all, sx, sz, MAX_ARMS);
    }

    // ------------------------------------------------------------------ the search queue

    private static final ExecutorService SEARCHER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "mechanical-signpost-search");
        t.setDaemon(true);
        return t;
    });
    private static final Set<Long> PENDING = ConcurrentHashMap.newKeySet();
    private record Done(long pos, List<Dest> dests, boolean failed) {}
    private static final ConcurrentLinkedQueue<Done> DONE = new ConcurrentLinkedQueue<>();

    /** Starts a search for the post at {@code pos} unless one runs for it or too many run; returns whether one started. */
    static boolean request(ServerLevel level, BlockPos pos, SignpostBlockEntity post) {
        if (PENDING.size() >= MAX_PENDING || !PENDING.add(pos.asLong())) return false;
        if (level.dimension() != Level.OVERWORLD) { // no places to point at elsewhere
            PENDING.remove(pos.asLong());
            post.set(List.of(), level.getGameTime());
            return true;
        }
        List<Dest> known = known(level, pos.getX(), pos.getZ());
        RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
        long seed = level.getSeed(), at = pos.asLong();
        int x = pos.getX(), z = pos.getZ();
        SEARCHER.execute(() -> {
            try {
                DONE.add(new Done(at, search(net, seed, x, z, known), false));
            } catch (Throwable t) { // a failed search leaves the arms as they were and tries again soon
                Mechanical.LOGGER.warn("signpost search at {} {} failed", x, z, t);
                DONE.add(new Done(at, List.of(), true));
            }
        });
        return true;
    }

    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        for (Done d; (d = DONE.poll()) != null;) {
            PENDING.remove(d.pos);
            BlockPos pos = BlockPos.of(d.pos);
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof SignpostBlockEntity post)
                post.set(d.dests, d.failed ? level.getGameTime() - REFRESH + RETRY : level.getGameTime());
        }
    }

    // ------------------------------------------------------------------ placing

    public static BlockState lower() {
        return SIGNPOST.get().defaultBlockState();
    }

    public static BlockState upper() {
        return lower().setValue(PART, Part.UPPER);
    }

    /**
     * Stands a post on the ground of column x, z (past leaves, logs and plants): both halves, the room cleared of leaves.
     * Does nothing, returning false, in water, on ground that cannot carry it, or (when {@code box} is given, as a structure
     * piece's chunk box) outside the box: every chunk of a structure asks, and only the one holding the column places it.
     */
    public static boolean place(WorldGenLevel level, @Nullable BoundingBox box, int x, int z) {
        if (box != null && (x < box.minX() || x > box.maxX() || z < box.minZ() || z > box.maxZ())) return false;
        BlockPos foot = Waystones.ground(level, x, z);
        if (box != null && !(box.isInside(foot) && box.isInside(foot.above()))) return false;
        BlockState under = level.getBlockState(foot.below());
        if (!level.getFluidState(foot).isEmpty() || !under.isFaceSturdy(level, foot.below(), Direction.UP)) return false;
        for (BlockPos p : new BlockPos[] {foot, foot.above()}) {
            BlockState s = level.getBlockState(p);
            if (!(s.isAir() || s.canBeReplaced() || s.is(BlockTags.LEAVES))) return false;
        }
        level.setBlock(foot, lower(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        level.setBlock(foot.above(), upper(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        return true;
    }


    // ------------------------------------------------------------------ dev command

    /**
     * /signposts view &lt;distance&gt; &lt;yaw&gt; [demo] (op): stands you {@code distance} blocks from the nearest loaded post, looking at it along
     * {@code yaw} (0 south, 90 west, 180 north, -90 east); with {@code demo}, first gives that post three arms to look at
     * (screenshots, building by hand).
     */
    @SubscribeEvent
    static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("signposts").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("view").then(Commands.argument("distance", DoubleArgumentType.doubleArg(0.5, 40))
                        .then(Commands.argument("yaw", FloatArgumentType.floatArg()).executes(ctx -> view(ctx.getSource(), ctx, false))
                                .then(Commands.literal("demo").executes(ctx -> view(ctx.getSource(), ctx, true)))))));
    }

    private static int view(net.minecraft.commands.CommandSourceStack source, com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> ctx,
            boolean demo) {
        ServerPlayer player = source.getPlayer();
        if (player == null) return 0;
        ServerLevel level = player.level();
        SignpostBlockEntity best = null;
        int cx = player.blockPosition().getX() >> 4, cz = player.blockPosition().getZ() >> 4;
        for (int dx = -8; dx <= 8; dx++)
            for (int dz = -8; dz <= 8; dz++) {
                var chunk = level.getChunkSource().getChunkNow(cx + dx, cz + dz);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values())
                    if (be instanceof SignpostBlockEntity post && (best == null || post.getBlockPos().distSqr(player.blockPosition()) < best.getBlockPos().distSqr(player.blockPosition())))
                        best = post;
            }
        if (best == null) {
            source.sendFailure(Component.literal("No signpost within 8 chunks"));
            return 0;
        }
        BlockPos at = best.getBlockPos();
        if (demo) best.set(List.of(new Dest("town", "Ashford", at.getX() + 300, at.getZ() - 300), new Dest("oak", "", at.getX() - 640, at.getZ() - 120),
                new Dest("spawn", "", at.getX() - 900, at.getZ() + 1600)), 1);
        float yaw = FloatArgumentType.getFloat(ctx, "yaw");
        double d = DoubleArgumentType.getDouble(ctx, "distance"), rad = Math.toRadians(yaw);
        // looking along yaw means moving by (-sin, cos); stand that far back
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo(level, at.getX() + 0.5 + Math.sin(rad) * d, at.getY() + 0.1, at.getZ() + 0.5 - Math.cos(rad) * d, java.util.Set.of(), yaw, 4, true);
        int arms = best.dests().size();
        source.sendSuccess(() -> Component.literal("Signpost at " + at.toShortString() + " " + arms + " arms"), false);
        return 1;
    }

    // ------------------------------------------------------------------ the block

    public static final class SignpostBlock extends Block implements EntityBlock {
        private static final VoxelShape POST = box(5, 0, 5, 11, 16, 11);

        public SignpostBlock(Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(PART, Part.LOWER));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(PART);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return state.getValue(PART).ordinal() <= Part.UPPER.ordinal() ? POST : Shapes.empty();
        }

        @Override
        public @Nullable BlockState getStateForPlacement(BlockPlaceContext ctx) {
            BlockPos pos = ctx.getClickedPos();
            if (pos.getY() + 1 > ctx.getLevel().getMaxY() || !ctx.getLevel().getBlockState(pos.above()).canBeReplaced(ctx)) return null;
            return lower();
        }

        @Override
        public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity by, ItemStack stack) {
            level.setBlock(pos.above(), upper(), Block.UPDATE_ALL);
        }

        /** A half whose other half is gone goes too (and drops nothing: the half that was broken dropped the post). */
        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction dir, BlockPos nPos,
                BlockState neighbour, RandomSource random) {
            boolean lower = state.getValue(PART) == Part.LOWER;
            if (dir == (lower ? Direction.UP : Direction.DOWN) && !(neighbour.is(this) && neighbour.getValue(PART) == (lower ? Part.UPPER : Part.LOWER)))
                return Blocks.AIR.defaultBlockState();
            return super.updateShape(state, level, ticks, pos, dir, nPos, neighbour, random);
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return state.getValue(PART) != Part.LOWER || level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
        }

        @Override
        public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return state.getValue(PART) == Part.LOWER ? new SignpostBlockEntity(pos, state) : null;
        }

        @SuppressWarnings("unchecked")
        @Override
        public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            if (level.isClientSide() || state.getValue(PART) != Part.LOWER || type != SIGNPOST_ENTITY.get()) return null;
            return (BlockEntityTicker<T>) (BlockEntityTicker<SignpostBlockEntity>) (l, pos, s, post) -> post.tick((ServerLevel) l, pos);
        }

        /** Right-click: what the arms say, in words, with the distance and the way. */
        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
            BlockPos base = state.getValue(PART) == Part.UPPER ? pos.below() : pos;
            if (!(server.getBlockEntity(base) instanceof SignpostBlockEntity post)) return InteractionResult.CONSUME;
            post.refresh(server, base);
            if (post.dests().isEmpty()) {
                sp.sendSystemMessage(Component.translatable(post.searched() ? "block.mechanical.signpost.nothing" : "block.mechanical.signpost.fresh"));
                return InteractionResult.CONSUME;
            }
            for (Dest d : post.dests()) {
                int dx = d.x() - base.getX(), dz = d.z() - base.getZ();
                sp.sendSystemMessage(Component.translatable("block.mechanical.signpost.says", d.label(), (int) d.distance(base.getX(), base.getZ()),
                        Component.translatable("block.mechanical.signpost.dir." + compass(dx, dz)), d.x(), d.z()));
            }
            FirePit.award(sp, ACHIEVEMENT);
            return InteractionResult.SUCCESS;
        }
    }

    // ------------------------------------------------------------------ the block entity

    /** The arms: where each points. Searched once the post ticks, kept in the world, sent to the client for the renderer. */
    public static final class SignpostBlockEntity extends BlockEntity {
        private List<Dest> dests = List.of();
        /** Game time of the last search, or -1 for never. */
        private long searched = -1;

        public SignpostBlockEntity(BlockPos pos, BlockState state) {
            super(SIGNPOST_ENTITY.get(), pos, state);
        }

        public List<Dest> dests() {
            return dests;
        }

        public boolean searched() {
            return searched >= 0;
        }

        /** Sets the arms (also for a post a test or a command sets up by hand). */
        public void set(List<Dest> list, long time) {
            dests = List.copyOf(list);
            searched = time;
            setChanged();
            if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }

        void tick(ServerLevel level, BlockPos pos) {
            if ((level.getGameTime() + pos.asLong()) % 40 == 0) refresh(level, pos);
        }

        /** Asks for a search if the post has none yet or has been left for a long time. */
        void refresh(ServerLevel level, BlockPos pos) {
            if (searched < 0 || level.getGameTime() - searched > REFRESH || level.getGameTime() < searched - REFRESH) request(level, pos, this);
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            output.store("dests", Dest.CODEC.listOf(), dests);
            output.putLong("searched", searched);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            dests = input.read("dests", Dest.CODEC.listOf()).orElse(List.of());
            searched = input.getLongOr("searched", -1);
        }

        @Override
        public Packet<ClientGamePacketListener> getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }

        @Override
        public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
            return saveCustomOnly(registries);
        }
    }

    private Signposts() {}
}
