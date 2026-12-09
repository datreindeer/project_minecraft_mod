package com.mechanical.capital;

import static com.mechanical.capital.CapitalBarracksShape.*;
import static com.mechanical.capital.CapitalCraftsShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.capital.CapitalBlocks.ArrowLoopBlock;
import com.mechanical.capital.CapitalBlocks.LoopPart;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The city guard's barracks, landmark 21 (docs/capital-plan.md, "Barracks: bygget"): the walled compound with its corner
 * towers and gatehouse, the barrack block, the mess hall and kitchen, the armoury with the smith's corner and the store, the
 * headquarters with the captain's office, the stables, the drill yard with its mast, pells and archery range, and the guard
 * at their posts. The geometry is {@link CapitalBarracksShape}'s and {@link CapitalBarracksGrounds}' (plain numbers); this
 * class gives their materials blocks and builds their pieces as the castle's parts.
 */
final class CapitalBarracks {
    /** The plan level of the plot. */
    static final int LEVEL = 0;

    private CapitalBarracks() {}

    /** Whether plan (x, z) is the barracks' ground: the compound and the lane to its gate. */
    static boolean plot(int x, int z) {
        return CapitalBarracksGrounds.plot(x, z);
    }

    /** Whether no house may stand at plan (x, z): three blocks of open ground round the plot. */
    static boolean skirt(int x, int z) {
        if (plot(x, z)) return false;
        return x >= X0 - 3 && x <= X1 + 3 && z >= Z0 - 3 && z <= Z1 + 3 || x >= LANE_X0 - 3 && x < X0 && z >= LZ0 - 3 && z <= LZ1 + 3;
    }

    /** The paving first; then the wall, the towers, the gatehouse and the houses; then what stands in the yard. */
    static List<Piece> pieces() {
        List<Piece> all = new ArrayList<>(CapitalBarracksGrounds.pieces());
        all.addAll(CapitalBarracksShape.pieces());
        all.addAll(CapitalBarracksGrounds.outside());
        return all;
    }

    /** Everything the barracks write, by cell (heights over the ground block): for the tests. */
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

    /** Someone in one of the houses, at its local cell on floor y (1 the ground floor, 6 upstairs), looking a local way. */
    private static Post in(Bldg b, String who, int lx, int y, int lz, int f, Enum<?> kind, boolean placed) {
        int[] q = b.at(lx, lz);
        return new Post(who, q[0], y, q[1], b.face(f), kind, placed);
    }

    private static Post at(String who, int x, int y, int z, int f, Enum<?> kind) {
        return new Post(who, x, y, z, f, kind, false);
    }

    /** The guard at their posts: on watch at the gate, in the guard room and the gate room, drilling, sparring, at the butts, eating, off duty, at work; the sergeant and the captain. */
    static final List<Post> POSTS = posts();

    private static List<Post> posts() {
        List<Post> l = new ArrayList<>();
        // the gate
        l.add(at("halberdier on watch at the gate", GX0 - 2, 1, PZ0 - 1, W, GuardKind.HALBERDIER));
        l.add(at("halberdier on watch at the gate", GX0 - 2, 1, PZ1 + 1, W, GuardKind.HALBERDIER));
        l.add(at("guard in the gate passage", GX1 - 2, 1, PZ0 + 1, W, GuardKind.GUARD));
        l.add(at("crossbowman at the loop over the gate", GX0 + 1, 6, PZ1, W, GuardKind.CROSSBOWMAN));
        l.add(at("guard in the guard room", 45, 1, 496, S, GuardKind.GUARD));
        l.add(at("guard in the guard room", 45, 1, 498, N, GuardKind.SPEARMAN));
        l.add(at("gate warden at the stair foot", 48, 1, 488, W, GuardKind.GUARD));
        // the drill yard: the sergeant before his squad, three files of three
        l.add(at("sergeant drilling the squad", 92, 1, 483, E, GuardKind.SERGEANT));
        GuardKind[] squad = {GuardKind.SPEARMAN, GuardKind.GUARD, GuardKind.HALBERDIER};
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) l.add(at("guard in the drill squad", 95 + 2 * i, 1, 481 + 2 * j, W, squad[(i + j) % 3]));
        l.add(at("drill sergeant at the pells", 62, 1, 482, N, TownRole.DRILLSERGEANT));
        l.add(at("guard at a pell", 58, 1, 480, N, GuardKind.GUARD));
        l.add(at("spearman at a pell", 64, 1, 480, N, GuardKind.SPEARMAN));
        l.add(at("guard sparring", 66, 1, 487, E, GuardKind.GUARD));
        l.add(at("guard sparring", 68, 1, 487, W, GuardKind.SPEARMAN));
        l.add(at("crossbowman at the shooting line", 79, 1, 500, E, GuardKind.CROSSBOWMAN));
        l.add(at("crossbowman at the shooting line", 79, 1, 503, E, GuardKind.CROSSBOWMAN));
        // the mess hall and the kitchen
        l.add(in(MESS, "cook at the oven", 4, 1, 8, S, WorkerJob.COOK, true));
        l.add(in(MESS, "guard at the serving hatch", 9, 1, 2, W, GuardKind.GUARD, false));
        l.add(in(MESS, "soldier eating at the table's end", 10, 1, 3, E, TownRole.SOLDIER, true));
        l.add(in(MESS, "soldier eating at the table's end", 18, 1, 7, W, TownRole.SOLDIER, true));
        l.add(in(MESS, "soldier eating at the table's end", 27, 1, 7, W, TownRole.SOLDIER, true));
        l.add(in(MESS, "guard eating between the tables", 14, 1, 5, N, GuardKind.GUARD, false));
        l.add(in(MESS, "crossbowman eating between the tables", 23, 1, 5, S, GuardKind.CROSSBOWMAN, false));
        // the barrack block
        l.add(in(BARRACK, "guard by his bunk", 17, 1, 3, N, GuardKind.GUARD, false));
        l.add(in(BARRACK, "dicer at the table", 30, 1, 5, E, TownRole.DICER, true));
        l.add(in(BARRACK, "dicer at the table", 34, 1, 5, W, TownRole.DICER, true));
        l.add(in(BARRACK, "spearman warming at the fire", 26, 1, 8, S, GuardKind.SPEARMAN, false));
        l.add(in(BARRACK, "guard off watch upstairs", 7, 6, 2, S, GuardKind.GUARD, false));
        l.add(in(BARRACK, "soldier at the upstairs table", 16, 6, 4, E, TownRole.SOLDIER, true));
        // the armoury and the smith's corner
        l.add(in(ARMOURY, "smith at the anvil", 17, 1, 6, W, WorkerJob.BLACKSMITH, true));
        l.add(in(ARMOURY, "armourer at the grindstone", 9, 1, 5, W, MeleeKind.ARMOURER, true));
        l.add(in(ARMOURY, "guard choosing a halberd", 7, 1, 8, S, GuardKind.HALBERDIER, false));
        l.add(in(ARMOURY, "quartermaster at his desk", 7, 6, 4, S, MeleeKind.QUARTERMASTER, true));
        // the headquarters
        l.add(in(HQ, "captain at the map table", 10, 1, 4, S, GuardKind.CAPTAIN, false));
        l.add(in(HQ, "clerk at the desk", 3, 1, 6, E, TownRole.CLERK, true));
        l.add(in(HQ, "halberdier at the headquarters door", 2, 1, -1, N, GuardKind.HALBERDIER, false));
        // the stables
        l.add(in(STABLES, "stable hand in a stall", 2, 1, 3, S, WorkerJob.STABLEHAND, true));
        l.add(at("stable hand at the trough", 123, 1, 498, N, WorkerJob.STABLEHAND));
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
        parts.add(new CapitalCastle.Part("barracks people", box[0], box[1], box[2], box[3], c -> { // last: each by what they keep
            for (Post s : POSTS)
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + LEVEL + s.y(), s.z(), FACING[s.facing()], s.kind() instanceof GuardKind k ? CapitalCastleFolk.guard(k)
                        : (l, p, yaw, seed) -> s.kind() instanceof TownRole r ? CapitalTownsperson.spawn(l, r, (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed())
                                : s.kind() instanceof MeleeKind m ? CapitalFighter.spawn(l, m, (seed & 1) != 0, Math.floorMod(seed >> 1, MeleeKind.SKINS), MeleeKind.Act.OWN, List.of(p), List.of(yaw), s.placed())
                                        : CapitalWorker.spawn(l, (WorkerJob) s.kind(), (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed()));
        }));
        return parts;
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /** The block of one of the barracks' codes at world {@code pos}: their loops, merlons and turf, else the inns', the East Craft Market's and the Craft Streets' kit. */
    static BlockState state(int code, BlockPos pos) {
        int a = code >> 8 & 15, b = code >> 12 & 15;
        return switch (code & 255) {
            case LOOP -> CapitalBlocks.ARROW_LOOP.get().defaultBlockState().setValue(ArrowLoopBlock.FACING, FACING[a]).setValue(ArrowLoopBlock.PART, LoopPart.values()[b]);
            case MERLON -> CapitalWall.merlon(FACING[a]);
            case GRASS -> Blocks.GRASS_BLOCK.defaultBlockState();
            case GRAVEL -> Blocks.GRAVEL.defaultBlockState();
            default -> CapitalInns.state(code, pos);
        };
    }
}
