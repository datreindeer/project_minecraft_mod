package com.mechanical.village;

import static com.mechanical.village.TownWall.AIR;
import static com.mechanical.village.TownWall.cardinal;
import static com.mechanical.village.TownWall.coping;
import static com.mechanical.village.TownWall.copingSlab;
import static com.mechanical.village.TownWall.copingStair;
import static com.mechanical.village.TownWall.corbel;
import static com.mechanical.village.TownWall.loop;
import static com.mechanical.village.TownWall.stair;

import java.util.List;

import com.mechanical.capital.CapitalBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A round tower on a corner of {@link TownWall}: a door from the town side, a stair winding up along the wall past a store
 * and a guard room to the walk, which passes through, and on to the top: every second one a fighting floor under a tall
 * slate cone, the others open behind battlements with the town's flag.
 */
final class TownTower {
    static final double RADIUS = 5.5, REACH = 9;
    /** The top floor over the walk. */
    private static final int RISE = 6;
    /** The way round inside the wall, each cell beside the next; a quarter is six, angles growing from east to south. */
    private static final int[][] RING = new int[24][];

    static {
        int[][] quarter = {{3, 0}, {3, 1}, {2, 1}, {2, 2}, {1, 2}, {1, 3}};
        for (int i = 0; i < 24; i++) {
            int[] c = quarter[i % 6];
            for (int q = 0; q < i / 6; q++) c = new int[] {-c[1], c[0]};
            RING[i] = c;
        }
    }

    private final TownWall wall;
    private final int cx, cz, walk, floor, index;
    private final TownWall.Edge before, after;
    /** The way in from the town: the door's side, and the cell of the ring nearest to the true inward. */
    private final Direction door;
    private final int inward;

    TownTower(TownWall wall, int walk, TownWall.Edge before, TownWall.Edge after, int index) {
        this.wall = wall;
        this.cx = (int) Math.round(after.ax());
        this.cz = (int) Math.round(after.az());
        this.walk = walk;
        this.before = before;
        this.after = after;
        this.index = index;
        double ix = -before.nx() - after.nx(), iz = -before.nz() - after.nz();
        door = cardinal(ix, iz);
        int best = 0;
        for (int i = 1; i < 24; i++) if (along(RING[i], ix, iz) > along(RING[best], ix, iz)) best = i;
        inward = best;
        floor = wall.ground.applyAsInt(cx + 7 * door.getStepX(), cz + 7 * door.getStepZ());
    }

    private static double along(int[] c, double x, double z) {
        return (c[0] * x + c[1] * z) / Math.hypot(c[0], c[1]);
    }

    double off(double x, double z) {
        return wall.style == Medieval.Style.DESERT ? Math.max(Math.abs(x - cx), Math.abs(z - cz)) : Math.hypot(x - cx, z - cz); // the desert's towers are square
    }

    BlockPos doorstep() {
        return new BlockPos(cx + 7 * door.getStepX(), floor, cz + 7 * door.getStepZ());
    }

    BlockPos summit() {
        return new BlockPos(cx + 1, walk + RISE, cz);
    }

    private boolean roofed() {
        return index % 2 == 0 && wall.style != Medieval.Style.DESERT; // the desert's all flat, behind merlons
    }

    private int flag() {
        return roofed() ? walk + RISE + 20 : walk + RISE + 4;
    }

    void mark(List<BlockPos> banners) {
        banners.add(new BlockPos(cx, flag(), cz));
    }

    Medieval draw() {
        Medieval m = new Medieval(wall.style);
        int top = walk + RISE, steps = walk - floor, mid = steps >= 9 ? floor + 5 : floor;
        int way = 0;
        for (int i = 0; i < 24; i += 6) if (cardinal(RING[i][0], RING[i][1]) == door) way = inward + Math.floorMod(i - inward + 12, 24) - 12;
        // the stair's first cell: its head comes out just past the true inward, clear of the walk's doors, and it passes high over the way in
        int start = Math.min(inward + 4 - steps, way - 4);
        for (int x = cx - 8; x <= cx + 8; x++)
            for (int z = cz - 8; z <= cz + 8; z++) {
                double d = off(x, z);
                int g = wall.ground.applyAsInt(x, z);
                Direction out = cardinal(x - cx, z - cz);
                if (d <= RADIUS) {
                    boolean room = d <= RADIUS - 2;
                    for (int y = Math.min(g, floor) - 4; y < top; y++) {
                        boolean laid = y < floor || y == walk - 1 || y == top - 1;
                        m.set(x, y, z, !room || y < floor - 1 ? wall.stone(x, y, z, g) : laid ? wall.paving(x, y, z)
                                : y == mid - 1 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : AIR);
                    }
                    m.set(x, top, z, AIR);
                } else if (d <= RADIUS + 1) rim(m, x, z, g, top, out);
                else if (d <= RADIUS + 2 && !wall.inCurtain(x, z)) {
                    for (int y = g - 4; y < g; y++) m.set(x, y, z, wall.stone(x, y, z, g));
                    m.set(x, g, z, copingStair(out.getOpposite(), false));
                }
            }
        for (int k = 0; k < steps; k++) step(m, start + k, floor + k, k);
        for (int k = 0; k < RISE; k++) step(m, inward + 8 + k, walk + k, k);
        walkways(m);
        entrance(m);
        openings(m, mid);
        furnish(m, mid, start);
        if (roofed()) {
            cone(m, cx, cz, RADIUS + 2.2, top + 3, 2.1);
            m.set(cx, top + 19, cz, Blocks.DARK_OAK_FENCE.defaultBlockState());
            m.set(cx, top + 18, cz, Blocks.DARK_OAK_FENCE.defaultBlockState());
        } else {
            m.set(cx, top, cz, coping());
            for (int y = top + 1; y < top + 4; y++) m.set(cx, y, cz, Blocks.DARK_OAK_FENCE.defaultBlockState());
        }
        m.block(cx, flag(), cz, wall.arms.field().getSerializedName() + "_banner[rotation=4]");
        return m;
    }

    /** The ring a block outside the shaft: the battered foot, a drip course under the walk, the head standing out on corbels. */
    private void rim(Medieval m, int x, int z, int g, int top, Direction out) {
        if (!wall.inCurtain(x, z)) {
            for (int y = g - 4; y < g + 2; y++) m.set(x, y, z, wall.stone(x, y, z, g));
            m.set(x, g + 2, z, copingStair(out.getOpposite(), false));
            m.set(x, walk - 1, z, copingStair(out.getOpposite(), true));
        }
        m.set(x, top - 1, z, corbel(out));
        double turn = (Math.atan2(z - cz, x - cx) + Math.PI) / (2 * Math.PI) * 8;
        boolean gap = turn - Math.floor(turn) < 0.36;
        m.set(x, top, z, wall.stone(x, top, z, g));
        if (roofed()) {
            m.set(x, top + 1, z, gap ? AIR : wall.stone(x, top + 1, z, g));
            m.set(x, top + 2, z, coping());
        } else if (!gap) {
            m.set(x, top + 1, z, wall.stone(x, top + 1, z, g));
            m.set(x, top + 2, z, copingSlab());
        } else m.set(x, top, z, coping());
    }

    /** One step of the winding stair in cell i of the ring at y, the k:th of its flight, the way over it clear. */
    private void step(Medieval m, int i, int y, int k) {
        int[] c = RING[Math.floorMod(i, 24)], from = RING[Math.floorMod(i - 1, 24)];
        int x = cx + c[0], z = cz + c[1];
        m.set(x, y, z, stair(CapitalBlocks.COPING_STAIRS.get(), cardinal(c[0] - from[0], c[1] - from[1]), false));
        if (k > 0) m.set(x, y - 1, z, wall.paving(x, y - 1, z));
        for (int up = 1; up <= 3; up++) m.set(x, y + up, z, AIR);
    }

    /** Doorways three wide where the walk comes through the tower from either side. */
    private void walkways(Medieval m) {
        for (int x = cx - 5; x <= cx + 5; x++)
            for (int z = cz - 5; z <= cz + 5; z++) {
                double d = off(x, z);
                if (d > RADIUS || d <= RADIUS - 2) continue;
                for (double[] u : new double[][] {{after.ux(), after.uz()}, {-before.ux(), -before.uz()}}) {
                    if ((x - cx) * u[0] + (z - cz) * u[1] < 0 || Math.abs((x - cx) * u[1] - (z - cz) * u[0]) > 1.3) continue;
                    m.set(x, walk - 1, z, wall.paving(x, walk - 1, z));
                    for (int y = walk; y < walk + 3; y++) m.set(x, y, z, AIR);
                    m.set(x, walk + 3, z, coping());
                }
            }
    }

    private void entrance(Medieval m) {
        int dx = door.getStepX(), dz = door.getStepZ();
        for (int i = 4; i <= 7; i++)
            for (int y = floor; y <= floor + 2; y++) m.set(cx + dx * i, y, cz + dz * i, AIR);
        for (int i = 6; i <= 7; i++) { // the way in through the battered foot
            int x = cx + dx * i, z = cz + dz * i, g = wall.ground.applyAsInt(x, z);
            for (int y = g - 4; y < floor; y++) m.set(x, y, z, wall.paving(x, y, z));
        }
        m.block(cx + dx * 4, floor, cz + dz * 4, "spruce_door[half=lower,facing=" + door.getOpposite() + "]");
        m.block(cx + dx * 4, floor + 1, cz + dz * 4, "spruce_door[half=upper,facing=" + door.getOpposite() + "]");
        m.set(cx + dx * 4, floor + 2, cz + dz * 4, coping());
        m.set(cx + dx * 5, floor + 2, cz + dz * 5, coping());
        Direction side = door.getClockWise();
        m.set(cx + dx * 6 + side.getStepX(), floor + 3, cz + dz * 6 + side.getStepZ(), CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, door));
    }

    /** Arrow loops on every storey, where the wall or the town does not stand before them. */
    private void openings(Medieval m, int mid) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int x = cx + 5 * d.getStepX(), z = cz + 5 * d.getStepZ();
            if (wall.inCurtain(x + d.getStepX(), z + d.getStepZ())) continue;
            for (int y0 : new int[] {floor + 2, mid + 1, walk + 1}) {
                if (d == door && y0 < floor + 4) continue;
                for (int y = y0; y < y0 + 3; y++) {
                    m.set(x, y, z, loop(d));
                    m.set(x - d.getStepX(), y, z - d.getStepZ(), AIR);
                }
            }
        }
    }

    /** Stores below, a table and arms in the room above, light on every floor. */
    private void furnish(Medieval m, int mid, int start) {
        String[][] goods = {{"arrow_barrel", "crate", "keg", "sacks"}, {"weapon_rack", "melee_spear_rack", "armour", "arrow_barrel"}};
        for (int storey = 0; storey < (mid > floor ? 2 : 1); storey++)
            for (int i = 0; i < 4; i++) {
                int at = Math.floorMod(start + (storey == 0 ? 11 : 12) + 3 * i, 24);
                if (storey == 0 && Math.abs(Math.floorMod(at - inward + 12, 24) - 12) < 4) continue; // the way in
                int[] c = RING[at];
                BlockPos p = new BlockPos(cx + c[0], storey == 0 ? floor : mid, cz + c[1]);
                BlockState below = m.blocks.get(p.below());
                if (m.clear(p.getX(), p.getY(), p.getZ()) && below != null && !below.isAir()) m.piece(p.getX(), p.getY(), p.getZ(), goods[storey][i], cardinal(-c[0], -c[1]));
            }
        if (mid > floor) m.piece(cx, mid, cz, "guard_table", door);
        m.set(cx, mid > floor ? floor + 3 : floor, cz, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, mid > floor));
        m.set(cx, walk + RISE - 2, cz, Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
    }

    /** A steep slate cone from y0 up, its eaves at radius r, rising {@code steep} for every block in: a shell, each column topped with a stair. */
    static void cone(Medieval m, int cx, int cz, double r, int y0, double steep) {
        for (int x = cx - (int) r; x <= cx + (int) r; x++)
            for (int z = cz - (int) r; z <= cz + (int) r; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d > r) continue;
                int h = y0 + (int) (steep * (r - Math.max(d, 0.6)));
                for (int y = Math.max(y0, h - 2); y < h; y++) m.set(x, y, z, CapitalBlocks.SLATE.get().defaultBlockState());
                m.set(x, h, z, d < 0.5 ? CapitalBlocks.SLATE.get().defaultBlockState() : stair(CapitalBlocks.SLATE_STAIRS.get(), cardinal(cx - x, cz - z), false));
            }
    }
}
