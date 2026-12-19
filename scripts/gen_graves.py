"""Graves and ghost form (#38, docs/graves-plan.md; graves/Graves.java, client/GhostClient.java).

Writes, all from code (pixel art painted here, no source images):
- textures/block/gravestone_{front,side,back,top,mound_top,mound_side,moss,tuft}.png and the Gravestone's block model
  (an old hewn headstone with a chipped, rounded top on a wider foot, a worn ring-cross and rune lines carved in its face,
  moss and lichen; in front a low mound of earth with grass, two field stones, a moss cushion and a grass tuft), its
  blockstate (4 facings) and item;
- textures/entity/ghost.png + ghost_glow.png: the player model in ghost form (64x64 player layout; translucent body in
  one saturated blue ramp, hood framing a pale face with bright eyes, hands lit, legs thinning out into wisps; the glow
  layer drawn additive: eyes, hands, the heart and the edges);
- mechanical:gravestone in #minecraft:wither_immune, dragon_immune and features_cannot_replace;
- the lang lines.
Run any time (no other generator writes these files): python scripts/gen_graves.py
"""
import json
import math
import random
from pathlib import Path

from PIL import Image
from model_zfix import defight_model  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A = RES / "assets/mechanical"
TEX = A / "textures"
LANG = A / "lang/en_us.json"


def hexc(s, a=255):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def save(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def write_json(path, data):
    data = defight_model(data)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8", newline="\n")


# ---------------------------------------------------------------- the gravestone (16x16 block textures)

STONE = [hexc("#34363b"), hexc("#46494f"), hexc("#5a5e65"), hexc("#6f737a"), hexc("#868a91"), hexc("#a0a4aa")]  # dark -> light
MOSS = [hexc("#2f3d1c"), hexc("#445824"), hexc("#5a742e"), hexc("#748f3b")]
LICHEN = [hexc("#a6a96c"), hexc("#b98a4e")]  # pale and rust-orange lichen spots
DIRT = [hexc("#33241a"), hexc("#46321f"), hexc("#584028"), hexc("#6b4f33")]
GRASS = [hexc("#3a5c22"), hexc("#4b722a"), hexc("#5e8a33"), hexc("#76a33e")]


def stone_base(rng, edge=True):
    """Weathered hewn stone: 2x2 blotches of grey around the middle of the ramp, a few pits, darker at the edges."""
    im = Image.new("RGBA", (16, 16))
    px = im.load()
    blot = {(bx, by): rng.choice((2, 3, 3, 3, 3, 4)) for bx in range(8) for by in range(8)}
    for y in range(16):
        for x in range(16):
            v = blot[(x // 2, y // 2)]
            if rng.random() < 0.07:
                v += rng.choice((-1, 1))
            if edge and (x in (0, 15) or y in (0, 15)):
                v -= 1
            px[x, y] = STONE[max(0, min(5, v))]
    for _ in range(5):  # pits worn in by rain
        x, y = rng.randrange(1, 15), rng.randrange(1, 15)
        px[x, y] = STONE[1]
    return im, px


def moss_from_bottom(px, rng, height, left=0, right=16, creep=None):
    """Moss grown up from the ground, ragged on top; {creep}: a column it climbs higher."""
    for x in range(left, right):
        h = height + rng.choice((-1, 0, 0, 1))
        if creep is not None and abs(x - creep) <= 1:
            h += 3 - abs(x - creep) * 2
        for y in range(16 - max(0, h), 16):
            d = 16 - y
            px[x, y] = MOSS[max(0, min(3, 3 - d // 2 + rng.choice((-1, 0, 0))))]


def lichen(px, rng, n):
    for _ in range(n):
        x, y = rng.randrange(1, 15), rng.randrange(1, 13)
        c = LICHEN[0] if rng.random() < 0.7 else LICHEN[1]
        px[x, y] = c
        if rng.random() < 0.5 and x < 15:
            px[x + 1, y] = c


def crack(px, rng, x, y, n):
    for _ in range(n):
        px[x, y] = STONE[0]
        x += rng.choice((-1, 0, 1))
        y += 1
        if not (0 <= x < 16 and 0 <= y < 16):
            break


def carve(px, cut, rng, worn=0.1):
    """Carved lines: dark cuts with a lit lip under each, some filled in by the weather (only a shallow groove left)."""
    for x, y in cut:
        px[x, y] = STONE[2] if rng.random() < worn else STONE[0]
    for x, y in cut:
        if y + 1 < 16 and (x, y + 1) not in cut:
            px[x, y + 1] = STONE[4]


def gravestone_front(rng):
    """The carved face (the headstone's front shows columns 3-12, rows 3-15): a ring-cross worn soft by the rain, two
    lines of runes nobody can read any more, moss climbing from the foot and lichen on the shoulders."""
    im, px = stone_base(rng, edge=False)
    # a ring-cross: the shaft and arms one pixel wide, the ring round where they cross
    cut = {(8, y) for y in range(4, 12)} | {(x, 7) for x in range(5, 12)}
    cut |= {(6, 5), (7, 4), (9, 4), (10, 5), (10, 9), (9, 10), (7, 10), (6, 9)}
    carve(px, cut, rng)
    runes = set()  # two lines of runes nobody can read any more
    for row, spans in ((13, ((4, 5), (7, 7), (9, 11))), (15, ((5, 6), (8, 10)))):
        for a, b in spans:
            runes |= {(x, row) for x in range(a, b + 1)}
    carve(px, runes, rng, 0.3)
    moss_from_bottom(px, rng, 1, creep=4)
    lichen(px, rng, 4)
    for x, y in ((3, 3), (4, 3), (12, 4), (11, 3)):
        px[x, y] = LICHEN[0]
    return im


def gravestone_side(rng, n_moss=2, crack_at=None):
    im, px = stone_base(rng)
    moss_from_bottom(px, rng, n_moss, creep=rng.randrange(3, 13))
    lichen(px, rng, 3)
    if crack_at:
        crack(px, rng, *crack_at, 6)
    return im


def gravestone_top(rng):
    im, px = stone_base(rng)
    for y in range(16):  # the crown worn smooth and pale
        for x in range(16):
            if px[x, y] == STONE[2] and rng.random() < 0.4:
                px[x, y] = STONE[3]
    for x, y in ((9, 6), (10, 6), (10, 7), (11, 7), (9, 7)):
        px[x, y] = MOSS[2]
    px[10, 5] = MOSS[3]
    px[4, 9] = LICHEN[1]
    return im


def gravestone_moss():
    """A thick cushion of moss."""
    rng = random.Random(77)
    im = Image.new("RGBA", (16, 16))
    px = im.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = MOSS[rng.choice((1, 2, 2, 3))] if (x + y * 3) % 5 else MOSS[0]
    return im


def mound_top(rng):
    """Earth heaped over a grave: dark soil, short grass grown back in tufts, pebbles, a fallen leaf."""
    im = Image.new("RGBA", (16, 16))
    px = im.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = DIRT[rng.choice((1, 1, 2, 2, 3, 0))]
    for _ in range(16):  # grass grown back in tufts
        x, y = rng.randrange(0, 16), rng.randrange(0, 16)
        for dx, dy in ((0, 0), (1, 0), (0, 1), (-1, 0), (0, -1)):
            if 0 <= x + dx < 16 and 0 <= y + dy < 16 and rng.random() < 0.8:
                px[x + dx, y + dy] = GRASS[rng.randrange(4)]
    for x, y in ((5, 7), (11, 3), (3, 12)):  # pebbles
        px[x, y] = STONE[4]
        px[x, y + 1] = STONE[2]
    px[9, 10] = hexc("#8a5a26")
    px[10, 10] = hexc("#6e4419")
    return im


def mound_side(rng):
    """The mound's flank: soil with roots, grass hanging over the top edge."""
    im = Image.new("RGBA", (16, 16))
    px = im.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = DIRT[max(0, min(3, rng.choice((1, 2, 2, 3)) - (1 if y > 11 else 0)))]
    for x in range(16):
        for y in range(rng.choice((1, 2, 2, 3))):
            px[x, y] = GRASS[rng.choice((1, 2, 2, 3)) if y == 0 else rng.choice((0, 1))]
    for x, y in ((3, 6), (4, 7), (12, 9), (11, 10)):
        px[x, y] = hexc("#7a6040")  # pale root ends
    return im


def tuft():
    """A tuft of long grass (cutout)."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    for x, top, lean in ((2, 9, 0), (4, 5, 1), (6, 7, 0), (8, 3, -1), (10, 6, 1), (12, 8, 0), (13, 10, -1)):
        for y in range(top, 16):
            xx = x + (lean if y < top + 3 else 0)
            px[xx, y] = GRASS[3] if y < top + 2 else GRASS[2] if y < 12 else GRASS[1]
    return im


def gravestone():
    rng = random.Random(3838)
    save(gravestone_front(rng), TEX / "block/gravestone_front.png")
    save(gravestone_side(rng, 2), TEX / "block/gravestone_side.png")
    save(gravestone_side(rng, 3, crack_at=(9, 2)), TEX / "block/gravestone_back.png")
    save(gravestone_top(rng), TEX / "block/gravestone_top.png")
    save(mound_top(rng), TEX / "block/gravestone_mound_top.png")
    save(mound_side(rng), TEX / "block/gravestone_mound_side.png")
    save(gravestone_moss(), TEX / "block/gravestone_moss.png")
    save(tuft(), TEX / "block/gravestone_tuft.png")
    t = {k: f"mechanical:block/gravestone_{k}" for k in ("front", "side", "back", "top", "mound_top", "mound_side", "moss", "tuft")}
    t["particle"] = t["side"]

    def f(tex, **kw):
        return {"texture": "#" + tex, **kw}

    def stone(fr, to, front="front", up=True):
        """A piece of the headstone (UVs from its position, so the carving runs on over the pieces)."""
        faces = {"north": f(front), "south": f("back"), "east": f("side"), "west": f("side")}
        if up:
            faces["up"] = f("top")
        return {"from": fr, "to": to, "faces": faces}

    def plain(fr, to, side, top):
        return {"from": fr, "to": to, "faces": {"north": f(side), "south": f(side), "east": f(side), "west": f(side), "up": f(top),
                                                 "down": f(side)}}

    # facing north (the carved face and the mound towards low z). The foot, the slab, then the top stepped in to a round
    # crown, chipped lower on its right shoulder
    els = [
        {"from": [2, 0, 10.5], "to": [14, 2, 15], "faces": {"north": f("side"), "south": f("back"), "east": f("side"), "west": f("side"),
                                                              "up": f("top"), "down": f("side")}},
        stone([3, 2, 11.5], [13, 10, 14]),
        stone([3, 10, 11.5], [12.5, 11, 14]),
        stone([3.5, 11, 11.5], [12, 12, 14]),
        stone([4.5, 12, 11.5], [11, 12.75, 14]),
        stone([5.5, 12.75, 11.5], [10, 13.5, 14]),
        # the mound, and its crown
        plain([3, 0, 1.5], [13, 2, 10.5], "mound_side", "mound_top"),
        plain([4, 2, 2.5], [12, 3, 9.5], "mound_side", "mound_top"),
        plain([5, 3, 3.5], [11, 3.5, 8.5], "mound_side", "mound_top"),
        # two field stones laid at the mound's edge, a moss cushion on the foot
        plain([2.25, 0, 2], [3.75, 1, 3.5], "side", "top"),
        plain([12.25, 0, 7.5], [14, 1.25, 9.25], "side", "top"),
        plain([2, 2, 12.5], [5.5, 2.75, 15], "moss", "moss"),
        plain([10.5, 10, 12], [12.5, 10.5, 13.5], "moss", "moss"),
    ]
    for rot_axis_face in (("north", "south"), ("east", "west")):  # a tuft of grass by the foot: two crossed planes
        if rot_axis_face[0] == "north":
            fr, to = [12, 0, 10.25], [15, 3.5, 10.25]
        else:
            fr, to = [13.5, 0, 8.75], [13.5, 3.5, 11.75]
        els.append({"from": fr, "to": to, "shade": False,
                    "rotation": {"origin": [13.5, 0, 10.25], "axis": "y", "angle": 45},
                    "faces": {rot_axis_face[0]: f("tuft", uv=[0, 0, 16, 16]), rot_axis_face[1]: f("tuft", uv=[0, 0, 16, 16])}})
    write_json(A / "models/block/gravestone.json", {"parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": t,
                                                    "elements": els, "ambientocclusion": True})
    write_json(A / "blockstates/gravestone.json", {"variants": {
        f"facing={d}": {"model": "mechanical:block/gravestone", **({"y": y} if y else {})}
        for d, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    write_json(A / "items/gravestone.json", {"model": {"type": "minecraft:model", "model": "mechanical:block/gravestone"}})


# ---------------------------------------------------------------- the ghost (64x64 player layout)

GH = [(12, 40, 92), (26, 84, 160), (52, 128, 214), (110, 180, 240), (184, 224, 255), (236, 248, 255)]  # deep -> pale blue-white


def box_faces(u, v, w, h, d):
    """Where each face of a model box (w x h x d at u, v) lies on the texture: name -> (x, y, width, height)."""
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h), "front": (u + d, v + d, w, h),
            "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}


def paint(px, u, v, w, h, d, fn):
    """fn(face, x, y, fw, fh) -> (r, g, b, a) or None for each pixel of each face."""
    for face, (x0, y0, fw, fh) in box_faces(u, v, w, h, d).items():
        for y in range(fh):
            for x in range(fw):
                c = fn(face, x, y, fw, fh)
                if c is not None:
                    px[x0 + x, y0 + y] = c


def rgba(c, a):
    return (c[0], c[1], c[2], max(0, min(255, int(a))))


def lerp(c1, c2, t):
    return tuple(int(c1[i] + (c2[i] - c1[i]) * t) for i in range(3))


def ghost():
    rng = random.Random(4242)
    base = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    glow = Image.new("RGBA", (64, 64), (0, 0, 0, 255))
    bp, gp = base.load(), glow.load()

    def g(c, k=1.0):
        return (int(c[0] * k), int(c[1] * k), int(c[2] * k), 255)

    # head: a hood (deep blue, lit at its rim) framing a pale face with bright eyes under darker lids and a soft mouth
    def head(face, x, y, fw, fh):
        edge = x in (0, fw - 1) or y in (0, fh - 1)
        if face == "front":
            hood = y <= 1 or x == 0 or x == 7 or (y == 2 and x in (1, 6))
            if hood:
                return rgba(GH[2] if y == 0 or x in (0, 7) else GH[1], 230)
            if y == 4 and x in (2, 5):
                return rgba(GH[5], 255)  # the eyes
            if y == 4 and x in (1, 6) or y == 3 and x in (2, 5):
                return rgba(GH[2], 235)  # lids and the eyes' dark corners
            if y == 6 and x in (3, 4):
                return rgba(GH[2], 220)  # the mouth
            return rgba(GH[4] if y < 6 else GH[3], 215 - 10 * (y > 5))
        if face == "bottom":
            return rgba(GH[1], 120)
        if face == "top":
            return rgba(GH[2] if edge or 3 <= x <= 4 else GH[1], 225)
        # the hood's sides and back: lit at the rim, falling in two soft folds, darker towards the neck
        fold = x in (2, 5) and y >= 3
        return rgba(GH[2] if edge or fold else GH[1] if y < 6 else GH[0], 225 - 8 * (y >= 6))

    paint(bp, 0, 0, 8, 8, 8, head)

    def head_glow(face, x, y, fw, fh):
        if face == "front":
            if y == 4 and x in (2, 5):
                return g((210, 245, 255))
            if y in (3, 5) and x in (2, 5) or y == 4 and x in (1, 3, 4, 6):
                return g(GH[2], 0.55)  # the light round the eyes
            if y == 0 or x in (0, 7):
                return g(GH[3], 0.6)  # the hood's rim
            return None
        if face == "bottom":
            return None
        if x in (0, fw - 1) or y == 0:
            return g(GH[3], 0.45)
        return None

    paint(gp, 0, 0, 8, 8, 8, head_glow)

    # the hood's halo (the hat layer, a little larger): only its rim, faint
    def halo(face, x, y, fw, fh):
        if face == "bottom" or face == "front" and 1 <= y and 1 <= x <= fw - 2:
            return None
        if x in (0, fw - 1) or y in (0, fh - 1):
            return rgba(GH[3], 70)
        return rgba(GH[2], 22) if face != "front" else None

    paint(bp, 32, 0, 8, 8, 8, halo)
    paint(gp, 32, 0, 8, 8, 8, lambda f, x, y, fw, fh: None if f in ("bottom", "front") or not (x in (0, fw - 1) or y == 0) else g(GH[3], 0.35))

    # body: a robe, lighter down the middle, a heart of light in the chest, thinning out at the hem
    hem = [rng.choice((9, 10, 10, 11, 12)) for _ in range(8)]

    def body(face, x, y, fw, fh):
        if face in ("top", "bottom"):
            return rgba(GH[1], 150 if face == "top" else 0)
        col = hem[x % 8]
        if y > col:
            return None if y > col + 1 else rgba(GH[3], 60)
        mid = 1 - abs((x + 0.5) / fw - 0.5) * 2
        c = lerp(GH[1], GH[3], 0.25 + 0.6 * mid) if face == "front" else lerp(GH[1], GH[2], 0.5 * mid)
        if face == "front" and 3 <= y <= 5 and 3 <= x <= 4:
            c = GH[4]
        a = 205 - y * 7
        if x in (0, fw - 1):
            c, a = GH[2], a + 15
        return rgba(c, a)

    paint(bp, 16, 16, 8, 12, 4, body)

    def body_glow(face, x, y, fw, fh):
        if face in ("top", "bottom") or y > hem[x % 8]:
            return None
        if face == "front" and 2 <= y <= 6 and 2 <= x <= 5:
            k = 1 - (abs(x - 3.5) + abs(y - 4)) / 5
            return g(GH[3], max(0.15, k))
        if x in (0, fw - 1):
            return g(GH[2], 0.4)
        return None

    paint(gp, 16, 16, 8, 12, 4, body_glow)

    # arms: sleeves of the same stuff, the hands (the bottom four rows and the bottom face) pale and lit
    def arm(face, x, y, fw, fh):
        if face == "top":
            return rgba(GH[1], 170)
        if face == "bottom":
            return rgba(GH[5], 240)
        if y >= 8:
            return rgba(lerp(GH[3], GH[5], (y - 8) / 3), 200 + (y - 8) * 12)
        return rgba(GH[2] if x in (0, fw - 1) else GH[1], 190 - y * 4)

    def arm_glow(face, x, y, fw, fh):
        if face == "bottom":
            return g((200, 236, 255))
        if face != "top" and y >= 8:
            return g(lerp(GH[2], GH[5], (y - 8) / 3), 0.5 + 0.15 * (y - 8))
        if face != "top" and x in (0, fw - 1):
            return g(GH[2], 0.3)
        return None

    for u, v in ((40, 16), (32, 48)):
        paint(bp, u, v, 4, 12, 4, arm)
        paint(gp, u, v, 4, 12, 4, arm_glow)

    # legs: mist that thins out and is gone before the feet, some strands reaching further down than others
    def legs(seed):
        r = random.Random(seed)
        reach = [r.choice((5, 6, 7, 7, 8, 10)) for _ in range(16)]

        def leg(face, x, y, fw, fh):
            if face in ("bottom",):
                return None
            if face == "top":
                return rgba(GH[1], 140)
            col = reach[(x + {"front": 0, "right": 4, "back": 8, "left": 12}[face]) % 16]
            if y > col:
                return None
            t = y / max(1, col)
            return rgba(lerp(GH[2], GH[4], t), 170 * (1 - t) ** 1.3 + 15)

        def leg_glow(face, x, y, fw, fh):
            if face in ("top", "bottom"):
                return None
            col = reach[(x + {"front": 0, "right": 4, "back": 8, "left": 12}[face]) % 16]
            if y > col or y < col - 2:
                return None
            return g(GH[3], 0.25)  # the strands' ends catch the light

        return leg, leg_glow

    for (u, v), seed in (((0, 16), 1), ((16, 48), 2)):
        leg, leg_glow = legs(seed)
        paint(bp, u, v, 4, 12, 4, leg)
        paint(gp, u, v, 4, 12, 4, leg_glow)

    save(base, TEX / "entity/ghost.png")
    save(glow, TEX / "entity/ghost_glow.png")


# ---------------------------------------------------------------- lang

KEYS = {
    "block.mechanical.gravestone": "Gravestone",
    "message.mechanical.grave.buried": "Everything you carried lies in your Gravestone at %s %s %s. As a ghost, follow the lights to it.",
    "message.mechanical.grave.not_yours": "This is the grave of %s. What lies in it is not yours.",
    "message.mechanical.grave.nameless": "An old grave. Whoever lies here is long forgotten.",
    "message.mechanical.grave.claimed": "You take back what was yours",
    "message.mechanical.downed.ghost": "You wake as a ghost: creatures don't see you, and lights lead you to your grave until you are hurt or touch something",
    "message.mechanical.downed.ghost_end": "You are flesh again",
}


def tags():
    """Withers, the dragon and worldgen features leave a grave be (it can't be broken either)."""
    for name in ("wither_immune", "dragon_immune", "features_cannot_replace"):
        path = RES / f"data/minecraft/tags/block/{name}.json"
        tag = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"replace": False, "values": []}
        if "mechanical:gravestone" not in tag["values"]:
            tag["values"].append("mechanical:gravestone")
            write_json(path, tag)


def lang():
    data = json.loads(LANG.read_text(encoding="utf-8"))
    data.update(KEYS)
    LANG.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__":
    gravestone()
    ghost()
    tags()
    lang()
    print("graves:", len(KEYS), "lang keys")
