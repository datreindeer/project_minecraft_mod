package com.mechanical.ritual;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mechanical.hostile.NightMagic;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * What a ritual's waves are made of (docs/ritual-circles-plan.md phase 4): per biome group a table of existing monsters,
 * each from the level it first comes on; vanilla stand-ins where the mod has no themed monster yet. Count per wave =
 * 3 + 2 x level + wave, x (1 + 0.5 per extra participant). On Levels IV-V some of each wave are elites: more health and
 * bite, glowing, named "Elite ...". Monsters are made here; the altar gives them the tell, the tag and the target.
 */
public final class RitualWaves {
    /** One kind of monster in a group's table: from this level on, this often (weight). */
    record Kind(Supplier<? extends EntityType<? extends Mob>> type, int from, int weight) {}

    private static Kind kind(EntityType<? extends Mob> type, int from, int weight) {
        return new Kind(() -> type, from, weight);
    }

    /** Draugr are the mod's Zombies (hostile.DraugrGoals); Drowned are left out: by day they won't leave the water to fight. */
    static final Map<Ritual.Group, List<Kind>> TABLES = Map.of(
            Ritual.Group.COLD, List.of(kind(EntityTypes.STRAY, 1, 5), kind(EntityTypes.ZOMBIE, 1, 3),
                    new Kind(NightMagic.RUNIC_DRAUGR, 2, 2), new Kind(NightMagic.MARA, 3, 1)),
            Ritual.Group.SAND, List.of(kind(EntityTypes.HUSK, 1, 5), kind(EntityTypes.PARCHED, 1, 3),
                    kind(EntityTypes.CAVE_SPIDER, 2, 2), new Kind(NightMagic.NECROMANCER, 3, 1)),
            Ritual.Group.FOREST, List.of(kind(EntityTypes.SPIDER, 1, 5), kind(EntityTypes.ZOMBIE, 1, 3),
                    kind(EntityTypes.CAVE_SPIDER, 2, 2), new Kind(NightMagic.MARA, 3, 1)),
            Ritual.Group.SWAMP, List.of(kind(EntityTypes.BOGGED, 1, 5), kind(EntityTypes.ZOMBIE, 1, 3),
                    kind(EntityTypes.WITCH, 2, 1), new Kind(NightMagic.MARA, 3, 1)),
            Ritual.Group.MOUNTAIN, List.of(kind(EntityTypes.SKELETON, 1, 4), kind(EntityTypes.SILVERFISH, 1, 3),
                    kind(EntityTypes.VINDICATOR, 2, 2), new Kind(NightMagic.RUNIC_DRAUGR, 3, 1)),
            Ritual.Group.PLAINS, List.of(kind(EntityTypes.ZOMBIE, 1, 5), kind(EntityTypes.SKELETON, 1, 3),
                    new Kind(NightMagic.RUNIC_DRAUGR, 2, 2), new Kind(NightMagic.NECROMANCER, 3, 1)));

    /** Ticks of ember and sound on the spot before a wave (or the boss) appears. */
    static final int TELL = 30;

    /** Enemies in wave {@code wave} (not the boss wave). */
    public static int count(int level, int wave, int participants) {
        return Math.round((3 + 2 * level + wave) * (1 + 0.5F * Math.max(0, participants - 1)));
    }

    /** How many of a wave of {@code count} are elites: none before Level IV, one in five on IV, one in three on V. */
    public static int elites(int level, int count) {
        return level >= 5 ? count / 3 : level == 4 ? count / 5 : 0;
    }

    static EntityType<? extends Mob> roll(Ritual.Group group, int level, RandomSource random) {
        List<Kind> table = TABLES.get(group).stream().filter(k -> k.from <= level).toList();
        int total = table.stream().mapToInt(Kind::weight).sum(), r = random.nextInt(total);
        for (Kind k : table) if ((r -= k.weight) < 0) return k.type.get();
        return table.getFirst().type.get();
    }

    /** One monster of a wave, ready but not yet in the level. Stronger on higher levels; elites more so. */
    static @Nullable Mob make(ServerLevel level, EntityType<? extends Mob> type, Vec3 at, int ritualLevel, boolean elite) {
        Mob m = type.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (m == null) return null;
        m.snapTo(at.x, at.y, at.z, level.getRandom().nextFloat() * 360, 0);
        m.setPersistenceRequired();
        arm(m);
        float hp = m.getMaxHealth() * (1 + 0.15F * (ritualLevel - 1)) * (elite ? 2.5F : 1);
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
        m.setHealth(hp);
        if (elite) {
            AttributeInstance bite = m.getAttribute(Attributes.ATTACK_DAMAGE);
            if (bite != null) bite.setBaseValue(bite.getBaseValue() * 1.5);
            m.getAttribute(Attributes.SCALE).setBaseValue(1.15);
            m.addEffect(new MobEffectInstance(MobEffects.GLOWING, MobEffectInstance.INFINITE_DURATION, 0, false, false));
            m.setCustomName(Component.translatable("gui.mechanical.ritual.elite", type.getDescription()));
        }
        return m;
    }

    /** What they would get from finalizeSpawn, without its babies, jockeys and chickens: bows, axes, and a mail coif against the sun. */
    static void arm(Mob m) {
        if (m instanceof AbstractSkeleton) m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        if (m instanceof Vindicator) m.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
        if (m.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET)); // old mail, not a brown leather cap that reads as a block
        AttributeInstance reinforce = m.getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE);
        if (reinforce != null) reinforce.setBaseValue(0);
    }

    /** The tell on a spot: embers rising and a low roar, each tick a little. */
    static void tell(ServerLevel level, Vec3 at, int left) {
        level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 0.2, at.z, 3, 0.35, 0.05, 0.35, 0.01);
        level.sendParticles(ParticleTypes.SMALL_FLAME, at.x, at.y + 0.6, at.z, 2, 0.25, 0.4, 0.25, 0.02);
        if (left == TELL) level.playSound(null, at.x, at.y, at.z, SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 0.8F, 0.5F);
    }

    /** It is there: a burst of fire and smoke. */
    static void arrive(ServerLevel level, Vec3 at) {
        level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 1, at.z, 24, 0.3, 0.8, 0.3, 0.03);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 1, at.z, 10, 0.3, 0.6, 0.3, 0.02);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 1.0F, 0.6F);
    }

    private RitualWaves() {}
}
