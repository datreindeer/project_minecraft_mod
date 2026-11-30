"""Raw Tin Block and Raw Galena Block (gen_ore_veins.py). Vanilla's raw iron block (lumpy nuggets packed together) mapped by
brightness onto the mineral's own palette, the same ramps as the loose finds and raw items: Cassiterite's resinous
black-brown with a warm glint (gen_bronze_ore_textures.py), Galena's lead greys with a bright metallic edge
(gen_iron_ores_textures.py). A few of the brightest pixels become crisp glints so they read as crystals, not rust.
Run: python scripts/gen_ore_vein_textures.py"""
import glob
import io
import zipfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
TEX = ROOT / "src/main/resources/assets/mechanical/textures/block"
JAR = sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))
assert JAR, "no merged minecraft jar (copy build/moddev/artifacts)"
jar = zipfile.ZipFile(JAR[0])

CASSITERITE = [(20, 14, 12), (44, 30, 24), (70, 48, 36), (104, 74, 54), (176, 150, 128)]
GALENA = [(30, 33, 40), (58, 63, 72), (92, 98, 108), (138, 145, 156), (196, 202, 212)]
GLINT = {"raw_tin_block": (214, 190, 160), "raw_galena_block": (226, 232, 240)}


def ramp(pal, t):
    t = max(0.0, min(1.0, t)) * (len(pal) - 1)
    i = min(int(t), len(pal) - 2)
    f = t - i
    return tuple(int(pal[i][c] * (1 - f) + pal[i + 1][c] * f) for c in range(3))


src = Image.open(io.BytesIO(jar.read("assets/minecraft/textures/block/raw_iron_block.png"))).convert("RGBA")
lum = {(x, y): sum(src.getpixel((x, y))[:3]) / 3 for y in range(16) for x in range(16)}
lo, hi = min(lum.values()), max(lum.values())
top = sorted(lum, key=lum.get)[-6:]  # the six brightest pixels: glints
for name, pal in (("raw_tin_block", CASSITERITE), ("raw_galena_block", GALENA)):
    out = Image.new("RGBA", (16, 16))
    for p, v in lum.items():
        out.putpixel(p, (GLINT[name] if p in top else ramp(pal, (v - lo) / (hi - lo))) + (255,))
    out.save(TEX / f"{name}.png")
print("ore vein textures ok")
