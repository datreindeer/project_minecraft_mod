package com.mechanical.hostile;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import java.util.List;

import com.mechanical.Butchery;
import com.mechanical.Mechanical;
import com.mechanical.people.MagicGoods;
import com.mechanical.village.TownGuard;
import com.mechanical.worldgen.WardLine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Hostile creatures of the day (docs/hostile-mobs-plan.md): registrations, and how the {@link MotherPhantom} arrives.
 * Data, lang and textures: scripts/gen_mother_phantom.py.
 */
@EventBusSubscriber(modid = MODID)
public final class HostileMobs {
    public static final DeferredHolder<EntityType<?>, EntityType<MotherPhantom>> MOTHER_PHANTOM = ENTITY_TYPES.registerEntityType("mother_phantom",
            MotherPhantom::new, MobCategory.MONSTER, b -> b.sized(3.0F, 1.5F).eyeHeight(0.8F).clientTrackingRange(12));
    public static final DeferredHolder<EntityType<?>, EntityType<PhantomFang>> PHANTOM_FANG = ENTITY_TYPES.registerEntityType("phantom_fang",
            PhantomFang::new, MobCategory.MISC, b -> b.noLootTable().sized(0.5F, 0.5F).clientTrackingRange(8).updateInterval(2));

    /** Always one in her body: the head of the {@link #FANG_SPEAR}. */
    public static final DeferredItem<Item> MOTHERS_FANG = ITEMS.registerSimpleItem("mothers_fang", p -> p.rarity(Rarity.RARE));
    public static final TagKey<Item> FANG_REPAIRS = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MODID, "repairs_fang_spear"));
    /** Steel's bite and timing, about half its wear. Mended with Phantom Leather. */
    public static final ToolMaterial FANG = new ToolMaterial(BlockTags.INCORRECT_FOR_IRON_TOOL, 1100, 6.0F, 2.5F, 14, FANG_REPAIRS);
    public static final DeferredItem<Item> FANG_SPEAR = ITEMS.registerSimpleItem("fang_spear",
            p -> p.spear(FANG, 1.0F, 1.05F, 0.55F, 2.25F, 10.0F, 6.5F, 5.1F, 10.5F, 4.6F).rarity(Rarity.RARE));
    public static final DeferredItem<SpawnEggItem> MOTHER_PHANTOM_SPAWN_EGG = ITEMS.registerItem("mother_phantom_spawn_egg", SpawnEggItem::new,
            p -> p.spawnEgg(MOTHER_PHANTOM.get()));

    /** Mountains and open plains: where the Mother Phantom hunts. */
    public static final TagKey<Biome> HUNTING_GROUNDS = TagKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath(MODID, "has_mother_phantom"));

    /** Once a minute by day, each player under open sky in her lands: 1 in this many. */
    static final int ARRIVE_ONE_IN = 40;
    static final int MIN_FROM_ORIGIN = 1000, ALONE_RANGE = 256, TOWN_RANGE = 96, ARRIVE_FROM = 56;

    public static void init(IEventBus modEventBus) {
        Butchery.alwaysCarcass(MOTHER_PHANTOM);
        Butchery.register(MOTHER_PHANTOM::get, new Butchery.Yield(() -> Items.ROTTEN_FLESH, 2, 4,
                List.of(new Butchery.Extra(Mechanical.RAW_PHANTOM_HIDE, 1.0F, 4, 6)),
                List.of(new Butchery.Extra(MOTHERS_FANG, 1.0F, 1, 1), new Butchery.Extra(MagicGoods.PHANTOM_EYE, 1.0F, 1, 1),
                        new Butchery.Extra(MagicGoods.RUNE_OF_BROOD, 1.0F, 3, 5), new Butchery.Extra(() -> Items.PHANTOM_MEMBRANE, 1.0F, 2, 4))));
        MotherPhantomTest.init(modEventBus);
        DraugrTest.init(modEventBus);
        NightMagic.init();
        NightMagicTest.init(modEventBus);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(MOTHER_PHANTOM.get(), MotherPhantom.createAttributes().build());
    }

    /** Her brood never picks its own prey: she sends them (also after a reload). */
    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Phantom p && MotherPhantom.isBrood(p)) p.targetSelector.removeAllGoals(g -> true);
    }

    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 1200 != 0
                || level.isDarkOutside() || level.getDifficulty() == Difficulty.PEACEFUL || !level.getGameRules().get(GameRules.SPAWN_MONSTERS)) return;
        for (ServerPlayer p : level.players()) {
            if (level.getRandom().nextInt(ARRIVE_ONE_IN) == 0 && hunts(level, p)) arrive(level, p);
        }
    }

    /** Whether she may come for this player: in her lands, under open sky, away from the start, the towns and other Mothers. */
    static boolean hunts(ServerLevel level, ServerPlayer p) {
        BlockPos at = p.blockPosition();
        return !p.isCreative() && !p.isSpectator() && far(p.getX(), p.getZ()) && level.canSeeSky(at) && level.getBiome(at).is(HUNTING_GROUNDS)
                && !WardLine.mayBeInside(level, p.getX(), p.getZ())
                && level.getEntitiesOfClass(MotherPhantom.class, p.getBoundingBox().inflate(ALONE_RANGE)).isEmpty()
                && level.getEntitiesOfClass(TownGuard.class, p.getBoundingBox().inflate(TOWN_RANGE)).isEmpty();
    }

    static boolean far(double x, double z) {
        return x * x + z * z >= (double) MIN_FROM_ORIGIN * MIN_FROM_ORIGIN;
    }

    /** She comes in from {@link #ARRIVE_FROM} blocks away, high up, and passes over the player before she strikes. Null if the ground refused her. */
    static MotherPhantom arrive(ServerLevel level, ServerPlayer p) {
        float a = level.getRandom().nextFloat() * Mth.TWO_PI;
        int x = Mth.floor(p.getX() + Mth.cos(a) * ARRIVE_FROM), z = Mth.floor(p.getZ() + Mth.sin(a) * ARRIVE_FROM);
        BlockPos at = new BlockPos(x, 0, z);
        if (!level.isPositionEntityTicking(at)) return null;
        at = at.atY(Math.max(p.getBlockY() + 28, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) + 16));
        MotherPhantom mother = MOTHER_PHANTOM.get().create(level, EntitySpawnReason.NATURAL);
        if (mother == null) return null;
        mother.snapTo(x + 0.5, at.getY(), z + 0.5, (float) Math.toDegrees(a) + 90, 0); // facing the player
        EventHooks.finalizeMobSpawn(mother, level, level.getCurrentDifficultyAt(at), EntitySpawnReason.NATURAL, null);
        if (mother.isSpawnCancelled() || !level.addFreshEntity(mother)) return null;
        mother.hunt(p);
        return mother;
    }

    private HostileMobs() {}
}
