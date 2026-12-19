"""The Ward's Curse, the Warden's Lantern and the Warden's Coffer (docs/wardens-clearing-plan.md §10).

Writes, all from code (pixel art painted here, no source images):
- textures/item/{snuffed_,}wardens_lantern.png: the 16x16 sprites (the lit one animated: two souls circle the flame
  inside the glass, 8 frames);
- textures/entity/worn/wardens_lantern{,_snuffed}.png + wardens_lantern_glow_<0..7>.png: the lantern worn in the Charm
  slot (client/WornLanternModel, 64x64, the glow frames drawn full-bright);
- textures/block/wardens_coffer_{front,side,back,top,bottom}.png and the coffer's block model, blockstate and item;
- textures/gui/ward_curse/{face_0..2,hand_0..1}.png: the souls that drift and reach in (client/WardCurseClient; painted
  as pixel art, then doubled, softened, eaten at the edges and given a glow), and dark.png, the ragged dark closing in;
- loot_table/chests/wardens_coffer.json (26.x format), the lang lines.
Run any time (no other generator writes these files): python scripts/gen_ward_curse.py
"""
import json
import math
import random
from pathlib import Path

from PIL import Image
from model_zfix import defight_model  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A = RES / "assets/mechanical"
TEX = A / "textures"
LANG = A / "lang/en_us.json"


def hexc(s, a=255):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def save(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


def write_json(path, data):
    data = defight_model(data)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8", newline="\n")


# ---------------------------------------------------------------- palettes

IRON = [hexc("#2a2e34"), hexc("#3e444d"), hexc("#555d68"), hexc("#737d89"), hexc("#98a3ae")]  # dark -> light
VERD = [hexc("#2f5249"), hexc("#3f6d60"), hexc("#5a8f7d")]  # verdigris on the old metal
RUST = [hexc("#4a2e1f"), hexc("#6b4329")]
SOUL = [hexc("#0b2a31"), hexc("#11424c"), hexc("#1b6572"), hexc("#2f97a3"), hexc("#5fd2da"), hexc("#a8f4f6"), hexc("#e8ffff")]
DEAD = [hexc("#1f2428"), hexc("#2a3238"), hexc("#364048"), hexc("#46515a"), hexc("#5e6870")]

# ---------------------------------------------------------------- the item sprite (16x16)


def lantern_frame(rng, lit):
    """The lantern without its glass: ring, peaked cap, corner posts, base rail and feet."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    # the ring handle
    for x, y, c in [(6, 0, 2), (7, 0, 3), (8, 0, 3), (9, 0, 2), (6, 1, 2), (9, 1, 1), (7, 2, 2), (8, 2, 1)]:
        px[x, y] = IRON[c]
    # the cap: three steps, lit from the upper left
    for y, (x0, x1) in zip(range(3, 7), [(6, 9), (5, 10), (4, 11), (3, 12)]):
        for x in range(x0, x1 + 1):
            c = 3 if x <= x0 + 1 else 1 if x >= x1 - 1 else 2
            if y == 6:
                c = 2 if x < 8 else 1  # the rail under the cap
            px[x, y] = IRON[c]
    px[7, 3] = IRON[4]
    # verdigris crept into the cap's seams
    for x, y in [(6, 5), (10, 5), (9, 4), (4, 6)]:
        px[x, y] = VERD[1] if lit else VERD[0]
    # corner posts
    for y in range(7, 13):
        px[3, y] = IRON[2]
        px[12, y] = IRON[0]
    px[3, 9] = IRON[3]
    # the base rail and feet
    for x in range(3, 13):
        px[x, 13] = IRON[2] if x < 8 else IRON[1]
    for x in (4, 5, 10, 11):
        px[x, 14] = IRON[1]
    px[4, 14] = IRON[2]
    for x, y in [(9, 13), (12, 11), (3, 12)]:
        px[x, y] = RUST[1] if not lit else VERD[0]
    return im


def glass_lit(im, k):
    """Frame k of 8: soul light in the glass, a flame at the bottom, two souls circling it (dim when behind the flame)."""
    px = im.load()
    for y in range(7, 13):
        for x in range(4, 12):
            d = math.hypot((x - 7.5) / 3.0, (y - 12.0) / 3.0)
            c = 3 if d < 0.5 else 2 if d < 1.0 else 1
            px[x, y] = SOUL[c]
    # the reflection down the left pane
    px[4, 7] = SOUL[3]
    # the flame, flickering a little
    flick = [0, 1, 0, 0, 1, 0, 1, 1][k]
    px[7, 12] = SOUL[5]
    px[8, 12] = SOUL[5]
    px[7 + flick, 11] = SOUL[6]
    px[7 + (1 - flick), 11] = SOUL[5]
    px[7 + flick, 10] = SOUL[5]
    # two souls on an ellipse round the flame; behind it first, so the near one is drawn over
    souls = []
    for off in (0.0, math.pi):
        a = 2 * math.pi * k / 8 + off
        gx, gz = 7.5 + 2.7 * math.cos(a), math.sin(a)
        gy = 9.0 + 0.8 * math.sin(2 * a)
        souls.append((gz, gx, gy, a))
    for gz, gx, gy, a in sorted(souls):
        near = gz > 0
        x, y = int(round(gx - 0.5)), int(round(gy - 0.5))
        head, tail = (SOUL[6], SOUL[4]) if near else (SOUL[4], SOUL[3])
        # a round head, and a wisp trailing behind it (the souls go round with rising angle) and down
        back = 1 if math.sin(a) > 0 else -1
        pts = [(x, y, head), (x + 1, y, head), (x, y + 1, head if near else tail), (x + 1, y + 1, tail),
               (x + (1 if back > 0 else 0) + back, y + 2, tail)]
        for qx, qy, c in pts:
            if 4 <= qx <= 11 and 7 <= qy <= 12:
                px[qx, qy] = c
    return im


def glass_dead(im, rng):
    px = im.load()
    for y in range(7, 13):
        for x in range(4, 12):
            c = 2 if (x + y) % 5 == 0 else 1
            if y >= 11:
                c = 0
            px[x, y] = DEAD[c]
    for x, y in [(5, 9), (9, 8), (10, 11), (6, 11)]:
        px[x, y] = DEAD[3]  # grime
    px[4, 7] = DEAD[4]
    px[4, 8] = DEAD[3]
    px[11, 7] = hexc("#8d9196")  # a scrap of old web in the corner
    px[10, 7] = hexc("#5d6166")
    px[7, 12] = hexc("#3a3a38")  # the dead wick
    px[7, 11] = hexc("#232220")
    return im


def item_sprites():
    rng = random.Random(7)
    frames = Image.new("RGBA", (16, 16 * 8))
    for k in range(8):
        frames.paste(glass_lit(lantern_frame(rng, True), k), (0, 16 * k))
    save(frames, TEX / "item/wardens_lantern.png")
    write_json(TEX / "item/wardens_lantern.png.mcmeta", {"animation": {"frametime": 3}})
    save(glass_dead(lantern_frame(rng, False), rng), TEX / "item/snuffed_wardens_lantern.png")
    for name in ("wardens_lantern", "snuffed_wardens_lantern"):
        write_json(A / f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mechanical:item/{name}"}})
        write_json(A / f"models/item/{name}_held.json", held_model(name, name == "wardens_lantern"))
        flat = {"type": "minecraft:model", "model": f"mechanical:item/{name}"}
        write_json(A / f"items/{name}.json", {"model": {"type": "minecraft:select", "property": "minecraft:display_context",
                   "cases": [{"when": ["gui", "ground", "fixed", "on_shelf"], "model": flat}],
                   "fallback": {"type": "minecraft:model", "model": f"mechanical:item/{name}_held"}}})


def held_model(name, lit):
    """The lantern in the hand as a small 3D lantern, every face cut from its own 16x16 sprite (so the lit one's glass is
    animated too); the lit glass gives off light (element light_emission), so it glows in a dark hand."""
    def el(fr, to, side_uv, top_uv=None, glow=0):
        faces = {f: {"uv": side_uv, "texture": "#t"} for f in ("north", "south", "east", "west")}
        faces["up"] = {"uv": top_uv or side_uv, "texture": "#t"}
        faces["down"] = {"uv": top_uv or side_uv, "texture": "#t"}
        e = {"from": fr, "to": to, "faces": faces}
        if glow:
            e["light_emission"] = glow
        return e
    els = [
        el([4.5, 0, 4.5], [11.5, 1.5, 11.5], [3, 13, 13, 14.5], [4, 13, 12, 14]),
        el([4.75, 1.5, 4.75], [11.25, 7.5, 11.25], [3, 7, 13, 13], [4, 12, 12, 13], 15 if lit else 0),
        el([4.5, 7.5, 4.5], [11.5, 8.5, 11.5], [3, 6, 13, 7], [4, 4, 12, 6]),
        el([5.5, 8.5, 5.5], [10.5, 9.5, 10.5], [5, 4, 11, 5], [6, 3, 10, 4]),
        el([6.5, 9.5, 6.5], [9.5, 10.5, 9.5], [6, 3, 10, 4]),
        el([6.75, 10.5, 7.75], [9.25, 13, 8.25], [6, 0, 10, 3], [6, 0, 10, 1]),
    ]
    hand3 = {"rotation": [75, 45, 0], "translation": [0, 1.5, 2.5], "scale": [0.42, 0.42, 0.42]}
    hand1 = {"rotation": [0, 45, 0], "translation": [-0.5, 5, 0], "scale": [0.38, 0.38, 0.38]}
    hand1l = {"rotation": [0, 225, 0], "translation": [-0.5, 5, 0], "scale": [0.38, 0.38, 0.38]}
    return {"textures": {"t": f"mechanical:item/{name}", "particle": f"mechanical:item/{name}"}, "elements": els,
            "display": {"thirdperson_righthand": hand3, "thirdperson_lefthand": hand3,
                        "firstperson_righthand": hand1, "firstperson_lefthand": hand1l,
                        "head": {"translation": [0, 12, 0], "scale": [0.8, 0.8, 0.8]}}}


# ---------------------------------------------------------------- the worn lantern (entity, 64x64; the model is at double size)
# boxes (texOffs u, v, w, h, d) as in client/WornLanternModel
BODY = (0, 0, 8, 10, 8)
CAP = (0, 18, 10, 2, 10)
BASE = (0, 30, 10, 2, 10)
KNOB = (32, 0, 4, 2, 4)
HOOK = (48, 0, 2, 3, 2)
STRAP = (48, 8, 5, 1, 1)
WORN = (64, 64)
LEATHER = [hexc("#2e2018"), hexc("#43301f"), hexc("#5a4129")]


def box_faces(u, v, w, h, d):
    """The UV rectangles of a cube: top, bottom, and the four sides in order (x0, y0, w, h)."""
    return {
        "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d),
        "sides": [(u, v + d, d, h), (u + d, v + d, w, h), (u + d + w, v + d, d, h), (u + 2 * d + w, v + d, w, h)],
    }


def fill_box(px, b, side_fn, top_fn):
    f = box_faces(*b)
    for name in ("top", "bottom"):
        x0, y0, w, h = f[name]
        for y in range(h):
            for x in range(w):
                px[x0 + x, y0 + y] = top_fn(x, y, w, h, name)
    for i, (x0, y0, w, h) in enumerate(f["sides"]):
        for y in range(h):
            for x in range(w):
                px[x0 + x, y0 + y] = side_fn(x, y, w, h, i)


def worn_textures():
    for lit in (True, False):
        im = Image.new("RGBA", WORN, (0, 0, 0, 0))
        px = im.load()
        glass = SOUL if lit else DEAD

        def body_side(x, y, w, h, i):
            if x in (0, w - 1):
                return IRON[2] if (i % 2 == 0) == (x == 0) else IRON[1]
            if y in (0, h - 1):
                return IRON[1]
            if not lit:
                return DEAD[3] if (x * 3 + y + i) % 7 == 0 else DEAD[1] if y < h - 3 else DEAD[0]
            return SOUL[2] if 2 <= x <= w - 3 and y >= 3 else SOUL[1]

        def body_end(x, y, w, h, name):
            return IRON[1] if name == "top" else IRON[0]

        fill_box(px, BODY, body_side, body_end)

        def cap_side(x, y, w, h, i):
            c = IRON[3] if y == 0 else IRON[2]
            if (x + 3 * i) % 6 == 0:
                c = VERD[1] if lit else VERD[0]
            return c

        def cap_end(x, y, w, h, name):
            if name == "bottom":
                return IRON[0]
            edge = x in (0, w - 1) or y in (0, h - 1)
            c = IRON[3] if edge else IRON[2]
            if (x * 7 + y * 3) % 11 == 0:
                c = VERD[1]
            return c

        fill_box(px, CAP, cap_side, cap_end)
        fill_box(px, BASE, lambda x, y, w, h, i: IRON[2] if y == 0 else (RUST[1] if (x + i) % 7 == 0 else IRON[1]), cap_end)
        fill_box(px, KNOB, lambda x, y, w, h, i: IRON[3] if y == 0 else IRON[2], lambda x, y, w, h, n: IRON[4] if n == "top" else IRON[1])
        fill_box(px, HOOK, lambda x, y, w, h, i: IRON[2] if y % 2 == 0 else IRON[1], lambda x, y, w, h, n: IRON[2])
        fill_box(px, STRAP, lambda x, y, w, h, i: LEATHER[2] if x % 4 == 1 else LEATHER[1], lambda x, y, w, h, n: LEATHER[0])
        save(im, TEX / f"entity/worn/wardens_lantern{'' if lit else '_snuffed'}.png")
    # the glow: soul light behind the glass and two souls going round (seen through every pane, bright on the near side)
    for k in range(8):
        im = Image.new("RGBA", WORN, (0, 0, 0, 0))
        px = im.load()
        u, v, w, h, d = BODY
        sides = box_faces(*BODY)["sides"]
        # which way each side looks (unit x, z) and which axis runs left to right along it (as seen from outside)
        looks = [(-1, 0), (0, -1), (1, 0), (0, 1)]
        flick = [0, 1, 0, 0, 1, 0, 1, 1][k]
        for i, (x0, y0, fw, fh) in enumerate(sides):
            lx, lz = looks[i]
            ax, az = -lz, lx  # left to right as seen from outside
            for y in range(1, fh - 1):
                for x in range(1, fw - 1):
                    dist = math.hypot((x + 0.5 - fw / 2) / (fw / 2), (y + 0.5 - (fh - 2)) / (fh * 0.8))
                    a = 255 if dist < 0.5 else 210 if dist < 0.9 else 160
                    c = SOUL[5] if dist < 0.5 else SOUL[4] if dist < 0.9 else SOUL[3]
                    px[x0 + x, y0 + y] = (c[0], c[1], c[2], a)
            # the flame at the bottom middle
            for qx, qy, c in [(fw // 2 - 1, fh - 2, SOUL[5]), (fw // 2, fh - 2, SOUL[5]), (fw // 2 - 1 + flick, fh - 3, SOUL[6]), (fw // 2 - flick, fh - 4, SOUL[5])]:
                px[x0 + qx, y0 + qy] = c
            for off in (0.0, math.pi):
                ang = 2 * math.pi * k / 8 + off
                gx, gz = 2.4 * math.cos(ang), 2.4 * math.sin(ang)
                near = gx * lx + gz * lz > 0
                s = gx * ax + gz * az  # -3..3 across the pane
                cx = int(round(fw / 2 - 0.5 + s))
                cy = int(round(3 + 1.2 * math.sin(2 * ang)))
                body, tail = (SOUL[6], SOUL[5]) if near else (SOUL[4], SOUL[3])
                alpha = 255 if near else 150
                for qx, qy, c in [(cx, cy, body), (cx + 1, cy, body), (cx, cy + 1, tail), (cx + 1, cy + 1, tail), (cx, cy + 2, tail), (cx + 1 - (k % 2), cy + 3, tail)]:
                    if 1 <= qx <= fw - 2 and 1 <= qy <= fh - 2:
                        px[x0 + qx, y0 + qy] = (c[0], c[1], c[2], alpha if qy < cy + 2 else alpha * 2 // 3)
                if near and 1 <= cx <= fw - 3 and 1 <= cy <= fh - 2:
                    px[x0 + cx, y0 + cy] = (SOUL[0][0], SOUL[0][1], SOUL[0][2], 0)  # the eyes: holes in the light
                    px[x0 + cx + 1, y0 + cy] = (SOUL[0][0], SOUL[0][1], SOUL[0][2], 0)
                    px[x0 + cx, y0 + cy - 1 if cy > 1 else y0 + cy] = (SOUL[6][0], SOUL[6][1], SOUL[6][2], 255)
                    px[x0 + cx + 1, y0 + cy - 1 if cy > 1 else y0 + cy] = (SOUL[6][0], SOUL[6][1], SOUL[6][2], 255)
        save(im, TEX / f"entity/worn/wardens_lantern_glow_{k}.png")


# ---------------------------------------------------------------- the coffer (block)

WOOD = [hexc("#2a2119"), hexc("#3a2e23"), hexc("#4b3c2d"), hexc("#5c4b39"), hexc("#6e5c47")]
MOSS = [hexc("#3f4d22"), hexc("#55662d"), hexc("#6b7d3a")]
BAND = [hexc("#24272b"), hexc("#373b40"), hexc("#4c5157")]


def plank(rng, x, y, seam_rows):
    """Weathered grey-brown boards running across, darker at the seams, with grain and worn-pale knots."""
    if y in seam_rows:
        return WOOD[0]
    h = (x * 37 + y * 11 + (x // 5) * 13) % 9
    c = WOOD[2] if h < 4 else WOOD[3] if h < 7 else WOOD[1]
    if rng.random() < 0.06:
        c = WOOD[4]
    return c


def moss_patch(px, rng, cx, cy, r, w=16, h=16):
    """A small clump of moss, ragged at its edge."""
    for y in range(max(0, int(cy - r - 1)), min(h, int(cy + r + 2))):
        for x in range(max(0, int(cx - r - 1)), min(w, int(cx + r + 2))):
            d = math.hypot(x + 0.5 - cx, (y + 0.5 - cy) * 1.3)
            if d < r * (0.7 + 0.5 * rng.random()):
                px[x, y] = MOSS[(x * 3 + y) % 3]


def coffer_side(name, rng):
    """Front/side/back of the chest. Rows 1-4: the lid's edge (rows 1 and 4 its lip and the dark seam under it), rows 6-15:
    the body's boards, running across, grey with age, cracked and worn pale at the edges; moss only in a patch or two."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = plank(rng, x, y, (5, 8, 11, 14))
    for x in range(16):
        px[x, 1] = WOOD[4] if x % 5 else WOOD[3]  # the lid's worn lip
        px[x, 4] = WOOD[0]  # the seam: a dark line under the lid
        px[x, 5] = hexc("#1a140f")
    for x, y in [(3, 9), (4, 9), (12, 12), (13, 12), (7, 7)]:
        px[x, y] = WOOD[0]  # cracks in the boards
    if name == "front":
        for x, y in [(3, 11), (4, 11), (3, 12), (4, 12), (3, 13)]:
            px[x, y] = hexc("#3b5452")  # the warden's sign, a little lantern carved in the grain, worn almost away
        moss_patch(px, rng, 13.0, 15.0, 2.2)
    elif name == "side":
        moss_patch(px, rng, 3.0, 15.2, 2.6)
    else:
        moss_patch(px, rng, 10.0, 15.0, 3.0)
        moss_patch(px, rng, 2.0, 3.0, 1.4)
    return im


def coffer_top(rng):
    """The lid: boards running front to back, the crown worn smooth, one patch of moss and a fallen leaf."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = plank(rng, y, x, (4, 8, 12))
    moss_patch(px, rng, 11.5, 11.0, 2.4)
    px[5, 6] = hexc("#7a5a2a")
    px[6, 6] = hexc("#6a4a22")
    return im


def coffer_iron(rng):
    """Black iron for the straps, corners and hasp: dark, pitted, rust at the rivets."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    for y in range(16):
        for x in range(16):
            c = BAND[1] if (x * 7 + y * 3) % 5 else BAND[0]
            if rng.random() < 0.08:
                c = RUST[0]
            px[x, y] = c
    for y in range(1, 16, 4):  # rivets
        for x in range(1, 16, 4):
            px[x, y] = BAND[2]
            if rng.random() < 0.3:
                px[x, y] = RUST[1]
    return im


def coffer_bottom(rng):
    im = Image.new("RGBA", (16, 16), WOOD[0])
    px = im.load()
    for y in range(16):
        for x in range(16):
            px[x, y] = WOOD[0] if (x + y) % 4 else WOOD[1]
    return im


def coffer():
    rng = random.Random(1213)
    for name in ("front", "side", "back"):
        save(coffer_side(name, rng), TEX / f"block/wardens_coffer_{name}.png")
    save(coffer_top(rng), TEX / "block/wardens_coffer_top.png")
    save(coffer_bottom(rng), TEX / "block/wardens_coffer_bottom.png")
    save(coffer_iron(rng), TEX / "block/wardens_coffer_iron.png")
    t = {k: f"mechanical:block/wardens_coffer_{k}" for k in ("front", "side", "back", "top", "bottom", "iron")}
    t["particle"] = t["side"]

    def face(tex, uv):
        return {"texture": "#" + tex, "uv": uv}

    def box(fr, to, faces):
        return {"from": fr, "to": to, "faces": faces}

    def iron(fr, to):
        """An iron piece: every face from the iron texture, sized to the piece."""
        w, h, d = to[0] - fr[0], to[1] - fr[1], to[2] - fr[2]
        uv = lambda a, b: [0, 0, max(0.5, a), max(0.5, b)]
        return box(fr, to, {"north": face("iron", uv(w, h)), "south": face("iron", uv(w, h)), "east": face("iron", uv(d, h)),
                            "west": face("iron", uv(d, h)), "up": face("iron", uv(w, d)), "down": face("iron", uv(w, d))})

    # facing north in the model (the front, with the hasp, at low z). A chest 12 wide, 10 deep, 10 high, sunk a pixel into the
    # ground: the body, the lid over it (a hair wider, the seam between them), its crown rounded off on top; two iron
    # straps over body, lid and crown, iron caps on the eight corners, the hasp hanging over the seam with its ring
    X0, X1, Z0, Z1 = 2, 14, 3, 13
    els = [
        box([X0, -1, Z0], [X1, 6, Z1], {
            "north": face("front", [2, 8, 14, 15]), "south": face("back", [2, 8, 14, 15]),
            "east": face("side", [3, 8, 13, 15]), "west": face("side", [3, 8, 13, 15]), "down": face("bottom", [2, 3, 14, 13])}),
        box([X0 - 0.25, 6, Z0 - 0.25], [X1 + 0.25, 9, Z1 + 0.25], {
            "north": face("front", [1.75, 1, 14.25, 4]), "south": face("back", [1.75, 1, 14.25, 4]),
            "east": face("side", [2.75, 1, 13.25, 4]), "west": face("side", [2.75, 1, 13.25, 4]),
            "up": face("top", [1.75, 2.75, 14.25, 13.25]), "down": face("bottom", [1.75, 2.75, 14.25, 13.25])}),
        box([X0 + 0.5, 9, Z0 + 0.75], [X1 - 0.5, 10, Z1 - 0.75], {
            "north": face("top", [2.5, 0, 13.5, 1]), "south": face("top", [2.5, 0, 13.5, 1]),
            "east": face("top", [3.75, 0, 12.25, 1]), "west": face("top", [3.75, 0, 12.25, 1]),
            "up": face("top", [2.5, 3.75, 13.5, 12.25])}),
    ]
    for sx in (4.0, 11.0):  # the straps
        els += [iron([sx, -0.9, Z0 - 0.1], [sx + 1, 6, Z1 + 0.1]),
                iron([sx, 6, Z0 - 0.35], [sx + 1, 9.1, Z1 + 0.35]),
                iron([sx, 9, Z0 + 0.65], [sx + 1, 10.1, Z1 - 0.65])]
    for cx in (X0 - 0.1, X1 - 1.4):  # the corner caps, low on the body and on the lid
        for cz in (Z0 - 0.1, Z1 - 1.4):
            els += [iron([cx, -0.9, cz], [cx + 1.5, 1.5, cz + 1.5]),
                    iron([cx - 0.25 * (1 if cx < 8 else -1), 7.5, cz - 0.25 * (1 if cz < 8 else -1)],
                         [cx + 1.5 - 0.25 * (1 if cx < 8 else -1), 9.15, cz + 1.5 - 0.25 * (1 if cz < 8 else -1)])]
    els += [iron([7, 4, Z0 - 0.45], [9, 8.5, Z0 - 0.15]),  # the hasp over the seam
            iron([7.5, 2.5, Z0 - 0.7], [8.5, 4.5, Z0 - 0.2])]  # its ring, the lock long rusted shut
    write_json(A / "models/block/wardens_coffer.json", {"parent": "minecraft:block/block", "textures": t, "elements": els,
                                                        "ambientocclusion": True})
    write_json(A / "blockstates/wardens_coffer.json", {"variants": {
        f"facing={f}": {"model": "mechanical:block/wardens_coffer", **({"y": y} if y else {})}
        for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
    write_json(A / "items/wardens_coffer.json", {"model": {"type": "minecraft:model", "model": "mechanical:block/wardens_coffer"}})


# ---------------------------------------------------------------- the souls on the screen (GUI, 32x32 faces, 24x40 hands)

GHOST = [hexc("#0e3d47"), hexc("#1d6c79"), hexc("#3fb0bc"), hexc("#86e6ec"), hexc("#d4fdff")]


def quant(v):
    """A brightness 0..1 to the five-step soul ramp (and its alpha), so the art stays flat pixel art."""
    i = max(0, min(4, int(v * 5)))
    return GHOST[i]


def face(seed, mouth, tilt):
    rng = random.Random(seed)
    W, H = 32, 32
    im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    px = im.load()
    for y in range(H):
        for x in range(W):
            cx = 16 + tilt * (y - 12) * 0.15
            dx, dy = (x + 0.5 - cx) / 8.5, (y + 0.5 - 12.5) / 10.5
            r = math.hypot(dx, dy)
            # the head, and below the jaw a tail of soul-stuff drawing out into streaks
            streak = 0.0
            if y > 18:
                band = math.sin(x * 1.3 + seed) * 0.5 + 0.5
                fall = (y - 18) / 13.0
                streak = max(0.0, (1 - abs(x + 0.5 - cx) / (7.5 - 4 * fall)) * (1 - fall) * (0.55 + 0.45 * band))
            v = max(1 - r, 0) * 1.6 if r < 1 else 0
            v = max(v, streak)
            # a bright rim round the hood, as if lit from inside
            if 0.82 < r < 1.0 and y < 18:
                v = max(v, 0.75)
            if v <= 0.08:
                continue
            if y > 22 and rng.random() < 0.35:
                continue  # dissolving
            a = 255 if v > 0.35 else 170 if v > 0.18 else 90
            c = quant(min(0.99, v * 0.9))
            px[x, y] = (c[0], c[1], c[2], a)
    # hollow eyes and an open mouth: holes into the dark, ringed a little brighter
    def hole(cx, cy, rx, ry):
        for y in range(H):
            for x in range(W):
                d = math.hypot((x + 0.5 - cx) / rx, (y + 0.5 - cy) / ry)
                if d < 1:
                    px[x, y] = (4, 16, 20, 235) if d < 0.75 else GHOST[1][:3] + (235,)
    ex = 4.2
    hole(16 - ex + tilt * 0.3, 11.5, 2.3, 3.1)
    hole(16 + ex + tilt * 0.3, 11.5 + tilt * 0.4, 2.3, 3.1)
    hole(16 + tilt * 0.6, 19.5, 1.6 + mouth * 0.6, 2.6 + mouth * 1.4)
    # faint glints deep in the sockets
    for gx in (16 - ex, 16 + ex):
        px[int(gx + tilt * 0.3), 12] = GHOST[3][:3] + (200,)
    return im


def seg_dist(px_, py_, ax, ay, bx, by):
    dx, dy = bx - ax, by - ay
    t = max(0.0, min(1.0, ((px_ - ax) * dx + (py_ - ay) * dy) / (dx * dx + dy * dy)))
    return math.hypot(px_ - ax - t * dx, py_ - ay - t * dy), t


def hand(seed, curl):
    """A soul's hand reaching up out of the dark: long thin bony fingers of three joints each (curled: bent in to grasp),
    their bones running down into a thin wrist that trails off into smoke. No palm: between the bones only a faint mist.
    Shaded from a distance field: a bright bone core, a glowing rim, the mist dim and thin."""
    rng = random.Random(seed)
    W, H = 24, 48
    im = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    px = im.load()
    wrist = (12.0, 31.0)
    bones = []  # (a, b, width at a, width at b)
    # knuckles on an arc above the wrist; each finger: angle, three lengths
    for i, (kx, ky, ang, lens) in enumerate([(8.2, 21.0, -0.32, (6.5, 5.0, 4.0)), (10.6, 19.8, -0.1, (7.5, 5.5, 4.5)),
                                              (13.2, 19.9, 0.1, (7.2, 5.4, 4.3)), (15.6, 21.2, 0.3, (6.0, 4.6, 3.6))]):
        bones.append(((wrist[0] + (kx - 12) * 0.35, wrist[1]), (kx, ky), 0.75, 0.6))  # the bone of the hand
        x, y, a, w = kx, ky, ang, 0.75
        for j, L in enumerate(lens):
            # each joint bends a little outward when open; curled, the last two fold hard in over the palm
            a += (0.08 if ang > 0 else -0.08) * (1 - curl) + curl * (0.0 if j == 0 else 0.8) * (1 if kx < 12 else -1)
            nx, ny = x + math.sin(a) * L, y - math.cos(a) * L
            bones.append(((x, y), (nx, ny), w, w * 0.8))
            x, y, w = nx, ny, w * 0.8
    # the thumb, out to the side
    tx, ty, ta = 16.6, 27.0, 0.9 - curl * 0.9
    for j, L in enumerate((4.5, 4.0, 3.2)):
        nx, ny = tx + math.sin(ta) * L, ty - math.cos(ta) * L
        bones.append(((tx, ty), (nx, ny), 0.8 - j * 0.12, 0.7 - j * 0.12))
        tx, ty, ta = nx, ny, ta - 0.35 - curl * 0.5
    # the wrist and forearm, thin, swaying as it goes down into smoke
    prev = wrist
    for k in range(1, 9):
        y = wrist[1] + k * 2.2
        x = 12.0 + math.sin(y * 0.5 + seed) * (k / 8) * 2.4
        bones.append((prev, (x, y), 1.3 - k * 0.07, 1.25 - k * 0.07))
        prev = (x, y)

    for y in range(H):
        for x in range(W):
            cx, cy = x + 0.5, y + 0.5
            best = -9.0
            for (ax, ay), (bx, by), wa, wb in bones:
                d, t = seg_dist(cx, cy, ax, ay, bx, by)
                best = max(best, wa + (wb - wa) * t - d)
            # the faint mist where a palm would be, between the hand bones
            mist = max(0.0, 1 - math.hypot((cx - 12) / 4.2, (cy - 25.5) / 5.0))
            if best > 0.45:
                c, a = (GHOST[4], 255) if best > 0.85 else (GHOST[3], 240)
            elif best > -0.35:
                c, a = GHOST[2], 210  # the glowing rim of each bone
            elif mist > 0.05:
                c, a = GHOST[1], int(90 * mist)
            else:
                continue
            fall = max(0.0, (y - 33) / 15)
            if fall and rng.random() < fall * 0.85:
                continue  # dissolving into smoke
            px[x, y] = (c[0], c[1], c[2], int(a * (1 - fall * 0.6)))
    # the knuckles a shade darker, the fingertips brightest
    for (ax, ay), (bx, by), wa, wb in bones[:-8]:
        for qx, qy, c in ((int(ax), int(ay), GHOST[2]), (int(bx), int(by), GHOST[4])):
            if 0 <= qx < W and 0 <= qy < H and px[qx, qy][3] > 200:
                px[qx, qy] = c[:3] + (255,)
    return im


PAD = 6  # room round a soften()ed soul for its glow


def value_noise(seed, w, h, cell):
    """Smooth 0..1 noise (bilinear value noise, two octaves)."""
    rng = random.Random(seed)
    out = [[0.0] * w for _ in range(h)]
    for c, amp in ((cell, 0.65), (cell / 2, 0.35)):
        gw, gh = int(w / c) + 2, int(h / c) + 2
        g = [[rng.random() for _ in range(gw)] for _ in range(gh)]
        for y in range(h):
            for x in range(w):
                fx, fy = x / c, y / c
                ix, iy = int(fx), int(fy)
                tx, ty = fx - ix, fy - iy
                tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
                top = g[iy][ix] * (1 - tx) + g[iy][ix + 1] * tx
                bot = g[iy + 1][ix] * (1 - tx) + g[iy + 1][ix + 1] * tx
                out[y][x] += amp * (top * (1 - ty) + bot * ty)
    return out


def soften(im, seed, fall_from):
    """A pixel-art soul made a thing of light: doubled, its edges softened and eaten away by noise (more and more below
    row fall_from, where it trails off), with a soft glow of its own colour round it. Never a flat sticker."""
    from PIL import ImageFilter
    w, h = im.size
    big = Image.new("RGBA", (w * 2 + 2 * PAD, h * 2 + 2 * PAD), (0, 0, 0, 0))
    big.paste(im.resize((w * 2, h * 2), Image.NEAREST), (PAD, PAD))
    W, H = big.size
    alpha = big.getchannel("A")
    soft = alpha.filter(ImageFilter.GaussianBlur(1.3))
    noise = value_noise(seed, W, H, 5)
    core = big.load()
    sa = soft.load()
    for y in range(H):
        fall = max(0.0, (y - PAD - fall_from * 2) / (h * 2 - fall_from * 2))
        for x in range(W):
            r, g, b, a = core[x, y]
            if a == 0:
                continue
            edge = 1 - sa[x, y] / 255  # 0 deep inside, towards 1 at the rim
            keep = max(0.0, min(1.0, (noise[y][x] + 0.3 - edge * 1.5 - fall * 1.4) * 2.5))
            core[x, y] = (r, g, b, int(min(a, sa[x, y]) * keep * 0.9))
    glow = big.filter(ImageFilter.GaussianBlur(4.5))
    gp = glow.load()
    for y in range(H):
        for x in range(W):
            r, g, b, a = gp[x, y]
            gp[x, y] = (min(255, r + 30), min(255, g + 50), min(255, b + 50), int(min(255, a * 0.9)))
    return Image.alpha_composite(glow, big)


def tunnel():
    """The dark closing in: clear inside, near-black with a cold blue at the rim, ragged (the edge wavers by angle)."""
    S = 256
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    px = im.load()
    for y in range(S):
        for x in range(S):
            dx, dy = (x + 0.5) / (S / 2) - 1, (y + 0.5) / (S / 2) - 1
            r, th = math.hypot(dx, dy), math.atan2(dy, dx)
            rag = 0.04 * math.sin(5 * th + 1) + 0.03 * math.sin(9 * th + 4) + 0.015 * math.sin(17 * th)
            # opaque from r 0.7 on at the latest, so a square of half 0.7 drawn black round it never shows a seam
            t = max(0.0, min(1.0, (r - (0.28 + rag)) / (0.6 - 0.28)))
            a = t * t * (3 - 2 * t)
            px[x, y] = (3, 9, 12, int(a * 255))
    return im


def gui():
    for i, (mouth, tilt) in enumerate([(0.6, 0.0), (1.0, 1.6), (0.3, -1.4)]):
        save(soften(face(i * 11 + 3, mouth, tilt), 40 + i, 17), TEX / f"gui/ward_curse/face_{i}.png")
    for i, curl in enumerate([0.0, 1.0]):
        save(soften(hand(i * 5 + 1, curl), 50 + i, 32), TEX / f"gui/ward_curse/hand_{i}.png")
    save(tunnel(), TEX / "gui/ward_curse/dark.png")


# ---------------------------------------------------------------- loot and lang


def loot():
    def item(name, w, lo, hi):
        e = {"type": "minecraft:item", "name": name, "weight": w}
        if hi > 1:
            e["modifier"] = [{"type": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": lo, "max": hi}}]
        return e

    write_json(RES / "data/mechanical/loot_table/chests/wardens_coffer.json", {
        "type": "minecraft:chest",
        "pools": [
            {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "mechanical:snuffed_wardens_lantern"}]},
            {"rolls": {"type": "minecraft:uniform", "min": 2, "max": 3}, "entries": [
                item("minecraft:flint", 4, 1, 2), item("minecraft:stick", 4, 1, 3)]},
            {"rolls": 1, "entries": [item("mechanical:copper_coin", 1, 1, 2)]},
        ],
    })


KEYS = {
    "item.mechanical.snuffed_wardens_lantern": "Snuffed Warden's Lantern",
    "item.mechanical.wardens_lantern": "Warden's Lantern",
    "block.mechanical.wardens_coffer": "Warden's Coffer",
    "tooltip.mechanical.snuffed_wardens_lantern": "Cold and silent. A spirit might wake it again.",
    "tooltip.mechanical.wardens_lantern": "Wear it in the Charm slot or hold it: the souls of The Old Ward let its bearer pass.",
    "message.mechanical.wardens_coffer.empty": "Nothing more for you here. Come back in %s days.",
    "message.mechanical.wardens_coffer.empty_soon": "Nothing more for you here. Come back tomorrow.",
    "message.mechanical.ward_curse.woke": "The souls of The Old Ward dragged you back. None leave without a warden's light.",
    "message.mechanical.ward_curse.woke_out": "The souls of The Old Ward drove you back. None pass the clearing without a warden's light.",
    "talk.mechanical.spawn_spirit.lantern": "A warden's lamp. I know this light: it burned on the wall when the wall was whole. "
                                            "Hold it close... There. The souls along the Ward will know it now, and let you by.",
    "talk.mechanical.spawn_spirit.lantern_not_yet": "A warden's lamp... It will not wake for you yet. The wardens had lived long in the Wood "
                                                    "before they ever walked the wall, and their light knows it. I feel %1$s of that life in you; "
                                                    "it asks for %2$s.",
    "talk.mechanical.spawn_spirit.lantern_how": "Live here a while. Cut and carve, gather and hunt, build, cook, fight. "
                                                "Every skill you grow brings the light closer. Then come back to me.",
    "talk.mechanical.spawn_spirit.lantern_lit": "Your lamp still burns. Keep it lit beyond the Ward, and the souls there will not touch you.",
    "talk.mechanical.oak_keeper.lantern": "That lamp burned with the light of the dead. Ours is the light of green and growing things. "
                                          "Take it to the spirit where the world began.",
    "talk.mechanical.watcher.lantern": "A warden's lamp, far from its wall. We kept watch beside the wardens once, on the outer ring. "
                                       "There. It burns again. Cross the clearing with it, and the souls will let you by.",
    "talk.mechanical.watcher.lantern_not_yet": "A warden's lamp... It will not wake for you yet. That light knows a life lived long, "
                                               "and we feel %1$s of it in you; it asks for %2$s. Grow in your crafts, and come back.",
    "talk.mechanical.wizard.no_lantern": "I can send you there, but not past the Old Ward without a lit Warden's Lantern. "
                                         "The souls on the wall would only drag you straight back.",
}


def lang():
    data = json.loads(LANG.read_text(encoding="utf-8"))
    data.update(KEYS)
    LANG.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__":
    item_sprites()
    worn_textures()
    coffer()
    gui()
    loot()
    lang()
    print("ward curse:", len(KEYS), "lang keys")
