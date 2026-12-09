package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalEastMarketShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Trees;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The East Craft Market, landmark 19 (docs/capital-plan.md, "East Craft Market: bygget"): the market roof with its
 * stalls, the rope walk, the ropemaker's, turner's and furrier's shops, the weighhouse, the booths, wagon yard and well
 * place round them, and its people at their posts. The geometry is {@link CapitalEastMarketShape}'s and
 * {@link CapitalEastMarketGrounds}' (plain numbers, drawn and checked outside the game); this class gives their materials
 * blocks and builds their pieces as the castle's parts.
 */
final class CapitalEastMarket {
    /** The plan level of the plot. */
    static final int LEVEL = 6;

    private CapitalEastMarket() {}

    /** Whether plan (x, z) is the market's ground: the square and the two shops' yards south of it. */
    static boolean plot(int x, int z) {
        return CapitalEastMarketGrounds.plot(x, z);
    }

    /** Whether no house may stand at plan (x, z): three blocks of open ground round the shops' yards (the square's own rim is the plan's streets). */
    static boolean skirt(int x, int z) {
        if (plot(x, z)) return false;
        for (int[] y : CapitalEastMarketGrounds.YARDS) if (x >= y[0] - 3 && x <= y[2] + 3 && z >= y[1] - 3 && z <= y[3] + 3) return true;
        return false;
    }

    static List<Piece> pieces() {
        List<Piece> ground = CapitalEastMarketGrounds.pieces(), all = new ArrayList<>(ground.subList(0, 1)); // the paving first; then the buildings; then what stands round them
        all.addAll(CapitalEastMarketShape.pieces());
        all.addAll(ground.subList(1, ground.size()));
        return all;
    }

    /** Everything the market writes, by cell (heights over the plot's ground block): for the tests. */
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

    /** Someone inside one of the market's houses, at its local cell (lz 0 the front), looking a local way. */
    private static Post in(String who, House h, int[] where, int lx, int lz, int f, Enum<?> kind) {
        int[] q = at(h, where, lx, lz);
        return new Post(who, q[0], 1, q[1], face(h, where, f), kind, true);
    }

    private static Post out(String who, int x, int z, int f, Enum<?> kind) {
        return new Post(who, x, 1, z, f, kind, false);
    }

    /** The market's people, standing still at their posts: the stallholders under the roof, the masters in their shops, the weighmaster and his clerk, sellers and customers at the booths, the yard's carters, the dockers, the place's own. */
    static final List<Post> POSTS = posts();

    private static List<Post> posts() {
        List<Post> l = new ArrayList<>();
        for (int b = 0; b < 8; b++) {
            int x0 = HX0 + b * BAY + 2;
            l.add(new Post("stallholder", x0 + 1, 1, HZN + 3, S, WorkerJob.SELLER, true));
            if (b % 3 != 1) l.add(new Post("stallholder", x0 + 1 + b % 2, 1, HZS - 3, N, WorkerJob.SELLER, true));
        }
        l.add(new Post("table seller", HX0 + BAY + 3, 1, HZC - 1, S, WorkerJob.SELLER, true));
        l.add(new Post("table seller", HX0 + 4 * BAY + 3, 1, HZC + 1, N, WorkerJob.SELLER, true));
        l.add(out("customer", HX0 + 3, HZN + 5, N, TownRole.TRAVELLER));
        l.add(out("customer", HX0 + 3 * BAY + 3, HZS - 5, S, TownRole.TRAVELLER));
        l.add(out("customer", HX0 + 6 * BAY + 3, HZN + 5, N, TownRole.TRAVELLER));
        l.add(out("customer", HX0 + 5 * BAY + 2, HZS - 5, S, TownRole.TRAVELLER));
        l.add(in("ropemaker's wife", ROPEMAKER, ROPE_AT, 4, 1, N, WorkerJob.SELLER));
        l.add(out("ropemaker", 350, WALK_Z - 1, W, WorkerJob.WOODCUTTER));
        l.add(out("rope hand", WALK_X0 + 1, WALK_Z + 1, W, WorkerJob.WOODCUTTER));
        l.add(in("turner", TURNER, TURNER_AT, 5, 5, N, WorkerJob.WOODCUTTER));
        l.add(in("cooper", TURNER, TURNER_AT, 3, 6, N, WorkerJob.WOODCUTTER));
        l.add(in("turner's girl", TURNER, TURNER_AT, 5, 1, N, WorkerJob.SELLER));
        l.add(in("furrier", FURRIER, FURRIER_AT, 3, 7, E, WorkerJob.TAILOR));
        l.add(in("furrier's wife", FURRIER, FURRIER_AT, 4, 1, N, WorkerJob.SELLER));
        l.add(in("weighmaster", WEIGHHOUSE, WEIGH_AT, 4, 1, N, TownRole.MONEYCOUNTER));
        l.add(in("toll clerk", WEIGHHOUSE, WEIGH_AT, 6, 8, N, TownRole.CLERK));
        List<int[]> booths = CapitalEastMarketGrounds.boothList();
        for (int n = 0; n < booths.size(); n += 3) { // a seller behind every third booth, a customer before every sixth
            int[] b = booths.get(n);
            int back = b[2] == N ? 1 : -1;
            l.add(new Post("seller", b[0] + 1, 1, b[1] + back, b[2], WorkerJob.SELLER, true));
            if (n % 6 == 0) l.add(out("customer", b[0] + 2, b[1] - back, b[2] ^ 2, TownRole.TRAVELLER));
        }
        l.add(out("carter", 371, -62, E, WorkerJob.CARTER));
        l.add(out("carter", 374, -66, E, WorkerJob.CARTER));
        l.add(out("carter", 359, -79, W, WorkerJob.CARTER));
        l.add(out("docker", 382, -38, E, WorkerJob.DOCKER));
        l.add(out("docker", 381, -34, E, WorkerJob.DOCKER));
        l.add(out("water carrier", CapitalEastMarketGrounds.WELL_X + 2, CapitalEastMarketGrounds.WELL_Z, W, WorkerJob.WATERCARRIER));
        l.add(out("sweeper", 322, -43, E, WorkerJob.SWEEPER));
        l.add(out("child", 291, -50, N, TownRole.URCHIN));
        l.add(out("guard", 338, -64, N, GuardKind.GUARD));
        l.add(out("sergeant", 365, -42, W, GuardKind.SERGEANT));
        l.add(out("traveller", 336, -75, W, TownRole.TRAVELLER));
        return List.copyOf(l);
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
        parts.add(new CapitalCastle.Part("eastmarket people", box[0], box[1], box[2], box[3], c -> { // last: each by what they keep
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

    /** The block of one of the market's codes at world {@code pos}: its own materials, else the Craft Streets' kit. */
    static BlockState state(int code, BlockPos pos) {
        int a = code >> 8 & 15, b = code >> 12 & 15, cc = code >> 16 & 15;
        return switch (code & 255) {
            case SHINGLE -> CapitalBlocks.EASTMARKET_SHINGLE.get().defaultBlockState();
            case SHSLAB -> CapitalBlocks.EASTMARKET_SHINGLE_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, a == 1 ? SlabType.TOP : SlabType.BOTTOM);
            case SHSTAIR -> CapitalWall.stairs(CapitalBlocks.EASTMARKET_SHINGLE_STAIRS.get().defaultBlockState(), FACING[a], false);
            case VERGE -> CapitalBlocks.EASTMARKET_VERGE.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]);
            case LOUVRE -> CapitalBlocks.MARKET_LOUVRE.get().defaultBlockState();
            case FINIAL -> CapitalBlocks.MARKET_FINIAL.get().defaultBlockState();
            case LOG -> {
                Trees.Wood wood = Trees.WOODS.get(WOODS[b]);
                yield (cc == 1 ? wood.wood() : wood.log()).get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, AXES[a]);
            }
            case LEAF -> Trees.WOODS.get(WOODS[a]).leaves().get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            default -> CapitalCrafts.state(code, pos);
        };
    }
}
