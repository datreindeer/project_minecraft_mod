"""Pictures of a 3x2 thicket (with a few top blocks) outside the game, to judge the seams and the outline of the bushes.
usage: python scripts/thicket_preview.py out.png [kind ...] [--stage=3]"""
import random
import sys

from PIL import Image, ImageDraw

import gen_registry as g
from registry_models import (Models, blockstate_props, default_state, element_faces, match_when, model_elements, render_thumb,
                             rotate_block)

LOW = {"crowberry", "bearberry", "caper", "cranberry", "dewberry"}
VIEWS = [("corner", (-1.0, 0.85, -1.0)), ("front, eye height", (0.12, 0.2, 1.0)), ("from above", (0.02, 1.0, 0.12)),
         ("side", (1.0, 0.25, 0.1))]
CELLS = [(x, 0, z) for x in range(3) for z in range(2)]
TALL = [(0, 1, 0), (1, 1, 0), (1, 1, 1)]


def layout(kind, stage, leafless=False):
    cells = CELLS + ([] if kind in LOW else TALL)
    out = []
    for x, y, z in cells:
        st = {"young": "false", "leafless": str(leafless).lower(), "age": str(stage), "half": "upper" if y else "lower"}
        for side, (dx, dz) in {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}.items():
            st[side] = str((x + dx, y, z + dz) in cells).lower()
        out.append((x, y, z, f"mechanical:{kind}", st))
    return out


def quads_of(kind, cells):
    """As Models.block_quads, but picks one of a part's variants by position (as the game does) and honours uvlock."""
    m, quads, keys, imgs = Models(g, use_gradle=False), [], [], []
    bs = g.read_json(f"assets/mechanical/blockstates/{kind}.json")
    for dx, dy, dz, _, given in cells:
        st = default_state(blockstate_props(bs), given)
        for i, part in enumerate(bs["multipart"]):
            if "when" in part and not match_when(part["when"], st):
                continue
            a = part["apply"]
            if isinstance(a, list):
                a = random.Random(dx * 7349 + dy * 911 + dz * 131 + i).choice(a)
            tex = g.model_textures(a["model"])
            for el in model_elements(g, a["model"]):
                for face, pos, uv, tref in element_faces(el, tex):
                    k, img = m._block_texture(tref)
                    if k not in keys:
                        keys.append(k)
                        imgs.append(img)
                    pts = [rotate_block(pos[3 * c:3 * c + 3], 0, a.get("y", 0)) for c in range(4)]
                    if a.get("uvlock") and a.get("y") and not el.get("rotation") and "uv" not in el["faces"][face]:
                        xs = [q[0] for q in pts]
                        for c, (x, _, z) in enumerate(pts):
                            if face in ("up", "down"):
                                uv[2 * c:2 * c + 2] = [x / 16, z / 16]
                            elif max(xs) - min(xs) < 1e-6:  # now faces east or west
                                uv[2 * c] = (16 - z if x > 8 else z) / 16
                            else:
                                uv[2 * c] = (16 - x if z < 8 else x) / 16
                    p = []
                    for x, y, z in pts:
                        p += [x / 16 + dx, y / 16 + dy, z / 16 + dz]
                    quads.append((keys.index(k), p, uv))
    return quads, imgs


def shot(kind, stage, leafless=False, size=700):
    quads, imgs = quads_of(kind, layout(kind, stage, leafless))
    row = Image.new("RGBA", (size * 2, size * 2), (150, 168, 190, 255))
    d = ImageDraw.Draw(row)
    for i, (name, cam) in enumerate(VIEWS):
        row.alpha_composite(render_thumb(quads, imgs, size=size, cam=cam, cull=True), (i % 2 * size, i // 2 * size))
        d.text((i % 2 * size + 8, i // 2 * size + 6), f"{kind} {'bare ' if leafless else ''}stage {stage}: {name}", fill=(20, 20, 30))
    return row


if __name__ == "__main__":
    args = [a for a in sys.argv[2:] if not a.startswith("--")] or ["blackthorn"]
    stage = int(next((a.split("=")[1] for a in sys.argv if a.startswith("--stage=")), 3))
    leafless = "--bare" in sys.argv
    rows = [shot(k, stage, leafless) for k in args]
    out = Image.new("RGBA", (rows[0].width, sum(r.height for r in rows)))
    for i, r in enumerate(rows):
        out.paste(r, (0, i * r.height))
    out.save(sys.argv[1])
