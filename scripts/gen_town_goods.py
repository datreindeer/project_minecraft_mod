"""The towns' special goods (docs/town-life-plan.md phase 1; village/TownGoods.java, WovenRugBlock.java): the trade sets
data/mechanical/trade_set/town_goods/<set>.json with their trades (villager_trade/town_goods/<set>/<n>.json, tag
#mechanical:town_goods/<set>), the six new items' sprites, models and definitions, the Fine Wool Cloak's worn layer and cape,
the Woven Rug's blockstates, models, textures and loot table, the Warmed and Cooled effect icons, tags and lang.
Prices in copper as gen_town_trades.py: 10 copper or more is paid in Silver (rounded), (G, n) in Gold.
The Cloak and Neck slot tags list the cloak and the necklace in scripts/gen_equipment.py.
Generator order: after gen_town_trades.py and gen_equipment.py. Run: python scripts/gen_town_goods.py"""
import json
import random
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
A, D = ROOT / "assets/mechanical", ROOT / "data"
M, V = "mechanical:", "minecraft:"
C, SILVER, GOLD = M + "copper_coin", M + "silver_coin", M + "gold_coin"
G = "gold"
FORGED = {"mechanical:town_forged": {}}


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def tag_add(path, *values):
    tag = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"values": []}
    tag["values"] += [v for v in values if v not in tag["values"]]
    w(path, tag)


def item(i, components=None):
    return {"id": i, "components": components} if components else i


def rug(p):
    return item(M + "woven_rug", {"minecraft:block_state": {"pattern": str(p)}})


# set: [(wants, n, gives, n, max_uses)] -- every trade of a set is shown (TownGoods: amount = all)
SETS = {
    "smith": [(C, 30, item(M + "bronze_pickaxe_head", FORGED), 1, 2), (C, 30, item(M + "bronze_axe_head", FORGED), 1, 2),
              (C, 40, item(M + "bronze_sword_blade", FORGED), 1, 2), (C, 60, item(M + "iron_pickaxe_head", FORGED), 1, 2),
              (C, 60, item(M + "iron_axe_head", FORGED), 1, 2), (C, 80, item(M + "iron_sword_blade", FORGED), 1, 2),
              (C, 30, item(M + "iron_tool_rod", FORGED), 1, 3), (G, 2, item(M + "steel_pickaxe_head", FORGED), 1, 1),
              (G, 2, item(M + "steel_sword_blade", FORGED), 1, 1)],
    "baker": [(C, 6, M + "journey_bread", 4, 12)],
    "weaver": [(C, 40, M + "fine_wool_cloak", 1, 2)],
    "herbalist": [(C, 12, M + "warming_draught", 1, 6)],
    "desert": [(C, 30, rug(0), 1, 2), (C, 30, rug(1), 1, 2), (C, 30, rug(2), 1, 2)],
    "desert_market": [(C, 4, M + "dried_dates", 6, 12), (C, 6, M + "sweet_spice", 2, 8), (C, 12, M + "golden_spice", 1, 6),
                      (C, 5, M + "pickling_spice", 2, 8)],
    "savanna": [(C, 50, M + "beaded_necklace", 1, 2), (C, 5, M + "jerky", 4, 12)],
    "hot_herbalist": [(C, 12, M + "cooling_draught", 1, 6)],
}


# phase 2: the saddler in the stable (trade_set/saddler/level_1, all shown)
SADDLER = [(C, 30, V + "saddle", 1, 3), (C, 40, M + "saddlebags", 1, 2), (C, 50, V + "leather_horse_armor", 1, 2), (C, 4, V + "lead", 2, 8)]


def coin(i, n):
    if i == G:
        return GOLD, n
    if i == C and n >= 10:
        return SILVER, max(1, round(n / 10))
    return i, n


def stack(i, n):
    out = dict(i) if isinstance(i, dict) else {"id": i}
    if n > 1:
        out["count"] = n
    return out


def trades():
    base = D / "mechanical/villager_trade/town_goods"
    for old in base.glob("*/*.json"):
        old.unlink()
    for name, rows in SETS.items():
        ids = []
        for n, (wi, wn, gi, gn, uses) in enumerate(rows):
            wi, wn = coin(wi, wn)
            path = f"town_goods/{name}/{n}"
            w(D / f"mechanical/villager_trade/{path}.json", {"wants": stack(wi, wn), "gives": stack(gi, gn), "max_uses": uses, "xp": 5,
                                                              "reputation_discount": 0.05})
            ids.append(M + path)
        w(D / f"mechanical/tags/villager_trade/town_goods/{name}.json", {"values": ids})
        w(D / f"mechanical/trade_set/town_goods/{name}.json", {"amount": len(ids), "random_sequence": f"mechanical:trade_set/town_goods/{name}",
                                                                "trades": f"#mechanical:town_goods/{name}"})
    ids = []
    for n, (wi, wn, gi, gn, uses) in enumerate(SADDLER):
        wi, wn = coin(wi, wn)
        w(D / f"mechanical/villager_trade/saddler/1/town_{n}.json", {"wants": stack(wi, wn), "gives": stack(gi, gn), "max_uses": uses, "xp": 5,
                                                                     "reputation_discount": 0.05})
        ids.append(M + f"saddler/1/town_{n}")
    w(D / "mechanical/tags/villager_trade/saddler/level_1.json", {"values": ids})
    w(D / "mechanical/trade_set/saddler/level_1.json", {"amount": len(ids), "random_sequence": "mechanical:trade_set/saddler/level_1",
                                                         "trades": "#mechanical:saddler/level_1"})


# ---------------------------------------------------------------- sprites

def sprite(rows, pal, size=16):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), pal[ch])
    return img


def save(img, rel):
    p = A / "textures" / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    img.save(p)


def flat_item(name, layers=1, tint=None):
    tex = {"layer0": f"mechanical:item/{name}"}
    if layers > 1:
        tex["layer1"] = f"mechanical:item/{name}_overlay"
    w(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": tex})
    model = {"type": "minecraft:model", "model": f"mechanical:item/{name}"}
    if tint is not None:
        model["tints"] = [{"type": "minecraft:dye", "default": tint}]
    w(A / f"items/{name}.json", {"model": model})


OUT = (58, 34, 20, 255)
# Journey Bread: a long dense loaf, scored, its middle wrapped in a linen band tied with twine
bread = sprite([
    "................",
    "................",
    "........oooo....",
    "......ooHHHCoo..",
    ".....oHHcHHCCCo.",
    "....oHHHHcCCCdo.",
    "...oLLLLHHHcCdo.",
    "..oLlLLLLCCCdo..",
    "..otLLLLlLLdo...",
    ".oCCtLLLLLlLo...",
    ".oHcCCtLLLLlo...",
    ".oHHcCCdtLlo....",
    "..oHCCCddoo.....",
    "..oCCCddo.......",
    "...oooo.........",
    "................"], {"o": OUT, "H": (214, 150, 76, 255), "C": (178, 108, 46, 255), "c": (236, 192, 120, 255), "d": (122, 68, 28, 255),
                         "L": (228, 216, 186, 255), "l": (194, 178, 146, 255), "t": (132, 96, 54, 255)})

GLASS = (70, 82, 92, 255)
# Saddlebags: two stitched leather bags hung either side of a strap, brass buckles on their flaps
bags = sprite([
    "................",
    "................",
    "..ossssssssssso.",
    "..oSSSSSSSSSSSo.",
    ".oLLo......oLLo.",
    "oLLLLo....oLLLLo",
    "oFFFFo....oFFFFo",
    "oFbFFo....oFFbFo",
    "oFBFFo....oFFBFo",
    "oLLLLo....oLLLLo",
    "oLlLLo....oLLlLo",
    "oLLLdo....odLLLo",
    "oLlLdo....odLlLo",
    "oddddo....oddddo",
    ".oooo......oooo.",
    "................"], {"o": OUT, "s": (120, 76, 40, 255), "S": (96, 58, 30, 255), "L": (150, 92, 48, 255), "l": (176, 116, 64, 255),
                         "d": (110, 66, 32, 255), "F": (128, 78, 40, 255), "b": (236, 196, 92, 255), "B": (168, 126, 44, 255)})


def flask(liquid, light, dark, ribbon):
    return sprite([
        "................",
        ".......kk.......",
        "......kKKk......",
        "......oggo......",
        ".......gR.......",
        "......orRo......",
        "....ooLLLLoo....",
        "...oLlwLLLLLo...",
        "..oLlwlLLLLLLo..",
        "..oLwlLLLLLLdo..",
        "..oLlLLLLLLLdo..",
        "..oLLLLLLLLddo..",
        "...oLLLLLLddo...",
        "....oodddddo....",
        "......oooo......",
        "................"], {"o": GLASS, "k": (120, 84, 50, 255), "K": (164, 120, 74, 255), "g": (196, 214, 220, 255), "R": ribbon,
                             "r": (ribbon[0] * 2 // 3, ribbon[1] * 2 // 3, ribbon[2] * 2 // 3, 255), "L": liquid, "l": light, "w": (250, 250, 240, 255),
                             "d": dark})


warming = flask((222, 112, 36, 255), (255, 186, 84, 255), (150, 54, 20, 255), (176, 34, 30, 255))
cooling = flask((104, 194, 206, 255), (196, 244, 244, 255), (44, 114, 146, 255), (236, 236, 228, 255))

# Beaded Necklace: a V of glass and clay beads on a sinew cord, a carved bone pendant at its point
neck = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
CORD = (92, 62, 40, 255)
BEADS = [(186, 46, 38), (222, 168, 60), (58, 160, 168), (238, 232, 214)]
for side, (x0, x1) in enumerate(((2, 7), (13, 8))):
    for k in range(10):
        x, y = x0 + (x1 - x0) * k // 9, 1 + k
        r, g, b = BEADS[(k + side * 2) % 4] if k % 3 != 2 else (92, 62, 40)  # beads, a knot of the cord between every two
        neck.putpixel((x, y), (r, g, b, 255))
        sx = x + (1 if side == 0 else -1)  # each bead rounded off by its shadow side
        if k % 3 != 2 and 0 <= sx < 16 and neck.getpixel((sx, y))[3] == 0:
            neck.putpixel((sx, y), (r * 3 // 5, g * 3 // 5, b * 3 // 5, 255))
BONE, BONE_D, BONE_L = (226, 214, 182, 255), (168, 150, 116, 255), (248, 242, 222, 255)
for x, y, c in [(7, 11, BONE_L), (8, 11, BONE), (6, 12, BONE_L), (7, 12, BONE), (8, 12, BONE), (9, 12, BONE_D), (6, 13, BONE), (7, 13, (150, 52, 40, 255)),
                (8, 13, BONE), (9, 13, BONE_D), (7, 14, BONE_D), (8, 14, BONE_D)]:
    neck.putpixel((x, y), c)

# Fine Wool Cloak: grey wool on layer0 (dyed the colour of the town that sold it), the clasp and the shadows' outline on layer1
cloak_rows = [
    "................",
    "......oooo......",
    ".....oWWWWo.....",
    "....oWwGGwWo....",
    "...oWWWggWWWo...",
    "...oWWBWWBWWo...",
    "..oWWWBWWBWWWo..",
    "..oWWwBWWBwWWo..",
    "..oWWWBWWBWWWo..",
    ".oWWwWBWWBWwWWo.",
    ".oWWWWBWWBWWWWo.",
    ".oWwWWBWWBWWwWo.",
    ".oWWWWBWWBWWWWo.",
    ".obbbbbbbbbbbbo.",
    "..oooooooooooo..",
    "................"]
GREY = {"W": (214, 214, 214, 255), "w": (170, 170, 170, 255), "B": (186, 186, 186, 255), "b": (240, 240, 240, 255)}
cloak_cloth = sprite([r.replace("o", ".").replace("G", ".").replace("g", ".") for r in cloak_rows], GREY)
cloak_rest = sprite([''.join(c if c in "oGg" else "." for c in r) for r in cloak_rows],
                    {"o": (44, 36, 32, 255), "G": (232, 190, 70, 255), "g": (160, 118, 36, 255)})

# Woven Rug: three flat-woven patterns, a fringe at each end (block: 16x32 in two halves; item: a small rug)
MADDER, INDIGO, OCHRE, CREAM, DARK = (160, 44, 36), (46, 58, 112), (206, 150, 56), (232, 222, 196), (70, 30, 26)


def weave(p, x, y, wdt, hgt):
    """The colour of a rug of pattern p at x, y (0..wdt-1, 0..hgt-1), without its fringe."""
    edge = min(x, y, wdt - 1 - x, hgt - 1 - y)
    if p == 0:  # madder field, indigo border, ochre diamonds down the middle
        if edge == 0:
            return INDIGO
        if edge == 1:
            return OCHRE if (x + y) % 2 else INDIGO
        cy = (y - 2) % 9 - 4
        d = abs(x - (wdt - 1) / 2) + abs(cy)
        return OCHRE if 2.5 <= d <= 3.6 else CREAM if d < 1.2 else MADDER
    if p == 1:  # bands across, a thin cream stitch between
        if edge == 0:
            return DARK
        band = [MADDER, MADDER, CREAM, INDIGO, INDIGO, OCHRE, CREAM, MADDER][y % 8]
        return CREAM if band == CREAM and x % 2 else band
    # indigo field, madder border, cream crosses
    if edge == 0:
        return MADDER
    if edge == 1:
        return CREAM if y % 3 == 0 else MADDER
    cy, cx = (y - 2) % 7 - 3, x - (wdt - 1) / 2
    star = (abs(cx) < 0.6 and abs(cy) <= 2) or (abs(cy) < 0.6 and abs(cx) <= 2.5) or (abs(abs(cx) - 1.5) < 0.6 and abs(cy) == 1)
    return CREAM if star else INDIGO


def shade(c, rng):
    k = rng.choice([1.0, 1.0, 0.92, 1.06])
    return tuple(max(0, min(255, int(v * k))) for v in c) + (255,)


def rug_block(p):
    rng = random.Random(40 + p)
    img = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    for y in range(32):
        for x in range(16):
            if y < 2 or y > 29:  # the fringe: warp threads knotted off
                if x % 2 == 1 and 1 <= x <= 14:
                    img.putpixel((x, y), shade(CREAM, rng) if (y in (1, 30)) else shade((200, 188, 160), rng))
                continue
            if x == 0 or x == 15:
                continue
            img.putpixel((x, y), shade(weave(p, x - 1, y - 2, 14, 28), rng))
    return img


def rug_icon(p):
    rng = random.Random(70 + p)
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(3, 13):
        for x in range(1, 15):
            if x in (1, 14):
                if y % 2:
                    img.putpixel((x, y), shade(CREAM, rng))
                continue
            img.putpixel((x, y), shade(weave(p, y - 3, x - 2, 10, 12), rng))
    for x in range(2, 14):  # a shadow under its near edge
        img.putpixel((x, 13), (60, 40, 30, 160))
    return img


def effect_icon(core, light, dark, shape):
    img = Image.new("RGBA", (18, 18), (0, 0, 0, 0))
    for y in range(18):
        for x in range(18):
            dx, dy = x - 8.5, y - 8.5
            if shape == "flame":
                inside = dx * dx / 16 + (dy - 1) ** 2 / 30 <= 1 and not (dy < -2 and abs(dx) > (dy + 7) * 0.7)
            else:  # a snowflake: six arms
                inside = (abs(dx) < 1 and abs(dy) < 7) or (abs(dy - dx * 0.58) < 1 and abs(dx) < 6) or (abs(dy + dx * 0.58) < 1 and abs(dx) < 6)
            if inside:
                img.putpixel((x, y), light if dx + dy < -3 else dark if dx + dy > 4 else core)
    if shape == "flame":  # the hot heart
        for x, y in [(8, 10), (9, 10), (8, 11), (9, 11), (8, 9), (9, 12)]:
            img.putpixel((x, y), (255, 236, 150, 255))
    return img


# ---------------------------------------------------------------- the cloak as worn (64x32 humanoid layer, the cape)
def worn():
    rng = random.Random(9)
    cloth, rest = Image.new("RGBA", (64, 32), (0, 0, 0, 0)), Image.new("RGBA", (64, 32), (0, 0, 0, 0))

    def wool(x, y, border=False):
        v = rng.choice([206, 214, 214, 198, 222])
        if border:
            v = 238 if (x + y) % 2 else 226
        cloth.putpixel((x, y), (v, v, v, 255))

    for x in range(20, 28):  # body top (shoulders)
        for y in range(16, 20):
            wool(x, y)
    for y in range(20, 32):  # body front: the two fronts of the cloak, open in the middle; the back all wool
        for x in range(8):
            if x in (0, 1, 6, 7) or y < 22:
                wool(20 + x, y, border=x in (1, 6) and y >= 22 or y == 31)
            wool(32 + x, y, border=y == 31)
        for x in range(4):
            wool(16 + x, y)
            wool(28 + x, y)
    for x, y in [(23, 21), (24, 21), (23, 20), (24, 20)]:  # the clasp at the throat
        rest.putpixel((x, y), (232, 190, 70, 255) if y == 20 else (160, 118, 36, 255))
    for x in range(40, 56):  # the arms: a mantle over the shoulders, five rows down
        for y in range(16, 25):
            if y < 20 and not (44 <= x < 52):
                continue
            wool(x, y, border=y == 24)
    return cloth, rest


CAPE = {"top": (1, 0, 10, 1), "bottom": (11, 0, 10, 1), "right": (0, 1, 1, 16), "front": (1, 1, 10, 16), "left": (11, 1, 1, 16), "back": (12, 1, 10, 16)}


def cape():
    rng = random.Random(12)
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    for face, (x0, y0, wd, ht) in CAPE.items():
        for y in range(y0, y0 + ht):
            for x in range(x0, x0 + wd):
                v = rng.choice([204, 212, 212, 196, 220])
                if face in ("front", "back") and (x - x0) % 3 == 1 and rng.random() < 0.5:
                    v -= 14  # the fall of the cloth: faint vertical folds
                if face in ("right", "front", "left") and y >= y0 + ht - 2:
                    v = 238 if (x + y) % 2 else 226  # the woven border along the hem
                img.putpixel((x, y), (v, v, v, 255))
    return img


LANG = {
    "item.mechanical.fine_wool_cloak": "Fine Wool Cloak",
    "block.mechanical.woven_rug": "Woven Rug",
    "item.mechanical.beaded_necklace": "Beaded Necklace",
    "item.mechanical.journey_bread": "Journey Bread",
    "item.mechanical.warming_draught": "Warming Draught",
    "item.mechanical.cooling_draught": "Cooling Draught",
    "item.mechanical.saddlebags": "Saddlebags",
    "container.mechanical.saddlebags": "Saddlebags: %s",
    "entity.mechanical.hired_horse": "Hired Horse of %s",
    "tooltip.mechanical.reinforced": "Reinforced: +25% durability",
    "gui.mechanical.tribe_dialog.mend": "Mend this",
    "gui.mechanical.tribe_dialog.reinforce": "Reinforce this",
    "gui.mechanical.tribe_dialog.hire_horse": "Hire a horse",
    "talk.mechanical.town.coins": "%s Gold %s Silver %s Copper",
    "talk.mechanical.town.short": "\"That will be %s, and you have not got it.\"",
    "talk.mechanical.town.smith.nothing": "\"There is nothing on that for me to mend.\"",
    "talk.mechanical.town.smith.already": "\"I have strapped and tempered that one already. It will take no more.\"",
    "talk.mechanical.town.smith.mended": "\"There. Your %s is as good as new.\" (%s)",
    "talk.mechanical.town.smith.reinforced": "\"Your %s is reinforced. It will outlast you.\" (%s)",
    "talk.mechanical.town.stable.one": "\"You have one of my horses already. Bring her back first.\"",
    "talk.mechanical.town.stable.hired": "\"She is yours for %3$s days: %1$s for the hire, %2$s left with me. Leave her with any stablemaster and the silver is yours again.\"",
    "message.mechanical.town.horse_returned": "The stablemaster takes your hired horse and gives back your deposit: %s",
    "message.mechanical.town.horse_home": "Your hired horse has gone home to its stable. The deposit is kept",
    "entity.mechanical.town_resident.saddler.line.a": "A good saddle outlasts three horses. A bad one, not even the first.",
    "entity.mechanical.town_resident.saddler.line.b": "Saddlebags? Nine pockets of good leather, and they ride where your horse rides.",
    "entity.mechanical.town_resident.stablemaster.line.a": "Need to be somewhere quick? I have a horse for hire, for a deposit.",
    "entity.mechanical.town_resident.stablemaster.line.b": "Leave a hired horse in any town's stable and you get your money back. She knows her way home.",
    # phase 3: the inn and the steward
    "gui.mechanical.tribe_dialog.rent_bed": "Rent a bed (1 Silver)",
    "gui.mechanical.tribe_dialog.vault": "My vault",
    "gui.mechanical.tribe_dialog.exchange": "Change coins",
    "gui.mechanical.tribe_dialog.rumour": "Any news?",
    "container.mechanical.town_vault": "Your Vault (1 Copper for each thing put in)",
    "talk.mechanical.town.inn.full": "\"Every bed is taken, I am sorry. Try again tomorrow.\"",
    "talk.mechanical.town.inn.rented": "\"The bed upstairs is yours for %s days. Sleep sound: if the worst befalls you out there, you will wake up here.\"",
    # the fair (village/TownFair, phase 4): what the innkeeper, the tapsters and the stallkeepers say of it; %s is the caravan's kind
    "talk.mechanical.town.fair.today": "\"It is fair day! A caravan has set up on the square: %s. Go and see before they pack up at six.\"",
    "talk.mechanical.town.fair.this_morning": "\"The fair is today, from eight. They say it will be %s.\"",
    "talk.mechanical.town.fair.over": "\"You missed the fair, I am afraid: %s, and gone again at six.\"",
    "talk.mechanical.town.fair.tomorrow": "\"The fair is tomorrow, from eight till six. They say it will be %s.\"",
    "talk.mechanical.town.fair.days": "\"The next fair is in %s days. They say it will be %s.\"",
    "message.mechanical.town.inn.out": "Your room at the inn has run out: you no longer wake there",
    "talk.mechanical.town.rumour.none": "\"Nothing new, I am afraid. Ask me another day.\"",
    "talk.mechanical.town.rumour.town": "\"They say there is a walled town called %s, %3$s %2$s of here. Fine markets, they say.\"",
    "talk.mechanical.town.rumour.tribe_village": "\"There is a poor village, %s, %3$s %2$s. Hard folk, but honest.\"",
    "talk.mechanical.town.rumour.ruin": "\"A carter swore he saw an old ruin %3$s %2$s, with something walking in it. I would not go.\"",
    "talk.mechanical.town.dir.north": "north", "talk.mechanical.town.dir.northeast": "northeast", "talk.mechanical.town.dir.east": "east",
    "talk.mechanical.town.dir.southeast": "southeast", "talk.mechanical.town.dir.south": "south", "talk.mechanical.town.dir.southwest": "southwest",
    "talk.mechanical.town.dir.west": "west", "talk.mechanical.town.dir.northwest": "northwest",
    "talk.mechanical.town.far.near": "a short walk", "talk.mechanical.town.far.day": "half a day's ride", "talk.mechanical.town.far.days": "days away to the",
    "filled_map.mechanical.town.town": "Map to %s",
    "filled_map.mechanical.town.tribe_village": "Map to %s",
    "filled_map.mechanical.town.ruin": "Map to an Old Ruin",
    "gui.mechanical.map.place.ruin": "Ruin",
    "gui.mechanical.map.heard_of": "Heard of in a town, not yet seen",
    "effect.mechanical.warmed": "Warmed",
    "effect.mechanical.cooled": "Cooled",
    "tooltip.mechanical.town_forged.part": "Town-forged: a tool made with it lasts and works a tenth better",
    "tooltip.mechanical.town_forged.tool": "Town-forged: +10% durability and speed",
    "tooltip.mechanical.beaded_necklace": "+1 Trading (Neck slot)",
    "tooltip.mechanical.woven_rug.diamonds": "Diamonds on madder red",
    "tooltip.mechanical.woven_rug.bands": "Bands of red, indigo and ochre",
    "tooltip.mechanical.woven_rug.stars": "Crosses on indigo",
}


def main():
    trades()
    save(bread, "item/journey_bread.png")
    save(bags, "item/saddlebags.png")
    flat_item("saddlebags")
    save(warming, "item/warming_draught.png")
    save(cooling, "item/cooling_draught.png")
    save(neck, "item/beaded_necklace.png")
    save(cloak_cloth, "item/fine_wool_cloak.png")
    save(cloak_rest, "item/fine_wool_cloak_overlay.png")
    for n in ("journey_bread", "warming_draught", "cooling_draught", "beaded_necklace"):
        flat_item(n)
    undyed = (0xFF << 24 | 0x8E3B34) - (1 << 32)  # undyed: a madder red, as a signed ARGB int
    flat_item("fine_wool_cloak", 2, undyed)
    c, r = worn()
    save(c, "entity/equipment/humanoid/fine_wool_cloak.png")
    save(r, "entity/equipment/humanoid/fine_wool_cloak_overlay.png")
    save(cape(), "entity/cloak/fine_wool_cloak.png")
    w(A / "equipment/fine_wool_cloak.json", {"layers": {"humanoid": [{"texture": "mechanical:fine_wool_cloak", "dyeable": {"color_when_undyed": undyed}},
                                                                     {"texture": "mechanical:fine_wool_cloak_overlay"}]}})
    tag_add(D / "mechanical/tags/item/fur_insulation.json", M + "fine_wool_cloak")  # warm as fur
    # the rug
    variants, cases = {}, []
    turns = {"north": 0, "east": 90, "south": 180, "west": 270}
    for p in range(3):
        img = rug_block(p)
        for half, box in (("foot", (0, 0, 16, 16)), ("head", (0, 16, 16, 32))):
            save(img.crop(box), f"block/woven_rug_{p}_{half}.png")
            tex = f"mechanical:block/woven_rug_{p}_{half}"
            face = {"texture": "#top", "uv": [0, 0, 16, 16]}
            side = {"texture": "#top", "uv": [0, 0, 16, 1]}
            w(A / f"models/block/woven_rug_{p}_{half}.json", {"textures": {"particle": tex, "top": tex}, "elements": [{
                "from": [0, 0, 0], "to": [16, 1, 16], "faces": {"up": face, "down": {**face, "cullface": "down"}, "north": side, "south": side,
                                                                 "east": side, "west": side}}]})
            for f, y in turns.items():
                v = {"model": f"mechanical:block/woven_rug_{p}_{half}"}
                if y:
                    v["y"] = y
                variants[f"facing={f},foot={str(half == 'foot').lower()},pattern={p}"] = v
        save(rug_icon(p), f"item/woven_rug_{p}.png")
        w(A / f"models/item/woven_rug_{p}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/woven_rug_{p}"}})
        if p:
            cases.append({"when": str(p), "model": {"type": "minecraft:model", "model": f"mechanical:item/woven_rug_{p}"}})
    w(A / "blockstates/woven_rug.json", {"variants": variants})
    w(A / "items/woven_rug.json", {"model": {"type": "minecraft:select", "property": "minecraft:block_state", "block_state_property": "pattern",
                                             "cases": cases, "fallback": {"type": "minecraft:model", "model": "mechanical:item/woven_rug_0"}}})
    w(D / "mechanical/loot_table/blocks/woven_rug.json", {"type": "minecraft:block", "pools": [{
        "rolls": 1, "condition": {"type": "minecraft:survives_explosion"},
        "entries": [{"type": "minecraft:item", "name": M + "woven_rug",  # only the head drops it (as a bed's)
                     "condition": {"type": "minecraft:match_block", "blocks": M + "woven_rug", "state": {"foot": "false"}},
                     "modifier": [{"type": "minecraft:copy_state", "block": M + "woven_rug", "properties": ["pattern"]}]}]}],
        "random_sequence": "mechanical:blocks/woven_rug"})
    save(effect_icon((236, 120, 40, 255), (255, 196, 96, 255), (168, 58, 24, 255), "flame"), "mob_effect/warmed.png")
    save(effect_icon((120, 206, 216, 255), (220, 250, 252, 255), (58, 124, 160, 255), "flake"), "mob_effect/cooled.png")
    lp = A / "lang/en_us.json"
    data = json.loads(lp.read_text(encoding="utf-8"))
    data.update(LANG)
    lp.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print("town goods:", len(SETS), "trade sets,", sum(len(r) for r in SETS.values()), "trades, 6 items,", len(LANG), "lang keys")


if __name__ == "__main__":
    main()
