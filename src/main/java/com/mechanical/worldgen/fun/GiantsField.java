package com.mechanical.worldgen.fun;

import com.mechanical.Mechanical;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * What the giants left on Giants' Field (docs/fun-biomes-plan.md step 6): half-buried ribcages, a skull to walk into, a
 * ring of raised stones, and rusted weapons and helmets. One feature picks one of them per chunk it runs in, so two
 * never grow into each other; all stay within 10 blocks of the chunk's middle. Data: scripts/fun/giants_field.py and
 * scripts/gen_fun_giants_field.py. {@code /place feature mechanical:giants_field} by hand.
 */
public final class GiantsField implements Feature {
    public static final DeferredBlock<RotatedPillarBlock> GIANT_BONE = bone("giant_bone");
    public static final DeferredBlock<RotatedPillarBlock> MOSSY_GIANT_BONE = bone("mossy_giant_bone");
    public static final DeferredBlock<Block> RUSTED_IRON = iron("rusted_iron");
    public static final DeferredBlock<Block> OVERGROWN_RUSTED_IRON = iron("overgrown_rusted_iron");

    private static final MapCodec<GiantsField> CODEC = MapCodec.unit(GiantsField::new);
    private static final DeferredRegister<MapCodec<? extends Feature>> FEATURE_TYPES =
            DeferredRegister.create(Registries.FEATURE_TYPE, Mechanical.MODID);

    enum Kind {
        RIBCAGE(3), SKULL(2), STONES(2), SWORD(2), AXE(1), HELMET(2);

        final int weight;

        Kind(int weight) {
            this.weight = weight;
        }
    }

    private static DeferredBlock<RotatedPillarBlock> bone(String name) {
        DeferredBlock<RotatedPillarBlock> b = Mechanical.BLOCKS.registerBlock(name, RotatedPillarBlock::new, p -> p
                .mapColor(MapColor.SAND).strength(2.0F).requiresCorrectToolForDrops().sound(SoundType.BONE_BLOCK));
        Mechanical.ITEMS.registerSimpleBlockItem(name, b);
        return b;
    }

    private static DeferredBlock<Block> iron(String name) {
        DeferredBlock<Block> b = Mechanical.BLOCKS.registerBlock(name, Block::new, p -> p
                .mapColor(MapColor.TERRACOTTA_ORANGE).strength(4.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.IRON));
        Mechanical.ITEMS.registerSimpleBlockItem(name, b);
        return b;
    }

    public static void init(IEventBus bus) {
        FEATURE_TYPES.register("giants_field", () -> CODEC);
        FEATURE_TYPES.register(bus);
    }

    @Override
    public MapCodec<GiantsField> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        int total = 0;
        for (Kind k : Kind.values()) total += k.weight;
        int roll = random.nextInt(total);
        Kind kind = null;
        for (Kind k : Kind.values()) {
            if ((roll -= k.weight) < 0) {
                kind = k;
                break;
            }
        }
        // the chunk's middle: from there the biggest piece stays inside what a feature may write
        BlockPos c = surface(level, (origin.getX() & ~15) + 8, (origin.getZ() & ~15) + 8);
        if (!even(level, c)) return false;
        build(kind, level, random, c);
        return true;
    }

    /** Dry, natural, fairly even ground round c. */
    private static boolean even(WorldGenLevel level, BlockPos c) {
        for (int dx = -8; dx <= 8; dx += 4) {
            for (int dz = -8; dz <= 8; dz += 4) {
                BlockPos top = surface(level, c.getX() + dx, c.getZ() + dz);
                BlockState ground = level.getBlockState(top.below());
                if (Math.abs(top.getY() - c.getY()) > 3 || !level.getFluidState(top).isEmpty()
                        || !(ground.is(BlockTags.SUBSTRATE_OVERWORLD) || ground.is(BlockTags.BASE_STONE_OVERWORLD))) return false;
            }
        }
        return true;
    }

    /** c is the first free block above the ground in the middle of the piece. */
    static void build(Kind kind, WorldGenLevel level, RandomSource random, BlockPos c) {
        Site s = new Site(level, random, c, Direction.Plane.HORIZONTAL.getRandomDirection(random));
        switch (kind) {
            case RIBCAGE -> ribcage(s);
            case SKULL -> skull(s);
            case STONES -> stones(s);
            case SWORD -> sword(s);
            case AXE -> axe(s);
            case HELMET -> helmet(s);
        }
    }

    /** A piece's own frame: u runs forward, v to the right, y up from the ground at the middle. */
    private record Site(WorldGenLevel level, RandomSource random, BlockPos c, Direction forward) {
        BlockPos at(int u, int y, int v) {
            return c.relative(forward, u).relative(forward.getClockWise(), v).above(y);
        }

        void set(int u, int y, int v, BlockState state) {
            level.setBlock(at(u, y, v), state, Block.UPDATE_CLIENTS);
        }

        /** Green grows thickest near the ground. */
        boolean green(int y) {
            return random.nextFloat() < (y <= 1 ? 0.65F : y <= 4 ? 0.25F : 0.08F);
        }

        /** Bone lying along u ('u'), across ('v') or upright ('y'). */
        void bone(int u, int y, int v, char along) {
            Direction.Axis axis = along == 'y' ? Direction.Axis.Y : along == 'u' ? forward.getAxis() : forward.getClockWise().getAxis();
            set(u, y, v, (green(y) ? MOSSY_GIANT_BONE : GIANT_BONE).get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis));
        }

        void rust(int u, int y, int v) {
            set(u, y, v, (green(y) ? OVERGROWN_RUSTED_IRON : RUSTED_IRON).get().defaultBlockState());
        }

        /** Fills down from just under (u, y, v) until it meets ground, so nothing hangs in the air. */
        void foot(int u, int y, int v, BlockState state) {
            BlockPos p = at(u, y - 1, v);
            for (int i = 0; i < 6 && !level.getBlockState(p).isSolid(); i++, p = p.below()) level.setBlock(p, state, Block.UPDATE_CLIENTS);
        }

        /** Something small lying on the real ground at (u, v). */
        void onGround(int u, int v, BlockState state) {
            BlockPos p = surface(level, at(u, 0, v).getX(), at(u, 0, v).getZ());
            if (level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP)) level.setBlock(p, state, Block.UPDATE_CLIENTS);
        }

        /** Moss carpet and tufts round the piece, where it has lain for an age. */
        void overgrow(int radius, int tries) {
            for (int i = 0; i < tries; i++) {
                int u = random.nextInt(radius * 2 + 1) - radius, v = random.nextInt(radius * 2 + 1) - radius;
                BlockPos p = surface(level, at(u, 0, v).getX(), at(u, 0, v).getZ());
                if (!level.getBlockState(p).isAir()) continue;
                BlockState plant = (random.nextInt(3) == 0 ? Blocks.MOSS_CARPET : random.nextInt(4) == 0 ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState();
                if (plant.canSurvive(level, p)) level.setBlock(p, plant, Block.UPDATE_CLIENTS);
            }
        }

        /** A chest facing forward, standing at (u, y, v). */
        void chest(int u, int y, int v) {
            foot(u, y, v, Blocks.COARSE_DIRT.defaultBlockState());
            set(u, y, v, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, forward));
            RandomizableContainer.setBlockEntityLootTable(level, random, at(u, y, v), ResourceKey.create(Registries.LOOT_TABLE,
                    Identifier.fromNamespaceAndPath(Mechanical.MODID, "chests/giants_field")));
        }
    }

    private static BlockPos surface(WorldGenLevel level, int x, int z) {
        // a live chunk (a command) keeps OCEAN_FLOOR up to date, its _WG map goes stale (as StoneAgeFeature.surface)
        var type = level.getChunk(x >> 4, z >> 4) instanceof LevelChunk ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.OCEAN_FLOOR_WG;
        return new BlockPos(x, level.getHeight(type, x, z), z);
    }

    // ---------------------------------------------------------------- the pieces

    /** A spine on five pairs of ribs, high enough to walk under, one rib snapped. */
    private static void ribcage(Site s) {
        int[] width = {4, 5, 6, 6, 5}, height = {5, 6, 8, 8, 7};
        int broken = s.random.nextInt(5), side = s.random.nextBoolean() ? 1 : -1;
        for (int i = 0; i < 5; i++) {
            int u = -6 + i * 3;
            for (int dir : new int[] {-1, 1}) {
                double end = i == broken && dir == side ? 0.7 : Math.PI / 2;
                int py = -1, pv = width[i];
                for (double t = 0; t <= end + 0.01; t += Math.PI / 48) {
                    int y = (int) Math.round(Math.sin(t) * height[i]), v = (int) Math.round(Math.cos(t) * width[i]);
                    // a diagonal step gets its corner, so the rib never breaks into loose blocks
                    if (y != py && v != pv && py >= 0) s.bone(u, y, pv * dir, 'y');
                    s.bone(u, y, v * dir, y - py != 0 ? 'y' : 'v');
                    py = y;
                    pv = v;
                }
                s.foot(u, 0, width[i] * dir, GIANT_BONE.get().defaultBlockState());
            }
            if (i == broken) for (int k = 0; k < 4; k++) s.onGround(u + 1, side * (width[i] - k), GIANT_BONE.get().defaultBlockState()
                    .setValue(RotatedPillarBlock.AXIS, s.forward.getClockWise().getAxis()));
        }
        int prev = 1;
        for (int u = -8; u <= 8; u++) {
            // the spine follows the ribs' tops and sags to the ground at both ends
            int i = Math.clamp((u + 6 + 1) / 3, 0, 4);
            int y = u < -6 ? height[0] + (u + 6) * 2 : u > 6 ? height[4] - (u - 6) * 3 : height[i];
            for (int k = Math.min(y, prev); k <= Math.max(y, prev); k++) s.bone(u, k, 0, 'u');
            prev = y;
            if (u % 2 == 0 && u > -7 && u < 7) s.bone(u, y + 1, 0, 'y');
        }
        s.chest(-7, 0, 2);
        s.onGround(2, -2, Mechanical.BONE_PILE.get().defaultBlockState());
        s.onGround(-3, 1, Mechanical.BONE_PILE.get().defaultBlockState());
        s.overgrow(8, 70);
    }

    /** A skull sunk to the cheekbones: the mouth is the door, the eyes are windows. */
    private static void skull(Site s) {
        for (int u = -6; u <= 6; u++) {
            for (int v = -5; v <= 5; v++) {
                for (int y = -2; y <= 8; y++) {
                    double outer = sq(u / 6.3) + sq(v / 5.3) + sq((y - 1) / 7.2), inner = sq(u / 4.8) + sq(v / 3.8) + sq((y - 1) / 5.7);
                    if (outer > 1) continue;
                    if (inner > 1) s.bone(u, y, v, y > 5 ? 'u' : 'y');
                    else if (y >= 0) s.set(u, y, v, Blocks.AIR.defaultBlockState());
                    else s.set(u, y, v, Blocks.COARSE_DIRT.defaultBlockState());
                }
                if (sq(u / 4.8) + sq(v / 3.8) <= 1) s.foot(u, -1, v, Blocks.COARSE_DIRT.defaultBlockState());
            }
        }
        for (int u = 3; u <= 7; u++) {
            for (int y = 0; y <= 2; y++) for (int v = -1; v <= 1; v++) s.set(u, y, v, Blocks.AIR.defaultBlockState()); // mouth
            for (int v : new int[] {-3, -2, 2, 3}) for (int y = 3; y <= 4; y++) if (u < 7) s.set(u, y, v, Blocks.AIR.defaultBlockState()); // eyes
        }
        s.set(6, 3, 0, Blocks.AIR.defaultBlockState()); // nose
        s.set(5, 3, 0, Blocks.AIR.defaultBlockState());
        for (int v = -2; v <= 2; v += 4) for (int y = 0; y <= 1; y++) s.bone(6, y, v, 'y'); // tusks
        for (int v = -1; v <= 1; v += 2) s.bone(6, 2, v, 'y'); // fangs
        // horns curling up and forward
        for (int dir : new int[] {-1, 1}) {
            int[][] horn = {{0, 5, 5}, {0, 5, 6}, {0, 6, 6}, {1, 6, 7}, {1, 7, 7}, {2, 8, 7}, {3, 8, 7}, {3, 9, 7}, {4, 10, 7}};
            for (int[] h : horn) s.bone(h[0], h[1], h[2] * dir, 'y');
        }
        s.chest(-3, 0, 0);
        s.set(-3, 0, -2, Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.CANDLES, 3)
                .setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
        s.set(-2, 0, 2, Mechanical.BONE_PILE.get().defaultBlockState());
        s.overgrow(9, 70);
    }

    /** Seven giant stones in a ring, two of them bridged by a lintel, round a low table with what was left there. */
    private static void stones(Site s) {
        for (int i = 0; i < 7; i++) {
            double a = i * Math.PI * 2 / 7;
            int u = (int) Math.round(Math.cos(a) * 7.5), v = (int) Math.round(Math.sin(a) * 7.5);
            int height = i == 3 || i == 4 ? 7 : 4 + s.random.nextInt(4);
            for (int du = 0; du <= 1; du++) {
                for (int dv = 0; dv <= 1; dv++) {
                    // one corner stops short, so the top is rough and not a box
                    int top = du == 1 && dv == 1 ? height - 2 : i == 3 || i == 4 ? height : height - s.random.nextInt(2);
                    s.foot(u + du, 0, v + dv, Blocks.TUFF.defaultBlockState());
                    for (int y = 0; y < top; y++) s.set(u + du, y, v + dv, stone(s, y));
                }
            }
            s.set(u + (u > 0 ? 0 : 1), 2, v + (v > 0 ? 0 : 1), Blocks.CHISELED_TUFF.defaultBlockState()); // the mark faces inward
        }
        // the lintel from stone 3 to stone 4
        int u3 = (int) Math.round(Math.cos(3 * Math.PI * 2 / 7) * 7.5), v3 = (int) Math.round(Math.sin(3 * Math.PI * 2 / 7) * 7.5);
        for (int v = -v3; v <= v3 + 1; v++) for (int du = 0; du <= 1; du++) s.set(u3 + du, 7, v, stone(s, 7));
        for (int u = -1; u <= 1; u++) {
            for (int v = -1; v <= 1; v++) {
                s.foot(u, 0, v, Blocks.TUFF.defaultBlockState());
                s.set(u, 0, v, (u == 0 && v == 0 ? Blocks.CHISELED_TUFF_BRICKS : Blocks.TUFF_BRICK_SLAB).defaultBlockState());
            }
        }
        s.chest(0, 1, 0);
        s.overgrow(9, 80);
    }

    private static BlockState stone(Site s, int y) {
        if (s.green(y)) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
        return (s.random.nextInt(4) == 0 ? Blocks.ANDESITE : Blocks.TUFF).defaultBlockState();
    }

    /** A greatsword driven into the earth and left leaning. */
    private static void sword(Site s) {
        for (int y = -2; y <= 9; y++) {
            int u = y / 4;
            for (int v = -2; v <= 2; v++) {
                if (Math.abs(v) == 2 && y > 1 && y < 9 && s.random.nextInt(5) == 0) continue; // notches in the edge
                s.rust(u, y, v);
                if (y > -2 && y % 4 == 0) s.rust(u - 1, y, v); // keeps the leaning blade joined
            }
        }
        for (int v = -5; v <= 5; v++) s.rust(2, 10, v);
        s.rust(2, 9, -5);
        s.rust(2, 9, 5);
        for (int y = 11; y <= 14; y++) s.set(y >= 12 ? 3 : 2, y, 0, Blocks.DARK_OAK_LOG.defaultBlockState());
        s.set(2, 12, 0, Blocks.DARK_OAK_LOG.defaultBlockState());
        for (int u = 3; u <= 4; u++) for (int v = -1; v <= 1; v++) s.rust(u, 15, v);
        s.rust(3, 16, 0);
        for (int v = -2; v <= 2; v++) s.foot(0, -2, v, RUSTED_IRON.get().defaultBlockState());
        s.chest(-2, 0, 0);
        s.overgrow(5, 45);
    }

    /** A battle axe, its head bitten into the ground and the haft standing out at a slant. */
    private static void axe(Site s) {
        // the blade: a half moon below and behind the socket, two thick
        for (int du = -5; du <= 1; du++) {
            for (int y = -2; y <= 6; y++) {
                double d = Math.hypot(du, y - 2);
                if (d > 4.6 || du < -1 && d < 1.5) continue;
                for (int v = 0; v <= 1; v++) s.rust(du - 2, y, v);
            }
        }
        for (int i = 0; i <= 11; i++) {
            BlockState haft = Blocks.DARK_OAK_LOG.defaultBlockState();
            for (int v = 0; v <= 1; v++) {
                s.set(-2 + i, 2 + i * 2 / 3, v, haft);
                s.set(-2 + i + 1, 2 + i * 2 / 3, v, haft);
            }
        }
        for (int v = 0; v <= 1; v++) s.rust(10, 10, v);
        s.chest(2, 0, -2);
        s.overgrow(7, 50);
    }

    /** A war helm big as a hut, sunk to the brow, with room to crouch inside. */
    private static void helmet(Site s) {
        for (int u = -5; u <= 5; u++) {
            for (int v = -5; v <= 5; v++) {
                for (int y = -1; y <= 6; y++) {
                    double outer = sq(u / 5.3) + sq(v / 5.3) + sq(y / 6.3);
                    if (outer > 1) continue;
                    if (sq(u / 4.0) + sq(v / 4.0) + sq(y / 5.0) > 1) s.rust(u, y, v);
                    else if (y >= 0) s.set(u, y, v, Blocks.AIR.defaultBlockState());
                }
            }
        }
        // the face opening with its nose guard
        for (int u = 3; u <= 5; u++) for (int v = -2; v <= 2; v++) for (int y = 0; y <= 2; y++) if (v != 0) s.set(u, y, v, Blocks.AIR.defaultBlockState());
        for (int u = -5; u <= 5; u++) s.rust(u, (int) Math.round(6 * Math.sqrt(1 - sq(u / 5.3))) + 1, 0); // crest
        for (int dir : new int[] {-1, 1}) {
            int[][] horn = {{3, 5}, {3, 6},{3, 7}, {4, 7}, {5, 7}, {5, 8}, {6, 8}, {7, 8}};
            for (int[] h : horn) s.bone(0, h[0], h[1] * dir, 'y');
        }
        if (s.random.nextInt(3) == 0) s.chest(-2, 0, 0);
        else s.onGround(-2, 0, Mechanical.BONE_PILE.get().defaultBlockState());
        s.overgrow(7, 55);
    }

    /** What the pieces are made of (the test counts them). */
    static boolean blocksMade(BlockState s) {
        return s.is(GIANT_BONE.get()) || s.is(MOSSY_GIANT_BONE.get()) || s.is(RUSTED_IRON.get()) || s.is(OVERGROWN_RUSTED_IRON.get())
                || s.is(Blocks.TUFF) || s.is(Blocks.ANDESITE) || s.is(Blocks.MOSSY_COBBLESTONE);
    }

    private static double sq(double x) {
        return x * x;
    }
}
