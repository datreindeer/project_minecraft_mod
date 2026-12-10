package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalNoblesShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.capital.CapitalBlocks.AshlarBlock;
import com.mechanical.capital.CapitalBlocks.KindBlock;
import com.mechanical.capital.CapitalBlocks.PlaneBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The noble quarter, landmark 24 (docs/capital-plan.md, "Noble quarter: bygget"): four town palaces of the old families,
 * Varne, Ashcombe, Morlaix and Sorel, round a quiet square with a fountain, the founder's statue and a lime avenue; each
 * with its gate under the arms, its cour d'honneur and kitchen wing, its stair hall, salon, dining hall, library, music room
 * or solar and bedchambers, and its walled garden; and the households at their posts: the lords and ladies, the young
 * ones, stewards, footmen, maids, cooks, gardeners, a musician, a house guard at each gate, and on the square the sedan
 * chair's bearers and a coachman. The geometry is {@link CapitalNoblesShape}'s and {@link CapitalNoblesGrounds}' (plain
 * numbers); this class gives their materials blocks and builds their pieces as the castle's parts.
 */
final class CapitalNobles {
    /** The plan level of the plot. */
    static final int LEVEL = 24;

    private CapitalNobles() {}

    /** Whether plan (x, z) is the quarter's ground. */
    static boolean plot(int x, int z) {
        return CapitalNoblesGrounds.plot(x, z);
    }

    /** Whether no house may stand at plan (x, z): three blocks of open ground round the plot. */
    static boolean skirt(int x, int z) {
        return !plot(x, z) && x >= X0 - 3 && x <= X1 + 3 && z >= Z0 - 3 && z <= Z1 + 3;
    }

    /** The ground first; then the mansions; then what stands on the square. */
    static List<Piece> pieces() {
        List<Piece> all = new ArrayList<>(CapitalNoblesGrounds.pieces());
        all.addAll(CapitalNoblesShape.pieces());
        all.addAll(CapitalNoblesGrounds.outside());
        return all;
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

    /** Someone at a post: who, the cell they stand in (y over the ground block), the way they look, what they are, 0 any sex 1 a man 2 a woman. */
    record Post(String who, int x, int y, int z, int facing, Enum<?> kind, int sex) {}

    /** Someone of a family's household at its local cell (u, y, v), looking a local way. */
    private static Post in(Family fam, String who, int u, int y, int v, int f, Enum<?> kind, int sex) {
        return new Post(fam.name() + " " + who, fam.x(u, v), y, fam.z(u, v), fam.f(f), kind, sex);
    }

    /** The households and the square's people. */
    static final List<Post> POSTS = posts();

    private static List<Post> posts() {
        List<Post> l = new ArrayList<>();
        for (Family fam : FAMILIES) {
            int c = fam.c(), w = fam.w(), lw = c - 4;
            boolean salonLow = !fam.wingLeft(), wl = fam.wingLeft();
            java.util.function.BiFunction<Boolean, Integer, Integer> side = (low, k) -> low ? 1 + k : w - 2 - k;
            int salIn = salonLow ? E : W, salOut = salonLow ? W : E, dinOut = salonLow ? E : W;
            // the gate, the court, the hall
            l.add(in(fam, "house guard at the gate", c - 4, 1, -1, N, CitizenRole.HOUSEGUARD, 1));
            l.add(in(fam, "footman under the portico", c - 1, 2, HV0 - 2, N, CourtKind.FOOTMAN, 1));
            l.add(in(fam, "footman under the portico", c + 1, 2, HV0 - 2, N, CourtKind.FOOTMAN, 1));
            l.add(in(fam, "steward in the stair hall", c + 1, F0 + 1, HV0 + 2, W, CourtKind.STEWARD, 1));
            // the lord in the salon by the fire, the lady upstairs among the music, a maid in each bedchamber
            l.add(in(fam, "lord in the salon", side.apply(salonLow, 5), F0 + 1, 17, salOut, CitizenRole.NOBLE, 1));
            l.add(in(fam, "lady in the " + (fam.arms() % 2 == 0 ? "music room" : "solar"), side.apply(!salonLow, 5), F1 + 1, 14, S, CitizenRole.NOBLE, 2));
            l.add(in(fam, "maid making the lord's bed", side.apply(salonLow, lw - 2), F1 + 1, 23, salIn, CourtKind.MAID, 2));
            l.add(in(fam, "maid in the lady's bedchamber", side.apply(!salonLow, lw - 2), F1 + 1, 23, dinOut == E ? W : E, CourtKind.MAID, 2));
            if (fam.arms() % 2 == 0) l.add(in(fam, "musician at the music stand", side.apply(!salonLow, 4), F1 + 1, 16, S, TownRole.BARD, 0));
            else l.add(in(fam, "maid at the dining table", side.apply(!salonLow, lw / 2 + 2), F0 + 1, 18, salonLow ? W : E, CourtKind.MAID, 2));
            // the kitchen wing: the cook at the work table, a scullery maid at the oven, a servant off duty upstairs
            int k3 = wl ? 3 : w - 4, k2 = wl ? 2 : w - 3, fout = wl ? W : E;
            l.add(in(fam, "cook at the work table", k3, 1, 6, fout, WorkerJob.COOK, 0));
            l.add(in(fam, "kitchen maid at the oven", k2, 1, 9, fout, CourtKind.MAID, 2));
            l.add(in(fam, "footman off duty upstairs", k2, 7, 7, fout, CourtKind.FOOTMAN, 1));
            // the garden: a gardener, the young ones by the fountain, their attendant
            l.add(in(fam, "gardener among the knots", c + 3, 1, 31, W, WorkerJob.GARDENER, 0));
            boolean young = fam.arms() % 2 == 0;
            l.add(in(fam, young ? "young lord by the fountain" : "child by the fountain", c - 3, 1, 30, E, young ? CitizenRole.YOUNGNOBLE : CitizenRole.NOBLECHILD, 0));
            if (!young) l.add(in(fam, "governess watching the child", c - 3, 1, 27, S, CitizenRole.ATTENDANT, 2));
            else l.add(in(fam, "page in the court", wl ? w - 3 : 2, 1, 7, wl ? W : E, CourtKind.PAGE, 1));
        }
        // the square: a couple taking the air, the sedan chair's bearers, the hired coachman
        l.add(new Post("a lord taking the air", -507, 1, -255, S, CitizenRole.NOBLE, 1));
        l.add(new Post("a lady taking the air", -506, 1, -255, S, CitizenRole.NOBLE, 2));
        l.add(new Post("a sedan bearer resting", -494, 1, -248, S, CitizenRole.PORTER, 1));
        l.add(new Post("a sedan bearer resting", -496, 1, -246, E, CitizenRole.PORTER, 1));
        l.add(new Post("the hired coachman", -487, 1, -257, W, WorkerJob.CARTER, 1));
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
        parts.add(new CapitalCastle.Part("nobles people", box[0], box[1], box[2], box[3], c -> { // last: each by what they keep
            for (Post s : POSTS)
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + LEVEL + s.y(), s.z(), FACING[s.facing()], s.kind() instanceof CourtKind k ? CapitalCastleFolk.court(k)
                        : (l, p, yaw, seed) -> {
                            boolean female = s.sex() == 0 ? (seed & 1) != 0 : s.sex() == 2;
                            return s.kind() instanceof CitizenRole r ? CapitalCitizen.spawn(l, r, female, seed >> 1, List.of(p), List.of(yaw))
                                    : s.kind() instanceof TownRole r ? CapitalTownsperson.spawn(l, r, female, seed >> 1, List.of(p), List.of(yaw))
                                    : CapitalWorker.spawn(l, (WorkerJob) s.kind(), female, seed >> 1, List.of(p), List.of(yaw));
                        });
        }));
        return parts;
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    /** The flowers of {@link CapitalNoblesShape#FLOWER}'s kinds. */
    private static final Block[] FLOWERS = {Blocks.RED_TULIP, Blocks.WHITE_TULIP, Blocks.DANDELION, Blocks.ALLIUM, Blocks.LILY_OF_THE_VALLEY, Blocks.POPPY, Blocks.OXEYE_DAISY};

    /** The block of one of the quarter's codes at world {@code pos}: its own materials, else the stables' and the kit's before them. */
    static BlockState state(int code, BlockPos pos) {
        int a = code >> 8 & 15, b = code >> 12 & 15;
        BlockState s = switch (code & 255) {
            case NASH -> CapitalBlocks.NOBLE_ASHLAR.get().defaultBlockState();
            case NDR -> CapitalBlocks.NOBLE_DRESSED.get().defaultBlockState();
            case NDSLAB -> slab(CapitalBlocks.NOBLE_DRESSED_SLAB.get(), a == 1);
            case NDSTAIR -> CapitalWall.stairs(CapitalBlocks.NOBLE_DRESSED_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case LBRICK -> CapitalBlocks.LIBRARY_BRICK.get().defaultBlockState();
            case LSLATE -> CapitalBlocks.LIBRARY_SLATE.get().defaultBlockState();
            case LSSLAB -> slab(CapitalBlocks.LIBRARY_SLATE_SLAB.get(), a == 1);
            case LSSTAIR -> CapitalWall.stairs(CapitalBlocks.LIBRARY_SLATE_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case CSLATE -> CapitalBlocks.CATHEDRAL_SLATE.get().defaultBlockState();
            case CSSLAB -> slab(CapitalBlocks.CATHEDRAL_SLATE_SLAB.get(), a == 1);
            case CSSTAIR -> CapitalWall.stairs(CapitalBlocks.CATHEDRAL_SLATE_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case LEAD -> CapitalBlocks.LIBRARY_LEADED.get().defaultBlockState().setValue(PlaneBlock.AXIS, a == 0 ? Direction.Axis.X : Direction.Axis.Z).setValue(PlaneBlock.PART, b);
            case NFINIAL -> CapitalBlocks.LIBRARY_FINIAL.get().defaultBlockState();
            case PARQ -> CapitalBlocks.LIBRARY_PARQUET.get().defaultBlockState();
            case PANEL -> CapitalBlocks.LIBRARY_PANEL.get().defaultBlockState();
            case MARBLE -> CapitalBlocks.BANK_MARBLE.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case WATER -> Blocks.WATER.defaultBlockState();
            case LGRAVEL -> CapitalBlocks.LIBRARY_GRAVEL.get().defaultBlockState();
            case FLOWER -> FLOWERS[a].defaultBlockState();
            case SQRED -> CapitalBlocks.SQUARE_PAVING.get().defaultBlockState().setValue(KindBlock.KIND, 2);
            case COLUMN -> CapitalBlocks.LIBRARY_COLUMN.get().defaultBlockState().setValue(KindBlock.KIND, a);
            default -> null;
        };
        if (s == null) return CapitalStables.state(code, pos);
        return s.getBlock() instanceof AshlarBlock ? AshlarBlock.at(s, pos) : s;
    }

    private static BlockState slab(Block slab, boolean top) {
        return slab.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }
}
