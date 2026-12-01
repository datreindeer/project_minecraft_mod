"""Deep Rock's own texture (caves phase 5, gen_deep.py): black, very hard rock that reads as neither deepslate nor bedrock.

Broken, faceted plates of near-black stone, like gabbro split by pressure: each facet one flat shade with a cold, faint
violet highlight on its upper-left rim and a darker lower-right rim, thin black seams between the facets, and a few
single-pixel glints (mica). Hand-placed facet seeds (wrapped, so the tile repeats without a seam), whole pixels only.
The rest of the family (Cobbled, Polished, Bricks, Tiles ...) is recoloured from deepslate by gen_stone_families.py with
the same palette.

Standalone, run any time: python scripts/gen_deep_textures.py (writes deep_rock.png, and deep_rock_preview.png at 3x3 x8
in the repo root, not committed)."""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/mechanical/textures/block"

# the family palette (gen_stone_families.py row "deep_rock"), dark -> light, and the seams and glints
SEAM = (6, 5, 8)
PAL = [(13, 12, 17), (20, 19, 26), (29, 28, 37), (39, 37, 49), (51, 48, 64)]
RIM_LIGHT = (56, 53, 70)
GLINT = (112, 106, 138)

# facet seeds: (x, y, shade 0..4), placed by hand so the plates are of mixed size and none lines up with another
SEEDS = [(3, 1, 2), (10, 0, 1), (14, 3, 3), (6, 4, 1), (1, 6, 3), (11, 6, 2), (8, 9, 3), (15, 9, 1), (3, 10, 2),
         (12, 12, 0), (6, 13, 1), (1, 14, 3), (9, 15, 2)]
GLINTS = [(13, 4), (5, 11)]


def nearest(x, y):
    """The two nearest seeds (wrapped distance, squashed vertically a little so plates run sideways)."""
    ds = []
    for i, (sx, sy, _) in enumerate(SEEDS):
        dx = min(abs(x - sx), 16 - abs(x - sx))
        dy = min(abs(y - sy), 16 - abs(y - sy))
        ds.append((dx * dx + 2.4 * dy * dy, i))
    ds.sort()
    return ds[0][1], ds[1][0] - ds[0][0]


def facet_map():
    return [[nearest(x, y) for x in range(16)] for y in range(16)]


def paint():
    fm = facet_map()
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            i, gap = fm[y][x]
            if gap < 1.2:  # on the border between two plates
                img.putpixel((x, y), SEAM + (255,))
                continue
            shade = SEEDS[i][2]
            # rims: is the pixel up-left / down-right of it in another plate?
            up_left = fm[(y - 1) % 16][x][0] != i or fm[y][(x - 1) % 16][0] != i
            down_right = fm[(y + 1) % 16][x][0] != i or fm[y][(x + 1) % 16][0] != i
            if up_left and not down_right:
                c = RIM_LIGHT if shade >= 2 else PAL[min(4, shade + 2)]
            elif down_right and not up_left:
                c = PAL[max(0, shade - 1)]
            else:
                c = PAL[shade]
            img.putpixel((x, y), c + (255,))
    for x, y in GLINTS:
        img.putpixel((x, y), GLINT + (255,))
    return img


if __name__ == "__main__":
    tex = paint()
    tex.save(OUT / "deep_rock.png")
    prev = Image.new("RGBA", (48, 48))
    for i in range(3):
        for j in range(3):
            prev.paste(tex, (16 * i, 16 * j))
    prev.resize((384, 384), Image.NEAREST).save(ROOT / "deep_rock_preview.png")
    print("gen_deep_textures: deep_rock.png")
