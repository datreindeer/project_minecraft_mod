"""Pictures of box models as the game draws them, without starting the client.

Every cube face is drawn as the game does: its texels sampled nearest, cut out where transparent, depth tested, and shaded
by the entity shader's two fixed lights (min(1, (max(0, L0.n) + max(0, L1.n)) * 0.6 + 0.4)); glow layers are added full
bright like RenderTypes.eyes. The model stands on tinted grass under a sky, with a few oaks, plants and a player for scale.

    deer = actor(parts, uv, skin, k=2, glow=runes, scale=2.0, yaw=0.4)
    render([deer, steve(at=(2.5, 0.5))], eye=(6, 3, -9), look=(0, 2.5, 0)).save("shot.png")

World: blocks, y up. An actor at yaw 0 faces -z; +yaw turns it to its left. parts/uv/pose as critter_paint / box_paint.
Needs the merged Minecraft jar (build/moddev/artifacts) for the vanilla textures.
"""
import glob
import io
import math
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image

from critter_paint import cube, mm, mv, part, rot_matrix, world

ROOT = Path(__file__).resolve().parent.parent
L0, L1 = (np.array(v) / np.linalg.norm(v) for v in ((0.2, 1.0, -0.7), (-0.2, 1.0, 0.7)))
BLOCK_SHADE = {(0, 1, 0): 1.0, (0, -1, 0): 0.5, (0, 0, 1): 0.8, (0, 0, -1): 0.8, (1, 0, 0): 0.6, (-1, 0, 0): 0.6}
GRASS, FOLIAGE = (0.47, 0.75, 0.35), (0.35, 0.68, 0.19)  # forest tints
SKY, HORIZON = np.array((120, 167, 255.0)), np.array((196, 218, 255.0))
NIGHT = np.array((0.20, 0.23, 0.36))
_jar = None


def vanilla(path, tint=None):
    global _jar
    if _jar is None:
        _jar = zipfile.ZipFile(sorted(glob.glob(str(ROOT / "build/moddev/artifacts/minecraft-patched-*-merged.jar")))[-1])
    a = np.asarray(Image.open(io.BytesIO(_jar.read("assets/minecraft/textures/" + path))).convert("RGBA")).astype(float)
    a = a[:a.shape[1]]  # first frame
    if tint:
        a[..., :3] *= tint
    return a


def entity_light(n):
    return min(1.0, (max(0.0, float(L0 @ n)) + max(0.0, float(L1 @ n))) * 0.6 + 0.4)


def cube_faces(x0, y0, z0, w, hh, d, u, v, k, mirror):
    """(origin, du, dv, normal, U, V, W, H) per face in the part's own space: texel (U + i, V + j) covers
    origin + i..i+1 * du + j..j+1 * dv. The layout is box_paint.face_texels', a mirrored box flipped across its width."""
    s = 1.0 / k
    x1, y1, z1 = x0 + w, y0 + hh, z0 + d
    W, H, D, U, V = (round(a * k) for a in (w, hh, d, u, v))
    faces = [((x0, y0, z1), (s, 0, 0), (0, 0, -s), (0, -1, 0), U + D, V, W, D),  # the order ModelPart.Cube draws them in
             ((x0, y1, z1), (s, 0, 0), (0, 0, -s), (0, 1, 0), U + D + W, V, W, D),
             ((x0, y0, z1), (0, 0, -s), (0, s, 0), (-1, 0, 0), U, V + D, D, H),
             ((x0, y0, z0), (s, 0, 0), (0, s, 0), (0, 0, -1), U + D, V + D, W, H),
             ((x1, y0, z0), (0, 0, s), (0, s, 0), (1, 0, 0), U + D + W, V + D, D, H),
             ((x1, y0, z1), (-s, 0, 0), (0, s, 0), (0, 0, 1), U + 2 * D + W, V + D, W, H)]
    for o, du, dv, n, fu, fv, fw, fh in faces:
        if fw and fh:
            if mirror:
                o, du, n = (2 * x0 + w - o[0], o[1], o[2]), (-du[0], du[1], du[2]), (-n[0], n[1], n[2])
            yield o, du, dv, n, fu, fv, fw, fh


def draw_order(parts):
    """The parts in the order the game draws them: a part, then its children as a Java HashMap of their names iterates
    (PartDefinition keeps them in one). It decides what shows through what in a translucent model."""
    def bucket(name, n):
        h = 0
        for ch in name:
            h = (31 * h + ord(ch)) & 0xFFFFFFFF
        return (h ^ (h >> 16)) & (n - 1)

    def walk(parent):
        kids = [p for p in parts if p["parent"] == parent]
        n = 16
        while len(kids) > n * .75:
            n *= 2
        for p in sorted(kids, key=lambda p: bucket(p["name"], n)):
            yield p
            yield from walk(p["name"])
    return list(walk(None))


def actor(parts, uv, skin, k=1, glow=None, pose=None, scale=1.0, at=(0.0, 0.0), yaw=0.0, root=None, shadow=0.0,
          translucent=False, bright=False):
    """A posed model in the world. root: ((dx, dy, dz), (rx, ry, rz)) of the model's root part (a rearing animal).
    translucent: drawn like RenderTypes.entityTranslucent (blended, both sides, depth written); bright: lit by its own
    light whatever the hour (a renderer whose getBlockLightLevel is 15)."""
    tex = np.asarray(skin.convert("RGBA")).astype(float)
    gl = np.asarray(glow.convert("RGBA")).astype(float) if glow is not None else None
    RR, rt = (rot_matrix(*root[1]), root[0]) if root else (rot_matrix(0, 0, 0), (0, 0, 0))
    cy, sy = math.cos(yaw), math.sin(yaw)
    Y = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    F = np.diag([-1.0, -1.0, 1.0])  # the renderer's scale(-1, -1, 1): model y points down

    def place(p):
        p = np.array(mv(RR, p)) + rt
        return Y @ (F @ (p - (0, 24.016, 0)) / 16.0 * scale) + (at[0], 0, at[1])

    faces = []
    for p in draw_order(parts):
        R, t = world(parts, p["name"], pose)
        for c in p["cubes"]:
            for o, du, dv, n, fu, fv, fw, fh in cube_faces(*c["box"], *uv[c["key"]], k, c["mirror"]):
                o_w = place([a + b for a, b in zip(mv(R, o), t)])
                lin = lambda vec: Y @ (F @ np.array(mv(RR, mv(R, vec))))  # noqa: E731
                faces.append(dict(o=o_w, du=lin(du) / 16.0 * scale, dv=lin(dv) / 16.0 * scale, uv=(fu, fv), wh=(fw, fh),
                                  tex=tex, glow=gl, light=entity_light(lin(n)), n=lin(n)))
    return dict(faces=faces, at=at, shadow=shadow, translucent=translucent, bright=bright)


def steve(at=(0.0, 0.0), yaw=0.0):
    """The player, standing, for scale (1.8 blocks)."""
    P = [part("head", None, (0, 0, 0), (0, 0, 0), [cube("head", -4, -8, -4, 8, 8, 8, None)]),
         part("body", None, (0, 0, 0), (0, 0, 0), [cube("body", -4, 0, -2, 8, 12, 4, None)]),
         part("right_arm", None, (-5, 2, 0), (0, 0, 0.04), [cube("rarm", -3, -2, -2, 4, 12, 4, None)]),
         part("left_arm", None, (5, 2, 0), (0, 0, -0.04), [cube("larm", -1, -2, -2, 4, 12, 4, None)]),
         part("right_leg", None, (-1.9, 12, 0), (0, 0, 0), [cube("rleg", -2, 0, -2, 4, 12, 4, None)]),
         part("left_leg", None, (1.9, 12, 0), (0, 0, 0), [cube("lleg", -2, 0, -2, 4, 12, 4, None)])]
    uv = {"head": (0, 0), "body": (16, 16), "rarm": (40, 16), "larm": (32, 48), "rleg": (0, 16), "lleg": (16, 48)}
    skin = Image.fromarray(vanilla("entity/player/wide/steve.png").astype(np.uint8), "RGBA")
    return actor(P, uv, skin, scale=0.9375, at=at, yaw=yaw, shadow=0.5)


def _quad(o, du, dv, tex, light, n=None):
    h, w = tex.shape[:2]
    return dict(o=np.array(o, float), du=np.array(du, float) / w, dv=np.array(dv, float) / h, uv=(0, 0), wh=(w, h), tex=tex,
                glow=None, light=light, n=n)


def block(x, y, z, tex, sides=((0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1), (1, 0, 0), (-1, 0, 0))):
    """A full block's faces, shaded as blocks are."""
    out = []
    for n in sides:
        a = np.array(n, float)
        up = np.array((0, 0, -1.0)) if n[1] else np.array((0, 1.0, 0))
        right = np.cross(up, a)
        c = np.array((x + .5, y + .5, z + .5)) + a * .5
        out.append(_quad(c - right * .5 + up * .5, right, -up, tex, BLOCK_SHADE[n], a))
    return out


def plant(x, z, tex, y=0.0):
    """A cross of two planes (short grass, a flower): unshaded, seen from both sides."""
    out = []
    for dx, dz in ((.7, .7), (.7, -.7)):
        o, du = (x - dx / 2, y + 1, z - dz / 2), (dx, 0, dz)
        out.append(_quad(o, du, (0, -1, 0), tex, 1.0))
    return out


def oak(x, z, height=5):
    log, leaves = vanilla("block/oak_log.png"), vanilla("block/oak_leaves.png", FOLIAGE)
    out = []
    for y in range(height):
        out += block(x, y, z, log, sides=((0, 0, 1), (0, 0, -1), (1, 0, 0), (-1, 0, 0)))
    for y, r in ((height - 2, 2), (height - 1, 2), (height, 1), (height + 1, 1)):
        for dx in range(-r, r + 1):
            for dz in range(-r, r + 1):
                if (abs(dx), abs(dz)) == (r, r) and (y + dx + dz + x) % 2:
                    continue  # the ragged corners of a vanilla oak
                if (dx or dz or y >= height):
                    out += block(x + dx, y, z + dz, leaves)
    return out


def scenery(seed=7, keep_clear=((0, 0, 4.0),), trees=((-9, 13), (7, 17), (-2, 22), (15, 9), (-17, 6), (22, 20), (-12, 26))):
    """Oaks behind, short grass, ferns and the flowers that spring up where the Giant Deer walks."""
    rng = np.random.default_rng(seed)
    grass, fern = vanilla("block/short_grass.png", GRASS), vanilla("block/fern.png", GRASS)
    flowers = [vanilla(f"block/{n}.png") for n in ("oxeye_daisy", "azure_bluet", "cornflower", "lily_of_the_valley")]
    faces = []
    for x, z in trees:
        faces += oak(x, z, 5 + (x + z) % 3)
    for _ in range(260):
        x, z = rng.uniform(-22, 22), rng.uniform(-14, 26)
        if any(math.hypot(x - cx, z - cz) < r for cx, cz, r in keep_clear):
            continue
        r = rng.random()
        faces += plant(x, z, grass if r < .72 else fern if r < .86 else flowers[int(rng.integers(len(flowers)))])
    return dict(faces=faces, at=(0, 0), shadow=0.0)


def render(actors, eye, look, size=(960, 720), fov=70.0, night=False, ss=2, ground=True, floor=None, sky=None, amb=None):
    """The scene from eye looking at look; fov vertical, degrees. floor: the ground's texture (default grass), sky: (top,
    horizon) colours, amb: what the light is multiplied by: for places that are not the overworld by day or night."""
    W, H = size[0] * ss, size[1] * ss
    eye, look = np.array(eye, float), np.array(look, float)
    f = (look - eye) / np.linalg.norm(look - eye)
    r = np.cross(f, (0, 1, 0))
    r /= np.linalg.norm(r)
    u = np.cross(r, f)
    focal = H / 2 / math.tan(math.radians(fov) / 2)
    px, py = np.meshgrid(np.arange(W) + .5, np.arange(H) + .5)
    dirs = f + ((px - W / 2) / focal)[..., None] * r - ((py - H / 2) / focal)[..., None] * u  # not normalised: t = depth along f
    amb = np.array(amb, float) if amb is not None else NIGHT if night else np.ones(3)

    # sky and ground
    elev = dirs[..., 1] / np.linalg.norm(dirs, axis=-1)
    sky, hor = ((np.array(sky[0], float), np.array(sky[1], float)) if sky
                else (np.array((6, 8, 18.0)), np.array((14, 18, 34.0))) if night else (SKY, HORIZON))
    img = hor + (sky - hor) * np.clip(elev * 2.2, 0, 1)[..., None]
    depth = np.full((H, W), np.inf)
    if ground:
        top = (vanilla("block/grass_block_top.png", GRASS) if floor is None else floor)[..., :3]
        with np.errstate(divide="ignore", invalid="ignore"):
            t = np.where(dirs[..., 1] < -1e-6, -eye[1] / dirs[..., 1], np.inf)
        hit = np.isfinite(t)
        gx, gz = eye[0] + t[hit] * dirs[..., 0][hit], eye[2] + t[hit] * dirs[..., 2][hit]
        col = top[np.floor(gz * 16).astype(int) % top.shape[0], np.floor(gx * 16).astype(int) % top.shape[1]] * amb
        for a in actors:  # the blob shadow under an entity
            if a["shadow"]:
                dist = np.hypot(gx - a["at"][0], gz - a["at"][1])
                col = col * (1 - 0.45 * np.clip(1 - dist / a["shadow"], 0, 1) ** 0.7)[:, None]
        fog = np.clip((t[hit] - 28) / 50, 0, 1)[:, None]
        img[hit] = col * (1 - fog) + hor * fog
        depth[hit] = t[hit]

    for a in sorted(actors, key=lambda a: bool(a.get("translucent"))):  # what is see-through is drawn last
        see_through, own = a.get("translucent"), np.ones(3) if a.get("bright") else amb
        for q in a["faces"]:
            o, du, dv = q["o"], q["du"], q["dv"]
            fw, fh = q["wh"]
            n = np.cross(du, dv)
            if q["n"] is not None and not see_through and float(q["n"] @ (eye - o)) <= 0:
                continue  # facing away (plants are drawn from both sides)
            corners = np.array([o, o + du * fw, o + dv * fh, o + du * fw + dv * fh]) - eye
            cz = corners @ f
            if cz.min() < 0.05:
                continue
            sx, sy = corners @ r / cz * focal + W / 2, -(corners @ u) / cz * focal + H / 2
            x0, x1 = max(0, int(sx.min())), min(W, int(sx.max()) + 2)
            y0, y1 = max(0, int(sy.min())), min(H, int(sy.max()) + 2)
            if x0 >= x1 or y0 >= y1:
                continue
            d = dirs[y0:y1, x0:x1]
            den = d @ n
            with np.errstate(divide="ignore", invalid="ignore"):
                t = float((o - eye) @ n) / den
            p = eye + t[..., None] * d - o
            ai, bi = np.floor(p @ du / float(du @ du)), np.floor(p @ dv / float(dv @ dv))
            ok = (np.abs(den) > 1e-12) & (ai >= 0) & (ai < fw) & (bi >= 0) & (bi < fh) & (t > 0) & (t < depth[y0:y1, x0:x1])
            if not ok.any():
                continue
            tu, tv = q["uv"][0] + ai[ok].astype(int), q["uv"][1] + bi[ok].astype(int)
            tex = q["tex"][tv, tu]
            vis = tex[:, 3] >= 26  # the cutout shader discards alpha below 0.1
            col = tex[:, :3] * q["light"] * own
            if q["glow"] is not None:
                g = q["glow"][tv, tu]
                col = np.minimum(255, col + g[:, :3] * (g[:, 3:4] / 255))
                vis |= g[:, 3] > 0  # the glow layer draws where the skin is cut out too
            ys, xs = np.nonzero(ok)
            ys, xs = ys[vis] + y0, xs[vis] + x0
            if see_through:
                al = tex[vis, 3:4] / 255
                col = img[ys, xs] * (1 - al) + (tex[:, :3] * q["light"] * own)[vis] * al + (col - tex[:, :3] * q["light"] * own)[vis]
                img[ys, xs] = np.minimum(255, col)
                depth[ys, xs] = t[ok][vis]
                continue
            img[ys, xs] = col[vis]
            depth[ys, xs] = t[ok][vis]
    out = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGB")
    return out.resize(size, Image.BOX) if ss > 1 else out


def sheet(shots, path, cols=2, label=None):
    """Several pictures in one, each with its caption."""
    from PIL import ImageDraw
    w, h = shots[0][1].size
    rows = (len(shots) + cols - 1) // cols
    out = Image.new("RGB", (w * cols, (h + 22) * rows), (16, 18, 22))
    d = ImageDraw.Draw(out)
    for i, (name, im) in enumerate(shots):
        x, y = (i % cols) * w, (i // cols) * (h + 22)
        out.paste(im, (x, y + 22))
        d.text((x + 8, y + 5), f"{label + '  ' if label else ''}{name}", fill=(226, 226, 214))
    out.save(path)
    return out
