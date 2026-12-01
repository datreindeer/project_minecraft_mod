package com.mechanical.client.people;

import java.util.EnumMap;
import java.util.Map;

import com.mechanical.Mechanical;
import com.mechanical.rift.RiftCreatures;
import com.mechanical.rift.RiftMonster;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The Rift's creatures on screen: one model class moves whatever parts a creature has (boxes: scripts/gen_rift_monsters.py). */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class RiftMonsterClient {
    private static final Map<RiftMonster.Kind, ModelLayerLocation> LAYERS = new EnumMap<>(RiftMonster.Kind.class);

    static {
        for (RiftMonster.Kind kind : RiftMonster.Kind.values())
            LAYERS.put(kind, new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, kind.id()), "main"));
    }

    private static LayerDefinition geometry(RiftMonster.Kind kind) {
        return switch (kind) {
            case ASH_HUSK -> RiftMonsterGeometry.ashHusk();
            case ASHEN_WRETCH -> RiftMonsterGeometry.ashenWretch();
            case CHAIN_WRAITH -> RiftMonsterGeometry.chainWraith();
            case BLOODBOUND_KNIGHT -> RiftMonsterGeometry.bloodboundKnight();
            case EYE_ACOLYTE -> RiftMonsterGeometry.eyeAcolyte();
            case GATEWARDEN -> RiftMonsterGeometry.gatewarden();
        };
    }

    /** How much bigger than its boxes each is drawn, to fill its hitbox. */
    private static float size(RiftMonster.Kind kind) {
        return switch (kind) {
            case BLOODBOUND_KNIGHT -> 1.15F;
            case EYE_ACOLYTE -> 0.92F;
            case GATEWARDEN -> 1.95F;
            default -> 1.0F;
        };
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        LAYERS.forEach((kind, layer) -> event.registerLayerDefinition(layer, () -> geometry(kind)));
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        RiftCreatures.MONSTERS.forEach((kind, type) -> event.registerEntityRenderer(type.get(), context -> new Renderer(context, kind)));
    }

    public static class State extends LivingEntityRenderState {
        public RiftMonster.Kind kind = RiftMonster.Kind.ASH_HUSK;
        /** 0 to 1 through a blow, and 0 to 1 of how hard it is working its trick. */
        public float attack, casting;
    }

    private static final class Model extends EntityModel<State> {
        private final ModelPart body, head, rightArm, leftArm, rightLeg, leftLeg, skirt, tatter, rightChain, leftChain, orb, weapon;

        Model(ModelPart root) {
            super(root, RenderTypes::entityCutout);
            body = root.getChild("body");
            head = child(body, "head");
            rightArm = child(body, "right_arm");
            leftArm = child(body, "left_arm");
            rightLeg = child(root, "right_leg");
            leftLeg = child(root, "left_leg");
            skirt = child(body, "skirt");
            tatter = skirt == null ? null : child(skirt, "tatter");
            rightChain = rightArm == null ? null : child(rightArm, "right_chain");
            leftChain = leftArm == null ? null : child(leftArm, "left_chain");
            orb = rightArm == null ? null : child(rightArm, "orb");
            weapon = rightArm == null ? null : child(rightArm, "weapon");
        }

        private static ModelPart child(ModelPart parent, String name) {
            return parent.hasChild(name) ? parent.getChild(name) : null;
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            float t = s.ageInTicks, walk = s.walkAnimationPos * 0.6662F, speed = Math.min(1.0F, s.walkAnimationSpeed);
            float blow = Mth.sin(s.attack * Mth.PI), cast = s.casting;
            head.yRot = Mth.clamp(s.yRot, -60.0F, 60.0F) * Mth.DEG_TO_RAD;
            head.xRot += s.xRot * Mth.DEG_TO_RAD;
            rightArm.xRot += Mth.cos(walk + Mth.PI) * 0.8F * speed + Mth.sin(t * 0.07F) * 0.05F - blow * 2.2F - cast * 1.5F;
            leftArm.xRot += Mth.cos(walk) * 0.8F * speed - Mth.sin(t * 0.07F) * 0.05F - cast * 1.5F;
            if (rightLeg != null) {
                rightLeg.xRot = Mth.cos(walk) * 1.1F * speed;
                leftLeg.xRot = Mth.cos(walk + Mth.PI) * 1.1F * speed;
            } else {
                body.y += Mth.sin(t * 0.09F) * 1.0F; // it hovers
            }
            if (skirt != null) {
                skirt.xRot += Mth.sin(t * 0.08F) * 0.05F + 0.18F * speed;
                tatter.xRot += Mth.sin(t * 0.08F - 1.1F) * 0.09F + 0.22F * speed;
            }
            if (rightChain != null) { // the chains hang true whatever the arm does, and swing late; thrown, they stream out
                rightChain.xRot = -rightArm.xRot * (1 - cast) + Mth.sin(t * 0.11F) * 0.12F;
                leftChain.xRot = -leftArm.xRot * (1 - cast) + Mth.sin(t * 0.11F + 2.2F) * 0.12F;
                rightChain.zRot = -rightArm.zRot;
                leftChain.zRot = -leftArm.zRot;
            }
            if (orb != null) {
                orb.y += Mth.sin(t * 0.17F) * 1.2F + 2.0F * cast;
                orb.yRot = t * 0.12F;
                orb.xRot = t * 0.07F;
                orb.xScale = orb.yScale = orb.zScale = 1.0F + 0.7F * cast;
            }
            if (weapon != null && s.kind == RiftMonster.Kind.GATEWARDEN) {
                weapon.xRot = -rightArm.xRot * 0.8F + Mth.sin(t * 0.09F) * 0.18F;
                weapon.zRot = Mth.sin(t * 0.07F) * 0.12F;
            }
            if (s.kind == RiftMonster.Kind.GATEWARDEN && cast > 0) { // both fists to the ground
                rightArm.xRot = leftArm.xRot = Mth.lerp(cast, rightArm.xRot, -2.6F + 3.0F * (1 - cast));
                body.xRot += 0.4F * (1 - cast);
            }
        }
    }

    private static final class Renderer extends MobRenderer<RiftMonster, State, Model> {
        private final RiftMonster.Kind kind;
        private final Identifier skin;

        Renderer(EntityRendererProvider.Context context, RiftMonster.Kind kind) {
            super(context, new Model(context.bakeLayer(LAYERS.get(kind))), kind == RiftMonster.Kind.GATEWARDEN ? 1.1F : 0.45F);
            this.kind = kind;
            this.skin = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/rift/" + kind.id() + ".png");
            RenderType glow = RenderTypes.eyes(Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/rift/" + kind.id() + "_glow.png"));
            addLayer(new EyesLayer<State, Model>(this) {
                @Override
                public RenderType renderType() {
                    return glow;
                }
            });
        }

        @Override
        public State createRenderState() {
            return new State();
        }

        @Override
        public void extractRenderState(RiftMonster monster, State state, float partialTicks) {
            super.extractRenderState(monster, state, partialTicks);
            state.kind = kind;
            state.attack = monster.getSwingAnimation(partialTicks);
            state.casting = monster.casting() > 0 ? Mth.sin(Mth.PI * monster.casting() / (float) RiftMonster.CAST_TICKS) : 0;
        }

        @Override
        protected void scale(State state, PoseStack pose) {
            float s = size(kind);
            pose.scale(s, s, s);
        }

        @Override
        public Identifier getTextureLocation(State state) {
            return skin;
        }
    }

    private RiftMonsterClient() {}
}
