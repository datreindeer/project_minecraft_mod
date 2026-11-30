package com.mechanical;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

import com.mechanical.worldgen.ModBiomes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Bad air deep down (caves-upgrade plan phase 1). Underground in the overworld the air is good above y 0, thin from 0 to
 * -30, bad from -30 to -80 and good again below -80 (the Underworld). Flooded and Ice Caves are a step fresher, Magma Vents
 * a step worse. Open sky or less than {@link CaveDark#ENTER_DEPTH} blocks of ground overhead is always good air.
 * Thin air puts placed torches out now and then, bad air within half a minute (TorchBlockMixin, Wind); a torch held in the
 * hand burns down to an Unlit Torch (3 min thin, 45 s bad); Oil and Alabaster Lamps choke in bad air, the Bronze Lantern
 * holds out, vanilla lanterns never mind; campfires and fire pits die; and a long stay in bad air tires the player.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Air {
    public enum Quality {
        GOOD, THIN, BAD;

        Quality better() {
            return this == BAD ? THIN : GOOD;
        }

        Quality worse() {
            return this == GOOD ? THIN : BAD;
        }

        /** Does a flame that copes with {@code worst} air burn here? */
        public boolean allows(Quality here) {
            return here.ordinal() <= ordinal();
        }
    }

    /** Thin from y {@value #THIN_TOP} down, bad below {@value #BAD_TOP}, good again below {@value #UNDERWORLD_TOP}. */
    public static final int THIN_TOP = 0, BAD_TOP = -30, UNDERWORLD_TOP = -80;
    /** A held torch: {@value #TORCH_LIFE} burn points, 1 per second in thin air, 4 in bad (45 s); warns the last 10 s. */
    public static final int TORCH_LIFE = 180, BAD_RATE = 4, WARN_SECONDS = 10;
    /** A held lamp burns one fill in this many seconds (the placed one ~7 min too). */
    public static final int LAMP_FILL_SECONDS = 420;
    /** Seconds in bad air before Mining Fatigue; seconds of sprinting there before you run out of breath. */
    public static final int FATIGUE_AFTER = 120, SPRINT_BREATH = 4;
    /** Per random tick (~68 s) in thin air: a placed torch lasts ~6 min. In bad air it is out within 10-50 s of being placed. */
    private static final float THIN_TORCH = 0.2F;
    private static final int BAD_TORCH_MIN = 200, BAD_TORCH_SPREAD = 800;
    static final Identifier THIN_AIR = Identifier.fromNamespaceAndPath(Mechanical.MODID, "stone_age/thin_air");
    static final Identifier STEADY_FLAME = Identifier.fromNamespaceAndPath(Mechanical.MODID, "bronze_age/steady_flame");

    private static final Map<Level, Map<BoundingBox, Quality>> FORCED = new WeakHashMap<>();
    private static final Map<UUID, State> STATES = new HashMap<>();

    private static final class State {
        int torch, lamp, bad, sprint;
    }

    /** The band by height alone, for a spot underground. */
    public static Quality zone(int y) {
        if (y >= THIN_TOP || y < UNDERWORLD_TOP) return Quality.GOOD;
        return y >= BAD_TOP ? Quality.THIN : Quality.BAD;
    }

    /** The cave biome's nudge: Flooded/Ice Caves one step fresher, Magma Vents one step worse (not in the Underworld). */
    public static Quality shifted(Quality q, Holder<Biome> biome, int y) {
        if (y < UNDERWORLD_TOP) return q;
        if (biome.is(ModBiomes.FLOODED_CAVES) || biome.is(ModBiomes.ICE_CAVES)) return q.better();
        return biome.is(ModBiomes.MAGMA_VENTS) ? q.worse() : q;
    }

    public static Quality quality(Level level, BlockPos pos) {
        if (level.dimension() != Level.OVERWORLD) return Quality.GOOD;
        Map<BoundingBox, Quality> forced = FORCED.get(level);
        if (forced != null) for (var e : forced.entrySet()) if (e.getKey().isInside(pos)) return e.getValue();
        if (level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) - pos.getY() < CaveDark.ENTER_DEPTH) return Quality.GOOD;
        return shifted(zone(pos.getY()), level.getBiome(pos), pos.getY());
    }

    /** Game tests: the air inside {@code box} is {@code q} whatever the height ({@code null} lifts it). */
    public static void force(Level level, BoundingBox box, @Nullable Quality q) {
        if (q == null) FORCED.getOrDefault(level, Map.of()).remove(box);
        else FORCED.computeIfAbsent(level, l -> new HashMap<>()).put(box, q);
    }

    // ---------------------------------------------------------------- placed torches and fires

    /** The unlit version of a lit torch (plain, copper or soul; standing or on a wall), or null if it is no lit torch. */
    static @Nullable BlockState unlit(BlockState state) {
        if (state.is(Blocks.TORCH) || state.is(Blocks.COPPER_TORCH) || state.is(Blocks.SOUL_TORCH)) return Mechanical.UNLIT_TORCH.get().defaultBlockState();
        if (state.is(Blocks.WALL_TORCH) || state.is(Blocks.COPPER_WALL_TORCH) || state.is(Blocks.SOUL_WALL_TORCH))
            return Mechanical.UNLIT_WALL_TORCH.get().defaultBlockState().setValue(WallTorchBlock.FACING, state.getValue(WallTorchBlock.FACING));
        return null;
    }

    static void putOut(ServerLevel level, BlockPos pos, BlockState unlit) {
        level.setBlock(pos, unlit, Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.3F, 1.6F);
    }

    /** A torch placed in bad air gets a fuse of 10-50 s (TorchBlockMixin.onPlace). */
    public static void torchPlaced(BlockState state, ServerLevel level, BlockPos pos) {
        if (unlit(state) != null && quality(level, pos) == Quality.BAD)
            level.scheduleTick(pos, state.getBlock(), BAD_TORCH_MIN + level.getRandom().nextInt(BAD_TORCH_SPREAD));
    }

    /** The fuse ran out (TorchBlockMixin.tick). */
    public static void torchFuse(BlockState state, ServerLevel level, BlockPos pos) {
        BlockState unlit = unlit(state);
        if (unlit != null && quality(level, pos) == Quality.BAD) choke(level, pos, unlit);
    }

    /** Random tick of a torch (Wind.torchTick): true if the air put it out. Bad air always, thin air now and then. */
    public static boolean torchTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        BlockState unlit = unlit(state);
        if (unlit == null) return false;
        Quality air = quality(level, pos);
        if (air == Quality.GOOD || air == Quality.THIN && random.nextFloat() >= THIN_TORCH) return false;
        choke(level, pos, unlit);
        return true;
    }

    private static void choke(ServerLevel level, BlockPos pos, BlockState unlit) {
        putOut(level, pos, unlit);
        for (ServerPlayer p : level.getPlayers(p -> p.blockPosition().closerThan(pos, 12))) Kettle.award(p, THIN_AIR);
    }

    /** Random tick of a lit campfire (Wind.campfireTick): true if bad air put it out cold. */
    static boolean campfireTick(BlockState state, ServerLevel level, BlockPos pos) {
        if (quality(level, pos) != Quality.BAD) return false;
        CampfireBlock.douse(null, level, pos, state);
        level.setBlock(pos, state.setValue(CampfireBlock.LIT, false), Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.2F);
        return true;
    }

    /** Random tick of a lit Fire Pit's corner (Wind.firePitTick): true if bad air put it out. */
    static boolean firePitTick(ServerLevel level, BlockPos pos) {
        if (quality(level, pos) != Quality.BAD || !(level.getBlockEntity(pos) instanceof FirePitBlockEntity pit)) return false;
        pit.douse();
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 1.0F);
        return true;
    }

    // ---------------------------------------------------------------- the player, once a second

    static boolean isTorch(ItemStack stack) {
        return stack.is(Items.TORCH) || stack.is(Items.COPPER_TORCH) || stack.is(Items.SOUL_TORCH);
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0 && !player.isSpectator()) second(player);
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
    }

    /** One second of air for a player: held torch and lamps burn, bad air tires. Public for the game test. */
    public static void second(Player player) {
        Quality air = quality(player.level(), BlockPos.containing(player.getEyePosition()));
        State s = STATES.computeIfAbsent(player.getUUID(), k -> new State());
        heldTorch(player, air, s);
        heldLamps(player, air, s);
        tire(player, air, s);
    }

    /** Seconds of burn a held torch has had (game test). */
    public static int torchBurn(Player player) {
        State s = STATES.get(player.getUUID());
        return s == null ? 0 : s.torch;
    }

    private static void heldTorch(Player player, Quality air, State s) {
        InteractionHand hand = isTorch(player.getMainHandItem()) ? InteractionHand.MAIN_HAND : isTorch(player.getOffhandItem()) ? InteractionHand.OFF_HAND : null;
        if (hand == null) {
            s.torch = 0;
            return;
        }
        if (air == Quality.GOOD) return; // keeps what it has burnt
        int rate = air == Quality.BAD ? BAD_RATE : 1;
        s.torch += rate;
        if (!(player.level() instanceof ServerLevel level)) return;
        double x = player.getX(), y = player.getEyeY() - 0.3, z = player.getZ();
        if (s.torch >= TORCH_LIFE) {
            s.torch = 0;
            player.setItemInHand(hand, new ItemStack(Mechanical.UNLIT_TORCH_ITEM.get(), player.getItemInHand(hand).getCount()));
            level.playSound(null, x, y, z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.6F, 1.4F);
            level.sendParticles(ParticleTypes.SMOKE, x, y, z, 8, 0.1, 0.1, 0.1, 0.02);
            player.sendOverlayMessage(Component.translatable("message.mechanical.air.torch_out"));
            if (player instanceof ServerPlayer sp) Kettle.award(sp, THIN_AIR);
        } else if ((TORCH_LIFE - s.torch) / rate <= WARN_SECONDS) {
            // guttering: smoke, a stray spark and a hiss each second
            level.sendParticles(ParticleTypes.SMOKE, x, y, z, 3, 0.08, 0.08, 0.08, 0.01);
            level.sendParticles(ParticleTypes.SMALL_FLAME, x, y, z, 1, 0.05, 0.05, 0.05, 0.0);
            level.playSound(null, x, y, z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.15F, 2.0F);
        }
    }

    private static void heldLamps(Player player, Quality air, State s) {
        boolean burning = false;
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (!(stack.getItem() instanceof LampItem lamp) || !LampItem.lit(stack)) continue;
            if (!lamp.lamp().copesWith().allows(air)) {
                LampItem.set(stack, LampItem.fuel(stack), false);
                player.level().playSound(null, player.getX(), player.getEyeY(), player.getZ(), SoundEvents.CANDLE_EXTINGUISH, SoundSource.PLAYERS, 1.0F, 0.8F);
                player.sendOverlayMessage(Component.translatable("message.mechanical.air.lamp_out"));
                continue;
            }
            burning = true;
            if (s.lamp + 1 >= LAMP_FILL_SECONDS) {
                int fuel = LampItem.fuel(stack) - 1;
                LampItem.set(stack, Math.max(0, fuel), fuel > 0);
            }
            if (player.getEyeY() < BAD_TOP && player instanceof ServerPlayer sp) Kettle.award(sp, STEADY_FLAME);
        }
        s.lamp = burning ? (s.lamp + 1) % LAMP_FILL_SECONDS : s.lamp;
    }

    private static void tire(Player player, Quality air, State s) {
        if (air != Quality.BAD) {
            s.bad = s.sprint = 0; // fresh air clears the head at once; the short effects run out in a few seconds
            return;
        }
        if (++s.bad < FATIGUE_AFTER) return;
        if (s.bad == FATIGUE_AFTER) player.sendOverlayMessage(Component.translatable("message.mechanical.air.tired"));
        player.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 60, 0, true, true));
        if (!player.isSprinting()) {
            s.sprint = 0;
        } else if (++s.sprint >= SPRINT_BREATH) {
            s.sprint = 0;
            player.setSprinting(false);
            player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 0, true, true));
            player.sendOverlayMessage(Component.translatable("message.mechanical.air.breath"));
        }
    }

    private Air() {}
}
