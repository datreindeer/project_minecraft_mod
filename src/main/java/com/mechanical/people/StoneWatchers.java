package com.mechanical.people;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.PARTICLE_TYPES;

import java.util.List;
import java.util.function.Supplier;

import com.mechanical.Mechanical;
import com.mechanical.worldgen.Waystones;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Stone Watchers: the faction ({@link Tribe#WATCHERS}) that guards the waystones. One {@link StoneWatcher} stands
 * watch at every stone; they share one standing and one very hard quest line ({@link OakQuests.Line#WATCHERS}). Here: the registrations, their magic items, the rune particles they share with their stones, and who sees to
 * it that each stone has its Watcher. Data and art: scripts/gen_stone_watchers.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class StoneWatchers {
    public static final DeferredHolder<EntityType<?>, EntityType<StoneWatcher>> STONE_WATCHER = ENTITY_TYPES.registerEntityType(
            "stone_watcher", StoneWatcher::new, MobCategory.MISC, b -> b.sized(0.7F, 2.2F).eyeHeight(1.85F).clientTrackingRange(10).fireImmune());
    public static final DeferredItem<SpawnEggItem> SPAWN_EGG = ITEMS.registerItem("stone_watcher_spawn_egg", SpawnEggItem::new,
            p -> p.spawnEgg(STONE_WATCHER.get()));

    /** The ring and the Warden at a Large Corrupt Waystone, and what crawls out of it (CorruptWatcher, RiftWretch). */
    public static final DeferredHolder<EntityType<?>, EntityType<LostWatcher>> LOST_WATCHER = ENTITY_TYPES.registerEntityType(
            "lost_watcher", LostWatcher::new, MobCategory.MISC, b -> b.sized(0.8F, 1.7F).eyeHeight(1.3F).clientTrackingRange(8).fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<CorruptWatcher>> CORRUPT_WATCHER = ENTITY_TYPES.registerEntityType(
            "corrupt_watcher", CorruptWatcher::new, MobCategory.MISC, b -> b.sized(0.7F, 2.2F).eyeHeight(1.85F).clientTrackingRange(10).fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<RiftWretch>> RIFT_WRETCH = ENTITY_TYPES.registerEntityType(
            "rift_wretch", RiftWretch::new, MobCategory.MISC, b -> b.sized(0.7F, 0.8F).eyeHeight(0.55F).clientTrackingRange(8).fireImmune().noSave());

    /** A rune spark that drifts the way it was sent and twinkles out; tinted (client.people.RuneParticle). */
    public static final Supplier<ParticleType<ColorParticleOption>> RUNE_MOTE = rune("rune_mote");
    /** A rune spark that circles where it was born: "velocity" is (radius, rise per tick, start angle). */
    public static final Supplier<ParticleType<ColorParticleOption>> RUNE_ORBIT = rune("rune_orbit");

    /** Used up: you stand at the last waystone you used. */
    public static final DeferredItem<RecallItem> HOMEWARD_RUNE = ITEMS.registerItem("homeward_rune", p -> new RecallItem(p, true, 100),
            p -> p.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** The Watchers' last gift: the same, never used up, once every five minutes. */
    public static final DeferredItem<RecallItem> WATCHERS_HEART = ITEMS.registerItem("watchers_heart", p -> new RecallItem(p, false, 6000),
            p -> p.stacksTo(1).rarity(Rarity.EPIC));
    /** Worn round the neck, it marks every waystone on the map, found or not (map/MapNetwork). Trial 5's gift. */
    public static final DeferredItem<net.minecraft.world.item.Item> WAYSTONE_AMULET = ITEMS.registerSimpleItem("waystone_amulet",
            p -> p.stacksTo(1).rarity(Rarity.RARE));
    /** Shows the way to the nearest waystone. */
    public static final DeferredItem<WayfinderEye> WAYFINDER_EYE = ITEMS.registerItem("wayfinder_eye", WayfinderEye::new,
            p -> p.stacksTo(1).rarity(Rarity.RARE));

    private static Supplier<ParticleType<ColorParticleOption>> rune(String name) {
        return PARTICLE_TYPES.register(name, () -> new ParticleType<ColorParticleOption>(false) {
            @Override
            public MapCodec<ColorParticleOption> codec() {
                return ColorParticleOption.codec(this);
            }

            @Override
            public StreamCodec<? super RegistryFriendlyByteBuf, ColorParticleOption> streamCodec() {
                return ColorParticleOption.streamCodec(this);
            }
        });
    }

    public static ColorParticleOption mote(int rgb) {
        return ColorParticleOption.create(RUNE_MOTE.get(), 0xFF000000 | rgb);
    }

    public static ColorParticleOption orbit(int rgb) {
        return ColorParticleOption.create(RUNE_ORBIT.get(), 0xFF000000 | rgb);
    }

    public static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, id));
    }

    public static void init(IEventBus modEventBus) {
        StoneWatcherTest.init(modEventBus);
        CorruptWatcher.init();
        CorruptWaystoneTest.init(modEventBus);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(STONE_WATCHER.get(), StoneWatcher.createAttributes().build());
        event.put(CORRUPT_WATCHER.get(), StoneWatcher.createAttributes().build());
        event.put(RIFT_WRETCH.get(), RiftWretch.createAttributes().build());
    }

    // ---- one Watcher per stone ----

    /** The Watchers whose post is the stone with its lower half at {@code base}. */
    public static List<StoneWatcher> at(Level level, BlockPos base) {
        return level.getEntitiesOfClass(StoneWatcher.class, new AABB(base).inflate(24), w -> w.isAlive() && base.equals(w.post()));
    }

    /**
     * Gives the stone at {@code base} its Watcher if it has none. A Watcher never leaves its platform, so with the
     * entities round the stone loaded, "none near" means none: nothing needs saving. Returns the Watcher made, or null.
     */
    public static StoneWatcher ensure(ServerLevel level, BlockPos base) {
        for (int i = 0; i < 4; i++) // every chunk its patrol reaches
            if (!level.areEntitiesLoaded(ChunkPos.pack(base.offset(i < 2 ? -4 : 4, 0, i % 2 == 0 ? -4 : 4)))) return null;
        if (!at(level, base).isEmpty()) return null;
        return spawn(level, level, base, EntitySpawnReason.TRIGGERED);
    }

    /** Also straight from worldgen ({@code into} the region being generated), where nothing can be there yet. */
    public static StoneWatcher spawn(ServerLevelAccessor into, ServerLevel level, BlockPos base, EntitySpawnReason reason) {
        StoneWatcher w = STONE_WATCHER.get().create(level, reason);
        if (w == null) return null;
        // the stone may not have taken in worldgen; throwing there leaves the chunk unfinished and hangs the server
        if (!into.getBlockState(base).is(Waystones.WAYSTONE.get())) return null;
        Direction face = into.getBlockState(base).getValue(HorizontalDirectionalBlock.FACING);
        w.setUp(base, into.getBlockState(base).getValue(Waystones.LOOK));
        // it starts beside the stone: the spot in front of the runes is where travellers arrive
        Direction side = face.getClockWise();
        w.angle = Math.atan2(side.getStepZ(), side.getStepX());
        Vec3 at = StoneWatcher.path(base, w.angle);
        w.snapTo(at.x, at.y, at.z, face.toYRot(), 0);
        into.addFreshEntity(w);
        return w;
    }

    /** Every second round each player: no stone in sight is left without its platform and Watcher. */
    @SubscribeEvent
    static void tendStones(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0)
            Waystones.tendAround((ServerLevel) player.level(), player.blockPosition());
    }

    // ---- the magic items ----

    /** Right-click: back to the last waystone you used (Waystones.lastStone). */
    public static class RecallItem extends Item {
        private final boolean consumed;
        private final int cooldown;

        public RecallItem(Properties p, boolean consumed, int cooldown) {
            super(p);
            this.consumed = consumed;
            this.cooldown = cooldown;
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
            if (player.getCooldowns().isOnCooldown(stack)) return InteractionResult.FAIL;
            BlockPos to = sp.getData(Waystones.LAST_STONE);
            if (to.equals(BlockPos.ZERO) || server.dimension() != Level.OVERWORLD) {
                sp.sendOverlayMessage(Component.translatable("message.mechanical.recall." + (to.equals(BlockPos.ZERO) ? "no_stone" : "too_far")));
                return InteractionResult.FAIL;
            }
            if (Waystones.teleport(sp, server, to.getX(), to.getZ(), Direction.SOUTH) == null) {
                sp.sendOverlayMessage(Component.translatable("block.mechanical.waystone.no_room"));
                return InteractionResult.FAIL;
            }
            player.getCooldowns().addCooldown(stack, cooldown);
            if (consumed) stack.consume(1, player);
            return InteractionResult.SUCCESS;
        }
    }

    /** Right-click: a stream of rune sparks points to the nearest waystone, and the distance is told. */
    public static class WayfinderEye extends Item {
        public WayfinderEye(Properties p) {
            super(p);
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
            if (player.getCooldowns().isOnCooldown(stack)) return InteractionResult.FAIL;
            BlockPos to = server.dimension() == Level.OVERWORLD ? Waystones.nearest(server, player.position()) : null;
            if (to == null) {
                sp.sendOverlayMessage(Component.translatable("message.mechanical.wayfinder.nothing"));
                return InteractionResult.FAIL;
            }
            Vec3 from = player.getEyePosition().add(0, -0.3, 0);
            Vec3 dir = new Vec3(to.getX() + 0.5 - from.x, 0, to.getZ() + 0.5 - from.z);
            int distance = (int) Math.round(dir.length());
            dir = dir.normalize();
            for (int i = 2; i <= 24; i++) {
                Vec3 p = from.add(dir.scale(i * 0.35));
                server.sendParticles(mote(0x7FE0FF), p.x, p.y, p.z, 0, dir.x, 0.02, dir.z, 0.12);
            }
            sp.sendOverlayMessage(Component.translatable("message.mechanical.wayfinder.distance", distance));
            server.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 0.7F);
            player.getCooldowns().addCooldown(stack, 60);
            return InteractionResult.SUCCESS;
        }
    }

    private StoneWatchers() {}
}
