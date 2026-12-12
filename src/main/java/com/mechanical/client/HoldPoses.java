package com.mechanical.client;

import org.jspecify.annotations.Nullable;

import com.mechanical.BronzeTools;
import com.mechanical.client.FirstPersonHolds.Fp;
import com.mechanical.Mechanical;
import com.mechanical.equipment.PackMenu;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import org.joml.Quaternionf;
import org.joml.Vector3f;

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
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.InteractionHand;
import java.util.function.Predicate;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.renderstate.AvatarRenderStateModifier;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;

/**
 * Third-person arm poses for held items (ArmPose enum extensions in META-INF/enumextensions.json). They come from
 * IClientItemExtensions#getArmPose, so players get them from vanilla and tribespeople from TribespersonRenderer.armPose().
 * Everything is drawn from what already syncs (walk animation, held items) plus PackMenu.RUMMAGING for an open bag.
 * <ul>
 * <li>Staffs: upright, planted in step.</li>
 * <li>Bark Basket: in the crook of the arm against the hip, swaying with the steps.</li>
 * <li>Bronze Tongs: held out forward. With something hot in the other hand ({@link BronzeTools#hot}) the tongs grip it:
 * {@link GripLayer} draws it at the jaws and the other hand is empty (third person only).</li>
 * <li>Rummaging in an open satchel, pouch or basket: head down, hands in the bag (WornSatchelModel / WornPouchModel
 * pull the worn bag forward).</li>
 * <li>Carrying: the water jug hangs at the side; buckets and crucibles in both hands underneath, firewood / rough logs on
 * both forearms close to the chest, the kettle likewise but lower; hammers and axes with the head resting behind the
 * shoulder while walking (all of these drawn by {@link GripLayer} from {@link Load}, not from the hand, so they sit
 * between the arms whichever hand holds them); a spear low in both hands while sneaking, the rod held out, the paddle
 * stroking when seated, the pan swirled while panning (display transforms: scripts/gen_hold_displays.py).</li>
 * <li>Strokes for click-used items (fire drill, broom, flail, paint and brush, chisel, bone flute), driven by the arm swing
 * the click makes (sent to everyone), which {@link #extract} takes off vanilla's swing. The fire drill spins on game time
 * for as long as the swings keep coming (held right-click repeats them), so the drilling is continuous.</li>
 * </ul>
 * First person: {@link FirstPersonHolds} (the {@code Fp} column of {@link #extensionsFor}).
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class HoldPoses {
    public static final EnumProxy<HumanoidModel.ArmPose> STAFF_POSE = pose(false, false, HoldPoses::poseStaff);
    /** A magic staff: carried like {@link #STAFF_POSE}, raised and pointed ahead while channelling, thrust forward and back by a cast's swing. */
    public static final EnumProxy<HumanoidModel.ArmPose> CAST_POSE = pose(false, false, HoldPoses::poseCast);
    public static final EnumProxy<HumanoidModel.ArmPose> BASKET_POSE = pose(false, false, HoldPoses::poseBasket);
    public static final EnumProxy<HumanoidModel.ArmPose> LANTERN_POSE = pose(false, false, HoldPoses::poseLantern);
    public static final EnumProxy<HumanoidModel.ArmPose> TONGS_POSE = pose(false, false, HoldPoses::poseTongs);
    /** Both arms: set on the arm holding the bag (or the main arm for a worn one) by the render-state modifier. */
    public static final EnumProxy<HumanoidModel.ArmPose> RUMMAGE_POSE = pose(true, true, HoldPoses::poseRummage);
    public static final EnumProxy<HumanoidModel.ArmPose> BUCKET_POSE = pose(false, false, HoldPoses::poseBucket);
    public static final EnumProxy<HumanoidModel.ArmPose> CARRY_POSE = pose(true, true, (m, s, a) -> poseCarry(m, s, a, false));
    public static final EnumProxy<HumanoidModel.ArmPose> HEAVY_POSE = pose(true, true, (m, s, a) -> poseCarry(m, s, a, true));
    /** Both hands under a bucket or crucible in front of the belly. */
    public static final EnumProxy<HumanoidModel.ArmPose> UNDER_POSE = pose(true, true, HoldPoses::poseUnder);
    public static final EnumProxy<HumanoidModel.ArmPose> PADDLE_POSE = pose(true, true, HoldPoses::posePaddle);
    public static final EnumProxy<HumanoidModel.ArmPose> SHOULDER_POSE = pose(false, false, HoldPoses::poseShoulder);
    public static final EnumProxy<HumanoidModel.ArmPose> SPEAR_LOW_POSE = pose(true, true, HoldPoses::poseSpearLow);
    public static final EnumProxy<HumanoidModel.ArmPose> ROD_POSE = pose(false, false, HoldPoses::poseRod);
    public static final EnumProxy<HumanoidModel.ArmPose> PAN_POSE = pose(true, true, HoldPoses::posePan);
    // strokes: one per swing of the arm (the click that uses the item swings it, and swings are sent to everyone)
    public static final EnumProxy<HumanoidModel.ArmPose> FIRE_DRILL_POSE = pose(true, true, HoldPoses::poseFireDrill);
    public static final EnumProxy<HumanoidModel.ArmPose> STRIKE_POSE = pose(true, true, HoldPoses::poseStrike);
    public static final EnumProxy<HumanoidModel.ArmPose> BROOM_POSE = pose(true, true, HoldPoses::poseBroom);
    public static final EnumProxy<HumanoidModel.ArmPose> FLAIL_POSE = pose(true, true, HoldPoses::poseFlail);
    public static final EnumProxy<HumanoidModel.ArmPose> PAINT_POSE = pose(false, false, HoldPoses::posePaint);
    public static final EnumProxy<HumanoidModel.ArmPose> CHISEL_POSE = pose(true, true, HoldPoses::poseChisel);
    public static final EnumProxy<HumanoidModel.ArmPose> FLUTE_POSE = pose(true, true, HoldPoses::poseFlute);

    /** The hot item held in the tongs, resolved for drawing at the jaws, and the tongs' arm. */
    private record Grip(ItemStackRenderState item, HumanoidArm arm) {}
    private static final ContextKey<Grip> GRIP = new ContextKey<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "tongs_grip"));
    private static final ContextKey<Byte> RUMMAGE = new ContextKey<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "rummaging"));
    /** Where the worn bag is that the hands go to (model x): the satchel hangs on the left, the pouch on the right. */
    private static final ContextKey<Boolean> PACK_FRONT = new ContextKey<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "pack_front"));
    private static final ContextKey<Float> BAG_X = new ContextKey<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "bag_x"));
    /** Progress (0..1) of the swing that uses a stroke item, taken off vanilla's attack swing so only the stroke shows. */
    private static final ContextKey<Float> STROKE = new ContextKey<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "stroke"));
    /** How fast the boat the paddler sits in goes (blocks/tick). */
    private static final ContextKey<Float> BOAT_SPEED = new ContextKey<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "boat_speed"));
    /** What sits between the arms (or on the shoulder) instead of in the hand: drawn by {@link GripLayer}. */
    enum LoadKind { LOGS, HEAVY, UNDER, SHOULDER }
    private record Load(ItemStackRenderState item, LoadKind kind, HumanoidArm arm) {}
    private static final ContextKey<Load> LOAD = new ContextKey<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "load"));
    /** The flint in the free hand of someone holding a Flint and Steel: drawn by {@link GripLayer} like a held item. */
    private record Flint(ItemStackRenderState item, HumanoidArm arm) {}
    private static final ContextKey<Flint> FLINT = new ContextKey<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "flint_in_hand"));
    /** The Warden's Lantern held out: drawn by {@link GripLayer} hanging from the fist by its bail, not by the hand's item. */
    private record Lantern(ItemStackRenderState item, HumanoidArm arm) {}
    private static final ContextKey<Lantern> LANTERN = new ContextKey<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "held_lantern"));
    private static @Nullable ItemStack flintStack; // made on first use: item components are not bound when this class loads
    /** Game time of each holder's last fire-drill swing: the drilling goes on while they keep coming. */
    private static final java.util.Map<LivingEntity, Long> DRILLING = new java.util.WeakHashMap<>();
    /** How far past the shoulder pivot (model px along the arm) the tongs' jaws are, by bronze_tongs.json's display. */
    private static final float JAWS = 21.0F;

    private static EnumProxy<HumanoidModel.ArmPose> pose(boolean twoHanded, boolean affectsOffhand, IArmPoseTransformer transformer) {
        return new EnumProxy<>(HumanoidModel.ArmPose.class, twoHanded, affectsOffhand, transformer);
    }

    private static Held extensions(EnumProxy<HumanoidModel.ArmPose> pose, @Nullable Fp fp) {
        return new Held(pose, e -> true, fp);
    }

    private static Held extensions(EnumProxy<HumanoidModel.ArmPose> pose, Predicate<LivingEntity> when, @Nullable Fp fp) {
        return new Held(pose, when, fp);
    }

    /** The pose while {@code when} holds for the holder, otherwise vanilla's; in first person (local player) the {@code fp} hold. */
    record Held(EnumProxy<HumanoidModel.ArmPose> pose, Predicate<LivingEntity> when, @Nullable Fp fp) implements IClientItemExtensions {
        @Override
        public HumanoidModel.@Nullable ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
            return when.test(entity) ? pose.getValue() : null;
        }

        @Override
        public boolean applyForgeHandTransform(PoseStack poseStack, PlayerRenderState playerState, HumanoidArm arm, ItemStack stack,
                float partialTick, float equipProcess, float swingProcess) {
            Player player = Minecraft.getInstance().player;
            return fp != null && player != null && when.test(player)
                    && FirstPersonHolds.transform(fp, poseStack, player, arm, stack, partialTick, equipProcess, swingProcess);
        }
    }

    /**
     * The mapping table: the pose for an item (third person, everyone) and its first-person hold (local player,
     * {@link FirstPersonHolds}; null: vanilla's - the tongs' grip is drawn there by item), or null for vanilla's.
     */
    private static @Nullable Held extensionsFor(Item item) {
        if (item == Mechanical.WALKING_STAFF.get() || item == Mechanical.ELDERS_STAFF.get() || item == com.mechanical.people.OakFolk.VERDANT_STAFF.get() || item instanceof com.mechanical.rift.RiftItems.Staff
                ) return extensions(STAFF_POSE, Fp.STAFF);
        if (item instanceof com.mechanical.magic.Staffs.StaffItem) return extensions(CAST_POSE, Fp.CAST);
        if (item == Mechanical.BARK_BASKET.get()) return extensions(BASKET_POSE, Fp.BASKET);
        if (item == com.mechanical.people.WardensLantern.LIT.get() || item == com.mechanical.people.WardensLantern.SNUFFED.get())
            return extensions(LANTERN_POSE, Fp.LANTERN);
        if (item == BronzeTools.BRONZE_TONGS.get() || item == com.mechanical.Smithing.IRON_TONGS.get()) return extensions(TONGS_POSE, null); // tags aren't bound yet here
        if (item instanceof com.mechanical.WaterJugItem) return extensions(BUCKET_POSE, Fp.BUCKET);
        if (item instanceof com.mechanical.ClayBucketItem || item instanceof com.mechanical.BronzeBucketItem || item == BronzeTools.BRONZE_MILK_BUCKET.get()
                || item instanceof com.mechanical.CrucibleItem) return extensions(UNDER_POSE, Fp.UNDER);
        if (item instanceof com.mechanical.FirewoodItem || item instanceof com.mechanical.RoughLogItem) return extensions(CARRY_POSE, Fp.CARRY);
        if (item == com.mechanical.Bronze.BRONZE_KETTLE.get()) return extensions(HEAVY_POSE, Fp.HEAVY);
        if (item == com.mechanical.Watercraft.PADDLE.get()) return extensions(PADDLE_POSE, Entity::isPassenger, Fp.PADDLE);
        if (item == com.mechanical.Ironworking.BRONZE_SMITHING_HAMMER.get() || item == com.mechanical.Smithing.IRON_SMITHING_HAMMER.get()
                || item == com.mechanical.Smithing.STEEL_SMITHING_HAMMER.get() || item == com.mechanical.Smithing.IRON_QUARRY_HAMMER.get()
                || item == BronzeTools.BRONZE_QUARRY_HAMMER.get() || item == com.mechanical.Smithing.STEEL_QUARRY_HAMMER.get()
                || item == Mechanical.FLINT_AXE.get() || item == Mechanical.CRUDE_STONE_AXE.get() || item == com.mechanical.Bronze.BRONZE_AXE.get())
            return extensions(SHOULDER_POSE, Fp.SHOULDER);
        if (item == Mechanical.FLINT_SPEAR.get() || item == com.mechanical.Bronze.BRONZE_SPEAR.get() || item == com.mechanical.Smithing.STEEL_SPEAR.get()
                || item == com.mechanical.rift.UmbriteGear.SPEAR.get())
            return extensions(SPEAR_LOW_POSE, e -> e.isCrouching() && !e.isUsingItem(), Fp.SPEAR_LOW); // otherwise vanilla's spear poses
        if (item instanceof com.mechanical.BoneHookRodItem) return extensions(ROD_POSE, null);
        if (item instanceof com.mechanical.PanItem) return extensions(PAN_POSE, LivingEntity::isUsingItem, Fp.PAN);
        if (item instanceof com.mechanical.FlintAndSteelItem) return extensions(STRIKE_POSE, Fp.STRIKE);
        if (item instanceof com.mechanical.FireDrillItem) return extensions(FIRE_DRILL_POSE, Fp.FIRE_DRILL);
        if (item instanceof com.mechanical.BroomItem) return extensions(BROOM_POSE, Fp.BROOM);
        if (item instanceof com.mechanical.FlailItem) return extensions(FLAIL_POSE, Fp.FLAIL);
        if (item instanceof com.mechanical.PaintbrushItem || item instanceof com.mechanical.PaintItem) return extensions(PAINT_POSE, Fp.PAINT);
        if (item instanceof BronzeTools.ChiselItem) return extensions(CHISEL_POSE, Fp.CHISEL);
        if (item instanceof com.mechanical.wildlife.waterfowl.BoneFluteItem) return extensions(FLUTE_POSE, Fp.FLUTE);
        return null;
    }

    private static boolean strokes(HumanoidModel.ArmPose pose) {
        return pose == FIRE_DRILL_POSE.getValue() || pose == STRIKE_POSE.getValue() || pose == BROOM_POSE.getValue() || pose == FLAIL_POSE.getValue()
                || pose == CAST_POSE.getValue() || pose == PAINT_POSE.getValue() || pose == CHISEL_POSE.getValue() || pose == FLUTE_POSE.getValue();
    }

    @SubscribeEvent
    static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        for (Item item : BuiltInRegistries.ITEM) {
            if (!BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(Mechanical.MODID)) continue;
            Held extensions = extensionsFor(item);
            if (extensions != null) event.registerItem(extensions, item);
        }
        // the Steel Crossbow is no Items.CROSSBOW, which vanilla's charged-crossbow hold asks for (AvatarRenderer.getArmPose): same pose, same rule
        event.registerItem(new IClientItemExtensions() {
            @Override
            public HumanoidModel.@Nullable ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
                return !entity.isSwinging() && net.minecraft.world.item.CrossbowItem.isCharged(stack) ? HumanoidModel.ArmPose.CROSSBOW_HOLD : null;
            }
        }, com.mechanical.Smithing.STEEL_CROSSBOW.get());
    }

    @SubscribeEvent
    static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            AvatarRenderer<?> renderer = event.getPlayerRenderer(skin);
            if (renderer != null) renderer.addLayer(new GripLayer(renderer));
        }
    }

    @SubscribeEvent
    static void renderStateModifiers(RegisterRenderStateModifiersEvent event) {
        event.registerAvatarEntityModifier(new AvatarRenderStateModifier() {
            @Override
            public <T extends Avatar & ClientAvatarEntity> void accept(T avatar, AvatarRenderState state) {
                if (!(avatar instanceof Player player)) return;
                extract(player, state);
                rummage(player, state);
                if (player.getVehicle() != null) state.setRenderData(BOAT_SPEED, (float) player.getVehicle().getDeltaMovement().horizontalDistance());
            }
        });
    }

    // ---------------------------------------------------------------- render state

    /** For players and tribespeople, after the arm poses are picked: the tongs' grip and a stroke in progress. */
    public static void extract(LivingEntity entity, HumanoidRenderState state) {
        grip(entity, state);
        load(entity, state);
        flint(entity, state);
        lantern(entity, state);
        boolean swinging = state.swingAnimation > 0.0F && state.currentSwing != null;
        HumanoidModel.ArmPose drill = FIRE_DRILL_POSE.getValue();
        if (state.rightArmPose == drill || state.leftArmPose == drill) {
            if (drilling(entity, swinging || FirstPersonHolds.usingOnBlock(entity)))
                state.setRenderData(STROKE, (state.ageInTicks / 10.0F) % 1.0F); // continuous, not per swing
            if (swinging) state.swingAnimation = 0.0F;
            return;
        }
        if (!swinging) return;
        if (strokes(state.getArmPose(state.currentSwing.hand().asArm(state.mainArm)))) {
            state.setRenderData(STROKE, state.swingAnimation);
            state.swingAnimation = 0.0F;
        }
    }

    /** True while the holder keeps swinging the fire drill (a swing within the last 6 ticks; held right-click repeats every 4). */
    static boolean drilling(LivingEntity entity, boolean swingingNow) {
        long now = entity.level().getGameTime();
        if (swingingNow) DRILLING.put(entity, now);
        Long last = DRILLING.get(entity);
        return last != null && now - last <= 6;
    }

    /** Holding a Flint and Steel with the other hand empty: the flint is in that hand. */
    private static void flint(LivingEntity entity, HumanoidRenderState state) {
        for (HumanoidArm arm : HumanoidArm.values()) {
            if ((arm == HumanoidArm.RIGHT ? state.rightArmPose : state.leftArmPose) != STRIKE_POSE.getValue()) continue;
            HumanoidArm free = arm.getOpposite();
            if (!held(state, free).isEmpty()) return;
            ItemStackRenderState item = new ItemStackRenderState();
            Minecraft.getInstance().getItemModelResolver().updateForLiving(item, flintStack == null ? flintStack = new ItemStack(net.minecraft.world.item.Items.FLINT) : flintStack,
                    free == HumanoidArm.LEFT ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, entity);
            state.setRenderData(FLINT, new Flint(item, free));
            return;
        }
    }

    /** A Warden's Lantern held out: taken out of the hand for GripLayer to hang from the fist. */
    private static void lantern(LivingEntity entity, HumanoidRenderState state) {
        for (HumanoidArm arm : HumanoidArm.values()) {
            if ((arm == HumanoidArm.RIGHT ? state.rightArmPose : state.leftArmPose) != LANTERN_POSE.getValue()) continue;
            ItemStackRenderState item = new ItemStackRenderState();
            Minecraft.getInstance().getItemModelResolver().updateForLiving(item, held(state, arm), ItemDisplayContext.NONE, entity);
            state.setRenderData(LANTERN, new Lantern(item, arm));
            (arm == HumanoidArm.RIGHT ? state.rightHandItemState : state.leftHandItemState).clear();
            return;
        }
    }

    /** A load carried in both arms, or a hammer shouldered while walking: taken out of the hand for GripLayer to draw. */
    private static void load(LivingEntity entity, HumanoidRenderState state) {
        for (HumanoidArm arm : HumanoidArm.values()) {
            HumanoidModel.ArmPose pose = arm == HumanoidArm.RIGHT ? state.rightArmPose : state.leftArmPose;
            LoadKind kind = pose == CARRY_POSE.getValue() ? LoadKind.LOGS : pose == HEAVY_POSE.getValue() ? LoadKind.HEAVY
                    : pose == UNDER_POSE.getValue() ? LoadKind.UNDER
                    : pose == SHOULDER_POSE.getValue() && shouldered(state) ? LoadKind.SHOULDER : null;
            if (kind == null) continue;
            ItemStackRenderState item = new ItemStackRenderState();
            Minecraft.getInstance().getItemModelResolver().updateForLiving(item, held(state, arm), ItemDisplayContext.NONE, entity);
            state.setRenderData(LOAD, new Load(item, kind, arm));
            (arm == HumanoidArm.RIGHT ? state.rightHandItemState : state.leftHandItemState).clear();
            return;
        }
    }

    /** Walking with a hammer or axe (not swinging it): on the shoulder. */
    private static boolean shouldered(HumanoidRenderState state) {
        return speed(state) > 0.25F && state.swingAnimation <= 0.0F;
    }

    /** Tongs in one hand and something hot (or a crucible) in the other: it moves to the tongs' jaws, its hand goes empty. */
    private static void grip(LivingEntity entity, HumanoidRenderState state) {
        HumanoidArm tongs = state.rightHandItemStack.is(BronzeTools.TONGS) ? HumanoidArm.RIGHT
                : state.leftHandItemStack.is(BronzeTools.TONGS) ? HumanoidArm.LEFT : null;
        if (tongs == null) return;
        boolean right = tongs == HumanoidArm.LEFT;
        ItemStack hot = right ? state.rightHandItemStack : state.leftHandItemStack;
        if (!grippable(hot, entity.level().getGameTime())) return;
        ItemStackRenderState item = new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver().updateForLiving(item, hot, ItemDisplayContext.GROUND, entity);
        state.setRenderData(GRIP, new Grip(item, tongs));
        (right ? state.rightHandItemState : state.leftHandItemState).clear();
        // the piece's hand goes empty, the tongs' arm holds them out (the piece's own two-handed pose may have taken it)
        state.rightArmPose = right ? HumanoidModel.ArmPose.EMPTY : TONGS_POSE.getValue();
        state.leftArmPose = right ? TONGS_POSE.getValue() : HumanoidModel.ArmPose.EMPTY;
    }

    /** What the tongs grip: something hot, or a crucible. */
    static boolean grippable(ItemStack stack, long now) {
        return !stack.isEmpty() && (BronzeTools.hot(stack, now) || stack.getItem() instanceof com.mechanical.CrucibleItem);
    }

    private static void rummage(Player player, AvatarRenderState state) {
        byte how = player.getData(PackMenu.RUMMAGING);
        if (how == 0) return;
        state.setRenderData(RUMMAGE, how);
        state.xRot = Math.max(state.xRot, 45.0F); // looking down into it
        if (how == PackMenu.WORN && EquipmentClient.pack(state)) {
            // the backpack is swung round to the front (WornPackModel): both hands dig in
            state.setRenderData(PACK_FRONT, true);
            state.rightArmPose = RUMMAGE_POSE.getValue();
            state.leftArmPose = RUMMAGE_POSE.getValue();
        } else if (how == PackMenu.WORN) {
            state.setRenderData(BAG_X, EquipmentClient.satchel(state) ? 2.5F : -2.3F);
            if (state.mainArm == HumanoidArm.RIGHT) state.rightArmPose = RUMMAGE_POSE.getValue();
            else state.leftArmPose = RUMMAGE_POSE.getValue();
        } else if (bag(state.rightHandItemStack)) {
            state.rightArmPose = RUMMAGE_POSE.getValue();
        } else {
            state.leftArmPose = RUMMAGE_POSE.getValue();
        }
    }

    private static boolean bag(ItemStack stack) {
        return stack.is(Mechanical.BARK_BASKET.get()) || stack.is(Mechanical.LEATHER_SATCHEL.get()) || stack.is(Mechanical.LEATHER_POUCH.get())
                || stack.getItem() instanceof com.mechanical.equipment.QuiverItem || stack.getItem() instanceof com.mechanical.equipment.RunePouchItem;
    }

    /** Rummaging in the satchel or pouch they wear (WornSatchelModel / WornPouchModel pull it forward). */
    static boolean packInFront(HumanoidRenderState state) {
        return state.getRenderData(PACK_FRONT) != null;
    }

    static boolean rummagingWorn(HumanoidRenderState state) {
        Byte how = state.getRenderData(RUMMAGE);
        return how != null && how == PackMenu.WORN;
    }

    // ---------------------------------------------------------------- poses

    private static ModelPart arm(HumanoidModel<?> model, HumanoidArm arm) {
        return arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
    }

    /** +1 for the right arm, -1 for the left: a positive zRot swings the right arm out, the left one in. */
    private static int side(HumanoidArm arm) {
        return arm == HumanoidArm.RIGHT ? 1 : -1;
    }

    /** Vanilla's arm swing phase for this arm (it swings with the opposite foot). */
    private static float phase(HumanoidRenderState state, HumanoidArm arm) {
        return state.walkAnimationPos * 0.6662F + (arm == HumanoidArm.RIGHT ? Mth.PI : 0.0F);
    }

    private static float speed(HumanoidRenderState state) {
        return Math.min(1.0F, state.walkAnimationSpeed / state.speedValue);
    }

    /**
     * Walking: the staff arm swings with the opposite foot like a normal arm swing, but is lifted while it carries the staff
     * forward and comes down to plant the tip, then stays low while the body walks past it. Standing: at rest, upright.
     */
    static void poseStaff(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        ModelPart part = arm(model, arm);
        float phase = phase(state, arm), speed = speed(state);
        float swing = 0.55F * Mth.cos(phase) * speed;
        part.xRot = -Mth.PI / 10.0F + swing; // -PI/10: vanilla's held-item angle, the staff model is upright at it
        part.yRot = 0.0F;
        float sin = Mth.sin(phase); // > 0 while the arm moves forward
        // forward: lifted, tip off the ground; back: the arm drops as far as the swing raised the tip (it is 20 px down, 5 ahead
        // of the shoulder), so the tip stays planted while the body walks past it (at most 1.5 px, or the shoulder gapes)
        part.y += sin > 0.0F ? -1.5F * sin * speed : Math.min(1.5F, 20.0F * (1.0F - Mth.cos(swing)) - 5.0F * Mth.sin(swing));
    }

    /**
     * Casting: the staff arm comes up and points the staff where the caster looks, trembling a little while a channel is held;
     * a cast's swing lifts it and thrusts it forward, then lets it come back. Between spells it is the plain staff carry.
     */
    static void poseCast(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        float p = stroke(state);
        boolean channel = state.isUsingItem;
        if (!channel && p < 0.0F) {
            poseStaff(model, state, arm);
            return;
        }
        poseStaff(model, state, arm);
        ModelPart part = arm(model, arm);
        float k = channel ? Math.min(1.0F, state.ticksUsingItem / 3.0F) : Math.min(1.0F, 1.7F * Mth.sin(Mth.PI * p));
        float aim = castArm(state.xRot * Mth.DEG_TO_RAD) + (channel ? 0.025F * Mth.sin(state.ageInTicks * 1.3F) : -0.3F * Mth.sin(Mth.PI * p));
        part.xRot = Mth.lerp(k, part.xRot, aim);
        part.yRot = Mth.lerp(k, part.yRot, side(arm) * -0.08F);
    }

    /**
     * The casting arm's raise (model xRot) for a look {@code pitch} (radians, down positive): the staff stays upright-ish in
     * front, its head leaning back a little (the staff lies along the arm, head toward the shoulder, so it cannot point ahead).
     */
    public static float castArm(float pitch) {
        return -0.65F + 0.4F * pitch;
    }

    /** The basket in the crook of the arm (bark_basket.json's display): arm a little forward and out round it, swaying with the steps, breathing when still. */
    static void poseBasket(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        ModelPart part = arm(model, arm);
        float phase = phase(state, arm), speed = speed(state);
        part.xRot = -0.55F + 0.12F * Mth.cos(phase) * speed;
        part.yRot = side(arm) * -0.15F;
        part.zRot = side(arm) * (0.12F + 0.04F * Mth.sin(phase) * speed);
        part.y += 0.3F * Mth.sin(state.ageInTicks * 0.08F); // breathing
    }

    /** The lantern held out before you and a little to the side, as one lights a path at night; the arm sways with the steps. */
    static void poseLantern(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        ModelPart part = arm(model, arm);
        float phase = phase(state, arm), speed = speed(state);
        part.xRot = -1.05F + 0.08F * Mth.cos(phase) * speed + 0.02F * Mth.sin(state.ageInTicks * 0.06F);
        part.yRot = side(arm) * -0.12F;
        part.zRot = side(arm) * 0.18F;
    }

    /** Tongs held out forward, jaws first (bronze_tongs.json's display); a little higher while they grip something hot. */
    static void poseTongs(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        ModelPart part = arm(model, arm);
        boolean gripping = state.getRenderData(GRIP) != null;
        part.xRot = (gripping ? -1.15F : -0.8F) + 0.12F * Mth.cos(phase(state, arm)) * speed(state);
        part.yRot = side(arm) * -0.25F;
    }

    /** Head down (the modifier), hands rummaging: in the worn bag at BAG_X, or one hand holds the bag up and the other digs in. */
    static void poseRummage(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        float t = state.ageInTicks;
        Float bagX = state.getRenderData(BAG_X);
        for (HumanoidArm a : HumanoidArm.values()) {
            ModelPart part = arm(model, a);
            int side = side(a);
            float wiggleX = 0.12F * Mth.sin(t * 0.8F + side), wiggleY = 0.1F * Mth.cos(t * 0.6F + side * 2);
            if (packInFront(state)) {
                // both hands in the big bag held at the belly: they take turns digging, shoulders working, one then the other
                float dig = Mth.sin(t * 0.35F + (side > 0 ? 0.0F : Mth.PI));
                part.xRot = -1.05F + 0.28F * Math.max(0.0F, dig) + 0.05F * Mth.sin(t * 0.9F + side);
                part.yRot = side * -0.3F + 0.08F * Mth.cos(t * 0.35F + side) ;
            } else if (bagX != null) {
                // reach down-forward to the bag: yRot turns the forward arm across towards it (7 px horizontal reach)
                float shoulder = -5.0F * side;
                part.xRot = -0.8F + wiggleX;
                part.yRot = (float) -Math.atan2((bagX - shoulder) * side, 7.0F) * side + wiggleY;
            } else if (a == arm) {
                part.xRot = -0.9F; // holds the bag up in front
                part.yRot = side * -0.35F;
            } else {
                part.xRot = -1.05F + wiggleX; // digs in
                part.yRot = side * -0.55F + wiggleY;
            }
            part.zRot = 0.0F;
        }
    }

    /** Vanilla's ITEM arm (for a stroke item between strokes). */
    private static void rest(ModelPart part) {
        part.xRot = part.xRot * 0.5F - Mth.PI / 10.0F;
        part.yRot = 0.0F;
    }

    private static ItemStack held(HumanoidRenderState state, HumanoidArm arm) {
        return arm == HumanoidArm.RIGHT ? state.rightHandItemStack : state.leftHandItemStack;
    }

    static boolean full(ItemStack stack) {
        if (stack.getItem() instanceof com.mechanical.WaterJugItem) return com.mechanical.WaterJugItem.water(stack) > 0;
        return !stack.is(Mechanical.CLAY_BUCKET.get()) && !stack.is(BronzeTools.BRONZE_BUCKET.get());
    }

    /** Hanging at the side on a straight arm, swinging with the steps; full, it swings less, drags the shoulder down and the head leans away. */
    static void poseBucket(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        ModelPart part = arm(model, arm);
        boolean full = full(held(state, arm));
        part.xRot = (full ? 0.25F : 0.45F) * Mth.cos(phase(state, arm)) * speed(state);
        part.yRot = 0.0F;
        part.zRot = 0.0F;
        if (full) {
            part.y += 1.0F;
            model.head.zRot = -side(arm) * 0.08F;
        }
    }

    /** Both forearms forward under a load against the chest (firewood, a rough log; heavy: the kettle, lower), bobbing with the steps. */
    static void poseCarry(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm, boolean heavy) {
        float bob = 0.05F * Mth.cos(state.walkAnimationPos * 0.6662F * 2.0F) * speed(state);
        for (HumanoidArm a : HumanoidArm.values()) {
            ModelPart part = arm(model, a);
            part.xRot = (heavy ? -0.7F : -0.85F) + bob;
            part.yRot = side(a) * (heavy ? -0.5F : -0.55F);
            part.zRot = 0.0F;
            if (heavy) part.y += 0.7F;
        }
    }

    /** Both hands together under a bucket or crucible in front of the belly, bobbing with the steps. */
    static void poseUnder(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        float bob = 0.04F * Mth.cos(state.walkAnimationPos * 0.6662F * 2.0F) * speed(state);
        for (HumanoidArm a : HumanoidArm.values()) {
            ModelPart part = arm(model, a);
            part.xRot = -0.6F + bob;
            part.yRot = side(a) * -0.6F;
            part.zRot = 0.0F;
        }
    }

    /** Seated: both hands on the paddle at the holder's side, stroking faster the faster the boat goes. */
    static void posePaddle(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        Float boat = state.getRenderData(BOAT_SPEED);
        float k = boat == null ? 0.3F : Math.min(1.0F, boat * 6.0F); // tribespeople: a slow stroke
        float stroke = Mth.sin(state.ageInTicks * (0.15F + 0.25F * k)) * (0.15F + 0.25F * k);
        ModelPart low = arm(model, arm), high = arm(model, arm.getOpposite());
        low.xRot = -0.7F + stroke;
        low.yRot = side(arm) * -0.2F;
        high.xRot = -1.15F + stroke;
        high.yRot = side(arm.getOpposite()) * -0.7F; // across the body to the top of the shaft
        low.zRot = high.zRot = 0.0F;
    }

    /** Walking: the hand low in front holding the handle, the head resting behind the shoulder (GripLayer draws it); standing it is held as usual. */
    static void poseShoulder(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        ModelPart part = arm(model, arm);
        rest(part);
        if (!shouldered(state)) return;
        part.xRot = -0.75F + 0.06F * Mth.cos(phase(state, arm)) * speed(state);
        part.yRot = side(arm) * -0.35F;
    }

    /** Sneaking with a spear: held low in both hands, point forward (the hunting stance). */
    static void poseSpearLow(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        ModelPart front = arm(model, arm), back = arm(model, arm.getOpposite());
        front.xRot = -0.5F;
        front.yRot = side(arm) * -0.2F;
        back.xRot = -0.7F;
        back.yRot = side(arm.getOpposite()) * -0.6F;
    }

    /** The rod held out forward, line over the water. */
    static void poseRod(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        ModelPart part = arm(model, arm);
        part.xRot = -0.75F + 0.1F * Mth.cos(phase(state, arm)) * speed(state);
        part.yRot = side(arm) * -0.1F;
    }

    /** Panning: the pan held flat in front in both hands, swirled round in circles. */
    static void posePan(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        float t = state.ticksUsingItem * 0.6F;
        for (HumanoidArm a : HumanoidArm.values()) {
            ModelPart part = arm(model, a);
            part.xRot = -0.95F + 0.1F * Mth.sin(t);
            part.yRot = side(a) * -0.4F + 0.1F * Mth.cos(t);
            part.zRot = 0.0F;
        }
    }

    private static float stroke(HumanoidRenderState state) {
        Float p = state.getRenderData(STROKE);
        return p == null ? -1.0F : p;
    }

    /** Between strokes held as usual; a stroke: hands together low in front spinning the drill between the palms, head bent down to the tinder. */
    static void poseFireDrill(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        float p = stroke(state);
        if (p < 0.0F) {
            rest(arm(model, arm));
            return;
        }
        for (HumanoidArm a : HumanoidArm.values()) {
            ModelPart part = arm(model, a);
            part.xRot = -0.55F + side(a) * 0.25F * Mth.sin(p * 4.0F * Mth.PI); // palms rubbing past each other
            part.yRot = side(a) * -0.5F;
            part.zRot = 0.0F;
        }
        model.head.xRot += 0.3F; // bent down to the tinder
    }

    /**
     * Flint and Steel: the steel held up in front of the chest, edge out; the other hand draws the flint back and up, then
     * brings it down hard across the steel's edge ({@link com.mechanical.FlintAndSteelItem#IMPACT}), follows through below it and
     * comes back. The steel gives a little at the blow; the head bows to watch the sparks.
     */
    static void poseStrike(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        float p = stroke(state);
        if (p < 0.0F) {
            rest(arm(model, arm));
            return;
        }
        float in = Mth.clamp(Math.min(p, 1.0F - p) * 6.0F, 0.0F, 1.0F); // into the hold and back out of it
        float hit = Math.max(0.0F, 1.0F - Mth.abs(p - com.mechanical.FlintAndSteelItem.IMPACT) * 8.0F);
        ModelPart steel = arm(model, arm), flint = arm(model, arm.getOpposite());
        int s = side(arm), f = side(arm.getOpposite());
        steel.xRot = Mth.lerp(in, steel.xRot, -1.2F + 0.12F * hit);
        steel.yRot = Mth.lerp(in, 0.0F, s * -0.42F);
        steel.zRot = 0.0F;
        // the flint arm: x (up/down) and y (out/across) through four keys: ready, drawn up, struck through, back to ready
        float[] keys = {0.0F, 0.3F, IMPACT_KEY, 0.62F, 1.0F};
        float[] xs = {-1.25F, -1.35F, -1.15F, -0.85F, -1.25F};
        float[] ys = {-0.35F, 0.5F, -0.62F, -0.78F, -0.35F}; // drawn up out to the side, clear of the face
        float fx = keyed(keys, xs, p), fy = keyed(keys, ys, p);
        flint.xRot = Mth.lerp(in, flint.xRot, fx);
        flint.yRot = Mth.lerp(in, 0.0F, f * fy);
        flint.zRot = 0.0F;
        model.head.xRot += 0.35F * in; // eyes on the sparks
        model.head.yRot = Mth.lerp(in, model.head.yRot, model.head.yRot * 0.5F);
    }

    private static final float IMPACT_KEY = com.mechanical.FlintAndSteelItem.IMPACT;

    /** Smooth (eased) interpolation through key values at key times. */
    private static float keyed(float[] at, float[] value, float p) {
        for (int i = 1; i < at.length; i++) {
            if (p <= at[i]) {
                float t = (p - at[i - 1]) / (at[i] - at[i - 1]);
                t = t * t * (3.0F - 2.0F * t);
                return Mth.lerp(t, value[i - 1], value[i]);
            }
        }
        return value[value.length - 1];
    }

    /** Both hands low on the handle; a stroke sweeps it across and back. */
    static void poseBroom(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        float p = stroke(state), sweep = p < 0.0F ? 0.0F : 0.45F * Mth.sin(p * 2.0F * Mth.PI);
        ModelPart low = arm(model, arm), high = arm(model, arm.getOpposite());
        low.xRot = -0.55F;
        low.yRot = side(arm) * -0.3F + sweep;
        high.xRot = -0.75F;
        high.yRot = side(arm.getOpposite()) * -0.5F + sweep;
        low.zRot = high.zRot = 0.0F;
    }

    /** A stroke: both hands swing the flail up over the shoulder and down to the ground. */
    static void poseFlail(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        float p = stroke(state);
        if (p < 0.0F) {
            rest(arm(model, arm));
            return;
        }
        float x = p < 0.35F ? Mth.lerp(p / 0.35F, -0.3F, -2.8F)
                : p < 0.7F ? Mth.lerp((p - 0.35F) / 0.35F, -2.8F, -0.5F) : Mth.lerp((p - 0.7F) / 0.3F, -0.5F, -0.3F);
        for (HumanoidArm a : HumanoidArm.values()) {
            ModelPart part = arm(model, a);
            part.xRot = x;
            part.yRot = side(a) * -0.3F;
            part.zRot = 0.0F;
        }
    }

    /** A stroke: small brush strokes forward at the block. */
    static void posePaint(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        ModelPart part = arm(model, arm);
        float p = stroke(state);
        if (p < 0.0F) {
            rest(part);
            return;
        }
        part.xRot = -1.1F + 0.2F * Mth.sin(p * 4.0F * Mth.PI);
        part.yRot = side(arm) * -0.1F + 0.1F * Mth.cos(p * 4.0F * Mth.PI);
    }

    /** The chisel held to the stone; a stroke: the other hand (with a hammer if it holds one) strikes it. */
    static void poseChisel(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        ModelPart chisel = arm(model, arm);
        chisel.xRot = -1.15F;
        chisel.yRot = side(arm) * -0.3F;
        float p = stroke(state);
        if (p < 0.0F) return;
        ModelPart striker = arm(model, arm.getOpposite());
        striker.xRot = -1.25F - 1.2F * Mth.sin(p * Mth.PI); // up and down onto the chisel's head
        striker.yRot = side(arm.getOpposite()) * -0.5F;
        striker.zRot = 0.0F;
    }

    /** A stroke (playing it): raised to the mouth in both hands, like vanilla's goat horn. */
    static void poseFlute(HumanoidModel<?> model, HumanoidRenderState state, HumanoidArm arm) {
        if (stroke(state) < 0.0F) {
            rest(arm(model, arm));
            return;
        }
        ModelPart near = arm(model, arm), far = arm(model, arm.getOpposite());
        near.xRot = far.xRot = -1.45F + model.head.xRot * 0.5F;
        near.yRot = side(arm) * -0.55F;
        far.yRot = side(arm.getOpposite()) * -0.4F;
        near.zRot = far.zRot = 0.0F;
    }

    // ---------------------------------------------------------------- the gripped piece

    /**
     * Draws the hot piece held in the tongs at their jaws (render data from {@link #grip}) and a {@link Load} carried
     * between the arms or on the shoulder (from {@link #load}). Players and tribespeople.
     */
    public static final class GripLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
        public GripLayer(RenderLayerParent<AvatarRenderState, PlayerModel> renderer) {
            super(renderer);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, float yRot, float xRot) {
            Load load = state.getRenderData(LOAD);
            if (load != null && !state.isInvisible) {
                poseStack.pushPose();
                getParentModel().body.translateAndRotate(poseStack);
                placeLoad(poseStack, state, load);
                load.item().submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
                poseStack.popPose();
            }
            Flint flint = state.getRenderData(FLINT);
            if (flint != null && !state.isInvisible) { // as vanilla's ItemInHandLayer holds an item
                poseStack.pushPose();
                getParentModel().translateToHand(state, flint.arm(), poseStack);
                poseStack.rotateDegrees(Axis.XP, -90.0F);
                poseStack.rotateDegrees(Axis.YP, 180.0F);
                poseStack.translate((flint.arm() == HumanoidArm.LEFT ? -1 : 1) / 16.0F, 2.0F / 16.0F, -10.0F / 16.0F);
                poseStack.scale(0.6F, 0.6F, 0.6F); // a knapped nodule, smaller than a held item
                flint.item().submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
                poseStack.popPose();
            }
            Lantern lantern = state.getRenderData(LANTERN);
            if (lantern != null && !state.isInvisible) {
                // at the end of the fist (arm space: px down the arm from the shoulder), then turned back upright in the body's
                // frame so it hangs straight down whatever the arm does, swinging from the bail with the steps
                PoseStack.Pose body = poseStack.last().copy();
                poseStack.pushPose();
                getParentModel().translateToHand(state, lantern.arm(), poseStack);
                poseStack.translate(0.0F, 10.5F / 16.0F, -0.5F / 16.0F);
                Vector3f at = poseStack.last().pose().getTranslation(new Vector3f());
                poseStack.last().set(body);
                poseStack.last().pose().setTranslation(at);
                float phase = state.walkAnimationPos * 0.6662F, speed = speed(state);
                poseStack.rotateDegrees(Axis.XP, 180.0F + 14.0F * Mth.sin(phase - 0.6F) * speed + 2.0F * Mth.sin(state.ageInTicks * 0.05F)); // y up again
                poseStack.rotateDegrees(Axis.ZP, 4.0F * Mth.cos(phase) * speed);
                poseStack.scale(0.55F, 0.55F, 0.55F);
                poseStack.translate(0.0F, -5.0F / 16.0F, 0.0F); // the item model's centre is 5 px below its bail
                lantern.item().submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
                poseStack.popPose();
            }
            Grip grip = state.getRenderData(GRIP);
            if (grip == null || state.isInvisible) return;
            poseStack.pushPose();
            getParentModel().translateToHand(state, grip.arm(), poseStack);
            poseStack.translate(0.0F, JAWS / 16.0F, -0.0625F); // out along the arm to the jaws
            poseStack.rotateDegrees(Axis.XP, -90.0F); // the piece lies across the jaws, level with the arm
            grip.item().submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
            poseStack.popPose();
        }
    }

    /**
     * From the body (model space: px / 16, y down, front -z) to the load's centre, the item model unturned (ItemDisplayContext.NONE:
     * item x across, y up, z out of its face). Solved for poseCarry / poseUnder / poseShoulder's arm angles.
     */
    static void placeLoad(PoseStack ps, HumanoidRenderState state, Load load) {
        float bob = 0.3F * Mth.cos(state.walkAnimationPos * 0.6662F * 2.0F) * speed(state);
        switch (load.kind()) {
            case LOGS -> { // on both forearms against the chest, lying across
                ps.translate(0.0F, (5.2F + bob) / 16.0F, -5.6F / 16.0F);
                ps.rotateDegrees(Axis.XP, 180.0F);
                ps.scale(0.8F, 0.8F, 0.8F);
            }
            case HEAVY -> { // the kettle, lower in both arms
                ps.translate(0.0F, (8.0F + bob) / 16.0F, -6.0F / 16.0F);
                ps.rotateDegrees(Axis.XP, 180.0F);
                ps.scale(0.75F, 0.75F, 0.75F);
            }
            case UNDER -> { // standing on both hands in front of the belly
                ps.translate(0.0F, (6.5F + bob) / 16.0F, -6.5F / 16.0F);
                ps.rotateDegrees(Axis.XP, 180.0F);
                ps.scale(0.6F, 0.6F, 0.6F);
            }
            case SHOULDER -> { // the handle from the hand low in front up over the shoulder, the head behind it
                float x = load.arm() == HumanoidArm.RIGHT ? -1.0F : 1.0F; // model x of the holding side
                Vector3f hand = new Vector3f(x * 2.6F, 9.3F, -6.8F), head = new Vector3f(x * 4.6F, -2.0F, 3.0F);
                Vector3f axis = head.sub(hand, new Vector3f()).normalize();
                // the item's handle-to-head diagonal onto that line, its face turned to the side
                Quaternionf turn = new Quaternionf().rotationTo(new Vector3f(1.0F, 1.0F, 0.0F).normalize(), axis);
                Vector3f face = turn.transform(new Vector3f(0.0F, 0.0F, 1.0F));
                Vector3f side = new Vector3f(1.0F, 0.0F, 0.0F).sub(new Vector3f(axis).mul(axis.x)).normalize();
                float roll = (float) Math.atan2(new Vector3f(face).cross(side).dot(axis), face.dot(side));
                turn.premul(new Quaternionf().rotationAxis(roll, axis));
                Vector3f centre = new Vector3f(axis).mul(7.0F * 0.9F).add(hand); // grip ~7 px from the model's centre
                ps.translate(centre.x / 16.0F, centre.y / 16.0F, centre.z / 16.0F);
                ps.rotate(turn);
                ps.scale(0.9F, 0.9F, 0.9F);
            }
        }
    }

    private HoldPoses() {}
}
