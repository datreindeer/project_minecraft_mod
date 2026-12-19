"""Signposts (worldgen/Signposts.java, client/SignpostRenderer.java, docs/signposts.md). Writes:
- textures: the weathered post (sides, end grain), the plank strip the arms are cut from (36 x 16: the face in the top 8
  rows, the edges below), the item picture
- blockstate with the two halves of the post and the three arm models (states the renderer draws, never placed), block
  models, item definition and model, lang, loot table (the lower half gives the post; breaking the upper half takes the lower with its drop), block tag (mineable with an axe)
Arm geometry (kept in step with SignpostRenderer.LENGTH / PLANK): an arm lies along +x from the post's axis at x = 0, its
plank 8 px high and 2 thick (z 7..9), a body then an arrowhead tapering 1 px a step for three steps, three lengths.
Any time after gen_waystone, before gen_block_items / gen_heightmap / gen_advancements (gen_heightmap lists the post by
its model: full block high, so solid).
Run: python scripts/gen_signpost.py
"""
import json
import math
from pathlib import Path

from PIL import Image
from model_zfix import defight_model  # noqa: E402

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/resources"
A, D = RES / "assets/mechanical", RES / "data"
TEX = A / "textures"
M = "mechanical:"

LENGTHS = (20, 26, 32)
PLANK_H = 8
STRIP_W = 36

POST = [(68, 54, 40), (86, 69, 51), (104, 85, 63), (124, 103, 78), (142, 121, 94)]
BOARD = [(112, 92, 68), (134, 111, 82), (154, 130, 98), (172, 148, 114), (188, 165, 132)]
MOSS = [(52, 78, 36), (70, 98, 44), (92, 120, 54), (116, 142, 70)]
NAIL = (46, 42, 40)
NAIL_LIGHT = (150, 142, 130)


def write(path, obj):
    obj = defight_model(obj)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(obj, indent=2) + "\n", encoding="utf-8")


def hsh(*v):
    n = 0
    for x in v:
        n = (n * 374761393 + int(x) * 668265263 + 1442695041) & 0xFFFFFFFF
        n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((n ^ (n >> 16)) % 1000) / 1000.0


def smooth(x, y, salt):
    """Value noise, 0..1, cells of 1."""
    x0, y0 = math.floor(x), math.floor(y)
    fx, fy = x - x0, y - y0
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a, b = hsh(x0, y0, salt), hsh(x0 + 1, y0, salt)
    c, d = hsh(x0, y0 + 1, salt), hsh(x0 + 1, y0 + 1, salt)
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def ramp(palette, level):
    return palette[max(0, min(len(palette) - 1, int(round(level))))]


# ---------------------------------------------------------------- textures

def post_side():
    """Weathered upright wood: long vertical grain, board seams, a few cracks; a little moss at the foot and one or two small patches, grey lichen specks."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 255))
    for y in range(16):
        for x in range(16):
            grain = smooth(x * 1.1, y * 0.12, 1)
            level = 1.6 + grain * 1.5 + (hsh(x, y, 2) - 0.5) * 0.6
            if x % 8 == 0:
                level -= 1.1  # a seam between two boards
            im.putpixel((x, y), (*ramp(POST, level), 255))
    for cx in (3, 11):  # cracks
        top = int(hsh(cx, 5, 3) * 8)
        for y in range(top, top + 3 + int(hsh(cx, 6, 3) * 3)):
            im.putpixel((cx, y), (*POST[0], 255))
    for y in range(16):
        for x in range(16):
            n = smooth(x * 0.6, y * 0.6, 4)
            rise = (y / 15.0) ** 3  # moss only creeps up a little from the foot (y grows down)
            if rise * 0.8 + n * 0.45 > 0.93 or (n > 0.86 and y < 9):
                im.putpixel((x, y), (*ramp(MOSS, 0.2 + n * 2.0 + (hsh(x, y, 6) - 0.5)), 255))
            elif hsh(x, y, 7) < 0.03:
                im.putpixel((x, y), (150, 150, 138, 255))  # lichen
    return im


def post_top():
    """End grain: rings round the middle, a crack, moss in one corner."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 255))
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            ring = 0.5 + 0.5 * math.sin(d * 1.9 + hsh(0, 1, 9) * 3)
            level = 1.4 + ring * 1.8 + (hsh(x, y, 8) - 0.5) * 0.8
            im.putpixel((x, y), (*ramp(POST, level), 255))
    for x in range(2, 9):
        im.putpixel((x, 7 + (x // 4)), (*POST[0], 255))  # a check running out from the heart
    for y in range(16):
        for x in range(16):
            if (x + y) > 23 and smooth(x * 0.5, y * 0.5, 10) > 0.5:
                im.putpixel((x, y), (*ramp(MOSS, 0.5 + hsh(x, y, 11) * 2.4), 255))
    return im


def board_strip():
    """The arm's plank: the face in rows 0..7 (u along the arm from the post's axis + 2), the edges (top, bottom, ends) in rows 8..15."""
    im = Image.new("RGBA", (STRIP_W, 16), (0, 0, 0, 255))
    for y in range(PLANK_H):
        for x in range(STRIP_W):
            streak = smooth(x * 0.16, y * 0.9, 21)
            level = 1.7 + streak * 2.2 + (hsh(x, y, 22) - 0.5) * 0.7
            if y in (0, PLANK_H - 1):
                level -= 1.0  # the worn edge of the plank
            elif y == 1:
                level += 0.4
            im.putpixel((x, y), (*ramp(BOARD, level), 255))
    for kx, ky in ((19, 3), (28, 5)):  # a knot, one dark pixel with a darker ring
        im.putpixel((kx, ky), (*BOARD[0], 255))
        for ox, oy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            im.putpixel((kx + ox, ky + oy), (*BOARD[1], 255))
    for nx in (6,):  # nails near the post
        for ny in (1, PLANK_H - 2):
            im.putpixel((nx, ny), (*NAIL, 255))
            im.putpixel((nx + 1, ny - 1), (*NAIL_LIGHT, 255))
            if ny > 1:
                im.putpixel((nx, ny + 1), (*BOARD[0], 255))  # the rust-stain below it
    for x in range(STRIP_W):  # moss along the top edge, in clumps
        n = smooth(x * 0.28, 0.5, 23)
        if n > 0.55:
            for y in range(0, 1 + int((n - 0.55) * 9)):
                im.putpixel((x, min(PLANK_H - 1, y)), (*ramp(MOSS, 0.6 + n * 2.4 + (hsh(x, y, 24) - 0.5)), 255))
    for y in range(PLANK_H, 16):  # the edges: darker, end grain
        for x in range(STRIP_W):
            level = 1.0 + smooth(x * 0.3, y * 0.7, 25) * 1.8 + (hsh(x, y, 26) - 0.5) * 0.6
            im.putpixel((x, y), (*ramp(BOARD, level - 0.6), 255))
    return im


def item_icon():
    """16 x 16: a post with a carved cap and two arms, one pointing each way."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))

    def px(x, y, c):
        im.putpixel((x, y), (*c, 255))

    dark, mid, light = POST[0], POST[2], POST[4]
    for y in range(3, 16):  # the post
        px(7, y, mid)
        px(8, y, light if y % 5 else mid)
        px(6, y, dark)
        px(9, y, dark)
    for x in range(5, 11):  # cap
        px(x, 1, dark)
    for x in range(6, 10):
        px(x, 2, mid)
    px(7, 0, dark)
    px(8, 0, dark)
    px(6, 2, dark)
    px(9, 2, dark)

    def arm(x0, x1, y0, y1, tip_right):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                edge = y in (y0, y1)
                px(x, y, BOARD[1] if edge else BOARD[3])
        tx = x1 + 1 if tip_right else x0 - 1
        mid_y = (y0 + y1) // 2
        px(tx, mid_y, BOARD[1])
        px(tx, mid_y + 1, BOARD[1])
        for y in (y0, y1):
            im.putpixel((x1 if tip_right else x0, y), (*BOARD[0], 255))
        nx = x0 + 1 if tip_right else x1 - 1
        px(nx, mid_y, NAIL)

    arm(9, 13, 4, 6, True)
    arm(2, 6, 9, 11, False)
    for x in range(5, 11):
        px(x, 15, MOSS[1] if hsh(x, 3, 30) < 0.6 else MOSS[0])
    return im


# ---------------------------------------------------------------- models

def face(tex, uv=None, **extra):
    out = {"texture": tex, **extra}
    if uv is not None:
        out["uv"] = uv
    return out


def post_box(frm, to, top="#cap"):
    names = ("north", "south", "east", "west")
    faces = {n: face("#post") for n in names}
    faces["up"], faces["down"] = face(top), face(top)
    return {"from": frm, "to": to, "faces": faces}


def arm_box(x0, x1, y0, y1):
    """One slice of the arm: the plank's face continues along the strip (u = x + 2, v = 8 - y)."""
    u0, u1 = x0 + 2, x1 + 2
    v0, v1 = PLANK_H - y1, PLANK_H - y0
    return {"from": [x0, y0, 7], "to": [x1, y1, 9], "faces": {
        "south": face("#board", [u0, v0, u1, v1]),
        "north": face("#board", [u1, v0, u0, v1]),  # the far face runs the same way along the arm
        "up": face("#board", [u0, 8, u1, 10]),
        "down": face("#board", [u0, 10, u1, 12]),
        "east": face("#board", [STRIP_W - 2, 8, STRIP_W, 8 + (y1 - y0)]),
        "west": face("#board", [STRIP_W - 2, 8, STRIP_W, 8 + (y1 - y0)]),
    }}


def arm_elements(length):
    els = [arm_box(-2, length - 3, 0, PLANK_H)]
    for k in range(3):  # the arrowhead: 1 px a step, 1 px less high each side
        els.append(arm_box(length - 3 + k, length - 2 + k, 1 + k, PLANK_H - 1 - k))
    return els


def models():
    tex = {"particle": f"{M}block/signpost_post", "post": f"{M}block/signpost_post", "cap": f"{M}block/signpost_cap"}
    lower = [post_box([4, 0, 4], [12, 2, 12]), post_box([5, 0, 5], [11, 16, 11])]
    upper = [post_box([5, 0, 5], [11, 9, 11]), post_box([4, 9, 4], [12, 10.5, 12]), post_box([5, 10.5, 5], [11, 12, 11]),
             post_box([3.5, 12, 3.5], [12.5, 13.5, 12.5]), post_box([4.5, 13.5, 4.5], [11.5, 14.5, 11.5]), post_box([6, 14.5, 6], [10, 16, 10])]
    write(A / "models/block/signpost_lower.json", {"parent": "minecraft:block/block", "textures": tex, "elements": lower})
    write(A / "models/block/signpost_upper.json", {"parent": "minecraft:block/block", "textures": tex, "elements": upper})
    variants = {"part=lower": {"model": f"{M}block/signpost_lower"}, "part=upper": {"model": f"{M}block/signpost_upper"}}
    for i, length in enumerate(LENGTHS):
        write(A / f"models/block/signpost_arm_{i}.json", {
            "parent": "minecraft:block/block",
            "textures": {"particle": f"{M}block/signpost_board", "board": f"{M}block/signpost_board"},
            "elements": arm_elements(length)})
        variants[f"part=arm_{i}"] = {"model": f"{M}block/signpost_arm_{i}"}
    write(A / "blockstates/signpost.json", {"variants": variants})
    write(A / "items/signpost.json", {"model": {"type": "minecraft:model", "model": f"{M}item/signpost"}})
    write(A / "models/item/signpost.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{M}item/signpost"}})


def data():
    write(D / "mechanical/loot_table/blocks/signpost.json", {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "mechanical:signpost",
                                            "condition": {"type": "minecraft:match_block", "blocks": "mechanical:signpost", "state": {"part": "lower"}}}],
                   "condition": {"type": "minecraft:survives_explosion"}}],
        "random_sequence": "mechanical:blocks/signpost"})
    for tag in ("minecraft:mineable/axe",):
        ns, path = tag.split(":")
        f = D / f"{ns}/tags/block/{path}.json"
        t = json.loads(f.read_text(encoding="utf-8"))
        if M + "signpost" not in t["values"]:
            t["values"].append(M + "signpost")
        write(f, t)


LANG = {
    "block.mechanical.signpost": "Signpost",
    "block.mechanical.signpost.kind.town": "Town",
    "block.mechanical.signpost.kind.village": "Village",
    "block.mechanical.signpost.kind.tribe": "Tribe Camp",
    "block.mechanical.signpost.kind.oak": "Ancient Oak",
    "block.mechanical.signpost.kind.waystone": "Waystone",
    "block.mechanical.signpost.kind.spawn": "World Spawn",
    "block.mechanical.signpost.m": "%s m",
    "block.mechanical.signpost.km": "%s km",
    "block.mechanical.signpost.says": "To %1$s: %2$s m %3$s (x %4$s, z %5$s)",
    "block.mechanical.signpost.nothing": "None of the arms points at a place you know of.",
    "block.mechanical.signpost.fresh": "The arms are blank for now. Look again in a moment.",
    "block.mechanical.signpost.dir.0": "north",
    "block.mechanical.signpost.dir.1": "north-east",
    "block.mechanical.signpost.dir.2": "east",
    "block.mechanical.signpost.dir.3": "south-east",
    "block.mechanical.signpost.dir.4": "south",
    "block.mechanical.signpost.dir.5": "south-west",
    "block.mechanical.signpost.dir.6": "west",
    "block.mechanical.signpost.dir.7": "north-west",
}


def lang():
    path = A / "lang/en_us.json"
    data = json.loads(path.read_text(encoding="utf-8"))
    data.update(LANG)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=True) + "\n", encoding="utf-8")


def save(img, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    img.save(path)


if __name__ == "__main__":
    save(post_side(), TEX / "block/signpost_post.png")
    save(post_top(), TEX / "block/signpost_cap.png")
    save(board_strip(), TEX / "block/signpost_board.png")
    save(item_icon(), TEX / "item/signpost.png")
    models()
    data()
    lang()
    print("signpost ok")
