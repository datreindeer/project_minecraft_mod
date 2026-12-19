"""The Stone Watchers (people/StoneWatchers.java) and the magic of their stones. Writes:
- textures: per waystone look the pulsing gem and its light rays (the stone's model, gen_waystone.py, wears them), the nine
  tiles of the animated rune circle (waystone_sigil), the pylon's floating crystal and glowing band; the rune spark
  particle's frames; the magic items and spawn egg; per look the Watcher's skin and its full-bright glow
- blockstates and models of waystone_sigil and waystone_pylon, item models, particle jsons, lang, block tags
- client/people/StoneWatcherGeometry.java: the Watcher's boxes, which the skins are painted for
Run after gen_waystone_textures.py (the platform is carved from the stones' own textures), before gen_block_items.
Run: python scripts/gen_stone_watchers.py
"""
import json
import math
import random
from pathlib import Path

from PIL import Image

from box_paint import Model, java_method, lit, pack, paint, shade, write_java
from gen_waystone_textures import LOOKS, mix, clamp
from model_zfix import defight_model  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TEX = A / "textures"
M = "mechanical:"
WHITE = (255, 255, 255)
GOLD = [(104, 76, 30), (170, 128, 48), (222, 180, 78), (252, 226, 140)]


def write(path, obj):
    obj = defight_model(obj)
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


def glowing(glow, t):
    """The look's glow at brightness t: 0 deep and dim, 0.6 the colour itself, 1 nearly white."""
    if t < 0.6:
        return clamp(mix(shade(glow, 0.35), glow, t / 0.6))
    return clamp(mix(glow, WHITE, (t - 0.6) / 0.4 * 0.85))


# ---------------------------------------------------------------- the gem

def vivid(c):
    """The colour pushed away from grey, so a pale glow still reads as a coloured jewel."""
    mean = sum(c) / 3
    return clamp(tuple((mean + (v - mean) * 1.7) * 0.92 for v in c))


def gem(glow, frames=16):
    """The cut stone: eight facets round a bright heart, the light going round them while the whole gem swells."""
    out = []
    glow = vivid(glow)
    for f in range(frames):
        im = Image.new("RGBA", (16, 16))
        swell = 0.5 + 0.5 * math.sin(2 * math.pi * f / frames)
        for y in range(16):
            for x in range(16):
                dx, dy = x - 7.5, y - 7.5
                r = math.hypot(dx, dy)
                sector = int((math.atan2(dy, dx) + math.pi) / (math.pi / 4)) % 8
                turn = 0.5 + 0.5 * math.cos(2 * math.pi * (sector / 8 - f / frames))
                t = 0.08 + 0.36 * turn + 0.16 * swell + (0.16 if sector % 2 else 0)
                if r < 1.8:
                    t = 0.78 + 0.22 * swell
                elif abs(max(abs(dx), abs(dy)) - 4.5) < 0.6:
                    t += 0.3  # the edge of the table facet
                im.putpixel((x, y), (*glowing(glow, min(1.0, t)), 255))
        sx, sy = [(6, 6), (9, 7), (8, 9), (6, 8)][f * 4 // frames]
        if f % 4 < 2:
            for p in ((sx, sy), (sx - 1, sy), (sx + 1, sy), (sx, sy - 1), (sx, sy + 1)):
                im.putpixel(p, (255, 255, 255, 255))
        out.append(im)
    return out


def rays(glow, frames=16):
    """The light round the gem (cutout pixels): eight rays that reach out and draw back, motes riding past their ends."""
    out = []
    for f in range(frames):
        im = Image.new("RGBA", (16, 16))
        phase = f / frames
        for k in range(8):
            ax, ay = [(1, 0), (1, 1), (0, 1), (-1, 1), (-1, 0), (-1, -1), (0, -1), (1, -1)][k]
            reach = 5.2 + 2.3 * math.sin(2 * math.pi * (phase + (0.5 if k % 2 else 0)))
            if k % 2:
                reach *= 0.72
            for step in range(3, 9):
                if step > reach:
                    break
                x, y = int(7.5 + ax * step + 0.5 * (ax > 0) - 0.5 * (ax < 0)), int(7.5 + ay * step + 0.5 * (ay > 0) - 0.5 * (ay < 0))
                if 0 <= x < 16 and 0 <= y < 16 and (step < reach - 1.5 or step % 2 == 0):
                    im.putpixel((x, y), (*glowing(glow, 0.95 - step * 0.07), 255))
        for k in range(3):
            a, r = 2 * math.pi * (k / 3 + phase / 3) + 0.4, 6.8
            x, y = int(7.5 + math.cos(a) * r + 0.5), int(7.5 + math.sin(a) * r + 0.5)
            if 0 <= x < 16 and 0 <= y < 16:
                im.putpixel((x, y), (*glowing(glow, 0.9), 255))
        out.append(im)
    return out


def socket():
    """Old gold: the claws and bezel the gem sits in."""
    rng = random.Random(7)
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            i = 3 if y % 4 == 0 else 0 if y % 4 == 3 else 2 if (x + y) % 3 else 1
            im.putpixel((x, y), (*shade(GOLD[i], 0.92 + rng.random() * 0.16), 255))
    return im


# ---------------------------------------------------------------- the platform: rune circle 80 x 80, steps, plinths

SIZE, MID = 80, 39.5
GLYPHS = [["#.#", "###", "#.#", "#.#"], ["##.", "#.#", "##.", "#.#"], ["#.#", ".#.", ".#.", "#.#"], [".#.", "###", ".#.", ".#."],
          ["#..", "##.", "#.#", "#.."], [".#.", "#.#", "#.#", ".#."], ["###", ".#.", "#.#", "###"], ["#.#", "#.#", ".#.", ".#."]]


def slab_stone(look, f=0.74):
    """A texel of the platform's dressed stone: the stone's own, a shade darker so the light in it carries."""
    side = Image.open(TEX / f"block/waystone_{look}_side.png").convert("RGBA").load()

    def at(x, y, more=1.0):
        return shade(side[x % 16, y % 16], f * more)

    return at


def seg(px, py, ax, ay, bx, by):
    dx, dy = bx - ax, by - ay
    t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)))
    return math.hypot(px - ax - t * dx, py - ay - t * dy)


def floor_stone(look):
    """The carved floor: flagstones laid in rings and wedges, two rings of old gold, the corners in squared blocks."""
    stone = slab_stone(look)
    im = Image.new("RGBA", (SIZE, SIZE))
    for y in range(SIZE):
        for x in range(SIZE):
            dx, dy = x - MID, y - MID
            r, a = math.hypot(dx, dy), (math.atan2(dy, dx) / (2 * math.pi)) % 1
            if r < 39:
                band = 0 if r < 15 else 1 if r < 27.5 else 2
                wedges = (8, 16, 24)[band]
                turn = (a * wedges + (0.5 if band == 1 else 0)) % 1
                tone = 1.0 + 0.09 * (int(a * wedges + band) % 3 - 1)
                joint = abs(r - 15) < 0.6 or abs(r - 27.5) < 0.6 or turn / wedges * 2 * math.pi * r < 0.9
                c = stone(x, y, 0.62 if joint else tone)
                if not joint and (abs(r - 16) < 0.5 or abs(r - 28.5) < 0.5):
                    c = stone(x, y, tone * 1.22)  # the lit edge of a flag
                for ring in (27.5, 38.2):
                    if abs(r - ring) < 0.8:
                        c = shade(GOLD[2 if (x + y) % 5 else 3] if r < ring else GOLD[1], 0.95)
            else:
                joint = x % 8 == 0 or y % 8 == 0
                c = stone(x, y, 0.68 if joint else 0.92)
                if abs(r - 39.4) < 0.5:
                    c = shade(c, 0.6)
            im.putpixel((x, y), (*c, 255))
    return im


def sigil_pattern():
    """{(x, y): (kind, angle 0..1, radius)} of every pixel of light: rings, runes, an eight-pointed star, and the four
    channels that carry the pylons' power in from the corners."""
    out = {}
    star = []
    for turn in (0.0, 0.125):  # two squares, one turned half a corner
        pts = [(MID + 25.5 * math.cos(2 * math.pi * (turn + k / 4)), MID + 25.5 * math.sin(2 * math.pi * (turn + k / 4))) for k in range(4)]
        star += [(*pts[k], *pts[(k + 1) % 4]) for k in range(4)]
    for y in range(SIZE):
        for x in range(SIZE):
            r = math.hypot(x - MID, y - MID)
            a = (math.atan2(y - MID, x - MID) / (2 * math.pi)) % 1
            diagonal = abs(abs(x - MID) - abs(y - MID))
            if 35.4 <= r < 36.7:
                out[x, y] = ("outer", a, r)
            elif 13.2 <= r < 14.6:
                out[x, y] = ("inner", a, r)
            elif 28.5 <= r and 0.9 <= diagonal < 2.3 and min(abs(x - MID), abs(y - MID)) < 24:
                out[x, y] = ("conduit", a, r)
            elif 14.6 <= r < 27 and diagonal < 0.8:
                out[x, y] = ("conduit", a, r)
            elif 14.6 <= r < 26.5 and min(seg(x, y, *line) for line in star) < 0.6:
                out[x, y] = ("star", a, r)
    for k in range(16):
        if k % 4 == 2:
            continue  # the channels pass there
        a = k / 16 * 2 * math.pi
        gx, gy = round(MID + math.cos(a) * 31.8 - 1), round(MID + math.sin(a) * 31.8 - 1.5)
        for j, row in enumerate(GLYPHS[k % 8]):
            for i, ch in enumerate(row):
                if ch == "#":
                    out[gx + i, gy + j] = ("rune", k / 16, 31.8)
    return out


def sigil(look, frames=24):
    """(carved floor, glow frames): comets round the rings, runes waking in turn, light running in along the channels."""
    glow = LOOKS[look][5]
    floor = floor_stone(look)
    pattern = sigil_pattern()
    px = floor.load()
    for (x, y) in pattern:
        px[x, y] = (*shade(px[x, y], 0.42), 255)
        if y + 1 < SIZE and (x, y + 1) not in pattern:  # the lit lower lip of the groove
            px[x, y + 1] = (*shade(px[x, y + 1], 1.25), 255)
    out = []
    for f in range(frames):
        t = f / frames
        im = Image.new("RGBA", (SIZE, SIZE))
        for (x, y), (kind, a, r) in pattern.items():
            if kind == "outer":
                b = 0.28 + 0.72 * (1 - ((t - a) % 0.5) / 0.5) ** 3
            elif kind == "inner":
                b = 0.35 + 0.6 * (1 - ((a + 2 * t) % 0.5) / 0.5) ** 2
            elif kind == "conduit":  # bright beads running from the corners to the stone
                b = 0.3 + 0.7 * max(0.0, math.cos(2 * math.pi * (r / 11 + 2 * t))) ** 3
            elif kind == "star":
                b = 0.26 + 0.34 * (0.5 + 0.5 * math.sin(2 * math.pi * (t - r / 30)))
            else:
                b = 0.35 + 0.65 * max(0.0, 1 - min((t - a) % 1, (a - t) % 1) * 5)
            im.putpixel((x, y), (*glowing(glow, b), 255))
        out.append(im)
    return floor, out


def step_art(look, frames=16):
    """The step: (top, face) and their glow frames. The top's outer edge (north) carries a gold lip; the face below it
    a band of runes lit one after another."""
    stone = slab_stone(look, 0.8)
    glow = LOOKS[look][5]
    top, front = Image.new("RGBA", (16, 16)), Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            joint = x == 0 or y == 6 or (y > 6 and x == 8)
            c = stone(x, y, 0.64 if joint else 1.16 if x == 1 or y == 7 else 1.0)
            if y in (1, 2):
                c = GOLD[3 if y == 1 and x % 5 else 2 if y == 1 else 1]
            top.putpixel((x, y), (*c, 255))
            # the lower half of the texture is what the half-block's sides show
            c = stone(x, y + 5, 0.62 if x == 0 or y >= 15 else 0.9)
            if y == 8:
                c = GOLD[2 if x % 4 else 3]
            elif y == 9:
                c = GOLD[0]
            front.putpixel((x, y), (*c, 255))
    strokes = {}
    for n, left in enumerate((2, 7, 12)):
        for j, row in enumerate(GLYPHS[(n * 3 + 1) % 8]):
            for i, ch in enumerate(row):
                if ch == "#":
                    strokes[left + i, 10 + j] = n
    for (x, y) in strokes:
        front.putpixel((x, y), (*shade(front.getpixel((x, y)), 0.45), 255))
    studs = [(3, 4), (4, 4), (11, 4), (12, 4), (4, 11), (3, 12), (4, 12), (5, 12), (4, 13), (12, 11), (11, 12), (12, 12), (13, 12), (12, 13)]
    top_frames, front_frames = [], []
    for f in range(frames):
        t = f / frames
        a, b = Image.new("RGBA", (16, 16)), Image.new("RGBA", (16, 16))
        for x, y in studs:
            a.putpixel((x, y), (*glowing(glow, 0.4 + 0.5 * (0.5 + 0.5 * math.sin(2 * math.pi * (t + (x > 8) * 0.5)))), 255))
        for (x, y), n in strokes.items():
            b.putpixel((x, y), (*glowing(glow, 0.38 + 0.55 * max(0.0, math.cos(2 * math.pi * (t - n / 3))) ** 2), 255))
        top_frames.append(a)
        front_frames.append(b)
    return top, top_frames, front, front_frames


def plinth_art(look, frames=16):
    """The plinth: (top, side) and the side's glow frames: gold-bound corners and a cut eye of the stone's light."""
    stone = slab_stone(look, 0.84)
    glow = vivid(LOOKS[look][5])
    top, side = Image.new("RGBA", (16, 16)), Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            r = max(abs(x - 7.5), abs(y - 7.5))
            c = stone(x, y, 0.65 if 5 < r < 6 else 1.18 if 4 < r < 5 else 1.0)
            if r > 7:
                c = GOLD[2 if (x + y) % 4 else 3]
            top.putpixel((x, y), (*c, 255))
            c = stone(x, y, 1.0)
            if y in (0, 1, 14, 15):
                c = GOLD[(3, 1, 2, 0)[(0, 1, 14, 15).index(y)]]
            elif x in (0, 1, 14, 15):
                c = stone(x, y, 1.2 if x in (0, 14) else 0.7)
            d = abs(x - 7.5) + abs(y - 7.5)
            if 4 < d <= 6:
                c = GOLD[2 if y < 8 else 1]
            elif d <= 4:
                c = shade(stone(x, y), 0.4)
            side.putpixel((x, y), (*c, 255))
    out = []
    for f in range(frames):
        swell = 0.5 + 0.5 * math.sin(2 * math.pi * f / frames)
        im = Image.new("RGBA", (16, 16))
        for y in range(16):
            for x in range(16):
                d = abs(x - 7.5) + abs(y - 7.5)
                if d <= 3:
                    facet = 0.12 if (x < 8) == (y < 8) else 0.0
                    im.putpixel((x, y), (*glowing(glow, min(1.0, 0.35 + 0.3 * swell + facet + (0.3 if d <= 1 else 0))), 255))
                elif x in (3, 12) and 5 <= y <= 10:
                    im.putpixel((x, y), (*glowing(glow, 0.3 + 0.5 * max(0.0, math.cos(2 * math.pi * (f / frames - y / 6))) ** 2), 255))
        out.append(im)
    return top, side, out


def beam_texture():
    """The pylon beam (tinted when drawn): a bright thread with knots of light that scroll along it."""
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            v = 150 + 105 * max(0.0, math.cos(2 * math.pi * (y / 8 + x / 16))) ** 2
            im.putpixel((x, y), (int(v), int(v), int(v), 255))
    return im


def platform_textures():
    for look, colours in LOOKS.items():
        glow = colours[5]
        animated(gem(glow), TEX / f"block/waystone_gem_{look}.png", 3)
        animated(rays(glow), TEX / f"block/waystone_rays_{look}.png", 2, False)
        floor, frames = sigil(look)
        for tile in range(25):
            box = (tile % 5 * 16, tile // 5 * 16, tile % 5 * 16 + 16, tile // 5 * 16 + 16)
            save(floor.crop(box), TEX / f"block/waystone_sigil_{look}_{tile}.png")
            animated([f.crop(box) for f in frames], TEX / f"block/waystone_sigil_glow_{look}_{tile}.png", 3)
        top, top_frames, front, front_frames = step_art(look)
        save(top, TEX / f"block/waystone_step_top_{look}.png")
        animated(top_frames, TEX / f"block/waystone_step_top_glow_{look}.png", 3)
        save(front, TEX / f"block/waystone_step_face_{look}.png")
        animated(front_frames, TEX / f"block/waystone_step_face_glow_{look}.png", 3)
        top, side, side_frames = plinth_art(look)
        save(top, TEX / f"block/waystone_plinth_top_{look}.png")
        save(side, TEX / f"block/waystone_plinth_side_{look}.png")
        animated(side_frames, TEX / f"block/waystone_plinth_glow_{look}.png", 3)
        band = []
        for f in range(16):
            im = Image.new("RGBA", (16, 16))
            for x in range(16):
                b = 0.3 + 0.7 * max(0.0, math.cos(2 * math.pi * (x / 8 - f / 16))) ** 3
                for y in (6, 9):
                    im.putpixel((x, y), (*glowing(glow, b * 0.8), 255))
                if x % 4 in (1, 2):
                    for y in (7, 8):
                        if (x % 4 == 1) == (y == 7):
                            im.putpixel((x, y), (*glowing(glow, b), 255))
            band.append(im)
        animated(band, TEX / f"block/waystone_band_{look}.png", 3)
    save(socket(), TEX / "block/waystone_gem_socket.png")
    save(beam_texture(), TEX / "entity/waystone_beam.png")


# ---------------------------------------------------------------- models

def face(tex, uv=None):
    return {"texture": tex} if uv is None else {"uv": uv, "texture": tex}


def cuboid(frm, to, tex, glow=False, faces="nsewud", **extra):
    names = {"n": "north", "s": "south", "e": "east", "w": "west", "u": "up", "d": "down"}
    e = {"from": frm, "to": to, "faces": {names[k]: face(tex) for k in faces}, **extra}
    if glow:
        e.update(light_emission=15, shade=False)
    return e


def block_models():
    sigils, pylons, steps, plinths = {}, {}, {}, {}
    for look in LOOKS:
        for tile in range(25):
            side = f"{M}block/waystone_{look}_side"
            over = {"from": [0, 16.02, 0], "to": [16, 16.02, 16], "light_emission": 15, "shade": False,
                    "faces": {"up": face("#glow", [0, 0, 16, 16])}}
            stone = cuboid([0, 0, 0], [16, 16, 16], "#side")
            stone["faces"]["up"] = face("#top")
            for name, f in stone["faces"].items():
                f["cullface"] = name
            write(A / f"models/block/waystone_sigil_{look}_{tile}.json", {
                "parent": "minecraft:block/block",
                "textures": {"particle": side, "side": side, "top": f"{M}block/waystone_sigil_{look}_{tile}",
                             "glow": f"{M}block/waystone_sigil_glow_{look}_{tile}"},
                "elements": [stone, over]})
            sigils[f"look={look},tile={tile}"] = {"model": f"{M}block/waystone_sigil_{look}_{tile}"}
        stone, cap = f"{M}block/waystone_{look}_side", f"{M}block/waystone_{look}_top"
        t = f"{M}block/waystone_"

        def light(frm, to, side, tex, uv):
            return {"from": frm, "to": to, "light_emission": 15, "shade": False, "faces": {side: face(tex, uv)}}

        slab = {"from": [0, 0, 0], "to": [16, 8, 16], "faces": {
            "up": face("#top", [0, 0, 16, 16]), "down": {**face("#side", [0, 0, 16, 16]), "cullface": "down"},
            **{n: face("#face", [0, 8, 16, 16]) for n in ("north", "south", "east", "west")}}}
        write(A / f"models/block/waystone_step_{look}.json", {
            "parent": "minecraft:block/block",
            "textures": {"particle": stone, "side": stone, "top": f"{t}step_top_{look}", "face": f"{t}step_face_{look}",
                         "topglow": f"{t}step_top_glow_{look}", "faceglow": f"{t}step_face_glow_{look}"},
            "elements": [slab, light([0, 8.02, 0], [16, 8.02, 16], "up", "#topglow", [0, 0, 16, 16]),
                         light([0, 0, -0.02], [16, 8, -0.02], "north", "#faceglow", [0, 8, 16, 16])]})
        for facing, turn_y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
            steps[f"facing={facing},look={look}"] = {"model": f"{M}block/waystone_step_{look}", **({"y": turn_y} if turn_y else {})}
        block = cuboid([0, 0, 0], [16, 16, 16], "#side")
        block["faces"]["up"] = face("#top")
        for name, f in block["faces"].items():
            f["cullface"] = name
        shine = [light([0, 0, -0.02], [16, 16, -0.02], "north", "#glow", [0, 0, 16, 16]),
                 light([0, 0, 16.02], [16, 16, 16.02], "south", "#glow", [0, 0, 16, 16]),
                 light([-0.02, 0, 0], [-0.02, 16, 16], "west", "#glow", [0, 0, 16, 16]),
                 light([16.02, 0, 0], [16.02, 16, 16], "east", "#glow", [0, 0, 16, 16])]
        write(A / f"models/block/waystone_plinth_{look}.json", {
            "parent": "minecraft:block/block",
            "textures": {"particle": stone, "side": f"{t}plinth_side_{look}", "top": f"{t}plinth_top_{look}", "glow": f"{t}plinth_glow_{look}"},
            "elements": [block, *shine]})
        plinths[f"look={look}"] = {"model": f"{M}block/waystone_plinth_{look}"}
        turn = {"origin": [8, 19, 8], "axis": "y", "angle": 45}
        els = [cuboid([3, 0, 3], [13, 2, 13], "#cap"), cuboid([4, 2, 4], [12, 3, 12], "#side"),
               cuboid([5.5, 3, 5.5], [10.5, 10, 10.5], "#side"),
               {"from": [5.45, 3, 5.45], "to": [10.55, 10, 10.55], "light_emission": 15, "shade": False,
                "faces": {n: face("#band", [5.5, 3, 10.5, 10]) for n in ("north", "south", "east", "west")}},
               cuboid([4.5, 10, 4.5], [11.5, 11.5, 11.5], "#cap")]
        for x in (4.5, 10):
            for z in (4.5, 10):
                els.append(cuboid([x, 11.5, z], [x + 1.5, 15, z + 1.5], "#gold"))
        els += [cuboid([6.5, 16, 6.5], [9.5, 22, 9.5], "#crystal", True, rotation=turn),
                cuboid([7.25, 22, 7.25], [8.75, 24, 8.75], "#crystal", True, rotation=turn),
                cuboid([7.25, 14, 7.25], [8.75, 16, 8.75], "#crystal", True, rotation=turn)]
        for e in els:
            for f in e["faces"].values():
                if f["texture"] == "#crystal":
                    f["uv"] = [0, 0, 16, 16]
        write(A / f"models/block/waystone_pylon_{look}.json", {
            "parent": "minecraft:block/block",
            "textures": {"particle": stone, "side": stone, "cap": cap, "band": f"{M}block/waystone_band_{look}",
                         "gold": f"{M}block/waystone_gem_socket", "crystal": f"{M}block/waystone_gem_{look}"},
            "elements": els})
        pylons[f"look={look}"] = {"model": f"{M}block/waystone_pylon_{look}"}
    write(A / "blockstates/waystone_sigil.json", {"variants": sigils})
    write(A / "blockstates/waystone_pylon.json", {"variants": pylons})
    write(A / "blockstates/waystone_step.json", {"variants": steps})
    write(A / "blockstates/waystone_plinth.json", {"variants": plinths})
    for block, model in (("waystone_sigil", "waystone_sigil_grey_12"), ("waystone_pylon", "waystone_pylon_grey"),
                         ("waystone_step", "waystone_step_grey"), ("waystone_plinth", "waystone_plinth_grey")):
        write(A / f"items/{block}.json", {"model": {"type": "minecraft:model", "model": f"{M}block/{model}"}})
    for name in ("wither_immune", "dragon_immune", "features_cannot_replace"):
        path = D / f"minecraft/tags/block/{name}.json"
        tag = json.loads(path.read_text(encoding="utf-8"))
        tag["values"] += [v for v in (M + "waystone_" + n for n in ("sigil", "pylon", "step", "plinth")) if v not in tag["values"]]
        write(path, tag)


# ---------------------------------------------------------------- particles and items

def particles():
    shapes = [["...", ".#.", "..."], [".+.", "+#+", ".+."], ["..+..", "..#..", "+###+", "..#..", "..+.."],
              ["+...+", ".#.#.", "..#..", ".#.#.", "+...+"]]
    names = []
    for i, rows in enumerate(shapes):
        im = Image.new("RGBA", (8, 8), (255, 255, 255, 0))
        off = (8 - len(rows)) // 2
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                if ch != ".":
                    im.putpixel((x + off, y + off), (255, 255, 255, 255 if ch == "#" else 150))
        save(im, TEX / f"particle/rune_spark_{i}.png")
        names.append(f"{M}rune_spark_{i}")
    for p in ("rune_mote", "rune_orbit"):
        write(A / f"particles/{p}.json", {"textures": names})


def pixels(rows, palette):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                im.putpixel((x, y), (*palette[ch], 255))
    return im


STONE_PAL = {"o": (38, 36, 48), "d": (78, 76, 94), "s": (112, 110, 130), "l": (152, 150, 170),
             "g": (70, 196, 220), "G": (168, 240, 252), "w": (240, 255, 255),
             "k": GOLD[0], "y": GOLD[1], "Y": GOLD[2], "W": GOLD[3],
             "v": (88, 44, 140), "p": (150, 90, 220), "P": (200, 160, 255)}
ICONS = {
    "homeward_rune": [
        "................", ".....oooooo.....", "....ollllllo....", "...olssssssdo...", "...osssGGsssdo..", "..olssGwGgssdo..",
        "..olsGssssgsdo..", "..olsssGgsssdo..", "..olssGssgssdo..", "..olsGssssgsdo..", "..odsssGgsssdo..", "...odsssgsssdo..",
        "...oddssssddo...", "....oddddddo....", ".....oooooo.....", "................"],
    "wayfinder_eye": [
        "................", "......kkkk......", "....kkWWYYkk....", "...kWYkkkkYyk...", "..kWkkGGGGkkyk..", "..kYkGGwwGGgkk..",
        ".kWkGGwoowGGgyk.", ".kYkGGooooGggyk.", ".kYkGGooooGggyk.", ".kykgGwoowgggkk.", "..kykgGwwgggkk..", "..kykkggggkkyk..",
        "...kyykkkkyyk...", "....kkyyyykk....", "......kkkk......", "................"],
    "waystone_amulet": [
        "................", "....kk....kk....", "...k..k..k..k...", "...k...kk...k...", "....k......k....", ".....k....k.....",
        "......kYYk......", ".....oooooo.....", "....ollGGsso....", "....olGwwGdo....", "....olGwwGdo....", "....olsGGsdo....",
        ".....osGsdo.....", "......odso......", ".......oo.......", "................"],
    "watchers_heart": [
        "................", "................", "...kk......kk...", "..kWYkvvvvkYWk..", "..kYvPPvvPPvYk..", ".kkvPwwPPPPpvkk.",
        ".kYvPwPPGGPpvYk.", "..kvPPPGwGPpvk..", "..kkvPPGGPpvkk..", "...kYvPPPppvYk..", "....kvPPppvk....", ".....kvPpvk.....",
        "......kvvk......", ".....kYkkYk.....", "......k..k......", "................"],
    "stone_watcher_spawn_egg": [
        "................", "................", "......oooo......", ".....olssso.....", "....olsssssdo...", "....osGsssGdo...",
        "...olsssssssdo..", "...osssGGsssdo..", "...ossGwwGssdo..", "...odssGGsssdo..", "...odsssssssdo..", "....odsGsGddo...",
        ".....odddddo....", "......ooooo.....", "................", "................"],
}


def items():
    for name, rows in ICONS.items():
        assert all(len(r) == 16 for r in rows) and len(rows) == 16, name
        save(pixels(rows, STONE_PAL), TEX / f"item/{name}.png")
        write(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": M + "item/" + name}})
        write(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": M + "item/" + name}})


# ---------------------------------------------------------------- the Watcher

def painter(look):
    """(skin colour, glow colour) per material and texel. The glow image is the same painter keeping only lit texels."""
    stone_base, stone_dark, stone_light, _, _, glow = LOOKS[look]
    cloth = clamp(mix(mix((44, 40, 66), stone_dark, 0.35), glow, 0.06))
    deep = shade(cloth, 0.62)
    mantle = clamp(mix(stone_base, (60, 56, 80), 0.35))

    def noise(q, salt):
        return 0.9 + 0.2 * (hash((q.tx, q.ty, salt)) % 100) / 100

    def runes(q, row, height=4):
        """A band of small rune strokes round the cloth, `row` texels down from the top of a side face."""
        j = q.j - row
        if q.face in ("top", "bottom") or not 0 <= j < height:
            return False
        return (".#..", "#.#.", ".#..", "....")[j][q.i % 4] == "#"

    def material(m, q):
        """(rgb, lit): the texel's colour and whether it burns in the dark."""
        fold = 0.88 if q.i % 3 == 0 and q.face not in ("top", "bottom") else 1.0
        if m in ("robe", "low", "hem"):
            c = shade(cloth, fold * noise(q, 1))
            front = q.face == "front"
            if front and abs(q.i - (q.fw - 1) / 2) < 1.6:  # the long stole down the front
                c = shade(deep, noise(q, 2))
                if (q.j + (m == "low") * 2) % 4 in (1, 2) and abs(q.i - (q.fw - 1) / 2) < 0.6:
                    return glowing(glow, 0.7), True
            elif front and abs(q.i - (q.fw - 1) / 2) < 2.6:
                return GOLD[2 if q.j % 3 else 1], False
            if m == "robe" and q.j >= q.fh - 2 and q.face not in ("top", "bottom"):  # the girdle
                return GOLD[1 if q.j == q.fh - 1 else 2], False
            if m == "hem":
                if q.j == q.fh - 1 and q.face not in ("top", "bottom"):
                    return GOLD[1], False
                if runes(q, 0):
                    return glowing(glow, 0.62), True
            return c, False
        if m == "tatter":
            length = 1 + (q.i * 7 + (q.i // 3) * 5) % 3
            if q.j >= length:
                return None, False
            if q.j == length - 1:
                return glowing(glow, 0.45), True
            return shade(deep, noise(q, 3)), False
        if m == "mantle":
            if q.face not in ("top", "bottom") and q.j == q.fh - 1:
                return GOLD[2 if q.i % 3 else 3], False
            if q.face == "front" and q.j == 1 and q.i % 4 == 1:
                return glowing(glow, 0.75), True
            return shade(mantle, noise(q, 4) * (0.82 if (q.i + q.j * 2) % 5 == 0 else 1.0)), False
        if m == "collar":
            if q.j == 0:
                return GOLD[2], False
            if q.face == "back" and runes(q, 1):
                return glowing(glow, 0.65), True
            return shade(mantle, 0.8 * noise(q, 5)), False
        if m == "hood":
            edge = q.face == "front"
            if edge:
                return GOLD[2 if (q.i + q.j) % 3 else 1], False
            if q.face == "back" and runes(q, 3):
                return glowing(glow, 0.6), True
            return shade(cloth, 1.12 * fold * noise(q, 6)), False
        if m == "void":
            if q.face == "front":
                if q.j in (3, 4) and q.i in (1, 5):
                    return glowing(glow, 0.95 if q.j == 3 else 0.75), True
                if q.j == 3 and q.i in (2, 4):
                    return glowing(glow, 0.7), True
                if (q.i, q.j) == (3, 1):
                    return glowing(glow, 0.8), True  # the mark on its brow
            return (12, 10, 20), False
        if m == "horn":
            return shade(stone_light if q.j < 2 else stone_base, noise(q, 7) * (0.8 if q.j % 3 == 0 else 1.0)), False
        if m == "sleeve":
            return shade(cloth, fold * noise(q, 8)), False
        if m == "cuff":
            if q.face not in ("top", "bottom") and q.j == q.fh - 1:
                return GOLD[2], False
            if runes(q, 0, 3):
                return glowing(glow, 0.55), True
            return shade(deep, fold * noise(q, 9)), False
        if m == "hand":
            return glowing(glow, 0.6 + 0.3 * ((q.i + q.j) % 2)), True
        if m == "gem":
            return glowing(glow, 0.95 if (q.i, q.j) == (q.fw // 2, q.fh // 2) else 0.65 + 0.15 * ((q.i + q.j) % 2)), True
        if m == "shard":
            return glowing(glow, 0.85 - 0.14 * q.j), True
        if m == "tablet":
            if q.face in ("front", "back"):
                if 0 < q.i < q.fw - 1 and 0 < q.j < q.fh - 1 and GLYPHS[(q.tx + 3) % 8][q.j - 1][q.i - 1] == "#":
                    return glowing(glow, 0.8), True
            return shade(stone_base, noise(q, 10) * (0.75 if q.j in (0, q.fh - 1) else 1.0)), False
        if m == "pole":
            if q.j % 7 == 3:
                return glowing(glow, 0.6), True
            return shade((86, 62, 44), noise(q, 11)), False
        if m == "gold":
            return GOLD[2 if (q.i + q.j) % 3 else 3], False
        raise KeyError(m)

    def skin(m, q):
        c, _ = material(m, q)
        return None if c is None else lit(c, q, -14.0, 24.0)

    def glow_only(m, q):
        c, is_lit = material(m, q)
        return tuple(c) if c is not None and is_lit else None

    return skin, glow_only


def build_model(colour):
    m = Model("watcher", (128, 128), 1, colour)
    m.part("hover", None, (0, -1, 0))
    m.part("body", "hover", (0, 0, 0))
    m.box("body", "robe", -4, 0, -2.5, 8, 11, 5)
    m.box("body", "mantle", -7, -1, -3.5, 14, 4, 7)
    m.box("body", "collar", -5, -6, 3.5, 10, 6, 1)
    m.box("body", "gem", -1.5, 3.5, -4.5, 3, 3, 1)
    m.box("body", "gold", -2.5, 4.5, -4.0, 5, 1, 1)
    m.part("skirt", "body", (0, 11, 0))
    m.box("skirt", "low", -4.5, 0, -3, 9, 5, 6)
    m.part("hem", "skirt", (0, 5, 0))
    m.box("hem", "hem", -5.5, 0, -3.5, 11, 5, 7)
    m.part("tatter_front", "hem", (0, 5, -3))
    m.box("tatter_front", "tatter", -5, 0, 0, 10, 3, 0)
    m.part("tatter_back", "hem", (0, 5, 3))
    m.box("tatter_back", "tatter", -5, 0, 0, 10, 3, 0)

    m.part("head", "hover", (0, -1, 0))
    m.box("head", "void", -3.5, -7.5, -3.5, 7, 7, 7)
    m.box("head", "hood", -4.5, -9, -4.5, 9, 2, 9)          # crown of the hood, its rim low over the eyes
    m.box("head", "hood", -4.5, -7, 3.5, 9, 7, 1)           # back
    m.box("head", "hood", -4.5, -7, -4.5, 1, 7, 8)          # sides
    m.box("head", "hood", 3.5, -7, -4.5, 1, 7, 8)
    m.box("head", "hood", -2.5, -11, -1.5, 5, 2, 6)         # the peak, falling back
    for x in (-6.5, 4.5):
        m.box("head", "horn", x, -12, -1, 2, 6, 2)
        m.box("head", "gem", x + 0.5, -15, -0.5, 1, 2, 1)   # a spark floating over each horn

    for name, side in (("right_arm", -1), ("left_arm", 1)):
        m.part(name, "hover", (6 * side, 0.5, 0))
        m.box(name, "sleeve", -2, -1, -2, 4, 7, 4)
        m.box(name, "cuff", -2.5, 6, -2.5, 5, 4, 5)
        m.box(name, "hand", -1, 10, -1, 2, 2, 2)
    m.part("staff", "left_arm", (0, 11, -1.5), (0.35, 0, 0))
    m.box("staff", "pole", -0.5, -18, -0.5, 1, 28, 1)
    m.box("staff", "gold", -2.5, -19, -0.5, 5, 1, 1)
    for x in (-2.5, 1.5):
        m.box("staff", "gold", x, -23, -0.5, 1, 4, 1)
    m.box("staff", "gem", -1.5, -24, -1.5, 3, 3, 3)
    m.box("staff", "shard", -0.5, -28, -0.5, 1, 3, 1)

    m.part("halo", "hover", (0, -6, 6))
    for i in range(8):
        a = i / 8 * 2 * math.pi
        m.part(f"shard{i}", "halo", (0, 0, 0), (0, 0, a))
        long = 4 if i % 2 == 0 else 2
        m.box(f"shard{i}", "shard", -0.5, -9 - long, -0.5, 1, long, 1)
        m.box(f"shard{i}", "shard", -1.5, -8, -0.5, 3, 1, 1)
    m.part("ring", "hover", (0, 7, 0))
    for i in range(4):
        a = i / 4 * 2 * math.pi + 0.78
        m.part(f"tablet{i}", "ring", (round(math.sin(a) * 13, 2), 0, round(math.cos(a) * 13, 2)), (0, a, 0))
        m.box(f"tablet{i}", "tablet", -2.5, -3, -0.5, 5, 6, 1)
    return m


def watcher():
    uv = None
    for look in LOOKS:
        skin, glow_only = painter(look)
        for suffix, colour in (("", skin), ("_glow", glow_only)):
            m = build_model(colour)
            if uv is None:
                uv = pack(m.parts, 128, 128)
                write_java(ROOT / "src/main/java/com/mechanical/client/people/StoneWatcherGeometry.java", "com.mechanical.client.people",
                           "StoneWatcherGeometry", "scripts/gen_stone_watchers.py", [java_method("watcher", m.parts, uv, m.size)])
            img = paint(m.parts, uv, m.size)
            save(img, TEX / f"entity/stone_watcher/{look}{suffix}.png")


# ---------------------------------------------------------------- lang

QUESTS = {  # OakQuests.WATCHER_QUESTS id -> (title, the Watcher's words)
    "paths": ("Walk Both Roads", "The Watch trusts no one who knows a single road. Find the stones, and travel between two different pairs."),
    "hunt": ("The Great Hunt", "Great beasts trample the old ways. Bring down the large ones of the wild, and waste nothing of them."),
    "string": ("The Song Between", "Two stones sing the same note, or no one passes. A string from the N\u00e4cken himself holds that note true."),
    "embers": ("Lights that Lead Astray", "The wisps steal the light our stones once gave to travellers. Take it back from them, ember by ember."),
    "amethysts": ("Eyes of the Stone", "A stone sees through its gem, and the old ones cloud. Only amethyst cut without a flaw will do."),
    "rift_embers": ("Embers of the Lost", "The husks on the shore were Watchers' men once, and what burned them still "
                                          "burns in them. Bring me twelve of their Ember Shards, and the first gate will "
                                          "know a friend."),
    "rift_beacons": ("The Four Beacons", "Four beacons stand on the rocks off the Chain Bridges. We lit them when the "
                                         "Watch still stood here. Light them again, so the way remembers us."),
    "rift_seals": ("The Broken Seal", "The seal on the Keep was broken in three, and the pieces locked away in "
                                      "reliquaries among the ruins of the ward. Bring me all three."),
    "rift_sigil": ("The Warden's Sigil", "The Warden lost the sigil of the Watch in the Keep, in what the Eye calls its "
                                         "treasury. Bring it back, and the door to the throne cannot hold against you."),
    "rift": ("Beyond the Wound", "One trial is left, and none of us can take it. Something rules the far side of the corrupt stones. "
             "Until we can open the way, grow strong. When it opens, end it."),
}

LANG = {
    "block.mechanical.waystone_sigil": "Waystone Rune Circle",
    "block.mechanical.waystone_pylon": "Waystone Pylon",
    "block.mechanical.waystone_step": "Waystone Step",
    "block.mechanical.waystone_plinth": "Waystone Plinth",
    "item.mechanical.homeward_rune": "Homeward Rune",
    "item.mechanical.wayfinder_eye": "Wayfinder's Eye",
    "item.mechanical.watchers_heart": "Watcher's Heart",
    "item.mechanical.waystone_amulet": "Waystone Amulet",
    "gui.mechanical.map.places.corrupt_waystone": "Corrupt Waystones",
    "item.mechanical.stone_watcher_spawn_egg": "Stone Watcher Spawn Egg",
    "entity.mechanical.stone_watcher": "Stone Watcher",
    "entity.mechanical.stone_watcher.named": "%s of the %s",
    "tribe.mechanical.stone_watchers": "Stone Watchers",
    "chat.mechanical.stone_watcher.harm": "You raise your hand against the Watch? The stones will remember.",
    "chat.mechanical.stone_watcher.hostile": "The Watch has nothing for you. Lay gold in my hand, and we may forget.",
    "chat.mechanical.stone_watcher.atone": "Gold does not undo it. But it is a beginning.",
    "message.mechanical.recall.no_stone": "The rune is cold: you have not used a waystone yet",
    "message.mechanical.recall.too_far": "The rune cannot hear the stones from this world",
    "message.mechanical.wayfinder.nothing": "The eye sees no stone",
    "message.mechanical.wayfinder.distance": "The nearest waystone lies %s blocks this way",
    "message.mechanical.watcher_quest.done": "The Watch is pleased: %s is done.",
    "gui.mechanical.watcher_quests.hand_in": "Hand in",
    "gui.mechanical.watcher_quests.standing": "Stone Watchers: %s (%s)",
    "gui.mechanical.watcher_quests.hidden": "A trial yet to come",
    "gui.mechanical.watcher_quests.closed": "\"The Watch has turned from you.\"",
    "gui.mechanical.watcher_quests.all_done": "\"Every trial is passed. The stones know your name.\"",
    "gui.mechanical.watcher_quests.bring": "Bring",
    "gui.mechanical.watcher_quests.reward": "Reward",
    "quest.mechanical.watcher.paths.task": "Waystone pairs travelled",
    "quest.mechanical.watcher.hunt.task": "Large wild game butchered",
    "quest.mechanical.watcher.rift.task": "Slay the lord of the other side",
    "quest.mechanical.watcher.rift_beacons.task": "Watch Beacons lit",
    "gui.mechanical.watcher_quests.reward_later": "Not yet forged",
    "gui.mechanical.watcher_quests.task": "Task",
    "message.mechanical.watcher_quest.hunt": "The Watch counts your hunt: %s of %s",
    "gui.mechanical.watcher_quests.number": "TRIAL %s OF %s",
    "gui.mechanical.watcher_quests.in_progress": "In progress",
    "gui.mechanical.watcher_quests.completed": "Completed",
    "gui.mechanical.watcher_quests.received": "✔ Received",
    "gui.mechanical.watcher_quests.line": "THE WATCHERS' TRIALS",
    "gui.mechanical.watcher_quests.done_title": "One of the Watch",
    "gui.mechanical.watcher_quests.closed_title": "The Watch Turns Away",
    "gui.mechanical.watcher_quests.gifts": "Gifts of the Watch",
    "gui.mechanical.watcher_quests.no_gifts": "None yet",
}
for key, (title, story) in QUESTS.items():
    LANG[f"quest.mechanical.watcher.{key}"] = title
    LANG[f"quest.mechanical.watcher.{key}.story"] = story


def lang():
    path = A / "lang/en_us.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    data.update(LANG)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")


if __name__ == "__main__":
    platform_textures()
    block_models()
    particles()
    items()
    watcher()
    lang()
    print("stone watchers ok")
