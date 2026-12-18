"""The Date Palm Trunk (Java: DatePalm.Trunk; shape: DatePalm.trunk): a slender 8 px trunk whose centre sits on any even
pixel of its block, leaning on from the piece below in four rings of leaf bases. Writes its textures (rough leaf-base
bark, lighter and greyer than the old full log), the 1664 models, the multipart blockstate, loot (a Date Palm Log), tags
and lang. Generator order: after gen_wood_textures.py and gen_data.py. Run: python scripts/gen_date_palm_trunk.py"""
import json
import random
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D = ROOT / "assets/mechanical", ROOT / "data"
NAME, W = "date_palm_trunk", 8

# weathered grey-brown leaf bases: crevice, fibre, shadow, body, light, cut edge; and pale fibre strands
GAP, FIBRE, SHADOW, BODY, LIGHT, EDGE, STRAND = (72, 55, 40), (96, 77, 56), (116, 95, 70), (138, 115, 86), (160, 137, 104), (182, 160, 124), (196, 177, 138)
ROUND = (0.82, 0.92, 0.99, 1.04, 1.04, 0.99, 0.92, 0.82)  # across a face: the trunk is round


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def tag(path, *values):
    t = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
    t["values"] += [v for v in values if v not in t["values"]]
    w(path, t)


def tone(c, f):
    return tuple(max(0, min(255, round(v * f)))
                 for v in c) + (255,)


def side():
    """Two 8 px faces side by side (the model gives each face one): rows of old leaf bases, 4 px high, each row shifted half
    a base so the rims interlock into the date palm's diamond net. A base: its cut edge lit on top, shading down to a dark
    rim that curves up at its sides; fibre in the gaps, now and then a pale strand hanging from under a rim."""
    img, r = Image.new("RGBA", (16, 16)), random.Random("date_palm_trunk")
    for face in (0, 1):
        jitter = {}
        for y in range(16):
            for x in range(W):
                row = y // 4
                u, v = (x + (4 if row % 2 else 0) + face * 2) % 8, y % 4
                base = (row, (x + (4 if row % 2 else 0) + face * 2) // 8)
                j = jitter.setdefault(base, r.uniform(0.92, 1.06))
                rim = (1, 2, 3, 3, 3, 3, 2, 1)[u]
                if v > rim: c, j = (FIBRE if r.random() < 0.6 else GAP), 1
                elif v == rim: c = GAP if 1 <= u <= 6 else SHADOW
                elif v == 0: c = EDGE if 2 <= u <= 5 else LIGHT
                else: c = (LIGHT, BODY, SHADOW)[min(v, 2)] if 1 <= u <= 6 else SHADOW
                if v == rim + 1 and r.random() < 0.15: c = STRAND
                img.putpixel((face * W + x, y), tone(c, j * ROUND[x]))
    return img


def top():
    """From above (seen only where the trunk steps aside): the ends of the leaf bases round the trunk, darker towards the middle."""
    img, r = Image.new("RGBA", (16, 16)), random.Random("date_palm_trunk_top")
    for y in range(16):
        for x in range(16):
            d = max(abs(x - 7.5), abs(y - 7.5))
            c = EDGE if d > 3 else LIGHT if d > 2 else BODY if d > 1 else SHADOW
            if r.random() < 0.25: c = (FIBRE, SHADOW, LIGHT)[r.randrange(3)]
            img.putpixel((x, y), tone(c, 1))
    return img


TEX = A / "textures/block"
side().save(TEX / f"{NAME}.png")
top().save(TEX / f"{NAME}_top.png")

UV_A, UV_B, UV_END = [0, 8], [8, 16], [4, 4, 12, 12]
RING = 4  # px: one ring of leaf bases, a row of the side texture


def ring(k, cx, cz):
    """Ring k (y 4k..4k+4) of a piece, centred at (cx, cz) px: its sides take the texture's row k from the bottom, so the
    leaf bases run on unbroken up the trunk; its ends show where a ring stands out past the one above or below."""
    y0, y1 = RING * k, RING * k + RING
    side = lambda u: {"uv": [u[0], 16 - y1, u[1], 16 - y0], "texture": "#side"}
    faces = {"north": side(UV_A), "east": side(UV_B), "south": side(UV_A), "west": side(UV_B),
             "up": {"uv": UV_END, "texture": "#end"}, "down": {"uv": UV_END, "texture": "#end", **({"cullface": "down"} if k == 0 else {})}}
    return {"from": [cx - W / 2, y0, cz - W / 2], "to": [cx + W / 2, y1, cz + W / 2], "faces": faces}


def model(name, elements):
    path = A / f"models/block/{name}.json"
    path.write_text(json.dumps({"parent": "minecraft:block/block", "ambientocclusion": False, "textures": {
        "particle": f"mechanical:block/{NAME}", "side": f"mechanical:block/{NAME}", "end": f"mechanical:block/{NAME}_top"},
        "elements": elements}, separators=(",", ":")) + "\n", encoding="utf-8")


# A piece (DatePalm.Trunk): top centred at (2x, 2z) px, the piece below centred (2(sx-2), 2(sz-2)) px away. Its four rings
# step a quarter of that each, so the trunk leans without a seam: the three lower rings (part "lean") depend on all four
# values; the top ring sits at the piece's own centre (part "cap"), left off the top piece, which ends under the crown.
for old in (A / "models/block").glob(f"{NAME}_*.json"): old.unlink()
parts = []
for x in range(8):
    for z in range(8):
        cx, cz = 2 * x, 2 * z
        model(f"{NAME}_cap_{x}_{z}", [ring(3, cx, cz)])
        parts.append({"when": {"x": str(x), "z": str(z), "top": "false"}, "apply": {"model": f"mechanical:block/{NAME}_cap_{x}_{z}"}})
        for sx in range(5):
            for sz in range(5):
                stx, stz = 2 * (sx - 2), 2 * (sz - 2)
                name = f"{NAME}_{x}_{z}_{sx}_{sz}"
                model(name, [ring(k, cx - stx + stx * (k + 1) / 4, cz - stz + stz * (k + 1) / 4) for k in range(3)])
                parts.append({"when": {"x": str(x), "z": str(z), "sx": str(sx), "sz": str(sz)}, "apply": {"model": f"mechanical:block/{name}"}})
w(A / f"blockstates/{NAME}.json", {"multipart": parts})

w(D / f"mechanical/loot_table/blocks/{NAME}.json", {"type": "minecraft:block", "pools": [{
    "condition": {"type": "minecraft:survives_explosion"}, "entries": [{"type": "minecraft:item", "name": "mechanical:date_palm_log"}],
    "rolls": 1}], "random_sequence": f"mechanical:blocks/{NAME}"})
tag(D / "minecraft/tags/block/logs.json", f"mechanical:{NAME}")
tag(D / "minecraft/tags/block/mineable/axe.json", f"mechanical:{NAME}")

# the lang file mixes escaped and plain characters: add the line as text so nothing else in it changes
lang_path, key = A / "lang/en_us.json", f'"block.mechanical.{NAME}"'
text = lang_path.read_text(encoding="utf-8")
if key not in text:
    text = text.replace('\n  "block.mechanical.date_palm_log":', f'\n  {key}: "Date Palm Trunk",\n  "block.mechanical.date_palm_log":', 1)
    lang_path.write_text(text, encoding="utf-8")
assert key in text
