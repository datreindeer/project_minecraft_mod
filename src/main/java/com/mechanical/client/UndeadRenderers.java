package com.mechanical.client;

import com.mechanical.Mechanical;
import com.mechanical.Undead;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.SkeletonRenderer;
import net.minecraft.client.renderer.entity.state.SkeletonRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Replaces the vanilla skeleton renderer with one that picks the skin from {@link Undead}'s look (the zombie: hostile/DraugrClient). */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class UndeadRenderers {
    private static final Identifier[] SKELETON_SKINS = skins("skeleton", Undead.SkeletonLook.values());

    private static Identifier[] skins(String kind, Enum<?>[] looks) {
        Identifier[] out = new Identifier[looks.length];
        for (Enum<?> look : looks) out[look.ordinal()] = Identifier.fromNamespaceAndPath(Mechanical.MODID,
                "textures/entity/undead/" + kind + "_" + look.name().toLowerCase(java.util.Locale.ROOT) + ".png");
        return out;
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EntityTypes.SKELETON, Skeletons::new);
    }

    static final class SkeletonState extends SkeletonRenderState {
        Undead.SkeletonLook look = Undead.SkeletonLook.BONE;
    }

    static final class Skeletons extends SkeletonRenderer {
        Skeletons(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public SkeletonRenderState createRenderState() {
            return new SkeletonState();
        }

        @Override
        public void extractRenderState(Skeleton skeleton, SkeletonRenderState state, float partialTicks) {
            super.extractRenderState(skeleton, state, partialTicks);
            ((SkeletonState) state).look = Undead.skeletonLook(skeleton);
        }

        @Override
        public Identifier getTextureLocation(SkeletonRenderState state) {
            Undead.SkeletonLook look = ((SkeletonState) state).look;
            return look == Undead.SkeletonLook.BONE ? super.getTextureLocation(state) : SKELETON_SKINS[look.ordinal()];
        }
    }

    private UndeadRenderers() {}
}
