"""Textures for Giants' Field: weathered Giant Bone, pitted Rusted Iron and the moss overlay (grey, tinted with the grass
colour in game). Standalone. Run: python scripts/gen_fun_giants_field_textures.py"""
import random
from pathlib import Path

from PIL import Image

TEX = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/textures/block"


def noise(seed, cells):
    """Smooth value noise in 0..1 that wraps at 16 px."""
    rng = random.Random(seed)
    g = [[rng.random() for _ in range(cells)] for _ in range(cells)]

    def at(x, y):
        fx, fy = x * cells / 16, y * cells / 16
        ix, iy, tx, ty = int(fx), int(fy), fx % 1, fy % 1
        a, b = g[iy % cells][ix % cells], g[iy % cells][(ix + 1) % cells]
        c, d = g[(iy + 1) % cells][ix % cells], g[(iy + 1) % cells][(ix + 1) % cells]
        return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty
    return at


def paint(name, fn):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(16):
        for x in range(16):
            c = fn(x, y)
            if c:
                im.putpixel((x, y), c)
    im.save(TEX / f"{name}.png")


def shade(ramp, t):
    return tuple(int(v) for v in ramp[max(0, min(len(ramp) - 1, int(t * len(ramp))))]) + (255,)


BONE = [(150, 134, 104), (176, 160, 126), (198, 184, 150), (214, 202, 170), (228, 218, 190)]
RUST = [(62, 38, 30), (92, 50, 32), (122, 66, 36), (148, 86, 44), (120, 104, 96)]

# bone: long grain down the shaft, a few dark cracks
grain, blotch, fine = noise(1, 8), noise(2, 4), random.Random(3)
cracks = set()
for x, y in ((3, 1), (11, 7), (7, 12)):
    for _ in range(5):
        cracks.add((x % 16, y % 16))
        x, y = x + fine.choice((0, 0, 1, -1)), y + 1
paint("giant_bone", lambda x, y: (128, 110, 82, 255) if (x, y) in cracks else
      shade(BONE, grain(x, 0) * 0.5 + blotch(x, y) * 0.45 + fine.random() * 0.2))
# the broken end: a dense rim, spongy marrow
marrow = noise(4, 8)


def end(x, y):
    r = max(abs(x - 7.5), abs(y - 7.5))
    if r > 5:
        return shade(BONE, 0.45 + marrow(x, y) * 0.4 + (0.2 if r > 6 else 0))
    return (122, 100, 72, 255) if fine.random() < 0.22 else shade(BONE, marrow(x, y) * 0.55)


paint("giant_bone_top", end)
# rust: blotches, pits, a little bare metal left, a riveted seam
big, small, pits = noise(5, 4), noise(6, 8), random.Random(7)


def rust(x, y):
    if y in (3, 12) and x % 6 == 2:
        return (176, 130, 92, 255)  # rivet, lit
    if y in (4, 13) and x % 6 == 2:
        return (48, 30, 24, 255)    # and its shadow
    if pits.random() < 0.07:
        return (52, 32, 26, 255)
    return shade(RUST, big(x, y) * 0.65 + small(x, y) * 0.3 + pits.random() * 0.12)


paint("rusted_iron", rust)


def moss(name, seed, cover):
    lumps, speck = noise(seed, 5), random.Random(seed + 1)

    def px(x, y):
        v = lumps(x, y) * 0.8 + speck.random() * 0.35
        if v < cover(y):
            return None
        g = int(120 + min(1, v) * 90)
        return (g, g, g, 255)
    paint(name, px)


moss("giant_moss", 8, lambda y: 0.45 + y * 0.035)   # hangs from the top edge, thinning downwards
moss("giant_moss_top", 10, lambda y: 0.48)
print("giants field textures ok")
