package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.people.WardensCoffer;
import com.mechanical.people.WardensLantern;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The Old Ward (docs/warded-wood-plan.md §2): a thousand-year-old wall round The Warded Wood, fallen two hundred years
 * ago. Built chunk by chunk along the {@link WardLine}: each chunk builds only its own columns, and everything a column
 * holds follows from the seed, the line and that column's own ground, so chunks meet without seams in any order.
 * <ul>
 * <li>Decay changes in stretches of 10 to 60 blocks: standing (4-6 high, jagged, capped), half fallen (1-3 high, rubble
 * on both sides), foundation only (flush with the ground) and gone. Higher stretches crumble down towards lower ones.</li>
 * <li>Moss and vines, ferns at the foot. Built before the wood's trees (surface_structures), which keep a worn verge
 * clear along it ({@link Verge}); now and then a tree grows up through the wall, placed by the wall itself.</li>
 * <li>Ruined watch towers every 300-500 blocks (WardLine.towers), some with a small chest, each with a Warden's Coffer
 * (people.WardensCoffer: a Snuffed Warden's Lantern for every player); gatehouses have one too, inside by a pier.</li>
 * <li>Gatehouses where main roads go through, gaps where trails do (WardGates); the road always wins.</li>
 * <li>No wall in water or on roads; a foundation-only stretch where a structure, the Capital or the Fisherman's Landing is near.</li>
 * </ul>
 */
public final class OldWard extends StoneAgeFeature {
    static final MapCodec<OldWard> CODEC = MapCodec.unit(OldWard::new);
    public static final ResourceKey<net.minecraft.world.level.storage.loot.LootTable> TOWER_LOOT = ResourceKey.create(Registries.LOOT_TABLE,
            Identifier.fromNamespaceAndPath(Mechanical.MODID, "chests/old_ward_tower"));

    enum Decay { STANDING, HALF, FOUNDATION, GONE }

    /** Tower radius (outer), the wall's widest reach off its line (rubble), and how far round a chunk anything reaches. */
    static final double TOWER_R = 4.5;
    static final int RUBBLE = 7, REACH = 40;
    /** Gatehouse: pier length along the road (half), pier width across, the arch's thickness along the road (half). */
    static final double PIER_U = 2.5, PIER_V = 4, ARCH_U = 1.5;
    /** One wall column in this many on the line's middle holds a tree grown through it; the kinds it may be. */
    static final int TREE_EVERY = 240;
    static final String[] TREES = {"beech_checked", "linden_checked", "ash_checked", "beech_checked"};

    @Override
    public MapCodec<OldWard> codec() {
        return CODEC;
    }

    // ---- the stretches ----

    /** The ring cut into stretches: their start (arc length), decay, full height and thickness. */
    record Stretches(double[] start, Decay[] decay, int[] height, int[] thick) {
        int at(double s) {
            int i = java.util.Arrays.binarySearch(start, s);
            return i >= 0 ? i : Math.max(0, -i - 2);
        }
    }

    private static final Map<Long, Stretches> STRETCHES = new ConcurrentHashMap<>();

    static Stretches stretches(WardLine line) {
        return STRETCHES.computeIfAbsent(line.seed, k -> {
            if (STRETCHES.size() > 8) STRETCHES.clear();
            List<Double> start = new ArrayList<>();
            List<Decay> decay = new ArrayList<>();
            List<Integer> height = new ArrayList<>(), thick = new ArrayList<>();
            long h = Trails.mix(line.seed ^ 0x01D_3A2DL);
            Decay last = null;
            for (double s = 0; s < line.length() - 10; ) {
                h = Trails.mix(h + 1);
                int roll = (int) ((h >>> 8) % 100);
                Decay d = roll < 35 ? Decay.STANDING : roll < 70 ? Decay.HALF : roll < 90 ? Decay.FOUNDATION : Decay.GONE;
                if (d == last) d = roll % 2 == 0 ? Decay.HALF : Decay.STANDING; // two alike would read as one
                last = d;
                start.add(s);
                decay.add(d);
                height.add(switch (d) {
                    case STANDING -> 4 + (int) ((h >>> 20) % 3);
                    case HALF -> 1 + (int) ((h >>> 20) % 3);
                    case FOUNDATION -> 0;
                    case GONE -> -1;
                });
                thick.add(2 + (int) ((h >>> 30) % 2));
                s += 10 + (h >>> 40) % 51;
            }
            return new Stretches(start.stream().mapToDouble(Double::doubleValue).toArray(), decay.toArray(Decay[]::new),
                    height.stream().mapToInt(Integer::intValue).toArray(), thick.stream().mapToInt(Integer::intValue).toArray());
        });
    }

    /**
     * The wall's height over the ground at arc length s (before trail gaps and yields): each stretch's own height, but a
     * higher stretch crumbles down towards a lower neighbour, one block per block.
     */
    static int height(WardLine line, Stretches st, double s) {
        int n = st.start.length, i = st.at(s);
        double best = st.height[i];
        for (int o = -2; o <= 2; o++) {
            if (o == 0) continue;
            int k = Math.floorMod(i + o, n);
            double a = st.start[k], b = k + 1 < n ? st.start[k + 1] : line.length();
            double gap = Math.min(line.gap(s, a), line.gap(s, b));
            if (gap < 8) best = Math.min(best, st.height[k] + gap);
        }
        return (int) Math.floor(best);
    }

    // ---- building a chunk ----

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (level.getLevel().dimension() != Level.OVERWORLD) return false;
        RoadNetwork net = Trails.network(level, generator);
        if (net == null) return false;
        ChunkPos chunk = ChunkPos.containing(origin);
        int x0 = chunk.getMinBlockX(), z0 = chunk.getMinBlockZ();
        // cheap test first: the chunk's middle against the ring's radius, before the line is even asked for
        double r = Math.hypot(x0 + 8, z0 + 8);
        if (r < WardLine.MIN - REACH || r > WardLine.MAX + WardensClearing.WIDEST + REACH) return false;
        WardLine line = WardLine.of(net);
        if (line == null) return false;
        boolean built = false;
        for (WardLine l : new WardLine[] {line, line.outer()}) // the inner wall and the outer one round The Wardens' Clearing
            if (Math.abs(l.distance(x0 + 8, z0 + 8)) <= REACH) {
                new Build(level, generator, net, l, chunk, l != line).run();
                built = true;
            }
        return built;
    }

    /** One chunk's share of the wall. */
    private static final class Build {
        final WorldGenLevel level;
        final ChunkGenerator gen;
        final RoadNetwork net;
        final WardLine line;
        final Stretches st;
        final int x0, z0;
        final BoundingBox box;
        final Trails.Cover road, roadTight;
        final List<WardGates.Gate> gates;
        final boolean[] structures = new boolean[9];
        final @Nullable BlockPos fisher;
        /** The outer wall: its coffers stand outside (reached without crossing the clearing), its signs face the clearing. */
        final boolean outerWall;

        Build(WorldGenLevel level, ChunkGenerator gen, RoadNetwork net, WardLine line, ChunkPos chunk, boolean outerWall) {
            this.outerWall = outerWall;
            this.level = level;
            this.gen = gen;
            this.net = net;
            this.line = line;
            this.st = stretches(line);
            this.x0 = chunk.getMinBlockX();
            this.z0 = chunk.getMinBlockZ();
            this.box = new BoundingBox(x0, level.getMinY(), z0, x0 + 15, level.getMaxY(), z0 + 15);
            this.road = Trails.cover(net, box, 1.0);
            this.roadTight = Trails.cover(net, box, 0.0);
            this.gates = WardGates.near(net, line, x0, z0, x0 + 15, z0 + 15);
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++)
                    structures[(dx + 1) * 3 + dz + 1] = level.getChunk(chunk.x() + dx, chunk.z() + dz).getAllReferences().keySet().stream()
                            .anyMatch(s -> s.step() == GenerationStep.Decoration.SURFACE_STRUCTURES);
            this.fisher = FisherLanding.centre(level.getLevel());
        }

        /** Whether a structure (any chunk within 8 blocks), the Capital or the Fisherman's Landing claims x,z. */
        boolean yields(int x, int z) {
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    if (!structures[(dx + 1) * 3 + dz + 1]) continue;
                    int cx = x0 + dx * 16, cz = z0 + dz * 16;
                    if (x >= cx - 8 && x <= cx + 23 && z >= cz - 8 && z <= cz + 23) return true;
                }
            if (fisher != null && Math.hypot(x - fisher.getX(), z - fisher.getZ()) < 48) return true;
            return net.nearCapital(x, z, 64);
        }

        void run() {
            double[] at = new double[4];
            for (int x = x0; x < x0 + 16; x++)
                for (int z = z0; z < z0 + 16; z++) {
                    double d = line.nearest(x + 0.5, z + 0.5, at);
                    if (d > RUBBLE + 4) continue;
                    double o = line.inside(x + 0.5, z + 0.5) ? -d : d;
                    column(x, z, o, at[0], at[1], at[2]);
                }
            for (double t : line.towers()) {
                double[] p = line.point(t);
                if (p[0] + 6 >= x0 && p[0] - 6 <= x0 + 15 && p[1] + 6 >= z0 && p[1] - 6 <= z0 + 15) tower(t, p[0], p[1]);
            }
            for (WardGates.Gate g : gates) if (g.main() && !g.bridged()) gatehouse(g);
            for (long[] t : trees) throughWall((int) t[0], (int) t[1], (int) t[2], (int) t[3], t[4], t[5] == 1);
        }

        final List<long[]> trees = new ArrayList<>();

        /** A tree in the wall's line: the wall stands round its trunk; where no tree will grow, the wall closes over the spot. */
        void throughWall(int x, int z, int g, int h, long hash, boolean crown) {
            String kind = TREES[(int) ((hash >>> 44) % TREES.length)];
            var f = level.registryAccess().lookupOrThrow(Registries.PLACED_FEATURE).getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, kind));
            BlockPos at = new BlockPos(x, g, z);
            if (f != null && level.getBlockState(at.below()).is(BlockTags.DIRT) && f.place(level, gen, RandomSource.create(hash), at)
                    && level.getBlockState(at).is(BlockTags.LOGS)) {
                set(level, at.below(), Blocks.ROOTED_DIRT.defaultBlockState());
                return;
            }
            wall(x, z, g, h, hash, crown);
        }

        // ---- the wall itself ----

        /** What a gate or tower near arc s does to the wall: the s of the nearest gap (trail) or claim, else NaN. */
        boolean claimed(int x, int z, double s) {
            for (double t : line.towers()) {
                if (line.gap(s, t) > 8) continue;
                double[] p = line.point(t);
                if (Math.hypot(x + 0.5 - p[0], z + 0.5 - p[1]) < TOWER_R + 0.5 && towerStands(t, p)) return true;
            }
            for (WardGates.Gate g : gates) {
                if (!g.main() || g.bridged()) continue;
                double u = (x + 0.5 - g.x()) * g.dx() + (z + 0.5 - g.z()) * g.dz(), v = -(x + 0.5 - g.x()) * g.dz() + (z + 0.5 - g.z()) * g.dx();
                if (Math.abs(u) <= PIER_U + 0.5 && Math.abs(v) <= g.half() + 1.5 + PIER_V + 0.5) return true;
            }
            return false;
        }

        void column(int x, int z, double o, double s, double tx, double tz) {
            if (road.at(x, z) || claimed(x, z, s)) return;
            int i = st.at(s), thick = st.thick[i];
            int h = height(line, st, s);
            // a trail's gap: gone in the middle, crumbling up on both sides
            double gap = Double.MAX_VALUE;
            for (WardGates.Gate g : gates) if (!g.main() || g.bridged()) gap = Math.min(gap, line.gap(s, g.s()));
            if (gap < Double.MAX_VALUE) h = Math.min(h, (int) Math.floor(gap - 3));
            // the wall runs up into a gatehouse's piers at full height, then crumbles down to its stretch's own
            boolean intoGate = false;
            for (WardGates.Gate g : gates) {
                if (!g.main() || g.bridged()) continue;
                double past = line.gap(s, g.s()) - (g.half() + 1.5 + PIER_V);
                int lift = past < 12 ? 5 - (int) Math.floor(Math.max(0, past - 3) / 1.5) : -1;
                if (lift > h) {
                    h = lift;
                    intoGate = lift == 5;
                }
            }
            boolean yield = yields(x, z);
            if (yield) h = Math.min(h, 0);
            BlockPos ground = PeopleFeatures.ground(level, x, z);
            int g = ground.getY();
            if (!level.getFluidState(ground).isEmpty() || !level.getFluidState(ground.below()).isEmpty()) return; // no wall in water
            BlockState under = level.getBlockState(ground.below());
            if (!natural(under) && !under.is(BlockTags.LOGS) && !isWall(under)) return; // on a road's bank, a build: leave it
            double half = thick / 2.0, a = Math.abs(o);
            long hash = Trails.mix(((long) x << 32) ^ (z & 0xFFFFFFFFL) ^ line.seed);
            if (a < half) {
                // steep ground: the wall only stands in pieces (compare the ground a block either way along the line)
                int up = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x + (int) Math.signum(Math.round(tx * 2)), z + (int) Math.signum(Math.round(tz * 2)));
                int down = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x - (int) Math.signum(Math.round(tx * 2)), z - (int) Math.signum(Math.round(tz * 2)));
                if (Math.abs(up - down) >= 3) h = (hash & 3) == 0 ? Math.min(h, 2) : Math.min(h, 0);
                boolean crown = (st.decay[i] == Decay.STANDING && h == st.height[i] || intoGate) && !yield;
                if (st.decay[i] == Decay.STANDING && h >= 3 && !intoGate && (hash >>> 4) % 3 == 0) h--; // a jagged top
                crown &= h >= 4;
                // now and then a tree that grew up through the wall (the wood's own trees are kept off it: Verge)
                if (h >= 2 && a < 0.5 && !yield && !intoGate && gap > 20 && (hash >>> 36) % TREE_EVERY == 0) {
                    trees.add(new long[] {x, z, g, h, hash, crown ? 1 : 0});
                    return;
                }
                wall(x, z, g, h, hash, crown);
            } else if (a < half + 1.6) {
                foot(x, z, g, h, hash);
            }
            if (a >= half && a < half + RUBBLE && !yield) rubble(x, z, g, a - half, h, gap, hash);
        }

        /** A wall column h high over ground g (0: foundation flush with the ground, below 0: gone), with its footing. */
        void wall(int x, int z, int g, int h, long hash, boolean crown) {
            if (h < 0) {
                if (hash % 29 == 0) set(level, new BlockPos(x, g - 1, z), stone(x, g - 1, z, g, 40)); // a lone stone in the grass
                return;
            }
            for (int y = g - 2; y < g + Math.max(h, 0); y++) {
                BlockPos p = new BlockPos(x, y, z);
                if (y >= g && !free(level.getBlockState(p))) continue; // a trunk: the wall goes round it
                // now and then a name or a mark scratched at eye height (WardMemories: right-click reads it)
                boolean carved = y == g + 1 && h >= 3 && (hash >>> 20) % 200 == 0;
                set(level, p, carved ? com.mechanical.people.WardMemories.CARVED_STONE_BRICKS.get().defaultBlockState() : stone(x, y, z, g, 0));
            }
            if (h == 0) return;
            BlockPos top = new BlockPos(x, g + h, z);
            BlockState above = level.getBlockState(top);
            if (!free(above)) return;
            if (crown) set(level, top, Blocks.STONE_BRICK_SLAB.defaultBlockState());
            else if ((hash >>> 12) % 5 == 0) set(level, top, Blocks.MOSS_CARPET.defaultBlockState());
            else if (h <= 3 && (hash >>> 12) % 5 == 1)
                set(level, top, Blocks.MOSSY_COBBLESTONE_SLAB.defaultBlockState());
            else if (!above.isAir() && !above.canSurvive(level, top)) set(level, top, AIR);
            clearPlantsAbove(top.above());
            // vines down the north face (the shadow side in a forest seen from the road... and a fixed rule keeps chunks agreeing)
            if (h >= 2 && (hash >>> 16) % 3 == 0 && z - 1 >= z0) {
                int len = 1 + (int) ((hash >>> 20) % Math.min(h, 4));
                for (int k = 0; k < len; k++) {
                    BlockPos v = new BlockPos(x, g + h - 1 - k, z - 1);
                    if (!level.getBlockState(v).isAir() || !isWall(level.getBlockState(v.south()))) break;
                    set(level, v, Blocks.VINE.defaultBlockState().setValue(VineBlock.SOUTH, true));
                }
            }
        }

        /** Beside the wall: ferns and grass at its foot. */
        void foot(int x, int z, int g, int h, long hash) {
            if (h < 1) return;
            BlockPos p = new BlockPos(x, g, z);
            if (!level.getBlockState(p).isAir() || !level.getBlockState(p.below()).is(BlockTags.SUBSTRATE_OVERWORLD)) return;
            int roll = (int) ((hash >>> 24) % 10);
            if (roll < 3) set(level, p, Blocks.FERN.defaultBlockState());
            else if (roll < 5) set(level, p, Blocks.SHORT_GRASS.defaultBlockState());
            else if (roll < 6) set(level, p, Blocks.MOSS_CARPET.defaultBlockState());
        }

        /** Fallen stones 1 to RUBBLE blocks out from the wall's face: thick by half-fallen stretches and gaps, a few elsewhere. */
        void rubble(int x, int z, int g, double out, int h, double gap, long hash) {
            double chance = gap < 9 ? 0.4 : h >= 1 && h <= 3 ? 0.3 : h >= 4 ? 0.07 : h == 0 ? 0.04 : 0.02;
            chance *= 1 - out / RUBBLE;
            if (((hash >>> 32) & 1023) / 1024.0 >= chance) return;
            BlockPos p = new BlockPos(x, g, z);
            BlockState here = level.getBlockState(p), below = level.getBlockState(p.below());
            if (!(here.isAir() || here.canBeReplaced() && here.getFluidState().isEmpty()) || !natural(below)) return;
            int kind = (int) ((hash >>> 44) % 10);
            if (kind < 3) { // sunk into the ground
                set(level, p.below(), stone(x, g - 1, z, g, 30));
                if (!here.isAir()) set(level, p, AIR);
                return;
            }
            BlockState s = switch (kind) {
                case 3, 4 -> Blocks.MOSSY_COBBLESTONE.defaultBlockState();
                case 5 -> Blocks.COBBLESTONE.defaultBlockState();
                case 6 -> Blocks.MOSSY_STONE_BRICK_SLAB.defaultBlockState();
                case 7 -> Blocks.COBBLESTONE_SLAB.defaultBlockState();
                case 8 -> Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.from2DDataValue((int) (hash >>> 50) & 3))
                        .setValue(StairBlock.HALF, (hash >>> 53 & 1) == 0 ? Half.BOTTOM : Half.TOP); // lying wrong
                default -> Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
            };
            set(level, p, s);
            clearPlantsAbove(p.above());
        }

        // ---- watch towers ----

        /** A tower stands unless its middle is in water, on a road or claimed by a structure. */
        final Map<Double, Boolean> stands = new java.util.HashMap<>();

        boolean towerStands(double t, double[] p) {
            return stands.computeIfAbsent(t, k -> towerStandsNow(p));
        }

        private boolean towerStandsNow(double[] p) {
            int cx = (int) Math.floor(p[0]), cz = (int) Math.floor(p[1]);
            if (gen.getBaseHeight(cx, cz, Heightmap.Types.WORLD_SURFACE_WG, level, level.getLevel().getChunkSource().randomState())
                    > gen.getBaseHeight(cx, cz, Heightmap.Types.OCEAN_FLOOR_WG, level, level.getLevel().getChunkSource().randomState())) return false;
            for (int dx = -5; dx <= 5; dx += 5)
                for (int dz = -5; dz <= 5; dz += 5) if (road.at(cx + dx, cz + dz)) return false;
            // the structure test of the middle's own chunk (reachable from every chunk the tower touches)
            var refs = level.getChunk(cx >> 4, cz >> 4).getAllReferences();
            if (refs.keySet().stream().anyMatch(s -> s.step() == GenerationStep.Decoration.SURFACE_STRUCTURES)) return false;
            return !net.nearCapital(cx, cz, 64) && (fisher == null || Math.hypot(cx - fisher.getX(), cz - fisher.getZ()) > 48);
        }

        void tower(double t, double tx, double tz) {
            double[] p = {tx, tz};
            if (!towerStands(t, p)) return;
            long h = Trails.mix(line.seed * 31 + (long) t);
            boolean round = (h & 1) == 0;
            int floors = 1 + (int) ((h >>> 4) % 3), full = 4 * floors + 1;
            int cx = (int) Math.floor(tx), cz = (int) Math.floor(tz);
            int base = gen.getBaseHeight(cx, cz, Heightmap.Types.OCEAN_FLOOR_WG, level, level.getLevel().getChunkSource().randomState());
            // the door faces the wood (towards 0,0); the fallen side is seeded
            double door = Math.atan2(-tz, -tx), fall = ((h >>> 12) % 628) / 100.0;
            BlockPos chest = null;
            if ((h >>> 22) % 10 < 6) {
                double ca = door + Math.PI + ((h >>> 26) % 2 == 0 ? 0.7 : -0.7);
                chest = new BlockPos(cx + (int) Math.round(Math.cos(ca) * 2), base, cz + (int) Math.round(Math.sin(ca) * 2));
            }
            // the Warden's Coffer: against the wall a quarter round from the door, its lid towards the middle
            double ka = door + Math.PI / 2 * ((h >>> 27) % 2 == 0 ? 1 : -1);
            BlockPos coffer = new BlockPos(cx + (int) Math.round(Math.cos(ka) * 2), base, cz + (int) Math.round(Math.sin(ka) * 2));
            if (coffer.equals(chest)) coffer = new BlockPos(cx + (int) Math.round(Math.cos(ka) * 1.4), base, cz + (int) Math.round(Math.sin(ka) * 1.4));
            for (int x = Math.max(x0, cx - 5); x <= Math.min(x0 + 15, cx + 5); x++)
                for (int z = Math.max(z0, cz - 5); z <= Math.min(z0 + 15, cz + 5); z++) {
                    double dx = x + 0.5 - tx, dz = z + 0.5 - tz;
                    double rr = round ? Math.hypot(dx, dz) : Math.max(Math.abs(dx), Math.abs(dz)) * 1.05;
                    if (rr >= TOWER_R) continue;
                    long ch = Trails.mix(h ^ ((long) x << 32) ^ (z & 0xFFFFFFFFL));
                    int ground = PeopleFeatures.ground(level, x, z).getY();
                    boolean shell = rr >= TOWER_R - 1.5;
                    // footing: from the column's own ground (or 2 under the floor) up to the floor
                    for (int y = Math.min(ground, base) - 2; y < base; y++) set(level, new BlockPos(x, y, z), stone(x, y, z, base, 10));
                    if (!shell) {
                        set(level, new BlockPos(x, base - 1, z), floor(ch));
                        for (int y = base; y < base + full; y++) {
                            BlockPos q = new BlockPos(x, y, z);
                            if (!level.getBlockState(q).is(BlockTags.LOGS)) set(level, q, AIR);
                        }
                        // the upper floors: half fallen through, slabs along the far side
                        for (int f = 1; f < floors; f++) {
                            double side = Math.cos(Math.atan2(dz, dx) - fall);
                            if (side < -0.1 && (ch >>> (8 + f)) % 4 != 0)
                                set(level, new BlockPos(x, base + 4 * f - 1, z), Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
                        }
                        BlockPos q = new BlockPos(x, base, z);
                        if (q.equals(coffer)) {
                            Direction face = Direction.getApproximateNearest(cx + 0.5 - (x + 0.5), 0, cz + 0.5 - (z + 0.5));
                            set(level, q, WardensLantern.COFFER.get().defaultBlockState().setValue(WardensCoffer.FACING,
                                    face.getAxis().isHorizontal() ? face : Direction.NORTH));
                        } else if (chest != null && q.equals(chest)) {
                            Direction face = Direction.getApproximateNearest(cx + 0.5 - (x + 0.5), 0, cz + 0.5 - (z + 0.5));
                            set(level, q, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, face.getAxis().isHorizontal() ? face : Direction.NORTH));
                            RandomizableContainer.setBlockEntityLootTable(level, RandomSource.create(ch), q, TOWER_LOOT);
                        } else if ((ch >>> 30) % 6 == 0) {
                            set(level, q, (ch >>> 34) % 2 == 0 ? Blocks.COBBLESTONE_SLAB.defaultBlockState() : Blocks.MOSSY_COBBLESTONE.defaultBlockState());
                        } else if ((ch >>> 30) % 6 == 1) {
                            set(level, q, Blocks.GRAVEL.defaultBlockState());
                        }
                        if (floors > 1 && (ch >>> 40) % 5 == 0) set(level, new BlockPos(x, base + 3, z), Blocks.COBWEB.defaultBlockState());
                        continue;
                    }
                    // the shell: full height on the standing side, broken down towards the fallen side
                    double ang = Math.atan2(dz, dx);
                    double broken = Math.max(0, Math.cos(ang - fall));
                    int top = base + full - (int) Math.round(broken * broken * (full - 2)) - (int) ((ch >>> 6) % 2);
                    double dd = Math.abs(Math.atan2(Math.sin(ang - door), Math.cos(ang - door)));
                    boolean doorway = dd < 0.42;
                    for (int y = base; y < top; y++) {
                        BlockPos q = new BlockPos(x, y, z);
                        int k = y - base;
                        boolean slit = !doorway && (k == 2 || k == 6 || k == 10) && Math.abs(Math.sin(2 * ang)) < 0.2;
                        if (doorway && k < 3 || slit) {
                            if (!level.getBlockState(q).is(BlockTags.LOGS)) set(level, q, AIR);
                            continue;
                        }
                        if (level.getBlockState(q).is(BlockTags.LOGS)) continue;
                        set(level, q, stone(x, y, z, base, k == 4 * (k / 4) && k > 0 ? -15 : 0));
                    }
                    BlockPos q = new BlockPos(x, top, z);
                    if (free(level.getBlockState(q))) {
                        if (top >= base + full - 1 && (ch >>> 50) % 2 == 0) set(level, q, Blocks.STONE_BRICK_SLAB.defaultBlockState());
                        else if ((ch >>> 50) % 4 == 1) set(level, q, Blocks.MOSS_CARPET.defaultBlockState());
                        else set(level, q, AIR);
                    }
                    for (int y = top + 1; y < base + full + 2; y++) {
                        BlockPos a = new BlockPos(x, y, z);
                        BlockState s = level.getBlockState(a);
                        if (!s.isAir() && s.canBeReplaced() && s.getFluidState().isEmpty()) set(level, a, AIR);
                    }
                    if (doorway) set(level, new BlockPos(x, base - 1, z), floor(ch));
                }
        }

        BlockState floor(long h) {
            int k = (int) ((h >>> 3) % 6);
            return k < 2 ? Blocks.COBBLESTONE.defaultBlockState() : k < 4 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState()
                    : k == 4 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
        }

        // ---- gatehouses ----

        /**
         * A main road's gatehouse: two thick piers either side of the road and a segmental arch over it (StoneBridge's
         * shape: a half ellipse with stairs and slabs smoothing its underside, a dressed ring, a chiselled keystone, an
         * impost ledge where it springs). Whole, or broken: one half of the arch fell, that side's pier stands just over its
         * springing, and the stones lie heaped at its foot (the keystone on top). The wall runs up into the piers (column).
         */
        void gatehouse(WardGates.Gate gate) {
            long h = Trails.mix(gate.road() * 31 + gate.sample());
            boolean whole = (h >>> 5) % 5 < 3;
            double span = gate.half() + 1.5, outer = span + PIER_V;
            int yr = gate.y();
            double spring = yr + 5, rise = Math.min(3, span * 0.75);
            int crownTop = (int) Math.ceil(spring + rise) + 2, pierTop = crownTop + 1;
            int breakSide = (h >>> 11 & 1) == 0 ? 1 : -1, heapU = (h >>> 19 & 1) == 0 ? 1 : -1;
            int brokenTop = (int) spring + 2 + (int) ((h >>> 9) % 2);
            double breakAt = -0.15 + ((h >>> 13) % 40) / 100.0; // of the span, where the standing half ends
            // the side outside the wall along the road: +1 if going along (dx, dz) leads out
            int outSide = line.inside(gate.x() + gate.dx() * 6, gate.z() + gate.dz() * 6) ? -1 : 1;
            for (int x = x0; x < x0 + 16; x++)
                for (int z = z0; z < z0 + 16; z++) {
                    double u = (x + 0.5 - gate.x()) * gate.dx() + (z + 0.5 - gate.z()) * gate.dz();
                    double v = -(x + 0.5 - gate.x()) * gate.dz() + (z + 0.5 - gate.z()) * gate.dx();
                    double av = Math.abs(v);
                    int side = v >= 0 ? 1 : -1;
                    boolean fallenSide = !whole && side == breakSide;
                    long ch = Trails.mix(h ^ ((long) x << 32) ^ (z & 0xFFFFFFFFL));
                    if (Math.abs(u) <= PIER_U && av >= span && av <= outer) {
                        if (road.at(x, z)) continue;
                        int ground = PeopleFeatures.ground(level, x, z).getY();
                        // a crumbled corner on the outer edge
                        int top = (fallenSide ? brokenTop : pierTop) - (av > outer - 1 && Math.abs(u) > PIER_U - 1 ? 1 + (int) ((ch >>> 7) % 3) : 0);
                        for (int y = Math.min(ground, yr) - 2; y < top; y++) {
                            BlockPos q = new BlockPos(x, y, z);
                            if (!level.getBlockState(q).is(BlockTags.LOGS)) set(level, q, stone(x, y, z, Math.min(ground, yr), -10));
                        }
                        BlockPos q = new BlockPos(x, top, z);
                        if (!fallenSide && free(level.getBlockState(q)) && (ch >>> 14) % 3 != 0) set(level, q, Blocks.STONE_BRICK_SLAB.defaultBlockState());
                        clearPlantsAbove(q.above());
                        continue;
                    }
                    Direction toPier = Direction.getApproximateNearest(-gate.dz() * side, 0, gate.dx() * side);
                    if (Math.abs(u) <= PIER_U && av >= span - 1 && av < span) {
                        // the impost: a ledge out of the pier's face where the arch springs
                        BlockPos q = new BlockPos(x, (int) spring, z);
                        if (free(level.getBlockState(q))) set(level, q, Blocks.STONE_BRICK_STAIRS.defaultBlockState()
                                .setValue(StairBlock.FACING, toPier).setValue(StairBlock.HALF, Half.TOP));
                    }
                    if (Math.abs(u) <= ARCH_U && av < span) {
                        boolean broken = fallenSide && v * breakSide > breakAt * span;
                        if (broken && av < span - 1.2) continue; // fallen: only the springing stays on the pier
                        int top = broken ? (int) spring + 2
                                : crownTop - (fallenSide || !whole && v * breakSide > (breakAt - 0.2) * span ? 1 + (int) ((ch >>> 7) % 2) : 0);
                        arch(x, z, av, span, spring, rise, top, toPier);
                        BlockPos q = new BlockPos(x, top, z);
                        if (whole && free(level.getBlockState(q)) && (ch >>> 14) % 4 == 0) set(level, q, Blocks.MOSSY_STONE_BRICK_SLAB.defaultBlockState());
                        continue;
                    }
                    if (!whole) heap(x, z, u - heapU * (PIER_U + 2), v - breakSide * (span + 1.5), ch);
                    // rusted hinges: an old iron chain stub in the pier's face, by the road
                    if (Math.abs(u) <= 0.5 && av >= span - 1 && av < span && !roadTight.at(x, z)) {
                        Direction.Axis axis = Math.abs(gate.dz()) > Math.abs(gate.dx()) ? Direction.Axis.X : Direction.Axis.Z;
                        for (int y : new int[] {yr + 1, yr + 3}) {
                            BlockPos q = new BlockPos(x, y, z);
                            if (level.getBlockState(q).isAir()) set(level, q, Blocks.IRON_CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis));
                        }
                    }
                    // the Warden's Coffer: inside the wall, at the foot of the standing pier, its lid towards the road
                    double cu = (outerWall ? outSide : -outSide) * (PIER_U + 1), cv = (span + 1) * (whole ? 1 : -breakSide);
                    if (Math.abs(u - cu) < 0.5 && Math.abs(v - cv) < 0.5) coffer(x, z, Direction.getApproximateNearest(gate.dz() * Math.signum(cv), 0, -gate.dx() * Math.signum(cv)));
                    // the milestone: beside the road, a little outside the wall
                    double mu = outSide * 7, mv = span + 1.5;
                    if (Math.abs(u - mu) < 0.5 && Math.abs(v - mv) < 0.5) milestone(x, z, gate, outSide);
                }
        }

        /**
         * One column of the arch av from the road's middle: open under the half ellipse spring + rise (StoneBridge.body's
         * quarters: a top slab, an upside-down stair towards the pier or a full block as the underside passes), then a ring
         * of dressed stone with the keystone in the middle, then rough stone up to top.
         */
        void arch(int x, int z, double av, double span, double spring, double rise, int top, Direction toPier) {
            java.util.function.DoubleUnaryOperator under = a -> spring + rise * Math.sqrt(Math.max(0, 1 - (a / span) * (a / span)));
            double centre = under.applyAsDouble(av), low = under.applyAsDouble(Math.min(span, av + 0.25)), high = under.applyAsDouble(Math.max(0, av - 0.25));
            boolean first = true;
            for (int y = (int) Math.floor(spring); y < top; y++) {
                if (y + 0.75 <= centre) continue;
                BlockPos q = new BlockPos(x, y, z);
                BlockState here = level.getBlockState(q);
                if (!free(here) && !isWall(here)) continue;
                boolean ring = y < centre + 1.15;
                long r = Trails.mix(((long) x * 31 + y) * 31 + z ^ line.seed);
                BlockState s;
                if (ring && av < 0.5 && !first) s = Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
                else if (ring) s = (r & 7) < 5 ? Blocks.STONE_BRICKS.defaultBlockState() : (r & 7) < 7 ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState()
                        : Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
                else s = stone(x, y, z, (int) spring, -20);
                if (first && y + 0.25 <= high) {
                    boolean mossy = (r >>> 8) % 4 == 0;
                    s = y + 0.25 > low
                            ? (mossy ? Blocks.MOSSY_STONE_BRICK_STAIRS : Blocks.STONE_BRICK_STAIRS).defaultBlockState()
                                    .setValue(StairBlock.FACING, toPier).setValue(StairBlock.HALF, Half.TOP)
                            : (mossy ? Blocks.MOSSY_STONE_BRICK_SLAB : Blocks.STONE_BRICK_SLAB).defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
                }
                first = false;
                set(level, q, s);
            }
        }

        /** A Warden's Coffer on the ground at x,z, facing {@code face} (off the road, on dry natural ground). */
        void coffer(int x, int z, Direction face) {
            if (road.at(x, z)) return;
            BlockPos g = PeopleFeatures.ground(level, x, z);
            if (!level.getFluidState(g).isEmpty() || !free(level.getBlockState(g))) return;
            set(level, g, WardensLantern.COFFER.get().defaultBlockState().setValue(WardensCoffer.FACING, face));
            clearPlantsAbove(g.above());
        }

        /** The fallen half arch: a heap of its stones (hu, hv from the heap's middle) at the broken pier's foot, the keystone on top. */
        void heap(int x, int z, double hu, double hv, long ch) {
            double r = Math.hypot(hu, hv * 1.3);
            if (r > 2.7 || road.at(x, z)) return;
            int layers = r < 0.9 ? 3 : r < 1.8 ? 2 : (ch >>> 21) % 3 == 0 ? 0 : 1;
            BlockPos g = PeopleFeatures.ground(level, x, z);
            if (!level.getFluidState(g).isEmpty() || !natural(level.getBlockState(g.below()))) return;
            for (int k = 0; k < layers; k++) {
                BlockPos q = g.above(k);
                if (!free(level.getBlockState(q))) return;
                boolean last = k == layers - 1;
                BlockState s = stone(x, q.getY(), z, g.getY(), -5);
                if (last && r < 0.9) s = Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
                else if (last && (ch >>> 24) % 3 == 0) s = Blocks.STONE_BRICK_STAIRS.defaultBlockState()
                        .setValue(StairBlock.FACING, Direction.from2DDataValue((int) (ch >>> 26) & 3))
                        .setValue(StairBlock.HALF, (ch >>> 28 & 1) == 0 ? Half.BOTTOM : Half.TOP);
                else if (last && (ch >>> 24) % 3 == 1) s = Blocks.MOSSY_STONE_BRICK_SLAB.defaultBlockState();
                set(level, q, s);
            }
            clearPlantsAbove(g.above(layers));
        }

        /** A worn stone by the road at the gate: "The Warded Wood" on the face towards the wall, "Ealdmark" on the outer face. */
        void milestone(int x, int z, WardGates.Gate gate, int outSide) {
            if (road.at(x, z)) return;
            BlockPos g = PeopleFeatures.ground(level, x, z);
            if (!level.getFluidState(g).isEmpty() || !natural(level.getBlockState(g.below()))) return;
            set(level, g.below(), Blocks.COBBLESTONE.defaultBlockState());
            set(level, g, Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
            set(level, g.above(), Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
            set(level, g.above(2), Blocks.MOSSY_STONE_BRICK_SLAB.defaultBlockState());
            Direction out = Direction.getApproximateNearest(gate.dx() * outSide, 0, gate.dz() * outSide);
            if (!out.getAxis().isHorizontal()) out = Direction.NORTH;
            sign(g.above().relative(out.getOpposite()), out.getOpposite(), outerWall ? "place.mechanical.wardens_clearing" : "place.mechanical.warded_wood");
            sign(g.above().relative(out), out, "place.mechanical.ealdmark");
        }

        void sign(BlockPos p, Direction facing, String key) {
            if (p.getX() < x0 || p.getX() > x0 + 15 || p.getZ() < z0 || p.getZ() > z0 + 15 || !free(level.getBlockState(p))) return;
            set(level, p, Blocks.SPRUCE_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, facing));
            if (!(level.getBlockEntity(p) instanceof SignBlockEntity sign)) return;
            var empty = CommonComponents.EMPTY;
            List<Component> m = List.of(empty, Component.translatable(key), empty, empty);
            var text = new SignText(m, m, DyeColor.BLACK, false);
            // loaded as if saved, not set: setText sends a block update, and a sign placed by worldgen has no level yet (Medieval.writeSigns)
            var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            var tag = new CompoundTag();
            tag.put("front_text", SignText.CODEC.encodeStart(ops, text).getOrThrow());
            tag.putBoolean("is_waxed", true);
            sign.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
            sign.setChanged();
        }

        // ---- shared ----

        /** A wall stone at x,y,z: more moss low down (ground g) and in shade, bias moves the share (negative: more dressed). */
        BlockState stone(int x, int y, int z, int g, int bias) {
            int roll = (int) (Trails.mix(((long) x * 31 + y) * 31 + z ^ line.seed) >>> 40) % 100;
            int moss = Math.clamp(22 + (y < g + 2 ? 20 : 0) + bias, 0, 70);
            Block b = roll < moss / 2 ? Blocks.MOSSY_STONE_BRICKS : roll < moss ? Blocks.MOSSY_COBBLESTONE : roll < moss + 38 ? Blocks.STONE_BRICKS
                    : roll < moss + 54 ? Blocks.CRACKED_STONE_BRICKS : Blocks.COBBLESTONE;
            return b.defaultBlockState();
        }

        /** Takes plants left standing on nothing (the top of a double plant whose foot became wall) off. */
        void clearPlantsAbove(BlockPos p) {
            for (int k = 0; k < 2; k++, p = p.above()) {
                BlockState s = level.getBlockState(p);
                if (s.isAir() || s.canSurvive(level, p) || !s.canBeReplaced()) return;
                set(level, p, AIR);
            }
        }
    }

    /**
     * The worn verge along the wall (placement filter "mechanical:ward_verge" on the forests' tree features): no tree roots
     * within 2 blocks of the line, and fewer out to 5, so the wall shows from a few blocks off. Trees in the wall itself
     * are the wall's own (throughWall).
     */
    public record Verge() implements net.minecraft.world.level.levelgen.placement.PlacementFilter {
        public static final MapCodec<Verge> CODEC = MapCodec.unit(Verge::new);

        @Override
        public boolean shouldPlace(net.minecraft.world.level.levelgen.placement.PlacementContext context, RandomSource random, BlockPos pos) {
            double r = Math.hypot(pos.getX(), pos.getZ());
            if (r < WardLine.MIN - 10 || r > WardLine.MAX + WardensClearing.WIDEST + 10) return true;
            WardLine line = WardLine.ready(context.getLevel());
            if (line == null) return true;
            double d = Math.min(Math.abs(line.distance(pos.getX() + 0.5, pos.getZ() + 0.5)),
                    Math.abs(line.outer().distance(pos.getX() + 0.5, pos.getZ() + 0.5)));
            return d >= 5 || d >= 2 && random.nextDouble() < (d - 2) / 3;
        }

        @Override
        public MapCodec<Verge> codec() {
            return CODEC;
        }
    }

    /** Air, plants, leaves and snow: what a wall stone may replace (a trunk stays). */
    static boolean free(BlockState s) {
        return s.isAir() || s.is(BlockTags.LEAVES) || s.canBeReplaced() && s.getFluidState().isEmpty();
    }

    /** The wall's stones (for the tower test and rubble checks). */
    static boolean isWall(BlockState s) {
        return s.is(Blocks.STONE_BRICKS) || s.is(com.mechanical.people.WardMemories.CARVED_STONE_BRICKS.get()) || s.is(Blocks.MOSSY_STONE_BRICKS) || s.is(Blocks.CRACKED_STONE_BRICKS) || s.is(Blocks.COBBLESTONE)
                || s.is(Blocks.MOSSY_COBBLESTONE);
    }

    /** Whether pos stands inside a ruined watch tower (on its floor): The Watch That Failed. */
    public static boolean inTower(ServerLevel level, BlockPos pos) {
        WardLine line = WardLine.ready(level);
        if (line == null) return false;
        double[] at = new double[4];
        if (line.nearest(pos.getX() + 0.5, pos.getZ() + 0.5, at) > TOWER_R) return false;
        for (double t : line.towers()) {
            if (line.gap(at[0], t) > 8) continue;
            double[] p = line.point(t);
            if (Math.hypot(pos.getX() + 0.5 - p[0], pos.getZ() + 0.5 - p[1]) < TOWER_R - 1.5) {
                BlockState below = level.getBlockState(pos.below());
                return isWall(below) || below.is(Blocks.GRAVEL) || below.is(Blocks.COBBLESTONE_SLAB);
            }
        }
        return false;
    }
}
