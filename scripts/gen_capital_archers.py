"""The Archery Guild (capital/CapitalArcher.java). The body, faces, painter and two-bone IK are the workers' (gen_capital_workers);
this adds the guild's kinds, bows and crossbows whose strings really follow the hand, and the straw target. It writes
CapitalArcherGeometry / CapitalArcherPoses, textures/entity/capital/archer/, the egg, its item json and the lang lines.
Run: python scripts/gen_capital_archers.py   (add --preview <dir>)
"""
import json
import math
import re
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

import gen_capital_workers as W
from box_paint import h, java_method, lerp, paint, shade, write_java
from critter_paint import mm, mv, rot_matrix, world
from model_preview import texels, view

A, TEX, JAVA, K, BODY, F = W.A, W.TEX, W.JAVA, W.K, W.BODY, W.F
SKINS = 5
box = W.box

# ------------------------------------------------------------------------------------------------ colours: forest/olive, brown leather, bone

W.C.update(forest=(52, 78, 48), pine=(40, 62, 46), sage=(104, 116, 82), bone=(208, 196, 166), hide=(122, 88, 56), umber=(78, 58, 40))
BONE = W.ramp(W.C["bone"])
YEW = W.ramp((150, 96, 50))
ASH_WOOD = W.ramp((176, 144, 96))
FEATH = W.ramp((150, 146, 136))
GREEN = W.ramp(W.C["forest"])
FALCON = W.ramp((92, 72, 56))


def pals(*rows):
    return [W.pal(*r) for r in rows]


# shirt, trousers, apron, hat, accent (the jerkin / trim)
GUILD = pals(("forest", "umber", None, "pine", "leather"), ("olive", "dbrown", None, "forest", "hide"), ("moss", "umber", None, "umber", "leather"),
             ("sage", "dbrown", None, "forest", "umber"), ("pine", "bark", None, "olive", "hide"))
CRAFT = pals(("olive", "umber", "leather", "forest", "bone"), ("moss", "dbrown", "hide", "pine", "oat"), ("sage", "umber", "umber", "olive", "bone"),
             ("forest", "bark", "leather", "umber", "sage"), ("oat", "umber", "hide", "forest", "olive"))


def paint_extra(mat, q, S):
    """The guild's own materials; None = not mine."""
    f = W.light(q, 0.8)
    at = W.at
    if mat in ("yew", "ash"):  # bow wood: heart and sap wood side by side, grain along the limb
        r = YEW if mat == "yew" else ASH_WOOD
        v = 0.45 + (f - 0.7) * 0.5 + (0.22 if q.i == 0 else -0.14 if q.i == q.fw - 1 else 0) - (0.2 if h(q.i, q.j // 4, 91) > 0.7 else 0)
        return at(r, v)
    if mat == "wrap":  # a cord-wrapped grip
        return at(W.LEATHER, 0.2 + (0.35 if q.j % 2 == 0 else 0) + f * 0.2)
    if mat == "bone":
        return at(BONE, 0.45 + 0.4 * f - (0.15 if h(q.i, q.j, 93) > 0.85 else 0))
    if mat == "string":
        return (206, 196, 170)
    if mat == "shaft":
        return at(ASH_WOOD, 0.5 + 0.35 * f)
    if mat == "fletch":
        return at(FEATH, 0.45 + 0.4 * f + (0.2 if q.j % 2 == 0 else -0.15))
    if mat == "gfletch":
        return at(GREEN, 0.55 + 0.4 * f + (0.18 if q.j % 2 == 0 else -0.1))
    if mat == "hat_pfeather":
        return at(BONE if q.j % 3 else FEATH, 0.3 + 0.5 * f + (0.15 if q.i == 0 else 0))
    if mat == "quiver":
        if q.face not in ("top", "bottom") and (q.j in (1, 2) or q.j == q.fh - 2):
            return at(BONE, 0.35 + 0.3 * f) if q.j == 1 else at(W.LEATHER, 0.1)
        if q.face == "top":
            return at(W.LEATHER, 0.05)
        return at(W.LEATHER, 0.35 + 0.3 * f + (0.12 if h(q.i, q.j, 95) > 0.8 else 0) - (0.18 if h(q.i, q.j, 96) > 0.86 else 0))
    if mat == "hide":  # worn leather
        return shade(W.C["hide"], 0.55 + 0.45 * f + (0.18 if h(q.i, q.j, 97) > 0.86 else 0) - (0.14 if h(q.i, q.j, 98) > 0.84 else 0))
    if mat == "cloak":
        if q.face in ("front", "back") and q.j >= q.fh - 2 and h(q.i, q.j, 99) > 0.6:
            return shade(S.hat_c, 0.55)  # a worn hem
        return W.cloth(shade(S.hat_c, 0.9), q, lo=0.72)
    if mat == "tunic":
        if q.face == "top":
            return None
        if q.j >= q.fh - 2:
            return at(W.LEATHER, 0.2 + 0.2 * f)
        if q.face == "front" and abs(q.x) < 0.5:
            return shade(S.shirt, 0.55)
        return W.cloth(S.accent, q, lo=0.74)
    if mat == "fur":
        return shade((126, 108, 84), 0.55 + 0.4 * f + (0.3 if h(q.i, q.j, 101) > 0.65 else 0) - (0.2 if h(q.i, q.j, 102) > 0.75 else 0))
    if mat == "falcon":  # slate-brown back, pale barred breast
        if q.face == "front":
            return at(BONE, 0.35 + 0.4 * f - (0.3 if q.j % 3 == 2 else 0))
        return at(FALCON, 0.4 + 0.35 * f + (0.18 if h(q.i, q.j, 103) > 0.8 else 0) - (0.15 if q.j % 3 == 2 else 0))
    if mat == "falcon_head":
        if q.face in ("left", "right") and q.j == 1 and q.i == (q.fw - 2 if q.face == "right" else 1):
            return (232, 170, 40)  # the eye
        if q.face == "front":
            return at(BONE, 0.5) if q.j >= 2 else at(FALCON, 0.2)
        return at(FALCON, 0.15 + 0.3 * f)
    if mat == "beak":
        return (214, 172, 60) if q.j == 0 else (60, 56, 52)
    if mat == "butt":  # the straw butt: coiled straw, and on its face painted rings
        base = at(W.STRAW, 0.3 + 0.35 * f + (0.2 if (q.i + q.j // 2) % 3 == 0 else 0) - (0.2 if h(q.i, q.j, 105) > 0.8 else 0))
        if q.face == "front":
            r = math.hypot(q.x, q.y - 4.0)
            ring = (150, 52, 40) if r < 1.6 else (214, 204, 176) if r < 3.4 else (54, 82, 52) if r < 5.2 else None
            if ring is not None:
                return lerp(base, ring, 0.82)
        if q.face not in ("front", "back") and (q.j % 4 == 0 or q.i % 6 == 0):
            return at(W.ROPE, 0.2)
        return base
    return None


def make_painter(S):
    base = W.make_painter(S)
    return lambda mat, q: c if (c := paint_extra(mat, q, S)) is not None or mat == "tunic" else base(mat, q)


# ------------------------------------------------------------------------------------------------ bows, crossbow, arrows

# half bow: two segments of `seg` units a limb. The string and the limb bend are computed (here for previews, in CapitalArcherModel in game).
BOWS = {"great": (6.5, "yew"), "long": (6.0, "yew"), "short": (5.0, "ash")}
REST_BEND, DRAW_BEND, BRACE = 0.17, 0.15, 3.0  # limb bend (rad per segment) strung / extra at full draw; string's depth units per full draw
FULL_PULL = 12.0
XBOW = dict(tip_x=6.0, tip_z=-7.0, rest_z=-7.0, latch_z=0.0)
STRING_LEN = 12.0


def bow(m, kind):
    seg, wood = BOWS[kind]
    m.part("bow", "tool_l", (0, 0, 0))
    box(m, "bow", "wrap", -0.75, -1.5, -0.75, 1.5, 3.0, 1.5, "grip")
    for nm, s in (("up", -1), ("lo", 1)):
        m.part(f"limb_{nm}", "bow", (0, s * 1.5, 0))
        box(m, f"limb_{nm}", wood, -0.5, -seg if s < 0 else 0, -0.75, 1.0, seg, 1.5, f"limb_{nm}_a")
        m.part(f"tip_{nm}", f"limb_{nm}", (0, s * seg, 0))
        box(m, f"tip_{nm}", wood, -0.5, -seg if s < 0 else 0, -0.5, 1.0, seg, 1.0, f"limb_{nm}_b")
        box(m, f"tip_{nm}", "bone", -0.75, -seg if s < 0 else seg - 1.0, -0.75, 1.5, 1.0, 1.5, f"limb_{nm}_nock")
    strings(m, "bow")
    arrow(m, "on_string", "bow", "+x")


def strings(m, parent):
    for nm in ("a", "b"):
        m.part(f"string_{nm}", parent, (0, 0, 0))
        box(m, f"string_{nm}", "string", -0.25, 0, -0.25, 0.5, STRING_LEN, 0.5, f"string_{nm}")


def arrow(m, part, parent, axis, length=14.0, fl="gfletch"):
    """An arrow whose nock end is at the part's origin, pointing +x or -z ('-y' for a hand's arrow, standing)."""
    m.part(part, parent, (0, 0, 0))

    def b(mat, a0, a1, r, key):
        if axis == "+x":
            box(m, part, mat, a0, -r, -r, a1 - a0, 2 * r, 2 * r, key)
        elif axis == "-z":
            box(m, part, mat, -r, -r, -a1, 2 * r, 2 * r, a1 - a0, key)
        else:  # -y
            box(m, part, mat, -r, -a1, -r, 2 * r, a1 - a0, 2 * r, key)
    b("shaft", 0.0, length - 1.5, 0.25, f"{part}_shaft")
    b(fl, 0.5, 3.0, 0.5, f"{part}_fletch")
    b("iron", length - 1.5, length, 0.5, f"{part}_head")


def quiver(m, g, back=False):
    B = BODY[g]
    if back:
        m.part("quiver", "body", (-1.5, -B["bh"] + 2.0, 2.0), (0, 0, 0.45))
        top = -4.0
    else:  # at the right hip, behind
        m.part("quiver", "body", (-B["bw"] / 2 - 0.5, -2.0, 1.5), (-0.45, 0, 0.12))
        top = -1.5
    box(m, "quiver", "quiver", -1.5, top, 0.0, 3.0, 9.0, 2.5, "quiver")
    for i, (x, z, hh) in enumerate(((-1.0, 0.5, 3.5), (0.5, 1.5, 3.0), (0.0, 0.5, 4.0))):
        box(m, "quiver", "shaft", x, top - hh, z, 0.5, hh, 0.5, f"q_shaft{i}")
        box(m, "quiver", "gfletch" if i != 1 else "fletch", x - 0.25, top - hh, z - 0.25, 1.0, 2.0, 1.0, f"q_fl{i}")


def strap(m, g):
    B = BODY[g]
    for i in range(8):  # a baldric from the left shoulder to the right hip, in steps
        t = i / 7
        x = B["bw"] / 2 - 2.0 - t * (B["bw"] - 2.0)
        box(m, "body", "hide", x, -B["bh"] + t * (B["bh"] - 3.0), -2.5 - (0.75 if g and 1 <= i <= 3 else 0), 2.0, 1.5, 0.5, f"strap{i}")
    box(m, "body", "bone", -0.5, -B["bh"] / 2 - 1.0, -3.0, 1.0, 2.0, 0.5, "strap_toggle")


def bracer(m, g):
    aw = BODY[g]["aw"] - 0.5
    box(m, "left_fore", "hide", -aw / 2 - 0.25, 0.5, -aw / 2 - 0.25, aw + 0.5, 3.0, aw + 0.5, "bracer")


def tunic(m, g, drop=4.0):
    bw = BODY[g]["bw"]
    m.part("tails", "body", (0, 0, 0))
    box(m, "tails", "tunic", -bw / 2 - 0.25, -0.5, -2.25, bw + 0.5, drop, 4.5, "tunic")


def cloak(m, g, drop):
    B = BODY[g]
    m.part("cloak", "body", (0, -B["bh"] + 0.5, 2.5))
    box(m, "cloak", "cloak", -B["bw"] / 2 - 1.0, 0.0, 0.0, B["bw"] + 2.0, drop, 0.5, "cloak")
    box(m, "body", "cloak", -B["bw"] / 2 - 0.5, -B["bh"] - 0.25, 1.5, B["bw"] + 1.0, 2.0, 1.5, "cloak_yoke")


def cap(m, feather=True):
    box(m, "head", "hat_felt", -4.75, -10.25, -4.5, 9.5, 2.75, 9.0, "hat_crown")
    box(m, "head", "hat_felt", -3.5, -11.25, -3.0, 7.0, 1.0, 6.5, "hat_top")
    box(m, "head", "hat_felt", -5.0, -8.0, -6.5, 10.0, 0.5, 2.0, "hat_peak")
    box(m, "head", "hat_band", -4.9, -8.5, -4.75, 9.8, 0.75, 9.5, "hat_band")
    if feather:
        m.part("plume", "head", (4.75, -8.5, -1.0), (-0.95, 0.0, 0.2))
        box(m, "plume", "hat_pfeather", -0.25, -7.0, -0.5, 0.5, 7.0, 1.5, "plume_a")
        box(m, "plume", "hat_pfeather", -0.25, -9.0, -0.25, 0.5, 2.0, 1.0, "plume_b")


def hood(m, g):
    """An open hood: it frames the face and leaves it clear from the side."""
    bh = BODY[g]["bh"]
    box(m, "head", "hat", -4.75, -9.25, -3.5, 9.5, 1.5, 8.5, "hood_top")
    box(m, "head", "hat", -4.75, -9.25, 3.0, 9.5, 10.5, 2.0, "hood_back")
    box(m, "head", "hat", -4.75, -8.0, -1.0, 1.0, 8.0, 4.5, "hood_r")
    box(m, "head", "hat", 3.75, -8.0, -1.0, 1.0, 8.0, 4.5, "hood_l")
    box(m, "head", "hat2", -4.75, -9.25, -4.5, 9.5, 1.5, 1.0, "hood_lip")
    box(m, "head", "hat", -3.75, -10.25, -2.5, 7.5, 1.0, 7.0, "hood_crown")
    box(m, "head", "hat", -2.0, -8.5, 4.75, 4.0, 5.0, 1.5, "hood_point")
    box(m, "body", "hat", -5.0, -bh - 0.25, -2.75, 10.0, 2.5, 6.0, "hood_mantle")


def b_guildmaster(m, g):
    B = BODY[g]
    tunic(m, g, 6.0)
    strap(m, g)
    bracer(m, g)
    quiver(m, g, back=True)
    cloak(m, g, 17.0)
    box(m, "body", "fur", -B["bw"] / 2 - 1.5, -B["bh"] - 0.5, -2.75, 3.5, 2.5, 5.5, "fur_r")
    box(m, "body", "fur", B["bw"] / 2 - 2.0, -B["bh"] - 0.5, -2.75, 3.5, 2.5, 5.5, "fur_l")
    cap(m)
    m.part("horn", "body", (B["bw"] / 2 - 0.5, -3.0, -2.5), (0, 0, 0.35))
    box(m, "horn", "bone", -1.0, -0.5, -1.0, 2.0, 3.5, 2.0, "horn_a")
    box(m, "horn", "bone", -0.5, 3.0, -0.5, 1.0, 2.0, 1.0, "horn_b")
    box(m, "horn", "hide", -1.25, 0.0, -1.25, 2.5, 1.0, 2.5, "horn_band")
    bow(m, "great")


def b_longbow(m, g):
    tunic(m, g)
    strap(m, g)
    bracer(m, g)
    quiver(m, g)
    hood(m, g)
    bow(m, "long")
    arrow(m, "harrow", "tool_r", "+x")


def b_crossbow(m, g):
    B = BODY[g]
    tunic(m, g, 5.0)
    strap(m, g)
    W.hat_felt_brim(m)
    box(m, "body", "quiver", B["bw"] / 2 - 0.25, -3.0, -1.0, 2.0, 6.0, 3.0, "bolt_case")
    for i, z in enumerate((-0.5, 0.75)):
        box(m, "body", "fletch", B["bw"] / 2 + 0.25, -5.0, z, 1.0, 2.0, 0.5, f"bolt_fl{i}")
    box(m, "body", "iron", -1.0, -1.5, -3.0, 2.0, 2.0, 0.5, "belt_hook")
    # the crossbow: origin at the trigger, nose towards -z
    m.part("xbow", "body", (0, 0, 0))
    box(m, "xbow", "dwood", -0.75, -0.5, -9.0, 1.5, 1.5, 11.0, "stock")
    box(m, "xbow", "dwood", -0.75, -0.5, 2.0, 1.5, 3.0, 2.5, "butt")
    box(m, "xbow", "bone", -1.0, -1.0, -1.0, 2.0, 0.5, 5.0, "inlay")
    box(m, "xbow", "iron", -0.25, 1.0, -0.5, 0.5, 1.5, 2.0, "trigger")
    for s, nm in ((-1, "r"), (1, "l")):
        box(m, "xbow", "yew", 0.5 if s > 0 else -4.0, -0.25, -9.0, 3.5, 1.0, 1.5, f"lath_{nm}_a")
        box(m, "xbow", "yew", 3.5 if s > 0 else -6.0, -0.25, -8.0, 2.5, 1.0, 1.0, f"lath_{nm}_b")
    box(m, "xbow", "wrap", -1.0, -0.75, -9.25, 2.0, 2.0, 2.0, "binding")
    box(m, "xbow", "iron", -1.5, 0.0, -11.5, 0.5, 0.5, 2.5, "stirrup_r")
    box(m, "xbow", "iron", 1.0, 0.0, -11.5, 0.5, 0.5, 2.5, "stirrup_l")
    box(m, "xbow", "iron", -1.5, 0.0, -12.0, 3.0, 0.5, 0.5, "stirrup_end")
    strings(m, "xbow")
    arrow(m, "on_string", "xbow", "-z", 9.0, "fletch")


def b_hunter(m, g):
    B = BODY[g]
    tunic(m, g)
    strap(m, g)
    bracer(m, g)
    quiver(m, g)
    cloak(m, g, 15.0)
    hood(m, g)
    box(m, "body", "hide", B["bw"] / 2 - 0.25, -4.0, -2.0, 3.0, 5.0, 4.5, "gamebag")
    box(m, "body", "wrap", B["bw"] / 2 - 0.25, -4.5, -2.25, 3.25, 2.0, 5.0, "gamebag_flap")
    box(m, "body", "bone", B["bw"] / 2 + 2.75, -2.75, -0.25, 0.5, 1.0, 1.0, "gamebag_toggle")
    # an unstrung stave across the back
    m.part("slung", "body", (0.5, -B["bh"] / 2, 3.25), (0, 0, -0.6))
    box(m, "slung", "yew", -0.5, -11.0, 0.0, 1.0, 22.0, 1.0, "slung_stave")
    box(m, "slung", "wrap", -0.75, -2.0, -0.25, 1.5, 4.0, 1.5, "slung_grip")
    arrow(m, "harrow", "tool_r", "+x")


def b_instructor(m, g):
    tunic(m, g, 5.0)
    strap(m, g)
    bracer(m, g)
    W.hat_beret(m)
    box(m, "body", "bone", 1.0, -BODY[g]["bh"] + 2.5, -3.25, 1.0, 2.0, 1.0, "whistle")
    box(m, "tool_r", "ash", -0.5, -11.0, -0.5, 1.0, 15.0, 1.0, "rod")
    box(m, "tool_r", "wrap", -0.75, -1.5, -0.75, 1.5, 3.0, 1.5, "rod_grip")
    box(m, "tool_r", "bone", -0.75, -12.0, -0.75, 1.5, 1.0, 1.5, "rod_tip")


def b_fletcher(m, g):
    W.apron(m, g, drop=4.0, top=3.0)
    W.hat_band(m)
    arrow(m, "shaft_l", "tool_l", "+x", 13.0)
    box(m, "tool_r", "fletch", -0.25, -2.0, -0.5, 0.5, 3.0, 2.0, "feather")
    box(m, "tool_r", "bone", -0.25, 1.0, -0.25, 0.5, 1.0, 0.5, "quill")
    # the bench: arrows in a rack, feathers sorted, a glue pot over its little stand
    W.site(m)
    W.table(m, -9.0, 9.0, -18.0, -9.0, 11.0, "bench")
    for i in range(4):
        W.ub(m, "shaft", -7.5, 11.0, -17.0 + i * 1.25, 11.0, 0.5, 0.5, f"lay{i}")
        W.ub(m, "iron", 3.5, 11.0, -17.0 + i * 1.25, 1.5, 0.5, 0.5, f"lay_h{i}")
    for i, (x, z) in enumerate(((-8.0, -12.0), (-6.0, -11.0), (-4.5, -12.5))):
        W.ub(m, "fletch" if i != 1 else "gfletch", x, 11.0, z, 1.5, 0.5, 2.5, f"fth{i}")
    W.ub(m, "clay", 5.5, 11.0, -13.0, 2.5, 2.5, 2.5, "pot")
    W.ub(m, "coal", 6.0, 13.5, -12.5, 1.5, 0.5, 1.5, "glue")
    W.ub(m, "barrel", 10.0, 0.0, -14.0, 4.0, 8.0, 4.0, "bin")
    for i, (x, z, hh) in enumerate(((10.5, -13.5, 6.0), (12.0, -12.0, 7.0), (11.0, -11.0, 5.0), (12.5, -13.0, 5.5))):
        W.ub(m, "shaft", x, 8.0, z, 0.5, hh, 0.5, f"bin_s{i}")
        W.ub(m, "gfletch", x - 0.25, 6.0 + hh, z - 0.25, 1.0, 2.0, 1.0, f"bin_f{i}")


def b_bowyer(m, g):
    W.apron(m, g, drop=5.0, top=2.5)
    W.hat_bandana(m)
    # a drawknife: held at both ends, the blade across
    box(m, "tool_r", "steel", 1.0, -0.25, -0.5, 7.0, 1.0, 1.5, "knife_blade")
    box(m, "tool_r", "dwood", -1.0, -0.75, -0.75, 2.0, 1.5, 1.5, "knife_grip_r")
    box(m, "tool_r", "dwood", 8.0, -0.75, -0.75, 2.0, 1.5, 1.5, "knife_grip_l")
    # the shaving bench: the stave runs away from the bowyer, clamped on two posts
    W.site(m)
    W.ub(m, "plank", -3.0, 8.0, -22.0, 6.0, 1.5, 17.0, "beam")
    for i, z in enumerate((-21.0, -8.0)):
        W.ub(m, "dwood", -3.0, 0.0, z, 1.5, 8.0, 1.5, f"bleg_r{i}")
        W.ub(m, "dwood", 1.5, 0.0, z, 1.5, 8.0, 1.5, f"bleg_l{i}")
    W.ub(m, "dwood", -1.0, 9.5, -20.0, 2.0, 2.5, 2.0, "clamp_far")
    W.ub(m, "dwood", -1.0, 9.5, -8.0, 2.0, 2.5, 2.0, "clamp_near")
    W.ub(m, "yew", -0.75, 11.5, -22.0, 1.5, 1.5, 18.0, "stave")
    for i, (x, z) in enumerate(((-6.0, -12.0), (4.0, -17.0), (-4.5, -18.0), (5.0, -9.0))):
        W.ub(m, "ash", x, 0.0, z, 2.0, 0.5, 1.0, f"chip{i}")
    for i, x in enumerate((7.0, 9.0)):
        W.ub(m, "yew" if i else "ash", x - 12.0, 0.0, -25.0, 1.0, 24.0, 1.0, f"spare{i}")


def b_keeper(m, g):
    tunic(m, g)
    W.hat_knit(m)
    quiver(m, g, back=True)
    for i, (dx, dz) in enumerate(((-0.75, 0.0), (0.25, 0.5), (0.0, -0.75))):  # the bundle in the left hand
        m.part(f"bundle{i}", "tool_l", (dx, 0, dz))
        box(m, f"bundle{i}", "shaft", -0.25, -9.0, -0.25, 0.5, 13.0, 0.5, f"bundle_s{i}")
        box(m, f"bundle{i}", "gfletch", -0.5, -9.0, -0.5, 1.0, 2.5, 1.0, f"bundle_f{i}")
    arrow(m, "harrow", "tool_r", "-y")


def b_falconer(m, g):
    B = BODY[g]
    tunic(m, g, 5.0)
    strap(m, g)
    cap(m)
    cloak(m, g, 9.0)
    aw = B["aw"] - 0.5
    box(m, "left_fore", "hide", -aw / 2 - 0.5, 1.0, -aw / 2 - 0.5, aw + 1.0, B["b"] - 1.0, aw + 1.0, "gauntlet")
    box(m, "left_hand", "hide", -2.0, -0.5, -2.0, 4.0, 3.0, 4.0, "glove")
    box(m, "body", "hide", -B["bw"] / 2 - 1.0, -3.0, -1.5, 2.0, 3.5, 3.0, "lure_pouch")
    m.part("falcon", "tool_l", (0, -2.0, 0))
    box(m, "falcon", "beak", -1.25, -1.0, -0.5, 0.5, 1.0, 1.0, "foot_r")
    box(m, "falcon", "beak", 0.75, -1.0, -0.5, 0.5, 1.0, 1.0, "foot_l")
    box(m, "falcon", "falcon", -1.5, -6.0, -1.5, 3.0, 5.0, 3.0, "f_body")
    box(m, "falcon", "falcon", -1.0, -2.0, 1.5, 2.0, 4.0, 0.5, "f_tail")
    box(m, "falcon", "hide", -1.5, -1.5, -1.75, 3.0, 0.5, 0.5, "jess")
    m.part("falcon_head", "falcon", (0, -6.0, -0.25))
    box(m, "falcon_head", "falcon_head", -1.25, -2.5, -1.5, 2.5, 2.5, 2.5, "f_head")
    box(m, "falcon_head", "beak", -0.5, -1.5, -2.5, 1.0, 1.0, 1.0, "f_beak")
    for s, nm in ((-1, "r"), (1, "l")):
        m.part(f"wing_{nm}", "falcon", (s * 1.5, -5.5, 0))
        box(m, f"wing_{nm}", "falcon", -0.5 if s < 0 else 0.0, 0.0, -1.0, 0.5, 5.5, 3.0, f"wing_{nm}")


def b_recruit(m, g):
    tunic(m, g, 3.5)
    bracer(m, g)
    quiver(m, g)
    bow(m, "short")
    arrow(m, "harrow", "tool_r", "+x")


def b_target(m, g):
    m.part("target", None, (0, 0, 0))
    box(m, "target", "butt", -8.0, -1.0, -2.5, 16.0, 10.0, 5.0, "butt_wide")
    box(m, "target", "butt", -5.0, -4.0, -2.0, 10.0, 3.0, 4.5, "butt_top")
    box(m, "target", "butt", -5.0, 9.0, -2.0, 10.0, 3.0, 4.5, "butt_bottom")
    for nm, x, rz in (("r", -9.0, 0.06), ("l", 9.0, -0.06)):  # two front legs to the ground
        m.part(f"leg_{nm}", "target", (x, 4.0, -3.0), (0, 0, rz))
        box(m, f"leg_{nm}", "dwood", -0.75, -9.0, -0.5, 1.5, 29.0, 1.5, f"tleg_{nm}")
    m.part("leg_b", "target", (0, -3.0, 3.0), (0.37, 0, 0))
    box(m, "leg_b", "dwood", -0.75, 0.0, -0.5, 1.5, 29.0, 1.5, "tleg_b")
    box(m, "target", "dwood", -9.0, 12.0, -3.5, 18.0, 1.0, 1.0, "shelf")
    for i, (x, y, rx, ry) in enumerate(((-1.0, 3.0, 0.05, 0.03), (1.5, 5.5, -0.06, -0.08), (-3.5, 6.0, 0.1, 0.06), (3.0, 1.0, -0.03, 0.1))):
        m.part(f"stuck{i}", "target", (x, y, -2.0), (rx, ry, 0))
        box(m, f"stuck{i}", "shaft", -0.25, -0.25, -7.0, 0.5, 0.5, 7.0, f"stuck_s{i}")
        box(m, f"stuck{i}", "gfletch" if i % 2 else "fletch", -0.75, -0.75, -7.0, 1.5, 1.5, 2.0, f"stuck_f{i}")


# ------------------------------------------------------------------------------------------------ poses

EXTRA = ("turn", "grab", "latch", "arrow", "flap", "bry", "xx", "xy", "xz", "xrx", "xry", "xrz")
FIELDS = W.FIELDS + EXTRA
SIDE = 1.35  # an archer's stance: left shoulder to the mark
PI2 = math.pi / 2


def P(rh, lh, **kw):
    return dict(rh=rh, lh=lh, **kw)


def head_on(t):
    return dict(turn=t, hy=-t)


# -- longbow: nock, draw, hold, loose. The arrow lies along +x of the body (= the mark once turned), anchor at the chin.
GRIP = (14.6, -11.2, -3.8)
ANCHOR = (1.4, -11.3, -4.9)
ELBOW = (-1.0, -0.15, 0.35)  # the draw elbow stays out at shoulder height


def shoot(slow=1.0, shake=0.0, arrows=True):
    t = head_on(SIDE)
    low = (7.0, -3.0, -6.0)
    nocked = (4.2, -7.0, -6.5)
    d = lambda v: max(2, round(v * slow))
    a = 1 if arrows else 0
    return [
        F(d(16), **P((-5.5, -2.0, 2.5), low, bry=0.5, **t)),                                    # hand to the quiver
        F(d(10), **P((-5.0, -7.0, -3.0), (5.5, -5.0, -6.5), arrow=a, bry=0.2, **t)),            # the arrow comes out
        F(d(14), **P((nocked[0] - 3.6, nocked[1], nocked[2]), nocked, grab=1, arrow=2 * a, hx=0.35, **t)),  # nock
        F(d(8), **P((2.2, -9.8, -5.8), (11.5, -9.6, -5.4), grab=1, arrow=2 * a, **t)),          # raise
        F(d(8), **P((2.0, -11.0, -5.2), (14.2, -11.0, -4.2), grab=1, arrow=2 * a, pr=ELBOW, **t)),
        F(d(12), **P(ANCHOR, GRIP, grab=1, arrow=2 * a, pr=ELBOW, **t)),                        # full draw
        F(d(26), **P((ANCHOR[0], ANCHOR[1] + shake, ANCHOR[2]), (GRIP[0], GRIP[1] - shake, GRIP[2]), grab=1, arrow=2 * a, pr=ELBOW, **t)),  # hold
        F(2, **P(ANCHOR, GRIP, grab=1, arrow=2 * a, pr=ELBOW, **t)),
        F(d(18), **P((-3.2, -11.6, -3.6), (14.4, -10.4, -4.2), pr=ELBOW, **t)),                 # loose: the hand flies back
        F(d(16), **P((-5.5, -4.0, -2.0), (9.0, -4.0, -6.0), bry=0.4, **t)),                     # the bow comes down
    ]


# -- crossbow: positions are given on the weapon itself, so the hands stay on it
def xb(origin, rx, ry, rh_at, lh_at, lean=0.0, dy=0.0, **kw):
    """origin: the trigger in world-ish space (before the lean); rx/ry the weapon's world angles; rh_at/lh_at: points on the
    weapon (weapon-local), or ('body', point) for a hand off it."""
    un = rot_matrix(-lean, 0, 0)
    o = mv(un, (origin[0], origin[1] - dy, origin[2]))
    Rw = mm(rot_matrix(rx - lean, 0, 0), rot_matrix(0, ry, 0))

    def hand(a):
        if a[0] == "body":
            return a[1]
        return tuple(o[i] + mv(Rw, a)[i] for i in range(3))
    # ModelPart applies Rz*Ry*Rx: express Rw in that order
    ex, ey, ez = W._euler_zyx(Rw)
    assert abs(ez) < 0.7, ez
    return dict(rh=hand(rh_at), lh=hand(lh_at), xx=o[0], xy=o[1], xz=o[2], xrx=ex, xry=ey, xrz=ez, lean=lean, dy=dy, **kw)


AIM_T = 0.7
TRIG, FORE = (0.0, 2.0, 0.5), (0.5, 1.8, -5.0)


def crossbow_cycle():
    ground = dict(origin=(0.0, -2.5, -8.5), rx=1.4, ry=0.0)
    span_at = lambda z: ((-3.2, -0.5, z), (3.2, -0.5, z))
    rz, lz = XBOW["rest_z"], XBOW["latch_z"]
    r0, l0 = span_at(rz)
    r1, l1 = span_at(lz)
    chest = dict(origin=(-1.0, -6.0, -6.0), rx=0.1, ry=-0.2)
    aim = dict(origin=(-1.6, -11.3, -4.8), rx=0.0, ry=-AIM_T)
    legs = (0.25, -0.2)
    down = dict(hx=0.25, legs=legs, pr=(-1, 0.3, 0.2), pl=(1, 0.3, 0.2))
    return [
        F(14, **xb(**ground, rh_at=r0, lh_at=l0, lean=0.6, dy=2.6, **down)),                      # stirrup down, take the string
        F(16, **xb(**ground, rh_at=r1, lh_at=l1, lean=0.22, dy=0.6, latch=1, **down)),              # heave it to the nut
        F(14, **xb(**chest, rh_at=TRIG, lh_at=FORE, latch=1)),
        F(10, **xb(**chest, rh_at=("body", (-6.8, -2.0, -0.5)), lh_at=FORE, latch=1, hy=-0.4, hx=0.2)),  # a bolt from the case
        F(14, **xb(**chest, rh_at=(0.0, -1.2, -2.0), lh_at=FORE, latch=1, arrow=2, hx=0.35)),      # laid in the groove
        F(14, **xb(**aim, rh_at=TRIG, lh_at=FORE, latch=1, arrow=2, turn=AIM_T, hy=-AIM_T, hx=0.1)),
        F(30, **xb(**aim, rh_at=TRIG, lh_at=FORE, latch=1, arrow=2, turn=AIM_T, hy=-AIM_T, hx=0.15)),
        F(2, **xb(**aim, rh_at=TRIG, lh_at=FORE, latch=1, arrow=2, turn=AIM_T, hy=-AIM_T, hx=0.15)),
        F(6, **xb((-1.4, -12.0, -4.2), -0.12, -AIM_T, TRIG, FORE, turn=AIM_T, hy=-AIM_T, hx=0.05)),   # the kick
        F(18, **xb(**chest, rh_at=TRIG, lh_at=FORE, hy=-0.2)),
    ]


CROSS_REST = xb((-4.0, -5.0, -5.5), 0.45, 0.55, TRIG, FORE, latch=0)

BOWREST = P((-6.6, -1.4, -0.5), (7.6, -3.0, -2.0), bry=PI2)  # bow upright at the left side, string to the back


def k_longbow():
    return dict(rest=BOWREST, work=shoot())


def k_recruit():
    return dict(rest=BOWREST, work=shoot(1.35, 0.45))


def k_guildmaster():
    hold = lambda rh, **kw: dict(BOWREST, rh=rh, **kw)
    return dict(rest=BOWREST, work=[
        F(50, **hold((-5.5, -3.0, -1.5), hy=0.5, hx=0.05)),
        F(14, **hold((-3.5, -16.5, -5.5), hy=0.1, hx=-0.05, lean=0.04)),          # shades the eyes, reads the targets
        F(40, **hold((-3.5, -16.5, -5.5), hy=-0.45, hx=-0.05, lean=0.04)),
        F(12, **hold((-6.5, -9.5, -9.0), hy=-0.2, yaw=-0.1)),                     # points a fault out
        F(24, **hold((-6.5, -9.8, -9.0), hy=-0.2, yaw=-0.1)),
        F(30, **hold((-6.0, -3.5, 1.0), hy=0.0, pr=(-1, 0.2, 0.9))),
    ])


def k_crossbow():
    return dict(rest=CROSS_REST, work=crossbow_cycle())


def k_hunter():
    rest = P((-6.6, -1.4, -0.5), (6.6, -3.0, -2.0))
    look = P((1.0, -9.5, -6.5), (7.5, -9.0, -6.5), arrow=1, hx=0.3, hy=0.15)  # sights along a shaft, turning it
    return dict(rest=rest, work=[
        F(12, **look), F(26, **dict(look, rh=(1.0, -10.5, -6.5), lh=(7.5, -10.2, -6.5), wr=0.0)),
        F(24, **dict(look, hy=-0.1, hx=0.2)),
        F(14, **dict(rest, rh=(-3.5, -16.5, -5.5), hy=0.4, hx=-0.05, lean=0.05)),
        F(36, **dict(rest, rh=(-3.5, -16.5, -5.5), hy=-0.5, hx=-0.05, lean=0.05)),
        F(20, **dict(rest, rh=(-5.5, -2.0, 2.5))),
    ])


def k_instructor():
    rest = P((-6.4, -3.0, -2.5), (3.0, -2.0, 3.5), tr=(0.2, 0), pl=(1, 0.2, 0.9))
    t = head_on(SIDE)
    return dict(rest=rest, work=[
        F(30, **dict(rest, hy=0.4)),
        F(16, **dict(rest, rh=(-6.0, -9.0, -8.5), tr=(1.45, 0), hy=-0.1)),   # the rod points downrange
        F(30, **dict(rest, rh=(-5.0, -9.5, -8.8), tr=(1.3, -0.2), hy=-0.15)),
        F(14, **P((1.4, -11.3, -4.9), (14.4, -11.0, -3.8), tr=(0.1, 1.2), pr=ELBOW, **t)),   # shows the draw: elbow up
        F(30, **P((0.8, -11.4, -4.6), (14.4, -11.0, -3.8), tr=(0.1, 1.2), pr=(-1.0, -0.5, 0.3), **t)),
        F(20, **dict(rest, hy=0.0, dy=0.3)),
    ])


def k_fletcher():
    rest = P((-5.5, -3.5, -4.0), (5.0, -4.0, -6.0))
    base = P((-2.8, -5.5, -8.5), (5.0, -5.5, -8.5), tl=(0.0, math.pi), tr=(0.3, 0), lean=0.16, hx=0.42, pr=(-1, 0.8, 0.2))
    return dict(rest=dict(rest, tl=(0.0, math.pi)), work=[
        F(14, **base), F(12, **dict(base, rh=(-5.2, -5.5, -8.5))),         # lays the feather along the shaft
        F(8, **dict(base, rh=(-5.2, -6.5, -8.0), tr=(0.7, 0))),
        F(14, **dict(base, rh=(-2.8, -5.5, -8.5))),
        F(16, **dict(base, rh=(-3.8, -5.2, -8.5), hx=0.5)),
        F(20, **dict(base, lh=(4.0, -9.0, -8.0), rh=(-5.0, -3.0, -7.0), lean=0.02, hx=0.15)),  # holds it up to judge the line
        F(14, **base),
    ])


def k_bowyer():
    knife = lambda z, **kw: P((-4.5, -4.2, z), (4.5, -4.2, z), tr=(0, 0), pr=(-1, 0.4, 0.6), pl=(1, 0.4, 0.6), **kw)
    legs = (0.22, -0.18)
    return dict(rest=P((-6.0, -2.5, -2.0), (6.0, -2.5, -2.0)), work=[
        F(8, **knife(-9.5, lean=0.38, hx=0.4, legs=legs)),
        F(14, **knife(-6.0, lean=0.12, hx=0.4, dy=0.3, legs=legs)),     # a long shaving, pulled with the back
        F(8, **P((-4.5, -5.5, -8.0), (4.5, -5.5, -8.0), tr=(0, 0), lean=0.22, hx=0.4, legs=legs)),
        F(8, **knife(-9.5, lean=0.38, hx=0.4, legs=legs)),
        F(14, **knife(-6.0, lean=0.12, hx=0.4, dy=0.3, legs=legs)),
        F(16, **P((-5.0, -4.0, -5.0), (2.0, -2.0, -10.0), lean=0.4, hx=0.55, legs=legs)),  # thumbs the belly of the stave
    ])


def k_keeper():
    rest = P((-6.4, -2.5, -1.5), (7.0, -2.5, -4.0), tl=(0.35, 0.5))
    at = lambda rh, **kw: dict(rest, rh=rh, tr=(PI2, 0), **kw)
    return dict(rest=rest, work=[
        F(14, **at((-2.0, -8.0, -9.5), lean=0.12, hx=0.2, legs=(0.2, -0.15))),          # takes hold at the butt
        F(10, **at((-2.0, -8.0, -9.5), arrow=1, lean=0.16, hx=0.25, legs=(0.2, -0.15))),
        F(12, **at((-3.5, -8.0, -4.0), arrow=1, lean=-0.08, hx=0.2, legs=(0.2, -0.15))),  # and pulls, leaning back
        F(14, **at((3.0, -6.0, -7.0), arrow=1, hx=0.4)),                                  # into the bundle
        F(10, **at((1.0, -6.0, -7.0), hx=0.3)),
        F(12, **at((-3.0, -6.5, -9.0), lean=0.15, hx=0.35, legs=(0.2, -0.15))),
    ])


def k_falconer():
    out, near, high = (10.8, -5.0, -4.5), (5.0, -1.0, -7.5), (12.0, -9.5, -4.0)
    rest = P((-6.4, -2.0, -1.0), out)
    stroke = lambda y, **kw: P((2.6, y, -7.9), near, hy=0.15, hx=0.25, **kw)
    return dict(rest=rest, work=[
        F(36, **dict(rest, hy=0.7, hx=0.05)),
        F(14, **stroke(-6.0)), F(12, **stroke(-3.0)), F(14, **stroke(-6.0)), F(12, **stroke(-3.0)),   # strokes the breast
        F(14, **dict(rest, hy=0.6, hx=0.0)),
        F(10, **dict(rest, lh=high, hy=0.7, hx=-0.25, flap=1)),                                        # lifts the glove: she rouses
        F(24, **dict(rest, lh=high, hy=0.7, hx=-0.25, flap=1)),
        F(16, **dict(rest, hy=0.4)),
    ])


class Kind(W.Job):
    def __init__(self, id, label, palettes, build, poses, tool_r="arm", tool_l="up", **kw):
        p = poses() if poses else dict(rest=P((-6.4, -1.4, 0), (6.4, -1.4, 0)), work=[F(20)])
        super().__init__(id, label, palettes, build, p["rest"], p["work"], tool_r=tool_r, tool_l=tool_l, **kw)


# the order is ArcherKind's
KINDS = [
    Kind("guildmaster", "Guildmaster", GUILD, b_guildmaster, k_guildmaster, shirt_style="jerkin", gloves=True, hat_always=True, cuffs=True),
    Kind("longbow", "Longbow Archer", GUILD, b_longbow, k_longbow, tool_r="up", shirt_style="jerkin", gloves=True),
    Kind("crossbow", "Crossbow Marksman", GUILD, b_crossbow, k_crossbow, shirt_style="jerkin"),
    Kind("hunter", "Hunter", GUILD, b_hunter, k_hunter, tool_r="up", shirt_style="vest", gloves=True, hat_always=True, patches=True),
    Kind("instructor", "Range Instructor", GUILD, b_instructor, k_instructor, tool_r="up", shirt_style="jerkin", cuffs=True),
    Kind("fletcher", "Fletcher", CRAFT, b_fletcher, k_fletcher, tool_r="up", tool_l="up", rolled=True, apron_pocket=True),
    Kind("bowyer", "Bowyer", CRAFT, b_bowyer, k_bowyer, tool_r="up", rolled=True, apron_stain=True, patches=True),
    Kind("keeper", "Target Keeper", GUILD, b_keeper, k_keeper, tool_r="up", shirt_style="vest", patches=True),
    Kind("falconer", "Falconer", GUILD, b_falconer, k_falconer, shirt_style="jerkin", hat_always=True),
    Kind("recruit", "Recruit", GUILD, b_recruit, k_recruit, tool_r="up", shirt_style="plain", patches=True),
    Kind("target", "Archery Target", GUILD, b_target, None),
]
BY = {k.id: k for k in KINDS}
PEOPLE = KINDS[:-1]
for i, k in enumerate(KINDS):
    W.JOB_INDEX[k.id] = 40 + i  # seeds for the workers' variant(), clear of their own

ALL = {0: {}, 1: {}}
MODELS = {}


def skins_of(kind):
    return 1 if kind.id == "target" else SKINS


def genders_of(kind):
    return (0,) if kind.id == "target" else (0, 1)


def variant(kind, g, n):
    S = W.variant(kind, g, n)
    S.skirt = False  # nobody shoots in a skirt
    S.expr = ["focus", "content", "focus", "smirk", "focus"][(n + KINDS.index(kind)) % 5]  # alert, never sad
    if S.hair_style in ("long", "braid") and kind.id in ("longbow", "recruit", "keeper"):
        S.hair_style, S.fringe, S.sb, S.side, S.back = "tail", 3, 6, 5, 9  # tied back off the string
    if S.hair_style in ("bun", "curly") and S.hat_on:  # or it pokes through the hood or cap
        S.hair_style, S.fringe, S.sb, S.side, S.back = "short", 3, 7, 6, 9
    if kind.id == "guildmaster":
        grey = W.ramp(W.HAIRS["grey"], 5)
        S.age, S.hairr, S.greyr, S.expr = 2, grey, grey, "focus"
        S.beard, S.stubble = ("short" if g == 0 else "none"), False
        S.stache = g == 0
        S.scar = False
        S.hat_c = W.C["pine"]
        S.accent = W.C["leather"]
        S.eye = (104, 136, 150)
    if kind.id == "recruit":
        S.age, S.beard, S.stache, S.stubble, S.scar = 0, "none", False, False, False
        if S.hair in (W.HAIRS["grey"], W.HAIRS["white"]):
            S.hair = W.HAIRS["brown"]
            S.hairr = S.greyr = W.ramp(S.hair, 5)
    return S


def solve_frame(kind, g, fr, base):
    k = dict(base)
    k.update(fr)
    vec = W.solve_frame(kind, g, fr, base)
    return vec + [float(k.get(n, 0.0)) for n in EXTRA]


def solve_kind(kind, g):
    base = dict(rh=W.HANG_R, lh=W.HANG_L, lean=0.0, dy=0.0)
    base.update({n: v for n, v in kind.rest.items() if n in ("tr", "tl", "xx", "xy", "xz", "xrx", "xry", "xrz")})
    rest = dict(kind.rest)

    def look(hy, **kw):
        return dict(rest, hy=hy, **kw)
    idle = [F(60, **look(0.0, hx=0.02)), F(24, **look(0.55, hx=-0.05, legs=(0.07, -0.07))), F(40, **look(0.55, hx=-0.05, legs=(0.07, -0.07))),
            F(24, **look(-0.5, hx=0.03, legs=(-0.07, 0.07))), F(36, **look(-0.5, hx=0.03, legs=(-0.07, 0.07)))]
    return {0: [solve_frame(kind, g, f, base) for f in idle],
            1: [solve_frame(kind, g, F(20, **rest), base)],
            2: [solve_frame(kind, g, f, base) for f in kind.work]}


def build(kind, g):
    m = W.QModel(f"{kind.id}_{'mf'[g]}", (128, 128), K, lambda mat, q: m.painter(mat, q))
    if kind.id != "target":
        W.build_body(m, g)
    kind.build(m, g)
    return m


def prepare():
    java = re.findall(r'[A-Z_]+\("(\w+)"\)', (W.ROOT / "src/main/java/com/mechanical/capital/ArcherKind.java").read_text())
    assert java == [k.id for k in KINDS], (java, [k.id for k in KINDS])
    for kind in KINDS:
        for g in genders_of(kind):
            m = build(kind, g)
            keys = [c["key"] for p in m.parts for c in p["cubes"]]
            assert len(keys) == len(set(keys)), (kind.id, [k for k in keys if keys.count(k) > 1])
            MODELS[(kind.id, g)] = (m, W.pack_any(m))
            if kind.id != "target":
                ALL[g][kind.id] = solve_kind(kind, g)


def paint_skin(kind, g, n):
    m, uv = MODELS[(kind.id, g)]
    S = variant(kind, g, n)
    if kind.id != "target":
        S.covered = W.covered(m, S)
    m.painter = make_painter(S)
    return paint(m.parts, uv, m.size, K)


# ------------------------------------------------------------------------------------------------ output

def write_geometry():
    methods, cases = [], []
    for ki, kind in enumerate(KINDS):
        for g in genders_of(kind):
            m, uv = MODELS[(kind.id, g)]
            name = f"{kind.id}{'MF'[g]}"
            methods.append(java_method(name, m.parts, uv, m.size))
            cases.append(f"            case {ki * 2 + g} -> {name}();")
    cases.append(f"            case {(len(KINDS) - 1) * 2 + 1} -> targetM();")
    methods.append("    static LayerDefinition of(int kind, int gender) {\n        return switch (kind * 2 + gender) {\n" + "\n".join(cases)
                   + "\n            default -> throw new IllegalArgumentException();\n        };\n    }\n")
    write_java(JAVA / "CapitalArcherGeometry.java", "com.mechanical.client.capital", "CapitalArcherGeometry", "scripts/gen_capital_archers.py", methods)


def write_poses():
    NL = "\n"
    out = [f"""package com.mechanical.client.capital;

/**
 * GENERATED by scripts/gen_capital_archers.py. Do not edit. FRAMES[gender][kind][mode][frame][field]: mode 0 break, 1 on the move,
 * 2 work loop. Fields: {', '.join(FIELDS)}
 */
final class CapitalArcherPoses {{
    static final String[] KINDS = {{{", ".join(f'"{k.id}"' for k in KINDS)}}};
    static final int FIELDS = {len(FIELDS)};
    static final int {", ".join(f"{n.upper()} = {len(W.FIELDS) + i}" for i, n in enumerate(EXTRA))};
    static final float[][][][][] FRAMES = {{"""]
    for g in (0, 1):
        out.append("        {")
        for kind in PEOPLE:
            modes = ['"' + ";".join(",".join(f"{v:.4f}" for v in fr) for fr in ALL[g][kind.id][md]) + '"' for md in (0, 1, 2)]
            out.append(f"            kind( // {kind.id}{NL}                " + ("," + NL + "                ").join(modes) + "),")
        out.append("        },")
    out.append("""    };

    private static float[][][] kind(String... modes) {
        float[][][] out = new float[modes.length][][];
        for (int i = 0; i < modes.length; i++) {
            String[] frames = modes[i].split(";");
            out[i] = new float[frames.length][];
            for (int j = 0; j < frames.length; j++) {
                String[] vs = frames[j].split(",");
                out[i][j] = new float[vs.length];
                for (int k = 0; k < vs.length; k++) out[i][j][k] = Float.parseFloat(vs[k]);
            }
        }
        return out;
    }

    private CapitalArcherPoses() {}
}
""")
    (JAVA / "CapitalArcherPoses.java").write_text(NL.join(out), encoding="utf-8")


def egg():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(16):
        for x in range(16):
            dx, dy = (x - 7.5) / 6.2, (y - 8.6) / 7.4
            if dx * dx + dy * dy <= 1:
                t = 0.5 - 0.5 * (dx * 0.6 + dy * 0.8)
                base = W.C["leather"] if 9 <= y <= 11 else W.C["forest"]
                px[x, y] = (*lerp(shade(base, 0.6), shade(base, 1.5), t), 255)
                if h(x, y, 29) > 0.82 and y not in (9, 10, 11):
                    px[x, y] = (*W.C["bone"], 255)
    img.save(TEX / "item/capital_archer_spawn_egg.png")
    for folder, body in (("items", {"model": {"type": "minecraft:model", "model": "mechanical:item/capital_archer_spawn_egg"}}),
                         ("models/item", {"parent": "minecraft:item/generated", "textures": {"layer0": "mechanical:item/capital_archer_spawn_egg"}})):
        (A / folder / "capital_archer_spawn_egg.json").write_text(json.dumps(body, indent=2) + "\n", encoding="utf-8")


LINES = {
    "guildmaster": ("Stand still. Good. The Guild takes no new members while the Capital is closed. Come back when the gates open, and bring a steady hand.",
                    "I have hunted these hills thirty winters. No names go on my roll while the Capital is closed. Not yours either, not yet."),
    "longbow": ("Not across the line. A war bow does not care who wandered into it.", "Back, then the shoulders, then loose. Arms alone will not draw this bow for long."),
    "crossbow": ("Foot in the stirrup, back straight, haul. Slow to load, but it holds its aim while you breathe.", "One bolt, placed well. The Capital is closed for now, so I have time to place it."),
    "hunter": ("Deer move at dusk. With the gates shut I walk the walls instead of the woods.", "Read the ground first, the wind second. Shoot last."),
    "instructor": ("Elbow up. No, higher. Better. The recruits hear that a hundred times a day.", "No visitors on the range while the Capital is closed. Watch from there, if you stay quiet."),
    "fletcher": ("Three feathers, one cock feather out. Glue, bind, wait. Hurry it and the arrow wanders.", "Goose for the range, grey for the field. Mind the pot, the glue is hot."),
    "bowyer": ("Follow one growth ring down the back of the stave. Cut through it and the bow will tell you, loudly.", "This yew dried four years. It will not be rushed now, closed gates or open."),
    "keeper": ("Loose arrows stay on this side until I am back. That is the one rule.", "Half of these need new points. The other half need a better archer."),
    "falconer": ("Quietly. She does not care for strangers, and she is not wrong.", "I ask her to come back. She decides. Closed gates mean nothing to her."),
    "recruit": ("I hit the straw today. Twice. The instructor says that is a start.", "My arms are shaking. Do not tell anyone. The Guild is not taking more of us for now."),
}


def write_lang():
    p = A / "lang/en_us.json"
    t = p.read_text(encoding="utf-8")
    if '"entity.mechanical.capital_archer"' in t:
        return
    lines = ['  "entity.mechanical.capital_archer": "Capital Archer",', '  "item.mechanical.capital_archer_spawn_egg": "Capital Archer Spawn Egg",']
    for k in PEOPLE:
        for c, s in zip("ab", LINES[k.id]):
            lines.append(f'  "entity.mechanical.capital_archer.{k.id}.line.{c}": {json.dumps(s)},')
    eol = t.index("\n", t.index('"item.mechanical.capital_mage_spawn_egg"')) + 1
    t = t[:eol] + "\n".join(lines) + "\n" + t[eol:]
    json.loads(t)
    p.write_text(t, encoding="utf-8")


def write_all():
    out = TEX / "entity/capital/archer"
    out.mkdir(parents=True, exist_ok=True)
    for kind in KINDS:
        for g in genders_of(kind):
            for n in range(skins_of(kind)):
                paint_skin(kind, g, n).save(out / f"{kind.id}_{'mf'[g]}_{n}.png", optimize=True)
    write_geometry()
    write_poses()
    egg()
    write_lang()


# ------------------------------------------------------------------------------------------------ previews (the same maths as CapitalArcherModel)

def state_at(kind, g, mode, t):
    fr = ALL[g][kind.id][mode]
    t = t % sum(f[0] for f in fr)
    for i, f in enumerate(fr):
        if t < f[0] or i == len(fr) - 1:
            n = fr[(i + 1) % len(fr)]
            s = t / f[0]
            s = s * s * (3 - 2 * s)
            d = dict(zip(FIELDS, (a + (b - a) * s for a, b in zip(f, n))))
            d["arrow"] = f[FIELDS.index("arrow")]
            return d
        t -= f[0]


def sub(a, b):
    return [x - y for x, y in zip(a, b)]


def add(a, b):
    return [x + y for x, y in zip(a, b)]


def tr(R):
    return W.transpose(R)


def aim(v):
    """(x, z) rotations turning +y onto v."""
    n = math.sqrt(sum(a * a for a in v)) or 1.0
    return W._dir_angles([a / n for a in v]), n


def posed(kind, g, mode, t):
    s = state_at(kind, g, mode, t)
    m = MODELS[(kind.id, g)][0]
    L = BODY[g]["l"]
    dy = s["dy"]
    turn = s["turn"]
    hr, kr = W.knees(max(0.0, dy), s["legr"], L)
    hl, kl = W.knees(max(0.0, dy), s["legl"], L)
    lean = s["lean"]
    # the stance turns hips and shoulders together; the lean is about the turned hips
    BR = mm(rot_matrix(0, turn + s["yaw"], 0), rot_matrix(lean, 0, 0))
    brot = W._euler_zyx(BR)
    P_ = {"body": ((0, dy, 0), brot), "head": ((0, 0, 0), (s["hx"], s["hy"], 0)),
          "right_arm": ((0, 0, 0), (s["rax"], s["ray"], s["raz"])), "right_fore": ((0, 0, 0), (s["rfx"], s["rfy"], s["rfz"])),
          "left_arm": ((0, 0, 0), (s["lax"], s["lay"], s["laz"])), "left_fore": ((0, 0, 0), (s["lfx"], s["lfy"], s["lfz"])),
          "tool_r": ((0, 0, 0), (s["trx"], s["try"], s["trz"])), "tool_l": ((0, 0, 0), (s["tlx"], s["tly"], s["tlz"])),
          "right_leg": ((0, dy, 0), (hr, turn, 0.06 * (turn > 0.3))), "left_leg": ((0, dy, 0), (hl, turn, -0.06 * (turn > 0.3))),
          "right_shin": ((0, 0, 0), (kr, 0, 0)), "left_shin": ((0, 0, 0), (kl, 0, 0)),
          "apron_low": ((0, 0, 0), (-lean * 0.7, 0, 0)), "tails": ((0, 0, 0), (-lean * 0.6, 0, 0)), "cloak": ((0, 0, 0), (0.1 - min(0.0, -lean) * 0.2, 0, 0)),
          "bow": ((0, 0, 0), (0, s["bry"], 0)), "xbow": ((s["xx"], s["xy"], s["xz"]), (s["xrx"], s["xry"], s["xrz"])),
          "wing_r": ((0, 0, 0), (0, 0, 2.1 * s["flap"])), "wing_l": ((0, 0, 0), (0, 0, -2.1 * s["flap"]))}
    # legs stand under the turned hips
    for nm in ("right_leg", "left_leg"):
        p = next((p for p in m.parts if p["name"] == nm), None)
        if p:
            px, py, pz = p["pivot"]
            q = mv(rot_matrix(0, turn, 0), (px, 0, pz))
            P_[nm] = ((q[0] - px, dy, q[2] - pz), P_[nm][1])
    names = {p["name"] for p in m.parts}
    hidden = set()
    strings = None
    if "bow" in names or "xbow" in names:
        home = "bow" if "bow" in names else "xbow"
        HR, ht = world(m.parts, home, P_)
        if home == "bow":
            seg = BOWS[{"guildmaster": "great", "longbow": "long", "recruit": "short"}[kind.id]][0]
            rest = [-BRACE, 0.0, 0.0]
            _, rh = world(m.parts, "tool_r", P_)
            pull_hand = mv(tr(HR), sub(rh, ht))
            nock = [a + (b - a) * s["grab"] for a, b in zip(rest, pull_hand)]
            bend = REST_BEND + DRAW_BEND * max(0.0, min(1.0, (-nock[0] - BRACE) / FULL_PULL))
            tips = []
            for nm, sg in (("up", -1), ("lo", 1)):
                P_[f"limb_{nm}"] = ((0, 0, 0), (0, 0, sg * bend))
                P_[f"tip_{nm}"] = ((0, 0, 0), (0, 0, sg * bend))
                R1 = rot_matrix(0, 0, sg * bend)
                R2 = mm(R1, R1)
                tips.append(add(add([0, sg * 1.5, 0], mv(R1, [0, sg * seg, 0])), mv(R2, [0, sg * (seg - 0.5), 0])))
            # a strung bow's string lies straight between its tips until it is drawn
            rest[0] = tips[0][0]
            nock = [a + (b - a) * s["grab"] for a, b in zip(rest, pull_hand)]
            if "on_string" in names:
                P_["on_string"] = (tuple(nock), (0, 0, 0))
        else:
            tips = [[-XBOW["tip_x"], 0.25, XBOW["tip_z"]], [XBOW["tip_x"], 0.25, XBOW["tip_z"]]]
            nock = [0.0, -0.5, XBOW["tip_z"] + 0.0 + (XBOW["latch_z"] - XBOW["tip_z"]) * s["latch"]]
            if mode == 2 and s["latch"] < 1:  # hauling: the string is where the hands are
                _, rh = world(m.parts, "tool_r", P_)
                z = mv(tr(HR), sub(rh, ht))[2]
                if s["lean"] > 0.3:
                    nock[2] = max(XBOW["tip_z"], min(XBOW["latch_z"], z))
            P_["on_string"] = ((0.0, -1.0, nock[2]), (0, 0, 0))
        strings = (home, tips, nock)
        if s["arrow"] < 1.5:
            hidden.add("on_string")
    if s["arrow"] < 0.5 or s["arrow"] > 1.5:
        hidden.add("harrow")
    return P_, hidden, strings


def render(kind, g, n, mode, t, yaw, cell=(300, 380), pitch=0.1, zoom=42.0, centre=(0.0, 5.0, -2.0), cache={}):
    m, uv = MODELS[(kind.id, g)]
    key = (kind.id, g, n)
    if key not in cache:
        cache[key] = paint_skin(kind, g, n)
    skin = cache[key]
    if kind.id == "target":
        arr = texels(m.parts, uv, K, skin, None, None)
    else:
        P_, hidden, strings = posed(kind, g, mode, t)
        parts = [p for p in m.parts if p["name"] not in hidden and not p["name"].startswith("string_")
                 and not (mode == 1 and (p["name"] == "site"))]
        arr = texels(parts, uv, K, skin, None, P_)
        if strings:
            home, tips, nock = strings
            HR, ht = world(m.parts, home, P_)
            pts = [add(mv(HR, [a + (b - a) * i / 60 for a, b in zip(tip, nock)]), ht) for tip in tips for i in range(61)]
            pos, nrm, col, two = arr
            n_ = len(pts)
            arr = (np.concatenate([pos, pts]), np.concatenate([nrm, np.zeros((n_, 3))]), np.concatenate([col, np.tile((214, 204, 178), (n_, 1))]),
                   np.concatenate([two, np.ones(n_, bool)]))
    return view(*arr, yaw, pitch, cell[1] / zoom, cell, K, np.array(centre))


def sheet(cells, cols, path, title):
    cw, ch = cells[0][1].size
    rows = (len(cells) + cols - 1) // cols
    out = Image.new("RGB", (cw * cols, ch * rows + 22), (24, 20, 22))
    d = ImageDraw.Draw(out)
    d.text((6, 6), title, fill=(235, 225, 210))
    for i, (label, img) in enumerate(cells):
        x, y = (i % cols) * cw, 22 + (i // cols) * ch
        out.paste(img, (x, y))
        d.text((x + 5, y + 4), label, fill=(235, 225, 210))
    out.save(path)


def previews(d):
    d.mkdir(parents=True, exist_ok=True)
    when = dict(guildmaster=70, longbow=72, crossbow=80, hunter=20, instructor=56, fletcher=20, bowyer=14, keeper=30, falconer=130, recruit=96)
    sheet([(f"{k.id} {'mf'[g]}", render(k, g, (i + g) % SKINS, 2, when[k.id], -0.7 if k.id in ("longbow", "recruit") else 0.55, (250, 340)))
           for g in (0, 1) for i, k in enumerate(PEOPLE)], len(PEOPLE), d / "montage.png", "Archery Guild at work (men above, women below)")
    gm = BY["guildmaster"]
    sheet([(lbl, render(gm, 0, 0, md, t, yaw, (300, 440))) for lbl, md, t, yaw in (
        ("front", 0, 0, 0.0), ("three-quarter", 0, 0, 0.7), ("bow side", 0, 0, 1.5708), ("back", 0, 0, 3.1416), ("shading eyes", 2, 70, 0.5), ("pointing", 2, 130, 0.6))],
        6, d / "guildmaster.png", "Guildmaster")
    faces = []
    for g in (0, 1):
        for n in range(SKINS):
            m, uv = MODELS[("guildmaster", g)]
            hp = [dict(p, parent=None if p["name"] == "head" else p["parent"]) for p in m.parts if p["name"] in ("head", "plume")]
            arr = texels(hp, uv, K, paint_skin(gm, g, n), None, None)
            faces.append((f"{'mf'[g]}{n}", view(*arr, 0.3, 0.05, 17.0, (260, 260), K, np.array([0.0, -15.5, 0.0]))))
    sheet(faces, SKINS, d / "guildmaster_face.png", "Guildmaster faces (m0 is the one set at the guild)")
    for k in PEOPLE:
        fr = ALL[0][k.id][2]
        starts = np.cumsum([0] + [f[0] for f in fr[:-1]])
        yaw = -1.15 if k.id in ("longbow", "recruit") else -1.0 if k.id in ("crossbow", "fletcher", "bowyer") else 0.5 if k.id == "falconer" else 0.9
        cells = [(f"frame {i}", render(k, 0, 1, 2, float(t), yaw, (300, 380))) for i, t in enumerate(starts)]
        sheet(cells, 5, d / f"work_{k.id}.png", f"{k.label}: work key frames")
        sheet([(f"{'mf'[g]} {lbl}", render(k, g, 2, md, 0, yw, (220, 320))) for g in (0, 1) for lbl, md, yw in
               (("stand", 0, 0.0), ("3/4", 0, 0.8), ("side", 0, -1.57), ("back", 1, 3.14))], 4, d / f"stand_{k.id}.png", k.label)
        sheet([(f"{'mf'[g]}{n}", render(k, g, n, 0, 0, 0.35, (200, 300))) for g in (0, 1) for n in range(SKINS)], SKINS, d / f"skins_{k.id}.png", k.label)
    sheet([(lbl, render(BY["target"], 0, 0, 0, 0, y, (320, 380))) for lbl, y in (("front", 0.0), ("3/4", 0.8), ("side", 1.57))], 3, d / "target.png", "Straw target")


def main():
    prepare()
    write_all()
    if "--preview" in sys.argv:
        previews(Path(sys.argv[sys.argv.index("--preview") + 1]))


if __name__ == "__main__":
    main()
