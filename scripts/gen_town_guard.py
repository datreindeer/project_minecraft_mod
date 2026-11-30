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


def tabard(n, x, y, fw, fh):
    if n == "bottom":
        return mail(x, y)
    if n == "top":
        return RED
    if y == 8:  # the belt, all round
        return BUCKLE if n == "front" and x in (3, 4) else BELT
    if n in ("right", "left"):
        return mail(x, y)  # open at the sides: the hauberk shows
    if y >= 18:
        return mail(x, y)  # the hauberk's hem below the tabard
    if x in (0, fw - 1) or y == 17:
        return GOLD
    if n == "front" and (x in (3, 4) and 2 <= y <= 13 or y == 5 and 1 <= x <= 6):
        return GOLD  # the town's cross
    return RED_DARK if y >= 12 and (x + y) % 3 == 0 else RED


# the robe layer (0,38, 8x20x6): tabard over a hauberk
paint(0, 38, 8, 20, 6, tabard)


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
