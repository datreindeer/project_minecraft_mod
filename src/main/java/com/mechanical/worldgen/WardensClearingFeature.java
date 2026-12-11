package com.mechanical.worldgen;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import com.mechanical.EarthBlocks;
import com.mechanical.Mechanical;
import com.mechanical.RockBlock;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * The Wardens' Clearing's ground and lore (docs/wardens-clearing-plan.md §2-3, §6-7), once per chunk the biome reaches
 * (the biome's first vegetation feature, before its dry grass): Parched Earth and coarse dirt thickest near the wall,
 * Hewn Stumps from the last felling (a few clawed on the side toward the wall), small lichen boulders of the local
 * stone, Suspicious Coarse Dirt, and on the seed's spots the Wardens' Cairns, the Wardens' Posts and The Last Wardens'
 * Barrow. Every spot is from the seed and the line, so it does not matter which chunk comes first.
 */
public final class WardensClearingFeature extends StoneAgeFeature {
    static final MapCodec<WardensClearingFeature> CODEC = MapCodec.unit(WardensClearingFeature::new);
    static final ResourceKey<LootTable> DIG = loot("archaeology/wardens_clearing"), POST_DIG = loot("archaeology/wardens_post"),
            BARROW_LOOT = loot("chests/wardens_barrow");
    /** Reaches of the built spots, for the ground pass to leave them be. */
    static final int CAIRN_R = 3, POST_R = 4, BARROW_A = 23, BARROW_B = 16, BARROW_RU = 31, BARROW_RV = 31;
    static final double BARROW_H = 7;

    private static ResourceKey<LootTable> loot(String path) {
        return ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(Mechanical.MODID, path));
    }

    @Override
    public MapCodec<WardensClearingFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (level.getLevel().dimension() != Level.OVERWORLD) return false;
        ChunkPos chunk = ChunkPos.containing(origin);
        int x0 = chunk.getMinBlockX(), z0 = chunk.getMinBlockZ();
        if (!WardensClearing.inReach(x0 + 8, z0 + 8)) return false;
        RoadNetwork net = Trails.network(level, generator);
        if (net == null) return false;
        WardLine line = WardLine.of(net);
        if (line == null) return false;
        new Build(level, net, line, x0, z0, random).run();
        return true;
    }

    /** One chunk's share. */
    private static final class Build {
        final WorldGenLevel level;
        final RoadNetwork net;
        final WardLine line;
        final int x0, z0;
        final RandomSource random;
        final Trails.Cover road;
        final @Nullable Barrow barrow;

        Build(WorldGenLevel level, RoadNetwork net, WardLine line, int x0, int z0, RandomSource random) {
            this.level = level;
            this.net = net;
            this.line = line;
            this.x0 = x0;
            this.z0 = z0;
            this.random = random;
            this.road = Trails.cover(net, new BoundingBox(x0 - 8, level.getMinY(), z0 - 8, x0 + 23, level.getMaxY(), z0 + 23), 1.0);
            this.barrow = barrow(net, line);
        }

        boolean mine(double x, double z) {
            return x >= x0 && x < x0 + 16 && z >= z0 && z < z0 + 16;
        }

        /** Whether a seed spot (cairn, post, barrow) claims x,z. */
        boolean claimed(int x, int z) {
            if (barrow != null && Math.abs(x - barrow.x) <= BARROW_RU + 2 && Math.abs(z - barrow.z) <= BARROW_RV + 2) return true;
            for (WardensClearing.Spot s : WardensClearing.cairns(line)) if (Math.hypot(x - s.x(), z - s.z()) <= CAIRN_R + 1) return true;
            for (WardensClearing.Spot s : WardensClearing.posts(line)) if (Math.hypot(x - s.x(), z - s.z()) <= POST_R + 1) return true;
            return false;
        }

        /** The ground block at x,z (the top solid one) if this column is dry Wardens' Clearing off the roads, else null. */
        @Nullable BlockPos ground(int x, int z) {
            if (road.at(x, z)) return null;
            BlockPos top = surface(level, x, z);
            if (!level.getFluidState(top).isEmpty() || !level.getBiome(top).is(ModBiomes.WARDENS_CLEARING)) return null;
            return top.below();
        }

        void run() {
            grounds();
            double[] at = new double[4];
            for (int i = random.nextInt(3); i > 0; i--) stump(at);
            if (random.nextInt(7) == 0) boulder();
            if (random.nextInt(5) == 0) {
                BlockPos g = ground(x0 + random.nextInt(16), z0 + random.nextInt(16));
                if (g != null && !claimed(g.getX(), g.getZ()) && level.getBlockState(g).is(BlockTags.SUBSTRATE_OVERWORLD)) dig(g, DIG);
            }
            for (WardensClearing.Spot s : WardensClearing.cairns(line)) if (mine(s.x(), s.z())) cairn(s);
            for (WardensClearing.Spot s : WardensClearing.posts(line)) if (mine(s.x(), s.z())) post(s);
            if (barrow != null && Math.abs(barrow.x - (x0 + 8)) <= BARROW_RU + 8 && Math.abs(barrow.z - (z0 + 8)) <= BARROW_RV + 8)
                buildBarrow(level, barrow, new BoundingBox(x0, level.getMinY(), z0, x0 + 15, level.getMaxY(), z0 + 15));
        }

        /** Distance from x,z to the nearest cairn or post (the dead keep their places). */
        double toSpot(int x, int z) {
            double d = 1e9;
            for (WardensClearing.Spot s : WardensClearing.cairns(line)) d = Math.min(d, Math.hypot(x - s.x(), z - s.z()));
            for (WardensClearing.Spot s : WardensClearing.posts(line)) d = Math.min(d, Math.hypot(x - s.x(), z - s.z()));
            return d;
        }

        /**
         * Bare, grey ground: Parched Earth, coarse dirt, gravel and tuff in patches, the more and the larger the nearer the wall;
         * soul soil in pale patches round cairns and posts, where the dead gather.
         */
        void grounds() {
            for (int x = x0; x < x0 + 16; x++)
                for (int z = z0; z < z0 + 16; z++) {
                    BlockPos g = ground(x, z);
                    if (g == null || claimed(x, z) || !level.getBlockState(g).is(Blocks.GRASS_BLOCK)) continue;
                    double d = line.distance(x, z), dry = Math.clamp(1 - d / 70, 0, 1);
                    double n = WardensClearing.ragged(line.seed ^ 0xD27L, x * 2.2, z * 2.2) * 0.7 + WardensClearing.ragged(line.seed ^ 0x51L, x * 5.0, z * 5.0) * 0.3;
                    double m = WardensClearing.ragged(line.seed ^ 0x77BL, x * 3.1, z * 3.1);
                    Block b = n > 0.5 - 0.75 * dry ? WardensFinds.PARCHED_EARTH.get() : n > 0.3 - 0.6 * dry ? Blocks.GRAVEL
                            : m > 0.55 ? Blocks.GRAVEL : m < -0.62 ? Blocks.TUFF : null;
                    if (toSpot(x, z) < 7 && WardensClearing.ragged(line.seed ^ 0x5017L, x * 4.0, z * 4.0) > 0.0) b = Blocks.SOUL_SOIL;
                    if (b != null) set(level, g, b.defaultBlockState());
                }
        }

        /** A Hewn Stump: oak, beech, ash or linden, at least 8 blocks off the wall; one in six clawed on the side toward it. */
        void stump(double[] at) {
            int x = x0 + random.nextInt(16), z = z0 + random.nextInt(16);
            BlockPos g = ground(x, z);
            if (g == null || claimed(x, z) || line.distance(x, z) < 8 || !level.getBlockState(g).is(BlockTags.SUBSTRATE_OVERWORLD)
                    || !level.getBlockState(g.above()).canBeReplaced()) return;
            boolean claws = random.nextInt(6) == 0;
            Direction facing = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            if (claws) {
                line.nearest(x, z, at);
                double[] p = line.point(at[0]);
                facing = Direction.getApproximateNearest(p[0] - x, 0, p[1] - z);
                if (!facing.getAxis().isHorizontal()) facing = Direction.NORTH;
            }
            WardensFinds.Wood[] woods = WardensFinds.Wood.values();
            // the old forest's mix: oak and beech most, ash and linden less (one species in a stretch, now and then another)
            int pick = (int) ((Trails.mix(line.seed ^ (x >> 5) * 31L ^ (z >> 5) * 1013L) >>> 40) % 10);
            WardensFinds.Wood wood = random.nextInt(4) == 0 ? woods[random.nextInt(4)] : woods[pick < 4 ? 0 : pick < 7 ? 1 : pick < 9 ? 2 : 3];
            set(level, g, Blocks.COARSE_DIRT.defaultBlockState());
            set(level, g.above(), WardensFinds.HEWN_STUMP.get().defaultBlockState().setValue(WardensFinds.HewnStumpBlock.WOOD, wood)
                    .setValue(WardensFinds.HewnStumpBlock.FACING, facing).setValue(WardensFinds.HewnStumpBlock.CLAWS, claws));
            // its roots: a little rooted dirt beside it, sometimes a dead bush in its lee
            if (random.nextBoolean()) {
                BlockPos r = g.relative(facing.getOpposite());
                if (level.getBlockState(r).is(BlockTags.SUBSTRATE_OVERWORLD)) set(level, r, Blocks.ROOTED_DIRT.defaultBlockState());
            }
            if (random.nextInt(3) == 0) {
                BlockPos b = g.above().relative(facing.getClockWise());
                if (level.getBlockState(b).isAir() && Blocks.DEAD_BUSH.defaultBlockState().canSurvive(level, b)) set(level, b, Blocks.DEAD_BUSH.defaultBlockState());
            }
        }

        /** A small boulder of the stone underneath, half sunk, crusted with lichen. */
        void boulder() {
            int x = x0 + 3 + random.nextInt(10), z = z0 + 3 + random.nextInt(10);
            BlockPos g = ground(x, z);
            if (g == null || claimed(x, z) || !flat(level, g.above(), 1, 1)) return;
            BlockState stone = local(g);
            double rx = 1.1 + random.nextDouble() * 1.1, rz = 1.1 + random.nextDouble() * 1.1, ry = Math.min(rx, rz) * 0.8;
            List<BlockPos> placed = Decor.blob(level, random, g.above().below((int) (ry * 0.4)), rx, ry, rz,
                    r -> r.nextInt(7) == 0 ? Blocks.COBBLESTONE.defaultBlockState() : stone);
            lichen(placed, 0.4);
            Decor.rocks(level, random, g.above(), 2 + random.nextInt(3), rx + 1, rx + 3, Decor.looseFor(stone));
        }

        /** The country rock below g (the first natural stone within 14 blocks down), else stone. */
        BlockState local(BlockPos g) {
            for (int i = 1; i < 14; i++) {
                BlockState s = level.getBlockState(g.below(i));
                if (s.is(BlockTags.BASE_STONE_OVERWORLD)) return s.is(Blocks.DEEPSLATE) ? Blocks.COBBLED_DEEPSLATE.defaultBlockState() : s.getBlock().defaultBlockState();
            }
            return Blocks.STONE.defaultBlockState();
        }

        /** Lichen on the open faces of placed stones (share: of each open face). */
        void lichen(List<BlockPos> placed, double share) {
            for (BlockPos p : placed)
                for (Direction d : new Direction[] {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
                    BlockPos q = p.relative(d);
                    if (random.nextDouble() >= share || !level.getBlockState(p).isFaceSturdy(level, p, d)) continue;
                    BlockState s = level.getBlockState(q);
                    if (s.isAir()) s = WardensFinds.LICHEN.get().defaultBlockState();
                    else if (!s.is(WardensFinds.LICHEN.get())) continue;
                    set(level, q, s.setValue(MultifaceBlock.getFaceProperty(d.getOpposite()), true));
                }
        }

        void dig(BlockPos g, ResourceKey<LootTable> table) {
            set(level, g, WardensFinds.SUSPICIOUS_COARSE_DIRT.get().defaultBlockState());
            if (level.getBlockEntity(g) instanceof BrushableBlockEntity be) be.setLootTable(table, random.nextLong());
            BlockState above = level.getBlockState(g.above());
            if (!above.isAir() && !above.canSurvive(level, g.above())) set(level, g.above(), AIR);
        }

        // ---- Wardens' Cairns ----

        /** A low, half fallen pile of stones, an old boundary mark: lichen on it, a few stones rolled off. */
        void cairn(WardensClearing.Spot s) {
            int cx = (int) Math.floor(s.x()), cz = (int) Math.floor(s.z());
            BlockPos g = ground(cx, cz);
            if (g == null || !flat(level, g.above(), 1, 2)) return;
            RandomSource r = RandomSource.create(s.hash());
            BlockState rock = local(g);
            Block[] mix = {rock.getBlock(), rock.getBlock(), Blocks.COBBLESTONE, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE};
            int fall = r.nextInt(4); // the side it slumped toward
            Direction slump = Direction.from2DDataValue(fall);
            java.util.ArrayList<BlockPos> placed = new java.util.ArrayList<>();
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++) {
                    double e = Math.hypot(dx, dz);
                    if (e > 2.2) continue;
                    // a peak of 3 in the middle, 1-2 round it; lower on the side it slumped to, and a stone or two missing
                    int h = e < 0.5 ? 3 - (r.nextInt(3) == 0 ? 1 : 0) : e < 1.5 ? 1 + r.nextInt(2) : r.nextInt(3) == 0 ? 1 : 0;
                    if (dx * slump.getStepX() + dz * slump.getStepZ() > 0) h = Math.max(h - 1, e < 1.5 ? 1 : 0);
                    BlockPos base = surface(level, cx + dx, cz + dz);
                    for (int y = 0; y < h; y++) {
                        BlockPos p = base.above(y);
                        if (!level.getBlockState(p).canBeReplaced()) continue;
                        set(level, p, mix[r.nextInt(mix.length)].defaultBlockState());
                        placed.add(p);
                    }
                    if (h > 0) set(level, base.below(), Blocks.COARSE_DIRT.defaultBlockState());
                }
            // the marker stone on top, or fallen beside it
            BlockPos top = surface(level, cx, cz);
            if (r.nextInt(3) > 0) set(level, top, Blocks.COBBLESTONE_WALL.defaultBlockState());
            else {
                BlockPos lie = surface(level, cx + slump.getStepX() * 3, cz + slump.getStepZ() * 3);
                if (level.getBlockState(lie).canBeReplaced() && level.getFluidState(lie).isEmpty())
                    set(level, lie, Blocks.COBBLESTONE_SLAB.defaultBlockState());
            }
            lichen(placed, 0.35);
            Decor.rocks(level, r, g.above(), 3 + r.nextInt(4), 2.5, 5, Decor.looseFor(rock));
            // old bones at its foot
            for (int i = 1 + r.nextInt(3); i > 0; i--) {
                BlockPos q = surface(level, cx + r.nextInt(7) - 3, cz + r.nextInt(7) - 3);
                if (level.getBlockState(q).canBeReplaced() && level.getFluidState(q).isEmpty() && level.getBlockState(q.below()).isFaceSturdy(level, q.below(), Direction.UP))
                    set(level, q, com.mechanical.Mechanical.BONE_PILE.get().defaultBlockState());
            }
            Decor.logPlaced("wardens_cairn", g.above());
        }

        // ---- Wardens' Posts ----

        /**
         * What is left of a watch post: a ring of stones round an old fire (ash, a charred log end), a rusted lantern on a
         * stone, a broken spear in the ground, and a little buried in the dirt to brush out.
         */
        void post(WardensClearing.Spot s) {
            int cx = (int) Math.floor(s.x()), cz = (int) Math.floor(s.z());
            BlockPos g = ground(cx, cz);
            if (g == null || !flat(level, g.above(), 3, 2)) return;
            RandomSource r = RandomSource.create(s.hash());
            BlockState rock = local(g);
            // trodden ground round the fire
            for (int dx = -3; dx <= 3; dx++)
                for (int dz = -3; dz <= 3; dz++) {
                    if (dx * dx + dz * dz > 10 || r.nextInt(4) == 0) continue;
                    BlockPos q = surface(level, cx + dx, cz + dz).below();
                    if (level.getBlockState(q).is(BlockTags.SUBSTRATE_OVERWORLD)) set(level, q, (r.nextInt(3) == 0 ? WardensFinds.PARCHED_EARTH.get() : Blocks.COARSE_DIRT).defaultBlockState());
                }
            // the fire: ash sunk in the ground, an unlit pile of old wood, a charred log end
            set(level, g, ScorchedBarrens.WOOD_ASH.get().defaultBlockState());
            set(level, g.below(), Blocks.COARSE_DIRT.defaultBlockState());
            set(level, g.above(), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false).setValue(CampfireBlock.FACING, Direction.from2DDataValue(r.nextInt(4))));
            Direction log = Direction.from2DDataValue(r.nextInt(4));
            BlockPos lp = surface(level, cx + log.getStepX() * 2, cz + log.getStepZ() * 2);
            // the stone ring (radius 2-2.5): a gap where the log lies and here and there a stone gone
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8;
                int x = cx + (int) Math.round(Math.cos(a) * 2.3), z = cz + (int) Math.round(Math.sin(a) * 2.3);
                if (r.nextInt(5) == 0) continue;
                BlockPos p = surface(level, x, z);
                if (p.equals(lp) || !level.getBlockState(p).canBeReplaced()) continue;
                if (r.nextInt(3) == 0) set(level, p, (r.nextBoolean() ? Blocks.COBBLESTONE_SLAB : Blocks.MOSSY_COBBLESTONE_SLAB).defaultBlockState());
                else set(level, p, Decor.looseFor(rock).defaultBlockState().setValue(RockBlock.SIZE, 2 + r.nextInt(2)));
            }
            if (level.getBlockState(lp).canBeReplaced())
                set(level, lp, ScorchedBarrens.CHARRED_LOG.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, log.getAxis()));
            // the seat stone with the lantern on it, and the spear
            Direction side = log.getClockWise();
            BlockPos seat = surface(level, cx + side.getStepX() * 4, cz + side.getStepZ() * 4);
            if (level.getBlockState(seat).canBeReplaced() && level.getFluidState(seat).isEmpty()) {
                set(level, seat, rock.getBlock() == Blocks.STONE ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : rock);
                if (r.nextInt(4) > 0) set(level, seat.above(), WardensFinds.RUSTED_LANTERN.get().defaultBlockState().setValue(LanternBlock.HANGING, false));
                lichen(List.of(seat), 0.4);
            }
            BlockPos spear = surface(level, cx - side.getStepX() * 3 + log.getStepX(), cz - side.getStepZ() * 3 + log.getStepZ());
            if (level.getBlockState(spear).canBeReplaced() && level.getFluidState(spear).isEmpty()
                    && level.getBlockState(spear.below()).isFaceSturdy(level, spear.below(), Direction.UP))
                set(level, spear, WardensFinds.BROKEN_SPEAR.get().defaultBlockState().setValue(WardensFinds.BrokenSpearBlock.FACING,
                        Direction.from2DDataValue(r.nextInt(4))));
            // things lost round the fire
            for (int i = 0; i < 2; i++) {
                BlockPos q = surface(level, cx + r.nextInt(7) - 3, cz + r.nextInt(7) - 3).below();
                if (level.getBlockState(q).is(BlockTags.SUBSTRATE_OVERWORLD) && level.getBlockState(q.above()).canBeReplaced()) dig(q, POST_DIG);
            }
            Decor.logPlaced("wardens_post", g.above());
        }
    }

    // ---- The Last Wardens' Barrow ----

    /** Where the barrow stands: its middle, the ground there (y of the first free block) and the side its door faces (toward the wall). */
    record Barrow(int x, int z, int y, Direction facing) {}

    private static final Map<Long, java.util.Optional<Barrow>> BARROWS = new ConcurrentHashMap<>();

    /**
     * The barrow's spot for the seed: from {@link WardensClearing#barrowStart} round the ring in steps of 60 blocks until
     * the ground suits (dry, the clearing's own biome all round, flat within 3, no road). From the generator's noise
     * alone, so every chunk and the command agree. Null where no spot suits (or no line).
     */
    static @Nullable Barrow barrow(RoadNetwork net, WardLine line) {
        return BARROWS.computeIfAbsent(line.seed, k -> {
            if (BARROWS.size() > 8) BARROWS.clear();
            var gen = net.world.gen();
            if (!(gen.getBiomeSource() instanceof MultiNoiseBiomeSource source)) return java.util.Optional.empty();
            var sampler = net.world.rs().createClimateSampler(SamplerContext.EMPTY_UNCACHED);
            WardensClearing.Spot start = WardensClearing.barrowStart(line);
            int sea = gen.getSeaLevel();
            for (int i = 0; i < 40; i++) {
                double[] p = line.point(start.s() + i * 60);
                double l = Math.hypot(p[0], p[1]);
                for (double out : new double[] {50, 38, 62}) {
                    int x = (int) Math.round(p[0] * (l + out) / l), z = (int) Math.round(p[1] * (l + out) / l);
                    if (suits(net, line, source, sampler, x, z, sea)) {
                        Direction f = Direction.getApproximateNearest(-p[0], 0, -p[1]); // the door looks back at the wall
                        if (!f.getAxis().isHorizontal()) f = Direction.NORTH;
                        int y = gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, net.world.heights(), net.world.rs());
                        return java.util.Optional.of(new Barrow(x, z, y, f));
                    }
                }
            }
            Mechanical.LOGGER.warn("The Last Wardens' Barrow: no spot suits on seed {}", line.seed);
            return java.util.Optional.empty();
        }).orElse(null);
    }

    private static boolean suits(RoadNetwork net, WardLine line, MultiNoiseBiomeSource source, net.minecraft.world.level.biome.Climate.Sampler sampler,
            int x, int z, int sea) {
        var gen = net.world.gen();
        int[] h = new int[9];
        int k = 0;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                int bx = x + dx * BARROW_RU, bz = z + dz * BARROW_RV;
                if (WardensClearing.ring(line, bx, bz) > -6 || WardensClearing.keeps(WardLine.biome(source, sampler, bx, bz))) return false;
                h[k++] = gen.getBaseHeight(bx, bz, Heightmap.Types.OCEAN_FLOOR_WG, net.world.heights(), net.world.rs());
            }
        int lo = java.util.Arrays.stream(h).min().orElse(0), hi = java.util.Arrays.stream(h).max().orElse(0);
        if (hi - lo > 3 || lo <= sea + 1 || net.nearCapital(x, z, 64)) return false;
        Trails.Cover c = Trails.cover(net, new BoundingBox(x - BARROW_RU, -64, z - BARROW_RU, x + BARROW_RU, 320, z + BARROW_RU), 2.0);
        for (int dx = -BARROW_RU; dx <= BARROW_RU; dx += 3)
            for (int dz = -BARROW_RU; dz <= BARROW_RU; dz += 3) if (c.at(x + dx, z + dz)) return false;
        return true;
    }

    /** Whether pos is inside the barrow's chamber (the advancement; the line and spot must be known already). */
    static boolean inBarrow(ServerLevel level, BlockPos pos) {
        WardLine line = WardLine.ready(level);
        if (line == null) return false;
        Barrow b = BARROWS.getOrDefault(line.seed, java.util.Optional.empty()).orElse(null);
        if (b == null) {
            RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
            if (net == null || Math.hypot(pos.getX(), pos.getZ()) < WardLine.MIN) return false;
            b = barrow(net, line);
            if (b == null) return false;
        }
        int u = (pos.getX() - b.x) * b.facing.getStepX() + (pos.getZ() - b.z) * b.facing.getStepZ();
        int v = (pos.getX() - b.x) * -b.facing.getStepZ() + (pos.getZ() - b.z) * b.facing.getStepX();
        return u >= -3 && u <= 1 && Math.abs(v) <= 1 && pos.getY() >= b.y - 1 && pos.getY() <= b.y + 2;
    }

    /** /structure wardens_barrow: builds it into a live world where the seed puts it; its spot, or null. */
    static @Nullable BlockPos rebuildBarrow(ServerLevel level) {
        RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
        WardLine line = net == null ? null : WardLine.of(net);
        Barrow b = line == null ? null : barrow(net, line);
        if (b == null) return null;
        for (int cx = (b.x - BARROW_RU) >> 4; cx <= (b.x + BARROW_RU) >> 4; cx++)
            for (int cz = (b.z - BARROW_RV) >> 4; cz <= (b.z + BARROW_RV) >> 4; cz++) level.getChunk(cx, cz);
        buildBarrow(level, b, null);
        return new BlockPos(b.x, b.y, b.z);
    }

    /**
     * A long barrow: a smooth, rounded tumulus (47 long, 33 wide, 7 high, its foot eased into the ground, half steps in
     * turf slabs; laid turf, so the clearing's dry grass and heather never seed on it) over a stone gallery: the chamber at the back (bier with what is left of a warden, chest, urn, cobwebs,
     * the inscription on the back wall) and a passage out to a dolmen portal in the mound's end toward the wall (two dressed
     * uprights, a lintel, a capping course), reached down a stone-lined cut. A kerb of stones rings the foot, two standing
     * stones mark the way in, and the old capstone lies fallen beside it. Built column by column: a chunk builds only its
     * own columns (clip), so every chunk of it reads and writes only itself.
     */
    static void buildBarrow(WorldGenLevel level, Barrow b, @Nullable BoundingBox clip) {
        Direction f = b.facing, right = f.getClockWise();
        int g = b.y; // the gallery's floor level (air from g to g+2)
        // world position of mound coordinates (u along f, toward the wall; v to the right)
        java.util.function.BiFunction<Integer, Integer, BlockPos> at = (u, v) -> new BlockPos(b.x + f.getStepX() * u + right.getStepX() * v, 0,
                b.z + f.getStepZ() * u + right.getStepZ() * v);
        java.util.function.BiPredicate<Integer, Integer> mineCol = (u, v) -> {
            BlockPos c = at.apply(u, v);
            return clip == null || (c.getX() >= clip.minX() && c.getX() <= clip.maxX() && c.getZ() >= clip.minZ() && c.getZ() <= clip.maxZ());
        };
        // the mound: an elongated bell, its middle a little behind the chamber; the cut and portal are carved after
        for (int u = -BARROW_A - 2; u <= BARROW_A + 2; u++)
            for (int v = -BARROW_B - 2; v <= BARROW_B + 2; v++) {
                if (!mineCol.test(u, v)) continue;
                BlockPos c = at.apply(u, v);
                int ground = surface(level, c.getX(), c.getZ()).getY() - 1;
                double top = moundTop(c, u, v, g, ground);
                if (Double.isNaN(top)) continue;
                int full = (int) Math.floor(top);
                boolean half = top - full >= 0.5;
                if (full <= ground && !(half && full == ground)) continue;
                for (int y = Math.min(ground, g - 1) + 1; y <= full; y++)
                    set(level, c.atY(y), y == full && !half ? EarthBlocks.TURF.get().defaultBlockState() : Blocks.DIRT.defaultBlockState());
                if (half) set(level, c.atY(full + 1), EarthBlocks.TURF_SLAB.get().defaultBlockState());
                int over = full + (half ? 2 : 1);
                for (int y = over; y <= over + 3; y++) {
                    BlockState o = level.getBlockState(c.atY(y));
                    if (!o.isAir() && o.canBeReplaced()) set(level, c.atY(y), AIR);
                }
            }
        // the gallery: back wall at u -4, chamber u -3..1, passage on to the portal at u 8; three wide, three high
        for (int u = -4; u <= 8; u++)
            for (int v = -2; v <= 2; v++) {
                if (!mineCol.test(u, v)) continue;
                BlockPos c = at.apply(u, v);
                RandomSource r = colRandom(c, 2);
                set(level, c.atY(g - 1), stone(r, true));
                set(level, c.atY(g + 3), u >= 6 && Math.abs(v) <= 1 ? Blocks.SMOOTH_STONE.defaultBlockState() : stone(r, false));
                for (int y = g; y <= g + 2; y++)
                    set(level, c.atY(y), u == -4 || Math.abs(v) == 2 ? stone(r, false) : AIR);
            }
        // the cut: a stone-lined way down into the mound's end, two wide at the portal, opening out to six at the foot
        for (int u = 9; u <= BARROW_A + 2; u++) {
            int w = 1 + (u - 9) / 3; // half width of the open floor
            for (int v = -w - 1; v <= w + 1; v++) {
                if (!mineCol.test(u, v)) continue;
                BlockPos c = at.apply(u, v);
                RandomSource r = colRandom(c, 3);
                int ground = surface(level, c.getX(), c.getZ()).getY() - 1;
                double mt = moundTop(c, u, v, g, ground);
                // the mound's top here (worldgen heightmaps still show the ground under it), whole blocks
                int top = Double.isNaN(mt) ? ground : Math.max(ground, (int) Math.floor(mt + 0.5));
                if (Math.abs(v) <= w) {
                    set(level, c.atY(g - 1), r.nextInt(4) == 0 ? Blocks.GRAVEL.defaultBlockState() : r.nextInt(3) == 0
                            ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.PACKED_MUD.defaultBlockState());
                    for (int y = g; y <= Math.max(top, g) + 2; y++) if (!level.getBlockState(c.atY(y)).isAir()) set(level, c.atY(y), AIR);
                    if (r.nextInt(5) == 0) set(level, c.atY(g), Blocks.SHORT_DRY_GRASS.defaultBlockState());
                } else // the lining: dry stone up to the mound's face, its top course grassed over
                    for (int y = g; y < top; y++) set(level, c.atY(y), dryStone(r));
            }
        }
        // the portal: dressed uprights, a lintel with stepped ends, a capping course, and the mound's face of laid stone
        for (int v = -4; v <= 4; v++) {
            if (!mineCol.test(8, v)) continue;
            BlockPos c = at.apply(8, v);
            RandomSource r = colRandom(c, 4);
            int av = Math.abs(v);
            for (int y = g; y <= g + 2; y++) {
                if (av == 2) set(level, c.atY(y), (y == g + 2 ? Blocks.CHISELED_STONE_BRICKS : Blocks.POLISHED_ANDESITE).defaultBlockState());
                else if (av >= 3) set(level, c.atY(y), dryStone(r));
            }
            if (av <= 3) set(level, c.atY(g + 3), av == 3 ? Blocks.STONE_BRICK_STAIRS.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.StairBlock.FACING, v < 0 ? right : right.getOpposite())
                    .setValue(net.minecraft.world.level.block.StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP)
                    : Blocks.SMOOTH_STONE.defaultBlockState());
            else set(level, c.atY(g + 3), dryStone(r));
            if (av <= 2) set(level, c.atY(g + 4), (av == 2 ? Blocks.STONE_BRICK_SLAB : Blocks.SMOOTH_STONE_SLAB).defaultBlockState());
        }
        // the kerb: a ring of set stones round the foot, a few gone or tipped over, open where the cut comes out
        for (int i = 0; i < 64; i++) {
            double a = i * Math.PI * 2 / 64;
            int u = (int) Math.round(Math.cos(a) * (BARROW_A + 1.6)), v = (int) Math.round(Math.sin(a) * (BARROW_B + 1.6));
            if (u > BARROW_A - 4 && Math.abs(v) <= 7 || i % 2 == 1 || !mineCol.test(u, v)) continue;
            BlockPos c = at.apply(u, v);
            RandomSource r = colRandom(c, 5);
            if (r.nextInt(7) == 0) continue;
            BlockPos top = surface(level, c.getX(), c.getZ());
            if (!level.getFluidState(top).isEmpty()) continue;
            set(level, top.below(), dryStone(r));
            set(level, top, r.nextInt(6) == 0 ? Blocks.COBBLESTONE_SLAB.defaultBlockState() : dryStone(r));
        }
        // two standing stones either side of the way in, one leaning, and the fallen capstone beside the cut
        for (int side : new int[] {-1, 1}) {
            int u = BARROW_A + 4, v = side * 7;
            if (!mineCol.test(u, v)) continue;
            BlockPos c = at.apply(u, v);
            RandomSource r = colRandom(c, 6);
            BlockPos top = surface(level, c.getX(), c.getZ());
            int tall = side < 0 ? 4 : 3;
            set(level, top.below(), Blocks.ANDESITE.defaultBlockState());
            for (int y = 0; y < tall; y++) set(level, top.above(y), (y == tall - 1 && r.nextBoolean() ? Blocks.MOSSY_COBBLESTONE : Blocks.ANDESITE).defaultBlockState());
            set(level, top.above(tall), Blocks.ANDESITE_SLAB.defaultBlockState());
        }
        for (int du = 0; du < 3; du++)
            for (int dv = 0; dv < 2; dv++) {
                int u = BARROW_A + 2 + du, v = -9 - dv;
                if (!mineCol.test(u, v)) continue;
                BlockPos c = at.apply(u, v);
                BlockPos top = surface(level, c.getX(), c.getZ());
                // tilted: its far end resting on the ground, its near end half sunk
                set(level, top.below(), Blocks.SMOOTH_STONE.defaultBlockState());
                if (du == 2) set(level, top, Blocks.SMOOTH_STONE_SLAB.defaultBlockState());
            }
        // the bier along the right wall with a warden's bones on it, a chest and an urn on the left, cobwebs in the corners
        RandomSource r = RandomSource.create(Trails.mix(b.x * 31L + b.z));
        if (mineCol.test(-3, 1)) {
            for (int u = -3; u <= 0; u++) if (mineCol.test(u, 1)) set(level, at.apply(u, 1).atY(g), Blocks.STONE_BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        }
        if (mineCol.test(-2, 1)) set(level, at.apply(-2, 1).atY(g + 1), Structures.RIB_CAGE.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, f).setValue(OldBonesBlock.LOW, true));
        if (mineCol.test(-3, -1)) {
            set(level, at.apply(-3, -1).atY(g), Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, right));
            net.minecraft.world.RandomizableContainer.setBlockEntityLootTable(level, r, at.apply(-3, -1).atY(g), BARROW_LOOT);
        }
        if (mineCol.test(0, -1)) set(level, at.apply(0, -1).atY(g), Blocks.DECORATED_POT.defaultBlockState());
        for (int[] w : new int[][] {{-3, -1}, {1, 1}, {1, -1}, {5, 1}}) if (mineCol.test(w[0], w[1]) && colRandom(at.apply(w[0], w[1]), 7).nextBoolean())
            set(level, at.apply(w[0], w[1]).atY(g + 2), Blocks.COBWEB.defaultBlockState());
        // the inscription: three signs on the back wall
        for (int v = -1; v <= 1; v++) if (mineCol.test(-3, v)) sign(level, at.apply(-3, v).atY(g + 1), f, "sign.mechanical.wardens_barrow." + (v + 1));
        if (mineCol.test(0, 0)) Decor.logPlaced("wardens_barrow", new BlockPos(b.x, g, b.z));
    }

    /** The mound's top over column (u, v) as a height (x.5 = a slab on x), eased into the ground at its foot; NaN off it. */
    private static double moundTop(BlockPos c, int u, int v, int g, int ground) {
        double s = Math.hypot((u + 0.5 * Math.signum(u)) / (BARROW_A + 0.5), v / (BARROW_B + 0.5));
        if (s >= 1.06) return Double.NaN;
        double top = g - 1 + (s >= 1 ? 0 : BARROW_H * (1 + Math.cos(Math.PI * s)) / 2);
        if (s > 0.82) top = ground + (top - ground) * Math.clamp((1.06 - s) / 0.24, 0, 1);
        // over the gallery at least a half step of turf above its roof (g+3)
        return u >= -4 && u <= 7 && Math.abs(v) <= 2 ? Math.max(top, g + 3.5) : top;
    }

    /** A column's own random (the same whichever chunk asks). */
    private static RandomSource colRandom(BlockPos c, int salt) {
        return RandomSource.create(Trails.mix(c.getX() * 341873128712L + c.getZ() * 132897987541L + salt));
    }

    /** Laid dry stone: the kerb, the cut's lining and the portal's face. */
    private static BlockState dryStone(RandomSource r) {
        int roll = r.nextInt(100);
        return (roll < 35 ? Blocks.MOSSY_COBBLESTONE : roll < 60 ? Blocks.COBBLESTONE : roll < 80 ? Blocks.STONE : roll < 92 ? Blocks.ANDESITE
                : Blocks.MOSSY_STONE_BRICKS).defaultBlockState();
    }

    private static BlockState stone(RandomSource r, boolean floor) {
        int roll = r.nextInt(100);
        if (floor) return (roll < 55 ? Blocks.STONE_BRICKS : roll < 80 ? Blocks.COBBLESTONE : Blocks.GRAVEL).defaultBlockState();
        return (roll < 40 ? Blocks.STONE_BRICKS : roll < 62 ? Blocks.MOSSY_STONE_BRICKS : roll < 80 ? Blocks.CRACKED_STONE_BRICKS
                : roll < 92 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE).defaultBlockState();
    }

    /** A spruce wall sign with four lang lines (key.0 .. key.3), loaded as if saved (worldgen signs have no level yet). */
    static void sign(WorldGenLevel level, BlockPos p, Direction facing, String key) {
        set(level, p, Blocks.SPRUCE_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, facing));
        if (!(level.getBlockEntity(p) instanceof SignBlockEntity sign)) return;
        List<Component> m = List.of(Component.translatable(key + ".0"), Component.translatable(key + ".1"), Component.translatable(key + ".2"),
                Component.translatable(key + ".3"));
        var text = new SignText(m, m, DyeColor.BLACK, false);
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var tag = new CompoundTag();
        tag.put("front_text", SignText.CODEC.encodeStart(ops, text).getOrThrow());
        tag.putBoolean("is_waxed", true);
        sign.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        sign.setChanged();
    }
}
