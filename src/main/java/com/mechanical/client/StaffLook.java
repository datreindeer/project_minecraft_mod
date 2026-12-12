package com.mechanical.client;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.magic.StaffStats;
import com.mechanical.magic.Staffs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.select.SelectItemModelProperty;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterSelectItemModelPropertyEvent;

/** The item model property {@code mechanical:staff_part}: one part of a staff's look (Staffs.look, Runes.look; models: scripts/gen_staff_look.py). */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class StaffLook {
    public record Property(String part) implements SelectItemModelProperty<String> {
        public static final SelectItemModelProperty.Type<Property, String> TYPE = SelectItemModelProperty.Type.create(
                RecordCodecBuilder.<Property>mapCodec(i -> i.group(Codec.STRING.fieldOf("part").forGetter(Property::part)).apply(i, Property::new)), Codec.STRING);

        @Override
        public String get(ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity owner, int seed, ItemDisplayContext context) {
            if (part.equals("rune")) return com.mechanical.magic.Runes.look(stack);
            StaffStats.Parts parts = stack.get(Staffs.STAFF_PARTS.get());
            return parts == null ? "none" : Staffs.look(parts, part);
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
    static void registerProperties(RegisterSelectItemModelPropertyEvent event) {
        event.register(Identifier.fromNamespaceAndPath(Mechanical.MODID, "staff_part"), Property.TYPE);
    }

    private StaffLook() {}
}
