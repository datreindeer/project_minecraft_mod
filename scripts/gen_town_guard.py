"""Town guard gear (village/TownGuard, client/village/TownGuardRenderer): an overlay in the vanilla villager texture layout,
drawn over villager.png and type/plains.png on client/village/VillagerArmsModel. Mail sleeves down to a leather cuff (the
bare hands stay the villager's), a mail hauberk under the town's red tabard with a gold trim and cross, a belt, boots, and
an iron kettle helmet: the dome in the hat layer, the brim on the hat rim. Usage: python scripts/gen_town_guard.py.
Also the spawn egg's sprite."""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent / "src/main/resources"
A = ROOT / "assets/mechanical"

img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
px = img.load()

MAIL, MAIL_DARK, MAIL_LIGHT = (124, 128, 134, 255), (100, 104, 111, 255), (152, 156, 162, 255)
RED, RED_DARK, GOLD = (142, 30, 32, 255), (104, 20, 24, 255), (214, 170, 52, 255)
BELT, BUCKLE, CUFF, CUFF_DARK = (78, 52, 32, 255), (190, 160, 70, 255), (96, 64, 40, 255), (70, 46, 28, 255)
TROUSERS, BOOT, BOOT_LIGHT = (66, 52, 40, 255), (44, 32, 24, 255), (62, 46, 34, 255)
IRON, IRON_DARK, IRON_LIGHT, IRON_SHADE = (166, 170, 176, 255), (120, 124, 130, 255), (210, 214, 218, 255), (96, 100, 106, 255)


def mail(x, y):
    # rows of rings: a dark gap under every ring row, offset ring highlights
    if y % 2:
        return MAIL_DARK if x % 2 else MAIL
    return MAIL_LIGHT if (x + y // 2) % 3 == 0 else MAIL


def faces(u, v, w, h, d):
    """The box's faces as (name, x0, y0, width, height) in a Minecraft box UV layout."""
    return [("top", u + d, v, w, d), ("bottom", u + d + w, v, w, d), ("right", u, v + d, d, h), ("front", u + d, v + d, w, h),
            ("left", u + d + w, v + d, d, h), ("back", u + d + w + d, v + d, w, h)]


def paint(u, v, w, h, d, f):
    for name, x0, y0, fw, fh in faces(u, v, w, h, d):
        for x in range(fw):
            for y in range(fh):
                c = f(name, x, y, fw, fh)
                if c is not None:
                    px[x0 + x, y0 + y] = c


# upper arms (44,22, 4x8x4): mail sleeves
paint(44, 22, 4, 8, 4, lambda n, x, y, fw, fh: mail(x, y))
# forearms: VillagerArmsModel reads a 4x3x4 box at (40,38) (mirrored on the left) inside the crossed arms' 8x4x4 bridge;
# paint the whole bridge: mail, a leather cuff on the forearm's last row (row 44), the cuff's underside round the hand
paint(40, 38, 8, 4, 4, lambda n, x, y, fw, fh: mail(x, y) if n == "top" else (CUFF_DARK if n == "bottom" else (CUFF if y >= 2 else mail(x, y))))
for x in range(48, 52):  # the forearm box's underside sits in the bridge's top face
    for y in range(38, 42):
        px[x, y] = CUFF_DARK
# legs (0,22, 4x12x4): trousers, boots from just below the robe
paint(0, 22, 4, 12, 4, lambda n, x, y, fw, fh: (BOOT_LIGHT if y == 8 else BOOT) if n == "bottom" or (n != "top" and y >= 8) else TROUSERS)
# body (16,20, 8x12x6): mail, under the robe anyway
paint(16, 20, 8, 12, 6, lambda n, x, y, fw, fh: mail(x, y))


# the town's arms (village/Heraldry) colour the tabard: its cloth (TABARD, a grey to be tinted with the field), its edge and
# charge (white, tinted with the metal) go on layers of their own; this sheet keeps what is the same in every town
cloth = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
trim = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
CHARGES = ["cross", "saltire", "fleur", "roundel", "lozenge", "chevron", "bend", "pale"]
charges = {c: Image.new("RGBA", (64, 64), (0, 0, 0, 0)) for c in CHARGES}
GREY, GREY_DARK, GREY_LIGHT, WHITE = (205, 205, 205, 255), (160, 160, 160, 255), (235, 235, 235, 255), (255, 255, 255, 255)


def charge(name, x, y):
    """Whether the charge {@code name} covers pixel x (0..7), y (0..16) of the tabard's front or back."""
    cx, cy = x - 3.5, y - 7.0
    if name == "cross":
        return x in (3, 4) and 2 <= y <= 13 or y in (5, 6) and 1 <= x <= 6
    if name == "saltire":
        return abs(abs(cx) - abs(cy) * 0.6) < 0.9 and 2 <= y <= 12
    if name == "fleur":
        petals = x in (3, 4) and 2 <= y <= 11 or y in (5, 6) and x in (1, 2, 5, 6) or y == 4 and x in (1, 6) or y == 7 and 1 <= x <= 6
        return petals or y in (9, 10) and x in (2, 5)
    if name == "roundel":
        return cx * cx + (cy + 1) * (cy + 1) <= 6.5
    if name == "lozenge":
        return abs(cx) / 2.6 + abs(cy + 1) / 4.2 <= 1.0
    if name == "chevron":
        return 0 <= (y - 4) - abs(cx) * 1.1 <= 1.8 and y <= 11
    if name == "bend":
        return abs((y - 1) * 0.5 - x) < 1.1 and 1 <= y <= 15
    return 2 <= x <= 5 and 1 <= y <= 16  # pale


def robe_sheet(u, v, w, h, d):
    for name, x0, y0, fw, fh in faces(u, v, w, h, d):
        for x in range(fw):
            for y in range(fh):
                X, Y = x0 + x, y0 + y
                if name == "bottom":
                    px[X, Y] = mail(x, y)
                elif name == "top":
                    cloth.putpixel((X, Y), GREY)
                elif y == 8:  # the belt, all round
                    px[X, Y] = BUCKLE if name == "front" and x in (3, 4) else BELT
                elif name in ("right", "left") or y >= 18:
                    px[X, Y] = mail(x, y)  # open at the sides, the hauberk's hem below the tabard
                elif x in (0, fw - 1) or y == 17:
                    trim.putpixel((X, Y), WHITE)
                else:
                    cloth.putpixel((X, Y), GREY_DARK if y >= 12 and (x + y) % 3 == 0 else (GREY_LIGHT if y == 0 else GREY))
                    for c in CHARGES:
                        if charge(c, x, y):
                            charges[c].putpixel((X, Y), WHITE)


# the robe layer (0,38, 8x20x6): tabard over a hauberk
robe_sheet(0, 38, 8, 20, 6)


def helmet(n, x, y, fw, fh):
    if n == "top":
        return IRON_LIGHT if (x + y) % 5 == 0 else IRON
    if n == "bottom":
        return None
    if y == 0:
        return IRON_LIGHT if x % 3 == 1 else IRON
    if y < 3:
        return IRON
    if y == 3:
        return IRON_DARK  # where the dome meets the brim
    return None


# the hat layer (32,0, 8x10x8): the kettle helmet's dome, clear below the brim
paint(32, 0, 8, 10, 8, helmet)

# the hat rim (30,47, 16x16x1, laid flat 4 px below the crown): the brim. Its north face is the top, south the underside.
for i in range(16):
    for j in range(16):
        if min(i, 15 - i) + min(j, 15 - j) < 2:
            continue  # rounded corners
        edge = i in (0, 15) or j in (0, 15)
        px[31 + i, 48 + j] = IRON_DARK if edge else (IRON_LIGHT if (i * 5 + j * 3) % 13 == 0 else IRON)
        px[48 + i, 48 + j] = IRON_SHADE
# the brim's 1 px edges: front/back strips and the two side strips
for i in range(1, 15):
    px[31 + i, 47] = IRON_DARK
    px[47 + i, 47] = IRON_DARK
    px[30, 48 + i] = IRON_DARK
    px[47, 48 + i] = IRON_DARK

out = A / "textures/entity/town/guard.png"
out.parent.mkdir(parents=True, exist_ok=True)
img.save(out)
cloth.save(A / "textures/entity/town/guard_tabard.png")
trim.save(A / "textures/entity/town/guard_trim.png")
for c, im in charges.items():
    im.save(A / f"textures/entity/town/guard_charge_{c}.png")

# spawn egg: the tribesperson's egg in iron grey with red spots
egg = Image.open(A / "textures/item/tribesperson_spawn_egg.png").convert("RGBA")
ep = egg.load()
for x in range(egg.width):
    for y in range(egg.height):
        r, g, b, a = ep[x, y]
        if a == 0:
            continue
        lum = (r * 3 + g * 6 + b) // 10
        ep[x, y] = (lum, lum, min(255, lum + 8), a) if lum > 90 else (min(255, lum + 90), lum // 3, lum // 3, a)
egg.save(A / "textures/item/town_guard_spawn_egg.png")
print("wrote", out)
