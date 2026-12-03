package com.mechanical.people;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntBinaryOperator;

import com.mechanical.AncientOak;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * The sacred grove a Mother's Acorn grows into (OakGrove): the Ancient Oak's little sibling, drawn the same way as
 * worldgen.AncientOakStructure's shape (a seed and a foot, curves stepped face to face into logs, branches and twigs, lumpy
 * leaf cushions), at about a quarter of the size.
 * <ul>
 * <li>full: a trunk 3 wide with small root buttresses, leaning a little and narrowing to one block at the fork (6-7 up),
 * rune bark spiralling up it; 4-5 arching limbs and a leader that split into branches and twigs with leaf clusters, about
 * 12-13 high and 9-11 across; 4-5 roots arching over the ground and diving in; glow berries, glow lichen and a spore blossom;
 * round it a ragged patch of moss and podzol with Glow Moss, Glowcaps at the roots and Spirit Blooms
 * <li>young: a thin trunk 4 high (its foot is the sapling block, left out here) with three twiggy limbs and small leaf tufts
 * </ul>
 * Asymmetric by its random: lean, buttress and limb angles, limb heights and lengths all differ from grove to grove.
 */
final class GroveShape {
    static final int SOLID = 0, LEAF = 1, DECOR = 2, GROUND = 3, MODES = 4;
    private static final int TWIG = 0, BRANCH = 1, LOG = 2;

    final List<Map<BlockPos, BlockState>> layers = new ArrayList<>();
    final BlockPos foot;
    private final boolean young;
    private final RandomSource rnd;
    private final int x0, z0, g, fork;
    private final IntBinaryOperator groundFn;
    private final Map<Long, Integer> groundCache = new HashMap<>();
    private final Set<BlockPos> trunk = new HashSet<>();
    private final Map<BlockPos, Integer> wood = new HashMap<>();
    private final Map<BlockPos, Direction.Axis> axis = new HashMap<>();
    private final Map<BlockPos, Integer> links = new HashMap<>();
    private final Set<BlockPos> leaves = new HashSet<>();
    private final double[] roots;
    private final double leanDir, lean, ph1, ph2, limbReach, branchReach, leafReach;

    static GroveShape full(long seed, BlockPos foot, IntBinaryOperator ground) {
        return new GroveShape(seed, foot, ground, false);
    }

    static GroveShape young(long seed, BlockPos foot, IntBinaryOperator ground) {
        return new GroveShape(seed, foot, ground, true);
    }

    private GroveShape(long seed, BlockPos foot, IntBinaryOperator ground, boolean young) {
        for (int i = 0; i < MODES; i++) layers.add(new HashMap<>());
        this.foot = foot.immutable();
        this.young = young;
        rnd = RandomSource.create(seed);
        x0 = foot.getX();
        z0 = foot.getZ();
        g = foot.getY();
        groundFn = ground;
        int n = 4 + rnd.nextInt(2);
        roots = new double[n];
        double base = rnd.nextDouble() * Math.PI * 2;
        for (int i = 0; i < n; i++) roots[i] = base + i * Math.PI * 2 / n + (rnd.nextDouble() - 0.5) * 0.7;
        leanDir = rnd.nextDouble() * Math.PI * 2;
        lean = (young ? 0.25 : 0.6) + rnd.nextDouble() * 0.45;
        ph1 = rnd.nextDouble() * 6.3;
        ph2 = rnd.nextDouble() * 6.3;
        fork = young ? 4 : 5 + rnd.nextInt(2);
        limbReach = young ? 2.0 : 4.7;
        branchReach = young ? 2.4 : 5.2;
        leafReach = young ? 3.6 : 6.8;

        trunk();
        if (young) {
            // three short limbs with small round tufts, and a round crown of its own on the top of the trunk
            int limbs = 2 + rnd.nextInt(2);
            double lb = rnd.nextDouble() * Math.PI * 2;
            for (int i = 0; i < limbs; i++)
                limb(lb + i * Math.PI * 2 / limbs + (rnd.nextDouble() - 0.5) * 0.6, Math.toRadians(28 + rnd.nextInt(18)), 2 + rnd.nextInt(2),
                        2.2 + rnd.nextDouble() * 0.6, 1.5 + rnd.nextDouble() * 0.3);
            Vec3 top = centre(fork);
            cluster(new Vec3(top.x, top.y + 0.9, top.z), 1.9 + rnd.nextDouble() * 0.3, 0.8);
        } else {
            for (double a : roots) root(centre(0).x, centre(0).z, a, 3.4 + rnd.nextDouble() * 1.8, true);
            // three (sometimes four) big limbs, each carrying its own lobe of the crown with sky between the lobes,
            // and a smaller top lobe on the leader
            int limbs = rnd.nextInt(3) == 0 ? 4 : 3;
            double lb = rnd.nextDouble() * Math.PI * 2;
            for (int i = 0; i < limbs; i++) {
                double az = lb + i * Math.PI * 2 / limbs + (rnd.nextDouble() - 0.5) * 0.5;
                limb(az, Math.toRadians(20 + rnd.nextInt(16)), fork - 2 + rnd.nextInt(2), 5.4 + rnd.nextDouble() * 1.2,
                        (limbs == 4 ? 2.4 : 2.7) + rnd.nextDouble() * 0.4);
            }
            limb(leanDir + (rnd.nextDouble() - 0.5), Math.toRadians(74 + rnd.nextInt(10)), fork + 1, 2.6 + rnd.nextDouble() * 0.6, 2.1 + rnd.nextDouble() * 0.3);
        }
        emit();
    }

    int ground(int x, int z) {
        return groundCache.computeIfAbsent(BlockPos.asLong(x, 0, z), k -> groundFn.applyAsInt(x, z));
    }

    private boolean isTree(BlockPos p) {
        return trunk.contains(p) || wood.containsKey(p);
    }

    /** Trunk or a full log: something a log's end face would be hidden against (a thin branch or twig does not hide it). */
    private boolean fullWood(BlockPos p) {
        return trunk.contains(p) || Integer.valueOf(LOG).equals(wood.get(p));
    }

    private static double hash(BlockPos p, int salt) {
        return (Mth.getSeed(p.getX() + salt * 7919, p.getY(), p.getZ()) >>> 20 & 1023) / 1024.0;
    }

    // ---- trunk ----

    /** Where the trunk's middle is at height y: it leans more the higher it gets. */
    private Vec3 centre(double y) {
        double off = lean * Math.pow(Math.max(0, y) / fork, 2);
        return new Vec3(x0 + 0.5 + Math.cos(leanDir) * off, g + y + 0.5, z0 + 0.5 + Math.sin(leanDir) * off);
    }

    private double radius(int y, double th) {
        if (young) {
            double flare = 0;
            for (double a : roots) flare = Math.max(flare, Math.pow(Math.max(0, Math.cos(th - a)), 8) * (y == 0 ? 1.1 : y == 1 ? 0.45 : 0));
            return 0.3 + flare;
        }
        double base = y <= fork ? 1.72 - 0.95 * Math.pow((double) y / fork, 0.75) : 0.45;
        double r = base * (1 + 0.08 * Math.sin(3 * th + ph1) + 0.05 * Math.sin(5 * th + ph2));
        double flare = 0;
        for (double a : roots) flare = Math.max(flare, Math.pow(Math.max(0, Math.cos(th - a)), 12) * Math.max(0, 1.8 - y) * 0.9);
        return r + flare;
    }

    private void trunk() {
        for (int y = 0; y <= (young ? fork : fork + 1); y++) {
            Vec3 c = centre(y);
            trunk.add(BlockPos.containing(c.x, g + y, c.z)); // never thinner than one block
            for (int dx = -5; dx <= 5; dx++)
                for (int dz = -5; dz <= 5; dz++) {
                    double ox = x0 + dx + 0.5 - c.x, oz = z0 + dz + 0.5 - c.z;
                    if (Math.hypot(ox, oz) <= radius(y, Math.atan2(oz, ox))) trunk.add(new BlockPos(x0 + dx, g + y, z0 + dz));
                }
        }
    }

    // ---- roots ----

    /** A root leaves a buttress, arches low over the ground, thins and dives into the soil; a main root may fork once. */
    private void root(double ox, double oz, double az, double len, boolean main) {
        BlockPos prev = null;
        double wig = rnd.nextDouble() * 6.3, start = main ? 1.3 : 0;
        for (double s = 0; s <= len; s += 0.25) {
            double f = s / len, a = az + Math.sin(wig + s * 0.6) * 0.18, r = start + s;
            double x = ox + Math.cos(a) * r, z = oz + Math.sin(a) * r;
            int gr = ground(Mth.floor(x), Mth.floor(z));
            double y = gr + (main ? 1.3 : 0.5) * Math.pow(1 - f, 2) - 0.8 * f;
            BlockPos p = BlockPos.containing(x, y, z);
            boolean under = p.getY() < gr;
            int lvl = under || f < 0.4 ? (main ? LOG : BRANCH) : f < 0.8 ? BRANCH : TWIG;
            prev = step(prev, p, lvl, Math.abs(Math.cos(a)) > Math.abs(Math.sin(a)) ? Direction.Axis.X : Direction.Axis.Z);
            if (under && f > 0.5) break;
            if (main && f > 0.45 && f < 0.5 && rnd.nextInt(3) > 0)
                root(x, z, a + (rnd.nextBoolean() ? 1 : -1) * (0.7 + rnd.nextDouble() * 0.4), 1.8 + rnd.nextDouble(), false);
        }
        if (main) rootEnds.add(prev);
    }

    private final List<BlockPos> rootEnds = new ArrayList<>();

    // ---- crown ----

    /**
     * A limb: thick log where it leaves the trunk, arching out low under the crown and drooping a little, forking once
     * into a short side branch; at its end twigs and a lobe of leaves ({@code lobe} across, its edges hanging).
     */
    private void limb(double az, double elev, int ys, double len, double lobe) {
        Vec3 c0 = centre(ys);
        double rs = young ? 0 : Math.max(0, radius(Math.min(ys, fork), az) - 0.6);
        Vec3 a = c0.add(Math.cos(az) * rs, 0, Math.sin(az) * rs);
        Vec3 b = a.add(dir(az, elev + 0.3).scale(len * 0.55));
        Vec3 c = clamp(a.add(dir(az, elev * 0.6).scale(len)), limbReach);
        BlockPos prev = BlockPos.containing(c0.x, c0.y, c0.z);
        boolean forked = false;
        for (double s = 0.04; s <= 1.0001; s += 0.04) {
            Vec3 p = bez(a, b, c, s);
            Vec3 t = bez(a, b, c, Math.min(1, s + 0.04)).subtract(p);
            int lvl = young ? (s < 0.5 ? LOG : s < 0.8 ? BRANCH : TWIG) : s < 0.55 ? LOG : BRANCH;
            prev = step(prev, BlockPos.containing(p), lvl, axisOf(t));
            if (!young && s < 0.2) stamp(p, 0.8, axisOf(t)); // a strong collar where it leaves the trunk
            if (!young && !forked && s >= 0.55) {
                forked = true;
                double taz = Math.atan2(t.z, t.x), tel = Math.atan2(t.y, Math.hypot(t.x, t.z));
                branch(prev, p, taz + (rnd.nextBoolean() ? 1 : -1) * (0.4 + rnd.nextDouble() * 0.25), tel + 0.25, 2.0 + rnd.nextDouble() * 0.6);
            }
        }
        if (young) {
            cluster(c.add(0, 0.5, 0), lobe, 0.75);
            return;
        }
        for (int k = -1; k <= 1; k += 2) twig(prev, c, az + k * (0.4 + rnd.nextDouble() * 0.25), 0.35, 1.3 + rnd.nextDouble() * 0.6);
        cluster(c.add(0, 1.0, 0), lobe, 0.62);
    }

    private void stamp(Vec3 p, double r, Direction.Axis ax) {
        int ri = (int) Math.ceil(r);
        for (int dx = -ri; dx <= ri; dx++)
            for (int dy = -ri; dy <= ri; dy++)
                for (int dz = -ri; dz <= ri; dz++) {
                    BlockPos q = BlockPos.containing(p.x + dx, p.y + dy, p.z + dz);
                    if (Vec3.atCenterOf(q).distanceTo(p) <= r) addWood(q, LOG, ax);
                }
    }

    private void branch(BlockPos from, Vec3 p0, double az, double elev, double len) {
        Vec3 end = clamp(p0.add(dir(az, elev).scale(len)), branchReach);
        BlockPos prev = from;
        for (double s = 0.1; s <= 1.0001; s += 0.1) prev = step(prev, BlockPos.containing(p0.lerp(end, s)), s < 0.6 ? BRANCH : TWIG, axisOf(end.subtract(p0)));
        cluster(end.add(0, 0.7, 0), 1.6 + rnd.nextDouble() * 0.3, 0.6);
    }

    private void twig(BlockPos from, Vec3 p0, double az, double elev, double len) {
        Vec3 end = clamp(p0.add(dir(az, elev).scale(len)), branchReach + 0.5);
        BlockPos prev = from;
        for (double s = 0.15; s <= 1.0001; s += 0.15) prev = step(prev, BlockPos.containing(p0.lerp(end, s)), TWIG, null);
        cluster(end.add(0, 0.7, 0), 1.5 + rnd.nextDouble() * 0.3, 0.6);
    }

    private static Direction.Axis axisOf(Vec3 t) {
        double ax = Math.abs(t.x), ay = Math.abs(t.y), az = Math.abs(t.z);
        return ay >= ax && ay >= az ? Direction.Axis.Y : ax >= az ? Direction.Axis.X : Direction.Axis.Z;
    }

    private static Vec3 dir(double az, double elev) {
        return new Vec3(Math.cos(az) * Math.cos(elev), Math.sin(elev), Math.sin(az) * Math.cos(elev));
    }

    private static Vec3 bez(Vec3 a, Vec3 b, Vec3 c, double s) {
        return a.scale((1 - s) * (1 - s)).add(b.scale(2 * s * (1 - s))).add(c.scale(s * s));
    }

    private Vec3 clamp(Vec3 p, double max) {
        double dx = p.x - x0 - 0.5, dz = p.z - z0 - 0.5, d = Math.hypot(dx, dz);
        if (d <= max) return p;
        return new Vec3(x0 + 0.5 + dx * max / d, p.y + (d - max) * 0.3, z0 + 0.5 + dz * max / d);
    }

    private void addWood(BlockPos p, int lvl, Direction.Axis ax) {
        Integer old = wood.get(p);
        if (old == null || lvl > old) {
            wood.put(p, lvl);
            if (ax != null) axis.put(p, ax);
        }
    }

    /** Extends a path to p one face at a time so every link is face to face. */
    private BlockPos step(BlockPos prev, BlockPos p, int lvl, Direction.Axis ax) {
        if (prev == null) {
            addWood(p, lvl, ax);
            return p;
        }
        BlockPos cur = prev;
        while (!cur.equals(p)) {
            BlockPos next = cur.getX() != p.getX() ? cur.offset(Integer.signum(p.getX() - cur.getX()), 0, 0)
                    : cur.getY() != p.getY() ? cur.offset(0, Integer.signum(p.getY() - cur.getY()), 0)
                    : cur.offset(0, 0, Integer.signum(p.getZ() - cur.getZ()));
            addWood(next, lvl, ax);
            for (Direction d : Direction.values()) {
                if (cur.relative(d).equals(next)) {
                    links.merge(cur, 1 << d.ordinal(), (x, y) -> x | y);
                    links.merge(next, 1 << d.getOpposite().ordinal(), (x, y) -> x | y);
                }
            }
            cur = next;
        }
        return cur;
    }

    /**
     * A lumpy cushion of leaves: domed on top ({@code squash} of its width high), flatter underneath so the limbs show
     * from below, and round its rim leaves hanging a block or two lower.
     */
    private void cluster(Vec3 c, double r, double squash) {
        double up = r * squash, down = r * squash * 0.6;
        int ri = (int) Math.ceil(r);
        Set<BlockPos> mine = new HashSet<>();
        for (int dx = -ri; dx <= ri; dx++)
            for (int dy = -ri; dy <= ri; dy++)
                for (int dz = -ri; dz <= ri; dz++) {
                    BlockPos q = BlockPos.containing(c.x + dx, c.y + dy, c.z + dz);
                    Vec3 o = Vec3.atCenterOf(q).subtract(c);
                    double ry = o.y > 0 ? up : down;
                    double v = (o.x * o.x + o.z * o.z) / (r * r) + o.y * o.y / (ry * ry);
                    if (v < 1 - 0.32 * hash(q, 1) && Math.hypot(q.getX() - x0, q.getZ() - z0) <= leafReach) mine.add(q);
                }
        Set<BlockPos> hang = new HashSet<>();
        for (BlockPos q : mine) {
            if (mine.contains(q.below())) continue;
            double rim = Math.hypot(q.getX() + 0.5 - c.x, q.getZ() + 0.5 - c.z) / r;
            if (rim < 0.55) continue;
            if (hash(q, 2) < 0.5) hang.add(q.below());
            if (hash(q, 4) < 0.18) hang.add(q.below(2));
        }
        leaves.addAll(mine);
        for (BlockPos q : hang) if (hang.contains(q.above()) || mine.contains(q.above())) leaves.add(q);
    }

    // ---- turning it into block placements ----

    private BlockState log(Direction.Axis ax) {
        return AncientOak.LOG.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, ax);
    }

    private void emit() {
        Map<BlockPos, BlockState> solid = layers.get(SOLID);
        BlockState bark = AncientOak.WOOD.get().defaultBlockState(), rune = AncientOak.RUNE_LOG.get().defaultBlockState();
        // rune bark: one spiral up the outside of the trunk
        Set<BlockPos> runes = new HashSet<>();
        for (int y = 1; y <= fork; y++) {
            double a = y * 1.1 + ph1;
            Vec3 c = centre(y);
            for (double r = 5; r > 0; r -= 0.25) {
                BlockPos q = BlockPos.containing(c.x + Math.cos(a) * r, g + y, c.z + Math.sin(a) * r);
                if (trunk.contains(q)) {
                    if (y % 2 == 1 || hash(q, 7) < 0.4) runes.add(q);
                    break;
                }
            }
        }
        for (BlockPos p : trunk) {
            BlockState s = runes.contains(p) ? rune : trunk.contains(p.above()) || wood.containsKey(p.above()) ? log(Direction.Axis.Y) : bark;
            solid.put(p, s);
            if (p.getY() == g) for (int i = 1; i <= 2; i++) solid.put(p.below(i), log(Direction.Axis.Y)); // rooted in, on a slope too
        }
        for (Map.Entry<BlockPos, Integer> e : wood.entrySet()) {
            BlockPos p = e.getKey();
            if (trunk.contains(p)) continue;
            if (e.getValue() == LOG) {
                Direction.Axis ax = axis.getOrDefault(p, Direction.Axis.Y);
                // a log whose run stops here would show its rings at a limb or root tip: bark all round instead
                boolean open = !fullWood(p.relative(Direction.fromAxisAndDirection(ax, Direction.AxisDirection.POSITIVE)))
                        || !fullWood(p.relative(Direction.fromAxisAndDirection(ax, Direction.AxisDirection.NEGATIVE)));
                solid.put(p, (open ? bark : hash(p, 3) < 0.06 ? rune : AncientOak.LOG.get().defaultBlockState()).setValue(RotatedPillarBlock.AXIS, ax));
                continue;
            }
            BlockState s = (e.getValue() == BRANCH ? AncientOak.BRANCH : AncientOak.TWIG).get().defaultBlockState();
            int mask = links.getOrDefault(p, 0);
            for (Direction d : Direction.values())
                if ((mask >> d.ordinal() & 1) != 0 && isTree(p.relative(d))) s = s.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(d), true);
            solid.put(p, s);
        }
        if (young) {
            solid.remove(foot); // the sapling block itself stands there
            for (int i = 1; i <= 2; i++) solid.remove(foot.below(i));
        } else {
            solid.put(foot, rune);
        }
        BlockState leaf = AncientOak.LEAVES.get().defaultBlockState();
        for (BlockPos p : leaves) if (!isTree(p)) layers.get(LEAF).put(p, leaf);
        if (young) {
            youngDecor();
            return;
        }
        magic();
        floor();
    }

    /** Two Glowcaps at the young trunk's foot. */
    private void youngDecor() {
        double a = ph2;
        for (int i = 0; i < 2; i++, a += 2.4) {
            int x = x0 + (int) Math.round(Math.cos(a) * 1.4), z = z0 + (int) Math.round(Math.sin(a) * 1.4);
            layers.get(DECOR).put(new BlockPos(x, ground(x, z), z), AncientOak.GLOWCAP.get().defaultBlockState());
        }
    }

    /** Glow berries from the leaves, glow lichen low on the bark and roots, one spore blossom under a limb. */
    private void magic() {
        Map<BlockPos, BlockState> decor = layers.get(DECOR);
        for (BlockPos p : leaves) {
            if (isTree(p) || leaves.contains(p.below()) || isTree(p.below()) || hash(p, 11) > 0.06) continue;
            int len = 1 + (int) (hash(p, 12) * 2.5);
            for (int k = 1; k <= len; k++) {
                BlockPos q = p.below(k);
                if (leaves.contains(q.below()) || isTree(q.below()) || q.getY() <= ground(q.getX(), q.getZ()) + 1) break;
                boolean tip = k == len;
                BlockState v = (tip ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT).defaultBlockState().setValue(BlockStateProperties.BERRIES, hash(q, 13) < 0.6);
                if (tip) v = v.setValue(GrowingPlantHeadBlock.AGE, 25);
                decor.put(q, v);
            }
        }
        boolean blossom = false;
        for (Map.Entry<BlockPos, Integer> e : wood.entrySet()) {
            BlockPos p = e.getKey(), b = p.below();
            if (!blossom && e.getValue() == LOG && !trunk.contains(p) && p.getY() > g + 4 && !isTree(b) && !leaves.contains(b) && hash(p, 14) < 0.25) {
                decor.put(b, Blocks.SPORE_BLOSSOM.defaultBlockState());
                blossom = true;
            }
        }
        for (BlockPos p : trunk) {
            if (p.getY() - g > 4) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos n = p.relative(d);
                if (!isTree(n) && hash(n, 15 + d.ordinal()) < 0.035)
                    decor.put(n, Blocks.GLOW_LICHEN.defaultBlockState().setValue(MultifaceBlock.getFaceProperty(d.getOpposite()), true));
            }
        }
    }

    /**
     * The ground under the crown out to a ragged rim 5-8 blocks away: moss, podzol and rooted dirt by the trunk, a little moss
     * further out; on it two patches of Glow Moss, Glowcaps huddled at the trunk and the root tips, a handful of Spirit
     * Blooms spread apart, ferns, grass, moss carpet and a few lilies of the valley.
     */
    private void floor() {
        Map<BlockPos, BlockState> decor = layers.get(DECOR), ground = layers.get(GROUND);
        double cp1 = rnd.nextDouble() * 6.3, cp2 = rnd.nextDouble() * 6.3;
        List<double[]> patches = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, d = 2.8 + rnd.nextDouble() * 2.2;
            patches.add(new double[] {x0 + 0.5 + Math.cos(a) * d, z0 + 0.5 + Math.sin(a) * d, 1.1 + rnd.nextDouble() * 0.7});
        }
        // soft moss: a blob round the foot and two or three running out along the roots
        List<double[]> mossBlobs = new ArrayList<>();
        mossBlobs.add(new double[] {centre(0).x, centre(0).z, 2.6 + rnd.nextDouble() * 0.6});
        for (int i = 0, n = 2 + rnd.nextInt(2); i < n; i++) {
            double a = roots[i] + (rnd.nextDouble() - 0.5) * 0.6, d = 2.4 + rnd.nextDouble() * 1.6;
            mossBlobs.add(new double[] {x0 + 0.5 + Math.cos(a) * d, z0 + 0.5 + Math.sin(a) * d, 1.4 + rnd.nextDouble() * 0.9});
        }
        BlockState glowcap = AncientOak.GLOWCAP.get().defaultBlockState(), bloom = AncientOak.SPIRIT_BLOOM.get().defaultBlockState();
        List<BlockPos> spots = new ArrayList<>();
        for (int dx = -8; dx <= 8; dx++)
            for (int dz = -8; dz <= 8; dz++) {
                double d = Math.hypot(dx, dz), th = Math.atan2(dz, dx);
                int x = x0 + dx, z = z0 + dz;
                BlockPos top = new BlockPos(x, ground(x, z), z);
                double rim = 6.2 + 1.1 * Math.sin(3 * th + cp1) + 0.7 * Math.sin(2 * th + cp2);
                if (d > rim || d > rim - 1 && hash(top, 36) < 0.5) continue;
                double h = hash(top, 31), moss = 0;
                for (double[] m : mossBlobs) moss = Math.max(moss, 1 - Math.hypot(x + 0.5 - m[0], z + 0.5 - m[1]) / m[2]);
                moss += (hash(top, 37) - 0.5) * 0.35; // a ragged edge
                boolean mossy = moss > 0;
                if (!isTree(top.below())) {
                    if (mossy) ground.put(top.below(), (d < 1.9 && h < 0.3 ? Blocks.ROOTED_DIRT : Blocks.MOSS_BLOCK).defaultBlockState());
                }
                if (isTree(top) || decor.containsKey(top) || layers.get(LEAF).containsKey(top)) continue;
                if (!mossy && moss > -0.3 && hash(top, 40) < 0.45) { // moss carpet creeping out over the grass
                    decor.put(top, Blocks.MOSS_CARPET.defaultBlockState());
                    continue;
                }
                boolean inPatch = false;
                for (double[] pa : patches) inPatch |= Math.hypot(x + 0.5 - pa[0], z + 0.5 - pa[1]) < pa[2] * (0.8 + hash(top, 38) * 0.4);
                if (inPatch) {
                    decor.put(top, AncientOak.GLOW_MOSS.get().defaultBlockState());
                    continue;
                }
                boolean byRoot = d < 2.9;
                for (BlockPos end : rootEnds) byRoot |= end != null && Math.abs(end.getX() - x) + Math.abs(end.getZ() - z) <= 1;
                if (byRoot && hash(top, 21) < 0.42) {
                    decor.put(top, glowcap);
                    continue;
                }
                spots.add(top);
                double k = hash(top, 33) * 100;
                if (k < 14) decor.put(top, Blocks.SHORT_GRASS.defaultBlockState());
                else if (k < 25) decor.put(top, Blocks.FERN.defaultBlockState());
                else if (k < 30 && mossy) decor.put(top, Blocks.MOSS_CARPET.defaultBlockState());
                else if (k < 34.5) decor.put(top, Blocks.LILY_OF_THE_VALLEY.defaultBlockState());
            }
        // Spirit Blooms: four to six, at least 2.5 apart, between the trunk and the rim
        spots.sort((a, b) -> Double.compare(hash(a, 39), hash(b, 39)));
        List<BlockPos> blooms = new ArrayList<>();
        int want = 4 + rnd.nextInt(3);
        for (BlockPos s : spots) {
            if (blooms.size() >= want) break;
            double d = Math.hypot(s.getX() - x0, s.getZ() - z0);
            if (d < 2 || d > 5.5 || blooms.stream().anyMatch(b -> b.distSqr(s) < 6.25)) continue;
            decor.put(s, bloom);
            blooms.add(s);
        }
    }
}
