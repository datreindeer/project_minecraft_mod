"""16x16 textures for the Geyser Basin: six sinters (crusted mineral with rippled ledges, three looks each, seamless)
and the Geyser Vent. Run: python scripts/gen_fun_geyser_basin_textures.py"""
import math
import random
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/textures/block"
# shadow, body, light, fleck
PALETTES = {
    "sinter": ("#c3bcaa", "#dcd6c6", "#efebe0", "#c9b88c"),
    "yellow_sinter": ("#b8913a", "#d4b04c", "#e8cd74", "#efe6c4"),
    "orange_sinter": ("#9c5424", "#c06c2a", "#da8c3c", "#e8b866"),
    "rust_sinter": ("#6e3324", "#8d4630", "#a86040", "#c08858"),
    "green_sinter": ("#3f6a34", "#5a8a3c", "#7ea848", "#b8b44a"),
    "blue_sinter": ("#1c6a86", "#2690a4", "#3cb4bc", "#8ad8d0"),
}


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5)) + (255,)


def noise(rnd, cells):
    """Seamless value noise on the 16x16 tile."""
    grid = [[rnd.random() for _ in range(cells)] for _ in range(cells)]

    def at(x, y):
        fx, fy = x * cells / 16, y * cells / 16
        x0, y0 = int(fx), int(fy)
        tx, ty = fx - x0, fy - y0
        lerp = lambda a, b, t: a + (b - a) * t
        row = lambda j: lerp(grid[j % cells][x0 % cells], grid[j % cells][(x0 + 1) % cells], tx)
        return lerp(row(y0), row(y0 + 1), ty)

    return at


def sinter(palette, seed):
    rnd = random.Random(seed)
    shadow, body, light, fleck = map(rgb, palette)
    warp, grain = noise(rnd, 4), noise(rnd, 8)
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            # wavy ledges: a lit lip with its shadow under it
            phase = math.sin((y + 7 * warp(x, y)) * math.tau * 3 / 16)
            v = grain(x, y) + rnd.random() * 0.35
            colour = light if phase > 0.75 and v > 0.4 else shadow if phase < -0.8 and v < 0.9 else body
            if colour == body and v > 1.0:
                colour = light
            elif colour == body and v < 0.35:
                colour = shadow
            img.putpixel((x, y), colour)
    for _ in range(5):
        img.putpixel((rnd.randrange(16), rnd.randrange(16)), fleck)
    return img


for i, (name, palette) in enumerate(PALETTES.items()):
    for n in range(3):
        sinter(palette, i * 10 + n).save(OUT / f"{name}{'' if n == 0 else f'_{n + 1}'}.png")

# vent top: a dark throat in a ring of orange and yellow crust on white sinter
top = sinter(PALETTES["sinter"], 90)
rnd = random.Random(91)
for y in range(16):
    for x in range(16):
        r = math.hypot(x - 7.5, y - 7.5) + rnd.random() * 0.9
        colour = ("#1a1412" if r < 3 else "#4a2c1c" if r < 4 else "#c06c2a" if r < 5.2 else "#e8cd74" if r < 6.5 else None)
        if colour:
            top.putpixel((x, y), rgb(colour))
top.save(OUT / "geyser_vent_top.png")

# vent side: sinter with mineral run-off streaking down from the mouth
side = sinter(PALETTES["sinter"], 92)
for x in range(16):
    length = rnd.choice((0, 1, 2, 3, 4, 6, 9))
    for y in range(length):
        side.putpixel((x, y), rgb("#da8c3c" if y < 2 else "#e8cd74"))
side.save(OUT / "geyser_vent_side.png")
print("geyser basin textures ok")
