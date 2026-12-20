"""The World Spawn Monument (worldgen/SpawnMonument.java) and its Spawn Spirit (people/SpawnSpirit.java). Writes:
- textures: the Spirit Orb's pulsing light (animated), the Spirit Sigil's carved rune star and its glow (animated), the
  spirit's translucent skin and its full-bright glow
- blockstates, block and item models of spirit_orb and spirit_sigil, block tags (wither/dragon immune), lang
- client/people/SpawnSpiritGeometry.java: the spirit's boxes, which the skins are painted for
The ruin itself is built from the Dolomite family (gen_stone_families.py). Any time after gen_stone_families, before
gen_block_items / gen_advancements.
Run: python scripts/gen_spawn_monument.py            (--shots <dir>: only pictures of the spirit as in the game,
scripts/model_scene.py; nothing is written)
"""
import json
import math
import sys
from pathlib import Path

from PIL import Image

from box_paint import Model, java_method, lit, pack, paint, write_java

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TEX = A / "textures"
M = "mechanical:"

# the spirit's light: deep to white, one cool hue
DEEP, MID, LIGHT, PALE, WHITE = (34, 82, 150), (78, 150, 216), (140, 206, 246), (205, 240, 255), (242, 254, 255)
GLOW = (159, 232, 255)  # SpawnSpirit.GLOW
RAMP = [(52, 120, 200), (92, 176, 238), GLOW, (206, 246, 255), WHITE]


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def save(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def animated(frames, path, frametime, interpolate=True):
    w, h = frames[0].size
    strip = Image.new("RGBA", (w, h * len(frames)), (0, 0, 0, 0))
    for i, f in enumerate(frames):
        strip.paste(f, (0, i * h))
    save(strip, path)
    write(Path(str(path) + ".mcmeta"), {"animation": {"frametime": frametime, "interpolate": interpolate}})


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def hsh(*v):
    n = 0
    for x in v:
        n = (n * 374761393 + int(x) * 668265263 + 1442695041) & 0xFFFFFFFF
        n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) % 1000) / 1000.0


# ---------------------------------------------------------------- the orb

def orb_frames(n=16):
    """A glowing ball seen on every face: white heart, ramp out to a deep rim, two sparks wheeling round, a slow pulse."""
    frames = []
    for f in range(n):
        pulse = 0.5 + 0.5 * math.cos(f / n * 2 * math.pi)
        im = Image.new("RGBA", (16, 16))
        for y in range(16):
            for x in range(16):
                d = math.hypot(x - 7.5, y - 7.5) / 7.0
                level = 4.2 - d * 4.4 + pulse * 0.9 + (hsh(x, y) - 0.5) * 0.5
                # a soft highlight up and to the left, like light caught in glass
                if math.hypot(x - 5.5, y - 5.0) < 1.6:
                    level += 1.0
                im.putpixel((x, y), (*RAMP[max(0, min(4, int(level)))], 255))
        for k in range(2):
            a = f / n * 2 * math.pi + k * math.pi
            sx, sy = round(7.5 + math.cos(a) * 4.2), round(7.5 + math.sin(a) * 4.2)
            im.putpixel((sx, sy), (*WHITE, 255))
        frames.append(im)
    return frames


# ---------------------------------------------------------------- the sigil

def sigil_mask():
    """The rune star: a thin ring, four long points, four short ones, a bright heart. 2 = heart, 1 = line."""
    mask = [[0] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            d = math.hypot(dx, dy)
            if 6.1 <= d <= 7.1:
                mask[y][x] = 1
            ax, ay = abs(dx), abs(dy)
            if (ax < 1 and ay < 6.0) or (ay < 1 and ax < 6.0):  # the long points, tapering
                if min(ax, ay) < max(0.6, 1.1 - max(ax, ay) / 6):
                    mask[y][x] = 1
            if abs(ax - ay) < 0.8 and d < 4.0:
                mask[y][x] = 1
            if d < 1.3:
                mask[y][x] = 2
    return mask


def rune_mask():
    """A small rune for the ring round the sigil: a diamond with a bright eye and four ticks out. 2 = eye, 1 = line."""
    mask = [[0] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            ax, ay = abs(x - 7.5), abs(y - 7.5)
            if 3.0 <= ax + ay <= 4.0:
                mask[y][x] = 1
            if (ax < 0.6 and 5.5 <= ay <= 7.0) or (ay < 0.6 and 5.5 <= ax <= 7.0):
                mask[y][x] = 1
            if ax + ay < 1.2:
                mask[y][x] = 2
    return mask


def sigil_textures(mask=None, name="spirit_sigil", phase=0.0):
    base = Image.open(TEX / "block/polished_dolomite.png").convert("RGBA")
    mask = mask or sigil_mask()
    top = base.copy()
    for y in range(16):
        for x in range(16):
            if mask[y][x]:
                r, g, b, _ = base.getpixel((x, y))
                top.putpixel((x, y), (round(r * 0.55), round(g * 0.58), round(b * 0.66), 255))  # the carved channel
            elif any(0 <= x + ox < 16 and 0 <= y + oy < 16 and mask[y + oy][x + ox] for ox, oy in ((0, -1), (-1, 0))):
                r, g, b, _ = base.getpixel((x, y))
                top.putpixel((x, y), (min(255, r + 14), min(255, g + 14), min(255, b + 14), 255))  # its lit lip
    save(top, TEX / f"block/{name}_top.png")
    frames = []
    n = 16
    for f in range(n):
        im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for y in range(16):
            for x in range(16):
                if not mask[y][x]:
                    continue
                d = math.hypot(x - 7.5, y - 7.5)
                # light runs outward from the heart along the lines, then the ring brightens
                wave = 0.5 + 0.5 * math.cos((d / 7.0 - f / n + phase) * 2 * math.pi)
                lvl = 4 if mask[y][x] == 2 else 1 + round(wave * 2.4)
                im.putpixel((x, y), (*RAMP[min(4, lvl)], 255))
        frames.append(im)
    animated(frames, TEX / f"block/{name}_glow.png", 3)


# ---------------------------------------------------------------- models

def face(tex, uv=None, **extra):
    out = {"texture": tex, **extra}
    if uv is not None:
        out["uv"] = uv
    return out


def box(frm, to, tex, top=None, glow=False):
    names = ("north", "south", "east", "west", "up", "down")
    e = {"from": frm, "to": to, "faces": {n: face(top if n in ("up", "down") and top else tex) for n in names}}
    if glow:
        e.update(light_emission=15, shade=False)
    return e


def block_models():
    stone, cap = f"{M}block/chiseled_dolomite_bricks", f"{M}block/chiseled_dolomite_bricks_top"
    els = [box([2, 0, 2], [14, 2, 14], "#stone", "#cap"), box([4, 2, 4], [12, 3, 12], "#cap")]
    for x in (2, 12):
        for z in (2, 12):
            els.append(box([x, 2, z], [x + 2, 7, z + 2], "#stone", "#cap"))
    els += [box([4, 5, 4], [12, 11, 12], "#orb", glow=True), box([5, 4, 5], [11, 12, 11], "#orb", glow=True),
            box([3, 6, 5], [13, 10, 11], "#orb", glow=True), box([5, 6, 3], [11, 10, 13], "#orb", glow=True)]
    write(A / "models/block/spirit_orb.json", {
        "parent": "minecraft:block/block",
        "textures": {"particle": f"{M}block/spirit_orb", "stone": stone, "cap": cap, "orb": f"{M}block/spirit_orb"},
        "elements": els})
    write(A / "blockstates/spirit_orb.json", {"variants": {"": {"model": f"{M}block/spirit_orb"}}})

    cube = {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {n: face("#top" if n == "up" else "#side", cullface=n)
                                                              for n in ("north", "south", "east", "west", "up", "down")}}
    over = {"from": [0, 16.02, 0], "to": [16, 16.02, 16], "light_emission": 15, "shade": False,
            "faces": {"up": face("#glow", [0, 0, 16, 16])}}
    for b in ("spirit_sigil", "spirit_rune"):
        write(A / f"models/block/{b}.json", {
            "parent": "minecraft:block/block",
            "textures": {"particle": f"{M}block/polished_dolomite", "side": f"{M}block/polished_dolomite",
                         "top": f"{M}block/{b}_top", "glow": f"{M}block/{b}_glow"},
            "elements": [cube, over]})
        write(A / f"blockstates/{b}.json", {"variants": {"": {"model": f"{M}block/{b}"}}})
    for b in ("spirit_orb", "spirit_sigil", "spirit_rune"):
        write(A / f"items/{b}.json", {"model": {"type": "minecraft:model", "model": f"{M}block/{b}"}})
    for name in ("wither_immune", "dragon_immune", "features_cannot_replace"):
        path = D / f"minecraft/tags/block/{name}.json"
        tag = json.loads(path.read_text(encoding="utf-8"))
        tag["values"] += [v for v in (M + "spirit_orb", M + "spirit_sigil", M + "spirit_rune") if v not in tag["values"]]
        write(path, tag)


# ---------------------------------------------------------------- the spirit
# Look: a keeper made of pale blue light. A calm face under a fringe, eyes of white light; long hair in strands that
# burn at their ends, a circlet with a gem and a point of light over it, a wheel of runes turning behind the head. A
# mantle with a rune fringe and a diamond of light at the throat, bell sleeves whose tails hang straight down, a sash
# with two ribbons, and a robe in tiers that thins into a tail of light. A tilted wheel of runes turns round its waist,
# three small stars riding on it.
# Drawn translucent and full bright at the player's size, one texel a pixel; the glow layer is added on top.

FACE = ["hhhhhhhh",
        "hhhhhhhh",
        "hffffffh",
        "hllffllh",
        "hEEffEEh",
        "hccffcch",
        "fffmmfff",
        "ffffffff"]
RUNES = ["x.xx.x.x.xx..x.x", ".xx.x..xx.x.xx.x"]  # two rows of a band of small runes
STAR = [".x.", "xXx", ".x."]
TONGUES = (0, 2, 4, 1, 3, 5, 2, 0, 3, 1)  # how much shorter each strand of a torn edge is


def painter():
    def grain(q, salt):
        return 0.94 + 0.12 * hsh(q.tx, q.ty, salt)

    def fold(q):
        return 0.86 if q.i % 3 == 0 and q.face not in ("top", "bottom") else 1.0

    def cloth(q, c, alpha, salt):
        return (*[min(255, round(v * fold(q) * grain(q, salt))) for v in c], alpha)

    def hair(q):
        """A strand: pale at the crown, bluer down its length, every other one a shade darker."""
        c = mix(mix(PALE, GLOW, 0.5), MID, (q.Y + 12) / 22)
        streak = (0.84, 1.0, 0.92)[(q.i + int(hsh(q.i, q.fw, 13) * 2)) % 3] if q.face not in ("top", "bottom") else 1.0
        return (*[round(v * streak) for v in c], 236), False

    def tips(q, cut):
        """The burning end of a strand that ends at row cut (None past it)."""
        if q.j >= cut:
            return None, False
        if q.j >= cut - 2:
            return (*mix(GLOW, WHITE, 0.6 if q.j == cut - 1 else 0.1), 255), True if q.j == cut - 1 else 120
        return hair(q)

    def material(m, q):
        """(rgba or None, lit): lit True (full glow), a number (a soft glow of that alpha) or False."""
        side = q.face not in ("top", "bottom")
        plane = q.face in ("front", "back")
        if m == "face":
            if q.face == "bottom":
                return (*mix(LIGHT, MID, 0.5), 240), False
            if q.face != "front":
                return hair(q)
            ch = FACE[q.j][q.i]
            if ch == "h":
                return hair(q)
            if ch == "E":
                return (*WHITE, 255), True
            c = {"f": mix(PALE, LIGHT, 0.45), "c": mix(PALE, LIGHT, 0.38), "m": mix(LIGHT, MID, 0.4), "l": mix(PALE, LIGHT, 0.85)}[ch]
            return (*c, 250), False
        if m == "cap":  # the crown of its hair: a fringe the brow shows through, and the circlet painted across it
            if q.face == "front":
                if q.j == 2:
                    return (*mix(GLOW, WHITE, 0.4 if q.i % 2 else 0.0), 255), True
                if q.j == 1 and q.i % 2 == 1:
                    return None, False
            elif side and q.j == 2 and q.face != "back":
                return (*GLOW, 255), 140
            if q.face == "top" and abs(q.i - (q.fw - 1) / 2) < 0.6 and q.j < 6:
                return (*mix(LIGHT, MID, 0.6), 236), False  # the parting
            return hair(q)
        if m == "nape":  # the hair at the back of its head
            if side and q.j == q.fh - 1 and hsh(q.tx, q.ty, 5) < 0.4:
                return None, False
            return hair(q)
        if m == "lock":
            return tips(q, q.fh - (1 if (q.i + q.tx) % 2 else 0)) if side else hair(q)
        if m == "mane":
            return hair(q)
        if m == "mane_end":
            if not side:
                return None, False
            return tips(q, q.fh - TONGUES[(q.i + (3 if q.face == "back" else 0)) % len(TONGUES)])
        if m == "star":  # the gem on its brow, and the three that circle it
            ch = STAR[q.j][q.i] if side else "."
            if ch == ".":
                return None, False
            return ((*WHITE, 255), True) if ch == "X" else ((*GLOW, 230), 130)
        if m == "halo":  # light behind its head: a faint disc, a ring, eight marks on it
            if not plane:
                return None, False
            dx, dy = q.i + 0.5 - q.fw / 2, q.j + 0.5 - q.fh / 2
            r, a = math.hypot(dx, dy), math.atan2(dy, dx)
            if 8.2 <= r < 9.3:
                mark = abs(math.sin(a * 4)) < 0.2
                return (*(WHITE if mark else GLOW), 235 if mark else 170), (170 if mark else 110)
            if 9.3 <= r < 10.2 and abs(math.sin(a * 4)) < 0.12:
                return (*GLOW, 200), 120
            if r < 8.2:
                return (*GLOW, round(52 - 4 * r)), round(40 - 3 * r)
            return None, False
        if m == "bodice":
            c = mix(LIGHT, MID, (q.Y + 4) / 11)
            if q.face == "front" and abs(q.i - (q.fw - 1) / 2) < 1:
                return (*mix(c, PALE, 0.55), 226), 50  # a seam of light down the front
            return cloth(q, c, 214, 1), False
        if m == "shawl":  # the mantle: pale, with a fringe of runes
            if side and q.j == q.fh - 1:
                return ((*GLOW, 250), 90) if RUNES[0][q.i % 16] == "x" else ((*mix(LIGHT, MID, 0.45), 226), False)
            c = mix(mix(GLOW, LIGHT, 0.5), MID, 0.12 * q.j if side else 0.0)
            return (*[round(v * grain(q, 2)) for v in c], 232), False
        if m == "heart":  # a diamond of light at its throat
            if q.face != "front":
                return (*RAMP[1], 255), True
            d = abs(q.i - 1) + abs(q.j - 1)
            return None if d == 2 else ((*WHITE, 255) if d == 0 else (*GLOW, 255)), d < 2
        if m == "sash":
            if q.face == "front" and abs(q.i - (q.fw - 1) / 2) < 1.2:
                return (*WHITE, 255), True  # the knot
            return (*(GLOW if q.i % 2 else mix(GLOW, MID, 0.35)), 240), 70
        if m.startswith("wisp"):
            k = int(m[4:])
            alpha = (212, 198, 182, 164, 148)[k - 1]
            c = mix(MID, DEEP, (k - 1) / 4 + q.j / max(1, q.fh) * 0.25)
            if q.face == "bottom":
                return ((*GLOW, 255), True) if k == 5 else (None, False)
            if side and q.j >= q.fh - 2:  # the torn hem of each tier: threads of uneven length, a faint light in them
                gone = hsh(q.i, k, "frbl".index(q.face[0]), 9)
                if gone < (0.5 if q.j == q.fh - 1 else 0.15):
                    return None, False
                if q.j == q.fh - 1 or gone < 0.5:
                    return (*mix(GLOW, MID, 0.45), 225), 60
            if k == 2 and side and q.j in (1, 2) and RUNES[q.j - 1][(q.i + 5 * "frbl".index(q.face[0])) % 16] == "x":
                return (*GLOW, 245), 110  # the rune band round the widest tier
            if hsh(q.tx, q.ty, 7) < 0.025:
                return (*PALE, 255), 150  # a mote of light caught inside it
            return cloth(q, c, alpha, 3), False
        if m == "tip":  # the last of its tail: a tongue of light
            if not plane or abs(q.i - 1) > (3 - q.j) / 2 + 0.2:
                return None, False
            return (*mix(GLOW, MID, q.j / 4), 200 - 40 * q.j), 120 - 25 * q.j
        if m == "sleeve":
            return cloth(q, mix(LIGHT, MID, 0.4), 216, 8), False
        if m == "cuff":
            if side and q.j == q.fh - 1:
                return (*GLOW, 250), 80
            return (*[round(v * grain(q, 9) * fold(q)) for v in mix(LIGHT, MID, 0.2)], 212), False
        if m == "drape":  # the tail of a sleeve, thinning as it falls
            if not plane or (q.j == q.fh - 1 and q.i % 2 == 0) or (q.j == q.fh - 2 and q.i == 3):
                return None, False
            return (*[round(v * fold(q)) for v in mix(LIGHT, MID, 0.3 + 0.5 * q.j / q.fh)], 196 - 22 * q.j), False
        if m in ("ribbon", "ribbon_end"):
            if not plane:
                return None, False
            if m == "ribbon_end" and q.j >= q.fh - 2 and q.i == (0 if q.j == q.fh - 1 else 2):
                return None, False  # the forked end
            fade = (q.j + (q.fh if m == "ribbon_end" else 0)) / (2 * q.fh)
            edge = q.i in (0, q.fw - 1)
            return (*(mix(GLOW, WHITE, 0.3) if edge else mix(GLOW, MID, 0.4)), round(235 - 170 * fade)), round(150 - 120 * fade) if edge else False
        if m == "hand":
            return (*mix(PALE, LIGHT, 0.5 if q.j < q.fh - 1 else 0.2), 248), (False if q.j < q.fh - 1 else 90)  # lit fingertips
        if m == "mote":
            return (*WHITE, 255), True
        if m == "ring":  # a wheel of runes turning round it, the three stars riding on it
            if side:
                return None, False
            dx, dy = q.i + 0.5 - q.fw / 2, q.j + 0.5 - q.fh / 2
            r, a = math.hypot(dx, dy), math.atan2(dy, dx) + math.pi
            if 9.6 <= r < 10.5:
                return (*GLOW, 150), 70
            sector = int(a / math.tau * 12 + 0.5) % 12
            if 7.4 <= r < 9.6 and abs(math.sin(a * 6)) < 0.3 and hsh(sector, int(r * 1.5), int(abs(math.sin(a * 6)) * 6), 31) < 0.62:
                return (*mix(GLOW, WHITE, 0.25), 225), 120
            return None, False
        raise KeyError(m)

    def skin(m, q):
        c, is_lit = material(m, q)
        if c is None:
            return None
        return (*[round(v * 0.5) for v in c[:3]], c[3]) if is_lit is True else lit(c, q, -12.0, 22.0)

    def glow_only(m, q):
        c, is_lit = material(m, q)
        if c is None or not is_lit:
            return None
        return tuple(c[:3]) + (140 if is_lit is True else is_lit,)

    return skin, glow_only


def build_model(colour):
    m = Model("spirit", (128, 128), 1, colour)
    m.part("hover", None, (0, -3, 0))
    m.part("body", "hover", (0, 0, 0))
    m.box("body", "bodice", -4, 0, -2, 8, 5, 4)
    m.box("body", "bodice", -3, 5, -1.5, 6, 4, 3)
    m.box("body", "shawl", -5, -1, -2.5, 10, 3, 5)
    m.box("body", "heart", -1.5, 1.5, -3.2, 3, 3, 1)
    m.box("body", "sash", -3.5, 8, -2, 7, 1, 4)
    # the robe in tiers, each torn at its hem, thinning into a tail of light that sweeps back
    m.part("skirt", "body", (0, 9, 0))
    m.box("skirt", "wisp1", -4, 0, -2, 8, 5, 4)
    m.part("tail1", "skirt", (0, 4, 0), (0.12, 0, 0))
    m.box("tail1", "wisp2", -5, 0, -2.5, 10, 5, 5)
    m.part("tail2", "tail1", (0, 4, 0.3), (0.16, 0, 0))
    m.box("tail2", "wisp3", -4, 0, -2, 8, 5, 4)
    m.part("tail3", "tail2", (0, 4, 0.3), (0.2, 0, 0))
    m.box("tail3", "wisp4", -3, 0, -1.5, 6, 4, 3)
    m.part("tail4", "tail3", (0, 3, 0.2), (0.25, 0, 0))
    m.box("tail4", "wisp5", -2, 0, -1, 4, 3, 2)
    m.box("tail4", "tip", -1.5, 3, 0, 3, 4, 0)
    for name, side in (("right", -1), ("left", 1)):  # the sash's two ribbons, floating behind
        m.part(f"ribbon_{name}", "body", (2.5 * side, 8.5, 2), (0.45, 0, -0.2 * side))
        m.box(f"ribbon_{name}", "ribbon", -1, 0, 0, 2, 7, 0, mirror=side > 0, key="ribbon")
        m.part(f"ribbon_{name}_end", f"ribbon_{name}", (0, 7, 0), (0.25, 0, 0))
        m.box(f"ribbon_{name}_end", "ribbon_end", -1, 0, 0, 2, 7, 0, mirror=side > 0, key="ribbon_end")

    m.part("head", "hover", (0, -1, 0))
    m.box("head", "face", -4, -8, -4, 8, 8, 8)
    m.box("head", "cap", -4.5, -8.5, -4.5, 9, 3, 9)
    m.box("head", "nape", -4.5, -5.5, -0.5, 9, 5, 5)
    m.box("head", "lock", -5, -5.5, -4, 1, 9, 2)  # a lock in front of each shoulder
    m.box("head", "lock", 4, -5.5, -4, 1, 9, 2, mirror=True, key="head.3")
    m.box("head", "star", -1.5, -7.5, -4.8, 3, 3, 0)  # the gem of its circlet
    m.part("halo", "head", (0, -5, 5.8))
    m.box("halo", "halo", -11, -11, 0, 22, 22, 0)
    m.part("mane", "head", (0, -1, 4.5), (0.2, 0, 0))
    m.box("mane", "mane", -4.5, 0, -0.5, 9, 8, 1)
    m.part("mane_end", "mane", (0, 8, 0), (0.18, 0, 0))
    m.box("mane_end", "mane_end", -4, 0, -0.5, 8, 8, 1)

    for name, side in (("right", -1), ("left", 1)):
        arm, fore, drape = f"{name}_arm", f"{name}_fore", f"{name}_drape"
        m.part(arm, "hover", (5 * side, 1, 0), (-0.3, 0, 0.28 * -side))
        m.limb(arm, side, (-1.5, -1, -1.5, 3, 6, 3), mat="sleeve")
        m.part(fore, arm, (0, 5, 0), (-0.4, 0, 0))
        m.limb(fore, side, (-2, 0, -2, 4, 3, 4), (-1, 3, -1, 2, 3, 2), mat=["cuff", "hand"])
        m.part(drape, fore, (0, 2.5, 2), (0.7, 0, 0.28 * side))  # hangs straight down (SpawnSpiritModel)
        m.limb(drape, side, (-2, 0, 0, 4, 6, 0), mat="drape")

    m.part("motes", "hover", (0, 10, 0), (0.3, 0, 0))  # tilted, so the wheel sways as it turns
    m.box("motes", "ring", -11, 0, -11, 22, 0, 22)
    for i in range(3):
        a = i / 3 * 2 * math.pi
        m.part(f"mote{i}", "motes", (round(math.sin(a) * 10, 2), 0, round(math.cos(a) * 10, 2)))
        m.box(f"mote{i}", "mote", -0.5, -0.5, -0.5, 1, 1, 1, key="mote")
        m.box(f"mote{i}", "star", -1.5, -1.5, 0, 3, 3, 0, key="star_a")
        m.box(f"mote{i}", "star", 0, -1.5, -1.5, 0, 3, 3, key="star_b")
    return m


def sided(pose):
    return {side + k[1:]: (o, (rx, ry * s, rz * s)) for side, s in (("right", 1), ("left", -1)) for k, (o, (rx, ry, rz)) in pose.items()}


# SpawnSpiritModel.setupAnim with its arms raised, for the pictures
CAST = {"hover": ((0, -1, 0), (0, 0, 0)), "head": ((0, 0, 0), (-0.3, 0, 0)), "mane": ((0, 0, 0), (0.1, 0, 0)),
        **sided({"~_arm": ((0, 0, 0), (-2.0, 0, 0.55)), "~_fore": ((0, 0, 0), (0.3, 0, 0)), "~_drape": ((0, 0, 0), (1.7, 0, -0.55))}),
        **{f"mote{i}": ((0, -4, 0), (0, 0, 0)) for i in range(3)}}


def build_spirit():
    skin, glow_only = painter()
    m = build_model(skin)
    uv = pack(m.parts, 128, 128)
    return m, uv, paint(m.parts, uv, m.size), paint(build_model(glow_only).parts, uv, m.size)


def spirit():
    m, uv, skin, glow = build_spirit()
    write_java(ROOT / "src/main/java/com/mechanical/client/people/SpawnSpiritGeometry.java", "com.mechanical.client.people",
               "SpawnSpiritGeometry", "scripts/gen_spawn_monument.py", [java_method("spirit", m.parts, uv, m.size)])
    save(skin, TEX / "entity/spawn_spirit.png")
    save(glow, TEX / "entity/spawn_spirit_glow.png")


def shots(out):
    """The spirit as the game draws it, inside Highwatch at night: scripts/model_scene.py."""
    import numpy as np
    import model_scene as ms
    out = Path(out)
    out.mkdir(parents=True, exist_ok=True)
    m, uv, skin, glow = build_spirit()
    block = lambda n: np.asarray(Image.open(TEX / f"block/{n}.png").convert("RGBA")).astype(float)[:16]  # noqa: E731
    bricks, rng, wall = [block(n) for n in ("dolomite_bricks", "mossy_dolomite_bricks", "cracked_dolomite_bricks")], np.random.default_rng(3), {}
    for a in range(0, 360, 5):  # a stretch of the round tower's wall behind its post
        x, z = round(math.cos(math.radians(a)) * 8.5), round(math.sin(math.radians(a)) * 8.5)
        if z >= 1:
            wall[x, z] = int(5 + 3 * abs(math.sin(a * 0.11)))
    faces = [f for (x, z), high in wall.items() for y in range(high)
             for f in ms.block(x, y, z, bricks[int(rng.integers(3)) if rng.random() < 0.3 else 0])]
    tower = dict(faces=faces, at=(0, 0), shadow=0.0)
    place = dict(floor=bricks[0], night=True)

    def ghost(pose=None, yaw=-0.35):
        return ms.actor(m.parts, uv, skin, glow=glow, pose=pose, yaw=yaw, translucent=True, bright=True)

    def shot(actors, eye, look, fov=70.0):
        return ms.render([*actors, tower], eye, look, fov=fov, **place)

    man = ms.steve((-1.5, -0.6), 2.2)
    pics = {
        "hero": shot([ghost(), man], (1.3, 1.7, -2.9), (-0.35, 1.3, 0)),
        "front": shot([ghost(yaw=0)], (0, 1.5, -2.6), (0, 1.25, 0)),
        "side": shot([ghost(yaw=0)], (2.4, 1.5, -1.2), (0, 1.25, 0.2)),
        "back": shot([ghost(yaw=0)], (-0.9, 1.6, 2.7), (0, 1.25, 0)),
        "face": shot([ghost(yaw=0)], (0.45, 1.95, -1.5), (0, 1.9, 0), 60),
        "robe": shot([ghost(yaw=0)], (1.0, 0.9, -1.9), (0, 0.75, 0.1), 60),
        "cast": shot([ghost(CAST), man], (1.3, 1.7, -2.9), (-0.35, 1.5, 0)),
        "above": shot([ghost(yaw=0)], (1.6, 3.2, -2.2), (0, 1.3, 0)),
    }
    for name, im in pics.items():
        im.save(out / f"{name}.png")
    ms.sheet([(n, pics[n]) for n in ("hero", "front", "side", "back")], out / "sheet_views.png")
    ms.sheet([(n, pics[n]) for n in ("face", "robe", "cast", "above")], out / "sheet_detail.png")
    skin.save(out / "skin.png")


LANG = {
    "block.mechanical.spirit_orb": "Spirit Orb",
    "block.mechanical.spirit_sigil": "Spirit Sigil",
    "block.mechanical.spirit_rune": "Spirit Rune",
    "entity.mechanical.spawn_spirit": "Spawn Spirit",
    "gui.mechanical.map.place.world_spawn": "Highwatch",
    "gui.mechanical.map.places.world_spawn": "Highwatch",
    "gui.mechanical.map.spawn_ground": "World Spawn ground",
    "gui.mechanical.spawn_protected": "The ground here is bound by old magic",
    "gui.mechanical.spawn_intro.title": "Welcome",
    "gui.mechanical.spawn_intro.speaks": "Keeper of the first light",
    "gui.mechanical.spawn_intro.road": "The road is long.",
    "gui.mechanical.spawn_intro.welcome": "Welcome to %s",
    "gui.mechanical.spawn_intro.continue": "Continue",
    "gui.mechanical.spawn_intro.choose": "Choose where your strength begins",
    "gui.mechanical.spawn_intro.left": "%s points left",
    "gui.mechanical.spawn_intro.confirm": "Confirm",
    "gui.mechanical.spawn_intro.reset": "Reset",
    "gui.mechanical.spawn_intro.ready": "All points given",
    "gui.mechanical.spawn_intro.spend": "Give all your points",
}


def lang():
    path = A / "lang/en_us.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    data.update(LANG)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")


if __name__ == "__main__":
    if "--shots" in sys.argv:  # pictures only: nothing in the mod is written
        shots(sys.argv[sys.argv.index("--shots") + 1])
    else:
        animated(orb_frames(), TEX / "block/spirit_orb.png", 4)
        sigil_textures()
        sigil_textures(rune_mask(), "spirit_rune", 0.35)
        block_models()
        spirit()
        lang()
    print("spawn monument ok")
