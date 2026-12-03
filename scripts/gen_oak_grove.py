"""The sacred grove (people/OakGrove.java, GroveShape.java; docs/oak-quest-plan.md step 6).

Writes: the Mother's Acorn (texture, model, recipe), the Sacred Grove Sapling block (sprout and sapling cross textures,
blockstate with the young tree's rune foot reusing the Ancient Oak's rune log model, block item model, loot table: the
acorn back) and the lang (acorn, sapling, planting messages, Verdant Staff charges).
Generator order: after gen_ancient_oak.py and gen_oak_folk.py, before gen_block_items.py / gen_unlocks.py / gen_advancements.py.
Run: python scripts/gen_oak_grove.py [contact_sheet.png]
"""
import json
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
R = ROOT / "src/main/resources"
A, D = R / "assets/mechanical", R / "data/mechanical"
TEX = A / "textures"
M = "mechanical:"


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def hexc(s):
    return tuple(int(s[i:i + 2], 16) for i in (0, 2, 4))


def grid(rows, pal):
    """16x16 pixel art from a character grid; '.' is transparent."""
    assert len(rows) == 16 and all(len(r) == 16 for r in rows), [len(r) for r in rows]
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                c = pal[ch]
                img.putpixel((x, y), c if len(c) == 4 else c + (255,))
    return img


# one palette for all three: bark-brown cup, amber-gold nut, the Ancient Oak's greens, its rune glow (green and gold)
PAL = {
    "o": hexc("2b1d10"),  # outline
    "C": hexc("4d3820"), "c": hexc("6e5230"), "k": hexc("957243"),  # the cup's scales, dark to light
    "r": hexc("b8862a"), "g": hexc("e9c95a"), "G": hexc("fff1a0"),  # gold rune band
    "a": hexc("9a5a1e"), "b": hexc("c98329"), "n": hexc("eaa93a"), "h": hexc("ffd774"), "w": hexc("fff6d0"),  # nut
    "s": hexc("5e4428"), "t": hexc("7d5c36"),  # stem
    "L": hexc("5fae3c"), "l": hexc("3d7a2a"), "d": hexc("2a5a1e"), "p": hexc("b8f08a"),  # leaves, pale glowing tip
    "x": hexc("cff6ff"), "y": hexc("f4f7a0"), "v": hexc("9be36a"),  # sparkles, rune green
}


def acorn():
    # upright acorn: scaled cup with a carved gold band, a glowing amber nut, a leaf on the stalk, motes round it
    return grid([
        "................",
        "..y.....s.....x.",
        ".......stLL.....",
        ".......sLLpl....",
        ".....oosoolo....",
        "...ooCkcCkcCoo..",
        "..oCkcCkcCkcCko.",
        "..okCcCkcCkcCco.",
        "..orgGgrgGgrggo.",
        "...owhnnnnnbao..",
        ".x.ohnnnnnnbao..",
        "...ohnnnnnbbao.y",
        "...obnnnnbbaao..",
        "....oabbbbaao...",
        "......oaaao.....",
        "........o.......",
    ], PAL)


def sprout():
    # the planted acorn split open on the ground, its cup fallen in two halves, a green shoot with a rune-gold vein
    return grid([
        "................",
        "................",
        "................",
        "................",
        ".........pL.....",
        "....pl..LLLl....",
        "...lLLl.lLd.....",
        "....dLLvl.......",
        "......dv........",
        ".......t........",
        ".......sg.......",
        "......osso......",
        ".....ohnnbo.....",
        "..oo.obnnbo.oo..",
        ".oCkooabbaookCo.",
        ".okcCooaaooCcko.",
    ], PAL)


def sapling():
    # a young oak sapling, lobed leaves with pale glowing tips, gold rune specks on a slim stem, the old cup at its foot
    return grid([
        "......lLp.......",
        "....lLLLLl.pL...",
        "...pLLdLLlLLLl..",
        "..lLLLLdLLLdLLl.",
        "...lLdLLsLLLLp..",
        "....dlLLsLdLl...",
        "..pLl..dsLl.....",
        ".lLLLl..t.......",
        "..ldLl.gt...lp..",
        "....l..vt..lLLl.",
        ".......ts.LLdl..",
        ".......tsl.l....",
        ".......gs.......",
        "......sts.......",
        ".....ocsso......",
        "....oCkcCko.....",
    ], PAL)


def textures():
    acorn().save(TEX / "item/mothers_acorn.png")
    sprout().save(TEX / "block/sacred_grove_sapling_sprout.png")
    sapling().save(TEX / "block/sacred_grove_sapling.png")


def data():
    write(A / "models/item/mothers_acorn.json", {"parent": "minecraft:item/generated", "textures": {"layer0": M + "item/mothers_acorn"}})
    write(A / "items/mothers_acorn.json", {"model": {"type": "minecraft:model", "model": M + "item/mothers_acorn"}})
    for name in ("sacred_grove_sapling", "sacred_grove_sapling_sprout"):
        write(A / f"models/block/{name}.json", {"parent": "minecraft:block/cross", "textures": {"cross": M + "block/" + name}})
    write(A / "blockstates/sacred_grove_sapling.json", {"variants": {
        "stage=0": {"model": M + "block/sacred_grove_sapling_sprout"},
        "stage=1": {"model": M + "block/sacred_grove_sapling"},
        "stage=2": {"model": M + "block/ancient_oak_rune_log"}}})
    write(A / "models/item/sacred_grove_sapling.json", {"parent": "minecraft:item/generated", "textures": {"layer0": M + "block/sacred_grove_sapling"}})
    write(A / "items/sacred_grove_sapling.json", {"model": {"type": "minecraft:model", "model": M + "item/sacred_grove_sapling"}})
    write(D / "loot_table/blocks/sacred_grove_sapling.json", {"type": "minecraft:block", "pools": [{
        "rolls": 1, "entries": [{"type": "minecraft:item", "name": M + "mothers_acorn"}],
        "condition": {"type": "minecraft:survives_explosion"}}], "random_sequence": M + "blocks/sacred_grove_sapling"})
    write(D / "recipe/mothers_acorn.json", {"type": "minecraft:crafting_shapeless", "category": "misc",
        "ingredients": [M + "ancient_amber", M + "animal_heart", M + "elkwight_bone", M + "spirit_bloom"],
        "result": {"id": M + "mothers_acorn", "count": 1}})


LANG = {
    "item.mechanical.mothers_acorn": "Mother's Acorn",
    "item.mechanical.mothers_acorn.lore": "Plant it at least %s blocks from every Ancient Oak",
    "block.mechanical.sacred_grove_sapling": "Sacred Grove Sapling",
    "message.mechanical.mothers_acorn.world": "The acorn will only take root in the Overworld.",
    "message.mechanical.mothers_acorn.protected": "You may not plant the acorn here: this ground is protected.",
    "message.mechanical.mothers_acorn.soil": "The acorn needs grass, dirt or moss to take root.",
    "message.mechanical.mothers_acorn.room": "The acorn needs open sky above it to grow into a grove.",
    "message.mechanical.mothers_acorn.too_close": "An Ancient Oak stands only about %s blocks away. The Mother's Acorn must grow at least %s blocks from every Ancient Oak.",
    "message.mechanical.mothers_acorn.planted": "The acorn takes root. In about %s days it will grow into a sacred grove.",
    "message.mechanical.sacred_grove.grown": "Your sacred grove at %s, %s has fully grown.",
    "message.mechanical.sacred_grove.grown_quest": "Your sacred grove at %s, %s has fully grown. Return to the Keeper of the Oak.",
    "message.mechanical.verdant_staff.empty": "The staff's green is spent. Let it rest a night on an Offering Altar.",
    "tooltip.mechanical.verdant_staff.charges": "Charges: %s / %s",
    "tooltip.mechanical.verdant_staff.rest": "Rests to full overnight on an Offering Altar",
}


def lang():
    path = A / "lang/en_us.json"
    text = path.read_text(encoding="utf-8")
    data = json.loads(text)
    new = {k: v for k, v in LANG.items() if data.get(k) != v}
    if not new:
        return
    body = text.rstrip().rstrip("}").rstrip()
    for k, v in new.items():
        if k in data:
            raise SystemExit(f"{k} already set to something else; edit it by hand")
        body += ",\n  " + json.dumps(k) + ": " + json.dumps(v, ensure_ascii=False)
    path.write_text(body + "\n}\n", encoding="utf-8")


def sheet(out):
    imgs = [acorn(), sprout(), sapling(), Image.open(TEX / "block/ancient_oak_rune_log.png").convert("RGBA").crop((0, 0, 16, 16))]
    s = Image.new("RGBA", (len(imgs) * 136, 136), (70, 74, 84, 255))
    for i, im in enumerate(imgs):
        s.alpha_composite(im.resize((128, 128), Image.NEAREST), (i * 136 + 4, 4))
    s.save(out)


if __name__ == "__main__":
    textures()
    data()
    lang()
    if len(sys.argv) > 1:
        sheet(sys.argv[1])
    print("oak grove: textures, models, recipe, loot, lang written")
