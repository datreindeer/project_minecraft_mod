package com.mechanical.capital;

import static com.mechanical.capital.CapitalBankShape.*;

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
 * The Bank, landmark 8 (docs/capital-plan.md, "Bank: bygget"): the granite house with its portico, banking hall and vault,
 * its forecourt, lanes and yard, its furniture (castle_bank_*) and its people at their posts. The geometry is
 * {@link CapitalBankShape}'s and {@link CapitalBankGrounds}' (plain numbers, drawn and checked outside the game); this class
 * gives their materials blocks and builds their pieces as the castle's parts.
 */
final class CapitalBank {
    /** The plan level of the plot. */
    static final int LEVEL = 14;

    private CapitalBank() {}

    /** Whether plan (x, z) is the Bank's ground: the house, the forecourt to the castle road, the lanes and the yard. */
    static boolean plot(int x, int z) {
        return CapitalBankGrounds.plot(x, z);
    }

    /** Whether no house may stand at plan (x, z): three blocks of open ground round the plot (not over the road). */
    static boolean skirt(int x, int z) {
        if (plot(x, z)) return false;
        return x >= CapitalBankGrounds.GX0 - 3 && z >= CapitalBankGrounds.GZ0 - 3 && z <= CapitalBankGrounds.GZ1 + 3 && x <= X1;
    }

    static List<Piece> pieces() {
        List<Piece> ground = CapitalBankGrounds.pieces(), all = new ArrayList<>(ground.subList(0, 1)); // the paving first; then the house; then what stands round it
        all.addAll(CapitalBankShape.pieces());
        all.addAll(ground.subList(1, ground.size()));
        return all;
    }

    /** Everything the Bank writes, by cell (heights over the plot's ground block): for the tests. */
    static java.util.Map<BlockPos, Integer> codes() {
        java.util.Map<BlockPos, Integer> codes = new java.util.HashMap<>();
        for (Piece piece : pieces()) new CapitalBankShape((x, y, z, code) -> codes.put(new BlockPos(x, y, z), code)).run(piece, 0);
        return codes;
    }

    /** Every piece of furniture set (heights over the ground block). */
    static List<Spot> spots() {
        List<Spot> spots = new ArrayList<>();
        for (Piece piece : pieces()) {
            CapitalBankShape shape = new CapitalBankShape((x, y, z, code) -> {});
            shape.run(piece, 0);
            spots.addAll(shape.spots);
        }
        return spots;
    }

    /** Someone at a post: who, the cell they stand in (y over the ground block), the way they look, what they are, and whether real furniture stands in for their own. */
    record Post(String who, int x, int y, int z, int facing, Enum<?> kind, boolean placed) {}

    /** The Bank's people, standing still at their posts: the director, the tellers, the money-changers, the counting clerks, the guards, customers, the cart's men. */
    static final List<Post> POSTS = List.of(
            new Post("director", -134, UP + 1, 71, W, TownRole.BANKER, true),
            new Post("secretary", -144, UP + 1, 75, S, TownRole.CLERK, true),
            new Post("ledger keeper", -138, UP + 1, 50, S, WorkerJob.SCRIBE, true),
            new Post("teller", -144, FL + 1, 58, E, TownRole.CLERK, true),
            new Post("teller", -144, FL + 1, 61, E, TownRole.CLERK, true),
            new Post("teller", -144, FL + 1, 67, E, TownRole.CLERK, true),
            new Post("money-changer", -141, FL + 1, Z0 + 1, S, TownRole.MONEYCOUNTER, true),
            new Post("money-changer", -137, FL + 1, Z0 + 1, S, TownRole.MONEYCOUNTER, true),
            new Post("counting clerk", -144, FL + 1, 75, S, TownRole.MONEYCOUNTER, true),
            new Post("counting clerk", -139, FL + 1, 75, S, TownRole.MONEYCOUNTER, true),
            new Post("door guard", PX0 + 1, FL + 1, ZC - 2, E, TownRole.BANKGUARD, true),
            new Post("guard room sentry", -133, FL + 1, 52, S, TownRole.BANKGUARD, true),
            new Post("vault guard", -150, VF + 1, 50, E, TownRole.BANKGUARD, true),
            new Post("customer", -142, FL + 1, 58, W, TownRole.TRAVELLER, false),
            new Post("customer", -142, FL + 1, 67, W, TownRole.TRAVELLER, false),
            new Post("carter", -146, 1, 79, W, WorkerJob.CARTER, false),
            new Post("porter", -151, 1, 79, N, WorkerJob.DOCKER, false));

    static List<CapitalCastle.Part> parts() {
        List<CapitalCastle.Part> parts = new ArrayList<>();
        for (Piece piece : pieces())
            parts.add(new CapitalCastle.Part(piece.name(), piece.x0(), piece.z0(), piece.x1(), piece.z1(),
                    c -> new CapitalBankShape((x, y, z, code) -> c.w.set(x, y, z, state(code, c.w.at(x, y, z)))).run(piece, c.town - 24 + LEVEL)));
        int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Post s : POSTS) {
            box[0] = Math.min(box[0], s.x());
            box[1] = Math.min(box[1], s.z());
            box[2] = Math.max(box[2], s.x());
            box[3] = Math.max(box[3], s.z());
        }
        parts.add(new CapitalCastle.Part("bank people", box[0], box[1], box[2], box[3], c -> { // last: each by what they keep
            for (Post s : POSTS)
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + LEVEL + s.y(), s.z(), FACING[s.facing()], s.kind() instanceof GuardKind k ? CapitalCastleFolk.guard(k)
                        : (l, p, yaw, seed) -> s.kind() instanceof TownRole r ? CapitalTownsperson.spawn(l, r, (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed())
                                : CapitalWorker.spawn(l, (WorkerJob) s.kind(), (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed()));
        }));
        return parts;
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /** The block of one of the shape's codes at world {@code pos}: the granite shows its part of one big picture by where it lies, the lanes' paving wears as the city's. */
    static BlockState state(int code, BlockPos pos) {
        int a = code >> 8 & 15, b = code >> 12 & 15;
        return switch (code & 255) {
            case AIR -> Blocks.AIR.defaultBlockState();
            case RUSTIC -> AshlarBlock.at(CapitalBlocks.BANK_RUSTIC.get().defaultBlockState(), pos);
            case STONE -> AshlarBlock.at(CapitalBlocks.BANK_STONE.get().defaultBlockState(), pos);
            case DRESSED -> CapitalBlocks.BANK_DRESSED.get().defaultBlockState();
            case SLAB -> slab(CapitalBlocks.BANK_DRESSED_SLAB.get(), b == 1);
            case STAIR -> CapitalWall.stairs(CapitalBlocks.BANK_DRESSED_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case CORNICE -> CapitalBlocks.BANK_CORNICE.get().defaultBlockState();
            case COLUMN -> CapitalBlocks.BANK_COLUMN.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case ARCH -> facing(CapitalBlocks.BANK_ARCH.get(), a, b);
            case RAKE -> facing(CapitalBlocks.BANK_RAKE.get(), a, b);
            case LEAD -> CapitalBlocks.BANK_LEAD.get().defaultBlockState();
            case LEAD_SLAB -> slab(CapitalBlocks.BANK_LEAD_SLAB.get(), b == 1);
            case SLOPE -> facing(CapitalBlocks.BANK_LEAD_SLOPE.get(), a, b);
            case MARBLE -> CapitalBlocks.BANK_MARBLE.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case CEIL -> CapitalBlocks.BANK_CEILING.get().defaultBlockState();
            case PANEL -> CapitalBlocks.BANK_PANEL.get().defaultBlockState();
            case GRILLE -> CapitalBlocks.BANK_GRILLE.get().defaultBlockState().setValue(PlaneBlock.AXIS, a == 0 ? Direction.Axis.X : Direction.Axis.Z);
            case GLASS -> CapitalBlocks.LIBRARY_LEADED.get().defaultBlockState().setValue(PlaneBlock.AXIS, a == 0 ? Direction.Axis.X : Direction.Axis.Z).setValue(PlaneBlock.PART, 0);
            case PAVE -> CapitalBlocks.BANK_PAVING.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case FLAG, COBBLE -> CapitalBlocks.paving((code & 255) == FLAG ? Paving.FLAG : Paving.COBBLE,
                    CapitalGround.wear(pos.getX(), pos.getZ(), a == 2 ? 6 : a == 1 ? 3.5 : 1.5, a == 0 ? 0.3 : 0, a == 2 ? 0.9 : 0.5), pos);
            case LOG -> Trees.WOODS.get("linden").log().get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
            case LEAF -> Trees.WOODS.get("linden").leaves().get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            case COARSE -> Blocks.COARSE_DIRT.defaultBlockState();
            case FURN -> CapitalFurniture.of(F_SET[code >> 8 & 255], FACING[code >> 16 & 3], code >> 18 & 15);
            default -> throw new IllegalArgumentException("no such bank material: " + code);
        };
    }

    private static BlockState facing(Block block, int facing, int kind) {
        return block.defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[facing]).setValue(CapitalBlocks.RoundArchBlock.KIND, kind);
    }

    private static BlockState slab(Block slab, boolean top) {
        return slab.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }
}
