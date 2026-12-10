package com.mechanical.client.people;

import com.mechanical.Mechanical;
import com.mechanical.people.LindholtFolk;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * The folk of Lindholt (people/LindholtFolk): one layer holding four body sets (h_ the hunter with his spear and fur hood, g_ the
 * gatherer with her basket, k_ the child, e_ Old Aldric with his staff and long beard; boxes and skins from
 * scripts/gen_lindholt_art.py), of which the entity's kind is shown. Built like FisherModel. The motion: a walk cycle, a breath,
 * a looking about, and the tasks the server sets ({@link LindholtFolk.Task}):
 * <ul>
 * <li>IDLE: stand and walk; the hunter carries his spear upright, Aldric leans on his staff and strokes his beard now and then,
 * the gatherer rests her hand in the basket handle, the child fidgets and runs.</li>
 * <li>READY: the hunter out on the hunt, spear low and level in both hands, looking about; the swing is a thrust.</li>
 * <li>MEND: both hands low in front, head bent: scraping a hide, sorting herbs.</li>
 * <li>TEND: both arms up at a frame or a rack.</li>
 * <li>DIG: bent down to the ground, picking.</li>
 * <li>SIT: on a log bench by the fire, knees bent, hands on the thighs.</li>
 * </ul>
 */
public class LindholtModel extends EntityModel<LindholtModel.State> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "lindholt_folk"), "main");
    private static final String[] PREFIX = {"h_", "g_", "k_", "e_"};

    public static class State extends LivingEntityRenderState {
        public int kind, look;
        public LindholtFolk.Task task = LindholtFolk.Task.IDLE;
        /** The vanilla swing, 0..1 (a thrust, a pick). */
        public float swing;
        /** A stable per-person phase in 0..1 (from the entity id). */
        public float phase;
    }

    /** The parts of one body set. Optional ones are null for the sets without them. */
    private static final class Rig {
        final ModelPart[] tops = new ModelPart[3];
        final ModelPart body, head, rArm, rFore, lArm, lFore, rLeg, lLeg;
        ModelPart beard, beard2, beard3, hood, cape, cape2, spear, staff, skirt, hem, braid, braid2, braid3, basket, tuft;

        Rig(ModelPart root, String p) {
            body = root.getChild(p + "body");
            head = body.getChild(p + "head");
            rArm = body.getChild(p + "right_arm");
            rFore = rArm.getChild(p + "right_forearm");
            lArm = body.getChild(p + "left_arm");
            lFore = lArm.getChild(p + "left_forearm");
            rLeg = root.getChild(p + "right_leg");
            lLeg = root.getChild(p + "left_leg");
            tops[0] = body;
            tops[1] = rLeg;
            tops[2] = lLeg;
            if (head.hasChild(p + "beard")) {
                beard = head.getChild(p + "beard");
                if (beard.hasChild(p + "beard2")) beard2 = beard.getChild(p + "beard2");
                if (beard2 != null && beard2.hasChild(p + "beard3")) beard3 = beard2.getChild(p + "beard3");
            }
            if (head.hasChild(p + "hood")) hood = head.getChild(p + "hood");
            if (body.hasChild(p + "cape")) {
                cape = body.getChild(p + "cape");
                if (cape.hasChild(p + "cape2")) cape2 = cape.getChild(p + "cape2");
            }
            if (rFore.hasChild(p + "spear")) spear = rFore.getChild(p + "spear");
            if (lFore.hasChild(p + "staff")) staff = lFore.getChild(p + "staff");
            if (body.hasChild(p + "skirt")) {
                skirt = body.getChild(p + "skirt");
                hem = skirt.getChild(p + "hem");
            }
            if (body.hasChild(p + "braid")) {
                braid = body.getChild(p + "braid");
                braid2 = braid.getChild(p + "braid2");
                braid3 = braid2.getChild(p + "braid3");
            }
            if (body.hasChild(p + "basket")) basket = body.getChild(p + "basket");
            if (head.hasChild(p + "tuft")) tuft = head.getChild(p + "tuft");
        }
    }

    private final Rig[] rigs = new Rig[4];

    public LindholtModel(ModelPart root) {
        super(root);
        for (int k = 0; k < 4; k++) rigs[k] = new Rig(root, PREFIX[k]);
    }

    private static float smooth(float x) {
        return x * x * (3.0F - 2.0F * x);
    }

    @Override
    public void setupAnim(State s) {
        super.setupAnim(s);
        int k = Mth.clamp(s.kind, 0, 3);
        for (int i = 0; i < 4; i++)
            for (ModelPart p : rigs[i].tops) p.visible = i == k;
        Rig r = rigs[k];
        boolean hunter = k == LindholtFolk.HUNTER, gatherer = k == LindholtFolk.GATHERER, kid = k == LindholtFolk.CHILD, elder = k == LindholtFolk.ELDER;
        LindholtFolk.Task task = s.task;
        float t = s.ageInTicks, ph = s.phase * Mth.TWO_PI;
        float moving = smooth(Mth.clamp((s.walkAnimationSpeed - 0.04F) / 0.25F, 0.0F, 1.0F));
        float w = Mth.clamp(s.walkAnimationSpeed * 1.3F, 0.0F, 1.0F);
        float stride = s.walkAnimationPos * 0.6662F;
        float c = Mth.cos(stride);
        float breath = Mth.sin(t * 0.06F + ph);
        float restBodyX = elder ? 0.22F : 0.0F; // Aldric's stoop, set in the geometry
        float swing = Mth.sin(s.swing * Mth.PI);

        // ---- arms, body and head for the task: x = swing forward (negative), z = out, f = forearm bend (negative = forward)
        float rax = breath * 0.015F, raz = (kid ? 0.05F : 0.08F) + breath * 0.01F, rfx = -0.12F, rfz = 0.0F;
        float lax = -breath * 0.015F, laz = -(kid ? 0.05F : 0.08F) - breath * 0.01F, lfx = -0.12F, lfz = 0.0F;
        float bx = 0.0F, by = 0.0F, bz = 0.0F, hx = 0.0F, hy = 0.0F, hz = 0.0F;
        float legStance = 0.0F, legTuck = 0.0F;
        float armBlend = task == LindholtFolk.Task.IDLE ? moving : moving * 0.5F, rArmSwing = 1.0F, lArmSwing = 1.0F;
        float spearPitch = 1.42F; // the spear's own pitch in the world, up positive: carried upright
        boolean sit = false;

        if (hunter && task == LindholtFolk.Task.IDLE) { // the spear upright in the right hand, the arm a little out
            rax = -0.32F + breath * 0.01F;
            rfx = -0.55F;
            raz = 0.12F;
            rArmSwing = 0.2F;
            armBlend = moving * 0.35F;
            spearPitch = 1.42F + swing * -1.2F;
            rax -= swing * 0.9F;
        }
        if (elder) { // the staff in the left hand, planted ahead
            lax = -0.42F + breath * 0.01F;
            lfx = -0.55F;
            laz = -0.06F;
            lArmSwing = 0.15F;
        }

        switch (task) {
            case READY -> {
                if (hunter) {
                    rax = -0.42F;
                    rfx = -0.75F;
                    raz = 0.1F;
                    lax = -0.95F;
                    lfx = -0.35F;
                    laz = 0.15F;
                    bx = 0.1F;
                    hx = -0.06F;
                    hy = Mth.sin(t * 0.035F + ph) * 0.45F; // watching the wood
                    legStance = 0.1F;
                    rArmSwing = lArmSwing = 0.15F;
                    armBlend = moving * 0.25F;
                    spearPitch = -0.12F + Mth.sin(t * 0.05F + ph) * 0.03F;
                    // the thrust: both arms drive forward, the spear goes out level
                    rax -= 0.7F * swing;
                    rfx += 0.5F * swing;
                    lax -= 0.4F * swing;
                    bx += 0.12F * swing;
                }
            }
            case MEND -> {
                rax = lax = -0.5F;
                rfx = lfx = -0.95F;
                raz = -0.1F;
                laz = 0.1F;
                rfx += Mth.sin(t * 0.27F + ph) * 0.07F;
                lfx += Mth.sin(t * 0.27F + ph + 2.2F) * 0.07F;
                rfz = Mth.sin(t * 0.13F + ph) * 0.05F;
                lfz = Mth.sin(t * 0.13F + ph + 1.5F) * 0.05F;
                bx = 0.1F;
                hx = 0.42F + Mth.sin(t * 0.03F + ph) * 0.04F;
                hy = Mth.sin(t * 0.04F + ph) * 0.18F;
                rArmSwing = lArmSwing = 0.0F;
                spearPitch = 1.42F;
            }
            case TEND -> {
                float reach = Mth.sin(t * 0.11F + ph);
                rax = (kid ? -2.0F : -1.85F) + reach * 0.12F;
                lax = (kid ? -2.0F : -1.85F) + Mth.sin(t * 0.11F + ph + 2.5F) * 0.12F;
                rfx = -0.25F + reach * 0.1F;
                lfx = -0.25F + Mth.sin(t * 0.11F + ph + 2.5F) * 0.1F;
                raz = 0.12F;
                laz = -0.12F;
                bx = -0.04F;
                by = -0.3F;
                hx = -0.3F + Mth.sin(t * 0.04F + ph) * 0.03F;
                rArmSwing = lArmSwing = 0.0F;
                spearPitch = 2.2F; // hanging down behind the arm
            }
            case DIG -> {
                float poke = Mth.sin(t * 0.22F + ph);
                bx = kid ? 0.95F : 1.15F;
                by = kid ? 0.6F : 1.2F;
                hx = -0.7F + Mth.sin(t * 0.05F + ph) * 0.04F;
                rax = -bx - 0.3F + poke * 0.14F - swing * 0.3F;
                rfx = -0.25F + Mth.sin(t * 0.22F + ph + 1.0F) * 0.2F;
                lax = -bx + 0.2F;
                lfx = 0.0F;
                laz = -0.08F;
                legTuck = 0.2F;
                rArmSwing = lArmSwing = 0.0F;
            }
            case SIT -> {
                sit = true;
                rax = lax = -0.55F;
                rfx = lfx = -0.6F;
                raz = 0.05F;
                laz = -0.05F;
                bx = 0.08F + breath * 0.01F;
                hx = elder ? 0.1F : 0.0F;
                rArmSwing = lArmSwing = 0.0F;
                if (hunter) { // the spear leant on the shoulder
                    rax = -0.75F;
                    rfx = -0.9F;
                    spearPitch = 1.2F;
                }
                if (elder) { // both hands on the staff before him
                    lax = -0.75F;
                    lfx = -0.5F;
                    rax = -0.7F;
                    rfx = -0.65F;
                    raz = -0.25F;
                }
            }
            default -> { // IDLE
                if (elder) { // strokes his beard now and then with his right hand
                    float win = (float) Math.pow(Math.max(0.0F, Mth.sin(t * 0.013F + ph * 3.0F)), 6.0);
                    rax = Mth.lerp(win, rax, -1.0F);
                    rfx = Mth.lerp(win, rfx, -1.9F);
                    raz = Mth.lerp(win, raz, 0.0F);
                    hx += win * (0.1F + Mth.sin(t * 0.3F) * 0.03F);
                    rArmSwing = 1.0F - win;
                    hy -= win * 0.1F;
                    armBlend = moving * (1.0F - win);
                } else if (gatherer) { // her right hand through the basket handle; the left now and then brushes her skirt
                    float win = (float) Math.pow(Math.max(0.0F, Mth.sin(t * 0.011F + ph * 4.0F)), 6.0);
                    raz = 0.1F;
                    rArmSwing = 0.2F;
                    lax = Mth.lerp(win, lax, -0.55F);
                    lfx = Mth.lerp(win, lfx, -1.3F);
                    laz = Mth.lerp(win, laz, 0.05F);
                    lfz = win * Mth.sin(t * 0.5F) * 0.12F;
                    armBlend = moving * (1.0F - win);
                } else if (kid) {
                    by = Math.abs(Mth.sin(t * 0.11F + ph)) * 0.25F * (1.0F - moving);
                    lArmSwing = 0.4F;
                    hz = Mth.sin(t * 0.021F + ph * 2.0F) * 0.06F;
                }
            }
        }

        // ---- the walk: legs always, arms blended in
        float legR = c * 1.15F * w, legL = -c * 1.15F * w;
        float armR = -c * 0.9F * w * rArmSwing, armL = c * 0.9F * w * lArmSwing;
        float sway = Mth.sin(t * 0.021F + ph * 3.0F);
        float stand = sit ? 0.0F : 1.0F;
        if (elder) { // short steps
            legR *= 0.7F;
            legL *= 0.7F;
        }
        r.rLeg.xRot = legR * stand - legTuck;
        r.lLeg.xRot = legL * stand + legTuck * 0.5F;
        r.rLeg.zRot = (legStance + 0.02F) * stand;
        r.lLeg.zRot = -(legStance + 0.02F) * stand;
        if (task == LindholtFolk.Task.IDLE && moving < 0.5F) { // a weight shift on one leg
            if (sway > 0) r.lLeg.xRot -= 0.06F * sway;
            else r.rLeg.xRot -= 0.06F * -sway;
        }
        float walkLean = (elder ? 0.05F : kid ? 0.0F : hunter ? 0.04F : 0.02F) * moving;
        r.body.xRot += bx + walkLean;
        r.body.y += by + breath * 0.18F * (1.0F - moving) + Math.abs(c) * 0.5F * w * (kid ? 1.4F : 1.0F) * stand;
        r.body.x += sway * 0.2F * (1.0F - moving) * stand;
        r.body.zRot = bz + (kid ? Mth.sin(stride) * 0.05F * moving : 0.0F) + sway * 0.012F * (1.0F - moving);
        r.body.yRot = Mth.sin(stride) * 0.1F * moving;

        r.rArm.xRot = Mth.lerp(armBlend, rax, armR);
        r.lArm.xRot = Mth.lerp(armBlend, lax, armL);
        r.rArm.zRot = Mth.lerp(armBlend, raz, 0.06F);
        r.lArm.zRot = Mth.lerp(armBlend, laz, -0.06F);
        r.rFore.xRot = Mth.lerp(armBlend, rfx, -0.15F);
        r.lFore.xRot = Mth.lerp(armBlend, lfx, -0.15F);
        r.rFore.zRot = rfz;
        r.lFore.zRot = lfz;
        if (task == LindholtFolk.Task.MEND) {
            r.rArm.yRot = 0.12F;
            r.lArm.yRot = -0.12F;
        }
        if (task == LindholtFolk.Task.READY && hunter) { // the left hand across to the shaft
            r.lArm.yRot = 0.35F;
        }

        // ---- sitting on a log bench (6 px high): down onto it, knees bent, feet on the ground
        if (sit) {
            float drop = kid ? -1.0F : 6.0F;
            r.body.y += drop;
            r.rLeg.y += drop;
            r.lLeg.y += drop;
            r.rLeg.xRot = r.lLeg.xRot = kid ? -1.45F : -1.05F;
            r.rLeg.yRot = -0.1F;
            r.lLeg.yRot = 0.1F;
            r.rLeg.zRot = 0.0F;
            r.lLeg.zRot = 0.0F;
            if (kid) { // kicks its feet
                r.rLeg.xRot += Mth.sin(t * 0.13F + ph) * 0.16F;
                r.lLeg.xRot += Mth.sin(t * 0.13F + ph + Mth.PI) * 0.16F;
            }
        }

        // ---- the head: turned to whoever it watches, a look about when nobody is near
        float look = Mth.clamp(s.yRot, -55.0F, 55.0F) * Mth.DEG_TO_RAD;
        float pitch = Mth.clamp(s.xRot, -30.0F, 30.0F) * Mth.DEG_TO_RAD;
        float idleW = Mth.clamp(1.0F - Math.abs(s.yRot) / 12.0F, 0.0F, 1.0F) * (task == LindholtFolk.Task.IDLE || sit ? 1.0F : 0.4F);
        float scanRate = kid ? 0.06F : elder ? 0.018F : 0.03F;
        float scan = (Mth.sin(t * scanRate + ph) + 0.4F * Mth.sin(t * scanRate * 0.43F + ph * 2.0F)) * (kid ? 0.55F : 0.4F) * idleW;
        r.head.yRot = look + scan + hy;
        r.head.xRot += pitch * (task == LindholtFolk.Task.IDLE || sit ? 1.0F : 0.4F) + hx - (bx + walkLean) * (task == LindholtFolk.Task.DIG ? 0.0F : 0.6F)
                + Mth.sin(t * 0.017F + ph) * 0.03F * idleW - (elder ? restBodyX * 0.6F : 0.0F);
        r.head.zRot = hz;

        // ---- what they carry, and what hangs and stirs
        if (r.spear != null) {
            float totalR = bx + walkLean + r.rArm.xRot + r.rFore.xRot;
            r.spear.xRot = -spearPitch - totalR;
            r.spear.visible = task != LindholtFolk.Task.DIG;
        }
        if (r.staff != null) { // kept upright, whatever the arm does
            float totalL = restBodyX + bx + walkLean + r.lArm.xRot + r.lFore.xRot;
            r.staff.xRot = -Mth.HALF_PI + 0.08F - totalL + (sit ? 0.0F : Mth.sin(stride) * 0.06F * moving);
            r.staff.zRot = -(r.lArm.zRot + r.lFore.zRot);
        }
        if (r.beard != null) {
            r.beard.xRot += Mth.sin(stride) * 0.05F * moving - bx * 0.5F;
            if (r.beard2 != null) r.beard2.zRot += Mth.sin(t * 0.06F + ph) * 0.04F + Mth.cos(stride) * 0.05F * moving;
            if (r.beard3 != null) r.beard3.zRot += Mth.sin(t * 0.06F + ph - 0.6F) * 0.06F;
        }
        if (r.cape != null) { // swings out behind with the walk, settles over the bench
            r.cape.xRot += -(bx + walkLean) * 0.8F + moving * 0.18F + Mth.sin(t * 0.045F + ph) * 0.02F + (sit ? 0.35F : 0.0F);
            if (r.cape2 != null) r.cape2.xRot += Mth.sin(stride * 2.0F) * 0.06F * moving + Mth.sin(t * 0.05F + ph + 1.0F) * 0.02F;
        }
        if (r.skirt != null) {
            r.skirt.xRot = -bx * 0.8F + (sit ? -0.8F : 0.0F) + Mth.sin(t * 0.04F + ph) * 0.015F;
            r.hem.xRot = (sit ? -0.35F : 0.0F) + Mth.sin(stride) * 0.12F * moving + Mth.sin(t * 0.045F + ph * 2.0F) * 0.02F;
            r.hem.zRot = Mth.cos(stride) * 0.06F * moving;
        }
        if (r.braid != null) {
            r.braid.xRot += Mth.sin(stride - 0.7F) * 0.2F * moving - bx * 0.9F + Mth.sin(t * 0.05F + ph) * 0.02F;
            r.braid2.xRot = Mth.sin(stride - 1.1F) * 0.12F * moving;
            r.braid3.xRot = Mth.sin(stride - 1.5F) * 0.15F * moving;
            r.braid.zRot = Mth.cos(stride) * 0.06F * moving;
        }
        if (r.basket != null) {
            r.basket.xRot = -bx * 0.9F + (sit ? -0.3F : 0.0F);
            r.basket.zRot = Mth.cos(stride) * 0.05F * moving - 0.05F;
        }
        if (r.tuft != null) r.tuft.xRot += Mth.sin(stride * 2.0F) * 0.15F * moving;
    }
}
