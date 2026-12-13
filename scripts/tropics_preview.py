"""Pictures of block models outside the game, several blocks put together as they stand in the world (blockstate variants and
multipart, element rotations, uv, alpha), to judge a plant before it goes in. Run: python scripts/tropics_preview.py <out dir>"""
import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

A = Path(__file__).resolve().parent.parent / "src/main/resources/assets/mechanical"
# face: (corner at texture top left, corner along u, corner along v) as indices into (from, to) per axis, and the normal
FACES = {"north": ((1, 1, 0), (0, 1, 0), (1, 0, 0), (0, 0, -1)), "south": ((0, 1, 1), (1, 1, 1), (0, 0, 1), (0, 0, 1)),
         "west": ((0, 1, 0), (0, 1, 1), (0, 0, 0), (-1, 0, 0)), "east": ((1, 1, 1), (1, 1, 0), (1, 0, 1), (1, 0, 0)),
         "up": ((0, 1, 0), (1, 1, 0), (0, 1, 1), (0, 1, 0)), "down": ((0, 0, 1), (1, 0, 1), (0, 0, 0), (0, -1, 0))}
CACHE = {}


def rx(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def ry(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])


def texture(ref):
    if ref not in CACHE:
        ns, path = ref.split(":")
        if ns == "mechanical":
            CACHE[ref] = np.asarray(Image.open(A / f"textures/{path}.png").convert("RGBA"))[:, :, :]
        else:  # vanilla ground: a flat stand-in colour
            CACHE[ref] = np.full((16, 16, 4), {"sand": (219, 207, 163, 255)}.get(path.split("/")[1], (96, 126, 62, 255)), np.uint8)
    return CACHE[ref]


def load(ref):
    m = json.loads((A / f"models/{ref.split(':')[1]}.json").read_text(encoding="utf-8"))
    if m.get("parent", "").endswith("block/cross"):
        m["elements"] = [{"from": [0.8, 0, 8], "to": [15.2, 16, 8], "shade": False, "rotation": {"origin": [8, 8, 8], "y": a},
                          "faces": {d: {"texture": "#cross"} for d in ("north", "south")}} for a in (45, -45)]
    return m


def parts(block, state, pick):
    """The (model, y) pairs of a block state."""
    bs = json.loads((A / f"blockstates/{block}.json").read_text(encoding="utf-8"))
    out = []
    if "variants" in bs:
        for key, v in bs["variants"].items():
            if all(state.get(k) == val for k, val in (p.split("=") for p in key.split(",") if p)):
                out.append(v)
                break
    else:
        out = [p["apply"] for p in bs["multipart"] if all(state.get(k, "false") == v for k, v in p["when"].items())]
    assert out, (block, state)
    return [v[pick % len(v)] if isinstance(v, list) else v for v in out]


def faces(blocks):
    """World-space quads of (position, block, state[, variant]) blocks: corners in px, texture, uv, shade."""
    for i, (pos, block, state, *pick) in enumerate(blocks):
        if block == "ground":
            elements, tex, turn = [{"from": [0, 14, 0], "to": [16, 16, 16], "faces": {d: {"texture": "#g"} for d in FACES}}], {"g": state}, 0
            todo = [(elements, tex, turn)]
        else:
            todo = []
            for part in parts(block, state, pick[0] if pick else 0):
                m = load(part["model"])
                todo.append((m["elements"], m["textures"], part.get("y", 0)))
        for elements, tex, turn in todo:
            spin = ry(math.radians(-turn))
            for el in elements:
                box = (el["from"], el["to"])
                rot, origin = np.eye(3), np.zeros(3)
                if "rotation" in el:
                    r = el["rotation"]
                    origin = np.array(r["origin"], float)
                    rot = ry(math.radians(r.get("y", 0))) @ rx(math.radians(r.get("x", 0)))
                for name, face in el["faces"].items():
                    a, b, c, normal = FACES[name]
                    pts = []
                    for corner in (a, b, c):
                        p = np.array([box[corner[k]][k] for k in range(3)], float)
                        p = origin + rot @ (p - origin)
                        p = spin @ (p - 8) + 8
                        pts.append(p + np.array(pos) * 16)
                    ref = face["texture"]
                    while ref.startswith("#"):
                        ref = tex[ref[1:]]
                    n = spin @ rot @ np.array(normal, float)
                    shade = 1.0 if not el.get("shade", True) else abs(n[0]) * 0.62 + abs(n[2]) * 0.8 + max(n[1], 0) * 1.0 + max(-n[1], 0) * 0.5
                    yield pts, texture(ref), face.get("uv", [0, 0, 16, 16]), face.get("rotation", 0), min(1.0, shade)


def render(blocks, yaw, pitch, size, scale=None):
    cy, sy, cp, sp = math.cos(yaw), math.sin(yaw), math.cos(pitch), math.sin(pitch)
    toward = np.array([sy * cp, sp, -cy * cp])  # from the scene to the camera; yaw 0 looks at the north side
    right = np.array([-cy, 0, -sy])
    up = np.cross(right, toward)
    if up[1] < 0:
        up = -up
    quads = list(faces(blocks))
    pts = np.array([p for q in quads for p in q[0]])
    sx, syy = pts @ right, pts @ up
    scale = scale or 0.92 * min(size[0] / (sx.max() - sx.min()), size[1] / (syy.max() - syy.min()))
    cx, cyy = (sx.max() + sx.min()) / 2, (syy.max() + syy.min()) / 2
    img = np.zeros((size[1], size[0], 3), np.uint8) + np.array((150, 185, 215), np.uint8)
    depth = np.full((size[1], size[0]), -1e9)

    def project(p):
        return np.array([(p @ right - cx) * scale + size[0] / 2, size[1] / 2 - (p @ up - cyy) * scale]), p @ toward

    for (a, b, c), tex, uv, turn, shade in quads:
        (pa, da), (pb, db), (pc, dc) = project(a), project(b), project(c)
        e1, e2 = pb - pa, pc - pa
        det = e1[0] * e2[1] - e1[1] * e2[0]
        if abs(det) < 1e-6:
            continue
        quad = np.array([pa, pb, pc, pb + e2])
        x0, y0 = np.maximum(np.floor(quad.min(0)).astype(int), 0)
        x1, y1 = np.minimum(np.ceil(quad.max(0)).astype(int) + 1, size)
        if x1 <= x0 or y1 <= y0:
            continue
        gx, gy = np.meshgrid(np.arange(x0, x1) + 0.5 - pa[0], np.arange(y0, y1) + 0.5 - pa[1])
        s, t = (gx * e2[1] - gy * e2[0]) / det, (gy * e1[0] - gx * e1[1]) / det
        d = da + s * (db - da) + t * (dc - da)
        ss, tt = s, t
        for _ in range(turn // 90):
            ss, tt = tt, 1 - ss
        h, w = tex.shape[:2]
        u = np.clip(((uv[0] + ss * (uv[2] - uv[0])) / 16 * w).astype(int), 0, w - 1)
        v = np.clip(((uv[1] + tt * (uv[3] - uv[1])) / 16 * h).astype(int), 0, h - 1)
        px = tex[v, u]
        ok = (s >= 0) & (s <= 1) & (t >= 0) & (t <= 1) & (px[..., 3] > 25) & (d > depth[y0:y1, x0:x1] + 1e-4)
        depth[y0:y1, x0:x1][ok] = d[ok]
        img[y0:y1, x0:x1][ok] = (px[..., :3][ok] * shade).astype(np.uint8)
    return Image.fromarray(img, "RGB")


def sheet(path, shots, cell, columns):
    out = Image.new("RGB", (cell[0] * columns, (cell[1] + 18) * ((len(shots) + columns - 1) // columns)), (30, 34, 40))
    d = ImageDraw.Draw(out)
    for i, (title, img) in enumerate(shots):
        x, y = i % columns * cell[0], i // columns * (cell[1] + 18)
        out.paste(img, (x, y + 18))
        d.text((x + 6, y + 3), title, fill=(235, 235, 235))
    out.save(path)


# ---------------------------------------------------------------- the scenes, as Tropics.grow builds them
def herb(name, height, age, facing="north"):
    step = {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}
    trunk, crown, frond = {"banana": ("banana_stem", "banana_crown", "banana_leaf"), "coconut": ("coconut_trunk", "coconut_crown", "coconut_frond"),
                           "papaya": ("papaya_trunk", "papaya_crown", None)}[name]
    out, x, z = [], 0, 0
    for i in range(height):
        segment = 8 - height + i if name == "coconut" else 0
        if name == "coconut" and segment == 5:
            x, z = x + step[facing][0], z + step[facing][1]
        out.append(((x, i, z), trunk, {"facing": facing, "segment": str(segment)}))
    out.append(((x, height, z), crown, {"age": str(age), "facing": facing}))
    if frond:
        for k, (d, (dx, dz)) in enumerate(step.items()):
            out.append(((x + dx, height, z + dz), frond, {"facing": d}, k // 2))
    return out


def ground(blocks, tex):
    xs, zs = [b[0][0] for b in blocks], [b[0][2] for b in blocks]
    return blocks + [((x, -1, z), "ground", tex) for x in range(min(xs) - 1, max(xs) + 2) for z in range(min(zs) - 1, max(zs) + 2)]


def main(out):
    out.mkdir(parents=True, exist_ok=True)
    grass, sand = "minecraft:block/grass", "minecraft:block/sand"
    for name, height, soil, facing in (("banana", 3, grass, "north"), ("coconut", 7, sand, "east"), ("papaya", 4, grass, "north")):
        blocks = ground(herb(name, height, 3, facing), soil)
        shots = [("ripe, from the fruit side", render(blocks, 0.45, 0.12, (620, 620))),
                 ("ripe, another side", render(blocks, -1.3, 0.2, (620, 620))),
                 ("from below", render([b for b in blocks if b[1] != "ground"], 0.3, -0.45, (620, 620)))]
        sheet(out / f"{name}.png", shots, (620, 620), 3)
        sheet(out / f"{name}_fruit.png", [(f"age {age}", render(herb(name, height, age, facing)[-7 if name != "papaya" else -3:][:3 if name != "papaya" else 3],
                                                                   0.35, 0.05, (420, 420))) for age in range(4)], (420, 420), 4)
    grove = ground(herb("banana", 3, 3) + [((p[0] + 3, p[1], p[2] + 1), b, *r) for p, b, *r in herb("banana", 2, 2, "west")], grass)
    sheet(out / "banana_clump.png", [("a clump", render(grove, 0.6, 0.18, (900, 700)))], (900, 700), 1)
    for vine in ("kiwi_vine", "passion_fruit_vine"):
        shots = []
        for title, age, leafless in (("leaves and flowers", "1", "false"), ("unripe", "2", "false"), ("ripe", "3", "false"), ("winter", "0", "true")):
            wall = [((x, y, 0), vine, {"north": "true", "age": age, "leafless": leafless}, (x * 7 + y * 3) % 5 % 2) for x in range(3) for y in range(3)]
            wall += [((x, y, -1), "ground", "mechanical:block/coconut_trunk") for x in range(3) for y in range(3)]
            shots.append((title, render(wall, math.pi - 0.3, 0.1, (400, 400))))
        sheet(out / f"{vine}.png", shots, (400, 400), 4)
    for name, soil in (("pineapple_plant", grass), ("dragon_fruit_cactus", sand), ("physalis_bush", grass)):
        shots = [(f"age {age}", render(ground([((0, 0, 0), name, {"age": str(age), "frozen": "false"})], soil), 0.5, 0.4, (400, 400), 9))
                 for age in range(4)]
        sheet(out / f"{name}.png", shots, (400, 400), 4)


if __name__ == "__main__":
    main(Path(sys.argv[1]))
