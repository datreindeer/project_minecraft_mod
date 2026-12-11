"""The Echo (folklore/Echo.java, docs/warded-wood-ruins-plan.md §5 Echoes): the pale ghost of an Old Ward warden who
still walks his round at dusk. A man in a nasal helm with a glowing crest, a mail coat under a tabard with the Ward's
sign, a long cloak that thins and tears into mist, a spear held upright, and legs that fade away above the ground.
One cold blue-white hue ramp; eyes, hands, the spear's head and the cloak's and helm's edges glow. Writes:
- textures/entity/echo.png (translucent skin) and echo_glow.png (full-bright glow, soft partial alpha)
- client/folklore/EchoGeometry.java: the boxes the skins are painted for
- lang: entity.mechanical.echo
Standalone; any time before gen_advancements.
Run: python scripts/gen_echo.py            (add --preview <dir> for five-side pictures)
"""
import json
import sys
from pathlib import Path

from box_paint import Model, java_method, lit, pack, paint, write_java

ROOT = Path(__file__).resolve().parent.parent
A = ROOT / "src/main/resources/assets/mechanical"
TEX = A / "textures/entity"

# cold light, deep to white: bluer than the Spawn Spirit's
DEEP, MID, LIGHT, PALE, WHITE = (30, 64, 160), (74, 132, 226), (146, 192, 250), (206, 228, 255), (240, 248, 255)
GLOW = (168, 214, 255)
STEEL = (120, 162, 232)


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def hsh(*v):
    n = 0
    for x in v:
        n = (n * 374761393 + int(x) * 668265263 + 1442695041) & 0xFFFFFFFF
        n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) % 1000) / 1000.0


def painter():
    def noise(q, salt):
        return 0.9 + 0.2 * hsh(q.tx, q.ty, salt)

    def tone(c, q, salt, f=1.0):
        return tuple(min(255, round(v * noise(q, salt) * f)) for v in c)

    def fade(q, top, bottom):
        """0 at Y top, 1 at Y bottom (model space)."""
        return max(0.0, min(1.0, (q.Y - top) / (bottom - top)))

    def material(m, q):
        """(rgba or None, lit): lit True (full glow), a number (soft glow of that alpha) or False."""
        side = q.face not in ("top", "bottom")
        if m == "face":
            if q.face == "front":
                # a young, tired face under the helm: dark lids, bright eyes, light pooling under them, a firm mouth
                if q.j <= 1:
                    return (*mix(MID, DEEP, 0.2), 240), False  # the helm's shadow on the brow
                if q.j == 2 and q.i in (1, 2, 5, 6):
                    return (*mix(MID, DEEP, 0.45), 245), False  # brows
                if q.j == 3 and q.i in (2, 5):
                    return (*WHITE, 255), True
                if q.j == 3 and q.i in (1, 6):
                    return (*mix(MID, DEEP, 0.3), 245), False  # lids
                if q.j == 4 and q.i in (2, 5):
                    return (*GLOW, 255), True  # the light spilling under his eyes
                if q.j == 6 and q.i in (3, 4):
                    return (*mix(PALE, MID, 0.45), 245), False
                if q.j == 7 and q.i in (2, 3, 4, 5):
                    return (*mix(LIGHT, MID, 0.3), 240), 120  # a short beard line along the jaw
                return (*mix(PALE, GLOW, 0.2 + 0.08 * hsh(q.tx, q.ty, 4)), 246), 140
            if q.face in ("left", "right") and q.j >= 3:
                return (*mix(LIGHT, MID, 0.2), 236), 60  # cheeks under the helm
            return (*mix(MID, DEEP, 0.2), 230), False
        if m == "helm":
            c = mix(PALE, STEEL, 0.25 + fade(q, -10, -5) * 0.5)
            if q.face == "top":
                c = mix(c, WHITE, 0.25)
            if side and (q.i + q.j * 3) % 7 == 0:
                c = mix(c, MID, 0.4)  # rivets and dents
            return (*tone(c, q, 1), 236), 50
        if m == "rim":
            return ((*GLOW, 255), True) if side and q.i % 2 == 0 else ((*mix(PALE, STEEL, 0.3), 240), 90)
        if m == "crest":
            return (*(WHITE if q.j % 2 == 0 else GLOW), 255), True
        if m == "nasal":
            return (*mix(PALE, WHITE, 0.4), 250), 160
        if m == "aventail":
            c = mix(STEEL, MID, fade(q, -5, 1))
            if side and q.j == q.fh - 1 and hsh(q.tx, q.ty, 12) < 0.4:
                return None, False
            return (*tone(c, q, 2, 0.88 if (q.i + q.j) % 2 else 1.0), 222), False  # mail rings
        if m in ("mail", "mail_skirt", "sleeve"):
            c = mix(LIGHT, MID, fade(q, 0, 17) * 0.8)
            ring = 0.93 if (q.i + q.j) % 2 == 0 else 1.0
            a = 214
            if m == "mail_skirt":
                a = round(214 - 90 * fade(q, 12, 17))
                if side and q.j >= q.fh - 2 and hsh(q.tx, q.ty, 13) < 0.45:
                    return None, False  # the hem frays into nothing
            if m == "sleeve" and side and q.j == q.fh - 1:
                return (*GLOW, 255), True  # cuff of light
            return (*tone(c, q, 3, ring), a), False
        if m == "tabard":
            c = mix(LIGHT, PALE, 0.3)
            if q.face == "front":
                cx, cy = q.i - (q.fw - 1) / 2, q.j - 3.5
                # the Ward's sign: a tower between two walls, drawn in light
                if (abs(cx) <= 0.5 and 1 <= q.j <= 5) or (q.j == 4 and abs(cx) <= 2.5) or (q.j == 1 and abs(cx) == 1.0):
                    return (*WHITE, 255), True
                if abs(cx) + abs(cy) < 3.2:
                    c = mix(c, MID, 0.25)
                if q.i in (0, q.fw - 1):
                    return (*GLOW, 255), 200  # a hem of light down its sides
                if q.j >= q.fh - 2 and hsh(q.tx, q.ty, 14) < 0.35:
                    return None, False
            return (*tone(c, q, 4), 226), False
        if m == "belt":
            return (*(WHITE if q.face == "front" and abs(q.i - (q.fw - 1) / 2) < 1 else mix(MID, DEEP, 0.3)), 240), (
                True if q.face == "front" and abs(q.i - (q.fw - 1) / 2) < 1 else False)
        if m == "mantle":
            # the cloak's top, gathered round the shoulders and clasped at the throat
            if q.face == "front" and abs(q.i - (q.fw - 1) / 2) < 1 and q.j == 1:
                return (*WHITE, 255), True
            if side and q.j == q.fh - 1:
                return (*GLOW, 240), 190
            return (*tone(mix(MID, LIGHT, 0.35), q, 9), 222), False
        if m == "pauldron":
            c = mix(PALE, STEEL, 0.35)
            if side and q.j == q.fh - 1:
                return (*GLOW, 255), True
            return (*tone(c, q, 5), 236), 40
        if m == "hand":
            return (*(WHITE if (q.i + q.j) % 2 == 0 else GLOW), 255), True
        if m.startswith("cloak"):
            k = int(m[5:])  # 1 at the shoulders to 4, the torn end
            alpha = (210, 186, 160, 128)[k - 1]
            # deep at the shoulders, paling into mist where it tears away
            c = mix(MID, DEEP, 0.3 + q.j / max(1, q.fh) * 0.2) if k <= 2 else mix(MID, LIGHT, (k - 2) * 0.3 + q.j / max(1, q.fh) * 0.2)
            if side and q.i in (0, q.fw - 1) and k <= 3:
                return (*GLOW, 230), 170  # the cloak's edges catch the light
            if side and q.j == q.fh - 1 and k >= 2 and hsh(q.tx, q.ty, 15) < 0.4:
                return None, False  # torn where it thins away
            if k >= 3 and hsh(q.tx, q.ty, 16) < 0.12 * (k - 2):
                return None, False  # holes
            if hsh(q.tx, q.ty, 17) < 0.06:
                return (*LIGHT, 255), True  # motes caught in it
            if k == 4 and q.face == "bottom":
                return (*GLOW, 255), True
            return (*tone(c, q, 6, 0.86 if q.i % 3 == 0 else 1.0), alpha), False
        if m == "greave":
            c = mix(LIGHT, MID, 0.4)
            return (*tone(c, q, 7), round(200 - 70 * fade(q, 12, 19))), False
        if m.startswith("mist"):
            k = int(m[4:])
            if hsh(q.tx, q.ty, 18 + k) < 0.25 * k:
                return None, False
            if hsh(q.tx, q.ty, 20) < 0.08:
                return (*PALE, 255), True
            return (*mix(LIGHT, PALE, 0.3 * k), (110, 64)[k - 1]), 50
        if m == "shaft":
            return (*mix(PALE, LIGHT, 0.5 * (q.j % 3 == 0)), 228), 60
        if m == "blade":
            # a leaf-shaped head: one texel at the point, three across its belly, narrowing to the socket
            half = (0, 1, 1, 1, 0.5, 0)[q.j] if q.j < 6 else 0
            off = abs(q.i - (q.fw - 1) / 2)
            if off > half + 0.01 or q.face in ("top", "bottom"):
                return None, False
            return (*(WHITE if off < 0.6 else GLOW), 255), True
        if m == "socket":
            return (*mix(PALE, STEEL, 0.3), 240), 120
        raise KeyError(m)

    def skin(m, q):
        c, _ = material(m, q)
        return None if c is None else lit(c, q, -10.0, 22.0)

    def glow_only(m, q):
        c, is_lit = material(m, q)
        if c is None or not is_lit:
            return None
        return tuple(c[:3]) + (255 if is_lit is True else is_lit,)

    return skin, glow_only


def build_model(colour):
    m = Model("echo", (128, 128), 1, colour)
    m.part("hover", None, (0, 0, 0))
    m.part("body", "hover", (0, 0, 0))
    m.box("body", "mail", -4, 0, -2, 8, 12, 4)
    m.box("body", "tabard", -3, 0.5, -2.5, 6, 11, 1)
    m.box("body", "belt", -4.5, 8, -2.5, 9, 1, 5)
    m.box("body", "mantle", -5, -0.5, -3, 10, 3, 6)
    m.part("skirt", "body", (0, 12, 0))
    m.box("skirt", "mail_skirt", -4.5, 0, -2.5, 9, 5, 5)
    # the cloak hangs from the shoulders and tears into mist below the knees
    m.part("cloak0", "body", (0, 0.5, 2.6), (0.06, 0, 0))
    m.box("cloak0", "cloak1", -5, 0, 0, 10, 10, 1)
    m.part("cloak1", "cloak0", (0, 10, 0), (0.1, 0, 0))
    m.box("cloak1", "cloak2", -4.5, 0, 0, 9, 6, 1)
    m.part("cloak2", "cloak1", (0, 6, 0), (0.14, 0, 0))
    m.box("cloak2", "cloak3", -3.5, 0, 0, 7, 5, 1)
    m.part("cloak3", "cloak2", (0, 5, 0), (0.2, 0, 0))
    m.box("cloak3", "cloak4", -2, 0, 0, 4, 4, 1)

    m.part("head", "hover", (0, 0, 0))
    m.box("head", "face", -4, -8, -4, 8, 8, 8)
    m.box("head", "helm", -4.5, -9.5, -4.5, 9, 4, 9)          # the conical bowl, low over the brow
    m.box("head", "helm", -3, -10.5, -3, 6, 1, 6)
    m.box("head", "rim", -5, -6, -5, 10, 1, 10)               # its band
    m.box("head", "crest", -0.5, -11.5, -3.5, 1, 2, 7)        # a ridge of light along the top
    m.box("head", "nasal", -0.5, -6, -5.2, 1, 3, 1)           # the nose guard between the eyes
    m.box("head", "aventail", -4.5, -5, 3.6, 9, 6, 1)         # mail hanging from the helm at the neck

    for name, side in (("right_arm", -1), ("left_arm", 1)):
        m.part(name, "hover", (5 * side, 2, 0))
        m.limb(name, side, (-3, -2, -2, 4, 10, 4), (-3.5, -2.5, -2.5, 5, 4, 5), (-2.5, 8, -1.5, 3, 3, 3),
               mat=["sleeve", "pauldron", "hand"])
    # the spear, held upright in the right hand
    m.part("spear", "right_arm", (-1, 9.5, 0))
    m.box("spear", "shaft", -0.5, -22, -0.5, 1, 32, 1)
    m.box("spear", "socket", -1, -23, -1, 2, 2, 2)
    m.box("spear", "blade", -1.5, -29, 0, 3, 6, 0)
    m.box("spear", "blade", 0, -29, -1.5, 0, 6, 3)

    for name, side in (("right_leg", -1), ("left_leg", 1)):
        m.part(name, "hover", (2 * side, 12, 0))
        m.limb(name, side, (-2, 0, -2, 4, 7, 4), (-1.5, 7, -1.5, 3, 3, 3), (-1, 10, -1, 2, 2, 2), mat=["greave", "mist1", "mist2"])
    return m


def echo(preview_dir=None):
    skin, glow_only = painter()
    uv, images = None, {}
    for suffix, colour in (("", skin), ("_glow", glow_only)):
        m = build_model(colour)
        if uv is None:
            uv = pack(m.parts, 128, 128)
            write_java(ROOT / "src/main/java/com/mechanical/client/folklore/EchoGeometry.java", "com.mechanical.client.folklore",
                       "EchoGeometry", "scripts/gen_echo.py", [java_method("echo", m.parts, uv, m.size)])
        img = paint(m.parts, uv, m.size)
        images[suffix] = img
        img.save(TEX / f"echo{suffix}.png")
    if preview_dir:
        from model_preview import preview
        preview(build_model(skin), uv, (128, 128), images[""], images["_glow"], Path(preview_dir) / "echo_preview.png", title="Echo")


LANG = {
    "entity.mechanical.echo": "Echo of the Watch",
}


def lang():
    path = A / "lang/en_us.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    data.update(LANG)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")


if __name__ == "__main__":
    echo(sys.argv[sys.argv.index("--preview") + 1] if "--preview" in sys.argv else None)
    lang()
    print("echo ok")
