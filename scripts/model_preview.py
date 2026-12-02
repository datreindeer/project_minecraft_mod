"""Pictures of a box_paint model outside the game, to judge a creature from every side before it goes in.

Every painted texel is put where it sits on the model (as box_paint.paint places it), lit as the game lights faces
(top bright, sides less, bottom dark; glowing texels full bright), and drawn from a few directions with a depth buffer.
preview(model, uv, size, skin, glow, path, pose=None): pose as critter_paint.world takes it.
"""
import math

import numpy as np
from PIL import Image, ImageDraw

from box_paint import face_texels
from critter_paint import NORMALS, mv, world

SHADE = {"top": 1.0, "bottom": 0.5, "front": 0.8, "back": 0.8, "left": 0.62, "right": 0.62}
MIRROR_FACE = {"left": "right", "right": "left"}


def texels(model, uv, k, skin, glow, pose, grow=None):
    """grow: {cube key: g}, a CubeDeformation g (the box drawn g bigger each way, its texels spread over it)."""
    sk, gl = np.asarray(skin.convert("RGBA")), np.asarray(glow.convert("RGBA")) if glow else None
    pos, nrm, col, two = [], [], [], []
    parts = model if isinstance(model, list) else model.parts
    for p in parts:
        R, t = world(parts, p["name"], pose)
        for c in p["cubes"]:
            u, v = uv[c["key"]]
            x0, y0, z0, w, hh, d = c["box"]
            flat = 0 in (w, hh, d)
            for face, tx, ty, x, y, z, *_ in face_texels(u, v, x0, y0, z0, w, hh, d, k):
                rgba = sk[ty, tx]
                if rgba[3] < 128:
                    continue
                g = (grow or {}).get(c["key"], 0)
                if g:
                    x, y, z = (a0 + aw / 2 + (a - a0 - aw / 2) * (aw + 2 * g) / aw for a, a0, aw in ((x, x0, w), (y, y0, hh), (z, z0, d)))
                if c["mirror"]:  # vanilla flips a mirrored box's texels across its own width
                    x = 2 * x0 + w - x
                    face = MIRROR_FACE.get(face, face)
                shine = gl is not None and gl[ty, tx][3] > 0
                f = 1.0 if shine else SHADE[face]
                pos.append([a + b for a, b in zip(mv(R, (x, y, z)), t)])
                nrm.append(mv(R, NORMALS[face]))
                col.append([min(255, ch * f) for ch in rgba[:3]])
                two.append(flat)
    return np.array(pos), np.array(nrm), np.array(col), np.array(two)


def view(pos, nrm, col, two, yaw, pitch, px, size, k, centre):
    cy, sy, cp, sp = math.cos(yaw), math.sin(yaw), math.cos(pitch), math.sin(pitch)
    toward = np.array([sy * cp, -sp, -cy * cp])  # from the model to the camera (model y points down)
    right = np.array([cy, 0, sy])
    up = np.cross(toward, right)
    up = -up if up[1] > 0 else up  # screen up is model -y
    keep = two | (nrm @ toward > 0.02)
    p, c = pos[keep] - centre, col[keep]
    sx = p @ right * px + size[0] / 2
    sy_ = -(p @ up) * px + size[1] * 0.5
    depth = p @ toward
    img = np.zeros((size[1], size[0], 3)) + (34, 14, 18)
    r = max(1, int(math.ceil(px / k * 1.4)))
    xs, ys, ds, cs = [], [], [], []
    for dx in range(r):
        for dy in range(r):
            xs.append((sx - r / 2 + dx).astype(int))
            ys.append((sy_ - r / 2 + dy).astype(int))
            ds.append(depth)
            cs.append(c)
    xs, ys, ds, cs = (np.concatenate(v) for v in (xs, ys, ds, cs))
    ok = (xs >= 0) & (xs < size[0]) & (ys >= 0) & (ys < size[1])
    xs, ys, ds, cs = xs[ok], ys[ok], ds[ok], cs[ok]
    order = np.argsort(ds)  # far first, so the nearest texel is written last at every pixel
    img[ys[order], xs[order]] = cs[order]
    return Image.fromarray(img.astype(np.uint8), "RGB")


def preview(model, uv, size, skin, glow, path, pose=None, k=1, px=None, cell=(360, 460), title=""):
    pos, nrm, col, two = texels(model, uv, k, skin, glow, pose)
    centre = (pos.min(0) + pos.max(0)) / 2
    px = min(cell) * 0.86 / max(1e-3, 2 * np.linalg.norm(pos - centre, axis=1).max()) if px is None else px
    views = [("front", 0.0, 0.12), ("three-quarter", 0.75, 0.25), ("side", 1.5708, 0.05), ("back", 3.1416, 0.15),
             ("from above", 0.5, 0.75)]
    out = Image.new("RGB", (cell[0] * len(views), cell[1] + 26), (20, 10, 12))
    d = ImageDraw.Draw(out)
    for i, (name, yaw, pitch) in enumerate(views):
        out.paste(view(pos, nrm, col, two, yaw, pitch, px, cell, k, centre), (i * cell[0], 26))
        d.text((i * cell[0] + 8, 6), f"{title}  {name}", fill=(230, 210, 200))
    out.save(path)
    return out


def multi_preview(models, path, pose=None, cell=(360, 460), title=""):
    """Several models drawn together, each (parts, uv, skin, glow, grow) in the same model space (layers of one creature)."""
    arrs = [texels(parts, uv, 1, skin, glow, pose, grow) for parts, uv, skin, glow, grow in models]
    pos, nrm, col, two = (np.concatenate([a[i] for a in arrs]) for i in range(4))
    centre = (pos.min(0) + pos.max(0)) / 2
    px = min(cell) * 0.86 / max(1e-3, 2 * np.linalg.norm(pos - centre, axis=1).max())
    views = [("front", 0.0, 0.12), ("three-quarter", 0.75, 0.25), ("side", 1.5708, 0.05), ("back", 3.1416, 0.15),
             ("from above", 0.5, 0.75)]
    out = Image.new("RGB", (cell[0] * len(views), cell[1] + 26), (20, 10, 12))
    d = ImageDraw.Draw(out)
    for i, (name, yaw, pitch) in enumerate(views):
        out.paste(view(pos, nrm, col, two, yaw, pitch, px, cell, 1, centre), (i * cell[0], 26))
        d.text((i * cell[0] + 8, 6), f"{title}  {name}", fill=(230, 210, 200))
    out.save(path)
    return out
