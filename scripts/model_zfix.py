"""Stop z-fighting inside a block model: where a later element's face lies in the same plane as an earlier element's
face, facing the same way and overlapping it with a different look, the later element (the trim, band, decal drawn on
top) is grown out on that side by STEP px, so it is drawn just in front instead of flickering. Its uvs are pinned to
where they were first, so it looks the same. Used by the model generators before they write elements:

    from model_zfix import defight
    els = defight(els)
"""
import copy
import json

from check_zfight import NORMALS, face_quad, overlap, rot_point

STEP = 0.02
EPS = 0.001
# what Minecraft allows a model's element to reach: one more fails the whole model (missing texture)
LO, HI = -16, 32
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


def _world(e, face):
    """The face as drawn: (normal, corner points) after its element's turn."""
    n, pts = NORMALS[face], face_quad(e["from"], e["to"], face)
    r = e.get("rotation")
    turns = ([(r["axis"], r.get("angle", 0))] if "axis" in r else [(a, r.get(a, 0)) for a in "xyz"]) if r else []
    for axis, ang in turns:
        if ang:
            o = r.get("origin", [8, 8, 8])
            pts = [rot_point(q, o, axis, ang) for q in pts]
            n = rot_point(n, (0, 0, 0), axis, ang)
    return n, pts


def _fights(a, b, face, same_turn):
    if same_turn:
        if face not in a["faces"] or abs(_plane(a, face) - _plane(b, face)) >= EPS:
            return False
        ra, rb = _rect(a, face), _rect(b, face)
        if all(abs(x - y) < EPS for pa, pb in zip(ra, rb) for x, y in zip(pa, pb)):
            return False  # the very same quad (an overlay, like vanilla grass): equal depths, the later one always wins
        return _overlap(ra, rb) and _look(a, face) != _look(b, face)
    # turned differently (or about another origin): compare where the faces are drawn, against every face of a (a
    # face of a turned box may lie where another face name of a differently turned one does); the texture lies
    # turned, so any overlap is a fight
    nb, pb = _world(b, face)
    for fa in a["faces"]:
        na, pa = _world(a, fa)
        if sum(x * y for x, y in zip(na, nb)) > 0.9999 and abs(sum(na[k] * (pa[0][k] - pb[0][k]) for k in range(3))) < EPS \
                and overlap((na, pa), (nb, pb)) > 0.05:
            return True
    return False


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
                    if b["to"][ax] + STEP > HI if hi else b["from"][ax] - STEP < LO:
                        # at the model's bounds (-16..32) it cannot grow: the earlier boxes it fights give way inward instead
                        for i in range(j):
                            if _fights(els[i], b, face, key[i] == key[j]):
                                _pin_uvs(els[i])
                                if hi:
                                    els[i]["to"][ax] = round(els[i]["to"][ax] - STEP, 4)
                                else:
                                    els[i]["from"][ax] = round(els[i]["from"][ax] + STEP, 4)
                    else:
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
    overlay = dict(copy.deepcopy(base), faces={"north": {"texture": "#o", "tintindex": 0}})
    assert defight([base, overlay])[1] == overlay  # same quad drawn twice: no flicker, left alone
    disc = {"from": [4, 0, 4], "to": [12, 2, 12], "faces": {"up": {"texture": "#a"}}}
    disc45 = dict(copy.deepcopy(disc), rotation={"origin": [8, 8, 8], "axis": "y", "angle": 45})
    out = defight([disc, disc45])
    assert out[1]["to"][1] == 2.02 and out[0] == disc, out
    flame = {"from": [6, 0, 8], "to": [10, 8, 8], "rotation": {"origin": [8, 0, 8], "axis": "y", "angle": 45},
             "faces": {"north": {"texture": "#f", "uv": [0, 0, 16, 16]}}}
    tip = dict(copy.deepcopy(flame), **{"from": [7, 4, 8], "to": [9, 10, 8]})
    tip["rotation"]["origin"] = [8, 4, 8]   # the same turn about another point of its axis: the very same plane
    out = defight([flame, tip])
    assert out[1]["from"][2] == 7.98, out[1]
    wide = {"from": [-16, 0, 0], "to": [32, 4, 16], "faces": {f: {"texture": "#a"} for f in FACE_AXIS}}
    edge = {"from": [-16, 2, 0], "to": [0, 4, 2], "faces": {f: {"texture": "#b"} for f in FACE_AXIS}}
    out = defight([wide, edge])
    assert out[1]["from"][0] == -16 and out[0]["from"][0] == -15.98, out  # at the bound the earlier box gives way
    print("ok")
