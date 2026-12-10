package com.mechanical.capital;

import static com.mechanical.capital.CapitalCraftsShape.*;
import static com.mechanical.capital.CapitalSlumShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.EarthBlocks;
import com.mechanical.capital.CapitalBlocks.KindBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * The slum, landmark 25 (docs/capital-plan.md, "Slum: bygget"): the poor quarter's heart, two crooked rows of grimy,
 * patched tenements leaning over Rag Lane, the well court behind with the dosshouse across it, the temple's soup kitchen,
 * the gin shop, the pawnbroker's, the rat-catcher's and a hedge-school chapel, the back yards with their sties, coops,
 * dug beds and the rag-and-bone yard; and its people at their posts: the families in their one rooms, the sisters and a
 * brother at the soup pot, the gin seller, the pawnbroker, the rat-catcher, washerwomen, beggars, children at play, a
 * drunk, an old man by the brazier. The geometry is {@link CapitalSlumShape}'s and {@link CapitalSlumGrounds}' (plain
 * numbers); this class gives their materials blocks and builds their pieces as the castle's parts.
 */
final class CapitalSlum {
    /** The plan level of the plot. */
    static final int LEVEL = 0;

    private CapitalSlum() {}

    /** Whether plan (x, z) is the slum's ground. */
    static boolean plot(int x, int z) {
        return CapitalSlumGrounds.plot(x, z);
    }

    /** Whether no house may stand at plan (x, z): three blocks of open ground round the plot. */
    static boolean skirt(int x, int z) {
        return !plot(x, z) && x >= X0 - 3 && x <= X1 + 3 && z >= Z0 - 3 && z <= Z1 + 3;
    }

    /** The ground first; then the houses; then what stands in the lanes and yards. */
    static List<Piece> pieces() {
        List<Piece> all = new ArrayList<>(CapitalSlumGrounds.pieces());
        all.addAll(CapitalSlumShape.pieces());
        all.addAll(CapitalSlumGrounds.outside());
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

    /** The houses' people and the yards'. */
    static final List<Post> POSTS = posts();

    private static List<Post> posts() {
        List<Post> l = new ArrayList<>(CapitalSlumShape.posts());
        l.addAll(CapitalSlumGrounds.posts());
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
        parts.add(new CapitalCastle.Part("slum people", box[0], box[1], box[2], box[3], c -> { // last: each by what they keep
            for (Post s : POSTS)
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + LEVEL + s.y(), s.z(), FACING[s.facing()], s.kind() instanceof ClericKind k ? CapitalCastleFolk.cleric(k)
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
    private static final Block[] CROPS = {Blocks.WHEAT, Blocks.CARROTS, Blocks.POTATOES, Blocks.BEETROOTS};

    /**
     * The block of one of the slum's codes at world {@code pos}: its own materials, else the noble quarter's and the kit's
     * before them. The houses wear here as they never do uptown: of the dark windows a good part are boarded up, and an
     * odd tile of the other colour sits in every roof.
     */
    static BlockState state(int code, BlockPos pos) {
        int a = code >> 8 & 15, mat = code & 255;
        switch (mat) {
            case SBOARD:
                return CapitalBlocks.SLUM_BOARDS.get().defaultBlockState().setValue(KindBlock.KIND, a);
            case TMUD:
                return EarthBlocks.TRODDEN_MUD.get().defaultBlockState();
            case WETMUD:
                return Blocks.MUD.defaultBlockState();
            case WATTLE:
                return EarthBlocks.WATTLE_AND_DAUB.get().defaultBlockState();
            case FARM:
                return Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7);
            case CROP: {
                CropBlock crop = (CropBlock) CROPS[a & 3];
                return crop.getStateForAge(Math.min(4, crop.getMaxAge() - 1));
            }
            case CASE: {
                boolean lit = (code >> 16 & 15) == 1, upper = (code >> 12 & 15) == 1;
                if (!lit && h(pos.getX() * 31 + pos.getY() - (upper ? 1 : 0), pos.getZ(), 2512) < 0.3) return CapitalBlocks.SLUM_BOARDS.get().defaultBlockState().setValue(KindBlock.KIND, 1);
                break;
            }
            case TILE, TSLAB, TSTAIR: {
                if (a != SLATE && h(pos.getX() * 31 + pos.getY(), pos.getZ(), 2513) < 0.12) code = code & ~(15 << 8) | (a == RED ? UMBER : RED) << 8; // an odd tile
                break;
            }
            default:
                break;
        }
        return CapitalNobles.state(code, pos);
    }
}
