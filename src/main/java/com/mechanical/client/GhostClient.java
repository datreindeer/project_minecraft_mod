package com.mechanical.client;

import com.mechanical.Mechanical;
import com.mechanical.clan.Downed;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;

/**
 * A player in ghost form (clan.Downed.isGhost, graves.Graves) as everyone sees him: the skin is not drawn
 * (mixin.LivingEntityRendererMixin) but a ghost in its place, see-through and lit by itself (textures/entity/ghost.png:
 * one blue ramp, a hood round a pale face, lit hands, legs thinning into strands of mist) with an additive glow over it
 * (ghost_glow.png: eyes, hands, the heart, the edges) that breathes. He drifts rather than walks ({@link #pose}): bobbing
 * a little off the ground, legs trailing together, arms afloat; wisps of light fall off him. No armour, held items or
 * cape show. Textures: scripts/gen_graves.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class GhostClient {
    private static final ContextKey<Boolean> GHOST = new ContextKey<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "ghost"));
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/ghost.png");
    private static final Identifier GLOW = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/ghost_glow.png");

    public static boolean isGhost(LivingEntityRenderState state) {
        return state.getRenderData(GHOST) != null;
    }

    @SubscribeEvent
    static void renderStateModifiers(RegisterRenderStateModifiersEvent event) {
        event.registerAvatarEntityModifier(new AvatarRenderStateModifier() {
            @Override
            public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state) {
                if (!(avatar instanceof Player p) || !Downed.isGhost(p)) return;
                state.setRenderData(GHOST, true);
                state.rightHandItemState.clear();
                state.leftHandItemState.clear();
                state.headEquipment = state.chestEquipment = state.legsEquipment = state.feetEquipment = ItemStack.EMPTY;
                state.showJacket = state.showLeftSleeve = state.showRightSleeve = state.showLeftPants = state.showRightPants = state.showCape = false;
                state.showHat = true; // the hood's halo
                state.parrotOnLeftShoulder = state.parrotOnRightShoulder = null;
            }
        });
    }

    @SubscribeEvent
    static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            AvatarRenderer<?> renderer = event.getPlayerRenderer(skin);
            if (renderer != null) renderer.addLayer(new Layer(renderer));
        }
    }

    /** The ghost drawn over the (hidden) body: see-through and self-lit, then its glow, both breathing slowly. */
    static final class Layer extends RenderLayer<AvatarRenderState, PlayerModel> {
        Layer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
            if (!isGhost(state)) return;
            float t = state.ageInTicks;
            float body = 0.8F + 0.08F * Mth.sin(t * 0.11F) + 0.04F * Mth.sin(t * 0.31F + 1.3F);
            collector.submitModel(getParentModel(), state, pose, RenderTypes.entityTranslucentEmissive(TEXTURE), LightCoordsUtil.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, ARGB.white(body), null, state.outlineColor);
            float glow = 0.7F + 0.3F * Mth.sin(t * 0.08F);
            collector.order(1).submitModel(getParentModel(), state, pose, RenderTypes.eyes(GLOW), LightCoordsUtil.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, ARGB.colorFromFloat(1.0F, glow, glow, glow), null, state.outlineColor);
        }
    }

    /** End of HumanoidModel#setupAnim (via DownedClient.poseLimbs): drifting, not walking. Model y grows downwards. */
    public static void pose(HumanoidModel<?> m, HumanoidRenderState s) {
        if (s.getRenderData(GHOST) == null) return;
        float t = s.ageInTicks, spd = Math.min(1.0F, s.walkAnimationSpeed);
        // the legs together and trailing behind, more so as he glides along
        m.rightLeg.xRot = 0.15F + 0.35F * spd + Mth.sin(t * 0.07F) * 0.06F;
        m.leftLeg.xRot = 0.22F + 0.35F * spd + Mth.sin(t * 0.07F + 1.1F) * 0.06F;
        m.rightLeg.yRot = m.leftLeg.yRot = 0;
        m.rightLeg.zRot = 0.04F;
        m.leftLeg.zRot = -0.04F;
        // the arms held a little forward and out, afloat (only a trace of the walking swing)
        m.rightArm.xRot = m.rightArm.xRot * 0.25F - 0.25F + Mth.sin(t * 0.06F) * 0.08F;
        m.leftArm.xRot = m.leftArm.xRot * 0.25F - 0.25F + Mth.sin(t * 0.06F + 2.0F) * 0.08F;
        m.rightArm.zRot = 0.2F + Mth.sin(t * 0.05F) * 0.05F;
        m.leftArm.zRot = -0.2F - Mth.sin(t * 0.05F) * 0.05F;
        // bobbing up and down, a little off the ground
        float bob = -2.0F + Mth.sin(t * 0.08F) * 1.2F;
        for (ModelPart part : new ModelPart[] {m.head, m.body, m.rightArm, m.leftArm, m.rightLeg, m.leftLeg}) part.y += bob;
    }

    /** Wisps of light falling off a ghost's legs. */
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        for (Player p : mc.level.players()) {
            if (!Downed.isGhost(p) || p.tickCount % 4 != 0 || p.isInvisible()) continue;
            RandomSource r = p.getRandom();
            double x = p.getX() + (r.nextDouble() - 0.5) * 0.45, z = p.getZ() + (r.nextDouble() - 0.5) * 0.45;
            double y = p.getY() + 0.15 + r.nextDouble() * 0.6;
            mc.level.addParticle(ParticleTypes.END_ROD, x, y, z, (r.nextDouble() - 0.5) * 0.01, -0.012, (r.nextDouble() - 0.5) * 0.01);
        }
    }

    private GhostClient() {}
}
