"""Stop z-fighting inside a block model: where a later element's face lies in the same plane as an earlier element's
face, facing the same way and overlapping it with a different look, the later element (the trim, band, decal drawn on
top) is grown out on that side by STEP px, so it is drawn just in front instead of flickering. Its uvs are pinned to
where they were first, so it looks the same. Used by the model generators before they write elements:

    from model_zfix import defight
    els = defight(els)
"""
import copy
import json
import math

STEP = 0.02
EPS = 0.001
FACE_AXIS = {"down": (1, False), "up": (1, True), "north": (2, False), "south": (2, True), "west": (0, False), "east": (0, True)}
# auto uv per face: (axis, flipped) for u and for v
AUTO_UV = {"down": ((0, False), (2, True)), "up": ((0, False), (2, False)),
           "north": ((0, True), (1, True)), "south": ((0, False), (1, True)),
           "west": ((2, False), (1, True)), "east": ((2, True), (1, True))}


def auto_uv(fr, to, face):
    out = []
    for ax, flip in AUTO_UV[face]:
        out.append((16 - to[ax], 16 - fr[ax]) if flip else (fr[ax], to[ax]))
    (u0, u1), (v0, v1) = out
    return [u0, v0, u1, v1]


def _look(e, face):
    """What a face draws, per world point: texture, tint, turn, and its uv as a linear map of the auto uv."""
    fd = e["faces"][face]
    uv = fd.get("uv")
    au = auto_uv(e["from"], e["to"], face)
    m = []
    for n in (0, 1):
        a0, a1 = au[n], au[n + 2]
        if not uv or abs(a1 - a0) < 1e-9:
            m += [1.0, 0.0]
        else:
            k = (uv[n + 2] - uv[n]) / (a1 - a0)
            m += [round(k, 4), round(uv[n] - k * a0, 3)]
    return (fd.get("texture"), fd.get("tintindex"), fd.get("rotation", 0), tuple(m))


def _rect(e, face):
    ax = FACE_AXIS[face][0]
    o = [i for i in range(3) if i != ax]
    return [(e["from"][i], e["to"][i]) for i in o]


def _plane(e, face):
    ax, hi = FACE_AXIS[face]
    return e["to"][ax] if hi else e["from"][ax]


def _overlap(ra, rb):
    w = min(ra[0][1], rb[0][1]) - max(ra[0][0], rb[0][0])
    h = min(ra[1][1], rb[1][1]) - max(ra[1][0], rb[1][0])
    return w > EPS and h > EPS


def _turn(e):
    """(axis index, degrees, origin) of an element turned about one axis, (None, 0, None) if not turned, None if more."""
    r = e.get("rotation")
    if not r:
        return None, 0, None
    turns = [("xyz".index(r["axis"]), r.get("angle", 0))] if "axis" in r else \
        [(i, r.get(a, 0)) for i, a in enumerate("xyz") if r.get(a, 0)]
    turns = [t for t in turns if t[1]]
    if not turns:
        return None, 0, None
    return (turns[0][0], turns[0][1], r.get("origin", [8, 8, 8])) if len(turns) == 1 else None


def _turned_rect(e, face, turn):
    """The face's extent in its own plane after its element's turn about the face's axis: a bounding box."""
    ax = FACE_AXIS[face][0]
    (a0, a1), (b0, b1) = _rect(e, face)
    if turn[0] is None:
        return [(a0, a1), (b0, b1)]
    o = [turn[2][i] for i in range(3) if i != ax]
    c, s = math.cos(math.radians(turn[1])), math.sin(math.radians(turn[1]))
    pts = [(o[0] + (u - o[0]) * c - (v - o[1]) * s, o[1] + (u - o[0]) * s + (v - o[1]) * c)
           for u in (a0, a1) for v in (b0, b1)]
    return [(min(p[0] for p in pts), max(p[0] for p in pts)), (min(p[1] for p in pts), max(p[1] for p in pts))]


def _fights(a, b, face, same_turn):
    if face not in a["faces"] or abs(_plane(a, face) - _plane(b, face)) >= EPS:
        return False
    if same_turn:
        return _overlap(_rect(a, face), _rect(b, face)) and _look(a, face) != _look(b, face)
    # turned differently, but only about the face's own axis, so the plane is shared and the texture lies turned:
    # a fight wherever they overlap (bounding boxes: a near miss is nudged too, which costs nothing)
    ax = FACE_AXIS[face][0]
    ta, tb = _turn(a), _turn(b)
    if ta is None or tb is None or any(t[0] not in (None, ax) for t in (ta, tb)):
        return False
    return _overlap(_turned_rect(a, face, ta), _turned_rect(b, face, tb))


def _pin_uvs(e):
    for face, fd in e["faces"].items():
        if "uv" not in fd:
            fd["uv"] = [round(v, 4) for v in auto_uv(e["from"], e["to"], face)]


def defight(els):
    """A copy of the elements with every coplanar fight resolved toward the later element."""
    els = copy.deepcopy(els)
    key = [json.dumps(e.get("rotation"), sort_keys=True) for e in els]
    for _ in range(6):
        changed = False
        for j, b in enumerate(els):
            for face in list(b.get("faces", {})):
                for _guard in range(8):
                    if not any(_fights(els[i], b, face, key[i] == key[j]) for i in range(j)):
                        break
                    ax, hi = FACE_AXIS[face]
                    _pin_uvs(b)
                    if hi:
                        b["to"][ax] = round(b["to"][ax] + STEP, 4)
                    else:
                        b["from"][ax] = round(b["from"][ax] - STEP, 4)
                    changed = True
        if not changed:
            break
    return els



def defight_model(obj):
    """A model dict with its elements defought; anything else (blockstates, tags) passes through."""
    if isinstance(obj, dict) and isinstance(obj.get("elements"), list):
        return dict(obj, elements=defight(obj["elements"]))
    return obj


if __name__ == "__main__":
    base = {"from": [0, 0, 0], "to": [16, 4, 16], "faces": {f: {"texture": "#a"} for f in FACE_AXIS}}
    trim = {"from": [0, 2, 0], "to": [16, 4, 2], "faces": {f: {"texture": "#b"} for f in FACE_AXIS}}
    same = {"from": [4, 0, 4], "to": [8, 4, 8], "faces": {"up": {"texture": "#a"}}}
    out = defight([base, trim, same])
    assert out[1]["to"][1] == 4.02 and out[1]["from"][2] == -0.02 and out[1]["from"][0] == -0.02, out[1]
    assert out[1]["faces"]["north"]["uv"] == [0, 12, 16, 14], out[1]["faces"]["north"]
    assert out[2] == same  # same texture, same mapping: no fight to fix
    assert out[0] == base
    disc = {"from": [4, 0, 4], "to": [12, 2, 12], "faces": {"up": {"texture": "#a"}}}
    disc45 = dict(copy.deepcopy(disc), rotation={"origin": [8, 8, 8], "axis": "y", "angle": 45})
    out = defight([disc, disc45])
    assert out[1]["to"][1] == 2.02 and out[0] == disc, out
    print("ok")
