"""The deep folk's models, skins and item icons (caves-upgrade phase 4b, com.mechanical.deepfolk / client.deepfolk):

- src/main/java/com/mechanical/client/deepfolk/DeepFolkGeometry.java: every part and box (generated, do not edit)
- textures/entity/deepfolk/<being>.png and the full-bright glow layers:
  Dwarf: short and broad as a door, a long auburn beard in two braids with brass rings, bushy brows over small dark eyes, a
  big red nose; a blackened iron helmet with a brass band, rivets and a nasal, a brass miner's lamp on its brow
  (dwarf_glow.png: the lamp's lens); a rust-red wool tunic, an apron of scorched leather, a broad belt with a brass buckle
  and a hammer on the hip, iron shoulder caps and leather bracers, iron-capped boots, and his pickaxe in his right fist.
  Muspel: a lean, hunched fire-folk of charcoal-black stone plates split by glowing cracks, long arms with black claws
  hot at the tips, small horns, flames for hair, a loincloth of scorched leather (muspel_glow.png: cracks, eyes, flames).
  Surt: the fire giant (drawn twice its size): basalt skin split by lava, a crown of black iron spikes, a beard and mane
  of fire, spiked iron pauldrons, iron vambraces and greaves, a kilt of iron plates on a belt with a molten buckle, and
  his great sword (surt_glow.png: eyes, cracks, beard and crown; surt_flame.png: the blade alight, drawn in his second
  phase).
- item icons: muspel_ember (a glowing cinder), surt_sword_shard (a broken piece of the black blade, hot along its edge),
  the three spawn eggs (the zombie egg recoloured, as the folklore eggs).

Usage: python scripts/gen_deep_folk_textures.py (standalone; the eggs need the merged jar in build/moddev/artifacts).
Deterministic (hashes only).
"""
import io
import sys
import zipfile
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from box_paint import Model, h, java_method, lerp, lit, pack, paint, shade, write_java  # noqa: E402
from gen_folklore_textures import JAR, art, egg  # noqa: E402

ROOT = HERE.parent
TEX = ROOT / "src/main/resources/assets/mechanical/textures"
ENT = TEX / "entity/deepfolk"
JAVA = ROOT / "src/main/java/com/mechanical/client/deepfolk/DeepFolkGeometry.java"


def strands(dark, base, light, q, salt):
    """Hair or beard falling in strands: per-column tone, light streaks."""
    col = h(int(q.X * 2 + q.Z * 2), 0, salt) if q.face in ("front", "back", "left", "right") else h(q.tx, q.ty, salt)
    c = lerp(dark, base, 0.25 + 0.6 * col)
    if (q.tx * 3 + q.ty // 2) % 7 == 0:
        c = lerp(c, light, 0.35)
    return c


def weave(c, q, salt, amt=0.06):
    n = h(q.tx, q.ty, salt) - 0.5
    return shade(c, 1 + n * amt * 2 - (0.03 if (q.tx + q.ty) % 2 else 0))


def crack(q, salt, cell=4.0):
    """0..1 how close this texel lies to a crack between stone plates (Voronoi edges over the face's texels):
    1 on the crack, 0 in a plate's middle."""
    x, y = q.tx / q.k, q.ty / q.k
    cx, cy = int(x // cell), int(y // cell)
    d = []
    for i in (-1, 0, 1):
        for j in (-1, 0, 1):
            gx, gy = cx + i, cy + j
            px = (gx + 0.15 + 0.7 * h(gx, gy, salt)) * cell
            py = (gy + 0.15 + 0.7 * h(gx, gy, salt + 1)) * cell
            d.append(((x - px) ** 2 + (y - py) ** 2) ** 0.5)
    d.sort()
    edge = d[1] - d[0]
    return max(0.0, 1.0 - edge / (0.55 if q.k == 1 else 0.5))


def flame(q, base_y_top=True):
    """Fire in a box: white-yellow at the root, orange, red at the tips (the tip is the box's top)."""
    t = q.j / max(1, q.fh - 1) if q.face not in ("top", "bottom") else (1.0 if q.face == "bottom" else 0.0)
    flick = h(q.tx, q.ty // 2, 7) * 0.25
    t = max(0.0, min(1.0, t + flick - 0.12))
    if t > 0.7:
        return lerp((255, 196, 72), (255, 244, 186), (t - 0.7) / 0.3)
    if t > 0.35:
        return lerp((236, 96, 24), (255, 196, 72), (t - 0.35) / 0.35)
    return lerp((150, 30, 14), (236, 96, 24), t / 0.35)


# ======================================================================================= Dwarf

DW = dict(skin=(214, 150, 116), skin_dk=(170, 106, 80), nose=(206, 96, 80), eye=(22, 16, 14), white=(232, 222, 206),
          beard=(166, 74, 36), beard_dk=(104, 42, 20), beard_lt=(214, 120, 62), brow=(140, 60, 28),
          tunic=(142, 46, 34), tunic_dk=(92, 26, 22), tunic_lt=(180, 72, 52), trim=(196, 152, 70),
          leather=(98, 66, 40), leather_dk=(56, 36, 22), leather_lt=(140, 98, 60), soot=(36, 26, 20),
          iron=(78, 80, 86), iron_dk=(40, 40, 46), iron_lt=(134, 138, 146), brass=(200, 156, 70), brass_dk=(130, 92, 40),
          brass_lt=(240, 206, 120), wood=(122, 86, 52), wood_dk=(74, 50, 30), trousers=(70, 58, 46), trousers_dk=(44, 36, 28),
          lens=(255, 236, 160), lens_hot=(255, 252, 226))


def dwarf_colour(m, q):
    P = DW
    n = h(q.tx, q.ty, 101)
    f, X, Y = q.face, q.X, q.Y
    side = f in ("front", "back", "left", "right")
    if m == "tunic":
        c = weave(P["tunic"], q, 102, 0.1)
        if (q.tx + 2 * q.ty) % 4 == 0:
            c = lerp(c, P["tunic_dk"], 0.3)  # twill
        if side and q.j == q.fh - 1:
            c = lerp(P["trim"], P["brass_dk"], 0.3 * n)  # a woven yellow border at the hem
        if side and q.j == q.fh - 2:
            c = lerp(c, P["tunic_dk"], 0.4)
    elif m == "sleeve":
        c = weave(P["tunic"], q, 103, 0.1)
        if (q.tx + 2 * q.ty) % 4 == 0:
            c = lerp(c, P["tunic_dk"], 0.3)
    elif m == "apron":
        c = lerp(P["leather_dk"], P["leather"], 0.5 + 0.35 * n)
        if h(q.tx // 2, q.ty // 2, 104) > 0.82:
            c = lerp(c, P["soot"], 0.6)  # burn marks from the forge
        if side and q.i in (0, q.fw - 1):
            c = lerp(c, P["leather_dk"], 0.5)  # stitched edge
        if f == "front" and q.j == 1 and 1 <= q.i <= q.fw - 2:
            c = lerp(c, P["leather_lt"], 0.35)  # a fold
    elif m == "belt":
        c = lerp(P["leather_dk"], P["leather"], 0.4 + 0.3 * n)
        if f == "front" and abs(X) < 1.6:
            c = P["brass_lt"] if q.j == 0 or abs(X) > 1.0 else P["brass"]  # the big buckle
            if abs(X) < 0.6 and q.j > 0:
                c = P["brass_dk"]
        elif side and q.j in (0, q.fh - 1):
            c = P["leather_dk"]
    elif m == "trousers":
        c = lerp(P["trousers_dk"], P["trousers"], 0.45 + 0.35 * n)
    elif m == "boot":
        c = lerp(P["leather_dk"], P["leather"], 0.25 + 0.3 * n)
        if f == "front" and q.j < 2 or f == "top" and q.j >= q.fh - 2:
            c = lerp(P["iron_dk"], P["iron"], 0.4 + 0.4 * n)  # iron toe caps
        if side and q.j == q.fh - 1 or f == "bottom":
            c = P["soot"]  # the sole
        if side and q.j == 0:
            c = lerp(c, P["leather_lt"], 0.3)  # the turned-down top
    elif m == "skin":
        c = lerp(P["skin_dk"], P["skin"], 0.55 + 0.3 * n)
    elif m == "head":
        c = lerp(P["skin"], P["nose"], 0.12 * n)
        if f == "front":
            lx = abs(q.x)
            if -5 < q.y < -4 and 0.8 < lx < 2.2:  # small dark eyes under the brows, a glint
                c = P["eye"] if lx < 1.8 else lerp(P["white"], P["skin"], 0.3)
                if q.x < -1.2 and q.x > -1.8:
                    c = lerp(P["eye"], P["white"], 0.15)
            elif q.y > -3:
                c = lerp(c, P["nose"], 0.25)  # ruddy cheeks (the beard covers the rest)
        elif f in ("left", "right") and q.z > -1 or f in ("back", "top"):
            c = strands(P["beard_dk"], P["beard"], P["beard_lt"], q, 105)  # hair under the helmet
    elif m == "nose":
        c = lerp(P["nose"], P["skin"], 0.2 * n)
        if f == "top" or (f == "front" and q.j == 0):
            c = lerp(c, (236, 150, 130), 0.4)
        if f == "bottom":
            c = lerp(c, P["skin_dk"], 0.5)
    elif m == "brow":
        c = strands(P["brow"], P["beard"], P["beard_lt"], q, 106)
    elif m in ("beard", "braid"):
        c = strands(P["beard_dk"], P["beard"], P["beard_lt"], q, 107)
        if m == "beard" and f == "front" and q.j == 0:
            c = lerp(c, P["beard_lt"], 0.3)  # the moustache over the beard
        if m == "braid" and side and q.j % 2 == 0:
            c = lerp(c, P["beard_dk"], 0.35)  # plaited
    elif m == "ring":
        c = P["brass_lt"] if q.j == 0 else P["brass"] if (q.i + q.j) % 2 else P["brass_dk"]
    elif m == "helmet":
        c = lerp(P["iron_dk"], P["iron"], 0.45 + 0.35 * n)
        if f == "top":
            c = lerp(c, P["iron_lt"], 0.25)
        if side and q.i % 3 == 1 and q.j == q.fh - 1:
            c = P["iron_lt"]  # rivets along the rim
        if side and h(q.tx, q.ty, 108) > 0.9:
            c = lerp(c, (110, 70, 44), 0.4)  # a little rust
    elif m == "band":
        c = lerp(P["brass_dk"], P["brass"], 0.5 + 0.4 * n)
        if side and q.i % 2 == 0:
            c = lerp(c, P["brass_lt"], 0.3)
    elif m == "nasal":
        c = lerp(P["iron"], P["iron_lt"], 0.3 + 0.3 * n)
    elif m == "lamp":
        c = lerp(P["brass_dk"], P["brass"], 0.45 + 0.4 * n)
        if f == "front":
            c = P["lens"] if 0 < q.i < q.fw - 1 and 0 < q.j < q.fh - 1 or q.fw <= 2 else P["brass_lt"]
        if f == "top":
            c = lerp(c, P["brass_lt"], 0.4)
    elif m == "pauldron":
        c = lerp(P["iron_dk"], P["iron"], 0.5 + 0.35 * n)
        if f == "top" or side and q.j == 0:
            c = lerp(c, P["iron_lt"], 0.35)
        if side and q.j == q.fh - 1:
            c = P["iron_dk"]
    elif m == "bracer":
        c = lerp(P["leather_dk"], P["leather"], 0.45 + 0.3 * n)
        if side and q.j in (0, q.fh - 1):
            c = lerp(c, P["brass"], 0.5)  # brass-studded rims
    elif m == "hand":
        c = lerp(P["skin_dk"], P["skin"], 0.5 + 0.3 * n)
        if f in ("front", "bottom") and q.i % 2 == 1:
            c = lerp(c, P["skin_dk"], 0.4)  # fingers
    elif m == "haft":
        c = lerp(P["wood_dk"], P["wood"], 0.45 + 0.35 * n)
        if q.face in ("left", "right", "top", "bottom") and (q.ty + q.tx) % 5 == 0:
            c = lerp(c, P["wood_dk"], 0.4)  # grain
    elif m == "grip":
        c = lerp(P["leather_dk"], P["leather"], 0.3 + 0.3 * ((q.i + q.j) % 2))
    elif m == "pick":
        c = lerp(P["iron_dk"], P["iron"], 0.5 + 0.35 * n)
        if q.j in (0, q.fh - 1) and side:
            c = lerp(c, P["iron_lt"], 0.6)  # bright worn points
    elif m == "hammer":
        c = lerp(P["iron_dk"], P["iron"], 0.45 + 0.35 * n)
    else:
        c = (255, 0, 255)
    return lit(c, q, top=2, bottom=24, amt=0.14)


def dwarf_glow(m, q):
    if m == "lamp" and q.face == "front":
        if 0 < q.i < q.fw - 1 and 0 < q.j < q.fh - 1 or q.fw <= 2:
            return DW["lens_hot"] if q.i == q.fw // 2 else DW["lens"]
    return None


def dwarf():
    M = Model("dwarf", (128, 64), 1, dwarf_colour)
    for side, name in ((-1, "right_leg"), (1, "left_leg")):
        M.part(name, None, (side * 2.5, 18, 0))
        M.limb(name, side, (-2, 0, -2, 4, 3, 4), (-2.5, 3, -3, 5, 3, 5), mat=("trousers", "boot"))
    M.part("body", None, (0, 18, 0))
    M.box("body", "tunic", -5, -9, -3.5, 10, 9, 7)
    M.box("body", "tunic", -4, -7, -4.5, 8, 5, 1)                # the barrel belly
    M.box("body", "belt", -5.5, -3, -4.75, 11, 2, 9)
    M.box("body", "apron", -3.5, -2, -5.25, 7, 6, 1)             # the forge apron, down to the knees
    M.box("body", "haft", 5.25, -3, -1.5, 1, 5, 1)               # a hammer through the belt on the left hip
    M.box("body", "hammer", 4.75, 1.5, -2.5, 2, 2, 3)
    M.part("head", "body", (0, -9, -0.5))
    M.box("head", "head", -3.5, -7, -3.5, 7, 7, 7)
    M.box("head", "nose", -1, -4, -4.5, 2, 2, 1)
    M.box("head", "nose", -1.5, -3, -4.75, 3, 1, 1)               # its bulb
    for s in (-1, 1):
        M.box("head", "brow", -3.25 if s < 0 else 0.25, -5.75, -4, 3, 1, 1)  # bushy brows
    M.box("head", "beard", -3.5, -2.5, -4.25, 7, 5, 1)
    M.box("head", "beard", -3, 2.5, -4, 6, 3, 1)
    M.box("head", "beard", -4, -4.5, -3.5, 1, 6, 5)              # side whiskers into the beard
    M.box("head", "beard", 3, -4.5, -3.5, 1, 6, 5)
    M.box("head", "beard", -3.5, 0, -3.75, 7, 2, 1)               # filling under the chin
    M.box("head", "beard", -3.75, -5, 2.75, 7, 5, 1)              # hair down the back of the neck
    for i, x in enumerate((-2.5, 0.5)):
        M.box("head", "braid", x, 5.5, -3.75, 2, 4, 1, key=f"braid{i}")
        M.box("head", "ring", x - 0.25, 6.25, -4, 2, 1, 1, key=f"ring{i}a")
        M.box("head", "ring", x - 0.25, 8.5, -4, 2, 1, 1, key=f"ring{i}b")
    M.part("helmet", "head", (0, -7, 0))
    M.box("helmet", "helmet", -4, -2, -4, 8, 3, 8)
    M.box("helmet", "helmet", -3, -3, -3, 6, 1, 6)
    M.box("helmet", "band", -4.25, 0.25, -4.25, 8, 1, 8)
    M.box("helmet", "nasal", -0.5, 1, -4.5, 1, 2, 1)
    M.box("helmet", "lamp", -1, -1.5, -5.25, 2, 2, 1)             # the brass lamp on the brow
    M.box("helmet", "band", -1.5, -1.75, -4.5, 3, 1, 1)           # its bracket
    for side, name in ((-1, "right_arm"), (1, "left_arm")):
        M.part(name, "body", (side * 6.5, -8, 0))
        M.limb(name, side, (-1.5, -1, -1.5, 3, 6, 3), (-2, -2, -2, 4, 3, 4), (-2, 3, -2, 4, 3, 4), (-1.5, 6, -1.5, 3, 2, 3),
               mat=("sleeve", "pauldron", "bracer", "hand"))
    M.part("pick", "right_arm", (0, 7, 0))                        # in his fist, the haft pointing forward
    M.box("pick", "haft", -0.5, -0.5, -9, 1, 1, 11)
    M.box("pick", "grip", -0.75, -0.75, -1.5, 1, 1, 3)
    M.box("pick", "pick", -0.5, -1.5, -10.5, 1, 3, 2)
    M.box("pick", "pick", -0.5, -4.5, -10, 1, 3, 1)
    M.box("pick", "pick", -0.5, 1.5, -10, 1, 3, 1)
    return M


# ======================================================================================= Muspel

MU = dict(stone=(46, 36, 34), stone_dk=(24, 18, 18), stone_lt=(78, 62, 56), crack=(232, 90, 22), crack_hot=(255, 196, 70),
          crack_dim=(140, 40, 16), claw=(20, 14, 14), horn=(58, 46, 42), horn_lt=(98, 80, 70), leather=(64, 36, 24),
          leather_dk=(34, 18, 12), eye=(255, 236, 150))


def stone_skin(P, q, salt, cell=4.0):
    n = h(q.tx, q.ty, salt)
    c = lerp(P["stone_dk"], P["stone"], 0.5 + 0.4 * n)
    k = crack(q, salt + 1, cell)
    if k > 0:
        c = lerp(c, P["crack"], min(1.0, k * 1.2))
    elif h(q.tx // 2, q.ty // 2, salt + 2) > 0.9:
        c = lerp(c, P["stone_lt"], 0.5)  # a soot-grey plate edge
    return c


def muspel_colour(m, q):
    P = MU
    n = h(q.tx, q.ty, 201)
    f = q.face
    side = f in ("front", "back", "left", "right")
    if m in ("skin", "chest", "arm", "leg"):
        c = stone_skin(P, q, 202 if m != "chest" else 204, 4.5 if m == "arm" else 5.5)
        if m == "chest" and f == "front" and abs(q.x) < 0.6 and q.y > -9:
            c = lerp(c, P["crack"], 0.8)  # the fire inside shows down the breastbone
    elif m == "head":
        c = stone_skin(P, q, 206, 4.0)
        if f == "front":
            lx = abs(q.x)
            if -4 < q.y < -3 and 0.6 < lx < 2.2:
                c = P["eye"] if lx < 1.8 else P["crack_hot"]  # slanted glowing eyes
            elif -2 < q.y < -1 and lx < 1.8:
                c = lerp(P["crack_hot"], P["crack"], 0.4)  # a mouth like a furnace slot
    elif m == "jaw":
        c = stone_skin(P, q, 207, 4.0)
    elif m == "horn":
        t = q.j / max(1, q.fh - 1)
        c = lerp(P["horn_lt"], P["horn"], t) if side else P["horn"]
        if side and q.j % 2 == 0:
            c = lerp(c, P["stone_dk"], 0.3)  # ridges
    elif m == "flame":
        c = flame(q)
    elif m == "claw":
        c = P["claw"]
        if f in ("front", "bottom") and q.i % 2 == 0:
            c = lerp(P["claw"], P["crack"], 0.6)  # hot tips
    elif m == "loin":
        c = lerp(P["leather_dk"], P["leather"], 0.4 + 0.4 * n)
        if side and q.j == q.fh - 1 and h(q.tx, 1, 208) < 0.5:
            return None  # burnt ragged hem
        if h(q.tx // 2, q.ty // 2, 209) > 0.85:
            c = lerp(c, P["crack_dim"], 0.5)  # smouldering
    elif m == "spike":
        c = lerp(P["stone_dk"], P["stone_lt"], 0.3 + 0.4 * n)
        if side and q.j == 0:
            c = P["crack"]
    else:
        c = (255, 0, 255)
    return lit(c, q, top=-10, bottom=24, amt=0.12)


def muspel_glow(m, q):
    P = MU
    f = q.face
    if m == "flame":
        return flame(q)
    if m in ("skin", "chest", "arm", "leg", "head", "jaw"):
        cell = {"arm": 4.5, "head": 4.0, "jaw": 4.0}.get(m, 5.5)
        salt = {"chest": 204, "head": 206, "jaw": 207}.get(m, 202)
        if m == "head" and f == "front":
            lx = abs(q.x)
            if -4 < q.y < -3 and 0.6 < lx < 2.2:
                return P["eye"] if lx < 1.8 else P["crack_hot"]
            if -2 < q.y < -1 and lx < 1.8:
                return P["crack_hot"]
        if m == "chest" and f == "front" and abs(q.x) < 0.6 and q.y > -9:
            return P["crack"]
        k = crack(q, salt + 1, cell)
        if k > 0.35:
            return lerp(P["crack"], P["crack_hot"], (k - 0.35) / 0.65)
    if m == "claw" and f in ("front", "bottom") and q.i % 2 == 0:
        return P["crack"]
    if m == "spike" and f in ("front", "back", "left", "right") and q.j == 0:
        return P["crack"]
    return None


def muspel():
    M = Model("muspel", (128, 64), 1, muspel_colour)
    for side, name in ((-1, "right_leg"), (1, "left_leg")):
        M.part(name, None, (side * 2, 12, 0))
        M.limb(name, side, (-1.5, 0, -1.5, 3, 6, 3), (-1.5, 6, -1, 3, 5, 3), (-2, 11, -3, 4, 1, 4), mat=("leg", "leg", "claw"))
    M.part("body", None, (0, 12, 0))
    M.box("body", "skin", -3, -4, -2, 6, 4, 4)                   # waist
    M.box("body", "chest", -4, -11, -2.5, 8, 7, 5)               # chest
    M.box("body", "skin", -5, -12, -2, 10, 2, 4)                  # shoulders
    M.box("body", "loin", -3.5, -1, -2.5, 7, 2, 5)
    M.box("body", "loin", -2, 1, -2.75, 4, 4, 1)
    M.box("body", "loin", -2, 1, 1.75, 4, 3, 1)
    for i, (x, y, z, s, rx, rz) in enumerate(((-2.5, -11, 2, 2, 0.6, -0.4), (0, -9, 2.5, 2, 0.8, 0.0), (2.5, -11, 2, 2, 0.6, 0.4),
                                              (0, -5, 2, 1, 1.0, 0.1))):
        name = f"spike{i}"
        M.part(name, "body", (x, y, z), (rx, 0, rz))
        M.box(name, "spike", -s / 2, -3, -s / 2, s, 3, s)          # black shards along the spine
    M.part("head", "body", (0, -12, -1))
    M.box("head", "head", -3, -6, -3.5, 6, 6, 6)
    M.box("head", "jaw", -2.5, -1, -4, 5, 2, 5)
    for side in (-1, 1):
        nm = "horn_" + ("r" if side < 0 else "l")
        M.part(nm, "head", (side * 2.5, -5.5, -1.5), (-0.5, 0, side * 0.7))
        M.box(nm, "horn", -1, -2, -1, 2, 2, 2)
        M.box(nm, "horn", -0.5, -4, -0.5, 1, 2, 1)
    for i, (x, z, hgt, rx, rz) in enumerate(((-2, -1.5, 4, -0.2, -0.3), (0, -2, 5, -0.15, 0.0), (2, -1.5, 4, -0.2, 0.3),
                                             (-1, 0.5, 5, 0.3, -0.15), (1, 0.5, 6, 0.35, 0.15), (0, 2, 4, 0.6, 0.0))):
        nm = f"flame{i}"
        M.part(nm, "head", (x, -5.5, z), (rx, 0, rz))
        M.box(nm, "flame", -1, -hgt, -1, 2, hgt, 2)
    for side, name in ((-1, "right_arm"), (1, "left_arm")):
        M.part(name, "body", (side * 5.5, -11, 0))
        M.limb(name, side, (-1.5, -1, -1.5, 3, 7, 3), mat="arm")
        fa = name.replace("arm", "forearm")
        M.part(fa, name, (0, 6, 0), (-0.25, 0, 0))
        M.limb(fa, side, (-1.25, 0, -1.25, 3, 6, 3), (-1.5, 6, -2, 3, 2, 3), mat=("arm", "claw"))
    return M


# ======================================================================================= Surt

SU = dict(stone=(44, 34, 32), stone_dk=(20, 15, 14), stone_lt=(84, 66, 58), crack=(236, 88, 20), crack_hot=(255, 200, 76),
          iron=(56, 54, 58), iron_dk=(26, 24, 28), iron_lt=(108, 104, 110), rust=(96, 52, 32), leather=(58, 36, 24),
          leather_dk=(30, 18, 12), eye=(255, 244, 190), blade=(40, 38, 44), blade_lt=(96, 92, 104), edge=(150, 146, 156),
          gold=(196, 140, 52), gold_dk=(120, 76, 30))


def surt_skin(q, salt, cell=4.0):
    return stone_skin(SU, q, salt, cell)


def surt_colour(m, q):
    P = SU
    n = h(q.tx, q.ty, 301)
    f = q.face
    side = f in ("front", "back", "left", "right")
    if m in ("skin", "arm", "chest", "fist", "foot"):
        c = surt_skin(q, 302 if m != "chest" else 304, 6.0)
        if m == "chest" and f == "front":
            # a broad leather strap from the right shoulder down to the left hip, with iron rings
            on = abs((q.x + 7.5) * 0.9 - (q.y + 16) * 0.95) < 1.6
            if on:
                c = lerp(P["leather_dk"], P["leather"], 0.4 + 0.3 * n)
                if abs((q.x + 7.5) * 0.9 - (q.y + 16) * 0.95) > 1.1:
                    c = P["leather_dk"]
        if m == "fist" and f in ("front", "bottom") and q.i % (2 * q.k) == 0:
            c = lerp(c, P["stone_dk"], 0.6)  # knuckles
        if m == "foot" and f == "front" and q.i % (2 * q.k) == 0:
            c = lerp(c, P["stone_dk"], 0.6)
    elif m == "head":
        c = surt_skin(q, 306, 4.5)
        if f == "front":
            lx, ly = abs(q.x), q.y
            if -5 < ly < -3.5 and 0.8 < lx < 3.2:
                c = P["stone_dk"]  # deep sockets
                if 1.3 < lx < 2.7 and -4.6 < ly < -3.8:
                    c = P["eye"]
            elif -1.5 < ly < 0 and lx < 2.5:
                c = lerp(P["crack"], P["crack_hot"], 0.5)  # the mouth, a glowing slot
    elif m == "brow":
        c = lerp(P["stone_dk"], P["stone"], 0.4 + 0.3 * n)
        if f == "front" and q.j >= q.fh - q.k:
            c = P["stone_dk"]
    elif m == "nose":
        c = surt_skin(q, 307, 4.0)
    elif m in ("fire", "beard"):
        c = flame(q)
    elif m in ("iron", "plate", "pauldron", "vambrace", "greave", "crown"):
        c = lerp(P["iron_dk"], P["iron"], 0.45 + 0.35 * n)
        e = min(q.i, q.fw - 1 - q.i, q.j, q.fh - 1 - q.j)
        if side and e == 0:
            c = lerp(c, P["iron_lt"], 0.45)  # bright worn edges
        if f == "top":
            c = lerp(c, P["iron_lt"], 0.2)
        if m in ("plate", "pauldron") and side and (q.i // q.k) % 4 == 2 and (q.j // q.k) % 3 == 1:
            c = P["iron_lt"]  # rivets
        if m == "plate" and side and (q.i // q.k) % 4 == 0:
            c = lerp(c, P["iron_dk"], 0.6)  # the plates' seams
        if h(q.tx // 2, q.ty // 2, 308) > 0.92:
            c = lerp(c, P["rust"], 0.5)
        if m == "crown" and side and q.j < q.k:
            c = lerp(P["crack"], P["crack_hot"], 0.5)  # hot along the top
    elif m == "spike":
        t = q.j / max(1, q.fh - 1)
        c = lerp(P["crack_hot"], P["iron"], min(1.0, t * 2.5)) if side else P["iron_dk"]
    elif m == "belt":
        c = lerp(P["leather_dk"], P["leather"], 0.4 + 0.3 * n)
        if f == "front" and abs(q.x) < 2.5:
            c = lerp(P["crack"], P["crack_hot"], 0.4 + 0.3 * n) if abs(q.x) < 1.6 else P["iron"]  # a molten buckle
        elif side and q.j in (0, q.fh - 1):
            c = P["iron_dk"]
    elif m == "grip":
        c = lerp(P["leather_dk"], P["leather"], 0.3 + 0.4 * (((q.i + q.j) // q.k) % 2))
    elif m == "guard":
        c = lerp(P["gold_dk"], P["gold"], 0.4 + 0.4 * n)
        if side and (q.j == 0 or q.i == 0):
            c = lerp(c, (240, 196, 100), 0.4)
    elif m == "pommel":
        c = lerp(P["gold_dk"], P["gold"], 0.5 + 0.3 * n)
        if f in ("left", "right") and abs(q.i - q.fw / 2) < q.k and abs(q.j - q.fh / 2) < q.k:
            c = P["crack"]  # an ember set in the pommel
    elif m == "blade":
        c = lerp(P["blade"], P["blade_lt"], 0.35 + 0.3 * n)
        if f in ("left", "right"):
            if q.j < q.k or q.j >= q.fh - q.k:
                c = P["edge"]  # the honed edges
            elif abs(q.j - q.fh / 2) < q.k * 0.75:
                c = lerp(P["blade"], P["iron_dk"], 0.6)  # the fuller down the middle
            if h(q.tx // 3, q.ty, 309) > 0.88:
                c = lerp(c, P["crack"], 0.35)  # runes and old heat
        elif f in ("top", "bottom"):
            c = P["edge"]
    else:
        c = (255, 0, 255)
    if m in ("skin", "arm", "chest", "fist", "foot", "head") and side:
        edge = min(q.i, q.fw - 1 - q.i) / q.k
        c = lerp(c, P["stone_dk"], 0.3 * max(0.0, 1 - edge / 1.5))  # rounded: darker towards the box's sides
    return lit(c, q, top=-16, amt=0.16)


def surt_glow(m, q):
    P = SU
    f = q.face
    if m in ("fire", "beard"):
        return flame(q)
    if m == "head" and f == "front":
        lx, ly = abs(q.x), q.y
        if 1.3 < lx < 2.7 and -4.6 < ly < -3.8:
            return P["eye"]
        if -1.5 < ly < 0 and lx < 2.5:
            return P["crack_hot"]
    if m == "belt" and f == "front" and abs(q.x) < 1.6:
        return P["crack_hot"]
    if m == "pommel" and f in ("left", "right") and abs(q.i - q.fw / 2) < q.k and abs(q.j - q.fh / 2) < q.k:
        return P["crack"]
    if m == "crown" and f in ("front", "back", "left", "right") and q.j < q.k:
        return P["crack"]
    if m == "spike" and f in ("front", "back", "left", "right") and q.j / max(1, q.fh - 1) < 0.35:
        return lerp(P["crack_hot"], P["crack"], q.j / max(1, q.fh - 1) / 0.35)
    if m in ("skin", "arm", "chest", "fist", "foot", "head", "nose"):
        salt = {"chest": 304, "head": 306, "nose": 307}.get(m, 302)
        cell = {"head": 4.5, "nose": 4.0}.get(m, 6.0)
        if m == "chest" and f == "front" and abs((q.x + 7.5) * 0.9 - (q.y + 16) * 0.95) < 1.6:
            return None  # under the strap
        k = crack(q, salt + 1, cell)
        if k > 0.35:
            return lerp(P["crack"], P["crack_hot"], (k - 0.35) / 0.65)
    return None


def surt_flame(m, q):
    """The blade alight (his second phase): white-hot along the edges, orange in the middle, flames licking off it."""
    if m != "blade":
        return None
    if q.face in ("top", "bottom"):
        return (255, 236, 170)
    edge = q.j < q.k or q.j >= q.fh - q.k
    t = h(q.tx, q.ty // 2, 311)
    if edge:
        return lerp((255, 214, 110), (255, 250, 220), t)
    return lerp((214, 64, 16), (255, 150, 40), 0.3 + 0.5 * t)


def surt():
    M = Model("surt", (256, 256), 2, surt_colour)
    for side, name in ((-1, "right_leg"), (1, "left_leg")):
        M.part(name, None, (side * 4.5, 8, 0))
        M.limb(name, side, (-3.5, 0, -3.5, 7, 8, 7), mat="skin")
        sh = name.replace("leg", "shin")
        M.part(sh, name, (0, 8, 0))
        M.limb(sh, side, (-3, 0, -3, 6, 7, 6), (-3.5, -0.5, -3.75, 7, 5, 3), (-3.5, 7, -5, 7, 1, 8), mat=("skin", "greave", "foot"))
    M.part("body", None, (0, 8, 0))
    M.box("body", "skin", -6, -7, -4, 12, 7, 8)                   # belly
    M.box("body", "belt", -6.5, -2, -4.5, 13, 2, 9)
    M.box("body", "plate", -6.5, 0, -4.75, 13, 5, 9.5)            # a kilt of iron plates
    M.box("body", "plate", -4, 4.5, -5, 8, 3, 1)                  # its front plate
    M.box("body", "chest", -7.5, -16, -5, 15, 9, 10)
    M.box("body", "chest", -6.5, -15, -5.5, 13, 4.5, 1)           # pectorals
    M.part("head", "body", (0, -16, -2.5))
    M.box("head", "head", -4.5, -9, -4.5, 9, 9, 8)
    M.box("head", "brow", -5, -6.5, -5.5, 10, 2, 1.5)
    M.box("head", "nose", -1, -5, -6, 2, 3.5, 1.5)
    M.box("head", "crown", -5, -10, -5, 10, 2, 9)                 # the iron crown's band
    for i, (x, z, hgt) in enumerate(((-4, -5.25, 4), (-1.5, -5.25, 5), (1, -5.25, 5), (3.5, -5.25, 4), (-5.25, -1, 4), (4.25, -1, 4),
                                     (-5.25, 2.5, 3), (4.25, 2.5, 3))):
        M.box("head", "spike", x, -10 - hgt, z, 1, hgt, 1)
    M.box("head", "fire", -4.5, -12, -2, 9, 3, 7)                 # a mane of fire under and behind the crown
    M.box("head", "fire", -4.5, -8, 3.5, 9, 12, 2)
    M.part("beard", "head", (0, -1.5, -4.5))
    M.box("beard", "beard", -4.5, -0.5, -1.5, 9, 5, 3)
    M.box("beard", "beard", -3.5, 4.5, -1.25, 7, 4, 2.5)
    M.box("beard", "beard", -2, 8.5, -1, 4, 3, 2)
    M.box("beard", "beard", -1, 11.5, -0.75, 2, 2, 1.5)
    for side, name in ((-1, "right_arm"), (1, "left_arm")):
        M.part(name, "body", (side * 10, -14, 0))
        M.limb(name, side, (-3, -2, -3, 6, 10, 6), (-4.5, -4.5, -4.5, 9, 5, 9), (-2, -7.5, -2, 2, 3, 2), (1, -6.5, 1, 2, 2, 2),
               mat=("arm", "pauldron", "spike", "spike"))
        fa = name.replace("arm", "forearm")
        M.part(fa, name, (0, 8, 0), (-0.2, 0, 0))
        M.limb(fa, side, (-3.25, 0, -3.25, 6.5, 9, 6.5), (-3.75, 1.5, -3.75, 7.5, 6, 7.5), (-3.5, 9, -3.5, 7, 6, 7),
               mat=("arm", "vambrace", "fist"))
    M.part("sword", "right_forearm", (0, 12, -0.5))               # in his fist, pointing forward
    M.box("sword", "grip", -1, -1, -3.5, 2, 2, 8)
    M.box("sword", "pommel", -1.5, -1.5, 4.5, 3, 3, 2)
    M.box("sword", "guard", -1, -5, -5, 2, 10, 1.5)
    M.box("sword", "blade", -0.5, -2, -27, 1, 4, 22)
    M.box("sword", "blade", -0.5, -1, -29, 1, 2, 2)
    return M


MODELS = (dwarf, muspel, surt)
GLOWS = {"dwarf": {"dwarf_glow": dwarf_glow}, "muspel": {"muspel_glow": muspel_glow},
         "surt": {"surt_glow": surt_glow, "surt_flame": surt_flame}}


# ======================================================================================= items

EMBER = ["................",
         "................",
         "......kkk.......",
         "....kkRRkkk.....",
         "...kRROOrRkk....",
         "..kRrOYYOrrRk...",
         "..kROYWWYOrRk...",
         ".kkRrOYYOOrRRk..",
         ".kRRrrOOrrRRkk..",
         ".kkRRrrrrRRkk...",
         "..kkkRRRRkkk....",
         "....kkkkkk......",
         "................",
         "................",
         "................",
         "................"]

SHARD = ["................",
         "..........eE....",
         ".........eBbE...",
         "........eBbbE...",
         ".......eBbbE....",
         "......eBbbE.....",
         ".....eBbbE......",
         "....eBbbE.......",
         "...eBbOE........",
         "..eBbOOE........",
         "..eBOOE.........",
         ".eBbOE..........",
         ".eOOE...........",
         ".EOE............",
         "..E.............",
         "................"]


def items():
    jar = zipfile.ZipFile(JAR[0])
    zombie = Image.open(io.BytesIO(jar.read("assets/minecraft/textures/item/zombie_spawn_egg.png")))
    out = {
        "item/dwarf_spawn_egg.png": egg(zombie, ((96, 30, 22), (170, 64, 46)), ((150, 66, 30), (226, 132, 70)), ((50, 50, 56), (120, 124, 134))),
        "item/muspel_spawn_egg.png": egg(zombie, ((22, 16, 16), (74, 58, 52)), ((200, 70, 18), (255, 196, 80)), ((40, 22, 14), (90, 52, 30))),
        "item/surt_spawn_egg.png": egg(zombie, ((30, 24, 24), (90, 70, 62)), ((220, 90, 20), (255, 230, 140)), ((30, 28, 34), (100, 96, 104))),
        "item/muspel_ember.png": art(EMBER, {"k": (34, 22, 20), "R": (120, 30, 16), "r": (196, 58, 18), "O": (240, 120, 30),
                                             "Y": (255, 204, 80), "W": (255, 246, 200)}),
        "item/surt_sword_shard.png": art(SHARD, {"e": (24, 22, 26), "E": (196, 72, 20), "B": (70, 66, 76), "b": (44, 42, 50),
                                                 "O": (255, 150, 40)}),
    }
    for rel, img in out.items():
        img.save(TEX / rel)


def camel(s):
    a, *b = s.split("_")
    return a + "".join(x.title() for x in b)


def main():
    ENT.mkdir(parents=True, exist_ok=True)
    JAVA.parent.mkdir(parents=True, exist_ok=True)
    methods = []
    for make in MODELS:
        M = make()
        uv = pack(M.parts, *M.size)
        paint(M.parts, uv, M.size, M.k).save(ENT / f"{M.name}.png")
        for gname, fn in GLOWS.get(M.name, {}).items():
            glow = [dict(p, cubes=[dict(c, mat=lambda q, mn=c["mname"], g=fn: g(mn, q)) for c in p["cubes"]]) for p in M.parts]
            paint(glow, uv, M.size, M.k).save(ENT / f"{gname}.png")
        methods.append(java_method(camel(M.name), M.parts, uv, M.size))
        print(f"{M.name}: {len(M.parts)} parts, {sum(len(p['cubes']) for p in M.parts)} boxes")
    write_java(JAVA, "com.mechanical.client.deepfolk", "DeepFolkGeometry", "scripts/gen_deep_folk_textures.py", methods)
    items()


if __name__ == "__main__":
    main()
