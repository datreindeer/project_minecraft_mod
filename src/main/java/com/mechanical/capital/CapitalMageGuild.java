package com.mechanical.capital;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Magic Guild on its own hill west in the Capital (docs/capital-plan.md, "Magic Guild: bygget"): one very tall tower in
 * three narrowing stages under a violet spire, in the middle of a square of four ranges with a tower on each corner and the
 * gate through the east range, towards the town. It is built with the castle's own builders (CapitalCastle's halls, towers
 * and roofs) in the guild's look: pale stone, violet tiles and silver.
 */
final class CapitalMageGuild {
    /** The hill's middle (the plan's landmark 14), where the great tower stands. */
    static final int CX = -470, CZ = 8;
    /** The square: its outer faces lie H from the middle, the ranges are D deep, the corner towers stand T out. */
    private static final int H = 49, D = 15, T = 42;
    private static final double[] STAGE_R = {13.3, 10.8, 8.3};
    /** The stages' tops over the hill's floor: every eighth is a floor, so the stair runs through them all. */
    private static final int[] STAGE_TOP = {40, 72, 104};

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final CapitalCastle c;
    /** The hill's floor (the plan's level +30): the paving's y. */
    private final int g;

    private CapitalMageGuild(CapitalCastle c) {
        this.c = c;
        g = c.town + 6;
    }

    private static boolean solids;

    static List<CapitalCastle.Part> parts() {
        synchronized (CapitalCastle.SOLIDS) {
            if (!solids) { // no window of a range looks into a tower
                for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) CapitalCastle.SOLIDS.add(new double[] {CX + sx * T, CZ + sz * T, 10.3});
                solids = true;
            }
        }
        List<CapitalCastle.Part> list = new ArrayList<>();
        list.add(part("guild ranges", CX - H - 8, CZ - H - 8, CX + H + 8, CZ + H + 8, CapitalMageGuild::ranges));
        for (int sx = -1; sx <= 1; sx += 2)
            for (int sz = -1; sz <= 1; sz += 2) {
                int tx = CX + sx * T, tz = CZ + sz * T;
                list.add(part("guild corner tower " + sx + " " + sz, tx - 16, tz - 16, tx + 16, tz + 16, m -> m.corner(tx, tz)));
            }
        list.add(part("guild great tower", CX - 22, CZ - 22, CX + 22, CZ + 22, CapitalMageGuild::great));
        return list;
    }

    /** A part of the guild: built in the guild's look, whatever the thread built before. */
    private static CapitalCastle.Part part(String name, int x0, int z0, int x1, int z1, java.util.function.Consumer<CapitalMageGuild> build) {
        return new CapitalCastle.Part(name, x0, z0, x1, z1, c -> {
            CapitalCastle.LOOK.set(CapitalCastle.Looks.ARCANE);
            try {
                build.accept(new CapitalMageGuild(c));
            } finally {
                CapitalCastle.LOOK.remove();
            }
        });
    }

    // ------------------------------------------------------------------------------------------------ the square

    /** The four ranges, two storeys under steep violet roofs, an arcaded walk along the court; the gate through the east range. */
    private void ranges() {
        int x0 = CX - H, x1 = CX + H, z0 = CZ - H, z1 = CZ + H, in = T - 9; // a range runs between the corner towers
        CapitalCastle.Hall n = range(CX - in, z0, CX + in, z0 + D - 1, true), s = range(CX - in, z1 - D + 1, CX + in, z1, true);
        CapitalCastle.Hall w = range(x0, CZ - in, x0 + D - 1, CZ + in, false), e = range(x1 - D + 1, CZ - in, x1, CZ + in, false);
        arcade(n, Direction.SOUTH, -1);
        arcade(s, Direction.NORTH, -1);
        arcade(w, Direction.EAST, -1);
        arcade(e, Direction.WEST, in);
        // the gate: a pointed way through the east range on the hill's axis, the great tower's door straight ahead
        e.portal(Direction.EAST, in, 3, g + 8);
        e.portal(Direction.WEST, in, 3, g + 8);
        for (int x = e.x0 + 1; x <= e.x1 - 1; x++)
            for (int dz = -4; dz <= 4; dz++)
                for (int y = g + 1; y <= g + 8; y++) {
                    boolean open = Math.abs(dz) <= 3 && y <= g + 8 - Math.max(0, Math.abs(dz) - 1);
                    c.set(x, y, CZ + dz, open ? AIR : CapitalCastle.trim());
                }
        for (int x = e.x0 + 3; x <= e.x1 - 3; x += 4) // lights down the way
            for (int side = -1; side <= 1; side += 2) c.set(x, g + 4, CZ + side * 3, CapitalFurniture.of("lantern", Direction.NORTH, 0));
    }

    private CapitalCastle.Hall range(int x0, int z0, int x1, int z1, boolean alongX) {
        return c.hall(x0, z0, x1, z1, g).storeys(9, 8).windows(CapitalCastle.PAIR, CapitalCastle.PAIR).ridge(alongX, false, false).found(g - 5).rich(true, true, 2).build();
    }

    /** A walk along the face of h looking f: slender posts every fourth block under a lean-to roof of tiles, a lamp every eighth; none within 5 of {@code gate}. */
    private void arcade(CapitalCastle.Hall h, Direction f, int gate) {
        int len = h.length(f);
        for (int i = 0; i < len; i++) {
            if (gate >= 0 && Math.abs(i - gate) <= 5) continue;
            int m = i % 4;
            int[] p = h.at(f, i, 4);
            if (m == 0) {
                c.set(p[0], g + 1, p[1], CapitalCastle.trim());
                for (int y = g + 2; y <= g + 4; y++) c.set(p[0], y, p[1], CapitalCastle.post());
                c.set(p[0], g + 5, p[1], CapitalCastle.trim());
            } else if (m != 2) c.set(p[0], g + 5, p[1], CapitalCastle.step(m == 1 ? f.getCounterClockWise() : f.getClockWise(), true));
            c.set(p[0], g + 6, p[1], i % 8 == 0 ? CapitalCastle.gilt() : CapitalCastle.trim());
            for (int d = 1; d <= 5; d++) {
                int[] q = h.at(f, i, d);
                c.set(q[0], g + 8 - (d - 1) / 2, q[1], d == 5 ? CapitalCastle.slateSlab() : d % 2 == 1 ? CapitalCastle.slate() : CapitalCastle.slateStep(f.getOpposite()));
            }
            if (i % 8 == 2) {
                int[] q = h.at(f, i, 3);
                c.set(q[0], g + 6, q[1], CapitalFurniture.of("lantern", Direction.NORTH, 0));
            }
        }
    }

    /** A school's tower on a corner of the square: round, four floors over the ranges' eaves, a drum and a steep cone. */
    private void corner(int tx, int tz) {
        c.tower(tx, tz, 9.3, g - 5, g, g + 34, 8, 7, false, 2.8, 9);
        c.door(tx, tz, 9.3, CX, CZ, g + 1);
    }

    // ------------------------------------------------------------------------------------------------ the great tower

    /**
     * The great tower: three stages, each narrower than the one under it, a skirt of tiles and four turrets where one
     * stage gives way to the next, a silver course under every other floor, lit slits winding up it, and a spire with the
     * guild's crystal at its point.
     */
    private void great() {
        int y0 = g - 6;
        for (int t = 0; t < 3; t++) {
            int from = t == 0 ? y0 : g + STAGE_TOP[t - 1], top = g + STAGE_TOP[t];
            stage(STAGE_R[t], from, top, t == 0);
            if (t == 2) break;
            c.cone(CX, CZ, STAGE_R[t] + 1.7, top + 1, 1.3, false); // the skirt: the next stage rises through it
            for (int k = 0; k < 4; k++) { // turrets on the stage's shoulder: on the axes below, on the diagonals above
                double a = k * Math.PI / 2 + (t == 0 ? 0 : Math.PI / 4), rr = STAGE_R[t] + 0.5;
                c.bartizan(CX + (int) Math.round(Math.cos(a) * rr), CZ + (int) Math.round(Math.sin(a) * rr), top - 5, t == 0 ? 15 : 12);
            }
        }
        int top = g + STAGE_TOP[2];
        c.cone(CX, CZ, STAGE_R[2] + 1.7, top + 1, 3.6, false);
        new CapitalCastleRooms(c).tower(CX, CZ, STAGE_R[2], g, top, 8, 8); // one stair through all three stages
        for (Direction f : Direction.Plane.HORIZONTAL) { // the doors: the great one towards the gate, lesser ones to the court's other sides
            c.door(CX, CZ, STAGE_R[0], CX + f.getStepX() * 40, CZ + f.getStepZ() * 40, g + 1);
        }
    }

    /** One stage of the great tower from y0 up to top (a floor), its floors every eighth over the hill's. */
    private void stage(double r, int y0, int top, boolean foot) {
        int R = (int) Math.ceil(r) + 2;
        for (int x = CX - R; x <= CX + R; x++)
            for (int z = CZ - R; z <= CZ + R; z++) {
                double d = Math.hypot(x - CX, z - CZ);
                Direction o = CapitalCastle.out(x, z, CX, CZ);
                if (d <= r) {
                    boolean shell = d > r - 2;
                    for (int y = y0; y <= top; y++) {
                        int up = y - g;
                        boolean floor = up <= 0 || up % 8 == 0;
                        boolean band = up > 0 && (up % 16 == 14 || y == top - 2);
                        c.set(x, y, z, shell ? (band ? CapitalCastle.gilt() : CapitalCastle.wall()) : floor ? (up <= 0 ? CapitalCastle.wall() : CapitalFurniture.of("parquet", Direction.NORTH, 0)) : AIR);
                    }
                } else if (d <= r + 1) {
                    if (foot) {
                        for (int y = y0; y <= g + 1; y++) c.set(x, y, z, CapitalCastle.wall());
                        c.set(x, g + 2, z, CapitalCastle.step(o.getOpposite(), false));
                    }
                    for (int y = Math.max(y0, g) + 16; y < top - 4; y += 16) c.set(x, y, z, CapitalCastle.step(o.getOpposite(), true)); // a ledge every other floor
                    c.set(x, top, z, CapitalCastle.step(o.getOpposite(), true)); // the corbel course under the skirt
                }
            }
        for (int y = Math.max(y0, g) + 3, k = 0; y < top - 4; y += 8, k++) // lit slits, a floor's four a little round from the last floor's
            for (Direction f : Direction.Plane.HORIZONTAL) c.slit(CX, CZ, r, f, (k * 3 + f.get2DDataValue() * 2) % 5 - 2, y, 4, true);
    }
}
