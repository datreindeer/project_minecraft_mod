"""Block models, blockstates, item definitions and textures for the seven walled-town job-site blocks (Iron Age):
bread_oven (baker), ale_keg (innkeeper), herb_table (herbalist), apiary_bench (beekeeper),
counting_table (moneychanger), goldsmiths_bench (goldsmith), music_stand (minstrel).

Every model faces NORTH (front at z=0); the blockstate turns it by `facing` like gen_p8smith.py table().
Vanilla textures are reused where they fit; the rest is painted here into textures/block/<id>_*.png
(16x16, opaque). UVs are the vanilla automatic ones (from the element position) unless a face maps a painted region.
Java, recipes, loot and lang live elsewhere.
Run: python scripts/gen_town_jobsite_models.py"""
import json
import math
from pathlib import Path

from PIL import Image

A = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical"
B = "mechanical:block/"
V = "minecraft:block/"
FACES = ("north", "south", "east", "west", "up", "down")


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


# ---------------------------------------------------------------- painting
def rgb(c):
    return c if isinstance(c, tuple) else (int(c[0:2], 16), int(c[2:4], 16), int(c[4:6], 16))


def h(x, y, salt):
    """Deterministic per-pixel hash 0..1 (same as gen_p8_textures.py)."""
    n = (x * 374761393 + y * 668265263 + salt * 2147483647) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) % 10000) / 10000


def vn(x, y, salt, cell=4):
    """Tiling value noise 0..1 (wraps at 16)."""
    gx, gy = x / cell, y / cell
    x0, y0 = int(math.floor(gx)), int(math.floor(gy))
    fx, fy = gx - x0, gy - y0
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    n = 16 // cell

    def g(i, j):
        return h(i % n, j % n, salt)
    a = g(x0, y0) + (g(x0 + 1, y0) - g(x0, y0)) * fx
    b = g(x0, y0 + 1) + (g(x0 + 1, y0 + 1) - g(x0, y0 + 1)) * fx
    return a + (b - a) * fy


def ramp(cols, t):
    cols = [rgb(c) for c in cols]
    t = max(0.0, min(0.999, t)) * (len(cols) - 1)
    i = int(t)
    a, b, f = cols[i], cols[i + 1], t - i
    return tuple(round(a[k] + (b[k] - a[k]) * f) for k in range(3))


def mix(c1, c2, f):
    c1, c2 = rgb(c1), rgb(c2)
    return tuple(round(c1[k] + (c2[k] - c1[k]) * f) for k in range(3))


def shade(c, f):
    return tuple(max(0, min(255, round(v * f))) for v in rgb(c))


class Tex:
    def __init__(self, name):
        self.name = name
        self.img = Image.new("RGBA", (16, 16), (0, 0, 0, 255))

    def put(self, x, y, c):
        if 0 <= x < 16 and 0 <= y < 16:
            self.img.putpixel((x, y), rgb(c) + (255,))

    def get(self, x, y):
        return self.img.getpixel((x % 16, y % 16))[:3]

    def rect(self, x0, y0, x1, y1, c):
        for y in range(y0, y1):
            for x in range(x0, x1):
                self.put(x, y, c(x, y) if callable(c) else c)

    def grid(self, x0, y0, rows, pal):
        """Paint a character grid at (x0, y0); characters missing from pal are left as they are."""
        for j, row in enumerate(rows):
            for i, ch in enumerate(row):
                if ch in pal:
                    self.put(x0 + i, y0 + j, pal[ch])

    def save(self):
        p = A / "textures/block" / f"{self.name}.png"
        p.parent.mkdir(parents=True, exist_ok=True)
        self.img.save(p)
        return B + self.name


def noise_tex(name, cols, salt, cell=4, fine=0.35):
    t = Tex(name)
    t.rect(0, 0, 16, 16, lambda x, y: ramp(cols, vn(x, y, salt, cell) * (1 - fine) + h(x, y, salt + 7) * fine))
    return t


# ---------------------------------------------------------------- model elements
def auto_uv(f, a, b):
    x0, y0, z0 = a
    x1, y1, z1 = b
    uv = {"north": [16 - x1, 16 - y1, 16 - x0, 16 - y0], "south": [x0, 16 - y1, x1, 16 - y0],
          "west": [z0, 16 - y1, z1, 16 - y0], "east": [16 - z1, 16 - y1, 16 - z0, 16 - y0],
          "up": [x0, z0, x1, z1], "down": [x0, 16 - z1, x1, 16 - z0]}[f]
    # parts that stick out of the block: slide the window back onto the texture, same size
    for i in (0, 1):
        lo, hi = uv[i], uv[i + 2]
        if lo < 0:
            uv[i], uv[i + 2] = 0, hi - lo
        elif hi > 16:
            uv[i], uv[i + 2] = lo - (hi - 16), 16
    return uv


def E(frm, to, tex, skip=(), only=None, uv=None, rot=None, light=None, frot=None, shade=True):
    """One cuboid. tex: '#key' or {face: '#key', '*': default}; uv: {face: [u1,v1,u2,v2]} overrides the automatic UV;
    rot: (origin, axis, angle); frot: {face: 90|180|270}. Faces lying on the block boundary get a cullface."""
    faces = {}
    for f in FACES:
        if f in skip or (only and f not in only):
            continue
        t = tex if isinstance(tex, str) else tex.get(f, tex.get("*"))
        if t is None:
            continue
        d = {"uv": [round(v, 4) for v in ((uv or {}).get(f) or auto_uv(f, frm, to))], "texture": t}
        if frot and f in frot:
            d["rotation"] = frot[f]
        edge = {"north": frm[2] == 0, "south": to[2] == 16, "west": frm[0] == 0, "east": to[0] == 16,
                "down": frm[1] == 0, "up": to[1] == 16}[f]
        if edge and not rot:
            d["cullface"] = f
        faces[f] = d
    e = {"from": [round(v, 4) for v in frm], "to": [round(v, 4) for v in to], "faces": faces}
    if rot:
        e["rotation"] = {"origin": rot[0], "axis": rot[1], "angle": rot[2]}
    if light:
        e["light_emission"] = light
    if not shade:
        e["shade"] = False
    for v in e["from"] + e["to"]:
        assert -16 <= v <= 32, e
    if rot:
        assert rot[2] in (-45, -22.5, 0, 22.5, 45), rot
    return e


def write_block(bid, textures, elements):
    textures = {"particle": textures.pop("particle"), **textures}
    used = {f["texture"][1:] for e in elements for f in e["faces"].values()}
    missing = used - set(textures)
    assert not missing, (bid, missing)
    w(A / f"models/block/{bid}.json", {"parent": "minecraft:block/block", "textures": textures, "elements": elements})
    w(A / f"blockstates/{bid}.json", {"variants": {f"facing={f}": {"model": B + bid, **({"y": y} if y else {})}
                                                   for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    w(A / f"items/{bid}.json", {"model": {"type": "minecraft:model", "model": B + bid}})


# ================================================================ bread_oven
def bread_oven():
    clay = noise_tex("bread_oven_clay", ["8a583a", "966242", "a26d4a", "ad7852", "b8835c"], 11, 4, 0.3)
    for x, y in ((12, 2), (3, 8), (8, 6), (14, 13), (1, 14)):
        clay.put(x, y, "c99c6e")
    clay = clay.save()

    soot = Tex("bread_oven_soot")
    soot.rect(0, 0, 16, 16, lambda x, y: mix(ramp(["120c0a", "1d1310", "2a1b14", "382416"], vn(x, y, 21, 4) * 0.6 + h(x, y, 22) * 0.4),
                                            "b4501c", max(0, (y - 9) / 7) ** 1.6 * (0.55 + 0.45 * h(x, y, 23))))
    soot = soot.save()

    emb = Tex("bread_oven_embers")
    for y in range(16):
        for x in range(16):
            c = ramp(["2a2422", "3a3230", "4c4340", "605652"], h(x, y, 31) * 0.6 + vn(x, y, 32, 4) * 0.4)
            hot = vn(x, y, 33, 4) * 0.7 + h(x, y, 34) * 0.3
            if hot > 0.4:
                c = ramp(["6a1e0c", "b03a14", "e8661c", "ffa63a", "ffe07a"], (hot - 0.4) * 1.8)
            emb.put(x, y, c)
    emb = emb.save()

    arch = Tex("bread_oven_arch")     # fire-darkened brick seen edge-on: mostly brick, thin mortar joints
    arch.rect(0, 0, 16, 16, lambda x, y: ramp(["5a2418", "74301e", "8c3c26", "a24a30"], h(x // 2, y // 3, 43) * 0.6 + h(x, y, 44) * 0.4))
    for y in range(16):
        for x in range(16):
            if y % 3 == 2 or (x + (y // 3) * 2) % 5 == 0:
                arch.put(x, y, mix(arch.get(x, y), "8a8276", 0.55))
    arch = arch.save()
    crust = noise_tex("bread_oven_crust", ["7c4416", "985a24", "b26e30", "c8863e", "dba04e"], 41, 2, 0.45).save()
    crumb = noise_tex("bread_oven_crumb", ["d2a670", "e2bc86", "efd2a0", "f6e2b8"], 42, 2, 0.5).save()

    t = {"particle": clay, "clay": clay, "soot": soot, "embers": emb, "crust": crust, "crumb": crumb,
         "stone": V + "stone_bricks", "brick": arch, "peel": V + "stripped_oak_log", "handle": V + "oak_planks"}
    S = {"*": "#soot"}
    els = [
        E([0, 0, 0], [16, 3, 16], "#stone"),                                  # stone plinth, a ledge at the front
        # the oven: lower walls around the mouth, stepped into a dome
        E([1, 3, 3], [5, 9, 14], {"*": "#clay", "east": "#soot"}, skip=("down",)),
        E([11, 3, 3], [15, 9, 14], {"*": "#clay", "west": "#soot"}, skip=("down",)),
        E([2, 3, 14], [14, 9, 15], "#clay", only=("south", "east", "west", "up")),
        E([5, 8, 3], [11, 9, 14], {"*": "#clay", "down": "#soot"}, skip=("east", "west", "south")),
        E([5, 7, 3], [6, 8, 15], {"*": "#clay", "east": "#soot", "down": "#soot"}, only=("north", "east", "down")),
        E([10, 7, 3], [11, 8, 15], {"*": "#clay", "west": "#soot", "down": "#soot"}, only=("north", "west", "down")),
        E([5, 3, 9], [11, 8, 15], S, only=("north",)),                        # back of the baking chamber
        E([5, 3, 3], [11, 3.5, 9], "#embers", only=("up", "north"), light=10),  # glowing bed of embers
        E([6.75, 3.5, 6], [9.25, 4.5, 8.5], "#crust", skip=("down",)),         # a loaf baking at the back
        E([7.25, 4.5, 6.5], [8.75, 4.9, 8], "#crust", skip=("down",)),
        E([2, 9, 5], [14, 12, 13], "#clay", skip=("down",)),                 # dome courses with rounded corners
        E([3, 9, 4], [13, 12, 5], "#clay", skip=("down", "south")),
        E([3, 9, 13], [13, 12, 14], "#clay", skip=("down", "north")),
        E([4, 12, 7], [12, 14, 11], "#clay", skip=("down",)),
        E([5, 12, 6], [11, 14, 7], "#clay", skip=("down", "south")),
        E([5, 12, 11], [11, 14, 12], "#clay", skip=("down", "north")),
        E([6, 14, 7.5], [10, 15, 10.5], "#clay", skip=("down",)),
        # brick arch framing the mouth
        E([4, 3, 2.5], [5, 8, 3], "#brick", skip=("south", "down")),
        E([11, 3, 2.5], [12, 8, 3], "#brick", skip=("south", "down")),
        E([5, 7, 2.5], [6, 9, 3], "#brick", skip=("south", "west")),
        E([10, 7, 2.5], [11, 9, 3], "#brick", skip=("south", "east")),
        E([6, 8, 2.5], [10, 9.5, 3], "#brick", skip=("south",)),
        E([7.25, 9.5, 2.5], [8.75, 10, 3], "#brick", skip=("south", "down")),  # keystone
        # flue at the back, soot in its mouth
        E([9, 11, 10.25], [12.25, 16, 13.25], {"*": "#brick", "up": "#soot"}, skip=("down",)),
        E([8.75, 15, 10], [12.5, 15.75, 13.5], "#brick", skip=("up",)),    # a lip under the top course
        # two loaves cooling on the ledge
        E([1, 3, 0.5], [5, 4.5, 2.5], "#crust", skip=("down",)),
        E([1.5, 4.5, 1], [4.5, 5, 2], "#crust", skip=("down",)),
        E([2, 5, 1.25], [2.5, 5.1, 1.75], "#crumb", only=("up",)),           # scored cuts
        E([3, 5, 1.25], [3.5, 5.1, 1.75], "#crumb", only=("up",)),
        E([4, 5, 1.25], [4.25, 5.1, 1.75], "#crumb", only=("up",)),
        E([11, 3, 0.5], [14, 4.25, 3], "#crust", skip=("down",), rot=([12.5, 3, 1.75], "y", 22.5)),
        E([11.5, 4.25, 1], [13.5, 4.75, 2.5], "#crust", skip=("down",), rot=([12.5, 3, 1.75], "y", 22.5)),
        E([12.25, 4.75, 1.25], [12.75, 4.85, 2.25], "#crumb", only=("up",), rot=([12.5, 3, 1.75], "y", 22.5)),
        # a wooden peel leaning on the west wall
        E([0.25, 3, 4], [1, 8, 8], "#peel", skip=("down",), rot=([0.6, 3, 6], "x", 22.5)),
        E([0.375, 8, 5.5], [0.875, 15, 6.5], "#handle", rot=([0.6, 3, 6], "x", 22.5)),
    ]
    write_block("bread_oven", t, els)


# ================================================================ ale_keg
# keg cross-section: a stepped octagon, three non-overlapping columns (x0, x1, y0, y1)
KEG = ((5, 11, 2, 13), (3.5, 5, 3, 12), (11, 12.5, 3, 12), (2.5, 3.5, 4.5, 10.5), (12.5, 13.5, 4.5, 10.5))


def ale_keg():
    oak = ["6a4426", "7c5230", "8e6038", "a06e42", "b27e4c"]
    st = Tex("ale_keg_staves")         # staves run along u (the keg's length)
    seams = (0, 3, 5, 8, 11, 13)
    for y in range(16):
        k = max(s for s in seams if s <= y)
        base = h(k, 0, 51)
        for x in range(16):
            c = ramp(oak, 0.25 + base * 0.45 + (h(x // 3, y, 52) - 0.5) * 0.25 + (y - k == 0) * 0.15)
            if h(x, y, 53) > 0.93:
                c = shade(c, 0.8)
            st.put(x, y, c)
        if y in seams:
            for x in range(16):
                st.put(x, y, mix(st.get(x, y), "4a2c16", 0.65))
    staves = st.save()

    hd = Tex("ale_keg_head")           # the round head, laid out for the north/south faces' automatic UV
    def inside(u, v):
        x, y = 16 - u - 0.5, 16 - v - 0.5
        return any(x0 <= x <= x1 and y0 <= y <= y1 for x0, x1, y0, y1 in KEG)
    for v in range(16):
        for u in range(16):
            plank = u // 3
            c = ramp(oak, 0.5 + h(plank, 1, 54) * 0.35 + (h(u, v, 55) - 0.5) * 0.2)
            if u % 3 == 0:
                c = shade(c, 0.78)
            edge = inside(u, v) and not all(inside(u + du, v + dv) for du, dv in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            if edge:
                c = shade(c, 0.62)
            hd.put(u, v, c)
    hd.grid(7, 5, [".m.", "m.m", ".m."], {"m": "4a2c16"})   # the brewer's burnt mark
    head = hd.save()

    hoop = Tex("ale_keg_hoop")
    hoop.rect(0, 0, 16, 16, lambda x, y: ramp(["26262a", "36363c", "46464e", "565660"], h(x, y, 61) * 0.5 + vn(x, y, 62, 4) * 0.5))
    for x, y in ((2, 3), (9, 3), (5, 11), (13, 10), (1, 14), (11, 15), (6, 7), (14, 5)):
        hoop.put(x, y, "8a8a94")
        hoop.put(x, y + 1, "1c1c20")
    hoop = hoop.save()

    brass = noise_tex("ale_keg_brass", ["6a4a14", "966c24", "c09436", "e0b850", "f4d878"], 63, 2, 0.5).save()
    foam = Tex("ale_keg_foam")
    foam.rect(0, 0, 16, 16, lambda x, y: ramp(["c8b48a", "e4d6b4", "f2e8d0", "fffaee"], 0.3 + vn(x, y, 64, 2) * 0.5 + h(x, y, 65) * 0.3))
    foam = foam.save()

    t = {"particle": staves, "staves": staves, "head": head, "hoop": hoop, "brass": brass, "foam": foam,
         "cradle": V + "spruce_planks", "tapwood": V + "dark_oak_planks", "mug": V + "stripped_spruce_log"}
    Z0, Z1 = 1, 15
    els = []
    # cradle: two cross beams with chocks hugging the keg
    for z in (2.5, 11.5):
        els.append(E([1, 0, z], [15, 2, z + 2.5], "#cradle"))
        els.append(E([1.5, 2, z], [3.25, 5.5, z + 2.5], "#cradle", skip=("down",)))
        els.append(E([12.75, 2, z], [14.5, 5.5, z + 2.5], "#cradle", skip=("down",)))
    # the keg body: staves, heads at both ends
    for x0, x1, y0, y1 in KEG:
        els.append(E([x0, y0, Z0], [x1, y1, Z1], {"*": "#staves", "north": "#head", "south": "#head"},
                     frot={"up": 90, "down": 90}))
    # iron hoops: the same octagon a quarter pixel proud
    for z0, z1 in ((1.5, 2.5), (5, 6), (10, 11), (13.5, 14.5)):
        for i, (x0, x1, y0, y1) in enumerate(KEG):
            dz = (i + 1) // 2 * 0.02     # outer columns a hair narrower, so the ring faces never share a plane
            els.append(E([x0 - 0.25, y0 - 0.25, z0 + dz], [x1 + 0.25, y1 + 0.25, z1 - dz], "#hoop",
                         frot={"up": 90, "down": 90}))
    # tap at the front: wooden spigot, brass valve key, spout
    els += [
        E([7, 5.5, -0.5], [9, 7.5, 1], "#tapwood", skip=("south",)),
        E([7.5, 4, -0.5], [8.5, 5.5, 0.5], "#brass", skip=("up",)),
        E([7.5, 7.5, 0], [8.5, 8.25, 0.5], "#brass", skip=("down",)),
        E([6.5, 8.25, 0], [9.5, 8.75, 0.5], "#brass"),
    ]
    # a tankard of ale on top, foam on it
    els += [
        E([6, 13, 8.5], [9, 15.5, 11.5], {"*": "#mug", "up": "#foam"}, skip=("down",)),
        E([5.75, 13.5, 8.25], [9.25, 14, 11.75], "#hoop", skip=("down", "up")),
        E([5.75, 14.75, 8.25], [9.25, 15.25, 11.75], "#hoop"),
        E([6.25, 15.5, 8.75], [8.75, 16, 11.25], "#foam", skip=("down",)),
        E([9, 14, 9.5], [10, 14.5, 10.5], "#mug", skip=("west",)),
        E([10, 13.5, 9.5], [10.5, 15, 10.5], "#mug"),
        E([9, 15, 9.5], [10, 15.5, 10.5], "#mug", skip=("west",)),
    ]
    write_block("ale_keg", t, els)


# ================================================================ herb_table
HERBS = {"mint": 0, "sage": 4, "lavender": 8, "chamomile": 12}   # stripe x in herb_table_herbs


def herb_table():
    hb = Tex("herb_table_herbs")
    pal = {"mint": ["24481c", "336a26", "4a8a32", "6aaa44", "8cc860"], "sage": ["4a5a48", "60725c", "7a8c72", "94a688", "b0c0a2"],
           "lavender": ["2e4a2a", "466640", "5e8052", "6a7e5c", "7a8a6a"], "chamomile": ["2e4a1c", "3e6226", "527a30", "68903c", "80a84a"]}
    for name, sx in HERBS.items():
        for y in range(16):
            for x in range(sx, sx + 4):
                if y == 0:
                    c = ramp(["4a4424", "5e5630", "6e6838"], h(x, y, 71))     # cut stems
                elif y < 2:
                    c = ramp(["a88a52", "c4a668", "d8bc80"], h(x, y, 72))     # the tie
                elif y == 2:
                    c = ramp(["4a4424", "5e5630", "6e6838"], h(x, y, 71))
                else:
                    c = ramp(pal[name], h(x, y, 73 + sx) * 0.7 + vn(x, y, 74, 2) * 0.3)
                    r = h(x, y, 75 + sx)
                    if name == "lavender" and r > 0.3:
                        c = ramp(["4e3a7a", "6a4ea0", "8a6cc4", "a890dc"], h(x, y, 76))
                    if name == "chamomile" and r > 0.72:
                        c = "f2f0e2" if r < 0.9 else "f0c42e"
                hb.put(x, y, c)
    herbs = hb.save()

    wk = Tex("herb_table_wicker")      # over-under weave
    for y in range(16):
        for x in range(16):
            horiz = ((x // 2) + (y // 2)) % 2 == 0
            k = (x % 2) if horiz else (y % 2)
            wk.put(x, y, ramp(["6a4c24", "8a6a38", "a8864c", "c4a264"], 0.25 + k * 0.35 + h(x, y, 77) * 0.35))
    wicker = wk.save()

    pt = Tex("herb_table_parts")
    pt.rect(0, 0, 16, 16, lambda x, y: ramp(["6e6a64", "848078", "9a968e"], h(x, y, 78)))
    pt.grid(0, 0, ["rrrr", "rppr", "rpPr", "rrrr"], {"r": "9e9a92", "p": "4a6a2a", "P": "6a8a3a"})   # mortar: ground herbs
    pt.rect(4, 0, 8, 4, lambda x, y: ramp(["9c7a4e", "b49064", "c8a67a"], h(x, y, 79)))            # cork
    pt.rect(8, 0, 16, 8, lambda x, y: ramp(["2c5a4a", "3a7260", "4c8a74", "64a088"], h(x, y, 80) * 0.6 + vn(x, y, 81, 2) * 0.4))
    pt.rect(0, 8, 16, 16, lambda x, y: ramp(["8a4a2c", "9e5634", "b0643c", "bc7046"], h(x, y, 82) * 0.6 + vn(x, y, 83, 2) * 0.4))
    for x in range(16):
        pt.put(x, 11, "6a3420")   # a painted band round the terracotta jar
        pt.put(x, 3, "24483c")    # and round the glazed one
    parts = pt.save()

    t = {"particle": V + "oak_planks", "top": V + "oak_planks", "leg": V + "stripped_oak_log", "herbs": herbs, "wicker": wicker,
         "parts": parts, "stone": V + "stone", "board": V + "birch_planks", "iron": V + "iron_block", "dark": V + "dark_oak_planks",
         "twine": V + "oak_planks"}
    els = [E([0, 8, 0], [16, 10, 16], "#top")]
    for x, z in ((0.5, 0.5), (13.5, 0.5), (0.5, 13.5), (13.5, 13.5)):
        els.append(E([x, 0, z], [x + 2, 8, z + 2], "#leg", skip=("up",)))
    els.append(E([1, 2, 1], [15, 3, 15], "#top"))                                          # shelf
    # drying rack: two posts and a beam at the back, four bundles hung head down
    els += [E([0.5, 10, 12.5], [2, 16, 14], "#leg", skip=("down",)), E([14, 10, 12.5], [15.5, 16, 14], "#leg", skip=("down",)),
            E([0, 14.5, 12.75], [16, 15.75, 13.75], "#leg")]
    for cx, herb in ((3.75, "mint"), (6.5, "lavender"), (9.5, "sage"), (12.25, "chamomile")):
        sx = HERBS[herb]

        def u(wd, v0, hgt, sx=sx):
            return [sx, v0, sx + wd, v0 + hgt]
        els += [
            E([cx - 0.25, 14, 13], [cx + 0.25, 14.5, 13.5], "#twine", skip=("up", "down")),
            E([cx - 0.75, 13, 12.5], [cx + 0.75, 14, 14], "#herbs", uv={f: u(1.5, 0, 1) for f in ("north", "south", "east", "west")},
              skip=("down",)),                                                         # stems and tie
            E([cx - 1.375, 11.25, 11.875], [cx + 1.375, 13, 14.625], "#herbs",
              uv={**{f: u(2.75, 3, 1.75) for f in ("north", "south", "east", "west")}, "up": u(2.75, 5, 2.75), "down": u(2.75, 8, 2.75)}),
            E([cx - 0.875, 10.5, 12.375], [cx + 0.875, 11.25, 14.125], "#herbs",
              uv={**{f: u(1.75, 11, 0.75) for f in ("north", "south", "east", "west")}, "down": u(1.75, 12, 1.75)}, skip=("up",)),
        ]
    # mortar and pestle
    els += [
        E([1.5, 10, 1.5], [5, 12, 5], {"*": "#stone", "up": "#parts"}, uv={"up": [0, 0, 4, 4]}, skip=("down",)),
        E([1.25, 11.25, 1.25], [5.25, 11.75, 5.25], "#stone", skip=("up",)),             # a raised band
        E([2.75, 11, 2.75], [3.75, 15.5, 3.75], "#board", rot=([3.25, 11, 3.25], "z", -22.5)),
    ]
    # cutting board with chopped leaves and a knife
    els += [
        E([6.5, 10, 1], [12.5, 10.75, 6], "#board", skip=("down",)),
        E([7.5, 10.75, 1.75], [9.5, 11, 3.25], "#herbs", uv={"up": [0, 4, 2, 5.5]}, skip=("down",)),
        E([9.25, 10.75, 2.5], [11, 11.05, 3.75], "#herbs", uv={"up": [4, 6, 5.75, 7.25]}, skip=("down",)),
        E([7, 10.75, 4.25], [10, 10.95, 5], "#iron", skip=("down",)),
        E([10, 10.75, 4.25], [11.75, 11.15, 5], "#dark", skip=("down",)),
    ]
    # clay jars: a terracotta one with a cork, a small green-glazed one
    J = {f: [0, 9, 3, 12.5] for f in ("north", "south", "east", "west")}
    G = {f: [8, 2, 10, 4.5] for f in ("north", "south", "east", "west")}
    els += [
        E([1.5, 10, 7.5], [4.5, 13.5, 10.5], "#parts", uv={**J, "up": [0, 9, 3, 12]}, skip=("down",)),
        E([2, 13.5, 8], [4, 14, 10], "#parts", uv={f: [1, 13, 3, 13.5] for f in FACES}, skip=("down",)),
        E([2.25, 14, 8.25], [3.75, 14.75, 9.75], "#parts", uv={f: [4, 0, 5.5, 1.5] for f in FACES}, skip=("down",)),
        E([12.5, 10, 8], [14.5, 12.5, 10], "#parts", uv={**G, "up": [8, 4, 10, 6]}, skip=("down",)),
        E([12.75, 12.5, 8.25], [14.25, 13, 9.75], "#parts", uv={f: [5, 1, 6.5, 2.5] for f in FACES}, skip=("down",)),
    ]
    # under the table: a basket of cut herbs and a jar
    els += [
        E([2, 3, 3], [8, 6, 9], "#wicker", skip=("down",)),
        E([2.5, 6, 3.5], [7.5, 6.5, 8.5], "#herbs", uv={"up": [0, 4, 4, 9], "north": [0, 4, 4, 4.5], "south": [0, 5, 4, 5.5],
                                                         "east": [4, 4, 8, 4.5], "west": [12, 4, 16, 4.5]}, skip=("down",)),
        E([10, 3, 6], [13, 6.5, 9], "#parts", uv={**{f: [4, 9, 7, 12.5] for f in ("north", "south", "east", "west")}, "up": [4, 9, 7, 12]},
          skip=("down",)),
    ]
    write_block("herb_table", t, els)


# ================================================================ apiary_bench
def apiary_bench():
    sk = Tex("apiary_bench_skep")      # coiled straw rope: one coil per pixel row, twisted strands, binding cane
    for y in range(16):
        coil, low = y // 2, y % 2
        for x in range(16):
            strand = (x + coil * 3 + low) % 4 == 0       # the twist of the straw rope
            t = 0.78 - low * 0.28 - strand * 0.15 + (h(x, y, 91) - 0.5) * 0.15
            c = ramp(["6e5018", "94722a", "b8963e", "d4b456", "ead078"], t)
            if (x + coil * 5) % 8 == 0 and low:
                c = ramp(["7a5c22", "8a6a28"], h(x, y, 92))     # binding cane stitch between coils
            sk.put(x, y, c)
    skep = sk.save()
    door = Tex("apiary_bench_skep_door")
    door.img = sk.img.copy()
    door.grid(7, 14, ["oo", "xx"], {"o": "3a2810", "x": "140e08"})
    door.grid(6, 15, ["o", ], {"o": "5a4018"})
    door.grid(9, 15, ["o", ], {"o": "5a4018"})
    door = door.save()
    pot = Tex("apiary_bench_pot")
    pot.rect(0, 0, 16, 16, lambda x, y: ramp(["7c4024", "94502e", "a85e36", "b86c40"], h(x, y, 93) * 0.6 + vn(x, y, 94, 2) * 0.4))
    for x in range(16):        # honey run down from the rim
        drip = 1 + int(h(x, 0, 95) * 4) if h(x, 1, 96) > 0.45 else 1
        for y in range(drip):
            pot.put(x, y, ramp(["c87a10", "e8a020", "f8c040"], h(x, y, 97)))
    pot = pot.save()

    t = {"particle": skep, "skep": skep, "door": door, "pot": pot, "honey": V + "honey_block_top", "wood": V + "spruce_planks",
         "leg": V + "stripped_spruce_log", "dip": V + "stripped_oak_log"}
    els = [
        E([0, 5, 3], [16, 7, 14], "#wood"),
        E([1, 0, 3.5], [3, 5, 13.5], "#leg", skip=("up",)),
        E([13, 0, 3.5], [15, 5, 13.5], "#leg", skip=("up",)),
        E([3, 1.5, 8], [13, 2.5, 9], "#leg", skip=("east", "west")),
        E([4.5, 0, 5], [9.5, 1, 10], "#skep", skip=("down",)),           # a coil of straw rope for the next skep
        E([5, 1, 5.5], [9, 1.75, 9.5], "#skep", skip=("down",)),
    ]

    def skep_layers(layers, door_uv, rot=None):
        return [E(a, b, {"*": "#skep", "north": "#door" if i == 0 else "#skep"}, uv={"north": door_uv} if i == 0 else None,
                  skip=("down",), rot=rot) for i, (a, b) in enumerate(layers)]
    # the big skep with a landing board, the smaller one turned a little
    els += skep_layers([([1.5, 7, 5.5], [7.5, 9.5, 11.5]), ([2, 9.5, 6], [7, 11.5, 11]), ([2.5, 11.5, 6.5], [6.5, 13, 10.5]),
                        ([3.25, 13, 7.25], [5.75, 14, 9.75]), ([4, 14, 8], [5, 14.5, 9])], [5, 13.5, 11, 16])
    els.append(E([3.25, 7, 4.75], [5.75, 7.4, 5.5], "#wood", skip=("down", "south")))
    r = ([12, 7, 10], "y", 22.5)
    els += skep_layers([([9.5, 7, 7.5], [14.5, 9, 12.5]), ([10, 9, 8], [14, 10.75, 12]), ([10.5, 10.75, 8.5], [13.5, 12, 11.5]),
                        ([11.25, 12, 9.25], [12.75, 12.75, 10.75])], [5.5, 14, 10.5, 16], r)
    # honey pot with a dipper
    d = ([12.5, 9.5, 4.75], "x", -22.5)
    els += [
        E([11.25, 7, 3.5], [13.75, 9.25, 6], "#pot", skip=("down",)),
        E([11, 9.25, 3.25], [14, 10, 3.75], "#pot", skip=("down",)),
        E([11, 9.25, 5.75], [14, 10, 6.25], "#pot", skip=("down",)),
        E([11, 9.25, 3.75], [11.5, 10, 5.75], "#pot", skip=("down", "north", "south")),
        E([13.5, 9.25, 3.75], [14, 10, 5.75], "#pot", skip=("down", "north", "south")),
        E([11.5, 9.25, 3.75], [13.5, 9.65, 5.75], "#honey", only=("up",)),
        E([12.25, 9.5, 4.5], [12.75, 13.5, 5], "#dip", rot=d),
        E([12.125, 13.5, 4.375], [12.875, 14, 5.125], "#dip", rot=d),
    ]
    write_block("apiary_bench", t, els)


# ================================================================ counting_table
def counting_table():
    cl = Tex("counting_table_cloth")   # exchequer cloth: 2 px squares, green and black, a woven nap
    for y in range(16):
        for x in range(16):
            dark = ((x // 2) + (y // 2)) % 2
            base = ["161e18", "1e2820", "263228"] if dark else ["2a5430", "346238", "3e7042"]
            cl.put(x, y, ramp(base, 0.3 + ((x + y) % 2) * 0.3 + h(x, y, 101) * 0.4))
    cloth = cl.save()
    dr = Tex("counting_table_drape")   # the hanging edge: green, a gold border, a knotted fringe
    dr.rect(0, 0, 16, 16, lambda x, y: ramp(["223e26", "2a4c2e", "325836"], h(x, y, 102)))
    dr.rect(0, 1, 16, 2, lambda x, y: ramp(["a07a28", "c09838", "d8b450"], h(x, y, 103)))
    dr.rect(0, 3, 16, 4, lambda x, y: "1c3220" if x % 2 else "2e5232")
    drape = dr.save()

    pt = Tex("counting_table_parts")
    metals = {0: ["7a4e0a", "b07a14", "e0aa22", "f8d24a"], 4: ["5a6068", "8a929a", "b4bcc4", "dce2e8"], 8: ["6a3416", "9a5024", "c06a32", "dc8a48"]}
    for sx, cols in metals.items():
        for y in range(12):                    # coin edges in a stack: one coin per row
            for x in range(sx, sx + 4):
                pt.put(x, y, ramp(cols, 0.55 + (y % 2 == 0) * 0.3 - (x == sx + 3) * 0.2 + (h(x, y, 104) - 0.5) * 0.2))
        pt.grid(sx, 12, ["abba", "bccb", "bccb", "abba"], {"a": cols[1], "b": cols[2], "c": cols[3]})   # a coin face
    pt.rect(12, 0, 16, 12, lambda x, y: ramp(["7a5418", "a87a2a", "d0a040", "ecc860"], h(x, y, 105) * 0.6 + vn(x, y, 106, 2) * 0.4))
    pt.grid(12, 12, ["mmmm", "mkkm", "mkmm", "mmmm"], {"m": "5a5e64", "k": "141414"})   # lock plate with keyhole
    parts = pt.save()

    def coin(metal, w, hgt, top=False):
        sx = {"gold": 0, "silver": 4, "copper": 8}[metal]
        return [sx, 12, sx + w, 12 + w] if top else [sx, 0, sx + w, hgt]

    def stack(frm, to, metal):
        w, hgt, d = to[0] - frm[0], to[1] - frm[1], to[2] - frm[2]
        side = coin(metal, w, hgt)
        return E(frm, to, "#parts", uv={"north": side, "south": side, "east": coin(metal, d, hgt), "west": coin(metal, d, hgt),
                                        "up": coin(metal, w, 0, True)}, skip=("down",))
    brass = {f: None for f in FACES}

    t = {"particle": V + "dark_oak_planks", "wood": V + "dark_oak_planks", "leg": V + "stripped_dark_oak_log", "cloth": cloth,
         "drape": drape, "parts": parts, "box": V + "spruce_planks", "iron": V + "anvil", "ink": V + "black_wool",
         "quill": V + "white_wool", "purse": V + "brown_wool"}
    B_ = lambda a, b, **k: E(a, b, "#parts", uv={f: [12, 2, 12 + min(4, abs(b[0] - a[0]) or 0.25), 2 + min(4, abs(b[1] - a[1]) or 0.25)]
                                                 for f in FACES}, **k)
    els = [E([0, 9, 0], [16, 11, 16], "#wood")]
    for x, z in ((1, 1), (13, 1), (1, 13), (13, 13)):
        els.append(E([x, 0, z], [x + 2, 9, z + 2], "#leg", skip=("up",)))
    els += [E([3, 2, 1.5], [13, 3, 2.5], "#leg", skip=("east", "west")), E([3, 2, 13.5], [13, 3, 14.5], "#leg", skip=("east", "west")),
            E([1.5, 2, 3], [2.5, 3, 13], "#leg", skip=("north", "south")), E([13.5, 2, 3], [14.5, 3, 13], "#leg", skip=("north", "south"))]
    # the counting cloth over the top, hanging down front and back
    D = [1, 0, 15, 4]
    els += [E([1, 11, 0], [15, 11.25, 16], "#cloth", only=("up", "east", "west")),
            E([1, 7.25, -0.25], [15, 11.25, 0], {"*": "#drape", "up": "#cloth"}, uv={"north": D, "south": D}, skip=("south",)),
            E([1, 7.25, 16], [15, 11.25, 16.25], {"*": "#drape", "up": "#cloth"}, uv={"north": D, "south": D}, skip=("north",))]
    # brass balance at the back left, a coin in the lower pan
    els += [
        B_([2.5, 11.25, 10.5], [5.5, 11.75, 13.5], skip=("down",)),
        B_([3.75, 11.75, 11.75], [4.25, 15, 12.25], skip=("down",)),
        B_([0.75, 15, 11.75], [7.25, 15.5, 12.25]),
        B_([3.5, 15.5, 11.5], [4.5, 16, 12.5], skip=("down",)),
        B_([1.375, 12.5, 11.875], [1.625, 15, 12.125], skip=("up", "down")),
        B_([6.375, 13, 11.875], [6.625, 15, 12.125], skip=("up", "down")),
        B_([0.25, 12, 10.75], [2.75, 12.5, 13.25]),
        B_([5.25, 12.5, 10.75], [7.75, 13, 13.25]),
        stack([1, 12.5, 11.5], [2, 12.75, 12.5], "gold"),
    ]
    # coins: stacks and a few loose ones
    els += [
        stack([6, 11.25, 2.5], [7.5, 13.25, 4], "gold"),
        stack([7.75, 11.25, 3.25], [9.25, 12.25, 4.75], "gold"),
        stack([9.75, 11.25, 2], [11.25, 12.75, 3.5], "silver"),
        stack([7, 11.25, 5.25], [8.5, 11.75, 6.75], "copper"),
        stack([4, 11.25, 4.5], [5, 11.5, 5.5], "gold"),
        stack([11.75, 11.25, 4.75], [12.75, 11.5, 5.75], "silver"),
        stack([5.25, 11.25, 7], [6.25, 11.5, 8], "copper"),
        stack([9.5, 11.25, 6.5], [10.5, 11.5, 7.5], "copper"),
    ]
    # iron-bound strongbox at the back right
    els += [
        E([10, 11.25, 9.5], [15, 13.75, 13.5], "#box", skip=("down",)),
        E([9.75, 13.75, 9.25], [15.25, 14.75, 13.75], "#box"),
        E([11, 11.2, 9.4], [11.75, 14.85, 13.85], "#iron", skip=("down",)),
        E([13.5, 11.2, 9.4], [14.25, 14.85, 13.85], "#iron", skip=("down",)),
        E([12, 12.5, 9.15], [13.25, 13.75, 9.5], "#parts", uv={"north": [12, 12, 13.25, 13.25]}, skip=("south",)),
    ]
    # ink pot with a quill, and a leather purse
    els += [
        E([1.75, 11.25, 2.25], [3.25, 12.5, 3.75], "#ink", skip=("down",)),
        E([2.25, 12.5, 2.75], [2.75, 12.75, 3.25], "#ink", skip=("down",)),
        E([2.375, 12, 2.875], [2.625, 15.5, 3.125], "#quill", rot=([2.5, 12, 3], "x", 22.5)),
        E([2.125, 13.5, 2.875], [2.875, 15.75, 3.125], "#quill", rot=([2.5, 12, 3], "x", 22.5)),
        E([12, 11.25, 1.5], [14.5, 12.75, 4], "#purse", skip=("down",)),
        E([12.5, 12.75, 2], [14, 13.25, 3.5], "#purse", skip=("down",)),
        E([12.875, 13.25, 2.375], [13.625, 13.75, 3.125], "#purse", skip=("down",)),
    ]
    write_block("counting_table", t, els)


# ================================================================ goldsmiths_bench
def goldsmiths_bench():
    tp = Tex("goldsmiths_bench_top")   # thick oak planks, scorched round the brazier, flecks of gold in the grain
    for y in range(16):
        plank = y // 4
        for x in range(16):
            c = ramp(["4a3018", "5c3c20", "6e4a28", "7e5830"], 0.3 + h(plank, 0, 111) * 0.35 + (h(x, y, 112) - 0.5) * 0.3)
            if y % 4 == 3:
                c = shade(c, 0.7)
            burn = max(0, 1 - math.hypot(x - 4.5, y - 10.5) / 5.5)
            c = mix(c, "1a120c", burn * (0.6 + 0.4 * h(x, y, 113)))
            if h(x, y, 114) > 0.993:
                c = mix(c, "e8b030", 0.7)
            tp.put(x, y, c)
    top = tp.save()

    pt = Tex("goldsmiths_bench_parts")   # quadrants: coals, molten gold, fireclay, leather
    for y in range(8):
        for x in range(8):
            hot = h(x, y, 115)
            pt.put(x, y, ramp(["2a1a14", "5a1a0c", "b03a12", "f07a1e", "ffc85a"], hot * 0.75 + vn(x, y, 116, 2) * 0.35))
            pt.put(x + 8, y, ramp(["e08a10", "f8b020", "ffd84a", "fff4a0"], h(x, y, 117) * 0.5 + vn(x, y, 118, 2) * 0.5))
            pt.put(x, y + 8, ramp(["8a6a52", "a07e62", "b49272", "c4a482"], h(x, y, 119) * 0.7 + vn(x, y, 120, 2) * 0.3))
            pt.put(x + 8, y + 8, ramp(["4a2614", "62341c", "7a4426", "8e5430"], h(x, y, 121) * 0.6 + (y % 3 == 0) * 0.3))
    for x in range(8):                     # a soot ring at the top of the crucible
        pt.put(x, 8, "3a2a22")
    parts = pt.save()

    def q(qx, qy, w, hgt):
        return [qx, qy, qx + min(8, w), qy + min(8, hgt)]

    def P(frm, to, qx, qy, **k):
        dx, dy, dz = (to[i] - frm[i] for i in range(3))
        uv = {"north": q(qx, qy, dx, dy), "south": q(qx, qy, dx, dy), "east": q(qx, qy, dz, dy), "west": q(qx, qy, dz, dy),
              "up": q(qx, qy, dx, dz), "down": q(qx, qy, dx, dz)}
        return E(frm, to, "#parts", uv=uv, **k)

    t = {"particle": top, "top": top, "wood": V + "dark_oak_planks", "leg": V + "dark_oak_log", "parts": parts, "iron": V + "anvil",
         "steel": V + "iron_block", "gold": V + "gold_block", "coal": V + "coal_block", "handle": V + "stripped_oak_log",
         "board": V + "oak_planks"}
    els = [E([0, 10, 0], [16, 12, 16], {"*": "#wood", "up": "#top"})]
    for x, z in ((0.5, 0.5), (13, 0.5), (0.5, 13), (13, 13)):
        els.append(E([x, 0, z], [x + 2.5, 10, z + 2.5], "#leg", skip=("up",)))
    els += [E([1, 3, 1], [15, 4, 15], "#wood"),                                             # lower shelf with charcoal
            E([2, 4, 8], [7.5, 5.5, 13.5], "#coal", skip=("down",)), E([3, 5.5, 9], [6, 6.5, 12], "#coal", skip=("down",)),
            E([9, 4, 9], [12, 5.5, 12], "#coal", skip=("down",))]
    # charcoal brazier: four feet, an iron bowl, glowing coals, a fireclay crucible of molten gold
    for x, z in ((2, 8), (6.25, 8), (2, 12.25), (6.25, 12.25)):
        els.append(E([x, 12, z], [x + 0.75, 13, z + 0.75], "#iron", skip=("up", "down")))
    els += [
        E([2, 13, 8], [7, 13.5, 13], "#iron", only=("down",)),
        E([1.5, 13, 7.5], [7.5, 15, 8], "#iron"),
        E([1.5, 13, 13], [7.5, 15, 13.5], "#iron"),
        E([1.5, 13, 8], [2, 15, 13], "#iron", skip=("north", "south")),
        E([7, 13, 8], [7.5, 15, 13], "#iron", skip=("north", "south")),
        P([2, 13, 8], [7, 14.5, 13], 0, 0, only=("up",), light=12),
        P([3.25, 14.5, 9.25], [5.75, 15.75, 11.75], 0, 8, skip=("down",)),
        P([3.5, 15.75, 9.5], [5.5, 15.8, 11.5], 8, 0, only=("up",), light=15),
        P([3.25, 15.75, 9.25], [5.75, 16, 9.5], 0, 8, skip=("down",)),
        P([3.25, 15.75, 11.5], [5.75, 16, 11.75], 0, 8, skip=("down",)),
        P([3.25, 15.75, 9.5], [3.5, 16, 11.5], 0, 8, skip=("down", "north", "south")),
        P([5.5, 15.75, 9.5], [5.75, 16, 11.5], 0, 8, skip=("down", "north", "south")),
    ]
    # hand bellows lying behind, its nozzle at the brazier
    els += [
        E([8.75, 12, 10.25], [13.25, 12.4, 14.25], "#board"),
        P([9, 12.4, 10.5], [13, 13.4, 14], 8, 8, skip=("up", "down")),
        E([8.75, 13.4, 10.25], [13.25, 13.8, 14.25], "#board"),
        E([13.25, 13.4, 11.75], [15, 13.8, 12.75], "#handle"),
        E([13.25, 12, 11.75], [15, 12.4, 12.75], "#handle"),
        E([7.5, 12.6, 11.75], [8.75, 13.2, 12.75], "#steel", skip=("west",)),
    ]
    # stake anvil (beak iron) set in the bench, a planishing hammer, tongs, a gold ingot
    els += [
        E([10.25, 12, 3.25], [11.75, 13.5, 4.75], "#iron", skip=("down",)),
        E([8.5, 13.5, 3.25], [12.5, 14.5, 4.75], {"*": "#iron", "up": "#steel"}),
        E([7.25, 13.75, 3.5], [8.5, 14.25, 4.5], {"*": "#iron", "up": "#steel"}, skip=("east",)),
        E([12.5, 13.75, 3.5], [13.25, 14.25, 4.5], {"*": "#iron", "up": "#steel"}, skip=("west",)),
        E([12.25, 12, 6.5], [13.25, 12.75, 8], "#iron", skip=("down",)),
        E([13.25, 12.15, 7], [15.5, 12.55, 7.5], "#handle", skip=("down",)),
        E([1.5, 12, 2], [6, 12.3, 2.4], "#iron", skip=("down",)),
        E([1.5, 12.05, 2], [6, 12.35, 2.4], "#iron", skip=("down",), rot=([1.5, 12, 2.2], "y", 22.5)),
        E([1.25, 12, 1.85], [2, 12.5, 2.55], "#iron", skip=("down",)),
        E([4.5, 12, 4.5], [7.5, 12.75, 6], "#gold", skip=("down",)),
        E([4.75, 12.75, 4.75], [7.25, 13, 5.75], "#gold", skip=("down",)),
    ]
    write_block("goldsmiths_bench", t, els)


# ================================================================ music_stand
def music_stand():
    # an open song book as the reader sees it (top row = the far, high edge), rows 0..8, painted finer than the block grid
    sh = Tex("music_stand_sheet")
    sh.rect(0, 0, 16, 16, lambda x, y: ramp(["dccca4", "e8dab8", "f2e8cc"], h(x, y, 131) * 0.5 + 0.35))
    sh.grid(0, 0, [
        "................",
        "rrrrrrr..rrrrrrr",
        "..n..n.....n.n..",
        "rrnrrrr..rrrrnrr",
        ".ttt.tt..tt.ttt.",
        "rrrrnrr..rnrrrrr",
        "...n.......n..n.",
        "rnrrrrr..rrrrrrr",
        ".tt.ttt..ttt.tt.",
    ], {"r": "b8483a", "n": "1a1410", "t": "8a7a62"})
    sh.grid(0, 1, ["BB", "BG", "BB"], {"B": "2a4aa0", "G": "d8a830"})   # an illuminated initial
    for y in range(9):
        sh.put(7, y, "c4b08a")
        sh.put(8, y, "b09c78")                          # the gutter
    sheet = sh.save()

    lt = Tex("music_stand_lute")       # the lute's face, laid out for the north faces' automatic UV (u = 16 - x, v = 16 - y)
    lt.rect(0, 0, 16, 16, lambda x, y: ramp(["c49a5a", "d4ac6c", "e2c080"], h(x, y, 132) * 0.5 + (x % 2) * 0.2))
    lt.rect(2, 3, 4, 10, lambda x, y: ramp(["2a1a10", "3a2416"], h(x, y, 133)))       # fingerboard and pegbox
    for y in (5, 6, 7, 8):
        lt.put(2, y, "8a7458") if y % 2 else None
    for y in (3, 4):
        lt.put(1, y, "1a100a")
        lt.put(4, y, "1a100a")                                                         # pegs
    lt.grid(1, 10, [".xx.", "xoox", "xoox", ".xx."], {"o": "8a6438", "x": "3a2414"})   # the carved rose
    lt.rect(2, 14, 4, 15, "3a2416")                                                    # bridge
    for y in range(4, 14):
        if not (11 <= y <= 12):
            lt.put(3, y, mix(lt.get(3, y), "f0e8d8", 0.5))                             # strings catching the light
    lute = lt.save()
    bowl = Tex("music_stand_lute_bowl")
    bowl.rect(0, 0, 16, 16, lambda x, y: ramp(["4a2614", "6a3a1e", "8a522a"], 0.2 + (x % 2) * 0.55 + h(x, y, 134) * 0.25))
    bowl = bowl.save()

    t = {"particle": V + "dark_oak_planks", "wood": V + "dark_oak_planks", "post": V + "stripped_dark_oak_log", "sheet": sheet,
         "lute": lute, "bowl": bowl, "cover": V + "red_wool"}
    els = [
        E([2.5, 0, 7], [13.5, 1.5, 9], "#wood"),                                      # cross feet
        E([7, 0, 2.5], [9, 1.5, 7], "#wood", skip=("south",)),
        E([7, 0, 9], [9, 1.5, 13.5], "#wood", skip=("north",)),
        E([6.5, 1.5, 6.5], [9.5, 3, 9.5], "#post", skip=("down",)),
        E([7.25, 3, 7.25], [8.75, 12, 8.75], "#post", skip=("down",)),
        E([6.75, 6, 6.75], [9.25, 6.75, 9.25], "#post"),
        E([6.75, 10, 6.75], [9.25, 11, 9.25], "#post"),
    ]
    r = ([8, 12.5, 8], "x", -45)
    S = [10, 5.5, 0, 0]
    els += [
        E([2, 12, 4.5], [14, 12.75, 11.5], "#wood", rot=r),                           # the slanted desk
        E([2, 12.75, 4.5], [14, 13.75, 5.25], "#wood", rot=r),                        # lip that holds the book
        E([3, 12.75, 5.25], [13, 13, 11], "#cover", rot=r, skip=("down",)),
        E([3.25, 13, 5.5], [12.75, 13.35, 10.75], {"*": "#sheet", "up": "#sheet"},
          uv={"up": [16, 9, 0, 0], "north": [0, 10, 9.5, 10.35], "south": [0, 10, 9.5, 10.35],
              "east": [0, 10, 5.25, 10.35], "west": [0, 10, 5.25, 10.35]}, rot=r, skip=("down",)),
    ]
    # a lute leaning on the stand
    L = ([14, 0, 7], "z", 22.5)
    els += [
        E([11, 0, 5.5], [15, 0.5, 7.5], {"*": "#bowl", "north": "#lute"}, rot=L),
        E([10, 1, 5.5], [10.5, 4, 7.5], {"*": "#bowl", "north": "#lute"}, rot=L, skip=("east",)),
        E([15.5, 1, 5.5], [16, 4, 7.5], {"*": "#bowl", "north": "#lute"}, rot=L, skip=("west",)),
        E([10.5, 0.5, 5.5], [15.5, 4.5, 7.5], {"*": "#bowl", "north": "#lute"}, rot=L),
        E([11, 4.5, 5.5], [15, 5.5, 7.5], {"*": "#bowl", "north": "#lute"}, rot=L),
        E([11.5, 5.5, 5.5], [14.5, 6.5, 7.5], {"*": "#bowl", "north": "#lute"}, rot=L),
        E([11, 1, 7.5], [15, 4.5, 8.5], "#bowl", rot=L, skip=("north",)),
        E([11.75, 4.5, 7.5], [14.25, 5.75, 8.25], "#bowl", rot=L, skip=("north",)),
        E([12.5, 6.5, 5.75], [13.5, 11.5, 6.75], {"*": "#bowl", "north": "#lute"}, rot=L),
        E([12.375, 11.5, 5.75], [13.625, 13, 7.25], {"*": "#bowl", "north": "#lute"}, rot=L),
    ]
    write_block("music_stand", t, els)


for build in (bread_oven, ale_keg, herb_table, apiary_bench, counting_table, goldsmiths_bench, music_stand):
    build()
print("town job-site models ok")
