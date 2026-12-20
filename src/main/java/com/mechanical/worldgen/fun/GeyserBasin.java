package com.mechanical.worldgen.fun;

import static com.mechanical.Mechanical.MODID;

import java.util.Locale;

import com.mechanical.Kettle;
import com.mechanical.Mechanical;
import com.mechanical.Temperature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.GeyserParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Geyser Basin (docs/fun-biomes-plan.md step 3): white and coloured sinter, hot pools and terraces
 * (GeyserFeatures), and the Geyser Vent that throws whatever stands on it into the air. Data: scripts/fun/geyser_basin.py
 * and scripts/gen_fun_geyser_basin.py.
 */
@EventBusSubscriber(modid = MODID)
public final class GeyserBasin {
    private static final DeferredRegister<com.mojang.serialization.MapCodec<? extends Feature>> FEATURE_TYPES =
            DeferredRegister.create(Registries.FEATURE_TYPE, MODID);
    /** Entity data: the game time of the last geyser launch; the next fall within this many ticks does no harm. */
    private static final String LAUNCHED = "mechanical_geyser";
    private static final int SAFE_TICKS = 200;

    public static final DeferredBlock<SinterBlock> SINTER = sinter("sinter", MapColor.QUARTZ),
            YELLOW = sinter("yellow_sinter", MapColor.COLOR_YELLOW), ORANGE = sinter("orange_sinter", MapColor.COLOR_ORANGE),
            RUST = sinter("rust_sinter", MapColor.TERRACOTTA_RED), GREEN = sinter("green_sinter", MapColor.COLOR_GREEN),
            BLUE = sinter("blue_sinter", MapColor.COLOR_CYAN);
    public static final DeferredBlock<VentBlock> VENT = Mechanical.BLOCKS.registerBlock("geyser_vent", VentBlock::new,
            p -> p.mapColor(MapColor.TERRACOTTA_WHITE).strength(2.0F, 6.0F).sound(SoundType.CALCITE));

    static {
        Mechanical.ITEMS.registerSimpleBlockItem(VENT);
        for (GeyserFeatures f : GeyserFeatures.values()) FEATURE_TYPES.register(f.name().toLowerCase(Locale.ROOT), () -> f.codec());
    }

    private static DeferredBlock<SinterBlock> sinter(String name, MapColor colour) {
        DeferredBlock<SinterBlock> block = Mechanical.BLOCKS.registerBlock(name, SinterBlock::new,
                p -> p.mapColor(colour).strength(0.8F).sound(SoundType.CALCITE));
        Mechanical.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    public static void init(IEventBus bus) {
        FEATURE_TYPES.register(bus);
        GeyserBasinTest.init(bus);
    }

    /** Sinter; under hot water it steams at the surface. */
    public static final class SinterBlock extends Block {
        public SinterBlock(Properties properties) {
            super(properties);
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            if (random.nextInt(5) != 0) return;
            BlockPos.MutableBlockPos p = pos.above().mutable();
            if (!level.getFluidState(p).is(FluidTags.WATER)) return;
            for (int i = 0; i < 4 && level.getFluidState(p).is(FluidTags.WATER); i++) p.move(0, 1, 0);
            if (!level.getBlockState(p).isAir()) return;
            level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, p.getX() + random.nextDouble(), p.getY(), p.getZ() + random.nextDouble(),
                    0, 0.015, 0);
            if (random.nextInt(12) == 0) level.playLocalSound(p.getX() + 0.5, p.getY(), p.getZ() + 0.5,
                    SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundSource.BLOCKS, 0.4F, 0.8F + random.nextFloat() * 0.4F, false);
        }
    }

    /** Sleeps 10-30 s, then erupts for 3 s; BURST counts the eruption down, one step every other tick. */
    public static final class VentBlock extends Block {
        public static final IntegerProperty BURST = IntegerProperty.create("burst", 0, 30);

        public VentBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(BURST, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(BURST);
        }

        static int pause(RandomSource random) {
            return 200 + random.nextInt(400);
        }

        @Override
        protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean movedByPiston) {
            if (!old.is(this)) level.scheduleTick(pos, this, pause(level.getRandom()));
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            int burst = state.getValue(BURST);
            double x = pos.getX() + 0.5, y = pos.getY() + 1, z = pos.getZ() + 0.5;
            if (burst == 0) {
                level.setBlock(pos, state.setValue(BURST, 30), 2);
                level.playSound(null, pos, SoundEvents.GEYSER_ERUPTION_START, SoundSource.BLOCKS, 1.5F, 1);
                level.scheduleTick(pos, this, 2);
                return;
            }
            // vanilla's own geyser column (it spawns plume, foam and poof by itself); 3 = as if through 3 blocks of water
            if (burst % 10 == 0) {
                level.sendParticles(new GeyserParticleOptions(ParticleTypes.GEYSER, 3), x, y, z, 1, 0, 0, 0, 0);
                level.playSound(null, pos, SoundEvents.GEYSER_ERUPTION_ACTIVE, SoundSource.BLOCKS, 1.5F, 1);
            }
            level.sendParticles(ParticleTypes.SPLASH, x, y + 0.5, z, 12, 0.3, 0.6, 0.3, 0.1);
            erupt(level, pos);
            level.setBlock(pos, state.setValue(BURST, burst - 1), 2);
            level.scheduleTick(pos, this, burst == 1 ? pause(random) : 2);
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            if (random.nextInt(3) == 0) level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, pos.getX() + 0.3 + random.nextDouble() * 0.4,
                    pos.getY() + 1, pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0, 0.04, 0);
        }
    }

    /** Throws everything standing on or just over the vent about ten blocks up. */
    static void erupt(ServerLevel level, BlockPos vent) {
        AABB mouth = new AABB(vent.getX(), vent.getY() + 1, vent.getZ(), vent.getX() + 1, vent.getY() + 2.5, vent.getZ() + 1);
        for (Entity e : level.getEntities((Entity) null, mouth, GeyserBasin::liftable)) {
            e.getPersistentData().putLong(LAUNCHED, level.getGameTime());
            Vec3 v = e.getDeltaMovement();
            if (v.y >= 0.5) continue; // already on the way up
            e.setDeltaMovement(v.x, 1.3, v.z);
            e.syncVelocity = true; // sends the new speed to players
            e.resetFallDistance();
            if (e instanceof ServerPlayer player) Kettle.award(player, advancement("geyser_ride"));
        }
    }

    private static boolean liftable(Entity e) {
        return !e.isSpectator() && !e.isPassenger() && !e.is(EntityTypeTags.NOT_AFFECTED_BY_GEYSERS)
                && !(e instanceof Player p && p.getAbilities().flying);
    }

    private static Identifier advancement(String name) {
        return Identifier.fromNamespaceAndPath(MODID, "wilderness/" + name);
    }

    @SubscribeEvent
    static void onFall(LivingFallEvent event) {
        var data = event.getEntity().getPersistentData();
        long launched = data.getLongOr(LAUNCHED, -1);
        if (launched < 0) return;
        data.remove(LAUNCHED);
        if (event.getEntity().level().getGameTime() - launched <= SAFE_TICKS) event.setCanceled(true);
    }

    /** A hot bath: water over sinter warms you and slowly mends. */
    @SubscribeEvent
    static void onBathe(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0 || player.isSpectator()
                || !player.isInWater() || !inHotWater(player.level(), player.blockPosition())) return;
        player.setTicksFrozen(0);
        float body = Temperature.of(player);
        // +2 a second outpaces the drift towards the cold water's temperature
        if (body < Temperature.COMFORT) player.setData(Temperature.BODY, Math.min(Temperature.COMFORT, body + 2));
        if (player.tickCount % 80 == 0) player.heal(1);
        Kettle.award(player, advancement("geyser_bath"));
    }

    static boolean inHotWater(Level level, BlockPos feet) {
        for (int i = 0; i <= 4; i++) {
            if (level.getBlockState(feet.below(i)).getBlock() instanceof SinterBlock) return true;
        }
        return false;
    }
}
