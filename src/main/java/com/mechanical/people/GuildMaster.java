package com.mechanical.people;

import com.mechanical.Coins;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * The Guild Master of the Mage Guild: an old archmage in a violet robe, a long starred cape and a high collar (art:
 * scripts/gen_wizards.py, client.people.GuildMasterModel). He fights like any Wizard but neither trades nor sets the Order's
 * tasks: he takes members in. A player on the Order's last task (WizardGoods "guild"), or whose tribe has done it, pays
 * {@link WizardGoods#GUILD_FEE} gold and joins ({@link #join}). The Capital sets one at the Mage Guild (capital.CapitalMageSpawns,
 * {@link #keepPost}): that one stays on his spot, fights nothing and only /kill harms him; one from a spawn egg is an ordinary Wizard.
 */
public class GuildMaster extends Wizard {
    /** The Capital's own: his spot (null for any other Guild Master), the way he faces there, the chunk he was set in. */
    private BlockPos post;
    private float postYaw;
    private long origin;

    /** Makes him the Capital's resident at {@code at}. */
    public void keepPost(BlockPos at, float yaw, long chunk) {
        post = at.immutable();
        postYaw = yaw;
        origin = chunk;
        setPersistenceRequired();
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.0); // saved with him, like the post
        getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
    }

    /** Is he the Capital's resident set with this chunk (what /capital rebuild takes away). */
    public boolean setBy(long chunk) {
        return post != null && origin == chunk;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return (post == null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) && super.hurtServer(level, source, damage);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return post == null && super.canAttack(target);
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return post == null && super.canBeSeenAsEnemy();
    }

    @Override
    public boolean isAttackable() {
        return post == null && super.isAttackable();
    }

    @Override
    public boolean isPushable() {
        return post == null && super.isPushable();
    }

    @Override
    protected void doPush(Entity entity) {
        if (post == null) super.doPush(entity);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (post == null) return;
        output.store("capital_post", BlockPos.CODEC, post);
        output.putFloat("capital_yaw", postYaw);
        output.putLong("capital_origin", origin);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        post = input.read("capital_post", BlockPos.CODEC).orElse(null);
        postYaw = input.getFloatOr("capital_yaw", 0);
        origin = input.getLongOr("capital_origin", 0);
    }

    public GuildMaster(EntityType<? extends GuildMaster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Wizard.createAttributes().add(Attributes.MAX_HEALTH, 60.0);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (post != null) {
            getNavigation().stop();
            Vec3 at = Vec3.atBottomCenterOf(post);
            if (position().subtract(at).horizontalDistanceSqr() > 0.25) teleportTo(at.x, at.y, at.z);
            if (level.getNearestPlayer(this, 8) == null) {
                yBodyRot = yHeadRot = postYaw;
                setYRot(postYaw);
            }
        }
        if (tickCount % 9 == 0) { // the cape's hem thins into motes of violet light behind him
            double yaw = yBodyRot * Mth.DEG_TO_RAD, back = 0.45;
            level.sendParticles(ParticleTypes.WITCH, getX() + Math.sin(yaw) * back, getY() + 0.25, getZ() - Math.cos(yaw) * back, 1, 0.22, 0.12, 0.22, 0.0);
        }
    }

    /** May {@code player} join now: not a member, the Order's line at its last task or beyond, and not shut out by the Order. */
    static boolean mayJoin(Player player) {
        OakQuests.Line line = OakQuests.Line.WIZARDS;
        return !Wizards.guildMember(player) && OakQuests.of(line, player).stage() >= WizardGoods.QUESTS.size() - 1 && !OakQuests.closed(line, player);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!isAlive() || player.getItemInHand(hand).is(Wizards.GUILD_MASTER_SPAWN_EGG.get())) return InteractionResult.PASS;
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer sp)) return InteractionResult.CONSUME;
        getNavigation().stop();
        getLookControl().setLookAt(player);
        Tribe order = Tribe.of(Tribe.WIZARDS);
        String line = getTarget() != null || order.hostileTo(sp) ? "refuse"
                : Wizards.guildMember(sp) ? "member" : mayJoin(sp) ? "fee" : "not_yet";
        if (line.equals("refuse")) playSound(SoundEvents.VILLAGER_NO, 1.0F, getVoicePitch());
        TribeDialog.open(sp, this, Component.translatable("talk.mechanical.guild_master." + line, WizardGoods.GUILD_FEE),
                line.equals("fee") ? TribeDialog.JOIN : 0);
        return InteractionResult.SUCCESS_SERVER;
    }

    @Override
    public void answer(ServerPlayer player, int choice) {
        if (choice != TribeDialog.CHOOSE_JOIN || getTarget() != null || !mayJoin(player)) return;
        if (!join(player)) TribeDialog.open(player, this, Component.translatable("talk.mechanical.guild_master.poor", WizardGoods.GUILD_FEE), 0);
        else TribeDialog.open(player, this, Component.translatable("talk.mechanical.guild_master.welcome"), 0);
    }

    /**
     * Takes the fee ({@link WizardGoods#GUILD_FEE} gold coins' worth, change given) and makes {@code player} a member: the
     * Order's last task is done for their tribe, they gain standing with the Order. False, and nothing taken, if they cannot pay.
     */
    static boolean join(ServerPlayer player) {
        if (!mayJoin(player) || !Coins.pay(player, WizardGoods.GUILD_FEE * Coins.GOLD)) return false;
        OakQuests.Line line = OakQuests.Line.WIZARDS;
        OakQuests.Progress p = OakQuests.of(line, player);
        if (!p.finished(line)) {
            OakQuests.set(line, player, new OakQuests.Progress(p.stage() + 1, 0, false));
            player.sendSystemMessage(Component.translatable("message.mechanical.wizard_quest.done", Component.translatable("quest.mechanical.wizard.guild")));
            com.mechanical.FirePit.award(player, "folklore/wizard_quest");
        }
        player.setData(Wizards.MAGE_GUILD, true);
        Tribe.of(Tribe.WIZARDS).addReputation(player, OakQuests.STANDING_PER_QUEST);
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 0.8F);
        com.mechanical.FirePit.award(player, "folklore/mage_guild");
        return true;
    }
}
