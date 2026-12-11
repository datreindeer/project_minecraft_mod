package com.mechanical.worldgen;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.RockBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Builds the roadside ruins ({@link WardRoadside}): every piece stands on its own column's ground, so they follow the land
 * with no terraces or banks; the trees and plants come back over them in the same chunk's later steps.
 */
final class RoadsideRuins {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** Builds a site; worldgen skips ground that is not dry and gentle. Returns its middle (at the ground), or null if skipped. */
    static @Nullable BlockPos build(WorldGenLevel level, WardRoadside.Site s, boolean worldgen) {
        BlockPos c = PeopleFeatures.ground(level, s.x(), s.z());
        // the shrine's whole reach (apse, posts, the flags' front) is checked, not just its middle: a cave mouth a few
        // blocks in front of one left a pit with bare earth walls between it and the road. A slope up to 1 in 2 is fine.
        boolean shrine = s.kind() == WardRoadside.Kind.SHRINE;
        if (worldgen && (!StoneAgeFeature.flat(level, c, 6, shrine ? 3 : 2) || !Decor.noStructure(level, c))) return null;
        RandomSource rand = RandomSource.create(s.seed());
        Builder b = new Builder(level, c, s.facing(), rand);
        b.fell(s.kind() == WardRoadside.Kind.SHRINE ? 7 : 10);
        if (s.kind() == WardRoadside.Kind.SHRINE) b.shrine(s.path());
        else b.waystation(s.path());
        return c;
    }

    /** Local coordinates round the middle c: a toward the road (facing), b to its right. */
    static final class Builder {
        final WorldGenLevel level;
        final BlockPos c;
        final Direction f;
        final RandomSource r;

        Builder(WorldGenLevel level, BlockPos c, Direction f, RandomSource r) {
            this.level = level;
            this.c = c;
            this.f = f;
            this.r = r;
        }

        /** The first free block over the ground at a,b. */
        BlockPos at(int a, int b) {
            BlockPos l = Decor.at(c, f, a, 0, b);
            return PeopleFeatures.ground(level, l.getX(), l.getZ());
        }

        /** The block at a,b at height y. */
        BlockPos xy(int a, int b, int y) {
            return Decor.at(c, f, a, 0, b).atY(y);
        }

        void set(BlockPos p, BlockState s) {
            level.setBlock(p, s, Block.UPDATE_CLIENTS);
        }

        boolean wet(BlockPos p) {
            return !level.getFluidState(p).isEmpty();
        }

        boolean free(BlockPos p) {
            BlockState s = level.getBlockState(p);
            return s.isAir() || s.canBeReplaced() && s.getFluidState().isEmpty();
        }

        // ---- shared pieces ----

        /** Takes trees, bushes and plants off the ground within radius (a command in a grown world; in worldgen nothing is there yet). */
        void fell(int radius) {
            for (int a = -radius; a <= radius; a++)
                for (int b = -radius; b <= radius; b++) {
                    BlockPos g = at(a, b);
                    for (int y = 0; y < 14; y++) {
                        BlockPos p = g.above(y);
                        BlockState s = level.getBlockState(p);
                        if (s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES)) Trails.fellTree(level, p);
                        else if (y < 3 && !s.isAir() && s.getFluidState().isEmpty() && s.canBeReplaced()) set(p, AIR);
                    }
                }
        }

        BlockState rubble() {
            return (switch (r.nextInt(10)) {
                case 0, 1, 2 -> Blocks.MOSSY_COBBLESTONE;
                case 3, 4 -> Blocks.COBBLESTONE;
                case 5, 6 -> Blocks.MOSSY_STONE_BRICKS;
                case 7 -> Blocks.CRACKED_STONE_BRICKS;
                default -> Blocks.STONE_BRICKS;
            }).defaultBlockState();
        }

        /** A ragged top for a wall course: a slab, a wall stub, or the block itself. */
        BlockState cap(BlockState block) {
            return switch (r.nextInt(5)) {
                case 0 -> Blocks.MOSSY_STONE_BRICK_SLAB.defaultBlockState();
                case 1 -> Blocks.COBBLESTONE_SLAB.defaultBlockState();
                case 2 -> Blocks.MOSSY_COBBLESTONE_WALL.defaultBlockState();
                default -> block;
            };
        }

        /** A stone fallen from a wall, lying on the ground at a,b: a loose rock, a block half sunk, a slab or a stair on its side. */
        void fallen(int a, int b) {
            BlockPos g = at(a, b);
            if (wet(g) || wet(g.below()) || !level.getBlockState(g.below()).isFaceSturdy(level, g.below(), Direction.UP) || !free(g)) return;
            switch (r.nextInt(7)) {
                case 0, 1 -> set(g, Mechanical.LOOSE_STONE.get().defaultBlockState().setValue(RockBlock.SIZE, 1 + r.nextInt(3)));
                case 2 -> set(g.below(), rubble()); // sunk into the turf
                case 3 -> set(g, Blocks.MOSSY_STONE_BRICK_SLAB.defaultBlockState());
                case 4 -> set(g, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.Plane.HORIZONTAL.getRandomDirection(r)));
                default -> set(g, rubble());
            }
            if (level.getBlockState(g.above()).canBeReplaced()) set(g.above(), AIR);
        }

        /** Replaces the top ground block at a,b (natural ground only), taking off a plant it would leave floating. */
        void pave(int a, int b, BlockState s) {
            BlockPos g = at(a, b), top = g.below();
            if (wet(g) || wet(top) || !StoneAgeFeature.natural(level.getBlockState(top))) return;
            set(top, s);
            BlockState above = level.getBlockState(g);
            if (!above.isAir() && !above.canSurvive(level, g)) set(g, AIR);
        }

        /** Grass, ferns, now and then a flower on the free ground within radius; moss on the tops of built stone. */
        void overgrow(int radius) {
            for (int a = -radius; a <= radius; a++)
                for (int b = -radius; b <= radius; b++) {
                    if (a * a + b * b > radius * radius) continue;
                    BlockPos g = at(a, b);
                    if (!level.getBlockState(g).isAir() || wet(g) || !level.getBlockState(g.above()).isAir()) continue;
                    BlockState top = level.getBlockState(g.below());
                    int n = r.nextInt(100);
                    if (top.is(BlockTags.DIRT) || top.is(Blocks.GRASS_BLOCK)) { // 26.3: minecraft:dirt has no grass
                        BlockState plant = n < 34 ? Blocks.SHORT_GRASS.defaultBlockState() : n < 44 ? Blocks.FERN.defaultBlockState() : n < 47
                                ? (r.nextBoolean() ? Blocks.POPPY : Blocks.OXEYE_DAISY).defaultBlockState() : null;
                        if (plant != null && plant.canSurvive(level, g)) set(g, plant);
                    } else if ((top.is(Blocks.STONE_BRICKS) || top.is(Blocks.MOSSY_STONE_BRICKS) || top.is(Blocks.MOSSY_COBBLESTONE)
                            || top.is(Blocks.CRACKED_STONE_BRICKS) || top.is(Blocks.COBBLESTONE)) && n < 18) {
                        set(g, Blocks.MOSS_CARPET.defaultBlockState());
                    }
                }
        }

        /** A wall column at a,b from the ground up h courses (h 0: only its foot in the turf), founded on solid ground. */
        int wall(int a, int b, int h) {
            BlockPos g = at(a, b);
            if (wet(g)) return g.getY();
            foundation(g.below(), rubble());
            for (int y = 0; y < h; y++) set(g.above(y), y == h - 1 && h > 1 ? cap(rubble()) : rubble());
            return g.getY() + h;
        }

        /** A block founded on solid ground: what lies under it is filled down with rough stone. */
        void foundation(BlockPos p, BlockState s) {
            set(p, s);
            BlockPos q = p.below();
            for (int i = 0; i < 10 && !level.getBlockState(q).isSolid(); i++, q = q.below()) set(q, Blocks.COBBLESTONE.defaultBlockState());
        }

        /** A strand of vine hanging down the face of the block on side `toward` of each air block from top down, up to len. */
        void vine(BlockPos top, Direction toward, int len) {
            for (int i = 0; i < len; i++) {
                BlockPos p = top.below(i);
                BlockPos wall = p.relative(toward);
                if (!level.getBlockState(p).isAir() || !level.getBlockState(wall).isFaceSturdy(level, wall, toward.getOpposite())) return;
                set(p, Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(toward), true));
            }
        }

        /** An old trodden way from the front (a = from) toward the road, len long, half grown over. */
        void path(int from, int len, int b0) {
            int b = b0;
            for (int a = from; a < from + len; a++) {
                if (r.nextInt(4) == 0) b += r.nextInt(3) - 1;
                b = Math.clamp(b, b0 - 1, b0 + 1);
                for (int w = 0; w <= (r.nextInt(3) == 0 ? 1 : 0); w++) {
                    if (r.nextInt(5) < 2) continue;
                    pave(a, b + w, (switch (r.nextInt(5)) {
                        case 0, 1 -> Blocks.COARSE_DIRT;
                        case 2 -> Blocks.GRAVEL;
                        case 3 -> Blocks.ROOTED_DIRT;
                        default -> Blocks.DIRT_PATH;
                    }).defaultBlockState());
                }
            }
        }

        // ---- Pilgrim Shrine ----

        /**
         * A small stone altar facing the road: a worn paving of old flags half grown over, a headless robed statue on its
         * plinth in front of a low ragged apse (fallen on one side, its stones lying in the grass), the altar with the
         * offering bowl and old candles (one wing broken off), the statue's head lying in front, two gate posts (one
         * fallen) and an old path to the road.
         */
        void shrine(int path) {
            int broken = r.nextBoolean() ? 1 : -1; // the side the apse and the altar fell on
            // the old flags, a third grown over
            for (int a = -3; a <= 3; a++)
                for (int b = -3; b <= 3; b++) {
                    if (a * a + b * b > 11 || r.nextInt(10) < 3) continue;
                    pave(a, b, (switch (r.nextInt(12)) {
                        case 0, 1, 2 -> Blocks.STONE_BRICKS;
                        case 3, 4, 5 -> Blocks.MOSSY_STONE_BRICKS;
                        case 6, 7 -> Blocks.CRACKED_STONE_BRICKS;
                        case 8 -> Blocks.MOSSY_COBBLESTONE;
                        case 9 -> Blocks.COBBLESTONE;
                        case 10 -> Blocks.GRAVEL;
                        default -> Blocks.COARSE_DIRT;
                    }).defaultBlockState());
                }
            // the apse behind the statue: tallest at its back, low and fallen on one side
            int[][] apse = {{-4, -1}, {-4, 0}, {-4, 1}, {-3, -2}, {-3, 2}, {-2, -3}, {-2, 3}};
            for (int[] p : apse) {
                boolean fell = Integer.signum(p[1]) == broken;
                int h = p[0] == -4 ? (p[1] == 0 ? 3 : 2 + r.nextInt(2)) : 1 + r.nextInt(2);
                if (fell) h = r.nextInt(2);
                wall(p[0], p[1], h);
            }
            for (int i = 0; i < 4; i++) fallen(-4 + r.nextInt(4), broken * (3 + r.nextInt(2))); // what fell lies outward
            // the statue on its plinth
            BlockPos s = at(-2, 0);
            foundation(s.below(), Blocks.STONE_BRICKS.defaultBlockState());
            set(s, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
            for (int y = 1; y <= 3; y++) set(s.above(y), AIR);
            set(s.above(), WardRoadside.HEADLESS_STATUE.get().defaultBlockState().setValue(Highwatch.Piece.FACING, f)
                    .setValue(Highwatch.Piece.TILT, r.nextInt(5) == 0));
            // a moulding round the plinth's foot, one stone gone
            for (int[] m : new int[][] {{-1, 0}, {-2, -1}, {-2, 1}}) {
                if (Integer.signum(m[1]) == broken && r.nextBoolean()) continue;
                BlockPos q = at(m[0], m[1]);
                if (q.getY() != s.getY() || !free(q)) continue;
                Direction in = m[1] == 0 ? f.getOpposite() : m[1] > 0 ? f.getCounterClockWise() : f.getClockWise();
                set(q, Blocks.MOSSY_STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, in));
            }
            // the altar: a block with the bowl on it, wings of upturned stairs, candles burnt down long ago
            BlockPos al = at(0, 0);
            foundation(al.below(), Blocks.STONE_BRICKS.defaultBlockState());
            set(al, Blocks.STONE_BRICKS.defaultBlockState());
            set(al.above(), WardRoadside.OFFERING_BOWL.get().defaultBlockState().setValue(WardRoadside.OfferingBowl.COINS, r.nextInt(3) > 0));
            set(al.above(2), AIR);
            for (int side : new int[] {-1, 1}) {
                BlockPos w = at(0, side);
                if (side == broken) { // the wing broke off and lies in front
                    fallen(1, side * 2);
                    continue;
                }
                if (!free(w)) continue;
                set(w, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, side > 0 ? f.getCounterClockWise() : f.getClockWise())
                        .setValue(StairBlock.HALF, Half.TOP));
                if (free(w.above())) set(w.above(), Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 1 + r.nextInt(3)));
            }
            // the head lies in the grass in front, away from the broken wing
            BlockPos head = at(1 + r.nextInt(2), -broken * (1 + r.nextInt(2)));
            if (free(head) && !wet(head) && level.getBlockState(head.below()).isFaceSturdy(level, head.below(), Direction.UP))
                set(head, WardRoadside.STATUE_HEAD.get().defaultBlockState().setValue(Highwatch.Piece.FACING, Direction.Plane.HORIZONTAL.getRandomDirection(r))
                        .setValue(Highwatch.Piece.TILT, r.nextBoolean()));
            // two posts where the flags meet the path: one stands, the other lies in pieces
            for (int side : new int[] {-1, 1}) {
                if (side == broken) {
                    wall(3, side * 2, 1);
                    fallen(3, side * 3);
                    fallen(4, side * 2);
                } else {
                    BlockPos top = at(3, side * 2);
                    wall(3, side * 2, 2);
                    BlockPos cap = top.above(2);
                    if (free(cap)) set(cap, Blocks.MOSSY_STONE_BRICK_WALL.defaultBlockState());
                }
            }
            // a strand of vine down the back of the apse
            BlockPos back = at(-4, 0);
            vine(xy(-5, 0, back.getY() + 2), f, 2 + r.nextInt(2));
            path(4, path, 0);
            overgrow(6);
            if (r.nextBoolean()) bush(-3, broken * 3);
        }

        /** A low shrub of leaves (kept: they never decay) growing in the stones. */
        void bush(int a, int b) {
            BlockPos g = at(a, b);
            if (!free(g) || wet(g)) return;
            BlockState leaves = (r.nextBoolean() ? Blocks.OAK_LEAVES : Blocks.BIRCH_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            set(g, leaves);
            if (r.nextBoolean() && free(g.above())) set(g.above(), leaves);
        }

        // ---- Sunken Waystation ----

        /**
         * An old way station beside the road: the stump walls of a small stone house sunk a step into the ground (one wall
         * fallen out, its stones fanned in the grass), a rotten roof beam across the floor, a personal chest in its corner;
         * a well with a broken windlass post, two old mangers, hitching posts, and the milestone at the edge of the yard,
         * toward the road.
         */
        void waystation(int path) {
            // the house: outer walls a -7..-2, b -6..-1; floor one below the turf
            int base = Integer.MAX_VALUE;
            for (int a = -7; a <= -2; a++) for (int b = -6; b <= -1; b++) base = Math.min(base, at(a, b).getY());
            int floor = base - 1;
            for (int a = -7; a <= -2; a++)
                for (int b = -6; b <= -1; b++) {
                    boolean edge = a == -7 || a == -2 || b == -6 || b == -1;
                    BlockPos col = xy(a, b, floor);
                    if (!edge) { // the floor: old flags, moss and earth, cleared up to the open sky
                        foundation(col.below(), (switch (r.nextInt(8)) {
                            case 0, 1 -> Blocks.MOSSY_STONE_BRICKS;
                            case 2 -> Blocks.CRACKED_STONE_BRICKS;
                            case 3, 4 -> Blocks.COARSE_DIRT;
                            case 5 -> Blocks.MOSS_BLOCK;
                            default -> Blocks.ROOTED_DIRT;
                        }).defaultBlockState());
                        for (int y = 0; y < 8; y++) set(col.above(y), AIR);
                        continue;
                    }
                    boolean door = a == -2 && (b == -4 || b == -3);
                    boolean fell = b == -1; // the wall toward the well fell out
                    boolean corner = (a == -7 || a == -2) && (b == -6 || b == -1);
                    int h = door ? 0 : fell ? (corner ? 2 : r.nextInt(2)) : a == -7 ? 2 + r.nextInt(3) : corner ? 3 + r.nextInt(2) : 1 + r.nextInt(3);
                    foundation(col.below(), rubble());
                    for (int y = 0; y <= h; y++) set(col.above(y), y == h && h >= 2 ? cap(rubble()) : rubble());
                    for (int y = h + 1; y < h + 4; y++) if (level.getBlockState(col.above(y)).canBeReplaced()) set(col.above(y), AIR);
                    if (door) { // a worn threshold: a step down from the turf into the room
                        set(col.below(), Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
                        set(col, Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, f));
                        for (int y = 1; y <= 3; y++) set(col.above(y), AIR);
                    }
                }
            // the fallen wall's stones fanned out toward the well
            for (int i = 0; i < 7; i++) fallen(-7 + r.nextInt(6), r.nextInt(3));
            // inside: the roof beam across the floor, rotten boards, the chest in the back corner, a shrub and a cobweb
            Direction across = f.getClockWise();
            for (int b = -5; b <= -2; b++) {
                BlockPos p = xy(-4, b, floor);
                if (b != -2 || r.nextBoolean())
                    set(p, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, across.getAxis()));
            }
            set(xy(-5, -2, floor), Blocks.SPRUCE_SLAB.defaultBlockState());
            set(xy(-3, -5, floor), Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
            // an Ashford Chest: its first look per player rolls chests/ashford plus a Weathered Letter / insignia (WardMemories.stock)
            set(xy(-6, -5, floor), Ashford.ASHFORD_CHEST.get().defaultBlockState().setValue(AshfordChest.FACING, f));
            BlockPos shrub = xy(-3, -2, floor);
            set(shrub, Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
            set(shrub.above(), Blocks.BIRCH_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
            BlockPos web = xy(-6, -2, floor);
            if (level.getBlockState(web).isAir()) set(web, Blocks.COBWEB.defaultBlockState());
            for (int a = -6; a <= -3; a++)
                for (int b = -5; b <= -2; b++) {
                    BlockPos p = xy(a, b, floor);
                    if (level.getBlockState(p).isAir() && level.getBlockState(p.below()).is(BlockTags.DIRT) && r.nextInt(3) == 0)
                        set(p, (r.nextInt(3) == 0 ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState());
                }
            // vines down the outside of the back wall
            for (int b = -6; b <= -1; b++)
                if (r.nextInt(3) == 0) {
                    BlockPos out = xy(-8, b, floor);
                    int top = floor;
                    while (top < floor + 6 && !level.getBlockState(xy(-7, b, top + 1)).isAir()) top++;
                    vine(out.atY(top), f, 1 + r.nextInt(top - floor + 1));
                }
            well(-4, 4);
            // the mangers in front of the house, the hitching posts, the yard trodden long ago
            for (int b = -6; b <= -5; b++) {
                BlockPos m = at(0, b);
                if (free(m) && !wet(m))
                    set(m, WardRoadside.OLD_MANGER.get().defaultBlockState().setValue(Highwatch.Piece.FACING, f).setValue(Highwatch.Piece.TILT, b == -5 && r.nextBoolean()));
            }
            for (int b : new int[] {-6, -3}) {
                BlockPos p = at(2, b);
                if (!free(p) || wet(p)) continue;
                set(p, Blocks.SPRUCE_FENCE.defaultBlockState());
                if (b == -6 && free(p.above())) set(p.above(), Blocks.SPRUCE_FENCE.defaultBlockState());
            }
            for (int a = -1; a <= 3; a++)
                for (int b = -6; b <= 6; b++)
                    if (r.nextInt(5) < 2) pave(a, b, (switch (r.nextInt(5)) {
                        case 0, 1 -> Blocks.COARSE_DIRT;
                        case 2 -> Blocks.GRAVEL;
                        case 3 -> Blocks.MOSS_BLOCK;
                        default -> Blocks.ROOTED_DIRT;
                    }).defaultBlockState());
            // the milestone at the yard's edge, its carving to the road
            BlockPos m = at(4, 1);
            if (!wet(m)) {
                foundation(m.below(), Blocks.COBBLESTONE.defaultBlockState());
                set(m, WardRoadside.OLD_MILESTONE.get().defaultBlockState().setValue(Highwatch.Piece.FACING, f).setValue(Highwatch.Piece.TILT, r.nextInt(4) == 0));
                set(m.above(), AIR);
            }
            path(5, path, 1);
            overgrow(9);
            bush(-1, 5);
            if (r.nextBoolean()) bush(-8, 2);
        }

        /** A round-shouldered well: a ring of stone a course or two over the turf, a deep shaft with water, one windlass post left. */
        void well(int a0, int b0) {
            BlockPos w = at(a0, b0);
            int y = w.getY();
            for (int da = -1; da <= 1; da++)
                for (int db = -1; db <= 1; db++) {
                    BlockPos col = xy(a0 + da, b0 + db, y);
                    if (da == 0 && db == 0) { // the shaft
                        for (int k = 1; k <= 3; k++) set(col.above(k), AIR);
                        for (int k = 0; k <= 5; k++) set(col.below(k), AIR);
                        set(col.below(6), Blocks.WATER.defaultBlockState());
                        set(col.below(7), Blocks.WATER.defaultBlockState());
                        set(col.below(8), Blocks.GRAVEL.defaultBlockState());
                        continue;
                    }
                    for (int k = 1; k <= 8; k++) // the shaft's lining
                        if (!level.getBlockState(col.below(k)).isSolid()) set(col.below(k), Blocks.COBBLESTONE.defaultBlockState());
                    foundation(col.below(), rubble());
                    boolean side = da == 0 || db == 0;
                    set(col, side ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : rubble());
                    if (!side && r.nextInt(3) > 0 && free(col.above())) set(col.above(), Blocks.MOSSY_COBBLESTONE_WALL.defaultBlockState());
                }
            // the windlass: one post stands, the other broke off short; the beam is gone
            BlockPos left = xy(a0, b0 - 1, y + 1), right = xy(a0, b0 + 1, y + 1);
            set(left, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
            set(left.above(), Blocks.SPRUCE_FENCE.defaultBlockState());
            set(right, Blocks.SPRUCE_FENCE.defaultBlockState());
            fallen(a0 + 2, b0);
        }
    }

    private RoadsideRuins() {}
}
