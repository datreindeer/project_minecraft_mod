package com.mechanical.worldgen;

import java.util.List;
import java.util.Optional;

import com.mechanical.Mechanical;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * The Meteor Crater (docs/wizard-quest-plan.md, step 2): a bowl blasted into open land, its floor streaked with Impactite
 * (glassy fused stone), a raised jagged rim, ejecta rays and thrown rocks round it, and a half-buried Meteorite in the middle.
 * The Meteorite drops Starfall Shards, and only to a steel pickaxe or better (#minecraft:needs_diamond_tool: the steel
 * tools' tier). Find one with /locate structure mechanical:meteor_crater. Placement (rarity, biomes, kept away from
 * villages and towns) is data from scripts/gen_meteor_crater.py; the crater is drawn column by column from its centre,
 * radius and seed alone, so every chunk draws its own slice of the same crater.
 */
public final class MeteorCrater extends Structure {
    public static final MapCodec<MeteorCrater> CODEC = simpleCodec(MeteorCrater::new);
    public static final StructureType<MeteorCrater> TYPE = () -> CODEC;
    public static final StructurePieceType.ContextlessType PIECE = Piece::new;
    public static final ResourceKey<Structure> KEY = ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "meteor_crater"));
    /** Other structures a crater keeps this many chunks away from (towns and vanilla villages: the set's exclusion zone). */
    private static final int KEEP_AWAY = 10;
    private static final List<String> OTHERS = List.of("tribe_village", "ancient_oak", "elkwight_ruin");

    /** The fallen star: dark fused iron-flecked stone with faint glowing specks. Needs a steel pickaxe; drops 1-2 Starfall Shards. */
    public static final DeferredBlock<Block> METEORITE = Mechanical.BLOCKS.registerSimpleBlock("meteorite", p -> p
            .mapColor(MapColor.COLOR_BLACK).strength(6.0F, 12.0F).requiresCorrectToolForDrops().sound(SoundType.ANCIENT_DEBRIS)
            .lightLevel(s -> 4));
    /** Rock the impact melted to a black-green glass: the crater floor's streaks and the rim. */
    public static final DeferredBlock<Block> IMPACTITE = Mechanical.BLOCKS.registerSimpleBlock("impactite", p -> p
            .mapColor(MapColor.TERRACOTTA_BLACK).strength(2.5F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.TUFF));

    public MeteorCrater(StructureSettings settings) {
        super(settings);
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }

    public static void init() {}

    @EventBusSubscriber(modid = Mechanical.MODID)
    static final class Registration {
        @SubscribeEvent
        static void register(RegisterEvent event) {
            Identifier id = Identifier.fromNamespaceAndPath(Mechanical.MODID, "meteor_crater");
            event.register(Registries.STRUCTURE_TYPE, id, () -> TYPE);
            event.register(Registries.STRUCTURE_PIECE, id, () -> PIECE);
        }
    }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (!context.couldValidBiomeExistOnTopOfChunkCenter()) return Optional.empty();
        ChunkPos chunk = context.chunkPos();
        int x = chunk.getMiddleBlockX(), z = chunk.getMiddleBlockZ();
        if (Math.abs(x) < 400 && Math.abs(z) < 400) return Optional.empty(); // clear of the world spawn monument
        ChunkGenerator gen = context.chunkGenerator();
        int g = gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
        if (g < 68) return Optional.empty(); // the bowl stays above the sea
        int radius = 7 + context.random().nextInt(6);
        // dry, fairly level land under the bowl and the rim, gentler slopes allowed under the ejecta
        for (int i = 0; i < 28; i++) {
            boolean inner = i < 16;
            double a = i * Math.PI * 2 / (inner ? 16 : 12), r = radius * (inner ? 1.3 : 2.2);
            int px = x + (int) (Math.cos(a) * r), pz = z + (int) (Math.sin(a) * r);
            int floor = gen.getBaseHeight(px, pz, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
            int surface = gen.getBaseHeight(px, pz, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
            if (floor != surface || Math.abs(floor - g) > (inner ? 4 : 6)) return Optional.empty();
        }
        if (nearOther(context, chunk)) return Optional.empty();
        long seed = context.random().nextLong();
        BlockPos centre = new BlockPos(x, g - 1, z);
        return Optional.of(new GenerationStub(centre, builder -> builder.addPiece(new Piece(seed, centre, radius))));
    }

    /** True when a tribe village, Ancient Oak or Elkwight ruin may stand within {@link #KEEP_AWAY} chunks (a placement spot in a biome it takes). */
    private static boolean nearOther(GenerationContext context, ChunkPos at) {
        var sets = context.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET);
        for (String name : OTHERS) {
            StructureSet set = sets.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, name));
            if (set == null || !(set.placement() instanceof RandomSpreadStructurePlacement p)) continue;
            int s = p.spacing();
            for (int gx = Math.floorDiv(at.x() - KEEP_AWAY, s); gx <= Math.floorDiv(at.x() + KEEP_AWAY, s); gx++)
                for (int gz = Math.floorDiv(at.z() - KEEP_AWAY, s); gz <= Math.floorDiv(at.z() + KEEP_AWAY, s); gz++) {
                    ChunkPos q = p.getPotentialStructureChunk(context.seed(), gx * s, gz * s);
                    if (Math.abs(q.x() - at.x()) > KEEP_AWAY || Math.abs(q.z() - at.z()) > KEEP_AWAY) continue;
                    // only a spot whose biome could take it counts (an Ancient Oak spot out on the steppe never grows one)
                    int y = context.chunkGenerator().getBaseHeight(q.getMiddleBlockX(), q.getMiddleBlockZ(), Heightmap.Types.WORLD_SURFACE_WG,
                            context.heightAccessor(), context.randomState()); // the surface biome: at y 64 a cave biome under higher land hid it
                    var biome = context.biomeResolver().getNoiseBiome(QuartPos.fromBlock(q.getMiddleBlockX()), QuartPos.fromBlock(y),
                            QuartPos.fromBlock(q.getMiddleBlockZ()));
                    if (set.structures().stream().anyMatch(e -> e.structure().value().biomes().contains(biome))) return true;
                }
        }
        return false;
    }

    // ------------------------------------------------------------------ the piece

    public static final class Piece extends StructurePiece {
        private final long seed;
        /** The middle of the crater at the old ground level (the top solid block). */
        private final BlockPos centre;
        private final int radius;

        public Piece(long seed, BlockPos centre, int radius) {
            super(PIECE, 0, box(centre, radius));
            this.seed = seed;
            this.centre = centre;
            this.radius = radius;
        }

        Piece(CompoundTag tag) {
            super(PIECE, tag);
            seed = tag.getLongOr("seed", 0);
            centre = BlockPos.of(tag.getLongOr("centre", 0));
            radius = tag.getIntOr("radius", 9);
        }

        private static BoundingBox box(BlockPos c, int radius) {
            int reach = (int) Math.ceil(radius * Shape.REACH * 1.2) + 2;
            return new BoundingBox(c.getX() - reach, c.getY() - radius - 4, c.getZ() - reach, c.getX() + reach, c.getY() + 24, c.getZ() + reach);
        }

        public BlockPos centre() {
            return centre;
        }

        public int radius() {
            return radius;
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putLong("seed", seed);
            tag.putLong("centre", centre.asLong());
            tag.putInt("radius", radius);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                BoundingBox box, ChunkPos chunkPos, BlockPos referencePos) {
            new Shape(seed, centre, radius).draw(level, box);
        }
    }

    // ------------------------------------------------------------------ the shape

    /** The crater as a function of x, z: a pure function of seed, centre and radius, so chunk slices line up. */
    public static final class Shape {
        /** Ejecta rays reach this many radii out; the blanket round the rim about 1.9. */
        static final double REACH = 2.7;
        private final long seed;
        private final BlockPos c;
        private final int radius, depth;
        private final double rim;
        private final double[] phase = new double[3], rays;
        /** The meteorite: offset from the centre and its half sizes. */
        private final double mx, mz, rx, ry, rz;

        public Shape(long seed, BlockPos centre, int radius) {
            this.seed = seed;
            this.c = centre;
            this.radius = radius;
            RandomSource r = RandomSource.create(seed);
            depth = Math.round(radius * 0.42F) + 1;
            rim = 1.0 + radius * 0.05;
            for (int i = 0; i < 3; i++) phase[i] = r.nextDouble() * Math.PI * 2;
            rays = new double[5 + r.nextInt(4)];
            for (int i = 0; i < rays.length; i++) rays[i] = (i + r.nextDouble() * 0.6) * Math.PI * 2 / rays.length;
            mx = (r.nextDouble() - 0.5) * 1.2;
            mz = (r.nextDouble() - 0.5) * 1.2;
            rx = 1.55 + r.nextDouble() * 0.25;
            rz = 1.55 + r.nextDouble() * 0.25;
            ry = 1.3 + r.nextDouble() * 0.15;
        }

        /** Distance from the centre in crater radii, the rim wobbling round so it is never a clean circle. */
        double t(int x, int z) {
            double dx = x - c.getX(), dz = z - c.getZ(), a = Math.atan2(dz, dx);
            double wobble = 1 + 0.09 * Math.sin(3 * a + phase[0]) + 0.06 * Math.sin(5 * a + phase[1]) + 0.035 * Math.sin(9 * a + phase[2]);
            return Math.sqrt(dx * dx + dz * dz) / (radius * wobble);
        }

        /** How strongly (0..1) x, z lies on one of the ejecta rays. */
        double ray(int x, int z) {
            double a = Math.atan2(z - c.getZ(), x - c.getX()), best = 0;
            for (double r : rays) {
                double d = Math.abs(Mth.wrapDegrees(Math.toDegrees(a - r)));
                best = Math.max(best, 1 - d / 9);
            }
            return best;
        }

        /** The new surface height relative to the ground, by crater radii: the bowl, a low lip, falling smoothly to nothing. */
        double profile(double t) {
            if (t < 1) return -depth + (depth + rim) * Math.pow(t, 2.3);
            double f = Mth.clamp((t - 1) / 0.45, 0, 1);
            return rim * (1 - f * f * (3 - 2 * f));
        }

        /** 0..1, the same for the same column and salt. */
        double hash(int x, int z, int salt) {
            long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL) ^ (salt * 0x165667B19E3779F9L);
            h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
            h = (h ^ (h >>> 29)) * 0x94D049BB133111EBL;
            return ((h ^ (h >>> 32)) >>> 11) / (double) (1L << 53);
        }

        /** Coarse value noise, 0..1, in cells of {@code cell} blocks: patches rather than salt and pepper. */
        double patch(int x, int z, int cell, int salt) {
            int cx = Math.floorDiv(x, cell), cz = Math.floorDiv(z, cell);
            double fx = (x - cx * cell) / (double) cell, fz = (z - cz * cell) / (double) cell;
            fx = fx * fx * (3 - 2 * fx);
            fz = fz * fz * (3 - 2 * fz);
            double a = Mth.lerp(fx, hash(cx, cz, salt), hash(cx + 1, cz, salt)), b = Mth.lerp(fx, hash(cx, cz + 1, salt), hash(cx + 1, cz + 1, salt));
            return Mth.lerp(fz, a, b);
        }

        /** Inside the meteorite (value below 1): a lumpy ellipsoid centred on the floor's surface, so half of it stands out. */
        double meteorite(int x, int y, int z) {
            double fy = c.getY() - depth + 1;
            double dx = (x + 0.5 - (c.getX() + 0.5 + mx)) / rx, dy = (y + 0.5 - fy) / ry, dz = (z + 0.5 - (c.getZ() + 0.5 + mz)) / rz;
            return Math.sqrt(dx * dx + dy * dy + dz * dz) - (hash(x * 3 + y, z * 5 - y, 77) - 0.5) * 0.3;
        }

        public BlockPos meteoriteCentre() {
            return BlockPos.containing(c.getX() + 0.5 + mx, c.getY() - depth, c.getZ() + 0.5 + mz);
        }

        void draw(WorldGenLevel level, BoundingBox box) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            int top = c.getY() + 22, bottom = c.getY() - radius - 3;
            for (int x = box.minX(); x <= box.maxX(); x++)
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    double t = t(x, z), ray = ray(x, z);
                    if (t > REACH) continue;
                    if (t < 1.6) clearPlants(level, p, x, z, top, bottom, t);
                    int ground = ground(level, p, x, z, top, bottom);
                    if (ground == Integer.MIN_VALUE) continue;
                    if (!level.getBlockState(p.set(x, ground + 1, z)).getFluidState().isEmpty()) continue; // a pond in the ejecta: left alone
                    column(level, p, x, z, t, ray, ground);
                }
        }

        /** The top natural solid block of the column (no plants, logs or leaves), or MIN_VALUE when there is none in range. */
        private static int ground(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, int top, int bottom) {
            for (int y = top; y >= bottom; y--) {
                BlockState s = level.getBlockState(p.set(x, y, z));
                if (s.isAir() || s.canBeReplaced() || s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || !s.getFluidState().isEmpty() && !s.isSolid()) continue;
                if (s.isSolid()) return y;
            }
            return Integer.MIN_VALUE;
        }

        /** Trees, bushes and grass blown flat round the bowl (trees reaching in from outside lose what hangs over it). */
        private static void clearPlants(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, int top, int bottom, double t) {
            for (int y = top; y >= bottom; y--) {
                BlockState s = level.getBlockState(p.set(x, y, z));
                if (s.isAir()) continue;
                boolean leaf = s.getBlock() instanceof LeavesBlock ? !s.getValue(LeavesBlock.PERSISTENT) : s.is(BlockTags.LEAVES);
                boolean plant = s.canBeReplaced() && s.getFluidState().isEmpty() || s.is(BlockTags.SAPLINGS) || s.is(BlockTags.FLOWERS);
                if ((leaf || s.is(BlockTags.LOGS)) && t < 1.4 || plant) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                else if (s.isSolid() && !s.is(BlockTags.LOGS)) return;
            }
        }

        private void column(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, double t, double ray, int ground) {
            BlockState native_ = level.getBlockState(p.set(x, ground, z));
            int cy = c.getY();
            if (t < 1.9) {
                double h = profile(t);
                // the bowl is cut level from the centre's height; out from the rim it follows the land as it is, except
                // where the land drops into a hole (a cave mouth): that is filled up to the crater's level and closed
                int base = ground < cy - 5 && t < 1.6 ? cy : ground; // the ground under the crater varies by 4-6 at most, so lower is a hole
                double blend = Mth.clamp((t - 0.75) / 0.25, 0, 1);
                int target = (int) Math.floor(Mth.lerp(blend, cy + h, base + h) + 0.5);
                if (t >= 1 && target < base) target = base;
                for (int y = target + 1; y <= Math.max(ground, target) + 1; y++) set(level, p.set(x, y, z), Blocks.AIR.defaultBlockState());
                for (int y = ground + 1; y <= target; y++) set(level, p.set(x, y, z), fill(x, y, z, t));
                // no cave opens into the bowl or under its lip: hollows just under the new surface are packed shut
                for (int y = target - 1; y >= target - 6; y--) {
                    BlockState below = level.getBlockState(p.set(x, y, z));
                    if (below.isAir() || !below.getFluidState().isEmpty()) set(level, p, t < 0.95 ? Blocks.TUFF.defaultBlockState() : Blocks.DIRT.defaultBlockState());
                }
                // the surface and the blocks under it, deep enough inside the bowl that no step of its walls shows bare old stone
                for (int d = 0, deep = t < 1 ? 5 : 3; d < deep; d++) {
                    BlockState under = level.getBlockState(p.set(x, target - d, z));
                    if (d > 0 && !natural(under) && !under.isAir()) break;
                    BlockState s = surface(x, target - d, z, t, ray, d, native_);
                    if (s != null) set(level, p, s);
                }
                // the meteorite in the middle, with a crust of fused glass round its buried half
                if (t < 0.45)
                    for (int y = target - 3; y <= target + 3; y++) {
                        double m = meteorite(x, y, z);
                        // what lies under the floor is fused into the glass crust: a dozen or so blocks of star, not two dozen
                        if (m < 1 && y >= c.getY() - depth) set(level, p.set(x, y, z), METEORITE.get().defaultBlockState());
                        else if (m < 1.45 && y <= target) set(level, p.set(x, y, z), IMPACTITE.get().defaultBlockState());
                    }
                if (t > 0.15) rubble(level, p, x, z, t, ray, target);
            } else {
                // the rays: tongues of thrown rock reaching out over the land
                if (ray > 0.45 && natural(native_) && patch(x, z, 2, 5) < ray * (REACH - t) / (REACH - 1.9) * 0.85)
                    set(level, p.set(x, ground, z), pick(patch(x, z, 2, 6), Blocks.GRAVEL, Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.TUFF));
                rubble(level, p, x, z, t, ray, ground);
            }
        }

        /** What a raised column is built of: broken grey rock inside the bowl, earth under the lip (its sides look like any bank). */
        private BlockState fill(int x, int y, int z, double t) {
            if (t >= 0.95) return Blocks.DIRT.defaultBlockState();
            return patch(x * 3 + y, z, 2, 8) < 0.7 ? Blocks.TUFF.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
        }

        /**
         * The block at depth d under the new surface, or null to leave it. Materials come in patches a few blocks across,
         * never block by block: a calm grey bowl of shattered rock, green-black glass on the rim, in streaks along the
         * rays and in a scorched ring round the stone, and an earthen blanket of gravel and burnt soil outside.
         */
        private BlockState surface(int x, int y, int z, double t, double ray, int d, BlockState native_) {
            double n = hash(x, z, 10 + d), big = patch(x, z, 3, 11), small = patch(x, z, 2, 12);
            if (d > 0) return t < 0.95 ? fill(x, y, z, t) : null;
            if (t < 0.26) // the fused ring the stone lies in
                return small < 0.72 ? IMPACTITE.get().defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState();
            // glass down the inner wall: streaks along the rays, and patches where the melt pooled
            if (t < 0.92 && (ray > 0.62 && n < 0.85 || t > 0.4 && small < 0.2)) return IMPACTITE.get().defaultBlockState();
            if (t < 0.62) // the floor and lower walls: shattered grey rock
                return big < 0.28 ? Blocks.GRAVEL.defaultBlockState() : small > 0.82 ? Blocks.SMOOTH_BASALT.defaultBlockState() : Blocks.TUFF.defaultBlockState();
            if (t < 0.95) // the upper walls: torn earth, gravel and rock
                return big < 0.45 ? Blocks.COARSE_DIRT.defaultBlockState() : big < 0.72 ? Blocks.GRAVEL.defaultBlockState() : Blocks.TUFF.defaultBlockState();
            if (t < 1.08) // the lip: torn-up earth with grey rock in it
                return big < 0.55 ? Blocks.COARSE_DIRT.defaultBlockState() : big < 0.8 ? Blocks.GRAVEL.defaultBlockState() : Blocks.TUFF.defaultBlockState();
            // outside: patches of burnt soil and gravel feathering out into the old ground (further along the rays)
            double cover = Mth.clamp((1.85 - t) / 0.77, 0, 1) + ray * 0.4;
            if (big < cover * 0.5) return big < cover * 0.25 ? Blocks.GRAVEL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState();
            if (native_.is(Blocks.GRASS_BLOCK) && small < cover * 0.45) return Blocks.COARSE_DIRT.defaultBlockState(); // scorched turf
            return natural(native_) ? native_ : null;
        }

        /** Thrown rocks lying about: loose stones, and here and there a boulder of rim rock. */
        private void rubble(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, double t, double ray, int y) {
            if (!level.getBlockState(p.set(x, y + 1, z)).isAir() || !level.getBlockState(p.set(x, y, z)).isSolid()) return;
            double n = hash(x, z, 20), chance = t < 1 ? 0.03 : 0.06 * (REACH - t) / (REACH - 1) + ray * 0.04;
            if (t > 1.1 && n < chance * 0.12) { // a boulder, now and then two high
                BlockState rock = pick(hash(x, z, 21), IMPACTITE.get(), Blocks.TUFF, IMPACTITE.get(), Blocks.SMOOTH_BASALT);
                set(level, p.set(x, y + 1, z), rock);
                if (hash(x, z, 22) < 0.15 && t < 1.6) set(level, p.set(x, y + 2, z), rock);
            } else if (n < chance) {
                Block loose = pick(hash(x, z, 23), "loose_stone", "loose_coastal_basalt", "loose_stone");
                if (loose != Blocks.AIR) {
                    BlockState s = loose.defaultBlockState();
                    for (var prop : s.getProperties())
                        if (prop.getName().equals("size") && prop instanceof net.minecraft.world.level.block.state.properties.IntegerProperty size)
                            s = s.setValue(size, 1 + (int) (hash(x, z, 24) * 3));
                    set(level, p.set(x, y + 1, z), s);
                }
            }
        }

        /** Natural ground the crater may turn over (not someone's floor, not water). */
        private static boolean natural(BlockState s) {
            return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.GRAVEL)
                    || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE)
                    || s.is(Blocks.CLAY) || s.is(Blocks.COARSE_DIRT) || s.is(BlockTags.SUBSTRATE_OVERWORLD);
        }

        private static void set(WorldGenLevel level, BlockPos p, BlockState s) {
            level.setBlock(p, s, 2);
        }

        private static Block byId(String path) {
            return BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, path));
        }

        private static BlockState pick(double n, Block... blocks) {
            return blocks[Math.min(blocks.length - 1, (int) (n * blocks.length))].defaultBlockState();
        }

        private static Block pick(double n, String... ids) {
            return byId(ids[Math.min(ids.length - 1, (int) (n * ids.length))]);
        }
    }
}
