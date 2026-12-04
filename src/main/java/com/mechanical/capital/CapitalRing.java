package com.mechanical.capital;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mechanical.EarthBlocks;
import com.mechanical.capital.CapitalBlocks.ArrowLoopBlock;
import com.mechanical.capital.CapitalWall.Kind;
import com.mechanical.capital.CapitalWall.Tower;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import com.mechanical.worldgen.StoneBridge;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * A test of the Capital's wall round a large area on real ground (docs/capital-plan.md): an irregular closed ring of
 * straight curtains between round towers, the curtains at any angle. Each curtain keeps one wall-walk height (the
 * ground along it plus {@link #HEIGHT}, and well over its highest point); the towers take up the steps between them.
 * The wall stands on the ground column by column with its footing three blocks down. Every tree it touches goes whole,
 * trunk and crown, and dropped items are swept up afterwards, so nothing cut or decaying is left along it.
 *
 * Curtain section across its line (s, outward positive, in layers of a four-connected digital line so that diagonal
 * runs never touch only at corners): layers 0..BODY-1 the body (0 inside, carrying the parados), BODY the parapet on
 * corbels with merlons, and from BODY outwards a battered foot stepping down four courses to the ground.
 */
public final class CapitalRing {
    /** The nominal size the plan is drawn at (docs/capital-plan.md, drawing 2: about 1170 across, the wall near 3,950 long). */
    public static final int FULL_RADIUS = 560;
    /** Wall walk over the ground along a curtain, the body's thickness, and the spacing of towers along the outline. */
    static final int HEIGHT = 40, BODY = 12, GAP = 72, GATE_PUSH = 9;

    public record Ring(BlockPos centre, List<Tower> towers, int[] walks, int[] tops, int[] floors, List<Gate> gates, CapitalRing self) {}

    /** A gate: its passage's middle at (x, y, z) from the centre, y its floor; out the way it faces the field. */
    public record Gate(int x, int y, int z, Direction out) {}

    private final ServerLevel level;
    private final BlockPos centre;
    private final CapitalWall w;
    private final Map<Long, Integer> grounds = new HashMap<>();
    private final List<Tower> towers = new ArrayList<>();
    private int radius;
    private int[] walks, tops, floors, avgs;
    private List<Integer> gateAt;
    /** Shapes the land inside to the plan's levels (made with the plan, once the wall's ground is known). */
    private CapitalGround shaper;
    private final List<Gate> gates = new ArrayList<>();
    /** Leaves a felled tree left because another tree held them: that tree may be felled later, so they are checked last. */
    private final Set<BlockPos> spared = new HashSet<>();

    CapitalRing(ServerLevel level, BlockPos centre) {
        this.level = level;
        this.centre = new BlockPos(centre.getX(), 0, centre.getZ());
        this.w = new CapitalWall(level, this.centre, 0); // x, z from the centre; y absolute
    }

    /** Builds a ring of about {@code radius} round {@code centre} (x, z). */
    public static Ring build(ServerLevel level, BlockPos centre, int radius) {
        return new CapitalRing(level, centre).build(radius);
    }

    /** Only the part of the ring round its first gate (the steps working within 6 chunks of it): a quick look at one gate. */
    static Ring buildFirstGate(ServerLevel level, BlockPos centre, int radius) {
        CapitalRing b = new CapitalRing(level, centre);
        int[] g = gateWays(radius).getFirst();
        ChunkPos at = new ChunkPos((centre.getX() + g[0]) >> 4, (centre.getZ() + g[1]) >> 4);
        for (Step st : b.steps(radius))
            if (st.chunks().stream().anyMatch(c -> Math.abs(c.x() - at.x()) <= 6 && Math.abs(c.z() - at.z()) <= 6)) st.run().run();
        return b.ring();
    }

    /**
     * The y of the first free block over the land at (x, z) from the centre, as the terrain generator made it (under water:
     * the bed). Taken from the generator, not the world, so it is the same before and after building, without trees, and
     * without loading a chunk: a build that stopped half way starts again the same.
     */
    int ground(int x, int z) {
        return grounds.computeIfAbsent(((long) x << 32) ^ (z & 0xffffffffL), k -> level.getChunkSource().getGenerator()
                .getBaseHeight(centre.getX() + x, centre.getZ() + z, Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState()));
    }

    /** The ring's outline (the plan's wall line): its radius at angle a (radians, from +x towards +z) as a share of the nominal radius. */
    public static double radiusAt(double a) {
        return CapitalPlan.PLAN.radiusAt(a) / FULL_RADIUS;
    }

    /** The ring's plan (no terrain): the towers in order round it, and the curtains with a gate. */
    record Layout(List<Tower> towers, List<Integer> gateAt) {}

    /** How far along the wall either side of a gate's point (CapitalPlan) its towers stand, before they step back by GATE_PUSH. */
    static final int GATE_HALF = 36;

    /**
     * The towers along the plan's wall line, scaled to {@code radius}: a great tower on every corner, round ones between
     * at most about GAP apart, and at each gate's corner two round towers instead, the gate curtain between them.
     */
    static Layout layout(int radius) {
        CapitalPlan plan = CapitalPlan.PLAN;
        double k = radius / (double) FULL_RADIUS;
        int n = plan.wall.size();
        Set<Integer> gateCorners = new HashSet<>();
        for (CapitalPlan.Gate g : plan.gates) gateCorners.add(g.at());
        List<Tower> towers = new ArrayList<>();
        List<Integer> gateAt = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int[] a = plan.wall.get(i), b = plan.wall.get((i + 1) % n);
            double ax = a[0] * k, az = a[1] * k, l = Math.hypot(b[0] - a[0], b[1] - a[1]) * k, ux = (b[0] - a[0]) * k / l, uz = (b[1] - a[1]) * k / l;
            double from = gateCorners.contains(i) ? GATE_HALF : 0, to = gateCorners.contains((i + 1) % n) ? l - GATE_HALF : l;
            int m = Math.max(1, (int) Math.round((to - from) / GAP));
            for (int j = 0; j < m; j++) {
                double t = from + (to - from) * j / m;
                towers.add(new Tower((int) Math.round(ax + ux * t), (int) Math.round(az + uz * t), j == 0 && from == 0 ? Kind.BIG_GREAT : Kind.BIG_ROUND));
            }
            if (to < l) {
                gateAt.add(towers.size());
                towers.add(new Tower((int) Math.round(ax + ux * to), (int) Math.round(az + uz * to), Kind.BIG_ROUND));
            }
        }
        // the towers either side of a gate stand back from it, leaving the gatehouse room to stand alone
        int t = towers.size();
        for (int i : gateAt) {
            Tower a = towers.get(i), b = towers.get((i + 1) % t);
            double l = Math.hypot(b.cx() - a.cx(), b.cz() - a.cz()), ux = (b.cx() - a.cx()) / l, uz = (b.cz() - a.cz()) / l;
            towers.set(i, new Tower((int) Math.round(a.cx() - ux * GATE_PUSH), (int) Math.round(a.cz() - uz * GATE_PUSH), Kind.BIG_ROUND));
            towers.set((i + 1) % t, new Tower((int) Math.round(b.cx() + ux * GATE_PUSH), (int) Math.round(b.cz() + uz * GATE_PUSH), Kind.BIG_ROUND));
        }
        return new Layout(towers, gateAt);
    }

    /**
     * The four land gates of a ring of this radius round (0, 0): for each, the point on the road just outside the gatehouse
     * and the way out, {x, z, dx, dz}. What the road network leads its roads to.
     */
    public static List<int[]> gateWays(int radius) {
        Layout l = layout(radius);
        List<int[]> out = new ArrayList<>();
        int n = l.towers().size();
        for (int i : l.gateAt()) {
            Tower a = l.towers().get(i), b = l.towers().get((i + 1) % n);
            int[] g = gateMid(a, b);
            Direction d = Direction.from2DDataValue(g[2]);
            int far = GateHouse.TOWER_FRONT + 3;
            out.add(new int[] {g[0] + d.getStepX() * far, g[1] + d.getStepZ() * far, d.getStepX(), d.getStepZ()});
        }
        return out;
    }

    /**
     * From a gate way's point on out to where the gate's own road gives out: the world's roads begin there, at the land's
     * height, so they never meet the gate's ground (cleared and laid by the gatehouse) with a cut or a bank of their own.
     */
    public static final int ROAD_ON = GateHouse.END - GateHouse.TOWER_FRONT - 3;

    /** A gate's middle on the wall line between towers a and b, and its outward facing as a 2D data value. */
    private static int[] gateMid(Tower a, Tower b) {
        int mx = (int) Math.round((a.cx() + b.cx()) / 2.0), mz = (int) Math.round((a.cz() + b.cz()) / 2.0);
        double nx = b.cz() - a.cz(), nz = -(b.cx() - a.cx());
        if (nx * mx + nz * mz < 0) {
            nx = -nx;
            nz = -nz;
        }
        return new int[] {mx, mz, cardinal(nx, nz).get2DDataValue()};
    }

    private Ring build(int radius) {
        for (Step st : steps(radius)) st.run().run();
        return ring();
    }

    /** The ring as built (after the last step). */
    Ring ring() {
        return new Ring(centre, List.copyOf(towers), walks, tops, floors, List.copyOf(gates), this);
    }

    /** One piece of the build, with the chunks (world chunk x, z) it works in: loaded first, so it never waits on generation. */
    public record Step(List<ChunkPos> chunks, Runnable run) {}

    /** A builder for a ring round {@code centre}, to be run step by step (the Capital in a world: {@link CapitalBuild}). */
    static CapitalRing at(ServerLevel level, BlockPos centre) {
        return new CapitalRing(level, centre);
    }

    /** The world chunks over the box x0..x1, z0..z1 (from the centre). */
    private List<ChunkPos> chunks(int x0, int z0, int x1, int z1) {
        List<ChunkPos> out = new ArrayList<>();
        for (int cx = (centre.getX() + x0) >> 4; cx <= (centre.getX() + x1) >> 4; cx++)
            for (int cz = (centre.getZ() + z0) >> 4; cz <= (centre.getZ() + z1) >> 4; cz++) out.add(new ChunkPos(cx, cz));
        return out;
    }

    private List<ChunkPos> around(Tower t, int r) {
        return chunks(t.cx() - r, t.cz() - r, t.cx() + r, t.cz() + r);
    }

    private List<ChunkPos> along(Tower a, Tower b, int r) {
        return chunks(Math.min(a.cx(), b.cx()) - r, Math.min(a.cz(), b.cz()) - r, Math.max(a.cx(), b.cx()) + r, Math.max(a.cz(), b.cz()) + r);
    }

    /**
     * The whole build in steps: first the plan (heights from the generator, no blocks), then clearing, the towers, the
     * curtains, the fires, the gatehouses, doors and windows, emptying the land inside, and the joining pass. Every step
     * can be run again over its own work, so a build cut off by a restart is simply started over.
     */
    List<Step> steps(int radius) {
        this.radius = radius;
        Layout lay = layout(radius);
        towers.clear();
        towers.addAll(lay.towers());
        gateAt = lay.gateAt();
        gates.clear();
        int n = towers.size();
        walks = new int[n];
        tops = new int[n];
        floors = new int[n];
        avgs = new int[n];
        for (int i = 0; i < n; i++) {
            Tower a = towers.get(i), b = towers.get((i + 1) % n);
            double l = Math.hypot(b.cx() - a.cx(), b.cz() - a.cz()), sum = 0;
            int max = Integer.MIN_VALUE, count = 0;
            for (double t = 0; t <= l; t += 1) {
                int g = ground((int) Math.round(a.cx() + (b.cx() - a.cx()) * t / l), (int) Math.round(a.cz() + (b.cz() - a.cz()) * t / l));
                sum += g;
                count++;
                max = Math.max(max, g);
            }
            avgs[i] = (int) Math.round(sum / count);
            walks[i] = Math.max(avgs[i] + HEIGHT, max + HEIGHT / 2);
        }
        shaper = new CapitalGround(level, this, centre, (int) Math.round(java.util.Arrays.stream(avgs).average().orElse(64)) - 6);
        for (int i = 0; i < n; i++) {
            Tower t = towers.get(i);
            int r = (int) Math.ceil(t.kind().size), low = Integer.MAX_VALUE;
            for (int x = t.cx() - r; x <= t.cx() + r; x++)
                for (int z = t.cz() - r; z <= t.cz() + r; z++) if (t.in(x, z, 0)) low = Math.min(low, ground(x, z));
            floors[i] = low;
            tops[i] = Math.max(walks[i], walks[(i + n - 1) % n]) + (t.kind() == Kind.BIG_GREAT ? 14 : 9);
        }
        List<Step> st = new ArrayList<>();
        // clear trees and plants where the wall goes, then build: towers, curtains, doors and openings
        for (int k = 0; k < n; k++) {
            int i = k;
            st.add(new Step(around(towers.get(i), 16), () -> clearTower(towers.get(i), tops[i])));
        }
        for (int i : gateAt) {
            GateHouse g = gateFrame(towers.get(i), towers.get((i + 1) % n));
            st.add(new Step(g.chunks(), () -> g.clear(walks[i])));
        }
        for (int k = 0; k < n; k++) {
            int i = k;
            st.add(new Step(along(towers.get(i), towers.get((i + 1) % n), 24), () -> curtain(towers.get(i), towers.get((i + 1) % n), walks[i], 0, true)));
        }
        for (int k = 0; k < n; k++) {
            int i = k;
            st.add(new Step(around(towers.get(i), 16), () -> {
                List<Integer> fl = new ArrayList<>(List.of(walks[i], walks[(i + n - 1) % n]));
                for (int y = floors[i] + 10; y < tops[i] - 4; y += 10) fl.add(y); // storeys every ten blocks
                w.moss = mossLine(floors[i] + 3);
                w.grime = mossLine(w.moss + 8);
                w.tower(towers.get(i), floors[i], fl.stream().mapToInt(Integer::intValue).toArray(), tops[i], this::ground);
                foot(towers.get(i));
                towerBands(towers.get(i), Math.min(walks[i], walks[(i + n - 1) % n]));
            }));
        }
        for (int k = 0; k < n; k++) {
            int i = k;
            st.add(new Step(along(towers.get(i), towers.get((i + 1) % n), 24), () -> curtain(towers.get(i), towers.get((i + 1) % n), walks[i], avgs[i], false)));
        }
        for (int k = 0; k < n; k++) {
            int i = k;
            if (towers.get(i).kind() == Kind.BIG_ROUND) st.add(new Step(around(towers.get(i), 4), () -> {
                w.moss = w.grime = Integer.MIN_VALUE;
                beacon(towers.get(i), tops[i]);
            }));
        }
        for (int i : gateAt) {
            GateHouse g = gateFrame(towers.get(i), towers.get((i + 1) % n));
            st.add(new Step(g.chunks(), () -> {
                gates.add(g.build(walks[i]));
                w.moss = w.grime = Integer.MIN_VALUE;
            }));
        }
        for (int k = 0; k < n; k++) {
            int i = k;
            st.add(new Step(around(towers.get(i), 12), () -> {
                Tower t = towers.get(i);
                door(t, towers.get((i + 1) % n), walks[i]);
                door(t, towers.get((i + n - 1) % n), walks[(i + n - 1) % n]);
                openings(t, floors[i], tops[i]);
                banner(t, tops[i]);
            }));
        }
        // the land inside emptied down to the ground and shaped to the plan's levels, a chunk at a time
        int reach = (int) (radius * 1.2) + 2;
        for (ChunkPos c : chunks(-reach, -reach, reach, reach)) {
            int lx = c.getMiddleBlockX() - centre.getX(), lz = c.getMiddleBlockZ() - centre.getZ();
            if (inside(lx, lz) > -12) st.add(new Step(List.of(c), () -> {
                empty(c);
                shaper.shape(c);
            }));
        }
        int parts = 16;
        for (int k = 0; k < parts; k++) {
            int part = k;
            st.add(new Step(List.of(), () -> w.join(part, parts)));
        }
        st.add(new Step(List.of(), () -> {
            orphans();
            // anything that fell while building (a leaf, a sapling, a torn-off plant) is swept up
            int r = (int) (radius * 1.25) + 40;
            AABB box = new AABB(centre.getX() - r, level.getMinY(), centre.getZ() - r, centre.getX() + r, level.getMaxY(), centre.getZ() + r);
            level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
        }));
        return st;
    }

    /**
     * How far (x, z) from the centre lies inside the ring's curtains: the distance in from the line between the two towers
     * either side of it (negative outside).
     */
    double inside(int x, int z) {
        int n = towers.size();
        double ang = Math.atan2(z, x);
        for (int i = 0; i < n; i++) {
            Tower a = towers.get(i), b = towers.get((i + 1) % n);
            double aa = Math.atan2(a.cz(), a.cx()), ab = Math.atan2(b.cz(), b.cx());
            double span = Math.floorMod((long) Math.round((ab - aa) * 1e6), (long) Math.round(2 * Math.PI * 1e6)) / 1e6;
            double off = Math.floorMod((long) Math.round((ang - aa) * 1e6), (long) Math.round(2 * Math.PI * 1e6)) / 1e6;
            if (off > span) continue;
            double l = Math.hypot(b.cx() - a.cx(), b.cz() - a.cz()), nx = -(b.cz() - a.cz()) / l, nz = (b.cx() - a.cx()) / l;
            if (nx * -a.cx() + nz * -a.cz() < 0) {
                nx = -nx;
                nz = -nz;
            }
            return (x - a.cx()) * nx + (z - a.cz()) * nz;
        }
        return -1;
    }

    /**
     * Empties chunk c of everything but the land: inside the ring, well clear of the wall, its towers and the gates, all
     * that stands over the ground the generator made (trees, plants, buildings, a road's banks) goes, what was built into
     * the ground goes too, a road's or yard's floor turns back to grass, and every creature in it is taken away. Water stays.
     */
    private void empty(ChunkPos c) {
        var gen = level.getChunkSource().getGenerator();
        var rs = level.getChunkSource().randomState();
        int bx = c.getMinBlockX(), bz = c.getMinBlockZ();
        int[][] base = new int[5][5]; // the ground every four blocks, between them interpolated
        for (int i = 0; i < 5; i++)
            for (int j = 0; j < 5; j++) base[i][j] = gen.getBaseHeight(bx + i * 4, bz + j * 4, Heightmap.Types.OCEAN_FLOOR_WG, level, rs);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++)
            for (int dz = 0; dz < 16; dz++) {
                int X = bx + dx, Z = bz + dz, lx = X - centre.getX(), lz = Z - centre.getZ();
                if (inside(lx, lz) < 20 || nearWorks(lx, lz)) continue;
                int i = dx >> 2, j = dz >> 2;
                double fx = (dx & 3) / 4.0, fz = (dz & 3) / 4.0;
                int est = (int) Math.round(base[i][j] * (1 - fx) * (1 - fz) + base[i + 1][j] * fx * (1 - fz) + base[i][j + 1] * (1 - fx) * fz
                        + base[i + 1][j + 1] * fx * fz);
                // over the highest of the four corners round it nothing can be the land (on a slope the estimate runs low)
                int roof = Math.max(Math.max(base[i][j], base[i + 1][j]), Math.max(base[i][j + 1], base[i + 1][j + 1]));
                int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, X, Z) - 1;
                for (; y >= est - 6; y--) {
                    BlockState s = level.getBlockState(p.set(X, y, Z));
                    if (s.isAir()) continue;
                    boolean high = y > roof + 1;
                    if (s.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) {
                        if (y < est) break;
                        continue;
                    }
                    if (!high && !built(s)) break; // the land itself
                    level.setBlock(p, s.getFluidState().isSource() ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                BlockState top = level.getBlockState(p.set(X, y, Z));
                if (top.is(Blocks.DIRT_PATH) || top.is(Blocks.FARMLAND) || top.is(BlockTags.DIRT) && !top.is(Blocks.GRASS_BLOCK) && !top.is(Blocks.PODZOL)
                        && !top.is(Blocks.MUD) && !top.is(Blocks.MOSS_BLOCK) && level.getBlockState(p.above()).isAir()
                        || top.getBlock().getDescriptionId().contains("trodden"))
                    level.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        AABB box = new AABB(bx, level.getMinY(), bz, bx + 16, level.getMaxY(), bz + 16);
        for (var e : level.getEntities((net.minecraft.world.entity.Entity) null, box, e -> !(e instanceof net.minecraft.world.entity.player.Player)))
            if (inside((int) e.getX() - centre.getX(), (int) e.getZ() - centre.getZ()) > 20) e.discard();
    }

    /** Within reach of a gatehouse or a tower, where emptying stops (they look after their own ground). */
    boolean nearWorks(int x, int z) {
        for (Tower t : towers) if (Math.abs(x - t.cx()) < 30 && Math.abs(z - t.cz()) < 30 && t.in(x, z, 10)) return true;
        return pastGates(x, z) < 0;
    }

    /** How far (x, z) lies out past the square round the nearest gate within which the gatehouse looks after its own ground. */
    int pastGates(int x, int z) {
        int n = towers.size(), past = Integer.MAX_VALUE;
        for (int i : gateAt) {
            int[] g = gateMid(towers.get(i), towers.get((i + 1) % n));
            past = Math.min(past, Math.max(Math.abs(x - g[0]), Math.abs(z - g[1])) - 48);
        }
        return past;
    }

    /** What people or plants put there, not the land: wood, leaves, plants, worked stone, anything a building is made of. */
    private static boolean built(BlockState s) {
        if (s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.is(BlockTags.PLANKS) || s.is(BlockTags.STAIRS) || s.is(BlockTags.SLABS)
                || s.is(BlockTags.WALLS) || s.is(BlockTags.FENCES) || s.is(BlockTags.FENCE_GATES) || s.is(BlockTags.DOORS) || s.is(BlockTags.TRAPDOORS)
                || s.is(BlockTags.WOOL) || s.is(BlockTags.WOOL_CARPETS) || s.is(BlockTags.BEDS) || s.is(BlockTags.STONE_BRICKS) || s.is(BlockTags.FLOWERS)
                || s.is(BlockTags.SAPLINGS) || s.is(BlockTags.CROPS) || s.is(BlockTags.ALL_SIGNS) || s.is(BlockTags.BANNERS) || s.is(Blocks.COBBLESTONE)
                || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.BRICKS) || s.is(Blocks.GLASS) || s.is(Blocks.GLASS_PANE) || s.is(Blocks.HAY_BLOCK)
                || s.is(Blocks.FARMLAND) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.CHEST) || s.is(Blocks.BARREL) || s.is(Blocks.CAMPFIRE))
            return true;
        if (s.canBeReplaced() || s.hasBlockEntity() || !s.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) return true;
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return id.contains("plank") || id.contains("brick") || id.contains("tile") || id.contains("thatch") || id.contains("log") || id.contains("wood")
                || id.contains("cobble") || id.contains("roof") || id.contains("daub") || id.contains("wattle") || id.contains("polished");
    }

    /**
     * The first y at or over {@code y} where the mossy ashlar can stop on a course joint: the ashlar picture's courses
     * meet block edges everywhere but below y % 8 == 3 and 6, so the weathered foot ends in one clean line.
     */
    static int mossLine(int y) {
        while (Math.floorMod(y, 8) == 3 || Math.floorMod(y, 8) == 6) y++;
        return y;
    }

    private boolean inTower(int x, int z) {
        for (Tower t : towers) if (Math.abs(x - t.cx()) <= 15 && Math.abs(z - t.cz()) <= 15 && t.in(x, z, 0)) return true;
        return false;
    }

    /** Takes masonry someone built at (x, z) off the ground (stairs, slabs, walls, bricks, cobbles), down to where it stood. */
    private void unbuild(int x, int z) {
        int g = ground(x, z);
        boolean any = false;
        for (int y = g + 8; y >= g - 14; y--) {
            BlockPos p = centre.offset(x, y, z);
            BlockState s = level.getBlockState(p);
            if (s.is(BlockTags.STAIRS) || s.is(BlockTags.SLABS) || s.is(BlockTags.WALLS) || s.is(BlockTags.STONE_BRICKS) || s.is(Blocks.COBBLESTONE)
                    || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.CHISELED_STONE_BRICKS)) {
                boolean wet = !level.getFluidState(p.above()).isEmpty();
                for (Direction d : Direction.Plane.HORIZONTAL) wet |= level.getFluidState(p.relative(d)).isSource();
                level.setBlock(p, wet ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS); // a pier in a stream leaves water
                any = true;
            }
        }
        if (any) grounds.remove(((long) x << 32) ^ (z & 0xffffffffL));
    }

    private void clear(int x, int z, int to) {
        for (int y = ground(x, z); y <= to; y++) {
            BlockPos p = centre.offset(x, y, z);
            BlockState s = level.getBlockState(p);
            if (s.isAir() || !s.getFluidState().isEmpty()) continue; // streams stay: the road bridges them
            if (s.is(BlockTags.LOGS)) fell(p);
            else if (s.is(BlockTags.LEAVES)) { // a crown reaching over the wall: the tree it hangs from goes whole
                BlockPos log = logOf(p);
                if (log != null) fell(log);
            }
            if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** The nearest log a leaf hangs from, searched through leaves up to six steps; null if none. */
    private BlockPos logOf(BlockPos leaf) {
        Set<BlockPos> seen = new HashSet<>(List.of(leaf));
        List<BlockPos> ring = List.of(leaf);
        for (int k = 1; k <= 6 && !ring.isEmpty(); k++) {
            List<BlockPos> next = new ArrayList<>();
            for (BlockPos p : ring)
                for (Direction d : Direction.values()) {
                    BlockPos q = p.relative(d);
                    if (!seen.add(q)) continue;
                    BlockState s = level.getBlockState(q);
                    if (s.is(BlockTags.LOGS)) return q;
                    if (s.is(BlockTags.LEAVES)) next.add(q);
                }
            ring = next;
        }
        return null;
    }

    /**
     * Takes away the whole tree a log belongs to: every log joined to it (within twelve blocks across, so a forest is
     * not followed tree to tree), then the leaves held up only by those logs, found the way leaves count their
     * distance: a leaf k steps out goes when its own distance is k, so a neighbour's crown keeps the leaves nearer to it.
     */
    private void fell(BlockPos start) {
        ArrayDeque<BlockPos> todo = new ArrayDeque<>(List.of(start));
        Set<BlockPos> logs = new HashSet<>(todo);
        while (!todo.isEmpty() && logs.size() < 800) {
            BlockPos p = todo.poll();
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1)))
                if (Math.abs(q.getX() - start.getX()) <= 12 && Math.abs(q.getZ() - start.getZ()) <= 12 && !logs.contains(q)
                        && level.getBlockState(q).is(BlockTags.LOGS)) {
                    BlockPos i = q.immutable();
                    logs.add(i);
                    todo.add(i);
                }
        }
        Set<BlockPos> seen = new HashSet<>(logs), leaves = new HashSet<>();
        List<BlockPos> ring = new ArrayList<>(logs);
        for (int k = 1; k <= 6 && !ring.isEmpty(); k++) {
            List<BlockPos> next = new ArrayList<>();
            for (BlockPos p : ring)
                for (Direction d : Direction.values()) {
                    BlockPos q = p.relative(d);
                    if (!seen.add(q)) continue;
                    BlockState s = level.getBlockState(q);
                    if (!s.is(BlockTags.LEAVES)) continue;
                    if (s.hasProperty(LeavesBlock.PERSISTENT) && s.getValue(LeavesBlock.PERSISTENT)) continue;
                    if (s.hasProperty(LeavesBlock.DISTANCE) && s.getValue(LeavesBlock.DISTANCE) < k) {
                        spared.add(q.immutable());
                        continue;
                    }
                    leaves.add(q);
                    next.add(q);
                }
            ring = next;
        }
        for (BlockPos p : logs) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        for (BlockPos p : leaves) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Spared leaves whose holding tree went later, and every leaf hanging only from them, are taken away. */
    private void orphans() {
        ArrayDeque<BlockPos> todo = new ArrayDeque<>(spared);
        Set<BlockPos> seen = new HashSet<>(spared);
        while (!todo.isEmpty()) {
            BlockPos p = todo.poll();
            BlockState s = level.getBlockState(p);
            if (!s.is(BlockTags.LEAVES) || s.hasProperty(LeavesBlock.PERSISTENT) && s.getValue(LeavesBlock.PERSISTENT) || logOf(p) != null) continue;
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (Direction d : Direction.values()) if (seen.add(p.relative(d))) todo.add(p.relative(d));
        }
    }

    private void clearTower(Tower t, int top) {
        int r = (int) Math.ceil(t.kind().size) + 5;
        for (int x = t.cx() - r; x <= t.cx() + r; x++)
            for (int z = t.cz() - r; z <= t.cz() + r; z++) if (t.in(x, z, 5)) clear(x, z, top + 34); // over the tall cones
    }

    /** The heights of the string courses for a walk at y {@code walk}: fourteen and twenty-eight below it. */
    private static int[] bands(int walk) {
        return new int[] {walk - 14, walk - 28};
    }

    /** The curtain's string courses carried round the tower: a drip ledge one out, where it clears the battered foot. */
    private void towerBands(Tower t, int walk) {
        BlockState copingStairs = CapitalBlocks.COPING_STAIRS.get().defaultBlockState();
        int r = (int) Math.ceil(t.kind().size) + 1;
        for (int x = t.cx() - r; x <= t.cx() + r; x++)
            for (int z = t.cz() - r; z <= t.cz() + r; z++) {
                if (ring(t, x, z) != 1) continue;
                Direction face = ledge(x, z, t.cx() - x, t.cz() - z, (xx, zz) -> ring(t, xx, zz));
                for (int y : bands(walk)) if (y > ground(x, z) + 5) w.set(x, y, z, CapitalWall.stairs(copingStairs, face, true));
            }
    }

    /** Which ring round tower t (x, z) is in: 0 the tower, 1 the first ring out, ... 5 beyond its foot. */
    private static int ring(Tower t, int x, int z) {
        for (int i = 0; i <= 4; i++) if (t.in(x, z, i)) return i;
        return 5;
    }

    /**
     * The y of tower t's battered foot's stair at (x, z) (MIN_VALUE off it): a course down from the tower for every ring
     * out, all from the ground at the tower's face on that side, so a slope never lays two courses on one level.
     */
    private int footLevel(Tower t, int x, int z) {
        int ring = ring(t, x, z);
        if (ring < 1 || ring > 4) return Integer.MIN_VALUE;
        double dx = x - t.cx(), dz = z - t.cz(), l = Math.hypot(dx, dz), r = t.kind().size + 0.5;
        return ground(t.cx() + (int) Math.round(dx / l * r), t.cz() + (int) Math.round(dz / l * r)) + 4 - ring;
    }

    /**
     * Which way a ledge stair at (x, z) faces, (ix, iz) the way in to the wall: along the main axis where the next block
     * in that way ranks further in, else along the other. On a slanted line the corner stairs so turn, and the join pass
     * makes each pair one stepped edge instead of one stair standing in front of another.
     */
    private static Direction ledge(int x, int z, double ix, double iz, java.util.function.IntBinaryOperator rank) {
        Direction main = cardinal(ix, iz);
        Direction other = Math.abs(ix) > Math.abs(iz) ? (iz > 0 ? Direction.SOUTH : Direction.NORTH) : (ix > 0 ? Direction.EAST : Direction.WEST);
        return rank.applyAsInt(x + main.getStepX(), z + main.getStepZ()) < rank.applyAsInt(x, z) ? main : other;
    }

    /** A battered foot round the tower like the curtain's: three courses stepping out and down to the ground. */
    private void foot(Tower t) {
        BlockState copingStairs = CapitalBlocks.COPING_STAIRS.get().defaultBlockState();
        int r = (int) Math.ceil(t.kind().size) + 4;
        for (int x = t.cx() - r; x <= t.cx() + r; x++)
            for (int z = t.cz() - r; z <= t.cz() + r; z++) {
                int top = footLevel(t, x, z), g = ground(x, z);
                if (top < g) continue; // off the foot, or under rising ground
                for (int y = g - 3; y < top; y++) w.set(x, y, z, CapitalWall.ashlar());
                w.set(x, top, z, CapitalWall.stairs(copingStairs, ledge(x, z, t.cx() - x, t.cz() - z, (xx, zz) -> ring(t, xx, zz)), false));
            }
    }

    private static Direction cardinal(double x, double z) {
        return Math.abs(x) > Math.abs(z) ? (x > 0 ? Direction.EAST : Direction.WEST) : (z > 0 ? Direction.SOUTH : Direction.NORTH);
    }

    /**
     * The curtain from tower a to tower b, its walk at y {@code walk}, the ground along it about {@code base}; with
     * {@code clearOnly} it only clears the way. The lower wall is laid grimy and its foot mossy, each bay between
     * buttresses to its own height (the change of height hidden in the buttress's corner).
     */
    private void curtain(Tower a, Tower b, int walk, int base, boolean clearOnly) {
        Set<Integer> fires = new HashSet<>(), sconces = new HashSet<>();
        double l = Math.hypot(b.cx() - a.cx(), b.cz() - a.cz()), ux = (b.cx() - a.cx()) / l, uz = (b.cz() - a.cz()) / l;
        double nx = uz, nz = -ux;
        if (nx * (a.cx() + b.cx()) + nz * (a.cz() + b.cz()) < 0) {
            nx = -nx;
            nz = -nz;
        }
        double k = Math.abs(nx) + Math.abs(nz);
        Direction outward = cardinal(nx, nz), inward = outward.getOpposite();
        BlockState coping = CapitalBlocks.COPING.get().defaultBlockState(), copingStairs = CapitalBlocks.COPING_STAIRS.get().defaultBlockState();
        BlockState corbel = CapitalBlocks.CORBEL.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, outward);
        BlockState loop = CapitalBlocks.ARROW_LOOP.get().defaultBlockState();
        int m = BODY + 10;
        int x0 = Math.min(a.cx(), b.cx()) - m, x1 = Math.max(a.cx(), b.cx()) + m, z0 = Math.min(a.cz(), b.cz()) - m, z1 = Math.max(a.cz(), b.cz()) + m;
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                double dx = x - a.cx(), dz = z - a.cz(), t = dx * ux + dz * uz;
                if (t < 0 || t > l) continue;
                int layer = layerAt(x, z, a, nx, nz, k);
                if (layer < (clearOnly ? -4 : 0) || layer > (clearOnly ? BODY + 7 : BODY + 6)) continue;
                if (clearOnly) {
                    clear(x, z, walk + 6);
                    continue;
                }
                if (inTower(x, z)) continue;
                int g = ground(x, z);
                int along = (int) Math.floor(t * k);
                // buttresses three wide every 24 along, kept clear of the towers; arrow loops midway between them
                double clearA = a.kind().size + 5, clearB = b.kind().size + 5;
                int bay = Math.floorMod(along, 24);
                boolean free = t > clearA && t < l - clearB;
                boolean buttress = free && bay < 3, loopHere = free && bay == 13;
                int j = free && layer >= BODY - 1 ? Math.floorDiv(along, 24) : -1;
                long hash = (j * 0x9E3779B97F4A7C15L + a.cx() * 31L + a.cz()) * 0xBF58476D1CE4E5B9L;
                w.moss = mossLine(base + 2 + (int) ((hash >>> 40) % 6));
                w.grime = mossLine(w.moss + 6 + (int) ((hash >>> 50) % 6));
                if (layer < BODY) {
                    for (int y = g - 3; y <= walk; y++) w.set(x, y, z, CapitalWall.ashlar());
                    if (layer == 0) w.set(x, walk + 1, z, coping);
                    if (layer == BODY - 2 && free && Math.floorMod(along, 12) == 6 && fires.add(Math.floorDiv(along, 12)))
                        w.set(x, walk + 1, z, CapitalBlocks.BRAZIER.get().defaultBlockState()); // a fire by the parapet every half bay
                    if (layer == BODY - 1 && loopHere)
                        for (int y0 : new int[] {walk - 8, walk - 22})
                            if (y0 > g + 6) for (int y = y0; y < y0 + 3; y++) w.set(x, y, z, loop.setValue(ArrowLoopBlock.FACING, outward));
                    continue;
                }
                if (layer >= BODY + 4) { // a trodden strip of gravel and bare earth along the foot
                    BlockState top = level.getBlockState(centre.offset(x, g - 1, z));
                    if (top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.DIRT) || top.is(Blocks.PODZOL)) {
                        long h = (x * 341873128712L ^ z * 132897987541L) & 15;
                        if (layer == BODY + 4 || h < 7) w.set(x, g - 1, z, (h & 1) == 0 ? Blocks.GRAVEL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState());
                    }
                    continue;
                }
                if (buttress && layer <= BODY + 1) {
                    // a buttress: one out up to the corbels, two out to half height, each set-off weathered with a stair
                    int up = layer == BODY ? walk - 1 : g + (walk - g) / 2;
                    for (int y = g - 3; y < up; y++) w.set(x, y, z, CapitalWall.ashlar());
                    w.set(x, up, z, layer == BODY ? CapitalWall.ashlar() : CapitalWall.stairs(copingStairs, inward, false));
                    // a fire basket on the buttress's face above the set-off, hung only where the wall behind is the buttress
                    int sy = walk - 9;
                    if (layer == BODY + 1 && bay == 1 && sy > up + 2 && layerAt(x + inward.getStepX(), z + inward.getStepZ(), a, nx, nz, k) == BODY
                            && sconces.add(Math.floorDiv(along, 24)))
                        w.set(x, sy, z, CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.SconceBlock.FACING, outward));
                    if (layer == BODY + 1) continue;
                } else {
                    // the battered foot: three courses at the parapet's line, stepping down to one stair on the ground, all
                    // from the ground at the parapet's line behind (on a slope no two courses lie level); where a tower's foot
                    // stands as high it is left, so the two feet meet as one
                    int d = layer - BODY, top = ground((int) Math.round(x - nx * k * d), (int) Math.round(z - nz * k * d)) + 3 - d;
                    double fnx = nx, fnz = nz;
                    Direction face = ledge(x, z, -nx, -nz, (xx, zz) -> inTower(xx, zz) ? Integer.MIN_VALUE : layerAt(xx, zz, a, fnx, fnz, k));
                    if (top >= g && Math.max(footLevel(a, x, z), footLevel(b, x, z)) < top) {
                        for (int y = g - 3; y < top; y++) w.set(x, y, z, CapitalWall.ashlar());
                        w.set(x, top, z, CapitalWall.stairs(copingStairs, face, false));
                    }
                    if (layer == BODY && ring(a, x, z) > 1 && ring(b, x, z) > 1) // string courses, the towers' own round them
                        for (int y : bands(walk)) if (y > g + 5) w.set(x, y, z, CapitalWall.stairs(copingStairs, face, true));
                }
                if (layer == BODY) {
                    w.set(x, walk, z, corbel);
                    boolean embrasure = Math.floorMod(along, 3) == 2;
                    w.set(x, walk + 1, z, embrasure ? coping : CapitalWall.ashlar());
                    if (!embrasure) {
                        w.set(x, walk + 2, z, CapitalWall.merlon(outward));
                        w.set(x, walk + 3, z, CapitalWall.merlon(outward));
                    }
                }
            }
    }

    /** Which layer of the curtain from a (0 the inner face, BODY the parapet line) column x, z is in. */
    private static int layerAt(int x, int z, Tower a, double nx, double nz, double k) {
        return (int) Math.floor(((x - a.cx()) * nx + (z - a.cz()) * nz) / k + BODY / 2.0);
    }

    /**
     * A signal fire on the round tower's roof, standing clear above the merlons so it is seen far off: a brazier on a
     * plinth of ashlar three by three, capped with coping, stepped down on each side with a stair.
     */
    private void beacon(Tower t, int top) {
        BlockState coping = CapitalBlocks.COPING.get().defaultBlockState(), steps = CapitalBlocks.COPING_STAIRS.get().defaultBlockState();
        for (int x = -1; x <= 1; x++)
            for (int z = -1; z <= 1; z++) {
                for (int y = top + 1; y <= top + 2; y++) w.set(t.cx() + x, y, t.cz() + z, CapitalWall.ashlar());
                w.set(t.cx() + x, top + 3, t.cz() + z, coping);
            }
        for (Direction d : Direction.Plane.HORIZONTAL)
            for (int s = -1; s <= 1; s++) {
                Direction side = d.getClockWise();
                w.set(t.cx() + d.getStepX() * 2 + side.getStepX() * s, top + 1, t.cz() + d.getStepZ() * 2 + side.getStepZ() * s,
                        CapitalWall.stairs(steps, d.getOpposite(), false));
            }
        // a great fire: one brazier raised in the middle, four round it on the plinth's corners
        for (int x = -1; x <= 1; x += 2)
            for (int z = -1; z <= 1; z += 2) w.set(t.cx() + x, top + 4, t.cz() + z, CapitalBlocks.BRAZIER.get().defaultBlockState());
        w.set(t.cx(), top + 4, t.cz(), coping);
        w.set(t.cx(), top + 5, t.cz(), CapitalBlocks.BRAZIER.get().defaultBlockState());
    }

    private GateHouse gateFrame(Tower a, Tower b) {
        int[] g = gateMid(a, b);
        return new GateHouse(g[0], g[1], Direction.from2DDataValue(g[2]));
    }

    /**
     * A gatehouse astride a curtain, square to the compass (the curtain, lying near that way, ends inside it), after the
     * old town gates: two tall square towers flank the way in and stand three out past the gate front between them. The
     * towers' faces are sunk in tall pointed panels holding their windows, a string course runs round them at the walk,
     * and their tops stand out on corbels under battlements, a steep slate pyramid raised over each on posts with a
     * pennant at the point. Between them the lower gate front carries its parapet on corbels with a slate gable behind;
     * the way in is a deep pointed porch, the arch inside it framed in dressed stone with the portcullis just behind.
     * Behind, the gatehouse runs on through the wall to a second arch on the town side. The wall walk passes through it in
     * a corridor with doors into the towers' guard rooms and a passage forward to the windlass room over the arch. In
     * local terms u runs along the wall and v out to the field, both from the passage's middle at the wall's line.
     */
    private final class GateHouse {
        static final int ROAD = 120, END = ROAD - 8, ROAD_CLEAR = 10, HALF = 5, HIGH = 15, CORE_U = 20, CORE_V = 7, MID_U = 7, FRONT = 16,
                GRILLE_V = 13, TOWER_IN = 8, TOWER_FRONT = 19, TOWER_C = 14, TOWER_R = 6, RISE = 22;
        final int mx, mz;
        final Direction out, along;
        /** The ground ease() laid between the gate's floor and the land, by column (u, v). */
        final Map<Long, Integer> eased = new HashMap<>();

        GateHouse(int mx, int mz, Direction out) {
            this.mx = mx;
            this.mz = mz;
            this.out = out;
            this.along = out.getClockWise();
        }

        int x(int u, int v) {
            return mx + along.getStepX() * u + out.getStepX() * v;
        }

        int z(int u, int v) {
            return mz + along.getStepZ() * u + out.getStepZ() * v;
        }

        void set(int u, int y, int v, BlockState s) {
            w.set(x(u, v), y, z(u, v), s);
        }

        int ground(int u, int v) {
            return CapitalRing.this.ground(x(u, v), z(u, v));
        }

        /** The world direction of a local step. */
        Direction dir(int du, int dv) {
            return du > 0 ? along : du < 0 ? along.getOpposite() : dv > 0 ? out : out.getOpposite();
        }

        boolean tower(int u, int v) {
            int a = Math.abs(u);
            return a >= TOWER_IN && a <= CORE_U && v >= CORE_V && v <= TOWER_FRONT;
        }

        /** The masonry up to the low roof: through the wall, over the gate, and the towers' feet. */
        boolean low(int u, int v) {
            return Math.abs(u) <= CORE_U && Math.abs(v) <= CORE_V || tower(u, v) || Math.abs(u) <= MID_U && v >= CORE_V && v <= FRONT;
        }

        /** The first y over the passage at column u: a pointed head rising five over its springing. */
        int head(int g0, int u) {
            return Math.abs(u) > HALF ? g0 + HIGH : g0 + HIGH + (int) Math.round(5.0 * Math.max(0, 1 - Math.abs(u) / (HALF + 0.5)));
        }

        /** The same for the porch in front of the arch, wider and higher. */
        int porch(int g0, int u) {
            return Math.abs(u) > MID_U ? g0 + HIGH + 3 : g0 + HIGH + 3 + (int) Math.round(5.0 * Math.max(0, 1 - Math.abs(u) / (MID_U + 0.5)));
        }

        /** The chunks the gatehouse, its road out and its bridge work in. */
        List<ChunkPos> chunks() {
            int x0 = Math.min(x(-32, -ROAD), x(32, ROAD)), x1 = Math.max(x(-32, -ROAD), x(32, ROAD));
            int z0 = Math.min(z(-32, -ROAD), z(32, ROAD)), z1 = Math.max(z(-32, -ROAD), z(32, ROAD));
            return CapitalRing.this.chunks(x0, z0, x1, z1);
        }

        void clear(int walk) {
            // what the world built here before the gate (a road's bridge, its steps) goes first, so nothing stands half torn
            for (int u = -32; u <= 32; u++)
                for (int v = -ROAD; v <= ROAD; v++) if (Math.abs(v) <= 32 || Math.abs(u) <= ROAD_CLEAR + 8) unbuild(x(u, v), z(u, v));
            for (int u = -32; u <= 32; u++)
                for (int v = -26; v <= 32; v++) CapitalRing.this.clear(x(u, v), z(u, v), walk + 58);
            // the road's way cleared of trees well out on both sides, so the gate is seen from it
            for (int u = -ROAD_CLEAR; u <= ROAD_CLEAR; u++) {
                for (int v = 33; v <= ROAD; v++) CapitalRing.this.clear(x(u, v), z(u, v), ground(u, v) + 30);
                for (int v = 27; v <= ROAD; v++) CapitalRing.this.clear(x(u, -v), z(u, -v), ground(u, -v) + 30);
            }
        }

        /** A square course of a pyramid roof at y, half-size rk round world cx, cz: stairs facing in round its edge (if given). */
        void course(int cx, int cz, int rk, int y, BlockState slate, BlockState edge) {
            for (int x = cx - rk; x <= cx + rk; x++)
                for (int z = cz - rk; z <= cz + rk; z++) {
                    boolean e = edge != null && rk > 0 && Math.max(Math.abs(x - cx), Math.abs(z - cz)) == rk;
                    w.set(x, y, z, e ? CapitalWall.stairs(edge, CapitalWall.out(x, z, cx, cz).getOpposite(), false) : slate);
                }
        }

        /**
         * The gate's floor at (u, v): worn paving of mixed stone, dressed slabs and stone bricks with cracked ones among
         * them, andesite and cobbles patched in, moss only out in the weather beyond the porch.
         */
        BlockState paving(int u, int v) {
            long h = (x(u, v) * 668265263L ^ z(u, v) * 374761393L ^ 0x2545F491L) * 0x9E3779B97F4A7C15L >>> 40;
            double r = (h & 0xFFFF) / 65536.0;
            boolean weather = v > FRONT || v < -CORE_V;
            if (weather && r < 0.12) return (r < 0.06 ? Blocks.MOSSY_STONE_BRICKS : Blocks.MOSSY_COBBLESTONE).defaultBlockState();
            return (r < 0.30 ? Blocks.STONE_BRICKS : r < 0.42 ? Blocks.CRACKED_STONE_BRICKS : r < 0.58 ? CapitalBlocks.COPING.get()
                    : r < 0.72 ? Blocks.POLISHED_ANDESITE : r < 0.82 ? Blocks.ANDESITE : r < 0.92 ? Blocks.COBBLESTONE : Blocks.STONE).defaultBlockState();
        }

        /** How far either side of the middle the forecourt reaches at v: the gap between the towers, then flaring out. */
        int courtHalf(int v) {
            return v <= TOWER_FRONT ? TOWER_IN - 1 : TOWER_IN - 1 + (v - TOWER_FRONT);
        }

        /**
         * The forecourt before the gate, from the porch to where the road begins: level with the passage and paved like it,
         * cut into rising ground behind a dressed retaining wall (coped flush with the land above it) or banked over a dip,
         * so no bare earth stands in the way in.
         */
        void forecourt(int g0) {
            int last = TOWER_FRONT + 6;
            BlockState air = Blocks.AIR.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState();
            for (int v = FRONT + 1; v <= last + 1; v++) {
                int reach = courtHalf(Math.min(v, last)) + 1;
                for (int u = -reach; u <= reach; u++) {
                    if (low(u, v) || tower(u, v) || v > TOWER_FRONT && wet(u, v)) continue;
                    int g = ground(u, v);
                    boolean wall = Math.abs(u) == reach || v == last + 1;
                    if (wall) {
                        if (v == last + 1 && Math.abs(u) <= HALF) continue; // the road goes on out
                        for (int y = g0; y < g; y++) {
                            long hh = (x(u, v) * 31L + y * 17L + z(u, v) * 13L) & 7;
                            set(u, y, v, y == g - 1 ? CapitalBlocks.COPING.get().defaultBlockState()
                                    : (hh == 0 ? CapitalBlocks.ASHLAR_MOSSY : hh < 3 ? CapitalBlocks.ASHLAR_WEATHERED : CapitalBlocks.ASHLAR).get().defaultBlockState());
                        }
                        continue;
                    }
                    for (int y = g0; y <= Math.max(g + 2, g0 + 4); y++) set(u, y, v, air);
                    for (int y = g - 1; y < g0 - 1; y++) set(u, y, v, dirt);
                    set(u, g0 - 1, v, paving(u, v));
                }
            }
        }

        /** Whether water stands over the ground at (u, v). */
        boolean wet(int u, int v) {
            return level.getBlockState(centre.offset(x(u, v), ground(u, v), z(u, v))).getFluidState().is(FluidTags.WATER);
        }

        /**
         * The road out to the field: from the gate it wanders off in easy bends, paved first in a ragged mix of cobbles,
         * andesite and the odd dressed stone, worn to gravel and moss at its edges, the paving giving out into a trodden
         * way that fades into the grass. Where it crosses water it runs straight over a humped stone arch.
         */
        void road(int g0) {
            int v0 = TOWER_FRONT + 4, paved = 58, end = END;
            double ph = Math.floorMod(mx * 31 + mz * 17, 628) / 100.0;
            double[] c = new double[ROAD + 1];
            for (int v = v0; v <= ROAD; v++) {
                double ramp = Math.min(1, (v - v0) / 22.0);
                c[v] = ramp * (2.4 * Math.sin(v * 0.065 + ph) + 1.1 * Math.sin(v * 0.17 + 2 * ph));
            }
            // a crossing: the road straightens over it, easing back into its bends either side
            int s0 = -1;
            List<int[]> spans = new ArrayList<>();
            for (int v = TOWER_FRONT + 1; v <= ROAD; v++) {
                boolean w = wet((int) Math.round(c[v]), v);
                if (w && s0 < 0) s0 = v;
                if (!w && s0 >= 0) {
                    spans.add(new int[] {s0, v - 1});
                    s0 = -1;
                }
            }
            for (int[] sp : spans) {
                int a = Math.max(TOWER_FRONT + 1, sp[0] - 4), b = Math.min(ROAD, sp[1] + 4);
                double k = c[(sp[0] + sp[1]) / 2];
                for (int v = Math.max(TOWER_FRONT + 1, a - 8); v <= Math.min(ROAD, b + 8); v++) {
                    double t = v < a ? (a - v) / 8.0 : v > b ? (v - b) / 8.0 : 0;
                    c[v] = k + (c[v] - k) * t;
                }
            }
            ease(g0, TOWER_FRONT + 7, 1, c, paved - TOWER_FRONT - 7);
            for (int v = v0; v <= ROAD; v++) {
                double fade = v <= paved ? 0 : (v - paved) / (double) (end - paved); // 0 paved, 1 gone
                int hw = v < v0 + 10 ? 5 - (v - v0) / 5 : 3;
                for (int du = -hw - 1; du <= hw + 1; du++) {
                    int u = (int) Math.round(c[v]) + du;
                    long h = (x(u, v) * 341873128712L ^ z(u, v) * 132897987541L ^ 0x5DEECE66DL) * 0x9E3779B97F4A7C15L >>> 40;
                    double r = (h & 0xFFFF) / 65536.0, r2 = (h >>> 16 & 0xFF) / 256.0;
                    int edge = Math.abs(du) - hw; // 1 just outside, 0 the edge row
                    if (edge == 1 && r > 0.18 || edge == 0 && r > 0.65) continue;
                    if (fade >= 1 || fade > 0 && r2 < fade * (1 - Math.abs(du) * 0.05) * 1.1) continue;
                    if (wet(u, v)) continue;
                    int g = eased.getOrDefault(key(u, v), ground(u, v));
                    BlockState under = level.getBlockState(centre.offset(x(u, v), g - 1, z(u, v)));
                    if (!(under.is(Blocks.GRASS_BLOCK) || under.is(Blocks.DIRT) || under.is(Blocks.PODZOL) || under.is(Blocks.COARSE_DIRT)
                            || under.is(Blocks.GRAVEL) || under.is(Blocks.SAND) || under.is(Blocks.MOSS_BLOCK) || under.is(Blocks.ROOTED_DIRT)))
                        continue;
                    boolean rim = edge >= 0;
                    BlockState pave;
                    if (v > paved || rim && r2 < 0.5) // the worn edge and the trodden way beyond the paving
                        pave = r2 < 0.35 ? Blocks.GRAVEL.defaultBlockState() : r2 < 0.6 ? Blocks.COARSE_DIRT.defaultBlockState()
                                : EarthBlocks.TRODDEN_EARTH.get().defaultBlockState();
                    else pave = r2 < 0.38 ? Blocks.COBBLESTONE.defaultBlockState() : r2 < 0.6 ? Blocks.ANDESITE.defaultBlockState()
                            : r2 < 0.72 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : r2 < 0.84 ? Blocks.STONE_BRICKS.defaultBlockState()
                            : r2 < 0.92 ? Blocks.GRAVEL.defaultBlockState() : Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
                    set(u, g - 1, v, pave);
                    BlockState above = level.getBlockState(centre.offset(x(u, v), g, z(u, v)));
                    if (!above.isAir() && above.canBeReplaced() && above.getFluidState().isEmpty()) set(u, g, v, Blocks.AIR.defaultBlockState());
                }
            }
            for (int[] sp : spans) bridge(Math.max(TOWER_FRONT + 1, sp[0] - 4), Math.min(ROAD, sp[1] + 4), (int) Math.round(c[(sp[0] + sp[1]) / 2]));
        }

        static long key(int u, int v) {
            return ((long) u << 32) ^ (v & 0xffffffffL);
        }

        /**
         * Eases the land from the gate's floor g0 at row v0 onto the natural ground, going the way step (1 out, -1 in)
         * along the line c (null: straight): cut into a rise or banked over a dip, at most a block in three along and its
         * sides falling off a block in two, so no step stands between the gate's floor and the land. At most rows long.
         */
        void ease(int g0, int v0, int step, double[] c, int rows) {
            int d = Math.abs(ground(0, v0) - g0);
            rows = Math.min(rows, 3 * d);
            BlockState air = Blocks.AIR.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState(), grass = Blocks.GRASS_BLOCK.defaultBlockState();
            for (int k = 0; k < rows; k++) {
                int v = v0 + step * k, mid = c == null ? 0 : (int) Math.round(c[v]);
                double t = (k + 1) / (rows + 1.0);
                t = t * t * (3 - 2 * t);
                for (int du = -8 - 2 * d; du <= 8 + 2 * d; du++) {
                    int u = mid + du;
                    // the forecourt's end wall keeps its row beside the way through it
                    if (low(u, v) || tower(u, v) || k == 0 && step > 0 && Math.abs(u) > HALF || wet(u, v)) continue;
                    int nat = ground(u, v), deck = (int) Math.round(g0 + (nat - g0) * t), side = Math.max(0, Math.abs(du) - 6) / 2;
                    int want = deck > nat ? Math.max(nat, deck - side) : Math.min(nat, deck + side);
                    if (want == nat) continue;
                    CapitalRing.this.clear(x(u, v), z(u, v), nat + 30);
                    for (int y = want; y < nat; y++) set(u, y, v, air);
                    for (int y = nat - 1; y < want - 1; y++) set(u, y, v, dirt);
                    set(u, want - 1, v, grass);
                    eased.put(key(u, v), want);
                }
            }
        }

        /** A stone arch bridge carrying the road at column u from v a to b (the water between), straight along out. */
        void bridge(int a, int b, int u) {
            int n = b - a + 1;
            if (n < 7) return;
            boolean pos = out.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            int sv = pos ? a : b;
            int x0 = centre.getX() + x(u, sv), z0 = centre.getZ() + z(u, sv);
            int[] smp = StoneBridge.sample(level, out.getAxis(), x0, z0, n);
            try {
                StoneBridge.Plan plan = StoneBridge.plan(StoneBridge.Type.STREAM, out.getAxis(), x0, z0, java.util.Arrays.copyOf(smp, n), smp[n],
                        StoneBridge.Palette.STONE);
                StoneBridge.build(level, plan, plan.bounds());
                com.mojang.logging.LogUtils.getLogger().info("capital gate bridge v {}..{} at u {}: floor {} water {}", a, b, u, java.util.Arrays.toString(java.util.Arrays.copyOf(smp, n)), smp[n]);
            } catch (IllegalArgumentException e) { // banks too uneven for a bridge this short: the road fords it
                com.mojang.logging.LogUtils.getLogger().info("capital gate bridge v {}..{} failed: {}", a, b, e.getMessage());
            }
        }

        Gate build(int walk) {
            BlockState air = Blocks.AIR.defaultBlockState(), coping = CapitalBlocks.COPING.get().defaultBlockState();
            BlockState slab = CapitalBlocks.COPING_SLAB.get().defaultBlockState(), copingStairs = CapitalBlocks.COPING_STAIRS.get().defaultBlockState();
            BlockState slate = CapitalBlocks.SLATE.get().defaultBlockState(), slateStairs = CapitalBlocks.SLATE_STAIRS.get().defaultBlockState();
            BlockState corbel = CapitalBlocks.CORBEL.get().defaultBlockState();
            BlockState lit = CapitalBlocks.WINDOW_LIT.get().defaultBlockState(), window = CapitalBlocks.WINDOW.get().defaultBlockState();
            BlockState loop = CapitalBlocks.ARROW_LOOP.get().defaultBlockState();
            int g0 = ground(0, 0), top = walk + 5, tTop = walk + RISE, ridge = (CORE_V + 1 + FRONT + 2) / 2;
            w.moss = mossLine(g0 + 3);
            w.grime = mossLine(w.moss + 8);
            // the masonry: the low block through the wall and over the gate, the towers on up
            for (int u = -CORE_U; u <= CORE_U; u++)
                for (int v = -CORE_V; v <= TOWER_FRONT; v++)
                    if (low(u, v)) for (int y = Math.min(ground(u, v), g0) - 3; y <= (tower(u, v) ? tTop : top); y++) set(u, y, v, CapitalWall.ashlar());
            // battlements round the low roof: one out on corbels along the gate front, on the edge elsewhere
            for (int u = -CORE_U; u <= CORE_U; u++)
                for (int v = -CORE_V; v <= FRONT; v++) {
                    if (!low(u, v) || tower(u, v) || v == FRONT || low(u + 1, v) && low(u - 1, v) && low(u, v + 1) && low(u, v - 1)) continue;
                    Direction face = !low(u, v + 1) ? out : !low(u, v - 1) ? out.getOpposite() : !low(u + 1, v) ? along : along.getOpposite();
                    boolean embrasure = Math.floorMod(u + v, 3) == 2;
                    set(u, top + 1, v, embrasure ? coping : CapitalWall.ashlar());
                    if (!embrasure) {
                        set(u, top + 2, v, CapitalWall.merlon(face));
                        set(u, top + 3, v, CapitalWall.merlon(face));
                    }
                }
            // over the gate front: stone brackets with the drop holes between them, carrying a timber gallery
            BlockState log = Blocks.DARK_OAK_LOG.defaultBlockState(), planks = Blocks.DARK_OAK_PLANKS.defaultBlockState();
            BlockState fence = Blocks.DARK_OAK_FENCE.defaultBlockState();
            for (int u = -MID_U; u <= MID_U; u++) {
                int pv = FRONT + 1;
                set(u, walk, pv, CapitalWall.stairs(copingStairs, out.getOpposite(), true)); // the string course, on with the towers'
                if (Math.floorMod(u, 2) == 1) set(u, top - 2, pv, corbel.setValue(CapitalBlocks.Facing.FACING, out));
                set(u, top - 1, pv, CapitalWall.stairs(copingStairs, out.getOpposite(), true));
                set(u, top, pv, CapitalWall.ashlar());
                boolean post = Math.abs(u) == MID_U || Math.abs(u) == 4 || u == 0;
                set(u, top + 1, pv, post ? log : planks);
                set(u, top + 2, pv, post ? log : fence);
                set(u, top + 3, pv, post ? log : air);
                set(u, top + 4, pv, planks);
            }
            // a slate roof over the gate front and its gallery between the towers, the ridge along the wall, eaves one out
            for (int u = -MID_U; u <= MID_U; u++)
                for (int v = CORE_V + 1; v <= FRONT + 2; v++) {
                    int d = Math.abs(v - ridge), h = top + 5 + (ridge - CORE_V - 1) - d;
                    for (int y = v > FRONT ? top + 5 : top + 1; y < h; y++) set(u, y, v, y < top + 5 ? CapitalWall.ashlar() : slate);
                    set(u, h, v, d == 0 ? slate : CapitalWall.stairs(slateStairs, v < ridge ? out : out.getOpposite(), false));
                }
            // the towers
            int cv = (CORE_V + TOWER_FRONT) / 2;
            for (int su = -1; su <= 1; su += 2) {
                int cu = su * TOWER_C;
                // the ring one out: plinth and string course where it stands free, and the crown on corbels all round
                for (int du = -TOWER_R - 1; du <= TOWER_R + 1; du++)
                    for (int dv = -TOWER_R - 1; dv <= TOWER_R + 1; dv++) {
                        if (Math.max(Math.abs(du), Math.abs(dv)) != TOWER_R + 1) continue;
                        int u = cu + du, v = cv + dv;
                        boolean corner = Math.abs(du) == Math.abs(dv);
                        Direction face = Math.abs(du) > Math.abs(dv) ? dir(du, 0) : dir(0, dv);
                        set(u, tTop - 1, v, corner ? CapitalWall.ashlar() : corbel.setValue(CapitalBlocks.Facing.FACING, face));
                        set(u, tTop, v, CapitalWall.ashlar());
                        boolean embrasure = !corner && Math.floorMod(du + dv, 3) == 0;
                        set(u, tTop + 1, v, embrasure ? coping : CapitalWall.ashlar());
                        if (!embrasure) {
                            set(u, tTop + 2, v, CapitalWall.merlon(face));
                            set(u, tTop + 3, v, CapitalWall.merlon(face));
                        }
                        if (low(u, v) || v < CORE_V) continue;
                        set(u, walk, v, CapitalWall.stairs(copingStairs, face.getOpposite(), true));
                        int g = ground(u, v);
                        for (int y = g - 3; y <= g + 1; y++) set(u, y, v, CapitalWall.ashlar());
                        set(u, g + 2, v, slab);
                    }
                // tall pointed panels sunk one into each face, a sill of dressed stone under each, windows in the middle
                int[][] faces = {{0, 1}, {su, 0}, {-su, 0}, {0, -1}};
                for (int fi = 0; fi < faces.length; fi++) {
                    int f0 = faces[fi][0], f1 = faces[fi][1], fu = cu + f0 * TOWER_R, fv = cv + f1 * TOWER_R, tu = Math.abs(f1), tv = Math.abs(f0);
                    Direction facing = dir(f0, f1);
                    int y0 = Math.max(g0, ground(fu + f0, fv + f1)) + 3;
                    List<int[]> tiers = new ArrayList<>();
                    if (fi < 2) { // the field faces from the ground; the others show only above the low roof
                        tiers.add(new int[] {y0, g0 + HIGH + 4});
                        tiers.add(new int[] {g0 + HIGH + 8, walk - 3});
                    }
                    tiers.add(new int[] {walk + 9, tTop - 4});
                    for (int ti = 0; ti < tiers.size(); ti++) {
                        int a = tiers.get(ti)[0], b = tiers.get(ti)[1];
                        if (b - a < 6) continue;
                        for (int c = -3; c <= 3; c++) {
                            set(fu + tu * c, a - 1, fv + tv * c, coping);
                            for (int y = a; y <= b - Math.max(0, Math.abs(c) - 1); y++) set(fu + tu * c, y, fv + tv * c, air);
                        }
                        if (fi == 0 && ti == tiers.size() - 1) continue; // behind the banner
                        long h = (x(fu, fv) * 73856093L ^ z(fu, fv) * 19349663L ^ a * 83492791L) & 0xFFFF;
                        BlockState glass = (fi < 2 && ti == 0 ? loop : h % 3 != 0 ? lit : window).setValue(ArrowLoopBlock.FACING, facing);
                        int wy = ti == 0 && fi < 2 ? a + 4 : (a + b) / 2 - 1;
                        for (int y = wy; y < wy + (glass.is(loop.getBlock()) ? 3 : 2); y++) set(fu - f0, y, fv - f1, glass);
                    }
                }
                // a great banner of the emblem down the field face, from under the crown's corbels
                set(cu, tTop - 2, cv + TOWER_R + 1, CapitalBlocks.BANNER.get().defaultBlockState().setValue(CapitalBlocks.BannerBlock.FACING, out)
                        .setValue(CapitalBlocks.BannerBlock.LARGE, true));
                // a steep slate pyramid raised on four posts over the battlements, the pennant on its point
                for (int du = -TOWER_R; du <= TOWER_R; du++)
                    for (int dv = -TOWER_R; dv <= TOWER_R; dv++) {
                        if (Math.max(Math.abs(du), Math.abs(dv)) != TOWER_R) continue;
                        set(cu + du, tTop + 4, cv + dv, planks); // a beam under the eaves, on posts at the corners and mid-sides
                        if (Math.abs(du) % TOWER_R == 0 && Math.abs(dv) % TOWER_R == 0)
                            for (int y = tTop + 1; y <= tTop + 3; y++) set(cu + du, y, cv + dv, log);
                    }
                int wx = x(cu, cv), wz = z(cu, cv), y = tTop + 5;
                for (int rk = TOWER_R + 2; rk >= 0; rk--) {
                    course(wx, wz, rk, y++, slate, slateStairs);
                    if (rk > 0) course(wx, wz, rk - 1, y++, slate, null);
                }
                w.flag(wx, y, wz);
                // a guard room at the walk, its door off the walk's corridor
                for (int u = 10; u <= 18; u++)
                    for (int v = cv - 4; v <= cv + 4; v++) for (int yy = walk + 1; yy <= walk + 5; yy++) set(su * u, yy, v, air);
                for (int u = TOWER_C - 1; u <= TOWER_C + 1; u++)
                    for (int v = 2; v <= cv - 5; v++) for (int yy = walk + 1; yy <= walk + 3; yy++) set(su * u, yy, v, air);
                // a fire basket on each tower's inner face either side of the porch
                set(su * (TOWER_IN - 1), g0 + HIGH - 4, (FRONT + TOWER_FRONT + 1) / 2,
                        CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.SconceBlock.FACING, dir(-su, 0)));
            }
            // the passage and the road through it, out past the towers on both sides
            for (int u = -HALF; u <= HALF; u++)
                for (int v = -26; v <= ROAD; v++) {
                    int g = ground(u, v), open = v > GRILLE_V + 1 && v <= FRONT ? porch(g0, u) : head(g0, u);
                    boolean near = v <= TOWER_FRONT + 6;
                    if (near && v > TOWER_FRONT && wet(u, v)) continue; // the stream in front: road() bridges it
                    if (near) {
                        for (int y = g0; y < open; y++) set(u, y, v, air);
                        if (!low(u, v)) for (int y = open; y <= g + 2; y++) set(u, y, v, air); // a cutting through rising ground
                        if (!wet(u, v) || v <= TOWER_FRONT) for (int y = g - 1; y < g0 - 1; y++) set(u, y, v, Blocks.DIRT.defaultBlockState()); // and a bank over a dip
                    }
                    long h = (x(u, v) * 341873128712L ^ z(u, v) * 132897987541L) & 15;
                    BlockState road = h < 9 ? Blocks.GRAVEL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState();
                    if (near) set(u, g0 - 1, v, v >= -CORE_V - 3 && v <= TOWER_FRONT + 3 ? paving(u, v) : road);
                    else if (v < 0) { // the field side has its paved road, laid below
                        BlockState under = level.getBlockState(centre.offset(x(u, v), g - 1, z(u, v)));
                        if ((under.is(Blocks.GRASS_BLOCK) || under.is(Blocks.DIRT) || under.is(Blocks.PODZOL)) && (Math.abs(u) < HALF || h < 10))
                            set(u, g - 1, v, road);
                    }
                }
            forecourt(g0);
            road(g0);
            ease(g0, -27, -1, null, 20); // the town side: within the square CapitalGround leaves to the gate
            // the porch's sides out to the towers
            for (int u = HALF + 1; u <= MID_U; u++)
                for (int v = GRILLE_V + 2; v <= FRONT; v++)
                    for (int su = -1; su <= 1; su += 2) {
                        for (int y = g0; y < porch(g0, u); y++) set(su * u, y, v, air);
                        set(su * u, g0 - 1, v, paving(su * u, v));
                    }
            // fire baskets low by the way in, so the guards before the grille never stand in the dark: on the towers'
            // inner faces beside them, and on the towers' fronts either side of the forecourt
            for (int su = -1; su <= 1; su += 2) {
                set(su * (TOWER_IN - 1), g0 + 3, GRILLE_V + 2,
                        CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.SconceBlock.FACING, dir(-su, 0)));
                set(su * TOWER_IN, g0 + 4, TOWER_FRONT + 1,
                        CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.SconceBlock.FACING, dir(0, 1)));
            }
            // dressed stone framing both arches and the porch: jambs and a stepped ring round each pointed head
            for (int v : new int[] {GRILLE_V + 1, -CORE_V}) {
                for (int u = -HALF - 1; u <= HALF + 1; u++) {
                    int here = head(g0, u), hi = Math.max(here, Math.max(head(g0, u - 1), head(g0, u + 1)));
                    if (Math.abs(u) > HALF) for (int y = g0; y < here; y++) set(u, y, v, coping);
                    for (int y = here; y <= hi; y++) set(u, y, v, coping);
                }
            }
            for (int u = -MID_U; u <= MID_U; u++) {
                int here = porch(g0, u), hi = Math.max(here, Math.max(porch(g0, u - 1), porch(g0, u + 1)));
                for (int y = here; y <= hi; y++) set(u, y, FRONT, coping);
            }
            for (int su = -1; su <= 1; su += 2)
                set(su * (HALF + 2), g0 + HIGH - 3, -CORE_V - 1,
                        CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.SconceBlock.FACING, out.getOpposite()));
            // the portcullis, wound up into its slot over the passage just inside the arch: as tall as the arch to its
            // point, so let down it shuts the pointed head too
            int grille = head(g0, 0) - g0;
            for (int u = -HALF; u <= HALF; u++)
                for (int k = 0; k < grille; k++)
                    set(u, g0 + HIGH + k, GRILLE_V, CapitalBlocks.PORTCULLIS.get().defaultBlockState()
                            .setValue(CapitalBlocks.PortcullisBlock.AXIS, along.getAxis()).setValue(CapitalBlocks.PortcullisBlock.BOTTOM, k == 0));
            // the walk's corridor through the gatehouse, and a way forward to the windlass room over the arch
            for (int u = -CORE_U; u <= CORE_U; u++)
                for (int v = -1; v <= 1; v++) for (int y = walk + 1; y <= walk + 4; y++) set(u, y, v, air);
            for (int u = -1; u <= 1; u++)
                for (int v = 2; v <= CORE_V; v++) for (int y = walk + 1; y <= walk + 3; y++) set(u, y, v, air);
            for (int u = -4; u <= 4; u++)
                for (int v = CORE_V + 1; v <= GRILLE_V - 1; v++) for (int y = walk + 1; y <= walk + 4; y++) set(u, y, v, air);
            set(0, walk + 1, GRILLE_V - 1, CapitalBlocks.GATE_WINCH.get().defaultBlockState());
            BlockPos winch = centre.offset(x(0, GRILLE_V - 1), walk + 1, z(0, GRILLE_V - 1));
            if (level.getBlockEntity(winch) instanceof GateWinchBlockEntity be)
                be.configure(centre.offset(x(-HALF, GRILLE_V), g0, z(-HALF, GRILLE_V)), along, 2 * HALF + 1, grille, HIGH);
            set(0, walk + 1, CORE_V + 2, CapitalBlocks.BRAZIER.get().defaultBlockState());
            // narrow lit windows in the gate front: a row over the porch, another under the string course's parapet
            int pa = g0 + HIGH + 11, pb = walk - 2;
            if (pb - pa >= 8) { // a tall pointed panel sunk over the porch holding three lit lancets
                for (int c = -5; c <= 5; c++) {
                    set(c, pa - 1, FRONT, coping);
                    for (int y = pa; y <= pb - Math.max(0, Math.abs(c) - 2); y++) set(c, y, FRONT, air);
                }
                int wy = (pa + pb) / 2 - 2;
                for (int u : new int[] {-3, 0, 3})
                    for (int y = wy; y < wy + 4 + (u == 0 ? 1 : 0); y++) set(u, y, FRONT - 1, lit.setValue(ArrowLoopBlock.FACING, out));
            }
            for (int u : new int[] {-3, 3})
                for (int y = walk + 1; y <= walk + 2; y++) set(u, y, FRONT, lit.setValue(ArrowLoopBlock.FACING, out));
            return new Gate(x(0, 0), g0, z(0, 0), out);
        }
    }

    /** A great banner of the Capital Emblem down the tower's face away from the centre, hung under the crown's corbels. */
    private void banner(Tower t, int top) {
        Direction f = cardinal(t.cx(), t.cz());
        int x = t.cx(), z = t.cz();
        while (t.in(x, z, 0)) {
            x += f.getStepX();
            z += f.getStepZ();
        }
        w.set(x, top - 1, z, CapitalBlocks.BANNER.get().defaultBlockState().setValue(CapitalBlocks.BannerBlock.FACING, f));
    }

    /** A passage three wide and three high through tower t at the walk height towards tower b. */
    private void door(Tower t, Tower b, int walk) {
        double l = Math.hypot(b.cx() - t.cx(), b.cz() - t.cz()), ux = (b.cx() - t.cx()) / l, uz = (b.cz() - t.cz()) / l;
        int r = (int) Math.ceil(t.kind().size);
        for (int x = t.cx() - r; x <= t.cx() + r; x++)
            for (int z = t.cz() - r; z <= t.cz() + r; z++) {
                double dx = x - t.cx(), dz = z - t.cz();
                if (!t.in(x, z, 0) || dx * ux + dz * uz < 0 || Math.abs(dx * uz - dz * ux) > 1.0) continue;
                for (int y = walk + 1; y <= walk + 3; y++) w.set(x, y, z, Blocks.AIR.defaultBlockState());
            }
    }

    /** Arrow loops low down and a window on each storey up to the top, on the side facing away from the centre. */
    private void openings(Tower t, int floor, int top) {
        Direction f = cardinal(t.cx(), t.cz());
        BlockState window = CapitalBlocks.WINDOW.get().defaultBlockState(), lit = CapitalBlocks.WINDOW_LIT.get().defaultBlockState();
        BlockState loop = CapitalBlocks.ARROW_LOOP.get().defaultBlockState();
        int[] offs = t.kind() == Kind.BIG_GREAT ? new int[] {-4, 0, 4} : new int[] {-3, 3};
        for (int off : offs) w.opening(t, f, off, floor + 2, 3, loop);
        // about two rooms in three have someone in them: their windows glow
        for (int y = floor + 13; y <= top - 4; y += 10)
            for (int off : offs) {
                if (off == 0 && y + 1 >= top - CapitalBlocks.BannerBlock.LENGTH) continue; // behind the banner
                long h = (t.cx() * 73856093L ^ t.cz() * 19349663L ^ y * 83492791L ^ off * 2654435761L) & 0xFFFF;
                w.opening(t, f, off, y, 2, h % 3 != 0 ? lit : window);
            }
    }
}
