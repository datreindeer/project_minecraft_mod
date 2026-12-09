package com.mechanical.capital;

import static com.mechanical.capital.CapitalSquareShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Trees;
import com.mechanical.capital.CapitalBlocks.AshlarBlock;
import com.mechanical.capital.CapitalBlocks.KindBlock;
import com.mechanical.capital.CapitalBlocks.Paving;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The Great Square, landmark 5 where the gate roads meet (docs/capital-plan.md, "Great Square: bygget"): its paving, the
 * fountain, the market arcades and booths, the herald's dais, the well, trees, lamps and its people at their posts. Its
 * geometry is {@link CapitalSquareShape}'s and {@link CapitalSquareGrounds}'s (plain numbers, drawn and checked outside
 * the game); this class gives their materials blocks, builds their pieces as the castle's parts, and knows the square's
 * ground, where the street's own stalls and carts are not set out.
 */
final class CapitalSquare {
    /** The plan level of the square. */
    static final int LEVEL = 6;
    private static final CapitalPlan PLAN = CapitalPlan.PLAN;
    private static final int SQUARE = PLAN.kinds.indexOf("square"), STREET = PLAN.kinds.indexOf("street"), MAIN = PLAN.kinds.indexOf("main_street");
    /** The plan, as the geometry asks for it. */
    static final CapitalSquareGrounds.Land LAND = (x, z) -> {
        if (x < X0 || x > X1 || z < Z0 || z > Z1) return 0;
        int k = PLAN.kind(x, z);
        if (k == SQUARE && CapitalWays.WAYS.at(x, z) != null) return 2; // the castle road's ramp comes down onto the square's north end
        return k == SQUARE ? 1 : k == STREET || k == MAIN ? 2 : 0;
    };

    static {
        CapitalSquareShape.land = LAND;
    }

    private CapitalSquare() {}

    /** Whether plan (x, z) is any of the square's ground, the ramp's foot included: no street stalls or carts are set out there. */
    static boolean ground(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1 && PLAN.kind(x, z) == SQUARE;
    }

    /** Whether plan (x, z) is the Great Square. */
    static boolean plot(int x, int z) {
        return LAND.kind(x, z) == 1;
    }

    static List<Piece> pieces() {
        List<Piece> ground = CapitalSquareGrounds.pieces(LAND), all = new ArrayList<>(ground.subList(0, 1)); // the paving first; then what is built; the booths and the trees over them
        all.addAll(CapitalSquareShape.pieces());
        all.addAll(ground.subList(1, ground.size()));
        return all;
    }

    /** Everything the square writes, by cell (heights over its paving block): for the tests. */
    static java.util.Map<BlockPos, Integer> codes() {
        java.util.Map<BlockPos, Integer> codes = new java.util.HashMap<>();
        for (Piece piece : pieces()) new CapitalSquareShape((x, y, z, code) -> codes.put(new BlockPos(x, y, z), code)).run(piece, 0);
        return codes;
    }

    /** Every piece of furniture set (heights over the paving block). */
    static List<Spot> spots() {
        List<Spot> spots = new ArrayList<>();
        for (Piece piece : pieces()) {
            CapitalSquareShape shape = new CapitalSquareShape((x, y, z, code) -> {});
            shape.run(piece, 0);
            spots.addAll(shape.spots);
        }
        return spots;
    }

    /** Someone at a post: who, the cell they stand in (y over the paving block), the way they look, what they are, and whether real furniture stands in for their own. */
    record Post(String who, int x, int y, int z, int facing, Enum<?> kind, boolean placed) {}

    /** The square's people, standing still at their posts (no talk, no rounds yet): the sellers behind their booths, the crier on the dais, guards where the castle road comes in. */
    static final List<Post> POSTS;

    static {
        List<Post> p = new ArrayList<>();
        List<int[]> booths = CapitalSquareGrounds.booths(LAND);
        for (int n = 0; n < booths.size(); n += 5) { // behind every fifth table, looking out over it
            int[] b = booths.get(n);
            p.add(new Post(n % 4 == 1 ? "baker" : "seller", b[0] + 1, 1, b[1] + (b[2] == N ? 1 : -1), b[2], n % 4 == 1 ? WorkerJob.BAKER : WorkerJob.SELLER, true));
        }
        int[] pv = CapitalSquareGrounds.PAVILION;
        int pz = (pv[1] + pv[3]) / 2;
        p.add(new Post("seller", pv[0] + 4, 1, pz + 1, N, WorkerJob.SELLER, true)); // behind the pavilion's long table
        p.add(new Post("seller", pv[0] + 8, 1, pz + 1, N, WorkerJob.SELLER, true));
        p.add(new Post("crier", DAIS[0] + 1, 2, DAIS[1], E, WorkerJob.CRIER, true)); // on the dais, behind his stand
        p.add(new Post("water carrier", WELL[0] - 1, 1, WELL[1], E, WorkerJob.WATERCARRIER, false)); // at the well, her yoke beside her
        p.add(new Post("sweeper", 0, 1, 125, W, WorkerJob.SWEEPER, false)); // on the east road
        p.add(new Post("lamplighter", CX + 20, 3, CZ + 2, E, WorkerJob.LAMPLIGHTER, false)); // at a lamp by the terrace's east way
        p.add(new Post("carter", pv[0] - 4, 1, pz, E, WorkerJob.CARTER, false)); // by his hand cart at the pavilion's end
        p.add(new Post("halberdier", -92, 1, 93, S, GuardKind.HALBERDIER, false)); // either side of the castle road's ramp, at its foot
        p.add(new Post("halberdier", -69, 1, 93, S, GuardKind.HALBERDIER, false));
        p.add(new Post("sergeant", DAIS[0] + 5, 1, DAIS[1] + 2, E, GuardKind.SERGEANT, false)); // by the dais
        p.add(new Post("guard", CX - 19, 3, CZ + 2, W, GuardKind.GUARD, false)); // on the terrace by its west way
        p.add(new Post("guard", 11, 1, 118, E, GuardKind.GUARD, false)); // where the east road comes in
        p.add(new Post("guard", PILLORY[0] + 2, 1, PILLORY[1], E, GuardKind.GUARD, false)); // by the pillory
        p.add(new Post("traveller", CX, 3, CZ + 18, N, TownRole.TRAVELLER, false)); // on the terrace, looking up at the fountain
        p.add(new Post("traveller", DAIS[0], 1, DAIS[1] - 7, S, TownRole.TRAVELLER, false)); // reading the proclamation stone
        p.add(new Post("bard", CX + 7, 3, CZ - 14, S, TownRole.BARD, false)); // on the terrace by the fountain
        p.add(new Post("urchin", -28, 1, 133, E, TownRole.URCHIN, false)); // eyeing the market
        p.add(new Post("beggar", -68, 1, 87, S, TownRole.BEGGAR, false)); // at the north arcade's end
        POSTS = List.copyOf(p);
    }

    static List<CapitalCastle.Part> parts() {
        List<CapitalCastle.Part> parts = new ArrayList<>();
        for (Piece piece : pieces())
            parts.add(new CapitalCastle.Part(piece.name(), piece.x0(), piece.z0(), piece.x1(), piece.z1(),
                    c -> new CapitalSquareShape((x, y, z, code) -> c.w.set(x, y, z, state(code, c.w.at(x, y, z)))).run(piece, c.town - 24 + LEVEL)));
        int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Post s : POSTS) {
            box[0] = Math.min(box[0], s.x());
            box[1] = Math.min(box[1], s.z());
            box[2] = Math.max(box[2], s.x());
            box[3] = Math.max(box[3], s.z());
        }
        parts.add(new CapitalCastle.Part("square people", box[0], box[1], box[2], box[3], c -> { // last: each by what they keep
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

    /**
     * The block of one of the shape's codes (material, a, b, c: see {@link CapitalSquareShape}) at world {@code pos}: the
     * city's paving and the ashlar show their part of one big picture by where they lie, and the paving wears as the
     * city's does ({@link CapitalGround#wear}): mossy at a quiet edge, worn where everyone walks.
     */
    static BlockState state(int code, BlockPos pos) {
        int a = code >> 8 & 15, b = code >> 12 & 15, cc = code >> 16 & 15;
        return switch (code & 255) {
            case AIR -> Blocks.AIR.defaultBlockState();
            case FLAG, COBBLE, FAN -> CapitalBlocks.paving(PAVINGS[(code & 255) - FLAG], CapitalGround.wear(pos.getX(), pos.getZ(), a == 2 ? 6 : a == 1 ? 3.5 : 1.5, a == 0 ? 0.3 : 0, a == 2 ? 0.9 : 0.5), pos);
            case PALE, DARK, RED -> CapitalBlocks.SQUARE_PAVING.get().defaultBlockState().setValue(KindBlock.KIND, (code & 255) - PALE);
            case ASHLAR -> AshlarBlock.at(CapitalBlocks.SQUARE_ASHLAR.get().defaultBlockState(), pos);
            case DRESSED -> CapitalBlocks.SQUARE_DRESSED.get().defaultBlockState();
            case SLAB -> CapitalBlocks.SQUARE_DRESSED_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, b == 1 ? SlabType.TOP : SlabType.BOTTOM);
            case COLUMN -> CapitalBlocks.SQUARE_COLUMN.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case ARCH -> CapitalBlocks.SQUARE_ARCH.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]).setValue(CapitalBlocks.RoundArchBlock.KIND, b);
            case SLATE_SLAB -> CapitalBlocks.LIBRARY_SLATE_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, b == 1 ? SlabType.TOP : SlabType.BOTTOM);
            case BEAM -> CapitalBlocks.LIBRARY_BEAM.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, AXES[a]);
            case COARSE -> Blocks.COARSE_DIRT.defaultBlockState();
            case SLATE -> CapitalBlocks.LIBRARY_SLATE.get().defaultBlockState();
            case STAIRS -> CapitalBlocks.LIBRARY_SLATE_STAIRS.get().defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, FACING[a]);
            case LOG -> {
                Trees.Wood wood = Trees.WOODS.get(WOODS[b]);
                yield (cc == 1 ? wood.wood() : wood.log()).get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, AXES[a]);
            }
            case LEAF -> Trees.WOODS.get(WOODS[a]).leaves().get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            case FURN -> CapitalFurniture.of(F_SET[code >> 8 & 255], FACING[code >> 16 & 3], code >> 18 & 15);
            default -> throw new IllegalArgumentException("no such square material: " + code);
        };
    }
}
