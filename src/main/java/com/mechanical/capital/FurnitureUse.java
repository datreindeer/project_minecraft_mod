package com.mechanical.capital;

import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import com.mechanical.BloodMoon;
import com.mechanical.Calendar;
import com.mechanical.Kettle;
import com.mechanical.Mechanical;
import com.mechanical.StrawBedRest;

import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * What furniture does when right-clicked (CapitalFurniture.Piece#useWithoutItem), by piece: stools seat you
 * ({@link FurnitureSeat}), sleeping benches and cots rest you like a Furred Straw Bed (StrawBedRest#restOnFurniture),
 * trunks, crates, sacks and baskets open ({@link FurnitureStorage}), a telescope reads the night sky, and Eldrin's desk,
 * notes and books open in the book screen ({@link Lore}, pages from scripts/gen_usable_furniture.py). Every other piece
 * stays decoration.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class FurnitureUse {
    static final Set<String> SEATS = Set.of("castle_stool", "castle_lindholt_stool", "castle_eldrin_stool", "castle_village_stool", "castle_village_chair",
            "castle_village_bench");
    static final Set<String> BEDS = Set.of("castle_lindholt_sleeping_bench", "castle_cot");
    /** Storage pieces and their slots: a chest's 27, or the Storage Jar's 3x3. */
    static final Map<String, Integer> STORAGE = Map.of("castle_lindholt_hide_trunk", 27, "castle_crate", 27, "castle_sacks", 9,
            "castle_lindholt_berry_basket", 9, "castle_village_chest", 27);
    /** Eldrin's scraps (lore.mechanical.eldrin_note.N) and books (eldrin_book.N): which one a piece shows goes by where it is. */
    static final int NOTES = 8, BOOKS = 8;
    /** Nights ahead a telescope sees a Blood Moon coming. */
    static final int FORECAST = 7;

    static final Identifier SEAT_ADVANCEMENT = id("stone_age/take_a_seat"), REST_ADVANCEMENT = id("food/bench_rest"),
            STAR_ADVANCEMENT = id("main_quest/stargazer"), JOURNAL_ADVANCEMENT = id("main_quest/eldrin_journal");

    public static final DeferredHolder<EntityType<?>, EntityType<FurnitureSeat>> SEAT = Mechanical.ENTITY_TYPES.registerEntityType("furniture_seat",
            FurnitureSeat::new, MobCategory.MISC, b -> b.noLootTable().sized(0.2F, 0.01F).clientTrackingRange(8).noSummon());
    public static final Supplier<BlockEntityType<FurnitureStorage>> STORAGE_ENTITY = Mechanical.BLOCK_ENTITIES.register("furniture_storage",
            () -> new BlockEntityType<>(FurnitureStorage::new, STORAGE.keySet().stream().map(CapitalFurniture::block).toArray(Block[]::new)));

    static void init() {} // loads the class with CapitalBlocks, so the seat and the storage are registered in time

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, path);
    }

    /** A sleeping bench or cot (StrawBedRest keeps you lying on one till morning). */
    public static boolean isBed(BlockState state) {
        return state.getBlock() instanceof CapitalFurniture.Piece p && BEDS.contains(p.name());
    }

    static InteractionResult use(CapitalFurniture.Piece piece, BlockState state, Level level, BlockPos pos, Player player) {
        String name = piece.name();
        InteractionResult bench = com.mechanical.magic.Staffs.castleUse(name, state, level, pos, player); // the Arcane benches: Wizard Order only
        if (bench != null) return bench;
        if (SEATS.contains(name)) return sit(piece, state, level, pos, player);
        if (BEDS.contains(name)) {
            if (player instanceof ServerPlayer sp) {
                StrawBedRest.restOnFurniture(sp, pos, piece.top());
                Kettle.award(sp, REST_ADVANCEMENT);
            }
            return InteractionResult.SUCCESS;
        }
        if (STORAGE.containsKey(name)) {
            if (!level.isClientSide() && level.getBlockEntity(pos) instanceof FurnitureStorage box) {
                player.openMenu(box);
                level.playSound(null, pos, STORAGE.get(name) > 9 ? SoundEvents.BARREL_OPEN : SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.BLOCKS, 0.5F,
                        0.9F + level.getRandom().nextFloat() * 0.1F);
            }
            return InteractionResult.SUCCESS;
        }
        if (name.equals("castle_telescope")) {
            if (player instanceof ServerPlayer sp) stargaze(sp, pos);
            return InteractionResult.SUCCESS;
        }
        String lore = switch (name) {
            case "castle_eldrin_desk" -> "lore.mechanical.eldrin_journal";
            case "castle_eldrin_notes", "castle_eldrin_papers" -> "lore.mechanical.eldrin_note." + Math.floorMod(pos.hashCode(), NOTES);
            case "castle_eldrin_shelf", "castle_eldrin_books" -> "lore.mechanical.eldrin_book." + Math.floorMod(pos.hashCode(), BOOKS);
            default -> null;
        };
        if (lore == null) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) {
            PacketDistributor.sendToPlayer(sp, new Lore(lore));
            if (name.equals("castle_eldrin_desk")) Kettle.award(sp, JOURNAL_ADVANCEMENT);
        }
        return InteractionResult.SUCCESS;
    }

    /** Sits you on it, unless someone already does (sneaking or riding: nothing). */
    private static InteractionResult sit(CapitalFurniture.Piece piece, BlockState state, Level level, BlockPos pos, Player player) {
        if (player.isPassenger() || player.isSecondaryUseActive()) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!level.getEntitiesOfClass(FurnitureSeat.class, new AABB(pos)).isEmpty()) return InteractionResult.SUCCESS;
        FurnitureSeat seat = new FurnitureSeat(SEAT.get(), level);
        seat.setPos(pos.getX() + 0.5, pos.getY() + piece.top(), pos.getZ() + 0.5);
        seat.setYRot(state.getValue(CapitalBlocks.Facing.FACING).toYRot());
        level.addFreshEntity(seat);
        if (!player.startRiding(seat)) seat.discard();
        else if (player instanceof ServerPlayer sp) Kettle.award(sp, SEAT_ADVANCEMENT);
        return InteractionResult.SUCCESS;
    }

    /** The night sky through the glass: the date, the moon's phase, and a Blood Moon if one is coming within a week. */
    private static void stargaze(ServerPlayer player, BlockPos pos) {
        ServerLevel level = player.level();
        if (level.dimension() != Level.OVERWORLD || !level.canSeeSky(pos.above())) {
            player.sendOverlayMessage(Component.translatable("message.mechanical.telescope_no_sky").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (!level.isDarkOutside()) {
            player.sendOverlayMessage(Component.translatable("message.mechanical.telescope_bright").withStyle(ChatFormatting.GRAY));
            return;
        }
        long clock = level.getOverworldClockTime();
        int phase = level.environmentAttributes().getValue(EnvironmentAttributes.MOON_PHASE, pos).index();
        long night = clock / 24000; // the night BloodMoon.isBloodNight counts
        int ahead = 0;
        while (ahead <= FORECAST && !BloodMoon.isBloodNight(level, night + ahead)) ahead++;
        Component blood = ahead == 0 ? Component.translatable("message.mechanical.telescope_blood_now").withStyle(ChatFormatting.DARK_RED)
                : ahead == 1 ? Component.translatable("message.mechanical.telescope_blood_tomorrow").withStyle(ChatFormatting.RED)
                : ahead <= FORECAST ? Component.translatable("message.mechanical.telescope_blood_soon", ahead).withStyle(ChatFormatting.RED)
                : Component.translatable("message.mechanical.telescope_blood_none").withStyle(ChatFormatting.GRAY);
        player.sendSystemMessage(Calendar.describe(clock).copy().withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.translatable("message.mechanical.telescope_moon", Component.translatable("moon.mechanical.phase." + phase)));
        player.sendSystemMessage(blood);
        Kettle.award(player, STAR_ADVANCEMENT);
    }

    /** Opens the book screen on the client with the pages {@code key}.page.1, .page.2, … (client.FurnitureLoreClient). */
    public record Lore(String key) implements CustomPacketPayload {
        public static final Type<Lore> TYPE = new Type<>(id("furniture_lore"));
        public static final StreamCodec<ByteBuf, Lore> CODEC = ByteBufCodecs.STRING_UTF8.map(Lore::new, Lore::key);

        @Override
        public Type<Lore> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(Lore.TYPE, Lore.CODEC);
    }

    private FurnitureUse() {}
}
