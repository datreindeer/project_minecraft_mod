package com.mechanical.client;

import org.jspecify.annotations.Nullable;

import com.mechanical.ArrowParts;
import com.mechanical.Mechanical;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.object.projectile.ArrowModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.TippableArrowRenderer;
import net.minecraft.client.renderer.entity.state.ArrowRenderState;
import net.minecraft.client.renderer.entity.state.TippableArrowRenderState;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperty;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterSelectItemModelPropertyEvent;

/**
 * Every arrow drawn from its parts (textures and bow models: scripts/gen_arrow_parts.py): in flight and stuck, one layer
 * each for tip, shaft and vanes on vanilla's arrow model; on a drawn bow or a loaded crossbow through the item model
 * property {@code mechanical:arrow_part}.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class ArrowClient {
    private static final String[] LAYERS = {"tip_", "shaft_", "vane_"};

    /** Tip, shaft and vanes share the arrow's quads but no pixels, so three cutout passes make one arrow. */
    public static void submitParts(ArrowModel model, ArrowRenderState state, String[] look, PoseStack pose, SubmitNodeCollector collector, int light, int outline) {
        for (int i = 0; i < LAYERS.length; i++) {
            collector.submitModel(model, state, pose, Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/arrow/" + LAYERS[i] + look[i] + ".png"),
                    light, OverlayTexture.NO_OVERLAY, outline);
        }
    }

    private static final class State extends TippableArrowRenderState {
        String @Nullable [] look;
    }

    private static final class Renderer extends TippableArrowRenderer {
        private final ArrowModel model;

        Renderer(EntityRendererProvider.Context context) {
            super(context);
            model = new ArrowModel(context.bakeLayer(ModelLayers.ARROW));
        }

        @Override
        public TippableArrowRenderState createRenderState() {
            return new State();
        }

        @Override
        public void extractRenderState(Arrow arrow, TippableArrowRenderState state, float partialTick) {
            super.extractRenderState(arrow, state, partialTick);
            ItemStack shot = arrow.getExistingDataOrNull(ArrowParts.SHOT.get());
            ((State) state).look = shot == null || shot.isEmpty() ? null : ArrowParts.look(shot);
        }

        @Override
        public void submit(TippableArrowRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            String[] look = ((State) state).look;
            if (look == null) {
                super.submit(state, pose, collector, camera);
                return;
            }
            pose.pushPose(); // vanilla's ArrowRenderer.submit
            pose.rotateDegrees(Axis.YP, state.yRot - 90.0F);
            pose.rotateDegrees(Axis.ZP, state.xRot);
            submitParts(model, state, look, pose, collector, state.lightCoords, state.outlineColor);
            pose.popPose();
        }
    }

    /** The tip, shaft or vanes of the arrow on this bow's string or in this crossbow; "none" (the sprite's own) without one. */
    public record Property(int part) implements SelectItemModelProperty<String> {
        public static final SelectItemModelProperty.Type<Property, String> TYPE = SelectItemModelProperty.Type.create(
                RecordCodecBuilder.<Property>mapCodec(i -> i.group(Codec.INT.fieldOf("part").forGetter(Property::part)).apply(i, Property::new)), Codec.STRING);

        @Override
        public String get(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner, int seed, ItemDisplayContext context) {
            ItemStack ammo = ItemStack.EMPTY;
            if (stack.getItem() instanceof CrossbowItem) {
                ammo = stack.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY).itemCopies().findFirst().orElse(ItemStack.EMPTY);
            } else if (owner != null) {
                ItemStack nocked = owner.getExistingDataOrNull(ArrowParts.NOCKED.get());
                if (nocked != null) ammo = nocked;
            }
            String[] look = ammo.isEmpty() ? null : ArrowParts.look(ammo);
            return look == null ? "none" : look[part];
        }

        @Override
        public Codec<String> valueCodec() {
            return Codec.STRING;
        }

        @Override
        public SelectItemModelProperty.Type<Property, String> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EntityTypes.ARROW, Renderer::new);
    }

    @SubscribeEvent
    static void registerProperties(RegisterSelectItemModelPropertyEvent event) {
        event.register(Identifier.fromNamespaceAndPath(Mechanical.MODID, "arrow_part"), Property.TYPE);
    }

    private ArrowClient() {}
}
