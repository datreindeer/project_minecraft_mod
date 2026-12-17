package com.mechanical.client.hostile;

import java.util.function.Function;
import java.util.function.Supplier;

import com.mechanical.Mechanical;
import com.mechanical.hostile.Gast;
import com.mechanical.hostile.Necromancer;
import com.mechanical.hostile.NightMagic;
import com.mechanical.hostile.NightMagicMob;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The Necromancer, the Mara and the Gast on screen (hostile.NightMagic; the Runic Draugr is a body of DraugrClient's). Boxes
 * and skins: scripts/gen_night_magic.py. Their vanilla pose says what they do. None of them leaves a body: they sink together and fade.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class NightMagicClient {
    private static final float DEATH = 20;

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, path);
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(id(name), "main");
    }

    static class State extends ArmedEntityRenderState {
        float since, alpha = 1, anger;
        boolean hurt;
    }

    private static float ease(float t, float over) {
        return Mth.smoothstep(Mth.clamp(t / over, 0, 1));
    }

    /** Parts by name, whatever hangs on what. */
    abstract static class Model extends EntityModel<State> {
        final Function<String, ModelPart> part;
        final ModelPart body, head, jaw;
        final ModelPart[] arm = new ModelPart[2], fore = new ModelPart[2];

        Model(ModelPart root, boolean jawed) {
            super(root, RenderTypes::entityTranslucent);
            part = root.createPartLookup()::apply;
            body = part.apply("body");
            head = part.apply("head");
            jaw = jawed ? part.apply("jaw") : null;
            for (int i = 0; i < 2; i++) {
                arm[i] = part.apply(side(i) + "_arm");
                fore[i] = part.apply(side(i) + "_forearm");
            }
        }

        static String side(int i) {
            return i == 0 ? "right" : "left";
        }

        ModelPart[] row(String name, int n) {
            ModelPart[] all = new ModelPart[n];
            for (int i = 0; i < n; i++) all[i] = part.apply(name + i);
            return all;
        }

        void look(State s) {
            head.yRot += Mth.clamp(s.yRot, -65, 65) * Mth.DEG_TO_RAD;
            head.xRot += s.xRot * Mth.DEG_TO_RAD;
        }

        static void scale(ModelPart p, float by) {
            p.visible = by > 0.02F;
            p.xScale = p.yScale = p.zScale = by;
        }
    }

    /** Glides; the staff stands upright in his hand whatever the arm does, the souls go round him. */
    static class NecromancerModel extends Model {
        private final ModelPart skirt1, skirt2, cape, mantle1, mantle2, staff, flame, palmflame, charm0, charm1;
        private final ModelPart[] souls, tails, sleeves = new ModelPart[2];

        NecromancerModel(ModelPart root) {
            super(root, true);
            skirt1 = part.apply("skirt1");
            skirt2 = part.apply("skirt2");
            cape = part.apply("cape");
            mantle1 = part.apply("mantle_back");
            mantle2 = part.apply("mantle_back2");
            staff = part.apply("staff");
            flame = part.apply("flame");
            palmflame = part.apply("palmflame");
            charm0 = part.apply("charm0");
            charm1 = part.apply("charm1");
            souls = row("soul", 3);
            tails = row("soultail", 3);
            for (int i = 0; i < 2; i++) sleeves[i] = part.apply(side(i) + "_sleeve");
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            float t = s.ageInTicks, v = Math.min(1, s.walkAnimationSpeed * 2), step = Mth.sin(s.walkAnimationPos * 0.6F) * v;
            float raise = s.pose == Pose.ROARING ? ease(s.since, 12) : 0, cast = s.pose == Pose.SHOOTING ? 1 : 0;
            float drawn = cast * ease(s.since, 10) * (1 - ease(s.since - Necromancer.CAST_TICKS + 4, 4)), thrust = cast * ease(s.since - Necromancer.CAST_TICKS + 4, 3) * (1 - ease(s.since - Necromancer.CAST_TICKS - 2, 5));
            float shake = raise * 0.03F * Mth.sin(t * 1.9F);
            look(s);
            head.xRot += 0.08F - 0.45F * raise + shake;
            head.zRot = 0.05F * Mth.sin(t * 0.05F) + shake;
            jaw.xRot += 0.08F + 0.05F * Mth.sin(t * 0.09F) + 0.5F * raise + 0.35F * thrust;
            body.xRot = 0.05F + 0.13F * v - 0.12F * raise + 0.12F * thrust;
            body.yRot = -0.25F * drawn + 0.3F * thrust;
            skirt1.xRot = -body.xRot * 0.7F + 0.04F * Mth.sin(t * 0.06F);
            skirt1.zRot = 0.07F * step;
            skirt2.xRot = 0.16F * v + 0.05F * Mth.sin(t * 0.06F - 0.8F);
            skirt2.zRot = 0.05F * step;
            cape.xRot += 0.4F * v + 0.05F * Mth.sin(t * 0.07F) + 0.35F * raise + 0.05F * raise * Mth.sin(t * 0.7F);
            cape.zRot = 0.04F * step;
            mantle1.xRot += 0.15F * v + 0.3F * raise + 0.03F * Mth.sin(t * 0.08F + 1);
            mantle2.xRot += 0.1F * v + 0.35F * raise;
            charm0.zRot = 0.12F * step;
            charm1.zRot = -0.15F * step;

            arm[0].xRot = Mth.lerp(raise, -0.75F - 0.08F * step, -2.5F) + 0.02F * Mth.sin(t * 0.06F);
            arm[0].zRot = Mth.lerp(raise, 0.12F, -0.4F) + shake; // out from the face: an arm overhead rolls the other way
            fore[0].xRot = Mth.lerp(raise, -0.5F, -0.35F);
            staff.xRot = -Mth.HALF_PI - arm[0].xRot - fore[0].xRot - body.xRot * 0.5F + 0.08F * step - 0.15F * raise; // upright
            arm[1].xRot = -0.35F + 0.12F * step - 0.15F * drawn - 1.15F * thrust;
            arm[1].xRot = Mth.lerp(raise, arm[1].xRot, -2.6F);
            arm[1].yRot = 0.2F * thrust;
            arm[1].zRot = Mth.lerp(raise, -0.12F - 0.25F * drawn, 0.55F) - shake;
            fore[1].xRot = Mth.lerp(raise, -0.7F - 1.1F * drawn + 0.6F * thrust, -0.3F);
            for (int i = 0; i < 2; i++) sleeves[i].xRot = -(arm[i].xRot + fore[i].xRot) * 0.75F; // hanging straight down

            float flick = 1 + 0.1F * Mth.sin(t * 0.8F) + 0.07F * Mth.sin(t * 1.7F);
            flame.yRot = t * 0.09F;
            flame.yScale = flick * (1 + 0.8F * raise);
            flame.xScale = flame.zScale = 1 + 0.4F * raise;
            scale(palmflame, Math.max(raise, Math.max(drawn, thrust)) * flick);
            for (int i = 0; i < 3; i++) { // round and round, nose first
                float a = t * (0.055F + 0.1F * raise) + i * Mth.TWO_PI / 3, r = 11.5F - 2 * raise;
                souls[i].setPos(Mth.cos(a) * r, 3 - 7 * raise + 2.5F * Mth.sin(t * 0.08F + i * 2), Mth.sin(a) * r);
                souls[i].yRot = Mth.PI - a;
                souls[i].zRot = 0.2F * Mth.sin(t * 0.1F + i);
                tails[i].xRot += 0.2F * Mth.sin(t * 0.25F + i);
            }
            if (s.deathTime > 0) { // the robe falls in on itself, the souls are let go
                float f = ease(s.deathTime, DEATH);
                for (ModelPart p : new ModelPart[] {body, head, arm[0], arm[1]}) p.y += 15 * f;
                head.xRot += 0.7F * f;
                arm[0].zRot += 0.8F * f;
                arm[1].zRot -= 0.8F * f;
                skirt1.yScale = skirt2.yScale = 1 - 0.75F * f;
                cape.yScale = 1 - 0.6F * f;
                for (ModelPart p : souls) p.y -= 26 * f * f;
            }
        }
    }

    /** Hangs in the air on her own smoke; everything below the ribs trails after. */
    static class MaraModel extends Model {
        private final ModelPart waist, low1, low2, hairBack, hairBack2;
        private final ModelPart[] wisps, plumes, hair = new ModelPart[2], hairFront = new ModelPart[2];
        private final ModelPart[][] claws = new ModelPart[2][];

        MaraModel(ModelPart root) {
            super(root, false);
            waist = part.apply("waist");
            low1 = part.apply("low1");
            low2 = part.apply("low2");
            hairBack = part.apply("hair_back");
            hairBack2 = part.apply("hair_back2");
            wisps = row("wisp", 6);
            plumes = row("plume", 4);
            for (int i = 0; i < 2; i++) {
                hair[i] = part.apply("hair_" + side(i));
                hairFront[i] = part.apply("hair_front_" + side(i));
                claws[i] = row(side(i) + "_claw", 4);
            }
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            float t = s.ageInTicks, v = Math.min(1, s.walkAnimationSpeed * 2.2F), g = s.anger;
            body.y += -1.5F + 1.1F * Mth.sin(t * 0.07F);
            body.xRot += 0.12F * g + 0.18F * v;
            body.zRot = 0.05F * Mth.sin(t * 0.043F);
            look(s);
            head.xRot -= 0.12F * g + 0.18F * v;
            float tic = (t * 0.6F) % 83; // the head snaps over to the other side, and creeps back
            head.zRot += 0.14F * Mth.sin(t * 0.031F) - (tic < 14 ? 0.6F * Mth.sin(Math.min(1, tic / 2) * Mth.HALF_PI) * (1 - tic / 14) : 0);
            waist.xRot += 0.25F * v + 0.05F * Mth.sin(t * 0.07F - 0.6F);
            waist.zRot = 0.06F * Mth.sin(t * 0.05F - 0.6F);
            low1.xRot += 0.3F * v + 0.07F * Mth.sin(t * 0.07F - 1.2F);
            low1.zRot = 0.09F * Mth.sin(t * 0.05F - 1.2F);
            low2.xRot += 0.3F * v + 0.1F * Mth.sin(t * 0.07F - 1.8F);
            low2.zRot = 0.13F * Mth.sin(t * 0.05F - 1.8F);
            for (int i = 0; i < 6; i++) {
                wisps[i].xRot += 0.14F + 0.12F * Mth.sin(t * 0.09F - i * 1.1F);
                wisps[i].zRot += 0.1F * Mth.sin(t * 0.07F - i * 1.7F);
                wisps[i].yScale = 1 + 0.15F * Mth.sin(t * 0.06F + i);
            }
            for (int i = 0; i < 4; i++) { // smoke going up, never still
                float up = 1 + 0.25F * Mth.sin(t * 0.11F + i * 1.9F);
                plumes[i].yScale = up;
                plumes[i].xRot += 0.12F * Mth.sin(t * 0.08F + i * 2.3F) - 0.3F * v;
                plumes[i].zRot += 0.14F * Mth.sin(t * 0.065F + i * 1.3F);
            }
            hairBack.xRot = Math.max(0.05F, 0.1F - head.xRot * 0.6F) + 0.35F * v;
            hairBack2.xRot = 0.06F * Mth.sin(t * 0.08F) + 0.25F * v;
            float p = s.swingAnimation, blow = p > 0 ? Mth.sin(Mth.sqrt(p) * Mth.PI) : 0;
            for (int i = 0; i < 2; i++) {
                float m = i == 0 ? 1 : -1, sway = Mth.sin(t * 0.06F + i * 2);
                hair[i].xRot = -head.xRot * 0.8F + 0.3F * v;
                hair[i].zRot += 0.04F * sway - head.zRot * 0.6F;
                hairFront[i].xRot += -head.xRot * 0.5F - 0.05F - 0.03F * sway;
                hairFront[i].zRot += -head.zRot * 0.6F;
                arm[i].xRot = Mth.lerp(g, -0.45F + 0.08F * sway, -1.55F + 0.12F * sway) - body.xRot * 0.4F;
                arm[i].zRot = m * Mth.lerp(g, 0.14F + 0.04F * sway, 0.28F);
                arm[i].yRot = m * -0.1F * g;
                fore[i].xRot = Mth.lerp(g, -0.55F, -0.45F) + 0.06F * Mth.sin(t * 0.06F + i * 2 - 0.7F);
                if (p > 0) { // both hands, from above and in
                    arm[i].xRot += -0.9F * blow + 0.9F * p;
                    arm[i].yRot += m * -0.55F * blow;
                    fore[i].xRot += 0.35F * blow;
                }
                for (int c = 0; c < 4; c++) claws[i][c].xRot += 0.1F * Mth.sin(t * 0.17F + c * 0.8F + i) * (0.4F + g);
            }
            if (s.deathTime > 0) { // drawn down into the floor like smoke going the wrong way
                float f = ease(s.deathTime, DEATH);
                body.y += 10 * f;
                body.xScale = body.zScale = 1 + 0.5F * f;
                body.yScale = 1 - 0.6F * f;
                head.xRot -= 0.8F * f;
            }
        }
    }

    /** Flies lying forward, shroud and tail after; gathers itself up and flings its arms wide to scream. */
    static class GastModel extends Model {
        private final ModelPart veil, hoodtail, maw;
        private final ModelPart[] tails, strips, drape = new ModelPart[2], chain = new ModelPart[2];
        private final ModelPart[][] fingers = new ModelPart[2][];

        GastModel(ModelPart root) {
            super(root, true);
            veil = part.apply("veil");
            hoodtail = part.apply("hoodtail");
            maw = part.apply("maw");
            tails = row("tail", 3);
            strips = row("strip", 6);
            for (int i = 0; i < 2; i++) {
                drape[i] = part.apply(side(i) + "_drape");
                chain[i] = part.apply(side(i) + "_chain");
                fingers[i] = row(side(i) + "_finger", 3);
            }
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            float t = s.ageInTicks, v = Math.min(1, s.walkAnimationSpeed * 1.6F), g = s.anger;
            float wind = 0, scream = 0;
            if (s.pose == Pose.ROARING) {
                wind = ease(s.since, 14) * (1 - ease(s.since - Gast.SCREAM_WIND + 3, 3));
                scream = ease(s.since - Gast.SCREAM_WIND + 3, 4) * (1 - ease(s.since - Gast.SCREAM_TICKS + 8, 8));
            }
            float fly = v * (1 - wind) * (1 - scream), shiver = scream * 0.05F * Mth.sin(t * 2.3F);
            body.y += 1.3F * Mth.sin(t * 0.08F) - 2 * scream;
            body.xRot += 0.55F * fly + 0.35F * wind - 0.45F * scream;
            body.zRot = 0.06F * Mth.sin(t * 0.05F) + shiver;
            look(s);
            head.xRot += -0.45F * fly + 0.5F * wind - 0.35F * scream;
            head.zRot = 0.1F * Mth.sin(t * 0.037F) + shiver;
            jaw.xRot += 0.06F * Mth.sin(t * 0.1F) + 0.15F * g - 0.25F * wind + 0.75F * scream;
            jaw.y += 1.5F * scream;
            maw.yScale = 1 + 0.1F * g + 0.5F * scream;
            for (int i = 0; i < 3; i++) {
                tails[i].xRot += 0.1F * fly + 0.12F * Mth.sin(t * 0.1F - i * 0.9F) - 0.1F * wind;
                tails[i].zRot = 0.1F * Mth.sin(t * 0.07F - i * 0.9F);
            }
            for (int i = 0; i < 6; i++) {
                strips[i].xRot += 0.1F * Mth.sin(t * 0.11F - i * 1.3F) + 0.3F * scream * Mth.sin(t * 0.9F + i);
                strips[i].zRot = 0.08F * Mth.sin(t * 0.08F + i);
            }
            veil.xRot += 0.45F * fly + 0.07F * Mth.sin(t * 0.09F) + 0.7F * scream + 0.1F * scream * Mth.sin(t * 0.9F);
            hoodtail.xRot += 0.35F * fly + 0.08F * Mth.sin(t * 0.1F + 1) + 0.5F * scream;
            float p = s.swingAnimation, blow = p > 0 ? Mth.sin(Mth.sqrt(p) * Mth.PI) : 0;
            for (int i = 0; i < 2; i++) {
                float m = i == 0 ? 1 : -1, sway = Mth.sin(t * 0.09F + i * 1.9F);
                float ax = Mth.lerp(g, -0.75F, -1.2F) - 0.35F * fly + 0.1F * sway - 0.9F * blow;
                arm[i].xRot = Mth.lerp(scream, Mth.lerp(wind, ax, -0.9F), -0.9F); // clutching its own head, then flung wide
                arm[i].yRot = m * (-0.12F * wind - 0.3F * blow);
                arm[i].zRot = m * (0.12F + 0.05F * sway + 1.15F * scream) + shiver;
                fore[i].xRot = Mth.lerp(scream, Mth.lerp(wind, -0.3F + 0.1F * sway, -2.0F), -0.15F);
                drape[i].xRot = -arm[i].xRot * 0.75F - body.xRot * 0.5F + 0.1F * sway;
                chain[i].xRot = -(arm[i].xRot + fore[i].xRot + body.xRot) + 0.25F * Mth.sin(t * 0.13F + i); // hangs down
                for (int f = 0; f < 3; f++) fingers[i][f].xRot += 0.35F * scream * (f - 1) + 0.08F * Mth.sin(t * 0.15F + f);
            }
            if (s.deathTime > 0) { // lets go, upward
                float f = ease(s.deathTime, DEATH);
                body.y -= 12 * f;
                body.xRot -= 0.4F * f;
                jaw.xRot += 0.6F * f;
                tails[0].yScale = 1 + 0.5F * f;
            }
        }
    }

    static class Renderer<T extends NightMagicMob> extends MobRenderer<T, State, Model> {
        private final Identifier skin;
        private final int light;

        /** {@code light}: it is never darker than this. */
        Renderer(EntityRendererProvider.Context context, String name, Function<ModelPart, Model> model, float shadow, int light) {
            super(context, model.apply(context.bakeLayer(layer(name))), shadow);
            skin = id("textures/entity/hostile/" + name + ".png");
            this.light = light;
            addLayer(new Glow(this, RenderTypes.eyes(id("textures/entity/hostile/" + name + "_glow.png"))));
        }

        @Override
        public State createRenderState() {
            return new State();
        }

        @Override
        public Identifier getTextureLocation(State state) {
            return skin;
        }

        @Override
        public void extractRenderState(T mob, State s, float partialTicks) {
            super.extractRenderState(mob, s, partialTicks);
            ArmedEntityRenderState.extractArmedEntityRenderState(mob, s, itemModelResolver, partialTicks);
            s.since = mob.since(partialTicks);
            s.anger = mob.anger(partialTicks);
            s.alpha = Math.min(1, (mob.tickCount + partialTicks) / 12) * (1 - ease(s.deathTime - 6, DEATH - 6));
        }

        @Override
        protected int getModelTint(State s) {
            return ARGB.white(s.alpha);
        }

        @Override
        protected float getFlipDegrees() {
            return 0; // they do not fall over
        }

        @Override
        protected int getBlockLightLevel(T mob, BlockPos pos) {
            return Math.max(light, super.getBlockLightLevel(mob, pos));
        }
    }

    /** Its light, fading with it. */
    private static class Glow extends RenderLayer<State, Model> {
        private final RenderType type;

        Glow(RenderLayerParent<State, Model> parent, RenderType type) {
            super(parent);
            this.type = type;
        }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector collector, int light, State s, float yRot, float xRot) {
            if (s.isInvisible) return;
            collector.order(1).submitModel(getParentModel(), s, pose, type, light, OverlayTexture.NO_OVERLAY, ARGB.colorFromFloat(1, s.alpha, s.alpha, s.alpha), null, s.outlineColor);
        }
    }

    @SubscribeEvent
    static void layers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        register(event, "necromancer", NightMagicGeometry::necromancer);
        register(event, "mara", NightMagicGeometry::mara);
        register(event, "gast", NightMagicGeometry::gast);
    }

    private static void register(EntityRenderersEvent.RegisterLayerDefinitions event, String name, Supplier<LayerDefinition> boxes) {
        event.registerLayerDefinition(layer(name), boxes);
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(NightMagic.NECROMANCER.get(), c -> new Renderer<>(c, "necromancer", NecromancerModel::new, 0.5F, 0));
        event.registerEntityRenderer(NightMagic.MARA.get(), c -> new Renderer<>(c, "mara", MaraModel::new, 0.35F, 0));
        event.registerEntityRenderer(NightMagic.GAST.get(), c -> new Renderer<>(c, "gast", GastModel::new, 0, 8));
    }

    private NightMagicClient() {}
}
