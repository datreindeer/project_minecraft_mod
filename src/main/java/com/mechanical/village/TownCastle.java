package com.mechanical.village;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mechanical.capital.CapitalBlocks;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The castle of a walled town's lord (docs/town-lands-plan.md). Local 0,0,0 is the middle of the yard, y 0 the height one
 * walks at there; everything lies within x -66..66, z -66..60 and the gate looks SOUTH (+z) at x 0. A curtain with a walk
 * at {@link #WALK} runs through seven round towers and the gatehouse; against the north side stands the lord's house, a
 * great hall between two wings with its square tower behind ({@link TownCastleRooms} furnishes it); barracks, stable and
 * the town's storehouse lean on the curtain inside.
 */
final class TownCastle {
    /** The lowest course of the curtain's and the towers' foundations. */
    static final int FOOT = -8;
    /** The height one walks at on the curtain. */
    static final int WALK = 11;
    /**
     * The gate's portcullis, drawn raised, and the windlass that works it: once the blocks stand,
     * {@code ((GateWinchBlockEntity) at GRILLE_WINCH).configure(GRILLE_FOOT, EAST, GRILLE_W, GRILLE_H, GRILLE_H)} (all turned
     * with the plot). It then hangs in x -2..2, y 6..11, z 52 and shuts down to y 0..5.
     */
    static final BlockPos GRILLE_FOOT = new BlockPos(-2, 0, 52), GRILLE_WINCH = new BlockPos(0, WALK, 51);
    static final int GRILLE_W = 5, GRILLE_H = 6;

    static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    static final String COPING = "mechanical:rampart_coping", SLATE = "mechanical:royal_slate", PLANKS = "spruce_planks", BEAM = "mechanical:capital_beam";
    /** The pale dressed stone round the house's windows, doors and corners. */
    static final String TRIM = "mechanical:limestone_bricks";
    private static final Map<String, BlockState> STATES = new HashMap<>();

    final Medieval m;
    final long seed;

    private TownCastle(Medieval m, long seed) {
        this.m = m;
        this.seed = seed;
    }

    static void build(Medieval m, long seed) {
        TownCastle c = new TownCastle(m, seed);
        c.curtains();
        c.towers();
        c.gatehouse();
        c.house();
        new TownCastleRooms(c).build();
        new TownCastleYard(c).build();
    }

    // ---- drawing ----

    /** Parsed once a spelling, as the castle is too big to parse every block; "bricks_stairs" and "bricks_slab" lose their s. */
    static synchronized BlockState state(String spec) {
        return STATES.computeIfAbsent(spec, s -> {
            try {
                return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, s.replace("bricks_s", "brick_s"), false).blockState();
            } catch (CommandSyntaxException e) {
                throw new IllegalArgumentException(s, e);
            }
        });
    }

    void put(int x, int y, int z, String spec) {
        m.set(x, y, z, state(spec));
    }

    void box(int x0, int y0, int z0, int x1, int y1, int z1, String spec) {
        BlockState s = state(spec);
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) m.set(x, y, z, s);
    }

    void air(int x0, int y0, int z0, int x1, int y1, int z1) {
        box(x0, y0, z0, x1, y1, z1, "air");
    }

    int noise(int x, int y, int z) {
        long h = x * 73428767L ^ y * 9122971L ^ z * 912931L ^ seed * 31;
        return (int) ((h ^ h >>> 13) * 1274126177L >>> 24 & 0xFFFFFF) % 100;
    }

    /** Coursed stone, mossy at the foot, weathered in broad patches above. */
    void ashlar(int x, int y, int z) {
        int n = noise(x, y, z), patch = noise(Math.floorDiv(x + y, 5), Math.floorDiv(y, 4), Math.floorDiv(z - y, 5));
        put(x, y, z, "mechanical:rampart_ashlar" + (y <= 0 || y <= 2 && n < 45 ? "_mossy" : patch < 55 || n < 12 ? "_weathered" : ""));
    }

    void walls(int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) ashlar(x, y, z);
    }

    static String stair(String of, Direction facing, boolean top) {
        return of + "_stairs[facing=" + facing.getName() + (top ? ",half=top]" : "]");
    }

    static String facing(String of, Direction d) {
        return of + "[facing=" + d.getName() + "]";
    }

    /** A loop of n courses in a wall looking out toward {@code out}. */
    void loop(int x, int y, int z, int n, Direction out) {
        for (int i = 0; i < n; i++)
            put(x, y + i, z, "mechanical:rampart_arrow_loop[facing=" + out.getName() + ",part=" + (n == 1 ? "single" : i == 0 ? "bottom" : i == n - 1 ? "top" : "middle") + "]");
    }

    void merlon(int x, int y, int z, Direction out, boolean neg, boolean pos) {
        for (int i = 0; i <= 1; i++)
            put(x, y + i, z, "mechanical:rampart_merlon[facing=" + out.getName() + ",neg=" + neg + ",pos=" + pos + ",top=" + (i == 1) + "]");
    }

    /** The way from x,z to the middle 0,0 along its longer side. */
    static Direction inward(int x, int z) {
        return Math.abs(x) >= Math.abs(z) ? x > 0 ? W : E : z > 0 ? N : S;
    }

    // ---- the curtain ----

    private static int wx(Direction out, int c, int t, int d) {
        return out.getAxis() == Direction.Axis.X ? c + out.getStepX() * d : t;
    }

    private static int wz(Direction out, int c, int t, int d) {
        return out.getAxis() == Direction.Axis.Z ? c + out.getStepZ() * d : t;
    }

    private void curtains() {
        curtain(N, -54, -54, 54);
        for (int s = -1; s <= 1; s += 2) {
            Direction out = s < 0 ? W : E;
            curtain(out, 56 * s, -54, -1);
            curtain(out, 53 * s, -1, 46);
            curtain(S, 46, s < 0 ? -53 : 9, s < 0 ? -9 : 53);
        }
        wallStair(N, -54, -26, -1);
        wallStair(N, -54, 26, 1);
        wallStair(S, 46, -18, -1);
    }

    /**
     * A length of curtain looking {@code out}, its middle on the line c, five thick: outside a battered foot, buttresses,
     * loops and a parapet on corbels; toward the yard a blind arcade and a low kerb along the walk.
     */
    private void curtain(Direction out, int c, int t0, int t1) {
        Direction in = out.getOpposite(), along = out.getClockWise();
        int step = along.getStepX() + along.getStepZ();
        for (int t = t0; t <= t1; t++) {
            int bay = Math.floorMod(t, 8), but = Math.floorMod(t, 16);
            for (int d = -2; d <= 2; d++) {
                int x = wx(out, c, t, d), z = wz(out, c, t, d);
                for (int y = FOOT; y < WALK; y++) ashlar(x, y, z);
                if (d > -2) m.set(x, WALK - 1, z, CapitalBlocks.paving(CapitalBlocks.Paving.FLAG, noise(x, 1, z) < 40 ? 1 : 0, new BlockPos(x, WALK - 1, z)));
                else {
                    if (bay != 0) for (int y = 0; y <= 6; y++) put(x, y, z, "air");
                    Direction to = bay == 1 ? (out.getAxis() == Direction.Axis.Z ? W : N) : bay == 7 ? (out.getAxis() == Direction.Axis.Z ? E : S) : null;
                    if (to != null) put(x, 6, z, stair(COPING, to, true));
                    put(x, 8, z, COPING);
                    put(x, WALK, z, COPING);
                    if (but == 8) put(x, WALK + 1, z, "lantern");
                }
            }
            int x = wx(out, c, t, 3), z = wz(out, c, t, 3);
            for (int y = FOOT; y <= 0; y++) ashlar(x, y, z);
            put(x, 1, z, stair(COPING, in, false));
            for (int y = FOOT; y <= -4; y++) ashlar(wx(out, c, t, 4), y, wz(out, c, t, 4));
            put(wx(out, c, t, 4), -3, wz(out, c, t, 4), stair(COPING, in, false));
            put(wx(out, c, t, 2), 7, wz(out, c, t, 2), COPING);
            if (but == 0 || but == 1) { // a buttress two broad, stepped back
                for (int y = 1; y <= 5; y++) ashlar(x, y, z);
                put(x, 6, z, stair(COPING, in, false));
                for (int y = -3; y <= 1; y++) ashlar(wx(out, c, t, 4), y, wz(out, c, t, 4));
                put(wx(out, c, t, 4), 2, wz(out, c, t, 4), stair(COPING, in, false));
            } else if (but == 5 || but == 12) loop(wx(out, c, t, 2), 3, wz(out, c, t, 2), 3, out);
            put(x, WALK - 2, z, facing("mechanical:rampart_corbel", out));
            put(x, WALK - 1, z, COPING);
            ashlar(x, WALK, z);
            int k = Math.floorMod(t, 5); // merlons three broad, two open
            if (k < 3) merlon(x, WALK + 1, z, out, step > 0 ? k > 0 : k < 2, step > 0 ? k < 2 : k > 0);
            else put(x, WALK + 1, z, COPING + "_slab");
        }
    }

    /** Broad steps up the yard side of a curtain to its walk, from t on toward dt, over a solid foot with an arch in it. */
    private void wallStair(Direction out, int c, int t, int dt) {
        Direction up = out.getAxis() == Direction.Axis.Z ? dt > 0 ? E : W : dt > 0 ? S : N;
        for (int k = 0; k <= WALK + 1; k++) {
            int at = t + k * dt, h = Math.min(k, WALK - 1);
            for (int d = -2; d >= -5; d--) {
                int x = wx(out, c, at, d), z = wz(out, c, at, d);
                boolean arch = d < -2 && k >= 7 && k <= 10;
                for (int y = -3; y < h; y++) if (!arch || y < 0 || y > (k == 7 || k == 10 ? 3 : 4)) ashlar(x, y, z);
                if (d == -2) {
                    ashlar(x, h, z);
                    if (k >= WALK) put(x, WALK, z, "air"); // through the kerb
                } else if (d == -5) {
                    ashlar(x, h, z);
                    put(x, h + 1, z, COPING);
                } else put(x, h, z, k < WALK ? stair(COPING, up, false) : COPING);
            }
        }
        for (int d = -3; d >= -5; d--) put(wx(out, c, t + (WALK + 2) * dt, d), WALK, wz(out, c, t + (WALK + 2) * dt, d), COPING);
        for (int d = -3; d >= -5; d--) walls2(wx(out, c, t + (WALK + 2) * dt, d), -3, WALK - 1, wz(out, c, t + (WALK + 2) * dt, d));
    }

    private void walls2(int x, int y0, int y1, int z) {
        for (int y = y0; y <= y1; y++) ashlar(x, y, z);
    }

    // ---- the round towers ----

    interface Cell {
        void at(int x, int z);
    }

    /** The cells round 0,0 whose distance is over {@code in} and at most {@code out}. */
    static void ring(double in, double out, Cell cell) {
        int n = (int) Math.ceil(out);
        for (int x = -n; x <= n; x++)
            for (int z = -n; z <= n; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d <= out && (d > in || in <= 0)) cell.at(x, z);
            }
    }

    /** A steep slate cone round cx,cz, its eaves of radius r at y: its tip's height. */
    int cone(int cx, int cz, double r, int y, double slope) {
        for (double rr = r; rr > 0.6; rr -= slope, y++) {
            int level = y;
            double inner = rr - Math.max(1.05, slope + 0.4);
            ring(inner, rr, (x, z) -> put(cx + x, level, cz + z, stair(SLATE, inward(x, z), false)));
            ring(inner - 1.05, inner, (x, z) -> put(cx + x, level, cz + z, SLATE));
        }
        put(cx, y, cz, SLATE);
        put(cx, y + 1, cz, SLATE + "_slab");
        return y + 1;
    }

    /** The 32 cells along the inside of a tower's wall, in order, each beside the last. */
    private static List<int[]> roundPath() {
        int[][] q = {{4, 0}, {4, 1}, {4, 2}, {3, 2}, {3, 3}, {2, 3}, {2, 4}, {1, 4}};
        List<int[]> path = new ArrayList<>();
        for (int k = 0; k < 4; k++)
            for (int[] c : q) {
                int x = c[0], z = c[1];
                for (int i = 0; i < k; i++) {
                    int old = x;
                    x = -z;
                    z = old;
                }
                path.add(new int[] {x, z});
            }
        return path;
    }

    /**
     * Steps half a block each along {@code path} round cx,cz from its cell {@code from}, up from the floor one walks on at y0
     * to the one at y1, through a well in its floor with a rail on the room's side.
     */
    void winding(List<int[]> path, int cx, int cz, int from, int y0, int y1, boolean rail) {
        int n = 2 * (y1 - y0), size = path.size();
        int[] head = path.get(Math.floorMod(from + n - 1, size));
        m.landings.add(m.world(cx + head[0], y1, cz + head[1]));
        for (int i = 0; i < n; i++) {
            int[] c = path.get(Math.floorMod(from + i, size));
            int half = i + 1, y = y0 + (half - 1) / 2;
            if (i < n - 1) put(cx + c[0], y, cz + c[1], COPING + "_slab[type=" + (half % 2 == 0 ? "top]" : "bottom]"));
            if (i >= n - 6 && i < n - 1) {
                for (int up = y + 1; up <= y1 + 1; up++) put(cx + c[0], up, cz + c[1], "air");
                if (!rail) continue;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    int x = c[0] + d.getStepX(), z = c[1] + d.getStepZ();
                    if (Math.abs(x) + Math.abs(z) >= Math.abs(c[0]) + Math.abs(c[1]) || path.stream().anyMatch(p -> p[0] == x && p[1] == z)) continue;
                    put(cx + x, y1, cz + z, "spruce_fence");
                }
            }
        }
    }

    /** One tower: where it stands, the floor of its top, roofed or open, and where it looks away from the yard. */
    private record Tower(int x, int z, int top, boolean cone, double out, int[] door, int[][] walks) {}

    private static final double R = 6.4, IN = 4.5;

    private void towers() {
        // doors and walks: dx, dz of the way through the wall, then its sideways place
        for (int s = -1; s <= 1; s += 2) {
            tower(new Tower(55 * s, -53, 17, true, s < 0 ? 225 : 315, new int[] {0, 1, -3 * s}, new int[][] {{-s, 0, -1}, {0, 1, 0}}));
            tower(new Tower(56 * s, -1, 16, false, s < 0 ? 180 : 0, new int[] {-s, 0, 0}, new int[][] {{0, -1, s}, {0, 1, -2 * s}}));
            tower(new Tower(53 * s, 45, 17, false, s < 0 ? 135 : 45, new int[] {0, -1, -3 * s}, new int[][] {{-s, 0, 1}, {0, -1, 0}}));
        }
        tower(new Tower(0, -55, 17, false, 270, new int[] {0, 1, 0}, new int[][] {{-1, 0, 1}, {1, 0, 1}}));
    }

    private void tower(Tower t) {
        int cx = t.x, cz = t.z, deck = t.top;
        ring(0, R + 1, (x, z) -> {
            double d = Math.sqrt(x * x + z * z);
            for (int y = FOOT; y <= 0; y++) ashlar(cx + x, y, cz + z);
            if (d > R) {
                if (outside(cx + x, cz + z)) put(cx + x, 1, cz + z, stair(COPING, inward(x, z), false));
                return;
            }
            if (d <= IN) {
                put(cx + x, -1, cz + z, "cobblestone");
                for (int y = 0; y <= deck + 3; y++) put(cx + x, y, cz + z, y == WALK - 1 || y == deck - 1 ? PLANKS : "air");
                return;
            }
            for (int y = 1; y < deck; y++) if (d > R - 1 && (y == 7 || y == WALK + 3)) put(cx + x, y, cz + z, COPING); else ashlar(cx + x, y, cz + z);
        });
        ring(R + 1, R + 2, (x, z) -> {
            if (!outside(cx + x, cz + z)) return;
            for (int y = FOOT; y <= -4; y++) ashlar(cx + x, y, cz + z);
            put(cx + x, -3, cz + z, stair(COPING, inward(x, z), false));
        });
        // the head, out on corbels
        ring(R, R + 1, (x, z) -> {
            Direction in = inward(x, z);
            put(cx + x, deck - 2, cz + z, facing("mechanical:rampart_corbel", in.getOpposite()));
            put(cx + x, deck - 1, cz + z, COPING);
            ashlar(cx + x, deck, cz + z);
            int a = (int) Math.floor((Math.toDegrees(Math.atan2(z, x)) + 360 + 11.25) / 22.5) % 2;
            if (a == 0) merlon(cx + x, deck + 1, cz + z, in.getOpposite(), false, false);
            else if (!t.cone) put(cx + x, deck + 1, cz + z, COPING + "_slab");
            if (t.cone) put(cx + x, deck + 3, cz + z, "dark_oak_planks");
        });
        ring(IN, R, (x, z) -> put(cx + x, deck - 1, cz + z, "mechanical:capital_paving_flag"));
        List<int[]> path = roundPath();
        int from = (int) Math.round(((t.out - 253) % 360 + 360) % 360 / 11.25);
        winding(path, cx, cz, from, 0, WALK, true);
        winding(path, cx, cz, from + 23, WALK, deck, true);
        for (int[] w : t.walks) way(cx, cz, w, WALK);
        way(cx, cz, t.door, 0);
        for (Direction out : Direction.Plane.HORIZONTAL) { // loops on every side that looks out
            int dx = out.getStepX() * 6, dz = out.getStepZ() * 6;
            if (!outside(cx + dx + out.getStepX(), cz + dz + out.getStepZ())) continue;
            for (int y : new int[] {3, WALK + 1}) {
                loop(cx + dx, y, cz + dz, 2, out);
                put(cx + dx - out.getStepX(), y, cz + dz - out.getStepZ(), "air");
                put(cx + dx - out.getStepX(), y + 1, cz + dz - out.getStepZ(), "air");
            }
        }
        put(cx, WALK - 2, cz, "lantern[hanging=true]");
        put(cx, deck - 2, cz, "lantern[hanging=true]");
        if (t.cone) {
            int tip = cone(cx, cz, R + 2, deck + 4, 0.72);
            put(cx, deck + 4, cz, "dark_oak_planks");
            put(cx, deck + 3, cz, "lantern[hanging=true]");
            put(cx, tip, cz, "dark_oak_fence");
            put(cx, tip + 1, cz, "dark_oak_fence");
            m.flag(cx, tip + 2, cz, "_banner[rotation=4]");
        } else {
            put(cx, deck, cz, COPING);
            for (int y = deck + 1; y <= deck + 6; y++) put(cx, y, cz, "dark_oak_fence");
            m.flag(cx, deck + 7, cz, "_banner[rotation=4]");
            put(cx + 2, deck, cz, "mechanical:capital_brazier");
        }
    }

    /** A way two high with a round head through a tower's wall: w is its dx, dz and how far it lies to the side. */
    private void way(int cx, int cz, int[] w, int y) {
        for (int a = 3; a <= 7; a++) {
            int x = w[0] != 0 ? w[0] * a : w[2], z = w[0] != 0 ? w[2] : w[1] * a;
            double d = Math.sqrt(x * x + z * z);
            if (d <= IN || d > R) continue;
            for (int up = 0; up <= 2; up++) put(cx + x, y + up, cz + z, "air");
            if (y > 0) put(cx + x, y - 1, cz + z, "mechanical:capital_paving_flag");
            put(cx + x, y + 3, cz + z, COPING);
        }
    }

    /** Whether x,z lies beyond the curtain's outer face (the towers' foot is battered only there). */
    private static boolean outside(int x, int z) {
        return z < -56 || z > 48 || Math.abs(x) > (z < -1 ? 58 : 55);
    }

    // ---- the gatehouse ----

    private void gatehouse() {
        for (int x = -4; x <= 4; x++)
            for (int z = 42; z <= 54; z++) for (int y = z > 48 ? FOOT : -3; y <= 15; y++) ashlar(x, y, z);
        for (int s = -1; s <= 1; s += 2) tower(new Tower(9 * s, 48, 17, true, 90, new int[] {0, -1, 0}, new int[][] {{-1, 0, 0}, {1, 0, 0}}));
        // the passage, ribbed every third course of stone
        for (int z = 41; z <= 57; z++)
            for (int x = -2; x <= 2; x++) {
                m.set(x, -1, z, CapitalBlocks.paving(CapitalBlocks.Paving.FLAG, Math.abs(x) < 2 ? 1 : 2, new BlockPos(x, -1, z)));
                for (int y = -3; y < -1; y++) ashlar(x, y, z);
                if (z > 41 && z < 55) for (int y = 0; y <= 5; y++) put(x, y, z, "air");
            }
        for (int z = 42; z <= 54; z++) {
            boolean rib = z % 3 == 0;
            for (int s = -1; s <= 1; s += 2) {
                put(2 * s, 5, z, stair(rib ? COPING : "stone_brick", s < 0 ? W : E, true));
                if (rib) for (int y = 0; y <= 5; y++) put(3 * s, y, z, COPING);
            }
            if (rib) for (int x = -2; x <= 2; x++) put(x, 6, z, COPING);
        }
        for (int s = -1; s <= 1; s += 2) put(2 * s, 3, 48, facing("mechanical:capital_sconce", s < 0 ? E : W));
        // the gate chamber over it: the grille in its slot, the windlass behind
        air(-3, WALK, 44, 3, 14, 51);
        box(-3, WALK - 1, 44, 3, WALK - 1, 51, PLANKS);
        for (int s = -1; s <= 1; s += 2) for (int x = 3; x <= 4; x++) {
            for (int y = WALK; y <= WALK + 1; y++) put(x * s, y, 48, "air");
            put(x * s, WALK - 1, 48, PLANKS);
        }
        for (int x = -2; x <= 2; x++) {
            for (int y = 6; y < 6 + GRILLE_H; y++)
                put(x, y, 52, "mechanical:capital_portcullis[axis=x,bottom=" + (y == 6) + "]");
            for (int y = WALK + 1; y <= 14; y++) if (Math.abs(x) <= 1) put(x, y, 52, "air");
        }
        put(GRILLE_WINCH.getX(), GRILLE_WINCH.getY(), GRILLE_WINCH.getZ(), "mechanical:capital_gate_winch");
        put(0, 14, 47, "lantern[hanging=true]");
        // the front: a great arch between the towers, its head open behind the parapet, the gate's own arch deep in it
        for (int z = 55; z <= 56; z++)
            for (int x = -4; x <= 4; x++) {
                int ax = Math.abs(x);
                for (int y = ax == 4 ? FOOT : 13; y <= 15; y++) ashlar(x, y, z);
                for (int y = FOOT; y < -1; y++) ashlar(x, y, z);
                if (ax == 4) for (int y = 0; y <= 12; y += 2) put(x, y, z, TRIM);
                if (ax == 3) put(x, 12, z, stair(TRIM, x < 0 ? W : E, true));
                if (ax <= 3) put(x, 13, z, z == 56 ? TRIM : ax == 1 ? "spruce_trapdoor[half=top]" : COPING);
            }
        for (int s = -1; s <= 1; s += 2) {
            for (int y = 0; y <= 7; y++) put(3 * s, y, 54, y == 7 ? COPING : TRIM);
            loop(2 * s, 11, 54, 2, S);
            put(2 * s, 10, 54, TRIM);
            m.flag(2 * s, 9, 55, "_wall_banner[facing=south]");
            put(3 * s, 4, 55, facing("mechanical:capital_sconce", S));
            put(3 * s, -1, 55, COPING);
            put(3 * s, -1, 56, COPING);
        }
        for (int x = -2; x <= 2; x++) { // the arch stands a course higher than the passage: the grille's spikes show in it
            for (int z = 53; z <= 54; z++) {
                put(x, 5, z, "air");
                put(x, 6, z, Math.abs(x) == 2 ? stair(TRIM, x < 0 ? W : E, true) : "air");
            }
            put(x, 7, 54, TRIM);
        }
        m.flag(0, 10, 55, "_wall_banner[facing=south]");
        for (int x = -4; x <= 4; x++) {
            put(x, 14, 57, facing("mechanical:rampart_corbel", S));
            put(x, 15, 57, COPING);
            ashlar(x, 16, 57);
            if (Math.abs(x) % 2 == 0) merlon(x, 17, 57, S, false, false); else put(x, 17, 57, COPING + "_slab");
        }
        // toward the yard a timbered front over the arch, under a slate gable
        for (int x = -4; x <= 4; x++)
            for (int y = 8; y <= 15; y++) {
                if (y == 8) put(x, y, 41, stair(COPING, S, true));
                else if (Math.abs(x) <= 4) frame(x, y, 41, x + 4, 15 - y, Direction.Axis.X, 0);
            }
        for (int x : new int[] {-2, -1, 1, 2}) for (int y = 0; y <= 1; y++) {
            put(x, 11 + y, 41, "mechanical:capital_casement_lit[facing=north,half=" + (y == 0 ? "lower]" : "upper]"));
            for (int z = 42; z <= 43; z++) put(x, 11 + y, z, "air");
        }
        air(-3, WALK, 42, 3, 14, 43);
        box(-3, WALK - 1, 42, 3, WALK - 1, 43, PLANKS);
        // a low roof, its ridge under the merlons' tops: from outside no gable stands up over the battlements between the cones
        roof(List.of(new Gable(false, -5, 5, 40, 54, 15, 1)));
        for (int x = -4; x <= 4; x++)
            for (int y = 16; y < 15 + (5 - Math.abs(x)) / 2; y++) {
                frame(x, y, 41, x + 4, 15 - y, Direction.Axis.X, 0);
                ashlar(x, y, 54); // the outer end in stone, part of the front
            }
    }

    /** One block of lime plaster in its timber frame (bays four broad and high), in limewash tint. */
    void frame(int x, int y, int z, int u, int v, Direction.Axis axis, int tint) {
        int bay = Math.floorDiv(u, 4) + Math.floorDiv(v, 4);
        m.set(x, y, z, CapitalBlocks.TimberFrameBlock.of(tint, Math.floorMod(bay, 2) == 0 ? 2 : 0, u, v, axis));
    }

    // ---- roofs ----

    /** A gabled roof, {@code pitch} up for two in (three: a steep one): {@code lo..hi} over its breadth (eaves and all), {@code a0..a1} along its ridge. */
    record Gable(boolean alongX, int lo, int hi, int a0, int a1, int base, int pitch) {
        Gable(boolean alongX, int lo, int hi, int a0, int a1, int base) {
            this(alongX, lo, hi, a0, a1, base, 3);
        }

        int height(int x, int z) {
            int a = alongX ? x : z, c = alongX ? z : x;
            return a < a0 || a > a1 || c < lo || c > hi ? Integer.MIN_VALUE : base + Math.min(c - lo, hi - c) * pitch / 2;
        }

        boolean ridge(int x, int z) {
            int c = alongX ? z : x;
            return 2 * c == lo + hi;
        }

        Direction up(int x, int z) {
            int c = alongX ? z : x;
            return alongX ? 2 * c < lo + hi ? S : N : 2 * c < lo + hi ? E : W;
        }
    }

    static int height(List<Gable> gables, int x, int z) {
        int h = Integer.MIN_VALUE;
        for (Gable g : gables) h = Math.max(h, g.height(x, z));
        return h;
    }

    /** The roofs of several ranges as one: at every spot the highest of them, slate outside and boarded within. */
    void roof(List<Gable> gables) {
        roof(gables, SLATE, "dark_oak_planks", -99, 99);
    }

    /** {@link #roof} in tiles {@code of} (block, stairs, slab) over boards, only within x from..to. */
    void roof(List<Gable> gables, String of, String boards, int from, int to) {
        int x0 = 99, x1 = -99, z0 = 99, z1 = -99;
        for (Gable g : gables) {
            x0 = Math.min(x0, g.alongX ? g.a0 : g.lo);
            x1 = Math.max(x1, g.alongX ? g.a1 : g.hi);
            z0 = Math.min(z0, g.alongX ? g.lo : g.a0);
            z1 = Math.max(z1, g.alongX ? g.hi : g.a1);
        }
        for (int x = Math.max(x0, from); x <= Math.min(x1, to); x++)
            for (int z = z0; z <= z1; z++) {
                int h = height(gables, x, z);
                if (h == Integer.MIN_VALUE) continue;
                Gable top = null;
                for (Gable g : gables) if (g.height(x, z) == h) top = g;
                int low = h;
                boolean eave = false;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    int n = height(gables, x + d.getStepX(), z + d.getStepZ());
                    if (n == Integer.MIN_VALUE) eave = true;
                    else low = Math.min(low, n);
                }
                if (top.ridge(x, z)) {
                    put(x, h, z, of);
                    put(x, h + 1, z, of + "_slab");
                } else put(x, h, z, stair(of, top.up(x, z), false));
                for (int y = h - 1; y > low; y--) put(x, y, z, of);
                if (!eave) put(x, low == h ? h - 1 : low, z, boards);
            }
    }

    // ---- the lord's house ----

    /** The heights one walks at in the house: the ground floor, the first floor and the rooms in the roof. */
    static final int GROUND = 1, FIRST = 7, ATTIC = 13;
    /** The house's walls: the range with the hall reaches x -28..28, z -32..-16, a wing each side x 14..28, z -16..9. */
    static final int HX = 28, HZ0 = -32, HZ1 = -16, WX = 14, WZ = 9;
    private final List<Gable> house = new ArrayList<>();

    static boolean inHouse(int x, int z) {
        int ax = Math.abs(x);
        return ax <= HX && z >= HZ0 && z <= HZ1 || ax >= WX && ax <= HX && z >= HZ1 && z <= WZ;
    }

    private static boolean houseWall(int x, int z) {
        if (!inHouse(x, z)) return false;
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (!inHouse(x + dx, z + dz)) return true;
        return false;
    }

    private void house() {
        for (int x = -HX; x <= HX; x++)
            for (int z = HZ0; z <= WZ; z++) {
                if (!inHouse(x, z)) continue;
                boolean wall = houseWall(x, z);
                for (int y = wall ? -4 : -1; y <= (wall ? ATTIC : 0); y++)
                    if (wall && (y == GROUND + 5 || y == 0 || y > 0 && y % 2 == 0 && x * x == WX * WX && z == WZ)) put(x, y, z, TRIM); // string courses at the floors, quoins
                    else ashlar(x, y, z);
                if (wall) continue;
                boolean hall = Math.abs(x) < WX;
                for (int y = GROUND; y <= ATTIC; y++) put(x, y, z, !hall && (y == FIRST - 1 || y == ATTIC - 1) ? PLANKS : "air");
            }
        house.add(new Gable(true, HZ0 - 1, HZ1 + 1, -HX, HX, 13));
        for (int s = -1; s <= 1; s += 2) {
            house.add(new Gable(false, Math.min(13 * s, 29 * s), Math.max(13 * s, 29 * s), -24, WZ, 13));
            house.add(new Gable(false, 8 * s - 2, 8 * s + 2, -24, HZ1, 16, 2));
            for (int c : new int[] {-9, 0}) house.add(new Gable(true, c - 2, c + 2, s < 0 ? -HX : 21, s < 0 ? -21 : HX, 16, 2));
            for (int c : new int[] {-8, 1}) house.add(new Gable(true, c - 2, c + 2, s < 0 ? -21 : WX, s < 0 ? -WX : 21, 16, 2));
        }
        // the walls between the hall and the storeys either side of it, up to the roof, then the roof itself
        for (int s = -1; s <= 1; s += 2)
            for (int z = HZ0 + 1; z < HZ1; z++) for (int y = 0; y < height(house, WX * s, z) - 1; y++) ashlar(WX * s, y, z);
        for (Gable g : house) for (int a = g.a0; a <= g.a1; a++) for (int c = g.lo; c <= g.hi; c++) {
            int x = g.alongX ? a : c, z = g.alongX ? c : a;
            if (inHouse(x, z)) for (int y = ATTIC + (houseWall(x, z) ? 1 : 0); y < height(house, x, z); y++) put(x, y, z, "air");
        }
        roof(house);
        for (int s = -1; s <= 1; s += 2) {
            for (int c = -17; c >= -31; c--) crow(HX * s, c);
            for (int c = 14; c <= 28; c++) crow(c * s, WZ);
            dormer(8 * s, HZ1, S);
            for (int c : new int[] {-9, 0}) dormer(HX * s, c, s < 0 ? W : E);
            for (int c : new int[] {-8, 1}) dormer(WX * s, c, s < 0 ? E : W);
        }
        windows();
        spirelet();
        for (int s = -1; s <= 1; s += 2) for (int z : new int[] {HZ0, WZ}) turret(HX * s, z, s < 0 ? W : E, z < 0 ? N : S);
        porch();
        keep();
        chimneys();
    }

    /** The height of the house's roof over x,z. */
    int roofAt(int x, int z) {
        return height(house, x, z);
    }

    /** A step of a gable's stone coping over the roof's end at x,z. */
    private void crow(int x, int z) {
        int h = height(house, x, z);
        for (int y = ATTIC + 1; y <= h; y++) ashlar(x, y, z);
        put(x, h + 1, z, TRIM);
        if (Math.floorMod(x + z, 2) == 0) put(x, h + 2, z, TRIM + "_slab");
    }

    /** The timbered front of a dormer standing on the wall head, its middle at x,z, its little roof reaching out over it. */
    private void dormer(int x, int z, Direction out) {
        Direction side = out.getClockWise();
        for (int k = -2; k <= 2; k++) {
            int cx = x + side.getStepX() * k, cz = z + side.getStepZ() * k, h = 18 - Math.abs(k);
            for (int y = ATTIC + 1; y < h; y++) {
                if (Math.abs(k) <= 1 && y <= ATTIC + 2)
                    put(cx, y, cz, "mechanical:capital_casement_lit[facing=" + out.getName() + ",half=" + (y == ATTIC + 1 ? "lower]" : "upper]"));
                else put(cx, y, cz, Math.abs(k) == 2 ? BEAM + "[axis=y]" : y == 16 ? BEAM + "[axis=" + side.getAxis().getName() + "]" : "mechanical:white_lime_plaster");
            }
            int ox = cx + out.getStepX(), oz = cz + out.getStepZ();
            if (k != 0) put(ox, h, oz, stair(SLATE, k < 0 ? side : side.getOpposite(), false));
            else {
                put(ox, h, oz, SLATE);
                put(ox, h + 1, oz, SLATE + "_slab");
            }
        }
    }

    /**
     * A leaded window w broad and h high in a wall, its lowest, middle pane at x,y,z: dressed jambs, a sill standing out and
     * a hood over it; {@code pointed} lifts the middle and rounds the shoulders.
     */
    void window(Direction out, int x, int y, int z, int w, int h, boolean pointed) {
        Direction side = out.getAxis() == Direction.Axis.Z ? E : S;
        String pane = "mechanical:royal_leaded_pane" + (side == E ? "[east=true,west=true]" : "[north=true,south=true]");
        int lo = -(w - 1) / 2, hi = lo + w - 1, ox = out.getStepX(), oz = out.getStepZ();
        for (int k = lo - 1; k <= hi + 1; k++) {
            int px = x + side.getStepX() * k, pz = z + side.getStepZ() * k;
            boolean jamb = k < lo || k > hi;
            for (int i = 0; i < h; i++) if (!jamb) put(px, y + i, pz, pane); else if (i % 2 == 0) put(px, y + i, pz, TRIM);
            put(px, y - 1, pz, TRIM);
            put(px, y + h, pz, TRIM);
            if (!jamb) put(px + ox, y - 1, pz + oz, stair(TRIM, out.getOpposite(), true));
            if (pointed && !jamb) {
                if (w == 1 || k > lo && k < hi) put(px, y + h, pz, pane);
                else put(px, y + h - 1, pz, stair(TRIM, k == lo ? side.getOpposite() : side, true));
                if (w > 1) put(px, y + h + (k > lo && k < hi ? 1 : 0), pz, TRIM);
            } else put(px + ox, y + h, pz + oz, TRIM + "_slab");
        }
    }

    private void buttress(int x, int z, Direction out, int top) {
        int ox = out.getStepX(), oz = out.getStepZ();
        walls2(x + ox, -4, top, z + oz);
        put(x + ox, top + 1, z + oz, stair(COPING, out.getOpposite(), false));
        walls2(x + 2 * ox, -4, top / 2, z + 2 * oz);
        put(x + 2 * ox, top / 2 + 1, z + 2 * oz, stair(COPING, out.getOpposite(), false));
    }

    private void windows() {
        // the plinth and the corbels under the eaves
        for (int x = -HX - 1; x <= HX + 1; x++)
            for (int z = HZ0 - 1; z <= WZ + 1; z++) {
                if (inHouse(x, z)) continue;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    if (!inHouse(x + d.getStepX(), z + d.getStepZ())) continue;
                    walls2(x, -4, -1, z);
                    put(x, 0, z, stair(COPING, d, false));
                    if (height(house, x, z) == 13 && Math.floorMod(x + z, 2) == 0) put(x, 12, z, facing("mechanical:rampart_corbel", d.getOpposite()));
                }
            }
        for (int s = -1; s <= 1; s += 2) {
            Direction side = s < 0 ? W : E, court = side.getOpposite();
            for (int c : new int[] {6, 11}) window(S, c * s, 4, HZ1, 3, 7, true); // the hall's south side
            buttress(8 * s + s, HZ1, S, 8);
            for (int f : new int[] {GROUND, FIRST}) window(N, 24 * s, f + 1, HZ0, 2, 3, false);
            for (int z : new int[] {-27, -21}) for (int f : new int[] {GROUND, FIRST}) window(side, HX * s, f + 1, z, 2, 3, false);
            for (int z : new int[] {-9, 0}) for (int f : new int[] {GROUND, FIRST}) window(side, HX * s, f + 1, z, 2, 3, false);
            for (int z : new int[] {-24, -17, -5, 4}) buttress(HX * s, z, side, 9);
            for (int z : new int[] {-12, -5, 3}) window(court, WX * s, FIRST + 1, z, 2, 3, false);
            window(court, WX * s, GROUND + 1, -5, 2, 3, false);
            // the wing's front: a great window below, an oriel on corbels above, a pair of lights in the gable
            oriel(21 * s);
            window(S, 21 * s, 16, WZ, 1, 3, true);
            for (int d : new int[] {-3, 3}) window(S, 21 * s + d, 15, WZ, 1, 2, false);
            m.flag(21 * s, 13, WZ + 3, "_wall_banner[facing=south]");
        }
        window(S, -21, 2, WZ, 3, 4, true); // the chapel's
        window(S, 21, 2, WZ, 3, 3, false);
        for (int x : new int[] {-2, 11}) window(N, x, 5, HZ0, 3, 6, true);
    }

    /** The louvre over the hall's open hearth of old, now a belfry with its own little spire. */
    private void spirelet() {
        int z = -24;
        for (int x = -1; x <= 1; x++) for (int dz = -1; dz <= 1; dz++) {
            boolean post = x != 0 && dz != 0;
            for (int y = 24; y <= 31; y++)
                put(x, y, z + dz, y <= 27 ? SLATE : y == 31 ? "dark_oak_planks" : post ? BEAM + "[axis=y]" : "air");
        }
        put(0, 30, z, "bell[attachment=ceiling,facing=north]");
        for (int x = -2; x <= 2; x++) for (int dz = -2; dz <= 2; dz++)
            if (Math.max(Math.abs(x), Math.abs(dz)) == 2) put(x, 31, z + dz, stair(SLATE, inward(x, dz), false));
        int tip = cone(0, z, 2.3, 32, 0.4);
        put(0, tip, z, "lightning_rod");
    }

    /** A bay of windows standing out of a wing's front on corbels, lighting the chamber on the first floor; c its middle. */
    private void oriel(int c) {
        int z = WZ;
        for (int k = -3; k <= 3; k++) {
            int d = 2; // square-cornered: a chamfered corner left the side light's cell open to the air beside its pane
            for (int i = 1; i <= d; i++) {
                put(c + k, FIRST - 1, z + i, TRIM);
                put(c + k, ATTIC - 1, z + i, TRIM);
                put(c + k, ATTIC, z + i, stair(SLATE, Math.abs(k) == 3 ? k < 0 ? E : W : N, false));
                for (int y = FIRST; y < ATTIC - 1; y++) put(c + k, y, z + i, Math.abs(k) == 3 ? TRIM : "air");
            }
            put(c + k, FIRST - 2, z + 1, facing("mechanical:rampart_corbel", S));
            if (Math.abs(k) == 3) continue;
            for (int y = FIRST; y < ATTIC - 1; y++) {
                put(c + k, y, z, "air");
                boolean glass = y > FIRST && y < ATTIC - 2 && Math.abs(k) != 2 && k != 0;
                put(c + k, y, z + 2, glass ? "mechanical:royal_leaded_pane[east=true,west=true]" : TRIM);
            }
            put(c + k, FIRST - 1, z, PLANKS);
            put(c + k, ATTIC - 1, z, TRIM);
        }
        // a light in the bay's inner side only: its outer side stands against the corner turret, a pane there looked into its wall
        int k = c < 0 ? 3 : -3;
        for (int y = FIRST + 1; y < ATTIC - 2; y++) put(c + k, y, z + 1, "mechanical:royal_leaded_pane[north=true,south=true]");
    }

    /** A round turret at a corner of the house: a bay of the rooms inside, floored with them, under a slate cone. */
    private void turret(int cx, int cz, Direction sx, Direction sz) {
        int top = 17;
        ring(0, 4.4, (x, z) -> {
            double d = Math.sqrt(x * x + z * z);
            boolean room = inHouse(cx + x, cz + z) && !houseWall(cx + x, cz + z);
            for (int y = -4; y <= top; y++) {
                if (d > 3.1 && !(room && y < ATTIC)) {
                    if (y == 0 || y == GROUND + 5 || y == ATTIC) put(cx + x, y, cz + z, TRIM); else ashlar(cx + x, y, cz + z);
                } else if (y >= 0 && !room || y > ATTIC) put(cx + x, y, cz + z, y == 0 ? COPING : y == FIRST - 1 ? PLANKS : y == ATTIC - 1 ? PLANKS : "air");
            }
        });
        ring(4.4, 5.4, (x, z) -> {
            Direction in = inward(x, z);
            if (!inHouse(cx + x, cz + z)) {
                walls2(cx + x, -4, -1, cz + z);
                put(cx + x, 0, cz + z, stair(COPING, in, false));
            }
            put(cx + x, top, cz + z, facing("mechanical:rampart_corbel", in.getOpposite()));
        });
        for (int y : new int[] {GROUND + 1, FIRST + 1, ATTIC + 2}) {
            loop(cx + 4 * sx.getStepX(), y, cz, 2, sx);
            loop(cx, y, cz + 4 * sz.getStepZ(), 2, sz);
        }
        int tip = cone(cx, cz, 5.4, top + 1, 0.5);
        put(cx, tip, cz, "dark_oak_fence");
        put(cx, tip + 1, cz, "lightning_rod");
    }

    /** A door in a wall, opening toward {@code facing}. */
    void door(int x, int y, int z, Direction facing, String hinge) {
        for (int i = 0; i <= 1; i++) put(x, y + i, z, "spruce_door[facing=" + facing.getName() + ",hinge=" + hinge + ",half=" + (i == 0 ? "lower]" : "upper]"));
    }

    /** The porch before the hall's door: three steps up, a deep arch, battlements and the arms. */
    private void porch() {
        int z1 = HZ1 + 5;
        for (int x = -3; x <= 3; x++)
            for (int z = HZ1 + 1; z <= z1; z++) {
                walls2(x, -4, 0, z);
                boolean wall = Math.abs(x) == 3 || z == z1;
                for (int y = GROUND; y <= 7; y++) if (wall) ashlar(x, y, z); else put(x, y, z, y >= 6 ? PLANKS : "air");
                put(x, 8, z, TRIM);
                if (wall) {
                    if (Math.floorMod(x + z, 2) == 0) put(x, 9, z, TRIM);
                    else put(x, 9, z, TRIM + "_slab");
                }
                put(x, 0, z, "mechanical:capital_paving_flag");
            }
        for (int x = -1; x <= 1; x++) {
            for (int z : new int[] {HZ1, z1}) {
                // the hall's doors stand two high under their arches, no slot left open over them
                int arch = z == HZ1 ? 3 : 4;
                for (int y = GROUND; y <= 4; y++) put(x, y, z, z == HZ1 && x == 0 || y > arch ? TRIM : y == arch && x != 0 ? stair(TRIM, x < 0 ? W : E, true) : "air");
                put(x, 5, z, TRIM);
                put(x, 0, z, TRIM);
            }
            put(x, 0, z1 + 1, stair(TRIM, N, false));
        }
        door(-1, GROUND, HZ1, N, "left");
        door(1, GROUND, HZ1, N, "right");
        for (int x : new int[] {-2, 2}) {
            for (int y = GROUND; y <= 4; y++) put(x, y, z1, TRIM);
            put(x, 0, z1 + 1, TRIM);
            put(x, 1, z1 + 1, "stone_brick_wall[up=true]");
            put(x, 2, z1 + 1, "lantern");
        }
        for (int s = -1; s <= 1; s += 2) {
            window(s < 0 ? W : E, 3 * s, 3, HZ1 + 3, 1, 2, false);
            buttress(3 * s, z1, S, 5);
        }
        for (int x = -1; x <= 1; x++) m.flag(x, 7, z1 + 1, "_wall_banner[facing=south]");
        put(0, 5, HZ1 + 3, "lantern[hanging=true]");
        for (int s = -1; s <= 1; s += 2) put(2 * s, 3, HZ1 + 1, facing("mechanical:capital_sconce", S)); // a light either side of the doors
    }

    static final int KX = -14, KZ = -37, DECK = 31;

    /** The 32 cells along the inside of the keep tower's walls. */
    private static List<int[]> squarePath() {
        List<int[]> path = new ArrayList<>();
        for (int i = -4; i < 4; i++) path.add(new int[] {i, -4});
        for (int i = -4; i < 4; i++) path.add(new int[] {4, i});
        for (int i = 4; i > -4; i--) path.add(new int[] {i, 4});
        for (int i = 4; i > -4; i--) path.add(new int[] {-4, i});
        return path;
    }

    /** The old square tower behind the house, the castle's oldest and highest part: five floors round a winding stair. */
    private void keep() {
        for (int x = -5; x <= 5; x++)
            for (int z = -5; z <= 5; z++) {
                int ax = Math.abs(x), az = Math.abs(z);
                boolean wall = ax == 5 || az == 5;
                for (int y = wall ? -4 : 0; y < DECK; y++) {
                    boolean floor = y % 6 == 0;
                    if (wall) {
                        if (floor) put(KX + x, y, KZ + z, y == 0 ? COPING : TRIM); else ashlar(KX + x, y, KZ + z);
                    } else put(KX + x, y, KZ + z, floor ? y == 0 || y == DECK - 1 ? "mechanical:capital_paving_flag" : PLANKS : "air");
                }
                if (!wall) for (int y = DECK; y <= DECK + 3; y++) put(KX + x, y, KZ + z, "air");
            }
        for (int x = -6; x <= 6; x++)
            for (int z = -6; z <= 6; z++) {
                int ax = Math.abs(x), az = Math.abs(z);
                if (Math.max(ax, az) != 6) continue;
                Direction in = inward(x, z);
                int wx = KX + x, wz = KZ + z;
                if (ax >= 4 && az >= 4) { // clasping piers on the corners
                    for (int y = -4; y < DECK - 2; y++) if (!inHouse(wx, wz)) ashlar(wx, y, wz);
                } else if (wz < HZ0) {
                    walls2(wx, -4, 0, wz);
                    put(wx, 1, wz, stair(COPING, in, false));
                }
                put(wx, DECK - 2, wz, facing("mechanical:rampart_corbel", in.getOpposite()));
                put(wx, DECK - 1, wz, COPING);
                ashlar(wx, DECK, wz);
                int k = Math.floorMod(az == 6 && ax < 6 ? x : z, 3);
                if (k == 0) merlon(wx, DECK + 1, wz, in.getOpposite(), false, false); else put(wx, DECK + 1, wz, COPING + "_slab");
            }
        List<int[]> path = squarePath();
        int door = 0;
        for (int i = 0; i < path.size(); i++) if (path.get(i)[0] == -2 && path.get(i)[1] == 4) door = i;
        for (int f = 0; f < 5; f++) winding(path, KX, KZ, door - 12 + 13 * f, 1 + 6 * f, 7 + 6 * f, true);
        for (int f : new int[] {GROUND, FIRST, ATTIC}) for (int x = -3; x <= -2; x++) {
            for (int y = f; y <= f + 1; y++) put(KX + x, y, HZ0, "air");
            put(KX + x, f + 2, HZ0, COPING);
            put(KX + x, f - 1, HZ0, COPING);
            if (f == ATTIC) for (int y = f; y <= f + 2; y++) put(KX + x, y, HZ0 + 1, "air"); // under the low end of the roof
        }
        for (int f = 0; f < 5; f++) {
            int y = 2 + 6 * f;
            window(W, KX - 5, y, KZ, f < 2 ? 1 : 2, 3, false);
            window(N, KX, y, KZ - 5, f < 2 ? 1 : 2, 3, false);
            if (f > 0) window(E, KX + 5, y, KZ, f < 4 ? 1 : 2, 3, false);
            if (f > 3) window(S, KX, y, KZ + 5, 2, 3, false);
            put(KX, y + 3, KZ, "lantern[hanging=true]");
        }
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) { // a pepperpot on every corner
            int cx = KX + 6 * sx, cz = KZ + 6 * sz;
            ring(0, 2.3, (x, z) -> {
                for (int y = DECK - 2; y <= DECK + 4; y++)
                    if (y == DECK - 2) put(cx + x, y, cz + z, stair(COPING, inward(x, z), true));
                    else if (y == DECK - 1 || y == DECK + 4) put(cx + x, y, cz + z, COPING);
                    else ashlar(cx + x, y, cz + z);
            });
            put(cx, DECK - 3, cz, COPING);
            loop(cx + 2 * sx, DECK + 1, cz, 2, sx < 0 ? W : E);
            loop(cx, DECK + 1, cz + 2 * sz, 2, sz < 0 ? N : S);
            int tip = cone(cx, cz, 3.2, DECK + 5, 0.5);
            put(cx, tip, cz, "lightning_rod");
        }
        for (int y = DECK; y <= DECK + 9; y++) put(KX, y, KZ, "dark_oak_fence");
        m.flag(KX, DECK + 10, KZ, "_banner[rotation=4]");
    }

    /** Stacks over the hearths: the hall's, the kitchen's and the chambers'. */
    private void chimneys() {
        int[][] at = {{4, -33, 30}, {28, -24, 28}, {-28, -24, 28}, {28, -4, 24}, {-28, -4, 24}};
        for (int[] c : at) {
            boolean hall = c[0] == 4;
            int ox = hall ? 0 : Integer.signum(c[0]), oz = hall ? -1 : 0;
            for (int y = -4; y <= c[2]; y++) {
                int half = y < 10 ? 2 : y == 10 ? 2 : 1;
                for (int k = -half; k <= half; k++)
                    for (int d = y > 11 ? 0 : hall ? 0 : 1; d <= 1; d++) {
                        int x = c[0] + ox * d + (hall ? k : 0), z = c[1] + oz * d + (hall ? 0 : k);
                        if (half == 2 && Math.abs(k) == 2 && y == 10) put(x, y, z, stair(COPING, hall ? k < 0 ? E : W : k < 0 ? S : N, false));
                        else if (y == c[2] - 1) put(x, y, z, COPING);
                        else if (y == c[2]) put(x, y, z, k == 0 ? "mechanical:capital_chimney_pot" : COPING + "_slab");
                        else ashlar(x, y, z);
                    }
            }
        }
    }
}
