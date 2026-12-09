package com.mechanical.capital;

import static com.mechanical.capital.CapitalArenaShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Trees;
import com.mechanical.capital.CapitalBlocks.CurveBlock;
import com.mechanical.capital.CapitalBlocks.KindBlock;
import com.mechanical.capital.CapitalBlocks.Paving;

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
 * The Arena, landmark 18 (docs/capital-plan.md, "Arena: bygget"): the round amphitheatre with its sand, podium, tiers and
 * benches, the outer wall of three storeys of arches, the ambulatories, the fighters' gates and rooms, the royal box, the
 * triumphal main gate, its forecourt, lane, court and yards, its furniture (castle_arena_*) and its people at their
 * posts. The geometry is {@link CapitalArenaShape}'s and {@link CapitalArenaGrounds}' (plain numbers, drawn and checked
 * outside the game); this class gives their materials blocks and builds their pieces as the castle's parts.
 */
final class CapitalArena {
    /** The plan level of the plot. */
    static final int LEVEL = 6;

    private CapitalArena() {}

    /** Whether plan (x, z) is the Arena's ground: the house, the lane round it, the forecourt, the court and the yards. */
    static boolean plot(int x, int z) {
        return CapitalArenaGrounds.plot(x, z);
    }

    /** Whether no house may stand at plan (x, z): three blocks of open ground round the plot. */
    static boolean skirt(int x, int z) {
        if (plot(x, z)) return false;
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) if (plot(x + dx, z + dz)) return true;
        return false;
    }

    static List<Piece> pieces() {
        List<Piece> ground = CapitalArenaGrounds.pieces(), all = new ArrayList<>(ground.subList(0, 1)); // the paving first; then the house; then what stands round it
        all.addAll(CapitalArenaShape.pieces());
        all.addAll(ground.subList(1, ground.size()));
        return all;
    }

    /** Everything the Arena writes, by cell (heights over the plot's ground block): for the tests. */
    static java.util.Map<BlockPos, Integer> codes() {
        java.util.Map<BlockPos, Integer> codes = new java.util.HashMap<>();
        for (Piece piece : pieces()) new CapitalArenaShape((x, y, z, code) -> codes.put(new BlockPos(x, y, z), code)).run(piece, 0);
        return codes;
    }

    /** Every piece of furniture set (heights over the ground block). */
    static List<Spot> spots() {
        List<Spot> spots = new ArrayList<>();
        for (Piece piece : pieces()) {
            CapitalArenaShape shape = new CapitalArenaShape((x, y, z, code) -> {});
            shape.run(piece, 0);
            spots.addAll(shape.spots);
        }
        return spots;
    }

    /** Someone at a post: who, the cell they stand in (y over the ground block), the way they look, what they are, whether real furniture stands in for their own, and a fighter's act. */
    record Post(String who, int x, int y, int z, int facing, Enum<?> kind, boolean placed, MeleeKind.Act act) {
        Post(String who, int x, int y, int z, int facing, Enum<?> kind, boolean placed) {
            this(who, x, y, z, facing, kind, placed, MeleeKind.Act.OWN);
        }
    }

    /** The Arena's people, standing still at their posts: on the sand, at the gates, in the royal box, in the rooms, at the booths, on the tiers. */
    static final List<Post> POSTS = posts();

    private static List<Post> posts() {
        List<Post> l = new ArrayList<>();
        l.add(new Post("arena master at practice", -425, 1, 236, S, TownRole.GLADIATOR, false));
        l.add(new Post("duelist sparring", -428, 1, 252, E, MeleeKind.DUELIST, false, MeleeKind.Act.SPAR_A));
        l.add(new Post("brawler sparring", -426, 1, 252, W, MeleeKind.BRAWLER, false, MeleeKind.Act.SPAR_B));
        l.add(new Post("sand raker", -414, 1, 238, W, WorkerJob.SWEEPER, false));
        l.add(new Post("herald", -426, POD + 1, 219, S, TownRole.ANNOUNCER, true));
        l.add(new Post("tally keeper", -421, POD + 1, 269, N, WorkerJob.SCRIBE, false));
        l.add(new Post("north gate guard", -428, 1, 198, N, GuardKind.GUARD, false));
        l.add(new Post("south gate guard", -421, 1, 291, S, GuardKind.GUARD, false));
        l.add(new Post("main gate guard", -374, 1, 241, E, GuardKind.GUARD, false));
        l.add(new Post("main gate guard", -374, 1, 247, E, GuardKind.GUARD, false));
        l.add(new Post("royal guard in the box", -455, UP + 1, 240, E, GuardKind.ROYAL_GUARD, false));
        l.add(new Post("royal guard in the box", -455, UP + 1, 249, E, GuardKind.ROYAL_GUARD, false));
        l.add(new Post("royal guard at the King's entrance", -472, 1, 242, W, GuardKind.ROYAL_GUARD, false));
        l.add(new Post("royal guard at the King's entrance", -472, 1, 247, W, GuardKind.ROYAL_GUARD, false));
        l.add(new Post("bet taker", -373, 1, 228, S, TownRole.BETTAKER, true));
        l.add(new Post("bet taker", -372, 1, 228, S, TownRole.BETTAKER, true));
        l.add(new Post("punter at the booth", -372, 1, 230, N, TownRole.TRAVELLER, false));
        l.add(new Post("pie seller", -373, 1, 251, N, WorkerJob.SELLER, true));
        l.add(new Post("cook at the grill", -367, 1, 251, N, WorkerJob.COOK, true));
        l.add(new Post("customer at the stall", -373, 1, 249, S, WorkerJob.FARMER, false));
        l.add(new Post("crier at the notice", -371, 1, 239, S, WorkerJob.CRIER, false));
        l.add(new Post("armourer at the grindstone", -418, 1, 215, N, MeleeKind.ARMOURER, true));
        l.add(new Post("surgeon at the table", -433, 1, 276, N, MeleeKind.SURGEON, true));
        l.add(new Post("recruit waiting", -434, 1, 211, S, MeleeKind.RECRUIT, false));
        l.add(new Post("veteran waiting", -436, 1, 214, E, MeleeKind.SHIELD_VETERAN, false));
        l.add(new Post("carter at the sand barrow", -414, 1, 296, E, WorkerJob.CARTER, false));
        Enum<?>[] crowd = {TownRole.TRAVELLER, WorkerJob.FARMER, WorkerJob.TAILOR, WorkerJob.BAKER, TownRole.TRAVELLER, WorkerJob.DOCKER, WorkerJob.BUTCHER, WorkerJob.LAUNDRESS};
        int[][] seats = {{2, 200}, {2, 212}, {3, 330}, {4, 28}, {4, 40}, {5, 140}, {6, 300}, {8, 100}};
        for (int i = 0; i < seats.length; i++) l.add(spectator(seats[i][0], seats[i][1], crowd[i]));
        return List.copyOf(l);
    }

    /** A spectator on tier k near the angle given (degrees, 0 east): standing on the bench (the cell over a good part of it), looking at the middle. */
    private static Post spectator(int k, int deg, Enum<?> kind) {
        double a = Math.toRadians(deg), r0 = tierR(k) + 0.5;
        int bx = (int) Math.floor(CX + r0 * Math.cos(a)), bz = (int) Math.floor(CZ + r0 * Math.sin(a));
        int[] best = null;
        double far = Double.MAX_VALUE;
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++) {
                int x = bx + dx, z = bz + dz;
                double r = rc(x, z), d = Math.hypot(dx, dz);
                int seat = standCode(x, 6 + k, z, r);
                if ((seat & 255) != BENCH || (seat >> 14 & 15) < 8 || standCode(x, 7 + k, z, r) >= 0 || standCode(x, 8 + k, z, r) >= 0 || d >= far) continue;
                best = new int[] {x, z};
                far = d;
            }
        if (best == null) throw new IllegalStateException("no place on tier " + k + " at " + deg);
        double t = Math.atan2(CZ - best[1] - 0.5, CX - best[0] - 0.5); // toward the middle
        int f = Math.floorMod((int) Math.round(t / (Math.PI / 2)) + 1, 4);
        return new Post("spectator on tier " + k, best[0], 7 + k, best[1], f, kind, false);
    }

    static List<CapitalCastle.Part> parts() {
        List<CapitalCastle.Part> parts = new ArrayList<>();
        for (Piece piece : pieces())
            parts.add(new CapitalCastle.Part(piece.name(), piece.x0(), piece.z0(), piece.x1(), piece.z1(),
                    c -> new CapitalArenaShape((x, y, z, code) -> c.w.set(x, y, z, state(code, c.w.at(x, y, z)))).run(piece, c.town - 24 + LEVEL)));
        int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Post s : POSTS) {
            box[0] = Math.min(box[0], s.x());
            box[1] = Math.min(box[1], s.z());
            box[2] = Math.max(box[2], s.x());
            box[3] = Math.max(box[3], s.z());
        }
        parts.add(new CapitalCastle.Part("arena people", box[0], box[1], box[2], box[3], c -> { // last: each by what they keep
            for (Post s : POSTS)
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + LEVEL + s.y(), s.z(), FACING[s.facing()], s.kind() instanceof GuardKind k ? CapitalCastleFolk.guard(k)
                        : (l, p, yaw, seed) -> s.kind() instanceof TownRole r ? CapitalTownsperson.spawn(l, r, (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed())
                                : s.kind() instanceof MeleeKind m ? CapitalFighter.spawn(l, m, (seed & 1) != 0, Math.floorMod(seed >> 1, MeleeKind.SKINS), s.act(), List.of(p), List.of(yaw), s.placed())
                                        : CapitalWorker.spawn(l, (WorkerJob) s.kind(), (seed & 1) != 0, seed >> 1, List.of(p), List.of(yaw), s.placed()));
        }));
        return parts;
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /** The block of one of the shape's codes at world {@code pos}. */
    static BlockState state(int code, BlockPos pos) {
        int a = code >> 8 & 15, b = code >> 12 & 15;
        return switch (code & 255) {
            case AIR -> Blocks.AIR.defaultBlockState();
            case TRAV -> CapitalBlocks.ARENA_TRAVERTINE.get().defaultBlockState();
            case DRESSED -> CapitalBlocks.ARENA_DRESSED.get().defaultBlockState();
            case SLAB -> CapitalBlocks.ARENA_DRESSED_SLAB.get().defaultBlockState().setValue(SlabBlock.TYPE, b == 1 ? SlabType.TOP : SlabType.BOTTOM);
            case STAIR -> CapitalWall.stairs(CapitalBlocks.ARENA_DRESSED_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case ARCH -> CapitalBlocks.ARENA_ARCH.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[a]).setValue(CapitalBlocks.RoundArchBlock.KIND, b);
            case CURVE, BENCH -> {
                Block block = (code & 255) == BENCH ? CapitalBlocks.ARENA_BENCH.get() : (code >> 20 & 1) == 1 ? CapitalBlocks.ARENA_CURVE_DRESSED.get() : CapitalBlocks.ARENA_CURVE.get();
                BlockState s = block.defaultBlockState().setValue(CapitalBlocks.Facing.FACING, FACING[code >> 8 & 3]).setValue(CurveBlock.ANGLE, code >> 10 & 15)
                        .setValue(CurveBlock.FILL, code >> 14 & 15);
                yield (code & 255) == CURVE && (code >> 20 & 1) == 1 ? s.setValue(CurveBlock.PROFILE, code >> 18 & 3) : s;
            }
            case SAND -> CapitalBlocks.ARENA_SAND.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case PAVE -> CapitalBlocks.ARENA_PAVING.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case FLAG, COBBLE -> CapitalBlocks.paving((code & 255) == FLAG ? Paving.FLAG : Paving.COBBLE,
                    CapitalGround.wear(pos.getX(), pos.getZ(), a == 2 ? 6 : a == 1 ? 3.5 : 1.5, a == 0 ? 0.3 : 0, a == 2 ? 0.9 : 0.5), pos);
            case COARSE -> Blocks.COARSE_DIRT.defaultBlockState();
            case LOG -> Trees.WOODS.get("linden").log().get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
            case LEAF -> Trees.WOODS.get("linden").leaves().get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            case FURN -> CapitalFurniture.of(F_SET[code >> 8 & 255], FACING[code >> 16 & 3], code >> 18 & 15);
            default -> throw new IllegalArgumentException("no such arena material: " + code);
        };
    }
}
