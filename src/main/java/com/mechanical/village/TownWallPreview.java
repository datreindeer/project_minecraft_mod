package com.mechanical.village;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Dev only: {@link TownWall} round a made-up land, its pieces for {@link TownPreview} and its checks ("wall_check"). */
final class TownWallPreview {
    private static final int SIZE = 350, BROOK = 69;
    /** Gates north, south and east. */
    private static final int[][] GATES = {{0, -SIZE}, {SIZE, 0}, {0, SIZE}};

    private TownWallPreview() {}

    /** Rolling ground with one steep hill, flat round the gates, falling to the brook's banks. */
    static int ground(int x, int z) {
        double h = 74 + 6 * Math.sin(x / 45.0) * Math.cos(z / 60.0) + 2.5 * Math.sin((x + z) / 23.0) + 22 * Math.exp(-(Math.pow(x + 265, 2) + Math.pow(z + 235, 2)) / 3500.0);
        for (int[] g : GATES) {
            double d = Math.clamp((Math.hypot(x - g[0], z - g[1]) - 28) / 40, 0, 1);
            h = 74 + (h - 74) * d * d * (3 - 2 * d);
        }
        double b = Math.abs(brook(x, z));
        if (b <= 4.5) return BROOK - 3;
        double t = Math.clamp((b - 5) / 40, 0, 1);
        return (int) Math.round(BROOK + (h - BROOK) * t * t * (3 - 2 * t));
    }

    private static double brook(int x, int z) {
        return x - 150 - 12 * Math.sin(z / 40.0);
    }

    static int water(int x, int z) {
        return Math.abs(brook(x, z)) <= 4.5 ? BROOK : Integer.MIN_VALUE;
    }

    static TownWall wall() {
        List<double[]> corners = new ArrayList<>();
        List<Boolean> tower = new ArrayList<>();
        List<Integer> gates = new ArrayList<>();
        for (int q = 0; q < 4; q++) {
            double[][] quarter = new double[8][];
            quarter[0] = new double[] {-16, -SIZE};
            quarter[1] = new double[] {16, -SIZE};
            for (int i = 0; i < 6; i++) {
                double a = Math.toRadians(13.5 + i * 12.6), r = SIZE + 4 + 5 * Math.sin(i * 2.1 + q * 1.7);
                quarter[2 + i] = new double[] {Math.round(r * Math.sin(a)), -Math.round(r * Math.cos(a))};
            }
            for (int i = q == 3 ? 1 : 0; i < 8; i++) {
                if (q < 3 && i == 0) gates.add(corners.size());
                double[] p = q == 3 && i == 1 ? new double[] {0, -SIZE - 4} : quarter[i];
                for (int k = 0; k < q; k++) p = new double[] {-p[1], p[0]};
                corners.add(p);
                tower.add(i > 1 || q == 3);
            }
        }
        boolean[] t = new boolean[tower.size()];
        for (int i = 0; i < t.length; i++) t[i] = tower.get(i);
        return new TownWall(corners.toArray(double[][]::new), t, gates.stream().mapToInt(i -> i).toArray(), TownWallPreview::ground, TownWallPreview::water,
                new Heraldry(DyeColor.BLUE, DyeColor.YELLOW, 2), 4711);
    }

    /** One part of the wall on its ground, {@code half} blocks either way from cx, cz. */
    static void piece(Medieval m, int cx, int cz, int half) {
        TownWall wall = wall();
        for (int x = cx - half; x <= cx + half; x++)
            for (int z = cz - half; z <= cz + half; z++) {
                if (Math.abs(wall.past(x, z)) > 24) continue;
                int g = ground(x, z);
                boolean wet = water(x, z) != Integer.MIN_VALUE;
                for (int y = g - 4; y < g; y++) m.set(x, y, z, (y == g - 1 ? wet ? Blocks.GRAVEL : Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState());
                for (int y = g; wet && y < BROOK; y++) m.set(x, y, z, Blocks.WATER.defaultBlockState());
            }
        wall.emit(cx - half, cz - half, cx + half, cz + half, (p, s) -> {
            m.blocks.remove(p);
            m.blocks.put(p, s.getBlock() instanceof net.minecraft.world.level.block.AbstractBannerBlock ? Blocks.WOOL.pick(DyeColor.BLUE).defaultBlockState() : s); // the pictures show no banners
        });
    }

    // ---------------------------------------------------------------- the checks

    /** Emits the whole wall at once and by tiles, timed, and walks it: up every stair, through every tower and gatehouse, all the way round. */
    static void check(Medieval m) {
        long t0 = System.nanoTime();
        TownWall wall = wall();
        long t1 = System.nanoTime();
        int r = SIZE + 40;
        Map<BlockPos, BlockState> whole = new HashMap<>(), tiled = new HashMap<>();
        wall.emit(-r, -r, r, r, whole::put);
        long t2 = System.nanoTime();
        wall.emit(-r, -r, r, r, (p, s) -> {});
        long t3 = System.nanoTime();
        double worst = 0;
        int tiles = 0;
        TownWall other = wall(); // its towers drawn in another order, on many threads
        List<int[]> all = new ArrayList<>();
        for (int x = Math.floorDiv(-r, 16) * 16; x <= r; x += 16) for (int z = Math.floorDiv(-r, 16) * 16; z <= r; z += 16) all.add(new int[] {x, z});
        java.util.Collections.shuffle(all, new java.util.Random(5));
        all.parallelStream().forEach(a -> other.emit(a[0], a[1], a[0] + 15, a[1] + 15, (p, s) -> {
            synchronized (tiled) {
                tiled.put(p, s);
            }
        }));
        for (int[] a : all) {
            int[] n = {0};
            long at = System.nanoTime();
            other.emit(a[0], a[1], a[0] + 15, a[1] + 15, (p, s) -> n[0]++);
            if (n[0] == 0) continue;
            worst = Math.max(worst, (System.nanoTime() - at) / 1e6);
            tiles++;
        }
        long t4 = System.nanoTime();
        Mechanical.LOGGER.info("Town wall: planned in {} ms, whole {} blocks in {} ms, again {} ms; {} tiles, all in {} ms, the slowest {} ms; tiles {} the whole",
                (t1 - t0) / 1000000, whole.size(), (t2 - t1) / 1000000, (t3 - t2) / 1000000, tiles, (t4 - t3) / 1000000, worst, tiled.equals(whole) ? "equal" : "DIFFER from");
        long outside = whole.keySet().stream().filter(p -> !wall.near(p.getX(), p.getZ())).count();
        if (outside > 0) Mechanical.LOGGER.error("Town wall: {} blocks outside near()", outside);

        Walker walker = new Walker(whole);
        List<BlockPos> patrol = new ArrayList<>(wall.towerTops());
        BlockPos first = null;
        for (Medieval.Post p : wall.posts()) {
            if (walker.stand(p.at()) == null) Mechanical.LOGGER.error("Town wall: nobody can stand at {}", p);
            if (p.job().equals("guard_gate")) continue;
            patrol.add(p.at());
            if (first == null && p.job().equals("gatekeeper")) first = p.at();
        }
        walker.report("round the wall on the walk", first, patrol, p -> p.getY() > ground(p.getX(), p.getZ()) + 6);
        List<BlockPos> feet = wall.stairFeet(), tops = wall.towerTops();
        int slopes = feet.size() - tops.size();
        for (int i = 0; i < feet.size(); i++) {
            BlockPos foot = feet.get(i), top = i < slopes ? null : tops.get(i - slopes);
            if (top != null) walker.report("up tower " + (i - slopes), foot, List.of(top), p -> Math.hypot(p.getX() - top.getX() + 1, p.getZ() - top.getZ()) <= 8);
            else walker.climb(foot, p -> tops.stream().allMatch(t -> Math.hypot(p.getX() - t.getX() + 1, p.getZ() - t.getZ()) > 5.5)
                    && wall.gates().stream().allMatch(g -> g.middle().distManhattan(p.atY(g.middle().getY())) > 12) && foot.distManhattan(p.atY(foot.getY())) < 50);
        }
        for (TownWall.Gate g : wall.gates()) {
            BlockPos keeper = wall.posts().stream().filter(p -> p.job().equals("gatekeeper") && p.at().closerThan(g.middle(), 20)).findFirst().orElseThrow().at();
            List<BlockPos> goals = new ArrayList<>(List.of(keeper, g.middle().above(6).relative(g.along(), 8).relative(g.out(), 2), g.middle().above(6).relative(g.along(), -8).relative(g.out(), 2)));
            walker.report("up the gatehouse at " + g.middle().toShortString(), g.middle(), goals, p -> p.distManhattan(g.middle().atY(p.getY())) < 18);
            for (int i = 0; i < g.width(); i++)
                for (int y = 0; y < 2 * g.height(); y++) {
                    BlockState s = whole.get(g.foot().relative(g.along(), i).above(y));
                    if (y < g.height() ? s != null && !s.isAir() : !s.is(com.mechanical.capital.CapitalBlocks.PORTCULLIS.get())) Mechanical.LOGGER.error("Town wall: grille wrong at {} {}", i, y);
                }
            if (!whole.get(g.winch()).is(com.mechanical.capital.CapitalBlocks.GATE_WINCH.get())) Mechanical.LOGGER.error("Town wall: no windlass at {}", g.winch());
        }
        for (BlockPos b : wall.banners()) if (!(whole.get(b) instanceof BlockState s && s.getBlock() instanceof net.minecraft.world.level.block.AbstractBannerBlock)) Mechanical.LOGGER.error("Town wall: no banner at {}", b);
        piece(m, SIZE, 0, 30); // a gate turned
    }

    /** Walks the blocks as one of the townsfolk does, by half blocks across: up six tenths of a block at a time (a whole one on the land), down one. */
    private static final class Walker {
        private final Map<BlockPos, BlockState> blocks;
        /** Per state and quarter of the block: the spans of height it fills. */
        private final Map<BlockState, double[][]> spans = new HashMap<>();

        record Node(int x, int z, double y) {
            BlockPos block() {
                return BlockPos.containing(x / 2.0 + 0.25, y, z / 2.0 + 0.25);
            }
        }

        Walker(Map<BlockPos, BlockState> blocks) {
            this.blocks = blocks;
        }

        private double[] filled(int x, int y, int z) {
            int bx = x >> 1, bz = z >> 1, q = (x & 1) * 2 + (z & 1);
            BlockState s = blocks.get(new BlockPos(bx, y, bz));
            if (s == null) {
                if (y < Math.max(ground(bx, bz), water(bx, bz))) return new double[] {0, 1};
                return new double[0];
            }
            return spans.computeIfAbsent(s, k -> {
                double[][] out = new double[4][];
                var boxes = k.getBlock() instanceof DoorBlock ? List.<net.minecraft.world.phys.AABB>of() : k.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs();
                for (int i = 0; i < 4; i++) {
                    double px = (i >> 1) * 0.5 + 0.25, pz = (i & 1) * 0.5 + 0.25;
                    out[i] = boxes.stream().filter(b -> b.minX <= px && b.maxX >= px && b.minZ <= pz && b.maxZ >= pz)
                            .flatMapToDouble(b -> java.util.stream.DoubleStream.of(b.minY, b.maxY)).toArray();
                }
                return out;
            })[q];
        }

        /** Where one may stand at half-block x, z, coming from height y. */
        private List<Node> from(int x, int z, double y, double up) {
            List<Node> out = new ArrayList<>();
            for (int by = (int) Math.floor(y - 1.001); by <= (int) Math.floor(y + up); by++) {
                double[] f = filled(x, by, z);
                for (int i = 0; i < f.length; i += 2) {
                    double top = by + f[i + 1];
                    if (top > y + up + 0.001 || top < y - 1.001) continue;
                    boolean free = true;
                    for (int hy = (int) Math.floor(top); hy <= (int) Math.floor(top + 1.8); hy++) {
                        double[] h = filled(x, hy, z);
                        for (int j = 0; j < h.length; j += 2) free &= hy + h[j] >= top + 1.8 || hy + h[j + 1] <= top + 0.001;
                    }
                    if (free) out.add(new Node(x, z, top));
                }
            }
            return out;
        }

        Node stand(BlockPos p) {
            List<Node> at = from(2 * p.getX(), 2 * p.getZ(), p.getY(), 0.55);
            return at.isEmpty() ? null : at.get(at.size() - 1);
        }

        private Set<BlockPos> reach(BlockPos start, Predicate<BlockPos> within) {
            Set<Node> seen = new HashSet<>();
            Set<BlockPos> out = new HashSet<>();
            ArrayDeque<Node> todo = new ArrayDeque<>();
            Node first = stand(start);
            if (first == null) return out;
            seen.add(first);
            todo.add(first);
            while (!todo.isEmpty()) {
                Node n = todo.poll();
                out.add(n.block());
                double up = blocks.containsKey(n.block().below()) ? 0.6 : 1;
                for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                    for (Node to : from(n.x + d[0], n.z + d[1], n.y, up)) if (within.test(to.block()) && seen.add(to)) todo.add(to);
            }
            return out;
        }

        private static boolean at(Set<BlockPos> reached, BlockPos goal) {
            return reached.contains(goal) || reached.contains(goal.below());
        }

        void report(String what, BlockPos start, Collection<BlockPos> goals, Predicate<BlockPos> within) {
            Set<BlockPos> reached = reach(start, within);
            List<BlockPos> missed = goals.stream().filter(g -> !at(reached, g)).toList();
            if (missed.isEmpty()) Mechanical.LOGGER.info("Town wall: walked {}: all {} reached over {} blocks", what, goals.size(), reached.size());
            else Mechanical.LOGGER.error("Town wall: walked {} from {}: {} of {} NOT reached: {}", what, start, missed.size(), goals.size(), missed.subList(0, Math.min(5, missed.size())) + " highest " + reached.stream().max(java.util.Comparator.comparingInt(BlockPos::getY)));
        }

        /** From a sloping stair's foot up it alone to the walk. */
        void climb(BlockPos foot, Predicate<BlockPos> within) {
            int high = reach(foot, within).stream().mapToInt(p -> p.getY() - ground(p.getX(), p.getZ())).max().orElse(0);
            if (high >= 9) Mechanical.LOGGER.info("Town wall: climbed the stair at {}", foot.toShortString());
            else Mechanical.LOGGER.error("Town wall: the stair at {} only leads {} up", foot.toShortString(), high);
        }
    }
}
