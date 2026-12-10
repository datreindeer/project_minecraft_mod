package com.mechanical.people;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mechanical.BarkRoofBlock;
import com.mechanical.DryingRackBlock;
import com.mechanical.FirePit;
import com.mechanical.FirePitBlock;
import com.mechanical.FirewoodPileBlock;
import com.mechanical.Mechanical;
import com.mechanical.RockBlock;
import com.mechanical.SootBlock;
import com.mechanical.people.Neighbours.Placement;
import com.mechanical.wildlife.river.PeltHoopBlock;
import com.mechanical.wildlife.river.RiverFauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Growing tribes F, stage 4 ("the bigger village"): the build pieces, as block placements in world coordinates for a camp
 * at {@code c} with its gate toward {@code gate} (camp-local x toward the gate, z to its right, as in Settlements). The
 * growth code ({@link #village}) and the sample shots (StageFourShots) use them.
 * Stone Age materials only: logs, bark, mud, field stone, thatch, hides.
 */
public final class StageFour {
    /** The outer wall's radius (the palisade is at Settlements.PALISADE_R = 10) and half its gate's width (3 wide). */
    public static final int WALL_R = 22, GATE_HALF = 1;
    /** The outer wall of a worldgen Tribe Village, outside its palisade (TribeVillageStructure.WALL_R = 21). */
    public static final int VILLAGE_R = 29;
    /** Wall torches on the inside face, by angle from the gate (degrees, toward the right); the one at {@link #UNLIT_AT} has burnt out. */
    static final int[] TORCHES = {32, 60, 125, 155, 205, 245, 300, 330};
    static final int UNLIT_AT = 60;
    /** Loose stones round the stage-1 campfire (Settlements.RING), cleared when the Fire Pit goes in. */
    private static final int[][] RING = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}, {2, 1}, {-1, 2}, {-2, -1}, {1, -2}};

    private StageFour() {}

    // ---- helpers ----

    static BlockPos at(BlockPos c, Direction gate, int x, int z) {
        return c.relative(gate, x).relative(gate.getClockWise(), z);
    }

    /** The first free block above the ground of a column. */
    static BlockPos ground(ServerLevel level, BlockPos column) {
        BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
        // not on top of a tree or a loose stone: the camp clears those first
        while (p.getY() > level.getMinY()) {
            BlockState under = level.getBlockState(p.below());
            if (!(under.getBlock() instanceof RockBlock)
                    && !(under.is(net.minecraft.tags.BlockTags.LOGS) && ChopWoodGoal.naturalTrunk(level, trunkFoot(level, p.below())))) break;
            p = p.below();
            while (level.getBlockState(p.below()).isAir() && p.getY() > level.getMinY()) p = p.below();
        }
        return p;
    }

    private static BlockPos trunkFoot(ServerLevel level, BlockPos log) {
        for (int i = 0; i < 40 && level.getBlockState(log.below()).is(level.getBlockState(log).getBlock()); i++) log = log.below();
        return log;
    }

    private static int hash(BlockPos p) {
        return (int) (Mth.getSeed(p) >>> 20) & 0x7fffffff;
    }

    /** Field stone: mostly cobble, some moss, a little bare stone and andesite. */
    static BlockState stone(BlockPos p) {
        int h = hash(p) % 20;
        return (h < 10 ? Blocks.COBBLESTONE : h < 15 ? Blocks.MOSSY_COBBLESTONE : h < 18 ? Blocks.ANDESITE : Blocks.STONE).defaultBlockState();
    }

    private static BlockState log(boolean spruce, Direction.Axis axis) {
        return (spruce ? Blocks.SPRUCE_LOG : Blocks.OAK_LOG).defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
    }

    private static BlockState roof(boolean spruce, Direction up) {
        return Mechanical.BARK_ROOFS.get(spruce ? "spruce" : "oak").get().defaultBlockState().setValue(BarkRoofBlock.FACING, up);
    }

    /**
     * The top of a gable wall under the roof line: a mud-brick step rising toward {@code up}. A bark roof piece is only a thin
     * sloped board with open air under it, so a row of them over the gable leaves a see-through triangle in every block
     * (into the house, and out under the overhang); the step fills that triangle. The overhang in front hides it.
     */
    private static BlockState gableTop(Direction up) {
        return Blocks.MUD_BRICK_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, up);
    }

    private static void put(List<Placement> out, BlockPos p, BlockState s) {
        out.add(new Placement(p.immutable(), s));
    }

    /** Where the two houses stand, camp-local (their families' homes). */
    static final int[][] HOUSES = {{0, 16}, {0, -16}};

    /**
     * The whole stage as the camp builds it, in order: the Fire Pit first (its north-west part stands for all four, which
     * go in together, Settlements.place), the outer wall, the houses, the storehouse, the craft spots and the paths.
     */
    static List<Placement> village(ServerLevel level, BlockPos c, Direction gate, DyeColor banner) {
        List<Placement> out = fireFirst(c, gate);
        out.addAll(outerWall(level, c, gate, banner, WALL_R));
        Direction front = gate.getCounterClockWise();
        for (int i = 0; i < HOUSES.length; i++) out.addAll(house(level, at(c, gate, HOUSES[i][0], HOUSES[i][1]), front, i == 1));
        out.addAll(storehouse(level, at(c, gate, -16, 0), gate));
        out.addAll(hideWorks(level, at(c, gate, -11, 11), Direction.EAST));
        out.addAll(knapping(level, at(c, gate, -11, -11), Direction.SOUTH));
        out.addAll(path(level, c, gate, 2, WALL_R + 7));
        return out;
    }

    /**
     * Stage 4 of a worldgen Tribe Village (it has its houses and stores already): the Fire Pit, and an outer wall outside its
     * palisade, its gate on the side nearest the village's own, with a path out through it.
     */
    static List<Placement> aroundVillage(ServerLevel level, BlockPos c, Direction gate, DyeColor banner) {
        List<Placement> out = fireFirst(c, gate);
        out.addAll(outerWall(level, c, gate, banner, VILLAGE_R));
        out.addAll(path(level, c, gate, VILLAGE_R - 4, VILLAGE_R + 7));
        return out;
    }

    /** The Fire Pit's pieces, its north-west part first (it stands for all four), without the air and the other parts. */
    private static List<Placement> fireFirst(BlockPos c, Direction gate) {
        List<Placement> pit = firePit(c, gate);
        pit.removeIf(p -> p.state().isAir() || p.state().getBlock() instanceof FirePitBlock && p.state().getValue(FirePitBlock.PART) != 0);
        pit.sort((x, y) -> Boolean.compare(!(x.state().getBlock() instanceof FirePitBlock), !(y.state().getBlock() instanceof FirePitBlock)));
        return pit;
    }

    /** Part {@code part} of the Fire Pit whose north-west part is at {@code corner}. */
    static BlockPos pitPart(BlockPos corner, int part) {
        return corner.offset(part & 1, 0, part >> 1);
    }

    // ---- 1. the Fire Pit in place of the campfire ----

    /** The campfire and its ring of loose stones go; a lit Fire Pit (2x2, firewood stacked on it) fills camp-local 0..1, 0..1. */
    static List<Placement> firePit(BlockPos c, Direction gate) {
        List<Placement> out = new ArrayList<>();
        for (int[] o : RING) put(out, at(c, gate, o[0], o[1]), Blocks.AIR.defaultBlockState());
        BlockPos[] four = {at(c, gate, 0, 0), at(c, gate, 1, 0), at(c, gate, 0, 1), at(c, gate, 1, 1)};
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        for (BlockPos p : four) {
            minX = Math.min(minX, p.getX());
            minZ = Math.min(minZ, p.getZ());
        }
        BlockState pit = FirePit.FIRE_PIT.get().defaultBlockState().setValue(FirePitBlock.LIT, true).setValue(FirePitBlock.FUEL, 3);
        for (BlockPos p : four) put(out, p, pit.setValue(FirePitBlock.PART, (p.getX() - minX) + 2 * (p.getZ() - minZ)));
        // seats round it, the woodpile that feeds it
        Direction right = gate.getClockWise();
        put(out, at(c, gate, -2, 0), log(false, right.getAxis()));
        put(out, at(c, gate, -2, 1), log(false, right.getAxis()));
        put(out, at(c, gate, 0, -2), log(false, gate.getAxis()));
        put(out, at(c, gate, 1, -2), log(false, gate.getAxis()));
        put(out, at(c, gate, -1, 2), Mechanical.FIREWOOD_PILES.get("oak").get().defaultBlockState()
                .setValue(FirewoodPileBlock.LAYERS, FirewoodPileBlock.MAX).setValue(FirewoodPileBlock.AXIS, gate.getAxis()));
        return out;
    }

    // ---- 2. the outer wall, its gate and torches ----

    private static boolean gateGap(int x, int z) {
        return x > 0 && Math.abs(z) <= GATE_HALF;
    }

    private static boolean tower(int x, int z, int R) {
        return (x == R || x == R - 1) && Math.abs(z) >= 2 && Math.abs(z) <= 3;
    }

    private static boolean wallCell(int x, int z, int R) {
        return Math.abs(Math.sqrt(x * x + z * z) - R) < 0.7 && !gateGap(x, z) && !tower(x, z, R);
    }

    /**
     * The outer wall (radius {@code R}): two courses of field stone laid on the ground of each column (so it steps up
     * and down with the land), then heavy upright logs 3-4 high (oak, every few a darker spruce) with sharpened tops. Field
     * stones bedded in the turf along its outer foot, stone buttresses here and there inside. A 3-wide gate between two
     * log towers (2x2, taller than the wall) joined by a double lintel and a breastwork, a bark roof over it, the tribe's
     * banner on the lintel. Torches on the towers and on posts outside the gate, and along the inside face; one burnt out.
     */
    static List<Placement> outerWall(ServerLevel level, BlockPos c, Direction gate, DyeColor banner, int R) {
        List<Placement> out = new ArrayList<>();
        Direction right = gate.getClockWise();
        // torches first, so the buttresses keep clear of them
        List<Placement> torches = new ArrayList<>();
        Set<Long> torchCols = new HashSet<>();
        for (int deg : TORCHES) {
            double a = Math.toRadians(deg), cx = Math.cos(a), cz = Math.sin(a);
            int ox = Math.abs(cx) >= Math.abs(cz) ? (int) Math.signum(cx) : 0, oz = ox == 0 ? (int) Math.signum(cz) : 0;
            for (double r = R - 0.6; r > R - 2.5; r -= 0.25) {
                int x = (int) Math.round(r * cx), z = (int) Math.round(r * cz);
                if (wallCell(x, z, R) || !wallCell(x + ox, z + oz, R)) continue;
                BlockPos w = ground(level, at(c, gate, x + ox, z + oz));
                Direction in = ox != 0 ? (ox > 0 ? gate.getOpposite() : gate) : (oz > 0 ? right.getOpposite() : right);
                BlockPos p = at(c, gate, x, z).atY(w.getY() + 3);
                BlockState t = deg == UNLIT_AT ? Mechanical.UNLIT_WALL_TORCH.get().defaultBlockState().setValue(WallTorchBlock.FACING, in)
                        : Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, in);
                put(torches, p, t);
                torchCols.add(BlockPos.asLong(x, 0, z));
                break;
            }
        }
        for (int x = -R - 2; x <= R + 2; x++) {
            for (int z = -R - 2; z <= R + 2; z++) {
                double d = Math.sqrt(x * x + z * z);
                BlockPos col = at(c, gate, x, z), g = ground(level, col);
                int h = hash(col);
                if (wallCell(x, z, R)) {
                    put(out, g, stone(g));
                    put(out, g.above(), stone(g.above()));
                    boolean spruce = h % 5 == 0;
                    int logs = 3 + (h % 7 < 3 ? 1 : 0) + (h % 11 == 0 ? 1 : 0); // ragged: 3 to 5 logs
                    for (int i = 0; i < logs; i++) put(out, g.above(2 + i), log(spruce, Direction.Axis.Y));
                    put(out, g.above(2 + logs), (spruce ? People.SHARPENED_SPRUCE_LOG : People.SHARPENED_OAK_LOG).get().defaultBlockState());
                } else if (d >= R + 0.7 && d < R + 1.8 && !(x > 0 && Math.abs(z) <= 3)) {
                    // the foundation's spread: stones bedded in the turf, a loose one lying on top here and there
                    if (h % 3 != 0) put(out, g.below(), h % 7 == 0 ? Blocks.GRAVEL.defaultBlockState() : stone(g));
                    if (h % 5 == 1) put(out, g, Mechanical.LOOSE_STONE.get().defaultBlockState().setValue(RockBlock.SIZE, 1 + h % 3));
                } else if (d >= R - 1.7 && d < R - 0.7 && h % 13 == 0 && !torchCols.contains(BlockPos.asLong(x, 0, z)) && !(x > 0 && Math.abs(z) <= 4)) {
                    put(out, g, stone(g)); // a buttress
                    put(out, g.above(), stone(g.above()));
                }
            }
        }
        // the gate towers: field stone, then logs up to a common top over the highest ground there
        int G = Integer.MIN_VALUE;
        for (int x = R - 1; x <= R; x++) for (int z = -3; z <= 3; z++) G = Math.max(G, ground(level, at(c, gate, x, z)).getY());
        for (int x = R - 1; x <= R; x++) {
            for (int z = -3; z <= 3; z++) {
                BlockPos g = ground(level, at(c, gate, x, z));
                if (tower(x, z, R)) {
                    put(out, g, stone(g));
                    put(out, g.above(), stone(g.above()));
                    for (int y = g.getY() + 2; y <= G + 8; y++) put(out, g.atY(y), log(hash(g) % 3 == 0, Direction.Axis.Y));
                    // a pointed bark cap over each tower: four corner pieces peaking over its middle
                    Direction xIn = x == R ? gate.getOpposite() : gate, zIn = Math.abs(z) == 3 ? (z > 0 ? right.getOpposite() : right) : (z > 0 ? right : right.getOpposite());
                    put(out, g.atY(G + 9), roof(false, zIn).setValue(BarkRoofBlock.SHAPE, zIn.getCounterClockWise() == xIn
                            ? net.minecraft.world.level.block.state.properties.StairsShape.OUTER_LEFT : net.minecraft.world.level.block.state.properties.StairsShape.OUTER_RIGHT));
                } else {
                    put(out, g.below(), com.mechanical.TrampledPaths.TRODDEN_PATH.get().defaultBlockState()); // trodden through the gate
                    put(out, g.atY(G + 5), log(x == R, right.getAxis())); // the double lintel
                    if (x == R) { // a breastwork over the gate
                        put(out, g.atY(G + 6), log(false, Direction.Axis.Y));
                        put(out, g.atY(G + 7), People.SHARPENED_OAK_LOG.get().defaultBlockState());
                    }
                }
            }
        }
        // a bark roof over the inner half of the gate, between the towers
        for (int z = -GATE_HALF; z <= GATE_HALF; z++) {
            put(out, at(c, gate, R - 1, z).atY(G + 6), roof(false, gate));
            put(out, at(c, gate, R - 2, z).atY(G + 5), roof(false, gate));
        }
        put(out, at(c, gate, R + 1, 0).atY(G + 5), Blocks.WALL_BANNER.pick(banner).defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, gate));
        // torches on the towers, outside and in
        for (int side = -1; side <= 1; side += 2) {
            put(out, at(c, gate, R + 1, 2 * side).atY(G + 3), Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, gate));
            put(out, at(c, gate, R - 2, 3 * side).atY(G + 3), Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, gate.getOpposite()));
            // torch posts out by the path
            BlockPos post = ground(level, at(c, gate, R + 4, 3 * side));
            put(out, post, Blocks.STRIPPED_OAK_LOG.defaultBlockState());
            put(out, post.above(), Blocks.STRIPPED_OAK_LOG.defaultBlockState());
            put(out, post.above(2), Blocks.TORCH.defaultBlockState());
        }
        out.addAll(torches);
        return out;
    }

    /** A trodden path 3 wide from outside the outer gate to the Fire Pit (only over turf, never under a build). */
    static List<Placement> path(ServerLevel level, BlockPos c, Direction gate, int from, int to) {
        List<Placement> out = new ArrayList<>();
        for (int x = from; x <= to; x++) {
            for (int z = -1; z <= 1; z++) {
                BlockPos g = ground(level, at(c, gate, x, z)).below();
                if (!level.getBlockState(g).is(Blocks.GRASS_BLOCK)) continue;
                boolean edge = Math.abs(z) == 1 && hash(g) % 3 == 0;
                put(out, g, (edge ? com.mechanical.TrampledPaths.WORN_GRASS : com.mechanical.TrampledPaths.TRODDEN_PATH).get().defaultBlockState());
            }
        }
        // worn ground round the Fire Pit
        for (int x = -3; x <= 4 && from <= 2; x++) {
            for (int z = -3; z <= 4; z++) {
                BlockPos g = ground(level, at(c, gate, x, z)).below();
                if (level.getBlockState(g).is(Blocks.GRASS_BLOCK) && hash(g) % 3 != 0)
                    put(out, g, com.mechanical.TrampledPaths.WORN_GRASS.get().defaultBlockState());
            }
        }
        return out;
    }

    // ---- 3. a house ----

    /**
     * A family house, 9 long and 7 deep (inside 7 by 5), its long side toward {@code front}, the door in the gable end to
     * the right of that (front.getClockWise()). Built as a Stone Age tribe would: a footing of field stone laid unevenly,
     * one course of lashed-pole wall on the long sides (upright posts between wattle and daub and packed mud), the gables
     * rising under the roof, and a low roof of one material (reed thatch; the spruce house turf) in stairs from an eave of
     * slabs on the ground, hipped at the gable ends, a ridge capped with turf (thatch on the turf house), the ridge pole
     * sticking out of each end under a thin cross pole. A smoke hole in the ridge over the hearth with soot round it, no
     * chimney. The doorway is a low gap between two posts with a hide rolled up over it, no door. Inside: a hearth ringed with stones, two furred straw beds, a rug, jars, a
     * rack of drying meat and some firewood. Its floor is the highest ground under it; stone and earth make up the rest.
     */
    static List<Placement> house(ServerLevel level, BlockPos m, Direction front, boolean spruce) {
        List<Placement> out = new ArrayList<>();
        Direction side = front.getClockWise();
        int F = Integer.MIN_VALUE;
        for (int a = -3; a <= 3; a++) for (int b = -4; b <= 4; b++) F = Math.max(F, ground(level, m.relative(front, a).relative(side, b)).getY());
        int smoke = -1; // the smoke hole's spot along the ridge, over the hearth
        for (int a = -3; a <= 3; a++) {
            for (int b = -4; b <= 4; b++) {
                BlockPos col = m.relative(front, a).relative(side, b);
                int g = ground(level, col).getY();
                boolean wall = Math.abs(a) == 3 || Math.abs(b) == 4, door = a == 0 && b == 4; // the door in the gable end on the right
                boolean ring = !wall && (a == 0 && Math.abs(b - smoke) == 1 || Math.abs(a) == 1 && b == smoke); // the hearth's stones
                for (int y = g; y < F - 1; y++) put(out, col.atY(y), wall ? stone(col.atY(y)) : Blocks.DIRT.defaultBlockState());
                if (!wall || door) put(out, col.atY(F - 1), ring ? stone(col.atY(F - 1)) : hash(col) % 4 == 0 ? Blocks.ROOTED_DIRT.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState());
                else if (g < F) put(out, col.atY(F - 1), stone(col.atY(F - 1)));
                if (wall) houseWall(out, col, F, a, b, front, side, spruce);
            }
        }
        // the roof: one material per house. The oak house is reed thatch in stairs on an eave of slabs; the spruce house is
        // cut sod (thin Turf Roof slopes, mud-brick steps in the gable edge). Both step up from the ground, hipped at the
        // gable ends. The eave is deliberate: the back run is shorter at the far end and longer at the door end, and a
        // patched stretch on the front is a stair thick.
        for (int a = -4; a <= 4; a++) {
            for (int b = -5; b <= 5; b++) {
                BlockPos col = m.relative(front, a).relative(side, b);
                int x = Math.abs(a), ab = Math.abs(b);
                Direction up = a > 0 ? front.getOpposite() : front;
                if (x == 0) {
                    if (ab == 5) put(out, col.atY(F + 3), log(spruce, side.getAxis())); // the ridge pole's end
                    else if (b != smoke) {
                        put(out, col.atY(F + 3), (spruce ? com.mechanical.EarthBlocks.TURF : com.mechanical.EarthBlocks.REED_THATCH).get().defaultBlockState());
                        if (!spruce) put(out, col.atY(F + 4), com.mechanical.EarthBlocks.TURF_SLAB.get().defaultBlockState());
                    }
                    continue;
                }
                if (spruce && ab == 5) continue; // a thin sod slope has no end-on look: the sod house stops at its stepped gable
                int y = ab == 5 ? F + 3 - x : F + 4 - x; // the hipped end sits one step lower
                if (x == 4) {
                    boolean run = a > 0 ? ab <= 4 : b >= -2; // the back eave starts late at the far end and runs on past the gable at the door end
                    if (!run) continue;
                    boolean patch = a > 0 && (b == 1 || b == 2);
                    put(out, col.atY(F), spruce ? roofStairs(true, up, ab == 4) : patch ? roofStairs(false, up, false) : roofSlab(false));
                } else if (y >= F && y <= F + 3) put(out, col.atY(y), roofStairs(spruce, up, ab == 4));
                else continue;
                if (y == F || x == 4) for (int yy = ground(level, col).getY(); yy < F; yy++) put(out, col.atY(yy), Blocks.COARSE_DIRT.defaultBlockState()); // the eave rests on the ground
            }
        }
        // the ridge pole runs out past each gable with one thin pole lashed upright on its end (several fence posts read as
        // horns, and a true X of poles cannot be built from blocks without floating pieces)
        for (int e = -1; e <= 1; e += 2) {
            BlockPos end = m.relative(side, 6 * e).atY(F + 3);
            put(out, end, log(spruce, side.getAxis()));
            put(out, end.above(), fence(spruce));
        }
        // the door: a hide hung in the opening
        BlockPos door = m.relative(side, 4).atY(F);
        put(out, door, People.HIDE_FLAP.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, side).setValue(HideFlapBlock.LOWER, true));
        put(out, door.above(), People.HIDE_FLAP.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, side));
        // inside
        BlockPos fl = m.atY(F);
        put(out, fl.relative(side, smoke), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        // soot on the roof underside round the smoke hole: thickest over the fire, thinning out to the slopes
        for (int da = -2; da <= 2; da++) {
            for (int db = -3; db <= 3; db++) {
                int d = Math.abs(da) + Math.abs(db) / 2;
                if (d > 3 || da == 0 && db == 0 || Math.abs(da) == 2 && Math.abs(db) > 2) continue;
                BlockPos at = fl.relative(front, da).relative(side, smoke + db).atY(Math.abs(da) == 2 ? F + 1 : F + 2); // just under the roof there
                if (d > 1 && hash(at) % 6 == 0) continue;
                put(out, at, Mechanical.SOOT.get().defaultBlockState().setValue(MultifaceBlock.getFaceProperty(Direction.UP), true).setValue(SootBlock.STAGE, d <= 1 ? 3 : d == 2 ? 2 : 1));
            }
        }
        bed(out, fl.relative(front, -1).relative(side, 3), front.getOpposite());
        bed(out, fl.relative(front, -1).relative(side, 1), front.getOpposite());
        put(out, fl.relative(front, -2).relative(side, 2), com.mechanical.Pottery.STORAGE_JAR.get().defaultBlockState());
        put(out, fl.relative(front, -2).relative(side, -3), com.mechanical.Pottery.STORAGE_JAR.get().defaultBlockState());
        put(out, fl.relative(front, 1).relative(side, 2), Mechanical.WOLF_RUG.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, side));
        put(out, fl.relative(front, -2).relative(side, -2), Mechanical.DRYING_RACK.get().defaultBlockState()
                .setValue(DryingRackBlock.FACING, front).setValue(DryingRackBlock.HIDE, DryingRackBlock.MEAT));
        put(out, fl.relative(front, 2).relative(side, -3), Mechanical.FIREWOOD_PILES.get(spruce ? "spruce" : "oak").get().defaultBlockState()
                .setValue(FirewoodPileBlock.LAYERS, 6).setValue(FirewoodPileBlock.AXIS, front.getAxis()));
        put(out, fl.relative(front, 1).relative(side, -2), Blocks.CARPET.pick(DyeColor.BROWN).defaultBlockState());
        put(out, fl.relative(side, 5).below(), com.mechanical.TrampledPaths.WORN_GRASS.get().defaultBlockState()); // the doorstep, worn
        return out;
    }

    /**
     * One column of a house wall: field-stone footing, lashed posts and daub between. The long walls are one course
     * (the roof starts on them), the gables rise under the roof; a hide hangs in the doorway.
     */
    private static void houseWall(List<Placement> out, BlockPos col, int F, int a, int b, Direction front, Direction side, boolean spruce) {
        int x = Math.abs(a), ab = Math.abs(b);
        boolean door = a == 0 && b == 4, gable = ab == 4;
        boolean post = x == 3 && ab == 4 || gable && x == 1 || x == 3 && (b == -1 || b == 2);
        int top = x == 3 ? 0 : !gable ? 0 : x == 2 || x == 1 ? 1 : 2;
        if (door) {
            put(out, col.atY(F + 2), log(spruce, front.getAxis())); // the pole the hide hangs from
            return;
        }
        for (int h = 0; h <= top; h++) {
            BlockPos p = col.atY(F + h);
            put(out, p, post ? log(spruce, Direction.Axis.Y) : h == 0 ? (hash(col) % 5 < 3 ? stone(p) : daub(p)) : hash(p) % 9 == 0 ? stone(p) : daub(p));
        }
        if (gable && x == 1) put(out, col.atY(F + 2), log(spruce, front.getAxis())); // the beam over the posts beside the doorway
    }

    /** Lashed-pole wall between the posts: mostly daub, some packed mud. */
    private static BlockState daub(BlockPos p) {
        int h = hash(p) % 10;
        return (h < 6 ? com.mechanical.EarthBlocks.WATTLE_AND_DAUB.get() : Blocks.PACKED_MUD).defaultBlockState();
    }

    private static BlockState fence(boolean spruce) {
        return (spruce ? Blocks.SPRUCE_FENCE : Blocks.OAK_FENCE).defaultBlockState();
    }

    /** Thatch stairs, or for sod the thin Turf Roof slope (in the gable edge a mud-brick step, which closes the triangle under the slope). */
    private static BlockState roofStairs(boolean sod, Direction up, boolean gableEdge) {
        if (sod && gableEdge) return Blocks.MUD_BRICK_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, up);
        if (sod) return com.mechanical.EarthBlocks.TURF_ROOF.get().defaultBlockState().setValue(BarkRoofBlock.FACING, up);
        return com.mechanical.EarthBlocks.REED_THATCH_STAIRS.get().defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, up);
    }

    private static BlockState roofSlab(boolean turf) {
        return (turf ? com.mechanical.EarthBlocks.TURF_SLAB.get() : com.mechanical.EarthBlocks.REED_THATCH_SLAB.get()).defaultBlockState();
    }

    /** A furred straw bed, its foot at {@code foot}, the head toward {@code toward}. */
    private static void bed(List<Placement> out, BlockPos foot, Direction toward) {
        BlockState s = Mechanical.FURRED_STRAW_BED.get().defaultBlockState().setValue(AbstractBedBlock.FACING, toward);
        put(out, foot, s.setValue(AbstractBedBlock.PART, BedPart.FOOT));
        put(out, foot.relative(toward), s.setValue(AbstractBedBlock.PART, BedPart.HEAD));
    }

    // ---- 4. the storehouse ----

    /**
     * A raised storehouse, 5 by 5, its door toward {@code front}: a floor of logs on short log posts standing on stone
     * pads (dry, out of reach of mice), log walls, a bark gable roof with a thatch ridge, a ladder to the door. Inside:
     * barrels, jars and hay; under the floor, firewood stacked between the posts.
     */
    static List<Placement> storehouse(ServerLevel level, BlockPos m, Direction front) {
        List<Placement> out = new ArrayList<>();
        Direction side = front.getClockWise();
        int G = Integer.MIN_VALUE;
        for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) G = Math.max(G, ground(level, m.relative(front, a).relative(side, b)).getY());
        BlockState firewood = Mechanical.FIREWOOD_PILES.get("oak").get().defaultBlockState().setValue(FirewoodPileBlock.LAYERS, FirewoodPileBlock.MAX);
        for (int a = -2; a <= 2; a++) {
            for (int b = -2; b <= 2; b++) {
                BlockPos col = m.relative(front, a).relative(side, b);
                int g = ground(level, col).getY();
                boolean post = (Math.abs(a) == 2 || a == 0) && (Math.abs(b) == 2 || b == 0) && !(a == 0 && b == 0);
                boolean wall = Math.abs(a) == 2 || Math.abs(b) == 2, corner = Math.abs(a) == 2 && Math.abs(b) == 2;
                if (post) {
                    for (int y = g; y <= G; y++) put(out, col.atY(y), stone(col.atY(y))); // the stone pad
                    put(out, col.atY(G + 1), log(false, Direction.Axis.Y));
                } else if (wall && a != 2) { // firewood stacked under the floor, the front left open
                    if (g <= G) put(out, col.atY(G), firewood.setValue(FirewoodPileBlock.AXIS, Math.abs(b) == 2 ? side.getAxis() : front.getAxis()));
                    if (g <= G) put(out, col.atY(G + 1), firewood.setValue(FirewoodPileBlock.AXIS, Math.abs(b) == 2 ? side.getAxis() : front.getAxis()));
                }
                put(out, col.atY(G + 2), log(false, side.getAxis())); // the floor
                if (corner) for (int h = 3; h <= 4; h++) put(out, col.atY(G + h), log(false, Direction.Axis.Y));
                else if (wall && !(a == 2 && b == 0)) for (int h = 3; h <= 4; h++) put(out, col.atY(G + h), log(false, Math.abs(a) == 2 ? side.getAxis() : front.getAxis()));
            }
        }
        for (int a = -3; a <= 3; a++) {
            for (int b = -3; b <= 3; b++) {
                BlockPos col = m.relative(front, a).relative(side, b);
                int hr = G + 4 + (3 - Math.abs(a));
                put(out, col.atY(hr), a == 0 ? Blocks.HAY_BLOCK.defaultBlockState() : Math.abs(b) == 2 && Math.abs(a) <= 2 ? gableTop(a > 0 ? front.getOpposite() : front)
                        : roof(false, a > 0 ? front.getOpposite() : front));
                if (Math.abs(b) == 2 && Math.abs(a) <= 1) for (int y = G + 5; y < hr; y++) put(out, col.atY(y), Blocks.MUD_BRICKS.defaultBlockState());
            }
        }
        BlockPos fl = m.atY(G + 3);
        put(out, fl.relative(front, -1).relative(side, -1), Blocks.BARREL.defaultBlockState());
        put(out, fl.relative(front, -1), Blocks.HAY_BLOCK.defaultBlockState());
        put(out, fl.relative(front, -1).relative(side, 1), Blocks.BARREL.defaultBlockState());
        put(out, fl.relative(side, -1), com.mechanical.Pottery.STORAGE_JAR.get().defaultBlockState());
        put(out, fl.relative(side, 1), com.mechanical.Pottery.STORAGE_JAR.get().defaultBlockState());
        put(out, fl.relative(front, 1).relative(side, 1), Blocks.HAY_BLOCK.defaultBlockState());
        for (int h = 0; h <= 2; h++) put(out, m.relative(front, 3).atY(G + h), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, front));
        return out;
    }

    // ---- 5. craft spots ----

    /**
     * Hide work, facing {@code front}: two tall drying racks (hides drying and dry, a bear pelt), a stretching hoop with a
     * beaver pelt, a leatherworking bench and a scraping log with a hide over it, on trampled, bark-strewn ground.
     */
    static List<Placement> hideWorks(ServerLevel level, BlockPos m, Direction front) {
        List<Placement> out = new ArrayList<>();
        Direction side = front.getClockWise();
        for (int a = -2; a <= 2; a++) {
            for (int b = -3; b <= 3; b++) {
                BlockPos g = ground(level, m.relative(front, a).relative(side, b)).below();
                int h = hash(g);
                if (a * a + b * b <= 9 && h % 3 != 0) put(out, g, h % 4 == 0 ? Blocks.COARSE_DIRT.defaultBlockState() : com.mechanical.TrampledPaths.WORN_GRASS.get().defaultBlockState());
            }
        }
        BlockState rack = Mechanical.DRYING_RACK.get().defaultBlockState().setValue(DryingRackBlock.FACING, front);
        BlockPos r1 = ground(level, m.relative(front, -1).relative(side, -2)), r2 = ground(level, m.relative(front, -1).relative(side, 1));
        put(out, r1, rack.setValue(DryingRackBlock.PART, DryingRackBlock.Part.LOWER).setValue(DryingRackBlock.HIDE, 2).setValue(DryingRackBlock.HIDE2, 1));
        put(out, r1.above(), rack.setValue(DryingRackBlock.PART, DryingRackBlock.Part.UPPER).setValue(DryingRackBlock.HIDE, 1).setValue(DryingRackBlock.HIDE2, 2));
        put(out, r2, rack.setValue(DryingRackBlock.PART, DryingRackBlock.Part.LOWER).setValue(DryingRackBlock.HIDE, DryingRackBlock.BEAR_WET));
        put(out, r2.above(), rack.setValue(DryingRackBlock.PART, DryingRackBlock.Part.UPPER).setValue(DryingRackBlock.HIDE, DryingRackBlock.BEAR_WET));
        put(out, ground(level, m.relative(front, 1).relative(side, 3)), RiverFauna.PELT_HOOP.get().defaultBlockState()
                .setValue(PeltHoopBlock.FACING, front).setValue(PeltHoopBlock.PELT, PeltHoopBlock.Pelt.BEAVER));
        put(out, ground(level, m.relative(front, 1).relative(side, -2)), Mechanical.LEATHERWORKING_BENCH.get().defaultBlockState());
        BlockPos log = ground(level, m.relative(front, 1));
        put(out, log, log(false, side.getAxis()));
        put(out, log.above(), Blocks.CARPET.pick(DyeColor.BROWN).defaultBlockState());
        put(out, ground(level, m.relative(front, 2).relative(side, -1)), Mechanical.TWIGS.get().defaultBlockState());
        return out;
    }

    /**
     * A knapping place, facing {@code front}: the tool station, a stump to sit on, a work log, gravel and flakes of stone
     * strewn about.
     */
    static List<Placement> knapping(ServerLevel level, BlockPos m, Direction front) {
        List<Placement> out = new ArrayList<>();
        Direction side = front.getClockWise();
        for (int a = -2; a <= 2; a++) {
            for (int b = -2; b <= 2; b++) {
                BlockPos g = ground(level, m.relative(front, a).relative(side, b)).below();
                int h = hash(g);
                if (a * a + b * b <= 5 && h % 3 != 0) put(out, g, h % 2 == 0 ? Blocks.GRAVEL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState());
            }
        }
        put(out, ground(level, m), Mechanical.TOOL_STATION.get().defaultBlockState());
        put(out, ground(level, m.relative(front, 1)), Mechanical.STUMPS.get("oak").get().defaultBlockState());
        put(out, ground(level, m.relative(side, 2)), log(false, front.getAxis()));
        int[][] stones = {{-1, -1, 3}, {1, -2, 1}, {-2, 1, 2}, {2, 1, 1}, {0, -2, 2}, {-1, 2, 1}};
        for (int[] s : stones) put(out, ground(level, m.relative(front, s[0]).relative(side, s[1])),
                Mechanical.LOOSE_STONE.get().defaultBlockState().setValue(RockBlock.SIZE, s[2]));
        return out;
    }
}
