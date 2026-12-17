"""Pictures of planned buildings outside the game: every block's real model and texture, drawn from any side with a depth buffer.

  python scripts/build_preview.py <plan.json> <out.png> [yaw,pitch ...] [--cut y] [--res n] [--box x0,y0,z0,x1,y1,z1] [--size w,h]

plan.json (written by TownPreview): {"palette": ["minecraft:stone[...]", ...], "blocks": [[x, y, z, palette index], ...]}.
yaw 0 looks at the north side (a building's front, -z), 90 at the east side; pitch is how far down the camera looks. --cut y
leaves out everything from that height up (to see the rooms), --box keeps only a part, --res is texels a block side (default 8).
Run from the repo root.
"""
import functools
import json
import math
import os
import sys
import zipfile

import numpy as np
from PIL import Image

JAR = zipfile.ZipFile("build/moddev/artifacts/minecraft-patched-26.3.0.95-merged.jar")
TINT = {"grass_block_top": (145, 189, 89), "short_grass": (145, 189, 89), "tall_grass": (145, 189, 89), "fern": (145, 189, 89), "leaves": (119, 171, 47),
        "vine": (119, 171, 47), "water_still": (63, 118, 228)}
SHADE = {"up": 1.0, "down": 0.5, "north": 0.8, "south": 0.8, "west": 0.6, "east": 0.6}
DIRS = {"up": (0, 1, 0), "down": (0, -1, 0), "north": (0, 0, -1), "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0)}


def asset(ident, kind, ext):
    ns, path = ident.split(":") if ":" in ident else ("minecraft", ident)
    name = f"assets/{ns}/{kind}/{path}.{ext}"
    for root in ("src/main/resources", "src/generated/resources"):
        if os.path.exists(f"{root}/{name}"):
            return open(f"{root}/{name}", "rb")
    try:
        return JAR.open(name)
    except KeyError:
        return None


@functools.lru_cache(None)
def load(ident, kind):
    f = asset(ident, kind, "json")
    return json.load(f) if f else None


@functools.lru_cache(None)
def texture(ident, res):
    f = asset(ident, "textures", "png")
    if f is None:
        return np.full((res, res, 4), (255, 0, 255, 255), np.uint8)
    im = Image.open(f).convert("RGBA")
    w = im.width
    if im.height != w and im.height % w == 0:
        im = im.crop((0, 0, w, w))
    a = np.asarray(im).astype(float)
    for key, c in TINT.items():
        if key in ident.split("/")[-1]:
            a = a.copy()
            a[..., :3] *= np.array(c) / 255
            break
    return a


@functools.lru_cache(None)
def model(ident):
    """(elements, textures) with the parents followed."""
    m = load(ident, "models")
    if m is None:
        return [], {}
    el, tx = model(m["parent"]) if "parent" in m and "builtin" not in m["parent"] else ([], {})
    return m.get("elements", el), {**tx, **m.get("textures", {})}


def holds(when, props):
    if "OR" in when: return any(holds(w, props) for w in when["OR"])
    if "AND" in when: return all(holds(w, props) for w in when["AND"])
    return all(props.get(k) in str(v).lower().split("|") for k, v in when.items())


def variants(state):
    ident, _, rest = state.partition("[")
    props = dict(p.split("=") for p in rest.rstrip("]").split(",")) if rest else {}
    bs = load(ident, "blockstates")
    if bs is None:
        return []
    if "variants" in bs:
        for key, v in bs["variants"].items():
            if all(props.get(p.split("=")[0]) == p.split("=")[1] for p in key.split(",") if p):
                return [v[0] if isinstance(v, list) else v]
        return []
    out = []
    for part in bs["multipart"]:
        if "when" not in part or holds(part["when"], props):
            a = part["apply"]
            out.append(a[0] if isinstance(a, list) else a)
    return out


def spin(p, axis, deg):
    """Turns points round the block's middle (blockstate rotations: clockwise seen from above / from the east)."""
    a = math.radians(-deg)
    c, s = math.cos(a), math.sin(a)
    x, y, z = p[..., 0] - 0.5, p[..., 1] - 0.5, p[..., 2] - 0.5
    if axis == "y": x, z = x * c + z * s, -x * s + z * c
    elif axis == "x": y, z = y * c - z * s, y * s + z * c
    else: x, y = x * c - y * s, x * s + y * c
    return np.stack([x + 0.5, y + 0.5, z + 0.5], -1)


@functools.lru_cache(None)
def state_texels(state, res):
    """Per cull side (or None): points, normals, colours of a block state's faces in its own unit cube."""
    out = {}
    ident = state.split("[")[0]
    if ident in ("minecraft:water", "minecraft:lava"):
        faces = [({"from": [0, 0, 0], "to": [16, 14, 16], "faces": {"up": {"texture": "#t", "uv": [0, 0, 16, 16]}}}, {"t": f"block/{ident[10:]}_still"}, {})]
    else:
        faces = [(e, tx, v) for v in variants(state) for e, tx in [model(v["model"])] for e in e]
    for e, tx, v in faces:
        x0, y0, z0 = (c / 16 for c in e["from"])
        x1, y1, z1 = (c / 16 for c in e["to"])
        for side, f in e["faces"].items():
            t = f["texture"]
            while isinstance(t, str) and t.startswith("#"):
                t = tx.get(t[1:], "missing")
                if isinstance(t, dict): t = t.get("sprite", "missing")
            if isinstance(t, dict): t = t.get("sprite", "missing")
            im = texture(t, res)
            uv = f.get("uv") or {"up": [x0 * 16, z0 * 16, x1 * 16, z1 * 16], "down": [x0 * 16, 16 - z1 * 16, x1 * 16, 16 - z0 * 16],
                                 "north": [16 - x1 * 16, 16 - y1 * 16, 16 - x0 * 16, 16 - y0 * 16], "south": [x0 * 16, 16 - y1 * 16, x1 * 16, 16 - y0 * 16],
                                 "west": [z0 * 16, 16 - y1 * 16, z1 * 16, 16 - y0 * 16], "east": [16 - z1 * 16, 16 - y1 * 16, 16 - z0 * 16, 16 - y0 * 16]}[side]
            w, h = {"up": (x1 - x0, z1 - z0), "down": (x1 - x0, z1 - z0), "north": (x1 - x0, y1 - y0), "south": (x1 - x0, y1 - y0)}.get(side, (z1 - z0, y1 - y0))
            nu, nv = max(1, math.ceil(w * res)), max(1, math.ceil(h * res))
            u, q = np.meshgrid((np.arange(nu) + 0.5) / nu, (np.arange(nv) + 0.5) / nv)
            r = f.get("rotation", 0)
            uu, vv = {0: (u, q), 90: (q, 1 - u), 180: (1 - u, 1 - q), 270: (1 - q, u)}[r]
            n = im.shape[0]
            px = im[np.clip(((uv[1] + (uv[3] - uv[1]) * vv) / 16 * n).astype(int), 0, n - 1), np.clip(((uv[0] + (uv[2] - uv[0]) * uu) / 16 * n).astype(int), 0, n - 1)]
            X, Z = x0 + (x1 - x0) * u, z0 + (z1 - z0) * u
            Y = y1 - (y1 - y0) * q
            p = {"up": lambda: (X, np.full_like(u, y1), z0 + (z1 - z0) * q), "down": lambda: (X, np.full_like(u, y0), z1 - (z1 - z0) * q),
                 "north": lambda: (x1 - (x1 - x0) * u, Y, np.full_like(u, z0)), "south": lambda: (X, Y, np.full_like(u, z1)),
                 "west": lambda: (np.full_like(u, x0), Y, Z), "east": lambda: (np.full_like(u, x1), Y, z1 - (z1 - z0) * u)}[side]()
            p, nrm = np.stack(p, -1), np.array(DIRS[side], float)
            if "rotation" in e and "angle" in e["rotation"]:
                ro = e["rotation"]
                o = np.array(ro["origin"]) / 16 - 0.5
                p = spin(p - o, ro["axis"], -ro["angle"]) + o
                nrm = spin(nrm + 0.5, ro["axis"], -ro["angle"]) - 0.5
            for axis in ("x", "y"):
                if v.get(axis):
                    p, nrm = spin(p, axis, v[axis]), spin(nrm + 0.5, axis, v[axis]) - 0.5
            keep = px[..., 3] > 100
            if not keep.any(): continue
            solid = keep.all() and px[..., 3].min() > 250 and np.prod([w, h]) > 0.999
            main = max(DIRS, key=lambda k: float(np.dot(DIRS[k], nrm)))
            at = float(p[..., [0, 1, 2][[abs(c) for c in DIRS[main]].index(1)]].mean())
            edge = abs(at - (1 if sum(DIRS[main]) > 0 else 0)) < 1e-3
            c = px[keep][:, :3] * SHADE[main]
            out.setdefault((main if edge else None), []).append((p[keep], np.broadcast_to(nrm, (int(keep.sum()), 3)), c, solid))
    cull = {k: (np.concatenate([a[0] for a in v]), np.concatenate([a[1] for a in v]), np.concatenate([a[2] for a in v])) for k, v in out.items()}
    return cull, {k for k, v in out.items() if k and any(a[3] for a in v)}


def scene(plan, res, cut=None, box=None):
    pal = plan["palette"]
    b = np.array(plan["blocks"], np.int64)
    if cut is not None: b = b[b[:, 1] < cut]
    if box: b = b[np.all((b[:, :3] >= box[:3]) & (b[:, :3] <= box[3:]), axis=1)]
    lo = b[:, :3].min(0) - 1
    dim = b[:, :3].max(0) - lo + 2
    grid = np.zeros(dim, np.int32)
    q = b[:, :3] - lo
    grid[q[:, 0], q[:, 1], q[:, 2]] = b[:, 3] + 1
    b = np.concatenate([np.stack(np.nonzero(grid), 1), grid[np.nonzero(grid)][:, None] - 1], 1)  # the last block set at a spot
    full = {}
    for side in DIRS:
        full[side] = np.array([False] + [side in state_texels(s, res)[1] if "air" not in s.split("[")[0].split(":")[1].split("_") else False for s in pal])
    back = {"up": "down", "down": "up", "north": "south", "south": "north", "west": "east", "east": "west"}
    P, N, C = [], [], []
    for i, s in enumerate(pal):
        at = b[b[:, 3] == i][:, :3]
        if not len(at): continue
        for side, (p, n, c) in state_texels(s, res)[0].items():
            here = at
            if side:
                nb = at + DIRS[side]
                here = at[~full[back[side]][grid[nb[:, 0], nb[:, 1], nb[:, 2]]]]
            if not len(here): continue
            P.append((here[:, None, :] + p[None]).reshape(-1, 3).astype(np.float32))
            N.append(np.tile(n, (len(here), 1)).astype(np.float32))
            C.append(np.tile(c, (len(here), 1)).astype(np.float32))
    P = np.concatenate(P) + lo
    return P, np.concatenate(N), np.concatenate(C)


def view(P, N, C, yaw, pitch, size, res):
    a, e = math.radians(yaw), math.radians(pitch)
    toward = np.array([math.sin(a) * math.cos(e), math.sin(e), -math.cos(a) * math.cos(e)], np.float32)
    right = np.array([-math.cos(a), 0, -math.sin(a)], np.float32)
    up = np.cross(toward, right)
    if up[1] < 0: up = -up
    k = N @ toward > 0.01
    p, c = P[k], C[k]
    sx, sy, d = p @ right, p @ up, p @ toward
    px = min(size[0] * 0.96 / (np.ptp(sx) + 1), size[1] * 0.96 / (np.ptp(sy) + 1))
    sx = (sx - (sx.max() + sx.min()) / 2) * px + size[0] / 2
    sy = size[1] / 2 - (sy - (sy.max() + sy.min()) / 2) * px
    img = np.zeros((size[1], size[0], 3), np.float32) + (150, 184, 214)
    r = max(1, math.ceil(px / res * 1.25))
    order = np.argsort(d)
    sx, sy, c = sx[order], sy[order], c[order]
    z = np.full((size[1], size[0]), -1, np.int64)
    for dx in range(r):
        for dy in range(r):
            xs, ys = (sx - r / 2 + dx + 0.5).astype(int), (sy - r / 2 + dy + 0.5).astype(int)
            ok = (xs >= 0) & (xs < size[0]) & (ys >= 0) & (ys < size[1])
            zz = np.full(z.shape, -1, np.int64)
            zz[ys[ok], xs[ok]] = np.nonzero(ok)[0]  # ascending depth: the last written is the nearest
            z = np.maximum(z, zz)
    hit = z >= 0
    img[hit] = c[z[hit]]
    return Image.fromarray(img.clip(0, 255).astype(np.uint8))


def main():
    av = sys.argv[1:]
    opt = {}
    while any(a.startswith("--") for a in av):
        i = next(i for i, a in enumerate(av) if a.startswith("--"))
        opt[av[i][2:]] = av[i + 1]
        del av[i:i + 2]
    plan = json.load(open(av[0]))
    res = int(opt.get("res", 8))
    P, N, C = scene(plan, res, int(opt["cut"]) if "cut" in opt else None, [int(v) for v in opt["box"].split(",")] if "box" in opt else None)
    views = [tuple(float(v) for v in a.split(",")) for a in av[2:]] or [(35, 25), (215, 25)]
    size = tuple(int(v) for v in opt.get("size", "1100,800").split(","))
    cols = 1 if len(views) == 1 else 2
    out = Image.new("RGB", (size[0] * cols, size[1] * math.ceil(len(views) / cols)))
    for i, (y, p) in enumerate(views):
        out.paste(view(P, N, C, y, p, size, res), (i % cols * size[0], i // cols * size[1]))
    out.save(av[1])
    print(av[1], out.size, f"{len(P) / 1e6:.1f} M texels")


if __name__ == "__main__":
    main()
