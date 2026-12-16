# Boss bar textures (client/BossBarArt): per boss a frame (ornaments + window, drawn over the fill), a back (under the fill),
# a fill strip (twice the window width so it can scroll without a seam), plus one shared trail strip. All pixel art, made here.
# usage: python scripts/gen_boss_bars.py        (standalone; writes textures/gui/bossbar/*.png)
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/textures/gui/bossbar"
W, H = 256, 44
BX0, BX1, BY0, BY1 = 14, 242, 16, 38   # frame body
WX0, WX1, WY0, WY1 = 22, 234, 21, 33  # window (212 x 12)
WW, WH = WX1 - WX0, WY1 - WY0
PLATE_Y0, PLATE_Y1 = 4, 20
BAYER = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]])


def hexc(s):
    return np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)], dtype=np.float32)


class Ramp:
    def __init__(self, *cols):
        self.c = np.array([hexc(c) for c in cols], dtype=np.float32)

    def at(self, v, xs, ys):
        """Dithered lookup: v in 0..1 (array) -> rgb array."""
        n = len(self.c) - 1
        vv = np.clip(v, 0, 1) * n
        i = np.floor(vv).astype(int)
        f = vv - i
        th = (BAYER[ys % 4, xs % 4] + 0.5) / 16
        idx = np.clip(i + (f > th), 0, n)
        return self.c[idx]

    def __getitem__(self, i):
        return self.c[i]


def grid(w, h):
    ys, xs = np.mgrid[0:h, 0:w]
    return xs, ys


def pnoise(w, h, cx, cy, seed):
    """Value noise, periodic in x (w must be a multiple of cx), smooth, 0..1."""
    rng = np.random.default_rng(seed)
    g = rng.random((cy + 2, cx))
    xs, ys = grid(w, h)
    fx = xs / w * cx
    fy = ys / h * cy
    x0 = np.floor(fx).astype(int)
    y0 = np.floor(fy).astype(int)
    tx = fx - x0
    ty = fy - y0
    tx = tx * tx * (3 - 2 * tx)
    ty = ty * ty * (3 - 2 * ty)
    a = g[y0, x0 % cx]
    b = g[y0, (x0 + 1) % cx]
    c = g[y0 + 1, x0 % cx]
    d = g[y0 + 1, (x0 + 1) % cx]
    return a * (1 - tx) * (1 - ty) + b * tx * (1 - ty) + c * (1 - tx) * ty + d * tx * ty


def fbm(w, h, cx, cy, seed, octaves=3):
    out = np.zeros((h, w))
    amp, tot = 1.0, 0.0
    for o in range(octaves):
        out += amp * pnoise(w, h, cx * 2 ** o, cy * 2 ** o, seed + o * 17)
        tot += amp
        amp *= 0.5
    return out / tot


def voronoi(w, h, n, seed, rows=1):
    """Periodic-in-x voronoi: (cell id, distance to the nearest point, distance gap to the second)."""
    rng = np.random.default_rng(seed)
    pts = np.stack([rng.random(n) * w, rng.random(n) * h * rows], 1)
    xs, ys = grid(w, h)
    best = np.full((h, w), 1e9)
    second = np.full((h, w), 1e9)
    cid = np.zeros((h, w), int)
    for k, (px, py) in enumerate(pts):
        d = np.full((h, w), 1e9)
        for sx in (-w, 0, w):
            d = np.minimum(d, np.hypot(xs - (px + sx), (ys - py) * 1.6))
        better = d < best
        second = np.where(better, best, np.minimum(second, d))
        cid = np.where(better, k, cid)
        best = np.where(better, d, best)
    return cid, best, second - best


# ---------------------------------------------------------------- canvas helpers
class Canvas:
    def __init__(self, w=W, h=H):
        self.a = np.zeros((h, w, 4), dtype=np.float32)

    def paint(self, mask, rgb, alpha=1.0):
        m = mask.astype(bool)
        rgb = np.broadcast_to(rgb, self.a.shape[:2] + (3,)) if np.ndim(rgb) == 3 else np.array(rgb, dtype=np.float32)
        for k in range(3):
            self.a[..., k] = np.where(m, rgb[..., k] if np.ndim(rgb) == 3 else rgb[k], self.a[..., k])
        self.a[..., 3] = np.where(m, alpha * 255, self.a[..., 3])

    def px(self, x, y, col, alpha=255):
        if 0 <= x < self.a.shape[1] and 0 <= y < self.a.shape[0]:
            c = hexc(col) if isinstance(col, str) else col
            self.a[y, x, :3] = c
            self.a[y, x, 3] = alpha

    def blend_px(self, x, y, col, alpha):
        """Alpha-blend a pixel over what is there (for glows and shading)."""
        if 0 <= x < self.a.shape[1] and 0 <= y < self.a.shape[0]:
            c = hexc(col) if isinstance(col, str) else col
            old = self.a[y, x]
            na = alpha + old[3] * (1 - alpha / 255)
            if na <= 0:
                return
            self.a[y, x, :3] = (c * alpha + old[:3] * old[3] * (1 - alpha / 255)) / na
            self.a[y, x, 3] = na

    def over(self, other):
        sa = other.a[..., 3:4] / 255
        da = self.a[..., 3:4] / 255
        oa = sa + da * (1 - sa)
        rgb = np.where(oa > 0, (other.a[..., :3] * sa + self.a[..., :3] * da * (1 - sa)) / np.maximum(oa, 1e-6), 0)
        self.a = np.concatenate([rgb, oa * 255], -1)

    def mirrored(self):
        c = Canvas(self.a.shape[1], self.a.shape[0])
        c.a = self.a[:, ::-1].copy()
        return c

    def image(self):
        return Image.fromarray(np.clip(self.a + 0.5, 0, 255).astype(np.uint8), "RGBA")


def mask_of(draw_fn, w=W, h=H):
    im = Image.new("L", (w, h), 0)
    draw_fn(ImageDraw.Draw(im))
    return np.array(im) > 127


def poly(pts):
    return mask_of(lambda d: d.polygon(pts, fill=255))


def rect(x0, y0, x1, y1):
    m = np.zeros((H, W), bool)
    m[y0:y1, x0:x1] = True
    return m


def ellipse(cx, cy, rx, ry):
    xs, ys = grid(W, H)
    return ((xs + 0.5 - cx) / rx) ** 2 + ((ys + 0.5 - cy) / ry) ** 2 <= 1


def bezier(p, n=64):
    p = np.array(p, dtype=float)
    t = np.linspace(0, 1, n)[:, None]
    if len(p) == 3:
        return (1 - t) ** 2 * p[0] + 2 * (1 - t) * t * p[1] + t ** 2 * p[2]
    return (1 - t) ** 3 * p[0] + 3 * (1 - t) ** 2 * t * p[1] + 3 * (1 - t) * t ** 2 * p[2] + t ** 3 * p[3]


def curve(p, w0, w1, n=80):
    """Tapering stroke along a bezier through the control points."""
    pts = bezier(p, n)

    def f(d):
        for i, (x, y) in enumerate(pts):
            r = (w0 + (w1 - w0) * i / (n - 1)) / 2
            d.ellipse([x - r, y - r, x + r, y + r], fill=255)

    return mask_of(f)


def sh(m, dy, dx):
    out = np.zeros_like(m)
    out_y = slice(max(0, -dy), m.shape[0] + min(0, -dy))
    src_y = slice(max(0, dy), m.shape[0] + min(0, dy))
    out_x = slice(max(0, -dx), m.shape[1] + min(0, -dx))
    src_x = slice(max(0, dx), m.shape[1] + min(0, dx))
    out[out_y, out_x] = m[src_y, src_x]
    return out


def erode(m):
    return m & sh(m, -1, 0) & sh(m, 1, 0) & sh(m, 0, -1) & sh(m, 0, 1)


def bevel(cv, mask, r, noise=0.12, seed=1, lo=0.28, hi=0.78, outline=True, thick=1, outline_col=None):
    """Fill a shape with a ramp, lit from the upper left: dark outline, bright upper-left rim, shaded lower-right rim."""
    mask = mask.astype(bool)
    if not mask.any():
        return
    xs, ys = grid(W, H)
    inner = erode(mask) if outline else mask
    if outline:
        cv.paint(mask & ~inner, r[0] if outline_col is None else hexc(outline_col))
    rim_hi = np.zeros_like(mask)
    rim_lo = np.zeros_like(mask)
    cur = inner
    for _ in range(thick):
        nxt = erode(cur)
        rim_hi |= cur & (~sh(cur, -1, 0) | ~sh(cur, 0, -1))
        rim_lo |= cur & (~sh(cur, 1, 0) | ~sh(cur, 0, 1)) & ~rim_hi
        cur = nxt
    yy = np.where(mask, ys, 0)
    y0, y1 = ys[mask].min(), ys[mask].max()
    grad = 1 - (yy - y0) / max(1, y1 - y0)
    n = (np.random.default_rng(seed).random((H, W)) - 0.5) * noise
    v = lo + (hi - lo) * (0.35 + 0.65 * grad) * 0.9 + n
    cv.paint(inner, r.at(v, xs, ys))
    cv.paint(rim_lo & inner, r.at(np.full((H, W), 0.18), xs, ys))
    cv.paint(rim_hi & inner, r.at(np.full((H, W), 0.97), xs, ys))


def line(cv, pts, col, alpha=255):
    for (x0, y0), (x1, y1) in zip(pts, pts[1:]):
        n = max(abs(x1 - x0), abs(y1 - y0), 1)
        for i in range(n + 1):
            cv.px(round(x0 + (x1 - x0) * i / n), round(y0 + (y1 - y0) * i / n), col, alpha)


def glow(cv, cx, cy, rad, col, strength=140):
    for y in range(int(cy - rad) - 1, int(cy + rad) + 2):
        for x in range(int(cx - rad) - 1, int(cx + rad) + 2):
            d = np.hypot(x - cx, y - cy) / rad
            if d < 1:
                cv.blend_px(x, y, col, strength * (1 - d) ** 2)


# ---------------------------------------------------------------- the frame: body, window cut, plate
def body(cv, style):
    r = style["frame"]
    bevel(cv, rect(BX0, BY0, BX1, BY1), r, noise=style.get("noise", 0.22), seed=style["seed"], thick=2)
    xs, ys = grid(W, H)
    # sub-pattern in the material
    style["material"](cv, r, xs, ys)
    # window cut with a sunken rim
    win = rect(WX0, WY0, WX1, WY1)
    cv.a[win] = 0
    dark, lite = r[0] * 0.55, r[3]
    for x in range(WX0 - 1, WX1 + 1):
        cv.px(x, WY0 - 1, dark)
        cv.px(x, WY0 - 2, r[1] * 0.8)
        cv.px(x, WY1, lite)
    for y in range(WY0 - 1, WY1 + 1):
        cv.px(WX0 - 1, y, dark)
        cv.px(WX1, y, lite * 0.85)
    cv.px(WX0 - 1, WY1, lite)


def gloss(cv):
    """Glass over the window: a soft gradient of light from the top, shade at the bottom, a faint slanted glare."""
    for x in range(WX0, WX1):
        for k, al in enumerate((64, 40, 22, 10)):
            cv.blend_px(x, WY0 + k, "ffffff", al)
        for k, al in enumerate((60, 34, 14)):
            cv.blend_px(x, WY1 - 1 - k, "000000", al)
    for y in range(WY0, WY1):
        for k, al in enumerate((60, 26, 10)):
            cv.blend_px(WX0 + k, y, "000000", al)
            cv.blend_px(WX1 - 1 - k, y, "000000", al * 0.8)
        for x in range(WX0, WX1):  # glare: soft diagonal band, a few repeats
            ph = ((x - WX0) - (y - WY0) * 1.3) % 70
            if ph < 14:
                cv.blend_px(x, y, "ffffff", 16 * np.sin(ph / 14 * np.pi) ** 2)


def plate(cv, style):
    pr = style["plate"]
    cx = W // 2
    shape = poly([(cx - 68, 12), (cx - 60, PLATE_Y0), (cx + 60, PLATE_Y0), (cx + 68, 12), (cx + 60, PLATE_Y1), (cx - 60, PLATE_Y1)])
    # top spikes along the plate edge
    spikes = style.get("spikes", 0)
    if spikes:
        rng = np.random.default_rng(style["seed"] + 5)
        for i in range(-55, 56, 8):
            hgt = int(rng.integers(2, spikes + 1))
            shape |= poly([(cx + i - 3, PLATE_Y0 + 1), (cx + i, PLATE_Y0 - hgt), (cx + i + 3, PLATE_Y0 + 1)])
    bevel(cv, shape, pr, noise=0.2, seed=style["seed"] + 3, thick=2)
    # dark inset for the text
    inset = rect(cx - 54, PLATE_Y0 + 3, cx + 54, PLATE_Y1 - 3)
    xs, ys = grid(W, H)
    cv.paint(inset, style["inset"].at(0.25 + 0.5 * (1 - (ys - PLATE_Y0 - 3) / 10.0), xs, ys))
    for x in range(cx - 54, cx + 54):
        cv.px(x, PLATE_Y0 + 2, pr[0])
        cv.px(x, PLATE_Y1 - 3, pr[3])
    for y in range(PLATE_Y0 + 3, PLATE_Y1 - 3):
        cv.px(cx - 55, y, pr[0])
        cv.px(cx + 54, y, pr[3])
    # end gems
    for gx in (cx - 62, cx + 62):
        gem(cv, gx, 12, style["gem"], 3)


def gem(cv, cx, cy, ramp, rad):
    xs, ys = grid(W, H)
    m = (np.abs(xs - cx) + np.abs(ys - cy)) <= rad
    cv.paint(m & ~erode(m), ramp[0])
    inner = erode(m)
    cv.paint(inner, ramp[2])
    cv.px(cx - 1, cy - 1, ramp[4])
    cv.px(cx, cy - 1, ramp[3])
    cv.px(cx - 1, cy, ramp[3])
    cv.px(cx + 1, cy + 1, ramp[1])


# ---------------------------------------------------------------- body materials and ornaments, per boss
def mat_lava(cv, r, xs, ys):
    rng = np.random.default_rng(3)
    for band in ((BY0 + 1, BY0 + 3), (BY1 - 4, BY1 - 2)):
        x = BX0 + 14
        while x < BX1 - 14:
            y = int(rng.integers(*band))
            pts = [(x, y)]
            for _ in range(int(rng.integers(3, 6))):
                x += int(rng.integers(2, 5))
                y = int(np.clip(y + rng.integers(-1, 2), band[0], band[1]))
                pts.append((x, y))
            line(cv, pts, "d83a08")
            line(cv, pts[1:-1], "ffb830")
            x += int(rng.integers(10, 26))


def mat_ice(cv, r, xs, ys):
    for x in range(BX0 + 16, BX1 - 14, 17):
        line(cv, [(x, BY0 + 1), (x + 3, BY0 + 4)], "f0fcff")
        line(cv, [(x + 8, BY1 - 5), (x + 5, BY1 - 2)], "f0fcff")
        cv.px(x + 9, BY0 + 2, "ffffff")
    for x in range(BX0 + 20, BX1 - 14, 29):
        cv.px(x, BY1 - 3, "ffffff")


RUNES = ["10101/01110/11011/00100/01110", "01110/10001/01110/10101/00100", "00100/01110/10101/01110/00100", "11011/01010/00100/01010/11011",
         "01110/00100/11111/00100/01110", "10001/01010/00100/10101/01110"]


def mat_void(cv, r, xs, ys):
    for i, x in enumerate(range(BX0 + 26, BX1 - 22, 14)):
        g = RUNES[i % len(RUNES)].split("/")
        for gy, row in enumerate(g):
            for gx, c in enumerate(row):
                if c == "1":
                    cv.px(x + gx, BY0 - 1 + gy + 1, "b46cff" if (i + gx) % 3 else "e4b8ff")
        for gx in range(5):
            cv.blend_px(x + gx, BY1 - 3, "8a33e0", 90)


def mat_iron(cv, r, xs, ys):
    for x in range(BX0 + 18, BX1 - 14, 24):
        for yy in (BY0 + 3, BY1 - 4):
            cv.px(x, yy, r[4])
            cv.px(x + 1, yy, r[3])
            cv.px(x, yy + 1, r[3])
            cv.px(x + 1, yy + 1, r[0])
    for x in range(BX0 + 30, BX1 - 14, 48):
        for y in range(BY0 + 1, BY1 - 1):
            if not (WY0 - 2 <= y <= WY1):
                cv.px(x, y, r[0])
                cv.px(x + 1, y, r[3])


def mat_bone(cv, r, xs, ys):
    rng = np.random.default_rng(9)
    for x in range(BX0 + 16, BX1 - 14, 12):
        for y in (BY0 + 1, BY0 + 2, BY1 - 3, BY1 - 2):
            cv.px(x, y, r[0])
        cv.px(x + 1, BY0 + 1, r[4])
        cv.px(x + 1, BY1 - 3, r[4])
    for _ in range(14):
        x = int(rng.integers(BX0 + 14, BX1 - 14))
        y = int(rng.choice([BY0 + 3, BY1 - 4]))
        line(cv, [(x, y), (x + int(rng.integers(2, 5)), y + int(rng.integers(-1, 2)))], r[1])


def mat_gold(cv, r, xs, ys):
    for x in range(BX0 + 14, BX1 - 12, 10):
        for yy in (BY0 + 2, BY1 - 3):
            cv.px(x, yy, r[4])
            cv.px(x + 1, yy + 1, r[0])
            cv.px(x - 1, yy, r[1])
            cv.px(x + 1, yy, r[1])


def mat_fur(cv, r, xs, ys):
    rng = np.random.default_rng(21)
    cols = ["f0e4cc", "d8c6a4", "b89c74", "8a6a48"]
    for x in range(BX0 + 4, BX1 - 4):
        for top in (True, False):
            hgt = int(rng.integers(1, 4))
            for k in range(hgt):
                y = BY0 - 1 - k if top else BY1 + k
                cv.px(x, y, cols[min(3, k + int(rng.integers(0, 2)) + (0 if top else 1))])
    for y in (BY0 + 2, BY1 - 3):
        for x in range(BX0 + 8, BX1 - 8, 3):
            cv.px(x + int(rng.integers(0, 2)), y, cols[int(rng.integers(1, 4))])


def mat_scales(cv, r, xs, ys):
    for row, y in enumerate(range(BY0, BY1, 3)):
        for x in range(BX0 + (row % 2) * 3, BX1, 6):
            if not (WX0 - 2 <= x <= WX1 + 1 and WY0 - 3 <= y <= WY1 + 1):
                cv.px(x, y + 2, r[0])
                cv.px(x + 1, y + 2, r[0])
                cv.px(x + 1, y, r[4])
                cv.px(x + 2, y, r[3])
                cv.px(x + 2, y + 1, r[1])


def mat_steel(cv, r, xs, ys):
    for x in range(BX0 + 14, BX1 - 8, 32):
        for yy in (BY0 + 3, BY1 - 4):
            cv.px(x, yy, r[4])
            cv.px(x + 1, yy + 1, r[0])


def ornament(draw_left):
    cv = Canvas()
    draw_left(cv)
    return cv


# each ornament draws the LEFT end into cv (x < 128); the right is its mirror image. CX is the centre of the end cap.
CX = 19


def orn_surt(cv):
    r = STYLES["surt"]["frame"]
    ember = Ramp("5a0800", "a81800", "e03a00", "ff8a1c", "ffe070")
    cap = poly([(CX - 10, 37), (CX - 12, 27), (CX - 9, 16), (CX, 13), (CX + 9, 16), (CX + 11, 27), (CX + 9, 37), (CX, 40)])
    bevel(cv, cap, r, noise=0.3, seed=11, thick=2)
    line(cv, [(CX - 6, 19), (CX - 3, 23), (CX - 4, 28), (CX, 31), (CX - 1, 37)], "d83a08")
    line(cv, [(CX - 3, 23), (CX - 4, 28), (CX, 31)], "ffb830")
    line(cv, [(CX + 4, 17), (CX + 3, 21), (CX + 6, 24)], "d83a08")
    for pts, w0, w1, sd in (([(CX + 1, 21), (-3, 21), (-1, 5), (14, 1)], 10, 1, 12), ([(CX + 9, 16), (CX + 2, 13), (CX + 4, 6), (CX + 13, 3)], 6, 1, 13)):
        bevel(cv, curve(pts, w0, w1), r, noise=0.25, seed=sd)
        c = bezier(pts, 40)
        for i in range(2, 36, 3):
            cv.px(int(c[i][0]), int(c[i][1]), "ff7a18")
        glow(cv, c[39][0], c[39][1], 4, "ff9a30", 120)
        cv.px(int(c[39][0]), int(c[39][1]), "fff0a0")
    gem(cv, CX, 27, ember, 4)


def orn_frost(cv):
    r = STYLES["frost"]["frame"]

    def crystal(cx, base, w, h, lean=0, seed=1):
        pts = [(cx - w // 2, base), (cx - w // 2 + lean // 3, base - h * 0.6), (cx + lean, base - h), (cx + w // 2 + lean // 3, base - h * 0.6), (cx + w // 2, base)]
        bevel(cv, poly(pts), r, noise=0.1, seed=seed)
        line(cv, [(cx + lean, base - h + 3), (cx + lean // 2, base - 3)], "ffffff", 150)

    crystal(6, 40, 9, 32, -3, 2)
    crystal(26, 40, 9, 36, 2, 3)
    crystal(16, 41, 10, 28, 0, 4)
    crystal(2, 41, 6, 15, -1, 5)
    crystal(28, 28, 5, 14, 2, 6)
    for x, y in ((6, 9), (27, 4), (16, 17)):
        for dx, dy, a in ((0, 0, 255), (-1, 0, 180), (1, 0, 180), (0, -1, 180), (0, 1, 180)):
            cv.px(x + dx, y + dy, "ffffff" if a == 255 else "e0f8ff", a)


def orn_void(cv):
    r = STYLES["sunless"]["frame"]
    for i in range(16):  # corona spikes
        a = i * np.pi / 8 + 0.2
        ln = 17 if i % 2 == 0 else 12
        px, py = CX + np.cos(a) * 8, 27 + np.sin(a) * 8
        tx, ty = CX + np.cos(a) * ln, 27 + np.sin(a) * ln
        nx, ny = -np.sin(a) * 2.2, np.cos(a) * 2.2
        bevel(cv, poly([(px + nx, py + ny), (tx, ty), (px - nx, py - ny)]), r, noise=0.1, seed=i, outline=False)
        for t in np.linspace(0.3, 1, 6):
            cv.px(int(px + (tx - px) * t), int(py + (ty - py) * t), "c07aff", 190 if i % 2 == 0 else 120)
    disc = ellipse(CX, 27, 10, 10)
    cv.paint(disc, hexc("1a0636"))
    cv.paint(disc & ~erode(disc), hexc("b46cff"))
    inner = erode(disc)
    cv.paint(inner & ~erode(inner), hexc("6a22b8"))
    cv.paint(erode(inner), hexc("020004"))
    for k in range(4):
        cv.px(CX - 6 + k, 21 - (k == 3), "7a3ad8", 200)
    glow(cv, CX, 27, 15, "9a40ff", 55)


def orn_gate(cv):
    r = STYLES["gate"]["frame"]
    t = rect(CX - 10, 8, CX + 10, 41)
    for mx in (CX - 10, CX - 3, CX + 4):  # merlons
        t |= rect(mx, 3, mx + 6, 9)
    bevel(cv, t, r, noise=0.2, seed=4, thick=2)
    for y in range(13, 40, 6):  # brick courses
        line(cv, [(CX - 9, y), (CX + 8, y)], r[0])
    for y, off in ((9, 0), (15, 3), (21, 0), (27, 3), (33, 0), (39, 3)):
        for x in range(CX - 8 + off, CX + 9, 6):
            if y + 6 < 41:
                line(cv, [(x, y), (x, y + 5)], r[1])
    cv.paint(rect(CX - 3, 15, CX + 3, 31), hexc("1a0502"))
    cv.paint(rect(CX - 2, 14, CX + 2, 15), hexc("1a0502"))
    for y in range(17, 30):
        cv.px(CX - 1, y, "ff6a20")
        cv.px(CX, y, "ffb048")
    glow(cv, CX, 23, 7, "ff6020", 70)


def stroke(cv, r, ctrl, w0, w1, seed=1):
    """A tapering lit stroke; thin ones get no outline (it would eat them)."""
    bevel(cv, curve(ctrl, w0, w1), r, noise=0.0, seed=seed, outline=w0 >= 4, thick=1)


def antler(cv, r, beam, w0, w1, tines, seed):
    """A beam with straight tines growing from it; tines are (position on the beam 0..1, tip x, tip y)."""
    stroke(cv, r, beam, w0, w1, seed)
    c = bezier(beam, 40)
    for k, (t, tx, ty) in enumerate(tines):
        px, py = c[int(t * 39)]
        stroke(cv, r, [(px, py), ((px + tx) / 2, (py + ty) / 2 + 1.5), (tx, ty)], 3.4, 1, seed + k)


def orn_elk(cv, boss=True):
    r = STYLES["elkwight" if boss else "deer"]["frame"]
    disc = ellipse(CX, 27, 10, 10.5)
    bevel(cv, disc, r, noise=0.2, seed=6, thick=2)
    if boss:  # a wide bone rack reaching in over the plate
        antler(cv, r, [(21, 19), (4, 16), (7, 1)], 5, 2, [(0.4, 19, 8), (0.62, 17, 1), (0.85, 0, 2)], 20)
        antler(cv, r, [(26, 17), (40, 15), (48, 2)], 4, 2, [(0.4, 32, 5), (0.7, 41, 1)], 30)
    else:  # the stag: finer, taller, more tines
        antler(cv, r, [(21, 19), (5, 15), (9, 0)], 5, 2, [(0.33, 19, 9), (0.52, 19, 3), (0.72, 1, 6)], 20)
        antler(cv, r, [(26, 17), (38, 12), (42, 0)], 4, 2, [(0.4, 29, 6), (0.7, 49, 5)], 30)
    eye = "c8ff90" if boss else "fff0b8"
    glow(cv, CX, 27, 7, "9aff60" if boss else "ffd860", 70)
    xs, ys = grid(W, H)
    cv.paint(erode(erode(disc)) & (np.abs(xs - CX) + np.abs(ys - 27) < 4), hexc("2a4a14" if boss else "5a2e08"))
    cv.px(CX, 27, eye)
    cv.px(CX - 1, 27, eye)
    cv.px(CX, 26, "ffffff")


def orn_deer(cv):
    orn_elk(cv, boss=False)


def orn_mammoth(cv):
    r = STYLES["mammoth"]["frame"]
    ivory = Ramp("5a4a30", "9a8864", "d0c098", "ece0c0", "fffaea")
    cap = ellipse(CX, 28, 11, 12)
    bevel(cv, cap, r, noise=0.4, seed=8, thick=2)
    rng = np.random.default_rng(5)
    for _ in range(70):  # fur strands
        a = rng.random() * 2 * np.pi
        d = 9 + rng.random() * 3
        x, y = CX + np.cos(a) * d, 28 + np.sin(a) * d * 1.1
        line(cv, [(int(x), int(y)), (int(x + np.cos(a) * 2), int(y + np.sin(a) * 2))], ["d8c6a4", "b89c74", "f0e4cc"][int(rng.integers(0, 3))])
    cv.paint(ellipse(CX, 28, 3.4, 3.4), hexc("3a2a1c"))
    cv.px(CX - 1, 27, "e8c070")
    pts = [(CX - 3, 36), (6, 43), (5, 23), (14, 9)]  # the tusk, in front of the fur
    bevel(cv, curve(pts, 10, 1), ivory, noise=0.12, seed=9)
    c = bezier(pts, 40)
    for i in range(4, 32, 4):
        cv.px(int(c[i][0]) - 2, int(c[i][1]), "9a8864", 200)


def orn_phantom(cv):
    """The Mother Phantom's bone mask with a wing raised behind it."""
    r = STYLES["phantom"]["frame"]
    bone = Ramp("3a3448", "7a7280", "b8ada4", "e4dcc4", "fffaea")
    for tip, seed in (((1, 14), 3), ((7, 4), 4), ((17, 1), 5)):  # finger bones, skin hung between them
        cv.paint(poly([(CX + 8, 22), tip, (tip[0] + 8, tip[1] + 5), (CX + 10, 16)]), hexc("332873"))
    for tip, seed in (((1, 14), 3), ((7, 4), 4), ((17, 1), 5)):
        bevel(cv, curve([(CX + 6, 22), ((CX + tip[0]) / 2 + 2, tip[1] + 3), tip], 3, 1), r, noise=0.1, seed=seed)
    horn = [(CX + 4, 22), (CX + 12, 14), (CX + 16, 6)]
    bevel(cv, curve(horn, 5, 1), bone, noise=0.1, seed=6)
    skull = poly([(CX - 9, 22), (CX - 3, 17), (CX + 7, 18), (CX + 10, 26), (CX + 5, 33), (CX - 2, 34), (CX - 12, 33), (CX - 14, 28)])
    bevel(cv, skull, bone, noise=0.2, seed=7, thick=2)
    for x, n in ((CX - 12, 7), (CX - 8, 4), (CX - 4, 3)):        # fangs
        bevel(cv, curve([(x, 33), (x, 33 + n // 2), (x + 1, 33 + n)], 3, 1), bone, noise=0.05, seed=x)
    cv.paint(poly([(CX - 6, 23), (CX + 2, 22), (CX + 1, 27), (CX - 4, 27)]), hexc("0c0a1c"))
    glow(cv, CX - 2, 25, 5, "66d84a", 120)
    for x, y, c in ((CX - 3, 24, "b4ff66"), (CX - 2, 24, "f2ffd0"), (CX - 2, 25, "b4ff66"), (CX - 1, 25, "66d84a")):
        cv.px(x, y, c)
    cv.px(CX - 12, 28, "0c0a1c")


def orn_worm(cv):
    r = STYLES["lindworm"]["frame"]
    for x0, y0, x1, y1 in ((CX + 4, 19, CX - 5, 2), (CX - 1, 17, CX - 14, 7), (CX + 9, 17, CX + 8, 1)):
        bevel(cv, curve([(x0, y0), ((x0 + x1) / 2 - 3, (y0 + y1) / 2), (x1, y1)], 6, 1), r, noise=0.1, seed=x0)
    head = ellipse(CX, 28, 12, 11) | poly([(CX - 10, 24), (CX - 4, 17), (CX + 2, 17), (CX + 2, 39), (CX - 8, 37), (CX - 13, 31)])
    bevel(cv, head, r, noise=0.3, seed=10, thick=2)
    for y in range(20, 37, 3):
        for x in range(CX - 8 + (y % 2) * 2, CX + 10, 4):
            cv.px(x, y, r[0])
            cv.px(x, y - 1, r[3])
    eyem = ellipse(CX - 3, 24, 4.5, 3.2)
    cv.paint(eyem, hexc("1a1400"))
    cv.paint(erode(eyem), hexc("f0d838"))
    for y in range(22, 27):
        cv.px(CX - 3, y, "100c00")
    cv.px(CX - 4, 23, "fff8a0")
    glow(cv, CX - 3, 24, 7, "ffe840", 60)
    for fx in (CX - 8, CX - 2):  # fangs
        line(cv, [(fx, 37), (fx, 42)], "f4f4d8")
        line(cv, [(fx + 1, 37), (fx + 1, 40)], "d0d0a8")
        cv.px(fx, 43, "ffffff")


def orn_plain(cv):
    r = STYLES["plain"]["frame"]
    cap = poly([(CX - 10, 24), (CX - 5, 13), (CX + 7, 13), (CX + 10, 27), (CX + 7, 41), (CX - 5, 41), (CX - 10, 30)])
    bevel(cv, cap, r, noise=0.2, seed=12, thick=2)
    gem(cv, CX, 27, STYLES["plain"]["gem"], 5)


# icicles (frost) and spikes live in the body layer
def icicles(cv):
    rng = np.random.default_rng(31)
    r = STYLES["frost"]["frame"]
    x = BX0 + 14
    while x < BX1 - 12:
        w = int(rng.integers(3, 6))
        hgt = int(rng.integers(3, 7))
        pts = [(x, BY1 - 1), (x + w // 2, BY1 + hgt), (x + w, BY1 - 1)]
        m = poly(pts)
        cv.paint(m, hexc("bfe8fa"))
        cv.paint(m & ~sh(m, 0, -1) & m, hexc("f4fcff"))
        cv.px(x + w // 2, BY1 + hgt, "ffffff")
        x += w + int(rng.integers(3, 9))


# ---------------------------------------------------------------- styles
GEM_RED = Ramp("2a0400", "7a1000", "d02808", "ff6a28", "ffe0a0")
GEM_ICE = Ramp("0a2a50", "2068b0", "58b8f0", "b0e8ff", "ffffff")
GEM_VIOLET = Ramp("14002a", "4a1488", "9a3ae0", "d890ff", "ffffff")
GEM_FIRE = Ramp("3a0800", "902400", "e05010", "ffa030", "fff0a0")
GEM_GREEN = Ramp("0c2a08", "2a7a20", "58c038", "a8f070", "f0ffd0")
GEM_AMBER = Ramp("3a1c04", "8a4c0c", "d8901c", "ffd050", "fff8d0")
GEM_TUSK = Ramp("3a2814", "7a5a30", "c09858", "ecd498", "fff8e0")
GEM_VENOM = Ramp("0c2a00", "3a7a10", "80d020", "d0f850", "ffffe0")
GEM_BLUE = Ramp("0a1830", "1c4888", "3a80d8", "88c0ff", "ffffff")

STYLES = {
    "surt": dict(seed=1, frame=Ramp("0c0506", "221012", "3e2020", "62362a", "9a5a38"), plate=Ramp("0a0404", "2a1210", "4a2418", "7a4212", "c07a3c"),
                 inset=Ramp("100200", "200600", "3a0c02"), gem=GEM_RED, material=mat_lava, orn=orn_surt, spikes=5),
    "frost": dict(seed=2, frame=Ramp("10304e", "2a6aa0", "60b0e0", "a8e0f8", "f4fcff"), plate=Ramp("143a60", "3478b0", "78c4ec", "bcecfc", "ffffff"),
                  inset=Ramp("041424", "082a46", "103e66"), gem=GEM_ICE, material=mat_ice, orn=orn_frost, spikes=6, noise=0.12),
    "sunless": dict(seed=3, frame=Ramp("05000a", "140424", "281046", "42206e", "7a40b8"), plate=Ramp("08000e", "1c0834", "381660", "5a2c94", "a060f0"),
                    inset=Ramp("020004", "08001a", "140430"), gem=GEM_VIOLET, material=mat_void, orn=orn_void, spikes=4),
    "gate": dict(seed=4, frame=Ramp("0c0c10", "262830", "444854", "6c7080", "a4a8b8"), plate=Ramp("0e0e12", "2e3038", "50545e", "7e8290", "bcc0cc"),
                 inset=Ramp("060608", "101014", "1c1c22"), gem=GEM_FIRE, material=mat_iron, orn=orn_gate, spikes=0),
    "elkwight": dict(seed=5, frame=Ramp("2a2214", "5e5238", "9a8c68", "cfc4a0", "f6efd4"), plate=Ramp("2e2616", "665a3c", "a89a72", "dcd2ae", "faf4da"),
                     inset=Ramp("050a02", "0c1808", "162a0e"), gem=GEM_GREEN, material=mat_bone, orn=orn_elk, spikes=4),
    "deer": dict(seed=6, frame=Ramp("2e1604", "70400c", "b87a1c", "e8b038", "fff0a0"), plate=Ramp("341a06", "7a480e", "c88a22", "f0c048", "fff6b8"),
                 inset=Ramp("120800", "281200", "3e2006"), gem=GEM_AMBER, material=mat_gold, orn=orn_deer, spikes=3),
    "mammoth": dict(seed=7, frame=Ramp("2a1c12", "5a4030", "86644a", "b08c68", "dcc8a4"), plate=Ramp("2e2016", "624632", "92704f", "c0a07a", "ece0c4"),
                    inset=Ramp("0c0804", "1a120a", "2a1c12"), gem=GEM_TUSK, material=mat_fur, orn=orn_mammoth, spikes=0, noise=0.35),
    "lindworm": dict(seed=8, frame=Ramp("041208", "0c3016", "186a26", "34a038", "78d850"), plate=Ramp("041608", "0e3c1a", "1c7a2c", "3cb040", "98ec60"),
                     inset=Ramp("010802", "041408", "08240e"), gem=GEM_VENOM, material=mat_scales, orn=orn_worm, spikes=4),
    "phantom": dict(seed=10, frame=Ramp("10122c", "252e62", "3f4e94", "6a7cbb", "b4c2ea"), plate=Ramp("12142e", "29336a", "4d5da2", "7f90cc", "ccd6f4"),
                    inset=Ramp("06061a", "0e0e2c", "181840"), gem=GEM_GREEN, material=mat_scales, orn=orn_phantom, spikes=3),
    "plain": dict(seed=9, frame=Ramp("101216", "30343c", "565c68", "8890a0", "c4cad8"), plate=Ramp("121418", "343840", "5a606c", "8c94a4", "c8ceda"),
                  inset=Ramp("040506", "0c0e12", "181a20"), gem=GEM_BLUE, material=mat_steel, orn=orn_plain, spikes=0),
}


def make_frame(name):
    s = STYLES[name]
    cv = Canvas()
    body(cv, s)
    if name == "frost":
        icicles(cv)
    left = ornament(s["orn"])
    cv.over(left)
    cv.over(left.mirrored())
    plate(cv, s)
    if name == "deer":  # a gem crest on top of the plate
        gem(cv, W // 2, 5, GEM_AMBER, 5)
    if name == "sunless":
        gem(cv, W // 2, 5, GEM_VIOLET, 4)
    gloss(cv)
    return cv.image()


# ---------------------------------------------------------------- fill and back strips (212 wide, tiled twice to 424 for scrolling)
def vprof(h, top=1.0, bottom=0.0):
    return np.linspace(top, bottom, h)[:, None]


def fill_array(name):
    w, h = WW, WH
    xs, ys = grid(w, h)
    big = fbm(w, h, 12, 2, 40 + len(name))
    fine = fbm(w, h, 38, 6, 90 + len(name))
    if name == "surt":
        crust = fbm(w, h, 9, 2, 5)
        v = 0.62 + 0.2 * (fine - 0.5) + 0.22 * np.sin(np.pi * (ys + 0.5) / h) - 0.12
        v = np.where(crust > 0.6, 0.06 + 0.18 * fine, v)
        v = np.where((crust > 0.54) & (crust <= 0.6), v * 0.55 + 0.1, v)
        r = Ramp("1a0300", "5a0a00", "a81400", "e03a00", "ff7a10", "ffc030", "fff0a0")
        return r.at(v, xs, ys)
    if name == "frost":
        cid, d, gap = voronoi(w, h, 26, 3)
        cell = np.random.default_rng(4).random(26)[cid]
        v = 0.5 + 0.28 * vprof(h, 1, -0.6) + 0.22 * (cell - 0.5) - 0.1 * (fine - 0.5)
        v = np.where(gap < 1.5, v + 0.28, v)
        r = Ramp("0e3a78", "1e6cb8", "3aa0e0", "78d0f4", "b8ecfc", "f0fcff")
        return r.at(v, xs, ys)
    if name == "sunless":
        sw = np.sin(xs * 2 * np.pi * 3 / w + big * 6 + ys * 0.35) * 0.5 + 0.5
        v = 0.14 + 0.5 * sw * (0.35 + big) * 0.9 + 0.1 * vprof(h, 1, 0)
        star = np.random.default_rng(6).random((h, w)) > 0.985
        v = np.where(star, 0.95, v)
        r = Ramp("05000a", "1a0636", "3a0f6e", "6a22b8", "a855f0", "e0b0ff")
        return r.at(v, xs, ys)
    if name == "gate":
        local = (xs * 6) % w  # six plates, 'u' runs 0..1 across one
        u = local / w
        seam = (local < 18) | (local > w - 19)
        d = np.hypot((u - 0.5) * 2.2, (ys / (h - 1) - 0.45) * 1.4)
        heat = 0.95 - 0.55 * d + 0.3 * (big - 0.5) + 0.12 * (fine - 0.5)  # hottest in the middle of each plate
        v = np.clip(heat, 0.08, 1)
        crack = np.abs(fbm(w, h, 14, 3, 77) - 0.5) < 0.022  # white-hot cracks
        v = np.where(crack, 1.0, v)
        v = np.where(seam, 0.03 + 0.05 * fine, v)  # cold dark iron between the plates
        edge = (((local >= 18) & (local < 30)) | ((local > w - 31) & (local <= w - 19))) & ~crack
        v = np.where(edge, np.minimum(v, 0.2), v)  # glowing rim fades into the seam
        v = np.where(ys == 0, v * 0.6, v)
        v = np.where(ys == h - 1, v * 0.5, v)
        r = Ramp("0e0c0c", "34140a", "6c2208", "b84408", "ee7c1c", "ffc050", "fff4c0")
        return r.at(v, xs, ys)
    if name == "elkwight":
        grain = fbm(w, h, 6, 22, 7)
        v = 0.45 + 0.3 * (grain - 0.5) + 0.2 * vprof(h, 1, 0) + 0.12 * (fine - 0.5)
        spore = (np.random.default_rng(8).random((h, w)) > 0.992)
        v = np.where(spore, 0.97, v)
        r = Ramp("0c2208", "1c4a14", "2f7a22", "58a838", "92d85a", "d0f898")
        return r.at(v, xs, ys)
    if name == "deer":
        wave = np.sin((xs + ys * 2.2) * 2 * np.pi / 19) * 0.5 + 0.5
        leaf = np.sin((xs - ys * 2.2) * 2 * np.pi / 19) * 0.5 + 0.5
        v = 0.4 + 0.18 * wave * leaf + 0.28 * vprof(h, 1, 0) + 0.1 * (fine - 0.5)
        r = Ramp("3a1c04", "7a4410", "b87a1c", "e8aa34", "ffd460", "fff0b0")
        return r.at(v, xs, ys)
    if name == "mammoth":
        strand = pnoise(w, h, 114, 3, 12)
        v = 0.4 + 0.45 * vprof(h, 1, -0.3) + 0.25 * (strand - 0.5) + 0.1 * (fine - 0.5)
        r = Ramp("4a3220", "7a5a3c", "a88a64", "d0b890", "eee0c0", "fffaec")
        return r.at(v, xs, ys)
    if name == "phantom":  # wing skin: finger bones slanting through it, a green vein here and there
        bone = np.abs(((xs + ys * 0.8) % 26.5) - 13) < 0.9
        vein = np.abs(fbm(w, h, 16, 3, 21) - 0.5) < 0.02
        v = 0.42 + 0.3 * (big - 0.5) + 0.26 * vprof(h, 1, 0) + 0.1 * (fine - 0.5)
        v = np.where(bone, v + 0.22, v)
        out = Ramp("160f3c", "2c2268", "4a3c9c", "6c68c8", "9aa8ee", "d4e0ff").at(v, xs, ys)
        out[vein & ~bone] = hexc("7cf07a")
        return out
    if name == "lindworm":
        rows = ys // 4
        cx = (xs + (rows % 2) * 4) % 8
        cy = ys % 4
        d = np.hypot(cx - 3.5, (cy - 0.8) * 1.5)
        v = 0.78 - 0.5 * np.clip(d / 4.5, 0, 1) + 0.15 * (big - 0.5) + 0.12 * vprof(h, 0.5, -0.5)
        v = np.where(cy == 3, v - 0.15, v)
        r = Ramp("061a0a", "0f3a16", "1f6e22", "3aa030", "78d848", "c8f890")
        return r.at(v, xs, ys)
    v = 0.5 + 0.4 * vprof(h, 1, -0.4) + 0.08 * (fine - 0.5)  # plain: grey, tinted by the bar colour in code
    r = Ramp("505050", "787878", "a0a0a0", "c8c8c8", "e8e8e8", "ffffff")
    return r.at(v, xs, ys)


def back_array(name):
    w, h = WW, WH
    xs, ys = grid(w, h)
    fine = fbm(w, h, 30, 4, 7)
    tint = {"surt": "2a0600", "frost": "081c34", "sunless": "0a0014", "gate": "1c0a06", "elkwight": "0a1606", "deer": "1e1004", "mammoth": "1c120a",
            "lindworm": "04140a", "phantom": "0a0a24", "plain": "141414"}[name]
    t = hexc(tint)
    v = (0.55 + 0.5 * (fine - 0.5) + 0.25 * vprof(h, 1, 0))[..., None]
    out = t * v
    out[:3] *= 0.5  # shadowed under the top rim
    out[:2] *= 0.6
    if name == "sunless":
        stars = np.random.default_rng(1).random((h, w)) > 0.992
        out[stars] = hexc("5a2a9a")
    return np.clip(out, 0, 255)


def trail_array():
    w, h = WW, WH
    xs, ys = grid(w, h)
    v = 0.8 + 0.2 * vprof(h, 1, -0.5) + np.where(((xs + ys) % 4) == 0, -0.1, 0)
    v = np.where(ys == 0, 1.0, v)
    return Ramp("b8b8b8", "d8d8d8", "f0f0f0", "ffffff").at(v, xs, ys)


def sheen_image():
    """40 x 12 white band, slanted, soft on both sides; the alpha does the work."""
    xs, ys = grid(40, 12)
    d = np.abs(xs - 20 - (ys - 5.5) * 1.0)
    a = np.exp(-(d / 5.5) ** 2) * 255 * 0.55
    im = np.zeros((12, 40, 4), np.uint8)
    im[..., :3] = 255
    im[..., 3] = np.clip(a, 0, 255)
    return Image.fromarray(im, "RGBA")


def save_rgb(arr, path):
    Image.fromarray(np.clip(arr + 0.5, 0, 255).astype(np.uint8), "RGB").save(path)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name in STYLES:
        make_frame(name).save(OUT / f"{name}_frame.png")
        save_rgb(np.tile(fill_array(name), (1, 2, 1)), OUT / f"{name}_fill.png")
        save_rgb(back_array(name), OUT / f"{name}_back.png")
    save_rgb(trail_array(), OUT / "trail.png")
    sheen_image().save(OUT / "sheen.png")
    print("wrote", len(list(OUT.glob("*.png"))), "textures to", OUT)


if __name__ == "__main__":
    main()
