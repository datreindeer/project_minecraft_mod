package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalBlocks;
import com.mechanical.capital.CapitalFurniture;
import com.mechanical.people.Eldrin;
import com.mechanical.people.StoneWatchers;
import com.mechanical.people.Wizards;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jspecify.annotations.Nullable;

/**
 * Eldrin's house (docs/main-quest-plan.md): one per world, within 500 blocks of the World Spawn, in the middle of a chunk. A
 * stone ground floor, a jettied timber upper floor under a steep tile roof, a round-cornered study tower and a walled
 * garden, from the Capital's house blocks and furniture. Its chunk and the eight round it are warded: no monster appears
 * there, one that walks in is thrown back out, and its blocks cannot be broken or changed (SpawnGround#guarded). Built with a new world, or by /structure eldrin in an old one.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class EldrinHouse {
    /** The ward's light. */
    private static final int WARD = 0xB48CFF, WARD_PALE = 0xE6DAFF;
    /** How far from the monument the house is looked for (the ward's middle). */
    private static final int NEAR = 150, FAR = 450;

    private static final class Data extends SavedData {
        private static final Codec<Data> CODEC = BlockPos.CODEC.optionalFieldOf("centre").codec()
                .xmap(c -> new Data(c.orElse(null)), d -> Optional.ofNullable(d.centre));
        private static final SavedDataType<Data> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "eldrin_house"),
                () -> new Data(null), CODEC);

        @Nullable BlockPos centre;

        private Data(@Nullable BlockPos centre) {
            this.centre = centre;
        }
    }

    private static Data data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(Data.TYPE);
    }

    /** Game tests: as if the house had never been recorded. */
    static void forget(ServerLevel level) {
        data(level).centre = null;
    }

    /** The middle of the house at floor height, or null in a world without it. */
    public static @Nullable BlockPos centre(ServerLevel level) {
        return data(level).centre;
    }

    /** "240 blocks north-west" from {@code from} to {@code to}. */
    public static Component way(BlockPos from, BlockPos to) {
        double dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
        long blocks = Math.round(Math.hypot(dx, dz) / 10) * 10;
        return Component.translatable("message.mechanical.way", blocks, Component.translatable("block.mechanical.signpost.dir." + Signposts.compass(dx, dz)));
    }

    // ------------------------------------------------------------------ the ward

    /** The ward round {@code centre}: its chunk and the eight round it. */
    public static AABB ward(BlockPos centre) {
        int x0 = ((centre.getX() >> 4) - 1) * 16, z0 = ((centre.getZ() >> 4) - 1) * 16;
        return new AABB(x0, -64, z0, x0 + 48, 330, z0 + 48);
    }

    static boolean warded(LevelAccessor level, Vec3 at) {
        if (!(level instanceof ServerLevel sl) || sl.dimension() != Level.OVERWORLD) return false;
        BlockPos c = data(sl).centre;
        return c != null && ward(c).contains(at);
    }

    /** Monsters that walk in are thrown back; one already deep inside (loaded, lured, teleported) turns to light. */
    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 4 != 0) return;
        BlockPos c = data(level).centre;
        if (c == null) return;
        // marked from here, not when built, so a house from before the map knew it shows too
        com.mechanical.dashboard.Landmarks.only(level, "eldrin", c.getX(), c.getZ());
        if (!level.isLoaded(c)) return;
        AABB ward = ward(c);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, ward, m -> m.isAlive() && SpawnGround.hostile(m))) repel(level, ward, mob);
    }

    static void repel(ServerLevel level, AABB ward, Mob mob) {
        double west = mob.getX() - ward.minX, east = ward.maxX - mob.getX(), north = mob.getZ() - ward.minZ, south = ward.maxZ - mob.getZ();
        double edge = Math.min(Math.min(west, east), Math.min(north, south));
        motes(level, null, mob.position().add(0, mob.getBbHeight() / 2, 0), 12);
        level.playSound(null, mob.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.NEUTRAL, 0.6F, 1.4F);
        if (edge > 5) {
            mob.discard();
            return;
        }
        Vec3 out = edge == west ? new Vec3(-1, 0, 0) : edge == east ? new Vec3(1, 0, 0) : edge == north ? new Vec3(0, 0, -1) : new Vec3(0, 0, 1);
        mob.getNavigation().stop();
        mob.setTarget(null);
        mob.setDeltaMovement(out.x * 0.8, 0.35, out.z * 0.8);
        mob.syncVelocity = true;
    }

    private static final Set<UUID> INSIDE = new HashSet<>();

    /** Stepping into the ward: a curtain of light where it was crossed, a ring round the walker and a chime (theirs alone). */
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 5 != 0) return;
        if (!warded(player.level(), player.position())) {
            INSIDE.remove(player.getUUID());
            return;
        }
        if (!INSIDE.add(player.getUUID())) return;
        ServerLevel level = (ServerLevel) player.level();
        RandomSource r = player.getRandom();
        for (int i = 0; i < 40; i++)
            motes(level, player, player.position().add((r.nextDouble() - 0.5) * 6, r.nextDouble() * 3.5, (r.nextDouble() - 0.5) * 6), 1);
        for (int i = 0; i < 32; i++) {
            double a = i * Math.PI * 2 / 32;
            motes(level, player, player.position().add(Math.cos(a) * 1.6, 0.15, Math.sin(a) * 1.6), 1);
        }
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.AMETHYST_BLOCK_CHIME),
                SoundSource.AMBIENT, player.getX(), player.getY(), player.getZ(), 1.0F, 0.6F, r.nextLong()));
    }

    private static void motes(ServerLevel level, @Nullable ServerPlayer only, Vec3 at, int n) {
        var mote = StoneWatchers.mote(level.getRandom().nextInt(3) == 0 ? WARD_PALE : WARD);
        if (only == null) level.sendParticles(mote, at.x, at.y, at.z, n, 0.3, 0.5, 0.3, 0.02);
        else level.sendParticles(only, mote, false, false, at.x, at.y, at.z, n, 0.05, 0.1, 0.05, 0.01);
    }

    // ------------------------------------------------------------------ where, and Eldrin himself

    /** Picks the flattest dry chunk middle within reach of the monument and builds there. Null if there is no dry ground. */
    public static @Nullable BlockPos establishNear(ServerLevel level, BlockPos monument) {
        RandomSource r = RandomSource.create(level.getSeed() ^ 0x454C4452494EL);
        List<BlockPos> spots = new ArrayList<>();
        for (int cx = -FAR; cx <= FAR; cx += 48)
            for (int cz = -FAR; cz <= FAR; cz += 48) {
                BlockPos p = new BlockPos(((monument.getX() + cx) >> 4) * 16 + 8, 0, ((monument.getZ() + cz) >> 4) * 16 + 8);
                double d = Math.hypot(p.getX() - monument.getX(), p.getZ() - monument.getZ());
                if (d >= NEAR && d <= FAR) spots.add(p);
            }
        Collections.shuffle(spots, new java.util.Random(r.nextLong()));
        BlockPos best = null;
        int bestSpread = Integer.MAX_VALUE;
        for (int i = 0; i < spots.size() && bestSpread > 3 && (i < 40 || best == null); i++) {
            BlockPos p = spots.get(i);
            int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
            boolean dry = true;
            for (int dx = -10; dx <= 10 && dry; dx += 5)
                for (int dz = -8; dz <= 8 && dry; dz += 4) {
                    BlockPos g = Waystones.ground(level, p.getX() + dx, p.getZ() + dz);
                    dry = level.getFluidState(g).isEmpty() && level.getFluidState(g.below()).isEmpty();
                    lo = Math.min(lo, g.getY());
                    hi = Math.max(hi, g.getY());
                }
            if (dry && hi - lo < bestSpread && untouched(level, p, lo, hi)) {
                bestSpread = hi - lo;
                best = p;
            }
        }
        return best == null ? null : establish(level, best.getX(), best.getZ());
    }

    /**
     * Whether nobody has made the ward round {@code p} theirs: no block with contents or workings near the ground (chests,
     * furnaces, a town's) and no chunk lived in for half an hour. For worlds already played in.
     */
    static boolean untouched(ServerLevel level, BlockPos p, int lo, int hi) {
        for (int cx = -1; cx <= 1; cx++)
            for (int cz = -1; cz <= 1; cz++) {
                var chunk = level.getChunk((p.getX() >> 4) + cx, (p.getZ() >> 4) + cz);
                if (chunk.getInhabitedTime() > 36000 || chunk.getBlockEntitiesPos().stream().anyMatch(b -> b.getY() >= lo - 8 && b.getY() <= hi + 16))
                    return false;
            }
        return true;
    }

    /** Builds the house in the middle of the chunk of x, z, records it and gives it Eldrin. */
    public static BlockPos establish(ServerLevel level, int x, int z) {
        Data data = data(level);
        // built over itself: keep the floor, the ground probe would find the old roof
        BlockPos old = data.centre;
        Integer floor = old != null && old.getX() >> 4 == x >> 4 && old.getZ() >> 4 == z >> 4 ? old.getY() : null;
        BlockPos c = build(level, (x >> 4) * 16 + 8, (z >> 4) * 16 + 8, floor);
        data.centre = c;
        data.setDirty();
        level.getEntitiesOfClass(Eldrin.class, ward(c), e -> true).forEach(Eldrin::discard);
        ensureEldrin(level, c);
        return c;
    }

    /** Where he stands: in front of the hearth, facing the door. */
    static BlockPos post(BlockPos centre) {
        return centre.offset(-1, 0, 0);
    }

    private static void ensureEldrin(ServerLevel level, BlockPos c) {
        if (!level.areEntitiesLoaded(ChunkPos.pack(post(c))) || !level.getEntitiesOfClass(Eldrin.class, ward(c), Mob::isAlive).isEmpty()) return;
        Eldrin e = Wizards.ELDRIN.get().create(level, EntitySpawnReason.TRIGGERED);
        if (e == null) return;
        e.keepPost(post(c), 0.0F);
        level.addFreshEntity(e);
    }

    @SubscribeEvent
    static void tend(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 40 != 11 || player.level().dimension() != Level.OVERWORLD) return;
        ServerLevel level = (ServerLevel) player.level();
        BlockPos c = data(level).centre;
        if (c != null && c.distSqr(player.blockPosition()) < 64 * 64) ensureEldrin(level, c);
    }

    /**
     * /structure eldrin: for worlds made before it, builds the house where a new world would have had it, passing over ground
     * players have used. /structure eldrin update: rebuilds the house where it stands. /structure eldrin x z: builds it there, also
     * if it already stands elsewhere.
     */
    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("eldrin")
                .executes(ctx -> run(ctx.getSource(), null))
                .then(Commands.literal("update").executes(ctx -> run(ctx.getSource(), centre(ctx.getSource().getLevel()))))
                .then(Commands.argument("x", IntegerArgumentType.integer(-29999000, 29999000))
                        .then(Commands.argument("z", IntegerArgumentType.integer(-29999000, 29999000))
                                .executes(ctx -> run(ctx.getSource(), new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), 0, IntegerArgumentType.getInteger(ctx, "z"))))));
    }

    private static int run(CommandSourceStack source, @Nullable BlockPos at) {
        ServerLevel level = source.getLevel();
        if (level.dimension() != Level.OVERWORLD) {
            source.sendFailure(Component.literal("Eldrin's house can only stand in the overworld"));
            return 0;
        }
        BlockPos old = data(level).centre;
        if (at == null && old != null) {
            source.sendFailure(Component.literal("Eldrin's house already stands at " + old.getX() + " " + old.getY() + " " + old.getZ() + " (/structure eldrin update rebuilds it)"));
            return 0;
        }
        BlockPos monument = SpawnMonument.centre(level);
        BlockPos c = at != null ? establish(level, at.getX(), at.getZ())
                : establishNear(level, monument != null ? monument : level.getRespawnData().pos());
        if (c == null) {
            source.sendFailure(Component.literal("No dry, untouched ground for Eldrin's house near the spawn: give x z"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Built Eldrin's house at " + c.getX() + " " + c.getY() + " " + c.getZ()), true);
        return 1;
    }

    // ------------------------------------------------------------------ building

    /** One build: everything is given from the middle of the house, y 0 where one stands on the ground floor. */
    private record Site(ServerLevel level, BlockPos c, RandomSource r) {
        void set(int x, int y, int z, BlockState s) {
            level.setBlock(c.offset(x, y, z), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            com.mechanical.capital.FurnitureStorage.stock(level, c.offset(x, y, z));
        }

        void set(int x, int y, int z, Block b) {
            set(x, y, z, b.defaultBlockState());
        }

        void air(int x, int y, int z) {
            set(x, y, z, Blocks.AIR);
        }

        BlockState stone() {
            int n = r.nextInt(10);
            return (n < 2 ? Blocks.MOSSY_COBBLESTONE : n < 4 ? Blocks.ANDESITE : Blocks.COBBLESTONE).defaultBlockState();
        }

        void furniture(int x, int y, int z, String name, Direction facing, int part) {
            set(x, y, z, CapitalFurniture.of(name, facing, part));
        }

        void window(int x, int y, int z, Direction out) {
            BlockState w = CapitalBlocks.CASEMENT_CLEAR.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, out);
            set(x, y, z, w.setValue(CapitalBlocks.CasementBlock.HALF, DoubleBlockHalf.LOWER));
            set(x, y + 1, z, w.setValue(CapitalBlocks.CasementBlock.HALF, DoubleBlockHalf.UPPER));
        }

        /** Spruce shutters standing open against the wall, beside a window in a wall that looks {@code out}. */
        void shutters(int x, int y, int z, Direction out) {
            Direction along = out.getClockWise();
            BlockState s = Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, out).setValue(TrapDoorBlock.OPEN, true);
            for (int side : new int[] {-1, 1})
                for (int dy = 0; dy < 2; dy++)
                    set(x + along.getStepX() * side + out.getStepX(), y + dy, z + along.getStepZ() * side + out.getStepZ(), s);
        }

        BlockState beam(Direction.Axis axis) {
            return CapitalBlocks.BEAM.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
        }

        /** One block of timber framing, in a wall running along {@code axis}, {@code along} blocks from its start. */
        BlockState frame(Direction.Axis axis, int along, int row) {
            return CapitalBlocks.TIMBER_FRAME.get().defaultBlockState().setValue(CapitalBlocks.TimberFrameBlock.AXIS, axis)
                    .setValue(CapitalBlocks.TimberFrameBlock.U, Math.floorMod(along, 4)).setValue(CapitalBlocks.TimberFrameBlock.V, Math.floorMod(row, 4))
                    .setValue(CapitalBlocks.TimberFrameBlock.PATTERN, (along / 4) % 2 == 0 ? 0 : 2);
        }

        BlockState tile(Direction facing) {
            return CapitalBlocks.UMBER_TILES.stairs().get().defaultBlockState().setValue(StairBlock.FACING, facing);
        }

        BlockState lantern(boolean hanging) {
            return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, hanging);
        }
    }

    /** Builds house and garden round column x, z and returns the middle of the house at floor height. */
    static BlockPos build(ServerLevel level, int x, int z, @Nullable Integer floor) {
        List<Integer> heights = new ArrayList<>();
        for (int dx = -6; dx <= 9; dx++)
            for (int dz = -4; dz <= 5; dz++) heights.add(Waystones.ground(level, x + dx, z + dz).getY());
        Collections.sort(heights);
        BlockPos c = new BlockPos(x, floor != null ? floor : heights.get(heights.size() / 2), z);
        Site s = new Site(level, c, RandomSource.create(BlockPos.asLong(x, 0, z) ^ 0x454C4452494EL));
        glade(s);
        main(s);
        roof(s);
        tower(s);
        inside(s);
        garden(s);
        settle(s);
        return c;
    }

    /** Trees gone, the ground levelled to the floor under the house and its garden, sloping off round it. */
    private static void glade(Site s) {
        for (int dx = -14; dx <= 15; dx++)
            for (int dz = -12; dz <= 14; dz++) {
                int out = Math.max(Math.max(-10 - dx, dx - 11), Math.max(-8 - dz, dz - 10));
                for (int y = 30; y >= -12; y--) {
                    BlockState state = s.level.getBlockState(s.c.offset(dx, y, dz));
                    if (state.isAir()) continue;
                    if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || y >= Math.max(0, out) && state.getFluidState().isEmpty()) s.air(dx, y, dz);
                }
                if (out > 0) continue;
                s.set(dx, -1, dz, Blocks.GRASS_BLOCK);
                for (int y = -2; y > -14; y--) {
                    BlockState below = s.level.getBlockState(s.c.offset(dx, y, dz));
                    if (below.isSolid() && below.getFluidState().isEmpty()) break;
                    s.set(dx, y, dz, Blocks.DIRT);
                }
            }
    }

    /** Stone ground floor (x -5..5, z -3..3), then the framed upper floor jutting one block out to the south. */
    private static void main(Site s) {
        for (int x = -5; x <= 5; x++)
            for (int z = -3; z <= 3; z++) {
                boolean xEnd = Math.abs(x) == 5, zEnd = Math.abs(z) == 3, wall = xEnd || zEnd;
                s.set(x, -1, z, wall ? s.stone() : Blocks.SPRUCE_PLANKS.defaultBlockState());
                if (!wall) continue;
                for (int y = 0; y < 3; y++) s.set(x, y, z, xEnd && zEnd ? s.beam(Direction.Axis.Y) : s.stone());
            }
        for (int x = -5; x <= 5; x++)
            for (int z = -3; z <= 4; z++) {
                boolean xEnd = Math.abs(x) == 5, zEnd = z == -3 || z == 4;
                // the upper floor: planks inside, a beam round the edge
                s.set(x, 3, z, zEnd ? s.beam(Direction.Axis.X) : xEnd ? s.beam(Direction.Axis.Z) : Blocks.SPRUCE_PLANKS.defaultBlockState());
                if (!xEnd && !zEnd) continue;
                for (int y = 4; y < 8; y++)
                    s.set(x, y, z, xEnd && zEnd || zEnd && Math.abs(x) == 1 ? s.beam(Direction.Axis.Y)
                            : zEnd ? s.frame(Direction.Axis.X, x + 4, 7 - y) : s.frame(Direction.Axis.Z, z + 2, 7 - y));
            }
        // brackets under the jetty
        for (int x : new int[] {-5, -1, 1, 5})
            s.set(x, 2, 4, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH).setValue(StairBlock.HALF, Half.TOP));
        // door, a step, lanterns under the jetty
        BlockState door = Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        s.set(0, 0, 3, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        s.set(0, 1, 3, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        s.set(0, 2, 3, s.beam(Direction.Axis.X));
        for (int x : new int[] {-1, 1}) s.set(x, 2, 4, s.lantern(true));
        for (int x : new int[] {-3, 3}) {
            s.window(x, 0, 3, Direction.SOUTH);
            s.shutters(x, 0, 3, Direction.SOUTH);
            s.window(x, 1, -3, Direction.NORTH);
            s.window(x, 5, -3, Direction.NORTH);
        }
        for (int x : new int[] {-3, 3}) {
            s.window(x, 5, 4, Direction.SOUTH);
            s.shutters(x, 5, 4, Direction.SOUTH);
        }
        s.window(0, 5, 4, Direction.SOUTH);
        s.window(-5, 5, 2, Direction.WEST);
        s.window(5, 5, 2, Direction.EAST);
    }

    /** A steep tile roof, ridge east to west, eaves and gables over the walls, a dormer to the south and the chimney. */
    private static void roof(Site s) {
        for (int i = 0; i <= 4; i++)
            for (int x = -6; x <= 6; x++) {
                s.set(x, 7 + i, -4 + i, s.tile(Direction.SOUTH));
                s.set(x, 7 + i, 5 - i, s.tile(Direction.NORTH));
            }
        for (int x = -6; x <= 6; x++)
            for (int z = 0; z <= 1; z++) s.set(x, 12, z, CapitalBlocks.UMBER_TILES.slab().get().defaultBlockState());
        for (int i = 1; i <= 3; i++)
            for (int z = -3 + i; z <= 4 - i; z++)
                for (int x : new int[] {-5, 5}) s.set(x, 7 + i, z, Blocks.DARK_OAK_PLANKS);
        for (int x : new int[] {-5, 5}) s.window(x, 8, 0, x < 0 ? Direction.WEST : Direction.EAST);
        // dormer
        for (int y = 8; y <= 9; y++)
            for (int x : new int[] {-1, 1}) s.set(x, y, 4, s.beam(Direction.Axis.Y));
        s.window(0, 8, 4, Direction.SOUTH);
        s.air(0, 8, 3);
        s.air(0, 9, 3);
        for (int z = 2; z <= 5; z++) {
            s.set(-1, 10, z, s.tile(Direction.EAST));
            s.set(0, 10, z, CapitalBlocks.UMBER_TILES.full().get().defaultBlockState());
            s.set(1, 10, z, s.tile(Direction.WEST));
        }
        // chimney breast up the west gable
        for (int z = -1; z <= 1; z++)
            for (int y = -1; y <= 2; y++) s.set(-6, y, z, s.stone());
        s.set(-6, 3, -1, Blocks.COBBLESTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
        s.set(-6, 3, 1, Blocks.COBBLESTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        for (int y = 3; y <= 13; y++) s.set(-6, y, 0, s.stone());
        s.set(-6, 14, 0, CapitalBlocks.CHIMNEY_POT.get());
    }

    /** The study tower on the east end: stone, corners cut, under a pointed roof of the house's tiles. Open to the ground floor. */
    private static void tower(Site s) {
        int cx = 7, cz = -1;
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) == 2 && Math.abs(dz) == 2) continue;
                boolean wall = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                s.set(cx + dx, -1, cz + dz, s.stone());
                for (int y = 0; y <= 14; y++) {
                    if (wall) s.set(cx + dx, y, cz + dz, y == 3 || y == 14 ? Blocks.STONE_BRICKS.defaultBlockState() : s.stone());
                    else if (y == 4) s.set(cx + dx, y, cz + dz, Blocks.SPRUCE_PLANKS);
                    else s.air(cx + dx, y, cz + dz);
                }
            }
        for (int y : new int[] {1, 6, 11}) {
            s.window(cx + 2, y, cz, Direction.EAST);
            s.window(cx, y, cz - 2, Direction.NORTH);
            s.window(cx, y, cz + 2, Direction.SOUTH);
        }
        for (int y = 0; y <= 1; y++) {
            s.air(5, y, -1); // the doorway through both walls
        }
        spire(s, cx, cz, 15, 3);
        spire(s, cx, cz, 16, 2);
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) s.set(cx + dx, 17, cz + dz, CapitalBlocks.UMBER_TILES.full().get());
        spire(s, cx, cz, 18, 1);
        s.set(cx, 18, cz, CapitalBlocks.UMBER_TILES.full().get());
        s.set(cx, 19, cz, CapitalBlocks.UMBER_TILES.full().get());
        s.set(cx, 20, cz, Blocks.SPRUCE_FENCE);
    }

    /** A ring of roof tile stairs {@code r} out from the tower's middle. */
    private static void spire(Site s, int cx, int cz, int y, int r) {
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != r || r > 1 && Math.abs(dx) == r && Math.abs(dz) == r) continue;
                Direction in = Math.abs(dx) == r ? (dx > 0 ? Direction.WEST : Direction.EAST) : (dz > 0 ? Direction.NORTH : Direction.SOUTH);
                s.set(cx + dx, y, cz + dz, s.tile(in));
            }
    }

    /** A poor scholar's: bare boards and rubble, books and paper wherever they would lie, and the great canvas facing the door. */
    private static void inside(Site s) {
        // the hearth, west
        s.furniture(-4, 0, -1, "eldrin_hearth", Direction.EAST, 0);
        s.furniture(-4, 0, 0, "eldrin_hearth", Direction.EAST, 1);
        s.furniture(-4, 0, 1, "eldrin_hearth", Direction.EAST, 2);
        s.furniture(-4, 1, 0, "eldrin_hearth", Direction.EAST, 3);
        // the north wall: the canvas, crammed shelves either side, books heaped under the two windows
        String[] rows = {"eldrin_canvas_low", "eldrin_canvas_mid", "eldrin_canvas_top"};
        for (int y = 0; y < rows.length; y++)
            for (int x = -1; x <= 2; x++) s.furniture(x, y, -2, rows[y], Direction.SOUTH, x + 1);
        int part = 0;
        for (int x : new int[] {-4, -2, 4})
            for (int y = 0; y <= 1; y++) s.furniture(x, y, -2, "eldrin_shelf", Direction.SOUTH, part++ % 4);
        s.furniture(-3, 0, -2, "eldrin_books", Direction.SOUTH, 0);
        s.furniture(3, 0, -2, "eldrin_books", Direction.EAST, 2);
        // his writing desk under the south window
        s.furniture(3, 0, 2, "eldrin_desk", Direction.NORTH, 0);
        s.furniture(3, 0, 1, "eldrin_stool", Direction.NORTH, 0);
        s.furniture(4, 0, 2, "eldrin_books", Direction.NORTH, 1);
        s.furniture(2, 0, 2, "eldrin_papers", Direction.NORTH, 0);
        s.furniture(2, 0, 0, "eldrin_papers", Direction.EAST, 1);
        s.furniture(-2, 0, 1, "eldrin_papers", Direction.WEST, 2);
        s.furniture(-3, 0, -1, "eldrin_papers", Direction.SOUTH, 3);
        s.furniture(-2, 1, 2, "eldrin_notes", Direction.NORTH, 0);
        s.furniture(2, 1, 2, "eldrin_notes", Direction.NORTH, 2);
        s.furniture(4, 1, 0, "eldrin_notes", Direction.WEST, 1);
        s.furniture(4, 1, 1, "eldrin_notes", Direction.WEST, 3);
        s.set(0, 2, 0, s.lantern(true));
        // the ladder up
        for (int y = 0; y <= 3; y++) s.set(-4, y, 2, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.NORTH));
        // upstairs: a cot, a crate, sacks, and the books that found no room below
        s.furniture(4, 4, 1, "cot", Direction.WEST, 0);
        s.furniture(3, 4, 1, "cot", Direction.WEST, 1);
        s.furniture(4, 4, 0, "eldrin_books", Direction.WEST, 3);
        for (int x = -2; x <= 0; x++) s.furniture(x, 4, -2, "eldrin_shelf", Direction.SOUTH, x + 2);
        s.furniture(1, 4, -2, "eldrin_books", Direction.SOUTH, 1);
        s.furniture(-4, 4, -2, "crate", Direction.SOUTH, 0);
        s.furniture(-3, 4, -2, "sacks", Direction.SOUTH, 0);
        s.furniture(-4, 5, 0, "eldrin_notes", Direction.EAST, 2);
        s.furniture(0, 4, 0, "eldrin_papers", Direction.NORTH, 1);
        s.set(0, 7, 0, s.beam(Direction.Axis.X));
        s.set(0, 6, 0, s.lantern(true));
        // the study in the tower: a second desk and the glass he watches the sky with
        s.furniture(8, 0, -1, "eldrin_desk", Direction.WEST, 0);
        s.furniture(7, 0, -1, "eldrin_stool", Direction.EAST, 0);
        s.furniture(8, 0, -2, "telescope", Direction.WEST, 0);
        s.furniture(6, 0, -2, "eldrin_shelf", Direction.SOUTH, 2);
        s.furniture(6, 1, -2, "eldrin_shelf", Direction.SOUTH, 3);
        s.furniture(6, 0, 0, "eldrin_books", Direction.NORTH, 1);
        s.furniture(8, 0, 0, "eldrin_books", Direction.WEST, 0);
        s.furniture(7, 0, 0, "eldrin_papers", Direction.NORTH, 3);
        s.furniture(6, 1, 0, "eldrin_notes", Direction.NORTH, 1);
        s.set(7, 3, -1, s.lantern(true));
    }

    /** A low mossy wall with a lit gate to the south, a path, flower beds, a woodpile, a bench and four ward crystals. */
    private static void garden(Site s) {
        int x0 = -10, x1 = 11, z0 = -8, z1 = 10;
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                if (x != x0 && x != x1 && z != z0 && z != z1) continue;
                boolean corner = (x == x0 || x == x1) && (z == z0 || z == z1);
                if (corner) { // ward stones
                    s.set(x, 0, z, Blocks.STONE_BRICKS);
                    s.set(x, 1, z, Blocks.COBBLESTONE_WALL);
                    s.set(x, 2, z, CapitalBlocks.ARCANE_CRYSTAL.get());
                } else if (z != z1 || Math.abs(x) > 1) {
                    s.set(x, 0, z, s.r.nextInt(3) == 0 ? Blocks.COBBLESTONE_WALL : Blocks.MOSSY_COBBLESTONE_WALL);
                }
            }
        for (int x : new int[] {-2, 2}) {
            s.set(x, 0, z1, Blocks.STONE_BRICKS);
            s.set(x, 1, z1, Blocks.SPRUCE_FENCE);
            s.set(x, 2, z1, s.lantern(false));
        }
        for (int z = 4; z <= z1 + 2; z++)
            for (int x = -1; x <= 1; x++)
                if (x == 0 || s.r.nextInt(3) != 0) s.set(x, -1, z, s.r.nextInt(5) == 0 ? Blocks.GRAVEL : Blocks.DIRT_PATH);
        // flower beds either side of the path
        for (int x = -8; x <= 9; x++)
            for (int z = 5; z <= 8; z++)
                if (Math.abs(x) >= 3 && s.r.nextInt(3) != 0) Decor.flower(s.level, s.r, s.c.offset(x, 0, z));
        for (int z = -5; z <= -2; z++) { // herbs behind
            for (int x = -8; x <= -7; x++) Decor.flower(s.level, s.r, s.c.offset(x, 0, z));
        }
        // woodpile west, a bench and a water butt by the door
        for (int z = 3; z <= 5; z++)
            for (int y = 0; y <= (z == 4 ? 1 : 0); y++)
                s.set(-7, y, z, Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        for (int x = 3; x <= 4; x++)
            s.set(x, 0, 4, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        s.set(-5, 0, 4, Blocks.WATER_CAULDRON.defaultBlockState().setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
        s.set(5, 0, 4, Blocks.BARREL);
    }

    /** Walls, fences and stairs were set without looking at their neighbours: let them join up now. */
    private static void settle(Site s) {
        for (BlockPos p : BlockPos.betweenClosed(s.c.offset(-10, 0, -8), s.c.offset(11, 20, 10))) {
            BlockState state = s.level.getBlockState(p);
            if (!state.is(BlockTags.WALLS) && !state.is(BlockTags.FENCES) && !state.is(BlockTags.STAIRS)) continue;
            BlockState joined = Block.updateFromNeighbourShapes(state, s.level, p);
            if (joined != state) s.level.setBlock(p, joined, Block.UPDATE_CLIENTS);
        }
    }

    private EldrinHouse() {}
}
