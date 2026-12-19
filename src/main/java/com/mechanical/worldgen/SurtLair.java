package com.mechanical.worldgen;

import com.mechanical.Mechanical;
import com.mechanical.deepfolk.DeepFolk;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;

/**
 * Surt's lair (docs/caves-upgrade-plan.md phase 4b): a burnt hall on the Underworld's floor by the lava sea. One per region
 * of {@link #REGION}x{@link #REGION} chunks (about 770 blocks): the region's one chosen chunk ({@link #chosen}, from the
 * world seed) builds it if it finds a floor there near the lava ({@link #site}). A round platform of cracked blackstone
 * bricks {@link #R} blocks across the radius on basalt footings, a dome of air cut over it, a ring of broken walls with a
 * gate, basalt pillars carrying fire bowls, an aisle between magma blocks up to a two-step dais, and on it his throne of
 * blackstone and gilded blackstone; a hoard chest beside it (chests/surt_hoard), bones on the floor, and Surt sitting on the
 * throne ({@link com.mechanical.deepfolk.Surt#setThrone}). Placement (every chunk of the nether biomes): gen_deep_folk.py.
 */
public final class SurtLair extends StoneAgeFeature {
    static final MapCodec<SurtLair> CODEC = MapCodec.unit(SurtLair::new);
    public static final int REGION = 48, R = 9;
    /** The floor it looks for: near the lava sea (at y -220), never in the band or the roof. */
    static final int LOW = -226, HIGH = -160, BEST = -212;

    @Override
    public MapCodec<SurtLair> codec() {
        return CODEC;
    }

    /** The one chunk of its region that may hold a lair (8..40 chunks into the region on both axes, from the seed). */
    public static boolean chosen(long seed, int cx, int cz) {
        int rx = Math.floorDiv(cx, REGION), rz = Math.floorDiv(cz, REGION);
        long h = seed ^ (rx * 0x9E3779B97F4A7C15L) ^ (rz * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        int ox = 8 + (int) Math.floorMod(h, (long) (REGION - 16)), oz = 8 + (int) Math.floorMod(h >>> 20, (long) (REGION - 16));
        return cx == rx * REGION + ox && cz == rz * REGION + oz;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        ChunkPos chunk = ChunkPos.containing(origin);
        if (!chosen(level.getSeed(), chunk.x(), chunk.z())) return false;
        BlockPos c = site(level, chunk);
        if (c == null || RoadKeep.siteOnRoad(level, generator, c.getX(), c.getZ())) return false; // a lair is no road
        build(level, random, c, Direction.Plane.HORIZONTAL.getRandomDirection(random));
        return true;
    }

    /** A floor in the chunk (9 columns tried) with room over it, the one closest to {@link #BEST}; null if none. */
    static BlockPos site(WorldGenLevel level, ChunkPos chunk) {
        BlockPos best = null;
        for (int sx = 4; sx <= 12; sx += 4) for (int sz = 4; sz <= 12; sz += 4) {
            int x = chunk.getMinBlockX() + sx, z = chunk.getMinBlockZ() + sz;
            for (int y = HIGH; y >= LOW; y--) {
                BlockPos p = new BlockPos(x, y, z);
                if (!level.getBlockState(p.below()).isSolid() || !level.getFluidState(p.below()).isEmpty()) continue;
                boolean room = true;
                for (int up = 0; up < 6 && room; up++) room = level.getBlockState(p.above(up)).isAir();
                if (room && (best == null || Math.abs(y - BEST) < Math.abs(best.getY() - BEST))) best = p;
                if (room) break;
            }
        }
        return best;
    }

    /** f: forward (from the throne to the gate), b: across. */
    private static BlockPos at(BlockPos c, Direction f, int fw, int y, int b) {
        return c.relative(f, fw).relative(f.getClockWise(), b).above(y);
    }

    /** The lair round floor centre c, the throne at the back (opposite {@code f}). */
    public static void build(WorldGenLevel level, RandomSource random, BlockPos c, Direction f) {
        BlockState bricks = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), cracked = Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState(),
                black = Blocks.BLACKSTONE.defaultBlockState(), polished = Blocks.POLISHED_BLACKSTONE.defaultBlockState(),
                gilded = Blocks.GILDED_BLACKSTONE.defaultBlockState(), basalt = Blocks.POLISHED_BASALT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y),
                magma = Blocks.MAGMA_BLOCK.defaultBlockState();
        // platform on footings, the dome of air over it
        for (int dx = -R - 1; dx <= R + 1; dx++) for (int dz = -R - 1; dz <= R + 1; dz++) {
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d > R + 0.5) continue;
            BlockPos p = c.offset(dx, -1, dz);
            int pick = random.nextInt(14);
            set(level, p, pick < 3 ? cracked : pick == 3 ? black : bricks);
            for (int i = 1; i < 40; i++) {
                BlockPos q = p.below(i);
                if (level.getBlockState(q).isSolid() && level.getFluidState(q).isEmpty() || q.getY() <= level.getMinY()) break;
                set(level, q, (dx + dz) % 3 == 0 ? basalt : black);
            }
            int clear = 13 - (int) (4 * d / R);
            for (int y = 0; y < clear; y++) if (!level.getBlockState(p.above(y + 1)).isAir()) set(level, p.above(y + 1), AIR);
        }
        clearGrowth(level, c);
        // the broken wall ring with its gate
        for (int i = 0; i < 72; i++) {
            double ang = i * Math.PI * 2 / 72;
            int dx = (int) Math.round(Math.cos(ang) * R), dz = (int) Math.round(Math.sin(ang) * R);
            BlockPos base = c.offset(dx, 0, dz);
            BlockPos local = toLocal(c, f, base);
            if (local.getX() > R - 3 && Math.abs(local.getZ()) <= 2) continue; // the gate
            int hgt = 2 + (int) (Math.abs(Math.sin(ang * 3 + 1.3)) * 3) + random.nextInt(2);
            for (int y = 0; y < hgt; y++) set(level, base.above(y), random.nextInt(4) == 0 ? cracked : random.nextInt(25) == 0 ? gilded : bricks);
        }
        // basalt pillars with fire bowls
        for (int i = 0; i < 6; i++) {
            double ang = (i + 0.5) * Math.PI * 2 / 6;
            BlockPos base = c.offset((int) Math.round(Math.cos(ang) * (R - 2)), 0, (int) Math.round(Math.sin(ang) * (R - 2)));
            if (Math.abs(toLocal(c, f, base).getZ()) <= 1) continue;
            for (int y = 0; y < 6; y++) set(level, base.above(y), basalt);
            set(level, base.above(6), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        }
        // the aisle between magma blocks, from the gate to the dais
        for (int fw = R - 1; fw >= -3; fw--) {
            set(level, at(c, f, fw, -1, 0), polished);
            if (fw % 3 == 0) for (int b : new int[] {-2, 2}) set(level, at(c, f, fw, -1, b), magma);
        }
        // the dais: two steps, stairs on the front, the throne on top
        BlockState stairs = Blocks.POLISHED_BLACKSTONE_STAIRS.defaultBlockState();
        for (int fw = -8; fw <= -4; fw++) for (int b = -3; b <= 3; b++) {
            set(level, at(c, f, fw, 0, b), fw == -4 ? stairs.setValue(StairBlock.FACING, f.getOpposite()) : polished);
            if (fw <= -6 && Math.abs(b) <= 2) set(level, at(c, f, fw, 1, b), fw == -6 ? stairs.setValue(StairBlock.FACING, f.getOpposite()) : polished);
        }
        BlockPos seat = at(c, f, -7, 2, 0);
        set(level, seat, polished);
        for (int y = 2; y <= 7; y++) set(level, at(c, f, -8, y, 0), y == 7 ? Blocks.CHISELED_POLISHED_BLACKSTONE.defaultBlockState() : gilded);
        for (int b : new int[] {-1, 1}) for (int y = 2; y <= 6; y++) set(level, at(c, f, -8, y, b), y == 6 ? gilded : bricks);
        for (int b : new int[] {-2, 2}) {
            set(level, at(c, f, -7, 2, b), Blocks.POLISHED_BLACKSTONE_WALL.defaultBlockState());
            set(level, at(c, f, -8, 2, b), bricks);
            set(level, at(c, f, -8, 3, b), Blocks.POLISHED_BLACKSTONE_WALL.defaultBlockState());
        }
        // the hoard beside the throne
        BlockPos chest = at(c, f, -7, 1, 3);
        set(level, chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, f));
        RandomizableContainer.setBlockEntityLootTable(level, random, chest,
                ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "chests/surt_hoard")));
        // bones of those who came before, and some fire on netherrack
        for (int i = 0; i < 10; i++) {
            BlockPos p = c.offset(random.nextInt(2 * R - 3) - R + 2, 0, random.nextInt(2 * R - 3) - R + 2);
            if (!level.getBlockState(p).isAir() || Math.abs(toLocal(c, f, p).getZ()) <= 1) continue;
            if (i < 3) set(level, p, Blocks.SKELETON_SKULL.defaultBlockState().setValue(SkullBlock.ROTATION, random.nextInt(16)));
            else if (i < 6) set(level, p, Blocks.BONE_BLOCK.defaultBlockState());
            else {
                set(level, p.below(), Blocks.NETHERRACK.defaultBlockState());
                set(level, p, Blocks.FIRE.defaultBlockState());
            }
        }
        spawn(level, random, DeepFolk.SURT.get(), seat.above(), s -> {
            s.setThrone(seat.above());
            s.setLair(c);
            s.snapTo(s.getX(), s.getY(), s.getZ(), f.toYRot(), 0);
            s.setYHeadRot(f.toYRot());
            s.setYBodyRot(f.toYRot());
        });
    }

    /**
     * Clears what grew into the hall: fungi, wart, shroomlight, vines, roots and sprouts, and netherrack or nylium standing on
     * the platform. The chunks round the lair decorate after it, and their huge fungi reach in; Surt calls this once when he
     * first ticks (all of it generated by then).
     */
    public static void clearGrowth(WorldGenLevel level, BlockPos c) {
        for (int dx = -R - 2; dx <= R + 2; dx++) for (int dz = -R - 2; dz <= R + 2; dz++) {
            if (dx * dx + dz * dz > (R + 1.5) * (R + 1.5)) continue;
            for (int y = 0; y < 16; y++) {
                BlockPos p = c.offset(dx, y, dz);
                if (!level.hasChunkAt(p)) continue;
                BlockState s = level.getBlockState(p);
                if (growth(s) || y > 0 && (s.is(Blocks.NETHERRACK) || s.is(net.minecraft.tags.BlockTags.NYLIUM)) && !level.getBlockState(p.above()).is(Blocks.FIRE))
                    level.setBlock(p, AIR, net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
            }
        }
    }

    private static boolean growth(BlockState s) {
        return s.is(net.minecraft.tags.BlockTags.WART_BLOCKS) || s.is(Blocks.CRIMSON_STEM) || s.is(Blocks.WARPED_STEM) || s.is(Blocks.CRIMSON_HYPHAE) || s.is(Blocks.WARPED_HYPHAE)
                || s.is(Blocks.SHROOMLIGHT) || s.is(Blocks.WEEPING_VINES) || s.is(Blocks.WEEPING_VINES_PLANT) || s.is(Blocks.TWISTING_VINES)
                || s.is(Blocks.TWISTING_VINES_PLANT) || s.is(Blocks.NETHER_SPROUTS) || s.is(Blocks.CRIMSON_ROOTS) || s.is(Blocks.WARPED_ROOTS)
                || s.is(Blocks.CRIMSON_FUNGUS) || s.is(Blocks.WARPED_FUNGUS) || s.is(Blocks.GLOWSTONE);
    }

    /** p relative to c in the lair's frame: x forward, z across. */
    private static BlockPos toLocal(BlockPos c, Direction f, BlockPos p) {
        int dx = p.getX() - c.getX(), dz = p.getZ() - c.getZ();
        Direction b = f.getClockWise();
        return new BlockPos(dx * f.getStepX() + dz * f.getStepZ(), p.getY() - c.getY(), dx * b.getStepX() + dz * b.getStepZ());
    }
}
