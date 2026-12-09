"""Top view of the Capital (#24), drawn to scale. All coordinates are blocks, x east, y south, origin at the city centre.
Proposal 2 (approved 2026-12-04). Writes docs/concept/capital_map_v2.png, and the plan the game builds from:
src/main/resources/data/mechanical/capital/plan.json (wall, gates, landmarks, names) and plan.png, one pixel a block,
R = ground level over the river (255 outside the wall), G = kind of ground, B = district. Run from the repo root."""
import math, random, json
from PIL import Image, ImageDraw, ImageFont, ImageChops, ImageFilter

X0, Y0, X1, Y1 = -980, -820, 980, 820   # mapped area in blocks
S = 2                                   # pixels per block
PANEL = 760                             # legend width in pixels
W, H = (X1 - X0) * S, (Y1 - Y0) * S
rnd = random.Random(24)

def p(x, y): return ((x - X0) * S, (y - Y0) * S)
def pts(l): return [p(*q) for q in l]
def font(n, b=False, i=False):
    return ImageFont.truetype("C:/Windows/Fonts/georgia%s.ttf" % ("b" if b else "i" if i else ""), n)

def spline(ctrl, n=24, closed=False):
    c = ctrl[:]
    c = [c[-1]] + c + c[:2] if closed else [c[0]] + c + [c[-1]]
    out = []
    for i in range(1, len(c) - 2):
        a, b, d, e = c[i - 1], c[i], c[i + 1], c[i + 2]
        for k in range(n):
            t = k / n
            out.append(tuple(0.5 * (2 * b[j] + (d[j] - a[j]) * t + (2 * a[j] - 5 * b[j] + 4 * d[j] - e[j]) * t * t
                                    + (3 * b[j] - a[j] - 3 * d[j] + e[j]) * t ** 3) for j in (0, 1)))
    if not closed: out.append(ctrl[-1])
    return out

img = Image.new("RGB", (W, H), (122, 146, 82))
d = ImageDraw.Draw(img)

# the plan layers, drawn alongside the picture (same coordinates, 2 px a block) and halved on export
KINDS = ["outside", "ground", "water", "quay", "street", "square", "green", "building", "pier", "bridge", "main_street"]
K = {n: i for i, n in enumerate(KINDS)}
DISTRICTS = ["outside", "common", "castle", "noble", "scholar", "craft", "east", "harbour", "slum", "magic"]
LEV, KND, DST = (Image.new("L", (W, H), v) for v in (255, 0, 0))
kd = ImageDraw.Draw(KND)
KIND_ON = True   # off while the ordinary houses (only a picture of density) are drawn

# ---------------------------------------------------------------- biomes around
def blob(poly, col):
    d.polygon(pts(spline(poly, 14, True)), fill=col)

BIOMES = [  # colour, tree colour, trees per 10 000 m2, polygon (each reaches in under the city, so it meets the wall)
    ((88, 122, 62), (52, 92, 40), 26, [(0, 0), (-720, 110), (-980, 120), (-980, 820), (-190, 820), (-230, 660)]),
    ((146, 164, 90), (96, 128, 58), 3, [(0, 0), (-230, 660), (-190, 820), (500, 820), (460, 600)]),
    ((104, 124, 100), (80, 108, 86), 7, [(0, 0), (460, 600), (500, 820), (980, 820), (980, 320), (700, 360)]),
    ((172, 178, 122), (130, 146, 90), 2, [(0, 0), (700, 360), (980, 320), (980, -360), (690, -300)]),
    ((70, 100, 78), (36, 70, 52), 24, [(0, 0), (690, -300), (980, -360), (980, -820), (360, -820), (350, -620)]),
    ((124, 128, 126), (70, 92, 70), 6, [(0, 0), (350, -620), (360, -820), (-470, -820), (-420, -620)]),
    ((140, 150, 104), (60, 96, 58), 10, [(0, 0), (-420, -620), (-470, -820), (-980, -820), (-980, 120), (-720, 110)]),
]
# corners on the map edge are pushed far outside, so no gap shows along the border
BIOMES = [(*b[:3], [(x * 1.4 if abs(x) >= X1 else x, y * 1.4 if abs(y) >= Y1 else y) for x, y in b[3]]) for b in BIOMES]
for col, _, _, poly in BIOMES: blob(poly, col)

# ---------------------------------------------------------------- wall = biome border
WALL = [(-560, -380), (-430, -560), (-200, -600), (40, -572), (150, -540), (250, -552), (330, -540), (470, -450), (560, -280),
        (540, -80), (590, 110), (550, 300), (485, 440), (390, 510), (230, 542), (10, 562), (-200, 528), (-400, 482), (-540, 330),
        (-580, 110), (-530, -130)]
wmask = Image.new("L", (W, H), 0)
ImageDraw.Draw(wmask).polygon(pts(WALL), fill=255)

# trees outside
for col, tree, dens, poly in BIOMES:
    m = Image.new("L", (W, H), 0)
    ImageDraw.Draw(m).polygon(pts(spline(poly, 14, True)), fill=255)
    for _ in range(int(dens * (X1 - X0) * (Y1 - Y0) / 10000 / 3)):
        x, y = rnd.uniform(X0, X1), rnd.uniform(Y0, Y1)
        px, py = p(x, y)
        if px < W and py < H and m.getpixel((int(px), int(py))) and not wmask.getpixel((int(px), int(py))):
            r = rnd.uniform(3, 6) * S
            d.ellipse([px - r + 3, py - r + 4, px + r + 3, py + r + 4], fill=tuple(int(v * .7) for v in col))
            d.ellipse([px - r, py - r, px + r, py + r], fill=tuple(max(0, v + rnd.randint(-9, 9)) for v in tree))

# fields outside the gates
for cx, cy in [(-330, 600), (-410, 575), (290, 640), (200, 720), (-680, 40), (-670, 190), (-680, -80), (-290, 690), (690, 190), (-390, 670)]:
    a = rnd.uniform(-.3, .3); w, h = rnd.uniform(52, 72), rnd.uniform(34, 52)
    q = [(cx + dx * math.cos(a) - dy * math.sin(a), cy + dx * math.sin(a) + dy * math.cos(a))
         for dx, dy in [(-w / 2, -h / 2), (w / 2, -h / 2), (w / 2, h / 2), (-w / 2, h / 2)]]
    d.polygon(pts(q), fill=rnd.choice([(188, 168, 90), (150, 130, 84), (166, 176, 88)]), outline=(94, 78, 52))
    for k in range(1, 8):
        t = k / 8
        d.line(pts([(q[0][0] + (q[3][0] - q[0][0]) * t, q[0][1] + (q[3][1] - q[0][1]) * t),
                    (q[1][0] + (q[2][0] - q[1][0]) * t, q[1][1] + (q[2][1] - q[1][1]) * t)]), fill=(112, 100, 60))

# ---------------------------------------------------------------- ground levels inside
d.polygon(pts(WALL), fill=(176, 160, 128))
for layer, v in ((LEV, 0), (KND, K["ground"]), (DST, 1)): ImageDraw.Draw(layer).polygon(pts(WALL), fill=v)
def ring(x, y, rx, ry): return [(x + rx * math.cos(k / 24 * 2 * math.pi), y + ry * math.sin(k / 24 * 2 * math.pi)) for k in range(24)]
CASTLE = [(-420, -300), (-402, -498), (-292, -548), (-122, -542), (-52, -468), (-56, -308), (-122, -244), (-262, -244), (-372, -260)]
INNER = [(-352, -380), (-345, -500), (-272, -524), (-160, -520), (-112, -466), (-116, -378), (-170, -362), (-290, -362)]
LEVELS = [  # height above river, colour, terrace polygon (clipped to the wall); no street runs along an edge, each crosses it
    (6, (186, 171, 138), [(-620, -640), (620, -640), (620, -40), (320, 110), (80, 200), (-150, 330), (-400, 440), (-620, 340)]),
    (14, (198, 184, 152), [(-620, -640), (230, -640), (240, -300), (130, -70), (-40, 40), (-230, 150), (-620, 150)]),
    # its east edge runs straight down x 121/122 past the cathedral (the terrace wall under its east transept gable)
    (24, (211, 199, 170), [(-620, -640), (121.5, -640), (121.5, -350), (110, -330), (-40, -140), (-300, -80), (-620, -90)]),
    (30, (190, 178, 190), ring(-470, 8, 88, 82)),
    (36, (220, 210, 188), CASTLE),
    (46, (232, 224, 204), INNER),
]
for h, col, poly in LEVELS:
    m = Image.new("L", (W, H), 0)
    ImageDraw.Draw(m).polygon(pts(poly), fill=255)
    m = ImageChops.multiply(m, wmask)
    edge = ImageChops.subtract(m.filter(ImageFilter.MaxFilter(17)), m)
    img.paste((112, 96, 74), (0, 0), ImageChops.multiply(edge, wmask))
    img.paste(col, (0, 0), m)
    LEV.paste(h, (0, 0), m)

# ---------------------------------------------------------------- river
RIVER = [(230, -820), (265, -700), (182, -610), (200, -540), (250, -430), (246, -300), (192, -170), (172, -40),
         (196, 90), (262, 200), (322, 310), (385, 420), (480, 510), (525, 640), (500, 820)]
river = spline(RIVER, 30)
BASIN = spline([(150, 130), (270, 112), (400, 160), (472, 255), (440, 345), (350, 372), (255, 315), (180, 225)], 16, True)

def stroke(line, width, col, draw=None):
    dr = draw or d
    r = width * S / 2
    dr.line(pts(line), fill=col, width=int(width * S), joint="curve")
    for q in line:
        a, b = p(*q); dr.ellipse([a - r, b - r, a + r, b + r], fill=col)

stroke(river, 58, (112, 96, 74))
d.polygon(pts(BASIN), fill=(62, 108, 148), outline=(112, 96, 74), width=10)
stroke(river, 46, (62, 108, 148))
d.polygon(pts(BASIN), fill=(62, 108, 148))
stroke(river, 22, (76, 124, 164))
stroke(river, 58, K["quay"], kd); kd.polygon(pts(BASIN), fill=K["quay"], outline=K["quay"], width=10)
stroke(river, 46, K["water"], kd); kd.polygon(pts(BASIN), fill=K["water"])
RIVW = KND.point(lambda v: 255 if v == K["water"] else 0)                         # the river's water, before streets cross it
RIVQ = KND.point(lambda v: 255 if v in (K["water"], K["quay"]) else 0)           # and its quays

# the harbour's quay terrace, 4 over the river round the basin, where the land was at the river's level (the north-west
# shore is on the +6 terrace already); the water, the piers and the river's own quays stay down. Its edge keeps a house row
# off the streets round it (houses at +0 face them, their backs to the quay wall) and is crossed square by the east street,
# the street south-east and two ramps (below), so the ways up are laid there.
QUAY_LEVEL = 4
TERRACE = [(40, 180), (75, 305), (160, 322), (230, 362), (295, 390), (330, 393), (345, 380), (420, 372), (430, 335), (497, 373),
           (530, 385), (600, 300), (600, 150), (520, 133), (470, 122), (410, 94), (370, 62), (200, 60)]
tm = Image.new("L", (W, H), 0)
ImageDraw.Draw(tm).polygon(pts(TERRACE), fill=255)
tm = ImageChops.multiply(ImageChops.multiply(tm, wmask), LEV.point(lambda v: 255 if v == 0 else 0))
tm = ImageChops.subtract(tm, RIVQ)
img.paste((182, 166, 134), (0, 0), tm)
LEV.paste(QUAY_LEVEL, (0, 0), tm)

occ = Image.new("L", (W, H), 0)          # where no ordinary house may stand
od = ImageDraw.Draw(occ)
stroke(river, 70, 255, od)
od.polygon(pts(BASIN), fill=255)
od.line(pts(BASIN + BASIN[:1]), fill=255, width=36)
od.line(pts(WALL + WALL[:1]), fill=255, width=34 * S)

# ---------------------------------------------------------------- streets
CROSSINGS = []   # where a street bridges the river: the river's middle there, the bridge's width
def crossing(x, y, w, r=34):
    """Two points r out on each bank, due east and west of the river's middle nearest (x, y): a street through them crosses on a
    straight east-west bridge w wide (square to the compass, so its parapets and arches are clean in blocks)."""
    cx, cy = min(river, key=lambda q: (q[0] - x) ** 2 + (q[1] - y) ** 2)
    CROSSINGS.append((cx, round(cy), w))
    return [(cx - r, round(cy)), (cx + r, round(cy))]

MAIN = []   # main streets (10 wide or more, from the gates to the square): fan setts in the game, drawn over the rest
ROADS = []
def road(ctrl, width):
    l = spline(ctrl, 20)
    ROADS.append((l, width))
    stroke(l, width + 3, (112, 100, 80)); stroke(l, width, (206, 190, 156)); stroke(l, width, K["street"], kd)
    stroke(l, width + 8, 255, od)
    if width >= 10: MAIN.append((l, width))

SQUARE = (-60, 130)
road([(10, 562), (0, 440), (-30, 300), (-60, 210), SQUARE], 17)
road([SQUARE, (-110, 40), (-190, -35)], 17)
for c, w in [
    ([(-580, 110), (-480, 128), (-340, 125), (-200, 140), SQUARE], 11),
    ([SQUARE, (40, 118), (120, 80), *crossing(185, 58, 15), (300, 42), (450, 80), (590, 110)], 11),
    ([(40, -572), (-15, -490), (-22, -310), (-80, -180), (-130, -80), (-190, -35)], 10),
    ([(-190, -35), (-60, -62), (60, -90), (130, -150), *crossing(192, -165, 12), (310, -185), (430, -150), (540, -80)], 8),
    ([(-22, -300), (80, -285), (180, -335), *crossing(248, -345, 12), (330, -410), (470, -450)], 8),
    ([(-190, -35), (-300, -72), (-400, -105), (-530, -130)], 8),
    ([(-400, -105), (-350, -20), (-368, 70), (-340, 125)], 8),
    ([(-30, 300), (-110, 345), (-250, 362), (-340, 385), (-470, 340), (-480, 240), (-480, 128)], 7),
    ([(-340, 385), (-230, 455), (0, 440)], 6),
    ([(-30, 300), (100, 325), (230, 385), (295, 412), *crossing(365, 415, 11), (440, 385), (500, 300)], 7),
    ([(430, -150), (425, -30), (450, 80), (495, 190), (500, 300), (550, 300)], 6),
    ([(350, 50), (352, 100), (355, 138)], 10),     # ramps up onto the harbour's quay: from the main street to the north-east quay
    ([(228, 384), (240, 350), (253, 320)], 10),    # and from the street south-west to the west quay
    ([(-480, -330), (-470, -220), (-400, -105)], 6)]:
    road(c, w)
# craft streets of the shop district
for y in (238, 300): road([(-360, y), (-250, y - 4), (-130, y), (-60, y - 40)], 7)
road([(-300, 130), (-300, 360)], 6)
for l, w in MAIN: stroke(l, w, K["main_street"], kd)   # ordinary streets cross them, never cut them

# roads outside the gates
for c in ([(10, 562), (30, 640), (-20, 730), (0, 820)], [(-580, 110), (-720, 140), (-850, 80), (-980, 110)],
          [(590, 110), (720, 140), (850, 80), (980, 120)], [(40, -572), (0, -660), (70, -740), (20, -820)]):
    stroke(spline(c), 11, (112, 96, 70)); stroke(spline(c), 8, (170, 148, 108))

# ---------------------------------------------------------------- landmarks
labels = []   # (x, y, number)
def rect(x, y, w, h, col, a=0, roof=True, reserve=6):
    c, s = math.cos(a), math.sin(a)
    f = lambda dx, dy: (x + dx * c - dy * s, y + dx * s + dy * c)
    q = [f(-w / 2, -h / 2), f(w / 2, -h / 2), f(w / 2, h / 2), f(-w / 2, h / 2)]
    d.polygon(pts([(u + 3, v + 3) for u, v in q]), fill=(96, 84, 66))
    d.polygon(pts(q), fill=col, outline=(52, 42, 34))
    if KIND_ON and reserve: kd.polygon(pts(q), fill=K["building"])
    if roof:
        l = (f(-w / 2, 0), f(w / 2, 0)) if w >= h else (f(0, -h / 2), f(0, h / 2))
        d.line(pts(l), fill=tuple(int(v * .6) for v in col), width=2)
    if reserve:
        od.polygon(pts([f(-w / 2 - reserve, -h / 2 - reserve), f(w / 2 + reserve, -h / 2 - reserve),
                        f(w / 2 + reserve, h / 2 + reserve), f(-w / 2 - reserve, h / 2 + reserve)]), fill=255)

def circle(x, y, r, col, line=(52, 42, 34), reserve=6):
    a, b = p(x, y); R = r * S
    d.ellipse([a - R, b - R, a + R, b + R], fill=col, outline=line, width=3)
    if KIND_ON and reserve:
        kd.ellipse([a - R, b - R, a + R, b + R], fill=K["green" if col == GREEN else "building" if line == (52, 42, 34) else "square"])
    if reserve:
        R += reserve * S; od.ellipse([a - R, b - R, a + R, b + R], fill=255)

def yard(poly, col, line=(80, 68, 52), width=5):
    d.polygon(pts(poly), fill=col); d.line(pts(poly + poly[:1]), fill=line, width=width, joint="curve")
    kd.polygon(pts(poly), fill=K["green" if col in (GREEN, (150, 168, 96), (116, 134, 90)) else "square"])
    od.polygon(pts(poly), fill=255); od.line(pts(poly + poly[:1]), fill=255, width=20)

def box(x, y, w, h): return [(x - w / 2, y - h / 2), (x + w / 2, y - h / 2), (x + w / 2, y + h / 2), (x - w / 2, y + h / 2)]

DARK, SLATE = (78, 76, 86), (104, 100, 112)
GREEN = (118, 146, 88)
def lab(x, y, n): labels.append((x, y, n))
def stalls(x, y, rx, ry, n):
    for k in range(n):
        t = k / n * 2 * math.pi
        rect(x + rx * math.cos(t), y + ry * math.sin(t), 10, 7, rnd.choice([(190, 70, 60), (70, 110, 170), (210, 170, 60), (90, 140, 90)]), t + 1.57, False, 0)

# castle: outer bailey, inner bailey on top, keep and throne hall, own gate
yard(CASTLE, (192, 187, 178), (54, 52, 62), 15)
d.line(pts(INNER + INNER[:1]), fill=(54, 52, 62), width=12, joint="curve"); d.polygon(pts(INNER), fill=(206, 202, 196), outline=(54, 52, 62))
rect(-232, -478, 140, 52, DARK); rect(-232, -492, 44, 78, SLATE)            # keep, throne hall
rect(-318, -438, 34, 100, DARK, .12); rect(-146, -438, 32, 96, DARK, -.14)  # wings
rect(-282, -386, 40, 18, SLATE); rect(-182, -386, 40, 18, SLATE)
circle(-232, -415, 20, GREEN); circle(-232, -415, 6, (110, 150, 180), reserve=0)
for q in [(-297, -504), (-167, -504), (-297, -452), (-167, -452), (-255, -533), (-209, -533)]: circle(*q, 11, SLATE)
for q in INNER: circle(*q, 11, DARK)
rect(-380, -420, 26, 96, SLATE, .08); rect(-378, -325, 42, 28, (110, 84, 56), .3)   # knights' hall, castle stables
rect(-84, -420, 28, 90, SLATE, -.12); rect(-92, -325, 38, 28, (110, 84, 56), -.4)
for x in (-315, -135):
    yard(box(x, -302, 84, 58), GREEN)
    for dx in range(-30, 31, 20):
        for dy in (-18, 0, 18): circle(x + dx, -302 + dy, 5, (74, 112, 54), (50, 80, 36), 0)
for q in CASTLE: circle(*q, 16, DARK)
for k in range(15):   # the long stair from the castle gate up to the inner bailey
    d.line(pts([(-210, -256 - k * 7), (-170, -256 - k * 7)]), fill=(138, 130, 116), width=5)
rect(-190, -362, 34, 18, (200, 180, 130), 0, False, 0)
rect(-190, -244, 44, 24, (200, 180, 130), 0, False, 0)
for x in (-220, -160): circle(x, -244, 17, DARK)
lab(-232, -480, 1); lab(-345, -355, 2); lab(-190, -244, 3)
# the parade street: straight, wide, statues and banners
yard([(-215, -232), (-165, -232), (-165, -35), (-215, -35)], (226, 216, 192), (112, 100, 80), 5)
# 50 wide: walks of flagstones by the houses, a green strip of lime trees, banner masts and lamps each side
# (CapitalParade), a carriageway of 16 down the middle (the user, 2026-12-06: narrower, with avenues)
kd.polygon(pts([(-215, -232), (-165, -232), (-165, -35), (-215, -35)]), fill=K["square"])
for x0, x1 in ((-207, -199), (-181, -173)):
    kd.polygon(pts([(x0, -226), (x1, -226), (x1, -44), (x0, -44)]), fill=K["green"])
kd.polygon(pts([(-198, -232), (-182, -232), (-182, -35), (-198, -35)]), fill=K["main_street"])
for x0, x1 in ((-207, -199), (-181, -173)):
    d.polygon(pts([(x0, -226), (x1, -226), (x1, -44), (x0, -44)]), fill=GREEN)
for k, y in enumerate(range(-218, -42, 22)):
    for x in (-206, -174):
        if k % 2: circle(x, y, 4.5, (236, 234, 226), (90, 86, 80), 0)
        else: rect(x, y, 5, 11, (170, 40, 44), 0, False, 0)
circle(-190, -35, 24, (226, 216, 192), (112, 100, 80)); circle(-190, -35, 9, (230, 190, 70), reserve=0)
lab(-190, -135, 4)
# main square
yard(spline([(-125, 96), (-60, 76), (6, 100), (12, 162), (-52, 190), (-122, 165)], 10, True), (216, 204, 174))
circle(-60, 132, 13, (90, 130, 168), reserve=0); circle(-60, 132, 4, (225, 220, 205), reserve=0); stalls(-60, 132, 48, 37, 16); lab(-60, 132, 5)
# shop district: covered market hall and craft streets
rect(-232, 182, 112, 54, (150, 76, 58)); rect(-232, 182, 124, 18, (196, 150, 96), 0, True, 0); lab(-232, 182, 6)
for y, col in [(224, (96, 96, 110)), (252, (190, 140, 82)), (286, (176, 112, 70)), (315, (150, 80, 60))]:
    for x in range(-356, -118, 17):
        if abs(x + 300) > 12: rect(x, y + (x % 3), 14, rnd.randint(15, 19), col, 0, True, 1)
lab(-330, 269, 7)
rect(-138, 62, 40, 26, (206, 196, 160)); lab(-138, 62, 8)
rect(-118, 190, 40, 36, (132, 96, 70)); lab(-118, 190, 9)
# melee guild
yard(box(-295, 40, 128, 104), (196, 170, 122)); rect(-295, 3, 114, 28, (140, 70, 58)); rect(-345, 52, 22, 56, (140, 70, 58))
for q in [(-308, 55), (-270, 72), (-252, 38)]: circle(*q, 12, (214, 190, 142), (120, 80, 50), 0)
lab(-295, 3, 12)
# archery guild
yard([(460, -62), (520, -66), (562, 62), (482, 68)], (150, 168, 96))
for k in range(4):
    x = 473 + k * 17
    d.line(pts([(x, -45), (x + 22, 45)]), fill=(120, 138, 76), width=2)
    for rr, c in ((5, (240, 240, 230)), (3, (180, 50, 40)), (1, (240, 200, 60))): circle(x, -45, rr, c, c, 0)
rect(520, 55, 60, 15, (86, 108, 62)); lab(512, 5, 13)
# magic guild on its own hill
for rr, c in ((66, (158, 144, 178)), (46, (136, 120, 168))): circle(-470, 8, rr, c, (86, 66, 120))
for k in range(5):
    a = -math.pi / 2 + k * 4 * math.pi / 5; b = a + 4 * math.pi / 5
    d.line([p(-470 + 56 * math.cos(a), 8 + 56 * math.sin(a)), p(-470 + 56 * math.cos(b), 8 + 56 * math.sin(b))], fill=(206, 188, 248), width=4)
circle(-470, 8, 25, (96, 70, 150), reserve=0); circle(-470, 8, 11, (190, 160, 250), reserve=0)
for k in range(5):
    a = -math.pi / 2 + k * 2 * math.pi / 5; circle(-470 + 56 * math.cos(a), 8 + 56 * math.sin(a), 9, (96, 70, 150), reserve=0)
road([(-410, 20), (-352, 20)], 6); lab(-470, 8, 14)
# cathedral and churchyard
# (CapitalCathedral's footprint: nave and choir, transept, chevet with its ring of chapels, the two towers; the lower graveyard)
circle(60.5, -500, 36.5, (196, 190, 182)); rect(60.5, -529.5, 11, 26, (196, 190, 182))
rect(60.5, -425.5, 61, 149, (212, 206, 196)); rect(60.5, -455.5, 121, 45, (212, 206, 196))
rect(60.5, -339.5, 23, 23, (212, 206, 196)); rect(36.5, -338.5, 25, 25, (150, 146, 150)); rect(84.5, -338.5, 25, 25, (150, 146, 150))
yard(box(152.5, -426.5, 59, 147), (116, 134, 90))
for gx in range(130, 176, 9):
    for gy in range(-490, -362, 10): d.rectangle([*p(gx, gy), *p(gx + 3, gy + 5)], fill=(205, 205, 200))
lab(60, -380, 15)
# temple in its park
yard(spline([(300, -470), (420, -420), (498, -310), (470, -225), (370, -210), (292, -260), (292, -390)], 10, True), GREEN)
# (CapitalTemple's park: the gravel ways from the west and north gates, the earth paths, the pond's two lobes; CapitalTempleGrounds)
for c in ([(288, -345), (312, -344), (340, -337), (372, -331)], [(400, -433), (399, -405), (397, -380), (397, -355)]):
    stroke(c, 4, (206, 190, 156))
for c in ([(372, -331), (356, -316), (336, -292), (345, -263), (374, -249), (394, -247)], [(397, -282), (399, -268), (404, -258)],
          [(416, -246), (440, -257), (461, -284), (466, -315), (456, -346), (441, -372), (426, -393), (410, -408), (400, -414)],
          [(338, -369), (342, -380), (330, -391), (310, -389), (299, -372), (302, -353), (312, -344)]):
    stroke(c, 2, (170, 150, 112))
for q in ((308, -383, 336, -357), (342, -363, 358, -349)): d.ellipse([*p(q[0], q[1]), *p(q[2], q[3])], fill=(76, 124, 164), outline=(60, 80, 56), width=3)
d.line(pts([(334, -364), (343, -360)]), fill=(76, 124, 164), width=5 * S)
for _ in range(110):
    x, y = rnd.uniform(298, 490), rnd.uniform(-460, -218)
    if abs(x - 397) + abs(y + 330) > 55 and not (300 < x < 357 and -385 < y < -335):
        if wmask.getpixel(tuple(map(int, p(x, y)))) and img.getpixel(tuple(map(int, p(x, y)))) == GREEN: circle(x, y, rnd.uniform(4, 7), (74, 112, 54), (46, 74, 34), 0)
# (CapitalTempleShape: the circle's roof with the court open in its middle, the hall of offerings south, the spring house east; the keepers' lodge)
VERDIGRIS = (112, 168, 150)
rect(397, -293.5, 23, 26, VERDIGRIS); rect(430, -330, 17, 17, VERDIGRIS); rect(384, -393.5, 17, 14, VERDIGRIS)
circle(397, -330, 24.5, VERDIGRIS); circle(397, -330, 9.5, (86, 122, 70), (60, 80, 56), reserve=0); circle(397, -330, 5, (58, 92, 50), (46, 74, 34), reserve=0)
lab(397, -330, 16)
# the library in its walls (CapitalLibraryGrounds: the forecourt south, the side yards, the walled garden north; CapitalLibraryShape: the
# reading hall, the frontispiece, the two wings round the scholars' court, the stair turret)
yard(box(56.5, -167.5, 83, 77), (150, 168, 96)); yard(box(58, -218, 52, 22), (150, 168, 96))
d.rectangle([*p(22, -159), *p(89, -130)], fill=(214, 196, 150)); d.rectangle([*p(47, -130), *p(64, -124)], fill=(214, 196, 150))
d.rectangle([*p(41, -205), *p(70, -182)], fill=(200, 186, 150))
SLATE_GREEN = (104, 124, 114)
rect(55.5, -170.5, 67, 23, SLATE_GREEN); rect(55.5, -156.5, 19, 5, SLATE_GREEN); rect(34.5, -193.5, 13, 23, SLATE_GREEN); rect(76.5, -193.5, 13, 23, SLATE_GREEN)
circle(92.5, -162.5, 4.5, (120, 150, 132))
lab(55, -171, 17)
# arena
a, b = p(-425, 245)
for rx, ry, col in ((46, 62, (156, 140, 116)), (38, 52, (120, 104, 84)), (26, 38, (208, 180, 124))):
    d.ellipse([a - rx * S, b - ry * S, a + rx * S, b + ry * S], fill=col, outline=(60, 48, 36), width=3)
od.ellipse([a - 54 * S, b - 70 * S, a + 54 * S, b + 70 * S], fill=255); lab(-425, 245, 18)
kd.ellipse([a - 46 * S, b - 62 * S, a + 46 * S, b + 62 * S], fill=K["building"]); kd.ellipse([a - 26 * S, b - 38 * S, a + 26 * S, b + 38 * S], fill=K["square"])
# eastern crafts market
yard(spline([(285, -75), (345, -95), (392, -58), (365, -10), (295, -18)], 10, True), (216, 204, 174)); stalls(338, -52, 32, 24, 10); lab(338, -52, 19)
# inns, barracks, prison, stables
for x, y in [(52, 245), (-70, 415), (-524, 232), (452, -105)]: rect(x, y, 36, 26, (122, 74, 52)); lab(x, y, 20)
yard(box(88, 482, 92, 52), (178, 164, 134)); rect(88, 468, 82, 19, DARK); lab(88, 492, 21)
yard(box(-125, 484, 82, 52), (150, 142, 132), (46, 44, 50), 10); rect(-125, 484, 52, 28, (70, 68, 76))
for q in [(-166, 458), (-84, 458), (-166, 510), (-84, 510)]: circle(*q, 7, DARK, reserve=0)
lab(-125, 484, 22)
yard(box(-515, 172, 54, 44), (170, 148, 104)); rect(-515, 160, 46, 16, (110, 84, 56)); lab(-515, 181, 23)
# small squares with wells
for x, y in [(-455, -170), (-300, -160), (55, -115), (-430, 405), (-170, 405), (300, -125), (470, 235), (90, 235), (390, -480), (-60, -150)]:
    circle(x, y, 15, (214, 202, 172), (112, 100, 80), 4); circle(x, y, 4.5, (80, 120, 160), (60, 50, 40), 0)
    kd.ellipse([*p(x - 4.5, y - 4.5), *p(x + 4.5, y + 4.5)], fill=K["building"])
# harbour: warehouses, quays, piers, cranes, boats, travel dock
for x, y, a in [(140, 290, .8), (178, 325, .7), (118, 245, 1.0), (495, 235, 1.3), (480, 160, .9), (265, 375, .3), (205, 355, .5), (300, 130, -.1), (420, 115, .4)]:
    rect(x, y, 42, 22, (112, 86, 62), a)
WOOD = (140, 104, 66)
def boat(x, y, a, L=26):
    c, s = math.cos(a), math.sin(a)
    f = lambda u, v: (x + u * c - v * s, y + u * s + v * c)
    d.polygon(pts([f(-L / 2, -4), f(L / 4, -5), f(L / 2, 0), f(L / 4, 5), f(-L / 2, 4)]), fill=(104, 70, 44), outline=(40, 28, 18))
    d.line(pts([f(0, -7), f(0, 7)]), fill=(236, 230, 214), width=5)
for x0, y0, x1, y1 in [(466, 250, 398, 243), (456, 305, 392, 288), (410, 355, 368, 318), (392, 160, 366, 205), (282, 122, 285, 160), (190, 240, 235, 232), (232, 295, 268, 262)]:
    d.line(pts([(x0, y0), (x1, y1)]), fill=WOOD, width=7 * S); kd.line(pts([(x0, y0), (x1, y1)]), fill=K["pier"], width=7 * S)
    boat((x0 + x1) / 2 + 8, (y0 + y1) / 2 + 16, math.atan2(y1 - y0, x1 - x0))
boat(335, 215, 1.1, 48); boat(222, -230, 1.7, 22); boat(505, 590, 1.1, 24); boat(345, 262, .9, 34)
for x, y in [(476, 278), (200, 262), (428, 160)]: circle(x, y, 6, (70, 52, 36), reserve=3)
lab(285, 295, 10); lab(455, 278, 11)
# forecourt outside the King's Gate
for x, y in [(-130, 640), (110, 625)]: yard(spline([(x - 70, y - 25), (x, y - 42), (x + 70, y - 22), (x + 60, y + 35), (x - 55, y + 38)], 8, True), (170, 150, 112))
for x, y in [(-170, 635), (-145, 622), (-120, 660), (-175, 662), (-95, 630), (75, 610), (100, 645), (150, 615)]:
    d.polygon(pts([(x - 9, y + 7), (x, y - 9), (x + 9, y + 7)]), fill=rnd.choice([(198, 180, 140), (170, 80, 64), (96, 118, 150)]), outline=(60, 44, 30))
for x, y, w in [(-80, 668, 28), (125, 660, 34), (65, 650, 20)]: rect(x, y, w, 18, (122, 88, 66), .15)
stalls(-122, 640, 24, 16, 6); lab(-122, 640, 26)

# bridges (stone arches): wherever a street crosses the river (crossing()), a straight east-west deck over the water, a little
# wider than the street; the street's own curve over the water is river again
bm = Image.new("L", (W, H), 0)
for cx, cy, w in CROSSINGS:
    poly = [(cx - 60, cy - w / 2), (cx + 60, cy - w / 2), (cx + 60, cy + w / 2), (cx - 60, cy + w / 2)]
    ImageDraw.Draw(bm).polygon(pts(poly), fill=255)
    for t in (-12, 0, 12): circle(cx + t, cy, 3, (130, 124, 114), reserve=0)
d.bitmap((0, 0), ImageChops.multiply(bm, RIVW), fill=(168, 162, 150))
wet_street = ImageChops.multiply(RIVW, KND.point(lambda v: 255 if v in (K["street"], K["main_street"]) else 0))
KND.paste(K["water"], (0, 0), wet_street)
KND.paste(K["bridge"], (0, 0), ImageChops.multiply(bm, RIVW))
print("bridges", CROSSINGS)

# ---------------------------------------------------------------- ordinary houses per quarter
def inpoly(x, y, poly):
    n = False
    for (ax, ay), (bx, by) in zip(poly, poly[1:] + poly[:1]):
        if (ay > y) != (by > y) and x < (bx - ax) * (y - ay) / (by - ay) + ax: n = not n
    return n

def free(x, y, w, h):
    q = (*map(int, p(x - w / 2, y - h / 2)), *map(int, p(x + w / 2, y + h / 2)))
    return occ.crop(q).getbbox() is None and wmask.crop(q).getextrema()[0] == 255

NOBLE = [(-600, -380), (-430, -570), (-420, -290), (-370, -240), (-225, -225), (-225, -85), (-560, -95)]
SCHOLAR = [(-45, -560), (150, -535), (215, -300), (150, -75), (-155, -70), (-150, -230), (-40, -300)]
CRAFT = [(205, -185), (560, -140), (575, 95), (220, 75)]
EAST = [(270, -540), (580, -290), (550, -160), (260, -190)]
HARBOUR = [(40, 175), (200, 75), (470, 110), (600, 140), (600, 390), (330, 420), (230, 420), (70, 320)]   # the whole basin's rim
SLUM = [(40, 340), (200, 380), (350, 470), (350, 530), (180, 545), (30, 540)]
QUARTERS = [  # polygon, count, size range, roof colours, spacing
    (NOBLE, 70, (20, 32), [(236, 232, 222), (222, 216, 204), (128, 146, 176)], 7),
    (SCHOLAR, 120, (13, 22), [(92, 100, 120), (108, 116, 132), (78, 84, 100), (176, 170, 160)], 4),
    (CRAFT, 120, (12, 20), [(92, 128, 110), (120, 142, 112), (150, 100, 66), (110, 82, 60)], 3),
    (EAST, 90, (12, 18), [(190, 150, 84), (170, 128, 70), (206, 170, 100)], 4),
    (HARBOUR, 60, (11, 18), [(104, 80, 58), (128, 98, 68), (90, 90, 96)], 2),
    (SLUM, 240, (7, 11), [(112, 92, 68), (96, 82, 62), (128, 104, 76), (84, 74, 60)], 1),
    (WALL, 900, (10, 18), [(168, 84, 60), (146, 70, 52), (186, 112, 72), (132, 76, 62)], 2),
]
KIND_ON = False
for poly, count, (lo, hi), cols, gap in QUARTERS:
    made = 0
    for _ in range(40000):
        if made >= count: break
        x, y = rnd.uniform(-585, 595), rnd.uniform(-605, 565)
        w, h = rnd.randint(lo, hi), rnd.randint(lo, hi)
        a = rnd.uniform(-.18, .18) + (.5 if x > 100 and y > 150 else -.2 if x < -250 else 0)
        r = math.hypot(w, h) * .88
        if inpoly(x, y, poly) and (poly is not WALL or not any(inpoly(x, y, q[0]) for q in QUARTERS[:-1])) and free(x, y, r + gap, r + gap):
            rect(x, y, w, h, rnd.choice(cols), a, True, 0)
            od.rectangle([*p(x - r / 2, y - r / 2), *p(x + r / 2, y + r / 2)], fill=255); made += 1
    print("houses", made)
# gardens in the leftover space
for _ in range(2600):
    x, y = rnd.uniform(-580, 590), rnd.uniform(-600, 560)
    if free(x, y, 10, 10): circle(x, y, rnd.uniform(2.5, 4.5), (88, 124, 62), (58, 88, 42), 2)
lab(-505, -250, 24); lab(125, 420, 25)

# ---------------------------------------------------------------- underground (dashed)
def dashed(line, col, w=5, on=10, off=8):
    l = pts(spline(line, 60)); acc = 0
    for a, b in zip(l, l[1:]):
        seg = math.dist(a, b)
        if acc % (on + off) < on: d.line([a, b], fill=col, width=w)
        acc += seg
SEW = (66, 30, 92)
dashed([(-190, -300), (-110, -180), (-20, -60), (80, 10), (170, 35)], SEW)
dashed([(-230, 215), (-120, 260), (20, 330), (150, 360), (330, 345)], SEW)
dashed([(60, -350), (90, -270), (150, -220), (205, -225)], SEW)
for q, n in [((60, -295), 27), ((80, 348), 28), ((208, -225), 29), ((166, 34), 29)]: lab(*q, n)

# ---------------------------------------------------------------- wall, towers, gates, water gates
def wall_run(a, b):
    d.line(pts([a, b]), fill=(46, 44, 50), width=11 * S); d.line(pts([a, b]), fill=(126, 122, 126), width=7 * S)
    d.line(pts([a, b]), fill=(168, 164, 166), width=2 * S)
WATER = [((150, -540), (250, -552)), ((485, 440), (390, 510))]
towers = []
for a, b in zip(WALL, WALL[1:] + WALL[:1]):
    if (a, b) in WATER: continue
    wall_run(a, b); towers.append(a)
    for k in range(1, int(math.dist(a, b) // 90)):
        t = k / (math.dist(a, b) // 90); towers.append((a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t))
GATES = {"A": (10, 562), "B": (-580, 110), "C": (590, 110), "D": (40, -572)}
for t in towers:
    if all(math.dist(t, g) > 45 for g in GATES.values()) and all(t not in w for w in WATER): circle(*t, 12, (110, 106, 114), (36, 34, 40), 0)
for k, (x, y) in GATES.items():
    big = k == "A"; off = 22 if big else 17
    dx, dy = (off, 0) if k in "AD" else (0, off)
    rect(x, y, 30 if k in "AD" else 18, 18 if k in "AD" else 30, (200, 180, 130), 0, False, 0)
    for s in (-1, 1): circle(x + s * dx, y + s * dy, 17 if big else 14, (92, 88, 98), (28, 26, 32), 0)
for a, b in WATER:
    d.line(pts([a, b]), fill=(46, 44, 50), width=5 * S)
    for k in range(1, 12): circle(a[0] + (b[0] - a[0]) * k / 12, a[1] + (b[1] - a[1]) * k / 12, 1.6, (214, 208, 190), reserve=0)
    for q in (a, b): circle(*q, 16, (92, 88, 98), (28, 26, 32), 0)

# ---------------------------------------------------------------- text
def text(x, y, s, f, fill=(250, 244, 228), halo=(30, 24, 18), px=None):
    a = px or p(x, y)
    d.text(a, s, font=f, fill=fill, anchor="mm", stroke_width=4, stroke_fill=halo)
for x, y, n in labels:
    a, b = p(x, y)
    d.ellipse([a - 22, b - 22, a + 22, b + 22], fill=(244, 232, 200), outline=(40, 28, 16), width=4)
    d.text((a, b), str(n), font=font(23, True), fill=(40, 28, 16), anchor="mm")
for k, (x, y) in GATES.items():
    ox, oy = {"A": (-90, 24), "B": (-42, -52), "C": (44, -52), "D": (-80, -24)}[k]
    text(x + ox, y + oy, {"A": "A  Kungsporten", "B": "B  Västporten", "C": "C  Östporten", "D": "D  Norrporten"}[k], font(30, True))
text(305, -578, "Norra vattenporten", font(24, i=True)); text(530, 488, "Södra vattenporten", font(24, i=True))
for x, y, name, kind in [(-780, -470, "Pine Heath", ""), (-190, -720, "Slate Highlands", "floden kommer ur bergen"),
                         (690, -610, "Taiga", ""), (800, -40, "Chalk Downs", ""), (780, 600, "Willow Fen", "floden rinner vidare"),
                         (180, 765, "Hazel Meadow", ""), (-700, 540, "Deciduous Forest", "")]:
    text(x, y, name, font(48, i=True))
    if kind: text(x, y + 28, kind, font(26, i=True))
text(-100, 775, "Kungsvägen, söderut", font(26)); text(-840, 45, "mot städerna", font(26)); text(850, 45, "mot städerna", font(26))
text(-5, 700, "förgården, öppen för alla", font(28, i=True))
for y, s_ in [(212, "Skräddargatan"), (270, "Smedgatan"), (333, "Bagargatan")]: text(-200, y, s_, font(21, i=True))
for x, y, h in [(-135, -405, "+46"), (-262, -300, "+36"), (-520, -310, "+24"), (-470, 66, "+30"), (110, -520, "+14"), (-545, 215, "+6"), (-300, 440, "+0")]:
    text(x, y, h, font(28, True), (255, 255, 255))

# scale bar + north
d.rectangle([*p(-950, 750), *p(-650, 805)], fill=(238, 228, 202), outline=(40, 28, 16), width=3)
for k in range(5): d.rectangle([*p(-925 + 50 * k, 778), *p(-875 + 50 * k, 788)], fill=(40, 28, 16) if k % 2 == 0 else (255, 255, 255), outline=(40, 28, 16))
d.text(p(-800, 764), "250 block", font=font(30, True), fill=(40, 28, 16), anchor="mm")

# ---------------------------------------------------------------- legend panel
area = abs(sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(WALL, WALL[1:] + WALL[:1]))) / 2
span = (max(x for x, _ in WALL) - min(x for x, _ in WALL), max(y for _, y in WALL) - min(y for _, y in WALL))
length = sum(math.dist(a, b) for a, b in zip(WALL, WALL[1:] + WALL[:1]))
assert area >= 800 * 800, area
out = Image.new("RGB", (W + PANEL, H), (236, 225, 198))
out.paste(img, (0, 0))
d = ImageDraw.Draw(out); ink = (48, 34, 20)
y = 50
def line(s, f, dy, x=40):
    global y
    d.text((W + x, y), s, font=f, fill=ink); y += dy
line("HUVUDSTADEN", font(64, True), 84); line("Förslag 2, toppvy (norr uppåt)", font(30, i=True), 62)
line("%d × %d block, yta %d × %d" % (span[0], span[1], round(area ** .5), round(area ** .5)), font(30), 44)
line("Mur: %d block lång, 20 hög, 5 tjock" % (round(length, -1)), font(30), 44)
line("Muren = biomgränsen", font(30), 66)
LEG = ["Slottet: inre borggården, tronsalen", "Yttre borggården", "Slottsporten", "Paradgatan (statyer och banér)", "Stora torget",
       "Saluhallen", "Hantverksgatorna", "Banken / växlingen", "Beställningshallen", "Hamnen", "Resekajen (båtresor)", "Melee Guild",
       "Archery Guild (skjutbana)", "Magic Guild på egen höjd", "Katedralen och kyrkogården", "Templet och parken", "Biblioteket", "Arenan",
       "Östra hantverkarmarknaden", "Värdshus", "Kasernen", "Fängelset", "Stallen", "Adelskvarteret", "Slummen",
       "Förgården utanför muren", "Katakomberna (under jord)", "Tjuvmarknaden (under jord)", "Kloakutlopp, hemlig väg in"]
for n, s in enumerate(LEG, 1):
    d.ellipse([W + 40, y - 2, W + 80, y + 38], fill=(250, 240, 212), outline=ink, width=3)
    d.text((W + 60, y + 18), str(n), font=font(22, True), fill=ink, anchor="mm")
    d.text((W + 100, y + 3), s, font=font(27), fill=ink); y += 49
y += 26
line("Nivåer (block över floden)", font(32, True), 52)
for col, s in [((232, 224, 204), "+46  inre borggården"), ((220, 210, 188), "+36  yttre borggården"), ((190, 178, 190), "+30  magikullen"),
               ((211, 199, 170), "+24  adeln, katedralen"), ((198, 184, 152), "+14  gillen, bibliotek"), ((186, 171, 138), "+6    handel och bostäder"), ((182, 166, 134), "+4    hamnens kaj"), ((176, 160, 128), "+0    slummen, vid floden")]:
    d.rectangle([W + 40, y, W + 94, y + 34], fill=col, outline=ink, width=2); line(s, font(27), 44, 112)
y += 14
for k in range(5): d.line([(W + 40 + k * 14, y + 18), (W + 48 + k * 14, y + 18)], fill=SEW, width=6)
line("kloaker / gångar under jord", font(27), 46, 128)
out.save("docs/concept/capital_map_v2.png")
print(out.size, "area", round(area), "side", round(area ** .5), "span", span, "wall", round(length))

# ---------------------------------------------------------------- the plan the game builds from
for name, poly in reversed([("castle", CASTLE), ("magic", ring(-470, 8, 88, 82)), ("harbour", HARBOUR), ("noble", NOBLE), ("scholar", SCHOLAR),
                            ("craft", CRAFT), ("east", EAST), ("slum", SLUM)]):   # first listed wins
    m = Image.new("L", (W, H), 0); ImageDraw.Draw(m).polygon(pts(poly), fill=255)
    DST.paste(DISTRICTS.index(name), (0, 0), ImageChops.multiply(m, wmask))
PAD = 24   # the towers and the wall's foot stand outside the line
bx0, bz0 = min(x for x, _ in WALL) - PAD, min(y for _, y in WALL) - PAD
bx1, bz1 = max(x for x, _ in WALL) + PAD, max(y for _, y in WALL) + PAD
box_px = (*map(int, p(bx0, bz0)), *map(int, p(bx1, bz1)))
size = (bx1 - bx0, bz1 - bz0)
KND = Image.composite(KND, Image.new("L", (W, H), 0), wmask)   # the city's ground ends at the wall line
# squares drawn out over the basin's edge (the travel dock's well) are the quay's, all of them up on it
sq = Image.new("L", (W, H), 0); ImageDraw.Draw(sq).polygon(pts(TERRACE), fill=255)
sq = ImageChops.multiply(ImageChops.multiply(sq, KND.point(lambda v: 255 if v == K["square"] else 0)), LEV.point(lambda v: 255 if v == 0 else 0))
LEV.paste(QUAY_LEVEL, (0, 0), sq)
lay = [l.crop(box_px).resize(size, Image.NEAREST) for l in (LEV, KND, DST)]   # NEAREST at half takes each block's second pixel
outside = lay[1].point(lambda v: 255 if v == 0 else 0)
lay[0].paste(255, (0, 0), outside); lay[2].paste(0, (0, 0), outside)
Image.merge("RGB", lay).save("src/main/resources/data/mechanical/capital/plan.png")
widx = {q: i for i, q in enumerate(WALL)}
json.dump({
    "about": "The Capital's plan from scripts/gen_capital_map.py, blocks from the city's middle, x east, z south. plan.png: one pixel a block "
             "from (x0, z0); R ground level over the river (255 outside the wall), G an index into kinds, B an index into districts.",
    "x0": bx0, "z0": bz0, "width": size[0], "height": size[1],
    "wall": [list(q) for q in WALL],
    "gates": [{"name": n, "x": x, "z": y, "at": widx[(x, y)]} for n, (x, y) in GATES.items()],
    "water_gates": [[widx[a], widx[b]] for a, b in WATER],
    "levels": sorted({h for h, _, _ in LEVELS} | {0, QUAY_LEVEL}),
    "kinds": KINDS, "districts": DISTRICTS,
    "landmarks": [{"n": n, "name": LEG[n - 1], "x": round(x), "z": round(y)} for x, y, n in labels],
}, open("src/main/resources/data/mechanical/capital/plan.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
