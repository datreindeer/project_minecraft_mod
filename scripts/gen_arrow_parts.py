"""Dynamic arrows look like their parts (ArrowParts, client/ArrowClient).
Run: python scripts/gen_arrow_parts.py [--sheet <png>]   (in the chain after gen_tool_parts; safe to run again)

- In flight and stuck: vanilla's 32x32 arrow texture split into tip, shaft and vanes (they share no pixel), one recoloured
  texture per tip, shaft and vane under textures/entity/arrow/.
- Item icons: each arrow sprite split the same way; the item definition is a composite with a select on
  custom_model_data string 0 (shaft) and 1 (fletching), both falling back to the sprite's own pixels.
- Bows and crossbows: the arrow drawn into every pulling frame (and the loaded crossbow) is cut out of the sprite
  ("bare") and laid back as tip + shaft + vanes, selected by the item model property mechanical:arrow_part.
Also writes the lang lines the arrow tooltip and the fletching table use.
"""
import json
import sys
from pathlib import Path

from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
from gen_tool_parts import ASSETS, BARE, ITEM_TEX, PLANED, jar, layer, recolour, texture, unwrap, write_json, write_png  # noqa: E402

M = ASSETS / "mechanical"
SIZE = 16


def hexes(*cs):
    return [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) for c in cs]


# name -> ramp dark to light (None: the part the base sprite already shows, so it needs no layer)
SHAFTS = {"stick": None, "dried_reed": hexes("5a4a22", "8d7a3c", "bca65c", "ddcc86"),
          "bamboo": hexes("33470f", "587420", "83a334", "aecb58"), "tool_rod": PLANED,
          "bone_tool_rod": hexes("6e6650", "a8a086", "d2cbb0", "efe9d4"), "copper_tool_rod": hexes("5a2a18", "9a4a2c", "d0734a", "f0a078"),
          "bronze_tool_rod": hexes("4e3212", "8a5e22", "c69440", "eccb7a"), "iron_tool_rod": hexes("2e2e33", "65666d", "94949a", "d4d4d8"),
          "steel_tool_rod": hexes("171c24", "475466", "8393aa", "d2dcea")}
VANES = {"feather": None, "eagle_feather": hexes("1c1008", "43281a", "6e4a30", "b89a72"),
         "owl_feather": hexes("5a3a14", "9a6c34", "d0a45e", "f2d8a0")}
# the vanes drawn into the old Eagle-Fletched and Silent Arrow sprites are replaced by these once they get other parts
TIPS = {"flint": None, "bone": hexes("5c5848", "a9a89a", "e8e5d2", "f4f1e2"), "barbed": hexes("211a12", "6e5c44", "c9bb98", "efe6cf"),
        "fire": None, "bronze": hexes("4e3212", "8a5e22", "c69440", "eccb7a"), "bronze_bolt": hexes("4e3212", "8a5e22", "c69440", "eccb7a"),
        "iron_bolt": hexes("323439", "70757c", "aaafb6", "dee2e6"), "steel_bolt": hexes("171c24", "475466", "8393aa", "d2dcea"),
        "bodkin": hexes("2c2a28", "464a54", "969ca6", "dfe3ea")}  # the town guild's (gen_town_guild.py)
EMBER = hexes("4e3810", "9a7422", "e07018", "ffc040")
SHAFT_COLOURS = set(hexes("896727", "281e0b", "493615", "4c3112", "684e1e"))


def blank(size=SIZE):
    return Image.new("RGBA", (size, size))


def tint(im, pixels, target):
    """The pixels of {@code im} in the {@code target} ramp, shade for shade by luminance rank."""
    px = im.load()
    return layer(im, pixels, recolour({px[p][:3] for p in pixels}, target)) if target else layer(im, pixels)


# ---------------------------------------------------------------- in flight

def entity_textures():
    import io
    src = Image.open(io.BytesIO(jar.read("assets/minecraft/textures/entity/projectiles/arrow.png"))).convert("RGBA")
    px = src.load()
    parts = {"tip": set(), "shaft": set(), "vane": set()}
    for y in range(src.height):
        for x in range(src.width):
            r, _, b, a = px[x, y]
            if a:
                parts["shaft" if r > b + 20 else "tip" if y < 5 and 11 <= x <= 20 else "vane"].add((x, y))
    assert all(parts.values())

    def cut(pixels, target):
        out = Image.new("RGBA", src.size)
        colours = recolour({px[p][:3] for p in pixels}, target) if target else None
        for p in pixels:
            out.putpixel(p, (*colours[px[p][:3]], px[p][3]) if colours else px[p])
        return out

    def extra(img, spots, colour):
        for p in spots:
            if px[p][3] == 0:  # never over another part's pixel: the layers would fight
                img.putpixel(p, (*colour, 255))

    out = {}
    for name, target in TIPS.items():
        img = cut(parts["tip"], target)
        if name == "barbed":  # hooks swept back from the head
            extra(img, [(12, 0), (12, 4), (19, 0), (19, 4)], target[2])
        if name == "fire":  # the tallow wrap burning behind the head
            for i, x in enumerate((9, 10, 11, 20, 21, 22)):
                extra(img, [(x, 1)], EMBER[2 + i % 2])
                extra(img, [(x, 3)], EMBER[1 + i % 2])
        out[f"tip_{name}"] = img
    out.update({f"shaft_{n}": cut(parts["shaft"], t) for n, t in SHAFTS.items()})
    out.update({f"vane_{n}": cut(parts["vane"], t) for n, t in VANES.items()})
    for name, img in out.items():
        write_png(M / "textures/entity/arrow" / f"{name}.png", img)
    return out


# ---------------------------------------------------------------- item icons

ICONS = [("minecraft", "arrow"), ("mechanical", "bone_arrow"), ("mechanical", "barbed_arrow"), ("mechanical", "fire_arrow"),
         ("mechanical", "bronze_arrow"), ("mechanical", "bronze_bolt"), ("mechanical", "iron_bolt"), ("mechanical", "steel_bolt"),
         ("mechanical", "bodkin_arrow")]
LEGACY = {"eagle_fletched_arrow": "eagle_feather", "silent_arrow": "owl_feather"}  # flint tips with their own sprites


def opaque_pixels(im):
    return {(x, y) for y in range(SIZE) for x in range(SIZE) if im.getpixel((x, y))[3]}


def model(path):
    return {"type": "minecraft:model", "model": f"mechanical:item/arrow_parts/{path}"}


def custom(index, cases, fallback):
    return {"type": "minecraft:select", "property": "minecraft:custom_model_data", "index": index,
            "cases": [{"when": k, "model": v} for k, v in cases.items()], "fallback": fallback}


def save(path, img, template):
    write_png(ITEM_TEX / "arrow_parts" / f"{path}.png", img)
    write_json(M / "models/item/arrow_parts" / f"{path}.json", {**template, "textures": {"layer0": f"mechanical:item/arrow_parts/{path}"}})


def icons():
    trees = {}
    for ns, name in ICONS:
        im = texture(f"minecraft:{name}" if ns == "minecraft" else name)
        px = im.load()
        every = opaque_pixels(im)
        shaft = {p for p in every if px[p][:3] in SHAFT_COLOURS and p[0] + p[1] in (15, 16)}  # the diagonal: head outlines share browns
        vane = {p for p in every - shaft if p[1] >= 11 and p[0] <= 5}
        head = every - shaft - vane
        assert shaft and vane and head, name
        template = {"parent": "minecraft:item/generated"}
        save(f"{name}/head", layer(im, head), template)
        for slot, pixels, table in (("shaft", shaft, SHAFTS), ("vane", vane, VANES)):
            for part, target in table.items():
                save(f"{name}/{slot}_{part}", tint(im, pixels, target), template)
        shafts = custom(0, {s: model(f"{name}/shaft_{s}") for s in SHAFTS if SHAFTS[s]}, model(f"{name}/shaft_stick"))
        vanes = custom(1, {v: model(f"{name}/vane_{v}") for v in VANES if VANES[v]}, model(f"{name}/vane_feather"))
        trees[name] = {"type": "minecraft:composite", "models": [model(f"{name}/head"), shafts, vanes]}
        write_json(ASSETS / ns / "items" / f"{name}.json", {"model": trees[name]})
    flint = trees["arrow"]
    for name in LEGACY:  # untouched they keep their sprite; with other parts they are drawn as a flint arrow of those parts
        own = {"type": "minecraft:model", "model": f"mechanical:item/{name}"}
        write_json(M / "items" / f"{name}.json", {"model": custom(0, {s: flint for s in SHAFTS}, own)})


# ---------------------------------------------------------------- on the bow

BOWS = [("minecraft", "bow"), ("mechanical", "crude_bow"), ("mechanical", "sinew_bow"), ("mechanical", "horn_bow"),
        ("mechanical", "yew_longbow"), ("mechanical", "guild_longbow"), ("minecraft", "crossbow"), ("mechanical", "steel_crossbow")]


def bow_mask(frame):
    """The nocked arrow of pulling frame 0..2: three head pixels, then a two-pixel diagonal to the string, the last two
    steps the nock the vanes sit on. Each frame sits one pixel further in than the one before."""
    o = frame
    tip = {(o + 1, o), (o + 1, o + 1), (o + 2, o + 1)}
    steps = {k: {(k, k), (k + 1, k)} for k in range(2 + o, 10 + o)}
    vane = set().union(*(v for k, v in steps.items() if k >= 8 + o))
    return {"tip": tip, "shaft": set().union(*steps.values()) - vane, "vane": vane}


def crossbow_mask():
    im = texture("minecraft:crossbow_arrow")
    tip = {(2, 2), (3, 2), (4, 2), (2, 3), (3, 3), (4, 3), (2, 4), (3, 4)}
    wood = set(hexes("896727", "6d4f18", "543d12", "45320d"))
    shaft = {p for p in opaque_pixels(im) if im.getpixel(p)[:3] in wood}
    vane = {p for p in shaft if p[0] + p[1] >= 18}
    return {"tip": tip, "shaft": shaft - vane, "vane": vane}


def overlays(key, source, mask):
    """One set of arrow layers per frame silhouette, coloured from vanilla's own frame."""
    im = texture(source)
    assert all(im.getpixel(p)[3] for s in mask.values() for p in s), f"{key}: mask on a clear pixel"
    out = {("tip", "own"): layer(im, mask["tip"])}
    out.update({("tip", n): tint(im, mask["tip"], t) for n, t in TIPS.items() if t})
    out[("tip", "fire")] = tint(im, mask["tip"], EMBER)
    out.update({("shaft", n): tint(im, mask["shaft"], t) for n, t in SHAFTS.items()})
    out.update({("vane", n): tint(im, mask["vane"], t) for n, t in VANES.items()})
    return out


def arrow_select(part, cases, fallback):
    return {"type": "minecraft:select", "property": "mechanical:arrow_part", "part": part,
            "cases": [{"when": k, "model": v} for k, v in cases.items()], "fallback": fallback}


def read_asset(ns, path):
    local = ASSETS / ns / path
    if local.exists():
        return json.loads(local.read_text(encoding="utf-8"))
    return json.loads(jar.read(f"assets/{ns}/{path}"))


def frame_of(model_id):
    """"pull0".."pull2" or "crossbow" for a model that shows a nocked or loaded arrow, else None."""
    name = model_id.split(":", 1)[1].removeprefix("item/")
    if name.startswith("tool_parts/"):  # of a dynamic bow's layers only the fixed one holds the arrow
        _, name, part = name.split("/")
        if part != "fixed":
            return None
    if name.endswith("crossbow_arrow"):
        return "crossbow"
    for i in range(3):
        if name.endswith(f"_pulling_{i}") and "crossbow" not in name:
            return f"pull{i}"
    return None


def wrap(model_id, frame, masks, layers, done):
    ns, path = model_id.split(":", 1)
    source = read_asset(ns, f"models/{path}.json")
    tex_ns, tex = source["textures"]["layer0"].split(":", 1)
    local = ASSETS / tex_ns / "textures" / f"{tex}.png"
    im = (Image.open(local) if local.exists() else Image.open(jar.open(f"assets/{tex_ns}/textures/{tex}.png"))).convert("RGBA")
    arrow = set().union(*masks[frame].values())
    template = {k: v for k, v in source.items() if k != "textures"}
    key = f"{ns}/{path}"
    save(f"bare/{key}", layer(im, opaque_pixels(im) - arrow), template)
    stem = f"{frame}/{ns}_{path.replace('/', '_')}"  # its own models (this bow's hand transforms), the frame's shared textures

    def ref(part, name):
        out = f"{stem}_{part}_{name}"
        write_png(ITEM_TEX / "arrow_parts" / frame / f"{part}_{name}.png", layers[frame][(part, name)])
        write_json(M / "models/item/arrow_parts" / f"{out}.json", {**template, "textures": {"layer0": f"mechanical:item/arrow_parts/{frame}/{part}_{name}"}})
        return model(out)

    done.append(key)
    tips = {n: ref("tip", n) for n in TIPS if n != "flint"}
    return {"type": "minecraft:composite", "models": [
        {"type": "minecraft:model", "model": BARE + key},
        arrow_select(0, tips, ref("tip", "own")),
        arrow_select(1, {n: ref("shaft", n) for n, t in SHAFTS.items() if t}, ref("shaft", "stick")),
        arrow_select(2, {n: ref("vane", n) for n, t in VANES.items() if t}, ref("vane", "feather"))]}


def bows():
    masks = {f"pull{i}": bow_mask(i) for i in range(3)}
    masks["crossbow"] = crossbow_mask()
    layers = {f"pull{i}": overlays(f"pull{i}", f"minecraft:bow_pulling_{i}", masks[f"pull{i}"]) for i in range(3)}
    layers["crossbow"] = overlays("crossbow", "minecraft:crossbow_arrow", masks["crossbow"])
    done = []

    def walk(node):
        if isinstance(node, list):
            return [walk(v) for v in node]
        if not isinstance(node, dict):
            return node
        if node.get("type") == "minecraft:model":
            frame = frame_of(node["model"])
            return wrap(node["model"], frame, masks, layers, done) if frame else node
        return {k: walk(v) for k, v in node.items()}

    for ns, name in BOWS:
        before = len(done)
        item = unwrap(read_asset(ns, f"items/{name}.json"))
        item = walk(item)
        assert len(done) > before, f"{name}: no frame with an arrow found"
        write_json(ASSETS / ns / "items" / f"{name}.json", item)
    return done


def lang():
    path = M / "lang/en_us.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    data.update({"tooltip.mechanical.arrow_parts": "Shaft: %1$s  Fletching: %2$s",
                 "gui.mechanical.fletching.tip": "Tip", "gui.mechanical.fletching.shaft": "Shaft", "gui.mechanical.fletching.fletching": "Vanes",
                 "gui.mechanical.fletching.coated": "Keeps the arrow's own parts",
                 "gui.mechanical.fletching.flight": "Flight"})
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8", newline="\n")


def sheet(out, entity):
    """Row 1: entity layers composed per tip/shaft/vane. Then every icon as tip x shaft, and each bow frame."""
    S = 8
    img = Image.new("RGBA", (8 * (32 * S + 8), 3 * 10 * S + 9 * (16 * S + 8)), (139, 139, 139, 255))
    d = ImageDraw.Draw(img)
    for row, (shaft, vane) in enumerate([("stick", "feather"), ("bamboo", "eagle_feather"), ("tool_rod", "owl_feather")]):
        for i, tip in enumerate(TIPS):
            c = Image.new("RGBA", (32, 32))
            for k in (f"tip_{tip}", f"shaft_{shaft}", f"vane_{vane}"):
                c.alpha_composite(entity[k])
            img.alpha_composite(c.crop((0, 0, 32, 10)).resize((32 * S, 10 * S), Image.NEAREST), (i * (32 * S + 8), row * 10 * S))
    top = 3 * 10 * S
    for col, (_, name) in enumerate(ICONS):
        d.text((col * (16 * S + 8), top), name, fill=(0, 0, 0, 255))
        for row, (shaft, vane) in enumerate([("stick", "feather"), ("dried_reed", "eagle_feather"), ("bamboo", "owl_feather"), ("tool_rod", "feather")]):
            c = blank()
            for k in ("head", f"shaft_{shaft}", f"vane_{vane}"):
                c.alpha_composite(Image.open(ITEM_TEX / "arrow_parts" / name / f"{k}.png").convert("RGBA"))
            img.alpha_composite(c.resize((16 * S, 16 * S), Image.NEAREST), (col * (16 * S + 8), top + 10 + row * (16 * S + 8)))
    top += 4 * (16 * S + 8) + 20
    bare_root = ITEM_TEX / "arrow_parts/bare"
    shown = ["minecraft/item/bow_pulling_0", "minecraft/item/bow_pulling_2", "mechanical/item/sinew_bow_pulling_1",
             "mechanical/item/horn_bow_pulling_2", "minecraft/item/crossbow_arrow", "mechanical/item/steel_crossbow_arrow"]
    for col, key in enumerate(shown):
        if not (bare_root / f"{key}.png").exists():
            continue
        frame = "crossbow" if key.endswith("crossbow_arrow") else "pull" + key[-1]
        bare = Image.open(bare_root / f"{key}.png").convert("RGBA")
        for row, (tip, shaft, vane) in enumerate([(None, None, None), ("own", "stick", "feather"), ("bronze", "bamboo", "eagle_feather"), ("steel_bolt", "tool_rod", "owl_feather")]):
            c = bare.copy()
            if tip:
                for part, n in (("tip", tip), ("shaft", shaft), ("vane", vane)):
                    f = ITEM_TEX / "arrow_parts" / frame / f"{part}_{n}.png"
                    c.alpha_composite(Image.open(f).convert("RGBA"))
            img.alpha_composite(c.resize((16 * S, 16 * S), Image.NEAREST), (col * (16 * S + 8), top + row * (16 * S + 8)))
    img.save(out)


if __name__ == "__main__":
    entity = entity_textures()
    icons()
    frames = bows()
    lang()
    if "--sheet" in sys.argv:
        sheet(sys.argv[sys.argv.index("--sheet") + 1], entity)
    print(f"gen_arrow_parts: {len(entity)} entity textures, {len(ICONS) + len(LEGACY)} arrow items, {len(frames)} bow frames")
