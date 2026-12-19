"""The castle's furniture: the mod's own blocks for every interior of the Capital (no vanilla blocks posing as tables).

Every piece is a model of boxes in a few shared materials (their textures drawn here), made FACING NORTH: its front
looks towards z = 0, its back (the wall, for wall pieces) is at z = 16. A piece may have up to four ``parts`` (the
block's ``part`` property): the ends and middle of a long table, the head and foot of a bed, four tapestries.

The pieces live in ``scripts/castle_furniture_*.py``; each has ``register(F)`` and calls ``F.block(...)``. Run:

  python scripts/gen_castle_furniture.py                    write textures, models, blockstates, items, lang, loot,
                                                            tags and CapitalFurnitureList.java
  python scripts/gen_castle_furniture.py --preview out.png [id ...]
                                                            only draw the pieces (all, or those named) to a sheet

The DSL (see castle_furniture_seats.py for a worked piece):

  F.box((x0, y0, z0), (x1, y1, z1), "oak")                  a box of a material, in 1/16 blocks; may reach -16..32
  F.box(..., rot=("y", 22.5, (8, 8, 8)))                    turned about an axis through an origin (22.5 steps, +-45)
  F.box(..., faces=("up", "north"))                         only some faces
  F.box(..., uv={"north": (0, 0, 16, 16)})                  a face's uv given, else taken from where the box lies
  F.cross((8, 12, 8), 4, 6, "flame")                        two crossed upright planes w wide, h high, their foot at the point
  F.block("castle_chair", "Castle Chair", [boxes], shape=(2, 0, 2, 14, 16, 14), light=0, collide=True)
  F.block("castle_table", "Castle Table", [[single], [left], [middle], [right]], ...)   parts
"""
import importlib
import json
import math
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw

from model_zfix import defight

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A = RES / "assets/mechanical"
D = RES / "data"
S = "mechanical:"
TEX = "block/castle/"
TURN_Y = {"north": 0, "east": 90, "south": 180, "west": 270}
FACES = ("down", "up", "north", "south", "west", "east")


# ---------------------------------------------------------------- materials: 16 x 16 textures

def _noise(rng, img, amount):
    px = img.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            n = rng.randint(-amount, amount)
            px[x, y] = (max(0, min(255, r + n)), max(0, min(255, g + n)), max(0, min(255, b + n)), a)


def _wood(base, dark, light, seed, boards=4):
    """Boards along x: a dark joint between them, long grain streaks, a knot here and there."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), base + (255,))
    px = img.load()
    bh = 16 // boards
    for y in range(16):
        row = rng.Random(seed * 31 + y // bh) if False else random.Random(seed * 31 + y // bh)
        shift = row.randint(-6, 6)
        for x in range(16):
            c = base
            if y % bh == bh - 1:
                c = dark
            else:
                g = math.sin((x + shift) * 0.9 + (y % bh) * 2.1) + math.sin((x * 0.37 + y * 1.7) + shift)
                if g > 1.1:
                    c = light
                elif g < -1.2:
                    c = tuple((a + b) // 2 for a, b in zip(base, dark))
            if x == (row.randint(0, 15)) and y % bh != bh - 1 and row.random() < 0.5:
                c = dark
            px[x, y] = c + (255,)
    _noise(rng, img, 5)
    return img


def _cloth(base, dark, light, seed):
    """A woven nap: fine diagonal weave, soft lighter and darker patches."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), base + (255,))
    px = img.load()
    for y in range(16):
        for x in range(16):
            c = base
            if (x + y) % 4 == 0:
                c = tuple((a * 3 + b) // 4 for a, b in zip(base, light))
            elif (x - y) % 4 == 2:
                c = tuple((a * 3 + b) // 4 for a, b in zip(base, dark))
            px[x, y] = c + (255,)
    _noise(rng, img, 4)
    return img


def _metal(base, dark, light, seed, plates=False):
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), base + (255,))
    px = img.load()
    for y in range(16):
        for x in range(16):
            t = (x * 0.6 + y) / 24
            c = tuple(int(a + (b - a) * max(0, 1 - t * 2)) if t < 0.5 else int(a + (d - a) * (t - 0.5) * 1.2) for a, b, d in zip(base, light, dark))
            if plates and (x % 8 == 0 or y % 8 == 0):
                c = dark
            if plates and x % 8 == 1 and y % 8 == 1:
                c = light
            px[x, y] = c + (255,)
    _noise(rng, img, 4)
    return img


def _books(seed):
    """Three shelves of spines, a dark gap over each row; tiles sideways."""
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (30, 20, 14, 255))
    px = img.load()
    colours = [(126, 38, 36), (44, 66, 142), (60, 104, 62), (150, 112, 52), (98, 62, 110), (176, 150, 104), (70, 52, 38), (36, 84, 104)]
    for row in range(3):
        y0 = row * 5 + (1 if row else 1)
        x = 0
        while x < 16:
            wdt = rng.choice((1, 1, 2, 2, 2, 3))
            c = rng.choice(colours)
            tall = rng.choice((3, 4, 4, 4))
            for dx in range(min(wdt, 16 - x)):
                for dy in range(4):
                    if dy < 4 - tall:
                        continue
                    shade = -18 if dx == wdt - 1 and wdt > 1 else 0
                    px[x + dx, y0 + dy] = tuple(max(0, v + shade) for v in c) + (255,)
                if wdt > 1 and dx == 0:
                    px[x, y0 + 1 + (4 - tall)] = (228, 186, 84, 255)  # a gilt band
            x += wdt
        for xx in range(16):
            px[xx, (y0 + 4) % 16] = (72, 48, 30, 255)  # the shelf
    return img


def _flame():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y in range(16):
        for x in range(16):
            dx, t = abs(x - 7.5), (15 - y) / 15
            wid = 5.2 * (1 - t) ** 0.7 * (0.55 + 0.45 * math.sin(t * 3.1 + 0.4))
            if dx <= wid and y > 1:
                core = dx <= wid * 0.45 and t < 0.6
                px[x, y] = (255, 244, 190, 255) if core else (255, 196, 72, 255) if dx <= wid * 0.75 else (236, 120, 36, 255)
    return img


def _parchment(seed):
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (224, 204, 160, 255))
    d = ImageDraw.Draw(img)
    d.line([(2, 4), (6, 3), (9, 6), (13, 5)], fill=(120, 84, 48, 255))       # a coast
    d.line([(3, 11), (7, 9), (10, 12), (14, 10)], fill=(120, 84, 48, 255))
    d.point([(5, 7), (11, 8), (8, 13)], fill=(170, 40, 36, 255))             # towns
    d.rectangle([0, 0, 15, 15], outline=(176, 150, 104, 255))
    d.point([(12, 2), (12, 3), (11, 2), (13, 2)], fill=(44, 66, 142, 255))   # a rose
    _noise(rng, img, 5)
    return img


def _straw(seed):
    rng = random.Random(seed)
    img = Image.new("RGBA", (16, 16), (196, 160, 72, 255))
    px = img.load()
    for _ in range(60):
        x, y, n = rng.randint(0, 15), rng.randint(0, 15), rng.randint(2, 5)
        c = rng.choice([(222, 190, 96), (160, 124, 52), (236, 210, 124), (140, 106, 44)])
        dx = rng.choice((-1, 0, 1))
        for i in range(n):
            px[(x + dx * i) % 16, (y + i) % 16] = c + (255,)
    return img


def _food(seed):
    """A sheet of victuals: bread, cheese, meat, fruit, in 4 x 4 pixel patches (row by row), for small boxes' uv."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    for i, (c, hi) in enumerate([((176, 120, 60), (214, 164, 96)), ((226, 190, 84), (246, 222, 130)), ((140, 62, 44), (186, 96, 70)), ((150, 32, 36), (212, 70, 62)),
                                 ((92, 132, 60), (140, 176, 88)), ((232, 224, 204), (250, 246, 236)), ((110, 70, 40), (150, 104, 62)), ((204, 150, 150), (236, 196, 190))]):
        x, y = i % 4 * 4, i // 4 * 4
        d.rectangle([x, y, x + 3, y + 3], fill=c + (255,))
        d.point([(x + 1, y + 1), (x + 2, y + 1)], fill=hi + (255,))
        d.point([(x + 3, y + 3), (x + 2, y + 3)], fill=tuple(max(0, v - 30) for v in c) + (255,))
    for y in range(8, 16):  # the lower half: a plain crust, for bigger loaves and pies
        for x in range(16):
            img.putpixel((x, y), (190, 136, 72, 255) if (x + y) % 5 else (150, 100, 50, 255))
    return img


def materials():
    """name -> image. The city's palette: walnut and oak, blue and red velvet, gold, black steel, pale stone."""
    return {
        "walnut": _wood((70, 46, 30), (40, 26, 18), (92, 62, 40), 1),
        "oak": _wood((138, 100, 60), (96, 68, 40), (164, 124, 78), 2),
        "pine": _wood((176, 142, 96), (128, 98, 62), (198, 166, 118), 3, boards=2),
        "velvet_blue": _cloth((46, 68, 148), (28, 42, 104), (78, 104, 190), 4),
        "velvet_red": _cloth((142, 36, 42), (96, 20, 28), (186, 66, 66), 5),
        "linen": _cloth((230, 222, 202), (196, 186, 162), (248, 244, 232), 6),
        "wool_grey": _cloth((112, 112, 118), (80, 80, 88), (146, 146, 152), 7),
        "leather": _cloth((120, 74, 42), (84, 50, 28), (156, 104, 62), 8),
        "gold": _metal((228, 186, 84), (160, 116, 40), (255, 238, 160), 9),
        "iron": _metal((74, 76, 84), (40, 42, 48), (132, 136, 146), 10),
        "steel": _metal((150, 156, 168), (92, 98, 112), (226, 230, 238), 11),
        "black_steel": _metal((34, 36, 46), (14, 15, 20), (92, 98, 122), 12, plates=True),
        "stone": _metal((206, 196, 176), (160, 150, 132), (232, 226, 210), 13),
        "wax": _metal((240, 232, 208), (204, 192, 160), (255, 252, 240), 14),
        "books": _books(15),
        "flame": _flame(),
        "parchment": _parchment(16),
        "straw": _straw(17),
        "food": _food(18),
        "ember": _metal((226, 96, 30), (120, 30, 14), (255, 210, 96), 19),
        "soot": _metal((30, 26, 24), (12, 10, 10), (58, 52, 48), 20),
    }


# ---------------------------------------------------------------- the DSL

class Furniture:
    def __init__(self):
        self.blocks = {}
        self.mats = materials()

    @staticmethod
    def _uv(lo, hi, face):
        def span(a, b):
            n = b - a
            if n >= 16:
                return 0, 16
            u = a % 16
            if u + n > 16:
                u = 16 - n
            return u, u + n
        if face in ("up", "down"):
            (u0, u1), (v0, v1) = span(lo[0], hi[0]), span(lo[2], hi[2])
        elif face in ("north", "south"):
            (u0, u1), (b0, b1) = span(lo[0], hi[0]), span(lo[1], hi[1])
            v0, v1 = 16 - b1, 16 - b0
        else:
            (u0, u1), (b0, b1) = span(lo[2], hi[2]), span(lo[1], hi[1])
            v0, v1 = 16 - b1, 16 - b0
        return [round(u0, 3), round(v0, 3), round(u1, 3), round(v1, 3)]

    def box(self, lo, hi, mat, rot=None, faces=FACES, uv=None, shade=True):
        assert all(-16 <= v <= 32 for v in (*lo, *hi)), (lo, hi)
        assert all(b > a for a, b in zip(lo, hi)) or True
        el = {"from": [float(v) for v in lo], "to": [float(v) for v in hi],
              "faces": {f: {"texture": "#" + mat, "uv": list((uv or {}).get(f) or self._uv(lo, hi, f))} for f in faces}}
        if rot:
            axis, angle, origin = rot
            assert angle in (-45, -22.5, 0, 22.5, 45), angle
            el["rotation"] = {"origin": [float(v) for v in origin], "axis": axis, "angle": angle}
        if not shade:
            el["shade"] = False
        return el

    def cross(self, foot, w, h, mat="flame"):
        """Two upright planes crossed on the diagonal, unshaded, both sides drawn: a flame, a plant."""
        x, y, z = foot
        out = []
        for angle in (45, -45):
            out.append({"from": [x - w / 2, y, z], "to": [x + w / 2, y + h, z], "shade": False,
                        "rotation": {"origin": [x, y, z], "axis": "y", "angle": angle},
                        "faces": {"north": {"texture": "#" + mat, "uv": [0, 0, 16, 16]}, "south": {"texture": "#" + mat, "uv": [0, 0, 16, 16]}}})
        return out

    def block(self, bid, name, parts, shape=(0, 0, 0, 16, 16, 16), light=0, collide=True, extra=None):
        """parts: a list of elements (one model) or a list of up to four such lists. extra: texture name -> full path, for
        a texture that is not one of the materials (a vanilla one, say)."""
        if parts and isinstance(parts[0], dict):
            parts = [parts]
        flat = [[e for item in p for e in (item if isinstance(item, list) else [item])] for p in parts]
        assert 1 <= len(flat) <= 4 and bid.startswith("castle_") and bid not in self.blocks, bid
        self.blocks[bid] = {"name": name, "parts": flat, "shape": shape, "light": light, "collide": collide, "extra": extra or {}}

    def used(self, els, extra):
        names = sorted({f["texture"][1:] for e in els for f in e["faces"].values()})
        for n in names:
            assert n in self.mats or n in extra, n
        return names


# ---------------------------------------------------------------- output

def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=1) + "\n", encoding="utf-8")


def generate(F):
    for name, img in F.mats.items():
        p = A / f"textures/{TEX}{name}.png"
        p.parent.mkdir(parents=True, exist_ok=True)
        img.save(p)
    lang_path = A / "lang/en_us.json"
    raw = lang_path.read_text(encoding="utf-8")
    lang = json.loads(raw)
    added = []
    java = []
    for bid, b in F.blocks.items():
        models = []
        for i, els in enumerate(b["parts"]):
            names = F.used(els, b["extra"])
            tex = {n: b["extra"].get(n, S + TEX + n) for n in names}
            tex["particle"] = tex[names[0]]
            model = f"block/castle/{bid}" + (f"_{i}" if len(b["parts"]) > 1 else "")
            lit = b["light"] > 0
            if lit:  # only what burns shines: the flames and glowing panes (drawn unshaded) at full light, the rest
                els = [dict(e, light_emission=15) if e.get("shade") is False else e for e in els]   # shaded by what stands round it
            write(A / f"models/{model}.json", {"parent": "minecraft:block/block", "ambientocclusion": lit, "render_type": "minecraft:cutout",
                                                "textures": tex, "elements": defight(els)})
            models.append(S + model)
        variants = {}
        for way, y in TURN_Y.items():
            for part in range(4):
                m = {"model": models[part if part < len(models) else 0]}
                if y:
                    m["y"] = y
                variants[f"facing={way},part={part}"] = m
        write(A / f"blockstates/{bid}.json", {"variants": variants})
        write(A / f"items/{bid}.json", {"model": {"type": "minecraft:model", "model": models[0]}})
        write(D / f"mechanical/loot_table/blocks/{bid}.json", {"type": "minecraft:block", "random_sequence": f"mechanical:blocks/{bid}", "pools": [
            {"rolls": 1, "condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": S + bid}]}]})
        if lang.get(f"block.mechanical.{bid}") != b["name"]:
            added.append((f"block.mechanical.{bid}", b["name"]))
        sh = ", ".join(str(float(v)) for v in b["shape"])
        java.append(f'            new Def("{bid}", new double[] {{{sh}}}, {b["light"]}, {str(b["collide"]).lower()}, {len(b["parts"])})')
    if added:  # appended as text: the file's own formatting stays
        body = raw.rstrip()[:-1].rstrip()
        for k, v in added:
            assert k not in lang, k + " changed name: edit the lang file"
        body += "".join(",\n  " + json.dumps(k) + ": " + json.dumps(v, ensure_ascii=False) for k, v in added) + "\n}\n"
        lang_path.write_text(body, encoding="utf-8")
    tag = D / "minecraft/tags/block/mineable/axe.json"
    old = json.loads(tag.read_text(encoding="utf-8"))
    new = [S + b for b in F.blocks if S + b not in old["values"]]
    if new:
        old["values"] += new
        tag.write_text(json.dumps(old, indent=2) + "\n", encoding="utf-8")
    (ROOT / "src/main/java/com/mechanical/capital/CapitalFurnitureList.java").write_text(
        "package com.mechanical.capital;\n\nimport java.util.List;\n\n/** The castle's furniture, as scripts/gen_castle_furniture.py made it (generated: do not edit). */\n"
        "final class CapitalFurnitureList {\n    /** A piece: its id, its shape facing north, its light, whether it stops a walker, how many parts its model has. */\n"
        "    record Def(String name, double[] box, int light, boolean collide, int parts) {}\n\n    static final List<Def> DEFS = List.of(\n"
        + ",\n".join(java) + ");\n\n    private CapitalFurnitureList() {}\n}\n", encoding="utf-8")
    print(f"{len(F.blocks)} pieces, {sum(len(b['parts']) for b in F.blocks.values())} models")


def preview(F, path, only):
    sys.path.insert(0, str(Path(__file__).parent))
    import registry_models as rm
    tiles = []
    for bid, b in F.blocks.items():
        if only and bid not in only:
            continue
        for i, els in enumerate(b["parts"]):
            names = F.used(els, b["extra"])
            imgs = [F.mats.get(n) or Image.new("RGBA", (16, 16), (200, 60, 200, 255)) for n in names]
            tex = {n: n for n in names}
            quads = []
            for el in els:
                for _, pos, uv, t in rm.element_faces(el, tex):
                    quads.append((names.index(t), pos, uv))
            # the block's own cell drawn as a faint floor, so sizes can be compared
            floor = [(len(imgs), [0, -0.05, 0, 16, -0.05, 0, 16, -0.05, 16, 0, -0.05, 16], [0, 0, 1, 0, 1, 1, 0, 1])]
            img = rm.render_thumb(floor + quads, imgs + [Image.new("RGBA", (2, 2), (150, 140, 120, 255))], size=220, ss=2)
            tiles.append((f"{bid[7:]}{'/' + str(i) if len(b['parts']) > 1 else ''}", img))
    cols = min(6, max(1, len(tiles)))
    rows = (len(tiles) + cols - 1) // cols
    sheet = Image.new("RGB", (cols * 230, rows * 250), (58, 54, 60))
    d = ImageDraw.Draw(sheet)
    for n, (label, img) in enumerate(tiles):
        x, y = n % cols * 230 + 5, n // cols * 250 + 5
        sheet.paste(img, (x, y), img)
        d.text((x + 4, y + 224), label, fill=(240, 230, 200))
    sheet.save(path)
    print(f"{len(tiles)} models drawn to {path}")


def load():
    F = Furniture()
    sys.path.insert(0, str(Path(__file__).parent))
    for f in sorted(Path(__file__).parent.glob("castle_furniture_*.py")):
        importlib.import_module(f.stem).register(F)
    return F


if __name__ == "__main__":
    F = load()
    if "--preview" in sys.argv:
        i = sys.argv.index("--preview")
        preview(F, sys.argv[i + 1], set(sys.argv[i + 2:]))
    else:
        generate(F)
