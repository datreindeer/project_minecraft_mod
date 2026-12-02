"""The World Spawn Monument (worldgen/SpawnMonument.java) and its Spawn Spirit (people/SpawnSpirit.java). Writes:
- textures: the Spirit Orb's pulsing light (animated), the Spirit Sigil's carved rune star and its glow (animated), the
  spirit's translucent skin and its full-bright glow
- blockstates, block and item models of spirit_orb and spirit_sigil, block tags (wither/dragon immune), lang
- client/people/SpawnSpiritGeometry.java: the spirit's boxes, which the skins are painted for
The ruin itself is built from the Dolomite family (gen_stone_families.py). Any time after gen_stone_families, before
gen_block_items / gen_advancements.
Run: python scripts/gen_spawn_monument.py            (add --preview <dir> for five-side pictures of the spirit)
"""
import json
import math
import sys
from pathlib import Path

from PIL import Image

from box_paint import Model, java_method, lit, pack, paint, write_java

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TEX = A / "textures"
M = "mechanical:"

# the spirit's light: deep to white, one cool hue
DEEP, MID, LIGHT, PALE, WHITE = (34, 82, 150), (78, 150, 216), (140, 206, 246), (205, 240, 255), (242, 254, 255)
GLOW = (159, 232, 255)  # SpawnSpirit.GLOW
RAMP = [(52, 120, 200), (92, 176, 238), GLOW, (206, 246, 255), WHITE]


def write(path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def save(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def animated(frames, path, frametime, interpolate=True):
    w, h = frames[0].size
    strip = Image.new("RGBA", (w, h * len(frames)), (0, 0, 0, 0))
    for i, f in enumerate(frames):
        strip.paste(f, (0, i * h))
    save(strip, path)
    write(Path(str(path) + ".mcmeta"), {"animation": {"frametime": frametime, "interpolate": interpolate}})


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def hsh(*v):
    n = 0
    for x in v:
        n = (n * 374761393 + int(x) * 668265263 + 1442695041) & 0xFFFFFFFF
        n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) % 1000) / 1000.0


# ---------------------------------------------------------------- the orb

def orb_frames(n=16):
    """A glowing ball seen on every face: white heart, ramp out to a deep rim, two sparks wheeling round, a slow pulse."""
    frames = []
    for f in range(n):
        pulse = 0.5 + 0.5 * math.cos(f / n * 2 * math.pi)
        im = Image.new("RGBA", (16, 16))
        for y in range(16):
            for x in range(16):
                d = math.hypot(x - 7.5, y - 7.5) / 7.0
                level = 4.2 - d * 4.4 + pulse * 0.9 + (hsh(x, y) - 0.5) * 0.5
                # a soft highlight up and to the left, like light caught in glass
                if math.hypot(x - 5.5, y - 5.0) < 1.6:
                    level += 1.0
                im.putpixel((x, y), (*RAMP[max(0, min(4, int(level)))], 255))
        for k in range(2):
            a = f / n * 2 * math.pi + k * math.pi
            sx, sy = round(7.5 + math.cos(a) * 4.2), round(7.5 + math.sin(a) * 4.2)
            im.putpixel((sx, sy), (*WHITE, 255))
        frames.append(im)
    return frames


# ---------------------------------------------------------------- the sigil

def sigil_mask():
    """The rune star: a thin ring, four long points, four short ones, a bright heart. 2 = heart, 1 = line."""
    mask = [[0] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, y - 7.5
            d = math.hypot(dx, dy)
            if 6.1 <= d <= 7.1:
                mask[y][x] = 1
            ax, ay = abs(dx), abs(dy)
            if (ax < 1 and ay < 6.0) or (ay < 1 and ax < 6.0):  # the long points, tapering
                if min(ax, ay) < max(0.6, 1.1 - max(ax, ay) / 6):
                    mask[y][x] = 1
            if abs(ax - ay) < 0.8 and d < 4.0:
                mask[y][x] = 1
            if d < 1.3:
                mask[y][x] = 2
    return mask


def rune_mask():
    """A small rune for the ring round the sigil: a diamond with a bright eye and four ticks out. 2 = eye, 1 = line."""
    mask = [[0] * 16 for _ in range(16)]
    for y in range(16):
        for x in range(16):
            ax, ay = abs(x - 7.5), abs(y - 7.5)
            if 3.0 <= ax + ay <= 4.0:
                mask[y][x] = 1
            if (ax < 0.6 and 5.5 <= ay <= 7.0) or (ay < 0.6 and 5.5 <= ax <= 7.0):
                mask[y][x] = 1
            if ax + ay < 1.2:
                mask[y][x] = 2
    return mask


def sigil_textures(mask=None, name="spirit_sigil", phase=0.0):
    base = Image.open(TEX / "block/polished_dolomite.png").convert("RGBA")
    mask = mask or sigil_mask()
    top = base.copy()
    for y in range(16):
        for x in range(16):
            if mask[y][x]:
                r, g, b, _ = base.getpixel((x, y))
                top.putpixel((x, y), (round(r * 0.55), round(g * 0.58), round(b * 0.66), 255))  # the carved channel
            elif any(0 <= x + ox < 16 and 0 <= y + oy < 16 and mask[y + oy][x + ox] for ox, oy in ((0, -1), (-1, 0))):
                r, g, b, _ = base.getpixel((x, y))
                top.putpixel((x, y), (min(255, r + 14), min(255, g + 14), min(255, b + 14), 255))  # its lit lip
    save(top, TEX / f"block/{name}_top.png")
    frames = []
    n = 16
    for f in range(n):
        im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for y in range(16):
            for x in range(16):
                if not mask[y][x]:
                    continue
                d = math.hypot(x - 7.5, y - 7.5)
                # light runs outward from the heart along the lines, then the ring brightens
                wave = 0.5 + 0.5 * math.cos((d / 7.0 - f / n + phase) * 2 * math.pi)
                lvl = 4 if mask[y][x] == 2 else 1 + round(wave * 2.4)
                im.putpixel((x, y), (*RAMP[min(4, lvl)], 255))
        frames.append(im)
    animated(frames, TEX / f"block/{name}_glow.png", 3)


# ---------------------------------------------------------------- models

def face(tex, uv=None, **extra):
    out = {"texture": tex, **extra}
    if uv is not None:
        out["uv"] = uv
    return out


def box(frm, to, tex, top=None, glow=False):
    names = ("north", "south", "east", "west", "up", "down")
    e = {"from": frm, "to": to, "faces": {n: face(top if n in ("up", "down") and top else tex) for n in names}}
    if glow:
        e.update(light_emission=15, shade=False)
    return e


def block_models():
    stone, cap = f"{M}block/chiseled_dolomite_bricks", f"{M}block/chiseled_dolomite_bricks_top"
    els = [box([2, 0, 2], [14, 2, 14], "#stone", "#cap"), box([4, 2, 4], [12, 3, 12], "#cap")]
    for x in (2, 12):
        for z in (2, 12):
            els.append(box([x, 2, z], [x + 2, 7, z + 2], "#stone", "#cap"))
    els += [box([4, 5, 4], [12, 11, 12], "#orb", glow=True), box([5, 4, 5], [11, 12, 11], "#orb", glow=True),
            box([3, 6, 5], [13, 10, 11], "#orb", glow=True), box([5, 6, 3], [11, 10, 13], "#orb", glow=True)]
    write(A / "models/block/spirit_orb.json", {
        "parent": "minecraft:block/block",
        "textures": {"particle": f"{M}block/spirit_orb", "stone": stone, "cap": cap, "orb": f"{M}block/spirit_orb"},
        "elements": els})
    write(A / "blockstates/spirit_orb.json", {"variants": {"": {"model": f"{M}block/spirit_orb"}}})

    cube = {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {n: face("#top" if n == "up" else "#side", cullface=n)
                                                              for n in ("north", "south", "east", "west", "up", "down")}}
    over = {"from": [0, 16.02, 0], "to": [16, 16.02, 16], "light_emission": 15, "shade": False,
            "faces": {"up": face("#glow", [0, 0, 16, 16])}}
    for b in ("spirit_sigil", "spirit_rune"):
        write(A / f"models/block/{b}.json", {
            "parent": "minecraft:block/block",
            "textures": {"particle": f"{M}block/polished_dolomite", "side": f"{M}block/polished_dolomite",
                         "top": f"{M}block/{b}_top", "glow": f"{M}block/{b}_glow"},
            "elements": [cube, over]})
        write(A / f"blockstates/{b}.json", {"variants": {"": {"model": f"{M}block/{b}"}}})
    for b in ("spirit_orb", "spirit_sigil", "spirit_rune"):
        write(A / f"items/{b}.json", {"model": {"type": "minecraft:model", "model": f"{M}block/{b}"}})
    for name in ("wither_immune", "dragon_immune", "features_cannot_replace"):
        path = D / f"minecraft/tags/block/{name}.json"
        tag = json.loads(path.read_text(encoding="utf-8"))
        tag["values"] += [v for v in (M + "spirit_orb", M + "spirit_sigil", M + "spirit_rune") if v not in tag["values"]]
        write(path, tag)


# ---------------------------------------------------------------- the spirit

def painter():
    def noise(q, salt):
        return 0.92 + 0.16 * hsh(q.tx, q.ty, salt)

    def fold(q):
        return 0.86 if q.i % 3 == 0 and q.face not in ("top", "bottom") else 1.0

    def material(m, q):
        """(rgba or None, lit)."""
        side = q.face not in ("top", "bottom")
        if m == "robe":
            c = mix(LIGHT, MID, (q.Y + 1) / 12)
            if q.face == "front" and abs(q.i - (q.fw - 1) / 2) < 0.6:
                return (*mix(GLOW, WHITE, 0.3), 255), True  # a seam of light down the front
            if q.face == "front" and abs(q.i - (q.fw - 1) / 2) < 1.6:
                c = mix(c, PALE, 0.35)
            return (*[round(v * fold(q) * noise(q, 1)) for v in c], 214), False
        if m == "shawl":
            if side and q.j == q.fh - 1:
                return ((*GLOW, 255), True) if q.i % 2 == 0 else ((*LIGHT, 230), False)
            return (*[round(v * noise(q, 2) * (0.9 if (q.i + q.j) % 4 == 0 else 1)) for v in mix(GLOW, LIGHT, 0.5)], 228), 60
        if m == "heart":
            centre = abs(q.i - (q.fw - 1) / 2) + abs(q.j - (q.fh - 1) / 2)
            if q.face == "front":
                return ((*WHITE, 255) if centre < 0.6 else (*GLOW, 255) if centre < 1.6 else (*RAMP[1], 255)), True
            return (*RAMP[1], 255), True
        if m.startswith("wisp"):
            k = int(m[4:])
            alpha = (206, 188, 172, 156, 144)[k - 1]
            c = mix(MID, DEEP, (k - 1) / 4 + q.j / max(1, q.fh) * 0.2)
            if side and q.j == q.fh - 1 and k >= 2 and hsh(q.tx, q.ty, 9) < 0.35:
                return None, False  # the ragged edge where it thins away
            if hsh(q.tx, q.ty, 7) < 0.07:
                return (*LIGHT, 255), True  # a mote of light caught inside it
            if k == 5 and q.face == "bottom":
                return (*GLOW, 255), True
            return (*[round(v * fold(q) * noise(q, 3)) for v in c], alpha), False
        if m == "face":
            if q.face == "front":
                # a calm face of light framed by its hair: dark-lidded bright eyes, the faintest mouth
                if q.i in (0, 7) and q.j >= 2:
                    return (*mix(LIGHT, MID, 0.35 + 0.08 * (q.j % 2)), 240), False  # hair falling past the cheeks
                if q.j == 3 and q.i in (2, 5):
                    return (*mix(MID, DEEP, 0.3), 245), False  # lids over the eyes
                if q.j == 4 and q.i in (2, 5):
                    return (*WHITE, 255), True
                if q.j == 5 and q.i in (2, 5):
                    return (*GLOW, 255), True  # the light spilling under its eyes
                if q.j == 6 and q.i in (3, 4):
                    return (*mix(PALE, MID, 0.35), 245), False
                return (*mix(PALE, GLOW, 0.25 + 0.06 * hsh(q.tx, q.ty, 4)), 248), 150
            return (*mix(PALE, LIGHT, 0.5), 240), 90
        if m in ("hair", "lock", "mane"):
            c = mix(mix(PALE, GLOW, 0.4), MID, (q.Y + 9) / 22)
            streak = 0.88 if q.i % 2 == 1 else 1.0
            if m == "hair" and q.face == "top" and abs(q.i - (q.fw - 1) / 2) < 0.6:
                c = mix(c, MID, 0.5)  # the parting
            if m != "hair" and side and q.j >= q.fh - 2:
                if q.j == q.fh - 1 and hsh(q.tx, q.ty, 5) < 0.4:
                    return None, False
                return (*mix(GLOW, WHITE, 0.2 * (q.i % 2)), 255), True  # the ends of its hair burn
            if hsh(q.tx, q.ty, 11) < 0.06:
                return (*mix(GLOW, WHITE, 0.4), 255), True  # a strand catching light
            return (*[round(v * streak) for v in c], 236), 70
        if m == "circlet":
            return (*(WHITE if q.i % 3 == 1 else GLOW), 255), True
        if m == "gem":
            return (*WHITE, 255), True
        if m == "sleeve":
            return (*[round(v * fold(q) * noise(q, 8)) for v in mix(LIGHT, MID, 0.4)], 214), False
        if m == "cuff":
            if side and q.j == q.fh - 1:
                return (*GLOW, 255), True
            return (*[round(v * noise(q, 9)) for v in mix(GLOW, LIGHT, 0.4)], 200), 80
        if m == "hand":
            return (*(WHITE if (q.i + q.j) % 2 == 0 else GLOW), 255), True
        if m == "mote":
            return (*(WHITE if (q.i + q.j) % 2 == 0 else GLOW), 255), True
        raise KeyError(m)

    def skin(m, q):
        c, _ = material(m, q)
        return None if c is None else lit(c, q, -12.0, 22.0)

    def glow_only(m, q):
        c, is_lit = material(m, q)  # lit: True (full glow), a number (a soft glow of that alpha) or False
        if c is None or not is_lit:
            return None
        return tuple(c[:3]) + (255 if is_lit is True else is_lit,)

    return skin, glow_only


def build_model(colour):
    m = Model("spirit", (128, 128), 1, colour)
    m.part("hover", None, (0, -3, 0))
    m.part("body", "hover", (0, 0, 0))
    m.box("body", "robe", -4, 0, -2, 8, 10, 4)
    m.box("body", "shawl", -4.5, -0.5, -2.5, 9, 3, 5)
    m.box("body", "heart", -1.5, 2.5, -3, 3, 3, 1)
    # the robe flares, then thins into a tail of light that sweeps back
    m.part("skirt", "body", (0, 10, 0))
    m.box("skirt", "wisp1", -4.5, 0, -2.5, 9, 4, 5)
    m.part("tail1", "skirt", (0, 4, 0), (0.12, 0, 0))
    m.box("tail1", "wisp2", -3.5, 0, -2, 7, 4, 4)
    m.part("tail2", "tail1", (0, 4, 0.3), (0.16, 0, 0))
    m.box("tail2", "wisp3", -2.5, 0, -1.5, 5, 3, 3)
    m.part("tail3", "tail2", (0, 3, 0.3), (0.2, 0, 0))
    m.box("tail3", "wisp4", -1.5, 0, -1, 3, 3, 2)
    m.part("tail4", "tail3", (0, 3, 0.2), (0.25, 0, 0))
    m.box("tail4", "wisp5", -0.5, 0, -0.5, 1, 2, 1)

    m.part("head", "hover", (0, -1, 0))
    m.box("head", "face", -4, -8, -4, 8, 8, 8)
    m.box("head", "hair", -4.5, -8.5, -4.5, 9, 2, 9)          # its crown, falling low over the brow
    m.box("head", "lock", -5, -7, -3.5, 1, 10, 4)            # long locks down past the shoulders
    m.box("head", "lock", 4, -7, -3.5, 1, 10, 4)
    m.box("head", "circlet", -4.5, -6.5, -4.6, 9, 1, 1)
    m.box("head", "gem", -1, -7.5, -5, 2, 2, 1)
    m.part("mane", "head", (0, -7, 4.5), (0.1, 0, 0))
    m.box("mane", "mane", -4.5, -1.5, -0.5, 9, 15, 1)

    for name, side in (("right_arm", -1), ("left_arm", 1)):
        m.part(name, "hover", (5 * side, 1, 0), (-0.3, 0, 0.28 * -side))
        m.limb(name, side, (-1.5, -1, -1.5, 3, 7, 3), (-2, 5, -2, 4, 4, 4), (-1, 9, -1, 2, 2, 2), mat=["sleeve", "cuff", "hand"])

    m.part("motes", "hover", (0, 7, 0))
    for i in range(3):
        a = i / 3 * 2 * math.pi
        m.part(f"mote{i}", "motes", (round(math.sin(a) * 10, 2), 0, round(math.cos(a) * 10, 2)))
        m.box(f"mote{i}", "mote", -1, -1, -1, 2, 2, 2)
    return m


def spirit(preview_dir=None):
    skin, glow_only = painter()
    uv, images = None, {}
    for suffix, colour in (("", skin), ("_glow", glow_only)):
        m = build_model(colour)
        if uv is None:
            uv = pack(m.parts, 128, 128)
            write_java(ROOT / "src/main/java/com/mechanical/client/people/SpawnSpiritGeometry.java", "com.mechanical.client.people",
                       "SpawnSpiritGeometry", "scripts/gen_spawn_monument.py", [java_method("spirit", m.parts, uv, m.size)])
        img = paint(m.parts, uv, m.size)
        images[suffix] = img
        save(img, TEX / f"entity/spawn_spirit{suffix}.png")
    if preview_dir:
        from model_preview import preview
        preview(build_model(skin), uv, (128, 128), images[""], images["_glow"], Path(preview_dir) / "spawn_spirit_preview.png", title="Spawn Spirit")


LANG = {
    "block.mechanical.spirit_orb": "Spirit Orb",
    "block.mechanical.spirit_sigil": "Spirit Sigil",
    "block.mechanical.spirit_rune": "Spirit Rune",
    "entity.mechanical.spawn_spirit": "Spawn Spirit",
    "gui.mechanical.map.place.world_spawn": "World Spawn",
    "gui.mechanical.map.places.world_spawn": "World Spawn",
    "gui.mechanical.map.spawn_ground": "World Spawn ground",
    "gui.mechanical.spawn_protected": "The ground here is bound by old magic",
    "gui.mechanical.spawn_intro.title": "Welcome",
    "gui.mechanical.spawn_intro.speaks": "Keeper of the first light",
    "gui.mechanical.spawn_intro.road": "The road is long.",
    "gui.mechanical.spawn_intro.welcome": "Welcome to %s",
    "gui.mechanical.spawn_intro.body_1": "You have come to the old platform where the world's first light still burns. I keep it. This land is called %s, and it has waited a long time for someone to walk it.",
    "gui.mechanical.spawn_intro.body_2": "The road is long, and it asks more than bare hands. Before you take it, choose where your strength begins.",
    "gui.mechanical.spawn_intro.continue": "Continue",
    "gui.mechanical.spawn_intro.choose": "Choose where your strength begins",
    "gui.mechanical.spawn_intro.left": "%s points left",
    "gui.mechanical.spawn_intro.confirm": "Confirm",
    "gui.mechanical.spawn_intro.reset": "Reset",
    "gui.mechanical.spawn_intro.ready": "All points given",
    "gui.mechanical.spawn_intro.spend": "Give all your points",
}


def lang():
    path = A / "lang/en_us.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    data.update(LANG)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")


if __name__ == "__main__":
    animated(orb_frames(), TEX / "block/spirit_orb.png", 4)
    sigil_textures()
    sigil_textures(rune_mask(), "spirit_rune", 0.35)
    block_models()
    spirit(sys.argv[sys.argv.index("--preview") + 1] if "--preview" in sys.argv else None)
    lang()
    print("spawn monument ok")
