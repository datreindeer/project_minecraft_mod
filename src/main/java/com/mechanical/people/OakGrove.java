package com.mechanical.people;

import static com.mechanical.Mechanical.BLOCKS;
import static com.mechanical.Mechanical.ITEMS;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.mechanical.AncientOak;
import com.mechanical.Calendar;
import com.mechanical.Casting;
import com.mechanical.Mechanical;
import com.mojang.serialization.Codec;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureCheckResult;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The end of the Oak line (docs/oak-quest-plan.md, step 6): the Mother's Acorn, planted at least {@link #MIN_OAK_DISTANCE}
 * blocks from every Ancient Oak, grows over {@link #GROW_DAYS} calendar days into a small sacred grove ({@link GroveShape}):
 * sprout, sapling, young tree, then a little rune oak with Glowcap, Spirit Bloom and Glow Moss round it. No Oak Folk live
 * there. When it is full grown the planter's tribe ({@link OakQuests#groveGrown}) has done its {@link OakQuests.Task#PLANT}
 * quest and claims the reward from the Keeper. Growth is read off the overworld clock against the planting time, so it goes
 * on while the chunk is unloaded and catches up when it ticks again. Also the Verdant Staff's charges component.
 * Data, models and textures: scripts/gen_oak_grove.py.
 */
public final class OakGrove {
    public static final int MIN_OAK_DISTANCE = 1000;
    public static final int GROW_DAYS = 3;
    /** Clock ticks (from planting) at which it shows as a sapling, a young tree, and is full grown. */
    public static final long SAPLING_AT = Calendar.CLOCK_DAY * 6 / 10, YOUNG_AT = Calendar.CLOCK_DAY * 3 / 2, FULL_AT = (long) Calendar.CLOCK_DAY * GROW_DAYS;

    /** Verdant Staff charges left (OakFolk.VerdantStaff; missing = full). */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> STAFF_CHARGES = Casting.COMPONENTS.registerComponentType(
            "verdant_charges", b -> b.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    public static final DeferredItem<MothersAcorn> MOTHERS_ACORN = ITEMS.registerItem("mothers_acorn", MothersAcorn::new,
            p -> p.stacksTo(16).rarity(Rarity.EPIC));

    public static final DeferredBlock<GroveBlock> SAPLING = BLOCKS.registerBlock("sacred_grove_sapling", GroveBlock::new,
            p -> p.mapColor(MapColor.PLANT).strength(0.3F, 3600000.0F).sound(SoundType.GRASS).noOcclusion().pushReaction(PushReaction.IMMOVEABLE)
                    .lightLevel(s -> s.getValue(GroveBlock.STAGE) == 0 ? 5 : 7).isValidSpawn((s, g, pos, e) -> false));
    public static final Supplier<BlockEntityType<GroveEntity>> SAPLING_ENTITY = Mechanical.BLOCK_ENTITIES.register("sacred_grove_sapling",
            () -> new BlockEntityType<>(GroveEntity::new, SAPLING.get()));

    private static final ResourceKey<Structure> ANCIENT_OAK = ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "ancient_oak"));

    public static void init() {}

    // ---- where it may grow ----

    /** Far enough (horizontally) from an Ancient Oak at {@code oak} (null: none near). */
    public static boolean farEnough(BlockPos at, BlockPos oak) {
        if (oak == null) return true;
        double dx = at.getX() - oak.getX(), dz = at.getZ() - oak.getZ();
        return dx * dx + dz * dz >= (double) MIN_OAK_DISTANCE * MIN_OAK_DISTANCE;
    }

    /**
     * The nearest Ancient Oak within {@code within} blocks of {@code pos}, or null. Looks at every placement region in reach
     * (vanilla's locate stops at the first ring with a hit, which need not hold the nearest) and asks the structure check
     * about each region's one candidate chunk. That never generates a chunk: a generated one is read from its saved
     * structure starts, an ungenerated one is answered by the oak's own placement test (biome, level dry ground) run on the
     * noise alone; "chunk load needed" means that test passed, so the oak will stand there and it counts.
     */
    public static BlockPos nearestOak(ServerLevel level, BlockPos pos, int within) {
        Holder<Structure> oak = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(ANCIENT_OAK).orElse(null);
        if (oak == null) return null;
        var state = level.getChunkSource().getGeneratorState();
        BlockPos best = null;
        double bestD = (double) within * within;
        for (StructurePlacement placement : state.getPlacementsForStructure(oak)) {
            if (!(placement instanceof RandomSpreadStructurePlacement spread)) continue;
            int n = within / (spread.spacing() * 16) + 1, cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
            for (int dx = -n; dx <= n; dx++)
                for (int dz = -n; dz <= n; dz++) {
                    ChunkPos chunk = spread.getPotentialStructureChunk(state.getLevelSeed(), cx + dx * spread.spacing(), cz + dz * spread.spacing());
                    double ox = chunk.getMiddleBlockX() - pos.getX(), oz = chunk.getMiddleBlockZ() - pos.getZ(), d = ox * ox + oz * oz;
                    if (d >= bestD) continue;
                    if (level.structureManager().checkStructurePresence(chunk, oak.value(), placement, false) == StructureCheckResult.START_NOT_PRESENT) continue;
                    bestD = d;
                    best = new BlockPos(chunk.getMiddleBlockX(), pos.getY(), chunk.getMiddleBlockZ());
                }
        }
        return best;
    }

    /** The grove reaches about this far from its trunk (crown, roots, moss). */
    static final int FOOTPRINT = 8;

    /** Why {@code player} cannot plant the acorn with its sprout at {@code at} (null: they can). The cheap checks come first. */
    static Component refusal(ServerLevel level, BlockPos at, Player player, ItemStack stack) {
        if (!level.mayInteract(player, at) || !player.mayUseItemAt(at, Direction.UP, stack) || !com.mechanical.worldgen.SpawnMonument.canBuild(player)
                && (com.mechanical.worldgen.SpawnGround.guarded(level, at.offset(-FOOTPRINT, 0, -FOOTPRINT))
                || com.mechanical.worldgen.SpawnGround.guarded(level, at.offset(FOOTPRINT, 0, -FOOTPRINT))
                || com.mechanical.worldgen.SpawnGround.guarded(level, at.offset(-FOOTPRINT, 0, FOOTPRINT))
                || com.mechanical.worldgen.SpawnGround.guarded(level, at.offset(FOOTPRINT, 0, FOOTPRINT))
                || com.mechanical.worldgen.SpawnGround.guarded(level, at)))
            return Component.translatable("message.mechanical.mothers_acorn.protected");
        return refusal(level, at);
    }

    /** Why the acorn cannot take root with its sprout at {@code at}, whoever plants it (null: it can). */
    static Component refusal(ServerLevel level, BlockPos at) {
        if (level.dimension() != Level.OVERWORLD) return Component.translatable("message.mechanical.mothers_acorn.world");
        if (!level.getBlockState(at.below()).is(BlockTags.SUBSTRATE_OVERWORLD)) return Component.translatable("message.mechanical.mothers_acorn.soil");
        for (int dy = 0; dy <= 9; dy++) {
            BlockState s = level.getBlockState(at.above(dy));
            if (!s.isAir() && !(s.canBeReplaced() && s.getFluidState().isEmpty()) && !s.is(BlockTags.LEAVES))
                return Component.translatable("message.mechanical.mothers_acorn.room");
        }
        BlockPos oak = nearestOak(level, at, MIN_OAK_DISTANCE);
        if (!farEnough(at, oak)) {
            int d = (int) Math.round(Math.hypot(at.getX() - oak.getX(), at.getZ() - oak.getZ()));
            return Component.translatable("message.mechanical.mothers_acorn.too_close", d, MIN_OAK_DISTANCE);
        }
        return null;
    }

    /** Puts a fresh sprout at {@code at} for {@code planter}'s tribe (no checks). */
    public static GroveEntity plant(ServerLevel level, BlockPos at, Player planter) {
        level.setBlock(at, SAPLING.get().defaultBlockState(), Block.UPDATE_ALL);
        GroveEntity grove = (GroveEntity) level.getBlockEntity(at);
        grove.owner = planter.getUUID();
        grove.seed = level.getRandom().nextLong();
        grove.planted = level.getOverworldClockTime();
        grove.setChanged();
        return grove;
    }

    // ---- the acorn ----

    /** Right-click the top of grass, dirt or moss: it takes root, if far enough from every Ancient Oak. */
    public static class MothersAcorn extends Item {
        public MothersAcorn(Properties p) {
            super(p);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            Player player = context.getPlayer();
            if (player == null || context.getClickedFace() != Direction.UP) return InteractionResult.PASS;
            BlockPos at = context.getClickedPos().above();
            if (player.getCooldowns().isOnCooldown(context.getItemInHand())) return InteractionResult.FAIL;
            if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
            player.getCooldowns().addCooldown(context.getItemInHand(), 40); // the oak search is not free: one try every 2 s
            Component no = refusal(level, at, player, context.getItemInHand());
            if (no != null) {
                player.sendSystemMessage(no.copy().withStyle(ChatFormatting.GOLD));
                return InteractionResult.FAIL;
            }
            plant(level, at, player);
            context.getItemInHand().consume(1, player);
            level.playSound(null, at, SoundEvents.AZALEA_LEAVES_PLACE, SoundSource.BLOCKS, 1.0F, 0.7F);
            level.playSound(null, at, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 0.8F, 1.3F);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.getX() + 0.5, at.getY() + 0.3, at.getZ() + 0.5, 16, 0.6, 0.2, 0.6, 0);
            level.sendParticles(new DustParticleOptions(0xE9C95A, 0.8F), at.getX() + 0.5, at.getY() + 0.4, at.getZ() + 0.5, 10, 0.3, 0.3, 0.3, 0);
            player.sendSystemMessage(Component.translatable("message.mechanical.mothers_acorn.planted", GROW_DAYS).withStyle(ChatFormatting.GREEN));
            return InteractionResult.SUCCESS;
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
            builder.accept(Component.translatable("item.mechanical.mothers_acorn.lore", MIN_OAK_DISTANCE).withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        }
    }

    // ---- the growing grove ----

    /**
     * The sprout (STAGE 0), sapling (1) and, once the young tree stands, the glowing foot of its trunk (2: a rune log to look
     * at, unbreakable). Breaking a sprout or sapling gives the acorn back (loot table).
     */
    public static class GroveBlock extends Block implements EntityBlock {
        public static final IntegerProperty STAGE = IntegerProperty.create("stage", 0, 2);
        private static final VoxelShape SPROUT = box(5, 0, 5, 11, 7, 11), SAPLING_SHAPE = box(3, 0, 3, 13, 14, 13);

        public GroveBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(STAGE, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(STAGE);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            int s = state.getValue(STAGE);
            return s == 2 ? Shapes.block() : s == 1 ? SAPLING_SHAPE : SPROUT;
        }

        @Override
        protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return state.getValue(STAGE) == 2 ? Shapes.block() : Shapes.empty();
        }

        @Override
        protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
            return state.getValue(STAGE) == 2 ? 0.0F : super.getDestroyProgress(state, player, level, pos);
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return state.getValue(STAGE) == 2 || level.getBlockState(pos.below()).is(BlockTags.SUBSTRATE_OVERWORLD);
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction dir,
                BlockPos neighborPos, BlockState neighbor, RandomSource random) {
            return dir == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
                    : super.updateShape(state, level, ticks, pos, dir, neighborPos, neighbor, random);
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new GroveEntity(pos, state);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            if (level.isClientSide() || type != SAPLING_ENTITY.get()) return null;
            return (BlockEntityTicker<T>) (BlockEntityTicker<GroveEntity>) (l, p, s, be) -> be.serverTick((ServerLevel) l);
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            // green and gold motes rise off the young thing, like off the Ancient Oak's rune bark
            if (random.nextInt(state.getValue(STAGE) == 2 ? 3 : 6) != 0) return;
            int color = random.nextBoolean() ? 0x9BE36A : 0xE9C95A;
            level.addParticle(new DustParticleOptions(color, 0.5F + random.nextFloat() * 0.4F), pos.getX() + 0.2 + random.nextDouble() * 0.6,
                    pos.getY() + 0.2 + random.nextDouble() * 0.8, pos.getZ() + 0.2 + random.nextDouble() * 0.6, 0, 0.03, 0);
        }
    }

    /** Who planted it (a player; a tribe in groves from before parties), its shape seed, when, and how far it has grown. */
    public static class GroveEntity extends BlockEntity {
        UUID owner;
        long seed;
        long planted = Long.MIN_VALUE;
        /** 0 sprout, 1 sapling, 2 young tree (placed), 3 full grown (then this entity is gone). */
        int grown;

        public GroveEntity(BlockPos pos, BlockState state) {
            super(SAPLING_ENTITY.get(), pos, state);
        }

        /** The stage {@code age} clock ticks after planting. */
        static int stageAt(long age) {
            return age >= FULL_AT ? 3 : age >= YOUNG_AT ? 2 : age >= SAPLING_AT ? 1 : 0;
        }

        /** For game tests: as if planted {@code age} clock ticks ago. */
        public void setAge(long age) {
            planted = level.getOverworldClockTime() - age;
            setChanged();
        }

        void serverTick(ServerLevel level) {
            if (level.getGameTime() % 20 != Math.floorMod(worldPosition.asLong(), 20)) return;
            long now = level.getOverworldClockTime();
            if (planted == Long.MIN_VALUE) { // placed by hand (creative): starts now
                planted = now;
                seed = worldPosition.asLong() * 31 + 7;
                setChanged();
            }
            int want = stageAt(now - planted);
            if (want > grown) growTo(level, want);
        }

        /** Grows to {@code stage}: a new look for the sapling, the young tree, or the full grove (which ends this entity). */
        public void growTo(ServerLevel level, int stage) {
            BlockPos at = worldPosition;
            // the tree reaches past this chunk: wait until the ones round it are loaded too
            if (stage >= 2 && !level.hasChunksAt(at.offset(-12, 0, -12), at.offset(12, 0, 12))) return;
            if (stage == 3) {
                UUID who = owner;
                grown = 3;
                growFull(level, at, seed);
                finished(level, at, who);
                return;
            }
            grown = stage;
            setChanged();
            level.setBlock(at, getBlockState().setValue(GroveBlock.STAGE, stage), Block.UPDATE_ALL);
            if (stage == 2) place(level, GroveShape.young(seed, at, ground(level, at.getY())));
            level.playSound(null, at, SoundEvents.AZALEA_LEAVES_PLACE, SoundSource.BLOCKS, 1.0F, stage == 2 ? 0.6F : 0.9F);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.getX() + 0.5, at.getY() + 0.5 + stage, at.getZ() + 0.5, 8 + stage * 8, 0.4 + stage, 0.4 + stage, 0.4 + stage, 0);
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            if (owner != null) output.store("owner", UUIDUtil.CODEC, owner);
            output.putLong("seed", seed);
            output.putLong("planted", planted);
            output.putInt("grown", grown);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            owner = input.read("owner", UUIDUtil.CODEC).orElse(null);
            seed = input.getLongOr("seed", 0);
            planted = input.getLongOr("planted", Long.MIN_VALUE);
            grown = input.getIntOr("grown", 0);
        }
    }

    /** The young tree's leftovers out of the way, the full grove in. */
    static void growFull(ServerLevel level, BlockPos at, long seed) {
        var ground = ground(level, at.getY());
        GroveShape full = GroveShape.full(seed, at, ground);
        GroveShape young = GroveShape.young(seed, at, ground);
        for (int mode : new int[] {GroveShape.SOLID, GroveShape.LEAF})
            for (BlockPos p : young.layers.get(mode).keySet()) {
                if (full.layers.get(GroveShape.SOLID).containsKey(p) || full.layers.get(GroveShape.LEAF).containsKey(p)) continue;
                if (OakFolk.isTree(level.getBlockState(p))) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        place(level, full);
        double x = at.getX() + 0.5, y = at.getY() + 5, z = at.getZ() + 0.5;
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, x, y, z, 60, 2.5, 2.5, 2.5, 0.3);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, y, z, 40, 4, 3, 4, 0);
        level.playSound(null, at, SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.BLOCKS, 1.5F, 0.6F);
        level.playSound(null, at, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1.5F, 0.7F);
    }

    /** Full grown: the planter's tribe has done its PLANT quest (if that is where it stands); its members online hear of it. */
    static void finished(ServerLevel level, BlockPos at, UUID planter) {
        if (planter == null) return;
        UUID owner = com.mechanical.clan.Clans.sharerOf(level.getServer(), planter); // the tribe or party they are in by now
        boolean quest = OakQuests.groveGrown(level.getServer(), owner);
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            if (!owner.equals(com.mechanical.clan.Clans.sharerOf(p))) continue;
            p.sendSystemMessage(Component.translatable(quest ? "message.mechanical.sacred_grove.grown_quest" : "message.mechanical.sacred_grove.grown",
                    at.getX(), at.getZ()).withStyle(ChatFormatting.GREEN));
        }
    }

    // ---- putting a shape into the world ----

    /** The ground height (first free block above solid ground) near {@code near}, ignoring plants, leaves and the grove itself. */
    static java.util.function.IntBinaryOperator ground(Level level, int near) {
        return (x, z) -> {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int y = near + 6; y >= near - 8; y--) {
                BlockState s = level.getBlockState(p.set(x, y - 1, z));
                if (s.is(SAPLING.get()) || OakFolk.isTree(s) || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS)) continue;
                if (s.isSolid() || !s.getFluidState().isEmpty()) return y;
            }
            return near;
        };
    }

    /** May the grove put wood here? Only into air, plants, leaves, its own tree, and soil at its foot. Never into a build. */
    private static boolean woodFits(BlockState old, BlockPos p, int footY) {
        return free(old) || old.is(BlockTags.LEAVES) || OakFolk.isTree(old) || old.is(SAPLING.get()) || p.getY() <= footY + 1 && old.is(BlockTags.SUBSTRATE_OVERWORLD);
    }

    private static boolean free(BlockState old) {
        return old.isAir() || old.canBeReplaced() && old.getFluidState().isEmpty();
    }

    static void place(ServerLevel level, GroveShape shape) {
        int footY = shape.foot.getY();
        for (Map<BlockPos, BlockState> layer : shape.layers) layer.keySet().removeIf(p -> com.mechanical.worldgen.SpawnGround.guarded(level, p));
        for (Map.Entry<BlockPos, BlockState> e : shape.layers.get(GroveShape.SOLID).entrySet())
            if (woodFits(level.getBlockState(e.getKey()), e.getKey(), footY)) level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_CLIENTS);
        for (Map.Entry<BlockPos, BlockState> e : shape.layers.get(GroveShape.LEAF).entrySet()) {
            BlockState old = level.getBlockState(e.getKey());
            if (free(old) || old.is(BlockTags.LEAVES) || old.getBlock() instanceof AncientOak.Leaves) level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_CLIENTS);
        }
        for (Map.Entry<BlockPos, BlockState> e : shape.layers.get(GroveShape.GROUND).entrySet()) {
            BlockPos p = e.getKey();
            if (level.getBlockState(p).is(BlockTags.SUBSTRATE_OVERWORLD) && !level.getBlockState(p.above()).isSolid()) level.setBlock(p, e.getValue(), Block.UPDATE_CLIENTS);
        }
        // top down, so hanging vines find their holder above
        List<Map.Entry<BlockPos, BlockState>> decor = new ArrayList<>(shape.layers.get(GroveShape.DECOR).entrySet());
        decor.sort((a, b) -> Integer.compare(b.getKey().getY(), a.getKey().getY()));
        for (Map.Entry<BlockPos, BlockState> e : decor) {
            BlockPos p = e.getKey();
            if (free(level.getBlockState(p)) && e.getValue().canSurvive(level, p)) level.setBlock(p, e.getValue(), Block.UPDATE_CLIENTS);
        }
    }

    private OakGrove() {}
}
