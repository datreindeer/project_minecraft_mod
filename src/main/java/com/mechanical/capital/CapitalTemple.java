package com.mechanical.capital;

import static com.mechanical.capital.CapitalTempleShape.*;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;

import com.mechanical.Trees;
import com.mechanical.capital.CapitalBlocks.KindBlock;
import com.mechanical.capital.CapitalBlocks.PathBlock;
import com.mechanical.capital.CapitalBlocks.PlaneBlock;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The Temple and its park, landmark 16 east of the river (docs/capital-plan.md, "Temple: bygget"): phase 1, the shell
 * and the grounds. Its geometry is {@link CapitalTempleShape}'s and {@link CapitalTempleGrounds}'s (plain numbers, drawn
 * and checked outside the game); this class gives their materials blocks, builds their pieces as the castle's parts,
 * and knows the Temple's ground: the whole park of the plan, where no house, grove, bank, wild plant or stall goes.
 */
final class CapitalTemple {
    /** The plan level of the park. */
    static final int LEVEL = 6;
    private static final int X0 = CapitalTempleGrounds.X0, Z0 = CapitalTempleGrounds.Z0, X1 = CapitalTempleGrounds.X1, Z1 = CapitalTempleGrounds.Z1, W = X1 - X0 + 1;

    private CapitalTemple() {}

    /** Made on first use: the plan is read then. */
    private static final class Plot {
        static final BitSet CELLS = cells();

        private static BitSet cells() {
            CapitalPlan plan = CapitalPlan.PLAN;
            int building = plan.kinds.indexOf("building"), green = plan.kinds.indexOf("green");
            BitSet in = new BitSet();
            for (int x = X0; x <= X1; x++)
                for (int z = Z0; z <= Z1; z++) if (plan.level(x, z) == LEVEL && (plan.kind(x, z) == green || plan.kind(x, z) == building)) in.set((z - Z0) * W + x - X0);
            return in;
        }
    }

    /** Whether plan (x, z) is the Temple's ground: the park and what stands in it. */
    static boolean plot(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1 && Plot.CELLS.get((z - Z0) * W + x - X0);
    }

    static final CapitalTempleGrounds.Land LAND = CapitalTemple::plot;

    /** All the Temple writes near the ground (heights over the park's ground block), made on first use: what a path's block has beside it. */
    private static final class Laid {
        static final java.util.Map<Long, Integer> CODES = codes();

        private static java.util.Map<Long, Integer> codes() {
            java.util.Map<Long, Integer> codes = new java.util.HashMap<>();
            Out out = (x, y, z, code) -> {
                if (y >= 0 && y <= 1) codes.put(net.minecraft.core.BlockPos.asLong(x, y, z), code);
            };
            for (Piece piece : pieces()) new CapitalTempleShape(out).run(piece, 0);
            for (CapitalTempleGrounds.Piece piece : CapitalTempleGrounds.pieces()) new CapitalTempleGrounds(out, LAND).run(piece, 0);
            return codes;
        }
    }

    /** What lies at (x, 0, z) for a path's block of material {@code own} beside it ({@link PathBlock#OWN}): the earth takes the gravel as its own. */
    private static int beside(int own, int x, int z) {
        Integer code = Laid.CODES.get(net.minecraft.core.BlockPos.asLong(x, 0, z)), over = Laid.CODES.get(net.minecraft.core.BlockPos.asLong(x, 1, z));
        int m = code == null ? -1 : code & 255, o = over == null ? AIR : over & 255;
        if (m == own || m == GRAVEL && own == EARTH) return PathBlock.OWN;
        boolean soil = code == null ? CapitalPlan.PLAN.level(x, z) == LEVEL && CapitalWays.WAYS.at(x, z) == null && !CapitalHouses.HOUSES.built(x, z) // unwritten: the town's turf, or a street's stones
                && (plot(x, z) || CapitalPlan.PLAN.kinds.get(CapitalPlan.PLAN.kind(x, z)).equals("ground")) : m == GRASS || m == DIRT || m == COARSE || m == LITTER || m == GMOSS || m == MOSS || m == EARTH;
        return soil && (o == AIR || o == PLANT || o == FURN) ? PathBlock.SOIL : PathBlock.OTHER;
    }

    // ------------------------------------------------------------------------------------------------ the people

    /** One of the Temple's people at a post: kind and activity, the cell its feet stand in (heights over the park's ground block), the way it faces, whether real furniture stands in for its own prop. */
    record Post(ClericKind kind, int activity, boolean female, int x, int y, int z, int facing, boolean placed) {}

    /** Everyone has a post; nobody walks yet (activities: scripts/gen_capital_clerics.py KINDS). */
    static final List<Post> POSTS = List.of(
            new Post(ClericKind.ELDER, 1, true, CX + 5, 1, CZ + 6, CapitalTempleShape.W, false), // blessing over the offering stone in the court, the tree before her
            new Post(ClericKind.TEMPLE_PRIEST, 0, false, HALL[0] + 3, 2, HALL[1] + 12, CapitalTempleShape.W, false), // at the hall's tables of gifts
            new Post(ClericKind.TEMPLE_PRIEST, 2, true, HALL[2] - 3, 2, HALL[1] + 12, E, false),
            new Post(ClericKind.ACOLYTE, 0, false, CX - 14, 2, CZ + 4, E, true), // on a mat in the ambulatory, facing the tree
            new Post(ClericKind.ACOLYTE, 1, true, CapitalTempleGrounds.BASIN[0], 1, CapitalTempleGrounds.BASIN[1] + 4, N, false), // with a gift at the basin, by its stone
            new Post(ClericKind.SHRINEKEEPER, 1, false, CapitalTempleGrounds.GONG[0] + 1, 1, CapitalTempleGrounds.GONG[1], CapitalTempleShape.W, false), // censing by the gong
            new Post(ClericKind.SHRINEKEEPER, 0, true, CapitalTempleGrounds.PAVILION[0], 1, CapitalTempleGrounds.PAVILION[1] - 1, S, false), // in the pavilion on the water
            new Post(ClericKind.SHRINEKEEPER, 0, false, CapitalTempleGrounds.RING[0], 1, CapitalTempleGrounds.RING[1] + 2, N, false), // before the old stones' offering stone
            new Post(ClericKind.SHRINEKEEPER, 1, true, CapitalTempleGrounds.LODGE[2] + 1, 2, -394, E, false)); // at the lodge's door

    /** Number n of the people, set at p by the build. */
    static net.minecraft.world.entity.@org.jspecify.annotations.Nullable Entity cleric(net.minecraft.world.level.ServerLevelAccessor level, int n, net.minecraft.core.BlockPos p, int yaw) {
        Post s = POSTS.get(n);
        return CapitalCleric.spawn(level, s.kind(), s.female(), (n * 3 + 1) % ClericKind.SKINS, s.activity(), List.of(p), List.of(yaw), s.placed());
    }

    /** Everything the Temple writes, by cell (heights over the park's ground block): for the tests and the posts. */
    static java.util.Map<net.minecraft.core.BlockPos, Integer> codes() {
        java.util.Map<net.minecraft.core.BlockPos, Integer> codes = new java.util.HashMap<>();
        Out out = (x, y, z, code) -> codes.put(new net.minecraft.core.BlockPos(x, y, z), code);
        for (Piece piece : pieces()) new CapitalTempleShape(out).run(piece, 0);
        for (CapitalTempleGrounds.Piece piece : CapitalTempleGrounds.pieces()) new CapitalTempleGrounds(out, LAND).run(piece, 0);
        return codes;
    }

    static List<CapitalCastle.Part> parts() {
        List<CapitalCastle.Part> parts = new ArrayList<>();
        for (Piece piece : pieces())
            parts.add(new CapitalCastle.Part(piece.name(), piece.x0(), piece.z0(), piece.x1(), piece.z1(),
                    c -> new CapitalTempleShape((x, y, z, code) -> c.w.set(x, y, z, state(code))).run(piece, c.town - 24 + LEVEL)));
        for (CapitalTempleGrounds.Piece piece : CapitalTempleGrounds.pieces())
            parts.add(new CapitalCastle.Part(piece.name(), piece.x0(), piece.z0(), piece.x1(), piece.z1(), c -> new CapitalTempleGrounds((x, y, z, code) -> {
                int m = code & 255;
                c.w.set(x, y, z, m == GRAVEL || m == EARTH || m == RAKED ? PathBlock.joined(state(code), (dx, dz) -> beside(m, x + dx, z + dz)) : state(code));
            }, LAND).run(piece, c.town - 24 + LEVEL)));
        int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Post s : POSTS) {
            box[0] = Math.min(box[0], s.x());
            box[1] = Math.min(box[1], s.z());
            box[2] = Math.max(box[2], s.x());
            box[3] = Math.max(box[3], s.z());
        }
        parts.add(new CapitalCastle.Part("temple people", box[0], box[1], box[2], box[3], c -> { // last: each by what it tends
            for (int n = 0; n < POSTS.size(); n++) {
                Post s = POSTS.get(n);
                int who = n;
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + LEVEL + s.y(), s.z(), FACING[s.facing()], (l, p, yaw, seed) -> cleric(l, who, p, yaw));
            }
        }));
        return parts;
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final Direction.Axis[] AXES = {Direction.Axis.X, Direction.Axis.Z, Direction.Axis.Y};
    private static final String[] WOODS = {"ash", "beech", "chestnut", "willow", "alder", "pine", "rowan", "hazel", "linden"};
    /** The plants of {@link CapitalTempleGrounds}' kinds. */
    private static final Block[] PLANTS = {Blocks.SHORT_GRASS, Blocks.FERN, Blocks.TALL_GRASS, Blocks.LARGE_FERN, Blocks.OXEYE_DAISY, Blocks.LILY_OF_THE_VALLEY, Blocks.AZURE_BLUET, Blocks.BUSH, Blocks.DANDELION, Blocks.WHITE_TULIP};

    /** The block of one of the shape's codes (material, a, b, c: see {@link CapitalTempleShape}). */
    static BlockState state(int code) {
        int a = code >> 8 & 15, b = code >> 12 & 15, cc = code >> 16 & 15;
        return switch (code & 255) {
            case AIR -> Blocks.AIR.defaultBlockState();
            case STONE -> CapitalBlocks.TEMPLE_STONE.get().defaultBlockState();
            case MOSSY -> CapitalBlocks.TEMPLE_STONE_MOSSY.get().defaultBlockState();
            case DRESSED -> CapitalBlocks.TEMPLE_DRESSED.get().defaultBlockState();
            case SLAB -> slab(CapitalBlocks.TEMPLE_DRESSED_SLAB.get(), b == 1, false);
            case STAIR -> CapitalWall.stairs(CapitalBlocks.TEMPLE_DRESSED_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case WALL -> CapitalBlocks.TEMPLE_DRESSED_WALL.get().defaultBlockState();
            case PAVE -> CapitalBlocks.TEMPLE_PAVING.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case ROOF -> CapitalBlocks.TEMPLE_ROOF.get().defaultBlockState();
            case ROOF_SLAB -> slab(CapitalBlocks.TEMPLE_ROOF_SLAB.get(), b == 1, false);
            case ROOF_STAIR -> CapitalWall.stairs(CapitalBlocks.TEMPLE_ROOF_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case BRONZE -> CapitalBlocks.TEMPLE_BRONZE.get().defaultBlockState();
            case SIGIL -> CapitalBlocks.TEMPLE_SIGIL.get().defaultBlockState();
            case TIMBER -> CapitalBlocks.TEMPLE_TIMBER.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, AXES[a]);
            case PLANKS -> CapitalBlocks.TEMPLE_PLANKS.get().defaultBlockState();
            case PLANK_SLAB -> slab(CapitalBlocks.TEMPLE_PLANKS_SLAB.get(), b == 1, a == 1);
            case POST -> CapitalBlocks.TEMPLE_POST.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case COLUMN -> CapitalBlocks.TEMPLE_COLUMN.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case BRACKET -> CapitalBlocks.TEMPLE_BRACKET.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]);
            case LATTICE -> CapitalBlocks.TEMPLE_LATTICE.get().defaultBlockState().setValue(PlaneBlock.AXIS, a == 0 ? Direction.Axis.X : Direction.Axis.Z);
            case CHANNEL -> CapitalBlocks.ChannelBlock.joined(CapitalBlocks.TEMPLE_CHANNEL.get().defaultBlockState(), (a & 1) != 0, (a & 2) != 0, (a & 4) != 0, (a & 8) != 0);
            case STEP -> CapitalBlocks.TEMPLE_STEPPING_STONE.get().defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, a == 1);
            case MONOLITH -> CapitalBlocks.TEMPLE_MONOLITH.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case WATER -> Blocks.WATER.defaultBlockState();
            case GRASS -> Blocks.GRASS_BLOCK.defaultBlockState();
            case DIRT -> Blocks.DIRT.defaultBlockState();
            case PODZOL -> Blocks.PODZOL.defaultBlockState();
            case LITTER -> CapitalBlocks.TEMPLE_LITTER.get().defaultBlockState();
            case RAKED -> CapitalBlocks.TEMPLE_RAKED.get().defaultBlockState();
            case BARK -> b == 1 ? CapitalBlocks.TEMPLE_BARK_MOSSY.get().defaultBlockState()
                    : CapitalBlocks.TEMPLE_BARK.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, a == 0 ? Direction.Axis.Y : a == 1 ? Direction.Axis.X : Direction.Axis.Z);
            case GMOSS -> CapitalBlocks.TEMPLE_MOSS.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case FURN -> CapitalFurniture.of(F[code >> 8 & 255], FACING[code >> 16 & 3], code >> 18 & 15);
            case MOSS -> Blocks.MOSS_BLOCK.defaultBlockState();
            case CARPET -> Blocks.MOSS_CARPET.defaultBlockState();
            case GRAVEL -> CapitalBlocks.TEMPLE_GRAVEL.get().defaultBlockState();
            case EARTH -> CapitalBlocks.TEMPLE_EARTH.get().defaultBlockState();
            case COARSE -> Blocks.COARSE_DIRT.defaultBlockState();
            case LILY -> Blocks.LILY_PAD.defaultBlockState();
            case LIGHT -> Blocks.LIGHT.defaultBlockState().setValue(net.minecraft.world.level.block.LightBlock.LEVEL, a == 1 ? 14 : 11);
            case LOG -> {
                Trees.Wood wood = Trees.WOODS.get(WOODS[b]);
                yield (cc == 1 ? wood.wood() : wood.log()).get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, a == 0 ? Direction.Axis.Y : a == 1 ? Direction.Axis.X : Direction.Axis.Z);
            }
            case LEAF -> Trees.WOODS.get(WOODS[a]).leaves().get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            case PLANT -> a == CapitalTempleGrounds.TALL || a == CapitalTempleGrounds.LARGE_FERN
                    ? PLANTS[a].defaultBlockState().setValue(DoublePlantBlock.HALF, b == 1 ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER) : PLANTS[a].defaultBlockState();
            default -> throw new IllegalArgumentException("no such temple material: " + code);
        };
    }

    private static BlockState slab(Block slab, boolean top, boolean wet) {
        return slab.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM).setValue(SlabBlock.WATERLOGGED, wet);
    }
}
