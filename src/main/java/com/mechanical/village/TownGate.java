package com.mechanical.village;

import static com.mechanical.village.TownWall.AIR;
import static com.mechanical.village.TownWall.coping;
import static com.mechanical.village.TownWall.copingSlab;
import static com.mechanical.village.TownWall.copingStair;
import static com.mechanical.village.TownWall.corbel;
import static com.mechanical.village.TownWall.loop;
import static com.mechanical.village.TownWall.round;
import static com.mechanical.village.TownWall.stair;
import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

import java.util.List;

import com.mechanical.capital.CapitalBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A gatehouse in {@link TownWall}, drawn with the field toward -z round the middle of its passage: two round towers under
 * tall cones stand out either side of a pointed arch with a fighting gallery hung over it, a steep slate roof runs behind
 * them along the wall. On either side of the passage a room with its round bay in the tower, stairs up past a second room
 * to the hall over the arch, where the windlass stands and the wall walk passes through.
 */
final class TownGate {
    /** Half the width, the front and the back of the block; the towers' middles (either side of x 0) and radius. */
    private static final int W = 12, FRONT = -5, BACK = 4, TX = 8, TZ = -4, WALK = TownWall.WALK, EAVES = WALK + 4, HEAD = WALK + 10;
    private static final double R = 4.6;
    /** The grille: its line across the passage, half its width, its height. */
    private static final int GRILLE = -3, WAY = 2, HIGH = 6;

    private final TownWall wall;
    private final BlockPos o;
    private final Rotation turn;
    private final Direction out;

    TownGate(TownWall wall, TownWall.Edge e, int floor) {
        this.wall = wall;
        o = new BlockPos(round(e.x(e.len() / 2, 0)), floor, round(e.z(e.len() / 2, 0)));
        out = TownWall.cardinal(e.nx(), e.nz());
        turn = switch (out) {
            case EAST -> Rotation.CLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
    }

    private static boolean tower(int x, int z, double r) {
        return Math.hypot(Math.abs(x) - TX, z - TZ) <= r;
    }

    private static boolean block(int x, int z) {
        return Math.abs(x) <= W && z >= FRONT && z <= BACK;
    }

    /** x, z of the town in the gate's own terms. */
    private BlockPos local(int x, int z) {
        Rotation back = turn == Rotation.CLOCKWISE_90 ? Rotation.COUNTERCLOCKWISE_90 : turn == Rotation.COUNTERCLOCKWISE_90 ? Rotation.CLOCKWISE_90 : turn;
        return new BlockPos(x - o.getX(), 0, z - o.getZ()).rotate(back);
    }

    boolean core(int x, int z) {
        BlockPos p = local(x, z);
        return block(p.getX(), p.getZ()) || tower(p.getX(), p.getZ(), R);
    }

    boolean reaches(int x, int z) {
        BlockPos p = local(x, z);
        return Math.abs(p.getX()) <= W + 4 && p.getZ() >= -12 && p.getZ() <= BACK + 4;
    }

    private BlockPos at(int x, int y, int z) {
        return o.offset(new BlockPos(x, y, z).rotate(turn));
    }

    TownWall.Gate gate() {
        return new TownWall.Gate(at(0, WALK, GRILLE + 1), at(-WAY, 0, GRILLE), turn.rotate(EAST), 2 * WAY + 1, HIGH, o, out);
    }

    private static final int[][] BANNERS = {{-3, 6, FRONT - 1}, {3, 6, FRONT - 1}, {-TX, 10, TZ - 5}, {TX, 10, TZ - 5}};
    private static final int FLAG = HEAD + 17;

    void mark(List<Medieval.Post> posts, List<BlockPos> banners) {
        for (int x : new int[] {-5, 5}) {
            BlockPos p = at(x, 0, TZ - 7);
            posts.add(new Medieval.Post("guard_gate", p.atY(wall.ground.applyAsInt(p.getX(), p.getZ())), out));
        }
        posts.add(new Medieval.Post("gatekeeper", at(-WAY, 0, GRILLE + 2), out)); // on the cobbles just inside the grille, where the street sees him
        for (int[] b : BANNERS) banners.add(at(b[0], b[1], b[2]));
        for (int x : new int[] {-TX, TX}) banners.add(at(x, FLAG, TZ));
    }

    Medieval draw() {
        Medieval m = new Medieval(wall.style).at(o, turn);
        for (int x = -W; x <= W; x++)
            for (int z = TZ - 5; z <= BACK; z++)
                if (tower(x, z, R) || block(x, z)) shell(m, x, z);
        timber(m);
        foot(m);
        for (int side = -1; side <= 1; side += 2) {
            crown(m, side * TX);
            stairs(m, side);
            rooms(m, side);
        }
        roof(m); // over the backs of the towers' heads
        passage(m);
        gallery(m);
        outside(m);
        hall(m);
        return m;
    }

    private void stone(Medieval m, int x, int y, int z) {
        BlockPos p = at(x, y, z);
        m.set(x, y, z, wall.stone(p.getX(), p.getY(), p.getZ(), o.getY()));
    }

    private void paving(Medieval m, int x, int y, int z) {
        BlockPos p = at(x, y, z);
        m.set(x, y, z, wall.paving(p.getX(), p.getY(), p.getZ()));
    }

    /** One column of the masonry: foundation, walls, floors, with the passage and the rooms left open. */
    private void shell(Medieval m, int x, int z) {
        int a = Math.abs(x);
        boolean bay = tower(x, z, R - 2), tower = tower(x, z, R);
        boolean room = bay || a >= 4 && a < W && z >= -2 && z < BACK, hall = bay || a < W && z > FRONT && z <= BACK;
        for (int y = -5; y < (tower ? HEAD : EAVES + 1); y++) {
            boolean open = y >= 0 && (y < WALK - 1 ? room && y != 5 : y >= WALK && hall);
            if (open) m.set(x, y, z, AIR);
            else if (y == 5 && room) m.set(x, y, z, Blocks.SPRUCE_PLANKS.defaultBlockState());
            else if (y == -1 || y == WALK - 1 && hall) paving(m, x, y, z);
            else stone(m, x, y, z);
        }
    }

    /** The pointed way through, five wide and six high, ribbed, with holes to drop things through and the grille hauled up before the windlass. */
    private void passage(Medieval m) {
        for (int z = FRONT; z <= BACK; z++)
            for (int x = -WAY; x <= WAY; x++) {
                int a = Math.abs(x);
                for (int y = 0; y < HIGH; y++) {
                    if (y < 4 || a <= 5 - y) m.set(x, y, z, AIR);
                    if (y >= 4 && a == 6 - y) m.set(x, y, z, copingStair(x > 0 ? EAST : WEST, true));
                }
                if (z == FRONT || z == BACK || z == 0) // the arch's ring, on both faces and a rib between
                    for (int y = 4; y <= HIGH; y++) if (a == 7 - y || y == HIGH && a == 0) m.set(x, y, z, coping());
                BlockPos p = at(x, -1, z);
                m.blocks.put(p, CapitalBlocks.paving(CapitalBlocks.Paving.COBBLE, wall.noise(p.getX(), 5, p.getZ()) < 0.35 ? 1 : 0, p));
            }
        for (int z : new int[] {FRONT, BACK}) // dressed jambs
            for (int y = 0; y <= 4; y++) for (int x : new int[] {-3, 3}) m.set(x, y, z, coping());
        for (int x = -WAY; x <= WAY; x++)
            for (int y = 0; y < 2 * HIGH; y++)
                m.set(x, y, GRILLE, y < HIGH ? AIR : CapitalBlocks.PORTCULLIS.get().defaultBlockState()
                        .setValue(CapitalBlocks.PortcullisBlock.AXIS, Direction.Axis.X).setValue(CapitalBlocks.PortcullisBlock.BOTTOM, y == HIGH));
        for (int[] h : new int[][] {{0, 1}, {-1, 2}, {1, 2}, {0, 3}}) {
            for (int y = HIGH - 1 - Math.abs(h[0]); y < WALK - 1; y++) m.set(h[0], y, h[1], AIR);
            m.block(h[0], WALK - 1, h[1], "iron_trapdoor[half=top,open=false]");
        }
        for (int z : new int[] {FRONT, BACK}) m.set(0, HIGH - 1, z, hanging()); // a lantern under each face's keystone
        for (int x : new int[] {-WAY, WAY}) m.set(x, 3, -1, CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, x < 0 ? EAST : WEST));
    }

    /**
     * On each side a flight along the back wall to the room over the first, and another over it on to the hall; two wide.
     * The first starts by the passage, so does the second: from its head one walks back through the upper room.
     */
    private void stairs(Medieval m, int side) {
        Direction up = side > 0 ? EAST : WEST;
        for (int z = 2; z <= 3; z++) {
            for (int k = 0; k < 6; k++) {
                int x = side * (5 + k);
                for (int y = 0; y < k; y++) stone(m, x, y, z);
                m.set(x, k, z, copingStair(up, false));
                if (k >= 3) m.set(x, 5, z, k == 5 ? copingStair(up, false) : AIR);
            }
            for (int k = 0; k < 5; k++) {
                int x = side * (5 + k);
                if (k > 0) m.set(x, 5 + k, z, copingStair(up.getOpposite(), true));
                m.set(x, 6 + k, z, copingStair(up, false));
                if (k >= 2 && k < 4) m.set(x, WALK - 1, z, AIR);
            }
        }
        for (int k = 2; k < 5; k++) m.block(side * (5 + k), WALK, 1, "spruce_fence"); // a rail round the stairwell
    }

    /** Doors off the passage, loops and windows, and what the rooms hold: the guard room to the right, stores to the left. */
    private void rooms(Medieval m, int side) {
        String facing = side > 0 ? "east" : "west";
        m.block(side * 3, 0, 0, "spruce_door[half=lower,facing=" + facing + "]");
        m.block(side * 3, 1, 0, "spruce_door[half=upper,facing=" + facing + "]");
        for (int y0 : new int[] {3, 7, WALK + 1}) {
            for (int y = y0; y < y0 + (y0 == 7 ? 3 : 2); y++) {
                for (int[] w : new int[][] {{TX, -8, 0, -1}, {W, -4, 1, 0}, {4, -5, -1, 0}}) {
                    if (w[0] == 4 && y0 != 7) continue;
                    Direction f = w[2] == 0 ? NORTH : w[2] * side > 0 ? EAST : WEST;
                    m.set(side * w[0], y, w[1], y0 == WALK + 1 ? CapitalBlocks.WINDOW_LIT.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, f) : loop(f));
                    m.set(side * (w[0] - w[2]), y, w[1] - w[3], AIR);
                }
            }
        }
        Direction in = side > 0 ? WEST : EAST;
        m.set(side * TX, 4, TZ, hanging());
        m.set(side * TX, WALK - 2, TZ, hanging());
        m.set(side * 6, 4, 0, hanging());
        if (side > 0) {
            m.piece(8, 0, -3, "guard_table", NORTH).piece(7, 0, -3, "stool", EAST).piece(9, 0, -3, "stool", WEST);
            m.piece(11, 0, 0, "weapon_rack", in).piece(11, 0, -1, "melee_spear_rack", in).piece(11, 0, 1, "armour", in);
            m.piece(6, 0, -2, "melee_brazier", NORTH).piece(10, 0, -5, "arrow_barrel", NORTH).piece(4, 0, -2, "keg", SOUTH);
            m.piece(11, 6, 0, "melee_arms_chest", in).piece(11, 6, -1, "bolt_stand", in).piece(8, 6, -4, "table", NORTH).piece(7, 6, -4, "stool", EAST).piece(4, 6, -2, "weapon_stand", SOUTH)
                    .piece(5, 6, -2, "melee_shield_wall", SOUTH);
        } else {
            m.piece(-11, 0, 0, "crate", in).piece(-11, 0, -1, "sacks", in).piece(-11, 0, 1, "keg", in).piece(-11, 0, -2, "crate", in);
            m.piece(-8, 0, -5, "hay", SOUTH).piece(-7, 0, -5, "hay", SOUTH).piece(-4, 0, -2, "street_woodpile", SOUTH).piece(-5, 0, -2, "street_woodpile", SOUTH);
            m.piece(-11, 6, 0, "arrow_barrel", in).piece(-11, 6, -1, "arrow_barrel", in).piece(-8, 6, -4, "archery_fletcher_bench", SOUTH).piece(-4, 6, -2, "crate", SOUTH).piece(-5, 6, -2, "archery_bow_rack", SOUTH);
        }
    }

    private static BlockState hanging() {
        return Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true);
    }

    /** The hall over the arch: the walk's doors at its ends, the windlass behind the raised grille, braziers and stones to drop. */
    private void hall(Medieval m) {
        for (int x : new int[] {-W, W})
            for (int z = -1; z <= 0; z++) {
                for (int y = WALK; y < WALK + 3; y++) m.set(x, y, z, AIR);
                m.set(x, WALK + 2, z, copingStair(z < 0 ? NORTH : SOUTH, true));
            }
        m.set(0, WALK, GRILLE + 1, CapitalBlocks.GATE_WINCH.get().defaultBlockState());
        for (int x : new int[] {-3, 3}) m.piece(x, WALK, 3, x < 0 ? "stone_pile" : "crate", NORTH);
        for (int x = -9; x <= 9; x += 6) { // tie beams under the roof
            for (int z = FRONT + 1; z <= BACK; z++) if (!tower(x, z, R) || tower(x, z, R - 2)) m.block(x, EAVES, z, "mechanical:capital_beam[axis=z]");
            m.set(x, EAVES - 1, 0, hanging());
        }
        for (int x : new int[] {-TX, TX}) m.piece(x, WALK, TZ, "melee_brazier", SOUTH);
    }

    /** The gallery between the towers, carried on corbels out over the arch, with gaps in its floor; its door in the hall's front wall. */
    private void gallery(Medieval m) {
        int z = FRONT - 1;
        for (int x = -4; x <= 4; x++) {
            boolean hole = Math.floorMod(x, 2) == 0;
            if (tower(x, z, R)) continue;
            if (!hole) m.set(x, WALK - 3, z, corbel(NORTH));
            if (!hole) stone(m, x, WALK - 2, z);
            for (int y = WALK; y < WALK + 3; y++) m.set(x, y, z, AIR);
            if (hole) m.block(x, WALK - 1, z, "iron_trapdoor[half=top,open=false]");
            else paving(m, x, WALK - 1, z);
        }
        for (int x = -5; x <= 5; x++) {
            if (tower(x, z - 1, R)) continue;
            boolean hole = Math.floorMod(x, 2) == 0;
            m.set(x, WALK - 2, z - 1, hole ? copingStair(SOUTH, true) : corbel(NORTH));
            m.set(x, WALK - 1, z - 1, coping());
            stone(m, x, WALK, z - 1);
            if (hole) {
                stone(m, x, WALK + 1, z - 1);
                m.set(x, WALK + 2, z - 1, copingSlab());
            }
        }
        m.block(0, WALK, FRONT, "spruce_door[half=lower,facing=north]").block(0, WALK + 1, FRONT, "spruce_door[half=upper,facing=north]");
        m.set(0, WALK + 2, FRONT, coping());
        for (int x : new int[] {-2, 2}) for (int y = WALK + 1; y <= WALK + 2; y++) m.set(x, y, FRONT, CapitalBlocks.WINDOW_LIT.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, NORTH));
    }

    /** The hall's wall toward the town: timber and plaster, standing out over the wall below on corbels. */
    private void timber(Medieval m) {
        String beam = "mechanical:capital_beam[axis=", plaster = "mechanical:market_plaster";
        for (int x = -W; x <= W; x++) {
            int a = Math.abs(x), z = BACK + 1;
            boolean post = a % 4 == 0;
            m.set(x, WALK - 2, z, a % 2 == 0 ? corbel(SOUTH) : AIR);
            for (int y = WALK - 1; y <= EAVES + 1; y++)
                m.block(x, y, z, y == WALK - 1 || y == EAVES + 1 ? beam + "x]" : post ? beam + "y]" : y == EAVES ? plaster
                        : a % 4 == 2 && y > WALK && y <= WALK + 2 ? "mechanical:capital_casement_lit[facing=south,half=" + (y == WALK + 1 ? "lower]" : "upper]") : plaster);
            for (int y = WALK; y <= EAVES; y += EAVES - WALK) // braces from post to rail
                if (a % 4 != 2 && !post) m.block(x, y, z, "dark_oak_stairs[half=" + (y == WALK ? "bottom" : "top") + ",facing=" + (Math.floorMod(x, 4) == 1 ? "west" : "east") + "]");
            if (a % 4 != 2 && !post) for (int y = WALK; y <= EAVES; y += EAVES - WALK) m.block(x, y, BACK, plaster);
            if (a == W) for (int y = WALK; y <= EAVES + 1; y++) m.block(x, y, BACK, plaster);
        }
    }

    /** The slate roof along the wall, its gables in timber and plaster over the stone at either end. */
    private void roof(Medieval m) {
        BlockState slate = CapitalBlocks.SLATE.get().defaultBlockState();
        for (int x = -W - 1; x <= W + 1; x++)
            for (int i = 0; i <= 6; i++) {
                int y = EAVES + 1 + i;
                for (int z : new int[] {FRONT - 1 + i, BACK + 2 - i}) {
                    if (tower(x, z, R) || Math.abs(x) > W && z < 0) continue;
                    Direction in = z < 0 ? SOUTH : NORTH;
                    m.set(x, y, z, i == 6 ? slate : stair(CapitalBlocks.SLATE_STAIRS.get(), in, false));
                    if (i == 6) m.set(x, y + 1, z, TownWall.slab(CapitalBlocks.SLATE_SLAB.get(), false));
                    if (Math.abs(x) == W && i > 1) for (int g = EAVES + 1; g < y; g++) m.block(x, g, z, g == EAVES + 1 ? "mechanical:capital_beam[axis=z]" : z % 3 == 0 ? "mechanical:capital_beam[axis=y]" : "mechanical:market_plaster");
                }
            }
    }

    /** A gate tower's head: corbels, a ring of openings, and its cone with the town's flag. */
    private void crown(Medieval m, int tx) {
        for (int x = tx - 6; x <= tx + 6; x++)
            for (int z = TZ - 6; z <= TZ + 6; z++) {
                double d = Math.hypot(x - tx, z - TZ);
                if (d > R + 1 || d <= R - 1) continue;
                Direction f = TownWall.cardinal(x - tx, z - TZ);
                if (d > R) {
                    if (!block(x, z)) m.set(x, WALK - 1, z, copingStair(f.getOpposite(), true));
                    m.set(x, HEAD - 2, z, corbel(f));
                    stone(m, x, HEAD - 1, z);
                }
                double turn = (Math.atan2(z - TZ, x - tx) + Math.PI) / (2 * Math.PI) * 8 + 0.18;
                boolean gap = turn - Math.floor(turn) < 0.36;
                if (d > R) m.set(x, HEAD, z, gap ? AIR : coping());
                else if (z >= 0) for (int y = HEAD - 1; y <= HEAD; y++) stone(m, x, y, z); // closed where the roof runs into it
            }
        TownTower.cone(m, tx, TZ, R + 2.2, HEAD + 1, 2.2);
        m.set(tx, FLAG - 2, TZ, Blocks.DARK_OAK_FENCE.defaultBlockState());
        m.set(tx, FLAG - 1, TZ, Blocks.DARK_OAK_FENCE.defaultBlockState());
        m.block(tx, FLAG, TZ, wall.arms.field().getSerializedName() + "_banner[rotation=0]");
    }

    /** The battered foot round the front, as the wall's. */
    private void foot(Medieval m) {
        for (int x = -W - 3; x <= W + 3; x++)
            for (int z = TZ - 7; z <= FRONT; z++) {
                int a = Math.abs(x);
                double d = Math.hypot(a - TX, z - TZ);
                if (d <= R || d > R + 2 || a < 4 || block(x, z)) continue;
                Direction in = TownWall.cardinal(x > 0 ? TX - x : -TX - x, TZ - z);
                int up = d <= R + 1 ? 2 : 0;
                for (int y = -5; y < up; y++) stone(m, x, y, z);
                m.set(x, up, z, copingStair(in, false));
            }
        for (int x = -3; x <= 3; x++)
            for (int z = TZ - 5; z < FRONT; z++) {
                BlockPos p = at(x, -1, z);
                m.blocks.put(p, CapitalBlocks.paving(CapitalBlocks.Paving.COBBLE, wall.noise(p.getX(), 5, p.getZ()) < 0.35 ? 1 : 0, p));
            }
    }

    /** Buttresses and string courses on the town side, the banners, and fire baskets by the arch. */
    private void outside(Medieval m) {
        for (int x = -W; x <= W; x++) {
            int a = Math.abs(x);
            boolean buttress = a == W || a == 4 || a == 8;
            if (buttress) {
                for (int y = -5; y < WALK - 3; y++) stone(m, x, y, BACK + 1);
                m.set(x, WALK - 3, BACK + 1, copingStair(NORTH, false));
                for (int y = -5; y < 4; y++) stone(m, x, y, BACK + 2);
                m.set(x, 4, BACK + 2, copingStair(NORTH, false));
            } else if (a > 3) {
                for (int y = -5; y < 1; y++) stone(m, x, y, BACK + 1);
                m.set(x, 1, BACK + 1, copingStair(NORTH, false));
            }
        }
        for (int s : new int[] {-1, 1}) {
            for (int y = 7; y <= 8; y++) m.set(s * 10, y, BACK, CapitalBlocks.WINDOW_LIT.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, SOUTH));
            m.set(s * 4, 5, BACK + 2, CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, SOUTH));
            m.set(s * 6, 3, BACK + 1, CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, SOUTH)); // low, to light the street inside the gate
            m.set(s * 5, 4, TZ - 4, CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, NORTH));
        }
        for (int[] b : BANNERS) m.block(b[0], b[1], b[2], wall.arms.field().getSerializedName() + "_wall_banner[facing=north]");
    }
}
