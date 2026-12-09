package com.mechanical.capital;

import static com.mechanical.capital.CapitalMarketShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Trees;
import com.mechanical.capital.CapitalBlocks.AshlarBlock;
import com.mechanical.capital.CapitalBlocks.KindBlock;
import com.mechanical.capital.CapitalBlocks.Paving;
import com.mechanical.capital.CapitalBlocks.PlaneBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The Market Hall, landmark 6 (docs/capital-plan.md, "Market Hall: bygget"): the hall, its forecourt, lane and yard, its
 * furniture (castle_market_*) and its people at their posts. Its geometry is {@link CapitalMarketShape}'s and
 * {@link CapitalMarketGrounds}' (plain numbers, drawn and checked outside the game); this class gives their materials
 * blocks, builds their pieces as the castle's parts, and knows the hall's ground, where no house, grove, bank, wild plant
 * or street stall goes.
 */
final class CapitalMarket {
    /** The plan level of the plot. */
    static final int LEVEL = 6;

    private CapitalMarket() {}

    /** Whether plan (x, z) is the Market Hall's ground: the hall, its forecourt, the promenade, Market Lane and the yard. */
    static boolean plot(int x, int z) {
        return CapitalMarketGrounds.plot(x, z);
    }

    /** Whether no house may stand at plan (x, z): three blocks of open ground round the plot. */
    static boolean skirt(int x, int z) {
        return !plot(x, z) && x >= CapitalMarketGrounds.X0 - 3 && x <= CapitalMarketGrounds.X1 + 3 && z >= CapitalMarketGrounds.Z0 - 3 && z <= CapitalMarketGrounds.Z1 + 3;
    }

    static List<Piece> pieces() {
        List<Piece> ground = CapitalMarketGrounds.pieces(), all = new ArrayList<>(ground.subList(0, 1)); // the paving first; then the hall; then what stands round it
        all.addAll(CapitalMarketShape.pieces());
        all.addAll(ground.subList(1, ground.size()));
        return all;
    }

    /** Everything the hall writes, by cell (heights over the plot's ground block): for the tests. */
    static java.util.Map<BlockPos, Integer> codes() {
        java.util.Map<BlockPos, Integer> codes = new java.util.HashMap<>();
        for (Piece piece : pieces()) new CapitalMarketShape((x, y, z, code) -> codes.put(new BlockPos(x, y, z), code)).run(piece, 0);
        return codes;
    }

    /** Every piece of furniture set (heights over the ground block). */
    static List<Spot> spots() {
        List<Spot> spots = new ArrayList<>();
        for (Piece piece : pieces()) {
            CapitalMarketShape shape = new CapitalMarketShape((x, y, z, code) -> {});
            shape.run(piece, 0);
            spots.addAll(shape.spots);
        }
        return spots;
    }

    /** Someone at a post: who, the cell they stand in (y over the ground block), the way they look, what they are, and whether real furniture stands in for their own. */
    record Post(String who, int x, int y, int z, int facing, Enum<?> kind, boolean placed) {}

    /** The market's people, standing still at their posts (no talk, no rounds yet): each stallholder behind a counter, the weighmaster, the reeve, the tavern, porters, shoppers and the watch. */
    static final List<Post> POSTS = List.of(
            new Post("butcher", bay(1) + 2, 1, KEEP, S, WorkerJob.BUTCHER, true),
            new Post("butcher", bay(2) + 3, 1, KEEP, S, WorkerJob.BUTCHER, true),
            new Post("fishmonger", bay(3) + 2, 1, KEEP, S, WorkerJob.FISHER, true),
            new Post("fishmonger", bay(4) + 3, 1, KEEP, S, WorkerJob.FISHER, true),
            new Post("baker", bay(1) + 2, 1, row(KEEP, true), N, WorkerJob.BAKER, true),
            new Post("baker", bay(2) + 3, 1, row(KEEP, true), N, WorkerJob.BAKER, true),
            new Post("cheese seller", bay(3) + 3, 1, row(KEEP, true), N, WorkerJob.SELLER, true),
            new Post("spice merchant", bay(7) + 2, 1, KEEP, S, WorkerJob.APOTHECARY, true),
            new Post("greengrocer", bay(7) + 3, 1, row(KEEP, true), N, WorkerJob.SELLER, true),
            new Post("farmer", bay(8) + 4, 1, row(KEEP, true), N, WorkerJob.FARMER, true),
            new Post("fruit seller", bay(9) + 2, 1, KEEP, S, WorkerJob.SELLER, true),
            new Post("weighmaster", bay(6) - 3, 1, row(KEEP, true), N, TownRole.MONEYCOUNTER, true),
            new Post("market reeve", bay(6), 1, KEEP, S, TownRole.ORDERCLERK, true),
            new Post("innkeeper", bay(9) + 2, 1, row(KEEP, true), N, WorkerJob.INNKEEPER, true),
            new Post("cook", bay(10) + 3, 1, row(KEEP, true), S, WorkerJob.COOK, true),
            new Post("server", bay(10), 1, (AZ1 + HZ1) / 2, W, TownRole.SERVER, false),
            new Post("porter", HX0 + 4, 1, KEEP, S, WorkerJob.DOCKER, false),
            new Post("porter", HX1 + 2, 2, HZC - 1, W, WorkerJob.DOCKER, false), // on the loading dock
            new Post("porter", HX1 + 8, 1, HZC - 5, E, WorkerJob.DOCKER, false), // by the wagon's pole
            new Post("carter", HX1 + 5, 1, HZC - 5, S, WorkerJob.CARTER, false),
            new Post("shopper", bay(1) + 4, 1, HZC - 1, N, TownRole.TRAVELLER, false),
            new Post("shopper", bay(3) + 4, 1, HZC + 1, S, TownRole.TRAVELLER, false),
            new Post("shopper", bay(7) + 4, 1, HZC - 1, N, TownRole.TRAVELLER, false),
            new Post("sweeper", HX0 - 12, 1, HZC - 4, E, WorkerJob.SWEEPER, false),
            new Post("guard", HX0 - 3, 1, HZC - 3, W, GuardKind.GUARD, false),
            new Post("guard", HX1 - 2, 1, HZ1 + 3, S, GuardKind.GUARD, false));

    static List<CapitalCastle.Part> parts() {
        List<CapitalCastle.Part> parts = new ArrayList<>();
        for (Piece piece : pieces())
            parts.add(new CapitalCastle.Part(piece.name(), piece.x0(), piece.z0(), piece.x1(), piece.z1(),
                    c -> new CapitalMarketShape((x, y, z, code) -> c.w.set(x, y, z, state(code, c.w.at(x, y, z)))).run(piece, c.town - 24 + LEVEL)));
        int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Post s : POSTS) {
            box[0] = Math.min(box[0], s.x());
            box[1] = Math.min(box[1], s.z());
            box[2] = Math.max(box[2], s.x());
            box[3] = Math.max(box[3], s.z());
        }
        parts.add(new CapitalCastle.Part("market people", box[0], box[1], box[2], box[3], c -> { // last: each by what they keep
            for (Post s : POSTS)
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + LEVEL + s.y(), s.z(), FACING[s.facing()], s.kind() instanceof GuardKind k ? CapitalCastleFolk.guard(k)
                        : (l, p, yaw, seed) -> s.kind() instanceof TownRole r ? CapitalTownsperson.spawn(l, r, (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed())
                                : CapitalWorker.spawn(l, (WorkerJob) s.kind(), (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed()));
        }));
        return parts;
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final Direction.Axis[] AXES = {Direction.Axis.Y, Direction.Axis.X, Direction.Axis.Z};
    private static final String[] WOODS = {"linden", "chestnut"};
    private static final Paving[] PAVINGS = {Paving.FLAG, Paving.COBBLE, Paving.FAN};

    /** The block of one of the shape's codes at world {@code pos}: the stone and the paving show their part of one big picture by where they lie, the paving wears as the city's. */
    static BlockState state(int code, BlockPos pos) {
        int a = code >> 8 & 15, b = code >> 12 & 15, cc = code >> 16 & 15;
        return switch (code & 255) {
            case AIR -> Blocks.AIR.defaultBlockState();
            case ASHLAR -> AshlarBlock.at(CapitalBlocks.MARKET_STONE.get().defaultBlockState(), pos);
            case DRESSED -> CapitalBlocks.MARKET_DRESSED.get().defaultBlockState();
            case SLAB -> slab(CapitalBlocks.MARKET_DRESSED_SLAB.get(), b == 1);
            case STAIR -> CapitalWall.stairs(CapitalBlocks.MARKET_DRESSED_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case STRING -> CapitalBlocks.MARKET_STRING.get().defaultBlockState();
            case COLUMN -> CapitalBlocks.MARKET_COLUMN.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case ARCH -> CapitalBlocks.MARKET_ARCH.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]).setValue(CapitalBlocks.RoundArchBlock.KIND, b);
            case RAKE -> CapitalBlocks.MARKET_RAKE.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]);
            case FINIAL -> CapitalBlocks.MARKET_FINIAL.get().defaultBlockState();
            case SHINGLE -> CapitalBlocks.MARKET_SHINGLE.get().defaultBlockState();
            case SH_SLAB -> slab(CapitalBlocks.MARKET_SHINGLE_SLAB.get(), b == 1);
            case SH_STAIR -> CapitalWall.stairs(CapitalBlocks.MARKET_SHINGLE_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case BEAM -> CapitalBlocks.MARKET_BEAM.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, AXES[a]);
            case PLANKS -> CapitalBlocks.MARKET_PLANKS.get().defaultBlockState();
            case PLANK_SLAB -> slab(CapitalBlocks.MARKET_PLANKS_SLAB.get(), b == 1);
            case PLANK_STAIR -> CapitalWall.stairs(CapitalBlocks.MARKET_PLANKS_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case PLASTER -> CapitalBlocks.MARKET_PLASTER.get().defaultBlockState();
            case LOUVRE -> CapitalBlocks.MARKET_LOUVRE.get().defaultBlockState();
            case BRACKET -> CapitalBlocks.MARKET_BRACKET.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]);
            case GLASS -> CapitalBlocks.LIBRARY_LEADED.get().defaultBlockState().setValue(PlaneBlock.AXIS, a == 0 ? Direction.Axis.X : Direction.Axis.Z).setValue(PlaneBlock.PART, 0);
            case FLAG, COBBLE, FAN -> CapitalBlocks.paving(PAVINGS[(code & 255) - FLAG], CapitalGround.wear(pos.getX(), pos.getZ(), a == 2 ? 6 : a == 1 ? 3.5 : 1.5, a == 0 ? 0.3 : 0, a == 2 ? 0.9 : 0.5), pos);
            case PALE, DARK, RED -> CapitalBlocks.SQUARE_PAVING.get().defaultBlockState().setValue(KindBlock.KIND, (code & 255) - PALE);
            case LOG -> {
                Trees.Wood wood = Trees.WOODS.get(WOODS[b]);
                yield (cc == 1 ? wood.wood() : wood.log()).get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, AXES[a]);
            }
            case LEAF -> Trees.WOODS.get(WOODS[a]).leaves().get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            case COARSE -> Blocks.COARSE_DIRT.defaultBlockState();
            case FURN -> CapitalFurniture.of(F_SET[code >> 8 & 255], FACING[code >> 16 & 3], code >> 18 & 15);
            default -> throw new IllegalArgumentException("no such market material: " + code);
        };
    }

    private static BlockState slab(Block slab, boolean top) {
        return slab.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }
}
