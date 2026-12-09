package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.EarthBlocks;
import com.mechanical.capital.CapitalBlocks.AshlarBlock;
import com.mechanical.capital.CapitalBlocks.KindBlock;
import com.mechanical.capital.CapitalBlocks.Paving;
import com.mechanical.capital.CapitalBlocks.TimberFrameBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The Craft Streets, landmark 7 (docs/capital-plan.md, "Craft Streets: bygget"): Craft Street's ten workshops and the
 * guild hall, its two lanes, the furniture (castle_craft_* and the street set's) and its people at their posts. The
 * geometry is {@link CapitalCraftsShape}'s and {@link CapitalCraftsGrounds}' (plain numbers, drawn and checked outside the
 * game); this class gives their materials blocks and builds their pieces as the castle's parts.
 */
final class CapitalCrafts {
    /** The plan level of the plot. */
    static final int LEVEL = 6;

    private CapitalCrafts() {}

    /** Whether plan (x, z) is the Craft Streets' ground: the street, its rows and the guild hall, and the two lanes. */
    static boolean plot(int x, int z) {
        return CapitalCraftsGrounds.plot(x, z);
    }

    /** Whether no house may stand at plan (x, z): three blocks of open ground round the main body, one round the lanes. */
    static boolean skirt(int x, int z) {
        if (plot(x, z)) return false;
        return x >= CapitalCraftsGrounds.X0 - 3 && x <= CapitalCraftsGrounds.X1 + 3 && z >= CapitalCraftsGrounds.Z0 - 3 && z <= CapitalCraftsGrounds.Z1 + 3
                || x >= CapitalCraftsGrounds.SX0 - 1 && x <= CapitalCraftsGrounds.SX1 + 1 && z >= CapitalCraftsGrounds.NZ0 && z <= CapitalCraftsGrounds.SZ1;
    }

    static List<Piece> pieces() {
        List<Piece> ground = CapitalCraftsGrounds.pieces(), all = new ArrayList<>(ground.subList(0, 1)); // the paving first; then the houses; then what stands round them
        all.addAll(CapitalCraftsShape.pieces());
        all.addAll(ground.subList(1, ground.size()));
        return all;
    }

    /** Everything the quarter writes, by cell (heights over the plot's ground block): for the tests. */
    static java.util.Map<BlockPos, Integer> codes() {
        java.util.Map<BlockPos, Integer> codes = new java.util.HashMap<>();
        for (Piece piece : pieces()) new CapitalCraftsShape((x, y, z, code) -> codes.put(new BlockPos(x, y, z), code)).run(piece, 0);
        return codes;
    }

    /** Every piece of furniture set (heights over the ground block). */
    static List<Spot> spots() {
        List<Spot> spots = new ArrayList<>();
        for (Piece piece : pieces()) {
            CapitalCraftsShape shape = new CapitalCraftsShape((x, y, z, code) -> {});
            shape.run(piece, 0);
            spots.addAll(shape.spots);
        }
        return spots;
    }

    /** Someone at a post: who, the cell they stand in (y over the ground block), the way they look, what they are, and whether real furniture stands in for their own. */
    record Post(String who, int x, int y, int z, int facing, Enum<?> kind, boolean placed) {}

    /** Someone inside a workshop, at its local cell (lz 0 the front), looking a local way. */
    private static Post in(String who, String trade, int lx, int lz, int f, Enum<?> kind) {
        House hs = house(trade);
        int[] q = at(hs, lx, lz);
        return new Post(who, q[0], 1, q[1], face(hs, f), kind, true);
    }

    /** The quarter's people, standing still at their posts (no talk, no rounds yet): the masters at their work, a hand behind some counters, customers at the fronts, the street's own. */
    static final List<Post> POSTS = List.of(
            in("blacksmith", "blacksmith", 6, 5, W, WorkerJob.BLACKSMITH),
            in("smith's striker", "blacksmith", 4, 7, S, WorkerJob.BLACKSMITH),
            in("cooper", "cooper", 4, 4, W, WorkerJob.WOODCUTTER),
            in("cooper's lad", "cooper", 3, 6, W, WorkerJob.WOODCUTTER),
            in("weaver", "weaver", 3, 7, N, WorkerJob.TAILOR),
            in("spinner", "weaver", 5, 3, E, WorkerJob.TAILOR),
            in("chandler", "chandler", 5, 6, S, WorkerJob.CANDLEKEEPER),
            in("chandler's wife", "chandler", 4, 1, N, WorkerJob.SELLER),
            in("glassblower", "glassblower", 4, 7, S, WorkerJob.STONEMASON),
            in("glass seller", "glassblower", 5, 1, N, WorkerJob.SELLER),
            in("blacksmith's counter", "blacksmith", 6, 1, N, WorkerJob.SELLER),
            in("joiner", "joiner", 3, 7, S, WorkerJob.WOODCUTTER),
            in("turner", "joiner", 6, 5, E, WorkerJob.WOODCUTTER),
            in("dyer", "dyer", 4, 5, W, WorkerJob.LAUNDRESS),
            in("dyer's hand", "dyer", 4, 1, N, WorkerJob.SELLER),
            in("potter", "potter", 4, 4, W, WorkerJob.STONEMASON),
            in("potter's daughter", "potter", 5, 1, N, WorkerJob.SELLER),
            in("cobbler", "cobbler", 5, 5, W, WorkerJob.TAILOR),
            in("cobbler's apprentice", "cobbler", 4, 1, N, WorkerJob.SELLER),
            in("locksmith", "locksmith", 4, 7, S, WorkerJob.BLACKSMITH),
            in("locksmith's journeyman", "locksmith", 5, 1, N, WorkerJob.SELLER),
            customer("weaver", 4), customer("potter", 5), customer("cobbler", 4), customer("chandler", 5),
            new Post("carter", -352, 1, RZ1 - 1, W, WorkerJob.CARTER, false),
            new Post("water carrier", LX0 + 1, 1, RZ0, S, WorkerJob.WATERCARRIER, false),
            new Post("child", LX1 + 2, 1, RZ0 + 1, W, TownRole.URCHIN, false),
            new Post("sweeper", -320, 1, RZ1 + 1, W, WorkerJob.SWEEPER, false),
            new Post("spinner", CapitalCraftsGrounds.SX0 + 1, 1, CapitalCraftsGrounds.NZ0 + 11, W, WorkerJob.TAILOR, false),
            new Post("tanner", CapitalCraftsGrounds.SX1 - 1, 1, CapitalCraftsGrounds.Z1 + 3, E, WorkerJob.LAUNDRESS, false),
            new Post("guard", CapitalCraftsGrounds.HX1, 1, RZ0 - 1, E, GuardKind.GUARD, false));

    /** A customer at a shop's counter, out on the apron, looking in. */
    private static Post customer(String trade, int lx) {
        House hs = house(trade);
        int[] q = at(hs, lx, -1);
        return new Post("customer", q[0], 1, q[1], face(hs, S), TownRole.TRAVELLER, false);
    }

    static List<CapitalCastle.Part> parts() {
        List<CapitalCastle.Part> parts = new ArrayList<>();
        for (Piece piece : pieces())
            parts.add(new CapitalCastle.Part(piece.name(), piece.x0(), piece.z0(), piece.x1(), piece.z1(),
                    c -> new CapitalCraftsShape((x, y, z, code) -> c.w.set(x, y, z, state(code, c.w.at(x, y, z)))).run(piece, c.town - 24 + LEVEL)));
        int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Post s : POSTS) {
            box[0] = Math.min(box[0], s.x());
            box[1] = Math.min(box[1], s.z());
            box[2] = Math.max(box[2], s.x());
            box[3] = Math.max(box[3], s.z());
        }
        parts.add(new CapitalCastle.Part("crafts people", box[0], box[1], box[2], box[3], c -> { // last: each by what they keep
            for (Post s : POSTS)
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + LEVEL + s.y(), s.z(), FACING[s.facing()], s.kind() instanceof GuardKind k ? CapitalCastleFolk.guard(k)
                        : (l, p, yaw, seed) -> s.kind() instanceof TownRole r ? CapitalTownsperson.spawn(l, r, (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed())
                                : CapitalWorker.spawn(l, (WorkerJob) s.kind(), (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed()));
        }));
        return parts;
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final Direction.Axis[] AXES = {Direction.Axis.Y, Direction.Axis.X, Direction.Axis.Z};

    /** The block of one of the shape's codes at world {@code pos}. */
    static BlockState state(int code, BlockPos pos) {
        int a = code >> 8 & 15, b = code >> 12 & 15, cc = code >> 16 & 15;
        return switch (code & 255) {
            case AIR -> Blocks.AIR.defaultBlockState();
            case TIMBER -> TimberFrameBlock.of(a, b, cc & 3, cc >> 2, (code >> 20 & 1) == 1 ? Direction.Axis.Z : Direction.Axis.X);
            case BEAM -> CapitalBlocks.BEAM.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, AXES[a]);
            case CASE -> (cc == 1 ? CapitalBlocks.CASEMENT_LIT : CapitalBlocks.CASEMENT).get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a])
                    .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, b == 1 ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
            case TILE -> a == SLATE ? CapitalBlocks.SLATE.get().defaultBlockState() : tiles(a).full().get().defaultBlockState();
            case TSLAB -> slab(a == SLATE ? CapitalBlocks.SLATE_SLAB.get() : tiles(a).slab().get(), b == 1);
            case TSTAIR -> CapitalWall.stairs((a == SLATE ? CapitalBlocks.SLATE_STAIRS.get() : tiles(a).stairs().get()).defaultBlockState(), FACING[b], cc == 1);
            case PLANK -> (a == 1 ? Blocks.DARK_OAK_PLANKS : Blocks.SPRUCE_PLANKS).defaultBlockState();
            case WSTAIR -> CapitalWall.stairs((cc == 1 ? Blocks.DARK_OAK_STAIRS : Blocks.SPRUCE_STAIRS).defaultBlockState(), FACING[a], b == 1);
            case COPING -> CapitalBlocks.COPING.get().defaultBlockState();
            case CSTAIR -> CapitalWall.stairs(CapitalBlocks.COPING_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case CSLAB -> slab(CapitalBlocks.COPING_SLAB.get(), b == 1);
            case ASHLAR -> AshlarBlock.at((a == 1 ? CapitalBlocks.ASHLAR_MOSSY : CapitalBlocks.ASHLAR_WEATHERED).get().defaultBlockState(), pos);
            case CORBEL -> CapitalBlocks.CORBEL.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]);
            case BRICK -> Blocks.BRICKS.defaultBlockState();
            case BSTAIR -> CapitalWall.stairs(Blocks.BRICK_STAIRS.defaultBlockState(), FACING[a], b == 1);
            case POT -> CapitalBlocks.CHIMNEY_POT.get().defaultBlockState();
            case SHUTTER -> Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, FACING[a]);
            case DOOR -> Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, FACING[a])
                    .setValue(DoorBlock.HALF, b == 1 ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER).setValue(DoorBlock.HINGE, cc == 1 ? DoorHingeSide.RIGHT : DoorHingeSide.LEFT);
            case TROD -> EarthBlocks.TRODDEN_EARTH.get().defaultBlockState();
            case COARSE -> Blocks.COARSE_DIRT.defaultBlockState();
            case MUD -> Blocks.PACKED_MUD.defaultBlockState();
            case COBBLE, FLAG -> CapitalBlocks.paving((code & 255) == COBBLE ? Paving.COBBLE : Paving.FLAG,
                    CapitalGround.wear(pos.getX(), pos.getZ(), a == 2 ? 6 : a == 1 ? 3.5 : 1.5, a == 0 ? 0.3 : 0, a == 2 ? 0.9 : 0.5), pos);
            case SETT -> CapitalBlocks.SQUARE_PAVING.get().defaultBlockState().setValue(KindBlock.KIND, 1);
            case PALE -> CapitalBlocks.SQUARE_PAVING.get().defaultBlockState().setValue(KindBlock.KIND, 0);
            case FURN -> CapitalFurniture.of(F_SET[code >> 8 & 255], FACING[code >> 16 & 3], code >> 18 & 15);
            default -> throw new IllegalArgumentException("no such crafts material: " + code);
        };
    }

    private static CapitalBlocks.Tiles tiles(int colour) {
        return colour == UMBER ? CapitalBlocks.UMBER_TILES : CapitalBlocks.RED_TILES;
    }

    private static BlockState slab(Block slab, boolean top) {
        return slab.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }
}
