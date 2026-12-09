package com.mechanical.capital;

import static com.mechanical.capital.CapitalLibraryShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Trees;
import com.mechanical.capital.CapitalBlocks.AshlarBlock;
import com.mechanical.capital.CapitalBlocks.KindBlock;
import com.mechanical.capital.CapitalBlocks.PathBlock;
import com.mechanical.capital.CapitalBlocks.PlaneBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The Library, landmark 17 in the scholars' district south of the Cathedral (docs/capital-plan.md, "Library: bygget"):
 * the shell, its grounds, its furniture (castle_library_*) and its staff at their posts. Its geometry is {@link CapitalLibraryShape}'s and {@link CapitalLibraryGrounds}'s
 * (plain numbers, drawn and checked outside the game); this class gives their materials blocks, builds their pieces as
 * the castle's parts, and knows the Library's ground, where no house, grove, bank, wild plant or stall goes.
 */
final class CapitalLibrary {
    /** The plan level of the plot. */
    static final int LEVEL = 14;

    private CapitalLibrary() {}

    /** Whether plan (x, z) is the Library's ground: buildings, forecourt, court, garden and yards. */
    static boolean plot(int x, int z) {
        return CapitalLibraryGrounds.plot(x, z);
    }

    /** Whether no house may stand at plan (x, z): three blocks of open ground outside the Library's walls. */
    static boolean skirt(int x, int z) {
        if (plot(x, z) || x < CapitalLibraryGrounds.X0 - 3 || x > CapitalLibraryGrounds.X1 + 3 || z < CapitalLibraryGrounds.Z0 - 3 || z > CapitalLibraryGrounds.Z1 + 3) return false;
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++) if (plot(x + dx, z + dz)) return true;
        return false;
    }

    static List<Piece> pieces() {
        List<Piece> all = new ArrayList<>(CapitalLibraryGrounds.pieces().subList(0, 3)); // forecourt, yards and garden first; then the buildings; the court and the trees over them
        all.addAll(CapitalLibraryShape.pieces());
        all.addAll(CapitalLibraryGrounds.pieces().subList(3, CapitalLibraryGrounds.pieces().size()));
        return all;
    }

    /** Everything the Library writes, by cell (heights over the plot's ground block): for the tests and the gravel's edges. */
    static java.util.Map<BlockPos, Integer> codes() {
        java.util.Map<BlockPos, Integer> codes = new java.util.HashMap<>();
        for (Piece piece : pieces()) new CapitalLibraryShape((x, y, z, code) -> codes.put(new BlockPos(x, y, z), code)).run(piece, 0);
        return codes;
    }

    /** Every piece of furniture set (heights over the plot's ground block). */
    static List<Spot> spots() {
        List<Spot> spots = new ArrayList<>();
        for (Piece piece : pieces()) {
            CapitalLibraryShape shape = new CapitalLibraryShape((x, y, z, code) -> {});
            shape.run(piece, 0);
            spots.addAll(shape.spots);
        }
        return spots;
    }

    /** Made on first use: what a gravel block has beside it. */
    private static final class Laid {
        static final java.util.Map<BlockPos, Integer> CODES = codes();
    }

    /** What lies at (x, y, z) for a gravel block beside it ({@link PathBlock#OWN}); unwritten ground of the plot is turf. */
    private static int beside(int x, int y, int z) {
        Integer code = Laid.CODES.get(new BlockPos(x, y, z)), over = Laid.CODES.get(new BlockPos(x, y + 1, z));
        int m = code == null ? (y == 0 && plot(x, z) ? GRASS : -1) : code & 255, o = over == null ? AIR : over & 255;
        if (m == GRAVEL) return PathBlock.OWN;
        return (m == GRASS || m == DIRT || m == COARSE) && (o == AIR || o == PLANT || o == LIGHT) ? PathBlock.SOIL : PathBlock.OTHER;
    }

    /** One of the staff at a post: who, the cell they stand in (y over the plot's ground block), the way they look, what they are, and whether real furniture stands in for their own. */
    record Post(String who, int x, int y, int z, int facing, Enum<?> kind, boolean placed) {}

    /**
     * The staff, standing still at their posts (no talk, no rounds yet). The librarians' own bookcase stands at their
     * right hand, so each is set with a real case, trolley or board there; the scribes, the binder, the map maker and the
     * astronomer face the real desk, frame, table or chart. The scholars keep their own bench and table.
     */
    static final List<Post> POSTS = List.of(
            new Post("head librarian", 55, 4, -172, S, TownRole.LIBRARIAN, true), // behind the issue desk, the trolley at her right
            new Post("librarian", 63, 4, -179, N, TownRole.LIBRARIAN, true), // shelving in a ground-floor alcove
            new Post("librarian", 46, 10, -180, W, TownRole.LIBRARIAN, true), // on the lower gallery, by a trolley at the wall cases
            new Post("scholar", 25, 4, -176, S, TownRole.SCHOLAR, false), // the west end, by the great book
            new Post("scholar", 43, 4, -180, N, TownRole.SCHOLAR, false), // a window alcove
            new Post("scholar", 67, 10, -164, E, TownRole.SCHOLAR, false), // the lower gallery's south walk, at the balustrade
            new Post("scribe", 30, 4, -191, W, WorkerJob.SCRIBE, true), // the scriptorium's desks
            new Post("scribe", 30, 4, -188, W, WorkerJob.SCRIBE, true),
            new Post("bookbinder", 34, 4, -200, S, WorkerJob.TAILOR, true), // at the sewing frame
            new Post("map maker", 33, 10, -201, S, TownRole.MAPMAKER, true), // at the chart table
            new Post("archivist", 74, 4, -184, E, WorkerJob.CARETAKER, false), // the archive, at the head of the strongroom's stair
            new Post("lecturer", 80, 10, -203, W, TownRole.LIBRARIAN, true), // at the slate board
            new Post("astronomer", 94, 34, -165, S, TownRole.MAPMAKER, true), // the lantern, at the chart
            new Post("porter", 58, 4, -157, S, WorkerJob.CARETAKER, false), // the loggia
            new Post("gardener", 49, 4, -194, S, WorkerJob.GARDENER, true)); // the court's physic bed

    static List<CapitalCastle.Part> parts() {
        List<CapitalCastle.Part> parts = new ArrayList<>();
        for (Piece piece : pieces())
            parts.add(new CapitalCastle.Part(piece.name(), piece.x0(), piece.z0(), piece.x1(), piece.z1(), c -> {
                int ground = c.town - 24 + LEVEL;
                new CapitalLibraryShape((x, y, z, code) -> c.w.set(x, y, z, (code & 255) == GRAVEL
                        ? PathBlock.joined(state(code), (dx, dz) -> beside(x + dx, y - ground, z + dz)) : placed(state(code), code, x, y, z, ground))).run(piece, ground);
            }));
        int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Post s : POSTS) {
            box[0] = Math.min(box[0], s.x());
            box[1] = Math.min(box[1], s.z());
            box[2] = Math.max(box[2], s.x());
            box[3] = Math.max(box[3], s.z());
        }
        parts.add(new CapitalCastle.Part("library people", box[0], box[1], box[2], box[3], c -> { // last: each by the furniture it works at
            for (Post s : POSTS)
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + LEVEL + s.y(), s.z(), FACING[s.facing()],
                        (l, p, yaw, seed) -> s.kind() instanceof TownRole r ? CapitalTownsperson.spawn(l, r, (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed())
                                : CapitalWorker.spawn(l, (WorkerJob) s.kind(), (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed()));
        }));
        return parts;
    }

    /** The ashlar and the brick show their part of one big picture by where they stand; the plinth's batter stands out where its side is free. */
    private static BlockState placed(BlockState state, int code, int x, int y, int z, int ground) {
        if ((code & 255) == PLINTH) {
            boolean[] free = new boolean[4];
            for (int d = 0; d < 4; d++) {
                Integer by = Laid.CODES.get(new BlockPos(x + FACING[d].getStepX(), y - ground, z + FACING[d].getStepZ()));
                int m = by == null ? AIR : by & 255;
                free[d] = m == AIR || m == LIGHT || m == PLANT || m == FURN || m == LEAF;
            }
            return CapitalBlocks.ChannelBlock.joined(state, free[0], free[1], free[2], free[3]);
        }
        return state.getBlock() instanceof AshlarBlock ? AshlarBlock.at(state, new BlockPos(x, y, z)) : state;
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final Direction.Axis[] AXES = {Direction.Axis.X, Direction.Axis.Z, Direction.Axis.Y};
    private static final String[] WOODS = {"linden", "chestnut", "rowan", "hazel"};
    /** The plants of {@link CapitalLibraryGrounds}' kinds. */
    private static final Block[] PLANTS = {Blocks.SHORT_GRASS, Blocks.FERN, Blocks.ALLIUM, Blocks.LILY_OF_THE_VALLEY, Blocks.OXEYE_DAISY, Blocks.AZURE_BLUET, Blocks.BUSH, Blocks.ROSE_BUSH,
            Blocks.WHITE_TULIP, Blocks.CORNFLOWER};

    /** The block of one of the shape's codes (material, a, b, c: see {@link CapitalLibraryShape}). */
    static BlockState state(int code) {
        int a = code >> 8 & 15, b = code >> 12 & 15, cc = code >> 16 & 15;
        return switch (code & 255) {
            case AIR -> Blocks.AIR.defaultBlockState();
            case ASHLAR -> CapitalBlocks.LIBRARY_ASHLAR.get().defaultBlockState();
            case BRICK -> CapitalBlocks.LIBRARY_BRICK.get().defaultBlockState();
            case DRESSED -> CapitalBlocks.LIBRARY_DRESSED.get().defaultBlockState();
            case SLAB -> slab(CapitalBlocks.LIBRARY_DRESSED_SLAB.get(), b == 1);
            case STAIR -> CapitalWall.stairs(CapitalBlocks.LIBRARY_DRESSED_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case POST -> CapitalBlocks.LIBRARY_DRESSED_WALL.get().defaultBlockState();
            case STRING -> CapitalBlocks.LIBRARY_STRING.get().defaultBlockState();
            case CORNICE -> CapitalBlocks.LIBRARY_CORNICE.get().defaultBlockState();
            case SIGIL -> CapitalBlocks.LIBRARY_SIGIL.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case SLATE -> CapitalBlocks.LIBRARY_SLATE.get().defaultBlockState();
            case SLATE_SLAB -> slab(CapitalBlocks.LIBRARY_SLATE_SLAB.get(), b == 1);
            case SLATE_STAIR -> CapitalWall.stairs(CapitalBlocks.LIBRARY_SLATE_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case COPPER -> CapitalBlocks.LIBRARY_COPPER.get().defaultBlockState();
            case COPPER_SLAB -> slab(CapitalBlocks.LIBRARY_COPPER_SLAB.get(), b == 1);
            case GLASS -> CapitalBlocks.LIBRARY_LEADED.get().defaultBlockState().setValue(PlaneBlock.AXIS, a == 0 ? Direction.Axis.X : Direction.Axis.Z).setValue(PlaneBlock.PART, b);
            case HEAD -> CapitalBlocks.LIBRARY_WINDOW_HEAD.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]).setValue(CapitalBlocks.RoundArchBlock.KIND, b);
            case ARCH -> CapitalBlocks.LIBRARY_ARCH.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]).setValue(CapitalBlocks.RoundArchBlock.KIND, b);
            case RAKE -> CapitalBlocks.LIBRARY_RAKE.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]);
            case WEATHER -> CapitalBlocks.LIBRARY_WEATHERING.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]);
            case PIER -> CapitalBlocks.LIBRARY_PIER.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case COLUMN -> CapitalBlocks.LIBRARY_COLUMN.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case BEAM -> CapitalBlocks.LIBRARY_BEAM.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, AXES[a]);
            case PLANKS -> CapitalBlocks.LIBRARY_PLANKS.get().defaultBlockState();
            case PLANK_SLAB -> slab(CapitalBlocks.LIBRARY_PLANKS_SLAB.get(), b == 1);
            case PLANK_STAIR -> CapitalWall.stairs(CapitalBlocks.LIBRARY_PLANKS_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case PARQUET -> CapitalBlocks.LIBRARY_PARQUET.get().defaultBlockState();
            case PAVE -> CapitalBlocks.LIBRARY_PAVING.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case SHELF -> CapitalBlocks.LIBRARY_SHELF.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]).setValue(CapitalBlocks.ArchBlock.KIND, b);
            case PANEL -> CapitalBlocks.LIBRARY_PANEL.get().defaultBlockState();
            case RAIL -> CapitalBlocks.LIBRARY_BALUSTRADE.get().defaultBlockState().setValue(PlaneBlock.AXIS, a == 0 ? Direction.Axis.X : Direction.Axis.Z);
            case BRACKET -> CapitalBlocks.LIBRARY_BRACKET.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]);
            case FINIAL -> CapitalBlocks.LIBRARY_FINIAL.get().defaultBlockState();
            case ARMILLARY -> CapitalBlocks.LIBRARY_ARMILLARY.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case LIGHT -> Blocks.LIGHT.defaultBlockState().setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 14);
            case GRASS -> Blocks.GRASS_BLOCK.defaultBlockState();
            case DIRT -> Blocks.DIRT.defaultBlockState();
            case COARSE -> Blocks.COARSE_DIRT.defaultBlockState();
            case GRAVEL -> CapitalBlocks.LIBRARY_GRAVEL.get().defaultBlockState();
            case LOG -> {
                Trees.Wood wood = Trees.WOODS.get(WOODS[b]);
                yield (cc == 1 ? wood.wood() : wood.log()).get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, a == 0 ? Direction.Axis.Y : a == 1 ? Direction.Axis.X : Direction.Axis.Z);
            }
            case LEAF -> Trees.WOODS.get(WOODS[a]).leaves().get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            case PLANT -> a == CapitalLibraryGrounds.ROSE
                    ? PLANTS[a].defaultBlockState().setValue(DoublePlantBlock.HALF, b == 1 ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER) : PLANTS[a].defaultBlockState();
            case PLINTH -> CapitalBlocks.LIBRARY_PLINTH.get().defaultBlockState().setValue(CapitalBlocks.PlinthBlock.ROW, a);
            case FURN -> CapitalFurniture.of(F_SET[code >> 8 & 255], FACING[code >> 16 & 3], code >> 18 & 15);
            default -> throw new IllegalArgumentException("no such library material: " + code);
        };
    }

    private static BlockState slab(Block slab, boolean top) {
        return slab.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }
}
