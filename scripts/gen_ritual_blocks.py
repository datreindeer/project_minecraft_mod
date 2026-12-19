"""Ritual Circles (TODO #51, docs/ritual-circles-plan.md) phase 1: the circle's block set (ritual/RitualBlocks.java), the
Eye over the altar and the barrier wall (client/ritual/RitualAltarRenderer.java). The Rift base look: the stone, bands and
fire are the Rift's textures (scripts/gen_rift_blocks.py) recoloured; the glyphs, the obelisk's slit eye, the blood
and the great Eye are drawn here; also the Ritual Cache (phase 5). Writes textures, models, blockstates, item models, lang and the pickaxe tag.
Phase 8 adds the biome groups' variant stones (ritual/worldgen/RitualTints.java, tints()). Run: python scripts/gen_ritual_blocks.py
"""
import colorsys
import json
import math
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
A = ROOT / "src/main/resources/assets/mechanical"
D = ROOT / "src/main/resources/data"
RIFT = A / "textures/block/rift"
OUT = A / "textures/block/ritual"
ENT = A / "textures/entity"
S = "mechanical:"
T = "mechanical:block/ritual/"
EMBER, EMBER2, HOT = (255, 90, 42), (255, 179, 71), (255, 226, 160)

NAMES = {
    "ritual_stone": "Ritual Stone", "ritual_bloodstone": "Ritual Bloodstone", "ritual_fissure": "Ritual Fissure",
    "ritual_rune_stone": "Ritual Rune Stone", "ritual_ash": "Ritual Ash", "ritual_obelisk": "Ritual Obelisk",
    "ritual_brazier": "Ritual Brazier", "ritual_altar": "Ritual Altar", "ritual_cache": "Ritual Cache",
}
# phase 8: two variant stones per biome group, mixed into the black floor (RitualTints)
TINTS = {
    "ritual_rimed_stone": "Rimed Ritual Stone", "ritual_ice_cracked_stone": "Ice-Cracked Ritual Stone",
    "ritual_sanded_stone": "Sand-Drifted Ritual Stone", "ritual_glass_fissure": "Glassy Ritual Fissure",
    "ritual_mossy_stone": "Mossy Ritual Stone", "ritual_fungal_stone": "Fungal Ritual Stone",
    "ritual_mud_stained_stone": "Mud-Stained Ritual Stone", "ritual_puddled_stone": "Puddled Ritual Stone",
    "ritual_slate": "Ritual Slate", "ritual_mossy_slate": "Mossy Ritual Slate",
    "ritual_chalked_stone": "Chalk-Dusted Ritual Stone", "ritual_bone_strewn_stone": "Bone-Strewn Ritual Stone",
}
NAMES.update(TINTS)


def save(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def rift(name):
    return Image.open(RIFT / f"{name}.png").convert("RGBA")


def recolour(img, hue=None, sat=None, gain=1.0, lift=0):
    """Each pixel's lightness kept (times gain), its hue and saturation set; alpha kept."""
    out = img.copy()
    px = out.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            h, l, s = colorsys.rgb_to_hls(r / 255, g / 255, b / 255)
            h = h if hue is None else hue
            s = s if sat is None else sat
            l = min(1.0, l * gain + lift / 255)
            r, g, b = colorsys.hls_to_rgb(h, l, s)
            px[x, y] = (int(r * 255), int(g * 255), int(b * 255), a)
    return out


def blank(w=16, h=16):
    return Image.new("RGBA", (w, h), (0, 0, 0, 0))


def line(img, x0, y0, x1, y1, col):
    n = int(max(abs(x1 - x0), abs(y1 - y0))) + 1
    for i in range(n + 1):
        t = i / max(1, n)
        x, y = round(x0 + (x1 - x0) * t), round(y0 + (y1 - y0) * t)
        if 0 <= x < img.width and 0 <= y < img.height:
            img.putpixel((x, y), col)


# ---------------------------------------------------------------- textures

def paint():
    # black stone: the Rift's ashstone, darker and greyer; bloodstone: the same grain in old blood
    for i, src in enumerate(("ashstone", "ashstone_1", "ashstone_2")):
        stone = recolour(rift(src), hue=0.98, sat=0.10, gain=0.82)
        save(stone, OUT / f"stone_{i}.png")
        save(recolour(rift(src), hue=0.985, sat=0.62, gain=1.05, lift=10), OUT / f"bloodstone_{i}.png")
        save(recolour(rift(src), hue=0.03, sat=0.08, gain=1.15, lift=6), OUT / f"ash_{i}.png")
    save(recolour(rift("fissure"), hue=0.98, sat=0.10, gain=0.82), OUT / "fissure.png")
    save(rift("fissure_glow"), OUT / "fissure_glow.png")

    # the rune ring: four glyph forms in ember, cut into black stone (the mockup's four forms)
    rnd = random.Random(7)
    for k in range(4):
        base = recolour(rift(("ashstone", "ashstone_1", "ashstone_2")[k % 3]), hue=0.98, sat=0.10, gain=0.82)
        glow = blank()
        segs = [[(8, 2, 8, 13), (8, 7, 12, 7)], [(8, 2, 8, 13), (4, 5, 12, 10)],
                [(4, 3, 12, 12), (4, 12, 12, 3), (8, 2, 8, 13)], [(8, 2, 12, 7), (12, 7, 8, 13), (8, 13, 4, 7), (4, 7, 8, 2)]][k]
        for x0, y0, x1, y1 in segs:
            line(glow, x0, y0, x1, y1, EMBER2 + (255,))
        # a dim halo round the cut, and the cut itself darker in the stone
        halo = blank()
        for y in range(16):
            for x in range(16):
                if glow.getpixel((x, y))[3]:
                    base.putpixel((x, y), (20, 8, 6, 255))
                    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                        if 0 <= x + dx < 16 and 0 <= y + dy < 16 and not glow.getpixel((x + dx, y + dy))[3]:
                            halo.putpixel((x + dx, y + dy), EMBER + (110,))
        halo.alpha_composite(glow)
        for _ in range(3):  # a few loose sparks of glow in the grain
            x, y = rnd.randrange(16), rnd.randrange(16)
            if not halo.getpixel((x, y))[3]:
                halo.putpixel((x, y), EMBER + (70,))
        save(base, OUT / f"rune_{k}.png")
        save(halo, OUT / f"rune_{k}_glow.png")

    # the obelisk: the Rift pillar, darker; an ember band, and the slit eye
    side = recolour(rift("pillar"), hue=0.99, sat=0.12, gain=0.9)
    save(side, OUT / "obelisk.png")
    save(recolour(rift("chiseled"), hue=0.99, sat=0.12, gain=0.85), OUT / "obelisk_base.png")
    band = blank()
    for x in range(16):
        band.putpixel((x, 7), EMBER + (255,))
        band.putpixel((x, 8), HOT + (255,) if x % 5 else EMBER + (255,))
        band.putpixel((x, 6 if x % 3 == 0 else 9), EMBER + (120,))
    save(band, OUT / "obelisk_band_glow.png")
    eye = blank()
    for x in range(3, 13):  # an almond 10 wide, 5 tall, round row 8
        t = (x - 2.5) / 10
        hh = round(2.4 * math.sin(math.pi * t))
        for y in range(8 - hh, 8 + hh + 1):
            eye.putpixel((x, y), EMBER2 + (255,) if abs(y - 8) < hh else EMBER + (255,))
    for y in range(5, 12):
        if eye.getpixel((8, y))[3]:
            eye.putpixel((8, y), (12, 2, 2, 255))
            eye.putpixel((7, y), (60, 10, 4, 255))
    save(eye, OUT / "obelisk_eye_glow.png")
    # top of a cut stone face, for the spike's steps
    save(recolour(rift("trim"), hue=0.99, sat=0.12, gain=0.8), OUT / "obelisk_top.png")

    # brazier: Rift iron bowl on a stone foot, the Rift's flame in it
    save(recolour(rift("iron"), hue=0.03, sat=0.12, gain=0.85), OUT / "brazier_iron.png")
    coals = blank()
    rc = random.Random(3)
    for y in range(16):
        for x in range(16):
            v = rc.random()
            coals.putpixel((x, y), (255, 120, 40, 255) if v < 0.25 else (150, 40, 15, 255) if v < 0.6 else (40, 14, 10, 255))
    save(coals, OUT / "coals.png")
    for name in ("flame", "flame_glow"):
        save(rift(name), OUT / f"{name}.png")

    # altar: chiseled sides, an ember slot in its pillar, a bowl of blood on top
    save(recolour(rift("chiseled"), hue=0.99, sat=0.15, gain=0.8), OUT / "altar_side.png")
    save(recolour(rift("trim"), hue=0.99, sat=0.15, gain=0.85), OUT / "altar_top.png")
    slot = blank()
    for y in range(3, 13):
        for x in range(6, 10):
            slot.putpixel((x, y), HOT + (255,) if 7 <= x <= 8 and 4 <= y <= 11 else EMBER + (230,))
    save(slot, OUT / "altar_slot_glow.png")
    blood = blank()
    rb = random.Random(5)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            c = (208, 32, 48) if d < 3.5 else (160, 20, 34) if d < 5.8 else (122, 12, 24)
            j = rb.randint(-12, 12)
            blood.putpixel((x, y), (max(0, c[0] + j), c[1], c[2], 255))
    save(blood, OUT / "blood.png")

    eyes()
    barrier()
    cache()


def cache():
    """The Ritual Cache (phase 5): a chest of the Rift's dead wood, near black, bound in dark iron; an ember lock with the
    slit eye on its front, an ember glyph on its lid."""
    wood = recolour(rift("deadwood"), hue=0.99, sat=0.25, gain=1.0, lift=6)
    iron = recolour(rift("iron"), hue=0.0, sat=0.06, gain=0.85)
    hi, lo = (110, 96, 92, 255), (16, 12, 12, 255)

    def bound(img):
        for y in range(16):
            for x in (0, 1, 14, 15):  # corner straps
                img.putpixel((x, y), iron.getpixel((x, y)))
            img.putpixel((2, y), lo)
            img.putpixel((13, y), lo)
        for x in range(16):  # the iron band at the lid's seam (model y 10 = texture row 6), a dark gap under it
            img.putpixel((x, 4), hi if x % 4 == 1 else iron.getpixel((x, 4)))
            img.putpixel((x, 5), iron.getpixel((x, 5)))
            img.putpixel((x, 6), lo)
        for x, y in ((0, 2), (15, 2), (0, 9), (15, 9), (0, 14), (15, 14)):  # rivets
            img.putpixel((x, y), hi)
        return img
    save(bound(wood.copy()), OUT / "cache_side.png")
    top = wood.copy()
    for i in range(16):
        for k in (0, 1, 14, 15):
            top.putpixel((i, k), iron.getpixel((i, k)))
            top.putpixel((k, i), iron.getpixel((k, i)))
    for k in ((0, 0), (15, 0), (0, 15), (15, 15)):
        top.putpixel(k, hi)
    save(top, OUT / "cache_top.png")
    # the lock plate hangs from the seam band: dark iron with a rim, the ember eye in it (glow layer)
    front = bound(wood.copy())
    for y in range(4, 12):
        for x in range(4, 12):
            edge = x in (4, 11) or y in (4, 11)
            front.putpixel((x, y), hi if edge and (x + y) % 3 == 0 else (52, 44, 44, 255) if edge else iron.getpixel((x, y)))
    save(front, OUT / "cache_front.png")
    glow = blank()
    for x in range(5, 11):  # an almond eye, 6 wide
        hh = 1 if x in (5, 10) else 2
        for y in range(8 - hh, 8 + hh):
            glow.putpixel((x, y), EMBER2 + (255,) if abs(y - 7.5) < hh - 0.5 else EMBER + (255,))
    for y in range(6, 10):
        glow.putpixel((7, y), (12, 2, 2, 255))  # the slit
        glow.putpixel((8, y), (60, 10, 4, 255))
    glow.putpixel((7, 10), EMBER + (150,))  # embers under the eye
    glow.putpixel((8, 10), EMBER + (150,))
    save(glow, OUT / "cache_lock_glow.png")
    rune = blank()
    for x0, y0, x1, y1 in ((8, 4, 8, 11), (5, 6, 11, 9), (5, 9, 11, 6)):
        line(rune, x0, y0, x1, y1, EMBER2 + (220,))
    save(rune, OUT / "cache_rune_glow.png")


def eyes():
    """The great Eye over the altar, 32x16: shut (a seam of light), open (burning, slit pupil), cracked (dark, broken)."""
    W, H, cx, cy = 32, 16, 15.5, 7.5

    def almond(half_h):
        out = []
        for x in range(2, 30):
            t = (x - 1.5) / 28
            out.append((x, half_h * math.sin(math.pi * t) ** 0.8))
        return out

    # open
    img = blank(W, H)
    for x, hh in almond(5.8):
        for y in range(H):
            dy = abs(y - cy)
            if dy <= hh:
                r = math.hypot((x - cx) / 14, (y - cy) / 6.5)
                col = (255, 242, 176) if r < 0.3 else (255, 154, 42) if r < 0.65 else (176, 34, 8)
                if dy > hh - 1:
                    col = (255, 210, 122)
                img.putpixel((x, y), col + (255,))
            elif dy <= hh + 2 and (x + y) % 3 == 0:  # flame-like rim spikes
                img.putpixel((x, y), (255, 138, 42, 200))
    for y in range(2, 14):
        w = 1 if abs(y - cy) > 3.5 else 2
        for x in range(16 - w, 16 + w - 1 + 1):
            if img.getpixel((x, y))[3]:
                img.putpixel((x, y), (5, 2, 2, 255))
    save(img, ENT / "ritual_eye_open.png")

    # shut: a lid line with a faint glow along it and a few lashes of flame
    img = blank(W, H)
    for x, hh in almond(1.2):
        img.putpixel((x, 8), (255, 154, 42, 255) if 5 < x < 27 else (176, 34, 8, 255))
        img.putpixel((x, 7), (60, 20, 14, 255))
        if 4 < x < 28:
            img.putpixel((x, 9), (255, 90, 42, 120))
        if x % 4 == 0 and 4 < x < 28:
            img.putpixel((x, 6), (255, 138, 42, 150))
    save(img, ENT / "ritual_eye_shut.png")

    # cracked: shut and dark, a crack through it
    img = blank(W, H)
    for x, hh in almond(1.4):
        img.putpixel((x, 8), (42, 26, 24, 255))
        img.putpixel((x, 7), (15, 11, 11, 255))
        img.putpixel((x, 9), (15, 11, 11, 255))
    for (x0, y0, x1, y1) in ((12, 2, 15, 8), (15, 8, 11, 14), (15, 8, 19, 11)):
        line(img, x0, y0, x1, y1, (58, 36, 30, 255))
    save(img, ENT / "ritual_eye_cracked.png")


def barrier():
    """The barrier wall's grain, 16x64, white (the renderer tints it ember): faint upright streaks."""
    img = blank(16, 64)
    rnd = random.Random(9)
    for x in range(16):
        streak = rnd.random() < 0.35
        for y in range(64):
            v = 150 + rnd.randint(-20, 20) + (70 if streak else 0)
            img.putpixel((x, y), (min(255, v), min(255, v), min(255, v), 255))
    save(img, ENT / "ritual_barrier.png")


# ---------------------------------------------------------------- phase 8: the biome groups' touch

def speckle(img, rnd, col, share, alpha=(150, 255), mask=None):
    """Sets about share of the pixels (where mask(x, y) says yes) to col at a random alpha, blended over."""
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            if (mask is None or mask(x, y)) and rnd.random() < share:
                a = rnd.randint(*alpha) / 255
                r, g, b, al = px[x, y]
                px[x, y] = (round(r + (col[0] - r) * a), round(g + (col[1] - g) * a), round(b + (col[2] - b) * a), al)
    return img


def blob(rnd, n, rmin, rmax):
    """A mask of n soft round patches."""
    spots = [(rnd.uniform(0, 16), rnd.uniform(0, 16), rnd.uniform(rmin, rmax)) for _ in range(n)]

    def inside(x, y):
        for cx, cy, r in spots:
            for ox in (-16, 0, 16):
                for oy in (-16, 0, 16):
                    if math.hypot(x - cx - ox, y - cy - oy) < r:
                        return True
        return False
    return inside


def crack(img, rnd, col, edge, steps=14):
    """A wandering crack from one side to the other, edged darker."""
    x, y = rnd.uniform(0, 4), rnd.uniform(3, 13)
    for _ in range(steps):
        nx, ny = x + rnd.uniform(0.8, 1.6), y + rnd.uniform(-1.2, 1.2)
        line(img, x, y, nx, ny, col)
        if 0 <= round(nx) < 16 and 0 <= round(ny) + 1 < 16:
            img.putpixel((round(nx), round(ny) + 1), edge)
        x, y = nx, max(1, min(14, ny))


def tints():
    states = {}

    def stone(i):
        return Image.open(OUT / f"stone_{i}.png").convert("RGBA")

    def three(block, make):
        vs = []
        for i in range(3):
            rnd = random.Random(sum(map(ord, block)) * 7 + i)
            save(make(stone(i), rnd, i), OUT / f"{block[7:]}_{i}.png")
            cube(f"{block}_{i}", f"{block[7:]}_{i}")
            vs += [{"model": f"{S}block/{block}_{i}", **({"y": y} if y else {})} for y in (0, 90, 180, 270)]
        states[block] = {"variants": {"": vs}}

    RIME, ICE = (214, 232, 242), (150, 205, 235)
    SAND, MOSS, ROOT, FUNGUS = (214, 190, 140), (86, 118, 52), (92, 64, 40), (196, 132, 74)
    MUD, CHALK, BONE = (74, 56, 40), (226, 224, 214), (232, 226, 204)
    three("ritual_rimed_stone", lambda im, r, i: speckle(speckle(im, r, RIME, 0.55, (90, 220), blob(r, 4, 2, 4)), r, (250, 252, 255), 0.06))
    three("ritual_ice_cracked_stone", lambda im, r, i: (crack(im, r, ICE + (255,), (40, 70, 90, 255)), speckle(im, r, RIME, 0.12, (60, 160)))[1])
    three("ritual_sanded_stone", lambda im, r, i: speckle(im, r, SAND, 0.55, (100, 210), blob(r, 3, 2.5, 4.5)))
    three("ritual_mossy_stone", lambda im, r, i: (crack(im, r, ROOT + (255,), (40, 26, 18, 255), 10), speckle(im, r, MOSS, 0.6, (120, 230), blob(r, 4, 1.5, 3.5)))[1])
    three("ritual_fungal_stone", lambda im, r, i: speckle(speckle(im, r, MOSS, 0.35, (80, 180), blob(r, 3, 1.5, 3)), r, FUNGUS, 0.95, (210, 255), blob(r, 5, 1.0, 1.8)))
    three("ritual_mud_stained_stone", lambda im, r, i: speckle(im, r, MUD, 0.75, (110, 210), blob(r, 4, 2, 4.5)))
    three("ritual_slate", lambda im, r, i: recolour(rift(("ashstone", "ashstone_1", "ashstone_2")[i]), hue=0.6, sat=0.10, gain=0.95))
    three("ritual_mossy_slate", lambda im, r, i: speckle(recolour(rift(("ashstone", "ashstone_1", "ashstone_2")[i]), hue=0.6, sat=0.10, gain=0.95),
                                                          r, MOSS, 0.6, (120, 230), blob(r, 3, 2, 4)))
    three("ritual_chalked_stone", lambda im, r, i: speckle(speckle(im, r, CHALK, 0.5, (80, 200), blob(r, 4, 2, 4.5)), r, CHALK, 0.05))

    def bones(im, r, i):
        for _ in range(3):
            x, y, dx, dy = r.uniform(2, 14), r.uniform(2, 14), r.choice((-1, 1)) * r.uniform(1.5, 3), r.uniform(-2, 2)
            line(im, x, y, x + dx, y + dy, BONE + (255,))
            line(im, x, y + 1, x + dx, y + dy + 1, (120, 110, 96, 255))
        return speckle(im, r, CHALK, 0.04)
    three("ritual_bone_strewn_stone", bones)

    # puddled: mud-stained sides, a dark pool on top with a glint
    rnd = random.Random(41)
    side = speckle(stone(0), rnd, MUD, 0.75, (110, 210), blob(rnd, 4, 2, 4.5))
    save(side, OUT / "puddled_side.png")
    top = side.copy()
    for y in range(16):
        for x in range(16):
            d = math.hypot((x - 8) / 6.5, (y - 8.5) / 5.2) + rnd.uniform(-0.08, 0.08)
            if d < 1:
                top.putpixel((x, y), (34, 46, 52, 255) if d < 0.75 else (52, 44, 36, 255))
    for x, y in ((6, 6), (7, 6), (10, 9)):
        top.putpixel((x, y), (120, 150, 165, 255))
    save(top, OUT / "puddled_top.png")
    write(A / "models/block/ritual_puddled_stone.json", {"parent": "minecraft:block/cube_bottom_top",
          "textures": {"top": T + "puddled_top", "bottom": T + "puddled_side", "side": T + "puddled_side"}})
    states["ritual_puddled_stone"] = {"variants": {"": [{"model": S + "block/ritual_puddled_stone", **({"y": y} if y else {})} for y in (0, 90, 180, 270)]}}

    # the glassy fissure: sand-drifted stone, the crack fused to amber glass
    save(speckle(recolour(rift("fissure"), hue=0.98, sat=0.10, gain=0.82), random.Random(43), SAND, 0.5, (100, 200)), OUT / "glass_fissure.png")
    save(recolour(rift("fissure_glow"), hue=0.11, sat=0.75, gain=1.1), OUT / "glass_fissure_glow.png")
    model("ritual_glass_fissure", {"s": "glass_fissure", "g": "glass_fissure_glow"},
          [el([0, 0, 0], [16, 16, 16], "s", cull=True), el([0, 0, 0], [16, 16, 16], "g", glow=True, cull=True, light=10)], "glass_fissure")
    states["ritual_glass_fissure"] = {"variants": {"": [{"model": S + "block/ritual_glass_fissure", **({"y": y} if y else {})} for y in (0, 90, 180, 270)]}}

    for block, state in states.items():
        write(A / f"blockstates/{block}.json", state)
        m = block if block in ("ritual_puddled_stone", "ritual_glass_fissure") else block + "_0"
        write(A / f"items/{block}.json", {"model": {"type": "minecraft:model", "model": f"{S}block/{m}"}})


# ---------------------------------------------------------------- models

FACES = ("down", "up", "north", "south", "east", "west")


def uv(face, lo, hi):
    (x0, y0, z0), (x1, y1, z1) = lo, hi
    return [round(v, 2) for v in {"north": (16 - x1, 16 - y1, 16 - x0, 16 - y0), "south": (x0, 16 - y1, x1, 16 - y0),
                                  "east": (16 - z1, 16 - y1, 16 - z0, 16 - y0), "west": (z0, 16 - y1, z1, 16 - y0),
                                  "up": (x0, z0, x1, z1), "down": (x0, 16 - z1, x1, 16 - z0)}[face]]


def el(lo, hi, side, top=None, faces=FACES, glow=False, cull=False, light=15):
    top = top or side
    if glow:  # a hair proud of the box, lit by itself
        lo, hi = [v - 0.02 for v in lo], [v + 0.02 for v in hi]
    out = {"from": lo, "to": hi, "faces": {}}
    for f in faces:
        tex = top if f in ("up", "down") else side
        if tex is None:
            continue
        out["faces"][f] = {"texture": "#" + tex, "uv": [max(0, min(16, v)) for v in uv(f, lo, hi)], **({"cullface": f} if cull else {})}
    if glow:
        out["light_emission"] = light
        out["shade"] = False
    return out


def model(name, textures, elements, particle):
    write(A / f"models/block/{name}.json", {"parent": "minecraft:block/block",
                                           "textures": {**{k: T + v for k, v in textures.items()}, "particle": T + particle},
                                           "elements": elements})


def cube(name, tex):
    write(A / f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": T + tex}})


def models():
    states = {}
    # plain floors: three looks each, turned
    for block, tex in (("ritual_stone", "stone"), ("ritual_bloodstone", "bloodstone"), ("ritual_ash", "ash")):
        vs = []
        for i in range(3):
            cube(f"{block}_{i}", f"{tex}_{i}")
            vs += [{"model": f"{S}block/{block}_{i}", **({"y": y} if y else {})} for y in (0, 90, 180, 270)]
        states[block] = {"variants": {"": vs}}
    # the fissure: black stone with the glowing crack over it, turned four ways
    model("ritual_fissure", {"s": "fissure", "g": "fissure_glow"},
          [el([0, 0, 0], [16, 16, 16], "s", cull=True), el([0, 0, 0], [16, 16, 16], "g", glow=True, cull=True)], "fissure")
    states["ritual_fissure"] = {"variants": {"": [{"model": S + "block/ritual_fissure", **({"y": y} if y else {})} for y in (0, 90, 180, 270)]}}
    # rune stones: a glyph on the top face only
    vs = []
    for k in range(4):
        model(f"ritual_rune_stone_{k}", {"s": f"rune_{k}", "side": "stone_0", "g": f"rune_{k}_glow"},
              [el([0, 0, 0], [16, 16, 16], "side", "s", cull=True), el([0, 0, 0], [16, 16, 16], None, "g", faces=("up",), glow=True, cull=True)],
              f"rune_{k}")
        vs += [{"model": f"{S}block/ritual_rune_stone_{k}", **({"y": y} if y else {})} for y in (0, 90, 180, 270)]
    states["ritual_rune_stone"] = {"variants": {"": vs}}

    # the obelisk, four blocks tall: plinth, banded shaft, the eye, the spike
    tx = {"o": "obelisk", "b": "obelisk_base", "t": "obelisk_top", "band": "obelisk_band_glow", "eye": "obelisk_eye_glow"}
    side4 = ("north", "south", "east", "west")
    model("ritual_obelisk_base", tx, [el([1, 0, 1], [15, 7, 15], "b", "t"), el([3, 7, 3], [13, 16, 13], "o", "t"),
                                      el([3, 7, 3], [13, 16, 13], "band", faces=side4, glow=True)], "o")
    model("ritual_obelisk_shaft", tx, [el([3, 0, 3], [13, 16, 13], "o", "t"), el([3, 0, 3], [13, 16, 13], "band", faces=side4, glow=True)], "o")
    model("ritual_obelisk_eye", tx, [el([4, 0, 4], [12, 16, 12], "o", "t"), el([4, 0, 4], [12, 16, 12], "eye", faces=side4, glow=True)], "o")
    model("ritual_obelisk_spike", tx, [el([5, 0, 5], [11, 6, 11], "o", "t"), el([6, 6, 6], [10, 11, 10], "o", "t"),
                                       el([7, 11, 7], [9, 16, 9], "o", "t"),
                                       # two jagged side thorns
                                       el([3, 3, 7], [5, 5, 9], "o", "t"), el([11, 1, 7], [13, 3, 9], "o", "t")], "o")
    states["ritual_obelisk"] = {"variants": {f"part={p}": {"model": f"{S}block/ritual_obelisk_{p}"} for p in ("base", "shaft", "eye", "spike")}}

    # brazier: stone foot, iron bowl, coals and the Rift's flame
    model("ritual_brazier", {"o": "obelisk", "t": "obelisk_top", "i": "brazier_iron", "c": "coals", "f": "flame", "fg": "flame_glow"},
          [el([5, 0, 5], [11, 8, 11], "o", "t"), el([2, 8, 2], [14, 12, 14], "i"),
           el([3, 11.5, 3], [13, 11.5, 13], None, "c", faces=("up",), glow=True, light=12),
           {"from": [2, 11, 8], "to": [14, 23, 8], "shade": False, "light_emission": 15,
            "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45},
            "faces": {"north": {"texture": "#fg", "uv": [0, 0, 16, 16]}, "south": {"texture": "#fg", "uv": [0, 0, 16, 16]}}},
           {"from": [8, 11, 2], "to": [8, 23, 14], "shade": False, "light_emission": 15,
            "rotation": {"origin": [8, 8, 8], "axis": "y", "angle": 45},
            "faces": {"east": {"texture": "#fg", "uv": [0, 0, 16, 16]}, "west": {"texture": "#fg", "uv": [0, 0, 16, 16]}}}], "i")
    states["ritual_brazier"] = {"variants": {f"facing={f}": {"model": S + "block/ritual_brazier"} for f in ("north", "south", "east", "west")}}

    # altar: a step, a pillar with an ember slot, a bowl of blood (the Eye is drawn over it by its renderer)
    model("ritual_altar", {"s": "altar_side", "t": "altar_top", "g": "altar_slot_glow", "b": "blood"},
          [el([0, 0, 0], [16, 4, 16], "s", "t"), el([4, 4, 4], [12, 12, 12], "s", "t"),
           el([4, 4, 4], [12, 12, 12], "g", faces=side4, glow=True),
           el([1, 12, 1], [15, 14, 15], "s", "t"),
           el([1, 14, 1], [15, 16, 3], "s", "t"), el([1, 14, 13], [15, 16, 15], "s", "t"),
           el([1, 14, 3], [3, 16, 13], "s", "t"), el([13, 14, 3], [15, 16, 13], "s", "t"),
           el([3, 14.5, 3], [13, 14.5, 13], None, "b", faces=("up",), glow=True, light=9)], "s")
    states["ritual_altar"] = {"variants": {"": {"model": S + "block/ritual_altar"}}}

    # the cache: a banded chest, its lock to the south (it stands north of the altar, facing it)
    model("ritual_cache", {"s": "cache_side", "f": "cache_front", "t": "cache_top", "g": "cache_lock_glow", "r": "cache_rune_glow"},
          [{**el([1, 0, 1], [15, 14, 15], "s", "t"), "faces": {**el([1, 0, 1], [15, 14, 15], "s", "t")["faces"],
                                                               "south": {"texture": "#f", "uv": uv("south", [1, 0, 1], [15, 14, 15])}}},
           el([1, 0, 1], [15, 14, 15], "g", faces=("south",), glow=True, light=10),
           el([1, 0, 1], [15, 14, 15], None, "r", faces=("up",), glow=True, light=8)], "s")
    states["ritual_cache"] = {"variants": {"": {"model": S + "block/ritual_cache"}}}

    for block, state in states.items():
        write(A / f"blockstates/{block}.json", state)
    items = {"ritual_stone": "ritual_stone_0", "ritual_bloodstone": "ritual_bloodstone_0", "ritual_ash": "ritual_ash_0",
             "ritual_fissure": "ritual_fissure", "ritual_rune_stone": "ritual_rune_stone_0", "ritual_obelisk": "ritual_obelisk_eye",
             "ritual_brazier": "ritual_brazier", "ritual_altar": "ritual_altar", "ritual_cache": "ritual_cache"}
    for block, m in items.items():
        write(A / f"items/{block}.json", {"model": {"type": "minecraft:model", "model": f"{S}block/{m}"}})


# ---------------------------------------------------------------- lang and tags

LANG = {
    **{f"block.mechanical.{k}": v for k, v in NAMES.items()},
    "gui.mechanical.ritual.circle.cold": "Circle of the Hoarwight",
    "gui.mechanical.ritual.circle.sand": "Circle of the Sun-Scoured King",
    "gui.mechanical.ritual.circle.forest": "Circle of the Rootmother",
    "gui.mechanical.ritual.circle.swamp": "Circle of the Drowned Mother",
    "gui.mechanical.ritual.circle.mountain": "Circle of the Stonehewn",
    "gui.mechanical.ritual.circle.plains": "Circle of the Barrow King",
    "gui.mechanical.ritual.boss.cold": "The Hoarwight",
    "gui.mechanical.ritual.boss.sand": "The Sun-Scoured King",
    "gui.mechanical.ritual.boss.forest": "The Rootmother",
    "gui.mechanical.ritual.boss.swamp": "The Drowned Mother",
    "gui.mechanical.ritual.boss.mountain": "The Stonehewn",
    "gui.mechanical.ritual.boss.plains": "The Barrow King",
    "gui.mechanical.ritual.level": "Level %s",
    "gui.mechanical.ritual.waves": "Waves",
    "gui.mechanical.ritual.waves_value": "%s, the last is the boss",
    "gui.mechanical.ritual.finale": "Finale",
    "gui.mechanical.ritual.inside": "Inside the ring",
    "gui.mechanical.ritual.nobody": "Nobody",
    "gui.mechanical.ritual.reward": "Reward for each survivor",
    "gui.mechanical.ritual.start": "Start",
    "gui.mechanical.ritual.leave": "Leave",
    "gui.mechanical.ritual.warning": "Once begun, the ring seals. Nobody leaves until the boss or every one of you is dead.",
    "gui.mechanical.ritual.used": "The Eye is broken for you. This circle has nothing more to give you.",
    "gui.mechanical.ritual.running": "A ritual is under way.",
    "gui.mechanical.ritual.sleeps": "The circle sleeps.",
    "gui.mechanical.ritual.step_in": "Stand inside the inner ring to begin.",
    "gui.mechanical.ritual.hud.wave": "Wave %s / %s",
    "gui.mechanical.ritual.hud.left": "%s enemies left",
    "gui.mechanical.ritual.hud.boss": "The boss",
    "gui.mechanical.ritual.hud.countdown": "The circle wakes... %s",
    "gui.mechanical.ritual.hud.next": "Next wave in %s",
    "message.mechanical.ritual.used": "The Eye is broken for you. This circle has nothing more to give you.",
    "message.mechanical.ritual.running": "A ritual is under way.",
    "message.mechanical.ritual.sleeps": "The circle sleeps.",
    "message.mechanical.ritual.step_in": "Stand inside the inner ring to begin.",
    "message.mechanical.ritual.begins": "The Eye opens. The ring is sealed.",
    "message.mechanical.ritual.dropped": "You left the ring before it sealed.",
    "message.mechanical.ritual.out": "You are out of the ritual.",
    "message.mechanical.ritual.sealed": "The ring is sealed.",
    "message.mechanical.ritual.won": "The boss is dead. The Eye cracks, and the ring falls.",
    "message.mechanical.ritual.failed": "The ritual is lost. The circle falls asleep again.",
    "message.mechanical.ritual.cast_out": "The ring let you go when you left. The ritual went on without you.",
    "message.mechanical.ritual.cache_sealed": "The cache is sealed to you. Its spoils belong to another.",
    "container.mechanical.ritual_cache": "Ritual Cache",
    "gui.mechanical.ritual.elite": "Elite %s",
    "gui.mechanical.ritual.placeholder.cold": "The Stray King",
    "gui.mechanical.ritual.placeholder.sand": "The Dust King",
    "gui.mechanical.ritual.placeholder.forest": "The Brood Mother",
    "gui.mechanical.ritual.placeholder.swamp": "The Bog King",
    "gui.mechanical.ritual.placeholder.mountain": "The Quarry Lord",
    "gui.mechanical.ritual.placeholder.plains": "The Draugr Lord",
}


def data():
    path = A / "lang/en_us.json"
    lang = json.loads(path.read_text(encoding="utf-8"))
    lang.update(LANG)
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    tag = D / "minecraft/tags/block/mineable/pickaxe.json"
    old = json.loads(tag.read_text(encoding="utf-8"))
    new = [S + k for k in NAMES if k not in ("ritual_ash", "ritual_cache") and S + k not in old["values"]]
    if new:
        old["values"] += new
        write(tag, old)
    shovel = D / "minecraft/tags/block/mineable/shovel.json"
    old = json.loads(shovel.read_text(encoding="utf-8"))
    if S + "ritual_ash" not in old["values"]:
        old["values"].append(S + "ritual_ash")
        write(shovel, old)


if __name__ == "__main__":
    paint()
    models()
    tints()
    data()
    print("ritual blocks ok:", len(NAMES))
