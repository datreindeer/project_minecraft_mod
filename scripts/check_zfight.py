"""Find z-fighting (coplanar overlapping faces) in the mod's block models.

Usage: python scripts/check_zfight.py [--boundary] [--top N] [--json out.json]

Checks, per resolved model (parents followed) and per multipart blockstate
(parts that can show together, same rotation), every pair of faces that lie
in one plane (within EPS px), overlap in area, and both render. The very same quad drawn twice (an overlay, like
vanilla grass) does not flicker (equal depths, the later one wins) and the same texture laid the same way shows no
fight: both are skipped.
--boundary also lists faces flush with the block edge with no cullface
(fight with a neighbouring full block); low priority.
Results ranked by how often the block id appears in town/Capital/castle code.
"""
import json, math, os, re, sys, glob
from collections import defaultdict

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src/main/resources/assets/mechanical")
EPS = 0.001
AREA_EPS = 0.05

_model_cache = {}


def load_model(ref):
    """Resolve a model ref to (elements, textures) or None for vanilla/missing."""
    if ref in _model_cache:
        return _model_cache[ref]
    ns, _, path = ref.partition(":") if ":" in ref else ("minecraft", "", ref)
    res = None
    if ns == "mechanical":
        f = os.path.join(ASSETS, "models", path + ".json")
        if os.path.exists(f):
            try:
                with open(f, encoding="utf-8") as fh:
                    m = json.load(fh)
            except Exception:
                m = {}
            els = m.get("elements")
            if els is None and "parent" in m:
                p = load_model(m["parent"])
                els = p[0] if p else None
            res = (els, m) if els else None
    _model_cache[ref] = res
    return res


AX = {"x": 0, "y": 1, "z": 2}
NORMALS = {"down": (0, -1, 0), "up": (0, 1, 0), "north": (0, 0, -1),
           "south": (0, 0, 1), "west": (-1, 0, 0), "east": (1, 0, 0)}


def rot_point(p, origin, axis, ang):
    a = math.radians(ang)
    c, s = math.cos(a), math.sin(a)
    x, y, z = (p[i] - origin[i] for i in range(3))
    if axis == "x":
        y, z = y * c - z * s, y * s + z * c
    elif axis == "y":
        x, z = x * c + z * s, -x * s + z * c
    else:
        x, y = x * c - y * s, x * s + y * c
    return (x + origin[0], y + origin[1], z + origin[2])


def face_quad(fr, to, face):
    x0, y0, z0 = fr
    x1, y1, z1 = to
    return {
        "down": [(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)],
        "up": [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)],
        "north": [(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)],
        "south": [(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)],
        "west": [(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)],
        "east": [(x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0)],
    }[face]


# auto UV per face: (axis, flipped) for u and v
AUTO_UV = {"down": ((0, False), (2, True)), "up": ((0, False), (2, False)),
           "north": ((0, True), (1, True)), "south": ((0, False), (1, True)),
           "west": ((2, False), (1, True)), "east": ((2, True), (1, True))}


def uv_map(fr, to, fname, fd):
    """(ku, cu, kv, cv, rot): u = ku * auto_u + cu, so equal maps draw the same texels."""
    res = []
    for n, (ax, flip) in enumerate(AUTO_UV[fname]):
        a0, a1 = (16 - to[ax], 16 - fr[ax]) if flip else (fr[ax], to[ax])
        uv = fd.get("uv")
        if not uv or abs(a1 - a0) < 1e-9:
            res += [1.0, 0.0]
            continue
        u0, u1 = uv[n], uv[n + 2]
        k = (u1 - u0) / (a1 - a0)
        res += [round(k, 4), round(u0 - k * a0, 3)]
    res.append(fd.get("rotation", 0))
    return tuple(res)


def model_faces(els, xrot=0, yrot=0):
    """List of faces: (normal, quad points, cullface, tex, elem index)."""
    out = []
    for i, e in enumerate(els):
        fr, to = e.get("from"), e.get("to")
        if not fr or not to:
            continue
        r = e.get("rotation")
        for fname, fd in (e.get("faces") or {}).items():
            if fname not in NORMALS:
                continue
            pts = face_quad(fr, to, fname)
            n = NORMALS[fname]
            # 26.x: either axis + angle, or x / y / z angles (order assumed x, y, z: only coplanarity matters here)
            turns = [(r["axis"], r.get("angle", 0))] if r and "axis" in r else \
                [(a, r.get(a, 0)) for a in "xyz"] if r else []
            for axis, ang in turns:
                if ang:
                    o = r.get("origin", [8, 8, 8])
                    pts = [rot_point(p, o, axis, ang) for p in pts]
                    n = rot_point(n, (0, 0, 0), axis, ang)
            if xrot:
                pts = [rot_point(p, (8, 8, 8), "x", -xrot) for p in pts]
                n = rot_point(n, (0, 0, 0), "x", -xrot)
            if yrot:
                pts = [rot_point(p, (8, 8, 8), "y", -yrot) for p in pts]
                n = rot_point(n, (0, 0, 0), "y", -yrot)
            # skip degenerate faces
            if abs(fr[0] - to[0]) < 1e-9 + 0 and fname in ("down", "up", "north", "south"):
                continue
            if abs(fr[1] - to[1]) < 1e-9 and fname in ("north", "south", "west", "east"):
                continue
            if abs(fr[2] - to[2]) < 1e-9 and fname in ("down", "up", "west", "east"):
                continue
            out.append((n, pts, fd.get("cullface"), fd.get("texture"), i,
                        (uv_map(fr, to, fname, fd), fd.get("tintindex"), json.dumps(r, sort_keys=True), xrot, yrot)))
    return out


def plane_key(n, pts):
    d = sum(n[k] * pts[0][k] for k in range(3))
    return n, d


def project(n, pts):
    # drop the dominant axis of the normal
    k = max(range(3), key=lambda i: abs(n[i]))
    a, b = [i for i in range(3) if i != k]
    return [(p[a], p[b]) for p in pts]


def poly_clip(subject, clip):
    """Sutherland-Hodgman, convex clip polygon."""
    def area2(poly):
        return sum(poly[i][0] * poly[(i + 1) % len(poly)][1] - poly[(i + 1) % len(poly)][0] * poly[i][1]
                   for i in range(len(poly)))
    if area2(clip) < 0:
        clip = clip[::-1]
    out = subject
    for i in range(len(clip)):
        a, b = clip[i], clip[(i + 1) % len(clip)]
        inp, out = out, []
        if not inp:
            break
        def inside(p):
            return (b[0] - a[0]) * (p[1] - a[1]) - (b[1] - a[1]) * (p[0] - a[0]) >= -1e-9
        def inter(p, q):
            x1, y1, x2, y2 = a[0], a[1], b[0], b[1]
            x3, y3, x4, y4 = p[0], p[1], q[0], q[1]
            den = (x1 - x2) * (y3 - y4) - (y1 - y2) * (x3 - x4)
            if abs(den) < 1e-12:
                return q
            t = ((x1 - x3) * (y3 - y4) - (y1 - y3) * (x3 - x4)) / den
            return (x1 + t * (x2 - x1), y1 + t * (y2 - y1))
        s = inp[-1]
        for e in inp:
            if inside(e):
                if not inside(s):
                    out.append(inter(s, e))
                out.append(e)
            elif inside(s):
                out.append(inter(s, e))
            s = e
    if len(out) < 3:
        return 0.0
    return abs(sum(out[i][0] * out[(i + 1) % len(out)][1] - out[(i + 1) % len(out)][0] * out[i][1]
                   for i in range(len(out)))) / 2


def overlap(fa, fb):
    na = fa[0]
    return poly_clip(project(na, fa[1]), project(na, fb[1]))


def on_boundary(n, pts):
    k = max(range(3), key=lambda i: abs(n[i]))
    v = pts[0][k]
    if abs(abs(n[k]) - 1) > 1e-6:
        return None
    if abs(v - (16 if n[k] > 0 else 0)) < EPS and all(abs(p[k] - v) < EPS for p in pts):
        return k
    return None


def fights(faces, tag):
    """Pairs of coplanar overlapping faces among `faces` (each tagged with part)."""
    res = []
    buckets = defaultdict(list)
    for f in faces:
        n = f[0]
        # canonical axis-agnostic plane: unit normal up to sign
        sgn = 1
        for c in n:
            if abs(c) > 1e-6:
                sgn = 1 if c > 0 else -1
                break
        cn = tuple(round(sgn * c, 4) for c in n)
        d = sum(cn[k] * f[1][0][k] for k in range(3))
        buckets[(cn, round(d / EPS / 10))].append((f, sgn))
    for key, lst in buckets.items():
        if len(lst) < 2:
            continue
        for i in range(len(lst)):
            for j in range(i + 1, len(lst)):
                (fa, sa), (fb, sb) = lst[i], lst[j]
                da = sum(key[0][k] * fa[1][0][k] for k in range(3))
                db = sum(key[0][k] * fb[1][0][k] for k in range(3))
                if abs(da - db) > EPS:
                    continue
                if fa[6] == fb[6] and fa[4] == fb[4]:
                    continue
                if fa[3] == fb[3] and fa[5] == fb[5]:
                    continue  # same texture drawn the same way: fight is invisible
                if not compatible(fa[8], fb[8]):
                    continue
                if sorted(tuple(round(c, 3) for c in q) for q in fa[1]) == sorted(tuple(round(c, 3) for c in q) for q in fb[1]):
                    continue  # the very same quad (an overlay, like vanilla grass): equal depths, the later one always wins
                if sa != sb:
                    # opposite faces: only both visible if they are on a thin
                    # sheet, i.e. their elements are not solid behind each
                    # other. Opposite faces touching back to back never show
                    # each other (back-face culled), skip.
                    continue
                a = overlap(fa, fb)
                if a > AREA_EPS:
                    res.append((fa, fb, a))
    return res


def norm_when(w):
    """When-clause as a list of OR branches, each {prop: set(values)}."""
    if w is None:
        return [{}]
    if "OR" in w:
        return [b for x in w["OR"] for b in norm_when(x)]
    if "AND" in w:
        acc = [{}]
        for x in w["AND"]:
            acc = [merge(a, b) for a in acc for b in norm_when(x)]
            acc = [a for a in acc if a is not None]
        return acc
    return [{k: set(str(v).split("|")) for k, v in w.items()}]


def merge(a, b):
    out = dict(a)
    for k, v in b.items():
        out[k] = out[k] & v if k in out else v
        if not out[k]:
            return None
    return out


def compatible(wa, wb):
    return any(merge(a, b) is not None for a in wa for b in wb)


def blockstate_combos(bs):
    """Yield (label, [(model_ref, x, y)]) sets of parts that can show at once."""
    if "variants" in bs:
        for k, v in bs["variants"].items():
            vs = v if isinstance(v, list) else [v]
            # weighted alternatives: each alone
            for alt in vs[:1]:
                yield k, [(alt["model"], alt.get("x", 0), alt.get("y", 0), [{}])]
    elif "multipart" in bs:
        parts = []
        for p in bs["multipart"]:
            a = p["apply"]
            a = a[0] if isinstance(a, list) else a
            parts.append((a["model"], a.get("x", 0), a.get("y", 0), norm_when(p.get("when"))))
        yield "multipart", parts


def usage_counts():
    srcs = []
    for d in ("src/main/java/com/mechanical/village", "src/main/java/com/mechanical/capital"):
        srcs += glob.glob(os.path.join(ROOT, d, "**/*.java"), recursive=True)
    srcs += glob.glob(os.path.join(ROOT, "scripts/castle_furniture_*.py"))
    text = ""
    for s in srcs:
        with open(s, encoding="utf-8", errors="ignore") as fh:
            text += fh.read().lower() + "\n"
    cnt = defaultdict(int)
    for m in re.finditer(r"[a-z0-9_]{3,}", text):
        cnt[m.group(0)] += 1
    return cnt


def main():
    want_boundary = "--boundary" in sys.argv
    top = int(sys.argv[sys.argv.index("--top") + 1]) if "--top" in sys.argv else 10**9
    out_json = sys.argv[sys.argv.index("--json") + 1] if "--json" in sys.argv else None
    uses = usage_counts()
    findings = []  # (block, kind, model_a, model_b, desc)
    seen_models = set()
    for bsf in sorted(glob.glob(os.path.join(ASSETS, "blockstates", "*.json"))):
        block = os.path.basename(bsf)[:-5]
        try:
            with open(bsf, encoding="utf-8") as fh:
                bs = json.load(fh)
        except Exception:
            continue
        for label, parts in blockstate_combos(bs):
            faces = []
            for pi, part in enumerate(parts):
                ref, x, y = part[:3]
                w = part[3] if len(part) > 3 else [{}]
                m = load_model(ref)
                if not m:
                    continue
                for f in model_faces(m[0], x, y):
                    faces.append(f + (pi, ref, w))
            # dedupe identical model in variants: only check each model once
            key = tuple(sorted(set(p[0] for p in parts))) if label != "multipart" else None
            if key and len(key) == 1:
                if key[0] in seen_models:
                    continue
                seen_models.add(key[0])
            for fa, fb, a in fights(faces, label):
                findings.append({
                    "block": block, "kind": "multipart" if fa[6] != fb[6] else "model",
                    "a": f"{fa[7]}#{fa[4]}:{fa[3]}", "b": f"{fb[7]}#{fb[4]}:{fb[3]}",
                    "plane": [round(c, 3) for c in fa[0]],
                    "at": round(sum(fa[0][k] * fa[1][0][k] for k in range(3)), 3),
                    "area": round(a, 3)})
            if want_boundary and label != "multipart":
                for f in faces:
                    if f[2] is None and on_boundary(f[0], f[1]) is not None:
                        findings.append({"block": block, "kind": "boundary", "a": f"{f[7]}#{f[4]}:{f[3]}",
                                         "b": "", "plane": [round(c, 3) for c in f[0]], "at": 0, "area": 0})
    # collapse duplicates
    uniq = {}
    for f in findings:
        uniq.setdefault((f["block"], f["kind"], f["a"], f["b"]), f)
    findings = list(uniq.values())
    by_block = defaultdict(list)
    for f in findings:
        by_block[f["block"]].append(f)
    ranked = sorted(by_block, key=lambda b: (-uses.get(b, 0), b))
    kinds = defaultdict(int)
    for f in findings:
        kinds[f["kind"]] += 1
    print(f"pairs: {len(findings)} in {len(by_block)} blocks; " + ", ".join(f"{k}={v}" for k, v in sorted(kinds.items())))
    for b in ranked[:top]:
        fs = by_block[b]
        print(f"{b} (uses {uses.get(b, 0)}): {len(fs)}")
        for f in fs[:6]:
            print(f"   {f['kind']}: {f['a']} | {f['b']} n={f['plane']} d={f['at']} area={f['area']}")
    if out_json:
        with open(out_json, "w", encoding="utf-8") as fh:
            json.dump({"uses": {b: uses.get(b, 0) for b in by_block}, "findings": findings}, fh, indent=1)


if __name__ == "__main__":
    main()
