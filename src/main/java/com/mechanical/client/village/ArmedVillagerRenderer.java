package com.mechanical.client.village;

import java.util.HashMap;
import java.util.Map;

import com.mechanical.Mechanical;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.VillagerProfessionLayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Replaces the vanilla villager renderer: the same biome, profession and level overlays and head shake, drawn on
 * {@link VillagerArmsModel} so the villager holds what it holds (the trade item, food it passes on) in its hand, and
 * otherwise the tool of its trade from {@link #TOOLS}.
 */
public class ArmedVillagerRenderer extends VillagerArmsRenderer<Villager, VillagerArmsRenderState> {
    /** Profession id -> item id held in an empty main hand. One line per profession; missing items are skipped. */
    private static final Map<String, String> TOOLS = Map.ofEntries(
            Map.entry("minecraft:farmer", "minecraft:iron_hoe"),
            Map.entry("minecraft:fisherman", "minecraft:fishing_rod"),
            Map.entry("minecraft:butcher", "minecraft:iron_axe"),
            Map.entry("minecraft:armorer", "mechanical:iron_smithing_hammer"),
            Map.entry("minecraft:toolsmith", "minecraft:iron_pickaxe"),
            Map.entry("minecraft:weaponsmith", "minecraft:iron_sword"),
            Map.entry("minecraft:fletcher", "minecraft:bow"),
            Map.entry("minecraft:shepherd", "minecraft:shears"),
            Map.entry("minecraft:librarian", "minecraft:book"),
            Map.entry("minecraft:cartographer", "minecraft:map"),
            Map.entry("minecraft:cleric", "minecraft:potion"),
            Map.entry("minecraft:leatherworker", "minecraft:leather"),
            Map.entry("minecraft:mason", "mechanical:iron_chisel"),
            Map.entry("mechanical:baker", "minecraft:bread"),
            Map.entry("mechanical:innkeeper", "mechanical:ale"),
            Map.entry("mechanical:herbalist", "mechanical:rosemary_sprigs"),
            Map.entry("mechanical:beekeeper", "minecraft:honeycomb"),
            Map.entry("mechanical:moneychanger", "mechanical:gold_coin"),
            Map.entry("mechanical:goldsmith", "mechanical:gold_ring"),
            Map.entry("mechanical:minstrel", "mechanical:bone_flute"));
    private static final Map<String, ItemStack> STACKS = new HashMap<>();

    public ArmedVillagerRenderer(EntityRendererProvider.Context context) {
        super(context);
        addLayer(new VillagerProfessionLayer<>(this, context.getResourceManager(), "villager",
                new VillagerArmsModel<>(context.bakeLayer(VillagerArmsModel.ADULT_NO_HAT)), new VillagerArmsModel<>(context.bakeLayer(VillagerArmsModel.BABY_NO_HAT))));
    }

    @Override
    public Identifier getTextureLocation(VillagerArmsRenderState state) {
        return state.isBaby ? VILLAGER_BABY : VILLAGER_BASE;
    }

    @Override
    public VillagerArmsRenderState createRenderState() {
        return new VillagerArmsRenderState();
    }

    @Override
    public void extractRenderState(Villager entity, VillagerArmsRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.isUnhappy = entity.getUnhappyCounter() > 0;
        state.villagerData = entity.getVillagerData();
    }

    @Override
    protected ItemStack tool(Villager entity) {
        String profession = entity.getVillagerData().profession().unwrapKey().map(k -> k.identifier().toString()).orElse("");
        // shared, never-modified stacks; an item id that is not registered gives EMPTY
        return STACKS.computeIfAbsent(profession, p -> {
            String item = TOOLS.get(p);
            return item == null ? ItemStack.EMPTY
                    : BuiltInRegistries.ITEM.getOptional(Identifier.parse(item)).map(ItemStack::new).orElse(ItemStack.EMPTY);
        });
    }

    @EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(EntityTypes.VILLAGER, ArmedVillagerRenderer::new);
        }

        @SubscribeEvent
        static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(VillagerArmsModel.ADULT, VillagerArmsModel::adult);
            event.registerLayerDefinition(VillagerArmsModel.ADULT_NO_HAT, VillagerArmsModel::adultNoHat);
            event.registerLayerDefinition(VillagerArmsModel.BABY, VillagerArmsModel::baby);
            event.registerLayerDefinition(VillagerArmsModel.BABY_NO_HAT, VillagerArmsModel::babyNoHat);
        }
    }
}
