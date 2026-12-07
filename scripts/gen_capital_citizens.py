"""The Capital's citizens (capital/CapitalCitizen.java, capital/CitizenRole.java): noble quarter, shops and market hall, the forecourt
outside the King's Gate, catacombs and sewers, the Eastern Craft Market. Built on gen_capital_places.py (roles, seated poses, render) and through it on
gen_capital_workers.py (body, faces, painter, arm IK), so fixes there come along on the next run. Writes:
- client/capital/CapitalCitizenGeometry.java, CapitalCitizenPoses.java, textures/entity/capital/citizens/<role>_<m|f>_<n>.png, the egg,
  and the lang lines.
- --preview <dir>: a montage per section, a work strip per role, face close-ups.
Run: python scripts/gen_capital_citizens.py   (add --preview <dir>)
"""
import math
import sys
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
import gen_capital_places as P  # noqa: E402
from box_paint import h, java_method, lerp, shade, write_java  # noqa: E402

W = P.W
at, ramp, light, cloth, BODY = W.at, W.ramp, W.light, W.cloth, W.BODY
box, ub, table, apron, hands, two, F = W.box, W.ub, W.table, W.apron, W.hands, W.two, W.F
robe, cloak, belt_side, chain, sheathed, counter, bench, sit, floor_sit, breaks, behind, pals, role = (
    P.robe, P.cloak, P.belt_side, P.chain, P.sheathed, P.counter, P.bench, P.sit, P.floor_sit, P.breaks, P.behind, P.pals, P.role)
SKINS = 4
NAME = "capital_citizen"
SECTIONS = ("noble", "shops", "forecourt", "under", "craft")
P.ROLES.clear()
ROLES = P.ROLES

W.C.update(wine=(94, 38, 46), forest=(46, 70, 52), midnight=(40, 46, 72), ashen=(112, 108, 104), ochre=(150, 118, 62),
           mauve=(110, 82, 96), ivory=(204, 194, 168), crimson=(128, 28, 40), royal=(38, 54, 122), emerald=(28, 92, 66), plum=(98, 40, 98))
NOBLES = ("noble", "youngnoble", "noblechild")
GOLD_TRIM = (190, 152, 74)

# ------------------------------------------------------------------------------------------------ materials

_places_painter = P.painter
FLAT = {"gem_r": (128, 40, 48), "gem_b": (52, 78, 124), "gem_g": (52, 104, 74), "bone": (200, 190, 162), "cheese": (190, 152, 78),
        "rind": (150, 104, 56), "spice_r": (140, 58, 36), "spice_y": (176, 134, 48), "spice_g": (102, 110, 62), "toy_r": (136, 60, 48),
        "toy_b": (62, 84, 116), "rat": (92, 80, 70), "ratpink": (168, 120, 112), "muck": (66, 62, 40), "bottle": (46, 70, 50),
        "glow": (232, 176, 92), "velvet_c": (90, 40, 52), "ribbon": (128, 62, 84), "ivory_t": (196, 184, 156),
        "orb": (112, 132, 136), "jugclay": (134, 90, 68), "tomb": (112, 108, 100),
        "wetclay": (122, 92, 76), "greenware": (164, 130, 104), "shaving": (192, 160, 110), "hide_t": (156, 116, 78), "amber": (158, 106, 44),
        "withy": (146, 116, 70), "hollow": (38, 28, 22), "slip": (112, 96, 84), "beech": (184, 134, 90)}
FURS = [(96, 66, 44), (100, 90, 82), (56, 42, 36), (138, 108, 74)]


def painter(S):
    base = _places_painter(S)

    def colour(mat, q):
        f = light(q, 0.8)
        if mat in FLAT:
            n = h(q.i, q.j, 101)
            return shade(FLAT[mat], (0.7 + 0.35 * f) * (1.14 if n > 0.82 else 0.86 if n < 0.14 else 1.0))
        if mat == "wicker":  # over and under: two-texel strands, offset row by row
            return shade((156, 120, 72), (0.7 + 0.35 * f) * (1.12 if (q.i // 2 + q.j // 2) % 2 else 0.8) * (0.8 if q.j % 2 else 1.0))
        if mat == "firebrick":
            mortar = q.j % 3 == 0 or (q.i + (q.j // 3) * 3) % 6 == 0
            return shade((150, 132, 112) if mortar else (128, 76, 56), (0.7 + 0.35 * f) * (0.86 if h(q.i // 5, q.j // 3, 109) > 0.7 else 1.0))
        if mat == "canvas":  # sun-bleached cloth: sewn lengths, a patch, grime at the foot
            along = q.i if q.face in ("front", "back") else q.i + 3
            patch = 5 <= along % 23 < 11 and 14 <= q.j % 31 < 21
            c = (122, 104, 82) if patch else (166, 150, 118)
            return shade(c, (0.72 + 0.35 * f) * (0.74 if along % 9 == 0 else 1.0) * (0.93 if h(q.i, q.j // 2, 113) > 0.8 else 1.0)
                         * (0.82 if q.face not in ("top", "bottom") and q.fh > 12 and q.j > q.fh - 5 else 1.0))
        if mat in ("wetclay", "greenware", "jugclay"):  # thrown clay is smooth: rings, no speckle
            return shade(FLAT[mat], (0.7 + 0.35 * f) * (0.92 if q.face not in ("top", "bottom") and q.j == q.fh - 1 else 1.0))
        if mat == "fur":
            c = FURS[S.idx % 4]
            n = h(q.i, q.j // 2, 103)  # short strokes
            return shade(c, (0.72 + 0.35 * f) * (1.45 if n > 0.72 else 0.68 if n < 0.25 else 1.0))
        if mat == "hat_feather" and S.hat_on:  # a muted dyed plume
            return shade(FLAT["ribbon"], 0.65 + 0.4 * f)
        c = base(mat, q)
        if c is not None and S.job.id in NOBLES and mat in ("robe", "cloak", "torso", "bust", "arm", "fore", "skirt"):
            gold = shade(GOLD_TRIM, (0.75 + 0.35 * f) * (0.82 if (q.i + q.j) % 3 == 0 else 1.05))
            side = q.face not in ("top", "bottom")
            if mat in ("robe", "cloak", "skirt") and side and q.j >= q.fh - 2 or mat == "fore" and side and q.fh - 5 <= q.j < q.fh - 3:
                return gold
            if mat in ("robe", "torso", "bust") and q.face == "front" and 0.5 <= abs(q.x) < 1.0:
                return gold  # the two edges of the opening
            if mat in ("robe", "cloak", "skirt", "torso") and abs(q.i % 6 - 2.5) + abs((q.j + (q.i // 6) * 3) % 6 - 2.5) <= 1.0:
                return shade(c, 1.38)  # the damask's lozenges
        if c is not None and S.job.id == "sewercleaner" and mat in ("shin", "leather") and h(q.i, q.j // 2, 107) > 0.7:
            c = lerp(c, FLAT["muck"], 0.7)
        return c

    return colour


W.make_painter = painter
P.painter = painter

# ------------------------------------------------------------------------------------------------ shared pieces


def front(g):
    """The z just in front of the chest."""
    return -3.5 if g else -2.75


def fur_collar(m, g, depth=3.0):
    B = BODY[g]
    w = B["bw"] + 5.0
    box(m, "body", "fur", -w / 2, -B["bh"] - 0.75, -4.0 if g else -3.25, w, depth, 7.0, key="fur_collar")


def lantern(m, part="tool_l"):
    """A hand lantern hanging from its ring (the ring is in the fist)."""
    box(m, part, "iron", -0.75, -0.5, -0.5, 1.5, 1.0, 1.0, key="lan_ring")
    box(m, part, "iron", -2.0, 0.5, -2.0, 4.0, 0.75, 4.0, key="lan_cap")
    box(m, part, "glow", -1.5, 1.25, -1.5, 3.0, 3.0, 3.0, key="lan_glass")
    box(m, part, "iron", -2.0, 4.25, -2.0, 4.0, 0.75, 4.0, key="lan_base")
    for i, (x, z) in enumerate(((-1.75, -1.75), (1.25, -1.75), (-1.75, 1.25), (1.25, 1.25))):
        box(m, part, "iron", x, 1.25, z, 0.5, 3.0, 0.5, key=f"lan_bar{i}")


def toy_horse(m, part):
    box(m, part, "wood", -2.0, -1.0, -0.75, 4.0, 2.0, 1.5, key="horse_body")
    box(m, part, "wood", -2.5, -3.25, -0.5, 1.5, 2.5, 1.0, key="horse_neck")
    box(m, part, "toy_r", -3.25, -3.5, -0.5, 1.5, 1.25, 1.0, key="horse_head")
    for i, x in enumerate((-1.75, 1.0)):
        box(m, part, "dwood", x, 1.0, -0.5, 0.75, 1.75, 1.0, key=f"horse_leg{i}")


def shop(m, kind, top=13.0):
    """The eight counters: the same working height, nothing else in common."""
    W.site(m)
    under = top - 1.5
    if kind != "cheesewine":
        ub(m, "plank" if kind in ("spicer", "toymaker", "weaponseller") else "dwood", -11.5, under, -13.5, 23, 1.5, 8, "counter_top")
    if kind == "jeweller":  # a closed cabinet: velvet panels, brass corners
        ub(m, "dwood", -10.5, 0, -13.0, 21, under, 6, "case")
        for i, x in enumerate((-9.0, -2.75, 3.5)):
            ub(m, "velvet_c", x, 2.0, -13.25, 5.5, under - 4.0, 0.5, f"panel{i}")
        for i, x in enumerate((-11.0, 9.75)):
            ub(m, "brass", x, 0, -13.5, 1.25, under, 1.25, f"corner{i}")
        ub(m, "brass", -11.5, under, -13.75, 23, 0.5, 0.5, "lip")
    elif kind == "bookseller":  # shelves full of books to the street
        for i, x in enumerate((-11.0, -0.5, 10.0)):
            ub(m, "wood", x, 0, -13.0, 1.0, under, 6, f"side{i}")
        ub(m, "dwood", -11, 0, -7.5, 22, under, 0.5, "back")
        for k, y in enumerate((0.5, under / 2)):
            ub(m, "wood", -10, y, -13.0, 20, 0.5, 5.5, f"shelf{k}")
            for i, (x, w, hh) in enumerate(((-9.75, 4.0, 4.0), (-5.5, 3.0, 3.5), (0.75, 5.5, 4.0), (6.5, 3.0, 3.0))):
                ub(m, "books", x, y + 0.5, -12.5, w, min(hh, under / 2 - 1.0), 3.0, f"row{k}{i}")
    elif kind == "hatter":  # a table in a scalloped cloth, hat boxes below
        for i, x in enumerate((-10.5, 9.5)):
            ub(m, "dwood", x, 0, -12.5, 1.0, under, 1.0, f"leg{i}")
            ub(m, "dwood", x, 0, -7.5, 1.0, under, 1.0, f"leg_b{i}")
        ub(m, "velvet_c", -11.25, under - 3.5, -13.75, 22.5, 3.5, 0.5, "drape")
        for i in range(5):
            ub(m, "velvet_c", -10.5 + i * 4.5, under - 5.0, -13.75, 3.0, 1.5, 0.5, f"scallop{i}")
        ub(m, "brass", -11.25, under - 1.0, -14.0, 22.5, 0.5, 0.5, "braid_trim")
        for i, (x, base, w, hh, mat) in enumerate(((-4.0, 0, 6.0, 3.5, "toy_b"), (-4.0, 3.5, 4.5, 2.5, "ivory_t"), (4.0, 0, 7.0, 3.5, "sack"))):
            rounded(m, "site", mat, x, base, -10.0, w, hh, f"hbox{i}")
            rounded(m, "site", "dwood", x, base + hh, -10.0, w + 0.5, 0.5, f"hlid{i}")
    elif kind == "spicer":  # trestles, a striped runner, store jars underneath
        for i, x in enumerate((-9.5, 8.0)):
            ub(m, "wood", x, 0, -12.5, 1.5, under, 1.0, f"trestle{i}")
            ub(m, "wood", x, 0, -8.0, 1.5, under, 1.0, f"trestle_b{i}")
            ub(m, "wood", x, 3.0, -11.5, 1.5, 1.0, 3.5, f"stretch{i}")
        for i in range(7):
            ub(m, "spice_r" if i % 2 else "ivory_t", -7.0 + i * 2.0, under - 4.5, -13.75, 2.0, 4.5, 0.5, f"runner{i}")
        for i, x in enumerate((-5.0, 0.0, 5.0)):
            rounded(m, "site", "jugclay", x, 0, -10.0, 4.0, 4.5 - (i % 2), f"jar{i}")
            rounded(m, "site", "dwood", x, 4.5 - (i % 2), -10.0, 2.5, 1.0, f"jar_lid{i}")
    elif kind == "curio":  # an old chest of drawers on feet
        ub(m, "dwood", -10.5, 1.5, -13.0, 21, under - 1.5, 6, "chest")
        for i, x in enumerate((-10.5, 8.5)):
            ub(m, "dwood", x, 0, -13.0, 2.0, 1.5, 2.0, f"foot{i}")
        hh = (under - 2.5) / 3
        for k in range(3):
            for i, x in enumerate((-9.75, -3.0, 3.75)):
                y = 2.0 + k * hh
                ub(m, "wood", x, y, -13.25, 6.0, hh - 0.75, 0.5, f"drawer{k}{i}")
                ub(m, "brass", x + 2.5, y + hh / 2 - 0.75, -13.75, 1.0, 1.0, 0.5, f"knob{k}{i}")
    elif kind == "weaponseller":  # a heavy open bench, a shield leaning on it
        for i, x in enumerate((-11.0, 8.5)):
            ub(m, "dwood", x, 0, -13.0, 2.5, under, 6, f"post{i}")
        ub(m, "plank", -9.0, 3.0, -12.5, 18, 1.0, 5.0, "low_shelf")
        for i, x in enumerate((-6.0, -2.0)):
            ub(m, "leather", x, 4.0, -12.0, 1.5, 1.0, 4.0, f"scab{i}")
        ub(m, "iron", -11.25, under - 2.0, -13.5, 22.5, 1.0, 0.5, "strap_iron")
        for i, (w, hh, y, d) in enumerate(((5.0, 9.0, 0.0, 0.5), (7.0, 7.0, 1.0, 1.0), (8.0, 5.0, 2.0, 1.5))):
            ub(m, "toy_b", 4.0 - w / 2, y, -14.0 - d / 2, w, hh, d, f"shield{i}")
        ub(m, "iron", 3.0, 3.5, -15.5, 2.0, 2.0, 1.0, "boss")
    elif kind == "toymaker":  # an open workbench with toys on the shelf below
        for i, (x, zz) in enumerate(((-10.5, -13.0), (9.0, -13.0), (-10.5, -8.0), (9.0, -8.0))):
            ub(m, "wood", x, 0, zz, 1.5, under, 1.5, f"leg{i}")
        ub(m, "wood", -10.5, 3.0, -13.0, 21, 1.0, 6.5, "shelf")
        ub(m, "toy_r", -8.0, 4.0, -12.0, 6.0, 1.5, 3.0, "boat_hull")
        ub(m, "dwood", -5.25, 5.5, -10.75, 0.5, 4.0, 0.5, "boat_mast")
        ub(m, "ivory_t", -4.75, 6.5, -10.75, 3.0, 2.5, 0.5, "boat_sail")
        ub(m, "toy_b", 1.0, 5.0, -12.0, 4.0, 2.0, 2.5, "cart")
        for i, x in enumerate((1.0, 4.0)):
            ub(m, "dwood", x, 4.0, -12.5, 1.0, 1.5, 3.5, f"cart_wheel{i}")
        ub(m, "wood", 6.5, 4.0, -11.5, 2.0, 3.5, 2.0, "skittle")
    else:  # cheese and wine: a board laid across two casks
        for i, x in enumerate((-7.5, 7.5)):
            rounded(m, "site", "barrel", x, 0, -10.0, 7.0, under, f"stand{i}")
        ub(m, "plank", -11.5, under, -13.5, 23, 1.5, 8, "counter_top")
        ub(m, "sack", -3.0, under - 4.0, -13.75, 6.0, 4.0, 0.5, "cloth")


def helm(m):
    box(m, "head", "iron", -4.75, -9.5, -4.75, 9.5, 3.0, 9.5, key="helm")
    box(m, "head", "iron", -5.5, -7.0, -5.5, 11, 0.75, 11, key="helm_brim")
    box(m, "head", "iron", -3.0, -10.5, -3.0, 6, 1.0, 6, key="helm_top")


def lively(*exprs):
    return lambda s: setattr(s, "expr", exprs[s.idx % len(exprs)])


def young(s):
    """No grey hair on the young (the colour was drawn from the age before the tune)."""
    if s.hair in (W.HAIRS["grey"], W.HAIRS["white"], W.HAIRS["ash"]):
        s.hair = W.HAIRS[("brown", "blond", "dark", "chestnut")[s.idx % 4]]
        s.hairr = s.greyr = ramp(s.hair, 5)


def child(*exprs):
    def f(s):
        young(s)
        s.age, s.beard, s.stache, s.stubble, s.scar, s.glasses = 0, "none", False, False, False, False
        s.expr, s.freckles = exprs[s.idx % len(exprs)], s.idx % 2 == 0
    return f


def grown(*exprs, age=None, stubble=False):
    def f(s):
        s.expr = exprs[s.idx % len(exprs)]
        if age is not None:
            s.age = age[s.idx % len(age)]
            if s.age == 0:
                young(s)
        if stubble:
            s.stubble = s.gender == 0 and s.beard == "none"
    return f


def stand(rh=(-5.5, -3.0, -2.0), lh=(5.5, -3.0, -2.0), **kw):
    return hands(rh, lh, **kw)


# ==================================================================================== NOBLE QUARTER


def b_noble(m, g):
    robe(m, g, 12.5 if g else 8.5)
    fur_collar(m, g)
    chain(m, g)
    w = BODY[g]["bw"] + 1.5
    box(m, "body", "brass", -w / 2, -2.75, -3.5 if g else -3.0, w, 1.0, 6.5, key="gold_belt")
    box(m, "body", "gem_r" if g else "gem_b", -0.75, -BODY[g]["bh"] + 3.0, front(g) - 0.75, 1.5, 1.5, 0.5, key="pendant")
    if g:  # a thin circlet; a folding fan
        box(m, "head", "brass", -4.4, -7.25, -4.4, 8.8, 0.5, 8.8, key="circlet")
        box(m, "head", "gem_r", -0.5, -7.5, -4.75, 1.0, 1.0, 0.5, key="circlet_gem")
        box(m, "tool_r", "dwood", -0.4, -1.5, -0.4, 0.8, 2.5, 0.8, key="fan_grip")
        box(m, "tool_r", "velvet_c", -1.5, -3.0, -0.25, 3.0, 1.5, 0.5, key="fan_low")
        box(m, "tool_r", "velvet_c", -2.75, -4.5, -0.25, 5.5, 1.5, 0.5, key="fan_mid")
        box(m, "tool_r", "ivory_t", -2.75, -5.0, -0.25, 5.5, 0.5, 0.5, key="fan_edge")
    else:  # a velvet cap and a cane that reaches the ground
        W.hat_beret(m)
        box(m, "tool_r", "dwood", -0.5, -1.0, -0.5, 1.0, 15.0, 1.0, key="cane")
        box(m, "tool_r", "brass", -0.75, -2.0, -0.75, 1.5, 1.25, 1.5, key="cane_knob")


NB = hands((-6.0, -3.0, -3.0), (3.0, -4.0, -4.5), tr=(0.0, 0))
role("noble", "noble", "Lord and lady", pals(("crimson", "charcoal", "royal", "charcoal", "ochre"), ("ivory", "dbrown", "crimson", "crimson", "ochre"),
                                             ("emerald", "charcoal", "plum", "emerald", "ivory"), ("royal", "charcoal", "emerald", "royal", "ochre")),
     b_noble, NB,
     [F(60, **dict(NB, hx=-0.1)), F(24, **dict(NB, hy=0.45, hx=-0.12)), F(30, **dict(NB, hy=0.45, hx=-0.12)),
      F(20, **hands((-6.0, -3.0, -3.0), (1.5, -11.0, -5.0), tr=(0.0, 0), hx=-0.05, hy=-0.1)),
      F(26, **hands((-6.0, -3.0, -3.0), (1.5, -11.0, -5.0), tr=(0.0, 0), hx=0.05, hy=-0.35)), F(40, **dict(NB, hx=-0.05, hy=-0.2))],
     ("Our house has held its seat since the walls were half this height. You may address me briefly.",
      "The gates are shut and the season is dull. One walks, one is seen, one goes home."),
     tool_r="up", idle="look", free="l", cuffs=True, hat_always=True, skirted=False,
     tune=grown("content", "smile", "smirk", "content"))


def b_youngnoble(m, g):
    robe(m, g, 12.0 if g else 4.5)
    W.hat_felt_brim(m, plume=True) if not g else None
    cloak(m, g, 9.0)
    sheathed(m, g) if not g else belt_side(m, g, "leather", -1, -2.0, 1.5, 3.0, 2.0, "purse")
    # a pair of gloves slapped against the palm
    box(m, "tool_r", "leather", -1.25, -1.0, -0.75, 2.5, 2.0, 1.5, key="gloves")
    box(m, "tool_r", "leather", -1.0, 1.0, -0.5, 2.0, 3.0, 1.0, key="glove_fingers")


YN = hands((-5.5, -4.0, -4.0), (6.0, -3.5, 1.0), pl=(1.0, 0.2, 0.9))
role("youngnoble", "noble", "Young noble", pals(("ivory", "midnight", "crimson", "crimson", "ochre"), ("ivory", "charcoal", "emerald", "emerald", "ivory"),
                                                ("plum", "charcoal", "royal", "royal", "ochre"), ("ivory", "emerald", "plum", "charcoal", "ochre")),
     b_youngnoble, YN,
     [F(10, **dict(YN, hy=0.2)), F(6, **hands((-1.0, -7.0, -6.5), (3.0, -6.0, -6.0), hx=0.1)), F(8, **hands((-3.5, -8.0, -6.5), (3.0, -6.0, -6.0))),
      F(6, **hands((-1.0, -7.0, -6.5), (3.0, -6.0, -6.0), hx=0.05)), F(30, **dict(YN, hy=-0.5, hx=-0.12, lean=-0.06, legs=(0.12, -0.1))),
      F(40, **dict(YN, hy=0.4, hx=-0.15, lean=-0.05))],
     ("Father says I must learn the estate. I have learned that it is very large and very dull.",
      "Have you truly been past the walls? Sit and tell me. Quietly, my tutor has ears."),
     carry=YN, tool_r="arm", idle="look", free="l", cuffs=True, hat_always=True, skirted=False,
     tune=grown("smirk", "grin", "smile", "smirk", age=(0,)))


def b_noblechild(m, g):
    robe(m, g, 10.0 if g else 4.0)
    if not g:
        W.hat_beret(m)
    box(m, "body", "fur", -BODY[g]["bw"] / 2 - 0.5, -BODY[g]["bh"] - 0.5, -3.25, BODY[g]["bw"] + 1.0, 1.75, 6.0, key="child_collar")
    toy_horse(m, "tool_r")


NC = hands((-3.0, -7.0, -6.5), (3.5, -4.0, -3.0))
role("noblechild", "noble", "Noble child", pals(("ivory", "charcoal", "crimson", "crimson", "ochre"), ("ivory", "midnight", "emerald", "emerald", "ivory"),
                                                ("plum", "charcoal", "royal", "royal", "ochre"), ("ivory", "forest", "plum", "plum", "ochre")),
     b_noblechild, NC,
     [F(12, **dict(NC, hx=0.2)), F(10, **hands((-4.5, -10.0, -7.0), (3.5, -4.0, -3.0), hx=-0.15, hy=0.3)),
      F(10, **hands((-2.0, -7.0, -7.5), (3.5, -4.0, -3.0), hx=0.2)), F(10, **hands((0.0, -10.0, -7.0), (3.5, -4.0, -3.0), hx=-0.1, hy=-0.3, dy=0.4)),
      F(24, **hands((-1.0, -7.0, -6.5), (2.0, -7.0, -6.5), hx=0.3)), F(20, **dict(NC, hy=0.6)), F(16, **dict(NC, hy=-0.5, legs=(0.18, -0.15)))],
     ("My horse is called General. He has never lost a battle.", "I'm not allowed to talk to people from the road. So this isn't talking."),
     tool_r="up", idle="look", free="l", hat_always=True, skirted=False, tune=child("grin", "smile", "smirk", "grin"))


def b_attendant(m, g):
    """Male a valet with the master's folded cloak over the arm, female a lady's companion with a small book."""
    robe(m, g, 11.5 if g else 3.5)
    if g:
        W.hat_kerchief(m)
        box(m, "tool_r", "leather", -2.0, -0.5, -2.5, 4.0, 1.0, 4.0, key="book")
        box(m, "tool_r", "page", -1.75, -1.0, -2.25, 3.5, 0.5, 3.5, key="book_pages")
    else:
        box(m, "tool_r", "dwood", -2.0, -0.5, -0.75, 4.0, 1.0, 1.5, key="brush")
        box(m, "tool_r", "bristle", -1.75, 0.5, -0.5, 3.5, 1.25, 1.0, key="brush_hair")
    # folded over the left forearm
    box(m, "left_fore", "cloth_c", -2.25, 1.5, -2.25, 4.5, 2.5, 4.5, key="fold_top")
    box(m, "left_fore", "cloth_c", -2.0, 2.0, 1.5, 4.0, 5.5, 1.0, key="fold_hang")
    box(m, "left_fore", "fur", -2.25, 6.5, 1.25, 4.5, 1.25, 1.5, key="fold_fur")


AT = hands((-4.0, -5.0, -4.5), (4.0, -5.5, -6.0))
role("attendant", "noble", "Valet and lady's companion",
     pals(("ivory", "charcoal", "charcoal", "charcoal", "ashen"), ("ivory", "midnight", "midnight", "ashen", "ochre"),
          ("ivory", "charcoal", "forest", "wine", "ashen"), ("ashen", "dbrown", "mauve", "charcoal", "ivory")), b_attendant, AT,
     [F(40, **dict(AT, hx=0.05)), F(10, **hands((1.0, -7.0, -7.0), (4.0, -5.5, -6.0), hx=0.35)), F(10, **hands((3.0, -4.5, -6.5), (4.0, -5.5, -6.0), hx=0.35)),
      F(10, **hands((1.0, -7.0, -7.0), (4.0, -5.5, -6.0), hx=0.35)), F(30, **dict(AT, hy=0.5)), F(14, **dict(AT, lean=0.2, hx=0.2)),
      F(30, **dict(AT, hy=-0.3))],
     ("My lord is not receiving. My lady is not receiving. I, as it happens, have a moment.",
      "A good servant hears everything and repeats the half that is safe."),
     carry=AT, tool_r="up", idle="look", free="r", cuffs=True, shirt_style="vest", skirted=True, tune=grown("smile", "content", "smirk", "smile"))


def b_houseguard(m, g):
    B = BODY[g]
    helm(m)
    z = front(g)
    w = B["bw"] - 1.0
    # a plain two-colour surcoat of the house: no emblem of the city
    box(m, "body", "cloth_a", -w / 2, -B["bh"] + 0.5, z, w, B["bh"] - 2.5, 0.75, key="coat_front")
    box(m, "body", "cloth_b", -w / 2 - 0.1, -B["bh"] + 3.5, z - 0.25, w + 0.2, 2.0, 0.5, key="coat_band")
    box(m, "body", "cloth_a", -w / 2, -B["bh"] + 0.5, 2.0, w, B["bh"] + 4.0, 0.75, key="coat_back")
    m.part("apron_low", "body", (0, 0, 0))
    box(m, "apron_low", "cloth_a", -w / 2, -1.0, z, w, 6.0, 0.75, key="coat_low")
    box(m, "apron_low", "cloth_b", -w / 2 - 0.1, 3.5, z - 0.1, w + 0.2, 1.0, 0.9, key="coat_hem")
    sheathed(m, g)
    box(m, "tool_r", "dwood", -0.5, -14.0, -0.5, 1.0, 31.0, 1.0, key="spear")
    box(m, "tool_r", "iron", -0.75, -15.5, -0.75, 1.5, 1.5, 1.5, key="spear_socket")
    box(m, "tool_r", "steel", -0.25, -20.0, -1.25, 0.5, 4.5, 2.5, key="spear_head")


HG = hands((-6.5, -6.0, -4.5), (6.0, -3.5, 1.0), tr=(0.0, 0), pl=(1.0, 0.2, 0.9))
role("houseguard", "noble", "House guard", pals(("ashen", "charcoal", "wine", "grey", "ivory"), ("grey", "dbrown", "forest", "grey", "ochre"),
                                                ("ashen", "charcoal", "mauve", "grey", "charcoal"), ("grey", "charcoal", "ochre", "grey", "midnight")),
     b_houseguard, HG,
     [F(60, **HG), F(30, **dict(HG, hy=0.55)), F(36, **dict(HG, hy=0.55)), F(30, **dict(HG, hy=-0.55)), F(36, **dict(HG, hy=-0.5)),
      F(16, **hands((-6.5, -6.0, -4.5), (6.0, -3.0, -1.0), tr=(0.1, 0), legs=(0.1, -0.1), dy=0.3))],
     ("This door belongs to my master, not to the crown. I answer to him.", "Wear the city's colours if you like. I wear the house's. Move along."),
     carry=HG, tool_r="up", idle="look", free="l", gloves=True, quilt=True, skirted=False, hat_always=True,
     tune=grown("focus", "content", "focus", "smirk", stubble=True))


# ==================================================================================== SHOPS AND MARKET HALL


def b_jeweller(m, g):
    robe(m, g, 10.0 if g else 4.0)
    W.hat_cap(m, "hat", rise=1.0)
    box(m, "tool_r", "brass", -1.0, -1.0, -1.75, 2.0, 2.0, 2.5, key="loupe")
    box(m, "tool_r", "glass", -0.75, -0.75, -2.25, 1.5, 1.5, 0.5, key="loupe_glass")
    box(m, "tool_l", "brass", -0.5, -1.25, -0.5, 1.0, 1.5, 1.0, key="ring")
    box(m, "tool_l", "gem_r", -0.5, -2.0, -0.5, 1.0, 0.75, 1.0, key="ring_stone")
    shop(m, "jeweller")
    ub(m, "velvet_c", -6.5, 13.0, -12.5, 9, 0.75, 5, "tray")
    for i, mat in enumerate(("gem_r", "gem_b", "gem_g", "brass", "gem_b", "brass", "gem_r", "gem_g")):
        ub(m, mat, -5.75 + (i % 4) * 2.25, 13.75, -11.5 + (i // 4) * 2.25, 1.0, 0.75, 1.0, f"stone{i}")
    ub(m, "dwood", 4.0, 13.0, -12.5, 6, 3.5, 4, "casket")
    ub(m, "brass", 3.9, 15.0, -12.6, 6.2, 0.5, 4.2, "casket_band")


EYE = (-2.5, -13.5, -5.5)
JW = (3.0, -7.0, -7.0)
role("jeweller", "shops", "Jeweller", pals(("ivory", "charcoal", "midnight", "charcoal", "ashen"), ("ashen", "dbrown", "wine", "wine", "ochre"),
                                           ("ivory", "charcoal", "forest", "forest", "ashen"), ("oat", "charcoal", "charcoal", "mauve", "ochre")),
     b_jeweller, hands((-4.0, -4.5, -7.0), (4.0, -4.5, -7.0), tr=(0, 0), tl=(0, 0), lean=0.05),
     [F(16, **hands((-4.0, -4.5, -8.0), JW, tr=(0, 0), tl=(0, 0), lean=0.1, hx=0.4)),
      F(34, **hands(EYE, (0.0, -11.5, -8.0), tr=(0.1, 0), tl=(0, 0), lean=0.1, hx=0.15)),
      F(18, **hands(EYE, (1.0, -11.5, -8.0), tr=(0.1, 0), tl=(0.4, 0), lean=0.1, hx=0.15)),
      F(24, **hands((-4.0, -4.5, -7.0), (3.0, -11.0, -7.0), tr=(0, 0), tl=(0, 0), hx=-0.05, hy=0.2)),
      F(14, **hands((-4.0, -4.5, -7.0), (2.0, -5.0, -9.0), tr=(0, 0), tl=(0, 0), lean=0.14, hx=0.4))],
     ("That stone is better than you think, and worse than you hope.", "I set for three houses on the hill. Their secrets stay under the bezels."),
     tool_r="up", tool_l="up", idle="look", free=None, cuffs=True, shirt_style="vest", hat_always=True, glasses=True,
     tune=grown("focus", "content", "smile", "focus"))


def b_bookseller(m, g):
    robe(m, g, 10.5 if g else 4.5)
    W.hat_beret(m)
    box(m, "tool_l", "leather", -3.5, -0.5, -2.5, 7.0, 0.75, 5.0, key="book_cover")
    box(m, "tool_l", "page", -3.25, -1.0, -2.25, 6.5, 0.5, 4.5, key="book_pages")
    belt_side(m, g, "leather", -1, -3.0, 2.5, 4.5, 3.5, "satchel")
    shop(m, "bookseller")
    for i, (x, w, base, hh) in enumerate(((-10.0, 5, 13.0, 2), (-9.5, 4, 15.0, 1.5), (5.0, 5.5, 13.0, 1.5), (5.5, 5, 14.5, 2), (6.0, 4, 16.5, 1.5))):
        ub(m, "books", x, base, -12.0, w, hh, 4, f"stack{i}")


BS = (3.0, -6.0, -6.5)
role("bookseller", "shops", "Bookseller", pals(("ivory", "dbrown", "forest", "wine", "tan"), ("oat", "charcoal", "mauve", "midnight", "ivory"),
                                               ("ashen", "brown", "brown", "forest", "ochre"), ("ivory", "charcoal", "midnight", "charcoal", "ashen")),
     b_bookseller, hands((-3.0, -6.0, -6.0), BS, tl=(0.35, 0)),
     [F(50, **hands((-3.0, -5.0, -6.0), BS, tl=(0.35, 0), hx=0.4)), F(8, **hands((0.5, -7.5, -7.5), BS, tl=(0.35, 0), hx=0.35)),
      F(10, **hands((4.5, -6.5, -7.0), BS, tl=(0.35, 0), hx=0.4)), F(40, **hands((-3.0, -5.0, -6.0), BS, tl=(0.35, 0), hx=0.4)),
      F(30, **hands((-5.5, -9.0, -6.0), BS, tl=(0.35, 0), hx=-0.05, hy=0.3))],
     ("Histories on the left, lies on the right. Some days I move them about.", "Take your time. A book bought in haste is a doorstop."),
     tool_l="up", idle="look", free="r", cuffs=True, glasses=True, hat_always=True, shirt_style="vest", tune=grown("content", "smile", "content", "focus"))


def b_furrier(m, g):
    apron(m, g, drop=5.0, top=3.0)
    W.hat_knit(m)
    fur_collar(m, g, 2.0)
    # a pelt held up by its top edge (aux: both hands move it)
    box(m, "aux", "fur", -5.5, -2.25, -4.25, 11.0, 1.5, 1.5, key="pelt_roll")
    box(m, "aux", "fur", -4.0, -1.0, -4.0, 8.0, 7.0, 1.0, key="pelt")
    box(m, "aux", "fur", -1.0, 6.0, -4.0, 2.0, 4.0, 1.0, key="pelt_tail")
    W.site(m)
    ub(m, "dwood", 9.0, 0, -4.0, 1.0, 24, 1.0, "rack_a")
    ub(m, "dwood", 16.0, 0, -4.0, 1.0, 24, 1.0, "rack_b")
    ub(m, "dwood", 9.0, 24, -4.0, 8.0, 1.0, 1.0, "rack_top")
    ub(m, "fur", 10.25, 12, -4.25, 2.75, 12.5, 1.5, "hung_a")
    ub(m, "fur", 13.25, 15, -4.25, 2.5, 9.5, 1.5, "hung_b")


def pelt(y, dz=0.0, **kw):
    """Both hands on the pelt's top edge at body height y; aux follows (its rest is -5.5)."""
    return hands((-4.5, y, -7.0 + dz), (4.5, y, -7.0 + dz), aux=(y + 7.0, dz, 0), **kw)


role("furrier", "shops", "Furrier", pals(("oat", "dbrown", "leather", "dbrown", "bark"), ("ashen", "charcoal", "bark", "ashen", "brown"),
                                         ("ivory", "brown", "leather", "forest", "dbrown"), ("grey", "charcoal", "bark", "wine", "tan")),
     b_furrier, pelt(-7.0),
     [F(30, **pelt(-7.0, hx=0.2)), F(7, **pelt(-9.5, hx=0.1)), F(5, **pelt(-7.0, hx=0.25, dy=0.3)), F(7, **pelt(-9.0, hx=0.15)), F(5, **pelt(-7.0, hx=0.25)),
      F(40, **pelt(-10.5, hx=-0.05, hy=0.35))],
     ("Winter wolf, summer fox. Stroke it against the grain, you'll feel the difference.", "I buy from trappers who come to the gate. Fewer come, lately."),
     carry=pelt(-7.0), idle="look", free=None, rolled=True, hat_always=True, skirted=True, tune=grown("smile", "content", "grin", "smile"))


def hat_on_stand(m, x, key, mat):
    ub(m, "dwood", x + 1.75, 13.0, -10.5, 1.0, 3.5, 1.0, f"{key}_post")
    ub(m, mat, x, 16.5, -12.0, 4.5, 0.5, 4.5, f"{key}_brim")
    ub(m, mat, x + 0.75, 17.0, -11.25, 3.0, 2.5, 3.0, f"{key}_crown")


def b_hatter(m, g):
    W.hat_felt_brim(m, plume=True)
    apron(m, g, drop=4.0, top=3.0)
    box(m, "tool_l", "cloth_c", -3.0, -0.5, -3.0, 6.0, 0.75, 6.0, key="held_brim")
    box(m, "tool_l", "cloth_c", -2.0, -3.5, -2.0, 4.0, 3.0, 4.0, key="held_crown")
    box(m, "tool_r", "dwood", -1.5, -0.5, -0.75, 3.0, 1.0, 1.5, key="hbrush")
    box(m, "tool_r", "bristle", -1.25, 0.5, -0.5, 2.5, 1.0, 1.0, key="hbrush_hair")
    shop(m, "hatter")
    hat_on_stand(m, -10.5, "h1", "velvet_c")
    hat_on_stand(m, 6.0, "h2", "toy_b")
    ub(m, "leather", -5.5, 13.0, -12.5, 5, 1.5, 4, "felt_cuts")


HT = (3.0, -5.5, -7.5)
role("hatter", "shops", "Hatter", pals(("ivory", "charcoal", "mauve", "wine", "ochre"), ("oat", "dbrown", "forest", "forest", "ivory"),
                                       ("ashen", "charcoal", "midnight", "midnight", "ochre"), ("ivory", "brown", "brown", "charcoal", "mauve")),
     b_hatter, hands((-4.0, -5.0, -6.0), HT, tl=(0.1, 0)),
     [F(9, **hands((1.0, -9.0, -8.0), HT, tl=(0.25, 0), hx=0.3)), F(9, **hands((4.5, -9.0, -7.5), HT, tl=(0.25, 0), hx=0.3)),
      F(9, **hands((1.0, -9.0, -8.0), HT, tl=(0.25, 0), hx=0.3)), F(9, **hands((4.5, -9.0, -7.5), HT, tl=(0.25, 0), hx=0.3)),
      F(36, **hands((-5.0, -5.0, -5.0), (3.0, -8.5, -8.5), tl=(-0.2, 0), hx=-0.1, hy=0.25))],
     ("A bare head in the Capital is a head nobody listens to.", "Nine sizes of block, and there's always a skull that fits none."),
     tool_l="up", tool_r="up", idle="look", free=None, cuffs=True, shirt_style="vest", hat_always=True, skirted=True,
     tune=grown("grin", "smirk", "smile", "content"))


def open_sack(m, x, z, mat, key, hh=6.0):
    ub(m, "sack", x, 0, z, 5.5, hh, 5.5, f"{key}_sack")
    ub(m, mat, x + 0.75, hh, z + 0.75, 4.0, 1.25, 4.0, f"{key}_heap")


def b_spicer(m, g):
    apron(m, g, drop=4.0, top=3.0)
    W.hat_bandana(m)
    cloak(m, g, 8.0)
    box(m, "tool_r", "dwood", -0.5, -0.5, -0.5, 1.0, 2.0, 1.0, key="scoop_grip")
    box(m, "tool_r", "brass", -1.25, 1.5, -2.5, 2.5, 1.5, 3.5, key="scoop")
    box(m, "tool_r", "spice_r", -1.0, 1.0, -2.25, 2.0, 0.5, 3.0, key="scoop_load")
    box(m, "tool_l", "sack", -1.5, -1.0, -1.5, 3.0, 4.0, 3.0, key="pouch")
    shop(m, "spicer", 12.0)
    for i, mat in enumerate(("spice_r", "spice_y", "spice_g", "spice_y")):
        x = (-10.5, -6.0, 2.0, 6.5)[i]
        ub(m, "wood", x, 12.0, -12.5, 4.0, 1.5, 4.0, f"bowl{i}")
        ub(m, mat, x + 0.5, 13.5, -12.0, 3.0, 1.25, 3.0, f"heap{i}")
    open_sack(m, 12.0, -10.0, "spice_r", "s1", 8.0)
    open_sack(m, -17.5, -10.0, "spice_y", "s2", 7.0)


SP = (3.5, -6.0, -7.0)
role("spicer", "shops", "Spice merchant", pals(("ivory", "brown", "ochre", "wine", "ochre"), ("oat", "charcoal", "mauve", "ochre", "wine"),
                                               ("tan", "dbrown", "forest", "mauve", "ivory"), ("ivory", "wine", "bark", "forest", "ochre")),
     b_spicer, hands((-4.0, -5.0, -7.0), SP, tr=(0, 0), tl=(0, 0)),
     [F(12, **hands((-5.0, -4.5, -9.0), SP, tr=(0.5, 0), tl=(0, 0), lean=0.16, hx=0.4)),
      F(14, **hands((-0.5, -8.0, -8.0), SP, tr=(0.0, 0), tl=(0, 0), lean=0.08, hx=0.3)),
      F(10, **hands((1.0, -10.0, -7.5), SP, tr=(0.9, 0), tl=(0, 0), lean=0.08, hx=0.3)),
      F(30, **hands((-4.5, -5.0, -7.0), (3.5, -12.0, -5.5), tr=(0, 0), tl=(0, 0), hx=0.0, hy=0.15)),
      F(24, **hands((-4.5, -5.0, -7.0), (4.0, -6.0, -7.0), tr=(0, 0), tl=(0, 0), hy=-0.4))],
     ("Smell first, haggle after. This pepper has crossed a desert and a tax man.", "Saffron costs what it costs. The turmeric forgives a thin purse."),
     tool_r="up", tool_l="up", idle="look", free=None, rolled=True, hat_always=True, skirted=True, tune=grown("smile", "grin", "content", "smirk"))


def b_curio(m, g):
    robe(m, g, 11.0 if g else 6.0)
    W.hat_hood(m, BODY[g]["bh"]) if g else W.hat_beret(m)
    belt_side(m, g, "bone", 1, -1.0, 1.0, 5.0, 1.0, "charm")
    # a clouded glass orb held up to the light, a magnifier in the other hand
    box(m, "tool_r", "brass", -1.25, -0.5, -1.25, 2.5, 1.0, 2.5, key="orb_foot")
    box(m, "tool_r", "orb", -1.5, -3.5, -1.5, 3.0, 3.0, 3.0, key="orb")
    box(m, "tool_l", "dwood", -0.5, -0.5, -0.5, 1.0, 2.5, 1.0, key="mag_grip")
    box(m, "tool_l", "brass", -1.75, -3.5, -0.5, 3.5, 3.0, 0.75, key="mag_rim")
    box(m, "tool_l", "glass", -1.25, -3.0, -0.75, 2.5, 2.0, 0.5, key="mag_glass")
    shop(m, "curio")
    ub(m, "bone", -10.0, 13.0, -11.5, 4, 3, 4, "skull")
    ub(m, "ink", -9.25, 14.0, -7.75, 1.0, 1.0, 0.5, "socket_a")
    ub(m, "ink", -7.75, 14.0, -7.75, 1.0, 1.0, 0.5, "socket_b")
    ub(m, "dwood", 5.0, 13.0, -11.0, 3, 0.75, 3, "glass_foot")
    ub(m, "spice_y", 5.75, 13.75, -10.25, 1.5, 3.5, 1.5, "sand")
    ub(m, "dwood", 5.0, 17.25, -11.0, 3, 0.75, 3, "glass_top")
    ub(m, "stone", 9.0, 13.0, -10.5, 2, 5, 2, "idol")
    ub(m, "stone", 8.5, 18.0, -11.0, 3, 2.5, 3, "idol_head")
    ub(m, "bone", -4.5, 13.0, -12.5, 7, 1.0, 1.5, "tusk")


role("curio", "shops", "Curio dealer", pals(("oat", "charcoal", "mauve", "mauve", "ochre"), ("ashen", "dbrown", "forest", "wine", "tan"),
                                            ("ivory", "charcoal", "wine", "midnight", "ochre"), ("grey", "brown", "midnight", "charcoal", "ashen")),
     b_curio, hands((-4.0, -6.0, -6.0), (4.0, -6.0, -6.0), tr=(0, 0), tl=(0, 0)),
     [F(30, **hands((-5.0, -8.5, -7.5), (1.0, -7.0, -8.0), tr=(0, 0), tl=(0, 0), hx=-0.05)),
      F(24, **hands((-5.0, -9.0, -7.5), (-1.5, -8.5, -8.5), tr=(0, 0.2), tl=(0, 0), hx=-0.1, hy=0.15)),
      F(20, **hands((-5.0, -8.0, -7.5), (-1.5, -7.5, -8.5), tr=(0, -0.2), tl=(0, 0), hx=0.0, hy=0.15)),
      F(30, **hands((-3.0, -9.0, -8.0), (4.0, -6.0, -6.0), tr=(0, 0), tl=(0, 0), hx=0.2, hy=-0.25, lean=0.14))],
     ("Everything here has a story. Two of them are true.", "That one came up from under the cathedral. I'd not hold it long."),
     tool_r="up", tool_l="up", idle="look", free=None, hat_always=True, skirted=True, cuffs=True,
     tune=grown("smirk", "content", "grin", "smirk", age=(2, 1, 0, 2)))


def b_weaponseller(m, g):
    apron(m, g, drop=5.0, top=2.5)
    belt_side(m, g, "leather", 1, -2.0, 1.5, 7.0, 1.5, "dagger_sheath")
    belt_side(m, g, "iron", 1, -3.5, 1.5, 1.5, 1.0, "dagger_hilt")
    # a sword held upright by the grip, an oiled cloth in the other fist
    box(m, "tool_r", "brass", -0.75, 1.5, -0.75, 1.5, 1.25, 1.5, key="pommel")
    box(m, "tool_r", "leather", -0.5, -1.5, -0.5, 1.0, 3.0, 1.0, key="grip")
    box(m, "tool_r", "iron", -2.5, -2.5, -0.5, 5.0, 1.0, 1.0, key="guard")
    box(m, "tool_r", "blade", -1.0, -14.0, -0.25, 2.0, 11.5, 0.5, key="blade")
    box(m, "tool_l", "cloth_b", -1.75, -1.0, -1.25, 3.5, 2.5, 2.5, key="oilcloth")
    shop(m, "weaponseller")
    ub(m, "leather", -9.5, 13.0, -12.0, 7, 0.75, 4, "hide")
    ub(m, "steel", -9.0, 13.75, -11.0, 5, 0.5, 1.0, "knife")
    ub(m, "iron", 5.0, 13.0, -11.0, 4, 2.0, 3, "stone_box")
    # the rack behind
    ub(m, "dwood", -10.0, 0, 6.0, 1.5, 28, 1.5, "rack_l")
    ub(m, "dwood", 8.5, 0, 6.0, 1.5, 28, 1.5, "rack_r")
    ub(m, "plank", -10.0, 8, 6.0, 20, 1.5, 1.5, "rail_low")
    ub(m, "plank", -10.0, 22, 6.0, 20, 1.5, 1.5, "rail_high")
    for i, x in enumerate((-7.0, -2.0, 3.0)):
        ub(m, "dwood", x, 2, 5.25, 1.0, 22, 1.0, f"haft{i}")
        ub(m, "steel", x - (1.5 if i != 1 else 0.5), 21 if i != 1 else 24, 5.0, 4.0 if i != 1 else 2.0, 4.0, 0.75, f"head{i}")


SW = (-6.0, -4.0, -6.0)


def wipe(d, **kw):
    """The cloth d px up the blade held at SW."""
    return hands(SW, (SW[0] + 1.0, SW[1] - d, SW[2] - 0.3), tr=(0.05, 0), **kw)


role("weaponseller", "shops", "Weapon shop keeper", pals(("ashen", "charcoal", "leather", "charcoal", "wine"), ("oat", "dbrown", "bark", "dbrown", "midnight"),
                                                         ("grey", "charcoal", "leather", "bark", "forest"), ("tan", "brown", "leather", "wine", "ashen")),
     b_weaponseller, hands(SW, (4.0, -4.0, -6.0), tr=(0.05, 0)),
     [F(14, **wipe(4.0, hx=0.2)), F(16, **wipe(9.0, hx=-0.05)), F(14, **wipe(4.0, hx=0.2)), F(16, **wipe(9.0, hx=-0.05)),
      F(40, **hands((-5.0, -6.0, -7.0), (4.0, -4.5, -7.0), tr=(0.35, 0), hx=-0.1, hy=0.3))],
     ("Sheathed in the shop, sheathed in the street. The watch is particular.", "Balance it on your finger. If it falls, don't buy it."),
     tool_r="up", idle="look", free=None, rolled=True, shirt_style="jerkin", skirted=False, tune=grown("focus", "smirk", "content", "focus", stubble=True))


def b_toymaker(m, g):
    apron(m, g, drop=5.0, top=2.5)
    W.hat_knit(m)
    toy_horse(m, "tool_l")
    box(m, "tool_r", "dwood", -0.5, -1.0, -0.5, 1.0, 2.5, 1.0, key="knife_grip")
    box(m, "tool_r", "steel", -0.25, 1.5, -0.5, 0.5, 2.0, 1.0, key="knife_blade")
    shop(m, "toymaker", 12.0)
    ub(m, "toy_r", -10.0, 12.0, -11.0, 2.5, 2.5, 2.5, "block_a")
    ub(m, "toy_b", -7.25, 12.0, -10.5, 2.5, 2.5, 2.5, "block_b")
    ub(m, "wood", -8.75, 14.5, -10.75, 2.5, 2.5, 2.5, "block_c")
    ub(m, "toy_b", 5.0, 12.0, -11.0, 2.5, 3.5, 2.0, "doll_body")
    ub(m, "bone", 5.25, 15.5, -11.0, 2.0, 2.0, 2.0, "doll_head")
    ub(m, "toy_r", 8.5, 12.0, -10.0, 3.0, 2.0, 3.0, "top")
    ub(m, "dwood", 9.5, 14.0, -9.0, 1.0, 1.5, 1.0, "top_pin")


TM = (3.0, -7.5, -6.5)
role("toymaker", "shops", "Toymaker", pals(("ivory", "brown", "leather", "wine", "tan"), ("oat", "charcoal", "forest", "midnight", "ochre"),
                                           ("tan", "dbrown", "bark", "forest", "rust"), ("ashen", "brown", "leather", "mauve", "ochre")),
     b_toymaker, hands((-2.0, -6.0, -7.0), TM, tr=(0, 0), tl=(0, 0)),
     [F(8, **hands((0.0, -9.0, -7.5), TM, tr=(0.3, 0), tl=(0, 0), hx=0.35)), F(8, **hands((-2.0, -6.5, -8.0), TM, tr=(0.7, 0), tl=(0, 0), hx=0.35)),
      F(8, **hands((0.0, -9.0, -7.5), TM, tr=(0.3, 0), tl=(0, 0), hx=0.35)), F(8, **hands((-2.0, -6.5, -8.0), TM, tr=(0.7, 0), tl=(0, 0), hx=0.35)),
      F(40, **hands((-4.0, -5.0, -6.0), (2.0, -12.0, -7.0), tr=(0, 0), tl=(0, 0), hx=-0.05))],
     ("A wheel that turns true is worth more than a painted one that doesn't.", "The hill children want soldiers. The slum children want boats. I make both."),
     tool_r="up", tool_l="up", idle="look", free=None, rolled=True, glasses=True, hat_always=True, skirted=True,
     tune=grown("smile", "grin", "content", "smile", age=(2, 1, 2, 0)))


def rod(y, **kw):
    """Both hands on the dipping rod at body height y; aux follows."""
    return hands((-4.5, y, -7.0), (4.5, y, -7.0), aux=(y + 7.0, 0, 0), **kw)


def b_chandler(m, g):
    apron(m, g, drop=6.0, top=2.5)
    W.hat_kerchief(m) if g else W.hat_cap(m, "hat", rise=1.0)
    box(m, "aux", "dwood", -5.75, -2.0, -4.0, 11.5, 1.0, 1.0, key="rod")
    for i, x in enumerate((-3.0, -0.5, 2.0)):
        box(m, "aux", "rope", x + 0.25, -1.0, -3.75, 0.5, 1.5, 0.5, key=f"wick{i}")
        box(m, "aux", "wax", x, 0.5, -4.0, 1.0, 3.5, 1.0, key=f"dip{i}")
    W.site(m)
    ub(m, "barrel", -4.5, 0, -10.0, 9, 7, 6, "vat")
    ub(m, "wax", -3.75, 7.0, -9.25, 7.5, 0.5, 4.5, "melt")
    ub(m, "dwood", 8.0, 0, -9.0, 1.0, 20, 1.0, "peg_post")
    ub(m, "dwood", 8.0, 20, -9.0, 8.0, 1.0, 1.0, "peg_arm")
    ub(m, "dwood", 15.0, 0, -9.0, 1.0, 20, 1.0, "peg_post_b")
    for i, x in enumerate((9.5, 11.5, 13.5)):
        ub(m, "wax", x, 13.0, -9.0, 1.0, 7.0, 1.0, f"hung{i}")


role("chandler", "shops", "Chandler", pals(("ivory", "brown", "oat", "bark", "tan"), ("oat", "charcoal", "ashen", "mauve", "ivory"),
                                           ("tan", "dbrown", "leather", "forest", "ochre"), ("ashen", "charcoal", "bark", "wine", "oat")),
     b_chandler, rod(-7.0),
     [F(16, **rod(-8.0, hx=0.35)), F(12, **rod(-3.0, hx=0.45, lean=0.12)), F(16, **rod(-3.0, hx=0.45, lean=0.12)), F(14, **rod(-8.0, hx=0.35)),
      F(30, **rod(-9.0, hx=0.1, hy=0.25))],
     ("Dip, drip, wait. Thirty times for a good taper.", "Tallow for the lower town, beeswax for the hill. The smell tells you which you're in."),
     carry=rod(-7.0), idle="look", free=None, rolled=True, hat_always=True, skirted=True, tune=grown("content", "smile", "focus", "content"))


def b_cheesewine(m, g):
    apron(m, g, drop=6.0, top=2.5)
    W.hat_cap(m, "hat", rise=1.5)
    box(m, "tool_r", "jugclay", -1.75, -1.5, -1.75, 3.5, 4.5, 3.5, key="jug")
    box(m, "tool_r", "jugclay", -1.0, -3.0, -1.0, 2.0, 1.5, 2.0, key="jug_neck")
    box(m, "tool_l", "brass", -1.25, -2.5, -1.25, 2.5, 3.0, 2.5, key="cup")
    shop(m, "cheesewine")
    ub(m, "rind", -10.5, 13.0, -12.5, 6, 3, 6, "wheel_a")
    ub(m, "cheese", -9.5, 16.0, -11.5, 4, 2.5, 4, "wheel_b")
    ub(m, "cheese", 3.5, 13.0, -11.0, 4, 2.5, 3, "cut_cheese")
    for i, x in enumerate((8.0, 10.0)):
        ub(m, "bottle", x, 13.0, -12.0, 1.75, 4.0, 1.75, f"bot{i}")
        ub(m, "bottle", x + 0.5, 17.0, -11.5, 0.75, 1.75, 0.75, f"neck{i}")
    ub(m, "barrel", 12.0, 0, -11.0, 7, 10, 7, "cask")


CW = (3.0, -6.0, -7.0)
role("cheesewine", "shops", "Cheese and wine merchant", pals(("ivory", "dbrown", "wine", "wine", "ochre"), ("oat", "charcoal", "forest", "bark", "tan"),
                                                             ("ashen", "brown", "leather", "charcoal", "rust"), ("ivory", "charcoal", "mauve", "forest", "ivory")),
     b_cheesewine, hands((-4.5, -6.0, -6.0), CW, tr=(0, 0), tl=(0, 0)),
     [F(18, **hands((-1.5, -10.0, -7.0), CW, tr=(0, 0.2), tl=(0, 0), hx=0.3)), F(30, **hands((-0.5, -10.5, -7.0), CW, tr=(0, 1.1), tl=(0, 0), hx=0.35)),
      F(16, **hands((-4.5, -6.0, -6.0), CW, tr=(0, 0), tl=(0, 0), hx=0.2)),
      F(34, **hands((-4.5, -5.0, -6.0), (4.5, -10.5, -7.5), tr=(0, 0), tl=(0, 0), hx=-0.05, hy=-0.1)),
      F(20, **hands((-4.5, -5.0, -6.0), (2.0, -12.5, -5.0), tr=(0, 0), tl=(-0.6, 0), hx=-0.25))],
     ("Taste before you buy. Not twice.", "The red is five winters old. The cheese is older, and proud of it."),
     tool_r="up", tool_l="up", idle="look", free=None, rolled=True, shirt_style="vest", hat_always=True, skirted=True,
     tune=grown("grin", "smile", "content", "grin"))


def b_porter(m, g):
    B = BODY[g]
    bh, bw = B["bh"], B["bw"]
    W.hat_cap(m, "hat", rise=1.0, brim=True)
    z = front(g)
    for i, x in enumerate((-3.25, 2.25)):
        box(m, "body", "leather", x, -bh - 0.25, z, 1.0, bh - 2.5, 0.75, key=f"strap{i}")
        box(m, "body", "leather", x, -bh - 0.5, z, 1.0, 0.75, 3.5 - z, key=f"strap_over{i}")
    # the carrying frame and its load, resting on the back and hips
    for i, x in enumerate((-4.5, 3.5)):
        box(m, "body", "dwood", x, -bh - 7.0, 2.0, 1.0, bh + 6.0, 1.0, key=f"frame{i}")
    box(m, "body", "plank", -4.5, -2.0, 2.0, 9.0, 1.0, 6.0, key="frame_shelf")
    box(m, "body", "crate", -4.0, -9.0, 3.0, 8.0, 7.0, 6.0, key="load_crate")
    box(m, "body", "sack", -3.5, -13.5, 3.0, 7.0, 4.5, 5.0, key="load_sack")
    box(m, "body", "barrel", -2.5, -17.5, 3.0, 5.0, 4.0, 4.0, key="load_keg")
    box(m, "body", "rope", -4.25, -11.0, 2.9, 8.5, 0.75, 6.25, key="load_rope")


def straps(**kw):
    return hands((-3.0, -8.0, -3.75), (3.0, -8.0, -3.75), pr=(-1.0, 0.8, 0.2), pl=(1.0, 0.8, 0.2), **kw)


role("porter", "shops", "Market porter", pals(("oat", "bark", None, "dbrown", "leather"), ("grey", "dbrown", None, "forest", "rust"),
                                              ("tan", "charcoal", None, "bark", "ashen"), ("ashen", "brown", None, "wine", "tan")), b_porter,
     straps(lean=0.14),
     [F(40, **straps(lean=0.16, hx=0.05)), F(12, **straps(lean=0.24, dy=1.0, legs=(0.1, -0.1))), F(12, **straps(lean=0.12, hx=-0.05)),
      F(30, **straps(lean=0.18, hy=0.5)),
      F(24, **hands((-3.0, -8.0, -3.75), (-0.5, -17.5, -6.0), pr=(-1.0, 0.8, 0.2), lean=0.16, hx=0.1)), F(30, **straps(lean=0.18, hy=-0.45))],
     ("Mind your backs! Mine's busy.", "Hall to the hill, three coppers a load. Stairs are extra."),
     carry=straps(lean=0.18), idle="look", free=None, rolled=True, patches=True, skirted=False, hat_always=True,
     tune=grown("grin", "focus", "smile", "content", stubble=True))


# ==================================================================================== FORECOURT


def b_petitioner(m, g):
    robe(m, g, 11.0 if g else 4.0)
    cloak(m, g, 12.0)
    if g:
        W.hat_kerchief(m)
    # the sealed petition, and (hat off before authority) the cap held to the chest
    box(m, "tool_l", "scroll", -0.9, -4.0, -0.9, 1.75, 7.0, 1.75, key="petition")
    box(m, "tool_l", "meat", -1.0, -1.25, -1.25, 2.0, 1.25, 0.5, key="seal")
    box(m, "tool_r", "cloth_c", -2.5, -1.0, -1.25, 5.0, 2.5, 2.5, key="held_cap")
    box(m, "tool_r", "cloth_c", -2.75, 1.5, -1.5, 5.5, 0.75, 3.0, key="held_cap_brim")


PT = hands((-1.5, -7.0, -5.0), (4.0, -7.0, -5.5), tl=(0.2, 0))
role("petitioner", "forecourt", "Petitioner", pals(("oat", "dbrown", "bark", "brown", "tan"), ("ashen", "charcoal", "forest", "ashen", "oat"),
                                                   ("ivory", "brown", "mauve", "charcoal", "ashen"), ("tan", "charcoal", "midnight", "dbrown", "oat")),
     b_petitioner, PT,
     [F(50, **dict(PT, hx=-0.15)), F(30, **dict(PT, hx=-0.2, hy=0.3, dy=0.0)), F(24, **dict(PT, lean=0.2, hx=0.2)),
      F(30, **hands((-1.5, -7.0, -5.0), (3.0, -10.0, -7.5), tl=(0.35, 0), hx=0.25)), F(30, **dict(PT, hx=-0.15, hy=-0.35, legs=(0.08, -0.08)))],
     ("Thirteen days I've stood here. The seal is good, they say. Come tomorrow, they say.",
      "My well's gone foul and the reeve is deaf. Somebody inside has to hear it."),
     carry=PT, tool_r="up", tool_l="up", idle="look", free=None, patches=True, skirted=True,
     tune=grown("content", "smile", "focus", "content", age=(1, 0, 2, 1), stubble=True))


def backpack(m, g, mat="sack"):
    bh = BODY[g]["bh"]
    box(m, "body", mat, -4.0, -bh + 1.0, 2.0, 8.0, 8.5, 4.0, key="pack")
    box(m, "body", "cloth_a", -4.5, -bh - 1.25, 2.0, 9.0, 2.5, 3.5, key="bedroll")
    for i, x in enumerate((-3.25, 2.25)):
        box(m, "body", "leather", x, -bh - 0.25, front(g), 1.0, 6.0, 0.75, key=f"strap{i}")


def b_refugee(m, g):
    robe(m, g, 11.0 if g else 4.0)
    backpack(m, g)
    if g:
        W.hat_kerchief(m)
    else:
        W.hat_cap(m, "hat", rise=1.5)
    # a cook pot hung from the pack, a cloth bundle in the arms
    box(m, "body", "iron", 4.0, -4.0, 2.5, 3.0, 3.0, 3.0, key="pot")
    box(m, "aux", "cloth_b", -3.5, -1.0, -3.0, 7.0, 4.0, 3.5, key="bundle")
    box(m, "aux", "rope", -0.5, -1.25, -3.25, 1.0, 4.5, 4.0, key="bundle_tie")


def bundle(**kw):
    """Both arms round the bundle."""
    return hands((-4.0, -5.5, -5.5), (4.0, -5.5, -5.5), **kw)


role("refugee", "forecourt", "Refugee", pals(("oat", "bark", "bark", "brown", "rust"), ("grey", "dbrown", "ashen", "ashen", "forest"),
                                             ("tan", "charcoal", "forest", "dbrown", "ochre"), ("ashen", "brown", "mauve", "bark", "oat")),
     b_refugee, bundle(lean=0.06),
     [F(40, **bundle(lean=0.06, hy=0.35)), F(30, **bundle(lean=0.06, hy=-0.35)), F(16, **bundle(lean=0.02, dy=0.5, hx=-0.05)),
      F(30, **bundle(lean=0.12, hx=0.35)),
      F(30, **hands((-4.5, -15.0, -6.0), (4.0, -5.5, -5.5), pr=(-1.0, 0.5, 0.0), hx=-0.1, hy=0.15))],
     ("We came down the north road with what we could lift. It will do until the gate opens.",
      "The children ate today. Ask me about tomorrow tomorrow."),
     carry=bundle(lean=0.12), idle="look", free=None, patches=True, hat_always=True, skirted=True,
     tune=grown("content", "smile", "focus", "smile", stubble=True))


def b_refugeechild(m, g):
    robe(m, g, 9.0 if g else 3.0)
    cloak(m, g, 12.0)
    box(m, "body", "rope", -BODY[g]["bw"] / 2 - 0.25, -3.0, -3.25, BODY[g]["bw"] + 0.5, 1.0, 6.75, key="rope_belt")
    # a rag doll held by its middle
    box(m, "tool_r", "sack", -1.25, -1.5, -1.0, 2.5, 3.5, 2.0, key="doll")
    box(m, "tool_r", "bone", -1.25, -3.75, -1.0, 2.5, 2.25, 2.0, key="doll_head")
    box(m, "tool_r", "ribbon", -1.4, -4.25, -1.1, 2.75, 0.75, 2.25, key="doll_hair")


RC = hands((-1.0, -7.0, -5.0), (1.5, -6.0, -5.0))
role("refugeechild", "forecourt", "Refugee child", pals(("oat", "bark", "olive", "brown", "rust"), ("grey", "dbrown", "ashen", "ashen", "ochre"),
                                                        ("tan", "charcoal", "mauve", "dbrown", "forest"), ("ashen", "brown", "forest", "bark", "tan")),
     b_refugeechild, RC,
     [F(24, **dict(RC, yaw=0.12)), F(24, **dict(RC, yaw=-0.12)), F(20, **hands((-3.0, -9.0, -6.5), (3.5, -4.0, -3.0), hx=0.25)),
      F(24, **dict(RC, hy=0.6, hx=-0.2)), F(10, **dict(RC, dy=0.8)), F(10, **dict(RC, dy=0.0, hx=-0.15)), F(24, **dict(RC, hy=-0.5, hx=-0.1))],
     ("Her name is Pip. She walked the whole way. Well, I carried her.", "Is it true there's a fountain in there with real fish?"),
     carry=RC, tool_r="up", idle="look", free=None, patches=True, rags=True, skirted=True, tune=child("smile", "content", "grin", "smile"))


def b_pedlar(m, g):
    robe(m, g, 10.0 if g else 3.0)
    W.hat_felt_brim(m)
    backpack(m, g, "leather")
    bh = BODY[g]["bh"]
    for i, (x, y, mat, hh) in enumerate(((-6.0, -6.0, "iron", 3.0), (4.0, -5.0, "brass", 3.0), (-5.5, -2.5, "wood", 2.5), (4.25, -1.75, "clay", 3.0))):
        box(m, "body", mat, x, y, 3.0, 2.0, hh, 2.0, key=f"ware{i}")
    box(m, "body", "dwood", -6.0, -bh + 4.0, 3.5, 12.0, 0.75, 0.75, key="ware_bar")
    for i, mat in enumerate(("ribbon", "toy_b", "spice_y")):
        box(m, "tool_r", mat, -1.5 + i, 0.0, -0.4, 0.75, 6.0 - i, 0.75, key=f"ribbon{i}")
    box(m, "tool_r", "dwood", -2.0, -0.5, -0.5, 4.0, 0.75, 1.0, key="ribbon_stick")
    box(m, "tool_l", "dwood", -0.5, -6.0, -0.5, 1.0, 20.0, 1.0, key="staff")


PD = (6.0, -4.0, -4.0)
role("pedlar", "forecourt", "Travelling pedlar", pals(("oat", "brown", "ochre", "forest", "rust"), ("ashen", "dbrown", "wine", "brown", "ochre"),
                                                      ("tan", "charcoal", "forest", "wine", "ivory"), ("ivory", "bark", "midnight", "dbrown", "tan")),
     b_pedlar, hands((-5.0, -5.0, -4.0), PD, tr=(0, 0), tl=(0, 0)),
     [F(14, **hands((-4.0, -11.0, -7.0), PD, tr=(0, 0), tl=(0, 0), hy=0.2)), F(8, **hands((-5.5, -11.5, -7.0), PD, tr=(0, 0.3), tl=(0, 0), hy=0.2)),
      F(8, **hands((-2.5, -11.5, -7.0), PD, tr=(0, -0.3), tl=(0, 0), hy=-0.1)), F(8, **hands((-5.0, -11.0, -7.0), PD, tr=(0, 0.2), tl=(0, 0), hy=0.1)),
      F(34, **hands((-5.0, -5.0, -4.0), PD, tr=(0, 0), tl=(0, 0), hy=-0.5, lean=0.08)), F(30, **hands((-5.0, -5.0, -4.0), PD, tr=(0, 0), tl=(0, 0), hy=0.5, lean=0.08))],
     ("Needles, ribbons, a pan with only one dent! No gate toll on looking.", "I've sold to both sides of that wall. This side pays slower."),
     tool_r="up", tool_l="up", idle="look", free=None, patches=True, hat_always=True, skirted=True,
     tune=grown("grin", "smile", "smirk", "grin", stubble=True))


def b_mercenary(m, g):
    B = BODY[g]
    z = front(g)
    box(m, "body", "iron", -B["bw"] / 2 + 0.5, -B["bh"] + 1.0, z, B["bw"] - 1.0, 5.0, 0.75, key="plate")
    box(m, "right_arm", "iron", -2.75, -2.75, -2.75, 5.5, 3.0, 5.5, key="pauldron")
    box(m, "body", "leather", -B["bw"] / 2 - 0.25, -3.5, -2.5, B["bw"] + 0.5, 1.5, 5.0, key="broad_belt")
    # a shield slung on the back
    box(m, "body", "plank", -4.0, -B["bh"] + 1.0, 2.0, 8.0, 8.0, 1.0, key="shield")
    box(m, "body", "iron", -1.25, -B["bh"] + 3.75, 3.0, 2.5, 2.5, 0.75, key="boss")
    # the sword planted point down, held under the hilt; a whetstone in the right
    box(m, "tool_l", "brass", -0.75, -3.5, -0.75, 1.5, 1.25, 1.5, key="pommel")
    box(m, "tool_l", "leather", -0.5, -2.25, -0.5, 1.0, 3.75, 1.0, key="grip")
    box(m, "tool_l", "iron", -2.5, 1.5, -0.5, 5.0, 1.0, 1.0, key="guard")
    box(m, "tool_l", "blade", -1.0, 2.5, -0.25, 2.0, 10.5, 0.5, key="blade")
    box(m, "tool_r", "stone", -1.25, -0.75, -1.25, 2.5, 1.5, 2.5, key="whet")
    W.site(m)
    bench(m)


HILT = (1.0, -8.5, -8.0)


def hone(y, **kw):
    return sit((0.0, y, -8.5), HILT, tr=(0, 0), tl=(0, 0), **kw)


role("mercenary", "forecourt", "Waiting mercenary", pals(("ashen", "charcoal", None, "grey", "wine"), ("grey", "dbrown", None, "grey", "forest"),
                                                         ("bark", "charcoal", None, "grey", "midnight"), ("tan", "brown", None, "grey", "rust")),
     b_mercenary, hone(-5.0, lean=0.12, hx=0.2),
     [F(10, **hone(-5.5, lean=0.14, hx=0.35)), F(10, **hone(0.0, lean=0.2, hx=0.45)), F(10, **hone(-5.5, lean=0.14, hx=0.35)),
      F(10, **hone(0.0, lean=0.2, hx=0.45)), F(40, **sit((-4.0, -3.0, -6.0), HILT, tr=(0, 0), tl=(0, 0), hy=0.45, hx=-0.1))],
     ("Caravan, feud or wolves. Name it, then name the pay.", "They won't let a drawn sword through the gate. So I sit with mine out here."),
     brk=breaks((60, sit((-4.0, -3.0, -6.0), HILT, tr=(0, 0), tl=(0, 0), hx=-0.1)), (30, sit((-4.0, -3.0, -6.0), HILT, tr=(0, 0), tl=(0, 0), hy=0.5)),
                (30, sit((-4.0, -3.0, -6.0), HILT, tr=(0, 0), tl=(0, 0), hy=-0.4, lean=-0.08))),
     seat=1, tool_r="up", tool_l="up", gloves=True, quilt=True, skirted=False,
     tune=lambda s: (setattr(s, "expr", ["smirk", "focus", "content", "smirk"][s.idx]), setattr(s, "scar", s.idx in (1, 3)),
                     setattr(s, "stubble", s.gender == 0 and s.beard == "none")))


def b_tentdweller(m, g):
    cloak(m, g, 9.0)
    W.hat_knit(m)
    box(m, "tool_r", "wood", -0.5, -1.0, -0.5, 1.0, 6.5, 1.0, key="spoon")
    box(m, "tool_r", "dwood", -1.0, 5.5, -1.0, 2.0, 1.5, 2.0, key="spoon_bowl")
    W.site(m)
    for i, (x, z) in enumerate(((-4.0, -11.5), (2.5, -11.5), (-4.0, -7.0), (2.5, -7.0))):
        ub(m, "stone", x, 0, z, 1.5, 1.5, 1.5, f"hearth{i}")
    ub(m, "bark", -3.5, 0, -10.0, 7, 1.0, 1.5, "log_a")
    ub(m, "flame", -1.5, 0.5, -10.0, 3, 1.5, 2.5, "fire")
    ub(m, "iron", -2.75, 2.0, -11.0, 5.5, 3.5, 4.5, "pot")
    ub(m, "bowl", -2.25, 5.5, -10.5, 4.5, 0.25, 3.5, "stew")
    # the tent behind: two sloping cloths over a ridge pole, flaps tied back from a dark mouth
    high, half, tx = 19.0, 11.5, 12.0
    tilt = math.atan2(half, high)
    for nm, sg in (("tent_l", 1.0), ("tent_r", -1.0)):
        m.part(nm, "site", (tx, -high, 14.0), (0, 0, sg * tilt))
        box(m, nm, "canvas", -0.25, 0.0, -6.5, 0.5, 22.0, 13.0, key=nm)
    for k in range(6):  # the end wall and the shade inside, both held within the slopes
        w = half * (1 - (3.0 * k + 1.5) / high)
        ub(m, "canvas", tx - w, 3.0 * k, 19.5, 2 * w, 3.0, 0.5, f"gable{k}")
        ub(m, "hollow", tx - w, 3.0 * k, 13.0, 2 * w, 3.0, 0.5, f"shade{k}")
    for nm, sg in (("flap_l", 1.0), ("flap_r", -1.0)):
        m.part(nm, "site", (tx, -high + 0.5, 7.5), (0, 0, sg * (tilt - 0.1)))
        box(m, nm, "canvas", -1.25, 1.0, -0.25, 2.5, 19.0, 0.5, key=nm)
    ub(m, "dwood", tx - 0.5, high - 0.5, 5.5, 1.0, 1.0, 17.0, "ridge")
    for i, zz in enumerate((6.0, 20.5)):
        ub(m, "dwood", tx - 0.5, 0, zz, 1.0, high - 0.5, 1.0, f"pole{i}")
    for i, x in enumerate((tx - 13.0, tx + 12.0)):
        for k, zz in enumerate((8.5, 18.0)):
            ub(m, "dwood", x, 0, zz, 1.0, 2.0, 1.0, f"peg{i}{k}")


def stir(x, z, **kw):
    return floor_sit((x, -7.0, z), (4.0, -2.5, -5.0), tr=(0, 0), **kw)


role("tentdweller", "forecourt", "Tent dweller", pals(("oat", "bark", "olive", "wine", "brown"), ("ashen", "dbrown", "brown", "forest", "tan"),
                                                      ("tan", "charcoal", "ashen", "ochre", "dbrown"), ("grey", "brown", "bark", "midnight", "rust")),
     b_tentdweller, stir(-1.0, -8.0, lean=0.14, hx=0.3),
     [F(10, **stir(-2.0, -8.5, lean=0.18, hx=0.35)), F(10, **stir(-0.5, -9.5, lean=0.2, hx=0.35)), F(10, **stir(1.0, -8.5, lean=0.18, hx=0.35)),
      F(10, **stir(-0.5, -7.5, lean=0.16, hx=0.35)), F(10, **stir(-2.0, -8.5, lean=0.18, hx=0.35)),
      F(40, **floor_sit((-4.0, -4.0, -6.0), (4.0, -2.5, -5.0), tr=(0, 0), lean=0.0, hy=0.45, hx=-0.15))],
     ("Sit if you like. The soup is mostly water, but it's warm water.", "Been here since the thaw. You learn which guard throws bread."),
     brk=breaks((60, floor_sit((-3.5, -2.5, -5.0), (4.0, -2.5, -5.0), tr=(0, 0), lean=-0.08, hx=0.0)),
                (40, floor_sit((-3.5, -2.5, -5.0), (4.0, -2.5, -5.0), tr=(0, 0), hy=0.5, hx=-0.15))),
     seat=2, tool_r="up", patches=True, rags=True, hat_always=True, skirted=True,
     tune=grown("content", "smile", "grin", "content", age=(2, 1, 0, 2), stubble=True))


# ==================================================================================== CATACOMBS AND SEWERS


def rat(m, part, x, y, key):
    """A caught rat hanging by its tail from (x, y)."""
    box(m, part, "ratpink", x, y, -0.25, 0.5, 2.0, 0.5, key=f"{key}_tail")
    box(m, part, "rat", x - 0.75, y + 2.0, -0.75, 2.0, 3.0, 1.5, key=f"{key}_body")
    box(m, part, "rat", x - 0.5, y + 5.0, -0.5, 1.5, 1.25, 1.0, key=f"{key}_head")


def b_ratcatcher(m, g):
    W.hat_felt_brim(m)
    cloak(m, g, 12.0)
    box(m, "tool_r", "dwood", -0.5, -14.0, -0.5, 1.0, 31.0, 1.0, key="pole")
    box(m, "tool_r", "dwood", -4.0, -14.5, -0.5, 8.0, 1.0, 1.0, key="crossbar")
    for i, x in enumerate((-3.75, -1.75, 3.0)):
        rat(m, "tool_r", x, -13.5, f"rat{i}")
    belt_side(m, g, "sack", 1, -2.0, 2.5, 4.5, 3.5, "bait")
    lantern(m)
    W.site(m)
    ub(m, "plank", 8.0, 0, -9.0, 7.0, 0.75, 5.0, "trap_floor")
    ub(m, "iron", 8.0, 4.0, -9.0, 7.0, 0.75, 5.0, "trap_lid")
    for i, x in enumerate((8.0, 9.5, 11.0, 12.5, 14.25)):
        ub(m, "iron", x, 0.75, -9.0, 0.5, 3.25, 0.5, f"wire{i}")
        ub(m, "iron", x, 0.75, -4.5, 0.5, 3.25, 0.5, f"wire_back{i}")
    ub(m, "rat", 9.5, 0.75, -7.5, 3.5, 2.0, 2.0, "caught")


RP = (-6.5, -6.0, -4.5)
role("ratcatcher", "under", "Rat catcher", pals(("bark", "charcoal", None, "dbrown", "rust"), ("ashen", "dbrown", None, "charcoal", "forest"),
                                                ("tan", "brown", None, "bark", "ochre"), ("grey", "charcoal", None, "forest", "tan")),
     b_ratcatcher, hands(RP, (6.0, -4.0, -3.0), tr=(0, 0), tl=(0, 0)),
     [F(30, **hands(RP, (6.0, -4.0, -3.0), tr=(0, 0), tl=(0, 0), hy=0.2)), F(16, **hands(RP, (5.0, -5.0, -7.0), tr=(0, 0), tl=(0, 0), lean=0.22, hx=0.45)),
      F(30, **hands(RP, (7.0, -3.0, -7.0), tr=(0, 0), tl=(0, 0), lean=0.28, hx=0.45, dy=1.5, hy=0.25)),
      F(16, **hands(RP, (6.0, -4.0, -3.0), tr=(0, 0), tl=(0, 0), hy=-0.4)),
      F(30, **hands(RP, (6.0, -12.0, -6.0), tr=(0, 0), tl=(0, 0), hy=-0.4, hx=-0.05))],
     ("A copper a tail. Business is good, which is bad.", "Big ones under the temple end. I don't go there without the lantern."),
     tool_r="up", tool_l="up", idle="look", free=None, gloves=True, patches=True, hat_always=True, skirted=False,
     tune=grown("grin", "smirk", "grin", "content", stubble=True))


def b_tombkeeper(m, g):
    robe(m, g, 11.5)
    W.hat_hood(m, BODY[g]["bh"])
    lantern(m, "tool_r")
    belt_side(m, g, "iron", 1, -2.0, 1.0, 5.0, 1.5, "tomb_key")
    box(m, "tool_l", "iron", -1.25, -1.25, -0.5, 2.5, 2.5, 1.0, key="ring")
    box(m, "tool_l", "iron", -0.5, 1.25, -0.25, 0.75, 3.5, 0.5, key="long_key")
    box(m, "tool_l", "iron", -0.5, 3.75, -0.25, 1.75, 0.75, 0.5, key="key_bit")
    W.site(m)
    ub(m, "tomb", 9.0, 0, -11.0, 8, 9, 6, "plinth")
    ub(m, "tomb", 8.5, 9.0, -11.5, 9, 1.5, 7, "plinth_top")
    ub(m, "bone", 11.0, 10.5, -9.5, 3.5, 3.0, 3.5, "skull")
    ub(m, "ink", 11.5, 11.5, -6.25, 1.0, 1.0, 0.5, "socket_a")
    ub(m, "ink", 13.0, 11.5, -6.25, 1.0, 1.0, 0.5, "socket_b")
    ub(m, "wax", 15.0, 10.5, -8.0, 1.25, 2.5, 1.25, "candle")
    ub(m, "flame", 15.25, 13.0, -7.75, 0.75, 1.25, 0.75, "candle_flame")


TK = (5.0, -4.0, -3.0)
role("tombkeeper", "under", "Tomb keeper", pals(("ashen", "charcoal", "charcoal", "charcoal", "ivory"), ("grey", "dbrown", "midnight", "midnight", "ashen"),
                                                ("oat", "charcoal", "bark", "bark", "ochre"), ("ashen", "charcoal", "forest", "forest", "ivory")),
     b_tombkeeper, hands((-5.0, -6.0, -5.0), TK, tr=(0, 0), tl=(0, 0)),
     [F(40, **hands((-5.0, -6.0, -5.0), TK, tr=(0, 0), tl=(0, 0))), F(18, **hands((-5.0, -14.0, -7.0), TK, tr=(0, 0), tl=(0, 0), hx=-0.1)),
      F(30, **hands((-4.0, -14.5, -7.0), TK, tr=(0, 0), tl=(0, 0), hx=-0.1, hy=0.45)), F(30, **hands((-7.0, -14.0, -6.0), TK, tr=(0, 0), tl=(0, 0), hy=-0.4)),
      F(24, **hands((-5.0, -6.0, -5.0), (3.0, -8.0, -6.5), tr=(0, 0), tl=(0.2, 0), hx=0.3))],
     ("Walk softly. Most of them were someone's, and one or two still object.", "Four hundred niches, and I know which draughts are only draughts."),
     tool_r="up", tool_l="up", idle="look", free=None, gloves=False, hat_always=True, skirted=True, cuffs=True,
     tune=grown("content", "smile", "content", "focus", age=(2, 2, 1, 2)))


def b_sewercleaner(m, g):
    W.hat_oilskin(m)
    apron(m, g, drop=6.0, top=2.0)
    L = BODY[g]["l"]
    th = int(L) / 2
    for nm in ("right", "left"):  # thigh-high waders
        lw = BODY[g]["lw"]
        box(m, f"{nm}_shin", "leather", -lw / 2, -0.75, -2.0, lw, L - th + 0.75, 4.0, key=f"{nm}_wader")
    box(m, "body", "cloth_b", -BODY[g]["bw"] / 2 - 0.25, -BODY[g]["bh"] - 0.25, -2.5, BODY[g]["bw"] + 0.5, 1.75, 5.0, key="neckcloth")
    box(m, "tool_r", "wood", -0.5, -7.0, -0.5, 1.0, 19.0, 1.0, key="rake_pole")
    box(m, "tool_r", "iron", -3.5, 12.0, -1.0, 7.0, 1.5, 2.0, key="rake_head")
    for i, x in enumerate((-3.25, -1.25, 0.75, 2.5)):
        box(m, "tool_r", "iron", x, 13.5, -0.5, 0.75, 1.5, 1.0, key=f"tine{i}")
    box(m, "tool_r", "muck", -3.0, 11.25, -1.25, 5.0, 0.75, 2.5, key="gunk")
    W.site(m)
    ub(m, "bucket", 8.0, 0, -6.0, 5, 6, 5, "pail")
    ub(m, "muck", 8.5, 6.0, -5.5, 4, 1.0, 4, "pail_muck")


role("sewercleaner", "under", "Sewer cleaner", pals(("bark", "charcoal", "leather", "dbrown", "rust"), ("grey", "dbrown", "bark", "charcoal", "ochre"),
                                                    ("olive", "charcoal", "leather", "bark", "ashen"), ("tan", "brown", "bark", "forest", "midnight")),
     b_sewercleaner, two((-1.4, -3.0, -5.0), -0.1, 5.0),
     [F(14, **two((-2.0, -2.5, -7.0), -0.55, 3.5, lean=0.18, hx=0.1, legs=P.ST)), F(18, **two((-2.0, -2.5, -4.0), -0.2, 3.5, lean=0.06, hx=0.1, legs=P.ST)),
      F(14, **two((-2.0, -2.5, -7.0), -0.55, 3.5, lean=0.18, hx=0.1, legs=P.ST)), F(18, **two((-2.0, -2.5, -4.0), -0.2, 3.5, lean=0.06, hx=0.1, legs=P.ST)),
      F(30, **two((-1.4, -3.0, -5.0), -0.1, 5.0, hx=-0.05, hy=0.4))],
     ("You get used to the smell. Your friends don't.", "Grate's choked again. Somebody upstairs throws out whole cabbages."),
     carry=two((-5.0, -4.0, -3.0), 0.0, 5.0), tool_r="up", idle="stretch", free=None, gloves=True, hat_always=True, skirted=False, rolled=False,
     soot=0.3, tune=grown("grin", "content", "smile", "focus", stubble=True))


def b_graverobber(m, g):
    W.hat_cap(m, "hat", rise=2.0, brim=True)
    cloak(m, g, 14.0)
    belt_side(m, g, "sack", -1, -2.0, 3.0, 5.0, 4.0, "loot_bag")
    belt_side(m, g, "brass", -1, -3.25, 1.5, 1.5, 1.5, "loot_glint")
    box(m, "tool_r", "iron", -0.5, -3.0, -0.5, 1.0, 16.0, 1.0, key="crowbar")
    box(m, "tool_r", "iron", -0.5, -4.0, -2.0, 1.0, 1.0, 2.5, key="crow_claw")
    lantern(m)
    W.site(m)
    ub(m, "tomb", -5.0, 0, -15.0, 12, 5, 7, "coffin")
    ub(m, "tomb", -4.0, 5.0, -14.5, 12, 1.5, 7, "lid")
    ub(m, "coin", 8.5, 0, -8.0, 2.0, 1.0, 2.0, "coins")
    ub(m, "bone", -10.0, 0, -8.0, 4.0, 1.0, 1.0, "bone")


GR = (6.0, -5.0, -4.0)
role("graverobber", "under", "Grave robber", pals(("bark", "charcoal", None, "charcoal", "dbrown"), ("slate", "dbrown", None, "dbrown", "bark"),
                                                  ("grey", "charcoal", None, "bark", "wine"), ("olive", "charcoal", None, "charcoal", "forest")),
     b_graverobber, hands((-4.0, -5.0, -6.0), GR, tr=(0.3, 0), tl=(0, 0)),
     [F(16, **hands((-3.0, -8.0, -7.0), GR, tr=(0.9, 0), tl=(0, 0), lean=0.2, hx=0.4)),
      F(12, **hands((-3.0, -4.0, -8.0), GR, tr=(1.1, 0), tl=(0, 0), lean=0.32, hx=0.45, dy=1.5, legs=P.ST)),
      F(8, **hands((-3.0, -6.0, -8.0), GR, tr=(0.9, 0), tl=(0, 0), lean=0.28, hx=0.4, dy=1.0, legs=P.ST)),
      F(26, **hands((-4.0, -5.0, -6.0), GR, tr=(0.3, 0), tl=(0, 0), hy=0.75, yaw=0.2)),
      F(26, **hands((-4.0, -5.0, -6.0), (4.0, -9.0, -6.0), tr=(0.3, 0), tl=(0, 0), hy=-0.7, yaw=-0.15))],
     ("I'm a mason. Checking the lids. At night. Quietly.", "They've no use for rings down there. I've a use for bread up here."),
     tool_r="up", tool_l="up", idle="look", free=None, gloves=True, patches=True, hat_always=True, skirted=False,
     tune=lambda s: (setattr(s, "expr", ["smirk", "focus", "grin", "smirk"][s.idx]), setattr(s, "stubble", s.gender == 0 and s.beard == "none"),
                     setattr(s, "scar", s.idx == 2)))

# ==================================================================================== EASTERN CRAFT MARKET

# Contact is exact for the man: stations are given in the world (height above the ground, z) and turned into body-space hand targets.
# The woman's hands reach a little lower and shorter (solve_arm scales y and z), so her props are built with fh()/fz().


def P3(x, hh, z, lean=0.0, dy=0.0):
    ry = 11.0 - dy - hh
    return (x, ry * math.cos(lean) + z * math.sin(lean), -ry * math.sin(lean) + z * math.cos(lean))


def fh(g, hh, dy=0.0):
    return hh if g == 0 else 10.5 - dy - 0.96 * (11.0 - dy - hh)


def fz(g, z):
    return z if g == 0 else 0.96 * z


def level(hh, z, lean):
    """aux offsets that put its pivot at world (hh, z) and keep it level."""
    p = P3(0, hh, z, lean)
    return (p[1] + 5.5, p[2] + 3.5, -lean)


def rounded(m, part, mat, cx, base, cz, w, hh, key):
    """Two crossed boxes: a barrel or pot that does not read as a cube."""
    ub(m, mat, cx - w / 2, base, cz - w * 0.36, w, hh, w * 0.72, f"{key}_a", part)
    ub(m, mat, cx - w * 0.36, base, cz - w / 2, w * 0.72, hh, w, f"{key}_b", part)


def pot(m, cx, base, cz, mat, key, s=1.0, part="site"):
    """A turned shape: half-unit rings along a belly curve, each three crossed boxes."""
    for k, w in enumerate((4.0, 4.5, 5.0, 5.5, 5.5, 5.0, 4.5, 3.5, 3.0, 3.0, 3.5)):
        w *= s
        rounded(m, part, mat, cx, base + k * 0.5, cz, w, 0.5, f"{key}{k}")
        ub(m, mat, cx - w * 0.43, base + k * 0.5, cz - w * 0.43, w * 0.86, 0.5, w * 0.86, f"{key}{k}_c", part)


CRAFT = grown("content", "smile", "content", "smile")
CRAFT_OLD = grown("content", "smile", "content", "smile", age=(2, 1, 2, 0))


# ---- potter: sits at a kick wheel ("wheel" turns at work, CapitalPlacesModel)

def b_potter(m, g):
    apron(m, g, drop=4.0, top=2.5)
    W.hat_kerchief(m) if g else W.hat_bandana(m)
    W.site(m)
    bench(m)
    z, top = fz(g, -9.5), fh(g, 8.0, 5.0)
    m.part("wheel", "site", (0, 0, z))
    rounded(m, "wheel", "dwood", 0, 0, 0, 10.0, 0.75, "fly")
    ub(m, "dwood", -0.75, 0.75, -0.75, 1.5, top - 1.75, 1.5, "shaft", "wheel")
    rounded(m, "wheel", "plank", 0, top - 1.0, 0, 7.5, 1.0, "head_disc")
    pot(m, 0, top, 0, "wetclay", "thrown", part="wheel")
    table(m, -18, -10, -12, -5, fh(g, 9.0), "slip")
    ub(m, "wood", -16.5, fh(g, 9.0), -10.5, 5.0, 2.0, 5.0, "water_bowl")
    ub(m, "slip", -16.0, fh(g, 9.0) + 2.0, -10.0, 4.0, 0.25, 4.0, "water")
    table(m, 9, 22, -12, -5, 7.0, "dry")
    pot(m, 12.0, 7.0, -8.5, "greenware", "dry_a")
    pot(m, 18.0, 7.0, -8.5, "greenware", "dry_b", 0.8)
    pot(m, 24.0, 0.0, -7.0, "jugclay", "fired", 1.2)
    rounded(m, "site", "wetclay", 8.0, 0, -2.0, 4.5, 3.0, "lump")


def throw(hr, hl, hh, lean=0.2, **kw):
    """Both hands on the pot on the wheel: hr/hl = how far out from the middle."""
    return sit(P3(-hr, hh, -8.8, lean, 5.0), P3(hl, hh, -8.8, lean, 5.0), lean=lean, **kw)


PO_REST = throw(4.0, 4.0, 10.0, hx=0.4)
role("potter", "craft", "Potter", pals(("oat", "bark", "leather", "wine", "tan"), ("ashen", "dbrown", "bark", "forest", "ochre"),
                                       ("tan", "charcoal", "ashen", "rust", "dbrown"), ("grey", "brown", "oat", "midnight", "bark")),
     b_potter, PO_REST,
     [F(24, **throw(4.0, 4.0, 9.5, hx=0.4)), F(30, **throw(3.5, 3.5, 11.0, hx=0.35)), F(20, **throw(3.0, 3.0, 12.5, lean=0.22, hx=0.35)),
      F(24, **throw(3.8, 1.0, 13.75, lean=0.24, hx=0.4)), F(30, **throw(4.0, 4.0, 10.0, hx=0.4)),
      F(16, **sit(P3(-9.0, 12.5, -8.0, 0.18, 5.0), P3(4.0, 10.0, -8.8, 0.18, 5.0), lean=0.18, hx=0.3, hy=0.5))],
     ("Centre it first. A pot that starts crooked stays crooked.", "The kiln takes one in ten. I make eleven."),
     brk=breaks((60, sit((-4.0, -1.5, -5.0), (4.0, -1.5, -5.0), hx=0.1)), (30, sit((-4.0, -1.5, -5.0), (4.0, -1.5, -5.0), hy=0.5)),
                (30, sit((-4.0, -1.5, -5.0), (4.0, -1.5, -5.0), hy=-0.45, lean=-0.08))),
     seat=1, rolled=True, hat_always=True, skirted=True, tune=CRAFT)


# ---- weaver: stands at an upright loom

LOOM_FELL = 13.5


def b_weaver(m, g):
    apron(m, g, drop=4.0, top=3.0)
    W.hat_kerchief(m) if g else W.hat_cap(m, "hat", rise=1.0)
    W.site(m)
    top = fh(g, LOOM_FELL)
    for i, x in enumerate((-10.5, 9.0)):
        ub(m, "dwood", x, 0, -8.0, 1.5, top + 0.5, 1.5, f"post_f{i}")
        ub(m, "dwood", x, 0, -19.0, 1.5, top + 0.5, 1.5, f"post_b{i}")
        ub(m, "wood", x + 0.25, 4.0, -17.5, 1.0, 1.0, 9.5, f"rail{i}")
        ub(m, "dwood", x + 0.25, top - 4.0, -12.5, 1.0, 6.5, 1.0, f"heddle_post{i}")
    ub(m, "wood", -10.0, top - 2.0, -8.25, 20.0, 1.5, 2.0, "breast_beam")
    ub(m, "wood", -10.0, top - 2.0, -19.0, 20.0, 1.5, 1.5, "back_beam")
    ub(m, "wood", -10.0, 5.0, -8.0, 20.0, 2.0, 2.0, "cloth_beam")
    ub(m, "cloth_a", -8.0, top - 0.5, -10.5, 16.0, 0.5, 4.5, "web")
    for i, zz in enumerate((-9.75, -8.0)):
        ub(m, "cloth_b", -8.25, top - 0.45, zz, 16.5, 0.5, 1.0, f"stripe{i}")
    ub(m, "cloth_a", -8.0, 6.5, -6.25, 16.0, top - 7.0, 0.5, "fall")
    ub(m, "cloth_b", -8.25, 8.0, -6.15, 16.5, 1.0, 0.5, "fall_stripe")
    for i in range(11):
        ub(m, "linen", -7.75 + i * 1.5, top - 0.5, -18.5, 0.5, 0.5, 8.0, f"warp{i}")
    ub(m, "wood", -10.25, top + 1.5, -12.5, 20.5, 1.0, 1.0, "heddle")
    for i in range(6):
        ub(m, "rope", -7.0 + i * 2.75, top, -12.25, 0.5, 1.5, 0.5, f"leash{i}")
    for part, key in (("tool_r_t0", "sh_r"), ("tool_l_t1", "sh_l")):
        m.part(part, part[:6], (0, 0, 0))
        box(m, part, "wood", -2.5, -0.5, -1.75, 5.0, 1.0, 2.0, key=key)
        box(m, part, "toy_r", -1.5, -0.75, -1.5, 3.0, 0.5, 1.5, key=f"{key}_yarn")
    m.part("aux_t2", "aux", (0, 0, 0))
    box(m, "aux_t2", "dwood", -7.5, -0.5, -0.75, 15.0, 1.0, 1.5, key="batten")
    for i, (x, mat) in enumerate(((13.0, "toy_r"), (16.0, "spice_y"), (14.5, "toy_b"))):
        ub(m, mat, x, 5.0 if i < 2 else 6.5, -8.0 + i * 0.5, 3.0, 2.5, 3.0, f"ball{i}")
    rounded(m, "site", "wicker", 15.5, 0, -6.5, 8.0, 5.0, "basket")
    ub(m, "cloth_c", -18.0, 0, -9.0, 5.0, 4.0, 9.0, "bolt_a")
    ub(m, "cloth_b", -17.5, 4.0, -8.5, 4.5, 3.0, 8.0, "bolt_b")


def weave(xr, xl, hh=15.0, task=0, lean=0.06, **kw):
    return hands(P3(xr, hh, -7.4, lean), P3(xl, hh, -7.4, lean), tr=(0, 0), tl=(0, 0), lean=lean, task=task,
                 aux=level(hh, -8.2, lean), **kw)


role("weaver", "craft", "Weaver", pals(("ivory", "charcoal", "wine", "forest", "ochre"), ("oat", "dbrown", "midnight", "wine", "tan"),
                                       ("ashen", "brown", "forest", "mauve", "ivory"), ("ivory", "bark", "mauve", "midnight", "ashen")),
     b_weaver, weave(-5.0, 5.0, hx=0.3),
     [F(16, **weave(-6.5, 5.5, hx=0.3, hy=0.25)), F(16, **weave(-0.5, 2.5, hx=0.35)), F(10, **weave(-0.5, 2.5, task=1, hx=0.35)),
      F(18, **weave(-5.5, 6.5, task=1, hx=0.3, hy=-0.25)), F(10, **weave(-5.5, 5.5, 17.0, task=2, hx=0.2)),
      F(8, **weave(-5.5, 5.5, 14.25, task=2, lean=0.12, hx=0.4)), F(10, **weave(-5.5, 5.5, 17.0, task=2, hx=0.2)),
      F(10, **weave(-5.5, 5.5, 14.25, task=2, lean=0.12, hx=0.4))],
     ("Over, under, beat it home. The cloth tells you when you've hurried.", "Wool from the east gate, madder from the south. The patience is mine."),
     idle="look", free=None, rolled=True, hat_always=True, skirted=True, tune=CRAFT)


# ---- carpenter: planes a board across his bench

def b_carpenter(m, g):
    apron(m, g, drop=5.0, top=2.5)
    W.hat_cap(m, "hat", rise=1.0, brim=True)
    belt_side(m, g, "leather", -1, -2.0, 1.5, 3.5, 2.5, "nail_pouch")
    # the long plane: the tote in the right fist, the knob under the left
    box(m, "tool_r", "dwood", -0.75, -1.0, -0.75, 1.5, 2.0, 1.5, key="plane_tote")
    box(m, "tool_r", "beech", -2.0, 1.0, -1.5, 10.5, 1.5, 3.0, key="plane")
    box(m, "tool_r", "dwood", -2.0, 2.5, -1.5, 10.5, 0.75, 3.0, key="plane_sole")
    box(m, "tool_r", "dwood", 5.25, -0.5, -0.75, 1.5, 1.5, 1.5, key="plane_knob")
    box(m, "tool_r", "steel", 2.5, -0.25, -1.0, 1.0, 1.5, 2.0, key="plane_iron")
    W.site(m)
    board = fh(g, 14.0)
    table(m, -12, 12, -12, -5, board - 1.5, "wb")
    ub(m, "wood", -10.5, board - 1.5, -10.0, 21.0, 1.5, 4.0, "board")
    ub(m, "dwood", 10.5, board - 1.5, -10.0, 1.0, 2.0, 4.0, "stop")
    ub(m, "wood", -11.5, board - 1.5, -12.0, 3.5, 2.0, 2.0, "mallet_head")
    ub(m, "dwood", -8.0, board - 1.5, -11.5, 3.5, 1.0, 1.0, "mallet_haft")
    ub(m, "iron", 2.0, board - 6.0, -12.5, 8.0, 2.5, 0.5, "saw")
    ub(m, "dwood", -0.5, board - 6.5, -12.75, 2.5, 3.0, 1.0, "saw_grip")
    for i, (x, y, zz) in enumerate(((-5.0, board - 1.5, -11.75), (4.0, board - 1.5, -11.5), (-3.0, 0, -3.0), (4.5, 0, -9.0), (-9.0, 0, -13.0), (1.0, 0, -13.0))):
        ub(m, "shaving", x, y, zz, 1.5, 1.0, 1.0, f"curl{i}")
    for i in range(4):
        ub(m, "plank", 14.0 + (i % 2) * 0.5, i * 1.5, -14.0, 4.0, 1.5, 14.0, f"stack{i}")
    for i, x in enumerate((-18.0, -15.0)):
        ub(m, "wood", x, 0, -9.0, 2.5, 22.0 - i * 4, 1.0, f"stood{i}")


def plane(x, lean, **kw):
    return hands(P3(x, 17.25, -8.0, lean), P3(x + 6.0, 17.0, -8.0, lean), tr=(-lean, 0), lean=lean, **kw)


role("carpenter", "craft", "Carpenter", pals(("oat", "brown", "leather", "forest", "tan"), ("ashen", "charcoal", "bark", "dbrown", "rust"),
                                             ("tan", "dbrown", "leather", "midnight", "ochre"), ("ivory", "bark", "ashen", "wine", "dbrown")),
     b_carpenter, plane(-4.0, 0.14, hx=0.35),
     [F(16, **plane(-6.0, 0.12, hx=0.35, yaw=-0.08)), F(20, **plane(-1.0, 0.22, hx=0.45, yaw=0.08, dy=0.4)),
      F(16, **plane(-6.0, 0.12, hx=0.35, yaw=-0.08)), F(20, **plane(-1.0, 0.22, hx=0.45, yaw=0.08, dy=0.4)),
      F(16, **plane(-6.0, 0.12, hx=0.35, yaw=-0.08)), F(36, **plane(-4.0, 0.04, hx=0.0, hy=0.3))],
     ("Plane with the grain. Against it, the wood bites back.", "Half the doors on this hill hang on my pegs. None of them stick."),
     carry=hands((-7.0, -4.0, -1.0), (6.5, -1.5, 0.0), tr=(0.0, 1.45)), tool_r="up", idle="look", free=None, rolled=True,
     hat_always=True, skirted=True, tune=CRAFT)


# ---- cooper: drives a hoop down a new cask

HOOP = 9.5


def b_cooper(m, g):
    apron(m, g, drop=6.0, top=2.5)
    W.hat_kerchief(m) if g else W.hat_knit(m)
    box(m, "tool_r", "dwood", -0.5, -4.0, -0.5, 1.0, 5.5, 1.0, key="mallet_haft")
    box(m, "tool_r", "wood", -1.75, -6.0, -1.5, 3.5, 3.0, 3.0, key="mallet_head")
    box(m, "tool_l", "steel", -0.75, -3.5, -0.75, 1.5, 6.0, 1.5, key="driver")
    box(m, "tool_l", "wood", -1.25, -5.0, -1.25, 2.5, 1.5, 2.5, key="driver_cap")
    box(m, "tool_l", "iron", -1.5, 1.5, -1.0, 3.0, 1.0, 2.0, key="driver_foot")
    W.site(m)
    hoop, z = fh(g, HOOP), fz(g, -7.0) - 4.5  # the near side of the hoop is under the driver
    rounded(m, "site", "plank", 3.5, 0, z, 9.0, hoop + 2.0, "cask")
    rounded(m, "site", "plank", 3.5, 3.5, z, 9.75, hoop - 7.0, "cask_belly")
    for i, (y, w) in enumerate(((0.5, 9.5), (3.5, 10.25), (hoop - 1.0, 9.75))):
        rounded(m, "site", "iron", 3.5, y, z, w, 1.0, f"hoop{i}")
    rounded(m, "site", "hollow", 3.5, hoop + 2.0, z, 7.0, 0.25, "mouth")
    rounded(m, "site", "barrel", 17.0, 0, -8.0, 9.0, 12.0, "done")
    for i, x in enumerate((-17.0, -14.75, -12.5)):
        ub(m, "plank", x, 0, -6.0, 1.75, 15.0 - i, 0.75, f"stave{i}")
    for i, (x, zz, w, d) in enumerate(((-18.0, -15.0, 9.0, 1.0), (-18.0, -8.0, 9.0, 1.0), (-18.0, -14.0, 1.0, 6.0), (-10.0, -14.0, 1.0, 6.0))):
        ub(m, "iron", x, 0, zz, w, 0.5, d, f"loose{i}")


def drive(rx, rh, roll, lh=HOOP + 2.5, **kw):
    lean = kw.setdefault("lean", 0.12)
    return hands(P3(rx, rh, -7.0, lean), P3(4.5, lh, -7.0, lean), tr=(0, roll), tl=(0, 0), **kw)


STRIKE = (0.0, HOOP + 9.25, 1.5708)
role("cooper", "craft", "Cooper", pals(("grey", "dbrown", "leather", "wine", "bark"), ("oat", "charcoal", "bark", "forest", "tan"),
                                       ("tan", "brown", "leather", "midnight", "ochre"), ("ashen", "charcoal", "dbrown", "rust", "ashen")),
     b_cooper, drive(*STRIKE, hx=0.4),
     [F(14, **drive(-8.0, 19.0, 0.35, hx=0.3)), F(6, **drive(*STRIKE, lean=0.18, hx=0.45, dy=0.4)),
      F(8, **drive(*STRIKE, hx=0.4)), F(14, **drive(-8.0, 19.0, 0.35, hx=0.3)), F(6, **drive(*STRIKE, lean=0.18, hx=0.45, dy=0.4)),
      F(30, **drive(-6.5, 14.0, 0.2, hx=0.15, hy=0.3))],
     ("Thirty staves, six hoops and no glue. If it leaks, it's my name on it.", "Drive it a little, walk round, drive it a little. Rush a hoop and it splits."),
     carry=hands((-6.5, -3.0, -2.0), (6.5, -3.0, -2.0), tr=(0.4, 0), tl=(0, 0)), tool_r="up", tool_l="up",
     idle="look", free=None, rolled=True, hat_always=True, skirted=True, tune=grown("content", "smile", "content", "smile", stubble=True))


# ---- leatherworker: cuts straps with a half-moon knife and tries them

def b_leatherworker(m, g):
    apron(m, g, drop=6.0, top=2.0)
    W.hat_kerchief(m) if g else W.hat_band(m)
    belt_side(m, g, "leather", -1, -2.0, 1.5, 4.0, 2.5, "awl_pouch")
    m.part("tool_r_t0", "tool_r", (0, 0, 0))
    box(m, "tool_r_t0", "dwood", -0.5, -1.0, -0.5, 1.0, 2.0, 1.0, key="knife_grip")
    box(m, "tool_r_t0", "iron", -0.5, 1.0, -0.5, 1.0, 1.0, 1.0, key="knife_neck")
    box(m, "tool_r_t0", "steel", -3.0, 2.0, -0.25, 6.0, 1.0, 0.5, key="knife_moon")
    box(m, "tool_r_t0", "steel", -2.0, 3.0, -0.25, 4.0, 1.0, 0.5, key="knife_edge")
    m.part("aux_t1", "aux", (0, 0, 0))
    box(m, "aux_t1", "leather", -5.5, -0.4, -0.75, 11.0, 0.75, 1.5, key="strap_held")
    box(m, "aux_t1", "brass", 5.25, -0.75, -1.0, 1.25, 1.5, 2.0, key="buckle")
    W.site(m)
    top = fh(g, 13.0)
    table(m, -9, 9, -13, -4.5, top - 0.5, "lw")
    ub(m, "hide_t", -6.0, top - 0.5, -12.0, 11.0, 0.5, 7.0, "hide")
    for i, z in enumerate((-12.0, -10.0)):
        ub(m, "leather", 5.5, top - 0.5, z, 3.0, 1.0, 1.25, f"coil{i}")
    ub(m, "dwood", -8.5, top - 0.5, -7.0, 2.0, 2.5, 2.0, "paste_pot")
    ub(m, "leather", 7.5, top - 7.0, -4.75, 1.0, 6.5, 0.4, "hanging_strap")
    for i, x in enumerate((11.0, 21.0)):
        ub(m, "dwood", x, 0, -6.0, 1.25, 23.0, 1.25, f"frame_post{i}")
    for i, y in enumerate((4.0, 21.0)):
        ub(m, "dwood", 11.0, y, -6.0, 11.25, 1.25, 1.25, f"frame_bar{i}")
    ub(m, "hide_t", 13.5, 7.0, -5.75, 6.25, 12.0, 0.75, "stretched")
    for i, (x, y) in enumerate(((12.25, 8.0), (12.25, 17.0), (19.75, 8.0), (19.75, 17.0))):
        ub(m, "rope", x, y, -5.6, 1.25, 0.5, 0.5, f"lace{i}")
    for i, (x, y) in enumerate(((15.0, 5.25), (17.5, 5.25), (15.0, 19.0), (17.5, 19.0))):
        ub(m, "rope", x, y, -5.6, 0.5, 1.75 if y < 10 else 2.0, 0.5, f"lace_v{i}")


def cut(z, lean=0.18, **kw):
    return hands(P3(-3.0, 17.0, z, lean), P3(4.5, 14.0, -8.0, lean), tr=(0, 0), tl=(0, 0), lean=lean, task=0, **kw)


def pull(x, hh=17.0, **kw):
    return hands(P3(-x, hh, -7.0, 0.04), P3(x, hh, -7.0, 0.04), tr=(0, 0), tl=(0, 0), lean=0.04, task=1, aux=level(hh, -7.0, 0.04), **kw)


role("leatherworker", "craft", "Leatherworker", pals(("oat", "dbrown", "leather", "forest", "tan"), ("ashen", "charcoal", "bark", "wine", "ochre"),
                                                     ("tan", "brown", "leather", "midnight", "rust"), ("grey", "dbrown", "dbrown", "ochre", "bark")),
     b_leatherworker, cut(-9.0, hx=0.4),
     [F(16, **cut(-10.0, 0.24, hx=0.45)), F(22, **cut(-6.0, 0.12, hx=0.4)), F(12, **cut(-10.0, 0.24, hx=0.45)), F(22, **cut(-6.0, 0.12, hx=0.4)),
      F(16, **pull(3.5, hx=0.25)), F(14, **pull(4.5, hx=0.2)), F(20, **pull(4.5, hx=0.15, hy=0.2))],
     ("Oak bark and a year in the pit. Hurried leather cracks.", "Harness, belts, scabbards. I stitch what a life hangs from."),
     tool_r="up", tool_l="up", idle="look", free=None, rolled=True, hat_always=True, skirted=True, tune=CRAFT)


# ---- cobbler: taps a sole on the last

SOLE = 12.0


def b_cobbler(m, g):
    apron(m, g, drop=4.0, top=2.5)
    W.hat_kerchief(m) if g else W.hat_cap(m, "hat", rise=1.5)
    box(m, "tool_r", "dwood", -0.5, -4.0, -0.5, 1.0, 5.5, 1.0, key="hammer_haft")
    box(m, "tool_r", "iron", -1.5, -5.25, -0.75, 3.0, 1.5, 1.5, key="hammer_head")
    W.site(m)
    bench(m)
    top, z = fh(g, SOLE, 5.0), fz(g, -8.5)
    rounded(m, "site", "bark", 0, 0, z, 4.5, 2.0, "stake_foot")
    ub(m, "dwood", -0.75, 2.0, z - 0.75, 1.5, top - 5.5, 1.5, "stake")
    ub(m, "iron", -1.0, top - 3.5, z - 2.0, 2.0, 1.0, 4.0, "last")
    ub(m, "leather", -1.75, top - 2.5, z - 3.0, 3.5, 1.75, 6.0, "shoe")
    ub(m, "dwood", -1.75, top - 0.75, z - 3.0, 3.5, 0.75, 6.0, "sole")
    table(m, 9, 19, -11, -4, 7.0, "shelf")
    for i, x in enumerate((10.0, 14.5)):
        ub(m, "leather", x, 7.0, -8.5, 2.75, 4.5, 2.75, f"boot_leg{i}")
        ub(m, "leather", x, 7.0, -10.75, 2.75, 2.0, 2.25, f"boot_foot{i}")
        ub(m, "hollow", x + 0.5, 11.5, -8.0, 1.75, 0.2, 1.75, f"boot_mouth{i}")
    ub(m, "wood", -15.0, 0, -9.0, 6.0, 5.0, 5.0, "tool_box")
    ub(m, "hide_t", -14.5, 5.0, -8.5, 5.0, 0.75, 4.0, "offcut")
    ub(m, "dwood", -13.5, 5.75, -8.0, 3.0, 1.25, 2.0, "spare_last")


def tap(rx, rh, roll, lean=0.2, **kw):
    return sit(P3(rx, rh, -8.5, lean, 5.0), P3(2.75, SOLE - 1.25, -8.0, lean, 5.0), tr=(0, roll), tl=(0, 0), lean=lean, **kw)


TAP = (-4.5, SOLE + 1.5, 1.5708)
role("cobbler", "craft", "Cobbler", pals(("ivory", "dbrown", "leather", "midnight", "tan"), ("oat", "charcoal", "bark", "wine", "ochre"),
                                         ("ashen", "brown", "leather", "forest", "rust"), ("tan", "charcoal", "forest", "bark", "ashen")),
     b_cobbler, tap(*TAP, hx=0.45),
     [F(10, **tap(-6.0, 17.0, 0.6, hx=0.4)), F(5, **tap(*TAP, hx=0.45)), F(10, **tap(-6.0, 17.0, 0.6, hx=0.4)), F(5, **tap(*TAP, hx=0.45)),
      F(10, **tap(-6.0, 17.0, 0.6, hx=0.4)), F(5, **tap(*TAP, hx=0.45)), F(34, **tap(-5.0, 12.0, 0.9, 0.08, hx=0.05, hy=0.3))],
     ("Show me your heels and I'll tell you how you walk.", "A good sole outlasts the argument you wore it to."),
     brk=breaks((60, sit((-4.0, -1.5, -5.0), (4.0, -1.5, -5.0), tr=(0.3, 0), tl=(0, 0), hx=0.1)),
                (30, sit((-4.0, -1.5, -5.0), (4.0, -1.5, -5.0), tr=(0.3, 0), tl=(0, 0), hy=0.5)),
                (30, sit((-4.0, -1.5, -5.0), (4.0, -1.5, -5.0), tr=(0.3, 0), tl=(0, 0), hy=-0.45, lean=-0.08))),
     seat=1, tool_r="up", tool_l="up", rolled=True, glasses=True, hat_always=True, skirted=True, tune=CRAFT_OLD)


# ---- glassblower: blows at the pipe, then lowers it to look at the gather

MOUTH = (0.0, -13.0, -4.6)


def b_glassblower(m, g):
    apron(m, g, drop=7.0, top=2.0)
    W.hat_bandana(m)
    box(m, "tool_r", "iron", -0.5, -5.0, -0.5, 1.0, 19.0, 1.0, key="pipe")
    box(m, "tool_r", "brass", -0.75, -5.5, -0.75, 1.5, 1.0, 1.5, key="mouthpiece")
    box(m, "tool_r", "flame", -1.5, 13.5, -1.5, 3.0, 3.5, 3.0, key="gather")
    box(m, "tool_r", "glow", -2.0, 14.25, -1.0, 4.0, 2.0, 2.0, key="gather_wide")
    box(m, "tool_r", "glow", -1.0, 14.25, -2.0, 2.0, 2.0, 4.0, key="gather_deep")
    W.site(m)
    # the furnace, its mouth to the street
    ub(m, "firebrick", -22.0, 0, -8.0, 11.0, 11.0, 11.0, "furnace")
    ub(m, "stone", -22.5, 11.0, -8.5, 12.0, 1.5, 12.0, "furnace_ledge")
    ub(m, "firebrick", -21.0, 12.5, -7.0, 9.0, 4.0, 9.0, "furnace_dome")
    ub(m, "firebrick", -19.5, 16.5, -5.5, 6.0, 2.0, 6.0, "furnace_cap")
    ub(m, "stone", -20.0, 4.0, -8.5, 7.0, 6.0, 0.5, "mouth_frame")
    ub(m, "ember", -19.0, 5.0, -8.75, 5.0, 4.0, 0.5, "mouth_fire")
    # finished ware
    table(m, 9, 21, -9, -2, 11.0, "ware")
    for i, (x, mat, w, hh) in enumerate(((10.0, "bottle", 2.25, 4.0), (13.0, "amber", 3.0, 3.0), (16.5, "orb", 2.0, 5.0), (19.0, "bottle", 1.75, 2.5))):
        ub(m, mat, x, 11.0, -6.5, w, hh, w, f"ware{i}")
        ub(m, mat, x + w / 2 - 0.5, 11.0 + hh, -6.5 + w / 2 - 0.5, 1.0, 1.25, 1.0, f"neck{i}")


def along(d, pitch, start=MOUTH, x=0.0):
    """The point d px down a pipe that leaves `start` at the given (negative) pitch."""
    return (x, start[1] + d * math.cos(pitch), start[2] + d * math.sin(pitch))


def blow(pitch, **kw):
    return hands(along(4.8, pitch, x=-0.6), along(5.8, pitch, x=1.0), tr=(pitch, 0), pr=(-1.0, 0.8, 0.3), pl=(1.0, 0.8, 0.3), **kw)


def look(roll=0.0, **kw):
    r = (-2.0, -9.0, -7.0)
    return hands(r, along(1.8, -1.45, r, 0.3), tr=(-1.45, roll), **kw)


role("glassblower", "craft", "Glassblower", pals(("oat", "charcoal", "leather", "wine", "bark"), ("ashen", "dbrown", "bark", "midnight", "tan"),
                                                 ("tan", "brown", "leather", "forest", "ochre"), ("ivory", "charcoal", "dbrown", "rust", "ashen")),
     b_glassblower, blow(-0.7),
     [F(30, **blow(-0.7)), F(16, **blow(-0.65)), F(24, **blow(-0.65)), F(18, **blow(-0.75)), F(20, **look(hx=0.35, lean=0.0)),
      F(14, **look(0.12, hx=0.35)), F(14, **look(-0.12, hx=0.35))],
     ("Breathe into it slowly. Glass remembers a cough.", "Sand, ash and a fire that never goes out. Mind the ledge."),
     tool_r="up", idle="look", free=None, rolled=True, hat_always=True, skirted=True, soot=0.15, tune=CRAFT)


# ---- basket weaver: works a withy round the stakes of a half-made basket

RIM = 9.5


def b_basketweaver(m, g):
    apron(m, g, drop=4.0, top=3.0)
    W.hat_kerchief(m) if g else W.hat_bandana(m)
    box(m, "tool_r", "withy", -9.0, -0.35, -0.35, 10.5, 0.7, 0.7, key="working_rod")
    W.site(m)
    bench(m)
    rim, z = fh(g, RIM, 5.0), fz(g, -9.5)
    ub(m, "dwood", -3.0, rim - 5.5, z - 3.0, 6.0, 1.0, 6.0, "stand_top")
    for i, (x, dz) in enumerate(((-3.0, -3.0), (2.0, -3.0), (-3.0, 2.0), (2.0, 2.0))):
        ub(m, "dwood", x, 0, z + dz, 1.0, rim - 5.5, 1.0, f"stand_leg{i}")
    rounded(m, "site", "wicker", 0, rim - 4.5, z, 7.0, 1.0, "foot_ring")
    rounded(m, "site", "wicker", 0, rim - 3.5, z, 8.5, 3.0, "belly")
    ub(m, "wicker", -3.5, rim - 3.5, z - 3.5, 7.0, 3.0, 7.0, "belly_c")
    rounded(m, "site", "withy", 0, rim - 0.5, z, 8.0, 0.5, "rim_ring")
    rounded(m, "site", "hollow", 0, rim, z, 6.0, 0.5, "inside")
    for i, (x, dz) in enumerate(((-3.0, -3.0), (-1.0, -4.0), (1.0, -4.0), (2.5, -3.0), (-3.0, 2.5), (-1.0, 3.5), (1.0, 3.5), (2.5, 2.5), (-4.0, -0.25), (3.5, -0.25))):
        ub(m, "withy", x, rim - 0.5, z + dz, 0.5, 3.5, 0.5, f"rod{i}")
    rounded(m, "site", "barrel", -17.0, 0, -7.0, 7.0, 6.0, "soak")
    for i, (x, dz, hh) in enumerate(((-18.5, -8.0, 13.0), (-17.0, -6.0, 15.0), (-16.0, -8.5, 11.0), (-18.0, -6.0, 12.0), (-15.5, -6.5, 14.0))):
        ub(m, "withy", x, 6.0, dz, 0.5, hh, 0.5, f"soaking{i}")
    rounded(m, "site", "wicker", 13.0, 0, -9.0, 8.0, 6.0, "done_a")
    rounded(m, "site", "dwood", 13.0, 6.0, -9.0, 8.5, 0.75, "done_a_rim")
    rounded(m, "site", "hollow", 13.0, 6.75, -9.0, 6.0, 0.2, "done_a_mouth")
    rounded(m, "site", "wicker", 19.0, 0, -3.0, 6.0, 4.5, "done_b")
    rounded(m, "site", "dwood", 19.0, 4.5, -3.0, 6.5, 0.75, "done_b_rim")


def plait(rx, lx, rz=-5.75, hh=RIM + 0.5, lean=0.16, **kw):
    return sit(P3(rx, hh, rz, lean, 5.0), P3(lx, RIM + 1.5, -7.0, lean, 5.0), tr=(0, 0), tl=(0, 0), lean=lean, **kw)


role("basketweaver", "craft", "Basket weaver", pals(("oat", "bark", "olive", "brown", "tan"), ("ivory", "dbrown", "ashen", "forest", "ochre"),
                                                    ("tan", "charcoal", "bark", "wine", "oat"), ("ashen", "brown", "forest", "mauve", "ivory")),
     b_basketweaver, plait(-3.5, 4.5, hx=0.4),
     [F(12, **plait(-4.5, 4.5, hx=0.4, hy=0.15)), F(10, **plait(-2.0, 4.5, -5.25, hx=0.45)), F(10, **plait(0.5, 4.5, -6.0, hx=0.45)),
      F(12, **plait(-1.0, 3.0, -5.5, RIM - 0.25, 0.2, hx=0.45)), F(14, **plait(-6.0, 4.5, -5.0, RIM + 4.0, 0.12, hx=0.3, hy=0.2))],
     ("Soak the willow overnight or it snaps in your fist.", "Eel traps for the quay, panniers for the road. The shape follows the load."),
     brk=breaks((60, sit((-4.0, -1.5, -5.0), (4.0, -1.5, -5.0), tr=(0, 0), tl=(0, 0), hx=0.1)),
                (30, sit((-4.0, -1.5, -5.0), (4.0, -1.5, -5.0), tr=(0, 0), tl=(0, 0), hy=0.5)),
                (30, sit((-4.0, -1.5, -5.0), (4.0, -1.5, -5.0), tr=(0, 0), tl=(0, 0), hy=-0.45, lean=-0.08))),
     seat=1, tool_r="up", tool_l="up", rolled=True, hat_always=True, skirted=True, tune=CRAFT_OLD)

# ------------------------------------------------------------------------------------------------ plumbing

CHILD = {"noblechild": 0.7, "refugeechild": 0.7}  # keep in step with CapitalCitizenClient and CapitalCitizen
P.CHILD.update(CHILD)
P.HOODED.update({"tombkeeper"})


def check_grips():
    """Every held thing must pass through the fist."""
    for r in ROLES:
        for g in (0, 1):
            for p in W.MODELS[(r.id, g)][0].parts:
                if p["name"] in ("tool_r", "tool_l") and p["cubes"]:
                    assert any(all(c["box"][k] <= 0.75 and c["box"][k] + c["box"][k + 3] >= -0.75 for k in range(3)) for c in p["cubes"]), (r.id, p["name"])


def check_reach():
    """The craft market's work is hand-on-prop: every work target must be within the arm's reach."""
    for r in ROLES:
        if r.place != "craft":
            continue
        for g in (0, 1):
            for k, f in enumerate(r.work):
                for key, side, pole in (("rh", -1, "pr"), ("lh", 1, "pl")):
                    want = (f[key][0], f[key][1] * (0.96 if g else 1.0), f[key][2] * (0.96 if g else 1.0))
                    off = math.dist(W.solve_arm(g, side, f[key], f.get(pole))[3], want)
                    assert off < 0.8, (r.id, "mf"[g], k, key, round(off, 2))


def write_lang():
    p = W.A / "lang/en_us.json"
    raw = p.read_bytes().decode("utf-8")
    nl = "\r\n" if "\r\n" in raw else "\n"
    kept = [ln for ln in raw.split(nl) if "mechanical.capital_citizen" not in ln]
    lines = [f'  "entity.mechanical.{NAME}": "Capital Citizen",', f'  "item.mechanical.{NAME}_spawn_egg": "Capital Citizen Spawn Egg",']
    for r in ROLES:
        lines += [f'  "entity.mechanical.{NAME}.{r.id}.line.{k}": {W.json_s(text)},' for k, text in zip("ab", r.lines)]
    i = next(i for i, ln in enumerate(kept) if '"item.mechanical.capital_townsperson_spawn_egg"' in ln) + 1
    p.write_bytes(nl.join(kept[:i] + lines + kept[i:]).encode("utf-8"))


def egg(path):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            dx, dy = (x - 7.5) / 6.2, (y - 8.6) / 7.4
            if dx * dx + dy * dy <= 1:
                c = lerp(shade((94, 58, 66), 0.6), shade((94, 58, 66), 1.45), 0.5 - 0.5 * (dx * 0.6 + dy * 0.8))
                if h(x, y, 31) > 0.76:
                    c = (178, 166, 138)
                if 9 <= y <= 10:
                    c = (96, 90, 84)
                img.putpixel((x, y), (*c, 255))
    img.save(path)


def write_all():
    out = W.TEX / "entity/capital/citizens"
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
    write_java(W.JAVA / "CapitalCitizenGeometry.java", "com.mechanical.client.capital", "CapitalCitizenGeometry", "scripts/gen_capital_citizens.py", methods)
    P.write_poses("CapitalCitizenPoses", "scripts/gen_capital_citizens.py")
    egg(W.TEX / f"item/{NAME}_spawn_egg.png")
    for folder, body in (("items", f'{{\n  "model": {{\n    "type": "minecraft:model",\n    "model": "mechanical:item/{NAME}_spawn_egg"\n  }}\n}}\n'),
                         ("models/item", f'{{\n  "parent": "minecraft:item/generated",\n  "textures": {{\n    "layer0": "mechanical:item/{NAME}_spawn_egg"\n  }}\n}}\n')):
        (W.A / folder / f"{NAME}_spawn_egg.json").write_text(body, encoding="utf-8")
    write_lang()


# ------------------------------------------------------------------------------------------------ previews


def face(r, g, n):
    from model_preview import texels, view
    m, uv = W.MODELS[(r.id, g)]
    img = W.paint_skin(r, g, n)[0]
    hp = next(p for p in m.parts if p["name"] == "head")
    hp["parent"] = None
    pos, nrm, col, two_ = texels([p for p in m.parts if p["name"] in ("head", "plume")], uv, W.K, img, None, None)
    hp["parent"] = "body"
    return view(pos, nrm, col, two_, 0.3, 0.06, 8.0, (130, 140), W.K, (pos.min(0) + pos.max(0)) / 2).convert("RGB")


def previews(d):
    d.mkdir(parents=True, exist_ok=True)
    for sec in SECTIONS:
        rs = [r for r in ROLES if r.place == sec]
        cols = min(len(rs), 6)
        cells, labels = [], []
        for k in range(0, len(rs), cols):
            for g in (0, 1):
                row = rs[k:k + cols]
                cells += [P.render(r, g, (i + g * 2) % SKINS, 2, 0, 0.65) for i, r in enumerate(row)]
                labels += [f"{r.id} {'mf'[g]}" for r in row]
                blank = cols - len(row)
                cells += [Image.new("RGB", cells[0].size, P.BG)] * blank
                labels += [""] * blank
        P.sheet(cells, labels, cols, d / f"section_{sec}.png", sec)
        P.sheet([face(r, g, n) for r in rs for g in (0, 1) for n in range(SKINS)], [f"{r.id} {'mf'[g]}{n}" for r in rs for g in (0, 1) for n in range(SKINS)],
                8, d / f"faces_{sec}.png", f"{sec} faces")
        # work strips: four moments of the loop from the side (hands, contact), the walk, the break
        cells, labels = [], []
        for r in rs:
            total = sum(f[0] for f in W.ALL[0][r.id][2])
            starts = [sum(f[0] for f in W.ALL[0][r.id][2][:k]) for k in range(len(W.ALL[0][r.id][2]))]
            ts = [starts[len(starts) * q // 4] for q in range(4)] if total else [0] * 4
            cells += [P.render(r, 0, 1, 2, t, 1.35 if q % 2 else 0.4, (200, 270)) for q, t in enumerate(ts)]
            cells += [P.render(r, 1, 2, 1, 0, -0.9, (200, 270)), P.render(r, 1, 3, 0, 0, 2.5, (200, 270))]
            labels += [f"{r.id} work", "side", "work", "side", "walk f", "break back"]
        for part in range((len(rs) + 3) // 4):
            P.sheet(cells[part * 24:(part + 1) * 24], labels[part * 24:(part + 1) * 24], 6, d / f"work_{sec}_{part + 1}.png", sec)


def main():
    P.prepare("CitizenRole.java")
    check_grips()
    check_reach()
    write_all()
    if "--preview" in sys.argv:
        previews(Path(sys.argv[sys.argv.index("--preview") + 1]))


if __name__ == "__main__":
    main()
