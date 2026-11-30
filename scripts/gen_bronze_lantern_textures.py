"""Bronze Lantern textures (caves-upgrade plan phase 1, Air.java): vanilla's lantern reworked pixel by pixel into a cast
bronze cage with horn panes. The iron greys become a bronze ramp with a bright rim on the cap, the corner posts darker
patinated bronze, and the glass glow a softer honey light through horn. The unlit version has dull horn panes and a
charred wick instead of the flame. Writes block/bronze_lantern.png (3 animated frames + mcmeta), block/bronze_lantern_unlit.png,
item/bronze_lantern.png and item/bronze_lantern_unlit.png. Standalone: python scripts/gen_bronze_lantern_textures.py"""
import io
import json
import sys
import zipfile
from pathlib import Path

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent))
from gen_crude_ranged_textures import JAR  # noqa: E402

A = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/textures"
jar = zipfile.ZipFile(JAR)


def vanilla(path):
    return Image.open(io.BytesIO(jar.read(f"assets/minecraft/textures/{path}.png"))).convert("RGBA")


# iron cage greys -> cast bronze, dark to light
CAGE = {(37, 44, 61): (66, 40, 18), (62, 68, 83): (112, 70, 32), (66, 74, 94): (124, 80, 36), (73, 80, 101): (156, 104, 48)}
# copper-brown corner posts -> darker, slightly green-patinated bronze
POSTS = {(139, 82, 48): (98, 72, 38), (129, 64, 35): (80, 58, 30)}
CAP_RIM = (204, 150, 76)
UNLIT_WICK = (46, 34, 26)


def horn_lit(c):
    """Flame light through horn: warm but a little muted and more honey than vanilla's glass."""
    r, g, b = c
    return (min(255, int(r * 0.97)), int(g * 0.86), int(b * 0.62))


def horn_unlit(c):
    """Dull horn with no light behind it: brightness kept as a faint ramp in brown."""
    lum = (c[0] * 3 + c[1] * 6 + c[2]) / 10
    t = (lum - 60) / 195
    return (int(88 + 56 * t), int(62 + 44 * t), int(38 + 26 * t))


def convert(img, lit, cap_rows):
    out = img.copy()
    px = out.load()
    for y in range(img.height):
        for x in range(img.width):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            c = (r, g, b)
            if c in CAGE:
                n = CAGE[c]
                if y % 16 in cap_rows and c == (73, 80, 101):
                    n = CAP_RIM  # the top of the cap catches the light
            elif c in POSTS:
                n = POSTS[c]
            elif lit:
                n = horn_lit(c)
            else:
                n = UNLIT_WICK if c[2] > 200 else horn_unlit(c)  # the white-hot core becomes the burnt wick
            px[x, y] = n + (a,)
    return out


block = vanilla("block/lantern")  # 16x48: three flame frames
convert(block, True, {0}).save(A / "block/bronze_lantern.png")
(A / "block/bronze_lantern.png.mcmeta").write_text(json.dumps({"animation": {"frametime": 8}}, indent=2) + "\n")
convert(block.crop((0, 0, 16, 16)), False, {0}).save(A / "block/bronze_lantern_unlit.png")
item = vanilla("item/lantern")
convert(item, True, {5}).save(A / "item/bronze_lantern.png")
convert(item, False, {5}).save(A / "item/bronze_lantern_unlit.png")
print("bronze lantern textures ok")
