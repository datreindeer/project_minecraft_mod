"""The Barrow King (ritual.boss.BarrowKing, docs/ritual-circles-plan.md, Plains/Downs): boxes (client/ritual/boss/
BarrowKingGeometry.java), skin and glow layer (textures/entity/ritual/barrow_king*.png), the glowing grave slab of the
Call of the Mound, the spawn egg.

Look (the approved mockup): a gaunt dead king, lord of the Draugr. A bare skull with pale-green eyes deep in it under a
ring crown of tall spikes, bone and gold; the chest an open cage of ribs with the grave light in it; rotted burial
finery (gold collar, pauldrons and bracers gone green, a pale burial tabard with a gold border, a long dark cloak in
rags); bone arms and hands. One model with three extras the renderer shows by level: the barrow throne (I-III), the
sword of the barrow (III-V, its blade lit) and the skeletal horse in bone barding (IV). Glow: eyes, the crown's stone,
the heart in the ribs, the blade, the horse's eyes and heart, the slab's carving.

Facing -z, y down, feet at y 24, +x is his left. Run: python scripts/gen_barrow_king.py [--preview out.png]
"""
import math
import sys
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from types import SimpleNamespace

from box_paint import Model, h, java_method, lerp, lit, pack, paint, shade, write_java  # noqa: E402

ROOT = HERE.parent
A = ROOT / "src/main/resources/assets/mechanical"
TEX = A / "textures/entity/ritual"
SIZE, K = (256, 256), 2                                            # painted at k = 2: half-pixel boxes, finer detail
SLAB_SIZE = (64, 32)


def c(s):
    return tuple(int(s[i:i + 2], 16) for i in (0, 2, 4))


GLOW, PALE, GLOW_DIM = c("8dffb0"), c("d9ffe0"), c("3f9a64")
BONE, BONE_DARK, BONE_DEEP = c("b4b3a0"), c("6c6c5e"), c("3c3d36")    # cold grave bone, not ivory
GOLD, GOLD_LIGHT, GOLD_DARK, VERDIGRIS = c("947d38"), c("c0a957"), c("534a24"), c("3f7458")
CLOTH, CLOTH_DARK = c("6f7a68"), c("3d4639")
CLOAK, CLOAK_DARK, CLOAK_EDGE = c("34503f"), c("142019"), c("7f9c88")
LEG, LEATHER = c("444c3e"), c("2e261e")
STONE, STONE_DARK, CHALK, MOSS = c("444c52"), c("23282d"), c("cfd0c4"), c("3c5a3a")
DARK, HOLLOW = c("060908"), c("101813")
HOOF = c("1a1d1c")


def noise(q, salt, n=1):
    return h(q.tx // n, q.ty // n, salt)


def side(q):
    return q.face in ("front", "back", "left", "right")


FINE = {"spike_gold", "spike_bone", "heart", "rib", "blade", "cloak", "cloakside", "barding", "gold", "stone", "throneback", "pillar",
        "plinth", "skull"}


def coarse(q):
    """The texel seen a whole pixel at a time (k = 1 indices), for materials drawn pixel by pixel."""
    k = q.k
    return SimpleNamespace(**{**vars(q), "i": q.i // k, "j": q.j // k, "fw": max(1, q.fw // k), "fh": max(1, q.fh // k),
                              "tx": q.tx // k, "ty": q.ty // k, "k": 1})


def steps_u(q):
    """0 at a stepped spike's point, 1 at its root (key name~i~n, i = 0 the root step)."""
    _, i, n = q.key.split("~")
    i, n = int(i), int(n)
    return ((n - 1 - i) + (q.y - q.box[1]) / q.box[4]) / n


def colour(m, q):
    """(rgb or rgba or None, shines)"""
    if q.k > 1 and m not in FINE:
        q = coarse(q)
    last = q.fh - 1 - q.j
    if m == "skull":                                               # the face: deep sockets, the light in them, the nose gone
        if q.face == "front":                                      # 8 x 8 px, drawn in half pixels: x across from the middle, y down
            x, y = (q.i + .5) / q.k - 4, (q.j + .5) / q.k
            ax = abs(x)
            top = 2 + (.75 if ax < 1.25 else .35 if ax < 1.75 else 0)  # the sockets' upper edge drops to the nose: a scowl
            if top <= y < 5.25 and .5 <= ax < 3.5 and not (ax > 3 and y > 4.5):
                if 3.5 <= y < 4.5 and 1.5 <= ax < 2.5:
                    return (PALE if y < 4 and ax < 2 else GLOW), True  # a small burning point deep in each socket
                if 3 <= y < 5 and 1 <= ax < 3:
                    return GLOW_DIM, True                          # its light on the inside of the socket
                return DARK, False                                 # the sockets: deep, wide, black
            if 5.25 <= y < 6.75 and ax < .25 + (y - 5.25) * .4:
                return DARK, False                                 # the nose rotted away: a ragged hole
            if 2.5 <= y < 6.5 and abs(x - (-3 + .5 * (y - 2.5) + .3 * math.sin(y * 3))) < .3:
                return shade(BONE_DEEP, .7), False                 # a crack down from the brow
            if 5.25 <= y < 5.75 and 1 <= ax < 3.75:
                return shade(BONE, 1.1), False                     # the cheekbones standing out
            if 5.75 <= y < 7.5 and ax >= 2.5:
                return shade(BONE_DEEP, .95 - .05 * (y - 5.75)), False  # sunken cheeks
            if y >= 7.25:
                return shade(BONE_DARK, .7), False
            return lerp(BONE_DARK, BONE, .95 - .06 * y - .04 * ax), False
        if q.face == "bottom":
            return c("1a1210"), False
        col = lerp(BONE_DARK, BONE, .95 - .35 * q.j / q.fh + .06 * h(q.tx // 2, q.ty // 2, 3))
        if h(q.tx // 2, q.ty // 2, 5) > .95:
            col = shade(col, .55)                                  # cracks
        return col, False
    if m == "brow":
        return (shade(BONE_DARK, .5) if q.face == "bottom" else shade(BONE, .95 + .1 * noise(q, 7))), False
    if m == "teeth":                                               # long, uneven, some gone: each its own length
        if side(q):
            long = (3, 2, 3, 1, 3, 2)[q.i % 6] if q.face in ("front", "back") else 2
            if q.j >= long or q.face in ("front", "back") and q.i == 3 and q.j > 0:
                return None, False
            return shade(lerp(BONE_DARK, BONE, .75 - .2 * q.j), .9 + .2 * noise(q, 8)), False
        return shade(BONE_DARK, .7), False
    if m == "jaw":
        if q.face == "top":
            edge = q.i in (0, q.fw - 1) or q.j == q.fh - 1
            return (shade(BONE, .9 if q.i % 2 else .62) if edge else c("120a09")), False
        if q.face == "front" and q.j == 0:
            return (shade(BONE, 1.05) if q.i % 2 else DARK), False  # the lower teeth, gaps between
        return lerp(BONE_DEEP, BONE_DARK, .5 + .5 * noise(q, 9)), False
    if m == "hair":                                                # thin white wisps from under the crown
        if last < int(7 * h(q.i, 0, 11)) or q.i % 3 == 2 and q.j > 2:
            return None, False                                     # strands of uneven length, gaps between
        return shade(c("c9c9bc"), 1.05 - .45 * q.j / q.fh - .15 * h(q.i, 0, 13)), False
    if m == "crown":                                               # the band: worn gold, a green stone in front
        if q.face == "front" and q.i == (q.fw - 1) // 2:
            return (PALE if q.j == 0 else GLOW), True
        if q.face == "bottom":
            return GOLD_DARK, False
        col = GOLD_LIGHT if q.j == 0 and side(q) else GOLD
        if side(q) and q.j == q.fh - 1:
            col = GOLD_DARK
        if side(q) and q.i % 3 == 1 and q.j == 1:
            col = shade(GOLD_DARK, .9)                             # rivets
        if noise(q, 15) > .86:
            col = lerp(col, VERDIGRIS, .55)
        return shade(col, .9 + .2 * noise(q, 16)), False
    if m in ("spike_gold", "spike_bone"):                          # tapering: dark at the root, pale at the point
        base = GOLD if m == "spike_gold" else BONE
        u = steps_u(q)
        col = lerp(shade(base, 1.3), shade(base, .55), u)
        if q.face in ("left", "back"):
            col = shade(col, .82)
        if side(q) and q.i == 0:
            col = shade(col, 1.12)                                 # the lit edge
        if q.face == "top":
            col = shade(col, 1.15)
        return col, False
    if m == "hollow":
        return HOLLOW, False
    if m == "heart":                                               # the grave light in the cage: bright core, dimmer rim
        if q.face in ("top", "bottom"):
            return GLOW, True
        d = max(abs(q.i - (q.fw - 1) / 2) / (q.fw / 2), abs(q.j - (q.fh - 1) / 2) / (q.fh / 2))
        return (PALE if d < .45 else GLOW if d < .8 else GLOW_DIM), True
    if m == "rib":                                                 # a rib: pale on top, shadowed beneath, darker towards the spine
        if q.face == "bottom":
            return shade(BONE_DARK, .6), False
        col = lerp(BONE_DARK, BONE, .85 - .5 * (q.j + .5) / q.fh)
        if q.face == "top":
            col = shade(BONE, 1.08)
        return col, False
    if m == "ribcage":                                             # the open chest: a cage of ribs, the grave light in it
        if q.face == "front":
            i, j, mid = q.i, q.j, (q.fw - 1) / 2
            if i in (3, 4) and j in (4, 5):
                return (PALE if j == 4 else GLOW), True
            if i in (3, 4) and j in (3, 6):
                return GLOW_DIM, True
            if abs(i - mid) < .6 and j < 3:
                return shade(BONE, .8), False                      # the breastbone
            if j % 2 == 0 and j < 8 and abs(i - mid) > 1:
                return shade(BONE, 1.05 - .04 * j), False          # a rib
            if i in (0, q.fw - 1):
                return lerp(CLOTH_DARK, CLOTH, .5), False          # the robe still round the sides
            return HOLLOW, False
        if q.face == "bottom":
            return HOLLOW, False
        col = lerp(CLOTH_DARK, CLOTH, .45 + .35 * noise(q, 17))
        if q.face == "back" and q.i in (3, 4):
            col = shade(BONE_DARK, .9)                             # the spine through the rot
        if noise(q, 19, 2) > .85:
            col = shade(col, .6)
        return col, False
    if m == "collar":                                              # a gold gorget, scalloped and green with age
        if q.face == "front" and q.j == 1 and abs(q.i - (q.fw - 1) / 2) < 1.6:
            return (GOLD_LIGHT if q.i % 2 else GOLD), False
        col = GOLD_LIGHT if q.j == 0 else GOLD
        if side(q) and q.j == 1 and q.i % 2 == 0:
            col = GOLD_DARK
        if noise(q, 21) > .8:
            col = lerp(col, VERDIGRIS, .5)
        return shade(col, .9 + .2 * noise(q, 22)), False
    if m == "waist":                                               # cloth wound round the bare spine
        return shade(CLOTH_DARK, (1.15, .9, .7)[(q.j + q.i // 2) % 3] * (.9 + .2 * noise(q, 23))), False
    if m == "belt":
        if q.face == "front" and abs(q.i - (q.fw - 1) / 2) < 1:
            return GOLD_LIGHT, False
        return shade(LEATHER, .85 + .3 * noise(q, 24)), False
    if m in ("tabard", "skirt"):                                   # the burial tabard: pale, a gold border, a torn hem
        if side(q) and last < int(4 * h(q.i, 0, 25 + (m == "skirt"))) or noise(q, 26) > .97:
            return None, False
        base = CLOTH if m == "tabard" else CLOTH_DARK
        col = shade(base, .94 + .1 * noise(q, 27, 2))
        if q.i % 3 == 1:
            col = shade(col, .86)                                  # folds hanging straight down
        if m == "tabard" and (q.i in (0, q.fw - 1) or q.j == 0):
            col = shade(GOLD, .85 + .2 * noise(q, 28))
        if m == "tabard" and q.face == "front" and q.i == (q.fw - 1) // 2 + (q.j % 2) * (1 if q.fw % 2 == 0 else 0) and 1 < q.j < 7:
            col = shade(GOLD_DARK, 1.1)                            # a stitched line down the middle
        if last < 3 and noise(q, 29, 2) > .5:
            col = lerp(col, c("3a3426"), .4)                       # grave earth along the hem
        return col, False
    if m in ("cloak", "cloakside"):                                # dark green, in long rags, the grave light along the edges
        strip = q.i // 3
        ragged = int((16 if m == "cloak" else 12) * h(strip, 0, 31 + (m == "cloakside")) ** 1.5)
        if q.face in ("front", "back") and (last < ragged or h(q.i, q.j // 3, 32) > .992):
            return None, False
        t = q.j / max(1, q.fh - 1)
        col = lerp(CLOAK, CLOAK_DARK, .15 + t * .75)
        col = shade(col, .8 + .35 * (.5 + .5 * math.sin(q.i * .7)))     # the folds
        if last <= ragged and h(q.i, q.j, 30) > .35:
            return shade(GLOW_DIM, .75), True                      # a faint ghost-light where it frays
        return col, False
    if m == "cloakfold":
        return shade(lerp(CLOAK, CLOAK_EDGE, .25), .85 + .25 * noise(q, 34)), False
    if m == "sleeve":
        return shade(CLOTH_DARK, (1.1, .9, .65)[(q.j + q.i // 2) % 3] * (.9 + .2 * noise(q, 35))), False
    if m == "gold":                                                # pauldrons, bracers: gold gone green in the barrow
        if q.face == "bottom":
            return GOLD_DARK, False
        col = lerp(GOLD_LIGHT, GOLD, (q.j + .5) / q.fh) if side(q) else GOLD_LIGHT
        if side(q) and q.j == 0:
            col = shade(GOLD_LIGHT, 1.15)                          # the rolled edge, worn bright
        if side(q) and last == 0:
            col = GOLD_DARK
        if side(q) and q.j == 2 and q.i % 4 == 1:
            col = GOLD_DARK                                        # rivets
        if h(q.tx // 3, q.ty // 3, 37) > .78 and q.j > 1:
            col = lerp(col, VERDIGRIS, .5)
        return col, False
    if m == "bone":
        col = lerp(BONE_DARK, BONE, .9 - .45 * (q.j + .5) / q.fh + .1 * noise(q, 39)) if side(q) else lerp(BONE_DARK, BONE, .85)
        if side(q) and (q.j == 0 or last == 0) and q.fh > 2:
            col = shade(col, .78)                                  # the knuckle, the joint
        return col, False
    if m == "claw":
        return (shade(BONE_DARK, .7) if side(q) and last == 0 else lerp(BONE_DARK, BONE, .6)), False
    if m == "legwrap":                                             # dark cloth bound round the thigh bones
        col = shade(LEG, (1.15, .95, .7)[(q.j + q.i // 2) % 3] * (.9 + .2 * noise(q, 41)))
        if noise(q, 42, 2) > .88:
            col = shade(BONE_DARK, .9)                             # bone through a hole
        return col, False
    if m == "blade":                                               # the barrow blade: the grave light runs along it
        if q.face in ("top", "bottom"):
            return PALE, True
        if q.face in ("front", "back"):
            return GLOW, True
        mid = abs(q.j - (q.fh - 1) / 2) < q.fh / 4
        return (lerp(GLOW_DIM, GLOW, .6) if mid else PALE), True
    if m == "grip":
        return shade(LEATHER, (1.2, .75)[(q.i + q.j) % 2]), False
    if m in ("stone", "pillar", "plinth") or m == "throneback" and q.face != "front":
        if q.face == "bottom":
            return STONE_DARK, False
        row = q.j // 8
        col = lerp(STONE, STONE_DARK, .2 + .5 * (q.j % 8) / 8 + .25 * h(q.i // 10 + row, row, 45))
        if side(q) and (q.j % 8 == 7 or (q.i + row * 5) % 10 == 0):
            col = shade(STONE_DARK, .7)                            # the joints between the blocks
        if q.face == "top" or side(q) and q.j == 0:
            col = lerp(col, CHALK, .25)
        if h(q.tx // 2, q.ty // 2, 46) > .96:
            col = lerp(col, CHALK, .3)
        if h(q.tx // 3, q.ty // 3, 47) > .96 and q.face != "bottom":
            col = lerp(col, MOSS, .55)
        if m == "pillar" and q.face == "top":
            return GLOW_DIM, True
        return col, False
    if m == "throneback":                                          # the face of the throne: dark slate, a gilded crown, two runes lit
        x, y = (q.i + .5) / q.k - q.fw / q.k / 2, (q.j + .5) / q.k    # pixels from the middle, from the top
        col = lerp(shade(STONE_DARK, .8), STONE_DARK, .3 + .5 * y / (q.fh / q.k) + .1 * h(q.tx // 4, q.ty // 4, 45))
        if abs(y - (3.5 + abs(x) % 3)) < .5 and abs(x) < 6.5:
            return shade(GOLD_LIGHT if y < 4.5 else GOLD, .95), False   # the crown carved in, gilded
        if abs(y - 2.5) < .5 and abs(x) < 6.5:
            return GOLD_DARK, False
        for cx, rune in ((-3, "M"), (3, "N")):                     # the runes of the mound, cut deep and lit from inside
            u, v = x - cx, y - 9                                   # 4 wide, 7 high
            if -2 <= u < 2 and 0 <= v < 7:
                stem = abs(u + 1.75) < .3 or abs(u - 1.75) < .3
                if rune == "M":                                     # two stems, two strokes meeting in the middle
                    diag = v < 3.5 and (abs(u - (-1.75 + v * .5)) < .35 or abs(u - (1.75 - v * .5)) < .35)
                else:                                              # two stems, one stroke across
                    diag = abs(u - (-1.75 + v * .5)) < .35
                if stem or diag:
                    return (PALE if q.j % 4 == 0 else GLOW), True
        if (q.i // 3 + q.j // 5) % 9 == 0 and h(q.tx, q.ty, 49) > .5:
            col = shade(col, .7)                                   # hairline cracks
        return col, False
    if m == "skullknob":                                           # a small skull on each armrest
        if q.face == "front" and q.j == 1 and q.i in (0, 2):
            return GLOW, True
        if q.face == "front" and q.j == 2 and q.i == 1:
            return DARK, False
        return lerp(BONE_DARK, BONE, .6 + .3 * noise(q, 49)), False
    if m == "horsebody":                                           # the horse's barrel: ribs round a dark hollow, a dim light in it
        if q.face in ("left", "right"):
            if q.i % 3 == 1 and 0 < q.j < q.fh - 1:
                return shade(BONE, 1.05 - .05 * (q.j / q.fh)), False
            if q.j == 0:
                return BONE, False
            d = math.hypot(q.i - (q.fw - 1) / 2, (q.j - (q.fh - 1) / 2) * 2)
            if d < 3:
                return GLOW_DIM, True
            return HOLLOW, False
        if q.face == "top":
            return (BONE if abs(q.i - (q.fw - 1) / 2) < 1 else shade(BONE_DARK, .8)), False
        if q.face == "bottom":
            return (shade(BONE_DARK, .7) if q.j % 3 == 0 else HOLLOW), False
        return (shade(BONE, .9) if q.j % 2 == 0 else HOLLOW), False
    if m == "barding":                                             # bone-white plates, gold trim, a gold chevron
        if q.face == "bottom":
            return shade(BONE_DARK, .6), False
        edge = side(q) and (q.j == 0 or last == 0) or q.face == "top" and (q.j in (0, q.fh - 1))
        if edge:
            return shade(GOLD, .9 + .2 * noise(q, 51)), False
        if q.face in ("front", "back") and q.j == 2 + abs(q.i - (q.fw - 1) // 2) // 2:
            return GOLD_DARK, False
        col = lerp(BONE_DARK, BONE, .6 + .4 * noise(q, 52))
        if side(q) and q.j == 2 and q.i % 3 == 0:
            col = GOLD_DARK
        return col, False
    if m == "horseskull":
        front = q.face == "left" and q.i in (1, 2) or q.face == "right" and q.i in (q.fw - 3, q.fw - 2)
        if front and q.j == 1:
            return (PALE if q.i in (1, q.fw - 2) else GLOW), True  # the eyes, toward the front of the skull
        if front and q.j == 2:
            return DARK, False
        if q.face == "bottom":
            return c("1c1210"), False
        return lerp(BONE_DARK, BONE, .55 + .45 * noise(q, 53)), False
    if m == "muzzle":
        if q.face == "front" and q.j == 0 and q.i in (0, 2):
            return DARK, False                                     # the nostrils
        if q.face == "front" and q.j == 2:
            return (shade(BONE, 1.1) if q.i % 2 == 0 else DARK), False
        return lerp(BONE_DARK, BONE, .6 + .3 * noise(q, 54)), False
    if m == "hoof":
        return shade(HOOF, .9 + .3 * noise(q, 55)), False
    if m == "tailhair":
        if side(q) and last < int(7 * h(q.i, 0, 57)) or q.i % 2 and h(q.i, q.j // 2, 58) > .5:
            return None, False
        return shade(c("bdbdb0"), .7 + .35 * noise(q, 59)), False
    if m == "saddle":
        if side(q) and (q.j == 0 or last == 0):
            return GOLD, False
        return shade(LEATHER, .8 + .3 * noise(q, 61)), False
    if m == "slab":                                                # the grave slab of the Call: a ring and a cross cut in it, lit
        if q.face == "top":
            x, y = q.i - (q.fw - 1) / 2, q.j - (q.fh - 1) / 2
            d = math.hypot(x, y)
            if 4.6 < d < 5.8 or (abs(x) < .6 or abs(y) < .6) and d < 5.2:
                return (PALE if d < 1.5 else GLOW), True
            if q.i in (0, q.fw - 1) or q.j in (0, q.fh - 1):
                return GLOW_DIM, True
        col = lerp(STONE_DARK, STONE, .5 + .4 * noise(q, 63, 2))
        if noise(q, 64, 2) > .8:
            col = lerp(col, CHALK, .4)
        return col, False
    raise KeyError(m)


def skin(m, q):
    col, shines = colour(m, q)
    return col if col is None else shade(col, .3) if shines else lit(col, q)   # dark under the glow


def spike(P, B, name, parent, at, length, mat, rot=(0, 0, 0), big=False, mirror=False, key=None):
    """A tall tapering spike of four stacked steps, a thick root to a fine point (length: the old tip length; the
    whole spike is a root longer)."""
    P(name, parent, at, rot)
    k = key or name
    total = length + (3 if big else 2)
    w0 = 2.5 if big else 2
    y = 0
    for i, (wf, hf) in enumerate(((1, .3), (.7, .28), (.45, .24), (.2, .18))):
        w = max(.5, round(w0 * wf * 2) / 2)
        hh = max(.5, round(total * hf * 2) / 2) if i < 3 else max(.5, total + y)
        y -= hh
        B(name, mat, -w / 2, y, -w / 2, w, hh, w, mirror, key=f"{k}~{i}~4")


def king_model():
    M = Model("barrow_king", SIZE, K, skin)
    P, B, L = M.part, M.box, M.limb

    # ---- the king
    P("king", None, (0, 0, 0))
    P("body", "king", (0, 11, 0))
    B("body", "bone", -3, -1, -2, 6, 2, 4, key="pelvis")
    B("body", "waist", -2.5, -4, -1.5, 5, 3, 3)
    B("body", "belt", -3, -2, -2, 6, 1, 4)
    # the open chest: a spine, a breastbone, ribs curving round a hollow with the grave light in it
    B("body", "bone", -1, -13, 1, 2, 9, 1.5, key="spine")
    B("body", "bone", -.5, -12.5, -2.5, 1, 3, .5, key="sternum")
    B("body", "hollow", -3.5, -12.5, 1, 7, 8, 0)
    B("body", "heart", -1.5, -11, -1, 3, 3, 2)
    for i, (y, front) in enumerate(((-12, 2.5), (-10, 2.5), (-8, 2), (-6, 1))):
        for s in (-1, 1):
            B("body", "rib", -4 if s < 0 else 3, y, -2.5, 1, 1, 4, s > 0, key=f"rib_side{i}")
            B("body", "rib", -3 if s < 0 else 3 - front, y, -2.5, front, 1, .5, s > 0, key=f"rib_front{i}")
            B("body", "rib", -3 if s < 0 else 1, y, 1.5, 2, 1, .5, s > 0, key=f"rib_back{i}")
    B("body", "collar", -4.5, -14.5, -3, 9, 2, 6)
    B("body", "bone", -1, -15.5, -1.2, 2, 2, 2, key="neck")
    P("tabard", "body", (0, -1, -2.3), (-.05, 0, 0))
    B("tabard", "tabard", -3, 0, 0, 6, 12, 0)
    P("skirt_back", "body", (0, -1, 2.2), (.08, 0, 0))
    B("skirt_back", "skirt", -4, 0, 0, 8, 11, 0)
    for n, s in (("right", -1), ("left", 1)):
        P(f"skirt_{n}", "body", (s * 3.4, -1, 0), (0, 0, s * -.08))
        B(f"skirt_{n}", "skirt", 0, 0, -2, 0, 10, 4, s > 0, key="skirt_side")

    # head: the skull, the hanging jaw, the crown of spikes
    P("head", "body", (0, -14, -.8), (.08, 0, 0))                  # set low between the shoulders, a little bowed
    B("head", "skull", -4, -8, -3.5, 8, 8, 7)
    B("head", "brow", -4, -6, -4.5, 8, 1, 1)
    B("head", "brow", -4.5, -2.5, -4, 1.5, 1, 2, key="cheek")
    B("head", "brow", 3, -2.5, -4, 1.5, 1, 2, True, key="cheek")
    B("head", "teeth", -3, -.5, -4.2, 6, 3, 1)
    P("jaw", "head", (0, -.2, -.4), (.3, 0, 0))
    B("jaw", "jaw", -3, 0, -3.6, 6, 2, 4)
    P("hair", "head", (0, -7, 3.6), (.08, 0, 0))
    B("hair", "hair", -4, 0, 0, 8, 10, 0)
    B("head", "crown", -4.5, -9, -4.5, 9, 2, 9)
    P("crown", "head", (0, -9, 0))
    spike(P, B, "spike_front", "crown", (0, 0, -4), 9, "spike_bone", (.1, 0, 0))
    spike(P, B, "spike_back", "crown", (0, 0, 4), 10, "spike_bone", (-.12, 0, 0))
    for n, s in (("right", -1), ("left", 1)):
        spike(P, B, f"spike_{n}_side", "crown", (s * 4, 0, 0), 7, "spike_gold", (0, 0, s * .22), mirror=s > 0, key="spike_side")
        spike(P, B, f"spike_{n}_front", "crown", (s * 3.7, 0, -3.7), 5, "spike_bone", (.12, 0, s * .15), mirror=s > 0, key="spike_corner")
        spike(P, B, f"spike_{n}_back", "crown", (s * 3.7, 0, 3.7), 6, "spike_bone", (-.12, 0, s * .15), mirror=s > 0, key="spike_corner_b")
        spike(P, B, f"spike_{n}_fmid", "crown", (s * 2, 0, -4), 6.5, "spike_gold", (.12, 0, s * .06), mirror=s > 0, key="spike_mid")
        spike(P, B, f"spike_{n}_bmid", "crown", (s * 2, 0, 4), 5, "spike_gold", (-.12, 0, s * .06), mirror=s > 0, key="spike_mid_b")

    # arms: bone, a sleeve rag, layered gold pauldrons and a bracer, long fingers
    for n, s in (("right", -1), ("left", 1)):
        arm, fore, hand = f"{n}_arm", f"{n}_forearm", f"{n}_hand"
        P(arm, "body", (s * 5.5, -12.5, 0))
        L(arm, s, (-1, -1, -1, 2, 7, 2), (-1.5, -1, -1.5, 3, 3, 3), (-4, -3.5, -3, 6, 2, 6), (-4.5, -2, -2.75, 5, 1.5, 5.5),
          (-4.5, -.5, -2.5, 4, 1.5, 5), mat=["bone", "sleeve", "gold", "gold", "gold"])
        spike(P, B, f"{n}_pauldron_spike", arm, (s * 1.5, -3.5, 0), 4, "spike_gold", (0, 0, s * .45), mirror=s > 0, key="pauldron_spike")
        spike(P, B, f"{n}_pauldron_spike2", arm, (s * 3.2, -3, -1.5), 2.5, "spike_bone", (-.2, 0, s * .8), mirror=s > 0, key="pauldron_spike2")
        P(fore, arm, (0, 6, 0), (-.15, 0, 0))
        L(fore, s, (-1, 0, -1, 2, 6, 2), (-1.5, 2, -1.5, 3, 2.5, 3), (-1.25, -.5, -1.25, 2.5, 1, 2.5), mat=["bone", "gold", "bone"])
        P(hand, fore, (0, 6, 0))
        L(hand, s, (-1.5, -.5, -1, 3, 2, 2), mat="bone")
        for i, (x, r) in enumerate(((-1.4, -.1), (-.4, 0), (.6, .1))):
            P(f"{n}_finger{i}", hand, (-s * x, 1.2, -.3), (-.2, 0, r * s * -1))
            L(f"{n}_finger{i}", s, (-.5, 0, -.5, 1, 4, 1), mat="claw")

    # the sword of the barrow, in the right hand, angled away from the body
    P("sword", "right_hand", (0, 1, -.2), (.35, .35, 0))
    B("sword", "grip", -.5, -.5, -1, 1, 1, 4)
    B("sword", "gold", -1, -1, 3, 2, 2, 1, key="pommel")
    B("sword", "gold", -3, -1, -2, 6, 2, 1, key="guard")
    B("sword", "gold", -1, -1.5, -2.5, 2, 3, .5, key="guard_boss")
    B("sword", "blade", -.5, -1, -17, 1, 2, 15)
    B("sword", "blade", -.5, -.5, -19, 1, 1, 2, key="blade_tip")

    # legs: thigh bones bound in dark cloth, bare shins with a gold greave band, bone feet with claws
    for n, s in (("right", -1), ("left", 1)):
        leg, shin, foot = f"{n}_leg", f"{n}_shin", f"{n}_foot"
        P(leg, "king", (s * 2, 11, 0))
        L(leg, s, (-1.5, -.5, -1.5, 3, 4, 3), (-1.25, 3.5, -1.25, 2.5, 3, 2.5), mat="legwrap")
        P(shin, leg, (0, 6, 0))
        L(shin, s, (-1, 0, -1, 2, 6, 2), (-1.5, 0, -1.5, 3, 2, 3), (-1.25, -.5, -1.75, 2.5, 1.5, 1), mat=["bone", "gold", "bone"])
        P(foot, shin, (0, 6, 0))
        L(foot, s, (-1.5, 0, -3, 3, 1, 4.5), (-1.5, .5, -4.5, .5, .5, 1.5), (-.5, .5, -4.5, .5, .5, 1.5), (.5, .5, -4.5, .5, .5, 1.5),
          mat=["bone", "claw", "claw", "claw"])

    # the burial cloak, flaring out in rags at the sides
    P("cloak", "body", (0, -14, 3), (.1, 0, 0))
    B("cloak", "cloakfold", -7, -1, -1, 14, 2, 2)
    B("cloak", "cloak", -7, 0, 0, 14, 24, 0)
    for n, s in (("right", -1), ("left", 1)):
        P(f"cloak_{n}", "cloak", (s * 6, .5, .25), (.04, 0, s * -.2))
        B(f"cloak_{n}", "cloakside", -2.5, 0, 0, 5, 22, 0, s > 0, key="cloak_side")

    # ---- the barrow throne: a stepped plinth, a tall back rising to a point, pillars at its shoulders
    P("throne", None, (0, 24, 0))
    B("throne", "plinth", -10, -2, -10, 20, 2, 18)
    B("throne", "plinth", -8.5, -3.5, -8.5, 17, 1.5, 15.5, key="plinth2")
    B("throne", "stone", -7, -9, -7, 14, 5.5, 12, key="seat")
    B("throne", "throneback", -8, -34, 4, 16, 30, 3)
    B("throne", "stone", -6, -39, 4.5, 12, 5, 2.5, key="back_step")
    B("throne", "stone", -3, -42, 5, 6, 3, 2, key="back_peak")
    for n, s in (("right", -1), ("left", 1)):
        B("throne", "stone", -9 if s < 0 else 6, -14, -6, 3, 5, 10, s > 0, key="armrest")
        B("throne", "skullknob", -9 if s < 0 else 6, -16, -7, 3, 3, 3, s > 0, key="knob")
        B("throne", "pillar", -11 if s < 0 else 8, -36, 3.5, 3, 34, 4, s > 0, key="pillar")
    spike(P, B, "throne_spike", "throne", (0, -42, 6), 9, "spike_gold", big=True)
    for n, s in (("right", -1), ("left", 1)):
        spike(P, B, f"throne_spike_{n}", "throne", (s * 9.5, -36, 5.5), 6, "spike_bone", (0, 0, s * .12), big=True, mirror=s > 0, key="throne_spike_side")
        spike(P, B, f"throne_spike_{n}2", "throne", (s * 4.5, -39, 5.75), 4, "spike_gold", (0, 0, s * .1), mirror=s > 0, key="throne_spike_mid")

    # ---- the skeletal horse, in bone barding
    P("horse", None, (0, 24, 0))
    B("horse", "horsebody", -4, -20, -9, 8, 8, 19)
    B("horse", "barding", -4.5, -21, -10, 9, 6, 6, key="barding_chest")
    B("horse", "barding", -4.5, -21, 4, 9, 6, 7, key="barding_haunch")
    B("horse", "saddle", -4.5, -21.5, -4, 9, 1, 8)
    B("horse", "bone", -1, -22, -9, 2, 1.5, 19, key="horse_spine")
    P("horse_neck", "horse", (0, -18, -8), (.6, 0, 0))
    B("horse_neck", "bone", -1.5, -10, -2, 3, 11, 3, key="horse_neck")
    B("horse_neck", "barding", -2, -9, -2.5, 4, 5, 4, key="crinet")
    P("horse_head", "horse_neck", (0, -9.5, -.5), (-.15, 0, 0))
    B("horse_head", "horseskull", -2, -3, -7, 4, 4, 8)
    B("horse_head", "muzzle", -1.5, -2, -10, 3, 3, 3)
    P("horse_jaw", "horse_head", (0, 1, -1), (.15, 0, 0))
    B("horse_jaw", "bone", -1.5, 0, -8, 3, 1, 8, key="horse_jaw")
    for n, s in (("right", -1), ("left", 1)):
        spike(P, B, f"horse_horn_{n}", "horse_head", (s * 1.5, -3, 0), 3, "spike_bone", (-.5, 0, s * .3), mirror=s > 0, key="horse_horn")
    for n, s in (("right", -1), ("left", 1)):
        for end, z in (("front", -6.5), ("back", 7)):
            up, low = f"horse_{n}_{end}_leg", f"horse_{n}_{end}_shin"
            P(up, "horse", (s * 2.6, -13, z))
            L(up, s, (-1, -.5, -1, 2, 7, 2), mat="bone")
            P(low, up, (0, 6.5, 0))
            L(low, s, (-.5, 0, -.5, 1, 5, 1), (-1, 5, -1.5, 2, 1, 3), mat=["bone", "hoof"])
    P("horse_tail", "horse", (0, -19, 10), (.75, 0, 0))
    B("horse_tail", "bone", -.5, 0, -.5, 1, 6, 1, key="tailbone")
    B("horse_tail", "tailhair", -1.5, 1, .6, 3, 10, 0)
    return M


def slab_model():
    M = Model("grave_slab", SLAB_SIZE, 1, skin)
    M.part("slab", None, (0, 24, 0))
    M.box("slab", "slab", -8, -2, -8, 16, 2, 16)
    return M


def egg():
    """A spawn egg: the bone-and-gold of his crown over the cloak's dark green, the grave light in spots."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            dx, dy = (x - 7.5) / 5.6, (y - 8.6) / 7.2
            if dx * dx + dy * dy > 1:
                continue
            t = .5 - .5 * (dx * .6 + dy * .8)
            col = lerp(CLOAK_DARK, lerp(CLOAK, CLOAK_EDGE, .3), t)
            if h(x, y, 71) > .8:
                col = lerp(BONE_DARK, BONE, t)
            if h(x, y, 72) > .93:
                col = GLOW
            if dx * dx + dy * dy > .78:
                col = shade(col, .55)
            im.putpixel((x, y), (*col, 255))
    for x, y in ((5, 3), (7, 2), (9, 3), (6, 4), (8, 4)):           # the crown on top
        im.putpixel((x, y), (*GOLD_LIGHT, 255))
    return im


def main():
    TEX.mkdir(parents=True, exist_ok=True)
    out = []
    for M, name, size in ((king_model(), "barrow_king", SIZE), (slab_model(), "barrow_king_slab", SLAB_SIZE)):
        k = M.k
        uv = pack(M.parts, *size)
        sk = paint(M.parts, uv, size, k)
        M.colour = lambda m, q: (lambda r: r[0] if r[1] else None)(colour(m, q))
        gl = paint(M.parts, uv, size, k)
        sk.save(TEX / f"{name}.png")
        gl.save(TEX / f"{name}_glow.png")
        out.append((M, uv, sk, gl, size))
    (A / "textures/item").mkdir(parents=True, exist_ok=True)
    egg().save(A / "textures/item/barrow_king_spawn_egg.png")
    write_java(ROOT / "src/main/java/com/mechanical/client/ritual/boss/BarrowKingGeometry.java", "com.mechanical.client.ritual.boss",
               "BarrowKingGeometry", "scripts/gen_barrow_king.py",
               [java_method("king", out[0][0].parts, out[0][1], SIZE), java_method("slab", out[1][0].parts, out[1][1], SLAB_SIZE)])
    if "--preview" in sys.argv:
        from model_preview import preview
        path = sys.argv[sys.argv.index("--preview") + 1]
        M, uv, sk, gl, size = out[0]
        both = Image.alpha_composite(sk, gl)
        rows = []
        for title, pose, hide in poses():
            parts = [p for p in M.parts if not any(_under(M.parts, p, x) for x in hide)]
            rows.append(preview(parts, uv, size, both, gl, path, pose, title=title, cell=(300, 380)))
        sheet = Image.new("RGB", (rows[0].width, sum(r.height for r in rows)))
        for i, r in enumerate(rows):
            sheet.paste(r, (0, i * r.height))
        sheet.save(path)
    print("barrow king ok")


def _under(parts, p, root):
    by = {q["name"]: q for q in parts}
    while p is not None:
        if p["name"] == root:
            return True
        p = by.get(p["parent"]) if p["parent"] else None
    return False


def poses():
    """Seated (I-II), standing with the sword (III, V), mounted (IV): the poses BarrowKingClient sets up, roughly."""
    seated = {"king": ((0, 3, 1.5), (0, 0, 0)), "right_leg": ((0, 0, 0), (-1.5, 0, .08)), "left_leg": ((0, 0, 0), (-1.5, 0, -.08)),
              "right_shin": ((0, 0, 0), (1.5, 0, 0)), "left_shin": ((0, 0, 0), (1.5, 0, 0)),
              "right_arm": ((0, 0, 0), (-.5, 0, .1)), "left_arm": ((0, 0, 0), (-.5, 0, -.1)),
              "right_forearm": ((0, 0, 0), (-.7, 0, 0)), "left_forearm": ((0, 0, 0), (-.7, 0, 0)),
              "head": ((0, 0, 0), (.15, 0, 0)), "cloak": ((0, 0, 0), (.2, 0, 0))}
    standing = {"right_arm": ((0, 0, 0), (-.35, 0, .12)), "right_forearm": ((0, 0, 0), (-.5, 0, 0)), "left_arm": ((0, 0, 0), (0, 0, -.1))}
    mounted = {"king": ((0, -9.5, -.5), (0, 0, 0)), "right_leg": ((0, 0, 0), (-1.0, 0, .55)), "left_leg": ((0, 0, 0), (-1.0, 0, -.55)),
               "right_shin": ((0, 0, 0), (1.1, 0, 0)), "left_shin": ((0, 0, 0), (1.1, 0, 0)),
               "right_arm": ((0, 0, 0), (-.9, 0, .1)), "right_forearm": ((0, 0, 0), (-.4, 0, 0)),
               "left_arm": ((0, 0, 0), (-.4, 0, -.1)), "left_forearm": ((0, 0, 0), (-.6, 0, 0))}
    return [("I-II seated", seated, ("horse", "sword")), ("III/V standing", standing, ("horse", "throne")),
            ("IV mounted", mounted, ("throne",))]


if __name__ == "__main__":
    main()
