"""The Mother Phantom (hostile.MotherPhantom, docs/hostile-mobs-plan.md): model geometry (Java), skin and glow layer, her fang
(projectile, item, Fang Spear), spawn egg, biome tag, recipe, tags and lang.

Look: the phantom grown old. Night-blue hide paling to the belly, a horned skull-mask of bare bone with the phantom's green
eyes, long fangs, ribs showing at the flanks, a torn fin down the back, and wings of three joints whose skin hangs in
scallops between finger bones, lit along the veins. Glow: eyes, throat, the veins of the wings.

Needs the merged Minecraft jar (vanilla Phantom egg). Run: python scripts/gen_mother_phantom.py [--preview out.png]
Order: before gen_block_items / gen_advancements; after gen_iron_age (spears tag).
"""
import glob
import io
import json
import math
import sys
import zipfile
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from box_paint import paint          # noqa: E402
from critter_paint import pack       # noqa: E402

ROOT = HERE.parent
A = ROOT / "src/main/resources/assets/mechanical"
D = ROOT / "src/main/resources/data"
M = "mechanical:"
SIZE = (256, 128)

HIDE = ["161a3c", "1f2654", "2b356e", "3a4788", "4d5da2", "6a7cbb", "8f9fd0"]
SKIN = ["1a1440", "251c58", "332873", "43368c", "5648a4", "6f62ba"]      # wing skin: the same blue leaning to violet
BONE = ["4c4658", "7a7280", "a89f9c", "cfc7b4", "ece6cf", "fbf8e8"]
GREEN = ["1c4a2a", "2f8a3c", "66d84a", "b4ff66", "f2ffd0"]


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def noise(*v):
    """0..1, the same for the same whole coordinates, without visible rows."""
    n = 0x9e3779b9
    for a in v:
        n = ((n ^ (int(math.floor(a)) & 0xffffffff)) * 0x01000193) & 0xffffffff
        n ^= n >> 15
        n = (n * 0x85ebca6b) & 0xffffffff
        n ^= n >> 13
    return (n & 1023) / 1023


def ramp(r, t):
    return rgb(r[max(0, min(len(r) - 1, int(t * len(r))))])


# ---------------------------------------------------------------- materials (q: box_paint's texel)
def hide(q):
    """Lit from above: a light back with knobs down the dark spine and pale bars to both sides, darker flanks, a pale belly."""
    t = {"top": .66, "bottom": .7}.get(q.face, .56 - .07 * q.j)
    t += (noise(q.X, q.Y, q.Z) - .5) * .1
    if q.face == "top":
        x, along = abs(q.X), int(math.floor(q.Z)) % 4
        if x < 1:
            t = .78 if along == 0 else .16
        elif along == int(x) % 4 and x > 1.5:
            t += .16
        elif along == (int(x) + 1) % 4 and x > 1.5:
            t -= .12
    return ramp(HIDE, t)


def chest(q):
    rib = int(math.floor(q.z - q.box[2])) % 3
    if q.face in ("left", "right") and 1 <= q.j <= 5 and q.z > q.box[2] + 1:
        if rib == 1:
            return ramp(BONE, .66 - .08 * q.j)                    # ribs through the hide, each with its shadow
        if rib == 2:
            return ramp(HIDE, .1)
    if q.face == "bottom":
        if abs(q.X) < 1:
            return ramp(BONE, .6)
        if rib == 1 and abs(q.X) < 4:
            return ramp(BONE, .42)
    return hide(q)


def bone(q):
    t = {"top": .86, "bottom": .4, "front": .74, "back": .4}.get(q.face, .66)
    return ramp(BONE, t + (noise(q.x, q.y, q.z, 5) - .5) * .22)


def horn(q):
    """Dark at the root, pale at the tip (z runs to the tip)."""
    u = (q.z - q.box[2]) / q.box[5]
    return ramp(BONE, .12 + .5 * u + (.12 if q.face == "top" else 0) + (noise(q.z, 9) - .5) * .12)


def thumb(q):
    return ramp(BONE, .3 + .1 * (q.box[2] + q.box[5] - q.z) + (.1 if q.face == "top" else 0))


def thumb_tip(q):
    return ramp(BONE, .62 + .12 * (q.box[2] + q.box[5] - q.z))


def horn_tip(q):
    u = (q.z - q.box[2]) / q.box[5]
    return ramp(BONE, .6 + .38 * u)


def skull(q):
    """The mask: bone brow and cheeks, deep sockets with burning eyes, hide behind."""
    x, y, z = abs(q.x), q.y - q.box[1], q.z - q.box[2]          # y down from the crown, z back from the brow
    if q.face == "front" and 1 <= y < 3 and 2 <= x < 4:
        return rgb(GREEN[3] if x < 3 else GREEN[2])
    if q.face in ("left", "right") and 1 <= y < 3 and z < 3:
        return rgb(GREEN[3]) if z < 1 else rgb(GREEN[2]) if z < 2 and y < 2 else rgb("0c0a1c")
    if q.face == "front" and (1 <= y < 3 and x >= 1.0):
        return rgb("0c0a1c")
    if q.face == "bottom":
        return rgb("2a0f38") if x < 3 else ramp(BONE, .4)
    edge = 5 + (1.5 if noise(q.x, q.y, 2) > .5 else 0) - .5 * y
    if z < edge:
        if q.face == "top" and (x < .6 or abs(z - 2 - x * .5) < .5):
            return ramp(BONE, .3)                                 # the cracked brow
        return bone(q)
    return hide(q)


def snout(q):
    if q.face == "front":
        if q.key == "nose" and 1 <= abs(q.x) < 2 and q.j == 0:
            return rgb("0c0a1c")                                  # nostrils
        return ramp(BONE, .72 - .16 * q.j)
    if q.face == "bottom":
        return rgb("2a0f38") if abs(q.x) < 2 else ramp(BONE, .45)
    if q.face == "top":
        return ramp(BONE, .95 if abs(q.x) < 1 else .78 - .1 * (int(q.z) % 2))     # a ridge down the nose
    return ramp(BONE, .7 if q.j == 0 else .34)                    # the gum line


def teeth(q):
    """A row of points along the jaw (z along it); the upper row hangs, the lower stands."""
    i = int(math.floor(q.z - q.box[2]))
    down = q.j if q.key == "upperrow" else q.box[4] - 1 - q.j
    return ramp(BONE, .9 - .2 * down) if i % 2 == 0 or down == 0 and i % 4 == 1 else None


def jaw(q):
    if q.face == "top":
        deep = min(1, max(0, (q.z + 11) / 10))                    # the glow comes from down the throat
        if abs(q.x) < 3 and not (q.key == "chin" and q.z < q.box[2] + 1):       # a lip of bone in front
            return rgb(GREEN[3 if deep > .85 else 2 if deep > .6 else 1 if deep > .3 else 0])
        return ramp(BONE, .55)
    if q.face == "front" or q.face in ("left", "right") and q.j == 0:
        return ramp(BONE, .55 + (noise(q.x, q.z) - .5) * .2)
    return hide(q)


def tongue(q):
    return rgb({"top": "7a3a9c", "bottom": "3a1650"}.get(q.face, "5a2678")) if abs(q.x) >= .5 or q.face != "top" else rgb("4a1c66")


def brow(q):
    return ramp(BONE, {"top": .95, "bottom": .12}.get(q.face, .62))


def muscle(q):
    """Strands over the shoulder, running out along the arm."""
    t = {"top": .74, "bottom": .5, "front": .6}.get(q.face, .42)
    return ramp(HIDE, t - (.18 if int(math.floor(q.z + q.y + 20)) % 2 else 0) - .02 * abs(q.x))


def tooth(q):
    u = (q.y - q.box[1]) / q.box[4]
    return ramp(BONE, .55 + .42 * u)


def low_tooth(q):
    u = 1 - (q.y - q.box[1]) / q.box[4]
    return ramp(BONE, .5 + .4 * u)


def fin(q):
    """The fin down the spine: rays, and skin sagging between them, lower towards the tail (z along it, y up)."""
    up, z = q.box[1] + q.box[4] - q.y, q.z - q.box[2]
    u = (z % 4) / 4
    top = q.box[4] - 1.3 * math.sin(math.pi * u) - max(0, z - q.box[5] * .5) * .28
    if up > max(1, top):
        return None
    if u < .25:
        return ramp(HIDE, .5 + .08 * up)
    return ramp(SKIN, .8 if up > top - 1 else .3 + .06 * up)


# the wing in its own plane: X out from the shoulder (0-45), Z back from the leading edge; three sheets make it up
FINGERS = [((13.5, 1), (12, 19)), ((13.5, 1), (23, 18.5)), ((31.5, 1), (32, 18)), ((31.5, 1), (38.5, 13.5)), ((31.5, 1), (44.5, 4))]
TRAIL = [(-5, 14)] + [b for _, b in FINGERS]


def trailing(x):
    """How far back the skin reaches at x: scallops hanging between the finger tips."""
    for (x0, z0), (x1, z1) in zip(TRAIL, TRAIL[1:]):
        if x0 <= x <= x1:
            u = (x - x0) / (x1 - x0)
            return z0 + (z1 - z0) * u - math.sin(u * math.pi) * (1.2 + .16 * (x1 - x0))
    return 2


def seg(p, a, b):
    (px, pz), (ax, az), (bx, bz) = p, a, b
    u = max(0, min(1, ((px - ax) * (bx - ax) + (pz - az) * (bz - az)) / ((bx - ax) ** 2 + (bz - az) ** 2)))
    return math.hypot(px - ax - u * (bx - ax), pz - az - u * (bz - az)), u


HOLES = [(18.3, 12.5, 1.1), (27, 12.0, .9), (35.2, 9, .8)]


def vein(x, z):
    """0..1: how near a vein: thin branches off the fingers."""
    best = 0
    for i, (a, b) in enumerate(FINGERS):
        for u0, side in ((.4, 1), (.6, -1)):
            rx, rz = a[0] + (b[0] - a[0]) * u0, a[1] + (b[1] - a[1]) * u0
            d, u = seg((x, z), (rx, rz), (rx + side * 4.5, rz + 3.2))
            if d < .55:
                best = max(best, 1 - u * .7)
    return best


def wing(x_off):
    def mat(q):
        x, z = x_off + q.x, q.z
        edge = trailing(x)
        near, u = min((seg((x, z), a, b) for a, b in FINGERS), key=lambda s: s[0])
        if z > edge + (.6 if near < .8 else 0) or any(math.hypot(x - hx, z - hz) < r for hx, hz, r in HOLES):
            return None
        if near < .62:
            return ramp(HIDE, .84 - .34 * u)                     # finger bones under the skin
        if near < 1.5 and near == seg((x, z), *min(FINGERS, key=lambda f: seg((x, z), *f)[0]))[0] and x > min(FINGERS, key=lambda f: seg((x, z), *f)[0])[1][0] - 2 + z * .1:
            return ramp(SKIN, .16)                               # and the shadow on their far side
        if vein(x, z) > 0:
            return rgb("3f6f8e")
        t = .95 - .62 * z / 19 + (noise(x / 2, z / 3) - .5) * .08
        if edge - z < 1.2:
            t = .06                                              # the dark torn hem
        return ramp(SKIN, t)
    mat.x_off = x_off
    return mat


def arm(q):
    t = {"top": .84, "bottom": .42, "front": .64}.get(q.face, .4)
    t += .1 if q.face == "front" and q.j == 0 else 0
    return ramp(HIDE, t - .12 * (int(math.floor(q.x / 3)) % 2) + (noise(q.x, q.y, q.z) - .5) * .06)


def tail_fan(q):
    """A split fan: two lobes on rays, notched in the middle."""
    z, x = q.z - q.box[2], abs(q.x)
    if x > 1.2 + z * .5 or z > 11.5 - abs(x - 4) * 1.1 or (x < 1 and z > 5):
        return None
    ray = min(abs(x - z * k) for k in (.12, .38)) < .5
    return ramp(HIDE, .65) if ray else ramp(SKIN, .7 - .05 * z)


# ---------------------------------------------------------------- the model (pixels, y down, facing -z; drawn 1.4 times as big)
def part(name, parent, pivot, rot, *cubes):
    return {"name": name, "parent": parent, "pivot": list(pivot), "rot": list(rot),
            "cubes": [{"key": k, "box": list(b), "mirror": m, "mat": mat} for k, b, mat, m in cubes]}


def model():
    P = [
        part("body", None, (0, 16.5, 0), (0, 0, 0), ("chest", (-5, -3.5, -9, 10, 7, 10), chest, False)),
        part("hip", "body", (0, 0, 1), (-.06, 0, 0), ("hip", (-4, -3, 0, 8, 6, 8), hide, False)),
        part("fin", "body", (0, -3.5, -8), (0, 0, 0), ("fin", (0, -5, 0, 0, 5, 18), fin, False)),
        part("neck", "body", (0, -.5, -8.5), (.12, 0, 0), ("neck", (-3, -2.5, -6, 6, 5, 7), hide, False),
             ("neckfin", (0, -5.5, -5, 0, 3, 5), fin, False)),
        part("head", "neck", (0, -.5, -5.5), (.1, 0, 0), ("skull", (-5, -3.5, -8, 10, 5, 8), skull, False),
             ("snout", (-3, -.5, -12, 6, 2, 4), snout, False),
             ("nose", (-2, -.5, -14, 4, 2, 2), snout, False)),
        part("jaw", "head", (0, 1.5, -1), (.18, 0, 0), ("jaw", (-4, 0, -7, 8, 2, 7), jaw, False),
             ("chin", (-2.5, 0, -12, 5, 1, 5), jaw, False), ("tongue", (-1.5, -.7, -9, 3, 1, 7), tongue, False)),
        part("tail1", "hip", (0, -1.2, 7.5), (-.08, 0, 0), ("tail1", (-2.5, -1.5, 0, 5, 4, 8), hide, False)),
        part("tail2", "tail1", (0, .2, 7.5), (-.06, 0, 0), ("tail2", (-1.5, -1, 0, 3, 3, 9), hide, False)),
        part("tail3", "tail2", (0, .2, 8.5), (-.04, 0, 0), ("tail3", (-1, -.5, 0, 2, 2, 8), hide, False),
             ("fan", (-7, .5, 3, 14, 0, 12), tail_fan, False)),
    ]
    for s, n in ((1, "left"), (-1, "right")):
        m = s < 0

        def box(x, y, z, w, h, d, s=s):
            return (x if s > 0 else -x - w, y, z, w, h, d)

        P += [
            part(n + "_horn", "head", (s * 4, -2.8, -2.5), (.45, s * .42, 0), ("horn", (-1, -1, 0, 2, 2, 7), horn, m)),
            part(n + "_horn_tip", n + "_horn", (0, 0, 6.5), (-.5, s * -.3, 0), ("horntip", (-.5, -.5, 0, 1, 1, 6), horn_tip, m)),
            part(n + "_spur", "head", (s * 4.6, .4, -3), (.1, s * .6, 0), ("spur", (-.5, -.5, 0, 1, 1, 5), horn_tip, m)),
            part(n + "_brow", "head", (s * 2.9, -2.6, -8), (.1, 0, s * -.28), ("brow", (-2.5, -.5, -1, 5, 1, 3), brow, m)),
            part(n + "_fang", "head", (s * 2.4, 1, -12.3), (-.3, 0, s * -.1), ("fang", (-.5, 0, -.5, 1, 4, 1), tooth, m)),
            part(n + "_fang_tip", n + "_fang", (0, 3.6, 0), (.5, 0, 0), ("fangtip", (-.5, 0, -.5, 1, 3, 1), tooth, m)),
            part(n + "_row", "head", (s * 2.9, 1.4, -11.5), (0, 0, 0), ("upperrow", (0, 0, 0, 0, 2, 9), teeth, m)),
            part(n + "_low_row", "jaw", (s * 2.4, .1, -11), (0, 0, 0), ("lowerrow", (0, -2, 0, 0, 2, 9), teeth, m)),
            part(n + "_low_tooth", "jaw", (s * 1.8, .2, -11.4), (.2, 0, 0), ("lowtooth", (-.5, -3, -.5, 1, 3, 1), low_tooth, m)),
            part(n + "_wing", "body", (s * 4.5, -2.5, -7), (0, s * .2, s * -.1), ("arm", box(0, -1, -1, 14, 3, 3), arm, m),
                 ("shoulder", box(-1, -1.5, -2, 7, 4, 5), muscle, m),
                 ("inner", box(-4, .5, 0, 18, 0, 20), wing(0), m)),
            part(n + "_wing_mid", n + "_wing", (s * 14, 0, 0), (0, s * -.34, s * .06), ("fore", box(0, -.5, -1, 18, 2, 2), arm, m),
                 ("middle", box(0, .3, 0, 18, 0, 20), wing(14), m)),
            part(n + "_claw", n + "_wing_mid", (s * 17, 0, -1), (.35, s * -.25, 0), ("claw", (-.5, -.5, -3, 1, 1, 3), thumb, m)),
            part(n + "_claw_tip", n + "_claw", (0, 0, -2.6), (.75, 0, 0), ("clawtip", (-.5, -.5, -3, 1, 1, 3), thumb_tip, m)),
            part(n + "_wing_tip", n + "_wing_mid", (s * 18, 0, 0), (0, s * -.3, s * .06), ("tipbone", box(0, 0, -.5, 13, 1, 1), arm, m),
                 ("outer", box(0, .1, 0, 13, 0, 18), wing(32), m)),
            part(n + "_leg", "hip", (s * 2.6, 2.2, 4), (-.35, s * .12, 0), ("leg", (-1, 0, 0, 2, 2, 6), hide, m),
                 ("claws", (-1.5, 1, 6, 3, 1, 3), bone, m)),
        ]
    return P


def for_paint(parts):
    """The painter reads local coordinates of the unmirrored (left) box: paint left and middle parts only."""
    return [p for p in parts if not p["name"].startswith("right_")]


def glow_of(parts, uv, skin):
    """Full-bright texels: eyes, throat, wing veins."""
    def lit(mat, key):
        def g(q):
            c = mat(q)
            if c is None:
                return None
            if tuple(c[:3]) in (rgb(GREEN[2]), rgb(GREEN[3])):
                return c
            if key in ("jaw", "chin") and q.face == "top" and abs(q.x) < 3 and not (key == "chin" and q.z < q.box[2] + 1):
                return c if tuple(c[:3]) != rgb(GREEN[0]) else tuple(v // 2 for v in c[:3])
            if key in ("skull", "snout") and q.face == "bottom" and abs(q.x) < 2:
                return rgb(GREEN[0])
            if key in ("inner", "middle", "outer"):
                v = vein(mat.x_off + q.x, q.z)
                if v > 0 and tuple(c[:3]) == rgb("3f6f8e"):
                    return tuple(int(a * v) for a in (40, 120, 96))
            return None
        return g
    copy = [{**p, "cubes": [{**c, "mat": lit(c["mat"], c["key"])} for c in p["cubes"]]} for p in parts]
    return paint(copy, uv, SIZE)


def java(parts, uv):
    """client/hostile/MotherPhantomGeometry.java: the same boxes as code."""
    f = lambda v: f"{round(v, 4):g}F" if round(v, 4) != int(round(v, 4)) else str(int(round(v, 4)))
    out = ["package com.mechanical.client.hostile;", "",
           "import net.minecraft.client.model.geom.PartPose;", "import net.minecraft.client.model.geom.builders.CubeListBuilder;",
           "import net.minecraft.client.model.geom.builders.LayerDefinition;", "import net.minecraft.client.model.geom.builders.MeshDefinition;", "",
           "/** The Mother Phantom's boxes. Written by scripts/gen_mother_phantom.py: change them there. */",
           "final class MotherPhantomGeometry {", "    static LayerDefinition createBodyLayer() {", "        MeshDefinition mesh = new MeshDefinition();",
           "        var root = mesh.getRoot();"]
    for p in parts:
        cubes = "".join(f".texOffs({uv[c['key']][0]}, {uv[c['key']][1]}){'.mirror()' if c['mirror'] else ''}.addBox({', '.join(f(v) for v in c['box'])})"
                        for c in p["cubes"])
        out.append(f"        var {p['name']} = {p['parent'] or 'root'}.addOrReplaceChild(\"{p['name']}\", CubeListBuilder.create(){cubes},")
        out.append(f"                PartPose.offsetAndRotation({', '.join(f(v) for v in p['pivot'] + p['rot'])}));")
    out += [f"        return LayerDefinition.create(mesh, {SIZE[0]}, {SIZE[1]});", "    }", "", "    private MotherPhantomGeometry() {}", "}", ""]
    (ROOT / "src/main/java/com/mechanical/client/hostile").mkdir(parents=True, exist_ok=True)
    (ROOT / "src/main/java/com/mechanical/client/hostile/MotherPhantomGeometry.java").write_text("\n".join(out), encoding="utf-8")


# ---------------------------------------------------------------- items and the fang in flight
def grid(rows, legend):
    im = Image.new("RGBA", (len(rows[0]), len(rows)), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                im.putpixel((x, y), (*rgb(legend[ch]), 255))
    return im


INK = {"o": "2c2840", "1": BONE[0], "2": BONE[1], "3": BONE[2], "4": BONE[3], "5": BONE[4], "6": BONE[5], "g": GREEN[3], "d": GREEN[1],
       "h": HIDE[1], "i": HIDE[3], "j": HIDE[5]}
FANG_ITEM = ["................",
             "..........hhh...",
             ".........hiijh..",
             "........hhijjih.",
             "........o3iiihh.",
             ".......o4533hho.",
             "......o465432o..",
             ".....o465432o...",
             "....o465432o....",
             "...o465432o.....",
             "...o55432o......",
             "..o65432o.......",
             "..o6432o........",
             "..og3oo.........",
             "..ogo...........",
             "...o............"]


def fang_flight():
    """vanilla's arrow sheet (32x32): the side in (0,0)-(16,5), tip to the right; the end-on view in (0,5)-(5,10)."""
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    side = ["hhh3322.........", "hij4443332......", "iij555544443332.", "hij4555555544dgg", "hhh2233444dd...."]
    end = [".h3h.", "hi4ih", "34564", "hi4ih", ".h3h."]
    im.paste(grid(side, INK), (0, 0))
    im.paste(grid(end, INK), (0, 5))
    return im



def spirit(skin):
    """The Brood Spirit's skin (magic.BroodSpirit): hers as a ghost, thin dark wings with shining veins and bone. The grain of
    her hide is smoothed out: so small and shining it would only flicker."""
    ghost = ["2a2470", "4a44b0", "5f86d0", "86d2d4", "c2f4e2", "f4fff8"]
    im = skin.copy()

    def light(r, g, b):
        return min(1, (r * .3 + g * .55 + b * .15) / 225) ** .8
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = im.getpixel((x, y))
            if not a:
                continue
            t = light(r, g, b)
            if t < .5:
                near = [skin.getpixel((i, j)) for i in range(max(0, x - 2), min(im.width, x + 3)) for j in range(max(0, y - 2), min(im.height, y + 3))]
                soft = [v for v in (light(*p[:3]) for p in near if p[3]) if v < .5]
                t = sum(soft) / len(soft)
            im.putpixel((x, y), (*ramp(ghost, t), round(a * (.46 + .5 * t))))
    return im


def spear(name):
    """The Flint Spear's shaft with her fang for a head (green at the point) and a binding of phantom hide."""
    im = Image.open(A / f"textures/item/flint_spear{name}.png").convert("RGBA")
    flip = name == ""                                             # the icon points up right, the held one up left
    W = im.width
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = im.getpixel((x, y))
            if a and b >= r and y < 16:
                im.putpixel((x, y), (0, 0, 0, 0))
    head = ["6g..........", "d66.........", ".4655.......", ".o34655.....", "..o34554....", "...o345542..", "....o34455i.", ".....o23ijhh",
            "......ohjih.", ".......hih..", "........h..."]
    for y, row in enumerate(head):
        for x, ch in enumerate(row):
            px = W - 1 - x if flip else x
            if ch != "." and 0 <= px < W:
                im.putpixel((px, y), (*rgb(INK[ch]), 255))
    return im


def egg():
    jar = zipfile.ZipFile(sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))[-1])
    van = Image.open(io.BytesIO(jar.read("assets/minecraft/textures/item/phantom_spawn_egg.png"))).convert("RGBA")
    out = van.copy()
    for y in range(van.height):
        for x in range(van.width):
            r, g, b, a = van.getpixel((x, y))
            if a:
                t = (r + g + b) / 765
                out.putpixel((x, y), (*(ramp(BONE, t * 1.1) if r > b else ramp(HIDE, t * 1.6)), a))
    return out


# ---------------------------------------------------------------- data
def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def tag_add(path, value):
    tag = json.loads(path.read_text(encoding="utf-8"))
    if value not in tag["values"]:
        tag["values"].append(value)
        write(path, tag)


def data():
    for n in ("mothers_fang", "mother_phantom_spawn_egg"):
        write(A / f"models/item/{n}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/{n}"}})
        write(A / f"items/{n}.json", {"model": {"type": "minecraft:model", "model": f"mechanical:item/{n}"}})
    # the spear as the Flint Spear (gen_data.py): flat in the GUI, vanilla's long model in the hand
    write(A / "models/item/fang_spear.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "mechanical:item/fang_spear"}})
    write(A / "models/item/fang_spear_in_hand.json", {"parent": "minecraft:item/spear_in_hand", "textures": {"layer0": "mechanical:item/fang_spear_in_hand"}})
    write(A / "items/fang_spear.json", {"model": {
        "type": "minecraft:select", "property": "minecraft:display_context",
        "cases": [{"when": ["gui", "ground", "fixed", "on_shelf"], "model": {"type": "minecraft:model", "model": "mechanical:item/fang_spear"}}],
        "fallback": {"type": "minecraft:model", "model": "mechanical:item/fang_spear_in_hand"}}, "swap_animation_scale": 1.95})
    write(D / "mechanical/recipe/fang_spear.json", {
        "type": "minecraft:crafting_shaped", "category": "equipment", "pattern": ["  F", "LR ", "RC "],
        "key": {"F": M + "mothers_fang", "L": M + "phantom_leather", "R": M + "tool_rod", "C": M + "cordage"}, "result": {"id": M + "fang_spear"}})
    write(D / "mechanical/tags/item/repairs_fang_spear.json", {"values": [M + "phantom_leather"]})
    tag_add(D / "minecraft/tags/item/spears.json", M + "fang_spear")
    boss = D / "mechanical/tags/entity_type/hp_boss.json"
    text = boss.read_text(encoding="utf-8")                       # one entry a line, hand-written: kept that way
    if "mother_phantom" not in text:
        boss.write_text(text.replace('    "minecraft:ender_dragon"', '    {"id": "mechanical:mother_phantom", "required": false},\n    "minecraft:ender_dragon"'),
                        encoding="utf-8")
    write(D / "mechanical/tags/worldgen/biome/has_mother_phantom.json", {"values": [
        "#minecraft:is_mountain", "minecraft:plains", "minecraft:sunflower_plains", "minecraft:snowy_plains", "minecraft:windswept_hills",
        "minecraft:windswept_gravelly_hills", "minecraft:savanna", "minecraft:savanna_plateau", M + "slate_highlands", M + "hazel_meadow",
        M + "mammoth_steppe", M + "glacial_moraine", M + "chalk_downs", M + "gypsum_flats", M + "limestone_karst"]})
    path = A / "lang/en_us.json"
    text = path.read_text(encoding="utf-8")
    lang = json.loads(text)
    new = {"entity.mechanical.mother_phantom": "Mother Phantom", "entity.mechanical.phantom_fang": "Phantom Fang",
           "item.mechanical.mothers_fang": "Mother's Fang", "item.mechanical.fang_spear": "Fang Spear",
           "item.mechanical.mother_phantom_spawn_egg": "Mother Phantom Spawn Egg"}
    add = {k: v for k, v in new.items() if lang.get(k) != v}
    if add:                                                       # appended as text: the file's own escapes stay as they are
        body = text.rstrip().removesuffix("}").rstrip()
        path.write_text(body + "".join(f",\n  {json.dumps(k)}: {json.dumps(v)}" for k, v in add.items()) + "\n}\n", encoding="utf-8")


if __name__ == "__main__":
    parts = model()
    uv = pack(for_paint(parts), *SIZE)
    skin = paint(for_paint(parts), uv, SIZE)
    glow = glow_of(for_paint(parts), uv, skin)
    tex = A / "textures/entity/hostile"
    tex.mkdir(parents=True, exist_ok=True)
    skin.save(tex / "mother_phantom.png")
    glow.save(tex / "mother_phantom_glow.png")
    ghost = spirit(skin)
    ghost.save(tex / "brood_spirit.png")
    fang_flight().save(tex / "phantom_fang.png")
    grid(FANG_ITEM, INK).save(A / "textures/item/mothers_fang.png")
    spear("").save(A / "textures/item/fang_spear.png")
    spear("_in_hand").save(A / "textures/item/fang_spear_in_hand.png")
    egg().save(A / "textures/item/mother_phantom_spawn_egg.png")
    java(parts, uv)
    data()
    if "--preview" in sys.argv:
        from model_preview import preview
        shown = skin.copy()
        shown.alpha_composite(glow)
        out = sys.argv[sys.argv.index("--preview") + 1]
        preview(parts, uv, SIZE, shown, glow, out, cell=(520, 420), title="Mother Phantom")
        shown = ghost.copy()
        shown.alpha_composite(glow)
        preview(parts, uv, SIZE, shown, glow, out.replace(".png", "_spirit.png"), cell=(520, 420), title="Brood Spirit")
        sheet = Image.new("RGBA", (900, 280), (60, 64, 70, 255))
        for i, n in enumerate(("item/mothers_fang", "item/fang_spear", "item/fang_spear_in_hand", "item/mother_phantom_spawn_egg")):
            im = Image.open(A / f"textures/{n}.png").convert("RGBA")
            im = im.resize((200, 200), Image.NEAREST)
            sheet.alpha_composite(im, (10 + i * 220, 10))
        sheet.alpha_composite(fang_flight().crop((0, 0, 16, 10)).resize((96, 60), Image.NEAREST), (10, 215))
        sheet.save(out.replace(".png", "_items.png"))
    print("mother phantom ok")
