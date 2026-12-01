package com.mechanical.worldgen;

import com.mechanical.Deadwood;
import com.mechanical.Mechanical;
import com.mechanical.RockBlock;
import com.mechanical.people.Miners;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;

/**
 * Traces of people under ground (docs/caves-upgrade-plan.md phase 3). {@link Kind#OLD_MINE}: a Stone Age gallery driven
 * from a cave into the rock, propped with rotten Deadwood frames (some broken, a beam fallen, shelf fungus on the posts),
 * cobwebs in the corners, a cave-in halfway and its end collapsed; our own, rarer than vanilla's mineshafts (which stay).
 * {@link Kind#COLLAPSED_CAMP}: a Miner camp (people.Miners, MinerCamp) the roof came down on: the fire cold, the bed
 * half buried, the chest of chests/miner_camp still there, and his bones. {@link Kind#OFFERING}: deep down, a stone slab
 * altar with a skull and candles, an offering pot (chests/cave_offering), bone piles, a ring of stones and handprints on
 * the wall. Placement: scripts/gen_cave_content.py.
 */
final class CaveTraces extends StoneAgeFeature {
    enum Kind { OLD_MINE, COLLAPSED_CAMP, OFFERING }

    static final CaveTraces OLD_MINE = new CaveTraces(Kind.OLD_MINE), COLLAPSED_CAMP = new CaveTraces(Kind.COLLAPSED_CAMP),
            OFFERING = new CaveTraces(Kind.OFFERING);
    /** Gallery length (blocks into the rock) and the frame spacing; offerings only below OFFERING_TOP. */
    static final int MINE_MIN = 12, MINE_MAX = 20, MINE_COVER = 12, FRAME_EVERY = 4, OFFERING_TOP = -10;

    private final Kind kind;
    private final MapCodec<CaveTraces> codec;

    private CaveTraces(Kind kind) {
        this.kind = kind;
        this.codec = MapCodec.unit(this);
    }

    @Override
    public MapCodec<CaveTraces> codec() {
        return codec;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        return switch (kind) {
            case OLD_MINE -> mine(level, random, origin);
            case COLLAPSED_CAMP -> camp(level, random, origin);
            case OFFERING -> offering(level, generator, random, origin);
        };
    }

    // ---------------------------------------------------------------- old mine gallery
    static boolean mine(WorldGenLevel level, RandomSource random, BlockPos origin) {
        BlockPos c = CaveClutter.floor(level, origin, 16);
        if (c == null || CaveClutter.top(level, c) - c.getY() < MINE_COVER) return false;
        Direction d = null;
        for (Direction t : Direction.Plane.HORIZONTAL) {
            BlockPos w = c.relative(t, 2);
            if (rock(level, w) && rock(level, w.above()) && rock(level, w.above(2)) && rock(level, c.relative(t, 6)) && rock(level, c.relative(t, 10).above())) {
                d = t;
                break;
            }
        }
        if (d == null) return false;
        Direction side = d.getClockWise();
        int length = MINE_MIN + random.nextInt(MINE_MAX - MINE_MIN + 1);
        int caveIn = 6 + random.nextInt(4);
        BlockState rockState = level.getBlockState(c.below());
        Block loose = CaveClutter.loose(rockState);
        int dug = 0;
        for (int i = 1; i <= length; i++) {
            BlockPos mid = c.relative(d, i);
            if (!CaveLandmarks.reach(origin, mid.relative(side, 1)) || !CaveLandmarks.reach(origin, mid.relative(side, -1))) break;
            if (!level.getBlockState(mid.below()).isSolidRender() || !level.getBlockState(mid.relative(side).below()).isSolidRender()
                    || !level.getBlockState(mid.relative(side, -1).below()).isSolidRender() || !rock(level, mid.above(3))) break; // a void or no roof: they stopped here
            boolean wet = false;
            for (int w = -1; w <= 1; w++) for (int h = 0; h <= 2; h++) wet |= !level.getFluidState(mid.relative(side, w).above(h)).isEmpty();
            if (wet) break;
            for (int w = -1; w <= 1; w++) for (int h = 0; h <= 2; h++) {
                BlockPos p = mid.relative(side, w).above(h);
                if (h == 2 && w != 0 && random.nextInt(3) == 0) continue; // rough, rounded roof edges
                set(level, p, AIR);
            }
            dug = i;
        }
        if (dug < 6) return dug > 0;
        BlockState post = Deadwood.DEADWOOD.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        BlockState beam = Deadwood.DEADWOOD.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, side.getAxis());
        for (int i = 2; i < dug - 2; i += FRAME_EVERY) {
            BlockPos mid = c.relative(d, i);
            BlockPos left = mid.relative(side, -1), right = mid.relative(side, 1);
            int broken = random.nextInt(4); // 0: a post rotted through and the beam came down
            set(level, left, post);
            set(level, left.above(), post);
            if (broken != 0) {
                set(level, right, post);
                set(level, right.above(), post);
                for (int w = -1; w <= 1; w++) set(level, mid.relative(side, w).above(2), beam);
            } else {
                set(level, right, random.nextBoolean() ? Deadwood.BROKEN_DEADWOOD.get().defaultBlockState() : AIR);
                set(level, mid.relative(d), Deadwood.DEADWOOD.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, d.getAxis())); // the fallen beam
            }
            if (random.nextInt(3) == 0) fungus(level, left.relative(d), d);
            if (random.nextInt(3) == 0) set(level, mid.relative(side, random.nextBoolean() ? 1 : -1).above(2).relative(d.getOpposite()), Blocks.COBWEB.defaultBlockState());
        }
        // a cave-in halfway: a heap of the rock down the middle, passable over the top
        if (dug > caveIn + 3) heap(level, random, c.relative(d, caveIn), side, loose, rockState, 1);
        // the end came down: rubble up to the roof
        heap(level, random, c.relative(d, dug), side, loose, rockState, 2);
        heap(level, random, c.relative(d, dug - 1), side, loose, rockState, 1);
        // what the miners left: loose flint, a dead torch on the wall
        for (int i = 0; i < 3; i++) rock(level, random, c.relative(d, 2 + random.nextInt(Math.max(1, dug - 4))).relative(side, random.nextInt(3) - 1), Mechanical.LOOSE_FLINT.get());
        BlockPos torch = c.relative(d, 1 + random.nextInt(Math.max(1, dug - 3))).relative(side, 1).above();
        if (level.getBlockState(torch).isAir() && level.getBlockState(torch.relative(side)).isSolidRender())
            set(level, torch, Mechanical.UNLIT_WALL_TORCH.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, side.getOpposite()));
        Decor.logPlaced("old_mine", c);
        return true;
    }

    private static boolean rock(WorldGenLevel level, BlockPos p) {
        return level.getBlockState(p).is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD);
    }

    private static void fungus(WorldGenLevel level, BlockPos p, Direction away) {
        if (level.getBlockState(p).isAir()) set(level, p, Deadwood.SHELF_FUNGUS.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, away));
    }

    /** Fallen rock across the gallery at mid: up to `high` blocks of cobble and gravel, loose rocks on top. */
    private static void heap(WorldGenLevel level, RandomSource random, BlockPos mid, Direction side, Block loose, BlockState rock, int high) {
        BlockState cobble = cobble(rock);
        for (int w = -1; w <= 1; w++) {
            BlockPos p = mid.relative(side, w);
            int h = high - (w != 0 && random.nextBoolean() ? 1 : 0);
            for (int y = 0; y < h; y++) set(level, p.above(y), random.nextInt(3) == 0 ? Blocks.GRAVEL.defaultBlockState() : cobble);
            if (level.getBlockState(p.above(h)).isAir() && random.nextBoolean()) set(level, p.above(h), loose.defaultBlockState().setValue(RockBlock.SIZE, 1 + random.nextInt(3)));
        }
    }

    private static BlockState cobble(BlockState rock) {
        var id = BuiltInRegistries.BLOCK.getKey(rock.getBlock());
        return BuiltInRegistries.BLOCK.getOptional(id.withPath("cobbled_" + id.getPath())).map(Block::defaultBlockState)
                .orElse(rock.is(Blocks.DEEPSLATE) ? Blocks.COBBLED_DEEPSLATE.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState());
    }

    // ---------------------------------------------------------------- collapsed Miner camp
    static boolean camp(WorldGenLevel level, RandomSource random, BlockPos origin) {
        BlockPos c = CaveClutter.floor(level, origin, 16);
        if (c == null || c.getY() > Miners.TOP || !CaveClutter.roomy(level, c, 2) || CaveLandmarks.headroom(level, c, 4) < 4) return false;
        Direction side = randomSide(random);
        BlockState rock = level.getBlockState(c.below());
        Block loose = CaveClutter.loose(rock);
        set(level, c, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
        BlockPos foot = c.relative(side, 2).relative(side.getClockWise());
        Direction head = side.getClockWise();
        var bed = Blocks.STRAW_BED.defaultBlockState().setValue(AbstractBedBlock.FACING, head);
        if (level.getBlockState(foot).isAir() && level.getBlockState(foot.relative(head)).isAir()) {
            set(level, foot, bed.setValue(AbstractBedBlock.PART, BedPart.FOOT));
            set(level, foot.relative(head), bed.setValue(AbstractBedBlock.PART, BedPart.HEAD));
        }
        BlockPos chest = c.relative(side.getOpposite(), 2);
        set(level, chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, side));
        RandomizableContainer.setBlockEntityLootTable(level, random, chest,
                ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "chests/miner_camp")));
        // the roof fell on the bed side: a heap, highest where it hit, burying the bed's head end
        BlockPos hit = c.relative(side, 3).relative(head, 2);
        BlockState cobble = cobble(rock);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                double r = Math.sqrt(dx * dx + dz * dz) + random.nextDouble() * 0.8;
                if (r > 3.2) continue;
                BlockPos col = CaveClutter.floor(level, hit.offset(dx, 1, dz), 3);
                if (col == null || col.distManhattan(c) < 2) continue;
                int h = r < 1.2 ? 3 : r < 2.2 ? 2 : 1;
                for (int y = 0; y < h; y++) {
                    BlockPos p = col.above(y);
                    if (level.getBlockState(p).isAir() || level.getBlockState(p).is(Blocks.STRAW_BED))
                        set(level, p, y == h - 1 && random.nextBoolean() ? Blocks.GRAVEL.defaultBlockState() : cobble);
                }
                if (level.getBlockState(col.above(h)).isAir() && random.nextInt(3) == 0) rock(level, random, col.above(h), loose);
            }
        }
        // what is left of him, at the edge of the heap
        BlockPos bones = CaveClutter.floor(level, c.relative(side, 1).relative(head, -1), 2);
        if (bones != null) onGround(level, bones, Structures.RIB_CAGE.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, head));
        BlockPos pile = CaveClutter.floor(level, c.relative(head, -2), 2);
        if (pile != null) onGround(level, pile, Mechanical.BONE_PILE.get().defaultBlockState());
        for (int i = 0; i < 6; i++) {
            BlockPos p = CaveClutter.floor(level, c.offset(random.nextInt(9) - 4, 1, random.nextInt(9) - 4), 3);
            if (p != null) rock(level, random, p, loose);
        }
        Decor.logPlaced("collapsed_miner_camp", c);
        return true;
    }

    // ---------------------------------------------------------------- offering place
    static boolean offering(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        BlockPos c = CaveClutter.floor(level, origin, 16);
        if (c == null || c.getY() > OFFERING_TOP) return Decor.reject("cave_offering:no_floor") != null;
        if (!CaveClutter.roomy(level, c, 1)) return Decor.reject("cave_offering:not_flat") != null;
        if (CaveLandmarks.headroom(level, c, 3) < 3) return Decor.reject("cave_offering:low") != null;
        BlockState rock = level.getBlockState(c.below());
        Block loose = CaveClutter.loose(rock);
        var id = BuiltInRegistries.BLOCK.getKey(rock.getBlock());
        BlockState slab = BuiltInRegistries.BLOCK.getOptional(id.withPath(id.getPath() + "_slab")).map(Block::defaultBlockState)
                .filter(s -> s.getBlock() instanceof SlabBlock).orElse(Blocks.COBBLESTONE_SLAB.defaultBlockState()).setValue(SlabBlock.TYPE, SlabType.TOP);
        Direction face = randomSide(random);
        // the altar: a slab table two wide, a skull on one end, stubs of candles on the other
        BlockPos second = c.relative(face.getClockWise());
        if (!level.getBlockState(second).isAir()) return false;
        set(level, c, slab);
        set(level, second, slab);
        set(level, c.above(), Blocks.SKELETON_SKULL.defaultBlockState().setValue(SkullBlock.ROTATION, random.nextInt(16)));
        set(level, second.above(), Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 1 + random.nextInt(3)).setValue(CandleBlock.LIT, false));
        pot(level, random, c.relative(face, 1), "cave_offering");
        // bone piles about it and a ring of stones round the lot
        for (int i = 0; i < 3; i++) {
            BlockPos p = CaveClutter.floor(level, c.offset(random.nextInt(5) - 2, 1, random.nextInt(5) - 2), 2);
            if (p != null && p.distManhattan(c) > 1) onGround(level, p, Mechanical.BONE_PILE.get().defaultBlockState());
        }
        for (int a = 0; a < 12; a++) {
            double t = a * Math.PI * 2 / 12;
            BlockPos p = CaveClutter.floor(level, c.offset((int) Math.round(Math.cos(t) * 3), 1, (int) Math.round(Math.sin(t) * 3)), 2);
            if (p != null) rock(level, random, p, loose);
        }
        CaveFinds.PAINTINGS.place(level, generator, random, c); // handprints and beasts on the walls round it
        Decor.logPlaced("cave_offering", c);
        return true;
    }
}
