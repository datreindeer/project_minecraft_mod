package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalSewersShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.capital.CapitalSlumShape.Post;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The sewers and the Thieves' Market, landmarks 29 and 28 (docs/capital-plan.md, "Sewers: bygget", "Thieves' market:
 * bygget"): the vaulted drains under the east and south of the city between the two outfalls in the river's embankment,
 * their junctions, weirs, grates and side places; the old cistern under the slum where the thieves keep their market,
 * reached from the deep drain or by the passage from the trapdoor in the gin shop; and their people at their posts. The
 * geometry is {@link CapitalSewersShape}'s; this class gives its materials blocks and builds its pieces as the castle's
 * parts.
 */
final class CapitalSewers {
    private CapitalSewers() {}

    private static final class Boxes {
        static final List<int[]> ALL = boxes();

        private static List<int[]> boxes() {
            List<int[]> l = new ArrayList<>();
            for (Piece p : CapitalSewersShape.pieces()) l.add(new int[] {p.x0(), p.z0(), p.x1(), p.z1()});
            return l;
        }
    }

    /** Whether plan (x, z) lies over or in the sewers or the market (one of their pieces' boxes). */
    static boolean plot(int x, int z) {
        for (int[] b : Boxes.ALL) if (x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3]) return true;
        return false;
    }

    /** Whether plan (x, z) is where they come up to the street or the bank: the outfalls, the grates, the gin shop's trapdoor. */
    static boolean surface(int x, int z) {
        for (int[] b : CULVERTS) if (x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3]) return true;
        for (int[] b : HEADWALLS) if (x >= b[0] && x <= b[2] && z >= b[1] && z <= b[3]) return true;
        for (int[] g : GRATES) if (Math.abs(x - g[0]) <= 1 && Math.abs(z - g[1]) <= 1) return true;
        return x >= CapitalSewersShape.GX0 && x <= CapitalSewersShape.GX1 && z >= CapitalSewersShape.GZ0 && z <= CapitalSewersShape.GZ1;
    }

    static List<Piece> pieces() {
        return CapitalSewersShape.pieces();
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

    /** Their people. */
    static final List<Post> SEWER_POSTS = List.copyOf(CapitalSewersShape.sewerPosts()), THIEVES_POSTS = List.copyOf(CapitalSewersShape.thievesPosts());

    static List<Post> posts() {
        List<Post> l = new ArrayList<>(SEWER_POSTS);
        l.addAll(THIEVES_POSTS);
        return l;
    }

    static List<CapitalCastle.Part> parts() {
        List<CapitalCastle.Part> parts = new ArrayList<>();
        for (Piece piece : pieces())
            parts.add(new CapitalCastle.Part(piece.name(), piece.x0(), piece.z0(), piece.x1(), piece.z1(),
                    c -> new CapitalCraftsShape((x, y, z, code) -> c.w.set(x, y, z, state(code, c.w.at(x, y, z)))).run(piece, c.town - 24 + LEVEL)));
        parts.add(people("sewers people", SEWER_POSTS));
        parts.add(people("thieves people", THIEVES_POSTS));
        return parts;
    }

    private static CapitalCastle.Part people(String name, List<Post> posts) {
        int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (Post s : posts) {
            box[0] = Math.min(box[0], s.x());
            box[1] = Math.min(box[1], s.z());
            box[2] = Math.max(box[2], s.x());
            box[3] = Math.max(box[3], s.z());
        }
        return new CapitalCastle.Part(name, box[0], box[1], box[2], box[3], c -> { // last: each at the place kept for them
            for (Post s : posts)
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + LEVEL + s.y(), s.z(), FACING[s.facing()], (l, p, yaw, seed) -> {
                    boolean female = s.sex() == 0 ? (seed & 1) != 0 : s.sex() == 2;
                    return s.kind() instanceof CitizenRole r ? CapitalCitizen.spawn(l, r, female, seed >> 1, List.of(p), List.of(yaw))
                            : s.kind() instanceof TownRole r ? CapitalTownsperson.spawn(l, r, female, seed >> 1, List.of(p), List.of(yaw))
                            : CapitalWorker.spawn(l, (WorkerJob) s.kind(), female, seed >> 1, List.of(p), List.of(yaw));
                });
        });
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /** The block of one of their codes at world {@code pos}: bricks, stone bricks, cobble, water, else the catacombs' and the rest before them. */
    static BlockState state(int code, BlockPos pos) {
        int a = code >> 8 & 15, b = code >> 12 & 15, cc = code >> 16 & 15;
        switch (code & 255) {
            case BRICKS:
                return (a == 1 ? Blocks.MUD_BRICKS : Blocks.BRICKS).defaultBlockState();
            case SBRICK:
                return (switch (a) {
                    case 1 -> Blocks.MOSSY_STONE_BRICKS;
                    case 2 -> Blocks.CRACKED_STONE_BRICKS;
                    case 3 -> Blocks.CHISELED_STONE_BRICKS;
                    default -> Blocks.STONE_BRICKS;
                }).defaultBlockState();
            case SBSTAIR:
                return CapitalWall.stairs((cc == 1 ? Blocks.MOSSY_STONE_BRICK_STAIRS : Blocks.STONE_BRICK_STAIRS).defaultBlockState(), FACING[a], b == 1);
            case BKSTAIR:
                return CapitalWall.stairs(Blocks.BRICK_STAIRS.defaultBlockState(), FACING[a], b == 1);
            case SBSLAB:
                return slab(Blocks.STONE_BRICK_SLAB, a == 1);
            case BKSLAB:
                return slab(Blocks.BRICK_SLAB, a == 1);
            case COBB:
                return (switch (a) {
                    case 1 -> Blocks.MOSSY_COBBLESTONE;
                    case 2 -> Blocks.ANDESITE;
                    case 3 -> Blocks.POLISHED_ANDESITE;
                    default -> Blocks.COBBLESTONE;
                }).defaultBlockState();
            case BED:
                return (a == 1 ? Blocks.GRAVEL : Blocks.MUD).defaultBlockState();
            case FLOW:
                return Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, a);
            case LADDER:
                return Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, FACING[a]);
            case HATCH:
                return Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, FACING[a]).setValue(TrapDoorBlock.OPEN, true);
            case SROCK: {
                double r = h(pos.getX() * 31 + pos.getY() * 7, pos.getZ(), 3190);
                if (a == 1) return (r < 0.3 ? Blocks.MOSSY_COBBLESTONE : r < 0.5 ? Blocks.TUFF : Blocks.STONE).defaultBlockState();
                return (r < 0.7 ? Blocks.STONE : r < 0.85 ? Blocks.ANDESITE : r < 0.95 ? Blocks.COBBLESTONE : Blocks.TUFF).defaultBlockState();
            }
            default:
                return CapitalCatacombs.state(code, pos);
        }
    }

    private static BlockState slab(Block slab, boolean top) {
        return slab.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }
}
