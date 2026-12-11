package com.mechanical.worldgen;

import com.mechanical.Farming;
import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * A Hollow Steading (docs/warded-wood-ruins-plan.md §4): a farm of Ashford's farmers, a few per world, two hundred years
 * gone. The farmhouse is its footing: a long rectangle of field stone one to three courses high, broken down in places,
 * the hearth's chimney still standing three high at one end, rotten beams fallen across the floor, a young tree up through
 * it, a quern tipped over and a personal chest in the corner. In front of it the old field inside a low dry-stone wall
 * that has slumped in stretches (its stones lying where they rolled), a gap with two gate stones toward the house; in the
 * field the crops gone wild in their old strips (wild barley, oats, einkorn and emmer, wild peas, withered stalks) among
 * poppies and cornflowers, the forest's first birches creeping in at the walls. Beside the house the feral fruit tree
 * the family planted, berry brambles under it and a rotten garden fence. Nothing is levelled: every stone sits on the
 * ground where it is.
 */
final class HollowSteading {
    /** The field (u forward from the house, v across), the house's footing. */
    static final int FU0 = 2, FU1 = 19, FV = 9, HU0 = -9, HU1 = -4, HV0 = -5, HV1 = 4;
    static final String[] FRUIT = {"mechanical:apple", "mechanical:pear", "mechanical:plum", "mechanical:wild_apple"};

    private final WardLandRuins.Mason m;
    private final int x, z;
    private final Direction f, rt;

    private HollowSteading(ServerLevel level, int x, int z, Direction f, long seed) {
        this.m = new WardLandRuins.Mason(level, seed);
        this.x = x;
        this.z = z;
        this.f = f;
        this.rt = f.getClockWise();
    }

    static WardLandRuins.Built build(ServerLevel level, int x, int z, Direction facing, long seed) {
        WardLandRuins.load(level, x, z, WardLandRuins.STEADING_R);
        HollowSteading s = new HollowSteading(level, x, z, facing, seed);
        BlockPos door = s.run();
        return new WardLandRuins.Built(door, s.m.solid);
    }

    BlockPos col(int u, int v) {
        return new BlockPos(x + f.getStepX() * u + rt.getStepX() * v, 0, z + f.getStepZ() * u + rt.getStepZ() * v);
    }

    /** The first open block over the ground at u,v. */
    BlockPos ground(int u, int v) {
        BlockPos c = col(u, v);
        return Waystones.ground(m.level, c.getX(), c.getZ());
    }

    BlockPos run() {
        var r = m.r;
        BlockPos c = m.top(col(5, 0).getX(), col(5, 0).getZ());
        Lindholt.fellTrees(m.level, c.above(), 22, 8, 36, r, 15);
        field();
        house();
        fruit();
        creep();
        m.settle();
        return ground(HU1, 0);
    }

    // ---------------------------------------------------------------- the field

    void field() {
        var r = m.r;
        // the crop of each strip (strips four wide along the field), gone wild
        String[] kinds = {"barley", "oats", "einkorn", "emmer"};
        // the old tilled ground lies even: a one-wide groove or pit (higher on both sides) is filled with earth first
        for (int pass = 0; pass < 2; pass++) // twice: where two grooves cross, the crossing is left a pit by the first
        for (int u = FU0 + 1; u < FU1; u++)
            for (int v = -FV + 1; v < FV; v++) {
                BlockPos g = ground(u, v);
                if (m.wet(g.below()) || !m.get(g.below()).is(BlockTags.DIRT) && !m.get(g.below()).is(Blocks.GRASS_BLOCK)) continue; // 26.3: minecraft:dirt has no grass
                int y = g.getY();
                boolean alongU = ground(u - 1, v).getY() > y && ground(u + 1, v).getY() > y;
                boolean alongV = ground(u, v - 1).getY() > y && ground(u, v + 1).getY() > y;
                if (!alongU && !alongV) continue;
                m.set(g.below(), Blocks.DIRT);
                m.set(g, Blocks.GRASS_BLOCK);
            }
        for (int u = FU0; u <= FU1; u++)
            for (int v = -FV; v <= FV; v++) {
                boolean edge = u == FU0 || u == FU1 || Math.abs(v) == FV;
                BlockPos g = ground(u, v);
                if (m.wet(g.below())) continue;
                if (edge) {
                    wall(u, v, g);
                    continue;
                }
                m.clearOver(g.below(), 2);
                int strip = Math.floorMod(v + 100, 4 * kinds.length) / 4;
                int n = r.nextInt(100);
                BlockState s;
                if (n < 34) s = Farming.WILD_GRAINS.get(kinds[strip]).get().stateAt(m.level, g);
                else if (n < 40) s = Farming.WITHERED_CROP.get().defaultBlockState();
                else if (n < 44) s = Farming.WILD_PEA.get().defaultBlockState();
                else if (n < 58) s = Blocks.SHORT_GRASS.defaultBlockState();
                else if (n < 62) s = Blocks.TALL_GRASS.defaultBlockState();
                else if (n < 65) s = Blocks.POPPY.defaultBlockState();
                else if (n < 68) s = Blocks.CORNFLOWER.defaultBlockState();
                else if (n < 70) s = Blocks.OXEYE_DAISY.defaultBlockState();
                else continue;
                BlockState soil = m.get(g.below());
                // the old field's soil: kept where it is earth, laid back over bare sand or rock (never over the wall's fallen stones)
                if (!soil.is(BlockTags.DIRT) && !(soil.isSolid() && !m.solid.contains(g.below().asLong()))) continue;
                if (!soil.is(Blocks.GRASS_BLOCK) && !soil.is(Blocks.DIRT)) m.set(g.below(), Blocks.GRASS_BLOCK);
                m.plant(g, s);
            }
    }

    /** One stone of the field wall: standing one or two high, or slumped (its stones lying beside), or a gate stone. */
    void wall(int u, int v, BlockPos g) {
        var r = m.r;
        boolean corner = (u == FU0 || u == FU1) && Math.abs(v) == FV;
        boolean gate = u == FU0 && (v == -1 || v == 0);
        boolean post = u == FU0 && (v == -2 || v == 1);
        if (gate) {
            m.clearOver(g.below(), 2);
            if (r.nextInt(3) == 0) m.set(g.below(), Blocks.COARSE_DIRT); // trodden
            return;
        }
        BlockPos c = col(u, v);
        double slump = AshfordTown.noise(x * 31L + z, c.getX(), c.getZ(), 5, 41);
        int h = post || corner ? 2 : slump < 0.3 ? 0 : slump < 0.45 ? (r.nextBoolean() ? 1 : 0) : 1 + (r.nextInt(4) == 0 ? 1 : 0);
        m.clearOver(g.below(), 3);
        for (int y = 0; y < h; y++) {
            BlockState s = y == h - 1 && !post && r.nextInt(4) == 0 ? (r.nextBoolean() ? Blocks.MOSSY_COBBLESTONE_WALL : Blocks.COBBLESTONE_WALL).defaultBlockState()
                    : fieldStone();
            m.set(g.above(y), s);
        }
        if (h > 0 && r.nextInt(3) == 0) m.moss(g.above(h - 1));
        if (h == 0) { // slumped: the stones lie a step to either side, half sunk
            m.set(g.below(), r.nextBoolean() ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE);
            Direction side = (Math.abs(v) == FV ? rt : f).getOpposite();
            if (r.nextBoolean()) side = side.getOpposite();
            BlockPos q = Waystones.ground(m.level, g.getX() + side.getStepX(), g.getZ() + side.getStepZ());
            if (m.open(q) && m.sturdy(q.below()) && r.nextInt(3) > 0) {
                if (r.nextBoolean()) m.set(q.below(), fieldStone());
                else m.rock(q, Mechanical.LOOSE_STONE.get());
            }
        }
    }

    BlockState fieldStone() {
        int n = m.r.nextInt(20);
        return (n < 7 ? Blocks.MOSSY_COBBLESTONE : n < 14 ? Blocks.COBBLESTONE : n < 17 ? Blocks.ANDESITE : n < 19 ? Blocks.STONE : Blocks.TUFF).defaultBlockState();
    }

    // ---------------------------------------------------------------- the farmhouse's footing

    void house() {
        var r = m.r;
        // the floor's level: the footing follows the ground, its inside is old earth floor
        int chimV = r.nextBoolean() ? HV0 : HV1;
        for (int u = HU0; u <= HU1; u++)
            for (int v = HV0; v <= HV1; v++) {
                BlockPos g = ground(u, v);
                if (m.wet(g.below())) continue;
                boolean wall = u == HU0 || u == HU1 || v == HV0 || v == HV1;
                m.clearOver(g.below(), 4);
                if (!wall) {
                    int n = r.nextInt(10);
                    if (n < 3) m.set(g.below(), Blocks.COARSE_DIRT);
                    else if (n < 4) m.set(g.below(), Blocks.PACKED_MUD);
                    continue;
                }
                if (u == HU1 && (v == 0 || v == -1)) { // the doorway toward the field, a worn sill
                    m.set(g.below(), v == 0 ? Blocks.STONE_BRICKS : Blocks.CRACKED_STONE_BRICKS);
                    continue;
                }
                boolean corner = (u == HU0 || u == HU1) && (v == HV0 || v == HV1);
                boolean chimney = v == chimV && (u == HU0 + 2 || u == HU0 + 3);
                BlockPos c = col(u, v);
                double wear = AshfordTown.noise(x * 17L + z, c.getX(), c.getZ(), 4, 43);
                int h = chimney ? 3 + r.nextInt(2) : corner ? 2 + r.nextInt(2) : wear < 0.3 ? 0 : wear < 0.6 ? 1 : 2;
                m.set(g.below(), corner ? Blocks.STONE_BRICKS.defaultBlockState() : fieldStone()); // the footing course, in the ground
                for (int y = 0; y < h; y++)
                    m.set(g.above(y), chimney ? (y == h - 1 ? Blocks.COBBLESTONE_SLAB.defaultBlockState()
                            : (r.nextBoolean() ? Blocks.STONE_BRICKS : Blocks.MOSSY_STONE_BRICKS).defaultBlockState())
                            : corner && y > 0 ? (r.nextBoolean() ? Blocks.MOSSY_STONE_BRICKS : Blocks.CRACKED_STONE_BRICKS).defaultBlockState() : fieldStone());
                if (h > 0 && r.nextInt(4) == 0) m.moss(g.above(h - 1));
                if (h == 0 && r.nextInt(2) == 0) { // fallen out into the grass
                    Direction outward = u == HU0 ? f.getOpposite() : u == HU1 ? f : v == HV0 ? rt.getOpposite() : rt;
                    BlockPos q = Waystones.ground(m.level, g.getX() + outward.getStepX(), g.getZ() + outward.getStepZ());
                    if (m.open(q) && m.sturdy(q.below())) {
                        if (r.nextBoolean()) m.set(q, Blocks.MOSSY_COBBLESTONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                        else m.rock(q, Mechanical.LOOSE_STONE.get());
                    }
                }
            }
        // the hearth inside the chimney: a hearthstone, ash cold in it
        int hv = chimV == HV0 ? HV0 + 1 : HV1 - 1;
        for (int u = HU0 + 2; u <= HU0 + 3; u++) {
            BlockPos g = ground(u, hv);
            m.set(g.below(), Blocks.SMOOTH_STONE);
            if (m.open(g)) m.set(g, Ashford.ASH_LAYER.get().defaultBlockState());
        }
        // rotten beams fallen across the floor, a quern tipped over, a young birch up through it all
        BlockState beam = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, rt.getAxis());
        int bu = HU0 + 1 + r.nextInt(3);
        for (int v = HV0 + 1; v <= HV1 - 1; v++) {
            if (r.nextInt(5) == 0) continue; // rotted through
            BlockPos g = ground(bu, v);
            if (m.open(g) && m.sturdy(g.below())) m.set(g, beam);
        }
        BlockPos q = ground(HU1 - 1, HV1 - 1);
        if (m.open(q) && m.sturdy(q.below()))
            m.set(q, Blocks.MOSSY_STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, rt).setValue(StairBlock.HALF, Half.TOP)); // the quern's stone on its side
        // an Ashford Chest: its first look per player rolls chests/ashford plus a Weathered Letter / insignia (WardMemories.stock)
        BlockPos ch = ground(HU0 + 1, chimV == HV0 ? HV1 - 1 : HV0 + 1);
        m.set(ch, Ashford.ASHFORD_CHEST.get().defaultBlockState().setValue(AshfordChest.FACING, f));
        BlockPos t = ground(HU0 + 3, 0).below();
        if (m.open(t.above(1)) && m.open(t.above(2))) m.tree(t, TreeFeatures.BIRCH);
    }

    // ---------------------------------------------------------------- the fruit tree and the garden

    void fruit() {
        var r = m.r;
        int side = r.nextBoolean() ? 1 : -1;
        int tu = -1, tv = side * (HV1 + 4);
        BlockPos g = ground(tu, tv).below();
        boolean grown = false;
        for (int k = 0; k < 3 && !grown; k++) {
            grown = m.tree(g, WardLandRuins.Mason.feature(FRUIT[r.nextInt(FRUIT.length)]));
            if (!grown) g = ground(tu - k - 1, tv).below();
        }
        if (!grown) m.tree(g, TreeFeatures.OAK);
        // brambles of berry bushes under it, a rotten garden fence from the house's corner
        for (int k = 0; k < 6; k++) {
            BlockPos b = ground(tu + r.nextInt(7) - 3, tv + r.nextInt(5) - 2);
            m.plant(b, Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 1 + r.nextInt(3)));
        }
        for (int u = HU0; u <= HU1 - 1; u++) {
            if (r.nextInt(3) == 0) continue;
            BlockPos b = ground(u, side * (HV1 + 2));
            if (m.open(b) && m.sturdy(b.below())) m.set(b, Blocks.SPRUCE_FENCE);
        }
        BlockPos post = ground(HU0, side * (HV1 + 2));
        if (m.open(post.above()) && m.get(post).is(Blocks.SPRUCE_FENCE)) m.set(post.above(), Blocks.SPRUCE_FENCE);
    }

    /** The forest creeping back: young birches and oaks by the walls, bushes and ferns along their feet. */
    void creep() {
        var r = m.r;
        int trees = 0;
        for (int k = 0; k < 40 && trees < 3; k++) {
            int u = FU0 + 1 + r.nextInt(FU1 - FU0 - 1), v = (r.nextBoolean() ? 1 : -1) * (FV - 1 - r.nextInt(2));
            if (r.nextBoolean()) {
                u = FU1 - 1 - r.nextInt(2);
                v = r.nextInt(2 * FV - 1) - FV + 1;
            }
            BlockPos g = ground(u, v).below();
            if (!m.get(g).is(Blocks.GRASS_BLOCK) || !m.open(g.above(2))) continue;
            if (m.open(g.above()) || m.get(g.above()).canBeReplaced()) {
                m.set(g.above(), Blocks.AIR);
                if (m.tree(g, r.nextInt(3) == 0 ? TreeFeatures.OAK : TreeFeatures.BIRCH)) trees++;
            }
        }
        for (int k = 0; k < 30; k++) {
            int u = FU0 + r.nextInt(FU1 - FU0 + 1), v = r.nextBoolean() ? FV + 1 : -FV - 1;
            if (r.nextBoolean()) {
                u = FU1 + 1;
                v = r.nextInt(2 * FV + 1) - FV;
            }
            BlockPos g = ground(u, v);
            int n = r.nextInt(4);
            m.plant(g, n == 0 ? Blocks.BUSH.defaultBlockState() : n == 1 ? Blocks.FERN.defaultBlockState()
                    : n == 2 ? Blocks.LARGE_FERN.defaultBlockState() : Blocks.SHORT_GRASS.defaultBlockState());
        }
    }
}
