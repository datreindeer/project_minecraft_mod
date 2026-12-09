package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalPrisonShape.*;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The city gaol, landmark 22 (docs/capital-plan.md, "Prison: bygget"): the walled square with its watch towers, the
 * gatehouse on the street with the gaoler's lodge, the guard room, the clerk's room and the warden's office, the keep with
 * its barred cells, the debtors' rooms and the dungeon with the oubliette, the courts and the exercise yard, and the
 * gaolers, guards and prisoners at their posts. The geometry is {@link CapitalPrisonShape}'s and
 * {@link CapitalPrisonGrounds}' (plain numbers); this class gives their materials blocks and builds their pieces as the
 * castle's parts.
 */
final class CapitalPrison {
    /** The plan level of the plot. */
    static final int LEVEL = 0;

    private CapitalPrison() {}

    /** Whether plan (x, z) is the gaol's ground. */
    static boolean plot(int x, int z) {
        return CapitalPrisonGrounds.plot(x, z);
    }

    /** Whether no house may stand at plan (x, z): three blocks of open ground round the plot. */
    static boolean skirt(int x, int z) {
        return !plot(x, z) && x >= X0 - 3 && x <= X1 + 3 && z >= Z0 - 3 && z <= Z1 + 3;
    }

    /** The ground first; then the curtain, the towers, the gatehouse and the keep; then what stands in the courts and the yard. */
    static List<Piece> pieces() {
        List<Piece> all = new ArrayList<>(CapitalPrisonGrounds.pieces());
        all.addAll(CapitalPrisonShape.pieces());
        all.addAll(CapitalPrisonGrounds.outside());
        return all;
    }

    /** Everything the gaol writes, by cell (heights over the ground block): for the tests. */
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

    private static Post kept(String who, int x, int y, int z, int f, Enum<?> kind) {
        return new Post(who, x, y, z, f, kind, true);
    }

    /** The gaol's people: the watch at the gate, the gaoler and the turnkeys, the guards, the clerk and the warden, the prisoners in their cells, the debtors, the ones in the dungeon, the walkers in the yard. */
    static final List<Post> POSTS = posts();

    private static List<Post> posts() {
        List<Post> l = new ArrayList<>();
        // the gate and the gatehouse
        l.add(at("halberdier on watch at the gate", PX0 - 1, 1, Z0, N, GuardKind.HALBERDIER));
        l.add(at("halberdier on watch at the gate", PX1 + 1, 1, Z0, N, GuardKind.HALBERDIER));
        l.add(at("guard in the gate passage", PX0, 1, 466, E, GuardKind.GUARD));
        l.add(at("gaoler at his keys", -152, 1, 462, W, TownRole.JAILER));
        l.add(at("guard in the guard room", -143, 1, 466, N, GuardKind.GUARD));
        l.add(at("spearman in the guard room", -140, 1, 465, W, GuardKind.SPEARMAN));
        l.add(kept("clerk at his desk", -152, 6, 462, W, TownRole.CLERK));
        l.add(kept("the warden in his office", -140, 6, 465, W, TownRole.WARDEN));
        // the keep's door, the turnkeys' hall, the corridors
        l.add(at("halberdier at the keep's door", -145, 1, 472, N, GuardKind.HALBERDIER));
        l.add(at("guard inside the keep's door", -146, 1, 476, S, GuardKind.GUARD));
        l.add(at("turnkey at the grille", HW - 1, 1, 482, E, TownRole.JAILER));
        l.add(at("turnkey in the corridor", -118, 1, 482, W, TownRole.JAILER));
        l.add(at("guard in the turnkeys' room", -144, 6, 483, E, GuardKind.GUARD));
        l.add(at("turnkey in the upper corridor", -121, 6, 482, E, TownRole.JAILER));
        // the prisoners in their cells, looking out through the bars
        for (int i = 0; i < HELD.length; i++) {
            if (HELD[i].isEmpty()) continue;
            boolean north = i < CELLS;
            int k = i % CELLS, x0 = CX + 4 * k;
            TownRole r = switch (HELD[i]) {
                case "pickpocket" -> TownRole.PICKPOCKET;
                case "drunk" -> TownRole.DRUNK;
                case "beggar" -> TownRole.BEGGAR;
                default -> TownRole.PRISONER;
            };
            l.add(kept("prisoner in his cell", x0 + 1 + (k & 1), 1, vz(north, (k & 1) == 0 ? 3 : 4), north ? S : N, r));
        }
        // the debtors in their rooms
        for (int i = 0; i < DEBTORS.length; i++) {
            if (DEBTORS[i].equals("empty")) continue;
            boolean north = i < 4;
            int a = CX + 9 * (i % 4);
            TownRole r = switch (DEBTORS[i]) {
                case "scholar" -> TownRole.SCHOLAR;
                case "family" -> TownRole.TRAVELLER;
                default -> TownRole.BANKER;
            };
            l.add(kept("debtor in his room", a + 2, 6, vz(north, 2), E, r));
        }
        // the dungeon
        l.add(at("turnkey in the dungeon", -145, DY + 1, 482, E, TownRole.JAILER));
        l.add(kept("prisoner in a dungeon cell", -137, DY + 1, 481, S, TownRole.PRISONER));
        l.add(kept("smuggler in a dungeon cell", -129, DY + 1, 480, S, TownRole.SMUGGLER));
        l.add(kept("prisoner chained to the wall", -135, DY + 1, DZ1, S, TownRole.PRISONER));
        // the yard: walkers on the ring, the sergeant watching them, the guards at the shelter and the gate
        l.add(kept("prisoner walking the ring", -141, 1, 496, E, TownRole.PRISONER));
        l.add(kept("prisoner walking the ring", -118, 1, 495, E, TownRole.PRISONER));
        l.add(kept("prisoner walking the ring", -147, 1, 500, N, TownRole.PRISONER));
        l.add(kept("prisoner walking the ring", -121, 1, 504, W, TownRole.PRISONER));
        l.add(at("sergeant watching the yard", -126, 1, KZ1 + 3, S, GuardKind.SERGEANT));
        l.add(at("guard at the shelter", -142, 1, 506, N, GuardKind.GUARD));
        l.add(at("crossbowman at the shelter", -138, 1, 505, N, GuardKind.CROSSBOWMAN));
        l.add(at("halberdier at the yard gate", IGW, 1, IZ + 2, N, GuardKind.HALBERDIER));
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
        parts.add(new CapitalCastle.Part("prison people", box[0], box[1], box[2], box[3], c -> { // last: each by what they keep
            for (Post s : POSTS)
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + LEVEL + s.y(), s.z(), FACING[s.facing()], s.kind() instanceof GuardKind k ? CapitalCastleFolk.guard(k)
                        : (l, p, yaw, seed) -> CapitalTownsperson.spawn(l, (TownRole) s.kind(), (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed()));
        }));
        return parts;
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /** The block of one of the gaol's codes at world {@code pos}: its iron bars, else the barracks', the inns', the East Craft Market's and the Craft Streets' kit. */
    static BlockState state(int code, BlockPos pos) {
        return (code & 255) == BARS ? CapitalCastle.pane(Blocks.IRON_BARS, FACING[code >> 8 & 15]) : CapitalBarracks.state(code, pos);
    }
}
