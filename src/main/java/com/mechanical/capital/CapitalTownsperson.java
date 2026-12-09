package com.mechanical.capital;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;

import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The people of the Capital's special places (type {@code capital_townsperson}, a {@link TownRole} each): a {@link CapitalWorker} in all
 * but looks and words, so it keeps a post or walks stops, has the same modes (0 break, 1 walking, 2 at work), is a harmless placeholder
 * and is saved the same way. {@link #variant()} packs role (bits 0-7), gender (bit 8) and skin (bits 9+).
 * Model, skins and key frames: scripts/gen_capital_places.py; set by {@link CapitalPlacesSpawns}.
 */
public class CapitalTownsperson extends CapitalWorker {
    public static final DeferredHolder<EntityType<?>, EntityType<CapitalTownsperson>> TOWN = ENTITY_TYPES.registerEntityType("capital_townsperson",
            CapitalTownsperson::new, MobCategory.MISC, b -> b.sized(0.6F, 1.85F).eyeHeight(1.68F).clientTrackingRange(10).fireImmune());
    public static final DeferredItem<SpawnEggItem> TOWN_EGG = ITEMS.registerItem("capital_townsperson_spawn_egg", SpawnEggItem::new, p -> p.spawnEgg(TOWN.get()));

    public CapitalTownsperson(EntityType<? extends CapitalTownsperson> type, Level level) {
        super(type, level);
    }

    public static void init() {}

    public static int encode(TownRole role, boolean female, int skin) {
        return role.ordinal() | (female ? 1 << 8 : 0) | (Math.floorMod(skin, TownRole.SKINS) << 9);
    }

    public TownRole role() {
        return TownRole.of(variant() & 0xFF);
    }

    /** The urchin is a child. */
    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        SynchedEntityData data = this.entityData; // called from the constructors before it exists
        return data != null && (Math.max(0, data.get(VARIANT)) & 0xFF) == TownRole.URCHIN.ordinal()
                ? EntityDimensions.scalable(0.45F, 1.3F).withEyeHeight(1.18F)
                : super.getDefaultDimensions(pose);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (VARIANT.equals(key)) refreshDimensions();
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
        if (entityData.get(VARIANT) < 0) {
            TownRole[] all = TownRole.values();
            entityData.set(VARIANT, encode(all[random.nextInt(all.length)], random.nextBoolean(), random.nextInt(TownRole.SKINS)));
        }
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    /** Like {@link CapitalWorker#spawn}: one stop is a post, more a route. */
    public static @Nullable CapitalTownsperson spawn(ServerLevelAccessor level, TownRole role, boolean female, int skin, List<BlockPos> stops, List<Integer> yaws) {
        return spawn(level, role, female, skin, stops, yaws, false);
    }

    /** The same; {@code placed} for one a build sets at real furniture (see {@link #placed()}). */
    static @Nullable CapitalTownsperson spawn(ServerLevelAccessor level, TownRole role, boolean female, int skin, List<BlockPos> stops, List<Integer> yaws, boolean placed) {
        return place(level, TOWN.get().create(level.getLevel(), EntitySpawnReason.STRUCTURE), placed(encode(role, female, skin), placed), stops, yaws);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp) {
            hold = 100; // halts to hear them out
            getNavigation().stop();
            com.mechanical.people.TribeDialog.open(sp, this, Component.translatable(role().line(random.nextBoolean())), 0);
        }
        return InteractionResult.SUCCESS;
    }
}
