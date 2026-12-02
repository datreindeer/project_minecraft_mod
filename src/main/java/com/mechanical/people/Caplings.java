package com.mechanical.people;

import static com.mechanical.Mechanical.BLOCKS;
import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;

import java.util.function.Supplier;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.WildMushroomBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Caplings (docs/caplings-and-wizards-plan.md, phases 1 and 2): the registrations of the Capling and the Spore Cap.
 * Data and textures: scripts/gen_caplings.py. Spawns in forest groups of 3 to 5 (biome modifier add_capling).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Caplings {
    public static final DeferredHolder<EntityType<?>, EntityType<Capling>> CAPLING = ENTITY_TYPES.registerEntityType(
            "capling", Capling::new, MobCategory.CREATURE, b -> b.sized(0.45F, 0.65F).eyeHeight(0.5F).clientTrackingRange(8));
    public static final DeferredItem<SpawnEggItem> CAPLING_SPAWN_EGG = ITEMS.registerItem("capling_spawn_egg", SpawnEggItem::new, p -> p.spawnEgg(CAPLING.get()));

    /** Planted by Caplings: stepped on or struck, it bursts into a poison cloud. */
    public static final DeferredBlock<SporeCapBlock> SPORE_CAP = BLOCKS.registerBlock("spore_cap", p -> new SporeCapBlock(() -> Caplings.SPORE_CAP_ITEM.get(), p), p -> p
            .mapColor(MapColor.COLOR_PURPLE).noCollision().instabreak().sound(SoundType.GRASS).lightLevel(s -> 3).pushReaction(PushReaction.POPPED));
    public static final DeferredItem<BlockItem> SPORE_CAP_ITEM = ITEMS.registerSimpleBlockItem("spore_cap", SPORE_CAP);

    /** Spore Caps within this many blocks of a spot keep a Capling from planting another. */
    static final int PLANT_RADIUS = 8, PLANT_MAX = 3;

    public static void init(IEventBus modEventBus) {
        CaplingTest.init(modEventBus);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(CAPLING.get(), Capling.createAttributes().build());
    }

    @SubscribeEvent
    static void spawnRules(RegisterSpawnPlacementsEvent event) {
        event.register(CAPLING.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (t, l, r, pos, rnd) -> l.getBlockState(pos.below()).is(BlockTags.ANIMALS_SPAWNABLE_ON) && l.getRawBrightness(pos, 0) > 6,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    static int sporeCapsNear(ServerLevel level, BlockPos pos) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-PLANT_RADIUS, -2, -PLANT_RADIUS), pos.offset(PLANT_RADIUS, 2, PLANT_RADIUS)))
            if (level.getBlockState(p).is(SPORE_CAP.get())) n++;
        return n;
    }

    /** A mushroom a Capling can pick and eat: the wild ones (not the Spore Cap), vanilla's too. */
    static boolean edible(BlockState s) {
        return s.getBlock() instanceof WildMushroomBlock && !(s.getBlock() instanceof SporeCapBlock)
                || s.is(Blocks.BROWN_MUSHROOM) || s.is(Blocks.RED_MUSHROOM);
    }

    /**
     * The Spore Cap: a violet toadstool with yellow spots. Stepped on, poked or broken it bursts a cloud of Poison over
     * everything except Caplings (they are immune to Poison). It does not spread by itself: only Caplings sow it.
     */
    public static final class SporeCapBlock extends WildMushroomBlock {
        public static final float CLOUD_RADIUS = 2.5F;
        public static final int POISON_TICKS = 100;

        SporeCapBlock(Supplier<Item> item, Properties properties) {
            super(item, properties);
        }

        @Override
        protected boolean isRandomlyTicking(BlockState state) {
            return false;
        }

        @Override
        protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean isPrecise) {
            if (level instanceof ServerLevel server && entity instanceof LivingEntity && !(entity instanceof Capling)) {
                burst(server, pos, entity);
                server.removeBlock(pos, false);
            }
        }

        /** Right-click pokes it: it bursts instead of being picked. */
        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level instanceof ServerLevel server) {
                burst(server, pos, player);
                server.removeBlock(pos, false);
            }
            return InteractionResult.SUCCESS;
        }

        @Override
        public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
            if (level instanceof ServerLevel server) burst(server, pos, player);
            return super.playerWillDestroy(level, pos, state, player);
        }

        /** The cloud: Poison for {@link #POISON_TICKS} on every mob and player in it but Caplings, thinning over six seconds. */
        public static void burst(ServerLevel level, BlockPos pos, Entity cause) {
            Vec3 at = Vec3.atBottomCenterOf(pos).add(0, 0.2, 0);
            AreaEffectCloud cloud = new AreaEffectCloud(level, at.x, at.y, at.z);
            cloud.setRadius(CLOUD_RADIUS);
            cloud.setWaitTime(0);
            cloud.setDuration(120);
            cloud.setRadiusPerTick(-CLOUD_RADIUS / 120);
            cloud.setCustomParticle(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF9A4FD0));
            cloud.addEffect(new MobEffectInstance(MobEffects.POISON, POISON_TICKS));
            level.addFreshEntity(cloud);
            level.sendParticles(ParticleTypes.SPORE_BLOSSOM_AIR, at.x, at.y + 0.4, at.z, 60, 0.9, 0.5, 0.9, 0.02);
            level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFFB46AE8), at.x, at.y + 0.4, at.z, 30, 0.9, 0.4, 0.9, 1.0);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.PUFFER_FISH_BLOW_OUT, SoundSource.BLOCKS, 1.2F, 0.7F);
            if (cause instanceof ServerPlayer sp) FirePit.award(sp, "folklore/spore_cap");
        }
    }

    private Caplings() {}
}
