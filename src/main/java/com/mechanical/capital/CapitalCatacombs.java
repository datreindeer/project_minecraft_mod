package com.mechanical.capital;

import static com.mechanical.capital.CapitalCatacombsShape.*;
import static com.mechanical.capital.CapitalCraftsShape.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.capital.CapitalBlocks.AshlarBlock;
import com.mechanical.capital.CapitalBlocks.KindBlock;
import com.mechanical.capital.CapitalSlumShape.Post;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The catacombs, landmark 27 (docs/capital-plan.md, "Catacombs: bygget"): the city's old burial galleries under the
 * Cathedral's parvis, reached down a stair from the little ossuary chapel on the parvis; the watchman's vestibule, the
 * Gallery of the Loculi and the south gallery with their tiers of niches, the ossuary, the rock chapel, four family crypts
 * behind their gates, the flooded gallery under the street; and its people at their posts. The geometry is
 * {@link CapitalCatacombsShape}'s (plain numbers); this class gives its materials blocks and builds its pieces as the
 * castle's parts.
 */
final class CapitalCatacombs {
    private CapitalCatacombs() {}

    /** Whether plan (x, z) lies over or in the catacombs (the box they are cut in). */
    static boolean plot(int x, int z) {
        return x >= X0 && x <= X1 && z >= Z0 && z <= Z1;
    }

    /** Whether plan (x, z) is the ossuary chapel's ground on the parvis: the only part of the catacombs at the surface. */
    static boolean surface(int x, int z) {
        return x >= RX0 - 1 && x <= RX1 + 1 && z >= CapitalCatacombsShape.RZ0 && z <= CapitalCatacombsShape.RZ1;
    }

    static List<Piece> pieces() {
        return CapitalCatacombsShape.pieces();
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

    /** The catacombs' people. */
    static final List<Post> POSTS = List.copyOf(CapitalCatacombsShape.posts());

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
        parts.add(new CapitalCastle.Part("catacombs people", box[0], box[1], box[2], box[3], c -> { // last: each at the place kept for them
            for (Post s : POSTS)
                CapitalCastleFolk.set(c.w, s.x(), c.town - 24 + LEVEL + s.y(), s.z(), FACING[s.facing()],
                        s.kind() instanceof ClericKind k ? CapitalCastleFolk.cleric(k) : s.kind() instanceof GuardKind k ? CapitalCastleFolk.guard(k)
                        : (l, p, yaw, seed) -> {
                            boolean female = s.sex() == 0 ? (seed & 1) != 0 : s.sex() == 2;
                            return s.kind() instanceof CitizenRole r ? CapitalCitizen.spawn(l, r, female, seed >> 1, List.of(p), List.of(yaw))
                                    : CapitalTownsperson.spawn(l, (TownRole) s.kind(), female, seed >> 1, List.of(p), List.of(yaw));
                        });
        }));
        return parts;
    }

    private static final Direction[] FACING = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    /** The block of one of the catacombs' codes at world {@code pos}: tuff, deepslate, bone and the Cathedral's stone, else the forecourt's kit and the rest before it. */
    static BlockState state(int code, BlockPos pos) {
        int a = code >> 8 & 15, b = code >> 12 & 15;
        switch (code & 255) {
            case ROCK: {
                double r = h(pos.getX() * 31 + pos.getY() * 7, pos.getZ(), 2790);
                if (a == 1) return (r < 0.35 ? Blocks.MOSSY_COBBLESTONE : r < 0.5 ? Blocks.MOSSY_STONE_BRICKS : Blocks.TUFF).defaultBlockState();
                return (r < 0.72 ? Blocks.TUFF : r < 0.86 ? Blocks.ANDESITE : r < 0.95 ? Blocks.COBBLED_DEEPSLATE : Blocks.GRAVEL).defaultBlockState();
            }
            case TUFF:
                return (a == 1 ? Blocks.POLISHED_TUFF : a == 2 ? Blocks.CHISELED_TUFF : Blocks.TUFF).defaultBlockState();
            case TBRICK:
                return (a == 1 ? Blocks.CHISELED_TUFF_BRICKS : Blocks.TUFF_BRICKS).defaultBlockState();
            case TBSTAIR:
                return CapitalWall.stairs(Blocks.TUFF_BRICK_STAIRS.defaultBlockState(), FACING[a], b == 1);
            case TBSLAB:
                return slab(Blocks.TUFF_BRICK_SLAB, a == 1);
            case DEEP:
                return (switch (a) {
                    case 1 -> Blocks.CRACKED_DEEPSLATE_BRICKS;
                    case 2 -> Blocks.DEEPSLATE_TILES;
                    case 3 -> Blocks.CRACKED_DEEPSLATE_TILES;
                    case 4 -> Blocks.COBBLED_DEEPSLATE;
                    case 5 -> Blocks.POLISHED_DEEPSLATE;
                    case 6 -> Blocks.CHISELED_DEEPSLATE;
                    default -> Blocks.DEEPSLATE_BRICKS;
                }).defaultBlockState();
            case DSTAIR:
                return CapitalWall.stairs(Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState(), FACING[a], b == 1);
            case BONE:
                return Blocks.BONE_BLOCK.defaultBlockState().setValue(RotatedPillarBlock.AXIS, a == 1 ? Direction.Axis.X : a == 2 ? Direction.Axis.Z : Direction.Axis.Y);
            case CALC:
                return Blocks.CALCITE.defaultBlockState();
            case ROOTS:
                return Blocks.HANGING_ROOTS.defaultBlockState();
            case MOSSC:
                return Blocks.MOSS_CARPET.defaultBlockState();
            case CASH:
                return AshlarBlock.at(CapitalBlocks.CATHEDRAL_ASHLAR.get().defaultBlockState(), pos);
            case CDRESS:
                return CapitalBlocks.CATHEDRAL_DRESSED.get().defaultBlockState();
            case CDSTAIR:
                return CapitalWall.stairs(CapitalBlocks.CATHEDRAL_DRESSED_STAIRS.get().defaultBlockState(), FACING[a], b == 1);
            case CDSLAB:
                return slab(CapitalBlocks.CATHEDRAL_DRESSED_SLAB.get(), a == 1);
            case CFINIAL:
                return CapitalBlocks.CATHEDRAL_FINIAL.get().defaultBlockState();
            case CPAVE:
                return CapitalBlocks.CATHEDRAL_PAVING.get().defaultBlockState().setValue(KindBlock.KIND, a);
            default:
                return CapitalForecourt.state(code, pos);
        }
    }

    private static BlockState slab(Block slab, boolean top) {
        return slab.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
    }
}
