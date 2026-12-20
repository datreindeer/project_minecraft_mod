package com.mechanical.worldgen.fun;

import com.mechanical.Mechanical;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HangingMossBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Troll Wood (docs/fun-biomes-plan.md step 2): crooked, leaning trees, mossy boulders and rock stacks (some shaped
 * like a troll sitting), and hollows under boulders with a little loot. Placement: scripts/fun/troll_wood.py.
 * {@code /place feature mechanical:troll_wood_trees | troll_wood_rocks | troll_wood_hollow} by hand.
 */
public enum TrollWood implements Feature {
    TREE("troll_wood_tree"), ROCKS("troll_wood_rocks"), HOLLOW("troll_hollow");

    private static final DeferredRegister<MapCodec<? extends Feature>> FEATURE_TYPES =
            DeferredRegister.create(Registries.FEATURE_TYPE, Mechanical.MODID);
    static final ResourceKey<net.minecraft.world.level.storage.loot.LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE,
            Identifier.fromNamespaceAndPath(Mechanical.MODID, "chests/troll_hollow"));

    static {
        for (TrollWood f : values()) FEATURE_TYPES.register(f.id, f::codec);
    }

    private final String id;
    private final MapCodec<TrollWood> codec;

    TrollWood(String id) {
        this.id = id;
        this.codec = MapCodec.unit(this);
    }

    public static void init(IEventBus bus) {
        FEATURE_TYPES.register(bus);
    }

    @Override
    public MapCodec<TrollWood> codec() {
        return codec;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (this == TREE) return tree(level, random, origin);
        // the big pieces start from the middle of the chunk, so they stay inside what a feature may write to
        BlockPos c = surface(level, (origin.getX() & ~15) + 8, (origin.getZ() & ~15) + 8);
        return this == ROCKS ? rocks(level, random, c) : hollow(level, random, c);
    }

    // ------------------------------------------------------------------ crooked trees

    private static boolean tree(WorldGenLevel level, RandomSource random, BlockPos base) {
        // soil two deep: not on top of a boulder
        if (!level.getBlockState(base.below()).is(BlockTags.SUBSTRATE_OVERWORLD) || !level.getBlockState(base.below(2)).is(BlockTags.SUBSTRATE_OVERWORLD)
                || !open(level.getBlockState(base)) || !open(level.getBlockState(base.above(3)))) return false;
        int height = 6 + random.nextInt(5);
        Direction lean = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        boolean thick = random.nextInt(3) == 0;
        BlockPos.MutableBlockPos p = base.mutable();
        BlockPos[] trunk = new BlockPos[height];
        for (int y = 0; y < height; y++) {
            trunk[y] = p.immutable();
            log(level, p, Direction.Axis.Y);
            if (thick && y < height / 2) log(level, p.relative(lean.getClockWise()), Direction.Axis.Y);
            // it leans, and now and then crooks back on itself
            if (y > 1 && random.nextInt(5) < 2) {
                Direction step = random.nextInt(4) == 0 ? lean.getOpposite() : random.nextInt(4) == 0 ? lean.getClockWise() : lean;
                p.move(step);
                log(level, p, step.getAxis());
            }
            p.move(Direction.UP);
        }
        // knots and gnarls
        for (int i = 0; i < 3; i++) {
            BlockPos at = trunk[random.nextInt(height - 2)].relative(Direction.Plane.HORIZONTAL.getRandomDirection(random));
            if (open(level.getBlockState(at))) level.setBlock(at, Blocks.DARK_OAK_WOOD.defaultBlockState(), 2);
        }
        // roots flaring out over the ground
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (random.nextInt(4) == 0) continue;
            BlockPos at = base.relative(d);
            if (thick && d == lean.getClockWise()) at = at.relative(d);
            for (int i = 0, n = 1 + random.nextInt(3); i < n; i++) {
                if (!open(level.getBlockState(at))) break;
                if (open(level.getBlockState(at.below()))) at = at.below();
                level.setBlock(at, (i == 0 && random.nextBoolean() ? Blocks.DARK_OAK_WOOD : Blocks.MANGROVE_ROOTS).defaultBlockState(), 2);
                at = at.relative(random.nextInt(3) == 0 ? d.getClockWise() : d);
            }
        }
        // crooked branches with flat tufts of leaves; a bare snag or two lower down
        Direction d = lean;
        for (int i = 0, n = 3 + random.nextInt(3); i < n; i++) {
            d = d.getClockWise();
            branch(level, random, trunk[height / 2 + random.nextInt(height - height / 2)], d, 2 + random.nextInt(3), true);
        }
        if (random.nextBoolean()) branch(level, random, trunk[2 + random.nextInt(2)], d.getOpposite(), 2, false);
        leaves(level, random, trunk[height - 1].above(), 3);
        return true;
    }

    private static void branch(WorldGenLevel level, RandomSource random, BlockPos from, Direction d, int length, boolean leafy) {
        BlockPos at = from;
        for (int i = 0; i < length; i++) {
            at = at.relative(d);
            log(level, at, d.getAxis());
            if (random.nextInt(3) == 0) {
                at = at.above();
                log(level, at, Direction.Axis.Y);
            } else if (random.nextInt(4) == 0) {
                at = at.relative(d.getClockWise());
                log(level, at, d.getClockWise().getAxis());
            }
        }
        if (leafy) leaves(level, random, at.above(), 2);
    }

    /** A flat, ragged tuft with beards of hanging moss under it. */
    private static void leaves(WorldGenLevel level, RandomSource random, BlockPos c, int r) {
        BlockState leaf = Blocks.DARK_OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                for (int y = -1; y <= 1; y++) {
                    double dist = (x * x + z * z) / (double) (r * r) + y * y * 0.6;
                    BlockPos p = c.offset(x, y, z);
                    if (dist <= 1.1 + random.nextFloat() * 0.5 && level.getBlockState(p).isAir()) level.setBlock(p, leaf, 2);
                }
            }
        }
        for (int i = 0; i < r; i++) {
            BlockPos p = c.offset(random.nextInt(2 * r + 1) - r, -2, random.nextInt(2 * r + 1) - r);
            if (!level.getBlockState(p.above()).is(Blocks.DARK_OAK_LEAVES) || !level.getBlockState(p).isAir()) continue;
            boolean two = random.nextBoolean() && level.getBlockState(p.below()).isAir();
            level.setBlock(p, Blocks.PALE_HANGING_MOSS.defaultBlockState().setValue(HangingMossBlock.TIP, !two), 2);
            if (two) level.setBlock(p.below(), Blocks.PALE_HANGING_MOSS.defaultBlockState(), 2);
        }
    }

    private static void log(WorldGenLevel level, BlockPos p, Direction.Axis axis) {
        if (open(level.getBlockState(p))) level.setBlock(p, Blocks.DARK_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis), 2);
    }

    // ------------------------------------------------------------------ boulders, stacks, stone trolls

    private static boolean rocks(WorldGenLevel level, RandomSource random, BlockPos c) {
        c = c.offset(random.nextInt(7) - 3, 0, random.nextInt(7) - 3);
        c = surface(level, c.getX(), c.getZ());
        if (!firm(level, c, 4, 3)) return false;
        int kind = random.nextInt(4);
        if (kind == 0) troll(level, random, c, Direction.Plane.HORIZONTAL.getRandomDirection(random));
        else if (kind == 1) {
            // a stack of stones, each smaller than the one under it
            double r = 2.6 + random.nextDouble();
            BlockPos at = c;
            for (int i = 0, n = 3 + random.nextInt(2); i < n && r > 0.8; i++, r *= 0.7) {
                double ry = Math.max(1, r * 0.6);
                blob(level, random, at, r, ry, r);
                at = at.offset(random.nextInt(3) - 1, (int) Math.round(ry + ry * 0.6), random.nextInt(3) - 1);
            }
        } else {
            double r = 2.2 + random.nextDouble() * 2;
            blob(level, random, c, r, r * 0.8, r * (0.7 + random.nextDouble() * 0.4));
            for (int i = 0; i < 2; i++) {
                BlockPos at = surface(level, c.getX() + random.nextInt(11) - 5, c.getZ() + random.nextInt(11) - 5);
                blob(level, random, at, 1.2 + random.nextDouble(), 1.2, 1.2 + random.nextDouble());
            }
        }
        return true;
    }

    /** A troll that sat down so long ago it is nearly all rock: knees up, arms on them, a heavy head with a long nose. */
    private static void troll(WorldGenLevel level, RandomSource random, BlockPos c, Direction f) {
        Direction side = f.getClockWise();
        rock(level, random, c.above(2), 2.8, 3.6, 2.4, 0.08F, 0.66F); // the hunched back
        for (int s : new int[] {-1, 1}) {
            rock(level, random, c.relative(f, 4).relative(side, 2 * s).above(1), 1.1, 2.4, 1.1, 0.05F, 0.6F); // shins, knees up
            for (int i = 1; i <= 3; i++) rock(level, random, c.relative(f, i).relative(side, 2 * s), 1, 1, 1, 0.05F, 0.6F); // thighs
            // long arms from the shoulders down to rest on the knees
            for (int i = 0; i <= 4; i++) rock(level, random, c.relative(f, i).relative(side, 3 * s).above(5 - i / 2), 1, 1, 1, 0.05F, 0.4F);
        }
        BlockPos head = c.relative(f).above(7);
        rock(level, random, head, 2.2, 2, 2.2, 0.05F, 0.2F);
        BlockState stone = Blocks.ANDESITE.defaultBlockState();
        // brow, nose and two hollow eyes on the face
        BlockPos face = head.relative(f, 2);
        for (int s = -1; s <= 1; s++) level.setBlock(face.above().relative(side, s), Blocks.MOSSY_COBBLESTONE.defaultBlockState(), 2);
        level.setBlock(face, stone, 2);
        level.setBlock(face.below(), stone, 2);
        level.setBlock(face.relative(f), stone, 2);
        level.setBlock(face.relative(f).below(), stone, 2);
        for (int s : new int[] {-1, 1}) level.setBlock(face.relative(side, s), Blocks.BLACKSTONE.defaultBlockState(), 2);
        BlockPos crown = head.above(3);
        for (int i = 0; i < 6; i++) {
            BlockPos p = crown.offset(random.nextInt(3) - 1, 0, random.nextInt(3) - 1);
            while (p.getY() > head.getY() && level.getBlockState(p.below()).isAir()) p = p.below();
            plant(level, p, Blocks.FERN); // a tuft of troll hair
        }
    }

    /** A rounded, lumpy rock, mossed over on top. */
    private static void blob(WorldGenLevel level, RandomSource random, BlockPos c, double rx, double ry, double rz) {
        rock(level, random, c, rx, ry, rz, 0.3F, 0.66F);
    }

    /** {@code rough} is how ragged the outline is; {@code moss} is the share of tops mossed over. */
    private static void rock(WorldGenLevel level, RandomSource random, BlockPos c, double rx, double ry, double rz, float rough, float moss) {
        int ix = (int) Math.ceil(rx), iy = (int) Math.ceil(ry), iz = (int) Math.ceil(rz);
        for (int x = -ix; x <= ix; x++) {
            for (int z = -iz; z <= iz; z++) {
                for (int y = -iy; y <= iy; y++) {
                    if (x * x / (rx * rx) + y * y / (ry * ry) + z * z / (rz * rz) > 1.0 + random.nextFloat() * rough) continue;
                    BlockPos p = c.offset(x, y, z);
                    level.setBlock(p, stone(random), 2);
                }
            }
        }
        for (int x = -ix; x <= ix; x++) {
            for (int z = -iz; z <= iz; z++) {
                for (int y = iy + 1; y >= -iy; y--) {
                    BlockPos p = c.offset(x, y, z);
                    if (!rock(level.getBlockState(p)) || !open(level.getBlockState(p.above()))) continue;
                    if (random.nextFloat() < moss) {
                        level.setBlock(p, Blocks.MOSS_BLOCK.defaultBlockState(), 2);
                        if (random.nextInt(3) == 0) plant(level, p.above(), random.nextInt(4) == 0 ? Blocks.FERN : Blocks.MOSS_CARPET);
                    }
                    break;
                }
            }
        }
    }

    private static BlockState stone(RandomSource random) {
        return (switch (random.nextInt(8)) {
            case 0, 1 -> Blocks.MOSSY_COBBLESTONE;
            case 2 -> Blocks.COBBLESTONE;
            case 3, 4 -> Blocks.ANDESITE;
            default -> Blocks.STONE;
        }).defaultBlockState();
    }

    private static boolean rock(BlockState s) {
        return s.is(Blocks.STONE) || s.is(Blocks.ANDESITE) || s.is(Blocks.COBBLESTONE) || s.is(Blocks.MOSSY_COBBLESTONE);
    }

    // ------------------------------------------------------------------ hollows under boulders

    /** A rock mound with a low mouth on one side and steps down to a small chamber: a troll's hoard. */
    private static boolean hollow(WorldGenLevel level, RandomSource random, BlockPos c) {
        if (!firm(level, c, 6, 2)) return false;
        Direction f = Direction.Plane.HORIZONTAL.getRandomDirection(random), side = f.getClockWise();
        BlockPos back = c.relative(f, -1);
        blob(level, random, back, 4.8, 4.2, 4.8);
        blob(level, random, back.relative(f, 3).above(3), 2.6, 2, 2.6); // the boulder over the mouth
        BlockState earth = Blocks.COARSE_DIRT.defaultBlockState(), air = Blocks.CAVE_AIR.defaultBlockState();
        // the chamber, floor two below the ground outside
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                if (Math.abs(x) == 2 && Math.abs(z) == 2) continue;
                BlockPos floor = back.offset(x, -3, z);
                level.setBlock(floor, random.nextInt(3) == 0 ? Blocks.MOSS_BLOCK.defaultBlockState() : earth, 2);
                for (int y = 1; y <= 3; y++) level.setBlock(floor.above(y), air, 2);
            }
        }
        // the way out, rising a step at a time; gravel, so no tree takes root in the mouth
        for (int d = 2; d <= 7; d++) {
            int rise = d <= 2 ? 0 : d <= 4 ? 1 : 2;
            for (int s = 0; s <= 1; s++) {
                BlockPos floor = back.relative(f, d).relative(side, s).offset(0, -3 + rise, 0);
                level.setBlock(floor, Blocks.GRAVEL.defaultBlockState(), 2);
                for (int y = 1; y <= 3; y++) level.setBlock(floor.above(y), air, 2);
            }
        }
        BlockPos barrel = back.relative(f, -2).below(2);
        level.setBlock(barrel, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP), 2);
        RandomizableContainer.setBlockEntityLootTable(level, random, barrel, LOOT);
        Block bones = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, "bone_pile"));
        plant(level, barrel.relative(side), bones);
        plant(level, barrel.relative(side, -1), Blocks.BROWN_MUSHROOM);
        plant(level, back.relative(f).relative(side, -2).below(2), Blocks.RED_MUSHROOM);
        level.setBlock(back.relative(f, -2).relative(side, -1), Blocks.COBWEB.defaultBlockState(), 2);
        // a faint glow from the roof, so whoever peers in sees there is something there
        for (BlockPos p : new BlockPos[] {back, back.relative(f, -1).relative(side), back.relative(f).relative(side, -1)}) {
            if (level.getBlockState(p.above()).isFaceSturdy(level, p.above(), Direction.DOWN))
                level.setBlock(p, Blocks.GLOW_LICHEN.defaultBlockState().setValue(BlockStateProperties.UP, true), 2);
        }
        return true;
    }

    // ------------------------------------------------------------------ helpers

    private static void plant(WorldGenLevel level, BlockPos p, Block block) {
        if (level.getBlockState(p).isAir() && block.defaultBlockState().canSurvive(level, p)) level.setBlock(p, block.defaultBlockState(), 2);
    }

    private static boolean open(BlockState s) {
        return s.isAir() || s.canBeReplaced() && s.getFluidState().isEmpty() || s.is(BlockTags.LEAVES);
    }

    /** Dry, natural ground within tol of c at the corners, edges and middle of the square of radius r. */
    private static boolean firm(WorldGenLevel level, BlockPos c, int r, int tol) {
        for (int x = -r; x <= r; x += r) {
            for (int z = -r; z <= r; z += r) {
                BlockPos top = surface(level, c.getX() + x, c.getZ() + z);
                BlockState ground = level.getBlockState(top.below());
                if (Math.abs(top.getY() - c.getY()) > tol || !level.getFluidState(top).isEmpty() || !ground.getFluidState().isEmpty()
                        || !(ground.is(BlockTags.SUBSTRATE_OVERWORLD) || ground.is(BlockTags.BASE_STONE_OVERWORLD))) return false;
            }
        }
        return true;
    }

    /** First free block above solid ground (as worldgen/StoneAgeFeature.surface). */
    private static BlockPos surface(WorldGenLevel level, int x, int z) {
        var type = level.getChunk(x >> 4, z >> 4) instanceof LevelChunk ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.OCEAN_FLOOR_WG;
        return new BlockPos(x, level.getHeight(type, x, z), z);
    }
}
