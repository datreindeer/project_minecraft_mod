"""The Melee Guild's fighters (capital/CapitalFighter.java, capital/MeleeKind.java), built on the workers' body, faces, painter
and arm IK (gen_capital_workers.py). Writes:
- client/capital/CapitalFighterGeometry.java: one layer per kind and gender (weapons in the hands, the grounded props under "site").
- client/capital/CapitalFighterPoses.java: key frames per gender, kind and slot (0 rest, 1 walk, 2 + MeleeKind.Act) and what each
  slot shows (weapon, tool, dummy, sandbag, bench, hand wrapping).
- textures/entity/capital/melee/<kind>_<m|f>_<n>.png, the spawn egg, the lang lines.
Sparring and drill loops are all 48 ticks and are played on the world's clock, so partners stay in step: B is A half a loop later.
Run: python scripts/gen_capital_melee.py   (add --preview <dir>)
"""
import math
import re
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
import gen_capital_workers as W  # noqa: E402
from box_paint import h, java_method, lerp, shade, write_java, paint  # noqa: E402
from critter_paint import mv, rot_matrix, mm  # noqa: E402

at, ramp, light, cloth, F, BODY, K = W.at, W.ramp, W.light, W.cloth, W.F, W.BODY, W.K
A, TEX, JAVA = W.A, W.TEX, W.JAVA
SKINS = 5
GENDERS = "mf"
ACTS = ("own", "spar_a", "spar_b", "dummy", "drill", "lift", "wrap")  # MeleeKind.Act's order
SHOW_WEAPON, SHOW_TOOL, SHOW_DUMMY, SHOW_LIFT, SHOW_BENCH, SHOW_WRAP = 1, 2, 4, 8, 16, 32
CYCLE = 48

# the guild's own colours: deep red-brown leather, iron, off-white linen; no city blue, no gold
RED = ramp((106, 50, 38))
HIDE = ramp((92, 64, 44))
LINEN = ramp((192, 180, 152))
IRON = ramp((104, 108, 116))
BLADE = ramp((166, 172, 182))
OAK = ramp((150, 112, 70))
STRAW = ramp((180, 152, 88))
SACK = ramp((152, 130, 92))
W.C.update(linen=(190, 178, 150), oxblood=(102, 44, 36), umber=(78, 58, 44), soot=(52, 46, 44), mud=(94, 78, 58), ash=(112, 106, 98))

ALL = {0: {}, 1: {}}
SHOW = {}
MODELS = {}
MISSES = []  # hands asked to reach further than the arm goes: they stop short, still holding what they hold


# ------------------------------------------------------------------------------------------------ kinds

def pal(shirt, trousers, accent, apron="umber", hat="umber"):
    return W.pal(shirt, trousers, apron, hat, accent)


class Kind(W.Job):
    def __init__(self, id, label, build, torso, weapon, palettes, **kw):
        extra = {k: kw.pop(k) for k in list(kw) if k in ("young", "hats", "acts", "bare", "pauldron", "bracer", "mitt", "lines")}
        super().__init__(id, label, palettes, build, {}, [], tool_r="up", tool_l="up", **kw)
        self.torso, self.weapon = torso, weapon
        d = dict(young=False, hats=(), acts=("own",), bare=False, pauldron=None, bracer=None, mitt=False, lines=())
        d.update(extra)
        self.__dict__.update(d)


PLAIN = [pal("linen", "soot", "oxblood"), pal("ash", "umber", "oxblood"), pal("linen", "mud", "umber"),
         pal("mud", "soot", "oxblood"), pal("oxblood", "umber", "soot")]


# ------------------------------------------------------------------------------------------------ geometry: clothes and armour

def bx(m, part, mat, x, y, z, w, hh, d, key):
    m.box(part, mat, x, y, z, w, hh, d, key=key)


def jack(m, g, mat, tassets="redleather", grow=0.0):
    """The torso's outer layer (gambeson, brigandine...), a belt and the skirt of the coat hanging below it."""
    B = BODY[g]
    bw, bh = B["bw"] + 0.5 + grow, B["bh"]
    bx(m, "body", mat, -bw / 2, -bh - 0.25, -2.5, bw, bh - 1.5, 5.0, "jack")
    bx(m, "body", "belt", -bw / 2 - 0.25, -2.0, -2.75, bw + 0.5, 1.5, 5.5, "belt")
    if g == 1:
        bx(m, "body", mat, -2.75, -bh + 2.0, -3.25, 5.5, 2.5, 1.0, "jack_bust")
    if tassets:
        m.part("apron_low", "body", (0, -0.5, 0))
        drop = 4.0 + grow
        bx(m, "apron_low", tassets, -bw / 2, 0, -2.75, bw, drop, 0.5, "tas_f")
        bx(m, "apron_low", tassets, -bw / 2 - 0.25, 0, -2.5, 0.5, drop - 0.5, 5.0, "tas_r")
        bx(m, "apron_low", tassets, bw / 2 - 0.25, 0, -2.5, 0.5, drop - 0.5, 5.0, "tas_l")


def arms(m, g, job):
    B = BODY[g]
    aw = B["aw"]
    for nm in ("right", "left"):
        side = job.pauldron and (nm in job.pauldron[1])
        if side:
            mat = job.pauldron[0]
            bx(m, f"{nm}_arm", mat, -aw / 2 - 0.5, -2.5, -2.5, aw + 1.0, 2.5, 5.0, f"{nm}_pauld")
            bx(m, f"{nm}_arm", mat, -aw / 2 - 0.5 if nm == "right" else aw / 2 - 0.5, 0.0, -2.25, 1.0, 1.5, 4.5, f"{nm}_pauld2")
        if job.bracer:
            fw = aw
            bx(m, f"{nm}_fore", job.bracer, -fw / 2, B["b"] - 4.25, -fw / 2, fw, 3.0, fw, f"{nm}_bracer")


def sheath(m, g, ln=10.0):
    """A sheathed sword on the left hip: scabbard, throat, grip and pommel."""
    x = BODY[g]["bw"] / 2 + 0.5
    m.part("sheath", "body", (x, -1.5, 0.0), (0.45, 0.0, 0.0))
    bx(m, "sheath", "scabbard", 0.0, 0.0, -0.75, 1.0, ln, 1.5, "sh_body")
    bx(m, "sheath", "iron", -0.25, -0.5, -1.0, 1.5, 1.0, 2.0, "sh_throat")
    bx(m, "sheath", "grip", 0.25, -3.0, -0.5, 0.5, 2.5, 1.0, "sh_grip")
    bx(m, "sheath", "iron", 0.0, -4.0, -0.75, 1.0, 1.0, 1.5, "sh_pommel")


# ------------------------------------------------------------------------------------------------ geometry: weapons
# the hand at the origin, -y toward the point; blades are thin in x and broad in z (the edge leads a forward cut)

def hilted(m, part, tag, blade, wide, grip=2.5, guard=4.0, mat="edge", gmat="iron"):
    bx(m, part, "grip", -0.5, -0.5, -0.5, 1.0, grip, 1.0, tag + "_grip")
    bx(m, part, gmat, -1.0, grip - 0.5, -1.0, 2.0, 1.5, 2.0, tag + "_pommel")
    bx(m, part, gmat, -0.75, -1.5, -guard / 2, 1.5, 1.0, guard, tag + "_guard")
    bx(m, part, mat, -0.25, -1.5 - blade, -wide / 2, 0.5, blade, wide, tag + "_blade")
    bx(m, part, mat, -0.25, -3.0 - blade, -wide / 4, 0.5, 1.5, wide / 2, tag + "_tip")


def sub(m, parent, name):
    m.part(name, parent, (0, 0, 0))
    return name


def w_longsword(m):
    hilted(m, sub(m, "tool_r", "tool_r_w"), "sw", 11.0, 2.0)


def w_wooden(m):
    hilted(m, sub(m, "tool_r", "tool_r_w"), "wd", 10.0, 2.0, guard=4.0, mat="waster", gmat="waster_dk")


def w_duel(m):
    p = sub(m, "tool_r", "tool_r_w")
    hilted(m, p, "rp", 13.0, 1.0, guard=4.0)
    bx(m, p, "iron", -1.25, -1.0, -1.25, 2.5, 1.0, 2.5, "rp_cup")
    bx(m, p, "iron", -0.25, -0.5, -2.0, 0.5, 3.0, 0.5, "rp_bow")
    hilted(m, sub(m, "tool_l", "tool_l_w"), "dg", 5.0, 1.5, grip=2.0, guard=4.0)


def w_shield(m):
    p = sub(m, "tool_r", "tool_r_w")
    hilted(m, p, "sw", 9.0, 2.0)
    s = sub(m, "tool_l", "tool_l_w")
    # a heater shield held by its grip: rim, boards faced with red leather, an iron boss; 17 tall
    for i, (y, w, hh) in enumerate(((-6.0, 10.0, 8.0), (2.0, 9.0, 4.0), (6.0, 7.0, 2.0), (8.0, 5.0, 2.0), (10.0, 3.0, 1.0))):
        bx(m, s, "shield", -w / 2, y, -2.5, w, hh, 1.0, f"shield{i}")
    bx(m, s, "iron", -1.5, -2.5, -3.5, 3.0, 3.0, 1.0, "boss")
    bx(m, s, "grip", -0.5, -0.5, -1.5, 1.0, 1.0, 2.0, "shield_grip")


def w_great(m):
    p = sub(m, "tool_r", "tool_r_w")
    hilted(m, p, "gs", 16.0, 2.5, grip=5.0, guard=7.0)
    bx(m, p, "iron", -0.5, -5.0, -2.25, 1.0, 1.0, 4.5, "gs_lugs")
    bx(m, p, "grip", -0.5, -4.0, -0.75, 1.0, 2.5, 1.5, "gs_ricasso")


def w_axe(m):
    p = sub(m, "tool_r", "tool_r_w")
    bx(m, p, "haft", -0.5, -12.0, -0.5, 1.0, 17.0, 1.0, "ax_haft")
    bx(m, p, "grip", -0.75, -1.0, -0.75, 1.5, 3.0, 1.5, "ax_wrap")
    bx(m, p, "iron", -0.75, -12.5, -2.0, 1.5, 3.5, 3.0, "ax_eye")
    bx(m, p, "iron", -0.5, -12.5, -4.0, 1.0, 4.0, 2.0, "ax_cheek")
    bx(m, p, "edge", -0.25, -13.5, -5.5, 0.5, 6.0, 1.5, "ax_edge")
    bx(m, p, "iron", -0.5, -11.5, 1.0, 1.0, 1.5, 1.5, "ax_poll")
    bx(m, p, "iron", -0.75, 4.5, -0.75, 1.5, 1.0, 1.5, "ax_foot")


def w_spear(m):
    p = sub(m, "tool_r", "tool_r_w")
    bx(m, p, "haft", -0.5, -18.0, -0.5, 1.0, 29.0, 1.0, "sp_haft")
    bx(m, p, "iron", -0.75, 11.0, -0.75, 1.5, 1.0, 1.5, "sp_butt")
    bx(m, p, "iron", -0.75, -19.0, -0.75, 1.5, 2.0, 1.5, "sp_socket")
    bx(m, p, "redleather", -0.75, -17.0, -0.75, 1.5, 1.5, 1.5, "sp_wrap")
    bx(m, p, "edge", -0.25, -22.0, -1.25, 0.5, 3.0, 2.5, "sp_leaf")
    bx(m, p, "edge", -0.25, -24.0, -0.5, 0.5, 2.0, 1.0, "sp_point")


WEAPONS = dict(longsword=w_longsword, wooden=w_wooden, duel=w_duel, shield=w_shield, great=w_great, axe=w_axe, spear=w_spear, none=None)


def tip_below(m, part):
    """How far the part's boxes reach from the hand: (toward the point, toward the pommel)."""
    boxes = [c["box"] for p in m.parts if p["name"] == part for c in p["cubes"]]
    return -min(b[1] for b in boxes), max(b[1] + b[4] for b in boxes)


# ------------------------------------------------------------------------------------------------ geometry: the grounded props

def prop(m, name):
    if "site" not in m.by:
        W.site(m)
    m.part(name, "site", (0, 0, 0))
    return name


def ub(m, part, mat, x, base, z, w, hh, d, key):
    W.ub(m, mat, x, base, z, w, hh, d, key, part)


def dummy(m, z):
    """A straw man on a post set in a cross of timbers; its chest's face is at z + 3.5."""
    p = prop(m, "site_dummy")
    ub(m, p, "dwood", -7, 0, z - 1.5, 14, 1.5, 3, "du_foot_a")
    ub(m, p, "dwood", -1.5, 0, z - 7, 3, 1.5, 14, "du_foot_b")
    ub(m, p, "wood", -1.5, 1.5, z - 1.5, 3, 12.5, 3, "du_post")
    ub(m, p, "straw_body", -4, 10, z - 3.5, 8, 12, 7, "du_chest")
    ub(m, p, "rope", -4.25, 12, z - 3.75, 8.5, 1, 7.5, "du_cord_a")
    ub(m, p, "rope", -4.25, 18.5, z - 3.75, 8.5, 1, 7.5, "du_cord_b")
    ub(m, p, "wood", -9, 18, z - 1, 18, 2, 2, "du_arms")
    ub(m, p, "straw_body", -2.5, 22, z - 2.5, 5, 5, 5, "du_head")
    ub(m, p, "rope", -2.75, 22.5, z - 2.75, 5.5, 1, 5.5, "du_neck")
    ub(m, p, "straw", -4.5, 9, z - 3, 1.5, 2, 6, "du_tuft_r")
    ub(m, p, "straw", 3, 9, z - 3, 1.5, 2, 6, "du_tuft_l")


def weights(m, g):
    """What lies beside the one lifting: a second sandbag and two stone weights with iron rings."""
    p = prop(m, "site_lift")
    ub(m, p, "sandbag", 9, 0, -8, 7, 5, 6, "wt_sack")
    ub(m, p, "rope", 11.5, 5, -6, 2, 1, 2, "wt_neck")
    ub(m, p, "stone", -15, 0, -7, 6, 5, 6, "wt_stone_a")
    ub(m, p, "iron", -13, 5, -4.5, 2, 1.5, 1, "wt_ring_a")
    ub(m, p, "stone", -14, 0, 1, 5, 4, 5, "wt_stone_b")
    ub(m, p, "iron", -12.5, 4, 3, 2, 1.5, 1, "wt_ring_b")


def sandbag(m):
    m.part("aux_lift", "aux", (0, 0, 0))
    bx(m, "aux_lift", "sandbag", -4.0, -2.5, -3.0, 8.0, 5.0, 6.0, "bag")
    bx(m, "aux_lift", "rope", -1.0, -4.0, -1.0, 2.0, 1.5, 2.0, "bag_neck")


def grindstone(m, g):
    p = prop(m, "site_own")
    for x, tag in ((-3.5, "r"), (2.5, "l")):
        ub(m, p, "dwood", x, 0, -14, 1, 1.5, 13, "gr_foot" + tag)
        ub(m, p, "dwood", x, 1.5, -8.5, 1, 8.5, 2, "gr_post" + tag)
    for i, (y, hh, d) in enumerate(((3, 1, 5), (4, 1, 8), (5, 2, 10), (7, 3, 11), (10, 2, 10), (12, 1, 8), (13, 1, 5))):
        ub(m, p, "wheel", -1.5, y, -7.5 - d / 2, 3, hh, d, f"gr_wheel{i}")
    ub(m, p, "iron", -4.5, 8, -8, 9, 1, 1, "gr_axle")
    ub(m, p, "iron", 4.5, 5, -8, 1, 4, 1, "gr_crank")
    ub(m, p, "wood", 4.5, 4.5, -8.25, 2.5, 1.5, 1.5, "gr_handle")
    ub(m, p, "bucket", -2.5, 0, -10.5, 5, 2.5, 6, "gr_trough")


def table(m, tag):
    p = prop(m, "site_own")
    W.table(m, -10, 10, -15, -5, 14.0, tag, part=p)
    return p


def bench_quartermaster(m, g):
    p = table(m, "qm")
    ub(m, p, "page", -4, 14, -11, 8, 0.5, 5, "qm_ledger")
    ub(m, p, "redleather", -4.5, 13.9, -11.5, 9, 0.5, 6, "qm_cover")
    ub(m, p, "crate", 6, 14, -13, 4, 4, 4, "qm_box")
    ub(m, p, "iron", -9, 14, -13, 4, 3, 4, "qm_helm")
    ub(m, p, "ink", -6.5, 14, -8, 1.5, 1.5, 1.5, "qm_ink")
    ub(m, p, "crate", 11, 0, -10, 6, 7, 6, "qm_crate")
    for i in range(3):
        ub(m, p, "haft", 12 + i * 1.8, 7, -7.5, 1, 11 - i, 1, f"qm_haft{i}")


def bench_surgeon(m, g):
    p = table(m, "sg")
    ub(m, p, "linen", -9, 14, -14, 7, 0.5, 8, "sg_cloth")
    ub(m, p, "iron", -8, 14.5, -12, 0.5, 0.5, 5, "sg_knife")
    ub(m, p, "iron", -6, 14.5, -11, 0.5, 0.5, 4, "sg_probe")
    ub(m, p, "bucket", 4, 14, -13, 5, 3, 5, "sg_basin")
    ub(m, p, "linen", 5, 14, -8, 2, 2, 2.5, "sg_roll_a")
    ub(m, p, "linen", 7.5, 14, -8, 2, 2, 2.5, "sg_roll_b")
    ub(m, p, "glass", -1.5, 14, -14, 2, 3.5, 2, "sg_bottle")
    ub(m, p, "herb", 1, 14, -14, 2, 1.5, 3, "sg_herb")


# ------------------------------------------------------------------------------------------------ builders

def common(m, g, kind, torso, tassets="redleather", grow=0.0):
    jack(m, g, torso, tassets, grow)
    arms(m, g, BY[kind])


def b_guildmaster(m, g):
    common(m, g, "guildmaster", "brigandine", grow=0.5)
    B = BODY[g]
    # a worn half-cloak off the left shoulder and a heavy collar
    bx(m, "body", "mantle", -B["bw"] / 2 - 0.75, -B["bh"] - 0.5, -2.75, B["bw"] + 1.5, 2.0, 5.75, "collar")
    m.part("cloak", "body", (2.0, -B["bh"] + 1.0, 3.0), (0.07, 0.0, 0.0))
    bx(m, "cloak", "mantle", -2.5, 0, 0, 7.0, 15.0, 0.75, "cloak")
    # two fingers gone from the left hand: a short palm and two stubby fingers where there were four
    hand = m.by["left_hand"]
    hand["cubes"] = []
    hw = B["aw"] - 1.0
    bx(m, "left_hand", "hand", -hw / 2, -0.5, -hw / 2, hw, 1.5, hw, "left_hand")
    bx(m, "left_hand", "finger", -hw / 2, 1.0, -hw / 2, 1.0, 2.5, 1.0, "finger_a")
    bx(m, "left_hand", "finger", hw / 2 - 1.0, 1.0, -hw / 2, 1.0, 2.0, 1.0, "finger_b")
    bx(m, "left_hand", "finger", -hw / 2 + 1.0, 1.0, -hw / 2, hw - 2.0, 0.5, 1.0, "finger_stump")
    sheath(m, g, 9.0)
    w_great(m)


def b_instructor(m, g):
    common(m, g, "instructor", "gambeson")
    sheath(m, g)
    w_wooden(m)
    bx(m, "body", "rope", -BODY[g]["bw"] / 2 - 1.0, -2.5, -2.0, 1.0, 3.0, 4.0, "coil")


def b_duelist(m, g):
    common(m, g, "duelist", "doublet", tassets="doublet")
    W.hat_bandana(m)
    w_duel(m)


def b_shield(m, g):
    common(m, g, "shield_veteran", "mail", tassets="mail")
    B = BODY[g]
    bx(m, "head", "hat_iron", -4.5, -9.25, -4.5, 9.0, 3.0, 9.0, "helm")
    bx(m, "head", "hat_iron", -3.0, -10.25, -3.0, 6.0, 1.0, 6.0, "helm_top")
    bx(m, "head", "hat_iron", -0.5, -6.5, -4.75, 1.0, 3.0, 0.5, "helm_nasal")
    bx(m, "body", "redleather", -B["bw"] / 2 - 0.5, -B["bh"] + 4.0, -2.75, B["bw"] + 1.0, 1.0, 5.5, "strap")
    w_shield(m)


def b_great(m, g):
    common(m, g, "two_hander", "gambeson", grow=0.25)
    bx(m, "body", "plate", -3.5, -BODY[g]["bh"] + 0.5, -3.0 if g == 0 else -3.5, 7.0, 4.5, 0.5, "gorget")
    w_great(m)


def b_axe(m, g):
    common(m, g, "axe_fighter", "hide_jerkin", tassets="redleather")
    bx(m, "body", "fur", -BODY[g]["bw"] / 2 - 0.75, -BODY[g]["bh"] - 0.5, -2.75, BODY[g]["bw"] + 1.5, 2.5, 5.75, "fur_collar")
    w_axe(m)


def b_spear(m, g):
    common(m, g, "drillmaster", "gambeson")
    sheath(m, g, 7.0)
    W.hat_cap(m, "hat_iron", rise=1.0)
    bx(m, "head", "hat_iron", -5.5, -7.25, -5.5, 11.0, 0.5, 11.0, "kettle_brim")
    w_spear(m)


def b_brawler(m, g):
    common(m, g, "brawler", "wrap_vest", tassets=None)
    W.hat_band(m)
    sandbag(m)
    weights(m, g)


def b_recruit(m, g):
    common(m, g, "recruit", "padded", tassets="padded", grow=1.0)
    B = BODY[g]
    for nm in ("right", "left"):  # sleeves a size too big, turned back at the wrist
        fw = B["aw"]
        bx(m, f"{nm}_fore", "padded", -fw / 2, B["b"] - 3.0, -fw / 2, fw, 2.0, fw, f"{nm}_cuff")
    bx(m, "body", "padded", -3.5, -B["bh"] - 1.25, 1.0, 7.0, 1.5, 1.5, "collar")
    w_wooden(m)
    sandbag(m)
    weights(m, g)
    sh = sub(m, "left_fore", "wrapping")
    bx(m, sh, "bandage", -2.0, 1.0, -2.0, 4.0, 3.5, 4.0, "wrapping")
    o = sub(m, "tool_r", "tool_r_o")
    bx(m, o, "linen", -1.0, -1.0, -1.0, 2.0, 2.0, 2.0, "roll")


def b_armourer(m, g):
    common(m, g, "armourer", "hide_jerkin", tassets=None)
    W.apron(m, g, drop=6.0, top=2.0)
    for c in [c for p in m.parts if p["name"] == "body" for c in p["cubes"] if c["key"] == "apron"]:
        c["box"] = (*c["box"][:2], -3.25, *c["box"][3:])
    W.hat_bandana(m)
    bx(m, "body", "iron", -BODY[g]["bw"] / 2 - 0.75, -2.0, -1.0, 0.75, 5.0, 0.75, "tongs_a")
    bx(m, "body", "iron", -BODY[g]["bw"] / 2 - 0.75, -2.0, 0.25, 0.75, 5.0, 0.75, "tongs_b")
    hilted(m, sub(m, "tool_r", "tool_r_o"), "work", 11.0, 2.0)
    grindstone(m, g)


def b_quartermaster(m, g):
    common(m, g, "quartermaster", "hide_jerkin", tassets="doublet")
    W.hat_cap(m, "hat", rise=1.0)
    bx(m, "body", "iron", -3.5, -0.5, -3.25, 1.0, 1.0, 0.5, "key_ring")
    bx(m, "body", "iron", -3.5, 0.5, -3.25, 0.5, 2.5, 0.5, "key_a")
    bx(m, "body", "iron", -2.75, 0.5, -3.25, 0.5, 2.0, 0.5, "key_b")
    o = sub(m, "tool_r", "tool_r_o")
    bx(m, o, "linen", -0.25, -5.0, -0.25, 0.5, 6.0, 0.5, "quill")
    bx(m, o, "linen", -0.25, -5.0, 0.25, 0.5, 3.0, 1.0, "vane")
    bench_quartermaster(m, g)


def b_surgeon(m, g):
    common(m, g, "surgeon", "doublet", tassets=None)
    W.apron(m, g, drop=6.0, top=3.0)
    for c in [c for p in m.parts if p["name"] == "body" for c in p["cubes"] if c["key"] == "apron"]:
        c["box"] = (*c["box"][:2], -3.25, *c["box"][3:])
    W.hat_kerchief(m)
    B = BODY[g]
    bx(m, "body", "redleather", B["bw"] / 2, -3.0, -2.0, 2.0, 4.5, 4.0, "satchel")
    o = sub(m, "tool_r", "tool_r_o")
    bx(m, o, "linen", -1.0, -1.0, -1.25, 2.0, 2.0, 2.5, "roll")
    o = sub(m, "tool_l", "tool_l_o")
    bx(m, o, "linen", -0.5, -0.5, -1.0, 1.0, 1.0, 2.0, "tail")
    bench_surgeon(m, g)


def K_(*a, **k):
    return Kind(*a, **k)


KINDS = [
    K_("guildmaster", "Guildmaster", b_guildmaster, "brigandine", "great",
       [pal("umber", "soot", "oxblood"), pal("soot", "umber", "oxblood")], rolled=False, gloves=False,
       pauldron=("plate", ("right", "left")), bracer="redleather",
       lines=("The guild takes no recruits while the Capital is closed. Come back when the gates open, and we'll see how you stand.",
              "Two fingers I left on a field you've never heard of. The guild takes nobody new until the city opens again.")),
    K_("instructor", "Weapon Instructor", b_instructor, "gambeson", "wooden", PLAIN, bracer="redleather",
       pauldron=("redleather", ("left",)),
       lines=("Feet first, blade second. I'd show you, but the guild's rolls are shut with the gates.",
              "Again! Not you. You aren't on my list until the Capital opens.")),
    K_("duelist", "Duelist", b_duelist, "doublet", "duel", PLAIN, gloves=True, hats=(1, 3),
       lines=("A short step and a long arm. Most fights are decided there.",
              "I'd cross blades with you, but only guild members fight in this yard.")),
    K_("shield_veteran", "Shield Veteran", b_shield, "mail", "shield", PLAIN, hats=(0, 2, 3), bracer="redleather",
       pauldron=("plate", ("left",)),
       lines=("The shield wins nothing. It only keeps you alive until something else does.",
              "Held a gate with this one. Not this gate; this one holds itself.")),
    K_("two_hander", "Greatsword Fighter", b_great, "gambeson", "great", PLAIN, gloves=True, pauldron=("plate", ("right", "left")),
       bracer="redleather",
       lines=("Let the weight do the work. Fight it and you're spent in a minute.", "Give me room. This swings further than you think.")),
    K_("axe_fighter", "Axe Fighter", b_axe, "hide_jerkin", "axe", PLAIN, rolled=True, bracer="redleather",
       pauldron=("redleather", ("right",)),
       lines=("Hook the shield, then cut. Simple things work.", "The post has taken a thousand of these. Still standing, stubborn thing.")),
    K_("drillmaster", "Spear Drillmaster", b_spear, "gambeson", "spear", PLAIN, hats=(0, 1, 2, 4), bracer="redleather",
       pauldron=("plate", ("left",)),
       lines=("One line, one thrust, one breath. A spear alone is a stick.", "Step out of the line, friend. You're not in it yet.")),
    K_("brawler", "Brawler", b_brawler, "wrap_vest", "none", PLAIN, rolled=True, bare=True, mitt=True, hats=(2,),
       lines=("No blade? Good. Then you learn where your feet are.", "Lift it, set it down, lift it. That's most of the art.")),
    K_("recruit", "Recruit", b_recruit, "padded", "wooden", PLAIN, young=True,
       lines=("I got in the week before the gates shut. Lucky, they say. My arms say otherwise.",
              "The jacket was somebody else's. I'm meant to grow into it.")),
    K_("armourer", "Guild Armourer", b_armourer, "hide_jerkin", "none", PLAIN, rolled=True, gloves=True, soot=1.0,
       hats=(0, 1, 3), apron_stain=True, apron_cloth=True,
       lines=("Every notch in these tells me who parries with the edge.", "No orders from outside the guild while the city is closed.")),
    K_("quartermaster", "Guild Quartermaster", b_quartermaster, "hide_jerkin", "none", PLAIN, glasses=True, hats=(0, 2, 4),
       lines=("Forty-one practice blades, thirty-nine returned. I'll find the others.",
              "Nothing leaves the stores for strangers, least of all now.")),
    K_("surgeon", "Field Surgeon", b_surgeon, "doublet", "none", PLAIN, rolled=True, hats=(0, 1, 2, 3, 4), apron_stain=True,
       lines=("Bruises, mostly. Wooden swords are kinder than they feel.", "Keep it clean and keep it bound. That saves more than any blade.")),
]
BY = {k.id: k for k in KINDS}
INDEX = {k.id: i for i, k in enumerate(KINDS)}
for k_ in KINDS:
    W.JOB_INDEX[k_.id] = 100 + INDEX[k_.id]  # W.variant seeds faces from it
for ids, acts in ((("shield_veteran", "duelist"), ("spar_a", "spar_b")), (("brawler",), ("spar_a", "spar_b", "lift")),
                  (("two_hander", "axe_fighter"), ("spar_a", "spar_b", "dummy")), (("drillmaster",), ("drill",)),
                  (("recruit",), ("spar_a", "spar_b", "dummy", "drill", "lift", "wrap"))):
    for i_ in ids:
        BY[i_].acts = ("own",) + acts


# ------------------------------------------------------------------------------------------------ painting

def variant(kind, g, n):
    S = W.variant(kind, g, n)
    i = INDEX[kind.id]
    S.expr = ("focus", "smirk", "content", "grin", "smile")[(n + i + g) % 5]
    S.skirt = False
    S.hat_on = n in kind.hats
    S.boots = W.C["dbrown"] if n % 2 == 0 else (58, 46, 40)
    S.cut, S.scar = (n + i) % 3 == 0 and not kind.young, False  # the workers' scar runs over an eye: ours do not
    if kind.young:
        S.age, S.beard, S.stache, S.stubble, S.cut = 0, "none", False, False, False
        S.expr = ("grin", "focus", "smile", "focus", "grin")[n]
        S.freckles = n in (1, 3)
        S.hair = W.HAIRS[("brown", "blond", "ginger", "black", "chestnut")[(n + g) % 5]]
        S.hairr = S.greyr = ramp(S.hair, 5)
    if kind.id == "guildmaster":
        S.age, S.cut = 2, True
        S.hair = W.HAIRS[("grey", "grey", "ash", "white", "grey")[n]]
        S.hairr = S.greyr = ramp(S.hair, 5)
        S.expr = ("focus", "smirk", "focus", "content", "smirk")[n]
        if g == 1:
            S.hair_style = ("tail", "short", "bun", "tail", "short")[n]
        else:
            S.hair_style = ("cropped", "tail", "short", "bald", "cropped")[n]
            S.beard = "full" if n != 2 else "short"
        S.fringe, S.sb, S.side, S.back = {"braid": (2, 8, 7, 12), "tail": (2, 6, 5, 9), "short": (3, 7, 6, 9), "bun": (2, 6, 6, 8),
                                          "cropped": (2, 4, 3, 6), "bald": (0, 0, 0, 0)}[S.hair_style]
    return S


def make_painter(S):
    base = W.make_painter(S)
    kind = S.job

    def worn(r, v, q, salt, scuff=0.07):
        if h(q.i, q.j, salt) < scuff:
            v += 0.22
        elif h(q.i, q.j, salt + 1) < scuff:
            v -= 0.2
        return at(r, v)

    def colour(mat, q):
        f = light(q, 0.8)
        fc = q.face
        side = fc not in ("top", "bottom")
        edge = side and (q.i == 0 or q.i == q.fw - 1)
        low = side and q.j == q.fh - 1
        if mat == "face":
            px = base(mat, q)
            if fc == "front":
                scar = lerp(S.sk(), (214, 150, 138), 0.55)
                if S.cut and (q.i, q.j) in ((2, 8), (3, 9), (3, 10), (4, 11)):  # down the cheek, under the eye
                    return scar
                if kind.id == "guildmaster" and (q.i, q.j) in ((11, 3), (12, 2), (12, 3), (12, 9), (11, 10), (11, 11), (10, 13), (10, 14)):
                    return scar  # a split brow and an old cut from cheek to chin
            return px
        if mat == "beard" and q.key == "beard" and S.beard != "full":
            return None
        if mat in ("arm", "fore") and kind.bare:
            skin = shade(S.sk(-0.02), light(q, 0.85))
            if mat == "fore" and q.y > BODY[S.gender]["b"] - 3.0:
                return at(LINEN, 0.35 + 0.4 * f - (0.2 if q.j % 2 else 0))  # wrapped wrists
            if h(q.i, q.j, 91) < 0.03:
                return shade(skin, 0.86)
            return skin
        if mat == "hand" and kind.mitt:
            if q.j % 2 == 0:
                return at(LINEN, 0.4 + 0.35 * f)
            return shade(S.sk(), light(q, 0.85))
        if mat == "hand" and kind.id == "guildmaster" and q.key == "left_hand" and q.face != "bottom" and 0.0 <= q.y < 0.6:
            return at(LINEN, 0.45 + 0.35 * f)  # a strap round the maimed palm
        if mat == "finger":
            if q.key == "finger_stump":
                return lerp(S.sk(), (226, 188, 176), 0.8)  # the healed stumps
            return shade(S.sk(-0.18 if low or fc == "bottom" else -0.02), light(q, 0.85))
        if mat in ("gambeson", "padded"):
            r = LINEN if mat == "padded" else (HIDE if S.idx % 2 else RED)
            v = 0.35 + 0.35 * f + (0.0 if mat != "padded" else -0.06)
            if side and q.i % 3 == 0:
                v -= 0.2  # the quilting
            elif side and q.i % 3 == 1:
                v += 0.08
            if low or (side and q.j == 0):
                return at(HIDE, 0.2 + 0.25 * f)
            if mat == "padded" and q.key == "jack" and fc == "front" and 9 <= q.i <= 13 and 8 <= q.j <= 12:
                return at(SACK, 0.35 + (0.25 if q.i in (9, 13) or q.j in (8, 12) else 0.1))  # a patch
            if mat == "gambeson" and q.key == "jack" and fc == "front" and abs(q.x) < 0.5:
                return at(IRON, 0.6) if q.j % 4 == 1 else at(HIDE, 0.1)
            return worn(r, v, q, 101)
        if mat == "brigandine":
            if low or edge:
                return at(HIDE, 0.3 * f)
            if side and q.i % 4 == 2 and q.j % 4 == 1:
                return at(IRON, 0.8)  # rivet heads
            if side and q.j % 4 == 3:
                return at(RED, 0.12 + 0.15 * f)  # plate lines under the leather
            return worn(RED, 0.3 + 0.3 * f, q, 103)
        if mat == "doublet":
            r = RED if S.idx % 2 == 0 else HIDE
            if low:
                return at(r, 0.15)
            if q.key in ("jack",) and fc == "front" and abs(q.x) < 1.0:
                return at(LINEN, 0.55 + 0.2 * f) if (q.i + q.j) % 3 else at(HIDE, 0.1)  # laced over the shirt
            if side and q.i % 5 == 2:
                return at(r, 0.2 + 0.25 * f)
            return worn(r, 0.35 + 0.35 * f, q, 105, 0.05)
        if mat == "hide_jerkin":
            if fc == "front" and abs(q.x) < 1.0 and q.key == "jack":
                return cloth(S.shirt, q)
            if low or edge:
                return at(HIDE, 0.12 + 0.2 * f)
            return worn(HIDE, 0.38 + 0.35 * f, q, 107, 0.1)
        if mat == "wrap_vest":
            if q.key in ("jack", "jack_bust") and fc == "front" and abs(q.x) < 1.6 and q.j < 7 and S.gender == 0 and q.key == "jack":
                return shade(S.sk(-0.06), f)
            if side and (q.j + q.i // 3) % 4 == 0:
                return at(LINEN, 0.25 + 0.25 * f)
            return worn(LINEN, 0.45 + 0.3 * f, q, 109)
        if mat == "mail":
            if low:
                return at(RED, 0.3)
            v = 0.2 + 0.35 * f + (0.28 if (q.i + q.j) % 2 == 0 else -0.05)
            return worn(IRON, v, q, 111, 0.03)
        if mat in ("plate", "hat_iron"):
            if mat == "hat_iron" and not S.hat_on:
                return None
            v = 0.42 + 0.36 * f
            if side and q.j == 0:
                v += 0.26
            if low or edge:
                v -= 0.22
            if side and q.i % 4 == 1 and q.j == 1:
                v = 0.9
            if h(q.i, q.j, 113) < 0.05:
                return (112, 78, 60) if q.j > q.fh // 2 else at(IRON, v - 0.2)  # a spot of rust, a dent
            return worn(IRON, v, q, 114, 0.05)
        if mat == "redleather":
            if low or (side and q.j == 0 and q.fh > 3):
                return at(HIDE, 0.15 + 0.2 * f)
            if side and q.i % 3 == 0 and q.key.startswith("tas"):
                return at(RED, 0.08)  # the strips of the skirt
            if side and q.j == 1 and q.i % 3 == 1:
                return at(IRON, 0.65)
            return worn(RED, 0.33 + 0.35 * f, q, 115, 0.08)
        if mat == "mantle":
            if low and q.key == "cloak":
                return at(RED, 0.1) if h(q.i, 0, 117) < 0.6 else None  # a frayed hem
            return cloth(shade((84, 36, 32), 1.0), q, lo=0.7)
        if mat == "fur":
            return at(ramp((104, 90, 76)), 0.25 + 0.4 * f + (0.25 if h(q.i, q.j, 119) > 0.7 else 0) - (0.15 if q.i % 2 else 0))
        if mat == "belt":
            if fc == "front" and abs(q.x) < 1.0:
                return at(IRON, 0.75 if abs(q.x) > 0.5 or q.j != 1 else 0.3)
            return at(HIDE, 0.1 + 0.3 * f + (0.1 if q.j == 0 else 0))
        if mat == "scabbard":
            if side and q.j >= q.fh - 3:
                return at(IRON, 0.4 + 0.3 * f)
            return at(RED, 0.15 + 0.3 * f + (0.15 if q.i == 0 else 0))
        if mat == "grip":
            return at(HIDE, 0.12 + 0.3 * f + (0.2 if q.j % 2 == 0 else 0))
        if mat == "edge":  # bright edges, a darker flat with a fuller down the middle, a nick here and there
            if fc in ("left", "right") and q.fw >= 3:
                if q.i in (0, q.fw - 1):
                    return at(BLADE, 0.98 if h(q.i, q.j, 121) > 0.06 else 0.45)
                mid = q.i in ((q.fw - 1) // 2, q.fw // 2)
                return at(BLADE, 0.32 if mid else 0.55)
            if fc in ("left", "right"):
                return at(BLADE, 0.8 if q.i == 0 else 0.45)
            return at(BLADE, 0.85)
        if mat in ("waster", "waster_dk"):
            v = (0.5 if mat == "waster" else 0.25) + 0.25 * f
            if fc in ("left", "right") and q.i == 0:
                v += 0.22
            if fc in ("left", "right") and q.i == q.fw - 1:
                v -= 0.2
            if h(q.i, q.j, 123) < 0.12:
                v -= 0.22  # dents from practice
            return at(OAK, v)
        if mat == "haft":
            return at(OAK, 0.2 + 0.3 * f + (0.2 if q.i == 0 else 0) - (0.15 if h(q.i, q.j // 4, 125) > 0.8 else 0))
        if mat == "shield":
            front = fc in ("front", "back")
            if not front:
                return at(IRON, 0.3 + 0.4 * f)
            x0, w = q.box[0], q.box[3]
            if q.x < x0 + 0.9 or q.x > x0 + w - 0.9 or q.y < -5.1 or q.y > 10.1:
                return at(IRON, 0.65 if (q.i + q.j) % 5 else 0.9)  # the rim
            if fc == "back":
                return at(OAK, 0.25 + (0.15 if q.i % 4 == 0 else 0))
            if -0.6 + q.y * 0.55 < q.x < 1.4 + q.y * 0.55 and -4 < q.y < 7:
                return worn(LINEN, 0.55, q, 127, 0.12)  # one painted bend, worn
            if h(q.i // 3, q.j, 129) > 0.9:
                return at(OAK, 0.4)  # a cut through to the wood
            return worn(RED, 0.5, q, 131, 0.09)
        if mat == "bandage":
            return at(LINEN, 0.5 + 0.35 * f - (0.2 if (q.j + q.i // 2) % 3 == 0 else 0))
        if mat == "straw_body":
            v = 0.4 + 0.3 * f + (0.18 if (q.i * 3 + q.j // 2) % 4 == 0 else -0.05)
            if h(q.i // 2, q.j, 133) > 0.88:
                return at(STRAW, 0.9)  # straw through the cuts
            if side and (q.i + q.j) % 11 == 0 and 4 < q.j < q.fh - 4:
                return at(SACK, 0.1)
            return at(SACK, v)
        if mat == "sandbag":
            if side and q.i == q.fw // 2:
                return at(SACK, 0.15)  # the seam
            return worn(SACK, 0.38 + 0.38 * f + (0.07 if (q.i + q.j) % 2 else 0), q, 135)
        if mat == "wheel":
            if fc in ("left", "right"):  # round the axle: an iron hub, tool rings in the stone, a dark worn rim
                r = math.hypot(q.Y - 15.5, q.Z + 7.5)
                if r < 1.3:
                    return at(IRON, 0.55)
                return at(W.STONE, 0.3 if r > 4.8 else 0.72 if 2.6 < r < 3.5 else 0.52 - (0.18 if h(q.i, q.j, 137) > 0.85 else 0))
            return at(W.STONE, 0.55 + 0.3 * f)
        return base(mat, q)

    return colour


# ------------------------------------------------------------------------------------------------ key frames
# body space: origin at the hips, y down, -z front, right hand x < 0. Everything is written for the male and pre-scaled so that
# the workers' IK (which pulls the female's targets in by 0.96) puts the hands where they are asked.

class Rig:
    def __init__(self, g, m, kind):
        self.g, self.kind = g, kind
        B = BODY[g]
        self.L = B["l"]
        self.hang_r, self.hang_l = (-(B["bw"] / 2 + B["aw"] / 2 + 0.5), -1.2, 0.0), (B["bw"] / 2 + B["aw"] / 2 + 0.5, -1.2, 0.0)
        names = [p["name"] for p in m.parts]
        self.tip, self.butt = tip_below(m, "tool_r_w") if "tool_r_w" in names else (0.0, 0.0)

    def local(self, P, lean=0.0, dy=0.0, yaw=0.0):
        """A model point (ground y 24, forward -z) in body space."""
        rel = (P[0], P[1] - (24 - self.L + dy), P[2])
        return tuple(mv(W.transpose(rot_matrix(lean, yaw, 0.0)), rel))

    def aim(self, P, grip, lean=0.0, dy=0.0, yaw=0.0):
        """(hand, pitch, roll) that lay the weapon through the model point P, held as near `grip` as the weapon is long."""
        P = np.array(self.local(P, lean, dy, yaw))
        v = P - np.array(grip, float)
        d = float(np.linalg.norm(v))
        u = v / d
        d = min(d, self.tip - 0.5)
        return tuple(float(x) for x in P - u * d), math.asin(max(-1.0, min(1.0, -u[2]))), math.atan2(u[0], -u[1])


def along(rh, pitch, k, roll=0.0, side=1.2):
    """A point k px along the weapon from the right hand: where the left hand takes hold of it."""
    p = W.up(rh, pitch, k, roll)
    return (p[0] + side, p[1], p[2])


def idle(rig, n_lean, free_wipe=True):
    """Rest: leaning on the weapon, wiping the sweat from the brow, looking over the yard."""
    wipe = [dict(lh=(3.2, -16.0, -5.2), hx=0.18, lean=-0.05), dict(lh=(1.0, -15.8, -5.2), hx=0.24, lean=-0.05)]
    return [F(70, **n_lean), F(40, **dict(n_lean, hy=0.45, legs=(0.08, -0.06))), F(30, **dict(n_lean, hy=-0.35)),
            F(14, **dict(n_lean, **wipe[0])), F(14, **dict(n_lean, **wipe[1])), F(16, **dict(n_lean, **wipe[0])), F(40, **dict(n_lean, dy=0.3))]


def crossed(rig):
    return dict(rh=(2.6, -6.4, -3.9), lh=(-2.6, -5.4, -4.3), pr=(-1.0, 0.8, -0.2), pl=(1.0, 0.8, -0.2), legs=(0.06, -0.06))


def planted(rig, lean):
    """Both hands on the grip of a long blade whose point rests on the ground ahead."""
    tilt = 0.6
    y = rig.L - rig.tip * math.cos(tilt) + 0.1
    return dict(rh=(-0.8, y, -4.8), lh=(1.0, y - 1.4, -4.2), tr=(math.pi - tilt, 0), lean=lean, legs=(0.1, -0.1))


def rest_and_walk(rig):
    w, g = rig.kind.weapon, rig.g
    ground = rig.L  # the ground, in body space
    HR, HL = rig.hang_r, rig.hang_l
    DOWN = math.pi
    if rig.kind.id == "guildmaster":
        lean = planted(rig, lean=0.0)
        walk = dict(rh=HR, lh=HL)
        return idle(rig, lean), [F(20, **walk)]
    if w == "none":
        c = crossed(rig)
        frs = [F(70, **c), F(40, **dict(c, hy=0.5)), F(30, **dict(c, hy=-0.4, dy=0.3)),
               F(14, **dict(c, lh=(3.2, -16.0, -5.2), pl=(1.0, 0.6, 0.0), hx=0.2)), F(16, **dict(c, lh=(1.0, -15.8, -5.2), pl=(1.0, 0.6, 0.0), hx=0.24)),
               F(40, **dict(rh=HR, lh=HL, hx=-0.15, lean=-0.08))]
        return frs, [F(20, rh=HR, lh=HL)]
    if w == "great":
        lean = planted(rig, lean=0.0)
        sh = (-4.5, -8.0, -4.5)
        walk = dict(rh=sh, tr=(-0.95, -0.12), lh=HL)
    elif w == "spear":
        y = ground - rig.butt + 0.1
        lean = dict(rh=(-6.0, y, -4.5), tr=(0, 0), lh=(5.8, -3.0, 0.5), pl=(1.0, 0.2, 0.9), legs=(0.08, -0.08))
        walk = dict(rh=(-6.8, -3.5, -3.0), tr=(0.06, 0), lh=HL)
    elif w == "axe":
        y = ground - rig.tip + 0.2
        lean = dict(rh=(-2.0, y, -6.0), lh=(0.2, y - 3.6, -6.0), tr=(DOWN, 0), lean=0.1, legs=(0.1, -0.1))
        lean["lh"] = along(lean["rh"], DOWN, -3.8, side=0.9)
        lean["two"] = True
        walk = dict(rh=(-4.5, -8.0, -4.5), tr=(-0.9, -0.15), lh=HL)
    elif w == "shield":
        lean = dict(rh=(-6.4, -2.0, -2.5), tr=(2.5, 0), lh=(7.2, ground - 11.0, -3.0), tl=(0, 0), legs=(0.08, -0.08))
        walk = dict(rh=(-6.8, -2.0, -1.5), tr=(2.4, 0), lh=(7.0, -4.5, -4.0), tl=(0, 0))
    elif w == "duel":
        y = ground - rig.tip + 0.2
        lean = dict(rh=(-5.6, y, -4.5), tr=(DOWN, 0), lh=(5.8, -3.0, 0.5), pl=(1.0, 0.2, 0.9), tl=(2.6, 0), legs=(0.1, -0.1))
        walk = dict(rh=(-6.8, -2.0, -1.5), tr=(2.4, 0), lh=(6.8, -2.0, -1.5), tl=(2.4, 0))
    else:  # one sword
        y = ground - rig.tip + 0.2
        lean = dict(rh=(-4.5, y, -5.0), tr=(DOWN, 0), lh=(5.8, -3.0, 0.5), pl=(1.0, 0.2, 0.9), legs=(0.1, -0.1))
        walk = dict(rh=(-6.8, -2.0, -1.5), tr=(2.4, 0), lh=HL)
    if w in ("great", "spear", "axe"):
        frs = idle(rig, lean)
    elif w == "shield":  # the shield stays on the ground and the sword arm stays down: looks over the yard
        frs = [F(70, **lean), F(40, **dict(lean, hy=0.45)), F(30, **dict(lean, hy=-0.35)), F(40, **dict(lean, dy=0.3, hx=-0.12))]
    else:
        frs = idle(rig, lean)
    return frs, [F(20, **walk)]


def spar(rig):
    """A's loop: guard, wind up, strike, hold the bind (24 ticks), then guard, raise, parry, hold (24): B plays it half a loop on."""
    w = rig.kind.weapon
    C = (0.0, 7.0, -16.0)  # where the weapons meet, halfway to a partner two blocks off
    if w == "none":
        up_ = dict(rh=(-3.2, -10.0, -5.0), lh=(2.8, -9.5, -6.0), pr=(-1, 1, 0), pl=(1, 1, 0), legs=(0.25, -0.25))
        a = [F(8, **dict(up_, lean=-0.1)), F(8, **dict(up_, rh=(-5.5, -9.0, -1.5), lean=-0.14, yaw=-0.3)),
             F(3, **dict(up_, rh=(-0.8, -10.0, -9.5), lh=(2.8, -9.0, -5.0), lean=0.2, yaw=0.3, dy=0.5, legs=(0.45, -0.4))),
             F(5, **dict(up_, rh=(-0.8, -10.0, -9.0), lh=(2.8, -9.0, -5.0), lean=0.18, yaw=0.25, dy=0.4, legs=(0.45, -0.4))),
             F(8, **dict(up_, lean=-0.1)), F(8, **dict(up_, rh=(-2.2, -11.0, -6.0), lh=(2.0, -11.0, -6.5), lean=-0.12)),
             F(3, **dict(up_, rh=(-1.4, -11.5, -7.0), lh=(1.4, -11.0, -7.5), lean=0.0, dy=0.4)),
             F(5, **dict(up_, rh=(-1.4, -11.5, -6.5), lh=(1.4, -11.0, -7.0), lean=-0.1, dy=0.6))]
        return a
    k = dict(great=-3.0, axe=-4.0).get(w)

    def blow(rh, pitch, roll=0.0, **kw):
        out = dict(rh=rh, tr=(pitch, roll), **kw)
        if k is not None:
            out.update(lh=along(rh, pitch, k, roll), two=True)
        elif w == "shield":
            out.update(lh=(8.2, -6.0, -3.5), tl=(0.0, 0.0))
        elif w == "duel":
            out.update(lh=(6.0, -7.0, -5.0), tl=(0.9, 0.0))
        else:
            out.update(lh=(5.8, -4.0, 0.5), pl=(1.0, 0.2, 0.9))
        return out

    two = k is not None

    def meet(P, grip, lean, dy, yaw=0.0, **kw):
        rh, pitch, roll = rig.aim(P, grip, lean, dy, yaw)
        return blow(rh, pitch, roll, lean=lean, dy=dy, yaw=yaw, **kw)

    cut_from = (-1.5, -8.0, -5.5) if two else (-4.5, -9.0, -7.0)
    ward_from = (-2.0, -4.0, -5.5) if two else (-4.5, -4.0, -6.5)
    guard = blow((-2.5, -5.5, -5.5) if two else (-5.0, -6.0, -6.0), 0.65, 0.12, lean=0.08, legs=(0.22, -0.22))
    wind = blow((-3.0, -11.5, -3.5) if two else (-6.5, -13.0, -1.5), -0.55, -0.15, lean=-0.06, yaw=-0.2, legs=(0.18, -0.2))
    # a partner's local point (x, y, z) is (-x, y, -32 - z) here: the same two places, seen from both sides
    strike = meet((0.0, 7.0, -16.0), cut_from, 0.24, 0.5, 0.1, legs=(0.45, -0.38))
    bind = meet((0.5, 7.5, -15.0), cut_from, 0.2, 0.4, 0.08, legs=(0.45, -0.38))
    ready = blow((-2.5, -8.0, -5.5) if two else (-4.0, -8.0, -5.5), 0.35, 0.2, lean=0.04, legs=(0.2, -0.22))
    parry = meet((0.0, 7.0, -16.0), ward_from, 0.05, 0.3, legs=(0.15, -0.3))
    give = meet((-0.5, 7.5, -17.0), ward_from, -0.04, 0.6, legs=(0.12, -0.34))
    return [F(8, **guard), F(8, **wind), F(3, **strike), F(5, **bind), F(8, **guard), F(8, **ready), F(3, **parry), F(5, **give)]


def half_later(frames):
    n = len(frames) // 2
    return frames[n:] + frames[:n]


def dummy_loop(rig):
    w = rig.kind.weapon
    k = dict(great=-3.0, axe=-4.0).get(w)

    def blow(rh, pitch, roll, **kw):
        out = dict(rh=rh, tr=(pitch, roll), **kw)
        if k is not None:
            out.update(lh=along(rh, pitch, k, roll), two=True)
        else:
            out.update(lh=(5.8, -4.0, 0.5), pl=(1.0, 0.2, 0.9))
        return out

    def hit(side, y, lean):  # a slash across the straw chest from the side `side`: the end of the weapon stops on its face
        grip = np.array((side * (2.0 if k else 4.0) - (0.0 if k else 2.0), -8.0 if side < 0 else -7.0, -5.5))
        face = np.array(rig.local((0.0, y, -14.5), lean, 0.5))
        reach = (11.5 if w == "axe" else rig.tip - 1.0)
        across = math.sqrt(max(0.0, reach ** 2 - (face[1] - grip[1]) ** 2 - (face[2] - grip[2]) ** 2))
        u = np.array((-side * across, face[1] - grip[1], face[2] - grip[2]))
        u /= np.linalg.norm(u)
        return blow(tuple(map(float, grip)), math.asin(-u[2]), math.atan2(u[0], -u[1]), lean=lean, dy=0.5, yaw=side * 0.1, legs=(0.42, -0.36))

    guard = blow((-2.5 if k else -4.0, -6.0, -5.5), 0.6, 0.1, lean=0.08, legs=(0.22, -0.22))
    high = blow((-3.0 if k else -5.0, -11.5, -3.0), -0.6, -0.25, lean=-0.08, yaw=-0.2, legs=(0.18, -0.2))
    back = blow((0.0, -10.5, -4.5), -0.3, 0.7, lean=-0.02, yaw=0.25, legs=(0.18, -0.2))
    return [F(12, **guard), F(10, **high), F(4, **hit(-1, 7.0, 0.24)), F(7, **hit(-1, 7.6, 0.2)),
            F(12, **back), F(4, **hit(1, 9.0, 0.24)), F(7, **hit(1, 9.6, 0.2)), F(14, **guard)]


def drill(rig):
    """The line's drill, 48 ticks, the same counts for the spear and the sword: ready, thrust, back, high, cut."""
    if rig.kind.weapon == "spear":
        def sp(rh, pitch, k, **kw):
            return dict(rh=rh, tr=(pitch, 0.0), lh=along(rh, pitch, k, side=1.6), two=True, **kw)
        ready = sp((-5.0, -4.0, 0.0), 1.45, 7.0, lean=0.08, legs=(0.25, -0.25))
        thrust = sp((-4.0, -5.0, -6.0), 1.52, 4.5, lean=0.28, dy=0.8, legs=(0.55, -0.45))
        port = sp((-5.0, -5.0, -4.5), 0.55, 6.0, lean=0.0, legs=(0.15, -0.15))
        return [F(8, **ready), F(4, **thrust), F(10, **thrust), F(6, **ready), F(8, **port), F(8, **port), F(4, **ready)]

    def sw(rh, pitch, roll=0.0, **kw):
        return dict(rh=rh, tr=(pitch, roll), lh=(5.8, -4.0, 0.5), pl=(1.0, 0.2, 0.9), **kw)
    ready = sw((-5.0, -6.0, -5.5), 0.65, lean=0.06, legs=(0.22, -0.22))
    thrust = sw((-4.0, -8.0, -8.5), 1.5, lean=0.25, dy=0.7, legs=(0.5, -0.4))
    high = sw((-6.0, -13.5, -2.0), -0.35, lean=-0.05, legs=(0.18, -0.2))
    cut = sw((-3.5, -5.0, -7.5), 1.6, 0.25, lean=0.22, dy=0.6, legs=(0.45, -0.38))
    return [F(8, **ready), F(4, **thrust), F(10, **thrust), F(6, **ready), F(8, **high), F(8, **cut), F(4, **ready)]


def lift(rig):
    """Lifting a sandbag: down to it, up to the belly, up to the chest, down again. The bag follows the hands."""
    def hold(y, z, lean, dy, **kw):
        l, r = (4.4, y, z), (-4.4, y, z)
        pivot = (0.0, -BODY[rig.g]["bh"] / 2, -3.5)
        return dict(rh=r, lh=l, lean=lean, dy=dy, aux=(y - pivot[1], z - 0.5 - pivot[2], -lean), pr=(-1.0, 0.4, 0.5), pl=(1.0, 0.4, 0.5), **kw)

    P = rig.local((0.0, 21.4, -8.5), 1.0, 4.0)
    down = hold(P[1], P[2], 1.0, 4.0, legs=(0.12, -0.12), hx=0.15)
    belly = hold(-3.0, -7.0, 0.1, 0.4, legs=(0.12, -0.12))
    chest = hold(-8.5, -6.8, -0.12, 0.0, legs=(0.14, -0.14), hx=-0.1)
    return [F(14, **down), F(8, **down), F(18, **belly), F(12, **chest), F(24, **chest), F(10, **belly), F(18, **down)]


def wrap(rig):
    """Binding the left forearm: held out, the right hand winding the roll round it."""
    base = dict(lh=(-0.8, -6.0, -6.5), pl=(1.0, 0.7, 0.0), lean=0.08, hx=0.42, hy=-0.1, tr=(1.5, 0.0), legs=(0.06, -0.06))
    ring = ((-0.4, -6.3), (1.2, -8.9), (2.6, -6.3), (1.2, -3.7))
    return [F(7, **dict(base, rh=(x, y, -5.0))) for x, y in ring]


def own(rig):
    i, HR, HL = rig.kind.id, rig.hang_r, rig.hang_l
    if i == "guildmaster":
        c = crossed(rig)
        behind = dict(rh=(-1.5, -2.5, 3.5), lh=(1.5, -2.5, 3.5), pr=(-1.0, 0.3, 0.6), pl=(1.0, 0.3, 0.6), legs=(0.08, -0.08), lean=-0.04)
        point = dict(rh=(-4.5, -9.5, -9.0), lh=(1.5, -2.5, 3.5), pl=(1.0, 0.3, 0.6), legs=(0.1, -0.1))
        return [F(80, **c), F(30, **dict(c, hy=0.5)), F(40, **dict(c, hy=-0.4, hx=0.08)), F(10, **point), F(30, **dict(point, hy=-0.2)),
                F(14, **dict(c, lh=(4.5, -10.5, -8.0), pl=(1.0, 0.8, 0.0), hx=0.15, hy=-0.2)),
                F(40, **dict(c, lh=(4.5, -10.5, -8.0), pl=(1.0, 0.8, 0.0), hx=0.18, hy=-0.25)),
                F(50, **dict(behind, hy=0.35)), F(40, **dict(behind, hy=-0.35)), F(10, **dict(c, hx=0.2)), F(10, **c)]
    if i == "instructor":  # shows a cut slowly, holds it, points out the fault
        def sw(rh, pitch, **kw):
            return dict(rh=rh, tr=(pitch, 0.0), lh=(5.8, -3.0, 0.5), pl=(1.0, 0.2, 0.9), legs=(0.2, -0.2), **kw)
        tell = dict(rh=(-5.0, -4.0, -4.0), tr=(2.0, 0.0), lh=(5.0, -10.0, -8.0), legs=(0.08, -0.08))
        return [F(30, **sw((-5.0, -6.0, -5.5), 0.6)), F(22, **sw((-6.0, -13.5, -2.0), -0.4, yaw=-0.2)),
                F(14, **sw((-3.5, -5.5, -8.0), 1.5, lean=0.2, dy=0.5)), F(30, **sw((-3.5, -5.5, -8.0), 1.5, lean=0.2, dy=0.5, hy=0.45)),
                F(20, **tell), F(24, **dict(tell, lh=(6.0, -8.0, -7.0), hy=0.3)), F(20, **dict(tell, hx=0.25))]
    if i == "armourer":  # the edge held flat to the wheel, drawn across and back
        def sh(x, **kw):
            rh = (x - 6.0, -3.0, -7.5)
            return dict(rh=rh, tr=(0.0, math.pi / 2), lh=(x + 3.0, -3.0, -7.5), pl=(1.0, 0.5, 0.4), lean=0.24, hx=0.38, legs=(0.16, -0.16), **kw)
        return [F(16, **sh(1.5)), F(16, **sh(-2.0)), F(16, **sh(1.5)), F(16, **sh(-2.0)),
                F(24, rh=(-5.0, -10.0, -7.0), tr=(0.0, math.pi / 2), lh=(2.5, -10.0, -7.0), lean=0.02, hx=0.2, hy=0.1, legs=(0.16, -0.16))]
    if i == "quartermaster":
        def wr(x, z, **kw):
            return dict(rh=(x, -2.4, z), tr=(0.5, 0.0), lh=(3.5, -2.0, -6.8), pl=(1.0, 0.5, 0.3), lean=0.24, hx=0.4, **kw)
        return [F(10, **wr(-3.6, -6.8)), F(10, **wr(-1.8, -7.0)), F(10, **wr(-2.8, -6.4)), F(10, **wr(-1.0, -6.6)), F(10, **wr(-3.6, -6.4)),
                F(30, rh=(-5.0, -8.0, -5.0), tr=(0.2, 0.0), lh=(3.5, -2.0, -6.8), lean=0.05, hx=-0.05, hy=0.35)]
    if i == "surgeon":  # winds a bandage over the bench
        def rl(a, **kw):
            x, y = math.cos(a) * 1.0, math.sin(a) * 1.0
            return dict(rh=(-2.2 + x, -4.5 + y, -7.5), tr=(0.0, 0.0), lh=(2.2 - x, -4.5 - y * 0.5, -7.5), tl=(0.0, 0.0),
                        lean=0.18, hx=0.35, **kw)
        return [F(8, **rl(0)), F(8, **rl(1.57)), F(8, **rl(3.14)), F(8, **rl(4.71)), F(8, **rl(0)), F(8, **rl(1.57)),
                F(22, rh=(-6.0, -4.0, -7.0), lh=(6.0, -4.0, -7.0), lean=0.1, hx=0.1, hy=-0.3, tr=(0, 0), tl=(0, 0))]
    if i == "brawler":  # shadow boxing
        a = spar(rig)
        return a[:4] + [dict(a[0]), dict(a[0], dur=3, lh=(0.8, -10.0, -9.5), yaw=-0.25, lean=0.18), dict(a[0], dur=14)]
    if i == "recruit":
        return drill(rig)
    if i == "drillmaster":
        return drill(rig)
    return spar(rig)[:4] + [dict(spar(rig)[0], dur=24, hy=0.3)]  # the other fighters practise the blow alone


def representations(r):
    x, y, z = r
    return ((x, y, z), (x + math.pi, math.pi - y, z + math.pi))


def unwrap(slots):
    """Takes for every rotation of every frame the form nearest the one before, so a lerp never spins the long way."""
    groups = [(1, 2, 3), (4, 5, 6), (7, 8, 9), (10, 11, 12), (18, 19, 20), (21, 22, 23)]
    for frames in slots:
        prev = slots[0][0]
        for fr in frames:
            for gi in groups:
                want = [prev[i] for i in gi]
                best = None
                for rep in representations([fr[i] for i in gi]):
                    near = [v - 2 * math.pi * round((v - w) / (2 * math.pi)) for v, w in zip(rep, want)]
                    cost = sum(abs(a - b) for a, b in zip(near, want))
                    if best is None or cost < best[0]:
                        best = (cost, near)
                for i, v in zip(gi, best[1]):
                    fr[i] = v
            prev = fr


def solve_kind(kind, g, m):
    rig = Rig(g, m, kind)
    sc = 0.96 if g else 1.0
    rest, walk = rest_and_walk(rig)
    slots = {0: rest, 1: walk, 2: own(rig)}
    a = None
    for act in kind.acts[1:]:
        i = 2 + ACTS.index(act)
        if act.startswith("spar"):
            a = a or spar(rig)
            slots[i] = a if act == "spar_a" else half_later(a)
        else:
            slots[i] = dict(dummy=dummy_loop, drill=drill, lift=lift, wrap=wrap)[act](rig)
    base = dict(rh=rig.hang_r, lh=rig.hang_l, lean=0.0, dy=0.0)

    def solve(fr):
        k = dict(base)
        k.update(fr)
        if k.get("two"):
            B = BODY[g]
            rh = np.array(k["rh"], float)
            off = np.array(k["lh"], float) - rh
            for _ in range(40):
                for side, o in ((-1, 0 * off), (1, off)):
                    sh = np.array([side * (B["bw"] / 2 + B["aw"] / 2), -B["bh"] + 2.0, 0.0])
                    v = rh + o - sh
                    d = float(np.linalg.norm(v))
                    if d > B["a"] + B["b"] - 0.4:
                        rh -= v / d * (d - (B["a"] + B["b"] - 0.4))
            k["rh"], k["lh"] = tuple(map(float, rh)), tuple(map(float, rh + off))
        for key in ("rh", "lh"):
            k[key] = (k[key][0], k[key][1] / sc, k[key][2] / sc)
        for side, key in ((-1, "rh"), (1, "lh")):
            want = np.array(k[key]) * (1, sc, sc)
            miss = float(np.linalg.norm(W.solve_arm(g, side, k[key], k.get("pr" if side < 0 else "pl"))[3] - want))
            if miss > 1.2:
                MISSES.append((kind.id, GENDERS[g], key, round(miss, 1), tuple(round(float(v), 1) for v in want)))
        return W.solve_frame(kind, g, k, base)

    order = sorted(slots)
    solved = [[solve(f) for f in slots[i]] for i in order]
    unwrap(solved)
    ALL[g][kind.id] = dict(zip(order, solved))


def show(kind, slot):
    """What a slot shows (the bits CapitalFighterModel reads)."""
    act = None if slot < 2 else ACTS[slot - 2]
    armed = kind.weapon != "none"
    if kind.id == "guildmaster":
        return SHOW_WEAPON if slot == 0 else 0
    if act == "lift":
        return SHOW_LIFT
    if act == "wrap":
        return SHOW_TOOL | SHOW_WRAP
    bits = SHOW_WEAPON if armed else 0
    if act == "dummy":
        bits |= SHOW_DUMMY
    if kind.id in ("armourer", "quartermaster", "surgeon"):
        bits = SHOW_BENCH | (SHOW_TOOL if act == "own" else 0)
    return bits


# ------------------------------------------------------------------------------------------------ build, output

def build(kind, g):
    m = W.QModel(f"{kind.id}_{GENDERS[g]}", (128, 128), K, lambda mat, q: m.painter(mat, q))
    W.build_body(m, g)
    kind.build(m, g)
    if "dummy" in kind.acts:
        dummy(m, -17.5)
    return m


def pack_any(m):
    for hgt in (128, 160, 192, 256, 320, 384, 448, 512):
        try:
            m.size = (128, hgt)
            return W.pack(m.parts, 128, hgt)
        except AssertionError:
            continue
    raise AssertionError("no texture size fits " + m.name)


def prepare():
    java = (A.parent.parent.parent / "java/com/mechanical/capital/MeleeKind.java").read_text()
    names = re.findall(r'[A-Z_]+\("(\w+)"\)', java)
    assert names == [k.id for k in KINDS], (names, [k.id for k in KINDS])
    acts = re.search(r"enum Act \{([^}]*)\}", java).group(1)
    assert [a.strip().lower() for a in acts.split(",")] == list(ACTS)
    for kind in KINDS:
        for g in (0, 1):
            m = build(kind, g)
            keys = [c["key"] for p in m.parts for c in p["cubes"]]
            assert len(keys) == len(set(keys)), (kind.id, [k for k in keys if keys.count(k) > 1])
            MODELS[(kind.id, g)] = (m, pack_any(m))
            solve_kind(kind, g, m)
        for act in kind.acts[1:]:
            if act.startswith("spar") or act == "drill":
                for g in (0, 1):
                    total = sum(f[0] for f in ALL[g][kind.id][2 + ACTS.index(act)])
                    assert total == CYCLE, (kind.id, act, total)  # partners and lines stay in step only on one cycle


def paint_skin(kind, g, n):
    m, uv = MODELS[(kind.id, g)]
    S = variant(kind, g, n)
    S.covered = W.covered(m, S)
    m.painter = make_painter(S)
    return paint(m.parts, uv, m.size, K)


def write_geometry():
    methods, cases = [], []
    for ki, kind in enumerate(KINDS):
        for g in (0, 1):
            m, uv = MODELS[(kind.id, g)]
            head, *rest = kind.id.split("_")
            name = head + "".join(x.capitalize() for x in rest) + "MF"[g]
            methods.append(java_method(name, m.parts, uv, m.size))
            cases.append(f"            case {ki * 2 + g} -> {name}();")
    methods.append("    static LayerDefinition of(int kind, int gender) {\n        return switch (kind * 2 + gender) {\n" + "\n".join(cases)
                   + "\n            default -> throw new IllegalArgumentException();\n        };\n    }\n")
    write_java(JAVA / "CapitalFighterGeometry.java", "com.mechanical.client.capital", "CapitalFighterGeometry", "scripts/gen_capital_melee.py", methods)


def write_poses():
    nslots = 2 + len(ACTS)
    ids = ", ".join(f'"{k.id}"' for k in KINDS)
    shows = ",\n".join("        {" + ", ".join(str(show(k, s)) for s in range(nslots)) + "}" for k in KINDS)
    out = [f"""package com.mechanical.client.capital;

/**
 * GENERATED by scripts/gen_capital_melee.py. Do not edit. FRAMES[gender][kind][slot][frame][field]: slot 0 rest, 1 walking, 2 +
 * MeleeKind.Act (null: the kind has no such act, play its own); fields as CapitalWorkerPoses. SHOW[kind][slot]: 1 weapon, 2 tool,
 * 4 straw man, 8 sandbag and weights, 16 bench, 32 bound forearm.
 */
final class CapitalFighterPoses {{
    static final String[] KINDS = {{{ids}}};
    static final int FIELDS = {len(W.FIELDS)};
    static final int[][] SHOW = {{
{shows}}};
    static final float[][][][][] FRAMES = {{"""]
    for g in (0, 1):
        out.append("        {")
        for kind in KINDS:
            slots = []
            for s in range(nslots):
                fr = ALL[g][kind.id].get(s)
                slots.append("null" if fr is None else '"' + ";".join(",".join(f"{v:.4f}" for v in f) for f in fr) + '"')
            out.append(f"            kind( // {kind.id}\n                " + ",\n                ".join(slots) + "),")
        out.append("        },")
    out.append("""    };

    private static float[][][] kind(String... slots) {
        float[][][] out = new float[slots.length][][];
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == null) continue;
            String[] frames = slots[i].split(";");
            out[i] = new float[frames.length][];
            for (int j = 0; j < frames.length; j++) {
                String[] vs = frames[j].split(",");
                out[i][j] = new float[vs.length];
                for (int k = 0; k < vs.length; k++) out[i][j][k] = Float.parseFloat(vs[k]);
            }
        }
        return out;
    }

    private CapitalFighterPoses() {}
}
""")
    (JAVA / "CapitalFighterPoses.java").write_text("\n".join(out), encoding="utf-8")


def egg(path):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            dx, dy = (x - 7.5) / 6.2, (y - 8.6) / 7.4
            if dx * dx + dy * dy <= 1:
                t = 0.5 - 0.5 * (dx * 0.6 + dy * 0.8)
                c = lerp(shade((106, 50, 38), 0.55), shade((106, 50, 38), 1.5), t)
                if 8 <= y <= 10:
                    c = lerp((60, 64, 72), (180, 184, 192), t)
                elif h(x, y, 29) > 0.88:
                    c = (192, 180, 152)
                img.putpixel((x, y), (*c, 255))
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def write_lang():
    import json
    p = A / "lang/en_us.json"
    t = p.read_text(encoding="utf-8")
    if '"entity.mechanical.capital_fighter"' in t:
        return
    lines = ['  "entity.mechanical.capital_fighter": "Melee Guild Fighter",', '  "item.mechanical.capital_fighter_spawn_egg": "Melee Guild Spawn Egg",']
    for k in KINDS:
        for key, text in zip("ab", k.lines):
            lines.append(f'  "entity.mechanical.capital_fighter.{k.id}.line.{key}": {json.dumps(text)},')
    anchor = t.index('"item.mechanical.capital_mage_spawn_egg"')
    eol = t.index("\n", anchor) + 1
    p.write_bytes((t[:eol] + "\n".join(lines) + "\n" + t[eol:]).encode("utf-8"))


def write_all():
    for kind in KINDS:
        for g in (0, 1):
            for n in range(SKINS):
                p = TEX / f"entity/capital/melee/{kind.id}_{GENDERS[g]}_{n}.png"
                p.parent.mkdir(parents=True, exist_ok=True)
                paint_skin(kind, g, n).save(p, optimize=True)
    write_geometry()
    write_poses()
    egg(TEX / "item/capital_fighter_spawn_egg.png")
    (A / "items/capital_fighter_spawn_egg.json").write_text(
        '{\n  "model": {\n    "type": "minecraft:model",\n    "model": "mechanical:item/capital_fighter_spawn_egg"\n  }\n}\n', encoding="utf-8")
    (A / "models/item/capital_fighter_spawn_egg.json").write_text(
        '{\n  "parent": "minecraft:item/generated",\n  "textures": {\n    "layer0": "mechanical:item/capital_fighter_spawn_egg"\n  }\n}\n', encoding="utf-8")
    write_lang()


# ------------------------------------------------------------------------------------------------ previews

def pose_at(kind, g, slot, t):
    fr = ALL[g][kind.id].get(slot) or ALL[g][kind.id][2]
    total = sum(f[0] for f in fr)
    t %= total
    for i, f in enumerate(fr):
        if t < f[0] or i == len(fr) - 1:
            n = fr[(i + 1) % len(fr)]
            s = min(1.0, t / f[0])
            s = s * s * (3 - 2 * s)
            return dict(zip(W.FIELDS, [a + (b - a) * s for a, b in zip(f, n)]))
        t -= f[0]


def posed(kind, g, slot, t):
    s = pose_at(kind, g, slot, t)
    ln, dy = BODY[g]["l"], s["dy"]
    hr, kr = W.knees(max(0.0, dy), s["legr"], ln)
    hl, kl = W.knees(max(0.0, dy), s["legl"], ln)
    z = (0, 0, 0)
    return {"body": ((0, dy, 0), (s["lean"], s["yaw"], 0)), "head": (z, (s["hx"], s["hy"], 0)),
            "right_arm": (z, (s["rax"], s["ray"], s["raz"])), "right_fore": (z, (s["rfx"], s["rfy"], s["rfz"])),
            "left_arm": (z, (s["lax"], s["lay"], s["laz"])), "left_fore": (z, (s["lfx"], s["lfy"], s["lfz"])),
            "tool_r": (z, (s["trx"], s["try"], s["trz"])), "tool_l": (z, (s["tlx"], s["tly"], s["tlz"])),
            "aux": ((0, s["auxy"], s["auxz"]), (s["auxrx"], 0, 0)),
            "right_leg": ((0, dy, 0), (hr, 0, 0)), "left_leg": ((0, dy, 0), (hl, 0, 0)),
            "right_shin": (z, (kr, 0, 0)), "left_shin": (z, (kl, 0, 0)),
            "apron_low": (z, (-s["lean"] * 0.7, 0, 0))}


GATE = {"tool_r_w": SHOW_WEAPON, "tool_l_w": SHOW_WEAPON, "tool_r_o": SHOW_TOOL, "tool_l_o": SHOW_TOOL, "site_dummy": SHOW_DUMMY,
        "site_lift": SHOW_LIFT, "aux_lift": SHOW_LIFT, "site_own": SHOW_BENCH, "wrapping": SHOW_WRAP}


def texels_of(kind, g, n, slot, t, imgs={}):
    from model_preview import texels
    m, uv = MODELS[(kind.id, g)]
    key = (kind.id, g, n)
    if key not in imgs:
        imgs[key] = paint_skin(kind, g, n)
    bits = show(kind, slot)
    parts = [p for p in m.parts if p["name"] not in GATE or bits & GATE[p["name"]]]
    return texels(parts, uv, K, imgs[key], None, posed(kind, g, slot, t))


BG = (34, 28, 30)


def draw(tex, yaw, cell, px, centre, pitch=0.12):
    from model_preview import view
    return view(*tex, yaw, pitch, px, cell, K, np.array(centre, float))


def render(kind, g, n, slot, t, yaw=0.55, cell=(220, 340), px=7.6, centre=(0, 7, -2)):
    return draw(texels_of(BY[kind], g, n, slot, t), yaw, cell, px, centre)


def ground(img, cell_h, px, cy, pitch=0.12):
    y = int(cell_h * 0.5 + (24 - cy) * px)
    ImageDraw.Draw(img).line([(0, y), (img.width, y)], fill=(112, 100, 84))
    return img


def sheet(path, cells, cols, labels=None, title=""):
    cw, ch = cells[0].size
    rows = (len(cells) + cols - 1) // cols
    out = Image.new("RGB", (cw * cols, ch * rows + 18), BG)
    d = ImageDraw.Draw(out)
    d.text((6, 4), title, fill=(235, 225, 210))
    for i, im in enumerate(cells):
        x, y = (i % cols) * cw, 18 + (i // cols) * ch
        out.paste(im, (x, y))
        if labels and i < len(labels):
            d.text((x + 4, y + 3), labels[i], fill=(235, 225, 210))
    out.save(path)


def pair(a, b, t, gap=32.0, yaw=1.5708, cell=(430, 330), px=6.6):
    """Two partners facing each other gap px apart, as the spawns set them: a plays spar_a, b spar_b."""
    ta = texels_of(BY[a[0]], a[1], a[2], 2 + ACTS.index("spar_a"), t)
    tb = texels_of(BY[b[0]], b[1], b[2], 2 + ACTS.index("spar_b"), t)
    flip = np.array([-1.0, 1.0, -1.0])
    both = (np.concatenate([ta[0], tb[0] * flip + (0, 0, -gap)]), np.concatenate([ta[1], tb[1] * flip]),
            np.concatenate([ta[2], tb[2]]), np.concatenate([ta[3], tb[3]]))
    return draw(both, yaw, cell, px, (0, 4, -gap / 2), 0.1)


def previews(d):
    d.mkdir(parents=True, exist_ok=True)
    c = (200, 330)
    for g in (0, 1):
        cells = [ground(render(k.id, g, (i + g) % SKINS, 0, 0, 0.5, c, 7.2), c[1], 7.2, 7) for i, k in enumerate(KINDS)]
        sheet(d / f"montage_{GENDERS[g]}.png", cells, 6, [k.id for k in KINDS], f"all kinds, {'male' if g == 0 else 'female'}, at rest")
    # the guildmaster: sides at rest and at work, then faces
    cells = [ground(render("guildmaster", 1, 0, s, t, y, (260, 400), 9.0), 400, 9.0, 7)
             for s, t, y in ((0, 0, 0.0), (0, 0, 0.75), (0, 0, 1.57), (0, 0, 3.14), (2, 0, 0.4), (2, 200, 0.6))]
    sheet(d / "guildmaster.png", cells, 3, None, "guildmaster (the Capital's: female, skin 0)")
    faces = [draw(texels_of(BY["guildmaster"], g, n, 2, 0), 0.25, (220, 220), 17.0, (0, 0.0, -1)) for g in (1, 0) for n in range(SKINS)]
    sheet(d / "guildmaster_faces.png", faces, SKINS, None, "guildmaster faces: female above, male below")
    hand = draw(texels_of(BY["guildmaster"], 1, 0, 1, 0), -0.35, (300, 300), 24.0, (6.0, 13, 0))  # walking: the hand hangs
    hand.save(d / "guildmaster_hand.png")
    faces = [draw(texels_of(BY[k], g, n, 2, 0), 0.25, (150, 160), 12.5, (0, 0.5, -1)) for k, g, n in
             [(KINDS[i].id, i % 2, i % 5) for i in range(1, 12)] + [("recruit", 0, 1)]]
    sheet(d / "faces.png", faces, 6, None, "faces")
    # the sparring pairs, in step, from the side
    for name, a, b, gap in (("shield_vs_axe", ("shield_veteran", 0, 0), ("axe_fighter", 1, 1), 32), ("duelists", ("duelist", 1, 2), ("duelist", 0, 4), 32),
                            ("brawlers", ("brawler", 0, 1), ("brawler", 1, 0), 16), ("greatswords", ("two_hander", 0, 2), ("two_hander", 1, 3), 32),
                            ("recruits", ("recruit", 0, 0), ("recruit", 1, 1), 32)):
        cells = [ground(pair(a, b, t, gap), 330, 6.6, 4) for t in (0, 11, 16, 19, 35, 40)]
        sheet(d / f"spar_{name}.png", cells, 3, ["A guard", "A winds up", "A strikes, B parries", "bind", "B winds up", "B strikes, A parries"], name)
    cells = [pair(("shield_veteran", 0, 0), ("axe_fighter", 1, 1), 16, 32, y, (430, 330)) for y in (0.8, 2.3)]
    close = [render(k, g, n, s, tt, y, (300, 360), 7.4, (0, 7, -9)) for k, g, n, s, tt, y in
             (("recruit", 0, 1, 5, 22, 0.15), ("recruit", 0, 1, 5, 22, 1.57), ("two_hander", 1, 1, 5, 22, 0.15), ("two_hander", 1, 1, 5, 49, 0.9),
              ("armourer", 0, 2, 2, 0, 0.2), ("armourer", 1, 2, 2, 20, 0.9), ("surgeon", 1, 1, 2, 4, 0.2), ("quartermaster", 0, 3, 2, 4, 0.9))]
    sheet(d / "props_close.png", close, 4, None, "straw man and benches from more sides")
    sheet(d / "spar_angles.png", cells, 2, None, "the strike from two other sides")
    # every act and every own work, four moments, and walking
    for k in KINDS:
        rows = []
        for act in k.acts:
            if act.startswith("spar"):
                continue
            slot = 2 + ACTS.index(act)
            total = sum(f[0] for f in ALL[0][k.id][slot])
            for g in (0, 1):
                rows += [ground(render(k.id, g, g + 1, slot, tt, 1.15, (260, 330), 7.0, (0, 7, -7)), 330, 7.0, 7)
                         for tt in ((12, 22, 45, 49) if act == "dummy" else [total * q / 4 for q in range(4)])]
        sheet(d / f"work_{k.id}.png", rows, 4, None, f"{k.id}: " + ", ".join(a for a in k.acts if not a.startswith("spar")) + " (male row, female row each)")
        cells = [ground(render(k.id, g, 2, s, t, y, (220, 330), 7.0), 330, 7.0, 7)
                 for g in (0, 1) for s, t, y in ((0, 0, 0.4), (0, 0, 1.57), (0, 160, 0.6), (1, 0, 0.7), (1, 0, -1.2))]
        sheet(d / f"rest_{k.id}.png", cells, 5, ["rest", "rest side", "wipe", "carry", "carry"], f"{k.id}: rest and walk")


def contacts():
    """How close the two weapons come at each strike of every sparring pairing (px; they must meet)."""
    out = []
    pairs = (("shield_veteran", "axe_fighter", 32), ("axe_fighter", "shield_veteran", 32), ("duelist", "duelist", 32), ("two_hander", "two_hander", 32), ("recruit", "recruit", 32), ("brawler", "brawler", 16))
    for a, b, gap in pairs:
        gaps = []
        for t in (16, 19, 40, 43):
            pts = []
            for k, g, act, flip in ((a, 0, "spar_a", False), (b, 1, "spar_b", True)):
                kind = BY[k]
                m, uv = MODELS[(k, g)]
                names = ("tool_r_w",) if kind.weapon != "none" else ("right_hand", "left_hand")
                pose = posed(kind, g, 2 + ACTS.index(act), t)
                cloud = []
                for name in names:
                    R, o = W.world(m.parts, name, pose)
                    for p in m.parts:
                        if p["name"] == name:
                            for c in p["cubes"]:
                                x0, y0, z0, w, hh, d = c["box"]
                                for fy in np.linspace(0, 1, 40):
                                    cloud.append(np.array(mv(R, (x0 + w / 2, y0 + hh * fy, z0 + d / 2))) + o)
                cloud = np.array(cloud)
                pts.append(cloud * (-1, 1, -1) + (0, 0, -gap) if flip else cloud)
            gaps.append(float(np.sqrt(((pts[0][:, None] - pts[1][None]) ** 2).sum(-1)).min()))
        out.append((a, b, [round(x, 1) for x in gaps]))
    return out


def main():
    prepare()
    print("weapon gaps at the two strikes:", contacts())
    worst = {}
    for k, g, key, miss, want in MISSES:
        if miss > worst.get((k, key), (0,))[0]:
            worst[(k, key)] = (miss, want)
    print("short reaches (worst):", worst)
    write_all()
    if "--preview" in sys.argv:
        previews(Path(sys.argv[sys.argv.index("--preview") + 1]))


if __name__ == "__main__":
    main()
