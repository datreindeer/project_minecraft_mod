package com.mechanical.ritual.worldgen;

import java.util.Optional;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.ritual.Ritual;
import com.mechanical.ritual.RitualBlocks;
import com.mechanical.ritual.RitualCircle;
import com.mechanical.worldgen.WardLine;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Ritual Circles in the world (docs/ritual-circles-plan.md phase 8, "Rules decided by Claude"): about one per 40x40 chunks
 * (data: structure_set/ritual_circle.json), on dry, flat-ish land, its level from the distance to 0,0
 * ({@link #levelAt}), its biome group from the biome tags {@code mechanical:ritual_<group>} ({@link #group}); never in
 * the Old Ward (WardLine) or by the world spawn, and the Capital and town lands keep every structure out already
 * (mixin.StructureCapitalMixin). Generated in the top_layer_modification step, after the trees, so it can clear them;
 * the ground under it is filled and round it eased into a skirt ({@link #draw}). Find one with
 * {@code /locate structure mechanical:ritual_circle} or {@code /ritual find}; {@code /ritual generate} builds one by hand.
 */
public final class RitualCircleStructure extends Structure {
    public static final MapCodec<RitualCircleStructure> CODEC = simpleCodec(RitualCircleStructure::new);
    public static final StructureType<RitualCircleStructure> TYPE = () -> CODEC;
    public static final StructurePieceType.ContextlessType PIECE = Piece::new;
    public static final ResourceKey<Structure> KEY = ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "ritual_circle"));
    /** Distances from 0,0 where Levels II, III, IV and V begin. */
    static final int[] LEVEL_FROM = {800, 1600, 2600, 4000};
    /** Ground eased round the circle out to this radius; the box reaches it. */
    static final double SKIRT = RitualCircle.R;
    static final int REACH = RitualCircle.R;

    public RitualCircleStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }

    public static void init() {
        RitualTints.init();
    }

    @EventBusSubscriber(modid = Mechanical.MODID)
    static final class Registration {
        @SubscribeEvent
        static void register(RegisterEvent event) {
            Identifier id = Identifier.fromNamespaceAndPath(Mechanical.MODID, "ritual_circle");
            event.register(Registries.STRUCTURE_TYPE, id, () -> TYPE);
            event.register(Registries.STRUCTURE_PIECE, id, () -> PIECE);
        }
    }

    // ------------------------------------------------------------------ the rules

    /** The circle's level by its distance from 0,0: I under 800, II to 1600, III to 2600, IV to 4000, V beyond. */
    public static int levelAt(double x, double z) {
        return levelFor(Math.hypot(x, z));
    }

    /** As {@link #levelAt(double, double)}, but counted from the Old Ward's wall when the world has one, so Level I lies just outside it. */
    public static int levelAt(double x, double z, @org.jspecify.annotations.Nullable WardLine ward) {
        return ward == null ? levelAt(x, z) : levelFor(Math.max(0, ward.distance(x, z)));
    }

    static int levelFor(double d) {
        int level = 1;
        for (int from : LEVEL_FROM) if (d >= from) level++;
        return level;
    }

    private static final TagKey<Biome>[] TAGS = tags();

    @SuppressWarnings("unchecked")
    private static TagKey<Biome>[] tags() {
        TagKey<Biome>[] t = new TagKey[Ritual.Group.values().length];
        for (Ritual.Group g : Ritual.Group.values())
            t[g.ordinal()] = TagKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath(Mechanical.MODID, "ritual_" + g.key()));
        return t;
    }

    public static TagKey<Biome> tag(Ritual.Group group) {
        return TAGS[group.ordinal()];
    }

    /** The biome group a biome belongs to (the first tag that holds it, in Group order), or null: no circle there. */
    public static Ritual.@Nullable Group group(Holder<Biome> biome) {
        for (Ritual.Group g : Ritual.Group.values()) if (biome.is(TAGS[g.ordinal()])) return g;
        return null;
    }

    // ------------------------------------------------------------------ placement

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (!context.couldValidBiomeExistOnTopOfChunkCenter()) return Optional.empty();
        ChunkPos chunk = context.chunkPos();
        int x = chunk.getMiddleBlockX(), z = chunk.getMiddleBlockZ();
        if (Math.abs(x) < 400 && Math.abs(z) < 400) return Optional.empty(); // clear of the world spawn
        ChunkGenerator gen = context.chunkGenerator();
        int g = height(context, x, z);
        if (g <= gen.getSeaLevel() + 1) return Optional.empty();
        // dry, flat-ish ground under the circle, gentler round it (the skirt eases the rest)
        for (int i = 0; i < 28; i++) {
            boolean inner = i < 16;
            double a = i * Math.PI * 2 / (inner ? 16 : 12), r = inner ? RitualCircle.EDGE - 0.5 : SKIRT;
            int px = x + (int) Math.round(Math.cos(a) * r), pz = z + (int) Math.round(Math.sin(a) * r);
            int h = height(context, px, pz);
            if (h != gen.getBaseHeight(px, pz, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState())
                    || Math.abs(h - g) > (inner ? 3 : 5)) return Optional.empty();
        }
        Ritual.Group group = group(context.biomeResolver().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(g), QuartPos.fromBlock(z)));
        if (group == null) return Optional.empty();
        WardLine ward = WardLine.of(context.seed(), gen, context.randomState());
        if (ward != null && ward.distance(x, z) < 24) return Optional.empty(); // the Old Ward, and its wall's band
        BlockPos feet = new BlockPos(x, g, z);
        int level = levelAt(x, z, ward);
        return Optional.of(new GenerationStub(feet, builder -> builder.addPiece(new Piece(feet, level, group))));
    }

    /** Top solid block + 1, as worldgen sees it before anything is built. */
    private static int height(GenerationContext c, int x, int z) {
        return c.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, c.heightAccessor(), c.randomState());
    }

    // ------------------------------------------------------------------ the piece

    public static final class Piece extends StructurePiece {
        /** Where a player would stand on the altar's floor: the floor replaces the block under it. */
        private final BlockPos feet;
        private final int level;
        private final Ritual.Group group;

        public Piece(BlockPos feet, int level, Ritual.Group group) {
            super(PIECE, 0, new BoundingBox(feet.getX() - REACH, feet.getY() - 20, feet.getZ() - REACH,
                    feet.getX() + REACH, feet.getY() + 32, feet.getZ() + REACH));
            this.feet = feet;
            this.level = level;
            this.group = group;
        }

        Piece(CompoundTag tag) {
            super(PIECE, tag);
            feet = BlockPos.of(tag.getLongOr("feet", 0));
            level = tag.getIntOr("level", 1);
            group = Ritual.Group.of(tag.getStringOr("group", "plains"));
        }

        public BlockPos feet() {
            return feet;
        }

        public int level() {
            return level;
        }

        public Ritual.Group group() {
            return group;
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putLong("feet", feet.asLong());
            tag.putInt("level", level);
            tag.putString("group", group.key());
        }

        @Override
        public void postProcess(WorldGenLevel world, StructureManager structures, ChunkGenerator generator, RandomSource random,
                BoundingBox box, ChunkPos chunkPos, BlockPos referencePos) {
            draw(world, feet, level, group, box);
        }
    }

    // ------------------------------------------------------------------ the ground and the circle

    /**
     * Readies the ground and builds the circle at {@code feet}, only inside {@code clip} if given (each chunk its slice):
     * trees and plants over it cleared, the ground under it filled (no floating edge), round it out to {@link #SKIRT}
     * the land cut or banked to slope into the floor, then RitualCircle on top. Returns the altar's position.
     */
    public static BlockPos draw(LevelAccessor world, BlockPos feet, int level, Ritual.Group group, @Nullable BoundingBox clip) {
        int fy = feet.getY() - 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -REACH; dx <= REACH; dx++)
            for (int dz = -REACH; dz <= REACH; dz++) {
                double d = Math.hypot(dx, dz);
                if (d > SKIRT) continue;
                int x = feet.getX() + dx, z = feet.getZ() + dz;
                if (clip != null && !clip.isInside(x, clip.minY(), z)) continue;
                clearPlants(world, p, x, z, fy - 6, fy + 32);
                int top = top(world, p, x, z, fy + 8, fy - 20);
                if (top == Integer.MIN_VALUE) continue;
                BlockState surface = world.getBlockState(p.set(x, top, z));
                BlockState fill = filler(world.getBlockState(p.set(x, top - 1, z)), surface);
                // the floor's own level inside the circle, sloping out to the natural ground at the skirt's rim
                int target = d <= RitualCircle.EDGE ? fy : (int) Math.round(fy + (top - fy) * (d - RitualCircle.EDGE) / (SKIRT - RitualCircle.EDGE));
                for (int y = top + 1; y <= target; y++) world.setBlock(p.set(x, y, z), y == target ? surface : fill, 2);
                for (int y = top; y > target; y--) world.setBlock(p.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                if (target < top && d > RitualCircle.EDGE) world.setBlock(p.set(x, target, z), surface, 2);
            }
        return RitualCircle.build(world, feet, level, group, clip);
    }

    /** What the ground is filled with: what lies under its top (dirt under grass), else the top itself. */
    private static BlockState filler(BlockState under, BlockState surface) {
        BlockState s = under.isSolid() ? under : surface;
        return s.is(BlockTags.SUPPORTS_VEGETATION) && !s.is(Blocks.DIRT) && !s.is(Blocks.SAND) ? Blocks.DIRT.defaultBlockState() : s;
    }

    /** The top natural solid block of the column (no plants, logs or leaves) between {@code from} and {@code to}, or MIN_VALUE. */
    private static int top(LevelAccessor world, BlockPos.MutableBlockPos p, int x, int z, int from, int to) {
        for (int y = from; y >= to; y--) {
            BlockState s = world.getBlockState(p.set(x, y, z));
            if (s.isSolid() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES)) return y;
        }
        return Integer.MIN_VALUE;
    }

    /** Trees (their natural leaves and logs), bushes and grass in the column, over the ground. */
    private static void clearPlants(LevelAccessor world, BlockPos.MutableBlockPos p, int x, int z, int bottom, int top) {
        for (int y = top; y >= bottom; y--) {
            BlockState s = world.getBlockState(p.set(x, y, z));
            if (s.isAir()) continue;
            boolean leaf = s.getBlock() instanceof LeavesBlock ? !s.getValue(LeavesBlock.PERSISTENT) : s.is(BlockTags.LEAVES);
            if (leaf || s.is(BlockTags.LOGS) || s.canBeReplaced() && s.getFluidState().isEmpty()
                    || s.is(BlockTags.FLOWERS) || s.is(BlockTags.SAPLINGS)
                    // an older circle's dressing, when it is built anew (/ritual regen)
                    || s.is(RitualBlocks.RUIN.get()) || s.is(RitualBlocks.RELIC.get()) || s.is(RitualBlocks.DRIFT.get())) world.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
            else if (s.isSolid()) return; // the ground
        }
    }
}
