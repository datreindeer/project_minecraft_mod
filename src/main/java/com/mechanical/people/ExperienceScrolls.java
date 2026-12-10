package com.mechanical.people;

import static com.mechanical.Mechanical.ITEMS;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.Mechanical;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;

import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Scrolls of Experience (docs/warded-wood-ruins-plan.md §6): right-click opens the same points page as the first arrival
 * (client.people.ExperienceScrollScreen), with the scroll's points to give, each one a level in a skill. The scroll is used up
 * only when the answer is taken; closing the screen keeps it. The server checks the answer like SpawnIntro does: the player
 * holds that scroll, one number per skill, none negative, the sum exactly the scroll's points, no skill past
 * {@link Skills#MAX_LEVEL}. A refused answer opens the screen again. Art and lang: scripts/gen_scrolls.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class ExperienceScrolls {
    /** Eldrin's reward for the translated letters (phase 5); Greater and Superior have no source yet. */
    public static final DeferredItem<Scroll> SCROLL = ITEMS.registerItem("scroll_of_experience", p -> new Scroll(p, 5),
            p -> p.stacksTo(16).rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Scroll> GREATER = ITEMS.registerItem("scroll_of_greater_experience", p -> new Scroll(p, 10),
            p -> p.stacksTo(16).rarity(Rarity.RARE));
    public static final DeferredItem<Scroll> SUPERIOR = ITEMS.registerItem("scroll_of_superior_experience", p -> new Scroll(p, 15),
            p -> p.stacksTo(16).rarity(Rarity.EPIC));

    public static final class Scroll extends Item {
        public final int points;

        Scroll(Item.Properties p, int points) {
            super(p);
            this.points = points;
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            if (player instanceof ServerPlayer sp && !(sp instanceof FakePlayer)) PacketDistributor.sendToPlayer(sp, new Open(points));
            return InteractionResult.SUCCESS;
        }

        @Override
        public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
            builder.accept(Component.translatable("tooltip.mechanical.experience_scroll.levels", points).withStyle(ChatFormatting.GRAY));
            builder.accept(Component.translatable("tooltip.mechanical.experience_scroll.use").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** Server to client: open the scroll's points page with this many points. */
    public record Open(int points) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "experience_scroll"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Open::points, Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** Client to server: which scroll (its points) and the points per skill, in {@link Skill#values()} order. */
    public record Confirm(int scroll, List<Integer> points) implements CustomPacketPayload {
        public static final Type<Confirm> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "experience_scroll_confirm"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Confirm> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Confirm::scroll,
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(64)), Confirm::points, Confirm::new);

        @Override
        public Type<Confirm> type() {
            return TYPE;
        }
    }

    /** Loads the class so the items register. */
    public static void init() {}

    @SubscribeEvent
    static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(Open.TYPE, Open.CODEC).playToServer(Confirm.TYPE, Confirm.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player && !confirm(player, payload.scroll(), payload.points()))
                PacketDistributor.sendToPlayer(player, new Open(payload.scroll())); // refused: ask again, the scroll is kept
        });
    }

    /** The hand holding a scroll worth {@code points}, or null. */
    static InteractionHand held(Player player, int points) {
        for (InteractionHand hand : InteractionHand.values())
            if (player.getItemInHand(hand).getItem() instanceof Scroll s && s.points == points) return hand;
        return null;
    }

    /** Right length, nothing negative, exactly {@code budget} in all, no skill past the top level. */
    static boolean valid(Player player, int budget, List<Integer> points) {
        if (points == null || points.size() != Skill.values().length) return false;
        long sum = 0;
        for (int i = 0; i < points.size(); i++) {
            Integer n = points.get(i);
            if (n == null || n < 0 || Skills.level(player, Skill.values()[i]) + (long) n > Skills.MAX_LEVEL) return false;
            sum += n;
        }
        return sum == budget;
    }

    /** The answer for the scroll worth {@code scroll} points: false (and nothing happens) unless it is held and {@link #valid}. */
    public static boolean confirm(ServerPlayer player, int scroll, List<Integer> points) {
        InteractionHand hand = held(player, scroll);
        if (hand == null || !valid(player, scroll, points)) return false;
        SpawnIntro.giveLevels(player, points);
        player.getItemInHand(hand).consume(1, player);
        if (!(player instanceof FakePlayer))
            player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 0.9F);
        return true;
    }

    private ExperienceScrolls() {}
}
