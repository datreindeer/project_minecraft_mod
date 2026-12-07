package com.mechanical.capital;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The castle's insides: its halls lined in pale stone over panelling, parted into rooms through arched doorways, a
 * stair from floor to floor, beams and lights under every ceiling, each room fitted to its use; the throne hall; the
 * doors in from the yards; the towers' winding stairs.
 *
 * <p>Everything stands in what {@link CapitalCastle} built before it: furniture only goes into air on a firm floor, so a
 * tower bulging into a corner or a stair in the way simply leaves a gap.
 */
final class CapitalCastleRooms {
    /** A whole floor block (not a stair's hole, a step or a hearth's foot). */
    private static final CapitalSink.When FLOOR = (level, pos) -> level.getBlockState(pos).isCollisionShapeFullBlock(level, pos) && !level.getBlockState(pos.above()).isCollisionShapeFullBlock(level, pos.above());
    private static final CapitalSink.When SOLID = (level, pos) -> level.getBlockState(pos).isCollisionShapeFullBlock(level, pos);
    private static final CapitalSink.When INTO_AIR = (level, pos) -> level.getBlockState(pos).isAir(),
            STAND = (level, pos) -> level.getBlockState(pos).isAir()
                    && (level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP) || level.getBlockState(pos.below()).getBlock() instanceof CapitalFurniture.Piece),
            HANG = (level, pos) -> level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isFaceSturdy(level, pos.above(), Direction.DOWN),
            LINE = (level, pos) -> level.getBlockState(pos).is(CapitalBlocks.ROYAL_ASHLAR.get()) || level.getBlockState(pos).is(CapitalBlocks.ARCANE_ASHLAR.get());
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final CapitalCastle c;
    private final CapitalWall w;
    /** Floor cells kept clear of furniture (doorways, stair feet and heads): x, z and the floor's y packed. */
    private final Set<Long> clear = new HashSet<>();

    /** Those of whom the castle has one (the Steward, the Princess, the Warden...), as they are set. */
    private final Set<Object> once = new HashSet<>();

    CapitalCastleRooms(CapitalCastle c) {
        this.c = c;
        w = c.w;
    }

    // ------------------------------------------------------------------------------------------------ blocks

    /** Whether the Magic Guild is being fitted out: its own pale stone, wall fields, floor and silver, not the castle's. */
    private static boolean arcane() {
        return CapitalCastle.LOOK.get() == CapitalCastle.Looks.ARCANE;
    }

    private static BlockState pale() {
        return (arcane() ? CapitalBlocks.ARCANE_ASHLAR : CapitalBlocks.NOBLE_ASHLAR).get().defaultBlockState();
    }

    private static BlockState dressed() {
        return CapitalBlocks.NOBLE_DRESSED.get().defaultBlockState();
    }

    private static BlockState stair(Block b, Direction facing, boolean inverted) {
        return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, inverted ? Half.TOP : Half.BOTTOM);
    }

    private static BlockState paleStep(Direction facing, boolean inverted) {
        return stair(CapitalBlocks.NOBLE_DRESSED_STAIRS.get(), facing, inverted);
    }

    private static BlockState top(Block slab) {
        return slab.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP);
    }

    private static BlockState lantern(boolean hanging) {
        return Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, hanging);
    }

    private static BlockState candles(int n) {
        return Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, n).setValue(CandleBlock.LIT, true);
    }

    private static BlockState beam(Direction.Axis axis) {
        return CapitalBlocks.BEAM.get().defaultBlockState().setValue(BlockStateProperties.AXIS, axis);
    }

    private static BlockState barrel() {
        return com.mechanical.village.StorageBarrel.BLOCK.get().defaultBlockState();
    }

    private static BlockState panel() {
        return CapitalFurniture.of(arcane() ? "arcane_wall_field" : "panelling", Direction.NORTH, 0);
    }

    private static BlockState planks() {
        return arcane() ? CapitalBlocks.ARCANE_SILVERED.get().defaultBlockState() : Blocks.DARK_OAK_PLANKS.defaultBlockState();
    }

    private static long hash(int a, int b, int c) {
        long h = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L;
        h ^= h >>> 29;
        h *= 0xBF58476D1CE4E5B9L;
        return (h ^ h >>> 32) & 0x7FFFFFFF;
    }

    private static long key(int x, int y, int z) {
        return (long) (x + 8192) << 40 | (long) (z + 8192) << 20 | y & 0xFFFFF;
    }

    private void keep(int x, int y, int z) {
        clear.add(key(x, y, z));
    }

    /** A chandelier hung on {@code drop} of chain under (x, y, z). */
    private void chandelier(int x, int y, int z, int drop) {
        for (int i = 1; i <= drop; i++) w.set(x, y - i, z, Blocks.IRON_CHAIN.defaultBlockState());
        w.set(x, y - drop - 1, z, CapitalFurniture.of("chandelier", Direction.NORTH, 0));
    }

    /**
     * A straight flight h up from floor y: step i stands at (x + i * dx, z + i * dz) and its neighbour to the side
     * (sx, sz), solid under, three clear over (so it cuts its own way through the floor above); a rail round the hole.
     */
    private void flight(int x, int z, Direction up, int sx, int sz, int y, int h) { // the rail stands two to the side
        int dx = up.getStepX(), dz = up.getStepZ();
        for (int i = 0; i < h; i++)
            for (int k = 0; k <= 1; k++) {
                int px = x + dx * i + sx * k, pz = z + dz * i + sz * k;
                for (int yy = y + 1; yy <= y + i; yy++) w.set(px, yy, pz, pale());
                w.set(px, y + 1 + i, pz, paleStep(up, false));
                for (int yy = y + 2 + i; yy <= y + 4 + i; yy++) w.set(px, yy, pz, AIR);
            }
        for (int i = h - 5; i <= h - 2; i++) { // the rail on the floor above: along the open side, and across the low end
            if (i >= h - 4) w.set(x + dx * i + sx * 2, y + h + 1, z + dz * i + sz * 2, CapitalCastle.post());
            else for (int k = 0; k <= 2; k++) w.set(x + dx * i + sx * k, y + h + 1, z + dz * i + sz * k, CapitalCastle.post());
        }
        for (int k = -1; k <= 2; k++) {
            for (int i = -3; i <= -1; i++) keep(x + dx * i + sx * k, y, z + dz * i + sz * k); // its foot
            for (int i = h - 5; i <= h + 2; i++) keep(x + dx * i + sx * k, y + h, z + dz * i + sz * k); // its head, the hole
        }
    }

    // ------------------------------------------------------------------------------------------------ doors

    /**
     * A doorway into the hall on (x0, z0)..(x1, z1) through its face looking f, in the bay whose middle lies nearest
     * {@code near} along that face: three wide and four high under an eased head, framed in dressed stone under a
     * gilded lintel, a lantern each side; the way to it cleared.
     */
    void entry(int x0, int z0, int x1, int z1, int f0, int bay, Direction f, int near) {
        boolean alongX = f.getAxis() == Direction.Axis.Z;
        int len = alongX ? x1 - x0 + 1 : z1 - z0 + 1, n = Math.max(1, Math.round((len - 2) / (float) bay));
        Direction a = f.getClockWise();
        int ox = f == Direction.NORTH || f == Direction.WEST ? x0 : x1, oz = f == Direction.NORTH || f == Direction.EAST ? z0 : z1;
        int c = 0, best = Integer.MAX_VALUE;
        for (int k = 0; k < n; k++) {
            int b = 1 + Math.round(k * (len - 2) / (float) n), b1 = 1 + Math.round((k + 1) * (len - 2) / (float) n), m = (b + b1) / 2;
            int at = alongX ? ox + a.getStepX() * m : oz + a.getStepZ() * m;
            if (Math.abs(at - near) < best) {
                best = Math.abs(at - near);
                c = m;
            }
        }
        for (int i = c - 2; i <= c + 2; i++)
            for (int d = -3; d <= 3; d++) {
                int x = ox + a.getStepX() * i + f.getStepX() * d, z = oz + a.getStepZ() * i + f.getStepZ() * d;
                boolean jamb = Math.abs(i - c) == 2;
                if (d < -1) { // inside: kept clear
                    if (!jamb) keep(x, f0, z);
                    continue;
                }
                if (jamb) {
                    if (d == 0) for (int y = f0 + 1; y <= f0 + 5; y++) w.set(x, y, z, CapitalCastle.trim());
                    if (d == 1) {
                        w.set(x, f0 + 1, z, CapitalCastle.trim());
                        w.set(x, f0 + 2, z, lantern(false));
                    }
                    continue;
                }
                for (int y = f0 + 1; y <= f0 + 4; y++)
                    w.set(x, y, z, y == f0 + 4 && d == 0 && i != c ? CapitalCastle.step(i < c ? a.getOpposite() : a, true) : AIR);
                if (d == 0) w.set(x, f0 + 5, z, CapitalCastle.gilt());
            }
    }

    // ------------------------------------------------------------------------------------------------ rooms

    /** A room's floor box in its hall's frame: a runs along the hall, b across it; y its floor block, h up to its ceiling block. */
    private final class Room {
        final int a0, a1, b0, b1, y, h;
        final boolean ax;
        /** The long side that is the hall's outer wall (0: b0, 1: b1): beds and hearths stand against it. */
        final int out;

        Room(int a0, int a1, int b0, int b1, int y, int h, boolean ax, int out) {
            this.a0 = a0;
            this.a1 = a1;
            this.b0 = b0;
            this.b1 = b1;
            this.y = y;
            this.h = h;
            this.ax = ax;
            this.out = out;
        }

        int x(int a, int b) {
            return ax ? a : b;
        }

        int z(int a, int b) {
            return ax ? b : a;
        }

        Direction da(int sign) {
            return ax ? (sign > 0 ? Direction.EAST : Direction.WEST) : (sign > 0 ? Direction.SOUTH : Direction.NORTH);
        }

        Direction db(int sign) {
            return ax ? (sign > 0 ? Direction.SOUTH : Direction.NORTH) : (sign > 0 ? Direction.EAST : Direction.WEST);
        }

        int midA() {
            return (a0 + a1) / 2;
        }

        int midB() {
            return (b0 + b1) / 2;
        }

        boolean in(int a, int b) {
            return a >= a0 && a <= a1 && b >= b0 && b <= b1;
        }

        boolean free(int a, int b) {
            return in(a, b) && !clear.contains(key(x(a, b), y, z(a, b)));
        }

        long r(int a, int b, int salt) {
            return hash(x(a, b) * 31 + salt, y, z(a, b));
        }

        /** The floor cells something of this room's stands on, so groups of furniture are set only on open floor. */
        final Set<Long> used = new HashSet<>();

        boolean open(int a, int b) {
            return in(a, b) && free(a, b) && !used.contains((long) a << 32 | b & 0xFFFFFFFFL);
        }

        void put(int a, int dy, int b, BlockState s) {
            if (dy >= 1) used.add((long) a << 32 | b & 0xFFFFFFFFL);
            w.set(x(a, b), y + dy, z(a, b), s);
        }

        /**
         * Furniture in groups over the open floor, so a great room is not one bare carpet: a small table between two
         * chairs, a chess table and its stools, music, a planted urn; none in the way down the room's middle.
         */
        void groups() {
            for (int a = a0 + 3; a <= a1 - 3; a += 5)
                for (int b = b0 + 3; b <= b1 - 3; b += 5) {
                    if (Math.abs(b - midB()) <= 1) continue;
                    boolean clear = true;
                    for (int i = -1; i <= 1 && clear; i++) for (int j = -1; j <= 1 && clear; j++) clear = open(a + i, b + j);
                    if (!clear) continue;
                    switch ((int) (r(a, b, 61) % 6)) {
                        case 0, 1 -> {
                            piece(a, b, "side_table", Direction.NORTH, (int) (r(a, b, 62) % 4));
                            chair(a - 1, b, da(1));
                            chair(a + 1, b, da(-1));
                            piece(a, b + 1, "stool", Direction.NORTH, 0);
                        }
                        case 2 -> {
                            piece(a, b, "chess_table", Direction.NORTH, 0);
                            chair(a, b - 1, db(1));
                            chair(a, b + 1, db(-1));
                        }
                        case 3 -> {
                            piece(a, b, "harp", da(1), 0);
                            piece(a + 1, b + 1, "music_stand", da(-1), 0);
                            piece(a - 1, b, "stool", Direction.NORTH, 0);
                        }
                        case 4 -> {
                            piece(a, b, "urn", Direction.NORTH, 2 + (int) (r(a, b, 63) % 2));
                            piece(a - 1, b, "stool", Direction.NORTH, 0);
                            piece(a + 1, b, "stool", Direction.NORTH, 0);
                        }
                        default -> {
                            piece(a, b, "candelabra", Direction.NORTH, 0);
                            chair(a - 1, b - 1, da(1));
                            chair(a + 1, b - 1, da(-1));
                            piece(a, b - 1, "side_table", Direction.NORTH, 2);
                        }
                    }
                }
        }

        /** s at (a, b), dy over the floor block, where there is air on something firm and the floor is not kept clear. */
        void on(int a, int dy, int b, BlockState s) {
            if (!free(a, b)) return;
            used.add((long) a << 32 | b & 0xFFFFFFFFL);
            w.setIf(x(a, b), y + dy, z(a, b), s, STAND);
        }

        void air(int a, int dy, int b, BlockState s) {
            if (in(a, b)) w.setIf(x(a, b), y + dy, z(a, b), s, INTO_AIR);
        }

        /** The cell t along wall {@code side} (0: b0, 1: b1, 2: a0, 3: a1), d in from it. */
        int[] wall(int side, int t, int d) {
            return side == 0 ? new int[] {a0 + t, b0 + d} : side == 1 ? new int[] {a0 + t, b1 - d} : side == 2 ? new int[] {a0 + d, b0 + t} : new int[] {a1 - d, b0 + t};
        }

        int span(int side) {
            return side < 2 ? a1 - a0 + 1 : b1 - b0 + 1;
        }

        /** The way into the room from wall {@code side}. */
        Direction into(int side) {
            return side == 0 ? db(1) : side == 1 ? db(-1) : side == 2 ? da(1) : da(-1);
        }

        BlockState pc(String name, Direction f, int part) {
            return CapitalFurniture.of(name, f, part);
        }

        /** The facing of a jointed piece (a table, a bench) that runs along the hall, its left end at the low end. */
        Direction alongA() {
            return da(1).getCounterClockWise();
        }

        void piece(int a, int b, String name, Direction f, int part) {
            on(a, 1, b, pc(name, f, part));
        }

        /** A chair at (a, b), the sitter looking {@code f}. */
        void chair(int a, int b, Direction f) {
            piece(a, b, "chair", f, 0);
        }

        /**
         * A jointed piece (table, bench, pew, altar) of n blocks from (a, b), stepping (sa, sb), its front looking f:
         * each unbroken stretch of free floor gets its two ends and its middles.
         */
        void line(int a, int b, int sa, int sb, int n, String name, Direction f, int dy) {
            boolean[] ok = new boolean[n];
            for (int i = 0; i < n; i++) ok[i] = free(a + sa * i, b + sb * i);
            for (int i = 0; i < n; i++) used.add((long) (a + sa * i) << 32 | (b + sb * i) & 0xFFFFFFFFL);
            boolean leftFirst = (sa != 0 ? da(sa) : db(sb)) == f.getClockWise();
            for (int i = 0; i < n; i++) {
                if (!ok[i]) continue;
                boolean before = i > 0 && ok[i - 1], after = i < n - 1 && ok[i + 1];
                int part = !before && !after ? 0 : before && after ? 2 : (!before) == leftFirst ? 1 : 3;
                on(a + sa * i, dy, b + sb * i, pc(name, f, part));
            }
        }

        /** A long table from a = t0 to t1 at b, laid, a bench down each side. */
        void table(int t0, int t1, int b, boolean benches) {
            line(t0, b, 1, 0, t1 - t0 + 1, "table", alongA(), 1);
            if (benches) {
                line(t0 + 1, b - 1, 1, 0, t1 - t0 - 1, "bench", alongA(), 1);
                line(t0 + 1, b + 1, 1, 0, t1 - t0 - 1, "bench", alongA(), 1);
            }
            for (int a = t0; a <= t1; a++) {
                long r = r(a, b, 1) % 5;
                Direction f = r(a, b, 2) % 2 == 0 ? db(1) : db(-1);
                if ((a - t0) % 4 == 1) on(a, 2, b, pc("tableware", f, 2)); // a candlestick
                else if (r < 2) on(a, 2, b, pc("tableware", f, 0));
                else if (r == 2) on(a, 2, b, pc("tableware", f, 1));
            }
        }

        /** A writing desk against wall {@code side} at t along it, its chair before it. */
        void desk(int side, int t) {
            int[] p = wall(side, t, 0), q = wall(side, t, 1);
            piece(p[0], p[1], "desk", into(side), 0);
            chair(q[0], q[1], into(side).getOpposite());
        }

        /** A bed, its head against wall {@code side} at t along it. */
        void bed(int side, int t, String name) {
            int[] head = wall(side, t, 0), foot = wall(side, t, 1);
            if (!free(head[0], head[1]) || !free(foot[0], foot[1])) return;
            Direction f = into(side).getOpposite();
            on(head[0], 1, head[1], pc(name, f, 1));
            on(foot[0], 1, foot[1], pc(name, f, 0));
        }

        void stack(int a, int b, BlockState s, int n) {
            for (int i = 1; i <= n; i++) on(a, i, b, s);
        }

        /** Stores at (a, b): crates stacked, sacks, a barrel, by the cell's own lot. */
        void stores(int a, int b, int salt) {
            long r = r(a, b, salt) % 8;
            if (r < 3) for (int i = 1; i <= 1 + r % 3; i++) on(a, i, b, pc("crate", Direction.from2DDataValue((int) (r(a, i, b) % 4)), 0));
            else if (r < 5) piece(a, b, "sacks", Direction.from2DDataValue((int) (r % 4)), 0);
            else if (r < 7) stack(a, b, barrel(), r == 5 ? 2 : 1);
            else piece(a, b, "coffer", db(1), 0);
        }

        /** Something on wall {@code side} at t along it, dy up: a piece that hangs on the wall behind it. */
        void hung(int side, int t, int dy, String name, int part) {
            int[] p = wall(side, t, 0);
            if (in(p[0], p[1]) && dy < h) w.setIf(x(p[0], p[1]), y + dy, z(p[0], p[1]), pc(name, into(side), part), INTO_AIR);
        }

        /** Tapestries down wall {@code side}, one every {@code every} along it, their rods high on the wall. */
        void tapestries(int side, int every) {
            if (h < 6) return;
            for (int t = every / 2, n = 0; t < span(side); t += every, n++) hung(side, t, Math.min(h - 2, 5), "tapestry", (int) ((n + r(a0, b0, side)) % 4));
        }

        /**
         * A fireplace against wall {@code side} at t along it: its jambs and hearth, the mantel over them, a shield
         * over that, the floor before it kept clear.
         */
        void hearth(int side, int t) {
            Direction in = into(side), stepT = side < 2 ? da(1) : db(1);
            int leftK = stepT == in.getCounterClockWise() ? 1 : -1;
            for (int k = -1; k <= 1; k++) {
                int[] p = wall(side, t + k, 0);
                if (!free(p[0], p[1])) return;
            }
            for (int k = -1; k <= 1; k++) {
                int[] p = wall(side, t + k, 0), q = wall(side, t + k, 1);
                put(p[0], 1, p[1], pc("fireplace", in, k == 0 ? 1 : k == leftK ? 0 : 2));
                if (h > 3) put(p[0], 2, p[1], pc("fireplace", in, 3));
                keep(x(p[0], p[1]), y, z(p[0], p[1]));
                keep(x(q[0], q[1]), y, z(q[0], q[1]));
            }
            if (h > 5) hung(side, t, 4, "shield", 0);
        }

        /** A bookcase n high in each of k cells from t along wall {@code side}, its top block corniced. */
        void bookcases(int side, int t, int k, int n) {
            for (int i = 0; i < k; i++) {
                int[] p = wall(side, t + i, 0);
                for (int dy = 1; dy <= n; dy++) on(p[0], dy, p[1], pc("bookcase", into(side), dy == n ? 1 : 0));
            }
        }

        /** A carpet over the box, woven into the floor blocks themselves so the furniture stands on it: a field inside a gold border. */
        void rug(int ra0, int ra1, int rb0, int rb1) {
            ra0 = Math.max(a0, ra0);
            ra1 = Math.min(a1, ra1);
            rb0 = Math.max(b0, rb0);
            rb1 = Math.min(b1, rb1);
            for (int a = ra0; a <= ra1; a++)
                for (int b = rb0; b <= rb1; b++) {
                    Direction ea = a == ra0 ? da(-1) : a == ra1 ? da(1) : null, eb = b == rb0 ? db(-1) : b == rb1 ? db(1) : null;
                    BlockState s;
                    String carpet = arcane() ? "arcane_carpet" : "carpet";
                    if (ea == null && eb == null) s = pc(carpet, Direction.NORTH, 0);
                    else if (ea == null || eb == null) s = pc(carpet, ea == null ? eb : ea, 1);
                    else s = pc(carpet, ea.getCounterClockWise() == eb ? ea : eb, 2); // the corner's borders: its facing and the side to its left
                    w.setIf(x(a, b), y, z(a, b), s, FLOOR); // woven into the floor, so the furniture stands on it
                }
        }

        /** Where a hearth can stand on an end wall clear of its doorway: a quarter along it. */
        int quarter(int side) {
            return span(side) / 4;
        }

        /** Someone of the household on the open floor nearest (a, b), facing f. */
        void folk(int a, int b, Direction f, CapitalCastleFolk.Who who) {
            for (int r = 0; r <= 3; r++)
                for (int i = -r; i <= r; i++)
                    for (int j = -r; j <= r; j++) {
                        if (Math.max(Math.abs(i), Math.abs(j)) != r || !open(a + i, b + j)) continue;
                        used.add((long) (a + i) << 32 | (b + j) & 0xFFFFFFFFL);
                        CapitalCastleFolk.set(w, x(a + i, b + j), y + 1, z(a + i, b + j), f, who);
                        return;
                    }
        }

        /** n mages of a school at work in its hall. */
        private void mages(MageKind kind, int n) {
            int q = Math.max(2, (a1 - a0) / 4);
            folk(midA() - q, midB() + 1, da(1), CapitalCastleFolk.mage(kind));
            if (n > 1) folk(midA() + q, midB() - 1, da(-1), CapitalCastleFolk.mage(kind));
        }

        /** The room's fittings, then the people who belong in it. */
        void furnish(String theme) {
            fittings(theme);
            people(theme);
        }

        /** Who is found in a room of this theme; the lesser rooms only now and then, the royal family and the high officers once. */
        private void people(String theme) {
            int ma = midA(), mb = midB(), q = Math.max(2, (a1 - a0) / 4);
            long h = r(ma, mb, 91);
            Direction in = db(out == 0 ? 1 : -1), back = in.getOpposite();
            switch (theme) {
                case "banquet" -> {
                    folk(ma - q, mb + 2, back, CapitalCastleFolk.court(CourtKind.FOOTMAN));
                    folk(ma + q, mb - 2, in, CapitalCastleFolk.court(CourtKind.MAID));
                }
                case "mess" -> {
                    folk(ma - q, mb + 2, back, CapitalCastleFolk.town(TownRole.SOLDIER));
                    folk(ma + q, mb - 2, in, CapitalCastleFolk.town(TownRole.SOLDIER));
                    folk(ma, mb + 2, back, CapitalCastleFolk.town(TownRole.DICER));
                }
                case "kitchen" -> {
                    folk(ma - q, mb, in, CapitalCastleFolk.worker(WorkerJob.COOK));
                    folk(ma + q, mb, back, CapitalCastleFolk.worker(WorkerJob.COOK));
                    folk(ma, mb + 2, in, CapitalCastleFolk.worker(WorkerJob.BAKER));
                    folk(ma, mb - 2, back, CapitalCastleFolk.court(CourtKind.MAID));
                }
                case "store", "winecellar" -> {
                    if (h % 3 == 0) folk(ma, mb, in, CapitalCastleFolk.worker(WorkerJob.CARETAKER));
                }
                case "armoury" -> folk(ma, mb, in, CapitalCastleFolk.guard(h % 2 == 0 ? GuardKind.HALBERDIER : GuardKind.SPEARMAN));
                case "library" -> {
                    folk(ma - q, mb, in, CapitalCastleFolk.town(once.add(TownRole.LIBRARIAN) ? TownRole.LIBRARIAN : TownRole.SCHOLAR));
                    if (h % 2 == 0) folk(ma + q, mb, back, CapitalCastleFolk.worker(WorkerJob.SCRIBE));
                }
                case "council" -> {
                    folk(ma - q, mb, in, CapitalCastleFolk.worker(WorkerJob.SCRIBE));
                    if (once.add(CourtKind.STEWARD)) folk(ma, mb + 2, back, CapitalCastleFolk.court(CourtKind.STEWARD));
                    else folk(ma, mb + 2, back, CapitalCastleFolk.town(TownRole.MAPMAKER));
                }
                case "solar" -> {
                    if (once.add(CourtKind.PRINCESS)) folk(ma, mb + 2, in, CapitalCastleFolk.court(CourtKind.PRINCESS));
                    folk(ma + q, mb, back, CapitalCastleFolk.court(h % 3 == 0 ? CourtKind.FOOTMAN : CourtKind.MAID));
                }
                case "royal" -> {
                    folk(ma, mb, in, CapitalCastleFolk.guard(GuardKind.ROYAL_GUARD));
                    folk(ma + q, mb + 2, back, CapitalCastleFolk.court(CourtKind.MAID));
                }
                case "chamber" -> {
                    if (h % 4 == 0) folk(ma, mb, in, CapitalCastleFolk.worker(h % 8 == 0 ? WorkerJob.CLEANER : WorkerJob.CANDLEKEEPER));
                }
                case "dormitory" -> {
                    if (h % 3 == 0) folk(ma, mb, in, CapitalCastleFolk.worker(h % 2 == 0 ? WorkerJob.LAUNDRESS : WorkerJob.CLEANER));
                }
                case "treasury" -> {
                    folk(ma - q, mb, in, CapitalCastleFolk.guard(GuardKind.ROYAL_SHIELD));
                    folk(ma + q, mb, in, CapitalCastleFolk.guard(GuardKind.ROYAL_SHIELD));
                    folk(ma, mb + 2, back, CapitalCastleFolk.town(TownRole.MONEYCOUNTER));
                }
                case "guard" -> {
                    folk(ma - q, mb + 2, back, CapitalCastleFolk.guard(once.add(GuardKind.SERGEANT) ? GuardKind.SERGEANT : GuardKind.SPEARMAN));
                    if (h % 2 == 0) folk(ma + q, mb - 2, in, CapitalCastleFolk.guard(GuardKind.CROSSBOWMAN));
                }
                case "chapel" -> {
                    folk(a1 - 4, mb, da(-1), CapitalCastleFolk.cleric(ClericKind.PRIEST));
                    folk(ma, mb + 2, da(1), CapitalCastleFolk.cleric(ClericKind.CHORISTER));
                    folk(ma - q, mb - 2, da(1), CapitalCastleFolk.cleric(ClericKind.SISTER));
                }
                case "stable" -> {
                    folk(ma, mb, in, CapitalCastleFolk.town(TownRole.STABLEMASTER));
                    folk(ma - q, mb, back, CapitalCastleFolk.worker(WorkerJob.STABLEHAND));
                    folk(ma + q, mb, back, CapitalCastleFolk.worker(WorkerJob.STABLEHAND));
                }
                case "forge" -> {
                    folk(ma - q, mb, in, CapitalCastleFolk.worker(WorkerJob.BLACKSMITH));
                    folk(ma + q, mb, back, CapitalCastleFolk.worker(WorkerJob.BLACKSMITH));
                }
                case "dungeon" -> {
                    folk(ma, mb, in, CapitalCastleFolk.town(once.add(TownRole.WARDEN) ? TownRole.WARDEN : TownRole.JAILER));
                    if (h % 2 == 0) folk(ma + q, mb, back, CapitalCastleFolk.town(TownRole.JAILER));
                }
                case "crypt" -> folk(ma, mb, da(1), CapitalCastleFolk.cleric(ClericKind.MONK));
                case "pyro" -> mages(MageKind.PYROMANCER, 2);
                case "frost" -> mages(MageKind.CRYOMANCER, 2);
                case "storm" -> mages(MageKind.STORMCALLER, 2);
                case "geo" -> mages(MageKind.GEOMANCER, 2);
                case "illusion" -> mages(MageKind.ILLUSIONIST, 2);
                case "summon" -> mages(MageKind.SUMMONER, 2);
                case "enchant" -> mages(MageKind.ENCHANTER, 2);
                case "alchemy" -> mages(MageKind.ALCHEMIST, 2);
                case "healing" -> mages(MageKind.HEALER, 1);
                case "scriptorium" -> {
                    mages(MageKind.ARCHIVIST, 1);
                    folk(ma + q, mb, back, CapitalCastleFolk.mage(MageKind.APPRENTICE));
                }
                case "lecture" -> {
                    folk(a0 + 3, mb, da(1), CapitalCastleFolk.mage(MageKind.DIVINER));
                    for (int k = -1; k <= 1; k++) folk(ma + k * 2, mb + k, da(-1), CapitalCastleFolk.mage(MageKind.APPRENTICE));
                }
                case "gateway" -> {
                    folk(ma, b0 + 1, db(1), CapitalCastleFolk.mage(MageKind.WARDEN));
                    folk(ma, b1 - 1, db(-1), CapitalCastleFolk.mage(MageKind.WARDEN));
                }
                default -> {
                }
            }
        }

        /**
         * A piece by its spec at (a, b), its front looking f: "name" (part 0), "name*4" (one of 4 looks, by idx), "name#1" (that
         * part), "name:2" (two or three cells tall, parts from the floor up).
         */
        void item(int a, int b, String spec, Direction f, int idx) {
            int i = spec.indexOf(':');
            if (i >= 0) {
                String n = spec.substring(0, i);
                if (!open(a, b)) return;
                for (int k = 0; k < spec.charAt(i + 1) - '0'; k++) on(a, 1 + k, b, pc(n, f, k));
                return;
            }
            i = Math.max(spec.indexOf('*'), spec.indexOf('#'));
            if (i < 0) piece(a, b, spec, f, 0);
            else piece(a, b, spec.substring(0, i), f, spec.charAt(i) == '#' ? spec.charAt(i + 1) - '0' : idx % (spec.charAt(i + 1) - '0'));
        }

        /** Pieces down wall {@code side}, one every third block, taken in turn from specs (null: a gap). */
        void along(int side, String... specs) {
            for (int t = 2, k = 0; t <= span(side) - 3; t += 3, k++) {
                String spec = specs[k % specs.length];
                int[] p = wall(side, t, 0);
                if (spec != null) item(p[0], p[1], spec, into(side), k / specs.length + k);
            }
        }

        /** Hung pieces down wall {@code side} at dy, one every {@code every}, a look each in turn. */
        void hang(int side, int every, int dy, String name, int looks) {
            for (int t = 3, k = 0; t <= span(side) - 3; t += every, k++) hung(side, t, dy, name, k % looks);
        }

        /** A circle drawn on the floor, 2n by 2n blocks with its middle at the corner of (a, b): the piece's four quadrants. */
        void circle(int a, int b, String name) {
            int wx = Math.min(x(a, b), x(a - 1, b - 1)), wz = Math.min(z(a, b), z(a - 1, b - 1));
            for (int i = 0; i <= 1; i++)
                for (int j = 0; j <= 1; j++) w.setIf(wx + i, y + 1, wz + j, pc(name, Direction.NORTH, i + 2 * j), STAND);
            for (int i = -1; i <= 0; i++) for (int j = -1; j <= 0; j++) used.add((long) (a + i) << 32 | (b + j) & 0xFFFFFFFFL);
        }

        /** Standing lamps in the room's corners and by its long walls' middles. */
        void lamps() {
            for (int[] p : new int[][] {{a0, b0}, {a0, b1}, {a1, b0}, {a1, b1}}) item(p[0], p[1], "arcane_lamp:3", Direction.NORTH, 0);
        }

        /**
         * A school's hall: its circle in the middle of the floor with {@code heart} beside it, what the school works with down
         * the outer wall, its books and desks down the inner, charts over them, lamps in the corners.
         */
        void school(String circle, String heart, String[] outer, String[] inner) {
            int ma = midA(), mb = midB(), far = out == 0 ? 1 : 0;
            lamps();
            if (circle != null) circle(ma, mb, circle);
            if (heart != null) {
                item(ma - 3, mb, heart, da(1), 0);
                item(ma + 2, mb, heart, da(-1), 1);
            }
            along(out, outer);
            along(far, inner);
            for (int side = -1; side <= 1; side += 2) { // a master's desk and a bench for those who watch, either side of the circle
                int a = ma + side * 6;
                if (a - 1 <= a0 + 1 || a + 1 >= a1 - 1) continue;
                item(a, mb - 1, "arcane_desk", da(-side), 0);
                item(a + side, mb - 1, "arcane_chair", da(-side), 0);
                line(a, mb + 1, 0, 1, 2, "arcane_bench", da(-side), 1);
            }
            for (int side = 2; side <= 3; side++) { // the guild's banner either side of each end wall's middle
                int[] p = wall(side, span(side) / 2 - 2, 0), q = wall(side, span(side) / 2 + 2, 0);
                item(p[0], p[1], "arcane_banner_stand:2", into(side), 0);
                item(q[0], q[1], "arcane_banner_stand:2", into(side), 0);
            }
            hang(far, 4, 3, "arcane_star_chart", 4);
            for (int side = 2; side <= 3; side++) // the guild's moon and star on each end wall, over the banners' heads
                for (int k = 0; k <= 1; k++) hung(side, span(side) / 2, 4 + k, "arcane_tapestry", k);
            hang(2, 4, 3, "arcane_sconce", 1);
            hang(3, 4, 3, "arcane_sconce", 1);
        }

        /** The guild's rooms; false if theme is not one of them. */
        boolean guild(String theme) {
            int ma = midA(), mb = midB(), far = out == 0 ? 1 : 0;
            String rack = "arcane_scroll_rack*4", desk = "arcane_desk", staffs = "arcane_staff_rack*2";
            switch (theme) {
                case "pyro" -> school("arcane_rune_circle", "arcane_flame_brazier", new String[] {"arcane_target#0", "arcane_flame_brazier", staffs}, new String[] {rack, desk, rack});
                case "frost" -> school("arcane_rune_circle", "arcane_ice_sculpture:2", new String[] {"arcane_target#1", "arcane_frost_brazier", "arcane_ice_sculpture:2"}, new String[] {rack, desk, staffs});
                case "storm" -> school("arcane_rune_circle", "arcane_lightning_rod:2", new String[] {"arcane_storm_jar", "arcane_lightning_rod:2", "arcane_target#0"}, new String[] {rack, desk, staffs});
                case "geo" -> school(null, null, new String[] {"arcane_geode*2", "arcane_wand_case", "arcane_geode*2"}, new String[] {rack, desk, staffs});
                case "illusion" -> school("arcane_rune_circle", "arcane_floating_books", new String[] {"arcane_mirror:2", "arcane_crystal_ball", "arcane_mirror:2"}, new String[] {"arcane_mirror:2", desk, rack});
                case "summon" -> school("arcane_summoning_circle", "arcane_tome_stand", new String[] {"arcane_stone_circle:2", "arcane_flame_brazier", "arcane_stone_circle:2"}, new String[] {rack, "arcane_tome_stand", staffs});
                case "enchant" -> school("arcane_rune_circle", "arcane_focus:2", new String[] {"arcane_wand_case", "arcane_tome_stand", staffs}, new String[] {rack, desk, "arcane_floating_books"});
                case "alchemy" -> {
                    lamps();
                    for (int t = 2; t + 3 <= span(out) - 3; t += 6) { // benches of glass down the outer wall, a still between them
                        int[] p = wall(out, t, 0), q = wall(out, t + 4, 0);
                        line(p[0], p[1], 1, 0, 4, "arcane_alchemy_bench", into(out), 1);
                        item(q[0], q[1], "arcane_alembic", into(out), 0);
                    }
                    along(far, "arcane_herb_rack*4", "arcane_cauldron", rack);
                    hang(far, 3, 3, "arcane_potion_shelf", 4);
                    hang(out, 3, 3, "arcane_potion_shelf", 4);
                    item(ma, mb, "arcane_cauldron", Direction.NORTH, 0);
                    item(ma + 2, mb, "arcane_crystal_ball", Direction.NORTH, 0);
                }
                case "healing" -> {
                    lamps();
                    for (int t = 2; t <= span(out) - 3; t += 3) bed(out, t, "arcane_healer_bed");
                    along(far, "arcane_herb_rack*4", "arcane_alembic", desk);
                    hang(far, 3, 3, "arcane_potion_shelf", 4);
                    hang(2, 4, 3, "arcane_sconce", 1);
                    hang(3, 4, 3, "arcane_sconce", 1);
                    rug(a0 + 2, a1 - 2, mb, mb + 1);
                }
                case "lecture" -> { // benches in rows before the master's book, charts on the walls
                    lamps();
                    item(a0 + 2, mb, "arcane_tome_stand", da(1), 0);
                    item(a0 + 1, mb - 2, "arcane_orrery:2", da(1), 0);
                    item(a0 + 1, mb + 2, "arcane_banner_stand:2", da(1), 0);
                    for (int a = a0 + 5; a <= a1 - 2; a += 2)
                        for (int side = -1; side <= 1; side += 2)
                            line(a, side < 0 ? b0 + 1 : mb + 2, 0, 1, side < 0 ? mb - 2 - b0 : b1 - mb - 2, "arcane_bench", da(-1), 1);
                    hang(0, 4, 3, "arcane_star_chart", 4);
                    hang(1, 4, 3, "arcane_star_chart", 4);
                }
                case "scriptorium" -> { // writing desks down both walls, the racks at the ends, books that will not lie still
                    lamps();
                    for (int side = 0; side <= 1; side++)
                        for (int t = 2; t <= span(side) - 3; t += 3) {
                            int[] p = wall(side, t, 0), q = wall(side, t, 1);
                            item(p[0], p[1], desk, into(side), 0);
                            item(q[0], q[1], "arcane_chair", into(side).getOpposite(), 0);
                        }
                    along(3, rack, rack);
                    item(ma, mb, "arcane_floating_books", Direction.NORTH, 0);
                    item(ma + 4, mb, "arcane_astrolabe", Direction.NORTH, 0);
                    rug(a0 + 2, a1 - 2, mb - 1, mb + 1);
                }
                case "gateway" -> { // the way through: banners and lamps along its sides, nothing in the way
                    for (int side = 2; side <= 3; side++) {
                        for (int t = 1; t <= span(side) - 2; t += 3) {
                            int[] p = wall(side, t, 0);
                            item(p[0], p[1], t % 2 == 1 ? "arcane_banner_stand:2" : "arcane_lamp:3", into(side), 0);
                        }
                    }
                }
                default -> {
                    return false;
                }
            }
            return true;
        }

        private void fittings(String theme) {
            if (guild(theme)) return;
            int la = a1 - a0 + 1, lb = b1 - b0 + 1, ma = midA(), mb = midB();
            int far = out == 0 ? 1 : 0; // the long side away from the outer wall
            switch (theme) {
                case "stairs" -> {
                    tapestries(2, 6);
                    tapestries(3, 6);
                    for (int a = a0 + 3; a <= a1 - 3; a += 4) stores(a, far == 0 ? b0 : b1, 20);
                    piece(a0 + 1, far == 0 ? b0 + 1 : b1 - 1, "candelabra", Direction.NORTH, 0);
                    piece(a1 - 1, far == 0 ? b0 + 1 : b1 - 1, "candelabra", Direction.NORTH, 0);
                    rug(a0 + 2, a1 - 2, mb - 1, mb + 1);
                }
                case "banquet", "mess" -> {
                    hearth(3, quarter(3));
                    hearth(2, span(2) - 1 - quarter(2));
                    for (int b = b0 + 3; b <= b1 - 3; b += 6) table(a0 + 4, a1 - 4, b, true);
                    tapestries(0, 6);
                    tapestries(1, 6);
                    for (int t = 3; t < span(2); t += 6) hung(2, t, 3, t % 12 == 3 ? "shield" : "weapon_rack", t / 6 % 2);
                    for (int a = a0 + 1; a <= a1 - 1; a += 7) stack(a, out == 0 ? b0 : b1, barrel(), 2);
                    for (int[] q : new int[][] {{a0 + 1, b0 + 1}, {a1 - 1, b0 + 1}, {a0 + 1, b1 - 1}, {a1 - 1, b1 - 1}}) piece(q[0], q[1], "candelabra", Direction.NORTH, 0);
                }
                case "kitchen" -> {
                    hearth(2, quarter(2));
                    hearth(2, span(2) - 1 - quarter(2));
                    hearth(3, quarter(3));
                    for (int k = 0; k < 3; k++) { // a pot over its fire before each hearth
                        int side = k < 2 ? 2 : 3, t = k == 1 ? span(2) - 1 - quarter(2) : quarter(side);
                        int[] p = wall(side, t, 3);
                        put(p[0], 1, p[1], pc("cooking_pot", into(side), 0));
                        keep(x(p[0], p[1]), y, z(p[0], p[1]));
                    }
                    int wb = out == 0 ? b0 : b1;
                    for (int a = a0 + 3; a <= a1 - 3; a++) // larder shelves down the outer wall, two high
                        for (int dy = 1; dy <= 2; dy++) on(a, dy, wb, pc("larder", into(out), 0));
                    for (int b = b0 + 5; b <= b1 - 5; b += 5) table(a0 + 7, a1 - 7, b, false);
                    for (int a = a0 + 3; a <= a1 - 3; a += 3) // hams and herbs hung over the tables
                        for (int b = b0 + 5; b <= b1 - 5; b += 5) w.setIf(x(a, b), y + h - (h >= 7 ? 2 : 1), z(a, b), pc("hanging_food", a % 2 == 0 ? db(1) : da(1), 0), HANG);
                    for (int a = a0 + 2; a <= a1 - 2; a += 2) stores(a, far == 0 ? b0 : b1, 21);

                    for (int k = 0; k < 4; k++) piece(a0 + 4, b0 + 2 + k * 2, "worktable", da(1), k); // the cooks' boards, the spit, the bread oven
                    piece(a1 - 4, mb, "spit", da(-1), 0);
                    int[] ov = wall(far, 1, 0);
                    piece(ov[0], ov[1], "bread_oven", into(far), 0);
                }
                case "store" -> {
                    for (int a = a0 + 1; a <= a1 - 1; a += 2)
                        for (int b = b0 + 1; b <= b1 - 1; b += 2) {
                            if (Math.abs(b - mb) <= 1 || Math.abs(a - ma) <= 1 || r(a, b, 22) % 3 == 0) continue; // the ways through
                            stores(a, b, 23);
                            if (r(a, b, 24) % 2 == 0) stores(a + 1, b, 25);
                        }
                }
                case "armoury" -> {
                    for (int a = a0 + 3; a <= a1 - 3; a += 2) // suits of armour down the middle in two files, back to back
                        for (int side = -1; side <= 1; side += 2) piece(a, mb + side * 2, "armour", db(side), 0);
                    for (int side = 0; side <= 1; side++)
                        for (int t = 1; t < span(side) - 1; t++) {
                            int[] p = wall(side, t, 0);
                            switch (Math.floorMod(t, 5)) {
                                case 0 -> stores(p[0], p[1], 26);
                                case 1, 3 -> hung(side, t, 2, "weapon_rack", t % 2);
                                case 2 -> {
                                    hung(side, t, 3, "shield", 0);
                                    piece(p[0], p[1], "coffer", into(side), 0);
                                }
                                default -> on(p[0], 1, p[1], com.mechanical.Ironworking.BRONZE_ANVIL.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, da(1)));
                            }
                        }
                    tapestries(2, 6);
                    tapestries(3, 6);
                }
                case "library" -> {
                    int n = Math.min(4, h - 3);
                    for (int a = a0 + 2; a <= a1 - 2; a += 4) // cases back to back in rows across the room, an aisle down its middle
                        for (int b = b0 + 1; b <= b1 - 1; b++) {
                            if (Math.abs(b - mb) <= 1) continue;
                            for (int dy = 1; dy <= n; dy++) {
                                on(a, dy, b, pc("bookcase", da(-1), dy == n ? 1 : 0));
                                on(a + 1, dy, b, pc("bookcase", da(1), dy == n ? 1 : 0));
                            }
                        }
                    for (int t = 3; t < span(0) - 3; t += 8) desk(out, t);
                    piece(a0 + 1, mb, "candelabra", Direction.NORTH, 0);
                    rug(a0 + 1, a1 - 1, mb - 1, mb + 1);

                    piece(a0 + 1, mb - 2, "globe", Direction.NORTH, 0);
                    piece(a0 + 1, mb + 2, "telescope", db(-1), 0);
                    piece(a1 - 1, mb, "lectern", da(-1), 0);
                    piece(a1 - 2, mb - 2, "side_table", Direction.NORTH, 2);
                }
                case "council" -> {
                    for (int b = mb - 1; b <= mb; b++) line(ma - 5, b, 1, 0, 11, "table", alongA(), 1); // a broad table, maps and books on it
                    for (int a = ma - 5; a <= ma + 5; a++)
                        for (int b = mb - 1; b <= mb; b++) if ((a + b) % 2 == 0) on(a, 2, b, pc("tableware", (a + b) % 4 == 0 ? db(1) : db(-1), (a - ma) % 5 == 0 ? 2 : 3));
                    for (int a = ma - 4; a <= ma + 4; a += 2) {
                        chair(a, mb - 2, db(1));
                        chair(a, mb + 1, db(-1));
                    }
                    piece(ma + 6, mb, "throne", da(-1), 0); // the King's chair at its head
                    chair(ma - 6, mb, da(1));
                    hearth(3, quarter(3));
                    tapestries(2, 5);
                    tapestries(out, 6);
                    bookcases(far, 2, Math.min(6, la / 4), Math.min(3, h - 3));
                    for (int[] q : new int[][] {{ma - 8, mb - 4}, {ma + 8, mb - 4}, {ma - 8, mb + 3}, {ma + 8, mb + 3}}) piece(q[0], q[1], "candelabra", Direction.NORTH, 0);
                    rug(ma - 9, ma + 9, mb - 5, mb + 4);

                    piece(a1 - 1, mb - 3, "globe", Direction.NORTH, 0);
                    piece(a1 - 1, mb + 3, "falcon_perch", da(-1), 0);
                    piece(a0 + 2, mb, "map_table", db(1), 0);
                }
                case "solar" -> {
                    int t = quarter(3);
                    hearth(3, t);
                    int[] f = wall(3, t, 0);
                    for (int k = -2; k <= 2; k += 2) chair(a1 - 4, f[1] + k, da(1));
                    chair(a1 - 2, f[1] - 3, db(1));
                    chair(a1 - 2, f[1] + 3, db(-1));
                    table(ma - 2, ma + 1, mb, false);
                    chair(ma - 1, mb - 1, db(1));
                    chair(ma, mb + 1, db(-1));
                    bookcases(out, 2, Math.min(8, la / 3), Math.min(3, h - 3));
                    for (int tt = 2; tt < span(far) - 2; tt += 5) {
                        int[] p = wall(far, tt, 0);
                        piece(p[0], p[1], tt % 10 == 2 ? "cabinet" : "coffer", into(far), 0);
                    }
                    piece(a0 + 1, mb - 3, "candelabra", Direction.NORTH, 0);
                    piece(a0 + 1, mb + 3, "candelabra", Direction.NORTH, 0);
                    tapestries(2, 6);
                    groups();
                    rug(a0 + 3, a1 - 3, b0 + 3, b1 - 3);

                    piece(ma + 5, mb - 3, "spinning_wheel", da(-1), 0); // the ladies' work and the evening's music
                    piece(ma + 5, mb + 3, "harp", da(-1), 0);
                    piece(ma + 6, mb + 3, "music_stand", da(-1), 0);
                    piece(ma - 5, mb + 3, "loom", db(-1), 0);
                    piece(ma - 5, mb - 3, "chess_table", Direction.NORTH, 0);
                    piece(ma - 5, mb - 4, "stool", Direction.NORTH, 0);
                    piece(ma - 5, mb - 2, "stool", Direction.NORTH, 0);
                    piece(a1 - 4, f[1] - 1, "side_table", Direction.NORTH, 0);
                    piece(a1 - 4, f[1] + 1, "side_table", Direction.NORTH, 3);
                    piece(a1 - 3, f[1] + 2, "dog_bed", da(-1), 0);
                    piece(a1 - 2, f[1] - 5, "falcon_perch", da(-1), 0);
                }
                case "royal" -> {
                    int c = span(out) / 2; // the great bed, its head to the outer wall
                    for (int k = -1; k <= 1; k += 2) {
                        int[] p = wall(out, c + k, 0), q = wall(out, c + k, 1);
                        keep(x(p[0], p[1]), y, z(p[0], p[1]));
                        keep(x(q[0], q[1]), y, z(q[0], q[1]));
                    }
                    bed(out, c, "bed_royal");
                    for (int k = -2; k <= 2; k += 4) {
                        int[] p = wall(out, c + k, 0);
                        piece(p[0], p[1], k < 0 ? "coffer" : "candelabra", into(out), 0);
                    }
                    hung(out, c - 4, Math.min(h - 2, 5), "tapestry", 0);
                    hung(out, c + 4, Math.min(h - 2, 5), "tapestry", 3);
                    hearth(3, quarter(3));
                    int[] f = wall(3, quarter(3), 0);
                    chair(a1 - 4, f[1] - 1, da(1));
                    chair(a1 - 4, f[1] + 1, da(1));
                    desk(far, 3);
                    for (int tt = 6; tt < span(far) - 2; tt += 3) {
                        int[] p = wall(far, tt, 0);
                        piece(p[0], p[1], tt % 6 == 0 ? "cabinet" : "coffer", into(far), 0);
                    }
                    bookcases(2, span(2) - 2 - Math.min(5, lb / 4), Math.min(5, lb / 4), Math.min(3, h - 3));
                    tapestries(2, 7);
                    groups();
                    rug(a0 + 2, a1 - 2, b0 + 3, b1 - 2);

                    for (int k = 6; k <= 7; k++) { // the King's press, his glass and his washstand along the bed's wall
                        int[] p = wall(out, c + k, 0);
                        if (k == 6) for (int dy = 1; dy <= 2; dy++) on(p[0], dy, p[1], pc("wardrobe", into(out), dy - 1));
                        else piece(p[0], p[1], "mirror", into(out), 0);
                    }
                    int[] ws = wall(out, c - 6, 0), ft = wall(out, c, 2);
                    piece(ws[0], ws[1], "washstand", into(out), 0);
                    piece(ft[0], ft[1], "stool", Direction.NORTH, 0);
                    piece(ma - 4, mb + 2, "bathtub", db(-1), 0); // a bath behind a painted screen
                    piece(ma - 4, mb + 1, "bathtub", db(-1), 1);
                    piece(ma - 3, mb + 1, "screen", da(1), 0);
                    piece(ma - 3, mb + 2, "screen", da(1), 0);
                    piece(a1 - 4, f[1], "side_table", Direction.NORTH, 0);
                    piece(a1 - 3, f[1] + 3, "dog_bed", da(-1), 0);
                    piece(ma + 4, mb - 2, "harp", da(-1), 0);
                    int[] pv = wall(far, 1, 0);
                    piece(pv[0], pv[1], "privy", into(far), 0);
                }
                case "chamber" -> {
                    for (int t = 3; t < span(out) - 3; t += 6) { // a bed every six down the outer wall, a chest and a cupboard by each, a screen between
                        bed(out, t, "bed");
                        int[] p = wall(out, t + 1, 0), q = wall(out, t - 1, 0);
                        piece(p[0], p[1], "coffer", into(out), 0);
                        piece(q[0], q[1], "cabinet", into(out), 0);
                        for (int d = 0; d <= 1; d++) {
                            int[] s = wall(out, t + 3, d);
                            for (int dy = 1; dy <= Math.min(2, h - 2); dy++) on(s[0], dy, s[1], pc("panelling", Direction.NORTH, 0));
                        }
                    }
                    hearth(3, quarter(3));
                    table(ma - 2, ma + 2, mb, true);
                    for (int t = 3; t < span(far) - 3; t += 7) desk(far, t);
                    tapestries(2, 6);
                    piece(a0 + 1, mb + 2, "candelabra", Direction.NORTH, 0);
                    groups();
                    rug(ma - 6, ma + 6, mb - 3, mb + 3);

                    for (int t = 3; t < span(out) - 3; t += 6) { // each bed's press, washstand and stool
                        int[] p = wall(out, t + 2, 0), q = wall(out, t - 2, 0), st = wall(out, t, 2);
                        for (int dy = 1; dy <= 2; dy++) on(p[0], dy, p[1], pc("wardrobe", into(out), dy - 1));
                        piece(q[0], q[1], "washstand", into(out), 0);
                        piece(st[0], st[1], "stool", Direction.NORTH, 0);
                    }
                    int[] pv = wall(far, 1, 0);
                    piece(pv[0], pv[1], "privy", into(far), 0);
                    piece(a1 - 3, mb + 3, "side_table", Direction.NORTH, 1);
                    groups();
                }
                case "dormitory" -> {
                    for (int side = 0; side <= 1; side++)
                        for (int t = 2; t < span(side) - 2; t += 3) {
                            bed(side, t, "cot");
                            int[] p = wall(side, t + 1, 0);
                            if ((t / 3) % 2 == 0) piece(p[0], p[1], "coffer", into(side), 0);
                        }
                    if (lb >= 14) table(a0 + 4, a1 - 4, mb, true);

                    for (int side = 2; side <= 3; side++) { // a washstand and a privy at each end
                        int[] p = wall(side, 1, 0), q = wall(side, span(side) - 2, 0);
                        piece(p[0], p[1], "washstand", into(side), 0);
                        piece(q[0], q[1], "privy", into(side), 0);
                    }
                }
                case "treasury" -> {
                    for (int a = a0 + 4; a <= a1 - 2; a += 2)
                        for (int b = b0 + 1; b <= b1 - 1; b += 2) {
                            if (Math.abs(b - mb) <= 1) continue;
                            long r = r(a, b, 7) % 8;
                            if (r < 4) piece(a, b, "coin_pile", Direction.from2DDataValue((int) (r(a, b, 8) % 4)), (int) (r(a, b, 9) % 4));
                            else if (r < 6) piece(a, b, "treasure_chest", b < mb ? db(1) : db(-1), 0);
                            else if (r == 6) piece(a, b, "coffer", b < mb ? db(1) : db(-1), 0);
                        }
                    for (int b = b0; b <= b1; b++) // a grille across the room, a way through its middle
                        if (Math.abs(b - mb) > 1) for (int dy = 1; dy <= h - 1; dy++) air(a0 + 2, dy, b, CapitalCastle.pane(Blocks.IRON_BARS, da(1)));
                    piece(a0 + 1, mb - 2, "armour", da(-1), 0);
                    piece(a0 + 1, mb + 2, "armour", da(-1), 0);
                    piece(a1 - 1, mb, "candelabra", Direction.NORTH, 0);
                }
                case "guard" -> {
                    table(a0 + 3, Math.min(a1 - 3, a0 + 9), mb, true);
                    for (int t = 2; t < span(out) - 2; t += 3) {
                        if (t < span(out) / 2) bed(out, t, "cot");
                        else if (t % 2 == 0) hung(out, t, 2, "weapon_rack", t / 2 % 2);
                        else stores(wall(out, t, 0)[0], wall(out, t, 0)[1], 27);
                    }
                    for (int k = 0; k < 3; k++) {
                        int[] p = wall(far, span(far) - 4 - k * 3, 2);
                        piece(p[0], p[1], k == 1 ? "armour" : "training_dummy", into(far), 0);
                    }
                    hearth(3, quarter(3));
                    for (int t = 3; t < span(2); t += 5) hung(2, t, 3, "shield", 0);

                    piece(a1 - 3, mb, "guard_table", db(1), 0);
                    piece(a1 - 3, mb + 1, "stool", Direction.NORTH, 0);
                }
                case "chapel" -> {
                    for (int a = a0; a <= a1; a++) // marble underfoot
                        for (int b = b0; b <= b1; b++) put(a, 0, b, pc("marble", Direction.NORTH, 0));
                    for (int a = a1 - 5; a <= a1; a++) // the sanctuary's step
                        for (int b = b0; b <= b1; b++) put(a, 1, b, a == a1 - 5 ? paleStep(da(1), false) : pale()); // a full step, so what stands on it does not float
                    line(a1 - 1, mb - 1, 0, 1, 3, "altar", da(-1), 2);
                    for (int b = mb - 1; b <= mb + 1; b += 2) put(a1 - 1, 3, b, pc("tableware", da(-1), 2));
                    air(a1, h - 3, mb, CapitalCastle.banner(da(-1), true));
                    for (int side = -1; side <= 1; side += 2) {
                        put(a1 - 3, 2, mb + side * 3, pc("candelabra", Direction.NORTH, 0));
                        put(a1 - 4, 2, mb + side * 6, CapitalBlocks.BRAZIER.get().defaultBlockState());
                    }
                    for (int a = a0 + 3; a <= a1 - 8; a += 2) { // the pews, facing the altar
                        line(a, b0 + 1, 0, 1, mb - 2 - b0, "pew", da(1), 1);
                        line(a, mb + 2, 0, 1, b1 - mb - 2, "pew", da(1), 1);
                    }
                    for (int a = a0 + 6; a <= a1 - 6; a += 10) chandelier(x(a, mb), y + h, z(a, mb), Math.max(1, h - 12));
                    tapestries(0, 6);
                    tapestries(1, 6);
                    rug(a0, a1 - 6, mb - 1, mb + 1);

                    boolean hiLeft = da(1) == into(0).getCounterClockWise(); // the organ against the side wall by the sanctuary, two wide, two high
                    for (int k = 0; k <= 1; k++)
                        for (int dy = 1; dy <= 2; dy++) put(a1 - 7 + k, dy, b0, pc("organ", into(0), (dy - 1) * 2 + ((k == 1) == hiLeft ? 0 : 1)));
                    piece(a0 + 2, mb + 3, "font", Direction.NORTH, 0);
                    put(a1 - 4, 2, mb - 3, pc("lectern", da(-1), 0));
                }
                case "stable" -> {
                    for (int t = 2; t < span(3) - 1; t += 3) bed(3, t, "cot"); // the grooms sleep at the far end
                    for (int side = 0; side <= 1; side++)
                        for (int t = 4; t < span(side) - 4; t += 4) {
                            for (int d = 0; d <= 3; d++) { // the stall's side, its post at the aisle
                                int[] p = wall(side, t, d);
                                on(p[0], 1, p[1], pc("stall", into(side), d == 3 ? 1 : 0));
                            }
                            int[] s = wall(side, t - 1, 0);
                            hung(side, t - 2, 1, "hay_rack", 0);
                            on(s[0], 1, s[1], com.mechanical.Husbandry.FEEDING_TROUGH.get().defaultBlockState().setValue(com.mechanical.FeedingTroughBlock.WATER, 3));
                            if (t % 8 == 0) hung(side, t - 3, 2, "saddle_rack", 0);
                            for (int d = 1; d <= 3; d++) // straw underfoot
                                for (int j = 1; j <= 3; j++) {
                                    int[] q = wall(side, t - j, d);
                                    if (r(q[0], q[1], 13) % 3 != 0 && free(q[0], q[1])) put(q[0], 0, q[1], Blocks.HAY_BLOCK.defaultBlockState());
                                }
                        }
                    for (int k = 0; k < 4; k++) piece(a0 + 1 + k % 2, mb + 3 + k / 2, "hay", Direction.from2DDataValue(k), k);
                    stores(a0 + 1, mb - 3, 28);
                    stores(a0 + 1, mb - 4, 29);
                }
                case "forge" -> {
                    int wb = out == 0 ? b0 : b1, s = out == 0 ? 1 : -1;
                    Direction toOut = db(-s);
                    for (int a = a0 + 5; a <= a1 - 5; a += 9) { // a hearth every nine down the wall under a stone hood, its bellows, anvils before it, the quench
                        put(a, 1, wb, com.mechanical.Smithing.SMITHING_HEARTH.get().defaultBlockState().setValue(BlockStateProperties.LIT, true));
                        put(a - 1, 1, wb, CapitalCastle.trim());
                        put(a + 1, 1, wb, com.mechanical.Casting.BELLOWS.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, da(-1)));
                        for (int k = -1; k <= 1; k++)
                            for (int dy = 2; dy <= h - 1; dy++) put(a + k, dy, wb, k == 0 || dy >= 3 ? CapitalCastle.wall() : CapitalCastle.step(toOut, true));
                        on(a, 1, wb + s * 3, com.mechanical.Ironworking.BRONZE_ANVIL.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, da(1)));
                        on(a - 3, 1, wb + s * 2, com.mechanical.Ironworking.BRONZE_ANVIL.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, db(1)));
                        on(a + 3, 1, wb, com.mechanical.Husbandry.FEEDING_TROUGH.get().defaultBlockState().setValue(com.mechanical.FeedingTroughBlock.WATER, 3));
                        on(a - 3, 1, wb, com.mechanical.Casting.WHETSTONE.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, db(s)));
                        hung(out, a - a0 + 4, 2, "weapon_rack", 0);
                        hung(out, a - a0 - 4, 2, "weapon_rack", 1);
                    }
                    for (int t = 2; t < span(far) - 2; t++) {
                        int[] p = wall(far, t, 0);
                        if (t == 2 || t == 4) bed(far, t, "cot"); // the smiths' beds
                        else if (t % 3 == 0) stores(p[0], p[1], 14);
                        else if (t % 6 == 1) hung(far, t, 2, "weapon_rack", t % 2);
                        else if (t % 6 == 4) piece(p[0], p[1], "armour", into(far), 0);
                    }
                    table(ma - 4, ma + 4, mb + (out == 0 ? 3 : -3), false);
                }
                case "landing" -> { // the foot of the cellar stair: kegs along the far wall, torches
                    for (int t = 1; t < span(0) - 1; t += 2) {
                        int[] p = wall(0, t, 0);
                        piece(p[0], p[1], "keg", into(0), (int) (r(p[0], p[1], 31) % 4));
                    }
                    for (int side = 0; side <= 3; side++) for (int t = 3; t < span(side) - 2; t += 6) hung(side, t, 3, "torch", 0);
                    piece(a0 + 2, mb, "guard_table", db(1), 0);
                }
                case "winecellar" -> { // great tuns two high down both long walls, racks of bottles between, kegs at the ends
                    for (int side = 0; side <= 1; side++)
                        for (int t = 1; t < span(side) - 1; t++) {
                            int[] p = wall(side, t, 0);
                            if (!free(p[0], p[1])) continue;
                            if (t % 5 == 4) {
                                for (int dy = 1; dy <= 3; dy++) on(p[0], dy, p[1], pc("wine_rack", into(side), 0));
                                hung(side, t, 5, "torch", 0);
                            } else {
                                on(p[0], 1, p[1], pc("tun", into(side), 1));
                                on(p[0], 2, p[1], pc("tun", into(side), 2));
                            }
                        }
                    for (int side = 2; side <= 3; side++)
                        for (int t = 2; t < span(side) - 2; t += 2) {
                            int[] p = wall(side, t, 0);
                            piece(p[0], p[1], "keg", into(side), (int) (r(p[0], p[1], 32) % 4));
                        }
                    piece(ma, mb, "guard_table", db(1), 0);
                    piece(ma + 1, mb, "stool", Direction.NORTH, 0);
                    piece(ma - 2, mb + 1, "tun", da(1), 0);
                }
                case "dungeon" -> { // cells down the outer wall behind a grille, a cot and irons in each; the gaoler's table, the stocks
                    int cb = b0 + 3;
                    for (int a = a0; a <= a1; a++) {
                        int k = Math.floorMod(a - a0, 4);
                        boolean rest = a > a0 + (a1 - a0) / 4 * 4; // what is left over past the last whole cell is wall, not a cell without a grille
                        if (k == 0 || rest) { // the wall between two cells
                            for (int b = b0; b <= cb; b++) for (int dy = 1; dy <= h - 1; dy++) put(a, dy, b, CapitalCastle.wall());
                            if (rest) continue;
                            hung(0, a - a0, 0, "torch", 0);
                            w.setIf(x(a, cb + 1), y + 3, z(a, cb + 1), pc("torch", db(1), 0), INTO_AIR);
                            continue;
                        }
                        for (int dy = 1; dy <= h - 1; dy++) air(a, dy, cb, pc("cell_bars", db(1), dy == 1 ? 0 : 1)); // its own grille: vanilla bars would not join the door
                        if (k == 2) {
                            put(a, 1, cb, pc("cell_door", db(1), 0));
                            put(a, 2, cb, pc("cell_door", db(1), 1));
                        }
                        if (k == 1) bed(0, a - a0, "prison_cot");
                        if (k == 3) hung(0, a - a0, 2, "shackles", 0);
                    }
                    piece(ma, mb + 2, "stocks", da(1), 0);
                    piece(a0 + 2, b1 - 1, "guard_table", db(-1), 0);
                    piece(a0 + 3, b1 - 1, "stool", Direction.NORTH, 0);
                    piece(a1 - 2, b1 - 1, "cauldron", db(-1), 0);
                    for (int t = 3; t < span(1) - 2; t += 5) hung(1, t, 3, "torch", 0);
                    for (int t = 2; t < span(1) - 2; t += 5) hung(1, t, 2, "shackles", 0);
                }
                case "crypt" -> { // the kings' tombs in two rows on marble, standards at their heads, candles
                    for (int a = a0; a <= a1; a++) for (int b = b0; b <= b1; b++) put(a, 0, b, pc("marble", Direction.NORTH, 0));
                    for (int a = a0 + 3; a <= a1 - 3; a += 4)
                        for (int row = -1; row <= 1; row += 2) {
                            int b = mb + row * 4;
                            if (!free(a, b) || !free(a, b + row)) continue;
                            Direction f = db(row); // the head to the wall
                            piece(a, b, "sarcophagus", f, 0);
                            piece(a, b + row, "sarcophagus", f, 1);
                            if (free(a, b + row * 2)) {
                                on(a, 1, b + row * 2, pc("banner_stand", f.getOpposite(), 0));
                                on(a, 2, b + row * 2, pc("banner_stand", f.getOpposite(), 1));
                            }
                            piece(a + 2, b, "candelabra", Direction.NORTH, 0);
                        }
                    for (int side = 0; side <= 3; side++) for (int t = 3; t < span(side) - 2; t += 5) hung(side, t, 3, "torch", 0);
                    rug(a0 + 1, a1 - 1, mb - 1, mb + 1);
                }
                default -> throw new IllegalArgumentException(theme);
            }
        }

        /** Whether a flight comes up through the floor over (a, b): its hole and the landing round it. */
        boolean stairHead(int a, int b) {
            return clear.contains(key(x(a, b), y + h, z(a, b)));
        }

        /** A torch (in the guild a sconce) every six along each wall where the wall is bare stone and nothing stands before it, so no corner of a room lies dark. */
        void torches() {
            for (int side = 0; side < 4; side++) {
                Direction in = into(side);
                for (int t = 6; t < span(side) - 2; t += 6) {
                    int[] p = wall(side, t, 0);
                    if (!in(p[0], p[1])) continue;
                    w.setIf(x(p[0], p[1]), y + 3, z(p[0], p[1]), pc(arcane() ? "arcane_sconce" : "torch", in, 0), (level, pos) -> level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).isAir()
                            && level.getBlockState(pos.below(2)).isAir() && level.getBlockState(pos.relative(in.getOpposite())).isCollisionShapeFullBlock(level, pos.relative(in.getOpposite())));
                }
            }
        }

        /** Beams under the ceiling across the room every four; chandeliers hung from them down its middle, lanterns between. */
        void lights() {
            boolean beams = h >= 7 && h < 12;
            if (beams)
                for (int a = a0 + 2; a <= a1 - 1; a += 4)
                    for (int b = b0; b <= b1; b++) if (!stairHead(a, b)) air(a, h - 1, b, beam(ax ? Direction.Axis.Z : Direction.Axis.X)); // no beam across a flight's way up
            if (h >= 12) return; // a high room hangs its chandeliers on chains
            int dy = h - (beams ? 2 : 1);
            for (int a = a0 + 2, i = 0; a <= a1 - 1; a += 4, i++)
                for (int b = b0 + 3, j = 0; b <= b1 - 2; b += 6, j++) {
                    if (i % 2 != j % 2) continue;
                    if (stairHead(a, b)) continue;
                    boolean great = h >= 8 && (i + j) % 4 == 0 && a - a0 >= 3 && a1 - a >= 3;
                    w.setIf(x(a, b), y + dy, z(a, b), pc(great ? arcane() ? "arcane_chandelier" : "chandelier" : "lantern", Direction.NORTH, 0), HANG);
                }
        }
    }

    /** The nearest pier's place along a face from lo, len long, to {@code target} (a wall set there meets no window). */
    private static int pier(int lo, int len, int bay, int target) {
        int n = Math.max(1, Math.round((len - 2) / (float) bay)), best = lo + 1;
        for (int k = 0; k <= n; k++) {
            int p = lo + 1 + Math.round(k * (len - 2) / (float) n);
            if (Math.abs(p - target) < Math.abs(best - target)) best = p;
        }
        return best;
    }

    /** An arched doorway three wide through the partition at a = wa (across) or b = wa (along), its middle at m, in room r's frame. */
    private void doorway(Room r, boolean across, int wa, int m) {
        int hi = Math.min(4, r.h - 2);
        for (int k = -2; k <= 2; k++)
            for (int dy = 1; dy <= hi + 1; dy++) {
                int a = across ? wa : m + k, b = across ? m + k : wa;
                if (Math.abs(k) == 2 || dy == hi + 1) {
                    if (dy <= r.h - 1) r.put(a, dy, b, dressed());
                } else r.put(a, dy, b, dy == hi && k != 0 ? paleStep(across ? r.db(k) : r.da(k), true) : AIR);
            }
        for (int k = -1; k <= 1; k++)
            for (int d = -2; d <= 2; d++) {
                int a = across ? wa + d : m + k, b = across ? m + k : wa + d;
                keep(r.x(a, b), r.y, r.z(a, b));
            }
    }

    /**
     * Fits out a hall (its outer box, floor, storeys, the way its ridge runs and its bay, as it was built) between
     * aLo and aHi along it: every storey lined, parted into {@code rows} by a spine and into rooms along it (one theme
     * each, row by row), the room at {@code stairCol} in the first row holding the stair.
     */
    private static final int CELLAR = 8;
    /** Set before a {@link #fit}: the themes of the cellar rooms to dig under that hall. */
    private String[] cellar;
    private boolean digging;

    void fit(int x0, int z0, int x1, int z1, int f0, int[] storeys, boolean alongX, int bay, int aLo, int aHi, int rows, int stairCol, boolean lined, String[]... themes) {
        int lo = alongX ? x0 : z0, len = alongX ? x1 - x0 + 1 : z1 - z0 + 1, bl = alongX ? z0 : x0, blen = alongX ? z1 - z0 + 1 : x1 - x0 + 1;
        int b0 = bl + 2, b1 = bl + blen - 3, y = f0;
        boolean under = cellar != null; // cellars dug under the ground floor, the same rooms as over them, a flight down from the stair hall
        if (under) {
            String[] ct = cellar;
            cellar = null;
            digging = true;
            fit(x0, z0, x1, z1, f0 - CELLAR, new int[] {CELLAR}, alongX, bay, aLo, aHi, rows, -1, false, ct);
            digging = false;
        }
        for (int s = 0; s < storeys.length; s++) {
            int h = storeys[s];
            String[] t = themes[Math.min(s, themes.length - 1)];
            int n = t.length / rows;
            Room all = new Room(aLo, aHi, b0, b1, y, h, alongX, 0);
            if (s > 0 || arcane()) for (int a = aLo; a <= aHi; a++) for (int b = b0; b <= b1; b++) w.setIf(all.x(a, b), y, all.z(a, b), CapitalFurniture.of(arcane() ? "arcane_floor" : "parquet", Direction.NORTH, 0), SOLID); // not over the hole the flight below cut // the upper floors; in the guild its own floor throughout
            if (digging) // a cellar's walls and the vault's piers, in the castle's dark stone
                for (int a = aLo - 1; a <= aHi + 1; a++)
                    for (int b = b0 - 1; b <= b1 + 1; b++)
                        if (a < aLo || a > aHi || b < b0 || b > b1) for (int dy = 0; dy <= h - 1; dy++) w.set(all.x(a, b), y + dy, all.z(a, b), CapitalCastle.wall());
            if (!lined && s == 0) // an unlined hall stands on the bare ground: lay its floor and clear what the hill left in it
                for (int a = aLo; a <= aHi; a++)
                    for (int b = b0; b <= b1; b++) {
                        net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos(all.x(a, b), y, all.z(a, b));
                        w.set(at.getX(), y, at.getZ(), CapitalBlocks.paving(CapitalBlocks.Paving.FLAG, 0, at));
                        for (int dy = 1; dy <= h - 1; dy++) w.set(at.getX(), y + dy, at.getZ(), AIR);
                    }
            if (lined) // the walls' inner skin: panelling, pale stone, a dark cornice (the glass and the doorways stay)
                for (int a = aLo - 1; a <= aHi + 1; a++)
                    for (int b = b0 - 1; b <= b1 + 1; b++) {
                        if (a >= aLo && a <= aHi && b >= b0 && b <= b1) continue;
                        for (int dy = 1; dy <= h - 1; dy++)
                            w.setIf(all.x(a, b), y + dy, all.z(a, b), dy <= 2 ? panel() : dy == h - 1 && h > 5 ? planks() : pale(), LINE);
                    }
            int[] cut = new int[n + 1];
            cut[0] = aLo - 1;
            cut[n] = aHi + 1;
            for (int j = 1; j < n; j++) cut[j] = pier(lo, len, bay, aLo + j * (aHi - aLo) / n);
            int spine = rows == 2 ? pier(bl, blen, bay, (b0 + b1) / 2) : b1 + 1;
            if (rows == 2) for (int a = aLo; a <= aHi; a++) for (int dy = 1; dy <= h - 1; dy++) all.put(a, dy, spine, digging ? CapitalCastle.wall() : dy <= 2 && lined ? panel() : pale());
            for (int j = 1; j < n; j++)
                for (int b = b0; b <= b1; b++) for (int dy = 1; dy <= h - 1; dy++) all.put(cut[j], dy, b, digging ? CapitalCastle.wall() : dy <= 2 && lined ? panel() : pale());
            Room[] rooms = new Room[t.length];
            for (int row = 0; row < rows; row++)
                for (int j = 0; j < n; j++) {
                    int rb0 = row == 0 ? b0 : spine + 1, rb1 = rows == 2 && row == 0 ? spine - 1 : b1;
                    Room r = rooms[row * n + j] = new Room(cut[j] + 1, cut[j + 1] - 1, rb0, rb1, y, h, alongX, row == 0 ? 0 : 1);
                    if (j > 0) doorway(r, true, cut[j], r.midB());
                    if (rows == 2 && row == 0) doorway(r, false, spine, r.midA());
                }
            if (s < storeys.length - 1 && stairCol >= 0) { // the flight up against the outer wall: from one end of the room on one floor, from the other on the next
                Room r = rooms[stairCol];
                boolean even = s % 2 == 0;
                int a = even ? r.a0 + 1 : r.a1 - 1;
                flight(r.x(a, r.b0), r.z(a, r.b0), r.da(even ? 1 : -1), alongX ? 0 : 1, alongX ? 1 : 0, y, h);
            }
            if (under && s == 0) { // down to the cellars: against the stair hall's inner wall, or in a hall of one room from its low end
                Room r = rooms[Math.max(0, stairCol)];
                int a = stairCol >= 0 ? r.a1 - 1 : r.a0 + 1;
                flight(r.x(a, r.b1), r.z(a, r.b1), r.da(stairCol >= 0 ? -1 : 1), alongX ? 0 : -1, alongX ? -1 : 0, y - CELLAR, CELLAR);
            }
            if (digging) // squat piers under the vault, a gilded band on each
                for (Room r : rooms)
                    for (int a = r.a0 + 4; a <= r.a1 - 4; a += 6)
                        for (int b = r.b0 + 4; b <= r.b1 - 4; b += 6)
                            for (int dy = 1; dy <= h - 1; dy++) r.put(a, dy, b, dy == h - 2 ? CapitalCastle.gilt() : dy == 1 || dy == h - 1 ? CapitalCastle.trim() : CapitalCastle.post());
            for (int i = 0; i < rooms.length; i++) rooms[i].lights();
            for (int i = 0; i < rooms.length; i++) rooms[i].furnish(t[i]);
            for (int i = 0; i < rooms.length; i++) rooms[i].torches();
            y += h;
        }
    }

    // ------------------------------------------------------------------------------------------------ the throne hall

    /**
     * The throne hall: a nave between two files of piers under great beams and chandeliers, a gallery over each aisle
     * with its stair by the door, the blue carpet up the middle to the dais and the throne under the north window, the
     * Capital's banners on every pier and beside the throne, fires at the dais, arches through to the keep.
     */
    void throne() {
        int y = c.inner, ax = CapitalCastle.AXIS, x0 = -252, x1 = -212, zn = -529, zs = -450;
        BlockState trim = CapitalCastle.trim(), gilt = CapitalCastle.gilt();
        for (int x = x0; x <= x1; x++) for (int z = zn; z <= zs; z++) w.set(x, y, z, CapitalFurniture.of("marble", Direction.NORTH, 0));
        for (int side = -1; side <= 1; side += 2) { // the arches through to the keep's halves
            int xa = side < 0 ? -254 : -211;
            for (int x = xa; x <= xa + 1; x++)
                for (int z = -470; z <= -464; z++) {
                    int dz = Math.abs(z + 467), head = y + 7 - Math.max(0, dz - 1) * 2 + (dz == 2 ? 1 : 0);
                    for (int yy = y + 1; yy <= y + 8; yy++) w.set(x, yy, z, dz == 3 || yy > head ? trim : AIR);
                }
            for (int z = -469; z <= -465; z++) for (int d = -3; d <= 4; d++) keep(xa + d, y, z);
        }
        for (int z = -458; z >= -514; z -= 8) { // the piers, the beams over them, the chandeliers
            for (int side = -1; side <= 1; side += 2) {
                int px = ax + side * 9;
                for (int yy = y + 1; yy <= y + 34; yy++) {
                    boolean band = yy == y + 12 || yy == y + 33 || yy == y + 1;
                    w.set(px, yy, z, band ? gilt : CapitalCastle.wall());
                    for (Direction d : Direction.Plane.HORIZONTAL)
                        w.set(px + d.getStepX(), yy, z + d.getStepZ(), yy == y + 34 ? trim : yy == y + 1 ? CapitalCastle.step(d.getOpposite(), false) : band ? gilt : yy < y + 33 ? CapitalCastle.post() : trim);
                }
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) w.set(px + dx, y + 35, z + dz, trim);
                w.set(px - side * 2, y + 22, z, CapitalCastle.banner(side < 0 ? Direction.EAST : Direction.WEST, false)); // facing the nave
                w.set(px - side * 2, y + 5, z, CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, side < 0 ? Direction.EAST : Direction.WEST));
            }
            for (int x = x0; x <= x1; x++) w.setIf(x, y + 36, z, beam(Direction.Axis.X), INTO_AIR);
            chandelier(ax, y + 36, z, 7);
            if (z - 4 >= -517) for (int side = -1; side <= 1; side += 2) chandelier(ax + side * 15, y + 12, z - 4, 1); // under the galleries
        }
        for (int side = -1; side <= 1; side += 2) { // the galleries over the aisles, their rails, their stairs by the door
            int wall = side < 0 ? x0 : x1, edge = ax + side * 9;
            for (int z = -456; z >= -517; z--) {
                for (int x = Math.min(wall, edge); x <= Math.max(wall, edge); x++) w.setIf(x, y + 12, z, planks(), INTO_AIR);
                w.setIf(edge, y + 13, z, CapitalCastle.post(), INTO_AIR);
            }
            for (int x = Math.min(wall, edge); x <= Math.max(wall, edge); x++) {
                w.setIf(x, y + 13, -456, CapitalCastle.post(), INTO_AIR);
                w.setIf(x, y + 13, -517, CapitalCastle.post(), INTO_AIR);
            }
            flight(wall, -452, Direction.NORTH, -side, 0, y, 12);
            for (int z = -458; z >= -514; z -= 2) { // benches down the aisle, their backs to the wall
                if (Math.floorMod(z + 458, 8) == 0 || z > -466) continue;
                w.setIf(wall - side * 3, y + 1, z, CapitalFurniture.of("bench", side < 0 ? Direction.EAST : Direction.WEST, 0), STAND);
            }
            for (int z = -462; z >= -514; z -= 8) w.setIf(wall, y + 8, z, CapitalCastle.banner(side < 0 ? Direction.EAST : Direction.WEST, false), INTO_AIR);
            for (int z = -462; z >= -514; z -= 8) w.setIf(wall, y + 20, z, CapitalCastle.banner(side < 0 ? Direction.EAST : Direction.WEST, false), INTO_AIR);
        }
        // the dais: three broad tiers, each fronted in gold with a half step before it
        int[][] tiers = {{-516, 13}, {-519, 10}, {-522, 7}};
        for (int t = 0; t < 3; t++)
            for (int x = ax - tiers[t][1]; x <= ax + tiers[t][1]; x++) {
                for (int z = zn; z <= tiers[t][0]; z++) w.setIf(x, y + 1 + t, z, z == tiers[t][0] || Math.abs(x - ax) == tiers[t][1] ? gilt : trim, INTO_AIR);
                w.setIf(x, y + 1 + t, tiers[t][0] + 1, CapitalCastle.slab(false), INTO_AIR);
            }
        int ty = y + 4, tz = -526, th = tz + 2; // the Great Throne (seven wide, ten high) before a tall niche of pale stone framed in black and gold
        for (int dx = -7; dx <= 7; dx++) {
            int a = Math.abs(dx), top = ty + (a <= 4 ? 16 : a == 5 ? 15 : 11);
            for (int yy = ty; yy <= top + 1; yy++)
                w.set(ax + dx, yy, tz - 1, yy == top + 1 ? CapitalCastle.slab(false) : yy == top || a == 5 && yy == ty + 11 ? gilt : a >= 5 ? trim : yy == ty + 15 ? gilt : pale());
        }
        w.set(ax, ty + 18, tz - 1, Blocks.GOLD_BLOCK.defaultBlockState());
        w.set(ax, ty + 19, tz - 1, Blocks.LIGHTNING_ROD.waxed().unaffected().defaultBlockState());
        for (int dx = -3; dx <= 3; dx++) for (int z = tz; z <= th + 1; z++) for (int yy = ty; yy <= ty + 11; yy++) w.set(ax + dx, yy, z, AIR);
        String[] tier = {"great_throne", "great_throne_mid", "great_throne_top"}; // its models hang from anchors three apart; it looks south, so its west part stands east
        for (int t = 0; t < 3; t++)
            for (int part = 0; part < 3; part++)
                w.set(ax + (part == 0 ? 0 : part == 1 ? 3 : -3), ty + 1 + t * 3, th, CapitalFurniture.of(tier[t], Direction.SOUTH, part));
        w.set(ax, ty + 10, th, CapitalFurniture.of("great_throne_top", Direction.SOUTH, 3));
        for (int side = -1; side <= 1; side += 2) {
            w.set(ax + side * 5, ty, th + 1, CapitalFurniture.of("candelabra", Direction.NORTH, 0));
            w.set(ax + side * 6, ty, th + 2, CapitalFurniture.of("armour", Direction.SOUTH, 0)); // a harness on guard each side
            for (int i = 0; i <= 1; i++) w.set(ax + side * 7, ty + i, tz, CapitalFurniture.of("banner_stand", Direction.SOUTH, i));
            for (int z = -460; z >= -514; z -= 8) { // light and seats up on the galleries
                int wall = side < 0 ? x0 : x1;
                w.setIf(wall - side * 2, y + 13, z - 4, CapitalFurniture.of("candelabra", Direction.NORTH, 0), STAND);
                for (int k = -1; k <= 1; k++) w.setIf(ax + side * 11, y + 13, z - 4 + k, CapitalFurniture.of("bench", side < 0 ? Direction.EAST : Direction.WEST, k == 0 ? 2 : k * (side < 0 ? 1 : -1) < 0 ? 1 : 3), STAND);
            }
        }
        for (int side = -1; side <= 1; side += 2) {
            w.set(ax + side * 5, ty, tz, trim); // a fire each side of the throne, at each end of the dais' front, by the door
            w.set(ax + side * 5, ty + 1, tz, CapitalBlocks.BRAZIER.get().defaultBlockState());
            w.set(ax + side * 12, y + 2, -516, CapitalBlocks.BRAZIER.get().defaultBlockState());
            w.set(ax + side * 7, y + 1, zs - 2, trim);
            w.set(ax + side * 7, y + 2, zs - 2, CapitalBlocks.BRAZIER.get().defaultBlockState());
            w.setIf(ax + side * 9, y + 38, zn, CapitalCastle.banner(Direction.SOUTH, true), INTO_AIR); // the great banners beside the window
            w.setIf(ax + side * 16, y + 30, zn, CapitalCastle.banner(Direction.SOUTH, true), INTO_AIR);
        }
        // the court: the King and Queen before the throne, the General and the Champion below the dais, royal guards down the hall
        CapitalCastleFolk.set(w, ax - 2, y + 3, -521, Direction.SOUTH, CapitalCastleFolk.court(CourtKind.KING));
        CapitalCastleFolk.set(w, ax + 2, y + 3, -521, Direction.SOUTH, CapitalCastleFolk.court(CourtKind.QUEEN));
        CapitalCastleFolk.set(w, ax - 5, y + 1, -513, Direction.SOUTH, CapitalCastleFolk.guard(GuardKind.ROYAL_CHAMPION));
        CapitalCastleFolk.set(w, ax + 5, y + 1, -513, Direction.SOUTH, CapitalCastleFolk.guard(GuardKind.GENERAL));
        for (int side = -1; side <= 1; side += 2) {
            for (int z = -462; z >= -502; z -= 8)
                CapitalCastleFolk.set(w, ax + side * 5, y + 1, z, side < 0 ? Direction.EAST : Direction.WEST,
                        CapitalCastleFolk.guard(z % 16 == -14 ? GuardKind.ROYAL_GUARD : GuardKind.ROYAL_SHIELD));
            CapitalCastleFolk.set(w, ax + side * 4, y + 1, -508, Direction.SOUTH, CapitalCastleFolk.court(CourtKind.PAGE));
            CapitalCastleFolk.set(w, ax + side * 4, y + 1, zs - 3, Direction.NORTH, CapitalCastleFolk.court(CourtKind.FOOTMAN));
        }
        for (int z = zs; z > th + 1; z--) // the carpet: blue edged in gold, up the tiers to the throne's own steps
            for (int dx = -3; dx <= 3; dx++) w.setIf(ax + dx, y + 1 + (z <= -522 ? 3 : z <= -519 ? 2 : z <= -516 ? 1 : 0), z, CapitalFurniture.of("rug", dx < 0 ? Direction.WEST : Direction.EAST, Math.abs(dx) == 3 ? 1 : 0), STAND);
    }

    // ------------------------------------------------------------------------------------------------ everything

    private static final int[] KEEP = {9, 8, 8, 8, 7}, WING = {8, 8, 7, 7}, BAILEY = {8, 7, 6};

    /** The palace: the throne hall, the keep's two halves, the wings, the chapel and the guard hall. */
    void palace() {
        int f = c.inner;
        entry(-302, -504, -162, -452, f, 7, Direction.SOUTH, -277);
        entry(-302, -504, -162, -452, f, 7, Direction.SOUTH, -187);
        entry(-334, -470, -303, -388, f, 7, Direction.EAST, -430);
        entry(-161, -470, -130, -388, f, 7, Direction.WEST, -430);
        entry(-302, -396, -262, -378, f, 6, Direction.NORTH, -282);
        entry(-202, -396, -162, -378, f, 6, Direction.NORTH, -182);
        throne();
        cellar = new String[] {"winecellar", "landing", "store", "dungeon"};
        fit(-302, -504, -162, -452, f, KEEP, true, 7, -300, -255, 2, 1, true,
                new String[] {"kitchen", "stairs", "banquet", "guard"}, new String[] {"library", "stairs", "council", "solar"},
                new String[] {"royal", "stairs", "solar", "chamber"}, new String[] {"chamber", "stairs", "chamber", "treasury"},
                new String[] {"dormitory", "stairs", "store", "dormitory"});
        cellar = new String[] {"landing", "store", "armoury", "winecellar"};
        fit(-302, -504, -162, -452, f, KEEP, true, 7, -209, -164, 2, 0, true,
                new String[] {"stairs", "store", "guard", "banquet"}, new String[] {"stairs", "armoury", "library", "council"},
                new String[] {"stairs", "chamber", "royal", "solar"}, new String[] {"stairs", "chamber", "chamber", "chamber"},
                new String[] {"stairs", "dormitory", "dormitory", "store"});
        cellar = new String[] {"store", "landing", "armoury", "store"};
        fit(-334, -470, -303, -388, f, WING, false, 7, -468, -390, 1, 1, true,
                new String[] {"library", "stairs", "library", "solar"}, new String[] {"chamber", "stairs", "chamber", "chamber"},
                new String[] {"chamber", "stairs", "solar", "chamber"}, new String[] {"dormitory", "stairs", "store", "dormitory"});
        cellar = new String[] {"store", "landing", "dungeon", "winecellar"};
        fit(-161, -470, -130, -388, f, WING, false, 7, -468, -390, 1, 1, true,
                new String[] {"armoury", "stairs", "guard", "banquet"}, new String[] {"chamber", "stairs", "armoury", "chamber"},
                new String[] {"dormitory", "stairs", "chamber", "chamber"}, new String[] {"store", "stairs", "dormitory", "dormitory"});
        cellar = new String[] {"crypt"}; // the kings lie under the chapel
        fit(-302, -396, -262, -378, f, new int[] {18}, true, 6, -300, -264, 1, -1, true, new String[] {"chapel"});
        cellar = new String[] {"winecellar"};
        fit(-202, -396, -162, -378, f, new int[] {18}, true, 6, -200, -164, 1, -1, true, new String[] {"mess"});
        for (int x = -194; x <= -170; x += 12) chandelier(x, f + 18, -387, 7);
    }

    /** The outer bailey's halls: the knights' hall, the barracks, the stables, the forge; the rooms over the gate. */
    void bailey() {
        int f = c.outer;
        entry(-393, -468, -366, -372, f, 7, Direction.EAST, -420);
        entry(-98, -468, -71, -372, f, 7, Direction.WEST, -420);
        entry(-399, -339, -358, -311, f, 7, Direction.EAST, -325);
        entry(-399, -339, -358, -311, f, 7, Direction.SOUTH, -385);
        entry(-111, -339, -74, -311, f, 7, Direction.WEST, -325);
        fit(-393, -468, -366, -372, f, BAILEY, false, 7, -466, -374, 1, 1, true,
                new String[] {"banquet", "stairs", "armoury", "guard"}, new String[] {"chamber", "stairs", "chamber", "solar"},
                new String[] {"dormitory", "stairs", "dormitory", "store"});
        fit(-98, -468, -71, -372, f, BAILEY, false, 7, -466, -374, 1, 1, true,
                new String[] {"banquet", "stairs", "guard", "armoury"}, new String[] {"dormitory", "stairs", "dormitory", "dormitory"},
                new String[] {"dormitory", "stairs", "store", "store"});
        fit(-399, -339, -358, -311, f, new int[] {8}, true, 7, -397, -360, 1, -1, false, new String[] {"stable"});
        fit(-111, -339, -74, -311, f, new int[] {8}, true, 7, -109, -76, 1, -1, false, new String[] {"forge"});
        gate();
    }

    /** The Magic Guild's ranges round its court (CapitalMageGuild): a school a hall on the ground floor, the masters' and apprentices' rooms over them. */
    void guild(int g, int cx, int cz, int h, int d, int in) {
        int[] st = {9, 8};
        fit(cx - in, cz - h, cx + in, cz - h + d - 1, g, st, true, 7, cx - in + 2, cx + in - 2, 1, 1, true, // north: frost and storm
                new String[] {"frost", "stairs", "storm", "kitchen"}, new String[] {"scriptorium", "stairs", "chamber", "dormitory"});
        fit(cx - in, cz + h - d + 1, cx + in, cz + h, g, st, true, 7, cx - in + 2, cx + in - 2, 1, 1, true, // south: fire and earth
                new String[] {"pyro", "stairs", "geo", "store"}, new String[] {"lecture", "stairs", "chamber", "dormitory"});
        fit(cx - h, cz - in, cx - h + d - 1, cz + in, g, st, false, 7, cz - in + 2, cz + in - 2, 1, 1, true, // west: illusion, summoning, enchantment
                new String[] {"illusion", "stairs", "banquet", "summon", "enchant"}, new String[] {"library", "stairs", "library", "scriptorium", "chamber"});
        fit(cx + h - d + 1, cz - in, cx + h, cz + in, g, st, false, 7, cz - in + 2, cz + in - 2, 1, 1, true, // east: the gate between alchemy and the healers
                new String[] {"alchemy", "stairs", "gateway", "healing", "healing"}, new String[] {"alchemy", "stairs", "lecture", "chamber", "dormitory"});
    }

    /** The rooms over the gate: a guard room reached down three steps from each gate tower, a store over it up a flight. */
    private void gate() {
        int gx = CapitalCastle.GATE_X, y = c.outer + 24;
        for (int side = -1; side <= 1; side += 2)
            for (int k = 0; k < 3; k++) { // from the tower's floor at +27 down to the room's at +24
                int x = gx + side * (16 - k);
                for (int z = -245; z <= -244; z++) {
                    w.set(x, y + 3 - k, z, CapitalCastle.step(side > 0 ? Direction.EAST : Direction.WEST, false));
                    for (int yy = y + 4 - k; yy <= y + 6 - k + (k == 0 ? 0 : 1); yy++) w.set(x, yy, z, AIR);
                    keep(gx + side * 13, y, z);
                    keep(gx + side * 12, y, z);
                }
                for (int dx = 17; dx <= 19; dx++) for (int z = -245; z <= -244; z++) for (int yy = y + 4; yy <= y + 6; yy++) w.set(gx + side * dx, yy, z, AIR);
            }
        Room lower = new Room(gx - 13, gx + 13, -251, -238, y, 8, true, 0), upper = new Room(gx - 13, gx + 13, -251, -238, y + 8, 6, true, 0);
        for (Room r : new Room[] {lower, upper}) // pale stone within, panelled below, like the palace's rooms
            for (int a = r.a0 - 1; a <= r.a1 + 1; a++)
                for (int b = r.b0 - 1; b <= r.b1 + 1; b++)
                    if (a < r.a0 || a > r.a1 || b < r.b0 || b > r.b1)
                        for (int dy = 1; dy <= r.h - 1; dy++) w.setIf(r.x(a, b), r.y + dy, r.z(a, b), dy <= 2 ? panel() : pale(), LINE);
        flight(gx - 8, -251, Direction.EAST, 0, 1, y, 8);
        lower.lights();
        upper.lights();
        lower.furnish("guard");
        upper.furnish("store");
        upper.piece(gx - 2, -240, "signal_horn", Direction.SOUTH, 0); // to sound over the town, and what waits for an enemy under the gate
        upper.piece(gx + 2, -240, "cauldron", Direction.SOUTH, 0);
        lower.piece(gx + 6, -246, "guard_table", Direction.NORTH, 0);
        for (int i = 0; i <= 1; i++) upper.put(gx, 1 + i, -245, CapitalFurniture.of("bell", Direction.SOUTH, i)); // the alarm bell
    }

    // ------------------------------------------------------------------------------------------------ towers

    private static final int[][] RING = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};

    /**
     * A tower's inside: a winding stair of half steps round a newel from its ground floor to its highest, a light
     * under every floor, and stores, straw and a table round its walls.
     */
    void tower(int cx, int cz, double r, int f0, int top, int storey, int first) {
        tower(cx, cz, r, f0, top, storey, first, true);
    }

    /** {@code stores}: crates, sacks and barrels round its walls on every floor (a guild's tower is fitted by its own builder). */
    void tower(int cx, int cz, double r, int f0, int top, int storey, int first, boolean stores) {
        double ri = r - 2;
        if (ri < 3.2) return;
        int last = f0;
        for (int y = f0 + first; y < top - 3; y += storey) last = y;
        for (int y = f0 + 1; y <= last + 3; y++) w.set(cx, y, cz, CapitalCastle.trim());
        for (int k = 0, y = f0 + 1; y <= last; k++, y = f0 + 1 + k / 2) {
            int[] p = RING[k % 8];
            w.set(cx + p[0], y, cz + p[1], k % 2 == 0 ? CapitalCastle.slab(false) : CapitalCastle.slab(true));
            for (int yy = y + 1; yy <= y + 3; yy++) w.set(cx + p[0], yy, cz + p[1], AIR);
        }
        int n = 0;
        for (int y = f0; y <= last; y = y == f0 ? f0 + first : y + storey, n++) {
            for (int k = 0; k < 4; k++) { // lights under the next floor
                double a = Math.PI / 4 + k * Math.PI / 2;
                int lx = cx + (int) Math.round(Math.cos(a) * (ri - 1.4)), lz = cz + (int) Math.round(Math.sin(a) * (ri - 1.4));
                int ceil = y == f0 ? f0 + first : Math.min(y + storey, top);
                if (k % 2 == n % 2) w.setIf(lx, ceil - 1, lz, CapitalFurniture.of("lantern", Direction.NORTH, 0), HANG);
            }
            for (int k = 0; k < 12 && stores; k++) { // round the wall
                double a = k * Math.PI / 6 + n;
                int x = cx + (int) Math.round(Math.cos(a) * (ri - 0.8)), z = cz + (int) Math.round(Math.sin(a) * (ri - 0.8));
                long h = hash(x, y, z) % 9;
                BlockState s = h < 2 ? barrel() : h < 4 ? CapitalFurniture.of("crate", Direction.from2DDataValue((int) (h % 4)), 0) : h == 4 ? CapitalFurniture.of("sacks", Direction.NORTH, 0) : null;
                if (s == null) continue;
                w.setIf(x, y + 1, z, s, STAND);
                if (h == 2) w.setIf(x, y + 2, z, s, STAND);
            }
        }
    }
}
