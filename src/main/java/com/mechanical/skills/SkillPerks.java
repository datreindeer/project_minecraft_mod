package com.mechanical.skills;

import static com.mechanical.Mechanical.MODID;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mechanical.Butchery;
import com.mechanical.skills.Skills.Perk;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

/** The perk table; the crafts roll them where they happen, speed and damage are events here. */
@EventBusSubscriber(modid = MODID)
public final class SkillPerks {
    // A passive (per level, from level 1) and milestone steps (level, value, level, value ...) per effect; the higher one counts.
    public static final Perk MINING_SPEED = perk(Skill.MINING, "speed", 0.01), MINING_ORE = perk(Skill.MINING, "ore", 0, 10, 0.15, 50, 0.30),
            MINING_KEEP = perk(Skill.MINING, "keep", 0, 30, 0.20, 75, 0.50), MINING_LODE = perk(Skill.MINING, "lode", 0, 100, 0.10),
            WOOD_SPEED = perk(Skill.WOODCUTTING, "speed", 0.01), WOOD_LOG = perk(Skill.WOODCUTTING, "log", 0, 10, 0.15, 50, 0.30),
            WOOD_KEEP = perk(Skill.WOODCUTTING, "keep", 0, 30, 0.20, 75, 0.50), WOOD_TIMBER = perk(Skill.WOODCUTTING, "timber", 0, 100, 0.10),
            FARM_HARVEST = perk(Skill.FARMING, "harvest", 0.005), FARM_GROW = perk(Skill.FARMING, "grow", 0, 10, 0.20, 50, 0.50),
            FARM_SEED = perk(Skill.FARMING, "seed", 0, 30, 0.25, 75, 0.50), FARM_DOUBLE = perk(Skill.FARMING, "double", 0, 100, 0.10),
            FISH_EXTRA = perk(Skill.FISHING, "extra", 0.005), FISH_TRAP = perk(Skill.FISHING, "trap", 0, 10, 0.20, 50, 0.40),
            FISH_TREASURE = perk(Skill.FISHING, "treasure", 0, 30, 0.10, 75, 0.20), FISH_DOUBLE = perk(Skill.FISHING, "double", 0, 100, 0.10),
            SLAUGHTER_MEAT = perk(Skill.SLAUGHTER, "meat", 0.005, 10, 0.20, 50, 0.40), SLAUGHTER_HIDE = perk(Skill.SLAUGHTER, "hide", 0, 30, 0.15, 75, 0.30),
            SLAUGHTER_BONE = perk(Skill.SLAUGHTER, "bone", 0, 100, 0.10),
            HUNT_DAMAGE = perk(Skill.HUNTING, "damage", 0.01), HUNT_ARROW = perk(Skill.HUNTING, "arrow", 0, 10, 0.20, 50, 0.40),
            HUNT_STEALTH = perk(Skill.HUNTING, "stealth", 0, 30, 0.20), HUNT_TRACKS = perk(Skill.HUNTING, "tracks", 0, 75, 1),
            HUNT_SPOILS = perk(Skill.HUNTING, "spoils", 0, 100, 0.10), HUNT_WOUNDS = perk(Skill.HUNTING, "wounds", 0.002),
            SMITH_HAMMER = perk(Skill.SMITHING, "hammer", 0.005), SMITH_INGOT = perk(Skill.SMITHING, "ingot", 0, 10, 0.10, 30, 0.20, 75, 0.30),
            SMITH_STURDY = perk(Skill.SMITHING, "sturdy", 0, 50, 0.10), SMITH_MASTER = perk(Skill.SMITHING, "master", 0, 100, 0.10),
            GOLD_FLAWLESS = perk(Skill.GOLD_SMITHING, "flawless", 0.005), GOLD_CRACK = perk(Skill.GOLD_SMITHING, "crack", 0, 10, 0.50, 75, 1),
            GOLD_CHISEL = perk(Skill.GOLD_SMITHING, "chisel", 0, 30, 0.25), GOLD_FINE = perk(Skill.GOLD_SMITHING, "fine", 0, 50, 0.10),
            GOLD_MASTER = perk(Skill.GOLD_SMITHING, "master", 0, 100, 1),
            COOK_EXTRA = perk(Skill.COOKING, "extra", 0.005, 10, 0.20, 50, 0.40), COOK_FILL = perk(Skill.COOKING, "fill", 0, 30, 0.10, 75, 0.20),
            COOK_PERFECT = perk(Skill.COOKING, "perfect", 0, 100, 0.10),
            MASON_EXTRA = perk(Skill.MASONRY, "extra", 0.005, 30, 0.25, 75, 0.40), MASON_KEEP = perk(Skill.MASONRY, "keep", 0, 10, 0.20, 50, 0.40),
            MASON_DOUBLE = perk(Skill.MASONRY, "double", 0, 100, 0.10),
            LEATHER_SAVE = perk(Skill.LEATHERWORKING, "save", 0.005, 10, 0.20, 50, 0.40), LEATHER_STURDY = perk(Skill.LEATHERWORKING, "sturdy", 0, 30, 0.10, 75, 0.20),
            LEATHER_MASTER = perk(Skill.LEATHERWORKING, "master", 0, 100, 0.10),
            FLETCH_EXTRA = perk(Skill.FLETCHING, "extra", 0.005, 10, 0.20, 50, 0.40), FLETCH_POWER = perk(Skill.FLETCHING, "power", 0, 30, 0.10, 75, 0.20),
            FLETCH_DOUBLE = perk(Skill.FLETCHING, "double", 0, 100, 0.10),
            ARCHERY_DAMAGE = perk(Skill.ARCHERY, "damage", 0.005), ARCHERY_CRIT = perk(Skill.ARCHERY, "crit", 0, 10, 0.10, 50, 0.20),
            ARCHERY_RANGE = perk(Skill.ARCHERY, "range", 0, 30, 0.10), ARCHERY_KEEP = perk(Skill.ARCHERY, "keep", 0, 75, 0.25),
            ARCHERY_PIERCE = perk(Skill.ARCHERY, "pierce", 0, 100, 0.10), ARCHERY_DEADEYE = perk(Skill.ARCHERY, "deadeye", 0.0005),
            MELEE_DAMAGE = perk(Skill.MELEE, "damage", 0.005), MELEE_CRIT = perk(Skill.MELEE, "crit", 0, 10, 0.10, 50, 0.20),
            MELEE_KEEP = perk(Skill.MELEE, "keep", 0, 30, 0.20), MELEE_KNOCK = perk(Skill.MELEE, "knock", 0, 75, 0.50),
            MELEE_COMBO = perk(Skill.MELEE, "combo", 0, 100, 1),
            DEFENSE_TOUGH = perk(Skill.DEFENSE, "tough", 0.0025), DEFENSE_SHIELD = perk(Skill.DEFENSE, "shield", 0, 10, 0.20, 50, 0.50),
            DEFENSE_MOBS = perk(Skill.DEFENSE, "mobs", 0, 30, 0.05), DEFENSE_ARMOR = perk(Skill.DEFENSE, "armor", 0, 75, 0.25),
            DEFENSE_DODGE = perk(Skill.DEFENSE, "dodge", 0, 100, 0.10),
            MONSTER_DAMAGE = perk(Skill.MONSTER_HUNTING, "damage", 0.005), MONSTER_DROP = perk(Skill.MONSTER_HUNTING, "drop", 0, 10, 0.20, 50, 0.40),
            MONSTER_XP = perk(Skill.MONSTER_HUNTING, "xp", 0, 30, 0.25), MONSTER_RARE = perk(Skill.MONSTER_HUNTING, "rare", 0, 75, 0.15),
            MONSTER_BOSS = perk(Skill.MONSTER_HUNTING, "boss", 0, 100, 1),
            TRADE_STANDING = perk(Skill.TRADING, "standing", 0.005, 10, 0.20, 50, 0.40), TRADE_STOCK = perk(Skill.TRADING, "stock", 0, 30, 0.15, 75, 0.30),
            TRADE_GIFT = perk(Skill.TRADING, "gift", 0, 100, 0.10),
            FAITH_GIFT = perk(Skill.FAITH, "gift", 0.005, 30, 0.20, 75, 0.40), FAITH_SIGHT = perk(Skill.FAITH, "sight", 0, 10, 0.10, 50, 0.25),
            FAITH_BLESS = perk(Skill.FAITH, "bless", 0, 100, 1),
            HUSBAND_FEED = perk(Skill.HUSBANDRY, "feed", 0.005, 10, 0.20, 50, 0.40), HUSBAND_TWINS = perk(Skill.HUSBANDRY, "twins", 0, 30, 0.05, 75, 0.10),
            HUSBAND_GROW = perk(Skill.HUSBANDRY, "grow", 0, 50, 0.25), HUSBAND_STRONG = perk(Skill.HUSBANDRY, "strong", 0, 100, 0.10),
            HERB_EXTRA = perk(Skill.HERBLORE, "extra", 0.005, 10, 0.20, 50, 0.40), HERB_REMEDY = perk(Skill.HERBLORE, "remedy", 0, 30, 0.15, 75, 0.30),
            HERB_STRONG = perk(Skill.HERBLORE, "strong", 0, 100, 0.10),
            MAGIC_POWER = perk(Skill.MAGIC, "power", 0.005), MAGIC_REGEN = perk(Skill.MAGIC, "regen", 0.005),
            MAGIC_THRIFT = perk(Skill.MAGIC, "thrift", 0, 30, 0.10, 60, 0.20, 90, 0.30);
    static final List<Perk> ALL = List.of(MINING_SPEED, MINING_ORE, MINING_KEEP, MINING_LODE, WOOD_SPEED, WOOD_LOG, WOOD_KEEP, WOOD_TIMBER,
            FARM_HARVEST, FARM_GROW, FARM_SEED, FARM_DOUBLE, FISH_EXTRA, FISH_TRAP, FISH_TREASURE, FISH_DOUBLE, SLAUGHTER_MEAT, SLAUGHTER_HIDE,
            SLAUGHTER_BONE, HUNT_DAMAGE, HUNT_ARROW, HUNT_STEALTH, HUNT_TRACKS, HUNT_SPOILS, SMITH_HAMMER, SMITH_INGOT, SMITH_STURDY, SMITH_MASTER,
            GOLD_FLAWLESS, GOLD_CRACK, GOLD_CHISEL, GOLD_FINE, GOLD_MASTER, COOK_EXTRA, COOK_FILL, COOK_PERFECT, MASON_EXTRA, MASON_KEEP, MASON_DOUBLE,
            LEATHER_SAVE, LEATHER_STURDY, LEATHER_MASTER, FLETCH_EXTRA, FLETCH_POWER, FLETCH_DOUBLE, ARCHERY_DAMAGE, ARCHERY_CRIT, ARCHERY_RANGE,
            ARCHERY_KEEP, ARCHERY_PIERCE, ARCHERY_DEADEYE, HUNT_WOUNDS, MELEE_DAMAGE, MELEE_CRIT, MELEE_KEEP, MELEE_KNOCK, MELEE_COMBO, DEFENSE_TOUGH, DEFENSE_SHIELD, DEFENSE_MOBS,
            DEFENSE_ARMOR, DEFENSE_DODGE, MONSTER_DAMAGE, MONSTER_DROP, MONSTER_XP, MONSTER_RARE, MONSTER_BOSS, TRADE_STANDING, TRADE_STOCK, TRADE_GIFT,
            FAITH_GIFT, FAITH_SIGHT, FAITH_BLESS, HUSBAND_FEED, HUSBAND_TWINS, HUSBAND_GROW, HUSBAND_STRONG, HERB_EXTRA, HERB_REMEDY, HERB_STRONG,
            MAGIC_POWER, MAGIC_REGEN, MAGIC_THRIFT);

    private static final double CRIT = 1.5;

    private SkillPerks() {}

    /** {@code steps} are (level, value) pairs; the text key is skill.mechanical.perk.SKILL.NAME. */
    private static Perk perk(Skill s, String name, double passive, double... steps) {
        int[] levels = new int[steps.length / 2];
        double[] values = new double[levels.length];
        for (int i = 0; i < levels.length; i++) {
            levels[i] = (int) steps[2 * i];
            values[i] = steps[2 * i + 1];
        }
        return new Perk(s, "skill." + MODID + ".perk." + s.key() + "." + name, passive, levels, values);
    }

    /** One more of the first stackable drop (count 1); empty if none, so tools and other single items are never copied. */
    public static ItemStack extra(List<ItemStack> drops) {
        return drops.stream().filter(s -> !s.isEmpty() && s.isStackable()).findFirst().map(s -> s.copyWithCount(1)).orElse(ItemStack.EMPTY);
    }

    /** An extra drop added to a block's drops. */
    public static void addExtra(BlockDropsEvent event) {
        addExtra(event, extra(event.getDrops().stream().map(ItemEntity::getItem).toList()));
    }

    public static void addExtra(BlockDropsEvent event, ItemStack extra) {
        if (extra.isEmpty() || event.getDrops().isEmpty()) return;
        ItemEntity first = event.getDrops().getFirst();
        event.getDrops().add(new ItemEntity(event.getLevel(), first.getX(), first.getY(), first.getZ(), extra));
    }

    /** Into the inventory, or dropped if full. */
    public static void give(Player p, ItemStack stack) {
        if (!stack.isEmpty()) p.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
    }

    /** A pickaxe or axe that skips this wear (Mining / Woodcutting L60). */
    public static boolean keepsTool(Player p, ItemStack tool) {
        return tool.is(ItemTags.PICKAXES) ? MINING_KEEP.roll(p) : tool.is(ItemTags.AXES) && WOOD_KEEP.roll(p);
    }

    // Both sides, so client-predicted mining progress matches the server.
    @SubscribeEvent
    static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        BlockState state = event.getState();
        Perk perk = state.is(BlockTags.LOGS) ? WOOD_SPEED : SkillHooks.paysMining(state) ? MINING_SPEED : null;
        if (perk != null) event.setNewSpeed(event.getNewSpeed() * (float) (1 + perk.value(event.getEntity())));
    }

    /** Game time until which a Melee L100 player's next blow lands double (after a kill). */
    private static final Map<UUID, Long> COMBO = new HashMap<>();

    /** Melee L100: a kill arms the next blow for three seconds. */
    static void armCombo(ServerPlayer p) {
        if (MELEE_COMBO.unlocked(p) && MELEE_COMBO.value(p) > 0) COMBO.put(p.getUUID(), p.level().getGameTime() + 60);
    }

    /** What a player deals (game, monsters, arrows, melee) and takes from mobs. */
    @SubscribeEvent
    static void onHurt(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer p) {
            double mult = 1;
            if (Butchery.leavesCarcass(event.getEntity())) mult *= 1 + HUNT_DAMAGE.value(p);
            if (event.getEntity() instanceof Enemy) mult *= 1 + MONSTER_DAMAGE.value(p);
            if (SkillHooks.isBowShot(event.getSource())) mult *= (1 + ARCHERY_DAMAGE.value(p)) * (1 + FLETCH_POWER.value(p)) * (ARCHERY_CRIT.roll(p) ? CRIT : 1);
            if (SkillHooks.isMelee(event.getSource())) {
                mult *= (1 + MELEE_DAMAGE.value(p)) * (MELEE_CRIT.roll(p) ? CRIT : 1);
                Long until = COMBO.remove(p.getUUID());
                if (until != null && until >= p.level().getGameTime()) mult *= 2;
            }
            event.setAmount((float) (event.getAmount() * mult));
        } else if (event.getEntity() instanceof ServerPlayer p && event.getSource().getEntity() instanceof Mob) {
            if (DEFENSE_DODGE.roll(p)) {
                event.setCanceled(true);
                return;
            }
            event.setAmount((float) (event.getAmount() * Math.max(0, 1 - DEFENSE_TOUGH.value(p) - DEFENSE_MOBS.value(p))));
        }
    }

    /** Weapon and armor that wear a little slower (Melee L30, Defense L75), and a shove from Melee L75. */
    @SubscribeEvent
    static void onHitDone(LivingDamageEvent.Post event) {
        if (event.getSource().getEntity() instanceof ServerPlayer p && SkillHooks.isMelee(event.getSource())) {
            if (MELEE_KEEP.roll(p)) mend(p.getMainHandItem());
            double shove = MELEE_KNOCK.value(p);
            LivingEntity victim = event.getEntity();
            if (shove > 0) {
                double dx = victim.getX() - p.getX(), dz = victim.getZ() - p.getZ(), len = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
                victim.push(dx / len * shove * 0.6, 0.1, dz / len * shove * 0.6);
                victim.needsSync = true;
            }
        } else if (event.getEntity() instanceof ServerPlayer p && event.getSource().getEntity() instanceof Mob && DEFENSE_ARMOR.roll(p)) {
            for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) mend(p.getItemBySlot(slot));
        }
    }

    private static java.lang.reflect.Method setPierce;

    /** One more entity the arrow passes through. shortcut: setPierceLevel is private, so it is called by reflection; swap for an access transformer if it breaks. */
    private static void pierce(AbstractArrow arrow) {
        try {
            if (setPierce == null) {
                setPierce = AbstractArrow.class.getDeclaredMethod("setPierceLevel", byte.class);
                setPierce.setAccessible(true);
            }
            setPierce.invoke(arrow, (byte) (arrow.getPierceLevel() + 1));
        } catch (ReflectiveOperationException | RuntimeException e) {
            // no pierce: the perk simply does nothing
        }
    }

    /** One point of wear taken back. */
    static void mend(ItemStack stack) {
        if (stack.isDamageableItem() && stack.getDamageValue() > 0) stack.setDamageValue(stack.getDamageValue() - 1);
    }

    /** A bow shot: Archery L30 flies further, L75 may spare the bow, L100 may pierce one more. Not for arrows that load back in. */
    @SubscribeEvent
    static void onShot(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getEntity() instanceof AbstractArrow arrow) || !(arrow.getOwner() instanceof ServerPlayer p)
                || !(arrow.getWeaponItem() != null && arrow.getWeaponItem().getItem() instanceof ProjectileWeaponItem)) return;
        double range = ARCHERY_RANGE.value(p);
        if (range > 0) arrow.setDeltaMovement(arrow.getDeltaMovement().scale(1 + range));
        if (ARCHERY_PIERCE.roll(p)) pierce(arrow);
        // the bow takes its wear after the arrow leaves, so give it back a moment later
        if (ARCHERY_KEEP.roll(p)) p.level().getServer().execute(() -> {
            mend(p.getMainHandItem());
            mend(p.getOffhandItem());
        });
    }

    /** Husbandry L50: young animals close to the player grow up faster. Hunting L75: game leaves ash-like tracks only this player sees. */
    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0 || !(p.level() instanceof net.minecraft.server.level.ServerLevel level)) return;
        double grow = HUSBAND_GROW.value(p);
        if (grow > 0 && p.tickCount % 100 == 0)
            for (Animal young : level.getEntitiesOfClass(Animal.class, p.getBoundingBox().inflate(16), a -> a.getAge() < 0))
                young.setAge(Math.min(0, young.getAge() + (int) (100 * grow)));
        if (HUNT_TRACKS.value(p) > 0 && p.tickCount % 40 == 0)
            for (LivingEntity game : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(24), Butchery::leavesCarcass))
                level.sendParticles(p, net.minecraft.core.particles.ParticleTypes.ASH, false, false, game.getX(), game.getY() + 0.1, game.getZ(), 6, 0.3, 0, 0.3, 0);
    }

    /** One more of a monster's drop; bosses give one at Monster Hunting L100. Not from looters: they may carry a player's own things. */
    @SubscribeEvent
    static void onMonsterDrops(LivingDropsEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || !(event.getEntity() instanceof Mob mob) || !(mob instanceof Enemy)
                || mob.canPickUpLoot()) return;
        boolean boss = mob.getMaxHealth() >= 100;
        if (boss ? !MONSTER_BOSS.roll(p) : !(MONSTER_DROP.roll(p) || MONSTER_RARE.roll(p))) return;
        ItemStack extra = extra(event.getDrops().stream().map(ItemEntity::getItem).toList());
        if (!extra.isEmpty()) event.getDrops().add(new ItemEntity(p.level(), mob.getX(), mob.getY(), mob.getZ(), extra));
    }

    /** A forged or sewn piece gets sturdier: +{@code bonus} of its durability, and 25 % more when it is a masterwork. No-op on undamageable items. */
    public static void sturdy(ItemStack stack, double bonus, boolean master) {
        Integer max = stack.get(net.minecraft.core.component.DataComponents.MAX_DAMAGE);
        if (max == null || stack.isEmpty()) return;
        double mult = 1 + bonus + (master ? 0.25 : 0);
        if (mult > 1) stack.set(net.minecraft.core.component.DataComponents.MAX_DAMAGE, (int) Math.round(max * mult));
    }
}
