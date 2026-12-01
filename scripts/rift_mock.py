"""A small voxel ray caster for concept pictures of the Rift (scripts/draw_rift_blocks.py): block models made of boxes
with 16 x 16 textures, Minecraft's face shading and corner shadows, point lights, red fog and the Rift's own Eye in the
sky. No bloom: shaders are off in the Rift. Needs numpy and Pillow.
"""
import math
from pathlib import Path

import numpy as np
from PIL import Image

SKY_TEX = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical/textures/environment/rift"


# natural textures whose tops the game would turn at random
TURNED = {"ash", "ashstone", "strata", "cobble", "fissure", "bone", "soot", "iron", "tiles", "ashtiles"}


class Box:
    """One box of a block model, in sixteenths. tex: one texture name, or (side, top)."""

    def __init__(self, lo, hi, tex):
        self.lo = np.array(lo, np.float32) / 16
        self.hi = np.array(hi, np.float32) / 16
        self.side, self.top = tex if isinstance(tex, tuple) else (tex, tex)


class World:
    def __init__(self, size, textures):
        """textures: name -> (rgba uint8 16x16x4, glow uint8 16x16x4 or None)."""
        self.grid = np.zeros(size, np.int16)
        self.names = list(textures)
        self.rgba = np.stack([textures[n][0] for n in self.names]).astype(np.float32) / 255
        blank = np.zeros((16, 16, 4), np.uint8)
        self.glow = np.stack([blank if textures[n][1] is None else textures[n][1]
                              for n in self.names]).astype(np.float32) / 255
        self.models = [None]
        self.ids = {}
        self.solid = [False]
        self.lights = []
        self.chains = []  # (from, to, sag, link length): great chains, drawn as one entity, not as blocks
        self.embers = []  # (point, colour, size in blocks): the biome's drifting particles
        # "name~2" is another look of "name"; the game's weighted blockstate variants. They lie next to each other.
        self.variants = np.array([sum(1 for m in self.names[i:] if m.split("~")[0] == n) if "~" not in n else 1
                                  for i, n in enumerate(self.names)])
        self.turns = np.array([n.split("~")[0] in TURNED for n in self.names])

    def define(self, name, boxes, solid=False):
        self.ids[name] = len(self.models)
        self.models.append([(b, self.names.index(b.side), self.names.index(b.top)) for b in boxes])
        self.solid.append(solid)

    def cube(self, name, side, top=None):
        self.define(name, [Box((0, 0, 0), (16, 16, 16), (side, top or side))], True)

    def set(self, x, y, z, name):
        if all(0 <= v < s for v, s in zip((x, y, z), self.grid.shape)):
            self.grid[int(x), int(y), int(z)] = 0 if name is None else self.ids[name]

    def get(self, x, y, z):
        if all(0 <= v < s for v, s in zip((x, y, z), self.grid.shape)):
            i = self.grid[x, y, z]
            return None if i == 0 else next(k for k, v in self.ids.items() if v == i)
        return None

    def fill(self, a, b, name):
        lo = [max(0, int(min(p, q))) for p, q in zip(a, b)]
        hi = [min(s, int(max(p, q)) + 1) for p, q, s in zip(a, b, self.grid.shape)]
        if all(h > low for low, h in zip(lo, hi)):
            self.grid[lo[0]:hi[0], lo[1]:hi[1], lo[2]:hi[2]] = 0 if name is None else self.ids[name]

    def light(self, pos, colour, radius):
        self.lights.append((np.array(pos, np.float32), np.array(colour, np.float32) / 255, float(radius)))


# ---------------------------------------------------------------- sky

def _hash(ix, iy):
    n = (ix.astype(np.int64) * 374761393 + iy.astype(np.int64) * 668265263) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) & 0xFFFF).astype(np.float32) / 65535


def _value(x, y):
    ix, iy = np.floor(x), np.floor(y)
    tx, ty = x - ix, y - iy
    tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
    a, b = _hash(ix, iy), _hash(ix + 1, iy)
    c, d = _hash(ix, iy + 1), _hash(ix + 1, iy + 1)
    return (a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty


def _fbm(x, y):
    out, amp = 0, 0.5
    for i in range(5):
        out = out + amp * _value(x * 2 ** i + 17 * i, y * 2 ** i + 5 * i)
        amp *= 0.5
    return out


def _stops(t, stops):
    xs = [s[0] for s in stops]
    return np.stack([np.interp(t, xs, [s[1][c] for s in stops]) for c in range(3)], -1).astype(np.float32) / 255


HORIZON = (116, 26, 12)
SILHOUETTE = (24, 3, 5)  # the Keep from afar, as the sky will paint it in the game


def sky(d, eye_dir, eye_size):
    up = d[:, 1]
    col = _stops(up, [(-1, (22, 4, 4)), (-0.12, (60, 10, 6)), (0.0, HORIZON), (0.08, (86, 14, 8)),
                      (0.25, (48, 6, 8)), (0.6, (26, 3, 7)), (1.0, (12, 1, 4))])
    # clouds on a flat ceiling, so that they crowd together towards the horizon
    k = 1.0 / (np.maximum(up, 0) + 0.16)
    cx, cz = d[:, 0] * k, d[:, 2] * k
    warp = _fbm(cx * 0.9, cz * 0.9)
    c = _fbm(cx * 1.7 + warp * 2.2, cz * 1.7 + warp * 1.3)
    smoke = np.clip((c - 0.48) * 4.5, 0, 1)[:, None] * np.clip(up * 9, 0, 1)[:, None]
    lit = np.clip((c - 0.40) * 6, 0, 1) * np.clip((0.55 - c) * 7, 0, 1) * np.clip(up * 9, 0, 1)
    col = col * (1 - smoke * 0.82) + np.array((24, 3, 3), np.float32) / 255 * smoke * 0.82
    col += lit[:, None] * np.array((70, 20, 4), np.float32) / 255
    # the Eye, from the mod's own textures
    f = np.array(eye_dir, np.float32)
    f /= np.linalg.norm(f)
    right = np.cross(f, (0, 1, 0)).astype(np.float32)
    right /= np.linalg.norm(right)
    upv = np.cross(right, f)
    front = d @ f
    u = (d @ right) / np.maximum(front, 1e-3) / eye_size
    v = (d @ upv) / np.maximum(front, 1e-3) / eye_size
    for name, sx, sy, add in (("halo", 1.7, 1.7, True), ("eye", 1.0, 0.5, False), ("pupil", 0.5, 0.5, False)):
        img = np.asarray(Image.open(SKY_TEX / f"{name}.png").convert("RGBA"), np.float32) / 255
        hh, ww = img.shape[:2]
        aspect = hh / ww if name == "eye" else 1.0
        tu = u / sx * 0.5 + 0.5
        tv = 0.5 - v / (aspect if name == "eye" else sy) * 0.5
        inside = (front > 0.2) & (tu >= 0) & (tu < 1) & (tv >= 0) & (tv < 1)
        s = img[(tv[inside] * hh).astype(int), (tu[inside] * ww).astype(int)]
        a = s[:, 3:4]
        if add:
            col[inside] += s[:, :3] * a * 0.75
        else:
            col[inside] = col[inside] * (1 - a) + s[:, :3] * a
    return np.clip(col, 0, 1)


# ---------------------------------------------------------------- ray casting

def render(world, cam, target, size=(1600, 900), fov=72, fog=150.0, ambient=(150, 104, 104), eye_dir=(0, 0.6, 1),
           eye_size=0.2, sea=None, ortho=None, background=None, chunk=240000, smooth=2, fog_cap=0.76, silhouette=170.0):
    """smooth: rays per pixel side, averaged down, which does the work of the game's mipmaps."""
    smooth = 1 if size[0] <= 800 and ortho is None else smooth
    w, h = size[0] * smooth, size[1] * smooth
    cam = np.array(cam, np.float32)
    fwd = np.array(target, np.float32) - cam
    fwd /= np.linalg.norm(fwd)
    right = np.cross(fwd, (0, 1, 0)).astype(np.float32)
    right /= np.linalg.norm(right)
    up = np.cross(right, fwd).astype(np.float32)
    # +x east, +z north: seen looking north, east is on the right
    right = -right
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    sx = (xs + 0.5 - w / 2) / (w / 2)
    sy = (h / 2 - ys - 0.5) / (w / 2)
    if ortho is None:
        t = math.tan(math.radians(fov) / 2)
        dirs = fwd + (sx[..., None] * right + sy[..., None] * up) * t
        origins = np.broadcast_to(cam, dirs.shape)
    else:
        origins = cam + (sx[..., None] * right + sy[..., None] * up) * ortho
        dirs = np.broadcast_to(fwd, origins.shape)
    dirs = dirs.reshape(-1, 3).astype(np.float32)
    dirs = dirs / np.linalg.norm(dirs, axis=1, keepdims=True)
    origins = origins.reshape(-1, 3).astype(np.float32)
    origins = np.ascontiguousarray(origins)
    world.solid_grid = np.array(world.solid)[world.grid]
    world.fog_cap = fog_cap
    world.silhouette = silhouette
    out = np.zeros_like(dirs)
    depth = np.zeros(len(dirs), np.float32)
    for i in range(0, len(dirs), chunk):
        o, d = origins[i:i + chunk], dirs[i:i + chunk]
        out[i:i + chunk], depth[i:i + chunk] = _shade(world, o, d, fog, np.array(ambient, np.float32) / 255,
                                                      eye_dir, eye_size, sea, background)
    if world.chains and ortho is None:
        _chains(world, out, depth, origins, dirs, cam, fwd, right, up, t, w, h, fog,
                np.array(ambient, np.float32) / 255)
    if world.embers and ortho is None:
        _embers(world, out.reshape(h, w, 3), depth.reshape(h, w), cam, fwd, right, up, t)
    picture = Image.fromarray((np.clip(out, 0, 1) * 255).astype(np.uint8).reshape(h, w, 3), "RGB")
    return picture.resize(size, Image.LANCZOS) if smooth > 1 else picture


def _links(a, b, sag, length):
    """The bars of a chain's links as oriented boxes (centre, axes as rows, half sizes, link number). Each link is a
    ring of four bars, turned a quarter from its neighbour and overlapping it, so that they grip each other."""
    a, b = np.array(a, np.float32), np.array(b, np.float32)
    steps = 200
    t = np.linspace(0, 1, steps + 1)
    path = a + (b - a) * t[:, None]
    path[:, 1] -= sag * 4 * t * (1 - t)
    along = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(path, axis=0), axis=1))])
    pitch = length * 0.68
    wide, bar = length * 0.31, length * 0.11
    for n in range(int(along[-1] / pitch) + 1):
        at = n * pitch + pitch / 2
        if at > along[-1]:
            break
        centre = np.array([np.interp(at, along, path[:, i]) for i in range(3)], np.float32)
        ahead = np.array([np.interp(at + 0.5, along, path[:, i]) - np.interp(at - 0.5, along, path[:, i])
                          for i in range(3)], np.float32)
        ahead /= np.linalg.norm(ahead)
        helper = np.array((0, 1, 0) if abs(ahead[1]) < 0.92 else (1, 0, 0), np.float32)
        u = np.cross(ahead, helper)
        u /= np.linalg.norm(u)
        v = np.cross(ahead, u)
        side, flat = (u, v) if n % 2 == 0 else (v, u)
        axes = np.stack([ahead, side, flat]).astype(np.float32)
        for sign in (-1, 1):
            yield centre + side * sign * wide, axes, np.array((length / 2 - bar, bar, bar), np.float32), n
            yield centre + ahead * sign * (length / 2 - bar), axes, np.array((bar, wide + bar, bar), np.float32), n


def _chains(world, out, depth, origins, dirs, cam, fwd, right, up, tan, w, h, fog, ambient):
    index = np.arange(w * h).reshape(h, w)
    iron = np.array((60, 52, 58), np.float32) / 255
    for a, b, sag, length in world.chains:
        for centre, axes, half, number in _links(a, b, sag, length):
            v = centre - cam
            z = float(v @ fwd)
            radius = float(np.linalg.norm(half))
            if z < radius + 0.5:
                continue
            sx, sy = w / 2 + (v @ right) / z / tan * w / 2, h / 2 - (v @ up) / z / tan * w / 2
            reach = radius / (z - radius) / tan * w / 2 * 1.5 + 2
            x0, x1 = max(0, int(sx - reach)), min(w, int(sx + reach) + 1)
            y0, y1 = max(0, int(sy - reach)), min(h, int(sy + reach) + 1)
            if x0 >= x1 or y0 >= y1:
                continue
            idx = index[y0:y1, x0:x1].ravel()
            o = (origins[idx] - centre) @ axes.T
            d = dirs[idx] @ axes.T
            inv = 1.0 / np.where(np.abs(d) < 1e-6, 1e-6, d)
            t0, t1 = (-half - o) * inv, (half - o) * inv
            near = np.minimum(t0, t1)
            tn, tf = near.max(1), np.maximum(t0, t1).min(1)
            hit = (tf >= tn) & (tn > 0) & (tn < depth[idx])
            if not hit.any():
                continue
            idx, tn, face = idx[hit], tn[hit], near[hit].argmax(1)
            normals = axes[face] * -np.sign(d[hit][np.arange(len(face)), face])[:, None]
            point = origins[idx] + dirs[idx] * tn[:, None]
            light = np.broadcast_to(ambient, point.shape).copy()
            for lp, colour, reach_ in world.lights:
                delta = lp - centre
                dist = float(np.linalg.norm(delta))
                if dist < reach_:
                    facing = np.clip(normals @ delta / max(dist, 0.5) + 0.45, 0.2, 1)
                    light += colour * (facing * (1 - dist / reach_) ** 1.6)[:, None] * 1.7
            light = light / np.maximum(light.max(1, keepdims=True) / 1.6, 1)
            # pitted iron: a speckle fixed to the metal, and a red gleam on whatever faces down to the Ichor
            q = np.floor(point * 8).astype(np.int64)
            speck = 0.8 + 0.4 * _hash(q[:, 0] + q[:, 1] * 57, q[:, 2] + number)
            shade = 0.72 + 0.3 * normals[:, 1] + 0.1 * np.abs(normals[:, 0])
            colour = iron * light * (shade * speck)[:, None]
            colour += np.clip(-normals[:, 1:2], 0, 1) * np.array((0.16, 0.02, 0.01), np.float32)
            f = np.minimum(1 - np.exp(-(tn / fog) ** 1.6), world.fog_cap)[:, None]
            colour = colour * (1 - f) + np.array(HORIZON, np.float32) / 255 * 0.55 * f
            out[idx] = colour
            depth[idx] = tn


def _embers(world, img, depth, cam, fwd, right, up, tan):
    """Small glowing squares, hidden behind whatever stands in front of them."""
    h, w = depth.shape
    for point, colour, size in world.embers:
        v = np.array(point, np.float32) - cam
        z = float(v @ fwd)
        if z < 11:
            continue
        sx = int(w / 2 + (v @ right) / z / tan * w / 2)
        sy = int(h / 2 - (v @ up) / z / tan * w / 2)
        half = max(1, min(w // 640, int(size / z / tan * w / 4)))
        x0, x1, y0, y1 = max(0, sx - half), min(w, sx + half), max(0, sy - half), min(h, sy + half)
        if x0 < x1 and y0 < y1:
            front = depth[y0:y1, x0:x1] > np.linalg.norm(v)
            img[y0:y1, x0:x1][front] = np.array(colour, np.float32) / 255


def _boxes(world, kind, o, d, cell):
    """Nearest opaque texel of this block model along each ray; returns hit mask, t, rgb, glow, axis, uv."""
    n = len(o)
    best = np.full(n, np.inf, np.float32)
    rgb, glow = np.zeros((n, 3), np.float32), np.zeros((n, 3), np.float32)
    axis, uvs = np.zeros(n, np.int8), np.zeros((n, 2), np.float32)
    inv = 1.0 / np.where(np.abs(d) < 1e-6, 1e-6, d)
    for box, side, top in world.models[kind]:
        t0 = (cell + box.lo - o) * inv
        t1 = (cell + box.hi - o) * inv
        near, far = np.minimum(t0, t1), np.maximum(t0, t1)
        tn, tf = near.max(1), far.min(1)
        for t, ax in ((tn, near.argmax(1)), (tf, far.argmin(1))):  # the back faces show through cut-outs
            ok = (tf >= tn) & (t > 1e-3) & (t < best)
            if not ok.any():
                continue
            idx = np.nonzero(ok)[0]
            p = o[idx] + d[idx] * t[idx, None] - cell[idx]
            a = ax[idx]
            u = np.where(a == 0, p[:, 2], p[:, 0])
            v = np.where(a == 1, p[:, 2], 1 - p[:, 1])
            tx = np.clip((u * 16).astype(int), 0, 15)
            ty = np.clip((v * 16).astype(int), 0, 15)
            tex = np.where(a == 1, top, side)
            cc = cell[idx].astype(np.int64)
            h = (cc[:, 0] * 73856093) ^ (cc[:, 1] * 19349663) ^ (cc[:, 2] * 83492791)
            h = ((h ^ (h >> 11)) * 668265263) >> 7
            turn = np.where((a == 1) & world.turns[tex], (h >> 5) % 4, 0)
            tx, ty = (np.select([turn == 1, turn == 2, turn == 3], [15 - ty, 15 - tx, ty], tx),
                      np.select([turn == 1, turn == 2, turn == 3], [tx, 15 - ty, 15 - tx], ty))
            tex = tex + (h % 1009) % world.variants[tex]
            colour = world.rgba[tex, ty, tx]
            solid = colour[:, 3] > 0.5
            idx, colour, tex, tx, ty, a, u, v = (z[solid] for z in (idx, colour, tex, tx, ty, a, u, v))
            g = world.glow[tex, ty, tx]
            best[idx] = t[idx]
            rgb[idx] = colour[:, :3]
            glow[idx] = g[:, :3] * g[:, 3:4]
            axis[idx] = a
            uvs[idx, 0], uvs[idx, 1] = u, v
    return np.isfinite(best), best, rgb, glow, axis, uvs


def _shade(world, o, d, fog, ambient, eye_dir, eye_size, sea, background):
    n = len(o)
    shape = np.array(world.grid.shape)
    inv = 1.0 / np.where(np.abs(d) < 1e-6, 1e-6, d)
    # enter the grid
    t0, t1 = (0 - o) * inv, (shape - o) * inv
    start = np.maximum(np.minimum(t0, t1).max(1), 0)
    end = np.maximum(t0, t1).min(1)
    active = np.nonzero(end > start)[0]
    pos = o + d * (start + 1e-4)[:, None]
    cell = np.floor(pos).astype(np.int32)
    step = np.where(d >= 0, 1, -1).astype(np.int32)
    t_delta = np.abs(inv)
    t_max = (cell + (step > 0) - o) * inv

    hit_t = np.full(n, np.inf, np.float32)
    hit_rgb, hit_glow = np.zeros((n, 3), np.float32), np.zeros((n, 3), np.float32)
    hit_axis, hit_uv = np.zeros(n, np.int8), np.zeros((n, 2), np.float32)
    hit_cell, hit_full = np.zeros((n, 3), np.int32), np.zeros(n, bool)

    while len(active):
        c = cell[active]
        inside = ((c >= 0) & (c < shape)).all(1)
        active, c = active[inside], c[inside]
        kinds = world.grid[c[:, 0], c[:, 1], c[:, 2]]
        done = np.zeros(len(active), bool)
        for kind in np.unique(kinds[kinds > 0]):
            sel = np.nonzero(kinds == kind)[0]
            rays = active[sel]
            hit, t, rgb, glow, axis, uv = _boxes(world, kind, o[rays], d[rays], c[sel].astype(np.float32))
            r = rays[hit]
            hit_t[r], hit_rgb[r], hit_glow[r] = t[hit], rgb[hit], glow[hit]
            hit_axis[r], hit_uv[r] = axis[hit], uv[hit]
            hit_cell[r], hit_full[r] = c[sel][hit], world.solid[kind]
            done[sel[hit]] = True
        active = active[~done]
        if not len(active):
            break
        ax = t_max[active].argmin(1)
        cell[active, ax] += step[active, ax]
        t_max[active, ax] += t_delta[active, ax]

    # sky, or the endless sea of Ichor under everything
    out = sky(d, eye_dir, eye_size) if background is None else np.broadcast_to(
        np.array(background, np.float32) / 255, d.shape).copy()
    if sea is not None:
        down = d[:, 1] < -1e-4
        ts = np.where(down, (sea - o[:, 1]) * inv[:, 1], np.inf)
        wet = down & (ts > 0) & (ts < hit_t)
        idx = np.nonzero(wet)[0]
        p = o[idx] + d[idx] * ts[idx, None]
        tex = world.names.index("ichor")
        tx = np.floor(p[:, 0] * 16).astype(int) % 16
        ty = np.floor(p[:, 2] * 16).astype(int) % 16
        swell = 0.78 + 0.5 * _fbm(p[:, 0] * 0.07, p[:, 2] * 0.07)
        sea_rgb = world.rgba[tex, ty, tx][:, :3] * swell[:, None]
        g = world.glow[tex, ty, tx]
        vein = np.clip((_fbm(p[:, 0] * 0.21 + 40, p[:, 2] * 0.21) - 0.55) * 7, 0, 1)
        sea_rgb += g[:, :3] * g[:, 3:4] * vein[:, None]
        f = (1 - np.exp(-(ts[idx] / (fog * 1.5)) ** 1.5))[:, None]
        out[idx] = sea_rgb * (1 - f) + np.array(HORIZON, np.float32) / 255 * 0.8 * f
        hit_t[idx] = np.inf

    depth = hit_t.copy()
    if sea is not None:
        depth[wet] = ts[wet]
    idx = np.nonzero(np.isfinite(hit_t))[0]
    if not len(idx):
        return out, depth
    axis = hit_axis[idx].astype(int)
    rows = np.arange(len(idx))
    normal = np.zeros((len(idx), 3), np.float32)
    normal[rows, axis] = -step[idx, axis]
    point = o[idx] + d[idx] * hit_t[idx, None]
    shade = np.where(axis == 1, np.where(normal[:, 1] > 0, 1.0, 0.55), np.where(axis == 2, 0.82, 0.64))

    # corner shadows, as the game's smooth lighting draws them
    ao = np.ones(len(idx), np.float32)
    full = np.nonzero(hit_full[idx])[0]
    if len(full):
        solid = world.solid_grid
        front = hit_cell[idx][full] + normal[full].astype(np.int32)
        a = axis[full]
        t1ax = np.where(a == 0, 2, 0)
        t2ax = np.where(a == 1, 2, 1)
        local = point[full] - hit_cell[idx][full]
        r = np.arange(len(full))
        fu, fv = np.clip(local[r, t1ax], 0, 1), np.clip(local[r, t2ax], 0, 1)

        def occ(du, dv):
            q = front.copy()
            q[r, t1ax] += du
            q[r, t2ax] += dv
            ok = ((q >= 0) & (q < shape)).all(1)
            res = np.zeros(len(r), np.float32)
            res[ok] = solid[q[ok, 0], q[ok, 1], q[ok, 2]]
            return res

        total = 0
        for cu in (-1, 1):
            for cv in (-1, 1):
                s1, s2, corner = occ(cu, 0), occ(0, cv), occ(cu, cv)
                level = np.where((s1 > 0) & (s2 > 0), 3, s1 + s2 + corner)
                weight = (fu if cu > 0 else 1 - fu) * (fv if cv > 0 else 1 - fv)
                total = total + weight * (1 - 0.17 * level)
        ao[full] = total

    light = np.broadcast_to(ambient, (len(idx), 3)).copy()
    if sea is not None:  # the Ichor throws a little red light up the walls near it
        low = np.clip(1 - (point[:, 1] - sea) / 14, 0, 1) ** 2
        light += low[:, None] * np.array((0.30, 0.04, 0.02), np.float32)
    sample = point + normal * 0.5
    for lp, colour, radius in world.lights:
        delta = lp - sample
        dist2 = (delta ** 2).sum(1)
        near = np.nonzero(dist2 < radius ** 2)[0]
        if not len(near):
            continue
        dist = np.sqrt(dist2[near])
        facing = np.clip((delta[near] * normal[near]).sum(1) / np.maximum(dist, 0.5) + 0.45, 0.2, 1)
        light[near] += colour * ((1 - dist / radius) ** 1.6 * facing)[:, None] * 1.7

    light = light / np.maximum(light.max(1, keepdims=True) / 1.6, 1)
    colour = hit_rgb[idx] * light * (shade * ao)[:, None]
    g = hit_glow[idx]
    strength = np.clip(g.max(1) * 1.6, 0, 1)[:, None]
    colour = colour * (1 - strength) + g * strength
    if background is None:
        f = np.minimum(1 - np.exp(-(hit_t[idx] / fog) ** 1.6), world.fog_cap)[:, None]
        fogcol = np.array(HORIZON, np.float32) / 255 * np.clip(0.75 - d[idx, 1:2] * 0.9, 0.35, 1.0)
        far = np.clip((hit_t[idx] - world.silhouette) / 170, 0, 1)[:, None]
        fogcol = fogcol * (1 - far) + np.array(SILHOUETTE, np.float32) / 255 * far
        haze = f * (1 - strength * (0.55 + 0.35 * far))
        colour = colour * (1 - haze) + fogcol * haze
    out[idx] = colour
    return out, depth
