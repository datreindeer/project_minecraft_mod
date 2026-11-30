package com.mechanical.village;

import static com.mechanical.Mechanical.BLOCKS;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import com.google.common.collect.ImmutableSet;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.trading.TradeSet;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.TradeWithVillagerEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The town's seven craftsmen who trade (docs/villages-plan.md, docs/ages/03-iron-age.md "Stadens hantverkare"): each a
 * villager profession with its own job-site block that players can craft too. {@link #JOBS} is the list the town generator
 * furnishes houses from: profession id, job-site block, {@link Rarity} ({@link Job#blockState} gives the block state string).
 * Trades are data: data/mechanical/trade_set/&lt;id&gt;/level_1..5 over the villager_trade tags of the same name
 * (scripts/gen_town_trades.py, which also writes recipes, loot tables and lang). Models: scripts/gen_town_jobsite_models.py;
 * the villagers' clothes: scripts/gen_town_profession_textures.py. Test: {@link TownProfessionsTest}.
 */
@EventBusSubscriber(modid = MODID)
public final class TownProfessions {
    /** How often a town has the craftsman: common in most towns, uncommon in some, rare only now and then. */
    public enum Rarity { COMMON, UNCOMMON, RARE }

    /** One craftsman: profession id (entity.mechanical.villager.&lt;id&gt;), job-site block and its POI, the profession. */
    public record Job(String id, Rarity rarity, DeferredBlock<JobSiteBlock> block, DeferredHolder<PoiType, PoiType> poi,
                      DeferredHolder<VillagerProfession, VillagerProfession> profession) {
        /** The job-site block facing {@code facing} as a block state string, e.g. "mechanical:bread_oven[facing=south]". */
        public String blockState(Direction facing) {
            return MODID + ":" + block.getId().getPath() + "[facing=" + facing.getSerializedName() + "]";
        }
    }

    static final DeferredRegister<PoiType> POI_TYPES = DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, MODID);
    static final DeferredRegister<VillagerProfession> PROFESSIONS = DeferredRegister.create(Registries.VILLAGER_PROFESSION, MODID);

    private static final UnaryOperator<Block.Properties> WOOD = p -> p.mapColor(MapColor.WOOD).strength(2.0F).sound(SoundType.WOOD).noOcclusion();

    public static final Job BAKER = job("baker", "bread_oven", Rarity.COMMON, () -> SoundEvents.FURNACE_FIRE_CRACKLE,
            p -> p.mapColor(MapColor.COLOR_ORANGE).strength(2.5F).sound(SoundType.STONE).noOcclusion().lightLevel(s -> 6),
            new Vec3(10.6, 16, 11.75), box(0, 0, 0, 16, 3, 16), box(1, 3, 3, 15, 12, 15), box(4, 12, 6, 13, 16, 14));
    public static final Job INNKEEPER = job("innkeeper", "ale_keg", Rarity.COMMON, () -> SoundEvents.BARREL_OPEN, WOOD, null,
            box(1, 0, 1, 15, 13, 15), box(6, 13, 8, 11, 16, 12));
    public static final Job HERBALIST = job("herbalist", "herb_table", Rarity.UNCOMMON, () -> SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, WOOD, null,
            box(0, 0, 0, 16, 11, 16), box(0, 11, 7, 16, 16, 15));
    public static final Job BEEKEEPER = job("beekeeper", "apiary_bench", Rarity.UNCOMMON, () -> SoundEvents.BEEHIVE_WORK, WOOD, null,
            box(0, 0, 3, 16, 7, 14), box(1, 7, 3, 16, 15, 14));
    public static final Job MONEYCHANGER = job("moneychanger", "counting_table", Rarity.RARE, () -> SoundEvents.CHAIN_PLACE, WOOD, null,
            box(0, 0, 0, 16, 12, 16), box(0, 12, 9, 16, 16, 14));
    public static final Job GOLDSMITH = job("goldsmith", "goldsmiths_bench", Rarity.RARE, () -> SoundEvents.SMITHING_TABLE_USE,
            p -> p.mapColor(MapColor.WOOD).strength(2.5F).sound(SoundType.WOOD).noOcclusion().lightLevel(s -> 7), null,
            box(0, 0, 0, 16, 12, 16), box(1, 12, 2, 15, 16, 14));
    public static final Job MINSTREL = job("minstrel", "music_stand", Rarity.RARE, () -> SoundEvents.NOTE_BLOCK_GUITAR.value(), WOOD, null,
            box(2, 0, 2, 14, 2, 14), box(6, 2, 6, 10, 11, 10), box(2, 9, 4, 14, 16, 12), box(9, 0, 5, 16, 12, 10));

    /** All seven, common first. */
    public static final List<Job> JOBS = List.of(BAKER, INNKEEPER, HERBALIST, BEEKEEPER, MONEYCHANGER, GOLDSMITH, MINSTREL);

    /** The craftsmen of one rarity. */
    public static List<Job> of(Rarity rarity) {
        return JOBS.stream().filter(j -> j.rarity == rarity).toList();
    }

    private static VoxelShape box(double x0, double y0, double z0, double x1, double y1, double z1) {
        return Block.box(x0, y0, z0, x1, y1, z1);
    }

    private static Job job(String id, String blockId, Rarity rarity, Supplier<SoundEvent> sound, UnaryOperator<Block.Properties> props, Vec3 smoke,
                           VoxelShape... boxes) {
        VoxelShape north = Shapes.or(Shapes.empty(), boxes);
        DeferredBlock<JobSiteBlock> block = BLOCKS.registerBlock(blockId, p -> new JobSiteBlock(p, north, smoke), props);
        ITEMS.registerSimpleBlockItem(blockId, block);
        // like vanilla's job sites: one villager per block, found from right next to it
        DeferredHolder<PoiType, PoiType> poi = POI_TYPES.register(blockId,
                () -> new PoiType(Set.copyOf(block.get().getStateDefinition().getPossibleStates()), 1, 1));
        ResourceKey<PoiType> poiKey = poi.getKey();
        DeferredHolder<VillagerProfession, VillagerProfession> profession = PROFESSIONS.register(id, () -> {
            Int2ObjectMap<ResourceKey<TradeSet>> trades = new Int2ObjectOpenHashMap<>();
            for (int level = 1; level <= 5; level++)
                trades.put(level, ResourceKey.create(Registries.TRADE_SET, Identifier.fromNamespaceAndPath(MODID, id + "/level_" + level)));
            return new VillagerProfession(Component.translatable("entity." + MODID + ".villager." + id), h -> h.is(poiKey), h -> h.is(poiKey),
                    ImmutableSet.of(), ImmutableSet.of(), sound.get(), trades);
        });
        return new Job(id, rarity, block, poi, profession);
    }

    /** Every Craft in Town (wilderness/town_craftsmen): one criterion per craftsman traded with. */
    @SubscribeEvent
    static void onTrade(TradeWithVillagerEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer
                || !(event.getAbstractVillager() instanceof Villager villager)) return;
        for (Job job : JOBS) {
            if (!villager.getVillagerData().profession().is(job.profession().getKey())) continue;
            var advancement = player.level().getServer().getAdvancements().get(Identifier.fromNamespaceAndPath(MODID, "wilderness/town_craftsmen"));
            if (advancement != null) player.getAdvancements().award(advancement, job.id());
        }
    }

    public static void init(IEventBus modEventBus) {
        POI_TYPES.register(modEventBus);
        PROFESSIONS.register(modEventBus);
        TownProfessionsTest.init(modEventBus);
        StorageBarrel.init();
    }

    private TownProfessions() {}
}
