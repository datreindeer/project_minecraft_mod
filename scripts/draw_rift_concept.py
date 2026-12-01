"""Concept drawings for the Rift island (docs/corrupt-dimension-plan.md, phase 4-5): a map from above and a side view.
One set of numbers drives both: blocks, x east, z north from the arrival, heights above the Ichor.
Run: python scripts/draw_rift_concept.py  ->  docs/concept/rift_map.png, rift_side.png
"""
import math
import random
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

OUT = Path(__file__).resolve().parent.parent / "docs/concept"
SS = 2  # drawn twice as large, then shrunk, for smooth edges

# the one way through: (x, z, height)
PATH = [(0, 14, 5), (-18, 34, 6), (-30, 58, 8), (-8, 76, 9), (22, 88, 11), (14, 108, 14),  # Ashen Shore
        (14, 122, 18), (36, 138, 18), (30, 158, 20), (-4, 170, 20), (-22, 188, 22), (-6, 208, 24),  # Chain Bridges
        (-4, 224, 26), (-46, 238, 29), (-44, 262, 32), (16, 270, 34), (42, 290, 37), (8, 310, 40), (0, 334, 42),  # Outer Ward
        (0, 356, 46), (0, 382, 60), (0, 396, 62), (-44, 410, 66), (-46, 438, 72), (-10, 454, 84), (38, 464, 96),  # the Keep
        (60, 490, 112), (60, 514, 124), (30, 518, 128),  # up the East Tower and over the High Bridge
        (-28, 528, 138), (-30, 556, 148), (0, 572, 156), (30, 556, 164), (28, 528, 172), (0, 540, 180)]  # round the Great Tower
GATES = [("A", "Ash Gate", 14, 112, "öppnas av quest 6"), ("B", "Chain Gate", -5, 211, "öppnas av quest 7"),
         ("C", "Keep Gate", 0, 352, "öppnas av quest 8 · mini-boss: Gatewarden"), ("D", "Throne Door", 17, 533, "öppnas av quest 9")]
GATE_HEIGHT = {"A": 14, "B": 24, "C": 42, "D": 176}
# side spurs and what lies at their ends
SPURS = {
    "6": [[(-30, 58), (-58, 52), (-70, 68)], [(-8, 76), (-34, 94), (-52, 96)], [(22, 88), (50, 72), (66, 76)]],
    "7": [[(36, 138), (66, 130), (84, 142)], [(30, 158), (56, 176), (66, 194)], [(-4, 170), (-36, 152), (-64, 150)],
          [(-22, 188), (-52, 196), (-70, 184)]],
    "8": [[(-46, 238), (-70, 228)], [(16, 270), (58, 254), (70, 258)], [(8, 310), (-50, 306), (-62, 320)]],
    "9": [[(-46, 438), (-82, 442)]],
}
SHORTCUTS = [[(-6, 76), (-18, 34)], [(-44, 262), (-4, 224)], [(8, 310), (16, 270)]]
STACKS = [(14, 124, 13), (40, 139, 15), (30, 159, 14), (-5, 171, 17), (-23, 189, 13), (-6, 206, 14),  # on the way
          (84, 143, 10), (67, 195, 9), (-65, 150, 11), (-71, 183, 9)]  # the four beacons
ZONES = [("1  Ashen Shore", 0, 112), ("2  Chain Bridges", 112, 212), ("3  Outer Ward", 212, 350),
         ("4  The Black Keep", 350, 505), ("5  Throne of the Eye", 505, 600)]

FONTS = "C:/Windows/Fonts/"


def font(size, face="georgia.ttf"):
    return ImageFont.truetype(FONTS + face, size * SS)


def jag(points, step, wild, rng, closed=True):
    """The outline broken up: midpoints every ``step`` px, pushed in and out."""
    out = []
    pairs = zip(points, points[1:] + points[:1] if closed else points[1:])
    for (ax, ay), (bx, by) in pairs:
        n = max(1, int(math.hypot(bx - ax, by - ay) / step))
        nx, ny = by - ay, ax - bx
        length = math.hypot(nx, ny) or 1
        drift = 0.0
        for i in range(n):
            t = i / n
            drift = drift * 0.6 + rng.uniform(-wild, wild) * 0.7
            k = drift if i else 0
            out.append((ax + (bx - ax) * t + nx / length * k, ay + (by - ay) * t + ny / length * k))
    if not closed:
        out.append(points[-1])
    return out


def grain(size, base, spread, blur, rng):
    """A mottled field of one colour."""
    w, h = size
    small = Image.new("L", (w // blur + 2, h // blur + 2))
    small.putdata([rng.randint(0, 255) for _ in range(small.width * small.height)])
    n = small.resize(size, Image.BICUBIC)
    return Image.merge("RGB", [n.point(lambda v, c=c, s=s: max(0, min(255, int(c + (v - 128) / 128 * s)))) for c, s in zip(base, spread)])


def fill(img, poly, base, spread, blur, rng):
    mask = Image.new("L", img.size, 0)
    ImageDraw.Draw(mask).polygon(poly, fill=255)
    img.paste(grain(img.size, base, spread, blur, rng), (0, 0), mask)


def glow(img, shapes, colour, radius):
    """Light spilling round whatever ``shapes`` draws on a mask."""
    mask = Image.new("L", img.size, 0)
    shapes(ImageDraw.Draw(mask))
    soft = mask.filter(ImageFilter.GaussianBlur(radius * SS))
    light = Image.composite(Image.new("RGB", img.size, colour), Image.new("RGB", img.size, 0), soft)
    return ImageChops.screen(img, light)


def dashed(d, pts, colour, width, on, off):
    carry = 0.0
    for (ax, ay), (bx, by) in zip(pts, pts[1:]):
        length = math.hypot(bx - ax, by - ay)
        at = -carry
        while at < length:
            a, b = max(0.0, at), min(length, at + on)
            if b > a:
                d.line([(ax + (bx - ax) * a / length, ay + (by - ay) * a / length),
                        (ax + (bx - ax) * b / length, ay + (by - ay) * b / length)], fill=colour, width=width)
            at += on + off
        carry = (length - at + on + off) % (on + off)


def text(d, xy, s, f, colour=(240, 214, 190), anchor="lm", halo=(12, 2, 3)):
    d.text(xy, s, font=f, fill=colour, anchor=anchor, stroke_width=3 * SS, stroke_fill=halo)


def badge(d, x, y, s, back, ink=(20, 4, 2), r=10):
    r *= SS
    d.ellipse([x - r, y - r, x + r, y + r], fill=back, outline=(20, 4, 2), width=2 * SS)
    d.text((x, y), s, font=font(12, "georgiab.ttf"), fill=ink, anchor="mm")


def star(d, x, y, r=14):
    r *= SS
    d.ellipse([x - r, y - r, x + r, y + r], fill=(190, 255, 210), outline=(20, 4, 2), width=2 * SS)
    pts = [(x + math.sin(i * math.pi / 5) * r * (0.78 if i % 2 == 0 else 0.34),
            y - math.cos(i * math.pi / 5) * r * (0.78 if i % 2 == 0 else 0.34)) for i in range(10)]
    d.polygon(pts, fill=(20, 60, 36))


def the_map():
    rng = random.Random(19)
    W, H = 1580, 2060
    S = 3.1  # px per block
    ox, oy = 530, H - 90

    def P(x, z):
        return ((ox + x * S) * SS, (oy - z * S) * SS)

    img = grain((W * SS, H * SS), (62, 6, 6), (22, 4, 3), 38 * SS, rng)

    def blob(outline, wild=9.0, step=13.0):
        return jag([P(x, z) for x, z in outline], step * SS, wild * SS, rng)

    def circle(cx, cz, r, n=22):
        return [(cx + math.cos(i / n * math.tau) * r, cz + math.sin(i / n * math.tau) * r) for i in range(n)]

    shore = [(-14, -6), (30, 0), (52, 22), (48, 48), (78, 64), (76, 86), (48, 96), (30, 112), (0, 116), (-22, 104),
             (-52, 110), (-66, 92), (-48, 76), (-82, 74), (-80, 56), (-56, 40), (-48, 16)]
    ward = [(-24, 213), (20, 214), (44, 232), (82, 246), (84, 272), (62, 286), (76, 314), (48, 340), (20, 352), (-26, 352),
            (-72, 332), (-80, 308), (-62, 290), (-70, 270), (-86, 244), (-80, 222), (-52, 216)]
    crag = [(-24, 378), (24, 378), (78, 394), (112, 436), (108, 496), (82, 540), (62, 584), (0, 600), (-62, 584),
            (-82, 540), (-108, 492), (-112, 434), (-76, 394)]
    isles = [blob(shore)] + [blob(circle(x, z, r), 6, 9) for x, z, r in STACKS] + [blob(ward), blob(crag)]
    # the Ichor burns against every shore
    img = glow(img, lambda d: [d.line(p + p[:1], fill=255, width=16 * SS) for p in isles], (190, 50, 8), 12)
    for i, poly in enumerate(isles):
        d = ImageDraw.Draw(img)
        d.polygon([(x, y + 9 * SS) for x, y in poly], fill=(12, 2, 3))  # the cliff face under it
        last = len(isles) - 1
        base = (44, 32, 34) if i == 0 else (34, 24, 28) if i < last else (28, 18, 22)
        fill(img, poly, base, (12, 9, 9), 7 * SS, rng)
        ImageDraw.Draw(img).line(poly + poly[:1], fill=(96, 62, 58), width=2 * SS)
    d = ImageDraw.Draw(img)

    # Ashen Shore: dead trees, bones of rock
    for _ in range(90):
        x, z = rng.uniform(-70, 66), rng.uniform(4, 104)
        if any(math.hypot(x - px, z - pz) < 8 for px, pz, _h in PATH) or img.getpixel(tuple(map(int, P(x, z))))[0] > 70:
            continue
        cx, cy = P(x, z)
        for _b in range(5):
            a, l = rng.uniform(0, math.tau), rng.uniform(3, 8) * SS
            d.line([(cx, cy), (cx + math.cos(a) * l, cy + math.sin(a) * l)], fill=(9, 4, 4), width=2 * SS)
    # the Fallen Colossus: a giant stone Watcher face down, one hand reaching out of the Ichor
    for part in ([(-96, 24), (-80, 30), (-74, 22), (-88, 14)], [(-74, 24), (-52, 26), (-50, 18), (-72, 16)]):
        d.polygon(blob(part, 2, 6), fill=(78, 66, 66), outline=(20, 8, 8))
    for k in range(4):
        d.line([P(-96, 16 + k * 4), P(-112 - (k % 2) * 5, 12 + k * 6)], fill=(78, 66, 66), width=5 * SS)

    # Chain Bridges: wide stone arches on the way, thin chain bridges out to the beacons
    way = [(x, z) for x, z, _h in PATH]
    for (ax, az), (bx, bz) in zip(way[5:12], way[6:13]):
        d.line([P(ax, az), P(bx, bz)], fill=(16, 6, 6), width=int(11 * S * SS / 1.6))
        d.line([P(ax, az), P(bx, bz)], fill=(104, 80, 74), width=int(8 * S * SS / 1.6))
        for t in (0.3, 0.5, 0.7):
            mx, my = P(ax + (bx - ax) * t, az + (bz - az) * t)
            d.ellipse([mx - 3 * SS, my - 3 * SS, mx + 3 * SS, my + 3 * SS], fill=(48, 30, 28))
    for spur in SPURS["7"]:
        pts = [P(x, z) for x, z in spur]
        d.line(pts, fill=(16, 6, 6), width=7 * SS)
        dashed(d, pts, (150, 122, 108), 4 * SS, 4 * SS, 3 * SS)
    # the Hanging Stone: a rock held over the sea on chains
    for a in (20, 110, 200, 300):
        d.line([P(4, 146), P(4 + math.cos(math.radians(a)) * 30, 146 + math.sin(math.radians(a)) * 22)], fill=(130, 104, 92), width=2 * SS)
    d.polygon(blob(circle(4, 146, 9), 4, 6), fill=(58, 40, 40), outline=(150, 90, 60))

    # Outer Ward: ruined houses in rows, and the walls of three terraces
    for _ in range(230):
        x, z = rng.uniform(-76, 74), rng.uniform(220, 344)
        w, h = rng.uniform(6, 13), rng.uniform(5, 11)
        if any(math.hypot(x - px, z - pz) < 12 for px, pz, _h in PATH[12:19]):
            continue
        corners = [P(x - w / 2, z - h / 2), P(x + w / 2, z - h / 2), P(x + w / 2, z + h / 2), P(x - w / 2, z + h / 2)]
        if any(img.getpixel(tuple(map(int, c)))[0] > 72 for c in corners):
            continue
        d.rectangle([corners[3], corners[1]], fill=(rng.randint(48, 62), 32, 34))
        broken = rng.randrange(4)
        for k in range(4):
            if k != broken:
                d.line([corners[k], corners[(k + 1) % 4]], fill=(112, 80, 74), width=2 * SS)
    for wall in ([(-84, 250), (-56, 250), (-34, 256), (-4, 250), (40, 262), (82, 258)],
                 [(-68, 290), (-30, 286), (6, 292), (28, 280), (60, 286)]):
        d.line([P(*p) for p in wall], fill=(12, 4, 4), width=9 * SS)
        dashed(d, [P(*p) for p in wall], (130, 96, 86), 5 * SS, 8 * SS, 3 * SS)
    # the broken Bell Tower
    bx, by = P(-22, 322)
    d.ellipse([bx - 17 * SS, by - 17 * SS, bx + 17 * SS, by + 17 * SS], fill=(20, 10, 12), outline=(168, 124, 104), width=4 * SS)
    d.line([bx, by, bx + 40 * SS, by + 20 * SS], fill=(90, 66, 62), width=11 * SS)

    # the chasm before the Keep, crossed by one causeway
    d.line([P(0, 350), P(0, 386)], fill=(16, 6, 6), width=24 * SS)
    d.line([P(0, 350), P(0, 386)], fill=(112, 86, 78), width=16 * SS)

    # The Black Keep: curtain wall with towers, halls round the courts, and the Great Tower behind
    curtain = [(-18, 388), (18, 388), (70, 402), (98, 440), (94, 492), (70, 534), (50, 576), (0, 590), (-50, 576),
               (-70, 534), (-92, 490), (-96, 438), (-68, 402)]
    d.line([P(*p) for p in curtain + curtain[:1]], fill=(10, 3, 4), width=18 * SS)
    d.line([P(*p) for p in curtain + curtain[:1]], fill=(96, 70, 70), width=10 * SS)
    inner = [(-74, 468), (-30, 478), (-14, 466), (26, 448), (90, 454)]  # the wall of the inner ward
    d.line([P(*p) for p in inner], fill=(10, 3, 4), width=13 * SS)
    d.line([P(*p) for p in inner], fill=(96, 70, 70), width=6 * SS)

    def hall(x0, z0, x1, z1, roof=(22, 12, 18)):
        d.rectangle([P(x0, z1), P(x1, z0)], fill=roof, outline=(124, 88, 82), width=3 * SS)
        along = x1 - x0 < z1 - z0
        d.line([P((x0 + x1) / 2, z0), P((x0 + x1) / 2, z1)] if along else [P(x0, (z0 + z1) / 2), P(x1, (z0 + z1) / 2)],
               fill=(80, 52, 52), width=2 * SS)

    def turret(x, z, r):
        cx, cy = P(x, z)
        r *= S * SS
        d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(16, 8, 12), outline=(150, 108, 96), width=3 * SS)
        d.ellipse([cx - r * 0.28, cy - r * 0.28, cx + r * 0.28, cy + r * 0.28], fill=(230, 80, 20))

    hall(-70, 414, -24, 462)   # great hall
    hall(-92, 432, -70, 454, (48, 22, 12))   # treasury
    hall(18, 406, 62, 432)   # barracks
    hall(50, 440, 86, 456)
    hall(-80, 478, -52, 520)   # chapel of the Eye
    for x, z in curtain[2:]:
        turret(x, z, 7)
    turret(-12, 390, 8)   # the gatehouse towers
    turret(12, 390, 8)
    turret(66, 506, 14)   # East Tower
    # the High Bridge from the East Tower to the Great Tower
    d.line([P(60, 514), P(28, 522)], fill=(130, 96, 84), width=12 * SS)

    # the Great Tower, and the Throne of the Eye on top of it
    tx, ty = P(0, 540)
    big = 42 * S * SS
    for i in range(8):
        a = i / 8 * math.tau
        d.line([(tx, ty), (tx + math.cos(a) * big * 1.18, ty + math.sin(a) * big * 1.18)], fill=(96, 70, 70), width=11 * SS)
    d.ellipse([tx - big, ty - big, tx + big, ty + big], fill=(20, 10, 15), outline=(150, 108, 96), width=5 * SS)
    R = 23 * S * SS
    img = glow(img, lambda g: g.ellipse([tx - R, ty - R, tx + R, ty + R], outline=255, width=14 * SS), (255, 110, 20), 11)
    d = ImageDraw.Draw(img)
    d.ellipse([tx - R, ty - R, tx + R, ty + R], fill=(18, 8, 12), outline=(214, 130, 70), width=4 * SS)
    for i in range(8):
        a = (i + 0.5) / 8 * math.tau
        cx, cy = tx + math.cos(a) * R * 0.7, ty + math.sin(a) * R * 0.7
        d.ellipse([cx - 7 * SS, cy - 7 * SS, cx + 7 * SS, cy + 7 * SS], fill=(150, 112, 96), outline=(20, 6, 6), width=2 * SS)
    d.polygon([(tx - 20 * SS, ty), (tx, ty - 9 * SS), (tx + 20 * SS, ty), (tx, ty + 9 * SS)], fill=(255, 140, 20))
    d.polygon([(tx - 3 * SS, ty), (tx, ty - 9 * SS), (tx + 3 * SS, ty), (tx, ty + 9 * SS)], fill=(14, 0, 0))

    # the way, the side paths and the shortcuts
    main = [P(x, z) for x, z, _h in PATH]
    img = glow(img, lambda g: g.line(main, fill=255, width=7 * SS), (170, 110, 30), 5)
    d = ImageDraw.Draw(img)
    dashed(d, main, (255, 214, 120), 4 * SS, 12 * SS, 5 * SS)
    for q, spurs in SPURS.items():
        for spur in spurs:
            dashed(d, [P(x, z) for x, z in spur], (255, 150, 70), 3 * SS, 4 * SS, 5 * SS)
            badge(d, *P(*spur[-1]), q, (255, 150, 60))
    for cut in SHORTCUTS:
        pts = [P(x, z) for x, z in cut]
        dashed(d, pts, (120, 220, 190), 3 * SS, 3 * SS, 6 * SS)
        badge(d, (pts[0][0] + pts[1][0]) / 2, (pts[0][1] + pts[1][1]) / 2, "G", (120, 220, 190), r=8)
    for letter, _name, x, z, _why in GATES:
        cx, cy = P(x, z)
        d.rectangle([cx - 20 * SS, cy - 5 * SS, cx + 20 * SS, cy + 5 * SS], fill=(210, 40, 20), outline=(255, 190, 140), width=2 * SS)
        badge(d, cx + 31 * SS, cy, letter, (255, 90, 60))
    ax, ay = P(0, 14)
    star(d, ax, ay)
    text(d, (ax + 20 * SS, ay + 4 * SS), "Ankomst · Lost Watcher", font(16))
    for label, x, z in (("Fallen Colossus", -108, 5), ("Hanging Stone", -26, 134), ("Bell Tower", -17, 330), ("Gatewarden", 12, 364),
                        ("Great Hall", -66, 466), ("Treasury", -108, 424), ("East Tower", 76, 524), ("High Bridge", 26, 505),
                        ("Chapel of the Eye", -116, 524), ("Great Tower", 30, 592)):
        text(d, P(x, z), label, font(15, "georgiai.ttf"), (255, 196, 150))

    # the zones, named down the left, and the legend down the right
    for name, z0, z1 in ZONES:
        if z0:
            dashed(d, [(24 * SS, P(0, z0)[1]), (960 * SS, P(0, z0)[1])], (150, 70, 50), SS, 5 * SS, 7 * SS)
        at = {350: 366, 505: 603}.get(z0, (z0 + z1) / 2)  # clear of the Keep, which is wide
        text(d, (28 * SS, P(0, at)[1]), name, font(21, "georgiab.ttf"), (255, 178, 96))
    L = 1020
    d.rectangle([(L - 20) * SS, 0, W * SS, H * SS], fill=(14, 4, 5))
    y = 56

    def line(s, size=16, colour=(236, 212, 192), face="georgia.ttf", step=26, x=L):
        nonlocal y
        d.text((x * SS, y * SS), s, font=font(size, face), fill=colour, anchor="lm")
        y += step

    line("The Rift — karta", 32, (255, 170, 80), "georgiab.ttf", 40)
    line("Förslag. Norr är uppåt, mot Ögat.", 16, step=44)
    for colour, s, kind in (((255, 214, 120), "Vägen (den enda framåt)", "dash"), ((255, 150, 70), "Sidovägar till quest-mål", "dot"),
                            ((120, 220, 190), "G  Genväg, öppnas bortifrån och består", "dot"), ((210, 40, 20), "A–D  Stängda portar", "gate")):
        if kind == "gate":
            d.rectangle([L * SS, (y - 5) * SS, (L + 40) * SS, (y + 5) * SS], fill=colour)
        else:
            dashed(d, [(L * SS, y * SS), ((L + 42) * SS, y * SS)], colour, 4 * SS, (12 if kind == "dash" else 4) * SS, 5 * SS)
        line(s, x=L + 56, step=30)
    y += 18
    line("Portar", 21, (255, 178, 96), "georgiab.ttf", 32)
    for letter, name, _x, _z, why in GATES:
        badge(d, (L + 10) * SS, y * SS, letter, (255, 90, 60))
        line(f"{name}: {why}", 15, x=L + 30, step=29)
    y += 18
    line("Quest-mål", 21, (255, 178, 96), "georgiab.ttf", 32)
    for q, s in (("6", "12 Ember Shard: tre glödande sprickfält"), ("7", "4 Watch Beacons, på varsin klippa"),
                 ("8", "3 Seal Fragments: tre ruiner"), ("9", "Warden's Lost Sigil, i skattkammaren")):
        badge(d, (L + 10) * SS, y * SS, q, (255, 150, 60))
        line(s, 15, x=L + 30, step=29)
    y += 18
    line("Landmärken", 21, (255, 178, 96), "georgiab.ttf", 32)
    for name, s in (("Fallen Colossus", "en jättelik Watcher av sten, fallen i havet"),
                    ("Hanging Stone", "en klippa som hänger i kedjor över broarna"),
                    ("Bell Tower", "knäckt klocktorn, toppen ligger över gatan"),
                    ("The Great Tower", "180 block upp till tronen, spirorna når 250")):
        line(name, 16, (255, 196, 150), "georgiab.ttf", 22)
        line(s, 15, step=30)
    y += 18
    length = sum(math.dist(a, b) for a, b in zip(PATH, PATH[1:]))
    line("Ön: ca 600 × 225 block", 16, step=26)
    line(f"Huvudvägen: ca {round(length, -1):.0f} block, sidovägar oräknade", 16, step=26)
    line("Ichor sänks till y 32 och världen höjs till 320", 16, step=26)
    # scale bar and north arrow
    d.line([(L * SS, (H - 70) * SS), ((L + 100 * S) * SS, (H - 70) * SS)], fill=(236, 212, 192), width=3 * SS)
    text(d, ((L + 50 * S) * SS, (H - 94) * SS), "100 block", font(15), anchor="mm")
    d.polygon([(940 * SS, 40 * SS), (926 * SS, 80 * SS), (940 * SS, 70 * SS), (954 * SS, 80 * SS)], fill=(255, 200, 150))
    text(d, (940 * SS, 98 * SS), "N", font(17, "georgiab.ttf"), anchor="mm")
    img.resize((W, H), Image.LANCZOS).save(OUT / "rift_map.png", optimize=True)
    return length


def side_view():
    rng = random.Random(96)
    W, H = 2360, 1190
    S = 3.2
    ox, sea = 190, 1040

    def P(z, h):
        return ((ox + z * S) * SS, (sea - h * S) * SS)

    # sky: dark above, burning at the horizon, smoke in bands
    img = Image.new("RGB", (W * SS, H * SS))
    d = ImageDraw.Draw(img)
    stops = [(0, (20, 2, 4)), (0.45, (74, 9, 6)), (0.72, (166, 40, 6)), (0.82, (250, 128, 22)), (1, (250, 128, 22))]
    for y in range(H * SS):
        t = min(1, y / (sea * SS))
        (a, ca), (b, cb) = next((p, q) for p, q in zip(stops, stops[1:]) if p[0] <= t <= q[0])
        k = (t - a) / (b - a)
        d.line([(0, y), (W * SS, y)], fill=tuple(int(m + (n - m) * k) for m, n in zip(ca, cb)))
    for _ in range(60):
        cx, cy, w = rng.uniform(0, W), rng.uniform(30, sea - 130), rng.uniform(160, 620)
        smoke = Image.new("L", img.size, 0)
        ImageDraw.Draw(smoke).ellipse([(cx - w / 2) * SS, (cy - w / 38) * SS, (cx + w / 2) * SS, (cy + w / 38) * SS], fill=rng.randint(60, 150))
        img.paste((18, 2, 4), (0, 0), smoke.filter(ImageFilter.GaussianBlur(11 * SS)))

    # the Eye, beyond and above the throne
    ex, ey = P(541, 268)   # straight over the Great Tower
    img = glow(img, lambda g: g.ellipse([ex - 150 * SS, ey - 62 * SS, ex + 150 * SS, ey + 62 * SS], fill=190), (255, 96, 8), 30)
    d = ImageDraw.Draw(img)

    def almond(wide, high, colour):
        top = [(ex + (i / 20 - 1) * wide * SS, ey - high * SS * (1 - (i / 20 - 1) ** 2) ** 0.85) for i in range(41)]
        d.polygon(top + [(x, 2 * ey - y) for x, y in reversed(top)], fill=colour)

    for wide, high, colour in ((112, 44, (196, 34, 0)), (88, 35, (255, 112, 8)), (52, 28, (255, 196, 60)), (24, 22, (255, 240, 180))):
        almond(wide, high, colour)
    d.polygon([(ex - 7 * SS, ey), (ex, ey - 38 * SS), (ex + 7 * SS, ey), (ex, ey + 38 * SS)], fill=(8, 0, 0))

    # far spires of the world beyond
    for _ in range(44):
        x, tall = rng.uniform(0, W), rng.uniform(20, 90)
        d.polygon([((x - tall / 9) * SS, sea * SS), (x * SS, (sea - tall) * SS), ((x + tall / 9) * SS, sea * SS)], fill=(92, 18, 8))

    def rock(profile, colour, edge=(110, 62, 50), wild=3.0):
        pts = jag([P(z, h) for z, h in profile], 11 * SS, wild * SS, rng, closed=False)
        d.polygon(pts, fill=colour)
        d.line(pts, fill=edge, width=2 * SS)

    def tower(z, base, top, wide, spire=14, colour=(20, 8, 13), windows=True):
        d.rectangle([P(z - wide / 2, top), P(z + wide / 2, base)], fill=colour, outline=(112, 50, 38), width=2 * SS)
        d.polygon([P(z - wide / 2 - 2, top), P(z, top + spire), P(z + wide / 2 + 2, top)], fill=colour, outline=(112, 50, 38))
        for side in (-1, 1):
            d.line([P(z + side * (wide / 2 + 3), top - 8), P(z + side * (wide / 2 + 4), top + spire * 0.65)], fill=colour, width=3 * SS)
        if windows:
            for _ in range(int((top - base) * wide / 90) + 2):
                wz, wh = rng.uniform(z - wide / 2 + 2, z + wide / 2 - 3), rng.uniform(base + 4, top - 5)
                d.rectangle([P(wz, wh + 3), P(wz + 1.2, wh)], fill=(255, 122, 24))

    # Fallen Colossus: its hand standing out of the sea beside the shore
    d.polygon([P(-32, -1), P(-27, 15), P(-17, 17), P(-13, -1)], fill=(74, 58, 58), outline=(20, 8, 8))
    for k, tall in enumerate((29, 34, 31, 25)):
        d.line([P(-27 + k * 3.4, 14), P(-31 + k * 4.4, tall)], fill=(74, 58, 58), width=8 * SS)

    # Ashen Shore
    rock([(-6, -2), (0, 3), (14, 5), (34, 6), (58, 8), (76, 9), (96, 12), (108, 14), (116, 13), (118, -2)], (38, 27, 29))
    for z in (8, 27, 44, 67, 82, 101):
        base = 4 + z / 12
        d.line([P(z, base), P(z + 1, base + 11)], fill=(10, 4, 4), width=3 * SS)
        for dz, dh, at in ((-5, 6, 6), (5, 7, 8), (-3, 4, 10), (4, 3, 11)):
            d.line([P(z + 0.6, base + at - 3), P(z + dz, base + at + dh - 3)], fill=(10, 4, 4), width=2 * SS)
    # Chain Bridges: sea stacks, wide stone arches between them
    stacks = [(123, 18), (139, 18), (158, 20), (170, 20), (189, 22), (207, 24)]
    for (z, h) in stacks:
        rock([(z - 7, -2), (z - 3, h * 0.45), (z - 6, h), (z + 6, h), (z + 3, h * 0.5), (z + 8, -2)], (32, 22, 26), wild=2)
    for (a, ha), (b, hb) in zip([(112, 14)] + stacks, stacks + [(216, 25)]):
        d.line([P(a, ha), P(b, hb)], fill=(122, 92, 82), width=6 * SS)
        if b - a > 14:
            mid, span = (a + b) / 2, (b - a) / 2 - 5
            d.arc([P(mid - span, min(ha, hb) - 3), P(mid + span, min(ha, hb) - 16)], 180, 360, fill=(122, 92, 82), width=4 * SS)
    # the Hanging Stone
    for z0, h0 in ((121, 22), (192, 25)):
        d.line([P(z0, h0), P(150, 62), P((z0 + 150) / 2, 80)], fill=(140, 108, 94), width=2 * SS, joint="curve")
    for z0 in (139, 162):
        d.line([P(z0, 20), P(151, 56)], fill=(140, 108, 94), width=2 * SS)
    rock([(138, 58), (142, 70), (151, 66), (158, 72), (165, 59), (156, 46), (151, 36), (146, 49), (138, 58)], (50, 32, 34), (190, 100, 60), 2)

    # Outer Ward: three terraces with ruins and the broken bell tower
    rock([(214, -2), (216, 25), (252, 27), (254, 33), (288, 35), (290, 40), (345, 42), (350, 38), (351, -2)], (36, 24, 28))
    for z in range(219, 343, 8):
        base = 25 if z < 252 else 33 if z < 289 else 40
        tall, wide = rng.uniform(7, 19), rng.uniform(5, 8)
        d.polygon([P(z, base), P(z, base + tall), P(z + wide * 0.35, base + tall * rng.uniform(0.7, 1.1)),
                   P(z + wide * 0.6, base + tall * rng.uniform(0.45, 0.8)), P(z + wide, base + tall * rng.uniform(0.55, 0.9)),
                   P(z + wide, base)], fill=(48, 28, 30), outline=(104, 62, 52))
        if rng.random() < 0.5:
            d.rectangle([P(z + wide * 0.3, base + 6), P(z + wide * 0.5, base + 3)], fill=(255, 112, 20))
    for z, base in ((251, 27), (288, 35)):
        d.rectangle([P(z, base + 13), P(z + 4, base)], fill=(24, 12, 14), outline=(130, 90, 80))
    d.polygon([P(316, 40), P(316, 82), P(319, 76), P(322, 88), P(325, 79), P(328, 83), P(328, 40)], fill=(26, 12, 16), outline=(160, 104, 84))
    d.rectangle([P(319, 71), P(325, 62)], fill=(255, 128, 28))
    d.polygon([P(292, 52), P(298, 62), P(312, 56), P(305, 46)], fill=(38, 22, 24), outline=(130, 84, 70))  # its fallen top

    # the causeway over the chasm
    d.line([P(347, 41), P(374, 47)], fill=(130, 96, 84), width=6 * SS)
    d.arc([P(350, 40), P(372, 12)], 180, 360, fill=(130, 96, 84), width=5 * SS)
    # The Black Keep on its crag: bailey, inner ward on higher rock, and the Great Tower
    rock([(372, -2), (378, 30), (372, 46), (382, 60), (446, 64), (458, 82), (470, 93), (540, 96), (600, 92), (592, 54), (610, -2)],
         (24, 15, 20), wild=5)
    far = (34, 12, 17)   # what stands further off, seen between
    for z, top, wide in ((424, 132, 10), (448, 152, 9), (476, 168, 11), (502, 200, 8), (596, 190, 9), (606, 140, 10)):
        tower(z, 62, top, wide, 24, far, False)
    tower(384, 60, 112, 10, 22)   # the gatehouse
    tower(397, 62, 104, 9, 18)
    d.rectangle([P(386, 90), P(416, 62)], fill=(22, 10, 15), outline=(112, 50, 38), width=2 * SS)   # curtain wall
    tower(408, 62, 138, 13, 30)
    # the great hall, its roof and tall windows
    d.polygon([P(415, 64), P(415, 106), P(437, 136), P(459, 106), P(459, 64)], fill=(27, 12, 17), outline=(112, 50, 38))
    for z in (420, 427, 434, 441, 448):
        d.rectangle([P(z, 98), P(z + 3, 74)], fill=(255, 118, 22))
        d.polygon([P(z, 98), P(z + 1.5, 103), P(z + 3, 98)], fill=(255, 118, 22))
    d.ellipse([P(433, 120), P(441, 112)], fill=(255, 150, 30), outline=(20, 6, 6), width=2 * SS)
    tower(466, 90, 162, 14, 34)
    tower(494, 94, 194, 15, 38)   # East Tower
    tower(594, 92, 168, 13, 34)
    tower(580, 92, 206, 10, 32)
    # the Great Tower: stepped, tapering, held by buttresses
    for side, foot, head in ((-1, 494, 520), (1, 590, 562)):
        for h0, h1, step in ((96, 138, 0), (96, 164, 6)):
            d.line([P(foot - side * step, h0), P(head - side * step * 0.3, h1)], fill=(22, 9, 13), width=6 * SS)
    d.polygon([P(506, 95), P(513, 130), P(509, 131), P(518, 160), P(515, 161), P(521, 180), P(561, 180), P(567, 161), P(564, 160),
               P(573, 131), P(569, 130), P(576, 95)], fill=(17, 6, 11), outline=(150, 68, 46))
    for z in (524, 532, 540, 548, 556):
        d.line([P(z, 97), P(540 + (z - 540) * 0.72, 176)], fill=(52, 20, 20), width=2 * SS)
    for _ in range(34):
        wz, wh = rng.uniform(521, 558), rng.uniform(100, 170)
        d.rectangle([P(wz, wh + 5), P(wz + 1.4, wh)], fill=(255, 130, 28))
    d.polygon([P(532, 96), P(532, 118), P(540, 128), P(548, 118), P(548, 96)], fill=(255, 104, 14), outline=(20, 6, 6))
    # the High Bridge between the East Tower and the Great Tower
    d.line([P(500, 126), P(518, 127)], fill=(130, 96, 84), width=7 * SS)
    d.arc([P(499, 124), P(518, 102)], 180, 360, fill=(130, 96, 84), width=4 * SS)
    d.rectangle([P(506, 182), P(576, 177)], fill=(40, 18, 20), outline=(220, 130, 70), width=2 * SS)
    for z, tall in ((509, 68), (521, 46), (561, 46), (573, 68)):   # the crown of horns round the arena
        d.polygon([P(z - 3, 182), P(z + (541 - z) * 0.18, 182 + tall), P(z + 3, 182)], fill=(16, 6, 10), outline=(150, 68, 46))

    # the way as you walk it
    way = [P(z, h) for _x, z, h in PATH]
    img = glow(img, lambda g: g.line(way, fill=255, width=5 * SS), (160, 100, 20), 4)
    d = ImageDraw.Draw(img)
    dashed(d, way, (255, 220, 130), 3 * SS, 10 * SS, 5 * SS)

    # the Ichor, and mist over it
    d.rectangle([0, sea * SS, W * SS, H * SS], fill=(58, 3, 6))
    d.line([(0, sea * SS), (W * SS, sea * SS)], fill=(220, 60, 14), width=3 * SS)
    for _ in range(300):
        x, y = rng.uniform(0, W), rng.uniform(sea + 5, sea + 60)
        d.line([(x * SS, y * SS), ((x + rng.uniform(6, 34)) * SS, y * SS)], fill=(rng.randint(90, 150), 12, 8), width=SS)
    mist = Image.new("L", img.size, 0)
    for _ in range(70):
        x, y = rng.uniform(0, W), sea + rng.uniform(-14, 6)
        w = rng.uniform(60, 220)
        ImageDraw.Draw(mist).ellipse([(x - w / 2) * SS, (y - 7) * SS, (x + w / 2) * SS, (y + 7) * SS], fill=rng.randint(40, 110))
    img.paste((190, 52, 20), (0, 0), mist.filter(ImageFilter.GaussianBlur(8 * SS)))
    d = ImageDraw.Draw(img)

    # a height ruler, the zones along the foot, gates, and how far a player really sees
    dashed(d, [P(2, 288), P(668, 288)], (200, 190, 255), SS, 8 * SS, 8 * SS)
    text(d, P(250, 281), "världens tak: 288 block över Ichor (i dag 160)", font(15), (214, 208, 255))
    for h in range(0, 281, 40):
        y = P(0, h)[1]
        d.line([(62 * SS, y), (76 * SS, y)], fill=(240, 214, 190), width=2 * SS)
        text(d, (54 * SS, y), str(h), font(14), anchor="rm")
    d.line([(76 * SS, P(0, 0)[1]), (76 * SS, P(0, 280)[1])], fill=(240, 214, 190), width=2 * SS)
    text(d, (24 * SS, (sea - 280 * S - 28) * SS), "block över Ichor", font(14))
    for name, z0, z1 in ZONES:
        for z in (z0, z1):
            d.line([P(z, -17), P(z, -27)], fill=(240, 190, 150), width=2 * SS)
        d.line([P(z0 + 1, -22), P(z1 - 1, -22)], fill=(150, 76, 50), width=2 * SS)
        narrow = z1 - z0 < 70
        text(d, P((z0 + z1) / 2 + (6 if narrow else 0), -33 if narrow else -22), name, font(18, "georgiab.ttf"), (255, 178, 96), "mm")
    for letter, _name, _x, z, _why in GATES:
        h = GATE_HEIGHT[letter]
        d.line([P(z, h), P(z, h + 15)], fill=(255, 90, 60), width=3 * SS)
        badge(d, *P(z, h + 18), letter, (255, 90, 60))
    star(d, *P(14, 11), r=12)
    for label, z, h, tz, th in (("Fallen Colossus", -24, 36, -30, 56), ("Hanging Stone", 151, 74, 118, 98),
                                ("Bell Tower", 322, 90, 288, 112), ("Throne of the Eye", 522, 182, 400, 214),
                                ("Great Hall", 424, 134, 352, 152), ("High Bridge", 509, 127, 618, 66)):
        d.line([P(z, h), P(tz + 18, th - 4)], fill=(255, 196, 150), width=SS)
        text(d, P(tz, th), label, font(17, "georgiai.ttf"), (255, 212, 170))
    # eye line from the shore to the throne, and the render distance
    dashed(d, [P(14, 12), P(522, 183)], (255, 240, 200), SS, 3 * SS, 7 * SS)
    y = (sea - 250 * S) * SS
    d.line([(P(14, 0)[0], y), (P(206, 0)[0], y)], fill=(160, 230, 255), width=3 * SS)
    for z in (14, 206):
        d.line([(P(z, 0)[0], y - 8 * SS), (P(z, 0)[0], y + 8 * SS)], fill=(160, 230, 255), width=3 * SS)
    text(d, (P(14, 0)[0], y - 22 * SS), "så långt riktiga block syns vid 12 chunks (192 block)", font(15), (190, 238, 255))
    text(d, (P(14, 0)[0], y + 22 * SS), "borgen syns härifrån som en målad siluett som blir riktig när man närmar sig", font(15), (190, 238, 255))
    text(d, (W / 2 * SS, 44 * SS), "The Rift — sidovy från väster (förslag, skala 1:1 i höjd och längd)", font(30, "georgiab.ttf"), (255, 184, 100), "mm")
    img.resize((W, H), Image.LANCZOS).save(OUT / "rift_side.png", optimize=True)


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    print("path", round(the_map()))
    side_view()
