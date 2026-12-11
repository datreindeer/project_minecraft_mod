package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mechanical.Coins;
import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.MapCodec;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The roadside ruins of The Warded Wood (docs/warded-wood-ruins-plan.md §4): Pilgrim Shrines and Sunken Waystations beside
 * the three fixed roads inside The Old Ward (RoadNetwork.inner), never on them; The Old Bridge is the roads' own bridges
 * there, weathered ({@link OldBridge}). Every site follows from the seed and the planned roads ({@link #sites}), and the
 * chunk holding a site's middle builds it ({@link RoadsideRuins}). Blocks' art and data: scripts/gen_ward_roadside.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class WardRoadside {
    // ------------------------------------------------------------------ blocks

    private static BlockBehaviour.Properties stone(BlockBehaviour.Properties p) {
        return p.mapColor(MapColor.STONE).strength(2.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE).noOcclusion();
    }

    /** A robed stone figure, hands folded, its head broken off (TILT: it leans back on its plinth). */
    public static final DeferredBlock<Highwatch.Piece> HEADLESS_STATUE = Mechanical.BLOCKS.registerBlock("headless_statue",
            p -> new Highwatch.Piece(p, Block.box(2, 0, 3, 14, 24, 13)), WardRoadside::stone);
    /** The statue's head lying in the grass (TILT: rolled onto its cheek). */
    public static final DeferredBlock<Highwatch.Piece> STATUE_HEAD = Mechanical.BLOCKS.registerBlock("statue_head",
            p -> new Highwatch.Piece(p, Block.box(3, 0, 3, 13, 9, 13)), WardRoadside::stone);
    /** The shrine's stone bowl: a coin in it now and then buys a small blessing or a whisper ({@link #offer}). */
    public static final DeferredBlock<OfferingBowl> OFFERING_BOWL = Mechanical.BLOCKS.registerBlock("offering_bowl", OfferingBowl::new,
            WardRoadside::stone);
    /** A worn milestone by the road, a crown over XL carved in it: "Kingsreach — 40 leagues" (TILT: it leans). */
    public static final DeferredBlock<Milestone> OLD_MILESTONE = Mechanical.BLOCKS.registerBlock("old_milestone", Milestone::new,
            WardRoadside::stone);
    /** A plank trough for the travellers' horses, old hay rotting in it (TILT: a leg gone, one end in the grass). */
    public static final DeferredBlock<Highwatch.Piece> OLD_MANGER = Mechanical.BLOCKS.registerBlock("old_manger",
            p -> new Highwatch.Piece(p, Block.box(0, 0, 3, 16, 10, 13)),
            p -> p.mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD).noOcclusion());

    static {
        for (var b : List.of(HEADLESS_STATUE, STATUE_HEAD, OFFERING_BOWL, OLD_MILESTONE, OLD_MANGER)) Mechanical.ITEMS.registerSimpleBlockItem(b);
    }

    public static void init(IEventBus modEventBus) {
        WardRoadsideTest.init(modEventBus);
    }

    /** Read on use: the way to the king's city. */
    public static class Milestone extends Highwatch.Piece {
        public Milestone(BlockBehaviour.Properties p) {
            super(p, Block.box(3, 0, 4, 13, 23, 12));
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player instanceof ServerPlayer sp) {
                sp.sendOverlayMessage(Component.translatable("message.mechanical.old_milestone"));
                FirePit.award(sp, "stone_age/forty_leagues");
            }
            return InteractionResult.SUCCESS;
        }
    }

    /** COINS: old coins lie in it (and every coin given stays there to see). */
    public static class OfferingBowl extends Block {
        public static final BooleanProperty COINS = BooleanProperty.create("coins");
        private static final VoxelShape SHAPE = Block.box(3, 0, 3, 13, 5, 13);

        public OfferingBowl(BlockBehaviour.Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(COINS, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(COINS);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                BlockHitResult hit) {
            if (!(stack.is(Coins.COPPER_COIN.get()) || stack.is(Coins.SILVER_COIN.get()) || stack.is(Coins.GOLD_COIN.get())))
                return InteractionResult.TRY_WITH_EMPTY_HAND;
            if (player instanceof ServerPlayer sp && level instanceof ServerLevel server) offer(server, pos, state, sp, stack);
            return InteractionResult.SUCCESS;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("message.mechanical.offering_bowl.look"));
            return InteractionResult.SUCCESS;
        }
    }

    // ------------------------------------------------------------------ the offering

    /** One offering a day per player (the game time of the last one is kept with the player). */
    static final String LAST_OFFERING = "mechanical_shrine_offering";
    static final long OFFERING_COOLDOWN = 24000;
    static final int WHISPERS = 8;

    /**
     * A coin in the bowl: taken, and then sometimes a short blessing (better coins, better odds), sometimes a line
     * whispered from the Ward's last years, often nothing at all. Kept subtle on purpose.
     */
    static void offer(ServerLevel level, BlockPos pos, BlockState state, ServerPlayer player, ItemStack coin) {
        long now = level.getGameTime(), last = player.getPersistentData().getLongOr(LAST_OFFERING, Long.MIN_VALUE / 2);
        if (now - last < OFFERING_COOLDOWN) {
            player.sendOverlayMessage(Component.translatable("message.mechanical.offering_bowl.wait"));
            return;
        }
        player.getPersistentData().putLong(LAST_OFFERING, now);
        int worth = coin.is(Coins.GOLD_COIN.get()) ? 3 : coin.is(Coins.SILVER_COIN.get()) ? 2 : 1;
        coin.consume(1, player);
        if (!state.getValue(OfferingBowl.COINS)) level.setBlock(pos, state.setValue(OfferingBowl.COINS, true), Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.5F, 1.6F);
        if (!(player instanceof net.neoforged.neoforge.common.util.FakePlayer)) FirePit.award(player, "stone_age/a_coin_for_the_road");
        RandomSource r = level.getRandom();
        float roll = r.nextFloat();
        if (roll < 0.2F + 0.12F * worth) {
            var effect = switch (r.nextInt(4)) {
                case 0 -> new MobEffectInstance(MobEffects.LUCK, 2400 * worth, 0);
                case 1 -> new MobEffectInstance(MobEffects.REGENERATION, 160 * worth, 0);
                case 2 -> new MobEffectInstance(MobEffects.SPEED, 1200 * worth, 0);
                default -> new MobEffectInstance(MobEffects.NIGHT_VISION, 1800 * worth, 0);
            };
            player.addEffect(effect);
            player.sendOverlayMessage(Component.translatable("message.mechanical.offering_bowl.warm"));
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.6F, 0.7F);
        } else if (roll < 0.75F) {
            player.sendSystemMessage(Component.translatable("message.mechanical.offering_bowl.whisper." + r.nextInt(WHISPERS))
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            level.playSound(null, pos, SoundEvents.SOUL_ESCAPE.value(), SoundSource.AMBIENT, 0.4F, 0.6F);
        } else {
            player.sendOverlayMessage(Component.translatable("message.mechanical.offering_bowl.taken"));
        }
    }

    // ------------------------------------------------------------------ where they stand

    enum Kind { SHRINE, WAYSTATION }

    /** A site: its middle x,z, the way it faces (to the road), and how far its front is from the road's edge (its path). */
    record Site(Kind kind, int x, int z, Direction facing, int path, long seed) {}

    /** How far into the wood from the wall's line they keep (the wall, its towers, the gates and their camps). */
    static final int WALL_KEEP = 64;
    /** A shrine every so far along a road (some skipped), a waystation on each road at least so long inside the wall. */
    static final int SHRINE_EVERY = 420, WAYSTATION_ROAD = 320;
    /** Footprint radii: everything a site builds stays this near its middle. */
    static final int SHRINE_R = 5, WAYSTATION_R = 8;
    /** No site this near another. */
    static final int APART = 140;

    private static final Map<Long, List<Site>> SITES = new ConcurrentHashMap<>();

    /** Every roadside site of the world (empty without a wall), from the seed alone. */
    static List<Site> sites(RoadNetwork net) {
        // worked out once; other worldgen threads wait for it (plan never touches SITES itself)
        return SITES.computeIfAbsent(net.world.state().getLevelSeed(), k -> plan(net));
    }

    private static List<Site> plan(RoadNetwork net) {
        WardLine line = net.ward();
        var inner = line == null ? null : net.inner().orElse(null);
        if (inner == null) return List.of();
        long seed = net.world.state().getLevelSeed();
        List<Site> out = new ArrayList<>();
        List<int[]> before = WardRuins.footprints(net); // the land and Wardens' sites are planned first (WardLandRuins.KEEP)
        int n = 0;
        for (RoadNetwork.Road r : inner.roads()) {
            n++;
            // the run of the road well inside the wall
            List<Integer> in = new ArrayList<>();
            for (int i = 0; i < r.size(); i++) if (line.distance(r.x()[i], r.z()[i]) < -WALL_KEEP) in.add(i);
            if (in.size() < 120) continue;
            long rs = Trails.mix(seed * 131 + n * 7919L + r.id());
            if (in.size() >= WAYSTATION_ROAD) {
                double t = 0.35 + (rs >>> 11) * 0x1.0p-53 * 0.3;
                int mid = (int) (in.size() * t);
                for (int k = 0; k < 10; k++) { // from the chosen spot outward, either way, until one fits
                    int j = mid + (k % 2 == 0 ? 1 : -1) * (k + 1) / 2 * 23;
                    if (j < 0 || j >= in.size()) continue;
                    Site s = site(net, line, inner, r, in.get(j), Kind.WAYSTATION, Trails.mix(rs + k), out, before);
                    if (s != null) {
                        out.add(s);
                        break;
                    }
                }
            }
            for (int j = SHRINE_EVERY / 3 + (int) ((rs >>> 40) % 60); j < in.size() - 40; j += SHRINE_EVERY) {
                long ss = Trails.mix(rs * 31 + j);
                if ((ss >>> 33) % 10 >= 6) continue; // some stretches have none
                for (int k = 0; k < 5; k++) {
                    int jj = j + k * 17;
                    if (jj >= in.size()) break;
                    Site s = site(net, line, inner, r, in.get(jj), Kind.SHRINE, Trails.mix(ss + k), out, before);
                    if (s != null) {
                        out.add(s);
                        break;
                    }
                }
            }
        }
        Mechanical.LOGGER.info("Ward roadside sites for seed {} (turned down: {}): {}", seed, REJECTS, out.stream().map(s -> s.kind() + " " + s.x() + "," + s.z()).toList());
        return List.copyOf(out);
    }

    /** A site beside road r at sample i, on the side the seed picks (else the other), or null where it does not fit. */
    private static Site site(RoadNetwork net, WardLine line, RoadNetwork.Inner inner, RoadNetwork.Road r, int i, Kind kind, long s,
            List<Site> taken, List<int[]> before) {
        if (i < 6 || i > r.size() - 7) return null;
        for (int k = Math.max(0, i - 14); k <= Math.min(r.size() - 1, i + 14); k++) if (r.onBridge()[k]) return null;
        double tx = r.x()[i + 6] - r.x()[i - 6], tz = r.z()[i + 6] - r.z()[i - 6], l = Math.hypot(tx, tz);
        if (l < 1e-6) return null;
        int radius = kind == Kind.SHRINE ? SHRINE_R : WAYSTATION_R;
        // the front stays out of the road's bed and the shoulders it shapes (Trails.shoulder), with a block to spare
        double edge = Trails.MAX_HALF + Trails.SHOULDER + 1, off = edge + radius + 0.5;
        int first = (s & 1) == 0 ? 1 : -1;
        for (int side : new int[] {first, -first}) {
            double nx = -tz / l * side, nz = tx / l * side;
            int x = (int) Math.floor(r.x()[i] + nx * off), z = (int) Math.floor(r.z()[i] + nz * off);
            if (!fits(net, line, inner, x, z, radius, taken, before)) continue;
            Direction facing = Direction.getApproximateNearest(-nx, 0, -nz);
            int path = (int) Math.round(off - (kind == Kind.SHRINE ? 4 : 5) - Trails.halfWidth(r, i)); // from the front to the road's edge
            return new Site(kind, x, z, facing, Math.max(2, path), s);
        }
        return null;
    }

    private static boolean fits(RoadNetwork net, WardLine line, RoadNetwork.Inner inner, int x, int z, int radius, List<Site> taken,
            List<int[]> before) {
        if (line.distance(x, z) > -WALL_KEEP) return no("wall");
        var an = inner.anchors();
        if (near(an.spawn(), x, z, 110) || near(an.eldrin(), x, z, 70) || near(an.lindholt(), x, z, 100)
                || near(an.ashford(), x, z, AshfordTown.R + 60)) return no("anchor");
        for (Site t : taken) if (Math.hypot(t.x() - x, t.z() - z) < APART) return no("apart");
        if (!WardLandRuins.apart(before, x, z, radius)) return no("ruin");
        // tribe camps, Ancient Oaks, towns and other structures the roads know of
        for (boolean towns : new boolean[] {false, true})
            for (RoadNetwork.Place p : net.places(x - 120, z - 120, x + 120, z + 120, towns))
                if (Math.hypot(p.x() - x, p.z() - z) < 80) return no("place " + p.name());
        // dry and gentle ground (the coarse height reads water and rivers as 0)
        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
        for (int dx = -radius; dx <= radius; dx += radius)
            for (int dz = -radius; dz <= radius; dz += radius) {
                float h = net.coarse(x + dx, z + dz);
                lo = Math.min(lo, h);
                hi = Math.max(hi, h);
            }
        if (lo < net.world.gen().getSeaLevel() + 1 || hi - lo > 4) return no(lo < 64 ? "water" : "steep");
        // no road, trail or bridge nor their shaped shoulders anywhere in the footprint
        BoundingBox box = new BoundingBox(x - radius, 0, z - radius, x + radius, 0, z + radius);
        Trails.Cover cover = Trails.cover(net, box, Trails.SHOULDER + 1);
        for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++) if (cover.at(x + dx, z + dz)) return no("road");
        return true;
    }

    /** Why sites were turned down, for the log (tuning). */
    private static final Map<String, Integer> REJECTS = new ConcurrentHashMap<>();

    private static boolean no(String why) {
        REJECTS.merge(why, 1, Integer::sum);
        return false;
    }

    private static boolean near(BlockPos p, int x, int z, double r) {
        return p != null && Math.hypot(p.getX() - x, p.getZ() - z) < r;
    }

    // ------------------------------------------------------------------ the worldgen feature

    /** Once per overworld chunk (surface structures, before the trees): builds the sites whose middle is in it. */
    static final class Placer extends StoneAgeFeature {
        static final MapCodec<Placer> CODEC = MapCodec.unit(Placer::new);

        @Override
        public MapCodec<Placer> codec() {
            return CODEC;
        }

        @Override
        public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
            if (!WardLine.mayBeInside(level, origin.getX(), origin.getZ())) return false;
            RoadNetwork net = Trails.network(level, generator);
            if (net == null) return false;
            ChunkPos c = ChunkPos.containing(origin);
            boolean any = false;
            for (Site s : sites(net))
                if (s.x() >> 4 == c.x() && s.z() >> 4 == c.z()) any |= RoadsideRuins.build(level, s, true) != null;
            return any;
        }
    }

    static {
        Structures.FEATURE_TYPES.register("ward_roadside", () -> Placer.CODEC);
    }

    // ------------------------------------------------------------------ the op commands

    /**
     * /structure pilgrim_shrine | sunken_waystation [x z | seed]: builds one here (facing the way you look) or at x z, or
     * with "seed" every one the seed places (old worlds). /structure old_bridge [x z]: weathers the planned road bridge
     * inside the wall nearest you (or x z), building it first if the chunk was made before the roads.
     */
    @SubscribeEvent
    static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("structure").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(kind("pilgrim_shrine", Kind.SHRINE)).then(kind("sunken_waystation", Kind.WAYSTATION)).then(OldBridge.command()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> kind(String name, Kind kind) {
        return Commands.literal(name)
                .executes(ctx -> here(ctx.getSource(), kind, BlockPos.containing(ctx.getSource().getPosition()), true))
                .then(Commands.literal("seed").executes(ctx -> all(ctx.getSource(), kind)))
                .then(Commands.argument("x", IntegerArgumentType.integer(-29999000, 29999000))
                        .then(Commands.argument("z", IntegerArgumentType.integer(-29999000, 29999000))
                                .executes(ctx -> here(ctx.getSource(), kind, new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), 0,
                                        IntegerArgumentType.getInteger(ctx, "z")), false))));
    }

    private static int here(CommandSourceStack source, Kind kind, BlockPos at, boolean look) {
        ServerLevel level = source.getLevel();
        Direction facing = look && source.getEntity() != null ? source.getEntity().getDirection().getOpposite() : Direction.SOUTH;
        loadAround(level, at.getX(), at.getZ());
        BlockPos c = RoadsideRuins.build(level, new Site(kind, at.getX(), at.getZ(), facing, 5, BlockPos.asLong(at.getX(), 0, at.getZ()) ^ level.getSeed()), false);
        source.sendSuccess(() -> Component.literal("Built a " + kind.name().toLowerCase(java.util.Locale.ROOT) + " at " + c.toShortString()), true);
        return 1;
    }

    private static int all(CommandSourceStack source, Kind kind) {
        ServerLevel level = source.getLevel();
        RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
        if (net == null) {
            source.sendFailure(Component.literal("No roads in this world"));
            return 0;
        }
        List<Site> list = sites(net).stream().filter(s -> s.kind() == kind).toList();
        StringBuilder b = new StringBuilder();
        for (Site s : list) {
            loadAround(level, s.x(), s.z());
            BlockPos c = RoadsideRuins.build(level, s, false);
            b.append(' ').append(c.getX()).append(',').append(c.getY()).append(',').append(c.getZ());
        }
        source.sendSuccess(() -> Component.literal("Built " + list.size() + " " + kind.name().toLowerCase(java.util.Locale.ROOT) + "(s) where the seed puts them:" + b), true);
        return list.size();
    }

    static void loadAround(ServerLevel level, int x, int z) {
        for (int cx = (x - 16) >> 4; cx <= (x + 16) >> 4; cx++)
            for (int cz = (z - 16) >> 4; cz <= (z + 16) >> 4; cz++) level.getChunk(cx, cz);
    }

    /** The sites nearest x,z first (tests, the report). */
    static List<Site> nearest(RoadNetwork net, int x, int z) {
        return sites(net).stream().sorted(Comparator.comparingDouble(s -> Math.hypot(s.x() - x, s.z() - z))).toList();
    }

    private WardRoadside() {}
}
