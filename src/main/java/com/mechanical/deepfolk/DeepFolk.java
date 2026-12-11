package com.mechanical.deepfolk;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;

import com.mechanical.Mechanical;
import com.mechanical.worldgen.Deep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The folk of the deep (docs/caves-upgrade-plan.md phase 4b): the {@link Dwarf} traders in their lit halls in the Deep Rock
 * band (worldgen DwarfHall), the hostile {@link Muspel} fire folk in the Underworld's halls (biome spawns, gen_deep_folk.py),
 * and {@link Surt} the fire giant on his throne in a burnt hall by the lava sea (worldgen SurtLair, one per region).
 * Muspels leave Muspel Embers (a hot fuel, Fire Charges); Surt the Shard of Surt's Sword, which keeps the fire off the one
 * holding it. Data: scripts/gen_deep_folk.py; models, skins and icons: scripts/gen_deep_folk_textures.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class DeepFolk {
    public static final DeferredHolder<EntityType<?>, EntityType<Dwarf>> DWARF = ENTITY_TYPES.registerEntityType(
            "dwarf", Dwarf::new, MobCategory.MISC, b -> b.sized(0.75F, 1.35F).eyeHeight(1.1F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<Muspel>> MUSPEL = ENTITY_TYPES.registerEntityType(
            "muspel", Muspel::new, MobCategory.MONSTER, b -> b.sized(0.7F, 1.8F).eyeHeight(1.55F).fireImmune().clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<Surt>> SURT = ENTITY_TYPES.registerEntityType(
            "surt", Surt::new, MobCategory.MONSTER, b -> b.sized(1.8F, 5.2F).eyeHeight(4.6F).fireImmune().clientTrackingRange(12));

    /** Off a Muspel: a cinder that never quite goes out. A hot fuel (Clay Kiln and Bloomery: 1100° without bellows), and Fire Charges. */
    public static final DeferredItem<Item> MUSPEL_EMBER = ITEMS.registerSimpleItem("muspel_ember", p -> p.fireResistant().rarity(Rarity.UNCOMMON));
    /** Off Surt: a piece of his black blade, still hot. Held in either hand it keeps fire and lava off (Fire Resistance). */
    public static final DeferredItem<Item> SURT_SWORD_SHARD = ITEMS.registerSimpleItem("surt_sword_shard",
            p -> p.stacksTo(1).rarity(Rarity.EPIC).fireResistant());

    public static final DeferredItem<SpawnEggItem> DWARF_SPAWN_EGG = egg("dwarf_spawn_egg", DWARF);
    public static final DeferredItem<SpawnEggItem> MUSPEL_SPAWN_EGG = egg("muspel_spawn_egg", MUSPEL);
    public static final DeferredItem<SpawnEggItem> SURT_SPAWN_EGG = egg("surt_spawn_egg", SURT);

    /** The Deep Rock band the dwarves keep (below the deepslate mix, above the Underworld's roof). */
    public static final int BAND_TOP = -60, BAND_BOTTOM = -78;
    /** Muspels only spawn this far down: in the halls, never in the band or the roof. */
    public static final int MUSPEL_TOP = -96;
    /** How long the shard's Fire Resistance lasts once refreshed (it is refreshed every second while held). */
    static final int SHARD_TICKS = 60;

    private static DeferredItem<SpawnEggItem> egg(String name, DeferredHolder<EntityType<?>, ? extends EntityType<?>> type) {
        return ITEMS.registerItem(name, SpawnEggItem::new, p -> p.spawnEgg(type.get()));
    }

    /** Registers everything (class load); call from the mod constructor. */
    public static void init() {}

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(DWARF.get(), Dwarf.createAttributes().build());
        event.put(MUSPEL.get(), Muspel.createAttributes().build());
        event.put(SURT.get(), Surt.createAttributes().build());
    }

    @SubscribeEvent
    static void spawnRules(RegisterSpawnPlacementsEvent event) {
        event.register(MUSPEL.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (t, level, reason, pos, random) -> muspelCanSpawn(level, pos), RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    /**
     * Where a Muspel may spawn: in the Underworld's halls (below {@link #MUSPEL_TOP}, the overworld only), on a sturdy floor
     * with room to stand, not in a fluid. Light doesn't matter: they are fire.
     */
    public static boolean muspelCanSpawn(LevelReader level, BlockPos pos) {
        if (!muspelDepth(pos.getY())) return false;
        if (level instanceof Level l && l.dimension() != Level.OVERWORLD) return false;
        BlockPos below = pos.below();
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty() && level.getFluidState(pos.above()).isEmpty()
                && level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    /** The Muspels' depth: the Underworld's halls, above the lava sea's bed. */
    public static boolean muspelDepth(int y) {
        return y < MUSPEL_TOP && y > Deep.LAVA_LEVEL - 4;
    }

    /** The shard in either hand: Fire Resistance, refreshed once a second. */
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0) shardWard(player);
    }

    /** Fire Resistance for {@link #SHARD_TICKS} if {@code who} holds the shard. */
    static void shardWard(net.minecraft.world.entity.LivingEntity who) {
        if (who.getMainHandItem().is(SURT_SWORD_SHARD.get()) || who.getOffhandItem().is(SURT_SWORD_SHARD.get()))
            who.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, SHARD_TICKS, 0, true, false, true));
    }

    /** Grants mechanical:iron_age/{@code id} (criterion "done", by_code in gen_advancements.py). */
    static void award(ServerPlayer player, String id) {
        if (player instanceof net.neoforged.neoforge.common.util.FakePlayer) return;
        var holder = player.level().getServer().getAdvancements().get(net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "iron_age/" + id));
        if (holder != null) player.getAdvancements().award(holder, "done");
    }

    private DeepFolk() {}
}
