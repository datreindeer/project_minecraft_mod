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
 * The people of the noble quarter, the shops, the forecourt, what lies under the city and the Eastern Craft Market (type {@code capital_citizen}, a
 * {@link CitizenRole} each): a {@link CapitalWorker} in all but looks and words, like {@link CapitalTownsperson}.
 * {@link #variant()} packs role (bits 0-7), gender (bit 8) and skin (bits 9+). The Capital does not set any of them out: spawn egg only.
 * Model, skins and key frames: scripts/gen_capital_citizens.py.
 */
public class CapitalCitizen extends CapitalWorker {
    public static final DeferredHolder<EntityType<?>, EntityType<CapitalCitizen>> CITIZEN = ENTITY_TYPES.registerEntityType("capital_citizen",
            CapitalCitizen::new, MobCategory.MISC, b -> b.sized(0.6F, 1.85F).eyeHeight(1.68F).clientTrackingRange(10).fireImmune());
    public static final DeferredItem<SpawnEggItem> CITIZEN_EGG = ITEMS.registerItem("capital_citizen_spawn_egg", SpawnEggItem::new, p -> p.spawnEgg(CITIZEN.get()));

    public CapitalCitizen(EntityType<? extends CapitalCitizen> type, Level level) {
        super(type, level);
    }

    public static void init() {}

    public static int encode(CitizenRole role, boolean female, int skin) {
        return role.ordinal() | (female ? 1 << 8 : 0) | (Math.floorMod(skin, CitizenRole.SKINS) << 9);
    }

    public CitizenRole role() {
        return CitizenRole.of(variant() & 0xFF);
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        SynchedEntityData data = this.entityData; // called from the constructors before it exists
        return data != null && CitizenRole.of(Math.max(0, data.get(VARIANT)) & 0xFF).child()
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
            CitizenRole[] all = CitizenRole.values();
            entityData.set(VARIANT, encode(all[random.nextInt(all.length)], random.nextBoolean(), random.nextInt(CitizenRole.SKINS)));
        }
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    /** Like {@link CapitalWorker#spawn}: one stop is a post, more a route. */
    public static @Nullable CapitalCitizen spawn(ServerLevelAccessor level, CitizenRole role, boolean female, int skin, List<BlockPos> stops, List<Integer> yaws) {
        return place(level, CITIZEN.get().create(level.getLevel(), EntitySpawnReason.STRUCTURE), encode(role, female, skin), stops, yaws);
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
