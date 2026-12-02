"""The magic goods (people/MagicGoods.java): arcane dust (and its ember Superior kind), starfall shard, four gems, four runes,
the Runed Core, the Atlas Charm. Writes the 16x16
textures (hand-drawn pixel grids below), item models and item definitions, and lang. Any time before gen_block_items / gen_advancements.
Run: python scripts/gen_magic_goods.py
"""
import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
A = ROOT / "src/main/resources/assets/mechanical"
M = "mechanical:"

NAMES = {"arcane_dust": "Arcane Dust", "starfall_shard": "Starfall Shard", "seers_eye": "Seer's Eye", "emberheart": "Emberheart",
         "dawnstone": "Dawnstone", "nightglass": "Nightglass", "rune_of_flame": "Rune of Flame", "rune_of_frost": "Rune of Frost",
         "rune_of_light": "Rune of Light", "rune_of_ward": "Rune of Ward",
         "superior_arcane_dust": "Superior Arcane Dust", "runed_core": "Runed Core",
         "atlas_charm": "Atlas Charm"}
TOOLTIPS = {"tooltip.mechanical.atlas_charm.minimap": "Worn as a charm: a minimap of the land you have explored",
            "tooltip.mechanical.atlas_charm.reach": "Your map fills in twice as far round you"}

# Hand-drawn 16x16 sprites: one char per pixel, '.' is transparent, every other char is looked up in the item's palette.
SPRITES = {}

SPRITES["arcane_dust"] = ({
    "o": (46, 12, 70), "O": (70, 22, 104), "d": (98, 34, 140), "m": (146, 58, 188), "l": (194, 104, 226),
    "h": (232, 168, 250), "s": (255, 244, 255)}, [
    "................",
    "................",
    "............h...",
    "...........hsh..",
    ".......OO...h...",
    "......Olmo......",
    ".....Olhmdo.....",
    "....Olsldmdo....",
    "...Omlmlhmddo...",
    "..Omhlmdmlmddo..",
    "..Olmlmmdsmmdo..",
    "..Odlhmdmmdmdo..",
    "...odmlmddmdo...",
    "....oodmdddoo...",
    "......oooo......",
    "................"])

# the Ember Enderman's dust (docs/wizard-quest-plan.md): the same heap in ember orange, with a second spark
SPRITES["superior_arcane_dust"] = ({
    "o": (74, 18, 6), "O": (116, 36, 10), "d": (166, 60, 14), "m": (218, 100, 24), "l": (248, 150, 44),
    "h": (255, 206, 112), "s": (255, 250, 222)}, [
    "................",
    "...h............",
    "..hsh.......h...",
    "...h.......hsh..",
    ".......OO...h...",
    "......Olmo......",
    ".....Olhmdo.....",
    "....Olsldmdo....",
    "...Omlmlhmddo...",
    "..Omhlmdmlmddo..",
    "..Olmlmmdsmmdo..",
    "..Odlhmdmmdmdo..",
    "...odmlmddmdo...",
    "....oodmdddoo...",
    "......oooo......",
    "................"])

# Runed Core: a Runed Shard ground into a faceted core, its rune lit by both dusts (purple left, ember right), a purple and an
# ember spark; a and b are half-clear glow beside the rims
SPRITES["runed_core"] = ({
    "o": (20, 12, 24), "d": (44, 34, 50), "m": (66, 54, 74), "l": (92, 78, 102), "h": (122, 108, 134),
    "p": (150, 60, 210), "P": (190, 100, 240), "q": (240, 200, 255), "a": (170, 90, 230, 120),
    "e": (230, 110, 30), "E": (250, 150, 50), "y": (255, 226, 150), "b": (250, 140, 40, 120), "w": (255, 250, 236)}, [
    "................",
    "..P.............",
    ".PqP.oooooo.....",
    "..P.ohhhlllo....",
    "...ohPhPlEmmo...",
    "...phhqwymmme...",
    "..aphllwmmmmeb..",
    "..apllPwEmmdeb..",
    "..apllmwmmddeb..",
    "..aplmmymdddeb..",
    "...pmmmEdddde...",
    "...ommeEedddo...",
    "....omdddddo.E..",
    ".....oooooo.EyE.",
    ".............E..",
    "................"])

# Atlas Charm (charm slot, the Order's fourth reward): a brass compass rose on a gold loop like the other charms, a blue
# enamel face with the north point in red, a faint sky-blue glow (g, half clear) at its sides and one spark
SPRITES["atlas_charm"] = ({
    "o": (54, 32, 12), "h": (246, 214, 120), "B": (210, 160, 60), "b": (150, 98, 34), "c": (214, 170, 72), "C": (140, 96, 36),
    "e": (26, 40, 84), "E": (50, 76, 138), "d": (112, 134, 190), "R": (236, 76, 52), "r": (150, 34, 26),
    "Y": (255, 228, 122), "y": (198, 148, 52), "w": (255, 252, 232), "g": (120, 220, 255, 90), "s": (232, 252, 255)}, [
    ".....ccccc......",
    "....C.....C..g..",
    "....C.....C.gsg.",
    ".....C...C...g..",
    "......cBc.......",
    ".....ooooo......",
    "...oohhhhboo....",
    "..ohhEeReebbo...",
    "..ohEdeRedebo...",
    ".gohEeRRreebog..",
    ".gohyYYwYyybog..",
    ".gohEeYYyeebog..",
    "..ohEdeYedebo...",
    "..ohEeeyeebbo...",
    "...oobbbbboo....",
    ".....ooooo......"])

SPRITES["starfall_shard"] = ({
    "O": (48, 78, 150), "o": (24, 40, 96), "d": (70, 104, 182), "m": (122, 162, 226), "l": (182, 212, 248),
    "h": (226, 240, 255), "y": (255, 232, 160), "w": (255, 252, 230), "s": (255, 255, 255), "t": (200, 228, 255)}, [
    "................",
    "...t..........O.",
    "..tst........Oho",
    "...t........Ohlo",
    "...........Ohlmo",
    "..........Ohllmo",
    "........OOhlwlmo",
    ".......Ohlwywmdo",
    "......Ohllwlmdo.",
    ".....Ohlllllmdo.",
    "....Ohlmllmddo..",
    "...Ohlmmmddo....",
    "..Oolmmddo......",
    "..Oodddoo.......",
    "...ooo..........",
    "................"])

SPRITES["seers_eye"] = ({
    "O": (26, 54, 128), "o": (12, 24, 70), "d": (34, 72, 164), "m": (60, 118, 224), "l": (112, 172, 248),
    "h": (184, 224, 255), "w": (255, 255, 255), "i": (16, 40, 104), "k": (64, 176, 228), "c": (120, 222, 255),
    "C": (190, 246, 255), "p": (6, 12, 40)}, [
    "................",
    "................",
    "................",
    ".....OOOOOO.....",
    "...OOhwhllmoo...",
    "..Olhliiiimmdo..",
    ".Olhliwkkkimddo.",
    ".Ollmicppcimddo.",
    ".OlmmiCppCidddo.",
    ".OmmdiCCCCidddo.",
    "..omddiiiidddo..",
    "...oomdddddoo...",
    ".....oooooo.....",
    "................",
    "................",
    "................"])

SPRITES["emberheart"] = ({
    "O": (110, 18, 12), "o": (64, 8, 6), "d": (150, 30, 16), "m": (214, 66, 26), "l": (246, 128, 48),
    "h": (255, 194, 96), "y": (255, 242, 186), "w": (255, 255, 236)}, [
    "................",
    "................",
    "................",
    "...OOOO..OOOO...",
    "..OlwhlOOllmmo..",
    ".Olhhllmmllmmdo.",
    ".Ollmllhhllmmdo.",
    ".Omlmlhyyhlmddo.",
    "..Ommlhyyhlddo..",
    "...Omllhhlddo...",
    "....Omllmddo....",
    ".....Ommddo.....",
    "......oddo......",
    ".......oo.......",
    "................",
    "................"])

SPRITES["dawnstone"] = ({
    "O": (156, 70, 40), "o": (104, 38, 30), "e": (186, 86, 48), "r": (214, 104, 78), "d": (232, 132, 52), "m": (248, 176, 70),
    "l": (255, 214, 110), "h": (255, 238, 168), "w": (255, 253, 228)}, [
    "................",
    ".......Oo.......",
    "......Owho......",
    ".....Ohwlmo.....",
    "...O.Ohlmdo.....",
    "..OwoehlmdO.....",
    ".OhlmehlmdO.O...",
    ".OhlmewlmdeOho..",
    ".Ohlmehlmdelmdo.",
    ".Olmdehlmdelmdo.",
    ".Olmdelmdrelmdo.",
    ".Olmdelmdremdro.",
    ".Omdrelmdremdro.",
    ".Odrremdrredrro.",
    "..oooooooooooo..",
    "................"])

SPRITES["nightglass"] = ({
    "O": (48, 24, 84), "o": (16, 6, 30), "d": (40, 20, 72), "m": (76, 42, 126), "l": (124, 82, 188),
    "h": (184, 142, 242), "s": (240, 220, 255)}, [
    "................",
    "......O.........",
    ".....Oho........",
    ".....Ohdo.......",
    "....Ohlddo......",
    "....Ohlmddo.....",
    "...Ohlmmdddo....",
    "...Ohlmsmddlo...",
    "..Ohlmmmddlmdo..",
    "..Olmmdddlmddo..",
    "...Olmddlmmdo...",
    "....Olmlmmsdo...",
    ".....Odlmddo....",
    "......Olmdo.....",
    ".......ooo......",
    "................"])

STONE = {"O": (92, 92, 102), "o": (58, 58, 66), "n": (134, 134, 144), "m": (160, 160, 168), "l": (186, 186, 194),
         "h": (210, 210, 216)}
SPRITES["rune_of_flame"] = ({**STONE, "g": (92, 52, 40), "r": (222, 86, 28), "G": (255, 150, 40), "c": (255, 230, 140)}, [
    "................",
    "................",
    "....OOOOOOO.....",
    "...Ohllglllo....",
    "..Ohmmgrgmmno...",
    "..OhmgrGgmgno...",
    "..OhmgrGrgrgo...",
    "..OhgrGcGrGgo...",
    "..OgrGccGGrgo...",
    "..OgrGcccGrgo...",
    "..OhgrGGGrgno...",
    "...ongggggno....",
    "....ooooooo.....",
    "................",
    "................",
    "................"])
SPRITES["rune_of_frost"] = ({**STONE, "g": (56, 80, 108), "G": (126, 212, 255), "c": (236, 250, 255)}, [
    "................",
    "................",
    "....OOOOOOO.....",
    "...Ohllglllo....",
    "..OhmggGggmno...",
    "..OhgGgGgGgno...",
    "..OhggGGGggno...",
    "..OgGGGcGGGgo...",
    "..OhggGGGggno...",
    "..OhgGgGgGgno...",
    "..OhmggGggmno...",
    "...onnngnnno....",
    "....ooooooo.....",
    "................",
    "................",
    "................"])
SPRITES["rune_of_light"] = ({**STONE, "g": (112, 94, 56), "G": (255, 212, 84), "c": (255, 240, 170), "w": (255, 255, 230)}, [
    "................",
    "................",
    "....OOOOOOO.....",
    "...Ohllllllo....",
    "..OhGmmGmmGno...",
    "..OhmGGGGGgno...",
    "..OhmGcccGgno...",
    "..OhGGcwcGGgo...",
    "..OhmGcccGgno...",
    "..OhmGGGGGgno...",
    "..OhGmmGmmGno...",
    "...onnnnnnno....",
    "....ooooooo.....",
    "................",
    "................",
    "................"])
SPRITES["rune_of_ward"] = ({**STONE, "g": (50, 88, 52), "G": (110, 224, 100), "c": (204, 255, 184)}, [
    "................",
    "................",
    "....OOOOOOO.....",
    "...Ogggggggo....",
    "..OgGGGGGGGgo...",
    "..OgGGGcGGGgo...",
    "..OgGcccccGgo...",
    "..OgGGGcGGGgo...",
    "..OhgGGcGGgno...",
    "..OhmgGGGgmno...",
    "..OhmmgGgmmno...",
    "...onnngnnno....",
    "....ooooooo.....",
    "................",
    "................",
    "................"])


def draw(palette, rows):
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), rows
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                im.putpixel((x, y), (*palette[ch], 255)[:4])  # a 4th palette value is alpha
    return im


def pictures():
    return {n: draw(*v) for n, v in SPRITES.items()}


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    for name, im in pictures().items():
        (A / "textures/item").mkdir(parents=True, exist_ok=True)
        im.save(A / f"textures/item/{name}.png")
        write(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": M + "item/" + name}})
        write(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": M + "item/" + name}})
    path = A / "lang/en_us.json"
    lang = json.loads(path.read_text(encoding="utf-8"))
    lang.update({f"item.mechanical.{k}": v for k, v in NAMES.items()})
    lang.update(TOOLTIPS)
    path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print("magic goods ok")
