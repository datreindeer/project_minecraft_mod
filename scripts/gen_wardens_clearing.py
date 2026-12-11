"""The Wardens' Clearing (docs/wardens-clearing-plan.md §2-8): textures, models, blockstates and item definitions of its
blocks and finds (worldgen/WardensFinds.java), loot tables (Suspicious Coarse Dirt, the barrow's chest, block drops),
tags, and the lang lines (place title, barrow inscription, badge lore). The biome itself is in gen_world_biomes.py, the
advancements in gen_advancements.py. Needs the patched jar (vanilla textures as bases).
Run: python scripts/gen_wardens_clearing.py (any time after gen_world_biomes; before gen_loot_format, gen_registry)."""
import io
import json
import random
import zipfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TB, TI = A / "textures/block", A / "textures/item"
jar = zipfile.ZipFile(ROOT / "build/moddev/artifacts/minecraft-patched-26.3.0.95-merged.jar")
M, S = "minecraft:", "mechanical:"


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8", newline="\n")


def vanilla(path):
    return Image.open(io.BytesIO(jar.read("assets/minecraft/textures/" + path))).convert("RGBA")


def own(name):
    return Image.open(TB / f"{name}.png").convert("RGBA")


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3)) + (a[3] if len(a) > 3 else 255,)


def lum(c):
    return (c[0] * 0.3 + c[1] * 0.59 + c[2] * 0.11) / 255


def save(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


# ---------------------------------------------------------------- Parched Earth
# Ash-grey, dead earth broken into plates: each plate slightly domed (lighter middle, darker rim), dark cracks between,
# a fleck of grit here and there. Tiles seamlessly (the cracks wrap).
def parched(seed=11):
    rnd = random.Random(seed)
    n = 16
    sites = [(rnd.uniform(0, n), rnd.uniform(0, n)) for _ in range(7)]
    base = [(140, 138, 130), (130, 128, 120), (150, 148, 140), (122, 121, 114)]
    img = Image.new("RGBA", (n, n))
    px = img.load()

    def near(x, y):
        ds = []
        for i, (sx, sy) in enumerate(sites):
            for ox in (-n, 0, n):
                for oy in (-n, 0, n):
                    ds.append(((x + 0.5 - sx - ox) ** 2 + (y + 0.5 - sy - oy) ** 2, i))
        ds.sort()
        return ds[0][1], ds[0][0] ** 0.5, ds[1][0] ** 0.5

    for y in range(n):
        for x in range(n):
            i, d1, d2 = near(x, y)
            edge = d2 - d1
            c = base[i % len(base)]
            if edge < 0.9:
                c = (62, 62, 60) if edge < 0.45 else (92, 91, 86)  # crack, crack lip
            else:
                c = mix(c, (178, 178, 170), max(0, 0.35 - d1 * 0.08))  # domed plate: lighter middle
                if rnd.random() < 0.10:
                    c = mix(c, (100, 99, 94), 0.6)
                elif rnd.random() < 0.06:
                    c = mix(c, (200, 200, 192), 0.7)
            px[x, y] = tuple(c[:3]) + (255,)
    return img


save(parched(), TB / "parched_earth.png")
# the side: coarse dirt below, the baked crust's colour in the top rows with a ragged edge
side = vanilla("block/coarse_dirt.png")
top = parched(23)
sp = side.load()
rnd = random.Random(5)
for x in range(16):
    depth = 2 + rnd.randint(0, 1)
    for y in range(depth):
        sp[x, y] = top.getpixel((x, y + 4))
    sp[x, depth] = mix(sp[x, depth], (70, 70, 66), 0.5)
save(side, TB / "parched_earth_side.png")

# ---------------------------------------------------------------- Hewn Stumps
WOODS = {"oak": ("minecraft:block/oak_log", "minecraft:block/oak_log_top"), "beech": (S + "block/beech_log", S + "block/beech_log_top"),
         "ash": (S + "block/ash_log", S + "block/ash_log_top"), "linden": (S + "block/linden_log", S + "block/linden_log_top")}


def load(ref):
    ns, p = ref.split(":")
    return vanilla(p + ".png") if ns == "minecraft" else own(p.removeprefix("block/"))


GREY = (132, 126, 114)


def weather_side(img):
    """Bark after two hundred years: bleached toward grey, a little lighter, the darkest grooves kept."""
    out = img.copy()
    p = out.load()
    for y in range(16):
        for x in range(16):
            c = p[x, y]
            l = lum(c)
            g = mix(c, tuple(int(v * (0.55 + l * 0.75)) for v in GREY), 0.55)
            # the foot stays darker (damp ground, moss line)
            if y >= 13:
                g = mix(g, (74, 78, 52), 0.18 * (y - 12))
            p[x, y] = g
    return out


def weather_top(img, seed):
    """The cut face, silver-grey with age: the rings faint, radial checks from the pith, and the axe's facets as
    parallel diagonal bands (one side chopped from the left, the other from the right, meeting in a ridge)."""
    rnd = random.Random(seed)
    out = img.copy()
    p = out.load()
    for y in range(16):
        for x in range(16):
            c = p[x, y]
            if 2 <= x <= 13 and 2 <= y <= 13:
                g = int(120 + lum(c) * 70)
                c = mix(c, (g, g - 4, g - 12), 0.72)
                # axe facets: bands every 3 px along x+y on the left half, x-y on the right
                band = ((x + y) // 3) % 2 if x < 8 else ((x - y) // 3) % 2
                c = mix(c, (0, 0, 0), 0.10) if band else mix(c, (255, 250, 240), 0.06)
                if x == 7 or x == 8:  # the ridge where the cuts met
                    c = mix(c, (210, 204, 190), 0.25 if x == 8 else 0)
            p[x, y] = c
    # radial checks: short jagged cracks out from the pith, each wandering a pixel now and then
    for a in range(5):
        ang = a * 6.283 / 5 + rnd.uniform(-0.4, 0.4)
        import math
        x, y = 7.5 + math.cos(ang) * 1.5, 7.5 + math.sin(ang) * 1.5
        for t in range(2 + rnd.randint(0, 3)):
            x += math.cos(ang) + rnd.uniform(-0.5, 0.5)
            y += math.sin(ang) + rnd.uniform(-0.5, 0.5)
            ix, iy = int(round(x)), int(round(y))
            if 2 <= ix <= 13 and 2 <= iy <= 13:
                p[ix, iy] = mix(p[ix, iy], (62, 56, 46), 0.7 - t * 0.1)
    # a weathered dark heart and a few lichen flecks on the rim
    p[7, 7] = mix(p[7, 7], (70, 62, 52), 0.6)
    for _ in range(3):
        x, y = rnd.choice([(2, rnd.randint(2, 13)), (13, rnd.randint(2, 13)), (rnd.randint(2, 13), 2), (rnd.randint(2, 13), 13)])
        p[x, y] = (150, 162, 118, 255)
    return out


for i, (wood, (s, t)) in enumerate(WOODS.items()):
    save(weather_side(load(s)), TB / f"hewn_stump_{wood}_side.png")
    save(weather_top(load(t), 40 + i), TB / f"hewn_stump_{wood}_top.png")

# claw marks: three long gouges raking down at a slant, torn light wood with a dark shadow edge under each
claws = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
cp = claws.load()
for k, x0 in enumerate((3, 7, 11)):
    for t in range(7):
        x, y = x0 + t // 3 - 1, 9 + t
        if not (0 <= x < 16 and y < 16):
            continue
        deep = 1 <= t <= 5
        cp[x, y] = (204, 186, 146, 255) if deep else (176, 160, 124, 255)
        if x + 1 < 16:
            cp[x + 1, y] = (66, 52, 40, 255) if deep else (96, 80, 62, 200)
    # a splinter lifted at the top of the middle gouge
    if k == 1:
        cp[x0 - 2, 9] = (186, 170, 132, 255)
save(claws, TB / "hewn_stump_claws.png")


def stump_model(wood, claws):
    side, top = f"{S}block/hewn_stump_{wood}_side", f"{S}block/hewn_stump_{wood}_top"
    face = lambda u, cull=None: {"texture": "#side", "uv": u} | ({"cullface": cull} if cull else {})
    els = [
        # the stump, cut at 7 px; the felling notch side (north, FACING) a little lower: a slanted cut seen from the side
        {"from": [2, 0, 2], "to": [14, 7, 14], "faces": {
            "up": {"texture": "#top", "uv": [2, 2, 14, 14]}, "down": {"texture": "#top", "uv": [2, 2, 14, 14], "cullface": "down"},
            "north": face([2, 9, 14, 16]), "south": face([2, 9, 14, 16]), "east": face([2, 9, 14, 16]), "west": face([2, 9, 14, 16])}},
        # the hinge: torn fibres left standing at the back, higher in the middle
        {"from": [3, 7, 10], "to": [8, 9, 13], "faces": {
            "up": {"texture": "#top", "uv": [3, 10, 8, 13]}, "north": {"texture": "#top", "uv": [3, 7, 8, 9]},
            "south": face([3, 7, 8, 9]), "east": {"texture": "#top", "uv": [10, 7, 13, 9]}, "west": face([10, 7, 13, 9])}},
        {"from": [8, 7, 11], "to": [12, 10, 13], "faces": {
            "up": {"texture": "#top", "uv": [8, 11, 12, 13]}, "north": {"texture": "#top", "uv": [8, 6, 12, 9]},
            "south": face([8, 6, 12, 9]), "east": face([11, 6, 13, 9]), "west": {"texture": "#top", "uv": [11, 6, 13, 9]}}},
        {"from": [6, 9, 12], "to": [9, 11, 13], "faces": {
            "up": {"texture": "#top", "uv": [6, 12, 9, 13]}, "north": {"texture": "#top", "uv": [6, 5, 9, 7]},
            "south": face([6, 5, 9, 7]), "east": face([12, 5, 13, 7]), "west": face([12, 5, 13, 7])}},
        # root flares on three sides
        {"from": [1, 0, 5], "to": [2, 3, 10], "faces": {"up": face([1, 5, 2, 10]), "west": face([5, 13, 10, 16]), "north": face([1, 13, 2, 16]),
                                                        "south": face([1, 13, 2, 16])}},
        {"from": [14, 0, 7], "to": [15, 2, 12], "faces": {"up": face([14, 7, 15, 12]), "east": face([7, 14, 12, 16]), "north": face([14, 14, 15, 16]),
                                                          "south": face([14, 14, 15, 16])}},
        {"from": [6, 0, 14], "to": [11, 3, 15], "faces": {"up": face([6, 14, 11, 15]), "south": face([6, 13, 11, 16]), "east": face([14, 13, 15, 16]),
                                                          "west": face([14, 13, 15, 16])}},
    ]
    if claws:  # on the north face (FACING), just proud of it
        els.append({"from": [2, 0, 1.98], "to": [14, 7, 1.98], "faces": {"north": {"texture": "#claws", "uv": [2, 9, 14, 16]}}})
    tex = {"particle": side, "side": side, "top": top}
    if claws:
        tex["claws"] = S + "block/hewn_stump_claws"
    return {"textures": tex, "elements": els}


ROT = {"north": 0, "east": 90, "south": 180, "west": 270}
variants = {}
for wood in WOODS:
    for c in (False, True):
        name = f"hewn_stump_{wood}" + ("_claws" if c else "")
        w(A / f"models/block/{name}.json", stump_model(wood, c))
        for f, r in ROT.items():
            variants[f"claws={str(c).lower()},facing={f},wood={wood}"] = {"model": f"{S}block/{name}", "y": r} if r else {"model": f"{S}block/{name}"}
w(A / "blockstates/hewn_stump.json", {"variants": variants})
w(A / "items/hewn_stump.json", {"model": {"type": "minecraft:model", "model": S + "block/hewn_stump_oak"}})
# nothing living grows in the ring: the wild Moonwood (added to every overworld biome) is taken out of it again
w(D / "mechanical/neoforge/biome_modifier/remove_moonwood_clearing.json", {"type": "neoforge:remove_features", "biomes": S + "wardens_clearing",
    "features": S + "moonwood_wild", "steps": "vegetal_decoration"})

# ---------------------------------------------------------------- Lichen: crust rosettes, sage grey-green and a few orange
# ones (Xanthoria-like), lobed uneven edges, a paler growing rim, darker heart with fruiting dots; flat, never a blob
import math
lich = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
lp = lich.load()
rnd = random.Random(7)
SAGE = [(104, 112, 92), (128, 136, 110), (150, 156, 130), (172, 174, 150)]   # heart .. rim
OCHRE = [(120, 122, 118), (146, 148, 142), (170, 172, 166), (190, 192, 186)]  # ash-pale, no orange
GREY = [(98, 100, 90), (118, 120, 106), (138, 140, 124), (156, 158, 142)]
rosettes = [(3.5, 4.0, 3.6, SAGE), (11.5, 3.0, 2.6, GREY), (10.0, 11.0, 4.0, SAGE), (3.0, 12.5, 2.4, OCHRE), (14.5, 8.0, 1.6, OCHRE)]
for cx, cy, r0, pal in rosettes:
    lobes = [rnd.uniform(0.7, 1.15) for _ in range(7)]
    ph = rnd.uniform(0, 6.28)
    for y in range(16):
        for x in range(16):
            dx, dy = x + 0.5 - cx, y + 0.5 - cy
            d = math.hypot(dx, dy)
            ang = (math.atan2(dy, dx) + ph) % 6.2832
            k = ang / 6.2832 * 7
            i = int(k)
            lobe = lobes[i] + (lobes[(i + 1) % 7] - lobes[i]) * (k - i)
            t = d / (r0 * lobe)
            if t > 1 or (t > 0.75 and rnd.random() < 0.3):
                continue
            c = pal[3] if t > 0.78 else pal[2] if t > 0.5 else pal[1] if t > 0.22 else pal[0]
            if t < 0.6 and rnd.random() < 0.08:
                c = pal[0] if pal is not OCHRE else (84, 86, 82)  # fruiting dots
            if rnd.random() < 0.12:
                c = mix(c, pal[1], 0.5)
            lp[x, y] = tuple(int(v) for v in c[:3]) + (255,)
save(lich, TB / "lichen.png")
w(A / "models/block/lichen.json", {"ambientocclusion": False, "textures": {"particle": S + "block/lichen", "lichen": S + "block/lichen"},
                                   "elements": [{"from": [0, 0, 0.1], "to": [16, 16, 0.1], "faces": {
                                       "north": {"uv": [16, 0, 0, 16], "texture": "#lichen"}, "south": {"uv": [0, 0, 16, 16], "texture": "#lichen"}}}]})
gl = json.loads(jar.read("assets/minecraft/blockstates/glow_lichen.json").decode().replace("minecraft:block/glow_lichen", S + "block/lichen"))
w(A / "blockstates/lichen.json", gl)
w(A / "models/item/lichen.json", {"parent": "minecraft:item/generated", "textures": {"layer0": S + "block/lichen"}})
w(A / "items/lichen.json", {"model": {"type": "minecraft:model", "model": S + "item/lichen"}})

# ---------------------------------------------------------------- Rusted Lantern (no light: the glass gone dark, the iron rusted)
RUST = [(74, 44, 30), (104, 58, 34), (138, 76, 40), (164, 98, 52)]


def rust(img, seed):
    out = img.copy()
    p = out.load()
    r = random.Random(seed)
    for y in range(out.height):
        for x in range(out.width):
            c = p[x, y]
            if c[3] == 0:
                continue
            warm = c[0] > c[2] + 40 and c[1] > 80  # flame and light
            if warm:
                g = int(30 + lum(c) * 30)
                p[x, y] = (g, g - 4, g - 8, 255)  # dark, sooted glass
            else:
                l = lum(c)
                k = min(3, int(l * 4.2))
                base = RUST[k]
                if r.random() < 0.18:
                    base = RUST[max(0, k - 1)]
                p[x, y] = mix(base, c, 0.22)
    return out


lt = vanilla("block/lantern.png").crop((0, 0, 16, 16))
save(rust(lt, 7), TB / "rusted_lantern.png")
save(rust(vanilla("item/lantern.png"), 8), TI / "rusted_lantern.png")
w(A / "models/block/rusted_lantern.json", {"parent": "minecraft:block/template_lantern", "textures": {"lantern": S + "block/rusted_lantern"}})
w(A / "models/block/rusted_lantern_hanging.json", {"parent": "minecraft:block/template_hanging_lantern", "textures": {"lantern": S + "block/rusted_lantern"}})
w(A / "blockstates/rusted_lantern.json", {"variants": {"hanging=false": {"model": S + "block/rusted_lantern"},
                                                        "hanging=true": {"model": S + "block/rusted_lantern_hanging"}}})
w(A / "models/item/rusted_lantern.json", {"parent": "minecraft:item/generated", "textures": {"layer0": S + "item/rusted_lantern"}})
w(A / "items/rusted_lantern.json", {"model": {"type": "minecraft:model", "model": S + "item/rusted_lantern"}})

# ---------------------------------------------------------------- Broken Spear (shaft in the ground, leaning, snapped off)
spear = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
sp = spear.load()
SHAFT = [(78, 62, 46), (98, 80, 58), (118, 98, 72), (66, 52, 40)]
for y in range(16):
    for x in range(4):
        sp[x, y] = SHAFT[(x + (y * 7) // 5) % 3] + (255,)
    sp[3, y] = SHAFT[3] + (255,)
# a binding of old cord a third of the way up, and the splintered break at the top (pale torn wood)
for x in range(4):
    sp[x, 9] = (122, 110, 86, 255)
    sp[x, 10] = (100, 90, 70, 255)
for x, c in zip(range(4), [(176, 156, 118), (150, 130, 96), (190, 170, 130), (130, 112, 84)]):
    sp[x, 0] = c + (255,)
# the end grain (top of the elements) at 4..8
for y in range(4):
    for x in range(4, 8):
        sp[x, y] = (168 - y * 8, 148 - y * 8, 110 - y * 6, 255)
save(spear, TB / "broken_spear.png")


def spear_model():
    t = S + "block/broken_spear"
    shaft = lambda y0, y1, h, rot: {"from": [7, y0, 7], "to": [9, y1, 9], "rotation": {"angle": 22.5, "axis": "x", "origin": [8, 0, 8]},
                                     "faces": {d: {"texture": "#s", "uv": [0, 16 - h, 2, 16]} for d in ("north", "south", "east", "west")}
                                     | {"up": {"texture": "#s", "uv": [4, 0, 6, 2]}}}
    return {"textures": {"particle": t, "s": t}, "elements": [
        shaft(0, 12, 12, 0),
        # the splinter left standing on one side of the break
        {"from": [7, 12, 8], "to": [8, 14, 9], "rotation": {"angle": 22.5, "axis": "x", "origin": [8, 0, 8]},
         "faces": {d: {"texture": "#s", "uv": [0, 0, 1, 2]} for d in ("north", "south", "east", "west", "up")}}]}


w(A / "models/block/broken_spear.json", spear_model())
w(A / "blockstates/broken_spear.json", {"variants": {f"facing={f}": ({"model": S + "block/broken_spear", "y": r} if r else {"model": S + "block/broken_spear"})
                                                      for f, r in ROT.items()}})

# ---------------------------------------------------------------- Suspicious Coarse Dirt: something showing more with each brush
sus_base = vanilla("block/coarse_dirt.png")
GLINT = [(150, 140, 128), (186, 172, 150), (190, 120, 70), (140, 88, 52)]  # old iron, rust
shape = [(7, 7), (8, 7), (6, 8), (9, 8), (7, 8), (8, 8), (10, 9), (5, 7), (9, 7), (6, 9), (10, 8)]  # a bent strap of metal, coming out of the dirt
for k in range(4):
    img = sus_base.copy()
    p = img.load()
    for i, (x, y) in enumerate(shape[:2 + k * 3]):
        p[x, y] = GLINT[i % len(GLINT)] + (255,)
        if k >= 2 and y + 1 < 16:
            p[x, y + 1] = mix(p[x, y + 1], (52, 40, 30), 0.5)  # its shadow as it lifts out
    # loosened crumbs round it
    r = random.Random(k)
    for _ in range(2 + k * 2):
        x, y = r.randint(3, 12), r.randint(3, 12)
        p[x, y] = mix(p[x, y], (176, 136, 96), 0.5)
    save(img, TB / f"suspicious_coarse_dirt_{k}.png")
    w(A / f"models/block/suspicious_coarse_dirt_{k}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": S + f"block/suspicious_coarse_dirt_{k}"}})
w(A / "blockstates/suspicious_coarse_dirt.json", {"variants": {f"dusted={k}": {"model": S + f"block/suspicious_coarse_dirt_{k}"} for k in range(4)}})
w(A / "items/suspicious_coarse_dirt.json", {"model": {"type": "minecraft:model", "model": S + "block/suspicious_coarse_dirt_0"}})

w(A / "models/block/parched_earth.json", {"parent": "minecraft:block/cube_bottom_top", "textures": {
    "top": S + "block/parched_earth", "side": S + "block/parched_earth_side", "bottom": "minecraft:block/coarse_dirt"}})
w(A / "blockstates/parched_earth.json", {"variants": {"": [{"model": S + "block/parched_earth", "y": r} for r in (0, 90, 180, 270)]}})
w(A / "items/parched_earth.json", {"model": {"type": "minecraft:model", "model": S + "block/parched_earth"}})
w(A / "items/broken_spear.json", {"model": {"type": "minecraft:model", "model": S + "item/broken_spear"}})

# ---------------------------------------------------------------- the finds (item sprites, 16x16)
IRON = {"k": (40, 34, 30), "d": (78, 64, 54), "m": (118, 96, 78), "l": (150, 128, 104), "r": (148, 82, 42), "o": (178, 108, 56),
        "w": (104, 82, 58), "b": (128, 104, 72), "g": (196, 170, 96), "G": (226, 204, 132), "s": (174, 172, 164), "S": (206, 204, 196),
        "t": (96, 92, 86)}


def sprite(rows, name):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    p = img.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                p[x, y] = IRON[ch] + (255,)
    save(img, TI / f"{name}.png")
    w(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": S + f"item/{name}"}})
    w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": S + f"item/{name}"}})


sprite([
    "................",
    "................",
    "..........kkkk..",
    ".........kollk..",
    "........kromlk..",
    ".......krmmldk..",
    "......krmrmdk...",
    ".....kormdkk....",
    "......kmdk......",
    ".....kdkk.......",
    "....kwk.........",
    "...kwk..........",
    "..kwk...........",
    "..kk............",
    "................",
    "................"], "rusted_arrowhead")
sprite([
    "................",
    "................",
    "................",
    "...kkkkkkkkk....",
    "..krooorrrrdk...",
    "..kok.....kmk...",
    "..krk.kk..krk...",
    "..kokkmlkkkokk..",
    "..krmrlrdrrrlok.",
    "..kok.kk..kmkkk.",
    "..kmk.....krk...",
    "..krrrmrrooodk..",
    "...kkkkkkkkkk...",
    "................",
    "................",
    "................"], "rusted_buckle")
sprite([
    "................",
    "............kk..",
    "...........klk..",
    "..........klmk..",
    ".........kmlmk..",
    "........kmlmdk..",
    ".......kmlmrk...",
    "......kolmrdk...",
    ".....krmmrdk....",
    "....kormrdk.....",
    "...kkrdddkk.....",
    "..kdk.kok.......",
    "..kk..kk........",
    "................",
    "................",
    "................"], "broken_spearhead")
# the badge: a disc of tarnished bronze with the Ward's tower in silver, a pin loop at the top
sprite([
    "................",
    "......kkkk......",
    ".....kt..tk.....",
    "....kkkkkkkk....",
    "...kggGGGGggk...",
    "..kgGSkSkSkGgk..",
    "..kGgSSSSSSgGk..",
    "..kGgkSSSSkgGk..",
    "..kgGkStkSkGgk..",
    "..kggkStkSkggk..",
    "..kgGkSSSSkgGk..",
    "...kgkSSSSkgk...",
    "....kggGGggk....",
    ".....kkkkkk.....",
    "................",
    "................"], "wardens_badge")
# the broken spear's item: the snapped shaft with its binding
sprite([
    "................",
    "...........bb...",
    "..........bwk...",
    ".........bwk....",
    "........bwk.....",
    ".......bwk......",
    "......sSk.......",
    ".....tsk........",
    "....bwk.........",
    "...bwk..........",
    "..bwk...........",
    ".bwk............",
    ".kk.............",
    "................",
    "................",
    "................"], "broken_spear")

# ---------------------------------------------------------------- loot
item = lambda name, weight, lo=1, hi=1: {"type": "minecraft:item", "name": name, "weight": weight} | (
    {"modifier": [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]} if hi > 1 else {})
L = D / "mechanical/loot_table"
# brushing the clearing's dirt: mostly the watch's rubbish, rarely a badge
w(L / "archaeology/wardens_clearing.json", {"type": "minecraft:archaeology", "pools": [{"rolls": 1, "entries": [
    item(S + "rusted_arrowhead", 10), item(S + "rusted_buckle", 6), item(S + "broken_spearhead", 4), item(M + "flint", 4), item(M + "bone", 3),
    item(M + "iron_nugget", 3), item(S + "copper_coin", 2), item(S + "wardens_badge", 1)]}], "random_sequence": S + "archaeology/wardens_clearing"})
# round a post's fire: more of their gear, badges more often
w(L / "archaeology/wardens_post.json", {"type": "minecraft:archaeology", "pools": [{"rolls": 1, "entries": [
    item(S + "rusted_arrowhead", 6), item(S + "rusted_buckle", 6), item(S + "broken_spearhead", 5), item(M + "charcoal", 3), item(S + "copper_coin", 3),
    item(S + "wardens_badge", 4)]}], "random_sequence": S + "archaeology/wardens_post"})
# the barrow's chest: little, and their badges
w(L / "chests/wardens_barrow.json", {"type": "minecraft:chest", "pools": [
    {"rolls": 1, "entries": [item(S + "wardens_badge", 1, 2, 3)]},
    {"rolls": {"type": "minecraft:uniform", "min": 2, "max": 4}, "entries": [
        item(S + "rusted_arrowhead", 8, 2, 5), item(S + "broken_spearhead", 5), item(S + "rusted_buckle", 5, 1, 2), item(S + "copper_coin", 6, 2, 6),
        item(S + "silver_coin", 2), item(M + "iron_nugget", 5, 2, 5), item(M + "candle", 3), item(M + "bone", 4, 1, 3)]}],
    "random_sequence": S + "chests/wardens_barrow"})


def drops(block, entry):
    w(L / f"blocks/{block}.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [entry], "condition": {"type": "minecraft:survives_explosion"}}],
                                   "random_sequence": S + f"blocks/{block}"})


drops("parched_earth", {"type": "minecraft:item", "name": S + "parched_earth"})
drops("rusted_lantern", {"type": "minecraft:item", "name": S + "rusted_lantern"})
drops("broken_spear", {"type": "minecraft:item", "name": M + "stick"})
drops("hewn_stump", {"type": "minecraft:alternatives", "children": [
    {"type": "minecraft:item", "name": (M if wood == "oak" else S) + f"{wood}_log",
     "condition": {"type": "minecraft:match_block", "blocks": S + "hewn_stump", "state": {"wood": wood}}} for wood in WOODS]})
w(L / "blocks/lichen.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": S + "lichen",
    "condition": "minecraft:tool/can_shear"}]}],
    "random_sequence": S + "blocks/lichen"})

# ---------------------------------------------------------------- tags


def tag(path, *values):
    p = D / path
    t = json.loads(p.read_text(encoding="utf-8")) if p.exists() else {"values": []}
    for v in values:
        if v not in t["values"]:
            t["values"].append(v)
    w(p, t)


tag("minecraft/tags/block/dirt.json", S + "parched_earth")
tag("minecraft/tags/block/mineable/shovel.json", S + "parched_earth", S + "suspicious_coarse_dirt")
tag("minecraft/tags/block/mineable/axe.json", S + "hewn_stump", S + "broken_spear")
tag("minecraft/tags/block/mineable/pickaxe.json", S + "rusted_lantern")

# ---------------------------------------------------------------- lang
LANG = A / "lang/en_us.json"
lang = json.loads(LANG.read_text(encoding="utf-8"))
lang.update({
    "place.mechanical.wardens_clearing": "The Wardens' Clearing",
    "block.mechanical.parched_earth": "Parched Earth",
    "block.mechanical.hewn_stump": "Hewn Stump",
    "block.mechanical.lichen": "Lichen",
    "block.mechanical.rusted_lantern": "Rusted Lantern",
    "block.mechanical.broken_spear": "Broken Spear",
    "block.mechanical.suspicious_coarse_dirt": "Suspicious Coarse Dirt",
    "item.mechanical.rusted_arrowhead": "Rusted Arrowhead",
    "item.mechanical.rusted_buckle": "Rusted Buckle",
    "item.mechanical.broken_spearhead": "Broken Spearhead",
    "item.mechanical.wardens_badge": "Warden's Badge",
    "item.mechanical.wardens_badge.lore": "The tower of the Ward, worn smooth. Somebody might want this back.",
    # the barrow's inscription, three signs of four lines
    "sign.mechanical.wardens_barrow.0.0": "HERE LIE",
    "sign.mechanical.wardens_barrow.0.1": "THE LAST",
    "sign.mechanical.wardens_barrow.0.2": "WARDENS",
    "sign.mechanical.wardens_barrow.0.3": "OF THE WARD",
    "sign.mechanical.wardens_barrow.1.0": "No one came",
    "sign.mechanical.wardens_barrow.1.1": "to relieve",
    "sign.mechanical.wardens_barrow.1.2": "them, so",
    "sign.mechanical.wardens_barrow.1.3": "they stayed.",
    "sign.mechanical.wardens_barrow.2.0": "They kept",
    "sign.mechanical.wardens_barrow.2.1": "the watch",
    "sign.mechanical.wardens_barrow.2.2": "to the last",
    "sign.mechanical.wardens_barrow.2.3": "of them.",
})
LANG.write_text(json.dumps(lang, indent=2, ensure_ascii=True) + "\n", encoding="utf-8", newline="\n")
print("wardens clearing ok")
