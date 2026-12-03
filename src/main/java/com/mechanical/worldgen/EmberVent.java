package com.mechanical.worldgen;

import java.util.List;
import java.util.Optional;

import com.mechanical.Mechanical;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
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
 * The Ember Vent: a volcanic fissure torn into hot, dry land (Scorched Barrens, desert, badlands, savanna). A long ragged
 * crack, a few blocks wide at most, drops ten or so blocks through walls of blackstone and basalt veined with magma to a
 * little lava deep down; its lip is Ember Crust (glowing, smoking, it sets alight whoever stands on it) and round it the
 * ground is blackened with basalt and tuff feathering out into the sand. Emberheart Ore sits in the walls (steel pickaxe,
 * #minecraft:needs_diamond_tool) and gives the Wizards' Emberheart. Placement (rarity, biomes, away from villages and
 * towns) is data from scripts/gen_ember_vent.py; like the Meteor Crater the vent is drawn column by column from its
 * centre, length and seed alone, so every chunk draws its own slice of the same fissure.
 */
public final class EmberVent extends Structure {
    public static final MapCodec<EmberVent> CODEC = simpleCodec(EmberVent::new);
    public static final StructureType<EmberVent> TYPE = () -> CODEC;
    public static final StructurePieceType.ContextlessType PIECE = Piece::new;
    public static final ResourceKey<Structure> KEY = ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "ember_vent"));
    private static final int KEEP_AWAY = 10;
    private static final List<String> OTHERS = List.of("tribe_village", "ancient_oak", "elkwight_ruin", "meteor_crater");

    /** A hot orange gem in the dark vent rock. Needs a steel pickaxe; drops one Emberheart. */
    public static final DeferredBlock<Block> EMBERHEART_ORE = Mechanical.BLOCKS.registerSimpleBlock("emberheart_ore", p -> p
            .mapColor(MapColor.COLOR_BLACK).strength(5.0F, 9.0F).requiresCorrectToolForDrops().sound(SoundType.NETHER_ORE)
            .lightLevel(s -> 6));
    /** The vent's lip: cooled basalt plates over glowing cracks. Smokes, and sets alight whoever stands on it (not when sneaking). */
    public static final DeferredBlock<EmberCrust> EMBER_CRUST = Mechanical.BLOCKS.registerBlock("ember_crust", EmberCrust::new, p -> p
            .mapColor(MapColor.TERRACOTTA_BLACK).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.BASALT)
            .lightLevel(s -> 7).isValidSpawn((s, l, pos, type) -> false));

    public EmberVent(StructureSettings settings) {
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
            Identifier id = Identifier.fromNamespaceAndPath(Mechanical.MODID, "ember_vent");
            event.register(Registries.STRUCTURE_TYPE, id, () -> TYPE);
            event.register(Registries.STRUCTURE_PIECE, id, () -> PIECE);
        }
    }

    /** Glowing cracked crust at the vent's lip. */
    public static final class EmberCrust extends Block {
        public EmberCrust(Properties p) {
            super(p);
        }

        @Override
        public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
            if (!entity.isSteppingCarefully() && entity instanceof LivingEntity && !entity.fireImmune()) entity.igniteForTicks(80);
            super.stepOn(level, pos, state, entity);
        }

        /** Smoke rising out of the crack beside it (an open column next to the crust), now and then a spark. */
        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(random);
            BlockPos side = pos.relative(d);
            if (level.getBlockState(side).isAir() && level.getBlockState(side.below()).isAir()) {
                double x = side.getX() + 0.2 + random.nextDouble() * 0.6, z = side.getZ() + 0.2 + random.nextDouble() * 0.6;
                if (random.nextInt(4) == 0)
                    level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true, x, pos.getY() + 0.2, z, 0, 0.04 + random.nextDouble() * 0.02, 0);
                else level.addParticle(ParticleTypes.LARGE_SMOKE, x, pos.getY() + 0.4, z, 0, 0.06, 0);
            }
            if (level.getBlockState(pos.above()).isAir() && random.nextInt(12) == 0)
                level.addParticle(ParticleTypes.SMALL_FLAME, pos.getX() + random.nextDouble(), pos.getY() + 1.02, pos.getZ() + random.nextDouble(), 0, 0.01, 0);
            if (random.nextInt(60) == 0)
                level.addParticle(ParticleTypes.LAVA, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 0, 0, 0);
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
        if (g < 66) return Optional.empty(); // the lava stays well above the sea and the deep caves
        int length = 7 + context.random().nextInt(5);
        // dry, fairly level land along the crack and under the blackened apron
        for (int i = 0; i < 24; i++) {
            boolean inner = i < 12;
            double a = i * Math.PI * 2 / 12, r = inner ? length : length + 6;
            int px = x + (int) (Math.cos(a) * r), pz = z + (int) (Math.sin(a) * r);
            int floor = gen.getBaseHeight(px, pz, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
            int surface = gen.getBaseHeight(px, pz, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
            if (floor != surface || Math.abs(floor - g) > (inner ? 3 : 5)) return Optional.empty();
        }
        if (nearOther(context, chunk)) return Optional.empty();
        long seed = context.random().nextLong();
        BlockPos centre = new BlockPos(x, g - 1, z);
        return Optional.of(new GenerationStub(centre, builder -> builder.addPiece(new Piece(seed, centre, length))));
    }

    /** True when another of the mod's landmarks may stand within {@link #KEEP_AWAY} chunks (a placement spot in a biome it takes). */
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
                    // the biome on the surface there (at a fixed y 64 a cave biome under higher land hid a tribe village 100 blocks off)
                    int y = context.chunkGenerator().getBaseHeight(q.getMiddleBlockX(), q.getMiddleBlockZ(), Heightmap.Types.WORLD_SURFACE_WG,
                            context.heightAccessor(), context.randomState());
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
        /** The middle of the crack at the old ground level (the top solid block). */
        private final BlockPos centre;
        /** Half the crack's length. */
        private final int length;

        public Piece(long seed, BlockPos centre, int length) {
            super(PIECE, 0, box(centre, length));
            this.seed = seed;
            this.centre = centre;
            this.length = length;
        }

        Piece(CompoundTag tag) {
            super(PIECE, tag);
            seed = tag.getLongOr("seed", 0);
            centre = BlockPos.of(tag.getLongOr("centre", 0));
            length = tag.getIntOr("length", 9);
        }

        private static BoundingBox box(BlockPos c, int length) {
            int reach = length + (int) Math.ceil(Shape.APRON * 1.2) + 3;
            return new BoundingBox(c.getX() - reach, c.getY() - Shape.MAX_DEPTH - 4, c.getZ() - reach, c.getX() + reach, c.getY() + 14, c.getZ() + reach);
        }

        public BlockPos centre() {
            return centre;
        }

        public int length() {
            return length;
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putLong("seed", seed);
            tag.putLong("centre", centre.asLong());
            tag.putInt("length", length);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                BoundingBox box, ChunkPos chunkPos, BlockPos referencePos) {
            new Shape(seed, centre, length).draw(level, box);
        }
    }

    // ------------------------------------------------------------------ the shape

    /** The fissure as a function of x, y, z: a pure function of seed, centre and length, so chunk slices line up. */
    public static final class Shape {
        /** The blackened ground reaches about this far from the crack (it wobbles). */
        static final double APRON = 6.5;
        static final int MAX_DEPTH = 13;
        private final long seed;
        private final BlockPos c;
        private final int length, depth, lava;
        private final double cos, sin, width;
        private final double[] phase = new double[6];

        public Shape(long seed, BlockPos centre, int length) {
            this.seed = seed;
            this.c = centre;
            this.length = length;
            RandomSource r = RandomSource.create(seed);
            double a = r.nextDouble() * Math.PI;
            cos = Math.cos(a);
            sin = Math.sin(a);
            depth = 10 + r.nextInt(MAX_DEPTH - 10 + 1);
            width = 1.5 + r.nextDouble() * 0.4;
            for (int i = 0; i < phase.length; i++) phase[i] = r.nextDouble() * Math.PI * 2;
            lava = c.getY() - depth + 2;
        }

        /** Along the crack, from its middle. */
        double along(int x, int z) {
            return (x - c.getX()) * cos + (z - c.getZ()) * sin;
        }

        /** Across the crack, from its winding middle line. */
        double across(int x, int z, double s) {
            return -(x - c.getX()) * sin + (z - c.getZ()) * cos - meander(s);
        }

        double meander(double s) {
            return 1.1 * Math.sin(s * 0.33 + phase[0]) + 0.45 * Math.sin(s * 0.85 + phase[1]);
        }

        /** 1 in the middle of the crack, falling to 0 at its ends. */
        double taper(double s) {
            return Mth.clamp(1 - (s / length) * (s / length), 0, 1);
        }

        /** Half the crack's width at the surface. */
        double halfWidth(double s) {
            return 0.62 + (width - 0.62) * Math.pow(taper(s), 0.7) * (0.85 + 0.3 * Math.sin(s * 1.7 + phase[2]));
        }

        /** The crack's floor (the last solid block) under this point of its line. */
        int floor(double s) {
            return c.getY() - (int) Math.round(2 + (depth - 2) * Math.sqrt(taper(s)));
        }

        /** How far outside the open crack a block lies in its layer (negative: inside). The walls close in and jag with depth. */
        double wall(int x, int y, int z) {
            double s = along(x, z);
            if (Math.abs(s) >= length - 0.5) return Math.abs(s) - (length - 0.5) + 1;
            int floor = floor(s);
            double deep = Mth.clamp((c.getY() - y) / (double) (c.getY() - floor), 0, 1);
            double hw = Math.max(0.55, halfWidth(s) * (1 - 0.38 * deep));
            double jag = deep * (0.4 * Math.sin(y * 1.3 + phase[3]) + 0.25 * Math.sin(y * 2.9 + s * 0.6 + phase[4]));
            return Math.abs(across(x, z, s) - jag) - hw;
        }

        boolean open(int x, int y, int z) {
            return y > floor(along(x, z)) && wall(x, y, z) < 0;
        }

        /** Distance in blocks from x, z to the crack's line (its ends rounded). */
        double reach(int x, int z) {
            double s = along(x, z), cs = Mth.clamp(s, -length, length);
            double q = -(x - c.getX()) * sin + (z - c.getZ()) * cos - meander(cs);
            return Math.sqrt(Math.max(0, Math.abs(s) - length) * Math.max(0, Math.abs(s) - length) + q * q);
        }

        /** The apron's edge, wobbling so the burn is never a clean band. */
        double apron(int x, int z) {
            double a = Math.atan2(z - c.getZ(), x - c.getX());
            return APRON * (1 + 0.16 * Math.sin(3 * a + phase[5]) + 0.1 * Math.sin(7 * a + phase[1]));
        }

        double hash(int x, int z, int salt) {
            long h = seed ^ (x * 0x9E3779B97F4A7C15L) ^ (z * 0xC2B2AE3D27D4EB4FL) ^ (salt * 0x165667B19E3779F9L);
            h = (h ^ (h >>> 31)) * 0xBF58476D1CE4E5B9L;
            h = (h ^ (h >>> 29)) * 0x94D049BB133111EBL;
            return ((h ^ (h >>> 32)) >>> 11) / (double) (1L << 53);
        }

        double patch(int x, int z, int cell, int salt) {
            int cx = Math.floorDiv(x, cell), cz = Math.floorDiv(z, cell);
            double fx = (x - cx * cell) / (double) cell, fz = (z - cz * cell) / (double) cell;
            fx = fx * fx * (3 - 2 * fx);
            fz = fz * fz * (3 - 2 * fz);
            double a = Mth.lerp(fx, hash(cx, cz, salt), hash(cx + 1, cz, salt)), b = Mth.lerp(fx, hash(cx, cz + 1, salt), hash(cx + 1, cz + 1, salt));
            return Mth.lerp(fz, a, b);
        }

        void draw(WorldGenLevel level, BoundingBox box) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            int top = c.getY() + 12, bottom = c.getY() - MAX_DEPTH - 3;
            for (int x = box.minX(); x <= box.maxX(); x++)
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    double e = reach(x, z), edge = apron(x, z);
                    if (e > edge) continue;
                    clearPlants(level, p, x, z, top, bottom);
                    int ground = ground(level, p, x, z, top, bottom);
                    if (ground == Integer.MIN_VALUE || ground < c.getY() - 6) continue; // a hole in the apron: left alone
                    if (!level.getBlockState(p.set(x, ground + 1, z)).getFluidState().isEmpty()) continue;
                    column(level, p, x, z, e, edge, ground);
                }
        }

        private static int ground(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, int top, int bottom) {
            for (int y = top; y >= bottom; y--) {
                BlockState s = level.getBlockState(p.set(x, y, z));
                if (s.isAir() || s.canBeReplaced() || s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.is(Blocks.CACTUS)
                        || !s.getFluidState().isEmpty() && !s.isSolid()) continue;
                if (s.isSolid()) return y;
            }
            return Integer.MIN_VALUE;
        }

        /** Dead bushes, grass, cacti and saplings burnt off the apron; trees lose what hangs over it. */
        private static void clearPlants(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, int top, int bottom) {
            for (int y = top; y >= bottom; y--) {
                BlockState s = level.getBlockState(p.set(x, y, z));
                if (s.isAir()) continue;
                boolean leaf = s.getBlock() instanceof LeavesBlock ? !s.getValue(LeavesBlock.PERSISTENT) : s.is(BlockTags.LEAVES);
                boolean plant = s.canBeReplaced() && s.getFluidState().isEmpty() || s.is(BlockTags.SAPLINGS) || s.is(BlockTags.FLOWERS)
                        || s.is(Blocks.CACTUS) || s.is(Blocks.CACTUS_FLOWER);
                if (leaf || s.is(BlockTags.LOGS) || plant) level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                else if (s.isSolid()) return;
            }
        }

        private void column(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, double e, double edge, int ground) {
            BlockState native_ = level.getBlockState(p.set(x, ground, z));
            double s = along(x, z);
            int floor = floor(s), deepest = c.getY() - depth - 2;
            boolean crack = e < width + 3.5;
            if (crack) {
                // the fissure and its lining, layer by layer: open cells are air (lava at the bottom), the two blocks round
                // them vent rock, so no cave or sand ever shows through its walls and the lava has nowhere to run
                for (int y = ground; y >= deepest; y--) {
                    double w = wall(x, y, z);
                    p.set(x, y, z);
                    if (y > floor && w < 0) set(level, p, y <= lava ? Blocks.LAVA.defaultBlockState() : Blocks.AIR.defaultBlockState());
                    else if (w < 2.3 && y >= floor - 2 || w < 0 && y >= floor - 2) {
                        BlockState was = level.getBlockState(p);
                        if (!was.hasBlockEntity() && !was.is(Blocks.BEDROCK)) set(level, p, rock(x, y, z, w, ground, floor));
                    }
                }
            }
            if (open(x, ground, z)) return;
            // the lip: a single ring of crust right round the opening, glowing and smoking
            if (lip(x, ground, z)) {
                set(level, p.set(x, ground, z), EMBER_CRUST.get().defaultBlockState());
                return;
            }
            // hollows just under the blackened ground are packed shut
            if (e < 3.5) for (int y = ground - 1; y >= ground - 4; y--) {
                BlockState below = level.getBlockState(p.set(x, y, z));
                if (below.isAir() || !below.getFluidState().isEmpty()) set(level, p, Blocks.TUFF.defaultBlockState());
            }
            BlockState top = surface(x, z, e, edge, native_);
            if (top != null) set(level, p.set(x, ground, z), top);
            // spatter thrown up along the crack: low ridges of basalt here and there, never a wall
            double ridge = patch(x, z, 3, 31);
            if (e > width + 0.6 && e < width + 1.8 && Math.abs(s) < length * 0.7 && ridge > 0.7 && level.getBlockState(p.set(x, ground + 1, z)).isAir()) {
                set(level, p, Blocks.BASALT.defaultBlockState());
                return;
            }
            rubble(level, p, x, z, e, edge, ground);
        }

        /** A solid block of the ground layer whose side touches the opening. */
        boolean lip(int x, int y, int z) {
            return open(x + 1, y, z) || open(x - 1, y, z) || open(x, y, z + 1) || open(x, y, z - 1);
        }

        /** The vent's walls: blackstone and basalt in patches, magma veins, Emberheart Ore in the face; the floor magma. */
        private BlockState rock(int x, int y, int z, double w, int ground, int floor) {
            if (w < 0) // under the open crack: its floor
                return y <= floor && patch(x * 2 + y, z, 2, 40) < 0.75 ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState();
            int below = ground - y;
            boolean face = w < 1.0;
            // one seam right under the lip in the middle of the crack, where anyone looking down from the edge sees it
            if (face && (below == 2 || below == 3) && Math.abs(along(x, z)) < 0.9) return EMBERHEART_ORE.get().defaultBlockState();
            if (face && below >= 2 && y > lava + 1 && hash(x * 7 + y, z * 3 - y, 41) < 0.034) return EMBERHEART_ORE.get().defaultBlockState();
            if (face && below >= 3 && patch(x + y * 2, z - y, 2, 42) > 0.8 - 0.25 * (c.getY() - y) / (double) depth)
                return Blocks.MAGMA_BLOCK.defaultBlockState();
            double n = patch(x + y, z * 2 - y, 2, 43);
            if (below < 2) return n < 0.5 ? Blocks.BASALT.defaultBlockState() : Blocks.SMOOTH_BASALT.defaultBlockState();
            return n < 0.42 ? Blocks.BLACKSTONE.defaultBlockState() : n < 0.75 ? Blocks.BASALT.defaultBlockState() : Blocks.SMOOTH_BASALT.defaultBlockState();
        }

        /** The ground round the crack: black basalt close in, then tuff and gravel patches feathering into the old ground. */
        private BlockState surface(int x, int z, double e, double edge, BlockState native_) {
            if (!natural(native_)) return null;
            double big = patch(x, z, 3, 11), small = patch(x, z, 2, 12);
            if (e < width + 1.6)
                return big < 0.45 ? Blocks.BASALT.defaultBlockState() : big < 0.8 ? Blocks.SMOOTH_BASALT.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState();
            double cover = Mth.clamp((edge - e) / (edge - width - 1.6), 0, 1);
            if (small < cover * 0.85) {
                if (e < width + 3.2) return big < 0.5 ? Blocks.SMOOTH_BASALT.defaultBlockState() : big < 0.75 ? Blocks.BASALT.defaultBlockState() : Blocks.TUFF.defaultBlockState();
                return big < 0.35 ? Blocks.TUFF.defaultBlockState() : big < 0.6 ? Blocks.SMOOTH_BASALT.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
            }
            return native_;
        }

        /** Loose cinders and the odd thrown basalt lump on the apron. */
        private void rubble(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, double e, double edge, int y) {
            if (!level.getBlockState(p.set(x, y + 1, z)).isAir() || !level.getBlockState(p.set(x, y, z)).isSolid()) return;
            double n = hash(x, z, 20), chance = 0.07 * Mth.clamp((edge + 1 - e) / edge, 0, 1);
            if (n < chance) {
                Block loose = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, "loose_coastal_basalt"));
                if (loose == Blocks.AIR) return;
                BlockState s = loose.defaultBlockState();
                for (var prop : s.getProperties())
                    if (prop.getName().equals("size") && prop instanceof net.minecraft.world.level.block.state.properties.IntegerProperty size)
                        s = s.setValue(size, 1 + (int) (hash(x, z, 24) * 3));
                set(level, p.set(x, y + 1, z), s);
            }
        }

        private static boolean natural(BlockState s) {
            return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.GRAVEL)
                    || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE)
                    || s.is(Blocks.CLAY) || s.is(Blocks.COARSE_DIRT) || s.is(BlockTags.SUBSTRATE_OVERWORLD) || s.is(Blocks.SMOOTH_SANDSTONE)
                    || s.is(Blocks.SMOOTH_RED_SANDSTONE)
                    || s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.BASALT) || s.is(Blocks.SMOOTH_BASALT)
                    || s.is(Blocks.BLACKSTONE) || s.is(Blocks.TUFF);
        }

        private static void set(WorldGenLevel level, BlockPos p, BlockState s) {
            level.setBlock(p, s, 2);
        }
    }
}
