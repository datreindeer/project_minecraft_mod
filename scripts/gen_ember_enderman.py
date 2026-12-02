"""The Ember Enderman (folklore.EmberEnderman, docs/wizard-quest-plan.md phase 3): skin, glow layer, spawn egg, its spawn
biome modifier and lang.

Look: the Enderman burnt through. The skin is vanilla's pattern turned to charcoal and warm ash, split by cracks that
glow like cooling lava; two swept-back horns grow from the crown (EmberEndermanClient: base 2x4x2, mid and tip 1 wide),
charred at the root and burning at the tips. The glow layer (drawn full-bright, additive) lights the eyes (white-hot
core, orange rim), the cracks over head, chest and back, an ember heart in the chest, the maw (seen when it opens its
jaw to scream), the horn tips and the hands and feet, which smoulder from the knuckles down. One hue ramp: deep red
-> orange -> yellow -> white.

Writes textures/entity/folklore/ember_enderman(_glow).png (64x64; top half laid out like vanilla's 64x32 Enderman, the
horns at y 32), textures/item/ember_enderman_spawn_egg.png (+ model, item definition), the biome modifier, lang.
Needs the merged Minecraft jar (vanilla Enderman skin). Run: python scripts/gen_ember_enderman.py [--preview out.png]
"""
import glob
import io
import json
import sys
import zipfile
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
A = ROOT / "src/main/resources/assets/mechanical"
D = ROOT / "src/main/resources/data/mechanical"
JAR = zipfile.ZipFile(sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))[-1])

CHAR, ASH = (16, 9, 11), (42, 22, 20)      # vanilla's black and dark grey, burnt warm
CRACK = (104, 30, 10)                       # a crack in the skin, dim (the glow layer lights it)
HORN = [(58, 32, 26), (74, 38, 28), (104, 44, 20), (150, 56, 14)]  # root -> tip, charred to hot
GLOW = {"r": (150, 34, 6), "o": (240, 104, 22), "y": (255, 176, 60), "w": (255, 238, 190)}


def vanilla(path):
    return Image.open(io.BytesIO(JAR.read(path))).convert("RGBA")


# Cracks: (x, y, level) on the 64x32 vanilla layout. level picks the glow: r dim, o orange, y bright, w white-hot.
CRACKS = []


def crack(points, level="o"):
    CRACKS.extend((x, y, level) for x, y in points)


# head (0,0; faces y 8..16: right 0-8, front 8-16, left 16-24, back 24-32; top 8-16 / 0-8)
# a crown of embers: the upper edge of the skull smoulders all round (side faces, row 8), brightest over the brow
crack([(x, 8) for x in (0, 1, 3, 5, 6, 16, 18, 19, 21, 23, 24, 26, 29, 31)], "r")
crack([(x, 8) for x in (11, 12, 13)], "o")
crack([(12, 1), (12, 2), (11, 3), (11, 4), (12, 5), (13, 5), (14, 6)], "r")            # crown, top face
crack([(9, 9), (10, 10), (10, 11)], "o")                                                # brow over the right eye
crack([(15, 9), (14, 10)], "o")                                                         # brow over the left eye
crack([(2, 9), (3, 10), (3, 11), (4, 12), (4, 13), (5, 14)], "r")                       # right temple
crack([(21, 9), (20, 10), (20, 11), (21, 12), (22, 13)], "r")                           # left temple
crack([(27, 8), (27, 9), (28, 10), (28, 11), (29, 12), (28, 13), (28, 14)], "o")        # back of the skull
crack([(9, 14), (9, 15), (14, 14), (15, 15)], "r")                                      # cheek scars under the eyes
# the jaw (0,16; front face 8-16, rows 27-32 show when it screams): a glowing maw and teeth
crack([(x, 27) for x in range(9, 15)], "y")
crack([(9, 28), (11, 28), (12, 28), (14, 28)], "o")
crack([(10, 29), (13, 29)], "r")
# body (32,16; faces y 20..32: right 32-36, front 36-44, left 44-48, back 48-56)
crack([(40, 20), (40, 21), (39, 22), (39, 23), (40, 24), (41, 25), (41, 26), (40, 27), (40, 28), (39, 29), (39, 30), (38, 31)], "o")
crack([(38, 22), (37, 21), (42, 24), (43, 23), (42, 28), (43, 29)], "r")              # branches off the chest seam
crack([(39, 24), (40, 23), (40, 25)], "y")                                              # the ember heart
crack([(51, 20), (51, 21), (52, 22), (52, 23), (51, 24), (51, 25), (52, 26), (53, 27), (53, 28)], "o")   # spine
crack([(49, 23), (50, 24), (55, 22), (54, 23)], "r")
crack([(33, 23), (34, 24), (34, 25), (45, 26), (46, 27), (46, 28)], "r")              # flanks
# limbs (56,0; 2x30x2: sides y 2..32 over x 56..64): flecks climbing, then the smouldering hands and feet
crack([(57, 9), (60, 14), (62, 11), (59, 19), (63, 17), (56, 22), (61, 23), (58, 25), (63, 24)], "r")
crack([(57, 26), (60, 27), (62, 26), (58, 28), (63, 28), (56, 28), (61, 29)], "o")
crack([(x, 30) for x in range(56, 64)], "y")
crack([(x, 31) for x in range(56, 64)], "w")
crack([(60, 0), (61, 0), (60, 1), (61, 1)], "w")                                        # under the hand / sole
# eyes: three pixels each on the front face, row 12
EYES = {(8, 12): "o", (9, 12): "w", (10, 12): "y", (13, 12): "y", (14, 12): "w", (15, 12): "o"}


def horn_rows():
    """{(x, y): (skin, glow level or None)} for the horn sheet at y 32: base 2x4x2 at (0,32), tip 1x3x1 at (8,32), mid
    1x4x1 at (16,32). Side rows run root (bottom) to tip (top) within each box."""
    out = {}

    def box(u, v, w, h, d, ramp, glow):
        for x in range(u + d, u + d + 2 * w):           # top and bottom faces
            for y in range(v, v + d):
                out[(x, y)] = (ramp[-1], glow[0])
        for j in range(h):                               # sides: row j=0 is the top end of the box
            for x in range(u, u + 2 * (w + d)):
                out[(x, v + d + j)] = (ramp[min(len(ramp) - 1, h - 1 - j)], glow[min(len(glow) - 1, j)])

    box(0, 32, 2, 4, 2, HORN[:2], [None])
    box(16, 32, 1, 4, 1, HORN[1:3], ["r", "r", None])
    box(8, 32, 1, 3, 1, HORN[2:], ["w", "y", "o"])
    # charred grain on the base: a hot fleck on two sides
    for x, y in ((1, 36), (5, 37)):
        out[(x, y)] = (CRACK, "r")
    return out


def skin_and_glow():
    van = vanilla("assets/minecraft/textures/entity/enderman/enderman.png")
    skin = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    glow = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    for y in range(32):
        for x in range(64):
            r, g, b, a = van.getpixel((x, y))
            if a:
                skin.putpixel((x, y), (*(CHAR if r < 11 else ASH if r < 100 else ASH), 255))
    for x, y, level in CRACKS:
        if skin.getpixel((x, y))[3]:
            skin.putpixel((x, y), (*CRACK, 255))
            glow.putpixel((x, y), (*GLOW[level], 255))
    for (x, y), level in EYES.items():
        skin.putpixel((x, y), (255, 120, 30, 255))
        glow.putpixel((x, y), (*GLOW[level], 255))
    for (x, y), (c, level) in horn_rows().items():
        skin.putpixel((x, y), (*c, 255))
        if level:
            glow.putpixel((x, y), (*GLOW[level], 255))
    return skin, glow


def egg():
    """The vanilla Enderman egg recoloured: charcoal shell, ember spots instead of black ones."""
    van = vanilla("assets/minecraft/textures/item/enderman_spawn_egg.png")
    out = Image.new("RGBA", van.size, (0, 0, 0, 0))
    lum = sorted({sum(van.getpixel((x, y))[:3]) for x in range(van.width) for y in range(van.height) if van.getpixel((x, y))[3]})
    for y in range(van.height):
        for x in range(van.width):
            r, g, b, a = van.getpixel((x, y))
            if not a:
                continue
            if b > r + 30:  # vanilla's magenta spots -> embers, brightest in the middle
                t = min(1.0, (r + g + b) / 450)
                c = (int(200 + 55 * t), int(70 + 120 * t), int(10 + 60 * t))
            else:
                t = (r + g + b) / max(1, lum[-1])
                c = tuple(int(lo + (hi - lo) * t) for lo, hi in zip((10, 6, 8), (70, 38, 32)))
            out.putpixel((x, y), (*c, a))
    return out


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def preview(skin, glow, path):
    """Five-side picture through scripts/model_preview.py (the jaw left out: it sits inside the head until it screams)."""
    sys.path.insert(0, str(HERE))
    from model_preview import preview as render

    def part(name, parent, pivot, rot, key, box, mirror=False):
        return {"name": name, "parent": parent, "pivot": pivot, "rot": rot, "cubes": [{"key": key, "box": box, "mirror": mirror}]}

    parts = [part("body", None, [0, -14, 0], [0, 0, 0], "body", [-4, 0, -2, 8, 12, 4]),
             part("head", None, [0, -13, 0], [0, 0, 0], "head", [-4, -8, -4, 8, 8, 8]),
             part("right_arm", None, [-5, -12, 0], [0, 0, 0], "limb", [-1, -2, -1, 2, 30, 2]),
             part("left_arm", None, [5, -12, 0], [0, 0, 0], "limbm", [-1, -2, -1, 2, 30, 2], True),
             part("right_leg", None, [-2, -5, 0], [0, 0, 0], "limb", [-1, 0, -1, 2, 30, 2]),
             part("left_leg", None, [2, -5, 0], [0, 0, 0], "limbm", [-1, 0, -1, 2, 30, 2], True)]
    for side, n in ((-1, "right"), (1, "left")):
        m = side > 0
        parts += [part(n + "_horn", "head", [side * 3.0, -7.5, 0.5], [-0.35, 0, side * 0.55], "hb" + n, [-1, -4, -1, 2, 4, 2], m),
                  part(n + "_mid", n + "_horn", [0, -3.6, 0], [-0.35, 0, side * -0.25], "hm" + n, [-0.5, -4, -0.5, 1, 4, 1], m),
                  part(n + "_tip", n + "_mid", [0, -3.8, 0], [-0.4, 0, side * -0.3], "ht" + n, [-0.5, -3, -0.5, 1, 3, 1], m)]
    uv = {"body": (32, 16), "head": (0, 0), "limb": (56, 0), "limbm": (56, 0)}
    for n in ("right", "left"):
        uv.update({"hb" + n: (0, 32), "hm" + n: (16, 32), "ht" + n: (8, 32)})
    lit = skin.copy()  # the preview lights glowing texels in their skin colour: show the glow layer's colour there
    lit.alpha_composite(glow)
    render(parts, uv, (64, 64), lit, glow, path, title="Ember Enderman")


if __name__ == "__main__":
    skin, glow = skin_and_glow()
    tex = A / "textures/entity/folklore"
    tex.mkdir(parents=True, exist_ok=True)
    skin.save(tex / "ember_enderman.png")
    glow.save(tex / "ember_enderman_glow.png")
    egg().save(A / "textures/item/ember_enderman_spawn_egg.png")
    write(A / "models/item/ember_enderman_spawn_egg.json",
          {"parent": "minecraft:item/generated", "textures": {"layer0": "mechanical:item/ember_enderman_spawn_egg"}})
    write(A / "items/ember_enderman_spawn_egg.json", {"model": {"type": "minecraft:model", "model": "mechanical:item/ember_enderman_spawn_egg"}})
    # Overworld nights only: EmberEnderman.canSpawn adds night, open sky, 1 in 10 and one at a time on top of weight 1
    write(D / "neoforge/biome_modifier/add_ember_enderman.json", {
        "type": "neoforge:add_spawns", "biomes": "#minecraft:is_overworld",
        "spawners": [{"type": "mechanical:ember_enderman", "weight": 1, "count": {"type": "minecraft:uniform", "min_inclusive": 1, "max_inclusive": 1}}]})
    lang_path = A / "lang/en_us.json"
    lang = json.loads(lang_path.read_text(encoding="utf-8"))
    lang.update({"entity.mechanical.ember_enderman": "Ember Enderman", "item.mechanical.ember_enderman_spawn_egg": "Ember Enderman Spawn Egg"})
    lang_path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    if "--preview" in sys.argv:
        preview(skin, glow, sys.argv[sys.argv.index("--preview") + 1])
    print("ember enderman ok")
