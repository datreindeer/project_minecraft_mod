package com.mechanical.hostile;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mechanical.BloodMoon;
import com.mechanical.Butchery;
import com.mechanical.magic.SpellBolt;
import com.mechanical.magic.SpellParticles;
import com.mechanical.people.MagicGoods;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The magic of the night (docs/hostile-mobs-plan.md section 6): the {@link Necromancer}, the {@link RunicDraugr}, the {@link Mara}
 * and the {@link Gast}. They come among the night's extra monsters (NightDangers#spawnExtra) and bring Arcane Dust and, now and
 * then, a rune (magic.RuneDrops). Models, skins, eggs, loot: scripts/gen_night_magic.py.
 */
@EventBusSubscriber(modid = MODID)
public final class NightMagic {
    public static final DeferredHolder<EntityType<?>, EntityType<Necromancer>> NECROMANCER = ENTITY_TYPES.registerEntityType("necromancer",
            Necromancer::new, MobCategory.MONSTER, b -> b.sized(0.7F, 2.1F).eyeHeight(1.8F).clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<RunicDraugr>> RUNIC_DRAUGR = ENTITY_TYPES.registerEntityType("runic_draugr",
            RunicDraugr::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.95F).eyeHeight(1.74F).clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<Mara>> MARA = ENTITY_TYPES.registerEntityType("mara",
            Mara::new, MobCategory.MONSTER, b -> b.sized(0.7F, 2.1F).eyeHeight(1.75F).clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<Gast>> GAST = ENTITY_TYPES.registerEntityType("gast",
            Gast::new, MobCategory.MONSTER, b -> b.sized(0.7F, 1.6F).eyeHeight(1.35F).clientTrackingRange(8));
    public static final List<DeferredItem<SpawnEggItem>> EGGS = List.of(egg("necromancer", NECROMANCER), egg("runic_draugr", RUNIC_DRAUGR), egg("mara", MARA), egg("gast", GAST));

    /** Came with the night, goes with it. */
    public static final String NIGHT_TAG = "mechanical.night_magic";
    /** One in this many of the night's extra monsters is one of these; more often the Mara for one who sleeps. None the first {@link #QUIET_NIGHTS}. */
    static final int ONE_IN = 9, SLEEPER_ONE_IN = 4, QUIET_NIGHTS = 3;
    static final String GRAVE_BOLT = "grave_bolt", THROWN_RUNE = "thrown_rune";

    private static <T extends net.minecraft.world.entity.Mob> DeferredItem<SpawnEggItem> egg(String name, DeferredHolder<EntityType<?>, EntityType<T>> type) {
        return ITEMS.registerItem(name + "_spawn_egg", SpawnEggItem::new, p -> p.spawnEgg(type.get()));
    }

    static void init() {
        Butchery.alwaysCarcass(RUNIC_DRAUGR);
        Butchery.register(RUNIC_DRAUGR::get, new Butchery.Yield(() -> Items.ROTTEN_FLESH, 1, 2, List.of(),
                List.of(new Butchery.Extra(MagicGoods.ARCANE_DUST, 1.0F, 1, 2))));
        SpellBolt.KINDS.put(GRAVE_BOLT, new SpellBolt.Kind(0.75F, 0, 50, (b, from, to) -> trail(b, from, to, Necromancer.GLOW, 2.4F), (b, level, target, at) -> {
            if (target != null) b.hurt(level, target, b.damage);
            burst(level, at, Necromancer.GLOW, 0.5);
        }));
        SpellBolt.KINDS.put(THROWN_RUNE, new SpellBolt.Kind(0.85F, 0.02F, 50, (b, from, to) -> trail(b, from, to, RunicDraugr.GLOW, 3), (b, level, target, at) -> {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(2.2), e -> e.isAlive() && !(e instanceof Enemy))) {
                if (b.hurt(level, e, b.damage)) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 1));
            }
            burst(level, at, RunicDraugr.GLOW, 1.6);
        }));
    }

    private static void trail(SpellBolt bolt, Vec3 from, Vec3 to, int rgb, float size) {
        for (int i = 0; i < 3; i++) {
            Vec3 p = from.lerp(to, i / 3.0);
            bolt.level().addParticle(SpellParticles.glow(i == 0 ? 0xFFFFFF : rgb, i == 0 ? size * 0.6F : size), p.x, p.y, p.z, 0, 0, 0);
        }
        bolt.level().addParticle(SpellParticles.spark(rgb), to.x, to.y, to.z, 0, -0.02, 0);
    }

    private static void burst(ServerLevel level, Vec3 at, int rgb, double spread) {
        level.sendParticles(SpellParticles.glow(rgb, 3), at.x, at.y, at.z, 14, spread / 2, spread / 3, spread / 2, 0.06);
        level.sendParticles(SpellParticles.spark(rgb), at.x, at.y, at.z, 18, spread / 2, spread / 3, spread / 2, 0.12);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 1, 0.6F);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(NECROMANCER.get(), Necromancer.createAttributes().build());
        event.put(RUNIC_DRAUGR.get(), RunicDraugr.createAttributes().build());
        event.put(MARA.get(), Mara.createAttributes().build());
        event.put(GAST.get(), Gast.createAttributes().build());
    }

    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Zombie z) Necromancer.bind(z);
    }

    /** Which of them comes to this player instead of an ordinary monster, or null for none. */
    public static @Nullable EntityType<? extends Monster> roll(ServerLevel level, ServerPlayer player, RandomSource random) {
        if (level.getOverworldClockTime() / 24000 < QUIET_NIGHTS || random.nextInt(player.isSleeping() ? SLEEPER_ONE_IN : ONE_IN) != 0) return null;
        if (player.isSleeping()) return MARA.get();
        int roll = random.nextInt(100);
        return roll < 40 ? RUNIC_DRAUGR.get() : roll < 65 ? GAST.get() : roll < 85 ? MARA.get() : NECROMANCER.get();
    }

    /** Brings one of them into the night at {@code pos}. Null if there was no room or something forbade it. */
    public static @Nullable Monster spawn(ServerLevel level, EntityType<? extends Monster> type, BlockPos pos) {
        Monster mob = type.create(level, EntitySpawnReason.NATURAL);
        if (mob == null) return null;
        mob.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
        if (!level.noCollision(mob)) return null;
        EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.NATURAL, null);
        mob.addTag(NIGHT_TAG);
        return !mob.isSpawnCancelled() && level.addFreshEntity(mob) ? mob : null;
    }

    /** The nearest spot to stand within three blocks up or down from {@code at}, or null. */
    static @Nullable BlockPos standing(ServerLevel level, BlockPos at) {
        for (int i = 0; i <= 6; i++) {
            BlockPos p = at.above(i % 2 == 0 ? i / 2 : -(i + 1) / 2);
            if (level.getBlockState(p.below()).isFaceSturdy(level, p.below(), net.minecraft.core.Direction.UP) && level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                    && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty() && level.getFluidState(p).isEmpty()) return p;
        }
        return null;
    }

    private NightMagic() {}
}
