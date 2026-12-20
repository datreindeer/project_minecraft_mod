"""Ritual Circles (TODO #51, docs/ritual-circles-plan.md) phase 1: the circle's block set (ritual/RitualBlocks.java), the
Eye over the altar and the barrier wall (client/ritual/RitualAltarRenderer.java). The Rift base look: the stone, bands and
fire are the Rift's textures (scripts/gen_rift_blocks.py) recoloured; the glyphs, the obelisk's slit eye, the blood
and the great Eye are drawn here; also the Ritual Cache (phase 5). Writes textures, models, blockstates, item models, lang and the pickaxe tag.
Phase 8 adds the biome groups' variant stones (ritual/worldgen/RitualTints.java, tints()). The glow pass: the floor as one
carved picture per group (floor_pictures(), RitualProps.Floor), the obelisk and dais as single carved pieces, and every
glowing part in seven looks, its boss's colour (glow_looks(), RitualProps.GLOW). Run: python scripts/gen_ritual_blocks.py
"""
import colorsys
import json
import math
import random
from pathlib import Path

import numpy as np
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
        save(recolour(rift(src), hue=0.985, sat=0.42, gain=0.88, lift=4), OUT / f"bloodstone_{i}.png")  # old dried blood, not paint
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
    """The great Eye over the altar, 64x32 (drawn 2 x 1 blocks): shut (a seam of light), open (a burning iris, slit
    pupil), cracked (dark, broken). Shut and open share one outline, so the open Eye reads as the shut one opened."""
    # shut: the same giant eye, closed, seen from the front, 64x32 (drawn 2 x 1 blocks). ritual_eye_shut is the flesh
    # (drawn solid): an almond, a heavy domed upper lid drooping over a thin lower lid, a crease above the seam, a few
    # thin veins, lashes hanging down and outward off the seam; ritual_eye_shut_glow the light leaking out (drawn
    # translucent): the seam bright in the middle, a faint wash on the lid margins and the lash roots. No runes.
    W2, H2 = 64, 32
    cx, cy = 31.5, 12.5
    rv = random.Random(61)

    def span(x, skew=1.0):
        """0..1 along the eye, 0 at the corners; skew < 1 pushes the peak toward the outer (right) corner."""
        u = (x - 1.5) / 61
        return max(0.0, math.sin(math.pi * u ** skew)) if 0 < u < 1 else 0.0

    def mid(x):  # the inner (left) corner sits lower than the outer, as a real eye's
        return cy + 3.5 - 3.0 * (x - 1.5) / 61

    def top(x):  # the upper lid's outline, highest toward the inner side
        u = min(1.0, max(0.0, (x - 1.5) / 61)) ** 0.9
        return mid(x) - 14.0 * 4 * u * (1 - u)  # an arc, pointed at the corners

    def seam(x):  # the seam sags: the heavy upper lid shuts down over the lower
        return mid(x) + 5.5 * span(x) ** 1.05

    def bottom(x):  # the lower lid, a thin crescent under the seam, deepest toward the outer side
        return seam(x) + 0.4 + 3.6 * span(x, 1.15) ** 0.8

    def crease(x):  # the fold of the upper lid, just under the brow
        return top(x) + 3.2 * span(x) ** 0.5

    FLESH = [(14, 8, 12), (42, 27, 36), (74, 52, 62), (110, 84, 92), (146, 118, 120)]

    def flesh(k):
        k = min(0.999, max(0.0, k)) * (len(FLESH) - 1)
        i, f = int(k), k - int(k)
        return tuple(round(FLESH[i][c] + (FLESH[i + 1][c] - FLESH[i][c]) * f) for c in range(3))

    lid, glow = blank(W2, H2), blank(W2, H2)
    part = {}  # (x, y) -> "u" upper lid / "l" lower lid
    for y in range(H2):
        for x in range(W2):
            px, py = x + 0.5, y + 0.5
            s = span(px)
            if s <= 0.02:
                continue
            if top(px) <= py < seam(px):
                part[x, y] = "u"
                # the lid over the eyeball: one round bulge, lit from above and a little from the inner side
                nx, ny = (px - cx) / 31, (py - (seam(cx) - 3)) / 15
                z = math.sqrt(max(0.0, 1 - nx * nx - ny * ny))
                k = 0.12 + 0.58 * z ** 0.8 + 0.14 * max(0.0, -0.4 * nx - 0.8 * ny) * z
                k -= 0.25 * max(0.0, 1 - (seam(px) - py) / 2.5)  # tucked into the seam
                if s > 0.35 and 0 <= py - crease(px) < 1:
                    k -= 0.16  # the fold under the brow
                k += rv.uniform(-0.025, 0.025)
                lid.putpixel((x, y), flesh(k) + (255,))
            elif seam(px) <= py < bottom(px):
                part[x, y] = "l"
                d = (py - seam(px)) / max(0.5, bottom(px) - seam(px))
                k = 0.38 * math.sin(math.pi * min(1.0, 0.25 + d * 0.9)) * (0.4 + 0.6 * s) + rv.uniform(-0.02, 0.02)
                lid.putpixel((x, y), flesh(k) + (255,))
    for (x, y), p in part.items():  # the outline: dark where it meets the air
        if any((x + dx, y + dy) not in part for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            lid.putpixel((x, y), FLESH[0] + (255,))
    for x in range(4, 60):  # the seam itself, a dark cut, and the upper lid's thick margin right over it
        sy = math.floor(seam(x + 0.5))
        lid.putpixel((x, sy), (6, 2, 3, 255))
        if (x, sy - 1) in part and span(x + 0.5) > 0.15:
            lid.putpixel((x, sy - 1), flesh(0.12) + (255,))
    for _ in range(6):  # veins: thin, dull, branching in from the rim
        x = rv.uniform(10, 54)
        up = rv.random() < 0.7
        y = top(x) + 1.2 if up else bottom(x) - 1.0
        for _ in range(rv.randint(3, 7)):
            nx, ny = x + rv.uniform(-2.2, 2.2), y + (1.3 if up else -0.8)
            if ny >= seam(nx) - 2.5 if up else ny <= seam(nx) + 1.2:
                break
            line(lid, x, y, nx, ny, (104, 52, 62, 255))
            if rv.random() < 0.15:
                line(lid, nx, ny, nx + rv.uniform(-2.5, 2.5), ny + (1.0 if up else -0.6), (96, 50, 58, 255))
            x, y = nx, ny
    for x in range(10, 55, 4):  # lashes: long, off the seam, hanging down and curling out toward the corners
        s = span(x + 0.5)
        lean = max(-0.9, min(0.9, (x + 0.5 - cx) / 22))
        n = 4 + round(3 * s)
        px_, py_ = x + 0.5, seam(x + 0.5) + 0.6
        for k in range(n):
            px_ += lean * (0.5 + 0.3 * k)
            py_ += 1.0 - 0.08 * k * abs(lean)
            lx, ly = math.floor(px_), math.floor(py_)
            if 0 <= lx < W2 and ly < H2:
                lid.putpixel((lx, ly), (8, 3, 5, 255))
    for x, y, c in ((3, 0, (120, 56, 64)), (4, 0, (150, 72, 80)), (5, 0, (132, 60, 70)), (4, 1, (96, 40, 50)), (5, -1, (110, 50, 58))):
        lid.putpixel((x, math.floor(mid(x + 0.5)) + y), c + (255,))  # the inner corner, wet and raw
    # the light from the seam: hot in the middle, cooling to the corners; a wash on both margins; lash roots lit
    def heat(t, a):
        return tuple(int(v) for v in heat_rgb(0, np.array(t))) + (int(a),)

    for x in range(3, 61):
        s = span(x + 0.5)
        if s < 0.06:
            continue
        sy = math.floor(seam(x + 0.5))
        hot = s ** 2.5
        glow.putpixel((x, sy), heat(0.55 + 0.45 * hot, 40 + 215 * hot))
        glow.putpixel((x, sy - 1), heat(0.45 + 0.3 * hot, 160 * hot ** 0.7))
        glow.putpixel((x, sy + 1), heat(0.45 + 0.3 * hot, 150 * hot ** 0.7))
        if hot > 0.2:
            glow.putpixel((x, sy - 2), heat(0.4, 70 * hot))
            for k in (2, 3):  # spilling down through the lashes
                glow.putpixel((x, sy + k), heat(0.4, (90 if k == 2 else 45) * hot))
    save(lid, ENT / "ritual_eye_shut.png")
    save(glow, ENT / "ritual_eye_shut_glow.png")
    open_eye(span, mid, top, flesh, heat, cx)

    # spent: the same eye gone grey and dead, the seam dark, a crack across it top to bottom (the renderer droops it)
    img = blank(W2, H2)
    for (x, y), p in part.items():
        r, g, b, a = lid.getpixel((x, y))
        v = (r * 0.4 + g * 0.35 + b * 0.25) * 1.05
        col = (int(v + 6), int(v + 3), int(v + 1))
        if p == "u" and rv.random() < 0.05 and y < crease(x + 0.5) - 1:
            col = (96, 90, 86)  # ash settled on it
        img.putpixel((x, y), col + (255,))
    for y in range(H2):  # its lashes, gone grey and brittle
        for x in range(W2):
            if (x, y) not in part and lid.getpixel((x, y))[3]:
                img.putpixel((x, y), (22, 20, 20, 255))
    crack = [(28, 1), (32, 5), (29, 9), (34, 14), (31, 19), (34, 24), (32, 30)]
    solid = img.copy()
    edge, gap = blank(W2, H2), blank(W2, H2)
    for (x0, y0), (x1, y1) in zip(crack, crack[1:]):
        for o in (-2, 2):
            line(edge, x0 + o, y0, x1 + o, y1, (98, 90, 84, 255))
        for o in (-1, 0, 1):
            line(gap, x0 + o, y0, x1 + o, y1, (1, 1, 1, 255))
    for x0, y0, x1, y1 in ((32, 5, 22, 4), (34, 14, 46, 15), (29, 9, 17, 13), (31, 19, 40, 22)):  # side cracks
        line(edge, x0, y0, x1, y1, (12, 10, 10, 255))
    for y in range(H2):
        for x in range(W2):
            if not solid.getpixel((x, y))[3]:
                continue
            if gap.getpixel((x, y))[3]:
                img.putpixel((x, y), (0, 0, 0, 0))
            elif edge.getpixel((x, y))[3]:
                img.putpixel((x, y), edge.getpixel((x, y)))
    for x, y in ((38, math.floor(seam(38.5))), (39, math.floor(seam(39.5)))):
        img.putpixel((x, y), (110, 30, 16, 255))  # the last dull ember in the seam
    save(img, ENT / "ritual_eye_cracked.png")


def open_eye(span, mid, top, flesh, heat, cx):
    """The Eye open, on the shut one's outline and corners. ritual_eye_open (drawn solid): the upper lid pulled back under
    the brow into a thick fold, the lower lid with its wet rim, the caruncle in the low inner corner, a wet veined ball,
    the iris dark and striated with a black limbal ring, a slit pupil, lashes. ritual_eye_open_glow (drawn translucent,
    full bright, regraded per group): the iris burning, hottest round the pupil, its fibres; a soft light on the lid
    margins and the ball round the iris; the highlight."""
    W2, H2 = 64, 32
    ro = random.Random(67)

    def fold(x):  # the upper lid's margin
        return top(x) + 1.6 + 4.6 * span(x) ** 0.7

    def crease(x):  # where the lid folds back on itself
        return top(x) + 0.42 * (fold(x) - top(x))

    def low(x):  # the lower lid's margin
        return mid(x) + 1.0 + 8.4 * span(x, 1.15) ** 0.85

    def bottom(x):
        return low(x) + 0.6 + 3.2 * span(x, 1.15) ** 0.8

    icx, icy, R = cx + 0.5, 15.4, 8.4  # the iris, looking straight out
    img, glow = blank(W2, H2), blank(W2, H2)
    part = {}  # (x, y) -> "u" upper lid, "l" lower lid, "b" the ball, "c" caruncle
    fibres = [ro.random() for _ in range(56)]
    for y in range(H2):
        for x in range(W2):
            px, py = x + 0.5, y + 0.5
            s = span(px)
            if s <= 0.02 or not top(px) <= py < bottom(px):
                continue
            if py < fold(px):
                part[x, y] = "u"
                if py >= fold(px) - 1.0:
                    k = 0.04  # the lash line
                elif py < crease(px):
                    t = (py - top(px)) / max(0.5, crease(px) - top(px))
                    k = 0.26 + 0.36 * math.sin(math.pi * (0.3 + 0.6 * t)) * (0.5 + 0.5 * s)
                elif py < crease(px) + 1.0 and s > 0.3:
                    k = 0.07  # the crease
                else:  # the fold: lit along its top, rolling down into shadow at the margin
                    t = (py - crease(px)) / max(0.5, fold(px) - crease(px))
                    k = (0.72 - 0.44 * t) * (0.55 + 0.45 * s)
                img.putpixel((x, y), flesh(k + ro.uniform(-0.02, 0.02)) + (255,))
            elif py >= low(px):
                part[x, y] = "l"
                if py < low(px) + 1.0:  # the wet rim
                    c = tuple(round(v * (0.65 + 0.35 * s)) for v in (170, 108, 110))
                    img.putpixel((x, y), c + (255,))
                else:
                    d = (py - low(px)) / max(0.5, bottom(px) - low(px))
                    k = 0.4 * math.sin(math.pi * min(1.0, 0.2 + d * 0.9)) * (0.4 + 0.6 * s) + ro.uniform(-0.02, 0.02)
                    img.putpixel((x, y), flesh(k) + (255,))
            elif px < 9.5:
                part[x, y] = "c"  # the caruncle: raw and wet
                c = (120, 54, 62) if py < fold(px) + 1 or py >= low(px) - 1 else (182, 92, 100)
                img.putpixel((x, y), c + (255,))
            else:
                part[x, y] = "b"
                nx, ny = (px - icx) / 30, (py - icy) / 13
                z = math.sqrt(max(0.0, 1 - nx * nx - ny * ny))
                k = 0.48 + 0.5 * z
                k *= 0.5 + 0.45 * min(1.0, (py - fold(px)) / 3.0)  # the upper lid's shadow
                k *= 0.82 + 0.18 * min(1.0, (low(px) - py) / 1.5)
                pink = max(0.0, min(1.0, 1.25 - s * 1.7))  # flushed toward the corners
                col = [v * (1 - pink) + w * pink for v, w in zip((216, 198, 170), (172, 104, 100))]  # old ivory, not white
                img.putpixel((x, y), tuple(round(v * k + ro.uniform(-3, 3)) for v in col) + (255,))
    ball = lambda x, y: part.get((x, y)) == "b"
    for x in (8, 9):  # the plica: a pink fold between caruncle and ball
        for yy in range(H2):
            if ball(x + 1, yy) and part.get((x, yy)) == "c":
                img.putpixel((x + 1, yy), (196, 136, 134, 255))
    car = [p for p, v in part.items() if v == "c"]
    if car:
        hx, hy = min(car, key=lambda p: (abs(p[0] - 6) + abs(p[1] - (mid(6.5) + 0.6))))
        img.putpixel((hx, hy), (232, 172, 170, 255))  # its wet glint
    # veins: thin and red, in from the corners and up from the lower lid, toward the iris, never on it
    veined = set()
    for _ in range(8):
        side = ro.choice((-1, 1, 0))
        if side:
            x = icx + side * ro.uniform(14, 23)
            y = ro.uniform(fold(x) + 1.5, low(x) - 1.0)
        else:
            x = icx + ro.choice((-1, 1)) * ro.uniform(8, 16)
            y = low(x) - 0.6
        n_ = ro.randint(5, 9)
        for i in range(n_):  # a wandering thread, one pixel wide, fading as it thins toward the iris
            tx, ty = icx - x, icy - y
            n = math.hypot(tx, ty) or 1
            nx_, ny_ = x + tx / n * 1.5 + ro.uniform(-0.6, 0.6), y + ty / n * 0.6 + ro.uniform(-0.9, 0.9)
            if math.hypot(nx_ - icx, ny_ - icy) < R + 1.5:
                break
            f = 0.6 - 0.35 * i / n_
            for q in range(1, 4):  # every pixel on the way, so the thread never breaks into specks
                lx, ly = math.floor(x + (nx_ - x) * q / 3), math.floor(y + (ny_ - y) * q / 3)
                if ball(lx, ly) and (lx, ly) not in veined:
                    veined.add((lx, ly))
                    r, g, b, _ = img.getpixel((lx, ly))
                    img.putpixel((lx, ly), (round(r * (1 - f) + 150 * f), round(g * (1 - f) + 30 * f), round(b * (1 - f) + 36 * f), 255))
            x, y = nx_, ny_
    # the iris and the pupil, on the ball
    for (x, y), p in part.items():
        if p != "b":
            continue
        px, py = x + 0.5, y + 0.5
        d = math.hypot(px - icx, py - icy) / R
        if d >= 1:
            if d < 1.3:  # the iris's light on the wet ball round it
                glow.putpixel((x, y), heat(0.5, 46 * (1.3 - d) / 0.3))
            continue
        dy = abs(py - icy) / (R * 0.8)
        pw = 1.9 * max(0.0, 1 - dy * dy) ** 0.6  # a lens: four wide in the middle, two at the tips
        if abs(px - icx) < pw:
            img.putpixel((x, y), (4, 2, 3, 255))
            continue
        ang = math.atan2(py - icy, px - icx)
        stri = 0.5 + 0.5 * math.sin(ang * 19 + 2.2 * math.sin(ang * 5 + 1))
        fib = fibres[int((ang + math.pi) / (2 * math.pi) * 56) % 56]
        streak = 0.6 * stri + 0.4 * fib
        if d > 0.86:
            img.putpixel((x, y), (18, 10, 12, 255))  # the limbal ring
            glow.putpixel((x, y), heat(0.3, 70 * (1 - d) / 0.14))
            continue
        v = 30 + 26 * streak
        img.putpixel((x, y), (round(v), round(v * 0.82), round(v * 0.78), 255))
        h = 0.96 - 0.5 * d
        if 0.3 < d < 0.42 + 0.05 * math.sin(ang * 9):
            h += 0.05  # the collarette
        h *= 0.8 + 0.2 * streak
        a = 255 * (0.97 - 0.18 * (1 - streak)) * min(1.0, (0.86 - d) / 0.12 + 0.35)
        a *= 0.6 + 0.4 * min(1.0, (py - fold(px)) / 2.5)  # the upper lid shades its top
        glow.putpixel((x, y), heat(min(1.0, h), a))
    for (x, y), a in (((28, 11), 255), ((29, 11), 230), ((28, 12), 220), ((29, 12), 150), ((35, 19), 170)):
        img.putpixel((x, y), (250, 246, 236, 255))  # the highlight, on the iris and the pupil's edge alike
        glow.putpixel((x, y), heat(1.0, a))
    glow.putpixel((13, math.floor(fold(13.5)) + 1), heat(1.0, 90))  # a wet glint on the ball
    img.putpixel((13, math.floor(fold(13.5)) + 1), (236, 228, 214, 255))
    # the rim light: the iris's light catching the lid margins, soft
    for x in range(4, 60):
        s = span(x + 0.5)
        if s < 0.12:
            continue
        uy, ly = math.floor(fold(x + 0.5)) - 1, math.floor(low(x + 0.5))
        for yy, a in ((uy, 60), (uy - 1, 22), (ly, 80), (ly + 1, 26)):
            if (x, yy) in part and not glow.getpixel((x, yy))[3]:
                glow.putpixel((x, yy), heat(0.5, a * s ** 1.4))
    for (x, y), p in part.items():  # the outline: dark where it meets the air
        if any((x + dx, y + dy) not in part for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            img.putpixel((x, y), (14, 8, 12, 255))
            glow.putpixel((x, y), (0, 0, 0, 0))
    lash = (8, 3, 5, 255)
    for x in range(9, 57, 2):  # the upper fringe: short, dark, over the top of the ball
        s = span(x + 0.5)
        if s < 0.3:
            continue
        lean = max(-0.8, min(0.8, (x + 0.5 - cx) / 24))
        fy = math.floor(fold(x + 0.5))
        for k in range(1 if s < 0.7 or x % 4 else 2):
            lx = math.floor(x + 0.5 + lean * (k + 0.5))
            img.putpixel((lx, fy + k), lash)
            glow.putpixel((lx, fy + k), (0, 0, 0, 0))
    for x in range(10, 55, 4):  # the lower lashes, hanging down off the lid as the shut Eye's do
        s = span(x + 0.5)
        lean = max(-0.9, min(0.9, (x + 0.5 - cx) / 22))
        px_, py_ = x + 0.5, bottom(x + 0.5) - 0.2
        for k in range(2 + round(2 * s)):
            px_ += lean * (0.5 + 0.3 * k)
            py_ += 1.0 - 0.08 * k * abs(lean)
            lx, ly = math.floor(px_), math.floor(py_)
            if 0 <= lx < W2 and ly < H2 and (lx, ly) not in part:
                img.putpixel((lx, ly), lash)
    save(img, ENT / "ritual_eye_open.png")
    save(glow, ENT / "ritual_eye_open_glow.png")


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
    # its blockstate (with the groups' crusts): polish()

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

    # the altar: polish() (on the dais)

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


# ---------------------------------------------------------------- the look pass: dais, bowl, ragged edge, ruins, group props

def rot(e, axis, angle, origin=(8, 8, 8)):
    e["rotation"] = {"origin": list(origin), "axis": axis, "angle": angle}
    return e


def box(lo, hi, side, top=None, glow=False, light=15, faces=FACES):
    return el(list(lo), list(hi), side, top, faces=faces, glow=glow, light=light)


def plane(lo, hi, tex, axis="z", glow=False):
    """A two-sided flat card (moss strands, reeds, icicles): from lo to hi with zero depth on axis."""
    f = ("north", "south") if axis == "z" else ("east", "west")
    e = el(list(lo), list(hi), tex, faces=f)
    for k in f:
        e["faces"][k]["uv"] = [0, 0, 16, 16]
    if glow:
        e["shade"] = False
    return e


def paint_px(w, h, fn, seed):
    rnd = random.Random(seed)
    img = blank(w, h)
    for y in range(h):
        for x in range(w):
            c = fn(x, y, rnd)
            if c:
                img.putpixel((x, y), tuple(int(max(0, min(255, v))) for v in c[:3]) + ((c[3],) if len(c) > 3 else (255,)))
    return img


def grain(base, var, seed, streak=None):
    """A stone grain of base colour, +-var noise, darker pits; streak(x, y) can add a tint."""
    def f(x, y, r):
        j = r.randint(-var, var)
        c = [v + j for v in base]
        if r.random() < 0.08:
            c = [v * 0.65 for v in c]
        if streak:
            c = streak(x, y, c, r)
        return c
    return paint_px(16, 16, f, seed)


LOOKS = ("rift", "rime", "sandstone", "mossy", "mud", "slate", "chalk")  # RitualRuinBlock.LOOK: 0 Rift, then Ritual.Group order


def polish():
    rnd = random.Random(77)
    # --- the dais: warm black cut stone, the mockup's #382a2c, a carved groove near the top of each riser
    top = recolour(rift("ashlar"), hue=0.99, sat=0.14, gain=0.75)
    save(top, OUT / "dais_top.png")
    side = recolour(rift("chiseled"), hue=0.99, sat=0.14, gain=0.72)
    for x in range(16):
        for r in (6, 12):
            side.putpixel((x, r), (14, 9, 10, 255))
            side.putpixel((x, r + 1), (58, 44, 46, 255))
    save(side, OUT / "dais_side.png")
    groove = blank()  # an ember line in the groove, faint: the dais is part of the circle
    for x in range(16):
        if x % 4 != 3:
            groove.putpixel((x, 6), EMBER + (150,))
            groove.putpixel((x, 12), EMBER + (150,))
    save(groove, OUT / "dais_groove_glow.png")

    # --- the bowl: blood richer, a clotted rim, a hot heart; drips down the outside
    blood = blank()
    rb = random.Random(12)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5) + rb.uniform(-0.5, 0.5)
            c = (236, 54, 60) if d < 2.2 else (196, 26, 40) if d < 4.2 else (140, 14, 28) if d < 6.2 else (82, 6, 16)
            if rb.random() < 0.06 and d > 3:
                c = (240, 90, 80)  # a glint
            blood.putpixel((x, y), c + (255,))
    save(blood, OUT / "blood.png")
    drip = blank()
    for x in (2, 3, 9, 13):
        ln = rb.randint(5, 14)
        for y in range(ln):
            drip.putpixel((x, y), (120, 10, 22, 255) if y < ln - 1 else (170, 22, 34, 255))
    save(drip, OUT / "blood_drip.png")

    # --- drifts: ash and soot from the circle, and the land's own drift per group
    save(paint_px(16, 16, lambda x, y, r: (96, 90, 86) if r.random() < 0.05 else [v + r.randint(-5, 5) for v in (54, 48, 46)], 30), OUT / "drift_ash.png")  # soft powder
    save(recolour(rift("soot"), hue=0.98, sat=0.15, gain=0.9), OUT / "drift_soot.png")
    save(paint_px(16, 16, lambda x, y, r: (92, 96, 70) if r.random() < 0.04 else [v + r.randint(-6, 6) for v in ((34, 27, 20) if r.random() < 0.7 else (24, 20, 16))], 31),
         OUT / "drift_mud.png")  # black bog mud, a wet glint here and there
    # the big relics' own: a beast's skull face, a drowned snag's bark, a barrow's dark mouth
    sk = recolour(rift("bone"), hue=0.11, sat=0.18, gain=1.35, lift=20)
    for (x0, y0) in ((3, 4), (10, 4)):
        for y in range(y0, y0 + 4):
            for x in range(x0, x0 + 3):
                sk.putpixel((x, y), (16, 10, 8, 255))
    for x in range(4, 12):
        sk.putpixel((x, 12), (30, 22, 18, 255))
        if x % 2:
            sk.putpixel((x, 11), (226, 216, 190, 255))
    for y in (8, 9):
        sk.putpixel((7, y), (30, 22, 18, 255))
        sk.putpixel((8, y), (30, 22, 18, 255))
    save(sk, OUT / "skull_big.png")
    save(paint_px(16, 16, lambda x, y, r: [v + r.randint(-5, 5) for v in ((40, 36, 30) if (x + (y // 5)) % 3 else (26, 23, 20))], 32), OUT / "snag.png")
    save(paint_px(16, 16, lambda x, y, r: (52, 44, 34) if (math.hypot(x - 7.5, y - 7.5) // 2) % 2 else (40, 34, 26), 33), OUT / "snag_top.png")
    save(paint_px(16, 16, lambda x, y, r: (6, 4, 4) if r.random() < 0.8 else (18, 10, 8), 34), OUT / "barrow_dark.png")

    # --- ruin stones, one texture pair per look
    def strata(c0, c1, seed):
        return paint_px(16, 16, lambda x, y, r: [v + r.randint(-9, 9) for v in (c0 if (y // 3 + (x > 9)) % 2 else c1)], seed)
    ruin = {
        "rift": (recolour(rift("pillar"), hue=0.99, sat=0.12, gain=0.85), recolour(rift("trim"), hue=0.99, sat=0.12, gain=0.8)),
        "rime": None, "sandstone": None, "mossy": None, "mud": None, "slate": None, "chalk": None}
    dark = recolour(rift("cobble"), hue=0.6, sat=0.08, gain=0.8)
    RIME = (222, 236, 244)
    ruin["rime"] = (speckle(dark.copy(), rnd, RIME, 0.9, (120, 230), lambda x, y: y < 5 + (x * 7 % 5)),
                    speckle(dark.copy(), rnd, RIME, 0.95, (180, 255)))
    sand_side = grain((206, 186, 146), 10, 3, lambda x, y, c, r: [v * (0.86 if y % 5 == 0 else 1) for v in c])
    ruin["sandstone"] = (sand_side, grain((222, 204, 166), 8, 4))
    moss = (78, 104, 46)
    mossy = recolour(rift("cobble"), hue=0.08, sat=0.1, gain=0.85)
    ruin["mossy"] = (speckle(mossy.copy(), rnd, moss, 0.7, (130, 230), blob(rnd, 4, 1.5, 3.5)), speckle(mossy.copy(), rnd, moss, 0.85, (160, 240)))
    mud = grain((46, 38, 30), 8, 5)
    ruin["mud"] = (speckle(mud.copy(), rnd, (58, 78, 40), 0.6, (120, 220), lambda x, y: y > 9), speckle(mud.copy(), rnd, (58, 78, 40), 0.5, (100, 200)))
    ruin["slate"] = (strata((62, 68, 78), (50, 55, 64), 6), grain((70, 76, 86), 8, 7))
    lich = lambda x, y, c, r: [(196, 180, 70), (200, 120, 60)][r.randint(0, 1)] if r.random() < 0.05 else c
    ruin["chalk"] = (grain((218, 214, 200), 9, 8, lich), grain((228, 224, 212), 7, 9, lich))
    for look, (s, t) in ruin.items():
        save(s, OUT / f"ruin_{look}.png")
        save(t, OUT / f"ruin_{look}_top.png")

    # --- relic textures
    save(recolour(rift("bone"), hue=0.11, sat=0.18, gain=1.35, lift=20), OUT / "bone.png")
    skull = recolour(rift("skull"), hue=0.11, sat=0.18, gain=1.3, lift=16)
    save(skull, OUT / "skull.png")
    ice = paint_px(16, 16, lambda x, y, r: (196, 228, 244) if (x + y) % 7 == 0 else (150, 200, 228) if r.random() < 0.5 else (120, 176, 214), 21)
    save(ice, OUT / "ice.png")
    save(paint_px(16, 16, lambda x, y, r: (233, 243, 250) if r.random() < 0.7 else (186, 214, 232), 22), OUT / "rime.png")
    root = paint_px(16, 16, lambda x, y, r: [v + r.randint(-7, 7) for v in ((118, 108, 98) if (x + r.randint(0, 1)) % 4 else (58, 50, 46))], 23)  # blighted: bark gone ashen
    save(root, OUT / "root.png")
    save(paint_px(16, 16, lambda x, y, r: (180, 40, 120) if r.random() < 0.05 else [v + r.randint(-8, 8) for v in (176, 162, 150)], 24), OUT / "fungus_cap.png")
    save(paint_px(16, 16, lambda x, y, r: (255, 110, 60) if x % 3 == 0 and r.random() < 0.6 else (60, 30, 30), 25), OUT / "fungus_gills.png")
    reed = blank()
    rr = random.Random(26)
    for x in (2, 5, 7, 10, 13):
        top_y = rr.randint(0, 5)
        for y in range(top_y, 16):
            reed.putpixel((x, y), (62, 70, 34, 255) if y > top_y + 3 else (86, 92, 40, 255))
        if rr.random() < 0.6:  # a cattail head
            for y in range(top_y, top_y + 3):
                reed.putpixel((x, y), (58, 34, 22, 255))
    save(reed, OUT / "reed.png")
    pool = blank()
    for y in range(16):
        for x in range(16):
            d = math.hypot((x - 7.5) / 7.2, (y - 7.5) / 6.6) + 0.18 * math.sin(x * 1.3 + y * 0.7)
            if d < 0.82:
                pool.putpixel((x, y), (10, 12, 14, 255) if (x, y) not in ((5, 5), (6, 5), (10, 8)) else (88, 104, 112, 255))
            elif d < 1.0:
                pool.putpixel((x, y), (40, 34, 26, 255))
    save(pool, OUT / "pool.png")
    hang = blank()
    for x in range(1, 16, 2):
        ln = rr.randint(6, 16)
        for y in range(ln):
            hang.putpixel((x, y), (78, 104, 46, 255) if y % 3 else (104, 128, 60, 255))
    save(hang, OUT / "hanging_moss.png")
    icicle = blank()
    for x in range(1, 16, 2):
        ln = rr.randint(3, 13)
        for y in range(ln):
            if y < ln * (1 - abs(x % 4 - 1.5) / 6):
                icicle.putpixel((x, y), (210, 236, 250, 255) if y < 3 else (160, 210, 236, 255))
    save(icicle, OUT / "icicle.png")
    lichen = blank()
    for _ in range(26):
        x, y = rr.randrange(16), rr.randrange(16)
        lichen.putpixel((x, y), ((200, 186, 80) if rr.random() < 0.6 else (226, 224, 214)) + (255,))
    for y in range(4, 12):  # a chalk sigil: a barrow mark
        lichen.putpixel((8, y), (236, 234, 226, 255))
    for x in (6, 10):
        lichen.putpixel((x, 6), (236, 234, 226, 255))
        lichen.putpixel((x, 5), (236, 234, 226, 255))
    save(lichen, OUT / "lichen.png")
    garg = ruin["slate"][1].copy()
    for x, y in ((4, 6), (5, 6), (10, 6), (11, 6)):
        garg.putpixel((x, y), (20, 18, 22, 255))
    for x in range(5, 11):
        garg.putpixel((x, 11), (24, 20, 24, 255))
    for x in (6, 9):
        garg.putpixel((x, 12), (180, 184, 190, 255))
    save(garg, OUT / "gargoyle_face.png")
    grave = ruin["chalk"][0].copy()
    for y in range(3, 13):
        grave.putpixel((8, y), (120, 116, 104, 255))
    for x in range(5, 12):
        grave.putpixel((x, 6), (120, 116, 104, 255))
    save(grave, OUT / "grave_front.png")
    sarc = ruin["sandstone"][1].copy()
    for y in range(2, 14):  # a carved figure, arms crossed, worn
        for x in (5, 10):
            sarc.putpixel((x, y), (150, 128, 92, 255))
    for x in range(5, 11):
        sarc.putpixel((x, 2), (150, 128, 92, 255))
        sarc.putpixel((x, 13), (150, 128, 92, 255))
    for x, y in ((7, 4), (8, 4), (6, 7), (9, 8), (7, 8), (8, 7)):
        sarc.putpixel((x, y), (150, 128, 92, 255))
    save(sarc, OUT / "sarcophagus_top.png")

    states = {}
    # --- dais: four pieces (riser edge and rounded corner, low and high), facing out
    def dais(name, h, corner):
        g = "g"
        els = []
        if not corner:
            els = [box((0, 0, 0), (16, h, 16), "s", "t"), box((0, 0, 0), (16, h, 16), g, faces=("south",), glow=True, light=4)]
        else:  # a quarter round, outer corner toward south-east: stepped 2 px arcs
            for k in range(8):
                a = (k + 0.5) / 8 * math.pi / 2
                ext = 16 * math.cos(a)  # how far this strip reaches south from the inner (north) edge
                zz = round(min(16, 4 + ext * 0.85), 1)
                els.append(box((k * 2, 0, 0), (k * 2 + 2, h, zz), "s", "t"))
                els.append(box((k * 2, 0, 0), (k * 2 + 2, h, zz), g, faces=("south",), glow=True, light=4))
            els.append(box((0, 0, 0), (16, h, 4), "s", "t"))
        model(name, {"s": "dais_side", "t": "dais_top", g: "dais_groove_glow"}, els, "dais_side")
        states[name] = {"variants": {f"facing={f}": {"model": S + "block/" + name, **({"y": y} if y else {})}
                                     for f, y in (("south", 0), ("west", 90), ("north", 180), ("east", 270))}}
    dais("ritual_dais_step", 6, False)
    dais("ritual_dais_step_corner", 6, True)
    dais("ritual_dais", 12, False)
    dais("ritual_dais_corner", 12, True)

    # --- the altar: base flush with the dais, a thick pillar with its ember slot, a wide octagonal basin of blood
    tx = {"s": "altar_side", "t": "altar_top", "g": "altar_slot_glow", "b": "blood", "d": "blood_drip", "ds": "dais_side", "dt": "dais_top"}
    side4 = ("north", "south", "east", "west")
    full = lambda e: ({**e, "faces": {k: {**v, "uv": [0, 0, 16, 16]} for k, v in e["faces"].items()}})
    els = [box((0, 0, 0), (16, 12, 16), "ds", "dt"), box((0, 0, 0), (16, 12, 16), "g", faces=()),
           box((3.5, 12, 3.5), (12.5, 26, 12.5), "s", "t"),
           full(box((3.5, 13, 3.5), (12.5, 25, 12.5), "g", faces=side4, glow=True, light=10)),
           box((2.5, 12, 2.5), (13.5, 13.5, 13.5), "s", "t"),  # pillar foot
           rot(box((4, 23.5, 4), (12, 26.5, 12), "s", "t"), "y", 45)]  # the bowl's neck
    els = [e for e in els if e["faces"]]
    # the basin: a regular octagon of four 24 x 10 bars (0, 90 and both turned 45), its rim raised round a sunk pool
    a, hw = 12, 12 * math.tan(math.pi / 8)
    bars = [((8 - a, 26, 8 - hw), (8 + a, 30.5, 8 + hw)), ((8 - hw, 26, 8 - a), (8 + hw, 30.5, 8 + a))]
    for lo, hi in bars:
        els.append(box(lo, hi, "s", "t"))
        els.append(rot(box(lo, hi, "s", "t"), "y", 45))
    rims = [((8 - a, 30.5, 8 - hw), (10 - a, 32, 8 + hw)), ((6 + a, 30.5, 8 - hw), (8 + a, 32, 8 + hw)),
            ((8 - hw, 30.5, 8 - a), (8 + hw, 32, 10 - a)), ((8 - hw, 30.5, 6 + a), (8 + hw, 32, 8 + a))]
    for lo, hi in rims:
        els.append(box(lo, hi, "t", "t"))
        els.append(rot(box(lo, hi, "t", "t"), "y", 45))
    # the blood: a square and a turned square, a star whose points hide under the rim; dark clots show between
    els.append(box((0.5, 30.8, 0.5), (15.5, 30.8, 15.5), None, "b", faces=("up",), glow=True, light=10))
    els.append(rot(box((0.5, 30.84, 0.5), (15.5, 30.84, 15.5), None, "b", faces=("up",), glow=True, light=10), "y", 45))
    # drips over the lip and down the pillar
    els.append(full(box((8 - a - 0.05, 18, 5), (8 - a - 0.05, 30.5, 11), "d", faces=("west",))))
    els.append(full(box((8 + a + 0.05, 16, 4), (8 + a + 0.05, 30.5, 10), "d", faces=("east",))))
    els.append(full(box((5, 13.5, 12.55), (11, 26, 12.55), "d", faces=("south",))))
    model("ritual_altar", tx, els, "s")

    # --- drifts: LAYERS 1-3, thin and patchy to deep and whole; ragged patches of 4 px cells of uneven height, never a
    #     square tile. LOOK ash, soot, sand, scree, mud, chalk, snow
    dtex = {"ash": T + "drift_ash", "soot": T + "drift_soot", "sand": "minecraft:block/sand", "scree": "minecraft:block/gravel",
            "mud": T + "drift_mud", "chalk": "minecraft:block/calcite", "snow": "minecraft:block/snow"}
    vs = {}
    for look, tref in dtex.items():
        for n in (1, 2, 3):
            models = []
            for v in range(3):
                r = random.Random(n * 100 + v * 7 + 3)
                cover = (0.5, 0.78, 1.0)[n - 1]
                els = []
                for cx in range(4):
                    for cz in range(4):
                        edge = cx in (0, 3) or cz in (0, 3)
                        if r.random() > cover * (0.85 if edge else 1.0) and not (cx in (1, 2) and cz in (1, 2)):
                            continue
                        h = max(1, 2 * n - 1 + r.randint(-1, 1) - (1 if edge and n < 3 else 0))
                        els.append(el([cx * 4, 0, cz * 4], [cx * 4 + 4, h, cz * 4 + 4], "x", faces=FACES[1:]))
                name = f"ritual_drift_{look}_{n}_{v}"
                write(A / f"models/block/{name}.json", {"parent": "minecraft:block/block", "textures": {"x": tref, "particle": tref}, "elements": els})
                models += [{"model": S + "block/" + name, **({"y": y} if y else {})} for y in (0, 90, 180, 270)]
            vs[f"layers={n},look={look}"] = models
    states["ritual_drift"] = {"variants": vs}

    # --- ruin stones: SHAPE 0 tall leaning stone, 1 broken stub, 2 fallen and half sunk, 3 thin leaning shard
    def ruin_shape(shape):
        if shape == 0:
            return [rot(box((3.5, -4, 4.5), (12.5, 17, 11.5), "s", "t"), "x", 10, (8, 0, 8)),
                    rot(box((4.5, 17, 5), (11.5, 25, 11), "s", "t"), "x", 10, (8, 0, 8)),
                    rot(box((4.5, 25, 5.5), (8, 30, 10.5), "s", "t"), "x", 10, (8, 0, 8)),
                    rot(box((8, 25, 6), (10.5, 27, 10), "s", "t"), "x", 10, (8, 0, 8)),
                    rot(box((11, 0, 1), (14, 2, 4), "s", "t"), "y", 30)]
        if shape == 1:
            return [rot(box((3, -3, 4), (13, 6, 12), "s", "t"), "z", 8, (8, 0, 8)),
                    rot(box((3, 6, 4), (8, 10, 12), "s", "t"), "z", 8, (8, 0, 8)),
                    rot(box((8, 6, 6), (11, 7.5, 12), "s", "t"), "z", 8, (8, 0, 8)),
                    rot(box((12, 0, 11), (15, 1.5, 14), "s", "t"), "y", -22.5)]
        if shape == 2:
            return [rot(box((0, -3, 4), (14, 3, 11), "s", "t"), "y", 20),
                    rot(box((12, -1, 0), (16, 2.5, 4), "s", "t"), "y", -25),
                    box((2, 0, 12), (5, 1.5, 15), "s", "t")]
        return [rot(box((6, -3, 6), (10.5, 19, 10), "s", "t"), "z", -22.5, (8, 0, 8)),
                rot(box((7, 19, 6.5), (9.5, 22, 9.5), "s", "t"), "z", -22.5, (8, 0, 8)),
                rot(box((1, 0, 9), (6, 2, 13), "s", "t"), "y", 22.5)]
    vs = {}
    for shape in range(4):
        for li, look in enumerate(LOOKS):
            name = f"ritual_ruin_{shape}_{look}"
            model(name, {"s": f"ruin_{look}", "t": f"ruin_{look}_top"}, ruin_shape(shape), f"ruin_{look}")
            for f, y in (("south", 0), ("west", 90), ("north", 180), ("east", 270)):
                vs[f"facing={f},look={li},shape={shape}"] = {"model": S + "block/" + name, **({"y": y} if y else {})}
    states["ritual_ruin"] = {"variants": vs}

    # --- relics, KIND: 0 ice shards, 1 bones, 2 sarcophagus lid, 3 roots, 4 fungus, 5 reeds, 6 black pool, 7 slate shards,
    #     8 gargoyle head, 9 grave slab, 10 giant rib, 11 beast skull, 12 root arch, 13 slate spire, 14 drowned snag, 15 barrow door
    R = {}
    R[0] = ({"s": "ice", "t": "rime"}, [rot(box((5.5, -2, 5.5), (10.5, 26, 10.5), "s", "t"), "z", 12, (8, 0, 8)),
                                        rot(box((7, 25, 7), (9, 30, 9), "s", "t"), "z", 12, (8, 0, 8)),
                                        rot(box((2, -1, 8), (5.5, 10, 11.5), "s", "t"), "x", -20, (4, 0, 10)),
                                        rot(box((10, -1, 2), (13, 11, 5), "s", "t"), "z", -25, (11, 0, 4)),
                                        rot(box((9, -1, 10.5), (11.5, 7, 13), "s", "t"), "x", 22.5, (10, 0, 12)),
                                        rot(box((4, -1, 2), (6, 6, 4), "s", "t"), "z", 30, (5, 0, 3))])
    ribs = [box((1, -0.5, 7), (13, 1.5, 9), "b", "b")]
    for x in (3, 6, 9):
        ribs.append(rot(box((x, -1, 9), (x + 1.2, 6, 10.2), "b", "b"), "x", -28, (x, 0, 9)))
        ribs.append(rot(box((x, -1, 5.8), (x + 1.2, 6, 7), "b", "b"), "x", 28, (x, 0, 7)))
    ribs.append(rot(box((11, -1, 9.5), (15.5, 3.5, 14), "k", "k"), "y", 22.5, (13, 0, 12)))
    ribs.append(rot(box((1, -0.5, 12), (8, 1, 13.2), "b", "b"), "y", -30, (4, 0, 12)))
    R[1] = ({"b": "bone", "k": "skull"}, ribs)
    R[2] = ({"s": "ruin_sandstone", "t": "sarcophagus_top"}, [rot(box((1, -2, 3), (15, 3, 13), "s", "t"), "z", 10, (8, 0, 8)),
                                                              rot(box((12, -1, -1), (16, 2, 3), "s", "s"), "y", 15),
                                                              box((0, 0, 13), (3, 1, 16), "s", "s")])
    R[3] = ({"r": "root"}, [rot(box((-6, -1, 6), (22, 2.5, 9), "r", "r"), "y", 20),
                            rot(rot(box((-4, 0, 9), (14, 2, 11), "r", "r"), "y", -30), "y", -30),
                            rot(box((4, 0, -4), (6.5, 2, 14), "r", "r"), "y", 10),
                            rot(box((6, 0, 7), (8, 6, 9), "r", "r"), "z", 35, (7, 0, 8)),
                            rot(box((9, 0, 2), (11, 4, 4), "r", "r"), "x", -35, (10, 0, 3))])
    R[4] = ({"c": "fungus_cap", "g": "fungus_gills", "r": "root"},
            [rot(box((6.5, 0, 6.5), (9.5, 11, 9.5), "r", "r"), "z", 8, (8, 0, 8)),
             rot(box((2, 11, 2), (14, 13.5, 14), "c", "c"), "z", 8, (8, 0, 8)), rot(box((4, 13.5, 4), (12, 15, 12), "c", "c"), "z", 8, (8, 0, 8)),
             rot(box((2, 10.9, 2), (14, 10.9, 14), None, "g", faces=("down",), glow=True, light=7), "z", 8, (8, 0, 8)),
             box((1.5, 0, 10.5), (3, 5, 12), "r", "r"), box((-1, 5, 8), (5.5, 6.5, 14.5), "c", "c"),
             box((-1, 4.9, 8), (5.5, 4.9, 14.5), None, "g", faces=("down",), glow=True, light=7),
             box((11.5, 0, 2.5), (12.5, 3, 3.5), "r", "r"), box((10, 3, 1), (14, 4, 5), "c", "c")])
    R[5] = ({"r": "reed"}, [rot(plane((0, 0, 8), (16, 16, 8), "r"), "y", 45), rot(plane((8, 0, 0), (8, 16, 16), "r", "x"), "y", 45),
                            rot(plane((2, 0, 5), (12, 20, 5), "r"), "y", 22.5)])
    R[6] = ({"p": "pool"}, [box((-2, 0, -2), (18, 0.3, 18), None, "p", faces=("up",))])
    R[7] = ({"s": "ruin_slate", "t": "ruin_slate_top"}, [rot(box((3, -1, 4), (4.5, 12, 12), "s", "t"), "z", -22.5, (4, 0, 8)),
                                                          rot(box((7, -1, 2), (8.5, 9, 9), "s", "t"), "z", 15, (8, 0, 6)),
                                                          rot(box((10, -1, 8), (16, 11, 9.5), "s", "t"), "x", 20, (12, 0, 9)),
                                                          box((1, 0, 12), (6, 1, 15), "s", "t"), box((11, 0, 1), (14, 2, 4), "s", "t")])
    R[8] = ({"s": "ruin_slate", "t": "ruin_slate_top", "f": "gargoyle_face"},
            [rot({**box((3, -1, 3), (12, 8, 12), "s", "t"), "faces": {**box((3, -1, 3), (12, 8, 12), "s", "t")["faces"],
                                                                       "south": {"texture": "#f", "uv": [0, 0, 16, 16]}}}, "y", 20, (7.5, 0, 7.5)),
             rot(box((5, 1, 12), (10, 5, 15), "s", "t"), "y", 20, (7.5, 0, 7.5)),
             rot(box((3, 8, 5), (5, 13, 7), "s", "t"), "z", 22.5, (4, 8, 6)), rot(box((10, 8, 5), (12, 12, 7), "s", "t"), "z", -22.5, (11, 8, 6)),
             rot(box((9, 0, -2), (17, 1.5, 8), "s", "t"), "x", 12, (13, 0, 3))])
    R[9] = ({"s": "ruin_chalk", "t": "ruin_chalk_top", "f": "grave_front"},
            [rot({**box((3, -3, 7), (13, 12, 9.5), "s", "t"), "faces": {**box((3, -3, 7), (13, 12, 9.5), "s", "t")["faces"],
                                                                         "south": {"texture": "#f", "uv": [0, 0, 16, 16]}}}, "x", -14, (8, 0, 8)),
             rot(box((4, 12, 7), (12, 14, 9.5), "s", "t"), "x", -14, (8, 0, 8)), rot(box((6, 14, 7), (10, 15.5, 9.5), "s", "t"), "x", -14, (8, 0, 8)),
             box((2, 0, 10), (14, 1, 15), "s", "t")])

    def bend(x0, t, z0, y0, segs, tex, top=None):
        """A curved limb (rib, root) as a chain of boxes: segs = [(length, tilt from upright toward +z in degrees)]."""
        out, z, y = [], z0, y0
        for ln, th in segs:
            out.append(rot(box((x0, y, z - t / 2), (x0 + t, y + ln + 0.6, z + t / 2), tex, top or tex), "x", th, (x0 + t / 2, y, z)))
            y, z = y + ln * math.cos(math.radians(th)), z + ln * math.sin(math.radians(th))
        return out
    # the big ones, read from far off: a giant rib, a beast's skull, a root arching over the rim, a slate spire,
    # a dead snag hung with moss, a barrow's door
    R[10] = ({"b": "bone"}, bend(6.5, 3, 4, -3, [(12, 8), (10, 25), (8, 48), (6, 72)], "b")
             + [box((5, -1, 1), (11, 2, 7), "b", "b")])
    R[11] = ({"k": "skull_big", "b": "bone"},
             [rot(box((1, -4, 1), (15, 8, 14), "b", "b"), "x", -12, (8, 0, 8)),
              rot({**box((2, -2, 12), (14, 7, 18), "b", "b"), "faces": {**box((2, -2, 12), (14, 7, 18), "b", "b")["faces"],
                                                                         "south": {"texture": "#k", "uv": [0, 0, 16, 16]}}}, "x", -12, (8, 0, 8)),
              rot(box((0, 6, 5), (3, 9, 8), "b", "b"), "z", 30, (1, 7, 6)), rot(box((-3, 9, 5), (0, 11.5, 7.5), "b", "b"), "z", 60, (0, 9, 6)),
              rot(box((13, 6, 5), (16, 9, 8), "b", "b"), "z", -30, (15, 7, 6))])
    R[12] = ({"r": "root"}, bend(5.5, 5, -6, -3, [(12, 25), (10, 60), (10, 120), (12, 155)], "r")
             + [rot(box((2, -1, -4), (4, 1.5, 6), "r", "r"), "y", 35), rot(box((10, -1, 14), (12, 1.5, 24), "r", "r"), "y", -30)])
    R[13] = ({"s": "ruin_slate", "t": "ruin_slate_top"},
             [rot(box((4, -3, 6), (12, 26, 9), "s", "t"), "z", 12, (8, 0, 8)), rot(box((5, 26, 6), (9, 30, 9), "s", "t"), "z", 12, (8, 0, 8)),
              rot(box((10, -2, 9), (15, 16, 11.5), "s", "t"), "x", -18, (12, 0, 10)), rot(box((1, -2, 2), (5, 11, 4), "s", "t"), "z", 25, (3, 0, 3)),
              box((0, 0, 11), (6, 1.5, 16), "s", "t")])
    R[14] = ({"w": "snag", "t": "snag_top", "m": "hanging_moss"},
             [rot(box((4.5, -2, 4.5), (11.5, 24, 11.5), "w", "t"), "z", 6, (8, 0, 8)), rot(box((5.5, 24, 5.5), (9.5, 32, 10), "w", "t"), "z", 9, (8, 0, 8)),
              rot(box((10, 17, 7), (24, 19.5, 9.5), "w", "t"), "z", 30, (10, 18, 8)), rot(box((-8, 11, 7), (6, 13.5, 9), "w", "t"), "z", -25, (6, 12, 8)),
              plane((13, 2, 8), (23, 21, 8), "m"), plane((-7, 0, 8), (2, 13, 8), "m"), plane((4, 6, 4.4), (12, 24, 4.4), "m"),
              plane((11.6, 4, 5), (11.6, 22, 11), "m", "x"),
              rot(box((2, -1, 9), (8, 2, 11), "w", "t"), "y", 40), rot(box((9, -1, 2), (15, 2, 4), "w", "t"), "y", -30)])
    R[15] = ({"s": "ruin_chalk", "t": "ruin_chalk_top", "d": "barrow_dark"},
             [box((-3, -1, 4), (2, 17, 10), "s", "t"), box((14, -1, 4), (19, 16, 10), "s", "t"),
              rot(box((-5, 16, 2), (21, 21, 11), "s", "t"), "z", -4, (8, 18, 6)),
              box((2, 0, 9.5), (14, 16, 9.5), "d", faces=("south",)), box((2, 0, 4), (14, 16, 10), "d", "d", faces=("up", "down"))])
    vs = {}
    for k, (tex, els) in R.items():
        name = f"ritual_relic_{k}"
        model(name, tex, els, next(iter(tex.values())))
        for f, y in (("south", 0), ("west", 90), ("north", 180), ("east", 270)):
            vs[f"facing={f},kind={k}"] = {"model": S + "block/" + name, **({"y": y} if y else {})}
    states["ritual_relic"] = {"variants": vs}

    # --- the obelisk's group crust: an overlay model per part and look, put on by a multipart blockstate
    O = {
        1: {"tex": {"r": "rime", "i": "ice", "c": "icicle"},
            "base": [box((0.8, 6.9, 0.8), (15.2, 8, 15.2), "r", "r"), plane((1, 1, 0.7), (15, 7, 0.7), "c"), plane((15.3, 1, 1), (15.3, 7, 15), "c", "x"),
                     rot(box((11, -1, 11), (14, 12, 14), "i", "r"), "z", -15, (12, 0, 12)), rot(box((1, -1, 12), (4, 9, 15), "i", "r"), "x", 18, (2, 0, 13))],
            "shaft": [box((2.8, 10, 2.8), (13.2, 16, 4), "r", "r"), rot(box((12, 4, 6), (17, 6.5, 8.5), "i", "r"), "z", 30, (13, 5, 7))],
            "eye": [plane((3.5, 0, 3.7), (12.5, 9, 3.7), "c"), plane((12.3, 0, 4), (12.3, 8, 12), "c", "x")],
            "spike": [rot(box((9, 2, 6.5), (15, 4.5, 9), "i", "r"), "z", 30, (10, 3, 8)), rot(box((1, 5, 7), (7, 7, 9), "i", "r"), "z", -35, (6, 6, 8)),
                      box((6.8, 0, 6.8), (9.2, 9, 9.2), "r", "r")]},
        2: {"tex": {"s": "minecraft:block/sand", "b": "bone", "k": "skull"},
            "base": [rot(box((-3, -2, -4), (19, 4, 5), "s", "s"), "x", 22.5, (8, 0, 1)), rot(box((-4, -2, 4), (4, 5, 18), "s", "s"), "z", -22.5, (1, 0, 8)),
                     box((11, 7, 2), (14.5, 10, 5.5), "k", "k")],
            "shaft": [rot(box((2.4, 0, 9), (3.4, 9, 10), "b", "b"), "x", 8, (3, 0, 9)), box((2.2, 7, 7), (2.8, 8, 12), "b", "b")],
            "eye": [], "spike": [box((5, 0, 5), (11, 1, 11), "s", "s")]},
        3: {"tex": {"r": "root", "c": "fungus_cap", "g": "fungus_gills"},
            "base": [rot(box((-6, -1, 2), (4, 2.5, 5), "r", "r"), "y", -20, (1, 0, 3)), rot(box((12, -1, 10), (22, 2.5, 13), "r", "r"), "y", 25, (14, 0, 11)),
                     box((0.5, 0, 2), (2.5, 9, 4.5), "r", "r"), box((13.5, 0, 11), (15.5, 8, 13), "r", "r"), box((2, 7, 2), (14, 8.5, 4), "r", "r"),
                     box((2.5, 7, 11), (4.5, 16, 13), "r", "r")],
            "shaft": [box((2.5, 0, 11), (4.5, 12, 13), "r", "r"), rot(box((3, 11, 11), (12, 13, 13), "r", "r"), "z", 10, (4, 12, 12)),
                      box((13, 5, 4), (15.5, 6.2, 9), "c", "c"), box((13, 4.9, 4), (15.5, 4.9, 9), None, "g", faces=("down",), glow=True, light=6),
                      box((13, 9, 6), (14.8, 10, 10), "c", "c")],
            "eye": [box((3.6, 0, 3.6), (5.4, 10, 5.4), "r", "r"), rot(box((3, 9, 3.6), (13, 11, 5.4), "r", "r"), "z", -12, (4, 10, 4.5))],
            "spike": [rot(box((5, 0, 9.5), (7, 8, 11.5), "r", "r"), "z", -20, (6, 0, 10)), rot(box((8, 3, 4), (13, 4.5, 5.5), "r", "r"), "z", 30, (9, 3, 5))]},
        4: {"tex": {"m": "hanging_moss", "u": "minecraft:block/mud", "o": "mossy_stone_0"},
            "base": [box((-1, 0, -1), (17, 2, 17), "u", "u"), box((1, 6.9, 1), (15, 7.5, 15), "o", "o"),
                     plane((1, -2, 0.8), (15, 7, 0.8), "m")],
            "shaft": [plane((2.5, 4, 2.7), (13.5, 16, 2.7), "m"), plane((13.3, 2, 3), (13.3, 16, 13), "m", "x")],
            "eye": [plane((3.5, -6, 3.7), (12.5, 16, 3.7), "m"), plane((12.3, -4, 4), (12.3, 16, 12), "m", "x"), plane((3.7, -2, 4), (3.7, 14, 12), "m", "x")],
            "spike": [plane((1, -10, 8), (6, 4, 8), "m"), plane((10, -12, 8), (14, 2, 8), "m")]},
        5: {"tex": {"s": "ruin_slate", "t": "ruin_slate_top", "g": "minecraft:block/gravel"},
            "base": [rot(box((-1, -1, 3), (0.5, 11, 11), "s", "t"), "z", -20, (0, 0, 7)), rot(box((5, -1, 15.5), (13, 10, 17), "s", "t"), "x", 20, (9, 0, 16)),
                     rot(box((-2, -1, -3), (18, 2, 2), "g", "g"), "x", -15, (8, 0, 0)), box((12, 7, 2), (14.5, 9, 5), "s", "t")],
            "shaft": [box((12.8, 6, 6), (14, 9, 11), "s", "t")],
            "eye": [], "spike": [box((3, 0, 7), (5, 1, 10), "s", "t")]},
        6: {"tex": {"l": "lichen", "b": "bone", "k": "skull"},
            "base": [box((0.97, 0, 0.97), (15.03, 7, 15.03), "l", faces=side4), box((11, 7, 10.5), (14.5, 10.5, 14), "k", "k")],
            "shaft": [box((2.97, 0, 2.97), (13.03, 16, 13.03), "l", faces=side4)],
            "eye": [box((3.97, 0, 3.97), (12.03, 16, 12.03), "l", faces=("east", "west"))],
            "spike": [box((7.5, 6, 5), (8.5, 7, 11), "b", "b"), box((7, 0, 7), (9, 1, 9), "b", "b")]},
    }
    parts = ("base", "shaft", "eye", "spike")
    mp = [{"when": {"part": p}, "apply": {"model": f"{S}block/ritual_obelisk_{p}"}} for p in parts]
    for li, o in O.items():
        for p in parts:
            if not o[p]:
                continue
            name = f"ritual_obelisk_{p}_{LOOKS[li]}"
            write(A / f"models/block/{name}.json", {"parent": "minecraft:block/block",
                  "textures": {**{k: (v if ":" in v else T + v) for k, v in o["tex"].items()}, "particle": T + "obelisk"}, "elements": o[p]})
            mp.append({"when": {"part": p, "look": str(li)}, "apply": {"model": f"{S}block/{name}"}})
    states["ritual_obelisk"] = {"multipart": mp}

    for block, state in states.items():
        write(A / f"blockstates/{block}.json", state)
    items = {"ritual_dais_step": "ritual_dais_step", "ritual_dais_step_corner": "ritual_dais_step_corner", "ritual_dais": "ritual_dais",
             "ritual_dais_corner": "ritual_dais_corner", "ritual_drift": "ritual_drift_ash_2_0", "ritual_ruin": "ritual_ruin_0_rift",
             "ritual_relic": "ritual_relic_1"}
    for block, m in items.items():
        write(A / f"items/{block}.json", {"model": {"type": "minecraft:model", "model": f"{S}block/{m}"}})


# ---------------------------------------------------------------- the glow pass: each circle in its boss's colour, one carved floor

# RitualProps.GLOW: 0 the Rift's ember, then Ritual.Group order. Each a heat ramp (stops at heat 0, .3, .55, .8, 1), from
# the boss's own glow layer: Hoarwight's BLUE, the Sun-Scoured King's AMBER, the Rootmother's GREEN, the Drowned
# Mother's GLOW, the Stonehewn's GLOW/HOT/CORE, the Barrow King's GLOW/PALE. RitualAltarRenderer.GLOW keeps in step.
GLOWS = {
    0: [(30, 6, 2), (176, 34, 8), (255, 90, 42), (255, 179, 71), (255, 226, 160)],
    1: [(6, 18, 52), (26, 92, 200), (46, 134, 255), (154, 212, 255), (240, 250, 255)],
    2: [(40, 16, 2), (200, 106, 16), (255, 166, 42), (255, 216, 120), (255, 246, 210)],
    3: [(18, 28, 4), (85, 124, 12), (138, 184, 20), (196, 236, 48), (251, 255, 224)],
    4: [(6, 24, 8), (44, 122, 34), (70, 176, 48), (111, 224, 74), (240, 255, 224)],
    5: [(40, 8, 2), (200, 70, 10), (255, 122, 18), (255, 195, 90), (255, 240, 192)],
    6: [(6, 22, 14), (40, 110, 70), (63, 154, 100), (141, 255, 176), (217, 255, 224)],
}
STOPS = [0, 0.3, 0.55, 0.8, 1.0]
# the circle's glowing textures (ember-drawn); each look gets its own copy, regraded
GLOW_TEX = ["fissure_glow", "rune_0_glow", "rune_1_glow", "rune_2_glow", "rune_3_glow", "flame", "flame_glow", "coals",
            "altar_slot_glow", "dais_groove_glow", "obelisk_tall_glow"]


def heat_rgb(look, t):
    """Heat (any shape array, 0..1) to the look's colour, an array of shape + (3,)."""
    pal = np.array(GLOWS[look], float)
    out = np.stack([np.interp(t, STOPS, pal[:, c]) for c in range(3)], -1)
    return out


def regrade(img, look):
    """An ember-drawn texture in another glow: each pixel's heat (its red and mostly its green) kept, alpha kept."""
    a = np.asarray(img.convert("RGBA")).astype(float)
    t = np.clip((0.3 * a[..., 0] + 0.7 * a[..., 1]) / 255, 0, 1)
    out = a.copy()
    out[..., :3] = heat_rgb(look, t)
    return Image.fromarray(np.clip(out, 0, 255).astype(np.uint8))


def obelisk_tall():
    """The obelisk as one carved piece: a 16 x 64 side picture over its four blocks (spike at the top): a carved channel
    rising from the plinth into the slit eye with a rune line burning in it, bands cut across it off the block seams."""
    rnd = random.Random(88)
    side, glow = blank(16, 64), blank(16, 64)
    for y in range(64):
        for x in range(16):
            v = 34 + rnd.randint(-6, 6) + (5 if (x * 5 + y // 7) % 11 == 0 else 0) - (7 if rnd.random() < 0.07 else 0)
            v += -6 if x in (3, 12) else 3 if x in (4, 11) else 0  # the arrises
            side.putpixel((x, y), (v + 4, v - 2, v - 1, 255))
    for row in (13, 31, 43, 58):  # carved bands: a dark cut, a lit lip under it
        for x in range(16):
            side.putpixel((x, row), (12, 8, 8, 255))
            side.putpixel((x, row + 1), (66, 54, 54, 255))
    for y in range(32, 62):  # the channel
        for x in (7, 8):
            side.putpixel((x, y), (10, 6, 6, 255))
        if y % 9 == 4:  # a rune node: a small diamond in the line
            for dx, dy in ((0, -1), (-1, 0), (1, 0), (0, 1)):
                glow.putpixel((7 + (dx > 0) + dx, y + dy), EMBER + (200,))
        glow.putpixel((7, y), (EMBER2 if y % 3 else HOT) + (255,))
        glow.putpixel((8, y), EMBER + (190,))
    for x in range(16):  # the bands glow faintly in their cut
        for row in (43, 58):
            if x % 5:
                glow.putpixel((x, row), EMBER + (150,))
    for x in range(4, 12):  # the slit eye, rows 19-29 of the eye block's quarter (16-31)
        t = (x - 3.5) / 8
        hh = round(2.6 * math.sin(math.pi * t))
        for y in range(24 - hh, 24 + hh + 1):
            glow.putpixel((x, y), EMBER2 + (255,) if abs(y - 24) < hh else EMBER + (255,))
    for y in range(21, 28):
        glow.putpixel((7, y), (12, 2, 2, 255))
        glow.putpixel((8, y), (60, 10, 4, 255))
    for y in range(9, 13):  # embers licking up the spike from the eye
        glow.putpixel((7 + (y % 2), y), EMBER + (90 + 25 * (y - 9),))
    save(side, OUT / "obelisk_tall.png")
    save(glow, OUT / "obelisk_tall_glow.png")

    def tall(e, part):
        """Side faces of element e read from the tall picture: its block's quarter, by its own height."""
        for f, face in e["faces"].items():
            if f in ("up", "down"):
                continue
            u0, v0, u1, v1 = face["uv"]
            face["uv"] = [u0, round((3 - part) * 4 + v0 / 4, 3), u1, round((3 - part) * 4 + v1 / 4, 3)]
        return e
    tx = {"o": "obelisk_tall", "b": "obelisk_base", "t": "obelisk_top", "g": "obelisk_tall_glow"}
    side4 = ("north", "south", "east", "west")
    model("ritual_obelisk_base", tx, [el([1, 0, 1], [15, 7, 15], "b", "t"), tall(el([3, 7, 3], [13, 16, 13], "o", "t"), 0),
                                      tall(el([3, 7, 3], [13, 16, 13], "g", faces=side4, glow=True), 0)], "o")
    model("ritual_obelisk_shaft", tx, [tall(el([3, 0, 3], [13, 16, 13], "o", "t"), 1), tall(el([3, 0, 3], [13, 16, 13], "g", faces=side4, glow=True), 1)], "o")
    model("ritual_obelisk_eye", tx, [tall(el([4, 0, 4], [12, 16, 12], "o", "t"), 2), tall(el([4, 0, 4], [12, 16, 12], "g", faces=side4, glow=True), 2)], "o")
    model("ritual_obelisk_spike", tx, [tall(el([5, 0, 5], [11, 6, 11], "o", "t"), 3), tall(el([6, 6, 6], [10, 11, 10], "o", "t"), 3),
                                       tall(el([7, 11, 7], [9, 16, 9], "o", "t"), 3), tall(el([5, 0, 5], [11, 6, 11], "g", faces=side4, glow=True), 3),
                                       el([3, 3, 7], [5, 5, 9], "o", "t"), el([11, 1, 7], [13, 3, 9], "o", "t")], "o")


def dais_look():
    """The dais as one cut piece: a seamless top (no tile edge), risers in long courses whose joints fall off the block
    seams, the glowing groove running on round it."""
    rnd = random.Random(19)
    top = paint_px(16, 16, lambda x, y, r: [v + r.randint(-5, 5) - (8 if r.random() < 0.06 else 0) for v in (58, 45, 47)], 191)
    save(top, OUT / "dais_top.png")

    def side_px(x, y, r):
        c = [v + r.randint(-5, 5) for v in (50, 38, 40)]
        if (y < 6 and x == 10) or (6 < y < 12 and x == 2):
            c = [16, 11, 12]
        if y in (6, 12):
            c = [14, 9, 10]
        if y in (7, 13):
            c = [62, 48, 50]
        return c
    save(paint_px(16, 16, side_px, 192), OUT / "dais_side.png")
    del rnd


def floor_pictures():
    """The floor inside the ash edge as one carved picture, 15 x 15 blocks (240 px) round the altar (RitualProps.Floor):
    flagstones laid in rings with radial joints, the glyph ring as a carved band of twenty panels each with its glyph,
    nine cracks running out from the dais into the seam ring, the bloodstone band in its own ring of slabs, ragged where
    the ash takes over. Each look gets its picture (its land's touch: frost, sand, moss, mud, slate, chalk) and its glow."""
    N = 240
    jj, ii = np.mgrid[0:N, 0:N]
    X, Z = (ii + 0.5) / 16 - 7.5, (jj + 0.5) / 16 - 7.5
    R, ANG = np.hypot(X, Z), np.arctan2(Z, X)
    rnd = random.Random(515)
    tex = lambda name: np.asarray(Image.open(OUT / f"{name}.png").convert("RGB")).astype(float)
    stones = np.stack([tex(f"stone_{i}") for i in range(3)])
    bloods = np.stack([tex(f"bloodstone_{i}") for i in range(3)])
    ash = tex("ash_0")
    h = lambda v, s: ((v * 2654435761 + s * 40503) & 0xFFFF) / 65535.0  # 0..1 from an id

    # the courses: (inner, outer, slabs, phase); the glyph band is the third; the bloodstone band last (outer edge ragged)
    rout = 7.78 + 0.2 * np.sin(5 * ANG + 1) + 0.13 * np.sin(13 * ANG + 2) + 0.07 * np.sin(29 * ANG)
    courses = [(1.4, 3.0, 9, 0.0), (3.0, 4.35, 17, 0.5), (4.35, 5.45, 20, 0.0), (5.45, 6.86, 28, 0.5), (7.02, 9.0, 40, 0.25)]
    flag = np.full((N, N), -1)
    dj = np.full((N, N), 99.0)  # distance to the nearest joint, px
    for c, (r0, r1, n, ph) in enumerate(courses):
        m = (R >= r0) & (R < r1)
        pos = (ANG / (2 * np.pi) * n + ph + 0.04 * np.sin(R * 5 + c)) % n
        seg = np.floor(pos).astype(int)
        frac = pos - seg
        ang = np.minimum(frac, 1 - frac) * 2 * np.pi * R / n * 16
        ring = np.minimum(np.abs(R - r0), np.abs(R - r1)) * 16
        flag[m] = (c * 100 + seg)[m]
        dj[m] = np.minimum(ang, ring)[m]
    band = flag >= 400
    is_ash = R >= rout
    seam = (R >= 6.86) & (R < 7.02)

    # base colour: each slab its own sample of the stone, its own tone
    fid = np.maximum(flag, 0)
    ox, oy = (fid * 7919) % 16, (fid * 104729) % 16
    k = fid % 3
    base = np.where(band[..., None], bloods[k, (jj + oy) % 16, (ii + ox) % 16], stones[k, (jj + oy) % 16, (ii + ox) % 16])
    dev = base - base.mean((0, 1))
    base = base.mean((0, 1)) + np.clip(dev, -14, 14) * 0.3  # calm grain, no bright specks: big slabs, not gravel
    base[band] *= 1.3  # the bloodstone band reads as its own ring
    tone = 0.87 + 0.28 * np.vectorize(lambda v: h(v, 3))(fid)
    base *= tone[..., None]
    base[(flag >= 200) & (flag < 300)] *= 0.82  # the glyph band sits lower
    big = 0.92 + 0.08 * np.sin(X * 0.9 + 1.3) * np.sin(Z * 1.1 + 0.4) + 0.05 * np.sin(X * 2.3 - Z * 1.7)
    base *= big[..., None]
    # chamfered joints: the joint black, the slab's edge a little darker, then a lit lip
    base[dj < 0.6] = (12, 8, 9)
    base[(dj >= 0.6) & (dj < 1.6)] *= 0.72
    base[(dj >= 1.6) & (dj < 2.6)] *= 1.1
    base[seam] = (8, 5, 5)
    lip = (R >= 7.02) & (R < 7.1) & ~(R >= rout)
    base[lip] = base[lip] * 1.5 + 10  # the band's cut edge catching the light
    # blood soaked in here and there
    for _ in range(9):
        a, r, s = rnd.uniform(0, 2 * math.pi), rnd.uniform(2.9, 6.4), rnd.uniform(0.35, 0.8)
        d = np.hypot(X - math.cos(a) * r, Z - math.sin(a) * r) / s + 0.25 * np.sin(ii * 0.9 + jj * 1.3)
        w = np.clip(1.2 - d, 0, 0.75)[..., None] * (~seam)[..., None]
        base = base * (1 - w) + bloods[0].mean((0, 1)) * 0.8 * w  # an even stain, no grain of its own
    # the ash past the ragged edge, with a crumbled lip
    crumb = (R >= rout - 0.08) & (R < rout + 0.05) & (np.sin(ii * 2.1 + jj * 3.7) > -0.2)
    base[is_ash] = ash[jj % 16, ii % 16][is_ash]
    base[crumb] = base[crumb] * 0.5

    # ---- each look its own carving, on the same layout (dais, cracks out to the seam, glyph band, bloodstone ring):
    # the glow (heat, alpha) with the dark cut under it, and unlit cuts filled with the land (sand, chalk...)
    stone_ok = ~is_ash & ~seam
    joint = ((dj < 1.3) & stone_ok & ~band).astype(float)  # filled evenly along the joint (a dotted fill read as noise)
    patch = (np.sin(X * 1.7 + 0.5) + np.sin(Z * 2.1 - 1.2) + np.sin((X + Z) * 3.1) + 0.6 * np.sin(X * 7 - Z * 5)) / 3.6
    stains = rnd.getstate()
    H = Al = cut = None
    core = None

    def px(x, z):
        return (x + 7.5) * 16, (z + 7.5) * 16

    def stroke(pts, heat, width=1, into=None):
        """A polyline in block coordinates, drawn 1 (or 2) px wide into the glow core, or (into) as an unlit cut."""
        for (x0, z0), (x1, z1) in zip(pts, pts[1:]):
            (a0, b0), (a1, b1) = px(x0, z0), px(x1, z1)
            n = int(max(abs(a1 - a0), abs(b1 - b0)) * 3) + 1
            for t in np.linspace(0, 1, n):
                u, v = int(a0 + (a1 - a0) * t), int(b0 + (b1 - b0) * t)
                for du in range(width):
                    if 0 <= u + du < N and 0 <= v < N:
                        if into is not None:
                            into[v, u + du] = max(into[v, u + du], heat)
                            continue
                        if R[v, u + du] > 7.0:  # nothing burns past the seam
                            continue
                        H[v, u + du] = max(H[v, u + du], heat)
                        Al[v, u + du] = 1
                        core[v, u + du] = True

    def polar(a, r):
        return math.cos(a) * r, math.sin(a) * r

    def arc(cx, cy, r, a0=0.0, a1=2 * math.pi, n=14, ry=None):
        ry = r if ry is None else ry
        return [(cx + r * math.cos(a0 + (a1 - a0) * k / n), cy + ry * math.sin(a0 + (a1 - a0) * k / n)) for k in range(n + 1)]

    def turn(poly, deg):
        c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
        return [(8 + (x - 8) * c - (y - 7.5) * s, 7.5 + (x - 8) * s + (y - 7.5) * c) for x, y in poly]

    def spiral(sign=1):
        return [(8 + sign * (0.4 + t * 0.42) * math.cos(sign * t), 7.5 + (0.4 + t * 0.42) * math.sin(sign * t))
                for t in np.linspace(0, 4.3 * math.pi, 44)]

    # the glyphs, in a 16 x 16 panel (y 0 outward, toward the band's outer edge), by look
    rift = [[[(8, 2), (8, 13)], [(8, 7), (12, 7)]], [[(8, 2), (8, 13)], [(4, 5), (12, 10)]],
            [[(4, 3), (12, 12)], [(4, 12), (12, 3)], [(8, 2), (8, 13)]], [[(8, 2), (12, 7), (8, 13), (4, 7), (8, 2)]]]
    ray = lambda th, r0, r1: [(8 + r0 * math.cos(th), 7.5 + r0 * math.sin(th)), (8 + r1 * math.cos(th), 7.5 + r1 * math.sin(th))]
    hexa = arc(8, 7.5, 5.6, math.pi / 6, math.pi / 6 + 2 * math.pi, 6)
    flake = []
    for k in range(6):
        th = k * math.pi / 3 - math.pi / 2
        tip, mid_ = (8 + 6.2 * math.cos(th), 7.5 + 6.2 * math.sin(th)), (8 + 3.6 * math.cos(th), 7.5 + 3.6 * math.sin(th))
        flake.append([(8, 7.5), tip])
        flake.append([(mid_[0] + 2 * math.cos(th - 0.75), mid_[1] + 2 * math.sin(th - 0.75)), mid_,
                      (mid_[0] + 2 * math.cos(th + 0.75), mid_[1] + 2 * math.sin(th + 0.75))])
    lantern = [arc(8, 2.7, 1.4, math.pi, 2 * math.pi, 6), [(5, 4.2), (11, 4.2)], [(5.8, 4.2), (5.2, 11.6), (10.8, 11.6), (10.2, 4.2)],
               [(8, 6.3), (9.2, 8), (8, 9.7), (6.8, 8), (8, 6.3)], [(4.6, 13), (11.4, 13)]]
    GLYPHS = {
        0: rift,
        1: [[hexa, [(8, 7.5), (8, 1.9)], [(8, 7.5), (3.2, 10.3)], [(8, 7.5), (12.8, 10.3)]], flake,
            [[(8, 1.2), (11.2, 4), (11.2, 11), (8, 13.8), (4.8, 11), (4.8, 4), (8, 1.2)], [(8, 1.2), (8, 13.8)], [(4.8, 4), (8, 6.2), (11.2, 4)]]],
        2: [[arc(8, 7.5, 2.8, n=12)] + [ray(k * math.pi / 4, 4.3, 6.8) for k in range(8)],
            [arc(8, 9.2, 3.1, n=14, ry=4.2), arc(8, 3.6, 1.5, n=8), [(8, 5.2), (8, 13.3)], [(5, 7.2), (2.4, 5.4)], [(11, 7.2), (13.6, 5.4)],
             [(5.3, 12), (3, 14.2)], [(10.7, 12), (13, 14.2)]],
            [[(1.8, 13.6), (14.2, 13.6)], [(3.4, 13.6), (3.4, 10.6), (5.8, 10.6), (5.8, 7.6), (10.2, 7.6), (10.2, 10.6), (12.6, 10.6), (12.6, 13.6)],
             arc(8, 3.2, 1.7, n=8)]],
        3: [[[(8, 1.5), (5.2, 4.6), (4.4, 8.6), (8, 13.6)], [(8, 1.5), (10.8, 4.6), (11.6, 8.6), (8, 13.6)], [(8, 3.2), (8, 15)],
             [(8, 6.5), (10.3, 5.2)], [(8, 9.5), (5.6, 8)]],
            [arc(8 + 2.4 * math.cos(th), 7.5 + 2.4 * math.sin(th), 2.6, n=12) for th in (-math.pi / 2, math.pi / 6, 5 * math.pi / 6)],
            [[(8, 14), (8, 1.8)], [(8, 6.5), (4.2, 3.2)], [(8, 6.5), (11.8, 3.2)], [(8, 10.2), (5, 8)], [(8, 10.2), (11, 8)], [(8, 14), (5.5, 15.5)],
             [(8, 14), (10.5, 15.5)]]],
        4: [lantern, [turn(p, 24) for p in lantern],
            [[(1.5 + k, y0 + 1.1 * math.sin(k * 0.95 + y0)) for k in range(14)] for y0 in (3.5, 7.5, 11.5)]],
        5: [[[(9.6 + k * 2.7, 1.8), (8.2 + k * 2.7, 6.2), (6.6 + k * 2.7, 10), (4.4 + k * 2.7, 13.6)] for k in (-1, 0, 1)],
            [[(8, 5), (8, 14.2)], [(3.8, 2.2), (12.2, 2.2), (12.2, 5), (3.8, 5), (3.8, 2.2)]],
            [[(6.4 + k * 2.7, 1.8), (7.8 + k * 2.7, 6.2), (9.4 + k * 2.7, 10), (11.6 + k * 2.7, 13.6)] for k in (-1, 0, 1)],
            [[(8, 1.6), (10.4, 4.6), (10.4, 14), (5.6, 14), (5.6, 4.6), (8, 1.6)], [(5.6, 8.5), (10.4, 8.5)]]],
        6: [[spiral(1)], [arc(8, 12.6, 5.8, math.pi, 2 * math.pi, 14), [(1.4, 12.6), (14.6, 12.6)], [(6.8, 12.6), (6.8, 9.8), (9.2, 9.8), (9.2, 12.6)]],
            [spiral(-1)]],
    }
    BEAD = {0: 4, 1: 6, 2: 0, 3: 4, 4: 8, 5: 4, 6: 8}  # the mark between panels: a diamond, a hexagon, a ring; sand has a ray there

    def glyph_band(look):
        centres = []
        forms = GLYPHS[look]
        for i in range(20):  # each glyph in its panel, standing on the ring (upright toward the altar)
            th = (i + 0.5) / 20 * 2 * math.pi
            cx, cz = polar(th, 4.9)
            centres.append((cx, cz))
            tx_, tz_, rx, rz = -math.sin(th), math.cos(th), math.cos(th), math.sin(th)
            p = lambda x, y: (cx + tx_ * (x - 8) / 16 * 0.8 - rx * (y - 7.5) / 16 * 0.8, cz + tz_ * (x - 8) / 16 * 0.8 - rz * (y - 7.5) / 16 * 0.8)
            for poly in forms[(i * 7) % len(forms)]:
                stroke([p(x, y) for x, y in poly], 0.9)
            if BEAD[look]:
                th2 = (i + 1) / 20 * 2 * math.pi
                bx, bz = polar(th2, 4.9)
                n = BEAD[look]
                stroke([(bx + 0.1 * math.cos(k / n * 2 * math.pi), bz + 0.1 * math.sin(k / n * 2 * math.pi)) for k in range(n + 1)], 0.7)
        return centres

    def near(pt, centres, d):
        return any(math.hypot(pt[0] - gx, pt[1] - gz) < d for gx, gz in centres)

    def to_seam(pts):
        """Ends a crack exactly in the seam ring."""
        a = math.atan2(pts[-1][1], pts[-1][0])
        if math.hypot(*pts[-1]) > 6.94:
            pts[-1] = polar(a, 6.94)
        else:
            pts.append(polar(a, 6.94))
        return pts

    def cracks_rift(centres, count=9):
        """Crooked, from under the dais out to the seam, a branch or two each; they skirt the glyphs."""
        for c in range(count):
            a = c / count * 2 * math.pi + rnd.uniform(-0.2, 0.2)
            r, pts, side = 2.3, [], rnd.choice((-1, 1))
            while r < 6.9:
                pts.append(polar(a, r))
                if near(pts[-1], centres, 0.42):
                    a += 0.05 * side
                a += rnd.uniform(-0.07, 0.07)
                r += 0.22
                if rnd.random() < 0.07 and 3 < r < 6.3:  # a branch
                    b, rb, bp = a + rnd.choice((-1, 1)) * rnd.uniform(0.25, 0.45), r, []
                    for _ in range(rnd.randint(4, 8)):
                        bp.append(polar(b, rb))
                        b += rnd.uniform(-0.1, 0.1)
                        rb += 0.2
                    stroke(bp, 0.6)
            pts.append(polar(a, 6.94))
            stroke(pts[:6], 0.95, 2)
            stroke(pts[5:], 0.82)

    def cracks_frost(centres):
        """Frost ferns: near-straight stems, feathered with barbs at sixty degrees, alternating, longest mid-way."""
        for c in range(9):
            a = c / 9 * 2 * math.pi + rnd.uniform(-0.12, 0.12)
            r, pts, side, k = 2.3, [], rnd.choice((-1, 1)), 0
            while r < 6.9:
                pts.append(polar(a, r))
                if near(pts[-1], centres, 0.42):
                    a += 0.05 * side
                a += rnd.uniform(-0.025, 0.025)
                r += 0.2
                k += 1
                if k % 2 == 0 and 2.7 < r < 6.6:
                    sd = 1 if (k // 2) % 2 else -1
                    ln = 0.18 + 0.34 * math.sin(math.pi * (r - 2.3) / 4.6)
                    p0 = pts[-1]
                    bd = a + sd * 1.0
                    q = (p0[0] + ln * math.cos(bd), p0[1] + ln * math.sin(bd))
                    if not near(q, centres, 0.5) and not (4.3 < math.hypot(*q) < 5.5 and near(q, centres, 0.6)):
                        stroke([p0, q], 0.62)
                        if ln > 0.36:  # a little feather on the barb, pointing on outward
                            m = (p0[0] + 0.55 * ln * math.cos(bd), p0[1] + 0.55 * ln * math.sin(bd))
                            stroke([m, (m[0] + 0.16 * math.cos(bd - sd * 1.0), m[1] + 0.16 * math.sin(bd - sd * 1.0))], 0.5)
            to_seam(pts)
            stroke(pts[:6], 0.95, 2)
            stroke(pts[5:], 0.84)
        hexes = [[polar(k / 6 * 2 * math.pi + off, rr) for k in range(7)] for off, rr in ((0, 3.15), (math.pi / 6, 2.95))]
        for hx in hexes:  # the crystal round the dais: two hexagons, one turned
            stroke(hx, 0.72)

    def cracks_sun(centres):
        """The sun disc: a ring round the dais, straight rays cut out from it: long ones between the panels out to the
        seam, short ones under each glyph."""
        stroke([polar(k / 96 * 2 * math.pi, 3.0) for k in range(97)], 0.86)
        for i in range(20):
            th = i / 20 * 2 * math.pi
            if i % 2 == 0:
                stroke([polar(th, 3.0), polar(th, 3.9)], 0.95, 2)
                stroke([polar(th, 3.9), polar(th, 6.94)], 0.84)
            else:
                stroke([polar(th, 3.0), polar(th, 4.25)], 0.78)
        for i in range(20):
            th = (i + 0.5) / 20 * 2 * math.pi
            stroke([polar(th, 3.0), polar(th, 3.55)], 0.66)

    def cracks_roots(centres):
        """Roots: thick where they leave the dais, wandering, forking and thinning, hair-roots off them."""
        def root(p, d, heat, depth, steps):
            pts, curl, fanned = [p], 0.0, False
            for i in range(steps):
                curl = curl * 0.8 + rnd.uniform(-0.16, 0.16)
                out = math.atan2(p[1], p[0])
                d += curl + 0.08 * math.atan2(math.sin(out - d), math.cos(out - d))
                rp = math.hypot(*p)
                if 3.9 < rp < 5.9:  # through the glyph band only between two panels
                    if depth:
                        break
                    gap = round(out / (2 * math.pi) * 20) / 20 * 2 * math.pi
                    tgt = polar(gap, rp + 0.45)
                    d = math.atan2(tgt[1] - p[1], tgt[0] - p[0])
                p = (p[0] + 0.2 * math.cos(d), p[1] + 0.2 * math.sin(d))
                pts.append(p)
                if math.hypot(*p) > 6.9:
                    break
                if depth == 0 and not fanned and math.hypot(*p) > 5.95:  # out of the band the root fans out again
                    fanned = True
                    for sd in (-1, 1):
                        root(p, d + sd * rnd.uniform(0.5, 0.8), heat - 0.14, 1, rnd.randint(3, 5))
                if depth < 2 and i > 1 and not 3.7 < math.hypot(*p) < 5.9 and math.hypot(*p) < 6.4 and rnd.random() < (0.45 if depth == 0 else 0.3):
                    root(p, d + rnd.choice((-1, 1)) * rnd.uniform(0.45, 0.8), heat - 0.12, depth + 1,
                         rnd.randint(5, 10) if depth == 0 else rnd.randint(2, 4))
            if depth == 0:
                to_seam(pts)
                stroke(pts[:10], heat, 2)
                stroke(pts[9:], heat - 0.1)
            else:
                stroke(pts, heat)
        for c in range(7):
            a = c / 7 * 2 * math.pi + rnd.uniform(-0.2, 0.2)
            root(polar(a, 2.3), a, 0.95, 0, 40)

    def cracks_ripples(centres):
        """Water: cracks that wave like weed in a current; ripple rings round the dais and in the outer course, broken."""
        for c in range(7):
            a0 = c / 7 * 2 * math.pi + rnd.uniform(-0.15, 0.15)
            ph = rnd.uniform(0, 2 * math.pi)
            pts, r = [], 2.3
            while r < 6.9:
                a = a0 + 0.3 / r * math.sin(r * 2.7 + ph)
                pts.append(polar(a, r))
                if near(pts[-1], centres, 0.45):
                    a0 += 0.06
                r += 0.15
            to_seam(pts)
            stroke(pts[:8], 0.95, 2)
            stroke(pts[7:], 0.82)
        for r0, heat, ph in ((3.0, 0.62, 0.4), (3.34, 0.42, 0.9), (6.1, 0.54, 2.1), (6.46, 0.4, 2.6)):
            seg = []  # rings in sets, as a ripple runs out, broken where the same gaps run through the set
            for k in range(361):
                th = k / 360 * 2 * math.pi
                if math.sin(4 * th + ph) > -0.7:
                    seg.append(polar(th, r0 + 0.05 * math.sin(11 * th + ph)))
                elif seg:
                    stroke(seg, heat)
                    seg = []
            if seg:
                stroke(seg, heat)

    def cracks_faults(centres):
        """Faults: hard straight runs breaking at sharp angles, a spur or two, as split rock."""
        for c in range(9):
            a = c / 9 * 2 * math.pi + rnd.uniform(-0.2, 0.2)
            p, sign, pts = polar(a, 2.3), rnd.choice((-1, 1)), []
            pts.append(p)
            while math.hypot(*p) < 6.9:
                out = math.atan2(p[1], p[0])
                for _ in range(6):
                    d = out + sign * rnd.uniform(0.5, 0.85)
                    ln = rnd.uniform(0.7, 1.4)
                    q = (p[0] + ln * math.cos(d), p[1] + ln * math.sin(d))
                    if not near(q, centres, 0.5) and not near(((p[0] + q[0]) / 2, (p[1] + q[1]) / 2), centres, 0.45):
                        break
                    sign = -sign
                sign = -sign
                if 3.2 < math.hypot(*q) < 6.3 and rnd.random() < 0.3:  # a spur, straight off the corner
                    sd = d + rnd.choice((-1, 1)) * rnd.uniform(0.9, 1.3)
                    stroke([q, (q[0] + 0.45 * math.cos(sd), q[1] + 0.45 * math.sin(sd))], 0.6)
                pts.append(q)
                p = q
            to_seam(pts)
            stroke(pts[:2], 0.95, 2)
            stroke(pts[1:], 0.83)

    CRACKS = {0: cracks_rift, 1: cracks_frost, 2: cracks_sun, 3: cracks_roots, 4: cracks_ripples, 5: cracks_faults,
              6: lambda cs: cracks_rift(cs, 7)}

    def unlit(look):
        """Cuts with no light in them, filled with the land: sand's zigzag band, the water's ripples, the mason's tooling, chalk spirals."""
        if look == 2:  # a sawtooth cut round the outer course
            stroke([polar(k / 80 * 2 * math.pi, 5.8 if k % 2 else 6.55) for k in range(81)], 1.0, into=cut)
            stroke([polar(k / 96 * 2 * math.pi, 2.35) for k in range(97)], 1.0, into=cut)
        elif look == 4:  # drops falling on still water: ripple rings
            for _ in range(11):
                a, r = rnd.uniform(0, 2 * math.pi), rnd.choice((rnd.uniform(3.25, 3.5), rnd.uniform(5.7, 6.15)))
                c = polar(a, r)
                for rr, w in ((0.1, 1.0), (0.24, 0.8), (0.38, 0.55)):
                    stroke([(c[0] + rr * math.cos(t), c[1] + rr * 0.92 * math.sin(t)) for t in np.linspace(0, 2 * math.pi, 25)], w, into=cut)
        elif look == 5:  # the mason's tooling: rows of chisel strokes on the slabs
            for _ in range(90):
                a, r = rnd.uniform(0, 2 * math.pi), rnd.choice((rnd.uniform(1.7, 4.1), rnd.uniform(5.7, 6.7)))
                c, d = polar(a, r), rnd.uniform(0, math.pi)
                u, v = px(*c)
                if H[int(v) - 6:int(v) + 7, int(u) - 6:int(u) + 7].any() or dj[int(v), int(u)] < 3:
                    continue
                for k in range(-1, 2 + rnd.randint(0, 1)):
                    o = (c[0] + k * 0.12 * math.cos(d + math.pi / 2), c[1] + k * 0.12 * math.sin(d + math.pi / 2))
                    stroke([(o[0] - 0.1 * math.cos(d), o[1] - 0.1 * math.sin(d)), (o[0] + 0.1 * math.cos(d), o[1] + 0.1 * math.sin(d))], 0.7, into=cut)
        elif look == 6:  # burial spirals carved round the outer course, chalk in them
            for i in range(10):
                c = polar((i + 0.25) / 10 * 2 * math.pi, 6.15)
                sg = 1 if i % 2 else -1
                stroke([(c[0] + sg * (0.03 + t * 0.03) * math.cos(sg * t), c[1] + (0.03 + t * 0.03) * math.sin(sg * t))
                        for t in np.linspace(0, 3.3 * math.pi, 40)], 1.0, into=cut)
        cut[~stone_ok] = 0

    # the land's fill in the unlit cuts (and how deep they read)
    FILL = {2: ((206, 180, 128), 0.75), 4: ((70, 96, 86), 0.5), 5: ((92, 90, 96), 0.45), 6: ((222, 216, 198), 0.8)}

    def touch(img, col, where, alpha):
        w = (np.asarray(where, float) * alpha)[..., None]
        return img * (1 - w) + np.array(col, float) * w

    def drift(thr):
        """A soft patch of the land's touch where the patch field passes thr: fades in, no salt-and-pepper."""
        return stone_ok * np.clip((patch - thr) / 0.3, 0, 1)

    def ring_mask(r0, w):
        return np.abs(R - r0) * 16 < w

    def grow(m):
        g = m.copy()
        g[1:] |= m[:-1]
        g[:-1] |= m[1:]
        g[:, 1:] |= m[:, :-1]
        g[:, :-1] |= m[:, 1:]
        return g

    for look in range(7):
        rnd.setstate(stains)
        H, Al, core, cut = np.zeros((N, N)), np.zeros((N, N)), np.zeros((N, N), bool), np.zeros((N, N))
        centres = glyph_band(look)
        CRACKS[look](centres)
        sm = ring_mask(6.94, 1.0)
        H[sm], Al[sm], core[sm] = np.maximum(H[sm], 0.97), 1, True
        for r0 in (4.36, 5.44):  # the glyph band's edges, dim
            m = ring_mask(r0, 0.5) & ~core
            H[m], Al[m] = 0.5, 0.6
        g0 = core.copy()  # halos round the core, two rings, fading
        for heat, alpha in ((0.42, 0.5), (0.32, 0.2)):
            g = grow(g0)
            new = g & ~g0 & (Al < alpha)
            H[new], Al[new] = heat, alpha
            g0 = g
        unlit(look)
        b = base * (1 - 0.8 * np.clip(Al, 0, 1))[..., None]  # the cut under the glow, dark in the stone
        if look in FILL:
            col, dark = FILL[look]
            b = b * (1 - 0.45 * dark * cut)[..., None]
            b = touch(b, col, cut, dark)
        # ---- its land's touch on the stone (not on the ash)
        if look == 1:  # rime in the joints, frosted patches, rime furring the ferns' edges
            b = touch(b, (206, 226, 238), joint, 0.32)
            b = touch(b, (214, 232, 242), drift(0.3), 0.22)
            b = touch(b, (196, 220, 236), grow(grow(core)) & ~grow(core) & stone_ok, 0.22)
        elif look == 2:  # sand in the joints, drifted in patches
            b = touch(b, (190, 166, 120), joint, 0.45)
            b = touch(b, (204, 180, 134), drift(0.25), 0.35)
        elif look == 3:  # moss in the joints, creeping over, and fed along the roots
            b = touch(b, (62, 92, 36), joint, 0.55)
            b = touch(b, (74, 104, 42), drift(0.32), 0.4)
            b = touch(b, (70, 100, 38), grow(grow(grow(core))) & ~grow(core) & stone_ok, 0.3)
        elif look == 4:  # black water standing in the joints, algae on their lips, mud stains
            b = touch(b, (16, 24, 20), joint, 0.85)
            b = touch(b, (44, 70, 34), ((dj >= 1.3) & (dj < 2.4) & stone_ok & ~band) * np.clip(patch + 0.6, 0, 1), 0.45)
            b = touch(b, (48, 38, 28), drift(0.2), 0.5)
        elif look == 5:  # the stone gone to cold slate, grit in the joints
            b = b * np.array([0.86, 0.92, 1.06])
            b = touch(b, (70, 72, 78), joint, 0.4)
            b = touch(b, (96, 98, 104), drift(0.4), 0.35)
        elif look == 6:  # chalk-white lines in the joints, chalk dust scuffed over
            b = touch(b, (214, 210, 196), joint, 0.42)
            b = touch(b, (190, 188, 178), drift(0.35), 0.18)
        Image.fromarray(np.clip(b, 0, 255).astype(np.uint8)).save(OUT / f"floor_{look}.png")
        g = np.zeros((N, N, 4))
        g[..., :3] = heat_rgb(look, H)
        g[..., 3] = Al * 255
        Image.fromarray(np.clip(g, 0, 255).astype(np.uint8)).save(OUT / f"floor_{look}_glow.png")

    # the models: each block its slice of the picture, all faces (a cut edge shows the slabs' ends), its glow on top
    vs = {}
    for look in range(7):
        for x in range(15):
            for z in range(15):
                uvs = [round(x * 16 / 15, 4), round(z * 16 / 15, 4), round((x + 1) * 16 / 15, 4), round((z + 1) * 16 / 15, 4)]
                base_el = {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {f: {"texture": "#b", "uv": uvs, "cullface": f} for f in FACES}}
                glow_el = {"from": [0, 16.02, 0], "to": [16, 16.02, 16], "shade": False, "light_emission": 15,
                           "faces": {"up": {"texture": "#g", "uv": uvs, "cullface": "up"}}}
                name = f"ritual_floor/{look}_{x}_{z}"
                write(A / f"models/block/{name}.json", {"parent": "minecraft:block/block",
                      "textures": {"b": T + f"floor_{look}", "g": T + f"floor_{look}_glow", "particle": T + "stone_0"}, "elements": [base_el, glow_el]})
                vs[f"look={look},px={x},pz={z}"] = {"model": S + "block/" + name}
    write(A / "blockstates/ritual_floor.json", {"variants": vs})
    write(A / "items/ritual_floor.json", {"model": {"type": "minecraft:model", "model": S + "block/ritual_floor/0_11_7"}})


def glow_looks():
    """Every glowing block in seven looks: its glow textures regraded, a copy of each model using them (look 0 keeps the
    original), the blockstates keyed by look too. The swamp's bowl holds black-green bog blood."""
    for name in GLOW_TEX:
        src = Image.open(OUT / f"{name}.png")
        for look in range(1, 7):
            save(regrade(src, look), OUT / f"{name}_{look}.png")
    for name in ("blood", "blood_drip"):
        save(recolour(Image.open(OUT / f"{name}.png").convert("RGBA"), hue=0.27, sat=0.55, gain=0.55), OUT / f"{name}_4.png")
    # the Eye's light: open, and the shut one's seam
    for name in ("ritual_eye_open_glow", "ritual_eye_shut_glow"):
        src = Image.open(ENT / f"{name}.png")
        for look in range(1, 7):
            save(regrade(src, look), ENT / f"{name}_{look}.png")

    def retex(tex, look):
        short = tex.split("/")[-1]
        if look and short in GLOW_TEX:
            return tex + f"_{look}"
        if look == 4 and short in ("blood", "blood_drip"):
            return tex + "_4"
        return tex

    models = ["ritual_fissure", "ritual_brazier", "ritual_dais_step", "ritual_dais_step_corner", "ritual_dais", "ritual_dais_corner",
              "ritual_altar", "ritual_obelisk_base", "ritual_obelisk_shaft", "ritual_obelisk_eye", "ritual_obelisk_spike"] + [f"ritual_rune_stone_{k}" for k in range(4)]
    for m in models:
        src = json.loads((A / f"models/block/{m}.json").read_text(encoding="utf-8"))
        for look in range(1, 7):
            write(A / f"models/block/{m}_g{look}.json", {**src, "textures": {k: retex(v, look) for k, v in src["textures"].items()}})

    def suffix(v, look):
        if isinstance(v, list):
            return [suffix(x, look) for x in v]
        return {**v, "model": v["model"] + (f"_g{look}" if look else "")}

    states = {b: json.loads((A / f"blockstates/{b}.json").read_text(encoding="utf-8")) for b in
              ("ritual_fissure", "ritual_rune_stone", "ritual_brazier", "ritual_dais_step", "ritual_dais_step_corner", "ritual_dais", "ritual_dais_corner")}
    states["ritual_altar"] = {"variants": {"": {"model": S + "block/ritual_altar"}}}
    for b, st in states.items():
        vs = {}
        for key, v in st["variants"].items():
            if "look=" in key:  # already done (a rerun of this pass alone)
                vs[key] = v
                continue
            for look in range(7):
                vs[(key + "," if key else "") + f"look={look}"] = suffix(v, look)
        write(A / f"blockstates/{b}.json", {"variants": vs})
    ob = json.loads((A / "blockstates/ritual_obelisk.json").read_text(encoding="utf-8"))
    mp = []
    for part in ob["multipart"]:
        w = part["when"]
        if "look" in w:  # a group's crust
            mp.append(part)
            continue
        for look in range(7):
            mp.append({"when": {**w, "look": str(look)}, "apply": suffix(part["apply"], look)})
    write(A / "blockstates/ritual_obelisk.json", {"multipart": mp})


POLISH = {"ritual_dais_step": "Ritual Dais Step", "ritual_dais_step_corner": "Ritual Dais Step Corner", "ritual_dais": "Ritual Dais",
          "ritual_dais_corner": "Ritual Dais Corner", "ritual_drift": "Ritual Drift", "ritual_ruin": "Ritual Ruin Stone",
          "ritual_relic": "Ritual Relic"}
NAMES.update(POLISH)
NAMES["ritual_floor"] = "Ritual Floor"


# ---------------------------------------------------------------- lang and tags

LANG = {
    "gui.mechanical.map.place.ritual_circle": "Ritual Circle",
    "gui.mechanical.map.places.ritual_circle": "Ritual Circles",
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
    new = [S + k for k in NAMES if k not in ("ritual_ash", "ritual_cache", "ritual_drift") and S + k not in old["values"]]
    if new:
        old["values"] += new
        write(tag, old)
    shovel = D / "minecraft/tags/block/mineable/shovel.json"
    old = json.loads(shovel.read_text(encoding="utf-8"))
    new = [S + k for k in ("ritual_ash", "ritual_drift") if S + k not in old["values"]]
    if new:
        old["values"] += new
        write(shovel, old)


if __name__ == "__main__":
    paint()
    models()
    tints()
    polish()
    obelisk_tall()
    dais_look()
    # floor_pictures(): the ground under the flags is gen_ritual_model.py's picture now (it writes floor_<look>.png)
    glow_looks()
    data()
    print("ritual blocks ok:", len(NAMES))
