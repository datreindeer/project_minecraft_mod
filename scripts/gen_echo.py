"""The Echo (folklore/Echo.java, docs/warded-wood-ruins-plan.md §5 Echoes): the ghost of an Old Ward warden who still
walks his round at dusk. A man in a nasal helm with a glowing crest, a mail coat under a tabard with the Ward's sign, a
spear held upright; no legs: below the mail skirt he thins into long mist tails that stream back as he walks, and his
cloak tears into wisps the same way. Drawn see-through (~35-55 %, densest at the chest and head, thinning to nothing at
the hem), a saturated cold blue-cyan with a whiter core; eyes, hands, the spear's head, the crest and the edges of helm,
pauldrons and cloak glow (an additive layer, bright at dusk). Writes:
- textures/entity/echo.png (translucent skin: drawn with entityTranslucentEmissive, every face, no depth write, so the
  alpha here is per face: a box shows about two of them) and echo_glow.png (additive, so premultiplied: rgb = light)
- client/folklore/EchoGeometry.java: the boxes the skins are painted for (TAILS mist tails under the skirt "tail<s>_<k>",
  CWISPS under the cloak "cwisp<s>_<k>", SEGS segments each: EchoClient animates them by those names)
- lang: entity.mechanical.echo
Standalone; any time before gen_advancements.
Run: python scripts/gen_echo.py            (add --preview <dir> for see-through five-side pictures at dusk)
"""
import json
import math
import sys
from pathlib import Path

from PIL import Image

from box_paint import Model, face_texels, java_method, lit, pack, paint, write_java
from critter_paint import NORMALS, mv, world

ROOT = Path(__file__).resolve().parent.parent
A = ROOT / "src/main/resources/assets/mechanical"
TEX = A / "textures/entity"

# cold light, saturated blue-cyan to a white core
DEEP, MID, LIGHT, PALE, WHITE = (14, 70, 214), (36, 146, 255), (100, 206, 255), (178, 238, 255), (236, 252, 255)
GLOW = (130, 228, 255)
STEEL = (70, 160, 250)
# the glow layer adds light on every face, front and back: this keeps him from burning white
GAIN = 0.45

SEGS = 3
# mist tails under the skirt: (x, z, widths per segment, lengths, rest tilt back per segment)
TAILS = [(0.0, 1.0, (7, 5, 3), (6, 6, 6), (0.75, 0.4, 0.35)),
         (-3.0, -1.0, (4, 3, 2), (5, 5, 5), (0.6, 0.35, 0.35)),
         (3.0, -1.0, (4, 3, 2), (5, 5, 5), (0.45, 0.35, 0.35))]
# wisps where the cloak tears away
CWISPS = [(-2.5, (3, 2, 1), (4, 5, 5), (0.25, 0.25, 0.3)),
          (0.0, (4, 3, 2), (5, 5, 6), (0.2, 0.25, 0.3)),
          (2.5, (3, 2, 1), (4, 5, 5), (0.25, 0.25, 0.3))]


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

    def core(q):
        """1 on the chest's and head's middle line, 0 out at the shoulders and below the waist: the white heart of him."""
        return max(0.0, 1 - (q.X / 4.5) ** 2) * (1 - fade(q, 4, 15))

    def edge(q):
        side = q.face not in ("top", "bottom")
        return side and q.i in (0, q.fw - 1)

    def material(m, q):
        """(rgb, alpha 0-1, glow 0-1) or None (a hole)."""
        side = q.face not in ("top", "bottom")
        if m == "face":
            if q.face == "front":
                # a young, tired face under the helm: dark lids, bright eyes, light pooling under them, a firm mouth
                if q.j <= 1:
                    return mix(MID, DEEP, 0.3), 0.5, 0
                if q.j == 2 and q.i in (1, 2, 5, 6):
                    return mix(MID, DEEP, 0.55), 0.58, 0  # brows
                if q.j == 3 and q.i in (2, 5):
                    return WHITE, 0.95, 1.0
                if q.j == 3 and q.i in (1, 6):
                    return mix(MID, DEEP, 0.45), 0.58, 0  # lids
                if q.j == 4 and q.i in (2, 5):
                    return GLOW, 0.7, 0.55  # the light spilling under his eyes
                if q.j == 6 and q.i in (3, 4):
                    return mix(PALE, MID, 0.5), 0.5, 0
                if q.j == 7 and q.i in (2, 3, 4, 5):
                    return mix(LIGHT, MID, 0.35), 0.48, 0.15  # a short beard line along the jaw
                return mix(PALE, WHITE, 0.2 + 0.2 * hsh(q.tx, q.ty, 4)), 0.46, 0.22
            if q.face in ("left", "right") and q.j >= 3:
                return mix(LIGHT, MID, 0.3), 0.4, 0.08
            return mix(MID, DEEP, 0.2), 0.34, 0
        if m == "helm":
            c = mix(PALE, STEEL, 0.2 + fade(q, -10, -5) * 0.5)
            if q.face == "top":
                c = mix(c, WHITE, 0.3)
            if side and (q.i + q.j * 3) % 7 == 0:
                c = mix(c, MID, 0.45)  # rivets and dents
            return tone(c, q, 1), 0.44, (0.5 if edge(q) else 0.08)
        if m == "rim":
            return (GLOW, 0.6, 0.9) if side and q.i % 2 == 0 else (mix(PALE, STEEL, 0.3), 0.5, 0.35)
        if m == "crest":
            return (WHITE if q.j % 2 == 0 else GLOW), 0.85, 1.0
        if m == "nasal":
            return mix(PALE, WHITE, 0.5), 0.6, 0.6
        if m == "aventail":
            c = mix(STEEL, MID, fade(q, -5, 1))
            if side and q.j == q.fh - 1 and hsh(q.tx, q.ty, 12) < 0.5:
                return None
            return tone(c, q, 2, 0.85 if (q.i + q.j) % 2 else 1.0), 0.34 - 0.1 * fade(q, -3, 1), 0  # mail rings
        if m in ("mail", "mail_skirt", "sleeve"):
            k = core(q)
            c = mix(mix(LIGHT, MID, fade(q, 0, 17) * 0.8), WHITE, 0.45 * k)
            ring = 0.9 if (q.i + q.j) % 2 == 0 else 1.0
            a = 0.34 + 0.12 * k
            if m == "mail_skirt":
                t = fade(q, 12, 17)
                a = 0.3 * (1 - t) + 0.08 + 0.04 * hsh(q.tx, q.ty, 19)
                if side and hsh(q.tx, q.ty, 13) < 0.15 + 0.55 * t * t:
                    return None  # the hem frays into nothing
            if m == "sleeve":
                a = 0.3 - 0.06 * fade(q, 2, 12)
                if side and q.j == q.fh - 1:
                    return GLOW, 0.7, 0.85  # cuff of light
            return tone(c, q, 3, ring), a, 0.12 * k
        if m == "tabard":
            k = core(q)
            c = mix(mix(LIGHT, PALE, 0.25), WHITE, 0.35 * k)
            if q.face == "front":
                cx, cy = q.i - (q.fw - 1) / 2, q.j - 3.5
                # the Ward's sign: a tower between two walls, drawn in light
                if (abs(cx) <= 0.5 and 1 <= q.j <= 5) or (q.j == 4 and abs(cx) <= 2.5) or (q.j == 1 and abs(cx) == 1.0):
                    return WHITE, 0.8, 0.9
                if abs(cx) + abs(cy) < 3.2:
                    c = mix(c, MID, 0.3)
                if q.i in (0, q.fw - 1):
                    return GLOW, 0.5, 0.45  # a hem of light down its sides
                if q.j >= q.fh - 3 and hsh(q.tx, q.ty, 14) < 0.2 + 0.2 * (q.j - q.fh + 3):
                    return None
            return tone(c, q, 4), 0.3 + 0.08 * k, 0.1 * k
        if m == "belt":
            buckle = q.face == "front" and abs(q.i - (q.fw - 1) / 2) < 1
            return (WHITE, 0.8, 1.0) if buckle else (mix(MID, DEEP, 0.4), 0.4, 0)
        if m == "mantle":
            # the cloak's top, gathered round the shoulders and clasped at the throat
            if q.face == "front" and abs(q.i - (q.fw - 1) / 2) < 1 and q.j == 1:
                return WHITE, 0.85, 1.0
            if side and q.j == q.fh - 1:
                return GLOW, 0.5, 0.6
            return tone(mix(MID, LIGHT, 0.35), q, 9), 0.32, (0.3 if edge(q) else 0)
        if m == "pauldron":
            c = mix(PALE, STEEL, 0.3)
            if side and q.j == q.fh - 1:
                return GLOW, 0.6, 0.85
            return tone(c, q, 5), 0.4, (0.45 if edge(q) else 0.05)
        if m == "hand":
            return (WHITE if (q.i + q.j) % 2 == 0 else GLOW), 0.75, 1.0
        if m.startswith("cloak"):
            k = int(m[5:])  # 1 at the shoulders to 3, where it tears into wisps
            t = (k - 1 + q.j / max(1, q.fh)) / 3
            c = mix(mix(MID, DEEP, 0.35), LIGHT, t * 0.8)
            if side and q.i in (0, q.fw - 1):
                return GLOW, 0.4 - 0.15 * t, 0.6 - 0.3 * t  # the cloak's edges catch the light
            if side and q.j == q.fh - 1 and k >= 2 and hsh(q.tx, q.ty, 15) < 0.45:
                return None  # torn where it thins away
            if k >= 2 and hsh(q.tx, q.ty, 16) < 0.1 * k:
                return None  # holes
            if hsh(q.tx, q.ty, 17) < 0.05:
                return PALE, 0.6, 0.8  # motes caught in it
            return tone(c, q, 6, 0.86 if q.i % 3 == 0 else 1.0), 0.3 - 0.13 * t, 0
        if m.startswith("tail") or m.startswith("wisp"):
            # a strand of mist, k-th segment of SEGS: narrowing, thinning and fading to nothing at its tip
            k = int(m[4:])
            t = (k + (q.j + 0.5) / q.fh) / SEGS
            off = abs(q.i - (q.fw - 1) / 2) / max(0.5, q.fw / 2)
            if off > (1.0 - 0.45 * t) * (0.75 + 0.35 * hsh(q.tx, q.ty, 21)):
                return None  # ragged edges
            a = (0.26 if m.startswith("tail") else 0.22) * (1 - t) ** 1.2 * (1 - 0.5 * off) * (0.8 + 0.4 * hsh(q.tx, q.ty, 22))
            if a < 0.1:
                return None
            c = mix(mix(LIGHT, PALE, 0.4 * (1 - off)), MID, t * 0.6)
            return c, a, (0.35 * (1 - t) if off < 0.3 else 0)
        if m == "shaft":
            return mix(PALE, LIGHT, 0.5 * (q.j % 3 == 0)), 0.5, 0.25
        if m == "blade":
            # a leaf-shaped head: one texel at the point, three across its belly, narrowing to the socket
            half = (0, 1, 1, 1, 0.5, 0)[q.j] if q.j < 6 else 0
            off = abs(q.i - (q.fw - 1) / 2)
            if off > half + 0.01 or q.face in ("top", "bottom"):
                return None
            return (WHITE if off < 0.6 else GLOW), 0.85, 1.0
        if m == "socket":
            return mix(PALE, STEEL, 0.3), 0.55, 0.5
        raise KeyError(m)

    def skin(m, q):
        r = material(m, q)
        if r is None:
            return None
        c, a, _ = r
        return lit((*c, max(26, min(255, round(255 * a)))), q, -10.0, 22.0, 0.08)

    def glow_only(m, q):
        """Straight (not premultiplied) glow: rgb, alpha = how strong."""
        r = material(m, q)
        if r is None or r[2] <= 0:
            return None
        c, _, g = r
        return (*c, max(26, round(255 * g * GAIN)))

    return skin, glow_only


def strand(m, parent, name, pivot, widths, lengths, tilts, mat):
    """SEGS segments of crossed planes, each hung from the end of the one before and tilted further back."""
    prev = parent
    for k in range(SEGS):
        p = f"{name}_{k}"
        m.part(p, prev, pivot if k == 0 else (0, lengths[k - 1], 0), (tilts[k], 0, 0))
        w, L = widths[k], lengths[k]
        m.box(p, f"{mat}{k}", -w / 2, 0, 0, w, L, 0)
        m.box(p, f"{mat}{k}", 0, 0, -w / 2, 0, L, w)
        prev = p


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
    # no legs: below the skirt he is mist, streaming back
    for s, (x, z, widths, lengths, tilts) in enumerate(TAILS):
        strand(m, "skirt", f"tail{s}", (x, 4.5, z), widths, lengths, tilts, "tail")
    # the cloak hangs from the shoulders and tears into wisps below the knees
    m.part("cloak0", "body", (0, 0.5, 2.6), (0.08, 0, 0))
    m.box("cloak0", "cloak1", -5, 0, 0, 10, 9, 1)
    m.part("cloak1", "cloak0", (0, 9, 0), (0.12, 0, 0))
    m.box("cloak1", "cloak2", -4.5, 0, 0, 9, 5, 1)
    m.part("cloak2", "cloak1", (0, 5, 0), (0.16, 0, 0))
    m.box("cloak2", "cloak3", -3.5, 0, 0, 7, 4, 1)
    for s, (x, widths, lengths, tilts) in enumerate(CWISPS):
        strand(m, "cloak2", f"cwisp{s}", (x, 3.5, 0.5), widths, lengths, tilts, "wisp")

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
    return m


def premultiply(img):
    """For the additive glow layer (ONE, ONE): the light it adds is rgb, so rgb carries the strength."""
    out = img.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if a:
                px[x, y] = (r * a // 255, g * a // 255, b * a // 255, a)
    return out


def see_through(model, uv, skin, glow, path, pose=None, cell=(380, 540)):
    """Like model_preview, but as the game draws him: every face blended far to near over a dusk sky and dark stone,
    the glow added on top."""
    import numpy as np
    sk, gl = np.asarray(skin, dtype=float), np.asarray(glow, dtype=float)
    pts = []
    for p in model.parts:
        R, t = world(model.parts, p["name"], pose)
        for c in p["cubes"]:
            u, v = uv[c["key"]]
            x0, y0, z0, w, hh, d = c["box"]
            for face, tx, ty, x, y, z, *_ in face_texels(u, v, x0, y0, z0, w, hh, d, 1):
                if c["mirror"]:
                    x = 2 * x0 + w - x
                s, g = sk[ty, tx], gl[ty, tx]
                if s[3] < 26 and g[3] < 26:
                    continue
                pts.append((*[a + b for a, b in zip(mv(R, (x, y, z)), t)], *s, *(g[:3] * g[3] / 255), *mv(R, NORMALS[face])))
    P = np.array(pts)
    views = [("front", 0.0, 0.1), ("three-quarter", 0.75, 0.2), ("side", 1.5708, 0.05), ("back", 3.1416, 0.1), ("walking 3/4", -0.8, 0.15)]
    out = Image.new("RGB", (cell[0] * len(views), cell[1]))
    px, r = 9.0, 9
    for vi, (name, yaw, pitch) in enumerate(views):
        img = np.zeros((cell[1], cell[0], 3))
        img[:] = np.linspace([70, 88, 140], [40, 48, 78], cell[1])[:, None, :]
        img[int(cell[1] * 0.8):] = (30, 30, 36)
        cy, sy, cp, sp = math.cos(yaw), math.sin(yaw), math.cos(pitch), math.sin(pitch)
        toward = np.array([sy * cp, -sp, -cy * cp])
        right = np.array([cy, 0, sy])
        up = np.cross(toward, right)
        up = -up if up[1] > 0 else up
        q = P[:, :3] - (0, -3, 0)
        sx = (q @ right * px + cell[0] / 2).astype(int)
        sy_ = (-(q @ up) * px + cell[1] * 0.47).astype(int)
        order = np.argsort(q @ toward)
        cover = np.abs(P[:, 10:13] @ toward)  # a face seen edge-on covers (nearly) nothing
        add = np.zeros_like(img)
        for i in order:
            a = P[i, 6] / 255 * cover[i]
            if not (r <= sx[i] < cell[0] - r and r <= sy_[i] < cell[1] - r):
                continue
            ys, xs = slice(sy_[i] - r // 2, sy_[i] + r // 2 + 1), slice(sx[i] - r // 2, sx[i] + r // 2 + 1)
            if P[i, 6] >= 26:
                img[ys, xs] = img[ys, xs] * (1 - a) + P[i, 3:6] * a
            add[ys, xs] += P[i, 7:10] * cover[i]
        out.paste(Image.fromarray(np.clip(img + add, 0, 255).astype(np.uint8)), (vi * cell[0], 0))
    out.save(path)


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
        (premultiply(img) if suffix else img).save(TEX / f"echo{suffix}.png")
    if preview_dir:
        model = build_model(skin)
        see_through(model, uv, images[""], images["_glow"], Path(preview_dir) / "echo_preview.png")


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
