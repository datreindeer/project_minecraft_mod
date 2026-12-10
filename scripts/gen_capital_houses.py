"""The Capital's house blocks (capital/CapitalBlocks.java): blockstates, models, item models, lang, loot and tags.
Textures: draw_capital_houses.py (run first). Helpers from gen_capital_blocks.py; the stairs and slabs are the game's own
files renamed, like the rampart's (needs the patched jar in build/). Then gen_heightmap.py.

  capital_timber_frame   pattern (0..2), u, v (0..3), axis (x, z): one block of a 4 x 4 timber-framed bay; its two
                         faces along the wall show block (u, v) of that bay's picture (mirrored on the far side, as a
                         real frame is), its ends and top the plain beam. u counts along +x (axis x) or +z (axis z),
                         v down from the top plate. Set by the house builder so a bay's post meets the house's corners
  capital_beam           axis: a squared dark oak beam: posts, plates, jetty beams
  capital_casement(_lit) facing (out): a leaded casement set back four texels in the wall, a mullion, a sill standing
                         out under it; the lit one glows (a room lit at night)
  capital_roof_tiles_red/_umber (+ slab, stairs)   clay tiles, each block one of four textures picked by position

Run: python scripts/gen_capital_houses.py
"""
import json
import re
import sys
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from gen_capital_blocks import A, D, ROOT, S, T, TURN_Y, item, write  # noqa: E402

TINTS = {"": "", "_ochre": "Ochre ", "_rose": "Rose ", "_sage": "Sage ", "_grimy": "Grimy ", "_patched": "Patched "}
NAMES = {f"capital_timber_frame{t}": f"{n}Timber Frame" for t, n in TINTS.items()}
NAMES |= {"capital_beam": "Capital Beam", "capital_chimney_pot": "Chimney Pot",
         "capital_casement": "Leaded Casement", "capital_casement_lit": "Lit Leaded Casement",
         "capital_casement_clear": "Clear Casement"}
COLOURS = {"red": "Red", "umber": "Umber", "green": "Green"}
for c, n in COLOURS.items():
    NAMES |= {f"capital_roof_tiles_{c}": f"{n} Roof Tiles", f"capital_roof_tiles_{c}_slab": f"{n} Roof Tile Slab",
              f"capital_roof_tiles_{c}_stairs": f"{n} Roof Tile Stairs"}
WOODEN = [f"capital_timber_frame{t}" for t in TINTS] + ["capital_beam", "capital_casement", "capital_casement_lit", "capital_casement_clear"]


def timber_frame(tint=""):
    block = f"capital_timber_frame{tint}"
    variants = {}
    for p in range(3):
        for u in range(4):
            for v in range(4):
                fwd, back = [u * 4, v * 4, u * 4 + 4, v * 4 + 4], [u * 4 + 4, v * 4, u * 4, v * 4 + 4]
                faces = {"south": {"texture": "#bay", "uv": fwd, "cullface": "south"},
                         "north": {"texture": "#bay", "uv": back, "cullface": "north"}}
                for f in ("east", "west", "up", "down"):
                    faces[f] = {"texture": "#beam", "cullface": f}
                name = f"capital/{block}_{p}_{u}{v}"
                write(A / f"models/block/{name}.json", {
                    "parent": "minecraft:block/block",
                    "textures": {"bay": T + f"{block}_{p}", "beam": T + "capital_timber", "particle": T + f"{block}_{p}"},
                    "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces}]})
                # the model is made for a wall along x; along z it is turned a quarter, which carries +x onto +z
                variants[f"axis=x,pattern={p},u={u},v={v}"] = {"model": S + "block/" + name}
                variants[f"axis=z,pattern={p},u={u},v={v}"] = {"model": S + "block/" + name, "y": 90}
    write(A / f"blockstates/{block}.json", {"variants": variants})
    item(block, f"capital/{block}_1_10")


def chimney_pot():
    """A chimney's top course: bricks with an oversailing band, and two terracotta pots standing on it."""
    six = ("north", "south", "east", "west", "up", "down")
    els = [box((0, 0, 0), (16, 12, 16), "brick", six), box((-1, 12, -1), (17, 14, 17), "brick", six),
           box((1, 14, 1), (15, 15, 15), "brick", six)]
    for x0, z0, h in ((3, 3, 7), (9, 8, 6)):
        els.append(box((x0, 15, z0), (x0 + 4, 15 + h, z0 + 4), "pot", ("north", "south", "east", "west")))
        for f in ("north", "south", "east", "west"):
            els[-1]["faces"][f]["uv"] = [0, 0, 4, 8 * h / 8]
        els.append({"from": [x0 + 0.5, 15 + h - 0.5, z0 + 0.5], "to": [x0 + 3.5, 15 + h - 0.5, z0 + 3.5],
                    "faces": {"up": {"texture": "#pot", "uv": [0, 9, 3, 12]}}})
        els.append(box((x0 - 0.5, 15 + h - 1, z0 - 0.5), (x0 + 4.5, 15 + h, z0 + 4.5), "pot", ("north", "south", "east", "west", "down")))
    name = "capital/capital_chimney_pot"
    write(A / f"models/block/{name}.json", {"parent": "minecraft:block/block", "textures": {
        "brick": "minecraft:block/bricks", "pot": T + "capital_chimney_pot", "particle": "minecraft:block/bricks"}, "elements": els})
    write(A / "blockstates/capital_chimney_pot.json", {"variants": {"": {"model": S + "block/" + name}}})
    item("capital_chimney_pot", name)


def beam():
    name = "capital/capital_beam"
    write(A / f"models/block/{name}.json", {"parent": "minecraft:block/cube_column",
                                            "textures": {"end": T + "capital_timber", "side": T + "capital_timber"}})
    write(A / "blockstates/capital_beam.json", {"variants": {
        "axis=y": {"model": S + "block/" + name}, "axis=x": {"model": S + "block/" + name, "x": 90, "y": 90},
        "axis=z": {"model": S + "block/" + name, "x": 90}}})
    item("capital_beam", name)


def box(lo, hi, tex, faces, **extra):
    return {"from": list(lo), "to": list(hi), **extra, "faces": {f: {"texture": "#" + tex} for f in faces}}


def casement(block, lit):
    """Made facing north (out at z 0), two high: frame and glass four texels in, a mullion up both halves and a transom
    at the lower's head (a cross window), a sill standing out under the lower half."""
    six = ("north", "south", "east", "west", "up", "down")
    variants = {}
    for half in ("lower", "upper"):
        y0, y1 = (2, 16) if half == "lower" else (0, 14)
        pane = box((1.5, y0, 6), (14.5, y1, 6.5), "glass", ("north", "south"), shade=not lit)
        if lit:
            pane["light_emission"] = 15
        for f in pane["faces"].values():
            f["uv"] = [1.5, 16 - y1, 14.5, 16 - y0]
        els = [pane, box((0, 0, 4), (1.5, 16, 8), "wood", six), box((14.5, 0, 4), (16, 16, 8), "wood", six),
               box((7.25, 0, 5), (8.75, 16, 6), "wood", six)]                    # the mullion
        if half == "lower":
            els += [box((0, 0, 4), (16, 2, 8), "wood", six),
                    box((1.5, 14.5, 5), (14.5, 16, 6), "wood", six),           # the transom
                    box((-0.5, 0, -1.5), (16.5, 1.5, 4), "wood", six)]          # the sill
        else:
            els += [box((0, 14, 4), (16, 16, 8), "wood", six), box((1.5, 0, 5), (14.5, 0.5, 6), "wood", six)]
        name = f"capital/{block}_{half}"
        write(A / f"models/block/{name}.json", {"parent": "minecraft:block/block", "render_type": "minecraft:translucent", "textures": {
            "glass": T + block, "wood": T + "capital_timber", "particle": T + "capital_timber"},
            "elements": els})
        for way, y in TURN_Y.items():
            variants[f"facing={way},half={half}"] = {"model": S + "block/" + name, **({"y": y} if y else {})}
    write(A / f"blockstates/{block}.json", {"variants": variants})
    item(block, f"capital/{block}_lower")


def tiles(jar):
    """Each tile block, slab and stair in four textures, the blockstate picking one by position."""
    for c in COLOURS:
        base = f"capital_roof_tiles_{c}"
        variants = []
        for k in range(4):
            name = f"capital/{base}_{k}"
            write(A / f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": T + f"{base}{k}"}})
            variants.append({"model": S + "block/" + name})
        write(A / f"blockstates/{base}.json", {"variants": {"": variants}})
        item(base, f"capital/{base}_0")
        for ours, theirs in ((base + "_slab", "stone_brick_slab"), (base + "_stairs", "stone_brick_stairs")):
            state = jar.read(f"assets/minecraft/blockstates/{theirs}.json").decode()
            for ref in sorted(set(re.findall(rf'"minecraft:block/({theirs}(?:_[a-z_]+)?)"', state))):
                model = json.loads(jar.read(f"assets/minecraft/models/block/{ref}.json").decode())
                for k in range(4):
                    # a stair's top shows the tiles turned a quarter (draw_capital_houses.py), so their rows lie along the
                    # ridge and each laps down the slope; turned with the stair (no uvlock) whichever way it faces
                    top = f"{base}{k}_top" if theirs.endswith("_stairs") else f"{base}{k}"
                    model["textures"] = {key: T + (top if key == "top" else f"{base}{k}") for key in model["textures"]}
                    write(A / f"models/block/capital/{ref.replace(theirs, ours, 1)}_{k}.json", model)
            state = state.replace('"minecraft:block/stone_bricks"', f'"minecraft:block/{theirs}_double"')
            obj = json.loads(state)
            for key, v in obj["variants"].items():
                m = v["model"]
                if m == f"minecraft:block/{theirs}_double":       # a double slab is the full block
                    obj["variants"][key] = [{**v, "model": S + f"block/capital/{base}_{k}"} for k in range(4)]
                    continue
                ref = m.split("/")[-1].replace(theirs, ours, 1)
                v = {a: b for a, b in v.items() if a != "uvlock" or not theirs.endswith("_stairs")}
                obj["variants"][key] = [{**v, "model": S + f"block/capital/{ref}_{k}"} for k in range(4)]
            write(A / f"blockstates/{ours}.json", obj)
            item(ours, f"capital/{ours}_0")


def data():
    path = A / "lang/en_us.json"
    lang = json.loads(path.read_text(encoding="utf-8"))
    lang.update({f"block.mechanical.{k}": v for k, v in NAMES.items()})
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    for block in NAMES:
        entry = {"type": "minecraft:item", "name": S + block}
        if block.endswith("_slab"):
            entry["modifier"] = [{"type": "minecraft:set_count", "count": 2, "condition": {
                "type": "minecraft:match_block", "blocks": S + block, "state": {"type": "double"}}}, {"type": "minecraft:explosion_decay"}]
            pool = {"rolls": 1, "entries": [entry]}
        else:
            pool = {"rolls": 1, "condition": {"type": "minecraft:survives_explosion"}, "entries": [entry]}
        write(D / f"mechanical/loot_table/blocks/{block}.json",
              {"type": "minecraft:block", "pools": [pool], "random_sequence": f"mechanical:blocks/{block}"})

    def tag(rel, values):
        file = D / rel
        old = json.loads(file.read_text(encoding="utf-8")) if file.exists() else {"values": []}
        new = [v for v in values if v not in old["values"]]
        if new:
            old["values"] += new
            write(file, old)
    tag("minecraft/tags/block/mineable/axe.json", [S + b for b in WOODEN])
    tag("minecraft/tags/block/mineable/pickaxe.json", [S + b for b in NAMES if b not in WOODEN])
    for kind in ("stairs", "slabs"):
        ends = "_stairs" if kind == "stairs" else "_slab"
        tag(f"minecraft/tags/block/{kind}.json", [S + b for b in NAMES if b.endswith(ends)])
        tag(f"minecraft/tags/item/{kind}.json", [S + b for b in NAMES if b.endswith(ends)])


if __name__ == "__main__":
    for t in TINTS:
        timber_frame(t)
    chimney_pot()
    beam()
    casement("capital_casement", False)
    casement("capital_casement_lit", True)
    casement("capital_casement_clear", False)
    jar_path = next(p for p in (ROOT / "build/moddev/artifacts").glob("minecraft-patched-*.jar") if "sources" not in p.name)
    with zipfile.ZipFile(jar_path) as jar:
        tiles(jar)
    data()
