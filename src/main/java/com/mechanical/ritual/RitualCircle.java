package com.mechanical.ritual;

import org.jspecify.annotations.Nullable;

import com.mechanical.ritual.worldgen.RitualTints;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Builds a Ritual Circle as the approved mockup draws it (docs/ritual-circles-plan.md "Look"), round an altar: a black
 * stone floor out to {@link #FLOOR} with nine glowing fissures running out from the altar, a ring of twenty glowing
 * glyphs at 4.9 and a glowing seam where the inner ring ends (stand inside it to take part), a bloodstone band to
 * {@link #BAND}, a ragged ash edge with stubs of broken stone to {@link #EDGE}, spiked obelisks with slit eyes on the four
 * diagonals, braziers on the four sides, and the altar on a low step. The barrier (8.6) stands just past the edge, so the
 * whole circle fits in 17x17 blocks. Used by {@code /ritual place} and by worldgen (ritual.worldgen.RitualCircleStructure); each biome group's touch comes from RitualTints.
 */
public final class RitualCircle {
    public static final double FLOOR = 6.9, BAND = 7.9, EDGE = 8.5;
    static final int R = 8;
    /** Where the obelisks stand, on the diagonals. */
    static final int OB = 4;

    /** Builds a circle whose floor replaces the block under {@code feet}; returns the altar's position (on the floor). */
    public static BlockPos build(ServerLevel level, BlockPos feet, int ritualLevel, Ritual.Group group) {
        return build(level, feet, ritualLevel, group, null);
    }

    /**
     * The same in any level (worldgen's region too), writing only inside {@code clip} when one is given: each chunk of a
     * generated circle draws its own slice of it (the random comes from {@code feet}, so the slices line up).
     */
    public static BlockPos build(LevelAccessor level, BlockPos feet, int ritualLevel, Ritual.Group group, @Nullable BoundingBox clip) {
        Writer w = new Writer(level, clip);
        RandomSource rnd = RandomSource.create(feet.asLong());
        int fy = feet.getY() - 1;
        BlockPos altar = new BlockPos(feet.getX(), fy + 1, feet.getZ());
        if (level.getBlockEntity(altar) instanceof RitualAltarBlockEntity old && old.running()) old.participants().clear(); // it fails and ends
        // floor, footing under it, air over it
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > EDGE) continue;
                BlockPos f = new BlockPos(feet.getX() + dx, fy, feet.getZ() + dz);
                if (clip != null && !clip.isInside(f.getX(), clip.minY(), f.getZ())) continue; // another chunk's slice
                for (int up = 1; up <= Ritual.HEIGHT + 3; up++) set(w, f.above(up), Blocks.AIR.defaultBlockState());
                BlockState floor = d <= FLOOR ? RitualBlocks.STONE.get().defaultBlockState()
                        : d <= BAND ? RitualBlocks.BLOODSTONE.get().defaultBlockState() : RitualBlocks.ASH.get().defaultBlockState();
                if (d > FLOOR - 0.9 && d <= FLOOR) floor = RitualBlocks.FISSURE.get().defaultBlockState(); // the inner ring's seam
                if (floor.is(RitualBlocks.STONE.get())) floor = RitualTints.floor(group, f); // the biome's touch on the black stone
                else if (floor.is(RitualBlocks.ASH.get())) floor = RitualTints.edge(group, f);
                set(w, f, floor);
                if (d > BAND) RitualTints.dust(group, f.above(), s -> set(w, f.above(), s));
                for (int down = 1; down <= 4; down++) {
                    BlockPos b = f.below(down);
                    BlockState s = level.getBlockState(b);
                    if (!s.canBeReplaced() && s.getFluidState().isEmpty()) break;
                    set(w, b, RitualBlocks.STONE.get().defaultBlockState());
                }
            }
        // blood soaked into the floor
        for (int i = 0; i < 14; i++) {
            double a = rnd.nextDouble() * Mth.TWO_PI, r = 1.8 + rnd.nextDouble() * 4.2;
            int x = (int) Math.round(Math.cos(a) * r), z = (int) Math.round(Math.sin(a) * r);
            set(w, new BlockPos(feet.getX() + x, fy, feet.getZ() + z), RitualBlocks.BLOODSTONE.get().defaultBlockState());
            if (rnd.nextBoolean()) set(w, new BlockPos(feet.getX() + x + rnd.nextInt(2), fy, feet.getZ() + z + rnd.nextInt(2)),
                    RitualBlocks.BLOODSTONE.get().defaultBlockState());
        }
        // nine fissures running out from the altar, crooked
        for (int k = 0; k < 9; k++) {
            double a0 = k / 9.0 * Mth.TWO_PI + (rnd.nextDouble() - 0.5) * 0.4, end = 5.6 + rnd.nextDouble() * 1.2;
            for (double r = 1.7; r <= end; r += 0.5) {
                double a = a0 + (rnd.nextDouble() - 0.5) * 0.3;
                set(w, new BlockPos(feet.getX() + (int) Math.round(Math.cos(a) * r), fy, feet.getZ() + (int) Math.round(Math.sin(a) * r)),
                        RitualBlocks.FISSURE.get().defaultBlockState());
            }
        }
        // the glyph ring
        for (int i = 0; i < 20; i++) {
            double a = i / 20.0 * Mth.TWO_PI;
            set(w, new BlockPos(feet.getX() + (int) Math.round(Math.cos(a) * 4.9), fy, feet.getZ() + (int) Math.round(Math.sin(a) * 4.9)),
                    RitualBlocks.RUNE_STONE.get().defaultBlockState());
        }
        // broken stubs and rubble on the ash edge
        BlockState wall = block("riftbrick_wall"), rubble = block("rift_rubble");
        for (int i = 0; i < 14; i++) {
            double a = rnd.nextDouble() * Mth.TWO_PI, r = BAND + 0.3;
            BlockPos at = new BlockPos(feet.getX() + (int) Math.round(Math.cos(a) * r), fy + 1, feet.getZ() + (int) Math.round(Math.sin(a) * r));
            if (Math.hypot(at.getX() - feet.getX(), at.getZ() - feet.getZ()) <= BAND) continue;
            if (i % 3 == 2) set(w, at, rubble);
            else {
                set(w, at, wall);
                if (rnd.nextBoolean()) set(w, at.above(), wall);
            }
        }
        // obelisks on the diagonals, braziers on the sides
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) {
                BlockPos o = new BlockPos(feet.getX() + sx * OB, fy + 1, feet.getZ() + sz * OB);
                for (RitualObeliskBlock.Part part : RitualObeliskBlock.Part.values())
                    set(w, o.above(part.ordinal()), RitualBlocks.OBELISK.get().defaultBlockState().setValue(RitualObeliskBlock.PART, part));
                set(w, o.offset(sx, 0, 0), rubble); // a fallen shard at its foot
            }
        for (int[] s : new int[][] {{7, 0}, {-7, 0}, {0, 7}, {0, -7}})
            set(w, new BlockPos(feet.getX() + s[0], fy + 1, feet.getZ() + s[1]), RitualBlocks.BRAZIER.get().defaultBlockState());
        // the step round the altar, and the altar
        BlockState step = block("bloodslate_slab").setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                if (dx != 0 || dz != 0) set(w, altar.offset(dx, 0, dz), step);
        set(w, altar, RitualBlocks.ALTAR.get().defaultBlockState());
        if ((clip == null || clip.isInside(altar)) && level.getBlockEntity(altar) instanceof RitualAltarBlockEntity a) a.setup(ritualLevel, group);
        return altar;
    }

    /** Where wave {@code i}'s monster comes out: at the foot of an obelisk, on its inner side. */
    static BlockPos spawnPoint(BlockPos altar, int i) {
        int sx = (i & 1) == 0 ? 1 : -1, sz = (i & 2) == 0 ? 1 : -1;
        return altar.offset(sx * (OB - 1), 0, sz * (OB - 1));
    }

    private static BlockState block(String rift) {
        Block b = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("mechanical", rift));
        return b.defaultBlockState();
    }

    private record Writer(LevelAccessor level, @Nullable BoundingBox clip) {}

    private static void set(Writer w, BlockPos pos, BlockState state) {
        if (w.clip == null || w.clip.isInside(pos)) w.level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }

    private RitualCircle() {}
}
