package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.TradeSet;
import net.minecraft.world.item.trading.VillagerTrade;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * town_professions: every town craftsman ({@link TownProfessions#JOBS}) has its job-site block as an acquirable job site
 * (every facing), five levels of trade sets that each make real offers from their trades, and jobless villagers set down
 * among the seven blocks really take all seven jobs.
 */
@EventBusSubscriber(modid = MODID)
public final class TownProfessionsTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String NAME = "town_professions";

    static {
        TEST_FUNCTIONS.register(NAME, () -> TownProfessionsTest::test);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, NAME), new TestEnvironmentDefinition.AllOf(List.of()));
        ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, NAME));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, NAME), new FunctionGameTestInstance(key, TestArea.of(env, 2400, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(NAME + ": " + what);
    }

    private static void test(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var tradeSets = level.registryAccess().lookupOrThrow(Registries.TRADE_SET);
        Villager probe = h.spawnWithNoFreeWill(EntityTypes.VILLAGER, 1, 1, 15);
        LootContext loot = new LootContext.Builder(new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, probe.position())
                .withParameter(LootContextParams.THIS_ENTITY, probe).withParameter(LootContextParams.ADDITIONAL_COST_COMPONENT_ALLOWED, Unit.INSTANCE)
                .create(LootContextParamSets.VILLAGER_TRADE)).create(Optional.empty());
        for (TownProfessions.Job job : TownProfessions.JOBS) {
            VillagerProfession profession = job.profession().get();
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                BlockState state = job.block().get().defaultBlockState().setValue(JobSiteBlock.FACING, facing);
                Optional<Holder<PoiType>> poi = PoiTypes.forState(state);
                check(h, poi.isPresent() && poi.get().is(job.poi().getKey()), job.id() + ": " + state + " is its point of interest");
                check(h, poi.get().is(PoiTypeTags.ACQUIRABLE_JOB_SITE), job.id() + ": its block is an acquirable job site");
                check(h, profession.heldJobSite().test(poi.get()) && profession.acquirableJobSite().test(poi.get()), job.id() + ": the profession takes its block");
            }
            check(h, job.blockState(Direction.SOUTH).equals(MODID + ":" + job.block().getId().getPath() + "[facing=south]"), job.id() + ": block state string");
            for (int lvl = 1; lvl <= 5; lvl++) {
                ResourceKey<TradeSet> key = profession.tradeSetsByLevel().get(lvl);
                check(h, key != null, job.id() + ": a trade set for level " + lvl);
                Optional<TradeSet> set = tradeSets.getOptional(key);
                check(h, set.isPresent(), job.id() + ": trade set " + key.identifier() + " is loaded");
                check(h, set.get().trades().size() >= 2, job.id() + ": level " + lvl + " has at least two trades, got " + set.get().trades().size());
                for (Holder<VillagerTrade> trade : set.get().trades()) {
                    MerchantOffer offer = trade.value().getOffer(loot);
                    check(h, offer != null && !offer.getResult().isEmpty() && !offer.getCostA().isEmpty(),
                            job.id() + ": level " + lvl + " trade " + trade.getRegisteredName() + " makes an offer");
                }
            }
            // a villager given the profession gets level 1 offers through vanilla's own path
            Villager v = h.spawnWithNoFreeWill(EntityTypes.VILLAGER, 1, 1, 13);
            v.setVillagerData(v.getVillagerData().withProfession(level.registryAccess(), job.profession().getKey()));
            check(h, v.getOffers().size() >= 2, job.id() + ": a level 1 villager has offers, got " + v.getOffers().size());
            v.discard();
        }
        probe.discard();

        // jobless villagers among the seven blocks take all seven jobs
        for (int x = 0; x <= 16; x++)
            for (int z = 0; z <= 16; z++) h.setBlock(x, 0, z, Blocks.STONE_BRICKS);
        List<Villager> folk = new ArrayList<>();
        for (int i = 0; i < TownProfessions.JOBS.size(); i++) {
            h.setBlock(new BlockPos(2 + i * 2, 1, 4), TownProfessions.JOBS.get(i).block().get().defaultBlockState().setValue(JobSiteBlock.FACING, Direction.SOUTH));
            Villager v = h.spawn(EntityTypes.VILLAGER, 2 + i * 2, 1, 7);
            v.setVillagerData(v.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.NONE));
            v.setAge(0);
            folk.add(v);
        }
        h.succeedWhen(() -> {
            Set<String> taken = new HashSet<>();
            for (Villager v : folk) v.getVillagerData().profession().unwrapKey().ifPresent(k -> taken.add(k.identifier().toString()));
            for (TownProfessions.Job job : TownProfessions.JOBS)
                check(h, taken.contains(MODID + ":" + job.id()), "a villager takes the " + job.id() + " job (so far: " + taken + ")");
        });
    }

    private TownProfessionsTest() {}
}
