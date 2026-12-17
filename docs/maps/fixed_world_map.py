import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter

S = 10                      # blocks per pixel
SX = -5000                  # the start island's place on the sketch
X0, X1, Z0, Z1 = -13000, 19000, -10000, 10000
W, H = (X1 - X0) // S, (Z1 - Z0) // S
rng = np.random.default_rng(7)

def noise(scale, octaves=5):
    out = np.zeros((H, W)); amp = 1.0; tot = 0
    for o in range(octaves):
        c = max(2, int(scale / S / 2 ** o))
        small = rng.random((H // c + 3, W // c + 3)).astype(np.float32)
        im = Image.fromarray(small).resize(((W // c + 3) * c, (H // c + 3) * c), Image.BICUBIC)
        out += amp * (np.asarray(im)[:H, :W] - 0.5); tot += amp; amp *= 0.55
    return out / tot * 2

zz, xx = np.mgrid[0:H, 0:W]
yy_dash = zz
X = X0 + xx * S; Z = Z0 + zz * S
wx = X + 1400 * noise(5000); wz = Z + 1400 * noise(5000)

def blob(cx, cz, rx, rz, x=wx, z=wz):
    return 1 - np.hypot((x - cx) / rx, (z - cz) / rz)

def line(pts, width):
    d = np.full((H, W), 1e9)
    for (ax, az), (bx, bz) in zip(pts, pts[1:]):
        vx, vz = bx - ax, bz - az
        t = np.clip(((wx - ax) * vx + (wz - az) * vz) / (vx * vx + vz * vz), 0, 1)
        d = np.minimum(d, np.hypot(wx - ax - t * vx, wz - az - t * vz))
    return np.clip(1 - d / width, 0, 1)

start = blob(SX, 0, 2500, 2500, X + 500 * noise(2500), Z + 500 * noise(2500))
main = np.maximum.reduce([blob(11500, -1500, 5200, 6800), blob(10500, 4500, 4200, 4300),
                          blob(13500, -5500, 3800, 3300), blob(8800, 500, 3000, 2600)])
main = main + 0.13 * noise(3200, 6)
def bay(pts, w): return line(pts, w) * 1.1
main = main - np.maximum.reduce([
    bay([(14500, -8200), (12400, -6900), (11800, -6000)], 800),   # north fjord
    bay([(8000, -6600), (9700, -5600)], 750),
    bay([(6200, -2800), (8700, -2300), (9300, -1500)], 900),      # west gulf
    bay([(18200, -1200), (15800, -300)], 1100),
    bay([(16600, 6000), (13900, 4900), (12900, 5200)], 1100),     # south-east gulf
    bay([(8200, 8800), (10200, 6900)], 900)])
main = np.maximum(main, line([(7600, 2600), (5900, 4200), (5300, 5200)], 1100) - 0.45)   # south-west cape
main = np.maximum(main, line([(15500, -5200), (17400, -6100)], 1000) - 0.45)             # north-east cape
for cx, cz, r in [(5700, -4700, 650), (6500, -5900, 380), (4600, 6500, 520), (7000, 7700, 420), (17700, 3600, 700), (16900, -8100, 450), (17300, 7600, 350)]:
    main = np.maximum(main, blob(cx, cz, r, r * 1.3) * 0.6)
isles = np.full((H, W), -1.0)
for cx, cz, r in [(1200, -6200, 800), (2200, -5300, 330), (-500, 6300, 950), (900, 7300, 400), (1800, 2600, 550), (-1200, -2900, 300),
                  (2900, -900, 260), (-8200, -7400, 700), (-7000, -8000, 300), (-9500, 6800, 850), (3800, -8200, 450)]:
    isles = np.maximum(isles, blob(cx, cz, r, r * 1.2) + 0.25 * noise(900, 4))
keep, rng = rng, np.random.default_rng(23)
start = blob(SX, 0, 2700, 2600) + 0.30 * noise(2600, 6)
for a, b, w in [((-1500, -1700), (-200, -3900), 1100), ((-1800, 900), (-200, 3300), 900), ((900, 2000), (600, 3800), 800)]:
    start = np.maximum(start, line([(SX + a[0], a[1]), (SX + b[0], b[1])], w) - 0.35)     # capes
for a, b, w in [((900, -4200), (600, -2500), 900), ((-4200, -400), (-2200, 100), 1000), ((2200, 3700), (1400, 2100), 900),
                ((4200, -900), (2500, -200), 800)]:
    start = start - 0.9 * line([(SX + a[0], a[1]), (SX + b[0], b[1])], w)                  # bays
start = np.maximum(start, blob(SX, 0, 2300, 2300))
RX, RZ = -10600, -6700
rift = blob(RX, RZ, 600, 700) + 0.45 * noise(900, 5)
cracks = np.abs(noise(700, 4)) < 0.035
WX, WZ = 2100, 500                     # Bonewatch: where the first crossing runs aground
wreck = blob(WX, WZ, 850, 800) + 0.45 * noise(800, 5)
rng = keep
land = (start > 0) | (main > 0) | (isles > 0) | (rift > 0) | (wreck > 0)
isl = main > 0

img = np.zeros((H, W, 3)) + (44, 88, 138)
shallow = ((start > -0.18) | (main > -0.09) | (isles > -0.35) | (rift > -0.35) | (wreck > -0.35)) & ~land
img[shallow] = (70, 122, 168)

temp = Z + 1500 * noise(4000)          # north cold, south warm
moist = noise(3500)
def paint(mask, c): img[mask & land] = c
img[land] = (128, 170, 84)                                  # temperate grassland
paint((temp > -3500) & (temp < 3500) & (moist > 0.02), (74, 128, 62))   # deciduous forest
paint((temp <= -3500) & (temp > -6000), (62, 102, 80))      # taiga
paint(temp <= -6000, (232, 238, 240))                       # snow
paint((temp >= 3500) & (temp < 5600), (176, 172, 92))       # savanna
paint(temp >= 5600, (222, 196, 128))                        # desert
paint(isl & (np.hypot((wx - 9300) / 1800, (wz - 4300) / 1500) < 1), (86, 104, 78))    # swamp
paint(isl & (np.hypot((wx - 14600) / 1900, (wz - 1800) / 2100) < 1), (128, 84, 66))   # scorched barrens
paint(blob(SX, 0, 2200, 2200) > 0.25, (74, 128, 62))         # warded wood

m = np.maximum(line([(9500, -5200), (12000, -4200), (13800, -2200), (15200, -600)], 1200),
               line([(12800, 3200), (13600, 4800), (12400, 6500)], 800)) * isl
m = m * (1 + 0.5 * noise(900))
img[(m > 0.25) & land] = (122, 116, 108)
img[(m > 0.6) & land] = (168, 164, 158)
img[(m > 0.82) & land] = (245, 247, 250)

paint(rift > 0, (108, 108, 102))                                        # bare rock
paint((rift > 0) & (noise(700, 4) > 0.08), (78, 100, 82))               # thin spruce and heath
paint((rift > 0) & (noise(500, 4) > 0.22), (232, 238, 240))             # snow patches

paint(wreck > 0, (112, 112, 96))                                       # grey rock and dead grass
paint((wreck > 0) & (noise(500, 4) > 0.15), (82, 92, 70))

# relief shading
h = np.clip(m, 0, 1) * 22 + noise(900) * 3
shade = np.clip(1 + (h - np.roll(np.roll(h, 3, 0), 3, 1)) * 0.07, 0.65, 1.3)
img[land] *= shade[land][:, None]
img += (noise(300, 3) * 9)[:, :, None]
coast = land & ~(np.roll(land, 2, 0) & np.roll(land, -2, 0) & np.roll(land, 2, 1) & np.roll(land, -2, 1))
img[coast] = (60, 52, 40)

im = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))
d = ImageDraw.Draw(im)
def P(x, z): return ((x - X0) / S, (z - Z0) / S)
def font(n, b=True): return ImageFont.truetype("C:/Windows/Fonts/" + ("georgiab.ttf" if b else "georgiai.ttf"), n)
def text(x, z, s, n=34, b=True, fill=(255, 250, 235)):
    d.text(P(x, z), s, font=font(n, b), fill=fill, anchor="mm", stroke_width=3, stroke_fill=(35, 28, 20), align="center")

def river(pts):
    q = []
    for (ax, az), (bx, bz) in zip(pts, pts[1:]):
        for i in range(20):
            t = i / 20; k = np.sin(t * np.pi * 3) * 160
            q.append(P(ax + (bx - ax) * t + k, az + (bz - az) * t + k))
    q.append(P(*pts[-1])); d.line(q, fill=(72, 132, 184), width=6, joint="curve")
rivers = []
def great_river(pts, w0, w1):  # widths in blocks at source and mouth; meanders between the given points
    q = []
    for (ax, az), (bx, bz) in zip(pts, pts[1:]):
        nx, nz = np.array((az - bz, bx - ax)) / np.hypot(bx - ax, bz - az)
        for t in np.linspace(0, 1, 60, endpoint=False):
            k = np.sin(t * np.pi * 2) * min(220, np.hypot(bx - ax, bz - az) * 0.11)
            q.append((ax + (bx - ax) * t + nx * k, az + (bz - az) * t + nz * k))
    q.append(pts[-1])
    rivers.append((q, w0, w1))
    before = im.copy()
    for grow, c in [(50, (52, 96, 140)), (0, (72, 140, 200))]:
        for i, (x, z) in enumerate(q):
            r = (w0 + (w1 - w0) * i / len(q) + grow) / 2 / S
            px, pz = P(x, z); d.ellipse([px - r, pz - r, px + r, pz + r], fill=c)
    im.paste(before, (0, 0), Image.fromarray((~land).astype(np.uint8) * 255))   # the river ends at the coast
great_river([(12300, -4400), (10900, -2700), (11200, -1100), (11900, -720), (11996, -144)], 70, 120)
great_river([(12241, 871), (12150, 1300), (11500, 1900), (11050, 3000), (10100, 4500), (9750, 6000), (9800, 7700)], 120, 260)
great_river([(11500, 1900), (10300, 1400), (8500, 1150), (6500, 2300)], 190, 210)

# shores: the harbours stand where the map's land ends
def shore(z, frm, to):
    row = land[int((z - Z0) / S)]
    for i in range(int((frm - X0) / S), int((to - X0) / S), 1 if to > frm else -1):
        if not row[i]: return X0 + i * S
    return to
sh = shore(0, SX, 6000); mh = shore(1600, 11000, 1000)        # Westhaven, at the west mouth of the great river

def road(pts): 
    for (a, b) in zip(pts, pts[1:]):
        a, b = np.array(P(*a)), np.array(P(*b)); n = int(np.linalg.norm(b - a) / 16) + 1
        for i in range(n):
            d.line([tuple(a + (b - a) * i / n), tuple(a + (b - a) * (i + 0.65) / n)], fill=(236, 214, 164), width=7)
capital = (11800, 400)
def on_land(x, z):  # the noisy coast may take a dot's spot: move it to the nearest dry ground
    lz, lx = np.nonzero(land & ~coast)
    i = np.argmin((X0 + lx * S - x) ** 2 + (Z0 + lz * S - z) ** 2)
    return int(X0 + lx[i] * S), int(Z0 + lz[i] * S)
tW, tN, tE, tS, SAND, SNOW = (mh + 250, 1600), (10700, -2700), (13300, -300), (10900, 3000), (9600, 6000), (12800, -6300)
NE_SNOW, NW_SNOW, NW, NE, SW, SE = (15800, -5700), (9200, -5200), (7600, -700), (15200, -2800), (7300, 5200), (13500, 6900)
towns = [tW, tN, tE, tS, NE_SNOW, NW_SNOW, NW, NE, SW, SE]
villages = [(9500, -4000), (12200, -1400), (13200, 1100), (10000, 1800), (9000, 3000), (13000, 2800), (12400, 5700), (11300, -5000), (14800, -3600)]
roads = [[tW, (10000, 200), capital], [capital, tN, SNOW], [capital, tE], [capital, tS, SAND],
         [tW, NW, (9900, -800), tN], [tN, (10000, -4100), NW_SNOW, (10600, -4900), SNOW],
         [SNOW, (14300, -5500), NE_SNOW, (15500, -4200), NE, tE],
         [tW, (7900, 3100), SW, SAND], [SAND, (11500, 5600), SE], [SE, (12300, 5700), (11800, 4200), tS], [tE, (12800, 2200), tS]]
for r in roads:
    road(r)
    for (ax, az), (bx, bz) in zip(r, r[1:]):   # a main road may not run out to sea
        wet = sum(not land[int((az + (bz - az) * t - Z0) / S), int((ax + (bx - ax) * t - X0) / S)] for t in np.linspace(0.05, 0.95, 60))
        if wet > 2: print("sea:", (ax, az), (bx, bz), wet)
road([(SX, 0), (sh, 0)])

a = np.linspace(0, 2 * np.pi, 200)
r = 1400 + 90 * np.sin(3 * a) + 60 * np.sin(7 * a)
d.line([P(SX + rr * np.cos(t), rr * np.sin(t)) for rr, t in zip(r, a)], fill=(60, 56, 52), width=9)

def dot(x, z, r=11, c=(245, 235, 210)):
    px, pz = P(x, z); d.ellipse([px - r, pz - r, px + r, pz + r], fill=c, outline=(35, 28, 20), width=3)
dot(SX, 0, 10, (255, 205, 70)); text(SX, -450, "Spawn", 30)
text(SX, 650, "The Warded Wood", 26, False)
for hx, hz in [(sh, 0)]: dot(hx, hz, 15, (210, 70, 55))
text(sh - 100, 520, "Ashhaven", 30); text(mh - 100, 1100, "Westhaven", 30)
def sail(a, b, bend):
    d.line([P(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t - bend * np.sin(np.pi * t)) for t in np.linspace(0, 1, 50)], fill=(255, 255, 255), width=3)
pier = (WX - 900, WZ)
sail((sh + 200, 0), pier, 350); sail((WX + 900, WZ), (mh - 100, 1600), 500)
d.line([P(*pier), P(WX - 550, WZ)], fill=(150, 108, 64), width=8)        # the little jetty
px, pz = P(WX + 100, WZ)                                                  # the fort ruin
d.polygon([(px - 30, pz + 24), (px - 30, pz - 28), (px - 18, pz - 28), (px - 18, pz - 14), (px - 6, pz - 14), (px - 6, pz - 28),
           (px + 8, pz - 28), (px + 8, pz - 6), (px + 20, pz - 16), (px + 30, pz - 8), (px + 30, pz + 24)], fill=(188, 184, 172), outline=(35, 28, 20), width=4)
text(WX, WZ - 1500, "Bonewatch", 38)
text(WX, WZ + 1500, "Skeppsbrottet\n(fortruin)", 28, False)
# the Capital's real wall and gates, to scale (data/mechanical/capital/plan.json)
import json
plan = json.load(open("src/main/resources/data/mechanical/capital/plan.json", encoding="utf-8"))
ring = [P(capital[0] + x, capital[1] + z) for x, z in plan["wall"]]
d.polygon(ring, fill=(232, 205, 130))
d.line(ring + ring[:1], fill=(45, 40, 36), width=8, joint="curve")
for g in plan["gates"]:
    gx, gz = P(capital[0] + g["x"], capital[1] + g["z"]); d.rectangle([gx - 7, gz - 7, gx + 7, gz + 7], fill=(200, 60, 50), outline=(35, 28, 20)); text(capital[0], capital[1] + 900, "THE CAPITAL", 40)
dot(*SAND, 16); text(SAND[0], SAND[1] + 450, "Sandfolkets stad", 28)
for x, z in towns: dot(x, z, 14)
for x, z in villages: x, z = on_land(x, z); dot(x, z, 7, (200, 150, 90))
dot(12800, -6300, 14); text(12800, -6750, "Snöfolkets stad", 28)
text(12800, -7800, "FROSTMARCH", 46); text(12600, -3300, "Bergen", 36, False)
text(9300, 4400, "Träsket", 34, False); text(14700, 2100, "Scorched\nBarrens", 34, False)
text(11600, 7300, "THE SUNSANDS", 46)
text(9000, -1500, "THE\nHEARTLANDS", 40)
text(SX, -5000, "WARDHOLM\n(startön)", 44); text(6900, -8900, "EALDMARK\n(huvudön)", 52)
text(400, 4300, "Stormhavet", 40, False, (200, 222, 240))
# legend
dot(-6200, 7600, 22, (255, 205, 70)); dot(-6200, 8300, 14); dot(-6200, 9000, 7, (200, 150, 90))
for z, n in [(7600, "Huvudstad"), (8300, "Stad"), (9000, "By")]: text(-4700, z, n, 30)

def obelisk(x, z, k):
    px, pz = P(x, z)
    d.polygon([(px - 14 * k, pz + 22 * k), (px - 9 * k, pz - 38 * k), (px, pz - 56 * k), (px + 9 * k, pz - 38 * k), (px + 14 * k, pz + 22 * k)],
              fill=(188, 100, 240), outline=(30, 16, 40), width=4)
obelisk(RX, RZ, 1)
corrupt = []
# waystones: in each part of the island, the spot farthest from every road, town and village
people = [capital] + towns + villages + [SAND, SNOW]
for r in roads:
    for (ax, az), (bx, bz) in zip(r, r[1:]):
        people += [(ax + (bx - ax) * t, az + (bz - az) * t) for t in np.linspace(0, 1, 80)]
people = np.array(people, float)
spots = [(x, z) for x in range(5000, 17500, 150) for z in range(-8500, 8500, 150)
         if all(isl[int((z + dz - Z0) / S), int((x + dx - X0) / S)] for dx in (-400, 0, 400) for dz in (-400, 0, 400))
         and np.abs(np.array(im.getpixel(P(x, z))) - (72, 140, 200)).sum() > 40]   # not in the river
for inside in (lambda x, z: z < -4000, lambda x, z: -3000 < z < 3000 and x < capital[0],
               lambda x, z: -3000 < z < 3000 and x > capital[0], lambda x, z: z > 4000):
    far = lambda q: np.hypot(*(people - q).T).min()
    best = max((q for q in spots if inside(*q)), key=far)
    print("waystone", best, "blocks to nearest road or town:", int(far(best)))
    corrupt.append(best)
    obelisk(*best, 0.65)
# ordinary waystones: beside the road outside a town, and one on each of a few small islands
waystones = []
def waystone(x, z, k=0.6):
    waystones.append((x, z))
    px, pz = P(x, z)
    d.polygon([(px - 14 * k, pz + 22 * k), (px - 9 * k, pz - 38 * k), (px, pz - 56 * k), (px + 9 * k, pz - 38 * k), (px + 14 * k, pz + 22 * k)],
              fill=(110, 232, 236), outline=(12, 52, 60), width=4)
for t in [SNOW, SAND, tW, tE, (capital[0] + 350, capital[1])]: waystone(*on_land(t[0] + 550, t[1] - 150))
for t in [(1200, -6200), (-500, 6300), (-9500, 6800)]: waystone(*on_land(*t))
waystone(-6200, 6200, 0.45); text(-4300, 6200, "Waystone", 30)
obelisk(-6200, 6900, 0.45); text(-4300, 6900, "Corrupt Waystone", 30)
text(RX, RZ - 1550, "Rift Isle", 40, True, (226, 190, 255))
text(RX, RZ + 1500, "Corrupt Waystone\n(Stone Watchers)", 28, False, (226, 190, 255))

# scale and compass
x, z = -12400, 9000
d.line([P(x, z), P(x + 5000, z)], fill=(255, 255, 255), width=6)
text(x + 2500, z - 450, "5000 block (ca 20 min till fots)", 28)
text(-12450, -8900, "N\nkallt", 40); text(-11800, 6800, "varmt\nS", 40)
