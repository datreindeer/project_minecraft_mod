package com.mechanical.village;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalFighter;
import com.mechanical.capital.MeleeKind;
import com.mechanical.magic.SpellBolt;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The town guild's yard as a place to be tested (docs/town-life-plan.md, 2a): the targets of the yards (TownWorks: straw men and pells,
 * the butts, the arcane targets) count what is struck at them. A trial, given by the master ({@link TownGuild}), takes the player on as
 * Apprentice: for magic six of the yard's targets hit with spells within a minute; for the bow ten arrows at the butts for sixty points or
 * more (a target's middle 10, its rings 8, 6 and 4, a straw bale or clout butt 2); for the blade a bout with one of the guild until either
 * is down to half its health (nobody dies: CapitalFighter#sparring). A contest is a harder trial ({@link Test#contest}), set by a task.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class GuildYard {
    /** How far from where it was given a trial's targets may stand. */
    static final double REACH = 48;
    /** Arrows a trial at the butts takes. */
    static final int ARROWS = 10;
    /** What each kind's trial asks (hits, points, -), and its time in ticks; a contest asks more ({@link #need}). */
    static final int[] NEED = {6, 60, 0};
    static final int[] TIME = {1200, 2400, 1800};
    /** The target pieces of the yards (CapitalFurniture, without their "castle_" prefix). */
    static final Set<String> TARGETS = Set.of("arcane_target", "arcane_practice_dummy", "archery_target", "archery_butt", "archery_clout_butt",
            "archery_straw_bale", "melee_training_dummy", "melee_pell", "melee_sandbag_frame");
    private static final String SHOT = "mechanical.guild_shot";

    /**
     * One trial or contest under way: its kind, whose master gave it and where, until when, what has been done ({@code done}: hits or
     * points, {@code shots}: arrows loosed), the bout's partner, and for a contest its task's id (null: the trial for Apprentice).
     */
    static final class Test {
        final ServerPlayer player;
        final int kind;
        final BlockPos at;
        final long until;
        final int need;
        final @Nullable String contest;
        int done, shots;
        long settle = -1;
        @Nullable CapitalFighter foe;

        Test(ServerPlayer player, int kind, BlockPos at, long until, int need, @Nullable String contest) {
            this.player = player;
            this.kind = kind;
            this.at = at;
            this.until = until;
            this.need = need;
            this.contest = contest;
        }
    }

    static final Map<UUID, Test> RUNNING = new HashMap<>();

    private GuildYard() {}

    static @Nullable Test running(ServerPlayer player) {
        return RUNNING.get(player.getUUID());
    }

    /** The trial's (level 0) or a contest's (1, 2) ask: hits, points, or for a bout how hard the partner strikes (tenths of a heart). */
    static int need(int kind, int level) {
        return switch (kind) {
            case 0 -> NEED[0] + 4 * level;
            case 1 -> NEED[1] + 8 * level;
            default -> 15 + 5 * level;
        };
    }

    /**
     * Starts a trial (contest null) or contest given by {@code master}; false (and the master says why) when one is under way, or for a
     * bout when the player is not fit for it or nobody is there to spar.
     */
    static boolean start(ServerPlayer player, Entity master, int kind, @Nullable String contest, int level) {
        if (RUNNING.containsKey(player.getUUID())) return false;
        ServerLevel world = (ServerLevel) player.level();
        Test t = new Test(player, kind, master.blockPosition(), world.getGameTime() + TIME[kind], need(kind, level), contest);
        if (kind == 2) {
            if (player.getHealth() <= player.getMaxHealth() * 0.75F) {
                say(player, "talk.mechanical.town_guild.melee.master.rest");
                return false;
            }
            t.foe = partner(world, master);
            if (t.foe == null) return false;
            t.foe.sparring = player;
            t.foe.sparHit = t.need / 10.0F;
            t.foe.setHealth(t.foe.getMaxHealth());
        }
        RUNNING.put(player.getUUID(), t);
        player.sendSystemMessage(Component.translatable("message.mechanical.guild.trial." + TownGuild.KINDS[kind] + (contest != null ? ".contest" : ""),
                t.need, TIME[kind] / 20).withStyle(ChatFormatting.YELLOW));
        world.playSound(null, master.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.NEUTRAL, 1.0F, 1.2F);
        return true;
    }

    /** Who spars: the nearest of the guild in the yard (not the master), else the master himself. */
    private static @Nullable CapitalFighter partner(ServerLevel level, Entity master) {
        CapitalFighter best = null;
        for (CapitalFighter f : level.getEntitiesOfClass(CapitalFighter.class, new AABB(master.blockPosition()).inflate(32),
                f -> f.isAlive() && f.entityTags().contains(TownGuild.TAG) && f.sparring == null && f.kind() != MeleeKind.GUILDMASTER))
            if (best == null || f.distanceToSqr(master) < best.distanceToSqr(master)) best = f;
        return best != null ? best : master instanceof CapitalFighter m && m.sparring == null ? m : null;
    }

    private static void say(ServerPlayer player, String key) {
        player.sendSystemMessage(Component.translatable(key).withStyle(ChatFormatting.GRAY));
    }

    // ---- what is struck at the targets

    /** The target piece at {@code pos} ("archery_target"), or null when it is none. */
    static @Nullable String target(Level level, BlockPos pos) {
        String id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath();
        if (!id.startsWith("castle_")) return null;
        id = id.substring("castle_".length());
        return TARGETS.contains(id) ? id : null;
    }

    /** Points for an arrow at {@code hit} in the target piece {@code name} at {@code pos}: by its rings on a target's face, 2 on straw. */
    static int points(Level level, BlockPos pos, String name, Vec3 hit) {
        if (!name.equals("archery_target")) return name.startsWith("archery_") ? 2 : 0;
        BlockState state = level.getBlockState(pos);
        BlockPos low = pos, high = pos;
        while (level.getBlockState(low.below()).is(state.getBlock())) low = low.below();
        while (level.getBlockState(high.above()).is(state.getBlock())) high = high.above();
        double cy = (low.getY() + high.getY() + 1) / 2.0;
        Direction facing = state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING) ? state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING) : Direction.NORTH;
        double across = facing.getAxis() == Direction.Axis.Z ? hit.x - (pos.getX() + 0.5) : hit.z - (pos.getZ() + 0.5);
        double off = Math.hypot(across, hit.y - cy);
        return off < 0.3 ? 10 : off < 0.55 ? 8 : off < 0.8 ? 6 : 4;
    }

    /** An arrow or a spell landed: counts for its shooter's trial or contest when it struck one of the yard's targets near it. */
    @SubscribeEvent
    static void onImpact(ProjectileImpactEvent event) {
        Projectile p = event.getProjectile();
        if (!(p.level() instanceof ServerLevel level) || !(p.getOwner() instanceof ServerPlayer player)) return;
        boolean arrow = p instanceof AbstractArrow;
        if (!arrow && !(p instanceof SpellBolt)) return;
        HitResult hit = event.getRayTraceResult();
        String name = hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK ? target(level, b.getBlockPos()) : null;
        if (arrow) {
            if (!p.entityTags().contains(SHOT)) return;
            p.removeTag(SHOT); // a bounce does not score twice
        }
        if (name == null) return;
        BlockPos pos = ((BlockHitResult) hit).getBlockPos();
        Test t = running(player);
        int kind = arrow ? 1 : 0, points = arrow ? points(level, pos, name, hit.getLocation()) : 1;
        if (t == null) {
            GuildTraining.hit(player, kind, pos, arrow ? points : GuildTraining.SPELL_XP);
            return;
        }
        if (t.kind != kind || !near(t, pos)) return;
        int got = points;
        t.done += got;
        player.sendOverlayMessage(Component.translatable("message.mechanical.guild.trial.score." + TownGuild.KINDS[kind], got, t.done, t.need));
    }

    private static boolean near(Test t, BlockPos pos) {
        return t.at.distSqr(pos) <= REACH * REACH;
    }

    /** An arrow loosed in a trial at the butts: counted, and marked so its landing scores. */
    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getEntity() instanceof AbstractArrow arrow) || !(arrow.getOwner() instanceof ServerPlayer player)) return;
        Test t = running(player);
        if (t == null || t.kind != 1 || t.shots >= ARROWS) return;
        arrow.addTag(SHOT);
        if (++t.shots == ARROWS) t.settle = event.getLevel().getGameTime() + 60; // the last one has time to land
    }

    /** A blow at a straw man or pell (left click on it), at most one a swing. */
    @SubscribeEvent
    static void onStrike(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START || !(event.getEntity() instanceof ServerPlayer player)) return;
        String name = target(player.level(), event.getPos());
        if (name != null && name.startsWith("melee_")) struck(player, event.getPos());
    }

    /** When each player last struck at a target: one blow a swing counts. */
    private static final Map<UUID, Long> LAST_BLOW = new HashMap<>();

    /** A blow at a yard's straw man or pell with a weapon in hand: XP in an hour of training. Returns the XP given. */
    static int struck(ServerPlayer player, BlockPos pos) {
        long now = player.level().getGameTime();
        Long last = LAST_BLOW.put(player.getUUID(), now);
        if (last != null && now - last < 10 || player.getAttributeValue(Attributes.ATTACK_DAMAGE) <= 1.0) return 0;
        return GuildTraining.hit(player, 2, pos, GuildTraining.BLOW_XP);
    }

    // ---- the end of a trial

    @SubscribeEvent
    static void onTick(ServerTickEvent.Post event) {
        if (RUNNING.isEmpty()) return;
        for (var it = RUNNING.entrySet().iterator(); it.hasNext();) {
            var e = it.next();
            Test t = e.getValue();
            ServerPlayer player = t.player.isRemoved() && !t.player.isDeadOrDying() ? null : t.player; // logged out
            Boolean passed = player == null || !player.isAlive() ? Boolean.FALSE : judge(player, t);
            if (passed == null) continue;
            it.remove();
            end(player, t, passed);
        }
    }

    /** True passed, false failed, null still going. */
    private static @Nullable Boolean judge(ServerPlayer player, Test t) {
        long now = player.level().getGameTime();
        if (t.kind == 2) {
            CapitalFighter foe = t.foe;
            if (foe == null || !foe.isAlive() || foe.sparring != player || player.distanceToSqr(foe) > 24 * 24) return false;
            if (foe.getHealth() <= foe.getMaxHealth() / 2) return true;
            if (player.getHealth() <= player.getMaxHealth() / 2) return false;
            return now > t.until ? false : null;
        }
        if (t.kind == 0 && t.done >= t.need) return true;
        if (t.kind == 1 && t.settle >= 0 && now >= t.settle) return t.done >= t.need;
        return now > t.until ? t.kind == 1 && t.done >= t.need : null;
    }

    private static void end(@Nullable ServerPlayer player, Test t, boolean passed) {
        if (t.foe != null) {
            t.foe.sparring = null;
            t.foe.setHealth(t.foe.getMaxHealth());
        }
        if (player == null) return;
        String kind = TownGuild.KINDS[t.kind];
        player.sendSystemMessage(Component.translatable("message.mechanical.guild.trial." + (passed ? "passed" : "failed"), t.done, t.need)
                .withStyle(passed ? ChatFormatting.GREEN : ChatFormatting.RED));
        player.level().playSound(null, player.blockPosition(), passed ? SoundEvents.PLAYER_LEVELUP : SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.8F, 1.0F);
        if (!passed) return;
        if (t.contest == null) {
            GuildRanks.promote(player, t.kind, GuildRanks.APPRENTICE);
            say(player, "talk.mechanical.town_guild." + kind + ".master.welcome");
        } else GuildQuests.contestWon(player, t.kind, t.contest);
    }

    /** For tests and commands: ends any trial of this player now, as failed. */
    static void cancel(ServerPlayer player) {
        Test t = RUNNING.remove(player.getUUID());
        if (t != null) end(null, t, false);
    }
}
