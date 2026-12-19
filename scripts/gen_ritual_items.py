"""The Ritual Circles' boss loot (com.mechanical.ritual.items.RitualItems; docs/ritual-circles-plan.md phase 6):

- 16x16 item sprites for the 18 uniques and the 30 boss drops (2 materials, 2 curios, 1 trophy per boss), drawn in the
  pixel style of scripts/riftitem_art.py (outline '1', ramp '1'..'5' dark to light, light from the upper left), one theme
  per boss: ice (Hoarwight), gold and sand (Sun-Scoured King), heartwood and rot (Rootmother), bog (Drowned Mother),
  stone and molten core (Stonehewn), bone and chalk (Barrow King). Weapons are built along the diagonal (diagonal()),
  cloaks on one fanning-fold body (cloak()), coins on coin_rows(); a finish pass tints every outline from what it holds
  (lighter toward the light) and grains matte things. Animated (ANIM: a glint sweep or a slow pulse, .mcmeta written):
  Rime Edge, Glasswind Blade, Heart of Winter, Heartwood Charm, Lantern of the Drowned, Heartstone Amulet, Crown of the
  Mound, all six trophies and the Chiselled Rune Stone
- the five cloaks' cape (textures/entity/cloak/<id>.png) and humanoid equipment layer, recoloured from the Otter Fur Cape's
- models (weapons handheld), item definitions, equipment assets, lang (en_us), tags: mechanical:ritual_boss_drops/<group>
  (+ <group>_material, what the boss's uniques are repaired with), mechanical:ritual_uniques/<slot>, and the uniques added to
  the slot tags (equipment/*), mechanical:gem_tools (weapons, one gem), minecraft:swords/axes/chest_armor
- a contact sheet of every sprite, x8, in build/ritual_items_sheet.png

Usage: python scripts/gen_ritual_items.py. Deterministic.
"""
import json
import sys
from pathlib import Path

from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
from riftitem_art import X, ramp, rgb, GOLD, BONE  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TEX = A / "textures"
M = "mechanical:"

# ---------------------------------------------------------------- palettes
ICE = ramp("0c1e36", "1c4670", "3a80b4", "8acaee", "eefcff")
GLASS = ramp("3a1c06", "86460e", "cc8424", "f2c45c", "fff4c8")
HEARTWOOD = ramp("1a0e08", "3c2214", "6a3e22", "9c6436", "d09a5a")
BOGSTEEL = ramp("07120c", "182c20", "365242", "66886c", "b2d0ac")
BOG = ramp("0a160e", "1a3020", "2e4e30", "52784a", "94b878")
STONE = ramp("121216", "2a2a32", "4a4a54", "787882", "b4b4be")
GRAVE = ramp("0e120e", "2a322c", "525c54", "8a9488", "c6cebe")
CHALK = ramp("38342e", "6c665a", "a6a090", "d6d2c4", "f8f6ee")
BRONZE = ramp("2a1608", "5a3414", "8a5a28", "b8843c", "e8c070")
LINEN = ramp("3a2a18", "7a6040", "b49c74", "dccaa0", "f6ecd2")
RUST = ramp("1e0c06", "4a2210", "7a3e1c", "a86030", "d49058")
FLESH = ramp("1a0408", "400a14", "6e1420", "9e2a30", "d0605a")
SALT = ramp("3a3a40", "7a7c84", "b8bcc4", "e2e6ec", "ffffff")
LEAF = ramp("1a1006", "3e2a10", "6a4a1c", "9a6e2a", "c89a48")

EXTRA = {k: rgb(v) for k, v in {
    "d": "2c5c8c", "f": "a8dcf4", "F": "e8fbff",          # ice
    "e": "3e6e26", "E": "86b848",                          # moss and leaf
    "o": "4e321c", "O": "8a5e34",                          # haft wood
    "s": "b8904a", "S": "ecd496",                          # sand wrap
    "p": "4a9a36", "P": "b8f070", "u": "16302a",           # bog glow, deep bog glass
    "n": "3a342a", "N": "6a5a44",                          # rusted iron
    "x": "8a4a1e", "c": "e6e0cc", "z": "5a1a10",           # rust, chalk, dried blood
}.items()}

BAD = []
SPRITES = {}
LETTERS = {}   # name -> 16 rows of letters, what every pixel was drawn as (the finish pass and the animations read it)
GRAIN = {}     # name -> how much matte grain the finish pass lays on
ANIM = {}      # name -> (kind, args): built in animate() from the finished sprite
GLOW = set("wFyYRtTPpHVfS")  # letters that are light, not matter: no grain on them


def outlined(rows):
    """Every clear pixel that touches a drawn one (4 ways) becomes outline '1'."""
    g = [list(r.ljust(16, ".")[:16]) for r in rows] + [["."] * 16] * (16 - len(rows))
    out = [r[:] for r in g]
    for y in range(16):
        for x in range(16):
            if g[y][x] == "." and any(0 <= x + dx < 16 and 0 <= y + dy < 16 and g[y + dy][x + dx] != "."
                                      for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                out[y][x] = "1"
    return ["".join(r) for r in out]


def draw(name, rows, pal, mirror=False, grain=0.0, ol=False, shade=True):
    """Rows of 16 (or 8 mirrored to 16) letters; '.' is clear. ol: draw only the inside, the outline is found.
    A mirrored sprite gets its right side a step darker (shade), so the light still comes from the upper left."""
    pal = X | EXTRA | pal
    if mirror:
        rows = [r + r[::-1] for r in rows]
        if shade:
            rows = [r[:10] + r[10:].translate(str.maketrans("543", "432")) for r in rows]
    if ol:
        rows = outlined(rows)
    if len(rows) != 16 or any(len(r) != 16 for r in rows):
        BAD.append((name, len(rows), [(i, len(r)) for i, r in enumerate(rows) if len(r) != 16]))
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    letters = [list(r.ljust(16, ".")[:16]) for r in rows[:16]]
    for y, row in enumerate(letters):
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), pal[ch])
    SPRITES[name], LETTERS[name], GRAIN[name] = img, letters, grain
    return img


def dots(name, pts, pal=None):
    """Single pixels laid over a sprite: (x, y, letter)."""
    pal = X | EXTRA | (pal or {})
    for x, y, ch in pts:
        SPRITES[name].putpixel((x, y), pal[ch])
        LETTERS[name][y][x] = ch


def diagonal(cell):
    """A long thing along the 45-degree line from the lower left to the upper right: cell(x, y, t, s) -> letter or None,
    t = x - y runs along it (tip up right), s = x + y - 15 across it (below 0 is the upper left side, toward the light)."""
    return outlined(["".join(cell(x, y, x - y, x + y - 15) or "." for x in range(16)) for y in range(16)])


N8 = [(dx, dy) for dx in (-1, 0, 1) for dy in (-1, 0, 1) if dx or dy]


def finish(name):
    """The outline takes the colour of what it holds (darker where it faces away from the light, lighter where the light
    falls on it), lines inside a sprite soften, and matte things get a fine grain."""
    img, L, grain = SPRITES[name], LETTERS[name], GRAIN[name]
    src, out = img.load(), img.copy()
    px = out.load()

    def solid(x, y):
        return 0 <= x < 16 and 0 <= y < 16 and src[x, y][3] > 0

    for y in range(16):
        for x in range(16):
            if not solid(x, y):
                continue
            if L[y][x] == "1":
                nb = [src[x + dx, y + dy] for dx, dy in N8 if solid(x + dx, y + dy) and L[y + dy][x + dx] != "1"]
                if not nb:
                    continue  # a cord or a line of its own: keep it
                r, g, b = (sum(c[i] for c in nb) / len(nb) for i in range(3))
                lit = not solid(x - 1, y) or not solid(x, y - 1)
                dark = not solid(x + 1, y) or not solid(x, y + 1)
                f = 0.36 if lit and not dark else 0.11 if dark and not lit else 0.2 if lit or dark else 0.24
                px[x, y] = (min(255, int(r * f * 0.9)), min(255, int(g * f * 0.95)), min(255, int(b * f * 1.15 + 8)), 255)
            elif grain and L[y][x] not in GLOW:
                h = (x * 73856093 ^ y * 19349663 ^ sum(map(ord, name)) * 83492791) % 7 - 3
                k = 1 + grain * h / 3
                c = src[x, y]
                px[x, y] = (*(max(0, min(255, int(v * k))) for v in c[:3]), c[3])
    SPRITES[name] = out


def pulse(name, letters, target, levels, time, interpolate=True):
    """letters breathe toward target colour (or brighten if target is None) by each level in turn."""
    ANIM[name] = ("pulse", (letters, target, levels, time, interpolate))


def sweep(name, letters, axis, steps, idle, time=1, light="ffffff"):
    """A glint running across the given letters: band where axis(x, y) == step, held still for idle ticks between runs."""
    ANIM[name] = ("sweep", (letters, axis, steps, idle, time, light))


def mix(c, t, k):
    return tuple(int(c[i] + (t[i] - c[i]) * k) for i in range(3)) + (c[3],)


def animate(name):
    """-> (frames, mcmeta animation dict) for an animated sprite."""
    kind, a = ANIM[name]
    base, L = SPRITES[name], LETTERS[name]
    if kind == "pulse":
        letters, target, levels, time, interp = a
        frames = []
        for k in levels:
            f = base.copy()
            for y in range(16):
                for x in range(16):
                    if L[y][x] in letters:
                        c = base.getpixel((x, y))
                        t = rgb(target) if target else (255, 255, 255)
                        f.putpixel((x, y), mix(c, t, k) if k >= 0 else mix(c, (0, 0, 0), -k))
            frames.append(f)
        return frames, {"frametime": time, "interpolate": interp}
    letters, axis, steps, idle, time, light = a
    frames = [base]
    for st in steps:
        f = base.copy()
        for y in range(16):
            for x in range(16):
                d = axis(x, y) - st
                if L[y][x] in letters and d in (0, 1, -1):
                    f.putpixel((x, y), mix(base.getpixel((x, y)), rgb(light), 0.7 if d == 0 else 0.3))
        frames.append(f)
    return frames, {"frametime": time, "frames": [{"index": 0, "time": idle}] + list(range(1, len(frames)))}


# ================================================================ uniques: weapons (no loose pixels: in the hand every one is a floating cube)
def rime(x, y, t, s):  # a broad blade of blue ice, frost spikes along its back, a guard of ice, a crystal pommel
    if -2 <= t <= 13:
        lo, hi = (-2, 1) if t <= 9 else (-1, 1) if t <= 11 else (-1, 0)
        if lo <= s <= hi:
            return {-2: "F", -1: "5", 0: "4" if t % 4 else "f", 1: "3"}[s] if t < 12 else "F" if s < 0 else "4"
        if t in (1, 5, 9) and s == 2:
            return "f"
        if t in (2, 6) and s == 3:
            return "F"
    if t in (-4, -3) and abs(s) <= 4:
        return "w" if s == 0 else "F" if abs(s) == 4 else "f" if s < 0 else "d"
    if -9 <= t <= -5 and s == 0:
        return "d" if t % 4 == 3 else "i"
    if -12 <= t <= -10 and abs(s) <= 1:
        return "f" if t == -11 else "F" if s < 0 else "d"
    if t == -13 and s == 0:
        return "F"


def glasswind(x, y, t, s):  # a slim curved blade of wind-fused amber glass, light caught inside, gold guard, sand-wrapped grip
    if -2 <= t <= 12:
        lo = -2 if 3 <= t <= 9 else -1 if t <= 11 else 0
        hi = 1 if t <= 10 else 0
        if lo <= s <= hi:
            if s == 0 and t in (1, 5, 9):
                return "Y"
            return {-2: "Y", -1: "5", 0: "4", 1: "3"}[s]
    if t in (-4, -3) and abs(s) <= 3:
        return "t" if s == 0 else "H" if s < 0 else "G"
    if t == -2 and abs(s) == 3:
        return "G"  # the guard's ends curl up toward the blade
    if -9 <= t <= -5 and s == 0:
        return "S" if t % 4 == 3 else "s"
    if -12 <= t <= -10 and abs(s) <= 1:
        return "t" if t == -11 else "H" if s < 0 else "G"


def barrow(x, y, t, s):  # a broad pitted grave sword, chalk runes down its fuller, a bone guard and grip
    if -2 <= t <= 13:
        lo, hi = (-2, 1) if t <= 10 else (-1, 1) if t <= 11 else (-1, 0)
        if t in (4, 9) and s == -2:
            return None  # notched
        if lo <= s <= hi:
            if s == 0 and t in (1, 5):
                return "c"
            if (t, s) in ((7, 1), (2, -1), (11, 0)):
                return "x"
            return {-2: "5", -1: "4", 0: "3", 1: "2"}[s] if t < 12 else "5" if s < 0 else "3"
    if t in (-4, -3) and abs(s) <= 4:
        return "C" if s < 0 else "B" if s < 3 else "b"
    if -9 <= t <= -5 and s == 0:
        return "B" if t % 4 == 3 else "b"
    if -12 <= t <= -10 and abs(s) <= 1:
        return "k" if t == -11 else "C" if s < 0 else "B"


def bog(x, y, t, s):  # a short wavy blade of black-green bog steel sweating poison, a reed grip, a bog-pearl pommel
    if -3 <= t <= 9:
        w = t % 4
        lo, hi = (-2, 0) if w in (0, 1) else (-1, 1)
        if t >= 8:
            lo, hi = -1, 0
        if lo <= s <= hi:
            if s == 0 and t in (1, 5):
                return "P"  # the poison runs in its fuller
            return {-2: "5", -1: "4", 0: "3", 1: "2"}[s]
        if (t, s) in ((2, 2), (1, 3)):
            return "P" if s == 2 else "p"  # a drop gathering on the back
    if t in (-5, -4) and abs(s) <= 2:
        return "J" if s < 0 else "I"
    if -10 <= t <= -6 and s == 0:
        return "E" if t % 4 == 1 else "e"
    if -13 <= t <= -11 and abs(s) <= 1:
        return "P" if t == -12 else "w" if s < 0 else "p"


draw("rime_edge", diagonal(rime), ICE)
draw("glasswind_blade", diagonal(glasswind), GLASS)
draw("barrowblade", diagonal(barrow), GRAVE, grain=0.08)
draw("bogbound_dagger", diagonal(bog), ramp("0e1c14", "24402e", "4a7058", "7aa486", "c0e0c4"))
draw("rootbite_axe", [  # a big bearded head of dark heartwood, its edge hardened amber sap, moss on it, roots binding it to the haft
    "................",
    ".....Y544.......",
    "...Yy54433..Oo..",
    "..Yy5443E32Oo...",
    "..y5443322eo....",
    "..y544322Oo.....",
    "..y54e32eo......",
    "..Y543.Oo.......",
    "..y54.Oo........",
    "...y.Oo.........",
    "....Oo..........",
    "...Oe...........",
    "..Oo............",
    ".Oo.............",
    ".oo.............",
    "................"], HEARTWOOD, ol=True, grain=0.06)


def maul_rows():
    """A great block of stone across the top of a long haft (head along (1,1), haft along (1,-1)), molten down its middle."""
    def head(x, y):
        a, b = (x - 10) + (y - 5), (x - 10) - (y - 5)
        return abs(a) <= 7 and -3 <= b <= 3

    def haft(x, y):
        a, b = (x - 10) + (y - 5), (x - 10) - (y - 5)
        return a in (-1, 0) and -24 <= b <= -3

    g = [["."] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            a, b = (x - 10) + (y - 5), (x - 10) - (y - 5)
            if head(x, y):
                if b in (0, -1) and abs(a) <= 4:
                    g[y][x] = "Y" if abs(a) <= 1 else "y" if abs(a) <= 3 else "R"
                elif (a, b) in ((-3, 1), (2, 2), (3, -2), (-2, -2)):
                    g[y][x] = "R"  # cracks running off the molten heart
                elif abs(a) >= 6:  # the iron bands at both ends
                    g[y][x] = "J" if b > 0 else "I"
                else:
                    g[y][x] = "5" if b >= 2 and a < 0 else "4" if b >= 1 else "3" if b >= -1 else "2"
            elif haft(x, y):
                grip = b <= -16
                g[y][x] = ("M" if a == 0 else "m") if grip else ("O" if a == -1 else "o")
    return outlined(["".join(r) for r in g])


draw("colossus_maul", maul_rows(), STONE, grain=0.08)

sweep("rime_edge", set("F54f3w"), lambda x, y: x - y, range(-2, 15), 70)
sweep("glasswind_blade", set("Y543"), lambda x, y: x - y, range(-2, 14), 90, light="fff4c8")

# ================================================================ uniques: cloaks (each its own cut, cloth and trim; left halves mirrored)
FOLDS = ((0.18, "4"), (0.34, "5"), (0.48, "3"), (0.6, "2"), (0.78, "4"), (0.9, "3"), (9, "2"))  # (out to, shade): fanning folds


def cloak(top, y1=13, w0=3.5, w1=7.2, hem=(), bands=None, spots=()):
    """Left halves. top: the collar or hood rows; then the body flares from half-width w0 to w1 down to row y1, its folds
    fanning out from the shoulders; hem: rows below it; bands: row -> two letters a cloth band alternates; spots: (x, y, letter)."""
    y0 = len(top)
    rows = list(top)
    for y in range(y0, y1 + 1):
        hw = w0 + (w1 - w0) * ((y - y0) / max(1, y1 - y0)) ** 0.7
        row = ""
        for x in range(8):
            u = (7.5 - x) / hw
            row += "." if u > 1 else next(c for lim, c in FOLDS if u <= lim)
        rows.append(row)
    rows += list(hem)
    rows += ["........"] * (16 - len(rows))
    rows = [list(r) for r in rows]
    for y, ab in (bands or {}).items():
        for x in range(8):
            if rows[y][x] != ".":
                rows[y][x] = ab[x % 2]
    for x, y, c in spots:
        rows[y][x] = c
    return ["".join(r) for r in rows]


draw("hoarfrost_mantle", cloak([  # heavy ice-blue cloth under a thick white fur collar, icicles along the hem
    "........",
    "........",
    "......WW",
    "....WWKW",
    "...WKWWW",
    "..WKWWKt"], y1=12, w0=4.5, hem=[
    ".f4f3f4f",
    ".F.F..F.",
    ".F......"]), ICE | {"W": rgb("f4fcff"), "K": rgb("b4d4e8")}, mirror=True, ol=True, grain=0.05)

draw("mirage_cloak", cloak([  # a hooded desert cloak of sun-gold, turquoise bands, a sun clasp, a tattered hem
    "........",
    "......55",
    ".....554",
    ".....543",
    "....5443"], y1=12, w0=3.5, hem=[
    ".tTt.TtT",
    "..t...T.",
    ], bands={5: "tT", 11: "tT"}, spots=[(7, 5, "Y")]), GLASS, mirror=True, ol=True, grain=0.05)

draw("sapling_cloak", cloak([  # living green, a collar of fresh leaves and a twig clasp, the hem grown out into leaf points
    "........",
    "........",
    "....E..E",
    "...EEeEE",
    "..EeEEOO"], y1=12, w0=4, hem=[
    ".E3E4E3E",
    ".E.E.E.E",
    ], spots=[(4, 7, "E"), (2, 9, "E"), (5, 10, "e"), (3, 12, "E"), (6, 6, "e")]),
    BOG | {"O": rgb("8a5e34")}, mirror=True, ol=True, grain=0.05)

draw("mire_cloak", cloak([  # black-green, wet through, a drooping hood, a bog-glow clasp, the hem hanging in dripping strands
    "........",
    "........",
    "......34",
    ".....344",
    "....3443"], y1=11, w0=3, hem=[
    ".2.3.4.4",
    ".2.2.3.4",
    ".p.2.p.3",
    "...p...p"], spots=[(7, 5, "P"), (4, 8, "u"), (2, 10, "e"), (5, 11, "e"), (3, 6, "u")]),
    ramp("08120c", "142418", "28422a", "426040", "7a9a5c"), mirror=True, ol=True, grain=0.06)

draw("chalk_pale_shroud", cloak([  # a hooded burial shroud of chalk-white linen wound in bands, an old gold pin, torn into strips
    "........",
    "......43",
    ".....432",
    ".....322",
    "....4322"], y1=12, w0=3.5, hem=[
    ".24.3.44",
    ".2..3..4",
    "....2...",
    ], bands={9: "23"}, spots=[(7, 5, "H"), (3, 7, "2"), (4, 8, "2"), (5, 9, "2"), (6, 10, "2")]),
    CHALK, mirror=True, ol=True, grain=0.06)

# ================================================================ uniques: charms, ring, neck
draw("heart_of_winter", [  # a heart of faceted ice, a cold light deep in it, on a silver loop
    ".......J",
    "......I.",
    "..FF54..",
    ".F55443.",
    ".F5f4433",
    ".5fF4d33",
    ".54f3332",
    "..4433d2",
    "..44332d",
    "...4332d",
    "....432d",
    ".....32d",
    "......2d",
    ".......d",
    "........",
    "........"], ICE, mirror=True, ol=True, shade=False)
dots("heart_of_winter", [(3, 4, "w"), (7, 6, "T"), (8, 6, "T"), (7, 7, "t"), (8, 5, "t")])
sweep("heart_of_winter", set("F5f4d3wTt2"), lambda x, y: x + y, range(2, 26), 80, time=1)

draw("scarab_signet", [  # a gold signet with a turquoise scarab for its seal
    "................",
    ".......HH.......",
    "......tTTt......",
    ".....tTtwTt.....",
    ".....tTtTTt.....",
    ".....tutTtu.....",
    "......uttu......",
    "...GHH1111GGG...",
    "..H4.......3G...",
    ".H4.........3G..",
    ".G4.........3G..",
    ".G3.........2G..",
    "..G3.......2g...",
    "...GG3...3gg....",
    ".....Gggg2......",
    "................"], GOLD, ol=True)

draw("heartwood_charm", [  # a knot of heartwood round a warm amber heart, moss on it, loose roots, on a cord
    "......m..m......",
    ".......mm.......",
    "......4554......",
    "....45544433....",
    "...4544yy4432...",
    "..454yYYy43322..",
    "..44yYwYy33222..",
    "..443yYYy32222..",
    "..4433yy33e222..",
    "..4e33333E2222..",
    "...3E322222e2...",
    "....222222o2....",
    "....o2o..2.o....",
    "...o.....o......",
    "................",
    "................"], HEARTWOOD, ol=True, grain=0.07)
pulse("heartwood_charm", set("yYw"), "fff0a0", [0.0, 0.25, 0.55, 0.25], 10)

draw("lantern_of_the_drowned", [  # a rusted deep-water lantern, a green will-o-wisp in its glass, weed hanging off it
    "......JJ........",
    ".....J..J.......",
    "......NN........",
    ".....NnnN.......",
    "....NNnnNN......",
    "....nuuuun......",
    "....nuPPun......",
    "....nPTTPn......",
    "....nPTTPn......",
    "....nuPPun......",
    "....nuuuun......",
    "....NNnnNNe.....",
    ".....NnnN.e.....",
    "......NN..e.....",
    "................",
    "................"], RUST | {"1": rgb("1a1410")}, ol=True, grain=0.05)
dots("lantern_of_the_drowned", [(5, 5, "e"), (9, 9, "e"), (5, 11, "x"), (8, 3, "x")])
ANIM["lantern_of_the_drowned"] = ("pulse", (set("PTu"), "e8ffd0", [0.0, 0.35, 0.1, 0.45, 0.0, -0.25, 0.2, 0.4], 3, True))

def oath_rows():
    """A bronze disc, its rim catching the light at the upper left, two crossed picks stamped on it, hung on a thong."""
    g = [["."] * 16 for _ in range(16)]
    cx, cy = 7.5, 8.5
    for y in range(16):
        for x in range(16):
            dx, dy = x - cx, y - cy
            r = (dx * dx + dy * dy) ** 0.5
            if r > 5.8:
                continue
            light = -(dx + dy)
            if r > 4.8:  # the raised rim
                g[y][x] = "5" if light > 1 else "4" if light > -4 else "3"
            else:  # the sunk field, shadowed under the rim at the upper left
                g[y][x] = "a" if r > 3.9 and light > 2 else "2"
            if (x - y == -1 or x + y == 16) and r < 4.8:
                g[y][x] = "5" if (x - y == -1) == (y < 9) else "4"  # the handles stand up out of the field, the one on top lit
            if x + y == 11 and 3 <= x <= 6 or x - y == 4 and 9 <= x <= 12:
                g[y][x] = "w" if y == 6 else "J"  # the pick heads
    for x, y in ((7, 8), (8, 8)):
        g[y][x] = "Y" if x == 7 else "y"  # a gold fleck where they cross
    for i in range(3):  # the thong
        g[i][3 + i] = g[i][12 - i] = "m"
    return ["".join(r) for r in g]


draw("miners_oath", oath_rows(), BRONZE, ol=True, grain=0.07)
draw("heartstone_amulet", [  # a molten heartstone in a setting of grey stone, on an iron chain
    "..J.........J...",
    "...I.......I....",
    "....J.....J.....",
    ".....I...I......",
    "......NNN.......",
    ".....N333N......",
    "....N3RRR3N.....",
    "...N3RyyyR3N....",
    "...N3RyYyR2N....",
    "...N3RyyyR2N....",
    "....N2RRR2N.....",
    ".....N222N......",
    "......NNN.......",
    "................",
    "................",
    "................"], STONE | {"N": rgb("4a4a54")}, ol=True, grain=0.06)
pulse("heartstone_amulet", set("RyY"), "fff0a0", [0.0, 0.2, 0.45, 0.2, 0.0, -0.2], 8)

draw("crown_of_the_mound", [  # a circlet of bone tines on an old gold band, soul-light stones
    "........",
    "........",
    ".......C",
    "...C...C",
    "..CB..CB",
    "..BB..BB",
    ".bBBb.Bb",
    ".bBbb.Bb",
    "11111111",
    "GHGGGGtT",
    "gGHtGGTT",
    "ggGGGGtt",
    "gggggggg",
    "........",
    "........",
    "........"], GOLD, mirror=True, ol=True)
pulse("crown_of_the_mound", set("tT"), "e4fffa", [0.0, 0.3, 0.6, 0.3], 10)

# ================================================================ boss drops
# ---- Cold: the Hoarwight
draw("hoar_shard", [
    "................",
    "..........11....",
    ".........1F41...",
    "........1F431...",
    ".......1F4331...",
    "......1F43321...",
    ".....154w3221...",
    "....15443221....",
    "...1544322 1....".replace(" ", "1"),
    "...1443221......",
    "..1F43221.......",
    "..14332 1.......".replace(" ", "1"),
    ".1433211........",
    ".13221..........",
    "..111...........",
    "................"], ICE)
draw("rimed_bone", [
    "................",
    "...........11...",
    "..........1551..",
    ".........15F41..",
    ".........14Fw1..",
    "........14431...",
    ".......14331....",
    "......14331.....",
    ".....14F31......",
    "....14331.......",
    "..11431.........",
    ".1F441..........",
    ".1w4F1..........",
    "..1541..........",
    "...11...........",
    "................"], BONE)
draw("frozen_tear", [
    "........",
    ".......1",
    "......15",
    "......14",
    ".....154",
    ".....144",
    "....154F",
    "....14Fw",
    "...1544F",
    "...14433",
    "...14333",
    "...13332",
    "....1322",
    ".....122",
    "......11",
    "........"], ICE, mirror=True)
dots("frozen_tear", [(9, 9, "d"), (10, 10, "d"), (6, 8, "w")])
draw("wolf_fang_of_the_north", [
    "................",
    "....111.........",
    "...1aMa1........",
    "...1MaM1........",
    "....1551........",
    "....15541.......",
    ".....15441......",
    ".....154F41.....",
    "......154F41....",
    "......1544F1....",
    ".......15441....",
    ".......14431....",
    "........1431....",
    "........1321....",
    ".........11.....",
    "................"], BONE)
dots("wolf_fang_of_the_north", [(9, 8, "f"), (10, 9, "f"), (11, 7, "w")])
draw("hoarwights_crown", [  # jagged spikes of ice grown through an iron band
    "........",
    "...1....",
    "..151..1",
    "..141.15",
    ".1F41.14",
    ".1431154",
    "1F43114F",
    "14331443",
    "11111111",
    "1JIJIJdJ",
    "1IiIiIIt",
    "11111111",
    ".1f.1F..",
    "..1..1..",
    "........",
    "........"], ICE, mirror=True)
sweep("hoarwights_crown", set("F543wdJIi"), lambda x, y: x + y, range(2, 28), 90)

# ---- Sand: the Sun-Scoured King
draw("fused_glass_shard", [
    "................",
    "................",
    "......111.......",
    ".....15541......",
    "....154Y431.....",
    "...15443y31.....",
    "...144y33321....",
    "..1543333y21....",
    "..14y3332221....",
    "..13332y2221....",
    "...1332221 1....".replace(" ", "1"),
    "....1222211.....",
    ".....1111.......",
    "....s..S........",
    "...S.s....s.....",
    "................"], GLASS)
draw("sun_dried_linen", [  # grave wrappings folded in a stack, bound with twine, a frayed end hanging
    "................",
    "................",
    "................",
    "..111111111111..",
    ".15554m5544441..",
    ".1444m433333321.",
    ".111m1111111111.",
    ".1554m55444441..",
    "..1433m3333321..",
    ".111m11111111111",
    ".15544m544444431",
    ".1433333m3333221",
    ".1222222m2222221",
    "..1111111m1111..",
    ".........m.4.3..",
    "..........3.4..."], LINEN | {"m": rgb("7a4a22")})
draw("scarab_husk", [
    "........",
    "........",
    "......1.",
    ".....1H1",
    "....1Hg1",
    "...1sSs1",
    "..1sS4s1",
    "..1s44s1",
    "..134431",
    "..133331",
    "..123321",
    "...1221 ".replace(" ", "1"),
    "...1.111",
    "..1.....",
    "........",
    "........"], GLASS | {"4": rgb("4a3014"), "3": rgb("3a2410"), "2": rgb("2a180a"), "s": rgb("2a8aa0"), "S": rgb("7ad8e0")}, mirror=True)
draw("salt_crown_fragment", [
    "................",
    "....1...........",
    "...151...1......",
    "...141..151.....",
    "..15411.141.....",
    "..1543111441....",
    "..15433114431...",
    "..143333333321..",
    "..1111111111111.",
    "..1G5GHG5GH4G1..",
    "..1GgGGgGGgG1...",
    "...111111111....",
    "................",
    "................",
    "................",
    "................"], SALT)
draw("sun_scoured_death_mask", [  # beaten gold under a striped headcloth, the sun's rays on the brow, the eyes empty
    "........",
    "..H..H..",
    "..HH.HH.",
    "...55554",
    "..554444",
    ".gG54444",
    ".Gg4kk44",
    ".gG4kkk4",
    ".Gg4z443",
    ".gG43345",
    ".Gg43335",
    "..g433kk",
    "..g34333",
    "...g3333",
    "....g222",
    "........"], GOLD, mirror=True, ol=True, grain=0.05)
sweep("sun_scoured_death_mask", set("H54g3G"), lambda x, y: x + y, range(2, 28), 110, light="fff4c8")

# ---- Forest: the Rootmother
draw("blighted_sap", [
    "................",
    "........1.......",
    ".......1E1......",
    "......1EP1......",
    ".....1e3E31.....",
    "....1e33332 1...".replace(" ", "1"),
    "...1e3P333221...",
    "...1333332221...",
    "..1e33P3322221..",
    "..13333322e221..",
    "..1322222222 1..".replace(" ", "1"),
    "...112222211....",
    "....e.111..e....",
    "..e.......e.....",
    "................",
    "................"], ramp("0e0a04", "2a1e0a", "4a3a14", "7a6a24", "b0a040"))
draw("heartwood_splinter", [
    "...............1",
    "..............15",
    ".............154",
    "............1y41",
    "...........1y431",
    "..........15y31.",
    ".........154y1..",
    "........1543 1..".replace(" ", "1"),
    ".......15y31....",
    "......154y1.....",
    ".....1543 1.....".replace(" ", "1"),
    "....15y31.......",
    "...1543 1.......".replace(" ", "1"),
    "..1431..........",
    ".1321...........",
    ".11............."], HEARTWOOD)
draw("thorn_bundle", [  # thorny twigs tied with a strip of bark
    "................",
    "..1........1....",
    "...1..1...1.....",
    "..1O1.1O.1O1....",
    "...1O1.O1O1.....",
    "....1OoO1O......",
    "..B.1oOoO1.B....",
    "....1OmMo1......",
    "....1mMmM1......",
    "...1oO1oO1......",
    "..1O1.1O.1O.....",
    ".1O1B.1o..1O1...",
    "1o1...1O...1o1..",
    "1.....1.....1...",
    "................",
    "................"], HEARTWOOD)
def wreath_rows():
    """A ring of withered leaves round a twist of vine, a leaf tip poking out every so often, rot eating at some."""
    import math
    g = [["."] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            r, a = math.hypot(dx, dy), (math.degrees(math.atan2(dy, dx)) + 360) % 360
            leaf = int(a // 30)
            tip = abs(a - (leaf * 30 + 15)) < 7 and leaf % 2 == 0
            if 3.4 <= r <= (6.9 if tip else 6.1):
                k = (x * 7 + y * 13) % 11
                lit = -(dx + dy) > -2
                g[y][x] = ("z" if k == 0 and r > 4.2 and (x + y) % 3 == 0 else "o" if r < 4.0
                           else ("E" if lit else "4") if int(a // 15) % 2 else ("4" if lit else "3"))
    return ["".join(r) for r in g]


draw("rotleaf_wreath", wreath_rows(), LEAF | {"e": rgb("5a4a1a"), "E": rgb("8a6a28"), "o": rgb("3e2a10")}, ol=True, grain=0.07)
draw("rootmothers_heartknot", [  # a knot of roots wound round a beating heart of green-gold light
    "..1.......1.....",
    "...1o...o1......",
    "....1O.O1...o...",
    "..o111O1111o....",
    "...1O54433O1....",
    "..1O54PPE33O1...",
    "..154PEEP331o...",
    ".1O4PEwEP321....",
    "..14EPEEP321....",
    "..1O3PEEP2O1....",
    "...1O3PP22O1....",
    "....1O3322O1....",
    "..o.1OOOOO1..o..",
    "...o1o1.1o1.o...",
    "....o.....o.....",
    "................"], HEARTWOOD, grain=0.06)
# a slow heartbeat: two quick swells, then a long rest
ANIM["rootmothers_heartknot"] = ("pulse", (set("PEw"), "f4ffb0", [0.0, 0.45, 0.1, 0.35, 0.0, 0.0, 0.0, -0.15, -0.15, 0.0], 4, True))

# ---- Swamp: the Drowned Mother
draw("bog_pearl", [
    "........",
    "........",
    "........",
    ".....111",
    "....1544",
    "...15F44",
    "...154w3",
    "..154433",
    "..143333",
    "..143332",
    "...13322",
    "...13222",
    "....1122",
    ".....111",
    "........",
    "........"], BOG, mirror=True)
dots("bog_pearl", [(9, 8, "p"), (10, 9, "p"), (8, 10, "P")])
draw("mire_moss", [
    "................",
    "................",
    "................",
    "......1..1......",
    "....1.e1.e1.1...",
    "...1e1Ee1E1e1...",
    "..1eEeEEeEeEe1..",
    "..1E5E4E45E4e1..",
    ".1e4E4e4E44E4e1.",
    ".1e3e3e3e3e3e31.",
    ".1323232323232 1".replace(" ", "1"),
    "..1222222222221.",
    "...1111111111...",
    "....e..e...e....",
    "................",
    "................"], BOG)
draw("leech_heart", [
    "................",
    "......1.........",
    ".....1z1..11....",
    "....111111551...",
    "...1554433441...",
    "..155443333331..",
    "..1543333r3321..",
    "..14333rRr3221..",
    "..143333r32221..",
    "..13333322221...",
    "...1322222211...",
    "....12222211....",
    ".....111211.....",
    ".........1z.....",
    "..........z.....",
    "................"], FLESH)
def coin_rows(stamp, spots="", hole=False, every=9):
    """A struck coin: a rim lit at the upper left, a sunk field; stamp: rows laid over the middle ('.' keeps the field);
    spots: a letter strewn where (x, y) hashes low (verdigris, chalk)."""
    g = [["."] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            r = (dx * dx + dy * dy) ** 0.5
            if r > 6.4:
                continue
            light = -(dx + dy)
            g[y][x] = ("5" if light > 1 else "4" if light > -5 else "3") if r > 5.2 else ("3" if light > -3 else "2")
            if spots and (x * 5 + y * 11 + x * y) % every == 0 and r < 6:
                g[y][x] = spots
    oy, ox = (16 - len(stamp)) // 2, (16 - len(stamp[0])) // 2
    for j, row in enumerate(stamp):
        for i, c in enumerate(row):
            if c != ".":
                g[oy + j][ox + i] = c
    if hole:
        for x, y in ((7, 7), (8, 7), (7, 8), (8, 8)):
            g[y][x] = "."
    return ["".join(r) for r in g]


draw("drowned_coin", coin_rows(["..5555..", ".52..35.", ".5....3.", ".5....3.", ".53..33.", "..3333.."], "p", hole=True),
     BRONZE | {"p": rgb("3a8a6a")}, ol=True, grain=0.07)
dots("drowned_coin", [(4, 11, "P"), (11, 4, "p"), (12, 5, "p"), (3, 10, "p")], {"P": rgb("6ac8a0")})
draw("drowned_mothers_veil", [  # a torn veil of green gauze over a hollow where a face was, a band of bog pearls at the brow
    "........",
    ".....444",
    "....4554",
    "...45544",
    "...cwcwc",
    "..443444",
    "..43u343",
    "..43uu34",
    ".443uuu4",
    ".43u3uuu",
    ".43u3uuu",
    ".Q3u3uu3",
    ".Q3Qu3Qu",
    ".Q.Q3.Q3",
    "...Q..Q.",
    "........"], ramp("0e1a14", "24402e", "3e6448", "6a9074", "aac8b0") | {"Q": rgb("6a9074", 150), "u": rgb("0a140e")},
    mirror=True, ol=True, grain=0.05)
dots("drowned_mothers_veil", [(4, 6, "e"), (11, 9, "e"), (5, 10, "e"), (10, 12, "e")])
pulse("drowned_mothers_veil", set("cw"), "e8ffe8", [0.0, 0.0, 0.4, 0.0], 12)

# ---- Mountain: the Stonehewn
draw("rubble_core", [
    "................",
    "................",
    ".....1111.......",
    "....154431......",
    "...15443321.....",
    "..1544yR3321....",
    "..143yYYR3221...",
    "..1543RYy33221..",
    "..14433R332221..",
    "...143333222 1..".replace(" ", "1"),
    "...1n33322211...",
    "....1122221.....",
    "......1111......",
    "................",
    "................",
    "................"], STONE)
draw("chiselled_rune_stone", [  # a tablet of grey stone, Sowilo cut deep in it and still glowing in the cut, its corners knocked off
    "................",
    "....55555544....",
    "...5444444443...",
    "..544444k44443..",
    "..54444kyY4433..",
    "..5444kyk44433..",
    "..544kyk444333..",
    "..5444kyk44333..",
    "..54444kyk4333..",
    "..544444kyk333..",
    "..44444kyk33332.",
    "..4344kyk333332.",
    "..434kYy3333322.",
    "...33333333222..",
    "....3332222.....",
    "................"], STONE, ol=True, grain=0.08)
pulse("chiselled_rune_stone", set("yY"), "fff0a0", [-0.25, 0.0, 0.3, 0.0], 14)

draw("gargoyle_wing_scrap", [  # a broken stone wing, ribbed like a bat's
    "................",
    ".1..............",
    ".151............",
    ".14511..........",
    ".1435511........",
    "..143545511.....",
    "..1433435451....",
    "...14334335441..",
    "...1433343343 1.".replace(" ", "4"),
    "....1433343332 1".replace(" ", "1"),
    "....14332332221.",
    ".....1322 2121..".replace(" ", "1"),
    "......1211.11...",
    ".......11.......",
    "................",
    "................"], STONE)
draw("old_quarry_chisel", [
    "................",
    "...........111..",
    "..........15541.",
    ".........154431.",
    "........1543 31.".replace(" ", "3"),
    ".......15433 1..".replace(" ", "1"),
    "......1J4311....",
    ".....1JI11......",
    "....1JI1........",
    "...1JI1.........",
    "..1JI1..........",
    ".1nN1...........",
    ".1Nn1...........",
    "1Nn1............",
    "1n1.............",
    ".1.............."], STONE)
draw("stonehewns_face", [  # a slab of stone hewn into a face: a heavy brow, a broken jaw, the eyes still burning
    "........",
    "...44444",
    "..455555",
    ".4554444",
    ".5444444",
    ".42kkk22",
    ".4kyYk45",
    ".43kk445",
    ".4344435",
    ".4344425",
    ".33422kk",
    ".3342k22",
    "..33344k",
    "..332333",
    "...32222",
    "........"], STONE, mirror=True, ol=True, grain=0.08)
dots("stonehewns_face", [(10, 3, "k"), (11, 4, "k"), (11, 5, "2")], STONE)  # a crack across the brow
pulse("stonehewns_face", set("yY"), "fff6c0", [-0.3, 0.0, 0.4, 0.0], 12)

# ---- Plains: the Barrow King
draw("grave_iron", [  # a rusted bar of old grave iron
    "................",
    "................",
    "................",
    "........1111....",
    "......115544 1..".replace(" ", "1"),
    "....11544x4331..",
    "...154x4333321..",
    "..15443x332221..",
    "..1433332x2221..",
    "..1x3332222211..",
    "..13222x22111...",
    "...1222211......",
    "....1111........",
    "................",
    "................",
    "................"], GRAVE)
draw("barrow_chalk", [
    "................",
    "................",
    ".....111........",
    "....15541.......",
    "...1544441......",
    "..15444443111...",
    "..154444433451..",
    "..144433333441..",
    "..143333333331..",
    "...13333b33321..",
    "...1333333322 1.".replace(" ", "1"),
    "....1322222221..",
    ".....11111111...",
    "...c....c.......",
    "................",
    "................"], CHALK)
draw("burial_coin", coin_rows(["2..22..2", "22.22.22", "22222222", "22222222"]),
     ramp("1e1e26", "44464e", "9a9ea6", "c8ccd4", "f4f6fa"), ol=True, grain=0.05)  # old silver struck with the barrow crown
draw("bone_hairpin", [
    "...111..........",
    "..1GHG1.........",
    "..1HtH1.........",
    "..1GHG1.........",
    "...1551.........",
    "....1541........",
    ".....1541.......",
    "......1431......",
    ".......1431.....",
    "........1431....",
    ".........1431...",
    "..........1321..",
    "...........121..",
    "............11..",
    "................",
    "................"], BONE)
draw("barrow_kings_skull", [  # a skull that still wears its crown, chalk in the eye holes
    "...1...1",
    "..1G1.1H",
    "..1H111G",
    "..1ggggg",
    "..115554",
    ".1544444",
    ".1543333",
    "1544kk43",
    "143kkk43",
    "14333334",
    ".143331k",
    "..143333",
    "...14k4k",
    "...13434",
    "....1111",
    "........"], BONE, mirror=True)
dots("barrow_kings_skull", [(5, 8, "t"), (10, 8, "t")])
pulse("barrow_kings_skull", set("t"), "e4fffa", [-0.4, 0.0, 0.5, 0.0], 12)

# ================================================================ data
WEAPONS = ["rime_edge", "glasswind_blade", "rootbite_axe", "bogbound_dagger", "colossus_maul", "barrowblade"]
CLOAKS = {  # cloak -> 5-stop ramp for its cape and body layer
    "hoarfrost_mantle": [(14, 34, 60), (40, 90, 140), (90, 160, 210), (170, 220, 245), (238, 250, 255)],
    "mirage_cloak": [(70, 36, 10), (140, 84, 24), (204, 140, 48), (240, 200, 104), (255, 240, 196)],
    "sapling_cloak": [(16, 34, 16), (34, 64, 30), (60, 104, 44), (100, 150, 64), (160, 200, 110)],
    "mire_cloak": [(8, 18, 12), (20, 38, 26), (36, 60, 38), (60, 90, 56), (100, 130, 80)],
    "chalk_pale_shroud": [(80, 76, 68), (140, 134, 120), (190, 186, 172), (222, 218, 206), (248, 246, 238)],
}
CHARMS, RINGS, NECKS = ["heart_of_winter", "heartwood_charm", "lantern_of_the_drowned", "miners_oath", "crown_of_the_mound"], ["scarab_signet"], ["heartstone_amulet"]
GROUPS = {  # group -> materials, curios, trophy
    "cold": (["hoar_shard", "rimed_bone"], ["frozen_tear", "wolf_fang_of_the_north"], "hoarwights_crown"),
    "sand": (["fused_glass_shard", "sun_dried_linen"], ["scarab_husk", "salt_crown_fragment"], "sun_scoured_death_mask"),
    "forest": (["blighted_sap", "heartwood_splinter"], ["thorn_bundle", "rotleaf_wreath"], "rootmothers_heartknot"),
    "swamp": (["bog_pearl", "mire_moss"], ["leech_heart", "drowned_coin"], "drowned_mothers_veil"),
    "mountain": (["rubble_core", "chiselled_rune_stone"], ["gargoyle_wing_scrap", "old_quarry_chisel"], "stonehewns_face"),
    "plains": (["grave_iron", "barrow_chalk"], ["burial_coin", "bone_hairpin"], "barrow_kings_skull"),
}

NAMES = {
    "rime_edge": "Rime Edge", "hoarfrost_mantle": "Hoarfrost Mantle", "heart_of_winter": "Heart of Winter",
    "glasswind_blade": "Glasswind Blade", "mirage_cloak": "Mirage Cloak", "scarab_signet": "Scarab Signet",
    "rootbite_axe": "Rootbite Axe", "sapling_cloak": "Sapling Cloak", "heartwood_charm": "Heartwood Charm",
    "bogbound_dagger": "Bogbound Dagger", "mire_cloak": "Mire Cloak", "lantern_of_the_drowned": "Lantern of the Drowned",
    "colossus_maul": "Colossus Maul", "miners_oath": "Miner's Oath", "heartstone_amulet": "Heartstone Amulet",
    "barrowblade": "Barrowblade", "chalk_pale_shroud": "Chalk-Pale Shroud", "crown_of_the_mound": "Crown of the Mound",
    "hoar_shard": "Hoar Shard", "rimed_bone": "Rimed Bone", "frozen_tear": "Frozen Tear", "wolf_fang_of_the_north": "Wolf-Fang of the North",
    "hoarwights_crown": "The Hoarwight's Crown",
    "fused_glass_shard": "Fused Glass Shard", "sun_dried_linen": "Sun-Dried Linen", "scarab_husk": "Scarab Husk",
    "salt_crown_fragment": "Salt Crown Fragment", "sun_scoured_death_mask": "Death Mask of the Sun-Scoured King",
    "blighted_sap": "Blighted Sap", "heartwood_splinter": "Heartwood Splinter", "thorn_bundle": "Thorn Bundle",
    "rotleaf_wreath": "Rotleaf Wreath", "rootmothers_heartknot": "The Rootmother's Heartknot",
    "bog_pearl": "Bog Pearl", "mire_moss": "Mire Moss", "leech_heart": "Leech Heart", "drowned_coin": "Drowned Coin",
    "drowned_mothers_veil": "The Drowned Mother's Veil",
    "rubble_core": "Rubble Core", "chiselled_rune_stone": "Chiselled Rune Stone", "gargoyle_wing_scrap": "Gargoyle Wing Scrap",
    "old_quarry_chisel": "Old Quarry Chisel", "stonehewns_face": "The Stonehewn's Face",
    "grave_iron": "Grave Iron", "barrow_chalk": "Barrow Chalk", "burial_coin": "Burial Coin", "bone_hairpin": "Bone Hairpin",
    "barrow_kings_skull": "The Barrow King's Skull",
}
# effect lines: the %s are filled by RitualEffects#args, scaled to the item's ritual level
EFFECTS = {
    "rime_edge": "%s chance to slow the target (Slowness II, %s s)",
    "hoarfrost_mantle": "Keeps out %s of the cold. Whoever strikes you is slowed for %s s",
    "heart_of_winter": "Enemies within %s blocks move slower. You never freeze",
    "glasswind_blade": "Hits cut deep: bleeding for %s s",
    "mirage_cloak": "%s chance to dodge a blow. Keeps the desert heat off",
    "scarab_signet": "A scarab shell takes the next blow, renewed every %s s",
    "rootbite_axe": "Fells trees half as fast again. Every %s. hit roots the target for %s s",
    "sapling_cloak": "Heals %s hearts every %s s on grass or in a forest",
    "heartwood_charm": "Heals %s hearts to you and every friend within %s blocks, every %s s",
    "bogbound_dagger": "Stacking poison for %s s. %s more damage against the poisoned",
    "mire_cloak": "Poison cannot touch you. Water does not slow you",
    "lantern_of_the_drowned": "Breath lasts %sx as long, sight under water, a will-o-wisp lights the way",
    "colossus_maul": "A critical hit stuns for %s s and throws the foe back",
    "miners_oath": "Cave cold does not reach you. Ore shimmers within %s blocks",
    "heartstone_amulet": "No knockback. %s less damage while standing still",
    "barrowblade": "%s more damage against the undead",
    "chalk_pale_shroud": "Undead notice you only from %s of the distance",
    "crown_of_the_mound": "Below half health two skeleton guards fight for you for %s s. Once every %s s",
}
DRAWBACKS = {"heart_of_winter": "Drawback: the cold follows you everywhere", "colossus_maul": "Drawback: a slow, two-handed swing"}
LORE = {
    "hoarwights_crown": "It still frosts the hand that holds it.",
    "sun_scoured_death_mask": "The sun burned his name off it long ago.",
    "rootmothers_heartknot": "Something in it beats, slow as a season.",
    "drowned_mothers_veil": "Wet, though it has not seen water in days.",
    "stonehewns_face": "Its eyes follow you about the room.",
    "barrow_kings_skull": "The crown will not come off.",
}


def w(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def tag_add(path, *values):
    old = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {"replace": False, "values": []}
    old["values"] += [v for v in values if v not in old["values"]]
    w(path, old)


def lum(c):
    return (0.3 * c[0] + 0.59 * c[1] + 0.11 * c[2]) / 255


def recolour(img, stops, lo=0.05, hi=0.9):
    """Every pixel's lightness (stretched lo..hi) onto the colour ramp, alpha kept."""
    out = img.copy()
    px = out.load()
    n = len(stops) - 1
    for x in range(img.width):
        for y in range(img.height):
            c = px[x, y]
            if c[3] == 0:
                continue
            t = max(0.0, min(1.0, (lum(c) - lo) / (hi - lo)))
            k = min(int(t * n), n - 1)
            f = t * n - k
            px[x, y] = (*(round(a + (b - a) * f) for a, b in zip(stops[k], stops[k + 1])), c[3])
    return out


def main():
    if BAD:
        print("rows of the wrong length:", BAD)
    uniques = WEAPONS + list(CLOAKS) + CHARMS + RINGS + NECKS
    drops = [n for g in GROUPS.values() for n in g[0] + g[1] + [g[2]]]
    assert set(SPRITES) == set(uniques + drops), set(SPRITES) ^ set(uniques + drops)
    for name in list(SPRITES):
        finish(name)
        png, meta = TEX / f"item/{name}.png", TEX / f"item/{name}.png.mcmeta"
        if name in ANIM:  # a vertical strip of frames and its .mcmeta
            frames, anim = animate(name)
            strip = Image.new("RGBA", (16, 16 * len(frames)))
            for i, f in enumerate(frames):
                strip.paste(f, (0, 16 * i))
            strip.save(png)
            w(meta, {"animation": anim})
        else:
            SPRITES[name].save(png)
            meta.unlink(missing_ok=True)
        parent = "minecraft:item/handheld" if name in WEAPONS else "minecraft:item/generated"
        w(A / f"models/item/{name}.json", {"parent": parent, "textures": {"layer0": M + "item/" + name}})
        w(A / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": M + "item/" + name}})

    cape, body = Image.open(TEX / "entity/cloak/otter_fur_cape.png").convert("RGBA"), Image.open(TEX / "entity/equipment/humanoid/otter_fur.png").convert("RGBA")
    for name, stops in CLOAKS.items():
        recolour(cape, stops).save(TEX / f"entity/cloak/{name}.png")
        recolour(body, stops).save(TEX / f"entity/equipment/humanoid/{name}.png")
        w(A / f"equipment/{name}.json", {"layers": {"humanoid": [{"texture": M + name}]}})

    # tags
    T = D / "mechanical/tags/item"
    w(T / "ritual_uniques/weapon.json", {"values": [M + n for n in WEAPONS]})
    w(T / "ritual_uniques/cloak.json", {"values": [M + n for n in CLOAKS]})
    w(T / "ritual_uniques/charm.json", {"values": [M + n for n in CHARMS]})
    w(T / "ritual_uniques/ring.json", {"values": [M + n for n in RINGS]})
    w(T / "ritual_uniques/neck.json", {"values": [M + n for n in NECKS]})
    for group, (materials, curios, trophy) in GROUPS.items():
        w(T / f"ritual_boss_drops/{group}.json", {"values": [M + n for n in materials + curios + [trophy]]})
        w(T / f"ritual_boss_drops/{group}_material.json", {"values": [M + n for n in materials]})
    for slot in ("cloak", "charm", "ring", "neck"):  # also listed in gen_equipment.py, which rewrites these
        tag_add(T / f"equipment/{slot}.json", f"#{M}ritual_uniques/{slot}")
    tag_add(T / "gem_tools.json", f"#{M}ritual_uniques/weapon")  # also in gen_gembench.py
    MT = D / "minecraft/tags/item"
    tag_add(MT / "chest_armor.json", f"#{M}ritual_uniques/cloak")
    tag_add(MT / "swords.json", *[M + n for n in WEAPONS if n != "rootbite_axe"])
    tag_add(MT / "axes.json", M + "rootbite_axe")

    lang_path = A / "lang/en_us.json"
    lang = json.loads(lang_path.read_text(encoding="utf-8"))
    lang |= {f"item.mechanical.{k}": v for k, v in NAMES.items()}
    lang |= {f"item.mechanical.{k}.effect": v for k, v in EFFECTS.items()}
    lang |= {f"item.mechanical.{k}.drawback": v for k, v in DRAWBACKS.items()}
    lang |= {f"item.mechanical.{k}.lore": v for k, v in LORE.items()}
    lang |= {"tooltip.mechanical.ritual_level": "Ritual Level %s", "entity.mechanical.crown_guard": "Mound Guard"}
    lang |= {f"tag.item.mechanical.ritual_boss_drops.{g}": f"Ritual Boss Drop ({g.title()})" for g in GROUPS}
    lang |= {f"tag.item.mechanical.ritual_boss_drops.{g}_material": f"Ritual Boss Material ({g.title()})" for g in GROUPS}
    lang |= {f"tag.item.mechanical.ritual_uniques.{s}": f"Ritual Unique ({s.title()})" for s in ("weapon", "cloak", "charm", "ring", "neck")}
    w(lang_path, lang)

    # contact sheet: every sprite x8 on a mid grey, named rows by boss
    order = WEAPONS + list(CLOAKS) + CHARMS + RINGS + NECKS + drops
    cols, s = 10, 8 * 16 + 8
    sheet = Image.new("RGBA", (cols * s, ((len(order) + cols - 1) // cols) * (s + 12)), (78, 78, 84, 255))
    d = ImageDraw.Draw(sheet)
    for i, name in enumerate(order):
        x, y = (i % cols) * s, (i // cols) * (s + 12)
        sheet.alpha_composite(SPRITES[name].resize((128, 128), Image.NEAREST), (x + 4, y + 4))
        d.text((x + 4, y + s - 2), name[:22], fill=(230, 230, 230, 255))
    out = ROOT / "build/ritual_items_sheet.png"
    out.parent.mkdir(exist_ok=True)
    sheet.save(out)
    print(f"ritual items ok: {len(SPRITES)} sprites, sheet {out}")


if __name__ == "__main__":
    main()

