"""Textures for the cave content (docs/caves-upgrade-plan.md phase 3; data: gen_cave_content.py). Standalone.

- <stone>_speleothem_<dir>_<thickness>: vanilla Pointed Dripstone's shapes recoloured with the stone's own block texture
  (each pixel's brightness rank among the dripstone's colours mapped onto the stone's colours, a little more contrast).
- limestone_fossil / shale_fossil (+ _2): the stone's texture with an ammonite or a fish pressed into it.
- ammonite_fossil (item), the three cave mushrooms (block + item), rope_bridge_rope / rope_bridge_planks and the bridge item.
Hand-drawn pixel grids ('.' = transparent). usage: python scripts/gen_cave_content_textures.py [preview.png]
"""
import io
import math
import sys
import zipfile
from pathlib import Path

from PIL import Image

BASE = Path(__file__).resolve().parent.parent
TEX = BASE / "src/main/resources/assets/mechanical/textures"
JAR = BASE / "build/moddev/artifacts/minecraft-patched-26.3.0.95-merged.jar"

STONE_TEXTURE = {"limestone": "limestone", "rock_salt": "rock_salt", "chalk": "chalk_block", "soapstone": "soapstone", "shale": "shale",
                 "basalt": "coastal_basalt_side"}
DRIP = [f"{d}_{t}" for d in ("down", "up") for t in ("base", "middle", "frustum", "tip", "tip_merge")]


def hexc(s):
    return tuple(int(s[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def lum(c):
    return 0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]


def draw(img, rows, ox, oy, pal):
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                assert ch in pal, f"unknown colour {ch!r}"
                img.putpixel((ox + x, oy + y), hexc(pal[ch]) if isinstance(pal[ch], str) else pal[ch])
    return img


def grid(rows, pal):
    """16 wide, standing on the bottom edge."""
    assert len(rows) <= 16 and all(len(r) == 16 for r in rows), [r for r in rows if len(r) != 16]
    return draw(Image.new("RGBA", (16, 16)), rows, 0, 16 - len(rows), pal)


# ---------------------------------------------------------------- speleothems
def speleothems():
    jar = zipfile.ZipFile(JAR)
    drip = {n: Image.open(io.BytesIO(jar.read(f"assets/minecraft/textures/block/pointed_dripstone_{n}.png"))).convert("RGBA") for n in DRIP}
    dl = sorted({lum(drip[n].getpixel((x, y))) for n in DRIP for x in range(16) for y in range(16) if drip[n].getpixel((x, y))[3] > 0})
    out = {}
    for stone, tex in STONE_TEXTURE.items():
        src = Image.open(TEX / f"block/{tex}.png").convert("RGBA")
        cols = sorted((src.getpixel((x, y)) for x in range(16) for y in range(16)), key=lum)
        for n in DRIP:
            img = Image.new("RGBA", (16, 16))
            for x in range(16):
                for y in range(16):
                    p = drip[n].getpixel((x, y))
                    if p[3] == 0:
                        continue
                    q = dl.index(lum(p)) / max(1, len(dl) - 1)
                    q = min(1.0, max(0.0, 0.5 + (q - 0.5) * 1.1))  # a touch more contrast than the stone has
                    q = 0.1 + 0.9 * q  # but not its blackest specks
                    img.putpixel((x, y), cols[round(q * (len(cols) - 1))][:3] + (255,))
            out[f"block/{stone}_speleothem_{n}"] = img
    return out


# ---------------------------------------------------------------- fossils
def ammonite(R, cx, cy, turns, ribs, start=0.6):
    """A coiled shell, as {(x, y): tone}: 0 the groove between the whorls (one spiral line from the rim in to the middle),
    1 shell, 2 rib shade (short strokes across the whorls), 3 the rim, 4 the centre."""
    out = {}
    for y in range(16):
        for x in range(16):
            r = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
            if r <= R + 0.2:
                out[(x, y)] = 3 if r > R - 0.8 else 1
    groove = set()
    for i in range(601):
        t = i / 600
        th = start + t * turns * 2 * math.pi
        r = (R - 0.6) * (1 - t) + 0.9 * t
        groove.add((math.floor(cx + r * math.cos(th)), math.floor(cy + r * math.sin(th))))
    for k in range(ribs):
        th = start + k * 2 * math.pi / ribs
        for rr in (R - 1.6, R - 2.2):
            p = (math.floor(cx + rr * math.cos(th + 0.12)), math.floor(cy + rr * math.sin(th + 0.12)))
            if out.get(p) == 1:
                out[p] = 2
    for k in range(ribs // 2):
        th = start + k * 4 * math.pi / ribs
        p = (math.floor(cx + R * 0.45 * math.cos(th)), math.floor(cy + R * 0.45 * math.sin(th)))
        if out.get(p) == 1:
            out[p] = 2
    for p in groove:
        if p in out:
            out[p] = 0
    out[(math.floor(cx), math.floor(cy))] = 4
    return out


FISH = [  # 14 x 7: a fish skeleton, head left, ribs either side of the spine, a forked tail
    "...........KK.",
    "..KK.r.r.r.KS.",
    ".KBBKrrrrrrKS.",
    "KBEBSSSSSSSSKS",
    ".KBBKrrrrrrKS.",
    "..KK.r.r.r.KS.",
    "...........KK.",
]


def fossils():
    out = {}
    for stone, ammo, fish in (("limestone", ["6f6853", "efe5c9", "cdbf9a", "857e66", "4f4a3b"],
                               {"K": "6f6853", "B": "e2d7b8", "E": "4a4536", "S": "f2e9cf", "r": "d6caa7"}),
                              ("shale", ["24221f", "b8b0a0", "958e80", "3a3734", "1e1d1b"],
                               {"K": "2a2826", "B": "b4ac9b", "E": "1e1d1b", "S": "cfc7b6", "r": "9e978a"})):
        base = Image.open(TEX / f"block/{stone}.png").convert("RGBA")
        a = base.copy()
        for xy, tone in ammonite(5.6, 8, 8, 1.8, 12).items():
            a.putpixel(xy, hexc(ammo[tone]))
        out[f"block/{stone}_fossil"] = a
        b = base.copy()
        draw(b, FISH, 1, 5, fish)
        out[f"block/{stone}_fossil_2"] = b
    return out


# ---------------------------------------------------------------- cave mushrooms
OYSTER = {"w": "f4f0e4", "c": "e2dccd", "g": "c9c1ae", "s": "a89f8a", "d": "857c68", "t": "d8d0bd", "T": "b0a790"}
OYSTER_ITEM = [
    "................",
    ".....wwwwwwc....",
    "...wwwcccccccg..",
    "..wcccccccccggs.",
    "..wccccccggggss.",
    "..sgsgsgsgsgsgd.",
    "...dsdsdsdsdsd..",
    "wwwwwc....tT....",
    "wccccccg..tT....",
    "cccccgggs.tT.wwc",
    "sgsgsgsgd.tTwccc",
    ".dsdsdsd.tT.sgsg",
    "........tTT..dsd",
    ".......tTT......",
    "................",
    "................",
]
INKCAP = {"w": "fbfaf6", "c": "e9e5dc", "s": "c4bdb0", "S": "a39b8c", "k": "2c2a30", "K": "4a4650", "t": "eeeae2", "T": "cfc9bd"}
INKCAP_BLOCK = [  # a tall shaggy white bell, its rim running to black ink, and a young one beside it
    ".....www........",
    "....wcwsw.......",
    "....wscsw.......",
    "....cwswc.......",
    "....wscsw.......",
    "....cwcwc..ww...",
    "....wsSsc.wcsw..",
    "....SwcSs.wscw..",
    "....kKkKk.cwsc..",
    "....k.tT..SkKS..",
    "......tT...kTk..",
    "......tT....tT..",
    "......tT....tT..",
    ".....tTT...tTT..",
]
INKCAP_ITEM = [
    "......wwww......",
    ".....wcwswc.....",
    ".....wscswc.....",
    ".....cwswcw.....",
    ".....wscwsc.....",
    ".....cwcswc.....",
    ".....wsScsw.....",
    ".....SwcSsc.....",
    ".....wsSwSs.....",
    ".....kKkKkK.....",
    ".....k.tT.k.....",
    ".......tT.......",
    ".......tT.......",
    ".......tT.......",
    "......tTT.......",
    ".....tTT........",
]
GHOST = {"g": "eafff9", "c": "bff0e6", "C": "93dccf", "d": "64b6ab", "D": "3f8a83", "t": "c8ebe4", "T": "8fc9bf"}
GHOST_BLOCK = [  # small translucent caps on long thin stems, a faint glow in their heart
    "..ggc...........",
    ".gcCCd......gc..",
    ".cCdDd.....gCCd.",
    "..DtD......cdDd.",
    "...t........tD..",
    "...t...gc...t...",
    "...tT.gCCd..t...",
    "....t.cdDd..tT..",
    "....t..tD....t..",
    "....tT.t.....t..",
    ".....tTt....tT..",
]
GHOST_ITEM = [
    "................",
    "....ggcc........",
    "...gcCCCd.......",
    "..gcCCdDDd......",
    "..cCddDDDd..gc..",
    "...DDtTDD..gCCd.",
    ".....tT....cdDd.",
    ".....tT.....tD..",
    ".....tT.....t...",
    "......tT...tT...",
    "......tT..tT....",
    ".......tTtT.....",
    "........tT......",
    "........tT......",
    "................",
    "................",
]


def oyster_faces():
    """The Cave Oyster model's faces (gen_cave_content.oyster_model): the cap in strips, oyster grey-brown heart (rows
    0-5), paler middle (6-10), cream lip (11-15), each with faint streaks; the gills, fine cream and fawn lines running
    out from the rock; the side faces, cap edge over gill shade (rows 0-2 heart, 3-4 middle, 5 the cream lip)."""
    pal = {k: hexc(v) for k, v in {**OYSTER, "1": "857d70", "2": "9d9587", "3": "b7b0a2"}.items()}
    rnd = __import__("random").Random(31)
    top, gills, rim = (Image.new("RGBA", (16, 16)) for _ in range(3))
    for y in range(16):
        for x in range(16):
            base, fleck = ("1", "2") if y < 6 else ("3", "t") if y < 11 else ("w", "c")
            top.putpixel((x, y), pal[fleck if (x * 5 + y) % 7 == 0 or rnd.random() < 0.12 else base])
            gills.putpixel((x, y), pal["T" if y >= 14 else "g" if x % 2 else "t"])
            row = ["2", "3", "g", "3", "g", "w"][y] if y < 6 else "s"
            rim.putpixel((x, y), pal["c" if row == "w" and x % 5 == 0 else row])
    return {"block/cave_oyster_top": top, "block/cave_oyster_gills": gills, "block/cave_oyster_rim": rim}


# ---------------------------------------------------------------- rope bridge
def rope():
    """Two-ply twisted cord, tiling along x: strands crossing on the diagonal."""
    pal = [hexc("5c4326"), hexc("7e5f37"), hexc("a07c4b"), hexc("c09a62")]
    img = Image.new("RGBA", (16, 16))
    for x in range(16):
        for y in range(16):
            k = (x + y) % 4
            img.putpixel((x, y), pal[[1, 2, 3, 0][k]])
    return img


def planks():
    """Weathered slats: grey-brown boards with dark seams, knots and worn ends."""
    pal = {"a": "8f7656", "b": "7b6448", "c": "6a553c", "d": "4f3e2b", "e": "a08765", "k": "3f3122"}
    rows = [
        "aaebaaaeaabaaeaa",
        "abaaaebaaaaabaab",
        "aaaabaaaakbaaeaa",
        "eabaaaaaaabaaaba",
        "dddddddddddddddd",
        "bbcbbbcbbbbcbbbb",
        "bcbbebbbcbbbbcbb",
        "bbbbbbkbbbebbbbc",
        "cbbcbbbbbbbbcbbb",
        "dddddddddddddddd",
        "aaebaaaaabaaaeaa",
        "abaaakaaaaaaabaa",
        "aaaabaaaebaaaaab",
        "eaabaaaaaaabaaea",
        "dddddddddddddddd",
        "cbbbbcbbbbbcbbbb",
    ]
    return draw(Image.new("RGBA", (16, 16)), rows, 0, 0, pal)


BRIDGE_ITEM = [
    "................",
    "................",
    "p..............p",
    "pr............rp",
    "pRrr........rrRp",
    "p..Rrr....rrR..p",
    "p..|..Rrrr..|..p",
    "p..|...||...|..p",
    "pAaaAaaAaaAaaAap",
    "pBbbBbbBbbBbbBbp",
    "p..............p",
    "................",
    "................",
    "................",
    "................",
    "................",
]
BRIDGE_PAL = {"p": "5a4630", "r": "a07c4b", "R": "7e5f37", "|": "8f6c40", "A": "a08765", "a": "8f7656", "B": "6a553c", "b": "4f3e2b"}


def main():
    out = {}
    out.update(speleothems())
    out.update(fossils())
    item = Image.new("RGBA", (16, 16))
    for xy, tone in ammonite(7.3, 8, 8, 2.0, 14).items():
        item.putpixel(xy, hexc(["5c4a33", "f2e2b8", "cdb47f", "6d5a3e", "3b2f20"][tone]))
    out["item/ammonite_fossil"] = item
    out.update(oyster_faces())
    out["item/cave_oyster"] = draw(Image.new("RGBA", (16, 16)), OYSTER_ITEM, 0, 0, OYSTER)
    out["block/pale_inkcap"] = grid(INKCAP_BLOCK, INKCAP)
    out["item/pale_inkcap"] = draw(Image.new("RGBA", (16, 16)), INKCAP_ITEM, 0, 0, INKCAP)
    out["block/ghost_cap"] = grid(GHOST_BLOCK, GHOST)
    out["item/ghost_cap"] = draw(Image.new("RGBA", (16, 16)), GHOST_ITEM, 0, 0, GHOST)
    out["block/rope_bridge_rope"] = rope()
    out["block/rope_bridge_planks"] = planks()
    out["item/rope_bridge"] = draw(Image.new("RGBA", (16, 16)), BRIDGE_ITEM, 0, 0, BRIDGE_PAL)
    for name, img in out.items():
        p = TEX / f"{name}.png"
        p.parent.mkdir(parents=True, exist_ok=True)
        img.save(p)
    if len(sys.argv) > 1:  # preview sheet, 8x
        keys = list(out)
        cols = 12
        sheet = Image.new("RGBA", (cols * 20, (len(keys) + cols - 1) // cols * 20), (48, 48, 56, 255))
        for i, k in enumerate(keys):
            sheet.alpha_composite(out[k], (i % cols * 20 + 2, i // cols * 20 + 2))
        sheet.resize((sheet.width * 6, sheet.height * 6), Image.NEAREST).save(sys.argv[1])
    print("cave content textures:", len(out))


if __name__ == "__main__":
    main()
