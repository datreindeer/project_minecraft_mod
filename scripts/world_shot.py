"""Isometric PNG of a generated world, straight from its region files (no Minecraft client).

    python scripts/world_shot.py <world dir> <x> <z> <out.png> [--size 96] [--rot 0-3] [--scale 6] [--ymax N] [--depth 6]

(x, z) is the middle of the square. Colours are the average of each block's texture (vanilla jar + the mod's assets),
grass, leaves and water tinted by biome. Save the world first (/save-all flush).
"""
import argparse
import functools
import glob
import gzip
import io
import json
import struct
import sys
import zipfile
import zlib
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
JAR = zipfile.ZipFile(sorted(glob.glob(str(ROOT / "build/moddev/artifacts/*-merged.jar")))[-1])


# ------------------------------------------------------------------ NBT and region files

def nbt(data):
    f = io.BytesIO(data)

    def u(fmt):
        return struct.unpack(">" + fmt, f.read(struct.calcsize(fmt)))[0]

    def string():
        return f.read(u("H")).decode("utf-8", "replace")

    def value(t):
        if t == 1: return u("b")
        if t == 2: return u("h")
        if t == 3: return u("i")
        if t == 4: return u("q")
        if t == 5: return u("f")
        if t == 6: return u("d")
        if t == 7: return f.read(u("i"))
        if t == 8: return string()
        if t == 9:
            kind, n = u("b"), u("i")
            return [value(kind) for _ in range(n)]
        if t == 10:
            out = {}
            while True:
                kind = u("b")
                if kind == 0: return out
                name = string()
                out[name] = value(kind)
        if t == 11: return [u("i") for _ in range(u("i"))]
        if t == 12:
            n = u("i")
            return struct.unpack(f">{n}q", f.read(8 * n))
        raise ValueError(t)

    kind = u("b")
    string()
    return value(kind)


def chunk(region_dir, cx, cz):
    path = region_dir / f"r.{cx >> 5}.{cz >> 5}.mca"
    if not path.exists(): return None
    with open(path, "rb") as f:
        f.seek(4 * ((cx & 31) + 32 * (cz & 31)))
        where = int.from_bytes(f.read(4), "big")
        if not where >> 8: return None
        f.seek((where >> 8) * 4096)
        length, how = struct.unpack(">ib", f.read(5))
        data = f.read(length - 1)
    return nbt(zlib.decompress(data) if how == 2 else gzip.decompress(data) if how == 1 else data)


def unpack(longs, bits, count):
    per, mask = 64 // bits, (1 << bits) - 1
    out = []
    for word in longs:
        word &= (1 << 64) - 1
        for i in range(per):
            out.append(word >> (i * bits) & mask)
    return out[:count]


# ------------------------------------------------------------------ colours

def asset(namespace, path):
    local = RES / "assets" / namespace / path
    if local.exists(): return local.read_bytes()
    try:
        return JAR.read(f"assets/{namespace}/{path}")
    except KeyError:
        return None


def ident(s):
    return s.split(":", 1) if ":" in s else ("minecraft", s)


def average(texture):
    ns, name = ident(texture)
    data = asset(ns, f"textures/{name}.png")
    if not data: return None
    img = Image.open(io.BytesIO(data)).convert("RGBA")
    img = img.crop((0, 0, img.width, img.width))
    px = [p for p in img.get_flattened_data() if p[3] > 20]
    if not px: return None
    return tuple(sum(p[i] for p in px) // len(px) for i in range(3))


def model_textures(model):
    textures = {}
    while model:
        ns, name = ident(model)
        data = asset(ns, f"models/{name}.json")
        if not data: break
        j = json.loads(data)
        for k, v in j.get("textures", {}).items():
            textures.setdefault(k, v if isinstance(v, str) else v.get("sprite"))
        model = j.get("parent")
    for k, v in list(textures.items()):
        for _ in range(5):
            if v and v.startswith("#"): v = textures.get(v[1:])
        textures[k] = v
    return {k: v for k, v in textures.items() if v}


@functools.lru_cache(None)
def colours(block):
    """(top, side) colour of a block."""
    ns, name = ident(block)
    if name == "water": return (None, None)
    if name == "lava": return ((230, 110, 20),) * 2
    textures = {}
    data = asset(ns, f"blockstates/{name}.json")
    if data:
        j = json.loads(data)
        v = next(iter(j["variants"].values())) if "variants" in j else j["multipart"][0]["apply"]
        textures = model_textures((v[0] if isinstance(v, list) else v)["model"])

    def pick(*keys):
        for k in keys:
            if k in textures and (c := average(textures[k])): return c
        for t in textures.values():
            if c := average(t): return c
        return average(f"{ns}:block/{name}") or (255, 0, 255)

    return (pick("top", "up", "end", "all", "cross", "texture", "particle"),
            pick("side", "north", "all", "cross", "texture", "particle"))


AIR = {"minecraft:air", "minecraft:cave_air", "minecraft:void_air", "minecraft:structure_void", "minecraft:light", "minecraft:barrier"}
FLAT = ("carpet", "snow", "lily_pad", "petals", "leaf_litter", "lichen", "wildflowers", "rail", "pressure_plate")
THIN = ("short_grass", "tall_grass", "fern", "flower", "poppy", "dandelion", "daisy", "cornflower", "bluet", "orchid", "allium", "tulip",
        "lily_of", "mushroom", "sapling", "bush", "vine", "moss", "roots", "sedge", "cattail", "reed", "seagrass", "kelp", "fence",
        "chain", "torch", "lantern", "sprouts", "gills", "glowcap", "cobweb", "spike", "candle", "bars", "stick", "pile", "wheat",
        "herb", "plant", "lilac", "peony", "sunflower", "bamboo", "cane", "dripleaf", "azalea_flower", "hanging", "berry", "root")


@functools.lru_cache(None)
def shape(block):
    """'full', 'flat' (a sheet), 'slab' or 'thin' (a plant)."""
    name = ident(block)[1]
    if name == "snow_block" or name.endswith(("_block", "_log", "_wood", "leaves", "_cap", "_stem", "shroomlight")): return "full"
    if any(k in name for k in FLAT): return "flat"
    if name.endswith("_slab"): return "slab"
    if any(k in name for k in THIN): return "thin"
    return "full"


def biome_colours(biome):
    ns, name = ident(biome)
    path = RES / f"data/{ns}/worldgen/biome/{name}.json"
    j = {}
    if path.exists():
        j = json.loads(path.read_text(encoding="utf-8"))
    elif (p := f"data/{ns}/worldgen/biome/{name}.json") in JAR.namelist():
        j = json.loads(JAR.read(p))
    effects = j.get("effects", {})

    def rgb(v, fallback):
        if v is None: return fallback
        if isinstance(v, str): v = int(v.lstrip("#"), 16)
        return (v >> 16 & 255, v >> 8 & 255, v & 255)

    return (rgb(effects.get("grass_color"), (121, 180, 80)), rgb(effects.get("foliage_color"), (90, 150, 50)),
            rgb(effects.get("water_color"), (63, 118, 228)))


def tint(block, colour, biome):
    name = ident(block)[1]
    grass, foliage, _ = biome
    if name in ("short_grass", "tall_grass", "fern", "large_fern", "sugar_cane", "grass_block", "grass_slab"): t = grass
    elif name == "spruce_leaves": t = (97, 153, 97)
    elif name == "birch_leaves": t = (128, 167, 85)
    elif name in ("oak_leaves", "dark_oak_leaves", "jungle_leaves", "acacia_leaves", "mangrove_leaves", "vine"): t = foliage
    elif name == "lily_pad": t = (32, 128, 48)
    else: return colour
    return tuple(c * k // 255 for c, k in zip(colour, t))


# ------------------------------------------------------------------ the world

def load(world, x0, z0, size):
    regions = [p for p in Path(world).rglob("region") if p.is_dir() and "DIM" not in str(p) and "the_" not in str(p)]
    if not regions: sys.exit("no region folder in " + world)
    blocks, biomes, missing = {}, {}, 0
    for cx in range(x0 >> 4, (x0 + size - 1 >> 4) + 1):
        for cz in range(z0 >> 4, (z0 + size - 1 >> 4) + 1):
            c = chunk(regions[0], cx, cz)
            if not c or c.get("Status") != "minecraft:full":
                missing += 1
                continue
            for s in c["sections"]:
                states = s.get("block_states")
                if not states: continue
                palette = states["palette"]
                # 26.x: a plain name, {"": name} inside a mixed list, or {"id", "properties"}
                names = [p if isinstance(p, str) else p.get("id", p.get("", p.get("Name"))) for p in palette]
                names = ["minecraft:water" if n == "minecraft:bubble_column" else n for n in names]
                water = [isinstance(p, dict) and p.get("properties", {}).get("waterlogged") == "true" for p in palette]
                if len(names) == 1 and names[0] in AIR: continue
                idx = unpack(states["data"], max(4, (len(names) - 1).bit_length()), 4096) if "data" in states else [0] * 4096
                bp = s.get("biomes", {}).get("palette", ["minecraft:plains"])
                bd = s.get("biomes", {}).get("data")
                bi = unpack(bd, max(1, (len(bp) - 1).bit_length()), 64) if bd else [0] * 64
                for i, v in enumerate(idx):
                    name = names[v]
                    if name in AIR: continue
                    x, z, y = cx * 16 + (i & 15), cz * 16 + (i >> 4 & 15), s["Y"] * 16 + (i >> 8)
                    if not (x0 <= x < x0 + size and z0 <= z < z0 + size): continue
                    blocks[(x - x0, y, z - z0)] = name
                    if water[v] or ident(name)[1] in ("seagrass", "tall_seagrass", "kelp", "kelp_plant"):
                        blocks[(x - x0, y, z - z0)] = "minecraft:water" if ident(name)[1].startswith(("seagrass", "tall_seagrass", "kelp")) else name
                    biomes[(x - x0, y, z - z0)] = bp[bi[(i >> 8 >> 2) * 16 + (i >> 6 & 3) * 4 + (i >> 2 & 3)]]
    if missing: print(f"{missing} chunks not generated", file=sys.stderr)
    return blocks, biomes


def render(blocks, biomes, size, rot, scale, ymax, depth):
    turn = [lambda x, z: (x, z), lambda x, z: (z, size - 1 - x), lambda x, z: (size - 1 - x, size - 1 - z), lambda x, z: (size - 1 - z, x)][rot]
    cube, names = {}, {}
    for (x, y, z), name in blocks.items():
        if ymax is not None and y > ymax: continue
        a, b = turn(x, z)
        cube[(a, y, b)] = name
        names[(a, y, b)] = biomes[(x, y, z)]
    # the floor of each column: the highest solid ground, less `depth`; what lies deeper is never drawn
    ground = {}
    for (x, y, z), name in cube.items():
        if shape(name) == "full" and not name.endswith(("leaves", "_log", "_wood", "water", "_cap", "_stem")) and y > ground.get((x, z), -999):
            ground[(x, z)] = y
    low = sorted(ground.values())
    floor = low[len(low) // 20] - depth if low else -64

    def hides(p):
        n = cube.get(p)
        return n is not None and shape(n) == "full" and not n.endswith(("leaves", "water", "glass", "ice"))

    show = []
    for (x, y, z), name in cube.items():
        if y < floor: continue
        if name.endswith("water"):
            if cube.get((x, y + 1, z), "").endswith("water"): continue
        elif hides((x + 1, y, z)) and hides((x, y + 1, z)) and hides((x, y, z + 1)):
            continue
        show.append((x, y, z, name))
    top = max((y for _, y, _, _ in show), default=floor)
    u = scale
    W, H = 2 * size * u + 4 * u, (size + (top - floor) + 3) * u + 2 * u
    img = Image.new("RGB", (W, H), (176, 204, 232))
    d = ImageDraw.Draw(img, "RGBA")
    for x, y, z, name in sorted(show, key=lambda s: (s[0] + s[2] + s[1], s[1])):
        X = W / 2 + (x - z) * u
        Y = 2 * u + (top - y) * u + (x + z) * u / 2 + u
        biome = biome_colours_cached(names[(x, y, z)])
        kind = shape(name)
        if name.endswith("water"):
            d.polygon([(X, Y - u), (X + u, Y - u / 2), (X, Y), (X - u, Y - u / 2)], fill=biome[2] + (150,))
            continue
        cap, side = colours(name)
        cap, side = tint(name, cap, biome), side if name.endswith(("grass_block", "grass_slab")) else tint(name, side, biome)
        # a little noise per block so flat areas keep their grain
        jitter = 0.94 + ((x * 7 + y * 13 + z * 31) % 9) / 70

        def shade(c, f):
            return tuple(min(255, int(v * f * jitter)) for v in c)

        if kind == "thin":
            w = u * 0.45
            d.polygon([(X - w, Y - u * 0.3), (X, Y - u * 0.9), (X + w, Y - u * 0.3), (X + w * 0.4, Y + u * 0.3), (X - w * 0.4, Y + u * 0.3)],
                      fill=shade(cap, 1.0))
            continue
        h = {"flat": 0.15, "slab": 0.5}.get(kind, 1.0)
        t = Y + u * (1 - h)
        d.polygon([(X, t - u), (X + u, t - u / 2), (X, t), (X - u, t - u / 2)], fill=shade(cap, 1.1))
        d.polygon([(X - u, t - u / 2), (X, t), (X, t + u * h), (X - u, t - u / 2 + u * h)], fill=shade(side, 0.82))
        d.polygon([(X + u, t - u / 2), (X, t), (X, t + u * h), (X + u, t - u / 2 + u * h)], fill=shade(side, 0.62))
    return img


biome_colours_cached = functools.lru_cache(None)(biome_colours)


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("world")
    ap.add_argument("x", type=int)
    ap.add_argument("z", type=int)
    ap.add_argument("out")
    ap.add_argument("--size", type=int, default=96)
    ap.add_argument("--rot", type=int, default=0)
    ap.add_argument("--scale", type=int, default=6)
    ap.add_argument("--ymax", type=int)
    ap.add_argument("--depth", type=int, default=6)
    a = ap.parse_args()
    blocks, biomes = load(a.world, a.x - a.size // 2, a.z - a.size // 2, a.size)
    assert blocks, "nothing generated there"
    render(blocks, biomes, a.size, a.rot, a.scale, a.ymax, a.depth).save(a.out)
    unknown = sorted({n for n in blocks.values() if colours(n)[0] == (255, 0, 255)})
    if unknown: print("no texture:", unknown, file=sys.stderr)
    print(a.out)


if __name__ == "__main__":
    main()
