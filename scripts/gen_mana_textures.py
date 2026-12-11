"""The HUD mana orb (client/ManaOrb.java): three 32x32 layers drawn on top of each other.

- orb_back.png: the dark, empty glass inside the rim.
- orb_liquid.png: the violet-blue mana that fills the glass; ManaOrb draws it column by column up to a moving surface.
- orb_rim.png: the silver-violet rim with four rivets, and the glass highlights over the liquid.

Pixel art in a small palette (Minecraft style), circle-masked so the layers line up. Standalone, no other generator needs it.
Run: python scripts/gen_mana_textures.py [preview.png]   (the optional argument writes an 8x preview: empty, half, full)
"""
import math
import sys
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/textures/gui/mana"
S = 32
C = 15.5  # centre
INNER = 12.6  # glass radius; the rim runs from here to the edge


def rgba(h, a=255):
    return (h >> 16 & 255, h >> 8 & 255, h & 255, a)


def polar(x, y):
    dx, dy = x - C, y - C
    return math.hypot(dx, dy), math.degrees(math.atan2(dy, dx)) % 360  # 0 = right, 90 = down


def back():
    img = Image.new("RGBA", (S, S))
    ramp = [0x08060f, 0x0d0a19, 0x130f24, 0x19142f]  # edge -> centre
    for y in range(S):
        for x in range(S):
            r, _ = polar(x, y)
            if r >= INNER:
                continue
            depth = 1 - r / INNER  # 0 at the glass, 1 in the middle
            k = min(3, int(depth * 4.2 + (0.35 if (x + y) % 2 else 0)))  # a light dither between steps
            if y < 9 and r > INNER - 3:  # the upper glass catches a little light even when empty
                k = min(3, k + 1)
            img.putpixel((x, y), rgba(ramp[k]))
    return img


def liquid():
    img = Image.new("RGBA", (S, S))
    # deep at the bottom, brighter towards the surface, lit in the middle like a ball of light
    ramp = [0x281262, 0x381b88, 0x4927a8, 0x5a37c6, 0x6f4cdc, 0x8a68ee, 0xa98cfa, 0xd2c2ff]
    for y in range(S):
        for x in range(S):
            r, ang = polar(x, y)
            if r >= INNER:
                continue
            height = 1 - y / (S - 1)  # 1 at the top
            volume = 1 - (r / INNER) ** 2  # rounder in the middle
            light = 0.15 + 0.45 * height + 0.45 * volume
            if 200 < ang < 290 and r > INNER - 4:  # the upper left catches the glass light
                light += 0.12
            if ang < 80 and r > INNER - 3:  # the lower right sinks into shade
                light -= 0.2
            k = int(light * 6.0)
            img.putpixel((x, y), rgba(ramp[max(0, min(5, k))]))
    # slow swirls of brighter mana and a few rising motes (fixed; the code adds the moving surface and sparks)
    def stroke(radius, start, end, tone, cx=C, cy=C):
        for a in range(start, end, 4):
            x = int(round(cx + radius * math.cos(math.radians(a)) - 0.5))
            y = int(round(cy + radius * math.sin(math.radians(a)) - 0.5))
            if polar(x, y)[0] < INNER - 1.5:
                img.putpixel((x, y), rgba(ramp[tone]))
    stroke(8.0, 35, 150, 5, cy=C - 1)  # a slow current round the lower half
    stroke(4.5, 200, 320, 5, cx=C + 2, cy=C + 3)  # and a curl inside it
    stroke(6.0, 300, 360, 4, cx=C - 3, cy=C + 6)
    for x, y in [(13, 25), (20, 20), (10, 14), (21, 11), (17, 8)]:  # motes
        if polar(x, y)[0] < INNER - 1:
            img.putpixel((x, y), rgba(ramp[7]))
    return img


def rim():
    img = Image.new("RGBA", (S, S))
    outline, deep = 0x1a1028, 0x2c2140
    metal = [0x4a3f62, 0x6a5e86, 0x8c82a8, 0xb3abc9, 0xdcd6ec]  # shade -> shine, a silver with violet in it
    for y in range(S):
        for x in range(S):
            r, ang = polar(x, y)
            if r > 16.2 or r < INNER - 0.4:
                continue
            if r > 15.3 or r < INNER + 0.5:
                img.putpixel((x, y), rgba(outline if r > 15.3 else deep))
                continue
            # light from the upper left: brightest at 225 degrees, darkest at 45
            lit = (math.cos(math.radians(ang - 225)) + 1) / 2
            band = (r - INNER) / (15.3 - INNER)  # 0 inner edge, 1 outer edge
            k = lit * 3.6 + (0.6 if 0.3 < band < 0.7 else 0) - (0.5 if band > 0.8 else 0)
            img.putpixel((x, y), rgba(metal[max(0, min(4, int(k)))]))
    # four rivets on the diagonals, each with a lit and a shaded side
    for ang in (45, 135, 225, 315):
        cx = C + 14.0 * math.cos(math.radians(ang))
        cy = C + 14.0 * math.sin(math.radians(ang))
        px, py = int(round(cx - 0.5)), int(round(cy - 0.5))
        img.putpixel((px, py), rgba(0xf2eeff))
        img.putpixel((px + 1, py + 1), rgba(0x3a2f52))
        img.putpixel((px + 1, py), rgba(0xa89fc4))
        img.putpixel((px, py + 1), rgba(0x8a80a8))
    # a small violet gem set at the top of the rim
    for (x, y), c in {(15, 0): 0x1a1028, (16, 0): 0x1a1028, (14, 1): 0x1a1028, (17, 1): 0x1a1028,
                      (15, 1): 0xd7b8ff, (16, 1): 0x9a6cf0, (15, 2): 0x8a5ce0, (16, 2): 0x5a34b0, (14, 2): 0x1a1028, (17, 2): 0x1a1028}.items():
        img.putpixel((x, y), rgba(c))
    # glass: a curved highlight on the upper left, a spark, and a faint reflection low on the right
    for y in range(S):
        for x in range(S):
            r, ang = polar(x, y)
            if r >= INNER - 0.4:
                continue
            if 198 < ang < 262 and INNER - 2.6 < r < INNER - 1.0:
                img.putpixel((x, y), (255, 255, 255, 185 if 212 < ang < 248 else 95))
            elif 20 < ang < 70 and INNER - 2.2 < r < INNER - 1.2:
                img.putpixel((x, y), (230, 225, 255, 45))
    for (x, y), a in {(10, 9): 220, (11, 9): 120, (10, 10): 120}.items():
        img.putpixel((x, y), (255, 255, 255, a))
    return img


def preview(path, layers):
    """Empty, half and full side by side at 8x, the surface flat (ManaOrb waves it)."""
    b, l, r = layers
    sheet = Image.new("RGBA", (S * 3 + 8, S + 4), (58, 52, 44, 255))
    for i, fill in enumerate((0, 0.5, 1)):
        orb = b.copy()
        top = round(C + INNER - fill * 2 * INNER)
        cut = l.copy()
        for y in range(min(S, max(0, top))):
            for x in range(S):
                cut.putpixel((x, y), (0, 0, 0, 0))
        orb.alpha_composite(cut)
        orb.alpha_composite(r)
        sheet.alpha_composite(orb, (2 + i * (S + 2), 2))
    sheet.resize((sheet.width * 8, sheet.height * 8), Image.NEAREST).save(path)


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    layers = back(), liquid(), rim()
    for name, img in zip(("orb_back", "orb_liquid", "orb_rim"), layers):
        img.save(OUT / f"{name}.png")
    if len(sys.argv) > 1:
        preview(sys.argv[1], layers)
    print("wrote", OUT)
