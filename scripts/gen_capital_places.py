"""The people of the Capital's special places (capital/CapitalTownsperson.java, capital/TownRole.java): bank, ordering hall, library,
arena, prison, barracks, stables, travel quay, inns, thieves' market and slum. Built on gen_capital_workers.py (body, faces, painter,
IK, key frames, preview renderer); this adds the roles, their props and the seated poses. Writes:
- client/capital/CapitalPlacesGeometry.java, CapitalPlacesPoses.java, textures/entity/capital/places/<role>_<m|f>_<n>.png, the egg,
  and (once) the lang lines.
- --preview <dir>: a montage per place, work strips, break poses, face close-ups.
Run: python scripts/gen_capital_places.py   (add --preview <dir>)
"""
import math
import re
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
import gen_capital_workers as W  # noqa: E402
from box_paint import h, java_method, lerp, shade, write_java  # noqa: E402

at, ramp, light, cloth, C, BODY = W.at, W.ramp, W.light, W.cloth, W.C, W.BODY
box, ub, table, apron, hands, two, F, pal = W.box, W.ub, W.table, W.apron, W.hands, W.two, W.F, W.pal
SKINS = 4
ST = W.ST
_worker_painter = W.make_painter

# ------------------------------------------------------------------------------------------------ materials

COIN = ramp((166, 140, 90))
DULL_BRASS = ramp((138, 112, 70))  # little gold: tarnished
LUTE = ramp((168, 112, 62))
CARD = ramp((214, 204, 176))


def painter(S):
    """The worker painter plus these people's materials, quilting, wear, rags and bare feet."""
    base = _worker_painter(S)
    role = S.job
    robe_c = S.apron or S.accent

    def colour(mat, q):
        f = light(q, 0.8)
        if mat == "robe":
            if q.face == "top":
                return None
            c = cloth(robe_c, q, lo=0.72)
            if q.face == "front" and abs(q.x) < 0.5:
                c = shade(c, 0.6)  # the opening
            if q.y > q.box[1] + q.box[4] - 1.0:
                c = shade(S.accent, 0.55 + 0.3 * f)  # the hem
            return wear(c, q)
        if mat == "cloak":
            return wear(cloth(robe_c, q, lo=0.7), q)
        if mat in ("brass", "bell"):
            return at(DULL_BRASS, 0.35 + 0.55 * f)
        if mat == "coin":
            return at(COIN, 0.3 + 0.55 * f + (0.18 if (q.i + q.j) % 3 == 0 else 0))
        if mat == "lute":
            if q.face == "front" and q.fw > 8 and (q.i - q.fw / 2 + 0.5) ** 2 + (q.j - q.fh / 2 + 0.5) ** 2 < 5:
                return (48, 30, 20)  # the sound hole
            return at(LUTE, 0.4 + 0.45 * f + (0.1 if q.i % 3 == 0 else 0))
        if mat == "string":
            return (214, 206, 186)
        if mat == "card":
            if q.face in ("front", "back", "top") and q.i == q.fw // 2 and q.j == q.fh // 2:
                return (140, 40, 36)
            return at(CARD, 0.65 + 0.3 * f - (0.25 if q.i == 0 else 0))
        if mat == "die":
            return (60, 50, 40) if (q.i, q.j) == (0, 0) else (222, 214, 190)
        if mat == "map":
            if q.face not in ("top", "front", "back"):
                return at(W.PAPER, 0.5)
            u, v = q.i, q.j
            if abs(v - q.fh / 2 - 2.5 * math.sin(u * 0.45)) < 0.8:
                return (86, 112, 130)  # the river
            if h(u // 2, v // 2, 91) > 0.82:
                return (122, 96, 64)  # blocks of houses
            if u in (1, q.fw - 2) or v in (1, q.fh - 2):
                return (110, 80, 52)  # the wall
            return at(W.PAPER, 0.7 + 0.2 * f)
        if mat == "books":
            cols = [(116, 52, 40), (62, 78, 58), (60, 62, 88), (140, 108, 70), (82, 58, 40), (150, 132, 100)]
            c = cols[(q.i // 2 + int(q.box[1]) + int(q.box[0])) % 6]
            if q.face == "top":
                return at(W.PAPER, 0.55)
            return shade(c, (0.7 if q.i % 2 else 1.0) * (0.75 + 0.35 * f) * (1.3 if q.j in (1, q.fh - 2) else 1.0))
        c = base(mat, q)
        if c is None:
            return None
        if role.bare and mat == "shin" and q.y + math.floor(BODY[S.gender]["l"]) / 2 > BODY[S.gender]["l"] - 2.5:
            return shade(S.sk(-0.14 - (0.14 if h(q.i, q.j, 93) > 0.75 else 0)), light(q, 0.85))  # bare, dirty feet
        if role.quilt and mat in ("torso", "arm", "bust") and not (mat == "torso" and q.y + BODY[S.gender]["bh"] > BODY[S.gender]["bh"] - 2):
            c = shade(c, 0.74 if (q.i % 4 == 0 or (q.j + q.i // 4 * 3) % 7 == 0) else 1.04)  # quilted gambeson
        if mat in ("torso", "bust", "arm", "fore", "leg", "shin", "skirt", "apron", "hat", "hat2", "hat_felt", "sack"):
            c = wear(c, q)
            if role.rags and mat in ("torso", "arm", "leg", "skirt"):
                if h(q.i // 2, q.j // 2, 95) > 0.9:
                    c = shade(S.sk(-0.18), 0.9) if mat != "skirt" else shade(c, 0.45)  # a tear
                elif h(q.i // 3, q.j // 3, 96) > 0.84:
                    c = shade((112, 96, 74), (0.7 if q.i % 3 == 0 or q.j % 3 == 0 else 0.95))  # a stitched patch
        return c

    def wear(c, q):
        n = h(q.i // 2, q.j // 2, 97 + S.idx)
        if n > 0.93:
            c = shade(c, 0.86)
        elif n < 0.05:
            c = shade(c, 1.12)  # rubbed thin
        if role.rags and h(q.i, q.j, 98) > 0.8:
            c = shade(c, 0.8)
        return c

    return colour


# ------------------------------------------------------------------------------------------------ roles

class Role(W.Job):
    def __init__(self, id, place, label, palettes, build, rest, work, lines, brk=None, seat=0, bare=False, rags=False, quilt=False,
                 skirted=True, tune=None, **kw):
        super().__init__(id, label, palettes, build, rest, work, **kw)
        self.place, self.lines, self.brk, self.seat = place, lines, brk, seat
        self.bare, self.rags, self.quilt, self.skirted, self.tune = bare, rags, quilt, skirted, tune


ROLES = []


def role(*a, **k):
    ROLES.append(Role(*a, **k))


def pals(*rows):
    """(shirt, trousers, apron/robe or None, hat, accent) per skin."""
    return [pal(*r) for r in rows]


# ---- shared pieces

def robe(m, g, long=9.0):
    """A long gown or coat: a skirt part (the model swings it with the legs)."""
    if "skirt" not in m.by:
        m.part("skirt", "body", (0, 0, 0))
    w = BODY[g]["bw"] + 1.0
    box(m, "skirt", "robe", -w / 2, -2.0, -3.0, w, long, 6.5, key="robe")


def cloak(m, g, length=15.0):
    B = BODY[g]
    box(m, "body", "cloak", -B["bw"] / 2 - 1.0, -B["bh"] - 0.25, 2.25, B["bw"] + 2.0, length, 1.0, key="cloak_back")
    box(m, "body", "cloak", -B["bw"] / 2 - 0.5, -B["bh"] - 0.5, -2.5, B["bw"] + 1.0, 2.0, 5.0, key="cloak_yoke")


def belt_side(m, g, mat, side, y, w, hh, d, key):
    x = BODY[g]["bw"] / 2 - 0.5 if side > 0 else -BODY[g]["bw"] / 2 - w + 0.5
    box(m, "body", mat, x, y, -d / 2, w, hh, d, key=key)


def chain(m, g):
    bh = BODY[g]["bh"]
    for i, (x, y) in enumerate(((-3.0, 0.5), (-2.25, 1.75), (-1.25, 2.75), (0.25, 2.75), (1.25, 1.75), (2.0, 0.5))):
        box(m, "body", "brass", x, -bh + y, -3.5 if g else -2.75, 1.0, 1.0, 0.5, key=f"chain{i}")


def bench(m, w=14.0, z0=-1.0, d=5.0):
    ub(m, "plank", -w / 2, 3.0, z0, w, 1.25, d, "bench_top")
    for i, x in enumerate((-w / 2 + 0.5, w / 2 - 1.5)):
        ub(m, "dwood", x, 0, z0 + 0.5, 1.0, 3.0, d - 1.0, f"bench_leg{i}")


def site_seat(m, with_table=True):
    W.site(m)
    bench(m)
    if with_table:
        table(m, -9, 9, -16, -5, 10.0, "tbl", topmat="plank")


def counter(m, top=14.0):
    ub(m, "dwood", -11, 0, -13, 22, top - 1.5, 6, "counter")
    ub(m, "plank", -11.5, top - 1.5, -13.5, 23, 1.5, 8, "counter_top")
    ub(m, "iron", -11.1, 4, -13.1, 22.2, 1.0, 6.2, "counter_band")


def lectern(m, board="plank", w=13.0):
    ub(m, "dwood", -1.5, 0, -12, 3, 12.5, 3, "lect_post")
    ub(m, "dwood", -4, 0, -13, 8, 1.0, 5, "lect_foot")
    m.part("lect", "site", (0, -13.5, -10.5), (-0.3, 0, 0))
    box(m, "lect", board, -w / 2, -0.5, -4.0, w, 1.0, 8.0, key="lect_board")
    box(m, "lect", "dwood", -w / 2, -1.25, 3.5, w, 1.0, 0.75, key="lect_lip")


def mug(m, part="tool_r"):
    box(m, part, "wood", -1.5, -3.0, -1.5, 3.0, 4.0, 3.0, key="mug")
    box(m, part, "iron", -1.75, -2.0, -1.75, 3.5, 0.5, 3.5, key="mug_band")


def quill(m):
    box(m, "tool_r", "dwood", -0.25, -3.0, -0.25, 0.5, 4.0, 0.5, key="quill_shaft")
    box(m, "tool_r", "linen", -0.75, -6.5, -0.25, 1.0, 3.5, 0.5, key="quill_vane")


def tasks(m, n=2):
    for t in range(n):
        for p in ("tool_r", "tool_l", "site"):
            if p in m.by:
                m.part(f"{p}_t{t}", p, (0, 0, 0))


def sheathed(m, g):
    belt_side(m, g, "leather", 1, -1.0, 1.5, 9.0, 1.5, "scabbard")
    belt_side(m, g, "iron", 1, -3.5, 1.5, 2.5, 1.0, "hilt")


def seated(**kw):
    """The legs of one sitting on a bench (thighs level, shins down; the model and the preview read this from the hip angle)."""
    return dict(dict(dy=5.0, legs=(-1.52, -1.52)), **kw)


def sit(rh, lh, **kw):
    return seated(**hands(rh, lh, **kw))


def floor_sit(rh, lh, **kw):
    return dict(dict(dy=8.5, legs=(-1.55, -2.15)), **hands(rh, lh, **kw))


def behind(**kw):
    """Hands clasped at the back."""
    return hands((-1.5, -2.0, 3.5), (1.5, -2.0, 3.5), pr=(-1.0, 0.2, 0.6), pl=(1.0, 0.2, 0.6), **kw)


def breaks(*frames):
    return [F(d, **p) for d, p in frames]


# ==================================================================================== BANK

def b_banker(m, g):
    robe(m, g, 10.5)
    W.hat_beret(m)
    chain(m, g)
    # an open ledger held in the left hand
    box(m, "tool_l", "leather", -3.5, -0.5, -2.5, 7.0, 0.75, 5.0, key="ledger_cover")
    box(m, "tool_l", "page", -3.25, -1.0, -2.25, 6.5, 0.5, 4.5, key="ledger_pages")
    belt_side(m, g, "leather", -1, -1.0, 2.0, 3.5, 2.5, "purse")


BK = hands((-6.0, -2.0, -1.0), (3.0, -5.5, -6.5), tl=(0.35, 0))
role("banker", "bank", "Banker", pals(("cream", "charcoal", "plum", "black", "mustard"), ("oat", "dbrown", "navy", "navy", "oat"),
                                      ("white", "charcoal", "moss", "dbrown", "tan"), ("cream", "slate", "charcoal", "plum", "rust")), b_banker, BK,
     [F(40, **dict(BK, hx=0.3)), F(10, **hands((-2.0, -12.0, -5.5), (3.0, -5.5, -6.5), tl=(0.35, 0), hx=0.15)),
      F(34, **hands((-2.0, -12.2, -5.5), (3.0, -5.5, -6.5), tl=(0.35, 0), hx=-0.05, hy=0.2)),
      F(12, **hands((-1.0, -6.5, -8.0), (3.0, -5.5, -6.5), tl=(0.35, 0), hx=0.35)),
      F(24, **hands((-5.5, -7.0, -7.0), (3.0, -5.5, -6.5), tl=(0.35, 0), hy=-0.25))],
     ("Coin is only a promise, stamped. The exchange opens when the crown says it may.",
      "Come back with something to deposit. Until the Capital opens, I only count what is already here."),
     carry=BK, tool_l="up", idle="look", free="r", cuffs=True, hat_always=True, glasses=True, skirted=True)


def b_clerk(m, g):
    robe(m, g, 4.0)
    quill(m)
    W.hat_cap(m, "hat", rise=1.0)
    site_seat(m)
    ub(m, "leather", -4.5, 10.0, -12, 9, 0.75, 6, "ledger")
    ub(m, "page", -4.0, 10.75, -11.75, 8, 0.5, 5.5, "ledger_open")
    ub(m, "ink", -7.5, 10.0, -9, 2, 2.0, 2, "inkpot")
    ub(m, "scroll", 5.5, 10.0, -14, 3, 2.0, 7, "rolls")
    ub(m, "coin", -7.0, 10.0, -14, 2, 2.5, 2, "coins")


WR = sit((-2.0, -6.0, -8.0), (3.5, -5.0, -7.0), tr=(0.6, 0), lean=0.2, hx=0.45)
role("clerk", "bank", "Bank clerk", pals(("cream", "charcoal", "slate", "charcoal", "grey"), ("white", "dbrown", "brown", "dbrown", "tan"),
                                         ("oat", "slate", "navy", "navy", "cream"), ("cream", "brown", "olive", "moss", "oat")), b_clerk,
     sit((-3.0, -5.0, -7.0), (3.5, -5.0, -7.0), tr=(0.6, 0), lean=0.05),
     [F(7, **WR), F(7, **sit((-0.5, -6.0, -8.0), (3.5, -5.0, -7.0), tr=(0.6, 0), lean=0.2, hx=0.45)),
      F(7, **WR), F(7, **sit((0.5, -5.8, -8.2), (3.5, -5.0, -7.0), tr=(0.6, 0), lean=0.2, hx=0.45)),
      F(14, **sit((-6.0, -7.0, -8.0), (3.5, -5.0, -7.0), tr=(0.3, 0), lean=0.15, hx=0.4, hy=0.4)),
      F(16, **sit((-2.5, -6.5, -7.5), (3.5, -5.0, -7.0), tr=(0.6, 0), lean=0.1, hx=0.1))],
     ("Please wait. The column must balance before I may look up.", "Every deposit is written twice. Trust, but copy."),
     brk=breaks((50, sit((-3.0, -5.0, -7.0), (3.5, -5.0, -7.0), tr=(0.6, 0), hy=0.4, lean=-0.05)),
                (20, sit((-7.0, -16.0, -1.0), (7.0, -16.0, -1.0), tr=(0.2, 0), lean=-0.15, hx=-0.3, pr=(-1.0, 0.3, 0.0), pl=(1.0, 0.3, 0.0))),
                (40, sit((-3.0, -5.0, -7.0), (3.5, -5.0, -7.0), tr=(0.6, 0), hy=-0.3))),
     seat=1, tool_r="up", cuffs=True, hat_always=True, glasses=True, shirt_style="vest")


def b_counter(m, g):
    apron(m, g, drop=4.0, top=3.0)
    box(m, "head", "hat2", -4.5, -7.5, -4.5, 9, 1.25, 9, key="hat_band_c")
    box(m, "tool_r", "coin", -0.75, 0.75, -0.75, 1.5, 0.5, 1.5, key="coin_hand")
    W.site(m)
    counter(m, 13.0)
    ub(m, "dwood", 5.0, 13.0, -12.0, 4, 0.75, 4, "sc_foot")
    ub(m, "brass", 6.5, 13.75, -10.5, 1, 5.5, 1, "sc_post")
    m.part("beam", "site", (7.0, -19.5, -10.0))
    box(m, "beam", "brass", -5.0, -0.5, -0.5, 10, 0.75, 1, key="sc_beam")
    for i, x in enumerate((-5.0, 4.0)):
        box(m, "beam", "iron", x + 0.25, 0.25, -0.25, 0.5, 4.0, 0.5, key=f"sc_cord{i}")
        box(m, "beam", "brass", x - 1.0, 4.25, -1.5, 3.0, 0.75, 3.0, key=f"sc_pan{i}")
    box(m, "beam", "coin", -5.0, 3.25, -0.5, 1.5, 1.0, 1.5, key="sc_load")
    for i, (x, z, hh) in enumerate(((-8.5, -10.5, 3.0), (-6.5, -9.0, 2.0), (-8.0, -8.0, 1.0))):
        ub(m, "coin", x, 13.0, z, 1.5, hh, 1.5, f"stack{i}")
    ub(m, "leather", -10.5, 13.0, -13.0, 4, 3, 3, "bag")


SC = dict(lh=(4.0, -4.5, -7.0), lean=0.08)
role("moneycounter", "bank", "Money counter", pals(("cream", "dbrown", "bark", "dbrown", "rust"), ("oat", "charcoal", "charcoal", "plum", "plum"),
                                                   ("white", "slate", "brown", "slate", "navy"), ("tan", "dbrown", "moss", "olive", "moss")), b_counter,
     hands((-4.0, -4.5, -7.0), (4.0, -4.5, -7.0), lean=0.05),
     [F(9, **dict(SC, rh=(-6.5, -4.0, -8.0), hx=0.5, aux=(0, 0, 0.22))), F(12, **dict(SC, rh=(2.0, -8.0, -9.0), hx=0.3, aux=(0, 0, 0.22))),
      F(10, **dict(SC, rh=(2.0, -6.5, -9.0), hx=0.4, aux=(0, 0, -0.14))), F(12, **dict(SC, rh=(-2.0, -7.0, -7.5), hx=0.15, hy=0.25, aux=(0, 0, 0.08))),
      F(22, **dict(SC, rh=(-2.5, -11.5, -5.5), hx=0.1, hy=0.3, aux=(0, 0, 0.0))),
      F(9, **dict(SC, rh=(-6.5, -4.0, -8.0), hx=0.5, aux=(0, 0, 0.12)))],
     ("Clipped coin weighs light. My scales have caught better liars than you.", "Silver by weight, copper by count. Nothing changes hands until the gates open."),
     carry=hands((-5.5, -3.0, -2.0), (5.5, -3.0, -2.0)), tool_r="arm", idle="stretch", free=None, rolled=True, shirt_style="vest", hat_always=True)


def b_bankguard(m, g):
    B = BODY[g]
    box(m, "head", "iron", -4.75, -9.5, -4.75, 9.5, 3.0, 9.5, key="helm")
    box(m, "head", "iron", -5.5, -7.0, -5.5, 11, 0.75, 11, key="helm_brim")
    box(m, "head", "iron", -3.0, -10.5, -3.0, 6, 1.0, 6, key="helm_top")
    robe(m, g, 4.5)
    box(m, "body", "leather", -B["bw"] / 2 - 0.25, -4.0, -2.5, B["bw"] + 0.5, 1.0, 5.0, key="baldric")
    sheathed(m, g)
    box(m, "tool_r", "dwood", -0.5, -14.0, -0.5, 1.0, 31.0, 1.0, key="spear")
    box(m, "tool_r", "iron", -0.75, -15.5, -0.75, 1.5, 1.5, 1.5, key="spear_socket")
    box(m, "tool_r", "steel", -0.25, -20.5, -1.25, 0.5, 5.0, 2.5, key="spear_head")


GD = hands((-6.5, -6.0, -4.5), (6.5, -1.5, -0.5), tr=(0.0, 0))
role("bankguard", "bank", "Bank guard", pals(("slate", "charcoal", "slate", "grey", "dbrown"), ("grey", "dbrown", "charcoal", "grey", "bark"),
                                             ("navy", "charcoal", "navy", "grey", "dbrown"), ("olive", "dbrown", "bark", "grey", "brown")), b_bankguard, GD,
     [F(60, **dict(GD, hy=0.0)), F(30, **dict(GD, hy=0.6)), F(40, **dict(GD, hy=0.6)), F(30, **dict(GD, hy=-0.6)), F(30, **dict(GD, hy=-0.6)),
      F(14, **hands((-6.5, -6.0, -4.5), (5.0, -2.5, -3.5), tr=(0.0, 0), hy=0.0, legs=(0.1, -0.1))),
      F(20, **hands((-6.5, -6.0, -4.5), (5.0, -2.5, -3.5), tr=(0.12, 0), dy=0.25, legs=(0.1, -0.1)))],
     ("Eyes open, hands off the counter. That is all the welcome the bank gives.", "I've stood at this door through two winters. You can stand elsewhere."),
     carry=GD, tool_r="up", idle="look", free="l", gloves=True, quilt=True, skirted=False, hat_always=True)

# ==================================================================================== ORDERING HALL


def b_orderclerk(m, g):
    apron(m, g, drop=3.0, top=3.5)
    W.hat_beret(m)
    box(m, "tool_r", "dwood", -0.75, -3.0, -0.75, 1.5, 3.0, 1.5, key="stamp_grip")
    box(m, "tool_r", "brass", -1.25, 0.0, -1.25, 2.5, 1.0, 2.5, key="stamp_face")
    box(m, "tool_l", "paper", -2.0, -4.0, -0.25, 4.0, 5.0, 0.5, key="slip")
    belt_side(m, g, "scroll", -1, -4.0, 2.0, 5.0, 2.0, "orders")
    W.site(m)
    lectern(m)
    box(m, "lect", "page", -5.0, -1.0, -3.0, 6.0, 0.5, 6.0, key="orderbook")
    box(m, "lect", "meat", 2.5, -1.25, -1.0, 2.0, 0.75, 2.0, key="wax")
    ub(m, "crate", 8, 0, -12, 6, 6, 6, "order_crate")
    ub(m, "scroll", 8.5, 6, -11, 5, 2, 2, "order_roll")


role("orderclerk", "ordering", "Order clerk", pals(("cream", "dbrown", "moss", "moss", "tan"), ("oat", "charcoal", "slate", "navy", "oat"),
                                                   ("white", "brown", "rust", "dbrown", "leather"), ("sky", "dbrown", "brown", "brown", "tan")), b_orderclerk,
     hands((-4.0, -4.0, -7.0), (4.0, -4.0, -6.0), tr=(0.0, 0), tl=(0.1, 0)),
     [F(18, **hands((-1.5, -6.0, -8.0), (4.0, -9.0, -6.5), tr=(0.0, 0), tl=(0.15, 0), hx=0.15)),
      F(6, **hands((1.0, -9.0, -8.0), (4.0, -9.0, -6.5), tr=(-0.2, 0), tl=(0.15, 0), hx=0.35)),
      F(4, **hands((1.0, -5.5, -9.0), (4.0, -8.0, -6.5), tr=(0.2, 0), tl=(0.15, 0), hx=0.45, lean=0.16)),
      F(14, **hands((1.0, -5.5, -9.0), (4.0, -8.0, -6.5), tr=(0.2, 0), tl=(0.15, 0), hx=0.45, lean=0.14)),
      F(30, **hands((-5.0, -4.0, -5.0), (2.0, -11.0, -7.5), tr=(0.2, 0), tl=(-0.1, 0), hx=0.0, hy=0.15))],
     ("Name the goods, the number and the day. The hall takes orders again when the gates open.", "Stamped is promised. I don't stamp lightly."),
     carry=hands((-5.5, -3.0, -2.0), (4.0, -6.0, -6.0), tr=(0.0, 0), tl=(0.1, 0)), tool_r="up", tool_l="up", idle="stretch", free=None, shirt_style="vest", cuffs=True)

# ==================================================================================== LIBRARY


def b_librarian(m, g):
    robe(m, g, 10.5)
    W.hat_cap(m, "hat", rise=1.0)
    for i, (y, w) in enumerate(((0.0, 6.0), (-1.75, 5.0), (-3.5, 5.5))):
        box(m, "tool_l", "books", -w / 2, y - 1.0, -2.0, w, 1.75, 4.0, key=f"armful{i}")
    box(m, "tool_r", "books", -1.0, -4.0, -2.0, 2.0, 5.0, 4.0, key="held_book")
    W.site(m)
    ub(m, "dwood", -15.5, 0, -12, 5, 28, 1.5, "side_a")
    ub(m, "dwood", -15.5, 0, 6.5, 5, 28, 1.5, "side_b")
    ub(m, "dwood", -15.5, 0, -10.5, 0.75, 28, 17, "back")
    for k, base in enumerate((1.0, 9.0, 17.0, 25.0)):
        ub(m, "plank", -15.0, base - 1.0, -10.5, 4.5, 1.0, 17, f"shelf{k}")
    for k, (base, z, d) in enumerate(((1.0, -10.5, 13), (9.0, -7.0, 13), (17.0, -10.5, 9), (17.0, 2.0, 4))):
        ub(m, "books", -14.5, base, z, 3.5, 6.0 - (k % 2), d, f"row{k}")


LB = (4.5, -4.5, -5.5)
role("librarian", "library", "Librarian", pals(("cream", "charcoal", "plum", "plum", "oat"), ("white", "dbrown", "slate", "slate", "cream"),
                                               ("oat", "charcoal", "brown", "dbrown", "tan"), ("cream", "slate", "moss", "moss", "oat")), b_librarian,
     hands((-5.5, -3.0, -3.0), LB, tr=(0.0, 0), tl=(0.0, 0)),
     [F(14, **hands((1.0, -4.0, -6.0), LB, tr=(0.0, 0), tl=(0.0, 0), hx=0.4)),
      F(14, **hands((-9.5, -11.0, -3.0), LB, tr=(0.0, 0), tl=(0.0, 0), hx=-0.05, hy=0.5)),
      F(18, **hands((-9.0, -15.0, -3.0), LB, tr=(0.0, 0), tl=(0.0, 0), hx=-0.2, hy=0.55, lean=-0.04)),
      F(14, **hands((-8.0, -8.0, -4.0), LB, tr=(0.0, 0), tl=(0.0, 0), hx=0.0, hy=0.25))],
     ("Quietly, please. The Capital is closed, and the books are glad of the silence.", "Shelf by hand, find by memory. No one else knows where the old maps sleep."),
     carry=hands((-5.5, -3.0, -3.0), LB, tr=(0.0, 0), tl=(0.0, 0)), tool_r="up", tool_l="up", idle="look", free="r", glasses=True, cuffs=True)


def b_scholar(m, g):
    robe(m, g, 4.5)
    W.hat_hood(m, BODY[g]["bh"])
    box(m, "tool_r", "page", -2.0, -0.25, -2.5, 4.0, 0.5, 5.0, key="leaf")
    site_seat(m)
    ub(m, "leather", -6.0, 10.0, -13, 12, 0.75, 7, "book_cover")
    ub(m, "page", -5.5, 10.75, -12.75, 5.25, 1.0, 6.5, "book_l")
    ub(m, "page", 0.25, 10.75, -12.75, 5.25, 1.0, 6.5, "book_r")
    ub(m, "books", 6.0, 10.0, -15.5, 3, 4.5, 4, "pile")
    ub(m, "wax", -8.0, 10.0, -14.0, 1.5, 3.5, 1.5, "candle")
    ub(m, "flame", -7.75, 13.5, -13.75, 1.0, 1.5, 1.0, "candle_flame")


CHIN = (1.0, -11.0, -4.5)
role("scholar", "library", "Scholar", pals(("slate", "charcoal", "charcoal", "charcoal", "grey"), ("brown", "dbrown", "brown", "brown", "tan"),
                                           ("navy", "charcoal", "navy", "navy", "oat"), ("moss", "dbrown", "moss", "moss", "oat")), b_scholar,
     sit((-3.0, -5.0, -7.5), (3.5, -5.0, -7.5), lean=0.1),
     [F(60, **sit((-4.0, -5.0, -7.5), CHIN, lean=0.18, hx=0.5, pl=(0.2, 1.0, -0.2))),
      F(10, **sit((-3.5, -6.0, -9.5), CHIN, lean=0.2, hx=0.5, pl=(0.2, 1.0, -0.2))),
      F(14, **sit((2.0, -8.0, -9.0), CHIN, lean=0.2, hx=0.4, hy=0.15, pl=(0.2, 1.0, -0.2))),
      F(10, **sit((3.0, -5.5, -8.0), CHIN, lean=0.18, hx=0.5, pl=(0.2, 1.0, -0.2))),
      F(50, **sit((-4.0, -5.0, -7.5), CHIN, lean=0.18, hx=0.55, hy=0.1, pl=(0.2, 1.0, -0.2)))],
     ("The old stones predate the crown. I can prove it, given another winter.", "Hm? Is it noon already? Never mind. It was a good page."),
     brk=breaks((50, sit((-3.0, -5.0, -7.5), (3.5, -5.0, -7.5), lean=-0.1, hx=-0.35)),
                (40, sit((-3.0, -5.0, -7.5), (1.0, -12.5, -4.8), lean=-0.05, hx=-0.1, hy=0.4))),
     seat=1, tool_r="arm", hat_always=True, glasses=True, cuffs=True)


def b_mapmaker(m, g):
    apron(m, g, drop=6.0, top=2.5)
    W.hat_cap(m, "hat", rise=1.0, brim=True)
    box(m, "tool_r", "brass", -0.5, -1.5, -0.5, 1.0, 2.0, 1.0, key="div_head")
    box(m, "tool_r", "iron", -1.25, 0.5, -0.25, 0.5, 4.5, 0.5, key="div_a")
    box(m, "tool_r", "iron", 0.75, 0.5, -0.25, 0.5, 4.5, 0.5, key="div_b")
    box(m, "tool_l", "wood", -0.5, 0.0, -0.5, 1.0, 5.0, 1.0, key="rule")
    belt_side(m, g, "scroll", 1, -5.0, 2.0, 8.0, 2.0, "map_roll")
    W.site(m)
    lectern(m, "map", 18.0)
    ub(m, "dwood", -9, 0, -11.5, 1.5, 12.5, 1.5, "leg_a")
    ub(m, "dwood", 7.5, 0, -11.5, 1.5, 12.5, 1.5, "leg_b")
    ub(m, "scroll", 11, 0, -10, 2, 11, 2, "tube_a")
    ub(m, "scroll", 11, 0, -7.5, 2, 9, 2, "tube_b")


MP = (4.5, -5.5, -7.5)
role("mapmaker", "library", "Map maker", pals(("cream", "brown", "tan", "dbrown", "leather"), ("sky", "dbrown", "bark", "moss", "tan"),
                                              ("oat", "slate", "leather", "brown", "dbrown"), ("white", "charcoal", "brown", "slate", "tan")), b_mapmaker,
     hands((-4.0, -5.0, -7.0), MP, lean=0.08),
     [F(10, **hands((-4.5, -6.0, -8.5), MP, wr=0.5, lean=0.2, hx=0.5)), F(10, **hands((-2.5, -6.2, -9.0), MP, wr=0.5, lean=0.2, hx=0.5, yaw=-0.05)),
      F(10, **hands((-0.5, -6.0, -8.5), MP, wr=0.5, lean=0.2, hx=0.5, yaw=-0.1)),
      F(24, **hands((-2.0, -11.0, -5.5), MP, wr=0.2, lean=0.05, hx=0.2)), F(16, **hands((1.0, -5.8, -8.0), MP, wr=0.3, lean=0.25, hx=0.55, yaw=-0.12))],
     ("The streets I have; the sewers I only suspect. Don't tell the crown I'm looking.", "A map is a promise that the road is still there. Mostly it is."),
     tool_r="arm", idle="stretch", free=None, rolled=True, shirt_style="vest", glasses=True)

# ==================================================================================== ARENA


def b_gladiator(m, g):
    B = BODY[g]
    bh, bw = B["bh"], B["bw"]
    box(m, "head", "hat2", -4.5, -7.25, -4.5, 9, 1.0, 9, key="headband")
    # one plated shoulder, a broad belt, leather strips, bracers
    box(m, "left_arm", "iron", -2.75, -2.75, -2.75, 5.5, 3.0, 5.5, key="pauldron")
    box(m, "left_arm", "leather", -2.5, 0.25, -2.5, 5.0, 2.0, 5.0, key="pauldron_low")
    box(m, "body", "leather", -bw / 2 - 0.5, -3.5, -2.5, bw + 1, 3.5, 5.0, key="broad_belt")
    for i in range(4):
        box(m, "body", "leather", -bw / 2 + i * (bw / 4) + 0.25, 0.0, -2.75, bw / 4 - 0.5, 4.0, 0.5, key=f"strip{i}")
    box(m, "body", "leather", -0.75, -bh - 0.25, -3.5 if g else -2.5, 1.5, bh - 3.0, 0.5, key="cross_strap")
    for nm in ("right", "left"):
        box(m, f"{nm}_fore", "leather", -2.0, 1.0, -2.0, 4.0, 3.0, 4.0, key=f"{nm}_bracer")
    box(m, "tool_r", "dwood", -0.5, -1.0, -0.5, 1.0, 3.0, 1.0, key="grip")
    box(m, "tool_r", "wood", -1.5, -2.0, -0.5, 3.0, 1.0, 1.0, key="guard")
    box(m, "tool_r", "plank", -1.0, -12.0, -0.25, 2.0, 10.0, 0.5, key="blade")
    box(m, "tool_l", "plank", -4.0, -4.0, -2.0, 8.0, 8.0, 0.75, key="shield")
    box(m, "tool_l", "iron", -4.25, -4.25, -1.9, 8.5, 0.75, 1.0, key="rim_t")
    box(m, "tool_l", "iron", -4.25, 3.5, -1.9, 8.5, 0.75, 1.0, key="rim_b")
    box(m, "tool_l", "iron", -1.25, -1.25, -2.75, 2.5, 2.5, 0.75, key="boss")


GL = hands((-6.5, -4.0, -3.0), (7.8, -3.5, -2.5), tr=(1.9, 0), tl=(0.0, 0))
ON = dict(lh=(6.5, -4.5, -6.0), pl=(0.2, 1.0, 0.4), tl=(0.0, 0), legs=(-0.28, 0.28), dy=0.4)
role("gladiator", "arena", "Champion", pals(("tan", "dbrown", None, "rust", "leather"), ("oat", "charcoal", None, "crimson", "leather"),
                                            ("bark", "brown", None, "navy", "leather"), ("grey", "dbrown", None, "moss", "leather")), b_gladiator, GL,
     [F(18, **dict(ON, rh=(-6.0, -9.0, -4.0), tr=(0.4, 0), hx=0.05)), F(9, **dict(ON, rh=(-6.0, -15.0, 0.0), tr=(-0.8, 0), yaw=0.35, lean=-0.05)),
      F(4, **dict(ON, rh=(-2.0, -8.0, -9.0), tr=(1.7, 0), yaw=-0.3, lean=0.22)), F(10, **dict(ON, rh=(-2.0, -6.0, -8.0), tr=(1.9, 0), yaw=-0.25, lean=0.18)),
      F(10, **dict(ON, rh=(-6.0, -7.0, -3.0), lh=(6.0, -6.5, -6.5), tr=(0.6, 0), lean=0.1)),
      F(5, **dict(ON, rh=(-4.0, -8.5, -9.0), tr=(1.6, 0), yaw=-0.2, lean=0.2))],
     ("Wooden blade for practice. The other one comes out when the crowd pays.", "Seventeen bouts, two broken ribs. Come watch when the arena opens."),
     brk=breaks((50, dict(GL, legs=(0.1, -0.1))), (16, hands((-5.0, -15.0, -1.0), (7.8, -3.5, -2.5), tr=(-1.2, 0), tl=(0.0, 0), hx=-0.1)),
                (30, hands((-5.0, -15.0, -1.0), (7.8, -3.5, -2.5), tr=(-1.2, 0), tl=(0.0, 0), hy=0.4)), (40, dict(GL, hy=-0.4))),
     carry=GL, tool_r="up", tool_l="arm", free=None, sleeveless=True, rolled=True, skirted=False, hat_always=True)
# the shield rides the forearm, the wrist turned back so it stands upright ('up' tools tip flat on a sideways elbow)
for f_ in ROLES[-1].work + ROLES[-1].brk + [ROLES[-1].rest, ROLES[-1].carry]:
    Rf_ = W.solve_arm(0, 1, f_["lh"], f_.get("pl"))[2]
    f_["wl"] = -math.asin(max(-1.0, min(1.0, Rf_[2][1]))) - f_.get("lean", 0.0)


def b_announcer(m, g):
    B = BODY[g]
    W.hat_felt_brim(m, plume=True)
    apron(m, g, drop=7.0, top=1.0, strap=False)
    box(m, "body", "hat2", -2.75, -B["bh"] + 4.0, -3.6 if g else -2.9, 5.5, 1.0, 0.5, key="tabard_trim")
    cloak(m, g, 12.0)


SH = dict(rh=(-2.8, -12.0, -6.0), lh=(2.8, -12.0, -6.0), pr=(-1.0, 0.6, 0.0), pl=(1.0, 0.6, 0.0), wr=-0.9, wl=-0.9, legs=ST)
role("announcer", "arena", "Announcer", pals(("cream", "charcoal", "crimson", "crimson", "oat"), ("oat", "dbrown", "navy", "navy", "tan"),
                                             ("white", "charcoal", "moss", "dbrown", "oat"), ("cream", "slate", "plum", "plum", "tan")), b_announcer,
     hands((-6.0, -2.0, -1.5), (6.0, -2.0, -1.5)),
     [F(14, **dict(SH, lean=-0.08, hx=-0.15, hy=0.3)), F(20, **dict(SH, lean=-0.12, hx=-0.25, hy=0.35, dy=0.0)),
      F(16, **dict(SH, lean=-0.05, hx=-0.1, hy=-0.3)), F(20, **dict(SH, lean=-0.12, hx=-0.25, hy=-0.4)),
      F(14, **hands((-9.0, -13.0, -4.0), (6.0, -3.0, -1.5), hx=-0.15, hy=-0.35, yaw=0.2, legs=ST)),
      F(26, **hands((-8.0, -11.0, -6.0), (6.0, -3.0, -1.5), hx=0.0, hy=0.35, yaw=-0.2, legs=ST))],
     ("HEAR ME! No bouts today, by order of the crown! ...Sorry. Habit.", "When the gates open I'll call your name so the back benches hear it."),
     tool_r="arm", idle="hip", free="l", hat_always=True, cuffs=True)


def b_bettaker(m, g):
    B = BODY[g]
    apron(m, g, drop=4.0, top=4.0, strap=False)
    W.hat_cap(m, "hat", rise=1.5, brim=True)
    box(m, "body", "leather", -B["bw"] / 2 - 0.25, -B["bh"] - 0.25, -2.75, 1.25, B["bh"] - 2.0, 0.75, key="satchel_strap")
    belt_side(m, g, "leather", 1, -3.0, 3.0, 5.0, 4.0, "satchel")
    box(m, "tool_r", "leather", -1.25, 0.0, -1.25, 2.5, 3.0, 2.5, key="pouch")
    box(m, "tool_r", "rope", -0.5, -0.5, -0.5, 1.0, 1.0, 1.0, key="pouch_neck")
    box(m, "tool_l", "dwood", -2.5, -5.0, -0.25, 5.0, 6.0, 0.75, key="tally")
    for i in range(3):
        box(m, "tool_l", "linen", -1.75 + i * 1.25, -4.0, -0.5, 0.5, 2.5, 0.25, key=f"chalk{i}")


TL = (4.0, -7.0, -7.0)
role("bettaker", "arena", "Bet taker", pals(("oat", "brown", "leather", "dbrown", "rust"), ("grey", "charcoal", "bark", "charcoal", "moss"),
                                            ("cream", "dbrown", "brown", "olive", "plum"), ("tan", "slate", "leather", "brown", "navy")), b_bettaker,
     hands((-5.0, -4.0, -4.0), TL, tl=(0.15, 0)),
     [F(7, **hands((-3.5, -9.0, -7.0), TL, tl=(0.15, 0), hy=0.35)), F(5, **hands((-3.5, -11.0, -7.0), TL, tl=(0.15, 0), hy=0.35)),
      F(7, **hands((-3.5, -8.5, -7.0), TL, tl=(0.15, 0), hy=0.35)), F(12, **hands((-8.0, -14.0, -4.0), TL, tl=(0.15, 0), hy=-0.45, hx=-0.15)),
      F(24, **hands((-8.0, -13.5, -4.0), TL, tl=(0.15, 0), hy=-0.5)), F(14, **hands((1.0, -7.0, -8.0), TL, tl=(0.15, 0), hx=0.4)),
      F(8, **hands((2.5, -8.0, -8.0), TL, tl=(0.15, 0), hx=0.4))],
     ("Two to one on the big one, five to one on the quick one. Closed? Bets never close.", "I remember every wager. I only write them down for you."),
     tool_r="arm", tool_l="up", idle="look", free="r", shirt_style="stripes")

# ==================================================================================== PRISON


def b_jailer(m, g):
    B = BODY[g]
    W.hat_cap(m, "hat", rise=1.0)
    apron(m, g, drop=4.0, top=2.5)
    belt_side(m, g, "dwood", 1, -2.0, 1.5, 9.0, 1.5, "club")
    box(m, "tool_r", "iron", -2.0, 0.5, -0.5, 4.0, 0.75, 1.0, key="ring_t")
    box(m, "tool_r", "iron", -2.0, 3.75, -0.5, 4.0, 0.75, 1.0, key="ring_b")
    box(m, "tool_r", "iron", -2.0, 1.25, -0.5, 0.75, 2.5, 1.0, key="ring_l")
    box(m, "tool_r", "iron", 1.25, 1.25, -0.5, 0.75, 2.5, 1.0, key="ring_r")
    for i, (x, ln) in enumerate(((-1.75, 3.5), (-0.25, 4.5), (1.25, 3.0))):
        box(m, "tool_r", "iron", x, 4.5, -0.25, 0.5, ln, 0.5, key=f"key{i}")
        box(m, "tool_r", "iron", x, 4.5 + ln - 1.0, -0.25, 1.25, 0.75, 0.5, key=f"bit{i}")


KR = hands((-5.5, -6.0, -5.0), (6.0, -2.0, -0.5))
role("jailer", "prison", "Jailer", pals(("grey", "dbrown", "leather", "charcoal", "dbrown"), ("bark", "charcoal", "leather", "dbrown", "rust"),
                                        ("slate", "dbrown", "bark", "charcoal", "tan"), ("olive", "charcoal", "leather", "brown", "dbrown")), b_jailer, KR,
     [F(4, **hands((-4.5, -6.5, -7.5), (6.0, -2.0, -0.5), wr=0.4, hx=0.15, hy=-0.15)), F(4, **hands((-3.0, -6.5, -7.5), (6.0, -2.0, -0.5), wr=-0.1, hx=0.15, hy=-0.15)),
      F(4, **hands((-4.5, -6.5, -7.5), (6.0, -2.0, -0.5), wr=0.4, hx=0.2, hy=-0.15)), F(4, **hands((-3.0, -6.5, -7.5), (6.0, -2.0, -0.5), wr=-0.1, hx=0.2, hy=-0.15)),
      F(30, **hands((-4.0, -7.0, -7.5), (6.5, -3.5, 1.0), wr=0.1, hx=0.45, pl=(1.0, 0.2, 0.9))),
      F(36, **dict(KR, hx=0.0, hy=0.6)), F(30, **dict(KR, hx=0.0, hy=-0.5))],
     ("Hear that? Every lock in the place answers to this ring.", "Visitors stay this side of the bars. The others stay that side."),
     carry=KR, tool_r="arm", idle="hip", free="l", gloves=True, quilt=True)


def b_warden(m, g):
    robe(m, g, 10.0)
    W.hat_felt_brim(m)
    chain(m, g)
    belt_side(m, g, "iron", -1, -2.0, 1.0, 5.0, 1.5, "warden_key")
    box(m, "tool_l", "scroll", -1.25, -1.25, -3.5, 2.5, 2.5, 7.0, key="writ")


role("warden", "prison", "Prison warden", pals(("cream", "charcoal", "charcoal", "black", "grey"), ("oat", "dbrown", "dbrown", "dbrown", "tan"),
                                               ("white", "charcoal", "slate", "charcoal", "rust"), ("cream", "slate", "navy", "navy", "oat")), b_warden,
     behind(),
     [F(70, **behind(hy=0.0)), F(30, **behind(hy=0.5, lean=-0.04)), F(40, **behind(hy=0.5)), F(30, **behind(hy=-0.45)),
      F(12, **behind(dy=0.0, lean=-0.1, hx=-0.1)), F(20, **hands((-3.0, -11.0, -5.5), (1.5, -2.0, 3.5), pl=(1.0, 0.2, 0.6), hx=0.2)),
      F(30, **behind(hx=0.1))],
     ("Name, offence, term. The ledger forgets nobody, and neither do I.", "No one is flogged in my house. Waiting is punishment enough."),
     carry=hands((-5.5, -3.0, -1.5), (5.5, -4.0, -3.0)), tool_l="arm", idle="look", free="r", cuffs=True, hat_always=True)


def b_prisoner(m, g):
    belt_side(m, g, "rope", 1, -2.0, 1.0, 4.0, 1.5, "rope_end")
    box(m, "body", "rope", -BODY[g]["bw"] / 2 - 0.25, -2.0, -2.25, BODY[g]["bw"] + 0.5, 1.0, 4.5, key="rope_belt")
    W.site(m)
    # shortcut: the bars are part of the person's prop until the prison is built with real iron bars
    for i, x in enumerate((-10.0, -4.5, 3.5, 9.0)):
        ub(m, "iron", x, 0, -9.5, 1.0, 30.0, 1.0, f"bar{i}")
    for k, base in enumerate((0.0, 6.0, 29.0)):
        ub(m, "iron", -10.5, base, -9.75, 21.0, 1.0, 1.5, f"rail{k}")
    ub(m, "straw", -6, 0, -3, 12, 0.5, 10, "straw")
    ub(m, "bowl", 6, 0, -5, 3, 2, 3, "dish")


GRIP = dict(rh=(-4.0, -9.0, -8.5), lh=(4.0, -9.0, -8.5), legs=ST)
role("prisoner", "prison", "Prisoner", pals(("oat", "bark", None, "grey", "brown"), ("grey", "dbrown", None, "grey", "tan"),
                                            ("tan", "charcoal", None, "grey", "bark"), ("cream", "brown", None, "grey", "dbrown")), b_prisoner,
     hands((-6.0, -2.0, -1.5), (6.0, -2.0, -1.5)),
     [F(50, **dict(GRIP, hx=-0.05)), F(20, **dict(GRIP, lean=0.08, hy=0.55)), F(30, **dict(GRIP, lean=0.08, hy=0.55)),
      F(20, **dict(GRIP, lean=0.08, hy=-0.55)), F(24, **dict(GRIP, lean=0.08, hy=-0.5)),
      F(26, **dict(GRIP, lean=-0.1, hx=-0.2, dy=0.2))],
     ("You've a free man's boots. Bring me bread and I'll tell you who deserves these bars more.", "I only borrowed the goose. It came back. Mostly."),
     brk=breaks((60, floor_sit((-4.0, -5.0, -6.0), (4.0, -5.0, -6.0), lean=0.05, hx=-0.05)),
                (20, floor_sit((-0.5, -6.5, -6.0), (1.5, -6.0, -6.0), lean=0.1, hx=0.25)),
                (40, floor_sit((-4.0, -5.0, -6.0), (4.0, -5.0, -6.0), lean=-0.08, hy=0.4, hx=-0.15))),
     carry=hands((-6.0, -2.0, -1.5), (6.0, -2.0, -1.5)), bare=True, rags=True, skirted=True, rolled=True,
     tune=lambda s: setattr(s, "stubble", s.gender == 0 and s.beard == "none"))

# ==================================================================================== BARRACKS


def b_drillsergeant(m, g):
    B = BODY[g]
    robe(m, g, 4.0)
    z = -3.5 if g else -2.75
    box(m, "body", "iron", -B["bw"] / 2, -B["bh"] + 1.0, z, B["bw"], 6.5, 0.75, key="breastplate")
    box(m, "body", "iron", -3.0, -B["bh"] + 1.75, z - 0.5, 6.0, 3.5, 0.5, key="bp_swell")
    box(m, "body", "steel", -0.5, -B["bh"] + 2.0, z - 1.0, 1.0, 4.0, 0.5, key="ridge")
    box(m, "body", "iron", -B["bw"] / 2 + 0.25, -B["bh"] + 7.5, z - 0.5, B["bw"] - 0.5, 1.5, 1.0, key="bp_lame_a")
    box(m, "body", "iron", -B["bw"] / 2 + 0.5, -B["bh"] + 9.0, z - 0.25, B["bw"] - 1.0, 1.0, 0.75, key="bp_lame_b")
    box(m, "body", "iron", -2.5, -B["bh"] - 0.25, z - 0.25, 5.0, 1.5, 0.75, key="gorget")
    for nm in ("right", "left"):
        box(m, f"{nm}_arm", "leather", -2.5, -2.5, -2.5, 5.0, 2.0, 5.0, key=f"{nm}_shoulder")
    sheathed(m, g)
    box(m, "tool_r", "dwood", -0.5, -9.0, -0.5, 1.0, 12.0, 1.0, key="baton")
    box(m, "tool_r", "iron", -0.75, -10.0, -0.75, 1.5, 1.0, 1.5, key="baton_cap")


BT = hands((-6.0, -4.0, -3.0), (6.0, -3.5, 1.0), tr=(1.8, 0), pl=(1.0, 0.2, 0.9))
role("drillsergeant", "barracks", "Drill sergeant", pals(("slate", "charcoal", "slate", "grey", "dbrown"), ("grey", "dbrown", "bark", "grey", "tan"),
                                                         ("rust", "charcoal", "dbrown", "grey", "dbrown"), ("navy", "dbrown", "navy", "grey", "brown")), b_drillsergeant, BT,
     [F(16, **dict(BT, hx=-0.05, legs=(0.15, -0.15))), F(6, **hands((-5.0, -15.0, -3.0), (6.0, -3.5, 1.0), tr=(-0.3, 0), pl=(1.0, 0.2, 0.9), hx=-0.2, lean=-0.1, legs=ST)),
      F(5, **hands((-3.5, -9.5, -9.0), (6.0, -3.5, 1.0), tr=(1.55, 0), pl=(1.0, 0.2, 0.9), hx=0.05, lean=0.15, legs=ST)),
      F(24, **hands((-3.5, -9.5, -9.0), (6.0, -3.5, 1.0), tr=(1.55, 0), pl=(1.0, 0.2, 0.9), hx=-0.1, hy=0.35, lean=0.1, legs=ST)),
      F(14, **hands((-6.0, -6.0, -5.0), (2.5, -11.5, -6.0), tr=(0.4, 0), pr=(-1.0, 0.6, 0.0), hx=-0.2, hy=-0.3, lean=-0.1)),
      F(22, **hands((-6.0, -6.0, -5.0), (2.5, -11.5, -6.0), tr=(0.4, 0), hx=-0.25, hy=-0.35, lean=-0.12))],
     ("Shoulders back! Not you, civilian. Though it wouldn't hurt.", "They arrive as farmhands. Give me a season and they can almost march."),
     carry=BT, tool_r="up", idle="hip", free="l", quilt=True, skirted=False, gloves=True, hat_always=True,
     tune=lambda s: (setattr(s, "expr", "grumpy" if s.idx % 2 else "focus"), setattr(s, "scar", s.idx == 1)))


def b_soldier(m, g):
    robe(m, g, 4.0)
    box(m, "tool_r", "wood", -0.4, -0.5, -0.4, 0.8, 4.0, 0.8, key="spoon")
    box(m, "tool_r", "wood", -0.9, 3.5, -0.6, 1.8, 1.5, 1.2, key="spoon_bowl")
    box(m, "tool_l", "bread", -1.75, -1.0, -1.5, 3.5, 2.5, 3.0, key="bread_hand")
    site_seat(m)
    ub(m, "bowl", -4.5, 10.0, -11, 5, 2.0, 5, "stew")
    ub(m, "iron", 4.0, 10.0, -15, 5, 3.0, 5, "helm_off")
    ub(m, "iron", 3.25, 10.0, -15.75, 6.5, 0.75, 6.5, "helm_off_brim")
    ub(m, "wood", -8.0, 10.0, -14, 2.5, 3.5, 2.5, "cup")
    ub(m, "bread", 2.0, 10.0, -8.5, 4, 1.5, 2.5, "heel")


EAT = (-2.5, -5.5, -8.5)
LOAF = (4.0, -5.5, -7.0)
role("soldier", "barracks", "Soldier off duty", pals(("slate", "dbrown", "slate", "grey", "brown"), ("grey", "charcoal", "bark", "grey", "tan"),
                                                     ("tan", "dbrown", "rust", "grey", "dbrown"), ("moss", "charcoal", "moss", "grey", "brown")), b_soldier,
     sit((-3.5, -5.0, -7.0), LOAF, lean=0.1),
     [F(12, **sit(EAT, LOAF, wr=0.25, lean=0.24, hx=0.4)), F(10, **sit((-1.5, -11.0, -6.5), LOAF, wr=-0.9, lean=0.15, hx=0.15)),
      F(14, **sit((-1.5, -11.0, -6.0), LOAF, wr=-1.0, lean=0.12, hx=0.05)), F(12, **sit(EAT, LOAF, wr=0.25, lean=0.2, hx=0.3)),
      F(24, **sit((-5.0, -5.0, -7.0), LOAF, lean=0.0, hx=-0.05, hy=0.5)),
      F(10, **sit((-4.0, -5.0, -7.0), (1.5, -11.5, -5.5), lean=0.08, hx=0.05)), F(14, **sit((-4.0, -5.0, -7.0), (3.0, -8.0, -7.0), lean=0.08, hx=0.1))],
     ("Third day of barley. Don't ask the cook why, he cries.", "Off duty. If it's a thief, it's a thief for the morning watch."),
     brk=breaks((40, sit((-3.5, -5.0, -7.0), (3.5, -5.0, -7.0), lean=-0.1, hy=-0.5)),
                (30, sit((-6.0, -14.0, 1.5), (6.0, -14.0, 1.5), lean=-0.18, hx=-0.3, pr=(-1.0, 0.0, 0.0), pl=(1.0, 0.0, 0.0))),
                (30, sit((-3.5, -5.0, -7.0), (3.5, -5.0, -7.0), lean=0.05, hy=0.3))),
     seat=1, tool_r="arm", tool_l="arm", rolled=True, quilt=True, skirted=False)


def b_dicer(m, g):
    robe(m, g, 4.0)
    site_seat(m)
    tasks(m)
    box(m, "tool_r_t0", "leather", -1.5, -3.0, -1.5, 3.0, 4.0, 3.0, key="dice_cup")
    box(m, "tool_r_t1", "leather", -1.5, -3.0, -1.5, 3.0, 4.0, 3.0, key="dice_cup_thrown")
    for k, (x, z) in enumerate(((-3.0, -11.0), (0.0, -12.5))):
        ub(m, "die", x, 10.0, z, 1.5, 1.5, 1.5, f"die{k}", "site_t1")
    ub(m, "coin", 4.0, 10.0, -9, 1.5, 1.5, 1.5, "stake_a")
    ub(m, "coin", 5.75, 10.0, -10, 1.5, 0.75, 1.5, "stake_b")
    ub(m, "wood", 5.0, 10.0, -15, 3.0, 4.0, 3.0, "ale")


REST_L = (4.0, -5.0, -7.5)
role("dicer", "barracks", "Dicing soldier", pals(("grey", "dbrown", "bark", "grey", "rust"), ("slate", "brown", "slate", "grey", "tan"),
                                                 ("oat", "charcoal", "brown", "grey", "moss"), ("rust", "dbrown", "dbrown", "grey", "brown")), b_dicer,
     sit((-3.0, -6.0, -7.5), REST_L, tr=(0, 0), lean=0.1, task=0),
     [F(4, task=0, **sit((-2.0, -9.0, -7.5), REST_L, tr=(0.2, 0.3), lean=0.1, hx=0.1)), F(4, task=0, **sit((-3.0, -10.5, -7.0), REST_L, tr=(-0.2, -0.3), lean=0.1, hx=0.05)),
      F(4, task=0, **sit((-2.0, -9.0, -7.5), REST_L, tr=(0.2, 0.3), lean=0.1, hx=0.1)), F(5, task=0, **sit((-3.0, -10.5, -7.0), REST_L, tr=(-0.2, -0.3), lean=0.1, hx=0.05)),
      F(6, task=0, **sit((-2.0, -7.0, -9.0), REST_L, tr=(1.9, 0), lean=0.28, hx=0.35)),
      F(40, task=1, **sit((-5.0, -6.0, -7.5), REST_L, tr=(0.1, 0), lean=0.3, hx=0.5)),
      F(20, task=1, **sit((-6.0, -13.0, -4.0), REST_L, tr=(-0.4, 0), lean=-0.1, hx=-0.2, hy=0.2)),
      F(14, task=1, **sit((-2.0, -6.0, -9.0), REST_L, tr=(0.1, 0), lean=0.25, hx=0.4))],
     ("Sixes! Did you see that? Nobody saw that.", "Sit if you've coppers. Stand if you're the sergeant."),
     brk=breaks((40, sit((-3.0, -6.0, -7.5), REST_L, tr=(0, 0), lean=-0.1, hy=0.45, task=1)),
                (40, sit((-3.0, -6.0, -7.5), REST_L, tr=(0, 0), lean=0.05, hy=-0.3, task=1))),
     seat=1, tool_r="up", tool_l="arm", rolled=True, quilt=True, skirted=False,
     tune=lambda s: setattr(s, "expr", ["grin", "smirk", "focus", "smile"][s.idx]))

# ==================================================================================== STABLES


def b_stablemaster(m, g):
    B = BODY[g]
    W.hat_felt_brim(m)
    robe(m, g, 7.0)
    # a halter looped over the shoulder
    box(m, "body", "leather", -B["bw"] / 2 - 0.25, -B["bh"] - 0.75, -3.0, 1.0, 8.0, 0.75, key="halter_f")
    box(m, "body", "leather", -B["bw"] / 2 - 0.25, -B["bh"] - 0.75, -2.5, 1.0, 0.75, 5.0, key="halter_t")
    box(m, "body", "iron", -B["bw"] / 2 - 0.5, -B["bh"] + 6.5, -3.4, 1.5, 1.5, 0.75, key="bit_ring")
    box(m, "tool_r", "leather", -0.5, -1.0, -0.5, 1.0, 2.5, 1.0, key="crop_grip")
    box(m, "tool_r", "dwood", -0.25, 1.5, -0.25, 0.5, 8.0, 0.5, key="crop")
    W.site(m)
    for i, x in enumerate((8.0, 17.0)):
        ub(m, "dwood", x, 0, -11, 1.5, 9, 1.5, f"stand_a{i}")
        ub(m, "dwood", x, 0, -6, 1.5, 9, 1.5, f"stand_b{i}")
    ub(m, "dwood", 7.5, 9, -10.5, 12, 1.5, 5.5, "stand_top")
    ub(m, "leather", 9.5, 10.5, -11.5, 8, 2.5, 7.5, "saddle")
    ub(m, "leather", 9.5, 13, -11, 2, 2.0, 6.5, "pommel")
    ub(m, "cloth_b", 9.0, 5.5, -11.75, 9, 5.0, 0.5, "saddle_cloth")


CR = hands((-6.0, -3.5, -2.5), (6.5, -3.5, 1.0), pl=(1.0, 0.2, 0.9))
role("stablemaster", "stables", "Stable master", pals(("cream", "dbrown", "bark", "dbrown", "rust"), ("oat", "brown", "moss", "brown", "oat"),
                                                      ("tan", "charcoal", "brown", "olive", "moss"), ("grey", "dbrown", "leather", "charcoal", "tan")), b_stablemaster, CR,
     [F(40, **dict(CR, hy=-0.5, hx=0.1, legs=ST)), F(14, **hands((4.5, -7.0, -7.0), (6.5, -3.5, 1.0), pl=(1.0, 0.2, 0.9), wr=0.2, yaw=-0.2, hx=0.3, hy=-0.2, legs=ST)),
      F(5, **hands((4.5, -5.5, -7.5), (6.5, -3.5, 1.0), pl=(1.0, 0.2, 0.9), wr=0.2, yaw=-0.2, hx=0.35, legs=ST)),
      F(14, **hands((4.5, -7.0, -7.0), (6.5, -3.5, 1.0), pl=(1.0, 0.2, 0.9), wr=0.2, yaw=-0.2, hx=0.3, legs=ST)),
      F(24, **dict(CR, hx=-0.05, hy=0.4, legs=ST)),
      F(30, **hands((-2.0, -11.5, -5.5), (6.5, -3.5, 1.0), pl=(1.0, 0.2, 0.9), wr=-0.6, hx=0.1))],
     ("Every horse in the city passes my eye. Yours would need work.", "No hiring until the gates open. The grey would bite you anyway."),
     carry=CR, tool_r="arm", idle="stretch", free="l", rolled=True, gloves=True, shirt_style="jerkin", hat_always=True, patches=True)

# ==================================================================================== TRAVEL QUAY


def b_ferryman(m, g):
    B = BODY[g]
    W.hat_straw(m)
    apron(m, g, drop=3.0, top=3.0)
    belt_side(m, g, "rope", -1, -3.0, 1.5, 4.0, 3.0, "hip_rope")
    tasks(m)
    box(m, "tool_r_t0", "wood", -0.5, -14.0, -0.5, 1.0, 23.0, 1.0, key="oar_shaft")
    box(m, "tool_r_t0", "plank", -0.5, 9.0, -2.0, 1.0, 7.0, 4.0, key="oar_blade")
    for k, (x, y, w, hh) in enumerate(((-3.0, -2.0, 6.0, 1.25), (-3.0, 3.0, 6.0, 1.25), (-3.0, -0.75, 1.25, 3.75), (1.75, -0.75, 1.25, 3.75))):
        box(m, "tool_l_t1", "rope", x, y, -0.75, w, hh, 1.5, key=f"coil{k}")
    box(m, "tool_r_t1", "rope", -0.4, 0.0, -0.4, 0.8, 8.0, 0.8, key="rope_end")
    W.site(m)
    ub(m, "bark", 10, 0, -10, 5, 11, 5, "bollard")
    ub(m, "iron", 9.75, 8, -10.25, 5.5, 1.0, 5.5, "bollard_band")
    ub(m, "rope", 9.5, 3, -10.5, 6, 2.5, 6, "bollard_turns")
    ub(m, "rope", -15, 0, -9, 7, 1.5, 7, "coil_ground")


def row(y, z, pitch, d=5.5, **kw):
    return two((-1.6, y + 2.0, z), pitch, d, **kw)


CL = (3.5, -7.0, -7.0)
role("ferryman", "quay", "Ferryman", pals(("oat", "brown", "bark", "sand", "dbrown"), ("sky", "dbrown", "leather", "sand", "navy"),
                                          ("grey", "charcoal", "bark", "sand", "tan"), ("tan", "navy", "leather", "sand", "brown")), b_ferryman,
     dict(task=0, **row(-4.0, -6.0, 0.35)),
     [F(18, task=0, **row(-5.0, -8.5, 0.75, lean=0.3, hx=0.1, legs=ST)), F(12, task=0, **row(-3.0, -7.0, 0.4, lean=0.12, dy=0.3, legs=ST)),
      F(18, task=0, **row(-4.0, -5.0, 0.05, lean=-0.18, hx=-0.1, legs=ST)), F(10, task=0, **row(-6.5, -6.5, 0.45, lean=0.05, legs=ST)),
      # coiling the line: the right hand loops it round the coil in the left
      F(8, task=1, **hands((-6.0, -6.0, -6.0), CL, hx=0.35)), F(8, task=1, **hands((0.0, -11.0, -7.0), CL, hx=0.3)),
      F(8, task=1, **hands((2.5, -7.0, -9.0), CL, hx=0.4)), F(8, task=1, **hands((-1.0, -4.0, -7.5), CL, hx=0.4))],
     ("Across and back, across and back. Not this week, the boom is down.", "Mind the rope. It has taken more ankles than the river."),
     brk=breaks((50, dict(task=0, **row(-6.0, -5.0, 0.0, 4.0))), (30, dict(task=0, **row(-6.0, -5.0, 0.08, 4.0, hy=0.6, lean=-0.05))),
                (30, dict(task=0, **row(-6.0, -5.0, 0.0, 4.0, hy=-0.4)))),
     carry=dict(task=0, **row(-6.0, -5.0, 0.3)), tool_r="up", idle="look", rolled=True, patches=True, hat_always=True, skirted=False,
     tune=lambda s: s.gender == 0 and setattr(s, "beard", ["short", "full", "none", "short"][s.idx]))


def b_captain(m, g):
    robe(m, g, 8.0)
    cloak(m, g, 14.0)
    W.hat_felt_brim(m)
    chain(m, g)
    sheathed(m, g)
    box(m, "tool_l", "map", -3.5, -4.0, -0.25, 7.0, 5.0, 0.5, key="chart")
    box(m, "tool_l", "scroll", -4.5, -4.5, -0.75, 1.25, 6.0, 1.25, key="chart_roll")


CH = (3.5, -8.0, -7.5)
role("captain", "quay", "Ship captain", pals(("cream", "charcoal", "navy", "navy", "oat"), ("oat", "dbrown", "slate", "charcoal", "tan"),
                                             ("white", "charcoal", "dbrown", "dbrown", "rust"), ("cream", "navy", "moss", "black", "cream")), b_captain,
     hands((-6.5, -3.5, 1.0), CH, tl=(0.25, 0), pr=(-1.0, 0.2, 0.9)),
     [F(50, **hands((-6.5, -3.5, 1.0), CH, tl=(0.25, 0), pr=(-1.0, 0.2, 0.9), hx=0.3)), F(14, **hands((-1.0, -7.0, -8.5), CH, tl=(0.25, 0), hx=0.4)),
      F(14, **hands((1.0, -9.0, -8.5), CH, tl=(0.25, 0), hx=0.35)), F(12, **hands((-7.0, -13.0, -7.0), CH, tl=(0.25, 0), hx=-0.15, hy=0.45)),
      F(36, **hands((-7.0, -13.0, -7.0), CH, tl=(0.25, 0), hx=-0.15, hy=0.5, lean=-0.08)),
      F(30, **hands((-6.5, -3.5, 1.0), CH, tl=(0.25, 0), pr=(-1.0, 0.2, 0.9), hx=-0.1, hy=-0.3, lean=-0.08))],
     ("My hold is full and my harbour pass is stale. Closed gates cut both ways.", "Fair wind by Thursday, if the sky isn't lying again."),
     tool_l="up", idle="hip", free="r", hat_always=True, cuffs=True,
     tune=lambda s: s.gender == 0 and setattr(s, "beard", "full" if s.idx % 2 == 0 else "short"))


def b_boatclerk(m, g):
    apron(m, g, drop=4.0, top=3.0)
    W.hat_knit(m)
    box(m, "tool_r", "brass", -1.25, -0.5, -0.4, 2.5, 2.5, 0.75, key="token")
    box(m, "tool_l", "dwood", -3.0, -4.5, -0.25, 6.0, 5.5, 0.75, key="slate")
    box(m, "tool_l", "linen", -2.0, -3.5, -0.5, 3.5, 0.5, 0.25, key="slate_line_a")
    box(m, "tool_l", "linen", -2.0, -2.0, -0.5, 2.5, 0.5, 0.25, key="slate_line_b")
    W.site(m)
    lectern(m, "plank", 14.0)
    box(m, "lect", "brass", -5.0, -1.25, -1.0, 2.0, 0.75, 2.0, key="tok_a")
    box(m, "lect", "brass", -2.5, -1.75, 0.0, 2.0, 1.25, 2.0, key="tok_b")
    box(m, "lect", "page", 1.0, -1.0, -3.0, 5.0, 0.5, 6.0, key="manifest")
    ub(m, "barrel", 9, 0, -12, 7, 10, 7, "cask")


SL = (4.5, -7.5, -6.5)
role("boatclerk", "quay", "Boat clerk", pals(("sky", "dbrown", "bark", "navy", "oat"), ("cream", "slate", "slate", "moss", "tan"),
                                             ("oat", "charcoal", "brown", "rust", "dbrown"), ("grey", "navy", "navy", "charcoal", "cream")), b_boatclerk,
     hands((-4.0, -4.0, -7.0), SL, tl=(0.2, 0)),
     [F(12, **hands((-3.0, -5.0, -8.5), SL, tl=(0.2, 0), hx=0.45, lean=0.12)), F(12, **hands((-2.0, -9.0, -9.5), SL, tl=(0.2, 0), hx=0.05, lean=0.1)),
      F(26, **hands((-2.0, -9.0, -9.5), SL, tl=(0.2, 0), wr=-0.2, hx=-0.05)), F(10, **hands((-5.0, -5.0, -8.0), SL, tl=(0.2, 0), hx=0.4, lean=0.1)),
      F(20, **hands((0.5, -7.5, -7.5), (4.0, -9.0, -6.5), tl=(0.35, 0), hx=0.4))],
     ("A tin token, a seat, a river. None of it moves till the crown says.", "Names on the slate, fares in the box. Come back when there's a boat."),
     tool_r="arm", tool_l="up", idle="look", free="r", shirt_style="vest", hat_always=True)

# ==================================================================================== INNS


def b_bard(m, g):
    B = BODY[g]
    W.hat_felt_brim(m, plume=True)
    cloak(m, g, 9.0)
    m.by["aux"]["pivot"] = (-1.5, -3.5, -3.75 if g else -3.25)
    m.part("lute", "aux", (0, 0, 0), (0, 0, -0.44))
    box(m, "lute", "lute", -4.0, -3.0, -1.25, 7.0, 6.0, 1.75, key="lute_body")
    box(m, "lute", "lute", -4.75, -2.0, -1.0, 0.75, 4.0, 1.5, key="lute_end")
    box(m, "lute", "dwood", 3.0, -0.75, -1.25, 7.5, 1.5, 1.0, key="lute_neck")
    box(m, "lute", "dwood", 10.0, -1.0, -0.75, 1.5, 3.0, 1.0, key="lute_head")
    box(m, "lute", "string", -2.0, -0.25, -1.5, 12.0, 0.5, 0.25, key="lute_string")
    box(m, "body", "leather", -0.75, -B["bh"] - 0.25, -3.5 if g else -2.5, 1.0, B["bh"] - 3.0, 0.5, key="lute_strap")


NECK = (5.0, -6.5, -5.0)


def strum(y, **kw):
    return dict(rh=(-2.0, y, -6.0 if y > -6 else -6.2), lh=NECK, wr=0.2, pr=(-1.0, 0.3, 0.2), **kw)


role("bard", "inn", "Minstrel", pals(("oat", "moss", "plum", "plum", "mustard"), ("cream", "dbrown", "moss", "moss", "rust"),
                                     ("white", "plum", "rust", "rust", "oat"), ("cream", "navy", "navy", "crimson", "tan")), b_bard,
     strum(-3.5),
     [F(5, **strum(-5.0, hy=0.25, hx=-0.05)), F(5, **strum(-2.0, hy=0.25, hx=-0.05, dy=0.35)), F(5, **strum(-5.0, hy=0.15, lean=-0.05)),
      F(5, **strum(-2.0, hy=0.15, lean=-0.05, dy=0.35, yaw=0.08)), F(5, **strum(-5.0, hy=-0.2, hx=0.15)), F(5, **strum(-2.0, hy=-0.2, hx=0.15, dy=0.35)),
      F(8, **dict(strum(-4.5, hx=-0.3, lean=-0.1), lh=(4.0, -6.0, -5.5))), F(8, **dict(strum(-2.5, hx=-0.3, lean=-0.12, yaw=-0.08), lh=(4.0, -6.0, -5.5)))],
     ("A song for a copper, a better one for two. The king ballad costs extra, for the risk.", "Closed gates make long evenings. Long evenings pay minstrels."),
     brk=breaks((40, strum(-3.5, hx=0.35)), (30, dict(strum(-3.5, hx=0.3), lh=(5.6, -7.0, -5.0))), (40, strum(-3.5, hy=0.5))),
     carry=strum(-3.5), tool_r="arm", tool_l="arm", hat_always=True, shirt_style="vest",
     tune=lambda s: setattr(s, "expr", ["smile", "grin", "content", "smile"][s.idx]))


def b_drunk(m, g):
    robe(m, g, 3.5)
    mug(m)
    box(m, "tool_r", "linen", -1.25, -3.5, -1.25, 2.5, 0.5, 2.5, key="foam")
    W.site(m)
    bench(m, 9.0, -1.0, 5.0)
    ub(m, "barrel", -16, 0, -6, 8, 11, 8, "cask")
    ub(m, "wood", 9, 0, -5, 3, 4, 3, "spare_mug")


KNEE = (4.5, -3.0, -5.0)
role("drunk", "inn", "Drunk", pals(("oat", "brown", "bark", "dbrown", "rust"), ("grey", "dbrown", "brown", "brown", "tan"),
                                   ("cream", "charcoal", "moss", "olive", "oat"), ("tan", "slate", "slate", "grey", "brown")), b_drunk,
     sit((-3.0, -6.0, -6.5), KNEE, tr=(0, 0)),
     [F(26, **sit((-4.0, -7.0, -7.0), KNEE, tr=(0.1, 0.1), lean=0.2, hx=0.3, hy=0.25)),
      F(12, **sit((-1.5, -11.0, -7.0), KNEE, tr=(-0.8, 0), lean=-0.05, hx=-0.15)),
      F(22, **sit((-1.5, -11.5, -6.8), KNEE, tr=(-1.25, 0), lean=-0.14, hx=-0.4)),
      F(14, **sit((-4.0, -7.0, -7.0), KNEE, tr=(0, 0), lean=0.1, hx=0.1)),
      F(20, **sit((-6.0, -15.0, -5.0), KNEE, tr=(0.1, -0.3), lean=-0.1, hx=-0.25, hy=-0.35)),
      F(30, **sit((-3.5, -5.0, -7.0), KNEE, tr=(0.35, 0.2), lean=0.3, hx=0.35, hy=-0.2, yaw=0.1))],
     ("Friend! Old friend! ...Have we met? Have a seat anyway.", "I'm not drunk. The Capital is leaning."),
     brk=breaks((50, sit((-3.0, -5.0, -6.5), KNEE, tr=(0.3, 0.2), lean=0.28, hx=0.45)),
                (40, sit((-3.0, -5.0, -6.5), KNEE, tr=(0.2, 0), lean=0.15, hx=0.1, hy=0.45, yaw=-0.1))),
     seat=1, tool_r="up", tool_l="arm", rolled=True, patches=True, skirted=True,
     tune=lambda s: (setattr(s, "expr", ["grin", "content", "smile", "grin"][s.idx]), setattr(s, "stubble", s.gender == 0 and s.beard == "none"),
                     setattr(s, "tone", lerp(s.tone, (214, 110, 96), 0.14))))


def b_cardplayer(m, g):
    robe(m, g, 3.5)
    W.hat_cap(m, "hat", rise=1.0, brim=True)
    site_seat(m)
    tasks(m)
    for k, rz in enumerate((-0.45, 0.0, 0.45)):
        m.part(f"fan{k}", "tool_l", (0, 0.5, -0.5 - 0.3 * k), (0, 0, rz))
        box(m, f"fan{k}", "card", -1.0, -5.0, -0.25, 2.0, 5.0, 0.5, key=f"fan_card{k}")
    box(m, "tool_r_t0", "card", -1.0, -0.25, -2.0, 2.0, 0.5, 3.0, key="drawn")
    ub(m, "card", -1.0, 10.0, -13.0, 3.0, 0.5, 2.0, "played", "site_t1")
    ub(m, "card", -4.0, 10.0, -14.5, 2.0, 1.0, 3.0, "deck")
    ub(m, "coin", 4.5, 10.0, -11.0, 1.5, 1.5, 1.5, "pot_a")
    ub(m, "coin", 3.0, 10.0, -12.5, 1.5, 0.75, 1.5, "pot_b")
    ub(m, "wood", -8.0, 10.0, -10.0, 3.0, 4.0, 3.0, "ale")


FAN = (2.5, -7.5, -7.0)
role("cardplayer", "inn", "Card player", pals(("cream", "brown", "moss", "dbrown", "moss"), ("oat", "charcoal", "rust", "charcoal", "rust"),
                                              ("sky", "dbrown", "slate", "brown", "navy"), ("white", "slate", "brown", "olive", "plum")), b_cardplayer,
     sit((-4.0, -5.0, -7.0), FAN, tl=(0.1, 0), task=0),
     [F(36, task=0, **sit((-4.5, -5.0, -7.0), FAN, tl=(0.1, 0), lean=0.1, hx=0.3)),
      F(12, task=0, **sit((0.5, -8.5, -7.5), FAN, tl=(0.1, 0), lean=0.12, hx=0.35)),
      F(10, task=0, **sit((-0.5, -9.0, -8.0), FAN, tl=(0.1, 0), lean=0.1, hx=0.0, hy=0.2)),
      F(8, task=0, **sit((-0.5, -5.0, -9.5), FAN, tl=(0.1, 0), lean=0.28, hx=0.3)),
      F(24, task=1, **sit((-5.0, -5.0, -7.0), FAN, tl=(0.1, 0), lean=0.0, hx=-0.05, hy=0.25)),
      F(24, task=1, **sit((-5.0, -5.0, -7.0), FAN, tl=(-0.1, 0), lean=-0.08, hx=0.0, hy=-0.45))],
     ("Your face says you'd lose. Sit down.", "That card was always in my sleeve. I mean my hand."),
     brk=breaks((40, sit((-4.0, -5.0, -7.0), FAN, tl=(0.1, 0), lean=-0.1, hy=0.45, task=1)),
                (40, sit((-4.0, -5.0, -7.0), FAN, tl=(0.1, 0), lean=0.05, hy=-0.35, task=1))),
     seat=1, tool_r="arm", tool_l="up", shirt_style="vest", skirted=True,
     tune=lambda s: setattr(s, "expr", ["smirk", "focus", "smile", "grin"][s.idx]))


def b_server(m, g):
    apron(m, g, drop=8.0, top=3.0)
    box(m, "tool_l", "plank", -4.5, -1.0, -4.0, 9.0, 0.75, 8.0, key="tray")
    for k, (x, z) in enumerate(((-3.5, -2.5), (0.5, -3.0), (-1.0, 0.5))):
        box(m, "tool_l", "wood", x, -4.5, z, 3.0, 3.5, 3.0, key=f"tray_mug{k}")
        box(m, "tool_l", "linen", x + 0.25, -5.0, z + 0.25, 2.5, 0.5, 2.5, key=f"tray_foam{k}")
    box(m, "tool_r", "wood", -1.25, -3.0, -1.25, 2.5, 3.5, 2.5, key="hand_mug")
    box(m, "tool_r", "linen", -1.0, -3.5, -1.0, 2.0, 0.5, 2.0, key="hand_foam")


TRAY = (6.0, -9.5, -5.0)
role("server", "inn", "Server", pals(("cream", "dbrown", "white", "tan", "rust"), ("oat", "brown", "oat", "tan", "moss"),
                                     ("white", "slate", "cream", "tan", "navy"), ("cream", "olive", "white", "tan", "plum")), b_server,
     hands((-5.5, -3.0, -2.0), TRAY, tr=(0, 0), tl=(0, 0), pl=(0.6, 1.0, 0.0)),
     [F(16, **hands((-4.0, -6.0, -6.0), TRAY, tr=(0, 0), tl=(0, 0), pl=(0.6, 1.0, 0.0), hx=0.1)),
      F(14, **hands((-3.0, -7.0, -9.0), TRAY, tr=(0, 0), tl=(0, 0), pl=(0.6, 1.0, 0.0), lean=0.22, hx=0.25, dy=0.5)),
      F(20, **hands((-3.0, -6.5, -9.0), TRAY, tr=(0, 0), tl=(0, 0), pl=(0.6, 1.0, 0.0), lean=0.22, hx=0.1, dy=0.5)),
      F(18, **hands((-5.5, -4.0, -3.0), TRAY, tr=(0, 0), tl=(0, 0), pl=(0.6, 1.0, 0.0), hy=0.4))],
     ("Three ales and a pie nobody ordered. Want the pie?", "Mind your elbows, I'm coming through."),
     carry=hands((-5.5, -3.0, -2.0), TRAY, tr=(0, 0), tl=(0, 0), pl=(0.6, 1.0, 0.0)), tool_r="up", tool_l="up", idle="hip", free="r", rolled=True,
     tune=lambda s: (setattr(s, "age", 0), setattr(s, "beard", "none"), setattr(s, "stache", False),
                     setattr(s, "expr", ["smile", "grin", "content", "smile"][s.idx])))


def b_traveller(m, g):
    B = BODY[g]
    W.hat_hood(m, B["bh"])
    cloak(m, g, 15.0)
    box(m, "body", "sack", -3.5, -B["bh"] + 2.0, 3.25, 7.0, 7.0, 3.5, key="pack")
    box(m, "body", "cloth_b", -5.0, -B["bh"] - 0.5, 3.25, 10.0, 2.5, 3.0, key="bedroll")
    box(m, "body", "leather", -B["bw"] / 2 + 0.5, -B["bh"] - 0.25, -2.75, 1.0, B["bh"] - 2.0, 0.5, key="pack_strap")
    box(m, "tool_r", "bark", -0.5, -10.0, -0.5, 1.0, 28.0, 1.0, key="staff")
    box(m, "tool_r", "dwood", -1.0, -12.0, -1.0, 2.0, 2.0, 2.0, key="staff_knob")
    box(m, "tool_l", "leather", -1.5, -3.0, -1.25, 3.0, 4.0, 2.5, key="skin_bag")
    box(m, "tool_l", "dwood", -0.5, -4.25, -0.5, 1.0, 1.25, 1.0, key="skin_neck")


TV = hands((-6.5, -7.0, -5.0), (5.5, -2.5, -2.0), tr=(0.05, 0), tl=(0, 0))
role("traveller", "inn", "Traveller", pals(("oat", "brown", "olive", "olive", "dbrown"), ("grey", "dbrown", "slate", "slate", "tan"),
                                           ("tan", "charcoal", "brown", "brown", "rust"), ("cream", "dbrown", "moss", "moss", "oat")), b_traveller, TV,
     [F(50, **dict(TV, lean=0.06, hy=0.2)), F(16, **hands((-6.5, -7.0, -5.0), (1.5, -11.0, -6.5), tr=(0.05, 0), tl=(-0.8, 0), hx=-0.1)),
      F(24, **hands((-6.5, -7.0, -5.0), (1.5, -11.5, -6.0), tr=(0.05, 0), tl=(-1.2, 0), hx=-0.35, lean=-0.1)),
      F(16, **dict(TV, hx=0.0)), F(50, **dict(TV, lean=0.12, hy=-0.45, legs=(0.15, -0.1)))],
     ("Nine days on the road to find the gates shut. The ale is good, at least.", "North of the pass the roads are worse than the stories."),
     carry=TV, tool_r="up", tool_l="up", idle="stretch", free="l", gloves=True, hat_always=True, patches=True, skirted=True)

# ==================================================================================== THIEVES' MARKET


def b_fence(m, g):
    B = BODY[g]
    apron(m, g, drop=3.0, top=4.0, strap=False)
    box(m, "head", "hat2", -4.5, -8.75, -4.5, 9, 2.5, 9, key="fence_scarf")
    box(m, "head", "hat2", -3.5, -9.75, -3.0, 7, 1.0, 7, key="fence_dome")
    box(m, "head", "hat2", -4.75, -7.0, -4.75, 9.5, 1.0, 9.5, key="fence_fold")
    box(m, "head", "hat2", -1.0, -6.0, 4.5, 2.0, 4.0, 1.0, key="fence_tail")
    for k, (x, y) in enumerate(((-4.0, -4.0), (-1.5, -3.0), (2.0, -4.0))):
        box(m, "body", "leather", x, y, -3.5 if g else -3.0, 2.0, 3.0, 1.0, key=f"pouch{k}")
    box(m, "tool_r", "coin", -1.0, -3.0, -1.0, 2.0, 1.5, 2.0, key="cup_bowl")
    box(m, "tool_r", "coin", -0.25, -1.5, -0.25, 0.5, 1.5, 0.5, key="cup_stem")
    box(m, "tool_r", "coin", -1.0, 0.0, -1.0, 2.0, 0.5, 2.0, key="cup_foot")
    W.site(m)
    ub(m, "crate", -10, 0, -14, 10, 12, 8, "crate_a")
    ub(m, "crate", 0, 0, -14, 10, 12, 8, "crate_b")
    ub(m, "sack", -10, 12, -14, 20, 0.5, 8, "spread")
    ub(m, "coin", -8, 12.5, -11, 3, 1.0, 3, "plate")
    ub(m, "leather", -3.5, 12.5, -10, 3.5, 2.5, 3.0, "stolen_purse")
    ub(m, "iron", 2, 12.5, -11, 6, 0.75, 1.0, "dagger")
    ub(m, "coin", 5.5, 12.5, -9, 1.5, 2.5, 1.5, "candlestick")


LOUPE = (-2.0, -9.5, -7.0)
role("fence", "thieves", "Fence", pals(("grey", "charcoal", "bark", "rust", "dbrown"), ("oat", "dbrown", "leather", "plum", "tan"),
                                       ("slate", "brown", "brown", "moss", "dbrown"), ("bark", "charcoal", "charcoal", "charcoal", "rust")), b_fence,
     hands((-4.0, -4.0, -7.0), (4.0, -4.0, -7.0), tr=(0, 0), lean=0.08),
     [F(30, **hands(LOUPE, (4.0, -4.0, -7.0), tr=(0.2, 0.2), lean=0.08, hx=0.2)), F(14, **hands((-0.5, -10.0, -7.0), (4.0, -4.0, -7.0), tr=(-0.3, -0.3), lean=0.08, hx=0.2)),
      F(20, **hands(LOUPE, (1.5, -9.0, -7.5), tr=(0.9, 0), lean=0.06, hx=0.25)),
      F(24, **hands((-3.0, -7.0, -7.0), (6.5, -9.0, -6.0), tr=(0, 0), lean=0.0, hx=0.0, hy=0.55)),
      F(16, **hands((-5.0, -4.5, -8.0), (4.0, -4.0, -7.0), tr=(0, 0), lean=0.18, hx=0.45))],
     ("I don't ask where it came from. Don't tell me, either.", "Plate, rings, odd candlesticks. A third of the worth, paid quiet."),
     tool_r="up", tool_l="arm", idle="look", free="l", rolled=True, shirt_style="jerkin", hat_always=True, patches=True, glasses=False,
     tune=lambda s: (setattr(s, "expr", "smirk"), setattr(s, "scar", s.idx == 2)))


def b_pickpocket(m, g):
    B = BODY[g]
    W.hat_cap(m, "hat", rise=1.5, brim=True)
    box(m, "body", "cloth_b", -B["bw"] / 2 - 0.25, -B["bh"] - 0.25, -2.5, B["bw"] + 0.5, 2.0, 5.0, key="neckcloth")
    belt_side(m, g, "leather", -1, -2.0, 2.0, 3.5, 2.5, "taken_purse")
    box(m, "tool_r", "coin", -0.75, 1.0, -0.75, 1.5, 0.75, 1.5, key="flip_coin")


role("pickpocket", "thieves", "Pickpocket", pals(("bark", "charcoal", None, "dbrown", "moss"), ("grey", "dbrown", None, "charcoal", "rust"),
                                                 ("olive", "brown", None, "bark", "slate"), ("slate", "charcoal", None, "brown", "plum")), b_pickpocket,
     hands((-4.0, -5.0, -5.0), (1.5, -2.0, 3.5), pl=(1.0, 0.2, 0.6)),
     [F(8, **hands((-3.5, -6.0, -7.0), (1.5, -2.0, 3.5), pl=(1.0, 0.2, 0.6), hx=0.2)), F(6, **hands((-3.5, -9.0, -7.0), (1.5, -2.0, 3.5), pl=(1.0, 0.2, 0.6), hx=-0.05)),
      F(8, **hands((-3.5, -6.0, -7.0), (1.5, -2.0, 3.5), pl=(1.0, 0.2, 0.6), hx=0.2)), F(20, **behind(hy=0.65, lean=0.06)),
      F(30, **behind(hy=-0.65, lean=0.06)), F(10, **behind(hy=0.0, lean=-0.08, hx=-0.15))],
     ("Me? Just stretching my fingers. Check your purse if it helps you sleep.", "Lovely coat. Deep pockets. Only saying."),
     carry=hands((-5.5, -3.0, -1.0), (5.5, -3.0, -1.0)), tool_r="arm", idle="look", free="l", patches=True, skirted=False,
     tune=lambda s: (setattr(s, "expr", ["smirk", "grin", "smirk", "smile"][s.idx]), setattr(s, "age", 0), setattr(s, "beard", "none")))


def b_smuggler(m, g):
    W.hat_hood(m, BODY[g]["bh"])
    cloak(m, g, 16.0)
    sheathed(m, g)
    box(m, "tool_r", "iron", -0.4, -0.5, -0.4, 0.8, 1.0, 0.8, key="nothing")
    W.site(m)
    ub(m, "barrel", 8, 0, -9, 7, 11, 7, "keg_a")
    ub(m, "crate", -16, 0, -8, 8, 8, 8, "box_a")
    ub(m, "crate", -15, 8, -7, 6, 6, 6, "box_b")
    ub(m, "sack", -9, 0, -11, 5, 5, 4, "bundle")


role("smuggler", "thieves", "Smuggler", pals(("bark", "charcoal", "charcoal", "charcoal", "dbrown"), ("slate", "dbrown", "slate", "slate", "bark"),
                                             ("grey", "charcoal", "dbrown", "dbrown", "rust"), ("moss", "brown", "moss", "moss", "dbrown")), b_smuggler,
     hands((-5.5, -3.0, -2.0), (5.5, -3.0, -2.0)),
     [F(30, **hands((-5.5, -3.0, -2.0), (5.5, -3.0, -2.0), hy=0.7, yaw=0.15)), F(20, **hands((-5.5, -3.0, -2.0), (5.5, -3.0, -2.0), hy=-0.7, yaw=-0.15)),
      F(10, **hands((-3.5, -10.0, -8.0), (5.5, -3.0, -2.0), wr=-0.6, hx=0.1, lean=0.12)), F(7, **hands((-2.0, -11.0, -5.5), (5.5, -3.0, -2.0), wr=-1.1, hx=0.15, lean=0.14)),
      F(10, **hands((-3.5, -10.0, -8.0), (5.5, -3.0, -2.0), wr=-0.6, hx=0.1, lean=0.12)), F(7, **hands((-2.0, -11.0, -5.5), (5.5, -3.0, -2.0), wr=-1.1, hx=0.15, lean=0.14)),
      F(40, **hands((-1.0, -6.0, -6.0), (1.0, -6.0, -6.0), hx=0.05))],
     ("Nothing came through the water gate last night. Remember that.", "Salt, spice, a little brandy. The tax man needn't be troubled."),
     tool_r="arm", idle="look", free="l", gloves=True, hat_always=True, quilt=False,
     tune=lambda s: (setattr(s, "stubble", s.gender == 0 and s.beard == "none"), setattr(s, "expr", ["focus", "smirk", "grumpy", "smirk"][s.idx])))


def b_dealer(m, g):
    B = BODY[g]
    robe(m, g, 10.0)
    W.hat_felt_brim(m)
    # the coat flap held open: its lining and the wares sewn into it
    box(m, "tool_l", "cloak", -3.0, -2.0, -0.25, 6.0, 10.0, 0.75, key="flap")
    for k, (x, y, mat) in enumerate(((-2.25, -0.5, "glass"), (0.5, -0.5, "coin"), (-2.25, 2.5, "iron"), (0.5, 2.5, "herb"), (-1.0, 5.0, "meat"))):
        box(m, "tool_l", mat, x, y, 0.5, 1.5, 2.0, 0.75, key=f"ware{k}")
    box(m, "tool_r", "glass", -0.75, -2.0, -0.75, 1.5, 2.5, 1.5, key="vial")
    box(m, "tool_r", "dwood", -0.5, -2.75, -0.5, 1.0, 0.75, 1.0, key="stopper")


OPEN = (8.0, -7.0, -4.0)
role("dealer", "thieves", "Shady dealer", pals(("oat", "charcoal", "dbrown", "dbrown", "moss"), ("grey", "dbrown", "charcoal", "charcoal", "plum"),
                                               ("cream", "brown", "bark", "bark", "rust"), ("tan", "charcoal", "plum", "plum", "slate")), b_dealer,
     hands((-4.0, -5.0, -4.0), (4.0, -6.0, -4.0), tr=(0, 0), tl=(0, 0)),
     [F(30, **hands((-1.0, -8.0, -7.0), OPEN, tr=(0.2, 0), tl=(0, 0), hy=0.15, lean=0.12)),
      F(20, **hands((-2.5, -10.0, -7.5), OPEN, tr=(-0.2, 0.2), tl=(0, 0), hy=-0.2, lean=0.15)),
      F(24, **hands((-2.5, -10.0, -7.5), OPEN, tr=(0.1, -0.2), tl=(0, 0), hy=0.0, lean=0.18, hx=0.1)),
      F(20, **hands((-4.0, -5.0, -4.0), (4.0, -6.0, -4.0), tr=(0, 0), tl=(0, 0), hy=0.7)),
      F(16, **hands((-4.0, -5.0, -4.0), (4.0, -6.0, -4.0), tr=(0, 0), tl=(0, 0), hy=-0.7))],
     ("Psst. Genuine dragon tooth. Genuine something, anyway.", "Cures warts, curses and mothers-in-law. One vial left. Always one left."),
     carry=hands((-4.0, -5.0, -4.0), (4.0, -6.0, -4.0), tr=(0, 0), tl=(0, 0)), tool_r="up", tool_l="up", idle="look", free="r", hat_always=True,
     tune=lambda s: setattr(s, "expr", ["smirk", "grin", "smirk", "smile"][s.idx]))

# ==================================================================================== SLUM


def b_beggar(m, g):
    W.hat_hood(m, BODY[g]["bh"])
    cloak(m, g, 10.0)
    box(m, "tool_r", "wood", -2.0, -2.0, -2.0, 4.0, 2.25, 4.0, key="alms_bowl")
    box(m, "tool_r", "dwood", -1.5, -2.25, -1.5, 3.0, 0.25, 3.0, key="alms_in")
    box(m, "tool_r", "coin", -0.75, -2.5, -0.25, 1.0, 0.25, 1.0, key="alms_coin")
    W.site(m)
    ub(m, "sack", -8, 0, -3, 16, 0.25, 11, "mat")
    ub(m, "bark", 8, 0, -1, 1.5, 1.5, 12, "stick")
    ub(m, "sack", -11, 0, 1, 5, 5, 5, "bundle")


LAP = (3.0, -2.0, -5.5)
role("beggar", "slum", "Beggar", pals(("grey", "bark", "bark", "bark", "brown"), ("oat", "dbrown", "olive", "olive", "bark"),
                                      ("tan", "charcoal", "grey", "grey", "dbrown"), ("bark", "dbrown", "dbrown", "dbrown", "tan")), b_beggar,
     floor_sit((-3.0, -4.0, -7.0), LAP, tr=(0, 0), lean=0.08),
     [F(40, **floor_sit((-2.5, -5.0, -8.0), LAP, tr=(0, 0), lean=0.12, hx=-0.1)),
      F(14, **floor_sit((-2.0, -6.5, -9.0), LAP, tr=(0.1, 0), lean=0.2, hx=-0.3, hy=0.2)),
      F(10, **floor_sit((-2.0, -5.5, -9.0), LAP, tr=(0.1, 0), lean=0.18, hx=0.1)),
      F(30, **floor_sit((-2.0, -6.5, -9.0), LAP, tr=(0.1, 0), lean=0.18, hx=-0.25, hy=-0.25)),
      F(30, **floor_sit((-3.0, -3.5, -6.0), LAP, tr=(0, 0), lean=0.05, hx=0.15))],
     ("A copper for an old pair of legs? No hurry. I'm not going anywhere.", "Gates shut, purses shut. I've slept through worse."),
     brk=breaks((60, floor_sit((-3.0, -2.5, -5.0), LAP, tr=(0, 0), lean=-0.1, hx=0.2)),
                (40, floor_sit((-3.0, -2.5, -5.0), LAP, tr=(0, 0), lean=-0.05, hx=-0.05, hy=0.45))),
     seat=2, tool_r="up", tool_l="arm", bare=True, rags=True, gloves=False, hat_always=True,
     tune=lambda s: (setattr(s, "age", 2 if s.idx % 2 == 0 else 1), setattr(s, "expr", ["content", "focus", "content", "smile"][s.idx]),
                     s.gender == 0 and setattr(s, "beard", ["full", "short", "full", "short"][s.idx]),
                     setattr(s, "hairr", ramp(W.HAIRS[["grey", "dark", "ash", "brown"][s.idx]], 5)), setattr(s, "greyr", s.hairr)))


def b_urchin(m, g):
    B = BODY[g]
    W.hat_cap(m, "hat", rise=2.0, brim=True)
    box(m, "body", "rope", -B["bw"] / 2 - 0.25, -3.0, -2.25, B["bw"] + 0.5, 1.0, 4.5, key="rope_belt")
    box(m, "tool_r", "fruit", -1.25, 0.5, -1.25, 2.5, 2.5, 2.5, key="apple")


role("urchin", "slum", "Street urchin", pals(("oat", "bark", None, "brown", "rust"), ("grey", "dbrown", None, "moss", "moss"),
                                             ("tan", "brown", None, "charcoal", "slate"), ("olive", "charcoal", None, "dbrown", "oat")), b_urchin,
     hands((-5.0, -4.0, -4.0), (6.0, -2.0, -1.0)),
     [F(8, **hands((-3.5, -6.0, -7.0), (6.0, -2.0, -1.0), hx=0.2)), F(7, **hands((-3.5, -10.0, -7.0), (6.0, -2.0, -1.0), hx=-0.3)),
      F(8, **hands((-3.5, -6.0, -7.0), (6.0, -2.0, -1.0), hx=0.2)), F(7, **hands((-3.5, -10.0, -7.0), (6.0, -2.0, -1.0), hx=-0.3)),
      F(20, **hands((-3.0, -8.0, -7.0), (2.5, -8.0, -8.5), hx=-0.35, lean=0.05, hy=0.2)),
      F(14, **hands((-5.0, -4.0, -4.0), (1.0, -12.5, -5.5), hx=0.1)), F(20, **hands((-5.0, -4.0, -4.0), (6.0, -2.0, -1.0), hy=0.7, dy=0.4)),
      F(20, **hands((-5.0, -4.0, -4.0), (6.0, -2.0, -1.0), hy=-0.7, legs=(0.2, -0.2)))],
     ("Spare an apple core? I know every short cut in the city.", "I didn't see nothing. For a copper I might've."),
     carry=hands((-5.5, -3.0, -1.0), (5.5, -3.0, -1.0)), tool_r="arm", idle="look", free="l", bare=True, rags=True, rolled=True, skirted=False,
     tune=lambda s: (setattr(s, "age", 0), setattr(s, "beard", "none"), setattr(s, "stache", False), setattr(s, "stubble", False),
                     setattr(s, "scar", False), setattr(s, "expr", ["grin", "smile", "smirk", "grin"][s.idx]), setattr(s, "freckles", s.idx % 2 == 0)))

PLACES = ("bank", "ordering", "library", "arena", "prison", "barracks", "stables", "quay", "inn", "thieves", "slum")
CHILD = {"urchin": 0.7}  # keep in step with CapitalPlacesClient and CapitalTownsperson.dimensions

# ------------------------------------------------------------------------------------------------ plumbing into the worker generator


def knees(dy, hip, ln, _stand=W.knees):
    """Sitting (a hip angle past -1.2) as CapitalPlacesModel does it: shins hang from a bench; on the ground they lie flat unless the knee is up."""
    if hip < -1.2:
        return hip, (0.1 if dy > 7 and hip > -1.8 else -hip)
    return _stand(dy, hip, ln)


def posed(job, g, mode, t, _posed=W.posed):
    P, task = _posed(job, g, mode, t)
    s = W.pose_at(job, g, mode, t)
    if s["legr"] < -1.2:
        P["skirt"] = ((0, 0, 0), (-1.25, 0, 0))
        P["apron_low"] = ((0, 0, 0), (-1.4, 0, 0))
    P["beam"] = ((0, 0, 0), (0, 0, s["auxrx"]))
    return P, task


def variant(job, g, n, _variant=W.variant):
    S = _variant(job, g, n)
    if not job.skirted:
        S.skirt = False
    if job.tune:
        job.tune(S)
    if job.id in HOODED:  # long or curled hair would poke through the hood
        S.hair_style, S.fringe, S.sb, S.side, S.back, S.scarf = "short", 3, 7, 6, 9, False
    elif S.hair_style in ("bun", "curly") and job.id in HATTED:
        S.hair_style, S.fringe, S.sb, S.side, S.back = "tail", 3, 6, 5, 9
    S.sk = lambda d=0.0, s=S: shade(s.tone, 1.0 + d)
    return S


W.knees, W.posed, W.variant, W.make_painter = knees, posed, variant, painter
HOODED = {"scholar", "traveller", "smuggler", "beggar"}
HATTED = set()  # roles whose head part carries a hat box, filled by prepare()


def new_model(name):
    m = W.QModel(name, (128, 128), W.K, lambda mat, q: m.painter(mat, q))
    return m


def prepare(enum_file="TownRole.java"):
    java = re.findall(r'[A-Z_]+\("(\w+)"', (W.ROOT / "src/main/java/com/mechanical/capital" / enum_file).read_text())
    assert java == [r.id for r in ROLES], (java, [r.id for r in ROLES])
    W.JOB_INDEX = {r.id: i for i, r in enumerate(ROLES)}
    W.MODELS.clear()
    for r in ROLES:
        for g in (0, 1):
            m = new_model(f"{r.id}_{W.GENDERS[g]}")  # its own scope: the painter is looked up on this model
            W.build_body(m, g)
            r.build(m, g)
            if any(c["mname"].startswith("hat") or c["key"] == "helm" for c in m.by["head"]["cubes"]):
                HATTED.add(r.id)
            keys = [c["key"] for p in m.parts for c in p["cubes"]]
            assert len(keys) == len(set(keys)), (r.id, [k for k in keys if keys.count(k) > 1])
            W.MODELS[(r.id, g)] = (m, W.pack_any(m))
            if r.seat:  # moved off the seat, they walk upright
                r.carry = dict(rh=W.HANG_R, lh=W.HANG_L, lean=0.0, dy=0.0, legs=(0, 0), hx=0.0)
            solved = W.solve_job(r, g)
            if r.brk:
                base = dict(rh=W.HANG_R, lh=W.HANG_L, lean=0.0, dy=0.0)
                solved[0] = [W.solve_frame(r, g, f, base) for f in r.brk]
            elif r.seat:
                raise AssertionError(r.id + " sits and needs break frames")
            W.ALL[g][r.id] = solved


def write_poses(cls="CapitalPlacesPoses", script="scripts/gen_capital_places.py"):
    out = [f"""package com.mechanical.client.capital;

/**
 * GENERATED by {script}. Do not edit. FRAMES[gender][role][mode][frame][field], laid out as CapitalWorkerPoses'
 * (mode 0 break, 1 on the move, 2 work loop). Seated frames have a hip angle past -1.2 (CapitalPlacesModel).
 */
final class {cls} {{
    static final String[] ROLES = {{{", ".join(f'"{r.id}"' for r in ROLES)}}};
    static final float[][][][][] FRAMES = {{"""]
    for g in (0, 1):
        out.append("        {")
        for r in ROLES:
            modes = ['"' + ";".join(",".join(f"{v:.3f}" for v in fr) for fr in W.ALL[g][r.id][md]) + '"' for md in (0, 1, 2)]
            out.append(f"            role( // {r.id}\n                " + ",\n                ".join(modes) + "),")
        out.append("        },")
    tail = """    };

    private static float[][][] role(String... modes) {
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

    private CapitalPlacesPoses() {}
}
"""
    out.append(tail.replace("CapitalPlacesPoses", cls))
    (W.JAVA / f"{cls}.java").write_text("\n".join(out), encoding="utf-8")


def write_lang():
    p = W.A / "lang/en_us.json"
    t = p.read_text(encoding="utf-8")
    if '"entity.mechanical.capital_townsperson"' in t:
        return
    lines = ['  "entity.mechanical.capital_townsperson": "Capital Townsperson",',
             '  "item.mechanical.capital_townsperson_spawn_egg": "Capital Townsperson Spawn Egg",']
    for r in ROLES:
        for k, text in zip("ab", r.lines):
            lines.append(f'  "entity.mechanical.capital_townsperson.{r.id}.line.{k}": {W.json_s(text)},')
    idx = t.index('"item.mechanical.capital_guard_captain_spawn_egg"')
    eol = t.index("\n", idx) + 1
    p.write_text(t[:eol] + "\n".join(lines) + "\n" + t[eol:], encoding="utf-8", newline="\n" if "\r\n" not in t else "\r\n")


def egg(path):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            dx, dy = (x - 7.5) / 6.2, (y - 8.6) / 7.4
            if dx * dx + dy * dy <= 1:
                c = lerp(shade((92, 74, 82), 0.6), shade((92, 74, 82), 1.45), 0.5 - 0.5 * (dx * 0.6 + dy * 0.8))
                if h(x, y, 29) > 0.76:
                    c = (170, 146, 100)
                if 9 <= y <= 10:
                    c = (74, 96, 70)
                img.putpixel((x, y), (*c, 255))
    img.save(path)


def write_all():
    out = W.TEX / "entity/capital/places"
    out.mkdir(parents=True, exist_ok=True)
    methods, cases = [], []
    for i, r in enumerate(ROLES):
        for g in (0, 1):
            for n in range(SKINS):
                W.paint_skin(r, g, n)[0].save(out / f"{r.id}_{W.GENDERS[g]}_{n}.png", optimize=True)
            m, uv = W.MODELS[(r.id, g)]
            name = f"{r.id}{'MF'[g]}"
            methods.append(java_method(name, m.parts, uv, m.size))
            cases.append(f"            case {i * 2 + g} -> {name}();")
    methods.append("    static LayerDefinition of(int role, int gender) {\n        return switch (role * 2 + gender) {\n" + "\n".join(cases)
                   + "\n            default -> throw new IllegalArgumentException();\n        };\n    }\n")
    write_java(W.JAVA / "CapitalPlacesGeometry.java", "com.mechanical.client.capital", "CapitalPlacesGeometry", "scripts/gen_capital_places.py", methods)
    write_poses()
    egg(W.TEX / "item/capital_townsperson_spawn_egg.png")
    (W.A / "items/capital_townsperson_spawn_egg.json").write_text(
        '{\n  "model": {\n    "type": "minecraft:model",\n    "model": "mechanical:item/capital_townsperson_spawn_egg"\n  }\n}\n', encoding="utf-8")
    (W.A / "models/item/capital_townsperson_spawn_egg.json").write_text(
        '{\n  "parent": "minecraft:item/generated",\n  "textures": {\n    "layer0": "mechanical:item/capital_townsperson_spawn_egg"\n  }\n}\n', encoding="utf-8")
    write_lang()


# ------------------------------------------------------------------------------------------------ previews

BG = (46, 40, 40)
VIEW = {"prisoner": 0.35}


def render(r, g, n, mode, t, yaw=0.7, cell=(240, 320)):
    from model_preview import texels, view
    m, uv = W.MODELS[(r.id, g)]
    img = W.paint_skin(r, g, n)[0]
    P, task = W.posed(r, g, mode, t)
    pos, nrm, col, two_ = texels(W.visible_parts(m, task, mode), uv, W.K, img, None, P)
    scale = cell[1] / 42.0
    centre = np.array([0.0, 24 - 21.0 + 3.0, -4.0])
    out = view(pos, nrm, col, two_, yaw, 0.22, scale * CHILD.get(r.id, 1.0), cell, W.K, centre + (0, (1 - CHILD.get(r.id, 1.0)) * 18, 0))
    return out.convert("RGB")


def sheet(cells, labels, cols, path, title):
    cw, ch = cells[0].size
    rows = (len(cells) + cols - 1) // cols
    out = Image.new("RGB", (cw * cols, 20 + (ch + 16) * rows), BG)
    d = ImageDraw.Draw(out)
    d.text((6, 5), title, fill=(240, 230, 210))
    for i, im in enumerate(cells):
        x, y = (i % cols) * cw, 20 + (i // cols) * (ch + 16)
        out.paste(im, (x, y + 16))
        d.text((x + 4, y + 3), labels[i], fill=(220, 210, 190))
    out.save(path)


def previews(d):
    from model_preview import texels, view
    d.mkdir(parents=True, exist_ok=True)
    for place in PLACES:
        rs = [r for r in ROLES if r.place == place]
        cells = [render(r, g, (i + g * 2) % SKINS, 2, 0, VIEW.get(r.id, 0.65)) for g in (0, 1) for i, r in enumerate(rs)]
        sheet(cells, [r.id for _ in (0, 1) for r in rs], len(rs), d / f"place_{place}.png", f"{place}: male above, female below")
    for r in ROLES:
        total = sum(f[0] for f in W.ALL[0][r.id][2])
        times, acc = [], 0
        for f in W.ALL[0][r.id][2]:
            times.append(acc + f[0] * 0.1)
            acc += f[0]
        times = times if len(times) <= 8 else [total * q / 8 for q in range(8)]
        yw = VIEW.get(r.id, 0.9)
        cells = [render(r, 0, 1, 2, t, yw, (220, 300)) for t in times]
        bt = [0] + [sum(f[0] for f in W.ALL[1][r.id][0][:k]) for k in (1, 2)]
        cells += [render(r, 1, 2, 0, t, yw, (220, 300)) for t in bt] + [render(r, 1, 0, 1, 0, -0.6, (220, 300))]
        labels = [f"work {i}" for i in range(len(times))] + ["break 0 (f)", "break 1", "break 2", "move"]
        sheet(cells, labels, 6, d / f"work_{r.id}.png", r.label)
    for part in range(2):
        group = ROLES[part * 16:(part + 1) * 16]
        cells = []
        for r in group:
            for g in (0, 1):
                for n in (0, 2):
                    m, uv = W.MODELS[(r.id, g)]
                    img = W.paint_skin(r, g, n)[0]
                    hp = next(p for p in m.parts if p["name"] == "head")
                    hp["parent"] = None
                    keep = [p for p in m.parts if p["name"] in ("head", "plume")]
                    pos, nrm, col, two_ = texels(keep, uv, W.K, img, None, None)
                    hp["parent"] = "body"
                    centre = (pos.min(0) + pos.max(0)) / 2
                    cells.append(view(pos, nrm, col, two_, 0.3, 0.06, 8.0, (130, 140), W.K, centre).convert("RGB"))
        sheet(cells, [f"{r.id} {'mf'[g]}" for r in group for g in (0, 1) for n in (0, 2)], 8, d / f"faces_{part + 1}.png", "faces")


def main():
    prepare()
    write_all()
    if "--preview" in sys.argv:
        previews(Path(sys.argv[sys.argv.index("--preview") + 1]))


if __name__ == "__main__":
    main()
