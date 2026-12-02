"""Faction emblems for the Relations screen (client/clan/RelationsScreen): 16x16 GUI sprites, one per faction.
Wizard Order: a starry pointed hat. Stone Watchers: a standing stone with its glowing watcher eye.
Children of the Oak: an oak leaf with an acorn. Caplings: a spotted toadstool cap with a little face.
Standalone texture script. Run: python scripts/gen_faction_emblems.py [preview.png]"""
import sys
from pathlib import Path
from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/textures/gui/sprites/relations"

# '.' empty; every icon names its own palette
ICONS = {
    "wizards": ({"o": (30, 18, 46), "d": (62, 38, 112), "m": (92, 62, 168), "l": (128, 98, 210), "h": (176, 150, 240),
                 "g": (196, 146, 44), "y": (246, 214, 104), "s": (255, 248, 200)}, [
        "............oo..",
        "..........oolho.",
        ".........olmmo..",
        "........olmdo...",
        "........olmdo...",
        ".......olmmmdo..",
        ".......olmmydo..",
        "......olmmymmdo.",
        "......olmmmysdo.",
        ".....olmsmmmmmdo",
        "....oyygygygyggo",
        "....oggggggggddo",
        ".oolmmmmmmmmmdoo",
        "olhmmmmmmmmmmmdo",
        ".oddddddddddddo.",
        "..oooooooooooo..",
    ]),
    "watchers": ({"o": (28, 28, 32), "d": (84, 86, 90), "m": (124, 126, 128), "l": (164, 166, 166), "h": (200, 202, 200),
                  "c": (60, 200, 210), "e": (180, 250, 255), "k": (30, 110, 120), "g": (78, 120, 50), "f": (110, 160, 66)}, [
        "......oooo......",
        ".....ohllmo.....",
        "....ohlmmmdo....",
        "....olmmmmdo....",
        "....olmkkmdo....",
        "...olmkcckmdo...",
        "...olkceeckdo...",
        "...olmkcckmdo...",
        "...olmmkkmmdo...",
        "...olmmmmdmdo...",
        "...olmdmmmmdo...",
        "...olmmdmmmddo..",
        "..olmmmmmmmmddo.",
        ".offfgffffgfffgo",
        "ogfgggfggggfgggo",
        ".oooooooooooooo.",
    ]),
    "oak": ({"o": (22, 40, 18), "C": (84, 54, 30), "D": (46, 92, 34), "G": (74, 136, 46), "L": (120, 184, 70), "H": (170, 220, 110),
             "b": (92, 60, 32), "c": (150, 108, 60), "a": (190, 132, 62), "n": (148, 96, 44), "t": (228, 182, 108)}, [
        ".....oo.........",
        "....oHGo........",
        "...oGHGGo.......",
        "..oGGHGGDo......",
        "...ooHGDo.......",
        ".ooGGHGGDoo.....",
        "oLGGGHGGGGDo....",
        "oGGGGHGGGGDo....",
        ".ooGGHGGDoo.....",
        "..oLGHGGDo.ob...",
        ".oLGGHGGGDoccco.",
        "..ooGHGDooCCCCCo",
        "....oHDo..otano.",
        ".....ob...otano.",
        ".....ob....oao..",
        "......o.....o...",
    ]),
    "caplings": ({"o": (40, 16, 14), "D": (128, 28, 24), "R": (190, 44, 36), "r": (226, 82, 60), "w": (246, 238, 220),
                  "u": (196, 180, 156), "S": (234, 222, 196), "s": (196, 180, 150), "e": (34, 24, 20), "p": (240, 150, 140),
                  "g": (88, 140, 52)}, [
        "................",
        ".....oooooo.....",
        "...oorrwwRRoo...",
        "..orrrwwRRRRRo..",
        ".orrRRRRRRwwRDo.",
        ".orwwRRRRRwwRDo.",
        "oRwwRRRwRRRRRDDo",
        "oRRRRRRRRRRwwDDo",
        "oDDRRDDDDRRDDDDo",
        ".ooouuuuuuuuooo.",
        "....oSSSSSso....",
        "....oSeSSeso....",
        "....oSpSSpso....",
        "...oSSSSSSsso...",
        "..ogoSSSSSsogo..",
        "...oooooooooo...",
    ]),
}


def render(name):
    palette, rows = ICONS[name]
    assert len(rows) == 16, name
    img = Image.new("RGBA", (16, 16))
    for y, row in enumerate(rows):
        assert len(row) == 16, (name, y, len(row))
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), palette[ch] + (255,))
    return img


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    imgs = {n: render(n) for n in ICONS}
    for n, img in imgs.items():
        img.save(OUT / f"{n}.png")
    print(f"wrote {len(imgs)} faction emblems to {OUT}")
    if len(sys.argv) > 1:  # a big preview on the panel's brown
        sheet = Image.new("RGBA", (len(imgs) * 18 * 12, 18 * 12), (58, 44, 30, 255))
        for i, img in enumerate(imgs.values()):
            sheet.alpha_composite(img.resize((192, 192), Image.NEAREST), (i * 216 + 12, 12))
        sheet.save(sys.argv[1])


if __name__ == "__main__":
    main()
