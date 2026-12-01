"""Concept pictures for the Rift's blocks and zones (docs/corrupt-dimension-plan.md, phase 3). Nothing here is part of
the mod: the textures are drafts to approve, saved with the pictures in docs/concept/.

Run: python scripts/draw_rift_blocks.py [textures|blocks|reliquary|shore|bridges|ward|keep|throne ...] [--small]
"""
import math
import random
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

import rift_keep
from rift_mock import Box, World, render
from rift_pixels import ASH, BONE, BRICK, BRONZE, IRON, MORTAR, ROCK, blank, grain, px, red, rough
from rift_textures_extra import decor_textures

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "docs/concept"
BLOCKS = OUT / "blocks"
MOD = ROOT / "src/main/resources/assets/mechanical/textures/block"

# ---------------------------------------------------------------- textures

WOOD = [(16, 11, 11), (27, 19, 18), (39, 28, 25), (52, 38, 32), (66, 49, 40)]
def bricks(seed, height=4, width=8):
    rng = random.Random(seed)
    img = blank(MORTAR)
    for row in range(16 // height):
        shift = 0 if row % 2 == 0 else width // 2
        for n in range(16 // width):
            tone = rng.choice((1, 1, 2, 2, 3))
            for y in range(height - 1):
                for x in range(width - 1):
                    i = tone + (1 if y == 0 or x == 0 else 0) - (1 if y == height - 2 or x == width - 2 else 0)
                    px(img, shift + n * width + x, row * height + y, grain(rng, BRICK, i, 0.16))
    return img


def crack(img, glow, seed, count=1, hot=0.0):
    """A jagged line whose pixels always meet edge to edge, so that it reads as one split and not as dots."""
    rng = random.Random(seed)
    for _ in range(count):
        x, y = rng.randrange(4, 12), rng.randrange(0, 3)
        for _ in range(rng.randrange(8, 12)):
            if y > 14:
                break
            step = rng.choice((-1, 0, 0, 0, 1))
            for cx, cy in ((x, y), (max(1, min(14, x + step)), y), (max(1, min(14, x + step)), y + 1)):
                px(img, cx, cy, (14, 6, 9))
                if glow is not None and hot:
                    px(glow, cx, cy, red(hot * rng.uniform(0.8, 1.0)))
            x, y = max(1, min(14, x + step)), y + 1


def cracked():
    img, g = bricks(11), blank()
    crack(img, g, 5, 1)
    crack(img, g, 8, 1, 0.36)
    return img, g


def bleeding():
    rng = random.Random(23)
    img, g = bricks(23), blank()
    for x, y0, n in ((2, 3, 9), (3, 3, 4), (9, 7, 7), (13, 3, 3), (10, 7, 3)):
        for k in range(n):
            px(img, x, y0 + k, red(0.2 + rng.random() * 0.1))
            if k < 3 or k == n - 1:
                px(g, x, y0 + k, red(0.52 if k == n - 1 else 0.4))
    for x in range(16):
        if rng.random() < 0.4:
            px(img, x, 3, red(0.25))
    return img, g


def stone_frame(seed):
    rng = random.Random(seed)
    img = blank(MORTAR)
    for y in range(15):
        for x in range(15):
            i = 3 if x == 0 or y == 0 else 1 if x == 14 or y == 14 else 2
            if 2 <= x <= 12 and 2 <= y <= 12:
                i = 0 if x == 2 or y == 2 else 3 if x == 12 or y == 12 else 1
            px(img, x, y, grain(rng, BRICK, i, 0.12))
    return img


EYE_LID = [(3, 7), (4, 8), (5, 9), (6, 9), (7, 9), (8, 9), (9, 9), (10, 8), (11, 7)]


def chiseled():
    """A closed eye in relief."""
    img = stone_frame(31)
    for x, y in EYE_LID:
        px(img, x, y, BRICK[4])
        px(img, x, y + 1, MORTAR)
    for x, y in ((4, 6), (5, 5), (6, 5), (7, 5), (8, 5), (9, 5), (10, 6)):
        px(img, x, y, BRICK[3])
    for x in (5, 7, 9):
        px(img, x, 11, BRICK[4])
    return img, None


def rune():
    """The eye open, cut in and burning."""
    img, g = stone_frame(37), blank()
    almond = {3: (7, 7), 4: (6, 8), 5: (5, 9), 6: (5, 9), 7: (5, 9), 8: (5, 9), 9: (5, 9), 10: (6, 8), 11: (7, 7)}
    for x, (top, bottom) in almond.items():
        for y, t in ((top, 0.55), (bottom, 0.55)):
            px(img, x, y, red(0.3))
            px(g, x, y, red(t))
    for y in range(6, 9):
        px(img, 7, y, red(0.5))
        px(g, 7, y, red(0.82 if y == 7 else 0.68))
    for x, y in ((7, 3), (7, 11), (4, 4), (10, 4)):
        px(g, x, y, red(0.4))
        px(img, x, y, red(0.25))
    return img, g


def tiles():
    rng = random.Random(41)
    img = blank(MORTAR)
    for oy in (0, 8):
        for ox in (0, 8):
            tone = rng.choice((1, 1, 2))
            for y in range(7):
                for x in range(7):
                    i = tone + (1 if x == 0 or y == 0 else 0) - (1 if x == 6 or y == 6 else 0)
                    px(img, ox + x, oy + y, grain(rng, BRICK, i, 0.14))
    return img, None


def pillar_side():
    rng = random.Random(43)
    img = blank(MORTAR)
    profile = [0, 2, 4, 2, 0, 1, 3, 4, 3, 1, 0, 2, 4, 2, 0, 0]
    for x in range(16):
        for y in range(16):
            px(img, x, y, MORTAR if y == 15 else grain(rng, BRICK, profile[x], 0.1))
    return img, None


def pillar_top():
    rng = random.Random(47)
    img = blank(MORTAR)
    for y in range(16):
        for x in range(16):
            r = max(abs(x - 7.5), abs(y - 7.5))
            px(img, x, y, grain(rng, BRICK, (0, 0, 1, 3, 1, 0, 2, 3)[min(7, int(r))], 0.1))
    return img, None


def ashstone():
    img = rough(53, ROCK, 4)
    rng = random.Random(54)
    for _ in range(4):
        x, y = rng.randrange(16), rng.randrange(16)
        for k in range(rng.randrange(3, 6)):
            px(img, x + k, y + k // 3, (66, 54, 58))
            px(img, x + k, y + k // 3 + 1, (7, 5, 7))
    return img, None


def ash():
    return rough(59, [(66, 56, 56), (71, 61, 60), (76, 65, 64), (82, 71, 69), (90, 78, 75)], 7, 0.012, (104, 92, 87)), None


def ember_fissure():
    img, _ = ashstone()
    g = blank()
    rng = random.Random(61)
    for start in ((2, 1), (9, 6)):
        x, y = start
        for _ in range(10):
            px(img, x, y, red(0.45))
            px(g, x, y, red(rng.uniform(0.62, 0.9)))
            for dx in (-1, 1):
                if rng.random() < 0.6:
                    px(img, x + dx, y, red(0.18))
            x += rng.choice((0, 1, 1))
            y += rng.choice((0, 1, 1))
    return img, g


def deadwood():
    rng = random.Random(67)
    img = blank(WOOD[1])
    column = [rng.choice((0, 1, 1, 2, 3)) for _ in range(16)]
    for x in range(16):
        for y in range(16):
            px(img, x, y, grain(rng, WOOD, column[x], 0.2))
            if rng.random() < 0.03:
                px(img, x, y, (8, 5, 5))
    return img, None


def deadwood_top():
    rng = random.Random(71)
    img = blank(WOOD[0])
    for y in range(16):
        for x in range(16):
            r = math.hypot(x - 7.5, y - 7.5)
            px(img, x, y, grain(rng, WOOD, 0 if r > 7 else (1, 3, 1, 2, 4, 2, 3, 1, 1, 1, 1)[int(r)], 0.15))
    return img, None


def grate():
    img = blank()
    for x in (1, 5, 10, 14):
        for y in range(16):
            px(img, x, y, IRON[3] if y % 5 else IRON[1])
            px(img, x + 1, y, IRON[1])
    for y in (3, 12):
        for x in range(16):
            px(img, x, y, IRON[4])
            px(img, x, y + 1, IRON[0])
    return img, None


def chain():
    """Links seen face on and edge on, in turn; the strip in the middle of the texture."""
    img = blank()
    for top in (0, 8):
        for y in range(6):
            for x in (5, 6, 9, 10):
                if 0 < y < 5 or x in (6, 9):
                    px(img, x, top + y, IRON[4] if x in (5, 6) else IRON[2])
        for x in (7, 8):
            px(img, x, top, IRON[4])
            px(img, x, top + 5, IRON[2])
        for y in range(4, 10):
            px(img, 7, top + y, IRON[3])
            px(img, 8, top + y, IRON[1])
    return img, None


def big_link():
    """One link of the great chains: a thick ring with a hole through it."""
    rng = random.Random(75)
    img = blank()
    for y in range(16):
        for x in range(16):
            r = math.hypot((x - 7.5) / 1.0, (y - 7.5) / 1.12)
            if 3.4 <= r <= 7.6:
                px(img, x, y, grain(rng, IRON, 4 if r < 4.4 else 3 if x + y < 15 else 1, 0.2))
    return img, None


def iron(seed=73):
    return rough(seed, IRON[:4] + [IRON[3]], 5, 0.03, (70, 34, 26)), None


def lantern_glass():
    img, g = blank(), blank()
    for y in range(16):
        for x in range(16):
            r = math.hypot((x - 7.5) / 1.1, (y - 10) / 1.3)
            c = red(max(0.4, 0.98 - r * 0.1))
            if x in (5, 10) or y in (7, 15):
                px(img, x, y, IRON[1])
            else:
                px(img, x, y, c)
                px(g, x, y, c)
    return img, g


def flame(seed=79):
    rng = random.Random(seed)
    img, g = blank(), blank()
    for x in range(2, 14):
        top = 3 + int(abs(x - 7.5) * 1.4) + rng.randrange(-2, 3)
        for y in range(max(0, top), 16):
            c = red(min(1.0, 0.42 + (y - top) * 0.06 - abs(x - 7.5) * 0.02))
            px(img, x, y, c)
            px(g, x, y, c)
    return img, g


def fire_tips():
    """A brazier's flames: they fill the top five rows, which the short crossed planes above the bowl show."""
    rng = random.Random(81)
    img, g = blank(), blank()
    for x in range(1, 15):
        top = max(0, int(abs(x - 7.5) * 0.55) + rng.randrange(-1, 2))
        for y in range(top, 5):
            c = red(min(1.0, 0.55 + y * 0.09 - abs(x - 7.5) * 0.025))
            px(img, x, y, c)
            px(g, x, y, c)
    return img, g


def eye_face(open_):
    """The seal on the front of a reliquary, and the Eye Sconce's face."""
    img, g = blank(BRONZE[1]), blank()
    rng = random.Random(83)
    for y in range(16):
        for x in range(16):
            px(img, x, y, grain(rng, BRONZE, 3 if x in (4, 11) or y == 4 else 1, 0.2))
    if not open_:
        for x, y in ((5, 7), (6, 8), (7, 8), (8, 8), (9, 8), (10, 7)):
            px(img, x, y, BRONZE[4])
            px(img, x, y + 1, (14, 6, 4))
        for x in (6, 8, 9):
            px(img, x, 10, BRONZE[3])
        px(g, 7, 8, red(0.45))
        px(g, 8, 8, red(0.45))
    else:
        shape = {5: (7, 8), 6: (6, 9), 7: (5, 10), 8: (5, 10), 9: (6, 9), 10: (7, 8)}
        for x, (a, b) in shape.items():
            for y in range(a, b + 1):
                c = (20, 2, 2) if x in (7, 8) and 6 <= y <= 9 else red(0.92 - abs(y - 7.5) * 0.07)
                px(img, x, y, c)
                px(g, x, y, c)
    return img, g


def reliquary_side():
    rng = random.Random(89)
    img = bricks(89, 4, 8)
    for y in range(16):
        for x in (1, 2, 13, 14):  # bronze straps at the corners
            px(img, x, y, grain(rng, BRONZE, 3 if x in (1, 13) else 1, 0.2))
        if y % 5 == 2:
            for x in (1, 13):
                px(img, x, y, BRONZE[4])
    return img, None


def reliquary_lid():
    rng = random.Random(97)
    img, g = stone_frame(97), blank()
    for k in range(16):
        for x, y in ((k, 0), (k, 14), (0, k), (14, k)):
            px(img, x, y, grain(rng, BRONZE, 2, 0.3))
    for x, y in EYE_LID:
        px(img, x, y, BRONZE[3])
    return img, None


def inner_light():
    img, g = blank(), blank()
    rng = random.Random(101)
    for y in range(16):
        for x in range(16):
            c = red(max(0.55, 0.95 - math.hypot(x - 7.5, y - 7.5) * 0.045 + rng.uniform(-0.05, 0.05)))
            px(img, x, y, c)
            px(g, x, y, c)
    return img, g


def mod_texture(name, glow=None):
    def load(n):
        im = Image.open(MOD / f"{n}.png").convert("RGBA")
        return np.array(im.crop((0, 0, 16, 16)))
    return load(name), load(glow) if glow else None


def channel():
    """Ichor running in a floor channel: the sea's texture, lit from within."""
    img, _ = mod_texture("ichor_2")
    img = np.clip(img.astype(float) * (2.1, 1.5, 1.4, 1), 0, 255).astype(np.uint8)
    glow = img.copy()
    glow[..., 3] = 200
    return img, glow


def textures():
    t = {
        "riftbrick": (bricks(7), None), "cracked": cracked(), "bleeding": bleeding(), "chiseled": chiseled(),
        "rune": rune(), "tiles": tiles(), "pillar": pillar_side(), "pillar_top": pillar_top(),
        "ashstone": ashstone(), "ash": ash(), "fissure": ember_fissure(), "deadwood": deadwood(),
        "deadwood_top": deadwood_top(), "grate": grate(), "chain": chain(), "link": big_link(), "iron": iron(),
        "lantern": lantern_glass(), "flame": flame(), "fire": fire_tips(), "eye_shut": eye_face(False), "eye_open": eye_face(True),
        "reliquary": reliquary_side(), "reliquary_lid": reliquary_lid(), "light": inner_light(),
        "bone": (rough(103, BONE, 4, 0.06, (80, 60, 56)), None),
        "ichor": mod_texture("ichor_0", "ichor_glow_2"), "channel": channel(),
    }
    # each name's looks must lie side by side, so the plain ones give way to the new sets
    extra = decor_textures(bricks, stone_frame, tiles(), cracked_tiles(), ashstone())
    t = {k: v for k, v in t.items() if k not in extra}
    t.update(extra)
    return t


def cracked_tiles():
    img, g = tiles()[0].copy(), blank()
    crack(img, g, 111, 1, 0.38)
    return img, g


# ---------------------------------------------------------------- block models

NORTH, EAST, SOUTH, WEST = (0, 1), (1, 0), (0, -1), (-1, 0)


def stair_boxes(tex, face):
    """Rising towards face."""
    high = {NORTH: ((0, 8, 8), (16, 16, 16)), SOUTH: ((0, 8, 0), (16, 16, 8)),
            EAST: ((8, 8, 0), (16, 16, 16)), WEST: ((0, 8, 0), (8, 16, 16))}[face]
    return [Box((0, 0, 0), (16, 8, 16), tex), Box(*high, tex)]


def make_world(size):
    w = World(size, textures())
    for n in ("riftbrick", "cracked", "bleeding", "chiseled", "rune", "tiles", "ashstone", "ash", "fissure", "bone",
              "iron", "light"):
        w.cube(n, n)
    w.cube("pillar", "pillar", "pillar_top")
    w.cube("log", "deadwood", "deadwood_top")
    w.define("ichor", [Box((0, 0, 0), (16, 14, 16), "ichor")])
    w.define("ichorfall", [Box((6, 0, 6), (10, 16, 10), "channel")])
    w.define("channel", [Box((0, 0, 0), (16, 15, 16), "channel")])
    w.define("slab", [Box((0, 0, 0), (16, 8, 16), "riftbrick")])
    w.define("slab_top", [Box((0, 8, 0), (16, 16, 16), "riftbrick")])
    for tag, face in (("n", NORTH), ("e", EAST), ("s", SOUTH), ("w", WEST)):
        w.define(f"stair_{tag}", stair_boxes("riftbrick", face))
    post = Box((4, 0, 4), (12, 16, 12), "riftbrick")
    w.define("wall", [post])
    w.define("wall_x", [post, Box((0, 0, 5), (16, 13, 11), "riftbrick")])
    w.define("wall_z", [post, Box((5, 0, 0), (11, 13, 16), "riftbrick")])
    w.define("wall_run_x", [Box((0, 0, 5), (16, 13, 11), "riftbrick")])
    w.define("grate_x", [Box((0, 0, 7), (16, 16, 9), "grate")])
    w.define("grate_z", [Box((7, 0, 0), (9, 16, 16), "grate")])
    w.define("chain", [Box((5, 0, 7.8), (11, 16, 8.2), "chain"), Box((7.8, 0, 5), (8.2, 16, 11), "chain")])
    w.define("great_chain", [Box((0, 0, 6), (16, 16, 10), "link"), Box((6, 0, 0), (10, 16, 16), "link")])
    w.define("lantern", [Box((5, 1, 5), (11, 9, 11), "lantern"), Box((4, 0, 4), (12, 1, 12), "iron"),
                         Box((4, 9, 4), (12, 11, 12), "iron"), Box((6, 11, 6), (10, 13, 10), "iron")])
    w.define("hanging_lantern", [Box((5, 1, 5), (11, 9, 11), "lantern"), Box((4, 0, 4), (12, 1, 12), "iron"),
                                 Box((4, 9, 4), (12, 11, 12), "iron"), Box((5, 11, 7.8), (11, 16, 8.2), "chain")])
    for tag, plate, eye in (("s", ((3, 3, 13), (13, 13, 16)), ((4, 4, 12), (12, 12, 13))),
                            ("n", ((3, 3, 0), (13, 13, 3)), ((4, 4, 3), (12, 12, 4))),
                            ("w", ((13, 3, 3), (16, 13, 13)), ((12, 4, 4), (13, 12, 12))),
                            ("e", ((0, 3, 3), (3, 13, 13)), ((3, 4, 4), (4, 12, 12)))):
        w.define(f"sconce_{tag}", [Box(*plate, "iron"), Box(*eye, "eye_open")])
    w.define("brazier", [Box((3, 0, 3), (13, 3, 13), "iron"), Box((6, 3, 6), (10, 8, 10), "iron"),
                         Box((1, 8, 1), (15, 11, 15), "iron"), Box((1, 11, 5), (15, 16, 5.4), "fire"),
                         Box((1, 11, 10.6), (15, 16, 11), "fire"), Box((5, 11, 1), (5.4, 16, 15), "fire"),
                         Box((10.6, 11, 1), (11, 16, 15), "fire")])
    w.define("flame", [Box((0, 0, 7.8), (16, 15, 8.2), "flame"), Box((7.8, 0, 0), (8.2, 15, 16), "flame")])
    w.define("trunk", [Box((3, 0, 3), (13, 16, 13), ("deadwood", "deadwood_top"))])
    w.define("branch_x", [Box((0, 6, 6), (16, 10, 10), "deadwood")])
    w.define("branch_z", [Box((6, 6, 0), (10, 10, 16), "deadwood")])
    w.define("knee_x", [Box((0, 6, 6), (16, 10, 10), "deadwood"), Box((6, 10, 6), (10, 16, 10), "deadwood")])
    w.define("knee_z", [Box((6, 6, 0), (10, 10, 16), "deadwood"), Box((6, 10, 6), (10, 16, 10), "deadwood")])
    w.define("twig", [Box((6, 0, 6), (10, 11, 10), "deadwood")])
    w.define("rubble", [Box((2, 0, 3), (9, 5, 10), "riftbrick"), Box((9, 0, 8), (14, 3, 14), "cracked"),
                        Box((10, 0, 1), (14, 2, 6), "riftbrick")])
    # the Rift Reliquary: its seal faces south
    w.define("reliquary", [
        Box((1, 0, 1), (15, 3, 15), "pillar_top"), Box((2, 3, 3), (14, 11, 14), "reliquary"),
        Box((1, 11, 2), (15, 14, 15), "reliquary_lid"), Box((3, 14, 4), (13, 15, 13), "reliquary_lid"),
        Box((4, 3, 2), (12, 11, 3), "eye_shut")])
    w.define("reliquary_open", [
        Box((1, 0, 1), (15, 3, 15), "pillar_top"),
        Box((2, 3, 3), (14, 11, 5), "reliquary"), Box((2, 3, 12), (14, 11, 14), "reliquary"),
        Box((2, 3, 5), (4, 11, 12), "reliquary"), Box((12, 3, 5), (14, 11, 12), "reliquary"),
        Box((4, 3, 5), (12, 9.5, 12), "light"),
        Box((1, 12, 10), (15, 15, 23), "reliquary_lid"),  # the lid slid back
        Box((4, 3, 2), (12, 11, 3), "eye_open")])
    for n in ("soot", "damp", "ashlar", "band", "arcade", "shingles", "cobble", "ashtiles", "strata", "mosaic",
              "eyestone", "window", "window_top", "sentinel_stone",
              "steel", "bronze", "void", "rune_blade", "trim", "redslate",
              "redbrick", "gilt", "iris_hot", "iris_mid", "iris_edge"):
        w.cube(n, n)
    w.cube("ashen", "ashen", "ash")
    # decorations: thin plates and little boxes
    for part in ("banner_top", "banner_mid", "banner_eye", "banner_end", "vine", "drape", "drape_end"):
        for tag, lo, hi in (("s", (0, 0, 14.6), (16, 16, 15.4)), ("n", (0, 0, .6), (16, 16, 1.4)),
                            ("e", (.6, 0, 0), (1.4, 16, 16)), ("w", (14.6, 0, 0), (15.4, 16, 16))):
            w.define(f"{part}_{tag}", [Box(lo, hi, part)])
    for tag, ys in (("down", ((10, 16), (5, 10), (1, 5))), ("up", ((0, 6), (6, 11), (11, 15)))):
        w.define(f"fang_{tag}", [Box((8 - h_, y0, 8 - h_), (8 + h_, y1, 8 + h_), "bone")
                                 for h_, (y0, y1) in zip((3.5, 2.5, 1.2), ys)])
    w.define("skull", [Box((3, 0, 4), (13, 9, 13), "bone"), Box((3, 0, 3.4), (13, 9, 4), "skull")])
    w.define("skulls", [Box((1, 0, 3), (8, 6, 10), "bone"), Box((1, 0, 2.4), (8, 6, 3), "skull"),
                        Box((8, 0, 7), (15, 6, 14), "bone"), Box((8, 0, 6.4), (15, 6, 7), "skull"),
                        Box((4, 6, 6), (11, 12, 13), "bone"), Box((4, 6, 5.4), (11, 12, 6), "skull"),
                        Box((9, 0, 1), (15, 1.5, 3), "bone"), Box((2, 0, 12), (4, 1.5, 16), "bone")])
    w.define("crystal", [Box((6, 0, 6), (10, 15, 10), "crystal"), Box((2, 0, 8), (5, 9, 11), "crystal"),
                         Box((10, 0, 3), (13, 11, 6), "crystal"), Box((9, 0, 11), (11, 6, 13), "crystal"),
                         Box((3, 0, 2), (5, 5, 4), "crystal")])
    w.define("cap", [Box((6, 0, 7), (8, 8, 9), "stem"), Box((3, 8, 4), (11, 11, 12), "cap"),
                     Box((5, 11, 6), (9, 12, 10), "cap"), Box((11, 0, 10), (13, 4, 12), "stem"),
                     Box((10, 4, 9), (14, 6, 13), "cap"), Box((2, 0, 12), (3, 2, 13), "stem"),
                     Box((1, 2, 11), (4, 4, 14), "cap")])
    w.define("thorn", [Box((0, 0, 7.9), (16, 16, 8.1), "thorn"), Box((7.9, 0, 0), (8.1, 16, 16), "thorn")])
    candles = []
    for cx, cz, h in ((3, 4, 7), (7, 9, 10), (11, 5, 5), (12, 11, 8), (4, 12, 4)):
        candles += [Box((cx, 0, cz), (cx + 2, h, cz + 2), "wax"), Box((cx + .4, h, cz + .8), (cx + 1.6, h + 2.4, cz + 1.2), "light")]
    w.define("candles", candles)
    w.define("cage", [Box((1, 0, 1), (15, 16, 1.6), "grate"), Box((1, 0, 14.4), (15, 16, 15), "grate"),
                      Box((1, 0, 1), (1.6, 16, 15), "grate"), Box((14.4, 0, 1), (15, 16, 15), "grate"),
                      Box((0, 0, 0), (16, 1.5, 16), "iron"), Box((1, 15, 1), (15, 16, 15), "iron"),
                      Box((5, 1.5, 5), (11, 7, 11), "bone"), Box((5, 1.5, 4.4), (11, 7, 5), "skull"),
                      Box((7, 7, 8), (9, 10, 10), "bone")])
    return w


WARM, RED_LIGHT, EMBER = (255, 94, 56), (255, 40, 24), (255, 70, 32)


def lantern(w, x, y, z, hanging=False, radius=11):
    w.set(x, y, z, "hanging_lantern" if hanging else "lantern")
    w.light((x + 0.5, y + 0.5, z + 0.5), WARM, radius)


def reliquary(w, x, y, z, open_=False):
    w.set(x, y, z, "reliquary_open" if open_ else "reliquary")
    w.light((x + 0.5, y + 1.3, z + 0.2), RED_LIGHT, 7 if open_ else 3)


def brick_mix(rng, bleed=0.02):
    r = rng.random()
    return "bleeding" if r < bleed else "cracked" if r < bleed + 0.14 else "riftbrick"


def masonry(w, a, b, rng, bleed=0.02):
    for x in range(min(a[0], b[0]), max(a[0], b[0]) + 1):
        for y in range(min(a[1], b[1]), max(a[1], b[1]) + 1):
            for z in range(min(a[2], b[2]), max(a[2], b[2]) + 1):
                w.set(x, y, z, brick_mix(rng, bleed))


def pillar(w, x, z, y0, y1, cap=True):
    w.fill((x, y0, z), (x, y1, z), "pillar")
    if cap:
        w.set(x, y1 + 1, z, "chiseled")


def chain_line(w, a, b, sag=0.0, link=2.6):
    """A great chain from anchor to anchor. Blocks cannot lie aslant, so in the game it is drawn as one thing between
    two anchor blocks; here its links are real, gripping one another."""
    w.chains.append((a, b, sag, link))


def sweep(w, points, name, thick=1):
    """Blocks along a curve, stepping one axis at a time so that each meets the last face to face."""
    last = None
    for point in points:
        goal = tuple(int(round(v)) for v in point)
        cells = [goal] if last is None else []
        cur = list(last or goal)
        while tuple(cur) != goal:
            axis = max(range(3), key=lambda i: abs(goal[i] - cur[i]))
            cur[axis] += 1 if goal[axis] > cur[axis] else -1
            cells.append(tuple(cur))
        for x, y, z in cells:
            for dx in range(thick):
                for dz in range(thick):
                    w.set(x + dx, y, z + dz, name)
        last = goal


def dead_tree(w, x, y, z, rng, height=7):
    cx, cz = x, z
    for k in range(height):
        if k > 2 and rng.random() < 0.25:
            cx += rng.choice((-1, 1))
            w.set(cx, y + k - 1, cz, "log")
        w.set(cx, y + k, cz, "log" if k < 2 else "trunk")
        if k > 2 and rng.random() < 0.75:
            dx, dz = rng.choice((NORTH, EAST, SOUTH, WEST))
            length = rng.randrange(1, 4)
            for s in range(1, length + 1):
                w.set(cx + dx * s, y + k, cz + dz * s, "branch_x" if dx else "branch_z")
            w.set(cx + dx * length, y + k, cz + dz * length, "knee_x" if dx else "knee_z")
            w.set(cx + dx * length, y + k + 1, cz + dz * length, "twig")
    w.set(cx, y + height, cz, "twig")


def noise2(seed):
    rng = random.Random(seed)
    g = [[rng.random() for _ in range(64)] for _ in range(64)]

    def at(x, z):
        ix, iz = int(math.floor(x)), int(math.floor(z))
        tx, tz = x - ix, z - iz
        tx, tz = tx * tx * (3 - 2 * tx), tz * tz * (3 - 2 * tz)
        a, b = g[iz % 64][ix % 64], g[iz % 64][(ix + 1) % 64]
        c, d = g[(iz + 1) % 64][ix % 64], g[(iz + 1) % 64][(ix + 1) % 64]
        return (a * (1 - tx) + b * tx) * (1 - tz) + (c * (1 - tx) + d * tx) * tz
    return at


def vnoise(points, seed):
    """Smooth 3D value noise 0..1 at an (n, 3) array of points."""
    lattice = np.random.default_rng(seed).random((32, 32, 32))
    i = np.floor(points).astype(int)
    t = points - i
    t = t * t * (3 - 2 * t)
    out = 0
    for dx in (0, 1):
        for dy in (0, 1):
            for dz in (0, 1):
                c = lattice[(i[:, 0] + dx) % 32, (i[:, 1] + dy) % 32, (i[:, 2] + dz) % 32]
                out = out + c * np.where(dx, t[:, 0], 1 - t[:, 0]) * np.where(dy, t[:, 1], 1 - t[:, 1]) * np.where(
                    dz, t[:, 2], 1 - t[:, 2])
    return out


def weather(w, foot=None, bands=0, waterline=None, seed=5, high_soot=0.16):
    """Ages a finished scene the way the island's builder will: the same brick is never laid wall to wall.
    Foundations of ashlar under ``foot`` + 3, an iron band every ``bands`` rows, red damp near the Ichor, soot high up,
    cracks and bleeding in clusters, ash on the ledges; cliffs in strata and paving broken by setts and drifts."""
    rng = np.random.default_rng(seed)

    def repaint(name, chooser):
        if name not in w.ids:
            return
        pts = np.argwhere(w.grid == w.ids[name])
        if len(pts):
            out = np.full(len(pts), w.ids[name], np.int16)

            def put(mask, new):
                out[mask] = w.ids[new]

            above = pts[:, 1] + 1
            open_top = (above >= w.grid.shape[1]) | (w.grid[pts[:, 0], np.minimum(above, w.grid.shape[1] - 1),
                                                            pts[:, 2]] == 0)
            chooser(pts, pts.astype(float), rng.random(len(pts)), open_top, put)
            w.grid[pts[:, 0], pts[:, 1], pts[:, 2]] = out

    def masonry_looks(pts, f, dice, open_top, put):
        y = pts[:, 1]
        high = 0 if foot is None else np.clip((y - foot - 22) / 40, 0, 1)
        put(vnoise(f / 6.0 + 3, 1) + high * high_soot > 0.63, "soot")
        put(vnoise(f / 3.6, 2) > 0.70, "cracked")
        streak = vnoise(f * (0.62, 0.17, 0.62), 3)
        put((streak > 0.73) & (dice < 0.6), "bleeding")
        if foot is not None:
            put(y < foot + 2.5 + vnoise(f / 4.0, 4) * 2.4, "ashlar")
        if bands and foot is not None:
            put(((y - foot) % bands == bands - 1), "band")
        if waterline is not None:
            put(y < waterline + 2 + vnoise(f / 3.0, 6) * 5, "damp")
        put(open_top & (dice < 0.5) & (vnoise(f / 4.5, 7) > 0.42), "ashen")

    repaint("riftbrick", masonry_looks)

    def cliff_looks(pts, f, dice, open_top, put):
        layer = (pts[:, 1] + vnoise(f / 7.0, 8) * 5).astype(int) % 9
        put((layer < 4) & ~open_top, "strata")
        put((vnoise(f / 5.0, 9) > 0.68) & ~open_top, "strata")

    repaint("ashstone", cliff_looks)

    def paving_looks(pts, f, dice, open_top, put):
        put(vnoise(f / 3.4, 10) > 0.62, "cobble")
        put(vnoise(f / 4.6 + 7, 11) > 0.63, "ashtiles")

    repaint("tiles", paving_looks)


def free(w, x, y, z):
    return all(0 <= v < s for v, s in zip((x, y, z), w.grid.shape)) and w.grid[x, y, z] == 0


def banner(w, x, y_top, z, length=5, face="s", wide=1):
    """A war banner hanging on a wall, ``wide`` cloths side by side."""
    for k in range(wide):
        bx, bz = (x + k, z) if face in "sn" else (x, z + k)
        for i in range(length):
            part = "banner_top" if i == 0 else "banner_end" if i == length - 1 else \
                "banner_eye" if i == max(1, length // 2 - 1) else "banner_mid"
            if wide >= 3:
                part = "drape_end" if i == length - 1 else "banner_eye" if (
                    k == wide // 2 and i == max(1, length // 3)) else "banner_top" if i == 0 else "drape"
            if free(w, bx, y_top - i, bz):
                w.set(bx, y_top - i, bz, f"{part}_{face}")


def vines(w, x, y_top, z, length, face="s"):
    for i in range(length):
        if free(w, x, y_top - i, z):
            w.set(x, y_top - i, z, f"vine_{face}")


def gibbet(w, x, y_top, z, drop):
    """A cage with someone still in it, hanging on a chain."""
    for k in range(drop):
        w.set(x, y_top - k, z, "chain")
    w.set(x, y_top - drop, z, "cage")


def gibbet_post(w, x, y, z, side, rng):
    pillar(w, x, z, y, y + 6, False)
    w.set(x, y + 7, z, "wall")
    for k in (1, 2, 3):
        w.set(x + side * k, y + 6, z, "branch_x")
    gibbet(w, x + side * 3, y + 5, z, 2)


def scatter(w, rng, xs, zs, kinds, count, ground, clear=None):
    """Drops small growths and remains on the ground."""
    for _ in range(count):
        x, z = rng.randrange(*xs), rng.randrange(*zs)
        if clear and clear(x, z):
            continue
        y = ground(x, z)
        if y is None or not free(w, x, y + 1, z):
            continue
        kind = rng.choice(kinds)
        w.set(x, y + 1, z, kind)
        if kind in ("crystal", "cap") and rng.random() < 0.5:
            w.light((x + 0.5, y + 2.0, z + 0.5), RED_LIGHT if kind == "crystal" else EMBER, 6 if kind == "crystal" else 4.5)


def top_of(w, x, z, limit=80):
    column = np.nonzero(w.grid[x, :limit, z])[0]
    return int(column.max()) if len(column) else None


def embers(w, rng, lo, hi, count, size=0.13):
    for _ in range(count):
        p = [rng.uniform(a, b) for a, b in zip(lo, hi)]
        kind = rng.random()
        colour = (255, 150, 60) if kind < 0.3 else (232, 66, 28) if kind < 0.65 else (122, 106, 102)
        w.embers.append((p, colour, size * rng.uniform(0.6, 1.5)))


def sentinel(w, cx, base, cz, height, rng, lamp=True):
    """A hooded stone watcher, huge, both hands on the pommel of a sword as long as its robe; two eyes burn in the
    shadow of the hood. It looks south, at whoever comes."""
    h = height
    w.fill((cx - int(h * .22), base, cz - int(h * .22)), (cx + int(h * .22), base + 2, cz + int(h * .16)), "ashlar")
    w.fill((cx - int(h * .22) - 1, base + 3, cz - int(h * .22) - 1),
           (cx + int(h * .22) + 1, base + 3, cz + int(h * .16) + 1), "arcade")
    foot, top = base + 4, base + h
    level = lambda v: int(round(foot + (top - foot) * v))
    for y in range(foot, level(0.7) + 1):  # the robe, flaring at the hem and falling in deep folds
        v = (y - foot) / (top - foot)
        rx, rz = h * (0.165 - 0.1 * min(v, 0.55)), h * (0.12 - 0.06 * min(v, 0.55))
        if v > 0.58:  # the shoulders
            rx = h * (0.11 + 0.07 * math.sin((v - 0.58) / 0.12 * math.pi * 0.75))
        for x in range(int(cx - rx - 3), int(cx + rx + 4)):
            for z in range(int(cz - rz - 3), int(cz + rz + 4)):
                fold = 1 + (0.17 * math.cos((x - cx) * 1.7) if v < 0.55 else 0)
                if ((x - cx) / (rx + .3)) ** 2 + ((z - cz) / (rz * fold + .3)) ** 2 <= 1:
                    trim = v < 0.035 or 0.565 < v < 0.59
                    w.set(x, y, z, "arcade" if trim else "ashstone" if fold < 0.93 else "sentinel_stone")
    # the hood: a pointed cowl, open and black in front
    low, high = level(0.7), level(1.0)
    for y in range(low, high + 1):
        t = (y - low) / (high - low)
        rx = h * 0.125 * (1 - max(0, t - 0.45) ** 1.5 * 2.1) * (0.9 + 0.1 * min(1, t * 4))
        opening = rx * 0.68 * math.sqrt(max(0, 1 - ((t - 0.34) / 0.36) ** 2)) if t < 0.7 else 0
        lean = max(0, t - 0.6) * h * 0.12  # the peak droops forward
        for x in range(int(cx - rx - 2), int(cx + rx + 3)):
            for z in range(int(cz - rx - 5), int(cz + rx + 3)):
                if ((x - cx) / (rx + .3)) ** 2 + ((z - cz + lean) / (rx * 0.92 + .3)) ** 2 > 1:
                    continue
                if opening and abs(x - cx) <= opening and z < cz + 1:
                    w.set(x, y, z, None)
                else:
                    rim = opening and abs(x - cx) <= opening + 1.3 and z < cz - rx * 0.4
                    w.set(x, y, z, "arcade" if rim else "sentinel_stone")
        if opening:  # the dark inside
            w.fill((int(cx - opening), y, cz + 1), (int(cx + opening), y, cz + 1), "void")
    eye_y = level(0.815)
    gap, size = max(2, int(round(h * 0.045))), 2 if h >= 40 else 1
    for side in (-1, 1):
        for k in range(size):
            ex = cx + side * (gap - 1 + k)
            for z in (cz - 1, cz, cz + 1):
                w.set(ex, eye_y + k, z, "light" if z == cz - 1 else "void")
    w.light((cx + 0.5, eye_y + 0.5, cz - 3), RED_LIGHT, h * 0.22)
    # the sword: a pale blade with a dark groove, a wide bronze guard, and the hands closed over the grip
    front = int(cz - h * 0.14) - 4
    hands = level(0.5)
    guard = hands - 4
    for y in range(foot - 1, guard):
        half = min(2, (y - foot + 2) // 2)
        for x in range(cx - half, cx + half + 1):
            w.set(x, y, front, "rune_blade" if x == cx else "iron")
        if abs(half) == 2:
            w.set(cx - 2, y, front, "steel")
            w.set(cx + 2, y, front, "steel")
        w.set(cx, y, front + 1, "iron")
    span_ = int(h * .15)
    w.fill((cx - span_, guard, front - 1), (cx + span_, guard + 1, front), "iron")
    for side in (-1, 1):  # the guard's arms bend down to a point
        w.fill((cx + side * span_, guard - 3, front - 1), (cx + side * span_, guard - 1, front), "iron")
        w.set(cx + side * span_, guard - 4, front - 1, "fang_down")
    w.set(cx, guard, front - 2, "rune")
    w.fill((cx - 1, guard + 2, front), (cx + 1, hands + 2, front), "iron")
    w.fill((cx - 3, hands - 1, front - 1), (cx + 3, hands + 1, front), "sentinel_stone")
    w.fill((cx - 3, hands, front - 1), (cx + 3, hands, front - 1), "ashstone")
    w.fill((cx - 1, hands + 3, front - 1), (cx + 1, hands + 4, front + 1), "rune")
    for side in (-1, 1):  # sleeves from the shoulders to the hands
        for k in range(16):
            t = k / 15
            x = int(round(cx + side * (h * 0.165 * (1 - t) + 3.5 * t)))
            y = int(round(level(0.64) * (1 - t) + hands * t - math.sin(t * math.pi) * h * 0.07))
            z = int(round((cz - 1) * (1 - t) + front * t))
            w.fill((x - 1, y - 1, z), (x + 1, y + 1, z + 1), "sentinel_stone")
        if lamp:
            bx = cx + side * int(h * 0.24)
            pillar(w, bx, front - 2, base, base + 6, False)
            w.set(bx, base + 7, front - 2, "brazier")
            w.light((bx + 0.5, base + 10, front - 4), EMBER, h * 0.8)
    for dx in (-h * 0.12, h * 0.12):  # firelight from below picks out the folds and the face
        w.light((cx + dx, base + 6, front - 9), (150, 62, 40), h * 0.62)
    w.light((cx + 0.5, level(0.62), front - 12), (120, 40, 30), h * 0.55)
    w.light((cx + 0.5, level(0.2), front - 3), RED_LIGHT, h * 0.22)


def ribcage(w, cx, base, z0, z1, rng, radius=12, height=15):
    """The bones of something enormous, the path leading in under its ribs."""
    count = (z1 - z0) // 10 + 1
    for n in range(count):
        z = z0 + n * 10
        scale = 0.68 + 0.32 * math.sin(math.pi * (n + 0.8) / (count + 0.8))
        r, hh = radius * scale, height * scale
        for side in (-1, 1):
            broken = rng.random() < 0.16
            curve = []
            for k in range(41):
                t = k / 40 * (0.55 if broken else 0.93)
                curve.append((cx + side * r * math.cos(t * math.pi / 2) ** 0.62,
                              base + hh * math.sin(t * math.pi / 2) ** 0.9, z + 2.2 * math.sin(t * math.pi * 0.55)))
            sweep(w, curve[:18], "bone", 2)
            sweep(w, curve[17:], "bone")
    # the spine along the top, broken in places, each vertebra with its thorn
    for z in range(z0 - 2, z1 + 5):
        k = (z - z0) / max(1, z1 - z0)
        y = int(round(base + height * (0.66 + 0.34 * math.sin(math.pi * min(1, max(0, k))))))
        if (z - z0) % 17 in (9, 10):
            continue
        w.fill((cx - 1, y, z), (cx + 1, y, z), "bone")
        if (z - z0) % 3 == 0:
            w.fill((cx, y + 1, z), (cx, y + 3, z), "bone")


def beast_skull(w, cx, base, cz, rng, scale=1.0, turn=0.0):
    """turn: radians its snout is swung from south towards west."""
    co, si = math.cos(turn), math.sin(turn)
    at = lambda lx, lz: (cx + (lx * co + lz * si) * scale, cz + (-lx * si + lz * co) * scale)
    """The beast's skull, lying by the path, jaws open, a single ember still deep in one socket."""
    s_ = scale
    for x in range(int(cx - 21 * s_), int(cx + 22 * s_)):
        for y in range(base, int(base + 17 * s_)):
            for z in range(int(cz - 21 * s_), int(cz + 22 * s_)):
                rx, rz = (x - cx) / s_, (z - cz) / s_
                dx, dy, dz = rx * co - rz * si, (y - base) / s_, rx * si + rz * co
                cranium = (dx / 6.6) ** 2 + ((dy - 7) / 5.0) ** 2 + (dz / 6.4) ** 2 <= 1
                brow = abs(dx) <= 6.4 and 9.4 <= dy <= 10.8 and -6.6 <= dz <= -3.6
                snout = -17 <= dz <= -4 and abs(dx) <= 3.9 + dz * 0.13 and 4.4 <= dy <= 8.4 + dz * 0.17
                jaw = -15 <= dz <= 0 and 2.0 <= abs(dx) - (dz + 15) * 0.13 <= 3.6 and 0 <= dy <= 1.3
                hinge = -2 <= dz <= 1 and 3.4 <= abs(dx) <= 5.6 and 0 <= dy <= 5
                socket = ((dz + 2.2) / 2.7) ** 2 + ((dy - 7.6) / 2.25) ** 2 <= 1 and abs(dx) > 1.8
                nostril = (((dz + 10) / 3.2) ** 2 + ((dy - 6.1) / 0.95) ** 2 <= 1 and abs(dx) > 1.2) or (
                    abs(dz + 15.5) < 1 and abs(dy - 6) < 0.9)
                horn_t = (dz + 1) / 11
                horn = 0 <= horn_t <= 1 and (abs(dx) - 5.4 - horn_t * 3.4) ** 2 + (
                    dy - 9.5 - horn_t * 6.5) ** 2 <= (2.4 - horn_t * 1.2) ** 2
                if (socket or nostril) and not brow:
                    if cranium or snout:
                        w.set(x, y, z, "void" if abs(dx) <= 3.2 else None)
                    continue
                if (cranium or brow or snout or jaw or hinge or horn) and not nostril:
                    w.set(x, y, z, "bone")
    ex, ez = at(3.2, -2.4)
    w.set(int(round(ex)), int(base + 7.6 * s_), int(round(ez)), "light")
    lx, lz = at(7, -2.4)
    w.light((lx, base + 8 * s_, lz), RED_LIGHT, 9)
    bone = w.ids["bone"]
    for k in range(-16, -4, 2):  # fangs: hung under the upper jaw, standing on the lower one
        for side in (-1, 1):
            for tag, lx, lz in (("down", side * (3.2 + k * 0.12), k), ("up", side * (2.8 + (k + 16) * 0.12), k + 1)):
                tx, tz = (int(round(v)) for v in at(lx, lz))
                column = np.nonzero(w.grid[tx, base:base + int(13 * s_), tz] == bone)[0] + base
                split = base + 3.0 * s_
                part = column[column > split] if tag == "down" else column[column <= split]
                if len(part):
                    y = int(part.min()) - 1 if tag == "down" else int(part.max()) + 1
                    if free(w, tx, y, tz):
                        w.set(tx, y, tz, f"fang_{tag}")


def floating_rock(w, cx, cy, cz, r, rng, glow=True):
    """A rock torn loose, hanging in the air."""
    n = noise2(int(cx * 13 + cz))
    for x in range(int(cx - r - 2), int(cx + r + 3)):
        for y in range(int(cy - r * 1.7), int(cy + r * 0.45) + 1):
            for z in range(int(cz - r - 2), int(cz + r + 3)):
                depth = max(0, cy - y) / (r * 1.7)
                rr = r * (1 - depth) * (0.72 + 0.56 * n(x / 2.8, z / 2.8 + y / 3.2))
                if math.hypot(x - cx, z - cz) <= rr:
                    w.set(x, y, z, "fissure" if rng.random() < 0.025 else "ash" if y >= int(cy + r * 0.4) else "ashstone")
    if glow:
        w.light((cx, cy - r * 2.0, cz), RED_LIGHT, r * 2.4)


# ---------------------------------------------------------------- the zones (x east, z north, SEA = the Ichor's surface)

SEA = 8


def tower(w, cx, cz, r, y0, y1, rng, spire=0, windows=True):
    """A round brick tower with a pointed iron-dark spire and slit windows burning red."""
    for y in range(y0, y1 + 1):
        for x in range(cx - r, cx + r + 1):
            for z in range(cz - r, cz + r + 1):
                d = math.hypot(x - cx, z - cz)
                if d <= r + 0.3:
                    w.set(x, y, z, brick_mix(rng, 0.01))
        if windows and y % 9 == 4 and y < y1 - 3:
            for k, glass in enumerate(("window", "window", "window_top")):
                w.set(cx, y + k, cz - r, glass)
                w.set(cx - r, y + k, cz, glass)
                w.set(cx + r, y + k, cz, glass)
            w.set(cx, y - 1, cz - r - 1, "slab_top")
    for x in range(cx - r - 1, cx + r + 2):  # the overhanging crown with merlons
        for z in range(cz - r - 1, cz + r + 2):
            d = math.hypot(x - cx, z - cz)
            if d <= r + 1.3:
                w.set(x, y1 + 1, z, "tiles")
                if d > r + 0.2:
                    w.set(x, y1, z, "chiseled")
                    if (x + z) % 2 == 0:
                        w.set(x, y1 + 2, z, "riftbrick")
    for k in range(spire):
        rr = (r - 0.2) * (1 - k / spire)
        for x in range(cx - r, cx + r + 1):
            for z in range(cz - r, cz + r + 1):
                if math.hypot(x - cx, z - cz) <= rr + 0.2:
                    w.set(x, y1 + 2 + k, z, "shingles")
    if spire:
        w.fill((cx, y1 + 2 + spire, cz), (cx, y1 + 4 + spire, cz), "chain")


def arch_gate(w, cx, y, z, half, height, rng, depth=3, open_=True):
    """A gateway through a wall: two piers, a pointed arch, a closed eye over it, a grate half raised."""
    for dz in range(depth):
        for x in range(cx - half - 3, cx + half + 4):
            for yy in range(y, y + height + 5):
                ax = abs(x - cx)
                top = y + height - max(0, ax - 1)
                if ax <= half and yy <= top:
                    w.set(x, yy, z + dz, None)
                elif ax <= half + 3:
                    edge = ax == half + 1 and yy <= y + height - half + 1 or (ax <= half and yy == top + 1)
                    w.set(x, yy, z + dz, "pillar" if ax == half + 1 and yy <= y + height - half else
                          "chiseled" if edge else brick_mix(rng, 0.03))
    w.set(cx, y + height + 2, z - 1, "rune")
    for x in range(cx - half - 3, cx + half + 4, 2):
        w.set(x, y + height + 5, z, "wall")
    if open_:
        for x in range(cx - half, cx + half + 1):
            for yy in range(y + height - half - 1, y + height + 1):
                if yy <= y + height - max(0, abs(x - cx) - 1):
                    w.set(x, yy, z + 1, "grate_x")
    for side in (-1, 1):
        x = cx + side * (half + 2)
        w.set(x, y + 3, z - 1, "sconce_s")
        w.light((x + 0.5, y + 3.5, z - 1.5), WARM, 10)


def staged(scene, ox, oz, dy, from_z, cam, target, extra=None):
    """The scene put in its true place in the plan, ``dy`` higher, with the full-size Keep beyond it. Returns the
    world, the camera and its target, and where the Eye hangs seen from there (as client/RiftSky aims it)."""
    if dy:
        sx, sy, sz = scene.grid.shape
        tall = make_world((sx, sy + dy, sz))
        tall.grid[:, dy:, :] = scene.grid
        tall.grid[:, :dy, :] = scene.grid[:, 0:1, :]  # whatever stood on the floor reaches down to the Ichor
        up = np.array((0, dy, 0), np.float32)
        tall.lights = [(p + up, c, r) for p, c, r in scene.lights]
        lift = lambda p: (p[0], p[1] + dy, p[2])
        tall.embers = [(lift(p), c, k) for p, c, k in scene.embers]
        tall.chains = [(lift(a), lift(b), sag, link) for a, b, sag, link in scene.chains]
        scene = tall
        cam, target = lift(cam), lift(target)
    eye = eye_from(cam[0] - ox, cam[2] - oz, cam[1] - SEA)
    w, cam, target = rift_keep.stage(sys.modules[__name__], scene, ox, oz, random.Random(55), cam, target, from_z,
                                     extra)
    return w, cam, target, eye


def eye_from(x, z, height):
    """The Eye's direction from a place in the plan: the same numbers as client/RiftSky."""
    away = math.hypot(x, 518 - z)
    pitch = min(1.1, max(0.55, math.atan2(250 - height, away) + 0.17))
    flat = math.hypot(x, 578 - z)
    return (-x / flat, math.tan(pitch), (578 - z) / flat)


def colossus(w, hx, hy, hz, turn, rng):
    """The Fallen Colossus: a pale stone head, crowned, half sunk and leaning, one eye still burning. Its face looks
    south, turned ``turn`` radians towards the path in the east."""
    lean = math.radians(14)
    for x in range(hx - 18, hx + 19):
        for y in range(2, hy + 22):
            for z in range(hz - 18, hz + 19):
                dx, dy, dz = x - hx, y - hy, z - hz
                u = dx * math.cos(turn) + dz * math.sin(turn)
                f = dx * math.sin(turn) - dz * math.cos(turn)  # out of the face
                u, v = u * math.cos(lean) + dy * math.sin(lean), -u * math.sin(lean) + dy * math.cos(lean)
                width = 9.5 if v > -2 else 9.5 + (v + 2) * 0.42
                if width <= 0:
                    continue
                skull = (u / width) ** 2 + (max(0, v) / 11.5) ** 2 + (f / 8.0) ** 2 <= 1 and v > -11
                brow = 3.5 <= v <= 5.5 and 5 < f <= 9.3 - abs(u) * 0.28 and abs(u) < 8.5
                nose = abs(u) <= 1.2 + max(0, -v) * 0.2 and -3.5 <= v <= 4 and 5 < f <= 9.8 - max(0, v) * 0.35
                lips = abs(u) <= 4 and (-7 <= v <= -6 or -9 <= v <= -8) and 4 < f <= 8
                crown = 8 <= v <= 10 and (u / 10.2) ** 2 + (f / 8.8) ** 2 <= 1
                spike = 10 < v <= 16 - abs((u % 4.4) - 2.2) * 3 and 0.62 < (u / 10) ** 2 + (f / 8.6) ** 2 <= 1.05
                if not (skull or brow or nose or lips or crown or spike):
                    continue
                socket = 1.7 <= abs(u) <= 6.3 and -0.8 <= v <= 3.4 and (abs(abs(u) - 4) / 2.5) ** 2 + (
                    (v - 1.3) / 2.2) ** 2 <= 1
                if socket and f > 3.2 and not brow:
                    if f <= 4.6:
                        w.set(x, y, z, "light" if u > 0 and abs(u - 4) < 1.7 and abs(v - 1.2) < 1.2 else "ashstone")
                    else:
                        w.set(x, y, z, None)
                    continue
                r = rng.random()
                crack_line = abs(u + 2 - v * 0.45 + math.sin(v * 1.3)) < 0.55 and v > 3
                name = "ashstone" if crack_line else "chiseled" if crown else "bone"
                if name == "bone" and r < 0.22:
                    name = "ash"
                w.set(x, y, z, name)
    fx, fz = hx + math.sin(turn) * 11 + math.cos(turn) * 4, hz - math.cos(turn) * 11 + math.sin(turn) * 4
    w.light((fx, hy + 2, fz), RED_LIGHT, 13)
    w.light((hx + math.sin(turn) * 17, hy - 2, hz - math.cos(turn) * 17), EMBER, 18)


def shore(small):
    rng = random.Random(1)
    w = make_world((120, 80, 180))
    n, n2 = noise2(2), noise2(3)
    for x in range(120):
        for z in range(119):
            path_x = 60 + math.sin(z / 17) * 7
            edge = 24 + 8 * n(x / 9, z / 11) - max(0, z - 60) * 0.12
            d = min(x - (path_x - edge), (path_x + edge) - x, z - 6 + 6 * n2(x / 7, 0.5))
            if d < 0:
                continue
            top = SEA + int(min(d / 3.5, 2) + n(x / 13, z / 13) * 3 + max(0, abs(x - path_x) - 13) * 0.22 * n2(x / 6, z / 6) * 2)
            w.fill((x, 0, z), (x, top, z), "ashstone")
            if n2(x / 5.5, z / 5.5) > 0.36 and d > 2.5:
                w.set(x, top, z, "ash")
            if n(x / 3.1 + 9, z / 3.1) > 0.83 and d > 2:
                w.set(x, top, z, "fissure")
                if rng.random() < 0.16:
                    w.light((x + 0.5, top + 1.4, z + 0.5), EMBER, 5)
            if abs(x - path_x) < 2.6 - (rng.random() < 0.25):
                flat = SEA + 3
                w.fill((x, 0, z), (x, flat - 1, z), "ashstone")
                w.fill((x, flat, z), (x, top + 4, z), None)
                w.set(x, flat, z, rng.choice(("tiles", "tiles", "tiles", "cracked", "ash")))
    ground = lambda x, z: max((y for y in range(60) if w.grid[x, y, z]), default=SEA - 1)
    for x, z in ((41, 30), (81, 40), (50, 49), (78, 63), (49, 94), (86, 87), (80, 24), (74, 33), (54, 106), (72, 106)):
        dead_tree(w, x, ground(x, z) + 1, z, rng, rng.randrange(6, 10))
    for z in (24, 44, 66, 90):
        x = int(60 + math.sin(z / 17) * 7) + (4 if (z // 20) % 2 else -4)
        gy = ground(x, z)
        w.set(x, gy + 1, z, "pillar")
        w.set(x, gy + 2, z, "wall")
        lantern(w, x, gy + 3, z)
    colossus(w, 37, SEA + 8, 76, math.radians(34), rng)
    # the Ash Gate and the wall it closes the shore with
    for x in range(30, 92):
        h = 9 + int(3 * n(x / 4, 5))
        masonry(w, (x, SEA, 112), (x, SEA + h, 113), rng)
    gx = int(60 + math.sin(112 / 17) * 7)
    arch_gate(w, gx, SEA + 4, 111, 3, 9, rng)
    for dx in (-10, 10):
        tower(w, gx + dx, 113, 3, SEA, SEA + 19, rng, 8)
    # arrival: a ring of tiles, and the first reliquary beside it
    ax, az = int(60 + math.sin(24 / 17) * 7), 24
    for x in range(ax - 4, ax + 5):
        for z in range(az - 4, az + 5):
            r = math.hypot(x - ax, z - az)
            if r <= 4.3:
                w.fill((x, SEA + 4, z), (x, SEA + 12, z), None)
                w.set(x, SEA + 3, z, "rune" if 3.2 < r <= 4.3 and (x + z) % 3 == 0 else "tiles")
    reliquary(w, ax + 3, SEA + 4, az + 2)
    path = lambda x, z: abs(x - (60 + math.sin(z / 17) * 7)) < 3.5 or math.hypot(x - ax, z - az) < 6
    ground2 = lambda x, z: top_of(w, x, z, SEA + 12)
    scatter(w, rng, (36, 86), (18, 104), ("thorn", "thorn", "thorn", "rubble"), 170, ground2, path)
    scatter(w, rng, (38, 84), (20, 100), ("crystal", "cap", "cap"), 34, ground2, path)
    scatter(w, rng, (48, 74), (22, 96), ("skull", "skull", "skulls"), 20, ground2, path)
    for dx, dz in ((-6, 3), (7, -2)):
        gibbet_post(w, ax + dx, SEA + 4, az + 12 + dz, 1 if dx < 0 else -1, rng)
    for side in (-1, 1):
        x = gx + side * 5
        banner(w, x - (1 if side < 0 else 0), SEA + 15, 110, 7, "s", 2)
    weather(w, foot=SEA + 4)
    embers(w, rng, (42, SEA + 4, 18), (80, SEA + 22, 70), 520)
    w, cam, look, eye = staged(w, 60, 10, 2, 112, (ax - 1.5, SEA + 9.5, 12), (ax + 1.0, SEA + 19, 60))
    return render(w, cam, look, small, fov=86, fog=210, eye_dir=eye, eye_size=0.24, sea=SEA - 0.12,
                  ambient=(168, 116, 114))


def bridges(small):
    rng = random.Random(4)
    w = make_world((130, 80, 190))
    deck = SEA + 14
    n = noise2(6)

    def stack(cx, cz, r, top):
        for y in range(0, top + 1):
            grow = 1.0 + max(0, (top - y)) * 0.012 + (n(y / 3, cx) - 0.5) * 0.45
            if y < SEA + 3:
                grow += (SEA + 3 - y) * 0.12
            for x in range(int(cx - r * 1.8), int(cx + r * 1.8) + 1):
                for z in range(int(cz - r * 1.8), int(cz + r * 1.8) + 1):
                    if math.hypot(x - cx, z - cz) <= r * grow * (0.82 + 0.36 * n(x / 3.2, z / 3.2)):
                        w.set(x, y, z, "fissure" if rng.random() < 0.006 else "ashstone")

    def span(z0, z1, half, broken=()):
        """A straight bridge of brick on broad arches: piers with cutwaters every 18 blocks, a parapet, lanterns."""
        bay, pw = 18, 4
        for z in range(z0, z1 + 1):
            k = (z - z0) % bay
            for x in range(65 - half, 66 + half):
                if (x, z) in broken:
                    continue
                side = abs(x - 65) == half
                if k < pw:
                    masonry(w, (x, 0, z), (x, deck - 1, z), rng, 0.012)
                else:
                    t = (k - pw + 0.5) / (bay - pw) * 2 - 1
                    under = deck - 3 - int(round((1 - math.sqrt(max(0, 1 - t * t))) * 8))
                    masonry(w, (x, under, z), (x, deck - 1, z), rng, 0.012)
                    w.set(x, under, z, "chiseled" if side else "riftbrick")
                w.set(x, deck, z, "cracked" if rng.random() < 0.1 else "tiles")
            for sx in (65 - half, 65 + half):
                if (sx, z) in broken:
                    continue
                if k in (0, pw - 1):
                    pillar(w, sx, z, deck + 1, deck + 2, False)
                    lantern(w, sx, deck + 3, z) if k == 0 else w.set(sx, deck + 3, z, "wall")
                else:
                    w.set(sx, deck + 1, z, "wall_z")
                out = sx + (1 if sx > 65 else -1)
                w.set(out, deck, z, "slab_top")
                if k < pw:  # buttresses and cutwaters round each pier
                    masonry(w, (out, 0, z), (out, deck - 2, z), rng)
                    w.set(out, deck - 1, z, f"stair_{'w' if sx > 65 else 'e'}")
                    if 0 < k < pw - 1:
                        far = out + (1 if sx > 65 else -1)
                        masonry(w, (far, 0, z), (far, SEA + 3, z), rng)
                        w.set(far, SEA + 4, z, f"stair_{'w' if sx > 65 else 'e'}")
                    if k == 1:
                        w.set(out, deck - 4, z, "sconce_" + ("e" if sx > 65 else "w"))
                        w.light((out + (1.8 if sx > 65 else -0.8), deck - 3.5, z + 0.5), WARM, 12)
                    if k == pw + 7:  # the Ichor's glare under each vault
                        w.light((out + 0.5, SEA + 2, z + 0.5), RED_LIGHT, 13)

    broken = {(x, z) for x in range(67, 71) for z in range(52, 57) if x + (z % 3) > 68}
    span(30, 101, 4, broken)
    stack(65, 12, 17, deck - 1)
    for x in range(48, 83):
        for z in range(0, 31):
            if w.grid[x, deck - 1, z]:
                w.set(x, deck, z, "ash" if n(x / 4, z / 4) > 0.4 else "ashstone")
    for z in range(0, 31):
        for x in range(63, 68):
            w.set(x, deck, z, "tiles")
    for x, z in ((54, 18), (55, 6)):
        dead_tree(w, x, deck + 1, z, rng, 7)
    stack(65, 116, 15, deck - 1)
    for x in range(44, 87):
        for z in range(101, 134):
            if w.grid[x, deck - 1, z]:
                w.set(x, deck, z, "tiles" if abs(x - 65) < 6 else "ashstone")
    arch_gate(w, 65, deck + 1, 118, 3, 10, rng)
    for dx in (-10, 10):
        tower(w, 65 + dx, 120, 3, deck - 2, deck + 18, rng, 9)
    span(134, 150, 4)
    # the Hanging Stone: a rock held over the water by chains
    hx, hy, hz = 24, SEA + 38, 78
    for x in range(hx - 10, hx + 11):
        for y in range(hy - 14, hy + 5):
            for z in range(hz - 9, hz + 10):
                r = 9 * (1 - max(0, hy - y) / 15) * (0.75 + 0.5 * n(x / 3, z / 3 + y / 4))
                if y <= hy + 2 and math.hypot(x - hx, z - hz) <= r:
                    w.set(x, y, z, "fissure" if rng.random() < 0.02 else "ashstone")
    w.light((hx + 8, hy - 8, hz - 6), RED_LIGHT, 16)
    for a, b, sag in (((hx - 6, hy + 2, hz), (2, 79, hz + 12), 0), ((hx + 5, hy + 2, hz - 3), (50, 79, 60), 0),
                      ((hx + 7, hy - 2, hz), (60, deck - 6, 82), 5), ((hx - 4, hy - 4, hz + 5), (6, SEA - 1, 108), 4),
                      ((hx + 2, hy - 8, hz - 4), (26, SEA - 1, 62), 0)):
        chain_line(w, a, b, sag)
    # a side path out to a Watch Beacon on its own stack
    for x in range(70, 98):
        for z in range(77, 80):
            if x not in (86, 87) or z == 78:
                w.set(x, deck, z, "tiles" if x < 84 else "slab_top")
        if x < 94 and x % 4 == 0:
            for z in (76, 80):
                w.set(x, deck, z, "iron")
                w.set(x, deck + 1, z, "wall")
                chain_line(w, (x + 0.5, deck + 1.9, z + 0.5), (x + 4.5, deck + 1.9, z + 0.5), 0.9, 0.7)
    stack(103, 78, 7, deck - 1)
    for dx in range(-4, 5):
        for dz in range(-4, 5):
            if math.hypot(dx, dz) <= 4.3:
                w.set(103 + dx, deck, 78 + dz, "tiles")
    for dx, dz in ((-3, -3), (3, -3), (-3, 3), (3, 3)):
        pillar(w, 103 + dx, 78 + dz, deck + 1, deck + 4)
    w.set(103, deck + 1, 78, "chiseled")
    w.set(103, deck + 2, 78, "brazier")
    w.light((103.5, deck + 4.5, 78.5), EMBER, 18)
    reliquary(w, 106, deck + 1, 80)
    for cx, cz, h in ((14, 130, 26), (112, 126, 20), (20, 36, 5)):
        stack(cx, cz, 4, SEA + h)
    for z in range(30, 100, 18):  # banners down every pier, creepers under the parapet
        banner(w, 71, deck - 2, z + 1, 7, "w", 2)
        for k in range(4, 17):
            if rng.random() < 0.34:
                vines(w, 70, deck - 1, z + k, rng.randrange(1, 5), "w")
    for z, drop in ((40, 5), (58, 8), (94, 4)):  # cages slung from the bridge's flank
        w.fill((70, deck, z), (72, deck, z), "iron")
        gibbet(w, 72, deck - 1, z, drop)
    ground2 = lambda x, z: top_of(w, x, z, deck + 2)
    scatter(w, rng, (40, 112), (4, 134), ("crystal", "cap"), 120, ground2, lambda x, z: 58 < x < 73)
    scatter(w, rng, (48, 84), (4, 30), ("thorn", "thorn", "skull", "rubble"), 70, ground2, lambda x, z: 61 < x < 69)
    weather(w, waterline=SEA)
    embers(w, rng, (45, SEA, 22), (110, deck + 14, 90), 480)
    w, cam, look, eye = staged(w, 70, -93, 6, 244, (112, deck + 7, 17), (68, deck + 29, 78))
    return render(w, cam, look, small, fov=100, fog=230, eye_dir=eye, eye_size=0.23, sea=SEA - 0.12,
                  ambient=(184, 126, 122))


def house(w, x0, x1, z0, z1, y, rng, height, front):
    """A ruined brick house: walls broken to different heights, pillared corners, tall windows, a few beams left."""
    n = noise2(x0 * 7 + z0)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            onx, onz = x in (x0, x1), z in (z0, z1)
            w.set(x, y, z, "cracked" if rng.random() < 0.3 else "tiles")
            if not (onx or onz):
                if rng.random() < 0.07:
                    w.set(x, y + 1, z, "rubble")
                continue
            h = int(height * (0.45 + 0.75 * n(x / 3.5, z / 3.5)))
            if onx and onz:
                pillar(w, x, z, y + 1, y + min(h + 1, height + 1), False)
                continue
            for yy in range(y + 1, y + 1 + min(h, height)):
                along = (z - z0) if onx else (x - x0)
                level = (yy - y - 1) % 6
                if along % 4 == 2 and 1 <= level <= 3:
                    w.set(x, yy, z, "grate_z" if onx else "grate_x") if rng.random() < 0.25 else None
                    continue
                w.set(x, yy, z, "chiseled" if level == 5 else brick_mix(rng, 0.015))
            if h < height and rng.random() < 0.5:
                w.set(x, y + 1 + h, z, rng.choice(("slab", "wall")))
    if front is not None:  # a doorway on the street side
        dz = (z0 + z1) // 2
        for yy in range(y + 1, y + 4):
            w.set(front, yy, dz, None)
            w.set(front, yy, dz + 1, None)
    for z in range(z0 + 2, z1 - 1, 3):  # charred roof beams
        if rng.random() < 0.7:
            end = rng.randrange(x0 + 3, x1 + 1)
            for x in range(x0 + 1, end):
                w.set(x, y + height - 1, z, "branch_x")


def ward(small):
    rng = random.Random(8)
    w = make_world((130, 90, 190))
    base = SEA + 4
    n = noise2(9)
    for x in range(130):
        for z in range(190):
            top = base if 20 <= x <= 110 else base - int(abs(x - 65) - 45) // 2
            w.fill((x, 0, z), (x, max(SEA, top), z), "ashstone")
    for x in range(24, 107):
        for z in range(0, 150):
            street = abs(x - 65) <= 5 or (46 <= z <= 54) or math.hypot(x - 65, z - 74) <= 15
            if street:
                w.set(x, base, z, "cracked" if rng.random() < 0.08 else "ash" if n(x / 5, z / 5) > 0.74 else "tiles")
            elif n(x / 4, z / 4) > 0.55:
                w.set(x, base, z, "ash")
            if abs(abs(x - 65) - 6) == 0 and not 46 <= z <= 54 and z < 62:
                w.set(x, base, z, "riftbrick")
    for z0, z1, hl, hr in ((12, 24, 11, 13), (27, 43, 15, 10), (57, 70, 9, 14), (88, 102, 14, 12), (105, 118, 10, 16)):
        shift = rng.randrange(0, 3)
        left = 57 - (14 if 55 < z0 < 90 else 0)
        right = 73 + (14 if 55 < z0 < 90 else 0)
        house(w, left - 12 - shift, left, z0, z1, base, rng, hl, left)
        house(w, right, right + 12 + shift, z0, z1, base, rng, hr, right)
        house(w, 26, 38, z0 + 3, z1 + 4, base, rng, hl + 2, None)
        house(w, 92, 104, z0 - 2, z1, base, rng, hr + 1, None)
    # the square: a dry well that runs with Ichor, and the Bell Tower beside it
    for dx in range(-5, 6):
        for dz in range(-5, 6):
            r = math.hypot(dx, dz)
            if r <= 4.4:
                w.set(65 + dx, base, 74 + dz, "ichor" if r <= 3.2 else "chiseled")
                if 3.2 < r:
                    w.set(65 + dx, base + 1, 74 + dz, "slab")
    pillar(w, 65, 74, base, base + 5, False)
    w.set(65, base + 6, 74, "rune")
    w.light((65.5, base + 3, 74.5), RED_LIGHT, 13)
    bx, bz = 80, 100
    masonry(w, (bx - 4, base + 1, bz - 4), (bx + 4, base + 34, bz + 4), rng)
    for dx in (-4, 4):
        for dz in (-4, 4):
            pillar(w, bx + dx, bz + dz, base + 1, base + 36)
    for y in (base + 12, base + 24, base + 34):
        w.fill((bx - 5, y, bz - 5), (bx + 5, y, bz + 5), "chiseled")
    w.fill((bx - 3, base + 26, bz - 4), (bx + 3, base + 32, bz + 4), None)
    w.fill((bx - 4, base + 26, bz - 3), (bx + 4, base + 32, bz + 3), None)
    w.fill((bx, base + 31, bz), (bx, base + 32, bz), "chain")
    for k, r in enumerate((1, 2, 2, 3)):
        w.fill((bx - r, base + 30 - k, bz - r), (bx + r, base + 30 - k, bz + r), "iron")
    w.light((bx + 0.5, base + 26.5, bz - 3), WARM, 12)
    for k in range(16):
        rr = int(round(5 * (1 - k / 16)))
        w.fill((bx - rr, base + 37 + k, bz - rr), (bx + rr, base + 37 + k, bz + rr), "ashstone")
    for z in (20, 40, 62, 96, 112):
        for x in (59, 71):
            if 55 < z < 90:
                x = 50 if x < 65 else 80
            w.set(x, base + 1, z, "pillar")
            w.set(x, base + 2, z, "wall")
            w.set(x, base + 3, z, "wall")
            lantern(w, x, base + 4, z)
    for _ in range(70):
        x, z = rng.randrange(56, 75), rng.randrange(8, 128)
        if w.grid[x, base + 1, z] == 0 and abs(x - 65) > 2:
            w.set(x, base + 1, z, "rubble")
    for x, z in ((52, 62), (78, 61), (55, 86)):
        if w.grid[x, base + 1, z] == 0:
            dead_tree(w, x, base + 1, z, rng, 6)
    reliquary(w, 59, base + 1, 33)
    for z0, z1 in ((12, 24), (27, 43), (88, 102), (105, 118)):
        zm = (z0 + z1) // 2
        banner(w, 58, base + 8, zm - 3, 5, "w", 2)
        banner(w, 72, base + 9, zm + 2, 6, "e", 2)
    for x, z in ((58, 17), (58, 31), (72, 35), (58, 63), (72, 92), (58, 96)):
        for k in range(3):
            vines(w, x, base + rng.randrange(5, 10), z + k * 2, rng.randrange(2, 7), "w" if x < 65 else "e")
    for x, z, drop in ((61, 28, 3), (69, 45, 4), (62, 92, 2)):  # cages from beams run out over the street
        side = -1 if x < 65 else 1
        wallx = 58 if side < 0 else 72
        w.fill((min(wallx, x), base + 10, z), (max(wallx, x), base + 10, z), "branch_x")
        gibbet(w, x, base + 9, z, drop)
    ground2 = lambda x, z: top_of(w, x, z, base + 1) if w.grid[x, base + 1, z] == 0 else None
    scatter(w, rng, (58, 73), (8, 120), ("skull", "skulls", "rubble", "rubble", "thorn"), 80, ground2,
            lambda x, z: abs(x - 65) < 3)
    scatter(w, rng, (40, 90), (56, 92), ("thorn", "cap", "crystal", "skull"), 50, ground2,
            lambda x, z: math.hypot(x - 65, z - 74) < 7)
    for dx, dz in ((-6, -3), (6, -3), (-3, -6), (3, -6)):
        if free(w, 65 + dx, base + 1, 74 + dz):
            w.set(65 + dx, base + 1, 74 + dz, "candles")
            w.light((65.5 + dx, base + 2, 74.5 + dz), EMBER, 5)
    for side in (-1, 1):
        banner(w, 65 + side * 11 - (1 if side < 0 else 0), base + 18, 126, 9, "s", 2)
    # the Keep Gate
    for x in range(22, 109):
        masonry(w, (x, base + 1, 128), (x, base + 20, 131), rng, 0.015)
        w.set(x, base + 21, 127, "chiseled")
        if x % 3:
            w.set(x, base + 22, 127, "riftbrick")
    arch_gate(w, 65, base + 1, 127, 5, 15, rng, 5)
    for dx in (-16, 16, -40, 40):
        tower(w, 65 + dx, 129, 5, base, base + 32, rng, 14)
    weather(w, foot=base + 1)
    embers(w, rng, (54, base + 1, 10), (76, base + 20, 70), 420)
    w.grid[:, :, 133:] = 0  # beyond the Keep Gate lies the gulf
    w, cam, look, eye = staged(w, 65, -224, 38, 346, (68.5, base + 8, 5), (63.5, base + 30, 60))
    return render(w, cam, look, small, fov=98, fog=230, eye_dir=eye, eye_size=0.22, sea=SEA - 0.12,
                  ambient=(184, 126, 122))


def keep(small):
    """The Black Keep at full size, seen from the last roofs of the Outer Ward, across the gulf."""
    rng = random.Random(12)
    ox, oz = 175, -200
    w = make_world((350, SEA + 274, 416))
    plan = rift_keep.Plan(sys.modules[__name__], w, ox, oz, rng)
    plan.build()
    plan.midland(236, bell=False)
    for side in (-1, 1):  # two stone watchers stand in the gulf before the gate
        x = side * 33
        ring = [(x + round(math.cos(k / 10 * math.tau) * 12), 368 + round(math.sin(k / 10 * math.tau) * 10))
                for k in range(10)]
        plan.land(ring, lambda _z: 40, noise2(71))
        sx, sy, sz = plan.at(x, 368, 40)
        sentinel(w, sx, sy, sz, 36, rng, lamp=False)
    for z in range(350, 384, 7):
        for x in (-5, 5):
            gx, gy, gz = plan.at(x, z, 43 + (z - 346) // 2)
            if free(w, gx, gy, gz):
                w.set(gx, gy, gz, "skulls" if (x + z) % 3 else "candles")
    weather(w, foot=SEA + 62, waterline=SEA, high_soot=0.03)
    cam = plan.at(44, 238, 78)
    embers(w, rng, (cam[0] - 60, cam[1] - 20, cam[2] + 10), (cam[0] + 30, cam[1] + 50, cam[2] + 110), 300, 0.22)
    return render(w, cam, plan.at(-2, 384, 118), small, fov=96, fog=700, silhouette=520, eye_dir=eye_from(44, 238, 78),
                  eye_size=0.24, sea=SEA - 0.12, ambient=(234, 166, 160))


def gate(small):
    """Close up before the Keep Gate: the maw, and the work in the walls round it."""
    ox, oz = 175, -300
    w = make_world((350, SEA + 274, 316))
    plan = rift_keep.Plan(sys.modules[__name__], w, ox, oz, random.Random(12))
    plan.build()
    weather(w, foot=SEA + 62, waterline=SEA, high_soot=0.03)
    for x in (-24, -9, 9, 24):
        plan.light(x, 366, 74, (190, 96, 66), 34)
    for x, h in ((-48, 90), (48, 90), (-26, 108), (26, 108), (0, 124)):
        plan.light(x, 372, h, (150, 70, 50), 40)
    cam = plan.at(21, 337, 74)
    embers(w, random.Random(3), (cam[0] - 40, cam[1] - 16, cam[2] + 14), (cam[0] + 10, cam[1] + 30, cam[2] + 56), 220, 0.14)
    return render(w, cam, plan.at(-3, 386, 93), small, fov=90, fog=520, silhouette=420, eye_dir=(-0.1, 0.95, 1),
                  eye_size=0.2, sea=SEA - 0.12, ambient=(228, 172, 164))


def throne(small):
    rng = random.Random(15)
    w = make_world((100, 70, 110))
    cx, cz, floor = 50, 62, 24
    r_out = 27
    for x in range(100):
        for z in range(110):
            r = math.hypot(x - cx, z - cz)
            if r > r_out + 0.5:
                continue
            masonry(w, (x, floor - 6, z), (x, floor - 1, z), rng, 0.01)
            ring = int(r)
            name = "chiseled" if ring in (9, 26) else "arcade" if ring == 18 else "mosaic" if ring < 9 else \
                "eyestone" if ring in (10, 17, 19) else "cracked" if rng.random() < 0.06 else "tiles"
            w.set(x, floor, z, name)
            angle = math.degrees(math.atan2(z - cz, x - cx)) % 45
            if 9 < ring < 18 and min(angle, 45 - angle) * r < 52:
                w.set(x, floor, z, "channel")
            if ring == 9 and (x + z) % 3 == 0:
                w.set(x, floor, z, "rune")
            if r > r_out - 0.6:
                w.set(x, floor + 1, z, "wall")
    for k in range(8):
        a = math.radians(k * 45 + 22.5)
        x, z = int(round(cx + math.cos(a) * 21)), int(round(cz + math.sin(a) * 21))
        broken = k in (7, 3)
        top = floor + (6 if broken else 15)
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                w.set(x + dx, floor + 1, z + dz, "chiseled")
                if abs(dx) + abs(dz) < 2:
                    pillar(w, x + dx, z + dz, floor + 2, top - (rng.randrange(3) if broken else 0), False)
        if broken:
            for _ in range(14):
                w.set(x + rng.randrange(-4, 5), floor + 1, z + rng.randrange(-4, 5), "rubble")
        else:
            w.fill((x - 1, top + 1, z - 1), (x + 1, top + 1, z + 1), "chiseled")
            w.set(x, top + 2, z, "brazier")
            w.light((x + 0.5, top + 3.5, z + 0.5), EMBER, 17)
            w.set(x, floor + 8, z - 2, "sconce_s")
            w.light((x + 0.5, floor + 8.5, z - 2.6), WARM, 9)
    # the dais and the throne
    for k, half in enumerate((9, 7, 5)):
        w.fill((cx - half, floor + 1 + k, cz + 12 + k * 2), (cx + half, floor + 1 + k, cz + 24), "riftbrick")
        for x in range(cx - half, cx + half + 1):
            w.set(x, floor + 1 + k, cz + 12 + k * 2, "stair_n")
    ty = floor + 4
    w.fill((cx - 3, ty, cz + 19), (cx + 3, ty + 1, cz + 21), "eyestone")
    w.fill((cx - 3, ty, cz + 22), (cx + 3, ty + 12, cz + 23), "eyestone")
    for dy in (4, 12):
        w.fill((cx - 3, ty + dy, cz + 22), (cx + 3, ty + dy, cz + 22), "arcade")
    for dx, h in ((-4, 9), (4, 9), (-2, 15), (2, 15), (0, 18)):
        pillar(w, cx + dx, cz + 23, ty, ty + h, False)
        w.set(cx + dx, ty + h + 1, cz + 23, "twig" if dx else "rune")
    for dx in (-3, 3):
        w.fill((cx + dx, ty + 2, cz + 19), (cx + dx, ty + 3, cz + 21), "iron")
    w.set(cx, ty + 10, cz + 21, "sconce_s")
    w.light((cx + 0.5, ty + 5, cz + 17), RED_LIGHT, 16)
    for dx in (-8, 8):
        pillar(w, cx + dx, cz + 16, floor + 2, floor + 4, False)
        w.set(cx + dx, floor + 5, cz + 16, "brazier")
        w.light((cx + dx + 0.5, floor + 6.5, cz + 16.5), EMBER, 14)
    for a, b in (((cx - 20, floor + 16, cz + 8), (cx - 40, 69, cz + 20)),
                 ((cx + 20, floor + 16, cz + 8), (cx + 40, 69, cz + 20))):
        chain_line(w, a, b, 3)
    for dx in range(-14, 15, 7):
        w.light((cx + dx + 0.5, floor + 1.2, cz - 12), RED_LIGHT, 9)
        w.light((cx + dx + 0.5, floor + 1.2, cz + 8), RED_LIGHT, 9)
    reliquary(w, cx + 11, floor + 1, cz + 12)
    for k in range(8):
        a = math.radians(k * 45 + 22.5)
        x, z = int(round(cx + math.cos(a) * 21)), int(round(cz + math.sin(a) * 21))
        if k not in (7, 3):
            banner(w, x, floor + 14, z - 2, 8, "s")
    for dx, k in ((-3, 0), (3, 0), (-5, 1), (5, 1), (-7, 2), (7, 2)):
        z = cz + 12 + k * 2
        y = top_of(w, cx + dx, z + 1, floor + 8)
        w.set(cx + dx, y + 1, z + 1, "candles")
        w.light((cx + dx + 0.5, y + 2.2, z + 1.5), EMBER, 5)
    for dx in (-2, -1, 1, 2):
        banner(w, cx + dx, ty + 10, cz + 21, 5 if abs(dx) == 2 else 6, "s")
    heap = lambda x, z: floor if 13 < math.hypot(x - cx, z - cz) < 26 and w.grid[x, floor, z] != w.ids["channel"] else None
    scatter(w, rng, (cx - 25, cx + 26), (cz - 20, cz + 26), ("skull", "skulls", "rubble"), 90, heap,
            lambda x, z: abs(x - cx) < 10 and z > cz - 4)
    scatter(w, rng, (cx - 25, cx + 26), (cz - 10, cz + 24), ("crystal",), 22, heap, lambda x, z: abs(x - cx) < 12)
    weather(w, foot=floor + 1, bands=7)
    embers(w, rng, (cx - 20, floor + 1, cz - 18), (cx + 20, floor + 18, cz + 14), 420)
    return render(w, (cx - 2, floor + 9, cz - 21), (cx + 0.5, floor + 12, cz + 8), small, fov=84, fog=190,
                  eye_dir=(0.02, 0.60, 1), eye_size=0.34, sea=-90.0, ambient=(142, 98, 100))


def arrival(small):
    """The first sight: from the arrival ring on its cliff, down the Bone Road to the gate, the Keep and the Eye."""
    rng = random.Random(31)
    w = make_world((160, 140, 250))
    cx, low, high = 80, SEA + 4, SEA + 14
    n, n2 = noise2(32), noise2(33)
    for x in range(160):
        for z in range(0, 119):
            edge = min(x - 38, 122 - x, 140 - z) + (n(x / 8, z / 8) - 0.5) * 15 - max(0, 30 - abs(z - 100)) * 0.1
            if edge <= 0:
                continue
            rise = max(0, abs(x - cx) - 20) * 0.3 * n2(x / 6, z / 6) * 2
            top = int(low - 3 + min(edge / 2.5, 3) + n(x / 12, z / 12) * 2.4 + rise)
            if z < 30:  # the arrival cliff
                reach = 15 + 5 * n(z / 5, x / 9) - max(0, z - 22) * 1.1
                if abs(x - cx) < reach:
                    top = high - (1 if abs(x - cx) > reach - 3 else 0)
            w.fill((x, 0, z), (x, top, z), "ashstone")
            if n2(x / 5, z / 5) > 0.4:
                w.set(x, top, z, "ash")
            if n(x / 3.1 + 9, z / 3.1) > 0.82 and abs(x - cx) > 6:
                w.set(x, top, z, "fissure")
                if rng.random() < 0.14:
                    w.light((x + 0.5, top + 1.4, z + 0.5), EMBER, 6)
    # the arrival ring, and the stair down off the cliff
    for x in range(cx - 7, cx + 8):
        for z in range(7, 22):
            r = math.hypot(x - cx, z - 14)
            if r <= 6.4:
                w.fill((x, high + 1, z), (x, high + 12, z), None)
                w.set(x, high, z, "mosaic" if r < 2.4 else "rune" if 5.2 < r and (x + z) % 3 == 0 else
                      "chiseled" if 4.2 < r <= 5.2 else "tiles")
    for z in range(21, 52):
        y = high - max(0, min(high - low, (z - 23) // 2))
        for x in range(cx - 4, cx + 5):
            w.fill((x, 0, z), (x, y, z), "riftbrick")
            w.set(x, y, z, "stair_n" if (z - 23) % 2 == 0 and low < y < high else "tiles")
            w.fill((x, y + 1, z), (x, y + 12, z), None)
        for x in (cx - 5, cx + 5):
            w.fill((x, 0, z), (x, y, z), "riftbrick")
            w.set(x, y + 1, z, "wall_z")
            if z % 9 == 3:
                lantern(w, x, y + 2, z, radius=13)
    for z in range(52, 112):  # the Bone Road
        for x in range(cx - 4, cx + 5):
            w.fill((x, 0, z), (x, low, z), "ashstone")
            w.set(x, low, z, "tiles" if abs(x - cx) < 4 or rng.random() < 0.5 else "cobble")
            w.fill((x, low + 1, z), (x, low + 9, z), None)
    for side in (-1, 1):
        x = cx + side * 6
        w.set(x, high + 1, 19, "brazier")
        w.light((x + 0.5, high + 3, 18), EMBER, 16)
    gibbet_post(w, cx - 14, high, 21, 1, rng)
    gibbet_post(w, cx + 15, high, 24, -1, rng)
    reliquary(w, cx + 5, high + 1, 12)
    ribcage(w, cx, low + 1, 54, 84, rng, 13, 18)
    beast_skull(w, cx + 25, low + 1, 62, rng, 1.0, math.radians(82))
    for side in (-1, 1):
        sentinel(w, cx + side * 35, low - 1, 92, 46, rng)
    # the Ash Gate: a wall across the island with a great arch in it
    for x in range(40, 121):
        h = 8 + int(4 * n(x / 4, 5))
        if abs(x - cx) < 34:
            masonry(w, (x, low - 3, 112), (x, low + h, 113), rng)
    arch_gate(w, cx, low + 1, 111, 4, 14, rng, 4)
    for dx in (-11, 11):
        tower(w, cx + dx, 113, 3, low - 3, low + 18, rng, 11)
    # rocks torn loose, still chained down
    for fx, fy, fz, r, ax_, ay, az in ((22, SEA + 44, 92, 9, 40, SEA, 112), (140, SEA + 52, 112, 10, 124, SEA, 96),
                                       (6, SEA + 70, 150, 6, 20, SEA, 140), (152, SEA + 30, 66, 6, 128, SEA, 74),
                                       (40, SEA + 60, 112, 4, 46, SEA + 12, 117)):
        floating_rock(w, fx, fy, fz, r, rng)
        chain_line(w, (fx, fy - r, fz), (ax_, ay, az), 3)
    for x, z in ((52, 44), (108, 50), (60, 68), (100, 70), (62, 36), (97, 33), (44, 58), (116, 62)):
        y = top_of(w, x, z, high + 2)
        if y is not None:
            dead_tree(w, x, y + 1, z, rng, rng.randrange(6, 11))
    road = lambda x, z: abs(x - cx) < 6 or math.hypot(x - cx, z - 14) < 8
    ground = lambda x, z: top_of(w, x, z, high + 2)
    scatter(w, rng, (48, 112), (4, 108), ("thorn", "thorn", "thorn", "rubble"), 300, ground, road)
    scatter(w, rng, (50, 110), (8, 106), ("crystal", "cap"), 70, ground, road)
    scatter(w, rng, (66, 96), (6, 100), ("skull", "skulls"), 55, ground, road)
    for x, z in ((cx - 4, 9), (cx - 5, 18), (cx + 3, 54), (cx - 3, 66), (cx + 2, 80), (cx - 3, 96)):
        y = top_of(w, x, z, high + 2)
        if y is not None and free(w, x, y + 1, z):
            w.set(x, y + 1, z, "skulls" if z % 2 else "candles")
            w.light((x + 0.5, y + 2.2, z - 0.3), EMBER, 5)
    for side in (-1, 1):
        banner(w, cx + side * 7 - (1 if side < 0 else 0), low + 15, 110, 9, "s", 2)
    weather(w, foot=low + 1, waterline=SEA)
    embers(w, rng, (55, low, 9), (105, high + 24, 60), 380, 0.09)
    embers(w, rng, (40, low, 60), (120, SEA + 50, 130), 260, 0.22)
    w, cam, look, eye = staged(w, 80, 0, 0, 112, (cx - 2.0, high + 9.5, 1.0), (cx + 0.3, high + 22, 70))
    return render(w, cam, look, small, fov=88, fog=260,
                  eye_dir=eye, eye_size=0.27, sea=SEA - 0.12, ambient=(170, 112, 108))


# ---------------------------------------------------------------- the block sheet and the reliquary

def font(size, bold=False):
    return ImageFont.truetype("arialbd.ttf" if bold else "arial.ttf", size)


SHEET = [
    ("Mark och natur", [("Rift Ashstone", "ashstone"), ("Rift Ash", "ash"), ("Ember Fissure", "fissure"),
                        ("Charred Deadwood", "log"), ("Dött träd", "tree")]),
    ("Riftbrick", [("Riftbrick", "riftbrick"), ("Cracked Riftbrick", "cracked"), ("Bleeding Riftbrick", "bleeding"),
                   ("Chiseled Riftbrick", "chiseled"), ("Rune Riftbrick", "rune"), ("Riftbrick Tiles", "tiles")]),
    ("Former", [("Riftbrick Stairs", "stair_s"), ("Riftbrick Slab", "slab"), ("Riftbrick Wall", "walls"),
                ("Riftbrick Pillar", "pillars"), ("Rift Grate", "grate_x"), ("Rift Chain", "chains")]),
    ("Fler material", [("Riftstone Ashlar", "ashlar"), ("Sooted Riftbrick", "soot"), ("Damp Riftbrick", "damp"),
                       ("Ashen Riftbrick", "ashen"), ("Banded Riftbrick", "band"), ("Riftbrick Arcade", "arcade")]),
    ("Tak, golv och glas", [("Rift Shingles", "shingles"), ("Rift Cobbles", "cobble"), ("Rift Strata", "strata"),
                            ("Eye Mosaic", "mosaic"), ("Eyestone", "eyestone"), ("Blood Glass", "glass")]),
    ("Borgens material", [("Rift Trimstone", "trim"), ("Bloodslate Shingles", "redslate"),
                          ("Bloodstone Brick", "redbrick"), ("Old Gilt", "gilt"),
                          ("Watcher Stone", "sentinel_stone"), ("Bone Fang", "fang_down")]),
    ("Dekor", [("Eye Banner", "banners"), ("Gore Vine", "vine_s"), ("Hanging Gibbet", "cage"),
               ("Skull Pile", "skulls"), ("Rift Bone", "bone"), ("Blood Crystal", "crystal")]),
    ("Växter och ljus", [("Ember Cap", "cap"), ("Ash Thorn", "thorn"), ("Rift Candles", "candles")]),
    ("Ljus och uppdrag", [("Blood Lantern", "lantern"), ("Hanging Blood Lantern", "hanging_lantern"),
                          ("Eye Sconce", "sconce_s"), ("Watch Beacon", "brazier"),
                          ("Rift Reliquary", "reliquary"), ("Reliquary, öppen", "reliquary_open")]),
]


def icon(what, size=230):
    w = make_world((7, 7, 7))
    c = 3
    if what == "walls":
        for dx in (-1, 0, 1):
            w.set(c + dx, c, c, "wall_x" if dx == 0 else "wall")
        w.fill((c - 1, c, c), (c + 1, c, c), "wall_x")
        span_ = 1.9
    elif what == "pillars":
        pillar(w, c, c, c - 1, c)
        span_ = 2.2
    elif what == "chains":
        w.fill((c, c - 1, c), (c, c + 1, c), "chain")
        span_ = 2.2
    elif what == "banners":
        for i, part in enumerate(("banner_end", "banner_eye", "banner_top")):
            w.set(c, c - 1 + i, c, f"{part}_s")
        span_ = 2.2
    elif what == "glass":
        w.set(c, c - 1, c, "window")
        w.set(c, c, c, "window_top")
        span_ = 1.9
    elif what == "tree":
        dead_tree(w, c, 0, c, random.Random(10), 6)
        span_ = 3.8
    else:
        w.set(c, c, c, what)
        span_ = 1.15
    if what in ("lantern", "hanging_lantern", "sconce_s", "brazier", "candles", "cage"):
        span_ = 1.0
        w.light((c + 0.5, c + 0.8, c - 0.4), WARM, 4)
    if what == "reliquary_open":
        w.light((c + 0.5, c + 1.2, c + 0.4), RED_LIGHT, 4)
        span_ = 1.35
    centre = np.array((c + 0.5, c + 0.5, c + 0.5))
    if what == "pillars":
        centre = np.array((c + 0.5, c + 0.5, c + 0.5))
    if what == "tree":
        centre = np.array((c + 0.5, 3.0, c + 0.5))
    look = np.array((-0.62, -0.52, 0.72))
    look /= np.linalg.norm(look)
    return render(w, centre - look * 12, centre, (size, size), ortho=span_, background=(44, 30, 34),
                  ambient=(232, 222, 222))


def block_sheet(small):
    cell, label = 230, 34
    cols = max(len(r[1]) for r in SHEET)
    img = Image.new("RGB", (cols * (cell + 14) + 26, len(SHEET) * (cell + label + 46) + 70), (24, 16, 20))
    d = ImageDraw.Draw(img)
    d.text((20, 16), "The Rift: förslag till block (utkast)", font=font(30, True), fill=(240, 220, 214))
    y = 66
    for title, row in SHEET:
        d.text((20, y + 6), title, font=font(22, True), fill=(226, 120, 96))
        y += 40
        for i, (name, what) in enumerate(row):
            x = 20 + i * (cell + 14)
            img.paste(icon(what, cell), (x, y))
            d.text((x + cell / 2, y + cell + 6), name, font=font(18), fill=(225, 212, 208), anchor="ma")
        y += cell + label + 6
    return img


def reliquary_picture(small):
    rng = random.Random(21)
    panels = []
    for open_ in (False, True):
        w = make_world((15, 10, 12))
        w.fill((0, 0, 0), (14, 0, 11), "tiles")
        masonry(w, (0, 1, 8), (14, 7, 9), rng, 0.03)
        for x in (3, 11):
            pillar(w, x, 7, 1, 5)
        w.set(5, 3, 7, "sconce_s")
        w.set(9, 3, 7, "sconce_s")
        for x in (5, 9):
            w.light((x + 0.5, 3.6, 6.4), WARM, 5)
        lantern(w, 4, 1, 4, radius=7)
        w.set(10, 1, 5, "rubble")
        w.set(7, 1, 5, "slab")
        w.set(7, 1, 5, "reliquary_open" if open_ else "reliquary")
        w.light((7.5, 2.4, 5.3), RED_LIGHT, 6 if open_ else 2.4)
        if open_:
            w.light((7.5, 3.2, 5.6), (255, 150, 70), 5)
        panels.append(render(w, (8.9, 3.45, 2.4), (7.45, 1.5, 5.6), (800, 700), fov=62, fog=60,
                             ambient=(135, 100, 102)))
    img = Image.new("RGB", (1610, 760), (24, 16, 20))
    d = ImageDraw.Draw(img)
    for i, (panel, text) in enumerate(zip(panels, ("Stängt: ögat sover", "Högerklick: ögat öppnas, locket glider undan"))):
        img.paste(panel, (i * 810, 0))
        d.text((i * 810 + 400, 716), text, font=font(26), fill=(238, 222, 214), anchor="ma")
    return img


def texture_sheet(small):
    BLOCKS.mkdir(parents=True, exist_ok=True)
    for name, (rgba, glow) in textures().items():
        if name == "ichor":
            continue
        Image.fromarray(rgba, "RGBA").save(BLOCKS / f"{name}.png")
        if glow is not None:
            Image.fromarray(glow, "RGBA").save(BLOCKS / f"{name}_glow.png")
    return None


def main():
    wanted = [a for a in sys.argv[1:] if not a.startswith("--")]
    small = (800, 450) if "--small" in sys.argv else (1600, 900)
    jobs = {"arrival": arrival, "textures": texture_sheet, "blocks": block_sheet, "reliquary": reliquary_picture, "shore": shore,
            "bridges": bridges, "ward": ward, "keep": keep, "gate": gate, "throne": throne}
    names = {"arrival": "rift_arrival", "blocks": "rift_blocks", "reliquary": "rift_reliquary", "shore": "rift_zone1_ashen_shore",
             "bridges": "rift_zone2_chain_bridges", "ward": "rift_zone3_outer_ward",
             "keep": "rift_zone4_black_keep", "gate": "rift_keep_gate", "throne": "rift_zone5_throne"}
    OUT.mkdir(parents=True, exist_ok=True)
    for job in wanted or jobs:
        picture = jobs[job](small)
        if picture is not None:
            picture.save(OUT / f"{names[job]}.png")
        print(job, "done", flush=True)


if __name__ == "__main__":
    main()
