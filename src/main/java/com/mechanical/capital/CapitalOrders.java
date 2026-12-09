package com.mechanical.capital;

import static com.mechanical.capital.CapitalOrdersShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Trees;
import com.mechanical.capital.CapitalBlocks.AshlarBlock;
import com.mechanical.capital.CapitalBlocks.KindBlock;
import com.mechanical.capital.CapitalBlocks.Paving;
import com.mechanical.capital.CapitalBlocks.PlaneBlock;
import com.mechanical.capital.CapitalBlocks.TimberFrameBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The Order Hall, landmark 9 (docs/capital-plan.md, "Order Hall: bygget"): the guild hall of commissions with its booths,
 * order board, pickup counter, offices and guild chamber, its forecourt, couriers' yard and lanes, its furniture
 * (castle_order_*) and its people at their posts. The geometry is {@link CapitalOrdersShape}'s and
 * {@link CapitalOrdersGrounds}' (plain numbers, drawn and checked outside the game); this class gives their materials
 * blocks and builds their pieces as the castle's parts.
 */
final class CapitalOrders {
    /** The plan level of the plot. */
    static final int LEVEL = 6;

    private CapitalOrders() {}

    /** Whether plan (x, z) is the Order Hall's ground: the house, the forecourt, the couriers' yard and the lanes. */
    static boolean plot(int x, int z) {
        return CapitalOrdersGrounds.plot(x, z);
    }

    /** Whether no house may stand at plan (x, z): three blocks of open ground round the plot. */
    static boolean skirt(int x, int z) {
        if (plot(x, z)) return false;
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) if (plot(x + dx, z + dz)) return true;
        return false;
    }

    static List<Piece> pieces() {
        List<Piece> ground = CapitalOrdersGrounds.pieces(), all = new ArrayList<>(ground.subList(0, 1)); // the paving first; then the house; then what stands round it
        all.addAll(CapitalOrdersShape.pieces());
        all.addAll(ground.subList(1, ground.size()));
        return all;
    }

    /** Everything the Order Hall writes, by cell (heights over the plot's ground block): for the tests. */
    static java.util.Map<BlockPos, Integer> codes() {
        java.util.Map<BlockPos, Integer> codes = new java.util.HashMap<>();
        for (Piece piece : pieces()) new CapitalOrdersShape((x, y, z, code) -> codes.put(new BlockPos(x, y, z), code)).run(piece, 0);
        return codes;
    }

    /** Every piece of furniture set (heights over the ground block). */
    static List<Spot> spots() {
        List<Spot> spots = new ArrayList<>();
        for (Piece piece : pieces()) {
            CapitalOrdersShape shape = new CapitalOrdersShape((x, y, z, code) -> {});
            shape.run(piece, 0);
            spots.addAll(shape.spots);
        }
        return spots;
    }

    /** Someone at a post: who, the cell they stand in (y over the ground block), the way they look, what they are, and whether real furniture stands in for their own. */
    record Post(String who, int x, int y, int z, int facing, Enum<?> kind, boolean placed) {}

    /** The Order Hall's people, standing still at their posts: a clerk in every booth, the hall master, the sealer, the storekeeper, couriers, customers, a guard. */
    static final List<Post> POSTS = posts();

    private static List<Post> posts() {
        List<Post> l = new ArrayList<>();
        for (int s = 0; s < 2; s++)
            for (int k = 0; k < 5; k++)
                l.add(new Post(GUILD_NAME[s * 5 + k] + "s' clerk", bx(s, 1), FL + 1, BZ + 4 * k + 1, s == 0 ? E : W, TownRole.ORDERCLERK, true));
        l.add(new Post("hall master", -125, FL + 1, 203, N, TownRole.BANKER, true));
        l.add(new Post("sealer", -112, FL + 1, 196, N, WorkerJob.SCRIBE, true));
        l.add(new Post("storekeeper", -117, FL + 1, 199, N, WorkerJob.SELLER, true));
        l.add(new Post("courier", -108, FL + 1, 201, W, WorkerJob.CARTER, false));
        l.add(new Post("courier at the cart", -103, 1, 199, N, WorkerJob.CARTER, false));
        l.add(new Post("guild warden", -120, GF + 1, 204, N, TownRole.CLERK, true));
        l.add(new Post("traveller at the smiths", WC + 1, FL + 1, BZ + 1, W, TownRole.TRAVELLER, false));
        l.add(new Post("customer at the coopers", WC + 1, FL + 1, BZ + 5, W, WorkerJob.FARMER, false));
        l.add(new Post("customer at the glassblowers", EC - 1, FL + 1, BZ + 9, E, TownRole.TRAVELLER, false));
        l.add(new Post("customer at the board", XC + 2, FL + 1, 186, S, WorkerJob.TAILOR, false));
        l.add(new Post("customer at the pickup counter", -119, FL + 1, SZ - 1, S, TownRole.TRAVELLER, false));
        l.add(new Post("door guard", XC - 3, 1, Z0 - 2, N, GuardKind.GUARD, false));
        return List.copyOf(l);
    }

    static List<CapitalCastle.Part> parts() {
        List<CapitalCastle.Part> parts = new ArrayList<>();
        for (Piece piece : pieces())
            parts.add(new CapitalCastle.Part(piece.name(), piece.x0(), piece.z0(), piece.x1(), piece.z1(),
                    c -> new CapitalOrdersShape((x, y, z, code) -> c.w.set(x, y, z, state(code, c.w.at(x, y, z)))).run(piece, c.town - 24 + LEVEL)));
        int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Post s : POSTS) {
            box[0] = Math.min(box[0], s.x());
            box[1] = Math.min(box[1], s.z());
            box[2] = Math.max(box[2], s.x());
            box[3] = Math.max(box[3], s.z());
        }
        parts.add(new CapitalCastle.Part("order people", box[0], box[1], box[2], box[3], c -> { // last: each by what they keep
            for (Post s : POSTS)
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + LEVEL + s.y(), s.z(), FACING[s.facing()], s.kind() instanceof GuardKind k ? CapitalCastleFolk.guard(k)
                        : (l, p, yaw, seed) -> s.kind() instanceof TownRole r ? CapitalTownsperson.spawn(l, r, (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed())
                                : CapitalWorker.spawn(l, (WorkerJob) s.kind(), (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed()));
        }));
        return parts;
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final Direction.Axis[] AXES = {Direction.Axis.X, Direction.Axis.Y, Direction.Axis.Z};

    /** The block of one of the shape's codes at world {@code pos}: the ironstone shows its part of one big picture by where it lies, the paving wears as the city's. */
    static BlockState state(int code, BlockPos pos) {
        int a = code >> 8 & 15, b = code >> 12 & 15, cc = code >> 16 & 15;
        return switch (code & 255) {
            case AIR -> Blocks.AIR.defaultBlockState();
            case STONE -> AshlarBlock.at(CapitalBlocks.ORDER_STONE.get().defaultBlockState(), pos);
            case DRESSED -> CapitalBlocks.ORDER_DRESSED.get().defaultBlockState();
            case SLAB -> slab(CapitalBlocks.ORDER_DRESSED_SLAB.get(), b == 1);
            case STAIR -> CapitalWall.stairs(CapitalBlocks.ORDER_DRESSED_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case ARCH -> CapitalBlocks.ORDER_ARCH.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]).setValue(CapitalBlocks.RoundArchBlock.KIND, b);
            case FRAME -> CapitalBlocks.ORDER_FRAME.get().defaultBlockState().setValue(TimberFrameBlock.PATTERN, a).setValue(TimberFrameBlock.U, b).setValue(TimberFrameBlock.V, cc)
                    .setValue(TimberFrameBlock.AXIS, (code >> 20 & 1) == 0 ? Direction.Axis.X : Direction.Axis.Z);
            case BEAM -> CapitalBlocks.ORDER_BEAM.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, AXES[a]);
            case PLASTER -> CapitalBlocks.ORDER_PLASTER.get().defaultBlockState();
            case FLOOR -> CapitalBlocks.ORDER_FLOOR.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case PLANKS -> CapitalBlocks.ORDER_PLANKS.get().defaultBlockState();
            case PSLAB -> slab(CapitalBlocks.ORDER_PLANKS_SLAB.get(), b == 1);
            case TILE -> CapitalBlocks.GREEN_TILES.full().get().defaultBlockState();
            case TSTAIR -> CapitalWall.stairs(CapitalBlocks.GREEN_TILES.stairs().get().defaultBlockState(), FACING[a], b == 1);
            case TSLAB -> slab(CapitalBlocks.GREEN_TILES.slab().get(), b == 1);
            case GLASS -> CapitalBlocks.LIBRARY_LEADED.get().defaultBlockState().setValue(PlaneBlock.AXIS, a == 0 ? Direction.Axis.X : Direction.Axis.Z).setValue(PlaneBlock.PART, 0);
            case CASE -> (b == 1 ? CapitalBlocks.CASEMENT_LIT : CapitalBlocks.CASEMENT).get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a])
                    .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, cc == 1 ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
            case LOUVRE -> CapitalBlocks.MARKET_LOUVRE.get().defaultBlockState();
            case BARGE -> CapitalBlocks.ORDER_BARGE.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]);
            case FINIAL -> CapitalBlocks.MARKET_FINIAL.get().defaultBlockState();
            case FLAG, COBBLE -> CapitalBlocks.paving((code & 255) == FLAG ? Paving.FLAG : Paving.COBBLE,
                    CapitalGround.wear(pos.getX(), pos.getZ(), a == 2 ? 6 : a == 1 ? 3.5 : 1.5, a == 0 ? 0.3 : 0, a == 2 ? 0.9 : 0.5), pos);
            case LOG -> Trees.WOODS.get("linden").log().get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
            case LEAF -> Trees.WOODS.get("linden").leaves().get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            case COARSE -> Blocks.COARSE_DIRT.defaultBlockState();
            case FURN -> CapitalFurniture.of(F_SET[code >> 8 & 255], FACING[code >> 16 & 3], code >> 18 & 15);
            default -> throw new IllegalArgumentException("no such order hall material: " + code);
        };
    }

    private static BlockState slab(Block slab, boolean top) {
        return slab.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }
}
