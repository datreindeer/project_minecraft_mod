package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalInnShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Trees;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Capital's four inns, landmark 20 (docs/capital-plan.md, "Inns: bygget"): the Salt Anchor by the harbour, the Coach
 * and Horses toward the south gate, the Crossed Swords by the Arena and the Golden Pear by the East Craft Market, each a
 * house of one kit with its taproom, kitchen, store or cellar and guest rooms, its sign, its yard or garden, and its people
 * at their posts. The geometry is {@link CapitalInnShape}'s and {@link CapitalInnGrounds}' (plain numbers, drawn and checked
 * outside the game); this class gives their materials blocks and builds their pieces as the castle's parts.
 */
final class CapitalInns {
    private CapitalInns() {}

    /** Whether plan (x, z) is one of the inns' grounds. */
    static boolean plot(int x, int z) {
        return CapitalInnGrounds.plot(x, z);
    }

    /** Whether no house may stand at plan (x, z): three blocks of open ground round each inn. */
    static boolean skirt(int x, int z) {
        if (plot(x, z)) return false;
        for (int i = 0; i < INNS.size(); i++) {
            int[] b = CapitalInnGrounds.bounds(i);
            if (x >= b[0] - 3 && x <= b[2] + 3 && z >= b[1] - 3 && z <= b[3] + 3) return true;
        }
        return false;
    }

    /** The plan level of the inn whose ground (x, z) is (or the first's). */
    static int level(int x, int z) {
        int i = CapitalInnGrounds.inn(x, z);
        return INNS.get(Math.max(0, i)).level();
    }

    /** The paving first; then the houses and stables; then what stands round them. */
    static List<Piece> pieces() {
        List<Piece> all = new ArrayList<>(CapitalInnGrounds.pieces());
        all.addAll(CapitalInnShape.pieces());
        all.addAll(CapitalInnGrounds.outside());
        return all;
    }

    /** The inn a piece belongs to (by its name). */
    static Inn innOf(Piece p) {
        for (Inn inn : INNS) if (p.name().startsWith("inns " + inn.key() + " ")) return inn;
        throw new IllegalArgumentException(p.name());
    }

    /** Everything the inns write, by cell (heights over each inn's own ground block): for the tests. */
    static java.util.Map<BlockPos, Integer> codes() {
        java.util.Map<BlockPos, Integer> codes = new java.util.HashMap<>();
        for (Piece piece : pieces()) new CapitalCraftsShape((x, y, z, code) -> codes.put(new BlockPos(x, y, z), code)).run(piece, 0);
        return codes;
    }

    /** Every piece of furniture set (heights over each inn's ground block). */
    static List<Spot> spots() {
        List<Spot> spots = new ArrayList<>();
        for (Piece piece : pieces()) {
            CapitalCraftsShape shape = new CapitalCraftsShape((x, y, z, code) -> {});
            shape.run(piece, 0);
            spots.addAll(shape.spots);
        }
        return spots;
    }

    /** Someone at a post: who, the cell they stand in (y over the inn's ground block), the way they look, what they are, whether real furniture stands in for their own, the inn's level, and a fighter's act. */
    record Post(String who, int x, int y, int z, int facing, Enum<?> kind, boolean placed, int level, MeleeKind.Act act) {}

    /** Someone in an inn's house, at its local cell (lz 0 the front) on floor y (1 the ground floor, 6 and 10 upstairs), looking a local way. */
    private static Post in(Inn inn, String who, int lx, int y, int lz, int f, Enum<?> kind) {
        int[] q = at(inn, lx, lz);
        return new Post(who, q[0], y, q[1], face(inn, f), kind, true, inn.level(), MeleeKind.Act.OWN);
    }

    /** Someone in one of the stables, at its local cell. */
    private static Post stable(Inn inn, House h, int[] where, String who, int lx, int lz, int f, Enum<?> kind) {
        int[] q = CapitalInnShape.at(h, where[0], where[1], where[2], lx, lz);
        return new Post(who, q[0], 1, q[1], (f + where[2]) & 3, kind, true, inn.level(), MeleeKind.Act.OWN);
    }

    private static Post out(Inn inn, String who, int x, int z, int f, Enum<?> kind) {
        return new Post(who, x, 1, z, f, kind, true, inn.level(), MeleeKind.Act.OWN);
    }

    /** The inns' people, standing still at their posts: each inn's keeper behind the bar, a server, the cook, and the guests its kind of house draws. */
    static final List<Post> POSTS = posts();

    private static List<Post> posts() {
        List<Post> l = new ArrayList<>();
        // the Salt Anchor: sailors and dockers, a drunk, card players, the fiddler's corner by the fire
        l.add(in(ANCHOR, "innkeeper behind the bar", 15, 1, 7, N, WorkerJob.INNKEEPER));
        l.add(in(ANCHOR, "server between the tables", 9, 1, 4, E, TownRole.SERVER));
        l.add(in(ANCHOR, "cook at the oven", 3, 1, 11, N, WorkerJob.COOK));
        l.add(in(ANCHOR, "drunk at his table", 8, 1, 6, W, TownRole.DRUNK));
        l.add(in(ANCHOR, "card player", 3, 1, 6, S, TownRole.CARDPLAYER));
        l.add(in(ANCHOR, "card player", 4, 1, 7, W, TownRole.CARDPLAYER));
        l.add(in(ANCHOR, "minstrel by the fire", 2, 1, 2, E, TownRole.BARD));
        l.add(in(ANCHOR, "docker at a table", 8, 1, 2, W, WorkerJob.DOCKER));
        l.add(in(ANCHOR, "fisher at a table", 13, 1, 4, N, WorkerJob.FISHER));
        l.add(in(ANCHOR, "sailor in his room", 11, 6, 3, N, TownRole.TRAVELLER));
        l.add(out(ANCHOR, "docker with the kegs", 53, 247, W, WorkerJob.DOCKER));
        // the Coach and Horses: travellers off the coaches, the booking clerk, stable hands, the coachman
        l.add(in(COACH, "innkeeper behind the bar", 23, 1, 7, N, WorkerJob.INNKEEPER));
        l.add(in(COACH, "server between the tables", 19, 1, 4, W, TownRole.SERVER));
        l.add(in(COACH, "cook at the oven", 19, 1, 11, N, WorkerJob.COOK));
        l.add(in(COACH, "traveller in the coffee room", 9, 1, 4, W, TownRole.TRAVELLER));
        l.add(in(COACH, "traveller in the coffee room", 5, 1, 4, E, TownRole.TRAVELLER));
        l.add(in(COACH, "booking clerk at his desk", 3, 1, 11, W, TownRole.CLERK));
        l.add(in(COACH, "minstrel by the fire", 25, 1, 2, W, TownRole.BARD));
        l.add(in(COACH, "card player", 24, 1, 4, N, TownRole.CARDPLAYER));
        l.add(in(COACH, "card player", 23, 1, 3, E, TownRole.CARDPLAYER));
        l.add(in(COACH, "traveller in his room", 2, 10, 3, N, TownRole.TRAVELLER));
        l.add(stable(COACH, COACH_STABLE, COACH_STABLE_AT, "stable hand in a stall", 2, 3, S, WorkerJob.STABLEHAND));
        l.add(out(COACH, "stable hand at the trough", -63, 417, N, WorkerJob.STABLEHAND));
        l.add(out(COACH, "coachman by the coach", -76, 415, W, WorkerJob.CARTER));
        // the Crossed Swords: fighters and horsemen, dicers, a drunk, two sparring in the yard's ring
        l.add(in(SWORDS, "innkeeper behind the bar", 12, 1, 7, N, WorkerJob.INNKEEPER));
        l.add(in(SWORDS, "server between the tables", 10, 1, 5, W, TownRole.SERVER));
        l.add(in(SWORDS, "cook at the oven", 2, 1, 11, N, WorkerJob.COOK));
        l.add(in(SWORDS, "brawler at the long table", 4, 1, 5, E, MeleeKind.BRAWLER));
        l.add(in(SWORDS, "duelist at the long table", 10, 1, 3, W, MeleeKind.DUELIST));
        l.add(in(SWORDS, "recruit standing a round", 13, 1, 4, W, MeleeKind.RECRUIT));
        l.add(in(SWORDS, "dicer", 3, 1, 7, W, TownRole.DICER));
        l.add(in(SWORDS, "dicer", 2, 1, 6, S, TownRole.DICER));
        l.add(in(SWORDS, "drunk at the table's end", 9, 1, 6, W, TownRole.DRUNK));
        l.add(stable(SWORDS, SWORDS_STABLE, SWORDS_STABLE_AT, "stable hand in a stall", 2, 3, S, WorkerJob.STABLEHAND));
        l.add(new Post("duelist sparring in the ring", -530, 1, 232, E, MeleeKind.DUELIST, false, SWORDS.level(), MeleeKind.Act.SPAR_A));
        l.add(new Post("brawler sparring in the ring", -528, 1, 232, W, MeleeKind.BRAWLER, false, SWORDS.level(), MeleeKind.Act.SPAR_B));
        // the Golden Pear: merchants at chess and at table, the minstrel at the harp, the gardener
        l.add(in(PEAR, "innkeeper behind the bar", 17, 1, 7, N, WorkerJob.INNKEEPER));
        l.add(in(PEAR, "server between the tables", 11, 1, 4, W, TownRole.SERVER));
        l.add(in(PEAR, "cook at the oven", 3, 1, 11, N, WorkerJob.COOK));
        l.add(in(PEAR, "minstrel at the harp", 4, 1, 7, W, TownRole.BARD));
        l.add(in(PEAR, "merchant at chess", 10, 1, 3, W, TownRole.TRAVELLER));
        l.add(in(PEAR, "merchant at chess", 8, 1, 3, E, WorkerJob.SELLER));
        l.add(in(PEAR, "merchant by his table", 14, 1, 4, W, TownRole.TRAVELLER));
        l.add(in(PEAR, "merchant in his room", 12, 10, 3, N, TownRole.TRAVELLER));
        l.add(out(PEAR, "gardener on the path", 460, -101, N, WorkerJob.GARDENER));
        l.add(out(PEAR, "guest in the garden", 453, -107, N, TownRole.TRAVELLER));
        return List.copyOf(l);
    }

    static List<CapitalCastle.Part> parts() {
        List<CapitalCastle.Part> parts = new ArrayList<>();
        for (Piece piece : pieces()) {
            int level = innOf(piece).level();
            parts.add(new CapitalCastle.Part(piece.name(), piece.x0(), piece.z0(), piece.x1(), piece.z1(),
                    c -> new CapitalCraftsShape((x, y, z, code) -> c.w.set(x, y, z, state(code, c.w.at(x, y, z)))).run(piece, c.town - 24 + level)));
        }
        int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Post s : POSTS) {
            box[0] = Math.min(box[0], s.x());
            box[1] = Math.min(box[1], s.z());
            box[2] = Math.max(box[2], s.x());
            box[3] = Math.max(box[3], s.z());
        }
        parts.add(new CapitalCastle.Part("inns people", box[0], box[1], box[2], box[3], c -> { // last: each by what they keep
            for (Post s : POSTS)
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + s.level() + s.y(), s.z(), FACING[s.facing()], s.kind() instanceof GuardKind k ? CapitalCastleFolk.guard(k)
                        : (l, p, yaw, seed) -> s.kind() instanceof TownRole r ? CapitalTownsperson.spawn(l, r, (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed())
                                : s.kind() instanceof MeleeKind m ? CapitalFighter.spawn(l, m, (seed & 1) != 0, Math.floorMod(seed >> 1, MeleeKind.SKINS), s.act(), List.of(p), List.of(yaw), s.placed())
                                        : CapitalWorker.spawn(l, (WorkerJob) s.kind(), (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed()));
        }));
        return parts;
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final Direction.Axis[] AXES = {Direction.Axis.Y, Direction.Axis.X, Direction.Axis.Z};

    /** The block of one of the inns' codes at world {@code pos}: their trees, else the East Craft Market's and the Craft Streets' kit. */
    static BlockState state(int code, BlockPos pos) {
        int a = code >> 8 & 15, b = code >> 12 & 15, cc = code >> 16 & 15;
        return switch (code & 255) {
            case TLOG -> {
                Trees.Wood wood = Trees.WOODS.get(WOODS[b]);
                yield (cc == 1 ? wood.wood() : wood.log()).get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, AXES[a]);
            }
            case TLEAF -> Trees.WOODS.get(WOODS[a]).leaves().get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            default -> CapitalEastMarket.state(code, pos);
        };
    }
}
