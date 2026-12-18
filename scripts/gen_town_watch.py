"""A town land's watchman (village/TownWatch; client/village/TownWatchModel, TownWatchRenderer), on the body of the town's people:
the Capital workers' figure, head and faces (gen_capital_workers.py), armour painted as the Melee Guild's (gen_capital_melee.py), in
the watch's own kit. Writes:
- client/village/TownWatchGeometry.java: one layer per gender: an iron kettle hat, a mail shirt with a mail skirt, mail sleeves,
  leather bracers, a broad belt, and a tabard (chest panel front and back, a flap below the belt that swings with the legs).
- textures/entity/town/watchman_<m|f>_<n>.png: four men and two women (TownWatch.FACES = 6): face, hair, skin tone, age differ.
  The tabard is left clear there; it is drawn by the tint layers:
- textures/entity/town/watchman_<m|f>_tabard.png (grey cloth: the renderer tints it with the town's field), _trim.png and
  _charge_<charge>.png (white: tinted with the metal), on the same UV layout.
- --preview <dir>: a sheet of watchmen beside a town resident (a worker figure) from the same angles.
Run: python scripts/gen_town_watch.py   (add --preview <dir>)
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, str(Path(__file__).resolve().parent))
import gen_capital_workers as W  # noqa: E402
import gen_capital_melee as M  # noqa: E402
from box_paint import h, java_method, paint, write_java  # noqa: E402

BODY, K, at, ramp, light = W.BODY, W.K, W.at, W.ramp, W.light
TEX = W.TEX / "entity/town"
JAVA = W.ROOT / "src/main/java/com/mechanical/client/village"
GENDERS = "mf"
SKINS = (4, 2)  # men, women: TownWatch.FACES in all
CHARGES = ["cross", "saltire", "fleur", "roundel", "lozenge", "chevron", "bend", "pale"]  # Heraldry.CHARGES
IRON, HIDE = M.IRON, M.HIDE
GREY = ramp((200, 200, 200))


# ------------------------------------------------------------------------------------------------ geometry

def bx(m, part, mat, x, y, z, w, hh, d, key):
    m.box(part, mat, x, y, z, w, hh, d, key=key)


def b_watchman(m, g):
    B = BODY[g]
    bw, bh, aw = B["bw"], B["bh"], B["aw"]
    # the mail shirt, and its skirt to mid-thigh as its own part (apron_low) so it swings with the legs
    bx(m, "body", "mail", -bw / 2 - 0.25, -bh - 0.25, -2.5, bw + 0.5, bh - 1.5, 5.0, "jack")
    if g == 1:
        bx(m, "body", "mail", -2.75, -bh + 2.0, -3.25, 5.5, 2.5, 1.0, "jack_bust")
    bx(m, "body", "belt", -bw / 2 - 0.5, -2.0, -3.5, bw + 1.0, 1.5, 7.0, "belt")
    m.part("apron_low", "body", (0, -0.5, 0))
    bx(m, "apron_low", "mail", -bw / 2 - 0.25, 0, -2.75, bw + 0.5, 4.0, 0.5, "tas_f")
    bx(m, "apron_low", "mail", -bw / 2 - 0.25, 0, 2.25, bw + 0.5, 4.0, 0.5, "tas_b")
    bx(m, "apron_low", "mail", -bw / 2 - 0.25, 0, -2.25, 0.5, 3.5, 4.5, "tas_r")
    bx(m, "apron_low", "mail", bw / 2 - 0.25, 0, -2.25, 0.5, 3.5, 4.5, "tas_l")
    # the tabard: open at the sides, gathered under the belt, a longer flap below it front and back
    tw = bw - 1.0
    bx(m, "body", "tabard", -tw / 2, -bh - 0.25, -3.0 if g == 0 else -3.75, tw, bh - 1.75, 0.5, "tabard_f")
    bx(m, "body", "tabard", -tw / 2, -bh - 0.25, 2.5, tw, bh - 1.75, 0.5, "tabard_b")
    bx(m, "apron_low", "tabard", -tw / 2, 0, -3.25, tw, 5.5, 0.5, "flap_f")
    bx(m, "apron_low", "tabard", -tw / 2, 0, 2.75, tw, 5.5, 0.5, "flap_b")
    # mail sleeves to the elbow, leather bracers on the forearms
    d = 4.0 if g == 0 else 3.5
    for nm in ("right", "left"):
        bx(m, f"{nm}_arm", "mail", -aw / 2 - 0.25, -2.25, -d / 2 - 0.25, aw + 0.5, B["a"] + 1.0, d + 0.5, f"{nm}_sleeve")
        fw = aw - 0.5
        bx(m, f"{nm}_fore", "bracer", -fw / 2 - 0.25, 0.5, -fw / 2 - 0.25, fw + 0.5, B["b"] - 2.0, fw + 0.5, f"{nm}_bracer")
    # the kettle hat: a round iron cap and a broad brim all round
    W.hat_cap(m, "hat_iron", rise=1.0)
    bx(m, "head", "hat_iron", -5.5, -7.25, -5.5, 11.0, 0.5, 11.0, "kettle_brim")


KIND = M.Kind("watchman", "Watchman", b_watchman, "mail", "none",
              [M.pal("ash", "soot", "umber"), M.pal("linen", "umber", "soot"), M.pal("mud", "soot", "umber")], hats=tuple(range(6)))
M.INDEX[KIND.id] = 40  # seeds the faces apart from the guild's
W.JOB_INDEX[KIND.id] = 140


def build(g):
    m = W.QModel(f"watchman_{GENDERS[g]}", (128, 128), K, lambda mat, q: m.painter(mat, q))
    W.build_body(m, g)
    KIND.build(m, g)
    keys = [c["key"] for p in m.parts for c in p["cubes"]]
    assert len(keys) == len(set(keys)), [k for k in keys if keys.count(k) > 1]
    return m, M.pack_any(m)


# ------------------------------------------------------------------------------------------------ painting

def make_painter(S):
    base = M.make_painter(S)

    def colour(mat, q):
        f = light(q, 0.8)
        side = q.face not in ("top", "bottom")
        low = side and q.j == q.fh - 1
        if mat == "tabard":
            return None  # the tint layers' (overlay())
        if mat == "mail":
            if low:
                return at(HIDE, 0.2 + 0.2 * f)  # a leather binding round the hem
            v = 0.2 + 0.35 * f + (0.28 if (q.i + q.j) % 2 == 0 else -0.05)
            if h(q.i, q.j, 141) < 0.03:
                v -= 0.25
            return at(IRON, v)
        if mat == "bracer":
            if side and q.j in (0, q.fh - 1):
                return at(HIDE, 0.12 + 0.2 * f)
            if side and q.j == q.fh // 2 and q.i % 3 == 1:
                return at(IRON, 0.7)  # the buckles of the straps
            return at(HIDE, 0.3 + 0.35 * f + (0.08 if h(q.i, q.j, 143) > 0.8 else 0))
        return base(mat, q)

    return colour


def variant(g, n):
    S = M.variant(KIND, g, n)
    S.hat_on = True
    S.cut = n == 2 and g == 0  # one old cut under the eye among the men
    return S


def paint_skin(model, g, n):
    m, uv = model
    S = variant(g, n)
    S.covered = W.covered(m, S)
    m.painter = make_painter(S)
    return paint(m.parts, uv, m.size, K)


def charge(name, x, y):
    """Whether the charge covers cell x (0..7), y (0..16) of the chest panel (the old town guards' shapes)."""
    cx, cy = x - 3.5, y - 7.0
    if name == "cross":
        return x in (3, 4) and 2 <= y <= 13 or y in (5, 6) and 1 <= x <= 6
    if name == "saltire":
        return abs(abs(cx) - abs(cy) * 0.6) < 0.9 and 2 <= y <= 12
    if name == "fleur":
        petals = x in (3, 4) and 2 <= y <= 11 or y in (5, 6) and x in (1, 2, 5, 6) or y == 4 and x in (1, 6) or y == 7 and 1 <= x <= 6
        return petals or y in (9, 10) and x in (2, 5)
    if name == "roundel":
        return cx * cx + (cy + 1) * (cy + 1) <= 6.5
    if name == "lozenge":
        return abs(cx) / 2.6 + abs(cy + 1) / 4.2 <= 1.0
    if name == "chevron":
        return 0 <= (y - 4) - abs(cx) * 1.1 <= 1.8 and y <= 11
    if name == "bend":
        return abs((y - 1) * 0.5 - x) < 1.1 and 1 <= y <= 15
    return 2 <= x <= 5 and 1 <= y <= 16


def overlay(model, layer):
    """One tint layer on the skin's layout: 'tabard' the grey cloth, 'trim' its white edge, else a charge in white."""
    m, uv = model
    WHITE = (255, 255, 255)

    def colour(mat, q):
        if mat != "tabard":
            return None
        big = q.face in ("front", "back")
        panel = q.key.startswith("tabard")
        outer = big and (q.key.endswith("_f") == (q.face == "front"))  # the side that faces out, not the one on the mail
        # the edge: down both sides, round the neck on the panel, along the hem on the flap; the thin faces are all edge
        edge = not big or q.i in (0, q.fw - 1) or (q.j == 0 if panel else q.j == q.fh - 1)
        if layer == "trim":
            return WHITE if edge else None
        if edge:
            return None
        if layer == "tabard":
            f = light(q, 0.85)
            v = 0.55 + 0.3 * f
            if not panel and q.i % 4 == 1:
                v -= 0.16  # the flap hangs in folds
            elif not panel and q.i % 4 == 2:
                v += 0.06
            if panel and q.j == 1:
                v += 0.08
            if h(q.i, q.j, 147) < 0.05:
                v -= 0.1
            return at(GREY, v)
        if not (panel and outer):
            return None
        x8 = int((q.i - 1) * 8 / (q.fw - 2))
        y16 = int((q.j - 1) * 17 / (q.fh - 1))
        return WHITE if charge(layer, x8, y16) else None

    m.painter = colour
    return paint(m.parts, uv, m.size, K)


# ------------------------------------------------------------------------------------------------ output

def write_geometry(models):
    methods = [java_method(("male", "female")[g], models[g][0].parts, models[g][1], models[g][0].size) for g in (0, 1)]
    methods.append("    static LayerDefinition of(int gender) {\n        return gender == 0 ? male() : female();\n    }\n")
    write_java(JAVA / "TownWatchGeometry.java", "com.mechanical.client.village", "TownWatchGeometry", "scripts/gen_town_watch.py", methods)


def write_all(models):
    TEX.mkdir(parents=True, exist_ok=True)
    for g in (0, 1):
        G = GENDERS[g]
        for n in range(SKINS[g]):
            paint_skin(models[g], g, n).save(TEX / f"watchman_{G}_{n}.png", optimize=True)
        for layer in ["tabard", "trim"] + CHARGES:
            name = layer if layer in ("tabard", "trim") else "charge_" + layer
            overlay(models[g], layer).save(TEX / f"watchman_{G}_{name}.png", optimize=True)
    write_geometry(models)


# ------------------------------------------------------------------------------------------------ previews
# poses as TownWatchModel sets them (vanilla HumanoidModel arm angles on the worker body's arms, the elbows and knees on top)

def pose(kind, g):
    z = (0, 0, 0)
    bob, hipR, hipL, by, hx, hy = 0.0, 0.0, 0.0, 0.0, 0.0, 0.0
    ra, la, rf, lf = (0, 0, 0.06), (0, 0, -0.06), -0.15, -0.15
    if kind == "walk":
        walk = 0.8
        bob, hipR, hipL = 0.6 * walk, walk, -walk
        ra, la = (-walk, 0, 0.06), (walk, 0, -0.06)
        rf, lf = -0.15 - 0.4 * walk, -0.15
    elif kind == "sword":  # vanilla ITEM: the arm half forward, the elbow a little more
        ra, rf = (-math.pi / 10, 0, 0.06), -0.35
    elif kind == "blow":  # the swing at its height: the body turned into it
        by = -0.35
        ra, rf = (-2.2, 0.35, 0.2), 0.0
    elif kind == "bow":
        ra, la, rf, lf = (-math.pi / 2, -0.5, 0), (-math.pi / 2, 0.1, 0), 0.0, 0.0
    elif kind == "look":
        hy, hx = 0.5, 0.1
    a = math.acos(max(0.0, min(1.0, 1.0 - bob / BODY[g]["l"])))
    return {"body": ((0, bob, 0), (0, by, 0)), "head": (z, (hx, hy - by, 0)),
            "right_arm": (z, ra), "left_arm": (z, la), "right_fore": (z, (rf, 0, 0)), "left_fore": (z, (lf, 0, 0)),
            "right_leg": ((0, bob, 0), (hipR - a, 0, 0)), "left_leg": ((0, bob, 0), (hipL - a, 0, 0)),
            "right_shin": (z, (max(0.0, hipR) * 1.2 + 0.1 + 2 * a, 0, 0)), "left_shin": (z, (max(0.0, hipL) * 1.2 + 0.1 + 2 * a, 0, 0)),
            "apron_low": (z, (min(hipR, hipL) * 0.6, 0, (hipR - hipL) * 0.1))}


def tinted(model, g, n, field, metal, charge_name):
    skin = paint_skin(model, g, n)
    for layer, rgb in (("tabard", field), ("trim", metal), (charge_name, metal)):
        im = np.asarray(overlay(model, layer)).astype(float)
        im[..., :3] *= np.array(rgb) / 255.0
        skin.alpha_composite(Image.fromarray(im.astype(np.uint8), "RGBA"))
    return skin


def previews(d, models):
    from model_preview import texels, view
    d.mkdir(parents=True, exist_ok=True)
    # a town resident: a worker figure at rest (the town residents' renderer uses the workers' and citizens' layers)
    job = W.JOBS[[j.id for j in W.JOBS].index("crier")]
    for g in (0, 1):
        wm = W.build(job, g)
        W.MODELS[(job.id, g)] = (wm, W.pack_any(wm))
        W.ALL[g][job.id] = W.solve_job(job, g)
    cell, px = (230, 330), 330 / 42.0
    centre = np.array([0.0, 6.0, -3.0])  # as W.render frames them

    def watch(g, n, kind, yaw, arms=((176, 46, 38), (224, 180, 74), "cross")):
        m, uv = models[g]
        img = tinted(models[g], g, n, *arms)
        tx = texels(m.parts, uv, K, img, None, pose(kind, g))
        return view(*tx, yaw, 0.12, px, cell, K, centre)

    def resident(g, n, yaw):
        return W.render(job, g, n, 0, 0, yaw, cell)

    BLUE, SILVER, GREEN, GOLD = (60, 68, 170), (237, 237, 230), (94, 124, 22), (224, 180, 74)
    rows = [
        ("same angle, same body: resident | watchman | resident | watchwoman",
         [resident(0, 1, 0.5), watch(0, 0, "stand", 0.5), resident(1, 0, 0.5), watch(1, 0, "stand", 0.5)]),
        ("side and back", [resident(0, 1, 1.5708), watch(0, 0, "stand", 1.5708), resident(0, 1, 3.1416), watch(0, 0, "stand", 3.1416)]),
        ("the six faces, other towns' arms",
         [watch(0, 0, "look", 0.3), watch(0, 1, "stand", 0.3, (BLUE, SILVER, "saltire")), watch(0, 2, "stand", 0.3, (GREEN, GOLD, "fleur")),
          watch(0, 3, "stand", 0.3, (BLUE, GOLD, "chevron")), watch(1, 0, "stand", 0.3, (BLUE, SILVER, "roundel")),
          watch(1, 1, "stand", 0.3, ((176, 46, 38), SILVER, "bend"))]),
        ("walk, sword held, the blow, bow drawn (held items are the real game items: not drawn here)",
         [watch(0, 0, "walk", 1.0), watch(0, 1, "sword", 0.7), watch(0, 2, "blow", 0.7), watch(1, 1, "bow", 1.2)]),
    ]
    cols = max(len(r[1]) for r in rows)
    out = Image.new("RGB", (cell[0] * cols, (cell[1] + 18) * len(rows)), (34, 28, 30))
    dr = ImageDraw.Draw(out)
    for r, (label, cells) in enumerate(rows):
        y = r * (cell[1] + 18)
        dr.text((6, y + 3), label, fill=(235, 225, 210))
        for i, im in enumerate(cells):
            out.paste(im, (i * cell[0], y + 18))
    out.save(d / "watchman_sheet.png")
    print("wrote", d / "watchman_sheet.png")


def main():
    models = [build(g) for g in (0, 1)]
    write_all(models)
    print("wrote the watch's two layers, skins and tint layers")
    if "--preview" in sys.argv:
        previews(Path(sys.argv[sys.argv.index("--preview") + 1]), models)


if __name__ == "__main__":
    main()
