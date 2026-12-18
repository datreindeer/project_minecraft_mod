"""A town land's watchman (village/TownWatch, client/village/TownWatchRenderer): player-layout skins (64x64, wide arms) of six
men of the town in an iron kettle helmet, a mail hauberk with leather cuffs, a belt, trousers and boots, and the layers the
renderer tints with the town's arms (village/Heraldry): the tabard's cloth (grey, tinted with the field), its edge and each
charge (white, tinted with the metal), all on the jacket overlay. Usage: python scripts/gen_town_watch.py."""
from pathlib import Path

from PIL import Image

A = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/textures/entity/town"

MAIL, MAIL_DARK, MAIL_LIGHT = (124, 128, 134, 255), (98, 102, 109, 255), (154, 158, 164, 255)
BELT, BUCKLE, CUFF, CUFF_DARK = (78, 52, 32, 255), (190, 160, 70, 255), (100, 68, 42, 255), (72, 48, 30, 255)
TROUSERS, TROUSERS_DARK, BOOT, BOOT_LIGHT = (70, 56, 44, 255), (58, 46, 36, 255), (44, 32, 24, 255), (64, 48, 34, 255)
IRON, IRON_DARK, IRON_LIGHT, RIVET = (162, 166, 172, 255), (112, 116, 122, 255), (206, 210, 214, 255), (88, 90, 96, 255)
GREY, GREY_DARK, GREY_LIGHT, WHITE = (205, 205, 205, 255), (165, 165, 165, 255), (232, 232, 232, 255), (255, 255, 255, 255)
EYE_WHITE = (236, 236, 236, 255)

# six faces: skin, its shade, hair, eyes, beard (None, "full", "moustache", "stubble")
FACES = [
    ((222, 178, 142), (196, 150, 116), (92, 60, 36), (70, 92, 140), "full"),
    ((236, 196, 164), (210, 168, 136), (196, 150, 82), (84, 120, 72), None),
    ((176, 126, 92), (150, 104, 74), (40, 30, 24), (60, 44, 32), "moustache"),
    ((214, 166, 128), (186, 138, 104), (150, 64, 34), (70, 92, 140), "full"),
    ((120, 82, 58), (98, 66, 46), (26, 20, 18), (46, 34, 26), "stubble"),
    ((226, 186, 152), (200, 158, 126), (128, 120, 112), (90, 104, 120), "moustache"),
]
CHARGES = ["cross", "saltire", "fleur", "roundel", "lozenge", "chevron", "bend", "pale"]


def c4(rgb):
    return rgb + (255,) if len(rgb) == 3 else rgb


def faces(u, v, w, h, d):
    """The box's faces as (name, x0, y0, width, height) in a Minecraft box UV layout."""
    return [("top", u + d, v, w, d), ("bottom", u + d + w, v, w, d), ("right", u, v + d, d, h), ("front", u + d, v + d, w, h),
            ("left", u + d + w, v + d, d, h), ("back", u + d + w + d, v + d, w, h)]


def paint(img, u, v, w, h, d, f):
    px = img.load()
    for name, x0, y0, fw, fh in faces(u, v, w, h, d):
        for x in range(fw):
            for y in range(fh):
                c = f(name, x, y, fw, fh)
                if c is not None:
                    px[x0 + x, y0 + y] = c4(c)


def mail(x, y):
    if y % 2:
        return MAIL_DARK if x % 2 else MAIL
    return MAIL_LIGHT if (x + y // 2) % 3 == 0 else MAIL


def charge(name, x, y):
    """Whether the charge covers pixel x (0..7), y (0..16) of a tall tabard (the old guards' shapes, scripts/gen_town_guard.py)."""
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
    return 2 <= x <= 5 and 1 <= y <= 16


def skin(face):
    tone, shade, hair, eyes, beard = face
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    px = img.load()

    def head(n, x, y, fw, fh):
        if n == "top":
            return hair
        if n == "bottom":
            return shade
        if n == "back":
            return hair if y < 6 else shade
        if n in ("right", "left"):
            if y < 3:
                return hair
            if y < 5 and (x >= 5 if n == "right" else x <= 2):
                return hair  # the hair at the back of the temples
            return shade if y == 7 else tone
        return tone

    paint(img, 0, 0, 8, 8, 8, head)
    f0 = (8, 8)  # the face
    for x in range(8):
        px[f0[0] + x, f0[1] + 2] = c4(hair) if x in (1, 2, 5, 6) else c4(tone)  # brows
    for x, c in ((1, EYE_WHITE), (2, eyes), (5, eyes), (6, EYE_WHITE)):
        px[f0[0] + x, f0[1] + 3] = c4(c)
    px[f0[0] + 3, f0[1] + 4] = c4(shade)
    px[f0[0] + 4, f0[1] + 4] = c4(shade)
    if beard == "full":
        for x in range(8):
            for y in range(5, 8):
                if y > 5 or x in (0, 1, 6, 7):
                    px[f0[0] + x, f0[1] + y] = c4(hair)
        px[f0[0] + 3, f0[1] + 6] = c4((120, 60, 56))
        px[f0[0] + 4, f0[1] + 6] = c4((120, 60, 56))
        for n, x0 in (("right", 0), ("left", 16)):
            for x in range(8):
                for y in range(5, 8):
                    if (x >= 3 if n == "right" else x <= 4):
                        px[x0 + x, 8 + y] = c4(hair)
    elif beard == "moustache":
        for x in range(2, 6):
            px[f0[0] + x, f0[1] + 5] = c4(hair)
        px[f0[0] + 3, f0[1] + 6] = c4((132, 72, 64))
        px[f0[0] + 4, f0[1] + 6] = c4((132, 72, 64))
    else:
        for x in range(3, 5):
            px[f0[0] + x, f0[1] + 6] = c4((140, 80, 70))
        if beard == "stubble":
            for x in range(8):
                for y in range(5, 8):
                    if y == 7 or y == 6 and x in (0, 7):
                        px[f0[0] + x, f0[1] + y] = c4(shade)

    # the kettle helmet in the hat layer: dome over the crown, a dark brim line, clear below
    def helmet(n, x, y, fw, fh):
        if n == "top":
            return IRON_LIGHT if (x + y) % 5 == 0 else IRON
        if n == "bottom":
            return None
        if y == 0:
            return IRON_LIGHT if x % 3 == 1 else IRON
        if y == 1:
            return RIVET if x in (1, fw - 2) else IRON
        if y == 2:
            return IRON_DARK
        return None

    paint(img, 32, 0, 8, 8, 8, helmet)

    # the body: mail, the belt across row 7
    paint(img, 16, 16, 8, 12, 4, lambda n, x, y, fw, fh: (BUCKLE if n == "front" and x in (3, 4) else BELT) if y == 7 and n not in ("top", "bottom") else mail(x, y))
    # the jacket: only the belt over the tabard (the cloth is the tinted layer's)
    paint(img, 16, 32, 8, 12, 4, lambda n, x, y, fw, fh: (BUCKLE if n == "front" and x in (3, 4) else BELT) if y == 7 and n not in ("top", "bottom") else None)

    # arms: mail sleeves to a leather cuff, bare hands
    def arm(n, x, y, fw, fh):
        if n == "bottom":
            return tone
        if n == "top":
            return mail(x, y)
        if y >= 10:
            return tone if y == 11 else shade
        if y >= 8:
            return CUFF if y == 8 else CUFF_DARK
        return mail(x, y)

    paint(img, 40, 16, 4, 12, 4, arm)
    paint(img, 32, 48, 4, 12, 4, arm)

    # legs: trousers, boots from row 7
    def leg(n, x, y, fw, fh):
        if n == "bottom":
            return BOOT
        if n == "top":
            return TROUSERS
        if y >= 7:
            return BOOT_LIGHT if y == 7 else BOOT
        return TROUSERS_DARK if x == 0 and n == "front" else TROUSERS

    paint(img, 0, 16, 4, 12, 4, leg)
    paint(img, 16, 48, 4, 12, 4, leg)
    return img


def tabard():
    cloth = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    trim = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    charges = {c: Image.new("RGBA", (64, 64), (0, 0, 0, 0)) for c in CHARGES}
    for name, x0, y0, fw, fh in faces(16, 32, 8, 12, 4):
        if name not in ("front", "back", "top"):
            continue  # open at the sides: the mail shows
        for x in range(fw):
            for y in range(fh):
                X, Y = x0 + x, y0 + y
                if name == "top":
                    cloth.putpixel((X, Y), GREY)
                elif y == 7:
                    continue  # the belt (the skin's)
                elif x in (0, fw - 1) or y == fh - 1:
                    trim.putpixel((X, Y), WHITE)
                else:
                    cloth.putpixel((X, Y), GREY_DARK if y >= 8 and (x + y) % 3 == 0 else (GREY_LIGHT if y == 0 else GREY))
                    for c in CHARGES:
                        if charge(c, x, round(y * 16 / 11)):
                            charges[c].putpixel((X, Y), WHITE)
    cloth.save(A / "watchman_tabard.png")
    trim.save(A / "watchman_trim.png")
    for c, im in charges.items():
        im.save(A / f"watchman_charge_{c}.png")


A.mkdir(parents=True, exist_ok=True)
for i, f in enumerate(FACES):
    skin(f).save(A / f"watchman_{i}.png")
tabard()
print("wrote", len(FACES), "watchmen and their tabard layers to", A)
