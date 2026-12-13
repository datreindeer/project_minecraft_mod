package com.mechanical;

import net.minecraft.world.level.block.RotatedPillarBlock;
import java.util.function.Function;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.IntProviders;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacerType;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacer;
import net.minecraft.world.level.levelgen.feature.trunkplacers.TrunkPlacerType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Tree shapes vanilla has no placer for, used by the tree features in scripts/gen_trees.py:
 * {@code mechanical:multi_stem_trunk_placer} (hazel: several thin stems from one stool) and
 * {@code mechanical:weeping_foliage_placer} (willow: a dome of leaves with curtains hanging from its rim).
 */
public final class TreeShapes {
    public static final DeferredRegister<TrunkPlacerType<?>> TRUNK_PLACERS = DeferredRegister.create(Registries.TRUNK_PLACER_TYPE, Mechanical.MODID);
    public static final DeferredRegister<FoliagePlacerType<?>> FOLIAGE_PLACERS = DeferredRegister.create(Registries.FOLIAGE_PLACER_TYPE, Mechanical.MODID);
    public static final DeferredHolder<TrunkPlacerType<?>, TrunkPlacerType<MultiStemTrunkPlacer>> MULTI_STEM = TRUNK_PLACERS.register(
            "multi_stem_trunk_placer", () -> new TrunkPlacerType<>(MultiStemTrunkPlacer.CODEC));
    public static final DeferredHolder<TrunkPlacerType<?>, TrunkPlacerType<CurvedTrunkPlacer>> CURVED = TRUNK_PLACERS.register(
            "curved_trunk_placer", () -> new TrunkPlacerType<>(CurvedTrunkPlacer.CODEC));
    public static final DeferredHolder<FoliagePlacerType<?>, FoliagePlacerType<WeepingFoliagePlacer>> WEEPING = FOLIAGE_PLACERS.register(
            "weeping_foliage_placer", () -> new FoliagePlacerType<>(WeepingFoliagePlacer.CODEC));
    public static final DeferredHolder<FoliagePlacerType<?>, FoliagePlacerType<PalmFoliagePlacer>> PALM = FOLIAGE_PLACERS.register(
            "palm_foliage_placer", () -> new FoliagePlacerType<>(PalmFoliagePlacer.CODEC));

    public static final DeferredHolder<TrunkPlacerType<?>, TrunkPlacerType<UmbrellaTrunkPlacer>> UMBRELLA_TRUNK = TRUNK_PLACERS.register(
            "umbrella_trunk_placer", () -> new TrunkPlacerType<>(UmbrellaTrunkPlacer.CODEC));
    public static final DeferredHolder<FoliagePlacerType<?>, FoliagePlacerType<UmbrellaFoliagePlacer>> UMBRELLA = FOLIAGE_PLACERS.register(
            "umbrella_foliage_placer", () -> new FoliagePlacerType<>(UmbrellaFoliagePlacer.CODEC));

    public static final DeferredHolder<TrunkPlacerType<?>, TrunkPlacerType<MoonwoodTrunkPlacer>> MOONWOOD_TRUNK = TRUNK_PLACERS.register(
            "moonwood_trunk_placer", () -> new TrunkPlacerType<>(MoonwoodTrunkPlacer.CODEC));
    public static final DeferredHolder<FoliagePlacerType<?>, FoliagePlacerType<MoonwoodFoliagePlacer>> MOONWOOD_FOLIAGE = FOLIAGE_PLACERS.register(
            "moonwood_foliage_placer", () -> new FoliagePlacerType<>(MoonwoodFoliagePlacer.CODEC));

    public static final DeferredHolder<TrunkPlacerType<?>, TrunkPlacerType<LimbedTrunkPlacer>> LIMBED = TRUNK_PLACERS.register(
            "limbed_trunk_placer", () -> new TrunkPlacerType<>(LimbedTrunkPlacer.CODEC));
    public static final DeferredHolder<FoliagePlacerType<?>, FoliagePlacerType<LobeFoliagePlacer>> LOBE = FOLIAGE_PLACERS.register(
            "lobe_foliage_placer", () -> new FoliagePlacerType<>(LobeFoliagePlacer.CODEC));

    public static void init(IEventBus modEventBus) {
        TRUNK_PLACERS.register(modEventBus);
        FOLIAGE_PLACERS.register(modEventBus);
    }

    /** A main stem plus 2-4 side stems that sprout beside it just above the ground and lean outwards; each gets its own crown. */
    public static class MultiStemTrunkPlacer extends TrunkPlacer {
        public static final MapCodec<MultiStemTrunkPlacer> CODEC = RecordCodecBuilder.mapCodec(i -> trunkPlacerParts(i).apply(i, MultiStemTrunkPlacer::new));

        public MultiStemTrunkPlacer(int baseHeight, int heightRandA, int heightRandB) {
            super(baseHeight, heightRandA, heightRandB);
        }

        @Override
        protected TrunkPlacerType<?> type() {
            return MULTI_STEM.get();
        }

        @Override
        public List<FoliagePlacer.FoliageAttachment> placeTrunk(WorldGenLevel level, BiConsumer<BlockPos, BlockState> trunkSetter, RandomSource random,
                                                                int treeHeight, BlockPos origin, TreeFeature tree) {
            placeBelowTrunkBlock(level, trunkSetter, random, origin.below(), tree);
            List<FoliagePlacer.FoliageAttachment> crowns = new ArrayList<>();
            for (int y = 0; y < treeHeight; y++) placeLog(level, trunkSetter, random, origin.above(y), tree);
            crowns.add(new FoliagePlacer.FoliageAttachment(origin.above(treeHeight), 0, false));
            List<Direction> sides = new ArrayList<>(Direction.Plane.HORIZONTAL.stream().toList());
            net.minecraft.util.Util.shuffle(sides, random);
            int stems = 2 + random.nextInt(3);
            for (Direction side : sides.subList(0, Math.min(stems, 4))) {
                int height = treeHeight - 1 - random.nextInt(2);
                int lean = 2 + random.nextInt(Math.max(1, height - 2));  // where the stem steps one further out
                BlockPos pos = origin.above(1).relative(side);
                if (!placeLog(level, trunkSetter, random, pos, tree)) continue;
                for (int y = 2; y < height; y++) {
                    pos = y == lean ? pos.above().relative(random.nextBoolean() ? side : side.getClockWise()) : pos.above();
                    if (!placeLog(level, trunkSetter, random, pos, tree)) break;
                }
                crowns.add(new FoliagePlacer.FoliageAttachment(pos.above(), 0, false));
            }
            return crowns;
        }
    }

    /** Date palm: one trunk that rises straight, then leans a step or two to one side in its upper part; one crown on top. */
    public static class CurvedTrunkPlacer extends TrunkPlacer {
        public static final MapCodec<CurvedTrunkPlacer> CODEC = RecordCodecBuilder.mapCodec(i -> trunkPlacerParts(i).apply(i, CurvedTrunkPlacer::new));

        public CurvedTrunkPlacer(int baseHeight, int heightRandA, int heightRandB) {
            super(baseHeight, heightRandA, heightRandB);
        }

        @Override
        protected TrunkPlacerType<?> type() {
            return CURVED.get();
        }

        @Override
        public List<FoliagePlacer.FoliageAttachment> placeTrunk(WorldGenLevel level, BiConsumer<BlockPos, BlockState> trunkSetter, RandomSource random,
                                                                int treeHeight, BlockPos origin, TreeFeature tree) {
            placeBelowTrunkBlock(level, trunkSetter, random, origin.below(), tree);
            Direction lean = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            int first = treeHeight / 2 + random.nextInt(2), second = random.nextInt(3) == 0 ? treeHeight : treeHeight - 2;
            BlockPos pos = origin;
            for (int y = 0; y < treeHeight; y++) {
                placeLog(level, trunkSetter, random, pos, tree);
                if (y == first || y == second) { // the bend: a log beside this one, and the trunk goes on up from there
                    pos = pos.relative(lean);
                    placeLog(level, trunkSetter, random, pos, tree);
                }
                pos = pos.above();
            }
            return List.of(new FoliagePlacer.FoliageAttachment(pos, 0, false));
        }
    }

    /**
     * A low dome (radius, height like blob leaves) whose rim sheds curtains of leaves up to {@code hang_length} blocks down.
     * Curtains stop where they would get too far from the log to stay alive (leaf distance 7), like vanilla's hanging leaves;
     * measured from the attachment, which is a log on fancy trunks (shortcut: on a straight trunk the log is one lower, so
     * the lowest curtain block may decay; add a log-aware check if a straight-trunk willow is ever wanted).
     */
    public static class WeepingFoliagePlacer extends FoliagePlacer {
        public static final MapCodec<WeepingFoliagePlacer> CODEC = RecordCodecBuilder.mapCodec(i -> foliagePlacerParts(i)
                .and(Codec.intRange(0, 16).fieldOf("height").forGetter(p -> p.height))
                .and(Codec.intRange(0, 8).fieldOf("hang_length").forGetter(p -> p.hangLength))
                .apply(i, WeepingFoliagePlacer::new));
        private final int height, hangLength;

        public WeepingFoliagePlacer(IntProvider radius, IntProvider offset, int height, int hangLength) {
            super(radius, offset);
            this.height = height;
            this.hangLength = hangLength;
        }

        @Override
        protected FoliagePlacerType<?> type() {
            return WEEPING.get();
        }

        @Override
        protected void createFoliage(WorldGenLevel level, FoliageSetter foliageSetter, RandomSource random, TreeFeature tree, int treeHeight,
                                     FoliageAttachment attachment, int foliageHeight, int leafRadius, int offset) {
            BlockPos origin = attachment.pos();
            int radius = leafRadius + attachment.radiusOffsetXZ();
            int bottom = offset - foliageHeight;
            for (int yo = offset; yo >= bottom; yo--) {
                placeLeavesRow(level, foliageSetter, random, tree, origin, yo == offset ? radius - 1 : radius, yo, attachment.doubleTrunk());
            }
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (inside(Math.abs(dx), Math.abs(dz), radius - 1) || !foliageSetter.isSet(pos.setWithOffset(origin, dx, bottom, dz)) || random.nextInt(4) == 0) continue;
                    int length = 1 + random.nextInt(Math.max(1, hangLength));
                    for (int k = 1; k <= length; k++) {
                        pos.move(Direction.DOWN);
                        if (pos.distManhattan(origin) >= 7 || !tryPlaceLeaf(level, foliageSetter, random, tree, pos)) break;
                    }
                }
            }
        }

        private static boolean inside(int dx, int dz, int radius) {
            return (dx + 0.5F) * (dx + 0.5F) + (dz + 0.5F) * (dz + 0.5F) <= radius * radius;
        }

        @Override
        public int foliageHeight(RandomSource random, int treeHeight, TreeFeature tree) {
            return height;
        }

        @Override
        protected boolean shouldSkipLocation(RandomSource random, int dx, int y, int dz, int currentRadius, boolean doubleTrunk) {
            return !inside(dx, dz, currentRadius);
        }
    }

    /**
     * Date palm crown: a tuft on the trunk top and eight fronds (radius long, the diagonals one shorter) running out level
     * and drooping at their ends, so the crown is a star of arching leaves rather than a ball.
     */
    public static class PalmFoliagePlacer extends FoliagePlacer {
        public static final MapCodec<PalmFoliagePlacer> CODEC = RecordCodecBuilder.mapCodec(i -> foliagePlacerParts(i).apply(i, PalmFoliagePlacer::new));

        public PalmFoliagePlacer(IntProvider radius, IntProvider offset) {
            super(radius, offset);
        }

        @Override
        protected FoliagePlacerType<?> type() {
            return PALM.get();
        }

        @Override
        protected void createFoliage(WorldGenLevel level, FoliageSetter foliageSetter, RandomSource random, TreeFeature tree, int treeHeight,
                                     FoliageAttachment attachment, int foliageHeight, int leafRadius, int offset) {
            BlockPos top = attachment.pos().above(offset);
            int radius = leafRadius + attachment.radiusOffsetXZ();
            tryPlaceLeaf(level, foliageSetter, random, tree, top);
            tryPlaceLeaf(level, foliageSetter, random, tree, top.above());
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    boolean diagonal = dx != 0 && dz != 0;
                    int length = diagonal ? radius - 1 : radius - random.nextInt(2) + 1, y = 0;
                    for (int k = 1; k <= length; k++) {
                        // leaves only keep alive through faces: diagonals step like stairs, a drooping tip hangs from the block above it
                        if (diagonal) tryPlaceLeaf(level, foliageSetter, random, tree, top.offset(dx * k, y, dz * (k - 1)));
                        boolean droop = k > 1 && k >= length - 1;
                        if (droop) tryPlaceLeaf(level, foliageSetter, random, tree, top.offset(dx * k, y, dz * k));
                        if (droop) y--;
                        tryPlaceLeaf(level, foliageSetter, random, tree, top.offset(dx * k, y, dz * k));
                    }
                }
            }
        }

        @Override
        public int foliageHeight(RandomSource random, int treeHeight, TreeFeature tree) {
            return 2;
        }

        @Override
        protected boolean shouldSkipLocation(RandomSource random, int dx, int y, int dz, int currentRadius, boolean doubleTrunk) {
            return false;
        }
    }

    /**
     * Umbrella thorn acacia ({@code minecraft:acacia}, so worldgen and saplings), one of three shapes: a young tree with one
     * small crown; a short bole forking into 2-3 limbs that climb outwards to crowns at different heights; or an old leaning
     * trunk with a wide crown and a lower side limb. Every step sideways is a log of its own, so the logs always meet face to face.
     */
    public static class UmbrellaTrunkPlacer extends TrunkPlacer {
        public static final MapCodec<UmbrellaTrunkPlacer> CODEC = RecordCodecBuilder.mapCodec(i -> trunkPlacerParts(i).apply(i, UmbrellaTrunkPlacer::new));

        public UmbrellaTrunkPlacer(int baseHeight, int heightRandA, int heightRandB) {
            super(baseHeight, heightRandA, heightRandB);
        }

        @Override
        protected TrunkPlacerType<?> type() {
            return UMBRELLA_TRUNK.get();
        }

        @Override
        public List<FoliagePlacer.FoliageAttachment> placeTrunk(WorldGenLevel level, BiConsumer<BlockPos, BlockState> trunkSetter, RandomSource random,
                                                                int treeHeight, BlockPos origin, TreeFeature tree) {
            placeBelowTrunkBlock(level, trunkSetter, random, origin.below(), tree);
            List<FoliagePlacer.FoliageAttachment> crowns = new ArrayList<>();
            Direction lean = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            Direction side = random.nextBoolean() ? lean.getClockWise() : lean.getCounterClockWise();
            int shape = random.nextInt(10);
            placeLog(level, trunkSetter, random, origin, tree);
            if (shape < 2) { // young: a thin crooked stem under one small flat crown
                placeLog(level, trunkSetter, random, origin.above(), tree);
                limb(level, trunkSetter, random, tree, crowns, origin.above(), lean, lean, treeHeight - 5 + random.nextInt(2), 1, -2);
            } else if (shape < 7) { // forked: limbs from a low bole, the first the tallest with the widest crown
                int bole = 1 + random.nextInt(2);
                BlockPos fork = origin;
                for (int y = 1; y <= bole; y++) placeLog(level, trunkSetter, random, fork = fork.above(), tree);
                int rise = treeHeight - 1 - bole;
                limb(level, trunkSetter, random, tree, crowns, fork, lean, random.nextBoolean() ? side : lean, rise, 2 + random.nextInt(2), 0);
                limb(level, trunkSetter, random, tree, crowns, fork, lean.getOpposite(), lean.getOpposite(), rise - 2, 3, -1);
                if (random.nextBoolean()) limb(level, trunkSetter, random, tree, crowns, fork, side, side, Math.max(2, rise - 3 - random.nextInt(2)), 2, -2);
            } else { // old: the whole trunk leans to a wide crown, with a limb reaching the other way lower down
                BlockPos fork = origin;
                for (int y = 1; y <= 2; y++) placeLog(level, trunkSetter, random, fork = fork.above(), tree);
                limb(level, trunkSetter, random, tree, crowns, fork, lean, lean, treeHeight - 2, 3, 0);
                limb(level, trunkSetter, random, tree, crowns, fork, lean.getOpposite(), side, treeHeight - 5, 3, -2);
            }
            return crowns;
        }

        /**
         * A limb climbing {@code rise} blocks from {@code from}, stepping {@code reach} blocks sideways on the way (alternating
         * between {@code a} and {@code b}, so two different ones give a diagonal reach); its crown sits on its last log.
         */
        private void limb(WorldGenLevel level, BiConsumer<BlockPos, BlockState> trunkSetter, RandomSource random, TreeFeature tree,
                          List<FoliagePlacer.FoliageAttachment> crowns, BlockPos from, Direction a, Direction b, int rise, int reach, int radiusOffset) {
            BlockPos pos = from, last = null;
            int steps = Math.min(reach, rise), done = 0;
            for (int y = 1; y <= rise; y++) {
                if (done < steps && (random.nextInt(3) != 0 || rise - y < steps - done)) { // mostly outwards early, forced at the end
                    // the elbow: a log beside this one, and the limb climbs on from there (upright grain: no pale log ends on the sides)
                    pos = pos.relative(done % 2 == 0 ? a : b);
                    if (!placeLog(level, trunkSetter, random, pos, tree)) break;
                    done++;
                }
                pos = pos.above();
                if (!placeLog(level, trunkSetter, random, pos, tree)) break;
                last = pos;
            }
            if (last != null) crowns.add(new FoliagePlacer.FoliageAttachment(last.above(), radiusOffset, false));
        }
    }

    /**
     * A flat, thin umbrella crown on a limb end: a wide ragged plate at the attachment, a smaller cap one block up and a few
     * tufts under the middle. The plate stops 5 steps (x + z) from the limb so no leaf is ever far enough to decay.
     */
    public static class UmbrellaFoliagePlacer extends FoliagePlacer {
        public static final MapCodec<UmbrellaFoliagePlacer> CODEC = RecordCodecBuilder.mapCodec(i -> foliagePlacerParts(i).apply(i, UmbrellaFoliagePlacer::new));

        public UmbrellaFoliagePlacer(IntProvider radius, IntProvider offset) {
            super(radius, offset);
        }

        @Override
        protected FoliagePlacerType<?> type() {
            return UMBRELLA.get();
        }

        @Override
        protected void createFoliage(WorldGenLevel level, FoliageSetter foliageSetter, RandomSource random, TreeFeature tree, int treeHeight,
                                     FoliageAttachment attachment, int foliageHeight, int leafRadius, int offset) {
            BlockPos origin = attachment.pos().above(offset);
            int radius = leafRadius + attachment.radiusOffsetXZ();
            placeLeavesRow(level, foliageSetter, random, tree, origin, radius, 0, false);
            placeLeavesRow(level, foliageSetter, random, tree, origin, Math.max(1, radius - 2), 1, false);
            placeLeavesRow(level, foliageSetter, random, tree, origin, 1, -1, false);
        }

        @Override
        public int foliageHeight(RandomSource random, int treeHeight, TreeFeature tree) {
            return 2;
        }

        @Override
        protected boolean shouldSkipLocation(RandomSource random, int dx, int y, int dz, int currentRadius, boolean doubleTrunk) {
            if (y < 0) return dx + dz > 1 || dx + dz == 1 && random.nextBoolean(); // the tufts
            if (dx + dz > (y == 0 ? 5 : 4)) return true;
            int d = dx * dx + dz * dz, edge = currentRadius * currentRadius + currentRadius;
            return d > edge || d > edge - currentRadius && random.nextInt(3) == 0; // a ragged rim
        }
    }

    /**
     * Moonwood: a bole flared at the foot (roots running out along the ground, the lowest logs thickened on a side or two),
     * which may sway a step on the way up, then 3-5 limbs that leave it in its upper half and climb outwards on a curve,
     * each drifting round as it goes, leaning less as it reaches, and sometimes forking; every limb end and the top carry a crown.
     */
    public static class MoonwoodTrunkPlacer extends TrunkPlacer {
        public static final MapCodec<MoonwoodTrunkPlacer> CODEC = RecordCodecBuilder.mapCodec(i -> trunkPlacerParts(i).apply(i, MoonwoodTrunkPlacer::new));

        public MoonwoodTrunkPlacer(int baseHeight, int heightRandA, int heightRandB) {
            super(baseHeight, heightRandA, heightRandB);
        }

        @Override
        protected TrunkPlacerType<?> type() {
            return MOONWOOD_TRUNK.get();
        }

        @Override
        public List<FoliagePlacer.FoliageAttachment> placeTrunk(WorldGenLevel level, BiConsumer<BlockPos, BlockState> trunkSetter, RandomSource random,
                                                                int treeHeight, BlockPos origin, TreeFeature tree) {
            // never a wild one inside The Old Ward (a sapling planted there still grows: that is a ServerLevel, not worldgen)
            if (level instanceof net.minecraft.server.level.WorldGenRegion && com.mechanical.worldgen.WardLine.mayBeInside(level, origin.getX(), origin.getZ()))
                return List.of();
            placeBelowTrunkBlock(level, trunkSetter, random, origin.below(), tree);
            List<FoliagePlacer.FoliageAttachment> crowns = new ArrayList<>();
            // the flared foot: roots out along the ground (grain along the root), thickening on the lowest logs
            List<Direction> sides = new ArrayList<>(Direction.Plane.HORIZONTAL.stream().toList());
            net.minecraft.util.Util.shuffle(sides, random);
            int roots = 2 + random.nextInt(3);
            for (int k = 0; k < 4; k++) {
                Direction d = sides.get(k);
                if (k < roots) {
                    // lying, never upright: TreeFelling reads upright logs on the ground beside a trunk as a row of posts
                    Function<BlockState, BlockState> root = s -> barkAllRound(s).trySetValue(RotatedPillarBlock.AXIS, d.getAxis());
                    placeLog(level, trunkSetter, random, origin.relative(d), tree, root);
                    if (random.nextInt(3) == 0) placeLog(level, trunkSetter, random, origin.relative(d, 2), tree, root);
                }
                if (k < 2) for (int y = 1; y <= (k == 0 ? 2 : 1); y++) placeLog(level, trunkSetter, random, origin.relative(d).above(y), tree);
            }
            // the bole, which may sway one step once
            int sway = random.nextBoolean() ? 3 + random.nextInt(Math.max(1, treeHeight - 5)) : -1;
            Direction swayDir = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            BlockPos pos = origin;
            List<BlockPos> bole = new ArrayList<>();
            for (int y = 0; y < treeHeight; y++) {
                placeLog(level, trunkSetter, random, pos, tree);
                bole.add(pos);
                if (y == sway) {
                    pos = pos.relative(swayDir);
                    placeLog(level, trunkSetter, random, pos, tree);
                }
                pos = pos.above();
            }
            BlockPos top = bole.get(bole.size() - 1);
            crowns.add(new FoliagePlacer.FoliageAttachment(top.above(), 1, false));
            // the limbs, spread round the bole with some jitter
            int limbs = 3 + random.nextInt(3);
            double start = random.nextDouble() * Math.PI * 2;
            // each limb leaves the bole at its own height (no cross of limbs at one level), the lowest the longest
            List<Integer> heights = new ArrayList<>();
            for (int y = Math.max(3, treeHeight / 2); y < treeHeight - 1; y++) heights.add(y);
            net.minecraft.util.Util.shuffle(heights, random);
            for (int i = 0; i < limbs; i++) {
                double angle = start + i * Math.PI * 2 / limbs + (random.nextDouble() - 0.5) * 0.8;
                int from = heights.isEmpty() ? treeHeight - 2 : heights.get(i % heights.size());
                BlockPos base = bole.get(Math.min(from, bole.size() - 1));
                limb(level, trunkSetter, random, tree, crowns, base, angle, 0.9 + random.nextDouble() * 0.5, 3 + random.nextInt(3), true);
            }
            return crowns;
        }

        /** The same wood with bark on every face (log -> wood), for roots and limbs: no pale cut ends showing on their sides. */
        static BlockState barkAllRound(BlockState log) {
            var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(log.getBlock());
            return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(id.withPath(id.getPath().replace("_log", "_wood")))
                    .map(b -> b.defaultBlockState()).orElse(log);
        }

        /** One limb: walks out from {@code base} along a curve, face-connected log by log; may fork once. */
        protected void limb(WorldGenLevel level, BiConsumer<BlockPos, BlockState> trunkSetter, RandomSource random, TreeFeature tree,
                          List<FoliagePlacer.FoliageAttachment> crowns, BlockPos base, double angle, double rise, int length, boolean mayFork) {
            double x = base.getX() + 0.5, y = base.getY() + 0.5, z = base.getZ() + 0.5;
            double turn = (random.nextDouble() - 0.5) * 0.5;
            BlockPos at = base;
            int forkAt = mayFork && random.nextInt(3) != 0 ? 2 + random.nextInt(Math.max(1, length - 2)) : -1;
            for (int step = 0; step < length; step++) {
                x += Math.cos(angle);
                z += Math.sin(angle);
                y += rise;
                angle += turn + (random.nextDouble() - 0.5) * 0.3;
                rise *= 0.8; // it reaches out more than up as it goes
                BlockPos next = BlockPos.containing(x, y, z);
                // face-connected walk to the next cell: up first, then across (grain follows each move)
                while (!at.equals(next)) {
                    Direction move = at.getY() < next.getY() ? Direction.UP
                            : at.getX() != next.getX() ? (next.getX() > at.getX() ? Direction.EAST : Direction.WEST)
                            : at.getZ() != next.getZ() ? (next.getZ() > at.getZ() ? Direction.SOUTH : Direction.NORTH) : Direction.DOWN;
                    at = at.relative(move);
                    if (level.isStateAtPosition(at, st -> st.is(net.minecraft.tags.BlockTags.LOGS))) continue; // through the bole or another limb
                    if (!placeLog(level, trunkSetter, random, at, tree, MoonwoodTrunkPlacer::barkAllRound)) {
                        crowns.add(new FoliagePlacer.FoliageAttachment(at.relative(move.getOpposite()), -1, false));
                        return;
                    }
                }
                if (step == forkAt) limb(level, trunkSetter, random, tree, crowns, at, angle + (random.nextBoolean() ? 0.9 : -0.9), rise + 0.3, Math.max(2, length - step - 1), false);
            }
            crowns.add(new FoliagePlacer.FoliageAttachment(at, random.nextInt(3) - 1, false));
        }
    }

    /**
     * Moonwood crown: an irregular, rounded cluster round each limb end (taller above than below), its edge broken by
     * chance, a ragged underside, and strands of leaves trailing below it. Every leaf stays within 6 steps of its log, so
     * none decays.
     */
    public static class MoonwoodFoliagePlacer extends FoliagePlacer {
        public static final MapCodec<MoonwoodFoliagePlacer> CODEC = RecordCodecBuilder.mapCodec(i -> foliagePlacerParts(i)
                .and(Codec.intRange(0, 8).fieldOf("hang_length").forGetter(p -> p.hangLength))
                .apply(i, MoonwoodFoliagePlacer::new));
        private final int hangLength;

        public MoonwoodFoliagePlacer(IntProvider radius, IntProvider offset, int hangLength) {
            super(radius, offset);
            this.hangLength = hangLength;
        }

        @Override
        protected FoliagePlacerType<?> type() {
            return MOONWOOD_FOLIAGE.get();
        }

        @Override
        protected void createFoliage(WorldGenLevel level, FoliageSetter foliageSetter, RandomSource random, TreeFeature tree, int treeHeight,
                                     FoliageAttachment attachment, int foliageHeight, int leafRadius, int offset) {
            BlockPos origin = attachment.pos().above(offset);
            double r = Math.max(1.5, leafRadius + attachment.radiusOffsetXZ() + random.nextDouble() * 0.8);
            double up = 1.6 + random.nextDouble() * 0.8, down = 1.0 + random.nextDouble() * 0.6;
            // a lopsided centre, so no two crowns are the same round ball
            double cx = (random.nextDouble() - 0.5) * 0.8, cz = (random.nextDouble() - 0.5) * 0.8;
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            List<BlockPos> under = new ArrayList<>();
            int R = (int) Math.ceil(r) + 1;
            for (int dy = -2; dy <= 3; dy++) {
                for (int dx = -R; dx <= R; dx++) {
                    for (int dz = -R; dz <= R; dz++) {
                        if (Math.abs(dx) + Math.abs(dz) + Math.abs(dy) > 6) continue;
                        double h = ((dx - cx) * (dx - cx) + (dz - cz) * (dz - cz)) / (r * r);
                        double v = dy >= 0 ? dy / up : -dy / down;
                        double d = h + v * v;
                        double edge = 1.0 + (random.nextDouble() - 0.5) * 0.45 - (dy < 0 ? 0.25 * random.nextDouble() : 0); // ragged rim, more under
                        if (d > edge) continue;
                        if (tryPlaceLeaf(level, foliageSetter, random, tree, pos.setWithOffset(origin, dx, dy, dz))) {
                            if (!foliageSetter.isSet(pos.below()) && !level.isStateAtPosition(pos.below(), st -> st.is(net.minecraft.tags.BlockTags.LOGS)))
                                under.add(pos.immutable());
                        }
                    }
                }
            }
            // trailing strands under the crown (weeping), never further than leaves can live
            for (BlockPos u : under) {
                if (random.nextInt(4) != 0) continue;
                int length = 1 + random.nextInt(Math.max(1, hangLength));
                pos.set(u);
                for (int k = 0; k < length; k++) {
                    pos.move(Direction.DOWN);
                    if (pos.distManhattan(attachment.pos()) > 6 || !tryPlaceLeaf(level, foliageSetter, random, tree, pos)) break;
                }
            }
        }

        @Override
        public int foliageHeight(RandomSource random, int treeHeight, TreeFeature tree) {
            return 4;
        }

        @Override
        protected boolean shouldSkipLocation(RandomSource random, int dx, int y, int dz, int currentRadius, boolean doubleTrunk) {
            return false;
        }
    }

    /**
     * The fruit trees' trunk (fig, mango, carob ... scripts/gen_trees.py): a bole, then {@code limbs} crooked limbs
     * (the moonwood's) spread round its top, each climbing {@code rise} per step out; {@code leader} logs carry the trunk
     * on above the fork (0: the bole just splits), {@code flare} thickens the foot of an old bole.
     */
    public static class LimbedTrunkPlacer extends MoonwoodTrunkPlacer {
        public static final MapCodec<LimbedTrunkPlacer> CODEC = RecordCodecBuilder.mapCodec(i -> trunkPlacerParts(i)
                .and(IntProviders.codec(1, 6).fieldOf("limbs").forGetter(p -> p.limbs))
                .and(IntProviders.codec(1, 8).fieldOf("length").forGetter(p -> p.length))
                .and(Codec.floatRange(0, 2).fieldOf("rise").forGetter(p -> p.rise))
                .and(Codec.intRange(0, 8).fieldOf("leader").forGetter(p -> p.leader))
                .and(Codec.BOOL.fieldOf("flare").forGetter(p -> p.flare))
                .apply(i, LimbedTrunkPlacer::new));
        private final IntProvider limbs, length;
        private final float rise;
        private final int leader;
        private final boolean flare;

        public LimbedTrunkPlacer(int baseHeight, int heightRandA, int heightRandB, IntProvider limbs, IntProvider length, float rise,
                                 int leader, boolean flare) {
            super(baseHeight, heightRandA, heightRandB);
            this.limbs = limbs;
            this.length = length;
            this.rise = rise;
            this.leader = leader;
            this.flare = flare;
        }

        @Override
        protected TrunkPlacerType<?> type() {
            return LIMBED.get();
        }

        @Override
        public List<FoliagePlacer.FoliageAttachment> placeTrunk(WorldGenLevel level, BiConsumer<BlockPos, BlockState> trunkSetter, RandomSource random,
                                                                int treeHeight, BlockPos origin, TreeFeature tree) {
            placeBelowTrunkBlock(level, trunkSetter, random, origin.below(), tree);
            List<FoliagePlacer.FoliageAttachment> crowns = new ArrayList<>();
            for (int y = 0; y < treeHeight + leader; y++) placeLog(level, trunkSetter, random, origin.above(y), tree);
            if (flare) {
                Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(random);
                for (Direction side : List.of(d, d.getClockWise()))
                    placeLog(level, trunkSetter, random, origin.relative(side), tree, MoonwoodTrunkPlacer::barkAllRound);
            }
            if (leader > 0) crowns.add(new FoliagePlacer.FoliageAttachment(origin.above(treeHeight + leader - 1), 0, false));
            BlockPos fork = origin.above(treeHeight - 1);
            int count = limbs.sample(random);
            double start = random.nextDouble() * Math.PI * 2;
            for (int i = 0; i < count; i++) {
                double angle = start + i * Math.PI * 2 / count + (random.nextDouble() - 0.5) * 0.7;
                limb(level, trunkSetter, random, tree, crowns, fork, angle, rise, length.sample(random), false);
            }
            return crowns;
        }
    }

    /**
     * A leaf lobe round a log: {@code radius} wide, reaching {@code up} above and {@code down} below it, its rim broken by
     * {@code ragged}, with strands up to {@code hang} long. {@code tiers}: only every second layer, each wider than the one
     * above (the pawpaw's whorls). No leaf is more than 5 steps from the lobe's log, so none decays.
     */
    public static class LobeFoliagePlacer extends FoliagePlacer {
        public static final MapCodec<LobeFoliagePlacer> CODEC = RecordCodecBuilder.mapCodec(i -> foliagePlacerParts(i)
                .and(Codec.intRange(0, 4).fieldOf("up").forGetter(p -> p.up))
                .and(Codec.intRange(0, 4).fieldOf("down").forGetter(p -> p.down))
                .and(Codec.floatRange(0, 1).fieldOf("ragged").forGetter(p -> p.ragged))
                .and(Codec.intRange(0, 4).fieldOf("hang").forGetter(p -> p.hang))
                .and(Codec.BOOL.fieldOf("tiers").forGetter(p -> p.tiers))
                .apply(i, LobeFoliagePlacer::new));
        private final int up, down, hang;
        private final float ragged;
        private final boolean tiers;

        public LobeFoliagePlacer(IntProvider radius, IntProvider offset, int up, int down, float ragged, int hang, boolean tiers) {
            super(radius, offset);
            this.up = up;
            this.down = down;
            this.ragged = ragged;
            this.hang = hang;
            this.tiers = tiers;
        }

        @Override
        protected FoliagePlacerType<?> type() {
            return LOBE.get();
        }

        @Override
        protected void createFoliage(WorldGenLevel level, FoliageSetter foliageSetter, RandomSource random, TreeFeature tree, int treeHeight,
                                     FoliageAttachment attachment, int foliageHeight, int leafRadius, int offset) {
            BlockPos origin = attachment.pos().above(offset);
            int r = Math.max(1, leafRadius + Math.min(0, attachment.radiusOffsetXZ()));
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            List<BlockPos> under = new ArrayList<>();
            for (int dy = up; dy >= -down; dy--) { // top down, so every leaf has its way back to the log placed before the tips
                if (tiers && ((up - dy) & 1) == 1) {
                    tryPlaceLeaf(level, foliageSetter, random, tree, pos.setWithOffset(origin, 0, dy, 0));
                    continue;
                }
                double wide = tiers ? Math.min(r, 1 + (up - dy) / 2) + 0.4
                        : (r + 0.4) * Math.sqrt(Math.max(0, 1 - Math.pow(dy / ((dy >= 0 ? up : down) + 0.7), 2)));
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        // a tiered crown hangs round the trunk itself, so only the way sideways counts there
                        if (Math.abs(dx) + Math.abs(dz) + (tiers ? 0 : Math.abs(dy)) > 5) continue;
                        double d = Math.sqrt(dx * dx + dz * dz);
                        if (d > wide || d > wide - 0.8 && random.nextFloat() < ragged) continue;
                        if (tryPlaceLeaf(level, foliageSetter, random, tree, pos.setWithOffset(origin, dx, dy, dz)) && dy == -down && d >= 1)
                            under.add(pos.immutable());
                    }
                }
            }
            for (BlockPos u : under) {
                if (hang == 0 || random.nextInt(3) != 0) continue;
                pos.set(u);
                for (int k = 1 + random.nextInt(hang); k > 0; k--) {
                    pos.move(Direction.DOWN);
                    if (pos.distManhattan(origin) > 5 || !tryPlaceLeaf(level, foliageSetter, random, tree, pos)) break;
                }
            }
        }

        @Override
        public int foliageHeight(RandomSource random, int treeHeight, TreeFeature tree) {
            return up + down;
        }

        @Override
        protected boolean shouldSkipLocation(RandomSource random, int dx, int y, int dz, int currentRadius, boolean doubleTrunk) {
            return false;
        }
    }

    private TreeShapes() {}
}
