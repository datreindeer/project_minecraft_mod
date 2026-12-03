"""The Oak gifts (people/OakGifts.java, docs/oak-quest-plan.md phase 1): Harvest Wreath, Sunken Idol, Keeper's Salve,
Light-Bearer's Candle (flame animated), Sprite Glass. Writes the 16x16 textures (hand-drawn pixel grids below), item models
and item definitions, the wreath recipe and lang. Standalone: any time before gen_block_items / gen_advancements / gen_registry.
The idol's chest chance sits in gen_folklore.py (chests/bog_grave), the glass's Charm slot in gen_equipment.py.
Run: python scripts/gen_oak_gifts.py [--sheet build/oak_gifts_sheet.png]
"""
import json
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
A = ROOT / "src/main/resources/assets/mechanical"
D = ROOT / "src/main/resources/data/mechanical"
M = "mechanical:"

NAMES = {"harvest_wreath": "Harvest Wreath", "sunken_idol": "Sunken Idol", "keepers_salve": "Keeper's Salve",
         "light_bearers_candle": "Light-Bearer's Candle", "sprite_glass": "Sprite Glass"}
TOOLTIPS = {"harvest_wreath": "A summer gift for the Keeper of the Oak",
            "sunken_idol": "Carved in bog oak, long ago, and given to the bog",
            "keepers_salve": "Rub on: stops bleeding and draws out arrows at once",
            "light_bearers_candle": "Never burns down; lights the way in either hand",
            "sprite_glass": "Worn as a charm: +10 Sight, the hidden folk show sooner"}

# Hand-drawn 16x16 sprites: one char per pixel, '.' is transparent, every other char is looked up in the item's palette
# (a 4th value is alpha).
SPRITES = {}

# Harvest Wreath: a braided ring of grass and Plant Fibre (dark rim, light braid strands catching the light from the top
# left), two blue harebells and a pink cat's foot at the top, two raspberries on the left, a chanterelle on the right, and a
# straw bow with two loose ends at the bottom.
SPRITES["harvest_wreath"] = ({
    "o": (34, 48, 20), "d": (58, 86, 32), "m": (88, 122, 44), "l": (132, 162, 66), "L": (176, 200, 98),
    "f": (150, 120, 58), "F": (206, 180, 104), "Y": (240, 222, 150),
    "b": (44, 60, 150), "B": (98, 126, 222), "W": (176, 196, 255),
    "p": (196, 112, 156), "P": (246, 196, 222), "Q": (255, 240, 246),
    "r": (122, 14, 34), "R": (196, 40, 64), "w": (255, 150, 160),
    "c": (176, 100, 20), "C": (232, 166, 48), "h": (255, 216, 116)}, [
    "................",
    ".....oooooo.....",
    "...ooBWldLmoo...",
    "..obBbmlBWlPQo..",
    "..oLmloobBbPpo..",
    ".olmdo....opdmo.",
    ".oRwmo....hCCCc.",
    ".RwRdo.....cCco.",
    ".orRwRo....oCdo.",
    ".odrRdo...olcdo.",
    "..odmlmooolmddo.",
    "..odlmLFYmldmo..",
    "...oodfYFfdoo...",
    ".....oFfoFo.....",
    "......Fo.oF.....",
    "......f...f.....",
])

# Sunken Idol: an old carved bog-oak figure, black-brown and wet: round head with deep eye holes and a hard brow, arms carved
# flat on the body, the legs a split fork, a wet sheen down the left, peat-moss in the cracks.
SPRITES["sunken_idol"] = ({
    "o": (16, 11, 8), "d": (40, 28, 18), "m": (66, 48, 30), "l": (98, 74, 46), "h": (138, 112, 76), "s": (178, 160, 124),
    "g": (70, 92, 38), "G": (108, 132, 56), "k": (6, 4, 2)}, [
    "................",
    "......oooo......",
    ".....ohlmmo.....",
    ".....ollmdo.....",
    ".....okhlko.....",
    ".....oldddo.....",
    "......odmo......",
    ".....ohlmdo.....",
    "....ohklmkmo....",
    "....ohdlmdmo....",
    "....oskllmdo....",
    "....ohhhlldo....",
    "....oldgddmo....",
    "....ohmoomdo....",
    "....shmoGdmo....",
    "....oooooooo....",
])

# Keeper's Salve: a little round box of birch bark (white with black marks, its rim tied with green-dyed cord), the lid set
# aside on its edge; the salve inside is a moss-green balm with a pale sheen and a sprig of oak leaf pressed into it.
SPRITES["keepers_salve"] = ({
    "o": (30, 26, 22), "e": (110, 104, 92), "E": (168, 160, 144), "W": (226, 220, 204), "X": (250, 248, 238), "k": (40, 36, 30),
    "g": (40, 82, 34), "G": (70, 128, 50), "v": (112, 172, 74), "V": (178, 222, 128), "z": (226, 248, 190),
    "t": (36, 92, 66), "T": (60, 136, 96),
    "a": (60, 102, 28), "A": (118, 156, 44)}, [
    "................",
    "............V...",
    "...........VzV..",
    "............V...",
    "...oooooooooo...",
    "..oWXWWWWWWEeo..",
    "..oWggGGvvGgeo..",
    "..oXgvVzAavGeo..",
    "..oWGvvAaAvgeo..",
    "..oTTtTTTtTTto..",
    "..oXWkkWWEkEeo..",
    "..oXWWWWkkEEeo..",
    "..oWkkWWWEEkeo..",
    "..oXWWWkkWEEeo..",
    "...oWWWWEEEeo...",
    "....oooooooo....",
])

# Light-Bearer's Candle: a fat beeswax candle (honey-gold, wax run down one side) on a small dark-oak dish with a ring
# handle; its flame is warm gold with a leaf-green heart (the Oak's magic: it never burns down). The flame flickers: the
# frames below are drawn over the candle.
CANDLE = {
    "o": (40, 24, 12), "w": (150, 96, 30), "W": (206, 146, 52), "x": (240, 192, 92), "X": (255, 230, 160),
    "q": (60, 40, 22), "n": (98, 66, 36), "N": (140, 100, 56), "K": (20, 16, 12),
    "1": (255, 150, 40), "2": (255, 206, 80), "3": (255, 246, 196), "4": (150, 236, 110), "5": (84, 196, 70),
    "y": (255, 196, 90, 110)}
CANDLE_BODY = [
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    ".......K........",
    ".....oXXxwo.....",
    ".....oxXWwo.....",
    ".....oxxWwo.....",
    ".....oXxWwo.....",
    ".....oxWWwo.....",
    "...qqoxWwwoqq...",
    "..qNNNnnnnNNNq..",
    "...qnnnnnnnnq...",
    "....qqqqqqqq....",
]
FLAMES = [  # rows 0..5 over the body (the wick stays at row 6); '.' leaves it
    ["................",
     ".......y........",
     "......y1y.......",
     ".....y121y......",
     ".....y232y......",
     ".....y242y......",
     "......y1y......."],
    ["................",
     "........y.......",
     ".......y1y......",
     "......y12y......",
     ".....y1232y.....",
     ".....y242y......",
     "......y1y......."],
    ["................",
     "................",
     ".......y........",
     "......y21y......",
     ".....y232y......",
     ".....y242y......",
     "......y1y......."],
    ["................",
     "......y.........",
     "......y1........",
     ".....y12y.......",
     ".....y232y......",
     ".....y242y......",
     "......y1y......."],
]
CANDLE_FRAMETIME = 3


def candle_frame(i):
    rows = [list(r) for r in CANDLE_BODY]
    for y, row in enumerate(FLAMES[i]):
        for x, ch in enumerate(row):
            if ch != "." and rows[y][x] in ".K":
                rows[y][x] = ch
    return ["".join(r) for r in rows]


SPRITES["light_bearers_candle"] = (CANDLE, candle_frame(0))

# Sprite Glass: a round lens of pale green glass in a carved oak-wood rim with two little oak leaves at its sides, hung from
# a cord loop like the other charms. A shine streak crosses the glass and a tiny green sprite-glint shows inside it; a faint
# green glow (g, half clear) round the rim.
SPRITES["sprite_glass"] = ({
    "c": (150, 116, 70), "C": (96, 70, 40),
    "o": (36, 24, 14), "d": (78, 52, 28), "m": (120, 84, 46), "l": (166, 124, 72),
    "a": (60, 104, 30), "A": (112, 160, 52),
    "e": (70, 120, 108), "E": (120, 176, 152), "i": (176, 222, 196), "I": (222, 248, 232), "s": (255, 255, 250),
    "v": (110, 230, 90), "V": (210, 255, 170), "g": (150, 255, 140, 80)}, [
    "......cccc......",
    ".....C....C..g..",
    ".....C....C.gVg.",
    "......CmmC...g..",
    "....oodlldoo....",
    "...odmeEEEmdo...",
    "..odeEiIsiEedo..",
    "aAomEiIsEiEEmoAa",
    ".aAoEIsiEVEemoA.",
    "..aomEsiEvVEdoa.",
    "..odeEiEEEEedo..",
    "..odmeEEEEemdo..",
    "...odmeeeemdo...",
    "....oodmmdoo....",
    "......oooo......",
    "................",
])


def draw(palette, rows):
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), rows
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                im.putpixel((x, y), (*palette[ch], 255)[:4])
    return im


def pictures():
    return {n: draw(*v) for n, v in SPRITES.items()}


def candle_strip():
    strip = Image.new("RGBA", (16, 16 * len(FLAMES)))
    for i in range(len(FLAMES)):
        strip.paste(draw(CANDLE, candle_frame(i)), (0, 16 * i))
    return strip


def sheet(path):
    """Contact sheet at 16x: every sprite on a dark and a light ground, the candle's frames, and the sprites at 2x beside
    some existing items for scale and style."""
    S, pad = 16, 8
    pics = pictures()
    refs = [n for n in ("atlas_charm", "ancient_amber", "bone_charm", "marmot_salve", "bog_torc") if (A / f"textures/item/{n}.png").exists()]
    w = (len(pics) * (16 * S + pad)) + pad
    h = 2 * (16 * S + pad) + (16 * 4 + pad) * 2 + pad
    out = Image.new("RGBA", (max(w, len(FLAMES) * (16 * S + pad) + pad), h), (40, 40, 48, 255))
    for row, ground in enumerate(((52, 52, 62, 255), (198, 198, 198, 255))):
        for i, im in enumerate(pics.values()):
            x, y = pad + i * (16 * S + pad), pad + row * (16 * S + pad)
            out.paste(Image.new("RGBA", (16 * S, 16 * S), ground), (x, y))
            out.alpha_composite(im.resize((16 * S, 16 * S), Image.NEAREST), (x, y))
    y = pad + 2 * (16 * S + pad)
    small = list(pics.values()) + [Image.open(A / f"textures/item/{n}.png").convert("RGBA").crop((0, 0, 16, 16)) for n in refs]
    small += [draw(CANDLE, candle_frame(i)) for i in range(len(FLAMES))]
    for i, im in enumerate(small):
        out.paste(Image.new("RGBA", (64, 64), (139, 139, 139, 255)), (pad + i * 72, y))
        out.alpha_composite(im.resize((64, 64), Image.NEAREST), (pad + i * 72, y))
    out.save(path)


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    if "--sheet" in sys.argv:
        sheet(Path(sys.argv[sys.argv.index("--sheet") + 1]))
        sys.exit()
    (A / "textures/item").mkdir(parents=True, exist_ok=True)
    for name, im in pictures().items():
        if name == "light_bearers_candle":
            candle_strip().save(A / f"textures/item/{name}.png")
            write(A / f"textures/item/{name}.png.mcmeta", {"animation": {"frametime": CANDLE_FRAMETIME,
                                                                         "frames": [0, 1, 2, 1, 0, 3, 2, 3]}})
        else:
            im.save(A / f"textures/item/{name}.png")
        write(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": M + "item/" + name}})
        write(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": M + "item/" + name}})
    # the wreath: a ring of Plant Fibre with a flower, berries or a mushroom at each corner
    write(D / "recipe/harvest_wreath.json", {
        "type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["HPK", "P P", "RPC"],
        "key": {"H": M + "harebell", "K": M + "cats_foot", "P": M + "plant_fibre", "R": M + "raspberries", "C": M + "chanterelle"},
        "result": {"id": M + "harvest_wreath"}})
    path = A / "lang/en_us.json"
    lang = json.loads(path.read_text(encoding="utf-8"))
    lang.update({f"item.mechanical.{k}": v for k, v in NAMES.items()})
    lang.update({f"tooltip.mechanical.{k}": v for k, v in TOOLTIPS.items()})
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print("oak gifts ok")
