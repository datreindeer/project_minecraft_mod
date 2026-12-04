"""The Capital Emblem: a gold crowned tower on a deep blue heater shield edged in gold (the pennant's colours). One source
for every place the Capital shows its sign: the guards' tabards, shields and capes (gen_capital_guard.py), and
textures/misc/capital_emblem.png for whatever wears it later (banners, seals, items). The map's icon is the same
drawing in vector (client/map/MapArt "capital", dashboard/app.js MARKS.capital).
Run: python scripts/capital_emblem.py   (add --preview <png> for an enlarged picture)
"""
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
GOLD = [(110, 74, 20), (150, 104, 28), (196, 146, 44), (232, 190, 74), (250, 224, 128)]
BLUE = [(12, 18, 48), (18, 28, 70), (26, 40, 96), (34, 52, 122), (46, 68, 148), (64, 90, 176)]
INK = (14, 12, 22)

# the full emblem, 16 x 16: o outline, G/g/d gold light/mid/dark, B/b blue light/dark, k the gate, . clear
EMBLEM = [
    "................",
    ".oooooooooooooo.",
    ".oGGGGGGGGGGGGo.",
    ".ogBBBBBBBBBbdo.",
    ".ogBBBBGGBBBbdo.",
    ".ogBBGBGGBGBbdo.",
    ".ogBBGGGGGGBbdo.",
    ".ogBBBBBBBBBbdo.",
    ".ogBBgBggBgBbdo.",
    ".ogBBggggggBbdo.",
    ".oogBBggggBbdoo.",
    "..ogBBggggBbdo..",
    "..oogBgkkgbdoo..",
    "...ooggkkgdoo...",
    ".....oogdoo.....",
    ".......oo.......",
]
COLOURS = {"o": INK, "G": GOLD[4], "g": GOLD[2], "d": GOLD[1], "B": BLUE[4], "b": BLUE[2], "k": INK}


def image():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(EMBLEM):
        for x, c in enumerate(row):
            if c != ".":
                img.putpixel((x, y), (*COLOURS[c], 255))
    return img


def main():
    assert len(EMBLEM) == 16 and all(len(r) == 16 for r in EMBLEM)
    out = ROOT / "src/main/resources/assets/mechanical/textures/misc/capital_emblem.png"
    out.parent.mkdir(parents=True, exist_ok=True)
    img = image()
    img.save(out)
    if "--preview" in sys.argv:
        img.resize((256, 256), Image.NEAREST).save(sys.argv[sys.argv.index("--preview") + 1])


if __name__ == "__main__":
    main()
