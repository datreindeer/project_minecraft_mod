package com.mechanical.worldgen;

import com.mechanical.Mechanical;
import com.mechanical.SootBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;

/**
 * A Beacon Hill (docs/warded-wood-ruins-plan.md §4): one of the signal fires that passed Highwatch's warnings out to the
 * wall, on a bald knoll. A round Dolomite plinth set into the hilltop, worn and broken at its edge, with the stump of the
 * pillar that held the fire basket in the middle, sooted; ash and charred firewood on the stones; the iron basket fallen
 * off its pillar the way the seed says, its grates and a length of chain flung after it; round it all the low ring wall
 * that sheltered the fire, most of it fallen outward in lines of stones, a few stones still standing. The trees on the
 * knoll are felled (a stump or two), grass, moss and a few flowers took the rest.
 */
final class BeaconHill {
    /** The plinth's and the ring wall's radius; how far the trees are cleared. */
    static final double PLINTH = 3.3, RING = 6.2;
    static final int CLEAR = 10;

    static WardLandRuins.Built build(ServerLevel level, int x, int z, Direction fall, long seed) {
        WardLandRuins.load(level, x, z, CLEAR);
        WardLandRuins.Mason m = new WardLandRuins.Mason(level, seed);
        var r = m.r;
        BlockPos c0 = m.top(x, z);
        Lindholt.fellTrees(level, c0.above(), CLEAR, 8, 36, r, 6);
        int py = m.top(x, z).getY() + 1; // the plinth's top course
        // ---- the plinth: dressed stone set level into the knoll, its rim worn away in places
        for (int dx = -4; dx <= 4; dx++)
            for (int dz = -4; dz <= 4; dz++) {
                double d = Math.hypot(dx, dz) + (r.nextDouble() - 0.5) * 0.6;
                if (d > PLINTH) continue;
                BlockPos t = m.top(x + dx, z + dz);
                if (m.wet(t)) continue;
                boolean rim = d > PLINTH - 1.1;
                if (rim && r.nextInt(10) < 3) { // a stone gone: the ground shows, the stone lies a little way off
                    if (r.nextBoolean()) m.rock(t.above(), m.looseDolomite());
                    continue;
                }
                BlockPos p = new BlockPos(x + dx, py, z + dz);
                for (int y = py + 1; y <= Math.max(py, t.getY()) + 2; y++) m.set(p.atY(y), Blocks.AIR);
                BlockState s = rim && r.nextInt(4) == 0 ? m.fam(r.nextBoolean() ? "dolomite_brick_slab" : "mossy_dolomite_brick_slab")
                        : plinthStone(m, d);
                m.founded(p, s, m.fam("dolomite"));
                if (rim && r.nextInt(3) == 0) m.moss(p);
            }
        // ---- the pillar stump in the middle, sooted, its top broken
        BlockPos base = new BlockPos(x, py + 1, z);
        int ph = 1 + r.nextInt(2);
        for (int i = 0; i < ph; i++) m.set(base.above(i), m.fam(i == 0 ? "polished_dolomite" : "cracked_dolomite_bricks"));
        m.set(base.above(ph), r.nextBoolean() ? m.fam("dolomite_brick_wall") : m.fam("dolomite_brick_slab"));
        for (Direction d : Direction.Plane.HORIZONTAL)
            for (int i = 0; i < ph; i++)
                if (r.nextInt(3) > 0 && m.open(base.above(i).relative(d)))
                    m.set(base.above(i).relative(d), Mechanical.SOOT.get().defaultBlockState().setValue(MultifaceBlock.getFaceProperty(d.getOpposite()), true)
                            .setValue(SootBlock.STAGE, 2 + r.nextInt(2)));
        // ---- ash and the last firewood, burnt to char, thickest on the side the basket fell
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos q = new BlockPos(x + dx, py + 1, z + dz);
                if ((dx == 0 && dz == 0) || !m.open(q) || !m.sturdy(q.below())) continue;
                double toward = (dx * fall.getStepX() + dz * fall.getStepZ()) / 2.0;
                if (r.nextDouble() < 0.45 + 0.3 * toward)
                    m.set(q, Ashford.ASH_LAYER.get().defaultBlockState().setValue(SnowLayerBlock.LAYERS, 1 + r.nextInt(toward > 0 ? 3 : 2)));
            }
        Direction side = fall.getClockWise();
        for (int k = 0; k < 2; k++) { // two charred logs lying across the plinth
            BlockPos q = base.relative(side, k == 0 ? 2 : -2).relative(fall, k == 0 ? -1 : 1);
            for (int i = 0; i < 2; i++) {
                BlockPos b = q.relative(fall, i);
                if (m.sturdy(b.below()) && (m.open(b) || m.get(b).is(Ashford.ASH_LAYER.get())))
                    m.set(b, Ashford.CHARRED_BEAM.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, fall.getAxis()));
            }
        }
        BlockPos post = base.relative(fall.getOpposite(), 2).relative(side, 1);
        if (m.sturdy(post.below()) && m.open(post)) m.set(post, Ashford.CHARRED_POST.get().defaultBlockState());
        // ---- the basket: fallen off the pillar, over the plinth's edge onto the grass, grates and chain after it
        BlockPos bk = ground(m, base.relative(fall, 4).relative(side, r.nextInt(3) - 1));
        m.set(bk, Highwatch.BEACON_BASKET.get().defaultBlockState().setValue(Highwatch.Piece.FACING, side).setValue(Highwatch.Piece.TILT, r.nextBoolean()));
        for (int k = 0; k < 3; k++) {
            BlockPos g = ground(m, bk.relative(fall, 1 + r.nextInt(3)).relative(side, r.nextInt(5) - 2));
            if (g.equals(bk) || !m.open(g)) continue;
            m.set(g, Highwatch.RUSTED_GRATE.get().defaultBlockState().setValue(Highwatch.Piece.FACING, Direction.from2DDataValue(r.nextInt(4)))
                    .setValue(Highwatch.Piece.TILT, k == 0));
        }
        for (int i = 1; i <= 2; i++) { // the chain that hung the basket, lying back toward the pillar
            BlockPos g = ground(m, bk.relative(fall, -i - 1));
            if (m.open(g) && m.sturdy(g.below()))
                m.set(g, Blocks.IRON_CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS, fall.getAxis()));
        }
        // ---- the ring wall: fallen outward in lines of stones, a few still standing one or two high
        int n = 22;
        double a0 = r.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) {
            double a = a0 + i * Math.PI * 2 / n;
            int dx = (int) Math.round(Math.cos(a) * RING), dz = (int) Math.round(Math.sin(a) * RING);
            BlockPos g = ground(m, new BlockPos(x + dx, 0, z + dz));
            if (m.wet(g.below())) continue;
            Direction out = Highwatch.nearest(dx, dz);
            int roll = r.nextInt(10);
            if (roll < 3) { // standing
                m.set(g.below(), stone(m));
                m.set(g, stone(m));
                if (roll == 0 && m.open(g.above())) m.set(g.above(), m.fam("mossy_dolomite_brick_wall"));
                else if (r.nextBoolean()) m.moss(g);
            } else if (roll < 8) { // tumbled outward: a stone or two lying down the slope
                for (int k = 0; k < 1 + r.nextInt(2); k++) {
                    BlockPos q = ground(m, g.relative(out, k + (r.nextInt(3) == 0 ? 1 : 0)));
                    if (!m.sturdy(q.below()) || !m.open(q)) continue;
                    m.set(q.below(), stone(m));
                    if (r.nextInt(3) == 0) m.set(q, r.nextBoolean() ? m.fam("mossy_dolomite_brick_slab")
                            : m.fam("dolomite_brick_stairs").setValue(StairBlock.FACING, out).setValue(StairBlock.HALF, Half.BOTTOM));
                    else m.moss(q.below());
                }
            } else m.rock(g, r.nextBoolean() ? m.looseDolomite() : Mechanical.LOOSE_STONE.get()); // gone: a chip or two
        }
        // ---- the knoll grassed over: grass, a fern, a few flowers, moss on the stones
        for (int k = 0; k < 40; k++) {
            int dx = r.nextInt(2 * CLEAR + 1) - CLEAR, dz = r.nextInt(2 * CLEAR + 1) - CLEAR;
            if (Math.hypot(dx, dz) > CLEAR) continue;
            BlockPos g = ground(m, new BlockPos(x + dx, 0, z + dz));
            BlockState below = m.get(g.below());
            if (!below.is(Blocks.GRASS_BLOCK) && !below.is(Blocks.DIRT) && !below.is(Blocks.PODZOL)) {
                if (below.getBlock().getDescriptionId().contains("dolomite") && r.nextInt(3) == 0) m.moss(g.below());
                continue;
            }
            int roll = r.nextInt(12);
            BlockState p = roll < 6 ? Blocks.SHORT_GRASS.defaultBlockState() : roll < 8 ? Blocks.FERN.defaultBlockState()
                    : roll < 9 ? Blocks.TALL_GRASS.defaultBlockState() : roll < 10 ? Blocks.SWEET_BERRY_BUSH.defaultBlockState()
                    : roll < 11 ? Blocks.CORNFLOWER.defaultBlockState() : Blocks.DANDELION.defaultBlockState();
            m.plant(g, p);
        }
        m.settle();
        return new WardLandRuins.Built(base, m.solid);
    }

    /** The first open block over the ground at p's column. */
    static BlockPos ground(WardLandRuins.Mason m, BlockPos p) {
        return Waystones.ground(m.level, p.getX(), p.getZ());
    }

    /** Plinth masonry: bricks, cracked and mossy toward the edge, a polished slab now and then. */
    private static BlockState plinthStone(WardLandRuins.Mason m, double d) {
        int n = m.r.nextInt(100);
        double edge = d / PLINTH;
        if (n < 20 + 30 * edge) return m.fam("mossy_dolomite_bricks");
        if (n < 40 + 30 * edge) return m.fam("cracked_dolomite_bricks");
        if (n < 52 + 30 * edge) return m.fam("dolomite");
        return m.fam(n < 90 ? "dolomite_bricks" : "polished_dolomite");
    }

    /** Ring wall stone: rough dolomite and field stone, much of it mossy. */
    private static BlockState stone(WardLandRuins.Mason m) {
        int n = m.r.nextInt(10);
        return (n < 3 ? m.fam("dolomite") : n < 5 ? m.fam("mossy_dolomite_bricks")
                : (n < 7 ? Blocks.MOSSY_COBBLESTONE : n < 9 ? Blocks.COBBLESTONE : Blocks.ANDESITE).defaultBlockState());
    }

    private BeaconHill() {}
}
