package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalStablesShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.capital.CapitalBarracksShape.Bldg;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The city stables, landmark 23 (docs/capital-plan.md, "Stables: bygget"): the gate tower with its carriage arch and
 * clock cupola, the stable range with its stalls, loose boxes, grooms' quarters and hayloft, the coach range with the coach
 * house, the tack room and the farrier's forge, the cobbled court, the yards on the street with the hitching rails and the
 * shoeing shed, the paddock with its lunging ring and the horse market; and the stablemaster, grooms, farriers, the
 * saddler, coachmen, the dealer and his buyers at their posts. The geometry is {@link CapitalStablesShape}'s and
 * {@link CapitalStablesGrounds}' (plain numbers); this class gives their materials blocks and builds their pieces as the
 * castle's parts. No living horses: the Capital places none anywhere yet.
 */
final class CapitalStables {
    /** The plan level of the plot. */
    static final int LEVEL = 6;

    private CapitalStables() {}

    /** Whether plan (x, z) is the stables' ground. */
    static boolean plot(int x, int z) {
        return CapitalStablesGrounds.plot(x, z);
    }

    /** Whether no house may stand at plan (x, z): three blocks of open ground round the plot. */
    static boolean skirt(int x, int z) {
        return !plot(x, z) && x >= X0 - 3 && x <= X1 + 3 && z >= Z0 - 3 && z <= Z1 + 3;
    }

    /** The ground first; then the ranges and the tower; then what stands in the court, the yards and the paddock. */
    static List<Piece> pieces() {
        List<Piece> all = new ArrayList<>(CapitalStablesGrounds.pieces());
        all.addAll(CapitalStablesShape.pieces());
        all.addAll(CapitalStablesGrounds.outside());
        return all;
    }

    /** Everything the stables write, by cell (heights over the ground block): for the tests. */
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

    /** Someone at a post: who, the cell they stand in (y over the ground block), the way they look, what they are, whether real furniture stands in for their own. */
    record Post(String who, int x, int y, int z, int facing, Enum<?> kind, boolean placed) {}

    private static Post at(String who, int x, int y, int z, int f, Enum<?> kind) {
        return new Post(who, x, y, z, f, kind, false);
    }

    /** Someone in one of the ranges, at its local cell on floor y (1 the ground floor, 6 upstairs), looking a local way. */
    private static Post in(Bldg b, String who, int lx, int y, int lz, int f, Enum<?> kind, boolean placed) {
        int[] q = b.at(lx, lz);
        return new Post(who, q[0], y, q[1], b.face(f), kind, placed);
    }

    /** The stables' people: the stablemaster, the grooms at their work, the farriers, the saddler, the coachmen, the guard at the arch, the dealer and his buyers. */
    static final List<Post> POSTS = posts();

    private static List<Post> posts() {
        List<Post> l = new ArrayList<>();
        // the gate tower
        l.add(at("halberdier at the street arch", X1, 1, PZ0 - 2, E, GuardKind.HALBERDIER));
        l.add(at("halberdier at the street arch", X1, 1, PZ1 + 2, E, GuardKind.HALBERDIER));
        l.add(at("the stablemaster at the inner arch", -501, 1, 165, W, TownRole.STABLEMASTER));
        l.add(new Post("saddler at his bench", -495, 1, 168, S, WorkerJob.TAILOR, true));
        // the stable range
        l.add(in(NORTH, "groom mucking out a stall", 13, 1, 6, S, WorkerJob.STABLEHAND, false));
        l.add(in(NORTH, "groom forking straw in a stall", 21, 1, 5, N, WorkerJob.STABLEHAND, false));
        l.add(in(NORTH, "groom with the barrow in the aisle", 26, 1, 2, E, WorkerJob.STABLEHAND, false));
        l.add(in(NORTH, "groom at the corn bins", 3, 1, 4, W, WorkerJob.STABLEHAND, false));
        l.add(in(NORTH, "groom brushing in a loose box", 33, 1, 6, W, WorkerJob.STABLEHAND, false));
        l.add(in(NORTH, "groom in the hayloft", LOFT + 1, 6, 2, N, WorkerJob.STABLEHAND, false));
        l.add(in(NORTH, "groom off duty upstairs", 7, 6, 3, W, WorkerJob.STABLEHAND, false));
        // the coach range
        l.add(in(SOUTH, "farrier at the anvil", 25, 1, 3, W, WorkerJob.BLACKSMITH, true));
        l.add(in(SOUTH, "coachman among the coaches", 4, 1, 2, W, WorkerJob.CARTER, false));
        l.add(in(SOUTH, "groom soaping a saddle", 16, 1, 3, W, WorkerJob.STABLEHAND, false));
        // the court
        l.add(at("groom brushing in the court", -515, 1, 168, W, WorkerJob.STABLEHAND));
        l.add(at("groom with the curry comb", -509, 1, 169, E, WorkerJob.STABLEHAND));
        l.add(at("groom unloading the hay cart", -521, 1, 162, W, WorkerJob.STABLEHAND));
        l.add(at("groom at the pump", -527, 1, 163, N, WorkerJob.STABLEHAND));
        l.add(at("coachman at the coach house", -524, 1, 170, S, WorkerJob.CARTER));
        // the yards on the street
        l.add(at("farrier at the shoeing stocks", -493, 1, 174, W, WorkerJob.BLACKSMITH));
        l.add(at("groom waiting with a horse", -496, 1, 177, N, WorkerJob.STABLEHAND));
        l.add(at("groom at the street trough", -488, 1, 156, E, WorkerJob.STABLEHAND));
        // the paddock and the market
        l.add(at("groom lunging in the ring", -528, 1, 188, W, WorkerJob.STABLEHAND));
        l.add(at("the horse dealer at his stand", -503, 1, 183, S, TownRole.DEALER));
        l.add(at("a buyer looking over the saddles", -504, 1, 186, N, TownRole.TRAVELLER));
        l.add(at("a rich buyer", -500, 1, 187, N, TownRole.BANKER));
        l.add(at("a farmer at the pen", -510, 1, 185, S, WorkerJob.FARMER));
        l.add(at("groom in the market pen", -494, 1, 189, N, WorkerJob.STABLEHAND));
        l.add(at("coachman at the hitching rail", -489, 1, 188, E, WorkerJob.CARTER));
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
        parts.add(new CapitalCastle.Part("stables people", box[0], box[1], box[2], box[3], c -> { // last: each by what they keep
            for (Post s : POSTS)
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + LEVEL + s.y(), s.z(), FACING[s.facing()], s.kind() instanceof GuardKind k ? CapitalCastleFolk.guard(k)
                        : (l, p, yaw, seed) -> s.kind() instanceof TownRole r ? CapitalTownsperson.spawn(l, r, (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed())
                                : CapitalWorker.spawn(l, (WorkerJob) s.kind(), (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed()));
        }));
        return parts;
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /** The block of one of the stables' codes at world {@code pos}: the gaol's, the barracks', the inns', the East Craft Market's and the Craft Streets' kit. */
    static BlockState state(int code, BlockPos pos) {
        return CapitalPrison.state(code, pos);
    }
}
