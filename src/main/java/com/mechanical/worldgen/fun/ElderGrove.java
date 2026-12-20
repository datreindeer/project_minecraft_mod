package com.mechanical.worldgen.fun;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntBinaryOperator;

import com.mechanical.Birds;
import com.mechanical.Mechanical;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Elder Grove's ancient giants (/locate structure mechanical:elder_tree): a trunk 9-11 wide on buttress roots, a
 * spiral stair of bark ledges up to a collar of limbs broad enough to walk, a crown above, a nest (now and then with a
 * chest) out on a limb. Like the Ancient Oak, one piece holds seed and foot and every chunk draws its slice of the tree.
 * The bark is not in #logs, so an axe never fells a giant; it is mined block by block. Data: scripts/gen_fun_elder_grove.py.
 */
public final class ElderGrove {
    public static final DeferredBlock<RotatedPillarBlock> BARK = bark("elder_bark", MapColor.PODZOL);
    public static final DeferredBlock<RotatedPillarBlock> MOSSY_BARK = bark("mossy_elder_bark", MapColor.COLOR_GREEN);
    public static final ResourceKey<LootTable> NEST_LOOT = ResourceKey.create(Registries.LOOT_TABLE,
            Identifier.fromNamespaceAndPath(Mechanical.MODID, "chests/elder_nest"));

    private static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, Mechanical.MODID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, Mechanical.MODID);
    private static final StructurePieceType.ContextlessType PIECE = Piece::new;

    static {
        Mechanical.ITEMS.registerSimpleBlockItem("elder_bark", BARK);
        Mechanical.ITEMS.registerSimpleBlockItem("mossy_elder_bark", MOSSY_BARK);
        TYPES.register("elder_tree", () -> Tree.TYPE);
        PIECES.register("elder_tree", () -> PIECE);
    }

    private static DeferredBlock<RotatedPillarBlock> bark(String name, MapColor color) {
        return Mechanical.BLOCKS.registerBlock(name, RotatedPillarBlock::new,
                p -> p.mapColor(color).strength(2.5F).sound(SoundType.WOOD));
    }

    public static void init(IEventBus bus) {
        TYPES.register(bus);
        PIECES.register(bus);
    }

    public static final class Tree extends Structure {
        static final MapCodec<Tree> CODEC = simpleCodec(Tree::new);
        private static final StructureType<Tree> TYPE = () -> CODEC;

        Tree(StructureSettings settings) {
            super(settings);
        }

        @Override
        public StructureType<?> type() {
            return TYPE;
        }

        @Override
        public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
            if (!context.couldValidBiomeExistOnTopOfChunkCenter()) return Optional.empty();
            ChunkPos chunk = context.chunkPos();
            int x = chunk.getMiddleBlockX(), z = chunk.getMiddleBlockZ();
            ChunkGenerator gen = context.chunkGenerator();
            int g = gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
            // dry and fairly level under the trunk and roots
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4;
                int px = x + (int) Math.round(Math.cos(a) * 9), pz = z + (int) Math.round(Math.sin(a) * 9);
                int floor = gen.getBaseHeight(px, pz, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
                int surface = gen.getBaseHeight(px, pz, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
                if (floor != surface || Math.abs(floor - g) > 6) return Optional.empty();
            }
            long seed = context.random().nextLong();
            BlockPos foot = new BlockPos(x, g, z);
            return Optional.of(new GenerationStub(foot, builder -> builder.addPiece(new Piece(seed, foot))));
        }
    }

    static final class Piece extends StructurePiece {
        private static final int RADIUS = 32, HEIGHT = 60;
        private final long seed;
        private final BlockPos foot;

        Piece(long seed, BlockPos foot) {
            super(PIECE, 0, new BoundingBox(foot.getX() - RADIUS, foot.getY() - 10, foot.getZ() - RADIUS,
                    foot.getX() + RADIUS, foot.getY() + HEIGHT, foot.getZ() + RADIUS));
            this.seed = seed;
            this.foot = foot;
        }

        Piece(CompoundTag tag) {
            super(PIECE, tag);
            seed = tag.getLongOr("seed", 0);
            foot = BlockPos.of(tag.getLongOr("foot", 0));
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putLong("seed", seed);
            tag.putLong("foot", foot.asLong());
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                BoundingBox box, ChunkPos chunkPos, BlockPos referencePos) {
            RandomState rs = level.getLevel().getChunkSource().randomState();
            Shape shape = Shape.get(seed, foot, (x, z) -> generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, rs));
            shape.ground.forEach((p, s) -> {
                if (box.isInside(p) && level.getBlockState(p).is(BlockTags.DIRT)) level.setBlock(p, s, 2);
            });
            shape.solid.forEach((p, s) -> {
                if (box.isInside(p)) level.setBlock(p, s, 2);
            });
            shape.soft.forEach((p, s) -> {
                if (!box.isInside(p)) return;
                BlockState old = level.getBlockState(p);
                if (old.isAir() || old.canBeReplaced() && old.getFluidState().isEmpty()) level.setBlock(p, s, 2);
            });
            if (shape.chest != null && box.isInside(shape.chest)
                    && level.getBlockEntity(shape.chest) instanceof RandomizableContainerBlockEntity chest)
                chest.setLootTable(NEST_LOOT, random.nextLong());
        }
    }

    /** The whole tree as block placements, computed from the seed, the foot and the ground height alone. */
    static final class Shape {
        private static final Map<Long, Shape> CACHE = new LinkedHashMap<>(16, 0.75F, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, Shape> eldest) {
                return size() > 8;
            }
        };

        static synchronized Shape get(long seed, BlockPos foot, IntBinaryOperator ground) {
            return CACHE.computeIfAbsent(seed ^ foot.asLong() * 31, k -> new Shape(seed, foot, ground));
        }

        /** Set as they are; with any terrain or plant in the way. */
        final Map<BlockPos, BlockState> solid = new HashMap<>();
        /** Only into air and plants: leaves, vines, carpets. */
        final Map<BlockPos, BlockState> soft = new HashMap<>();
        /** Swapped for the dirt under the tree. */
        final Map<BlockPos, BlockState> ground = new HashMap<>();
        /** The spiral stair, bottom step first: one cell (the outer middle) per height. For the test. */
        final BlockPos[] stair;
        final double trunkRadius;
        BlockPos chest;

        private final RandomSource rnd;
        private final int x0, z0, g;
        private final IntBinaryOperator groundFn;
        private final Map<Long, Integer> groundCache = new HashMap<>();
        private final Set<BlockPos> wood = new HashSet<>(), walk = new HashSet<>(), air = new HashSet<>(), leaves = new HashSet<>();
        /** Height of the limb collar above the foot. */
        final int top;
        private final double ph1, ph2;

        private Shape(long seed, BlockPos foot, IntBinaryOperator groundFn) {
            rnd = RandomSource.create(seed);
            x0 = foot.getX();
            g = foot.getY();
            z0 = foot.getZ();
            this.groundFn = groundFn;
            trunkRadius = 4.6 + rnd.nextDouble() * 0.9;
            top = 22 + rnd.nextInt(5);
            ph1 = rnd.nextDouble() * 6.3;
            ph2 = rnd.nextDouble() * 6.3;
            stair = new BlockPos[top + 1];

            trunk();
            roots();
            double end = stair();
            limbs(end);
            crown();
            emit();
            floor();
        }

        private int ground(int x, int z) {
            return groundCache.computeIfAbsent(BlockPos.asLong(x, 0, z), k -> groundFn.applyAsInt(x, z));
        }

        double radius(int y) {
            return y <= top ? trunkRadius - 1.2 * Math.max(0, y) / top : Math.max(1.5, trunkRadius - 1.2 - (y - top) * 0.14);
        }

        private BlockPos at(double r, double angle, int y) {
            return new BlockPos(x0 + Mth.floor(0.5 + Math.cos(angle) * r), g + y, z0 + Mth.floor(0.5 + Math.sin(angle) * r));
        }

        private void trunk() {
            for (int y = -7; y <= top + 15; y++)
                for (int dx = -7; dx <= 7; dx++)
                    for (int dz = -7; dz <= 7; dz++) {
                        double th = Math.atan2(dz, dx);
                        double r = radius(y) * (1 + 0.04 * Math.sin(5 * th + ph1) + 0.03 * Math.sin(9 * th + ph2));
                        if (Math.hypot(dx, dz) <= r) wood.add(new BlockPos(x0 + dx, g + y, z0 + dz));
                    }
        }

        /** Buttress fins that drop steeply from the trunk and run out into the ground. */
        private void roots() {
            int n = 6 + rnd.nextInt(2);
            double base = rnd.nextDouble() * 6.3;
            for (int i = 0; i < n; i++) {
                double a = base + i * Math.PI * 2 / n + (rnd.nextDouble() - 0.5) * 0.3;
                double len = 7 + rnd.nextInt(4), height = 7 + rnd.nextInt(3), bend = (rnd.nextDouble() - 0.5) * 0.5;
                for (double d = -1; d <= len; d += 0.4) {
                    double f = Math.max(0, d / len), angle = a + bend * f * f;
                    BlockPos c = at(trunkRadius + d, angle, 0);
                    int gr = ground(c.getX(), c.getZ()), h = (int) Math.round(height * (1 - f) * (1 - f));
                    for (int y = gr - 3; y <= gr + Math.min(h, (int) height); y++) {
                        wood.add(new BlockPos(c.getX(), y, c.getZ()));
                        if (f < 0.35) wood.add(at(trunkRadius + d, angle + 0.8 / (trunkRadius + d), y - g));
                    }
                }
            }
        }

        /** Ledges two wide, one block up every two blocks round the trunk. Returns the angle of the top step. */
        private double stair() {
            double angle = rnd.nextDouble() * 6.3;
            for (int y = 0; y <= top; y++) {
                double r = radius(y), turn = 2 / (r + 1.3);
                stair[y] = at(r + 1.4, angle, y);
                for (int dx = -9; dx <= 9; dx++)
                    for (int dz = -9; dz <= 9; dz++) {
                        double d = Math.hypot(dx, dz);
                        if (d > r + 2.4 || d < r - 0.8) continue;
                        if (Math.abs(Mth.wrapDegrees(Math.toDegrees(Math.atan2(dz, dx) - angle))) > Math.toDegrees(turn) * 0.75) continue;
                        BlockPos p = new BlockPos(x0 + dx, g + y, z0 + dz);
                        walk.add(p);
                        if (d < r + 1.2) walk.add(p.below()); // the bracket under it
                    }
                if (y < top) angle += turn;
            }
            headroom(walk);
            return angle;
        }

        private void headroom(Set<BlockPos> floor) {
            for (BlockPos p : floor)
                for (int i = 1; i <= 3; i++) {
                    BlockPos q = p.above(i);
                    // never into the trunk
                    if (Math.hypot(q.getX() - x0, q.getZ() - z0) > radius(q.getY() - g) - 0.8) air.add(q);
                }
        }

        /** The collar and the walking limbs that leave it, all clear of the stairwell behind the top step. */
        private void limbs(double stairEnd) {
            Set<BlockPos> deck = new HashSet<>();
            double r = radius(top);
            for (int dx = -9; dx <= 9; dx++)
                for (int dz = -9; dz <= 9; dz++)
                    if (Math.hypot(dx, dz) <= r + 2.6) deck.add(new BlockPos(x0 + dx, g + top, z0 + dz));

            boolean treasure = rnd.nextInt(3) == 0;
            for (int i = 0; i < 5; i++) {
                double a = stairEnd + 0.5 + i * (Math.PI * 2 - 1.5) / 4;
                double len = 13 + rnd.nextInt(5), rise = 0.08 + rnd.nextDouble() * 0.16, bend = (rnd.nextDouble() - 0.5) * 0.7;
                Vec3 end = null;
                for (double s = 0; s <= len; s += 0.4) {
                    double f = s / len, angle = a + bend * f * f, w = 1.8 - 0.8 * f;
                    double cx = x0 + 0.5 + Math.cos(angle) * (r - 1 + s), cz = z0 + 0.5 + Math.sin(angle) * (r - 1 + s);
                    end = new Vec3(cx, g + top + Math.floor(s * rise), cz);
                    disc(deck, end, w);
                    disc(wood, end.add(0, -1, 0), w - 0.5);
                }
                BlockPos tip = BlockPos.containing(end);
                // leaves past the tip and above it, never where someone walks
                cluster(end.add(Math.cos(a) * 3, 3, Math.sin(a) * 3), 5.5);
                cluster(end.add(Math.cos(a) * 2, 6, Math.sin(a) * 2), 4);
                // boughs higher up between the limb ends and the crown, so the canopy closes
                cluster(new Vec3(x0 + 0.5 + Math.cos(a + 0.3) * 11, g + top + 10, z0 + 0.5 + Math.sin(a + 0.3) * 11), 5.5);
                if (i == 0 && treasure) nest(deck, end, a);
                else if (i == 2 || rnd.nextInt(4) == 0) soft.put(tip.above(), Birds.BIRD_NEST.get().defaultBlockState());
            }
            deck.removeAll(air); // the stairwell
            headroom(deck);
            walk.addAll(deck);
        }

        /** A great nest of twigs at a limb's end, with a chest of what the birds have carried home. */
        private void nest(Set<BlockPos> deck, Vec3 end, double a) {
            Vec3 c = end.add(Math.cos(a) * 2, 0, Math.sin(a) * 2);
            disc(deck, c, 3.2);
            BlockPos mid = BlockPos.containing(c);
            for (int dx = -3; dx <= 3; dx++)
                for (int dz = -3; dz <= 3; dz++) {
                    double d = Math.hypot(dx, dz);
                    // the rim, open toward the trunk
                    if (d > 2.2 && d <= 3.3 && (dx * Math.cos(a) + dz * Math.sin(a)) / d > -0.6)
                        solid.put(mid.offset(dx, 1, dz), Blocks.MANGROVE_ROOTS.defaultBlockState());
                }
            chest = mid.above();
            soft.put(mid.offset((int) Math.round(-Math.sin(a)), 1, (int) Math.round(Math.cos(a))), Birds.BIRD_NEST.get().defaultBlockState());
        }

        private void crown() {
            double base = rnd.nextDouble() * 6.3;
            for (int i = 0; i < 4; i++) {
                double a = base + i * Math.PI / 2 + (rnd.nextDouble() - 0.5) * 0.5, len = 9 + rnd.nextInt(4);
                int y = top + 7 + rnd.nextInt(4);
                Vec3 end = null;
                for (double s = 0; s <= len; s += 0.4) {
                    end = new Vec3(x0 + 0.5 + Math.cos(a) * s, g + y + s * 0.45, z0 + 0.5 + Math.sin(a) * s);
                    disc(wood, end, 1.3 - 0.6 * s / len);
                }
                cluster(end.add(0, 1.5, 0), 6);
            }
            cluster(new Vec3(x0 + 0.5, g + top + 17, z0 + 0.5), 8.5);
        }

        private static void disc(Set<BlockPos> into, Vec3 c, double w) {
            for (int dx = -4; dx <= 4; dx++)
                for (int dz = -4; dz <= 4; dz++) {
                    BlockPos p = BlockPos.containing(c.x + dx, c.y, c.z + dz);
                    if (Math.hypot(p.getX() + 0.5 - c.x, p.getZ() + 0.5 - c.z) <= Math.max(0.75, w)) into.add(p);
                }
        }

        private void cluster(Vec3 c, double r) {
            double ry = r * 0.55;
            int ri = (int) Math.ceil(r);
            for (int dx = -ri; dx <= ri; dx++)
                for (int dy = -ri; dy <= ri; dy++)
                    for (int dz = -ri; dz <= ri; dz++) {
                        BlockPos p = BlockPos.containing(c.x + dx, c.y + dy, c.z + dz);
                        Vec3 o = Vec3.atCenterOf(p).subtract(c);
                        if ((o.x * o.x + o.z * o.z) / (r * r) + o.y * o.y / (ry * ry) < 1 - 0.35 * hash(p, 1)) leaves.add(p);
                    }
        }

        private static double hash(BlockPos p, int salt) {
            return (Mth.getSeed(p.getX() + salt * 7919, p.getY(), p.getZ()) >>> 20 & 1023) / 1024.0;
        }

        private boolean isWood(BlockPos p) {
            return walk.contains(p) || wood.contains(p) && !air.contains(p);
        }

        private void emit() {
            Set<BlockPos> all = new HashSet<>(wood);
            all.removeAll(air);
            all.addAll(walk);
            for (BlockPos p : all) {
                int dx = p.getX() - x0, dz = p.getZ() - z0;
                double d = Math.hypot(dx, dz);
                // out on limbs and roots the grain runs along them, in the trunk and stair upright
                Direction.Axis axis = d <= radius(p.getY() - g) + 2.5 ? Direction.Axis.Y
                        : Math.abs(dx) > Math.abs(dz) ? Direction.Axis.X : Direction.Axis.Z;
                // moss lies on what faces the sky, more of it low down, and creeps up the foot in patches
                boolean open = !isWood(p.above());
                int y = p.getY() - g;
                boolean moss = open && hash(p, 2) < (y < 8 ? 0.7 : 0.35) || y < 4 && hash(p.atY(0), 3) < 0.25;
                solid.put(p, (moss ? MOSSY_BARK : BARK).get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis));
                if (moss && open && y > 1 && hash(p, 4) < 0.2) soft.putIfAbsent(p.above(), Blocks.MOSS_CARPET.defaultBlockState());
            }
            for (BlockPos p : air) if (!isWood(p) && !solid.containsKey(p)) solid.put(p, Blocks.AIR.defaultBlockState());
            if (chest != null) solid.put(chest, Blocks.CHEST.defaultBlockState());

            BlockState leaf = Blocks.DARK_OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            for (BlockPos p : leaves) if (!isWood(p) && !air.contains(p)) soft.put(p, leaf);
            vines(all);
        }

        /** Curtains of vine off the undersides' edges, high up, where they don't bar the stair. */
        private void vines(Set<BlockPos> all) {
            for (BlockPos p : all) {
                if (p.getY() < g + top - 2 || hash(p, 5) > 0.07) continue;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockPos beside = p.relative(d);
                    if (isWood(beside) || isWood(p.below()) || air.contains(beside)) continue;
                    BlockState vine = Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(d.getOpposite()), true);
                    int len = 2 + (int) (hash(p, 6) * 7);
                    for (int k = 0; k < len; k++) {
                        BlockPos q = beside.below(k);
                        if (isWood(q) || air.contains(q)) break;
                        soft.put(q, vine);
                    }
                    break;
                }
            }
        }

        /** The ground in the giant's shade: podzol, moss and roots, ferns and mushrooms. */
        private void floor() {
            for (int dx = -17; dx <= 17; dx++)
                for (int dz = -17; dz <= 17; dz++) {
                    int x = x0 + dx, z = z0 + dz;
                    BlockPos p = new BlockPos(x, ground(x, z), z);
                    if (Math.hypot(dx, dz) > 14 + 3 * hash(p, 7) || isWood(p)) continue;
                    double h = hash(p, 8);
                    Block soil = h < 0.35 ? Blocks.PODZOL : h < 0.6 ? Blocks.MOSS_BLOCK : h < 0.72 ? Blocks.ROOTED_DIRT : Blocks.GRASS_BLOCK;
                    ground.put(p.below(), soil.defaultBlockState());
                    double k = hash(p, 9);
                    if (soil == Blocks.ROOTED_DIRT || k > 0.3) continue;
                    soft.putIfAbsent(p, (k < 0.12 ? Blocks.FERN : k < 0.18 ? Blocks.SHORT_GRASS : k < 0.24 ? Blocks.MOSS_CARPET
                            : k < 0.27 ? Blocks.BROWN_MUSHROOM : k < 0.285 ? Blocks.RED_MUSHROOM : Blocks.FIREFLY_BUSH).defaultBlockState());
                }
        }
    }
}
