package com.mechanical.people;

import static com.mechanical.Mechanical.ITEMS;

import java.util.function.Consumer;

import com.mechanical.wildlife.night.NightFauna;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The new Children of the Oak quest line's items (docs/oak-quest-plan.md, phase 1): two things to hand in and three gifts.
 * Art, models, lang and the wreath recipe: scripts/gen_oak_gifts.py; the idol's place in the bog grave: scripts/gen_folklore.py;
 * the glass in the Charm slot: scripts/gen_equipment.py.
 */
public final class OakGifts {
    /** Light of the Light-Bearer's Candle in the hand (client.DynamicLights, through AncientOak#lightOf). */
    public static final int CANDLE_LIGHT = 12;

    /** Quest 1, crafted: Plant Fibre bound into a ring with harebell, cat's foot, raspberries and a chanterelle. */
    public static final DeferredItem<Item> HARVEST_WREATH = ITEMS.registerItem("harvest_wreath", p -> new Tipped(p, "harvest_wreath"),
            p -> p.stacksTo(16).rarity(Rarity.UNCOMMON));
    /** Quest 2: a little bog-oak figure, found only in Bog Grave chests (loot table chests/bog_grave). */
    public static final DeferredItem<Item> SUNKEN_IDOL = ITEMS.registerItem("sunken_idol", p -> new Tipped(p, "sunken_idol"),
            p -> p.stacksTo(16).rarity(Rarity.RARE));
    /** Quest 1's reward: rubbed on, it stops bleeding and draws out stuck arrows at once ({@link #dressWounds}), then soothes 5 s. */
    public static final DeferredItem<KeepersSalve> KEEPERS_SALVE = ITEMS.registerItem("keepers_salve", KeepersSalve::new, p -> p.stacksTo(16)
            .rarity(Rarity.UNCOMMON).component(DataComponents.CONSUMABLE, Consumable.builder().consumeSeconds(1.2F).animation(ItemUseAnimation.BRUSH)
                    .sound(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.HONEYCOMB_WAX_ON)).hasConsumeParticles(false)
                    .onConsume(new ApplyStatusEffectsConsumeEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0))).build()));
    /** Quest 2's reward: a candle that never burns down; lights the land round you in either hand ({@link #CANDLE_LIGHT}). */
    public static final DeferredItem<Item> LIGHT_BEARERS_CANDLE = ITEMS.registerItem("light_bearers_candle", p -> new Tipped(p, "light_bearers_candle"),
            p -> p.stacksTo(1).rarity(Rarity.RARE));
    /** Quest 3's reward, worn in the Charm slot: +{@link com.mechanical.folklore.Faith#GLASS_SIGHT} Sight (Faith#sight). */
    public static final DeferredItem<Item> SPRITE_GLASS = ITEMS.registerItem("sprite_glass", p -> new Tipped(p, "sprite_glass"),
            p -> p.stacksTo(1).rarity(Rarity.RARE));

    /**
     * The salve's cure, server side: the Bleeding effect (NightFauna, the only bleeding a player gets: Blood and ArrowWounds
     * are for animals and tribespeople) goes, and the arrows stuck in the body (vanilla's synced arrow count) come out.
     */
    public static void dressWounds(LivingEntity entity) {
        entity.removeEffect(NightFauna.BLEEDING);
        entity.setArrowCount(0);
    }

    static void init() {}

    /** An item with one grey tooltip line, {@code tooltip.mechanical.<id>}. */
    static class Tipped extends Item {
        private final String key;

        Tipped(Properties p, String id) {
            super(p);
            key = "tooltip.mechanical." + id;
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
            builder.accept(Component.translatable(key).withStyle(ChatFormatting.GRAY));
        }
    }

    public static class KeepersSalve extends Tipped {
        KeepersSalve(Properties p) {
            super(p, "keepers_salve");
        }

        @Override
        public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
            if (level instanceof ServerLevel server) {
                dressWounds(entity);
                server.sendParticles(new DustParticleOptions(0x8FD86A, 0.8F), entity.getX(), entity.getY() + entity.getBbHeight() * 0.55, entity.getZ(),
                        10, 0.3, 0.35, 0.3, 0);
            }
            return super.finishUsingItem(stack, level, entity);
        }
    }

    private OakGifts() {}
}
