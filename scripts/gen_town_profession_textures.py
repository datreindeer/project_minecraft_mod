"""Villager profession overlays for the walled-town professions.

Writes 64x64 overlays (vanilla villager UV layout) for baker, innkeeper, herbalist,
beekeeper, moneychanger, goldsmith and minstrel to
  assets/mechanical/textures/entity/villager/profession/<id>.png
  assets/mechanical/textures/entity/zombie_villager/profession/<id>.png
plus .mcmeta files for the ones with a hat (hides the biome type's hat).

Arms are painted into the crossed-arm regions (44,22 arm box and 40,38 middle box)
the way vanilla professions do; the free-arm model reuses those regions.
Run: python scripts/gen_town_profession_textures.py
"""
import json
import os

from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TEX = os.path.join(ROOT, "src", "main", "resources", "assets", "mechanical", "textures", "entity")

# part: (band origin, face widths [right, front, left, back], height, top uv, bottom uv)
PARTS = {
    "head": ((0, 8), (8, 8, 8, 8), 10, (8, 0), (16, 0)),
    "hat": ((32, 8), (8, 8, 8, 8), 10, (40, 0), (48, 0)),
    "body": ((16, 26), (6, 8, 6, 8), 12, (22, 20), (30, 20)),
    "robe": ((0, 44), (6, 8, 6, 8), 20, (6, 38), (14, 38)),
    "arm": ((44, 26), (4, 4, 4, 4), 8, (48, 22), (52, 22)),
    "mid": ((40, 42), (4, 8, 4, 8), 4, (44, 38), (52, 38)),
    "leg": ((0, 26), (4, 4, 4, 4), 12, (4, 22), (8, 22)),
}
FACES = ("right", "front", "left", "back")
# hat rim: 16x16 plane at brow height. Sky-facing face; rows 0 = behind the head, 15 = in front,
# column 0 = villager's right. The head pokes through columns/rows 4..11.
RIM_TOP = (31, 48)
RIM_UNDER = (48, 48)

# ---------------------------------------------------------------- palettes (dark -> light)
SKIN = [(119, 66, 53), (144, 94, 67), (179, 123, 98), (183, 130, 114), (190, 136, 108), (204, 152, 124)]
ZSKIN = [(56, 77, 35), (63, 88, 40), (85, 115, 53), (102, 138, 63), (95, 127, 55), (119, 160, 71)]
WHITE = [(123, 114, 113), (167, 160, 160), (196, 191, 189), (217, 216, 210), (243, 243, 243)]
LINEN = [(119, 119, 109), (139, 139, 127), (171, 171, 160), (199, 198, 191), (232, 230, 221)]
CREAM = [(150, 134, 104), (184, 170, 138), (210, 199, 170), (229, 221, 196), (244, 240, 224)]
FLOUR = (250, 249, 244)
LEATHER = [(67, 39, 20), (83, 50, 29), (111, 68, 40), (133, 86, 54), (158, 102, 65)]
DARKLEATHER = [(40, 25, 15), (54, 34, 21), (70, 45, 28), (88, 58, 37), (108, 72, 46)]
GOLD = [(122, 82, 22), (176, 124, 30), (222, 170, 52), (250, 214, 96), (255, 244, 170)]
BRASS = [(92, 66, 30), (140, 104, 44), (184, 146, 66), (214, 184, 102), (240, 220, 150)]
BOTTLE = [(18, 38, 28), (28, 56, 40), (40, 76, 54), (56, 98, 70), (76, 122, 88)]
MOSS = [(42, 52, 28), (60, 74, 38), (82, 98, 50), (104, 122, 64), (132, 150, 84)]
HERB = [(46, 92, 34), (66, 124, 44), (96, 156, 58)]
STRAW = [(138, 115, 62), (170, 146, 84), (200, 178, 112), (222, 204, 140), (238, 226, 176)]
HONEY = [(150, 86, 10), (196, 122, 18), (232, 162, 34), (250, 200, 70)]
BURGUNDY = [(52, 14, 22), (78, 22, 32), (106, 32, 44), (134, 46, 56), (160, 66, 72)]
FUR = [(104, 76, 50), (140, 106, 72), (176, 140, 98), (206, 174, 128), (230, 208, 168)]
CHARCOAL = [(26, 24, 26), (38, 36, 38), (52, 49, 50), (68, 64, 64), (88, 84, 82)]
SOOT = [(40, 37, 36), (58, 54, 52), (76, 72, 70)]
TEAL = [(22, 46, 64), (32, 66, 90), (44, 88, 116), (60, 112, 140), (84, 138, 164)]
MUSTARD = [(110, 76, 22), (148, 106, 34), (186, 142, 50), (214, 176, 76), (234, 204, 112)]
CRIMSON = [(72, 18, 22), (104, 28, 30), (138, 40, 38), (170, 58, 50), (198, 86, 70)]
WOOD = [(82, 46, 22), (114, 66, 32), (150, 92, 44), (184, 122, 62), (210, 156, 92)]
FEATHER = [(150, 146, 136), (196, 192, 182), (226, 224, 214), (246, 245, 238)]
SILVER = [(96, 98, 104), (150, 152, 158), (206, 208, 212)]


def hsh(x, y, s):
    n = (x * 374761393 + y * 668265263 + s * 982451653) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF) / 65536.0


def pick(ramp, i):
    return ramp[max(0, min(len(ramp) - 1, i))]


def cloth(ramp, x, y, seed, base=2, folds=True):
    """Vanilla-like woven cloth: per-pixel jitter plus soft vertical fold streaks."""
    i = base
    r = hsh(x, y, seed)
    if r < 0.17:
        i -= 1
    elif r > 0.87:
        i += 1
    if folds:
        f = hsh(x, y // 4, seed + 7)
        if f < 0.22:
            i -= 1
        elif f > 0.9:
            i += 1
    return pick(ramp, i)


def mix(a, b, t):
    return tuple(round(a[k] + (b[k] - a[k]) * t) for k in range(3))


class Tex:
    def __init__(self):
        self.img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        self.px = self.img.load()

    def set(self, x, y, c):
        if c is None:
            return
        assert 0 <= x < 64 and 0 <= y < 64, (x, y)
        self.px[x, y] = c if len(c) == 4 else (c[0], c[1], c[2], 255)

    def get(self, x, y):
        return self.px[x, y]

    def clear(self, x, y):
        self.px[x, y] = (0, 0, 0, 0)

    # --- part helpers
    def face_xy(self, part, face, fx, fy):
        (u, v), ws, h, top, bot = PARTS[part]
        if face == "top":
            return top[0] + fx, top[1] + fy
        if face == "bottom":
            return bot[0] + fx, bot[1] + fy
        i = FACES.index(face)
        return u + sum(ws[:i]) + fx, v + fy

    def put(self, part, face, fx, fy, c):
        x, y = self.face_xy(part, face, fx, fy)
        self.set(x, y, c)

    def band(self, part, fn, rows=None):
        """fn(ctx) -> colour or None for every pixel of the four side faces of a part.
        ctx.d is the signed distance around the body from the front centre (+ = villager's left)."""
        (u, v), ws, h, _, _ = PARTS[part]
        per = sum(ws)
        fc = ws[0] + ws[1] / 2 - 0.5
        bx = 0
        for i, face in enumerate(FACES):
            for fx in range(ws[i]):
                d = ((bx - fc + per / 2) % per) - per / 2
                for fy in range(h) if rows is None else rows:
                    c = fn(Ctx(face, fx, fy, ws[i], h, bx, d, per))
                    self.set(u + bx, v + fy, c)
                bx += 1

    def cap(self, part, which, fn):
        (u, v), ws, h, top, bot = PARTS[part]
        w, dd = ws[1], ws[0]
        ox, oy = top if which == "top" else bot
        for fy in range(dd):
            for fx in range(w):
                self.set(ox + fx, oy + fy, fn(fx, fy, w, dd))


class Ctx:
    __slots__ = ("face", "fx", "fy", "w", "h", "bx", "d", "per")

    def __init__(self, face, fx, fy, w, h, bx, d, per):
        self.face, self.fx, self.fy, self.w, self.h, self.bx, self.d, self.per = face, fx, fy, w, h, bx, d, per

    @property
    def ad(self):
        return abs(self.d)


def skin(i):
    """Skin tones are written as marker colours and swapped for zombie green later."""
    return pick(SKIN, i)


# ======================================================================= professions
def baker(t):
    # --- puffy pleated toque: crown rows 0-3 bulge outwards, band row 4
    def hat(c):
        if c.fy > 4:
            return None
        if c.fy == 4:
            return pick(CREAM, 2 if c.bx % 4 else 1)
        pleat = (c.bx + (1 if c.fy == 0 else 0)) % 3
        base = [3, 4, 3][pleat]
        if c.fy == 3:
            base -= 1  # underside of the puff
        if c.fy == 0:
            base = min(4, base + 1)
        if pleat == 0 and c.fy in (1, 2):
            base = 2
        return pick(WHITE, base if hsh(c.bx, c.fy, 3) > 0.12 else base - 1)

    t.band("hat", hat)

    def hat_top(fx, fy, w, d):
        dx, dy = fx - 3.5, fy - 3.5
        r = (dx * dx + dy * dy) ** 0.5
        # radial pleats meeting at a small centre button
        if r < 1:
            return WHITE[2]
        ang = (round((dx + dy) * 1.0) + round((dx - dy) * 1.0)) % 3
        base = 4 if r < 2.6 else 3
        if ang == 0:
            base -= 1
        if r > 4.2:
            base -= 1
        return pick(WHITE, base)

    t.cap("hat", "top", hat_top)
    # dab of flour on a cheek
    t.put("hat", "front", 6, 7, FLOUR + (255,))
    t.put("hat", "front", 7, 7, CREAM[3])

    # --- bib apron, flour dusted
    def robe(c):
        f, fx, fy = c.face, c.fx, c.fy
        if fy == 7:  # waist tie all round
            if f == "back" and fx in (3, 4):
                return CREAM[1]
            return pick(CREAM, 1 if c.bx % 2 else 2)
        if f == "back" and fy in (8, 9) and fx in (2, 5) or f == "back" and fy == 8 and fx in (3, 4):
            return CREAM[2]  # bow tails
        if f == "back" and fy < 7:  # crossed straps
            if fx == round(fy * 7 / 6) or 7 - fx == round(fy * 7 / 6):
                return CREAM[2]
            return None
        if f == "front":
            if fy == 0 and fx in (1, 6):
                return CREAM[2]
            bib = 1 <= fy <= 6 and 2 <= fx <= 5
            skirt = 8 <= fy <= 18
            if bib or skirt:
                if fy == 18:
                    return pick(CREAM, 1 if (fx + fy) % 2 else 2)
                v = cloth(CREAM, c.bx, fy, 11, 3)
                if hsh(fx, fy, 12) > 0.86:
                    v = FLOUR
                if bib and fx in (2, 5):
                    v = pick(CREAM, 2)
                if 10 <= fy <= 12 and 1 <= fx <= 3:  # front pocket
                    v = CREAM[2] if fy == 10 else (CREAM[3] if fx != 1 else CREAM[2])
                return v
            return None
        if f in ("left", "right") and 8 <= fy <= 18:
            edge = fx == c.w - 1 if f == "right" else fx == 0
            if edge:
                return CREAM[1] if fy == 18 else cloth(CREAM, c.bx, fy, 11, 2)
        # flour specks on the robe itself
        if fy > 8 and hsh(c.bx, fy, 13) > 0.965:
            return CREAM[3]
        return None

    t.band("robe", robe)
    t.cap("robe", "top", lambda fx, fy, w, d: CREAM[2] if fx in (1, 6) and fy < 2 else None)
    # shirt collar in the neck opening
    t.band("body", lambda c: (pick(WHITE, 3 if (c.fx + c.fy) % 3 else 2) if c.face == "front" and c.fy < 3 else None))
    t.band("robe", lambda c: (pick(WHITE, 3 if c.fx % 3 else 2) if c.face == "front" and c.fy < 1 and 2 <= c.fx <= 5 else None), rows=[0])
    rolled_sleeve(t, WHITE, cuff_row=3, flour=True)


def rolled_sleeve(t, ramp, cuff_row, flour=False, soot=False):
    """Shirt sleeve rolled to the elbow: cloth above, rolled cuff, bare forearm and hand."""
    def arm(c):
        fy = c.fy
        if fy < cuff_row:
            v = cloth(ramp, c.bx, fy, 21, 3)
            if soot and hsh(c.bx, fy, 23) > 0.8:
                v = SOOT[1]
            return v
        if fy == cuff_row:
            return pick(ramp, 4 if c.bx % 2 else 3)
        if fy == cuff_row + 1 and c.face != "back":
            v = pick(ramp, 2)
            return v
        s = skin(4 if hsh(c.bx, fy, 22) > 0.25 else 3)
        if c.face in ("right", "left") and c.fx in (0, 3):
            s = skin(2)
        if flour and hsh(c.bx, fy, 24) > (0.65 if fy >= 6 else 0.88):
            s = FLOUR if hsh(c.bx, fy, 25) > 0.4 else CREAM[3]
        if soot and hsh(c.bx, fy, 26) > (0.35 if fy >= 6 else 0.6):
            s = mix(s, SOOT[0], 0.55)
        return s

    t.band("arm", arm)

    def hand(fx, fy, w, d):
        s = skin(4 if (fx + fy) % 3 else 3)
        if flour and hsh(fx, fy, 27) > 0.35:
            s = FLOUR
        if soot and hsh(fx, fy, 28) > 0.3:
            s = mix(s, SOOT[0], 0.6)
        return s

    t.cap("arm", "bottom", hand)
    t.cap("arm", "top", lambda fx, fy, w, d: cloth(ramp, fx, fy, 29, 3, False))

    def mid(c):
        # crossed forearms: bare skin, cuffs where they meet the upper arms
        if c.face in ("right", "left"):
            return pick(ramp, 4 if c.fy % 2 else 3)
        s = skin(4 if hsh(c.bx, c.fy, 30) > 0.3 else 3)
        if c.fy == 3 or (c.face == "front" and c.fx in (3, 4) and c.fy == 0):
            s = skin(2)
        if flour and hsh(c.bx, c.fy, 31) > 0.8:
            s = FLOUR
        if soot and hsh(c.bx, c.fy, 32) > 0.5:
            s = mix(s, SOOT[0], 0.55)
        return s

    t.band("mid", mid)
    t.cap("mid", "top", lambda fx, fy, w, d: skin(4))
    t.cap("mid", "bottom", lambda fx, fy, w, d: skin(3))


def innkeeper(t):
    # --- soft brown felt cap with a turned-up band
    def hat(c):
        if c.fy > 3:
            return None
        if c.fy == 3:
            return pick(LEATHER, 3 if c.bx % 3 else 2)
        if c.fy == 2:
            return pick(LEATHER, 1)
        slouch = c.d > 0  # sags towards the villager's left
        return cloth(LEATHER, c.bx, c.fy, 41, 2 if slouch else 3, False)

    t.band("hat", hat)
    t.cap("hat", "top", lambda fx, fy, w, d: (LEATHER[1] if (fx, fy) in ((3, 3), (4, 4)) else
                                               LEATHER[0] if (fx, fy) in ((4, 3), (3, 4)) else
                                               cloth(LEATHER, fx, fy, 42, 3 if fx < 5 else 2, False)))
    # rosy cheeks
    t.put("hat", "front", 0, 7, (196, 104, 96))
    t.put("hat", "front", 7, 7, (196, 104, 96))

    def robe(c):
        f, fx, fy = c.face, c.fx, c.fy
        # long white half apron from the waist to the knee, wrapping onto the sides
        if 9 <= fy <= 18 and (f == "front" or (f == "right" and fx >= 4) or (f == "left" and fx <= 1)):
            if fy == 9:
                return pick(LINEN, 2 if c.bx % 2 else 3)
            if fy == 18:
                return LINEN[2]
            v = cloth(WHITE, c.bx, fy, 43, 3)
            if f == "right" and fx == 4 or f == "left" and fx == 1:
                v = pick(WHITE, 2)
            return v
        if f == "back" and fy == 9:
            return LINEN[2]
        if f == "back" and fy in (10, 11) and fx in (3, 4):
            return LINEN[1 + fy - 10]
        # waistcoat over the chest and back, open in front over the shirt
        if fy <= 8:
            if f == "front":
                if 3 <= fx <= 4 or (fy <= 1 and 2 <= fx <= 5):
                    if fy == 0 and fx in (3, 4):
                        return WHITE[4]
                    return pick(WHITE, 3 if (fx + fy) % 3 else 2)
                if fx in (2, 5):
                    if fy in (2, 4, 6) and fx == 2:
                        return BRASS[3]
                    if fy in (2, 4, 6) and fx == 5:
                        return BOTTLE[1]
                    return BOTTLE[1] if fy == 8 else BOTTLE[3]
                if fy == 8:
                    return BOTTLE[0]
                return cloth(BOTTLE, c.bx, fy, 44, 2)
            if fy == 8:
                return BOTTLE[0]
            if f == "back" and fy <= 7 and fx in (3, 4) and fy >= 5:
                return BOTTLE[1]  # back seam and buckle strap
            return cloth(BOTTLE, c.bx, fy, 44, 2)
        return None

    t.band("robe", robe)

    # striped towel tucked in at the right hip
    towel = {(0, 9): 0, (1, 9): 0, (0, 10): 1, (1, 10): 1, (0, 11): 2, (1, 11): 1,
             (0, 12): 0, (1, 12): 0, (0, 13): 1, (1, 13): 2, (0, 14): 0, (1, 14): 0}
    tc = [(168, 54, 46), (234, 228, 214), (210, 202, 186)]
    for (fx, fy), k in towel.items():
        t.put("robe", "front", fx, fy, tc[k])
        t.put("robe", "right", 5, fy, tc[k] if k != 2 else tc[1])
    t.put("robe", "front", 0, 15, tc[1])
    t.put("robe", "right", 5, 15, tc[2])

    t.cap("robe", "top", lambda fx, fy, w, d: (pick(WHITE, 3) if 2 <= fx <= 5 and fy <= 2 else cloth(BOTTLE, fx, fy, 45, 2, False)))
    t.band("body", lambda c: (pick(WHITE, 3 if (c.fx + c.fy) % 3 else 2) if c.face == "front" and c.fy < 3 else None))

    # full shirt sleeves, cuffed at the wrist, hands bare
    def arm(c):
        if c.fy <= 5:
            v = cloth(WHITE, c.bx, c.fy, 46, 3)
            if c.fy == 0 and c.face != "back":
                v = BOTTLE[2]  # waistcoat shoulder seam
            return v
        if c.fy == 6:
            return pick(LINEN, 3 if c.bx % 2 else 2)
        return skin(4 if c.face == "front" else 3)

    t.band("arm", arm)
    t.cap("arm", "top", lambda fx, fy, w, d: BOTTLE[2] if fy < 2 else WHITE[3])
    t.cap("arm", "bottom", lambda fx, fy, w, d: skin(4 if (fx + fy) % 3 else 3))
    t.band("mid", lambda c: (pick(LINEN, 3) if c.face in ("right", "left") else
                             skin(4 if hsh(c.bx, c.fy, 47) > 0.3 else 3) if c.face == "front" and 2 <= c.fx <= 5 else
                             cloth(WHITE, c.bx, c.fy, 48, 3, False)))
    t.cap("mid", "top", lambda fx, fy, w, d: cloth(WHITE, fx, fy, 49, 3, False))
    t.cap("mid", "bottom", lambda fx, fy, w, d: cloth(WHITE, fx, fy, 50, 2, False))


def herbalist(t):
    # --- deep moss hood framing the face
    def hood(c):
        front = c.face == "front"
        if front and c.fy >= 2 and 1 <= c.fx <= 6:
            return None
        v = cloth(MOSS, c.bx, c.fy, 61, 2)
        if front:
            if c.fy == 1 and 1 <= c.fx <= 6:
                return MOSS[0]  # shadow inside the hood
            if c.fx in (0, 7):
                return pick(MOSS, 1 if c.fy >= 2 and c.fy % 2 else 3)
            if c.fy == 0:
                return pick(MOSS, 3)
        if c.face == "back" and c.fy >= 6 and c.fx in (3, 4):
            return MOSS[1]
        return v

    t.band("hat", hood)
    t.cap("hat", "top", lambda fx, fy, w, d: MOSS[1] if fx in (3, 4) and fy >= 3 else cloth(MOSS, fx, fy, 62, 3, False))

    # --- shawl/cowl over the shoulders with a ragged leaf-cut edge, belt with herb pouches
    def robe(c):
        f, fx, fy = c.face, c.fx, c.fy
        hem = 4 if f == "front" else 5
        ragged = hem + (1 if hsh(c.bx, 0, 63) > 0.5 else 0)
        if f == "front" and fy == 1 and fx in (3, 4):
            return BRASS[3] if fx == 3 else BRASS[1]  # clasp
        if fy < ragged:
            v = cloth(MOSS, c.bx, fy, 64, 2)
            if fy == ragged - 1:
                v = pick(MOSS, 1)
            if f == "front" and fx in (3, 4) and fy >= 2:
                v = MOSS[0]  # where the two ends meet
            return v
        if fy in (9, 10):  # belt
            if f == "front" and fx in (3, 4):
                return BRASS[2] if fy == 9 else BRASS[1]
            return LEATHER[1] if fy == 10 else LEATHER[2]
        return None

    t.band("robe", robe)
    t.cap("robe", "top", lambda fx, fy, w, d: cloth(MOSS, fx, fy, 65, 2, False))

    # pouches and sprigs tucked in the belt
    def pouch(face, x0, y0, flap, body):
        for dx in range(2):
            t.put("robe", face, x0 + dx, y0, flap[1])
            for dy in range(1, 3):
                t.put("robe", face, x0 + dx, y0 + dy, body[2 if dy == 1 else 1])
        t.put("robe", face, x0, y0 + 3, body[0])
        t.put("robe", face, x0 + 1, y0 + 3, body[1])

    pouch("front", 0, 10, LEATHER, LEATHER)
    pouch("left", 2, 10, DARKLEATHER, LEATHER)
    pouch("back", 4, 10, LEATHER, DARKLEATHER)
    pouch("right", 1, 10, DARKLEATHER, LEATHER)
    sprigs = [("front", 2, (HERB[2], HERB[1]), (176, 134, 210)), ("front", 6, (HERB[1], HERB[0]), None),
              ("left", 4, (HERB[2], HERB[1]), (232, 214, 96)), ("back", 1, (HERB[1], HERB[0]), (176, 134, 210)),
              ("right", 4, (HERB[2], HERB[0]), None), ("back", 6, (HERB[2], HERB[1]), None)]
    for face, fx, (a, b), flower in sprigs:
        t.put("robe", face, fx, 8, b)
        t.put("robe", face, fx, 7, a)
        t.put("robe", face, fx + (1 if fx < 5 else -1), 7, a if flower is None else flower)
    # cowl over the upper arm, bare hands below the type's sleeves
    def arm(c):
        if c.fy < 2 or c.fy == 2 and hsh(c.bx, 2, 66) > 0.45:
            return MOSS[1] if c.fy >= 1 and hsh(c.bx, 1, 67) > 0.5 else cloth(MOSS, c.bx, c.fy, 68, 2, False)
        if c.fy == 7:
            return skin(3 if c.face in ("right", "left") else 4)
        return None

    t.band("arm", arm)
    t.cap("arm", "top", lambda fx, fy, w, d: cloth(MOSS, fx, fy, 69, 2, False))
    t.cap("arm", "bottom", lambda fx, fy, w, d: (HERB[1] if (fx, fy) in ((1, 1), (2, 2)) else skin(4 if (fx + fy) % 3 else 3)))

    def mid(c):  # hands crossed, holding a little bundle of herbs
        if c.face == "front" and 2 <= c.fx <= 5:
            if c.fy == 0 and c.fx in (3, 4):
                return HERB[2] if c.fx == 3 else (176, 134, 210)
            if c.fy == 1 and c.fx in (3, 4):
                return HERB[1]
            return skin(4 if hsh(c.bx, c.fy, 70) > 0.3 else 3)
        if c.face == "top" or (c.face == "back" and 2 <= c.fx <= 5):
            return skin(3)
        return None

    t.band("mid", mid)
    t.cap("mid", "top", lambda fx, fy, w, d: HERB[2] if fx in (3, 4) and fy == 0 else None)


def beekeeper(t):
    # --- pale straw hat with a honey ribbon, mesh veil hanging below the brim
    def hat(c):
        fy = c.fy
        if fy <= 2:
            v = pick(STRAW, 3 if (c.bx + fy) % 2 else 2)
            if fy == 0:
                v = pick(STRAW, 4 if c.bx % 2 else 3)
            return v
        if fy == 3:
            return HONEY[2] if c.bx % 4 else HONEY[1]  # ribbon
        if fy == 4:
            return pick(STRAW, 1)  # shade under the brim
        # veil: open mesh over the face, denser around the sides and back
        last = fy == 9
        if c.face == "front":
            if last:
                return CREAM[3] if c.fx % 2 else None
            return CREAM[4] if (c.fx + fy) % 2 == 0 and (fy % 2 == 1 or c.fx in (0, 7)) else None
        if last:
            return CREAM[2] if c.bx % 2 else CREAM[3]
        if (c.bx + fy) % 2 == 0 or fy % 2 == 0 and c.bx % 2 == 0:
            return CREAM[3] if hsh(c.bx, fy, 81) > 0.25 else CREAM[2]
        return None

    t.band("hat", hat)
    t.cap("hat", "top", lambda fx, fy, w, d: pick(STRAW, 3 if (fx + fy) % 2 else (2 if abs(fx - 3.5) + abs(fy - 3.5) > 4 else 4)))

    # brim: a round straw ring two pixels wide around the crown
    for ry in range(16):
        for rx in range(16):
            dx, dy = rx - 7.5, ry - 7.5
            r = (dx * dx + dy * dy) ** 0.5
            if 4.6 <= r < 7.0 and not (3 <= rx <= 12 and 3 <= ry <= 12 and max(abs(dx), abs(dy)) < 4.6):
                ring = (round(r * 2) + (rx + ry)) % 3
                c = pick(STRAW, [2, 3, 3][ring] - (1 if r > 6.2 else 0))
                t.set(RIM_TOP[0] + rx, RIM_TOP[1] + ry, c)
                t.set(RIM_UNDER[0] + rx, RIM_UNDER[1] + ry, pick(STRAW, 1 if r > 6.2 else 0))

    # --- pale smock with a honey stain, cord belt, honey pot at the hip
    def robe(c):
        f, fx, fy = c.face, c.fx, c.fy
        if fy > 15:
            return None
        if fy == 15:
            return pick(CREAM, 1 if c.bx % 2 else 2)
        if fy == 8:
            return pick(STRAW, 1 if c.bx % 2 else 2)  # cord belt
        v = cloth(CREAM, c.bx, fy, 82, 3)
        if f == "front":
            if fy <= 1 and 2 <= fx <= 5:
                v = CREAM[1] if fy == 0 else CREAM[2]  # collar where the veil tucks in
            if fx == 4 and 2 <= fy <= 6:
                v = CREAM[2] if fy % 2 else CREAM[1]  # placket with ties
            if 10 <= fy <= 12 and 4 <= fx <= 7:
                v = CREAM[2] if fy == 10 else v
        return v

    t.band("robe", robe)
    # a honey drip on the smock
    for fx, fy, k in ((5, 3, 2), (5, 4, 1), (6, 3, 3), (5, 5, 1)):
        t.put("robe", "front", fx, fy, HONEY[k])
    # honey pot on the belt
    pot = {(0, 9): CREAM[4], (1, 9): CREAM[3], (0, 10): HONEY[3], (1, 10): HONEY[2],
           (0, 11): HONEY[2], (1, 11): HONEY[1], (0, 12): HONEY[1], (1, 12): HONEY[0]}
    for (fx, fy), col in pot.items():
        t.put("robe", "front", fx, fy, col)
    for fy, col in ((9, CREAM[3]), (10, HONEY[2]), (11, HONEY[1]), (12, HONEY[0])):
        t.put("robe", "right", 5, fy, col)
    t.cap("robe", "top", lambda fx, fy, w, d: CREAM[3] if (fx + fy) % 3 else CREAM[2])
    t.band("body", lambda c: (CREAM[2] if c.face == "front" and c.fy < 3 else None))

    # smock sleeves and thick leather gauntlets
    def arm(c):
        if c.fy <= 3:
            return cloth(CREAM, c.bx, c.fy, 83, 3)
        if c.fy == 4:
            return pick(LEATHER, 4 if c.bx % 2 else 3)  # flared cuff
        v = pick(LEATHER, 3 if hsh(c.bx, c.fy, 84) > 0.3 else 2)
        if c.face in ("right", "left") and c.fx in (0, 3):
            v = LEATHER[1]
        if c.fy == 7 and c.face == "front" and c.fx in (1, 2):
            v = LEATHER[1]  # finger seams
        return v

    t.band("arm", arm)
    t.cap("arm", "top", lambda fx, fy, w, d: cloth(CREAM, fx, fy, 85, 3, False))
    t.cap("arm", "bottom", lambda fx, fy, w, d: LEATHER[1] if fx in (1, 2) and fy in (1, 2) else LEATHER[2])

    def mid(c):
        if c.face in ("right", "left"):
            return LEATHER[3]
        v = pick(LEATHER, 3 if hsh(c.bx, c.fy, 86) > 0.3 else 2)
        if c.face == "front" and c.fx in (3, 4):
            v = LEATHER[1] if c.fx == 4 else LEATHER[4]
        return v

    t.band("mid", mid)
    t.cap("mid", "top", lambda fx, fy, w, d: LEATHER[3])
    t.cap("mid", "bottom", lambda fx, fy, w, d: LEATHER[1])


def moneychanger(t):
    # --- chaperon: padded burgundy roll, gathered crown, tail falling at the left
    def hat(c):
        fy = c.fy
        if fy == 0:
            return pick(BURGUNDY, 1 if c.bx % 2 else 2)  # crown fabric peeking above the roll
        if 1 <= fy <= 4:
            twist = (c.bx + fy) % 4
            base = [4, 3, 2, 1][twist]
            if fy == 4:
                base = max(0, base - 1)
            return pick(BURGUNDY, base)
        # liripipe tail down the villager's left side
        if c.face == "left" and 4 <= c.fx <= 6 and fy <= 9:
            if c.fx == 4:
                return BURGUNDY[1]
            return pick(BURGUNDY, 3 if (fy + c.fx) % 2 else 2)
        return None

    t.band("hat", hat)
    t.cap("hat", "top", lambda fx, fy, w, d: (BURGUNDY[0] if (fx, fy) in ((3, 3), (4, 4), (3, 4), (4, 3)) else
                                               pick(BURGUNDY, 2 + ((fx * 2 + fy) % 3 == 0) - (abs(fx - 3.5) + abs(fy - 3.5) < 2))))
    # gold brooch on the roll
    t.put("hat", "front", 3, 2, GOLD[3])
    t.put("hat", "front", 4, 2, GOLD[2])
    t.put("hat", "front", 3, 3, GOLD[1])
    t.put("hat", "front", 4, 3, GOLD[2])
    t.put("hat", "front", 4, 1, GOLD[4])

    # --- rich robe: fur collar and hem, gold buttons, black belt, coin purse
    def fur(x, y):
        r = hsh(x, y, 101)
        return pick(FUR, 3 if r > 0.55 else (2 if r > 0.2 else 4 if r > 0.1 else 1))

    def robe(c):
        f, fx, fy = c.face, c.fx, c.fy
        if fy <= 1 or (fy == 2 and hsh(c.bx, 2, 102) > 0.5):
            return fur(c.bx, fy)
        if fy >= 18 or (fy == 17 and hsh(c.bx, 17, 103) > 0.6):
            return fur(c.bx, fy)
        if fy == 8:
            if f == "front" and fx in (3, 4):
                return GOLD[3] if fx == 3 else GOLD[1]
            return CHARCOAL[1] if c.bx % 3 else CHARCOAL[2]
        if f == "front":
            if fx in (3, 4) and fy > 8:
                return fur(c.bx, fy)  # fur-edged opening of the skirt
            if fx == 4 and fy in (3, 5, 7):
                return GOLD[3]
            if fx == 3 and fy in (3, 5, 7):
                return GOLD[1]
            if fx in (3, 4):
                return BURGUNDY[1]
        return cloth(BURGUNDY, c.bx, fy, 104, 2)

    t.band("robe", robe)
    t.cap("robe", "top", lambda fx, fy, w, d: fur(fx + 40, fy))
    t.band("body", lambda c: (fur(c.bx, c.fy) if c.face == "front" and c.fy < 3 else None))
    # coin purse at the right hip
    purse = {(0, 9): LEATHER[1], (1, 9): GOLD[2], (0, 10): LEATHER[3], (1, 10): LEATHER[2],
             (0, 11): LEATHER[2], (1, 11): LEATHER[1], (0, 12): LEATHER[1], (1, 12): LEATHER[0]}
    for (fx, fy), col in purse.items():
        t.put("robe", "front", fx, fy, col)
    for fy, col in ((9, GOLD[3]), (10, LEATHER[2]), (11, LEATHER[1]), (12, LEATHER[0])):
        t.put("robe", "right", 5, fy, col)

    # wide burgundy sleeves with fur cuffs and a ringed hand
    def arm(c):
        if c.fy <= 4:
            return cloth(BURGUNDY, c.bx, c.fy, 105, 2)
        if c.fy <= 6:
            return fur(c.bx, c.fy + 30)
        return skin(4 if c.face == "front" else 3)

    t.band("arm", arm)
    t.cap("arm", "top", lambda fx, fy, w, d: cloth(BURGUNDY, fx, fy, 106, 3, False))
    t.cap("arm", "bottom", lambda fx, fy, w, d: GOLD[3] if (fx, fy) == (1, 1) else skin(4 if (fx + fy) % 3 else 3))

    def mid(c):
        if c.face in ("right", "left"):
            return fur(c.bx, c.fy + 50)
        if c.face == "front" and 2 <= c.fx <= 5:
            if (c.fx, c.fy) in ((3, 1), (4, 1)):
                return GOLD[3] if c.fx == 3 else GOLD[2]  # a coin held in the hands
            if (c.fx, c.fy) == (3, 2):
                return GOLD[1]
            return skin(4 if hsh(c.bx, c.fy, 107) > 0.3 else 3)
        if c.face == "front" and c.fx in (1, 6) or c.face == "back" and c.fx in (1, 6):
            return fur(c.bx, c.fy + 60)
        return cloth(BURGUNDY, c.bx, c.fy, 108, 2, False)

    t.band("mid", mid)
    t.cap("mid", "top", lambda fx, fy, w, d: cloth(BURGUNDY, fx, fy, 109, 2, False))
    t.cap("mid", "bottom", lambda fx, fy, w, d: cloth(BURGUNDY, fx, fy, 110, 1, False))


def goldsmith(t):
    # --- dark felt skullcap, leather headband carrying a brass loupe over the left eye
    def hat(c):
        fy = c.fy
        if fy <= 2:
            return cloth(CHARCOAL, c.bx, fy, 121, 3 if fy == 0 else 2, False)
        if fy == 3:
            return pick(CHARCOAL, 1)
        if fy == 4:
            if c.face == "front" and c.fx == 7:
                return BRASS[1]
            return pick(DARKLEATHER, 2 if c.bx % 3 else 1)
        return None

    t.band("hat", hat)
    t.cap("hat", "top", lambda fx, fy, w, d: CHARCOAL[1] if (fx in (3, 4) and fy in (3, 4)) else cloth(CHARCOAL, fx, fy, 122, 3, False))
    loupe = {(5, 5): BRASS[3], (6, 5): BRASS[4], (7, 5): BRASS[2],
             (4, 6): BRASS[2], (7, 6): BRASS[1],
             (4, 7): BRASS[1], (5, 7): BRASS[0], (6, 7): BRASS[1], (7, 7): BRASS[0]}
    for (fx, fy), col in loupe.items():
        t.put("hat", "front", fx, fy, col)
    t.put("hat", "front", 4, 5, BRASS[2])
    t.put("hat", "left", 0, 5, BRASS[1])  # side of the lens tube
    t.put("hat", "left", 0, 6, BRASS[0])
    # soot smudge on the right cheek
    t.put("hat", "front", 1, 8, SOOT[2])

    # --- heavy leather apron with stitching and a tool pocket, thin gold chain at the neck
    def robe(c):
        f, fx, fy = c.face, c.fx, c.fy
        if f == "front":
            if fy == 0 and fx in (1, 6):
                return DARKLEATHER[2]  # neck strap
            if fy <= 1:
                return None
            if fy <= 17:
                if fy == 17:
                    return LEATHER[0]
                v = cloth(LEATHER, c.bx, fy, 123, 2)
                if fx in (0, 7):
                    v = LEATHER[1]
                if fy == 2:
                    v = LEATHER[3]
                if 9 <= fy <= 12 and fx <= 3:  # pocket
                    v = LEATHER[1] if fy == 9 else (LEATHER[3] if fx in (1, 2) else LEATHER[2])
                    if fy == 9 and fx == 1:
                        v = SILVER[2]  # tweezers poking out
                    if fy == 9 and fx == 2:
                        v = SILVER[1]
                if fy > 12 and hsh(fx, fy, 124) > 0.8:
                    v = SOOT[1]
                return v
            return None
        if fy == 8 and f != "front":
            return DARKLEATHER[2] if c.bx % 2 else DARKLEATHER[1]  # apron ties
        if f == "back" and fy in (9, 10) and fx in (3, 4):
            return DARKLEATHER[1]
        if (f == "right" and fx == 5 or f == "left" and fx == 0) and 2 <= fy <= 17:
            return LEATHER[0] if fy == 17 else LEATHER[1]
        return None

    t.band("robe", robe)
    # gold chain dipping to a small pendant, above the apron bib
    chain = [(1, 0), (2, 1), (3, 2), (4, 2), (5, 1), (6, 0)]
    for fx, fy in chain:
        t.put("robe", "front", fx, fy, GOLD[3] if (fx + fy) % 2 else GOLD[2])
    t.put("robe", "front", 3, 3, GOLD[4])
    t.put("robe", "front", 4, 3, GOLD[1])
    t.cap("robe", "top", lambda fx, fy, w, d: (GOLD[2] if fy == 0 and fx in (1, 6) else None))
    rolled_sleeve(t, CHARCOAL, cuff_row=3, soot=True)


def minstrel(t):
    # --- crimson cap with an upturned brim and a long pale feather sweeping back
    def hat(c):
        fy = c.fy
        if fy <= 2:
            return cloth(CRIMSON, c.bx, fy, 141, 3 if fy == 0 else 2, False)
        if fy == 3:
            return pick(CRIMSON, 4 if c.bx % 2 else 3)  # upturned brim
        if fy == 4:
            return CRIMSON[1]
        return None

    t.band("hat", hat)
    t.cap("hat", "top", lambda fx, fy, w, d: cloth(CRIMSON, fx, fy, 142, 3 if fy > 2 else 2, False))
    # feather: from the brim on the villager's left, sweeping up and back
    feather = [(1, 3, 1), (2, 2, 2), (3, 2, 3), (4, 1, 2), (5, 1, 3), (6, 0, 3), (7, 0, 2)]
    for fx, fy, k in feather:
        t.put("hat", "left", fx, fy, FEATHER[k])
        if fy + 1 <= 3:
            t.put("hat", "left", fx, fy + 1, FEATHER[k - 1] if k > 1 else FEATHER[0])
    t.put("hat", "left", 0, 3, GOLD[2])  # pin
    t.put("hat", "left", 0, 4, GOLD[1])
    for fy, k in ((3, 2), (2, 3), (1, 2)):
        t.put("hat", "top", 7, 7 - fy - 3, FEATHER[k])
    t.put("hat", "top", 7, 0, FEATHER[3])
    t.put("hat", "top", 7, 1, FEATHER[2])
    t.put("hat", "back", 0, 0, FEATHER[2])  # tip curling over the back
    t.put("hat", "back", 0, 1, FEATHER[1])
    # the plume sticks out of the silhouette on the brim plane, sweeping back past the head
    plume = [(12, 6, 1), (12, 5, 2), (13, 4, 3), (13, 3, 2), (14, 2, 3), (14, 1, 2), (15, 0, 1), (13, 5, 0), (14, 3, 1)]
    for rx, ry, k in plume:
        t.set(RIM_TOP[0] + rx, RIM_TOP[1] + ry, FEATHER[k])
        t.set(RIM_UNDER[0] + 15 - rx, RIM_UNDER[1] + ry, FEATHER[max(0, k - 1)])

    # --- parti-coloured tunic (teal | mustard), dagged hem, belt, lute on the back
    def robe(c):
        f, fx, fy = c.face, c.fx, c.fy
        left = c.d > 0
        ramp = MUSTARD if left else TEAL
        dag = 13 + (1 if (c.bx % 3) == 1 else 0)
        if fy > dag:
            return None
        if fy == 8:
            if f == "front" and fx in (3, 4):
                return BRASS[3] if fx == 3 else BRASS[1]
            return LEATHER[1] if c.bx % 2 else LEATHER[0]
        if fy >= dag - 1:
            return pick(ramp, 1 if fy == dag else 3)
        if f == "front" and fy == 0 and 2 <= fx <= 5:
            return pick(ramp, 1)  # neckline
        return cloth(ramp, c.bx, fy, 143, 2)

    t.band("robe", robe)
    # lute strap across the chest: villager's left shoulder to right hip, then back up
    for fy in range(0, 8):
        fx = 7 - fy
        t.put("robe", "front", fx, fy, LEATHER[2] if fy % 2 else LEATHER[3])
    for fy in range(0, 8):
        t.put("robe", "back", 7 - fy, fy, LEATHER[2] if fy % 2 else LEATHER[3])
    t.put("robe", "right", 5, 8, LEATHER[2])
    # lute body on the back (pear shaped), neck rising to the shoulder
    lute = [
        "....##..",
        "...####.",
        "..######",
        "..######",
        ".#######",
        ".#######",
        ".#######",
        "..######",
        "...####.",
    ]
    for ly, row in enumerate(lute):
        for lx, ch in enumerate(row):
            if ch != "#":
                continue
            fy = 9 + ly
            cx = lx - 4.5
            col = WOOD[3] if (lx % 2 == 0) else WOOD[2]
            if lx in (1, 2) and row[lx - 1] == ".":
                col = WOOD[1]
            if lx == 7 or ly == len(lute) - 1:
                col = WOOD[1]
            if (lx, ly) in ((4, 3), (5, 3), (4, 4), (5, 4)):
                col = WOOD[0] if (lx + ly) % 2 else (40, 22, 12)  # sound hole rose
            if ly == 6 and 3 <= lx <= 6:
                col = DARKLEATHER[1]  # bridge
            if fy <= 19:
                t.put("robe", "back", lx, fy, col)
    for fy in range(1, 9):  # neck with strings
        t.put("robe", "back", 5, fy, WOOD[1])
        t.put("robe", "back", 4, fy, WOOD[0] if fy < 3 else (226, 220, 200))
    t.put("robe", "back", 4, 0, WOOD[0])
    t.put("robe", "back", 5, 0, WOOD[1])
    t.put("robe", "back", 4, 1, (226, 220, 200))
    t.cap("robe", "top", lambda fx, fy, w, d: (WOOD[0] if fx in (4, 5) and fy == 5 else
                                                LEATHER[2] if fx == fy + 1 else
                                                cloth(MUSTARD if fx < 4 else TEAL, fx, fy, 144, 2, False)))
    t.band("body", lambda c: (pick(LINEN, 3) if c.face == "front" and c.fy < 3 else None))

    # slashed puff sleeves (teal with mustard), dark tight forearm, bare hand
    def arm(c):
        if c.fy <= 2:
            if c.bx % 2 == 0:
                return pick(MUSTARD, 3 if c.fy == 1 else 2)
            return pick(TEAL, 3 if c.fy == 1 else 2)
        if c.fy == 3:
            return TEAL[0]
        if c.fy <= 6:
            return cloth(TEAL, c.bx, c.fy, 145, 1, False)
        return skin(4 if c.face == "front" else 3)

    t.band("arm", arm)
    t.cap("arm", "top", lambda fx, fy, w, d: MUSTARD[3] if (fx + fy) % 2 else TEAL[3])
    t.cap("arm", "bottom", lambda fx, fy, w, d: skin(4 if (fx + fy) % 3 else 3))
    t.band("mid", lambda c: (TEAL[1] if c.face in ("right", "left") else
                             skin(4 if hsh(c.bx, c.fy, 146) > 0.3 else 3) if c.face == "front" and 2 <= c.fx <= 5 else
                             cloth(TEAL, c.bx, c.fy, 147, 1, False)))
    t.cap("mid", "top", lambda fx, fy, w, d: TEAL[2])
    t.cap("mid", "bottom", lambda fx, fy, w, d: TEAL[0])
    # pointed red shoes below the robe
    def leg(c):
        if c.fy < 9:
            return None
        return CRIMSON[1] if c.fy == 11 else pick(CRIMSON, 2 if (c.bx + c.fy) % 3 else 1)

    t.band("leg", leg)
    t.cap("leg", "bottom", lambda fx, fy, w, d: CRIMSON[0])


PROFESSIONS = {
    "baker": (baker, "full"),
    "innkeeper": (innkeeper, "full"),
    "herbalist": (herbalist, "full"),
    "beekeeper": (beekeeper, "full"),
    "moneychanger": (moneychanger, "full"),
    "goldsmith": (goldsmith, "full"),
    "minstrel": (minstrel, "full"),
}

# --------------------------------------------------------------------------- zombie variant
ZOMBIE_SKIN = dict(zip(SKIN, ZSKIN))
ZOMBIE_SKIN[FLOUR] = (176, 186, 160)
for _h, _z in zip(SKIN, ZSKIN):  # sooty goldsmith skin
    for _t in (0.55, 0.6):
        ZOMBIE_SKIN[mix(_h, SOOT[0], _t)] = mix(_z, SOOT[0], _t)


def zombify(img, seed):
    """Like vanilla: skin turns rotten green, the hand end of the arm is cleared (the zombie
    arm is longer), and the clothes pick up a little grime and a few torn pixels."""
    z = img.copy()
    px = z.load()
    for y in range(64):
        for x in range(64):
            r, g, b, a = px[x, y]
            if not a:
                continue
            c = (r, g, b)
            if c in ZOMBIE_SKIN:
                px[x, y] = ZOMBIE_SKIN[c] + (255,)
                continue
            if c in ((196, 104, 96),):  # rosy cheeks fade
                px[x, y] = (0, 0, 0, 0)
                continue
            n = hsh(x, y, seed)
            if y >= 44 and n > 0.965:  # torn cloth on the robe
                px[x, y] = (0, 0, 0, 0)
            elif n > 0.85:
                g2 = mix(c, (58, 66, 40), 0.3)
                px[x, y] = g2 + (255,)
            else:
                px[x, y] = mix(c, (70, 74, 60), 0.08) + (255,)
    for y in range(22, 26):
        for x in range(52, 56):
            px[x, y] = (0, 0, 0, 0)
    return z


# ------------------------------------------------------------------------- used UV regions
def used_mask():
    m = [[False] * 64 for _ in range(64)]

    def rect(x, y, w, h):
        for yy in range(y, y + h):
            for xx in range(x, x + w):
                m[yy][xx] = True

    for part, ((u, v), ws, h, top, bot) in PARTS.items():
        rect(u, v, sum(ws), h)
        rect(top[0], top[1], ws[1], ws[0])
        rect(bot[0], bot[1], ws[1], ws[0])
    rect(30, 47, 34, 17)  # hat rim
    rect(24, 0, 8, 6)  # nose
    return m


def main():
    mask = used_mask()
    for name, (paint, hat) in PROFESSIONS.items():
        t = Tex()
        paint(t)
        for y in range(64):
            for x in range(64):
                assert not t.get(x, y)[3] or mask[y][x], f"{name}: pixel outside UV at {x},{y}"
        for folder, img in (("villager", t.img), ("zombie_villager", zombify(t.img, len(name) * 31 + 7))):
            out = os.path.join(TEX, folder, "profession")
            os.makedirs(out, exist_ok=True)
            p = os.path.join(out, name + ".png")
            img.save(p)
            meta = p + ".mcmeta"
            if hat != "none":
                with open(meta, "w", encoding="utf-8") as f:
                    json.dump({"villager": {"hat": hat}}, f)
                    f.write("\n")
            elif os.path.exists(meta):
                os.remove(meta)
        print("wrote", name)


if __name__ == "__main__":
    main()
