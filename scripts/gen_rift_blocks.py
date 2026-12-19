"""The Rift's blocks (rift/RiftBlocks.java): textures, models, blockstates, lang and tags. The textures and the shapes
come from the code that drew the approved concept pictures (draw_rift_blocks.py), so the game gets the same blocks.
Stairs, slabs, walls, the grate and the chain are the game's own files renamed (needs the patched jar in build/).
Run after gen_rift.py; then gen_block_items.py, gen_heightmap.py and gen_advancements.py.
Run: python scripts/gen_rift_blocks.py
"""
import json
import re
import zipfile
from pathlib import Path

from PIL import Image

import draw_rift_blocks as concept
from rift_mock import TURNED
from model_zfix import defight_model  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
S = "mechanical:"
TEX = "mechanical:block/rift/"
FACES = ("down", "up", "north", "south", "east", "west")
TURN_Y = {"south": 0, "west": 90, "north": 180, "east": 270}  # for a model made facing south

# block id -> (its name, the concept texture on its sides, on its top and bottom)
CUBES = {
    "rift_ashstone": ("Rift Ashstone", "ashstone"), "rift_ash": ("Rift Ash", "ash"),
    "ember_fissure": ("Ember Fissure", "fissure"), "rift_strata": ("Rift Strata", "strata"),
    "riftbrick": ("Riftbrick", "riftbrick"), "cracked_riftbrick": ("Cracked Riftbrick", "cracked"),
    "bleeding_riftbrick": ("Bleeding Riftbrick", "bleeding"),
    "chiseled_riftbrick": ("Chiseled Riftbrick", "chiseled"), "rune_riftbrick": ("Rune Riftbrick", "rune"),
    "riftbrick_tiles": ("Riftbrick Tiles", "tiles"), "sooted_riftbrick": ("Sooted Riftbrick", "soot"),
    "damp_riftbrick": ("Damp Riftbrick", "damp"), "ashen_riftbrick": ("Ashen Riftbrick", "ashen", "ash"),
    "banded_riftbrick": ("Banded Riftbrick", "band"), "riftbrick_arcade": ("Riftbrick Arcade", "arcade"),
    "riftstone_ashlar": ("Riftstone Ashlar", "ashlar"), "rift_trimstone": ("Rift Trimstone", "trim"),
    "bloodslate_shingles": ("Bloodslate Shingles", "redslate"), "bloodstone_brick": ("Bloodstone Brick", "redbrick"),
    "watcher_stone": ("Watcher Stone", "sentinel_stone"), "old_gilt": ("Old Gilt", "gilt"),
    "rift_cobbles": ("Rift Cobbles", "cobble"), "eye_mosaic": ("Eye Mosaic", "mosaic"), "eyevein_stone": ("Eyevein Stone", "eyestone"),
    "rift_void": ("Rift Void", "void"), "rift_bone": ("Rift Bone", "bone"), "rune_steel": ("Rune Steel", "rune_blade"),
    "rift_iron": ("Rift Iron", "iron"), "rift_steel": ("Rift Steel", "steel"),
    "tarnished_bronze": ("Tarnished Bronze", "bronze"), "ember_glass": ("Ember Glass", "light"),
    "eye_core": ("Eye Core", "iris_hot"), "eye_flame": ("Eye Flame", "iris_mid"), "eye_rim": ("Eye Rim", "iris_edge"),
}
PILLARS = {"charred_deadwood": ("Charred Deadwood", "deadwood", "deadwood_top"),
           "riftbrick_pillar": ("Riftbrick Pillar", "pillar", "pillar_top")}
# the shapes cut from a block: id -> (name, the game's block it is copied from, our texture, our full block)
SHAPES = {
    "riftbrick_stairs": ("Riftbrick Stairs", "stone_brick_stairs", "riftbrick", "riftbrick"),
    "riftbrick_slab": ("Riftbrick Slab", "stone_brick_slab", "riftbrick", "riftbrick"),
    "riftbrick_wall": ("Riftbrick Wall", "stone_brick_wall", "riftbrick", "riftbrick"),
    "rift_trimstone_stairs": ("Rift Trimstone Stairs", "stone_brick_stairs", "trim", "rift_trimstone"),
    "rift_trimstone_slab": ("Rift Trimstone Slab", "stone_brick_slab", "trim", "rift_trimstone"),
    "rift_trimstone_wall": ("Rift Trimstone Wall", "stone_brick_wall", "trim", "rift_trimstone"),
    "bloodslate_stairs": ("Bloodslate Stairs", "stone_brick_stairs", "redslate", "bloodslate_shingles"),
    "bloodslate_slab": ("Bloodslate Slab", "stone_brick_slab", "redslate", "bloodslate_shingles"),
}
# id -> (name, {blockstate condition: concept model}); "facing" blocks are turned four ways
DECOR = {
    "eye_sconce": ("Eye Sconce", True, {"": "sconce_s"}),
    "watch_beacon": ("Watch Beacon", True, {"": "brazier"}),
    "rift_candles": ("Rift Candles", True, {"": "candles"}),
    "rift_reliquary": ("Rift Reliquary", True, {"open=false": "reliquary", "open=true": "reliquary_open"}),
    "rift_skull": ("Rift Skull", True, {"": "skull"}),
    "rift_skull_pile": ("Rift Skull Pile", True, {"": "skulls"}),
    "rift_rubble": ("Rift Rubble", True, {"": "rubble"}),
    "blood_crystal": ("Blood Crystal", True, {"": "crystal"}),
    "ember_cap": ("Ember Cap", True, {"": "cap"}),
    "ash_thorn": ("Ash Thorn", True, {"": "thorn"}),
    "rift_gibbet": ("Hanging Gibbet", True, {"": "cage"}),
    "gore_vine": ("Gore Vine", True, {"": "vine_s"}),
    "bone_fang": ("Bone Fang", False, {"hanging=false": "fang_up", "hanging=true": "fang_down"}),
    "blood_lantern": ("Blood Lantern", False, {"hanging=false": "lantern", "hanging=true": "hanging_lantern"}),
    "eye_banner": ("Eye Banner", True, {
        "emblem=false,part=top": "banner_top_s", "emblem=false,part=middle": "banner_mid_s",
        "emblem=false,part=end": "banner_end_s", "emblem=true,part=top": "banner_eye_s",
        "emblem=true,part=middle": "banner_eye_s", "emblem=true,part=end": "banner_eye_s"}),
    "rift_drape": ("Rift Drape", True, {
        "emblem=false,part=top": "banner_top_s", "emblem=false,part=middle": "drape_s",
        "emblem=false,part=end": "drape_end_s", "emblem=true,part=top": "banner_eye_s",
        "emblem=true,part=middle": "banner_eye_s", "emblem=true,part=end": "banner_eye_s"}),
}
OTHER_NAMES = {"blood_glass": "Blood Glass", "rift_limb": "Rift Limb", "rift_branch": "Rift Branch",
               "rift_grate": "Rift Grate", "rift_chain": "Rift Chain"}
NO_PICKAXE = {"rift_ash", "charred_deadwood", "rift_limb", "rift_branch", "ember_cap", "ash_thorn", "gore_vine",
              "eye_banner", "rift_drape", "rift_reliquary"}

world = concept.make_world((2, 2, 2))
textures = concept.textures()
MODEL_BY_NAME = {name: world.models[i] for name, i in world.ids.items()}


def write(path, obj):
    obj = defight_model(obj)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def looks(name):
    """The concept texture's looks: itself and its "name~n" variants."""
    return [k for k in textures if k == name or k.startswith(name + "~")]


def file_of(name):
    return name.replace("~", "_")


def glows(name):
    glow = textures[name][1]
    return glow is not None and glow[..., 3].any()


def paint():
    out = A / "textures/block/rift"
    out.mkdir(parents=True, exist_ok=True)
    for name, (rgba, glow) in textures.items():
        if name.split("~")[0] in ("ichor", "channel"):
            continue
        Image.fromarray(rgba, "RGBA").save(out / f"{file_of(name)}.png")
        if glows(name):
            Image.fromarray(glow, "RGBA").save(out / f"{file_of(name)}_glow.png")
    # the game's chain model reads two 3 pixel strips from the left of its texture
    links = textures["chain"][0]
    strip = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    strip.paste(Image.fromarray(links[:, 5:11], "RGBA"), (0, 0))
    strip.save(out / "chain_block.png")


def uv_of(face, lo, hi):
    (x0, y0, z0), (x1, y1, z1) = lo, hi
    u0, v0, u1, v1 = {"north": (16 - x1, 16 - y1, 16 - x0, 16 - y0), "south": (x0, 16 - y1, x1, 16 - y0),
                      "east": (16 - z1, 16 - y1, 16 - z0, 16 - y0), "west": (z0, 16 - y1, z1, 16 - y0),
                      "up": (x0, z0, x1, z1), "down": (x0, 16 - z1, x1, 16 - z0)}[face]

    def inside(a, b):  # slide a span that sticks out of the texture back onto it
        shift = -a if a < 0 else 16 - b if b > 16 else 0
        return max(0, a + shift), min(16, b + shift)

    (u0, u1), (v0, v1) = inside(u0, u1), inside(v0, v1)
    return [round(v, 2) for v in (u0, v0, u1, v1)]


def element(lo, hi, side, top, used, light=False, cull=False):
    faces = {}
    for face in FACES:
        tex = top if face in ("up", "down") else side
        if light and not glows(tex):
            continue
        key = file_of(tex) + ("_glow" if light else "")
        used[key] = TEX + key
        faces[face] = {"texture": "#" + key, "uv": uv_of(face, lo, hi)}
        if cull:
            faces[face]["cullface"] = face
    if not faces:
        return None
    if light:  # a hair proud of the block, and shining by its own light
        lo = [v - 0.01 for v in lo]
        hi = [v + 0.01 for v in hi]
    out = {"from": [round(v, 2) for v in lo], "to": [round(v, 2) for v in hi], "faces": faces}
    if light:
        out["light_emission"] = 15
        out["shade"] = False
    return out


def boxes_model(path, boxes, particle, cull=False):
    """boxes: (lo, hi, side texture, top texture) in sixteenths, as the game has them."""
    used, elements = {}, []
    for lo, hi, side, top in boxes:
        elements.append(element(lo, hi, side, top, used, cull=cull))
        glowing = element(lo, hi, side, top, used, light=True, cull=cull)
        if glowing:
            elements.append(glowing)
    used["particle"] = TEX + file_of(particle)
    write(A / f"models/block/{path}.json", {"parent": "minecraft:block/block", "textures": used, "elements": elements})


def concept_boxes(model, look=0):
    """A concept block's boxes, mirrored north to south: the pictures count z northwards, the game southwards."""
    out = []
    for box, side, top in MODEL_BY_NAME[model]:
        lo = [float(v) * 16 for v in box.lo]
        hi = [float(v) * 16 for v in box.hi]
        names = []
        for i in (side, top):
            options = looks(world.names[i].split("~")[0])
            names.append(options[look % len(options)])
        out.append(([lo[0], lo[1], 16 - hi[2]], [hi[0], hi[1], 16 - lo[2]], names[0], names[1]))
    return out


def full(path, side, top):
    if not glows(side) and not glows(top):
        if side == top:
            model = {"parent": "minecraft:block/cube_all", "textures": {"all": TEX + file_of(side)}}
        else:
            model = {"parent": "minecraft:block/cube_column", "textures": {"side": TEX + file_of(side),
                                                                           "end": TEX + file_of(top)}}
        write(A / f"models/block/{path}.json", model)
    else:
        boxes_model(path, [([0, 0, 0], [16, 16, 16], side, top)], side, cull=True)


def cube_variants(block, side, top=None):
    """Writes one model per look; returns the weighted variants, natural stone turned four ways."""
    out = []
    sides = looks(side)
    for i, look in enumerate(sides):
        tops = looks(top) if top else [look]
        path = f"{block}_{i}"
        full(path, look, tops[i % len(tops)])
        turns = (0, 90, 180, 270) if side in TURNED else (0,)
        out += [{"model": f"{S}block/{path}", **({"y": y} if y else {})} for y in turns]
    return out


def cubes():
    for block, (_name, side, *top) in CUBES.items():
        variants = cube_variants(block, side, top[0] if top else None)
        write(A / f"blockstates/{block}.json", {"variants": {"": variants}})
        write(A / f"items/{block}.json", {"model": {"type": "minecraft:model", "model": f"{S}block/{block}_0"}})
    write(A / "blockstates/blood_glass.json", {"variants": {
        "arched=false": cube_variants("blood_glass", "window"),
        "arched=true": cube_variants("blood_glass_top", "window_top")}})
    write(A / "items/blood_glass.json", {"model": {"type": "minecraft:model", "model": S + "block/blood_glass_top_0"}})


def pillars():
    for block, (_name, side, top) in PILLARS.items():
        textures_ = {"side": TEX + side, "end": TEX + top}
        write(A / f"models/block/{block}.json", {"parent": "minecraft:block/cube_column", "textures": textures_})
        write(A / f"models/block/{block}_horizontal.json",
              {"parent": "minecraft:block/cube_column_horizontal", "textures": textures_})
        write(A / f"blockstates/{block}.json", {"variants": {
            "axis=y": {"model": f"{S}block/{block}"},
            "axis=z": {"model": f"{S}block/{block}_horizontal", "x": 90},
            "axis=x": {"model": f"{S}block/{block}_horizontal", "x": 90, "y": 90}}})
        write(A / f"items/{block}.json", {"model": {"type": "minecraft:model", "model": f"{S}block/{block}"}})
    # the dead tree's thin trunk and its branches
    boxes_model("rift_limb", [([3, 0, 3], [13, 16, 13], "deadwood", "deadwood_top")], "deadwood")
    write(A / "blockstates/rift_limb.json", {"variants": {
        "axis=y": {"model": S + "block/rift_limb"},
        "axis=z": {"model": S + "block/rift_limb", "x": 90},
        "axis=x": {"model": S + "block/rift_limb", "x": 90, "y": 90}}})
    boxes_model("rift_branch_core", [([6, 6, 6], [10, 10, 10], "deadwood", "deadwood")], "deadwood")
    boxes_model("rift_branch_arm", [([6, 6, 0], [10, 10, 6], "deadwood", "deadwood")], "deadwood")
    parts = [{"apply": {"model": S + "block/rift_branch_core"}}]
    for side, turn in (("north", {}), ("east", {"y": 90}), ("south", {"y": 180}), ("west", {"y": 270}),
                       ("up", {"x": 270}), ("down", {"x": 90})):
        parts.append({"when": {side: "true"}, "apply": {"model": S + "block/rift_branch_arm", **turn}})
    write(A / "blockstates/rift_branch.json", {"multipart": parts})
    write(A / "items/rift_branch.json", {"model": {"type": "minecraft:model", "model": S + "block/rift_branch_arm"}})


def copied(jar, ours, theirs, swap, models_done):
    """The game's blockstate for ``theirs`` and every model it names, renamed to ``ours``; ``swap`` maps its texture
    and full-block references to ours."""
    def rename(text, textures=True):
        for old, new in swap.items() if textures else ():
            text = re.sub(rf'"(minecraft:)?{re.escape(old)}"', f'"{new}"', text)
        return re.sub(rf'"(?:minecraft:)?block/{theirs}(_[a-z_]+)?"', lambda m: f'"{S}block/{ours}{m[1] or ""}"', text)

    state = jar.read(f"assets/minecraft/blockstates/{theirs}.json").decode()
    for ref in sorted(set(re.findall(rf'"minecraft:block/({theirs}(?:_[a-z_]+)?)"', state))):
        model = jar.read(f"assets/minecraft/models/block/{ref}.json").decode()
        path = ref.replace(theirs, ours, 1)
        write(A / f"models/block/{path}.json", json.loads(rename(model)))
        models_done.append(path)
    # the inventory models are not named by the blockstate
    for suffix in ("_inventory",):
        name = f"assets/minecraft/models/block/{theirs}{suffix}.json"
        if name in jar.namelist():
            write(A / f"models/block/{ours}{suffix}.json", json.loads(rename(jar.read(name).decode())))
    # a blockstate names only models, and the chain's model is called like its texture
    write(A / f"blockstates/{ours}.json", json.loads(rename(state, textures=False)))


def shapes():
    jar_path = next(p for p in (ROOT / "build/moddev/artifacts").glob("minecraft-patched-*.jar") if "sources" not in p.name)
    with zipfile.ZipFile(jar_path) as jar:
        for block, (_name, theirs, tex, base) in SHAPES.items():
            done = []
            swap = {"minecraft:block/stone_bricks": TEX + tex, "block/stone_bricks": TEX + tex}
            copied(jar, block, theirs, swap, done)
            if block.endswith("_slab"):  # the double slab is the full block
                state = A / f"blockstates/{block}.json"
                text = state.read_text(encoding="utf-8")
                text = text.replace('"minecraft:block/stone_bricks"', f'"{S}block/{base}_0"')
                state.write_text(text, encoding="utf-8")
            item = f"{block}_inventory" if block.endswith("_wall") else block
            write(A / f"items/{block}.json", {"model": {"type": "minecraft:model", "model": f"{S}block/{item}"}})
        copied(jar, "rift_grate", "iron_bars", {"minecraft:block/iron_bars": TEX + "grate"}, [])
        write(A / "models/item/rift_grate.json", {"parent": "minecraft:item/generated", "textures": {"layer0": TEX + "grate"}})
        write(A / "items/rift_grate.json", {"model": {"type": "minecraft:model", "model": S + "item/rift_grate"}})
        copied(jar, "rift_chain", "iron_chain", {"minecraft:block/iron_chain": TEX + "chain_block"}, [])
        write(A / "items/rift_chain.json", {"model": {"type": "minecraft:model", "model": S + "block/rift_chain"}})


def decor():
    for block, (_name, facing, states) in DECOR.items():
        variants = {}
        for condition, model in states.items():
            main_tex = world.names[MODEL_BY_NAME[model][0][1]].split("~")[0]
            count = len(looks(main_tex))
            models = []
            for look in range(count):
                path = f"{block}_{model}_{look}" if count > 1 else f"{block}_{model}"
                boxes = concept_boxes(model, look)
                boxes_model(path, boxes, boxes[0][2])
                models.append(path)
            if facing:
                for way, y in TURN_Y.items():
                    key = f"facing={way}" + (f",{condition}" if condition else "")
                    variants[key] = [{"model": f"{S}block/{p}", **({"y": y} if y else {})} for p in models]
            else:
                variants[condition] = [{"model": f"{S}block/{p}"} for p in models]
        write(A / f"blockstates/{block}.json", {"variants": variants})
        first = next(iter(variants.values()))[0]["model"]
        write(A / f"items/{block}.json", {"model": {"type": "minecraft:model", "model": first}})


def data():
    names = {k: v[0] for table in (CUBES, PILLARS, SHAPES, DECOR) for k, v in table.items()} | OTHER_NAMES
    path = A / "lang/en_us.json"
    lang = json.loads(path.read_text(encoding="utf-8"))
    lang.update({f"block.mechanical.{k}": v for k, v in names.items()})
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    def tag(rel, values):
        file = D / rel
        old = json.loads(file.read_text(encoding="utf-8")) if file.exists() else {"values": []}
        new = [v for v in values if v not in old["values"]]
        if new:
            old["values"] += new
            write(file, old)

    ids = sorted(names)
    tag("minecraft/tags/block/mineable/pickaxe.json", [S + i for i in ids if i not in NO_PICKAXE])
    for kind, group in (("stairs", "stairs"), ("slab", "slabs"), ("wall", "walls")):
        tag(f"minecraft/tags/block/{group}.json", [S + i for i in SHAPES if i.endswith("_" + kind)])
    for name in ("wither_immune", "dragon_immune", "features_cannot_replace"):
        tag(f"minecraft/tags/block/{name}.json", [S + "rift_reliquary"])
    return names


if __name__ == "__main__":
    paint()
    cubes()
    pillars()
    shapes()
    decor()
    print("rift blocks ok:", len(data()))
