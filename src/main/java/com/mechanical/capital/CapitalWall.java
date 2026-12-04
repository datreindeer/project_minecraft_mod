package com.mechanical.capital;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalBlocks.AshlarBlock;
import com.mechanical.capital.CapitalBlocks.ArrowLoopBlock;
import com.mechanical.capital.CapitalBlocks.MerlonBlock;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * A sample stretch of the Capital's wall (docs/capital-plan.md), to judge the look: four kinds of tower on one curtain
 * wall, standing well above it. The wall runs along x, its outside faces south (+z); tower centres at z 6.
 *
 * Section of the curtain (z 0 inside .. 4 outside face): ashlar body y 0..15 on a two-step plinth; the wall walk on
 * y 16 between a low parados (z 0) and a parapet one block out over the face (z 5) on corbels; merlons two wide with
 * one-block embrasures on top of the parapet. A stair climbs the inner face of the first stretch.
 *
 * Towers, west to east: a square keep (13 wide) with battlements and a small corner turret under a pointed roof; a
 * round tower (radius 5) with a flat battlemented top; a slender square tower (9 wide) under a tall steep slate roof
 * with eaves; a great round tower (radius 7) with a corbelled parapet round a low conical roof. Walls two thick, round
 * headed windows and arrow loops, doors through from the wall walk.
 *
 * /capitalsample wall builds it with its west tower's centre at the player (dev command; flattens the ground).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class CapitalWall {
    public static final int TOWER_GAP = 28, WALK = 16, LENGTH = 3 * TOWER_GAP;

    enum Kind {
        KEEP(27, 6, false), ROUND(20, 5.3, true), SPIRE(28, 4, false), GREAT(24, 7.3, true),
        // the full-size ring's towers, sized to its tall broad curtain (their tops come from the ring)
        BIG_ROUND(0, 10.3, true), BIG_GREAT(0, 13.3, true),
        // the two towers flanking a gate out on the field, under tall cones
        GATE(0, 7.3, true);

        final int top;
        final double size;
        final boolean round;

        Kind(int top, double size, boolean round) {
            this.top = top;
            this.size = size;
            this.round = round;
        }
    }

    record Tower(int cx, int cz, Kind kind) {
        /** Inside the tower's plan grown by {@code grow} (0 the body, -2 the room inside, 1 the parapet ring). */
        boolean in(int x, int z, int grow) {
            int dx = x - cx, dz = z - cz;
            return kind.round ? Math.hypot(dx, dz) <= kind.size + grow : Math.max(Math.abs(dx), Math.abs(dz)) <= (int) kind.size + grow;
        }
    }

    private static final List<Tower> TOWERS = List.of(new Tower(0, 6, Kind.KEEP), new Tower(TOWER_GAP, 6, Kind.ROUND),
            new Tower(2 * TOWER_GAP, 6, Kind.SPIRE), new Tower(LENGTH, 6, Kind.GREAT));

    private final ServerLevel level;
    private final BlockPos o;
    private final int zShift;
    final List<BlockPos> placed = new ArrayList<>();

    /** Coordinates given to {@link #set} are relative to {@code origin}, z moved by {@code zShift}. */
    CapitalWall(ServerLevel level, BlockPos origin, int zShift) {
        this.level = level;
        this.o = origin;
        this.zShift = zShift;
    }

    /** Builds the sample with the west tower's centre at {@code origin} (its x; the wall's inside edge is origin z - 6). */
    public static void build(ServerLevel level, BlockPos origin) {
        CapitalWall w = new CapitalWall(level, origin, -6);
        w.ground();
        for (Tower t : TOWERS) {
            w.tower(t, 0, new int[] {WALK}, t.kind().top, (x, z) -> 0);
            w.openings(t);
            w.doors(t);
        }
        w.curtain(); // after the towers: it covers their plinth where it meets them
        w.join();
    }

    // ---------------------------------------------------------------- helpers, in sample coordinates (towers at z 6)

    /** Ashlar laid below {@code moss} (y relative to the origin) is the mossy kind, below {@code grime} the grimy kind. */
    int moss = Integer.MIN_VALUE, grime = Integer.MIN_VALUE;

    void set(int x, int y, int z, BlockState s) {
        BlockPos p = o.offset(x, y, z + zShift);
        if (y < grime && s.is(CapitalBlocks.ASHLAR.get()))
            s = (y < moss ? CapitalBlocks.ASHLAR_MOSSY : CapitalBlocks.ASHLAR_WEATHERED).get().defaultBlockState();
        level.setBlock(p, s.getBlock() instanceof AshlarBlock ? AshlarBlock.at(s, p) : s, Block.UPDATE_CLIENTS);
        // only blocks that take their shape from neighbours need the join pass (keeps the full-size ring's list small)
        if (!(s.getBlock() instanceof AshlarBlock) && !s.isAir()) placed.add(p);
    }

    static BlockState ashlar() {
        return CapitalBlocks.ASHLAR.get().defaultBlockState();
    }

    static BlockState stairs(BlockState base, Direction facing, boolean top) {
        return base.setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    static BlockState merlon(Direction facing) {
        return CapitalBlocks.MERLON.get().defaultBlockState().setValue(MerlonBlock.FACING, facing);
    }

    /** Facing out from the tower at cx, by the larger of the two offsets. */
    static Direction out(int x, int z, int cx, int cz) {
        int dx = x - cx, dz = z - cz;
        return Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
    }

    private static boolean inTower(int x, int z) {
        for (Tower t : TOWERS) if (t.in(x, z, 0)) return true;
        return false;
    }

    // ---------------------------------------------------------------- the parts

    /** Flat grass round the sample; a trodden gravel strip along the outer foot, a path inside. */
    private void ground() {
        for (int x = -20; x <= LENGTH + 20; x++)
            for (int z = -24; z <= 30; z++) {
                for (int y = 0; y <= 50; y++) set(x, y, z, Blocks.AIR.defaultBlockState());
                BlockState top = Blocks.GRASS_BLOCK.defaultBlockState();
                long h = (x * 341873128712L ^ z * 132897987541L) & 15;
                if (z >= 15 && z <= 16 || z == 17 && h < 6) top = h < 9 ? Blocks.GRAVEL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState();
                if (z >= -4 && z <= -3) top = Blocks.DIRT_PATH.defaultBlockState();
                set(x, -1, z, top);
                if (top.is(Blocks.GRASS_BLOCK) && h == 3 && (z < -6 || z > 18)) set(x, 0, z, Blocks.SHORT_GRASS.defaultBlockState());
            }
    }

    private void curtain() {
        BlockState coping = CapitalBlocks.COPING.get().defaultBlockState();
        BlockState copingStairs = CapitalBlocks.COPING_STAIRS.get().defaultBlockState();
        for (int x = 0; x <= LENGTH; x++) {
            for (int z = 0; z <= 4; z++)
                if (!inTower(x, z)) for (int y = 0; y <= WALK; y++) set(x, y, z, ashlar());
            if (!inTower(x, 5)) {
                // plinth: an ashlar course and a weathered step out in front of it
                set(x, 0, 5, ashlar());
                set(x, 1, 5, stairs(copingStairs, Direction.NORTH, false));
                // corbels carry the parapet one block out
                set(x, WALK, 5, CapitalBlocks.CORBEL.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, Direction.SOUTH));
                boolean embrasure = Math.floorMod(x, 3) == 2;
                set(x, WALK + 1, 5, embrasure ? coping : ashlar());
                if (!embrasure) {
                    set(x, WALK + 2, 5, merlon(Direction.SOUTH));
                    set(x, WALK + 3, 5, merlon(Direction.SOUTH));
                }
            }
            if (!inTower(x, 6)) set(x, 0, 6, stairs(copingStairs, Direction.NORTH, false));
            // the parados behind the walk, open where the stair comes up
            if (!inTower(x, 0) && x != 26 && x != 27) set(x, WALK + 1, 0, coping);
        }
        // a stair up the inner face: a ramp two blocks deep, on piers every fourth block, arched between them
        for (int k = 0; k <= WALK; k++) {
            int x = 10 + k;
            boolean pier = k % 4 == 0;
            for (int y = pier ? 0 : Math.max(0, k - 2); y < k; y++) set(x, y, -1, ashlar());
            if (!pier && k > 3 && k % 4 != 2) set(x, k - 3, -1, stairs(copingStairs, k % 4 == 1 ? Direction.WEST : Direction.EAST, true)); // arch shoulders
            set(x, k, -1, stairs(copingStairs, Direction.EAST, false));
        }
    }

    /**
     * A tower: solid from three below {@code floor0} (its ground floor), floors at {@code floors} and at {@code top}, a
     * plinth ring on the ground (given per column), the battlements or eaves on a corbel course at the top, and its roof.
     */
    void tower(Tower t, int floor0, int[] floors, int top, java.util.function.IntBinaryOperator ground) {
        Kind kind = t.kind();
        int cx = t.cx(), cz = t.cz();
        BlockState coping = CapitalBlocks.COPING.get().defaultBlockState();
        BlockState copingStairs = CapitalBlocks.COPING_STAIRS.get().defaultBlockState();
        BlockState corbel = CapitalBlocks.CORBEL.get().defaultBlockState();
        int r = (int) Math.ceil(kind.size) + 2;
        for (int x = cx - r; x <= cx + r; x++)
            for (int z = cz - r; z <= cz + r; z++) {
                Direction out = out(x, z, cx, cz);
                if (t.in(x, z, 0)) {
                    boolean wall = !t.in(x, z, -2);
                    for (int y = floor0 - 3; y <= top; y++) {
                        boolean floor = y <= floor0 || y == top;
                        for (int f : floors) floor |= y == f;
                        set(x, y, z, wall || floor ? ashlar() : Blocks.AIR.defaultBlockState());
                    }
                } else if (t.in(x, z, 1)) {
                    // plinth ring at the foot; a corbel course at the top, carrying battlements or the eaves
                    set(x, ground.applyAsInt(x, z), z, stairs(copingStairs, out.getOpposite(), false));
                    set(x, top, z, corbel.setValue(CapitalBlocks.Facing.FACING, out));
                    if (kind == Kind.SPIRE || kind == Kind.BIG_GREAT || kind == Kind.GATE) continue; // eaves over the corbels instead
                    set(x, top + 1, z, ashlar());
                    if (embrasure(t, x, z)) set(x, top + 1, z, coping);
                    else {
                        set(x, top + 2, z, merlon(out));
                        set(x, top + 3, z, merlon(out));
                    }
                }
            }
        switch (kind) {
            case KEEP -> turret(cx - (int) kind.size, cz - (int) kind.size, top);
            case SPIRE -> spireRoof(t, top);
            case GREAT -> coneRoof(t, top);
            case BIG_GREAT, GATE -> steepCone(t, top);
            case ROUND, BIG_ROUND -> {}
        }
    }

    /** Merlons two wide, embrasures one: on a square ring symmetric round each side's middle with solid corners. */
    private static boolean embrasure(Tower t, int x, int z) {
        int dx = x - t.cx(), dz = z - t.cz();
        if (t.kind().round) {
            int n = 3 * (int) Math.round(2 * Math.PI * (t.kind().size + 0.8) / 3);
            int seg = (int) Math.floor((Math.atan2(dz, dx) + Math.PI) / (2 * Math.PI) * n);
            return Math.floorMod(seg, 3) == 2;
        }
        int h = (int) t.kind().size;
        int along = Math.abs(dx) == h + 1 ? dz : Math.abs(dz) == h + 1 ? dx : 99;
        return Math.abs(along) <= h - 1 && Math.floorMod(along, 3) == 0;
    }

    /** Windows and arrow loops on the outer face, and on the open end of the end towers. */
    private void openings(Tower t) {
        BlockState window = CapitalBlocks.WINDOW.get().defaultBlockState(), loop = CapitalBlocks.ARROW_LOOP.get().defaultBlockState();
        Direction end = t.cx() == 0 ? Direction.WEST : t.cx() == LENGTH ? Direction.EAST : null;
        switch (t.kind()) {
            case KEEP -> {
                for (int y : new int[] {7, 13, 20}) {
                    opening(t, Direction.SOUTH, -2, y, 2, window);
                    opening(t, Direction.SOUTH, 2, y, 2, window);
                    if (end != null) opening(t, end, 0, y, 2, window);
                }
                opening(t, Direction.SOUTH, 0, 2, 3, loop);
            }
            case ROUND -> {
                opening(t, Direction.SOUTH, 0, 3, 3, loop);
                opening(t, Direction.SOUTH, 0, 11, 2, window);
            }
            case SPIRE -> {
                opening(t, Direction.SOUTH, 0, 2, 3, loop);
                for (int y : new int[] {8, 14, 21}) opening(t, Direction.SOUTH, 0, y, 2, window);
            }
            case GREAT -> {
                opening(t, Direction.SOUTH, 0, 2, 3, loop);
                for (int y : new int[] {8, 15}) {
                    for (int off : new int[] {-3, 0, 3}) opening(t, Direction.SOUTH, off, y, 2, window);
                    if (end != null) opening(t, end, 0, y, 2, window);
                }
            }
        }
    }

    /** n blocks of {@code block} stacked from y0 in the outermost wall block facing f, {@code off} to the side of the middle. */
    void opening(Tower t, Direction f, int off, int y0, int n, BlockState block) {
        Direction side = f.getClockWise();
        int x = t.cx() + side.getStepX() * off, z = t.cz() + side.getStepZ() * off;
        while (t.in(x + f.getStepX(), z + f.getStepZ(), 0)) {
            x += f.getStepX();
            z += f.getStepZ();
        }
        for (int y = y0; y < y0 + n; y++) {
            set(x, y, z, block.setValue(ArrowLoopBlock.FACING, f));
            set(x - f.getStepX(), y, z - f.getStepZ(), Blocks.AIR.defaultBlockState()); // through the inner skin
        }
    }

    /** Doors from the wall walk through the tower (z 2..3), round-arched where they pass through the wall. */
    private void doors(Tower t) {
        BlockState copingStairs = CapitalBlocks.COPING_STAIRS.get().defaultBlockState();
        for (int step : new int[] {-1, 1}) {
            if (t.cx() + step < 0 || t.cx() + step > LENGTH) continue;
            for (int x = t.cx(); t.in(x, 2, 0) || t.in(x, 3, 0) || x == t.cx(); x += step)
                for (int z = 2; z <= 3; z++) {
                    if (!t.in(x, z, 0)) continue;
                    for (int y = WALK + 1; y <= WALK + 2; y++) set(x, y, z, Blocks.AIR.defaultBlockState());
                    if (!t.in(x, z, -2)) set(x, WALK + 3, z, stairs(copingStairs, z == 2 ? Direction.NORTH : Direction.SOUTH, true));
                }
        }
    }

    /** A small square turret on the keep's corner, rising above its battlements under a pointed slate roof and a flag. */
    private void turret(int tx, int tz, int top) {
        BlockState slate = CapitalBlocks.SLATE.get().defaultBlockState(), slateStairs = CapitalBlocks.SLATE_STAIRS.get().defaultBlockState();
        for (int x = tx - 1; x <= tx + 1; x++)
            for (int z = tz - 1; z <= tz + 1; z++)
                for (int y = top + 1; y <= top + 5; y++) set(x, y, z, ashlar());
        int y = top + 6;
        for (int rk = 2; rk >= 0; rk--) { // a stair course over a slate course per step in, the eaves standing out
            square(tx, tz, rk, y++, slate, slateStairs);
            if (rk > 0) square(tx, tz, rk - 1, y++, slate, null);
        }
        flag(tx, y, tz);
    }

    /** The slender tower's roof: eaves one out over the corbels, then two courses per step in, steep like a spire. */
    private void spireRoof(Tower t, int top) {
        BlockState slate = CapitalBlocks.SLATE.get().defaultBlockState(), slateStairs = CapitalBlocks.SLATE_STAIRS.get().defaultBlockState();
        int y = top + 1;
        for (int rk = (int) t.kind().size + 1; rk >= 0; rk--) {
            square(t.cx(), t.cz(), rk, y++, slate, slateStairs);
            if (rk > 0) square(t.cx(), t.cz(), rk - 1, y++, slate, null);
        }
        flag(t.cx(), y, t.cz());
    }

    /** A square of half-size rk at y: stairs facing in round its edge (if given), slate inside. */
    private void square(int cx, int cz, int rk, int y, BlockState slate, BlockState edgeStairs) {
        for (int x = cx - rk; x <= cx + rk; x++)
            for (int z = cz - rk; z <= cz + rk; z++) {
                boolean edge = edgeStairs != null && rk > 0 && Math.max(Math.abs(x - cx), Math.abs(z - cz)) == rk;
                set(x, y, z, edge ? stairs(edgeStairs, out(x, z, cx, cz).getOpposite(), false) : slate);
            }
    }

    /**
     * A tall cone over the whole tower, rising two for every one in, its eaves standing out over the corbel course: a
     * shell two blocks thick, each column topped with a stair facing in so the slope reads smooth, a flag at the point.
     */
    private void steepCone(Tower t, int top) {
        BlockState slate = CapitalBlocks.SLATE.get().defaultBlockState(), slateStairs = CapitalBlocks.SLATE_STAIRS.get().defaultBlockState();
        double R = t.kind().size + 1.2;
        int cx = t.cx(), cz = t.cz(), r = (int) Math.ceil(R), peak = top + 1 + (int) (2 * R);
        for (int x = cx - r; x <= cx + r; x++)
            for (int z = cz - r; z <= cz + r; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d > R) continue;
                int h = top + 1 + (int) (2 * (R - d));
                for (int y = Math.max(top + 1, h - 2); y < h; y++) set(x, y, z, slate);
                set(x, h, z, d < 0.5 ? slate : stairs(slateStairs, out(x, z, cx, cz).getOpposite(), false));
            }
        flag(cx, peak + 1, cz);
    }

    /** The great tower's low cone inside its battlements, leaving a walk two wide. */
    private void coneRoof(Tower t, int top) {
        BlockState slate = CapitalBlocks.SLATE.get().defaultBlockState(), slateStairs = CapitalBlocks.SLATE_STAIRS.get().defaultBlockState();
        int cx = t.cx(), cz = t.cz(), y = top + 1, r = (int) t.kind().size;
        for (double rk = t.kind().size - 2; rk > 0.6; rk -= 1, y++)
            for (int x = cx - r; x <= cx + r; x++)
                for (int z = cz - r; z <= cz + r; z++) {
                    double d = Math.hypot(x - cx, z - cz);
                    if (d > rk) continue;
                    set(x, y, z, d > rk - 1 ? stairs(slateStairs, out(x, z, cx, cz).getOpposite(), false) : slate);
                }
        flag(cx, y, cz);
    }

    /** A pole of dark oak fences under the Capital's pennant, streaming east (one wind for every tower). */
    void flag(int x, int y, int z) {
        for (int k = 0; k < 4; k++) set(x, y + k, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
        set(x + 1, y + 4, z, CapitalBlocks.PENNANT.get().defaultBlockState()); // carries the pole's top over (x, y + 4)
    }

    /** Every placed block takes its shape from its neighbours: stair corners, joined merlons and loops. */
    void join() {
        join(0, 1);
    }

    /** {@link #join} for part {@code part} of {@code parts} of the placed blocks (a long list, done over several steps). */
    void join(int part, int parts) {
        List<BlockPos> mine = placed.subList(placed.size() * part / parts, placed.size() * (part + 1) / parts);
        for (int pass = 0; pass < 2; pass++)
            for (BlockPos p : mine) {
                BlockState s = level.getBlockState(p);
                BlockState t = Block.updateFromNeighbourShapes(s, level, p);
                if (t != s) level.setBlock(p, t, Block.UPDATE_CLIENTS);
            }
    }

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("capitalsample").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("wall").executes(ctx -> {
                    CommandSourceStack src = ctx.getSource();
                    BlockPos at = BlockPos.containing(src.getPosition());
                    ServerLevel level = src.getLevel();
                    at = new BlockPos(at.getX(), level.getHeight(Heightmap.Types.WORLD_SURFACE, at.getX(), at.getZ()), at.getZ());
                    build(level, at);
                    src.sendSuccess(() -> Component.literal("Capital wall sample built"), false);
                    return 1;
                }))
                .then(Commands.literal("ring").executes(ctx -> {
                    CommandSourceStack src = ctx.getSource();
                    var ring = CapitalRing.build(src.getLevel(), BlockPos.containing(src.getPosition()), CapitalRing.FULL_RADIUS);
                    src.sendSuccess(() -> Component.literal("Capital ring wall built: " + ring.towers().size() + " towers"), false);
                    return 1;
                })));
    }
}
