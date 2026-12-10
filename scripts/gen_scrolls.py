"""Scrolls of Experience (people/ExperienceScrolls.java, docs/warded-wood-ruins-plan.md §6): three hand-drawn 16x16 sprites, a
sheet of parchment between two rolls, tied with a ribbon down to a wax seal; the tiers differ in seal, ribbon and roll ends
(plain: red wax on a wooden rod, Greater: blue wax on silver, Superior: purple wax and a gold ribbon on gold). Writes the textures,
item models and item definitions, and lang (items, tooltips, the points screen). Any time before gen_registry.
Run: python scripts/gen_scrolls.py
"""
import json
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
A = ROOT / "src/main/resources/assets/mechanical"
M = "mechanical:"

# '.' transparent; o outline, p/q/r parchment light/mid/shadow, i ink, e the rolled end, k/K the rod's nub dark/light, B/b ribbon light/dark,
# d/s/S wax seal edge/body/highlight
ROWS = [
    "................",
    "..oooooooooooo..",
    ".Ke" "pppppppppq" "eK.",
    ".ke" "qqqqqqqqqr" "ek.",
    "..oooooooooooo..",
    "..o" "rrrrrrrBbr" "o..",
    "..o" "piipiipBbq" "o..",
    "..o" "pppppppBbq" "o..",
    "..o" "piiipipBbr" "o..",
    "..o" "pppppppBbq" "o..",
    "..o" "piippppBbq" "o..",
    "..o" "qqqqqqqBbr" "o..",
    "..o" "oooooooddo" "o..",
    ".Ke" "ppppppdSsd" "eK.",
    ".ke" "qqqqqqdssd" "ek.",
    "..o" "oooooooddo" "o..",
]

PARCHMENT = {"o": (74, 50, 28), "p": (240, 226, 186), "q": (218, 196, 148), "r": (184, 156, 106), "i": (132, 102, 66), "e": (166, 134, 90)}
TIERS = {
    "scroll_of_experience": ("Scroll of Experience", 5, {
        "k": (88, 56, 30), "K": (142, 98, 56), "B": (196, 58, 46), "b": (138, 34, 30),
        "d": (104, 22, 20), "s": (178, 40, 34), "S": (236, 112, 92)}),
    "scroll_of_greater_experience": ("Scroll of Greater Experience", 10, {
        "k": (98, 106, 120), "K": (200, 210, 222), "B": (70, 126, 214), "b": (40, 72, 150),
        "d": (24, 40, 104), "s": (52, 92, 190), "S": (140, 190, 250)}),
    "scroll_of_superior_experience": ("Scroll of Superior Experience", 15, {
        "k": (150, 98, 22), "K": (250, 210, 84), "B": (236, 190, 64), "b": (170, 120, 30),
        "d": (60, 20, 84), "s": (122, 50, 168), "S": (206, 140, 246)}),
}

LANG = {
    "tooltip.mechanical.experience_scroll.levels": "%s levels to give among your skills",
    "tooltip.mechanical.experience_scroll.use": "Right-click to read",
    "gui.mechanical.experience_scroll.title": "Scroll of Experience",
    "gui.mechanical.experience_scroll.line": "Old knowledge, written down.",
    "gui.mechanical.experience_scroll.choose": "Choose what the scroll teaches you",
    "gui.mechanical.experience_scroll.left": "%s points left",
    "gui.mechanical.experience_scroll.confirm": "Confirm",
    "gui.mechanical.experience_scroll.reset": "Reset",
    "gui.mechanical.experience_scroll.ready": "All points given",
    "gui.mechanical.experience_scroll.spend": "Give all the points",
}


def draw(palette):
    assert len(ROWS) == 16 and all(len(r) == 16 for r in ROWS), ROWS
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(ROWS):
        for x, ch in enumerate(row):
            if ch != ".":
                im.putpixel((x, y), (*palette[ch], 255))
    return im


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__":
    lang_path = A / "lang/en_us.json"
    lang = json.loads(lang_path.read_text(encoding="utf-8"))
    for name, (title, _, colours) in TIERS.items():
        draw({**PARCHMENT, **colours}).save(A / f"textures/item/{name}.png")
        write(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": M + "item/" + name}})
        write(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": M + "item/" + name}})
        lang[f"item.mechanical.{name}"] = title
    lang.update(LANG)
    lang_path.write_text(json.dumps(lang, indent=2) + "\n", encoding="utf-8", newline="\n")
    print("scrolls ok")
