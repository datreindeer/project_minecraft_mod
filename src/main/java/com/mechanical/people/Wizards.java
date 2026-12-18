package com.mechanical.people;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;

import com.mechanical.Mechanical;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Wizard Order's Wizards (TODO BIG #3, docs/caplings-and-wizards-plan.md): registrations. A creature spawn (chunk
 * generation only, weight 1, one at a time) on open ground in every land but the desert (data/.../add_wizard.json),
 * never inside The Old Ward (WardLine.mayBeInside).
 * The entity: {@link Wizard}. Art, spawn egg and lang: scripts/gen_wizards.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Wizards {
    public static final DeferredHolder<EntityType<?>, EntityType<Wizard>> WIZARD = ENTITY_TYPES.registerEntityType(
            "wizard", Wizard::new, MobCategory.CREATURE, b -> b.sized(0.6F, 1.95F).eyeHeight(1.7F).clientTrackingRange(10));
    /** A town's resident Wizard: the same Wizard, drawn as a villager (TownWizard). */
    public static final DeferredHolder<EntityType<?>, EntityType<TownWizard>> TOWN_WIZARD = ENTITY_TYPES.registerEntityType(
            "town_wizard", TownWizard::new, MobCategory.MISC, b -> b.sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10));
    /** The Guild Master of the Mage Guild (GuildMaster): a spawn egg, and the one the Capital sets at its Mage Guild. */
    public static final DeferredHolder<EntityType<?>, EntityType<GuildMaster>> GUILD_MASTER = ENTITY_TYPES.registerEntityType(
            "guild_master", GuildMaster::new, MobCategory.MISC, b -> b.sized(0.6F, 1.95F).eyeHeight(1.7F).clientTrackingRange(10));
    /** Eldrin of the main quest: the one in his house near the World Spawn (worldgen.EldrinHouse). */
    public static final DeferredHolder<EntityType<?>, EntityType<Eldrin>> ELDRIN = ENTITY_TYPES.registerEntityType(
            "eldrin", Eldrin::new, MobCategory.MISC, b -> b.sized(0.6F, 1.95F).eyeHeight(1.7F).clientTrackingRange(10));
    public static final DeferredItem<SpawnEggItem> GUILD_MASTER_SPAWN_EGG = ITEMS.registerItem("guild_master_spawn_egg", SpawnEggItem::new,
            p -> p.spawnEgg(GUILD_MASTER.get()));
    public static final DeferredItem<SpawnEggItem> WIZARD_SPAWN_EGG = ITEMS.registerItem("wizard_spawn_egg", SpawnEggItem::new,
            p -> p.spawnEgg(WIZARD.get()));

    /** Game time at which this player may be taken home by a Wizard again. */
    public static final java.util.function.Supplier<net.neoforged.neoforge.attachment.AttachmentType<Long>> HOME_READY = Mechanical.ATTACHMENTS.register(
            "wizard_home_ready", () -> net.neoforged.neoforge.attachment.AttachmentType.<Long>builder(() -> 0L)
                    .serialize(com.mojang.serialization.Codec.LONG.fieldOf("t")).build());

    /** A member of the Mage Guild (paid the Guild Master, GuildMaster#join): the player's own, kept through death. */
    public static final java.util.function.Supplier<net.neoforged.neoforge.attachment.AttachmentType<Boolean>> MAGE_GUILD = Mechanical.ATTACHMENTS.register(
            "mage_guild", () -> net.neoforged.neoforge.attachment.AttachmentType.<Boolean>builder(() -> false)
                    .serialize(com.mojang.serialization.Codec.BOOL.fieldOf("member")).copyOnDeath().build());

    public static boolean guildMember(net.minecraft.world.entity.player.Player player) {
        return player.getData(MAGE_GUILD);
    }

    public static void init(IEventBus modEventBus) {
        MagicGoods.init();
        FisherFolk.init();
        WizardTest.init(modEventBus);
        com.mechanical.worldgen.EldrinTest.init(modEventBus);
        com.mechanical.worldgen.FisherLandingTest.init(modEventBus);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(WIZARD.get(), Wizard.createAttributes().build());
        event.put(TOWN_WIZARD.get(), Wizard.createAttributes().build());
        event.put(GUILD_MASTER.get(), GuildMaster.createAttributes().build());
        event.put(ELDRIN.get(), Wizard.createAttributes().build());
    }

    @SubscribeEvent
    static void spawnRules(RegisterSpawnPlacementsEvent event) {
        event.register(WIZARD.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (t, l, r, pos, rnd) -> l.canSeeSky(pos) && l.getRawBrightness(pos, 0) > 8
                        && !(l instanceof net.minecraft.world.level.WorldGenLevel g && com.mechanical.worldgen.WardLine.mayBeInside(g, pos.getX(), pos.getZ())),
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    /** Towns whose Wizard died: where he kept to and the day he died, until a new one takes the seat (like TownMayor.Seat). */
    public static final class Seat extends net.minecraft.world.level.saveddata.SavedData {
        public static final int DAYS_TO_REPLACE = 3;

        record Empty(net.minecraft.core.BlockPos hall, long since) {
            static final com.mojang.serialization.Codec<Empty> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(i -> i.group(
                    net.minecraft.core.BlockPos.CODEC.fieldOf("hall").forGetter(Empty::hall),
                    com.mojang.serialization.Codec.LONG.fieldOf("since").forGetter(Empty::since)).apply(i, Empty::new));
        }

        static final com.mojang.serialization.Codec<Seat> CODEC = com.mojang.serialization.Codec.unboundedMap(
                net.minecraft.core.UUIDUtil.STRING_CODEC, Empty.CODEC).xmap(Seat::new, s -> s.empty);
        static final net.minecraft.world.level.saveddata.SavedDataType<Seat> TYPE = new net.minecraft.world.level.saveddata.SavedDataType<>(
                net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "town_wizards"), () -> new Seat(java.util.Map.of()), CODEC);
        final java.util.Map<java.util.UUID, Empty> empty;

        Seat(java.util.Map<java.util.UUID, Empty> empty) {
            this.empty = new java.util.HashMap<>(empty);
        }

        public static Seat get(net.minecraft.server.level.ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
        }

        void vacate(java.util.UUID town, net.minecraft.core.BlockPos hall, net.minecraft.server.level.ServerLevel level) {
            empty.put(town, new Empty(hall, com.mechanical.Calendar.day(level.getOverworldClockTime())));
            setDirty();
        }

        /** Seats empty long enough get a new Wizard, once someone is near enough for the spot to be loaded. */
        public void fill(net.minecraft.server.level.ServerLevel level) {
            long today = com.mechanical.Calendar.day(level.getOverworldClockTime());
            var it = empty.entrySet().iterator();
            while (it.hasNext()) {
                var e = it.next();
                net.minecraft.core.BlockPos hall = e.getValue().hall();
                if (today < e.getValue().since() + DAYS_TO_REPLACE || !level.isLoaded(hall) || level.getNearestPlayer(hall.getX(), hall.getY(), hall.getZ(), 96, false) == null)
                    continue;
                if (arrive(level, e.getKey(), hall) != null) {
                    it.remove();
                    setDirty();
                }
            }
        }

        /** Whether {@code town}'s Wizard died and the seat still waits for the next. */
        public boolean vacant(java.util.UUID town) {
            return empty.containsKey(town);
        }

        /** A new resident Wizard of {@code town}, standing at {@code hall}: in a town land a man like its people (docs/town-lands-plan.md), else drawn as a villager. */
        public static Wizard arrive(net.minecraft.server.level.ServerLevel level, java.util.UUID town, net.minecraft.core.BlockPos hall) {
            boolean land = com.mechanical.village.TownLands.at(level, hall) != null;
            Wizard w = (land ? WIZARD.get() : TOWN_WIZARD.get()).create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
            if (w == null) return null;
            w.snapTo(hall.getX() + 0.5, hall.getY(), hall.getZ() + 0.5, 0, 0);
            w.finalizeSpawn(level, level.getCurrentDifficultyAt(hall), net.minecraft.world.entity.EntitySpawnReason.EVENT, null);
            w.setPersistenceRequired();
            w.settle(hall);
            w.setTown(town);
            level.addFreshEntity(w);
            return w;
        }
    }

    /** Empty seats are filled now and then (TownFolk.onLevelTick calls this). */
    public static void fillSeats(net.minecraft.server.level.ServerLevel level) {
        Seat.get(level).fill(level);
    }

    private Wizards() {}
}
