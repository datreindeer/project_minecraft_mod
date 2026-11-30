package com.mechanical.client.village;

import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.village.TownFolk;
import com.mechanical.village.Heraldry;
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
    private static final Identifier TABARD = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/town/guard_tabard.png");
    private static final Identifier TRIM = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/town/guard_trim.png");
    private static final Identifier[] CHARGES = java.util.Arrays.stream(Heraldry.CHARGES)
            .map(c -> Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/town/guard_charge_" + c + ".png")).toArray(Identifier[]::new);

    public TownGuardRenderer(EntityRendererProvider.Context context) {
        super(context);
        addLayer(new Overlays<>(this, List.of(PLAINS, GEAR)));
        // the tabard in the town's arms: the field, then its edge and charge in the metal
        addLayer(new ArmsLayer<>(this, arms -> TABARD, Heraldry::fieldRgb, 3));
        addLayer(new ArmsLayer<>(this, arms -> TRIM, Heraldry::metalRgb, 4));
        addLayer(new ArmsLayer<>(this, arms -> CHARGES[arms.charge()], Heraldry::metalRgb, 5));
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
    public void extractRenderState(TownGuard guard, VillagerArmsRenderState state, float partialTicks) {
        super.extractRenderState(guard, state, partialTicks);
        state.arms = guard.arms();
    }

    @Override
    protected HumanoidModel.ArmPose armPose(TownGuard guard, VillagerArmsRenderState state, HumanoidArm arm) {
        if (guard.getMainArm() == arm) {
            var held = guard.getMainHandItem();
            if (held.getItem() instanceof BowItem && guard.isAggressive()) return HumanoidModel.ArmPose.BOW_AND_ARROW;
            if (held.getItem() instanceof net.minecraft.world.item.CrossbowItem) // wound while he winds it, levelled while he aims
                return guard.isUsingItem() ? HumanoidModel.ArmPose.CROSSBOW_CHARGE : guard.isAggressive() ? HumanoidModel.ArmPose.CROSSBOW_HOLD
                        : HumanoidModel.ArmPose.ITEM;
            if (held.is(net.minecraft.tags.ItemTags.SPEARS)) return HumanoidModel.ArmPose.SPEAR; // a sentry's spear, upright
        }
        return super.armPose(guard, state, arm);
    }

    @EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(TownFolk.GUARD.get(), TownGuardRenderer::new);
        }
    }
}
