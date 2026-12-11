package com.mechanical.people;

import com.mechanical.FirePit;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Eldrin, the old grey man of the main quest (docs/main-quest-plan.md): one per world, in his house near the World Spawn
 * (worldgen.EldrinHouse). Built on Wizard but not of the Order, and drawn as a poor old scholar: he stays by his hearth, fights nothing, cannot be
 * harmed, and tells the world's secrets and the prophecy of the World Eater.
 */
public class Eldrin extends Wizard {
    private BlockPos post;

    public Eldrin(EntityType<? extends Eldrin> type, Level level) {
        super(type, level);
    }

    public void keepPost(BlockPos at, float yaw) {
        post = at.immutable();
        snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        yBodyRot = yHeadRot = yaw;
        setPersistenceRequired();
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(2, new RandomLookAroundGoal(this));
    }

    @Override
    protected void customServerAiStep(ServerLevel level) { // none of a Wizard's: no fire, no Order
        if (post != null && position().distanceToSqr(Vec3.atBottomCenterOf(post)) > 0.25) teleportTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && super.hurtServer(level, source, damage);
    }

    @Override
    public boolean canBeSeenAsEnemy() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {}

    @Override
    public boolean canAttack(LivingEntity target) {
        return false;
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!isAlive()) return InteractionResult.PASS;
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer sp)) return InteractionResult.CONSUME;
        getLookControl().setLookAt(player);
        ambientSoundTime = -1200; // no muttering over his own tale
        var done = sp.level().getServer().getAdvancements().get(net.minecraft.resources.Identifier.fromNamespaceAndPath("mechanical", "main_quest/eldrin"));
        boolean heard = done != null && sp.getAdvancements().getOrStartProgress(done).isDone();
        Component memories = heard ? WardMemories.eldrin(sp) : null; // the tale first, then letters and insignia
        if (memories != null) {
            TribeDialog.open(sp, this, memories, 0);
            return InteractionResult.SUCCESS_SERVER;
        }
        TribeDialog.open(sp, this, heard ? Component.translatable("talk.mechanical.eldrin.again") : tale(sp), 0);
        FirePit.award(sp, "main_quest/root");
        FirePit.award(sp, "main_quest/eldrin");
        return InteractionResult.SUCCESS_SERVER;
    }

    /**
     * His whole tale, paragraph by paragraph (the talk screen pages it). The Old Ward's saga is Old Aldric's to tell
     * (docs/wardens-clearing-plan.md §9): Eldrin sends the player to Lindholt, with the way when the village stands.
     */
    static Component tale(ServerPlayer sp) {
        String[] keys = {"1", "aldric", "2", "3", "4", "5", "6", "7"}; // voice clips are named by key
        Component[] more = new Component[keys.length];
        for (int i = 0; i < more.length; i++) more[i] = Component.translatable("talk.mechanical.eldrin.tale." + keys[i]);
        net.minecraft.core.BlockPos lindholt = com.mechanical.worldgen.Lindholt.centre((ServerLevel) sp.level());
        if (lindholt != null) more[1] = NpcTalk.join(more[1], Component.translatable("talk.mechanical.eldrin.aldric_way",
                com.mechanical.worldgen.EldrinHouse.way(sp.blockPosition(), lindholt)));
        return NpcTalk.join(Component.translatable("talk.mechanical.eldrin.tale.0"), more);
    }

    @Override
    public void answer(ServerPlayer player, int choice) {}

    // ---- what he mutters by the fire (scripts/gen_voices.py)

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.fromNamespaceAndPath("mechanical", "eldrin.idle"));
    }

    @Override
    public int getAmbientSoundInterval() {
        return 300;
    }

    @Override
    public float getVoicePitch() {
        return 1.0F;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (post != null) output.store("post", BlockPos.CODEC, post);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        post = input.read("post", BlockPos.CODEC).orElse(null);
    }
}
