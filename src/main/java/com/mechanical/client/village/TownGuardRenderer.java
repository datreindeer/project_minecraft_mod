package com.mechanical.client.village;

import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.village.TownFolk;
import com.mechanical.village.TownGuard;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.BowItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The town guard: a plains villager on {@link VillagerArmsModel} with his gear as an overlay painted to the villager layout
 * (scripts/gen_town_guard.py): iron kettle helmet in the hat layer and its brim on the hat rim, red tabard on the robe,
 * mail sleeves, boots. Draws his bow when he fights with one.
 */
public class TownGuardRenderer extends VillagerArmsRenderer<TownGuard, VillagerArmsRenderState> {
    private static final Identifier PLAINS = Identifier.withDefaultNamespace("textures/entity/villager/type/plains.png");
    private static final Identifier GEAR = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/town/guard.png");

    public TownGuardRenderer(EntityRendererProvider.Context context) {
        super(context);
        addLayer(new Overlays<>(this, List.of(PLAINS, GEAR)));
    }

    @Override
    public Identifier getTextureLocation(VillagerArmsRenderState state) {
        return VILLAGER_BASE;
    }

    @Override
    public VillagerArmsRenderState createRenderState() {
        return new VillagerArmsRenderState();
    }

    @Override
    protected HumanoidModel.ArmPose armPose(TownGuard guard, VillagerArmsRenderState state, HumanoidArm arm) {
        return guard.getMainArm() == arm && guard.isAggressive() && guard.getMainHandItem().getItem() instanceof BowItem
                ? HumanoidModel.ArmPose.BOW_AND_ARROW : super.armPose(guard, state, arm);
    }

    @EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(TownFolk.GUARD.get(), TownGuardRenderer::new);
        }
    }
}
